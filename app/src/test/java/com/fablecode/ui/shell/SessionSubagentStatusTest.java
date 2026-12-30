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
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 子代理未收尾时，会话不能因为协议回合先结束就变成 Ready。
 */
class SessionSubagentStatusTest {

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

    /** 构造一个工具快照。 */
    private static AcpSessionService.ToolCallState tool(String id, String status) {
        return new AcpSessionService.ToolCallState(id, "", "", "task", "", status,
                "", "", "", List.of());
    }

    /** 回合结束时子代理仍在跑：保持 Running，直到它的终态到达才落 Idle。 */
    @Test
    void completedRoundKeepsRunningUntilSubagentFinishes() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 700);
                controller.onToolUpdated(tool("task-1", "in_progress"));

                controller.onEvent(new AcpSessionService.Event.Completed("end_turn"));
                assertEquals(WorkbenchModel.SessionState.RUNNING, pane.state());
                assertEquals(WorkbenchModel.AgentActivity.RUNNING_TOOL, pane.agentActivity());
                assertEquals(I18n.get(I18nKeys.UI_AGENT_STATUS_SUBAGENT_TARGET, "task"),
                        pane.activityText());

                controller.onToolUpdated(tool("task-1", "completed"));
                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());
                assertEquals(WorkbenchModel.AgentActivity.READY, pane.agentActivity());
            } finally {
                controller.close();
            }
        });
    }

    /** 子代理的 in_progress 比回合终态还晚到：迟到的更新也要把状态提回 Running。 */
    @Test
    void lateSubagentUpdateAfterCompletedKeepsRunning() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 700);
                controller.onEvent(new AcpSessionService.Event.Completed("end_turn"));
                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());

                controller.onToolUpdated(tool("task-2", "pending"));
                assertEquals(WorkbenchModel.SessionState.RUNNING, pane.state());

                controller.onToolUpdated(tool("task-2", "completed"));
                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());
            } finally {
                controller.close();
            }
        });
    }
}
