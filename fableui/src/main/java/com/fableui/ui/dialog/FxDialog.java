package com.fableui.ui.dialog;

import com.fableui.ui.FxWindow;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.core.FxTestMode;
import java.util.List;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

/**
 * 模态子窗口：**真正的 owned 窗口**，不是场景内覆盖层。
 *
 * <p>
 * 壳完全复用 {@link FxWindow}：{@link StageStyle#EXTENDED} + {@code HeaderBar}（{@link
 * com.fableui.ui.titlebar.FTitleBar}）。所以标题栏是窗口自己的标题栏 —— 拖动、关闭、Alt+F4、
 * 任务栏归属全部由窗口层负责，不需要任何鼠标事件拼出来的「假拖动」。这是它和旧 {@code FModal}
 * 的根本区别：旧实现把「窗口」画在场景里，拖不出主窗口，也没有自己的焦点与生命周期。
 * </p>
 *
 * <p>
 * <b>模块</b>：最小化 / 最大化按钮隐藏，只留关闭（对话框没有最小化的意义）；默认固定尺寸，
 * 需要拉伸的表单显式 {@link #resizable(boolean)}；正文仅在超出窗口上限时滚动；不压暗宿主。
 * </p>
 *
 * <p>
 * <b>owner</b>：{@link #show(StackPane)} 从宿主所在场景的窗口取 owner，调用方不用先查
 * {@code getScene().getWindow()}。
 * </p>
 *
 * <pre>{@code
 * FxDialog.of("Delete agent", "This removes qwen from the draft config.")
 *     .tone(FxDialog.Tone.DANGER)
 *     .action(cancel)
 *     .action(remove)
 *     .show(hostStack());
 * }</pre>
 */
public final class FxDialog {

  /**
   * 语义色（只影响正文顶部的图标块，标题栏不染色）。
   */
  public enum Tone {
    /** 普通：主色。 */
    ACCENT("accent", "i"),
    /** 警示：警示色。 */
    WARN("warn", "!"),
    /** 危险：危险色。 */
    DANGER("danger", "×");

    /** 样式类后缀。 */
    private final String suffix;

    /** 默认标记文字。 */
    private final String mark;

    Tone(String suffix, String mark) {
      this.suffix = suffix;
      this.mark = mark;
    }
  }

  /**
   * 宽度档位（内容宽，不含窗口隐形边框）。
   */
  public enum Size {
    /** 640：大表单。 */
    WIDE(640),
    /** 560：默认。 */
    MEDIUM(560);

    /** 内容宽。 */
    private final double width;

    Size(double width) {
      this.width = width;
    }
  }

  /** 宿主留白：窗口不进屏幕边缘、也不超过屏幕高度的这个比例之外。 */
  private static final double SCREEN_PADDING = 48;

  /** 计算最大窗口高度时给屏幕留的余量（任务栏 / 标题栏）。 */
  private static final double MAX_HEIGHT_RATIO = 0.86;

  /** 窗口最小高度（可调整大小时的下限）。 */
  private static final double MIN_HEIGHT = 220;

  /** EXTENDED 窗口的隐形边框：左右合计 16（各 8）。 */
  private static final double WINDOW_INSET_X = 16;

  /** EXTENDED 窗口的隐形边框：上下合计 8（各 4）。 */
  private static final double WINDOW_INSET_Y = 8;

  /**
   * 离屏模式（{@link FxTestMode#isOffscreen()}）：只排版、不出窗口。
   *
   * <p>
   * 界面验收走离屏渲染（{@code FxApp.renderOffscreen}），主场景都不上屏；子窗口要是真弹出来，
   * 会在这台机器桌面上闪一下、还会抢焦点，拍出来的主图也不含它。所以这个模式下窗口不 show，
   * 由 {@code FxApp} 把场景根单独渲染成第二张 PNG（{@link #headless()}）。
   * </p>
   */
  /** 离屏模式下等待出图的对话框（按 show 顺序）。 */
  private static final List<FxDialog> HEADLESS = new java.util.ArrayList<>();

  /** 宿主窗口。 */
  private final Stage stage;

  /** 壳（标题栏 + 场景）。 */
  private final FxWindow window;

