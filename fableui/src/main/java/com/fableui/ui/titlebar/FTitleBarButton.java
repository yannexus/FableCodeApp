package com.fableui.ui.titlebar;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.SVGPath;
import javafx.stage.Window;

/**
 * 标题栏上的系统按钮（最小化 / 最大化-还原 / 关闭）。
 *
 * <p>
 * <b>只负责「画」，不负责「做」</b>：按钮的语义由 {@code HeaderBar.setButtonType(...)} 声明，
 * 点击动作与命中码（{@code HTMINBUTTON / HTMAXBUTTON / HTCLOSE}）都由 JavaFX 的
 * {@code HeaderButtonBehavior} 处理。这里不执行任何窗口操作，也不再消费鼠标事件 ——
 * 上一版既自己 {@code setMaximized} 又声明 {@code buttonType}，最大化被切换两次，
 * 表现正好是「点了没反应」。
 * </p>
 *
 * <p>
 * <b>尺寸交给 CSS</b>：{@code .f-title-button} 里给 {@code -fx-min/pref/max-width} 与高度，
 * 高度取自 {@code -fx-fableui-title-height}。Java 侧不再持有 44×38 这类几何常量。
 * </p>
 *
 * <p>
 * <b>图标是这枚按钮的例外：保留 18 栅格的手绘图元，不换成 Lucide</b>（2026-11-02 决定）。
 * 理由有三：Windows 标题栏按钮的笔画本来就是 1px、方头、无圆角的直角图形，换成 Lucide 会带上
 * 圆头圆角与 1.02px 的缩放笔画；这三个图形是自绘标题栏的一部分，跟应用内图标不是同一套语义；
 * 而改造要连带改原型与单测，收益仅是「看起来统一」。原型 {@code .win-btn} 已按本类改回同一组
 * 路径（{@code #i-win-min / #i-win-max / #i-win-close}），两边以这份代码为准。
 * </p>
 *
 * <p>
 * <b>高 DPI 像素对齐（2026-12-18 修复）</b>：最小化 / 最大化 / 还原的线条全部是水平或垂直的，
 * 原先用「1 逻辑像素描边 + 固定平移 0.5 逻辑像素」，只在 100% / 200% 整数缩放下清晰；
 * 在 2K 屏常见的 125% / 150% 缩放下，描边会变成 1.25 / 1.5 个物理像素且中心落不到像素栅格，
 * 抗锯齿后看起来又粗又糊。现在改为按窗口 {@code outputScale} 在<b>物理像素坐标</b>里计算
 * 每一条线段的边缘（外沿吸附到整数设备像素），再用填充路径绘制；1 逻辑像素对应
 * {@code max(1, round(scale))} 个物理像素，因此 125% 下是 1px 锐利线、150% 下是 2px 锐利线。
 * 最大化 / 还原的方框四角另加 1.5 逻辑像素的轻微圆角：直边仍按物理像素对齐，仅圆角弧段抗锯齿；
  * 图标外沿尺寸、偏移和线宽与加圆角前保持一致。
 * 关闭图标是对角线，天然需要抗锯齿，保留描边按 1 物理像素换算线宽。
 * </p>
 */
public final class FTitleBarButton extends StackPane {

  /** 按钮类型。 */
  public enum Kind {

    /** 最小化。 */
    MINIMIZE,

    /** 最大化 / 还原（同一个按钮，图标随窗口状态切换）。 */
    MAXIMIZE,

    /** 关闭。 */
    CLOSE
  }

  /** 最小化图标：居中的横线。 */
  private static final String PATH_MINIMIZE = "M4 9 H14";

  /** 最大化图标：居中方框。 */
  private static final String PATH_MAXIMIZE = "M4 4 H14 V14 H4 Z";

  /** 还原图标：前框（左下完整）+ 后框（右上两条边）。 */
  private static final String PATH_RESTORE = "M3 7 H11 V15 H3 Z M7 3 H15 V11";

  /** 最大化 / 还原图标外沿圆角半径（逻辑像素）：轻微圆角，不改变原有方框尺寸。 */
  private static final double ICON_CORNER_RADIUS = 1.5;

  /** 关闭图标：居中的叉。 */
  private static final String PATH_CLOSE = "M4 4 L14 14 M14 4 L4 14";

