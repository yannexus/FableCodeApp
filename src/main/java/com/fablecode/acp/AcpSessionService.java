package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AcpConfigRepository;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.runtime.AppPaths;
import com.fablecode.runtime.PlatformCommandResolver;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

        /** Agent 声明的可用模型；空列表表示能力未就绪（UI 隐藏芯片）。 */
        record Models(List<String> models, String current) implements Event {
        }

        /** 流式文本片段。 */
        record TextChunk(String text) implements Event {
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

        /** 本轮正常结束。 */
        record Completed(String stopReason) implements Event {
        }

        /** 本轮被用户取消。 */
        record Cancelled() implements Event {
        }

        /** 启动或请求失败；标题文案 key。 */
        record Failed(String messageKey) implements Event {
        }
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
     * 创建 ACP 客户端的钩子：生产走 {@link AcpClient#launch}，测试可注入带内存连接的客户端。
     */
    @FunctionalInterface
    public interface ClientFactory {

        /**
         * 创建客户端。
         *
         * @param profile    Agent 启动定义
         * @param cwd        工作目录
         * @param updates    会话更新监听器
         * @param permissions 权限决策处理器
         * @return 客户端
         * @throws IOException 子进程启动失败
         */
        AcpClient create(AgentProfile profile, Path cwd, Consumer<AcpSessionUpdate> updates,
                         AcpPermissionHandler permissions) throws IOException;
    }

    /** 事件出口；可能在 worker 或协议读线程上被调用，由调用方切回 UI 线程。 */
    private final Consumer<Event> sink;

    /** 配置来源；测试可注入。 */
    private final Supplier<AcpConfig> configSupplier;

    /** 会话工作目录（ACP 要求绝对路径）。 */
    private final Path cwd;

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

    /** 本轮是否已取消：取消后不再发 Completed，避免终态重复。 */
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    /** 用户选定的 Agent id；空串表示使用配置里的默认 Agent。 */
    private volatile String preferredAgentId = "";

    /** 关闭幂等标记。 */
    private final AtomicBoolean closed = new AtomicBoolean(false);

    /** 应用内权限请求 ID 序号。 */
    private final AtomicLong permissionSeq = new AtomicLong();

    /** 待应答的权限请求：应用内 ID → 等待者。 */
    private final ConcurrentHashMap<String, CompletableFuture<AcpPermissionDecision>>
            permissionWaiters = new ConcurrentHashMap<>();

    /** 是否校验 Agent 命令可执行；注入客户端工厂（测试）时跳过。 */
    private final boolean checkCommand;

    /**
     * 生产构造：配置从 {@code <appRoot>/acp/acp.json}（缺失回退内置）加载，
     * 工作目录取进程当前目录。
     *
     * @param sink 事件出口
     */
    public AcpSessionService(Consumer<Event> sink) {
        this(sink,
                () -> new AcpConfigRepository(new ObjectMapper()).loadFromAppRoot(AppPaths.appRoot()),
                AppPaths.projectRoot(), AcpClient::launch, true);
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
        this(sink, configSupplier, cwd, clientFactory, false);
    }

    /**
     * 完整构造。
     *
     * @param sink           事件出口
     * @param configSupplier 配置来源
     * @param cwd            工作目录
     * @param clientFactory  客户端工厂
     * @param checkCommand   是否校验命令可执行
     */
    private AcpSessionService(Consumer<Event> sink, Supplier<AcpConfig> configSupplier, Path cwd,
                              ClientFactory clientFactory, boolean checkCommand) {
        this.sink = Objects.requireNonNull(sink, "sink");
        this.configSupplier = Objects.requireNonNull(configSupplier, "configSupplier");
        this.cwd = Objects.requireNonNull(cwd, "cwd");
        this.clientFactory = Objects.requireNonNull(clientFactory, "clientFactory");
        this.checkCommand = checkCommand;
    }

    /**
     * 发送一条用户提示词。
     *
     * <p>
     * 每次调用都会重置取消标记；启动、握手、建会话、提示词都在 worker 上串行完成。
     * 终态一定是 {@link Event.Completed} / {@link Event.Cancelled} / {@link Event.Failed} 之一。
     * </p>
     *
     * @param text 用户文本
     */
    public void send(String text) {
        if (text == null || text.isBlank() || closed.get()) {
            return;
        }
        cancelled.set(false);
        worker.execute(() -> runPrompt(text));
    }

    /**
     * 取消当前轮次：发 {@code session/cancel} 通知并立刻给出终态事件。
     *
     * <p>
     * {@code prompt()} 仍会等到 Agent 回响应才返回；这里不发 Completed，避免 UI 收到两个终态。
     * </p>
     */
    public void cancel() {
        AcpClient current;
        String id;
        synchronized (lock) {
            current = client;
            id = sessionId;
        }
        // 先唤醒权限线程，再让协议层把待处理请求统一回 cancelled
        cancelPendingPermissions();
        if (current == null || id == null) {
            return;
        }
        cancelled.set(true);
        AppLog.info(LogChannel.ACP, "session_service_cancel sessionId={0}", id);
        try {
            current.cancel(id);
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, "session_service_cancel_failed sessionId={0}", id);
        }
        emit(new Event.Cancelled());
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
        synchronized (lock) {
            if (next.equals(preferredAgentId)) {
                return true;
            }
            preferredAgentId = next;
            if (client != null) {
                client.close();
                client = null;
                sessionId = null;
                AppLog.info(LogChannel.ACP, "session_service_agent_switch agentId={0}", next);
            }
            return true;
        }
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
     * 关闭服务：停止 worker、关闭连接与子进程。
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        cancelPendingPermissions();
        worker.shutdownNow();
        AcpClient current;
        synchronized (lock) {
            current = client;
            client = null;
            sessionId = null;
        }
        if (current != null) {
            current.close();
        }
    }

    /**
     * 在 worker 上跑完一轮提示词。
     *
     * @param text 用户文本
     */
    private void runPrompt(String text) {
        long startedAt = System.currentTimeMillis();
        try {
            ensureStarted();
            AppLog.info(LogChannel.ACP, "session_service_prompt_start sessionId={0}", sessionId);
            AcpPromptResult result = client.prompt(sessionId, text);
            long elapsed = System.currentTimeMillis() - startedAt;
            AppLog.info(LogChannel.ACP,
                    "session_service_prompt_end sessionId={0} stopReason={1} elapsedMs={2}",
                    sessionId, result.stopReason(), elapsed);
            if (!cancelled.get()) {
                emit(new Event.Completed(result.stopReason()));
            }
        } catch (StartFailure e) {
            // 启动失败是可预期的业务降级（无 Agent / 命令不存在），记 WARN 不打整条异常栈
            AppLog.warn(LogChannel.ACP, "session_service_start_failed key={0} reason={1}",
                    e.messageKey, String.valueOf(e.getCause()));
            emit(new Event.Failed(e.messageKey));
        } catch (AcpRequestException e) {
            AppLog.error(LogChannel.ACP, "session_service_prompt_failed sessionId={0}", e,
                    sessionId);
            // 取消后 Agent 可能回错误响应；此时终态已经由 cancel() 给出，不再补一个 Failed
            if (!cancelled.get()) {
                emit(new Event.Failed(I18nKeys.ACP_ERROR_PROMPT));
            }
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.ACP, "session_service_unexpected", e);
            if (!cancelled.get()) {
                emit(new Event.Failed(I18nKeys.UI_ERROR_PROMPT));
            }
        }
    }

    /**
     * 懒启动：加载配置 → 起 Agent → initialize → session/new。
     *
     * @throws StartFailure 任一阶段失败（带对应文案 key）
     */
    private void ensureStarted() throws StartFailure {
        synchronized (lock) {
            if (client != null) {
                return;
            }
            AcpConfig config;
            try {
                config = configSupplier.get();
            } catch (RuntimeException e) {
                throw new StartFailure(I18nKeys.UI_ERROR_START, e);
            }
            AgentProfile agent = config.findAgent(preferredAgentId)
                    .filter(AgentProfile::isEnabled)
                    .or(() -> config.selectAgent())
                    .orElse(null);
            if (agent == null) {
                throw new StartFailure(I18nKeys.UI_ERROR_NO_AGENT, null);
            }
            if (checkCommand && PlatformCommandResolver.findExecutable(agent.command()).isEmpty()) {
                throw new StartFailure(I18nKeys.UI_ERROR_START, null);
            }

            AcpClient launched;
            try {
                launched = clientFactory.create(agent, cwd, this::onUpdate, this::awaitPermission);
            } catch (IOException e) {
                throw new StartFailure(I18nKeys.ACP_ERROR_PROCESS_START, e);
            }

            try {
                AppLog.info(LogChannel.ACP, "session_service_initialize_start agent={0}", agent.id());
                launched.initialize();
            } catch (AcpRequestException e) {
                closeQuietly(launched);
                throw new StartFailure(I18nKeys.ACP_ERROR_INITIALIZE, e);
            }
            AcpSession acpSession;
            try {
                AppLog.info(LogChannel.ACP, "session_service_session_new_start cwd={0}", cwd);
                acpSession = launched.newSession(cwd);
                sessionId = acpSession.sessionId();
            } catch (AcpRequestException e) {
                closeQuietly(launched);
                throw new StartFailure(I18nKeys.ACP_ERROR_SESSION_CREATE, e);
            }
            client = launched;
            AppLog.info(LogChannel.ACP, "session_service_ready sessionId={0}", sessionId);
            emit(new Event.Started(agent.displayName()));
            ModelOptions options = parseModelOptions(acpSession.configOptions());
            emit(new Event.Models(options.models(), options.current()));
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

    /** 模型选项解析结果。 */
    record ModelOptions(List<String> models, String current) {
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
        if ("agent_message_chunk".equals(update.kind())) {
            String text = update.update().path("content").path("text").asText("");
            if (!text.isEmpty()) {
                emit(new Event.TextChunk(text));
            }
            return;
        }
        // 工具调用更新留到阶段 B 的权限往返接线；这里只记日志，不丢事件。
        if (update.kind().contains("tool_call")) {
            AppLog.info(LogChannel.ACP, "session_service_tool_update kind={0}", update.kind());
        }
    }

    /**
     * 发事件。
     *
     * @param event 事件
     */
    private void emit(Event event) {
        sink.accept(event);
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
     * 启动阶段失败：携带给 UI 的文案 key。
     */
    private static final class StartFailure extends Exception {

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
}
