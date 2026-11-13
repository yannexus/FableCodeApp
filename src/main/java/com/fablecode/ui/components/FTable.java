package com.fablecode.ui.components;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 数据表：外框 + 列网格 + 可调列宽（原型 {@code .agent-table}）。
 *
 * <p>
 * 不用 {@link javafx.scene.control.TableView}：这里的表格都很小（Agent 列表），要的是
 * 「列宽按百分比分配 + 相邻两列拖拽重分配 + 行线 / 列线 + 单选行」，而不是虚拟化与可编辑单元格。
 * 列宽按权重算成像素写进每个单元格的 {@code prefWidth}——不用 {@code HGrow}，
 * 否则布局会按弹性规则把拖拽结果打回去。
 * </p>
 *
 * <p>
 * 权重之和不必等于 100，按比例分配；每列最小占比 8%，拖到边界只钳制、不越界。
 * 双击把手复位整表，方向键 ±2%（Shift ±5%），Home 复位。列宽不持久化（预览截图要可复现）。
 * </p>
 *
 * @param <T> 行数据类型
 */
public class FTable<T> extends VBox {

  /** 选中伪类。 */
  private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

  /** 正在拖拽的伪类：落在**表头单元格**上，直接把列线染成强调色（避免另画一条线与列线错位）。 */
  private static final PseudoClass RESIZING = PseudoClass.getPseudoClass("resizing");

  /** 表头高度（原型 th 上下 8 + 11px 行高）。 */
  private static final double HEAD_HEIGHT = 32;

  /** 默认行高（原型 td 上下 9 + 12.5px 行高 ≈ 40）。 */
  private static final double ROW_HEIGHT = 40;

  /** 列宽把手命中宽度（原型 width:7px）。 */
  private static final double HANDLE_WIDTH = 7;

  /** 最小列宽占比 8%（原型 MIN = 8）。 */
  private static final double MIN_PERCENT = 8;

  /** 列定义：文本列或控件列。 */
  public static final class Column<T> {

    /** 表头文字。 */
    private final String title;

    /** 初始权重（百分比，按比例分配）。 */
    private final double weight;

    /** 文本取值（控件列时为 null）。 */
    private final Function<T, String> text;

    /** 控件取值（文本列时为 null）。 */
    private final Function<T, Node> node;

    /** 是否等宽字体（只对文本列生效）。 */
    private boolean mono;

    /** 对齐。 */
    private Pos align = Pos.CENTER_LEFT;

    private Column(String title, double weight, Function<T, String> text, Function<T, Node> node) {
      this.title = title == null ? "" : title;
      this.weight = weight;
      this.text = text;
      this.node = node;
    }

    /**
     * 文本列。
     *
     * @param title  表头
     * @param weight 权重
     * @param value  取值
     * @param <T>    行类型
     * @return 列定义
     */
    public static <T> Column<T> text(String title, double weight, Function<T, String> value) {
      return new Column<>(title, weight, value, null);
    }

    /**
     * 控件列（开关 / 单选圆点等）。
     *
     * @param title  表头
     * @param weight 权重
     * @param value  取值
     * @param <T>    行类型
     * @return 列定义
     */
    public static <T> Column<T> node(String title, double weight, Function<T, Node> value) {
      return new Column<>(title, weight, null, value);
    }

    /**
     * 设等宽字体。
     *
     * @param value true 表示等宽
     * @return this
     */
    public Column<T> mono(boolean value) {
      mono = value;
      return this;
    }

    /**
     * 设对齐。
     *
     * @param value 对齐
     * @return this
     */
    public Column<T> align(Pos value) {
      align = value == null ? Pos.CENTER_LEFT : value;
      return this;
    }
  }

  /** 已渲染的一行。 */
  private record RowRef<T>(T item, HBox node) {
  }

  /** 表头。 */
  private final HBox head = new HBox();

  /** 表体。 */
  private final VBox body = new VBox();

  /** 列定义。 */
  private final List<Column<T>> columns = new ArrayList<>();

  /** 当前权重（%），随列定义重建。 */
  private double[] weights = new double[0];

  /** 数据。 */
  private final List<T> items = new ArrayList<>();

  /** 已渲染行。 */
  private final List<RowRef<T>> rows = new ArrayList<>();

  /** 表头单元格（与列一一对应）。 */
  private final List<StackPane> headCells = new ArrayList<>();

