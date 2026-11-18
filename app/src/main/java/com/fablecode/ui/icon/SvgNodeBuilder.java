package com.fablecode.ui.icon;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Polyline;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.Shape;
import javafx.scene.transform.Affine;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Transform;
import javafx.scene.transform.Translate;

/**
 * {@link SvgSpec} → JavaFX 节点。
 *
 * <p>
 * <b>没有任何路径几何运算</b>：7 种形状各自映射到 JavaFX 原生节点（{@code SVGPath} 直接吃 path data），
 * 旧实现里「把 circle / rect / line 拼成 {@code Path2D}」和「自己乘 transform 矩阵」的算术整段作废。
 * </p>
 *
 * <p>
 * <b>着色分两类</b>（决定主题能不能覆盖）：
 * </p>
 * <ul>
 * <li>跟随主题的形状（{@code fill} 未指定或 {@code currentColor}、{@code stroke} 为 {@code currentColor}）
 * 加 style class：{@code f-icon-shape}（填充）/ {@code f-icon-shape-outline}（描边），颜色由
 * {@code base.css} 的 token 决定，切主题零成本。</li>
 * <li>自带颜色的形状（品牌色 / 多色图标）只加 {@code f-icon-shape-fixed} 且**不写颜色值**到 CSS 规则里，
 * 主题覆盖不会把品牌色洗掉。</li>
 * </ul>
 *
 * <p>
 * 调用方显式给 {@code color} 时不加主题 class —— 让代码设置的颜色真正生效（JavaFX 的 CSS 会覆盖代码设置值）。
 * </p>
 */
final class SvgNodeBuilder {

  /** 根节点 style class。 */
  static final String CLASS_ROOT = "f-icon";

  /** 跟随主题的填充形状。 */
  static final String CLASS_SHAPE = "f-icon-shape";

  /** 跟随主题的描边形状。 */
  static final String CLASS_OUTLINE = "f-icon-shape-outline";

  /** 自带颜色的形状（不参与主题覆盖）。 */
  static final String CLASS_FIXED = "f-icon-shape-fixed";

  /** 工具类。 */
  private SvgNodeBuilder() {
  }

  /**
   * 按模型新建节点树。
   *
   * @param spec  图标模型
   * @param size  目标边长（逻辑像素；{@code <= 0} 表示按 viewBox 原始尺寸）
   * @param color 单色覆盖（{@code null} 表示跟随主题）
   * @return 图标节点（{@code Group}，已带 {@code f-icon} class）
   */
  static Group build(SvgSpec spec, double size, Color color) {
    Group content = new Group();
    for (SvgSpec.Element child : spec.root.children) {
      Node node = buildElement(child, color);
      if (node != null) {
        content.getChildren().add(node);
      }
    }
    // 归一坐标系：把 viewBox 左上角挪到原点
    content.setTranslateX(-spec.minX);
    content.setTranslateY(-spec.minY);
    Group body = content;
    if (size > 0) {
      // 缩放必须做成**子节点上的 Transform**，不能用 root.setScaleX：
      // Node#layoutBounds 不含自身变换，setScale 会让布局按 viewBox 原始尺寸（FA 图标 512×512！）
      // 占位，图标看着是 24px、实际在 HBox 里撑出 512px 空白。
      double scale = size / Math.max(spec.width, spec.height);
      body = new Group(content);
      body.getTransforms().add(new Scale(scale, scale));
    }
    Group root = new Group(body);
    root.getStyleClass().add(CLASS_ROOT);
    return root;
  }

  /**
   * 建设一个元素（{@code <g>} 或形状）。
   *
   * @param element 模型元素
   * @param color   单色覆盖
   * @return 节点；无子节点的 {@code <g>} 返回 {@code null}
   */
  private static Node buildElement(SvgSpec.Element element, Color color) {
    Node node;
    if ("g".equals(element.tag)) {
      Group group = new Group();
      for (SvgSpec.Element child : element.children) {
        Node childNode = buildElement(child, color);
        if (childNode != null) {
          group.getChildren().add(childNode);
        }
      }
      if (group.getChildren().isEmpty()) {
        return null;
      }
      node = group;
    } else {
      Shape shape = buildShape(element);
      applyStyle(shape, element.style, color);
      node = shape;
    }
    if (!element.transforms.isEmpty()) {
      node.getTransforms().addAll(toTransforms(element.transforms));
    }
    if (!Double.isNaN(element.opacity)) {
      node.setOpacity(element.opacity);
    }
    return node;
  }