  /** 关闭图标额外挂的样式类（关闭图标是描边型，填充型图标不能直接套它的规则）。 */
  private static final String CLOSE_ICON_STYLE_CLASS = "f-title-icon-close";

  /** 无样式表时的兜底按钮尺寸：与 tokens.css 的 title-button-width / title-height 保持一致。 */
  private static final double FALLBACK_WIDTH = 44;
  private static final double FALLBACK_HEIGHT = 40;

  /** 按下伪类（{@link StackPane} 不像 {@code ButtonBase} 那样自动置位，得手动维护）。 */
  private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

  private final Kind kind;

  /** 图标路径。 */
  private final SVGPath icon = new SVGPath();

  /** 当前是否处于最大化状态（决定最大化按钮画单框还是还原双框）。 */
  private boolean maximized;

  /** 当前监听的 Scene；切换 Scene 时要摘掉 window 监听。 */
  private Scene observedScene;

  /** 当前监听的 Window；切换显示器 / 缩放变化时重算物理像素网格。 */
  private Window observedWindow;

  private final ChangeListener<Window> sceneWindowListener =
      (observable, oldWindow, newWindow) -> bindWindow(newWindow);

  private final ChangeListener<Number> outputScaleListener =
      (observable, oldScale, newScale) -> rebuildIconPath();

  private final InvalidationListener transformListener = observable -> rebuildIconPath();

  /**
   * 构造系统按钮。
   *
   * @param kind 按钮类型
   */
  public FTitleBarButton(Kind kind) {
    this.kind = kind;

    getStyleClass().addAll("f-title-button", styleClassOf(kind));
    setFocusTraversable(false);
    setAlignment(Pos.CENTER);
    setPadding(Insets.EMPTY);
    // 图标改为非托管后，没有样式表时 Region 的 pref 宽会退化为 0，按钮会叠在一起；
    // 这里保留与 CSS 相同的兜底尺寸，真实窗口仍由 .f-title-button 的样式覆盖。
    setMinSize(FALLBACK_WIDTH, FALLBACK_HEIGHT);
    setPrefSize(FALLBACK_WIDTH, FALLBACK_HEIGHT);
    setMaxSize(FALLBACK_WIDTH, FALLBACK_HEIGHT);

    icon.getStyleClass().add("f-title-icon");
    if (kind == Kind.CLOSE) {
      icon.getStyleClass().add(CLOSE_ICON_STYLE_CLASS);
    }
    icon.setFillRule(FillRule.EVEN_ODD);
    icon.setContent(pathOf(kind));
    icon.setMouseTransparent(true);
    // 路径坐标直接使用按钮局部坐标系（已含物理像素对齐），不能被 StackPane 再居中一次。
    icon.setManaged(false);
    getChildren().add(icon);

    // 只维护「按下」外观，不执行动作、不 consume：
    // 动作由 HeaderButtonBehavior 的 MOUSE_RELEASED 处理器完成，consume 掉会让它收不到。
    addEventHandler(MouseEvent.MOUSE_PRESSED, event -> pseudoClassStateChanged(PRESSED, true));
    addEventHandler(MouseEvent.MOUSE_RELEASED, event -> pseudoClassStateChanged(PRESSED, false));
    addEventHandler(MouseEvent.MOUSE_EXITED, event -> pseudoClassStateChanged(PRESSED, false));

    sceneProperty().addListener((observable, oldScene, newScene) -> bindScene(newScene));
    localToSceneTransformProperty().addListener(transformListener);
    bindScene(getScene());
  }

  /**
   * 取按钮类型。
   *
   * @return 类型
   */
  public Kind kind() {
    return kind;
  }

  /**
   * 切换最大化 / 还原图标。
   *
   * @param maximized true 表示窗口当前已最大化（显示「还原」图标）
   */
  public void setMaximized(boolean maximized) {
    if (kind != Kind.MAXIMIZE) {
      return;
    }
    this.maximized = maximized;
    rebuildIconPath();
  }

  /**
   * 取当前图标路径（验证与单测用）。
   *
   * @return {@code d} 文本
   */
  public String iconContent() {
    return icon.getContent();
  }

  /**
   * 取图标节点（验证用）。
   *
   * @return 图标节点
   */
  public SVGPath iconNode() {
    return icon;
  }

