package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.acp.protocol.AcpErrorCodes;
import com.fablecode.acp.protocol.AcpNotification;
import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.acp.protocol.AcpResponse;
import com.fablecode.agent.AgentProfile;
import com.fablecode.attachment.FileAttachment;
import com.fablecode.attachment.ImageAttachment;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * ACP 客户端：负责初始化、会话创建、提示词发送、权限请求、取消与关闭。
 *
 * <p>权限决策由 {@link AcpPermissionHandler} 提供；默认策略为拒绝。审批对话框在 M3 接入，
 * 本层不依赖 UI。</p>
 */
public final class AcpClient implements AutoCloseable {

    /** 客户端支持的 ACP 协议版本。 */
    public static final int PROTOCOL_VERSION = 1;

    /** 客户端程序化名称。 */
    private static final String CLIENT_NAME = "fablecode";

    /** 客户端展示名称。 */
    private static final String CLIENT_TITLE = "FableCode";

    /** 客户端版本。 */
    private static final String CLIENT_VERSION = "0.1.0";

    /** 权限请求方法名。 */
    private static final String METHOD_REQUEST_PERMISSION = "session/request_permission";

    /** 提问请求方法名（OpenCode 的 question 工具走表单 elicitation）。 */
    private static final String METHOD_ELICITATION_CREATE = "elicitation/create";

    /** 客户端代读文本文件（Agent 发起的 fs/read_text_file）。 */
    private static final String METHOD_FS_READ_TEXT_FILE = "fs/read_text_file";

    /** 子进程管理器；测试用连接时为 null。 */
    private final AcpProcessManager processManager;

    /** ACP 连接。 */
    private final AcpConnection connection;

    /** 会话更新监听器。 */
    private final Consumer<AcpSessionUpdate> updateListener;

    /** 权限决策处理器。 */
    private final AcpPermissionHandler permissionHandler;

    /** 权限决策线程：避免阻塞协议读线程。 */
    private final ExecutorService permissionExecutor;

    /** 提问决策线程：避免阻塞协议读线程。 */
    private final ExecutorService questionExecutor;

    /** 文件代读线程：磁盘 IO 不占用协议读线程，保证通知不被一次大文件读取卡住。 */
    private final ExecutorService fileExecutor;

    /** 会话 id → 会话工作目录；fs/read_text_file 用它做越界校验。 */
    private final ConcurrentHashMap<String, Path> sessionRoots = new ConcurrentHashMap<>();

    /** Agent 子进程启动目录；会话尚未登记时作为兜底根目录。 */
    private volatile Path workspaceRoot;

    /** 待处理权限请求：JSON-RPC id → 请求上下文。 */
    private final ConcurrentHashMap<JsonNode, PendingPermission> pendingPermissions =
            new ConcurrentHashMap<>();

    /** 待处理提问：JSON-RPC id → 请求上下文。 */
    private final ConcurrentHashMap<JsonNode, PendingElicitation> pendingElicitations =
            new ConcurrentHashMap<>();

    /** 提问决策处理器；默认全部自动取消。 */
    private final AcpQuestionHandler questionHandler;

    /** 关闭幂等标记。 */
    private final AtomicBoolean closed = new AtomicBoolean(false);

    /**
     * 创建客户端。
     *
     * @param processManager    子进程管理器；测试用连接时可为 null
     * @param connection        ACP 连接
     * @param updateListener    会话更新监听器
     * @param permissionHandler 权限决策处理器
     */
    AcpClient(AcpProcessManager processManager,
              AcpConnection connection,
              Consumer<AcpSessionUpdate> updateListener,
              AcpPermissionHandler permissionHandler) {
        this(processManager, connection, updateListener, permissionHandler, AcpQuestionHandler.cancelledAll());
    }

