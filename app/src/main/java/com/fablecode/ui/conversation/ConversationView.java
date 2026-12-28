package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPopover;
import com.fablecode.ui.components.FErrorBlock;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.components.FMessage;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.layout.FFlex;
import com.fableui.ui.components.FSystemNote;
import com.fableui.ui.components.FTextShimmer;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.conversation.markdown.MarkdownBlock;
import com.fablecode.ui.conversation.markdown.MarkdownStreamParser;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SkinBase;
import javafx.scene.control.skin.ScrollPaneSkin;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineCap;
import javafx.util.Duration;

/**
 * 会话正文：可滚动的消息列 + 空态（原型 {@code .chat-scroll} / {@code .thread} / {@code .empty}）。
 *
 * <p>
 * 只认 {@link ConversationItem} 展示模型，不认协议：条目怎么来的由调用方决定。
 * 消息列限宽 840 居中，与输入器同轴（原型 §6.1）。消息内的工具活动、请求活动行，
 * 应用层错误块，以及行内审批与审批结果都在这里落地。
 * </p>
 */
public final class ConversationView extends StackPane {

  /** 快照里保存的完整时间格式。 */
  private static final DateTimeFormatter STORED_MESSAGE_TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  /** 当年非当天：省略年份。 */
  private static final DateTimeFormatter SAME_YEAR_MESSAGE_TIME =
      DateTimeFormatter.ofPattern("MM-dd HH:mm");

  /** 当天：只显示时分。 */
  private static final DateTimeFormatter TODAY_MESSAGE_TIME =
      DateTimeFormatter.ofPattern("HH:mm");

  /** Jump to latest 按钮直径（逻辑像素）。 */
  static final double JUMP_BUTTON_SIZE = 36;

  /** Jump to latest 箭头边长。 */
  static final double JUMP_ICON_SIZE = 16;

  /** 当前 Agent 显示名（来自配置）；空白时消息身份行回退到角色标签。 */
  private String agentName = "";

  /** 用户消息身份行显示名（昵称 / 别名）；空白时回退到 You。 */
  private String userAlias = "";

  /** 消息列，保留 VBox 的 CSS、选区宿主与短会话布局。 */
  private final VBox thread = new VBox() {
    @Override
    protected void layoutChildren() {
      if (virtualSkin == null) {
        super.layoutChildren();
      }
    }
  };

  /** 普通模式居中消息列，窗口化模式由视口摆放。 */
  private final StackPane holder = new StackPane(thread) {
    @Override
    protected void layoutChildren() {
      if (virtualSkin == null) {
        super.layoutChildren();
      }
    }
  };

  /** 当前窗口化皮肤，空态和小会话使用 JavaFX 原生皮肤。 */
  private VirtualSkin virtualSkin;

  /** 请求级临时状态，不计入历史或未读消息。 */
  private final Label activityLabel = new Label();

  /** 与正文同轴的活动行，始终排在消息之后。 */
  private final FFlex activityRow = FFlex.row().align(FFlex.Align.CENTER);

  /**
   * 渐进渲染期间活动行的宿主浮层：消息列冻结时把它压在视口底部，
   * 宽度与消息列一致（840）并保留同样的左右内边距，看起来仍与正文同轴。
   */
  private final StackPane activityOverlay = new StackPane(activityRow);

  /** 活动文案流光：与工具行同一种扫光，不再用旋转图标表示「在跑」。 */
  private final FTextShimmer activityShimmer = new FTextShimmer(activityLabel);

  /** 当前活动是否需要动效。 */
  private boolean activityAnimated;

  /** 同一个滚动控件为窗口化、短会话和拖选提供公开接口。 */
  private final FScrollPane scroll = new FScrollPane() {
    @Override
    protected void layoutChildren() {
      super.layoutChildren();
      if (virtualSkin == null && scrollTraceOn()) {
        debug("layout after following={0} v={1} content={2}", following, getVvalue(),
            contentHeight());
      }
    }
  };

  /** 错误动作回调（接抽屉 / 重连等）。 */
  private Consumer<ErrorActionKind> onErrorAction = kind -> {
  };

  /** 审批选择回调。 */
  private java.util.function.BiConsumer<ApprovalRequest, ApprovalOption> onApprovalDecision =
      (request, option) -> {
      };

  /** 审批取消回调。 */
  private Consumer<ApprovalRequest> onApprovalCancel = request -> {
  };

  /** 提问提交答案回调。 */
  private java.util.function.BiConsumer<QuestionRequest, Map<String, Object>> onQuestionAnswer =
      (request, content) -> {
      };

  /** 提问取消回调。 */
  private Consumer<QuestionRequest> onQuestionCancel = request -> {
  };

  /** 把选区追加到会话输入框的回调。 */
  private Consumer<String> onAddToChat = text -> {
  };

  /** 引用整条消息到输入框的回调（参数为待引用的纯文本）。 */
  private Consumer<String> onQuoteMessage = text -> {
  };

  /** 再次发送用户消息的回调。 */
  private Consumer<ChatMessage> onResendMessage = message -> {
  };

  /** 整个消息列共用的一套文本选区。 */
  private final FTextSelection selection;

  /** 当前审批块节点（滚动定位用）。 */
  private Node approvalNode;

  /** 当前提问块节点（滚动定位用）。 */
  private Node questionNode;

  /** 当前流式助手消息节点（只重渲染它的正文，不重建整棵会话树）。 */
  private FMessage streamingView;

  /** 当前连续工具组（独立汇总行，不额外显示 Agent 角色标题）。 */
  private ToolGroupView toolSegmentView;

  /** 已定稿工具段消息 → 节点；跨正文的迟到更新要回写原段。 */
  private final java.util.Map<ChatMessage, ToolGroupView> toolGroups =
      new java.util.IdentityHashMap<>();

  /** 当前流式消息已累积的 Markdown 原文。 */
  private final StringBuilder streamingText = new StringBuilder();

  /** 流式增量解析器：只重解析尾部，已完成前缀复用。 */
  private final MarkdownStreamParser streamingParser = new MarkdownStreamParser();

  /** 当前流式消息首片携带的展示时间；定稿后作为可重建模型的 time。 */
  private String streamingTime = "";

  /** 流式消息已渲染的块快照，供增量渲染保留稳定前缀。 */
  private List<MarkdownBlock> streamingBlocks = List.of();

  /** 消息列模型：只保存条目与高度，窗口外的节点会被回收。 */
  private final List<Row> rows = new ArrayList<>();

  /** 当前挂载在消息列的行下标。 */
  private final BitSet materialized = new BitSet();

  /** 是否已把全部行物化（小列表 / 无虚拟化时）。 */
  private boolean allMaterialized;

  /**
   * 选区存在期间保留的已物化行（只增不减）；没有选区时为 null。
   *
   * <p>自动滚动 / 窗口重建时不能回收选区起点或跨度内的行，否则全局字符偏移会失效。
   * 超过 {@link #MAX_SELECTION_PINNED_ROWS} 时放弃，退回窗口内可选。</p>
   *
   * <p>拖选结束（松开鼠标）后仍保留到选区被清除或滚动把集合撑过上限，否则窗口会在
   * 松手后的第一次布局里立刻收缩，把刚选中的跨屏文字连同高亮一起回收。</p>
   */
  private BitSet selectionPinBlock;

  /** 当前列表是否允许窗口化；自定义内容与空态关闭。 */
  private boolean virtualizationEnabled = true;

  /** 正在重建子节点时避免窗口计算重入。 */
  private boolean inWindowUpdate;

  /** 最近一次用户滚轮 / 触控板输入的时间戳（{@link System#nanoTime()}）。 */
  private long userScrollNanos = Long.MIN_VALUE / 2;

  /** 最近一次「往上翻」的时刻；皮肤在布局末尾把 vvalue 夹到底部时用它区分用户意图。 */
  private long wheelUpNanos;

  /** 距最近一次用户滚动多久内的事件仍算用户滚动。 */
  private static final long USER_SCROLL_WINDOW_NANOS = 250_000_000L;

  /** 正在拖动纵向滚动条（含轨道点击）：滚动条输入没有滚轮时间戳，用它识别用户意图。 */
  private boolean scrollbarDragging;

  /**
   * 滚动诊断开关：手工创建 {@code ~/.fablecode/scroll-trace.on} 即把会话滚动轨迹追加到
   * 同目录 {@code scroll-trace.log}；删掉开关文件立即停止。也可用
   * {@code -Dfablecode.scroll.debug=true} 同时输出到控制台。
   *
   * <p>开关无需重启。轨迹记录布局完成后的滚动范围与位置。</p>
   */
  /** 滚动诊断目录（默认 {@code ~/.fablecode}；可用 {@code -Dfablecode.scroll.trace.dir} 覆盖）。 */
  private static java.nio.file.Path scrollTraceDir() {
    String override = System.getProperty("fablecode.scroll.trace.dir");
    if (override != null && !override.isBlank()) {
      return java.nio.file.Path.of(override);
    }
    return java.nio.file.Path.of(System.getProperty("user.home"), ".fablecode");
  }

  /** 滚动诊断开关文件。 */
  private static java.nio.file.Path scrollTraceSwitch() {
    return scrollTraceDir().resolve("scroll-trace.on");
  }

  /** 滚动诊断输出文件（与开关同目录）。 */
  private static java.nio.file.Path scrollTraceLog() {
    return scrollTraceDir().resolve("scroll-trace.log");
  }

  private static final boolean SCROLL_DEBUG = Boolean.getBoolean("fablecode.scroll.debug");

  /** 测试里允许写文件轨迹（默认测试进程不写用户目录，避免污染真实环境）。 */
  private static boolean scrollTraceInTest() {
    return Boolean.getBoolean("fablecode.scroll.trace.test");
  }

  /** 诊断输出写入器；开关关闭时置空，下次调用重新判断。 */
  private static java.io.BufferedWriter scrollTrace;

  private static final java.time.format.DateTimeFormatter SCROLL_TRACE_TIME =
      java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

  /** 是否打开滚动诊断。 */
  private static boolean scrollTraceOn() {
    // 测试进程默认不写用户目录：避免 surefire 跑测试时污染真实环境的 scroll-trace.log。
    // 需要看测试轨迹时用 -Dfablecode.scroll.debug=true 走控制台，
    // 或 -Dfablecode.scroll.trace.test=true 写文件（自检用）。
    if (underTest() && !scrollTraceInTest()) {
      return SCROLL_DEBUG;
    }
    try {
      return SCROLL_DEBUG || java.nio.file.Files.exists(scrollTraceSwitch());
    } catch (RuntimeException ignored) {
      return SCROLL_DEBUG;
    }
  }

  /** 是否跑在 surefire 测试进程里。 */
  private static boolean underTest() {
    return System.getProperty("surefire.test.class.path") != null;
  }

  /** 写一行滚动诊断；开关关闭时什么都不做。 */
  private static void debug(String message, Object... args) {
    if (!scrollTraceOn()) {
      scrollTrace = null;
      return;
    }
    String line;
    try {
      line = java.text.MessageFormat.format(message, args);
    } catch (RuntimeException brokenFormat) {
      line = message;
    }
    if (SCROLL_DEBUG) {
      System.out.println("[scroll] " + line);
    }
    try {
      if (scrollTrace == null) {
        scrollTrace = java.nio.file.Files.newBufferedWriter(scrollTraceLog(),
            java.nio.charset.StandardCharsets.UTF_8,
            java.nio.file.StandardOpenOption.CREATE,
            java.nio.file.StandardOpenOption.APPEND);
      }
      scrollTrace.write(SCROLL_TRACE_TIME.format(java.time.LocalTime.now()) + "  " + line);
      scrollTrace.newLine();
      scrollTrace.flush();
    } catch (java.io.IOException ignored) {
      scrollTrace = null;
    }
  }

  /** 少于该行数时全部物化：小列表保留原有节点语义，长历史才窗口化。 */
  private static final int VIRTUALIZE_MIN_ROWS = 24;

  /** 视口上下各多物化的行数，抵消滚动过程中的测量/吸附抖动。 */
  private static final int WINDOW_OVERSCAN_ROWS = 6;

  /**
   * 拖选自动滚动期间最多保留的物化行数。
   *
   * <p>选区起点必须在场景图里，否则滚出窗口后偏移会失效。拖选期间把已物化行一起钉住，
   * 让窗口随滚动连续扩展；超过这个上限（或窗口不再连续）就退回「窗口内可选」。</p>
   */
  private static final int MAX_SELECTION_PINNED_ROWS = 200;

  /** 历史回放批处理：只累积模型，不逐事件创建节点或滚底。 */
  private boolean historyReplayBatch;

  /** 渐进渲染代次；列表 / 空态被替换时让还在排队的批次失效。 */
  private int renderGeneration;

  /** 渐进渲染期间禁止滚底与内容高度触发的全量布局。 */
  private boolean progressiveRender;