  /** 场景根（BorderPane：标题栏 + 正文）。 */
  private final BorderPane shell;

  /** 正文列（head + 滚动正文 + 操作行）。 */
  private final VBox body = new VBox();

  /** 头部：图标块 + 副标题。 */
  private final HBox head = new HBox(10);

  /** 图标槽。 */
  private final StackPane iconSlot = new StackPane();

  /** 默认标记。 */
  private final Label iconMark = new Label("i");

  /** 副标题。 */
  private final Label subtitle = new Label();

  /** 正文槽。 */
  private final VBox content = new VBox();

  /** 正文滚动。 */
  private final FScrollPane scroll = new FScrollPane(content) {
    /** 向 VBox 声明高度依赖宽度，确保首显传入有限宽度。 */
    @Override
    public javafx.geometry.Orientation getContentBias() {
      return javafx.geometry.Orientation.HORIZONTAL;
    }

    /** 正文可能含换行节点：首显测高必须传入视口宽度，而非按无限宽度量单行。 */
    @Override
    protected double computePrefHeight(double width) {
      double contentWidth = width < 0 ? content.prefWidth(-1)
          : Math.max(0, width - snappedLeftInset() - snappedRightInset());
      return content.prefHeight(contentWidth) + snappedTopInset() + snappedBottomInset();
    }
  }.verticalOnly();

  /** 操作行。 */
  private final HBox actions = new HBox(8);

  /** 当前语义色。 */
  private Tone tone = Tone.ACCENT;

  /** 当前宽度档位。 */
  private Size size = Size.MEDIUM;

  /** 是否正在显示。 */
  private boolean showing;

  /** 是否已经排了一次「等宿主挂进场景再弹」的回调（防止重复排队）。 */
  private boolean scheduled;

  /** 是否正在同步窗口高度（避免内容高度变化触发重入）。 */
  private boolean fittingHeight;

  /** 是否允许 Esc 关闭。 */
  private boolean closeOnEscape = true;

  /** 关闭回调。 */
  private Runnable onClosed;

  /** 是否使用调用方图标。 */
  private boolean customIcon;

  /** 是否允许用户拖拽边缘调整窗口大小；默认固定，避免确认框被拉成畸形。 */
  private boolean resizable;

  /** 可缩放时的最小窗口宽（{@code <= 0} 表示用首显宽度）。 */
  private double minWidth;

  /** 可缩放时的最小窗口高（{@code <= 0} 表示用 {@link #MIN_HEIGHT}）。 */
  private double minHeight;

  /** 正文是否撑满窗口高度（默认按内容高度排版，超出滚动）。 */
  private boolean contentFill;

  /** 首显高度上限（<=0 表示按内容首选高度）。 */
  private double initialHeight;

  /** 是否 modal 打开（默认 true；modal 时标题栏不显示最小化）。 */
  private boolean modal = true;

  /**
   * 构造（modal，对话框默认）。
   *
   * @param titleText    标题（同时写窗口标题与标题栏）
   * @param subtitleText 副标题（可为 null）
   */
  private FxDialog(String titleText, String subtitleText) {
    this(titleText, subtitleText, true);
  }

