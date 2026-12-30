package com.fablecode.ui.shell;

import com.fablecode.git.CommitDetail;
import com.fablecode.git.DiffText;
import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitHistory;
import com.fablecode.git.GitService;
import com.fablecode.git.GitTag;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.KeyBindings;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.ui.notify.FNoticeCenter;
import com.fablecode.workspace.FileContent;
import com.fablecode.workspace.ImageContent;
import com.fablecode.workspace.WorkspaceService;
import com.fablecode.workspace.WorkspaceSnapshot;
import com.fableui.ui.components.FTabBar;
import com.fableui.ui.components.FTabItem;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;

/**
 * Workbench 的文件 / diff 页签：打开、重读、保存、Git 状态着色与恢复。
 *
 * <p>
 * 状态（已打开文件路径、diff 面板、图片签名与 Git 标记）由本类自持；页签栏、内容宿主、
 * 执行器与通知通过 {@link Host} 注入，不直接持有 Workbench。
 * </p>
 */
final class WorkbenchFileTabs {

  /** Workbench 侧的能力与状态。 */
  interface Host {

    boolean closed();

    boolean previewMode();

    Path projectRoot();

    WorkspaceSnapshot workspace();

    WorkspaceService workspaceService();

    ExecutorService fileReadExecutor();

    FTabBar tabBar();

    FNoticeCenter noticeCenter();

    Node pane(String id);

    void putPane(String id, Node node);

    List<String> paneIds();

    String currentCommitHash();

    void requestHunkAction(String path, GitService.HunkAction action, int hunkIndex);

    void sinkDrawerIfMaximized();

    void scheduleTreeStateSave();

    void refreshWorkspace();

    void updateEncodingLabel(String id);
  }

  private final Host host;

  /** 路径 → Git 状态字母（M / A / D / U）；文件页签标题按它着色。 */
  private final Map<String, String> gitMarks = new LinkedHashMap<>();

  /** 已打开的 diff 页签：文件路径 → 面板；Git 刷新时逐个重载。 */
  private final Map<String, DiffPane> diffPanes = new LinkedHashMap<>();

  /** 当前打开的文件页签路径（按页签顺序）。 */
  private final List<String> openFilePaths = new ArrayList<>();

  /** 已打开文件页签的外部变更重读是否在跑；在跑时再收到刷新请求合并成补刷一次。 */
  private boolean fileReloadRunning;
  private boolean fileReloadPending;

  /** 图片页签上次读取时的磁盘签名；刷新时未变化的图片跳过重读与解码。 */
  private final Map<String, WorkspaceService.ImageSignature> imageSignatures = new HashMap<>();

  /** 待恢复的文件页签（按保存顺序）与需要激活的路径。 */
  private List<String> pendingRestoreFiles = List.of();
  private String pendingRestoreActive = "";

  WorkbenchFileTabs(Host host) {
    this.host = host;
  }

  /** 当前打开的文件页签路径（只读视图，供树状态落盘）。 */
  List<String> openPaths() {
    return List.copyOf(openFilePaths);
  }

  void setPendingRestore(List<String> files, String active) {
    pendingRestoreFiles = files == null ? List.of() : files;
    pendingRestoreActive = active == null ? "" : active;
  }

  void clearPendingRestore() {
    pendingRestoreFiles = List.of();
    pendingRestoreActive = "";
  }

  void resetWorkspace() {
    openFilePaths.clear();
    imageSignatures.clear();
  }

  /** 关闭页签后的文件 / diff 状态清理。 */
  void closedTab(String id) {
    if (id.startsWith("file:")) {
      String closedPath = id.substring("file:".length());
      openFilePaths.remove(closedPath);
      imageSignatures.remove(closedPath);
    }
    if (id.startsWith("diff:")) {
      diffPanes.remove(id.substring("diff:".length()));
    }
  }

  String gitMark(String path) {
    return gitMarks.get(path);
  }

  void applyGitMarks(WorkbenchModel.GitSnapshot git) {
    gitMarks.clear();
    if (git != null) {
      for (WorkbenchModel.GitChange change : git.untracked()) {
        gitMarks.put(change.path(), change.status());
      }
      for (WorkbenchModel.GitChange change : git.staged()) {
        gitMarks.put(change.path(), change.status());
      }
      for (WorkbenchModel.GitChange change : git.unstaged()) {
        gitMarks.put(change.path(), change.status());
      }
    }
    for (FTabItem item : host.tabBar().tabs()) {
      if (item.id().startsWith("file:")) {
        item.labelStyleClass(tabGitStyle(gitMarks.get(item.id().substring("file:".length()))));
      }
    }
    reloadDiffTabs();
  }

  /** Git 标记 → 树标记参数（只含有标记的路径，通常几十条）。 */
  List<String[]> treeMarkEntries() {
    List<String[]> entries = new ArrayList<>(gitMarks.size());
    for (Map.Entry<String, String> entry : gitMarks.entrySet()) {
      entries.add(new String[] {entry.getKey(), entry.getValue()});
    }
    return entries;
  }

  /**
   * 打开只读代码页签。
   *
   * @param path 相对路径
   */
  void openFileTab(String path) {
    openFileTab(path, true);
  }

