package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.nio.file.Path;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 恢复后的状态归位：连接事件不能把已经结束恢复的会话显示成 Working。
 */
class SessionRestoreStateTest {

    /** 项目根目录。 */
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

    /**
     * 本地历史先渲染完成、ACP 握手后才返回 Started：没有在途提示词时保持 Ready。
     */
    @Test
    void lateStartedDoesNotEnterWorkingState() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 640);
                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());

                controller.onEvent(new AcpSessionService.Event.Started("Test Agent"));

                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());
            } finally {
                controller.close();
            }
        });
    }

    /**
     * 恢复期间列表状态是 Connecting；已预加载客户端的 Started 不带 sessionId，
     * 不能清空恢复时回填的 id，否则页签映射丢失、最终 IDLE 的就地同步到不了列表行。
     */
    @Test
    void restoreKeepsConnectingAndSessionIdThroughBlankStarted() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 640);
                controller.restore("ses_old", "", "OpenCode");
                assertEquals(WorkbenchModel.SessionState.CONNECTING, pane.state());
                assertEquals(WorkbenchModel.AgentActivity.CONNECTING, pane.agentActivity());
                assertEquals("ses_old", pane.sessionId());

                controller.onEvent(new AcpSessionService.Event.Started("codex"));
                assertEquals("ses_old", pane.sessionId(),
                        "blank Started must not clear the restored session id");
                assertEquals("OpenCode", pane.agentName());
            } finally {
                controller.close();
            }
        });
    }

    /**
     * 登录失败收尾（restoring 已归 false）后，连接握手的空 id Started 也不能清掉恢复时回填的会话 id。
     */
    @Test
    void blankStartedAfterAuthFailureKeepsRestoredSessionId() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 640);
                controller.restore("ses_old", "", "Doubao");
                controller.onEvent(new AcpSessionService.Event.AuthRequired(
                    java.util.List.of(new com.fablecode.acp.AcpAuthMethod(
                        "doubao-login", "Login with Doubao", "", true,
                        java.util.List.of("login"), java.util.Map.of())),
                    "Authentication required"));
                assertEquals("ses_old", pane.sessionId());

                controller.onEvent(new AcpSessionService.Event.Started("doubao"));
                assertEquals("ses_old", pane.sessionId(),
                    "blank Started after auth failure must not clear the restored session id");
                assertEquals("ses_old", controller.sessionId(),
                    "controller fallback must still expose the restored session id");
            } finally {
                controller.close();
            }
        });
    }

    /**
     * 从列表恢复会话时，Agent 以记录为准：客户端可能已预加载，Started 带的是默认 Agent，
     * 不能让它把芯片（以及列表行 / 会话索引）改回 codex。
     */
    @Test
    void restoreKeepsRecordedAgentAgainstDefaultStarted() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                controller.restore("ses_old", "", "OpenCode");
                assertEquals("OpenCode", pane.agentName(),
                        "restored pane should show the recorded agent before Started arrives");

                controller.onEvent(new AcpSessionService.Event.Started("codex"));
                assertEquals("OpenCode", pane.agentName(),
                        "default Started must not overwrite the restored session agent");
            } finally {
                controller.close();
            }
        });
    }
}
