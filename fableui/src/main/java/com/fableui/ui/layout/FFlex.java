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
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 一维弹性布局：按行或按列排列子节点，支持间距、伸缩权重与双轴对齐。
 *
 * <p>
 * 这是 FableUI 的通用布局原语，<b>不是 CSS Flexbox 的完整实现</b>。刻意只覆盖
 * 通用界面最常用的子集，保证测量与布局行为可预测：
 * </p>
 *
 * <ul>
 *   <li>主轴：{@link Direction#ROW} 或 {@link Direction#COLUMN}；</li>
 *   <li>间距：{@link #gap(double)}，也可由样式表 {@code -fx-spacing} 驱动；</li>
 *   <li>伸缩：{@link #setGrow(Node, double)} / {@link #setShrink(Node, double)} 权重；</li>
 *   <li>对齐：主轴 {@link Justify}，交叉轴 {@link Align}，可逐子节点覆盖交叉轴；</li>
 *   <li>尺寸：尊重子节点自身的 min / pref / max，不在未声明时改写子节点约束。</li>
 * </ul>
 *
 * <p>
 * 明确不支持：{@code flex-basis} 百分比、{@code order}、百分比 margin、基线对齐、
 * 换行、RTL 镜像与 CSS {@code -fx-alignment}。这些语义要么在 JavaFX 中没有稳定等价物，
 * 要么需要多轮测量；半实现会让调用方误以为行为与浏览器一致。
 * </p>
 *
 * <p>
 * 用法：
 * </p>
 *
 * <pre>{@code
 * FFlex row = FFlex.row()
 *     .gap(8)
 *     .align(FFlex.Align.CENTER)
 *     .add(title, FFlex.spacer(), actions);
 * FFlex.setGrow(title, 1);
 * }</pre>
 *
 * <p>
 * 交叉轴默认拉伸（与 {@code HBox}/{@code VBox} 的 {@code fillHeight}/{@code fillWidth}
 * 默认值一致）；需要按子节点自身高度或宽度对齐时调用 {@link #fillCrossAxis(boolean)}。
 * </p>
 */
public final class FFlex extends Pane {

  /** 主轴方向。 */
  public enum Direction {

    /** 水平排列。 */
    ROW,

    /** 垂直排列。 */
    COLUMN
  }

  /** 主轴对齐方式。 */
  public enum Justify {

    /** 靠主轴起点。 */
    START,

    /** 居中。 */
    CENTER,

    /** 靠主轴终点。 */
    END,

    /** 首尾贴边，剩余空间平均分到子节点之间。 */
    SPACE_BETWEEN,

    /** 每个子节点两侧各占一份剩余空间。 */
    SPACE_AROUND,

    /** 所有间隙（含首尾）平均分配剩余空间。 */
    SPACE_EVENLY
  }

  /** 交叉轴对齐方式。 */
  public enum Align {

    /** 靠交叉轴起点。 */
    START,

    /** 居中。 */
    CENTER,

    /** 靠交叉轴终点。 */
    END,

    /** 拉伸到交叉轴可用尺寸（受子节点 max 约束）。 */
    STRETCH
  }

  /** 子节点 grow 权重在 {@code Node.getProperties()} 里的键。 */
  private static final Object GROW_KEY = new Object();

  /** 子节点 shrink 权重在 {@code Node.getProperties()} 里的键。 */
  private static final Object SHRINK_KEY = new Object();

  /** 子节点交叉轴对齐覆盖在 {@code Node.getProperties()} 里的键。 */
  private static final Object ALIGN_SELF_KEY = new Object();

  /** 间距属性：样式表 {@code -fx-spacing} 与代码 set 共用一个通道。 */
  private static final CssMetaData<FFlex, Number> SPACING_META =
      new CssMetaData<>("-fx-spacing", StyleConverter.getSizeConverter(), 0.0) {
        @Override
        public boolean isSettable(FFlex node) {
          return !node.spacing.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(FFlex node) {
          return node.spacing;
        }
      };

  /** 本类的 CSS 元数据：在 {@link Pane} 的基础上追加 {@code -fx-spacing}。 */
  private static final List<CssMetaData<? extends Styleable, ?>> CSS_META_DATA;

  static {
    List<CssMetaData<? extends Styleable, ?>> metaData = new ArrayList<>(Pane.getClassCssMetaData());
    metaData.add(SPACING_META);
    CSS_META_DATA = Collections.unmodifiableList(metaData);
  }

  /** 主轴方向，构造后不可变。 */
  private final Direction direction;

  /** 子节点间距。 */
  private final FStyleableDouble spacing;

  /** 主轴对齐。 */
  private final ObjectProperty<Justify> justify = new SimpleObjectProperty<>(Justify.START);

  /** 交叉轴对齐。 */
  private final ObjectProperty<Align> align = new SimpleObjectProperty<>(Align.START);

  /** 交叉轴是否拉伸子节点。 */
  private final BooleanProperty fillCrossAxis = new SimpleBooleanProperty(true);

  /**
   * 构造一个指定方向的弹性容器。
   *
   * @param direction 主轴方向
   */
  public FFlex(Direction direction) {
    this.direction = Objects.requireNonNull(direction, "direction");
    this.spacing = new FStyleableDouble(SPACING_META, this, "spacing", 0);
    getStyleClass().addAll("f-flex",
        direction == Direction.ROW ? "f-flex-row" : "f-flex-column");
    spacing.addListener(observable -> requestLayout());
    justify.addListener(observable -> requestLayout());
    align.addListener(observable -> requestLayout());
    fillCrossAxis.addListener(observable -> requestLayout());
  }

  /**
   * 新建水平弹性容器。
   *
   * @return 水平容器
   */
  public static FFlex row() {
    return new FFlex(Direction.ROW);
  }

  /**
   * 新建垂直弹性容器。
   *
   * @return 垂直容器
   */
  public static FFlex column() {
    return new FFlex(Direction.COLUMN);
  }

  /**
   * 主轴方向。
   *
   * @return 方向
   */
  public Direction getDirection() {
    return direction;
  }

  /**
   * 子节点间距属性。
   *
   * @return 间距属性
   */
  public DoubleProperty spacingProperty() {
    return spacing;
  }

  /**
   * 当前间距。
   *
   * @return 间距
   */
  public double getGap() {
    return spacing.get();
  }

  /**
   * 设置间距。
   *
   * @param gap 间距
   */
  public void setGap(double gap) {
    spacing.set(gap);
  }

  /**
   * 链式设置间距。
   *
   * @param gap 间距
   * @return 本容器
   */
  public FFlex gap(double gap) {
    setGap(gap);
    return this;
  }

  /**
   * 主轴对齐属性。
   *
   * @return 主轴对齐属性
   */
  public ObjectProperty<Justify> justifyProperty() {
    return justify;
  }

  /**
   * 当前主轴对齐。
   *
   * @return 主轴对齐
   */
  public Justify getJustify() {
    return justify.get();
  }

  /**
   * 设置主轴对齐。
   *
   * @param value 主轴对齐
   */
  public void setJustify(Justify value) {
    justify.set(Objects.requireNonNull(value, "justify"));
  }

  /**
   * 链式设置主轴对齐。
   *
   * @param value 主轴对齐
   * @return 本容器
   */
  public FFlex justify(Justify value) {
    setJustify(value);
    return this;
  }

  /**
   * 交叉轴对齐属性。
   *
   * @return 交叉轴对齐属性
   */
  public ObjectProperty<Align> alignProperty() {
    return align;
  }

  /**
   * 当前交叉轴对齐。
   *
   * @return 交叉轴对齐
   */
  public Align getAlign() {
    return align.get();
  }

  /**
   * 设置交叉轴对齐。
   *
   * @param value 交叉轴对齐
   */
  public void setAlign(Align value) {
    align.set(Objects.requireNonNull(value, "align"));
  }

  /**
   * 链式设置交叉轴对齐。
   *
   * @param value 交叉轴对齐
   * @return 本容器
   */
  public FFlex align(Align value) {
    setAlign(value);
    return this;
  }

  /**
   * 交叉轴是否拉伸。
   *
   * @return 是否拉伸
   */
  public boolean isFillCrossAxis() {
    return fillCrossAxis.get();
  }

  /**
   * 设置交叉轴是否拉伸。
   *
   * @param value 是否拉伸
   */
  public void setFillCrossAxis(boolean value) {
    fillCrossAxis.set(value);
  }

  /**
   * 链式设置交叉轴是否拉伸。
   *
   * @param value 是否拉伸
   * @return 本容器
   */
  public FFlex fillCrossAxis(boolean value) {
    setFillCrossAxis(value);
    return this;
  }

  /**
   * 交叉轴是否拉伸属性。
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
  public FFlex add(Node... nodes) {
    Objects.requireNonNull(nodes, "nodes");
    getChildren().addAll(nodes);
    return this;
  }

  /**
   * 设置子节点的 grow 权重。
   *
   * @param node  子节点
   * @param grow  权重，必须是非负有限值
   */
  public static void setGrow(Node node, double grow) {
    requireFiniteNonNegative(grow, "grow");
    Objects.requireNonNull(node, "node").getProperties().put(GROW_KEY, grow);
  }

  /**
   * 子节点的 grow 权重。
   *
   * @param node 子节点
   * @return 权重，未设置时为 0
   */
  public static double getGrow(Node node) {
    Object value = Objects.requireNonNull(node, "node").getProperties().get(GROW_KEY);
    return value instanceof Number number ? number.doubleValue() : 0;
  }

  /**
   * 设置子节点的 shrink 权重。
   *
   * @param node   子节点
   * @param shrink 权重，必须是非负有限值
   */
  public static void setShrink(Node node, double shrink) {
    requireFiniteNonNegative(shrink, "shrink");
    Objects.requireNonNull(node, "node").getProperties().put(SHRINK_KEY, shrink);
  }

  /**
   * 子节点的 shrink 权重。
   *
   * @param node 子节点
   * @return 权重，未设置时为 1
   */
  public static double getShrink(Node node) {
    Object value = Objects.requireNonNull(node, "node").getProperties().get(SHRINK_KEY);
    return value instanceof Number number ? number.doubleValue() : 1;
  }

  /**
   * 覆盖单个子节点的交叉轴对齐。
   *
   * @param node  子节点
   * @param value 对齐方式
   */
  public static void setAlignSelf(Node node, Align value) {
    Objects.requireNonNull(node, "node").getProperties().put(
        ALIGN_SELF_KEY, Objects.requireNonNull(value, "alignSelf"));
  }

  /**
   * 单个子节点的交叉轴对齐。
   *
   * @param node 子节点
   * @return 覆盖值，未设置时为 {@code null}
   */
  public static Align getAlignSelf(Node node) {
    Object value = Objects.requireNonNull(node, "node").getProperties().get(ALIGN_SELF_KEY);
    return value instanceof Align alignSelf ? alignSelf : null;
  }

  /**
   * 新建一个可双向伸展的弹性占位节点。
   *
   * <p>
   * 同时设置 {@code HBox}/{@code VBox} 的 grow，便于在旧容器与新容器之间渐进迁移；
   * 在 {@link FFlex} 里走的是自身的 grow 权重。
   * </p>
   *
   * @return 占位节点
   */
  public static Region spacer() {
    Region spacer = new Region();
    spacer.setMinSize(0, 0);
    spacer.setPrefSize(0, 0);
    spacer.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    setGrow(spacer, 1);
    HBox.setHgrow(spacer, Priority.ALWAYS);
    VBox.setVgrow(spacer, Priority.ALWAYS);
    return spacer;
  }

  @Override
  public Orientation getContentBias() {
    return direction == Direction.ROW ? Orientation.HORIZONTAL : Orientation.VERTICAL;
  }

  @Override
  protected double computeMinWidth(double height) {
    List<Node> children = managedChildren();
    if (direction == Direction.COLUMN) {
      double max = 0;
      if (height < 0) {
        for (Node child : children) {
          max = Math.max(max, snapSizeX(child.minWidth(-1)));
        }
      } else {
        double[] sizes = columnSizes(children, height - verticalInsets());
        for (int i = 0; i < children.size(); i++) {
          Node child = children.get(i);
          max = Math.max(max, snapSizeX(FlexMath.clamp(child.minWidth(sizes[i]),
              child.minWidth(sizes[i]), child.maxWidth(sizes[i]))));
        }
      }
      return max + horizontalInsets();
    }
    double total = 0;
    double availableHeight = height >= 0 ? height - verticalInsets() : -1;
    for (Node child : children) {
      total += snapSizeX(child.minWidth(availableHeight));
    }
    return total + totalGapX(children.size()) + horizontalInsets();
  }

  @Override
  protected double computePrefWidth(double height) {
    List<Node> children = managedChildren();
    if (direction == Direction.COLUMN) {
      double max = 0;
      if (height < 0) {
        for (Node child : children) {
          max = Math.max(max, snapSizeX(child.prefWidth(-1)));
        }
      } else {
        double[] sizes = columnSizes(children, height - verticalInsets());
        for (int i = 0; i < children.size(); i++) {
          Node child = children.get(i);
          max = Math.max(max, snapSizeX(FlexMath.clamp(child.prefWidth(sizes[i]),
              child.minWidth(sizes[i]), child.maxWidth(sizes[i]))));
        }
      }
      return max + horizontalInsets();
    }
    double total = 0;
    double availableHeight = height >= 0 ? height - verticalInsets() : -1;
    for (Node child : children) {
      total += snapSizeX(FlexMath.clamp(child.prefWidth(availableHeight),
          child.minWidth(availableHeight), child.maxWidth(availableHeight)));
    }
    return total + totalGapX(children.size()) + horizontalInsets();
  }

  @Override
  protected double computeMaxWidth(double height) {
    return Double.MAX_VALUE;
  }

  @Override
  protected double computeMinHeight(double width) {
    List<Node> children = managedChildren();
    if (direction == Direction.ROW) {
      double max = 0;
      if (width < 0) {
        for (Node child : children) {
          max = Math.max(max, snapSizeY(child.minHeight(-1)));
        }
      } else {
        double[] sizes = rowSizes(children, width - horizontalInsets());
        for (int i = 0; i < children.size(); i++) {
          Node child = children.get(i);
          max = Math.max(max, snapSizeY(FlexMath.clamp(child.minHeight(sizes[i]),
              child.minHeight(sizes[i]), child.maxHeight(sizes[i]))));
        }
      }
      return max + verticalInsets();
    }
    double total = 0;
    double availableWidth = width >= 0 ? width - horizontalInsets() : -1;
    for (Node child : children) {
      total += snapSizeY(child.minHeight(availableWidth));
    }
    return total + totalGapY(children.size()) + verticalInsets();
  }

  @Override
  protected double computePrefHeight(double width) {
    List<Node> children = managedChildren();
    if (direction == Direction.ROW) {
      double max = 0;
      if (width < 0) {
        for (Node child : children) {
          max = Math.max(max, snapSizeY(child.prefHeight(-1)));
        }
      } else {
        double[] sizes = rowSizes(children, width - horizontalInsets());
        for (int i = 0; i < children.size(); i++) {
          Node child = children.get(i);
          max = Math.max(max, snapSizeY(FlexMath.clamp(child.prefHeight(sizes[i]),
              child.minHeight(sizes[i]), child.maxHeight(sizes[i]))));
        }
      }
      return max + verticalInsets();
    }
    double total = 0;
    for (Node child : children) {
      total += snapSizeY(FlexMath.clamp(child.prefHeight(width),
          child.minHeight(width), child.maxHeight(width)));
    }
    return total + totalGapY(children.size()) + verticalInsets();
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
    double contentHeight = Math.max(0, getHeight() - snappedTopInset() - snappedBottomInset());
    if (direction == Direction.ROW) {
      layoutRow(children, contentWidth, contentHeight);
    } else {
      layoutColumn(children, contentWidth, contentHeight);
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

  /** 水平排列的测量与布局。 */
  private void layoutRow(List<Node> children, double contentWidth, double contentHeight) {
    int count = children.size();
    double[] sizes = rowSizes(children, contentWidth);

    double used = totalGapX(count);
    for (double size : sizes) {
      used += size;
    }
    double extra = Math.max(0, contentWidth - used);
    double cursor = snappedLeftInset();
    double spacing = snapSpaceX(getGap());
    switch (getJustify()) {
      case START -> {
      }
      case CENTER -> cursor += extra / 2;
      case END -> cursor += extra;
      case SPACE_BETWEEN -> {
        if (count > 1) {
          spacing += extra / (count - 1);
        }
      }
      case SPACE_AROUND -> {
        double unit = extra / count;
        cursor += unit / 2;
        spacing += unit;
      }
      case SPACE_EVENLY -> {
        double unit = extra / (count + 1);
        cursor += unit;
        spacing += unit;
      }
    }

    for (int i = 0; i < count; i++) {
      Node child = children.get(i);
      double width = sizes[i];
      Align childAlign = alignOf(child);
      boolean fill = isFillCrossAxis() || childAlign == Align.STRETCH;
      double height = snapSizeY(fill
          ? FlexMath.clamp(contentHeight, child.minHeight(width), child.maxHeight(width))
          : FlexMath.clamp(child.prefHeight(width), child.minHeight(width), child.maxHeight(width)));
      double y = snappedTopInset() + FlexMath.crossOffset(childAlign, contentHeight, height);
      child.resizeRelocate(snapPositionX(cursor), snapPositionY(y),
          snapSizeX(width), snapSizeY(height));
      cursor += width + spacing;
    }
  }

  /** 垂直排列的测量与布局。 */
  private void layoutColumn(List<Node> children, double contentWidth, double contentHeight) {
    int count = children.size();
    double[] sizes = columnSizes(children, contentHeight);

    double used = totalGapY(count);
    for (double size : sizes) {
      used += size;
    }
    double extra = Math.max(0, contentHeight - used);
    double cursor = snappedTopInset();
    double spacing = snapSpaceY(getGap());
    switch (getJustify()) {
      case START -> {
      }
      case CENTER -> cursor += extra / 2;
      case END -> cursor += extra;
      case SPACE_BETWEEN -> {
        if (count > 1) {
          spacing += extra / (count - 1);
        }
      }
      case SPACE_AROUND -> {
        double unit = extra / count;
        cursor += unit / 2;
        spacing += unit;
      }
      case SPACE_EVENLY -> {
        double unit = extra / (count + 1);
        cursor += unit;
        spacing += unit;
      }
    }

    for (int i = 0; i < count; i++) {
      Node child = children.get(i);
      double height = sizes[i];
      Align childAlign = alignOf(child);
      boolean fill = isFillCrossAxis() || childAlign == Align.STRETCH;
      double width = snapSizeX(fill
          ? FlexMath.clamp(contentWidth, child.minWidth(height), child.maxWidth(height))
          : FlexMath.clamp(child.prefWidth(height), child.minWidth(height), child.maxWidth(height)));
      double x = snappedLeftInset() + FlexMath.crossOffset(childAlign, contentWidth, width);
      child.resizeRelocate(snapPositionX(x), snapPositionY(cursor),
          snapSizeX(width), snapSizeY(height));
      cursor += height + spacing;
    }
  }

  /**
   * 计算水平排列在给定内容宽度下的子节点宽度。
   *
   * @param children     子节点
   * @param contentWidth 内容宽度；{@code -1} 表示只取 pref
   * @return 每个子节点的最终宽度
   */
  private double[] rowSizes(List<Node> children, double contentWidth) {
    int count = children.size();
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
      grows[i] = getGrow(child);
      shrinks[i] = getShrink(child);
    }
    double available = contentWidth < 0 ? -1 : Math.max(0, contentWidth - totalGapX(count));
    double[] sizes = FlexMath.allocate(prefs, mins, maxes, grows, shrinks, available);
    for (int i = 0; i < count; i++) {
      sizes[i] = snapSizeX(sizes[i]);
    }
    return sizes;
  }

  /**
   * 计算垂直排列在给定内容高度下的子节点高度。
   *
   * @param children      子节点
   * @param contentHeight 内容高度；{@code -1} 表示只取 pref
   * @return 每个子节点的最终高度
   */
  private double[] columnSizes(List<Node> children, double contentHeight) {
    int count = children.size();
    double[] prefs = new double[count];
    double[] mins = new double[count];
    double[] maxes = new double[count];
    double[] grows = new double[count];
    double[] shrinks = new double[count];
    for (int i = 0; i < count; i++) {
      Node child = children.get(i);
      mins[i] = snapSizeY(Math.max(0, child.minHeight(-1)));
      maxes[i] = child.maxHeight(-1);
      if (maxes[i] != Double.MAX_VALUE) {
        maxes[i] = snapSizeY(maxes[i]);
      }
      prefs[i] = snapSizeY(FlexMath.clamp(child.prefHeight(-1), mins[i], maxes[i]));
      grows[i] = getGrow(child);
      shrinks[i] = getShrink(child);
    }
    double available = contentHeight < 0 ? -1 : Math.max(0, contentHeight - totalGapY(count));
    double[] sizes = FlexMath.allocate(prefs, mins, maxes, grows, shrinks, available);
    for (int i = 0; i < count; i++) {
      sizes[i] = snapSizeY(sizes[i]);
    }
    return sizes;
  }

  /** 子节点交叉轴对齐：优先使用逐子节点覆盖。 */
  private Align alignOf(Node child) {
    Align alignSelf = getAlignSelf(child);
    return alignSelf != null ? alignSelf : getAlign();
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

  /** 子节点之间的垂直总间距。 */
  private double totalGapY(int count) {
    return count > 1 ? snapSpaceY(getGap()) * (count - 1) : 0;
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

  /** 权重必须是非负有限值。 */
  private static void requireFiniteNonNegative(double value, String name) {
    if (!Double.isFinite(value) || value < 0) {
      throw new IllegalArgumentException(name + " must be a non-negative finite value: " + value);
    }
  }
}
