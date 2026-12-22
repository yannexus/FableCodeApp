package com.fablecode.ui.shell;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.ui.conversation.ChatMessage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 延迟恢复（第一版）：从上次页签恢复时只展示本地快照，不连接 Agent；激活后才连接。
 */
class SessionDeferredRestoreTest {

    /** 临时目录。 */
    @TempDir
    Path temp;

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

    /** 在 JavaFX 线程执行动作并等待完成。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /**
     * 延迟恢复只读本地快照：页签拿到会话 id / Agent 名，状态空闲但输入区保持禁用；
     * 激活后才进入 Connecting。
     */
    @Test
    void deferredRestoreShowsLocalSnapshotWithoutConnecting() throws Exception {
        Path sessionsDir = temp.resolve("sessions");
        SessionTranscriptStore store = new SessionTranscriptStore(new ObjectMapper(), sessionsDir);
        store.save("ses_deferred", List.of(
                ChatMessage.user("hello", "10:00"),
                ChatMessage.agent("world", "10:01")));
        Path project = Files.createDirectories(temp.resolve("project"));
        AtomicReference<SessionPane> paneRef = new AtomicReference<>();
        AtomicReference<SessionController> controllerRef = new AtomicReference<>();

        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, project, store, false);
            new Scene(new StackPane(pane), 900, 640);
            paneRef.set(pane);
            controllerRef.set(controller);

            controller.restoreDeferred("ses_deferred", "", "OpenCode", false);

            assertTrue(controller.isDeferredRestore(), "延迟恢复页签应标记为尚未连接");
            assertEquals("ses_deferred", pane.sessionId(), "页签应直接带回会话 id");
            assertEquals("OpenCode", pane.agentName(), "应保留记录里的 Agent 名");
            assertEquals(WorkbenchModel.SessionState.IDLE, pane.state(), "未激活的页签不应显示 Connecting");
            assertTrue(pane.isRestoring(), "未连接前输入区应保持禁用");
            assertFalse(pane.isComposerLoading(), "未激活的延迟恢复页签不亮流光");
            assertFalse(controller.isBusy(), "延迟恢复不算忙，关页签不转入后台");
        });
        try {
            int loaded = awaitItemCount(controllerRef);
            assertEquals(2, loaded, "延迟恢复应渲染本地快照");

            fx(() -> {
                SessionController controller = controllerRef.get();
                controller.resumeDeferredRestore();
                assertFalse(controller.isDeferredRestore(), "激活后应离开延迟恢复状态");
                assertEquals(WorkbenchModel.SessionState.CONNECTING, paneRef.get().state(),
                        "激活后才开始连接 Agent");
                assertTrue(paneRef.get().isComposerLoading(),
                        "激活后 Agent 初始化期间应显示流光加载占位");
            });
        } finally {
            fx(() -> controllerRef.get().close());
        }
    }

    /**
     * 记录里的 Agent 已被删除 / 禁用：激活后只展示本地快照并等待用户手选，不建立连接。
     */
    @Test
    void deferredRestoreWithUnavailableAgentResumesWithoutConnecting() throws Exception {
        Path project = Files.createDirectories(temp.resolve("project-2"));
        SessionTranscriptStore emptyStore = new SessionTranscriptStore(new ObjectMapper(),
                temp.resolve("sessions-2"));
        AtomicReference<SessionController> controllerRef = new AtomicReference<>();
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller =
                    new SessionController(pane, project, emptyStore, false);
            new Scene(new StackPane(pane), 900, 640);
            controllerRef.set(controller);

            controller.restoreDeferred("ses_old", "", "Ghost", true);
            assertTrue(controller.isDeferredRestore());

            controller.resumeDeferredRestore();
            assertFalse(controller.isDeferredRestore());
            assertEquals(WorkbenchModel.SessionState.IDLE, pane.state(),
                    "没有快照可展示时应直接落回空闲态");
            assertFalse(pane.isRestoring(), "恢复收尾后输入区可用");
            assertFalse(pane.isComposerLoading(), "Agent 不可用时不显示流光加载占位");
        });
        fx(() -> controllerRef.get().close());
    }

    /** 轮询等待本地快照异步解析并写入条目模型。 */
    private static int awaitItemCount(AtomicReference<SessionController> ref) throws Exception {
        AtomicInteger count = new AtomicInteger();
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            fx(() -> count.set(ref.get().snapshotItems().size()));
            if (count.get() == 2) {
                return count.get();
            }
            Thread.sleep(50);
        }
        return count.get();
    }
}