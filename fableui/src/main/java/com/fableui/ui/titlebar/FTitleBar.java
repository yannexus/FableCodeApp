package com.fableui.ui.titlebar;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderButtonType;
import javafx.scene.layout.HeaderDragType;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/**
 * FableUI 的标题栏：直接组合 JavaFX 27 的 {@link HeaderBar}，不再自带布局算法。
 *
 * <p>
 * <b>与上一版的区别（重要）</b>：上一版把旧 Swing 实现的「左槽位 / 中槽位 / 右槽位」三个
 * {@code Pane} 原样搬了过来，再靠 {@code setPadding} 拼内边距、靠 {@code maxWidth} 压住中间槽位的拉伸。
 * 那是 JNA 时代的产物 —— 当时标题栏是一条 {@code JPanel}，必须自己摆位置。{@code HeaderBar}
 * 本身已经提供 {@code left / center / right} 三个区、{@code alignment} 与 {@code margin} 约束，
 * 再叠一层槽位只会互相打架（中间那个空 {@code Pane} 会铺满整条、吃掉按下事件，就是「拖不动」的根因）。
 * </p>
 *
 * <p>
 * <b>现在的结构只有两区</b>：
 * </p>
 * <ul>
 *   <li>{@code left} —— 图标 + 标题（可选前置业务控件，见 {@link #setLeadingContent(Node)}）；</li>
 *   <li>{@code right} —— 三枚自绘按钮（可选前置业务控件，见 {@link #setTrailingContent(Node)}）；</li>
 *   <li>{@code center} —— <b>默认 null</b>。中间没有节点，整段就是 {@code HeaderBar} 的背景，
 *       由框架负责拖动；确实需要居中的内容时才用 {@link #setCenterContent(Node)}。</li>
 * </ul>
 *
 * <p>
 * <b>拖动不再靠「鼠标穿透」</b>：{@code HeaderBar} 的拖动判定看的是 {@link HeaderDragType}，
 * 标题区标 {@link HeaderDragType#DRAGGABLE_SUBTREE}（连文字、图标一起算可拖），
 * 按钮区标 {@link HeaderDragType#NONE}（不许拖）。旧实现用 {@code setMouseTransparent(true)}
 * 绕开命中测试，等于把「这个节点不参与交互」和「这个节点可以被拖」混为一谈。
 * </p>
 *
 * <p>
 * <b>几何全部在 CSS</b>：高度、左右留白、按钮尺寸都写进 {@code base.css} 的
 * {@code .f-title-bar} / {@code .f-title-box} / {@code .f-title-button}，取自 {@code tokens.css} 的
 * {@code -fx-fableui-title-height}。Java 侧只留图标尺寸（{@link ImageView} 不吃 CSS）。
 * </p>
 */
public final class FTitleBar extends HeaderBar {

  /** 标题图标边长（{@link ImageView} 不是 {@code Region}，尺寸只能由代码给）。 */
  private static final int ICON_SIZE = 16;

  /** 宿主窗口。 */
  private final Stage stage;

  /** 标题图标。 */
  private final ImageView titleIcon = new ImageView();

  /** 标题文字。 */
  private final Label titleLabel = new Label();

  /** 左区：图标 + 文字（外加可选的前置控件）。 */
  private final HBox titleArea;

  /** 右区中「按钮之前」的业务控件（默认空，空了就不占位）。 */
  private final HBox trailingArea;

  /** 三枚按钮。 */
  private final FTitleBarButton minimizeButton;
  private final FTitleBarButton maximizeButton;
  private final FTitleBarButton closeButton;

