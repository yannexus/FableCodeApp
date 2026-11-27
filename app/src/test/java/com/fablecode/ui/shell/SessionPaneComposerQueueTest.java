package com.fablecode.ui.shell;

import com.fablecode.attachment.ComposerPayload;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.FButton;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 输入器队列 UI：忙碌时 Queue + Stop、Enter 入队、删除 / 取回编辑与满额禁用。 */
class SessionPaneComposerQueueTest {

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

    /** 建一个可发送的会话页。 */
    private static SessionPane readyPane() {
        SessionPane pane = new SessionPane("Test");
        new Scene(new StackPane(pane), 900, 640);
        pane.setWorkspaceReady(true);
        return pane;
    }

    /** 运行中且有草稿：Queue 与 Stop 并排，Send 隐藏；Enter 走入队而不是发送。 */
    @Test
    void runningShowsQueueAndStopAndEnterQueues() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            AtomicReference<ComposerPayload> sent = new AtomicReference<>();
            AtomicReference<ComposerPayload> queued = new AtomicReference<>();
            pane.setOnSend(sent::set);
            pane.setOnQueue(payload -> {
                queued.set(payload);
                return true;
            });
            pane.setState(SessionState.RUNNING);

            pane.input().setText("next step");

            FButton send = (FButton) pane.lookup(".fx-composer-send");
            FButton stop = (FButton) pane.lookup(".fx-composer-stop");
            FButton queue = (FButton) pane.lookup(".fx-composer-queue-button");
            assertNotNull(send);
            assertNotNull(stop);
            assertNotNull(queue);
            assertFalse(send.isVisible(), "运行中不显示 Send");
            assertTrue(stop.isVisible(), "运行中始终显示 Stop");
            assertTrue(queue.isVisible(), "有草稿时显示 Queue");

            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false));

            assertNull(sent.get(), "运行中 Enter 不应直接发送");
            assertNotNull(queued.get());
            assertEquals("next step", queued.get().text());
            assertEquals("", pane.input().getText(), "入队成功后清空草稿");
        });
    }

    /** 运行中即使草稿为空也保留 Queue（禁用），有内容后启用，不随输入闪现。 */
    @Test
    void runningKeepsQueueVisibleWhenDraftIsEmpty() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            pane.setState(SessionState.RUNNING);

            FButton queue = (FButton) pane.lookup(".fx-composer-queue-button");
            assertNotNull(queue);
            assertTrue(queue.isVisible(), "运行中 Queue 始终可见");
            assertTrue(queue.isDisable(), "没有草稿时 Queue 禁用");
            assertTrue(((FButton) pane.lookup(".fx-composer-stop")).isVisible(),
                    "Queue 与 Stop 并排");

            pane.input().setText("draft");
            assertTrue(queue.isVisible());
            assertFalse(queue.isDisable(), "有草稿后 Queue 启用");

            pane.input().setText("");
            assertTrue(queue.isVisible(), "清空草稿后 Queue 不隐藏");
            assertTrue(queue.isDisable());
        });
    }

    /** 空闲时只显示 Send，Enter 直接发送。 */
    @Test
    void idleShowsOnlySend() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            AtomicReference<ComposerPayload> sent = new AtomicReference<>();
            pane.setOnSend(sent::set);
            pane.setState(SessionState.IDLE);

            pane.input().setText("hello");

            assertTrue(((FButton) pane.lookup(".fx-composer-send")).isVisible());
            assertFalse(((FButton) pane.lookup(".fx-composer-stop")).isVisible());
            assertFalse(((FButton) pane.lookup(".fx-composer-queue-button")).isVisible());

            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false));
            assertNotNull(sent.get());
            assertEquals("hello", sent.get().text());
        });
    }

    /** 队列条显示行数、标题与附件计数；暂停时出现 Send queue。 */
    @Test
    void queueStripShowsRowsAndPausedAction() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            pane.setQueuedPrompts(List.of(
                    new SessionPane.QueuedPrompt(1, "first queued", 0, 0),
                    new SessionPane.QueuedPrompt(2, "second queued", 1, 2)), true, false);
            pane.applyCss();
            pane.layout();

            Node panel = pane.lookup(".fx-composer-queue");
            assertNotNull(panel);
            assertTrue(panel.isVisible());
            assertEquals(2, pane.lookupAll(".fx-composer-queue-row").size());
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_TITLE, 2),
                    ((Label) pane.lookup(".fx-composer-queue-title")).getText());
            List<Node> visibleActions = pane.lookupAll(".fx-composer-queue-action").stream()
                    .filter(Node::isVisible).toList();
            assertTrue(visibleActions.stream().anyMatch(node -> node instanceof FButton button
                    && I18n.get(I18nKeys.UI_COMPOSER_QUEUE_SEND).equals(button.getText())),
                    "暂停时显示 Send queue");

            pane.setQueuedPrompts(List.of(
                    new SessionPane.QueuedPrompt(1, "first queued", 0, 0)), false, false);
            pane.applyCss();
            pane.layout();
            assertFalse(pane.lookupAll(".fx-composer-queue-action").stream()
                    .filter(Node::isVisible)
                    .anyMatch(node -> node instanceof FButton button
                            && I18n.get(I18nKeys.UI_COMPOSER_QUEUE_SEND).equals(button.getText())),
                    "未暂停时隐藏 Send queue");

            pane.setQueuedPrompts(List.of(), false, false);
            assertFalse(panel.isVisible(), "清空后整条收起");
        });
    }

    /** 删除按钮按 id 回调；整行点击按 id 取回编辑。 */
    @Test
    void removeAndRowClickUseEntryId() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            AtomicLong removed = new AtomicLong();
            AtomicLong edited = new AtomicLong();
            pane.setOnQueueRemove(removed::set);
            pane.setOnQueueEdit(edited::set);
            pane.setQueuedPrompts(List.of(
                    new SessionPane.QueuedPrompt(42, "only queued", 0, 0)), false, false);
            pane.applyCss();
            pane.layout();

            FButton remove = (FButton) pane.lookup(".fx-composer-queue-remove");
            assertNotNull(remove);
            remove.fire();
            assertEquals(42, removed.get());

            Node row = pane.lookup(".fx-composer-queue-row");
            assertNotNull(row);
            row.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                    MouseButton.PRIMARY, 1, false, false, false, false,
                    true, false, false, true, false, false, null));
            assertEquals(42, edited.get());
        });
    }

    /** 立即发送按钮按 id 回调，不冒泡成整行取回编辑。 */
    @Test
    void forceButtonUsesEntryIdWithoutEditing() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            AtomicLong forced = new AtomicLong();
            AtomicLong edited = new AtomicLong();
            pane.setOnQueueForce(forced::set);
            pane.setOnQueueEdit(edited::set);
            pane.setQueuedPrompts(List.of(
                    new SessionPane.QueuedPrompt(7, "send me now", 0, 0)), false, false);
            pane.applyCss();
            pane.layout();

            FButton force = (FButton) pane.lookup(".fx-composer-queue-force");
            assertNotNull(force);
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_FORCE), force.getAccessibleText());
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_FORCE),
                    force.getTooltip().getText());
            force.fire();

            assertEquals(7, forced.get());
            assertEquals(0, edited.get(), "立即发送不能同时触发取回编辑");
        });
    }

    /** 队列已满时 Queue 按钮禁用，并给出满额 tooltip。 */
    @Test
    void fullQueueDisablesQueueButton() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            pane.setState(SessionState.RUNNING);
            pane.input().setText("still typing");
            pane.setQueuedPrompts(List.of(
                    new SessionPane.QueuedPrompt(1, "queued", 0, 0)), false, true);

            FButton queue = (FButton) pane.lookup(".fx-composer-queue-button");
            assertNotNull(queue);
            assertTrue(queue.isVisible());
            assertTrue(queue.isDisable());
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_FULL),
                    queue.getAccessibleText());
        });
    }

    /** 取回队列载荷：追加到已有草稿并保留分隔。 */
    @Test
    void restoreToComposerAppendsWithBlankLine() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            pane.input().setText("draft");

            pane.restoreToComposer(new ComposerPayload("restored", List.of()));

            assertEquals("draft\n\nrestored", pane.input().getText());
        });
    }
}
