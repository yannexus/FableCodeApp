package com.fablecode.ui.fixture;

import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ApprovalOption;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ErrorAction;
import com.fablecode.ui.conversation.ErrorNotice;
import com.fablecode.ui.conversation.ErrorSeverity;
import com.fablecode.ui.conversation.MessageRole;
import com.fablecode.ui.conversation.SystemNote;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;

import java.util.List;

/**
 * 对话评审用的模拟消息（{@code design/ui-prototype.html} 的 standard / long / running 场景）。
 *
 * <p><b>仅用于 UI 骨架的视觉评审</b>：只在预览入口（{@code -Dfablecode.preview=...}）加载，
 * 生产启动路径不读本类。逻辑填充阶段（M2 逻辑 / M3）整体删除，改由 ACP 事件适配层
 * 产出 {@link ConversationItem}。禁止在业务代码里引用本类常量。</p>
 */
public final class ConversationFixtures {

    /** 工具类禁止实例化。 */
    private ConversationFixtures() {
    }

    /**
     * 标准场景：一条用户消息 + 一条带工具活动与代码块的 Agent 回复 + 一条系统提示。
     *
     * @return 条目列表
     */
    public static List<ConversationItem> standard() {
        return List.of(
                ChatMessage.user("Add a cancel button to the ACP session and wire it to "
                        + "`session/cancel`. Only enable it while a task is running, and don't "
                        + "send duplicate cancels.", "10:23"),
                new ChatMessage(MessageRole.AGENT, WorkbenchFixtures.AGENT_NAME, "10:24",
                        """
                        I'll guard the cancel path in **AcpClient** and expose one action to the \
                        composer. Three changes:

                        - Track the active prompt id and ignore repeated cancels.
                        - Show **Stop** only while a task is running.
                        - Write an audit entry for every cancel decision.
                        """,
                        List.of(
                                new ToolActivity("Edit", null,
                                        "src/main/java/com/fablecode/acp/AcpClient.java",
                                        ToolKind.EDIT, ToolState.COMPLETED, null, "1.1s",
                                        List.of()),
                                new ToolActivity("Run", null, "mvn -q -DskipTests compile",
                                        ToolKind.COMMAND, ToolState.COMPLETED,
                                        I18nKeys.UI_CHAT_TOOL_STATUS_EXIT_ZERO, "12.4s",
                                        List.of())),
                        false),
                new ChatMessage(MessageRole.AGENT, WorkbenchFixtures.AGENT_NAME, "10:25",
                        """
                        Build passes. The composer now reflects task state:

                        ```java ChatPanel.java
                        // Composer reflects the session state.
                        stopButton.addActionListener(e -> {
                            if (client.cancelCurrentTask()) {
                                appendSystemNote(i18n.get(I18nKeys.CHAT_TASK_CANCELLED));
                            }
                        });

                        refreshComposer(client.isBusy() ? State.RUNNING : State.READY);
                        ```
                        """, List.of(), false),
                SystemNote.of(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCHED));
    }

    /**
     * 长消息场景：标题、多段正文、列表、代码块与工具活动（用于验证换行与滚动）。
     *
     * @return 条目列表
     */
    public static List<ConversationItem> longThread() {
        return List.of(
                ChatMessage.user("Walk me through how the permission round-trip is structured, "
                        + "and where the UI boundary sits.", "10:31"),
                new ChatMessage(MessageRole.AGENT, WorkbenchFixtures.AGENT_NAME, "10:32",
                        """
                        ### Permission round-trip

                        Every `session/request_permission` arrives on the ACP read thread and is \
                        handed to the application layer as a typed request. The UI never parses \
                        JSON-RPC; it receives a display model with the tool name, target, original \
                        request text and the option list returned by the agent.

                        The approval block is inline in the conversation. It preserves the protocol \
                        option ids, focuses the safe choice, and returns exactly one decision. \
                        Escape maps to **cancelled**, which is distinct from choosing a reject \
                        option.

                        - The service layer records the audit entry, never the UI.
                        - Only one request is shown at a time; additional requests appear as a \
                        pending count.
                        - If the session ends or the task is cancelled, no late response is sent.

                        ### Handler shape

                        The handler keeps a request id, the original options and a completion flag. \
                        The flag is what makes the response idempotent under double clicks, \
                        timeouts and session teardown.

                        ```java AcpPermissionHandler.java
                        public final class AcpPermissionHandler {
                            private final Map<String, Pending> pending = new ConcurrentHashMap<>();

                            public CompletableFuture<Decision> request(PermissionRequest req) {
                                Pending p = new Pending(req.options());
                                pending.put(req.id(), p);
                                return p.future;
                            }
                        }
                        ```
                        """,
                        List.of(new ToolActivity("Edit", null,
                                "src/main/java/com/fablecode/acp/AcpPermissionHandler.java",
                                ToolKind.EDIT, ToolState.COMPLETED, null, "2.3s", List.of())),
                        false));
    }