  /**
   * 构造（按 modal 决定 modality；{@code false} 表示非 modal）。
   *
   * @param titleText    标题（同时写窗口标题与标题栏）
   * @param subtitleText 副标题（可为 null）
   * @param modal        是否 modal
   */
  private FxDialog(String titleText, String subtitleText, boolean modal) {
    stage = new Stage();
    stage.initModality(modal ? Modality.WINDOW_MODAL : Modality.NONE);
    this.modal = modal;
    // 默认固定尺寸：确认类对话框拉伸只会破坏排版；需要拉伸的表单显式 resizable(true)。
    stage.setResizable(false);
    // EXTENDED 必须在 show 之前设：设晚了系统标题栏会一直留着（与 FxWindow 的约定一致）
    stage.initStyle(StageStyle.EXTENDED);
    window = FxWindow.attach(stage);
    shell = (BorderPane) window.scene().getRoot();
    shell.getStyleClass().add("f-dialog-window");
    window.title(titleText == null ? "" : titleText);
    // 对话框默认 modal + 固定尺寸：没有最小化与最大化的意义；modal / resizable 开关由后续显式调用切换（默认 true / false）。
    window.titleBar().setMinimizeVisible(!modal);
    window.titleBar().setMaximizeVisible(resizable);

    iconSlot.getStyleClass().addAll("f-dialog-icon", "f-dialog-icon-accent");
    iconSlot.setMinSize(28, 28);
    iconSlot.setPrefSize(28, 28);
    iconSlot.setMaxSize(28, 28);
    iconMark.getStyleClass().add("f-dialog-icon-mark");
    iconSlot.getChildren().add(iconMark);

    subtitle.getStyleClass().add("f-dialog-subtitle");
    subtitle.setWrapText(true);
    HBox.setHgrow(subtitle, Priority.ALWAYS);
    subtitle.setMaxWidth(Double.MAX_VALUE);

    head.getStyleClass().add("f-dialog-head");
    head.setAlignment(Pos.TOP_LEFT);
    head.getChildren().addAll(iconSlot, subtitle);

    content.getStyleClass().add("f-dialog-content");
    scroll.getStyleClass().add("f-dialog-scroll");
    scroll.setFitToWidth(true);
    scroll.setMinHeight(0);
    content.heightProperty().addListener((obs, oldHeight, newHeight) -> {
      if (showing && !fittingHeight && !resizable) {
        Platform.runLater(this::fitWindowToContent);
      }
    });
    VBox.setVgrow(scroll, Priority.ALWAYS);

    actions.getStyleClass().add("f-dialog-actions");
    actions.setAlignment(Pos.CENTER_RIGHT);
    actions.setVisible(false);
    actions.setManaged(false);

    body.getStyleClass().add("f-dialog");
    body.getChildren().addAll(head, scroll, actions);
    window.content(body);

    subtitle(subtitleText);

    // 关闭（标题栏 × / Alt+F4 / 系统菜单）统一收敛到 hide()，保证 onClosed 只跑一次
    stage.setOnCloseRequest(event -> {
      event.consume();
      hide();
    });
    stage.setOnShown(event -> requestInitialFocus());
    // 窗口关闭（含被系统销毁）后把状态复位，避免复用同一实例时误判
    stage.setOnHidden(event -> {
      showing = false;
      if (onClosed != null) {
        onClosed.run();
      }
    });
    // Esc 过滤器只装一次：每次 show 都装会在同一场景上叠出多个监听
    installEscape();
  }

  /**
   * 快捷构造。
   *
   * @param titleText    标题
   * @param subtitleText 副标题（可为 null）
   * @return 对话框
   */
  public static FxDialog of(String titleText, String subtitleText) {
    return new FxDialog(titleText, subtitleText);
  }

  /**
   * 设置标题（窗口标题 + 标题栏文字）。
   *
   * @param text 标题
   * @return this
   */
  public FxDialog title(String text) {
    window.title(text == null ? "" : text);
    return this;
  }

  /**
   * 设置副标题；空值时整行（含图标块）不占位。
   *
   * @param text 副标题
   * @return this
   */
  public FxDialog subtitle(String text) {
    subtitle.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    head.setVisible(visible);
    head.setManaged(visible);
    return this;
  }

  /**
   * 设置语义色（图标块）。
   *
   * @param value 语义色
   * @return this
   */
  public FxDialog tone(Tone value) {
    iconSlot.getStyleClass().removeAll(
        "f-dialog-icon-accent", "f-dialog-icon-warn", "f-dialog-icon-danger");
    tone = value == null ? Tone.ACCENT : value;
    iconSlot.getStyleClass().add("f-dialog-icon-" + tone.suffix);
    if (!customIcon) {
      iconMark.setText(tone.mark);
    }
    return this;
  }

  /**
   * 设置图标（null 表示恢复默认文字标记）。
   *
   * @param icon 图标节点
   * @return this
   */
  public FxDialog icon(Node icon) {
    customIcon = icon != null;
    if (!customIcon) {
      iconMark.setText(tone.mark);
    }
    iconSlot.getChildren().setAll(icon == null ? new Node[] {iconMark} : new Node[] {icon});
    return this;
  }

