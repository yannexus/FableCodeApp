package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.shell.WorkbenchModel.AgentActivity;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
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
 * 会话头与状态栏只保留圆点：Agent 状态短语由页签、标题栏和底部活动行表达。
 */
class SessionChromeStatusTest {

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

    /** 会话头保留 Agent 名与健康度圆点，但不再出现 Working / Ready 等状态短语。 */
    @Test
    void sessionHeadKeepsAgentNameWithoutStatusText() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("probe");
            pane.setAgentName("ProbeAgent");
            StackPane root = new StackPane(pane);
            new Scene(root, 900, 500);
            root.applyCss();
            root.layout();

            Node dot = pane.lookup(".fx-session-dot");
            assertNotNull(dot, "session head should keep the status dot");
            Label meta = (Label) pane.lookup(".fx-session-meta");
            assertNotNull(meta, "session head should keep the agent name");
            assertEquals("ProbeAgent", meta.getText());
            for (AgentActivity activity : new AgentActivity[] {
                AgentActivity.CONNECTING, AgentActivity.WORKING,
                AgentActivity.WAITING_APPROVAL, AgentActivity.CANCELLING}) {
                pane.setAgentActivity(activity, "");
                assertEquals("ProbeAgent", meta.getText(),
                    activity + " should not append a status phrase to the agent name");
                assertFalse(meta.getText().contains(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING)));
                assertTrue(dot.isVisible(), "status dot stays visible across activities");
            }

            pane.setAgentActivity(AgentActivity.RUNNING_TOOL,
                I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND));
            assertEquals("ProbeAgent", meta.getText(),
                "tool activity is expressed by the per-item shimmer, not the session head");
        });
    }

    /** 状态栏只承载工作区 / 路径信息：Agent 状态圆点与 Ready 文案都不再出现。 */
    @Test
    void statusBarHidesAgentDotAndReadyText() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("standard");
            StackPane root = new StackPane(workbench);
            new Scene(root, 1440, 900);
            root.applyCss();
            root.layout();

            Node dot = root.lookup(".f-status-dot");
            assertNotNull(dot, "status bar dot should still exist");
            assertFalse(dot.isVisible(), "status bar dot should be hidden");
            assertFalse(dot.isManaged(), "hidden dot should not reserve width");

            Label text = (Label) root.lookup(".f-status-text");
            assertNotNull(text);
            assertFalse(text.getText().contains(I18n.get(I18nKeys.UI_AGENT_STATUS_READY)),
                "status bar should not repeat the Ready state");
            assertFalse(text.getText().contains(I18n.get(I18nKeys.UI_SESSION_BUSY)),
                "status bar should not repeat the running state");
        });
    }
}
