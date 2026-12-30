package com.fablecode.ui.components;

import com.fablecode.attachment.ClipboardFiles;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.core.FxStrings;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

/**
 * 文件树：目录 / 文件、展开收起、M / A / D / U 变更标记、单选路径。
 *
 * <p>
 * 路径索引一次建好、节点按需生成：{@link #setWorkspace(List, List, List, List, String)}
 * 只物化顶层条目，深层目录在第一次展开时才创建 {@link Item}；未展开目录不占节点内存。
 * {@link #addFile(String, Mark)} 仍按路径增量构建，适合小规模手工装树。
 * </p>
 *
 * <pre>{@code
 * FFileTree tree = new FFileTree();
 * tree.addFile("src/main/java/com/fablecode/App.java", FFileTree.Mark.MODIFIED);
 * tree.addFile("docs/USAGE.md", FFileTree.Mark.ADDED);
 * tree.setOnOpen(path -> open(path)); // 单击文件或 Enter / Space，与选择分离
 * tree.setOnOpenInExplorer(path -> reveal(path));
 * tree.setOnAttachToConversation(path -> attach(path));
 * }</pre>
 */
public class FFileTree extends VBox {

  /** 行高（原型 {@code .tree .row} 28）。 */
  private static final double ROW_HEIGHT = 28;

  /** 每层缩进。 */
  private static final double INDENT = 14;

  /** 选中伪类。 */
  private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

  /** 剪切中伪类：所在条目已放入剪贴板等待移动，行整体压暗。 */
  private static final PseudoClass CUT = PseudoClass.getPseudoClass("cut");

  /**
   * 变更标记。
   *
   * <p>只用于给文件名着色（原型 {@code .tree .row[data-git=…] .nm}），不再渲染字母。</p>
   */
  public enum Mark {
    /** 无标记。 */
    NONE(null),
    /** 修改。 */
    MODIFIED("modified"),
    /** 新增。 */
    ADDED("added"),
    /** 删除。 */
    DELETED("deleted"),
    /** 未跟踪。 */
    UNTRACKED("untracked");

    /** 样式类后缀。 */
    private final String suffix;

    Mark(String suffix) {
      this.suffix = suffix;
    }
  }

  /**
   * 树节点。
   *
   * <p>只有名称、父节点和标记是常驻数据：完整路径按父链懒拼并缓存一次；
   * 子节点列表在目录第一次展开时才分配（{@code null} 表示尚未物化）。</p>
   */
  public static final class Item {

    /** 所属树（用于展开计数与懒物化），手工构造时为 null。 */
    private final FFileTree owner;

    /** 名称（单段）。 */
    private final String name;

    /** 父目录（根节点为 null）。 */
    private final Item parent;

    /** 是否目录。 */
    private boolean directory;

    /** 是否展开。 */
    private boolean expanded;

    /** 变更标记。 */
    private Mark mark = Mark.NONE;

    /** 调用方图标。 */
    private Node icon;

    /** 子节点；{@code null} 表示尚未物化。 */
    private List<Item> children;

    /** 完整路径缓存（父链懒拼）。 */
    private String pathCache;

    /**
     * 构造。
     *
     * @param owner     所属树
     * @param name      名称
     * @param parent    父节点
     * @param directory 是否目录
     */
    private Item(FFileTree owner, String name, Item parent, boolean directory) {
      this.owner = owner;
      this.name = name;
      this.parent = parent;
      this.directory = directory;
    }

    /**
     * 名称。
     *
     * @return 名称
     */
    public String name() {
      return name;
    }

    /**
     * 相对路径（父链懒拼，首次访问后缓存）。
     *
     * @return 路径
     */
    public String path() {
      if (pathCache == null) {
        pathCache = parent == null ? name : parent.path() + "/" + name;
      }
      return pathCache;
    }

    /**
     * 是否目录。
     *
     * @return true 表示目录
     */
    public boolean isDirectory() {
      return directory;
    }

    /**
     * 是否展开。
     *
     * @return true 表示展开
     */
    public boolean isExpanded() {
      return expanded;
    }

    /**
     * 设置展开态（经由所属树走统一入口，保证展开计数不漂移）。
     *
     * @param value true 表示展开
     * @return this
     */
    public Item expanded(boolean value) {
      if (owner != null) {
        owner.setExpandedState(this, value);
      } else {
        expanded = value;
      }
      return this;
    }

    /**
     * 设置变更标记。
     *
     * @param value 标记
     * @return this
     */
    public Item mark(Mark value) {
      mark = value == null ? Mark.NONE : value;
      return this;
    }

    /**
     * 当前标记。
     *
     * @return 标记
     */
    public Mark mark() {
      return mark;
    }

    /**
     * 设置图标（null 表示不显示）。
     *
     * @param value 图标节点
     * @return this
     */
    public Item icon(Node value) {
      icon = value;
      return this;
    }

    /**
     * 子节点（只读视图；未物化时为空）。
     *
     * @return 子节点
     */
    public List<Item> children() {
      return children == null ? List.of() : Collections.unmodifiableList(children);
    }

    /**
     * 添加子节点（调用方自定义树结构时用）。
     *
     * @param child 子节点
     * @return this
     */
    public Item add(Item child) {
      if (child != null) {
        if (children == null) {
          children = new ArrayList<>();
        }
        children.add(child);
      }
      return this;
    }

    /** 目录是否存在可展开的子项（未物化的目录查待物化索引；包内可见便于回归测试）。 */
    boolean hasChildren() {
      if (!directory) {
        return false;
      }
      if (children != null) {
        return !children.isEmpty();
      }
      if (owner == null) {
        return false;
      }
      PendingDir pending = owner.pendingDirs.get(path());
      if (pending == null) {
        // 浅扫描只有顶层索引：更深目录还没扫描过，先当作有子项，
        // 保留箭头与展开入口；真正为空时加载完成后箭头自然消失。
        return owner.directoryLoader != null;
      }
      // 浅扫描还没读过这个目录：先当作有子项，保留箭头与展开入口
      return !pending.loaded || !pending.children.isEmpty();
    }
  }

  /** 待物化目录：已排序的直接子项。 */
  private static final class PendingDir {

    /** 直接子项。 */
    private final List<Child> children = new ArrayList<>();

    /** 是否来自完整索引；false 表示只有名字、子项要按需扫描。 */
    private boolean loaded = true;
  }

  /**
   * 目录直接子项（按需扫描结果）。
   *
   * @param name      名称（单段）
   * @param directory 是否目录
   */
  public record DirEntry(String name, boolean directory) {}

  /**
   * 粘贴请求：调用方据此把源条目复制或移动到目标目录。
   *
   * @param sources   源路径列表：树内条目是工作区相对路径，系统剪贴板来源则是绝对路径
   * @param targetDir 目标目录相对路径；空串表示工作区根
   * @param cut       true 表示剪切（移动），false 表示复制
   */
  public record PasteRequest(List<String> sources, String targetDir, boolean cut) {
  }

  /**
   * 文件树剪贴板：记录树内相对路径、对应磁盘绝对路径（用于和系统剪贴板比对）与是否剪切。
   *
   * @param paths         树内相对路径
   * @param files         磁盘绝对路径
   * @param cut           是否剪切（粘贴后移动）
   * @param systemSynced  是否已成功写入系统剪贴板（写入失败时退化为纯应用内剪贴板）
   */
  private record FileClipboard(List<String> paths, List<Path> files, boolean cut,
                               boolean systemSynced) {

    /** 空剪贴板。 */
    private static final FileClipboard EMPTY = new FileClipboard(List.of(), List.of(), false, false);

    /** 是否没有可粘贴的内容。 */
    private boolean isEmpty() {
      return paths.isEmpty();
    }

    /** 系统剪贴板里的文件是否就是这份剪贴板记录的这一批。 */
    private boolean matchesFiles(List<Path> other) {
      return !files.isEmpty() && other != null && files.size() == other.size()
          && files.containsAll(other);
    }
  }

  /** 待物化子项。 */
  private static final class Child {

    /** 名称。 */
    private final String name;

    /** 是否目录。 */
    private final boolean directory;

    /**
     * 构造。
     *
     * @param name      名称
     * @param directory 是否目录
     */
    private Child(String name, boolean directory) {
      this.name = name;
      this.directory = directory;
    }
  }

  /** 可见行（行节点 + 对应节点）。 */
  private static final class RowView {

    /** 行节点。 */
    private final HBox root;

    /** 展开箭头。 */
    private final SVGPath arrow;

    /** 行目标节点：文件，或合并目录链的最后一个真实目录。 */
    private final Item item;

    /** 该行代表的目录链；文件行只有自身一个元素。 */
    private final List<Item> chain;

    /** 深度。 */
    private final int depth;

    /**
     * 构造。
     *
     * @param root  行节点
     * @param arrow 箭头
     * @param item  行目标节点
     * @param chain 目录链
     * @param depth 深度
     */
    private RowView(HBox root, SVGPath arrow, Item item, List<Item> chain, int depth) {
      this.root = root;
      this.arrow = arrow;
      this.item = item;
      this.chain = chain;
      this.depth = depth;
    }
  }

  /** 行容器。 */
  private final VBox rows = new VBox();

  /**
   * 滚动容器：横向也允许滚动（原型 v2.9 的 `.tree{overflow-x:auto}` + 行 `min-width:max-content`）。
   */
  private final FScrollPane scroll = FScrollPane.of(rows).fitToWidth(false);

  /** 根节点（已物化）。 */
  private final List<Item> roots = new ArrayList<>();

  /** 已物化节点索引（路径 → 节点）；未展开目录不在其中。 */
  private final Map<String, Item> byPath = new HashMap<>();

  /** 尚未物化的目录：路径 → 直接子项（建索引后即固定，展开时移除）。 */
  private final Map<String, PendingDir> pendingDirs = new HashMap<>();

  /** 变更标记（只存有标记的路径；未物化文件展开时再取）。 */
  private final Map<String, Mark> marksByPath = new HashMap<>();

