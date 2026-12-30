package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FFileTree;
import com.fablecode.ui.components.FShimmerLine;
import com.fablecode.ui.icon.LucideIcon;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.transform.Scale;

/**
 * 左栏工作区文件树：只读浏览，双击文件打开页签。
 *
 * <p>分支切换入口已移到标题栏（{@link BranchSwitcherView}），这里只剩树本身；
 * 默认全折叠，展开状态由调用方传入或沿用当前视图状态，避免每次刷新都展开顶层。</p>
 */
public final class WorkspacePanelView extends VBox {

  /** 文件树。 */
  private final FFileTree tree = new FFileTree();

  /** 扫描 / 建树完成前的一行扫光占位。 */
  private final FShimmerLine loading = new FShimmerLine()
      .text(I18n.get(I18nKeys.UI_WORKSPACE_LOADING));

  /** 打开文件回调。 */
  private Consumer<String> onOpen = path -> {
  };

  /** 在资源管理器中打开回调。 */
  private Consumer<String> onOpenInExplorer = path -> {
  };

  /** 添加到当前对话回调。 */
  private Consumer<String> onAttachToConversation = path -> {
  };

  /** 外部运行脚本回调。 */
  private Consumer<String> onRunScript = path -> {
  };

  /** 内部运行脚本回调（抽屉 Console）。 */
  private Consumer<String> onRunScriptInternal = path -> {
  };

  /** 粘贴回调（复制 / 剪切后粘贴到目标目录）。 */
  private Consumer<FFileTree.PasteRequest> onPaste = request -> {
  };

  /** 重命名回调（右键 Rename / F2）。 */
  private Consumer<String> onRename = path -> {
  };

  /** 删除回调（右键 Delete… / Delete 键）。 */
  private Consumer<String> onDelete = path -> {
  };

  /** 新建文件回调（右键 New File…；参数是目标目录相对路径，空串表示工作区根）。 */
  private Consumer<String> onNewFile = targetDir -> {
  };

  /** 新建文件夹回调（右键 New Folder…；参数是目标目录相对路径，空串表示工作区根）。 */
  private Consumer<String> onNewFolder = targetDir -> {
  };

  /** 加入 .gitignore 回调（右键文件 / 目录）。 */
  private Consumer<String> onAddToGitignore = path -> {
  };

  /** 行图标位图缓存：文件树 6 种文件 glyph（含通用 file）+ 1 种目录，同一主题下按类共享位图。 */
  private final Map<String, Image> iconImages = new HashMap<>();

  /** 缓存对应的样式表签名（主题切换后整体失效）。 */
  private int iconStyleHash;

  /** 构造。 */
  public WorkspacePanelView() {
    getStyleClass().add("fx-workspace-view");
    tree.getStyleClass().add("fx-workspace-tree");
    VBox.setVgrow(tree, Priority.ALWAYS);
    // 图标按可见行懒创建，并共享位图：上千行不再各自持有 SVG 图元节点。
    tree.setIconFactory(this::iconFor);
    loading.setVisible(false);
    loading.setManaged(false);
    getChildren().addAll(loading, tree);

    tree.setOnOpen(path -> onOpen.accept(path));
    tree.setOnOpenInExplorer(path -> onOpenInExplorer.accept(path));
    tree.setOnAttachToConversation(path -> onAttachToConversation.accept(path));
    tree.setScriptChecker(WorkspacePanelView::isScriptFile);
    tree.setOnRunScript(path -> onRunScript.accept(path));
    tree.setOnRunScriptInternal(path -> onRunScriptInternal.accept(path));
    tree.setOnPaste(request -> onPaste.accept(request));
    tree.setOnRename(path -> onRename.accept(path));
    tree.setOnDelete(path -> onDelete.accept(path));
    tree.setOnNewFile(targetDir -> onNewFile.accept(targetDir));
    tree.setOnNewFolder(targetDir -> onNewFolder.accept(targetDir));
    tree.setOnAddToGitignore(path -> onAddToGitignore.accept(path));
  }

  /**
   * 切换加载占位：加载中隐藏树、只显示一行扫光文字。
   *
   * @param value true 显示占位
   */
  public void setLoading(boolean value) {
    loading.setVisible(value);
    loading.setManaged(value);
    tree.setVisible(!value);
    tree.setManaged(!value);
    if (value) {
      loading.start();
    } else {
      loading.stop();
    }
  }

  /**
   * 是否正在显示加载占位。
   *
   * @return true 表示加载中
   */
  public boolean isLoading() {
    return loading.isVisible();
  }