  /**
   * 取图标图形中心相对本按钮左上角的坐标（验证用）。
   *
   * @return {@code [centerX, centerY]}；尚未布局时为 {@code null}
   */
  public double[] iconOffset() {
    if (icon.getScene() == null || getWidth() <= 0) {
      return null;
    }
    Bounds inButton = sceneToLocal(icon.localToScene(icon.getBoundsInLocal()));
    return new double[] {inButton.getMinX() + inButton.getWidth() / 2.0,
        inButton.getMinY() + inButton.getHeight() / 2.0};
  }

  @Override
  protected void layoutChildren() {
    super.layoutChildren();
    rebuildIconPath();
  }

  /**
   * 绑定/解绑当前 Scene 的 Window 属性监听。
   *
   * @param scene 新 Scene，可为 {@code null}
   */
  private void bindScene(Scene scene) {
    if (observedScene != null) {
      observedScene.windowProperty().removeListener(sceneWindowListener);
    }
    observedScene = scene;
    if (scene != null) {
      scene.windowProperty().addListener(sceneWindowListener);
    }
    bindWindow(scene == null ? null : scene.getWindow());
  }

  /**
   * 绑定/解绑当前 Window 的输出缩放监听。
   *
   * @param window 新 Window，可为 {@code null}
   */
  private void bindWindow(Window window) {
    if (observedWindow != null) {
      observedWindow.outputScaleXProperty().removeListener(outputScaleListener);
      observedWindow.outputScaleYProperty().removeListener(outputScaleListener);
    }
    observedWindow = window;
    if (window != null) {
      window.outputScaleXProperty().addListener(outputScaleListener);
      window.outputScaleYProperty().addListener(outputScaleListener);
    }
    rebuildIconPath();
  }

  /**
   * 按当前按钮位置、尺寸和输出缩放重算图标路径。
   */
  private void rebuildIconPath() {
    double width = getWidth();
    double height = getHeight();
    Scene scene = getScene();
    if (scene == null || width <= 0 || height <= 0) {
      icon.setContent(fallbackPath());
      icon.setStrokeWidth(1);
      return;
    }
    Point2D origin = localToScene(0, 0);
    double scaleX = outputScale(true);
    double scaleY = outputScale(false);
    if (kind == Kind.CLOSE) {
      rebuildClosePath(width, height, origin.getX(), origin.getY(), scaleX, scaleY);
      return;
    }
    if (kind == Kind.MAXIMIZE) {
      rebuildMaximizePath(width, height, origin.getX(), origin.getY(), scaleX, scaleY);
      return;
    }
    List<PixelRect> rects =
        minimizeRects(width, height, origin.getX(), origin.getY(), scaleX, scaleY);
    StringBuilder path = new StringBuilder();
    for (PixelRect rect : rects) {
      appendRect(path, rect, origin.getX(), origin.getY(), scaleX, scaleY);
    }
    icon.setContent(path.toString());
    icon.setStrokeWidth(1);
  }

  /**
   * 最大化 / 还原图标：在物理像素栅格上生成带小圆角的填充路径。
   */
  private void rebuildMaximizePath(double width, double height, double originX, double originY,
                                   double scaleX, double scaleY) {
    icon.setContent(maximizeIconPath(maximized, width, height, originX, originY,
        scaleX, scaleY));
    icon.setStrokeWidth(1);
  }

  /**
   * 关闭图标（对角线）保留描边，线宽换算成 1 个物理像素。
   */
  private void rebuildClosePath(double width, double height, double originX, double originY,
                                double scaleX, double scaleY) {
    double sceneCenterX = originX + width / 2.0;
    double sceneCenterY = originY + height / 2.0;
    // 对齐到最近物理像素中心（旧版固定 +0.5 逻辑像素在分数缩放下会落在像素边界）。
    double deviceCenterX = Math.round(sceneCenterX * scaleX - 0.5) + 0.5;
    double deviceCenterY = Math.round(sceneCenterY * scaleY - 0.5) + 0.5;
    double cx = deviceCenterX / scaleX - originX;
    double cy = deviceCenterY / scaleY - originY;
    double x0 = cx - 5.0;
    double x1 = cx + 5.0;
    double y0 = cy - 5.0;
    double y1 = cy + 5.0;
    icon.setContent("M" + number(x0) + " " + number(y0)
        + "L" + number(x1) + " " + number(y1)
        + "M" + number(x1) + " " + number(y0)
        + "L" + number(x0) + " " + number(y1));
    double scale = Math.max(scaleX, scaleY);
    icon.setStrokeWidth(1.0 / scale);
  }