  /** 已展开且有子项的目录；用集合代替全树遍历做 allCollapsed / 状态持久化。 */
  private final Set<Item> expandedSet = new HashSet<>();

  /** 已加载过子项的目录（周期刷新时只重扫这些目录，不回到全量遍历）。 */
  private final Set<Item> loadedDirs = new HashSet<>();

  /** 正在后台扫描的目录路径。 */
  private final Set<String> loadingDirs = new HashSet<>();

  /** 尚未处理完的展开路径（父目录还没加载到时先记账）。 */
  private final Set<String> deferredExpanded = new HashSet<>();

  /** 尚未定位到的选中路径（深层文件等目录加载后再选）。 */
  private String deferredSelection = "";

  /** 按需目录加载器：输入目录相对路径，返回直接子项。 */
  private java.util.function.Function<String, List<DirEntry>> directoryLoader;

  /** 执行目录加载器的后台线程池。 */
  private Executor directoryExecutor;

  /** 行图标工厂：只在可见行真正渲染时创建图标。 */
  private java.util.function.Function<Item, Node> iconFactory;

  /** 当前选中项。 */
  private Item selected;

  /** 文件激活回调，与路径选择变化分离，允许重复打开同一文件。 */
  private java.util.function.Consumer<String> onOpen = path -> {};

  /** 在系统资源管理器中显示文件的回调。 */
  private java.util.function.Consumer<String> onOpenInExplorer = path -> {};

  /** 把文件加入当前对话附件的回调。 */
  private java.util.function.Consumer<String> onAttachToConversation = path -> {};

  /** 脚本文件判定：为 true 的文件行右键显示 Run。 */
  private java.util.function.Predicate<String> scriptChecker = name -> false;

  /** 外部运行脚本回调（参数是树内相对路径）。 */
  private java.util.function.Consumer<String> onRunScript = path -> {};

  /** 内部运行脚本回调（抽屉 Console 执行，参数是树内相对路径）。 */
  private java.util.function.Consumer<String> onRunScriptInternal = path -> {};

  /** 树内相对路径 → 磁盘绝对路径（拖拽时写进剪贴板）；未设置时只有绝对路径能拖。 */
  private java.util.function.Function<String, Path> pathResolver;

  /** 剪贴板 / 系统剪贴板状态变化后的刷新由调用方触发；这里只清记录与压暗。 */
  /** 内部剪贴板镜像：与系统剪贴板里的文件剪贴板保持同步，并额外记录剪切的移动语义。 */
  private FileClipboard clipboard = FileClipboard.EMPTY;

  /** 粘贴回调：由工作台在后台执行实际的复制 / 移动。 */
  private java.util.function.Consumer<PasteRequest> onPaste = request -> {};

  /** 重命名回调：右键 Rename / F2 触发，由工作台弹对话框并执行重命名。 */
  private java.util.function.Consumer<String> onRename = path -> {};

  /** 删除回调：右键 Delete / Delete 键触发，由工作台弹确认框并执行永久删除。 */
  private java.util.function.Consumer<String> onDelete = path -> {};

  /** 新建文件回调：参数是目标目录相对路径（空串表示工作区根）。 */
  private java.util.function.Consumer<String> onNewFile = targetDir -> {};

  /** 新建文件夹回调：参数是目标目录相对路径（空串表示工作区根）。 */
  private java.util.function.Consumer<String> onNewFolder = targetDir -> {};

  /** 加入 .gitignore 回调：右键文件或目录行触发，参数是树内相对路径。 */
  private java.util.function.Consumer<String> onAddToGitignore = path -> {};

  /** 文件行右键菜单；按行重建内容，同一时间只开一个。 */
  private final FPopover contextMenu = new FPopover().group("file-tree-menu");

  /** 选中路径。 */
  private final ReadOnlyStringWrapper selectedPath = new ReadOnlyStringWrapper("");

  /** 当前可见行。 */
  private final List<RowView> rowViews = new ArrayList<>();

  /** 当前可见项（与行一一对应，键盘导航用）。 */
  private final List<Item> visibleItems = new ArrayList<>();

  /** 可见项（含合并链成员）→ 行视图；合并链中间目录也指向同一行。 */
  private final Map<Item, RowView> rowByItem = new HashMap<>();

  /** 扁平化可见项 / 目录链 / 深度缓冲（刷新时复用，避免每次分配）。 */
  private final List<Item> flatItems = new ArrayList<>();
  private final List<List<Item>> flatChains = new ArrayList<>();
  private final List<Integer> flatDepths = new ArrayList<>();

  /** 批量修改的嵌套深度：大于 0 时抑制刷新。 */
  private int batchDepth;

  /** 空态标签是否正在显示。 */
  private boolean emptyLabelShown;

  /** 展开 / 折叠 / 选中变化后的回调（用于持久化视图状态），可为 null。 */
  private Runnable onStateChanged;

  /** 注册单击文件或 Enter / Space 打开文件动作。 */
  public void setOnOpen(java.util.function.Consumer<String> handler) {
    onOpen = handler == null ? path -> {} : handler;
  }

  /**
   * 注册「在资源管理器中打开」回调。
   *
   * @param handler 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnOpenInExplorer(java.util.function.Consumer<String> handler) {
    onOpenInExplorer = handler == null ? path -> {} : handler;
  }

  /**
   * 注册「添加到当前对话」回调；只对文件行显示该菜单项。
   *
   * @param handler 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnAttachToConversation(java.util.function.Consumer<String> handler) {
    onAttachToConversation = handler == null ? path -> {} : handler;
  }

  /**
   * 设置脚本判定器；返回 true 的文件行右键显示「Run」。
   *
   * @param checker 判定器（参数是文件名，含后缀）；null 表示不显示 Run
   */
  public void setScriptChecker(java.util.function.Predicate<String> checker) {
    scriptChecker = checker == null ? name -> false : checker;
  }

  /**
   * 注册「Run in Console」回调，在应用抽屉控制台内部运行脚本文件。
   *
   * @param handler 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnRunScriptInternal(java.util.function.Consumer<String> handler) {
    onRunScriptInternal = handler == null ? path -> {} : handler;
  }

  /**
   * 注册「Run Externally」回调，在外部窗口运行脚本文件。
   *
   * @param handler 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnRunScript(java.util.function.Consumer<String> handler) {
    onRunScript = handler == null ? path -> {} : handler;
  }

  /**
   * 注册粘贴回调：右键菜单 / Ctrl+V 触发粘贴时调用。
   *
   * @param handler 回调；null 表示不处理
   */
  public void setOnPaste(java.util.function.Consumer<PasteRequest> handler) {
    onPaste = handler == null ? request -> {} : handler;
  }

  /**
   * 注册重命名回调：右键 Rename 或 F2 触发，由调用方弹对话框并执行重命名。
   *
   * @param handler 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnRename(java.util.function.Consumer<String> handler) {
    onRename = handler == null ? path -> {} : handler;
  }

  /**
   * 注册删除回调：右键菜单 Delete… 或聚焦行按 Delete 键触发，由调用方弹确认框并执行删除。
   *
   * @param handler 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnDelete(java.util.function.Consumer<String> handler) {
    onDelete = handler == null ? path -> {} : handler;
  }

  /**
   * 注册新建文件回调：右键 New File… 触发，参数是目标目录的树内相对路径（空串表示工作区根）。
   *
   * @param handler 回调；null 表示不处理
   */
  public void setOnNewFile(java.util.function.Consumer<String> handler) {
    onNewFile = handler == null ? targetDir -> {} : handler;
  }

  /**
   * 注册新建文件夹回调：右键 New Folder… 触发，参数是目标目录的树内相对路径（空串表示工作区根）。
   *
   * @param handler 回调；null 表示不处理
   */
  public void setOnNewFolder(java.util.function.Consumer<String> handler) {
    onNewFolder = handler == null ? targetDir -> {} : handler;
  }

  /**
   * 注册「加入 .gitignore」回调；文件与目录行右键都显示该菜单项。
   *
   * @param handler 回调（参数是树内相对路径）；null 表示不处理
   */
  public void setOnAddToGitignore(java.util.function.Consumer<String> handler) {
    onAddToGitignore = handler == null ? path -> {} : handler;
  }

  /**
   * 当前剪贴板中的源路径（空列表表示剪贴板为空）。
   *
   * @return 树内相对路径
   */
  public List<String> clipboardPaths() {
    return clipboard.paths();
  }

  /**
   * 剪贴板是否为剪切（粘贴后移动）。
   *
   * @return true 表示剪切
   */
  public boolean clipboardCut() {
    return clipboard.cut() && !clipboard.isEmpty();
  }

  /**
   * 清空剪贴板并取消剪切行的压暗（剪切粘贴成功后由调用方调用）；写入过系统剪贴板时一并清掉，
   * 避免资源管理器继续显示一批已不存在的剪切文件。
   */
  public void clearClipboard() {
    boolean synced = clipboard.systemSynced();
    if (clipboard.isEmpty()) {
      return;
    }
    clipboard = FileClipboard.EMPTY;
    if (synced) {
      clearSystemClipboard();
    }
    refresh();
  }

  /**
   * 注册树内相对路径 → 绝对路径的解析器，供「从文件树拖文件到输入器」使用。
   *
   * <p>不设置时只有本身就是绝对路径的条目可以拖出。</p>
   *
   * @param resolver 解析器；null 表示只用绝对路径
   * @return this
   */
  public FFileTree setPathResolver(java.util.function.Function<String, Path> resolver) {
    pathResolver = resolver;
    return this;
  }

  /**
   * 注册视图状态变化回调：目录展开收起或选中项变化时触发。
   *
   * <p>只在用户操作（点击、键盘、公开方法）后触发，批量装载与 {@link #refresh()} 不触发，
   * 避免 Git 每几秒的染色刷新把状态写盘。</p>
   *
   * @param callback 回调，null 表示不监听
   * @return this
   */
  public FFileTree setOnStateChanged(Runnable callback) {
    onStateChanged = callback;
    return this;
  }