  /** 行高。 */
  private double rowHeight = ROW_HEIGHT;

  /** 当前选中项。 */
  private final ReadOnlyObjectWrapper<T> selectedItem = new ReadOnlyObjectWrapper<>();

  /** 空态节点。 */
  private Node emptyState;

  /** 是否正在拖拽列宽。 */
  private boolean resizing;

  /** 拖拽起点（场景 X）。 */
  private double dragStartX;

  /** 拖拽开始时的权重快照。 */
  private double[] dragStartWeights;

  /** 正在拖拽的列。 */
  private int dragColumn;

  /** 上次应用列宽时的表宽（用于在布局期补一次计算，避免首次布局拿到旧宽度）。 */
  private double appliedWidth = -1;

  /**
   * 每列上次写入的像素宽度。
   *
   * <p>
   * 拖动只改相邻两列的权重，其余列的宽度理论上不变；如果照样给它们重设 prefWidth，
   * 会触发整表重排，单元格内容在连续拖拽事件里来回跳 1px。这里按列记下已应用值，
   * 宽度没变就不碰节点。
   * </p>
   */
  private double[] appliedColumnWidths = new double[0];

  /**
   * 构造。
   *
   * @param columnList 列定义（至少一列）
   */
  @SafeVarargs
  public FTable(Column<T>... columnList) {
    getStyleClass().add("f-table");
    head.getStyleClass().add("f-table-head");
    head.setMinHeight(HEAD_HEIGHT);
    head.setPrefHeight(HEAD_HEIGHT);
    head.setMaxHeight(HEAD_HEIGHT);
    body.getStyleClass().add("f-table-body");
    // 外框由 CSS 的 1px 边框负责；不要再加内边距：边框本身已经计入 insets，
    // 子节点会排在边框内侧，额外 padding 只会在边框与内容之间留一条 1px 的底色缝。
    // 宽度只由父容器决定：列宽是从「当前宽度」算出来的，如果表再按内容反推 pref / min，
    // 就会形成「算出列宽 -> 内容变宽 -> 表变宽 -> 再算列宽」的正反馈，表现为表格无限自动变宽。
    setMinWidth(0);
    setMaxWidth(Double.MAX_VALUE);
    getChildren().addAll(head, body);
    columns(columnList);
    // 宽度变化后重算列宽（窗口缩放 / 面板拖拽都会走到这里）
    widthProperty().addListener((obs, oldValue, newValue) -> applyWidths());
  }

  /**
   * 重设列定义（空表也允许先建列、后灌数据）。
   *
   * @param columnList 列定义
   * @return this
   */
  @SafeVarargs
  public final FTable<T> columns(Column<T>... columnList) {
    columns.clear();
    columns.addAll(Arrays.asList(columnList));
    weights = new double[columns.size()];
    for (int i = 0; i < columns.size(); i++) {
      weights[i] = columns.get(i).weight;
    }
    head.getChildren().clear();
    headCells.clear();
    rebuild();
    return this;
  }

  /**
   * 设数据。
   *
   * @param values 数据（null 视为空）
   * @return this
   */
  public FTable<T> setItems(Collection<? extends T> values) {
    items.clear();
    if (values != null) {
      items.addAll(values);
    }
    T selected = selectedItem.get();
    if (selected != null && !items.contains(selected)) {
      selectedItem.set(null);
    }
    rebuild();
    return this;
  }

  /**
   * 当前选中项（可能为 null）。
   *
   * @return 选中项
   */
  public T selectedItem() {
    return selectedItem.get();
  }

  /**
   * 选中项属性。
   *
   * @return 只读属性
   */
  public ReadOnlyObjectProperty<T> selectedItemProperty() {
    return selectedItem.getReadOnlyProperty();
  }

  /**
   * 选中一行（null 表示清空）。
   *
   * @param item 数据
   * @return this
   */
  public FTable<T> select(T item) {
    selectedItem.set(item);
    updateSelection();
    return this;
  }

  /**
   * 设行高（默认 40）。
   *
   * @param value 行高
   * @return this
   */
  public FTable<T> rowHeight(double value) {
    rowHeight = value > 0 ? value : ROW_HEIGHT;
    rebuild();
    return this;
  }

  /**
   * 设空态节点。
   *
   * @param node 节点
   * @return this
   */
  public FTable<T> setEmptyState(Node node) {
    emptyState = node;
    rebuild();
    return this;
  }