  /**
   * 装载文件（路径 + 标记字母）。
   *
   * @param files {path, mark} 列表；mark 为 M / A / D / U 或空
   */
  public void setFiles(List<String[]> files) {
    setWorkspace(files, List.of());
  }

  /**
   * 装载整个工作区：文件 + 目录；展开状态沿用当前视图（首次装载即全折叠）。
   *
   * @param files   {path, mark} 列表；mark 为 M / A / D / U 或空
   * @param folders 相对目录路径
   */
  public void setWorkspace(List<String[]> files, List<String> folders) {
    setWorkspace(files, folders, null, null);
  }

  /**
   * 装载整个工作区，可指定展开状态与选中文件。
   *
   * <p>目录必须单独给：空目录没有任何文件，只靠文件路径反推会让树比资源管理器少一层。</p>
   *
   * @param files           {path, mark} 列表；mark 为 M / A / D / U 或空
   * @param folders         相对目录路径
   * @param expandedFolders 需要展开的目录路径；{@code null} 表示沿用当前视图状态
   * @param selectedFile    要在树中选中的文件路径；{@code null} 表示沿用当前选择
   */
  public void setWorkspace(List<String[]> files, List<String> folders,
                           List<String> expandedFolders, String selectedFile) {
    setWorkspace(files, folders, expandedFolders, selectedFile, false);
  }

  /**
   * 装载整个工作区；{@code lazyDirectories} 为真时只装顶层，展开目录再异步扫描。
   *
   * @param files           {path, mark} 列表
   * @param folders         相对目录路径
   * @param expandedFolders 需要展开的目录；{@code null} 表示沿用当前视图状态
   * @param selectedFile    要选中的文件路径；{@code null} 表示沿用当前选择
   * @param lazyDirectories 是否按需加载目录子项
   */
  public void setWorkspace(List<String[]> files, List<String> folders,
                           List<String> expandedFolders, String selectedFile,
                           boolean lazyDirectories) {
    FFileTree.ViewState state = tree.captureViewState();
    List<String> paths = new ArrayList<>(files == null ? 0 : files.size());
    List<FFileTree.Mark> marks = new ArrayList<>(files == null ? 0 : files.size());
    if (files != null) {
      for (String[] file : files) {
        if (file == null || file.length == 0 || file[0] == null || file[0].isBlank()) {
          continue;
        }
        paths.add(file[0]);
        marks.add(markOf(file.length > 1 ? file[1] : ""));
      }
    }
    List<String> expanded = expandedFolders != null
        ? expandedFolders
        : expandedPaths(state);
    String selected = selectedFile != null ? selectedFile : state.selectedPath();
    // 索引一次建好、只物化顶层：上万条路径不再逐条建节点，只保留展开目录的子树。
    tree.setWorkspace(paths, marks, folders, expanded, selected, lazyDirectories);
    if (expandedFolders == null) {
      // 就地刷新保持滚动位置；首装载（调用方给了明确状态）不需要恢复旧滚动。
      tree.scrollTo(state.horizontal(), state.vertical());
    }
  }

  /**
   * 只更新文件标记：目录结构没变时避免重建整棵树。
   *
   * @param files {path, mark} 列表
   */
  public void setMarks(List<String[]> files) {
    java.util.Map<String, FFileTree.Mark> marks = new java.util.HashMap<>();
    if (files != null) {
      for (String[] file : files) {
        if (file == null || file.length == 0 || file[0] == null || file[0].isBlank()) {
          continue;
        }
        FFileTree.Mark mark = markOf(file.length > 1 ? file[1] : "");
        if (mark != FFileTree.Mark.NONE) {
          marks.put(file[0], mark);
        }
      }
    }
    tree.applyMarks(marks);
  }

  /**
   * 补充空目录（真实扫描已返回目录；预览场景单独补充）。
   *
   * @param folders 相对目录路径
   */
  public void setFolders(List<String> folders) {
    if (folders == null || folders.isEmpty()) {
      return;
    }
    FFileTree.ViewState state = tree.captureViewState();
    tree.batch(() -> {
      tree.addFolders(folders);
      tree.sort();
    });
    tree.restoreViewState(state);
  }

  /** 视图状态里处于展开状态的目录。 */
  private static List<String> expandedPaths(FFileTree.ViewState state) {
    List<String> paths = new ArrayList<>();
    state.expanded().forEach((path, expanded) -> {
      if (expanded) {
        paths.add(path);
      }
    });
    return paths;
  }

