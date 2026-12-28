package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.attachment.ClipboardImages;
import com.fablecode.attachment.ComposerPayload;
import com.fablecode.attachment.FileAttachment;
import com.fablecode.attachment.FileAttachments;
import com.fablecode.attachment.ImageAttachment;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.session.SessionMode;
import com.fablecode.session.SessionThoughtLevel;
import com.fablecode.settings.KeyBinding;
import com.fablecode.settings.KeyBindings;
import com.fableui.ui.components.FButton;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.components.FFileChip;
import com.fablecode.ui.components.FImageThumb;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.PopoverItem;
import com.fableui.ui.components.FTextArea;
import com.fableui.ui.components.FTextShimmer;
import com.fableui.ui.components.FTooltip;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.conversation.ApprovalOption;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ApprovalResult;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ConversationView;
import com.fablecode.ui.conversation.ErrorActionKind;
import com.fablecode.ui.conversation.MessageRole;
import com.fablecode.ui.conversation.QuestionRequest;
import com.fablecode.ui.conversation.QuestionResult;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.AgentActivity;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongConsumer;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.stage.FileChooser;

/**
 * 会话页签：状态头 + 会话正文 + 输入器（原型 {@code .session-head} / {@code .chat-view} / {@code .composer}）。
 *
 * <p>
 * 视图只呈现传入的展示模型；发送、取消、审批应答都通过回调交给应用层。预览场景下回调为空实现，
 * 生产接线时替换成真实会话服务即可。
 * </p>
 */
public final class SessionPane extends VBox {

  /** 上下文告警阈值：占用达到 80% 时环与数字改用 warning 色。 */
  private static final double CONTEXT_WARN_RATIO = 0.8;

  /** 上下文进度环直径；与 11px 文字同高。 */
  private static final double CONTEXT_RING_SIZE = 14;

  /** warning 伪类：上下文占用达到告警阈值。 */
  private static final PseudoClass CONTEXT_WARN = PseudoClass.getPseudoClass("warn");

  /** 队列条单行高度；最多同时显示 3 行，更多在条内滚动。 */
  private static final double QUEUE_ROW_HEIGHT = 28;

  /** 队列条可见行数上限。 */
  private static final int QUEUE_VISIBLE_ROWS = 3;

  /** 会话标题。 */
  private final Label titleLabel = new Label();

  /** 状态点（只表达健康度，不再配 Agent 状态文案）。 */
  private final Region statusDot = new Region();

  /** 会话头 Agent 名：状态短语由底部活动行表达，这里不再拼 Working / Ready。 */
  private final Label metaLabel = new Label();

  /** 详情按钮。 */
  private final FButton detailsButton;

  /** 待审批跳转。 */
  private final FButton approvalJump;

  /** 待提问跳转。 */
  private final FButton questionJump;

  /** 会话正文。 */
  private final ConversationView conversation = new ConversationView();

  /** 输入区。 */
  private final FTextArea input = new FTextArea();

  /** 键位绑定：内置默认 JSON + 用户 key_set.json 覆盖。 */
  private KeyBindings keyBindings = KeyBindings.defaults();

  /** 已粘贴、尚未发送的图片（顺序即发送顺序）。 */
  private final ObservableList<ImageAttachment> pendingImages = FXCollections.observableArrayList();

  /** 已附着、尚未发送的文件引用（顺序即发送顺序）。 */
  private final ObservableList<FileAttachment> pendingFiles = FXCollections.observableArrayList();

  /** 待发送附件条：图片缩略图在前，文件 chip 在后。 */
  private final FlowPane attachmentStrip = new FlowPane();

  /** 待发送引用消息原件：以卡片形式展示在输入框上方，发送时转成 Markdown 引用块。 */
  private final ObservableList<String> pendingQuotes = FXCollections.observableArrayList();

  /** 引用消息卡片容器：无引用时整条收起。 */
  private final VBox quoteStrip = new VBox();

  /** 附件按钮：打开文件选择器。 */
  private final FButton attach = FButton.iconOnly(
      FIcon.of(LucideIcon.Glyph.PAPERCLIP, "fx-composer-attach-icon"));

  /** 拖拽文件进入输入器时的覆盖层。 */
  private final StackPane dropOverlay = new StackPane();

  /** 拖拽覆盖层提示文字。 */
  private final Label dropHint = new Label(I18n.get(I18nKeys.UI_FILE_DROP_HINT));

  /** 当前 Agent 是否声明支持图片提示词（ACP 默认 false）。 */
  private boolean imageAttachmentsSupported;

  /** 当前 Agent 是否接受 {@code resource_link} 文件引用（默认 true，握手后按 Agent 收紧）。 */
  private boolean fileAttachmentsSupported = true;

  /** 当前 Agent 是否只接受会话工作目录内的文件（doubao）；为 true 时工作区外文件在添加阶段就拒绝。 */
  private boolean fileAttachmentsCwdOnly;

  /** 图片接收失败回调（参数是 i18n key）。 */
  private Consumer<String> onImageError = key -> {
  };

  /** 文件接收失败回调（i18n key + 格式化参数）。 */
  private BiConsumer<String, Object[]> onAttachmentError = (key, args) -> {
  };

  /** Agent 选择器。 */
  private final FButton agentChip = new FButton();

  /** Agent 模式选择器。 */
  private final FButton modeChip = new FButton();

  /** 模型选择器：与 Agent / 模式共用 .fx-chip-button，不另造组件。 */
  private final FButton modelChip = new FButton();

  /** 模型选择浮层。 */
  private final FPopover modelPopover = new FPopover();

  /** 思考强度选择器；Agent 未声明 thought_level 时整枚隐藏。 */
  private final FButton effortChip = new FButton();

  /** 思考强度浮层。 */
  private final FPopover effortPopover = new FPopover();

  /** Agent 为当前模型声明的思考强度；空列表表示该模型不支持。 */
  private List<SessionThoughtLevel> availableThoughtLevels = List.of();

  /** Agent 最后确认的思考强度值。 */
  private String currentThoughtLevel = "";

  /** 思考强度确认前锁定芯片与发送。 */
  private boolean effortChangePending;

  /** 用户选择思考强度动作；值保持 Agent 原文。 */
  private Consumer<String> onThoughtLevelSelected = value -> {};

  /** 注册思考强度切换回调。 */
  public void setOnThoughtLevelSelected(Consumer<String> handler) {
    onThoughtLevelSelected = handler == null ? value -> {} : handler;
  }

  /** 当前模型 id（不翻译，来自 Agent 声明）；未连接时为空串，芯片隐藏。 */
  private String modelName = "";

  /** 可选模型；由服务层从 session/new 的 configOptions 注入，预览由 fixture 注入。 */
  private List<String> modelOptions = List.of();

  /** 用户选择模型动作；服务回填不触发，防止循环请求。 */
  private Consumer<String> onModelSelected = model -> {};

  /** 注册真实模型切换回调。 */
  public void setOnModelSelected(Consumer<String> handler) {
    onModelSelected = handler == null ? model -> {} : handler;
  }

  /** 发送按钮。 */
  private final FButton send = FButton.of(I18n.get(I18nKeys.UI_CHAT_SEND), FButton.Variant.PRIMARY)
      .icon(FIcon.of(LucideIcon.Glyph.ARROW_UP, "fx-send-icon"))
      .buttonHeight(30);

  /** 运行中把草稿加入待发送队列（普通样式，与危险样式的 Stop 并排）。 */
  private final FButton queueButton = FButton.of(I18n.get(I18nKeys.UI_COMPOSER_QUEUE),
          FButton.Variant.DEFAULT)
      .icon(FIcon.of(LucideIcon.Glyph.ARROW_UP, "fx-queue-icon"))
      .buttonHeight(30);

  /** 停止按钮。 */
  private final FButton stop = FButton.of(I18n.get(I18nKeys.UI_CHAT_STOP), FButton.Variant.DANGER)
      .icon(FIcon.of(LucideIcon.Glyph.SQUARE, "fx-stop-icon"))
      .buttonHeight(30);

  /**
   * 队列条的一条展示快照。
   *
   * @param id     队列内唯一 id（删除 / 取回编辑都用它，不依赖文本）
   * @param text   单行摘要
   * @param images 图片附件数
   * @param files  文件引用数
   */
  public record QueuedPrompt(long id, String text, int images, int files) {
  }

  /** 队列条容器：输入框上方、待发送附件条之上。 */
  private final VBox queuePanel = new VBox(4);

  /** 队列标题行：Queued N + Send queue / Clear。 */
  private final FFlex queueHeader = FFlex.row().gap(8).align(FFlex.Align.CENTER);

  /** 队列标题文字。 */
  private final Label queueTitle = new Label();

