package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ErrorAction;
import com.fablecode.ui.conversation.ErrorNotice;
import com.fablecode.ui.conversation.ErrorSeverity;
import javafx.application.Platform;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 会话控制器：把 {@link AcpSessionService} 的事件写回 {@link SessionPane}（阶段 B 第 1 项）。
 *
 * <p>
 * 这是 UI 侧唯一的接线点：{@code Workbench} 只在生产路径创建它，预览场景不接真实服务。
 * 服务层的回调可能来自 worker 或协议读线程，统一经 {@link Platform#runLater(Runnable)} 切回
 * JavaFX 应用线程后再碰节点（DESIGN.md §2.1 并发约束）。
 * </p>
 *
 * <p>
 * 本轮闭环：发送 → 流式追加 → 完成 / 取消 / 失败。权限往返、真实数据源与持久化是阶段 B 后续项。
 * </p>
 */
final class SessionController {

    /** 消息身份行的时间格式，与预览数据一致。 */
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    /** 当前会话页。 */
    private final SessionPane pane;

    /** 会话服务（懒启动 Agent 子进程）。 */
    private final AcpSessionService service;

    /** 已完成的会话条目；下次整表重建时用它保持内容一致。 */
    private final List<ConversationItem> items = new ArrayList<>();

    /** 是否有一轮提示词在进行中。 */
    private boolean sending;

    /**
     * 绑定到会话页。
     *
     * @param pane 会话页
     */
    SessionController(SessionPane pane) {
        this.pane = pane;
        this.service = new AcpSessionService(event -> Platform.runLater(() -> onEvent(event)));
        pane.setOnSend(this::send);
        pane.setOnStop(this::stop);
    }

    /**
     * 关闭服务（应用退出时调用）。
     */
    void close() {
        service.close();
    }

    /**
     * 用户发送一条提示词。
     *
     * @param text 输入文本
     */
    private void send(String text) {
        if (sending || text == null || text.isBlank()) {
            return;
        }
        sending = true;
        items.add(ChatMessage.user(text, now()));
        // 第一次发送要把空态换成消息列表；之后整表重建，保持 items 为唯一真源
        pane.setItems(items);
        pane.conversation().beginStreaming();
        pane.setState(WorkbenchModel.SessionState.RUNNING);
        service.send(text);
    }

    /**
     * 用户点 Stop。
     */
    private void stop() {
        if (!sending) {
            return;
        }
        // 立刻放开输入器；终态事件 Cancelled 随后到达并结束流式消息
        pane.setState(WorkbenchModel.SessionState.IDLE);
        service.cancel();
    }

    /**
     * 服务事件（已在 JavaFX 应用线程上）。
     *
     * @param event 事件
     */
    private void onEvent(AcpSessionService.Event event) {
        switch (event) {
            case AcpSessionService.Event.Started started -> pane.setAgentName(started.agentName());
            case AcpSessionService.Event.Models models ->
                    pane.setModelOptions(models.models(), models.current());
            case AcpSessionService.Event.TextChunk chunk ->
                    pane.conversation().appendStreamingChunk(chunk.text());
            case AcpSessionService.Event.Completed completed -> finish();
            case AcpSessionService.Event.Cancelled cancelled -> finish();
            case AcpSessionService.Event.Failed failed -> fail(failed.messageKey());
        }
    }

    /**
     * 正常 / 取消结束：把流式正文定稿为一条普通助手消息。
     */
    private void finish() {
        String markdown = pane.conversation().endStreaming();
        if (!markdown.isBlank()) {
            items.add(ChatMessage.agent(markdown, ""));
        }
        sending = false;
        // 不整表重建：流式节点已经在正确位置，重建只会多一次 Markdown 渲染
        pane.setState(WorkbenchModel.SessionState.IDLE);
    }

    /**
     * 失败：定稿已有正文、追加错误块，并保持输入器可用以便重试。
     *
     * @param messageKey 摘要文案 key
     */
    private void fail(String messageKey) {
        String markdown = pane.conversation().endStreaming();
        if (!markdown.isBlank()) {
            items.add(ChatMessage.agent(markdown, ""));
        }
        // 错误块带一个安全动作（查看日志）；失败态不锁死输入，用户可直接改文本重试。
        // SessionState.FAILED 会把输入框 disable，留给「连接断开」这类不可恢复场景。
        items.add(ErrorNotice.of(ErrorSeverity.ERROR, messageKey,
                        I18nKeys.UI_ERROR_SESSION_FAILED_IMPACT)
                .withAction(ErrorAction.openLogs(I18nKeys.UI_ERROR_OPEN_LOGS)));
        pane.setItems(items);
        sending = false;
        pane.setState(WorkbenchModel.SessionState.IDLE);
    }

    /**
     * 当前时间展示值。
     *
     * @return HH:mm
     */
    private static String now() {
        return LocalTime.now().format(TIME_FORMAT);
    }
}
