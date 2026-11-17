package com.fablecode.ui.titlebar;

import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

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
 * 高度取自 {@code -fx-fablecode-title-height}。Java 侧不再持有 44×38 这类几何常量。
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
 * <b>居中为什么用 {@link StackPane} + {@link Group}</b>：图标是 {@link SVGPath}（非 resizable），
 * 它的原点在路径坐标里（例如关闭图标从 (4,4) 画到 (14,14)）。按「18×18 视口」手算偏移会让图标
 * 偏上偏左；{@code StackPane} 按子节点包围盒居中，天然正确。
 * </p>
 *
 * <p>
 * <b>为什么要平移 0.5px</b>：1px 描边的中心线落在整数像素边界上会被抗锯齿摊到两行，看起来发虚；
 * 偏半像素才锐利。偏移必须加在 {@link Group} 上，加在图标上会被居中运算抵消。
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

  /** 关闭图标：居中的叉。 */
  private static final String PATH_CLOSE = "M4 4 L14 14 M14 4 L4 14";

  /** 半像素对齐量：让 1px 描边压住整像素，避免发虚。 */
  private static final double PIXEL_ALIGN = 0.5;

  /** 按下伪类（{@link StackPane} 不像 {@code ButtonBase} 那样自动置位，得手动维护）。 */
  private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

  private final Kind kind;

  /** 图标路径。 */
  private final SVGPath icon = new SVGPath();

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

    icon.getStyleClass().add("f-title-icon");
    icon.setContent(pathOf(kind));
    icon.setMouseTransparent(true);

    Group iconHolder = new Group(icon);
    iconHolder.setMouseTransparent(true);
    iconHolder.setTranslateX(PIXEL_ALIGN);
    iconHolder.setTranslateY(PIXEL_ALIGN);
    getChildren().add(iconHolder);

    // 只维护「按下」外观，不执行动作、不 consume：
    // 动作由 HeaderButtonBehavior 的 MOUSE_RELEASED 处理器完成，consume 掉会让它收不到。
    addEventHandler(MouseEvent.MOUSE_PRESSED, event -> pseudoClassStateChanged(PRESSED, true));
    addEventHandler(MouseEvent.MOUSE_RELEASED, event -> pseudoClassStateChanged(PRESSED, false));
    addEventHandler(MouseEvent.MOUSE_EXITED, event -> pseudoClassStateChanged(PRESSED, false));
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
    icon.setContent(maximized ? PATH_RESTORE : PATH_MAXIMIZE);
    // 包围盒变了（单框 ↔ 双框），让 StackPane 重新居中
    requestLayout();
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
    // 换算到「本按钮」的坐标系：icon 的父节点是居中的 Group，直接读 boundsInParent 得到的是
    // Group 内的坐标（恒为视口中心附近），不能代表按钮内的位置
    Bounds inButton = sceneToLocal(icon.localToScene(icon.getBoundsInLocal()));
    return new double[] {inButton.getMinX() + inButton.getWidth() / 2.0,
        inButton.getMinY() + inButton.getHeight() / 2.0};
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
}
