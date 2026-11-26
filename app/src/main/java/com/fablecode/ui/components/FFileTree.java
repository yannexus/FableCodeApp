package com.fablecode.ui.components;

import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.core.FxStrings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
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
 * 按路径增量构建：{@link #addFile(String, Mark)} 会自动补齐中间目录，不需要手工建树。
 * 行固定 28 高、每层缩进 14；目录箭头由组件画，文件 / 目录图标由调用方通过
 * {@link Item#icon(Node)} 给（框架不内置图标集）。选择只暴露路径，不打开文件。
 * </p>
 *
 * <pre>{@code
 * FFileTree tree = new FFileTree();
 * tree.addFile("src/main/java/com/fablecode/App.java", FFileTree.Mark.MODIFIED);
 * tree.addFile("docs/USAGE.md", FFileTree.Mark.ADDED);
 * tree.setOnOpen(path -> open(path)); // 双击或 Enter / Space，与选择分离
 * }</pre>
 */
public class FFileTree extends VBox {

  /** 行高（原型 {@code .tree .row} 28）。 */
  private static final double ROW_HEIGHT = 28;

  /** 每层缩进。 */
  private static final double INDENT = 14;

  /** 选中伪类。 */
  private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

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
   */
  public static final class Item {

    /** 名称（单段）。 */
    private final String name;

    /** 相对路径（用 / 分隔）。 */
    private final String path;

    /** 是否目录。 */
    private boolean directory;

    /** 是否展开。 */
    private boolean expanded = true;

    /** 变更标记。 */
    private Mark mark = Mark.NONE;

    /** 调用方图标。 */
    private Node icon;

    /** 子节点。 */
    private final List<Item> children = new ArrayList<>();

    /**
     * 构造。
     *
     * @param name      名称
     * @param path      相对路径
     * @param directory 是否目录
     */
    private Item(String name, String path, boolean directory) {
      this.name = name;
      this.path = path;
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
     * 相对路径。
     *
     * @return 路径
     */
    public String path() {
      return path;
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
     * 设置展开态（不会自动刷新，批量改完调 {@link FFileTree#refresh()}）。
     *
     * @param value true 表示展开
     * @return this
     */
    public Item expanded(boolean value) {
      expanded = value;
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
     * 子节点（只读视图）。
     *
     * @return 子节点
     */
    public List<Item> children() {
      return Collections.unmodifiableList(children);
    }

    /**
     * 添加子节点（调用方自定义树结构时用）。
     *
     * @param child 子节点
     * @return this
     */
    public Item add(Item child) {
      if (child != null) {
        children.add(child);
      }
      return this;
    }
  }

  /** 行容器。 */
  private final VBox rows = new VBox();

  /**
   * 滚动容器：横向也允许滚动（原型 v2.9 的 `.tree{overflow-x:auto}` + 行 `min-width:max-content`）。
   * 长文件名不再省略成 `AcpConnectionJ…`，而是整行可以横拖。
   */
  private final FScrollPane scroll = FScrollPane.of(rows).fitToWidth(false);

  /** 根节点。 */
  private final List<Item> roots = new ArrayList<>();

  /** 路径 → 节点索引：批量添加成千上万个文件时避免逐层线性查找。 */
  private final java.util.Map<String, Item> byPath = new java.util.HashMap<>();

  /** 行图标工厂：只在可见行真正渲染时创建图标，避免为整棵大树预建节点。 */
  private java.util.function.Function<Item, Node> iconFactory;

  /** 当前选中项。 */
  private Item selected;

  /** 文件激活回调，与路径选择变化分离，允许重复打开同一文件。 */
  private java.util.function.Consumer<String> onOpen = path -> {};

  /** 注册双击或 Enter / Space 打开文件动作。 */
  public void setOnOpen(java.util.function.Consumer<String> handler) {
    onOpen = handler == null ? path -> {} : handler;
  }

  /** 选中路径。 */
  private final ReadOnlyStringWrapper selectedPath = new ReadOnlyStringWrapper("");

  /** 当前可见行（不含空态）。 */
  private final List<HBox> renderedRows = new ArrayList<>();

  /** 当前可见项（与 {@link #renderedRows} 一一对应，键盘导航用）。 */
  private final List<Item> visibleItems = new ArrayList<>();

  /** 可见项 → 行节点（键盘导航要按项找行）。 */
  private final java.util.Map<Item, HBox> rowByItem = new java.util.HashMap<>();

  /** 可见项 → 父目录（左方向键回到父级）。 */
  private final java.util.Map<Item, Item> parentOf = new java.util.HashMap<>();

  /**
   * 批量修改的嵌套深度：大于 0 时抑制刷新。
   *
   * <p>用计数而不是布尔。{@code addFiles} / {@code addFolders} 会嵌在
   * {@link #batch(Runnable)} 里调用，布尔标志被内层 {@code finally} 提前清零后，
   * 外层批量中途就会重建整棵树；真实仓库上中间态包含上千个展开目录，会连续渲染
   * 上万行，启动时足以卡住 FX 线程数秒。</p>
   */
  private int batchDepth;

  /** 展开 / 折叠 / 选中变化后的回调（用于持久化视图状态），可为 null。 */
  private Runnable onStateChanged;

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
    java.util.List<String> paths = new java.util.ArrayList<>();
    captureViewState().expanded().forEach((path, expanded) -> {
      if (expanded) {
        paths.add(path);
      }
    });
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
    rows.getStyleClass().add("f-tree-rows");
    rows.setFillWidth(true);
    // 内容比视口窄时行仍要撑满（否则悬停底色只覆盖文字宽度）；
    // 内容更宽时行按自身宽度溢出，交给横向滚动条
    rows.minWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
        () -> scroll.getViewportBounds().getWidth(), scroll.viewportBoundsProperty()));
    VBox.setVgrow(scroll, Priority.ALWAYS);
    getChildren().add(scroll);
  }

  /**
   * 批量修改期间抑制逐条刷新，结束后统一刷一次（可嵌套）。
   *
   * <p>准备整棵工作区树时先 {@code clear} 再上万次 {@code addFile}，逐条刷新会重复
   * 重建可见行；包一层 batch 后只在最外层结束时渲染一次。</p>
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
   * <p>工作区有成千上万个文件时，为每个节点预建图标会白占内存；工厂只在行真正
   * 渲染时调用。返回 null 表示该行不显示图标。</p>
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
    String[] segments = normalized.split("/");
    List<Item> siblings = roots;
    StringBuilder currentPath = new StringBuilder();
    Item current = null;
    for (int index = 0; index < segments.length; index++) {
      if (currentPath.length() > 0) {
        currentPath.append('/');
      }
      currentPath.append(segments[index]);
      boolean last = index == segments.length - 1;
      Item item = byPath.get(currentPath.toString());
      if (item == null) {
        item = new Item(segments[index], currentPath.toString(), !last);
        siblings.add(item);
        byPath.put(item.path, item);
      }
      if (last) {
        item.directory = false;
        item.mark = mark == null ? Mark.NONE : mark;
      }
      current = item;
      siblings = item.children;
    }
    refresh();
    return current;
  }

  /**
   * 批量添加文件：期间不逐条刷新，结束后统一刷一次。
   *
   * <p>真实项目可能有上千个文件，逐条 {@code refresh()} 会重复构建整棵树。</p>
   *
   * @param paths  相对路径
   * @param marks  与 {@code paths} 对应的标记；长度不足时按无标记处理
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
    String[] segments = normalized.split("/");
    List<Item> siblings = roots;
    StringBuilder currentPath = new StringBuilder();
    Item current = null;
    for (String segment : segments) {
      if (currentPath.length() > 0) {
        currentPath.append('/');
      }
      currentPath.append(segment);
      Item item = byPath.get(currentPath.toString());
      if (item == null) {
        item = new Item(segment, currentPath.toString(), true);
        siblings.add(item);
        byPath.put(item.path, item);
      }
      item.directory = true;
      item.expanded = true;
      current = item;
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
   * 只更新文件标记，不重建目录结构。
   *
   * <p>Git 状态每 5 秒刷新一次；只变 M / A / D / U 时重建整棵树上万节点会白卡界面。</p>
   *
   * @param marks 相对路径 → 标记
   * @return this
   */
  public FFileTree applyMarks(java.util.Map<String, Mark> marks) {
    for (Item item : byPath.values()) {
      if (!item.directory) {
        item.mark = marks == null ? Mark.NONE : marks.getOrDefault(item.path, Mark.NONE);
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
    refresh();
    return this;
  }

  /** 递归排序一层目录。 */
  private static void sortItems(List<Item> items) {
    items.sort((left, right) -> {
      if (left.directory != right.directory) {
        return left.directory ? -1 : 1;
      }
      return String.CASE_INSENSITIVE_ORDER.compare(left.name, right.name);
    });
    for (Item item : items) {
      if (item.directory) {
        sortItems(item.children);
      }
    }
  }

  /** 文件列表刷新前保存的目录展开、选择、滚动状态。 */
  public record ViewState(java.util.Map<String, Boolean> expanded, String selectedPath,
                          double horizontal, double vertical) {}

  /** 记录当前视图状态，按路径而非旧节点身份保存。 */
  public ViewState captureViewState() {
    java.util.Map<String, Boolean> expanded = new java.util.HashMap<>();
    captureExpanded(roots, expanded);
    return new ViewState(java.util.Map.copyOf(expanded), selectedPath(), scroll.getHvalue(), scroll.getVvalue());
  }

  /** 收集目录状态，包含不可见的后代目录。 */
  private static void captureExpanded(List<Item> items, java.util.Map<String, Boolean> values) {
    for (Item item : items) {
      if (item.directory) {
        values.put(item.path, item.expanded);
        captureExpanded(item.children, values);
      }
    }
  }

  /** 恢复已有目录状态，新目录使用默认值；已删除的选择清空。 */
  public void restoreViewState(ViewState state) {
    state.expanded().forEach((path, expanded) -> {
      Item item = find(normalize(path));
      if (item != null && item.directory) item.expanded = expanded;
    });
    Item item = find(normalize(state.selectedPath()));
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
    roots.clear();
    byPath.clear();
    selected = null;
    selectedPath.set("");
    refresh();
    return this;
  }

  /**
   * 展开 / 收起指定路径。
   *
   * @param path  路径
   * @param value true 表示展开
   * @return this
   */
  public FFileTree expanded(String path, boolean value) {
    Item item = find(normalize(path));
    if (item != null) {
      item.expanded = value;
      refresh();
      fireStateChanged();
    }
    return this;
  }

  /**
   * 全部展开。
   *
   * @return this
   */
  public FFileTree expandAll() {
    for (Item root : roots) {
      setExpandedRecursive(root, true);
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
    for (Item root : roots) {
      setExpandedRecursive(root, false);
    }
    refresh();
    fireStateChanged();
    return this;
  }

  /**
   * 是否所有有子节点的目录都已收起。
   *
   * @return true 表示没有仍处于展开状态且带子节点的目录
   */
  public boolean allCollapsed() {
    for (Item root : roots) {
      if (!allCollapsed(root)) {
        return false;
      }
    }
    return true;
  }

  /** 递归判断单个节点及其子节点是否全部收起。 */
  private static boolean allCollapsed(Item item) {
    if (!item.directory) {
      return true;
    }
    if (!item.children.isEmpty() && item.expanded) {
      return false;
    }
    for (Item child : item.children) {
      if (!allCollapsed(child)) {
        return false;
      }
    }
    return true;
  }

  /**
   * 是否所有有子节点的目录都已展开。
   *
   * <p>空目录没有可展开的内容，保持收起状态也算已展开，避免空文件夹把「全部展开」误判成未展开。</p>
   *
   * @return true 表示没有仍处于收起状态且有子节点的目录
   */
  public boolean allExpanded() {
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
    if (!item.children.isEmpty() && !item.expanded) {
      return false;
    }
    for (Item child : item.children) {
      if (!allExpanded(child)) {
        return false;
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
    Item item = find(normalize(path));
    if (item != null && !item.directory) {
      selectItem(item);
      refresh();
      fireStateChanged();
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
    return renderedRows.size();
  }

  /**
   * 重建所有可见行。
   */
  public void refresh() {
    if (batchDepth > 0) {
      return;
    }
    rows.getChildren().clear();
    renderedRows.clear();
    visibleItems.clear();
    rowByItem.clear();
    parentOf.clear();
    if (roots.isEmpty()) {
      Label empty = new Label(FxStrings.get(FxStrings.Keys.NO_FILES));
      empty.getStyleClass().add("f-tree-empty");
      rows.getChildren().add(empty);
      return;
    }
    for (Item root : roots) {
      render(root, 0);
    }
  }

  /**
   * 递归渲染。
   *
   * @param item  节点
   * @param depth 深度
   */
  private void render(Item item, int depth) {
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
    if (item.directory && !item.children.isEmpty()) {
      SVGPath arrow = new SVGPath();
      arrow.setContent("M0 0 L4 4 L0 8");
      arrow.getStyleClass().add("f-tree-arrow");
      arrow.setFill(javafx.scene.paint.Color.TRANSPARENT);
      arrow.setStrokeWidth(1.2);
      arrow.setRotate(item.expanded ? 90 : 0);
      arrow.setMouseTransparent(true);
      twist.getChildren().add(arrow);
    }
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

    Label name = new Label(item.name);
    name.getStyleClass().add("f-tree-name");
    // 横向滚动模式下不省略：最小宽度取自身内容宽度，行因此可以撑出视口
    name.setMinWidth(Region.USE_PREF_SIZE);
    name.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(name, Priority.ALWAYS);
    row.getChildren().add(name);

    if (item.mark != Mark.NONE) {
      // 与原型一致：不给行加状态字母，只把文件名染色，行宽不会因为标记变化。
      row.getStyleClass().add("f-tree-row-git-" + item.mark.suffix);
    }

    row.setOnMouseClicked(event -> {
      if (event.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
      row.requestFocus();
      selectItem(item);
      if (!item.directory) {
        renderedRows.forEach(node -> node.pseudoClassStateChanged(SELECTED, node == row));
        if (event.getClickCount() == 2) onOpen.accept(item.path);
      } else if (event.getClickCount() == 2 && !item.children.isEmpty()) {
        // 文件夹单击只选中；双击才展开 / 收起，避免误触改变树结构。
        item.expanded = !item.expanded;
        refresh();
        focusItem(item);
      }
      fireStateChanged();
    });
    // 键盘导航（原型 v2.9 的树操作）：行可获得焦点，焦点即当前行
    row.setFocusTraversable(true);
    row.focusedProperty().addListener((obs, wasFocused, focused) -> {
      if (focused) {
        selectItem(item);
      }
    });
    row.setOnKeyPressed(event -> {
      if (handleKey(item, event.getCode())) {
        event.consume();
      }
    });

    renderedRows.add(row);
    visibleItems.add(item);
    rowByItem.put(item, row);
    rows.getChildren().add(row);

    if (item.directory && item.expanded) {
      for (Item child : item.children) {
        parentOf.put(child, item);
        render(child, depth + 1);
      }
    }
  }

  /**
   * 树键盘操作（原型 v2.9）：↑↓ 逐行、→ 展开或进入首个子级、← 折叠或回父级、
   * Home / End 首尾、Enter / Space 打开文件或切换目录。
   *
   * @param item 当前项
   * @param code 按键
   * @return 是否处理了该按键
   */
  private boolean handleKey(Item item, javafx.scene.input.KeyCode code) {
    int index = visibleItems.indexOf(item);
    if (index < 0) {
      return false;
    }
    switch (code) {
      case DOWN -> focusAt(index + 1);
      case UP -> focusAt(index - 1);
      case HOME -> focusAt(0);
      case END -> focusAt(visibleItems.size() - 1);
      case RIGHT -> {
        if (item.directory && !item.children.isEmpty()) {
          if (!item.expanded) {
            item.expanded = true;
            refresh();
            focusItem(item);
          } else {
            focusItem(item.children.get(0));
          }
        }
      }
      case LEFT -> {
        if (item.directory && item.expanded && !item.children.isEmpty()) {
          item.expanded = false;
          refresh();
          focusItem(item);
        } else {
          Item parent = parentOf.get(item);
          if (parent != null) {
            focusItem(parent);
          }
        }
      }
      case ENTER, SPACE -> {
        if (!item.directory) {
          selectItem(item);
          onOpen.accept(item.path);
        } else if (!item.children.isEmpty()) {
          item.expanded = !item.expanded;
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

  /**
   * 聚焦第 n 个可见项。
   *
   * @param index 下标
   */
  private void focusAt(int index) {
    if (index >= 0 && index < visibleItems.size()) {
      focusItem(visibleItems.get(index));
    }
  }

  /**
   * 把焦点移到指定项并滚动到可见区域。
   *
   * @param item 节点
   */
  private void focusItem(Item item) {
    HBox row = rowByItem.get(item);
    if (row == null) {
      return;
    }
    selectItem(item);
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
    selectedPath.set(item == null ? "" : item.path);
    rowByItem.forEach((value, row) -> row.pseudoClassStateChanged(SELECTED, value == item));
  }

  /**
   * 递归设置展开态。
   *
   * @param item  节点
   * @param value 展开态
   */
  private static void setExpandedRecursive(Item item, boolean value) {
    if (item.directory) {
      item.expanded = value;
      for (Item child : item.children) {
        setExpandedRecursive(child, value);
      }
    }
  }

  /**
   * 按完整路径查找。
   *
   * @param path 路径
   * @return 节点（找不到返回 null）
   */
  private Item find(String path) {
    Item indexed = byPath.get(path);
    if (indexed != null) {
      return indexed;
    }
    for (Item root : roots) {
      Item found = findIn(root, path);
      if (found != null) {
        return found;
      }
    }
    return null;
  }

  /**
   * 递归查找。
   *
   * @param item 节点
   * @param path 路径
   * @return 节点（找不到返回 null）
   */
  private static Item findIn(Item item, String path) {
    if (item.path.equals(path)) {
      return item;
    }
    for (Item child : item.children) {
      Item found = findIn(child, path);
      if (found != null) {
        return found;
      }
    }
    return null;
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