  /** 渐进渲染期间消息列暂时退出布局与显示：追加节点不触发整棵历史布局，也不产生滚动过程。 */
  private boolean threadDetached;

  /** 渐进渲染条目与游标：由动画脉冲逐批推进。 */
  private List<ConversationItem> progressiveItems = List.of();

  /** 下一批起始下标。 */
  private int progressiveIndex;

  /** 全部渲染完成后的回调。 */
  private Runnable progressiveDone;

  /** 逐帧推进渐进渲染的驱动器。 */
  private AnimationTimer progressiveDriver;

  /** 跳到底部按钮（纯图标，用户上滚且内容溢出时显示）。 */
  private final FButton jumpLatest = FButton.iconOnly(
      FIcon.of(LucideIcon.Glyph.ARROW_DOWN, "fx-jump-latest-icon").size(JUMP_ICON_SIZE))
      .boxSize(JUMP_BUTTON_SIZE);

  /**
   * 按钮的投影层：纯装饰，鼠标穿透。
   *
   * <p>
   * 投影不能挂在按钮自己身上——{@code dropshadow(18, offset 6)} 会把 {@code boundsInLocal}
   * 从 28×28 撑到 64×64，而 Region 的命中判定走 bounds，于是图标四周多出一大圈看不见的
   * 可点区域，连带吃掉右侧分隔条的拖拽带。拆成独立节点后命中区回到 28×28。
   * </p>
   */
  private final javafx.scene.layout.Region jumpShadow = new javafx.scene.layout.Region();

  /** 运行态边框转圈：旋转的强调色圆弧，叠在按钮描边上，纯装饰、鼠标穿透。 */
  private final Arc jumpSpinnerArc = new Arc(JUMP_BUTTON_SIZE / 2, JUMP_BUTTON_SIZE / 2,
      JUMP_BUTTON_SIZE / 2 - 1.2, JUMP_BUTTON_SIZE / 2 - 1.2, 90, 96);

  /** 固定 36×36 的装饰容器：圆弧不参与布局重定位，圆心固定在容器中心。 */
  private final StackPane jumpSpinner = new StackPane(jumpSpinnerArc);

  /** 边框转圈动画：直接按圆周推进 Arc 的起始角，避免旋转节点带来的包围盒偏心。 */
  private final Timeline jumpSpinnerSpin = new Timeline();

  /** 是否跟随新内容滚到底部。 */
  private boolean following = true;

  /** 停止跟随后到达的新条目数（流式消息按一条计）。 */
  private int unread;

  /** 当前 Jump to latest 的 tooltip / 无障碍名称，避免滚动时反复重建 Tooltip。 */
  private String jumpLabel = "";

  /** 程序化滚动期间忽略 vvalue 监听，避免把「滚到底」误判成用户上滚。 */
  private boolean programmaticScroll;

  /** 本帧需要置底；由 post-layout 回调消费。 */
  private boolean stickRequested;

  /** 无窗口场景的 runLater 兜底是否已排队。 */
  private boolean stickFallbackScheduled;

  /** 布局结束后的对账回调：测量行高、按当前偏移物化窗口，再消费置底请求。 */
  private final Runnable postLayoutStick = this::afterLayout;

  /** 判定「已到底」的像素容差：滚动条贴底与 vvalue 的亚像素误差不应让按钮误出现。 */
  private static final double BOTTOM_TOLERANCE_PX = 2;

  /** 单个脉冲最多渲染的历史条目数；配合 8ms 时间预算，避免长会话恢复时掉帧。 */
  private static final int HISTORY_BATCH_ITEMS = 128;

  /** 单个脉冲最多创建的行数（消息 + 工具行）；工具多的消息按实际行数计，避免一帧算完整段。 */
  private static final int HISTORY_BATCH_ROWS = 512;

