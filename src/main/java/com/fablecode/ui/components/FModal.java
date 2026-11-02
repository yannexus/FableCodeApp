package com.fablecode.ui.components;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 弹窗壳：遮罩 + 居中卡片 + 图标块 + 标题 / 副标题 + 内容槽 + 操作行。
 *
 * <p>
 * 只提供壳，不提供业务按钮。卡片宽度 640（{@link Size#MEDIUM} 为 560），
 * 内容区高度超过可视区时由内部滚动条接管；操作行固定在卡片底部，**不会在小窗口里被裁掉**
 * （原型 §9.2.1 的验收项）。Esc 关闭、点遮罩关闭可配，具体动作由调用方接。
 * </p>
 *
 * <p>
 * 它是**场景内覆盖层**，不是独立 Stage：调用方给一个铺满窗口的 {@link StackPane} 作为宿主，
 * {@link #show(StackPane)} 把弹窗加到最上层，{@link #hide()} 移除。这样不会绕过 FableX
 * 的无边框窗口 / 原生标题栏体系。
 * </p>
 *
 * <pre>{@code
 * FModal modal = FModal.of("切换分支", "当前工作区有 2 个未提交修改。")
 *     .setContent(new FKeyValueList().add("目标分支", "feature/b3"))
 *     .addAction(FButton.of("取消", FButton.Variant.QUIET).onClick(modal::hide))
 *     .addAction(FButton.of("切换", FButton.Variant.PRIMARY));
 * modal.show(windowRootStackPane);
 * }</pre>
 */
public class FModal extends StackPane {

  /**
   * 语义色。
   */
  public enum Tone {
    /** 普通：主色。 */
    ACCENT("accent", "i"),
    /** 警示：警示色。 */
    WARN("warn", "!"),
    /** 危险：危险色。 */
    DANGER("danger", "\u00d7");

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
   * 宽度档位。
   */
  public enum Size {
    /** 640：默认。 */
    WIDE(640),
    /** 560：中等。 */
    MEDIUM(560);

    /** 宽度。 */
    private final double width;

    Size(double width) {
      this.width = width;
    }
  }

  /** 卡片与宿主边缘的最小留白。 */
  private static final double HOST_PADDING = 16;

  /** 内容区最大高度。 */
  private static final double CONTENT_MAX_HEIGHT = 420;

  /** 卡片。 */
  private final VBox card = new VBox();

  /** 头部。 */
  private final HBox head = new HBox(10);

  /** 图标槽。 */
  private final StackPane iconSlot = new StackPane();

  /** 默认标记。 */
  private final Label iconMark = new Label("i");

  /** 标题。 */
  private final Label title = new Label();

  /** 副标题。 */
  private final Label subtitle = new Label();

  /** 头部右侧工具槽。 */
  private final HBox headTools = new HBox(6);

  /** 内容槽。 */
  private final VBox content = new VBox();

  /** 内容滚动。 */
  private final FScrollPane scroll = FScrollPane.of(content).verticalOnly();

  /** 操作行。 */
  private final HBox actions = new HBox(8);

  /** 当前语义色。 */
  private Tone tone = Tone.ACCENT;

  /** 当前宽度档位。 */
  private Size size = Size.WIDE;

  /** 当前宿主。 */
  private StackPane host;

  /** 是否正在显示。 */
  private boolean showing;

  /** 是否允许 Esc 关闭。 */
  private boolean closeOnEscape = true;

  /** 是否允许点遮罩关闭。 */
  private boolean closeOnMaskClick;

  /** 关闭回调。 */
  private Runnable onClosed;

  /** 卡片最大宽度绑定。 */
  private DoubleBinding widthBinding;

  /** 内容最大高度绑定。 */
  private DoubleBinding heightBinding;

  /** 是否使用调用方图标。 */
  private boolean customIcon;

  /**
   * 构造。
   */
  public FModal() {
    getStyleClass().add("f-modal-layer");
    setAlignment(Pos.CENTER);
    setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    setFocusTraversable(true);

    card.getStyleClass().add("f-modal");
    card.setFillWidth(true);
    card.setPrefWidth(size.width);
    // 卡片按内容高度走；内容再高由 scroll.maxHeight 绑定宿主收紧。StackPane 直接子节点
    // 默认会被拉到可用高度，短确认框会变成一块大空板，所以这里显式锁到 pref。
    card.setMaxHeight(Region.USE_PREF_SIZE);

    iconSlot.getStyleClass().addAll("f-modal-icon", "f-modal-icon-accent");
    iconSlot.setMinSize(28, 28);
    iconSlot.setPrefSize(28, 28);
    iconSlot.setMaxSize(28, 28);
    iconMark.getStyleClass().add("f-modal-icon-mark");
    iconSlot.getChildren().add(iconMark);

    title.getStyleClass().add("f-modal-title");
    title.setWrapText(true);
    subtitle.getStyleClass().add("f-modal-subtitle");
    subtitle.setWrapText(true);
    subtitle.setVisible(false);
    subtitle.setManaged(false);

    VBox titles = new VBox(2, title, subtitle);
    titles.setMinWidth(0);
    HBox.setHgrow(titles, Priority.ALWAYS);

    headTools.getStyleClass().add("f-modal-head-tools");
    headTools.setAlignment(Pos.CENTER_RIGHT);
    head.getStyleClass().add("f-modal-head");
    head.setAlignment(Pos.TOP_LEFT);
    head.getChildren().addAll(iconSlot, titles, headTools);

    content.getStyleClass().add("f-modal-content");
    content.setSpacing(10);
    scroll.getStyleClass().add("f-modal-scroll");
    scroll.setFitToWidth(true);
    scroll.setMinHeight(0);
    VBox.setVgrow(scroll, Priority.ALWAYS);

    actions.getStyleClass().add("f-modal-actions");
    actions.setAlignment(Pos.CENTER_RIGHT);
    actions.setVisible(false);
    actions.setManaged(false);

    card.getChildren().addAll(head, scroll, actions);
    getChildren().add(card);

    addEventFilter(KeyEvent.KEY_PRESSED, this::handleKey);
    addEventHandler(MouseEvent.MOUSE_CLICKED, event -> {
      if (closeOnMaskClick && event.getTarget() == this) {
        hide();
      }
    });
  }

  /**
   * 快捷构造。
   *
   * @param titleText    标题
   * @param subtitleText 副标题（可为 null）
   * @return 弹窗
   */
  public static FModal of(String titleText, String subtitleText) {
    return new FModal().title(titleText).subtitle(subtitleText);
  }

  /**
   * 设置标题。
   *
   * @param text 标题
   * @return this
   */
  public FModal title(String text) {
    title.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 设置副标题（空表示隐藏）。
   *
   * @param text 副标题
   * @return this
   */
  public FModal subtitle(String text) {
    subtitle.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    subtitle.setVisible(visible);
    subtitle.setManaged(visible);
    return this;
  }

  /**
   * 设置语义色。
   *
   * @param value 语义色
   * @return this
   */
  public FModal tone(Tone value) {
    iconSlot.getStyleClass().removeAll(
        "f-modal-icon-accent", "f-modal-icon-warn", "f-modal-icon-danger");
    tone = value == null ? Tone.ACCENT : value;
    iconSlot.getStyleClass().add("f-modal-icon-" + tone.suffix);
    if (!customIcon) {
      iconMark.setText(tone.mark);
    }
    return this;
  }

  /**
   * 当前语义色。
   *
   * @return 语义色
   */
  public Tone tone() {
    return tone;
  }

  /**
   * 设置宽度档位。
   *
   * @param value 档位
   * @return this
   */
  public FModal size(Size value) {
    size = value == null ? Size.WIDE : value;
    card.setPrefWidth(size.width);
    if (showing && host != null) {
      bindSize(host);
    }
    return this;
  }

  /**
   * 当前宽度档位。
   *
   * @return 档位
   */
  public Size size() {
    return size;
  }

  /**
   * 设置图标（null 表示恢复默认文字标记）。
   *
   * @param icon 图标节点
   * @return this
   */
  public FModal icon(Node icon) {
    customIcon = icon != null;
    if (!customIcon) {
      iconMark.setText(tone.mark);
    }
    iconSlot.getChildren().setAll(icon == null ? new Node[] {iconMark} : new Node[] {icon});
    return this;
  }

  /**
   * 设置内容（替换原内容）。
   *
   * @param node 内容
   * @return this
   */
  public FModal setContent(Node node) {
    content.getChildren().setAll(node == null ? new Node[0] : new Node[] {node});
    return this;
  }

  /**
   * 追加内容。
   *
   * @param node 内容
   * @return this
   */
  public FModal addContent(Node node) {
    if (node != null) {
      content.getChildren().add(node);
    }
    return this;
  }

  /**
   * 加操作按钮（第一个动作出现时操作行才显示）。
   *
   * @param node 按钮 / 节点
   * @return this
   */
  public FModal addAction(Node node) {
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
   * 内容槽（调用方动态增删时用）。
   *
   * @return 内容槽
   */
  public VBox contentSlot() {
    return content;
  }

  /**
   * 操作行（调用方动态增删时用）。
   *
   * @return 操作行
   */
  public HBox actions() {
    return actions;
  }

  /**
   * 头部右侧工具槽（关闭按钮等）。
   *
   * @return 工具槽
   */
  public HBox headTools() {
    return headTools;
  }

  /**
   * 卡片（测试 / 高级样式用）。
   *
   * @return 卡片
   */
  public VBox card() {
    return card;
  }

  /**
   * 设置是否允许 Esc 关闭。
   *
   * @param value true 表示允许
   * @return this
   */
  public FModal closeOnEscape(boolean value) {
    closeOnEscape = value;
    return this;
  }

  /**
   * 设置是否允许点遮罩关闭。
   *
   * @param value true 表示允许
   * @return this
   */
  public FModal closeOnMaskClick(boolean value) {
    closeOnMaskClick = value;
    return this;
  }

  /**
   * 设置关闭回调。
   *
   * @param action 回调
   * @return this
   */
  public FModal onClosed(Runnable action) {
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
   * 在宿主 StackPane 上显示（加到最上层）。
   *
   * @param host 铺满窗口的 StackPane
   */
  public void show(StackPane host) {
    if (host == null) {
      return;
    }
    if (showing) {
      hide();
    }
    this.host = host;
    if (getParent() instanceof Pane parent) {
      parent.getChildren().remove(this);
    }
    card.setPrefWidth(size.width);
    bindSize(host);
    host.getChildren().add(this);
    showing = true;
    toFront();
    Platform.runLater(this::requestFocus);
  }

  /**
   * 关闭并从宿主移除。
   */
  public void hide() {
    if (!showing) {
      return;
    }
    showing = false;
    unbindSize();
    if (getParent() instanceof Pane parent) {
      parent.getChildren().remove(this);
    }
    host = null;
    if (onClosed != null) {
      onClosed.run();
    }
  }

  /**
   * 绑定卡片宽 / 内容高到宿主尺寸，保证小窗口不越界。
   *
   * @param host 宿主
   */
  private void bindSize(StackPane host) {
    unbindSize();
    widthBinding = Bindings.createDoubleBinding(
        () -> Math.min(size.width, Math.max(0, host.getWidth() - HOST_PADDING * 2)),
        host.widthProperty(), card.prefWidthProperty());
    heightBinding = Bindings.createDoubleBinding(
        () -> Math.min(CONTENT_MAX_HEIGHT, Math.max(120, host.getHeight() - 180)),
        host.heightProperty());
    card.maxWidthProperty().bind(widthBinding);
    scroll.maxHeightProperty().bind(heightBinding);
  }

  /**
   * 解绑尺寸。
   */
  private void unbindSize() {
    card.maxWidthProperty().unbind();
    scroll.maxHeightProperty().unbind();
    widthBinding = null;
    heightBinding = null;
  }

  /**
   * Esc 关闭。
   *
   * @param event 键盘事件
   */
  private void handleKey(KeyEvent event) {
    if (closeOnEscape && event.getCode() == KeyCode.ESCAPE) {
      hide();
      event.consume();
    }
  }
}
