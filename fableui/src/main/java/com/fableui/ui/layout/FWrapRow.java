package com.fableui.ui.layout;

import com.fableui.ui.core.FStyleableDouble;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.css.CssMetaData;
import javafx.css.StyleConverter;
import javafx.css.Styleable;
import javafx.css.StyleableProperty;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

/**
 * 可换行的一维弹性行：先按可用宽度断行，再在每行内做 grow / shrink 与对齐。
 *
 * <p>
 * 这是 {@link FFlex} 的换行补充，不是 CSS Flexbox 的完整实现。支持：
 * </p>
 *
 * <ul>
 *   <li>水平断行：子节点按 pref 宽 + {@link #gap(double)} 放入当前行，放不下就换行；</li>
 *   <li>行间距：{@link #lineGap(double)}，也可由样式表 {@code -fx-line-spacing} 驱动；</li>
 *   <li>行内伸缩：复用 {@link FFlex#setGrow(Node, double)} / {@link FFlex#setShrink(Node, double)}；</li>
 *   <li>行内对齐：{@link #justify(FFlex.Justify)} / {@link #align(FFlex.Align)}，可逐子节点覆盖交叉轴；</li>
 *   <li>行高：取该行子节点 pref 高的最大值；{@link #fillCrossAxis(boolean)} 为真时拉伸到行高。</li>
 * </ul>
 *
 * <p>
 * 明确不支持：{@code flex-basis} 百分比、`order`、百分比 margin、基线对齐、RTL、CSS
 * {@code -fx-alignment}。容器本身不滚动；内容超出高度时由外层 ScrollPane 负责。
 * </p>
 */
public final class FWrapRow extends Pane {

