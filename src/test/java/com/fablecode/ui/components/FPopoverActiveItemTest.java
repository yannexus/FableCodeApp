package com.fablecode.ui.components;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 浮层菜单展开时不能默认高亮第一项（原型只有键盘导航才出现 .is-active）。
 */
class FPopoverActiveItemTest {

    /** 当前行伪类。 */
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active-item");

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

    /** 展开后没有当前行；按一次下方向键才出现，且只有一行。 */
    @Test
    void showsWithoutActiveItemUntilKeyboardNavigation() throws Exception {
        fx(() -> {
            StackPane root = new StackPane();
            Scene scene = new Scene(root, 800, 600);
            Button trigger = new Button("anchor");
            root.getChildren().add(trigger);
            root.applyCss();
            root.layout();

            FPopover popover = new FPopover();
            popover.attach(trigger, FPopover.Placement.BELOW);
            popover.addItem("Open folder…");
            popover.addItem("Recent");
            popover.toggle();
            root.applyCss();
            root.layout();

            assertFalse(popover.items().isEmpty(), "菜单应有条目");
            for (PopoverItem item : popover.items()) {
                assertFalse(item.getPseudoClassStates().contains(ACTIVE),
                    "展开时不应预选任何菜单行");
            }

            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN,
                false, false, false, false));
            long active = popover.items().stream()
                .filter(item -> item.getPseudoClassStates().contains(ACTIVE))
                .count();
            assertEquals(1, active, "按下方向键后应只有一行高亮");
            assertTrue(popover.items().get(0).getPseudoClassStates().contains(ACTIVE),
                "第一次按下应高亮第一行");

            popover.dispose();
        });
    }

    /** 最窄浮层里菜单行不能比内容区宽，否则悬停底色左右留白不对称。 */
    @Test
    void itemsNeverOverflowNarrowPopover() throws Exception {
        fx(() -> {
            StackPane root = new StackPane();
            new Scene(root, 800, 600);
            Button trigger = new Button("anchor");
            root.getChildren().add(trigger);
            root.applyCss();
            root.layout();

            FPopover popover = new FPopover();
            popover.attach(trigger, FPopover.Placement.BELOW).width(180);
            popover.addItem("All channels");
            popover.addItem("agent-stderr");
            popover.toggle();
            root.applyCss();
            root.layout();

            javafx.scene.layout.Region body =
                (javafx.scene.layout.Region) popover.card().lookup(".f-popover-body");
            assertNotNull(body, "浮层应有内容区");
            for (PopoverItem item : popover.items()) {
                assertTrue(item.getWidth() <= body.getWidth() + 0.5,
                    "菜单行宽 " + item.getWidth() + " 超出内容区 " + body.getWidth());
            }
            popover.dispose();
        });
    }
}
