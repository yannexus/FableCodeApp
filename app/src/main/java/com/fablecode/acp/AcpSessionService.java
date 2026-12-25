package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.acp.protocol.AcpErrorCodes;
import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AcpConfigRepository;
import com.fablecode.agent.AgentProfile;
import com.fablecode.attachment.ComposerPayload;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogContext;
import com.fablecode.runtime.AppPaths;
import com.fablecode.runtime.PlatformCommandResolver;
import com.fablecode.session.SessionMode;
import com.fablecode.session.SessionSelection;
import com.fablecode.session.SessionSelectionMemory;
import com.fablecode.session.SessionThoughtLevel;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 会话服务：UI 与 ACP 协议层之间的应用服务（{@code DESIGN.md} §2 / §5）。
 *
 * <p>
 * 这一层把「协议细节」和「界面」隔开：UI 只调用 {@link #send(String)} / {@link #cancel()}，
 * 只认 {@link Event}；{@code session/update} 的 JSON 在这里转换成 UI 无关的事件，
 * 文案以 i18n key 传递、由 UI 本地化（DESIGN.md §10 事件模型）。
 * </p>
 *
 * <p>
 * 生命周期：<b>懒启动</b>——第一次发送时才加载配置、启动 Agent 子进程、握手与建会话；
 * 之后复用同一个 {@link AcpClient}。{@code prompt()} 会阻塞到本轮结束，所以整条链路跑在
 * 单线程 worker 上，不占 JavaFX 应用线程；回调线程（worker 或协议读线程）也不碰任何节点。
 * </p>
 *
 * <p>
 * 权限往返：{@link AcpClient} 在独立的权限线程调用 {@link #awaitPermission}；这里把协议请求转成
 * {@link Event.PermissionRequested} 事件，然后阻塞等待 UI 通过 {@link #decidePermission} 应答。
 * 用户取消 / 关闭服务时会批量唤醒等待者，避免权限线程永久阻塞。
 * </p>
 */
public final class AcpSessionService implements AutoCloseable {

    /**
     * 会话事件（UI 无关）。
     *
     * <p>
     * {@link Failed} 只带 message key 与技术详情原文之外不携带用户输入；
     * 用户消息内容不进日志（DESIGN.md §1 硬边界）。
     * </p>
     */
    public sealed interface Event {

        /** Agent 已就绪。 */
        record Started(String agentName) implements Event {
        }

        /**
         * Agent 声明的可用模型、思考强度与模式；空列表表示对应能力未就绪。
         *
         * <p>四类信息一起回填，避免模型切换后思考强度与模式短暂显示旧值。</p>
         */
        record Models(List<String> models, String current, List<SessionThoughtLevel> thoughtLevels,
                      String currentThoughtLevel, List<SessionMode> modes, String currentMode) implements Event {
            /** 未声明思考强度与模式的 Agent 只回填模型。 */
            public Models(List<String> models, String current) {
                this(models, current, List.of(), "", List.of(), "");
            }

            /** 未声明思考强度的旧调用。 */
            public Models(List<String> models, String current, List<SessionMode> modes, String currentMode) {
                this(models, current, List.of(), "", modes, currentMode);
            }
        }

        /**
         * 上下文用量（ACP {@code usage_update}）：当前占用 / 上下文窗口总量。
         *
         * <p>{@code size <= 0} 表示 Agent 没有报窗口大小，上层不展示计量。</p>
         */
        record Usage(int used, int size) implements Event {

            /**
             * 规范化字段，避免负数进入环进度计算。
             */
            public Usage {
                used = Math.max(0, used);
                size = Math.max(0, size);
            }
        }

        /**
         * Agent 声明的斜杠命令（ACP {@code available_commands_update}）。
         *
         * <p>每条通知整表替换：空列表表示 Agent 撤回了全部命令，输入建议应随之收起。</p>
         */
        record Commands(List<SessionCommand> commands) implements Event {

            /** 防御性拷贝：事件跨线程传递，避免调用方后续改动列表。 */
            public Commands {
                commands = commands == null ? List.of() : List.copyOf(commands);
            }
        }

        /** 模式修改失败，保留 Agent 最后确认的当前模式。 */
        record ModeChangeFailed() implements Event {
        }

        /** 思考强度切换失败；UI 保留 Agent 最后确认值并提示。 */
        record EffortChangeFailed() implements Event {
        }

        /** 流式文本片段。 */
        record TextChunk(String text) implements Event {
        }

        /**
         * 流式推理片段（ACP {@code agent_thought_chunk}）。
         *
         * <p>只用于工具组总行的临时思考态，不写入消息历史、不落日志；历史回放时由 UI 忽略。</p>
         */
        record ThoughtChunk(String text) implements Event {
        }

        /** 历史回放中的用户消息（{@code session/load}）。 */
        record UserMessageChunk(String text) implements Event {
        }

        /** 历史会话恢复完成；此后 {@link #send(ComposerPayload)} 会续在原会话上。 */
        record HistoryLoaded(String sessionId) implements Event {
        }

        /**
         * 待审批的权限请求（UI 渲染行内审批块）。
         *
         * @param requestId    应用内请求 ID（应答时回传，不展示）
         * @param toolName     工具名（Agent 原文，不翻译）
         * @param target       目标路径（Agent 原文，空串表示未指定）
         * @param requestText  请求原文（命令 / 脚本，空串表示没有）
         * @param options      协议选项（顺序即展示顺序）
         * @param pendingCount 除本条外仍在排队的请求数
         */
        record PermissionRequested(String requestId, String toolName, String target,
                                   String requestText, List<PermissionOption> options,
                                   int pendingCount) implements Event {
        }

        /**
         * 待回答的提问（ACP {@code elicitation/create}，OpenCode {@code question} 工具）。
         *
         * @param requestId    应用内请求 ID（应答时回传，不展示）
         * @param toolName     触发提问的工具名（Agent 原文，不翻译）
         * @param question      提问文案（Agent 提供，不翻译）
         * @param fields        提问字段（选项 / 自定义标记 / 类型）
         * @param pendingCount 除本条之外仍在排队的提问数
         */
        record QuestionAsked(String requestId, String toolName, String question,
                              List<QuestionField> fields, int pendingCount) implements Event {
        }

        /** 本轮正常结束。 */
        record Completed(String stopReason) implements Event {
        }

        /** 工具调用创建或更新（已解析为 UI 无关字段）。 */
        record ToolUpdated(ToolCallState state) implements Event {
        }

        /** 本轮被用户取消。 */
        record Cancelled() implements Event {
        }

        /**
         * 启动或请求失败；标题文案 key + 原始错误详情（由 UI 负责脱敏与限长，可为空）。
         *
         * @param messageKey 摘要文案 key
         * @param detail     Agent / 传输层返回的原始错误信息
         */
        record Failed(String messageKey, String detail) implements Event {

            /**
             * 无原生详情的失败。
             *
             * @param messageKey 摘要文案 key
             */
            Failed(String messageKey) {
                this(messageKey, "");
            }
        }

        /**
         * Agent 要求先完成登录（ACP {@code auth_required}，错误码 -32000）。
         *
         * <p>连接已保留：界面据此展示登录入口；用户调用 {@link AcpSessionService#authenticate(String)}
         * 或在登录终端完成终端型认证后，服务会自动重试被中断的操作。</p>
         *
         * @param methods Agent 声明的认证方式；可能为空（Agent 未声明）
         * @param detail  原始错误说明，可为空
         */
        record AuthRequired(List<AcpAuthMethod> methods, String detail) implements Event {

            /** 防御性拷贝。 */
            public AuthRequired {
                methods = methods == null ? List.of() : List.copyOf(methods);
                detail = detail == null ? "" : detail;
            }
        }

        /**
         * 登录成功；服务即将按 {@code resume} 自动续跑被中断的操作。
         *
         * @param resume 续跑类型
         */
        record Authenticated(AuthResume resume) implements Event {
        }

        /**
         * 登录失败（{@code authenticate} 返回错误 / 超时）。
         *
         * @param detail 原始错误说明，可为空
         */
        record AuthFailed(String detail) implements Event {

            /** 防御性规范化。 */
            public AuthFailed {
                detail = detail == null ? "" : detail;
            }
        }
    }

    /** 登录成功后服务自动续跑的操作类型。 */
    public enum AuthResume {
        /** 没有被中断的操作，只回到空闲。 */
        NONE,
        /** 重新发送被认证门挡住的提示词。 */
        PROMPT,
        /** 重新执行被认证门挡住的历史会话恢复。 */
        RESTORE,
        /** 重新执行被认证门挡住的准备流程（创建会话并刷新模型列表）。 */
        PREPARE
    }

    /**
     * 终端型认证方式的启动参数（ACP 认证扩展 {@code type = "terminal"}）。
     *
     * @param command          解析后的完整命令行（Agent 命令 + Agent 原 args + 方式 args）
     * @param environment      追加环境变量（Agent 原 env + 方式 env）
     * @param workingDirectory 工作目录
     */
    public record TerminalAuthSpec(List<String> command, Map<String, String> environment,
                                   Path workingDirectory) {

        /** 防御性拷贝。 */
        public TerminalAuthSpec {
            command = command == null ? List.of() : List.copyOf(command);
            environment = environment == null ? Map.of() : Map.copyOf(environment);
        }
    }

    /**
     * 客户端审批策略。
     *
     * <p>档位只决定“哪些协议权限请求可以不打扰用户”，不会替 Agent 生成新的权限语义：
     * 自动放行/拒绝时仍从请求自带的选项里挑 {@code allow_*} / {@code reject_*}。</p>
     */
    public enum PermissionPolicy {
        /** 全部询问。 */
        ASK,
        /** 文件写入自动放行，执行命令仍询问。 */
        EDITS,
        /** 全部自动放行。 */
        ALL,
        /** 只读工具放行，写入与执行自动拒绝。 */
        PLAN
    }

    /**
     * 一个协议权限选项（UI 无关）。
     *
     * @param optionId 协议选项 ID，应答时原样回传
     * @param label    展示文案（Agent 原文，不翻译）
     * @param kind     协议 kind：allow_once / allow_always / reject_once / reject_always / 自定义
     */
    public record PermissionOption(String optionId, String label, String kind) {

        /**
         * 规范化字段，避免 UI 出现 null 分支。
         */
        public PermissionOption {
            optionId = optionId == null ? "" : optionId;
            label = label == null ? "" : label;
            kind = kind == null ? "" : kind;
        }
    }

    /**
     * Agent 声明的斜杠命令（ACP {@code availableCommands}）。
     *
     * @param name        命令名（不含前导 {@code /}，Agent 原文）
     * @param description 说明（Agent 原文，可为空）
     * @param inputHint   参数提示（Agent 原文；空串表示该命令不需要参数）
     */
    public record SessionCommand(String name, String description, String inputHint) {

        /** 规范化字段，避免上层出现 null 分支。 */
        public SessionCommand {
            name = name == null ? "" : name;
            description = description == null ? "" : description;
            inputHint = inputHint == null ? "" : inputHint;
        }
    }

    /**
     * 一次工具调用更新的已解析快照（UI 无关，不携带 ACP 协议名）。
     *
     * <p>字符串字段空串表示「本次更新没带这个字段」，由上层决定是否沿用上一次的值——
     * {@code tool_call_update} 允许只带状态或只带结果。</p>
     *
     * @param toolCallId   工具调用 ID（会话内唯一）
     * @param title        人类可读标题
     * @param description  Agent 给出的任务描述（如「Build frontend to verify」），可为空
     * @param name         工具程序名（如 {@code read_file}）
     * @param kind         协议分类（read / edit / execute / ...）
     * @param status       pending / in_progress / completed / failed / cancelled
     * @param location     目标路径或命令（已从 locations / rawInput 提取）
     * @param input        原始输入摘要
     * @param output       原始输出摘要
     * @param contentLines 内容块摘要（文本 / diff / terminal）
     * @param additions    本次更新带来的新增行数；未知为 {@code -1}
     * @param deletions    本次更新带来的删除行数；未知为 {@code -1}
     */
    public record ToolCallState(String toolCallId, String title, String description, String name,
                                String kind, String status, String location, String input,
                                String output, List<String> contentLines,
                                int additions, int deletions) {

        /**
         * 规范化字段，避免上层出现 null 分支。
         */
        public ToolCallState {
            toolCallId = toolCallId == null ? "" : toolCallId;
            title = title == null ? "" : title;
            description = description == null ? "" : description;
            name = name == null ? "" : name;
            kind = kind == null ? "" : kind;
            status = status == null ? "" : status;
            location = location == null ? "" : location;
            input = input == null ? "" : input;
            output = output == null ? "" : output;
            contentLines = contentLines == null ? List.of() : List.copyOf(contentLines);
            if (additions < 0 || deletions < 0) {
                additions = -1;
                deletions = -1;
            }
        }

        /** 不带增删行统计的兼容构造。 */
        public ToolCallState(String toolCallId, String title, String description, String name,
                             String kind, String status, String location, String input,
                             String output, List<String> contentLines) {
            this(toolCallId, title, description, name, kind, status, location, input, output,
                    contentLines, -1, -1);
        }

        /** 是否存在增删行统计。 */
        public boolean hasLineStats() {
            return additions >= 0 && deletions >= 0;
        }
    }

    /**
     * 提问字段（UI 无关的展示语义 + 类型）。
     *
     * @param key     字段键（应答 content 的 key，自定义答案用 {@code key + "_custom"}）
     * @param title   字段标题
     * @param description 字段说明
     * @param type    字段类型：{@code string} / {@code multiselect}
     * @param options 可选答案；无选项时表示自由文本
     * @param required 是否必填
     * @param custom  是否允许自定义答案
     * @param minItems 多选字段最少选中数量；0 表示未约束
     */
    public record QuestionField(String key, String title, String description, String type,
                                List<QuestionOption> options, boolean required, boolean custom,
                                int minItems) {

        /**
         * 规范化字段，避免上层出现 null 分支。
         */
        public QuestionField {
            key = key == null ? "" : key;
            title = title == null ? "" : title;
            description = description == null ? "" : description;
            type = type == null ? "string" : type;
            options = options == null ? List.of() : List.copyOf(options);
        }
    }

    /**
     * 提问字段中的一个可选答案。
     *
     * @param value       选项值（应答时原样回传）
     * @param label       选项展示文案（Agent 提供，不翻译）
     * @param description 选项说明（Agent 提供，不翻译；可为空）
     */
    public record QuestionOption(String value, String label, String description) {

        /**
         * 规范化字段，避免上层出现 null 分支。
         */
        public QuestionOption {
            value = value == null ? "" : value;
            label = label == null ? "" : label;
            description = description == null ? "" : description;
        }

        /**
         * 兼容无说明的调用点。
         *
         * @param value 选项值
         * @param label 选项展示文案
         */
        public QuestionOption(String value, String label) {
            this(value, label, "");
        }
    }

    /**
     * 等待中的提问。
     *
     * @param requestId 应用内提问请求 ID
     * @param sessionId 会话 ID
     * @param future    等待结果
     */
    private record QuestionWaiter(String requestId, String sessionId,
                                  CompletableFuture<AcpQuestionAnswer> future) {
    }

    /**
     * 创建 ACP 客户端的钩子：生产走 {@link AcpClient#launch}，测试可注入带内存连接的客户端。
     */
    @FunctionalInterface
    public interface ClientFactory {

        /**
         * 创建客户端。
         *
         * @param profile     Agent 启动定义
         * @param cwd        工作目录
         * @param updates    会话更新监听器
         * @param permissions 权限决策处理器
         * @param questions  提问决策处理器
         * @param stderr     stderr 每行消费者
         * @return 客户端
         * @throws IOException 子进程启动失败
         */
        AcpClient create(AgentProfile profile, Path cwd, Consumer<AcpSessionUpdate> updates,
                         AcpPermissionHandler permissions, AcpQuestionHandler questions,
                         Consumer<String> stderr) throws IOException;
    }

    /** 事件出口；可能在 worker 或协议读线程上被调用，由调用方切回 UI 线程。 */
    private final Consumer<Event> sink;

    /** 配置来源；测试可注入。 */
    private final Supplier<AcpConfig> configSupplier;

    /** 会话工作目录（ACP 要求绝对路径）；换工作区时由 {@link #rebind(Path)} 更新。 */
    private volatile Path cwd;

    /** 客户端工厂；测试可注入。 */
    private final ClientFactory clientFactory;

    /** 串行执行启动与提示词：避免并发 prompt 打乱同一会话。 */
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "fablecode-session-service");
        thread.setDaemon(true);
        return thread;
    });

    /** 保护 client / sessionId 的发布。 */
    private final Object lock = new Object();

    /** 当前客户端；懒启动后非空。 */
    private AcpClient client;

    /** 当前 ACP 会话 ID。 */
    private String sessionId;

    /** 强制断开后必须先恢复原会话，不能直接向新进程发送旧 id。 */
    private boolean sessionNeedsRestore;

    /** 当前客户端的初始化结果（能力判定用）；随 client 一起清空。 */
    private AcpInitializeResult initializeResult;

    /** 被认证门挡住的待重发提示词；登录成功后自动续跑。 */
    private ComposerPayload authResumePrompt;

    /** 被认证门挡住的历史恢复目标会话 id；登录成功后自动续跑。 */
    private String authResumeRestoreId;

    /** 准备阶段（模型列表加载）被认证门挡住；登录成功后重新准备并刷新模型列表。 */
    private boolean authResumePrepare;

    /** 最近一次可用的认证方式（错误 data 优先，其次 initialize 声明）。 */
    private List<AcpAuthMethod> authMethods = List.of();

    /** 是否正在等待 authenticate RPC 返回。 */
    private boolean authInProgress;

    /** 取消兜底只负责唤醒 worker，不在此线程等待 RPC 或进程回收。 */
    private final ScheduledExecutorService cancellationTimer = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "fablecode-session-cancel-timer");
        thread.setDaemon(true);
        return thread;
    });

    /** 取消通知的专用长生命周期写线程；不占 prompt worker，也不让短命线程成为管道写端。 */
    private final ExecutorService cancellationIo = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "fablecode-session-cancel-io");
        thread.setDaemon(true);
        return thread;
    });

    /** 当前正在收尾的请求；即使已发布 Cancelled，也要等 worker 真正退出。 */
    private Round activeRound;

    /** 取消收尾期间到达的下一条 prompt（含图片）；仍由同一 worker 串行启动。 */
    private ComposerPayload pendingPrompt;

    /** 当前 worker 请求，用于在发事件时过滤已经取消/关闭的回合。 */
    private final ThreadLocal<Round> workerRound = new ThreadLocal<>();

    /** 客户端世代；旧连接通知不能进入新会话。 */
    private long clientEpoch;

    /** 回合编号生成器：让同进程多轮日志有可检索的 requestId。 */
    private static final AtomicLong REQUEST_SEQ = new AtomicLong();

    /** 一轮请求的取消及终态状态，字段由 lock 保护。 */
    private static final class Round {
        /** 本轮请求 id，用于日志串联。 */
        private final String requestId = "r" + REQUEST_SEQ.incrementAndGet();
        /** 是否为历史恢复回合：恢复期间用户发送需要排队，而不是静默丢弃。 */
        private final boolean restore;
        /** 是否请求取消。 */
        private boolean cancelling;
        /** 是否已经发布终态。 */
        private boolean terminal;
        /** worker 是否已经从 prompt / 启动阶段返回。 */
        private boolean workerDone;
        /** 是否已经执行过强制中止。 */
        private boolean abortIssued;
        /** 本轮是否已经收到过任何 session/update（用于判断重试是否安全）。 */
        private boolean sawUpdate;

        /**
         * 创建回合。
         *
         * @param restore 是否为历史恢复回合
         */
        Round(boolean restore) {
            this.restore = restore;
        }
    }

    /** 用户选定的 Agent id；空串表示使用配置里的默认 Agent。 */
    private volatile String preferredAgentId = "";

    /** 模型预加载请求版本；只发布最近选择的 Agent 结果。 */
    private final AtomicLong preparationVersion = new AtomicLong();

    /** 当前空会话或已发送会话声明的模型。 */
    private ModelOptions modelOptions = new ModelOptions(List.of(), "");

    /** Agent 声明的模型配置项 ID，不能假定所有 Agent 都叫 model。 */
    private String modelConfigId = "model";

    /** Agent 声明的模式、当前值与切换 RPC 来源，由 lock 保护。 */
    private AcpModeState modeState = AcpModeState.empty();

    /** Agent 声明的思考强度、当前值与配置项 ID，由 lock 保护。 */
    private AcpThoughtLevelState thoughtLevelState = AcpThoughtLevelState.empty();

    /** 当前已启动客户端对应的 Agent 配置 id，用作思考强度记忆的键。 */
    private volatile String resolvedAgentId = "";

    /** 思考强度跨会话记忆；测试默认不记忆。 */
    private final EffortMemory effortMemory;

    /** 权限模式跨会话记忆；测试默认不记忆。 */
    private final ModeMemory modeMemory;

    /** 会话级选择存储（这个会话自己的模型 / 档位 / 模式）；null 表示不持久化。 */
    private final SessionSelectionMemory selectionMemory;

    /** 预加载的空会话只在首次真正发送时上报活动，后续发送不重复改标题。 */
    private boolean preparedSessionUnannounced;

    /** 关闭幂等标记。 */
    private final AtomicBoolean closed = new AtomicBoolean(false);

    /** 应用内权限请求 ID 序号。 */
    private final AtomicLong permissionSeq = new AtomicLong();

    /** 客户端审批策略；只从协议给出的选项里挑选，不伪造 Agent 不支持的语义。 */
    private volatile PermissionPolicy permissionPolicy = PermissionPolicy.ASK;

    /** 待应答的权限请求：应用内 ID → 等待者。 */
    private final ConcurrentHashMap<String, CompletableFuture<AcpPermissionDecision>>
            permissionWaiters = new ConcurrentHashMap<>();

    /** 待应答的提问：应用内 ID → 等待者。 */
    private final ConcurrentHashMap<String, QuestionWaiter> questionWaiters = new ConcurrentHashMap<>();

    /** 应用内提问请求 ID 序号。 */
    private final AtomicLong questionSeq = new AtomicLong();

    /** 会话内最近一次工具调用名；用于把提问挂到触发它的工具上下文。 */
    private final Map<String, String> lastToolNameBySession = new ConcurrentHashMap<>();

    /** 是否校验 Agent 命令可执行；注入客户端工厂（测试）时跳过。 */
    private final boolean checkCommand;

    /**
     * 生产构造：配置从 {@code <appRoot>/acp/acp.json}（缺失时为空）加载，
     * 工作目录取进程当前目录。
     *
     * @param sink 事件出口
     */
    public AcpSessionService(Consumer<Event> sink) {
        this(sink, AppPaths.projectRoot());
    }

    /** 生产构造：工作目录属于当前工作区，不能隐式取进程启动目录。 */
    public AcpSessionService(Consumer<Event> sink, Path cwd) {
        this(sink, cwd, EffortMemory.NONE);
    }

    /**
     * 生产构造：带思考强度记忆。
     *
     * @param sink         事件出口
     * @param cwd          工作目录
     * @param effortMemory 跨会话记忆
     */
    public AcpSessionService(Consumer<Event> sink, Path cwd, EffortMemory effortMemory) {
        this(sink, cwd, effortMemory, ModeMemory.NONE, () -> "");
    }

    /**
     * 生产构造：带思考强度记忆与命令行解释器。
     *
     * <p>解释器只在 Agent 命令是脚本、且拆不出真实 exe 时才用到；正常情况
     * （可执行文件 / 批处理壳转发到 exe）直接起 exe，不经过任何 shell。</p>
     *
     * @param sink           事件出口
     * @param cwd            工作目录
     * @param effortMemory   跨会话记忆
     * @param commandRunner  命令行解释器来源；返回空串表示用平台默认
     */
    public AcpSessionService(Consumer<Event> sink, Path cwd, EffortMemory effortMemory,
                             Supplier<String> commandRunner) {
        this(sink, cwd, effortMemory, ModeMemory.NONE, commandRunner);
    }

    /**
     * 生产构造：带思考强度 / 权限模式记忆与命令行解释器。
     *
     * @param sink           事件出口
     * @param cwd            工作目录
     * @param effortMemory   思考强度跨会话记忆
     * @param modeMemory     权限模式跨会话记忆
     * @param commandRunner  命令行解释器来源；返回空串表示用平台默认
     */
    public AcpSessionService(Consumer<Event> sink, Path cwd, EffortMemory effortMemory,
                             ModeMemory modeMemory, Supplier<String> commandRunner) {
        this(sink, cwd, effortMemory, modeMemory, null, commandRunner);
    }

    /**
     * 生产构造：额外带会话级选择存储。
     *
     * <p>
     * 会话级选择（这个会话自己用的模型 / 档位 / 模式）与跨会话记忆（上次用过的值）
     * 是两件事：恢复历史会话必须用前者，新建会话才用后者兜底。
     * </p>
     *
     * @param sink           事件出口
     * @param cwd            工作目录
     * @param effortMemory   思考强度跨会话记忆
     * @param modeMemory     权限模式跨会话记忆
     * @param selectionMemory 会话级选择读写；null 表示不持久化
     * @param commandRunner  命令行解释器来源；返回空串表示用平台默认
     */
    public AcpSessionService(Consumer<Event> sink, Path cwd, EffortMemory effortMemory,
                             ModeMemory modeMemory, SessionSelectionMemory selectionMemory,
                             Supplier<String> commandRunner) {
        this(sink,
                () -> new AcpConfigRepository(new ObjectMapper()).loadFromAppRoot(AppPaths.appRoot()),
                cwd.toAbsolutePath().normalize(),
                (profile, workingDirectory, updates, permissions, questions, stderr) ->
                        AcpClient.launch(profile, workingDirectory, updates, permissions, questions,
                                stderr, commandRunner == null ? "" : commandRunner.get()),
                true,
                effortMemory == null ? EffortMemory.NONE : effortMemory,
                modeMemory == null ? ModeMemory.NONE : modeMemory,
                selectionMemory == null ? SessionSelectionMemory.NONE : selectionMemory);
    }

    /**
     * 可注入构造（测试用）。
     *
     * @param sink           事件出口
     * @param configSupplier 配置来源
     * @param cwd            工作目录
     * @param clientFactory  客户端工厂
     */
    AcpSessionService(Consumer<Event> sink, Supplier<AcpConfig> configSupplier, Path cwd,
                      ClientFactory clientFactory) {
        this(sink, configSupplier, cwd, clientFactory, false, EffortMemory.NONE, ModeMemory.NONE);
    }

    /**
     * 测试构造：带思考强度记忆。
     *
     * @param sink           事件出口
     * @param configSupplier 配置来源
     * @param cwd            工作目录
     * @param clientFactory  客户端工厂
     * @param effortMemory   跨会话记忆
     */
    AcpSessionService(Consumer<Event> sink, Supplier<AcpConfig> configSupplier, Path cwd,
                      ClientFactory clientFactory, EffortMemory effortMemory) {
        this(sink, configSupplier, cwd, clientFactory, false, effortMemory, ModeMemory.NONE);
    }

    /**
     * 测试构造：带思考强度与权限模式记忆。
     *
     * @param sink           事件出口
     * @param configSupplier 配置来源
     * @param cwd            工作目录
     * @param clientFactory  客户端工厂
     * @param effortMemory   思考强度记忆
     * @param modeMemory     权限模式记忆
     */
    AcpSessionService(Consumer<Event> sink, Supplier<AcpConfig> configSupplier, Path cwd,
                      ClientFactory clientFactory, EffortMemory effortMemory, ModeMemory modeMemory) {
        this(sink, configSupplier, cwd, clientFactory, false, effortMemory, modeMemory);
    }

    /**
     * 完整构造。
     *
     * @param sink           事件出口
     * @param configSupplier 配置来源
     * @param cwd            工作目录
     * @param clientFactory  客户端工厂
     * @param checkCommand   是否校验命令可执行
     * @param effortMemory   思考强度记忆
     * @param modeMemory     权限模式记忆
     */
    private AcpSessionService(Consumer<Event> sink, Supplier<AcpConfig> configSupplier, Path cwd,
                              ClientFactory clientFactory, boolean checkCommand, EffortMemory effortMemory,
                              ModeMemory modeMemory) {
        this(sink, configSupplier, cwd, clientFactory, checkCommand, effortMemory, modeMemory, null);
    }

    /**
     * 全参构造：额外注入会话级选择存储。
     *
     * @param sink           事件出口
     * @param configSupplier 配置来源
     * @param cwd            工作目录
     * @param clientFactory  客户端工厂
     * @param checkCommand   是否校验命令可执行
     * @param effortMemory   思考强度记忆
     * @param modeMemory     权限模式记忆
     * @param selectionMemory 会话级选择读写；null 表示不持久化
     */
    AcpSessionService(Consumer<Event> sink, Supplier<AcpConfig> configSupplier, Path cwd,
                      ClientFactory clientFactory, boolean checkCommand, EffortMemory effortMemory,
                      ModeMemory modeMemory, SessionSelectionMemory selectionMemory) {
        this.sink = Objects.requireNonNull(sink, "sink");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.cwd = Objects.requireNonNull(cwd, "cwd");
        this.clientFactory = Objects.requireNonNull(clientFactory, "clientFactory");
        this.checkCommand = checkCommand;
        this.effortMemory = effortMemory == null ? EffortMemory.NONE : effortMemory;
        this.modeMemory = modeMemory == null ? ModeMemory.NONE : modeMemory;
        this.selectionMemory = selectionMemory;
    }

    /**
     * 后台预加载选定 Agent 的模型，不发送用户提示词；切换与启动都在串行线程执行。
     * 快速连续选择只发布最后一次结果，失败保留空列表并记录诊断，不插入聊天错误块。
     */
    public void prepareAgent(String agentId) {
        if (closed.get()) return;
        long version = preparationVersion.incrementAndGet();
        worker.execute(() -> {
            if (closed.get() || version != preparationVersion.get()) return;
            try {
                selectAgent(agentId);
                boolean creating = currentSessionId().isBlank();
                ensureStarted(false);
                if (creating) preparedSessionUnannounced = true;
                if (version == preparationVersion.get()) {
                    emit(optionsEvent());
                }
            } catch (StartFailure | RuntimeException e) {
                if (e instanceof AuthRequiredSignal auth) {
                    rememberAuthRequired(auth.methods, auth.detail, null, null, true);
                    if (version == preparationVersion.get()) {
                        sink.accept(new Event.Models(List.of(), ""));
                        sink.accept(new Event.AuthRequired(auth.methods, auth.detail));
                    }
                    return;
                }
                AppLog.warn(LogChannel.ACP, "session_model_preparation_failed type={0}", e.getClass().getSimpleName());
                if (version == preparationVersion.get()) emit(new Event.Models(List.of(), ""));
            }
        });
    }

    /**
     * 换工作区：只更新后续新建 / 恢复会话使用的目录。
     *
     * <p>不动已建立的连接与串行 worker，正在跑的回合按旧目录继续收尾。</p>
     *
     * @param next 新工作目录（绝对路径）
     */
    public void rebind(Path next) {
        if (next == null || closed.get()) {
            return;
        }
        cwd = next.toAbsolutePath().normalize();
    }

    /** 将模型选择写回 ACP，会话串行处理，失败回填原值而不是只改 UI。 */
    public void selectModel(String model) {
        if (closed.get()) return;
        long version = preparationVersion.get();
        worker.execute(() -> {
            if (version != preparationVersion.get() || !modelOptions.models().contains(model)) return;
            AcpClient current;
            String targetSession;
            long epoch;
            AcpModeState before;
            synchronized (lock) {
                current = client;
                targetSession = sessionId;
                epoch = clientEpoch;
                before = modeState;
            }
            // 取消 / 重连窗口里 forceCancel 会把 client 置空，直接读字段会 NPE。
            if (current == null || targetSession == null) return;
            try {
                JsonNode options = current.setConfigOption(targetSession, modelConfigId, model);
                // 模型切换会重建思考强度选项；用上次记忆补写，Agent 未声明的模型保持不变。
                options = applyRememberedEffort(current, targetSession, options);
                synchronized (lock) {
                    if (version != preparationVersion.get() || current != client
                            || epoch != clientEpoch) return;
                    // 旧响应不能覆盖已经通过通知落地的更新；但即使通知先到，下面仍要
                    // 按「当前实际状态」记一次会话选择，否则用户这次切换不会持久化。
                    if (modeState == before) {
                        if (options == null) {
                            modelOptions = new ModelOptions(modelOptions.models(), model);
                        } else {
                            applyConfigOptions(options, null, true);
                        }
                    }
                }
            } catch (RuntimeException e) {
                AppLog.warn(LogChannel.ACP, "session_model_change_failed type={0}", e.getClass().getSimpleName());
            }
            rememberSelection(targetSession);
            if (version == preparationVersion.get()) emit(optionsEvent());
        });
    }

    /** 切换 Agent 实际声明的模式；确认前不修改当前值，RPC 不占 UI 线程。 */
    public void selectMode(String modeId) {
        long version = preparationVersion.get();
        boolean busy;
        synchronized (lock) {
            if (closed.get()) return;
            busy = activeRound != null;
        }
        if (busy) {
            // 取消 / 重连窗口里 UI 可能已置 modeChangePending 并禁用芯片；
            // 必须回填当前值解除 pending，否则权限芯片永久点不动。
            emit(optionsEvent());
            return;
        }
        worker.execute(() -> {
            AcpClient current;
            String id;
            long epoch;
            AcpModeState before;
            String agentId;
            synchronized (lock) {
                if (closed.get() || version != preparationVersion.get()) return;
                current = client;
                id = sessionId;
                epoch = clientEpoch;
                before = modeState;
                agentId = resolvedAgentId;
            }
            if (current == null || id == null || before.modes().stream().noneMatch(mode -> mode.id().equals(modeId))) {
                emit(optionsEvent());
                return;
            }
            boolean failed = false;
            boolean remember = false;
            boolean stale = false;
            try {
                JsonNode options = null;
                if (before.configId().isEmpty()) {
                    current.setMode(id, modeId);
                } else {
                    options = current.setConfigOption(id, before.configId(), modeId);
                    if (options == null || !options.isArray()) {
                        throw new IllegalStateException("session/set_config_option returned no configOptions");
                    }
                }
                synchronized (lock) {
                    if (version != preparationVersion.get() || current != client || epoch != clientEpoch) {
                        stale = true;
                    } else {
                        if (modeState == before) {
                            if (options != null) {
                                applyConfigOptions(options, null, true);
                            } else {
                                modeState = before.withCurrent(modeId);
                            }
                        }
                        // 部分 Agent 先发 config_option_update 通知、后回响应，此时 modeState 已不是
                        // before；仍要以「最终当前值就是请求值」判定成功，否则这次切换不会被记住。
                        remember = modeId.equals(modeState.current());
                    }
                }
            } catch (RuntimeException e) {
                failed = true;
                AppLog.warn(LogChannel.ACP, "session_mode_change_failed type={0}", e.getClass().getSimpleName());
            }
            // 记住用户成功切换的权限模式：部分 Agent 恢复会话时会把模式重置为默认值。
            if (!failed && !stale && remember) {
                modeMemory.remember(agentId, modeId);
                rememberSelection(id);
            }
            // 任何退出路径都要回填一次当前值，解除 UI 的 modeChangePending；
            // 否则取消 / 重连窗口里静默丢弃切换会让权限芯片与发送按钮永久禁用。
            if (!closed.get() && version == preparationVersion.get()) {
                emit(optionsEvent());
                if (failed) emit(new Event.ModeChangeFailed());
            }
        });
    }

    /**
     * 切换 Agent 声明的思考强度；确认前不修改当前值。
     *
     * <p>
     * 只接受当前声明列表中的值，成功后将本次选择记入「Agent + 模型」记忆。
     * 失败保留 Agent 最后确认值并发出 {@link Event.EffortChangeFailed}。
     * </p>
     *
     * @param value Agent 提供的档位值
     */
    public void selectThoughtLevel(String value) {
        long version = preparationVersion.get();
        synchronized (lock) {
            if (closed.get() || activeRound != null) return;
        }
        worker.execute(() -> {
            AcpClient current;
            String id;
            long epoch;
            AcpThoughtLevelState before;
            String agentId;
            String model;
            synchronized (lock) {
                if (closed.get() || version != preparationVersion.get()) return;
                current = client;
                id = sessionId;
                epoch = clientEpoch;
                before = thoughtLevelState;
                agentId = resolvedAgentId;
                model = modelOptions.current();
            }
            boolean valid = current != null && id != null && !before.configId().isEmpty()
                    && before.levels().stream().anyMatch(level -> level.value().equals(value));
            if (!valid) {
                emit(optionsEvent());
                return;
            }
            boolean failed = false;
            boolean remember = false;
            try {
                JsonNode options = current.setConfigOption(id, before.configId(), value);
                if (options == null || !options.isArray()) {
                    throw new IllegalStateException("session/set_config_option returned no configOptions");
                }
                synchronized (lock) {
                    if (version != preparationVersion.get() || current != client || epoch != clientEpoch) return;
                    if (thoughtLevelState == before) {
                        applyConfigOptions(options, null, true);
                        remember = true;
                    } else if (value.equals(thoughtLevelState.current())) {
                        remember = true;
                    }
                }
            } catch (RuntimeException e) {
                failed = true;
                AppLog.warn(LogChannel.ACP, "session_effort_change_failed type={0}", e.getClass().getSimpleName());
            }
            if (remember) effortMemory.remember(agentId, model, value);
            if (remember) rememberSelection(id);
            if (!closed.get() && version == preparationVersion.get()) {
                emit(optionsEvent());
                if (failed) emit(new Event.EffortChangeFailed());
            }
        });
    }

    /** 一次性回填模型、思考强度与模式，避免依赖项短暂显示旧值。 */
    private Event.Models optionsEvent() {
        synchronized (lock) {
            return new Event.Models(modelOptions.models(), modelOptions.current(),
                    thoughtLevelState.levels(), thoughtLevelState.current(),
                    modeState.modes(), modeState.current());
        }
    }

    /**
     * 用一份完整 configOptions 原子替换模型 / 思考强度 / 模式状态。
     *
     * @param options      原始配置选项
     * @param legacyModes  旧版模式声明；没有时为 null
     * @param keepModes    增量更新（通知 / 切换响应）时保留 Agent 未再声明的模式列表
     */
    private void applyConfigOptions(JsonNode options, JsonNode legacyModes, boolean keepModes) {
        modelOptions = parseModelOptions(options);
        modelConfigId = modelConfigId(options);
        thoughtLevelState = AcpThoughtLevelState.parse(options);
        AcpModeState parsed = AcpModeState.parse(options, legacyModes);
        modeState = keepModes ? keepDeclaredModes(parsed) : parsed;
    }

    /**
     * 增量配置更新里没有模式声明时保留上一次的列表。
     *
     * <p>
     * 部分 Agent（doubao）只在 {@code session/new} 的旧版 {@code modes} 里声明一次权限档，
     * 之后的 {@code config_option_update}（模型 / 思考强度 / {@code _permissions} 变更）与
     * {@code set_config_option} 响应都不带它。若按「新列表为空」清掉，权限 chip 会立刻消失，
     * 选择也记不下来。反过来，声明放在 configOptions 里的 Agent（{@code category=mode}）
     * 一旦发空列表就是真的没有模式了，必须照旧清空。
     * </p>
     *
     * @param parsed 这次更新解析出的模式状态
     * @return 最终采用的模式状态
     */
    private AcpModeState keepDeclaredModes(AcpModeState parsed) {
        if (!parsed.modes().isEmpty() || modeState.modes().isEmpty() || !modeState.configId().isEmpty()) {
            return parsed;
        }
        return modeState;
    }

    /**
     * 读取某个会话记住的选择；没有存储或没有记录时返回空记录。
     *
     * @param sessionId 会话 id
     * @return 选择
     */
    private SessionSelection loadSelection(String sessionId) {
        return selectionMemory == null ? SessionSelection.EMPTY : selectionMemory.find(sessionId);
    }

    /**
     * 恢复历史会话时的配置补写：会话记录优先，缺失类别退回跨会话记忆。
     *
     * @param target    协议客户端
     * @param sessionId 会话 id
     * @param options   当前 configOptions
     * @param local     会话记住的选择
     * @return 更新后的 configOptions
     */
    private JsonNode applyRestoredSelection(AcpClient target, String sessionId, JsonNode options,
                                            SessionSelection local) {
        JsonNode current = applySessionSelection(target, sessionId, options, local);
        // 会话没记录该类别时才用跨会话记忆（老数据兼容：升级前保存的会话没有选择文件）。
        if (local.mode().isBlank()) {
            current = applyRememberedMode(target, sessionId, current);
        }
        if (local.effort().isBlank()) {
            current = applyRememberedEffort(target, sessionId, current);
        }
        return current;
    }

    /**
     * 按「这个会话自己的选择」补写模型 / 思考强度 / 权限模式。
     *
     * <p>
     * 顺序固定为 模型 → 思考强度 → 权限模式：模型切换会重建思考强度选项，先定模型再补档位
     * 才不会把档位写进一张即将失效的选项表。每个类别都要求 Agent 仍声明该值，否则跳过
     * （旧值可能已被 Agent 下线）。
     * </p>
     *
     * @param target   协议客户端
     * @param sessionId 会话 id
     * @param options  当前 configOptions
     * @param local    该会话记住的选择
     * @return 更新后的 configOptions
     */
    private JsonNode applySessionSelection(AcpClient target, String sessionId, JsonNode options,
                                           SessionSelection local) {
        if (target == null || sessionId == null || local == null || local.isBlank()) {
            return options;
        }
        JsonNode current = options;
        // 1) 模型：只接受 Agent 当前声明列表中的值。
        if (!local.model().isBlank()) {
            ModelOptions models = parseModelOptions(current);
            if (models.models().contains(local.model()) && !local.model().equals(models.current())) {
                JsonNode updated = writeOption(target, sessionId, modelConfigId(current),
                        local.model(), "session_model_restored");
                if (updated != null) {
                    current = updated;
                }
            }
        }
        // 2) 思考强度：档位列表可能刚被模型切换重建，重新解析。
        if (!local.effort().isBlank()) {
            AcpThoughtLevelState effort = AcpThoughtLevelState.parse(current);
            if (!effort.configId().isEmpty()
                    && effort.levels().stream().anyMatch(level -> level.value().equals(local.effort()))
                    && !local.effort().equals(effort.current())) {
                JsonNode updated = writeOption(target, sessionId, effort.configId(),
                        local.effort(), "session_effort_restored");
                if (updated != null) {
                    current = updated;
                }
            }
        }
        // 3) 权限模式：与思考强度互不影响，最后补。
        if (!local.mode().isBlank()) {
            AcpModeState mode = AcpModeState.parse(current, null);
            if (!mode.configId().isEmpty()
                    && mode.modes().stream().anyMatch(item -> item.id().equals(local.mode()))
                    && !local.mode().equals(mode.current())) {
                JsonNode updated = writeOption(target, sessionId, mode.configId(),
                        local.mode(), "session_mode_restored");
                if (updated != null) {
                    current = updated;
                }
            }
        }
        return current;
    }

    /**
     * 写一个配置项并返回新的 configOptions；失败只记 WARN 并返回 {@code null}。
     *
     * @param target    协议客户端
     * @param sessionId 会话 id
     * @param configId  配置项 id
     * @param value     目标值
     * @param logKey    成功日志 key
     * @return 新的 configOptions；未写成功时为 {@code null}
     */
    private JsonNode writeOption(AcpClient target, String sessionId, String configId,
                                 String value, String logKey) {
        if (configId == null || configId.isBlank()) {
            return null;
        }
        try {
            JsonNode updated = target.setConfigOption(sessionId, configId, value);
            if (updated != null && updated.isArray()) {
                AppLog.info(LogChannel.ACP, logKey + " value={0}", value);
                return updated;
            }
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, logKey + "_failed type={0}", e.getClass().getSimpleName());
        }
        return null;
    }

    /**
     * 用会话上次见到的列表补齐 Agent 没有声明的类别（必须在持锁时调用）。
     *
     * <p>
     * 只在 Agent 完全没声明某类配置时兜底：一旦 Agent 给了列表就以 Agent 为准，
     * 不合并、不追加，避免把已下线的选项留在界面上。
     * </p>
     *
     * @param local 会话记住的选择
     */
    private void applySelectionFallback(SessionSelection local) {
        if (local == null || local.isBlank()) {
            return;
        }
        if (modelOptions.models().isEmpty() && !local.models().isEmpty()) {
            String current = local.models().contains(local.model()) ? local.model() : local.models().get(0);
            modelOptions = new ModelOptions(local.models(), current);
            AppLog.info(LogChannel.ACP, "session_selection_fallback category=model size={0}",
                    local.models().size());
        }
        if (thoughtLevelState.levels().isEmpty() && !local.effortLevels().isEmpty()) {
            thoughtLevelState = new AcpThoughtLevelState(local.effortLevels(), local.effort(), "");
            AppLog.info(LogChannel.ACP, "session_selection_fallback category=effort size={0}",
                    local.effortLevels().size());
        }
        if (modeState.modes().isEmpty() && !local.modes().isEmpty()) {
            modeState = new AcpModeState(local.modes(), local.mode(), "");
            AppLog.info(LogChannel.ACP, "session_selection_fallback category=mode size={0}",
                    local.modes().size());
        }
    }

    /**
     * 把当前生效的选择与该会话见过的列表写回会话记录。
     *
     * <p>写入在 worker 线程完成，不占 UI 线程；会话 id 未知时跳过。</p>
     *
     * @param targetSessionId 会话 id
     */
    private void rememberSelection(String targetSessionId) {
        if (selectionMemory == null || targetSessionId == null || targetSessionId.isBlank()) {
            return;
        }
        SessionSelection snapshot;
        synchronized (lock) {
            snapshot = new SessionSelection(modelOptions.current(), modelOptions.models(),
                    thoughtLevelState.current(), thoughtLevelState.levels(),
                    modeState.current(), modeState.modes());
        }
        selectionMemory.remember(targetSessionId, snapshot);
        AppLog.info(LogChannel.ACP, "session_selection_saved sessionId={0} model={1} effort={2} mode={3}",
                targetSessionId, snapshot.model(), snapshot.effort(), snapshot.mode());
    }

    /**
     * 记录一份 configOptions 的结构摘要，用于诊断「恢复后列表为空」这类问题。
     *
     * <p>只记结构不记内容：每个配置项的 id / category / type / 选项数量 / 当前值。
     * 这样能直接看出是哪一类（模型 / 思考强度 / 权限模式）在 {@code session/load} 里
     * 根本没被 Agent 声明，而不是靠界面现象反推。</p>
     *
     * @param phase     阶段标记（load / load_applied / new）
     * @param sessionId 会话 id
     * @param options   原始配置选项
     */
    private void logConfigOptionsShape(String phase, String sessionId, JsonNode options) {
        if (options == null || !options.isArray()) {
            AppLog.info(LogChannel.ACP, "config_options_shape phase={0} sessionId={1} shape={2}",
                    phase, sessionId, options == null ? "null" : options.getNodeType().toString());
            return;
        }
        StringBuilder summary = new StringBuilder();
        for (JsonNode option : options) {
            if (summary.length() > 0) {
                summary.append(' ');
            }
            int count = 0;
            JsonNode values = option.path("options");
            if (values.isArray()) {
                for (JsonNode value : values) {
                    count += value.has("group") && value.path("options").isArray()
                            ? value.path("options").size() : 1;
                }
            }
            summary.append(option.path("id").asText(""))
                    .append('[').append(option.path("category").asText("-")).append(']')
                    .append(':').append(option.path("type").asText("-"))
                    .append('=').append(count)
                    .append('@').append(option.path("currentValue").asText(""));
        }
        AppLog.info(LogChannel.ACP, "config_options_shape phase={0} sessionId={1} items={2} detail={3}",
                phase, sessionId, options.size(), summary.toString());
    }

    /**
     * 恢复会话后补写记忆的权限模式。
     *
     * <p>只在 Agent 仍声明该模式且与当前值不同时发一次 RPC；失败只记 WARN，
     * 不影响历史会话本身。</p>
     *
     * @param target          协议客户端
     * @param targetSessionId 会话 id
     * @param options         当前 configOptions
     * @return 更新后的 configOptions；未写回或失败时返回入参
     */
    private JsonNode applyRememberedMode(AcpClient target, String targetSessionId, JsonNode options) {
        if (target == null || targetSessionId == null || options == null || !options.isArray()) return options;
        AcpModeState mode = AcpModeState.parse(options, null);
        if (mode.configId().isEmpty() || mode.modes().isEmpty()) return options;
        String remembered = modeMemory.find(resolvedAgentId);
        if (remembered.isBlank() || remembered.equals(mode.current())
                || mode.modes().stream().noneMatch(item -> item.id().equals(remembered))) {
            return options;
        }
        try {
            JsonNode updated = target.setConfigOption(targetSessionId, mode.configId(), remembered);
            if (updated != null && updated.isArray()) {
                AppLog.info(LogChannel.ACP, "session_mode_restored value={0}", remembered);
                return updated;
            }
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, "session_mode_restore_failed type={0}",
                    e.getClass().getSimpleName());
        }
        return options;
    }

    /**
     * 旧版模式的恢复补写（{@code session/set_mode}）。
     *
     * <p>
     * 这类 Agent（doubao）的权限档只在 {@code session/new} 的 {@code modes} 里声明，
     * {@code session/load} 不带列表、{@code configOptions} 里也没有 mode 项，
     * 所以上面的 configOption 补写路径根本不会执行。补写必须在
     * {@code applyConfigOptions} 之后：加载结果里的默认档会覆盖更早的切换通知。
     * </p>
     *
     * <p>只在 Agent 仍声明该档且与当前值不同时发一次 RPC；失败只记 WARN。</p>
     *
     * @param target          协议客户端
     * @param targetSessionId 会话 id
     * @param local           这个会话自己的选择；没有记录时退回跨会话记忆
     */
    private void restoreLegacyMode(AcpClient target, String targetSessionId, SessionSelection local) {
        if (target == null || targetSessionId == null || targetSessionId.isBlank()) return;
        String wanted = local == null ? "" : local.mode();
        if (wanted.isBlank()) {
            wanted = modeMemory.find(resolvedAgentId);
        }
        if (wanted.isBlank()) return;
        final String wantedMode = wanted;
        synchronized (lock) {
            if (!modeState.configId().isEmpty() || modeState.modes().isEmpty()) return;
            if (wantedMode.equals(modeState.current())
                    || modeState.modes().stream().noneMatch(mode -> mode.id().equals(wantedMode))) {
                return;
            }
        }
        try {
            target.setMode(targetSessionId, wantedMode);
            AppLog.info(LogChannel.ACP, "session_mode_restored mode=legacy value={0}", wantedMode);
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, "session_mode_restore_failed type={0}",
                    e.getClass().getSimpleName());
        }
    }

    /**
     * 新会话 / 模型切换 / 恢复历史后补写上次确认的思考强度。
     *
     * <p>
     * 只在 Agent 仍声明该档位且与当前值不同时发一次 RPC；失败只记 WARN，
     * 不影响会话创建或模型切换本身。部分 Agent（如 CodeBuddy）在 {@code session/load}
     * 时把档位重置为默认值，因此恢复路径也要调用本方法；Agent 已保留正确档位时
     * 这里因值相同而跳过 RPC。
     * </p>
     *
     * @param target          协议客户端
     * @param targetSessionId 会话 id
     * @param options         当前 configOptions
     * @return 更新后的 configOptions；未写回或失败时返回入参
     */
    private JsonNode applyRememberedEffort(AcpClient target, String targetSessionId, JsonNode options) {
        if (target == null || targetSessionId == null || options == null || !options.isArray()) return options;
        AcpThoughtLevelState effort = AcpThoughtLevelState.parse(options);
        if (effort.configId().isEmpty() || effort.levels().isEmpty()) return options;
        String model = parseModelOptions(options).current();
        String remembered = effortMemory.find(resolvedAgentId, model);
        if (remembered.isBlank() || remembered.equals(effort.current())
                || effort.levels().stream().noneMatch(level -> level.value().equals(remembered))) {
            return options;
        }
        try {
            JsonNode updated = target.setConfigOption(targetSessionId, effort.configId(), remembered);
            if (updated != null && updated.isArray()) {
                AppLog.info(LogChannel.ACP, "session_effort_restored model={0} value={1}", model, remembered);
                return updated;
            }
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, "session_effort_restore_failed type={0}",
                    e.getClass().getSimpleName());
        }
        return options;
    }

    /**
     * 发送一条纯文本提示词（兼容旧调用）。
     *
     * @param text 用户文本
     */
    public void send(String text) {
        send(ComposerPayload.text(text));
    }

    /**
     * 发送一条用户提示词（文本 + 可选图片）。
     *
     * <p>启动、握手、建会话、提示词都在 worker 上串行完成；每轮终态最多发布一次。</p>
     *
     * @param payload 用户载荷
     */
    public void send(ComposerPayload payload) {
        if (payload == null || payload.isEmpty() || closed.get()) {
            return;
        }
        Round round;
        synchronized (lock) {
            if (closed.get()) return;
            if (activeRound != null) {
                // 恢复回合仍在后台跑（本地历史已可见、界面已可输入）：先排队，
                // 等恢复收尾后按顺序发送；其它回合仍沿用取消宽限期的原有排队规则。
                if ((activeRound.restore || activeRound.cancelling) && pendingPrompt == null) {
                    pendingPrompt = payload;
                }
                return;
            }
            round = new Round(false);
            activeRound = round;
        }
        worker.execute(() -> runPrompt(payload, round));
    }

    /** 取消当前轮次：后台通知 Agent，宽限期内不收尾则中止连接，绝不阻塞调用线程。 */
    public void cancel() {
        AcpClient current;
        String id;
        Round round;
        synchronized (lock) {
            round = activeRound;
            if (round == null || round.terminal || round.cancelling || closed.get()) return;
            round.cancelling = true;
            // 恢复回合里的排队提示词属于尚未真正发出的新请求：停止时一并撤销。
            if (round.restore) pendingPrompt = null;
            // 取消后的通知由 activeRound.cancelling 过滤；不要递增客户端世代，
            // 这样 Agent 在宽限期内正常收尾后仍可复用同一连接。
            current = client;
            id = sessionId;
            // 在锁内只登记定时任务，任务本身不能做阻塞 I/O。
            cancellationTimer.schedule(() -> forceCancel(round), AcpTimeouts.CANCEL_GRACE_MS,
                    TimeUnit.MILLISECONDS);
        }
        publishCancelled(round);
        cancelPendingPermissions();
        cancelPendingQuestions();
        if (current != null && id != null) {
            cancellationIo.execute(() -> {
                try {
                    current.cancel(id);
                } catch (RuntimeException e) {
                    AppLog.warn(LogChannel.ACP, "session_service_cancel_failed sessionId={0}", id);
                }
            });
        }
    }

    /** 为历史恢复登记一个串行回合。 */
    private Round beginRound() {
        synchronized (lock) {
            if (closed.get() || activeRound != null) return null;
            activeRound = new Round(true);
            return activeRound;
        }
    }

    /** 是否允许当前 worker 继续发请求。 */
    private boolean canContinue(Round round) {
        synchronized (lock) {
            return !closed.get() && activeRound == round && !round.cancelling && !round.terminal;
        }
    }

    /** 只发一个终态；取消优先于同轮正常响应，旧轮不能结束新轮。 */
    private void finishRound(Round round, Event terminal) {
        Event event;
        synchronized (lock) {
            if (closed.get() || activeRound != round || round.terminal) return;
            round.terminal = true;
            // 取消回合要等 workerDone 才释放；正常回合可在终态事件交给 UI 前释放，
            // 否则用户在 Completed/Failed 后立即发送会被错误丢弃。
            // 恢复回合的 HistoryLoaded 后面还跟着恢复期间的排队提示词，必须由
            // markWorkerDone 统一释放并启动，不能在发事件时抢先清空 activeRound。
            if (!round.cancelling && !round.restore) activeRound = null;
            event = terminal;
        }
        sink.accept(event);
    }

    /** 取消立即反馈一次；旧 worker 的资源回收由宽限定时器与 finally 分开处理。 */
    private void publishCancelled(Round round) {
        synchronized (lock) {
            if (closed.get() || round.terminal) return;
            round.terminal = true;
        }
        sink.accept(new Event.Cancelled());
    }

    /** 取消宽限期到期：仅中止仍未返回的旧 worker，避免误杀后续新回合。 */
    private void forceCancel(Round round) {
        AcpClient stale;
        synchronized (lock) {
            if (closed.get() || round.workerDone || round.abortIssued) return;
            round.abortIssued = true;
            stale = client;
            if (stale == null) return;
            client = null;
            initializeResult = null;
            sessionNeedsRestore = sessionId != null;
            clientEpoch++;
        }
        retire(stale);
    }

    /** worker 返回后取消其超时中止资格，并启动已经排队的下一轮。 */
    private void markWorkerDone(Round round) {
        ComposerPayload next;
        AcpClient cancelledClient = null;
        synchronized (lock) {
            round.workerDone = true;
            if (activeRound != round) return;
            // ACP 没有 prompt id，取消回合结束后无法区分迟到 session/update。
            // 隔离旧连接，下一轮用 session/load 恢复，避免旧通知进入新回合。
            if (round.cancelling && round.abortIssued && client != null) {
                cancelledClient = client;
                client = null;
                initializeResult = null;
                sessionNeedsRestore = sessionId != null;
                clientEpoch++;
            }
            activeRound = null;
            next = pendingPrompt;
            pendingPrompt = null;
            if (next != null && !closed.get()) {
                Round nextRound = new Round(false);
                activeRound = nextRound;
                try {
                    worker.execute(() -> runPrompt(next, nextRound));
                } catch (RuntimeException e) {
                    activeRound = null;
                    AppLog.warn(LogChannel.ACP, "session_service_pending_prompt_rejected");
                }
            }
        }
        if (cancelledClient != null) retire(cancelledClient);
    }

    /** 立即失败挂起 future/终止进程，慢速 close 由独立虚拟线程回收。 */
    private static void retire(AcpClient stale) {
        stale.abort();
        Thread.startVirtualThread(() -> closeQuietly(stale));
    }

    /**
     * 切换后续会话使用的 Agent。
     *
     * <p>
     * 已连接时关闭当前客户端并清空会话，下一次发送会用新 Agent 重新握手与建会话；
     * 调用方必须保证没有正在进行的提示词（{@code SessionController} 负责拦截）。
     * </p>
     *
     * @param agentId 配置里的 Agent id；空串表示回到默认 Agent
     * @return true 表示设置已生效
     */
    public boolean selectAgent(String agentId) {
        if (closed.get()) {
            return false;
        }
        String next = agentId == null ? "" : agentId;
        AcpClient stale;
        synchronized (lock) {
            if (next.equals(preferredAgentId)) return true;
            if (activeRound != null) return false;
            preferredAgentId = next;
            stale = client;
            client = null;
            sessionId = null;
            initializeResult = null;
            authResumePrompt = null;
            authResumeRestoreId = null;
            authResumePrepare = false;
            authMethods = List.of();
            authInProgress = false;
            preparedSessionUnannounced = false;
            modeState = AcpModeState.empty();
            thoughtLevelState = AcpThoughtLevelState.empty();
            resolvedAgentId = "";
            modelOptions = new ModelOptions(List.of(), "");
            clientEpoch++;
        }
        if (stale != null) retire(stale);
        AppLog.info(LogChannel.ACP, "session_service_agent_switch agentId={0}", next);
        return true;
    }

    /**
     * 当前 ACP 会话 id。
     *
     * @return 会话 id；未建会话时为空串
     */
    public String currentSessionId() {
        synchronized (lock) {
            return sessionId == null ? "" : sessionId;
        }
    }

    /**
     * 当前会话使用的 Agent 配置 id。
     *
     * <p>已建连时取实际解析到的 id，未建连时取用户选定的 id。配置变更（删除 / 禁用 Agent）
     * 后调用方据此判断当前会话的 Agent 是否还存在。</p>
     *
     * @return Agent 配置 id；从未选择过时为空串
     */
    public String currentAgentId() {
        String resolved = resolvedAgentId;
        return resolved == null || resolved.isBlank() ? preferredAgentId : resolved;
    }

    /**
     * 当前 Agent 是否声明支持图片提示词（ACP 握手结果）。
     *
     * @return 支持为 {@code true}；未握手时为 {@code false}
     */
    public boolean supportsImagePrompt() {
        synchronized (lock) {
            return initializeResult != null && initializeResult.supportsImagePrompt();
        }
    }

    /**
     * 当前 Agent 是否能收 {@code resource_link} 文件引用（ACP 握手结果）。
     *
     * @return 可发送文件附件为 {@code true}；未握手时为 {@code false}
     */
    public boolean supportsFileReferences() {
        synchronized (lock) {
            return initializeResult != null && initializeResult.supportsFileReferences();
        }
    }

    /**
     * 当前 Agent 是否只接受会话工作目录内的文件引用（doubao）。
     *
     * @return 只接受工作目录内文件为 {@code true}；未握手时为 {@code false}
     */
    public boolean requiresCwdOnlyFileReferences() {
        synchronized (lock) {
            return initializeResult != null && initializeResult.requiresCwdOnlyFileReferences();
        }
    }

    /**
     * 回应用户的审批决定。
     *
     * @param requestId 事件里的应用内请求 ID
     * @param optionId  协议选项 ID；{@code null} 表示取消整个请求
     * @return true 表示找到了等待中的请求
     */
    public boolean decidePermission(String requestId, String optionId) {
        CompletableFuture<AcpPermissionDecision> waiter = permissionWaiters.remove(requestId);
        if (waiter == null) {
            return false;
        }
        AcpPermissionDecision decision = optionId == null || optionId.isBlank()
                ? AcpPermissionDecision.cancelled()
                : AcpPermissionDecision.select(optionId);
        AppLog.info(LogChannel.ACP, "permission_user_decision requestId={0} optionId={1}",
                requestId, decision.isCancelled() ? "cancelled" : decision.optionId());
        return waiter.complete(decision);
    }

    /**
     * 取消一条待处理审批（对应行内审批的 Cancel request）。
     *
     * @param requestId 事件里的应用内请求 ID
     * @return true 表示找到了等待中的请求
     */
    public boolean cancelPermission(String requestId) {
        return decidePermission(requestId, null);
    }

    /**
     * 批量唤醒所有等待中的审批（取消 / 关闭时用）。
     */
    private void cancelPendingPermissions() {
        for (String requestId : List.copyOf(permissionWaiters.keySet())) {
            decidePermission(requestId, null);
        }
    }

    /**
     * 批量唤醒所有等待中的提问（取消 / 关闭时用）。
     */
    private void cancelPendingQuestions() {
        for (QuestionWaiter waiter : List.copyOf(questionWaiters.values())) {
            waiter.future().complete(AcpQuestionAnswer.cancelled());
        }
        questionWaiters.clear();
    }

    /**
     * 关闭服务：停止 worker、关闭连接与子进程。
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        cancelPendingPermissions();
        cancelPendingQuestions();
        cancellationTimer.shutdownNow();
        cancellationIo.shutdownNow();
        worker.shutdownNow();
        AcpClient current;
        synchronized (lock) {
            current = client;
            client = null;
            sessionId = null;
            initializeResult = null;
            activeRound = null;
            pendingPrompt = null;
            authResumePrompt = null;
            authResumeRestoreId = null;
            authResumePrepare = false;
            authMethods = List.of();
            authInProgress = false;
            clientEpoch++;
        }
        if (current != null) retire(current);
    }

    /**
     * 在 worker 上跑完一轮提示词。
     *
     * @param payload 用户载荷（文本 + 图片 + 文件引用）
     */
    private void runPrompt(ComposerPayload payload, Round round) {
        workerRound.set(round);
        long startedAt = System.currentTimeMillis();
        try (LogContext.Scope ignored = LogContext.open(sessionId, resolvedAgentId, round.requestId)) {
          try {
            if (!canContinue(round)) return;
            ensureStarted();
            LogContext.setAgentId(resolvedAgentId);
            LogContext.setSessionId(sessionId);
            if (!canContinue(round)) return;
            if (preparedSessionUnannounced) {
                preparedSessionUnannounced = false;
                AgentProfile agent = configSupplier.get().findAgent(preferredAgentId)
                        .or(() -> configSupplier.get().selectAgent()).orElse(null);
                if (agent != null) emit(new Event.Started(agent.displayName()));
            }
            AppLog.info(LogChannel.ACP, "session_service_prompt_start sessionId={0}", sessionId);
            AcpPromptResult result = promptWithParseRetry(payload, round);
            long elapsed = System.currentTimeMillis() - startedAt;
            AppLog.info(LogChannel.ACP,
                    "session_service_prompt_end sessionId={0} stopReason={1} elapsedMs={2}",
                    sessionId, result.stopReason(), elapsed);
            finishRound(round, new Event.Completed(result.stopReason()));
        } catch (StartFailure e) {
            if (e instanceof AuthRequiredSignal auth) {
                rememberAuthRequired(auth.methods, auth.detail, payload, null, false);
                finishRound(round, new Event.AuthRequired(auth.methods, auth.detail));
                return;
            }
            // 启动失败是可预期的业务降级（无 Agent / 命令不存在），记 WARN 不打整条异常栈
            AppLog.warn(LogChannel.ACP, "session_service_start_failed key={0} reason={1}",
                    e.messageKey, String.valueOf(e.getCause()));
            finishRound(round, new Event.Failed(e.messageKey, failureDetail(e.getCause())));
        } catch (AcpRequestException e) {
            if (isAuthRequired(e)) {
                List<AcpAuthMethod> methods = methodsFromError(e);
                String detail = failureDetail(e);
                rememberAuthRequired(methods, detail, payload, null, false);
                finishRound(round, new Event.AuthRequired(methods, detail));
                return;
            }
            AppLog.error(LogChannel.ACP, "session_service_prompt_failed sessionId={0} detail={1}",
                    e, sessionId, failureDetail(e));
            finishRound(round, new Event.Failed(promptFailureKey(e), failureDetail(e)));
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.ACP, "session_service_unexpected sessionId={0} detail={1}",
                    e, sessionId, failureDetail(e));
            finishRound(round, new Event.Failed(I18nKeys.UI_ERROR_PROMPT, failureDetail(e)));
        } finally {
            // 在启动阶段取消也必须收尾，即使尚无 sessionId 可以通知。
            finishCancelled(round);
            markWorkerDone(round);
            workerRound.remove();
          }
        }
    }

    /**
     * 发送提示词；协议层报告「无 id 的 Parse error」时重发一次。
     *
     * <p>对端只能对无法解析的一行回 {@code id:null} 的 Parse error，报文实际被丢弃。
     * 2026-12-10 豆包 CLI 2.40.2 实测：prompt 写入后 2ms 收到该错误，之后没有任何
     * {@code session/update} 或终态响应，界面一直停在运行中。根因是命令行解释器配置为
     * PowerShell 时，npm 的 cmd 壳未被拆开，pwsh 的管道按系统代码页重编码标准输入，
     * 中文提示词被破坏成非法 JSON（已在 {@code PlatformCommandResolver} 拆壳修复）。
     * 这里保留一次重发作为其它传输层异常的兜底；收到过本轮任何更新时不重试，
     * 避免把已经开始产出的回合重复提交。</p>
     *
     * @param payload 用户载荷
     * @param round   当前回合
     * @return 本轮结果
     */
    private AcpPromptResult promptWithParseRetry(ComposerPayload payload, Round round) {
        try {
            return client.prompt(sessionId, payload.text(), payload.images(), payload.files());
        } catch (AcpRequestException e) {
            if (e.code() != AcpErrorCodes.PARSE_ERROR || !canContinue(round)) {
                throw e;
            }
            // 给可能已经在路上的流式更新一点时间：收到更新说明报文并未丢失，不能重发。
            try {
                Thread.sleep(200L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw e;
            }
            if (!canContinue(round) || sawUpdate(round)) {
                throw e;
            }
            AppLog.warn(LogChannel.ACP, "session_service_prompt_retry sessionId={0} detail={1}",
                    sessionId, failureDetail(e));
            return client.prompt(sessionId, payload.text(), payload.images(), payload.files());
        }
    }

    /**
     * 本轮是否已经收到过 {@code session/update}。
     *
     * @param round 回合
     * @return 收到过为 {@code true}
     */
    private boolean sawUpdate(Round round) {
        synchronized (lock) {
            return round.sawUpdate;
        }
    }

    /** 仅在用户已经取消时兜底收尾，不把意外返回伪装成完成。 */
    private void finishCancelled(Round round) {
        synchronized (lock) {
            if (!round.cancelling) return;
        }
        finishRound(round, new Event.Cancelled());
    }

    /**
     * 恢复历史会话：握手后调用 {@code session/load}，由 Agent 回放历史。
     *
     * <p>回放通过普通 {@link Event} 流出（用户消息 / 文本 / 工具调用），
     * 完成后发 {@link Event.HistoryLoaded}；之后 {@link #send(String)} 续在原会话上。</p>
     *
     * @param sessionId 已有会话 ID
     */
    public void restore(String sessionId) {
        if (sessionId == null || sessionId.isBlank() || closed.get()) {
            return;
        }
        preparationVersion.incrementAndGet();
        Round round = beginRound();
        if (round == null) return;
        worker.execute(() -> {
            try (LogContext.Scope ignored = LogContext.open(sessionId, resolvedAgentId, round.requestId)) {
              workerRound.set(round);
              try {
                if (canContinue(round)) runRestore(sessionId);
              } finally {
                finishCancelled(round);
                markWorkerDone(round);
                workerRound.remove();
              }
            }
        });
    }

    /**
     * 最近一次可用的认证方式（登录窗口读取）。
     *
     * @return 认证方式；Agent 未声明时为空列表
     */
    public List<AcpAuthMethod> authMethods() {
        synchronized (lock) {
            return authMethods;
        }
    }

    /**
     * 按 Agent 声明的认证方式登录（非终端型方式）。
     *
     * <p>请求在 worker 上串行执行；结果通过 {@link Event.Authenticated} 或
     * {@link Event.AuthFailed} 返回。成功后自动续跑被认证门挡住的提示词或会话恢复。</p>
     *
     * @param methodId Agent 声明的认证方式 id（原样回传，不翻译）
     */
    public void authenticate(String methodId) {
        if (closed.get() || methodId == null || methodId.isBlank()) {
            return;
        }
        AcpClient current;
        synchronized (lock) {
            if (authInProgress) {
                return;
            }
            current = client;
            if (current != null) {
                authInProgress = true;
            }
        }
        if (current == null) {
            sink.accept(new Event.AuthFailed(""));
            return;
        }
        worker.execute(() -> {
            try {
                current.authenticate(methodId);
                AppLog.info(LogChannel.ACP, "session_service_authenticate_ok methodId={0}", methodId);
                resumeAfterAuth();
            } catch (AcpRequestException e) {
                AppLog.warn(LogChannel.ACP, "session_service_authenticate_failed methodId={0} code={1}",
                        methodId, e.code());
                synchronized (lock) {
                    authInProgress = false;
                }
                sink.accept(new Event.AuthFailed(failureDetail(e)));
            } catch (RuntimeException e) {
                AppLog.warn(LogChannel.ACP, "session_service_authenticate_failed methodId={0}", methodId);
                synchronized (lock) {
                    authInProgress = false;
                }
                sink.accept(new Event.AuthFailed(failureDetail(e)));
            }
        });
    }

    /**
     * 内置登录终端退出码 0 后调用：丢弃旧连接（保留会话 id 以走 {@code session/load}），
     * 重新握手并自动续跑被认证门挡住的操作。
     */
    public void completeTerminalAuth() {
        if (closed.get()) {
            return;
        }
        AcpClient stale;
        boolean hadPrompt;
        boolean hadRestore;
        boolean hadPrepare;
        synchronized (lock) {
            if (authInProgress) {
                return;
            }
            hadPrompt = authResumePrompt != null;
            hadRestore = authResumeRestoreId != null;
            hadPrepare = authResumePrepare;
            stale = client;
            client = null;
            initializeResult = null;
            authMethods = List.of();
            if (sessionId != null) {
                sessionNeedsRestore = true;
            }
            clientEpoch++;
        }
        AppLog.info(LogChannel.ACP,
                "session_service_terminal_auth_complete prompt={0} restore={1} prepare={2}",
                hadPrompt, hadRestore, hadPrepare);
        if (stale != null) {
            retire(stale);
        }
        resumeAfterAuth();
    }

    /**
     * 终端型认证方式的完整启动参数（Agent 原命令 + 原 args + 方式 args，叠加两层 env）。
     *
     * @param method 认证方式（必须为 terminal 型）
     * @return 启动参数；方法不适用或 Agent 配置不可用时为 null
     */
    public TerminalAuthSpec terminalAuthSpec(AcpAuthMethod method) {
        if (method == null || !method.terminal() || closed.get()) {
            return null;
        }
        AcpConfig config;
        try {
            config = configSupplier.get();
        } catch (RuntimeException e) {
            return null;
        }
        AgentProfile agent = config.findAgent(preferredAgentId).filter(AgentProfile::isEnabled)
                .or(() -> config.selectAgent()).orElse(null);
        if (agent == null || agent.command() == null || agent.command().isBlank()) {
            return null;
        }
        List<String> args = new ArrayList<>(agent.args() == null ? List.of() : agent.args());
        args.addAll(method.args());
        Map<String, String> environment = new LinkedHashMap<>(AcpClient.environmentFor(agent));
        environment.putAll(method.env());
        List<String> command = PlatformCommandResolver.resolve(agent.command(), args);
        return new TerminalAuthSpec(command, environment, cwd);
    }

    /**
     * 记录认证门挡住的操作与认证方式；随后由事件通知界面。
     *
     * @param methods        认证方式
     * @param detail         原始错误说明
     * @param resumePrompt   被挡住的提示词；恢复 / 准备场景为 null
     * @param resumeRestore  被挡住的恢复目标会话 id；提示词 / 准备场景为 null
     * @param resumePrepare  true 表示准备阶段（模型列表加载）被挡住
     */
    private void rememberAuthRequired(List<AcpAuthMethod> methods, String detail,
                                      ComposerPayload resumePrompt, String resumeRestore,
                                      boolean resumePrepare) {
        synchronized (lock) {
            if (methods != null && !methods.isEmpty()) {
                authMethods = List.copyOf(methods);
            }
            authResumePrompt = resumePrompt;
            authResumeRestoreId = resumeRestore;
            authResumePrepare = resumePrepare;
        }
        AppLog.warn(LogChannel.ACP, "session_service_auth_required methods={0} detail={1}",
                methods == null ? 0 : methods.size(), detail == null ? "" : detail);
    }

    /**
     * 判断协议错误是否表示「需要先登录」。
     *
     * <p>-32000 是 ACP 的 auth_required；个别 Agent 也复用该码报普通错误（如 model not found）且
     * 不声明任何认证方式。只有在错误 data 带 authMethods，或 initialize / 缓存里已有认证方式时，
     * 才按登录处理。</p>
     *
     * @param error 协议错误
     * @return true 表示走登录流程
     */
    private boolean isAuthRequired(AcpRequestException error) {
        if (error == null || error.code() != AcpErrorCodes.AUTH_REQUIRED) {
            return false;
        }
        if (!AcpAuthMethod.fromErrorData(error.data()).isEmpty()) {
            return true;
        }
        synchronized (lock) {
            if (!authMethods.isEmpty()) {
                return true;
            }
            return initializeResult != null && !initializeResult.parsedAuthMethods().isEmpty();
        }
    }

    /**
     * 从 auth_required 错误里取认证方式：错误 data 优先，其次最近声明，最后 initialize。
     *
     * @param error 协议错误
     * @return 认证方式；都没有时为空列表
     */
    private List<AcpAuthMethod> methodsFromError(AcpRequestException error) {
        List<AcpAuthMethod> fromError = AcpAuthMethod.fromErrorData(error == null ? null : error.data());
        if (!fromError.isEmpty()) {
            return fromError;
        }
        synchronized (lock) {
            if (!authMethods.isEmpty()) {
                return authMethods;
            }
            return initializeResult == null ? List.of() : initializeResult.parsedAuthMethods();
        }
    }

    /**
     * 登录成功后恢复被中断的操作：发 {@link Event.Authenticated}，再在 worker 上续跑提示词 / 恢复。
     * 可在 worker 或 FX 线程调用。
     */
    private void resumeAfterAuth() {
        ComposerPayload payload;
        String restoreId;
        boolean prepare;
        Round promptRound = null;
        Round restoreRound = null;
        AuthResume kind;
        synchronized (lock) {
            authInProgress = false;
            payload = authResumePrompt;
            restoreId = authResumeRestoreId;
            prepare = authResumePrepare;
            authResumePrompt = null;
            authResumeRestoreId = null;
            authResumePrepare = false;
            if (closed.get()) {
                payload = null;
                restoreId = null;
                prepare = false;
                kind = AuthResume.NONE;
            } else if (payload != null) {
                if (activeRound != null) {
                    // 极端并发：登录期间已有新回合在跑，排到队尾，不抢占。
                    pendingPrompt = payload;
                    payload = null;
                    kind = AuthResume.NONE;
                } else {
                    promptRound = new Round(false);
                    activeRound = promptRound;
                    kind = AuthResume.PROMPT;
                }
            } else if (restoreId != null) {
                if (activeRound != null) {
                    restoreId = null;
                    kind = AuthResume.NONE;
                } else {
                    restoreRound = new Round(true);
                    activeRound = restoreRound;
                    kind = AuthResume.RESTORE;
                }
            } else if (prepare) {
                kind = activeRound != null ? AuthResume.NONE : AuthResume.PREPARE;
            } else {
                kind = AuthResume.NONE;
            }
        }
        AppLog.info(LogChannel.ACP, "session_service_auth_resume kind={0}", kind);
        sink.accept(new Event.Authenticated(kind));
        final ComposerPayload queued = payload;
        final String targetId = restoreId;
        if (promptRound != null) {
            Round round = promptRound;
            worker.execute(() -> runPrompt(queued, round));
        } else if (restoreRound != null) {
            Round round = restoreRound;
            worker.execute(() -> {
                try (LogContext.Scope ignored = LogContext.open(targetId, resolvedAgentId, round.requestId)) {
                  workerRound.set(round);
                  try {
                    if (canContinue(round)) {
                      runRestore(targetId);
                    }
                  } finally {
                    finishCancelled(round);
                    markWorkerDone(round);
                    workerRound.remove();
                  }
                }
            });
        } else if (kind == AuthResume.PREPARE) {
            worker.execute(this::resumePrepare);
        }
    }

    /**
     * 登录成功后重新执行准备流程（创建会话并发布模型列表）；仍被认证门挡住时再次发 {@link Event.AuthRequired}。
     */
    private void resumePrepare() {
        try (LogContext.Scope ignored = LogContext.open(currentSessionId(), resolvedAgentId, "prepare")) {
          if (closed.get()) {
            return;
          }
          long version = preparationVersion.get();
          boolean creating = currentSessionId().isBlank();
          try {
            ensureStarted(false);
            LogContext.setAgentId(resolvedAgentId);
            LogContext.setSessionId(sessionId);
            if (creating) {
                preparedSessionUnannounced = true;
            }
            if (version == preparationVersion.get()) {
                emit(optionsEvent());
            }
          } catch (StartFailure | RuntimeException e) {
            if (e instanceof AuthRequiredSignal auth) {
                rememberAuthRequired(auth.methods, auth.detail, null, null, true);
                if (version == preparationVersion.get()) {
                    sink.accept(new Event.Models(List.of(), ""));
                    sink.accept(new Event.AuthRequired(auth.methods, auth.detail));
                }
                return;
            }
            AppLog.warn(LogChannel.ACP, "session_model_preparation_failed type={0}",
                    e.getClass().getSimpleName());
            if (version == preparationVersion.get()) {
                emit(new Event.Models(List.of(), ""));
            }
          }
        }
    }

    /**
     * 在 worker 上恢复会话。
     *
     * @param targetId 会话 ID
     */
    private void runRestore(String targetId) {
        try {
            preparedSessionUnannounced = false;
            // 恢复期间不发 Started（2026-11-27 起客户端在恢复路径内懒启动）：Started 到达时
            // sessionId 还是空，若本地快照已先渲染完（restoring 已归 false），控制器会把页签
            // 的会话 id 清掉。恢复的连接身份由 HistoryLoaded 承担，模型能力由 Models 承担。
            ensureClient(false);
            LogContext.setAgentId(resolvedAgentId);
            LogContext.setSessionId(targetId);
            AcpInitializeResult init;
            synchronized (lock) {
                init = initializeResult;
            }
            if (init == null || !init.supportsLoadSession()) {
                markRestoreFailed(targetId);
                emit(new Event.Failed(I18nKeys.ACP_ERROR_LOAD_UNSUPPORTED));
                return;
            }
            AppLog.info(LogChannel.ACP, "session_service_load_start sessionId={0}", targetId);
            AcpSession loaded = client.loadSession(targetId, cwd);
            // 部分 Agent（如 CodeBuddy）在 session/load 时把权限模式 / 思考强度重置为默认值，
            // 有的甚至整类配置项都不返回。先按「这个会话自己的选择」补写：
            // 恢复历史会话要回到它当时的值，而不是另一个会话最后用过的值。
            JsonNode options = loaded.configOptions();
            logConfigOptionsShape("load", targetId, options);
            SessionSelection local = loadSelection(targetId);
            options = applyRestoredSelection(client, targetId, options, local);
            logConfigOptionsShape("load_applied", targetId, options);
            synchronized (lock) {
                sessionId = targetId;
                sessionNeedsRestore = false;
                applyConfigOptions(options, loaded.modes(), false);
                // Agent 没声明某类配置时用会话上次见到的列表兜底，避免芯片整体消失。
                applySelectionFallback(local);
            }
            // 旧版 modes 不在 configOptions 里，补写只能放在加载结果落地之后。
            restoreLegacyMode(client, targetId, local);
            rememberSelection(targetId);
            emit(optionsEvent());
            AppLog.info(LogChannel.ACP, "session_service_load_done sessionId={0}", targetId);
            emit(new Event.HistoryLoaded(targetId));
        } catch (StartFailure e) {
            if (e instanceof AuthRequiredSignal auth) {
                markRestoreFailed(targetId);
                rememberAuthRequired(auth.methods, auth.detail, null, targetId, false);
                emit(new Event.AuthRequired(auth.methods, auth.detail));
                return;
            }
            AppLog.warn(LogChannel.ACP, "session_service_start_failed key={0} reason={1}",
                    e.messageKey, String.valueOf(e.getCause()));
            markRestoreFailed(targetId);
            emit(new Event.Failed(e.messageKey, failureDetail(e.getCause())));
        } catch (AcpRequestException e) {
            if (isAuthRequired(e)) {
                List<AcpAuthMethod> methods = methodsFromError(e);
                String detail = failureDetail(e);
                markRestoreFailed(targetId);
                rememberAuthRequired(methods, detail, null, targetId, false);
                emit(new Event.AuthRequired(methods, detail));
                return;
            }
            AppLog.error(LogChannel.ACP, "session_service_load_failed sessionId={0} detail={1}",
                    e, targetId, failureDetail(e));
            markRestoreFailed(targetId);
            emit(new Event.Failed(I18nKeys.ACP_ERROR_SESSION_LOAD, failureDetail(e)));
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.ACP,
                    "session_service_load_unexpected sessionId={0} detail={1}",
                    e, targetId, failureDetail(e));
            markRestoreFailed(targetId);
            emit(new Event.Failed(I18nKeys.ACP_ERROR_SESSION_LOAD, failureDetail(e)));
        }
    }

    /**
     * 恢复失败收尾：保留目标会话 id，下一次发送会再次尝试 {@code session/load}，
     * 避免静默新建空上下文；恢复期间排队的提示词一并撤销，等用户看过错误块再决定重试。
     *
     * @param targetId 恢复目标会话 id
     */
    private void markRestoreFailed(String targetId) {
        synchronized (lock) {
            if (sessionId == null) {
                sessionId = targetId;
            }
            sessionNeedsRestore = true;
            pendingPrompt = null;
        }
    }

    /**
     * 懒启动客户端：加载配置 → 起 Agent → initialize。
     *
     * @throws StartFailure 任一阶段失败（带对应文案 key）
     */
    private void ensureClient() throws StartFailure {
        ensureClient(true);
    }

    /** 预加载不产生会话活动事件，避免空会话进入历史索引。 */
    private void ensureClient(boolean publishStarted) throws StartFailure {
        long epoch;
        synchronized (lock) {
            if (client != null) return;
            checkLifecycle();
            epoch = ++clientEpoch;
            authMethods = List.of();
        }
        AcpConfig config;
        try {
            config = configSupplier.get();
        } catch (RuntimeException e) {
            throw new StartFailure(I18nKeys.UI_ERROR_START, e);
        }
        AgentProfile agent = config.findAgent(preferredAgentId).filter(AgentProfile::isEnabled)
                .or(() -> config.selectAgent()).orElse(null);
        if (agent == null) throw new StartFailure(I18nKeys.UI_ERROR_NO_AGENT, null);
        if (checkCommand && PlatformCommandResolver.findExecutable(agent.command()).isEmpty()) {
            throw new StartFailure(I18nKeys.UI_ERROR_START, null);
        }
        AcpClient launched;
        try {
            launched = clientFactory.create(agent, cwd, update -> onUpdate(epoch, update),
                    this::awaitPermission, this::awaitQuestion, line -> onStderr(epoch, line));
        } catch (IOException e) {
            throw new StartFailure(I18nKeys.ACP_ERROR_PROCESS_START, e);
        }
        // 握手之前发布半成品连接，让取消/关闭能立即失败挂起请求；不持锁等 RPC。
        synchronized (lock) {
            if (closed.get() || epoch != clientEpoch) {
                retire(launched);
                throw new StartFailure(I18nKeys.ACP_ERROR_INITIALIZE, null);
            }
            client = launched;
            resolvedAgentId = agent.id();
        }
        try {
            AppLog.info(LogChannel.ACP, "session_service_initialize_start agent={0}", agent.id());
            AcpInitializeResult init = launched.initialize();
            synchronized (lock) {
                checkLifecycle();
                if (client != launched || epoch != clientEpoch) {
                    throw new StartFailure(I18nKeys.ACP_ERROR_INITIALIZE, null);
                }
                initializeResult = init;
                authMethods = init.parsedAuthMethods();
            }
            AppLog.debug(LogChannel.ACP, "session_service_initialized agent={0} authMethods={1}",
                    agent.id(), authMethods.size());
            if (publishStarted) emit(new Event.Started(agent.displayName()));
        } catch (StartFailure e) {
            discardClient(launched, true);
            throw e;
        } catch (AcpRequestException e) {
            discardClient(launched, true);
            throw new StartFailure(I18nKeys.ACP_ERROR_INITIALIZE, e);
        }
    }

    /** 丢弃失效客户端；保留已有 sessionId，下一轮必须走 session/load。 */
    private void discardClient(AcpClient stale, boolean preserveSession) {
        synchronized (lock) {
            if (client == stale) {
                client = null;
                initializeResult = null;
                if (preserveSession) sessionNeedsRestore = sessionId != null;
                clientEpoch++;
            }
        }
        retire(stale);
    }

    /** 状态锁内的快速检查，阻止取消后继续启动/建会话。 */
    private void checkLifecycle() throws StartFailure {
        Round round = workerRound.get();
        if (closed.get() || (round != null && (activeRound != round || round.cancelling))) {
            throw new StartFailure(I18nKeys.ACP_ERROR_INITIALIZE, null);
        }
    }

    /**
     * 懒启动：确保客户端与会话都存在（没有会话时 {@code session/new}）。
     *
     * @throws StartFailure 任一阶段失败（带对应文案 key）
     */
    private void ensureStarted() throws StartFailure {
        ensureStarted(true);
    }

    /** 预加载时不直接发布模型，交由请求版本校验后发布。 */
    private void ensureStarted(boolean publishModels) throws StartFailure {
        ensureClient(publishModels);
        AcpClient current;
        String restoreId;
        synchronized (lock) {
            checkLifecycle();
            if (sessionId != null && !sessionNeedsRestore) return;
            current = client;
            restoreId = sessionNeedsRestore ? sessionId : null;
            if (restoreId != null && (initializeResult == null || !initializeResult.supportsLoadSession())) {
                throw new StartFailure(I18nKeys.ACP_ERROR_LOAD_UNSUPPORTED, null);
            }
        }
        try {
            AcpSession session = restoreId == null ? current.newSession(cwd) : current.loadSession(restoreId, cwd);
            JsonNode options;
            SessionSelection local = SessionSelection.EMPTY;
            if (restoreId == null) {
                // 新建会话：按跨会话记忆补写上次档位。
                options = applyRememberedEffort(current, session.sessionId(), session.configOptions());
            } else {
                // 恢复历史：先按会话自身记录补写，再退回跨会话记忆（与 runRestore 同一套规则）。
                local = loadSelection(session.sessionId());
                options = applyRestoredSelection(current, session.sessionId(), session.configOptions(), local);
            }
            synchronized (lock) {
                checkLifecycle();
                if (client != current) throw new StartFailure(I18nKeys.ACP_ERROR_SESSION_CREATE, null);
                sessionId = session.sessionId();
                sessionNeedsRestore = false;
                applyConfigOptions(options, session.modes(), false);
                applySelectionFallback(local);
            }
            if (restoreId != null) {
                // 旧版 modes 要在加载结果落地之后再补写（与 runRestore 同一处规则）。
                restoreLegacyMode(current, session.sessionId(), local);
            }
            AppLog.debug(LogChannel.ACP, "session_service_session_ready id={0} restored={1}",
                    session.sessionId(), restoreId != null);
            // 新会话一建立就把当前选择记下来，之后恢复这个会话才有本地的值可用。
            rememberSelection(session.sessionId());
            if (publishModels) emit(optionsEvent());
        } catch (StartFailure e) {
            discardClient(current, restoreId != null);
            throw e;
        } catch (AcpRequestException e) {
            if (isAuthRequired(e)) {
                // 认证门不是连接故障：保留已握手的客户端，authenticate 后同一连接可直接重试。
                throw new AuthRequiredSignal(methodsFromError(e), failureDetail(e));
            }
            discardClient(current, restoreId != null);
            throw new StartFailure(restoreId == null ? I18nKeys.ACP_ERROR_SESSION_CREATE
                    : I18nKeys.ACP_ERROR_SESSION_LOAD, e);
        }
    }

    /**
     * 从 {@code session/new} 的 configOptions 里取出模型下拉选项。
     *
     * <p>
     * ACP 的 configOptions 是会话配置选项数组：模型项通常是 {@code id=model}、{@code type=select}，
     * {@code options[].value} 是模型 id，{@code currentValue} 是当前值；也兼容对象形状。
     * 找不到或没有选项时返回空列表，UI 会隐藏模型芯片（UI_DESIGN §6）。
     * </p>
     *
     * @param configOptions 原始 JSON
     * @return 模型选项
     */
    static ModelOptions parseModelOptions(JsonNode configOptions) {
        if (configOptions == null || configOptions.isNull()) {
            return new ModelOptions(List.of(), "");
        }
        JsonNode option = null;
        if (configOptions.isArray()) {
            for (JsonNode item : configOptions) {
                String id = item.path("id").asText("");
                if (id.equalsIgnoreCase("model") || id.toLowerCase().contains("model")) {
                    option = item;
                    break;
                }
            }
        } else if (configOptions.isObject()) {
            option = configOptions.get("model");
            if (option == null) {
                option = configOptions.get("models");
            }
        }
        if (option == null) {
            return new ModelOptions(List.of(), "");
        }
        JsonNode values = option.isArray() ? option : option.get("options");
        List<String> models = new ArrayList<>();
        if (values != null && values.isArray()) {
            for (JsonNode value : values) {
                String id = value.path("value").asText("");
                if (id.isBlank()) {
                    id = value.path("name").asText("");
                }
                if (!id.isBlank() && !models.contains(id)) {
                    models.add(id);
                }
            }
        }
        String current = option.path("currentValue").asText("");
        return new ModelOptions(List.copyOf(models), current);
    }

    /** 读取真实模型配置项 ID，用于 session/set_config_option。 */
    private static String modelConfigId(JsonNode options) {
        if (options != null && options.isArray()) {
            for (JsonNode option : options) {
                String id = option.path("id").asText("");
                if (id.toLowerCase(java.util.Locale.ROOT).contains("model")) return id;
            }
        }
        return "model";
    }

    /** 模型选项解析结果。 */
    record ModelOptions(List<String> models, String current) {
    }

    /**
     * 设置客户端审批策略；只影响是否自动应答，不改变协议选项本身。
     *
     * @param policy 策略；{@code null} 视为全部询问
     */
    public void setPermissionPolicy(PermissionPolicy policy) {
        permissionPolicy = policy == null ? PermissionPolicy.ASK : policy;
    }

    /**
     * 按当前策略尝试自动决策。
     *
     * @param request 协议权限请求
     * @return 决策；{@code null} 表示仍需展示给用户
     */
    private AcpPermissionDecision autoDecision(AcpPermissionRequest request) {
        PermissionPolicy policy = permissionPolicy;
        if (policy == PermissionPolicy.ASK) {
            return null;
        }
        String kind = toolKind(request.toolCall());
        boolean write = switch (kind) {
            case "edit", "delete", "move", "write", "create", "patch" -> true;
            default -> false;
        };
        boolean execute = switch (kind) {
            case "execute", "shell", "bash", "run", "command" -> true;
            default -> false;
        };
        return switch (policy) {
            case ASK -> null;
            case ALL -> pickOption(request, "allow_always", "allow_once");
            case EDITS -> write ? pickOption(request, "allow_always", "allow_once") : null;
            case PLAN -> write || execute ? pickOption(request, "reject_always", "reject_once") : null;
        };
    }

    /** 读取协议 toolCall 的 kind；缺失时返回空串，不按标题猜测安全性。 */
    private static String toolKind(JsonNode toolCall) {
        return toolCall == null || !toolCall.isObject()
                ? "" : toolCall.path("kind").asText("").toLowerCase(java.util.Locale.ROOT);
    }

    /** 按协议 kind 顺序挑第一个存在的选项；没有匹配项时不自动决策。 */
    private static AcpPermissionDecision pickOption(AcpPermissionRequest request, String... kinds) {
        for (String kind : kinds) {
            var option = request.firstOption(kind);
            if (option.isPresent()) {
                return AcpPermissionDecision.select(option.get().optionId());
            }
        }
        return null;
    }

    /**
     * 识别并处理 CodeBuddy {@code AskUserQuestion}：它借 {@code session/request_permission} 提问，
     * 但答案必须走 {@code resolveInterruption}，所以按提问链路走 UI 的 {@code QuestionView}。
     *
     * <p>返回 {@code null} 表示不是该工具，调用方继续常规权限流程。</p>
     *
     * @param request 权限请求
     * @return 答复决策；非 AskUserQuestion 时为 {@code null}
     */
    private AcpPermissionDecision awaitCodeBuddyQuestion(AcpPermissionRequest request) {
        JsonNode toolCall = request.toolCall();
        JsonNode raw = request.raw();
        // 报文形状在不同 CodeBuddy 版本里可能不同：工具名可能在 toolCall._meta、toolCall.toolName
        // 或请求顶层；questions 可能在 rawInput / input / params（还可能是 JSON 字符串）。
        // 这里逐层探测，任一处命中即识别为提问；正常权限请求不含 questions 数组，不会误伤。
        String toolName = firstText(
                toolCall == null ? null : toolCall.path("_meta").path("codebuddy.ai/toolName"),
                toolCall == null ? null : toolCall.path("toolName"),
                toolCall == null ? null : toolCall.path("name"),
                // CodeBuddy Code Mode：外层是 DeferExecuteTool，真工具名在 rawInput.toolName。
                toolCall == null ? null : toolCall.path("rawInput").path("toolName"),
                raw == null ? null : raw.path("toolName"),
                raw == null ? null : raw.path("_meta").path("codebuddy.ai/toolName"));
        JsonNode rawInput = firstQuestionPayload(
                toolCall == null ? null : toolCall.path("rawInput"),
                toolCall == null ? null : toolCall.path("input"),
                toolCall == null ? null : toolCall.path("params"),
                raw == null ? null : raw.path("rawInput"),
                raw == null ? null : raw.path("input"),
                raw == null ? null : raw.path("params"),
                raw);
        boolean named = toolName.toLowerCase(java.util.Locale.ROOT).contains("askuserquestion");
        boolean shaped = rawInput != null && rawInput.path("questions").size() > 0;
        if ((!named && !shaped) || rawInput == null) {
            return null;
        }
        String toolCallId = request.toolCallId();
        if (toolCallId.isBlank() && toolCall != null) {
            toolCallId = toolCall.path("id").asText("");
        }
        if (toolCallId.isBlank() && raw != null) {
            toolCallId = raw.path("toolCallId").asText("");
        }

        String requestId = "q-" + questionSeq.incrementAndGet();
        CompletableFuture<AcpQuestionAnswer> waiter = new CompletableFuture<>();
        questionWaiters.put(requestId, new QuestionWaiter(requestId, request.sessionId(), waiter));
        List<QuestionField> fields = QuestionCodec.CODEBUDDY.parseFields(rawInput);
        String question = QuestionCodec.CODEBUDDY.parseQuestion(rawInput);
        AppLog.info(LogChannel.ACP, "question_prompt requestId={0} tool=AskUserQuestion fields={1}",
                requestId, fields.size());
        try {
            emit(new Event.QuestionAsked(requestId, "AskUserQuestion", question, fields, 0));
        } catch (RuntimeException e) {
            questionWaiters.remove(requestId);
            AppLog.warn(LogChannel.ACP, "question_emit_failed requestId={0}", requestId);
            return AcpPermissionDecision.codeBuddyQuestion("reject", toolCallId, "deny", null);
        }

        AcpQuestionAnswer answer;
        try {
            answer = waiter.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            answer = AcpQuestionAnswer.cancelled();
        } catch (java.util.concurrent.ExecutionException e) {
            answer = AcpQuestionAnswer.cancelled();
        } finally {
            questionWaiters.remove(requestId);
        }

        if (answer.isAccepted()) {
            java.util.Map<String, Object> answers =
                    ((CodeBuddyQuestionCodec) QuestionCodec.CODEBUDDY).toAnswers(rawInput, answer.content());
            AppLog.info(LogChannel.ACP, "question_user_answer requestId={0} tool=AskUserQuestion", requestId);
            return AcpPermissionDecision.codeBuddyQuestion("allow", toolCallId, "allow", answers);
        }
        AppLog.info(LogChannel.ACP, "question_user_cancel requestId={0} tool=AskUserQuestion", requestId);
        return AcpPermissionDecision.codeBuddyQuestion("reject", toolCallId, "deny", null);
    }

    /** 返回第一个非空文本节点。 */
    private static String firstText(JsonNode... nodes) {
        for (JsonNode node : nodes) {
            if (node != null && node.isTextual() && !node.asText("").isBlank()) {
                return node.asText("");
            }
        }
        return "";
    }

    /** 把文本节点当 JSON 再解析一次；已是对象则原样返回。 */
    private static JsonNode asObject(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            return node;
        }
        if (node.isTextual()) {
            try {
                return new ObjectMapper().readTree(node.asText(""));
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    /** 返回第一个含 questions 数组的 payload（支持 JSON 字符串 / Code Mode 的 params 包装）。 */
    private static JsonNode firstQuestionPayload(JsonNode... nodes) {
        for (JsonNode node : nodes) {
            JsonNode payload = unwrapQuestions(node);
            if (payload != null) {
                return payload;
            }
        }
        return null;
    }

    /** 解开一层 params / input 包装，直到找到 questions 数组。 */
    private static JsonNode unwrapQuestions(JsonNode node) {
        JsonNode object = asObject(node);
        if (object == null) {
            return null;
        }
        if (object.path("questions").isArray()) {
            return object;
        }
        JsonNode params = asObject(object.path("params"));
        if (params != null && params.path("questions").isArray()) {
            return params;
        }
        JsonNode input = asObject(object.path("input"));
        if (input != null && input.path("questions").isArray()) {
            return input;
        }
        return null;
    }

    /**
     * 权限处理器：把协议请求转成 UI 事件并阻塞等待用户决定。
     *
     * <p>
     * 由 {@link AcpClient} 的权限线程调用，不能碰 JavaFX 节点；事件经 {@link #sink} 交给
     * {@code SessionController} 切回 UI 线程。取消 / 关闭会通过 {@link #cancelPendingPermissions()}
     * 唤醒这里，避免单线程权限执行器被永久占住。
     * </p>
     *
     * @param request 协议权限请求
     * @return 用户决定；等待被中断或关闭时返回 {@code cancelled}
     */
    private AcpPermissionDecision awaitPermission(AcpPermissionRequest request) {
        // CodeBuddy AskUserQuestion 走 request_permission，但本质是提问：先识别并转 QuestionAsked。
        // 必须放在 autoDecision 之前——自动放行策略不能吞掉用户的提问。
        AcpPermissionDecision codeBuddyQuestion = awaitCodeBuddyQuestion(request);
        if (codeBuddyQuestion != null) {
            return codeBuddyQuestion;
        }
        AcpPermissionDecision auto = autoDecision(request);
        if (auto != null) {
            AppLog.info(LogChannel.ACP, "permission_policy_auto toolCallId={0} option={1}",
                    request.toolCallId(), auto.isCancelled() ? "cancelled" : auto.optionId());
            return auto;
        }
        String requestId = "perm-" + permissionSeq.incrementAndGet();
        CompletableFuture<AcpPermissionDecision> waiter = new CompletableFuture<>();
        permissionWaiters.put(requestId, waiter);

        PermissionDetails details = describePermission(request.toolCall());
        List<PermissionOption> options = new ArrayList<>();
        for (AcpPermissionOption option : request.options()) {
            options.add(new PermissionOption(option.optionId(), option.name(), option.kind()));
        }
        int pending = 0;
        synchronized (lock) {
            if (client != null) {
                pending = Math.max(0, client.pendingPermissionCount(request.sessionId()) - 1);
            }
        }
        AppLog.info(LogChannel.ACP, "permission_prompt requestId={0} toolCallId={1} options={2}",
                requestId, request.toolCallId(), options.size());
        try {
            emit(new Event.PermissionRequested(requestId, details.toolName(), details.target(),
                    details.requestText(), List.copyOf(options), pending));
        } catch (RuntimeException e) {
            // 事件出口异常时不能让权限线程永久等待
            permissionWaiters.remove(requestId);
            AppLog.warn(LogChannel.ACP, "permission_emit_failed requestId={0}", requestId);
            return AcpPermissionDecision.cancelled();
        }
        try {
            return waiter.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return AcpPermissionDecision.cancelled();
        } catch (java.util.concurrent.ExecutionException e) {
            AppLog.warn(LogChannel.ACP, "permission_wait_failed requestId={0}", requestId);
            return AcpPermissionDecision.cancelled();
        } finally {
            permissionWaiters.remove(requestId);
        }
    }

    /**
     * 提问处理器：把协议提问转成 UI 事件并阻塞等待用户作答。
     *
     * <p>
     * 由 {@link AcpClient} 的提问线程调用，不能碰 JavaFX 节点；事件经 {@link #sink} 交给
     * {@code SessionController} 切回 UI 线程。取消 / 关闭会通过 {@link #cancelPendingQuestions()}
     * 唤醒这里，避免单线程提问执行器被永久占住。
     * </p>
     *
     * @param request 协议提问请求
     * @return 用户回答；等待被中断或关闭时返回 {@code cancelled}
     */
    private AcpQuestionAnswer awaitQuestion(AcpElicitationRequest request) {
        String requestId = "q-" + questionSeq.incrementAndGet();
        CompletableFuture<AcpQuestionAnswer> waiter = new CompletableFuture<>();
        questionWaiters.put(requestId, new QuestionWaiter(requestId, request.sessionId(), waiter));

        String toolName = lastToolNameBySession.getOrDefault(request.sessionId(), "");
        List<QuestionField> fields = parseQuestionFields(request.requestedSchema());
        // 提问执行器是单线程，额外排队的请求仍留在 AcpClient 的 pendingElicitations 里；
        // questionWaiters 只包含当前这一条，不能用来表示「还有多少条」。
        AcpClient activeClient = client;
        int pending = activeClient == null
                ? Math.max(0, pendingQuestionCountOf(request.sessionId()) - 1)
                : Math.max(0, activeClient.pendingQuestionCount(request.sessionId()) - 1);
        AppLog.info(LogChannel.ACP, "question_prompt requestId={0} elicitationId={1} fields={2}",
                requestId, request.elicitationId(), fields.size());
        try {
            emit(new Event.QuestionAsked(requestId, toolName, request.message(), fields, pending));
        } catch (RuntimeException e) {
            // 事件出口异常时不能让提问线程永久等待
            questionWaiters.remove(requestId);
            AppLog.warn(LogChannel.ACP, "question_emit_failed requestId={0}", requestId);
            return AcpQuestionAnswer.cancelled();
        }
        try {
            return waiter.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return AcpQuestionAnswer.cancelled();
        } catch (java.util.concurrent.ExecutionException e) {
            AppLog.warn(LogChannel.ACP, "question_wait_failed requestId={0}", requestId);
            return AcpQuestionAnswer.cancelled();
        } finally {
            questionWaiters.remove(requestId);
        }
    }

    /**
     * 用户作答一个待处理的提问。
     *
     * @param requestId 应用内提问请求 ID
     * @param content   字段答案内容（字段键 → 答案）；取消由 {@link #cancelQuestion} 处理
     * @return true 表示找到了等待中的提问并完成它
     */
    public boolean answerQuestion(String requestId, Map<String, Object> content) {
        QuestionWaiter waiter = questionWaiters.remove(requestId);
        if (waiter == null) {
            return false;
        }
        AppLog.info(LogChannel.ACP, "question_user_answer requestId={0}", requestId);
        waiter.future().complete(AcpQuestionAnswer.accepted(content));
        return true;
    }

    /**
     * 取消一个待处理的提问。
     *
     * @param requestId 应用内提问请求 ID
     * @return true 表示找到了等待中的提问并取消它
     */
    public boolean cancelQuestion(String requestId) {
        QuestionWaiter waiter = questionWaiters.remove(requestId);
        if (waiter == null) {
            return false;
        }
        AppLog.info(LogChannel.ACP, "question_user_cancel requestId={0}", requestId);
        waiter.future().complete(AcpQuestionAnswer.cancelled());
        return true;
    }

    /**
     * 统计某会话内排队 / 进行中的提问数量。
     *
     * @param sessionId 会话 ID
     * @return 数量
     */
    private int pendingQuestionCountOf(String sessionId) {
        int count = 0;
        for (QuestionWaiter waiter : questionWaiters.values()) {
            if (sessionId.equals(waiter.sessionId())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 把提问表单 schema 解析成 UI 字段列表。
     *
     * <p>OpenCode 会在自定义答案字段上追加 {@code <key>_custom} 形态的属性；这里整体跳过该类派生字段，
     * 由所属字段承载「自定义答案」。</p>
     *
     * @param schema 表单 schema（JSON Schema 对象形态）
     * @return 字段列表；schema 缺失时返回空列表
     */
    static List<QuestionField> parseQuestionFields(JsonNode schema) {
        return QuestionCodec.OPENCODE.parseFields(schema);
    }

    /**
     * 把协议 {@code toolCall} 映射成审批块要展示的三段文本。
     *
     * <p>
     * 只读取结构化字段（title / kind / locations / rawInput 的常见键），不把整棵 JSON
     * 倒进界面；请求原文截断到 2000 字符，避免超长脚本撑破会话。
     * </p>
     *
     * @param toolCall 协议工具调用
     * @return 展示字段
     */
    static PermissionDetails describePermission(JsonNode toolCall) {
        if (toolCall == null || !toolCall.isObject()) {
            return new PermissionDetails("", "", "");
        }
        String toolName = text(toolCall, "toolName");
        if (toolName.isBlank()) {
            toolName = text(toolCall, "title");
        }
        if (toolName.isBlank()) {
            toolName = text(toolCall, "kind");
        }

        String target = "";
        JsonNode locations = toolCall.get("locations");
        if (locations != null && locations.isArray()) {
            for (JsonNode location : locations) {
                target = text(location, "path");
                if (!target.isBlank()) {
                    break;
                }
            }
        }

        JsonNode rawInput = toolCall.get("rawInput");
        if (target.isBlank() && rawInput != null && rawInput.isObject()) {
            for (String key : List.of("path", "filePath", "file", "cwd")) {
                target = text(rawInput, key);
                if (!target.isBlank()) {
                    break;
                }
            }
        }

        String requestText = "";
        if (rawInput != null && rawInput.isTextual()) {
            requestText = rawInput.asText("");
        } else if (rawInput != null && rawInput.isObject()) {
            for (String key : List.of("command", "cmd", "script", "query")) {
                requestText = text(rawInput, key);
                if (!requestText.isBlank()) {
                    break;
                }
            }
        }
        if (requestText.isBlank()) {
            JsonNode content = toolCall.get("content");
            if (content != null && content.isArray()) {
                for (JsonNode block : content) {
                    String text = block.path("content").path("text").asText("");
                    if (text.isBlank()) {
                        text = block.path("text").asText("");
                    }
                    if (!text.isBlank()) {
                        requestText = text;
                        break;
                    }
                }
            }
        }
        return new PermissionDetails(toolName.trim(), clip(target.trim(), 500),
                clip(requestText.trim(), 2000));
    }

    /**
     * 读取文本字段；缺失或非文本时返回空串。
     *
     * @param node 对象
     * @param key  字段名
     * @return 文本
     */
    private static String text(JsonNode node, String key) {
        JsonNode value = node == null ? null : node.get(key);
        return value == null || !value.isTextual() ? "" : value.asText("");
    }

    /**
     * 截断过长文本（按 Java 字符计），保留前缀。
     *
     * @param value 原文
     * @param max   最大长度
     * @return 截断结果
     */
    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    /**
     * 审批块的展示字段。
     *
     * @param toolName    工具名
     * @param target      目标
     * @param requestText 请求原文
     */
    record PermissionDetails(String toolName, String target, String requestText) {
    }

    /**
     * 把 {@code session/update} 转成 UI 无关事件。
     *
     * @param update 原始会话更新
     */
    private void onUpdate(AcpSessionUpdate update) {
        if ("config_option_update".equals(update.kind()) || "current_mode_update".equals(update.kind())) {
            synchronized (lock) {
                if (!update.sessionId().equals(sessionId)) return;
                if ("config_option_update".equals(update.kind())) {
                    JsonNode options = update.update().get("configOptions");
                    if (options == null || !options.isArray()) return;
                    applyConfigOptions(options, null, true);
                } else if (modeState.configId().isEmpty()) {
                    modeState = modeState.withCurrent(update.update().path("currentModeId").asText(""));
                } else {
                    return;
                }
            }
            emit(optionsEvent());
            return;
        }
        if ("usage_update".equals(update.kind())) {
            // used / size 是当前上下文占用与窗口总量；cost 不属于本轮展示范围。
            int size = update.update().path("size").asInt(0);
            if (size > 0) {
                emit(new Event.Usage(update.update().path("used").asInt(0), size));
            }
            return;
        }
        if ("available_commands_update".equals(update.kind())) {
            // 与配置通知一样按会话过滤：旧会话迟到的命令列表不能覆盖当前会话。
            // 但会话 id 要等 worker 从 session/new 返回后才发布，而这条通知常常紧随
            // 响应在同一读线程上先到；此时 sessionId 还是空，不能因此丢掉，否则该会话
            // 整个生命周期都收不到命令列表（2026-12-13 真机复现）。
            synchronized (lock) {
                if (sessionId != null && !sessionId.isBlank() && !update.sessionId().equals(sessionId)) {
                    return;
                }
            }
            JsonNode list = update.update().get("availableCommands");
            if (list == null || !list.isArray()) return;
            List<SessionCommand> commands = new ArrayList<>();
            for (JsonNode item : list) {
                if (item == null || !item.isObject()) continue;
                String name = item.path("name").asText("").trim();
                if (name.isEmpty()) continue;
                String hint = "";
                JsonNode input = item.get("input");
                if (input != null && input.isObject()) {
                    hint = input.path("hint").asText("");
                }
                commands.add(new SessionCommand(name, item.path("description").asText(""), hint));
            }
            // 命令不常来（创建 / 恢复会话、Agent 改命令时），留一条 INFO 便于确认到达。
            AppLog.info(LogChannel.ACP, "available_commands sessionId={0} count={1}",
                    update.sessionId(), commands.size());
            emit(new Event.Commands(commands));
            return;
        }
        if ("agent_message_chunk".equals(update.kind())) {
            String text = update.update().path("content").path("text").asText("");
            if (!text.isEmpty()) {
                emit(new Event.TextChunk(text));
            }
            return;
        }
        if ("agent_thought_chunk".equals(update.kind())) {
            String text = update.update().path("content").path("text").asText("");
            if (!text.isEmpty()) {
                emit(new Event.ThoughtChunk(text));
            }
            return;
        }
        if ("user_message_chunk".equals(update.kind())) {
            String text = update.update().path("content").path("text").asText("");
            if (!text.isEmpty()) {
                emit(new Event.UserMessageChunk(text));
            }
            return;
        }
        if ("tool_call".equals(update.kind()) || "tool_call_update".equals(update.kind())) {
            ToolCallState state = describeToolCall(update.update());
            if (!state.toolCallId().isBlank()) {
                lastToolNameBySession.put(update.sessionId(), state.name());
                emit(new Event.ToolUpdated(state));
            }
        }
    }

    /**
     * stderr 一行：写入 Logs 的 agent-stderr 通道（已脱敏）。
     *
     * @param line 原始行
     */
    private void onStderr(long epoch, String line) {
        synchronized (lock) {
            if (closed.get() || epoch != clientEpoch) return;
        }
        AppLog.infoRaw(LogChannel.AGENT_STDERR, line);
    }

    /**
     * 把 {@code tool_call} / {@code tool_call_update} 解析成展示快照。
     *
     * <p>字段缺失保留空串；只有显式出现的字段才覆盖上一次的值，由 UI 侧合并。</p>
     *
     * @param update 协议更新内容
     * @return 快照
     */
    static ToolCallState describeToolCall(JsonNode update) {
        if (update == null || !update.isObject()) {
            return new ToolCallState("", "", "", "", "", "", "", "", "", List.of());
        }
        String location = "";
        JsonNode locations = update.get("locations");
        if (locations != null && locations.isArray() && !locations.isEmpty()) {
            location = text(locations.get(0), "path");
        }
        JsonNode rawInput = update.get("rawInput");
        if (location.isBlank()) {
            location = inputTarget(rawInput);
        }
        LineStats stats = describeLineStats(update, rawInput);
        return new ToolCallState(
                text(update, "toolCallId"),
                text(update, "title"),
                inputDescription(rawInput),
                text(update, "name"),
                text(update, "kind"),
                text(update, "status"),
                location,
                summarizeInput(rawInput),
                summarizeOutput(update.get("rawOutput")),
                contentLines(update.get("content")),
                stats.additions(),
                stats.deletions());
    }

    /** 未知的增删行统计。 */
    private static final LineStats UNKNOWN_LINE_STATS = new LineStats(-1, -1);

    /**
     * 增删行统计：优先内容块 diff，其次 rawOutput 的统一 diff，再从编辑输入估算，
     * 最后兼容 write 工具的整段内容。拿不到就返回未知，不显示伪造的 0/0。
     */
    private static LineStats describeLineStats(JsonNode update, JsonNode rawInput) {
        if (!mayCarryLineStats(update)) {
            return UNKNOWN_LINE_STATS;
        }
        LineStats stats = contentDiffStats(update.get("content"));
        if (stats.known()) {
            return stats;
        }
        JsonNode rawOutput = update.get("rawOutput");
        if (rawOutput != null && rawOutput.isObject()) {
            JsonNode metadata = rawOutput.get("metadata");
            if (metadata != null && metadata.isObject()) {
                String diff = text(metadata, "diff");
                if (!diff.isBlank()) {
                    stats = unifiedDiffStats(diff);
                    if (stats.known()) {
                        return stats;
                    }
                }
            }
        }
        stats = rawInputStats(rawInput);
        if (stats.known()) {
            return stats;
        }
        if (rawInput != null && rawInput.isObject()
                && isWriteTool(text(update, "kind"), text(update, "name"))) {
            JsonNode content = rawInput.get("content");
            if (content != null && content.isTextual()) {
                return lineDiffStats("", content.asText(""));
            }
        }
        return UNKNOWN_LINE_STATS;
    }

    /**
     * 该工具更新是否可能携带编辑增删行统计。
     *
     * <p>读文件、命令输出、搜索等工具的结果正文可能包含以 {@code +}/{@code -} 开头的行，
     * 不能按 diff 解析；只有编辑 / 写入类，或协议未给出类型线索（旧测试与部分 Agent）
     * 时才继续尝试。明确标成 {@code read}/{@code execute}/{@code search}/{@code fetch}
     * 等非编辑类型时直接返回未知。</p>
     *
     * @param update 协议更新
     * @return true 表示可以尝试统计增删行
     */
    private static boolean mayCarryLineStats(JsonNode update) {
        String kind = text(update, "kind").trim().toLowerCase(java.util.Locale.ROOT);
        if ("edit".equals(kind) || "write".equals(kind) || "create".equals(kind)
                || "replace".equals(kind)) {
            return true;
        }
        if (!kind.isBlank() && !"other".equals(kind)) {
            return false;
        }
        String name = text(update, "name").trim().toLowerCase(java.util.Locale.ROOT);
        if (name.isBlank()) {
            // 没有任何类型线索时保留旧行为，避免误伤只发 diff 内容的 Agent / 测试。
            return true;
        }
        int separator = Math.max(name.lastIndexOf('.'), Math.max(name.lastIndexOf('/'),
                name.lastIndexOf(':')));
        if (separator >= 0 && separator + 1 < name.length()) {
            name = name.substring(separator + 1);
        }
        return switch (name) {
            case "edit", "edit_file", "editfile", "write", "write_file", "writefile",
                 "create", "create_file", "replace", "strreplace", "apply_patch" -> true;
            default -> false;
        };
    }

    /**
     * 内容块中的增删行统计：兼容 {@code type=diff}（显式 additions/deletions、
     * ACP 标准的 oldText/newText）以及 {@code type=content} 文本里内嵌的
     * 统一 diff（有些 Agent 把完整 diff 当作普通文本内容返回）；同一次更新求和。
     */
    private static LineStats contentDiffStats(JsonNode content) {
        if (content == null || !content.isArray() || content.isEmpty()) {
            return UNKNOWN_LINE_STATS;
        }
        int additions = 0;
        int deletions = 0;
        boolean found = false;
        for (JsonNode item : content) {
            if (item == null) {
                continue;
            }
            if (!"diff".equals(text(item, "type"))) {
                String body = itemText(item);
                if (!body.isBlank()) {
                    LineStats stats = unifiedDiffStats(body);
                    if (stats.known()) {
                        additions += stats.additions();
                        deletions += stats.deletions();
                        found = true;
                    }
                }
                continue;
            }
            JsonNode add = item.get("additions");
            JsonNode del = item.get("deletions");
            if (add != null && del != null && add.isNumber() && del.isNumber()
                    && add.asInt(-1) >= 0 && del.asInt(-1) >= 0) {
                additions += add.asInt();
                deletions += del.asInt();
                found = true;
                continue;
            }
            if (item.has("oldText") || item.has("newText")) {
                LineStats stats = lineDiffStats(nullableText(item, "oldText"),
                        nullableText(item, "newText"));
                additions += stats.additions();
                deletions += stats.deletions();
                found = true;
            } else if (item.has("old_text") || item.has("new_text")) {
                LineStats stats = lineDiffStats(nullableText(item, "old_text"),
                        nullableText(item, "new_text"));
                additions += stats.additions();
                deletions += stats.deletions();
                found = true;
            }
        }
        return found ? new LineStats(additions, deletions) : UNKNOWN_LINE_STATS;
    }

    /** 内容块条目的文本正文：优先 content.text（标准 content 块），回退 text。 */
    private static String itemText(JsonNode item) {
        String direct = text(item, "text");
        if (!direct.isBlank()) {
            return direct;
        }
        JsonNode body = item.get("content");
        if (body == null || body.isNull()) {
            return "";
        }
        if (body.isTextual()) {
            return body.asText("");
        }
        if (body.isObject()) {
            String nested = text(body, "text");
            return nested.isBlank() ? text(body, "content") : nested;
        }
        return "";
    }

    /**
     * 编辑工具 rawInput 里的旧 / 新文本估算增删行数。
     */
    private static LineStats rawInputStats(JsonNode rawInput) {
        if (rawInput == null || !rawInput.isObject()) {
            return UNKNOWN_LINE_STATS;
        }
        for (String[] keys : List.of(
                new String[] {"oldString", "newString"},
                new String[] {"old_string", "new_string"},
                new String[] {"oldText", "newText"},
                new String[] {"old_text", "new_text"},
                new String[] {"old_str", "new_str"})) {
            if (rawInput.has(keys[0]) && rawInput.has(keys[1])) {
                return lineDiffStats(nullableText(rawInput, keys[0]),
                        nullableText(rawInput, keys[1]));
            }
        }
        return UNKNOWN_LINE_STATS;
    }

    /**
     * 是否为写文件工具（用于从 {@code rawInput.content} 推断新增行数）。
     */
    private static boolean isWriteTool(String kind, String name) {
        String tool = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
        return "write".equals(kind) || "write".equals(tool) || "write_file".equals(tool)
                || "create_file".equals(tool);
    }

    /**
     * 统一 diff 的增删行数；跳过文件头与 hunk 头。无法识别为 diff 时返回未知。
     */
    private static LineStats unifiedDiffStats(String diff) {
        int additions = 0;
        int deletions = 0;
        boolean found = false;
        for (String line : diff.split("\\R", -1)) {
            if (line.startsWith("+++ ") || line.startsWith("--- ")
                    || line.startsWith("diff --git ") || line.startsWith("index ")
                    || line.startsWith("@@")) {
                continue;
            }
            if (line.startsWith("+")) {
                additions++;
                found = true;
            } else if (line.startsWith("-")) {
                deletions++;
                found = true;
            }
        }
        return found ? new LineStats(additions, deletions) : UNKNOWN_LINE_STATS;
    }

    /**
     * 旧 / 新文本的行级 diff 统计（公共前后缀裁剪 + LCS；超大片段退化为整段替换估算）。
     */
    private static LineStats lineDiffStats(String before, String after) {
        String oldText = before == null ? "" : before;
        String newText = after == null ? "" : after;
        if (oldText.equals(newText)) {
            return new LineStats(0, 0);
        }
        List<String> oldLines = linesOf(oldText);
        List<String> newLines = linesOf(newText);
        int oldStart = 0;
        int newStart = 0;
        while (oldStart < oldLines.size() && newStart < newLines.size()
                && oldLines.get(oldStart).equals(newLines.get(newStart))) {
            oldStart++;
            newStart++;
        }
        int oldEnd = oldLines.size();
        int newEnd = newLines.size();
        while (oldEnd > oldStart && newEnd > newStart
                && oldLines.get(oldEnd - 1).equals(newLines.get(newEnd - 1))) {
            oldEnd--;
            newEnd--;
        }
        int oldCount = oldEnd - oldStart;
        int newCount = newEnd - newStart;
        if (oldCount == 0) {
            return new LineStats(newCount, 0);
        }
        if (newCount == 0) {
            return new LineStats(0, oldCount);
        }
        if ((long) oldCount * newCount > 1_000_000L) {
            return new LineStats(newCount, oldCount);
        }
        int[][] dp = new int[oldCount + 1][newCount + 1];
        for (int i = oldCount - 1; i >= 0; i--) {
            for (int j = newCount - 1; j >= 0; j--) {
                if (oldLines.get(oldStart + i).equals(newLines.get(newStart + j))) {
                    dp[i][j] = dp[i + 1][j + 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }
        int common = dp[0][0];
        return new LineStats(newCount - common, oldCount - common);
    }

    /** 按行拆分；忽略结尾换行产生的空尾行，兼容 CRLF。 */
    private static List<String> linesOf(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        if (normalized.isEmpty()) {
            return List.of();
        }
        String[] parts = normalized.split("\n", -1);
        int length = parts.length;
        if (length > 0 && parts[length - 1].isEmpty()) {
            length--;
        }
        List<String> lines = new ArrayList<>(length);
        for (int index = 0; index < length; index++) {
            lines.add(parts[index]);
        }
        return lines;
    }

    /** 读取可为 null 的文本字段；非文本返回空串。 */
    private static String nullableText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || !value.isTextual() ? "" : value.asText("");
    }

    /** 一次工具更新的增删行统计；-1 表示未知。 */
    private record LineStats(int additions, int deletions) {
        boolean known() {
            return additions >= 0 && deletions >= 0;
        }
    }

    /**
     * 从原始输入里取任务描述（Agent 说明「正在做什么」），不取命令本身。
     *
     * @param rawInput 原始输入
     * @return 描述；没有时为空串
     */
    private static String inputDescription(JsonNode rawInput) {
        if (rawInput == null || !rawInput.isObject()) {
            return "";
        }
        for (String key : List.of("description", "intent", "summary")) {
            String value = text(rawInput, key).trim();
            if (!value.isBlank()) {
                return clip(value, 300);
            }
        }
        return "";
    }

    /**
     * 从原始输入里提取可展示的目标（路径 / 命令 / 查询）。
     *
     * @param rawInput 原始输入
     * @return 目标；没有合适字段时为空串
     */
    private static String inputTarget(JsonNode rawInput) {
        if (rawInput == null || rawInput.isNull()) {
            return "";
        }
        if (rawInput.isTextual()) {
            return clip(rawInput.asText(""), 300);
        }
        if (!rawInput.isObject()) {
            return "";
        }
        for (String key : List.of("command", "cmd", "path", "filePath", "file_path",
                "pattern", "query", "url", "description", "prompt")) {
            String value = text(rawInput, key);
            if (!value.isBlank()) {
                return clip(value, 300);
            }
        }
        return "";
    }

    /**
     * 原始输入摘要：常见字段优先，否则压缩 JSON。
     *
     * @param rawInput 原始输入
     * @return 摘要；没有输入时为空串
     */
    private static String summarizeInput(JsonNode rawInput) {
        if (rawInput == null || rawInput.isNull()) {
            return "";
        }
        if (rawInput.isTextual()) {
            return clip(rawInput.asText(""), 400);
        }
        for (String key : List.of("command", "cmd", "path", "filePath", "file_path",
                "pattern", "query", "url", "description", "prompt")) {
            String value = text(rawInput, key);
            if (!value.isBlank()) {
                return clip(value, 400);
            }
        }
        return isEmptyContainer(rawInput) ? "" : clip(rawInput.toString(), 400);
    }

    /**
     * 原始输出摘要：OpenCode 把结果放在 {@code metadata}，优先取 diff / output / exit。
     *
     * @param rawOutput 原始输出
     * @return 摘要；没有输出时为空串
     */
    private static String summarizeOutput(JsonNode rawOutput) {
        if (rawOutput == null || rawOutput.isNull()) {
            return "";
        }
        if (rawOutput.isTextual()) {
            return clip(rawOutput.asText(""), 2_000);
        }
        if (!rawOutput.isObject()) {
            return isEmptyContainer(rawOutput) ? "" : clip(rawOutput.toString(), 800);
        }
        JsonNode metadata = rawOutput.get("metadata");
        if (metadata != null && metadata.isObject()) {
            String diff = text(metadata, "diff");
            if (!diff.isBlank()) {
                return summarizeDiff(diff);
            }
            String output = text(metadata, "output");
            if (!output.isBlank()) {
                return clip(output, 2_000);
            }
            for (String key : List.of("stdout", "stderr", "text")) {
                String value = text(metadata, key);
                if (!value.isBlank()) {
                    return clip(value, 2_000);
                }
            }
        }
        for (String key : List.of("output", "stdout", "stderr", "text", "content", "result")) {
            String value = text(rawOutput, key);
            if (!value.isBlank()) {
                return clip(value, 2_000);
            }
        }
        if (rawOutput.hasNonNull("error")) {
            return clip(rawOutput.path("error").asText(""), 800);
        }
        return isEmptyContainer(rawOutput) ? "" : clip(rawOutput.toString(), 800);
    }

    /**
     * 空对象 / 空数组没有可展示内容；序列化成 {@code {}} / {@code []} 只会污染参数与详情。
     *
     * @param node JSON 节点
     * @return true 表示是空容器
     */
    private static boolean isEmptyContainer(JsonNode node) {
        return node != null && node.isContainerNode() && node.size() == 0;
    }

    /**
     * 统一 diff 压成 {@code path (+N/-M)}，避免把整段补丁倒进详情。
     *
     * @param diff 统一 diff
     * @return 摘要
     */
    private static String summarizeDiff(String diff) {
        String path = "";
        int additions = 0;
        int deletions = 0;
        for (String line : diff.split("\n", -1)) {
            if (line.startsWith("+++ ") || line.startsWith("--- ")) {
                if (path.isBlank()) {
                    path = stripDiffPrefix(line.substring(4).trim());
                }
                continue;
            }
            if (line.startsWith("+")) {
                additions++;
            } else if (line.startsWith("-")) {
                deletions++;
            }
        }
        if (path.isBlank()) {
            return clip(diff.replace('\n', ' '), 500);
        }
        return path + " (+" + additions + "/-" + deletions + ")";
    }

    /**
     * 去掉 diff 路径前缀 {@code a/}、{@code b/} 与时间戳。
     *
     * @param value 原始路径行
     * @return 路径
     */
    private static String stripDiffPrefix(String value) {
        String path = value.split("\t", 2)[0].trim();
        if (path.startsWith("a/") || path.startsWith("b/")) {
            path = path.substring(2);
        }
        return path;
    }

    /**
     * 内容块摘要：文本 / diff / 终端各自压成一行。
     *
     * @param content 内容数组
     * @return 摘要行；没有内容时为空列表
     */
    private static List<String> contentLines(JsonNode content) {
        if (content == null || !content.isArray() || content.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        for (JsonNode item : content) {
            if (lines.size() >= 6) {
                break;
            }
            String type = text(item, "type");
            String line = switch (type) {
                case "content" -> {
                    String value = text(item.path("content"), "text");
                    yield value.isBlank() ? text(item, "text") : value;
                }
                case "diff" -> {
                    String path = text(item, "path");
                    JsonNode additions = item.get("additions");
                    JsonNode deletions = item.get("deletions");
                    // ACP 的 diff 只保证 path；有统计字段时才展示 +N/-M
                    yield path.isBlank() || additions == null || deletions == null
                            ? path
                            : path + " (+" + additions.asInt(0) + "/-" + deletions.asInt(0) + ")";
                }
                case "terminal" -> {
                    String id = text(item, "terminalId");
                    yield id.isBlank() ? "" : "terminal: " + id;
                }
                default -> text(item, "text");
            };
            if (!line.isBlank()) {
                lines.add(clip(line, 300));
            }
        }
        return lines;
    }

    /**
     * 发事件。
     *
     * @param event 事件
     */
    private void emit(Event event) {
        Round round = workerRound.get();
        if (round != null && (event instanceof Event.Failed || event instanceof Event.HistoryLoaded
                || event instanceof Event.AuthRequired)) {
            finishRound(round, event);
            return;
        }
        synchronized (lock) {
            if (closed.get() || (round != null && (activeRound != round || round.cancelling))) return;
        }
        sink.accept(event);
    }

    /** 过滤旧连接以及取消后的通知；世代校验在状态锁内完成，事件回调在锁外执行。 */
    private void onUpdate(long epoch, AcpSessionUpdate update) {
        synchronized (lock) {
            if (closed.get() || epoch != clientEpoch
                    || (activeRound != null && activeRound.cancelling)) return;
            if (activeRound != null) {
                activeRound.sawUpdate = true;
            }
        }
        onUpdate(update);
    }

    /**
     * 启动失败时关闭半成品客户端，避免留下子进程。
     *
     * @param launched 已创建但未就绪的客户端
     */
    private static void closeQuietly(AcpClient launched) {
        try {
            launched.close();
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.PROCESS, "session_service_cleanup_failed");
        }
    }

    /**
     * 附件被 Agent 拒绝时换成可读摘要（保持原文进 detail，不吞诊断信息）。
     *
     * <p>这类 {@code -32602} 的措辞是 Agent 实现细节（例如 doubao 的
     * {@code File resource must be inside the session working directory.}），直接当标题显示对用户
     * 没有意义。UI 已按能力提前禁用附件，这里只是兜底：Agent 中途换了、或版本行为变了时不至于
     * 只看到一句 Invalid params。</p>
     *
     * @param error 协议错误
     * @return 摘要文案 key
     */
    private static String promptFailureKey(AcpRequestException error) {
        String message = error.getMessage() == null ? "" : error.getMessage();
        if (message.contains("File resource must be inside the session working directory")) {
            return I18nKeys.UI_FILE_DENIED_OUTSIDE;
        }
        if (message.contains("requires client fs/read_text_file support")) {
            return I18nKeys.UI_FILE_DENIED_CLIENT_READ;
        }
        if (message.contains("Unsupported prompt content: image")) {
            return I18nKeys.UI_IMAGE_UNSUPPORTED;
        }
        return I18nKeys.ACP_ERROR_PROMPT;
    }

    /**
     * 提取可展示给用户的原始错误信息：协议错误带 code，其它异常回退到 message / 类型名。
     *
     * @param error 异常，可为 null
     * @return 原始错误文本，无信息时为空串
     */
    private static String failureDetail(Throwable error) {
        if (error == null) {
            return "";
        }
        String message = error.getMessage();
        if (error instanceof AcpRequestException acp && acp.code() != -1) {
            return "code=" + acp.code() + (message == null || message.isBlank() ? "" : " " + message);
        }
        if (message != null && !message.isBlank()) {
            return message;
        }
        return error.getClass().getSimpleName();
    }

    /**
     * 启动阶段失败：携带给 UI 的文案 key。
     */
    private static class StartFailure extends Exception {

        /** 文案 key。 */
        private final String messageKey;

        /**
         * @param messageKey 文案 key
         * @param cause      原因
         */
        StartFailure(String messageKey, Throwable cause) {
            super(messageKey, cause);
            this.messageKey = messageKey;
        }
    }

    /**
     * Agent 要求登录（auth_required）的内部信号；{@link #ensureStarted} 遇 -32000 时抛出，
     * 与普通启动失败区分，调用方据此走认证分支并保留连接。
     */
    @SuppressWarnings("serial")
    private static final class AuthRequiredSignal extends StartFailure {

        /** Agent 声明的认证方式。 */
        private final List<AcpAuthMethod> methods;

        /** 原始错误说明。 */
        private final String detail;

        /**
         * @param methods 认证方式
         * @param detail  原始错误说明
         */
        AuthRequiredSignal(List<AcpAuthMethod> methods, String detail) {
            super(I18nKeys.ACP_ERROR_AUTH_REQUIRED, null);
            this.methods = methods == null ? List.of() : List.copyOf(methods);
            this.detail = detail == null ? "" : detail;
        }
    }
}
