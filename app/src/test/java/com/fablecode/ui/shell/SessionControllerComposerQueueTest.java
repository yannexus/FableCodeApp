package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.attachment.ComposerPayload;
import com.fablecode.attachment.FileAttachment;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 会话控制器队列：正常收尾自动发队首，Stop / 失败暂停并保留。 */
class SessionControllerComposerQueueTest {

    @TempDir
    Path tempDir;

    /** 初始化 JavaFX 工具包（离屏，不显示窗口）。 */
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

    /** 建页 + 控制器；发送入口替换为记录列表，避免拉起真实 Agent。 */
    private SessionPane newPane(SessionController[] holder, List<ComposerPayload> sent) {
        SessionPane pane = new SessionPane("Test");
        new Scene(new StackPane(pane), 900, 640);
        pane.setWorkspaceReady(true);
        SessionController controller = new SessionController(pane, tempDir);
        controller.setPromptSender(sent::add);
        holder[0] = controller;
        return pane;
    }

    /** 在输入框敲一条并按 Enter。 */
    private static void enter(SessionPane pane, String text) {
        pane.input().setText(text);
        // 默认键位为 Ctrl+Enter 发送（Enter 换行），测试跟随默认绑定。
        pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                false, true, false, false));
    }

    /** 正常回合结束：队首自动发出，顺序保持不变。 */
    @Test
    void completedTurnDrainsHead() throws Exception {
        fx(() -> {
            SessionController[] holder = new SessionController[1];
            List<ComposerPayload> sent = new ArrayList<>();
            SessionPane pane = newPane(holder, sent);
            SessionController controller = holder[0];
            try {
                enter(pane, "first");
                enter(pane, "second");
                assertEquals(1, controller.queuedEntries().size());
                assertEquals(1, sent.size());

                controller.onEvent(new AcpSessionService.Event.Completed("end_turn"));

                assertEquals(2, sent.size());
                assertEquals("second", sent.get(1).text());
                assertTrue(controller.queuedEntries().isEmpty());
                assertEquals(SessionState.RUNNING, pane.state(), "队列续发后进入新回合");
            } finally {
                controller.close();
            }
        });
    }

    /** Stop 后取消收尾：队列保留并暂停，点 Send queue 才继续。 */
    @Test
    void stopPausesQueueUntilResumed() throws Exception {
        fx(() -> {
            SessionController[] holder = new SessionController[1];
            List<ComposerPayload> sent = new ArrayList<>();
            SessionPane pane = newPane(holder, sent);
            SessionController controller = holder[0];
            try {
                enter(pane, "first");
                enter(pane, "second");

                controller.stop();
                controller.onEvent(new AcpSessionService.Event.Cancelled());

                assertEquals(1, controller.queuedEntries().size(), "Stop 不丢队列");
                assertEquals(1, sent.size(), "Stop 后不自动续发");
                assertEquals(SessionState.IDLE, pane.state());

                controller.resumeQueue();

                assertEquals(2, sent.size());
                assertEquals("second", sent.get(1).text());
                assertTrue(controller.queuedEntries().isEmpty());
            } finally {
                controller.close();
            }
        });
    }

    /** 队列「立即发送」：取消当前回合，终态后马上发所选条目，其余队列保留。 */
    @Test
    void forceQueuedCancelsCurrentTurnAndSendsSelected() throws Exception {
        fx(() -> {
            SessionController[] holder = new SessionController[1];
            List<ComposerPayload> sent = new ArrayList<>();
            SessionPane pane = newPane(holder, sent);
            SessionController controller = holder[0];
            try {
                enter(pane, "first");
                enter(pane, "second");
                enter(pane, "third");
                long thirdId = controller.queuedEntries().get(1).id();

                controller.forceQueued(thirdId);

                assertEquals(1, sent.size(), "取消确认前不启动新回合");
                assertEquals(1, controller.queuedEntries().size(), "只移除被插队的那条");
                assertEquals("second", controller.queuedEntries().get(0).payload().text());
                assertEquals(WorkbenchModel.AgentActivity.CANCELLING, pane.agentActivity());

                controller.onEvent(new AcpSessionService.Event.Cancelled());

                assertEquals(2, sent.size());
                assertEquals("third", sent.get(1).text(), "插队消息优先发出");
                assertEquals(1, controller.queuedEntries().size());
                assertEquals(SessionState.RUNNING, pane.state());

                controller.onEvent(new AcpSessionService.Event.Completed("end_turn"));

                assertEquals(3, sent.size());
                assertEquals("second", sent.get(2).text(), "其余队列按原顺序继续");
                assertTrue(controller.queuedEntries().isEmpty());
            } finally {
                controller.close();
            }
        });
    }

    /** 插队消息等待终态期间再次插队会被忽略，避免覆盖前一条导致丢失。 */
    @Test
    void secondForceIsIgnoredWhileFirstIsPending() throws Exception {
        fx(() -> {
            SessionController[] holder = new SessionController[1];
            List<ComposerPayload> sent = new ArrayList<>();
            SessionPane pane = newPane(holder, sent);
            SessionController controller = holder[0];
            try {
                enter(pane, "first");
                enter(pane, "second");
                enter(pane, "third");
                long secondId = controller.queuedEntries().get(0).id();
                long thirdId = controller.queuedEntries().get(1).id();

                controller.forceQueued(thirdId);
                controller.forceQueued(secondId);

                assertEquals(1, controller.queuedEntries().size(), "第二次插队不移除条目");
                assertEquals("second", controller.queuedEntries().get(0).payload().text());
                assertEquals(1, sent.size(), "仍然等第一条插队消息的终态");

                controller.onEvent(new AcpSessionService.Event.Cancelled());

                assertEquals(2, sent.size());
                assertEquals("third", sent.get(1).text());
                assertEquals(1, controller.queuedEntries().size());
            } finally {
                controller.close();
            }
        });
    }

    /** 失败暂停队列；手动发送成功一条后恢复，回合结束再发原队首。 */
    @Test
    void failurePausesQueueAndManualSendResumes() throws Exception {
        fx(() -> {
            SessionController[] holder = new SessionController[1];
            List<ComposerPayload> sent = new ArrayList<>();
            SessionPane pane = newPane(holder, sent);
            SessionController controller = holder[0];
            try {
                enter(pane, "first");
                enter(pane, "second");

                controller.onEvent(new AcpSessionService.Event.Failed(
                        com.fablecode.i18n.I18nKeys.ACP_ERROR_PROMPT, "boom"));
                assertEquals(1, controller.queuedEntries().size());
                assertEquals(SessionState.FAILED, pane.state());

                enter(pane, "third");
                assertEquals(2, sent.size(), "手动发送立即开始新回合");
                assertEquals("third", sent.get(1).text());
                assertEquals(1, controller.queuedEntries().size(), "恢复不丢弃原队列");

                controller.onEvent(new AcpSessionService.Event.Completed("end_turn"));

                assertEquals(3, sent.size());
                assertEquals("second", sent.get(2).text());
            } finally {
                controller.close();
            }
        });
    }

    /** 点队列条目：按 id 取出并放回输入框，队列里不再保留。 */
    @Test
    void editQueuedRestoresPayload() throws Exception {
        fx(() -> {
            SessionController[] holder = new SessionController[1];
            List<ComposerPayload> sent = new ArrayList<>();
            SessionPane pane = newPane(holder, sent);
            SessionController controller = holder[0];
            try {
                enter(pane, "first");
                enter(pane, "second");
                long id = controller.queuedEntries().get(0).id();

                controller.editQueued(id);

                assertTrue(controller.queuedEntries().isEmpty());
                assertEquals("second", pane.input().getText());
                assertEquals(1, sent.size());
            } finally {
                controller.close();
            }
        });
    }

    /** 第 11 条入队被拒绝，草稿留在输入框。 */
    @Test
    void queueLimitKeepsDraftInComposer() throws Exception {
        fx(() -> {
            SessionController[] holder = new SessionController[1];
            List<ComposerPayload> sent = new ArrayList<>();
            SessionPane pane = newPane(holder, sent);
            SessionController controller = holder[0];
            try {
                enter(pane, "first");
                for (int i = 0; i < ComposerQueue.MAX_SIZE; i++) {
                    enter(pane, "queued " + i);
                }
                assertEquals(ComposerQueue.MAX_SIZE, controller.queuedEntries().size());

                enter(pane, "overflow");

                assertEquals(ComposerQueue.MAX_SIZE, controller.queuedEntries().size());
                assertEquals("overflow", pane.input().getText(), "被拒绝的草稿不能丢");
            } finally {
                controller.close();
            }
        });
    }

    /** 自动续发前文件已失效：留在队首并暂停，不把死链接发给 Agent。 */
    @Test
    void missingAttachmentPausesAutoSend() throws Exception {
        Path file = Files.writeString(tempDir.resolve("notes.txt"), "hello");
        fx(() -> {
            SessionController[] holder = new SessionController[1];
            List<ComposerPayload> sent = new ArrayList<>();
            SessionPane pane = newPane(holder, sent);
            SessionController controller = holder[0];
            try {
                enter(pane, "first");
                pane.previewPendingFiles(List.of(FileAttachment.of(file, tempDir)));
                enter(pane, "second");
                assertEquals(1, controller.queuedEntries().size());
                try {
                    Files.delete(file);
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }

                controller.onEvent(new AcpSessionService.Event.Completed("end_turn"));

                assertEquals(1, sent.size(), "失效附件不应自动发出");
                assertEquals(1, controller.queuedEntries().size());
                assertEquals(SessionState.IDLE, pane.state());
            } finally {
                controller.close();
            }
        });
    }
}