  /**
   * 设置会话选区的键位匹配回调（由应用层按 key_set.json 注入）。
   *
   * @param matcher 键位匹配回调；null 恢复框架默认
   */
  public void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
    selection.keyMatcher(matcher);
  }

  /**
   * 建一个空会话视图。
   */
  public ConversationView() {
    getStyleClass().add("fx-conversation");

    thread.getStyleClass().add("fx-thread");
    // 会话列本身就是可选文本面：行尾留白、段落间隙也应是 I 形光标，
    // 不能落到 VBox 背景又变回箭头；按钮 / 输入框仍保留各自光标。
    thread.setCursor(Cursor.TEXT);
    thread.setFillWidth(true);
    thread.setAlignment(Pos.TOP_LEFT);
    selection = FTextSelection.install(thread)
        .autoScroll(scroll)
        .copyLabel(I18n.get(I18nKeys.CONVERSATION_SELECTION_COPY))
        .addToChatLabel(I18n.get(I18nKeys.CONVERSATION_SELECTION_ADD_TO_CHAT))
        .onAddToChat(text -> onAddToChat.accept(text));
    activityRow.getStyleClass().add("fx-conversation-activity");
    // 活动行是请求级临时状态，不属于可复制的会话内容。
    activityRow.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    activityLabel.getStyleClass().addAll("f-type-label", "fx-conversation-activity-text");
    activityLabel.setWrapText(false);
    activityLabel.setEllipsisString("…");
    FFlex.setGrow(activityLabel, 1);
    activityLabel.setMaxWidth(Double.MAX_VALUE);
    activityRow.getChildren().add(activityLabel);
    activityRow.setVisible(false);
    // 默认就参与布局：首次挂进消息列即建立固定槽位，避免运行结束后才回缩。
    activityRow.setManaged(true);
    // 冻结期间活动行挂在宿主浮层：与消息列同宽同内边距，仍落在正文左缘。
    activityOverlay.getStyleClass().add("fx-conversation-activity-overlay");
    activityOverlay.setAlignment(Pos.CENTER_LEFT);
    activityOverlay.setPickOnBounds(false);
    // 活动行本身也会被空态/历史重建摘下，不能只监听外层视图。
    activityRow.parentProperty().addListener((obs, oldParent, newParent) -> updateActivityAnimation());
    activityRow.sceneProperty().addListener((obs, oldScene, newScene) -> updateActivityAnimation());
    sceneProperty().addListener((obs, oldScene, newScene) -> updateActivityAnimation());
    // 滚动置底放在本帧布局结束之后：拿到最终内容高度，又不需要自己重跑 CSS / 布局。
    sceneProperty().addListener((obs, oldScene, newScene) -> {
      if (oldScene != null) {
        oldScene.removePostLayoutPulseListener(postLayoutStick);
      }
      if (newScene != null) {
        newScene.addPostLayoutPulseListener(postLayoutStick);
      }
    });
    visibleProperty().addListener((obs, oldValue, newValue) -> updateActivityAnimation());

    holder.setAlignment(Pos.TOP_CENTER);
    scroll.setContent(holder);
    scroll.getStyleClass().add("fx-conversation-scroll");
    // 滚动容器宽度必须只跟会话页走：VirtualSkin 的最小/首选宽度会停在首次布局宽度，
    // 左右栏恢复展开把中央区压窄后，滚动条会被顶到裁剪区外（看起来像"滚动条没了"）。
    setMinWidth(0);
    scroll.setMinWidth(0);
    scroll.setFitToWidth(true);

    jumpLatest.getStyleClass().add("fx-jump-latest");
    // 投影交给独立装饰层：按钮自己保留 36×36 的命中区。
    jumpShadow.getStyleClass().add("fx-jump-latest-shadow");
    jumpShadow.setMouseTransparent(true);
    jumpShadow.setMinSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    jumpShadow.setPrefSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    jumpShadow.setMaxSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    jumpSpinner.getStyleClass().add("fx-jump-latest-spinner");
    jumpSpinner.setMouseTransparent(true);
    jumpSpinner.setFocusTraversable(false);
    jumpSpinner.setMinSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    jumpSpinner.setPrefSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    jumpSpinner.setMaxSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    jumpSpinner.setVisible(false);
    jumpSpinner.setManaged(false);
    jumpSpinnerArc.getStyleClass().add("fx-jump-latest-spinner-arc");
    jumpSpinnerArc.setFill(javafx.scene.paint.Color.TRANSPARENT);
    jumpSpinnerArc.setStrokeLineCap(StrokeLineCap.ROUND);
    // Arc 的 layoutBounds 只包住 96° 弧段自身：交给 StackPane 布局会被按弧段包围盒居中，
    // 把圆心搬离按钮中心；设为 unmanaged 保持坐标原点与圆心 (18,18) 不偏移。
    jumpSpinnerArc.setManaged(false);
    jumpSpinnerArc.setLayoutX(0);
    jumpSpinnerArc.setLayoutY(0);
    jumpSpinnerSpin.getKeyFrames().setAll(
        new KeyFrame(Duration.ZERO,
            new KeyValue(jumpSpinnerArc.startAngleProperty(), 90, Interpolator.LINEAR)),
        new KeyFrame(Duration.millis(1100),
            new KeyValue(jumpSpinnerArc.startAngleProperty(), -270, Interpolator.LINEAR)));
    jumpSpinnerSpin.setCycleCount(Animation.INDEFINITE);
    setJumpVisible(false);
    jumpLatest.setOnAction(event -> scrollToLatest());

    getChildren().addAll(scroll, jumpShadow, jumpLatest, jumpSpinner);
    StackPane.setAlignment(scroll, Pos.CENTER);
    // 图标按钮停在滚动条一侧，避开消息列文字区域。
    StackPane.setAlignment(jumpLatest, Pos.BOTTOM_RIGHT);
    StackPane.setMargin(jumpLatest, new javafx.geometry.Insets(0, 16, 14, 0));
    // 投影层与按钮同位置、同尺寸，只负责画阴影。
    StackPane.setAlignment(jumpShadow, Pos.BOTTOM_RIGHT);
    StackPane.setMargin(jumpShadow, new javafx.geometry.Insets(0, 16, 14, 0));
    // 运行态描边转圈叠在按钮上沿边框旋转，鼠标穿透不抢点击。
    StackPane.setAlignment(jumpSpinner, Pos.BOTTOM_RIGHT);
    StackPane.setMargin(jumpSpinner, new javafx.geometry.Insets(0, 16, 14, 0));

    // 滚轮 / 触控板属于用户输入：记下时间戳与方向，供 vvalue 监听区分「用户滚动」与
    // 「皮肤在布局中按比例修正 vvalue」，也用于识别「皮肤把 vvalue 夹到底部」的假回底。
    scroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, event -> {
      if (virtualSkin != null) {
        return;
      }
      long now = System.nanoTime();
      userScrollNanos = now;
      if (event.getDeltaY() > 0) {
        wheelUpNanos = now;
        // 上滚是明确的用户意图：立刻退出跟底，避免本帧的置底兜底把这一格吞掉。
        if (overflowing()) {
          setFollowing(false);
        }
      } else if (event.getDeltaY() < 0) {
        wheelUpNanos = 0;
      }
    });
    // 滚动条拖动 / 轨道点击没有滚轮时间戳：按下纵向滚动条期间都算用户输入，
    // 松开即结束。皮肤因内容变高做的比例修正不经过这里，不会被误判成用户滚动。
    scroll.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, event -> {
      if (isOnVerticalScrollBar(event.getTarget())) {
        scrollbarDragging = true;
      }
    });
    scroll.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED,
        event -> scrollbarDragging = false);
    // 键盘翻页同样是用户输入：记录时间戳与方向，供 vvalue 监听识别意图。
    scroll.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
      if (virtualSkin != null) {
        return;
      }
      long now = System.nanoTime();
      switch (event.getCode()) {
        case UP, PAGE_UP, HOME -> {
          userScrollNanos = now;
          wheelUpNanos = now;
          if (overflowing()) {
            setFollowing(false);
          }
        }
        case DOWN, PAGE_DOWN, END -> userScrollNanos = now;
        default -> {
        }
      }
    });
    scroll.vvalueProperty().addListener((obs, oldValue, value) -> {
      if (virtualSkin != null) {
        if (!programmaticScroll) {
          virtualSkin.acceptValue(value.doubleValue(), isUserInput());
        }
        return;
      }
      onScroll(value.doubleValue());
      // 跟底自愈：内容刚变高时皮肤按像素保持位置，会把 vvalue 从底部拉回一点（长会话里
      // 就是几个像素，滚动条永远差一点贴不到底）。这里在皮肤改写之后立刻补回，写入本身
      // 是程序化的，不会再被当成用户意图；vvalue 已经是 vmax 时不会触发第二次。
      if (following && !programmaticScroll && !isUserInput() && overflowing()
          && value.doubleValue() < scroll.getVmax() - 1e-9) {
        snapToBottomNow();
      }
    });
    holder.layoutBoundsProperty().addListener((obs, oldValue, value) -> {
      debug("holder height {0} -> {1} following={2}", oldValue.getHeight(), value.getHeight(), following);
      if (virtualSkin == null && !progressiveRender && following && oldValue.getHeight() != value.getHeight()) {
        scrollToBottom();
        // 内容刚变高时皮肤按像素保持位置，会把 vvalue 从 1 拉回一点（长会话里就是几个像素）。
        // 跟底状态立即补回底部，否则滚动条永远差一点贴不到底。
        if (overflowing()) {
          snapToBottomNow();
        }
      }
    });
    scroll.viewportBoundsProperty().addListener((obs, oldValue, value) -> {
      if (virtualSkin == null && !overflowing()) {
        setFollowing(true);
      }
    });
    // 宿主在虚拟模式下不参与父级自动布局，消息内部变高时显式通知视口。
    thread.needsLayoutProperty().addListener((obs, oldValue, needed) -> {
      if (needed && virtualSkin != null && !virtualSkin.layingOut) {
        scroll.requestLayout();
      }
    });
  }

  /**
   * 设置请求级活动短语；空串收起，不写入消息历史。
   *
   * @param text 已通过 i18n 渲染的短语
   * @param animated 是否旋转（活动行可见时为 true）
   */
  public void setActivity(String text, boolean animated) {
    String value = text == null ? "" : text;
    // 只有文案变化触发跟底；单独切换动画开关不算新内容。
    boolean changed = !value.equals(activityLabel.getText());
    activityLabel.setText(value);
    activityRow.setAccessibleText(value);
    boolean visible = !value.isBlank();
    activityRow.setVisible(visible);
    // 活动行始终参与布局，结束只隐藏文字：槽位保留 20px，消息列高度不随会话结束回缩。
    activityRow.setManaged(true);
    activityAnimated = animated;
    // 恢复一开始就冻结消息列（historyReplayBatch），活动行不能再挂到尚未重建的消息列顶部，
    // 否则 Connecting 会出现在会话区左上角；统一走视口底部浮层。
    boolean frozen = threadDetached || historyReplayBatch;
    if (!value.isBlank()) {
      if (frozen) {
        // 渐进渲染期间消息列冻结：活动行留在视口浮层，不能走 leaveEmptyState（会解冻布局）。
        if (activityRow.getParent() != activityOverlay) {
          activityOverlay.getChildren().setAll(activityRow);
        }
        showActivityOverlay();
      } else {
        leaveEmptyState();
        if (!thread.getChildren().contains(activityRow)) {
          thread.getChildren().add(activityRow);
        }
      }
    } else {
      // 结束只收内容、不摘槽位：先把活动行从浮层搬回消息列，再隐藏浮层。
      if (activityRow.getParent() == activityOverlay) {
        activityOverlay.getChildren().remove(activityRow);
      }
      getChildren().remove(activityOverlay);
      ensureActivityRow();
    }
    updateActivityAnimation();
    // 隐藏不产生新内容，不得触发跟底：否则贴底会话会因一次多余滚动再次位移。
    if (changed && visible && following) {
      contentArrived(false);
    }
  }

  /** 根据可见性停表，避免已关闭会话的动画继续运行。 */
  private void updateActivityAnimation() {
    // 冻结期间活动行的父节点是宿主浮层，不是消息列；两种挂载都算已显示。
    boolean mounted = activityRow.getParent() == thread
        || activityRow.getParent() == activityOverlay;
    activityShimmer.setActive(activityAnimated && activityRow.isVisible() && mounted
        && activityRow.getScene() != null && isVisible());
    updateJumpSpinner();
  }

  /** 当前活动扫光是否运行（只读，供同包生命周期回归验证）。 */
  boolean isActivityAnimating() {
    return activityShimmer.isRunning();
  }

  /** 运行态边框转圈是否真正在播放（只读，供同包回归验证）。 */
  boolean isJumpSpinnerAnimating() {
    return jumpSpinnerSpin.getStatus() == Animation.Status.RUNNING;
  }

  /** 按「运行中 + 按钮可见 + 已挂场景」启停边框转圈；停止时回正，避免下次从半圈起转。 */
  private void updateJumpSpinner() {
    boolean active = activityAnimated && jumpLatest.isVisible();
    if (jumpSpinner.isVisible() != active) {
      jumpSpinner.setVisible(active);
      jumpSpinner.setManaged(active);
    }
    boolean shouldRun = active && jumpSpinner.getScene() != null && isVisible();
    if (shouldRun) {
      if (jumpSpinnerSpin.getStatus() != Animation.Status.RUNNING) {
        jumpSpinnerSpin.play();
      }
    } else {
      if (jumpSpinnerSpin.getStatus() == Animation.Status.RUNNING) {
        jumpSpinnerSpin.stop();
      }
      jumpSpinnerArc.setStartAngle(90);
    }
  }

  /** 追加真实消息，临时活动行始终在最末尾。 */
  private void appendThread(Node node) {
    int index = thread.getChildren().indexOf(activityRow);
    thread.getChildren().add(index < 0 ? thread.getChildren().size() : index, node);
  }

  /**
   * 渐进渲染期间冻结消息列：节点仍挂在场景里，让每批新增节点随普通 CSS 脉冲
   * 分摊计算；同时退出布局与显示，滚动条与视口在批次之间保持不动。
   *
   * <p>不整棵摘离场景，是因为样式继承来自真实窗口；活动行暂时作为宿主浮层保留，
   * 避免渲染期间看起来像卡死。</p>
   */
  private void detachThread() {
    if (threadDetached) {
      return;
    }
    thread.getChildren().remove(activityRow);
    thread.setManaged(false);
    thread.setVisible(false);
    // 仅运行中的活动行需要浮层；结束后的空槽位留在消息列，回放结束再补回末尾。
    if (activityRow.isManaged() && activityRow.isVisible()) {
      activityOverlay.getChildren().setAll(activityRow);
      showActivityOverlay();
    } else {
      activityOverlay.getChildren().remove(activityRow);
      getChildren().remove(activityOverlay);
    }
    threadDetached = true;
  }

  /**
   * 冻结期间把活动行压在视口底部：不进入滚动内容，因此不会产生滚动条或滚动过程。
   */
  private void showActivityOverlay() {
    if (getChildren().contains(activityOverlay)) {
      return;
    }
    getChildren().add(activityOverlay);
    StackPane.setAlignment(activityOverlay, Pos.BOTTOM_CENTER);
    StackPane.setMargin(activityOverlay, new Insets(0, 0, 16, 0));
  }

  /** 恢复消息列：回到宿主并重新参与布局；活动行先退出宿主浮层。 */
  private void attachThread() {
    getChildren().remove(activityOverlay);
    // 活动行若还挂在浮层里，必须放回消息列末尾，否则解冻后它留在已摘下的浮层中不再显示。
    if (activityRow.getParent() == activityOverlay) {
      activityOverlay.getChildren().remove(activityRow);
    }
    if (thread.getParent() != holder) {
      holder.getChildren().setAll(thread);
    }
    thread.setManaged(true);
    thread.setVisible(true);
    threadDetached = false;
    // 隐藏但 managed 的活动行也要回到消息列：结束后的会话同样保留固定槽位。
    ensureActivityRow();
  }

  /** 渐进渲染期间是否已冻结消息列（同包生命周期回归验证用）。 */
  boolean isThreadFrozen() {
    return threadDetached;
  }

  /** 当前是否处于自动跟底（同包滚动回归验证用）。 */
  boolean isFollowingBottom() {
    return following;
  }

  /**
   * 用户滚动后重新判断是否继续跟底。
   */
  private void onScroll(double value) {
    if (programmaticScroll) {
      return;
    }
    if (!isUserInput()) {
      // 皮肤在内容变高后按旧像素比例改写 vvalue（发生在 holder resize 的独立布局趟，
      // 不在 layoutChildren 的 programmatic 守卫内），以及程序化跳转：都不是用户意图，
      // 不能据此清除跟底或重写锚点——这正是流式输出时滚动条偶尔不再贴底的根源。
      debug("onScroll ignored: not user input v={0}", value);
      return;
    }
    boolean bottom = atBottom();
    debug("onScroll user bottom={0} wheelUp={1} v={2}", bottom, recentWheelUp(), value);
    setFollowing(bottom && !recentWheelUp());
  }

  /** 本次 vvalue 变化是否来自真实用户输入（滚轮 / 滚动条 / 拖选 / 键盘）。 */
  private boolean isUserInput() {
    return isUserScrolling() || scrollbarDragging || selection.isDragging();
  }

  /** 事件目标是否落在纵向滚动条上（含滑块与轨道）。 */
  private boolean isOnVerticalScrollBar(Object target) {
    for (Node node = target instanceof Node candidate ? candidate : null;
         node != null && node != scroll; node = node.getParent()) {
      if (node instanceof ScrollBar bar) {
        return bar.getParent() == scroll && bar.getOrientation() == Orientation.VERTICAL;
      }
    }
    return false;
  }

  /** 是否处于滚轮 / 触控板手势的时间窗内（拖动滚动条不算）。 */
  private boolean isUserScrolling() {
    return System.nanoTime() - userScrollNanos < USER_SCROLL_WINDOW_NANOS;
  }

  /** 刚刚（一个滚轮时间窗内）是否在往上翻。 */
  private boolean recentWheelUp() {
    return System.nanoTime() - wheelUpNanos < USER_SCROLL_WINDOW_NANOS;
  }

  /**
   * 是否已经滚到底部（内容没溢出时永远算到底）。
   *
   * @return true 表示在底部
   */
  private boolean atBottom() {
    if (!overflowing()) {
      return true;
    }
    double viewport = scroll.getViewportBounds().getHeight();
    double content = scroll.getContent().getBoundsInLocal().getHeight();
    double scrollable = Math.max(1, content - viewport);
    // 按像素距离而不是 vvalue 比例判断：长会话里 0.001 可能对应十几像素，
    // 滚动条已经贴底却仍被判成「离底」，按钮就会误出现。
    return (1 - scroll.getVvalue()) * scrollable <= BOTTOM_TOLERANCE_PX;
  }

  /**
   * 内容是否高过视口。
   *
   * @return 需要滚动时为 true
   */
  private boolean overflowing() {
    double viewport = scroll.getViewportBounds().getHeight();
    double content = scroll.getContent() == null
        ? 0 : scroll.getContent().getBoundsInLocal().getHeight();
    // 视口还没布局（高度 0）时不能算溢出：否则会提前写 vvalue，
    // 让内部滚动条在真正溢出时把位置归零。
    return viewport > 0 && content > viewport + 1;
  }

  /**
   * 切换跟底状态；回到跟底时清空未读。
   *
   * @param value true 表示跟底
   */
  private void setFollowing(boolean value) {
    boolean changed = following != value;
    following = value;
    if (value) {
      unread = 0;
    }
    if (changed || value) {
      updateJump();
    }
  }

  /**
   * 新内容到达：跟底时滚到底；用户上滚时只累计未读，不抢滚动位置。
   *
   * @param count 是否算一条未读（流式消息只在开始时算一次）
   */
  private void contentArrived(boolean count) {
    if (following || !overflowing()) {
      setFollowing(true);
      scrollToBottom();
      return;
    }
    if (count) {
      unread++;
      updateJump();
    }
  }

  /**
   * 同步定位到底部：消息列恢复布局时直接布局并置底，首帧就显示最新内容，
   * 不出现先闪顶部再滚到底的过程。
   */
  private void stickToBottomNow() {
    programmaticScroll = true;
    try {
      scroll.applyCss();
      scroll.layout();
      scroll.setVvalue(scroll.getVmax());
    } catch (RuntimeException ignored) {
      // 内容尚未布局时 setVvalue 不应中断调用方
    } finally {
      programmaticScroll = false;
    }
    // 置底后把窗口补到末尾（渐进渲染收尾时旧窗口可能还停在顶部）。
    refreshWindow(false);
    unread = 0;
    updateJump();
  }

  /**
   * 立刻把滚动位置写到最底（不申请布局、不等下一帧）。
   *
   * <p>只用来处理「皮肤自己把 vvalue 从底部拉走几个像素」这一种情况：跟底状态下内容刚变高，
   * 皮肤为了保持像素位置会把 vvalue 从 1 改小，滚动条因此永远差一点贴不到底。写入走程序化
   * 标记，不会被当成用户上翻。</p>
   */
  private void snapToBottomNow() {
    programmaticScroll = true;
    try {
      scroll.setVvalue(scroll.getVmax());
      following = true;
      stickRequested = false;
    } catch (RuntimeException ignored) {
      // 内容尚未布局或窗口已关闭时忽略。
    } finally {
      programmaticScroll = false;
    }
  }

  /**
   * 程序化滚到底部：只登记「本帧需要置底」，真正的 vvalue 写入放在布局之后，
   * 不强制 applyCss / layout。
   */
  private void scrollToBottom() {
    // 分批渲染历史时每批都会改变内容高度；统一等全部条目挂完后再滚一次底。
    if (progressiveRender) {
      return;
    }
    following = true;
    unread = 0;
    stickRequested = true;
    updateJump();
    if (virtualSkin != null) {
      scroll.requestLayout();
      return;
    }
    if (getScene() != null && getScene().getWindow() != null) {
      // 生产路径由 post-layout 回调在本帧布局结束后置底。
      return;
    }
    // 离屏 / 无窗口场景（测试）没有脉冲：补一次 runLater 兜底。
    if (!stickFallbackScheduled) {
      stickFallbackScheduled = true;
      Platform.runLater(() -> {
        stickFallbackScheduled = false;
        applyStick();
      });
    }
  }

  /**
   * 在本帧布局完成后置底（Scene post-layout 回调）。
   */
  private void applyStick() {
    if (!stickRequested) {
      return;
    }
    stickRequested = false;
    if (virtualSkin != null) {
      scroll.requestLayout();
      return;
    }
    if (!following || progressiveRender) {
      debug("applyStick skipped following={0} progressive={1}", following, progressiveRender);
      return;
    }
    programmaticScroll = true;
    try {
      debug("applyStick before v={0} content={1}", scroll.getVvalue(),
          scroll.getContent().getBoundsInLocal().getHeight());
      scroll.setVvalue(scroll.getVmax());
      debug("applyStick after v={0}", scroll.getVvalue());
    } catch (RuntimeException ignored) {
      // 内容尚未布局或窗口关闭时忽略。
    } finally {
      programmaticScroll = false;
    }
    unread = 0;
    updateJump();
    // 从历史中段点「回到最新」时，窗口还停在旧位置；置底后立即补物化末尾。
    if (following) {
      refreshWindow(false);
    }
  }

  /**
   * 回到最新内容并恢复自动跟底（Jump to latest）。
   */
  public void scrollToLatest() {
    if (virtualSkin != null) {
      virtualSkin.resetInput();
    }
    following = true;
    unread = 0;
    scrollToBottom();
    updateJump();
  }

  /**
   * 同时切换按钮与投影层的可见性，避免两者错位（阴影留在原地、按钮已消失）。
   *
   * @param visible true 表示显示
   */
  private void setJumpVisible(boolean visible) {
    if (jumpLatest.isVisible() != visible || jumpLatest.isManaged() != visible) {
      jumpLatest.setVisible(visible);
      jumpLatest.setManaged(visible);
      jumpShadow.setVisible(visible);
      jumpShadow.setManaged(visible);
    }
    updateJumpSpinner();
  }

  /**
   * 刷新「Jump to latest」按钮的可见性与未读数。
   */
  private void updateJump() {
    // 位置已经到底但标记仍为 false（布局 / 程序化滚动修正过 vvalue，监听被抑制）：
    // 直接恢复跟底，避免滚动条贴底按钮却一直挂着。
    if (virtualSkin == null && !following && !recentWheelUp() && atBottom()) {
      following = true;
      unread = 0;
    }
    boolean visible = !following && overflowing() && !atBottom();
    setJumpVisible(visible);
    String text = unread > 0
        ? I18n.get(I18nKeys.CONVERSATION_JUMP_LATEST_COUNT, unread)
        : I18n.get(I18nKeys.CONVERSATION_JUMP_LATEST);
    // 纯图标：文字只作为 tooltip / 无障碍名称，不再占用按钮宽度。
    if (!text.equals(jumpLabel)) {
      jumpLabel = text;
      jumpLatest.tooltip(text);
    }
  }

  /**
   * 预览场景专用：展示「上滚后」的状态（不参与生产滚动逻辑）。
   *
   * @param unread 未读条数
   */
  public void previewJump(int unread) {
    following = false;
    this.unread = Math.max(1, unread);
    updateJump();
    setJumpVisible(true);
    // 等消息列完成首次布局后滚到中段，按真实滚动路径显示按钮（长会话才会溢出）。
    Platform.runLater(() -> {
      following = false;
      this.unread = Math.max(1, unread);
      try {
        scroll.setVvalue(0.35);
      } catch (RuntimeException ignored) {
        // 预览窗口已关闭时忽略。
      }
      updateJump();
    });
  }

  /**
   * 换成空态（原型 {@code .empty}）：消息列让位给空态块。
   *
   * @param empty 空态节点
   */
  public void showEmpty(Node empty) {
    cancelProgressive();
    renderGeneration++;
    historyReplayBatch = false;
    progressiveRender = false;
    resetStreaming();
    toolGroups.clear();
    rows.clear();
    materialized.clear();
    allMaterialized = false;
    virtualizationEnabled = false;
    // 空态终止旧请求的临时展示，不能让摘下的扫光在后台继续运行或重建时复活。
    activityAnimated = false;
    activityLabel.setText("");
    activityRow.setAccessibleText("");
    activityRow.setVisible(false);
    // 空态整体占据消息列，活动行不参与布局；但保持 managed，退出空态可直接补回槽位。
    activityRow.setManaged(true);
    activityShimmer.setActive(false);
    approvalNode = null;
    questionNode = null;
    showingEmpty = true;
    updateScrollSkin();
    // 原型 .empty 是 flex:1 + justify-content:center：空态要把消息区撑满再居中，
    // 只塞进 thread 会贴在顶部（滚动态内容高度 = 内容 pref）。
    thread.setAlignment(Pos.CENTER);
    // 让消息列自身也能被拉满：StackPane 只有在子节点 maxHeight 允许时才会把它撑到宿主高度
    thread.setMaxHeight(Double.MAX_VALUE);
    attachThread();
    thread.getChildren().setAll(empty);
    selection.clear();
    VBox.setVgrow(empty, Priority.ALWAYS);
    if (empty instanceof Region region) {
      region.setMaxHeight(Double.MAX_VALUE);
    }
    // 让内容高度跟随视口，空态才有「一整块可居中的高度」
    scroll.setFitToHeight(true);
    following = true;
    unread = 0;
    updateJump();
  }

  /** 空态与真实消息互斥，不能把占位节点当作历史消息保留。 */
  private boolean showingEmpty;

  /** 增量正文入口统一退出空态，避免回放 / 工具 / 流式路径遗漏清理。 */
  private void leaveEmptyState() {
    attachThread();
    if (showingEmpty) {
      thread.getChildren().clear();
      rows.clear();
        materialized.clear();
      allMaterialized = false;
      virtualizationEnabled = true;
      selection.clear();
      approvalNode = null;
      questionNode = null;
      showingEmpty = false;
    }
    scroll.setFitToHeight(false);
    thread.setAlignment(Pos.TOP_LEFT);
    thread.setMaxHeight(Region.USE_PREF_SIZE);
    ensureActivityRow();
  }

  /** 活动行离开宿主浮层后放回消息列末尾，避免恢复 / 回放期间加载指示消失。 */
  private void ensureActivityRow() {
    // 空会话不补隐藏槽位：没有消息时槽位只会制造一段无意义的顶部留白；
    // 运行中的活动行仍可显示，已有消息的历史 / 结束会话则保留槽位。
    if (!showingEmpty && activityRow.isManaged() && activityRow.getParent() == null
        && (!thread.getChildren().isEmpty() || activityRow.isVisible())) {
      thread.getChildren().add(activityRow);
    }
  }

  /**
   * 追加条目并退出空态，保留正在流式的消息；审批不重建整表。
   *
   * @param item 条目
   */
  public void appendItem(ConversationItem item) {
    if (historyReplayBatch) {
      return;
    }
    leaveEmptyState();
    Row row = new Row(item, estimateHeight(item));
    rows.add(row);
    if (!isVirtualized()) {
      Node node = ensureNode(row);
      if (node == null) {
        rows.remove(row);
        return;
      }
      appendThread(node);
      materialized.set(rows.size() - 1);
      allMaterialized = true;
    } else {
      // 跟底 / 末尾请求行会在窗口内；用户上滚时只进模型，不抢位置。
      refreshWindow(true);
    }
    if (item instanceof ApprovalRequest) {
      approvalNode = row.node;
    }
    if (item instanceof QuestionRequest) {
      questionNode = row.node;
    }
    selection.refresh();
    contentArrived(true);
  }

  /**
   * 把待回答的提问就地替换成结果行（原型 {@code .approval-result} 同构）。
   *
   * @param request 待处理的提问
   * @param result  结果
   */
  public void resolveQuestion(QuestionRequest request, QuestionResult result) {
    if (historyReplayBatch) {
      return;
    }
    leaveEmptyState();
    replaceRequestRow(questionNode, result);
    questionNode = null;
    selection.refresh();
    contentArrived(false);
  }

  /**
   * 把待审批块就地替换成结果行（原型 {@code .approval-result}）。
   *
   * @param request 已决定的请求
   * @param result  结果
   */
  public void resolveApproval(ApprovalRequest request, ApprovalResult result) {
    if (historyReplayBatch) {
      return;
    }
    leaveEmptyState();
    replaceRequestRow(approvalNode, result);
    approvalNode = null;
    selection.refresh();
    contentArrived(false);
  }

  /** 小会话仍由原生皮肤在布局结束后置底。 */
  private void afterLayout() {
    if (virtualSkin != null) {
      return;
    }
    applyStick();
    if (following && !progressiveRender && !threadDetached && !showingEmpty
        && overflowing() && !atBottom()) {
      snapToBottomNow();
    }
    updateJump();
  }

  /** 当前列表是否需要窗口化（小列表与自定义内容全部物化）。 */
  private boolean isVirtualized() {
    return virtualizationEnabled && !showingEmpty && rows.size() > VIRTUALIZE_MIN_ROWS;
  }

  /** 根据内容模式切换皮肤，两个皮肤不会同时持有消息列。 */
  private void updateScrollSkin() {
    boolean virtual = isVirtualized() && !threadDetached;
    if (virtual == (virtualSkin != null)) {
      return;
    }
    boolean previous = programmaticScroll;
    programmaticScroll = true;
    try {
      if (virtual) {
        // 先让原生皮肤自己解绑内容监听并摘掉 holder：皮肤 dispose 后 viewContent
        // 仍留在 holder 的父链上，直接重挂消息列会让它调用到已置空的 getSkinnable()。
        if (scroll.getSkin() instanceof ScrollPaneSkin) {
          scroll.setContent(null);
        }
        scroll.setSkin(null);
        scroll.setContent(holder);
        virtualSkin = new VirtualSkin();
        scroll.setSkin(virtualSkin);
      } else {
        scroll.setSkin(null);
        virtualSkin = null;
        scroll.setSkin(new ScrollPaneSkin(scroll));
      }
    } finally {
      programmaticScroll = previous;
    }
  }

  /** 内容变化后准备必要的实时节点，再请求视口提交几何。 */
  private void refreshWindow(boolean force) {
    if (inWindowUpdate || showingEmpty || threadDetached) {
      return;
    }
    updateScrollSkin();
    if (virtualSkin == null) {
      if (force || !allMaterialized) {
        materializeAll();
      }
      return;
    }
    if (force) {
      BitSet desired = (BitSet) materialized.clone();
      includeLiveRows(desired);
      if (!desired.equals(materialized)) {
        rebuildChildren(desired);
      }
    }
    scroll.requestLayout();
  }

  /** 更新必须原位进行的行始终保留其节点。 */
  private void includeLiveRows(BitSet desired) {
    for (int index = 0; index < rows.size(); index++) {
      Row row = rows.get(index);
      if (row.always || row.item instanceof ApprovalRequest || row.item instanceof QuestionRequest
          || (row.node != null && (row.node == streamingView || row.node == toolSegmentView
              || row.node == approvalNode || row.node == questionNode))) {
        desired.set(index);
      }
    }
  }

  /** 长会话视口在同一次布局中测高、定位和更新滚动条。 */
  private final class VirtualSkin extends SkinBase<ScrollPane> {
    /** 裁剪区域与独立滑块。 */
    private final StackPane viewport = new StackPane();
    private final Rectangle clip = new Rectangle();
    private final ScrollBar bar = new ScrollBar();
    /** 当前帧的行坐标、偏移与总高。 */
    private double[] tops = {};
    private double offset;
    private double contentHeight;
    /** 下一帧待消费的像素增量或滚动条比例。 */
    private double delta;
    private double target = Double.NaN;
    /** 屏蔽测量与摆放过程中的重复布局请求。 */
    private boolean layingOut;
    /** 手势开始时的坐标映射以及滑块请求位置。 */
    private double[] dragTops;
    private double dragRange;
    private double dragStartOffset;
    private double dragStartRatio;
    private double thumbValue = Double.NaN;
    /** 控件上的输入监听，切回普通会话时解绑。 */
    private final EventHandler<KeyEvent> keys = this::key;
    private final EventHandler<ScrollEvent> wheels = this::wheel;

    VirtualSkin() {
      super(scroll);
      viewport.getStyleClass().setAll("viewport");
      viewport.setClip(clip);
      holder.setManaged(false);
      viewport.getChildren().add(holder);
      bar.setOrientation(Orientation.VERTICAL);
      bar.setMax(1);
      bar.setFocusTraversable(false);
      bar.setUnitIncrement(0.01);
      bar.setBlockIncrement(0.1);
      bar.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
        dragTops = tops;
        dragRange = range();
        dragStartOffset = offset;
        dragStartRatio = bar.getValue();
      });
      bar.valueProperty().addListener((obs, old, value) -> {
        if (!programmaticScroll) {
          thumbValue = scrollbarDragging ? value.doubleValue() : Double.NaN;
          request(value.doubleValue());
        }
      });
      scroll.addEventHandler(ScrollEvent.SCROLL, wheels);
      scroll.addEventHandler(KeyEvent.KEY_PRESSED, keys);
      getChildren().setAll(viewport, bar);
    }

    @Override
    public void dispose() {
      scroll.removeEventHandler(ScrollEvent.SCROLL, wheels);
      scroll.removeEventHandler(KeyEvent.KEY_PRESSED, keys);
      viewport.getChildren().clear();
      holder.setManaged(true);
      getChildren().removeAll(viewport, bar);
      super.dispose();
    }

    /** 接收公开属性上的拖选与程序化跳转。 */
    private void acceptValue(double value, boolean user) {
      if (!user && following) {
        scroll.requestLayout();
        return;
      }
      thumbValue = Double.NaN;
      request(value);
    }

    /** 记录跳转，立即更新跟底意图，避免同帧收到的新消息抢回位置。 */
    private void request(double value) {
      target = Math.clamp(value, 0, 1);
      delta = 0;
      setFollowing(target == 1 || range() > 0 && (1 - target) * range() <= BOTTOM_TOLERANCE_PX);
      scroll.requestLayout();
    }

    private void move(double pixels) {
      thumbValue = Double.NaN;
      delta += pixels;
      setFollowing(pixels > 0 && offset + delta >= range() - BOTTOM_TOLERANCE_PX);
      scroll.requestLayout();
    }

    /** 显式回底或换会话时丢弃旧位置的输入与滑块映射。 */
    private void resetInput() {
      dragTops = null;
      thumbValue = Double.NaN;
      target = Double.NaN;
      delta = 0;
    }

    private void wheel(ScrollEvent event) {
      if (!event.isShiftDown() && event.getDeltaY() != 0) {
        move(-event.getDeltaY());
        event.consume();
      }
    }

    private void key(KeyEvent event) {
      if (event.getTarget() != scroll || event.isShortcutDown() || event.isAltDown()) {
        return;
      }
      switch (event.getCode()) {
        case UP -> move(-40);
        case DOWN -> move(40);
        case PAGE_UP -> move(-viewport.getHeight());
        case PAGE_DOWN -> move(viewport.getHeight());
        case HOME -> request(0);
        case END -> request(1);
        default -> { return; }
      }
      event.consume();
    }

    @Override
    protected void layoutChildren(double x, double y, double width, double height) {
      if (width <= 0 || height <= 0 || rows.isEmpty()) {
        return;
      }
      layingOut = true;
      try {
        layoutViewport(x, y, width, height);
      } finally {
        layingOut = false;
      }
    }

    /** 先按已提交的坐标解释输入，再测量本帧所有将显示的行。 */
    private void layoutViewport(double x, double y, double width, double height) {
      double barWidth = snapSizeX(bar.prefWidth(-1));
      double viewWidth = Math.max(0, width - barWidth);
      double columnWidth = Math.min(viewWidth, thread.maxWidth(-1));
      double innerWidth = Math.max(0, columnWidth - thread.snappedLeftInset()
          - thread.snappedRightInset());
      double spacing = thread.snapSpaceY(thread.getSpacing());
      double[] next = new double[rows.size() + 1];
      double total = geometry(next, spacing, innerWidth);
      double[] basis = tops.length < 2 ? next : tops;
      double requested = offset + delta;
      if (!Double.isNaN(target)) {
        if (!Double.isNaN(thumbValue) && dragTops != null && dragTops.length > 1) {
          basis = dragTops;
          requested = dragOffset(target) + delta;
        } else {
          requested = target * (tops.length < 2 ? Math.max(0, total - height) : range()) + delta;
        }
      }
      int anchor = Math.min(rows.size() - 1, rowAt(basis, requested));
      double inRow = requested - basis[anchor];
      boolean atTop = requested <= 0;
      BitSet desired = new BitSet();
      includeLiveRows(desired);
      BitSet measured = new BitSet();
      while (true) {
        offset = following ? Math.max(0, total - height) : atTop ? 0 : Math.clamp(
            next[anchor] + Math.min(inRow, next[anchor + 1] - next[anchor]),
            0, Math.max(0, total - height));
        desired.set(Math.max(0, rowAt(next, offset) - WINDOW_OVERSCAN_ROWS),
            Math.min(rows.size(), rowAt(next, offset + height) + WINDOW_OVERSCAN_ROWS + 1));
        desired = pinSelectionRows(desired);
        if (!desired.equals(materialized)) {
          rebuildChildren(desired);
        }
        BitSet pending = (BitSet) desired.clone();
        pending.andNot(measured);
        if (pending.isEmpty()) {
          break;
        }
        thread.applyCss();
        for (int index = pending.nextSetBit(0); index >= 0; index = pending.nextSetBit(index + 1)) {
          Row row = rows.get(index);
          if (row.node != null) {
            row.height = nodeHeight(row.node, innerWidth);
          }
        }
        measured.or(pending);
        total = geometry(next, spacing, innerWidth);
      }

      viewport.resizeRelocate(x, y, viewWidth, height);
      clip.setWidth(viewWidth);
      clip.setHeight(height);
      holder.resizeRelocate(0, -snapPositionY(offset), viewWidth, total);
      thread.resizeRelocate(snapPositionX((viewWidth - columnWidth) / 2), 0, columnWidth, total);
      for (int index = materialized.nextSetBit(0); index >= 0;
           index = materialized.nextSetBit(index + 1)) {
        Row row = rows.get(index);
        if (row.node != null) {
          place(row.node, innerWidth, next[index], heightOf(row));
        }
      }
      if (activityRow.getParent() == thread) {
        place(activityRow, innerWidth, next[rows.size()], nodeHeight(activityRow, innerWidth));
      }
      tops = next;
      contentHeight = total;
      if (!scrollbarDragging) {
        dragTops = null;
      }
      target = Double.NaN;
      delta = 0;
      publish(x, y, width, height, viewWidth, barWidth);
    }

    /** 行距和像素取整同时用于摆放与位置查询。 */
    private double geometry(double[] next, double spacing, double width) {
      next[0] = thread.snappedTopInset();
      for (int i = 0; i < rows.size(); i++) {
        next[i + 1] = next[i] + thread.snapSizeY(heightOf(rows.get(i))) + spacing;
      }
      return next[rows.size()] + thread.snappedBottomInset()
          + (activityRow.getParent() == thread ? nodeHeight(activityRow, width) : -spacing);
    }

    /** 测高和摆放使用同一宽度。 */
    private double nodeHeight(Node node, double width) {
      double actualWidth = Math.min(width, node.maxWidth(-1));
      return thread.snapSizeY(Math.clamp(node.prefHeight(actualWidth), node.minHeight(actualWidth),
          Math.max(node.minHeight(actualWidth), node.maxHeight(actualWidth))));
    }

    private void place(Node node, double width, double y, double height) {
      node.resizeRelocate(thread.snappedLeftInset(), y, Math.min(width, node.maxWidth(-1)), height);
      if (node instanceof javafx.scene.Parent parent) {
        parent.layout();
      }
    }

    /** 发布兼容属性与滑块位置，跳过用户输入监听。 */
    private void publish(double x, double y, double width, double height, double viewWidth,
                         double barWidth) {
      boolean previous = programmaticScroll;
      programmaticScroll = true;
      try {
        scroll.setViewportBounds(new BoundingBox(0, 0, viewWidth, height));
        double ratio = range() > 0 ? offset / range() : 1;
        scroll.setVvalue(ratio);
        bar.setVisible(range() > 0);
        if (!scrollbarDragging && Double.isNaN(thumbValue)) {
          bar.setVisibleAmount(Math.min(1, height / contentHeight));
        }
        bar.setValue(following || Double.isNaN(thumbValue) ? ratio : thumbValue);
        bar.resizeRelocate(x + width - barWidth, y, barWidth, height);
      } finally {
        programmaticScroll = previous;
      }
      updateJump();
      if (scrollTraceOn()) {
        debug("layout after following={0} v={1} content={2} viewport={3} offset={4}",
            following, scroll.getVvalue(), contentHeight, height, offset);
      }
    }

    /** 从抓住的位置向两端映射，重新抓住滑块时不会改变当前阅读位置。 */
    private double dragOffset(double ratio) {
      if (ratio < dragStartRatio) {
        return dragStartOffset * ratio / dragStartRatio;
      }
      if (ratio > dragStartRatio) {
        return dragStartOffset + (dragRange - dragStartOffset)
            * (ratio - dragStartRatio) / (1 - dragStartRatio);
      }
      return dragStartOffset;
    }

    private int rowAt(double[] coordinates, double position) {
      int index = Arrays.binarySearch(coordinates, position);
      return Math.clamp(index < 0 ? -index - 2 : index, 0, coordinates.length - 2);
    }

    private double range() {
      return Math.max(0, contentHeight - viewport.getHeight());
    }
  }

  /** 当前内容高度（滚动内容的布局高度）。 */
  private double contentHeight() {
    return scroll.getContent() == null
        ? 0 : scroll.getContent().getBoundsInLocal().getHeight();
  }

  /**
   * 选区存在期间不回收任何已物化行：自动滚动补进来的行、选区起点行都必须留在场景里。
   *
   * <p>窗口随滚动连续扩展，从当前物化集合出发只增不减；这样窗口跳变、行高估算与真实
   * 布局不一致时也不会把起点所在行回收掉。行数超过上限（拖得太远）才退回窗口内可选。</p>
   *
   * <p>松手后仍保持钉住，直到选区被清除或滚动把这一块撑过上限：
   * 只按拖动状态判断会让第一次布局把窗口缩回去，选区随之消失。</p>
   *
   * @param desired 常规窗口
   * @return 加入选区钉住行后的窗口
   */
  private BitSet pinSelectionRows(BitSet desired) {
    if (!selection.isDragging() && !selection.hasSelection()) {
      selectionPinBlock = null;
      return desired;
    }
    if (selectionPinBlock == null) {
      // 选区起点就在当前视口里：以当前物化集合为起点，之后只增不减。
      selectionPinBlock = (BitSet) materialized.clone();
    }
    BitSet pinned = (BitSet) desired.clone();
    pinned.or(selectionPinBlock);
    if (pinned.cardinality() > MAX_SELECTION_PINNED_ROWS) {
      // 跨过的行太多：不再维护跨窗口选区，下一次重建退回窗口内可选。
      selectionPinBlock = null;
      return desired;
    }
    selectionPinBlock = pinned;
    return pinned;
  }

  /** 目标窗口是否会回收当前已物化的行。 */
  private boolean evictsMaterialized(BitSet desired) {
    for (int index = materialized.nextSetBit(0); index >= 0;
         index = materialized.nextSetBit(index + 1)) {
      if (!desired.get(index)) {
        return true;
      }
    }
    return false;
  }

  /** 把全部行物化（小列表、自定义内容、空列表）。 */
  private void materializeAll() {
    inWindowUpdate = true;
    try {
      List<Node> children = new ArrayList<>(rows.size() + 1);
      for (Row row : rows) {
        Node node = ensureNode(row);
        if (node != null) {
          children.add(node);
        }
      }
      appendActivity(children);
      syncChildren(children);
      materialized.clear();
      materialized.set(0, rows.size());
      allMaterialized = true;
    } finally {
      inWindowUpdate = false;
    }
  }

  /**
   * 按目标窗口重建消息列，回收窗口外的节点。
   *
   * @param desired 需要物化的行下标
   */
  private void rebuildChildren(BitSet desired) {
    if (selection.hasSelection()
        && !(selectionPinBlock != null && !evictsMaterialized(desired))) {
      // 选区锚点是全局文本偏移，窗口外的节点被移除后必须降级为窗口内选区。
      // 选区钉住的块仍在窗口里时保留；松手后也保留，直到滚出上限或选区被清除。
      selection.clear();
    }
    inWindowUpdate = true;
    try {
      for (int index = materialized.nextSetBit(0); index >= 0;
           index = materialized.nextSetBit(index + 1)) {
        if (index < rows.size() && !desired.get(index)) {
          evictRow(rows.get(index));
        }
      }
      List<Node> children = new ArrayList<>();
      for (int index = desired.nextSetBit(0); index >= 0;
           index = desired.nextSetBit(index + 1)) {
        Node node = ensureNode(rows.get(index));
        if (node != null) {
          children.add(node);
        }
      }
      appendActivity(children);
      syncChildren(children);
      materialized.clear();
      materialized.or(desired);
      allMaterialized = false;
    } finally {
      inWindowUpdate = false;
    }
  }

  /** 确保行有节点：优先复用调用方节点，其次按模型重建。 */
  private Node ensureNode(Row row) {
    if (row.node == null) {
      if (row.rawNode != null) {
        row.node = row.rawNode;
      } else if (row.item != null) {
        row.node = render(row.item);
      }
    }
    return row.node;
  }

  /** 回收窗口外的行节点，保留已测高度与模型。 */
  private void evictRow(Row row) {
    if (row.always) {
      return;
    }
    if (row.item instanceof ChatMessage message) {
      toolGroups.remove(message);
    }
    row.node = null;
  }

  /** 活动行永远压在消息末尾；没有内容且不显示时保留空槽位语义。 */
  private void appendActivity(List<Node> children) {
    if (activityRow.isManaged() && (!children.isEmpty() || activityRow.isVisible())) {
      children.remove(activityRow);
      children.add(activityRow);
    }
  }

  /**
   * 用目标列表同步消息列，只移动位置不对的节点。
   *
   * <p>{@code setAll} 会先清空再加回：长会话每次窗口重建都把活动行摘下再挂回，
   * 活动行的父节点监听器因此停表重开、扫光从 0 重来，看起来就是底部状态行在闪。
   * 这里按目标顺序做原地重排，已经就位的节点（尤其是末尾的活动行）保持挂载。</p>
   *
   * @param desired 目标子节点顺序
   */
  private void syncChildren(List<Node> desired) {
    javafx.collections.ObservableList<Node> current = thread.getChildren();
    java.util.Set<Node> keep = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    keep.addAll(desired);
    current.removeIf(node -> !keep.contains(node));
    for (int index = 0; index < desired.size(); index++) {
      Node node = desired.get(index);
      int at = current.indexOf(node);
      if (at == index) {
        continue;
      }
      if (at >= 0) {
        current.remove(at);
      }
      current.add(Math.min(index, current.size()), node);
    }
  }

  /** 按节点反查模型行（审批 / 提问位替换用）。 */
  private Row rowOfNode(Node node) {
    if (node == null) {
      return null;
    }
    for (Row row : rows) {
      if (row.node == node) {
        return row;
      }
    }
    return null;
  }

  /** 按模型身份反查行（工具段迟到更新用）。 */
  private Row rowOfItem(ConversationItem item) {
    if (item == null) {
      return null;
    }
    for (Row row : rows) {
      if (row.item == item) {
        return row;
      }
    }
    return null;
  }

  /** 把待处理请求行就地换成结果行；窗口外时只更新模型。 */
  private void replaceRequestRow(Node oldNode, ConversationItem result) {
    Row row = rowOfNode(oldNode);
    Node node = render(result);
    if (row != null) {
      row.item = result;
      row.node = node;
      row.height = -1;
      row.estimate = estimateHeight(result);
      row.always = false;
      int index = thread.getChildren().indexOf(oldNode);
      if (index >= 0) {
        thread.getChildren().set(index, node);
      } else if (!isVirtualized()) {
        appendThread(node);
      } else {
        refreshWindow(true);
      }
      return;
    }
    Row appended = new Row(result, estimateHeight(result));
    rows.add(appended);
    if (!isVirtualized()) {
      appendThread(ensureNode(appended));
      materialized.set(rows.size() - 1);
      allMaterialized = true;
    } else {
      refreshWindow(true);
    }
  }

  /** 模型高度（含内边距、行距与活动槽位），与消息列的实际内容高度保持同构。 */
  private double modelContentHeight() {
    Insets insets = thread.getInsets();
    double spacing = Math.max(0, thread.getSpacing());
    double total = insets.getTop() + insets.getBottom();
    for (Row row : rows) {
      total += heightOf(row);
    }
    if (rows.size() > 1) {
      total += spacing * (rows.size() - 1);
    }
    if (activityRow.isManaged() && (!rows.isEmpty() || activityRow.isVisible())) {
      total += spacing + 20;
    }
    return total;
  }

  /** 测试用：模拟布局后脉冲回调（真实运行由 Scene 的 post-layout 监听触发）。 */
  void runAfterLayoutForTest() {
    afterLayout();
  }

  /** 行高：已测量值优先，否则用估算值。 */
  private double heightOf(Row row) {
    return row.height > 0 ? row.height : Math.max(24, row.estimate);
  }

  /** 当前物化的行数（窗口化回归验证用）。 */
  int materializedItemCount() {
    return materialized.cardinality();
  }

  /** 模型内容高度（窗口化回归验证用）。 */
  double modelContentHeightForTest() {
    return virtualSkin == null ? modelContentHeight() : virtualSkin.contentHeight;
  }

  /**
   * 行高估算：只用于尚未进入视口的行；进入视口后立即换成实测值。
   * 估算误差只影响滚动条比例，不影响可见行的布局。
   */
  private static double estimateHeight(ConversationItem item) {
    if (item instanceof ChatMessage message) {
      String markdown = message.markdown();
      int textLines = 0;
      int codeLines = 0;
      boolean inFence = false;
      int cursor = 0;
      while (cursor <= markdown.length()) {
        int end = markdown.indexOf('\n', cursor);
        if (end < 0) {
          end = markdown.length();
        }
        if (markdown.startsWith("```", cursor)) {
          inFence = !inFence;
        } else if (inFence) {
          codeLines++;
        } else {
          textLines++;
        }
        if (end >= markdown.length()) {
          break;
        }
        cursor = end + 1;
      }
      // 估计值只影响未物化行的高度：普通行按实测校准（单行 ≈39px、12 段长消息 ≈215px），
      // 代码块是横向滚动容器、实测 ≈18.5px/行，单独算，否则物化瞬间会跳一百多像素。
      double body = Math.max(0, textLines - 1) * 7.5 + codeLines * 18.5
          + (markdown.length() / 80) * 4.0;
      double tools = message.tools().isEmpty() ? 0 : 28 + message.tools().size() * 30.0;
      double media = message.attachments().size() * 108.0 + message.files().size() * 28.0;
      return Math.max(40, 40 + body + tools + media);
    }
    if (item instanceof ApprovalRequest) {
      return 260;
    }
    if (item instanceof QuestionRequest) {
      return 220;
    }
    if (item instanceof ErrorNotice) {
      return 140;
    }
    if (item instanceof ApprovalResult || item instanceof QuestionResult) {
      return 44;
    }
    return 44;
  }

  /** 窗口化单行模型。 */
  private static final class Row {
    private ConversationItem item;
    private Node rawNode;
    private Node node;
    private double height = -1;
    private double estimate;
    private boolean always;

    private Row(ConversationItem item, double estimate) {
      this.item = item;
      this.estimate = estimate;
    }

    private Row(Node node, boolean always) {
      this.node = node;
      this.rawNode = node;
      this.estimate = 60;
      this.always = always;
    }

    private Row(Node node) {
      this(node, true);
    }
  }

  /**
   * 渲染条目列表。
   *
   * @param items 条目
   */
  public void setItems(List<ConversationItem> items) {
    cancelProgressive();
    renderGeneration++;
    historyReplayBatch = false;
    progressiveRender = false;
    showingEmpty = false;
    resetStreaming();
    toolGroups.clear();
    rows.clear();
    if (virtualSkin != null) {
      virtualSkin.resetInput();
    }
    materialized.clear();
    allMaterialized = false;
    virtualizationEnabled = true;
    // 有消息时按内容高度滚动，不再拉满视口
    scroll.setFitToHeight(false);
    thread.setAlignment(Pos.TOP_LEFT);
    thread.setMaxHeight(Region.USE_PREF_SIZE);
    thread.getChildren().clear();
    selection.clear();
    approvalNode = null;
    questionNode = null;
    attachThread();
    List<ConversationItem> source = items == null ? List.of() : items;
    for (ConversationItem item : source) {
      rows.add(new Row(item, estimateHeight(item)));
    }
    following = true;
    // 小列表全部物化，长历史只把视口附近与实时行挂进场景。
    refreshWindow(true);
    // 请求块总是固定在末尾附近，窗口化后也要立即拿到节点供滚动定位。
    for (Row row : rows) {
      if (row.item instanceof ApprovalRequest) {
        approvalNode = row.node;
      } else if (row.item instanceof QuestionRequest) {
        questionNode = row.node;
      }
    }
    following = true;
    unread = 0;
    updateJump();
    scrollToBottom();
  }

  /**
   * 分批渲染历史列表：每个 JavaFX 脉冲最多渲染固定条数或 8ms，
   * 避免长会话收尾时一次性建完整棵消息树把 FX 线程锁住。
   *
   * <p>渲染期间保持历史回放批处理，外部追加事件不会插队；全部条目挂上后
   * 才解除批处理并回调 {@code onDone}。列表被 {@link #setItems(List)} /
   * {@link #showEmpty(Node)} / {@link #setContent(Node...)} 替换时，未完成的批次自动作废。</p>
   *
   * @param items  条目
   * @param onDone 全部渲染完成后的回调，可为 null
   */
  public void setItemsProgressive(List<ConversationItem> items, Runnable onDone) {
    List<ConversationItem> source = items == null ? List.of() : List.copyOf(items);
    cancelProgressive();
    historyReplayBatch = true;
    progressiveRender = true;
    showingEmpty = false;
    resetStreaming();
    toolGroups.clear();
    rows.clear();
    materialized.clear();
    allMaterialized = false;
    virtualizationEnabled = true;
    scroll.setFitToHeight(false);
    thread.setAlignment(Pos.TOP_LEFT);
    thread.setMaxHeight(Region.USE_PREF_SIZE);
    thread.getChildren().clear();
    approvalNode = null;
    questionNode = null;
    // 消息列暂时冻结（不可见、不参与布局）：模型随脉冲分批装入，
    // 滚动条不随内容增长移动；活动行作为宿主浮层继续显示恢复进度。
    detachThread();
    updateScrollSkin();
    following = true;
    unread = 0;
    updateJump();
    int generation = ++renderGeneration;
    // 由动画脉冲驱动：每帧只处理一批，新增节点的 CSS 由该帧的样式阶段计算，
    // 批次之间不会合并成一次长停顿（逐条 applyCss 反而会把整棵树算很多遍）。
    progressiveItems = source;
    progressiveIndex = 0;
    progressiveDone = onDone;
    stopProgressiveDriver();
    progressiveDriver = new AnimationTimer() {
      @Override
      public void handle(long now) {
        stepProgressive(generation);
      }
    };
    progressiveDriver.start();
  }

  /**
   * 渲染一批条目；未完成时等待下一个动画脉冲。
   *
   * @param generation 渲染代次
   */
  private void stepProgressive(int generation) {
    if (generation != renderGeneration) {
      stopProgressiveDriver();
      return;
    }
    long deadline = System.nanoTime() + 8_000_000L;
    int added = 0;
    int weightSum = 0;
    while (progressiveIndex < progressiveItems.size()) {
      ConversationItem item = progressiveItems.get(progressiveIndex);
      int weight = rowsOf(item);
      // 工具多的消息按实际行数占用本帧预算；模型装入很轻，但仍保持逐批推进，
      // 让恢复期间的活动行/连接动画有脉冲可跑。
      if (added > 0 && weightSum + weight > HISTORY_BATCH_ROWS) {
        break;
      }
      rows.add(new Row(item, estimateHeight(item)));
      progressiveIndex++;
      added++;
      weightSum += weight;
      if (added >= HISTORY_BATCH_ITEMS || System.nanoTime() >= deadline) {
        break;
      }
    }
    if (progressiveIndex < progressiveItems.size()) {
      return;
    }
    stopProgressiveDriver();
    finishProgressive(generation);
  }

  /** 停止渐进渲染驱动；列表被替换或渲染完成时调用。 */
  private void stopProgressiveDriver() {
    if (progressiveDriver != null) {
      progressiveDriver.stop();
      progressiveDriver = null;
    }
  }

  /** 取消未完成的渐进渲染，释放条目与回调引用。 */
  private void cancelProgressive() {
    stopProgressiveDriver();
    progressiveItems = List.of();
    progressiveIndex = 0;
    progressiveDone = null;
  }

  /**
   * 收尾渐进渲染：解除批处理、恢复消息列并把视口一次性定位到底部。
   *
   * @param generation 渲染代次
   */
  private void finishProgressive(int generation) {
    if (generation != renderGeneration) {
      return;
    }
    historyReplayBatch = false;
    progressiveRender = false;
    following = true;
    unread = 0;
    // 一次性恢复布局并同步置底，首帧就停在底部：不出现从顶部滚到底部的过程。
    attachThread();
    refreshWindow(true);
    for (Row row : rows) {
      if (row.item instanceof ApprovalRequest) {
        approvalNode = row.node;
      } else if (row.item instanceof QuestionRequest) {
        questionNode = row.node;
      }
    }
    stickToBottomNow();
    refreshWindow(false);
    Runnable done = progressiveDone;
    progressiveDone = null;
    if (done != null) {
      done.run();
    }
  }

  /**
   * 条目占用的展示行数：消息本体 + 工具行；其它条目按一行计。
   *
   * @param item 条目
   * @return 行数权重
   */
  private static int rowsOf(ConversationItem item) {
    if (item instanceof ChatMessage message) {
      return 1 + message.tools().size();
    }
    return 1;
  }

  /**
   * 直接替换消息列内容（调用方自带空态 / 自定义节点）。
   *
   * @param nodes 节点
   */
  public void setContent(Node... nodes) {
    cancelProgressive();
    renderGeneration++;
    historyReplayBatch = false;
    progressiveRender = false;
    showingEmpty = false;
    resetStreaming();
    // 节点全部换掉：旧的工具段映射与请求节点指针都要一起失效。
    toolGroups.clear();
    rows.clear();
    materialized.clear();
    allMaterialized = false;
    // 调用方自带节点不参与窗口化：无法按模型重建，必须始终保留。
    virtualizationEnabled = false;
    updateScrollSkin();
    approvalNode = null;
    questionNode = null;
    attachThread();
    List<Node> children = new ArrayList<>();
    if (nodes != null) {
      for (Node node : nodes) {
        if (node != null) {
          rows.add(new Row(node));
          children.add(node);
        }
      }
    }
    appendActivity(children);
    thread.getChildren().setAll(children);
    materialized.set(0, rows.size());
    allMaterialized = true;
    selection.clear();
    following = true;
    unread = 0;
    scroll.setVvalue(0);
    updateJump();
  }

  /**
   * 开始一轮流式输出：重置正文缓存，首个文本到达后才建立助手消息。
   *
   * <p>
   * 原型里流式消息是「一条随文本增长的消息」，不是每来一个 chunk 多一条；
   * 这里只建一次节点，后续 {@link #appendStreamingChunk(String)} 只重渲染它的正文，
   * 避免高频 chunk 把整棵会话树重建一遍（DESIGN.md M2「高频输出下 UI 不卡顿」）。
   * </p>
   */
  public void beginStreaming() {
    resetStreaming();
    leaveEmptyState();
    // 请求开始只显示活动行；首个文本到达前不产生空 Agent 消息。
  }

  /**
   * 追加一段流式文本。
   *
   * @param chunk 文本片段
   */
  public void appendStreamingChunk(String chunk) {
    appendStreamingChunk(chunk, "");
  }

  /** 追加正文，首个分片使用调用方提供的消息时间；历史无时间时保持空白。 */
  public void appendStreamingChunk(String chunk, String time) {
    if (chunk == null || chunk.isEmpty()) {
      return;
    }
    if (historyReplayBatch) {
      streamingText.append(chunk);
      streamingParser.append(chunk);
      return;
    }
    boolean created = streamingView == null;
    if (created) {
      leaveEmptyState();
      streamingView = FMessage.assistant(agentDisplayName(), displayMessageTime(time));
      attachMessageActions(streamingView, null, true, () -> streamingText.toString());
      streamingTime = time == null ? "" : time;
      rows.add(new Row(streamingView, false));
      if (!isVirtualized()) {
        appendThread(streamingView);
        materialized.set(rows.size() - 1);
        allMaterialized = true;
      }
    }
    if (created && isVirtualized()) {
      refreshWindow(true);
    }
    streamingText.append(chunk);
    streamingParser.append(chunk);
    // 只重建最后一块：整表重建会让正文高度塌陷再撑开，既慢又会打断跟底。
    streamingBlocks = MarkdownRenderer.renderIncremental(
        streamingView.body(), streamingParser, streamingBlocks, true);
    // 流式增长只刷新高亮，不清选区、不抢焦点。
    selection.refresh();
    contentArrived(created);
  }

  /**
   * 当前流式正文（只读快照，不结束流式段）。
   *
   * <p>会话持久化在流式期间定时落盘时需要读取已输出但尚未定稿的正文；
   * 不能调用 {@link #endStreaming()}，否则会清空视图缓存、打断后续 chunk。</p>
   *
   * @return 已累积的 Markdown 原文；没有流式正文时为空串
   */
  public String streamingMarkdown() {
    return streamingText.toString();
  }

  /**
   * 结束流式输出，返回本轮完整正文；请求活动行由会话状态独立管理。
   *
   * <p>流式期间未收口的表格不会挂出；这里按非流式规则补渲染一次，让
   * 以表格结尾的消息在定稿时一次性显示完整表格，而不是永远缺一块。</p>
   *
   * @return 累积的 Markdown 原文
   */
  public String endStreaming() {
    String text = streamingText.toString();
    if (streamingView != null && !text.isEmpty()) {
      streamingBlocks = MarkdownRenderer.renderIncremental(
          streamingView.body(), streamingParser, streamingBlocks, false);
      selection.refresh();
      // 定稿后节点仍是同一条消息：补上可重建模型，窗口回收后才能按原文重建。
      Row row = rowOfNode(streamingView);
      if (row != null) {
        ChatMessage message = ChatMessage.agent(text, streamingTime);
        row.item = message;
        row.estimate = estimateHeight(message);
        // 有了模型就不再保留旧节点引用：窗口回收后按原文重建。
        row.rawNode = null;
      }
      // 流式期间菜单引用的是流式缓冲（结束后会清空），定稿后换成最终消息文本。
      attachMessageActions(streamingView, null, true, () -> text);
    }
    streamingView = null;
    streamingTime = "";
    streamingText.setLength(0);
    // 块表属于这条消息，必须与正文一起清：否则下一条流式消息的首块会拿上一条的块形状
    // 做增量更新（现在只是被空 body 的兜底分支救下，属于隐式依赖）。
    streamingBlocks = List.of();
    streamingParser.reset();
    return text;
  }

  /**
   * 建立或更新工具段：一段只放工具行的助手消息。
   *
   * <p>正文与工具行分开成两段，是为了保持「文字 → 工具 → 后续文字」的真实顺序；
   * 工具段自身不带流式光标，也不参与 Markdown 重渲染。</p>
   *
   * @param tools 工具活动（非空）
   */
  public void updateToolSegment(List<ToolActivity> tools) {
    if (historyReplayBatch) {
      return;
    }
    List<ToolActivity> toolRows = tools == null ? List.of() : List.copyOf(tools);
    boolean created = toolSegmentView == null;
    if (created) {
      leaveEmptyState();
      toolSegmentView = new ToolGroupView();
      rows.add(new Row(toolSegmentView, false));
      if (!isVirtualized()) {
        appendThread(toolSegmentView);
        materialized.set(rows.size() - 1);
        allMaterialized = true;
      }
    }
    if (created && isVirtualized()) {
      refreshWindow(true);
    }
    toolSegmentView.update(toolRows);
    selection.refresh();
    // 工具行增加/变高同样要跟底；首条工具段算一条未读。
    contentArrived(created);
  }

  /**
   * 当前工具段的临时思考态；没有活跃工具段时忽略。
   *
   * <p>思考文本只影响总行，不创建消息、不写历史。工具段结束时由
   * {@link #endToolSegment()} 清除。</p>
   *
   * @param text 推理全文；空串表示退出思考态
   */
  public void setToolThinking(String text) {
    if (historyReplayBatch) {
      return;
    }
    if (toolSegmentView != null) {
      toolSegmentView.setThinking(text);
    }
  }

  /**
   * 工具段收尾：后续正文另起一条消息。
   */
  public void endToolSegment() {
    if (historyReplayBatch) {
      toolSegmentView = null;
      return;
    }
    if (toolSegmentView != null) {
      toolSegmentView.clearThinking();
      Row row = rowOfNode(toolSegmentView);
      if (row != null && row.item == null) {
        // 没有对应历史消息的临时工具段没有重建来源：窗口回收时允许直接丢弃。
        row.rawNode = null;
      }
    }
    toolSegmentView = null;
  }

  /**
   * 把已收尾的实时工具段登记到消息上。
   *
   * <p>实时段由 {@link #updateToolSegment(List)} 直接建节点，不经过 {@code renderMessage}，
   * 因此不在 {@code toolGroups} 里；不补这条映射，正文之后的迟到更新（子代理 / 长命令）会
   * 更新模型却回不到屏幕上那个节点，行内状态与流光就永远停在旧值。</p>
   *
   * @param message 已定稿的工具段消息
   */
  public void bindToolSegment(ChatMessage message) {
    if (historyReplayBatch || message == null || toolSegmentView == null) {
      return;
    }
    toolGroups.put(message, toolSegmentView);
    Row row = rowOfNode(toolSegmentView);
    if (row != null) {
      row.item = message;
      row.estimate = estimateHeight(message);
      // 登记模型后允许回收节点：窗口外再出现时按工具模型重建，不保留旧控件树。
      row.rawNode = null;
    }
  }

  /**
   * 应用会话级详情裁剪：同步替换行模型与已挂出的工具组，释放旧详情字符串。
   *
   * @param replacements 旧条目 → 裁剪后条目（按引用匹配）
   */
  public void applyTrimmedItems(java.util.Map<ConversationItem, ConversationItem> replacements) {
    if (replacements == null || replacements.isEmpty()) {
      return;
    }
    for (Row row : rows) {
      ConversationItem previous = row.item;
      if (previous == null) {
        continue;
      }
      ConversationItem next = replacements.get(previous);
      if (!(next instanceof ChatMessage message)) {
        continue;
      }
      row.item = message;
      row.estimate = estimateHeight(message);
      row.height = -1;
      ToolGroupView group = toolGroups.remove(previous);
      if (group != null) {
        group.update(message.tools());
        toolGroups.put(message, group);
      }
      if (row.node instanceof ToolGroupView inPlace) {
        inPlace.update(message.tools());
      }
    }
  }

  /**
   * 就地刷新一条已定稿工具段。
   *
   * <p>正文插到工具段之后时，同一工具的迟到状态不能另起一组，必须回到原段更新；
   * 只有找不到原节点时才返回 {@code false}，由调用方决定是否忽略。</p>
   *
   * @param previous 原消息
   * @param updated  更新后的消息
   * @return true 表示找到节点并已刷新
   */
  public boolean updateToolMessage(ChatMessage previous, ChatMessage updated) {
    if (historyReplayBatch || updated == null) {
      return false;
    }
    Row row = previous == null ? null : rowOfItem(previous);
    ToolGroupView group = previous == null ? null : toolGroups.remove(previous);
    if (row == null && group == null) {
      return false;
    }
    if (row != null) {
      row.item = updated;
      row.estimate = estimateHeight(updated);
      // 工具行可能从运行中变成完成态，高度变化交给下一次布局重新测量。
      row.height = -1;
      if (row.node instanceof ToolGroupView inPlace && inPlace != group) {
        inPlace.update(updated.tools());
        toolGroups.put(updated, inPlace);
      }
    }
    if (group != null) {
      group.update(updated.tools());
      toolGroups.put(updated, group);
    }
    selection.refresh();
    return true;
  }

  /**
   * 丢弃流式状态（整表重建 / 切空态时调用）。
   */
  private void resetStreaming() {
    // 未定稿的实时行没有可重建模型：丢弃时允许窗口回收其节点，避免永久驻留。
    Row liveStream = rowOfNode(streamingView);
    if (liveStream != null && liveStream.item == null) {
      liveStream.rawNode = null;
    }
    Row liveTools = rowOfNode(toolSegmentView);
    if (liveTools != null && liveTools.item == null) {
      liveTools.rawNode = null;
    }
    streamingView = null;
    toolSegmentView = null;
    streamingTime = "";
    streamingText.setLength(0);
    streamingBlocks = List.of();
    streamingParser.reset();
  }

  /**
   * 开始历史回放批处理。
   *
   * <p>回放期间只保留流式正文与工具模型，不创建消息节点、不刷新工具行、不排队滚底；
   * {@link #setItems(List)} 会在 {@code HistoryLoaded} 时一次性按最终模型重建列表。</p>
   */
  public void beginHistoryReplay() {
    cancelProgressive();
    renderGeneration++;
    historyReplayBatch = true;
    progressiveRender = false;
    attachThread();
    ensureActivityRow();
    resetStreaming();
    selection.clear();
  }

  /**
   * 设置错误动作回调。
   *
   * @param callback 回调
   */
  public void setOnErrorAction(Consumer<ErrorActionKind> callback) {
    onErrorAction = callback == null ? kind -> {
    } : callback;
  }

  /**
   * 设置审批回调。
   *
   * @param decision 选择回调
   * @param cancel   取消回调
   */
  public void setOnApproval(
      java.util.function.BiConsumer<ApprovalRequest, ApprovalOption> decision,
      Consumer<ApprovalRequest> cancel) {
    onApprovalDecision = decision == null ? (request, option) -> {
    } : decision;
    onApprovalCancel = cancel == null ? request -> {
    } : cancel;
  }

  /**
   * 设置提问提交答案回调。
   *
   * @param answer 回调
   */
  public void setOnQuestionAnswer(java.util.function.BiConsumer<QuestionRequest, Map<String, Object>> answer) {
    onQuestionAnswer = answer == null ? (request, content) -> {
    } : answer;
  }

  /**
   * 设置提问取消回调。
   *
   * @param cancel 回调
   */
  public void setOnQuestionCancel(Consumer<QuestionRequest> cancel) {
    onQuestionCancel = cancel == null ? request -> {
    } : cancel;
  }

  /**
   * 设置「把选区添加到输入框」回调。
   *
   * @param callback 回调（参数是选中的纯文本）
   */
  public void setOnAddToChat(Consumer<String> callback) {
    onAddToChat = callback == null ? text -> {
    } : callback;
  }

  /**
   * 设置「引用整条消息到输入框」回调。
   *
   * @param callback 回调（参数为去掉首尾空白后的引用文本）
   */
  public void setOnQuoteMessage(Consumer<String> callback) {
    onQuoteMessage = callback == null ? text -> {
    } : callback;
  }

  /**
   * 设置「再次发送用户消息」回调。
   *
   * @param callback 回调（参数为被再次发送的用户消息）
   */
  public void setOnResendMessage(Consumer<ChatMessage> callback) {
    onResendMessage = callback == null ? message -> {
    } : callback;
  }

  /**
   * 会话文本选区（测试 / 高级用法）。
   *
   * @return 选区控制器
   */
  public FTextSelection textSelection() {
    return selection;
  }

  /**
   * 是否存在待处理审批。
   *
   * @return true 表示有
   */
  public boolean hasApproval() {
    return approvalNode != null;
  }

  /**
   * 是否存在待处理提问。
   *
   * @return true 表示有
   */
  public boolean hasQuestion() {
    return questionNode != null;
  }

  /**
   * 滚动到行内提问块。
   */
  public void scrollToQuestion() {
    if (questionNode == null) {
      return;
    }
    // 提问块固定在会话流末尾：滚到底即可完整露出，不需要按像素算 y。
    scrollToLatest();
  }

  /**
   * 滚动到行内审批块。
   */
  public void scrollToApproval() {
    if (approvalNode == null) {
      return;
    }
    // 审批块固定在会话流末尾：滚到底即可完整露出，不需要按像素算 y。
    scrollToLatest();
  }

  /**
   * 渲染单条条目。
   *
   * @param item 条目
   * @return 节点
   */
  private Node render(ConversationItem item) {
    return switch (item) {
      case ChatMessage message -> renderMessage(message);
      case SystemNote note -> switch (note.severity()) {
        case WARNING -> FSystemNote.warn(I18n.get(note.messageKey(), note.arguments()));
        case ERROR -> FSystemNote.error(I18n.get(note.messageKey(), note.arguments()));
        case INFO -> FSystemNote.info(I18n.get(note.messageKey(), note.arguments()));
      };
      case ErrorNotice error -> renderError(error);
      case ApprovalRequest request -> renderApproval(request);
      case ApprovalResult result -> ApprovalView.result(result);
      case QuestionRequest question -> renderQuestion(question);
      case QuestionResult result -> QuestionView.result(result);
    };
  }

  /**
   * 渲染行内提问块。
   *
   * @param request 提问
   * @return 节点
   */
  private Node renderQuestion(QuestionRequest request) {
    QuestionView view = new QuestionView(request)
        .onAnswer((pending, content) -> onQuestionAnswer.accept(pending, content))
        .onCancel(pending -> onQuestionCancel.accept(pending));
    return view;
  }

  /**
   * 消息身份行显示时间：当天只显示 {@code HH:mm}，当年显示 {@code MM-dd HH:mm}，
   * 跨年保留 {@code yyyy-MM-dd HH:mm}；旧快照只有时分时原样返回。
   *
   * @param stored 快照里保存的时间文本
   * @return 展示文本
   */
  static String displayMessageTime(String stored) {
    return formatMessageTime(stored, LocalDateTime.now());
  }

  /**
   * 按给定“现在”格式化消息时间，便于测试。
   *
   * @param stored 快照里保存的时间文本
   * @param now    当前时间
   * @return 展示文本
   */
  static String formatMessageTime(String stored, LocalDateTime now) {
    if (stored == null || stored.isBlank()) {
      return stored == null ? "" : stored;
    }
    LocalDateTime moment;
    try {
      moment = LocalDateTime.parse(stored.strip(), STORED_MESSAGE_TIME);
    } catch (DateTimeParseException legacyOrInvalid) {
      return stored;
    }
    LocalDateTime current = now == null ? LocalDateTime.now() : now;
    if (moment.toLocalDate().equals(current.toLocalDate())) {
      return TODAY_MESSAGE_TIME.format(moment);
    }
    if (moment.getYear() == current.getYear()) {
      return SAME_YEAR_MESSAGE_TIME.format(moment);
    }
    return STORED_MESSAGE_TIME.format(moment);
  }

  /**
   * 渲染一条历史消息：身份行 + 正文 + 工具活动，不包含临时请求状态。
   *
   * @param message 消息
   * @return 节点
   */
  private Node renderMessage(ChatMessage message) {
    if (message.role() == MessageRole.AGENT && message.markdown().isBlank() && !message.tools().isEmpty()) {
      ToolGroupView group = new ToolGroupView();
      group.update(message.tools());
      toolGroups.put(message, group);
      return group;
    }
    String author = message.author().isBlank() ? defaultAuthor(message) : message.author();
    String shownTime = displayMessageTime(message.time());
    FMessage view = message.role() == MessageRole.USER
        ? FMessage.user(author, shownTime)
        : FMessage.assistant(author, shownTime);
    // 段落 / 标题 / 列表 / 围栏代码块走 Markdown 渲染（原型 #standard 的正文就含列表与代码块）
    MarkdownRenderer.render(view.body(), message.markdown());
    // 附件在文字之前，且图片在文件之前：倒序插入保证组内顺序与发送顺序一致。
    for (int index = message.files().size() - 1; index >= 0; index--) {
      javafx.scene.Node chip = new com.fablecode.ui.components.FFileChip(
          message.files().get(index), false, null);
      javafx.scene.layout.VBox.setMargin(chip, new Insets(0, 0, 6, 0));
      view.body().addNodeFirst(chip);
    }
    for (int index = message.attachments().size() - 1; index >= 0; index--) {
      javafx.scene.Node thumb = new com.fablecode.ui.components.FImageThumb(
          message.attachments().get(index), 160, 100, null);
      javafx.scene.layout.VBox.setMargin(thumb, new Insets(0, 0, 8, 0));
      view.body().addNodeFirst(thumb);
    }
    if (!message.tools().isEmpty()) {
      ToolGroupView group = new ToolGroupView();
      group.update(message.tools());
      toolGroups.put(message, group);
      view.body().addNode(group);
    }
    // 请求状态由末尾临时活动行负责，不再绘制正文光标。
    String quoteText = messageQuoteText(message);
    attachMessageActions(view, message, !quoteText.isBlank(), () -> quoteText);
    return view;
  }

  /**
   * 给消息身份行挂菜单按钮（…）和整条消息右键菜单，提供引用 / 再次发送动作。
   *
   * @param view       消息视图
   * @param message    消息模型（流式占位传 null）
   * @param canQuote   是否提供「引用」
   * @param quoteText  点击引用时读取文本（流式消息需要延迟读取）
   */
  private void attachMessageActions(FMessage view, ChatMessage message, boolean canQuote,
      Supplier<String> quoteText) {
    boolean canResend = message != null && message.role() == MessageRole.USER
        && !message.isEmpty();
    if (!canQuote && !canResend) {
      return;
    }
    FPopover popover = new FPopover();
    popover.group("message-actions");
    if (canResend) {
      popover.addItem(I18n.get(I18nKeys.CONVERSATION_MESSAGE_RESEND), null,
          () -> onResendMessage.accept(message));
    }
    if (canQuote) {
      popover.addItem(I18n.get(I18nKeys.CONVERSATION_MESSAGE_QUOTE), null, () -> {
        String text = quoteText == null ? "" : quoteText.get();
        if (text != null && !text.isBlank()) {
          onQuoteMessage.accept(text);
        }
      });
    }
    FButton menuButton = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.MORE, "f-message-menu-icon").size(12)).boxSize(16);
    menuButton.getStyleClass().add("f-message-menu");
    menuButton.setFocusTraversable(false);
    popover.attach(menuButton, FPopover.Placement.BELOW);
    view.action(menuButton);
    view.setOnContextMenuRequested(event -> {
      if (event.isConsumed()) {
        return;
      }
      popover.showAt(view, event.getScreenX(), event.getScreenY());
      event.consume();
    });
  }

  /**
   * 消息可引用的文本：正文优先；纯附件消息给出附件占位描述，空消息返回空串。
   *
   * @param message 消息
   * @return 引用文本
   */
  private static String messageQuoteText(ChatMessage message) {
    if (message == null) {
      return "";
    }
    if (!message.markdown().isBlank()) {
      return message.markdown();
    }
    List<String> parts = new ArrayList<>();
    for (var image : message.attachments()) {
      String name = image.name() == null ? "" : image.name().strip();
      parts.add(name.isEmpty() ? "[Image]" : "[Image: " + name + "]");
    }
    for (var file : message.files()) {
      String name = file.name() == null ? "" : file.name().strip();
      parts.add(name.isEmpty() ? "[File]" : "[File: " + name + "]");
    }
    return String.join("\n", parts);
  }

  /**
   * 渲染应用层错误块（摘要 → 影响 → 技术详情 → 动作行）。
   *
   * @param error 错误
   * @return 节点
   */
  private Node renderError(ErrorNotice error) {
    String impact = error.impactKey().isBlank()
        ? "" : I18n.get(error.impactKey(), error.impactArgs());
    FErrorBlock block = FErrorBlock.of(I18n.get(error.titleKey(), error.titleArgs()), impact);
    if (error.severity() == ErrorSeverity.WARNING) {
      block.warn(true);
    }
    for (ErrorAction action : error.actions()) {
      FButton button = FButton.of(I18n.get(action.labelKey()), FButton.Variant.DEFAULT)
          .buttonHeight(24);
      button.setOnAction(event -> onErrorAction.accept(action.kind()));
      block.addAction(button);
    }
    return block;
  }

  /**
   * 渲染行内审批块。
   *
   * @param request 请求
   * @return 节点
   */
  private Node renderApproval(ApprovalRequest request) {
    ApprovalView view = new ApprovalView(request)
        .onDecision(option -> onApprovalDecision.accept(request, option))
        .onCancel(() -> onApprovalCancel.accept(request));
    return view;
  }

  /**
   * 没有作者名时的默认称呼（用户消息不显示名称，助手消息用 Agent 名）。
   *
   * @param message 消息
   * @return 名称
   */
  private String defaultAuthor(ChatMessage message) {
    return message.role() == MessageRole.USER ? userDisplayName() : agentDisplayName();
  }

  /**
   * 用户消息身份行使用的显示名：优先设置的别名 / 昵称，未设置时退回 You。
   *
   * @return 显示名
   */
  private String userDisplayName() {
    return userAlias.isBlank() ? I18n.get(I18nKeys.CONVERSATION_YOU) : userAlias;
  }

  /**
   * 消息身份行使用的 Agent 名：优先配置里的 Agent 名称，未设置时退回角色标签。
   *
   * @return 显示名
   */
  private String agentDisplayName() {
    return agentName.isBlank() ? I18n.get(I18nKeys.CONVERSATION_AGENT) : agentName;
  }

  /**
   * 设置当前 Agent 显示名；用于 Agent 消息身份行，用户切换 Agent 后同步更新。
   *
   * @param name 配置中的 Agent 名称；空白表示回退默认角色标签
   */
  public void setAgentName(String name) {
    String next = name == null ? "" : name;
    if (next.equals(agentName)) {
      return;
    }
    agentName = next;
    refreshIdentityLabels();
  }

  /**
   * 设置用户消息身份行显示名（别名 / 昵称）；空串恢复默认 {@code You}。
   *
   * @param alias 显示名；null 或空白表示默认
   */
  public void setUserAlias(String alias) {
    String next = alias == null ? "" : alias.strip();
    if (next.equals(userAlias)) {
      return;
    }
    userAlias = next;
    refreshIdentityLabels();
  }

  /** 已挂出的消息身份行同步改名；未挂出的行重新物化时自然读取新名称。 */
  private void refreshIdentityLabels() {
    String agentShown = agentDisplayName();
    String userShown = userDisplayName();
    for (Row row : rows) {
      if (!(row.node instanceof FMessage view)) {
        continue;
      }
      if (row.item instanceof ChatMessage message && !message.author().isBlank()) {
        continue;
      }
      if (view.role() == FMessage.Role.ASSISTANT) {
        view.name(agentShown);
      } else if (view.role() == FMessage.Role.USER) {
        view.name(userShown);
      }
    }
    if (streamingView != null) {
      streamingView.name(agentShown);
    }
  }
}
