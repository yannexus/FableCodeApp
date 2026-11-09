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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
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
 * 权限决策本轮仍用 {@link AcpPermissionHandler#denyAll()}（安全默认），行内审批往返是阶段 B 第 2 项。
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
     * 创建 ACP 客户端的钩子：生产走 {@link AcpClient#launch}，测试可注入带内存连接的客户端。
     */
    @FunctionalInterface
    public interface ClientFactory {

        /**
         * 创建客户端。
         *
         * @param profile Agent 启动定义
         * @param cwd     工作目录
         * @param updates 会话更新监听器
         * @return 客户端
         * @throws IOException 子进程启动失败
         */
        AcpClient create(AgentProfile profile, Path cwd, Consumer<AcpSessionUpdate> updates)
                throws IOException;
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

    /** 关闭幂等标记。 */
    private final AtomicBoolean closed = new AtomicBoolean(false);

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
                Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize(),
                AcpClient::launch, true);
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
     * 关闭服务：停止 worker、关闭连接与子进程。
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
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
            AgentProfile agent = config.selectAgent().orElse(null);
            if (agent == null) {
                throw new StartFailure(I18nKeys.UI_ERROR_NO_AGENT, null);
            }
            if (checkCommand && PlatformCommandResolver.findExecutable(agent.command()).isEmpty()) {
                throw new StartFailure(I18nKeys.UI_ERROR_START, null);
            }

            AcpClient launched;
            try {
                launched = clientFactory.create(agent, cwd, this::onUpdate);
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
