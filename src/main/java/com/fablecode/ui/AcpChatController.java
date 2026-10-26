package com.fablecode.ui;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.acp.AcpClient;
import com.fablecode.acp.AcpInitializeResult;
import com.fablecode.acp.AcpPermissionDecision;
import com.fablecode.acp.AcpPermissionHandler;
import com.fablecode.acp.AcpPermissionRequest;
import com.fablecode.acp.AcpPromptResult;
import com.fablecode.acp.AcpSession;
import com.fablecode.acp.AcpSessionUpdate;
import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AcpConfigException;
import com.fablecode.agent.AcpConfigRepository;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.runtime.AppPaths;
import com.fablecode.runtime.PlatformCommandResolver;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * UI 与 ACP 服务层之间的会话控制器。
 *
 * <p>所有 ACP 操作在单线程执行器上串行执行；ACP 读线程与执行器都可能回调
 * {@link Listener}，实现方必须自行切回 Swing EDT。</p>
 *
 * <p>权限审批对话框属于 M3，本类当前采用安全默认策略：拒绝所有工具权限并通知 UI。</p>
 */
public final class AcpChatController implements AutoCloseable {

    /** 会话更新监听器。 */
    private final Listener listener;

    /** ACP 操作执行器。 */
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "fablecode-ui-acp");
        thread.setDaemon(true);
        return thread;
    });

    /** 是否有提示词正在运行。 */
    private final AtomicBoolean busy = new AtomicBoolean(false);

    /** 关闭幂等标记。 */
    private final AtomicBoolean closed = new AtomicBoolean(false);

    /** 当前 ACP 客户端。 */
    private volatile AcpClient client;

    /** 当前会话。 */
    private volatile AcpSession session;

    /** 当前工作区。 */
    private volatile Path workspace;

    /**
     * 创建控制器。
     *
     * @param listener 更新监听器
     */
    public AcpChatController(Listener listener) {
        this.listener = Objects.requireNonNull(listener, "listener");
    }

    /**
     * 打开工作区并建立新的 ACP 会话。
     *
     * @param directory 工作目录
     */
    public void openWorkspace(Path directory) {
        Objects.requireNonNull(directory, "directory");
        if (closed.get()) {
            return;
        }
        if (busy.get()) {
            listener.onNotice(I18nKeys.UI_ERROR_WORKSPACE_BUSY);
            return;
        }
        workspace = directory;
        executor.execute(() -> openWorkspaceInternal(directory));
    }

    /**
     * 发送一条用户消息。
     *
     * @param text 文本
     * @return 已接受并开始发送时为 {@code true}；无会话、忙或空文本时为 {@code false}
     */
    public boolean send(String text) {
        if (closed.get() || text == null || text.isBlank()) {
            return false;
        }
        AcpSession currentSession = session;
        AcpClient currentClient = client;
        if (currentSession == null || currentClient == null) {
            listener.onNotice(I18nKeys.UI_ERROR_NO_SESSION);
            return false;
        }
        if (!busy.compareAndSet(false, true)) {
            listener.onNotice(I18nKeys.UI_ERROR_BUSY);
            return false;
        }
        listener.onUserMessage(text);
        listener.onBusyChanged(true);
        listener.onStatus(I18nKeys.UI_STATUS_SENDING);
        executor.execute(() -> sendInternal(currentClient, currentSession, text));
        return true;
    }

    /**
     * 取消当前提示词。
     */
    public void cancel() {
        AcpSession currentSession = session;
        AcpClient currentClient = client;
        if (!busy.get() || currentSession == null || currentClient == null) {
            return;
        }
        listener.onStatus(I18nKeys.UI_STATUS_CANCELLING);
        currentClient.cancel(currentSession.sessionId());
    }

    /**
     * 当前工作区。
     *
     * @return 工作区；尚未打开时为 {@code null}
     */
    public Path workspace() {
        return workspace;
    }

    /**
     * 是否有提示词正在运行。
     *
     * @return 运行中为 {@code true}
     */
    public boolean isBusy() {
        return busy.get();
    }

    /**
     * 关闭控制器与 Agent 子进程。
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        executor.shutdownNow();
        closeClient();
    }

    /**
     * 在 ACP 线程上建立连接与会话。
     *
     * @param directory 工作目录
     */
    private void openWorkspaceInternal(Path directory) {
        closeClient();
        listener.onStatus(I18nKeys.UI_STATUS_CONNECTING);
        AppLog.info(LogChannel.APP, "ui_workspace_open path={0}", directory);
        try {
            AcpConfig config = new AcpConfigRepository(new ObjectMapper())
                    .loadFromAppRoot(AppPaths.appRoot());
            AgentProfile agent = config.selectAgent().orElse(null);
            if (agent == null) {
                listener.onNotice(I18nKeys.UI_ERROR_NO_AGENT);
                return;
            }
            if (PlatformCommandResolver.findExecutable(agent.command()).isEmpty()) {
                listener.onNotice(I18nKeys.UI_ERROR_START);
                return;
            }

            AcpClient newClient = AcpClient.launch(agent, directory, this::onUpdate,
                    this::onPermission);
            client = newClient;
            AcpInitializeResult initialize = newClient.initialize();
            AcpSession newSession = newClient.newSession(directory);
            session = newSession;
            listener.onSessionReady(newSession.sessionId());
            listener.onStatus(I18nKeys.UI_STATUS_CONNECTED,
                    agent.displayName(), initialize.protocolVersion());
        } catch (AcpConfigException | IOException e) {
            AppLog.error(LogChannel.APP, "ui_agent_start_failed", e);
            listener.onNotice(I18nKeys.UI_ERROR_START);
            closeClient();
        } catch (AcpRequestException e) {
            AppLog.error(LogChannel.ACP, "ui_session_start_failed", e);
            listener.onNotice(I18nKeys.UI_ERROR_SESSION);
            closeClient();
        }
    }

    /**
     * 在 ACP 线程上执行提示词。
     *
     * @param currentClient  客户端
     * @param currentSession 会话
     * @param text           文本
     */
    private void sendInternal(AcpClient currentClient, AcpSession currentSession, String text) {
        try {
            AcpPromptResult result = currentClient.prompt(currentSession.sessionId(), text);
            listener.onStatus(I18nKeys.UI_STATUS_FINISHED, result.stopReason());
        } catch (AcpRequestException e) {
            AppLog.error(LogChannel.ACP, "ui_prompt_failed sessionId={0}", e,
                    currentSession.sessionId());
            listener.onNotice(I18nKeys.UI_ERROR_PROMPT);
        } finally {
            busy.set(false);
            listener.onBusyChanged(false);
        }
    }

    /**
     * 处理 ACP 会话更新。
     *
     * @param update 更新
     */
    private void onUpdate(AcpSessionUpdate update) {
        if ("agent_message_chunk".equals(update.kind())) {
            String text = update.update().path("content").path("text").asText("");
            if (!text.isEmpty()) {
                listener.onAgentText(text);
            }
            return;
        }
        if (update.kind().contains("tool_call")) {
            String title = update.update().path("title").asText("");
            String status = update.update().path("status").asText("");
            listener.onToolUpdate(title, status);
        }
    }

    /**
     * 处理工具权限请求。M2 阶段统一拒绝，M3 接入审批对话框。
     *
     * @param request 权限请求
     * @return 拒绝决策
     */
    private AcpPermissionDecision onPermission(AcpPermissionRequest request) {
        String title = request.toolCall() == null ? "" : request.toolCall().path("title").asText("");
        AppLog.info(LogChannel.ACP, "ui_permission_denied sessionId={0} toolCallId={1}",
                request.sessionId(), request.toolCallId());
        listener.onNotice(I18nKeys.UI_PERMISSION_DENIED,
                title.isBlank() ? I18n.get(I18nKeys.CLI_TOOL_UNKNOWN) : title);
        return AcpPermissionHandler.denyAll().decide(request);
    }

    /**
     * 关闭当前客户端并清空会话。
     */
    private synchronized void closeClient() {
        AcpClient current = client;
        client = null;
        session = null;
        if (current != null) {
            current.close();
        }
    }

    /**
     * ACP 状态回调。
     *
     * <p>回调可能来自 ACP 读线程或执行器线程，UI 实现必须切回 EDT。</p>
     */
    public interface Listener {

        /**
         * 状态栏文本。
         *
         * @param messageKey 文案 key
         * @param args       格式化参数
         */
        void onStatus(String messageKey, Object... args);

        /**
         * 系统/错误提示。
         *
         * @param messageKey 文案 key
         * @param args       格式化参数
         */
        void onNotice(String messageKey, Object... args);

        /**
         * 用户消息。
         *
         * @param text 文本
         */
        void onUserMessage(String text);

        /**
         * Agent 文本增量。
         *
         * @param text 文本片段
         */
        void onAgentText(String text);

        /**
         * 工具状态更新。
         *
         * @param title  工具标题
         * @param status 状态
         */
        void onToolUpdate(String title, String status);

        /**
         * 会话创建完成。
         *
         * @param sessionId ACP 会话 ID
         */
        void onSessionReady(String sessionId);

        /**
         * 运行状态变化。
         *
         * @param busy 是否运行中
         */
        void onBusyChanged(boolean busy);
    }
}