  /**
   * 当前列宽权重（%）。供测试断言「两列之和恒定、触底 8%」。
   *
   * @return 权重副本
   */
  public double[] weights() {
    return weights.clone();
  }

  /**
   * 复位列宽到初始权重。
   */
  public void resetWidths() {
    for (int i = 0; i < weights.length; i++) {
      weights[i] = columns.get(i).weight;
    }
    applyWidths();
  }

  /**
   * 重建表头与表体。
   */
  private void rebuild() {
    head.getChildren().clear();
    headCells.clear();
    for (int i = 0; i < columns.size(); i++) {
      StackPane cell = buildHeadCell(i);
      headCells.add(cell);
      head.getChildren().add(cell);
    }
    appliedColumnWidths = new double[columns.size()];
    Arrays.fill(appliedColumnWidths, -1);
    rebuildBody();
    applyWidths();
  }

  /**
   * 造一个表头单元格：文字 + 右侧列宽把手。
   *
   * @param index 列下标
   * @return 单元格
   */
  private StackPane buildHeadCell(int index) {
    Column<T> column = columns.get(index);
    Label label = new Label(column.title);
    label.getStyleClass().add("f-table-head-label");
    label.setMaxWidth(Double.MAX_VALUE);
    label.setAlignment(column.align);
    label.setTextOverrun(OverrunStyle.ELLIPSIS);

    StackPane cell = new StackPane(label);
    cell.getStyleClass().add("f-table-head-cell");
    cell.setAlignment(Pos.CENTER_LEFT);
    cell.setMinWidth(0);
    // 末列没有把手：原型 th:last-child 不画列线、也不再分列
    if (index < columns.size() - 1) {
      cell.getChildren().add(buildResizer(index, cell));
    } else {
      cell.getStyleClass().add("f-table-cell-last");
    }
    return cell;
  }

  /**
   * 造列宽把手（透明命中带）。
   *
   * <p>
   * 强调线不画在把手上，而是给**表头单元格**置 {@code :resizing}，由 CSS 把单元格自身的
   * 1px 右边框染成强调色。把手是叠在单元格上的独立节点，它的坐标要经过 padding / 对齐 /
   * translate 三道换算，画出来总会离列线差 1-2px——拖动时就变成「另一条竖线」。
   * </p>
   *
   * @param index 列下标
   * @param cell  所属表头单元格
   * @return 把手
   */
  private Region buildResizer(int index, StackPane cell) {
    Region handle = new Region();
    handle.getStyleClass().add("f-table-resizer");
    handle.setMinWidth(HANDLE_WIDTH);
    handle.setPrefWidth(HANDLE_WIDTH);
    handle.setMaxWidth(HANDLE_WIDTH);
    handle.setCursor(Cursor.H_RESIZE);
    handle.setFocusTraversable(true);
    StackPane.setAlignment(handle, Pos.CENTER_RIGHT);
    // 命中带跨在列线两侧（原型 right:-3px）
    handle.setTranslateX(HANDLE_WIDTH / 2 - 0.5);

    javafx.beans.property.BooleanProperty pressed = new javafx.beans.property.SimpleBooleanProperty();
    Runnable sync = () -> cell.pseudoClassStateChanged(RESIZING,
        pressed.get() || handle.isHover() || handle.isFocused());
    pressed.addListener((obs, oldValue, value) -> sync.run());
    handle.hoverProperty().addListener((obs, oldValue, value) -> sync.run());
    handle.focusedProperty().addListener((obs, oldValue, value) -> sync.run());

    handle.setOnMousePressed(event -> {
      startDrag(index, event.getSceneX());
      pressed.set(true);
      event.consume();
    });
    handle.setOnMouseDragged(event -> {
      if (resizing) {
        dragTo(event.getSceneX());
        event.consume();
      }
    });
    handle.setOnMouseReleased(event -> pressed.set(false));
    handle.setOnMouseExited(event -> pressed.set(false));
    handle.setOnMouseClicked(event -> {
      if (event.getClickCount() == 2) {
        resetWidths();
      }
    });
    handle.setOnKeyPressed(event -> {
      if (event.getCode() == KeyCode.LEFT || event.getCode() == KeyCode.RIGHT) {
        // 键盘按百分比步进：不经过像素换算，屏幕缩放不影响手感
        double step = event.isShiftDown() ? 5 : 2;
        startDrag(index, 0);
        shiftWeights(index, event.getCode() == KeyCode.RIGHT ? step : -step);
        event.consume();
      } else if (event.getCode() == KeyCode.HOME) {
        resetWidths();
        event.consume();
      }
    });
    handle.setAccessibleText(I18n.get(I18nKeys.UI_COMMON_RESIZE_COLUMN));
    return handle;
  }

