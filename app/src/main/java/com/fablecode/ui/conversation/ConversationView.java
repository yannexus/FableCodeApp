package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FButton;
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
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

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

  /** Jump to latest 按钮直径（逻辑像素）。 */
  static final double JUMP_BUTTON_SIZE = 36;

  /** Jump to latest 箭头边长。 */
  static final double JUMP_ICON_SIZE = 16;

  /** 消息列（限宽 840）。 */
  private final VBox thread = new VBox();

  /**
   * 消息列宿主：ScrollPane 会把内容放在左上角，原型 `.thread{margin:0 auto}` 的水平居中
   * 在 JavaFX 里要靠外面这层 StackPane 才能成立（否则消息列贴着左缘，和输入器不同轴）。
   */
  /**
   * 消息列宿主：ScrollPane 会把内容放在左上角，原型 `.thread{margin:0 auto}` 的水平居中
   * 在 JavaFX 里要靠外面这个 StackPane 才能成立（否则消息列贴着左缘，和输入器不同轴）。
   *
   * <p>位置补偿只在 {@code scroll.layoutChildren()} 里按行锚点做一次；这里不再监听 resize，
   * 两个地方同时改 vvalue 会在同一帧互相覆盖，正是「弹一下又回来」（2026-12-08）。</p>
   */
  private final StackPane holder = new StackPane(thread);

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

  /** 滚动容器。 */
  private final FScrollPane scroll = new FScrollPane() {
    /** 内容重排会由皮肤修正 vvalue；它不是用户上滚，不能因此丢失跟底意图。 */
    @Override
    protected void layoutChildren() {
      boolean previous = programmaticScroll;
      // 无锚点时（首次布局 / 程序化跳转）按比例保住位置；有锚点时按行锚点精确定位。
      double keep = getVvalue();
      // 本次布局开始前的可滚动高度：皮肤在内容变高后会拿它把 vvalue 换算成像素再改写。
      // 锚点要写入「皮肤换算前的比例」，否则会被皮肤的这次换算再挪一次（13~18px 漂移）。
      // 不能用此刻的 content bounds：换子节点后它已经被预排成部分高度，皮肤实际用的是上一轮结果。
      double scrollableBefore = Math.max(0, laidOutContentHeight - getViewportBounds().getHeight());
      programmaticScroll = true;
      scrollLayingOut = true;
      try {
        super.layoutChildren();
        debug("layout before following={0} v={1} anchor={2} restore={3}",
            following, getVvalue(), pendingAnchorIndex, restoreVvalueAfterLayout);
        if (following) {
          setVvalue(getVmax());
        } else {
          boolean anchored = false;
          if (pendingAnchorIndex >= 0 && (isUserScrolling() || userPositioned)) {
            // 只校正「刚发生用户滚动」的帧：程序化跳转直接设 vvalue 的场景必须保留调用方
            // 给的比例，不能被行锚点重新换算。拖动滚动条没有滚轮时间戳，靠 userPositioned 识别。
            // 换过子节点的那一帧皮肤未必已经排完消息列（子节点会停在临时位置），锚点要按
            // 行节点的真实位置算，先单独排一次 thread 子树：只排位置、不 resize。
            if (thread.isManaged() && thread.isVisible() && thread.getWidth() > 0) {
              thread.applyCss();
              thread.layout();
            }
            measureMaterialized();
            // 位置没真的变（只是下方内容变高）时锚点不写 vvalue。
            anchored = applyAnchorOffset(scrollableBefore);
          }
          if (!anchored && restoreVvalueAfterLayout) {
            setVvalue(keep);
          }
          userPositioned = false;
        }
        if (scrollTraceOn()) {
          debug("layout after following={0} v={1} content={2} viewport={3} model={4} offset={5}"
                  + " window={6} materialized={7}",
              following, getVvalue(), contentHeight(), getViewportBounds().getHeight(),
              modelContentHeight(), pixelOffset(), describeWindow(computeWindow()),
              describeSet(materialized, rows.size()));
        }
      } finally {
        scrollLayingOut = false;
        programmaticScroll = previous;
      }
      restoreVvalueAfterLayout = false;
      // 布局收尾后内容高度就稳定了：记下来，下一次 vvalue 变化才能认出「内容变高」。
      observedContentHeight = getContent() == null
          ? 0 : getContent().getBoundsInLocal().getHeight();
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

  /** 当前已物化的行下标；未物化的行由上下占位块撑高。 */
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

  /** 窗口重建后内容高度会变，下一次布局要保留用户当前的 vvalue（像素锚点由后置对账补偿）。 */
  private boolean restoreVvalueAfterLayout;

  /** 最近一次用户滚轮 / 触控板输入的时间戳（{@link System#nanoTime()}）。 */
  private long userScrollNanos = Long.MIN_VALUE / 2;

  /** 最近一次「往上翻」的时刻；皮肤在布局末尾把 vvalue 夹到底部时用它区分用户意图。 */
  private long wheelUpNanos;

  /** 距最近一次用户滚动多久内的事件仍算用户滚动。 */
  private static final long USER_SCROLL_WINDOW_NANOS = 250_000_000L;

  /** 皮肤按旧像素改写 vvalue 时允许的像素差：超过这个量级就是用户自己滚动了。 */
  private static final double SKIN_RESCALE_TOLERANCE_PX = 24;

  /** 上一次 vvalue 变化时看到的内容高度；用来认出「皮肤因内容变高而改写 vvalue」。 */
  private double observedContentHeight = -1;

  /** 行高实测改过模型：占位块高度需要重算（下一帧布局结束后做）。 */
  private boolean modelDirty;

  /**
   * 上一轮 ScrollPane 布局完成时的内容高度。
   *
   * <p>皮肤在内容变高时按「上一轮的可滚动高度」把 vvalue 换算成像素再改写；锚点要写
   * 换算前的比例，必须用这个高度做分母，不能用此刻可能已被预排成部分高度的 bounds。</p>
   */
  private double laidOutContentHeight;

  /**
   * 最近一次 vvalue 变化来自用户（滚轮 / 拖动滚动条 / 直接拖动）。
   *
   * <p>滚轮有时间戳窗口，拖动滚动条没有；窗口重建后都要按行锚点落位，
   * 否则行高实测与估算不一致时视口会落进占位块（表现为整屏空白）。</p>
   */
  private boolean userPositioned;

  /** 记住位置时落点的行索引；行高被修正后按行还原，避免整段回弹。 */
  private int pendingAnchorIndex = -1;

  /** 落点相对该行顶部的偏移。 */
  private double pendingAnchorDelta;

  /** 上一次尝试应用锚点时的行索引、行顶与像素位置；用于识别旧几何锚点。 */
  private int lastAnchorIndex = -1;
  private double lastAnchorTop;
  private double lastAnchorPixel;

  /** 正在按锚点校正位置，避免监听回环。 */
  private boolean restoring;

  /**
   * 滚动诊断开关：手工创建 {@code ~/.fablecode/scroll-trace.on} 即把会话滚动轨迹追加到
   * 同目录 {@code scroll-trace.log}；删掉开关文件立即停止。也可用
   * {@code -Dfablecode.scroll.debug=true} 同时输出到控制台。
   *
   * <p>开关路径每次调用重新解析、重新判断，不需要重启应用；消息列每次布局至少写一行，
   * 视口只剩占位块时另记 {@code BLANK} 与 {@code BLANK repaired}。排查完删掉开关文件即可。</p>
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

  /** ScrollPane 自带布局期间禁止窗口重算，避免在布局过程中改子节点。 */
  private boolean scrollLayingOut;

  /** 少于该行数时全部物化：小列表保留原有节点语义，长历史才窗口化。 */
  private static final int VIRTUALIZE_MIN_ROWS = 24;

  /** 视口上下各多物化的行数，抵消滚动过程中的测量/吸附抖动。 */
  private static final int WINDOW_OVERSCAN_ROWS = 6;

  /**
   * 锚点行位置变化小于该像素数时不动 vvalue。
   *
   * <p>行高实测与估算差一行以内属于正常误差：此时保留像素位置比「保住同一行」更稳，
   * 也不会把调用方设置的比例悄悄改掉。只有整段落错（视口落进占位块，差出上百像素）
   * 才值得重定位。</p>
   */
  private static final double ANCHOR_DRIFT_TOLERANCE_PX = 24;

  /** 锚点行与当前像素偏离超过该值，说明行索引来自换子节点前的旧几何。 */
  private static final double STALE_ANCHOR_TOLERANCE_PX = 1500;

  /** 同一锚点行相邻两帧顶部跳变超过该值，视为旧几何。 */
  private static final double ANCHOR_TOP_STABILITY_PX = 64;

  /** 判定顶部跳变时，视口像素允许的伴随移动。 */
  private static final double ANCHOR_PIXEL_STABILITY_PX = 256;

  /** 锚点允许的逆滚轮方向修正上限；超过它就是在把页面往回拽。 */
  private static final double ANCHOR_OPPOSITE_TOLERANCE_PX = 64;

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
  private static final int HISTORY_BATCH_ITEMS = 8;

  /** 单个脉冲最多创建的行数（消息 + 工具行）；工具多的消息按实际行数计，避免一帧算完整段。 */
  private static final int HISTORY_BATCH_ROWS = 24;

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
    scroll.setFitToWidth(true);

    jumpLatest.getStyleClass().add("fx-jump-latest");
    // 投影交给独立装饰层：按钮自己保留 36×36 的命中区。
    jumpShadow.getStyleClass().add("fx-jump-latest-shadow");
    jumpShadow.setMouseTransparent(true);
    jumpShadow.setMinSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    jumpShadow.setPrefSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    jumpShadow.setMaxSize(JUMP_BUTTON_SIZE, JUMP_BUTTON_SIZE);
    setJumpVisible(false);
    jumpLatest.setOnAction(event -> scrollToLatest());

    getChildren().addAll(scroll, jumpShadow, jumpLatest);
    StackPane.setAlignment(scroll, Pos.CENTER);
    // 图标按钮停在滚动条一侧，避开消息列文字区域。
    StackPane.setAlignment(jumpLatest, Pos.BOTTOM_RIGHT);
    StackPane.setMargin(jumpLatest, new javafx.geometry.Insets(0, 16, 14, 0));
    // 投影层与按钮同位置、同尺寸，只负责画阴影。
    StackPane.setAlignment(jumpShadow, Pos.BOTTOM_RIGHT);
    StackPane.setMargin(jumpShadow, new javafx.geometry.Insets(0, 16, 14, 0));

    // 滚轮 / 触控板属于用户输入：记下时间戳与方向，供 vvalue 监听区分「用户滚动」与
    // 「皮肤在布局中按比例修正 vvalue」，也用于识别「皮肤把 vvalue 夹到底部」的假回底。
    scroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, event -> {
      long now = System.nanoTime();
      userScrollNanos = now;
      if (event.getDeltaY() > 0) {
        wheelUpNanos = now;
      } else if (event.getDeltaY() < 0) {
        wheelUpNanos = 0;
      }
    });
    scroll.vvalueProperty().addListener((obs, oldValue, value) -> {
      boolean wasFollowing = following;
      debug("vvalue {0} -> {1} programmatic={2} following={3}", oldValue, value,
          programmaticScroll, following);
      onScroll(oldValue.doubleValue(), value.doubleValue());
      // 用户拖动 / 程序化跳转后重新计算窗口；跟底时的程序化滚动不改窗口
      // （新内容已在末尾物化），避免在 ScrollPane 布局过程中改子节点。
      if (!following || !wasFollowing) {
        if (!scrollLayingOut) {
          refreshWindow(false);
        }
      }
    });
    holder.layoutBoundsProperty().addListener((obs, oldValue, value) -> {
      debug("holder height {0} -> {1} following={2}", oldValue.getHeight(), value.getHeight(), following);
      // 本轮布局结束后皮肤缓存的旧高度就是新高度，下一轮锚点换算以它为分母。
      laidOutContentHeight = value.getHeight();
      if (!progressiveRender && following && oldValue.getHeight() != value.getHeight()) {
        scrollToBottom();
      }
    });
    scroll.viewportBoundsProperty().addListener((obs, oldValue, value) -> {
      if (!overflowing()) {
        setFollowing(true);
      }
      refreshWindow(false);
    });
    // CSS 在首次 applyCss 后才给出 24px 间距；占位块高度依赖它，变化时必须重算。
    thread.spacingProperty().addListener((obs, oldValue, value) -> refreshWindow(true));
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
  }

  /** 当前活动扫光是否运行（只读，供同包生命周期回归验证）。 */
  boolean isActivityAnimating() {
    return activityShimmer.isRunning();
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
  private void onScroll(double oldValue, double value) {
    if (programmaticScroll) {
      return;
    }
    double viewport = scroll.getViewportBounds().getHeight();
    double content = scroll.getContent() == null
        ? 0 : scroll.getContent().getBoundsInLocal().getHeight();
    double observed = observedContentHeight;
    observedContentHeight = content;
    boolean bottom = atBottom();
    debug("onScroll bottom={0} wheelUp={1} content={2} v={3} observed={4}", bottom,
        recentWheelUp(), content, value, observed);
    if (!recentWheelUp() && observed >= 0 && Math.abs(content - observed) > 0.5) {
      // 内容高度刚变：皮肤会按旧像素把这个旧 vvalue 换算一次，换算后的像素位置与
      // 换算前只差「这一帧的高度变化」级别。用户拖动 / 滚轮会明显偏离这个量级。
      double oldPixel = oldValue * Math.max(0, observed - viewport);
      double newPixel = value * Math.max(0, content - viewport);
      if (Math.abs(newPixel - oldPixel) <= SKIN_RESCALE_TOLERANCE_PX) {
        debug("onScroll ignored: skin rescale after content change");
        return;
      }
    }
    setFollowing(bottom && !recentWheelUp());
    // 记下用户期望的位置：窗口重建 / 行高实测后会按行锚点还原。
    userPositioned = true;
    rememberOffset();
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
      userPositioned = false;
      // 回到跟底后不再按旧锚点落位：底部的正确位置由 vmax 决定。
      pendingAnchorIndex = -1;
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
    jumpLatest.setVisible(visible);
    jumpLatest.setManaged(visible);
    jumpShadow.setVisible(visible);
    jumpShadow.setManaged(visible);
  }

  /**
   * 刷新「Jump to latest」按钮的可见性与未读数。
   */
  private void updateJump() {
    // 位置已经到底但标记仍为 false（布局 / 程序化滚动修正过 vvalue，监听被抑制）：
    // 直接恢复跟底，避免滚动条贴底按钮却一直挂着。
    if (!following && !recentWheelUp() && atBottom()) {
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

  /**
   * 布局结束后的对账：先按真实高度更新缓存并补偿滚动锚点，再修正窗口与置底。
   */
  private void afterLayout() {
    if (!progressiveRender && !threadDetached && !showingEmpty) {
      // 行高实测后把占位块高度对齐模型：不同步的话内容总高会与模型差几百像素，
      // 锚点定位按实际几何找不到落点会退到「最后一行」，滚动反复空白。
      if (modelDirty) {
        modelDirty = false;
        syncGapHeights();
      }
      // 视口只剩占位块（滚动空白）：先记一条诊断，再补物化；下一帧按新布局重新对账。
      if (scrollTraceOn() && viewportShowsNoRow()) {
        debug("BLANK viewport shows no row: v={0} offset={1} content={2} model={3} gaps={4}",
            scroll.getVvalue(), pixelOffset(), contentHeight(), modelContentHeight(),
            describeGapsUnderViewport());
      }
      if (repairBlankViewport()) {
        return;
      }
      refreshWindow(false);
    }
    applyStick();
    restoreVvalueAfterLayout = false;
    // 位置已经在布局内按行锚点校正过；这里只同步锚点，绝不再改 vvalue——
    // 两套补偿（delta 与锚点）在同一帧互相覆盖过，就是「弹一下又回来」（2026-12-08）。
    if (!following) {
      rememberOffset();
    }
  }

  /** 当前列表是否需要窗口化（小列表与自定义内容全部物化）。 */
  private boolean isVirtualized() {
    return virtualizationEnabled && !showingEmpty && rows.size() > VIRTUALIZE_MIN_ROWS;
  }

  /**
   * 按滚动偏移物化视口附近的行；窗口集合不变时不做任何重建。
   *
   * @param force true 表示即使窗口集合相同也重新落一次子节点
   */
  private void refreshWindow(boolean force) {
    if (inWindowUpdate || showingEmpty || threadDetached) {
      return;
    }
    if (rows.isEmpty()) {
      if (force) {
        materializeAll();
      }
      return;
    }
    if (!isVirtualized()) {
      if (force || !allMaterialized) {
        materializeAll();
      }
      return;
    }
    BitSet desired = computeWindow();
    if (force || !desired.equals(materialized)) {
      rebuildChildren(desired);
    }
  }

  /** 计算当前视口应物化的行下标：可见范围 + 上下缓冲 + 固定在尾部的实时行。 */
  private BitSet computeWindow() {
    int size = rows.size();
    BitSet desired = new BitSet(size);
    double viewport = scroll.getViewportBounds().getHeight();
    double offset = currentOffsetPx();
    double spacing = Math.max(0, thread.getSpacing());
    double top = thread.getInsets().getTop();
    int first = size - 1;
    int last = size - 1;
    boolean firstFound = false;
    boolean lastFound = false;
    for (int index = 0; index < size; index++) {
      double bottom = top + heightOf(rows.get(index));
      if (!firstFound && bottom >= offset) {
        first = index;
        firstFound = true;
      }
      if (top <= offset + viewport) {
        last = index;
        lastFound = true;
      }
      top = bottom + spacing;
    }
    if (!firstFound) {
      first = size - 1;
    }
    if (!lastFound) {
      last = size - 1;
    }
    if (last < first) {
      last = first;
    }
    desired.set(Math.max(0, first - WINDOW_OVERSCAN_ROWS),
        Math.min(size, last + WINDOW_OVERSCAN_ROWS + 1));
    for (int index = 0; index < size; index++) {
      Row row = rows.get(index);
      // 流式消息 / 实时工具段 / 待处理请求必须始终有节点，更新逻辑只认原节点；
      // 自定义节点也始终保留（调用方无法按模型重建）。
      if (row.always
          || row.item instanceof ApprovalRequest
          || row.item instanceof QuestionRequest
          || (row.node != null && (row.node == streamingView
          || row.node == toolSegmentView || row.node == approvalNode || row.node == questionNode))) {
        desired.set(index);
      }
    }
    int covered = coverViewport(desired, offset, viewport);
    if (covered > 0 && scrollTraceOn()) {
      debug("window repaired: {0} rows under the viewport were in gaps (offset={1})",
          covered, offset);
    }
    return pinSelectionRows(desired);
  }

  /**
   * 安全网：视口实际压到的行必须在窗口里。
   *
   * <p>{@link #computeWindow()} 的模型挑选与真实布局偶有偏差（行高实测、内容高度在布局中
   * 变化），偏差大到整块时视口只剩占位块，就是「滚动过程中一片空白」。这里按实际子节点
   * 几何把与视口相交的占位块里的行补进窗口——与模型挑选结果取并集，两套坐标哪一套偏了
   * 都不会留下空白。</p>
   *
   * @param desired        模型挑选出的窗口
   * @param offset         视口顶部的内容坐标
   * @param viewportHeight 视口高度
   * @return 补进来的行数
   */
  private int coverViewport(BitSet desired, double offset, double viewportHeight) {
    if (!threadLaidOut() || viewportHeight <= 0) {
      return 0;
    }
    double bottom = offset + viewportHeight;
    double spacing = Math.max(0, thread.getSpacing());
    int added = 0;
    int walk = 0;
    for (Node child : thread.getChildren()) {
      if (child == activityRow) {
        continue;
      }
      int from = walk;
      int to = walk + 1;
      boolean gap = child.getUserData() instanceof int[];
      if (gap) {
        int[] range = (int[]) child.getUserData();
        from = range[0];
        to = range[1];
      }
      if (to <= from) {
        continue;
      }
      walk = to;
      javafx.geometry.Bounds bounds = child.getBoundsInParent();
      if (bounds.getMaxY() <= offset || bounds.getMinY() >= bottom) {
        continue;
      }
      if (!gap) {
        // 这一块本身就是真实行节点，视口在这里有内容。
        continue;
      }
      double top = bounds.getMinY();
      for (int index = from; index < to && index < rows.size(); index++) {
        double height = heightOf(rows.get(index));
        if (top + height > offset && top < bottom && !desired.get(index)) {
          desired.set(index);
          added++;
        }
        top += height + spacing;
      }
    }
    return added;
  }

  /** 视口范围内是否只有占位块、没有任何真实行节点（滚动空白的判定，按场景坐标）。 */
  private boolean viewportShowsNoRow() {
    if (!threadGeometryReady()) {
      return false;
    }
    javafx.geometry.Bounds view = viewportSceneBounds();
    if (view == null) {
      return false;
    }
    for (Node child : thread.getChildren()) {
      if (child == activityRow || child.getUserData() instanceof int[]) {
        continue;
      }
      javafx.geometry.Bounds bounds = child.localToScene(child.getBoundsInLocal());
      if (bounds.getMaxY() > view.getMinY() && bounds.getMinY() < view.getMaxY()) {
        return false;
      }
    }
    return true;
  }

  /** 视口在场景坐标里的矩形；条件不足时返回 null。 */
  private javafx.geometry.Bounds viewportSceneBounds() {
    if (scroll.getScene() == null || scroll.getWidth() <= 0 || scroll.getHeight() <= 0) {
      return null;
    }
    return scroll.localToScene(
        new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
  }

  /** 消息列的子节点是否已经排过版（新建节点高度为 0 时，场景坐标还不可信）。 */
  private boolean threadGeometryReady() {
    if (!threadLaidOut()) {
      return false;
    }
    for (Node child : thread.getChildren()) {
      if (child != activityRow && child.getBoundsInLocal().getHeight() > 0) {
        return true;
      }
    }
    return false;
  }

  /**
   * 布局结束后兜底：视口只剩占位块时，把视口下的行补进窗口。
   *
   * <p>窗口挑选与内容高度簿记在极端情况下会同时偏掉，整屏落在占位块上。这里按场景坐标
   * （与 vvalue、内容高度都无关）找出视口实际压到的占位块并把行物化；内容重新排版后
   * 内容高度与像素偏移恢复一致，下一轮刷新自然稳定，不会再被模型窗口拉回去。</p>
   *
   * @return true 表示做了修复（调用方本帧不再做其它对账）
   */
  private boolean repairBlankViewport() {
    if (inWindowUpdate || scrollLayingOut || showingEmpty || threadDetached
        || !threadGeometryReady()) {
      return false;
    }
    javafx.geometry.Bounds view = viewportSceneBounds();
    if (view == null) {
      return false;
    }
    BitSet desired = (BitSet) materialized.clone();
    double spacing = Math.max(0, thread.getSpacing());
    int added = 0;
    int walk = 0;
    for (Node child : thread.getChildren()) {
      if (child == activityRow) {
        continue;
      }
      int from = walk;
      int to = walk + 1;
      boolean gap = child.getUserData() instanceof int[];
      if (gap) {
        int[] range = (int[]) child.getUserData();
        from = range[0];
        to = range[1];
      }
      if (to <= from) {
        continue;
      }
      walk = to;
      if (!gap) {
        continue;
      }
      javafx.geometry.Bounds bounds = child.localToScene(child.getBoundsInLocal());
      if (bounds.getMaxY() <= view.getMinY() || bounds.getMinY() >= view.getMaxY()) {
        continue;
      }
      double top = bounds.getMinY();
      for (int index = from; index < to && index < rows.size(); index++) {
        double height = heightOf(rows.get(index));
        if (top + height > view.getMinY() && top < view.getMaxY() && !desired.get(index)) {
          desired.set(index);
          added++;
        }
        top += height + spacing;
      }
    }
    if (added <= 0) {
      return false;
    }
    debug("BLANK repaired: {0} rows under the viewport were gaps; v={1} content={2} model={3}",
        added, scroll.getVvalue(), contentHeight(), modelContentHeight());
    rebuildChildren(desired);
    return true;
  }

  /** 诊断用：视口下占位块覆盖的行区间（形如 {@code 12..40}，按场景坐标）。 */
  private String describeGapsUnderViewport() {
    javafx.geometry.Bounds view = viewportSceneBounds();
    if (view == null) {
      return "unknown";
    }
    StringBuilder out = new StringBuilder();
    int walk = 0;
    for (Node child : thread.getChildren()) {
      if (child == activityRow) {
        continue;
      }
      int from = walk;
      int to = walk + 1;
      boolean gap = child.getUserData() instanceof int[];
      if (gap) {
        int[] range = (int[]) child.getUserData();
        from = range[0];
        to = range[1];
      }
      if (to <= from) {
        continue;
      }
      walk = to;
      if (!gap) {
        continue;
      }
      javafx.geometry.Bounds bounds = child.localToScene(child.getBoundsInLocal());
      if (bounds.getMaxY() <= view.getMinY() || bounds.getMinY() >= view.getMaxY()) {
        continue;
      }
      if (out.length() > 0) {
        out.append(',');
      }
      out.append(from).append("..").append(to - 1);
    }
    return out.length() == 0 ? "none" : out.toString();
  }

  /** 诊断用：已物化集合的行区间与数量。 */
  private static String describeSet(BitSet set, int size) {
    if (set.isEmpty()) {
      return "empty/0";
    }
    return set.nextSetBit(0) + ".." + (set.length() - 1)
        + " (" + set.cardinality() + "/" + size + ")";
  }

  /** 诊断用：窗口集合的行区间与数量。 */
  private String describeWindow(BitSet window) {
    return describeSet(window, rows.size());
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
      thread.getChildren().setAll(children);
      materialized.clear();
      materialized.set(0, rows.size());
      allMaterialized = true;
    } finally {
      inWindowUpdate = false;
    }
  }

  /**
   * 按目标窗口重建消息列：窗口外的行回收成占位块，节点按模型懒创建。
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
      int index = 0;
      while (index < rows.size()) {
        if (desired.get(index)) {
          Node node = ensureNode(rows.get(index));
          if (node != null) {
            children.add(node);
          }
          index++;
        } else {
          int end = index;
          while (end < rows.size() && !desired.get(end)) {
            end++;
          }
          children.add(makeGap(index, end));
          index = end;
        }
      }
      appendActivity(children);
      thread.getChildren().setAll(children);
      restoreVvalueAfterLayout = true;
      materialized.clear();
      materialized.or(desired);
      allMaterialized = false;
    } finally {
      inWindowUpdate = false;
    }
  }

  /** 为一段未物化的行建占位块：包含行高与其间间距，但两端间距由 VBox 自己提供。 */
  private Region makeGap(int from, int to) {
    double height = gapHeight(from, to);
    Region gap = new Region();
    gap.getStyleClass().add("fx-thread-gap");
    gap.setMouseTransparent(true);
    gap.setMaxWidth(Double.MAX_VALUE);
    gap.setMinHeight(height);
    gap.setPrefHeight(height);
    gap.setMaxHeight(height);
    // 记录这段占位覆盖的行区间：行顶 / 行定位按实际子节点几何计算，模型只用于块内部累加。
    gap.setUserData(new int[] {from, to});
    return gap;
  }

  /** 一段占位块应有的高度：块内各行模型高度 + 块内行距（两端行距由 VBox 提供）。 */
  private double gapHeight(int from, int to) {
    double height = 0;
    for (int index = from; index < to && index < rows.size(); index++) {
      height += heightOf(rows.get(index));
    }
    if (to - from > 1) {
      height += (to - from - 1) * Math.max(0, thread.getSpacing());
    }
    return height;
  }

  /**
   * 把已建好的占位块高度重新对齐到模型。
   *
   * <p>行高实测会让模型变高 / 变矮，但占位块是建的时候一次性算好的；不同步的话内容总高
   * 会与模型差出几百像素——锚点的行定位按实际几何找不到落点就退到「最后一行」，
   * 每帧把视口拽向底部或拽离目标，滚动反复空白（2026-12-09 日志：`anchor=518` 223 次、
   * `content=82,777 model=82,543`）。这里只改高度、不重建子节点，窗口与节点身份不变。</p>
   */
  private void syncGapHeights() {
    if (thread.getChildren().isEmpty()) {
      return;
    }
    int adjusted = 0;
    for (Node child : thread.getChildren()) {
      if (child == activityRow || !(child.getUserData() instanceof int[] range)) {
        continue;
      }
      int from = range[0];
      int to = range[1];
      if (!(child instanceof Region gap)) {
        continue;
      }
      double height = gapHeight(from, to);
      if (Math.abs(gap.getPrefHeight() - height) > 0.5) {
        debug("gap {0}..{1} {2} -> {3}", from, to, gap.getPrefHeight(), height);
        gap.setMinHeight(height);
        gap.setPrefHeight(height);
        gap.setMaxHeight(height);
        adjusted++;
      }
    }
    if (adjusted > 0) {
      debug("syncGaps adjusted={0} content={1} model={2}",
          adjusted, contentHeight(), modelContentHeight());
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
      if (!isVirtualized()) {
        int index = thread.getChildren().indexOf(oldNode);
        if (index >= 0) {
          thread.getChildren().set(index, node);
        } else {
          appendThread(node);
        }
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

  /** 当前滚动偏移（像素）；跟底时直接按模型末尾计算，不依赖尚未完成的布局。 */
  private double currentOffsetPx() {
    double viewport = scroll.getViewportBounds().getHeight();
    if (following && !progressiveRender) {
      return Math.max(0, modelContentHeight() - viewport);
    }
    double content = scroll.getContent() == null
        ? 0 : scroll.getContent().getBoundsInLocal().getHeight();
    return scroll.getVvalue() * Math.max(0, content - viewport);
  }

  /**
   * 当前像素滚动位置（按已布局的内容高度换算）。
   *
   * @return 距内容顶部的像素偏移
   */
  private double pixelOffset() {
    return scroll.getVvalue() * scrollablePx();
  }

  /** 当前可滚动的像素高度（内容高度 − 视口高度）。 */
  private double scrollablePx() {
    double viewport = scroll.getViewportBounds().getHeight();
    double content = scroll.getContent() == null
        ? 0 : scroll.getContent().getBoundsInLocal().getHeight();
    return Math.max(0, content - viewport);
  }

  /**
   * 记住用户当前位置：行索引 + 行内偏移，行高被修正后仍能回到同一行。
   */
  private void rememberOffset() {
    if (following || rows.isEmpty()) {
      pendingAnchorIndex = -1;
      return;
    }
    double offset = pixelOffset();
    int index = rowIndexAt(offset);
    if (index < 0) {
      pendingAnchorIndex = -1;
      return;
    }
    double height = Math.max(1, actualHeightOf(rows.get(index)));
    pendingAnchorIndex = index;
    pendingAnchorDelta = Math.max(0, Math.min(height, offset - rowTop(index)));
  }

  /** 行的实际占位高度：已物化用节点实测，未物化用模型/估算。 */
  private double actualHeightOf(Row row) {
    if (row.node != null) {
      double measured = row.node.getLayoutBounds().getHeight();
      if (measured > 0) {
        return measured;
      }
    }
    return heightOf(row);
  }

  /** 消息列是否已经真正布局过（子节点有实际高度可读）。 */
  private boolean threadLaidOut() {
    return thread.getHeight() > 0 && !thread.getChildren().isEmpty();
  }

  /**
   * 行在内容坐标里的实际顶部（含消息列上内边距）。
   *
   * <p>已物化的行直接读节点的 {@code boundsInParent}；落在占位块里的行用「占位块顶部 +
   * 块内模型高度累加」。占位块的高度本身就是按同一套模型高度建的，块内累加与它的布局
   * 严格同构，所以两种行拿到的是同一套坐标。消息列尚未布局时退回纯模型坐标（{@link #topOf}）。</p>
   *
   * @param index 行下标
   * @return 内容坐标里的行顶部
   */
  private double rowTop(int index) {
    if (index < 0 || index >= rows.size()) {
      return 0;
    }
    if (!threadLaidOut()) {
      return topOf(index);
    }
    double spacing = Math.max(0, thread.getSpacing());
    int walk = 0;
    for (Node child : thread.getChildren()) {
      if (child == activityRow) {
        continue;
      }
      int from = walk;
      int to = walk + 1;
      if (child.getUserData() instanceof int[] range) {
        from = range[0];
        to = range[1];
      }
      if (to <= from) {
        continue;
      }
      walk = to;
      if (index < to) {
        double top = child.getBoundsInParent().getMinY();
        for (int i = from; i < index; i++) {
          top += heightOf(rows.get(i)) + spacing;
        }
        return top;
      }
    }
    return topOf(index);
  }

  /**
   * 内容坐标 {@code offset} 落在哪一行。
   *
   * <p>按实际子节点顺序查找：命中行节点直接返回；命中占位块则用块内模型高度累加。
   * 视口落在两行之间的间距里时归到下一行（视口顶部看到的第一行）。
   * 消息列尚未布局时退回模型坐标查找（{@link #indexFromModel}）。</p>
   *
   * @param offset 内容坐标
   * @return 行下标；没有行时返回 -1
   */
  private int rowIndexAt(double offset) {
    int size = rows.size();
    if (size == 0) {
      return -1;
    }
    if (!threadLaidOut()) {
      return indexFromModel(offset);
    }
    double spacing = Math.max(0, thread.getSpacing());
    int walk = 0;
    for (Node child : thread.getChildren()) {
      if (child == activityRow) {
        continue;
      }
      int from = walk;
      int to = walk + 1;
      boolean gap = child.getUserData() instanceof int[];
      if (gap) {
        int[] range = (int[]) child.getUserData();
        from = range[0];
        to = range[1];
      }
      if (to <= from) {
        continue;
      }
      walk = to;
      javafx.geometry.Bounds bounds = child.getBoundsInParent();
      if (offset < bounds.getMinY()) {
        // 落在上一块与本块之间的间距：归到本块首行。
        return Math.max(0, from);
      }
      if (offset < bounds.getMaxY()) {
        if (!gap) {
          return from;
        }
        double top = bounds.getMinY();
        for (int i = from; i < to; i++) {
          double height = heightOf(rows.get(i));
          if (offset < top + height || i == to - 1) {
            return i;
          }
          top += height + spacing;
        }
        return to - 1;
      }
    }
    return size - 1;
  }

  /** 按模型坐标定位行（消息列尚未布局时的兜底）。 */
  private int indexFromModel(double offset) {
    double spacing = Math.max(0, thread.getSpacing());
    double top = thread.getInsets().getTop();
    for (int index = 0; index < rows.size(); index++) {
      double height = actualHeightOf(rows.get(index));
      if (offset < top + height + spacing || index == rows.size() - 1) {
        return index;
      }
      top += height + spacing;
    }
    return rows.size() - 1;
  }

  /** 按行锚点把视口放回用户滚动到的位置；皮肤在布局末尾改写 vvalue 后靠这里兜底。 */
  /** 测试用：模拟布局后脉冲回调（真实运行由 Scene 的 post-layout 监听触发）。 */
  void runAfterLayoutForTest() {
    afterLayout();
  }

  /** 某一行顶部的模型坐标。 */
  private double topOf(int index) {
    double spacing = Math.max(0, thread.getSpacing());
    double top = thread.getInsets().getTop();
    for (int i = 0; i < index && i < rows.size(); i++) {
      top += heightOf(rows.get(i)) + spacing;
    }
    return top;
  }

  /** 行高：已测量值优先，否则用估算值。 */
  private double heightOf(Row row) {
    return row.height > 0 ? row.height : Math.max(24, row.estimate);
  }

  /** 把已物化节点的实测高度写回模型；返回是否有变化。
   *
   * @return true 表示有行高被更新
   */
  private boolean measureMaterialized() {
    boolean changed = false;
    for (int index = materialized.nextSetBit(0); index >= 0 && index < rows.size();
         index = materialized.nextSetBit(index + 1)) {
      Row row = rows.get(index);
      if (row.node == null) {
        continue;
      }
      double measured = row.node.getLayoutBounds().getHeight();
      if (measured <= 0) {
        continue;
      }
      if (Math.abs(measured - row.height) > 0.5) {
        row.height = measured;
        changed = true;
      }
    }
    if (changed) {
      // 记一笔：占位块是用旧高度建的，下一帧布局结束后必须按新模型重算（见 syncGapHeights）。
      modelDirty = true;
    }
    return changed;
  }

  /**
   * 按「行索引 + 行内偏移」把锚点行放回同样的像素位置。
   *
   * <p>行高实测与估算不一致时，窗口重建会改变行在内容坐标里的位置；这里只在
   * 「锚点行实际的像素位置真的变了」的帧改写 vvalue。位置没变就不碰它——否则只是
   * 下方内容变高、皮肤按比例修正 vvalue 的正常行为会被当成漂移，调用方设置的位置
   * 也会被悄悄挪走（2026-12-09 的 13~18px 漂移）。</p>
   *
   * <p>写入的是以 {@code basisScrollable}（本次布局开始前的可滚动高度）为分母的比例：
   * 皮肤在内容变高后会拿这个旧高度把 vvalue 换算成像素、再按新高度改写一次，
   * 用旧分母写才能让最终像素正好落在 {@code target}，否则会被它再挪十几像素。</p>
   *
   * @param basisScrollable 皮肤本次布局使用的旧可滚动高度
   * @return true 表示确实改写了 vvalue
   */
  private boolean applyAnchorOffset(double basisScrollable) {
    if (following || pendingAnchorIndex < 0 || pendingAnchorIndex >= rows.size()) {
      return false;
    }
    double scrollable = scrollablePx();
    if (scrollable <= 1) {
      return false;
    }
    double top = rowTop(pendingAnchorIndex);
    double target = Math.max(0, Math.min(scrollable, top + pendingAnchorDelta));
    if (SCROLL_DEBUG) {
      debug("anchor index={0} top={1} delta={2} target={3} pixel={4} scrollable={5} basis={6}",
          pendingAnchorIndex, top, pendingAnchorDelta, target,
          pixelOffset(), scrollable, basisScrollable);
    }
    double pixel = pixelOffset();
    // 锚点行是换子节点前记的：重建后同一行可能已经跑到视口上方或下方几千像素。
    // 这时 target 与当前像素不可能只差一次滚轮，继续写 vvalue 就是整段跳页。
    if (Math.abs(target - pixel) > STALE_ANCHOR_TOLERANCE_PX) {
      pendingAnchorIndex = -1;
      return false;
    }
    // 锚点绝不允许把页面向滚轮的反方向拽：旧行索引一旦失效，这一拽就是肉眼看到的
    // 「弹一下又回来」，一格滚轮等于没翻。判断依据是同一行的顶部在相邻两帧里突然
    // 挪动，而视口像素几乎没动——说明这个索引来自换子节点前的旧几何。
    boolean unstable = pendingAnchorIndex == lastAnchorIndex
        && Math.abs(top - lastAnchorTop) > ANCHOR_TOP_STABILITY_PX
        && Math.abs(pixel - lastAnchorPixel) <= ANCHOR_PIXEL_STABILITY_PX;
    lastAnchorIndex = pendingAnchorIndex;
    lastAnchorTop = top;
    lastAnchorPixel = pixel;
    if (unstable) {
      pendingAnchorIndex = -1;
      return false;
    }
    if (Math.abs(target - pixel) <= ANCHOR_DRIFT_TOLERANCE_PX) {
      return false;
    }
    if (isUserScrolling() && recentWheelUp() && target - pixel > ANCHOR_OPPOSITE_TOLERANCE_PX) {
      return false;
    }
    if (isUserScrolling() && !recentWheelUp() && pixel - target > ANCHOR_OPPOSITE_TOLERANCE_PX) {
      return false;
    }
    double basis = basisScrollable > 1 ? basisScrollable : scrollable;
    programmaticScroll = true;
    try {
      scroll.setVvalue(Math.max(0, Math.min(1, target / basis)));
    } catch (RuntimeException ignored) {
      // 窗口关闭或尚未布局时忽略。
      return false;
    } finally {
      programmaticScroll = false;
    }
    return true;
  }

  /** 按当前可滚动高度应用锚点（布局脉冲之后调用，内容高度已是最终值）。 */
  private boolean applyAnchorOffset() {
    return applyAnchorOffset(scrollablePx());
  }

  /** 当前物化的行数（窗口化回归验证用）。 */
  int materializedItemCount() {
    return materialized.cardinality();
  }

  /** 模型内容高度（窗口化回归验证用）。 */
  double modelContentHeightForTest() {
    return modelContentHeight();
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
    // 小列表全部物化，长历史只把视口附近挂进场景，其余高度由占位块表达。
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
      streamingView = FMessage.assistant(I18n.get(I18nKeys.CONVERSATION_AGENT), time);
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
    FMessage view = message.role() == MessageRole.USER
        ? FMessage.user(author, message.time())
        : FMessage.assistant(author, message.time());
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
    return view;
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
    return message.role() == MessageRole.USER
        ? I18n.get(I18nKeys.CONVERSATION_YOU)
        : I18n.get(I18nKeys.CONVERSATION_AGENT);
  }
}