    /**
     * 创建客户端。
     *
     * @param processManager    子进程管理器；测试用连接时为 null
     * @param connection        ACP 连接
     * @param updateListener    会话更新监听器
     * @param permissionHandler 权限决策处理器
     * @param questionHandler   提问决策处理器；可为 {@code null} 表示自动取消
     */
    AcpClient(AcpProcessManager processManager,
              AcpConnection connection,
              Consumer<AcpSessionUpdate> updateListener,
              AcpPermissionHandler permissionHandler,
              AcpQuestionHandler questionHandler) {
        this.processManager = processManager;
        this.connection = Objects.requireNonNull(connection, "connection");
        this.updateListener = updateListener == null ? update -> {
        } : updateListener;
        this.permissionHandler = permissionHandler == null
                ? AcpPermissionHandler.denyAll()
                : permissionHandler;
        this.questionHandler = questionHandler == null
                ? AcpQuestionHandler.cancelledAll()
                : questionHandler;
        this.permissionExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fablecode-acp-permission");
            thread.setDaemon(true);
            return thread;
        });
        this.questionExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fablecode-acp-question");
            thread.setDaemon(true);
            return thread;
        });
        this.fileExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fablecode-acp-fs");
            thread.setDaemon(true);
            return thread;
        });
        connection.setNotificationHandler(this::onNotification);
        connection.setRequestHandler(this::onIncomingRequest);
    }

    /**
     * 启动 Agent 子进程并建立 ACP 连接（默认拒绝权限）。
     *
     * @param profile          Agent 启动定义
     * @param workingDirectory 子进程工作目录
     * @param updateListener   会话更新监听器
     * @return ACP 客户端
     * @throws IOException 子进程启动失败
     */
    public static AcpClient launch(AgentProfile profile, Path workingDirectory,
                                   Consumer<AcpSessionUpdate> updateListener) throws IOException {
        return launch(profile, workingDirectory, updateListener, AcpPermissionHandler.denyAll());
    }

    /**
     * 启动 Agent 子进程并建立 ACP 连接。
     *
     * @param profile           Agent 启动定义
     * @param workingDirectory  子进程工作目录
     * @param updateListener    会话更新监听器
     * @param permissionHandler 权限决策处理器
     * @return ACP 客户端
     * @throws IOException 子进程启动失败
     */
    public static AcpClient launch(AgentProfile profile, Path workingDirectory,
                                   Consumer<AcpSessionUpdate> updateListener,
                                   AcpPermissionHandler permissionHandler) throws IOException {
        return launch(profile, workingDirectory, updateListener, permissionHandler, AcpQuestionHandler.cancelledAll());
    }

    /**
     * 启动 Agent 子进程并建立 ACP 连接。
     *
     * @param profile           Agent 启动定义
     * @param workingDirectory  子进程工作目录
     * @param updateListener    会话更新监听器
     * @param permissionHandler 权限决策处理器
     * @param questionHandler   提问决策处理器
     * @return ACP 客户端
     * @throws IOException 子进程启动失败
     */
    public static AcpClient launch(AgentProfile profile, Path workingDirectory,
                                   Consumer<AcpSessionUpdate> updateListener,
                                   AcpPermissionHandler permissionHandler,
                                   AcpQuestionHandler questionHandler) throws IOException {
        return launch(profile, workingDirectory, updateListener, permissionHandler, questionHandler, null);
    }

    /**
     * 启动 Agent 子进程并建立 ACP 连接，同时接管 stderr。
     *
     * <p>stderr 消费者为 {@code null} 时仍按原行为只写 {@code agent-stderr} 日志；
     * 传入消费者后由调用方决定「记日志 + 上屏」，避免同一行被两处消费。</p>
     *
     * @param profile           Agent 启动定义
     * @param workingDirectory  子进程工作目录
     * @param updateListener    会话更新监听器
     * @param permissionHandler 权限决策处理器
     * @param stderrConsumer    stderr 每行消费者；可为 null
     * @return ACP 客户端
     * @throws IOException 子进程启动失败
     */
    public static AcpClient launch(AgentProfile profile, Path workingDirectory,
                                   Consumer<AcpSessionUpdate> updateListener,
                                   AcpPermissionHandler permissionHandler,
                                   Consumer<String> stderrConsumer) throws IOException {
        return launch(profile, workingDirectory, updateListener, permissionHandler,
                AcpQuestionHandler.cancelledAll(), stderrConsumer);
    }

    /**
     * 启动 Agent 子进程并建立 ACP 连接，同时接管 stderr。
     *
     * <p>stderr 消费者为 {@code null} 时仍按原行为只写 {@code agent-stderr} 日志；
     * 传入消费者后由调用方决定「记日志 + 上屏」，避免同一行被两处消费。</p>
     *
     * @param profile           Agent 启动定义
     * @param workingDirectory  子进程工作目录
     * @param updateListener    会话更新监听器
     * @param permissionHandler 权限决策处理器
     * @param questionHandler   提问决策处理器
     * @param stderrConsumer     stderr 每行消费者；可为 null
     * @return ACP 客户端
     * @throws IOException 子进程启动失败
     */
    public static AcpClient launch(AgentProfile profile, Path workingDirectory,
                                   Consumer<AcpSessionUpdate> updateListener,
                                   AcpPermissionHandler permissionHandler,
                                   AcpQuestionHandler questionHandler,
                                   Consumer<String> stderrConsumer) throws IOException {
        return launch(profile, workingDirectory, updateListener, permissionHandler, questionHandler,
                stderrConsumer, "");
    }

    /**
     * 启动 Agent 子进程并建立 ACP 连接，同时接管 stderr。
     *
     * <p>stderr 消费者为 {@code null} 时仍按原行为只写 {@code agent-stderr} 日志；
     * 传入消费者后由调用方决定「记日志 + 上屏」，避免同一行被两处消费。</p>
     *
     * @param profile           Agent 启动定义
     * @param workingDirectory  子进程工作目录
     * @param updateListener    会话更新监听器
     * @param permissionHandler 权限决策处理器
     * @param questionHandler   提问决策处理器
     * @param stderrConsumer     stderr 每行消费者；可为 null
     * @param commandRunner      命令行解释器路径；空串表示用平台默认（Windows 为 cmd.exe）
     * @return ACP 客户端
     * @throws IOException 子进程启动失败
     */
    public static AcpClient launch(AgentProfile profile, Path workingDirectory,
                                   Consumer<AcpSessionUpdate> updateListener,
                                   AcpPermissionHandler permissionHandler,
                                   AcpQuestionHandler questionHandler,
                                   Consumer<String> stderrConsumer,
                                   String commandRunner) throws IOException {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(workingDirectory, "workingDirectory");
        AcpLaunchSpec spec = new AcpLaunchSpec(
                profile.command(), profile.args(), workingDirectory, environmentFor(profile),
                commandRunner);
        AcpProcessManager processManager = AcpProcessManager.start(spec, stderrConsumer);
        AcpConnection connection = new AcpConnection(
                processManager.stdin(), processManager.stdout(), new ObjectMapper(), AcpTimeouts.REQUEST_MS);
        AcpClient client = new AcpClient(processManager, connection, updateListener, permissionHandler, questionHandler);
        client.workspaceRoot(workingDirectory);
        connection.start();
        return client;
    }

    /**
     * 组装 Agent 子进程环境变量：保留用户配置，并按 Agent 补上厂商必需的行为开关。
     *
     * <p>CodeBuddy 默认把交互工具延迟加载并包成 {@code DeferExecuteTool}，导致权限请求里的
     * {@code rawItem.name} 不是 {@code AskUserQuestion}；其 {@code handleResolveInterruption}
     * 只按该名字决定是否 {@code doneAsk(answers)}，答案会被静默丢弃。这里默认关闭 defer，
     * 让提问工具以本名直接调用。用户可在 profile.env 里显式设回其它值。</p>
     *
     * @param profile Agent 启动定义
     * @return 交给子进程的环境变量（不写入日志）
     */
    static Map<String, String> environmentFor(AgentProfile profile) {
        Map<String, String> env = new LinkedHashMap<>(
                profile.env() == null ? Map.of() : profile.env());
        String command = profile.command() == null ? "" : profile.command().toLowerCase(Locale.ROOT);
        if (command.contains("codebuddy")) {
            env.putIfAbsent("CODEBUDDY_DEFER_TOOL_LOADING", "false");
        }
        return Map.copyOf(env);
    }

    /**
     * 执行 ACP 初始化握手。
     *
     * @return 初始化结果
     */
    public AcpInitializeResult initialize() {
        Map<String, Object> clientCapabilities = clientCapabilities();

        Map<String, Object> clientInfo = new LinkedHashMap<>();
        clientInfo.put("name", CLIENT_NAME);
        clientInfo.put("title", CLIENT_TITLE);
        clientInfo.put("version", CLIENT_VERSION);

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("protocolVersion", PROTOCOL_VERSION);
        params.put("clientCapabilities", clientCapabilities);
        params.put("clientInfo", clientInfo);

        JsonNode result = awaitResult("initialize", params, AcpTimeouts.INITIALIZE_MS);
        int protocolVersion = result.path("protocolVersion").asInt();
        JsonNode agentInfoNode = result.path("agentInfo");
        AcpAgentInfo agentInfo = new AcpAgentInfo(
                agentInfoNode.path("name").asText(""),
                agentInfoNode.path("title").asText(""),
                agentInfoNode.path("version").asText(""));
        return new AcpInitializeResult(
                protocolVersion,
                result.get("agentCapabilities"),
                agentInfo,
                result.get("authMethods"),
                result);
    }

    /**
     * 客户端能力声明（{@code initialize} 的 {@code clientCapabilities}）。
     *
     * <p>
     * {@code fs.readTextFile} 已实现（见 {@link AcpFileReader}），因此显式声明为 true：
     * 只读、且仅限会话工作目录内，写文件与终端能力仍关闭。表单提问（OpenCode question 工具）
     * 需要声明 {@code elicitation.form}；ACP SDK 1.6.0 的 {@code ElicitationCapabilities.form}
     * 是 {@code ElicitationFormCapabilities} 对象，规范写明「Supplying {@code {}} explicitly
     * advertises form support」。传布尔 true 会被 zod 的 defaultOnError 吞成 undefined，
     * Agent 因此认为客户端不支持表单提问。
     * </p>
     *
     * @return 能力声明
     */
    static Map<String, Object> clientCapabilities() {
        Map<String, Object> capabilities = new LinkedHashMap<>();
        capabilities.put("fs", Map.of(
                "readTextFile", true,
                "writeTextFile", false));
        capabilities.put("terminal", false);
        Map<String, Object> elicitation = new LinkedHashMap<>();
        elicitation.put("form", Map.of());
        capabilities.put("elicitation", elicitation);
        // ACP 标准认证扩展：声明客户端能在交互式终端里执行 type=terminal 的登录方式。
        capabilities.put("auth", Map.of("terminal", true));
        return capabilities;
    }

    /**
     * 按 Agent 声明的认证方式完成登录（ACP {@code authenticate}）。
     *
     * <p>只用于非终端型方式；终端型方式由客户端在交互式终端启动登录命令，不得调用本方法。
     * 响应可能等待用户在浏览器 / 设备码流程里完成登录，超时见
     * {@link AcpTimeouts#AUTHENTICATE_MS}。</p>
     *
     * @param methodId Agent 声明的认证方式 id（原样回传，不翻译）
     */
    public void authenticate(String methodId) {
        Objects.requireNonNull(methodId, "methodId");
        if (methodId.isBlank()) {
            throw new IllegalArgumentException("methodId 不能为空");
        }
        awaitResult("authenticate", Map.of("methodId", methodId), AcpTimeouts.AUTHENTICATE_MS);
    }

    /**
     * 创建会话。
     *
     * @param cwd 会话工作目录，必须为绝对路径
     * @return 会话信息
     */
    public AcpSession newSession(Path cwd) {
        Objects.requireNonNull(cwd, "cwd");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("cwd", cwd.toAbsolutePath().normalize().toString());
        params.put("mcpServers", List.of());
        JsonNode result = awaitResult("session/new", params, AcpTimeouts.SESSION_NEW_MS);
        String sessionId = result.path("sessionId").asText("");
        if (sessionId.isBlank()) {
            throw new AcpRequestException(-1, "session/new returned no sessionId");
        }
        registerSessionRoot(sessionId, cwd);
        return new AcpSession(sessionId, result.get("configOptions"), result.get("modes"));
    }

    /**
     * 恢复已有会话：Agent 会在响应前通过 {@code session/update} 回放历史。
     *
     * @param sessionId 会话 ID
     * @param cwd       会话工作目录，必须与创建时一致
     * @return 会话信息（configOptions）
     * @throws AcpRequestException 会话不存在 / cwd 不一致 / Agent 不支持
     */
    public AcpSession loadSession(String sessionId, Path cwd) {
        Objects.requireNonNull(sessionId, "sessionId");
        Objects.requireNonNull(cwd, "cwd");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sessionId", sessionId);
        params.put("cwd", cwd.toAbsolutePath().normalize().toString());
        params.put("mcpServers", List.of());
        JsonNode result = awaitResult("session/load", params, AcpTimeouts.SESSION_LOAD_MS);
        registerSessionRoot(sessionId, cwd);
        return new AcpSession(sessionId, result.get("configOptions"), result.get("modes"));
    }

    /**
     * 登记会话工作目录（{@code session/new} / {@code session/load} 成功后调用）。
     *
     * @param sessionId 会话 id
     * @param cwd       工作目录
     */
    void registerSessionRoot(String sessionId, Path cwd) {
        if (sessionId != null && !sessionId.isBlank() && cwd != null) {
            sessionRoots.put(sessionId.trim(), cwd.toAbsolutePath().normalize());
        }
    }

    /**
     * 设置兜底工作目录：Agent 发来的 fs 请求缺少 sessionId 或会话尚未登记时使用。
     *
     * @param root 工作目录
     */
    void workspaceRoot(Path root) {
        workspaceRoot = root == null ? null : root.toAbsolutePath().normalize();
    }

    /** 设置会话配置项；返回 Agent 确认后的完整配置选项。 */
    public JsonNode setConfigOption(String sessionId, String configId, String value) {
        return awaitResult("session/set_config_option",
                Map.of("sessionId", sessionId, "configId", configId, "value", value),
                AcpTimeouts.SESSION_NEW_MS).get("configOptions");
    }

    /** 切换旧版 modes 声明中的模式；只在 Agent 未提供 configOptions 时使用。 */
    public void setMode(String sessionId, String modeId) {
        awaitResult("session/set_mode", Map.of("sessionId", sessionId, "modeId", modeId),
                AcpTimeouts.REQUEST_MS);
    }

    /**
     * 发送文本提示词并等待本轮完成。
     *
     * @param sessionId 会话 ID
     * @param text      用户文本
     * @return 停止原因
     */
    public AcpPromptResult prompt(String sessionId, String text) {
        return prompt(sessionId, text, List.of(), List.of());
    }

    /**
     * 发送文本 + 图片提示词并等待本轮完成（兼容旧调用）。
     *
     * @param sessionId 会话 ID
     * @param text      用户文本（可为空串）
     * @param images    图片附件
     * @return 停止原因
     */
    public AcpPromptResult prompt(String sessionId, String text, List<ImageAttachment> images) {
        return prompt(sessionId, text, images, List.of());
    }

    /**
     * 发送文本 + 图片 + 文件引用提示词并等待本轮完成。
     *
     * <p>ACP v1 的 {@code prompt} 是 ContentBlock 数组：文本块在前，图片块随后，
     * 文件以 {@code resource_link} 块附在最后。文件只传 URI 与元数据，不读内容、
     * 不 base64；{@code resource_link} 属于协议 baseline，不需要能力门控。
     * 图片仍要求 Agent 声明 {@code promptCapabilities.image}，由上层保证。</p>
     *
     * @param sessionId 会话 ID
     * @param text      用户文本（可为空串）
     * @param images    图片附件
     * @param files     文件引用
     * @return 停止原因
     */
    public AcpPromptResult prompt(String sessionId, String text, List<ImageAttachment> images,
                                  List<FileAttachment> files) {
        Objects.requireNonNull(sessionId, "sessionId");
        List<Object> blocks = new ArrayList<>();
        if (text != null && !text.isBlank()) {
            blocks.add(Map.of("type", "text", "text", text));
        }
        if (images != null) {
            for (ImageAttachment image : images) {
                if (image == null || !image.isAvailable()) {
                    continue;
                }
                Map<String, Object> block = new LinkedHashMap<>();
                block.put("type", "image");
                block.put("mimeType", image.mimeType());
                block.put("data", java.util.Base64.getEncoder().encodeToString(image.bytes()));
                blocks.add(block);
            }
        }
        if (files != null) {
            for (FileAttachment file : files) {
                if (file == null || file.path() == null) {
                    continue;
                }
                Map<String, Object> block = new LinkedHashMap<>();
                block.put("type", "resource_link");
                block.put("uri", file.uri());
                block.put("name", file.name());
                if (!file.mimeType().isBlank()) {
                    block.put("mimeType", file.mimeType());
                }
                if (file.size() > 0) {
                    block.put("size", file.size());
                }
                if (!file.displayPath().isBlank()) {
                    block.put("title", file.displayPath());
                }
                blocks.add(block);
            }
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sessionId", sessionId);
        params.put("prompt", blocks);
        JsonNode result = awaitResult("session/prompt", params, AcpTimeouts.NO_TIMEOUT);
        return new AcpPromptResult(result.path("stopReason").asText(""), result);
    }

    /**
     * 取消当前会话的进行中任务（通知），并把该会话待处理的权限请求回复为 cancelled。
     *
     * @param sessionId 会话 ID
     */
    public void cancel(String sessionId) {
        Objects.requireNonNull(sessionId, "sessionId");
        connection.notify("session/cancel", Map.of("sessionId", sessionId));
        for (Map.Entry<JsonNode, PendingPermission> entry : pendingPermissions.entrySet()) {
            PendingPermission pending = entry.getValue();
            if (sessionId.equals(pending.request().sessionId())
                    && pendingPermissions.remove(entry.getKey()) != null) {
                respondPermission(pending, AcpPermissionDecision.cancelled());
            }
        }
        for (Map.Entry<JsonNode, PendingElicitation> entry : pendingElicitations.entrySet()) {
            PendingElicitation pending = entry.getValue();
            if (sessionId.equals(pending.request().sessionId())
                    && pendingElicitations.remove(entry.getKey()) != null) {
                respondElicitation(pending, AcpQuestionAnswer.cancelled());
            }
        }
    }

    /**
     * 指定会话内仍在排队的提问数量。
     *
     * @param sessionId 会话 ID
     * @return 数量
     */
    public int pendingQuestionCount(String sessionId) {
        int count = 0;
        for (PendingElicitation pending : pendingElicitations.values()) {
            if (sessionId.equals(pending.request().sessionId())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 指定会话内仍在排队的权限请求数（含正在决策的那一条）。
     *
     * @param sessionId 会话 ID
     * @return 数量
     */
    public int pendingPermissionCount(String sessionId) {
        int count = 0;
        for (PendingPermission pending : pendingPermissions.values()) {
            if (pending.request().sessionId().equals(sessionId)) {
                count++;
            }
        }
        return count;
    }

    /** 强制中止挂起请求并终止进程，不等待管道写入或进程退出。后续仍需 close 回收资源。 */
    public void abort() {
        connection.close();
        if (processManager != null) {
            processManager.terminateNow();
        }
    }

    /**
     * 关闭连接与子进程；待处理权限请求统一回复 cancelled。
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        for (Map.Entry<JsonNode, PendingPermission> entry : pendingPermissions.entrySet()) {
            PendingPermission pending = entry.getValue();
            if (pendingPermissions.remove(entry.getKey()) != null) {
                respondPermission(pending, AcpPermissionDecision.cancelled());
            }
        }
        for (Map.Entry<JsonNode, PendingElicitation> entry : pendingElicitations.entrySet()) {
            PendingElicitation pending = entry.getValue();
            if (pendingElicitations.remove(entry.getKey()) != null) {
                respondElicitation(pending, AcpQuestionAnswer.cancelled());
            }
        }
        permissionExecutor.shutdownNow();
        questionExecutor.shutdownNow();
        fileExecutor.shutdownNow();
        try {
            connection.close();
        } finally {
            if (processManager != null) {
                processManager.close();
            }
        }
    }

    /**
     * 处理 Agent 发起的请求。
     *
     * @param request    请求
     * @param connection 当前连接
     */
    private void onIncomingRequest(AcpIncomingRequest request, AcpConnection connection) {
        if (METHOD_REQUEST_PERMISSION.equals(request.method())) {
            handlePermission(request, connection);
            return;
        }
        if (METHOD_ELICITATION_CREATE.equals(request.method())) {
            handleElicitation(request, connection);
            return;
        }
        if (METHOD_FS_READ_TEXT_FILE.equals(request.method())) {
            handleReadTextFile(request, connection);
            return;
        }
        connection.respondError(request.id(), AcpErrorCodes.METHOD_NOT_FOUND, "Method not supported");
    }

    /**
     * 处理 Agent 发来的 {@code fs/read_text_file}：只读、限会话工作目录、限大小。
     *
     * <p>路径由 {@link AcpFileReader} 校验；实际磁盘读取放到专用线程，避免一次大文件读取
     * 卡住协议读线程、拖慢同连接上的流式通知。</p>
     *
     * @param request    请求
     * @param connection 当前连接，用于回传内容或错误
     */
    private void handleReadTextFile(AcpIncomingRequest request, AcpConnection connection) {
        JsonNode params = request.params();
        String path = params == null ? null : params.path("path").asText(null);
        String sessionId = params == null ? null : params.path("sessionId").asText(null);
        Integer line = intParam(params, "line");
        Integer limit = intParam(params, "limit");
        Path root = sessionId == null || sessionId.isBlank()
                ? workspaceRoot : sessionRoots.getOrDefault(sessionId, workspaceRoot);
        AppLog.info(LogChannel.ACP, "fs_read_text_file sessionId={0} line={1} limit={2}",
                sessionId, line, limit);
        fileExecutor.execute(() -> {
            try {
                String content = AcpFileReader.read(root, path, line, limit);
                connection.respondResult(request.id(), Map.of("content", content));
            } catch (AcpFileAccessException e) {
                AppLog.warn(LogChannel.ACP, "fs_read_text_file_rejected sessionId={0} reason={1}",
                        sessionId, e.getMessage());
                connection.respondError(request.id(), e.code(), e.getMessage());
            } catch (RuntimeException e) {
                AppLog.warn(LogChannel.ACP, "fs_read_text_file_failed sessionId={0} error={1}",
                        sessionId, e.toString());
                connection.respondError(request.id(), AcpErrorCodes.INTERNAL_ERROR,
                        "Failed to read file");
            }
        });
    }

    /**
     * 读取可选整数参数；缺失或非整数时返回 {@code null}。
     *
     * @param params 参数
     * @param name   字段名
     * @return 整数值
     */
    private static Integer intParam(JsonNode params, String name) {
        if (params == null || !params.hasNonNull(name)) {
            return null;
        }
        JsonNode node = params.get(name);
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            return null;
        }
        return node.asInt();
    }

    /**
     * 处理 Agent 发来的权限请求，并等待决策后回传。
     *
     * @param request    请求
     * @param connection 当前连接，用于回传结果或错误
     */
    private void handlePermission(AcpIncomingRequest request, AcpConnection connection) {
        AcpPermissionRequest permissionRequest;
        try {
            permissionRequest = parsePermissionRequest(request.params());
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, "permission_request_invalid id={0}", request.id());
            connection.respondError(request.id(), AcpErrorCodes.INVALID_PARAMS, "Invalid permission request");
            return;
        }
        PendingPermission pending = new PendingPermission(request, permissionRequest);
        pendingPermissions.put(request.id(), pending);
        AppLog.info(LogChannel.ACP,
                "permission_request sessionId={0} toolCallId={1} options={2}",
                permissionRequest.sessionId(), permissionRequest.toolCallId(), permissionRequest.options().size());
        permissionExecutor.execute(() -> resolvePermission(pending));
    }

    /**
     * 处理 Agent 发来的提问（表单 elicitation）。
     *
     * <p>参数校验失败时回传 {@code INVALID_PARAMS}；校验通过后进入提问决策线程，
     * 等待 UI 通过 {@link AcpQuestionHandler} 作答，再回传 {@code action} 结果。</p>
     *
     * @param request    请求
     * @param connection 当前连接，用于回传结果或错误
     */
    private void handleElicitation(AcpIncomingRequest request, AcpConnection connection) {
        JsonNode params = request.params();
        if (params == null || !params.isObject()) {
            connection.respondError(request.id(), AcpErrorCodes.INVALID_PARAMS, "Invalid elicitation request");
            return;
        }
        String sessionId = params.path("sessionId").asText("");
        if (sessionId.isBlank()) {
            connection.respondError(request.id(), AcpErrorCodes.INVALID_PARAMS, "Invalid elicitation request");
            return;
        }
        PendingElicitation pending = new PendingElicitation(
                request,
                new AcpElicitationRequest(
                        sessionId,
                        params.path("elicitationId").asText(""),
                        params.path("toolCallId") == null ? "" : params.path("toolCallId").asText(""),
                        params.path("message").asText(""),
                        params.get("requestedSchema"),
                        params));
        pendingElicitations.put(request.id(), pending);
        AppLog.info(LogChannel.ACP, "elicitation_create sessionId={0} elicitationId={1} toolCallId={2}",
                sessionId, pending.request().elicitationId(), pending.request().toolCallId());
        questionExecutor.execute(() -> resolveElicitation(pending));
    }

    /**
     * 在提问决策线程上执行决策并回传。
     *
     * @param pending 待处理提问
     */
    private void resolveElicitation(PendingElicitation pending) {
        AcpElicitationRequest request = pending.request();
        AcpQuestionAnswer answer;
        try {
            answer = questionHandler.decide(request);
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.ACP, "question_handler_failed sessionId={0} elicitationId={1}",
                    e, request.sessionId(), request.elicitationId());
            answer = AcpQuestionAnswer.cancelled();
        }
        if (pendingElicitations.remove(pending.incoming().id()) == null) {
            return;
        }
        respondElicitation(pending, answer);
    }

    /**
     * 回传提问回答。
     *
     * @param pending 待处理提问
     * @param answer  决策结果；取消时为 {@code accepted=false}
     */
    private void respondElicitation(PendingElicitation pending, AcpQuestionAnswer answer) {
        if (answer == null || !answer.isAccepted()) {
            // 取消 / 拒绝时 Agent 据此取消提问，避免等待。
            Map<String, Object> outcome = new java.util.LinkedHashMap<>();
            outcome.put("action", "decline");
            connection.respondResult(pending.incoming().id(), outcome);
            AppLog.info(LogChannel.ACP,
                    "question_answer sessionId={0} elicitationId={1} accepted={2}",
                    pending.request().sessionId(), pending.request().elicitationId(),
                    answer != null && answer.isAccepted());
            return;
        }
        Map<String, Object> content = new java.util.LinkedHashMap<>();
        content.putAll(answer.content() == null ? java.util.Map.<String, Object>of() : answer.content());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("action", "accept");
        result.put("content", content);
        connection.respondResult(pending.incoming().id(), result);
        AppLog.info(LogChannel.ACP,
                "question_answer sessionId={0} elicitationId={1} accepted={2}",
                pending.request().sessionId(), pending.request().elicitationId(), true);
    }

    /**
     * 在权限线程上执行决策并回传。
     *
     * @param pending 待处理请求
     */
    private void resolvePermission(PendingPermission pending) {
        AcpPermissionDecision decision;
        try {
            decision = permissionHandler.decide(pending.request());
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.ACP, "permission_handler_failed sessionId={0} toolCallId={1}",
                    e, pending.request().sessionId(), pending.request().toolCallId());
            decision = AcpPermissionDecision.cancelled();
        }
        if (decision == null) {
            decision = AcpPermissionDecision.cancelled();
        }
        if (pendingPermissions.remove(pending.incoming().id()) == null) {
            return;
        }
        // CodeBuddy AskUserQuestion：必须先发 resolveInterruption（带 answers），再回权限。
        // CodeBuddy 在 resolveInterruption 里完成 doneAsk + approval；若先回 permission，
        // 它会立刻清空 interruption，随后到达的 answers 就会因「No active interruption」被丢弃。
        AcpPermissionDecision.CodeBuddyFollowUp followUp = decision.followUp();
        if (followUp != null && !followUp.toolCallId().isBlank()) {
            try {
                resolveInterruption(pending.request().sessionId(), followUp.toolCallId(),
                        followUp.decision(), followUp.answers());
            } catch (RuntimeException e) {
                AppLog.error(LogChannel.ACP,
                        "codebuddy_resolve_interruption_failed sessionId={0} toolCallId={1}",
                        e, pending.request().sessionId(), followUp.toolCallId());
            }
        }
        respondPermission(pending, decision);
    }

    /**
     * 回传权限决策。
     *
     * @param pending  待处理请求
     * @param decision 决策
     */
    private void respondPermission(PendingPermission pending, AcpPermissionDecision decision) {
        Map<String, Object> outcome = decision.isCancelled()
                ? Map.of("outcome", "cancelled")
                : Map.of("outcome", "selected", "optionId", decision.optionId());
        connection.respondResult(pending.incoming().id(), Map.of("outcome", outcome));
        AppLog.info(LogChannel.ACP,
                "permission_decision sessionId={0} toolCallId={1} optionId={2}",
                pending.request().sessionId(), pending.request().toolCallId(),
                decision.isCancelled() ? "cancelled" : decision.optionId());
    }

    /**
     * 解析权限请求参数。
     *
     * @param params 原始参数
     * @return 权限请求
     */
    private static AcpPermissionRequest parsePermissionRequest(JsonNode params) {
        if (params == null || !params.isObject()) {
            throw new IllegalArgumentException("permission params missing");
        }
        String sessionId = params.path("sessionId").asText("");
        if (sessionId.isBlank()) {
            throw new IllegalArgumentException("permission sessionId missing");
        }
        List<AcpPermissionOption> options = new ArrayList<>();
        JsonNode optionsNode = params.get("options");
        if (optionsNode != null && optionsNode.isArray()) {
            for (JsonNode node : optionsNode) {
                String optionId = node.path("optionId").asText("");
                if (optionId.isBlank()) {
                    continue;
                }
                options.add(new AcpPermissionOption(
                        optionId,
                        node.path("name").asText(""),
                        node.path("kind").asText("")));
            }
        }
        return new AcpPermissionRequest(sessionId, params.get("toolCall"), options, params);
    }

    /**
     * 回传 CodeBuddy {@code AskUserQuestion} 的答案（厂商扩展方法）。
     *
     * <p>该工具的提问走 {@code session/request_permission}，但答案**不能**靠 permission 的
     * optionId 回传（只认 allow / reject / allowAll，其余按 deny 处理）。必须另发本扩展方法，
     * 并把 permission 先回 {@code allow} 解阻塞。无 {@code answers} 时 {@code decision} 才生效。</p>
     *
     * @param sessionId  会话 id
     * @param toolCallId 工具调用 id（来自 interruptionRequest / permission 的 toolCall）
     * @param decision   {@code allow} / {@code deny} / {@code allowAll}
     * @param answers    问题原文 → 答案（单选文案 / 多选文案数组）；取消时传 null
     */
    public void resolveInterruption(String sessionId, String toolCallId, String decision,
        Map<String, Object> answers) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("sessionId", sessionId);
        params.put("toolCallId", toolCallId);
        params.put("decision", decision);
        if (answers != null) {
            params.put("answers", answers);
        }
        awaitResult("_codebuddy.ai/resolveInterruption", params, AcpTimeouts.REQUEST_MS);
    }

    /**
     * 发送请求并等待结果。
     *
     * @param method    方法名
     * @param params    参数
     * @param timeoutMs 超时
     * @return 成功结果
     */
    private JsonNode awaitResult(String method, Object params, long timeoutMs) {
        AcpResponse response;
        try {
            response = connection.request(method, params, timeoutMs).join();
        } catch (CompletionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof TimeoutException) {
                throw new AcpRequestException(-1, method + " timed out after " + timeoutMs + " ms");
            }
            // 连接层已经带协议错误码（例如无 id 的 Parse error）时原样上传，
            // 让上层能按 code 判断是重试还是直接失败。
            if (cause instanceof AcpRequestException protocol) {
                throw new AcpRequestException(protocol.code(),
                        method + " failed: " + protocol.getMessage(), protocol, protocol.data());
            }
            throw new AcpRequestException(method + " failed: " + cause.getMessage(), cause);
        }
        if (response.error() != null) {
            throw new AcpRequestException(response.error().code(), response.error().message(),
                    response.error().data());
        }
        JsonNode result = response.result();
        if (result == null || result.isNull()) {
            throw new AcpRequestException(-1, method + " returned no result");
        }
        return result;
    }

    /**
     * 分发通知；首期只处理 {@code session/update}。
     *
     * @param notification 通知
     */
    private void onNotification(AcpNotification notification) {
        if (!"session/update".equals(notification.method())) {
            AppLog.info(LogChannel.ACP, "notification_ignored method={0}", notification.method());
            return;
        }
        JsonNode params = notification.params();
        if (params == null) {
            AppLog.warn(LogChannel.ACP, "session_update_missing_params");
            return;
        }
        JsonNode update = params.get("update");
        String kind = update == null ? "" : update.path("sessionUpdate").asText("");
        updateListener.accept(new AcpSessionUpdate(
                params.path("sessionId").asText(""), kind, update));
    }

    /**
     * 待处理权限请求。
     *
     * @param incoming 原始 JSON-RPC 请求
     * @param request  解析后的权限请求
     */
    private record PendingPermission(AcpIncomingRequest incoming, AcpPermissionRequest request) {
    }

    /**
     * 待处理提问。
     *
     * @param incoming 原始 JSON-RPC 请求
     * @param request  解析后的提问请求
     */
    private record PendingElicitation(AcpIncomingRequest incoming, AcpElicitationRequest request) {
    }
}
