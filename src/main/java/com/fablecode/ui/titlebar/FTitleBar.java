package com.fablecode.ui.titlebar;

import com.fablecode.ui.config.WindowConstants;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.Stage;

/**
 * FableCode 的标题栏：架在 JavaFX 27 的 {@link HeaderBar} 上。
 *
 * <p>
 * <b>为什么不自己写命中测试 / 拖动 / 缩放</b>：JavaFX 27 的 {@code StageStyle.EXTENDED} +
 * {@code HeaderBar} 已经把「拖动、双击最大化、八方向缩放、Snap 贴靠、caption 命中码」
 * 全部做了（实测见 FableUI 仓库的 {@code docs/EXPERIMENT-EXTENDED-RESULT.md}）。
 * 老实现为此维护了 2,830 行 JNA 窗口过程 + 964 行标题栏，现在只剩这一个类。
 * </p>
 *
 * <p>
 * <b>三个槽位照旧</b>：{@link #leadingSlot()} / {@link #centerSlot()} / {@link #trailingSlot()}，
 * 左侧槽位后接标题，右侧槽位后接三枚系统按钮 —— 与旧 {@code FTitleBar} 的用法一致，
 * 现有界面的迁移只需要换构造参数。
 * </p>
 *
 * <p>
 * <b>不再需要 markInteractive</b>：`HeaderBar` 的内容节点默认就**不可拖动**（只有背景可拖），
 * 所以标题栏里放业务按钮不会被当成拖动区。旧实现靠 {@code markInteractive} 登记，忘一次就点不动。
 * </p>
 */
public class FTitleBar extends HeaderBar {

  /** 最小化按钮。 */
  private final FTitleBarButton minimizeButton;

  /** 最大化按钮。 */
  private final FTitleBarButton maximizeButton;

  /** 关闭按钮。 */
  private final FTitleBarButton closeButton;

  /** 左侧槽位（业务控件，标题之前）。 */
  private final Pane leadingSlot = new Pane();

  /** 中间槽位（业务控件，居中）。 */
  private final Pane centerSlot = new Pane();

  /** 右侧槽位（业务控件，在系统按钮之前）。 */
  private final Pane trailingSlot = new Pane();

  /** 标题文字。 */
  private final Label titleLabel = new Label();

  /** 标题图标。 */
  private final ImageView titleIcon = new ImageView();

  /** 标题容器（图标 + 文字）。 */
  private final HBox titleBox = new HBox();

  /** 宿主窗口。 */
  private final Stage stage;

