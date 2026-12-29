package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 底部活动行的状态细分：无运行工具时按流式阶段区分等待 / 思考 / 输出回答，
 * 有运行工具时按工具类别给出各自短语，不再整轮停在 Thinking。
 */
class SessionActivityPhaseTest {

    /** 项目根目录（不存在即可，本测试不启动 Agent）。 */
    private static final Path ROOT = Path.of("D:\\work\\fablecode");

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 流式阶段到底部短语的映射：等待 / 思考 / 输出回答三态互不相同。 */
    @Test
    void streamPhasesMapToDistinctPhrases() {
        assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING),
                SessionController.workingPhrase(SessionController.StreamPhase.NONE));
        assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING),
                SessionController.workingPhrase(SessionController.StreamPhase.THOUGHT));
        assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_RESPONDING),
                SessionController.workingPhrase(SessionController.StreamPhase.TEXT));
    }

    /** WORKING 携带短语时底部原样显示；无短语才回落 Thinking。 */
    @Test
    void workingActivityRendersPhasePhrase() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("");
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 900, 600);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                    "theme/theme-dark.css", "components/components.css", "pages/shell.css",
                    "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING,
                    I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING));
            assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING), pane.activityText());
            Label label = (Label) pane.lookup(".fx-conversation-activity-text");
            assertNotNull(label, "activity row should exist while working");
            assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING), label.getText());
            Label elapsed = (Label) pane.lookup(".fx-conversation-activity-elapsed");
            assertNotNull(elapsed, "activity row should expose elapsed time");
            assertEquals("0s", elapsed.getText());
            assertTrue(elapsed.isVisible());

            pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING,
                    I18n.get(I18nKeys.UI_AGENT_STATUS_RESPONDING));
            assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_RESPONDING),
                    ((Label) pane.lookup(".fx-conversation-activity-text")).getText());

            pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING, "");
            assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), pane.activityText());

            pane.setAgentActivity(WorkbenchModel.AgentActivity.READY, "");
            assertFalse(elapsed.isVisible(), "elapsed label hides when activity ends");
        });
    }

    /** 运行中的工具按类别给出短语：搜索与子代理不再落到通用 Running。 */
    @Test
    void runningToolsUseCategoryPhrases() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                StackPane root = new StackPane(pane);
                new Scene(root, 900, 700);
                root.applyCss();
                root.layout();

                assertToolPhrase(controller, pane, tool("t1", "search", "grep", "src"),
                        I18n.get(I18nKeys.UI_AGENT_STATUS_SEARCHING_TARGET, "src"));
                assertToolPhrase(controller, pane, tool("t2", "", "task", ""),
                        I18n.get(I18nKeys.UI_AGENT_STATUS_SUBAGENT_TARGET, "task"));
                assertToolPhrase(controller, pane, tool("t3", "", "write_file", "src/New.java"),
                        I18n.get(I18nKeys.UI_AGENT_STATUS_WRITING_TARGET, "src/New.java"));
                assertToolPhrase(controller, pane, tool("t4", "edit", "edit", "src/Main.java"),
                        I18n.get(I18nKeys.UI_AGENT_STATUS_EDITING_TARGET, "src/Main.java"));
                assertToolPhrase(controller, pane, tool("t5", "read", "read", "src/Main.java"),
                        I18n.get(I18nKeys.UI_AGENT_STATUS_READING_TARGET, "src/Main.java"));
                assertToolPhrase(controller, pane, tool("t6", "fetch", "webfetch", ""),
                        I18n.get(I18nKeys.UI_AGENT_STATUS_FETCHING_TARGET, "webfetch"));
                assertToolPhrase(controller, pane, tool("t7", "execute", "shell", ""),
                        I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND_TARGET, "shell"));
                assertToolPhrase(controller, pane, tool("t8", "", "mystery_tool", ""),
                        I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_TOOL_TARGET, "mystery_tool"));
            } finally {
                controller.close();
            }
        });
    }

    /** 仅排队 / 并行运行时：底部与总行一致优先最后一个运行工具，纯排队显示 Queued 而非 Running。 */
    @Test
    void currentToolSelectionMatchesSummaryAndQueuedWording() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 700);

                controller.onToolUpdated(tool("q1", "execute", "queue_cmd", "", "pending"));
                assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_QUEUED_TARGET, "queue_cmd"),
                        pane.activityText(), "纯排队工具使用 Queued 措辞，不冒充 Running");

                controller.onToolUpdated(tool("r1", "execute", "first_cmd", "", "in_progress"));
                assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND_TARGET, "first_cmd"),
                        pane.activityText());

                controller.onToolUpdated(tool("r2", "execute", "second_cmd", "", "in_progress"));
                assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND_TARGET, "second_cmd"),
                        pane.activityText(), "并行工具时底部与总行一致显示最后一个运行工具");
            } finally {
                controller.close();
            }
        });
    }

    /** 底部长目标：命令保留头部；路径保留尾部（文件名）；等待审批带目标。 */
    @Test
    void bottomTargetTruncationByToolKind() {
        String longPath = "src/" + "nested/".repeat(10) + "Main.java";
        ToolActivity read = new ToolActivity("Read", "", longPath, ToolKind.READ,
                ToolState.RUNNING, null, "", List.of());
        String readPhrase = SessionToolModel.statusText(read);
        assertTrue(readPhrase.startsWith("Reading "), readPhrase);
        assertTrue(readPhrase.contains("\u2026"), readPhrase);
        assertTrue(readPhrase.endsWith("Main.java..."), readPhrase);

        String longCommand = "mvn -pl app test " + "-Dflag=value ".repeat(12);
        ToolActivity command = new ToolActivity("Run", "", longCommand, ToolKind.COMMAND,
                ToolState.RUNNING, null, "", List.of());
        String commandPhrase = SessionToolModel.statusText(command);
        assertTrue(commandPhrase.startsWith("Running mvn -pl app test"), commandPhrase);
        assertFalse(commandPhrase.contains("\u2026"), commandPhrase);

        assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_QUEUED), SessionToolModel.statusText(
                new ToolActivity("Run", "", "", ToolKind.COMMAND, ToolState.QUEUED, null, "",
                        List.of())));
        assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING_APPROVAL_TARGET, "mvn test"),
                SessionToolModel.statusText(new ToolActivity("Run", "", "mvn test",
                        ToolKind.COMMAND, ToolState.WAITING_APPROVAL, null, "", List.of())));
    }

    /** 推入一个运行中的工具、断言底部短语，随后收尾，避免多个运行中工具互相干扰。 */
    private static void assertToolPhrase(SessionController controller, SessionPane pane,
                                         AcpSessionService.ToolCallState state, String expected) {
        controller.onToolUpdated(state);
        assertEquals(expected, pane.activityText(),
                "tool " + state.name() + " should map to " + expected);
        controller.onToolUpdated(new AcpSessionService.ToolCallState(state.toolCallId(), state.title(),
                state.description(), state.name(), state.kind(), "completed", state.location(),
                state.input(), state.output(), state.contentLines()));
    }

    /** 构造一个运行中的工具快照。 */
    private static AcpSessionService.ToolCallState tool(String id, String kind, String name,
                                                        String location) {
        return tool(id, kind, name, location, "in_progress");
    }

    /** 构造指定协议状态的工具快照。 */
    private static AcpSessionService.ToolCallState tool(String id, String kind, String name,
                                                        String location, String status) {
        return new AcpSessionService.ToolCallState(id, name, "", name, kind, status,
                location, "", "", List.of());
    }
}