  /**
   * 记录拖拽起点。
   *
   * @param index   列下标
   * @param sceneX  鼠标场景 X（键盘操作传 0）
   */
  private void startDrag(int index, double sceneX) {
    dragColumn = index;
    dragStartX = sceneX;
    dragStartWeights = weights.clone();
    resizing = true;
  }

  /**
   * 按像素位移重分配相邻两列。
   *
   * @param sceneX 当前鼠标场景 X
   */
  private void dragTo(double sceneX) {
    double available = Math.max(1, contentWidth());
    double deltaPercent = (sceneX - dragStartX) / available * 100;
    shiftWeights(dragColumn, deltaPercent);
  }

  /**
   * 相邻两列按百分比重分配（两列之和恒定，各自不低于 8%）。
   *
   * @param index 列下标
   * @param delta 位移（百分点）
   */
  private void shiftWeights(int index, double delta) {
    if (index < 0 || index + 1 >= weights.length) {
      return;
    }
    double pair = dragStartWeights[index] + dragStartWeights[index + 1];
    double left = Math.max(MIN_PERCENT, Math.min(pair - MIN_PERCENT, dragStartWeights[index] + delta));
    weights[index] = left;
    weights[index + 1] = pair - left;
    applyWidths();
  }

  /**
   * 重建表体。
   */
  private void rebuildBody() {
    body.getChildren().clear();
    rows.clear();
    if (items.isEmpty()) {
      body.getChildren().add(emptyNode());
      return;
    }
    for (int r = 0; r < items.size(); r++) {
      T item = items.get(r);
      HBox row = new HBox();
      row.getStyleClass().add("f-table-row");
      row.setAlignment(Pos.CENTER_LEFT);
      row.setMinHeight(rowHeight);
      row.setPrefHeight(rowHeight);
      row.setMaxHeight(rowHeight);
      if (r == items.size() - 1) {
        row.getStyleClass().add("f-table-row-last");
      }
      for (int c = 0; c < columns.size(); c++) {
        row.getChildren().add(buildBodyCell(columns.get(c), item, c));
      }
      row.setOnMouseClicked(event -> select(item));
      // 可点击行：补按下态（原型 .agent-table tbody tr:active）
      FRows.install(row);
      rows.add(new RowRef<>(item, row));
      body.getChildren().add(row);
    }
    updateSelection();
  }

  /**
   * 造一个表体单元格。
   *
   * @param column 列定义
   * @param item   行数据
   * @param index  列下标
   * @return 单元格
   */
  private StackPane buildBodyCell(Column<T> column, T item, int index) {
    Node content;
    if (column.text != null) {
      String text = column.text.apply(item);
      Label label = new Label(text == null ? "" : text);
      label.getStyleClass().add(column.mono ? "f-table-cell-mono" : "f-table-cell");
      label.setMaxWidth(Double.MAX_VALUE);
      label.setAlignment(column.align);
      label.setTextOverrun(OverrunStyle.ELLIPSIS);
      if (text != null && !text.isBlank()) {
        // 原生 tooltip：列宽拖窄后仍能看到完整值（原型给截断单元格加 title）
        FTooltip.install(label, FTooltip.of(text));
      }
      content = label;
    } else {
      Node node = column.node.apply(item);
      content = node == null ? new Region() : node;
    }
    StackPane cell = new StackPane(content);
    cell.getStyleClass().add("f-table-cell-box");
    StackPane.setAlignment(content, column.align);
    if (index == columns.size() - 1) {
      cell.getStyleClass().add("f-table-cell-last");
    }
    return cell;
  }

  /**
   * 空态节点。
   *
   * @return 节点
   */
  private Node emptyNode() {
    if (emptyState != null) {
      return emptyState;
    }
    Label empty = new Label(I18n.get(I18nKeys.UI_COMMON_NO_DATA));
    empty.getStyleClass().add("f-table-empty");
    return empty;
  }