  /**
   * 构造标题栏。
   *
   * <p>
   * 构造时就做两件必须与窗口绑定的动作：把系统默认按钮高度置 0（改用自绘按钮）、
   * 把三个按钮的行为挂上 {@link HeaderButtonType}（这样 Windows 才会把它们当 caption 按钮，
   * 贴靠浮出与最大化命中码才有）。
   * </p>
   *
   * @param stage 宿主窗口，不能为 {@code null}
   */
  public FTitleBar(Stage stage) {
    if (stage == null) {
      throw new IllegalArgumentException("stage 不能为 null");
    }
    this.stage = stage;
    getStyleClass().add("f-title-bar");
    setPrefHeight(WindowConstants.TITLE_HEIGHT);
    setMinHeight(WindowConstants.TITLE_HEIGHT);

    // 系统按钮高度置 0 = 不要 JavaFX 画的默认按钮（27 的官方开关），
    // 我们自己画三枚，视觉才和主题 token 一致
    HeaderBar.setSystemButtonHeight(stage, 0);

    titleIcon.setFitWidth(WindowConstants.TITLE_ICON_WIDTH);
    titleIcon.setFitHeight(WindowConstants.TITLE_ICON_HEIGHT);
    titleIcon.setPreserveRatio(true);
    titleIcon.setSmooth(true);
    titleIcon.setVisible(false);
    titleIcon.setManaged(false);
    titleLabel.getStyleClass().add("f-title-text");
    // 标题文字与图标设为「鼠标穿透」：按在标题上应当拖窗口（用户直觉），
    // 而不是被 Label 吃掉按下事件。Label 本身有文本区域，默认是可拾取的。
    titleLabel.setMouseTransparent(true);
    titleIcon.setMouseTransparent(true);

    titleBox.setAlignment(Pos.CENTER_LEFT);
    titleBox.setSpacing(WindowConstants.TITLE_SLOT_GAP);
    titleBox.getChildren().addAll(titleIcon, titleLabel);

    // 三枚按钮不自己执行动作：声明 buttonType 之后由 JavaFX 的 HeaderButtonBehavior 负责
    // （最小化 → setIconified、最大化 → 切换、关闭 → 派发 WINDOW_CLOSE_REQUEST）。
    // 为什么不能两头都做：那样最大化会被切换两次，等于「点了没反应」。
    minimizeButton = new FTitleBarButton(FTitleBarButton.Kind.MINIMIZE, null);
    maximizeButton = new FTitleBarButton(FTitleBarButton.Kind.MAXIMIZE, null);
    closeButton = new FTitleBarButton(FTitleBarButton.Kind.CLOSE, null);

    // 关键一步：声明 caption 语义。不声明的话 Windows 拿不到 HTMINBUTTON / HTMAXBUTTON /
    // HTCLOSE，于是既没有悬停最大化按钮时的 Snap 浮出菜单，按下也会被当作标题栏开始拖窗口。
    HeaderBar.setButtonType(minimizeButton, HeaderButtonType.ICONIFY);
    HeaderBar.setButtonType(maximizeButton, HeaderButtonType.MAXIMIZE);
    HeaderBar.setButtonType(closeButton, HeaderButtonType.CLOSE);
    HBox buttons = new HBox(minimizeButton, maximizeButton, closeButton);
    buttons.setAlignment(Pos.CENTER_RIGHT);
    buttons.getStyleClass().add("f-title-buttons");

    // 三个槽位参与布局时要能撑开：中间槽位填满，左右按内容宽
    HBox.setHgrow(centerSlot, Priority.ALWAYS);
    leadingSlot.getStyleClass().add("f-title-slot");
    centerSlot.getStyleClass().add("f-title-slot");
    trailingSlot.getStyleClass().add("f-title-slot");
    leadingSlot.setMinWidth(0);
    centerSlot.setMinWidth(0);
    trailingSlot.setMinWidth(0);

    HBox leftArea = new HBox(leadingSlot, titleBox);
    leftArea.setAlignment(Pos.CENTER_LEFT);
    leftArea.setSpacing(WindowConstants.TITLE_SLOT_GAP);
    leftArea.setPadding(new Insets(0, 0, 0, WindowConstants.TITLE_LEADING_GAP));

    HBox rightArea = new HBox(trailingSlot, buttons);
    rightArea.setAlignment(Pos.CENTER_RIGHT);

    setLeft(leftArea);
    setCenter(centerSlot);
    setRight(rightArea);
  }

  /**
   * 左侧槽位：标题之前的业务控件（例如侧栏开关）。
   *
   * @return 可添加子节点的面板
   */
  public Pane leadingSlot() {
    return leadingSlot;
  }

  /**
   * 中间槽位：居中区域。
   *
   * @return 可添加子节点的面板
   */
  public Pane centerSlot() {
    return centerSlot;
  }

  /**
   * 右侧槽位：在三枚系统按钮之前。
   *
   * @return 可添加子节点的面板
   */
  public Pane trailingSlot() {
    return trailingSlot;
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
   * 设置标题图标（可为 {@code null}）。
   *
   * @param image 图标
   */
  public void setTitleIcon(Image image) {
    boolean hasIcon = image != null;
    titleIcon.setImage(image);
    titleIcon.setVisible(hasIcon);
    titleIcon.setManaged(hasIcon);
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
   * 同步最大化图标（还原 → 最大化时换图标）。
   *
   * @param maximized 是否已最大化
   */
  public void syncMaximized(boolean maximized) {
    maximizeButton.setMaximized(maximized);
  }

  /**
   * 取最大化按钮（给测试与主题核对用）。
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
   * 把窗口状态变化接到标题栏（最大化时换图标）。
   *
   * <p>
   * 由 {@code FxShell} 在挂载时调用；调用方不需要自己监听。
   * </p>
   */
  public void bindStageState() {
    stage.maximizedProperty().addListener((observable, old, now) -> syncMaximized(now));
    syncMaximized(stage.isMaximized());
  }

  /**
   * 是否把节点当作「可交互区」——{@code HeaderBar} 下不再需要，保留方法只为迁移期少改调用方。
   *
   * @param node 节点
   * @deprecated {@code HeaderBar} 的内容节点默认不可拖动，不需要登记
   */
  @Deprecated(since = "0.2.0", forRemoval = true)
  public void markInteractive(Node node) {
    // 空实现：见类注释「不再需要 markInteractive」
  }

  /**
   * {@link #markInteractive(Node)} 的对应方法，同样是空实现。
   *
   * @param node 节点
   * @deprecated 同 {@link #markInteractive(Node)}
   */
  @Deprecated(since = "0.2.0", forRemoval = true)
  public void unmarkInteractive(Node node) {
    // 空实现
  }
}
