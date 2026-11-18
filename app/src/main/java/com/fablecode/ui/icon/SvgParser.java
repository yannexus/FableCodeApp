package com.fablecode.ui.icon;

import com.fableui.ui.core.FxLog;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * SVG 文本 → {@link SvgSpec}；所有「不支持」的判定都在这里发生。
 *
 * <p>
 * <b>为什么自己走一遍</b>：JavaFX 只有 {@code SVGPath}（解析 path data），没有 SVG 文档解析器，
 * viewBox / {@code <g>} / transform / 属性继承 / 描边属性映射必须自己做。反过来，路径与颜色的解析
 * 全部交给 JavaFX（{@code SVGPath#setContent} / {@code Color.web}）—— 这正是相对旧实现
 * （{@code FSvgPathParser} 599 行 + {@code SvgColor} 387 行）净减 1,400 余行的来源。
 * </p>
 *
 * <p>
 * <b>安全</b>：显式关掉 DOCTYPE 与外部实体（防 XML 外部实体注入）。图标是使用方给的数据，不能当可信输入。
 * </p>
 */
final class SvgParser {

  /** 允许的形状元素。 */
  private static final Set<String> SHAPES = Set.of("path", "circle", "rect", "line", "polyline",
      "polygon", "ellipse");

  /** 不影响外观的元数据元素：直接跳过（真实图标文件常带 {@code <title>} / {@code <desc>}）。 */
  private static final Set<String> IGNORED_ELEMENTS = Set.of("title", "desc", "metadata");

  /** 支持映射的呈现属性。 */
  private static final Set<String> SUPPORTED_PRESENTATION = Set.of("fill", "fill-rule", "fill-opacity",
      "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "stroke-miterlimit",
      "stroke-dasharray", "stroke-opacity", "opacity", "transform");

  /** 影响外观但框架没有映射的呈现属性：**报错**，不静默跳过（旧实现静默，导致 Lucide 被画成平头尖角）。 */
  private static final Set<String> UNSUPPORTED_PRESENTATION = Set.of("style", "clip-path", "clip-rule",
      "mask", "filter", "marker-start", "marker-mid", "marker-end", "paint-order", "vector-effect",
      "display", "visibility", "stroke-dashoffset", "font-family", "font-size", "font-weight",
      "text-anchor", "letter-spacing", "dominant-baseline", "stop-color", "stop-opacity",
      "mix-blend-mode", "isolation", "shape-rendering", "image-rendering", "color",
      "enable-background");

  /**
   * 与外观无关、可安全忽略的属性。
   *
   * <p>
   * {@code class} 特意放在这里：它只有配合 {@code <style>} 才有意义，而带 {@code <style>} 的文档会先被
   * {@code <style>} 元素本身拒掉。真实图标集（Lucide / Bootstrap Icons）根元素就带 {@code class="lucide …"}，
   * 一律拒绝会让官方文件直接进不来 —— 见迁移文档 §4.5.1 的订正说明。
   * </p>
   */
  private static final Set<String> IGNORED_ATTRS = Set.of("class", "role", "focusable", "version",
      "preserveAspectRatio", "aria-hidden");

  /** 几何属性白名单。 */
  private static final Set<String> GEOMETRY_ATTRS = Set.of("d", "cx", "cy", "r", "rx", "ry", "x", "y",
      "x1", "y1", "x2", "y2", "width", "height", "points");

  /** 根元素初始样式：fill 未指定、stroke 默认 none（SVG 规范）。 */
  private static final SvgSpec.Style ROOT_STYLE = new SvgSpec.Style(SvgSpec.PaintSpec.UNSET,
      SvgSpec.PaintSpec.NONE, Double.NaN, null, null, Double.NaN, null, false, Double.NaN,
      Double.NaN);

  /** 工具类。 */
  private SvgParser() {
  }

  /**
   * 解析 SVG 文本。
   *
   * @param svgText SVG 文本（根元素必须是 {@code <svg>}）
   * @return 图标模型
   * @throws UnsupportedSvgException 语法错误、缺少尺寸信息、或用了不支持的写法
   */
  static SvgSpec parse(String svgText) {
    if (svgText == null || svgText.isBlank()) {
      throw new UnsupportedSvgException("SVG text must not be empty");
    }
    Document document = parseDocument(svgText);
    org.w3c.dom.Element root = document.getDocumentElement();
    if (root == null) {
      throw new UnsupportedSvgException("SVG must have a root element");
    }
    String tag = root.getTagName().toLowerCase(Locale.ROOT);
    if (!"svg".equals(tag)) {
      throw new UnsupportedSvgException("root element must be <svg>, actual is <" + tag + ">");
    }
    double[] viewBox = readViewBox(root);
    checkPreserveAspectRatio(root);
    SvgSpec.Style rootStyle = parseStyle(root, ROOT_STYLE);
    List<SvgSpec.Element> children = new ArrayList<>();
    for (Node child : elementChildren(root)) {
      SvgSpec.Element element = parseElement(child, rootStyle);
      if (element != null) {
        children.add(element);
      }
    }
    if (children.isEmpty()) {
      throw new UnsupportedSvgException("<svg> contains no drawable element");
    }
    SvgSpec.Element svg = new SvgSpec.Element("svg", Map.of(), rootStyle, List.of(),
        parseOpacity(root), children);
    return new SvgSpec(viewBox[0], viewBox[1], viewBox[2], viewBox[3], svg);
  }

  // ===================== XML =====================

  /**
   * 解析成 DOM（关闭 DTD 与外部实体）。
   *
   * @param svgText SVG 文本
   * @return DOM 文档
   */
  private static Document parseDocument(String svgText) {
    try {
      return newBuilder().parse(new InputSource(new StringReader(svgText)));
    } catch (SAXException | IOException exception) {
      throw new UnsupportedSvgException("SVG syntax error: " + exception.getMessage(), exception);
    }
  }

  /**
   * 新建安全的 {@code DocumentBuilder}。
   *
   * @return 关闭 DTD 与外部实体的构建器
   */
  private static DocumentBuilder newBuilder() {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(false);
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
      factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      factory.setXIncludeAware(false);
      factory.setExpandEntityReferences(false);
      return factory.newDocumentBuilder();
    } catch (ParserConfigurationException exception) {
      throw new UnsupportedSvgException("failed to initialize the XML parser", exception);
    }
  }

  /**
   * 取某元素下的子元素列表（跳过文本 / 注释节点）。
   *
   * @param parent 父元素
   * @return 子元素（文档顺序）
   */
  private static List<org.w3c.dom.Element> elementChildren(org.w3c.dom.Element parent) {
    List<org.w3c.dom.Element> result = new ArrayList<>();
    NodeList nodes = parent.getChildNodes();
    for (int index = 0; index < nodes.getLength(); index++) {
      Node node = nodes.item(index);
      if (node.getNodeType() == Node.ELEMENT_NODE) {
        result.add((org.w3c.dom.Element) node);
      }
    }
    return result;
  }

  // ===================== 元素 =====================

  /**
   * 解析一个元素（递归）。
   *
   * @param node       DOM 元素
   * @param inherited  父级已合并的样式
   * @return 模型元素；被忽略的元数据元素返回 {@code null}
   */
  private static SvgSpec.Element parseElement(Node node, SvgSpec.Style inherited) {
    org.w3c.dom.Element element = (org.w3c.dom.Element) node;
    String tag = element.getTagName().toLowerCase(Locale.ROOT);
    if (IGNORED_ELEMENTS.contains(tag)) {
      return null;
    }
    if (!"g".equals(tag) && !SHAPES.contains(tag)) {
      throw rejectElement(tag);
    }
    validateAttributes(element, tag);
    SvgSpec.Style style = parseStyle(element, inherited);
    List<String> transforms = parseTransforms(element.getAttribute("transform"), tag);
    double opacity = parseOpacity(element);
    if (!"g".equals(tag)) {
      if (!elementChildren(element).isEmpty()) {
        throw new UnsupportedSvgException("<" + tag + "> does not support child elements (SVG shapes are leaf nodes)");
      }
      return new SvgSpec.Element(tag, geometryAttributes(element), style, transforms, opacity, List.of());
    }
    List<SvgSpec.Element> children = new ArrayList<>();
    for (org.w3c.dom.Element child : elementChildren(element)) {
      SvgSpec.Element parsed = parseElement(child, style);
      if (parsed != null) {
        children.add(parsed);
      }
    }
    return new SvgSpec.Element(tag, Map.of(), style, transforms, opacity, children);
  }

  /**
   * 不支持的元素的报错（点名元素并给出改法）。
   *
   * @param tag 元素名
   * @return 待抛出的异常
   */
  private static UnsupportedSvgException rejectElement(String tag) {
    String hint = switch (tag) {
      case "use", "symbol" -> "split the sprite into single files and register each individually (sprite <use href> needs document-level id resolution)";
      case "defs" -> "gradients / patterns / masks are not supported; export icons as solid single-color and rasterize gradients to images";
      case "style" -> "inline CSS is not supported";
      case "text" -> "convert text to outlines before exporting";
      case "image" -> "use ImageView for bitmaps; SVG is only for vector icons";
      case "foreignObject" -> "foreignObject (inline HTML) is not supported";
      default -> "element is not supported";
    };
    return new UnsupportedSvgException("unsupported element <" + tag + ">: " + hint);
  }

  /**
   * 校验属性：不认识的呈现属性一律报错，元数据属性忽略。
   *
   * @param element DOM 元素
   * @param tag     元素名（报错用）
   */
  private static void validateAttributes(org.w3c.dom.Element element, String tag) {
    NamedNodeMap attributes = element.getAttributes();
    for (int index = 0; index < attributes.getLength(); index++) {
      Node attribute = attributes.item(index);
      String name = attribute.getNodeName();
      String lower = name.toLowerCase(Locale.ROOT);
      if (lower.startsWith("xmlns") || lower.startsWith("aria-") || lower.startsWith("data:")
          || lower.startsWith("data-") || lower.startsWith("xml:")) {
        continue;
      }
      if (IGNORED_ATTRS.contains(name)) {
        continue;
      }
      if (SUPPORTED_PRESENTATION.contains(name) || GEOMETRY_ATTRS.contains(name)
          || "viewBox".equals(name)) {
        continue;
      }
      if (UNSUPPORTED_PRESENTATION.contains(name)) {
        throw new UnsupportedSvgException("element <" + tag + "> uses unsupported attribute " + name
            + " (it affects rendering, the framework does not silently skip); use an equivalent fill / stroke / opacity attribute instead");
      }
      if (name.indexOf(':') >= 0) {
        // 带命名空间前缀的编辑器元数据（inkscape:label / sodipodi:nodetypes …），不影响外观
        continue;
      }
      throw new UnsupportedSvgException("element <" + tag + "> has unrecognized attribute " + name
          + " (the framework only accepts SVG presentation attributes and geometry attributes)");
    }
  }

  /**
   * 取几何属性（原样保留，建节点时再解析）。
   *
   * @param element DOM 元素
   * @return 只读属性表
   */
  private static Map<String, String> geometryAttributes(org.w3c.dom.Element element) {
    Map<String, String> result = new LinkedHashMap<>();
    for (String name : GEOMETRY_ATTRS) {
      String value = element.getAttribute(name);
      if (value != null && !value.isBlank()) {
        result.put(name, value.trim());
      }
    }
    return Map.copyOf(result);
  }

  // ===================== 样式 =====================

  /**
   * 合并呈现属性（可继承的部分继承父级，{@code opacity} 只作用于本元素）。
   *
   * @param element   DOM 元素
   * @param inherited 父级样式
   * @return 合并后的样式
   */
  private static SvgSpec.Style parseStyle(org.w3c.dom.Element element, SvgSpec.Style inherited) {
    SvgSpec.PaintSpec fill = parsePaint(element.getAttribute("fill"), "fill");
    SvgSpec.PaintSpec stroke = parsePaint(element.getAttribute("stroke"), "stroke");
    String fillRule = attr(element, "fill-rule");
    boolean evenOdd = fillRule == null ? inherited.evenOdd : "evenodd".equals(fillRule.trim());
    return new SvgSpec.Style(
        fill == null ? inherited.fill : fill,
        stroke == null ? inherited.stroke : stroke,
        number(attr(element, "stroke-width"), inherited.strokeWidth, "stroke-width"),
        lineCap(attr(element, "stroke-linecap"), inherited.lineCap),
        lineJoin(attr(element, "stroke-linejoin"), inherited.lineJoin),
        number(attr(element, "stroke-miterlimit"), inherited.miterLimit, "stroke-miterlimit"),
        dashArray(attr(element, "stroke-dasharray"), inherited.dashArray),
        evenOdd,
        number(attr(element, "fill-opacity"), inherited.fillOpacity, "fill-opacity"),
        number(attr(element, "stroke-opacity"), inherited.strokeOpacity, "stroke-opacity"));
  }

  /**
   * 取属性值（去空白；空串按「未出现」处理）。
   *
   * @param element DOM 元素
   * @param name    属性名
   * @return 值或 {@code null}
   */
  private static String attr(org.w3c.dom.Element element, String name) {
    String value = element.getAttribute(name);
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }

  /**
   * 解析画刷：{@code none} / {@code currentColor} / 具体颜色；{@code inherit} 返回 {@code null} 表示沿用父级。
   *
   * @param raw   属性原文
   * @param where 属性名（报错用）
   * @return 画刷来源；{@code null} 表示沿用父级
   */
  private static SvgSpec.PaintSpec parsePaint(String raw, String where) {
    if (raw == null) {
      return null;
    }
    String value = raw.trim();
    if (value.isEmpty() || "inherit".equalsIgnoreCase(value)) {
      return null;
    }
    if ("none".equalsIgnoreCase(value)) {
      return SvgSpec.PaintSpec.NONE;
    }
    if ("currentColor".equals(value)) {
      return SvgSpec.PaintSpec.CURRENT;
    }
    if (value.contains("url(")) {
      throw new UnsupportedSvgException(where + "=\"" + value
          + "\" references a gradient / pattern / mask: icons should be solid single-color, rasterize to an image if a gradient is required");
    }
    if (value.contains("var(")) {
      throw new UnsupportedSvgException(where + "=\"" + value + "\" uses a CSS variable, the framework does not parse CSS");
    }
    try {
      return SvgSpec.PaintSpec.of(Color.web(value));
    } catch (IllegalArgumentException exception) {
      throw new UnsupportedSvgException(where + "=\"" + value
          + "\" is not a supported color syntax (supported: hex / rgb() / rgba() / hsl() / named colors)", exception);
    }
  }

  /**
   * 解析数值属性。
   *
   * @param raw        原文
   * @param inherited  父级值（{@code NaN} 表示未指定）
   * @param attribute  属性名（报错用）
   * @return 数值；未出现时返回父级值
   */
  private static double number(String raw, double inherited, String attribute) {
    if (raw == null) {
      return inherited;
    }
    try {
      return Double.parseDouble(raw);
    } catch (NumberFormatException exception) {
      throw new UnsupportedSvgException(attribute + "=\"" + raw + "\" is not a number", exception);
    }
  }

  /**
   * 解析线端样式。
   *
   * @param raw       原文
   * @param inherited 父级值
   * @return 线端样式
   */
  private static StrokeLineCap lineCap(String raw, StrokeLineCap inherited) {
    if (raw == null) {
      return inherited;
    }
    return switch (raw.toLowerCase(Locale.ROOT)) {
      case "butt" -> StrokeLineCap.BUTT;
      case "round" -> StrokeLineCap.ROUND;
      case "square" -> StrokeLineCap.SQUARE;
      default -> throw new UnsupportedSvgException("stroke-linecap=\"" + raw + "\" is invalid");
    };
  }

  /**
   * 解析转角样式。
   *
   * @param raw       原文
   * @param inherited 父级值
   * @return 转角样式
   */
  private static StrokeLineJoin lineJoin(String raw, StrokeLineJoin inherited) {
    if (raw == null) {
      return inherited;
    }
    return switch (raw.toLowerCase(Locale.ROOT)) {
      case "miter" -> StrokeLineJoin.MITER;
      case "round" -> StrokeLineJoin.ROUND;
      case "bevel" -> StrokeLineJoin.BEVEL;
      default -> throw new UnsupportedSvgException("stroke-linejoin=\"" + raw + "\" is invalid");
    };
  }

  /**
   * 解析虚线模式。
   *
   * @param raw       原文
   * @param inherited 父级值
   * @return 虚线长度表；{@code none} 返回空表
   */
  private static List<Double> dashArray(String raw, List<Double> inherited) {
    if (raw == null) {
      return inherited;
    }
    if ("none".equalsIgnoreCase(raw)) {
      return List.of();
    }
    List<Double> dashes = new ArrayList<>();
    for (String piece : raw.split("[,\\s]+")) {
      if (piece.isBlank()) {
        continue;
      }
      try {
        dashes.add(Double.parseDouble(piece));
      } catch (NumberFormatException exception) {
        throw new UnsupportedSvgException("stroke-dasharray=\"" + raw + "\" contains non-numeric values", exception);
      }
    }
    return List.copyOf(dashes);
  }

  /**
   * 解析 {@code opacity}（只作用于本元素，不继承）。
   *
   * @param element DOM 元素
   * @return 不透明度；未指定返回 {@code NaN}
   */
  private static double parseOpacity(org.w3c.dom.Element element) {
    String raw = attr(element, "opacity");
    if (raw == null) {
      return Double.NaN;
    }
    double value;
    try {
      value = Double.parseDouble(raw);
    } catch (NumberFormatException exception) {
      throw new UnsupportedSvgException("opacity=\"" + raw + "\" is not a number", exception);
    }
    if (value < 0 || value > 1) {
      throw new UnsupportedSvgException("opacity=\"" + raw + "\" is out of range");
    }
    return value;
  }

  // ===================== 尺寸与变换 =====================

  /**
   * 读 viewBox；没有 viewBox 时退回 width / height。
   *
   * @param root {@code <svg>} 元素
   * @return {@code [minX, minY, width, height]}
   */
  private static double[] readViewBox(org.w3c.dom.Element root) {
    String raw = attr(root, "viewBox");
    if (raw != null) {
      String[] parts = raw.split("[,\\s]+");
      if (parts.length != 4) {
        throw new UnsupportedSvgException("viewBox=\"" + raw + "\" must have exactly 4 numbers");
      }
      double[] values = new double[4];
      for (int index = 0; index < 4; index++) {
        try {
          values[index] = Double.parseDouble(parts[index]);
        } catch (NumberFormatException exception) {
          throw new UnsupportedSvgException("viewBox=\"" + raw + "\" contains non-numeric values", exception);
        }
      }
      if (!(values[2] > 0) || !(values[3] > 0)) {
        throw new UnsupportedSvgException("viewBox=\"" + raw + "\" width / height must be greater than 0");
      }
      return values;
    }
    double width = length(attr(root, "width"));
    double height = length(attr(root, "height"));
    // 注意：NaN 与任何数比较都是 false，必须用「不大于 0」判断，不能写 width <= 0
    if (!(width > 0) || !(height > 0)) {
      throw new UnsupportedSvgException("missing viewBox (no usable width / height), cannot determine the icon coordinate system");
    }
    return new double[] {0, 0, width, height};
  }

  /**
   * 解析长度（去掉 {@code px} 后缀）。
   *
   * @param raw 原文
   * @return 数值；未指定返回 {@code NaN}
   */
  private static double length(String raw) {
    if (raw == null) {
      return Double.NaN;
    }
    String value = raw.trim().toLowerCase(Locale.ROOT);
    if (value.endsWith("px")) {
      value = value.substring(0, value.length() - 2);
    }
    try {
      return Double.parseDouble(value);
    } catch (NumberFormatException exception) {
      return Double.NaN;
    }
  }

  /**
   * {@code preserveAspectRatio="none"} 会拉伸变形，框架按默认 {@code xMidYMid meet} 处理并记 DEBUG。
   *
   * @param root {@code <svg>} 元素
   */
  private static void checkPreserveAspectRatio(org.w3c.dom.Element root) {
    String raw = attr(root, "preserveAspectRatio");
    if (raw != null && raw.startsWith("none")) {
      FxLog.debug("SvgParser", "icon declared preserveAspectRatio=none; scaling uniformly without stretching", null);
    }
  }

  /**
   * 解析 transform：只允许 translate / scale / rotate / matrix（旧实现也只支持这四种）。
   *
   * @param raw transform 属性原文
   * @param tag 元素名（报错用）
   * @return 变换操作串列表
   */
  private static List<String> parseTransforms(String raw, String tag) {
    if (raw == null || raw.isBlank()) {
      return List.of();
    }
    List<String> ops = new ArrayList<>();
    for (String piece : raw.trim().split("(?<=\\))")) {
      String op = piece.trim();
      if (op.isEmpty()) {
        continue;
      }
      String name = op.substring(0, op.indexOf('(') < 0 ? op.length() : op.indexOf('('))
          .trim().toLowerCase(Locale.ROOT);
      if (!Set.of("translate", "scale", "rotate", "matrix").contains(name)) {
        throw new UnsupportedSvgException("element <" + tag + "> transform uses unsupported " + name
            + "() (only translate / scale / rotate / matrix are supported)");
      }
      ops.add(op);
    }
    return List.copyOf(ops);
  }
}