  /**
   * 设置宽度档位。
   *
   * @param value 档位
   * @return this
   */
  public FxDialog size(Size value) {
    size = value == null ? Size.MEDIUM : value;
    return this;
  }

  /**
   * 设置是否允许拖拽窗口边缘调整大小。
   *
   * <p>默认 {@code false}：确认框 / 提示框拉伸只会破坏排版。表单类对话框可以显式打开，正文仍会在窗口内滚动。</p>
   *
   * <p>打开后标题栏显示最大化 / 还原按钮（{@code FxWindow} 的 {@code StageStyle#EXTENDED} 内自绘标题栏
   * 接管 {@code HEADER_MAXIMIZE}）；固定尺寸的对话框始终不显示。</p>
   *
   * @param value true 表示可缩放
   * @return this
   */
  public FxDialog resizable(boolean value) {
    resizable = value;
    stage.setResizable(value);
    // 可缩放才有最大化；固定尺寸的对话框不显示。
    window.titleBar().setMaximizeVisible(value);
    return this;
  }

  /**
   * 设置是否以 modal（阻断交互）打开。
   *
   * <p>默认 {@code true}。modal 窗口不显示最小化按钮（最小化 / 恢复是系统任务栏语义，对话框内没有）；
   * 非 modal（{@code Modality.NONE}）才恢复最小化可见。</p>
   *
   * @param value true 表示 modal；false 表示非 modal
   * @return this
   */
  public FxDialog modal(boolean value) {
    modal = value;
    // Stage 的 modality 由 initModality 初始化，这里跟随开关重设（show 之前可调）。
    stage.initModality(value ? Modality.WINDOW_MODAL : Modality.NONE);
    // modal 下最小化无意义；非 modal 才让用户看到最小化。
    window.titleBar().setMinimizeVisible(!modal);
    return this;
  }

  /**
   * 是否以 modal 打开。
   *
   * @return true 表示 modal
   */
  public boolean isModal() {
    return modal;
  }

  /**
   * 设置可缩放时的最小窗口尺寸。
   *
   * <p>默认下限是首显宽度 / {@link #MIN_HEIGHT}，只允许往大拉；预览类内容需要往小拉时显式给更小的值。</p>
   *
   * @param width  最小宽（{@code <= 0} 表示用首显宽度）
   * @param height 最小高（{@code <= 0} 表示用默认下限）
   * @return this
   */
  public FxDialog minSize(double width, double height) {
    minWidth = width;
    minHeight = height;
    return this;
  }

  /**
   * 设置首显高度上限（独立于正文最小高度）。
   *
   * <p>用于正文有固定最小高度、但默认窗口需要更紧凑的场景：首显按此高度截断并交给正文滚动区滚动，
   * 用户拖大窗口后仍按正文最小尺寸撑满；{@code <= 0} 表示不限制，按内容首选高度。</p>
   *
   * @param value 首显高度上限（窗口内容高度，像素）
   * @return this
   */
  public FxDialog initialHeight(double value) {
    initialHeight = value;
    return this;
  }

  /**
   * 正文是否撑满窗口高度。
   *
   * <p>默认 {@code false}：正文按内容高度排版，超出在窗口内滚动。图片预览这类「内容跟着窗口缩放」的
   * 正文需要撑满，否则拉大窗口只会多出空白。</p>
   *
   * @param value true 表示撑满
   * @return this
   */
  public FxDialog contentFill(boolean value) {
    contentFill = value;
    scroll.setFitToHeight(value);
    for (Node node : content.getChildren()) {
      VBox.setVgrow(node, value ? Priority.ALWAYS : null);
    }
    return this;
  }

  /**
   * 是否允许缩放。
   *
   * @return true 表示可缩放
   */
  public boolean isResizable() {
    return resizable;
  }

  /**
   * 设置正文（替换原内容，超高时在窗口内滚动）。
   *
   * @param node 正文
   * @return this
   */
  public FxDialog setContent(Node node) {
    content.getChildren().setAll(node == null ? new Node[0] : new Node[] {node});
    if (contentFill && node != null) {
      VBox.setVgrow(node, Priority.ALWAYS);
    }
    return this;
  }

