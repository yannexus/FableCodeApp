package com.fablecode.ui.shell;

import com.fablecode.attachment.ComposerPayload;
import com.fablecode.ui.conversation.ChatMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话消息动作菜单：
 *
 * <ul>
 *   <li>用户消息：菜单含 Resend / Quote；Agent 消息只含 Quote；</li>
 *   <li>Quote 把整条消息按 Markdown 引用块插入输入框；</li>
 *   <li>消息右键同样能打开该菜单；</li>
 *   <li>Resend 重新提交原用户消息载荷。</li>
 * </ul>
 */
class SessionMessageActionsTest {

    /** 初始化 JavaFX，不显示真实窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    /** 用户消息可引用 / 再次发送，Agent 消息可引用；引用以卡片展示，发送时拼成 Markdown 引用块。 */
    @Test
    void messageMenusQuoteAndResend() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            Stage stage = show(root);
            pane.setWorkspaceReady(true);
            ChatMessage user = ChatMessage.user("first line\nsecond line", "10:00");
            ChatMessage agent = ChatMessage.agent("agent **reply**", "10:01");
            pane.conversation().setItems(List.of(user, agent));
            layout(root);

            AtomicReference<ComposerPayload> sent = new AtomicReference<>();
            pane.setOnSend(sent::set);

            Button userMenu = menuButton(root, "f-message-user");
            userMenu.fire();
            layout(root);
            assertEquals(List.of("Resend", "Quote"), titles(root));

            fireItem(root, "Quote");
            layout(root);
            assertEquals("", pane.input().getText(), "引用不应把裸 Markdown 塞进输入框");
            assertEquals(1, root.lookupAll(".fx-composer-quote").size());
            assertEquals("first line second line", quoteTexts(root).get(0));
            assertEquals(pane.input().getLength(), pane.input().getCaretPosition());

            // 引用卡片与回复一起发送：引用块在前，正文接在后面。
            pane.input().setText("draft");
            fireSend(root);
            layout(root);
            assertNotNull(sent.get(), "发送应提交引用与回复");
            assertEquals("> first line\n> second line\n\ndraft", sent.get().text());
            assertTrue(root.lookupAll(".fx-composer-quote").isEmpty(), "发送后引用卡片应清空");
            assertEquals("", pane.input().getText(), "发送后草稿应清空");

            // Agent 消息同样可引用。
            Button agentMenu = menuButton(root, "f-message-assistant");
            agentMenu.fire();
            layout(root);
            assertEquals(List.of("Quote"), titles(root));
            fireItem(root, "Quote");
            layout(root);
            assertEquals("", pane.input().getText());
            assertEquals(1, root.lookupAll(".fx-composer-quote").size());
            assertEquals("agent **reply**", quoteTexts(root).get(0));

            // 再次发送：直接提交原用户消息文本，不经过输入框草稿，也不动当前引用卡片。
            userMenu.fire();
            layout(root);
            fireItem(root, "Resend");
            layout(root);
            assertNotNull(sent.get(), "Resend 应触发发送");
            assertEquals("first line\nsecond line", sent.get().text());
            assertEquals(1, root.lookupAll(".fx-composer-quote").size(),
                "Resend 不应改动当前引用卡片");
            pane.input().setText("still typing");

            // 引用卡片可单独移除，不影响输入框正文。
            Node remove = root.lookup(".fx-composer-quote-remove");
            assertNotNull(remove);
            assertTrue(remove instanceof Button);
            ((Button) remove).fire();
            layout(root);
            assertTrue(root.lookupAll(".fx-composer-quote").isEmpty(), "移除后引用卡片消失");
            assertEquals("still typing", pane.input().getText(), "移除引用不应清空正文");

            stage.hide();
        });
    }

    /** 排队消息取回输入器时，前导 Markdown 引用块还原成引用卡片，正文回填输入框。 */
    @Test
    void restoreQueuedPromptRestoresQuoteCard() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            Stage stage = show(root);
            pane.restoreToComposer(new ComposerPayload(
                "> quoted line one\n> quoted line two\n\nfollow-up text", List.of(), List.of()));
            layout(root);
            assertEquals(1, root.lookupAll(".fx-composer-quote").size());
            assertEquals("quoted line one quoted line two", quoteTexts(root).get(0));
            assertEquals("follow-up text", pane.input().getText());
            stage.hide();
        });
    }

    /** 直接右击消息区域也能弹出消息动作菜单，不要求先点「…」。 */
    @Test
    void rightClickMessageOpensMenu() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            Stage stage = show(root);
            pane.conversation().setItems(List.of(ChatMessage.user("right click me", "10:00")));
            layout(root);

            Node message = root.lookup(".f-message-user");
            assertNotNull(message);
            message.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                0, 0, 0, 0, false, null));
            layout(root);
            assertEquals(List.of("Resend", "Quote"), titles(root));
            fireItem(root, "Quote");
            layout(root);
            assertEquals("", pane.input().getText());
            assertEquals(1, root.lookupAll(".fx-composer-quote").size());
            assertEquals("right click me", quoteTexts(root).get(0));
            stage.hide();
        });
    }

    /** 打开一个离屏窗口。 */
    private static Stage show(StackPane root) {
        Scene scene = new Scene(root, 900, 640);
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        return stage;
    }

    /** 找到指定角色消息身份行里的「…」按钮。 */
    private static Button menuButton(StackPane root, String messageClass) {
        Node message = root.lookup("." + messageClass);
        assertNotNull(message);
        Node button = message.lookup(".f-message-menu");
        assertNotNull(button);
        assertTrue(button instanceof Button);
        return (Button) button;
    }

    /** 当前引用卡片摘要文本，按卡片顺序返回。 */
    private static List<String> quoteTexts(StackPane root) {
        List<String> result = new ArrayList<>();
        for (Node card : root.lookupAll(".fx-composer-quote")) {
            Node label = card.lookup(".fx-composer-quote-text");
            if (label instanceof Label text) {
                result.add(text.getText());
            }
        }
        return result;
    }

    /** 点击输入器发送按钮。 */
    private static void fireSend(StackPane root) {
        Node send = root.lookup(".fx-composer-send");
        assertNotNull(send);
        assertTrue(send instanceof Button);
        ((Button) send).fire();
    }

    /** 当前浮层菜单项标题。 */
    private static List<String> titles(StackPane root) {
        List<String> result = new ArrayList<>();
        for (Node item : root.lookupAll(".f-popover-item")) {
            Node label = item.lookup(".f-popover-item-title");
            if (label instanceof Label text) {
                result.add(text.getText());
            }
        }
        return result;
    }

    /** 按标题点击菜单项。 */
    private static void fireItem(StackPane root, String title) {
        for (Node item : root.lookupAll(".f-popover-item")) {
            Node label = item.lookup(".f-popover-item-title");
            if (label instanceof Label text && text.getText().contains(title)) {
                item.fireEvent(new javafx.event.ActionEvent(item, item));
                return;
            }
        }
        throw new IllegalStateException("menu item not found: " + title);
    }

    /** 重新跑 CSS 与布局。 */
    private static void layout(StackPane root) {
        root.applyCss();
        root.layout();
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
}