  /**
   * 把一组物理像素矩形追加成一条填充路径（坐标换算回按钮局部逻辑坐标）。
   */
  private static void appendRect(StringBuilder path, PixelRect rect, double originX,
                                 double originY, double scaleX, double scaleY) {
    double x0 = rect.x0() / scaleX - originX;
    double y0 = rect.y0() / scaleY - originY;
    double x1 = rect.x1() / scaleX - originX;
    double y1 = rect.y1() / scaleY - originY;
    path.append('M').append(number(x0)).append(' ').append(number(y0))
        .append('H').append(number(x1))
        .append('V').append(number(y1))
        .append('H').append(number(x0))
        .append('Z');
  }

  /**
   * 计算最小化横线占据的物理像素矩形（左闭右开、上闭下开）。
   *
   * @param width    按钮逻辑宽度
   * @param height   按钮逻辑高度
   * @param originX  按钮左上角在 Scene 中的 X（逻辑像素）
   * @param originY  按钮左上角在 Scene 中的 Y（逻辑像素）
   * @param scaleX   输出缩放 X
   * @param scaleY   输出缩放 Y
   * @return 物理像素矩形列表
   */
  static List<PixelRect> minimizeRects(double width, double height,
                                       double originX, double originY,
                                       double scaleX, double scaleY) {
    List<PixelRect> rects = new ArrayList<>(1);
    double sx = scaleX > 0 ? scaleX : 1;
    double sy = scaleY > 0 ? scaleY : 1;
    long thickness = Math.max(1, Math.round(Math.max(sx, sy)));
    double cx = (originX + width / 2.0) * sx;
    double cy = (originY + height / 2.0) * sy;
    long x0 = Math.round(cx - 5.5 * sx);
    long x1 = Math.round(cx + 5.5 * sx);
    long y0 = Math.round(cy - thickness / 2.0);
    addRect(rects, x0, y0, x1, y0 + thickness);
    return rects;
  }

  /**
   * 生成最大化 / 还原图标的填充路径。
   *
   * <p>
   * 直边外沿仍吸附到整数物理像素，线宽取 {@code max(1, round(scale))} 个物理像素；
   * 方框四角采用 2 逻辑像素的小圆角（圆角半径同样取整到物理像素），
   * 通过外轮廓 + 内轮廓配合 {@link FillRule#EVEN_ODD} 得到空心圆角框。
   * </p>
   *
   * @param maximized 是否显示还原图标
   * @param width     按钮逻辑宽度
   * @param height    按钮逻辑高度
   * @param originX   按钮左上角在 Scene 中的 X（逻辑像素）
   * @param originY   按钮左上角在 Scene 中的 Y（逻辑像素）
   * @param scaleX    输出缩放 X
   * @param scaleY    输出缩放 Y
   * @return SVG 路径文本
   */
  static String maximizeIconPath(boolean maximized, double width, double height,
                                 double originX, double originY,
                                 double scaleX, double scaleY) {
    double sx = scaleX > 0 ? scaleX : 1;
    double sy = scaleY > 0 ? scaleY : 1;
    long thickness = Math.max(1, Math.round(Math.max(sx, sy)));
    double cx = (originX + width / 2.0) * sx;
    double cy = (originY + height / 2.0) * sy;
    StringBuilder path = new StringBuilder();
    if (!maximized) {
      long x0 = Math.round(cx - 5.5 * sx);
      long x1 = Math.round(cx + 5.5 * sx);
      long y0 = Math.round(cy - 5.5 * sy);
      long y1 = Math.round(cy + 5.5 * sy);
      appendRoundedFrame(path, x0, y0, x1, y1, thickness, originX, originY, sx, sy);
      return path.toString();
    }

    // 还原图标：后框（右上 L 形，左上 / 右下为直切端头，9×9）+ 前框（左下完整圆角方框，10×10）。
    // 前框略大于后框以平衡圆角后的视觉分量；整体外沿仍保持 13×13，与加圆角前一致。
    long backX0 = Math.round(cx - 2.5 * sx);
    long backX1 = Math.round(cx + 6.5 * sx);
    long backY0 = Math.round(cy - 6.5 * sy);
    long backY1 = Math.round(cy + 2.5 * sy);
    appendRoundedRestoreBack(path, backX0, backY0, backX1, backY1, thickness,
        originX, originY, sx, sy);

    long frontX0 = Math.round(cx - 6.5 * sx);
    long frontX1 = Math.round(cx + 3.5 * sx);
    long frontY0 = Math.round(cy - 3.5 * sy);
    long frontY1 = Math.round(cy + 6.5 * sy);
    appendRoundedFrame(path, frontX0, frontY0, frontX1, frontY1, thickness,
        originX, originY, sx, sy);
    return path.toString();
  }

