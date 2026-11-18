package com.fableui.ui.layout;

import com.fableui.ui.core.FStyleableDouble;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javafx.beans.property.DoubleProperty;
import javafx.collections.ListChangeListener;
import javafx.css.CssMetaData;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableProperty;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

/**
 * 通用二维网格：固定列数、权重列、行列间距、跨行 / 跨列与单元格对齐。
 *
 * <p>
 * 这是 FableUI 的布局原语，不是 {@code GridPane} 的完整替代。支持：
 * </p>
 *
 * <ul>
 *   <li>列：构造时固定列数，{@link #columnWeights(double...)} 给每列权重；</li>
 *   <li>间距：{@link #gap(double)} / {@link #columnGap(double)} / {@link #rowGap(double)}，
 *       对应 CSS {@code -fx-hgap} / {@code -fx-vgap}；</li>
 *   <li>单元格：{@link #add(Node, int, int)} 与 {@link #add(Node, int, int, int, int)}；</li>
 *   <li>行高：按行内子节点 pref 高的最大值自动计算；跨行单元格不足时补到最后一跨行；</li>
 *   <li>对齐：{@link #setAlignment(Node, Pos)}，默认 {@link Pos#TOP_LEFT}；</li>
 *   <li>填充：{@link #setFillWidth(Node, boolean)} / {@link #setFillHeight(Node, boolean)}，默认都填满。</li>
 * </ul>
 *
 * <p>
 * 明确不支持：行高权重、百分比列宽、基线对齐、RTL、单元格内嵌套滚动、CSS {@code -fx-alignment}。
 * 网格本身不滚动；内容超出高度时由外层 ScrollPane 负责。
 * </p>
 */
public final class FGrid extends Pane {

  /** 单元格对齐在节点属性里的键。 */
  private static final Object ALIGNMENT_KEY = new Object();

  /** 单元格是否填满宽度在节点属性里的键。 */
  private static final Object FILL_WIDTH_KEY = new Object();

  /** 单元格是否填满高度在节点属性里的键。 */
  private static final Object FILL_HEIGHT_KEY = new Object();