  /**
   * 标记字母 → 树标记。
   *
   * @param mark 字母
   * @return 树标记
   */
  private static FFileTree.Mark markOf(String mark) {
    return switch (mark == null ? "" : mark) {
      case "M" -> FFileTree.Mark.MODIFIED;
      case "A" -> FFileTree.Mark.ADDED;
      case "D" -> FFileTree.Mark.DELETED;
      case "U" -> FFileTree.Mark.UNTRACKED;
      default -> FFileTree.Mark.NONE;
    };
  }

  /** 文件图标类别：脚本 / 代码 / 图片 / 二进制 / 文本 / 其余（除上述类别外一律用通用 file）。 */
  enum FileKind {
    /** 脚本（shell / 批处理 / PowerShell 等）：file-terminal。 */
    SCRIPT,
    /** 代码（源码文件）：file-braces。 */
    CODE,
    /** 图片（png/jpg/gif/webp/svg/psd 等）：file-image。 */
    IMAGE,
    /** 二进制（可执行文件 / 压缩包 / 媒体 / 字体 / 数据库等）：file-digit。 */
    BINARY,
    /** 文本（txt/md/json/yaml/properties 等常见文本）：file-text。 */
    TEXT,
    /** 其余（未知扩展名 / 无扩展名文件）：通用 file。 */
    OTHER
  }

  /** 脚本类扩展名。 */
  private static final Set<String> SCRIPT_EXTENSIONS = Set.of(
      "sh", "bash", "zsh", "fish", "ksh", "csh", "tcsh", "bat", "cmd",
      "ps1", "psm1", "psd1", "vbs", "vbe", "awk", "tcl", "expect");

  /** 代码类扩展名。 */
  private static final Set<String> CODE_EXTENSIONS = Set.of(
      "java", "kt", "kts", "groovy", "gradle", "scala", "c", "h", "cc", "cpp", "cxx",
      "hpp", "hh", "hxx", "cs", "go", "rs", "swift", "m", "mm", "js", "jsx", "ts", "tsx",
      "mjs", "cjs", "vue", "svelte", "rb", "php", "py", "pyw", "lua", "pl", "pm", "r",
      "dart", "ex", "exs", "erl", "hs", "clj", "cljs", "sql", "css", "scss", "sass",
      "less", "html", "htm", "xml");

  /** 图片类扩展名（图片文件走 file-image，不并入 file-digit）。 */
  private static final Set<String> IMAGE_EXTENSIONS = Set.of(
      "png", "jpg", "jpeg", "jpe", "jfif", "gif", "bmp", "webp", "ico", "icns",
      "tif", "tiff", "svg", "psd", "ai", "eps", "heic", "heif", "avif", "raw", "cr2", "nef");

  /** 二进制类扩展名（可执行文件 / 压缩包 / 文档容器 / 媒体 / 字体 / 数据库等，图片除外）。 */
  private static final Set<String> BINARY_EXTENSIONS = Set.of(
      "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
      "zip", "rar", "7z", "gz", "tar", "bz2", "xz", "jar", "war", "class", "apk", "ipa", "msi",
      "exe", "dll", "so", "dylib", "bin", "o", "a", "lib", "obj", "wasm", "sys", "com",
      "mp3", "wav", "flac", "ogg", "m4a", "aac", "mp4", "avi", "mkv", "mov", "webm", "flv", "wmv",
      "woff", "woff2", "ttf", "otf", "eot", "db", "sqlite", "sqlite3", "mdb", "pyc", "pyo", "dmg", "iso");

  /** 文本类扩展名（常见纯文本 / 配置 / 数据文件）。 */
  private static final Set<String> TEXT_EXTENSIONS = Set.of(
      "txt", "text", "md", "markdown", "rst", "adoc", "log", "csv", "tsv",
      "json", "jsonc", "json5", "yaml", "yml", "toml", "ini", "cfg", "conf",
      "properties", "env", "editorconfig", "gitattributes", "gitignore", "npmrc");

