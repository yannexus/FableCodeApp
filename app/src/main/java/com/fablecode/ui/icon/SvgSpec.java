package com.fablecode.ui.icon;

import java.util.List;
import java.util.Map;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * 解析后的 SVG 图标模型（不可变）。
 *
 * <p>
 * 只描述「有什么节点、各自什么样式」，不持有任何 JavaFX 节点 —— 节点不能共享（一个节点只能有一个父），
 * 所以每次 {@link FIconRegistry#of} 都按这份模型新建实例。模型本身可以跨线程共享。
 * </p>
 */
final class SvgSpec {

  /** viewBox 左上角 x。 */
  final double minX;

  /** viewBox 左上角 y。 */
  final double minY;

  /** viewBox 宽度（图标坐标系里的「原始尺寸」）。 */
  final double width;

  /** viewBox 高度。 */
  final double height;

  /** {@code <svg>} 根元素（其 children 才是要画的形状）。 */
  final Element root;

  /**
   * 构造。
   *
   * @param minX   viewBox 左上角 x
   * @param minY   viewBox 左上角 y
   * @param width  viewBox 宽度
   * @param height viewBox 高度
   * @param root   根元素
   */
  SvgSpec(double minX, double minY, double width, double height, Element root) {
    this.minX = minX;
    this.minY = minY;
    this.width = width;
    this.height = height;
    this.root = root;
  }

  /**
   * 画刷来源。SVG 的 {@code fill} / {@code stroke} 有四种状态，必须区分：
   * 未指定（按规范 fill 默认黑、stroke 默认无）、{@code none}、{@code currentColor}、具体颜色。
   *
   * <p>
   * 前三种要跟着主题走（加 CSS style class），最后一种是图标自带颜色（多色 / 品牌 logo），不能被主题覆盖。
   * </p>
   */
  static final class PaintSpec {

    /** 来源种类。 */
    enum Kind {
      /** 未指定。 */
      UNSET,
      /** {@code none}。 */
      NONE,
      /** {@code currentColor}（跟随主题）。 */
      CURRENT,
      /** 具体颜色。 */
      COLOR
    }

    /** 未指定（用于继承：父级也没有）。 */
    static final PaintSpec UNSET = new PaintSpec(Kind.UNSET, null);

    /** {@code none}。 */
    static final PaintSpec NONE = new PaintSpec(Kind.NONE, null);

    /** {@code currentColor}。 */
    static final PaintSpec CURRENT = new PaintSpec(Kind.CURRENT, null);

    /** 来源种类。 */
    final Kind kind;

    /** 具体颜色（仅 {@link Kind#COLOR} 时非空）。 */
    final Color color;

    /**
     * 构造。
     *
     * @param kind  来源种类
     * @param color 具体颜色
     */
    private PaintSpec(Kind kind, Color color) {
      this.kind = kind;
      this.color = color;
    }

    /**
     * 具体颜色。
     *
     * @param color 颜色
     * @return 画刷来源
     */
    static PaintSpec of(Color color) {
      return new PaintSpec(Kind.COLOR, color);
    }

    /**
     * 是否需要跟随主题（未指定 fill / currentColor 都算）。
     *
     * @return true 表示应由 CSS 或调用方给色
     */
    boolean themed() {
      return kind == Kind.CURRENT || kind == Kind.UNSET;
    }
  }

  /**
   * 继承合并后的呈现属性（SVG 里 fill / stroke / stroke-width / linecap / linejoin / miterlimit /
   * dasharray / fill-rule / *-opacity 都是可继承属性）。
   */
  static final class Style {

    /** 填充。 */
    final PaintSpec fill;

    /** 描边。 */
    final PaintSpec stroke;

    /** 描边宽度（viewBox 单位；{@code NaN} 表示未指定）。 */
    final double strokeWidth;

    /** 线端样式（{@code null} 表示未指定）。 */
    final StrokeLineCap lineCap;

    /** 转角样式（{@code null} 表示未指定）。 */
    final StrokeLineJoin lineJoin;

    /** 尖角上限（{@code NaN} 表示未指定）。 */
    final double miterLimit;

    /** 虚线模式（{@code null} 表示未指定）。 */
    final List<Double> dashArray;

    /** 是否 even-odd 填充规则。 */
    final boolean evenOdd;

    /** 填充不透明度（{@code NaN} 表示未指定）。 */
    final double fillOpacity;

    /** 描边不透明度（{@code NaN} 表示未指定）。 */
    final double strokeOpacity;

    /**
     * 构造。
     *
     * @param fill          填充
     * @param stroke        描边
     * @param strokeWidth   描边宽度
     * @param lineCap       线端样式
     * @param lineJoin      转角样式
     * @param miterLimit    尖角上限
     * @param dashArray     虚线模式
     * @param evenOdd       是否 even-odd
     * @param fillOpacity   填充不透明度
     * @param strokeOpacity 描边不透明度
     */
    Style(PaintSpec fill, PaintSpec stroke, double strokeWidth, StrokeLineCap lineCap,
        StrokeLineJoin lineJoin, double miterLimit, List<Double> dashArray, boolean evenOdd,
        double fillOpacity, double strokeOpacity) {
      this.fill = fill;
      this.stroke = stroke;
      this.strokeWidth = strokeWidth;
      this.lineCap = lineCap;
      this.lineJoin = lineJoin;
      this.miterLimit = miterLimit;
      this.dashArray = dashArray;
      this.evenOdd = evenOdd;
      this.fillOpacity = fillOpacity;
      this.strokeOpacity = strokeOpacity;
    }
  }

  /**
   * 一个待建设的元素（{@code <g>} 或形状）。
   */
  static final class Element {

    /** 元素名（小写，如 {@code path} / {@code g}）。 */
    final String tag;

    /** 几何属性原样保留（{@code d} / {@code cx} / {@code points} …），建设时再解析。 */
    final Map<String, String> attrs;

    /** 已合并父级后的呈现属性。 */
    final Style style;

    /** transform 操作串（按出现顺序，建设时逐个转成 JavaFX Transform）。 */
    final List<String> transforms;

    /** 本元素的不透明度（{@code NaN} 表示未指定；不继承，作用于整个元素）。 */
    final double opacity;

    /** 子元素（仅 {@code <g>} 与 {@code <svg>} 有）。 */
    final List<Element> children;

    /**
     * 构造。
     *
     * @param tag        元素名
     * @param attrs      几何属性
     * @param style      呈现属性
     * @param transforms transform 操作串
     * @param opacity    不透明度
     * @param children   子元素
     */
    Element(String tag, Map<String, String> attrs, Style style, List<String> transforms,
        double opacity, List<Element> children) {
      this.tag = tag;
      this.attrs = attrs;
      this.style = style;
      this.transforms = transforms;
      this.opacity = opacity;
      this.children = children;
    }
  }
}
