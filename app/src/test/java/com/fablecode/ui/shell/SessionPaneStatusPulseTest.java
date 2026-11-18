package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.AgentActivity;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话头状态：连接 / 思考 / 等待审批 / 取消中呼吸，运行工具与空闲不呼吸。
 */
class SessionPaneStatusPulseTest {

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

    /** 等待类状态整组呼吸，运行工具交给行内扫光。 */
    @Test
    void waitingStatesPulse() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("probe");
            StackPane root = new StackPane(pane);
            new Scene(root, 900, 500);
            root.applyCss();
            root.layout();

            for (AgentActivity activity : new AgentActivity[] {
                AgentActivity.CONNECTING, AgentActivity.THINKING,
                AgentActivity.WAITING_APPROVAL, AgentActivity.CANCELLING}) {
                pane.setAgentActivity(activity, "");
                assertTrue(pane.isStatusPulsing(), activity + " should breathe");
            }

            pane.setAgentActivity(AgentActivity.RUNNING_TOOL, "Running command");
            assertFalse(pane.isStatusPulsing(), "status header should not breathe while a tool is running (expressed by per-item shimmer)");

            pane.setAgentActivity(AgentActivity.READY, "");
            assertFalse(pane.isStatusPulsing(), "status header should not breathe when idle");
        });
    }
}