  /** 触发状态变化回调（批量装载期间不触发，避免恢复记忆时反向写盘）。 */
  private void fireStateChanged() {
    if (onStateChanged != null && batchDepth == 0) {
      onStateChanged.run();
    }
  }

  /**
   * 恢复滚动位置（不重建行）。
   *
   * @param horizontal 横向比例 0–1
   * @param vertical   纵向比例 0–1
   * @return this
   */
  public FFileTree scrollTo(double horizontal, double vertical) {
    scroll.setHvalue(horizontal);
    scroll.setVvalue(vertical);
    return this;
  }

  /**
   * 当前处于展开状态的目录路径。
   *
   * @return 路径列表（按 / 分隔）
   */
  public List<String> expandedPaths() {
    List<String> paths = new ArrayList<>(expandedSet.size());
    for (Item item : expandedSet) {
      paths.add(item.path());
    }
    return paths;
  }

  /**
   * 构造。
   */
  public FFileTree() {
    getStyleClass().add("f-file-tree");
    setSpacing(0);
    setMinHeight(80);
    setPrefHeight(220);
    // 空白处可持焦点：选中清空后 Ctrl+V 仍能把外部文件粘贴到工作区根。
    setFocusTraversable(true);
    rows.getStyleClass().add("f-tree-rows");
    rows.setFillWidth(true);
    // fitToWidth(true) + 行内容自然撑出的 minWidth：内容比视口窄时 ScrollPane 把行撑满视口
    // （悬停 / 选中底色整行都是），内容更宽时 VBox 的 minWidth 顶住视口并出现横向滚动条。
    // 不能反过来把 rows.minWidth 绑到 viewportBounds 宽度：拖宽度时绑定值滞后一帧——旧视口宽
    // 比新视口宽，ScrollPane 误判内容溢出，每拖一步就闪一下底部横向滚动条。
    scroll.fitToWidth(true);
    VBox.setVgrow(scroll, Priority.ALWAYS);
    getChildren().add(scroll);
    // 行以外（空白处）右键：新建文件 / 文件夹到工作区根；有可粘贴内容时再给粘贴入口。
    setOnContextMenuRequested(event -> {
      if (event.isConsumed()) {
        return;
      }
      contextMenu.hide();
      contextMenu.clear();
      contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_NEW_FILE), null,
          () -> onNewFile.accept(""));
      contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_NEW_FOLDER), null,
          () -> onNewFolder.accept(""));
      if (hasPasteSource()) {
        contextMenu.addSeparator();
        contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_PASTE), null, () -> pasteTo(""))
            .shortcut("Ctrl+V");
      }
      contextMenu.showAt(this, event.getScreenX(), event.getScreenY());
      event.consume();
    });
    // 文件树级快捷键：焦点在树上（不在某一行）时也能 Ctrl+V 粘贴，Esc 清空当前选中。
    addEventFilter(KeyEvent.KEY_PRESSED, event -> {
      if (event.isShortcutDown() && !event.isShiftDown() && !event.isAltDown()) {
        if (isRowTarget(event.getTarget())) {
          return; // 行内快捷键由行自己的处理器按该行条目执行
        }
        switch (event.getCode()) {
          case C -> {
            if (selected != null) {
              copyItem(selected);
              event.consume();
            }
          }
          case X -> {
            if (selected != null) {
              cutItem(selected);
              event.consume();
            }
          }
          case V -> {
            pasteIntoSelectedOrRoot();
            event.consume();
          }
          default -> {
          }
        }
        return;
      }
      if (event.getCode() == KeyCode.ESCAPE && selected != null) {
        clearSelection();
        event.consume();
      }
    });
    // 单击行以外空白区域清空选中；滚动条上的点击不算空白。
    addEventFilter(MouseEvent.MOUSE_CLICKED, event -> {
      if (event.getButton() != MouseButton.PRIMARY || event.getClickCount() != 1) {
        return;
      }
      if (isRowOrScrollbarTarget(event.getTarget())) {
        return;
      }
      if (selected != null) {
        clearSelection();
      }
      requestFocus();
    });
  }

  /** 点击 / 按键目标是否位于文件行内。 */
  private static boolean isRowTarget(Object target) {
    if (!(target instanceof Node node)) {
      return false;
    }
    for (Node current = node; current != null; current = current.getParent()) {
      if (current.getStyleClass().contains("f-tree-row")) {
        return true;
      }
    }
    return false;
  }

  /** 点击目标是否位于文件行或滚动条内（点击行保持选中，点击空白才清空）。 */
  private static boolean isRowOrScrollbarTarget(Object target) {
    if (!(target instanceof Node node)) {
      return false;
    }
    for (Node current = node; current != null; current = current.getParent()) {
      if (current.getStyleClass().contains("f-tree-row")
          || current.getStyleClass().contains("scroll-bar")) {
        return true;
      }
    }
    return false;
  }

  /**
   * 批量修改期间抑制逐条刷新，结束后统一刷一次（可嵌套）。
   *
   * @param work 批量操作
   * @return this
   */
  public FFileTree batch(Runnable work) {
    batchDepth++;
    try {
      if (work != null) {
        work.run();
      }
    } finally {
      batchDepth--;
    }
    if (batchDepth == 0) {
      refresh();
    }
    return this;
  }

  /**
   * 行图标工厂。
   *
   * <p>只在行真正渲染时调用；返回 null 表示该行不显示图标。</p>
   *
   * @param factory 图标工厂，可为 null
   * @return this
   */
  public FFileTree setIconFactory(java.util.function.Function<Item, Node> factory) {
    iconFactory = factory;
    refresh();
    return this;
  }

  /**
   * 目录按需加载：浅扫描只给顶层，展开未加载目录时把扫描任务丢到后台线程。
   *
   * @param loader   目录相对路径 → 直接子项；null 表示关闭按需加载
   * @param executor 执行扫描的线程池
   * @return this
   */
  public FFileTree setDirectoryLoader(java.util.function.Function<String, List<DirEntry>> loader,
                                      Executor executor) {
    directoryLoader = loader;
    directoryExecutor = executor;
    return this;
  }

  /**
   * 已加载子项的目录路径（周期刷新只重扫这些目录）。
   *
   * @return 路径列表
   */
  public List<String> loadedDirectoryPaths() {
    List<String> paths = new ArrayList<>(loadedDirs.size());
    for (Item item : loadedDirs) {
      paths.add(item.path());
    }
    return paths;
  }

  /**
   * 用最新扫描结果替换某个已加载目录的子项；保留同名节点的图标 / 展开态。
   *
   * <p>周期刷新时目录内容通常没变，此时只确认加载状态，不重建行。</p>
   *
   * @param path    目录相对路径
   * @param entries 直接子项（null 视为空）
   * @return this
   */
  public FFileTree setChildren(String path, List<DirEntry> entries) {
    boolean changed;
    batchDepth++;
    try {
      changed = replaceChildren(path, entries);
    } finally {
      batchDepth--;
    }
    if (changed) {
      refresh();
    }
    return this;
  }

  /**
   * 一次替换多个已加载目录的子项，全部处理完只刷新一次。
   *
   * <p>
   * 周期刷新会为每个已展开目录回填扫描结果；逐个调用 {@link #setChildren(String, List)}
   * 会在 FX 线程上重复扁平化可见行 N 次。工作台统一走这个入口，内容没变的目录直接跳过。
   * </p>
   *
   * @param listings 目录相对路径 → 直接子项
   * @return this
   */
  public FFileTree setChildren(Map<String, List<DirEntry>> listings) {
    if (listings == null || listings.isEmpty()) {
      return this;
    }
    boolean changed = false;
    batchDepth++;
    try {
      for (Map.Entry<String, List<DirEntry>> entry : listings.entrySet()) {
        changed |= replaceChildren(entry.getKey(), entry.getValue());
      }
    } finally {
      batchDepth--;
    }
    if (changed) {
      refresh();
    }
    return this;
  }

  /**
   * 替换一个目录的子项，返回是否真的改动了模型。
   *
   * @param path    目录相对路径
   * @param entries 直接子项（null 视为空）
   * @return 目录不存在或内容完全一致时为 {@code false}
   */
  private boolean replaceChildren(String path, List<DirEntry> entries) {
    Item dir = byPath.get(normalize(path));
    if (dir == null || !dir.directory) {
      return false;
    }
    pendingDirs.remove(dir.path());
    loadedDirs.add(dir);
    if (sameChildren(dir.children, entries)) {
      // 内容没变：保留节点与行，只确保后续展开仍能读到子项。
      return false;
    }
    Map<String, Item> oldByName = new HashMap<>();
    if (dir.children != null) {
      for (Item child : dir.children) {
        oldByName.put(child.name, child);
      }
    }
    List<Item> fresh = new ArrayList<>(entries == null ? 0 : entries.size());
    Set<Item> reused = new HashSet<>();
    if (entries != null) {
      for (DirEntry entry : entries) {
        Item existing = oldByName.get(entry.name());
        if (existing != null && existing.directory == entry.directory()) {
          fresh.add(existing);
          reused.add(existing);
        } else {
          Item created = new Item(this, entry.name(), dir, entry.directory());
          if (!entry.directory()) {
            created.mark = marksByPath.getOrDefault(created.path(), Mark.NONE);
          }
          byPath.put(created.path(), created);
          fresh.add(created);
        }
      }
    }
    if (dir.children != null) {
      for (Item child : dir.children) {
        if (!reused.contains(child)) {
          removeSubtree(child);
        }
      }
    }
    dir.children = fresh;
    if (dir.expanded && !fresh.isEmpty()) {
      expandedSet.add(dir);
    } else {
      expandedSet.remove(dir);
    }
    resolveDeferred();
    return true;
  }

  /** 扫描结果与当前子项是否同名、同类型且同顺序。 */
  private static boolean sameChildren(List<Item> current, List<DirEntry> entries) {
    if (current == null) {
      return false;
    }
    int size = entries == null ? 0 : entries.size();
    if (current.size() != size) {
      return false;
    }
    for (int index = 0; index < size; index++) {
      Item item = current.get(index);
      DirEntry entry = entries.get(index);
      if (!item.name.equals(entry.name()) || item.directory != entry.directory()) {
        return false;
      }
    }
    return true;
  }

  /**
   * 装载整个工作区：只物化顶层，深层按展开需要生成节点。
   *
   * @param files    文件路径
   * @param marks    与 files 对应的标记（长度不足按无标记）
   * @param folders  目录路径（含空目录）
   * @param expanded 需要展开的目录；null 表示全部折叠
   * @param selected 要选中的文件；null 表示清空选择
   * @return this
   */
  public FFileTree setWorkspace(List<String> files, List<Mark> marks, List<String> folders,
                                List<String> expanded, String selected) {
    return setWorkspace(files, marks, folders, expanded, selected, false);
  }

  /**
   * 装载整个工作区：{@code lazyDirectories} 为真时目录子项交给 {@link #setDirectoryLoader}。
   *
   * @param files            文件路径（浅扫描时只有顶层）
   * @param marks            与 files 对应的标记（长度不足按无标记）
   * @param folders          目录路径（浅扫描时只有顶层）
   * @param expanded         需要展开的目录；null 表示全部折叠
   * @param selected         要选中的文件；null 表示清空选择
   * @param lazyDirectories  是否按需加载目录子项
   * @return this
   */
  public FFileTree setWorkspace(List<String> files, List<Mark> marks, List<String> folders,
                                List<String> expanded, String selected,
                                boolean lazyDirectories) {
    batch(() -> {
      clearData();
      indexWorkspace(files, marks, folders);
      if (lazyDirectories) {
        for (PendingDir pending : pendingDirs.values()) {
          pending.loaded = false;
        }
      }
      materializeRoots();
      if (expanded != null) {
        for (String path : expanded) {
          Item item = ensurePath(normalize(path));
          if (item != null && item.directory) {
            setExpandedState(item, true);
          } else {
            deferredExpanded.add(normalize(path));
          }
        }
      }
      selectItem(null);
    });
    if (selected != null && !selected.isBlank()) {
      select(selected);
    }
    return this;
  }

  /**
   * 添加文件（自动补齐目录，默认无标记）。
   *
   * @param path 相对路径（/ 或 \ 分隔）
   * @return 文件节点（路径非法时返回 null）
   */
  public Item addFile(String path) {
    return addFile(path, Mark.NONE);
  }

  /**
   * 添加文件（自动补齐目录）。
   *
   * @param path 相对路径
   * @param mark 变更标记
   * @return 文件节点（路径非法时返回 null）
   */
  public Item addFile(String path, Mark mark) {
    String normalized = normalize(path);
    if (normalized.isEmpty()) {
      return null;
    }
    // 懒索引混用时先物化，手工装树规模有限，保持旧语义
    if (!pendingDirs.isEmpty()) {
      materializeAll();
    }
    String[] segments = normalized.split("/");
    List<Item> siblings = roots;
    Item current = null;
    for (int index = 0; index < segments.length; index++) {
      boolean last = index == segments.length - 1;
      Item item = childByName(siblings, segments[index]);
      if (item == null) {
        item = new Item(this, segments[index], current, !last);
        siblings.add(item);
        byPath.put(item.path(), item);
      }
      if (last) {
        item.directory = false;
        item.mark = mark == null ? Mark.NONE : mark;
      }
      current = item;
      if (!last && item.children == null) {
        item.children = new ArrayList<>();
      }
      siblings = item.children;
    }
    refresh();
    return current;
  }

  /**
   * 批量添加文件：期间不逐条刷新，结束后统一刷一次。
   *
   * @param paths 相对路径
   * @param marks 与 paths 对应的标记；长度不足时按无标记处理
   * @return this
   */
  public FFileTree addFiles(List<String> paths, List<Mark> marks) {
    return batch(() -> {
      for (int index = 0; index < paths.size(); index++) {
        Mark mark = marks != null && index < marks.size() ? marks.get(index) : Mark.NONE;
        addFile(paths.get(index), mark);
      }
    });
  }

  /**
   * 添加目录（自动补齐上级目录）。
   *
   * @param path 相对路径
   * @return 目录节点（路径非法时返回 null）
   */
  public Item addFolder(String path) {
    String normalized = normalize(path);
    if (normalized.isEmpty()) {
      return null;
    }
    if (!pendingDirs.isEmpty()) {
      materializeAll();
    }
    String[] segments = normalized.split("/");
    List<Item> siblings = roots;
    Item current = null;
    for (String segment : segments) {
      Item item = childByName(siblings, segment);
      if (item == null) {
        item = new Item(this, segment, current, true);
        siblings.add(item);
        byPath.put(item.path(), item);
      }
      item.directory = true;
      current = item;
      if (item.children == null) {
        item.children = new ArrayList<>();
      }
      siblings = item.children;
    }
    refresh();
    return current;
  }

  /**
   * 批量添加目录：期间不逐条刷新，结束后统一刷一次。
   *
   * @param paths 相对目录路径
   * @return this
   */
  public FFileTree addFolders(List<String> paths) {
    if (paths == null || paths.isEmpty()) {
      return this;
    }
    return batch(() -> {
      for (String path : paths) {
        addFolder(path);
      }
    });
  }

  /**
   * 只更新文件标记：不改目录结构，可见行原地换样式。
   *
   * @param marks 相对路径 → 标记
   * @return this
   */
  public FFileTree applyMarks(Map<String, Mark> marks) {
    marksByPath.clear();
    if (marks != null) {
      marks.forEach((path, mark) -> {
        if (path != null && mark != null && mark != Mark.NONE) {
          marksByPath.put(normalize(path), mark);
        }
      });
    }
    for (Item item : byPath.values()) {
      if (!item.directory) {
        item.mark = marksByPath.getOrDefault(item.path(), Mark.NONE);
      }
    }
    refresh();
    return this;
  }

  /**
   * 同层按「目录在前、名称不区分大小写」排序，与资源管理器一致。
   *
   * @return this
   */
  public FFileTree sort() {
    sortItems(roots);
    sortPending();
    refresh();
    return this;
  }

  /** 递归排序已物化层。 */
  private static void sortItems(List<Item> items) {
    items.sort(FFileTree::compareItems);
    for (Item item : items) {
      if (item.directory && item.children != null) {
        sortItems(item.children);
      }
    }
  }

  /** 目录优先、名称不区分大小写。 */
  private static int compareItems(Item left, Item right) {
    if (left.directory != right.directory) {
      return left.directory ? -1 : 1;
    }
    return String.CASE_INSENSITIVE_ORDER.compare(left.name, right.name);
  }

  /** 文件列表刷新前保存的目录展开、选择、滚动状态。 */
  public record ViewState(java.util.Map<String, Boolean> expanded, String selectedPath,
                          double horizontal, double vertical) {}

  /** 记录当前视图状态：只遍历展开集合（未物化目录必然收起）。 */
  public ViewState captureViewState() {
    Map<String, Boolean> expanded = new HashMap<>(expandedSet.size());
    for (Item item : expandedSet) {
      expanded.put(item.path(), true);
    }
    return new ViewState(Map.copyOf(expanded), selectedPath(), scroll.getHvalue(), scroll.getVvalue());
  }

  /** 恢复已有目录状态；已删除的选择清空。 */
  public void restoreViewState(ViewState state) {
    state.expanded().forEach((path, expanded) -> {
      Item item = ensurePath(normalize(path));
      if (item != null && item.directory) {
        setExpandedState(item, expanded);
      } else if (item == null && expanded) {
        deferredExpanded.add(normalize(path));
      }
    });
    Item item = ensurePath(normalize(state.selectedPath()));
    selectItem(item);
    refresh();
    scrollTo(state.horizontal(), state.vertical());
  }

  /**
   * 清空。
   *
   * @return this
   */
  public FFileTree clear() {
    clearData();
    refresh();
    return this;
  }

  /** 清空所有结构数据（不刷新）。 */
  private void clearData() {
    roots.clear();
    byPath.clear();
    pendingDirs.clear();
    marksByPath.clear();
    expandedSet.clear();
    loadedDirs.clear();
    loadingDirs.clear();
    deferredExpanded.clear();
    deferredSelection = "";
    selected = null;
    selectedPath.set("");
  }

  /**
   * 展开 / 收起指定路径。
   *
   * @param path  路径
   * @param value true 表示展开
   * @return this
   */
  public FFileTree expanded(String path, boolean value) {
    Item item = ensurePath(normalize(path));
    if (item != null && item.directory) {
      setExpandedState(item, value);
      refresh();
      fireStateChanged();
    }
    return this;
  }

  /**
   * 全部展开（预览场景用；懒索引会被整体物化）。
   *
   * @return this
   */
  public FFileTree expandAll() {
    for (Item root : roots) {
      materializeRecursive(root);
    }
    for (Item root : roots) {
      expandRecursive(root);
    }
    refresh();
    fireStateChanged();
    return this;
  }

  /**
   * 全部收起（根目录保持可见）。
   *
   * @return this
   */
  public FFileTree collapseAll() {
    List<Item> snapshot = new ArrayList<>(expandedSet);
    for (Item item : snapshot) {
      setExpandedState(item, false);
    }
    refresh();
    fireStateChanged();
    return this;
  }

  /**
   * 是否所有有子节点的目录都已收起（只看看得见的行）。
   *
   * <p>收起某个上级目录时，下级的展开态会被保留以便再次展开时复原；那些挂在收起目录里、
   * 当前一行都画不出来的展开项不算「展开」——否则树看上去已经全折叠，工具条按钮却仍可用。</p>
   *
   * @return true 表示画面上没有仍处于展开状态且带子节点的目录
   */
  public boolean allCollapsed() {
    for (RowView view : rowViews) {
      Item item = view.item;
      if (item.directory && item.hasChildren() && isChainExpanded(view.chain)) {
        return false;
      }
    }
    return true;
  }

  /**
   * 是否所有有子节点的目录都已展开（懒索引会先整体物化）。
   *
   * @return true 表示没有仍处于收起状态且有子节点的目录
   */
  public boolean allExpanded() {
    for (Item root : roots) {
      materializeRecursive(root);
    }
    for (Item root : roots) {
      if (!allExpanded(root)) {
        return false;
      }
    }
    return true;
  }

  /** 递归判断单个节点及其子节点是否全部展开。 */
  private static boolean allExpanded(Item item) {
    if (!item.directory) {
      return true;
    }
    boolean hasChildren = item.children != null && !item.children.isEmpty();
    if (hasChildren && !item.expanded) {
      return false;
    }
    if (item.children != null) {
      for (Item child : item.children) {
        if (!allExpanded(child)) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * 选中指定路径。
   *
   * @param path 路径
   * @return this
   */
  public FFileTree select(String path) {
    if (path == null || path.isBlank()) {
      selectItem(null);
      refresh();
      return this;
    }
    Item item = ensurePath(normalize(path));
    if (item != null && !item.directory) {
      selectItem(item);
      refresh();
      fireStateChanged();
    } else if (item == null && directoryLoader != null) {
      // 深层文件所在的目录可能还在后台扫描，先记账，加载完成后补选
      deferredSelection = normalize(path);
    }
    return this;
  }

  /**
   * 当前选中路径（空串表示未选）。
   *
   * @return 路径属性
   */
  public ReadOnlyStringProperty selectedPathProperty() {
    return selectedPath.getReadOnlyProperty();
  }

  /**
   * 当前选中路径。
   *
   * @return 路径
   */
  public String selectedPath() {
    return selectedPath.get();
  }

  /** 清空选中状态（点击空白或按 Esc 时调用），不改变展开状态。 */
  public void clearSelection() {
    deferredSelection = "";
    if (selected == null && selectedPath.get().isEmpty()) {
      return;
    }
    selectItem(null);
    fireStateChanged();
  }

  /**
   * 根节点（只读）。
   *
   * @return 根节点
   */
  public List<Item> roots() {
    return Collections.unmodifiableList(roots);
  }

  /**
   * 当前可见行数（不含空态）。
   *
   * @return 行数
   */
  public int visibleRowCount() {
    return rowViews.size();
  }

  /**
   * 刷新可见行：与上一次的可见序列做前后缀 diff，只重建中间变化段。
   */
  public void refresh() {
    if (batchDepth > 0) {
      return;
    }
    if (roots.isEmpty()) {
      showEmptyState();
      return;
    }
    if (emptyLabelShown) {
      rows.getChildren().clear();
      emptyLabelShown = false;
    }

    flatItems.clear();
    flatChains.clear();
    flatDepths.clear();
    for (Item root : roots) {
      collectRootRow(root);
    }

    int oldSize = rowViews.size();
    int newSize = flatItems.size();
    int limit = Math.min(oldSize, newSize);
    int prefix = 0;
    while (prefix < limit && sameDisplayRow(rowViews.get(prefix), prefix)) {
      prefix++;
    }
    int suffix = 0;
    while (suffix < limit - prefix
        && sameDisplayRow(rowViews.get(oldSize - 1 - suffix), newSize - 1 - suffix)) {
      suffix++;
    }

    // 中间段整体替换：公共前后缀的行保持节点身份，不重新挂监听器
    rows.getChildren().subList(prefix, oldSize - suffix).clear();
    rowViews.subList(prefix, oldSize - suffix).clear();
    for (int index = prefix; index < newSize - suffix; index++) {
      RowView view = createRow(flatChains.get(index), flatDepths.get(index));
      rows.getChildren().add(index, view.root);
      rowViews.add(index, view);
    }

    // 公共行只更新状态（标记 / 箭头 / 选中），不重建
    for (int index = 0; index < prefix; index++) {
      updateRow(rowViews.get(index));
    }
    for (int index = newSize - suffix; index < newSize; index++) {
      updateRow(rowViews.get(index));
    }

    visibleItems.clear();
    rowByItem.clear();
    for (RowView view : rowViews) {
      visibleItems.add(view.item);
      for (Item member : view.chain) {
        rowByItem.put(member, view);
      }
    }
    if (selected != null) {
      RowView selectedView = rowByItem.get(selected);
      if (selectedView != null && selectedView.item != selected) {
        selected = selectedView.item;
        selectedPath.set(selected.path());
      }
    }
    applySelection();
  }

  /** 可见行与新的扁平序列在目标、深度和整条目录链上是否一致。 */
  private boolean sameDisplayRow(RowView view, int index) {
    if (view.item != flatItems.get(index) || view.depth != flatDepths.get(index)) {
      return false;
    }
    List<Item> chain = flatChains.get(index);
    if (view.chain.size() != chain.size()) {
      return false;
    }
    for (int member = 0; member < chain.size(); member++) {
      if (view.chain.get(member) != chain.get(member)) {
        return false;
      }
    }
    return true;
  }

  /** 空态：一行提示。 */
  private void showEmptyState() {
    if (!emptyLabelShown) {
      rows.getChildren().clear();
      Label empty = new Label(FxStrings.get(FxStrings.Keys.NO_FILES));
      empty.getStyleClass().add("f-tree-empty");
      rows.getChildren().add(empty);
      emptyLabelShown = true;
    }
    rowViews.clear();
    visibleItems.clear();
    rowByItem.clear();
  }

  /** 顶层目录保持独立显示，不参与紧凑合并。 */
  private void collectRootRow(Item root) {
    addDisplayRow(List.of(root), 0);
    if (root.directory && root.expanded) {
      materialize(root);
      if (root.children != null) {
        for (Item child : root.children) {
          collectChainRow(child, 1);
        }
      }
    }
  }

  /** 将连续的单子目录链合并成一行；折叠时只占一行，不展示末端子项。 */
  private void collectChainRow(Item start, int depth) {
    List<Item> chain = buildDisplayChain(start);
    if (chain.size() > 1 && chain.get(0).expanded && !isChainExpanded(chain)) {
      // 懒加载补出单子目录后，沿用了用户刚展开的父链状态，自动把整条链打开。
      for (Item member : chain) {
        if (member.directory && !member.expanded) {
          setExpandedState(member, true);
        }
      }
    }
    List<Item> snapshot = List.copyOf(chain);
    addDisplayRow(snapshot, depth);
    Item leaf = snapshot.get(snapshot.size() - 1);
    if (leaf.directory && isChainExpanded(snapshot)) {
      materialize(leaf);
      if (leaf.children != null) {
        for (Item child : leaf.children) {
          collectChainRow(child, depth + 1);
        }
      }
    }
  }

  /** 添加一条可见显示行（链尾是实际交互目标）。 */
  private void addDisplayRow(List<Item> chain, int depth) {
    flatChains.add(chain);
    flatItems.add(chain.get(chain.size() - 1));
    flatDepths.add(depth);
  }

  /** 从 start 开始沿「唯一子项且为目录」向下延伸，得到紧凑目录链。 */
  private List<Item> buildDisplayChain(Item start) {
    List<Item> chain = new ArrayList<>();
    chain.add(start);
    Item current = start;
    while (current.directory) {
      Item next = soleKnownDirectoryChild(current);
      if (next == null) {
        break;
      }
      chain.add(next);
      current = next;
    }
    return chain;
  }

  /**
   * 当前已知子项中是否恰好只有一个目录；懒加载尚未扫描过的目录视为未知，不合并。
   */
  private Item soleKnownDirectoryChild(Item item) {
    if (item.children != null) {
      return item.children.size() == 1 && item.children.get(0).directory
          ? item.children.get(0) : null;
    }
    PendingDir pending = pendingDirs.get(item.path());
    if (pending == null || !pending.loaded || pending.children.size() != 1) {
      return null;
    }
    Child only = pending.children.get(0);
    if (!only.directory) {
      return null;
    }
    materializeForDisplay(item, pending);
    return item.children == null || item.children.isEmpty() ? null : item.children.get(0);
  }

  /** 仅为显示紧凑链而物化已知目录的子项，不登记进 loadedDirs（尚未展开）。 */
  private void materializeForDisplay(Item item, PendingDir pending) {
    pendingDirs.remove(item.path());
    List<Item> children = new ArrayList<>(pending.children.size());
    for (Child child : pending.children) {
      Item created = new Item(this, child.name, item, child.directory);
      if (!child.directory) {
        created.mark = marksByPath.getOrDefault(created.path(), Mark.NONE);
      }
      children.add(created);
      byPath.put(created.path(), created);
    }
    item.children = children;
  }

  /** 整条目录链都处于展开态时，这一行才显示为展开。 */
  private static boolean isChainExpanded(List<Item> chain) {
    if (chain == null || chain.isEmpty()) {
      return false;
    }
    if (!chain.get(chain.size() - 1).directory) {
      return false;
    }
    for (Item item : chain) {
      if (!item.expanded) {
        return false;
      }
    }
    return true;
  }

  /** 展开或收起整条目录链。 */
  private void setChainExpanded(List<Item> chain, boolean value) {
    if (value) {
      for (Item item : chain) {
        if (item.directory) {
          setExpandedState(item, true);
        }
      }
      return;
    }
    for (int index = chain.size() - 1; index >= 0; index--) {
      Item item = chain.get(index);
      if (item.directory) {
        setExpandedState(item, false);
      }
    }
  }

  /** 切换整条目录链的展开态。 */
  private void toggleChain(List<Item> chain) {
    setChainExpanded(chain, !isChainExpanded(chain));
  }

  /**
   * 建一行：目录箭头、图标、名称、鼠标 / 键盘交互。
   *
   * @param chain 目录链（文件行只有自身）
   * @param depth 深度
   * @return 行视图
   */
  private RowView createRow(List<Item> chain, int depth) {
    Item item = chain.get(chain.size() - 1);
    HBox row = new HBox(6);
    row.getStyleClass().add("f-tree-row");
    row.setAlignment(Pos.CENTER_LEFT);
    row.setMinHeight(ROW_HEIGHT);
    row.setPrefHeight(ROW_HEIGHT);
    row.setMaxHeight(ROW_HEIGHT);
    // 右内边距 12：与纵向滚动条（贴面板内缘）留出呼吸；命中带只有 4px，不会压到文字
    row.setPadding(new Insets(0, 12, 0, 6 + depth * INDENT));
    row.pseudoClassStateChanged(SELECTED, item == selected);
    // 文件 / 目录行仅保留 hover 与选中背景，不接入通用 pressed 底色（UI_DESIGN §4）。

    StackPane twist = new StackPane();
    twist.getStyleClass().add("f-tree-twist");
    twist.setMinSize(13, 13);
    twist.setPrefSize(13, 13);
    twist.setMaxSize(13, 13);
    SVGPath arrow = new SVGPath();
    arrow.setContent("M0 0 L4 4 L0 8");
    arrow.getStyleClass().add("f-tree-arrow");
    arrow.setFill(javafx.scene.paint.Color.TRANSPARENT);
    arrow.setStrokeWidth(1.2);
    arrow.setMouseTransparent(true);
    twist.getChildren().add(arrow);
    row.getChildren().add(twist);

    Node rowIcon = item.icon;
    if (rowIcon == null && iconFactory != null) {
      rowIcon = iconFactory.apply(item);
    }
    if (rowIcon != null) {
      StackPane icon = new StackPane(rowIcon);
      icon.getStyleClass().add("f-tree-icon");
      icon.setMinSize(16, 16);
      icon.setPrefSize(16, 16);
      icon.setMaxSize(16, 16);
      row.getChildren().add(icon);
    }

    Label name = new Label(chainLabel(chain));
    name.getStyleClass().add("f-tree-name");
    // 横向滚动模式下不省略：最小宽度取自身内容宽度，行因此可以撑出视口
    name.setMinWidth(Region.USE_PREF_SIZE);
    name.setMaxWidth(Double.MAX_VALUE);
    if (chain.size() > 1) {
      // 合并行只展示链内片段，悬停时给出从工作区根算起的完整相对路径。
      name.setTooltip(new Tooltip(item.path()));
    }
    HBox.setHgrow(name, Priority.ALWAYS);
    row.getChildren().add(name);

    RowView view = new RowView(row, arrow, item, chain, depth);
    updateRow(view);

    row.setOnMouseClicked(event -> {
      if (event.getButton() != MouseButton.PRIMARY
          || event.getClickCount() != 1) {
        return;
      }
      row.requestFocus();
      selectItem(item);
      applySelection();
      if (!item.directory) {
        // 单击即打开；双击的第二下忽略，避免同一文件被重复触发。
        onOpen.accept(item.path());
      } else if (item.hasChildren()) {
        // 单击目录（或合并链）即展开 / 收起，不再要求双击。
        toggleChain(chain);
        refresh();
        focusItem(item);
      }
      fireStateChanged();
    });
    row.setOnContextMenuRequested(event -> {
      // 右键先选中目标行，再按屏幕坐标弹菜单；避免操作到上一次选中的文件。
      selectItem(item);
      applySelection();
      showContextMenu(item, row, event.getScreenX(), event.getScreenY());
      event.consume();
    });
    if (!item.directory) {
      // 文件行可以拖出去：落到会话输入器即为待发送附件，落到别处就是一段文件路径文本。
      row.setOnDragDetected(event -> {
        Path target = dragPath(item);
        if (target == null) {
          return;
        }
        Dragboard board = row.startDragAndDrop(TransferMode.COPY);
        board.setContent(fileDragContent(target));
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(javafx.scene.paint.Color.TRANSPARENT);
        board.setDragView(row.snapshot(params, null), 14, 10);
        event.consume();
      });
    }
    // 键盘导航（原型 v2.9 的树操作）：行可获得焦点，焦点即当前行
    row.setFocusTraversable(true);
    row.focusedProperty().addListener((obs, wasFocused, focused) -> {
      if (focused) {
        selectItem(item);
        applySelection();
      }
    });
    row.setOnKeyPressed(event -> {
      if (event.getCode() == KeyCode.F2 && !event.isShortcutDown() && !event.isAltDown()) {
        onRename.accept(item.path());
        event.consume();
        return;
      }
      if (event.getCode() == KeyCode.DELETE
          && !event.isShortcutDown() && !event.isAltDown() && !event.isShiftDown()) {
        onDelete.accept(item.path());
        event.consume();
        return;
      }
      if (event.isShortcutDown() && !event.isShiftDown() && !event.isAltDown()
          && handleClipboardKey(item, event.getCode())) {
        event.consume();
        return;
      }
      if (handleKey(item, event.getCode())) {
        event.consume();
      }
    });
    return view;
  }

  /**
   * 行内剪贴板快捷键：Ctrl+C 复制、Ctrl+X 剪切、Ctrl+V 粘贴（与右键菜单走同一套方法）。
   *
   * @param item 当前焦点行
   * @param code 按键
   * @return true 表示已处理
   */
  private boolean handleClipboardKey(Item item, KeyCode code) {
    switch (code) {
      case C -> copyItem(item);
      case X -> cutItem(item);
      case V -> pasteInto(item);
      default -> {
        return false;
      }
    }
    return true;
  }

  /**
   * Ctrl+V：有选中项时粘贴到其目录（文件进父目录），无选中项时粘贴到工作区根。
   */
  private void pasteIntoSelectedOrRoot() {
    Item target = selected;
    if (target == null) {
      pasteTo("");
    } else {
      pasteInto(target);
    }
  }

  /** 复制条目：写入文件树剪贴板并同步到系统剪贴板（可粘贴到资源管理器）。 */
  private void copyItem(Item item) {
    setClipboard(item, false);
  }

  /** 剪切条目：写入文件树剪贴板并同步到系统剪贴板，对应行压暗，粘贴成功后由调用方清空。 */
  private void cutItem(Item item) {
    setClipboard(item, true);
  }

  /**
   * 更新剪贴板内容并刷新行状态（剪切行压暗 / 取消压暗）。
   *
   * <p>尽量把文件的磁盘绝对路径写入系统剪贴板（与资源管理器共用复制 / 粘贴）；
   * 拿不到绝对路径或系统剪贴板不可用时退化为纯应用内剪贴板。</p>
   */
  private void setClipboard(Item item, boolean cut) {
    String normalized = normalize(item.path());
    if (normalized.isEmpty()) {
      return;
    }
    Path absolute = absolutePath(item);
    List<Path> files = absolute == null ? List.of() : List.of(absolute);
    boolean synced = !files.isEmpty() && ClipboardFiles.write(files);
    clipboard = new FileClipboard(List.of(normalized), files, cut, synced);
    refresh();
  }

  /**
   * 把剪贴板内容粘贴到条目对应目录：目录行粘贴进该目录，文件行粘贴到其父目录。
   */
  private void pasteInto(Item item) {
    pasteTo(item.directory ? item.path() : parentPath(item.path()));
  }

  /**
   * 向指定目录发起粘贴请求。
   *
   * <p>来源优先级：应用内剪贴板仍与系统剪贴板一致 → 沿用应用内的相对路径与剪切标记（剪切即移动）；
   * 否则若系统剪贴板里是外部复制的文件（如资源管理器）→ 按绝对路径复制进来；
   * 两者都为空则忽略。</p>
   */
  private void pasteTo(String targetDir) {
    String target = normalize(targetDir);
    reconcileClipboard();
    FileClipboard current = clipboard;
    if (!current.isEmpty()) {
      onPaste.accept(new PasteRequest(current.paths(), target, current.cut()));
      return;
    }
    List<Path> external = systemClipboardFiles();
    if (external.isEmpty()) {
      return;
    }
    List<String> sources = new ArrayList<>(external.size());
    for (Path path : external) {
      sources.add(path.toString());
    }
    onPaste.accept(new PasteRequest(List.copyOf(sources), target, false));
  }

  /**
   * 是否当前有可粘贴的来源（本树复制 / 剪切的条目，或系统剪贴板里的文件）。
   *
   * @return true 表示 Paste 菜单项应出现
   */
  private boolean hasPasteSource() {
    reconcileClipboard();
    return !clipboard.isEmpty() || !systemClipboardFiles().isEmpty();
  }

  /**
   * 让内部剪贴板镜像与系统剪贴板保持一致：已写入系统剪贴板后，若系统剪贴板被外部内容
   * 替换 / 清空（复制了别处的文件或文字），应用内剪贴板随之作废并取消剪切压暗。
   */
  private void reconcileClipboard() {
    FileClipboard current = clipboard;
    if (current.isEmpty() || !current.systemSynced()) {
      return;
    }
    if (!current.matchesFiles(systemClipboardFiles())) {
      clipboard = FileClipboard.EMPTY;
      refresh();
    }
  }

  /**
   * 读取系统剪贴板里的文件（绝对路径）；没有文件或剪贴板不可用时返回空列表。
   */
  private static List<Path> systemClipboardFiles() {
    return ClipboardFiles.read();
  }

  /** 清空系统剪贴板（仅在内部剪切 / 复制已同步且粘贴完成后调用）。 */
  private static void clearSystemClipboard() {
    ClipboardFiles.clear();
  }

  /** 路径的父目录（顶层条目返回空串，表示工作区根）。 */
  private static String parentPath(String path) {
    String normalized = normalize(path);
    int slash = normalized.lastIndexOf('/');
    return slash < 0 ? "" : normalized.substring(0, slash);
  }

  /**
   * 弹出文件 / 目录右键菜单。
   *
   * <p>“Add to current conversation”只对文件显示；目录可打开所在文件夹，但不能作为附件。</p>
   *
   * @param item    目标节点
   * @param anchor  锚点行
   * @param screenX 屏幕坐标 x
   * @param screenY 屏幕坐标 y
   */
  private void showContextMenu(Item item, Node anchor, double screenX, double screenY) {
    contextMenu.hide();
    contextMenu.clear();
    contextMenu.addTitle(item.name());
    Path absolute = absolutePath(item);
    // 新建：目录行新建到该目录；文件行新建到其父目录。
    String createDir = item.directory ? item.path() : parentDirOf(item.path());
    contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_NEW_FILE), null,
        () -> onNewFile.accept(createDir));
    contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_NEW_FOLDER), null,
        () -> onNewFolder.accept(createDir));
    contextMenu.addSeparator();
    // 复制 / 剪切 / 粘贴 / 重命名固定紧随新建区；粘贴只在有可粘贴内容时出现（不放点了没反应的禁用项）。
    contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_CUT), null, () -> cutItem(item))
        .shortcut("Ctrl+X");
    contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_COPY), null, () -> copyItem(item))
        .shortcut("Ctrl+C");
    if (hasPasteSource()) {
      contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_PASTE), null, () -> pasteInto(item))
          .shortcut("Ctrl+V");
    }
    contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_RENAME), null,
        () -> onRename.accept(item.path())).shortcut("F2");
    contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_DELETE), null,
        () -> onDelete.accept(item.path())).shortcut("Delete");
    contextMenu.addSeparator();
    // 脚本文件区分内部运行（抽屉 Console）与外部运行（独立窗口）；目录与普通文件不显示。
    if (!item.directory && scriptChecker.test(item.name())) {
      contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_RUN_IN_CONSOLE), null,
          () -> onRunScriptInternal.accept(item.path()));
      contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_RUN_EXTERNAL), null,
          () -> onRunScript.accept(item.path()));
      contextMenu.addSeparator();
    }
    contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_COPY_NAME), null,
        () -> FileActions.copy(item.name()));
    if (absolute != null) {
      contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_COPY_PATH), null,
          () -> FileActions.copy(absolute.toString()));
    }
    contextMenu.addItem(I18n.get(I18nKeys.UI_GIT_IGNORE_ADD), null,
        () -> onAddToGitignore.accept(item.path()));
    contextMenu.addSeparator();
    contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_REVEAL), null,
        () -> onOpenInExplorer.accept(item.path()));
    if (!item.directory) {
      contextMenu.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_ATTACH), null,
          () -> onAttachToConversation.accept(item.path()));
    }
    contextMenu.showAt(anchor, screenX, screenY);
  }

  /** 相对路径的父目录相对路径；顶层条目返回空串（工作区根）。 */
  private static String parentDirOf(String path) {
    if (path == null) {
      return "";
    }
    int slash = path.lastIndexOf('/');
    return slash <= 0 ? "" : path.substring(0, slash);
  }

  /**
   * 解析树节点对应的绝对路径，供「复制绝对路径」使用。
   *
   * @param item 目标节点
   * @return 绝对路径；解析不出来时为 {@code null}
   */
  private Path absolutePath(Item item) {
    if (item == null || item.path() == null || item.path().isBlank()) {
      return null;
    }
    if (pathResolver != null) {
      try {
        Path resolved = pathResolver.apply(item.path());
        if (resolved != null && resolved.isAbsolute()) {
          return resolved.normalize();
        }
      } catch (RuntimeException ignored) {
        // 解析失败时继续尝试把路径本身当绝对路径。
      }
    }
    try {
      Path direct = Path.of(item.path());
      return direct.isAbsolute() ? direct.normalize() : null;
    } catch (RuntimeException invalid) {
      return null;
    }
  }

  /**
   * 把树里的文件解析成拖拽用的绝对路径。
   *
   * @param item 文件节点
   * @return 绝对路径；解析不出来（未设置解析器且路径本身是相对路径）时为 {@code null}
   */
  private Path dragPath(Item item) {
    return resolveDragPath(item.path(), pathResolver);
  }

  /**
   * 相对路径 → 拖拽用的绝对路径（包内可见，便于单测）。
   *
   * @param path     树内路径
   * @param resolver 解析器，可为 null
   * @return 绝对路径；解析不出来时为 {@code null}
   */
  static Path resolveDragPath(String path, java.util.function.Function<String, Path> resolver) {
    if (path == null || path.isBlank()) {
      return null;
    }
    if (resolver != null) {
      try {
        Path resolved = resolver.apply(path);
        if (resolved != null && resolved.isAbsolute()) {
          return resolved.normalize();
        }
      } catch (RuntimeException ignored) {
        // 解析失败按「不能拖」处理，不要因为路径问题打断拖拽手势。
      }
    }
    Path direct = Path.of(path);
    return direct.isAbsolute() ? direct.normalize() : null;
  }

  /**
   * 造拖拽内容：文件列表（附件落点靠它）+ 纯文本路径（落到普通输入框时是一段路径）。
   *
   * @param path 绝对路径
   * @return 剪贴板内容
   */
  static ClipboardContent fileDragContent(Path path) {
    ClipboardContent content = new ClipboardContent();
    content.putFiles(List.of(path.toFile()));
    content.putString(path.toString());
    return content;
  }

  /** 合并目录链的显示文本（如 {@code src/main/java}）。 */
  private static String chainLabel(List<Item> chain) {
    if (chain.size() == 1) {
      return chain.get(0).name;
    }
    StringBuilder label = new StringBuilder();
    for (Item item : chain) {
      if (label.length() > 0) {
        label.append('/');
      }
      label.append(item.name);
    }
    return label.toString();
  }

  /** 更新一行的可变状态（标记 / 箭头 / 选中 / 剪切压暗）。 */
  private void updateRow(RowView view) {
    Item item = view.item;
    view.root.pseudoClassStateChanged(SELECTED, item == selected);
    view.root.pseudoClassStateChanged(CUT,
        clipboard.cut() && clipboard.paths().contains(item.path()));
    boolean expandable = item.directory && item.hasChildren();
    view.arrow.setVisible(expandable);
    view.arrow.setRotate(item.directory && isChainExpanded(view.chain) && expandable ? 90 : 0);
    view.root.getStyleClass().removeIf(style -> style.startsWith("f-tree-row-git-"));
    if (item.mark != Mark.NONE) {
      // 与原型一致：不给行加状态字母，只把文件名染色，行宽不会因为标记变化。
      view.root.getStyleClass().add("f-tree-row-git-" + item.mark.suffix);
    }
  }

  /**
   * 物化一个目录的直接子项；未物化或非目录直接返回。
   *
   * @param item 目录节点
   */
  private void materialize(Item item) {
    if (item == null || !item.directory || item.children != null) {
      return;
    }
    PendingDir pending = pendingDirs.get(item.path());
    boolean lazy = directoryLoader != null && directoryExecutor != null;
    if (lazy && (pending == null || !pending.loaded)) {
      // 浅扫描只有顶层索引，深层目录没有 PendingDir；这里必须交给后台扫描，
      // 不能当成空目录直接物化，否则展开路径恢复 / 二级目录展开会永久丢子项。
      requestChildren(item);
      return;
    }
    pendingDirs.remove(item.path());
    List<Item> children = new ArrayList<>(pending == null ? 0 : pending.children.size());
    if (pending != null) {
      for (Child child : pending.children) {
        Item created = new Item(this, child.name, item, child.directory);
        if (!child.directory) {
          created.mark = marksByPath.getOrDefault(created.path(), Mark.NONE);
        }
        children.add(created);
        byPath.put(created.path(), created);
      }
    }
    item.children = children;
    loadedDirs.add(item);
  }

  /** 确保目录子项已就绪：完整索引同步物化，浅扫描丢后台。 */
  private void ensureChildren(Item item) {
    if (item.children != null) {
      // 紧凑链展示可能已提前物化了子项；这里真正展开时才登记进周期刷新集合。
      loadedDirs.add(item);
      return;
    }
    PendingDir pending = pendingDirs.get(item.path());
    if (pending != null && pending.loaded) {
      materialize(item);
      return;
    }
    if (directoryLoader == null || directoryExecutor == null) {
      pendingDirs.remove(item.path());
      item.children = new ArrayList<>();
      loadedDirs.add(item);
      return;
    }
    requestChildren(item);
  }

  /** 后台扫描一个目录，回 FX 线程装行。 */
  private void requestChildren(Item item) {
    String path = item.path();
    if (!loadingDirs.add(path)) {
      return;
    }
    directoryExecutor.execute(() -> {
      List<DirEntry> entries;
      try {
        entries = directoryLoader.apply(path);
      } catch (RuntimeException failure) {
        entries = List.of();
      }
      if (entries == null) {
        entries = List.of();
      }
      final List<DirEntry> result = entries;
      Platform.runLater(() -> installChildren(item, result));
    });
  }

  /** 装载后台扫描结果；目录已被移出树时丢弃结果。 */
  private void installChildren(Item item, List<DirEntry> entries) {
    loadingDirs.remove(item.path());
    if (!isAttached(item)) {
      return;
    }
    if (item.children == null) {
      List<Item> created = new ArrayList<>(entries.size());
      for (DirEntry entry : entries) {
        Item child = new Item(this, entry.name(), item, entry.directory());
        if (!entry.directory()) {
          child.mark = marksByPath.getOrDefault(child.path(), Mark.NONE);
        }
        byPath.put(child.path(), child);
        created.add(child);
      }
      item.children = created;
      loadedDirs.add(item);
    }
    pendingDirs.remove(item.path());
    if (item.expanded && item.hasChildren()) {
      expandedSet.add(item);
    } else {
      expandedSet.remove(item);
    }
    resolveDeferred();
    refresh();
    fireStateChanged();
  }

  /** 节点是否还挂在当前树上（异步结果回来时工作区可能已经切走）。 */
  private boolean isAttached(Item item) {
    if (item.parent == null) {
      return roots.contains(item);
    }
    return item.parent.children != null && item.parent.children.contains(item);
  }

  /** 移除子树在索引 / 展开集合里的残留。 */
  private void removeSubtree(Item item) {
    byPath.remove(item.path());
    expandedSet.remove(item);
    loadedDirs.remove(item);
    if (item.children != null) {
      for (Item child : item.children) {
        removeSubtree(child);
      }
    }
  }

  /** 目录加载完成后重试此前失败的展开 / 选中路径。 */
  private void resolveDeferred() {
    for (Iterator<String> iterator = deferredExpanded.iterator(); iterator.hasNext(); ) {
      String path = iterator.next();
      Item item = ensurePath(path);
      if (item != null && item.directory) {
        iterator.remove();
        setExpandedState(item, true);
      }
    }
    if (!deferredSelection.isEmpty()) {
      Item item = ensurePath(deferredSelection);
      if (item != null && !item.directory) {
        deferredSelection = "";
        selectItem(item);
      }
    }
  }

  /** 物化整棵树（手工 addFile 混用、expandAll、allExpanded 时）。 */
  private void materializeAll() {
    for (Item root : roots) {
      materializeRecursive(root);
    }
  }

  /** 递归物化。 */
  private void materializeRecursive(Item item) {
    materialize(item);
    if (item.children != null) {
      for (Item child : item.children) {
        materializeRecursive(child);
      }
    }
  }

  /** 递归展开已物化层。 */
  private void expandRecursive(Item item) {
    if (item.directory) {
      materialize(item);
      if (item.hasChildren()) {
        setExpandedState(item, true);
      }
      if (item.children != null) {
        for (Item child : item.children) {
          expandRecursive(child);
        }
      }
    }
  }

  /**
   * 展开状态唯一入口：先物化，再维护展开集合（allCollapsed 因此 O(1)）。
   *
   * @param item  目录
   * @param value 展开态
   */
  private void setExpandedState(Item item, boolean value) {
    if (item == null || !item.directory || item.expanded == value) {
      return;
    }
    if (value) {
      ensureChildren(item);
    }
    item.expanded = value;
    if (value && item.hasChildren()) {
      expandedSet.add(item);
    } else {
      expandedSet.remove(item);
    }
  }

  /** 按名称找直接子项。 */
  private static Item childByName(List<Item> items, String name) {
    for (Item item : items) {
      if (item.name.equals(name)) {
        return item;
      }
    }
    return null;
  }

  /**
   * 树键盘操作（原型 v2.9）：↑↓ 逐行、→ 展开或进入首个子级、← 折叠或回父级、
   * Home / End 首尾、Enter / Space 打开文件或切换目录。
   */
  private boolean handleKey(Item item, javafx.scene.input.KeyCode code) {
    int index = visibleItems.indexOf(item);
    if (index < 0 || index >= rowViews.size()) {
      return false;
    }
    RowView view = rowViews.get(index);
    switch (code) {
      case DOWN -> focusAt(index + 1);
      case UP -> focusAt(index - 1);
      case HOME -> focusAt(0);
      case END -> focusAt(visibleItems.size() - 1);
      case RIGHT -> {
        if (item.directory && item.hasChildren()) {
          if (!isChainExpanded(view.chain)) {
            setChainExpanded(view.chain, true);
            refresh();
            focusItem(item);
          } else {
            materialize(item);
            if (item.children != null && !item.children.isEmpty()) {
              focusItem(item.children.get(0));
            }
          }
        }
      }
      case LEFT -> {
        if (item.directory) {
          if (isChainExpanded(view.chain)) {
            setChainExpanded(view.chain, false);
            refresh();
            focusItem(item);
          } else if (!view.chain.isEmpty() && view.chain.get(0).parent != null) {
            focusItem(view.chain.get(0).parent);
          }
        } else if (item.parent != null) {
          focusItem(item.parent);
        }
      }
      case ENTER, SPACE -> {
        if (!item.directory) {
          selectItem(item);
          applySelection();
          onOpen.accept(item.path());
        } else if (item.hasChildren()) {
          toggleChain(view.chain);
          refresh();
          focusItem(item);
        }
      }
      default -> {
        return false;
      }
    }
    fireStateChanged();
    return true;
  }

  /** 聚焦第 n 个可见项。 */
  private void focusAt(int index) {
    if (index >= 0 && index < visibleItems.size()) {
      focusItem(visibleItems.get(index));
    }
  }

  /** 把焦点移到指定项（含合并链成员，统一落到该行链尾）并滚动到可见区域。 */
  private void focusItem(Item item) {
    RowView view = rowByItem.get(item);
    if (view == null) {
      return;
    }
    selectItem(view.item);
    applySelection();
    HBox row = view.root;
    row.requestFocus();
    double rowTop = row.getBoundsInParent().getMinY();
    double rowBottom = rowTop + row.getHeight();
    double contentHeight = rows.getHeight();
    double viewportHeight = scroll.getViewportBounds().getHeight();
    double scrollable = contentHeight - viewportHeight;
    if (scrollable <= 0) {
      return;
    }
    double top = scroll.getVvalue() * scrollable;
    if (rowTop < top) {
      scroll.setVvalue(rowTop / scrollable);
    } else if (rowBottom > top + viewportHeight) {
      scroll.setVvalue((rowBottom - viewportHeight) / scrollable);
    }
  }

  /**
   * 选中（含目录），只更新当前路径与高亮，不触发打开动作。
   *
   * @param item 节点
   */
  private void selectItem(Item item) {
    selected = item;
    selectedPath.set(item == null ? "" : item.path());
    applySelection();
  }

  /** 把选中伪类同步到所有行。 */
  private void applySelection() {
    for (RowView view : rowViews) {
      view.root.pseudoClassStateChanged(SELECTED, view.item == selected);
    }
  }

  /** 按段查找并物化路径上的目录；返回目标节点（不展开）。 */
  private Item ensurePath(String path) {
    if (path == null || path.isEmpty()) {
      return null;
    }
    String[] segments = path.split("/");
    List<Item> siblings = roots;
    Item current = null;
    for (int index = 0; index < segments.length; index++) {
      Item found = childByName(siblings, segments[index]);
      if (found == null) {
        return null;
      }
      current = found;
      if (index < segments.length - 1) {
        if (!current.directory) {
          return null;
        }
        materialize(current);
        if (current.children == null) {
          return null;
        }
        siblings = current.children;
      }
    }
    return current;
  }

  /** 索引工作区路径（不生成节点）。 */
  private void indexWorkspace(List<String> files, List<Mark> marks, List<String> folders) {
    Set<String> seenDirs = new HashSet<>();
    Set<String> seenFiles = new HashSet<>();
    if (folders != null) {
      for (String folder : folders) {
        String normalized = normalize(folder);
        if (!normalized.isEmpty()) {
          indexDirectory(normalized, seenDirs);
        }
      }
    }
    if (files != null) {
      for (int index = 0; index < files.size(); index++) {
        String normalized = normalize(files.get(index));
        if (normalized.isEmpty() || !seenFiles.add(normalized)) {
          continue;
        }
        indexFile(normalized, seenDirs);
        if (marks != null && index < marks.size()) {
          Mark mark = marks.get(index);
          if (mark != null && mark != Mark.NONE) {
            marksByPath.put(normalized, mark);
          }
        }
      }
    }
    sortPending();
  }

  /** 目录路径的每一段登记到父目录。 */
  private void indexDirectory(String path, Set<String> seenDirs) {
    String[] segments = path.split("/");
    String parent = "";
    for (String name : segments) {
      String dirPath = parent.isEmpty() ? name : parent + "/" + name;
      if (seenDirs.add(dirPath)) {
        pendingDir(parent).children.add(new Child(name, true));
      }
      parent = dirPath;
      pendingDir(parent);
    }
  }

  /** 文件路径登记：中间段按目录登记，最后一段按文件登记。 */
  private void indexFile(String path, Set<String> seenDirs) {
    String[] segments = path.split("/");
    String parent = "";
    for (int index = 0; index < segments.length - 1; index++) {
      String name = segments[index];
      String dirPath = parent.isEmpty() ? name : parent + "/" + name;
      if (seenDirs.add(dirPath)) {
        pendingDir(parent).children.add(new Child(name, true));
      }
      parent = dirPath;
      pendingDir(parent);
    }
    pendingDir(parent).children.add(new Child(segments[segments.length - 1], false));
  }

  /** 取（必要时建）待物化目录。 */
  private PendingDir pendingDir(String path) {
    return pendingDirs.computeIfAbsent(path, key -> new PendingDir());
  }

  /** 待物化子项排序：目录在前、名称不区分大小写。 */
  private void sortPending() {
    for (PendingDir pending : pendingDirs.values()) {
      pending.children.sort((left, right) -> {
        if (left.directory != right.directory) {
          return left.directory ? -1 : 1;
        }
        return String.CASE_INSENSITIVE_ORDER.compare(left.name, right.name);
      });
    }
  }

  /** 物化顶层条目。 */
  private void materializeRoots() {
    PendingDir pending = pendingDirs.remove("");
    if (pending == null) {
      return;
    }
    for (Child child : pending.children) {
      Item item = new Item(this, child.name, null, child.directory);
      if (!child.directory) {
        item.mark = marksByPath.getOrDefault(item.path(), Mark.NONE);
      }
      roots.add(item);
      byPath.put(item.path(), item);
    }
  }

  /**
   * 路径规范化：反斜杠转正斜杠，去掉首尾斜杠。
   *
   * @param path 原始路径
   * @return 规范化路径
   */
  private static String normalize(String path) {
    if (path == null) {
      return "";
    }
    String normalized = path.replace('\\', '/').trim();
    while (normalized.startsWith("/")) {
      normalized = normalized.substring(1);
    }
    while (normalized.endsWith("/")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    return normalized;
  }
}