  /**
   * 构造标题栏。
   *
   * @param stage 宿主窗口，不能为 {@code null}（{@code systemButtonHeight} 是挂在 Stage 上的属性）
   */
  public FTitleBar(Stage stage) {
    if (stage == null) {
      throw new IllegalArgumentException("stage must not be null");
    }
    this.stage = stage;
    getStyleClass().add("f-title-bar");

    // 关掉 JavaFX 画的系统按钮，改用自绘的三枚（视觉才能跟主题 token 一致）。
    // 这是 27 的官方开关，不是我们发明的兼容层。
    HeaderBar.setSystemButtonHeight(stage, 0);

    titleIcon.setFitWidth(ICON_SIZE);
    titleIcon.setFitHeight(ICON_SIZE);
    titleIcon.setPreserveRatio(true);
    titleIcon.setSmooth(true);
    titleIcon.setVisible(false);
    titleIcon.setManaged(false);
    titleLabel.getStyleClass().add("f-title-text");

    titleArea = new HBox(titleIcon, titleLabel);
    titleArea.setAlignment(Pos.CENTER_LEFT);
    titleArea.getStyleClass().add("f-title-box");
    // 连文字一起可拖：DRAGGABLE 只管节点自己、管不到子节点，所以用 SUBTREE 版本。
    // 后加进来的业务控件用 setLeadingContent 明确标 NONE 解除继承。
    HeaderBar.setDragType(titleArea, HeaderDragType.DRAGGABLE_SUBTREE);

    minimizeButton = new FTitleBarButton(FTitleBarButton.Kind.MINIMIZE);
    maximizeButton = new FTitleBarButton(FTitleBarButton.Kind.MAXIMIZE);
    closeButton = new FTitleBarButton(FTitleBarButton.Kind.CLOSE);

    // 声明 caption 语义：动作由 HeaderButtonBehavior 执行（最小化 / 切换最大化 / 派发关闭请求），
    // 命中码 HTMINBUTTON / HTMAXBUTTON / HTCLOSE 也由它提供 —— 没有 HTMAXBUTTON 就没有 Snap 浮出。
    HeaderBar.setButtonType(minimizeButton, HeaderButtonType.ICONIFY);
    HeaderBar.setButtonType(maximizeButton, HeaderButtonType.MAXIMIZE);
    HeaderBar.setButtonType(closeButton, HeaderButtonType.CLOSE);

    HBox buttons = new HBox(minimizeButton, maximizeButton, closeButton);
    buttons.setAlignment(Pos.CENTER_RIGHT);
    buttons.getStyleClass().add("f-title-buttons");

    trailingArea = new HBox();
    trailingArea.setAlignment(Pos.CENTER_RIGHT);
    trailingArea.getStyleClass().add("f-title-trailing");
    trailingArea.setVisible(false);
    trailingArea.setManaged(false);
    // 按钮与右侧业务控件都不参与拖动：交互控件被当成拖动区，点击会被原生移动循环接管
    HeaderBar.setDragType(trailingArea, HeaderDragType.NONE);
    HeaderBar.setDragType(buttons, HeaderDragType.NONE);

    HBox rightArea = new HBox(trailingArea, buttons);
    rightArea.setAlignment(Pos.CENTER_RIGHT);
    rightArea.getStyleClass().add("f-title-right");

    setLeft(titleArea);
    setRight(rightArea);
    // 故意不设 center：空容器会被撑满整条，把整段拖动区吃掉（见类注释）
  }

  /**
   * 设置标题文字。
   *
   * @param text 标题；{@code null} 或空串表示不显示
   */
  public void setTitleText(String text) {
    boolean hasText = text != null && !text.isEmpty();
    titleLabel.setText(hasText ? text : "");
    titleLabel.setVisible(hasText);
    titleLabel.setManaged(hasText);
  }

  /**
   * 设置标题图标。
   *
   * @param image 图标；{@code null} 表示不显示
   */
  public void setTitleIcon(Image image) {
    boolean hasIcon = image != null;
    titleIcon.setImage(image);
    titleIcon.setVisible(hasIcon);
    titleIcon.setManaged(hasIcon);
  }

