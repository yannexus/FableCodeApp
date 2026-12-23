package com.fablecode.ui.shell;

import com.fablecode.acp.AcpAuthMethod;
import com.fablecode.acp.AcpSessionService;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ErrorNotice;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ACP 登录后的恢复衔接：本地历史保留、登录后重新进入初始化流光，
 * 重试的 session/load 回放不再重演历史。
 */
class SessionAuthResumeTest {

    /** 临时目录。 */
    @TempDir
    Path temp;

    /** 模拟豆包在 session/load 时要求的终端登录方式。 */
    private static final List<AcpAuthMethod> METHODS = List.of(
            new AcpAuthMethod("doubao-login", "Login with Doubao", "", true,
                    List.of("login"), Map.of()));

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
     * 本地历史已渲染后 Agent 要求登录：登录成功应立即重新显示流光并进入 Connecting，
     * session/load 的重试回放不能改消息列，Models / HistoryLoaded 后再回到空闲。
     */
    @Test
    void loginResumeKeepsLocalHistoryAndShowsShimmerUntilModelsLoaded() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project"));
        SessionTranscriptStore store = new SessionTranscriptStore(new ObjectMapper(),
                temp.resolve("sessions-a"));
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, project, store, false);
            new Scene(new StackPane(pane), 900, 640);
            try {
                try {
                    seedRestoredHistory(controller, pane, "ses_auth",
                            List.of(
                                    ChatMessage.user("old question", "10:00"),
                                    ChatMessage.agent("old answer", "10:01")), true);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }

                controller.onEvent(new AcpSessionService.Event.AuthRequired(
                        METHODS, "Authentication required"));
                assertEquals(WorkbenchModel.SessionState.FAILED, pane.state());
                assertEquals(3, controller.snapshotItems().size(),
                        "认证失败应保留本地历史并在末尾追加登录错误块");

                controller.onEvent(new AcpSessionService.Event.Authenticated(
                        AcpSessionService.AuthResume.RESTORE));
                assertEquals(WorkbenchModel.SessionState.CONNECTING, pane.state(),
                        "登录成功后应回到 Agent 初始化阶段");
                assertTrue(pane.isComposerLoading(), "登录后应立即重新显示初始化流光");
                assertTrue(pane.isRestoring(), "ACP 恢复完成前应处于恢复态");
                assertEquals(2, controller.snapshotItems().size(),
                        "登录成功后应移除登录错误块");

                controller.onEvent(new AcpSessionService.Event.TextChunk("replayed history"));
                assertEquals(2, controller.snapshotItems().size(),
                        "登录后的 session/load 历史回放不应重演进消息列");
                assertEquals("", pane.conversation().streamingMarkdown(),
                        "回放文本不能进入实时流式正文");

                controller.onEvent(new AcpSessionService.Event.Models(
                        List.of("doubao-pro"), "doubao-pro"));
                assertFalse(pane.isComposerLoading(), "Models 到达后应收起流光");

                controller.onEvent(new AcpSessionService.Event.HistoryLoaded("ses_auth"));
                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());
                assertFalse(pane.isRestoring(), "HistoryLoaded 后应结束恢复态");
                assertEquals(2, controller.snapshotItems().size());
            } finally {
                controller.close();
            }
        });
    }

    /**
     * 未登录错误先于本地快照到达：错误块先展示；快照异步就绪后仍应补上历史并保留错误块，
     * 之后登录仍按 RESTORE 续跑并回到空闲。
     */
    @Test
    void authRequiredBeforeSnapshotStillAppliesLocalHistoryWithNotice() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project-b"));
        SessionTranscriptStore store = new SessionTranscriptStore(new ObjectMapper(),
                temp.resolve("sessions-b"));
        List<ConversationItem> history = List.of(
                ChatMessage.user("old question", "10:00"),
                ChatMessage.agent("old answer", "10:01"));
        SessionPane pane = new SessionPane("Test");
        SessionController controller = new SessionController(pane, project, store, false);
        fx(() -> {
            new Scene(new StackPane(pane), 900, 640);
            try {
                setField(controller, "transcriptSessionId", "ses_pending");
                setField(controller, "restoring", true);
                setField(controller, "localSnapshotPending", true);
                pane.setSessionId("ses_pending");
                pane.setRestoring(true);
                pane.setComposerLoading(true);
                pane.setState(WorkbenchModel.SessionState.CONNECTING);

                controller.onEvent(new AcpSessionService.Event.AuthRequired(
                        METHODS, "Authentication required"));
                assertEquals(WorkbenchModel.SessionState.FAILED, pane.state());
                assertEquals(1, controller.snapshotItems().size());

                invokeApplyLocalSnapshot(controller, "ses_pending", history);
                assertEquals(3, controller.snapshotItems().size(),
                        "快照补上后应保留历史与登录错误块");
                assertInstanceOf(ErrorNotice.class,
                        controller.snapshotItems().get(controller.snapshotItems().size() - 1));
                assertTrue((Boolean) getField(controller, "localHistoryRestored"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        try {
            waitUntil(controller, "localHistoryRendered");
            fx(() -> {
                assertEquals(WorkbenchModel.SessionState.FAILED, pane.state(),
                        "渐进渲染完成不应覆盖登录失败态");
                controller.onEvent(new AcpSessionService.Event.Authenticated(
                        AcpSessionService.AuthResume.RESTORE));
                assertEquals(WorkbenchModel.SessionState.CONNECTING, pane.state());
                assertTrue(pane.isComposerLoading());
                controller.onEvent(new AcpSessionService.Event.HistoryLoaded("ses_pending"));
                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());
                assertEquals(2, controller.snapshotItems().size(),
                        "登录成功后登录错误块应移除");
            });
        } finally {
            fx(controller::close);
        }
    }

    /** 构造「本地历史已恢复并渲染完成」的控制器状态。 */
    private static void seedRestoredHistory(SessionController controller, SessionPane pane,
            String sessionId, List<ConversationItem> history, boolean rendered) throws Exception {
        setField(controller, "transcriptSessionId", sessionId);
        setField(controller, "restoring", true);
        setField(controller, "localHistoryRestored", true);
        setField(controller, "localHistoryRendered", rendered);
        List<ConversationItem> items = items(controller);
        items.clear();
        items.addAll(history);
        pane.setSessionId(sessionId);
        pane.setItems(controller.snapshotItems());
    }

    /** 反射调用私有本地快照回调。 */
    private static void invokeApplyLocalSnapshot(SessionController controller, String sessionId,
            List<ConversationItem> local) throws Exception {
        Method method = SessionController.class.getDeclaredMethod(
                "applyLocalSnapshot", String.class, List.class);
        method.setAccessible(true);
        method.invoke(controller, sessionId, new ArrayList<>(local));
    }

    /** 轮询等待异步渐进渲染把指定布尔字段置真。 */
    private static void waitUntil(SessionController controller, String field) throws Exception {
        long deadline = System.currentTimeMillis() + 5_000;
        while (System.currentTimeMillis() < deadline) {
            AtomicBoolean done = new AtomicBoolean();
            fx(() -> {
                try {
                    done.set((Boolean) getField(controller, field));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            if (done.get()) {
                return;
            }
            Thread.sleep(30);
        }
        throw new AssertionError("等待字段超时: " + field);
    }

    @SuppressWarnings("unchecked")
    private static List<ConversationItem> items(SessionController controller) throws Exception {
        return (List<ConversationItem>) getField(controller, "items");
    }

    private static Object getField(SessionController controller, String name) throws Exception {
        Field field = SessionController.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(controller);
    }

    private static void setField(SessionController controller, String name, Object value)
            throws Exception {
        Field field = SessionController.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(controller, value);
    }
}