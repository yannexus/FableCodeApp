package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 空工作区时只禁用发送并说明原因，不能允许在没有 cwd 的情况下发送；
 * 输入区保持常规外观与可编辑状态，避免 borderless TextArea 的禁用底色和 composer 外壳出现断层。
 */
class SessionComposerWorkspaceTest {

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

    /** 按文案找输入器里的发送按钮。 */
    private static Button findSend(SessionPane pane) {
        String label = I18n.get(I18nKeys.UI_CHAT_SEND);
        for (Node node : pane.lookupAll(".f-button")) {
            if (node instanceof Button button && label.equals(button.getText())) {
                return button;
            }
        }
        throw new AssertionError("send button not found");
    }

    /** 没有工作区时提示先打开文件夹、只禁用 Send；选定后恢复常规提示并允许发送。 */
    @Test
    void workspaceReadyTogglesComposerState() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            new Scene(root, 900, 640);
            root.applyCss();
            root.layout();

            pane.setWorkspaceReady(false);
            assertFalse(pane.isWorkspaceReady());
            Label hint = (Label) pane.lookup(".fx-composer-hint");
            assertEquals("", hint.getText(),
                "no-workspace hint should not repeat the input placeholder");

            // 输入框不能套禁用样式，否则内层凹陷底色会和 composer 外壳形成断层。
            TextArea input = (TextArea) pane.lookup(".f-text-area");
            assertFalse(input.isDisabled(), "input should not be disabled in an empty workspace");
            assertTrue(input.isEditable(), "input should still be editable in an empty workspace");
            // 输入草稿后 Send 仍必须禁用：没有工作区就没有 ACP 会话和 cwd。
            input.setText("draft");
            assertTrue(findSend(pane).isDisabled(), "Send should be disabled in an empty workspace");

            pane.setWorkspaceReady(true);
            assertTrue(pane.isWorkspaceReady());
            assertEquals("", hint.getText(), "idle state should no longer show shortcut hints in the action bar");
            Button send = findSend(pane);
            Tooltip tooltip = send.getTooltip();
            assertNotNull(tooltip, "Send should host the shortcut hint");
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_HINT_IDLE), tooltip.getText());
            assertFalse(send.isDisabled(), "Send should be enabled when a workspace is open and a draft exists");
        });
    }
}
