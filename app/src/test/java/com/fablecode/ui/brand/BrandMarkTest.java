package com.fablecode.ui.brand;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 标题栏品牌标记。
 *
 * <p>
 * 这里锁两件事：节点占满固定的 16px 视口（不能按内容包围盒缩小，否则会和后面的项目按钮错位），
 * 以及它是 SVG 矢量节点而不是 {@code ImageView}（非整数 DPI 下位图会被插值放大，正是标题栏
 * 图标发糊的根因）。
 * </p>
 */
class BrandMarkTest {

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

    /** 品牌标记是固定 16×16 的矢量节点，含三条固定颜色路径。 */
    @Test
    void brandMarkIsFixedSizeVector() throws Exception {
        fx(() -> {
            Node mark = AppIcon.brandMark(16);
            assertEquals(16, mark.prefWidth(-1), 0.001, "brand mark width");
            assertEquals(16, mark.prefHeight(-1), 0.001, "brand mark height");
            assertEquals(3, mark.lookupAll(".f-icon-shape-fixed").size(),
                "brand mark should contain the three fixed-color SVG paths");
            assertTrue(mark.lookupAll(".f-icon-shape").isEmpty(),
                "brand colors must not be themed");
            assertFalse(mark.lookupAll("ImageView").iterator().hasNext(),
                "brand mark must be vector, not a raster ImageView");
        });
    }

    /** 在 FX 线程上执行并等待。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}
