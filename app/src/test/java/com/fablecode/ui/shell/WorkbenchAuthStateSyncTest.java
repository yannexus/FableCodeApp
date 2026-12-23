package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fablecode.runtime.AppPaths;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorkbenchAuthStateSyncTest {

    @TempDir
    Path temp;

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

    @Test
    void restoredSessionRowShowsRunningWhenPaneRunning() throws Exception {
        Path workspace = Files.createDirectories(temp.resolve("ws"));
        Path home = Files.createDirectories(temp.resolve("home"));
        String oldProject = System.getProperty(AppPaths.PROJECT_PROPERTY);
        String oldHome = System.getProperty("fablecode.home");
        System.setProperty(AppPaths.PROJECT_PROPERTY, workspace.toString());
        System.setProperty("fablecode.home", home.toString());
        Workbench workbench = null;
        try {
            fx(() -> {
                try {
                    workbench0 = new Workbench("");
                    StackPane root = new StackPane(workbench0);
                    Scene scene = new Scene(root, 1280, 800);
                    root.applyCss();
                    root.layout();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            workbench = workbench0;
            Workbench wb = workbench;
            fx(() -> {
                wb.newSession();
                SessionPane pane = wb.activeSessionPaneForTest();
                pane.setSessionId("ses-auth");
                SessionsPanelView view = sessionsView(wb);
                view.setSessions(List.of(new Session("ses-auth", "T", "Doubao", "Now", SessionState.IDLE)));
                pane.setState(SessionState.CONNECTING);
                assertEquals("Connecting", stateLabel(view, "ses-auth"));
                pane.setState(SessionState.FAILED);
                assertEquals("Failed", stateLabel(view, "ses-auth"));
                pane.setState(SessionState.CONNECTING);
                assertEquals("Connecting", stateLabel(view, "ses-auth"));
                pane.setRestoring(false);
                pane.setState(SessionState.IDLE);
                assertEquals("Ready", stateLabel(view, "ses-auth"));
                pane.setState(SessionState.RUNNING);
                assertEquals("Running", stateLabel(view, "ses-auth"));
                assertEquals(SessionState.RUNNING, wb.sessionStateForTest("ses-auth"));
            });

            // 模拟恢复/认证链路后的真实发送：发送触发的后台索引刷新不能把 Running 覆盖回 Ready。
            fx(() -> {
                try {
                    SessionPane pane = wb.activeSessionPaneForTest();
                    Field ctrlField = Workbench.class.getDeclaredField("sessionController");
                    ctrlField.setAccessible(true);
                    SessionController controller = (SessionController) ctrlField.get(wb);
                    Field senderField = SessionController.class.getDeclaredField("promptSender");
                    senderField.setAccessible(true);
                    senderField.set(controller, (java.util.function.Consumer<com.fablecode.attachment.ComposerPayload>) p -> {});
                    Field restoredField = SessionController.class.getDeclaredField("localHistoryRestored");
                    restoredField.setAccessible(true);
                    restoredField.set(controller, true);
                    Field renderedField = SessionController.class.getDeclaredField("localHistoryRendered");
                    renderedField.setAccessible(true);
                    renderedField.set(controller, true);
                    Field serviceField = SessionController.class.getDeclaredField("service");
                    serviceField.setAccessible(true);
                    Object service = serviceField.get(controller);
                    Field serviceSessionId = service.getClass().getDeclaredField("sessionId");
                    serviceSessionId.setAccessible(true);
                    serviceSessionId.set(service, "ses-auth");
                    pane.setSessionId("ses-auth");
                    pane.setRestoring(true);
                    pane.setComposerLoading(true);
                    pane.setState(SessionState.CONNECTING);
                    controller.onEvent(new com.fablecode.acp.AcpSessionService.Event.AuthRequired(
                        List.of(new com.fablecode.acp.AcpAuthMethod("doubao-login", "Login with Doubao", "", true,
                            List.of("login"), java.util.Map.of())), "Authentication required"));
                    // 登录失败后 ACP 侧会话 id 尚未恢复时到达的空白 Started 不能抹掉页签 id。
                    serviceSessionId.set(service, null);
                    controller.onEvent(new com.fablecode.acp.AcpSessionService.Event.Started("doubao"));
                    assertEquals("ses-auth", pane.sessionId(),
                        "blank Started after auth failure must keep the restored session id");
                    assertEquals("Failed", stateLabel(sessionsView(wb), "ses-auth"));
                    serviceSessionId.set(service, "ses-auth");
                    controller.onEvent(new com.fablecode.acp.AcpSessionService.Event.Authenticated(
                        com.fablecode.acp.AcpSessionService.AuthResume.RESTORE));
                    controller.onEvent(new com.fablecode.acp.AcpSessionService.Event.Models(
                        List.of("doubao-pro"), "doubao-pro"));
                    controller.onEvent(new com.fablecode.acp.AcpSessionService.Event.HistoryLoaded("ses-auth"));
                    assertEquals(SessionState.IDLE, pane.state());
                    java.lang.reflect.Method startTurn = SessionController.class.getDeclaredMethod(
                        "startTurn", com.fablecode.attachment.ComposerPayload.class);
                    startTurn.setAccessible(true);
                    startTurn.invoke(controller, com.fablecode.attachment.ComposerPayload.text("hello"));
                    assertEquals(SessionState.RUNNING, pane.state());
                    assertEquals("Running", stateLabel(sessionsView(wb), "ses-auth"),
                        "发送瞬间列表行就应同步到 Running");
                    // 即使页签展示 id 暂时为空，控制器仍保存 transcript 会话 id，列表运行态不能丢。
                    pane.setSessionId("");
                    pane.setState(SessionState.IDLE);
                    pane.setState(SessionState.RUNNING);
                    assertEquals("Running", stateLabel(sessionsView(wb), "ses-auth"),
                        "页签 id 为空时应回退控制器会话 id 继续同步 Running");
                    assertEquals(SessionState.RUNNING, wb.sessionStateForTest("ses-auth"));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            Thread.sleep(800);
            fx(() -> {
                assertEquals(SessionState.RUNNING, wb.sessionStateForTest("ses-auth"));
                assertEquals("Running", stateLabel(sessionsView(wb), "ses-auth"),
                    "后台索引刷新后列表行仍应为 Running");
            });
        } finally {
            if (workbench != null) {
                fx(workbench::close);
            }
            restore(AppPaths.PROJECT_PROPERTY, oldProject);
            restore("fablecode.home", oldHome);
        }
    }

    private static volatile Workbench workbench0;

    private static SessionsPanelView sessionsView(Workbench wb) {
        try {
            Field f = Workbench.class.getDeclaredField("sessionsView");
            f.setAccessible(true);
            return (SessionsPanelView) f.get(wb);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static String stateLabel(SessionsPanelView view, String id) {
        try {
            Field rowsField = SessionsPanelView.class.getDeclaredField("rows");
            rowsField.setAccessible(true);
            java.util.Map<?, ?> rows = (java.util.Map<?, ?>) rowsField.get(view);
            Object row = rows.get(id);
            if (row == null) {
                throw new AssertionError("row not found: " + id);
            }
            Field stateField = row.getClass().getDeclaredField("state");
            stateField.setAccessible(true);
            return ((Label) stateField.get(row)).getText();
        } catch (AssertionError e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static void restore(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}