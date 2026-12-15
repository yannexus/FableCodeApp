package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.event.Event;
import javafx.scene.control.Button;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 同伴浮层：列表浮层上叠一行右键菜单时，按菜单里的项不能把列表先关掉。
 */
class FPopoverCompanionTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /** 左键按下事件（用于触发场景级的外部按下探测）。 */
    private static MouseEvent press() {
        return new MouseEvent(MouseEvent.MOUSE_PRESSED, 4, 4, 4, 4, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    /** 声明了同伴：按菜单里的行只关菜单、不关列表。 */
    @Test
    void pressInsideCompanionKeepsHostOpen() throws Exception {
        FxTestHarness.run(() -> {
            Pane root = new Pane();
            FxTestHarness.scene(root, 800, 600);
            Button trigger = anchor(root, 300, 200);

            FPopover list = new FPopover();
            list.attach(trigger).width(240);
            list.addItem("main");
            FPopover menu = new FPopover().group("companion-test");
            menu.addItem("Delete branch");
            list.companion(menu);

            list.show(trigger);
            assertTrue(list.isShowing());
            menu.showAt(trigger, 320, 260);
            assertTrue(menu.isShowing());
            assertTrue(list.isShowing(), "菜单展开时列表不能跟着收起");

            PopoverItem item = menu.items().get(0);
            Event.fireEvent(item, press());

            assertTrue(list.isShowing(), "按菜单项时列表必须留着（同伴关系）");
            list.dispose();
            menu.dispose();
        });
    }

    /** 没声明同伴：同样的按下会把列表收掉（对照组，防止测试永远通过）。 */
    @Test
    void pressInsidePlainPopoverClosesHost() throws Exception {
        FxTestHarness.run(() -> {
            Pane root = new Pane();
            FxTestHarness.scene(root, 800, 600);
            Button trigger = anchor(root, 300, 200);

            FPopover list = new FPopover();
            list.attach(trigger).width(240);
            list.addItem("main");
            FPopover menu = new FPopover().group("companion-control");
            menu.addItem("Delete branch");

            list.show(trigger);
            menu.showAt(trigger, 320, 260);
            assertTrue(list.isShowing());
            assertTrue(menu.isShowing());

            Event.fireEvent(menu.items().get(0), press());

            assertFalse(list.isShowing(), "没有同伴关系时，外部按下应照旧收起");
            list.dispose();
            menu.dispose();
        });
    }

    /** 在指定位置放一个固定尺寸的触发按钮。 */
    private static Button anchor(Pane root, double x, double y) {
        Button trigger = new Button("anchor");
        trigger.setLayoutX(x);
        trigger.setLayoutY(y);
        trigger.setPrefSize(120, 28);
        root.getChildren().add(trigger);
        root.applyCss();
        root.layout();
        return trigger;
    }
}