  /**
   * 追加正文。
   *
   * @param node 正文
   * @return this
   */
  public FxDialog addContent(Node node) {
    if (node != null) {
      content.getChildren().add(node);
      if (contentFill) {
        VBox.setVgrow(node, Priority.ALWAYS);
      }
    }
    return this;
  }

  /**
   * 加操作按钮（第一个动作出现时操作行才显示）。
   *
   * @param node 按钮
   * @return this
   */
  public FxDialog addAction(Node node) {
    if (node == null) {
      return this;
    }
    if (!actions.isManaged()) {
      actions.setVisible(true);
      actions.setManaged(true);
    }
    actions.getChildren().add(node);
    return this;
  }

  /**
   * 设置是否允许 Esc 关闭。
   *
   * @param value true 表示允许
   * @return this
   */
  public FxDialog closeOnEscape(boolean value) {
    closeOnEscape = value;
    return this;
  }

  /**
   * 设置关闭回调（每次关闭都会调用一次）。
   *
   * @param action 回调
   * @return this
   */
  public FxDialog onClosed(Runnable action) {
    onClosed = action;
    return this;
  }

  /**
   * 是否正在显示。
   *
   * @return true 表示显示
   */
  public boolean isShowing() {
    return showing;
  }

  /**
   * 显示：owner 取宿主所在窗口。对话框不再给宿主加遮罩层。
   *
   * @param host 工作台内容区覆盖层（{@code StackPane}，仅用于取 owner）
   */
  public void show(StackPane host) {
    if (showing || scheduled) {
      return;
    }
    if (!FxTestMode.isOffscreen() && host != null && host.getScene() == null) {
      // 预览装配期：工作台还没挂进场景，这时拿不到 owner。
      // 等一次脉冲再弹，避免退化成「没有 owner 的独立窗口」。
      // 离屏截图模式不排队：那条路径是同步出图的，排到 runLater 里就再也拍不到。
      scheduled = true;
      Platform.runLater(() -> {
        scheduled = false;
        show(host);
      });
      return;
    }
    showInternal(ownerOf(host));
  }

  /**
   * 显示（已拿到 owner 时用）。
   *
   * @param owner 宿主窗口
   */
  public void show(Window owner) {
    showInternal(owner);
  }

  /**
   * 显示。
   *
   * @param owner 宿主窗口（可为 null，此时作为独立窗口显示）
   */
  private void showInternal(Window owner) {
    if (showing) {
      return;
    }
    if (owner != null && stage.getOwner() == null) {
      stage.initOwner(owner);
    }
    // 主题 + 页面样式表整体继承：只拷主题会让表单排版全丢（页面级 .fx-* 规则在另外 7 张里）
    Scene ownerScene = owner == null ? null : owner.getScene();
    if (ownerScene != null) {
      stage.getScene().getStylesheets().setAll(ownerScene.getStylesheets());
    }

    showing = true;
    if (FxTestMode.isOffscreen()) {
      // 离屏验收：不上屏、也不碰窗口尺寸（没 show 过的 EXTENDED 窗口报不出可靠宽高），
      // 直接按内容排一次版，由 FxApp 单独渲染这张窗口图。
      layoutHeadless();
      HEADLESS.add(this);
      return;
    }

    // 先按内容量尺寸。注意：EXTENDED 窗口在 show 之前 stage.sizeToScene() 是**空操作**
    // （实测把宽高设成 NaN，场景尺寸要等 show 之后才跟上），所以这里自己算，
    // 窗口隐形边框按 FxApp 的实测值：左右各 8、上下各 4。
    shell.setPrefWidth(size.width);
    shell.applyCss();
    Rectangle2D screen = screenOf(owner);
    double contentHeight = shell.prefHeight(size.width);
    double maxContentHeight = screen.getHeight() * MAX_HEIGHT_RATIO - WINDOW_INSET_Y;
    // 可缩放窗口运行中可能被拖得比内容最小尺寸还小，必须允许按需出滚动条。
    boolean overflow = resizable || contentHeight > maxContentHeight + 0.5;
    scroll.setVbarPolicy(overflow ? ScrollPane.ScrollBarPolicy.AS_NEEDED
        : ScrollPane.ScrollBarPolicy.NEVER);
    scroll.setHbarPolicy(resizable ? ScrollPane.ScrollBarPolicy.AS_NEEDED
        : ScrollPane.ScrollBarPolicy.NEVER);
    double height = Math.min(contentHeight, maxContentHeight);
    if (initialHeight > 0) {
      height = Math.min(height, Math.max(MIN_HEIGHT, initialHeight));
    }
    stage.setWidth(Math.min(size.width + WINDOW_INSET_X,
        screen.getWidth() - SCREEN_PADDING * 2));
    stage.setHeight(height + WINDOW_INSET_Y);
    if (resizable) {
      // 下限防止把表单压到不可用；固定尺寸的对话框不需要（也不应允许）改大小。
      // 预览类内容可以显式给更小的下限，让窗口也能往小拉。
      stage.setMinWidth(minWidth > 0 ? minWidth : stage.getWidth());
      stage.setMinHeight(Math.min(minHeight > 0 ? minHeight : MIN_HEIGHT, stage.getHeight()));
    }
    stage.setResizable(resizable);

    // 位置必须在 show 之前算好：show 之后再 setX/setY，窗口会先出现在系统默认位置再跳一下
    placeOnOwner();
    stage.show();
    // 首帧后再按真实排版校正一次，消掉字体/DPI 取整导致的 1px 溢出滚动条。
    // 可缩放对话框不做自动校正：内容高度会随窗口高度变化（contentFill），回调会把用户拖好的高度弹回去。
    if (!resizable) {
      Platform.runLater(this::fitWindowToContent);
    }
  }