  /**
   * 同步选中态（行伪类，CSS 里是 .f-table-row:selected）。
   */
  private void updateSelection() {
    T selected = selectedItem.get();
    for (RowRef<T> row : rows) {
      row.node.pseudoClassStateChanged(SELECTED, selected != null && Objects.equals(row.item, selected));
    }
  }

  /**
   * 表格可用内容宽度（去掉左右 padding 与 1px 外框）。
   *
   * @return 宽度
   */
  private double contentWidth() {
    // 必须用 snappedInsets：高 DPI 下 JavaFX 会把 1px 边框/内边距吸附到 1/scale 的整数倍
    //（1.25 倍屏实测每边 2.4px，而不是 2px）。按固定 4px 算会和真实内容盒差 0.8px，
    // 列宽之和超出内容盒后 HBox 会把所有列按比例压缩，宽度变成小数、每帧重排 —— 这就是拖动时的抖动。
    return Math.max(0, getWidth() - snappedLeftInset() - snappedRightInset());
  }

  /**
   * 按当前权重把宽度写进每个单元格。
   *
   * <p>
   * 列边界用「累计宽度的四舍五入」算，而不是「每列各自 floor、末列吃余量」：
   * 后者会让末列宽度随前面任意一列的取整变化而跳动，拖动时表现为后面几列的内容在抖。
   * 累计边界只由权重决定，拖动第 i 列时第 i+1 列之后的边界完全不动。
   * </p>
   */
  private void applyWidths() {
    appliedWidth = getWidth();
    double scale = pixelScale();
    // 以「设备像素」为单位分配：JavaFX 会把 Region 的宽高吸附到 1/scale 的整数倍（125% 屏是 0.8px）。
    // 如果按 1px 取整，每列会被向上吸附 0~0.8px，宽度之和超过内容盒，HBox 只能压缩/溢出，
    // 累积的 x 每帧在两种取整结果之间跳 —— 这就是拖动时后面几列「抖」的来源。
    double availableDevice = Math.floor(contentWidth() * scale + 1e-6);
    if (availableDevice <= 0 || columns.isEmpty()) {
      return;
    }
    double total = 0;
    for (double weight : weights) {
      total += weight;
    }
    if (total <= 0) {
      return;
    }
    double cumulative = 0;
    double previousBoundary = 0;
    for (int i = 0; i < columns.size(); i++) {
      cumulative += availableDevice * weights[i] / total;
      // 末列边界固定为总宽，避免累计取整后右边漏一个设备像素
      double boundary = i == columns.size() - 1 ? availableDevice : Math.round(cumulative);
      double width = (boundary - previousBoundary) / scale;
      previousBoundary = boundary;
      if (i < appliedColumnWidths.length && Math.abs(appliedColumnWidths[i] - width) < 1e-6) {
        // 该列宽度没变：不碰节点，避免把未受影响的列卷进重排
        continue;
      }
      if (i < appliedColumnWidths.length) {
        appliedColumnWidths[i] = width;
      }
      setCellWidth(headCells.get(i), width);
      for (RowRef<T> row : rows) {
        if (i < row.node.getChildren().size()) {
          setCellWidth(row.node.getChildren().get(i), width);
        }
      }
    }
  }

  /**
   * 当前渲染缩放（125% 屏返回 1.25），用于把列宽对齐到设备像素栅格。
   *
   * @return 缩放系数（拿不到窗口时按 1 处理）
   */
  private double pixelScale() {
    if (getScene() == null || getScene().getWindow() == null) {
      return 1;
    }
    double scale = getScene().getWindow().getOutputScaleX();
    return scale > 0 ? scale : 1;
  }

  @Override
  protected void layoutChildren() {
    // 首次布局前宽度监听可能还没触发（或被中间布局改过），这里补一次；
    // 不加这个，行底色会比外框窄几像素，选中行右边露出画布色。
    if (Math.abs(getWidth() - appliedWidth) > 0.5) {
      applyWidths();
    }
    super.layoutChildren();
  }

  /**
   * 给单元格写死宽度。
   *
   * @param node  单元格
   * @param width 宽度
   */
  private static void setCellWidth(Node node, double width) {
    if (node instanceof Region region) {
      // min 必须是 0：设成列宽会让「单元格最小宽度之和」成为表的最小宽度，
      // 父容器（ScrollPane 的 fitToWidth）就会反过来把表撑得更宽，列宽跟着变大 —— 正反馈。
      region.setMinWidth(0);
      region.setPrefWidth(width);
      region.setMaxWidth(width);
    }
  }
}