  /**
   * 在标题之前插入业务控件（例如侧栏开关）。
   *
   * @param node 控件；{@code null} 表示移除
   */
  public void setLeadingContent(Node node) {
    titleArea.getChildren().removeIf(child -> child != titleIcon && child != titleLabel);
    if (node == null) {
      return;
    }
    // 明确标 NONE：交互控件不该继承标题区的 DRAGGABLE_SUBTREE，否则点击会被当成拖窗口
    HeaderBar.setDragType(node, HeaderDragType.NONE);
    titleArea.getChildren().add(0, node);
  }

  /**
   * 在三枚按钮之前插入业务控件（例如搜索框、状态徽标）。
   *
   * @param node 控件；{@code null} 表示移除
   */
  public void setTrailingContent(Node node) {
    trailingArea.getChildren().clear();
    if (node != null) {
      HeaderBar.setDragType(node, HeaderDragType.NONE);
      trailingArea.getChildren().add(node);
    }
    boolean hasContent = node != null;
    trailingArea.setVisible(hasContent);
    trailingArea.setManaged(hasContent);
  }

  /**
   * 设置居中内容。
   *
   * <p>
   * <b>默认没有居中区</b>，因为 {@code HeaderBar} 会把 center 子节点<b>撑满</b>可用宽度 ——
   * 一个空容器就能把整条标题栏的拖动区吃掉。真要放内容时注意两点：
   * </p>
   * <ul>
   *   <li>内容节点用 {@code setMaxWidth(Region.USE_PREF_SIZE)} 收缩到内容宽，
   *       或者确认「铺满整条」是可接受的；</li>
   *   <li>如果它是容器且中间留白也想能拖，给它标
   *       {@link HeaderDragType#DRAGGABLE}（只作用于容器自己，不影响里面的控件）。</li>
   * </ul>
   *
   * @param node 居中内容；{@code null} 表示移除
   */
  public void setCenterContent(Node node) {
    if (node == null) {
      setCenter(null);
      return;
    }
    HeaderBar.setAlignment(node, Pos.CENTER);
    if (node instanceof Pane pane) {
      HeaderBar.setDragType(pane, HeaderDragType.DRAGGABLE);
    }
    setCenter(node);
  }

  /**
   * 是否显示最小化按钮。
   *
   * @param visible true 显示
   */
  public void setMinimizeVisible(boolean visible) {
    minimizeButton.setVisible(visible);
    minimizeButton.setManaged(visible);
  }

  /**
   * 是否显示最大化按钮。
   *
   * @param visible true 显示
   */
  public void setMaximizeVisible(boolean visible) {
    maximizeButton.setVisible(visible);
    maximizeButton.setManaged(visible);
  }

  /**
   * 是否显示关闭按钮。
   *
   * @param visible true 显示
   */
  public void setCloseVisible(boolean visible) {
    closeButton.setVisible(visible);
    closeButton.setManaged(visible);
  }

  /**
   * 同步最大化图标（最大化时显示「还原」图标）。
   *
   * @param maximized 是否已最大化
   */
  public void syncMaximized(boolean maximized) {
    maximizeButton.setMaximized(maximized);
  }

  /**
   * 取最小化按钮（验证与主题核对用）。
   *
   * @return 最小化按钮
   */
  public FTitleBarButton minimizeButton() {
    return minimizeButton;
  }

  /**
   * 取最大化按钮（验证与主题核对用）。
   *
   * @return 最大化按钮
   */
  public FTitleBarButton maximizeButton() {
    return maximizeButton;
  }

  /**
   * 取关闭按钮。
   *
   * @return 关闭按钮
   */
  public FTitleBarButton closeButton() {
    return closeButton;
  }

  /**
   * 取标题区（验证用：核对拖动类型与几何）。
   *
   * @return 标题区容器
   */
  public Region titleArea() {
    return titleArea;
  }

  /**
   * 把窗口状态变化接到标题栏（最大化时换图标）。
   *
   * <p>
   * 由 {@code FxWindow.attach(...)} 在挂载时调用，调用方不需要自己监听。
   * </p>
   */
  public void bindStageState() {
    stage.maximizedProperty().addListener((observable, old, now) -> syncMaximized(now));
    syncMaximized(stage.isMaximized());
  }
}
