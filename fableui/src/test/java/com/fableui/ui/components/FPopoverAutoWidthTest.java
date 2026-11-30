package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 浮层自动宽度：由菜单行决定，标题行不撑宽，超长菜单行封顶。
 */
class FPopoverAutoWidthTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /** 建一个已布局的场景与触发按钮。 */
    private static StackPane mount() {
        StackPane root = new StackPane();
        new Scene(root, 800, 600);
        root.getChildren().add(new Button("anchor"));
        root.applyCss();
        root.layout();
        return root;
    }

    /** 标题很长时，卡片宽度仍按短菜单行取最小宽，而不是被标题撑开。 */
    @Test
    void titleDoesNotStretchAutoWidth() throws Exception {
        FxTestHarness.run(() -> {
            StackPane root = mount();
            Button trigger = (Button) root.getChildren().get(0);
            FPopover popover = new FPopover();
            popover.attach(trigger, FPopover.Placement.BELOW);
            popover.addTitle("a very long session title that should be truncated instead of widening the menu");
            popover.addItem("Copy path");
            popover.toggle();
            root.applyCss();
            root.layout();

            assertEquals(180, popover.card().getWidth(), 0.5,
                "short item rows should keep the minimum width even when the title is long");
            popover.dispose();
        });
    }

    /** 菜单行超长时宽度封顶，而不是无限变宽。 */
    @Test
    void longItemCapsAtMaxWidth() throws Exception {
        FxTestHarness.run(() -> {
            StackPane root = mount();
            Button trigger = (Button) root.getChildren().get(0);
            FPopover popover = new FPopover();
            popover.attach(trigger, FPopover.Placement.BELOW);
            popover.addItem("x".repeat(200));
            popover.toggle();
            root.applyCss();
            root.layout();

            assertEquals(360, popover.card().getWidth(), 0.5,
                "auto width must be capped at the maximum width");
            popover.dispose();
        });
    }
}