    /**
     * 运行中场景：Agent 正在流式输出，一条工具在跑、一条排队。
     *
     * @return 条目列表
     */
    public static List<ConversationItem> running() {
        return List.of(
                ChatMessage.user("Add the cancel guard, then compile to make sure it still builds.",
                        "10:24"),
                new ChatMessage(MessageRole.AGENT, WorkbenchFixtures.AGENT_NAME, "10:24",
                        "I'll update the cancel path and compile the module to check the guard.",
                        List.of(
                                new ToolActivity("Run", null, "mvn -q -DskipTests compile",
                                        ToolKind.COMMAND, ToolState.RUNNING, null, "12.4s",
                                        List.of("cwd C:\\work\\fablecode",
                                                "input mvn -q -DskipTests compile",
                                                "[INFO] Compiling 47 source files",
                                                "[INFO] BUILD SUCCESS",
                                                "[INFO] Total time:  12.381 s")),
                                new ToolActivity("Edit", null,
                                        "src/main/java/com/fablecode/ui/ConversationView.java",
                                        ToolKind.EDIT, ToolState.QUEUED, null, "\u2014",
                                        List.of())),
                        true));
    }

    /**
     * 权限审批场景（原型 {@code permission}）：运行中的对话 + 一条等待授权的命令。
     *
     * <p>选项文案取自 Agent（不翻译），顺序与 ACP 返回一致；额外待处理 1 条，用来验证
     * pending 计数与「Review request」入口。</p>
     *
     * @return 条目列表
     */
    public static List<ConversationItem> permission() {
        return List.of(
                ChatMessage.user("Add the cancel guard, then compile to make sure it still builds.",
                        "10:24"),
                new ChatMessage(MessageRole.AGENT, WorkbenchFixtures.AGENT_NAME, "10:24",
                        "I'll update the cancel path, then compile the module to verify the guard.",
                        List.of(new ToolActivity("Run", null, "mvn -q -DskipTests compile",
                                ToolKind.COMMAND, ToolState.WAITING_APPROVAL, null, "\u2014", List.of())),
                        false),
                new ApprovalRequest("req-7f21", "run_command", "C:\\work\\fablecode",
                        "mvn -q -DskipTests compile",
                        List.of(ApprovalOption.reject("reject_once", "Reject"),
                                ApprovalOption.allowAlways("allow_always", "Always allow"),
                                ApprovalOption.allowOnce("allow_once", "Allow once")),
                        1));
    }

    /**
     * 失败场景：Agent 进程退出，对话流里留下错误块（摘要 + 影响 + 技术详情 + 安全动作）。
     *
     * <p>用于验证 {@code UI_DESIGN.md} §10：错误就地展示、不自动消失、详情可展开可复制、
     * 重试必须由用户明确点击。</p>
     *
     * @return 条目列表
     */
    public static List<ConversationItem> failed() {
        return List.of(
                ChatMessage.user("Add the cancel guard, then compile to make sure it still builds.",
                        "10:24"),
                new ChatMessage(MessageRole.AGENT, WorkbenchFixtures.AGENT_NAME, "10:24",
                        "I'll update the cancel path, then compile the module to verify the guard.",
                        List.of(new ToolActivity("Edit", null,
                                "src/main/java/com/fablecode/acp/AcpClient.java",
                                ToolKind.EDIT, ToolState.COMPLETED, null, "0.8s", List.of())),
                        false),
                ErrorNotice.of(ErrorSeverity.ERROR, I18nKeys.UI_ERROR_CONNECTION_LOST,
                                I18nKeys.UI_ERROR_CONNECTION_LOST_IMPACT)
                        .withTechnicalDetail("""
                                code    acp.process_exited
                                exit    1
                                request 7
                                channel agent-stderr
                                time    2026-10-28T10:42:18+08:00

                                error: failed to read config at acp/acp.json
                                  caused by: unexpected end of JSON input""")
                        .withAction(ErrorAction.openLogs(I18nKeys.UI_ERROR_OPEN_LOGS))
                        .withAction(ErrorAction.reconnect(I18nKeys.UI_ERROR_RECONNECT)));
    }

    /**
     * 空会话场景：没有任何消息。
     *
     * @return 空列表
     */
    public static List<ConversationItem> empty() {
        return List.of();
    }
}
