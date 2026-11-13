package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.LogRedactor;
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
import com.fablecode.ui.conversation.SystemNote;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import javafx.application.Platform;

import java.nio.file.Path;
import java.time.LocalTime;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    /** 消息身份行的时间格式，与预览数据一致。 */
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    /** 错误块技术详情上限：保留原生错误主体，避免异常栈撑爆布局。 */
    private static final int FAILURE_DETAIL_MAX = 2_000;

    /** 推理缓冲上限：只保留最近一段，避免长思考反复截取全文。 */
    private static final int THOUGHT_BUFFER_MAX = 4_000;

    /** 当前会话页。 */
    private final SessionPane pane;

    /** 项目根目录；工具行把绝对路径收敛成相对路径。 */
    private final Path projectRoot;

    /** 会话服务（懒启动 Agent 子进程）。 */
    private final AcpSessionService service;

    /** 已完成的会话条目；下次整表重建时用它保持内容一致。 */
    private final List<ConversationItem> items = new ArrayList<>();

    /** 是否有一轮提示词在进行中。 */
    private boolean sending;

    /** 是否正在恢复历史会话（回放期间禁止发送 / 停止）。 */
    private boolean restoring;

    /** 页签关闭后忽略已排入 JavaFX 队列的服务事件。 */
    private boolean closed;

    /** 已请求取消，等待协议终态；期间保持 Cancelling 文案。 */
    private boolean cancelling;

    /** 当前待处理的审批块；同一时刻只会有一条。 */
    private ApprovalRequest activeApproval;

    /** 本轮提示词原文；会话开始回调用它生成列表标题。 */
    private String lastPrompt = "";

    /** 本轮已出现的工具调用；键为协议 toolCallId，顺序即首次出现顺序。 */
    private final Map<String, ToolCallEntry> toolCalls = new LinkedHashMap<>();

    /** 当前是否有一条工具段消息挂在会话流末尾。 */
    private boolean toolSegmentOpen;

    /** 工具段在 items 中的插入位置（-1 表示未打开）；审批块可能插在工具段之后。 */
    private int toolSegmentIndex = -1;

    /**
     * 当前推理段累积文本；只用于工具组总行的临时思考态，不写入消息历史。
     */
    private final StringBuilder thought = new StringBuilder();

    /** 当前 Agent 正文段的首字时间；历史回放未提供时间时留空，不伪造。 */
    private String responseTime = "";

    /** 工具活动回调（Activity 抽屉）；默认什么都不做。 */
    private Consumer<ToolActivityUpdate> onToolActivity = update -> {
    };

    /** Agent stderr 回调（Output 抽屉）；默认什么都不做。 */
    private Consumer<String> onStderr = line -> {
    };

    /**
     * 一次工具活动刷新（同一 toolCallId 会多次上报）。
     *
     * @param toolCallId 工具调用 ID
     * @param time       开始时间展示值
     * @param activity   合并后的展示模型
     */
    record ToolActivityUpdate(String toolCallId, String time, ToolActivity activity) {
    }

    /** 会话活动回调（会话索引记录用）；默认什么都不做。 */
    private Consumer<SessionActivity> onActivity = activity -> {
    };

    /**
     * 绑定到会话页。
     *
     * @param pane        会话页
     * @param projectRoot 项目根目录，可为 null
     */
    SessionController(SessionPane pane, Path projectRoot) {
        this.pane = pane;
        this.projectRoot = projectRoot;
        this.service = new AcpSessionService(event -> Platform.runLater(() -> onEvent(event)));
        pane.setOnSend(this::send);
        pane.setOnStop(this::stop);
        pane.setOnApproval(this::decide, this::cancelApproval);
        pane.setOnAgentSelected(this::selectAgent);
        pane.setOnModelSelected(service::selectModel);
        // 有真实项目与可用 Agent 才预加载模型，不需要先发送消息。
        if (projectRoot != null && !pane.agentName().isBlank()) service.prepareAgent("");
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

    /** 协议回合未收尾或历史仍在回放时，不允许改变仓库。 */
    boolean isBusy() {
        return sending || restoring;
    }

    /**
     * 记录应用分支切换提示，不发给 Agent，也不重建 ACP 会话。
     *
     * @param branch         目标分支
     * @param dirtyConfirmed 是否在未提交更改的情况下确认切换
     */
    void branchSwitched(String branch, boolean dirtyConfirmed) {
        items.add(dirtyConfirmed
                ? SystemNote.warning(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCHED_DIRTY, branch)
                : SystemNote.info(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCHED, branch));
        pane.setItems(items);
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
        items.add(SystemNote.error(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCH_FAILED, branch, I18n.get(key)));
        pane.setItems(items);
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
     * 注册工具活动回调（Activity 抽屉）。
     *
     * @param handler 回调
     */
    void setOnToolActivity(Consumer<ToolActivityUpdate> handler) {
        onToolActivity = handler == null ? update -> {
        } : handler;
    }

    /**
     * 注册 Agent stderr 回调（Output 抽屉）。
     *
     * @param handler 回调
     */
    void setOnStderr(Consumer<String> handler) {
        onStderr = handler == null ? line -> {
        } : handler;
    }

    /**
     * 切换 Agent：只在空闲时生效，下一次发送会用新 Agent 重新建会话。
     *
     * @param agentId 配置 id
     */
    private void selectAgent(String agentId) {
        if (isBusy()) {
            return;
        }
        pane.setModelOptions(List.of(), "");
        pane.setSessionId("");
        service.prepareAgent(agentId);
    }

    /**
     * 关闭服务（应用退出时调用）。
     */
    void close() {
        closed = true;
        service.close();
    }

    /**
     * 恢复历史会话：清空当前视图，由服务回放历史事件后重建。
     *
     * @param sessionId 会话 ID
     * @param agentId   Agent 配置 id；空串表示用默认 Agent
     */
    void restore(String sessionId, String agentId) {
        if (sending || restoring || sessionId == null || sessionId.isBlank()) {
            return;
        }
        restoring = true;
        lastPrompt = "";
        thought.setLength(0);
        responseTime = "";
        activeApproval = null;
        toolCalls.clear();
        toolSegmentOpen = false;
        toolSegmentIndex = -1;
        items.clear();
        pane.setItems(items);
        pane.setSessionId(sessionId);
        // 历史回放是连接过程，不是可停止的任务：发送位保留但禁用，等 HistoryLoaded 再恢复。
        pane.setRestoring(true);
        pane.setState(WorkbenchModel.SessionState.RUNNING);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.CONNECTING, "");
        if (agentId != null && !agentId.isBlank()) {
            service.selectAgent(agentId);
        }
        service.restore(sessionId);
    }

    /**
     * 用户发送一条提示词。
     *
     * @param text 输入文本
     */
    private void send(String text) {
        if (sending || restoring || text == null || text.isBlank()) {
            return;
        }
        // 上一轮若留下未处理的审批块，先按取消收尾，保证一个提示词只有一条审批
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        sending = true;
        cancelling = false;
        lastPrompt = text;
        thought.setLength(0);
        responseTime = "";
        toolCalls.clear();
        toolSegmentOpen = false;
        toolSegmentIndex = -1;
        items.add(ChatMessage.user(text, now()));
        // 第一次发送要把空态换成消息列表；之后整表重建，保持 items 为唯一真源
        pane.setItems(items);
        pane.conversation().beginStreaming();
        // 主动发送是明确的「回到最新」意图；后续仍允许用户上滚暂停跟底。
        pane.conversation().scrollToLatest();
        pane.setState(WorkbenchModel.SessionState.RUNNING);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.THINKING, "");
        service.send(text);
    }

    /**
     * 用户点 Stop。
     */
    private void stop() {
        if (!sending || restoring) {
            return;
        }
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        // 立刻放开输入器；终态事件 Cancelled 随后到达并结束流式消息
        cancelling = true;
        clearThought();
        pane.setAgentActivity(WorkbenchModel.AgentActivity.CANCELLING, "");
        // 保持 RUNNING 直到 Cancelled 事件到达，让标题栏显示 CANCELLING。
        service.cancel();
    }

    /**
     * 服务事件（已在 JavaFX 应用线程上）。
     *
     * @param event 事件
     */
    private void onEvent(AcpSessionService.Event event) {
        if (closed) return;
        switch (event) {
            case AcpSessionService.Event.Started started -> {
                pane.setAgentName(started.agentName());
                pane.setSessionId(service.currentSessionId());
                // 历史回放启动 ACP 只是恢复连接，不是新的会话活动，不更新索引时间。
                if (!restoring) {
                    pane.setAgentActivity(WorkbenchModel.AgentActivity.THINKING, "");
                    emitActivity(started.agentName(), lastPrompt);
                }
            }
            case AcpSessionService.Event.Models models ->
                    pane.setModelOptions(models.models(), models.current());
            case AcpSessionService.Event.TextChunk chunk -> {
                syncActivity();
                clearThought();
                // 工具段之后的正文另起一条消息，保持「文字 → 工具 → 文字」的真实顺序
                closeToolSegment();
                if (!restoring && responseTime.isEmpty()) {
                    responseTime = now();
                }
                pane.conversation().appendStreamingChunk(chunk.text(), responseTime);
            }
            case AcpSessionService.Event.ThoughtChunk chunk -> {
                // 历史回放不重放思考；首个工具调用前也没有总行可显示。
                if (!restoring && toolSegmentOpen) {
                    thought.append(chunk.text());
                    if (thought.length() > THOUGHT_BUFFER_MAX) {
                        thought.delete(0, thought.length() - THOUGHT_BUFFER_MAX);
                    }
                    pane.setToolThinking(thought.toString());
                }
            }
            case AcpSessionService.Event.ToolUpdated tool -> onToolUpdated(tool.state());
            case AcpSessionService.Event.UserMessageChunk user -> onUserMessage(user.text());
            case AcpSessionService.Event.HistoryLoaded loaded -> {
                pane.setSessionId(loaded.sessionId());
                finish();
                restoring = false;
            }
            case AcpSessionService.Event.AgentStderr stderr -> onStderr.accept(stderr.line());
            case AcpSessionService.Event.PermissionRequested permission -> requestPermission(permission);
            case AcpSessionService.Event.Completed completed -> finish();
            case AcpSessionService.Event.Cancelled cancelled -> finish();
            case AcpSessionService.Event.Failed failed -> fail(failed.messageKey(), failed.detail());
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
     * 历史回放中的用户消息：先定稿上一段 Agent 正文 / 工具行，再插入用户消息。
     *
     * @param text 用户消息原文
     */
    private void onUserMessage(String text) {
        finalizeStreaming();
        closeToolSegment();
        ChatMessage message = ChatMessage.user(text, "");
        items.add(message);
        pane.addItem(message);
    }

    /**
     * 工具调用创建 / 更新：合并到本轮，刷新会话工具段与 Activity 抽屉。
     *
     * @param state 已解析快照
     */
    private void onToolUpdated(AcpSessionService.ToolCallState state) {
        clearThought();
        ToolCallEntry entry = toolCalls.computeIfAbsent(state.toolCallId(),
                id -> new ToolCallEntry(id, projectRoot));
        entry.merge(state, Instant.now());
        if (!toolSegmentOpen) {
            // 文字段先定稿，工具行另起一条消息，避免后续正文排到工具行上方
            finalizeStreaming();
            toolSegmentOpen = true;
            toolSegmentIndex = items.size();
        }
        pane.updateTools(snapshot());
        syncActivity();
        ToolActivity activity = entry.toActivity();
        onToolActivity.accept(new ToolActivityUpdate(entry.toolCallId(), entry.time(), activity));
    }

    /**
     * 根据当前所有工具的真实状态刷新 Agent 活动：有运行中的工具就显示对应状态短语，
     * 否则本轮仍在进行时显示 Thinking。流式文本与单个工具完成事件都不会把状态错误地降级。
     */
    private void syncActivity() {
        if (cancelling || activeApproval != null) {
            return;
        }
        for (ToolCallEntry entry : toolCalls.values()) {
            ToolActivity activity = entry.toActivity();
            if (activity.state() == ToolState.RUNNING) {
                pane.setAgentActivity(WorkbenchModel.AgentActivity.RUNNING_TOOL,
                        toolStatusText(activity));
                return;
            }
        }
        if (sending) {
            pane.setAgentActivity(WorkbenchModel.AgentActivity.THINKING, "");
        }
    }

    /**
     * 清空当前推理段并让工具组总行回到工具统计。
     *
     * <p>思考只存在于本轮工具段内：正文开始、工具事件、审批、取消与终态都要清掉，
     * 避免旧推理停留在总行。</p>
     */
    private void clearThought() {
        thought.setLength(0);
        pane.setToolThinking("");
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
            case COMMAND -> I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND);
            case READ -> I18n.get(I18nKeys.UI_AGENT_STATUS_READING);
            default -> I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_TOOL, activity.displayName());
        };
    }

    /**
     * 当前工具行快照（顺序即首次出现顺序）。
     *
     * @return 工具活动
     */
    private List<ToolActivity> snapshot() {
        List<ToolActivity> tools = new ArrayList<>();
        for (ToolCallEntry entry : toolCalls.values()) {
            tools.add(entry.toActivity());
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
        pane.endToolSegment();
        List<ToolActivity> tools = snapshot();
        if (!tools.isEmpty()) {
            // 审批块可能在这期间已经追加到末尾，工具段要插回它原本的位置
            int index = Math.min(Math.max(toolSegmentIndex, 0), items.size());
            items.add(index, ChatMessage.agent("", "", tools, false));
        }
        toolSegmentIndex = -1;
        toolCalls.clear();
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
        if (sending) {
            syncActivity();
            pane.setState(WorkbenchModel.SessionState.RUNNING);
        } else {
            pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
            pane.setState(WorkbenchModel.SessionState.IDLE);
        }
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
        sending = false;
        clearThought();
        if (wasRestoring) {
            pane.setRestoring(false);
        }
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        finalizeStreaming();
        closeToolSegment();
        cancelling = false;
        // 不整表重建：流式节点已经在正确位置，重建只会多一次 Markdown 渲染
        pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
        pane.setState(WorkbenchModel.SessionState.IDLE);
        if (!wasRestoring) {
            emitActivity(pane.agentName(), "");
        }
    }

    /**
     * 失败：定稿已有正文、追加错误块，并保持输入器可用以便重试。
     *
     * @param messageKey 摘要文案 key
     * @param detail     Agent / 传输层返回的原始错误信息，可为空
     */
    private void fail(String messageKey, String detail) {
        sending = false;
        restoring = false;
        cancelling = false;
        clearThought();
        pane.setRestoring(false);
        if (activeApproval != null) {
            resolveApproval(activeApproval, ApprovalResult.of(activeApproval.toolName(),
                    activeApproval.target(), ApprovalDecision.CANCELLED));
        }
        finalizeStreaming();
        closeToolSegment();
        emitActivity(pane.agentName(), "");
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
        pane.setItems(items);
        pane.setAgentActivity(WorkbenchModel.AgentActivity.FAILED, "");
        pane.setState(WorkbenchModel.SessionState.FAILED);
    }

    /**
     * 当前时间展示值.
     *
     * @return HH:mm
     */
    private static String now() {
        return LocalTime.now().format(TIME_FORMAT);
    }
}