  /**
   * 追加一个圆角空心方框：外轮廓 + 内轮廓，靠 even-odd 命中规则留出空心。
   */
  private static void appendRoundedFrame(StringBuilder path, long x0, long y0, long x1, long y1,
                                         long thickness, double originX, double originY,
                                         double sx, double sy) {
    double outerRx = roundedRadius(x0, x1, sx);
    double outerRy = roundedRadius(y0, y1, sy);
    appendRoundedRectContour(path, x0, y0, x1, y1, outerRx, outerRy,
        originX, originY, sx, sy);

    double innerX0 = x0 + thickness;
    double innerY0 = y0 + thickness;
    double innerX1 = x1 - thickness;
    double innerY1 = y1 - thickness;
    if (innerX1 > innerX0 && innerY1 > innerY0) {
      double innerRx = Math.max(0, outerRx - thickness);
      double innerRy = Math.max(0, outerRy - thickness);
      appendRoundedRectContour(path, innerX0, innerY0, innerX1, innerY1,
          innerRx, innerRy, originX, originY, sx, sy);
    }
  }

  /**
   * 追加一条顺时针的圆角矩形轮廓（坐标由物理像素换算回按钮局部逻辑坐标）。
   */
  private static void appendRoundedRectContour(StringBuilder path,
                                               double x0, double y0, double x1, double y1,
                                               double rx, double ry,
                                               double originX, double originY,
                                               double sx, double sy) {
    rx = Math.max(0, Math.min(rx, (x1 - x0) / 2.0));
    ry = Math.max(0, Math.min(ry, (y1 - y0) / 2.0));
    appendMove(path, x0 + rx, y0, originX, originY, sx, sy);
    if (rx > 0 && ry > 0) {
      appendLine(path, x1 - rx, y0, originX, originY, sx, sy);
      appendArc(path, rx, ry, x1, y0 + ry, 1, originX, originY, sx, sy);
      appendLine(path, x1, y1 - ry, originX, originY, sx, sy);
      appendArc(path, rx, ry, x1 - rx, y1, 1, originX, originY, sx, sy);
      appendLine(path, x0 + rx, y1, originX, originY, sx, sy);
      appendArc(path, rx, ry, x0, y1 - ry, 1, originX, originY, sx, sy);
      appendLine(path, x0, y0 + ry, originX, originY, sx, sy);
      appendArc(path, rx, ry, x0 + rx, y0, 1, originX, originY, sx, sy);
    } else {
      appendLine(path, x1, y0, originX, originY, sx, sy);
      appendLine(path, x1, y1, originX, originY, sx, sy);
      appendLine(path, x0, y1, originX, originY, sx, sy);
      appendLine(path, x0, y0, originX, originY, sx, sy);
    }
    path.append('Z');
  }