  /**
   * 打开文件页签；恢复普通历史文件页签时传 {@code select=false}，避免异步加载完成后抢走
   * 已恢复的激活会话页签。
   *
   * @param path   相对路径
   * @param select 加载完成后是否激活该页签
   */
  void openFileTab(String path, boolean select) {
    host.sinkDrawerIfMaximized();
    String id = "file:" + path;
    if (host.tabBar().item(id) != null) {
      if (select) {
        host.tabBar().select(id);
      }
      refreshOpenFileTabs();
      return;
    }
    if (host.previewMode()) {
      showFileTab(path, PreviewFixtures.filePreview(path), null, "", false, select);
      return;
    }
    if (host.workspace() == null || host.projectRoot() == null) {
      return;
    }
    if (WorkspaceService.isImageFile(path)) {
      openImageTab(path, select);
      return;
    }
    // 磁盘读取不能占 FX；节点创建仍回到应用线程，且只接受仍属于当前工作区根的结果。
    boolean modified = !gitMarks.getOrDefault(path.replace('\\', '/'), "").isBlank();
    Path root = host.projectRoot();
    host.fileReadExecutor().execute(() -> {
      Optional<FileContent> content = host.workspaceService().readFile(root, path, modified);
      if (content.isEmpty()) {
        return;
      }
      WorkbenchModel.FilePreview file = toPreview(content.get());
      Platform.runLater(() -> {
        if (root.equals(host.projectRoot())) {
          showFileTab(path, file, null, "", false, select);
        }
      });
    });
  }

  /**
   * 后台读取并解码图片，回到应用线程打开图片页签。
   *
   * @param path 相对路径
   */
  private void openImageTab(String path, boolean select) {
    boolean modified = !gitMarks.getOrDefault(path.replace('\\', '/'), "").isBlank();
    Path root = host.projectRoot();
    host.fileReadExecutor().execute(() -> {
      Optional<ImageContent> content = host.workspaceService().readImage(root, path);
      if (content.isEmpty()) {
        return;
      }
      ImageContent data = content.get();
      ImageLoad load = decodeImageContent(data);
      WorkspaceService.ImageSignature signature =
          new WorkspaceService.ImageSignature(data.lastModified(), data.size());
      Platform.runLater(() -> {
        if (host.closed() || !root.equals(host.projectRoot())) {
          return;
        }
        imageSignatures.put(path, signature);
        showImageTab(path, toImagePreview(data, modified), load.image(),
            resolveImageError(load), select);
      });
    });
  }

  /** 后台解码图片字节：超限 / 无法解码时返回对应错误 key。 */
  private static ImageLoad decodeImageContent(ImageContent data) {
    if (data.tooLarge()) {
      return new ImageLoad(null, I18nKeys.UI_FILE_IMAGE_TOO_LARGE);
    }
    if (data.bytes().length == 0) {
      return new ImageLoad(null, I18nKeys.UI_FILE_IMAGE_UNSUPPORTED);
    }
    byte[] bytes = data.bytes();
    Image image = null;
    // WebP 直接走 ImageIO 扩展解码，避免 JavaFX 原生解码器对 RIFF/WEBP 报错。
    // 其它格式先保持 JavaFX 原生解码；遇到不支持的 JPEG 变体 / 错扩展名文件再兜底到 ImageIO。
    if (!isWebp(bytes)) {
      image = decodeWithJavaFx(bytes);
    }
    if (image == null) {
      image = decodeWithImageIo(bytes);
    }
    return image == null
        ? new ImageLoad(null, I18nKeys.UI_FILE_IMAGE_UNSUPPORTED)
        : new ImageLoad(image, "");
  }

  /** 文件头是否为 RIFF....WEBP（扩展名可能被错误改成 .jpg）。 */
  private static boolean isWebp(byte[] bytes) {
    return bytes.length >= 12
        && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
        && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
  }

  /** JavaFX 原生图片解码。 */
  private static Image decodeWithJavaFx(byte[] bytes) {
    try {
      Image image = new Image(new ByteArrayInputStream(bytes), 0, 0, true, true, false);
      if (image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) {
        return null;
      }
      return image;
    } catch (RuntimeException e) {
      return null;
    }
  }

