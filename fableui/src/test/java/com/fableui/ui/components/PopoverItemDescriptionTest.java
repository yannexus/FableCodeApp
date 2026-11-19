package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import java.util.List;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 浮层描述必须使用实际文字列宽度，并随可选侧边内容与浮层宽度重排。 */
class PopoverItemDescriptionTest {

    /** 初始化 JavaFX，不创建真实窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /** 无图标行不为不存在的侧边内容保留宽度，长描述完整参与行高。 */
    @Test
    void descriptionsUseFullTextColumn() throws Exception {
        FxTestHarness.run(() -> {
            StackPane root = new StackPane(new Button("anchor"));
            FxTestHarness.scene(root, 800, 800);
            FPopover popover = new FPopover().width(240);
            popover.attach(root.getChildren().getFirst(), FPopover.Placement.BELOW);
            popover.addItem("Plan").description("Agent can analyze but not modify files or execute commands");
            popover.addItem("Auto").description("An AI reviewer checks each action that would otherwise ask for approval and approves or denies it. A failed review blocks only that action; it never falls back to a prompt or leaves auto mode.");
            root.applyCss();
            root.layout();
            popover.toggle();
            layout(root);
            for (PopoverItem item : popover.items()) {
                assertDescriptionFits(item);
            }
            popover.dispose();
        });
    }

    /** 图标、勾选、快捷键与动态宽度只占用实际需要的空间。 */
    @Test
    void reflowsWhenWidthAndOptionalContentChange() throws Exception {
        FxTestHarness.run(() -> {
            StackPane root = new StackPane(new Button("anchor"));
            FxTestHarness.scene(root, 800, 800);
            FPopover popover = new FPopover().width(240);
            popover.attach(root.getChildren().getFirst(), FPopover.Placement.BELOW);
            PopoverItem item = popover.addItem("Review").description("Inspect the workspace and explain the changes before continuing with the task.");
            popover.addItem("Next");
            root.applyCss();
            root.layout();
            popover.toggle();
            for (double width : List.of(180.0, 336.0, 240.0)) {
                popover.width(width);
                for (boolean decorated : List.of(false, true, false)) {
                    item.icon(decorated ? new Text("i") : null).checked(decorated)
                            .shortcut(decorated ? "Ctrl+R" : "");
                    layout(root);
                    assertEquals(width, popover.card().getWidth(), 0.5);
                    assertDescriptionFits(item);
                    Node next = popover.items().get(1);
                    assertTrue(next.getBoundsInParent().getMinY() >= item.getBoundsInParent().getMaxY() - 0.5,
                            "the next row must not overlap the description");
                }
            }
            popover.dispose();
        });
    }

    /** 完成浮层及内部内容的离屏重排。 */
    private static void layout(StackPane root) {
        root.applyCss();
        root.layout();
        root.layout();
    }

    /** 用最终文字列宽度检查换行宽度与高度，不依赖固定的图标或间距值。 */
    private static void assertDescriptionFits(PopoverItem item) {
        VBox textBox = (VBox) item.lookup(".f-popover-item-text");
        Node description = item.lookup(".f-popover-item-desc");
        double available = textBox.getWidth() - textBox.getInsets().getLeft() - textBox.getInsets().getRight();
        double wrappingWidth = description instanceof Text text ? text.getWrappingWidth()
                : ((Region) description).getWidth();
        assertEquals(available, wrappingWidth, 0.5, "description must fill the text column");
        assertTrue(description.getBoundsInParent().getMaxY() <= textBox.getHeight() - textBox.getInsets().getBottom() + 0.5,
                "description must fit vertically inside its row");
        if (description instanceof Region region) {
            assertTrue(region.getHeight() >= region.prefHeight(region.getWidth()) - 0.5,
                    "wrapped description height " + region.getHeight() + " must reach preferred height "
                            + region.prefHeight(region.getWidth()) + " at width " + region.getWidth());
        }
    }
}