  /**
   * 追加还原图标的后框 L 形：上边 + 右边，右上外角与内角做圆角，另外两个自由端保持直切。
   */
  private static void appendRoundedRestoreBack(StringBuilder path,
                                               long x0, long y0, long x1, long y1,
                                               long thickness, double originX, double originY,
                                               double sx, double sy) {
    double outerRx = roundedRadius(x0, x1, sx);
    double outerRy = roundedRadius(y0, y1, sy);
    double innerRx = Math.max(0, outerRx - thickness);
    double innerRy = Math.max(0, outerRy - thickness);
    double innerX = x1 - thickness;
    double innerY = y0 + thickness;

    appendMove(path, x0, y0, originX, originY, sx, sy);
    if (outerRx > 0 && outerRy > 0) {
      appendLine(path, x1 - outerRx, y0, originX, originY, sx, sy);
      appendArc(path, outerRx, outerRy, x1, y0 + outerRy, 1,
          originX, originY, sx, sy);
    } else {
      appendLine(path, x1, y0, originX, originY, sx, sy);
    }
    appendLine(path, x1, y1, originX, originY, sx, sy);
    appendLine(path, innerX, y1, originX, originY, sx, sy);
    if (innerRx > 0 && innerRy > 0) {
      appendLine(path, innerX, innerY + innerRy, originX, originY, sx, sy);
      appendArc(path, innerRx, innerRy, innerX - innerRx, innerY, 0,
          originX, originY, sx, sy);
      appendLine(path, x0, innerY, originX, originY, sx, sy);
    } else {
      appendLine(path, innerX, innerY, originX, originY, sx, sy);
      appendLine(path, x0, innerY, originX, originY, sx, sy);
    }
    path.append('Z');
  }

  /** 圆角半径按当前输出缩放换算为物理像素，并限制不超过边长的一半。 */
  private static double roundedRadius(long lower, long upper, double scale) {
    double max = Math.max(0, (upper - lower) / 2.0);
    double radius = ICON_CORNER_RADIUS * scale;
    return Math.min(radius, max);
  }

  private static void appendMove(StringBuilder path, double x, double y,
                                 double originX, double originY, double sx, double sy) {
    path.append('M').append(number(x / sx - originX))
        .append(' ').append(number(y / sy - originY));
  }

  private static void appendLine(StringBuilder path, double x, double y,
                                 double originX, double originY, double sx, double sy) {
    path.append('L').append(number(x / sx - originX))
        .append(' ').append(number(y / sy - originY));
  }

  private static void appendArc(StringBuilder path, double rx, double ry,
                                double x, double y, int sweep,
                                double originX, double originY, double sx, double sy) {
    path.append('A').append(number(rx / sx)).append(' ').append(number(ry / sy))
        .append(" 0 0 ").append(sweep)
        .append(' ').append(number(x / sx - originX))
        .append(' ').append(number(y / sy - originY));
  }

  private static void addRect(List<PixelRect> rects, long x0, long y0, long x1, long y1) {
    if (x1 > x0 && y1 > y0) {
      rects.add(new PixelRect(x0, y0, x1, y1));
    }
  }

  /**
   * 当前窗口输出缩放；拿不到窗口时按 1 处理。
   */
  private double outputScale(boolean xAxis) {
    if (observedWindow == null) {
      return 1;
    }
    double scale = xAxis ? observedWindow.getOutputScaleX() : observedWindow.getOutputScaleY();
    return scale > 0 ? scale : 1;
  }

  /**
   * 尚未布局时的占位路径（坐标沿用原型栅格，布局后会替换为像素对齐路径）。
   */
  private String fallbackPath() {
    if (kind == Kind.MAXIMIZE && maximized) {
      return PATH_RESTORE;
    }
    return pathOf(kind);
  }

  private static String number(double value) {
    double rounded = Math.rint(value * 10000.0) / 10000.0;
    if (rounded == 0) {
      return "0";
    }
    double integral = Math.rint(rounded);
    if (rounded == integral) {
      return Long.toString((long) integral);
    }
    return String.format(Locale.ROOT, "%.4f", rounded);
  }

  /**
   * 类型对应的图标路径。
   *
   * @param kind 类型
   * @return {@code d} 文本
   */
  private static String pathOf(Kind kind) {
    return switch (kind) {
      case MINIMIZE -> PATH_MINIMIZE;
      case MAXIMIZE -> PATH_MAXIMIZE;
      case CLOSE -> PATH_CLOSE;
    };
  }

  /**
   * 类型对应的 style class（关闭按钮额外挂一档，供 CSS 写悬停红底）。
   *
   * @param kind 类型
   * @return style class
   */
  private static String styleClassOf(Kind kind) {
    return switch (kind) {
      case MINIMIZE -> "f-title-button-minimize";
      case MAXIMIZE -> "f-title-button-maximize";
      case CLOSE -> "f-title-button-close";
    };
  }

  /**
   * 一个物理像素矩形（左闭右开、上闭下开）。
   */
  record PixelRect(long x0, long y0, long x1, long y1) {
  }
}