  /** ImageIO 解码兜底：覆盖 WebP、CMYK / 渐进式 JPEG 等 JavaFX 原生不支持的格式。 */
  private static Image decodeWithImageIo(byte[] bytes) {
    try {
      BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
      if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
        return null;
      }
      int width = decoded.getWidth();
      int height = decoded.getHeight();
      int[] pixels = decoded.getRGB(0, 0, width, height, null, 0, width);
      WritableImage image = new WritableImage(width, height);
      image.getPixelWriter().setPixels(0, 0, width, height,
          PixelFormat.getIntArgbInstance(), pixels, 0, width);
      return image;
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  /** 把解码结果的错误 key 转成当前语言文案；成功时为空串。 */
  private static String resolveImageError(ImageLoad load) {
    String key = load.errorKey();
    return key == null || key.isBlank() ? "" : I18n.get(key);
  }

  /** 图片解码结果：成功时 errorKey 为空，失败时 image 为 null。 */
  private record ImageLoad(Image image, String errorKey) { }

  /**
   * 后台重读所有已打开的文件页签：外部编辑、Agent 写文件、切换分支后让内容跟上磁盘。
   *
   * <p>只在 FX 线程调用；磁盘读取放到 {@code fileReadExecutor}，结果回到 FX 线程后按路径
   * 找回仍然存在的页签，通过 {@link FilePane#updateFile} 更新（内容没变不重建正文）。
   * 同一时刻只跑一轮，扫描期间触发的刷新合并成一次补刷。</p>
   */
  void refreshOpenFileTabs() {
    if (host.closed() || host.previewMode() || host.projectRoot() == null) {
      return;
    }
    List<String> textPaths = new ArrayList<>();
    List<String> imagePaths = new ArrayList<>();
    for (String id : host.paneIds()) {
      if (!id.startsWith("file:")) {
        continue;
      }
      String path = id.substring("file:".length());
      if (host.pane(id) instanceof FilePane openFile && openFile.isDirty()) {
        continue;
      }
      if (WorkspaceService.isImageFile(path)) {
        imagePaths.add(path);
      } else {
        textPaths.add(path);
      }
    }
    if (textPaths.isEmpty() && imagePaths.isEmpty()) {
      return;
    }
    if (fileReloadRunning) {
      fileReloadPending = true;
      return;
    }
    fileReloadRunning = true;
    fileReloadPending = false;
    Path root = host.projectRoot();
    Map<String, Boolean> modified = new HashMap<>();
    for (String path : textPaths) {
      String key = path.replace('\\', '/');
      modified.put(path, !gitMarks.getOrDefault(key, "").isBlank());
    }
    for (String path : imagePaths) {
      String key = path.replace('\\', '/');
      modified.put(path, !gitMarks.getOrDefault(key, "").isBlank());
    }
    Map<String, WorkspaceService.ImageSignature> signatures = new HashMap<>(imageSignatures);
    host.fileReadExecutor().execute(() -> {
      Map<String, Optional<FileContent>> contents = new LinkedHashMap<>();
      for (String path : textPaths) {
        contents.put(path, host.workspaceService().readFile(root, path,
            modified.getOrDefault(path, false)));
      }
      Map<String, Optional<ImageRefresh>> images = new LinkedHashMap<>();
      for (String path : imagePaths) {
        images.put(path, reloadImage(root, path, signatures.get(path)));
      }
      Platform.runLater(() -> {
        fileReloadRunning = false;
        try {
          if (!host.closed() && root.equals(host.projectRoot())) {
            for (Map.Entry<String, Optional<FileContent>> entry : contents.entrySet()) {
              applyReloadedFile(root, entry.getKey(), entry.getValue());
            }
            for (Map.Entry<String, Optional<ImageRefresh>> entry : images.entrySet()) {
              boolean isModified = modified.getOrDefault(entry.getKey(), false);
              applyReloadedImage(root, entry.getKey(), entry.getValue(), isModified);
            }
          }
        } finally {
          if (fileReloadPending) {
            fileReloadPending = false;
            refreshOpenFileTabs();
          }
        }
      });
    });
  }

  /**
   * 后台检查并重读一张已打开图片：签名未变、文件缺失时返回空，调用方据此跳过更新。
   *
   * @param root       工作区根
   * @param path       相对路径
   * @param known      上次成功读取时的磁盘签名；未知时为空
   * @return 图片有新内容 / 缺失时的刷新结果；未变化时为空
   */
  private Optional<ImageRefresh> reloadImage(Path root, String path,
      WorkspaceService.ImageSignature known) {
    Optional<WorkspaceService.ImageSignature> current =
        host.workspaceService().imageSignature(root, path);
    if (current.isEmpty()) {
      return Optional.of(ImageRefresh.absent());
    }
    if (known != null && known.equals(current.get())) {
      return Optional.empty();
    }
    Optional<ImageContent> content = host.workspaceService().readImage(root, path);
    if (content.isEmpty()) {
      return Optional.of(ImageRefresh.absent());
    }
    ImageContent data = content.get();
    ImageLoad load = decodeImageContent(data);
    WorkspaceService.ImageSignature signature =
        new WorkspaceService.ImageSignature(data.lastModified(), data.size());
    return Optional.of(new ImageRefresh(data, load, signature));
  }

  /**
   * 把一次重读结果写回对应图片页签。
   *
   * @param root     读取时的工作区根（用于丢弃切工作区后的旧结果）
   * @param path     相对路径
   * @param refresh  刷新结果；未变化时为空
   * @param modified 是否有未提交修改
   */
  private void applyReloadedImage(Path root, String path,
      Optional<ImageRefresh> refresh, boolean modified) {
    if (!root.equals(host.projectRoot()) || refresh.isEmpty()) {
      return;
    }
    Node node = host.pane("file:" + path);
    if (!(node instanceof FilePane pane)) {
      return;
    }
    ImageRefresh result = refresh.get();
    if (result.missing()) {
      imageSignatures.remove(path);
      pane.updateImage(new WorkbenchModel.FilePreview(path, "Image", "", false, ""),
          null, I18n.get(I18nKeys.UI_FILE_MISSING));
      return;
    }
    imageSignatures.put(path, result.signature());
    pane.updateImage(toImagePreview(result.data(), modified), result.load().image(),
        resolveImageError(result.load()));
  }

  /** 图片页签刷新结果：data 为 null 表示文件已缺失。 */
  private record ImageRefresh(ImageContent data, ImageLoad load,
                              WorkspaceService.ImageSignature signature) {
    static ImageRefresh absent() {
      return new ImageRefresh(null, new ImageLoad(null, ""), null);
    }

    boolean missing() {
      return data == null;
    }
  }

  /**
   * 把一次重读结果写回对应文件页签。
   *
   * @param root    读取时的工作区根（用于丢弃切工作区后的旧结果）
   * @param path    相对路径
   * @param content 最新内容；文件已删除 / 不可读时为空
   */
  private void applyReloadedFile(Path root, String path, Optional<FileContent> content) {
    if (!root.equals(host.projectRoot())) {
      return;
    }
    Node node = host.pane("file:" + path);
    if (!(node instanceof FilePane pane)) {
      return;
    }
    if (pane.isDirty()) {
      return;
    }
    if (content.isPresent()) {
      FileContent latest = content.get();
      if (pane.updateFile(toPreview(latest))) {
        pane.setEditable(!host.previewMode() && !latest.binary() && !latest.truncated());
      }
      return;
    }
    WorkbenchModel.FilePreview previous = pane.preview();
    String missing = I18n.get(I18nKeys.UI_FILE_MISSING);
    if (previous == null || !missing.equals(previous.content())) {
      pane.updateFile(new WorkbenchModel.FilePreview(path,
          previous == null ? "Text" : previous.language(), missing, false, "", false));
      pane.setEditable(false);
    }
  }

  /**
   * 把已读入的文件内容转成预览模型。
   *
   * @param file 文件内容
   * @return 预览
   */
  private static WorkbenchModel.FilePreview toPreview(FileContent file) {
    String text = file.binary() ? I18n.get(I18nKeys.UI_FILE_BINARY) : file.content();
    if (file.truncated()) {
      text = text + "\n\n" + I18n.get(I18nKeys.UI_FILE_TRUNCATED);
    }
    return new WorkbenchModel.FilePreview(file.path(), file.language(), text, file.modified(),
        file.binary() ? "" : file.encoding(), !file.binary() && !file.truncated());
  }

  /**
   * 把图片元数据转成预览模型（图片正文不进入文本框，内容留空）。
   *
   * @param data     图片数据
   * @param modified 是否有未提交修改
   * @return 预览
   */
  private static WorkbenchModel.FilePreview toImagePreview(ImageContent data,
      boolean modified) {
    return new WorkbenchModel.FilePreview(data.path(), "Image", "", modified, "");
  }

  /**
   * 在应用线程创建只读代码页签。
   *
   * @param path 相对路径
   * @param file 预览；{@code null} 时忽略
   */
  private void showFileTab(String path, WorkbenchModel.FilePreview file) {
    showFileTab(path, file, null, "", false, true);
  }

  /**
   * 在应用线程创建图片页签。
   *
   * @param path         相对路径
   * @param file         预览元数据
   * @param image        已解码图片；加载失败时为 null
   * @param errorMessage 图片不可预览提示；成功时为空串
   */
  private void showImageTab(String path, WorkbenchModel.FilePreview file, Image image,
      String errorMessage, boolean select) {
    showFileTab(path, file, image, errorMessage, true, select);
  }

  /**
   * 在应用线程创建只读文件页签（文本或图片）。
   *
   * @param path         相对路径
   * @param file         预览；{@code null} 时忽略
   * @param image        图片；文本模式为 null
   * @param errorMessage 图片错误提示
   * @param imageMode    是否图片模式
   */
  private void showFileTab(String path, WorkbenchModel.FilePreview file, Image image,
      String errorMessage, boolean imageMode, boolean select) {
    if (file == null) {
      return;
    }
    host.sinkDrawerIfMaximized();
    String id = "file:" + path;
    if (host.tabBar().item(id) != null) {
      if (select) {
        host.tabBar().select(id);
      }
      return;
    }
    FilePane pane = new FilePane();
    pane.setKeyMatcher(KeyBindings.load()::matches);
    pane.setRoot(host.projectRoot());
    pane.setEditorLineHeight(SettingsRuntime.current().ui().editorFont().lineHeight());
    if (imageMode) {
      pane.setImage(file, image, errorMessage);
      pane.setEditable(false);
    } else {
      pane.setFile(file);
      pane.setEditable(!host.previewMode() && file.editable());
      pane.setOnSaveRequested(() -> saveFileTab(path, pane));
      pane.setOnDirtyChanged(dirty -> {
        if (host.closed() || host.pane(id) != pane) {
          return;
        }
        updateFileTabTitle(path, pane);
        host.updateEncodingLabel(id);
      });
    }
    host.putPane(id, pane);
    String title = fileNameOf(path);
    FTabItem item = FTabItem.of(id, title,
            FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
        .tooltip(path)
        .labelStyleClass(tabGitStyle(gitMarks.get(path)));
    host.tabBar().addTab(item, select);
    openFilePaths.add(path);
    // 恢复普通历史文件页签时不抢已恢复的会话页签；但若所有恢复完成后仍没有任何选中页签
    // （上次激活的是 diff / 设置等不持久化页签且无可恢复会话），第一个文件页签兜底激活，
    // 避免中央区停在「No tabs open」空态。
    if (!select && host.tabBar().selectedId() == null) {
      host.tabBar().select(id);
    }
    if (select && !pendingRestoreActive.isBlank() && pendingRestoreActive.equals(path)) {
      host.tabBar().select(id);
      pendingRestoreActive = "";
    }
    host.scheduleTreeStateSave();
  }

  /**
   * 刷新文本页签标题上的未保存标记（有改动时在文件名后加 {@code *}）。
   *
   * @param path 相对路径
   * @param pane 文件页签
   */
  private void updateFileTabTitle(String path, FilePane pane) {
    FTabItem item = host.tabBar().item("file:" + path);
    if (item == null) {
      return;
    }
    String title = fileNameOf(path);
    item.title(pane.isDirty() ? title + " *" : title);
  }

  /**
   * 后台保存当前文本页签，成功后回到应用线程清除脏状态并刷新工作区。
   *
   * @param path 相对路径
   * @param pane 文件页签
   */
  void saveFileTab(String path, FilePane pane) {
    saveFileTab(path, pane, null);
  }

  /**
   * 后台保存文本页签，成功后按写盘快照清除脏状态、刷新标题与工作区，并回调保存结果。
   *
   * @param path     相对路径
   * @param pane     文件页签
   * @param onResult 保存结果回调（可为 null）；成功且页签仍打开时为 true
   */
  void saveFileTab(String path, FilePane pane, Consumer<Boolean> onResult) {
    if (host.closed() || host.previewMode() || host.projectRoot() == null
        || !pane.isEditable() || !pane.isDirty()) {
      if (onResult != null) {
        onResult.accept(false);
      }
      return;
    }
    WorkbenchModel.FilePreview current = pane.preview();
    if (current == null) {
      if (onResult != null) {
        onResult.accept(false);
      }
      return;
    }
    Path root = host.projectRoot();
    String text = pane.editedText();
    String encoding = current.encoding();
    String id = "file:" + path;
    host.fileReadExecutor().execute(() -> {
      boolean saved = host.workspaceService().saveTextFile(root, path, text, encoding);
      Platform.runLater(() -> {
        if (host.closed()) {
          if (onResult != null) {
            onResult.accept(false);
          }
          return;
        }
        if (!root.equals(host.projectRoot()) || host.pane(id) != pane) {
          if (onResult != null) {
            onResult.accept(false);
          }
          return;
        }
        if (saved) {
          // 以写盘快照作为干净基线：保存期间输入的新内容不会被误清脏标记。
          pane.markSaved(text);
          updateFileTabTitle(path, pane);
          host.updateEncodingLabel(id);
          host.refreshWorkspace();
        } else {
          host.noticeCenter().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
              I18n.get(I18nKeys.UI_FILE_SAVE_FAILED, fileNameOf(path)));
        }
        if (onResult != null) {
          onResult.accept(saved);
        }
      });
    });
  }

  /**
   * 打开只读 diff 页签：工作区（含已暂存）相对 HEAD 的改动。
   *
   * <p>同一文件只保留一个页签；未跟踪文件没有 git diff，改为读文件并合成「全部新增」。
   * 内容在后台线程读取，避免大仓库卡住 FX 线程。</p>
   *
   * @param path 文件相对路径
   */
  void openDiffTab(String path) {
    host.sinkDrawerIfMaximized();
    String id = "diff:" + path;
    if (host.tabBar().item(id) != null) {
      host.tabBar().select(id);
      return;
    }
    if (host.previewMode()) {
      DiffPane pane = new DiffPane();
      pane.setKeyMatcher(KeyBindings.load()::matches);
      host.putPane(id, pane);
      FTabItem item = FTabItem.of(id, I18n.get(I18nKeys.UI_GIT_DIFF_TAB, fileNameOf(path)),
              FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
          .tooltip(path);
      host.tabBar().addTab(item, true);
      pane.setDiff(PreviewFixtures.diffPreview(path), false, false, "");
      return;
    }
    if (host.workspace() == null || host.projectRoot() == null) {
      return;
    }
    DiffPane pane = new DiffPane();
    pane.setKeyMatcher(KeyBindings.load()::matches);
    pane.setOnHunkAction((action, hunkIndex) ->
        host.requestHunkAction(path, action, hunkIndex));
    host.putPane(id, pane);
    diffPanes.put(path, pane);
    FTabItem item = FTabItem.of(id, I18n.get(I18nKeys.UI_GIT_DIFF_TAB, fileNameOf(path)),
            FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
        .tooltip(path);
    host.tabBar().addTab(item, true);
    reloadDiff(path, pane);
  }

  /**
   * 打开某个提交内单个文件的只读 diff 页签（{@code commit:<hash>:<path>}）。
   *
   * <p>提交内容不会变，所以这类页签不像工作区 diff 那样登记进 diffPanes 等待重读；
   * 同一个 hash + 路径只保留一个页签。</p>
   *
   * @param path 文件相对路径
   */
  void openCommitDiffTab(String path) {
    openCommitDiffTab(host.currentCommitHash(), path);
  }

  /**
   * 打开某个提交内单个文件的只读 diff 页签（{@code commit:<hash>:<path>}）。
   *
   * <p>显式传入提交 hash，供提交详情页签复用，不依赖提交图面板当前选中项。</p>
   *
   * @param hash 完整提交 hash
   * @param path 文件相对路径
   */
  void openCommitDiffTab(String hash, String path) {
    host.sinkDrawerIfMaximized();
    String commitHash = hash == null ? "" : hash;
    if (path == null || path.isBlank() || commitHash.isBlank()) {
      return;
    }
    String id = "commit:" + commitHash + ":" + path;
    if (host.tabBar().item(id) != null) {
      host.tabBar().select(id);
      return;
    }
    DiffPane pane = new DiffPane();
    pane.setKeyMatcher(KeyBindings.load()::matches);
    pane.setEmptyMessage(I18n.get(I18nKeys.UI_GIT_COMMIT_DIFF_EMPTY));
    host.putPane(id, pane);
    String shortHash = commitHash.length() > 7 ? commitHash.substring(0, 7) : commitHash;
    FTabItem item = FTabItem.of(id,
            I18n.get(I18nKeys.UI_GIT_COMMIT_DIFF_TAB, fileNameOf(path), shortHash),
            FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
        .tooltip(path + " @ " + shortHash);
    host.tabBar().addTab(item, true);
    if (host.previewMode()) {
      pane.setDiff(PreviewFixtures.diffPreview(path), false, false, "");
      return;
    }
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    host.fileReadExecutor().execute(() -> {
      GitService.DiffResult result = host.workspaceService().readCommitDiff(root, commitHash, path);
      Platform.runLater(() -> {
        if (!host.closed() && root.equals(host.projectRoot()) && host.pane(id) == pane) {
          pane.setDiff(result.text(), result.binary(), result.truncated(), result.error());
        }
      });
    });
  }

  /**
   * 打开分支比较页签：左侧提交 / 变更文件列表，右侧并排 diff。
   *
   * <p>同一个 base / target 只保留一个页签，重复打开时激活已有页签。</p>
   *
   * @param base 当前分支
   * @param target 目标分支
   * @param data 比较结果
   */
  void openBranchCompareTab(String base, String target, GitBranchCompare data) {
    host.sinkDrawerIfMaximized();
    String id = "compare:" + base + ":" + target;
    if (host.tabBar().item(id) != null) {
      host.tabBar().select(id);
      return;
    }
    Path root = host.projectRoot();
    BranchComparePane.CompareLoader compareLoader = host.previewMode()
        ? (from, to) -> PreviewFixtures.branchCompare()
        : (from, to) -> root == null ? GitBranchCompare.failed("no workspace")
            : host.workspaceService().compareBranches(root, from, to);
    BranchComparePane.DiffLoader loader = host.previewMode()
        ? (from, to, path, ignoreWhitespace, contextLines) -> new GitService.DiffResult(
            PreviewFixtures.diffPreview(path), false, false, "")
        : (from, to, path, ignoreWhitespace, contextLines) ->
            host.workspaceService().readBranchDiff(root, from, to, path,
                ignoreWhitespace, contextLines);
    BranchComparePane.RefLoader refLoader = host.previewMode()
        ? WorkbenchFileTabs::previewRefs
        : () -> root == null ? List.of() : loadRefOptions(root);
    BranchComparePane pane = new BranchComparePane(base, target, data, compareLoader, loader,
        host.fileReadExecutor(), KeyBindings.load()::matches, this::openCommitDetailTab);
    pane.setRefLoader(refLoader);
    pane.setOnOpenRefFile(this::openRefFileTab);
    pane.setOnOpenWorkingFile(this::openFileTab);
    pane.setOnOpenRefWorkingDiff(this::openRefWorkingDiffTab);
    FTabItem item = FTabItem.of(id, I18n.get(I18nKeys.UI_GIT_COMPARE_TAB, base, target),
            FIcon.of(LucideIcon.Glyph.GIT_FORK, "fx-tab-icon"))
        .tooltip(base + " ↔ " + target);
    pane.setOnRefsChanged((from, to) -> {
      item.title(I18n.get(I18nKeys.UI_GIT_COMPARE_TAB, from, to));
      item.tooltip(from + " ↔ " + to);
    });
    host.putPane(id, pane);
    host.tabBar().addTab(item, true);
  }

  /** 预览模式的 ref 列表 fixture：两个分支、一个标签与若干提交。 */
  private static List<BranchComparePane.RefOption> previewRefs() {
    List<BranchComparePane.RefOption> options = new ArrayList<>();
    options.add(new BranchComparePane.RefOption("branch", "feature/acp-session",
        "feature/acp-session"));
    options.add(new BranchComparePane.RefOption("branch", "main", "main"));
    options.add(new BranchComparePane.RefOption("tag", "v1.0.0", "v1.0.0"));
    for (GitHistory.Commit commit : PreviewFixtures.gitHistory().commits()) {
      if (options.size() >= 12) {
        break;
      }
      options.add(new BranchComparePane.RefOption("commit", commit.hash(),
          commit.shortHash() + "  " + commit.subject()));
    }
    return options;
  }

  /** 生产模式的 ref 列表：本地分支、标签与最近 40 条提交（含所有分支）。 */
  private List<BranchComparePane.RefOption> loadRefOptions(Path root) {
    List<BranchComparePane.RefOption> options = new ArrayList<>();
    for (String branch : host.workspaceService().listBranches(root)) {
      options.add(new BranchComparePane.RefOption("branch", branch, branch));
    }
    for (GitTag tag : host.workspaceService().listTags(root)) {
      options.add(new BranchComparePane.RefOption("tag", tag.name(), tag.name()));
    }
    GitHistory.Snapshot history = host.workspaceService().readHistory(root, 40);
    for (GitHistory.Commit commit : history.commits()) {
      if (!commit.hash().isBlank()) {
        options.add(new BranchComparePane.RefOption("commit", commit.hash(),
            commit.shortHash() + "  " + commit.subject()));
      }
    }
    return options;
  }

  /**
   * 打开某个 ref 版本里的只读文件页签（{@code ref-file:<ref>:<path>}）。
   *
   * @param ref  ref（分支 / 标签 / 提交 hash）
   * @param path 文件相对路径
   */
  void openRefFileTab(String ref, String path) {
    host.sinkDrawerIfMaximized();
    if (ref == null || ref.isBlank() || path == null || path.isBlank()) {
      return;
    }
    String value = ref.strip();
    String id = "ref-file:" + value + ":" + path;
    if (host.tabBar().item(id) != null) {
      host.tabBar().select(id);
      return;
    }
    FilePane pane = new FilePane();
    pane.setKeyMatcher(KeyBindings.load()::matches);
    pane.setRoot(host.projectRoot());
    pane.setEditorLineHeight(SettingsRuntime.current().ui().editorFont().lineHeight());
    host.putPane(id, pane);
    FTabItem item = FTabItem.of(id,
            I18n.get(I18nKeys.UI_GIT_COMPARE_REF_FILE_TAB, fileNameOf(path), shortRef(value)),
            FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
        .tooltip(path + " @ " + value);
    host.tabBar().addTab(item, true);
    pane.setEditable(false);
    if (host.previewMode()) {
      WorkbenchModel.FilePreview preview = PreviewFixtures.filePreview(path);
      pane.setFile(new WorkbenchModel.FilePreview(path, preview.language(), preview.content(),
          false, preview.encoding(), false));
      return;
    }
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    host.fileReadExecutor().execute(() -> {
      GitService.RefFileContent content = host.workspaceService().readFileAtRef(root, value, path);
      Platform.runLater(() -> {
        if (host.closed() || !root.equals(host.projectRoot()) || host.pane(id) != pane) {
          return;
        }
        if (!content.available()) {
          pane.setFile(new WorkbenchModel.FilePreview(path, "", content.error(), false, "", false));
          return;
        }
        String text = content.binary()
            ? I18n.get(I18nKeys.UI_FILE_BINARY) : content.content();
        if (content.truncated()) {
          text = text + "\n\n" + I18n.get(I18nKeys.UI_FILE_TRUNCATED);
        }
        pane.setFile(new WorkbenchModel.FilePreview(path, "", text, false,
            content.binary() ? "" : "UTF-8", false));
      });
    });
  }

  /**
   * 打开某个 ref 与本地工作区之间单个文件的 diff 页签。
   *
   * @param ref  ref（分支 / 标签 / 提交 hash）
   * @param path 文件相对路径
   */
  void openRefWorkingDiffTab(String ref, String path) {
    host.sinkDrawerIfMaximized();
    if (ref == null || ref.isBlank() || path == null || path.isBlank()) {
      return;
    }
    String value = ref.strip();
    String id = "ref-diff:" + value + ":" + path;
    if (host.tabBar().item(id) != null) {
      host.tabBar().select(id);
      return;
    }
    DiffPane pane = new DiffPane();
    pane.setKeyMatcher(KeyBindings.load()::matches);
    pane.setEmptyMessage(I18n.get(I18nKeys.UI_GIT_DIFF_EMPTY));
    host.putPane(id, pane);
    FTabItem item = FTabItem.of(id,
            I18n.get(I18nKeys.UI_GIT_COMPARE_REF_DIFF_TAB, fileNameOf(path), shortRef(value)),
            FIcon.of(LucideIcon.Glyph.FILE_DIFF, "fx-tab-icon"))
        .tooltip(path + " vs working tree @ " + value);
    host.tabBar().addTab(item, true);
    if (host.previewMode()) {
      pane.setDiff(PreviewFixtures.diffPreview(path), false, false, "");
      return;
    }
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    host.fileReadExecutor().execute(() -> {
      GitService.DiffResult result = host.workspaceService().readDiffAgainstRef(root, value, path);
      Platform.runLater(() -> {
        if (!host.closed() && root.equals(host.projectRoot()) && host.pane(id) == pane) {
          pane.setDiff(result.text(), result.binary(), result.truncated(), result.error());
        }
      });
    });
  }

  /** 页签标题用的短 ref：提交 hash 显示前 7 位，分支 / 标签保持全名。 */
  private static String shortRef(String ref) {
    return ref != null && ref.matches("[0-9a-fA-F]{8,64}")
        ? ref.substring(0, 7) : ref;
  }

  /**
   * 打开提交详情页签（{@code commit-detail:<hash>}）。
   *
   * <p>同一个提交只保留一个页签；详情里双击变更文件继续打开现有提交内 diff 页签。</p>
   *
   * @param commit 提交
   */
  void openCommitDetailTab(GitHistory.Commit commit) {
    host.sinkDrawerIfMaximized();
    if (commit == null || commit.hash().isBlank()) {
      return;
    }
    String hash = commit.hash();
    String id = "commit-detail:" + hash;
    if (host.tabBar().item(id) != null) {
      host.tabBar().select(id);
      return;
    }
    CommitDetailPane pane = new CommitDetailPane();
    pane.setCommit(commit);
    pane.setOnOpenFile(path -> openCommitDiffTab(hash, path));
    host.putPane(id, pane);
    FTabItem item = FTabItem.of(id,
            I18n.get(I18nKeys.UI_GIT_COMPARE_COMMIT_TAB, commit.shortHash()),
            FIcon.of(LucideIcon.Glyph.GIT_COMMIT, "fx-tab-icon"))
        .tooltip(commit.hash() + " " + commit.subject());
    host.tabBar().addTab(item, true);
    if (host.previewMode()) {
      pane.setDetail(PreviewFixtures.commitDetail(commit));
      return;
    }
    Path root = host.projectRoot();
    if (root == null) {
      pane.setDetail(CommitDetail.failed("no workspace"));
      return;
    }
    host.fileReadExecutor().execute(() -> {
      CommitDetail detail = host.workspaceService().readCommitDetail(root, hash);
      Platform.runLater(() -> {
        if (!host.closed() && root.equals(host.projectRoot()) && host.pane(id) == pane) {
          pane.setDetail(detail);
        }
      });
    });
  }

  /**
   * 重新读取一个 diff 页签的内容。
   *
   * @param path 文件相对路径
   * @param pane 目标面板
   */
  private void reloadDiff(String path, DiffPane pane) {
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    boolean untracked = "U".equals(gitMarks.get(path));
    host.fileReadExecutor().execute(() -> {
      GitService.DiffResult result;
      if (untracked) {
        Optional<FileContent> content = host.workspaceService().readFile(root, path, false);
        if (content.isEmpty()) {
          result = new GitService.DiffResult("", false, false, "");
        } else {
          FileContent file = content.get();
          result = new GitService.DiffResult(
              DiffText.addedFile(path, file.content()), file.binary(), file.truncated(), "");
        }
      } else {
        result = host.workspaceService().readDiff(root, path);
      }
      GitService.DiffResult value = result;
      Platform.runLater(() -> {
        if (root.equals(host.projectRoot()) && diffPanes.get(path) == pane) {
          pane.setDiff(value.text(), value.binary(), value.truncated(), value.error());
        }
      });
    });
  }

  /** Git 刷新后重载所有已打开的 diff 页签。 */
  void reloadDiffTabs() {
    if (diffPanes.isEmpty()) {
      return;
    }
    for (Map.Entry<String, DiffPane> entry : List.copyOf(diffPanes.entrySet())) {
      reloadDiff(entry.getKey(), entry.getValue());
    }
  }

  /**
   * Git 状态字母 → 文件页签标题样式类。
   *
   * @param status M / A / D / U
   * @return 样式类；无状态时为空串
   */
  private static String tabGitStyle(String status) {
    if (status == null || status.isBlank()) {
      return "";
    }
    return switch (status.toUpperCase(java.util.Locale.ROOT)) {
      case "M" -> "fx-tab-git-m";
      case "A" -> "fx-tab-git-a";
      case "D" -> "fx-tab-git-d";
      case "U" -> "fx-tab-git-u";
      default -> "";
    };
  }

  /** 重开上次打开的文件页签：只恢复仍存在于当前快照里的路径。 */
  void restoreOpenFileTabs() {
    List<String> paths = pendingRestoreFiles;
    pendingRestoreFiles = List.of();
    if (paths.isEmpty() || host.workspace() == null) {
      pendingRestoreActive = "";
      return;
    }
    List<String> existing = new ArrayList<>(paths.size());
    for (String path : paths) {
      if (path != null && !path.isBlank() && existsInWorkspace(path)) {
        existing.add(path);
        // 只有上次激活的文件页签才在异步加载完成后激活；普通文件页签不能抢走会话页签。
        openFileTab(path, path.equals(pendingRestoreActive));
      }
    }
    // 记住的激活页签若已不在磁盘上就放弃，避免停在错误页上。
    if (!existsInWorkspace(pendingRestoreActive)) {
      pendingRestoreActive = "";
    }
  }

  /** 路径是否仍在当前工作区磁盘上（浅扫描不持有深层文件清单）。 */
  private boolean existsInWorkspace(String relativePath) {
    Path root = host.projectRoot();
    if (root == null || relativePath == null || relativePath.isBlank()) {
      return false;
    }
    Path base = root.toAbsolutePath().normalize();
    Path file = base.resolve(relativePath.replace('\\', '/')).normalize();
    return file.startsWith(base) && Files.isRegularFile(file);
  }

  /**
   * 路径最后一段。
   *
   * @param path 路径
   * @return 文件名
   */
  private static String fileNameOf(String path) {
    if (path == null || path.isBlank()) {
      return "";
    }
    String normalized = path.replace('\\', '/');
    return normalized.substring(normalized.lastIndexOf('/') + 1);
  }
}