  /** 水平间距属性。 */
  private static final CssMetaData<FGrid, Number> HGAP_META =
      new CssMetaData<>("-fx-hgap", StyleConverter.getSizeConverter(), 0.0) {
        @Override
        public boolean isSettable(FGrid node) {
          return !node.hgap.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(FGrid node) {
          return node.hgap;
        }
      };

  /** 垂直间距属性。 */
  private static final CssMetaData<FGrid, Number> VGAP_META =
      new CssMetaData<>("-fx-vgap", StyleConverter.getSizeConverter(), 0.0) {
        @Override
        public boolean isSettable(FGrid node) {
          return !node.vgap.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(FGrid node) {
          return node.vgap;
        }
      };

  /** 本类的 CSS 元数据。 */
  private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

  static {
    List<CssMetaData<? extends Styleable, ?>> metaData = new ArrayList<>(Pane.getClassCssMetaData());
    metaData.add(HGAP_META);
    metaData.add(VGAP_META);
    CSS_META_DATA = Collections.unmodifiableList(metaData);
  }

  /** 固定列数。 */
  private final int columns;

  /** 每列权重。 */
  private double[] columnWeights;

  /** 水平间距。 */
  private final FStyleableDouble hgap;

  /** 垂直间距。 */
  private final FStyleableDouble vgap;

  /** 单元格列表。 */
  private final List<Cell> cells = new ArrayList<>();

  /** 节点到单元格的映射，用于外部移除时清理。 */
  private final Map<Node, Cell> cellByNode = new IdentityHashMap<>();

  /**
   * 构造固定列数的网格。
   *
   * @param columns 列数，必须大于 0
   */
  public FGrid(int columns) {
    if (columns <= 0) {
      throw new IllegalArgumentException("columns must be greater than 0: " + columns);
    }
    this.columns = columns;
    this.columnWeights = new double[columns];
    Arrays.fill(this.columnWeights, 1);
    this.hgap = new FStyleableDouble(HGAP_META, this, "hgap", 0);
    this.vgap = new FStyleableDouble(VGAP_META, this, "vgap", 0);
    getStyleClass().add("f-grid");
    hgap.addListener(observable -> requestLayout());
    vgap.addListener(observable -> requestLayout());
    getChildren().addListener((ListChangeListener<Node>) change -> {
      while (change.next()) {
        for (Node removed : change.getRemoved()) {
          Cell cell = cellByNode.remove(removed);
          if (cell != null) {
            cells.remove(cell);
          }
        }
      }
    });
  }

  /**
   * 新建固定列数的网格。
   *
   * @param columns 列数
   * @return 网格
   */
  public static FGrid of(int columns) {
    return new FGrid(columns);
  }

  /**
   * 列数。
   *
   * @return 列数
   */
  public int getColumns() {
    return columns;
  }

  /**
   * 设置每列权重。
   *
   * @param weights 权重，数量必须等于列数，且都是正有限值
   * @return 本网格
   */
  public FGrid columnWeights(double... weights) {
    Objects.requireNonNull(weights, "weights");
    if (weights.length != columns) {
      throw new IllegalArgumentException("weight count must equal column count: " + columns);
    }
    double[] copy = new double[columns];
    for (int i = 0; i < columns; i++) {
      if (!Double.isFinite(weights[i]) || weights[i] <= 0) {
        throw new IllegalArgumentException("column weights must be positive finite values: " + weights[i]);
      }
      copy[i] = weights[i];
    }
    columnWeights = copy;
    requestLayout();
    return this;
  }

  /**
   * 水平间距属性。
   *
   * @return 属性
   */
  public DoubleProperty columnGapProperty() {
    return hgap;
  }

  /**
   * 当前水平间距。
   *
   * @return 间距
   */
  public double getColumnGap() {
    return hgap.get();
  }

  /**
   * 设置水平间距。
   *
   * @param value 间距
   */
  public void setColumnGap(double value) {
    hgap.set(value);
  }

  /**
   * 垂直间距属性。
   *
   * @return 属性
   */
  public DoubleProperty rowGapProperty() {
    return vgap;
  }

  /**
   * 当前垂直间距。
   *
   * @return 间距
   */
  public double getRowGap() {
    return vgap.get();
  }

  /**
   * 设置垂直间距。
   *
   * @param value 间距
   */
  public void setRowGap(double value) {
    vgap.set(value);
  }

  /**
   * 同时设置水平与垂直间距。
   *
   * @param value 间距
   * @return 本网格
   */
  public FGrid gap(double value) {
    hgap.set(value);
    vgap.set(value);
    return this;
  }

  /**
   * 链式设置水平间距。
   *
   * @param value 间距
   * @return 本网格
   */
  public FGrid columnGap(double value) {
    setColumnGap(value);
    return this;
  }

  /**
   * 链式设置垂直间距。
   *
   * @param value 间距
   * @return 本网格
   */
  public FGrid rowGap(double value) {
    setRowGap(value);
    return this;
  }

  /**
   * 追加一个单元格。
   *
   * @param node   节点
   * @param row    行
   * @param column 列
   * @return 本网格
   */
  public FGrid add(Node node, int row, int column) {
    return add(node, row, column, 1, 1);
  }

  /**
   * 追加一个跨行 / 跨列单元格。
   *
   * @param node       节点
   * @param row        起始行
   * @param column     起始列
   * @param rowSpan    跨行数
   * @param columnSpan 跨列数
   * @return 本网格
   */
  public FGrid add(Node node, int row, int column, int rowSpan, int columnSpan) {
    Objects.requireNonNull(node, "node");
    if (row < 0 || column < 0) {
      throw new IllegalArgumentException("row / column must not be negative");
    }
    if (rowSpan < 1 || columnSpan < 1) {
      throw new IllegalArgumentException("rowSpan / columnSpan must be greater than 0");
    }
    if (column + columnSpan > columns) {
      throw new IllegalArgumentException("cell " + column + "+" + columnSpan + " is out of column range");
    }
    if (cellByNode.containsKey(node)) {
      throw new IllegalArgumentException("node is already in the grid");
    }
    Cell cell = new Cell(node, row, column, rowSpan, columnSpan);
    cells.add(cell);
    cellByNode.put(node, cell);
    getChildren().add(node);
    requestLayout();
    return this;
  }

  /**
   * 设置单元格对齐。
   *
   * @param node      节点
   * @param alignment 对齐
   */
  public static void setAlignment(Node node, Pos alignment) {
    Objects.requireNonNull(node, "node").getProperties().put(
        ALIGNMENT_KEY, Objects.requireNonNull(alignment, "alignment"));
  }

  /**
   * 单元格对齐。
   *
   * @param node 节点
   * @return 对齐，未设置时为 {@link Pos#TOP_LEFT}
   */
  public static Pos getAlignment(Node node) {
    Object value = Objects.requireNonNull(node, "node").getProperties().get(ALIGNMENT_KEY);
    return value instanceof Pos alignment ? alignment : Pos.TOP_LEFT;
  }

  /**
   * 设置单元格是否填满宽度。
   *
   * @param node  节点
   * @param value 是否填满
   */
  public static void setFillWidth(Node node, boolean value) {
    Objects.requireNonNull(node, "node").getProperties().put(FILL_WIDTH_KEY, value);
  }

  /**
   * 单元格是否填满宽度。
   *
   * @param node 节点
   * @return 是否填满，默认 {@code true}
   */
  public static boolean isFillWidth(Node node) {
    Object value = Objects.requireNonNull(node, "node").getProperties().get(FILL_WIDTH_KEY);
    return !(value instanceof Boolean fill) || fill;
  }

  /**
   * 设置单元格是否填满高度。
   *
   * @param node  节点
   * @param value 是否填满
   */
  public static void setFillHeight(Node node, boolean value) {
    Objects.requireNonNull(node, "node").getProperties().put(FILL_HEIGHT_KEY, value);
  }

  /**
   * 单元格是否填满高度。
   *
   * @param node 节点
   * @return 是否填满，默认 {@code true}
   */
  public static boolean isFillHeight(Node node) {
    Object value = Objects.requireNonNull(node, "node").getProperties().get(FILL_HEIGHT_KEY);
    return !(value instanceof Boolean fill) || fill;
  }

  @Override
  public Orientation getContentBias() {
    return Orientation.HORIZONTAL;
  }

  @Override
  protected double computeMinWidth(double height) {
    double[] widths = columnMinWidths();
    return sum(widths) + totalGapX() + horizontalInsets();
  }

  @Override
  protected double computePrefWidth(double height) {
    double[] widths = columnWidths(-1);
    return sum(widths) + totalGapX() + horizontalInsets();
  }

  @Override
  protected double computeMaxWidth(double height) {
    return Double.MAX_VALUE;
  }

  @Override
  protected double computeMinHeight(double width) {
    if (width < 0) {
      double[] widths = columnMinWidths();
      double[] heights = rowHeights(widths, true);
      return sum(heights) + totalGapY() + verticalInsets();
    }
    double[] widths = columnWidths(width - horizontalInsets());
    double[] heights = rowHeights(widths, true);
    return sum(heights) + totalGapY() + verticalInsets();
  }

  @Override
  protected double computePrefHeight(double width) {
    if (width < 0) {
      double[] widths = columnWidths(-1);
      double[] heights = rowHeights(widths, false);
      return sum(heights) + totalGapY() + verticalInsets();
    }
    double[] widths = columnWidths(width - horizontalInsets());
    double[] heights = rowHeights(widths, false);
    return sum(heights) + totalGapY() + verticalInsets();
  }

  @Override
  protected double computeMaxHeight(double width) {
    return Double.MAX_VALUE;
  }

  @Override
  protected void layoutChildren() {
    List<Cell> active = activeCells();
    if (active.isEmpty()) {
      return;
    }
    double contentWidth = Math.max(0, getWidth() - snappedLeftInset() - snappedRightInset());
    double[] widths = columnWidths(contentWidth);
    double[] heights = rowHeights(widths, false);
    double[] xs = positions(widths, snappedLeftInset(), snapSpaceX(getColumnGap()));
    double[] ys = positions(heights, snappedTopInset(), snapSpaceY(getRowGap()));

    for (Cell cell : active) {
      Node node = cell.node;
      double areaWidth = spanWidth(cell, widths);
      double areaHeight = spanHeight(cell, heights);
      double width = isFillWidth(node)
          ? snapSizeX(FlexMath.clamp(areaWidth, node.minWidth(-1), node.maxWidth(-1)))
          : snapSizeX(FlexMath.clamp(node.prefWidth(-1),
              node.minWidth(-1), node.maxWidth(-1)));
      width = Math.min(width, areaWidth);
      double height = isFillHeight(node)
          ? snapSizeY(FlexMath.clamp(areaHeight, node.minHeight(width), node.maxHeight(width)))
          : snapSizeY(FlexMath.clamp(node.prefHeight(width),
              node.minHeight(width), node.maxHeight(width)));
      height = Math.min(height, areaHeight);

      Pos alignment = getAlignment(node);
      double offsetX = hOffset(alignment.getHpos(), areaWidth, width);
      double offsetY = vOffset(alignment.getVpos(), areaHeight, height);
      node.resizeRelocate(snapPositionX(xs[cell.column] + offsetX),
          snapPositionY(ys[cell.row] + offsetY), width, height);
    }
  }

  @Override
  public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
    return CSS_META_DATA;
  }

  /**
   * 本类的 CSS 元数据。
   *
   * @return 元数据列表
   */
  public static List<CssMetaData<? extends Styleable, ?>> getClassCssMetaData() {
    return CSS_META_DATA;
  }

  /**
   * 计算列宽。
   *
   * @param contentWidth 内容宽度；{@code -1} 表示只取 pref
   * @return 每列宽度
   */
  private double[] columnWidths(double contentWidth) {
    List<Cell> active = activeCells();
    double[] mins = new double[columns];
    double[] prefs = new double[columns];
    double[] maxes = new double[columns];
    Arrays.fill(maxes, Double.MAX_VALUE);
    for (Cell cell : active) {
      Node node = cell.node;
      double min = snapSizeX(Math.max(0, node.minWidth(-1)));
      double pref = snapSizeX(FlexMath.clamp(node.prefWidth(-1), min, node.maxWidth(-1)));
      if (cell.columnSpan == 1) {
        mins[cell.column] = Math.max(mins[cell.column], min);
        prefs[cell.column] = Math.max(prefs[cell.column], pref);
      } else {
        double minShare = min / cell.columnSpan;
        double prefShare = pref / cell.columnSpan;
        for (int c = cell.column; c < cell.column + cell.columnSpan; c++) {
          mins[c] = Math.max(mins[c], minShare);
          prefs[c] = Math.max(prefs[c], prefShare);
        }
      }
    }
    for (int c = 0; c < columns; c++) {
      prefs[c] = Math.max(prefs[c], mins[c]);
    }
    double available = contentWidth < 0 ? -1 : Math.max(0, contentWidth - totalGapX());
    double[] widths = FlexMath.allocate(prefs, mins, maxes,
        columnWeights, columnWeights, available);
    for (int c = 0; c < columns; c++) {
      widths[c] = snapSizeX(widths[c]);
    }
    if (contentWidth >= 0) {
      double remainder = contentWidth - totalGapX() - sum(widths);
      int last = columns - 1;
      widths[last] = Math.max(mins[last], snapSizeX(widths[last] + remainder));
    }
    return widths;
  }

  /**
   * 计算列最小宽度。
   *
   * @return 每列最小宽度
   */
  private double[] columnMinWidths() {
    double[] mins = new double[columns];
    for (Cell cell : activeCells()) {
      double min = snapSizeX(Math.max(0, cell.node.minWidth(-1)));
      if (cell.columnSpan == 1) {
        mins[cell.column] = Math.max(mins[cell.column], min);
      } else {
        double share = min / cell.columnSpan;
        for (int c = cell.column; c < cell.column + cell.columnSpan; c++) {
          mins[c] = Math.max(mins[c], share);
        }
      }
    }
    return mins;
  }

  /**
   * 计算行高。
   *
   * @param widths  列宽
   * @param minimum 是否取最小高度
   * @return 每行高度
   */
  private double[] rowHeights(double[] widths, boolean minimum) {
    int rows = rowCount();
    double[] heights = new double[rows];
    for (Cell cell : activeCells()) {
      if (cell.rowSpan != 1) {
        continue;
      }
      double width = spanWidth(cell, widths);
      double height = minimum
          ? snapSizeY(cell.node.minHeight(width))
          : snapSizeY(FlexMath.clamp(cell.node.prefHeight(width),
              cell.node.minHeight(width), cell.node.maxHeight(width)));
      heights[cell.row] = Math.max(heights[cell.row], height);
    }
    for (Cell cell : activeCells()) {
      if (cell.rowSpan == 1) {
        continue;
      }
      double width = spanWidth(cell, widths);
      double need = minimum
          ? snapSizeY(cell.node.minHeight(width))
          : snapSizeY(FlexMath.clamp(cell.node.prefHeight(width),
              cell.node.minHeight(width), cell.node.maxHeight(width)));
      double current = totalGapY(cell.rowSpan);
      for (int r = cell.row; r < cell.row + cell.rowSpan; r++) {
        current += heights[r];
      }
      if (need > current) {
        heights[cell.row + cell.rowSpan - 1] += need - current;
      }
    }
    return heights;
  }

  /** 受管子节点对应的单元格。 */
  private List<Cell> activeCells() {
    List<Cell> active = new ArrayList<>();
    for (Cell cell : cells) {
      if (cell.node.isManaged()) {
        active.add(cell);
      }
    }
    return active;
  }

  /** 行数。 */
  private int rowCount() {
    int rows = 0;
    for (Cell cell : activeCells()) {
      rows = Math.max(rows, cell.row + cell.rowSpan);
    }
    return rows;
  }

  /** 单元格跨列后的宽度。 */
  private double spanWidth(Cell cell, double[] widths) {
    double total = totalGapX(cell.columnSpan);
    for (int c = cell.column; c < cell.column + cell.columnSpan; c++) {
      total += widths[c];
    }
    return total;
  }

  /** 单元格跨行后的高度。 */
  private double spanHeight(Cell cell, double[] heights) {
    double total = totalGapY(cell.rowSpan);
    for (int r = cell.row; r < cell.row + cell.rowSpan; r++) {
      total += heights[r];
    }
    return total;
  }

  /** 列 / 行起点。 */
  private static double[] positions(double[] sizes, double origin, double gap) {
    double[] positions = new double[sizes.length];
    double cursor = origin;
    for (int i = 0; i < sizes.length; i++) {
      positions[i] = cursor;
      cursor += sizes[i] + gap;
    }
    return positions;
  }

  /** 水平对齐偏移。 */
  private static double hOffset(HPos pos, double available, double size) {
    return switch (pos) {
      case LEFT -> 0;
      case CENTER -> (available - size) / 2;
      case RIGHT -> available - size;
    };
  }

  /** 垂直对齐偏移。 */
  private static double vOffset(VPos pos, double available, double size) {
    return switch (pos) {
      case TOP, BASELINE -> 0;
      case CENTER -> (available - size) / 2;
      case BOTTOM -> available - size;
    };
  }

  /** 数组求和。 */
  private static double sum(double[] values) {
    double total = 0;
    for (double value : values) {
      total += value;
    }
    return total;
  }

  /** 水平总间距。 */
  private double totalGapX() {
    return totalGapX(columns);
  }

  /** 指定跨度的水平总间距。 */
  private double totalGapX(int span) {
    return span > 1 ? snapSpaceX(getColumnGap()) * (span - 1) : 0;
  }

  /** 垂直总间距。 */
  private double totalGapY() {
    return totalGapY(rowCount());
  }

  /** 指定跨度的垂直总间距。 */
  private double totalGapY(int span) {
    return span > 1 ? snapSpaceY(getRowGap()) * (span - 1) : 0;
  }

  /** 水平内边距。 */
  private double horizontalInsets() {
    Insets insets = getInsets();
    return snapSpaceX(insets.getLeft()) + snapSpaceX(insets.getRight());
  }

  /** 垂直内边距。 */
  private double verticalInsets() {
    Insets insets = getInsets();
    return snapSpaceY(insets.getTop()) + snapSpaceY(insets.getBottom());
  }

  /** 一个单元格。 */
  private static final class Cell {

    /** 节点。 */
    private final Node node;

    /** 起始行。 */
    private final int row;

    /** 起始列。 */
    private final int column;

    /** 跨行数。 */
    private final int rowSpan;

    /** 跨列数。 */
    private final int columnSpan;

    /** 构造单元格。 */
    private Cell(Node node, int row, int column, int rowSpan, int columnSpan) {
      this.node = node;
      this.row = row;
      this.column = column;
      this.rowSpan = rowSpan;
      this.columnSpan = columnSpan;
    }
  }
}
