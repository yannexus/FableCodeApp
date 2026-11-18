package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文字流光：基色必须取 CSS 解析后的颜色，不能是行刚建好时的默认黑。
 */
class FTextShimmerTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /**
     * 流光高光 / 底带与呼吸最暗值共用同一幅度：同屏出现「运行中」与「思考中」时明暗落差一致。
     */
    @Test
    void toneIsUnifiedWithPulse() {
        assertTrue(FMotion.SHIFT > 0.2 && FMotion.SHIFT <= 0.35,
            "dark / light amplitude should be perceptible but not too strong: " + FMotion.SHIFT);
        assertEquals(1 - FMotion.SHIFT, FMotion.MIN_OPACITY, 1e-9,
            "the weakest breathing value must be derived from the same amplitude");

        Color dark = Color.web("#A2A6B0");
        assertEquals(dark.interpolate(Color.WHITE, FMotion.SHIFT), FTextShimmer.peakOf(dark),
            "dark background highlight shifts to white by the same amplitude");
        assertEquals(dark.interpolate(Color.BLACK, FMotion.SHIFT), FTextShimmer.dimOf(dark),
            "dark background shadow shifts to black by the same amplitude");

        Color light = Color.web("#6C6F76");
        assertEquals(light.interpolate(Color.BLACK, FMotion.SHIFT), FTextShimmer.peakOf(light),
            "light background highlight shifts to black by the same amplitude");
        assertEquals(light.interpolate(Color.WHITE, FMotion.SHIFT), FTextShimmer.dimOf(light),
            "light background shadow shifts to white by the same amplitude");

        // 峰值不能回到纯白 / 纯黑：那正是之前「色差太大」的来源。
        assertNotEquals(Color.WHITE, FTextShimmer.peakOf(dark));
        assertNotEquals(Color.BLACK, FTextShimmer.peakOf(light));
    }

    /** 激活发生在入场景之前时，也要等到 CSS 生效后再记录基色。 */
    @Test
    void baseColorIsCssResolvedNotDefaultBlack() throws Exception {
        FTextShimmer[] holder = new FTextShimmer[1];

        FxTestHarness.run(() -> {
            Label label = new Label("Audit the UI against the prototype");
            label.getStyleClass().add("f-status-row-name");

            FTextShimmer shimmer = new FTextShimmer(label);
            holder[0] = shimmer;
            // 模拟 FStatusRow：先开流光，再挂进场景（此时场景还没有样式表）。
            shimmer.setActive(true);

            StackPane root = new StackPane(label);
            FxTestHarness.scene(root, 600, 200);
            root.applyCss();
            root.layout();
        });

        // 等待几帧：样式落地后的第一帧才记录基色并开始染色。
        Thread.sleep(300);

        FxTestHarness.run(() -> {
            FTextShimmer shimmer = holder[0];
            assertTrue(shimmer.isRunning(), "should start playing after being added to the scene");
            Color base = assertInstanceOf(Color.class, shimmer.basePaint(),
                "should record the text color resolved from CSS");
            assertNotEquals(Color.BLACK, base, "base color must not be the default black");
            assertTrue(base.getBrightness() > 0.5, "dark theme text color should be bright: " + base);
        });
    }
}