  /**
   * 按文件名后缀归类文件图标。无法识别的后缀与无扩展名文件归为「其余」，用通用 file 图标。
   *
   * @param name 文件名（可含路径，取文件名部分）
   * @return 文件类别
   */
  static FileKind fileKind(String name) {
    if (name == null) {
      return FileKind.OTHER;
    }
    int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
    String fileName = name.substring(slash + 1);
    int dot = fileName.lastIndexOf('.');
    // dot <= 0：隐藏文件（.gitignore）或没有扩展名；点后缀本身（如 .gitignore）按扩展名表兜底识别。
    if (dot <= 0 && fileName.startsWith(".") && fileName.length() > 1) {
      String hiddenExt = fileName.substring(1).toLowerCase(Locale.ROOT);
      if (SCRIPT_EXTENSIONS.contains(hiddenExt)) {
        return FileKind.SCRIPT;
      }
      if (TEXT_EXTENSIONS.contains(hiddenExt)) {
        return FileKind.TEXT;
      }
      return FileKind.OTHER;
    }
    if (dot <= 0 || dot == fileName.length() - 1) {
      return FileKind.OTHER;
    }
    String ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    if (SCRIPT_EXTENSIONS.contains(ext)) {
      return FileKind.SCRIPT;
    }
    if (CODE_EXTENSIONS.contains(ext)) {
      return FileKind.CODE;
    }
    if (IMAGE_EXTENSIONS.contains(ext)) {
      return FileKind.IMAGE;
    }
    if (BINARY_EXTENSIONS.contains(ext)) {
      return FileKind.BINARY;
    }
    if (TEXT_EXTENSIONS.contains(ext)) {
      return FileKind.TEXT;
    }
    return FileKind.OTHER;
  }

  /** 文件类别对应的图标（包内可见，供测试断言）。 */
  static LucideIcon.Glyph fileGlyph(String name) {
    return glyphOf(fileKind(name));
  }

  /** 是否为脚本类文件（文件树右键据此显示 Run）。 */
  public static boolean isScriptFile(String name) {
    return fileKind(name) == FileKind.SCRIPT;
  }

  /** 文件类别 → 图标。 */
  private static LucideIcon.Glyph glyphOf(FileKind kind) {
    return switch (kind) {
      case SCRIPT -> LucideIcon.Glyph.FILE_TERMINAL;
      case CODE -> LucideIcon.Glyph.FILE_BRACES;
      case IMAGE -> LucideIcon.Glyph.FILE_IMAGE;
      case BINARY -> LucideIcon.Glyph.FILE_DIGIT;
      case TEXT -> LucideIcon.Glyph.FILE_TEXT;
      case OTHER -> LucideIcon.Glyph.FILE;
    };
  }

  /** 位图缓存键：六类各用一张位图。 */
  private static String iconKind(FileKind kind) {
    return switch (kind) {
      case SCRIPT -> "script";
      case CODE -> "code";
      case IMAGE -> "image";
      case BINARY -> "binary";
      case TEXT -> "text";
      case OTHER -> "file";
    };
  }

  /**
   * 目录 / 文件图标：优先复用共享位图，场景未就绪时退回矢量节点。
   */
  private Node iconFor(FFileTree.Item item) {
    LucideIcon.Glyph glyph;
    String kind;
    String styleClass;
    if (item.isDirectory()) {
      glyph = LucideIcon.Glyph.FOLDER;
      kind = "folder";
      styleClass = "fx-tree-folder-icon";
    } else {
      FileKind category = fileKind(item.name());
      glyph = glyphOf(category);
      kind = iconKind(category);
      styleClass = "fx-tree-file-icon";
    }
    Image image = iconImage(kind, glyph, styleClass);
    if (image == null) {
      return LucideIcon.create(glyph, 16, styleClass);
    }
    ImageView view = new ImageView(image);
    view.setFitWidth(16);
    view.setFitHeight(16);
    view.setSmooth(true);
    view.setMouseTransparent(true);
    return view;
  }

  /** 取（必要时渲染一次）共享位图；必须在 FX 线程且已挂场景。 */
  private Image iconImage(String kind, LucideIcon.Glyph glyph, String styleClass) {
    Scene scene = getScene();
    if (scene == null) {
      return null;
    }
    int hash = scene.getStylesheets().hashCode();
    if (hash != iconStyleHash) {
      iconImages.clear();
      iconStyleHash = hash;
    }
    Image cached = iconImages.get(kind);
    if (cached != null) {
      return cached;
    }
    Node icon = LucideIcon.create(glyph, 16, styleClass);
    StackPane host = new StackPane(icon);
    host.setMinSize(16, 16);
    host.setPrefSize(16, 16);
    host.setMaxSize(16, 16);
    host.setMouseTransparent(true);
    getChildren().add(host);
    try {
      host.applyCss();
      host.layout();
      // 2x 采样，HiDPI 下位图不糊；ImageView 再缩回 16
      SnapshotParameters parameters = new SnapshotParameters();
      parameters.setFill(Color.TRANSPARENT);
      parameters.setTransform(new Scale(2, 2));
      WritableImage snapshot = host.snapshot(parameters, null);
      if (snapshot == null) {
        return null;
      }
      iconImages.put(kind, snapshot);
      return snapshot;
    } finally {
      getChildren().remove(host);
    }
  }

