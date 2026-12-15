package com.fableui.ui.components;

import java.util.Objects;
import java.util.function.Consumer;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 工具 / 任务状态行：状态点 + 名称 + 参数 + 右侧状态与耗时，可展开技术详情。
 *
 * <p>
 * **不认「工具调用」字段**：名称、参数、状态、耗时都是通用属性，命令、构建、网络请求都能用。
 * 状态点用颜色表达 OK / RUN / WAIT / FAIL / IDLE，具体文案由调用方给。
 * </p>
 *
 * <pre>{@code
 * FStatusRow row = FStatusRow.of("mvn test")
 *     .argument("-pl app")
 *     .status(FStatusRow.Status.OK)
 *     .duration("12.4s")
 *     .detail("BUILD SUCCESS");
 * }</pre>
 */
public class FStatusRow extends VBox {

  /** 行高（原型 {@code .tool-line} 34）。 */
  private static final double LINE_HEIGHT = 34;

  /** 展开伪类。 */
  private static final PseudoClass EXPANDED = PseudoClass.getPseudoClass("expanded");

  /**
   * 状态。
   */
  public enum Status {
    /** 成功：成功色点。 */
    OK("ok"),
    /** 运行中：警示色点。 */
    RUN("run"),
    /** 等待中：警示色点。 */
    WAIT("wait"),
    /** 失败：危险色点。 */
    FAIL("fail"),
    /** 空闲 / 未知：中性灰点。 */
    IDLE("idle");

    /** 样式类后缀。 */
    private final String suffix;

    Status(String suffix) {
      this.suffix = suffix;
    }

    /**
     * 样式类后缀。
     *
     * @return 后缀
     */
    public String suffix() {
      return suffix;
    }
  }

  /** 状态点。 */
  private final Region dot = new Region();

  /** 名称。 */
  private final Label name = new Label();

  /** 参数。 */
  private final Label argument = new Label();

  /** 行尾次级文本（命令原文等），默认隐藏。 */
  private final Label hint = new Label();

  /** 参数与次级文本之间的分隔点，默认隐藏。 */
  private final Label separator = new Label("·");

  /** 状态文字。 */
  private final Label state = new Label();

  /** 耗时。 */
  private final Label duration = new Label();

  /** 展开箭头（可展开时显示）。控件自带的 chrome，不依赖应用层图标资源。 */
  private final Node arrow = IconPaths.create(13, "f-status-row-arrow", new double[] {9, 18, 15, 12, 9, 6});

  /** 箭头容器（显隐 + 展开伪类）。 */
  private final StackPane twist = new StackPane(arrow);

  /** 左侧图标槽（调用方可选给图标）。 */
  private final StackPane iconSlot = new StackPane();

  /** 详情容器的默认高度上限（像素）：超出后详情自己纵向滚动，不再把内容裁掉。 */
  public static final double DETAIL_MAX_HEIGHT = 240;

  /** 详情容器。 */
  private final VBox detail = new VBox(6);

  /** 当前状态。 */
  private Status status = Status.IDLE;

  /** 是否可展开。 */
  private boolean expandable;

  /** 是否预留箭头槽位：没有详情的行也保留 14px 空白槽，使名称标签对齐。 */
  private boolean arrowSlotReserved;

  /** 是否已经装过按下态处理器（可展开状态可能后置设置）。 */
  private boolean pressInstalled;

  /** 是否已展开。 */
  private boolean expanded;

  /** 展开状态变化回调（用于重建行时恢复用户展开的详情）。 */
  private Consumer<Boolean> onExpanded = value -> {
  };

  /** 整行（点击展开）。 */
  private final HBox line;

  /** 行文字流光：运行中让名称与参数渐变色扫过。 */
  private final FTextShimmer textShimmer;

  /** 行呼吸：排队 / 等待审批时使用。 */
  private final FPulse pulse;