  /**
   * 按标签建形状节点（几何属性直接喂给 JavaFX 原生 setter）。
   *
   * @param element 模型元素
   * @return 形状节点
   */
  private static Shape buildShape(SvgSpec.Element element) {
    return switch (element.tag) {
      case "path" -> {
        SVGPath path = new SVGPath();
        path.setContent(require(element, "d"));
        yield path;
      }
      case "circle" -> new Circle(num(element, "cx", 0), num(element, "cy", 0),
          num(element, "r", 0));
      case "ellipse" -> new Ellipse(num(element, "cx", 0), num(element, "cy", 0),
          num(element, "rx", 0), num(element, "ry", 0));
      case "line" -> new Line(num(element, "x1", 0), num(element, "y1", 0), num(element, "x2", 0),
          num(element, "y2", 0));
      case "polyline" -> {
        Polyline polyline = new Polyline();
        polyline.getPoints().addAll(points(element));
        yield polyline;
      }
      case "polygon" -> {
        Polygon polygon = new Polygon();
        polygon.getPoints().addAll(points(element));
        yield polygon;
      }
      case "rect" -> {
        Rectangle rect = new Rectangle(num(element, "x", 0), num(element, "y", 0),
            num(element, "width", 0), num(element, "height", 0));
        double rx = num(element, "rx", Double.NaN);
        double ry = num(element, "ry", Double.NaN);
        if (Double.isNaN(rx)) {
          rx = ry;
        }
        if (Double.isNaN(ry)) {
          ry = rx;
        }
        if (!Double.isNaN(rx) && rx > 0) {
          rect.setArcWidth(rx * 2);
          rect.setArcHeight(ry * 2);
        }
        yield rect;
      }
      default -> throw new UnsupportedSvgException("unimplemented shape <" + element.tag + ">");
    };
  }

  /**
   * 应用呈现属性（着色 + 描边几何）。
   *
   * @param shape 形状节点
   * @param style 样式
   * @param color 单色覆盖
   */
  private static void applyStyle(Shape shape, SvgSpec.Style style, Color color) {
    if (style.evenOdd && shape instanceof SVGPath path) {
      path.setFillRule(FillRule.EVEN_ODD);
    }
    Paint fill = paint(style.fill, true, color, style.fillOpacity);
    Paint stroke = paint(style.stroke, false, color, style.strokeOpacity);
    shape.setFill(fill);
    shape.setStroke(stroke);
    if (!Double.isNaN(style.strokeWidth)) {
      shape.setStrokeWidth(style.strokeWidth);
    }
    if (style.lineCap != null) {
      shape.setStrokeLineCap(style.lineCap);
    }
    if (style.lineJoin != null) {
      shape.setStrokeLineJoin(style.lineJoin);
    }
    if (!Double.isNaN(style.miterLimit)) {
      shape.setStrokeMiterLimit(style.miterLimit);
    }
    if (style.dashArray != null) {
      shape.getStrokeDashArray().setAll(style.dashArray);
    }
    if (color != null) {
      // 调用方显式给色：不加主题 class，避免 CSS 把代码设置的颜色覆盖掉
      return;
    }
    boolean themed = false;
    if (style.fill.themed()) {
      shape.getStyleClass().add(CLASS_SHAPE);
      themed = true;
    }
    if (style.stroke.kind == SvgSpec.PaintSpec.Kind.CURRENT) {
      shape.getStyleClass().add(CLASS_OUTLINE);
      themed = true;
    }
    if (!themed && (fill != null || stroke != null)) {
      shape.getStyleClass().add(CLASS_FIXED);
    }
  }

  /**
   * 解析画刷。
   *
   * @param spec    画刷来源
   * @param fill    true 表示填充（未指定时按 SVG 规范取黑色），false 表示描边（未指定则无）
   * @param color   单色覆盖
   * @param opacity 不透明度（{@code NaN} 表示未指定）
   * @return 画刷；{@code null} 表示不画
   */
  private static Paint paint(SvgSpec.PaintSpec spec, boolean fill, Color color, double opacity) {
    Color resolved;
    switch (spec.kind) {
      case NONE -> {
        return null;
      }
      case COLOR -> resolved = spec.color;
      case CURRENT -> resolved = color == null ? Color.BLACK : color;
      default -> {
        // SVG 规范：fill 缺省为黑色，stroke 缺省为 none
        if (!fill) {
          return null;
        }
        resolved = color == null ? Color.BLACK : color;
      }
    }
    if (!Double.isNaN(opacity) && opacity < 1) {
      return new Color(resolved.getRed(), resolved.getGreen(), resolved.getBlue(),
          Math.max(0, Math.min(1, resolved.getOpacity() * opacity)));
    }
    return resolved;
  }

