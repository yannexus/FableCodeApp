package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
        FxTestHarness.startFx();
    }

    /** 展开后没有当前行；按一次下方向键才出现，且只有一行。 */
    @Test
    void showsWithoutActiveItemUntilKeyboardNavigation() throws Exception {
        FxTestHarness.run(() -> {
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

            assertFalse(popover.items().isEmpty(), "menu should have entries");
            for (PopoverItem item : popover.items()) {
                assertFalse(item.getPseudoClassStates().contains(ACTIVE),
                    "should not preselect any menu row when expanded");
            }

            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN,
                false, false, false, false));
            long active = popover.items().stream()
                .filter(item -> item.getPseudoClassStates().contains(ACTIVE))
                .count();
            assertEquals(1, active, "pressing the down key should highlight only one row");
            assertTrue(popover.items().get(0).getPseudoClassStates().contains(ACTIVE),
                "first press should highlight the first row");

            popover.dispose();
        });
    }

    /** 带修饰键的 Enter 不触发当前行（宿主用它做发送快捷键，不能被菜单吞掉）。 */
    @Test
    void modifiedEnterDoesNotActivateHighlightedRow() throws Exception {
        FxTestHarness.run(() -> {
            StackPane root = new StackPane();
            Scene scene = new Scene(root, 800, 600);
            Button trigger = new Button("anchor");
            root.getChildren().add(trigger);
            root.applyCss();
            root.layout();

            java.util.concurrent.atomic.AtomicInteger fired = new java.util.concurrent.atomic.AtomicInteger();
            FPopover popover = new FPopover();
            popover.attach(trigger, FPopover.Placement.BELOW);
            PopoverItem item = new PopoverItem("compact");
            item.setOnAction(event -> fired.incrementAndGet());
            popover.addItem(item);
            popover.toggle();
            root.applyCss();
            root.layout();

            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN,
                false, false, false, false));
            assertTrue(item.getPseudoClassStates().contains(ACTIVE));
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                false, true, false, false));
            assertEquals(0, fired.get(), "Ctrl+Enter should pass through to the host");
            assertTrue(popover.isShowing(), "the menu should stay open when the shortcut is not menu input");

            popover.dispose();
        });
    }

    /** 展开期间整表替换内容：保持展开，旧高亮清掉，Enter 不会触发已移除的行。 */
    @Test
    void refreshLayoutAfterContentReplacementKeepsShowingAndDropsStaleActiveItem() throws Exception {
        FxTestHarness.run(() -> {
            StackPane root = new StackPane();
            Scene scene = new Scene(root, 800, 600);
            Button trigger = new Button("anchor");
            root.getChildren().add(trigger);
            root.applyCss();
            root.layout();

            FPopover popover = new FPopover();
            popover.attach(trigger, FPopover.Placement.BELOW);
            popover.addItem("compact");
            popover.toggle();
            root.applyCss();
            root.layout();

            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN,
                false, false, false, false));
            assertTrue(popover.items().get(0).getPseudoClassStates().contains(ACTIVE),
                "first row should be highlighted before the content is replaced");

            java.util.concurrent.atomic.AtomicInteger fired = new java.util.concurrent.atomic.AtomicInteger();
            popover.clear();
            PopoverItem init = new PopoverItem("init");
            init.setOnAction(event -> fired.incrementAndGet());
            popover.addItem(init);
            popover.refreshLayout();
            root.applyCss();
            root.layout();

            assertTrue(popover.isShowing(), "refreshLayout must not collapse the popover");
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                false, false, false, false));
            assertEquals(0, fired.get(), "the removed row must not fire after its content is gone");

            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN,
                false, false, false, false));
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                false, false, false, false));
            assertEquals(1, fired.get(), "keyboard navigation should target the new rows only");

            popover.dispose();
        });
    }

    /** 最窄浮层里菜单行不能比内容区宽，否则悬停底色左右留白不对称。 */
    @Test
    void itemsNeverOverflowNarrowPopover() throws Exception {
        FxTestHarness.run(() -> {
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
            assertNotNull(body, "popover should have a content area");
            for (PopoverItem item : popover.items()) {
                assertTrue(item.getWidth() <= body.getWidth() + 0.5,
                    "menu row width " + item.getWidth() + " exceeds content area " + body.getWidth());
            }
            popover.dispose();
        });
    }

    /** 带前置图标的标题渲染成「图标在左、文字在右」的标题行。 */
    @Test
    void titleWithIconBuildsAlignedRow() throws Exception {
        FxTestHarness.run(() -> {
            StackPane root = new StackPane();
            new Scene(root, 800, 600);

            FPopover popover = new FPopover();
            Label icon = new Label("i");
            popover.addTitle("Details", icon);

            Node last = ((javafx.scene.layout.VBox) popover.card().lookup(".f-popover-header"))
                .getChildren().getLast();
            assertTrue(last instanceof HBox, "title should be wrapped in a row");
            HBox row = (HBox) last;
            assertTrue(row.getStyleClass().contains("f-popover-title-row"),
                "row should carry the title-row style class");
            assertEquals(2, row.getChildren().size(), "row should hold icon and label");
            assertSame(icon, row.getChildren().get(0), "icon should be the exact first child");
            Node title = row.getChildren().get(1);
            assertTrue(title instanceof Label, "second child should be a label");
            assertTrue(title.getStyleClass().contains("f-popover-title"),
                "second child should carry the title style class");
        });
    }
}