  /**
   * 构造。
   *
   * @param text 名称
   */
  public FStatusRow(String text) {
    getStyleClass().add("f-status-row");

    dot.getStyleClass().addAll("f-status-row-dot", "f-status-row-dot-idle");
    dot.setMinSize(6, 6);
    dot.setPrefSize(6, 6);
    dot.setMaxSize(6, 6);

    arrow.setMouseTransparent(true);
    twist.getStyleClass().add("f-status-row-twist");
    twist.setMinSize(14, 14);
    twist.setPrefSize(14, 14);
    twist.setMaxSize(14, 14);
    twist.setVisible(false);
    twist.setManaged(false);

    iconSlot.getStyleClass().add("f-status-row-icon");
    iconSlot.setMinSize(15, 15);
    iconSlot.setPrefSize(15, 15);
    iconSlot.setMaxSize(15, 15);

    name.setText(text == null ? "" : text);
    name.getStyleClass().add("f-status-row-name");
    name.setMinWidth(Region.USE_PREF_SIZE);

    argument.getStyleClass().add("f-status-row-argument");
    argument.setWrapText(false);
    argument.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
    argument.setMinWidth(0);
    argument.setMaxWidth(Double.MAX_VALUE);

    hint.getStyleClass().add("f-status-row-hint");
    hint.setWrapText(false);
    hint.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
    hint.setMinWidth(0);
    hint.setMaxWidth(Double.MAX_VALUE);
    hint.setVisible(false);
    hint.setManaged(false);
    hint.setMaxWidth(480);

    separator.getStyleClass().add("f-status-row-separator");
    separator.setVisible(false);
    separator.setManaged(false);

    // 参数与次级文本放同一个盒子里：多余宽度留在盒子末尾，不会把两段文字顶开。
    HBox body = new HBox(6, argument, separator, hint);
    body.getStyleClass().add("f-status-row-body");
    body.setAlignment(Pos.CENTER_LEFT);
    body.setMinWidth(0);
    HBox.setHgrow(body, Priority.ALWAYS);

    state.getStyleClass().add("f-status-row-state");
    state.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    duration.getStyleClass().add("f-status-row-duration");
    duration.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    duration.setVisible(false);
    duration.setManaged(false);

    separator.getStyleClass().add(FTextSelection.IGNORE_CLASS);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    line = new HBox(8, twist, iconSlot, name, body, spacer, dot, state, duration);
    line.getStyleClass().add("f-status-line");
    line.setAlignment(Pos.CENTER_LEFT);
    line.setMinHeight(LINE_HEIGHT);
    line.setPrefHeight(LINE_HEIGHT);
    line.setMaxHeight(LINE_HEIGHT);
    line.setOnMouseClicked(event -> {
      // 只有主键切换详情；右键留给上下文菜单，不改变展开状态。
      if (expandable && event.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
        setExpanded(!expanded);
      }
    });
    line.setOnKeyPressed(event -> {
      if (!expandable) {
        return;
      }
      if (event.getCode() == javafx.scene.input.KeyCode.ENTER
          || event.getCode() == javafx.scene.input.KeyCode.SPACE) {
        setExpanded(!expanded);
        event.consume();
      }
    });

    detail.getStyleClass().add("f-status-detail");
    detail.setVisible(false);
    detail.setManaged(false);

    // 名称、参数、行尾命令原文共用一条光带：三者是同一行在跑，不能各扫各的。
    // 命令文本默认隐藏，不可见的目标不参与染色与跨度计算。
    textShimmer = FTextShimmer.unified(name, argument, hint);
    pulse = new FPulse(line);
    getChildren().addAll(line, detail);
  }

  /**
   * 快捷构造。
   *
   * @param text 名称
   * @return 行
   */
  public static FStatusRow of(String text) {
    return new FStatusRow(text);
  }

  /**
   * 左侧图标（null 表示隐藏）。
   *
   * @param icon 图标节点
   * @return this
   */
  public FStatusRow icon(Node icon) {
    iconSlot.getChildren().setAll(icon == null ? new Node[0] : new Node[] {icon});
    iconSlot.setVisible(icon != null);
    iconSlot.setManaged(icon != null);
    return this;
  }