  /** 暂停后恢复队列。 */
  private final FButton queueResume = FButton.of(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_SEND),
      FButton.Variant.BARE).buttonHeight(22);

  /** 清空队列。 */
  private final FButton queueClear = FButton.of(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_CLEAR),
      FButton.Variant.BARE).buttonHeight(22);

  /** 队列条目容器。 */
  private final VBox queueRows = new VBox(2);

  /** 队列条目滚动区：超过 3 条时内部滚动，不占输入框高度预算。 */
  private final ScrollPane queueScroll = new ScrollPane(queueRows);

  /** 队列是否已满：Queue 按钮禁用并给 tooltip。 */
  private boolean queueFull;

  /** 入队回调：返回 true 表示控制器接收了载荷，输入器才清空草稿。 */
  private Function<ComposerPayload, Boolean> onQueue = payload -> false;

  /** 从队列删除一条。 */
  private LongConsumer onQueueRemove = id -> {
  };

  /** 点队列条目取回输入框继续编辑。 */
  private LongConsumer onQueueEdit = id -> {
  };

  /** 立即打断当前回合并发送该条队列消息。 */
  private LongConsumer onQueueForce = id -> {
  };

  /** 清空队列。 */
  private Runnable onQueueClear = () -> {
  };

  /** 暂停后恢复队列。 */
  private Runnable onQueueResume = () -> {
  };

  /** 当前状态。 */
  private SessionState state = SessionState.IDLE;

  /**
   * 是否正在回放历史会话。
   *
   * <p>回放期间数据仍在陆续到达，不能当作「运行中的任务」：显示可用的发送位但禁用，
   * 不提供 Stop（此时点击 Stop 也不会生效）。</p>
   */
  private boolean restoring;

  /** 是否已经选定工作区；便携版首次启动为空工作区，此时不能发送。 */
  private boolean workspaceReady = true;

  /** 状态变化回调（状态栏用）。 */
  private Runnable onStateChanged = () -> {
  };

  /** 会话元数据变化回调（左栏列表就地同步 agent / 状态用）。 */
  private Runnable onSessionMetaChanged = () -> {
  };

  /** Agent 实际声明的模式，不补本地四档。 */
  private List<SessionMode> availableModes = List.of();

  /** Agent 最后确认的当前模式 ID。 */
  private String currentMode = "";

  /** 模式切换确认前锁定选择器与发送。 */
  private boolean modeChangePending;

  /** Agent 名称（不翻译）。 */
  private String agentName = "";

  /** 历史会话记录的 Agent 已被删除 / 禁用：芯片显示不可用，发送保持禁用直到用户手选。 */
  private boolean agentUnavailable;

  /** 可选 Agent（来自 acp/acp.json；预览由 fixture 注入）。 */
  private List<WorkbenchModel.Agent> agents = List.of();

  /** 选中 Agent 回调（参数是配置 id）。 */
  private Consumer<String> onAgentSelected = id -> {
  };

  /** 打开 Agents 管理页的入口；由 Workbench 注入。 */
  private Runnable onManageAgents = () -> {
  };

  /** 详情浮层里的会话 id（不翻译）。 */
  private String sessionId = "";

  /** 工作目录（不翻译）。 */
  private String sessionCwd = "";

  /** 创建时间展示值（不翻译）。 */
  private String sessionCreated = "";

  /** 会话 id 变化回调（左栏会话列表同步选中态）。 */
  private Consumer<String> onSessionIdChanged = id -> {
  };

  /** 发送回调。 */
  private Consumer<ComposerPayload> onSend = payload -> {
  };

  /** 停止回调。 */
  private Runnable onStop = () -> {
  };

  /** 错误动作回调。 */
  private Consumer<ErrorActionKind> onErrorAction = kind -> {
  };

  /** 模式选择回调，只传 Agent 模式 ID；由服务层执行 RPC。 */
  private Consumer<String> onModeSelected = mode -> {
  };

  /** 上次已渲染的输入器展示签名；只有它变化才重建芯片。 */
  private String composerSignature = "";

  /** 待审批状态属性（状态栏 / 页签点用）。 */
  private final BooleanProperty approvalPending = new SimpleBooleanProperty(this, "approvalPending");

  /** 是否存在待处理的提问（审批 / 提问任一存在时该会话处于等待作答）。 */
  private boolean questionPending;

  /** 会话流是否为空（用于状态栏「no messages yet」）。 */
  private boolean emptyThread = true;

  /** 正在运行的工具摘要（状态栏用）。 */
  private String runningSummary = "";

  /** Agent 细粒度活动（Thinking / tool / approval）。 */
  private AgentActivity agentActivity = AgentActivity.READY;

  /** 运行中工具的状态短语（如 Running... / Editing file）。 */
  private String activityPhrase = "";

  /** 待审批的工具名（状态栏用）。 */
  private String pendingTool = "";

  /** 详情浮层。 */
  private final FPopover detailsPopover = new FPopover();

  /** Agent 浮层。 */
  private final FPopover agentPopover = new FPopover();

  /** Agent 模式浮层。 */
  private final FPopover modePopover = new FPopover();

  /** 输入器元数据加载中：Agent / 模型 / 权限 / 上下文未就绪时用一行流光文字替代芯片。 */
  private boolean composerLoading;

  /** 加载行（复用 Agent 活动扫光）。 */
  private final Label composerLoadingLabel = new Label();

  /** 加载行流光。 */
  private final FTextShimmer composerLoadingShimmer = new FTextShimmer(composerLoadingLabel);

  /** 上下文已用 token；-1 表示 Agent 尚未上报。 */
  private int contextUsed = -1;

  /** 上下文窗口 token；<=0 表示未知。 */
  private int contextSize = -1;

  /** 上下文计量：进度环（数字只在 tooltip / 无障碍文案里）。 */
  private final FFlex contextMeter = FFlex.row().gap(5).align(FFlex.Align.CENTER);

  /** 上下文进度环底轨。 */
  private final Arc contextTrack = new Arc(CONTEXT_RING_SIZE / 2, CONTEXT_RING_SIZE / 2,
      CONTEXT_RING_SIZE / 2 - 1.5, CONTEXT_RING_SIZE / 2 - 1.5, 90, -360);

  /** 上下文进度环高亮弧。 */
  private final Arc contextValue = new Arc(CONTEXT_RING_SIZE / 2, CONTEXT_RING_SIZE / 2,
      CONTEXT_RING_SIZE / 2 - 1.5, CONTEXT_RING_SIZE / 2 - 1.5, 90, 0);

  /** 上下文 tooltip。 */
  private final Tooltip contextTooltip = new Tooltip();

  /** 输入器外框：窄宽切换的宽度来源。 */
  private StackPane composerWrap;

  /** 可见的输入器卡片（带边框）；命令建议要跟它的左缘对齐，而不是整列宽的 wrap。 */
  private VBox composerBox;

  /** 输入器窄宽紧凑模式：芯片去掉下拉箭头、收紧间距，换取中央区可压缩。 */
  private boolean compactComposer;

  /** Agent 声明的斜杠命令；空列表表示不提供建议。 */
  private List<AcpSessionService.SessionCommand> availableCommands = List.of();

  /** 输入器上方的斜杠命令建议浮层；不抢焦点，键盘导航由 FPopover 统一处理。 */
  private final FPopover commandPopover = new FPopover();

  /** 命令建议浮层宽度：放得下命令名 + 一行说明，又不跟输入器同宽。 */
  private static final double COMMAND_MENU_WIDTH = 380;

  /**
   * 构造会话页签。
   *
   * @param title 会话标题
   */
  public SessionPane(String title) {
    getStyleClass().add("fx-session-pane");
    titleLabel.setText(title == null ? "" : title);
    titleLabel.getStyleClass().add("fx-session-title");

    detailsButton = FButton.of(I18n.get(I18nKeys.UI_SESSION_DETAILS), FButton.Variant.BARE)
        .icon(FIcon.of(LucideIcon.Glyph.CHEVRON_DOWN, "fx-session-details-icon"))
        .buttonHeight(24);
    detailsButton.getStyleClass().add("fx-session-details");
    // 位置 / 开关都交给组件：这里只声明「向下展开」和「展开前重建内容」
    detailsPopover.attach(detailsButton, FPopover.Placement.BELOW)
        .onBeforeShow(this::rebuildDetails);

    approvalJump = FButton.of(I18n.get(I18nKeys.UI_APPROVAL_REVIEW), FButton.Variant.BARE)
        .icon(FIcon.of(LucideIcon.Glyph.ALERT, "fx-approval-jump-icon"))
        .buttonHeight(20);
    approvalJump.getStyleClass().add("fx-approval-jump");
    approvalJump.setOnAction(event -> conversation.scrollToApproval());

    questionJump = FButton.of(I18n.get(I18nKeys.UI_QUESTION_REVIEW), FButton.Variant.BARE)
        .icon(FIcon.of(LucideIcon.Glyph.QUESTION, "fx-approval-jump-icon"))
        .buttonHeight(20);
    questionJump.getStyleClass().add("fx-approval-jump");
    questionJump.setOnAction(event -> conversation.scrollToQuestion());

    VBox.setVgrow(conversation, Priority.ALWAYS);
    conversation.setOnErrorAction(kind -> onErrorAction.accept(kind));
    // 会话选区右键菜单的「添加到输入框」：纯文本追加，已有内容时空一行分隔。
    conversation.setOnAddToChat(this::appendSelectionToComposer);
    // 消息菜单：引用整条消息到输入框；用户消息支持再次发送。
    conversation.setOnQuoteMessage(this::quoteMessageToComposer);
    conversation.setOnResendMessage(this::resendMessage);

    getChildren().addAll(buildHeader(), conversation, buildComposer());

    // 中央区的宽度由外层分配，会话页不能用自己的子树最小宽去撑宽它：
    // 操作栏里的芯片是固定文案控件，最小宽约 600，撑出去就会压到右栏下面（HB-101）。
    // 真正的最小宽由输入器的紧凑模式在拿到实际宽度后自己降下来。
    setMinWidth(0);
    conversation.setMinWidth(0);

    configureComposer();
    configurePickers();
    rebuildPickers();
    updateComposer();
  }

  /**
   * 状态头（原型 {@code .session-head}）。
   */
  private Node buildHeader() {
    statusDot.getStyleClass().add("fx-session-dot");
    statusDot.setMinSize(6, 6);
    statusDot.setPrefSize(6, 6);
    statusDot.setMaxSize(6, 6);

    // 会话头保留状态点与 Agent 名；状态短语交给底部活动行，不再在这里重复。
    metaLabel.getStyleClass().add("fx-session-meta");
    FFlex meta = FFlex.row().gap(7).align(FFlex.Align.CENTER);
    meta.add(statusDot, metaLabel, FFlex.spacer(), approvalJump, questionJump, detailsButton);
    meta.getStyleClass().add("fx-session-head");
    // 标题可省略、整行可压缩：会话头不能成为中央区的最小宽度来源。
    meta.setMinWidth(0);
    metaLabel.setMinWidth(0);

    VBox.setMargin(meta, javafx.geometry.Insets.EMPTY);
    return meta;
  }

  /**
   * 输入器（原型 {@code .composer}）。
   */
  private Node buildComposer() {
    input.setPromptText(I18n.get(agentName.isBlank()
        ? I18nKeys.UI_CHAT_PLACEHOLDER : I18nKeys.UI_CHAT_PLACEHOLDER_AGENT, agentName));
    input.autoGrow(80, 200);
    input.borderless();
    input.setAccessibleText(I18n.get(I18nKeys.UI_CHAT_INPUT_LABEL));

    // 快捷键说明从操作栏移到 Send：空闲时操作栏不再和输入区抢宽度。
    send.tooltip(composerIdleHint());

    agentChip.getStyleClass().addAll("fx-chip-button", "fx-agent-chip");
    modeChip.getStyleClass().addAll("fx-chip-button", "fx-mode-chip");
    modelChip.getStyleClass().addAll("fx-chip-button", "fx-model-chip");
    effortChip.getStyleClass().addAll("fx-chip-button", "fx-effort-chip");
    composerLoadingLabel.getStyleClass().add("fx-composer-loading");
    // 原型 .btn-chip 的箭头是 SVG chevron-down，不是文本尖括号；芯片统一用 graphic 承载内容
    for (FButton chip : new FButton[] {agentChip, modelChip, effortChip, modeChip}) {
      chip.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    }

    // 960 宽时操作栏只有 558px（内容需要 566），HBox 会按比例压缩每个子节点，
    // 结果连 Send 都被省略成「Se…」。动作按钮（附件 / 发送 / 队列 / 停止）是固定文案的控件，
    // 一律不许被压；芯片里只有模型名是无界文本（`person-deepseek-v4-1-flash-261017` 一类），
    // 让它单独可缩：宽度不够时只省略模型名，Send 永远留在输入器里（HB-101 第三次复发）。
    for (javafx.scene.control.Control fixed : new javafx.scene.control.Control[] {
        agentChip, modeChip, effortChip, attach, send, queueButton, stop}) {
      fixed.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
    }
    modelChip.setMinWidth(MODEL_CHIP_MIN_WIDTH);
    FFlex.setShrink(modelChip, 1);
    FFlex bar = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    bar.add(composerLoadingLabel, agentChip, modelChip, effortChip, modeChip, FFlex.spacer(),
        attach, buildContextMeter(), queueButton, send, stop);
    bar.getStyleClass().add("fx-composer-bar");

    attach.getStyleClass().add("fx-composer-attach");
    attach.setOnAction(event -> chooseFiles());
    updateAttachmentAffordance();
    send.getStyleClass().add("fx-composer-send");
    stop.getStyleClass().add("fx-composer-stop");
    queueButton.getStyleClass().add("fx-composer-queue-button");
    queueButton.setAccessibleText(I18n.get(I18nKeys.UI_COMPOSER_QUEUE));
    queueButton.tooltip(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_HINT));
    dropHint.getStyleClass().add("fx-composer-drop-hint");
    dropOverlay.getStyleClass().add("fx-composer-drop");
    dropOverlay.getChildren().add(dropHint);
    dropOverlay.setMouseTransparent(true);
    dropOverlay.setVisible(false);

    buildQueuePanel();

    attachmentStrip.getStyleClass().add("fx-composer-attachments");
    // 图片或文件任一存在就显示附件条；两者都清空时整条收起，不占输入器高度。
    attachmentStrip.visibleProperty().bind(Bindings.createBooleanBinding(
        () -> !pendingImages.isEmpty() || !pendingFiles.isEmpty(),
        pendingImages, pendingFiles));
    attachmentStrip.managedProperty().bind(attachmentStrip.visibleProperty());

    quoteStrip.getStyleClass().add("fx-composer-quotes");
    quoteStrip.visibleProperty().bind(Bindings.createBooleanBinding(
        () -> !pendingQuotes.isEmpty(), pendingQuotes));
    quoteStrip.managedProperty().bind(quoteStrip.visibleProperty());

    VBox composer = new VBox(queuePanel, quoteStrip, attachmentStrip, input, bar);
    composer.getStyleClass().add("fx-composer");
    composer.setMaxWidth(840);
    composerBox = composer;
    // 原型 .composer:focus-within 把外框染成半透明主色；JavaFX 无此伪类，手工按输入框焦点置位
    PseudoClass focusWithin = PseudoClass.getPseudoClass("focus-within");
    input.focusedProperty().addListener((obs, wasFocused, focused) ->
        composer.pseudoClassStateChanged(focusWithin, focused));

    StackPane wrap = new StackPane(composer, dropOverlay);
    wrap.getStyleClass().add("fx-composer-wrap");
    composerWrap = wrap;
    // 三级都放弃子树最小宽：输入器要能先被压窄，再按实际宽度切紧凑模式。
    // 否则「宽度 < 540 才紧凑」永远等不到——父节点已经按 600 的最小宽摆好了（HB-101）。
    wrap.setMinWidth(0);
    composer.setMinWidth(0);
    bar.setMinWidth(0);
    // 中央区被右栏压窄时，输入器要跟着变紧凑：只收起修饰（下拉箭头、计量环）与间距，
    // 不动芯片文案，避免出现「面板展开就盖住会话」的溢出（HB-101）。
    wrap.widthProperty().addListener((obs, oldWidth, newWidth) ->
        updateComposerDensity(newWidth.doubleValue()));
    configureDropTarget(wrap);
    return wrap;
  }

  /** 模型芯片可被压到的最小宽度：再窄就只剩省略号，没有识别价值。 */
  private static final double MODEL_CHIP_MIN_WIDTH = 88;

  /** 进入紧凑模式的宽度：低于常规操作栏的真实最小宽（约 651）就该收。 */
  private static final double COMPACT_ENTER = 660;

  /** 退出紧凑模式的宽度：留 30 回差，避免中央区在阈值上反复抖动。 */
  private static final double COMPACT_EXIT = 690;

  /**
   * 按输入器实际宽度切换紧凑模式。
   *
   * <p>阈值按操作栏的真实最小宽定：常规模式（四枚芯片带 chevron + 上下文环）最小约 651，
   * 紧凑模式约 545。旧阈值 540/560 低于常规最小值，宽度在 560～651 之间时既进不了紧凑、
   * 又放不下常规，芯片会静默溢出输入器右缘——「中央区看着没被压缩」的一个来源。</p>
   *
   * <p>紧凑模式只改绘制与间距（芯片去掉 chevron、隐藏上下文环、gap 4），文字与功能不变。</p>
   *
   * @param width 输入器外框宽度
   */
  private void updateComposerDensity(double width) {
    boolean compact = compactComposer ? width < COMPACT_EXIT : width < COMPACT_ENTER;
    if (compact == compactComposer) {
      return;
    }
    compactComposer = compact;
    if (composerWrap != null) {
      composerWrap.pseudoClassStateChanged(PseudoClass.getPseudoClass("compact"), compact);
    }
    contextMeter.setManaged(!compact);
    contextMeter.setVisible(!compact);
    rebuildChipGraphics();
  }

  /** 紧凑模式切换后按当前文案重画芯片（chevron 的有无由 {@link #chipContent} 决定）。 */
  private void rebuildChipGraphics() {
    refreshChipGraphic(agentChip, null);
    refreshChipGraphic(modelChip, null);
    refreshChipGraphic(effortChip, null);
    refreshChipGraphic(modeChip, LucideIcon.create(LucideIcon.Glyph.LOCK, 13, "fx-mode-chip-icon"));
  }

  /** 按芯片当前无障碍文案重画 graphic；还没有文案时保持原样。 */
  private void refreshChipGraphic(FButton chip, Node leading) {
    String text = chip.getAccessibleText();
    if (text == null || text.isBlank()) {
      return;
    }
    chip.setGraphic(chipContent(chip, text, leading));
  }

  /**
   * 队列条：标题行 + 最多 3 行可见的条目列表。
   *
   * <p>挂在输入框上方、附件条之上；没有排队消息时整条收起，不占输入器高度。</p>
   */
  private void buildQueuePanel() {
    queuePanel.getStyleClass().add("fx-composer-queue");
    queuePanel.setVisible(false);
    queuePanel.setManaged(false);

    queueTitle.getStyleClass().add("fx-composer-queue-title");
    for (FButton action : new FButton[] {queueResume, queueClear}) {
      action.getStyleClass().add("fx-composer-queue-action");
    }
    queueResume.setOnAction(event -> onQueueResume.run());
    queueClear.setOnAction(event -> onQueueClear.run());

    queueHeader.getStyleClass().add("fx-composer-queue-header");
    queueHeader.add(queueTitle, FFlex.spacer(), queueResume, queueClear);

    queueRows.getStyleClass().add("fx-composer-queue-rows");
    queueRows.setSpacing(0);
    queueScroll.getStyleClass().add("fx-composer-queue-scroll");
    queueScroll.setFitToWidth(true);
    queueScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    queueScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
    queueScroll.setPrefViewportHeight(QUEUE_ROW_HEIGHT);
    queueScroll.setMinHeight(QUEUE_ROW_HEIGHT);
    queueScroll.setPrefHeight(QUEUE_ROW_HEIGHT);
    queueScroll.setMaxHeight(QUEUE_ROW_HEIGHT * QUEUE_VISIBLE_ROWS);
    // 队列行的悬停 / 增删同样不该重建整块视口缓存。
    FScrollPane.disableViewportCache(queueScroll);

    queuePanel.getChildren().addAll(queueHeader, queueScroll);
  }

  /**
   * 重建队列条。
   *
   * @param prompts 按入队顺序的展示快照
   * @param paused  Stop / 失败后暂停，显示 Send queue
   * @param full    队列已满，Queue 按钮禁用
   */
  public void setQueuedPrompts(List<QueuedPrompt> prompts, boolean paused, boolean full) {
    List<QueuedPrompt> entries = prompts == null ? List.of() : List.copyOf(prompts);
    queueFull = full;
    queueRows.getChildren().clear();
    for (QueuedPrompt prompt : entries) {
      queueRows.getChildren().add(buildQueueRow(prompt));
    }
    boolean visible = !entries.isEmpty();
    queuePanel.setVisible(visible);
    queuePanel.setManaged(visible);
    // 直接按可见行数给滚动区定高：绑定在首次为空时会被算成一行，之后不再重算。
    double viewportHeight = Math.max(QUEUE_ROW_HEIGHT,
        Math.min(QUEUE_VISIBLE_ROWS, entries.size()) * QUEUE_ROW_HEIGHT);
    queueScroll.setPrefViewportHeight(viewportHeight);
    queueScroll.setMinHeight(viewportHeight);
    queueScroll.setPrefHeight(viewportHeight);
    queueScroll.setMaxHeight(QUEUE_ROW_HEIGHT * QUEUE_VISIBLE_ROWS);
    queueTitle.setText(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_TITLE, entries.size()));
    queueResume.setVisible(paused);
    queueResume.setManaged(paused);
    queueButton.tooltip(I18n.get(full
        ? I18nKeys.UI_COMPOSER_QUEUE_FULL : I18nKeys.UI_COMPOSER_QUEUE_HINT));
    updateComposerAvailability();
  }

  /**
   * 一条排队消息：箭头 + 单行摘要 + 附件数 + 删除；点整行取回输入框编辑。
   *
   * @param prompt 展示快照
   * @return 行节点
   */
  private Node buildQueueRow(QueuedPrompt prompt) {
    FFlex row = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    row.getStyleClass().add("fx-composer-queue-row");
    row.setMinHeight(QUEUE_ROW_HEIGHT);
    row.setPrefHeight(QUEUE_ROW_HEIGHT);
    row.setMaxHeight(QUEUE_ROW_HEIGHT);
    row.setCursor(Cursor.HAND);
    row.setAccessibleText(prompt.text());

    Label text = new Label(prompt.text());
    text.getStyleClass().add("fx-composer-queue-text");
    text.setMinWidth(0);
    FFlex.setGrow(text, 1);

    int attachments = prompt.images() + prompt.files();
    Label meta = null;
    if (attachments > 0) {
      meta = new Label(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_ATTACHMENTS, attachments));
      meta.getStyleClass().add("fx-composer-queue-meta");
      meta.setMinWidth(Region.USE_PREF_SIZE);
    }

    FButton force = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.ZAP, "fx-composer-queue-force-icon")).boxSize(18);
    force.getStyleClass().add("fx-composer-queue-force");
    String forceText = I18n.get(I18nKeys.UI_COMPOSER_QUEUE_FORCE);
    force.setAccessibleText(forceText);
    force.tooltip(forceText);
    force.setOnAction(event -> {
      onQueueForce.accept(prompt.id());
      event.consume();
    });
    force.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> event.consume());

    FButton remove = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.X, "fx-composer-queue-remove-icon")).boxSize(18);
    remove.getStyleClass().add("fx-composer-queue-remove");
    String removeText = I18n.get(I18nKeys.UI_COMPOSER_QUEUE_REMOVE);
    remove.setAccessibleText(removeText);
    remove.tooltip(removeText);
    remove.setOnAction(event -> {
      onQueueRemove.accept(prompt.id());
      event.consume();
    });
    // 删除按钮在行内：吞掉点击，避免冒泡到整行的「取回编辑」。
    remove.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> event.consume());

    row.getChildren().add(FIcon.of(LucideIcon.Glyph.ARROW_UP, "fx-composer-queue-icon"));
    row.getChildren().add(text);
    if (meta != null) {
      row.getChildren().add(meta);
    }
    row.getChildren().add(force);
    row.getChildren().add(remove);
    row.setOnMouseClicked(event -> {
      if (event.getButton() == MouseButton.PRIMARY) {
        onQueueEdit.accept(prompt.id());
        event.consume();
      }
    });
    return row;
  }

  /**
   * 把输入器变成文件拖拽目标。
   *
   * <p>用事件过滤器而不是 handler：{@code TextArea} 会先消费文本拖拽事件，只有在捕获阶段
   * 才能稳定拦住 {@code hasFiles()}。覆盖层由 {@code DRAG_OVER} 持续显示，离开输入器
   * （按场景坐标判断，避免移动到子节点时误关）或松手后隐藏。</p>
   *
   * @param wrap 输入器外层容器
   */
  private void configureDropTarget(StackPane wrap) {
    wrap.addEventFilter(DragEvent.DRAG_OVER, event -> {
      if (!event.getDragboard().hasFiles()) {
        return;
      }
      dropOverlay.setVisible(true);
      if (!fileAttachmentsSupported) {
        // 只把「为什么不能放」显示出来，不接受 COPY：光标给禁止态，松手也不会挂上去。
        event.consume();
        return;
      }
      event.acceptTransferModes(TransferMode.COPY);
      event.consume();
    });
    wrap.addEventFilter(DragEvent.DRAG_EXITED, event -> {
      if (wrap.getScene() == null) {
        dropOverlay.setVisible(false);
        return;
      }
      Bounds bounds = wrap.localToScene(wrap.getBoundsInLocal());
      if (!bounds.contains(event.getSceneX(), event.getSceneY())) {
        dropOverlay.setVisible(false);
      }
    });
    wrap.addEventFilter(DragEvent.DRAG_DROPPED, event -> {
      dropOverlay.setVisible(false);
      Dragboard board = event.getDragboard();
      if (!board.hasFiles()) {
        return;
      }
      if (!fileAttachmentsSupported) {
        // DRAG_OVER 没有 accept，理论上到不了这里；兜底避免个别平台仍派发 drop。
        onAttachmentError.accept(I18nKeys.UI_FILE_UNSUPPORTED, new Object[0]);
        event.consume();
        return;
      }
      List<Path> paths = new ArrayList<>();
      for (File file : board.getFiles()) {
        if (file != null) {
          paths.add(file.toPath());
        }
      }
      addPaths(paths);
      event.setDropCompleted(true);
      event.consume();
    });
  }

  /**
   * 芯片内容：可选前置图标 + 文字 + 下拉 chevron（原型 {@code .btn-chip svg}）。
   *
   * <p>模型名是无界文本，芯片被压窄时让标签自己省略；用中间省略保留末尾的版本号
   * （{@code person-de…261017}），其它芯片保持尾省略。</p>
   *
   * @param chip    所属芯片（决定省略方式）
   * @param text    芯片文字
   * @param leading 前置图标（模式芯片用，其余为 null）
   * @return 内容节点
   */
  private Node chipContent(FButton chip, String text, Node leading) {
    FFlex box = FFlex.row().gap(5).align(FFlex.Align.CENTER);
    if (leading != null) {
      box.getChildren().add(leading);
    }
    Label label = new Label(text);
    label.getStyleClass().add("fx-chip-label");
    if (chip == modelChip) {
      label.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
      label.setMinWidth(0);
    }
    box.getChildren().add(label);
    // 紧凑模式去掉下拉箭头：它只是功能提示，去掉后 4 枚芯片能省约 90px，
    // 中央区被压窄时才不会把操作栏顶出右栏。
    if (!compactComposer) {
      box.getChildren().add(LucideIcon.create(LucideIcon.Glyph.CHEVRON_DOWN, 13, "fx-chip-chevron"));
    }
    return box;
  }

  /**
   * 上下文计量：14px 进度环 + 「已用 / 总量」。数据来自 ACP {@code usage_update}。
   *
   * <p>环与文字都只用中性色；占用到 80% 时挂 {@code :warn} 伪类改为 warning 色，
   * 不额外引入一套配色。</p>
   *
   * @return 计量节点
   */
  private Node buildContextMeter() {
    for (Arc arc : new Arc[] {contextTrack, contextValue}) {
      arc.setType(ArcType.OPEN);
      arc.setFill(Color.TRANSPARENT);
      arc.setStrokeLineCap(StrokeLineCap.ROUND);
    }
    contextTrack.getStyleClass().add("fx-context-ring-track");
    contextValue.getStyleClass().add("fx-context-ring-value");
    // 首帧还没有用量：先不画高亮弧，避免 0 长度圆头画笔留下一个点。
    contextValue.setVisible(false);
    Pane ring = new Pane(contextTrack, contextValue);
    ring.getStyleClass().add("fx-context-ring");
    ring.setMinSize(CONTEXT_RING_SIZE, CONTEXT_RING_SIZE);
    ring.setPrefSize(CONTEXT_RING_SIZE, CONTEXT_RING_SIZE);
    ring.setMaxSize(CONTEXT_RING_SIZE, CONTEXT_RING_SIZE);

    contextMeter.getStyleClass().add("fx-context-meter");
    contextMeter.add(ring);
    // 计量是固定尺寸的圆环，不能被操作栏按比例压成半截。
    contextMeter.setMinWidth(Region.USE_PREF_SIZE);
    Tooltip.install(contextMeter, contextTooltip);
    return contextMeter;
  }

  /**
   * 把 token 数压成一眼能读的短写法：{@code 950}、{@code 9.5k}、{@code 48.2k}、{@code 170k}、{@code 1M}。
   *
   * @param value token 数
   * @return 展示文本
   */
  static String formatTokens(int value) {
    if (value < 1_000) {
      return Integer.toString(value);
    }
    if (value >= 1_000_000) {
      return oneDecimal(value / 1_000_000.0) + "M";
    }
    if (value >= 100_000) {
      return Math.round(value / 1_000.0) + "k";
    }
    return oneDecimal(value / 1_000.0) + "k";
  }

  /** 保留一位小数；整数时省掉 {@code .0}。 */
  private static String oneDecimal(double value) {
    String text = String.format(Locale.ROOT, "%.1f", value);
    return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
  }

  /**
   * 把会话选区追加到输入框。
   *
   * <p>输入框已有内容时补一个空行，光标落到末尾并让输入框拿回焦点，用户可以继续编辑 / 发送。</p>
   *
   * @param text 选中的纯文本
   */
  private void appendSelectionToComposer(String text) {
    String selected = text == null ? "" : text;
    if (selected.isBlank()) {
      return;
    }
    String current = input.getText();
    boolean empty = current == null || current.isEmpty();
    String separator = empty || current.endsWith("\n") ? "" : "\n\n";
    input.appendText(separator + selected);
    input.positionCaret(input.getLength());
    input.requestFocus();
  }

  /**
   * 引用整条消息到输入器：以引用卡片挂在输入框上方，不把原始 Markdown 直接塞进草稿；
   * 发送时再随正文一起拼成 Markdown 引用块。点击后焦点回到输入框，方便直接写回复。
   *
   * @param text 被引用的消息文本
   */
  void quoteMessageToComposer(String text) {
    if (text == null || text.isBlank()) {
      return;
    }
    pendingQuotes.add(normalizeQuoteText(text));
    refreshQuoteStrip();
    input.requestFocus();
  }

  /**
   * 刷新输入器上方的引用卡片条。
   */
  private void refreshQuoteStrip() {
    quoteStrip.getChildren().clear();
    for (int i = 0; i < pendingQuotes.size(); i++) {
      quoteStrip.getChildren().add(buildQuoteCard(pendingQuotes.get(i), i));
    }
  }

  /**
   * 构建单条引用消息卡片：左侧强调条 + 引用图标 + 标题 / 摘要 + 移除按钮。
   *
   * @param raw   引用原文
   * @param index 在待发送引用列表里的下标
   * @return 卡片节点
   */
  private HBox buildQuoteCard(String raw, int index) {
    HBox card = new HBox(8);
    card.setAlignment(Pos.CENTER_LEFT);
    card.getStyleClass().add("fx-composer-quote");
    card.setAccessibleText(I18n.get(I18nKeys.UI_COMPOSER_QUOTE_LABEL) + ": " + raw);

    FIcon icon = FIcon.of(LucideIcon.Glyph.QUOTE, "fx-composer-quote-icon");
    // Lucide QUOTE 原方向像右引号，水平翻转让开口朝向回复正文一侧。
    icon.setScaleX(-1);

    VBox body = new VBox(1);
    body.setMinWidth(0);
    body.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(body, Priority.ALWAYS);

    Label heading = new Label(I18n.get(I18nKeys.UI_COMPOSER_QUOTE_LABEL));
    heading.getStyleClass().add("fx-composer-quote-label");

    Label excerpt = new Label(quoteExcerpt(raw));
    excerpt.getStyleClass().add("fx-composer-quote-text");
    excerpt.setMinWidth(0);
    excerpt.setMaxWidth(Double.MAX_VALUE);
    excerpt.setTextOverrun(OverrunStyle.ELLIPSIS);
    Tooltip.install(excerpt, FTooltip.of(raw));
    body.getChildren().addAll(heading, excerpt);

    FButton remove = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.X, "fx-composer-quote-remove-icon"));
    remove.boxSize(18);
    remove.getStyleClass().add("fx-composer-quote-remove");
    String removeLabel = I18n.get(I18nKeys.UI_COMPOSER_QUOTE_REMOVE);
    remove.setAccessibleText(removeLabel);
    remove.tooltip(removeLabel);
    remove.setOnAction(event -> {
      if (index >= 0 && index < pendingQuotes.size()) {
        pendingQuotes.remove(index);
      }
      refreshQuoteStrip();
      input.requestFocus();
    });

    card.getChildren().addAll(icon, body, remove);
    return card;
  }

  /**
   * 引用卡片摘要：折成单行、压缩空白，超长用省略号截断；完整原文放在 tooltip。
   *
   * @param raw 引用原文
   * @return 单行摘要
   */
  private static String quoteExcerpt(String raw) {
    String oneLine = raw.replaceAll("\\s+", " ").strip();
    int maxCodePoints = 140;
    if (oneLine.codePointCount(0, oneLine.length()) <= maxCodePoints) {
      return oneLine;
    }
    int end = oneLine.offsetByCodePoints(0, maxCodePoints);
    return oneLine.substring(0, end) + "\u2026";
  }

  /**
   * 归一化引用原文：统一换行并去掉首尾空白。
   *
   * @param text 原文
   * @return 归一化后的文本
   */
  private static String normalizeQuoteText(String text) {
    return text.replace("\r\n", "\n").replace('\r', '\n').strip();
  }

  /**
   * 把一条引用原文转成 Markdown 引用块：每行前缀 {@code >}。
   *
   * @param text 引用原文
   * @return Markdown 引用块
   */
  private static String markdownQuote(String text) {
    String normalized = normalizeQuoteText(text);
    String[] lines = normalized.split("\n", -1);
    StringBuilder quote = new StringBuilder();
    for (String line : lines) {
      if (!quote.isEmpty()) {
        quote.append('\n');
      }
      quote.append(line.isEmpty() ? ">" : "> " + line);
    }
    return quote.toString();
  }

  /**
   * 组合发送正文：引用卡片转成 Markdown 引用块放在前面，用户输入的回复接在后面。
   *
   * @param typed 输入框正文
   * @return 发送给 Agent 的完整文本
   */
  private String composePayloadText(String typed) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < pendingQuotes.size(); i++) {
      if (i > 0) {
        out.append("\n\n");
      }
      out.append(markdownQuote(pendingQuotes.get(i)));
    }
    if (typed != null && !typed.isBlank()) {
      if (!out.isEmpty()) {
        out.append("\n\n");
      }
      out.append(typed);
    }
    return out.toString();
  }

  /**
   * 从待恢复草稿里拆出前导引用块：排队消息取回输入器时，重新还原成引用卡片而不是裸 Markdown。
   *
   * @param text 草稿文本
   * @return 拆分结果：引用原文列表 + 剩余正文
   */
  private static RestoredDraft splitLeadingQuotes(String text) {
    List<String> quotes = new ArrayList<>();
    String remaining = text == null ? "" : text;
    while (remaining.startsWith(">")) {
      int separator = remaining.indexOf("\n\n");
      String block = separator >= 0 ? remaining.substring(0, separator) : remaining;
      if (!isMarkdownQuoteBlock(block)) {
        break;
      }
      quotes.add(unquoteBlock(block));
      remaining = separator >= 0 ? remaining.substring(separator + 2) : "";
    }
    return new RestoredDraft(quotes, remaining);
  }

  /**
   * 判断一段文本是否全部由 Markdown 引用行组成。
   *
   * @param block 候选块
   * @return true 表示每行都以 {@code >} 开头
   */
  private static boolean isMarkdownQuoteBlock(String block) {
    if (block == null || block.isBlank()) {
      return false;
    }
    for (String line : block.split("\n", -1)) {
      if (!line.startsWith(">")) {
        return false;
      }
    }
    return true;
  }

  /**
   * 去掉引用块的每行 {@code >} 前缀，还原原文。
   *
   * @param block Markdown 引用块
   * @return 原文
   */
  private static String unquoteBlock(String block) {
    StringBuilder out = new StringBuilder();
    String[] lines = block.split("\n", -1);
    for (int i = 0; i < lines.length; i++) {
      if (i > 0) {
        out.append('\n');
      }
      String line = lines[i];
      if (line.equals(">")) {
        continue;
      }
      out.append(line.startsWith("> ") ? line.substring(2) : line.substring(1));
    }
    return out.toString();
  }

  /** 草稿恢复的拆分结果。 */
  private record RestoredDraft(List<String> quotes, String text) {
  }

  /**
   * 再次发送用户消息：文本、可用图片与文件引用一并重新提交；运行中由控制器自动入队。
   * 文件已丢失时沿用发送前校验：剔除丢失文件并在会话流里提示，剩余内容仍可继续发送。
   *
   * @param message 被再次发送的消息
   */
  void resendMessage(ChatMessage message) {
    if (message == null || message.role() != MessageRole.USER
        || !workspaceReady || restoring || modeChangePending || effortChangePending
        || agentUnavailable) {
      return;
    }
    boolean running = state == SessionState.RUNNING || state == SessionState.CONNECTING
        || state == SessionState.WAITING || state == SessionState.WAITING_QUESTION;
    if (running && queueFull) {
      return;
    }
    List<ImageAttachment> images = new ArrayList<>();
    for (ImageAttachment image : message.attachments()) {
      if (image.isAvailable()) {
        images.add(image);
      }
    }
    List<FileAttachment> files = new ArrayList<>();
    List<FileAttachment> missing = new ArrayList<>();
    for (FileAttachment file : message.files()) {
      if (file.isAvailable()) {
        files.add(file);
      } else {
        missing.add(file);
      }
    }
    if (!missing.isEmpty()) {
      onAttachmentError.accept(I18nKeys.UI_FILE_MISSING_NOTE,
          new Object[] {missing.size()});
    }
    ComposerPayload payload = new ComposerPayload(message.markdown(), images, files);
    if (payload.isEmpty()) {
      return;
    }
    onSend.accept(payload);
  }

  /**
   * 把一条排队载荷取回输入框继续编辑：文本追加（已有草稿时空一行分隔），附件一并放回。
   *
   * @param payload 队列里的发送载荷
   */
  void restoreToComposer(ComposerPayload payload) {
    if (payload == null) {
      return;
    }
    RestoredDraft draft = splitLeadingQuotes(payload.text());
    if (!draft.quotes().isEmpty()) {
      pendingQuotes.addAll(draft.quotes());
      refreshQuoteStrip();
    }
    String text = draft.text();
    if (!text.isEmpty()) {
      String current = input.getText();
      boolean empty = current == null || current.isEmpty();
      String separator = empty || current.endsWith("\n") ? "" : "\n\n";
      input.appendText(separator + text);
      input.positionCaret(input.getLength());
    }
    pendingImages.addAll(payload.images());
    pendingFiles.addAll(payload.files());
    refreshAttachmentStrip();
    updateComposer();
    input.requestFocus();
  }

  /**
   * 输入与发送 / 停止联动。
   */
  private void configureComposer() {
    input.textProperty().addListener((obs, oldValue, value) -> {
      updateComposer();
      refreshCommandMenu();
    });
    // 文本框的 text 变更与光标推进顺序不保证（光标在监听器返回后才落位），
    // 光标回到命令 token 末尾时也要再判一次，真实键盘输入与鼠标定位才都能展开。
    input.caretPositionProperty().addListener((obs, oldValue, value) -> refreshCommandMenu());
    // 图片优先：剪贴板有图片时拦截 Ctrl/Cmd+V，不把同一剪贴板里的文本粘进输入框。
    input.addEventFilter(KeyEvent.KEY_PRESSED, this::onComposerPasteKey);
    // 发送 / 换行必须走 filter：filter 在 TextArea 的默认 Enter 行为之前执行，
    // consume 后才能阻止默认行为再插一次换行（setOnKeyPressed 的 consume 拦不住同节点默认行为）。
    input.addEventFilter(KeyEvent.KEY_PRESSED, this::onComposerEnterKey);
    send.setOnAction(event -> submit(false));
    queueButton.setOnAction(event -> submit(true));
    stop.setOnAction(event -> onStop.run());
  }

  /**
   * 按草稿与光标位置刷新斜杠命令建议。
   *
   * <p>只在「草稿正好是一个以 {@code /} 开头的命令 token」时出现：
   * 正文里的路径 / URL、命令名之后的参数都不触发。命令列表来自 ACP
   * {@code available_commands_update}，前缀过滤后原地重排浮层，不关掉重开。</p>
   */
  private void refreshCommandMenu() {
    String query = commandQuery();
    if (query == null || availableCommands.isEmpty()) {
      commandPopover.hide();
      return;
    }
    String needle = query.toLowerCase(Locale.ROOT);
    List<AcpSessionService.SessionCommand> matches = new ArrayList<>();
    for (AcpSessionService.SessionCommand command : availableCommands) {
      if (command.name().toLowerCase(Locale.ROOT).startsWith(needle)) {
        matches.add(command);
      }
    }
    if (matches.isEmpty()) {
      commandPopover.hide();
      return;
    }
    commandPopover.clear();
    for (AcpSessionService.SessionCommand command : matches) {
      PopoverItem item = new PopoverItem("/" + command.name());
      if (!command.description().isBlank()) {
        item.description(command.description());
      }
      item.setOnAction(event -> applyCommand(command));
      commandPopover.addItem(item);
    }
    commandPopover.width(COMMAND_MENU_WIDTH);
    if (commandPopover.isShowing()) {
      commandPopover.refreshLayout();
    } else {
      // 输入建议不是按钮触发：点进输入框定位光标不算「关闭意图」，下一次输入仍要能展开。
      // 默认贴下方，FPopover 会在下方放不下时自动翻到上方；锚点用可见的输入器卡片，
      // 保证浮层左缘与输入器边框对齐（wrap 是整个会话列宽，会偏到列左缘）。
      commandPopover.open(composerBox, FPopover.Placement.BELOW, false);
    }
  }

  /**
   * 当前草稿是否正好是一个命令 token。
   *
   * @return 去掉前导 {@code /} 后的查询串；不满足触发条件时返回 null
   */
  private String commandQuery() {
    if (composerWrap == null) {
      return null;
    }
    String text = input.getText();
    if (text == null || text.isEmpty() || text.charAt(0) != '/') {
      return null;
    }
    if (input.getCaretPosition() != text.length()) {
      return null;
    }
    String token = text.substring(1);
    for (int index = 0; index < token.length(); index++) {
      if (Character.isWhitespace(token.charAt(index))) {
        return null;
      }
    }
    return token;
  }

  /**
   * 选中建议：把整段草稿替换成 {@code /命令 + 空格}，光标留在末尾。
   *
   * <p>参数仍由用户自己输入；这里不替 Agent 猜测语法。</p>
   *
   * @param command 选中的命令
   */
  private void applyCommand(AcpSessionService.SessionCommand command) {
    commandPopover.hide();
    input.replaceText(0, input.getLength(), "/" + command.name() + " ");
    input.positionCaret(input.getLength());
    input.requestFocus();
  }

  /**
   * 提交当前草稿：空闲发送，运行 / 等待中入队。
   *
   * @param queueing true 表示排队而非立即发送
   * @return true 表示已交给应用层并清空草稿
   */
  private boolean submit(boolean queueing) {
    String typed = input.getText();
    String text = composePayloadText(typed);
    // 没有工作区就没有 ACP 会话；输入框虽可编辑，但提交必须在这里也拦一道。
    if (!workspaceReady || restoring || modeChangePending || effortChangePending) {
      return false;
    }
    boolean running = state == SessionState.RUNNING || state == SessionState.CONNECTING
        || state == SessionState.WAITING || state == SessionState.WAITING_QUESTION;
    if (queueing && (!running || queueFull)) {
      return false;
    }
    if (!queueing && state != SessionState.IDLE && state != SessionState.FAILED) {
      return false;
    }
    // 文件可能在附着后被删除：发送前剔除并提示，避免把死链接交给 Agent。
    List<FileAttachment> missing = new ArrayList<>();
    for (FileAttachment file : pendingFiles) {
      if (!file.isAvailable()) {
        missing.add(file);
      }
    }
    if (!missing.isEmpty()) {
      pendingFiles.removeAll(missing);
      refreshAttachmentStrip();
      onAttachmentError.accept(I18nKeys.UI_FILE_MISSING_NOTE,
          new Object[] {missing.size()});
    }
    if ((text == null || text.isBlank())
        && pendingImages.isEmpty() && pendingFiles.isEmpty()) {
      updateComposer();
      return false;
    }
    ComposerPayload payload = new ComposerPayload(text, List.copyOf(pendingImages),
        List.copyOf(pendingFiles));
    boolean accepted = queueing
        ? Boolean.TRUE.equals(onQueue.apply(payload)) : true;
    if (!queueing) {
      onSend.accept(payload);
    }
    if (!accepted) {
      updateComposer();
      return false;
    }
    input.clear();
    pendingImages.clear();
    pendingFiles.clear();
    pendingQuotes.clear();
    refreshAttachmentStrip();
    refreshQuoteStrip();
    updateComposer();
    return true;
  }

  /** 按键位绑定拦截粘贴：Ctrl / Cmd + V 走自定义粘贴（位图 / 文件 / 文本），未命中时交回默认。 */
  private void onComposerPasteKey(KeyEvent event) {
    KeyBinding pasteBinding = keyBindings.forAction(KeyBinding.Action.CHAT_PASTE);
    if (pasteBinding == null || !pasteBinding.matches(event.getCode(), event.isShiftDown(),
        event.isControlDown() || event.isMetaDown(), event.isAltDown())) {
      return;
    }
    ClipboardImages.Result result = ClipboardImages.read();
    if (result.errorKey() != null) {
      onImageError.accept(result.errorKey());
      event.consume();
      return;
    }
    if (result.ok()) {
      if (!imageAttachmentsSupported) {
        onImageError.accept(I18nKeys.UI_IMAGE_UNSUPPORTED);
      } else if (pendingImages.size() >= ImageAttachment.MAX_IMAGES) {
        onImageError.accept(I18nKeys.UI_IMAGE_TOO_MANY);
      } else {
        pendingImages.add(result.image());
        refreshAttachmentStrip();
      }
      event.consume();
      return;
    }
    // 没有位图时再读文件列表：从资源管理器复制文件后可以直接粘贴成 chip。
    List<Path> files = FileAttachments.readClipboard();
    if (!files.isEmpty()) {
      addPaths(files);
      event.consume();
    }
  }

  /** Ctrl/Cmd+Enter 发送（空闲发 / 运行中入队）；Enter 按换行绑定；注册为 KEY_PRESSED filter，先于 TextArea 默认行为执行。 */
  private void onComposerEnterKey(KeyEvent event) {
    KeyBinding sendBinding = keyBindings.forAction(KeyBinding.Action.CHAT_SEND);
    if (sendBinding != null && sendBinding.matches(event.getCode(), event.isShiftDown(),
        event.isControlDown() || event.isMetaDown(), event.isAltDown())) {
      if (workspaceReady && !restoring) {
        if (state == SessionState.IDLE || state == SessionState.FAILED) {
          send.fire();
        } else {
          queueButton.fire();
        }
        event.consume();
        return;
      }
    }
    KeyBinding newlineBinding = keyBindings.forAction(KeyBinding.Action.CHAT_NEWLINE);
    if (newlineBinding != null && newlineBinding.matches(event.getCode(), event.isShiftDown(),
        event.isControlDown() || event.isMetaDown(), event.isAltDown())) {
      // 换行由绑定驱动：replaceSelection 会替换选区并把光标放到插入文本之后；
      // 不能用 setText + substring，setText 会把光标重置到行首。
      input.replaceSelection("\n");
      event.consume();
    }
  }

  /**
   * Send 按钮 idle 提示文案：默认走 {@code ui.composer.hint_idle}，键位被用户覆盖时按绑定生成。
   *
   * @return 输入器快捷键说明
   */
  private String composerIdleHint() {
    if (!keyBindings.isOverridden(KeyBinding.Action.CHAT_SEND)
        && !keyBindings.isOverridden(KeyBinding.Action.CHAT_NEWLINE)) {
      return I18n.get(I18nKeys.UI_COMPOSER_HINT_IDLE);
    }
    KeyBinding send = keyBindings.forAction(KeyBinding.Action.CHAT_SEND);
    KeyBinding newline = keyBindings.forAction(KeyBinding.Action.CHAT_NEWLINE);
    return send.keyLabel() + " to send · " + newline.keyLabel() + " for newline";
  }

  /**
   * 预览专用：直接放入待发送图片，验证缩略图尺寸与删除角标。
   *
   * @param images 图片列表
   */
  void previewPendingImages(List<ImageAttachment> images) {
    if (images == null || images.isEmpty()) {
      return;
    }
    pendingImages.addAll(images);
    refreshAttachmentStrip();
    updateComposer();
  }

  /**
   * 把外部文件加入待发送附件：复用附件按钮 / 拖拽 / 剪贴板同一套校验。
   *
   * @param paths 文件路径
   */
  public void attachFiles(List<Path> paths) {
    addPaths(paths);
  }

  /**
   * 预览专用：直接放入待发送文件，验证 chip 尺寸与删除角标。
   *
   * @param files 文件引用列表
   */
  void previewPendingFiles(List<FileAttachment> files) {
    if (files == null || files.isEmpty()) {
      return;
    }
    pendingFiles.addAll(files);
    refreshAttachmentStrip();
    updateComposer();
  }

  /**
   * 预览专用：直接放入队列条目，验证队列条与暂停恢复按钮。
   *
   * @param prompts 队列展示快照
   * @param paused  是否显示 Send queue
   */
  void previewQueuedPrompts(List<QueuedPrompt> prompts, boolean paused) {
    setQueuedPrompts(prompts, paused, false);
  }

  /**
   * 预览专用：展示引用消息卡片，验证输入器上方卡片的布局与样式。
   *
   * @param quotes 引用原文列表
   */
  void previewQuotes(List<String> quotes) {
    if (quotes == null || quotes.isEmpty()) {
      return;
    }
    for (String quote : quotes) {
      if (quote != null && !quote.isBlank()) {
        pendingQuotes.add(normalizeQuoteText(quote));
      }
    }
    refreshQuoteStrip();
    updateComposer();
  }

  /**
   * 预览专用：显示拖拽覆盖层，验证虚线框与提示文案。
   *
   * @param visible true 表示显示
   */
  void previewDropOverlay(boolean visible) {
    dropOverlay.setVisible(visible);
  }

  /**
   * 把一批路径加入附件：图片文件先走现有图片链路，其余作为文件引用。
   *
   * <p>这是按钮、拖拽、剪贴板三个入口的唯一汇合点，负责目录拒绝、重复去重与数量上限；
   * 图片/文件各自的错误通过 {@code onImageError} / {@code onAttachmentError} 回传给会话流。</p>
   *
   * @param paths 候选路径
   */
  private void addPaths(List<Path> paths) {
    if (paths == null || paths.isEmpty()) {
      return;
    }
    List<Path> imagePaths = new ArrayList<>();
    List<Path> filePaths = new ArrayList<>();
    List<String> folders = new ArrayList<>();
    List<String> unreadable = new ArrayList<>();

    // 先按类型分流；目录单独记下，避免误报成「不可读」。
    for (Path path : paths) {
      if (path == null) {
        continue;
      }
      Path absolute;
      try {
        absolute = path.toAbsolutePath().normalize();
      } catch (InvalidPathException | SecurityException e) {
        continue;
      }
      if (!Files.exists(absolute)) {
        unreadable.add(fileName(absolute));
      } else if (Files.isDirectory(absolute)) {
        folders.add(fileName(absolute));
      } else if (Files.isRegularFile(absolute) && ClipboardImages.isImageFile(absolute)) {
        imagePaths.add(absolute);
      } else {
        filePaths.add(absolute);
      }
    }

    for (Path imagePath : imagePaths) {
      if (!imageAttachmentsSupported) {
        // 图片能力缺失时降级为文件引用；但文件引用也不可用就只能说明，不把附件挂上去。
        if (!fileAttachmentsSupported) {
          onImageError.accept(I18nKeys.UI_IMAGE_UNSUPPORTED);
          continue;
        }
        // Agent 不支持图片时降级为文件引用，不丢弃用户选中的文件。
        filePaths.add(imagePath);
        continue;
      }
      if (pendingImages.size() >= ImageAttachment.MAX_IMAGES) {
        onImageError.accept(I18nKeys.UI_IMAGE_TOO_MANY);
        continue;
      }
      ClipboardImages.Result result = ClipboardImages.fromPath(imagePath);
      if (!result.ok()) {
        if (result.errorKey() != null) {
          onImageError.accept(result.errorKey());
        }
        continue;
      }
      pendingImages.add(result.image());
    }

    if (!fileAttachmentsSupported) {
      // 文件引用不可用时整批拒绝：不让 chip 出现在附件条里，避免「挂上去发不出去」。
      if (!filePaths.isEmpty()) {
        onAttachmentError.accept(I18nKeys.UI_FILE_UNSUPPORTED, new Object[0]);
      }
      if (!folders.isEmpty()) {
        onAttachmentError.accept(I18nKeys.UI_FILE_FOLDER,
            new Object[] {String.join(", ", folders)});
      }
      if (!unreadable.isEmpty()) {
        onAttachmentError.accept(I18nKeys.UI_FILE_UNREADABLE,
            new Object[] {String.join(", ", unreadable)});
      }
      refreshAttachmentStrip();
      updateComposer();
      return;
    }

    FileAttachments.Result collected = FileAttachments.collect(filterCwdOnlyFiles(filePaths), workspaceRoot(),
        new ArrayList<>(pendingFiles), FileAttachment.MAX_FILES);
    int overflow = collected.overflow();
    pendingFiles.addAll(collected.accepted());
    unreadable.addAll(collected.unreadable());

    if (!folders.isEmpty()) {
      onAttachmentError.accept(I18nKeys.UI_FILE_FOLDER,
          new Object[] {String.join(", ", folders)});
    }
    if (!unreadable.isEmpty()) {
      onAttachmentError.accept(I18nKeys.UI_FILE_UNREADABLE,
          new Object[] {String.join(", ", unreadable)});
    }
    if (overflow > 0) {
      onAttachmentError.accept(I18nKeys.UI_FILE_TOO_MANY,
          new Object[] {FileAttachment.MAX_FILES});
    }
    refreshAttachmentStrip();
    updateComposer();
  }

  /**
   * doubao 只接受会话工作目录内的文件引用：越界文件在添加阶段就挡掉并说明，
   * 不让用户挂上去、发出去再吃 {@code -32602}。
   *
   * @param paths 候选文件
   * @return 允许添加的文件
   */
  private List<Path> filterCwdOnlyFiles(List<Path> paths) {
    if (!fileAttachmentsCwdOnly || paths.isEmpty()) {
      return paths;
    }
    Path root = workspaceRoot();
    if (root == null) {
      return paths;
    }
    Path normalizedRoot = root.toAbsolutePath().normalize();
    List<Path> allowed = new ArrayList<>();
    List<String> outside = new ArrayList<>();
    for (Path path : paths) {
      if (path.startsWith(normalizedRoot)) {
        allowed.add(path);
      } else {
        outside.add(fileName(path));
      }
    }
    if (!outside.isEmpty()) {
      onAttachmentError.accept(I18nKeys.UI_FILE_CWD_ONLY,
          new Object[] {String.join(", ", outside)});
    }
    return allowed;
  }

  /** 打开系统文件选择器，多选并加入附件。 */
  private void chooseFiles() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(I18n.get(I18nKeys.UI_FILE_ATTACH_TITLE));
    Path root = workspaceRoot();
    if (root != null && Files.isDirectory(root)) {
      chooser.setInitialDirectory(root.toFile());
    }
    List<File> chosen = chooser.showOpenMultipleDialog(getScene() == null
        ? null : getScene().getWindow());
    if (chosen == null || chosen.isEmpty()) {
      return;
    }
    List<Path> paths = new ArrayList<>();
    for (File file : chosen) {
      if (file != null) {
        paths.add(file.toPath());
      }
    }
    addPaths(paths);
  }

  /** 当前工作区根目录；未设置时返回 null。 */
  private Path workspaceRoot() {
    if (sessionCwd == null || sessionCwd.isBlank()) {
      return null;
    }
    try {
      return Path.of(sessionCwd);
    } catch (InvalidPathException e) {
      return null;
    }
  }

  /** 取文件名；根路径没有文件名时回退完整路径。 */
  private static String fileName(Path path) {
    Path name = path.getFileName();
    return name == null ? path.toString() : name.toString();
  }

  /** 重建待发送附件条：图片缩略图在前，文件 chip 在后。 */
  private void refreshAttachmentStrip() {
    attachmentStrip.getChildren().clear();
    for (ImageAttachment image : pendingImages) {
      attachmentStrip.getChildren().add(new FImageThumb(image, 96, 64,
          () -> {
            pendingImages.remove(image);
            refreshAttachmentStrip();
            updateComposer();
          }));
    }
    for (FileAttachment file : pendingFiles) {
      attachmentStrip.getChildren().add(new FFileChip(file, true,
          () -> {
            pendingFiles.remove(file);
            refreshAttachmentStrip();
            updateComposer();
          }));
    }
  }

  /**
   * Agent / 模型 / 模式选择浮层。
   *
   * <p>
   * 三个浮层都从**芯片正上方**展开、卡片左缘与芯片左缘对齐，并且互斥展开（原型 06-agent-picker.js）。
   * 位置、互斥、开关全部由 {@code FPopover} 统一处理：调用点只声明「绑哪个按钮、朝哪边开」，
   * 不写 {@code setOnAction}、不判断 {@code isShowing()}、不留任何「关掉又弹回来」的时序分支。
   * </p>
   */
  private void configurePickers() {
    // 同组互斥：打开一个，另外两个自动收起（不再在调用点手动 hide）
    agentPopover.group("composer").attach(agentChip, FPopover.Placement.ABOVE)
        .onBeforeShow(this::rebuildPickers);
    modePopover.group("composer").attach(modeChip, FPopover.Placement.ABOVE)
        .onBeforeShow(this::rebuildPickers);
    modelPopover.group("composer").attach(modelChip, FPopover.Placement.ABOVE)
        .onBeforeShow(this::rebuildPickers);
    effortPopover.group("composer").attach(effortChip, FPopover.Placement.ABOVE)
        .onBeforeShow(this::rebuildPickers);

    rebuildDetails();
    rebuildPickers();
  }

  /**
   * 重建详情浮层：只展示服务层实际给出的值，不编造会话 id / 目录 / 时间。
   */
  private void rebuildDetails() {
    detailsPopover.clear();
    detailsPopover.addTitle(I18n.get(I18nKeys.UI_SESSION_DETAILS_TITLE),
        LucideIcon.create(LucideIcon.Glyph.INFO, 14, "fx-session-details-title-icon"));
    if (!sessionId.isBlank()) {
      detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_ID), sessionId));
    }
    detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_AGENT),
        agentUnavailable ? I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE) : agentName));
    if (!sessionCwd.isBlank()) {
      detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_CWD), sessionCwd));
    }
    if (!sessionCreated.isBlank()) {
      detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_CREATED), sessionCreated));
    }
  }

  /**
   * 重建 Agent / 模型 / 模式浮层内容。
   */
  private void rebuildPickers() {
    // 三个浮层是同一个 FPopover 组件，统一宽度 240；不设会被长脚注撑到 500px 以上。
    agentPopover.clear();
    agentPopover.width(240);
    agentPopover.addTitle(I18n.get(I18nKeys.UI_COMPOSER_AGENT_TITLE));
    for (WorkbenchModel.Agent agent : agents) {
      if (!agent.enabled()) {
        continue;
      }
      agentPopover.addItem(agent.name(), null, () -> selectAgent(agent))
          .checked(agent.name().equals(agentName));
    }
    agentPopover.addSeparator();
    agentPopover.addItem(I18n.get(I18nKeys.UI_COMPOSER_MANAGE_AGENTS),
        null, () -> onManageAgents.run());

    modePopover.clear();
    modePopover.width(240);
    modePopover.addTitle(I18n.get(I18nKeys.UI_CHAT_MODE_PICKER));
    for (SessionMode mode : availableModes) {
      modePopover.addItem(mode.name(), null, () -> selectMode(mode.id()))
          .checked(mode.id().equals(currentMode));
    }
    Label modeFoot = new Label(I18n.get(I18nKeys.UI_CHAT_MODE_FOOT));
    modeFoot.getStyleClass().add("fx-mode-foot");
    modeFoot.setWrapText(true);
    modePopover.addNode(modeFoot);

    modelPopover.clear();
    modelPopover.width(240);
    modelPopover.addTitle(I18n.get(I18nKeys.UI_COMPOSER_MODEL_TITLE));
    for (String model : modelOptions) {
      modelPopover.addItem(model, null, () -> setModelName(model))
          .checked(model.equals(modelName));
    }
    Label modelFoot = new Label(I18n.get(I18nKeys.UI_COMPOSER_MODEL_FOOT));
    modelFoot.getStyleClass().add("fx-model-foot");
    modelFoot.setWrapText(true);
    modelPopover.addNode(modelFoot);

    effortPopover.clear();
    effortPopover.width(240);
    effortPopover.addTitle(I18n.get(I18nKeys.UI_COMPOSER_EFFORT_TITLE));
    for (SessionThoughtLevel level : availableThoughtLevels) {
      PopoverItem item = effortPopover.addItem(level.name(), null, () -> selectThoughtLevel(level.value()))
          .checked(level.value().equals(currentThoughtLevel));
      if (!level.description().isBlank()) {
        item.description(level.description());
      }
    }
    Label effortFoot = new Label(I18n.get(I18nKeys.UI_COMPOSER_EFFORT_FOOT));
    effortFoot.getStyleClass().add("fx-effort-foot");
    effortFoot.setWrapText(true);
    effortPopover.addNode(effortFoot);
  }

  /**
   * 一行详情键值。
   */
  private static Node detailsRow(String key, String value) {
    Label keyLabel = new Label(key);
    keyLabel.getStyleClass().add("fx-session-details-key");
    Label valueLabel = new Label(value);
    valueLabel.getStyleClass().add("fx-session-details-value");
    valueLabel.setWrapText(true);
    FFlex.setGrow(valueLabel, 1);
    FFlex row = FFlex.row().gap(8).align(FFlex.Align.START);
    row.add(keyLabel, valueLabel);
    row.getStyleClass().add("fx-session-details-row");
    return row;
  }

  /**
   * 按状态刷新输入器。
   */
  private void updateComposer() {
    updateComposerAvailability();
    updateComposerPresentation();
  }

  /** 只改「能不能发 / 能不能停」：每次按键都要跑，不重建任何芯片内容。 */
  private void updateComposerAvailability() {
    boolean idle = state == SessionState.IDLE;
    boolean running = state == SessionState.RUNNING || state == SessionState.CONNECTING
        || state == SessionState.WAITING || state == SessionState.WAITING_QUESTION;
    boolean failed = state == SessionState.FAILED;
    // 运行/审批期间允许编辑下一条草稿，只限制发送，不给输入区套禁用样式。
    // 历史回放是「连接中」而不是「运行中」：保留发送位但禁用，不显示 Stop。
    // 没有工作区时不创建 ACP 会话，发送必须禁掉，避免 Agent 用错 cwd。
    // Agent / 模型 / 权限还在加载时也不能发：模式未确认就发送会落到默认档位。
    boolean canSend = workspaceReady && !restoring && !composerLoading && !modeChangePending
        && !effortChangePending && !agentUnavailable && (idle || failed);
    boolean showSend = !running || restoring;
    // 运行 / 等待中：始终并排显示 Queue（普通）+ Stop（危险）；空闲仍只有 Send。
    // 没有草稿时 Queue 保持原位但禁用，避免按钮随输入内容闪现 / 消失。
    // 上限 / 加载 / 切换确认期间 Queue 也禁用，但同样不挪位。
    boolean hasContent = (input.getText() != null && !input.getText().isBlank())
        || !pendingImages.isEmpty() || !pendingFiles.isEmpty();
    boolean showQueue = running && !restoring;
    boolean canQueue = workspaceReady && !restoring && !composerLoading && !modeChangePending
        && !effortChangePending && !agentUnavailable && !queueFull && hasContent;

    send.setVisible(showSend);
    send.setManaged(showSend);
    send.setDisable(!canSend || !hasContent);
    queueButton.setVisible(showQueue);
    queueButton.setManaged(showQueue);
    queueButton.setDisable(!canQueue);
    queueButton.setAccessibleText(I18n.get(queueFull
        ? I18nKeys.UI_COMPOSER_QUEUE_FULL : I18nKeys.UI_COMPOSER_QUEUE));
    stop.setVisible(running && !restoring);
    stop.setManaged(running && !restoring);

    // 输入区始终保留常规外观与可编辑状态：borderless TextArea 一旦 :disabled，
    // 内层 scroll-pane / content 会露出凹陷底色，和 composer 外壳之间出现一道断层。
    // 没有工作区时只禁用 Send（canSend 为 false），让按钮表达「现在不能发」。
    agentChip.setDisable(running || !workspaceReady);
    modeChip.setDisable(running || restoring || !workspaceReady || modeChangePending);
    modelChip.setDisable(running || !workspaceReady);
    effortChip.setDisable(running || restoring || !workspaceReady || effortChangePending);
  }

  /**
   * 设置工作区是否已就绪；未就绪时只禁用发送，输入区保持常规外观并提示先打开文件夹。
   *
   * @param value true 表示已有工作区
   */
  public void setWorkspaceReady(boolean value) {
    if (workspaceReady == value) {
      return;
    }
    workspaceReady = value;
    updateComposer();
  }

  /**
   * 工作区是否已就绪。
   *
   * @return true 表示可以开始对话
   */
  public boolean isWorkspaceReady() {
    return workspaceReady;
  }

  /**
   * 输入器元数据加载态。
   *
   * <p>加载期间 Agent / 模型 / 权限芯片与上下文计量一起收起，换成一行带流光的说明文字；
   * 全部回填后由调用方置回 false。</p>
   *
   * @param value true 表示正在加载
   */
  public void setComposerLoading(boolean value) {
    if (composerLoading == value) {
      return;
    }
    composerLoading = value;
    updateComposer();
    // 状态栏据此显示「Starting agent…」：加载态不是 SessionState 的一部分，
    // 只刷新输入器不会触发 setState 的状态回调。
    onStateChanged.run();
  }

  /**
   * 是否仍在加载输入器元数据。
   *
   * @return true 表示加载行可见
   */
  public boolean isComposerLoading() {
    return composerLoading;
  }

  /**
   * 回填上下文用量（ACP {@code usage_update}）。
   *
   * @param used 当前占用 token
   * @param size 上下文窗口 token；小于等于 0 视为未上报
   */
  public void setContextUsage(int used, int size) {
    if (size <= 0) {
      clearContextUsage();
      return;
    }
    contextUsed = Math.max(0, used);
    contextSize = size;
    updateComposer();
  }

  /** 清空上下文用量：换 Agent / 新建会话时旧窗口与旧占用都不再成立。 */
  public void clearContextUsage() {
    contextUsed = -1;
    contextSize = -1;
    updateComposer();
  }

  /**
   * 回填 Agent 声明的斜杠命令（ACP {@code available_commands_update}）。
   *
   * <p>每次整表替换；空列表表示 Agent 没有可建议的命令，或旧会话已失效。</p>
   *
   * @param commands 命令列表
   */
  public void setAvailableCommands(List<AcpSessionService.SessionCommand> commands) {
    availableCommands = commands == null ? List.of() : List.copyOf(commands);
    refreshCommandMenu();
  }

  /** 状态 / Agent / 模型 / 模式 / 活动变化时才重建芯片，避免每个按键重排输入器。 */
  private void updateComposerPresentation() {
    String signature = state + "|" + restoring + "|" + workspaceReady + "|" + agentName + "|"
        + modelName + "|" + availableThoughtLevels + "|" + currentThoughtLevel + "|" + effortChangePending
        + "|" + availableModes + "|" + currentMode + "|" + modeChangePending + "|" + agentActivity
        + "|" + activityPhrase + "|" + composerLoading + "|" + contextUsed + "|" + contextSize;
    if (signature.equals(composerSignature)) {
      return;
    }
    composerSignature = signature;

    // 加载期间整行只剩一行流光文字：Agent / 模型 / 思考强度 / 权限 / 上下文都还没有可信值。
    boolean showLoading = composerLoading && workspaceReady;
    composerLoadingLabel.setText(showLoading ? composerLoadingText() : "");
    composerLoadingLabel.setVisible(showLoading);
    composerLoadingLabel.setManaged(showLoading);
    composerLoadingShimmer.setActive(showLoading);

    statusDot.getStyleClass().removeAll("fx-session-dot-ready", "fx-session-dot-busy",
        "fx-session-dot-wait", "fx-session-dot-error");
    statusDot.getStyleClass().add(switch (state) {
      case IDLE -> "fx-session-dot-ready";
      case CONNECTING -> "fx-session-dot-wait";
      case RUNNING -> "fx-session-dot-busy";
      case WAITING, WAITING_QUESTION -> "fx-session-dot-wait";
      case FAILED -> "fx-session-dot-error";
    });

    // 会话头只显示 Agent 名：Working / Ready 等状态短语已移到会话底部活动行。
    boolean hasAgent = agentUnavailable || !agentName.isBlank();
    String agentLabel = agentUnavailable
        ? I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE)
        : (hasAgent ? agentName : I18n.get(I18nKeys.UI_SESSION_AGENT_UNKNOWN));
    metaLabel.setText(agentLabel);
    metaLabel.setVisible(hasAgent);
    metaLabel.setManaged(hasAgent);
    // Agent 名保持默认灰色：运行状态只由左侧圆点表达，不给名字染色。

    // Agent / 模型使用占位文案；思考强度与模式只在 Agent 实际声明后显示。
    // 加载期间各芯片整体隐藏，由加载行独占左侧。
    agentChip.setGraphic(chipContent(agentChip, agentLabel, null));
    agentChip.setAccessibleText(agentLabel);
    agentChip.setVisible(!showLoading);
    agentChip.setManaged(!showLoading);
    boolean active = agentActivity != AgentActivity.READY && agentActivity != AgentActivity.FAILED;
    // 底部活动行与页签共用同一份状态文案，避免 Working / Thinking 两套措辞。
    // READY / FAILED 时 active 为 false 且文案为空，活动行收起、扫光自然停。
    conversation.setActivity(active ? stateText() : "", active);
    String modelLabel = modelName == null || modelName.isBlank()
        ? I18n.get(I18nKeys.UI_COMPOSER_MODEL_UNKNOWN) : modelName;
    modelChip.setGraphic(chipContent(modelChip, modelLabel, null));
    modelChip.setAccessibleText(modelLabel);
    // 模型名被省略时，完整 id 仍需可查：芯片的 tooltip 就是它。
    modelChip.tooltip(modelLabel);
    modelChip.setVisible(!showLoading);
    modelChip.setManaged(!showLoading);
    String effortLabel = availableThoughtLevels.stream()
        .filter(level -> level.value().equals(currentThoughtLevel)).map(SessionThoughtLevel::name)
        .findFirst().orElse(currentThoughtLevel);
    effortChip.setGraphic(chipContent(effortChip, effortLabel, null));
    effortChip.setAccessibleText(effortLabel);
    boolean showEffort = !showLoading && !availableThoughtLevels.isEmpty();
    effortChip.setVisible(showEffort);
    effortChip.setManaged(showEffort);
    String modeLabel = availableModes.stream().filter(mode -> mode.id().equals(currentMode))
        .map(SessionMode::name).findFirst().orElse(currentMode.isBlank()
            ? I18n.get(I18nKeys.UI_CHAT_MODE_PICKER) : currentMode);
    modeChip.setGraphic(chipContent(modeChip, modeLabel,
        LucideIcon.create(LucideIcon.Glyph.LOCK, 13, "fx-mode-chip-icon")));
    modeChip.setAccessibleText(modeLabel);
    modeChip.setVisible(!showLoading && !availableModes.isEmpty());
    modeChip.setManaged(!showLoading && !availableModes.isEmpty());

    input.setPromptText(!workspaceReady
        ? I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)
        : agentUnavailable
            ? I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_AGENT_UNAVAILABLE)
            : restoring
                ? I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_RESTORING)
                : switch (state) {
                  case IDLE, FAILED -> agentName.isBlank()
                      ? I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER)
                      : I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_AGENT, agentName);
                  case RUNNING, CONNECTING -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_RUNNING);
                  case WAITING, WAITING_QUESTION -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_WAITING);
                });

    updateContextPresentation(showLoading);
  }

  /** 加载行文案：说明 Agent / 模型 / 权限 / 上下文正在取。 */
  private String composerLoadingText() {
    return agentName.isBlank()
        ? I18n.get(I18nKeys.UI_COMPOSER_LOADING)
        : I18n.get(I18nKeys.UI_COMPOSER_LOADING_AGENT, agentName);
  }

  /**
   * 上下文计量只在 Agent 上报过用量后出现：{@code usage_update} 通常在回合结束才发，
   * 提前挂一个 {@code Context…} 占位会让新会话看起来永远在加载，所以未知时整块隐藏。
   *
   * @param hidden 整行加载中，上下文一并隐藏
   */
  private void updateContextPresentation(boolean hidden) {
    boolean known = contextSize > 0 && contextUsed >= 0;
    boolean show = !hidden && workspaceReady && known;
    contextMeter.setVisible(show);
    contextMeter.setManaged(show);
    if (!show) {
      return;
    }

    String usedText = formatTokens(contextUsed);
    String sizeText = formatTokens(contextSize);
    int percent = (int) Math.round(contextUsed * 100.0 / contextSize);
    double ratio = Math.min(1, contextUsed / (double) contextSize);
    // 0 长度 + round cap 会画出一个点；占用量为 0 时只留底轨。
    contextValue.setLength(-360 * ratio);
    contextValue.setVisible(ratio > 0);
    boolean warn = contextUsed >= contextSize * CONTEXT_WARN_RATIO;
    contextMeter.pseudoClassStateChanged(CONTEXT_WARN, warn);
    contextTooltip.setText(I18n.get(I18nKeys.UI_COMPOSER_CONTEXT_TOOLTIP, usedText, sizeText, percent));
    contextMeter.setAccessibleText(contextTooltip.getText());
  }

  /**
   * 当前状态文案（不翻译 Agent 名）。
   *
   * @return 展示文案
   */
  private String stateText() {
    return switch (agentActivity) {
      case READY -> I18n.get(I18nKeys.UI_AGENT_STATUS_READY);
      case CONNECTING -> I18n.get(I18nKeys.UI_AGENT_STATUS_CONNECTING);
      // 无运行工具时按流式阶段细分：Waiting / Thinking / Responding；无短语时回落 Thinking。
      case WORKING -> activityPhrase.isBlank()
          ? I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING)
          : activityPhrase;
      case RUNNING_TOOL -> activityPhrase.isBlank()
          ? I18n.get(I18nKeys.UI_SESSION_BUSY)
          : activityPhrase;
      case WAITING_APPROVAL -> I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING_APPROVAL);
      case WAITING_QUESTION -> I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING_QUESTION);
      case CANCELLING -> I18n.get(I18nKeys.UI_AGENT_STATUS_CANCELLING);
      case FAILED -> I18n.get(I18nKeys.UI_SESSION_FAILED);
    };
  }

  /**
   * 设置标题。
   *
   * @param title 标题
   */
  public void setSessionTitle(String title) {
    titleLabel.setText(title == null ? "" : title);
  }

  /**
   * 取标题。
   *
   * @return 标题
   */
  public String sessionTitle() {
    return titleLabel.getText();
  }

  /**
   * 设置 Agent 名。
   *
   * @param name 名称（不翻译）
   */
  public void setAgentName(String name) {
    String next = name == null ? "" : name;
    boolean changed = !next.equals(agentName);
    agentName = next;
    conversation.setAgentName(next);
    if (!next.isBlank()) {
      // 程序化写入真实 Agent（恢复、删除后回落、预加载）即视为可继续使用。
      agentUnavailable = false;
    }
    rebuildDetails();
    updateComposer();
    if (changed) {
      // ACP 命令属于会话：换 Agent 后旧列表不再成立，等新会话的 available_commands_update。
      setAvailableCommands(List.of());
      onSessionMetaChanged.run();
    }
  }

  /**
   * 设置用户消息身份行显示名（别名 / 昵称）；空串恢复默认 You。
   *
   * @param alias 显示名
   */
  public void setUserAlias(String alias) {
    conversation.setUserAlias(alias);
  }

  /**
   * 标记当前会话记录的 Agent 已被删除 / 禁用。
   *
   * <p>清空旧 Agent 名与配置芯片，芯片显示 {@code Agent unavailable}；发送保持禁用，
   * 直到用户从 Agent 选择器里手选一个当前启用的 Agent。</p>
   */
  public void markAgentUnavailable() {
    agentUnavailable = true;
    agentName = "";
    conversation.setAgentName("");
    rebuildDetails();
    rebuildPickers();
    setAvailableCommands(List.of());
    updateComposer();
  }

  /**
   * 解除「Agent 不可用」状态；用户选中新 Agent 后调用。
   */
  public void clearAgentUnavailable() {
    if (!agentUnavailable) {
      return;
    }
    agentUnavailable = false;
    rebuildDetails();
    rebuildPickers();
    updateComposer();
  }

  /**
   * 当前 Agent 名。
   *
   * @return 名称；未连接时为空串
   */
  public String agentName() {
    return agentName;
  }

  /**
   * 注入可选 Agent（来自 acp/acp.json；预览由 fixture 注入）。
   *
   * @param values Agent 列表
   */
  public void setAgents(List<WorkbenchModel.Agent> values) {
    agents = values == null ? List.of() : List.copyOf(values);
    if (agentName.isBlank() && !agentUnavailable) {
      agents.stream()
          .filter(WorkbenchModel.Agent::enabled)
          .findFirst()
          .ifPresent(agent -> {
            agentName = agent.name();
            conversation.setAgentName(agentName);
          });
    }
    rebuildPickers();
    updateComposer();
  }

  /**
   * 清空 Agent 相关的会话配置芯片（模型 / 思考强度 / 模式 / 上下文）。
   *
   * <p>Agent 被删除或禁用后，旧 Agent 声明的这些列表不再成立，必须先清掉，
   * 否则输入器会继续显示已经不存在的模型 / 权限档位。</p>
   */
  public void clearAgentConfig() {
    setModelOptions(List.of(), "");
    setThoughtLevels(List.of(), "");
    setSessionModes(List.of(), "");
    clearContextUsage();
    setImageAttachmentsSupported(false);
  }

  /**
   * 选中 Agent：更新展示名并交给控制器切换到下一个会话。
   *
   * @param agent Agent
   */
  private void selectAgent(WorkbenchModel.Agent agent) {
    agentUnavailable = false;
    agentName = agent.name();
    conversation.setAgentName(agentName);
    agentPopover.hide();
    rebuildDetails();
    rebuildPickers();
    updateComposer();
    onSessionMetaChanged.run();
    onAgentSelected.accept(agent.id());
  }

  /**
   * 选中 Agent 回调。
   *
   * @param callback 回调（参数是配置 id）
   */
  public void setOnAgentSelected(Consumer<String> callback) {
    onAgentSelected = callback == null ? id -> {
    } : callback;
  }

  /**
   * 注册 Manage agents 动作：打开设置页 Agents 分区。
   *
   * @param callback 动作
   */
  public void setOnManageAgents(Runnable callback) {
    onManageAgents = callback == null ? () -> {
    } : callback;
  }

  /**
   * 设置详情浮层里的会话信息。
   *
   * @param id      会话 id（不翻译，空串表示尚未建会话）
   * @param cwd     工作目录（不翻译）
   * @param created 创建时间展示值（不翻译）
   */
  public void setSessionDetails(String id, String cwd, String created) {
    applySessionId(id);
    sessionCwd = cwd == null ? "" : cwd;
    sessionCreated = created == null ? "" : created;
    rebuildDetails();
  }

  /**
   * 只更新详情浮层里的工作目录，保留会话 id 与创建时间。
   *
   * @param cwd 工作目录（不翻译）
   */
  public void setSessionCwd(String cwd) {
    sessionCwd = cwd == null ? "" : cwd;
    rebuildDetails();
  }

  /**
   * 更新详情里的会话 id（服务层建会话后回填）。
   *
   * @param id 会话 id
   */
  public void setSessionId(String id) {
    applySessionId(id);
    rebuildDetails();
  }

  /**
   * 当前 ACP 会话 id（会话列表合并运行态时用）。
   *
   * @return 会话 id；未建立时为空串
   */
  public String sessionId() {
    return sessionId;
  }

  /**
   * 会话 id 变化回调：历史回放 / 新建会话拿到真实 id 后，左栏列表据此同步选中态。
   *
   * @param callback 回调；null 表示清空
   */
  public void setOnSessionIdChanged(Consumer<String> callback) {
    onSessionIdChanged = callback == null ? id -> {
    } : callback;
  }

  /**
   * 只在一个会话 id 真正变化时通知外部，避免重复重建列表。
   *
   * @param id 会话 id
   */
  private void applySessionId(String id) {
    String next = id == null ? "" : id;
    if (next.equals(sessionId)) {
      return;
    }
    sessionId = next;
    onSessionIdChanged.accept(next);
  }

  /**
   * 设置当前模型 id（不翻译）。
   *
   * @param name 模型 id
   */
  private void setModelName(String name) {
    modelName = name == null || name.isBlank() ? "" : name;
    rebuildPickers();
    updateComposer();
    onModelSelected.accept(modelName);
  }

  /**
   * 由服务层注入可选模型（来源：session/new 的 configOptions）。
   *
   * @param models 模型 id 列表
   */
  public void setModelOptions(List<String> models) {
    applyModelOptions(models, null);
  }

  /**
   * 由服务层注入可选模型与 Agent 声明的当前值。
   *
   * <p>
   * 空列表表示能力未就绪，芯片隐藏。current 有效时优先用它，否则当前值不在新列表里时取第一项。
   * </p>
   *
   * @param models  模型 id 列表
   * @param current Agent 声明的当前模型 id
   */
  public void setModelOptions(List<String> models, String current) {
    applyModelOptions(models, current);
  }

  private void applyModelOptions(List<String> models, String current) {
    modelOptions = models == null || models.isEmpty() ? List.of() : List.copyOf(models);
    if (current != null && !current.isBlank() && modelOptions.contains(current)) {
      modelName = current;
    } else if (!modelOptions.contains(modelName)) {
      modelName = modelOptions.isEmpty() ? "" : modelOptions.get(0);
    }
    rebuildPickers();
    updateComposer();
  }

  /**
   * 当前模型 id。
   *
   * @return 模型 id；能力未就绪时为空串
   */
  public String modelName() {
    return modelName;
  }

  /**
   * 设置历史回放状态。
   *
   * @param value true 表示正在回放；此时发送位保留但禁用，Stop 隐藏
   */
  public void setRestoring(boolean value) {
    if (restoring == value) {
      return;
    }
    restoring = value;
    updateComposer();
    // 列表状态在 RUNNING + restoring 时按 Connecting 展示；恢复标记变化本身也必须同步，
    // 不能等下一次 setState（某些本地快照路径会先清 restoring，再落 Idle）。
    onSessionMetaChanged.run();
  }

  /**
   * 是否正在回放历史。
   *
   * @return true 表示回放中
   */
  public boolean isRestoring() {
    return restoring;
  }

  /**
   * 设置状态。
   *
   * @param value 状态
   */
  public void setState(SessionState value) {
    SessionState next = value == null ? SessionState.IDLE : value;
    boolean changed = next != state;
    state = next;
    if (state == SessionState.IDLE) {
      agentActivity = AgentActivity.READY;
      activityPhrase = "";
    } else if (state == SessionState.CONNECTING) {
      agentActivity = AgentActivity.CONNECTING;
    } else if (state == SessionState.RUNNING) {
      if (agentActivity == AgentActivity.READY || agentActivity == AgentActivity.FAILED) {
        agentActivity = AgentActivity.WORKING;
      }
    } else if (state == SessionState.WAITING) {
      agentActivity = AgentActivity.WAITING_APPROVAL;
    } else if (state == SessionState.WAITING_QUESTION) {
      agentActivity = AgentActivity.WAITING_QUESTION;
    } else if (state == SessionState.FAILED) {
      agentActivity = AgentActivity.FAILED;
    }
    updateComposer();
    onStateChanged.run();
    if (changed) {
      onSessionMetaChanged.run();
    }
  }

  /**
   * 设置 Agent 细粒度活动。
   *
   * @param activity 活动阶段
   * @param phrase   运行中工具的状态短语，可为空
   */
  public void setAgentActivity(AgentActivity activity, String phrase) {
    AgentActivity next = activity == null ? AgentActivity.READY : activity;
    String nextPhrase = phrase == null ? "" : phrase;
    // 流式正文每批都会同步活动态：值没变就不重排输入器、不刷状态栏。
    if (next == agentActivity && nextPhrase.equals(activityPhrase)) {
      return;
    }
    agentActivity = next;
    activityPhrase = nextPhrase;
    updateComposer();
    onStateChanged.run();
  }

  /** 当前 Agent 活动阶段。 */
  public AgentActivity agentActivity() {
    return agentActivity;
  }

  /** 状态栏使用的 Agent 活动文案。 */
  public String activityText() {
    return stateText();
  }

  /**
   * 状态变化回调（用于状态栏跟着 Running / Waiting / Failed 更新）。
   *
   * @param callback 回调；null 表示清空
   */
  public void setOnStateChanged(Runnable callback) {
    onStateChanged = callback == null ? () -> {
    } : callback;
  }

  /**
   * 注册会话元数据变化回调（左栏列表就地同步用）。
   *
   * <p>{@link #setState}（仅状态真变）、{@link #setAgentName}（值真变）、
   * {@link #selectAgent} 末尾触发，供 Workbench 把 agent / 状态同步到会话列表行。</p>
   *
   * @param callback 回调；null 表示清空
   */
  public void setOnSessionMetaChanged(Runnable callback) {
    onSessionMetaChanged = callback == null ? () -> {
    } : callback;
  }

  /**
   * 取状态。
   *
   * @return 状态
   */
  public SessionState state() {
    return state;
  }

  /**
   * 回填 Agent 实际模式与确认值；只更新视图，不触发切换回调。
   *
   * @param modes 模式列表
   * @param current 当前模式 ID；未知 ID 原样显示，不擅自选第一项
   */
  public void setSessionModes(List<SessionMode> modes, String current) {
    availableModes = modes == null ? List.of() : List.copyOf(modes);
    currentMode = current == null ? "" : current;
    modeChangePending = false;
    modePopover.hide();
    rebuildPickers();
    updateComposer();
  }

  /** 用户选择只发出意图，当前值等待 Agent 响应或通知回填。 */
  void selectMode(String modeId) {
    if (modeChangePending || restoring || state == SessionState.RUNNING
        || state == SessionState.CONNECTING || state == SessionState.WAITING
        || state == SessionState.WAITING_QUESTION
        || !workspaceReady || availableModes.stream().noneMatch(mode -> mode.id().equals(modeId))
        || modeId.equals(currentMode)) return;
    modeChangePending = true;
    updateComposer();
    onModeSelected.accept(modeId);
  }

  /**
   * 回填 Agent 为当前模型声明的思考强度与确认值。
   *
   * <p>
   * 空列表表示当前模型不支持，芯片隐藏且不占位；切换模型后完全以 Agent 返回为准，
   * 不保留上一模型的档位。
   * </p>
   *
   * @param levels  可选档位
   * @param current 当前值；未知值原样显示
   */
  public void setThoughtLevels(List<SessionThoughtLevel> levels, String current) {
    availableThoughtLevels = levels == null ? List.of() : List.copyOf(levels);
    currentThoughtLevel = current == null ? "" : current;
    effortChangePending = false;
    effortPopover.hide();
    rebuildPickers();
    updateComposer();
  }

  /** 用户选择只发出意图，当前值等待 Agent 确认后回填。 */
  void selectThoughtLevel(String value) {
    if (effortChangePending || restoring || state == SessionState.RUNNING
        || state == SessionState.CONNECTING || state == SessionState.WAITING
        || state == SessionState.WAITING_QUESTION || !workspaceReady
        || availableThoughtLevels.stream().noneMatch(level -> level.value().equals(value))
        || value.equals(currentThoughtLevel)) return;
    effortChangePending = true;
    updateComposer();
    onThoughtLevelSelected.accept(value);
  }

  /**
   * 订阅模式选择；调用方负责写回 Agent。
   *
   * @param callback 回调；{@code null} 表示取消订阅
   */
  public void setOnModeSelected(Consumer<String> callback) {
    onModeSelected = callback == null ? mode -> {
    } : callback;
  }

  /**
   * 取 Agent 已确认的当前模式 ID。
   *
   * @return 模式 ID
   */
  public String currentMode() {
    return currentMode;
  }

  /**
   * 取 Agent 已确认的当前思考强度值。
   *
   * @return 档位值；未声明时为空串
   */
  public String currentThoughtLevel() {
    return currentThoughtLevel;
  }

  /**
   * 永久销毁会话页：解除浮层的场景过滤器与触发绑定，避免场景强引用整棵会话树。
   */
  public void dispose() {
    modelPopover.dispose();
    detailsPopover.dispose();
    agentPopover.dispose();
    modePopover.dispose();
    effortPopover.dispose();
    commandPopover.dispose();
  }

  /**
   * 装载条目。
   *
   * @param items 条目
   */
  public void setItems(List<ConversationItem> items) {
    conversation.setItems(items);
    applyItemSummary(items);
  }

  /**
   * 分批装载历史条目：视图先很快出现首屏，后续批次在后续脉冲补齐。
   *
   * @param items  条目
   * @param onDone 全部渲染完成后的回调，可为 null
   */
  public void setItemsProgressive(List<ConversationItem> items, Runnable onDone) {
    conversation.setItemsProgressive(items, onDone);
    applyItemSummary(items);
  }

  /**
   * 根据条目刷新空态、运行中工具与待审批摘要。
   *
   * @param items 条目
   */
  private void applyItemSummary(List<ConversationItem> items) {
    List<ConversationItem> source = items == null ? List.of() : items;
    emptyThread = source.isEmpty();
    runningSummary = "";
    pendingTool = "";
    String running = "";
    String queued = "";
    for (ConversationItem item : source) {
      if (item instanceof ApprovalRequest request) {
        pendingTool = request.toolName();
      } else if (item instanceof ChatMessage message) {
        for (ToolActivity tool : message.tools()) {
          String summary = tool.target().isBlank()
              ? tool.name() : tool.name() + " " + tool.target();
          if (tool.state() == ToolState.RUNNING) {
            running = summary;
          } else if (tool.state() == ToolState.QUEUED) {
            queued = summary;
          }
        }
      }
    }
    runningSummary = running.isBlank() ? queued : running;
    boolean pending = source.stream().anyMatch(ApprovalRequest.class::isInstance);
    approvalPending.set(pending);
    approvalJump.setVisible(pending);
    approvalJump.setManaged(pending);
    if (pending) {
      conversation.scrollToApproval();
    }
    boolean question = source.stream().anyMatch(QuestionRequest.class::isInstance);
    questionPending = question;
    questionJump.setVisible(question);
    questionJump.setManaged(question);
    if (question) {
      conversation.scrollToQuestion();
    }
  }

  /**
   * 会话流是否为空。
   *
   * @return 没有任何条目时为 true
   */
  public boolean isEmpty() {
    return emptyThread;
  }

  /**
   * 正在运行的工具摘要。
   *
   * @return 形如 {@code Run mvn -q ...}；没有运行中的工具时为空串
   */
  public String runningSummary() {
    return runningSummary;
  }

  /**
   * 待审批的工具名。
   *
   * @return 工具名；没有待审批请求时为空串
   */
  public String pendingTool() {
    return pendingTool;
  }

  /**
   * 追加一个条目（保留流式节点），用于运行中插入审批块。
   *
   * @param item 条目
   */
  public void addItem(ConversationItem item) {
    conversation.appendItem(item);
    emptyThread = false;
    if (item instanceof ApprovalRequest request) {
      pendingTool = request.toolName();
      approvalPending.set(true);
      approvalJump.setVisible(true);
      approvalJump.setManaged(true);
      conversation.scrollToApproval();
    }
    if (item instanceof QuestionRequest request) {
      pendingTool = request.toolName();
      questionPending = true;
      questionJump.setVisible(true);
      questionJump.setManaged(true);
      conversation.scrollToQuestion();
    }
  }

  /**
   * 把审批块就地替换成结果行。
   *
   * @param request 已决定的请求
   * @param result  结果
   */
  public void resolveApproval(ApprovalRequest request, ApprovalResult result) {
    conversation.resolveApproval(request, result);
    pendingTool = "";
    approvalPending.set(false);
    approvalJump.setVisible(false);
    approvalJump.setManaged(false);
  }

  /**
   * 把提问块就地替换成结果行。
   *
   * @param request 待处理的提问
   * @param result  结果
   */
  public void resolveQuestion(QuestionRequest request, QuestionResult result) {
    conversation.resolveQuestion(request, result);
    pendingTool = "";
    questionPending = false;
    questionJump.setVisible(false);
    questionJump.setManaged(false);
  }

  /**
   * 更新当前工具段（运行中实时刷新，不重建消息列）。
   *
   * @param tools 工具活动（顺序即执行顺序）
   */
  public void updateTools(List<ToolActivity> tools) {
    conversation.updateToolSegment(tools);
    emptyThread = false;
    String running = "";
    String queued = "";
    for (ToolActivity tool : tools) {
      String summary = tool.target().isBlank()
          ? tool.displayName() : tool.displayName() + " " + tool.target();
      if (tool.state() == ToolState.RUNNING) {
        running = summary;
      } else if (tool.state() == ToolState.QUEUED) {
        queued = summary;
      }
    }
    runningSummary = running.isBlank() ? queued : running;
  }

  /**
   * 更新当前工具段的临时思考文本；没有工具段时无效果。
   *
   * @param text 推理全文；空串表示退出思考态
   */
  public void setToolThinking(String text) {
    conversation.setToolThinking(text);
  }

  /**
   * 工具段收尾：后续正文另起一条消息。
   */
  public void endToolSegment() {
    conversation.endToolSegment();
  }

  /**
   * 用空态替换正文。
   *
   * @param empty 空态节点
   */
  public void showEmpty(Node empty) {
    emptyThread = true;
    conversation.showEmpty(empty);
    approvalPending.set(false);
    approvalJump.setVisible(false);
    approvalJump.setManaged(false);
    questionPending = false;
    questionJump.setVisible(false);
    questionJump.setManaged(false);
  }

  /**
   * 会话正文。
   *
   * @return 正文
   */
  public ConversationView conversation() {
    return conversation;
  }

  /**
   * 输入框。
   *
   * @return 输入区
   */
  public FTextArea input() {
    return input;
  }

  /**
   * 设置键位绑定集合；为 null 时回落到内置默认。
   *
   * @param bindings 键位绑定
   */
  public void setKeyBindings(KeyBindings bindings) {
    keyBindings = bindings == null ? KeyBindings.defaults() : bindings;
    conversation.setKeyMatcher(keyBindings::matches);
    send.tooltip(composerIdleHint());
  }

  /**
   * 发送回调。
   *
   * @param callback 回调
   */
  public void setOnSend(Consumer<ComposerPayload> callback) {
    onSend = callback == null ? payload -> {
    } : callback;
  }

  /**
   * 入队回调：返回 true 表示控制器接收了载荷，输入器才清空草稿。
   *
   * @param callback 回调
   */
  public void setOnQueue(Function<ComposerPayload, Boolean> callback) {
    onQueue = callback == null ? payload -> false : callback;
  }

  /**
   * 从队列删除一条。
   *
   * @param callback 参数是队列条目 id
   */
  public void setOnQueueRemove(LongConsumer callback) {
    onQueueRemove = callback == null ? id -> {
    } : callback;
  }

  /**
   * 点队列条目取回输入框继续编辑。
   *
   * @param callback 参数是队列条目 id
   */
  public void setOnQueueEdit(LongConsumer callback) {
    onQueueEdit = callback == null ? id -> {
    } : callback;
  }

  /**
   * 立即发送一条排队消息：取消当前回合，等协议收尾后马上开始这一条。
   *
   * @param callback 参数是队列条目 id
   */
  public void setOnQueueForce(LongConsumer callback) {
    onQueueForce = callback == null ? id -> {
    } : callback;
  }

  /**
   * 清空队列。
   *
   * @param callback 回调
   */
  public void setOnQueueClear(Runnable callback) {
    onQueueClear = callback == null ? () -> {
    } : callback;
  }

  /**
   * 暂停后恢复队列。
   *
   * @param callback 回调
   */
  public void setOnQueueResume(Runnable callback) {
    onQueueResume = callback == null ? () -> {
    } : callback;
  }

  /**
   * 当前 Agent 是否支持图片提示词（来自 ACP 握手能力）。
   *
   * @param supported 支持为 {@code true}
   */
  public void setImageAttachmentsSupported(boolean supported) {
    if (imageAttachmentsSupported == supported) {
      return;
    }
    imageAttachmentsSupported = supported;
    updateComposer();
  }

  /**
   * 当前 Agent 是否接受 {@code resource_link} 文件引用（来自 ACP 握手与已知限制）。
   *
   * <p>不接受时附件按钮整体禁用并挂原因 tooltip、拖拽层只提示不接收、粘贴文件直接在
   * 会话流里说明——不让用户把文件挂上去、发出去才吃 {@code -32602}。</p>
   *
   * @param supported 接受为 {@code true}
   */
  public void setFileAttachmentsSupported(boolean supported) {
    if (fileAttachmentsSupported == supported) {
      return;
    }
    fileAttachmentsSupported = supported;
    updateAttachmentAffordance();
    updateComposer();
  }

  /**
   * 当前 Agent 是否只接受会话工作目录内的文件引用（doubao）。
   *
   * @param cwdOnly 只接受工作目录内文件为 {@code true}
   */
  public void setFileAttachmentsCwdOnly(boolean cwdOnly) {
    fileAttachmentsCwdOnly = cwdOnly;
  }

  /** 文件附件入口的可用态：按钮禁用 / tooltip 与拖拽层文案随能力切换。 */
  private void updateAttachmentAffordance() {
    String key = fileAttachmentsSupported
        ? I18nKeys.UI_FILE_ATTACH_HINT : I18nKeys.UI_FILE_UNSUPPORTED_HINT;
    attach.setDisable(!fileAttachmentsSupported);
    attach.tooltip(I18n.get(key));
    attach.setAccessibleText(I18n.get(key));
    dropHint.setText(I18n.get(fileAttachmentsSupported
        ? I18nKeys.UI_FILE_DROP_HINT : I18nKeys.UI_FILE_UNSUPPORTED));
  }

  /**
   * 图片接收失败回调（参数是 i18n key，由应用层放到会话流）。
   *
   * @param callback 回调
   */
  public void setOnImageError(Consumer<String> callback) {
    onImageError = callback == null ? key -> {
    } : callback;
  }

  /**
   * 文件接收失败回调（i18n key + 格式化参数，由应用层放到会话流）。
   *
   * @param callback 回调
   */
  public void setOnAttachmentError(BiConsumer<String, Object[]> callback) {
    onAttachmentError = callback == null ? (key, args) -> {
    } : callback;
  }

  /**
   * 停止回调。
   *
   * @param callback 回调
   */
  public void setOnStop(Runnable callback) {
    onStop = callback == null ? () -> {
    } : callback;
  }

  /**
   * 错误动作回调。
   *
   * @param callback 回调
   */
  public void setOnErrorAction(Consumer<ErrorActionKind> callback) {
    onErrorAction = callback == null ? kind -> {
    } : callback;
    conversation.setOnErrorAction(onErrorAction);
  }

  /**
   * 审批回调。
   *
   * @param decision 选择
   * @param cancel   取消
   */
  public void setOnApproval(BiConsumer<ApprovalRequest, ApprovalOption> decision,
                            Consumer<ApprovalRequest> cancel) {
    conversation.setOnApproval(decision, cancel);
  }

  /**
   * 提问回调。
   *
   * @param answer 提交答案
   * @param cancel 取消
   */
  public void setOnQuestion(BiConsumer<QuestionRequest, Map<String, Object>> answer,
                            Consumer<QuestionRequest> cancel) {
    conversation.setOnQuestionAnswer(answer);
    conversation.setOnQuestionCancel(cancel);
  }

  /**
   * 待审批属性。
   *
   * @return 属性
   */
  public BooleanProperty approvalPendingProperty() {
    return approvalPending;
  }

  /**
   * 重建选择器的本地化标题，Agent 名称与模式内容保留原文。
   */
  public void refreshPickers() {
    rebuildPickers();
    updateComposer();
  }

  /**
   * 让输入框获得焦点；页签不在场景中、或焦点已被其它区域占用时忽略。
   *
   * <p>恢复完成时用空焦点接收初始焦点，避免场景把焦点交给历史消息里第一个可聚焦节点，
   * 导致滚动容器把它滚进视口。用户已经在别处操作时（例如左栏会话列表）不抢焦点。</p>
   */
  public void focusInput() {
    if (getScene() == null) {
      return;
    }
    javafx.scene.Node owner = getScene().getFocusOwner();
    if (owner == null || isInside(owner)) {
      input.requestFocus();
    }
  }

  /**
   * 焦点节点是否属于当前会话页。
   *
   * @param node 焦点节点
   * @return true 表示在当前页内
   */
  private boolean isInside(javafx.scene.Node node) {
    for (javafx.scene.Node current = node; current != null; current = current.getParent()) {
      if (current == this) {
        return true;
      }
    }
    return false;
  }
}