  /** 水平间距属性：样式表 {@code -fx-spacing} 与代码 set 共用一个通道。 */
  private static final CssMetaData<FWrapRow, Number> SPACING_META =
      new CssMetaData<>("-fx-spacing", StyleConverter.getSizeConverter(), 0.0) {
        @Override
        public boolean isSettable(FWrapRow node) {
          return !node.spacing.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(FWrapRow node) {
          return node.spacing;
        }
      };

  /** 行间距属性：样式表 {@code -fx-line-spacing} 与代码 set 共用一个通道。 */
  private static final CssMetaData<FWrapRow, Number> LINE_SPACING_META =
      new CssMetaData<>("-fx-line-spacing", StyleConverter.getSizeConverter(), 0.0) {
        @Override
        public boolean isSettable(FWrapRow node) {
          return !node.lineSpacing.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(FWrapRow node) {
          return node.lineSpacing;
        }
      };

  /** 本类的 CSS 元数据。 */
  private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

  static {
    List<CssMetaData<? extends Styleable, ?>> metaData = new ArrayList<>(Pane.getClassCssMetaData());
    metaData.add(SPACING_META);
    metaData.add(LINE_SPACING_META);
    CSS_META_DATA = Collections.unmodifiableList(metaData);
  }

  /** 行内水平间距。 */
  private final FStyleableDouble spacing;

  /** 行与行之间的垂直间距。 */
  private final FStyleableDouble lineSpacing;

  /** 行内主轴对齐。 */
  private final ObjectProperty<FFlex.Justify> justify =
      new SimpleObjectProperty<>(FFlex.Justify.START);

  /** 行内交叉轴对齐。 */
  private final ObjectProperty<FFlex.Align> align =
      new SimpleObjectProperty<>(FFlex.Align.START);

  /** 是否把子节点拉伸到行高。 */
  private final BooleanProperty fillCrossAxis = new SimpleBooleanProperty(true);

  /** 构造空容器。 */
  public FWrapRow() {
    spacing = new FStyleableDouble(SPACING_META, this, "spacing", 0);
    lineSpacing = new FStyleableDouble(LINE_SPACING_META, this, "lineSpacing", 0);
    getStyleClass().add("f-wrap-row");
    spacing.addListener(observable -> requestLayout());
    lineSpacing.addListener(observable -> requestLayout());
    justify.addListener(observable -> requestLayout());
    align.addListener(observable -> requestLayout());
    fillCrossAxis.addListener(observable -> requestLayout());
  }

  /**
   * 新建空容器。
   *
   * @return 换行行容器
   */
  public static FWrapRow of() {
    return new FWrapRow();
  }

  /**
   * 水平间距属性。
   *
   * @return 间距属性
   */
  public DoubleProperty spacingProperty() {
    return spacing;
  }

  /**
   * 当前水平间距。
   *
   * @return 间距
   */
  public double getGap() {
    return spacing.get();
  }

  /**
   * 设置水平间距。
   *
   * @param value 间距
   */
  public void setGap(double value) {
    spacing.set(value);
  }

  /**
   * 链式设置水平间距。
   *
   * @param value 间距
   * @return 本容器
   */
  public FWrapRow gap(double value) {
    setGap(value);
    return this;
  }

  /**
   * 行间距属性。
   *
   * @return 行间距属性
   */
  public DoubleProperty lineSpacingProperty() {
    return lineSpacing;
  }

  /**
   * 当前行间距。
   *
   * @return 行间距
   */
  public double getLineGap() {
    return lineSpacing.get();
  }

  /**
   * 设置行间距。
   *
   * @param value 行间距
   */
  public void setLineGap(double value) {
    lineSpacing.set(value);
  }

  /**
   * 链式设置行间距。
   *
   * @param value 行间距
   * @return 本容器
   */
  public FWrapRow lineGap(double value) {
    setLineGap(value);
    return this;
  }

  /**
   * 行内主轴对齐属性。
   *
   * @return 主轴对齐属性
   */
  public ObjectProperty<FFlex.Justify> justifyProperty() {
    return justify;
  }

  /**
   * 当前行内主轴对齐。
   *
   * @return 主轴对齐
   */
  public FFlex.Justify getJustify() {
    return justify.get();
  }

  /**
   * 设置行内主轴对齐。
   *
   * @param value 主轴对齐
   */
  public void setJustify(FFlex.Justify value) {
    justify.set(Objects.requireNonNull(value, "justify"));
  }

  /**
   * 链式设置行内主轴对齐。
   *
   * @param value 主轴对齐
   * @return 本容器
   */
  public FWrapRow justify(FFlex.Justify value) {
    setJustify(value);
    return this;
  }

  /**
   * 行内交叉轴对齐属性。
   *
   * @return 交叉轴对齐属性
   */
  public ObjectProperty<FFlex.Align> alignProperty() {
    return align;
  }

  /**
   * 当前行内交叉轴对齐。
   *
   * @return 交叉轴对齐
   */
  public FFlex.Align getAlign() {
    return align.get();
  }

  /**
   * 设置行内交叉轴对齐。
   *
   * @param value 交叉轴对齐
   */
  public void setAlign(FFlex.Align value) {
    align.set(Objects.requireNonNull(value, "align"));
  }

  /**
   * 链式设置行内交叉轴对齐。
   *
   * @param value 交叉轴对齐
   * @return 本容器
   */
  public FWrapRow align(FFlex.Align value) {
    setAlign(value);
    return this;
  }

  /**
   * 是否把子节点拉伸到行高。
   *
   * @return 是否拉伸
   */
  public boolean isFillCrossAxis() {
    return fillCrossAxis.get();
  }

  /**
   * 设置是否把子节点拉伸到行高。
   *
   * @param value 是否拉伸
   */
  public void setFillCrossAxis(boolean value) {
    fillCrossAxis.set(value);
  }

  /**
   * 链式设置是否把子节点拉伸到行高。
   *
   * @param value 是否拉伸
   * @return 本容器
   */
  public FWrapRow fillCrossAxis(boolean value) {
    setFillCrossAxis(value);
    return this;
  }

  /**
   * 是否拉伸属性。
   *
   * @return 属性
   */
  public BooleanProperty fillCrossAxisProperty() {
    return fillCrossAxis;
  }

  /**
   * 批量追加子节点。
   *
   * @param nodes 子节点
   * @return 本容器
   */
  public FWrapRow add(Node... nodes) {
    Objects.requireNonNull(nodes, "nodes");
    getChildren().addAll(nodes);
    return this;
  }

  @Override
  public Orientation getContentBias() {
    return Orientation.HORIZONTAL;
  }

  @Override
  protected double computeMinWidth(double height) {
    double max = 0;
    for (Node child : managedChildren()) {
      max = Math.max(max, snapSizeX(child.minWidth(-1)));
    }
    return max + horizontalInsets();
  }

  @Override
  protected double computePrefWidth(double height) {
    List<Node> children = managedChildren();
    double total = totalGapX(children.size());
    for (Node child : children) {
      total += snapSizeX(FlexMath.clamp(child.prefWidth(-1),
          child.minWidth(-1), child.maxWidth(-1)));
    }
    return total + horizontalInsets();
  }

  @Override
  protected double computeMaxWidth(double height) {
    return Double.MAX_VALUE;
  }

  @Override
  protected double computeMinHeight(double width) {
    double max = 0;
    for (Node child : managedChildren()) {
      max = Math.max(max, snapSizeY(child.minHeight(-1)));
    }
    return max + verticalInsets();
  }

  @Override
  protected double computePrefHeight(double width) {
    List<Node> children = managedChildren();
    if (width < 0) {
      double max = 0;
      for (Node child : children) {
        max = Math.max(max, snapSizeY(child.prefHeight(-1)));
      }
      return max + verticalInsets();
    }
    List<Line> lines = buildLines(children, width - horizontalInsets());
    double total = verticalInsets();
    for (int i = 0; i < lines.size(); i++) {
      total += lines.get(i).height;
      if (i > 0) {
        total += snapSpaceY(getLineGap());
      }
    }
    return total;
  }

  @Override
  protected double computeMaxHeight(double width) {
    return Double.MAX_VALUE;
  }

  @Override
  protected void layoutChildren() {
    List<Node> children = managedChildren();
    if (children.isEmpty()) {
      return;
    }
    double contentWidth = Math.max(0, getWidth() - snappedLeftInset() - snappedRightInset());
    List<Line> lines = buildLines(children, contentWidth);
    double gap = snapSpaceX(getGap());
    double lineGap = snapSpaceY(getLineGap());
    double cursorY = snappedTopInset();
    for (Line line : lines) {
      double used = gap * Math.max(0, line.children.size() - 1);
      for (double width : line.widths) {
        used += width;
      }
      double extra = Math.max(0, contentWidth - used);
      double cursorX = snappedLeftInset();
      double spacing = gap;
      switch (getJustify()) {
        case START -> {
        }
        case CENTER -> cursorX += extra / 2;
        case END -> cursorX += extra;
        case SPACE_BETWEEN -> {
          if (line.children.size() > 1) {
            spacing += extra / (line.children.size() - 1);
          }
        }
        case SPACE_AROUND -> {
          double unit = extra / line.children.size();
          cursorX += unit / 2;
          spacing += unit;
        }
        case SPACE_EVENLY -> {
          double unit = extra / (line.children.size() + 1);
          cursorX += unit;
          spacing += unit;
        }
      }
      for (int i = 0; i < line.children.size(); i++) {
        Node child = line.children.get(i);
        FFlex.Align childAlign = line.aligns[i];
        double y = cursorY + FlexMath.crossOffset(childAlign, line.height, line.heights[i]);
        child.resizeRelocate(snapPositionX(cursorX), snapPositionY(y),
            snapSizeX(line.widths[i]), snapSizeY(line.heights[i]));
        cursorX += line.widths[i] + spacing;
      }
      cursorY += line.height + lineGap;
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
   * 按可用宽度断行并计算每行尺寸。
   *
   * @param children     受管子节点
   * @param contentWidth 内容宽度
   * @return 行列表
   */
  private List<Line> buildLines(List<Node> children, double contentWidth) {
    List<Line> lines = new ArrayList<>();
    List<Node> current = new ArrayList<>();
    double gap = snapSpaceX(getGap());
    double currentWidth = 0;
    for (Node child : children) {
      double childWidth = snapSizeX(FlexMath.clamp(child.prefWidth(-1),
          child.minWidth(-1), child.maxWidth(-1)));
      double nextWidth = current.isEmpty() ? childWidth : currentWidth + gap + childWidth;
      if (!current.isEmpty() && nextWidth > contentWidth) {
        lines.add(buildLine(current, contentWidth));
        current = new ArrayList<>();
        currentWidth = 0;
        nextWidth = childWidth;
      }
      current.add(child);
      currentWidth = nextWidth;
    }
    if (!current.isEmpty()) {
      lines.add(buildLine(current, contentWidth));
    }
    return lines;
  }

  /**
   * 计算一行内每个子节点的最终宽高。
   *
   * @param children     行内子节点
   * @param contentWidth 内容宽度
   * @return 行数据
   */
  private Line buildLine(List<Node> children, double contentWidth) {
    int count = children.size();
    double gap = snapSpaceX(getGap());
    double[] prefs = new double[count];
    double[] mins = new double[count];
    double[] maxes = new double[count];
    double[] grows = new double[count];
    double[] shrinks = new double[count];
    for (int i = 0; i < count; i++) {
      Node child = children.get(i);
      mins[i] = snapSizeX(Math.max(0, child.minWidth(-1)));
      maxes[i] = child.maxWidth(-1);
      if (maxes[i] != Double.MAX_VALUE) {
        maxes[i] = snapSizeX(maxes[i]);
      }
      prefs[i] = snapSizeX(FlexMath.clamp(child.prefWidth(-1), mins[i], maxes[i]));
      grows[i] = FFlex.getGrow(child);
      shrinks[i] = FFlex.getShrink(child);
    }
    double available = Math.max(0, contentWidth - gap * Math.max(0, count - 1));
    double[] widths = FlexMath.allocate(prefs, mins, maxes, grows, shrinks, available);
    for (int i = 0; i < count; i++) {
      widths[i] = snapSizeX(widths[i]);
    }

    double[] prefHeights = new double[count];
    double[] minHeights = new double[count];
    double[] maxHeights = new double[count];
    double lineHeight = 0;
    for (int i = 0; i < count; i++) {
      Node child = children.get(i);
      minHeights[i] = snapSizeY(Math.max(0, child.minHeight(widths[i])));
      maxHeights[i] = child.maxHeight(widths[i]);
      if (maxHeights[i] != Double.MAX_VALUE) {
        maxHeights[i] = snapSizeY(maxHeights[i]);
      }
      prefHeights[i] = snapSizeY(FlexMath.clamp(child.prefHeight(widths[i]),
          minHeights[i], maxHeights[i]));
      lineHeight = Math.max(lineHeight, prefHeights[i]);
    }

    double[] heights = new double[count];
    FFlex.Align[] aligns = new FFlex.Align[count];
    for (int i = 0; i < count; i++) {
      FFlex.Align alignSelf = FFlex.getAlignSelf(children.get(i));
      aligns[i] = alignSelf != null ? alignSelf : getAlign();
      boolean fill = isFillCrossAxis() || aligns[i] == FFlex.Align.STRETCH;
      heights[i] = snapSizeY(fill
          ? FlexMath.clamp(lineHeight, minHeights[i], maxHeights[i])
          : prefHeights[i]);
    }
    return new Line(children, widths, heights, aligns, lineHeight);
  }

  /** 只统计受管子节点。 */
  private List<Node> managedChildren() {
    List<Node> result = new ArrayList<>();
    for (Node child : getChildren()) {
      if (child.isManaged()) {
        result.add(child);
      }
    }
    return result;
  }

  /** 子节点之间的水平总间距。 */
  private double totalGapX(int count) {
    return count > 1 ? snapSpaceX(getGap()) * (count - 1) : 0;
  }

  /** 水平内边距（取吸附后的值）。 */
  private double horizontalInsets() {
    Insets insets = getInsets();
    return snapSpaceX(insets.getLeft()) + snapSpaceX(insets.getRight());
  }

  /** 垂直内边距（取吸附后的值）。 */
  private double verticalInsets() {
    Insets insets = getInsets();
    return snapSpaceY(insets.getTop()) + snapSpaceY(insets.getBottom());
  }

  /** 一行子节点的最终尺寸与对齐。 */
  private static final class Line {

    /** 行内子节点。 */
    private final List<Node> children;

    /** 每个子节点的最终宽度。 */
    private final double[] widths;

    /** 每个子节点的最终高度。 */
    private final double[] heights;

    /** 每个子节点的交叉轴对齐。 */
    private final FFlex.Align[] aligns;

    /** 行高。 */
    private final double height;

    /** 构造一行。 */
    private Line(List<Node> children, double[] widths, double[] heights,
                 FFlex.Align[] aligns, double height) {
      this.children = children;
      this.widths = widths;
      this.heights = heights;
      this.aligns = aligns;
      this.height = height;
    }
  }
}