  /**
   * 全部展开（预览场景用）。
   */
  public void expandAll() {
    tree.expandAll();
  }

  /**
   * 全部折叠。
   */
  public void collapseAll() {
    tree.collapseAll();
  }

  /**
   * 文件树是否所有目录都已展开。
   *
   * @return true 表示没有仍收起的目录
   */
  public boolean allExpanded() {
    return tree.allExpanded();
  }

  /**
   * 打开文件回调。
   *
   * @param callback 回调
   */
  public void setOnOpen(Consumer<String> callback) {
    onOpen = callback == null ? path -> {
    } : callback;
  }

  /**
   * 注册「在资源管理器中打开」回调。
   *
   * @param callback 回调，参数为树内相对路径
   */
  public void setOnOpenInExplorer(Consumer<String> callback) {
    onOpenInExplorer = callback == null ? path -> {
    } : callback;
  }

  /**
   * 注册「添加到当前对话」回调。
   *
   * @param callback 回调，参数为树内相对路径
   */
  public void setOnAttachToConversation(Consumer<String> callback) {
    onAttachToConversation = callback == null ? path -> {
    } : callback;
  }

  /**
   * 注册「Run」回调：在外部运行脚本文件。
   *
   * @param callback 回调，参数为树内相对路径
   */
  public void setOnRunScript(Consumer<String> callback) {
    onRunScript = callback == null ? path -> {
    } : callback;
  }

  /**
   * 注册「Run in Console」回调：在抽屉内置控制台里运行脚本文件。
   *
   * @param callback 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnRunScriptInternal(Consumer<String> callback) {
    onRunScriptInternal = callback == null ? path -> {
    } : callback;
  }

  /**
   * 注册粘贴回调：文件树右键 Paste 或 Ctrl+V 时触发。
   *
   * @param callback 回调（源路径、目标目录、是否剪切）；null 表示不处理
   */
  public void setOnPaste(Consumer<FFileTree.PasteRequest> callback) {
    onPaste = callback == null ? request -> {
    } : callback;
  }

  /**
   * 注册重命名回调：文件树右键 Rename 或 F2 时触发。
   *
   * @param callback 回调（树内相对路径）；null 表示不处理
   */
  public void setOnRename(Consumer<String> callback) {
    onRename = callback == null ? path -> {
    } : callback;
  }

  /**
   * 注册删除回调：文件树右键 Delete… 或 Delete 键时触发。
   *
   * @param callback 回调（树内相对路径）；null 表示不处理
   */
  public void setOnDelete(Consumer<String> callback) {
    onDelete = callback == null ? path -> {
    } : callback;
  }

  /**
   * 注册新建文件回调：文件树右键 New File… 时触发。
   *
   * @param callback 回调（目标目录相对路径，空串表示工作区根）；null 表示不处理
   */
  public void setOnNewFile(Consumer<String> callback) {
    onNewFile = callback == null ? targetDir -> {
    } : callback;
  }

  /**
   * 注册新建文件夹回调：文件树右键 New Folder… 时触发。
   *
   * @param callback 回调（目标目录相对路径，空串表示工作区根）；null 表示不处理
   */
  public void setOnNewFolder(Consumer<String> callback) {
    onNewFolder = callback == null ? targetDir -> {
    } : callback;
  }

  /**
   * 注册「加入 .gitignore」回调：文件树右键文件或目录时触发。
   *
   * @param callback 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnAddToGitignore(Consumer<String> callback) {
    onAddToGitignore = callback == null ? path -> {
    } : callback;
  }

  /**
   * 选中文件。
   *
   * @param path 路径
   */
  public void select(String path) {
    tree.select(path);
  }

  /**
   * 文件树。
   *
   * @return 树
   */
  public FFileTree tree() {
    return tree;
  }

  /**
   * 空态图标（供面板空态复用）。
   *
   * @return 图标
   */
  public static javafx.scene.Node emptyIcon() {
    return LucideIcon.create(LucideIcon.Glyph.FOLDER, 24, "fx-panel-empty-icon");
  }
}