  /**
   * 正文尺寸变化（例如表单校验提示显示 / 隐藏）后，把固定内容高度同步到窗口，
   * 只在内容真的超过屏幕上限时才启用纵向滚动条。
   */
  private void fitWindowToContent() {
    if (!showing || resizable || !stage.isShowing() || fittingHeight) {
      return;
    }
    fittingHeight = true;
    try {
      shell.applyCss();
      Rectangle2D screen = screenOf(stage.getOwner());
      double maxContentHeight = screen.getHeight() * MAX_HEIGHT_RATIO - WINDOW_INSET_Y;
      double contentHeight = shell.prefHeight(size.width);
      boolean overflow = contentHeight > maxContentHeight + 0.5;
      scroll.setVbarPolicy(overflow ? ScrollPane.ScrollBarPolicy.AS_NEEDED
          : ScrollPane.ScrollBarPolicy.NEVER);
      double targetHeight = Math.min(contentHeight, maxContentHeight) + WINDOW_INSET_Y;
      if (Math.abs(stage.getHeight() - targetHeight) > 0.5) {
        double oldHeight = stage.getHeight();
        stage.setHeight(targetHeight);
        double delta = targetHeight - oldHeight;
        double minY = screen.getMinY() + 8;
        double maxY = screen.getMaxY() - targetHeight - 8;
        double newY = stage.getY() - delta / 2;
        stage.setY(Math.max(minY, Math.min(newY, Math.max(minY, maxY))));
      }
      shell.applyCss();
      shell.layout();
    } finally {
      fittingHeight = false;
    }
  }

  /**
   * 离屏模式下把窗口内容排到目标尺寸（不 show，再截图）。
   */
  private void layoutHeadless() {
    double width = size.width;
    double maxHeight = Screen.getPrimary().getVisualBounds().getHeight() * MAX_HEIGHT_RATIO;
    shell.applyCss();
    double prefHeight = shell.prefHeight(width);
    boolean overflow = resizable || prefHeight > maxHeight + 0.5;
    scroll.setVbarPolicy(overflow ? ScrollPane.ScrollBarPolicy.AS_NEEDED
        : ScrollPane.ScrollBarPolicy.NEVER);
    scroll.setHbarPolicy(resizable ? ScrollPane.ScrollBarPolicy.AS_NEEDED
        : ScrollPane.ScrollBarPolicy.NEVER);
    double height = Math.min(prefHeight, maxHeight);
    if (initialHeight > 0) {
      height = Math.min(height, Math.max(MIN_HEIGHT, initialHeight));
    }
    shell.resize(width, height);
    shell.applyCss();
    shell.layout();
  }

