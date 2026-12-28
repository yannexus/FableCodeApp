package com.fablecode.ui.shell;

import com.fablecode.acp.AcpAuthMethod;
import com.fablecode.acp.AcpSessionService;
import com.fablecode.acp.EffortMemory;
import com.fablecode.acp.ModeMemory;
import com.fablecode.attachment.ComposerPayload;
import com.fablecode.attachment.FileAttachment;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogRedactor;
import com.fablecode.runtime.AppPaths;
import com.fablecode.session.SessionSelection;
import com.fablecode.session.SessionSelectionMemory;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.conversation.ApprovalDecision;
import com.fablecode.ui.conversation.ApprovalOption;
import com.fablecode.ui.conversation.ApprovalOptionKind;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ApprovalResult;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ErrorAction;
import com.fablecode.ui.conversation.ErrorNotice;
import com.fablecode.ui.conversation.ErrorSeverity;
import com.fablecode.ui.conversation.QuestionField;
import com.fablecode.ui.conversation.QuestionOption;
import com.fablecode.ui.conversation.QuestionRequest;
import com.fablecode.ui.conversation.QuestionResult;
import com.fablecode.ui.conversation.SystemNote;
import com.fablecode.ui.conversation.ToolDetailBudget;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.util.Duration;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * 会话控制器：把 {@link AcpSessionService} 的事件写回 {@link SessionPane}（阶段 B 第 1 / 2 项）。
 *
 * <p>
 * 这是 UI 侧唯一的接线点：{@code Workbench} 只在生产路径创建它，预览场景不接真实服务。
 * 服务层的回调可能来自 worker 或协议读线程，统一经 {@link Platform#runLater(Runnable)} 切回
 * JavaFX 应用线程后再碰节点（DESIGN.md §2.1 并发约束）。
 * </p>
 *
 * <p>
 * 本轮闭环：发送 → 流式追加 → 完成 / 取消 / 失败；权限请求 → 行内审批块 → 决定回传协议层。
 * 真实数据源与持久化是阶段 B 后续项。
 * </p>
 */
final class SessionController {

    /** 消息身份行的时间格式：日期 + 时间。 */
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    /** 错误块技术详情上限：保留原生错误主体，避免异常栈撑爆布局。 */
    private static final int FAILURE_DETAIL_MAX = 2_000;

    /** 推理缓冲上限：只保留最近一段，避免长思考反复截取全文。 */
    private static final int THOUGHT_BUFFER_MAX = 4_000;

    /** 流式期间快照节流间隔：约 1 秒写一次，崩溃时最多丢最后一段增量。 */
    private static final long TRANSCRIPT_SAVE_INTERVAL_NANOS = 1_000_000_000L;

    /** 长会话条目阈值：超过后整份快照序列化成本较高，降低流式落盘频率。 */
    private static final int TRANSCRIPT_LARGE_ITEM_THRESHOLD = 400;

    /** 长会话流式落盘最低间隔：约 5 秒一次，仍会在最后一次分片后补写。 */
    private static final long TRANSCRIPT_LARGE_SAVE_INTERVAL_NANOS = 5_000_000_000L;

    /** 本轮提示词开始时的单调时钟读数；小于 0 表示当前没有进行中的实时回合。 */
    private long turnStartedNanos = -1;

    /** 关闭时等待快照落盘的上限；超时只记日志，不能阻塞退出。 */
    private static final long TRANSCRIPT_FLUSH_TIMEOUT_MS = 2_000;

    /** 当前会话页。 */
    private final SessionPane pane;

    /** 项目根目录；工具行把绝对路径收敛成相对路径。 */
    private final Path projectRoot;

    /** 会话服务（懒启动 Agent 子进程）。 */
    private final AcpSessionService service;

    /** 待发送消息队列：只在内存中，随会话生命周期销毁。 */
    private final ComposerQueue queue = new ComposerQueue();

    /** 队列暂停：Stop / 失败后保留队首，等用户点 Send queue 或手动发一条新消息恢复。 */
    private boolean queuePaused;

    /**
     * 队列「立即发送」待启动的载荷：先取消当前回合，等协议终态到达后再开始，
     * 避免在 ACP 仍在收尾时覆盖旧回合。为空表示没有强制插队请求。
     */
    private ComposerPayload forcedPayload;

    /** 实际发送新一轮的入口；测试可注入以避免拉起真实 Agent 子进程。 */
    private Consumer<ComposerPayload> promptSender;

    /** 本地会话正文快照；恢复时优先读取，避免长会话每次依赖 Agent 回放。 */
    private final SessionTranscriptStore transcriptStore;

    /** 快照串行写入线程：磁盘 IO 不占 JavaFX 应用线程。 */
    private final ExecutorService transcriptWriter;

    /** 快照串行读取线程：长会话 JSON 解析不占 JavaFX 应用线程。 */
    private final ExecutorService transcriptLoader;

    /** 待写入快照：写线程只取最新一份，避免长会话序列化堆积。 */
    private final AtomicReference<TranscriptSnapshot> pendingTranscript = new AtomicReference<>();

    /** 是否已有一个写任务在队列里（保证同一时刻只排一个）。 */
    private final AtomicBoolean transcriptWriteScheduled = new AtomicBoolean(false);

    /** 流式尾段补写定时器：节流窗口内的分片在最后一次之后 1 秒补写。 */
    private final PauseTransition transcriptSaveDelay = new PauseTransition(Duration.seconds(1));

    /** 上次快照时间（{@link System#nanoTime()}）。 */
    private long lastTranscriptSaveNanos;

    /** 已完成的会话条目；下次整表重建时用它保持内容一致。 */
    private final List<ConversationItem> items = new ArrayList<>();

    /** 是否有一轮提示词在进行中（{@code volatile}：服务回调线程读它判断回放丢弃）。 */
    private volatile boolean sending;

    /** 协议回合已结束，但子代理等工具仍未收尾：会话保持运行中，等最后一个工具终态。 */
    private boolean pendingTerminal;

    /** 用户主动 Stop 过：迟到的子代理更新不再把状态提回运行中。 */
    private boolean stoppedAfterTerminal;

    /** 是否正在恢复历史会话（回放期间禁止发送 / 停止）。 */
    private boolean restoring;

    /** 历史会话记录的 Agent 已被删除 / 禁用：恢复只展示本地快照，发送需先手选 Agent。 */
    private boolean agentSelectionRequired;

    /** 从上次会话页签延迟恢复：已展示本地快照但尚未连接 Agent，点开页签时才连接。 */
    private boolean deferredRestore;

    /** 延迟恢复时记下的会话 Agent 配置 id 与显示名。 */
    private String deferredAgentId = "";
    private String deferredAgentName = "";

    /** 延迟恢复的会话记录里的 Agent 是否已被删除 / 禁用。 */
    private boolean deferredAgentUnavailable;

    /**
     * 本次恢复是否已经展示了本地历史；ACP 回放只恢复连接，不再构建显示模型。
     *
     * <p>{@code volatile}：{@link #enqueueEvent} 在服务回调线程（非 FX 线程）用它决定是否丢弃
     * 回放增量。它只在 FX 线程写，写入永远发生在允许新一轮发送之前，而每条事件的读取都发生在
     * 该事件产生之后——因此读到 {@code false} 时一定不存在被误丢的实时事件，只需要保证可见性。</p>
     */
    private volatile boolean localHistoryRestored;

    /** 本地历史是否已经全部分批渲染完成。 */
    private boolean localHistoryRendered;

    /** 当前会话页是否正在等待本地快照解析；解析期间即使 Agent 先报未登录也要补上历史。 */
    private boolean localSnapshotPending;

    /** 本地恢复渲染期间到达、需要等渲染完成后追加的条目。 */
    private final List<ConversationItem> deferredRestoreItems = new ArrayList<>();

    /** 当前会话 id，用于本地快照命名；新会话在 Started 后回填。 */
    private String transcriptSessionId = "";

    /** 页签关闭后忽略已排入 JavaFX 队列的服务事件（{@code volatile}：服务回调线程也会读它）。 */
    private volatile boolean closed;

    /** 串行事件缓冲：后台线程只入队，FX 每脉冲批量消费一次。 */
    private final Queue<AcpSessionService.Event> pendingEvents = new ConcurrentLinkedQueue<>();

    /** 是否已经安排启动帧驱动，避免每个事件都投递 runLater。 */
    private final AtomicBoolean frameScheduled = new AtomicBoolean(false);

    /** 帧驱动：每脉冲最多排空一批事件，避免同一帧内反复重建正文。 */
    private AnimationTimer frameDriver;

    /** 帧驱动是否正在运行（只在 FX 线程读写）。 */
    private boolean frameDriverRunning;

    /** 已应用的正文批次数（回归用：同帧相邻分片应合并为 1）。 */
    private int textBatches;

    /** 已请求取消，等待协议终态；期间保持 Cancelling 文案。 */
    private boolean cancelling;

    /** 当前待处理的审批块；同一时刻只会有一条。 */
    private ApprovalRequest activeApproval;

    /** 当前待处理的提问块；同一时刻只会有一条（Agent 提问串行出现）。 */
    private QuestionRequest activeQuestion;

    /** 当前展示的 ACP 登录入口错误块；登录成功后从条目里移除。 */
    private ErrorNotice authNotice;

    /** 最近一次 auth_required 给出的认证方式（登录弹窗读取）。 */
    private List<AcpAuthMethod> lastAuthMethods = List.of();

    /** 登录弹窗的进度回调；同一时刻只对应一个弹窗。 */
    private AuthListener authListener;

    /** 登录弹窗回调：非终端型认证结果。 */
    interface AuthListener {

        /**
         * 登录成功。
         *
         * @param resuming true 表示服务正在自动续跑被中断的操作
         */
        void onAuthenticated(boolean resuming);

        /**
         * 登录失败。
         *
         * @param detail 原始错误说明，可为空
         */
        void onFailed(String detail);
    }

    /** 本轮提示词原文；会话开始回调用它生成列表标题。 */
    private String lastPrompt = "";

    /**
     * 恢复会话时索引记录里的 Agent 显示名。恢复期间页签可能还没拿到 Started（客户端已预加载），
     * 此时芯片 / 列表行 / 索引都不能退回默认 Agent；直到用户主动改 Agent 或发新提示词才解除固定。
     */
    private String restoredAgentName = "";

    /** 本轮已出现的工具调用；键为协议 toolCallId，顺序即首次出现顺序。 */
    private final Map<String, ToolCallEntry> toolCalls = new LinkedHashMap<>();

    /** 被合并的 toolCallId → 复用的既有调用 id；同一文件连续编辑只保留一行。 */
    private final Map<String, String> toolAliases = new HashMap<>();

    /** 当前是否有一条工具段消息挂在会话流末尾。 */
    private boolean toolSegmentOpen;

    /** 工具段在 items 中的插入位置（-1 表示未打开）；审批块可能插在工具段之后。 */
    private int toolSegmentIndex = -1;

    /** 本轮所有工具段；跨正文后迟到的更新按 toolCallId 回写原段。 */
    private final List<ToolSegment> toolSegments = new ArrayList<>();

    /** toolCallId → 所属工具段；避免每次工具更新都线性扫描全部段。 */
    private final Map<String, ToolSegment> toolSegmentByCall = new HashMap<>();

    /** 一段工具行：包含的 toolCallId 与已定稿消息。 */
    private static final class ToolSegment {
        /** 本段工具，按首次出现顺序。 */
        private final List<String> ids = new ArrayList<>();
        /** 已写入 items 的定稿消息；{@code null} 表示仍是活动段。 */
        private ChatMessage message;
        /** 是否仍是活动段；关闭后新工具另起一段。 */
        private boolean open;
    }

    /**
     * 当前推理段累积文本；只用于工具组总行的临时思考态，不写入消息历史。
     */
    private final StringBuilder thought = new StringBuilder();

    /** 当前 Agent 正文段的首字时间；历史回放未提供时间时留空，不伪造。 */
    private String responseTime = "";

    /** 本轮流式阶段：无运行工具时据此区分等待 / 思考 / 输出回答。 */
    enum StreamPhase {
        /** 尚未收到任何输出。 */
        NONE,
        /** 最近一段是推理。 */
        THOUGHT,
        /** 最近一段是正文回答。 */
        TEXT
    }

    /** 当前流式阶段；按段切换而非逐 chunk 切换，避免底部文案抖动。 */
    private StreamPhase streamPhase = StreamPhase.NONE;

    /**
     * 无运行工具时的底部短语：按流式阶段区分等待 / 思考 / 输出回答。
     *
     * @param phase 当前流式阶段
     * @return 已本地化的短语
     */
    static String workingPhrase(StreamPhase phase) {
        return switch (phase) {
            case TEXT -> I18n.get(I18nKeys.UI_AGENT_STATUS_RESPONDING);
            case THOUGHT -> I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING);
            case NONE -> I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING);
        };
    }

    /**
     * 当前回合的底部短语。
     *
     * @return 已本地化的短语
     */
    private String workingPhrase() {
        return workingPhrase(streamPhase);
    }

    /** 会话活动回调（会话索引记录用）；默认什么都不做。 */
    private Consumer<SessionActivity> onActivity = activity -> {
    };

    /** 通知回调（应用内通知 + 桌面提醒）；默认什么都不做。 */
    private Consumer<Notice> onNotice = notice -> {
    };

    /** 会话选择读写；Workbench 创建页签后注入索引实现，未注入时为空实现。 */
    private final SelectionMemoryHolder selectionMemory = new SelectionMemoryHolder();

    /**
     * 绑定到会话页。
     *
     * @param pane        会话页
     * @param projectRoot 项目根目录，可为 null
     */
    SessionController(SessionPane pane, Path projectRoot) {
        this(pane, projectRoot, new SessionTranscriptStore(new ObjectMapper(),
                AppPaths.sessionTranscriptsDirectory()));
    }

    /**
     * 绑定到会话页，并注入本地快照存储（测试可传临时目录）。
     *
     * @param pane            会话页
     * @param projectRoot     项目根目录，可为 null
     * @param transcriptStore 本地快照存储，可为 null（仅禁用持久化）
     */
    SessionController(SessionPane pane, Path projectRoot, SessionTranscriptStore transcriptStore) {
        this(pane, projectRoot, transcriptStore, true);
    }

    /**
     * 绑定到会话页，可跳过构造期 Agent 预加载（从上次页签延迟恢复的会话用）。
     *
     * @param pane         会话页
     * @param projectRoot  项目根目录，可为 null
     * @param preloadAgent true 表示构造时预加载默认 Agent；延迟恢复传 false
     */
    SessionController(SessionPane pane, Path projectRoot, boolean preloadAgent) {
        this(pane, projectRoot, new SessionTranscriptStore(new ObjectMapper(),
                AppPaths.sessionTranscriptsDirectory()), preloadAgent);
    }

    /**
     * 全参构造。
     *
     * @param pane            会话页
     * @param projectRoot     项目根目录，可为 null
     * @param transcriptStore 本地快照存储，可为 null（仅禁用持久化）
     * @param preloadAgent    true 表示构造时预加载默认 Agent；延迟恢复传 false
     */
    SessionController(SessionPane pane, Path projectRoot, SessionTranscriptStore transcriptStore,
            boolean preloadAgent) {
        this.pane = pane;
        this.projectRoot = projectRoot;
        this.transcriptStore = transcriptStore;
        this.transcriptWriter = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fablecode-session-transcript");
            thread.setDaemon(true);
            return thread;
        });
        this.transcriptLoader = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fablecode-session-snapshot");
            thread.setDaemon(true);
            return thread;
        });
        this.transcriptSaveDelay.setOnFinished(event -> saveTranscript());
        this.service = new AcpSessionService(this::enqueueEvent,
                projectRoot == null ? com.fablecode.runtime.AppPaths.projectRoot() : projectRoot,
                new SettingsEffortMemory(),
                new SettingsModeMemory(),
                selectionMemory,
                () -> SettingsRuntime.current().commandRunner());
        this.promptSender = service::send;
        pane.setOnSend(this::send);
        pane.setOnQueue(this::enqueue);
        pane.setOnQueueRemove(this::removeQueued);
        pane.setOnQueueEdit(this::editQueued);
        pane.setOnQueueForce(this::forceQueued);
        pane.setOnQueueClear(this::clearQueue);
        pane.setOnQueueResume(this::resumeQueue);
        pane.setOnImageError(key -> appendSystemNote(SystemNote.error(key)));
        pane.setOnAttachmentError((key, args) -> appendSystemNote(SystemNote.error(key, args)));
        pane.setOnStop(this::stop);
        pane.setOnApproval(this::decide, this::cancelApproval);
        pane.setOnQuestion(this::answerQuestion, this::cancelQuestion);
        pane.setOnAgentSelected(this::selectAgent);
        pane.setOnModelSelected(service::selectModel);
        pane.setOnModeSelected(service::selectMode);
        pane.setOnThoughtLevelSelected(service::selectThoughtLevel);
        // 有真实项目与可用 Agent 才预加载模型，不需要先发送消息。
        // 预加载期间输入器用一行流光文字替代各芯片，直到 Models 回填完成。
        // 2026-11-27：预加载恢复。启动不再自动开空页签（见 Workbench 启动分支），
        // 所以这里的预加载只发生在「用户真的要用的会话页签」上，不会再出现闲置页签白占进程。
        // 从上次页签延迟恢复的会话也不在这里预加载：点开页签后才连接 Agent。
        if (preloadAgent && projectRoot != null && !pane.agentName().isBlank()) {
            pane.setComposerLoading(true);
            service.prepareAgent("");
        }
    }

    /**
     * 一次会话活动（会话 id 已确定时上报，用于写会话索引）。
     *
     * @param sessionId ACP 会话 id
     * @param agentName Agent 显示名
     * @param prompt    本轮提示词；只有会话开始时非空，用于生成标题
     * @param at        活动时间
     */
    record SessionActivity(String sessionId, String agentName, String prompt, Instant at) {
    }

    /** 需要提醒用户的会话事件；文案由应用层映射，控制器只给类型与细节。 */
    enum NoticeKind {
        /** 回合正常完成（含子代理收尾）。 */
        TURN_COMPLETED,
        /** 等待用户审批。 */
        WAITING_APPROVAL,
        /** 等待用户回答提问。 */
        WAITING_QUESTION,
        /** 回合或恢复失败。 */
        FAILED
    }

    /**
     * 一条通知。
     *
     * @param kind   事件类型
     * @param detail 细节（工具名 / 已本地化的失败摘要）；可为空串
     */
    record Notice(NoticeKind kind, String detail) {
    }

    /** 协议回合未收尾或历史仍在回放时，不允许改变仓库。 */
    boolean isBusy() {
        return sending || restoring || pendingTerminal;
    }

    /**
     * 当前会话使用的 Agent 配置 id（未建连时是用户选定的 id）。
     *
     * @return Agent 配置 id；尚未选择时为空串
     */
    String agentId() {
        return service.currentAgentId();
    }

    /**
     * 记录应用分支切换提示，不发给 Agent，也不重建 ACP 会话。
     *
     * @param branch         目标分支
     * @param dirtyConfirmed 是否在未提交更改的情况下确认切换
     */
    void branchSwitched(String branch, boolean dirtyConfirmed) {
        SystemNote note = dirtyConfirmed
                ? SystemNote.warning(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCHED_DIRTY, branch)
                : SystemNote.info(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCHED, branch);
        appendSystemNote(note);
    }

    /**
     * 记录分支切换失败：危险级系统提示，不弹窗；分支条仍保留详细原因。
     *
     * @param branch    目标分支
     * @param reasonKey 失败原因的 i18n key
     */
    void branchSwitchFailed(String branch, String reasonKey) {
        String key = reasonKey == null || reasonKey.isBlank()
                ? I18nKeys.UI_GIT_SWITCH_FAILED : reasonKey;
        appendSystemNote(SystemNote.error(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCH_FAILED, branch, I18n.get(key)));
    }

    /** 插入提示前定稿当前段，确保历史与可见顺序一致，但不清空/重建实时节点。 */
    private void appendSystemNote(SystemNote note) {
        finalizeStreaming();
        closeToolSegment();
        items.add(note);
        pane.addItem(note);
        saveTranscript();
    }

    /**
     * 注册会话活动回调。
     *
     * <p>只在「会话 id 已拿到」之后触发：Started 一次（带提示词），每轮收尾一次（不带）。</p>
     *
     * @param handler 回调
     */
    void setOnSessionActivity(Consumer<SessionActivity> handler) {
        onActivity = handler == null ? activity -> {
        } : handler;
    }

    /**
     * 注入会话选择读写实现（通常由 Workbench 提供会话索引支持）。
     *
     * @param memory 选择读写；null 表示不持久化
     */
    void setSelectionMemory(SessionSelectionMemory memory) {
        selectionMemory.delegate = memory == null ? SessionSelectionMemory.NONE : memory;
    }

    /**
     * 注册通知回调。
     *
     * @param handler 回调
     */
    void setOnNotice(Consumer<Notice> handler) {
        onNotice = handler == null ? notice -> {
        } : handler;
    }

    /**
   * 切换 Agent：只在空闲时生效，下一次发送会用新 Agent 重新建会话。
     *
     * @param agentId 配置 id
     */
    void selectAgent(String agentId) {
        if (isBusy()) {
            return;
        }
        String next = agentId == null ? "" : agentId;
        // 用户已手选一个当前启用的 Agent：解除「Agent unavailable」闸门并允许重新预加载。
        agentSelectionRequired = false;
        pane.clearAgentUnavailable();
        // 用户主动换 Agent：解除恢复记录的固定，后续 Started 以真实启动的 Agent 为准。
        restoredAgentName = "";
        // 重复选择当前 Agent（配置重载 / 误点当前项）不是换上下文：清掉会话 id 会让列表
        // 选中态、页签映射和运行态同步全部丢失，只刷新模型列表即可。
        if (!next.isBlank() && next.equals(service.currentAgentId())) {
            pane.setComposerLoading(true);
            service.prepareAgent(next);
            return;
        }
        pane.setModelOptions(List.of(), "");
        pane.setThoughtLevels(List.of(), "");
        pane.setSessionModes(List.of(), "");
        pane.setSessionId("");
        // 换 Agent 等于清空上下文：旧会话 id 与本地历史都不再属于新会话。
        transcriptSessionId = "";
        localHistoryRestored = false;
        // 旧用量与旧模型窗口都不再成立。
        pane.clearContextUsage();
        pane.setComposerLoading(true);
        service.prepareAgent(next);
    }

    /**
     * 关闭服务并释放资源。
     *
     * <p>只有页签真的被关掉时才终止控制器；切工作区只是给已有页签换服务，
     * 由 {@link #rebind(Path)} 处理，不能借关闭路径把正在跑的回合杀掉。</p>
     */
    void close() {
        closed = true;
        pendingEvents.clear();
        queue.clear();
        queuePaused = false;
        forcedPayload = null;
        stopFrameDriver();
        transcriptSaveDelay.stop();
        flushTranscript();
        transcriptWriter.shutdown();
        transcriptLoader.shutdownNow();
        service.close();
    }

    /**
     * 换工作区：把后续会话的 cwd 换成新目录，不打断已建立的连接。
     *
     * <p>不走 {@link #close()} 也不重建控制器：页签、正在跑的回合、历史展示都保持原样，
     * 只有下一次新建 / 恢复会话时才按新 cwd 拉起 Agent 子进程。</p>
     *
     * @param cwd 新工作目录
     */
    void rebind(Path cwd) {
        if (cwd == null) {
            return;
        }
        Path next = cwd.toAbsolutePath().normalize();
        service.rebind(next);
        pane.setSessionCwd(next.toString());
        // 队列随工作区切换清空：旧目录的附件引用 / 上下文不再适用。
        clearQueue();
    }

    /**
     * 最近一次 auth_required 的认证方式；没有时回退读取服务缓存。
     *
     * @return 认证方式；Agent 未声明时为空列表
     */
    List<AcpAuthMethod> authMethods() {
        if (!lastAuthMethods.isEmpty()) {
            return lastAuthMethods;
        }
        return service.authMethods();
    }

    /**
     * 按指定方式登录（非终端型）。结果通过 {@link AuthListener} 回调。
     *
     * @param methodId 认证方式 id
     * @param listener 进度回调
     */
    void authenticate(String methodId, AuthListener listener) {
        this.authListener = listener;
        service.authenticate(methodId);
    }

    /** 取消当前登录弹窗的回调绑定。 */
    void clearAuthListener() {
        this.authListener = null;
    }

    /**
     * 终端型认证方式的启动参数。
     *
     * @param method 认证方式
     * @return 启动参数；不可用时为 null
     */
    AcpSessionService.TerminalAuthSpec terminalAuthSpec(AcpAuthMethod method) {
        return service.terminalAuthSpec(method);
    }

    /** 内置登录终端成功退出后调用：重连并自动续跑被中断的操作。 */
    void terminalAuthenticated() {
        service.completeTerminalAuth();
    }

    /**
     * 当前会话 id（与页面标题栏里的会话 id 同源）。
     *
     * @return 会话 id；尚未建立会话时为空串
     */
    String sessionId() {
        String id = pane.sessionId();
        if (id != null && !id.isBlank()) {
            return id;
        }
        // 页签展示 id 可能因 Started 空 id / 重复选择 Agent 被暂时清空；控制器仍持有本次会话
        // 的 transcript id，列表同步与选中态都应以它兜底，避免把运行中的会话当成 IDLE。
        String known = transcriptSessionId;
        return known == null ? "" : known.trim();
    }

    /**
     * 恢复历史会话：优先展示本地快照，同时由服务在后台恢复 ACP 连接。
     *
     * <p>
     * 本地有快照时不再把 ACP 回放构建成界面模型：回放仍会消耗上千条事件，
     * 长会话正是卡顿来源；连接完成后用户可直接继续发送。只有没有本地快照的旧会话
     * 才沿用 ACP 回放路径，并在渲染完成后补写本地快照。
     * </p>
     *
     * @param sessionId 会话 ID
     * @param agentId   Agent 配置 id；空串表示用默认 Agent
     * @param agentName 会话记录里的 Agent 显示名；恢复期间以它为准，避免退回默认 Agent
     */
    void restore(String sessionId, String agentId, String agentName) {
        if (sending || restoring || sessionId == null || sessionId.isBlank()) {
            return;
        }
        restoring = true;
        stoppedAfterTerminal = false;
        pendingTerminal = false;
        turnStartedNanos = -1;
        // 恢复历史 = 新的会话上下文：旧队列不再适用。
        clearQueue();
        restoredAgentName = agentName == null ? "" : agentName.trim();
        localHistoryRestored = false;
        localHistoryRendered = false;
        localSnapshotPending = false;
        deferredRestoreItems.clear();
        transcriptSessionId = sessionId.trim();
        lastPrompt = "";
        activeApproval = null;
        activeQuestion = null;
        resetToolModel();
        items.clear();
        pane.setSessionId(sessionId);
        // 先把芯片切到记录里的 Agent，再进 RUNNING：左下角列表的就地同步 / 失败时的索引回写
        // 都读页签当前值，晚一步就会把默认 Agent 当成会话 Agent 写回去。
        if (!restoredAgentName.isBlank()) {
            pane.setAgentName(restoredAgentName);
        }
        // 历史回放是连接过程，不是可停止的任务：发送位保留但禁用，等 HistoryLoaded 再恢复。
        pane.setRestoring(true);
        // Agent / 模型初始化期间用整行流光占位，Models 回填后由事件收起到芯片。
        // 延迟恢复的页签构造期没有预加载，激活后走这里同样需要流光。
        pane.setComposerLoading(true);
        // 先进入回放批处理，再切换状态：活动行从一开始就走视口底部浮层，
        // 不会在消息列重建前挂到顶部（恢复瞬间 Connecting 位置错乱）。
        pane.setItems(items);
        pane.conversation().beginHistoryReplay();
        pane.setState(WorkbenchModel.SessionState.CONNECTING);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.CONNECTING, "");
        if (agentId != null && !agentId.isBlank()) {
            service.selectAgent(agentId);
        }
        service.restore(sessionId);
        loadLocalSnapshot(transcriptSessionId);
    }

    /**
     * 恢复历史会话，但记录里的 Agent 已被删除 / 禁用：只展示本地快照，不建立 ACP 连接。
     *
     * <p>ACP 会话与 Agent 绑定，换 Agent 无法复用旧上下文；因此这里不调 {@code session/load}，
     * 而是把页签落到空闲态并要求用户先手选一个当前启用的 Agent。没有本地快照时直接收尾，
     * 不让界面停在 Connecting。</p>
     *
     * @param sessionId 会话 ID
     */
    void restoreUnavailable(String sessionId) {
        if (sending || restoring || sessionId == null || sessionId.isBlank()) {
            return;
        }
        agentSelectionRequired = true;
        restoring = true;
        stoppedAfterTerminal = false;
        pendingTerminal = false;
        // 恢复历史 = 新的会话上下文：旧队列不再适用。
        clearQueue();
        restoredAgentName = "";
        localHistoryRestored = false;
        localHistoryRendered = false;
        localSnapshotPending = false;
        deferredRestoreItems.clear();
        transcriptSessionId = sessionId.trim();
        lastPrompt = "";
        activeApproval = null;
        activeQuestion = null;
        resetToolModel();
        items.clear();
        pane.setSessionId(sessionId);
        pane.markAgentUnavailable();
        // 构造期预加载的默认 Agent 芯片全部作废；Events 也会在 onEvent 入口被丢弃。
        pane.clearAgentConfig();
        pane.setComposerLoading(false);
        pane.setRestoring(true);
        pane.setItems(items);
        pane.conversation().beginHistoryReplay();
        pane.setState(WorkbenchModel.SessionState.CONNECTING);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.CONNECTING, "");
        if (transcriptStore == null || !transcriptStore.exists(transcriptSessionId)) {
            // 没有本地快照可展示：直接落空闲态，芯片保持 Agent unavailable，等用户手选。
            finishRestoreView();
            return;
        }
        loadLocalSnapshot(transcriptSessionId);
    }

    /**
     * 从上次打开的页签延迟恢复：只展示本地快照，不拉起 Agent 子进程、不建立 ACP 连接。
     *
     * <p>页签第一次被激活时由 {@link #resumeDeferredRestore()} 走正常恢复流程连接 Agent；
     * 在那之前输入区保持禁用，避免未连接就发送变成新建会话。</p>
     *
     * @param sessionId       会话 ID
     * @param agentId         Agent 配置 id；空串表示记录里没有可用 Agent
     * @param agentName       会话记录里的 Agent 显示名
     * @param agentUnavailable Agent 是否已被删除 / 禁用
     */
    void restoreDeferred(String sessionId, String agentId, String agentName,
            boolean agentUnavailable) {
        if (closed || sending || restoring || sessionId == null || sessionId.isBlank()) {
            return;
        }
        deferredRestore = true;
        deferredAgentId = agentId == null ? "" : agentId;
        deferredAgentName = agentName == null ? "" : agentName.trim();
        deferredAgentUnavailable = agentUnavailable;
        restoredAgentName = deferredAgentName;
        localHistoryRestored = false;
        localHistoryRendered = false;
        localSnapshotPending = false;
        deferredRestoreItems.clear();
        transcriptSessionId = sessionId.trim();
        pane.setSessionId(transcriptSessionId);
        if (!deferredAgentName.isBlank()) {
            pane.setAgentName(deferredAgentName);
        }
        if (agentUnavailable) {
            pane.markAgentUnavailable();
        }
        pane.clearAgentConfig();
        // 未激活的延迟恢复页签只预览快照，不亮 Agent 初始化流光；激活走 restore() 时再亮起。
        pane.setComposerLoading(false);
        pane.setRestoring(true);
        loadDeferredSnapshot(transcriptSessionId);
    }

    /**
     * 配置里的 Agent 显示名变化后，同步页签与恢复记录里的名称（不重建 ACP 连接）。
     *
     * @param name 配置中的最新显示名
     */
    void refreshAgentDisplayName(String name) {
        String next = name == null ? "" : name.trim();
        if (next.isBlank()) {
            return;
        }
        if (!restoredAgentName.isBlank()) {
            restoredAgentName = next;
        }
        if (!deferredAgentName.isBlank()) {
            deferredAgentName = next;
        }
        pane.setAgentName(next);
    }

    /**
     * 当前页签是否仍停在「只预览本地快照、尚未连接 Agent」的延迟恢复状态。
     *
     * @return true 表示尚未连接
     */
    boolean isDeferredRestore() {
        return deferredRestore;
    }

    /**
     * 用户第一次激活延迟恢复的页签：现在才走正常恢复流程连接 Agent。
     */
    void resumeDeferredRestore() {
        if (!deferredRestore || closed) {
            return;
        }
        String id = transcriptSessionId;
        String agentId = deferredAgentId;
        String agentName = deferredAgentName;
        boolean unavailable = deferredAgentUnavailable;
        deferredRestore = false;
        deferredAgentId = "";
        deferredAgentUnavailable = false;
        restoring = false;
        if (unavailable) {
            restoreUnavailable(id);
        } else {
            restore(id, agentId, agentName);
        }
    }

    /**
     * 延迟恢复页签的后台快照读取：只解析本地快照，不触碰 Agent 服务。
     *
     * @param sessionId 会话 ID
     */
    private void loadDeferredSnapshot(String sessionId) {
        if (transcriptStore == null || transcriptLoader.isShutdown()
                || sessionId == null || sessionId.isBlank()
                || !transcriptStore.exists(sessionId)) {
            return;
        }
        transcriptLoader.execute(() -> {
            List<ConversationItem> local = transcriptStore.load(sessionId);
            if (local.isEmpty()) {
                return;
            }
            Platform.runLater(() -> applyDeferredSnapshot(sessionId, local));
        });
    }

    /**
     * 延迟恢复的本地快照就绪：只渲染条目，不改变页签状态（仍等激活后再连接）。
     *
     * @param sessionId 会话 ID
     * @param local     快照条目
     */
    private void applyDeferredSnapshot(String sessionId, List<ConversationItem> local) {
        if (closed || !deferredRestore || !sessionId.equals(transcriptSessionId)) {
            return;
        }
        items.clear();
        items.addAll(local);
        pane.setItemsProgressive(items, null);
    }

    /**
     * 后台读取本地快照；命中后回到 FX 线程替换回放模型。
     *
     * <p>长会话快照可达数百 KB，JSON 解析放在专用线程，避免打开会话的瞬间阻塞界面。</p>
     *
     * @param sessionId 会话 ID
     */
    private void loadLocalSnapshot(String sessionId) {
        if (transcriptStore == null || transcriptLoader.isShutdown()
                || sessionId == null || sessionId.isBlank()
                || !transcriptStore.exists(sessionId)) {
            return;
        }
        localSnapshotPending = true;
        transcriptLoader.execute(() -> {
            List<ConversationItem> local = transcriptStore.load(sessionId);
            Platform.runLater(() -> applyLocalSnapshot(sessionId, local));
        });
    }

    /**
     * 本地快照就绪：替换 ACP 回放模型并分批渲染。
     *
     * @param sessionId 会话 id
     * @param local     快照条目
     */
    private void applyLocalSnapshot(String sessionId, List<ConversationItem> local) {
        if (closed || !sessionId.equals(transcriptSessionId)) {
            return;
        }
        localSnapshotPending = false;
        if (local.isEmpty()) {
            return;
        }
        // 恢复期间 Agent 可能先报未登录（此时 restoring 已收尾）；认证失败不丢弃本地历史，
        // 仍把快照铺到消息列，登录错误块会留在历史末尾。
        if (!restoring && authNotice == null) {
            return;
        }
        localHistoryRestored = true;
        items.clear();
        items.addAll(local);
        if (authNotice != null) {
            items.add(authNotice);
            deferredRestoreItems.remove(authNotice);
        }
        // 快照已经给出完整历史，后续回放增量与界面无关，直接丢弃。
        pendingEvents.removeIf(SessionController::isDiscardedReplay);
        resetToolModel();
        pane.setItemsProgressive(items, this::finishLocalHistoryRender);
    }

    /**
     * 清空本轮工具合并状态；切换到本地快照或新回合时调用。
     */
    private void resetToolModel() {
        toolCalls.clear();
        toolAliases.clear();
        toolSegments.clear();
        toolSegmentByCall.clear();
        toolSegmentOpen = false;
        toolSegmentIndex = -1;
        thought.setLength(0);
        responseTime = "";
        streamPhase = StreamPhase.NONE;
    }

    /**
     * 用户发送一条提示词（文本 + 可选图片）。
     *
     * <p>空闲时立即发送；运行 / 等待审批 / 等待提问时进入队列（输入器忙时会走
     * {@link #enqueue}）。手动发送成功会解除队列暂停。</p>
     *
     * @param payload 输入载荷
     */
    private void send(ComposerPayload payload) {
        if (agentSelectionRequired || payload == null || payload.isEmpty()) {
            return;
        }
        if (sending || restoring || pendingTerminal) {
            enqueue(payload);
            return;
        }
        queuePaused = false;
        startTurn(payload);
        publishQueue();
    }

    /**
     * 把载荷加入待发送队列。
     *
     * @param payload 输入载荷
     * @return true 表示已接收；队列已满 / 恢复中 / 空载荷返回 false
     */
    private boolean enqueue(ComposerPayload payload) {
        if (agentSelectionRequired || payload == null || payload.isEmpty() || restoring || queue.isFull()) {
            return false;
        }
        // 边界：界面已经落回空闲 / 失败时点 Queue 等同于立即发送，不把消息留在队列里。
        if (!sending && !pendingTerminal) {
            queuePaused = false;
            startTurn(payload);
            publishQueue();
            return true;
        }
        if (queue.add(payload) == null) {
            return false;
        }
        publishQueue();
        return true;
    }

    /**
     * 真正开始一轮提示词。调用前必须已确认不忙。
     *
     * @param payload 输入载荷
     */
    private void startTurn(ComposerPayload payload) {
        // 上一轮若留下未处理的审批 / 提问块，先按取消收尾，保证一个提示词只有一条待处理块
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        if (activeQuestion != null) {
            resolveQuestion(activeQuestion,
                    new QuestionResult(activeQuestion.toolName(), activeQuestion.question(), false));
        }
        String text = payload.text();
        sending = true;
        turnStartedNanos = System.nanoTime();
        stoppedAfterTerminal = false;
        pendingTerminal = false;
        // 新一轮提示词开始：会话 Agent 可以在这一轮被用户改掉，恢复记录不再锁定芯片。
        restoredAgentName = "";
        cancelling = false;
        // 只有图片 / 文件时给会话记录一个可展示的标题，不把附件内容写进日志。
        if (text.isBlank()) {
          if (payload.files().isEmpty()) {
            lastPrompt = I18n.get(I18nKeys.UI_CHAT_IMAGE_ONLY);
          } else if (payload.files().size() == 1) {
            lastPrompt = I18n.get(I18nKeys.UI_CHAT_FILE_ONLY_ONE);
          } else {
            lastPrompt = I18n.get(I18nKeys.UI_CHAT_FILES_ONLY, payload.files().size());
          }
        } else {
          lastPrompt = text;
        }
        // 新一轮开始就写活动时间：后续回合不会发 Started（客户端已连接），只等结束时写会让
        // 列表在整个回合里停在旧位置。空提示词只刷新时间、保留「首条提示词」生成的标题；
        // 首次新会话 id 尚未拿到，emitActivity 会安全跳过，由 Started / 收尾补写。
        emitActivity(pane.agentName(), "");
        resetToolModel();
        ChatMessage userMessage = ChatMessage.user(text, now(), payload.images(), payload.files());
        items.add(userMessage);
        pane.conversation().beginStreaming();
        // 只追加当前消息，避免长会话每次发送都重建整棵历史树。
        pane.addItem(userMessage);
        // 主动发送是明确的「回到最新」意图；后续仍允许用户上滚暂停跟底。
        pane.conversation().scrollToLatest();
        pane.setState(WorkbenchModel.SessionState.RUNNING);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING, workingPhrase());
        saveTranscript();
        promptSender.accept(payload);
    }

    /**
     * 从队列删除一条。
     *
     * @param id 队列条目 id
     */
    void removeQueued(long id) {
        if (!queue.remove(id)) {
            return;
        }
        if (queue.isEmpty()) {
            queuePaused = false;
        }
        publishQueue();
    }

    /**
     * 点队列条目：取出该条并放回输入框继续编辑。
     *
     * @param id 队列条目 id
     */
    void editQueued(long id) {
        ComposerQueue.Entry target = queue.snapshot().stream()
                .filter(entry -> entry.id() == id)
                .findFirst()
                .orElse(null);
        if (target == null) {
            return;
        }
        queue.remove(id);
        if (queue.isEmpty()) {
            queuePaused = false;
        }
        publishQueue();
        pane.restoreToComposer(target.payload());
    }

    /**
     * 立即发送一条排队消息：取消当前回合，等协议终态后马上开始这一条。
     *
     * <p>没有正在跑的回合时等同于直接发送；子代理尚未收尾（{@code pendingTerminal}）
     * 时协议回合已经结束，可以直接开新回合。取消期间队列其余内容保持不变。</p>
     *
     * @param id 队列条目 id
     */
    void forceQueued(long id) {
        ComposerQueue.Entry target = queue.snapshot().stream()
                .filter(entry -> entry.id() == id)
                .findFirst()
                .orElse(null);
        // 已经有插队消息在等当前回合收尾时忽略新的插队请求：该条仍留在队列里，
        // 否则后一次会覆盖 forcedPayload，前一条既不在队列也不会被发送。
        if (target == null || restoring || forcedPayload != null) {
            return;
        }
        ComposerPayload payload = target.payload();
        // 同一条消息不能既留在队列里又立即发出。
        queue.remove(id);
        queuePaused = false;
        publishQueue();
        if (!sending) {
            pendingTerminal = false;
            startTurn(payload);
            return;
        }
        // 正在跑：先取消当前回合，终态回调里再启动这一条。
        forcedPayload = payload;
        cancelForForcedSend();
    }

    /** 不带 Stop 暂停语义地取消当前回合，保留队列供插队消息之后继续。 */
    private void cancelForForcedSend() {
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        if (activeQuestion != null) {
            resolveQuestion(activeQuestion,
                    new QuestionResult(activeQuestion.toolName(), activeQuestion.question(), false));
        }
        cancelling = true;
        clearThought();
        pane.setAgentActivity(WorkbenchModel.AgentActivity.CANCELLING, "");
        service.cancel();
    }

    /** 协议终态后优先启动强制插队的消息；没有插队时回落到普通队首。 */
    private void continueQueueAfterTerminal() {
        ComposerPayload forced = forcedPayload;
        forcedPayload = null;
        if (forced != null) {
            queuePaused = false;
            startTurn(forced);
            return;
        }
        drainQueue();
    }

    /** 清空队列并解除暂停。 */
    void clearQueue() {
        queue.clear();
        queuePaused = false;
        forcedPayload = null;
        publishQueue();
    }

    /** 用户点 Send queue：解除暂停并立即尝试发送队首。 */
    void resumeQueue() {
        queuePaused = false;
        publishQueue();
        drainQueue();
    }

    /**
     * 当前回合正常结束后自动发送队首。
     *
     * <p>暂停 / 恢复中 / 仍在忙时什么都不做。发送前再次检查附件是否存在，失效时把该条
     * 留在队首并暂停，避免把死链接自动交给 Agent。</p>
     */
    private void drainQueue() {
        if (closed || restoring || queuePaused || queue.isEmpty()
                || sending || pendingTerminal) {
            publishQueue();
            return;
        }
        ComposerQueue.Entry head = queue.snapshot().get(0);
        ComposerPayload payload = head.payload();
        List<FileAttachment> missing = new ArrayList<>();
        for (FileAttachment file : payload.files()) {
            if (!file.isAvailable()) {
                missing.add(file);
            }
        }
        if (!missing.isEmpty()) {
            queuePaused = true;
            publishQueue();
            appendSystemNote(SystemNote.error(I18nKeys.UI_FILE_MISSING_NOTE, missing.size()));
            return;
        }
        queue.pollFirst();
        publishQueue();
        startTurn(payload);
    }

    /** 暂停队列（Stop / 失败）：只在有排队消息时改状态，保留内容等用户恢复。 */
    private void pauseQueue() {
        if (queue.isEmpty()) {
            return;
        }
        queuePaused = true;
        publishQueue();
    }

    /** 把队列快照推给输入器；文案在这里格式化，视图只负责排布。 */
    private void publishQueue() {
        if (closed) {
            return;
        }
        List<SessionPane.QueuedPrompt> prompts = new ArrayList<>();
        for (ComposerQueue.Entry entry : queue.snapshot()) {
            ComposerPayload payload = entry.payload();
            prompts.add(new SessionPane.QueuedPrompt(entry.id(), queuedText(payload),
                    payload.images().size(), payload.files().size()));
        }
        pane.setQueuedPrompts(prompts, queuePaused, queue.isFull());
    }

    /** 队列条目单行摘要：正文取首行并压平换行；纯附件复用已有的占位文案。 */
    private static String queuedText(ComposerPayload payload) {
        String text = payload.text() == null ? "" : payload.text().strip();
        if (!text.isEmpty()) {
            return text.replaceAll("\\R+", " ");
        }
        if (!payload.files().isEmpty()) {
            return payload.files().size() == 1
                    ? I18n.get(I18nKeys.UI_CHAT_FILE_ONLY_ONE)
                    : I18n.get(I18nKeys.UI_CHAT_FILES_ONLY, payload.files().size());
        }
        return I18n.get(I18nKeys.UI_CHAT_IMAGE_ONLY);
    }

    /** 包内可见：队列快照，供回归测试断言顺序 / 上限 / 附件保留。 */
    List<ComposerQueue.Entry> queuedEntries() {
        return queue.snapshot();
    }

    /**
     * 包内可见：替换真实发送入口，测试无需拉起 Agent 子进程。
     *
     * @param sender 发送回调；null 表示恢复默认服务
     */
    void setPromptSender(Consumer<ComposerPayload> sender) {
        promptSender = sender == null ? service::send : sender;
    }

    /**
     * 用户点 Stop。
     */
    void stop() {
        if (restoring) {
            return;
        }
        // 用户主动停止：队列保留但不自动续发，等显式 Send queue 或手动发一条新消息。
        pauseQueue();
        // Stop 表示连待启动的插队消息也一起放弃，避免取消后仍自动发出。
        forcedPayload = null;
        stoppedAfterTerminal = true;
        if (!sending) {
            // 回合已结束只是在等离子代理收尾：本地落 Ready，Stop 不能是死按钮。
            if (pendingTerminal) {
                pendingTerminal = false;
                // 协议已经结束，不会再有工具终态补发：在途子代理必须在这里收口，
                // 否则行内扫光会一直转。
                cancelActiveTools();
                String elapsed = consumeTurnElapsed();
                pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
                pane.setState(WorkbenchModel.SessionState.IDLE);
                if (elapsed != null) {
                    SystemNote note = SystemNote.info(I18nKeys.UI_CHAT_NOTE_ELAPSED_CANCELLED,
                            elapsed);
                    items.add(note);
                    pane.addItem(note);
                }
                saveTranscript();
            }
            return;
        }
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        if (activeQuestion != null) {
            resolveQuestion(activeQuestion,
                    new QuestionResult(activeQuestion.toolName(), activeQuestion.question(), false));
        }
        // 保持忙态直到协议收尾或取消宽限期到期，不能先允许新回合覆盖旧状态。
        cancelling = true;
        clearThought();
        pane.setAgentActivity(WorkbenchModel.AgentActivity.CANCELLING, "");
        // 保持 RUNNING 直到 Cancelled 事件到达，让标题栏显示 CANCELLING。
        service.cancel();
    }

    /**
     * 服务事件入口（任意线程）：入队并只投递一个 FX 任务。
     *
     * @param event 事件
     */
    void enqueueEvent(AcpSessionService.Event event) {
        if (closed) return;
        // 本地快照已经先于 ACP 展示历史；回放报文不需要进入 FX 队列再逐条丢弃。
        // 两个判据都只在 FX 线程写、这里在服务回调线程读，故声明为 volatile。取值的时序可证：
        // 实时回合的事件一定产生于 sending=true 之后，而每次读取都发生在事件产生之后，
        // 所以「sending 为假且已展示本地历史」只可能对应回放增量，不会误丢实时输出。
        if (localHistoryRestored && !sending && isDiscardedReplay(event)) return;
        pendingEvents.add(event);
        scheduleFrame();
    }

    /** 安排一次帧驱动启动；驱动启动后每脉冲只消费一批事件。 */
    private void scheduleFrame() {
        if (frameScheduled.compareAndSet(false, true)) {
            Platform.runLater(this::startFrameDriver);
        }
    }

    /** 在 FX 线程启动帧驱动；驱动运行期间不再为每个事件投递 runLater。 */
    private void startFrameDriver() {
        if (closed) {
            frameScheduled.set(false);
            return;
        }
        if (frameDriver == null) {
            frameDriver = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    drainFrame();
                }
            };
        }
        if (!frameDriverRunning) {
            frameDriver.start();
            frameDriverRunning = true;
        }
    }

    /**
     * 排空当前脉冲的一批事件。
     *
     * <p>与旧实现不同：本帧未排空的事件留到下一个脉冲继续，不再用
     * {@code Platform.runLater} 自己续跑。这样同一帧内不会连续执行多个批次，
     * 每批的全量 Markdown 重建与滚动布局都有机会被脉冲分开。</p>
     *
     * @return 本帧处理的事件数（回归用）
     */
    int drainFrame() {
        int processed = 0;
        int budget = 256;
        long deadline = System.nanoTime() + 6_000_000L;
        while (!closed && budget-- > 0) {
            AcpSessionService.Event event = coalesceNext(pendingEvents);
            if (event == null) {
                break;
            }
            onEvent(event);
            processed++;
            if (System.nanoTime() >= deadline) {
                break;
            }
        }
        if (closed) {
            pendingEvents.clear();
            stopFrameDriver();
            return processed;
        }
        if (pendingEvents.isEmpty() && !sending && !restoring) {
            stopFrameDriver();
            // 清掉标记后可能刚好有新事件入队，补一次调度，避免丢唤醒。
            if (!pendingEvents.isEmpty()) {
                scheduleFrame();
            }
        }
        return processed;
    }

    /** 停止帧驱动并释放调度标记。 */
    private void stopFrameDriver() {
        if (frameDriver != null && frameDriverRunning) {
            frameDriver.stop();
            frameDriverRunning = false;
        }
        frameScheduled.set(false);
    }

    /** 已应用的正文批次数（回归用）。 */
    int textBatches() {
        return textBatches;
    }

    /**
     * 本地历史已展示时，ACP 回放中与界面无关的增量事件。
     *
     * @param event 服务事件
     * @return true 表示可以直接丢弃
     */
    private static boolean isDiscardedReplay(AcpSessionService.Event event) {
        return event instanceof AcpSessionService.Event.TextChunk
                || event instanceof AcpSessionService.Event.ThoughtChunk
                || event instanceof AcpSessionService.Event.ToolUpdated
                || event instanceof AcpSessionService.Event.UserMessageChunk;
    }

    /**
     * 取出下一个事件；相邻同类增量合并为一个，不跨事件边界。
     *
     * @param queue 事件缓冲
     * @return 事件；队列为空时 {@code null}
     */
    static AcpSessionService.Event coalesceNext(Queue<AcpSessionService.Event> queue) {
        AcpSessionService.Event first = queue.poll();
        if (first == null) {
            return null;
        }
        if (first instanceof AcpSessionService.Event.TextChunk chunk) {
            StringBuilder merged = new StringBuilder(chunk.text());
            while (queue.peek() instanceof AcpSessionService.Event.TextChunk next) {
                queue.poll();
                merged.append(next.text());
            }
            return new AcpSessionService.Event.TextChunk(merged.toString());
        }
        if (first instanceof AcpSessionService.Event.ThoughtChunk chunk) {
            StringBuilder merged = new StringBuilder(chunk.text());
            while (queue.peek() instanceof AcpSessionService.Event.ThoughtChunk next) {
                queue.poll();
                merged.append(next.text());
            }
            return new AcpSessionService.Event.ThoughtChunk(merged.toString());
        }
        return first;
    }

    /**
     * 服务事件（已在 JavaFX 应用线程上）。
     *
     * <p>包内可见，供恢复状态回归测试直接投递事件。</p>
     *
     * @param event 事件
     */
    void onEvent(AcpSessionService.Event event) {
        if (closed) return;
        // 历史会话的 Agent 已被删除时，构造期预加载的默认 Agent 事件（Started / Models / Failed）
        // 不代表用户选择，不能让它们覆盖「Agent unavailable」或清掉已回填的会话 id。
        if (agentSelectionRequired) return;
        switch (event) {
            case AcpSessionService.Event.Started started -> {
                pane.setImageAttachmentsSupported(service.supportsImagePrompt());
                pane.setFileAttachmentsSupported(service.supportsFileReferences());
                pane.setFileAttachmentsCwdOnly(service.requiresCwdOnlyFileReferences());
                // 恢复会话以记录里的 Agent 为准：客户端可能已预加载，Started 带的是默认 Agent，
                // 让它覆盖芯片会把列表行与 sessions.json 一起改成 codex。用户主动改 Agent / 发新
                // 提示词时清空 restoredAgentName，之后的 Started 照常更新。
                if (restoredAgentName.isBlank()) {
                    pane.setAgentName(started.agentName());
                }
                String startedId = service.currentSessionId();
                if (startedId != null && !startedId.isBlank()) {
                    pane.setSessionId(startedId);
                    transcriptSessionId = startedId;
                    saveTranscript();
                }
                // Started 不带 sessionId 只表示连接握手完成（预加载 / 已恢复连接 / 尚未建新会话）：
                // 不能清空页签已持有的会话 id，否则列表选中态、页签映射与运行态同步都会丢失。
                // 新会话页本身从空串起步；真正换 Agent 时由 selectAgent 主动清空。
                // Started 只表示连接成功：握手可能晚于本地历史渲染完成。
                // 没有在途提示词时不能切到 Thinking，否则恢复历史后会一直显示 Working。
                if (sending && !restoring) {
                    pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING, workingPhrase());
                    emitActivity(started.agentName(), lastPrompt);
                }
            }
            case AcpSessionService.Event.Models models -> {
                pane.setImageAttachmentsSupported(service.supportsImagePrompt());
                pane.setFileAttachmentsSupported(service.supportsFileReferences());
                pane.setFileAttachmentsCwdOnly(service.requiresCwdOnlyFileReferences());
                pane.setModelOptions(models.models(), models.current());
                pane.setThoughtLevels(models.thoughtLevels(), models.currentThoughtLevel());
                pane.setSessionModes(models.modes(), models.currentMode());
                // Agent / 模型 / 权限三项都到齐，整行流光收起到芯片。
                pane.setComposerLoading(false);
            }
            case AcpSessionService.Event.Usage usage -> pane.setContextUsage(usage.used(), usage.size());
            case AcpSessionService.Event.Commands commands -> pane.setAvailableCommands(commands.commands());
            case AcpSessionService.Event.ModeChangeFailed failed ->
                    appendSystemNote(SystemNote.error(I18nKeys.UI_CHAT_MODE_CHANGE_FAILED));
            case AcpSessionService.Event.EffortChangeFailed failed ->
                    appendSystemNote(SystemNote.error(I18nKeys.UI_CHAT_EFFORT_CHANGE_FAILED));
            case AcpSessionService.Event.TextChunk chunk -> {
                if (localHistoryRestored) {
                    return;
                }
                if (!restoring) {
                    streamPhase = StreamPhase.TEXT;
                    syncActivity();
                    clearThought();
                    textBatches++;
                }
                // 工具段之后的正文另起一条消息，保持「文字 → 工具 → 文字」的真实顺序
                closeToolSegment();
                if (!restoring && responseTime.isEmpty()) {
                    responseTime = now();
                }
                pane.conversation().appendStreamingChunk(chunk.text(), responseTime);
                if (!restoring) {
                    saveTranscriptThrottled();
                }
            }
            case AcpSessionService.Event.ThoughtChunk chunk -> {
                if (!restoring) {
                    // 底部状态按段切换：进入推理段才更新一次，避免逐 chunk 抖动。
                    if (streamPhase != StreamPhase.THOUGHT) {
                        streamPhase = StreamPhase.THOUGHT;
                        syncActivity();
                    }
                    // 历史回放不重放思考；首个工具调用前也没有总行可显示。
                    if (toolSegmentOpen) {
                        thought.append(chunk.text());
                        if (thought.length() > THOUGHT_BUFFER_MAX) {
                            thought.delete(0, thought.length() - THOUGHT_BUFFER_MAX);
                        }
                        pane.setToolThinking(thought.toString());
                    }
                }
            }
            case AcpSessionService.Event.ToolUpdated tool -> onToolUpdated(tool.state());
            case AcpSessionService.Event.UserMessageChunk user -> onUserMessage(user.text());
            case AcpSessionService.Event.HistoryLoaded loaded -> {
                pane.setSessionId(loaded.sessionId());
                transcriptSessionId = loaded.sessionId();
                // 本地历史可见时恢复态可能仍在等待登录后的 ACP 连接：收尾界面并清掉回放丢弃开关，
                // 不能走 finish()——用户可能已经在恢复期间排队发送。
                if (localHistoryRestored || localHistoryRendered) {
                    if (restoring && localHistoryRendered) {
                        finishLocalRestoreUi();
                    }
                    localHistoryRestored = false;
                    return;
                }
                finish();
            }
            case AcpSessionService.Event.PermissionRequested permission -> requestPermission(permission);
            case AcpSessionService.Event.QuestionAsked question -> requestQuestion(question);
            case AcpSessionService.Event.Completed completed -> finish();
            case AcpSessionService.Event.Cancelled cancelled -> finish();
            case AcpSessionService.Event.Failed failed -> fail(failed.messageKey(), failed.detail());
            case AcpSessionService.Event.AuthRequired required ->
                    onAuthRequired(required.methods(), required.detail());
            case AcpSessionService.Event.Authenticated authenticated ->
                    onAuthenticated(authenticated.resume());
            case AcpSessionService.Event.AuthFailed failed -> onAuthFailed(failed.detail());
        }
    }

    /**
     * Agent 要求登录：按失败态收尾，并追加带 Sign in 入口的错误块。
     *
     * @param methods 认证方式
     * @param detail  原始错误说明
     */
    private void onAuthRequired(List<AcpAuthMethod> methods, String detail) {
        boolean wasRestoring = restoring;
        boolean hadLocalHistory = localHistoryRendered || localHistoryRestored;
        sending = false;
        pendingTerminal = false;
        restoring = false;
        // 保留 localHistoryRestored：本地历史已经就位时，登录后重试 session/load 的回放仍要丢弃，
        // 不能在恢复界面把整段历史重新“放电影”。该标记由 HistoryLoaded / 新一轮发送清理。
        cancelling = false;
        clearThought();
        pane.setRestoring(false);
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        if (activeQuestion != null) {
            resolveQuestion(activeQuestion,
                    new QuestionResult(activeQuestion.toolName(), activeQuestion.question(), false));
        }
        finalizeStreaming();
        closeToolSegment();
        if (!wasRestoring) {
            emitActivity(pane.agentName(), "");
        }
        if (authNotice != null) {
            items.remove(authNotice);
            deferredRestoreItems.remove(authNotice);
        }
        List<AcpAuthMethod> available = methods == null || methods.isEmpty()
                ? service.authMethods() : methods;
        lastAuthMethods = available == null ? List.of() : List.copyOf(available);
        String safeDetail = detail == null ? "" : LogRedactor.redact(detail).trim();
        if (safeDetail.length() > FAILURE_DETAIL_MAX) {
            safeDetail = safeDetail.substring(0, FAILURE_DETAIL_MAX);
        }
        ErrorNotice notice = ErrorNotice.of(ErrorSeverity.ERROR, I18nKeys.ACP_ERROR_AUTH_REQUIRED,
                safeDetail.isBlank() ? "" : I18nKeys.UI_ERROR_NATIVE_DETAIL)
            .withImpactArgs(safeDetail)
            .withAction(ErrorAction.auth(I18nKeys.UI_ERROR_SIGN_IN))
            .withAction(ErrorAction.openLogs(I18nKeys.UI_ERROR_OPEN_LOGS));
        authNotice = notice;
        items.add(notice);
        if (hadLocalHistory) {
            if (localHistoryRendered) {
                pane.addItem(notice);
            } else {
                deferredRestoreItems.add(notice);
            }
        } else {
            pane.setItems(items);
        }
        pane.setAgentActivity(WorkbenchModel.AgentActivity.FAILED, "");
        pane.setState(WorkbenchModel.SessionState.FAILED);
        pane.setComposerLoading(false);
        saveTranscript();
        emitNotice(NoticeKind.FAILED, I18n.get(I18nKeys.ACP_ERROR_AUTH_REQUIRED));
        pauseQueue();
    }

    /**
     * 登录成功：移除登录错误块，并按服务续跑类型恢复界面状态。
     *
     * @param resume 续跑类型
     */
    private void onAuthenticated(AcpSessionService.AuthResume resume) {
        removeAuthNotice();
        AuthListener listener = authListener;
        if (listener != null) {
            listener.onAuthenticated(resume != AcpSessionService.AuthResume.NONE);
        }
        switch (resume) {
            case PROMPT -> {
                // 登录后重试的是真实提示词：本地历史已不再参与，后续增量必须正常渲染。
                localHistoryRestored = false;
                sending = true;
                pendingTerminal = false;
                restoring = false;
                cancelling = false;
                stoppedAfterTerminal = false;
                resetToolModel();
                pane.conversation().beginStreaming();
                pane.conversation().scrollToLatest();
                pane.setState(WorkbenchModel.SessionState.RUNNING);
                pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING, workingPhrase());
                emitActivity(pane.agentName(), lastPrompt);
                saveTranscript();
            }
            case RESTORE -> {
                // 登录成功后 Agent 会重新 initialize → session/load；立刻回到初始化流光态，
                // 等 Models 回填芯片、HistoryLoaded 收尾恢复态。
                restoring = true;
                pane.setRestoring(true);
                pane.setComposerLoading(true);
                pane.setState(WorkbenchModel.SessionState.CONNECTING);
                pane.setAgentActivity(WorkbenchModel.AgentActivity.CONNECTING, "");
                if (localHistoryRestored || localHistoryRendered) {
                    // 本地历史已经在消息列里：保持现状，不重建消息列也不进回放批处理；
                    // 重试的 session/load 回放由 enqueueEvent / onEvent 直接丢弃。
                    localHistoryRestored = true;
                } else {
                    pane.setItems(items);
                    pane.conversation().beginHistoryReplay();
                }
            }
            case NONE -> {
                localHistoryRestored = false;
                pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
                pane.setState(WorkbenchModel.SessionState.IDLE);
                saveTranscript();
            }
            case PREPARE -> {
                // 登录成功后服务会重新 prepare 并推送 Models；期间保持整行流光，
                // 由 Models 事件收起，避免模型列表尚未回填时界面看起来已经就绪。
                sending = false;
                restoring = false;
                pane.setComposerLoading(true);
                pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
                pane.setState(WorkbenchModel.SessionState.IDLE);
                saveTranscript();
            }
        }
    }

    /**
     * 登录失败：通知弹窗并保留错误块上的登录入口。
     *
     * @param detail 原始错误说明
     */
    private void onAuthFailed(String detail) {
        AuthListener listener = authListener;
        if (listener != null) {
            listener.onFailed(detail == null ? "" : detail);
        }
    }

    /** 登录成功后从本地条目与视图移除登录错误块（此处于失败态，无流式进行中）。 */
    private void removeAuthNotice() {
        if (authNotice == null) {
            return;
        }
        boolean removed = items.remove(authNotice) | deferredRestoreItems.remove(authNotice);
        authNotice = null;
        // 渐进渲染中的本地历史由 progressiveItems 独立装载，重建 setItems 会取消渲染回调，
        // 因此只在消息列已经稳定（已渲染 / 无本地历史）时刷新视图。
        if (removed && (localHistoryRendered || !localHistoryRestored)) {
            pane.setItems(items);
        }
    }

    /**
     * 上报一次会话活动；会话 id 还没拿到（首次启动失败）时静默跳过。
     *
     * @param agentName Agent 显示名
     * @param prompt    本轮提示词；空串表示只刷新时间
     */
    private void emitActivity(String agentName, String prompt) {
        String sessionId = service.currentSessionId();
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        onActivity.accept(new SessionActivity(sessionId, agentName, prompt, Instant.now()));
    }

    /**
     * 上报一条通知；页签已关闭时丢弃。
     *
     * @param kind   事件类型
     * @param detail 细节；可为空
     */
    private void emitNotice(NoticeKind kind, String detail) {
        if (closed || kind == null) {
            return;
        }
        onNotice.accept(new Notice(kind, detail == null ? "" : detail.trim()));
    }

    /**
     * 历史回放中的用户消息：先定稿上一段 Agent 正文 / 工具行，再插入用户消息。
     *
     * @param text 用户消息原文
     */
    private void onUserMessage(String text) {
        if (localHistoryRestored) {
            return;
        }
        finalizeStreaming();
        closeToolSegment();
        ChatMessage message = ChatMessage.user(text, "");
        items.add(message);
        if (!restoring) {
            pane.addItem(message);
        }
    }

    /**
     * 工具调用创建 / 更新：合并到本轮，刷新会话工具段与 Activity 抽屉。
     *
     * @param state 已解析快照
     */
    void onToolUpdated(AcpSessionService.ToolCallState state) {
        if (localHistoryRestored) {
            return;
        }
        clearThought();
        Instant now = Instant.now();
        String id = canonicalToolId(state, now);
        ToolCallEntry entry = toolCalls.get(id);
        if (entry == null) {
            entry = new ToolCallEntry(id, projectRoot);
            toolCalls.put(id, entry);
        }
        entry.merge(state, now);
        ToolSegment segment = segmentOf(id);
        if (segment == null) {
            if (!toolSegmentOpen) {
                // 文字段先定稿，工具行另起一条消息，避免后续正文排到工具行上方
                finalizeStreaming();
                toolSegmentOpen = true;
                toolSegmentIndex = items.size();
                segment = new ToolSegment();
                segment.open = true;
                toolSegments.add(segment);
            } else {
                segment = toolSegments.get(toolSegments.size() - 1);
            }
            segment.ids.add(id);
            toolSegmentByCall.put(id, segment);
        }
        if (segment.open) {
            if (!restoring) {
                pane.updateTools(snapshot(segment.ids));
            }
        } else {
            // 正文已经插到该段之后：就地回写原段，不新建重复工具组。
            refreshToolSegment(segment);
        }
        if (!sending && !restoring && !cancelling && !stoppedAfterTerminal
                && entry.toActivity().state().isActive()) {
            // 回合已结束但子代理仍在跑（含迟到的 in_progress / pending 更新）：保持运行中。
            pendingTerminal = true;
        }
        syncActivity();
        settlePendingTerminal();
        if (!restoring) {
            saveTranscriptThrottled();
        }
    }

    /**
     * 解析本次更新应写入的调用 id。
     *
     * <p>同一工具组内对同一路径的连续编辑复用已有行：新 toolCallId 记成别名，后续更新
     * 直接回写原行。跨工具组不合并，避免改写已经定稿的历史。</p>
     *
     * @param state 本次快照
     * @param now   更新时间
     * @return 既有调用 id，或本次的 toolCallId
     */
    private String canonicalToolId(AcpSessionService.ToolCallState state, Instant now) {
        String id = state.toolCallId();
        String alias = toolAliases.get(id);
        if (alias != null) {
            return alias;
        }
        // 已在渲染的调用永远写回自己；只有首次出现的 id 才寻找可合并的既有行。
        if (toolCalls.containsKey(id) || !toolSegmentOpen
                || !ToolCallEntry.isEditKind(state.kind(), state.name())) {
            return id;
        }
        ToolCallEntry probe = new ToolCallEntry(id, projectRoot);
        probe.merge(state, now);
        ToolSegment segment = toolSegments.get(toolSegments.size() - 1);
        int index = mergeTargetIndex(snapshot(segment.ids), probe.toActivity());
        if (index < 0) {
            return id;
        }
        String existingId = segment.ids.get(index);
        toolAliases.put(id, existingId);
        return existingId;
    }

    /**
     * 在既有工具行中寻找可与本次编辑合并的行。
     *
     * <p>只合并同一路径的编辑；失败 / 取消的行保持独立，避免把失败吞进成功行。</p>
     *
     * @param existing 既有工具行（顺序与调用顺序一致）
     * @param incoming 本次快照
     * @return 可合并的行序号；没有时返回 -1
     */
    static int mergeTargetIndex(List<ToolActivity> existing, ToolActivity incoming) {
        if (incoming.kind() != ToolKind.EDIT || incoming.target().isBlank()) {
            return -1;
        }
        for (int index = 0; index < existing.size(); index++) {
            ToolActivity candidate = existing.get(index);
            if (candidate.kind() == ToolKind.EDIT
                    && candidate.target().equals(incoming.target())
                    && candidate.state() != ToolState.FAILED
                    && candidate.state() != ToolState.CANCELLED) {
                return index;
            }
        }
        return -1;
    }

    /** 查找工具所属段；找不到表示这是本轮第一次出现的调用。 */
    private ToolSegment segmentOf(String toolCallId) {
        return toolSegmentByCall.get(toolCallId);
    }

    /** 把已关闭工具段的最新快照写回 items 与对应节点。 */
    private void refreshToolSegment(ToolSegment segment) {
        ChatMessage previous = segment.message;
        if (previous == null) {
            return;
        }
        int index = indexOfIdentity(previous);
        if (index < 0) {
            return;
        }
        ChatMessage updated = previous.withTools(snapshot(segment.ids));
        items.set(index, updated);
        segment.message = updated;
        pane.conversation().updateToolMessage(previous, updated);
    }

    /** 按引用查找条目位置：工具段消息可能与其他 Agent 消息内容相同，不能用 equals。 */
    private int indexOfIdentity(ConversationItem target) {
        for (int index = 0; index < items.size(); index++) {
            if (items.get(index) == target) {
                return index;
            }
        }
        return -1;
    }

    /** 是否还有未结束的工具调用（子代理常以 QUEUED / RUNNING 长期驻留）。 */
    boolean hasActiveTool() {
        return toolCalls.values().stream()
                .map(ToolCallEntry::toActivity)
                .anyMatch(activity -> activity.state().isActive());
    }

    /**
     * 把仍在排队 / 运行 / 等待审批的工具统一落到取消态，并刷新它们所在的工具段。
     *
     * <p>用户停止回合后协议不一定再补发工具终态；不主动收口的话，行内扫光会一直转，
     * 本地快照也会把 {@code RUNNING} 写进磁盘，下次恢复继续扫。</p>
     */
    private void cancelActiveTools() {
        Instant now = Instant.now();
        boolean changed = false;
        for (ToolCallEntry entry : toolCalls.values()) {
            if (entry.cancelIfActive(now)) {
                changed = true;
            }
        }
        if (!changed) {
            return;
        }
        for (ToolSegment segment : toolSegments) {
            if (segment.open) {
                pane.updateTools(snapshot(segment.ids));
            } else {
                refreshToolSegment(segment);
            }
        }
    }

    /**
     * 根据当前所有工具的真实状态刷新 Agent 活动：有活跃工具就显示对应短语并保持 Running，
     * 否则本轮仍在进行时显示 Thinking。流式文本与单个工具完成事件都不会把状态错误地降级。
     */
    private void syncActivity() {
        if (restoring) {
            return;
        }
        if (cancelling || activeApproval != null || activeQuestion != null) {
            return;
        }
        // 协议回合结束后，只有「仍在等工具收尾」才把状态提回运行中；
        // 否则历史事件里的旧工具不该让已结束的会话一直显示 Running。
        boolean keepRunning = (sending || pendingTerminal) && !stoppedAfterTerminal;
        if (keepRunning) {
            for (ToolCallEntry entry : toolCalls.values()) {
                ToolActivity activity = entry.toActivity();
                if (activity.state().isActive()) {
                    // 先切状态再设短语：setState(RUNNING) 会把 READY 强制改成 WORKING。
                    if (pane.state() != WorkbenchModel.SessionState.RUNNING) {
                        pane.setState(WorkbenchModel.SessionState.RUNNING);
                    }
                    pane.setAgentActivity(WorkbenchModel.AgentActivity.RUNNING_TOOL,
                            toolStatusText(activity));
                    return;
                }
            }
        }
        if (sending) {
            pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING, workingPhrase());
        }
    }

    /**
     * 最后一个活跃工具结束后才真正落到 Ready / Idle，并补一次会话活动。
     */
    private void settlePendingTerminal() {
        if (!pendingTerminal || hasActiveTool()) {
            return;
        }
        pendingTerminal = false;
        String elapsed = consumeTurnElapsed();
        pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
        pane.setState(WorkbenchModel.SessionState.IDLE);
        emitActivity(pane.agentName(), "");
        if (elapsed != null) {
            SystemNote note = SystemNote.info(I18nKeys.UI_CHAT_NOTE_ELAPSED_COMPLETED, elapsed);
            items.add(note);
            pane.addItem(note);
        }
        trimRetainedToolDetails();
        saveTranscript();
        emitNotice(NoticeKind.TURN_COMPLETED, pane.agentName());
        continueQueueAfterTerminal();
    }

    /**
     * 清空当前推理段并让工具组总行回到工具统计。
     *
     * <p>思考只存在于本轮工具段内：正文开始、工具事件、审批、取消与终态都要清掉，
     * 避免旧推理停留在总行。</p>
     */
    private void clearThought() {
        thought.setLength(0);
        if (!restoring) {
            pane.setToolThinking("");
        }
    }

    /**
     * 运行中工具的状态短语：只引用固定分类标签，不拼入 Agent 任务标题。
     *
     * @param activity 工具活动
     * @return 状态短语
     */
    private static String toolStatusText(ToolActivity activity) {
        return switch (activity.kind()) {
            case EDIT -> I18n.get(I18nKeys.UI_AGENT_STATUS_EDITING);
            case WRITE -> I18n.get(I18nKeys.UI_AGENT_STATUS_WRITING);
            case COMMAND -> I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND);
            case READ -> I18n.get(I18nKeys.UI_AGENT_STATUS_READING);
            case FETCH -> I18n.get(I18nKeys.UI_AGENT_STATUS_FETCHING);
            case SEARCH -> I18n.get(I18nKeys.UI_AGENT_STATUS_SEARCHING);
            case SUBAGENT -> I18n.get(I18nKeys.UI_AGENT_STATUS_SUBAGENT);
            default -> I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_TOOL, activity.displayName());
        };
    }

    /**
     * 指定工具段的行快照（顺序即首次出现顺序）。
     *
     * @param ids 该段包含的 toolCallId
     * @return 工具活动
     */
    private List<ToolActivity> snapshot(List<String> ids) {
        List<ToolActivity> tools = new ArrayList<>();
        for (String id : ids) {
            ToolCallEntry entry = toolCalls.get(id);
            if (entry != null) {
                tools.add(entry.toActivity());
            }
        }
        return tools;
    }

    /**
     * 收尾工具段：把工具行写入 items（视图节点保持原位），后续正文另起消息。
     */
    private void closeToolSegment() {
        if (!toolSegmentOpen) {
            return;
        }
        toolSegmentOpen = false;
        ToolSegment segment = toolSegments.get(toolSegments.size() - 1);
        segment.open = false;
        if (!segment.ids.isEmpty()) {
            ChatMessage message = ChatMessage.agent("", "", snapshot(segment.ids), false);
            segment.message = message;
            // 实时工具段由视图直接建成节点、不走整表渲染，所以视图侧没有这条消息的映射；
            // 必须在收尾时补登记，正文之后的迟到更新（子代理 / 长命令）才能回写原段。
            pane.conversation().bindToolSegment(message);
        }
        pane.endToolSegment();
        if (segment.message != null) {
            // 审批块可能在这期间已经追加到末尾，工具段要插回它原本的位置
            int index = Math.min(Math.max(toolSegmentIndex, 0), items.size());
            items.add(index, segment.message);
            trimRetainedToolDetails();
        }
        toolSegmentIndex = -1;
    }

    /**
     * 权限请求到达：定稿当前流式正文，把审批块追加到会话末尾并切到等待态。
     *
     * <p>
     * 这里不能用 {@code pane.setItems} 重建整表——流式节点会被清掉。先用
     * {@code endStreaming()} 把已输出正文变成普通消息，再追加审批节点；后续 chunk 会
     * 自动在审批块之后另起一条流式消息。
     * </p>
     *
     * @param event 权限事件
     */
    private void requestPermission(AcpSessionService.Event.PermissionRequested event) {
        clearThought();
        finalizeStreaming();
        List<ApprovalOption> options = new ArrayList<>();
        for (AcpSessionService.PermissionOption option : event.options()) {
            options.add(new ApprovalOption(option.optionId(), option.label(),
                    optionKind(option.kind())));
        }
        ApprovalRequest request = new ApprovalRequest(event.requestId(), event.toolName(),
                event.target(), event.requestText(), options, event.pendingCount());
        activeApproval = request;
        items.add(request);
        pane.addItem(request);
        pane.setState(WorkbenchModel.SessionState.WAITING);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.WAITING_APPROVAL, request.toolName());
        saveTranscript();
        emitNotice(NoticeKind.WAITING_APPROVAL, request.toolName());
    }

    /**
     * 用户选择协议选项。
     *
     * @param request 审批请求
     * @param option  选中的选项
     */
    private void decide(ApprovalRequest request, ApprovalOption option) {
        if (activeApproval == null || !activeApproval.requestId().equals(request.requestId())) {
            return;
        }
        ApprovalDecision decision = decisionOf(option.kind());
        ApprovalResult result = decision == null
                ? ApprovalResult.custom(request.toolName(), request.target(), option.label())
                : ApprovalResult.of(request.toolName(), request.target(), decision);
        resolveApproval(request, result);
        service.decidePermission(request.requestId(), option.optionId());
    }

    /**
     * 用户点 Cancel request：取消整个审批请求（不是拒绝选项）。
     *
     * @param request 审批请求
     */
    private void cancelApproval(ApprovalRequest request) {
        if (activeApproval == null || !activeApproval.requestId().equals(request.requestId())) {
            return;
        }
        resolveApproval(request, ApprovalResult.of(request.toolName(), request.target(),
                ApprovalDecision.CANCELLED));
        service.cancelPermission(request.requestId());
    }

    /**
     * 把审批块换成结果行并更新状态。
     *
     * @param request 请求
     * @param result  结果
     */
    private void resolveApproval(ApprovalRequest request, ApprovalResult result) {
        int index = items.indexOf(request);
        if (index >= 0) {
            items.set(index, result);
        } else {
            items.add(result);
        }
        pane.resolveApproval(request, result);
        activeApproval = null;
        // 提问块还在等用户：它才是当前真正的等待态，不能被审批收尾抹成 Running / Idle。
        if (activeQuestion != null) {
            pane.setState(WorkbenchModel.SessionState.WAITING_QUESTION);
            pane.setAgentActivity(WorkbenchModel.AgentActivity.WAITING_QUESTION, activeQuestion.toolName());
        } else if (sending || pendingTerminal || hasActiveTool()) {
            syncActivity();
            pane.setState(WorkbenchModel.SessionState.RUNNING);
        } else {
            pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
            pane.setState(WorkbenchModel.SessionState.IDLE);
        }
        saveTranscript();
    }

    /**
     * 提问到达：定稿当前流式正文，把提问块追加到会话末尾并切到等待作答态。
     *
     * <p>与权限审批同理，不能重建整表；只把 Agent 的字段 schema 转成视图可作答的字段。
     * 提问文案与选项都是 Agent 原文，不翻译。</p>
     *
     * @param event 提问事件
     */
    private void requestQuestion(AcpSessionService.Event.QuestionAsked event) {
        clearThought();
        finalizeStreaming();
        List<QuestionField> fields = new ArrayList<>();
        for (AcpSessionService.QuestionField source : event.fields()) {
            List<QuestionOption> options = new ArrayList<>();
            for (AcpSessionService.QuestionOption option : source.options()) {
                options.add(new QuestionOption(option.value(), option.label(), option.description()));
            }
            fields.add(new QuestionField(source.key(), source.title(), source.description(),
                    source.type(), options, source.required(), source.custom(), source.minItems()));
        }
        QuestionRequest request = new QuestionRequest(event.requestId(), event.toolName(),
                event.question(), fields, event.pendingCount());
        activeQuestion = request;
        items.add(request);
        pane.addItem(request);
        pane.setState(WorkbenchModel.SessionState.WAITING_QUESTION);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.WAITING_QUESTION, request.toolName());
        saveTranscript();
        emitNotice(NoticeKind.WAITING_QUESTION, request.toolName());
    }

    /**
     * 用户提交提问答案：先收起问题块，再把答案回传给 Agent。
     *
     * @param request 提问
     * @param content 字段答案内容（字段键 → 答案，含 {@code _custom} 键）
     */
    private void answerQuestion(QuestionRequest request, Map<String, Object> content) {
        if (activeQuestion == null || !activeQuestion.requestId().equals(request.requestId())) {
            return;
        }
        // 服务层可能因为取消 / 关闭已经移除了等待者；此时不能把界面显示成「已作答」。
        boolean accepted = service.answerQuestion(request.requestId(), content);
        resolveQuestion(request, new QuestionResult(request.toolName(), request.question(), accepted));
    }

    /**
     * 用户取消提问：收起问题块并通知 Agent 取消，不自动作答。
     *
     * @param request 提问
     */
    private void cancelQuestion(QuestionRequest request) {
        if (activeQuestion == null || !activeQuestion.requestId().equals(request.requestId())) {
            return;
        }
        resolveQuestion(request, new QuestionResult(request.toolName(), request.question(), false));
        service.cancelQuestion(request.requestId());
    }

    /**
     * 把提问块换成结果行并更新状态。
     *
     * @param request 提问
     * @param result  结果
     */
    private void resolveQuestion(QuestionRequest request, QuestionResult result) {
        int index = items.indexOf(request);
        if (index >= 0) {
            items.set(index, result);
        } else {
            items.add(result);
        }
        pane.resolveQuestion(request, result);
        activeQuestion = null;
        // 审批块还在等用户：保留它的等待态，不落 Running / Idle。
        if (activeApproval != null) {
            pane.setState(WorkbenchModel.SessionState.WAITING);
            pane.setAgentActivity(WorkbenchModel.AgentActivity.WAITING_APPROVAL, activeApproval.toolName());
        } else if (sending || pendingTerminal || hasActiveTool()) {
            syncActivity();
            pane.setState(WorkbenchModel.SessionState.RUNNING);
        } else {
            pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
            pane.setState(WorkbenchModel.SessionState.IDLE);
        }
        saveTranscript();
    }

    /**
     * 结束正在流式的消息（若有），把可见正文写入 items，避免追加审批后丢内容。
     */
    private void finalizeStreaming() {
        String markdown = pane.conversation().endStreaming();
        if (!markdown.isBlank()) {
            items.add(ChatMessage.agent(markdown, responseTime));
        }
        responseTime = "";
    }

    /**
     * 协议 kind → 视觉语义。
     *
     * @param kind 协议 kind
     * @return 语义档位
     */
    private static ApprovalOptionKind optionKind(String kind) {
        return switch (kind == null ? "" : kind) {
            case "allow_once" -> ApprovalOptionKind.ALLOW_ONCE;
            case "allow_always" -> ApprovalOptionKind.ALLOW_ALWAYS;
            case "reject_once", "reject_always" -> ApprovalOptionKind.REJECT;
            default -> ApprovalOptionKind.OTHER;
        };
    }

    /**
     * 视觉语义 → 结果语义；自定义选项返回 {@code null}（按原文展示）。
     *
     * @param kind 选项语义
     * @return 结果语义
     */
    private static ApprovalDecision decisionOf(ApprovalOptionKind kind) {
        return switch (kind) {
            case ALLOW_ONCE -> ApprovalDecision.ALLOWED_ONCE;
            case ALLOW_ALWAYS -> ApprovalDecision.ALWAYS_ALLOWED;
            case REJECT -> ApprovalDecision.REJECTED;
            case OTHER -> null;
        };
    }

    /**
     * 正常 / 取消结束：把流式正文定稿为一条普通助手消息。
     */
    private void finish() {
        boolean wasRestoring = restoring;
        boolean wasCancelling = cancelling;
        sending = false;
        clearThought();
        if (wasCancelling) {
            // 取消后协议不再补发在途工具终态：本地收口，止住扫光与持久化的活跃态。
            cancelActiveTools();
        }
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        if (activeQuestion != null) {
            resolveQuestion(activeQuestion,
                    new QuestionResult(activeQuestion.toolName(), activeQuestion.question(), false));
        }
        finalizeStreaming();
        closeToolSegment();
        trimRetainedToolDetails();
        cancelling = false;
        if (wasRestoring) {
            if (localHistoryRestored) {
                // 恢复回合已收到终态：不再有回放报文，后续真实回合的增量必须正常渲染。
                localHistoryRestored = false;
                maybeFinishLocalRestore();
                return;
            }
            // 先落定回放模型再渲染：即使首屏渲染很慢或进程被终止，下次也能直接读本地快照。
            saveTranscript();
            // 回放期间节点更新被批处理抑制；收尾分批建树，渲染完成后再恢复输入与 Ready。
            pane.setItemsProgressive(items, () -> {
                finishRestoreView();
                saveTranscript();
            });
            return;
        }
        // 实时回合不整表重建：流式节点已经在正确位置，重建只会多一次 Markdown 渲染。
        // 恢复回合被取消时不会再收到 HistoryLoaded：清掉本地回放标记，
        // 避免后续真实回合的增量事件被当作回放丢弃。
        localHistoryRestored = false;
        if (!wasCancelling && !stoppedAfterTerminal && hasActiveTool()) {
            // 协议回合已结束但子代理等工具仍在跑：保持 Running，等最后一个工具终态再落 Ready。
            pendingTerminal = true;
            syncActivity();
            saveTranscript();
            return;
        }
        pendingTerminal = false;
        String elapsed = consumeTurnElapsed();
        pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
        pane.setState(WorkbenchModel.SessionState.IDLE);
        emitActivity(pane.agentName(), "");
        if (elapsed != null) {
            SystemNote note = SystemNote.info(wasCancelling
                    ? I18nKeys.UI_CHAT_NOTE_ELAPSED_CANCELLED
                    : I18nKeys.UI_CHAT_NOTE_ELAPSED_COMPLETED, elapsed);
            items.add(note);
            pane.addItem(note);
        }
        saveTranscript();
        if (!wasCancelling && !stoppedAfterTerminal) {
            emitNotice(NoticeKind.TURN_COMPLETED, pane.agentName());
        }
        continueQueueAfterTerminal();
    }

    /**
     * 历史列表渐进渲染完成：退出恢复态并恢复输入器。
     */
    private void finishRestoreView() {
        if (closed) {
            return;
        }
        localHistoryRestored = false;
        localHistoryRendered = true;
        restoring = false;
        pane.setRestoring(false);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
        pane.setState(WorkbenchModel.SessionState.IDLE);
        pane.focusInput();
    }

    /**
     * 本地历史首屏渲染完成：追加渲染期间到达的提示，并立即结束恢复态。
     *
     * <p>ACP {@code session/load} 可能仍在后台回放；恢复期间的发送由服务层排队，
     * 不再让界面停在 Connecting 上无法操作。</p>
     */
    private void finishLocalHistoryRender() {
        if (closed) {
            return;
        }
        localHistoryRendered = true;
        for (ConversationItem item : deferredRestoreItems) {
            pane.addItem(item);
        }
        deferredRestoreItems.clear();
        // 渲染期间若已经收到失败，恢复态已由 fail() 收尾，不能再覆盖成 Idle。
        if (restoring) {
            finishLocalRestoreUi();
        }
    }

    /**
     * 本地历史与 ACP 连接都就绪后收尾；本地历史先渲染完成时由
     * {@link #finishLocalHistoryRender()} 提前结束。
     */
    private void maybeFinishLocalRestore() {
        if (closed || !restoring || !localHistoryRestored || !localHistoryRendered) {
            return;
        }
        finishLocalRestoreUi();
    }

    /**
     * 结束本地恢复态：开放输入器并回到 Idle，不等 ACP 回放结束。
     */
    private void finishLocalRestoreUi() {
        if (closed || !restoring) {
            return;
        }
        restoring = false;
        pane.setRestoring(false);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
        pane.setState(WorkbenchModel.SessionState.IDLE);
        // 重建历史时旧焦点节点被移除，场景会把初始焦点交给第一个可聚焦消息节点，
        // ScrollPane 随即把它滚进视口（表现为恢复末尾跳到顶部并丢失跟底）。
        // 这里把焦点交给输入框，恢复完成即可直接输入。
        pane.focusInput();
        saveTranscript();
    }

    /**
     * 失败：定稿已有正文、追加错误块，并保持输入器可用以便重试。
     *
     * @param messageKey 摘要文案 key
     * @param detail     Agent / 传输层返回的原始错误信息，可为空
     */
    private void fail(String messageKey, String detail) {
        boolean wasRestoring = restoring;
        boolean hadLocalHistory = localHistoryRendered || (restoring && localHistoryRestored);
        if (authNotice != null) {
            items.remove(authNotice);
            deferredRestoreItems.remove(authNotice);
            authNotice = null;
        }
        sending = false;
        // 失败即终态：即使协议回合此前因未收尾工具停在 pendingTerminal，也不能再把输入当忙态，
        // 否则用户重试会被错误地塞进暂停队列。
        pendingTerminal = false;
        restoring = false;
        localHistoryRestored = false;
        cancelling = false;
        clearThought();
        pane.setRestoring(false);
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        if (activeQuestion != null) {
            resolveQuestion(activeQuestion,
                    new QuestionResult(activeQuestion.toolName(), activeQuestion.question(), false));
        }
        finalizeStreaming();
        closeToolSegment();
        trimRetainedToolDetails();
        // 恢复失败不算新一轮活动：不写索引、不置顶（与历史回放一致）；真实回合失败仍上报。
        if (!wasRestoring) {
            emitActivity(pane.agentName(), "");
        }
        // 原生错误直接作为错误块正文，先脱敏并限长；失败态仍可编辑输入器直接重试。
        String safeDetail = detail == null ? "" : LogRedactor.redact(detail).trim();
        if (safeDetail.length() > FAILURE_DETAIL_MAX) {
            safeDetail = safeDetail.substring(0, FAILURE_DETAIL_MAX);
        }
        ErrorNotice notice = ErrorNotice.of(ErrorSeverity.ERROR, messageKey,
                safeDetail.isBlank() ? "" : I18nKeys.UI_ERROR_NATIVE_DETAIL)
            .withImpactArgs(safeDetail)
            .withAction(ErrorAction.openLogs(I18nKeys.UI_ERROR_OPEN_LOGS));
        items.add(notice);
        String elapsed = consumeTurnElapsed();
        SystemNote elapsedNote = elapsed == null ? null
                : SystemNote.info(I18nKeys.UI_CHAT_NOTE_ELAPSED_FAILED, elapsed);
        if (elapsedNote != null) {
            items.add(elapsedNote);
        }
        if (hadLocalHistory) {
            // 本地历史已经占住消息列：只追加失败块，不能整表重建把用户正在看的内容再渲染一遍。
            if (localHistoryRendered) {
                pane.addItem(notice);
                if (elapsedNote != null) {
                    pane.addItem(elapsedNote);
                }
            } else {
                deferredRestoreItems.add(notice);
                if (elapsedNote != null) {
                    deferredRestoreItems.add(elapsedNote);
                }
            }
        } else {
            pane.setItems(items);
        }
        pane.setAgentActivity(WorkbenchModel.AgentActivity.FAILED, "");
        pane.setState(WorkbenchModel.SessionState.FAILED);
        // 失败后不能再停在流光加载行：芯片与上下文占位要让用户看到重试入口。
        pane.setComposerLoading(false);
        saveTranscript();
        emitNotice(NoticeKind.FAILED, messageKey == null ? "" : I18n.get(messageKey));
        // 强制插队因取消触发了失败：仍然把用户明确要发的那条接上；否则按失败暂停队列。
        if (forcedPayload != null) {
            continueQueueAfterTerminal();
        } else {
            pauseQueue();
        }
    }

    /**
     * 结束本轮计时并返回耗时展示文本；没有在途实时回合时返回 {@code null}。
     *
     * @return 形如 {@code 12.3s} / {@code 1m 05s} 的文本
     */
    private String consumeTurnElapsed() {
        if (turnStartedNanos < 0) {
            return null;
        }
        long millis = (System.nanoTime() - turnStartedNanos) / 1_000_000L;
        turnStartedNanos = -1;
        return formatTurnElapsed(millis);
    }

    /**
     * 格式化一轮耗时：不足 1 分钟显示 {@code 12.3s}，不足 1 小时显示 {@code 1m 05s}，
     * 更长显示 {@code 1h 02m}。
     *
     * @param millis 毫秒耗时
     * @return 展示文本
     */
    static String formatTurnElapsed(long millis) {
        long clamped = Math.max(millis, 100L);
        if (clamped < 60_000L) {
            return String.format(Locale.ROOT, "%.1fs", clamped / 1_000.0);
        }
        long totalSeconds = clamped / 1_000L;
        if (totalSeconds < 3_600L) {
            return String.format(Locale.ROOT, "%dm %02ds", totalSeconds / 60, totalSeconds % 60);
        }
        long totalMinutes = totalSeconds / 60;
        return String.format(Locale.ROOT, "%dh %02dm", totalMinutes / 60, totalMinutes % 60);
    }

    /**
     * 提交一份当前条目的本地快照。
     *
     * <p>在 JavaFX 线程复制不可变条目列表，实际 JSON 写入由单线程执行器串行完成；
     * 写线程只保留最新一份，避免长会话在流式期间堆积序列化任务。会话 ID 尚未拿到
     * （首次启动前）或尚未产生正文时跳过。</p>
     */
    private void saveTranscript() {
        if (transcriptStore == null || transcriptWriter.isShutdown()
                || transcriptSessionId == null || transcriptSessionId.isBlank()) {
            return;
        }
        List<ConversationItem> snapshot = snapshotItems();
        if (snapshot.isEmpty()) {
            return;
        }
        lastTranscriptSaveNanos = System.nanoTime();
        transcriptSaveDelay.stop();
        pendingTranscript.set(new TranscriptSnapshot(transcriptSessionId, snapshot));
        scheduleTranscriptWrite();
    }

    /**
     * 流式期间节流落盘：距上次快照满 1 秒立即写；否则在最后一次分片后补写一次，
     * 保证流式停止时尾段正文不会只留在内存里。
     */
    private void saveTranscriptThrottled() {
        long now = System.nanoTime();
        long interval = items.size() > TRANSCRIPT_LARGE_ITEM_THRESHOLD
                ? TRANSCRIPT_LARGE_SAVE_INTERVAL_NANOS : TRANSCRIPT_SAVE_INTERVAL_NANOS;
        long elapsed = now - lastTranscriptSaveNanos;
        if (elapsed >= interval) {
            saveTranscript();
        } else {
            long remainingMillis = Math.max(500L, (interval - elapsed) / 1_000_000L);
            transcriptSaveDelay.setDuration(Duration.millis(remainingMillis));
            transcriptSaveDelay.playFromStart();
        }
    }

    /**
     * 裁剪超出预算的旧工具详情，保持长会话常驻内存有界。
     *
     * <p>同时更新工具段模型引用与对话视图的行模型，避免旧对象被视图缓存继续持有。</p>
     */
    private void trimRetainedToolDetails() {
        IdentityHashMap<ConversationItem, ConversationItem> replaced =
                ToolDetailBudget.trimInPlace(items, ToolDetailBudget.MAX_RETAINED_DETAIL_CHARS);
        if (replaced.isEmpty()) {
            return;
        }
        for (ToolSegment segment : toolSegments) {
            if (segment.message != null
                    && replaced.get(segment.message) instanceof ChatMessage updated) {
                segment.message = updated;
            }
        }
        pane.conversation().applyTrimmedItems(replaced);
    }

    /**
     * 当前快照：已定稿条目 + 进行中的流式正文 / 未收尾工具段。
     *
     * <p>包内可见，供快照回归测试直接检查。进行中的正文按普通助手消息落盘，
     * 恢复后不显示流式光标；工具段插回它在条目里的原始位置。</p>
     *
     * @return 不可变快照
     */
    List<ConversationItem> snapshotItems() {
        List<ConversationItem> snapshot = new ArrayList<>(items);
        if (toolSegmentOpen) {
            ToolSegment segment = toolSegments.isEmpty()
                    ? null : toolSegments.get(toolSegments.size() - 1);
            if (segment != null && !segment.ids.isEmpty()) {
                int index = Math.min(Math.max(toolSegmentIndex, 0), snapshot.size());
                snapshot.add(index, ChatMessage.agent("", "", snapshot(segment.ids), false));
            }
            return List.copyOf(snapshot);
        }
        String markdown = pane.conversation().streamingMarkdown();
        if (!markdown.isBlank()) {
            snapshot.add(ChatMessage.agent(markdown, responseTime));
        }
        return List.copyOf(snapshot);
    }

    /** 排一个写任务；已有任务在跑时只更新待写快照。 */
    private void scheduleTranscriptWrite() {
        if (transcriptWriter.isShutdown()) {
            return;
        }
        if (transcriptWriteScheduled.compareAndSet(false, true)) {
            transcriptWriter.execute(this::drainTranscriptWrites);
        }
    }

    /** 串行写线程：反复取最新快照，直到没有新的待写内容。 */
    private void drainTranscriptWrites() {
        try {
            TranscriptSnapshot next;
            while ((next = pendingTranscript.getAndSet(null)) != null) {
                transcriptStore.save(next.sessionId(), next.items());
            }
        } finally {
            transcriptWriteScheduled.set(false);
            // 与 saveTranscript 的竞态：设置 false 前刚到的快照可能没排上任务。
            if (pendingTranscript.get() != null) {
                scheduleTranscriptWrite();
            }
        }
    }

    /**
     * 退出前同步落盘：先提交当前快照，再用空任务作为屏障等待写线程排空。
     * 超时只记日志，不阻塞退出。
     */
    private void flushTranscript() {
        if (transcriptStore == null || transcriptWriter.isShutdown()) {
            return;
        }
        saveTranscript();
        if (transcriptWriter.isShutdown()) {
            return;
        }
        try {
            transcriptWriter.submit(() -> {
            }).get(TRANSCRIPT_FLUSH_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException | ExecutionException e) {
            AppLog.warn(LogChannel.APP, "session_transcript_flush_failed error={0}", e.getMessage());
        }
    }

    /**
     * 待写快照。
     *
     * @param sessionId 会话 ID
     * @param items     条目
     */
    private record TranscriptSnapshot(String sessionId, List<ConversationItem> items) {
    }

    /**
     * 当前时间展示值.
     *
     * @return HH:mm
     */
    private static String now() {
        return formatMessageTime(LocalDateTime.now());
    }

    /**
     * 格式化消息身份行时间（日期 + 时间）。
     *
     * @param moment 时间点
     * @return 展示文本
     */
    static String formatMessageTime(LocalDateTime moment) {
        return moment == null ? "" : TIME_FORMAT.format(moment);
    }

    /**
     * 选择读写的可变委托：服务在构造时就持有它，Workbench 拿到页签后再注入真实实现。
     */
    private static final class SelectionMemoryHolder implements SessionSelectionMemory {
        private volatile SessionSelectionMemory delegate = SessionSelectionMemory.NONE;

        @Override
        public SessionSelection find(String sessionId) {
            return delegate.find(sessionId);
        }

        @Override
        public void remember(String sessionId, SessionSelection selection) {
            delegate.remember(sessionId, selection);
        }
    }

    /**
     * 用 {@code settings.json} 记住每个 Agent + 模型上次确认的思考强度。
     *
     * <p>落盘失败不阻断切换；服务层在新建与恢复会话时都会补写记忆值。</p>
     */
    private static final class SettingsEffortMemory implements EffortMemory {
        @Override
        public String find(String agentId, String model) {
            return SettingsRuntime.current().effortFor(agentId, model);
        }

        @Override
        public void remember(String agentId, String model, String value) {
            SettingsRuntime.remember(SettingsRuntime.current().withEffort(agentId, model, value));
        }
    }

    /**
     * 用 {@code settings.json} 记住每个 Agent 上次确认的权限模式。
     *
     * <p>部分 Agent 恢复会话时会把模式重置为默认值，恢复路径据此补写。</p>
     */
    private static final class SettingsModeMemory implements ModeMemory {
        @Override
        public String find(String agentId) {
            return SettingsRuntime.current().modeFor(agentId);
        }

        @Override
        public void remember(String agentId, String value) {
            SettingsRuntime.remember(SettingsRuntime.current().withMode(agentId, value));
        }
    }
}
