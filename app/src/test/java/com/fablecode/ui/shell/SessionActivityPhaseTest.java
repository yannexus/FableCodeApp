package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;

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

            pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING,
                    I18n.get(I18nKeys.UI_AGENT_STATUS_RESPONDING));
            assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_RESPONDING),
                    ((Label) pane.lookup(".fx-conversation-activity-text")).getText());

            pane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING, "");
            assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), pane.activityText());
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
                        I18nKeys.UI_AGENT_STATUS_SEARCHING);
                assertToolPhrase(controller, pane, tool("t2", "", "task", ""),
                        I18nKeys.UI_AGENT_STATUS_SUBAGENT);
                assertToolPhrase(controller, pane, tool("t3", "", "write_file", "src/New.java"),
                        I18nKeys.UI_AGENT_STATUS_WRITING);
                assertToolPhrase(controller, pane, tool("t4", "edit", "edit", "src/Main.java"),
                        I18nKeys.UI_AGENT_STATUS_EDITING);
                assertToolPhrase(controller, pane, tool("t5", "read", "read", "src/Main.java"),
                        I18nKeys.UI_AGENT_STATUS_READING);
                assertToolPhrase(controller, pane, tool("t6", "fetch", "webfetch", ""),
                        I18nKeys.UI_AGENT_STATUS_FETCHING);
                assertToolPhrase(controller, pane, tool("t7", "execute", "shell", ""),
                        I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND);
                assertToolPhrase(controller, pane, tool("t8", "", "mystery_tool", ""),
                        I18nKeys.UI_AGENT_STATUS_RUNNING_TOOL);
            } finally {
                controller.close();
            }
        });
    }

    /** 推入一个运行中的工具、断言底部短语，随后收尾，避免多个运行中工具互相干扰。 */
    private static void assertToolPhrase(SessionController controller, SessionPane pane,
                                         AcpSessionService.ToolCallState state, String expectedKey) {
        controller.onToolUpdated(state);
        assertEquals(I18n.get(expectedKey), pane.activityText(),
                "tool " + state.name() + " should map to " + expectedKey);
        controller.onToolUpdated(new AcpSessionService.ToolCallState(state.toolCallId(), state.title(),
                state.description(), state.name(), state.kind(), "completed", state.location(),
                state.input(), state.output(), state.contentLines()));
    }

    /** 构造一个运行中的工具快照。 */
    private static AcpSessionService.ToolCallState tool(String id, String kind, String name,
                                                        String location) {
        return new AcpSessionService.ToolCallState(id, name, "", name, kind, "in_progress",
                location, "", "", List.of());
    }
}