  /**
   * 离屏模式待出图的对话框（{@link FxTestMode#isOffscreen()} 下由 {@code FxApp} 遍历）。
   *
   * @return 对话框列表
   */
  public static List<FxDialog> headless() {
    return List.copyOf(HEADLESS);
  }

  /**
   * 窗口场景根（离屏渲染用）。
   *
   * @return 场景根节点
   */
  public javafx.scene.Parent sceneRoot() {
    return shell;
  }

  /**
   * 关闭窗口（可重复调用）。真正的收尾在 {@code setOnHidden} 里，只跑一次。
   */
  public void hide() {
    if (stage.isShowing()) {
      stage.close();
    }
    if (FxTestMode.isOffscreen() && showing) {
      if (onClosed != null) { onClosed.run(); }
    }
    showing = false;
  }

  /**
   * 取窗口（验收与测试用）。
   *
   * @return 宿主窗口
   */
  public Stage stage() {
    return stage;
  }

  /**
   * 取壳（标题栏、场景）。
   *
   * @return 窗口句柄
   */
  public FxWindow window() {
    return window;
  }

  /**
   * 从宿主节点推 owner 窗口：宿主场景 → 窗口；宿主还没挂进场景时退到当前第一个可见窗口。
   *
   * @param host 宿主节点
   * @return owner；一个都找不到时返回 null（按独立窗口显示）
   */
  private static Window ownerOf(Node host) {
    if (host != null && host.getScene() != null && host.getScene().getWindow() != null) {
      return host.getScene().getWindow();
    }
    for (Window candidate : Window.getWindows()) {
      if (candidate.isShowing() && !(candidate instanceof Stage s && s.getOwner() != null)) {
        return candidate;
      }
    }
    return null;
  }

  /**
   * 居中于宿主窗口（略偏上：表单弹窗居中偏上更自然），并夹在屏幕内。
   */
  private void placeOnOwner() {
    Window owner = stage.getOwner();
    Rectangle2D screen = screenOf(owner);
    double width = stage.getWidth();
    double height = stage.getHeight();
    double x;
    double y;
    if (owner != null && owner.isShowing()) {
      x = owner.getX() + (owner.getWidth() - width) / 2;
      y = owner.getY() + (owner.getHeight() - height) / 2;
    } else {
      x = screen.getMinX() + (screen.getWidth() - width) / 2;
      y = screen.getMinY() + (screen.getHeight() - height) / 2;
    }
    x = Math.max(screen.getMinX() + 8, Math.min(x, screen.getMaxX() - width - 8));
    y = Math.max(screen.getMinY() + 8, Math.min(y, screen.getMaxY() - height - 8));
    stage.setX(x);
    stage.setY(y);
  }

  /**
   * 取 owner 所在的屏幕可视区（多屏 / 负坐标时按 owner 命中那一块）。
   *
   * @param owner 宿主窗口
   * @return 可视区
   */
  private static Rectangle2D screenOf(Window owner) {
    if (owner != null && owner.isShowing()) {
      List<Screen> screens = Screen.getScreensForRectangle(owner.getX(), owner.getY(),
          Math.max(1, owner.getWidth()), Math.max(1, owner.getHeight()));
      if (!screens.isEmpty()) {
        return screens.get(0).getVisualBounds();
      }
    }
    return Screen.getPrimary().getVisualBounds();
  }

  /**
   * Esc 关闭：装在对话框自己的场景上，不影响主窗口。
   */
  private void installEscape() {
    Scene scene = stage.getScene();
    scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
      if (closeOnEscape && event.getCode() == KeyCode.ESCAPE) {
        hide();
        event.consume();
      }
    });
  }

  /**
   * 打开后把焦点放到第一枚可聚焦控件（输入框优先）。
   */
  private void requestInitialFocus() {
    Platform.runLater(() -> {
      Node target = null;
      for (Node node : content.lookupAll(".text-field, .text-area, .f-text-field, .f-text-area")) {
        if (node.isVisible() && !node.isDisabled()) {
          target = node;
          break;
        }
      }
      if (target == null) {
        for (Node node : actions.getChildren()) {
          if (!node.isDisabled()) {
            target = node;
            break;
          }
        }
      }
      if (target != null) {
        target.requestFocus();
      }
    });
  }
}
