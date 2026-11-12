package com.fablecode.ui.components;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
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
 * tree.addFile("src/main/java/com/fablex/App.java", FFileTree.Mark.MODIFIED);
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
   */
  public enum Mark {
    /** 无标记。 */
    NONE(null, ""),
    /** 修改：警示色 M。 */
    MODIFIED("modified", "M"),
    /** 新增：成功色 A。 */
    ADDED("added", "A"),
    /** 删除：危险色 D。 */
    DELETED("deleted", "D"),
    /** 未跟踪：次要色 U。 */
    UNTRACKED("untracked", "U");

    /** 样式类后缀。 */
    private final String suffix;

    /** 显示字母。 */
    private final String label;

    Mark(String suffix, String label) {
      this.suffix = suffix;
      this.label = label;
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

  /** 批量添加时抑制逐条刷新。 */
  private boolean batching;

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
      Item item = find(siblings, segments[index]);
      if (item == null) {
        item = new Item(segments[index], currentPath.toString(), !last);
        siblings.add(item);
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
    batching = true;
    try {
      for (int index = 0; index < paths.size(); index++) {
        Mark mark = marks != null && index < marks.size() ? marks.get(index) : Mark.NONE;
        addFile(paths.get(index), mark);
      }
    } finally {
      batching = false;
    }
    refresh();
    return this;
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
      Item item = find(siblings, segment);
      if (item == null) {
        item = new Item(segment, currentPath.toString(), true);
        siblings.add(item);
      }
      item.directory = true;
      item.expanded = true;
      current = item;
      siblings = item.children;
    }
    refresh();
    return current;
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
    scroll.setHvalue(state.horizontal());
    scroll.setVvalue(state.vertical());
  }

  /**
   * 清空。
   *
   * @return this
   */
  public FFileTree clear() {
    roots.clear();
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
    return this;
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
    if (batching) {
      return;
    }
    rows.getChildren().clear();
    renderedRows.clear();
    visibleItems.clear();
    rowByItem.clear();
    parentOf.clear();
    if (roots.isEmpty()) {
      Label empty = new Label(I18n.get(I18nKeys.UI_COMMON_NO_FILES));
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

    if (item.icon != null) {
      StackPane icon = new StackPane(item.icon);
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
      Label mark = new Label(item.mark.label);
      mark.getStyleClass().addAll("f-tree-mark", "f-tree-mark-" + item.mark.suffix);
      row.getChildren().add(mark);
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
   * 同层按名称查找。
   *
   * @param siblings 同层节点
   * @param name     名称
   * @return 节点（找不到返回 null）
   */
  private static Item find(List<Item> siblings, String name) {
    for (Item item : siblings) {
      if (item.name.equals(name)) {
        return item;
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
