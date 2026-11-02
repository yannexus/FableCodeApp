package com.fablecode.fx.titlebar;

import com.fablecode.fx.config.WindowConstants;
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
 * <b>为什么继承 {@link StackPane} 而不是 {@code Region} 自己算坐标</b>：图标是
 * {@link SVGPath}（非 resizable 的 {@code Shape}），它的「原点」在路径坐标里 —— 例如关闭图标
 * 从 (4,4) 画到 (14,14)。用 {@code Region} 手工居中时，若按「18×18 视口」而不是「图形包围盒」
 * 算偏移，图标就会整体偏上偏左（人眼验收连续两次报「没居中」就是这个）。{@code StackPane} +
 * {@link Group} 的居中基于子节点包围盒，**天然正确**，不再手算。
 * </p>
 *
 * <p>
 * 图标用描边（{@code -fx-fill: transparent; -fx-stroke: …; -fx-stroke-width: 1}），并整体平移
 * <b>0.5px</b>：1px 描边的中心线落在像素边界上会被抗锯齿摊到两行（看起来发虚），偏半像素才锐利。
 * </p>
 *
 * <p>
 * 原生模式下这三个按钮由 Windows 当 caption 按钮处理（命中码 {@code HTCLOSE} /
 * {@code HTMAXBUTTON} / {@code HTMINBUTTON}），JavaFX 收不到鼠标事件，悬停态由
 * {@code WM_NCMOUSEMOVE} 回调加 {@code f-title-button-hover} 样式类；
 * 降级模式（{@code FableXManualDecorator}）下仍走本类的 JavaFX 点击处理。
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

  /** 最小化图标：居中的横线（视口中心 (9,9)）。 */
  private static final String PATH_MINIMIZE = "M4 9 H14";

  /** 最大化图标：居中方框。 */
  private static final String PATH_MAXIMIZE = "M4 4 H14 V14 H4 Z";

  /** 还原图标：前框（左下完整）+ 后框（右上两条边）。 */
  private static final String PATH_RESTORE = "M3 7 H11 V15 H3 Z M7 3 H15 V11";

  /** 关闭图标：居中的叉。 */
  private static final String PATH_CLOSE = "M4 4 L14 14 M14 4 L4 14";

  /** 半像素对齐量：让 1px 描边压住整像素，避免发虚。 */
  private static final double PIXEL_ALIGN = 0.5;

  /**
   * 原生模式下的悬停样式类。
   *
   * <p>
   * 这三个按钮在原生模式下被 Windows 当 caption 按钮吃掉鼠标消息，JavaFX 的 {@code :hover} 永远不会
   * 触发 —— 悬停态改由原生 {@code WM_NCMOUSEMOVE} 回调加这个样式类来表达。公开成常量是为了让
   * {@code FTitleBar} 与样式回归用例用的是同一个字符串（写错一个字母就是「悬停没反应」）。
   * </p>
   */
  public static final String HOVER_CLASS = "f-title-button-hover";

  /**
   * 按下样式类（与 {@code :pressed} 并存）。
   *
   * <p>
   * 为什么不只用 {@code :pressed}：JavaFX 的 CSS 层叠里伪类<b>不计入特异性</b>，
   * {@code .f-title-button-close.f-title-button-hover}（2 个类）会盖过
   * {@code .f-title-button-close:pressed}（1 个类 + 伪类），关闭按钮的按下态因此永远显示成悬停色。
   * 改成样式类后可以在样式表里给它多挂一个类把特异性抬高，见 {@code base.css} 系统按钮一节。
   * </p>
   */
  public static final String DOWN_CLASS = "f-title-button-down";

  /** 按下伪类（Region 不会自己产生这个伪类，得手动置位）。 */
  private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

  private final Kind kind;

  /** 点击动作（仅降级模式生效）。 */
  private final Runnable action;

  /** 图标路径。 */
  private final SVGPath icon = new SVGPath();

  /** 按下标记（不能依赖 `pressed` 伪类：它由 JavaFX 管理，会在 RELEASED 前被清掉）。 */
  private boolean armed;

  /**
   * 构造系统按钮。
   *
   * @param kind   按钮类型
   * @param action 降级模式下的点击动作
   */
  public FTitleBarButton(Kind kind, Runnable action) {
    this.kind = kind;
    this.action = action == null ? () -> { } : action;

    getStyleClass().addAll("f-title-button", styleClassOf(kind));
    setMinSize(WindowConstants.BUTTON_WIDTH, WindowConstants.BUTTON_HEIGHT);
    setPrefSize(WindowConstants.BUTTON_WIDTH, WindowConstants.BUTTON_HEIGHT);
    setMaxSize(WindowConstants.BUTTON_WIDTH, WindowConstants.BUTTON_HEIGHT);
    setFocusTraversable(false);
    // 居中交给 StackPane（基于子节点包围盒，不需要知道图形本身的坐标）
    setAlignment(Pos.CENTER);
    setPadding(Insets.EMPTY);

    icon.getStyleClass().add("f-title-icon");
    icon.setContent(pathOf(kind));
    icon.setMouseTransparent(true);

    Group iconHolder = new Group(icon);
    iconHolder.setMouseTransparent(true);
    // 半像素偏移必须加在 **Group** 上：StackPane 是按子节点 layoutBounds 居中的，
    // 若把偏移加在 icon 上，居中会把那 0.5 抵消掉 —— 1px 描边中心线正好落在整像素边界，
    // 于是被抗锯齿摊成两行 49% 的灰（实测 y=18:0.49 / y=19:0.49），观感就是「变粗发虚」。
    iconHolder.setTranslateX(PIXEL_ALIGN);
    iconHolder.setTranslateY(PIXEL_ALIGN);
    getChildren().add(iconHolder);

    addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
      setArmed(true);
      event.consume();
    });
    addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
      boolean wasArmed = armed;
      setArmed(false);
      if (wasArmed && contains(event.getX(), event.getY())) {
        this.action.run();
      }
      event.consume();
    });
    addEventHandler(MouseEvent.MOUSE_EXITED, event -> setArmed(false));
  }

  /**
   * 由原生层设置「按下」外观（capture 按钮的鼠标消息到不了 JavaFX）。
   *
   * @param value true 表示按下
   */
  public void setNativePressed(boolean value) {
    setArmed(value);
  }

  /**
   * 设置「按下」状态：同时维护 {@code armed}、{@code :pressed} 伪类与 {@code f-title-button-down} 样式类。
   *
   * <p>
   * {@link javafx.scene.layout.StackPane} 不像 {@code ButtonBase} 那样自动置 {@code :pressed}，
   * 必须自己置位。样式类与伪类都要挂：伪类留给使用者自行写 {@code :pressed} 规则的场合，
   * 框架自带样式表用的是样式类（伪类在 JavaFX 层叠里斗不过「两个类」的选择器，见 {@link #DOWN_CLASS}）。
   * </p>
   *
   * @param value true 表示按下
   */
  private void setArmed(boolean value) {
    if (armed == value) {
      return;
    }
    armed = value;
    pseudoClassStateChanged(PRESSED, value);
    if (value) {
      if (!getStyleClass().contains(DOWN_CLASS)) {
        getStyleClass().add(DOWN_CLASS);
      }
    } else {
      getStyleClass().remove(DOWN_CLASS);
    }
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