  /**
   * 把 transform 操作串转成 JavaFX 变换。
   *
   * @param ops 操作串（{@code translate(...)} 形式）
   * @return 变换列表（按出现顺序）
   */
  private static List<Transform> toTransforms(List<String> ops) {
    List<Transform> transforms = new ArrayList<>(ops.size());
    for (String op : ops) {
      int open = op.indexOf('(');
      int close = op.lastIndexOf(')');
      if (open < 0 || close < open) {
        throw new UnsupportedSvgException("transform=\"" + op + "\" syntax error");
      }
      String name = op.substring(0, open).trim().toLowerCase(Locale.ROOT);
      double[] args = numbers(op.substring(open + 1, close), op);
      transforms.add(switch (name) {
        case "translate" -> new Translate(arg(args, 0, 0), arg(args, 1, 0));
        case "scale" -> {
          double sx = arg(args, 0, 1);
          yield new Scale(sx, arg(args, 1, sx));
        }
        case "rotate" -> {
          double angle = arg(args, 0, 0);
          yield args.length >= 3
              ? new Rotate(angle, arg(args, 1, 0), arg(args, 2, 0))
              : new Rotate(angle);
        }
        case "matrix" -> new Affine(arg(args, 0, 1), arg(args, 1, 0), arg(args, 2, 0),
            arg(args, 3, 1), arg(args, 4, 0), arg(args, 5, 0));
        default -> throw new UnsupportedSvgException("unsupported transform " + name + "()");
      });
    }
    return transforms;
  }

  /**
   * 解析变换参数字符串。
   *
   * @param raw  括号内原文
   * @param op   整个操作串（报错用）
   * @return 参数数组
   */
  private static double[] numbers(String raw, String op) {
    String trimmed = raw.trim();
    if (trimmed.isEmpty()) {
      return new double[0];
    }
    String[] parts = trimmed.split("[,\\s]+");
    double[] values = new double[parts.length];
    for (int index = 0; index < parts.length; index++) {
      try {
        values[index] = Double.parseDouble(parts[index]);
      } catch (NumberFormatException exception) {
        throw new UnsupportedSvgException("transform=\"" + op + "\" contains non-numeric values", exception);
      }
    }
    return values;
  }

  /**
   * 取参数（越界时用默认值）。
   *
   * @param args         参数数组
   * @param index        下标
   * @param defaultValue 默认值
   * @return 参数值
   */
  private static double arg(double[] args, int index, double defaultValue) {
    return index < args.length ? args[index] : defaultValue;
  }

  /**
   * 取几何属性文本。
   *
   * @param element 模型元素
   * @param name    属性名
   * @return 属性值
   */
  private static String require(SvgSpec.Element element, String name) {
    String value = element.attrs.get(name);
    if (value == null || value.isBlank()) {
      throw new UnsupportedSvgException("<" + element.tag + "> is missing required attribute " + name);
    }
    return value;
  }

  /**
   * 取几何属性数值。
   *
   * @param element      模型元素
   * @param name         属性名
   * @param defaultValue 缺省值
   * @return 数值
   */
  private static double num(SvgSpec.Element element, String name, double defaultValue) {
    String value = element.attrs.get(name);
    if (value == null || value.isBlank()) {
      return defaultValue;
    }
    try {
      return Double.parseDouble(value);
    } catch (NumberFormatException exception) {
      throw new UnsupportedSvgException("<" + element.tag + "> attribute " + name + "=\"" + value
          + "\" is not a number", exception);
    }
  }

  /**
   * 解析 {@code points="x1,y1 x2,y2 …"}。
   *
   * @param element 模型元素
   * @return 坐标序列
   */
  private static List<Double> points(SvgSpec.Element element) {
    String raw = require(element, "points");
    List<Double> values = new ArrayList<>();
    for (String piece : raw.split("[,\\s]+")) {
      if (piece.isBlank()) {
        continue;
      }
      try {
        values.add(Double.parseDouble(piece));
      } catch (NumberFormatException exception) {
        throw new UnsupportedSvgException("<" + element.tag + "> points contains non-numeric values", exception);
      }
    }
    if (values.size() % 2 != 0) {
      throw new UnsupportedSvgException("<" + element.tag + "> points length must be even");
    }
    return values;
  }
}
