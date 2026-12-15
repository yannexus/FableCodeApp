package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工具行详情：几十行输出必须能纵向翻页，不能被裁掉、也不能滚了又被按回顶部。
 */
class FStatusRowDetailTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /** 30 行输出。 */
    private static String output() {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < 30; index++) {
            text.append("line ").append(index).append('\n');
        }
        return text.toString();
    }

    /** 详情内容超高时纵向条按需出现，并且滚到底之后不会被布局按回顶部。 */
    @Test
    void tallDetailStaysScrollableAndKeepsItsPosition() throws Exception {
        FxTestHarness.run(() -> {
            FStatusRow row = FStatusRow.of("mvn test").detail(output());
            row.setExpanded(true);
            StackPane root = new StackPane(row);
            FxTestHarness.scene(root, 480, 400);
            root.applyCss();
            root.layout();

            ScrollPane scroll = (ScrollPane) row.detailContainer().getChildren().getFirst();
            assertNotEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getVbarPolicy(),
                "纵向条不能永久隐藏，否则滚轮会被内层吞掉且内容不可达");
            assertEquals(FStatusRow.DETAIL_MAX_HEIGHT, scroll.getMaxHeight(), 1e-9,
                "详情高度上限");
            assertEquals(FStatusRow.DETAIL_MAX_HEIGHT, scroll.getHeight(), 1e-9,
                "30 行输出应把详情撑到上限");

            double viewport = scroll.getViewportBounds().getHeight();
            double content = scroll.getContent().getBoundsInLocal().getHeight();
            assertTrue(content > viewport + 1,
                "内容应超出视口：content=" + content + " viewport=" + viewport);

            // ScrollPaneSkin 移的是内部的 viewContent，所以按内容节点在场景里的位置量。
            double topBefore = scroll.getContent().localToScene(0, 0).getY();
            scroll.setVvalue(1);
            root.layout();
            double topAfter = scroll.getContent().localToScene(0, 0).getY();
            assertTrue(topAfter < topBefore - 1,
                "滚到底后内容必须仍然上移，不能被布局按回顶部：" + topBefore + " -> " + topAfter);

            scroll.setVvalue(0);
            root.layout();
            assertEquals(topBefore, scroll.getContent().localToScene(0, 0).getY(), 1e-6, "回到顶部");
        });
    }
}
