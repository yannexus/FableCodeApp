package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.PopoverItem;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 输入器斜杠命令建议：只在草稿是一个以 {@code /} 开头的命令 token 时出现，
 * 数据来自 ACP {@code available_commands_update}，选中后只替换草稿文本。
 */
class SessionComposerCommandMenuTest {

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
    }

    /** 输入 / 后展开、按前缀过滤；下方向键 + Enter 选中后替换成 /命令加空格。 */
    @Test
    void slashMenuFiltersAndInsertsAgentCommand() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 900, 640);
            root.applyCss();
            root.layout();

            pane.setAvailableCommands(List.of(
                new AcpSessionService.SessionCommand("compact", "Compress the conversation", ""),
                new AcpSessionService.SessionCommand("init", "Create AGENTS.md", "")));

            TextArea input = (TextArea) pane.lookup(".f-text-area");
            assertNotNull(input);

            type(input, "/");
            FPopover menu = (FPopover) root.lookup(".f-popover-layer");
            assertNotNull(menu, "typing a bare slash should open the command menu");
            assertTrue(menu.isShowing());
            assertEquals(2, menu.items().size(), "all agent commands should be listed after /");

            // 输入器贴底时菜单翻到上方，但水平必须跟输入器边框左缘对齐，而不是整列宽的 wrap。
            javafx.scene.Node composer = pane.lookup(".fx-composer");
            assertNotNull(composer);
            double composerLeft = composer.localToScene(0, 0).getX();
            assertEquals(composerLeft, menu.getLayoutX(), 0.5,
                "menu should align with the composer border's left edge");
            assertTrue(menu.getLayoutY() < composer.localToScene(0, 0).getY(),
                "with no room below the composer, the menu should flip above");

            type(input, "/c");
            assertTrue(menu.isShowing());
            assertEquals(1, menu.items().size(), "prefix filter should keep only compact");
            assertEquals("/compact", itemTitle(menu.items().get(0)));

            type(input, "/zzz");
            assertFalse(menu.isShowing(), "no match should close the menu");

            type(input, "/c");
            assertTrue(menu.isShowing());
            Event.fireEvent(scene, key(KeyCode.DOWN));
            Event.fireEvent(scene, key(KeyCode.ENTER));
            assertEquals("/compact ", input.getText(),
                "keyboard selection should replace the command token and leave a trailing space");
            assertFalse(menu.isShowing(), "selecting a command should close the menu");
            assertEquals(input.getLength(), input.getCaretPosition(),
                "caret should stay at the end so the user can type arguments");

            pane.dispose();
        });
    }

    /** 正文里的路径、命令名后的空格都不触发；Esc 只收菜单，不改草稿。 */
    @Test
    void menuOnlyTriggersForABareCommandToken() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            Scene scene = new Scene(root, 900, 640);
            root.applyCss();
            root.layout();
            pane.setAvailableCommands(List.of(
                new AcpSessionService.SessionCommand("compact", "Compress the conversation", "")));

            TextArea input = (TextArea) pane.lookup(".f-text-area");
            type(input, "/");
            FPopover menu = (FPopover) root.lookup(".f-popover-layer");
            assertNotNull(menu);
            assertTrue(menu.isShowing());

            type(input, "please /c");
            assertFalse(menu.isShowing(), "a slash inside normal text must not open the menu");

            type(input, "/compact ");
            assertFalse(menu.isShowing(), "typing arguments after the command closes the menu");

            type(input, "/c");
            assertTrue(menu.isShowing());
            input.positionCaret(1);
            assertFalse(menu.isShowing(),
                "moving the caret out of the end of the command token should hide the menu");
            input.positionCaret(input.getLength());
            assertTrue(menu.isShowing(), "returning the caret to the end should show suggestions again");
            Event.fireEvent(scene, key(KeyCode.ESCAPE));
            assertFalse(menu.isShowing(), "Esc should dismiss the menu");
            assertEquals("/c", input.getText(), "Esc must not rewrite the draft");

            pane.dispose();
        });
    }

    /** Agent 撤回命令（空列表）时，已经展开的菜单立即收起。 */
    @Test
    void clearingCommandsClosesOpenMenu() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            new Scene(root, 900, 640);
            root.applyCss();
            root.layout();
            pane.setAvailableCommands(List.of(
                new AcpSessionService.SessionCommand("compact", "Compress the conversation", "")));

            TextArea input = (TextArea) pane.lookup(".f-text-area");
            type(input, "/");
            FPopover menu = (FPopover) root.lookup(".f-popover-layer");
            assertNotNull(menu);
            assertTrue(menu.isShowing());

            pane.setAvailableCommands(List.of());
            assertFalse(menu.isShowing(), "an empty command list should remove the menu");

            pane.dispose();
        });
    }

    /** 点进输入框定位光标会收起菜单，但下一次输入必须能重新展开（不能被当成主动关闭）。 */
    @Test
    void clickingComposerThenTypingReopensMenu() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            new Scene(root, 900, 640);
            root.applyCss();
            root.layout();
            pane.setAvailableCommands(List.of(
                new AcpSessionService.SessionCommand("compact", "Compress the conversation", ""),
                new AcpSessionService.SessionCommand("init", "Create AGENTS.md", "")));

            TextArea input = (TextArea) pane.lookup(".f-text-area");
            type(input, "/");
            FPopover menu = (FPopover) root.lookup(".f-popover-layer");
            assertNotNull(menu);
            assertTrue(menu.isShowing());

            Event.fireEvent(input, new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false,
                false, false, true, new PickResult(input, 0, 0)));
            assertFalse(menu.isShowing(), "clicking inside the composer should dismiss the menu");

            type(input, "/i");
            assertTrue(menu.isShowing(), "the next edit should reopen the menu");
            assertEquals(1, menu.items().size());

            pane.dispose();
        });
    }

    /** 构造一个无修饰键的按下事件。 */
    private static KeyEvent key(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false);
    }

    /** 模拟用户在末尾输入：setText 会把光标放到 0，触发条件要求光标在 token 末尾。 */
    private static void type(TextArea input, String text) {
        input.setText(text);
        input.positionCaret(input.getLength());
    }

    /** 菜单行的标题在内部 Label 上（Button 本体走 GRAPHIC_ONLY）。 */
    private static String itemTitle(PopoverItem item) {
        Label title = (Label) item.lookup(".f-popover-item-title");
        return title == null ? "" : title.getText();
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