  /**
   * 设置名称。
   *
   * @param text 名称
   * @return this
   */
  public FStatusRow name(String text) {
    name.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 设置参数（单行省略，不挂 tooltip）。
   *
   * @param text 参数（等宽显示）
   * @return this
   */
  public FStatusRow argument(String text) {
    // Label 即使 wrapText=false 仍会渲染显式换行；仅摘要折行，原始详情不改。
    String value = text == null ? "" : text;
    argument.setText(value.replaceAll("(?:\\R|\\t)+", " "));
    boolean visible = !value.isBlank();
    argument.setVisible(visible);
    argument.setManaged(visible);
    return this;
  }

  /**
   * 设置行尾次级文本（命令原文，单行省略，不挂 tooltip）；空串表示不显示。
   *
   * @param text 次级文本
   * @return this
   */
  public FStatusRow hint(String text) {
    String value = text == null ? "" : text;
    hint.setText(value.replaceAll("(?:\\R|\\t)+", " "));
    boolean visible = !value.isBlank();
    hint.setVisible(visible);
    hint.setManaged(visible);
    separator.setVisible(visible);
    separator.setManaged(visible);
    return this;
  }

  /**
   * 设置状态与状态文字。
   *
   * @param value 状态
   * @param text  状态文字
   * @return this
   */
  public FStatusRow status(Status value, String text) {
    setStatus(value);
    state.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 设置状态（状态文字默认用枚举名的小写形式）。
   *
   * @param value 状态
   * @return this
   */
  public FStatusRow status(Status value) {
    setStatus(value);
    state.setText(value == null ? "" : value.name().toLowerCase(java.util.Locale.ROOT));
    return this;
  }

  /**
   * 设置状态。
   *
   * @param value 状态
   */
  public void setStatus(Status value) {
    status = value == null ? Status.IDLE : value;
    for (Status candidate : Status.values()) {
      dot.getStyleClass().remove("f-status-row-dot-" + candidate.suffix());
      state.getStyleClass().remove("f-status-row-state-" + candidate.suffix());
    }
    dot.getStyleClass().add("f-status-row-dot-" + status.suffix());
    state.getStyleClass().add("f-status-row-state-" + status.suffix());
  }

  /**
   * 当前状态。
   *
   * @return 状态
   */
  public Status status() {
    return status;
  }

  /**
   * 设置耗时（空表示隐藏）。
   *
   * @param text 耗时
   * @return this
   */
  public FStatusRow duration(String text) {
    duration.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    duration.setVisible(visible);
    duration.setManaged(visible);
    return this;
  }

  /**
   * 当前耗时。
   *
   * @return 耗时
   */
  public String duration() {
    return duration.getText();
  }

  /**
   * 设置详情节点（设置后自动变为可展开）。
   *
   * @param node 详情节点
   * @return this
   */
  public FStatusRow detail(Node node) {
    detail.getChildren().setAll(node == null ? new Node[0] : new Node[] {node});
    setExpandable(node != null);
    return this;
  }

  /**
   * 设置详情文本（等宽，横向、纵向都可滚动）。
   *
   * <p>详情常常是几十行命令输出：高度封顶在 {@value #DETAIL_MAX_HEIGHT} 像素，超出的部分靠纵向滚动条
   * 翻页。**不能**只给横向条（{@code horizontalOnly()}）：纵向条被策略置为 {@code NEVER} 时，
   * JavaFX 的 {@code ScrollPaneSkin} 会在每次布局把内容按回顶部（{@code viewContent.setLayoutY(0)}），
   * 滚轮滚了又被拉回，而事件已经被它消费，外层会话列也收不到——表现就是「详情滚不动」。</p>
   *
   * @param text 文本
   * @return this
   */
  public FStatusRow detail(String text) {
    Label label = new Label(text == null ? "" : text);
    label.getStyleClass().add("f-status-detail-text");
    label.setWrapText(false);
    label.setMaxWidth(Region.USE_PREF_SIZE);
    // 包一层 StackPane：会话选区的高亮画布要贴在文字下方，
    // 滚动容器自带的凹陷底色不能盖住它。
    StackPane host = new StackPane(label);
    host.getStyleClass().add("f-status-detail-content");
    host.setAlignment(Pos.TOP_LEFT);
    host.setMaxWidth(Region.USE_PREF_SIZE);
    FScrollPane scroll = FScrollPane.of(host).bothDirections().fitToWidth(false);
    scroll.setMaxHeight(DETAIL_MAX_HEIGHT);
    return detail(scroll);
  }

  /**
   * 精简为「展开箭头 + 名称 + 参数」：隐藏图标、状态点、状态文字与耗时。
   *
   * @return this
   */
  public FStatusRow compact() {
    line.getChildren().removeAll(iconSlot, dot, state, duration);
    return this;
  }

  /**
   * 是否预留箭头槽位：没有详情的行也保留等宽空白槽，让名称标签与可展开行对齐。
   *
   * <p>只保留槽位、不显示箭头：没有详情的行点击也不会展开，给一个不可用的箭头会误导用户。</p>
   *
   * @param reserve true 表示预留 14px 空白槽
   * @return this
   */
  public FStatusRow arrowSlot(boolean reserve) {
    arrowSlotReserved = reserve;
    syncArrowSlot();
    return this;
  }

  /**
   * 在行尾追加一个节点（例如 subagent 运行中的 loader）。
   *
   * @param node 节点，可为 null
   * @return this
   */
  public FStatusRow trailing(Node node) {
    if (node != null) {
      line.getChildren().add(node);
    }
    return this;
  }

  /**
   * 注册展开状态回调。
   *
   * @param listener 回调
   * @return this
   */
  public FStatusRow onExpanded(Consumer<Boolean> listener) {
    onExpanded = listener == null ? value -> {
    } : listener;
    return this;
  }

  /**
   * 是否可展开。
   *
   * @return true 表示可展开
   */
  public boolean isExpandable() {
    return expandable;
  }

  /** 同步箭头槽的显隐：可展开或显式预留时占位，只有可展开才画出箭头。 */
  private void syncArrowSlot() {
    boolean showSlot = expandable || arrowSlotReserved;
    twist.setVisible(showSlot);
    twist.setManaged(showSlot);
    arrow.setVisible(expandable);
  }

  /**
   * 设置可否展开（没有详情时通常为 false）。
   *
   * @param value true 表示可展开
   */
  public void setExpandable(boolean value) {
    expandable = value;
    line.getStyleClass().remove("f-status-line-expandable");
    if (value) {
      line.getStyleClass().add("f-status-line-expandable");
    }
    syncArrowSlot();
    line.setFocusTraversable(value);
    // 构造时 expandable 恒为 false，按下态必须在这里补装，否则永远不会生效。
    if (value && !pressInstalled) {
      FRows.install(line);
      pressInstalled = true;
    }
    if (!value) {
      setExpanded(false);
    }
  }

  /**
   * 是否已展开。
   *
   * @return true 表示展开
   */
  public boolean isExpanded() {
    return expanded;
  }

  /**
   * 设置展开。
   *
   * @param value true 表示展开
   */
  public void setExpanded(boolean value) {
    if (!expandable && value) {
      return;
    }
    boolean changed = expanded != value;
    expanded = value;
    pseudoClassStateChanged(EXPANDED, value);
    detail.setVisible(value);
    detail.setManaged(value);
    arrow.setRotate(value ? 90 : 0);
    if (changed) {
      onExpanded.accept(value);
    }
    twist.pseudoClassStateChanged(EXPANDED, value);
  }

  /**
   * 取整行节点（调用方要右键菜单时用）。
   *
   * @return 行
   */
  public HBox line() {
    return line;
  }

  /**
   * 开关行内文字流光（运行中的任务）。
   *
   * @param value true 表示该行正在执行
   * @return this
   */
  public FStatusRow shimmer(boolean value) {
    textShimmer.setActive(value);
    return this;
  }

  /**
   * 开关呼吸脉冲（排队 / 等待审批）。
   *
   * @param value true 表示该行在等待
   * @return this
   */
  public FStatusRow pulse(boolean value) {
    pulse.setActive(value);
    return this;
  }

  /**
   * 文字流光是否在跑（验收用）。
   *
   * @return true 表示正在播放
   */
  public boolean isShimmering() {
    return textShimmer.isRunning();
  }

  /**
   * 呼吸是否在跑（验收用）。
   *
   * @return true 表示正在播放
   */
  public boolean isPulsing() {
    return pulse.isRunning();
  }

  /**
   * 取详情容器。
   *
   * @return 容器
   */
  public VBox detailContainer() {
    return detail;
  }
}
