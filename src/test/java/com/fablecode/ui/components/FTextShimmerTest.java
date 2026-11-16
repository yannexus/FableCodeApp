package com.fablecode.ui.components;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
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
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
    }

    /** 在 JavaFX 线程执行动作。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /**
     * 流光高光 / 底带与呼吸最暗值共用同一幅度：同屏出现「运行中」与「思考中」时明暗落差一致。
     */
    @Test
    void toneIsUnifiedWithPulse() {
        assertTrue(FMotion.SHIFT > 0.2 && FMotion.SHIFT <= 0.35,
            "明暗幅度应可辨但不过强：" + FMotion.SHIFT);
        assertEquals(1 - FMotion.SHIFT, FMotion.MIN_OPACITY, 1e-9,
            "呼吸最暗值必须由同一幅度推出");

        Color dark = Color.web("#A2A6B0");
        assertEquals(dark.interpolate(Color.WHITE, FMotion.SHIFT), FTextShimmer.peakOf(dark),
            "深色底高光向白偏移同一幅度");
        assertEquals(dark.interpolate(Color.BLACK, FMotion.SHIFT), FTextShimmer.dimOf(dark),
            "深色底底带向黑偏移同一幅度");

        Color light = Color.web("#6C6F76");
        assertEquals(light.interpolate(Color.BLACK, FMotion.SHIFT), FTextShimmer.peakOf(light),
            "浅色底高光向黑偏移同一幅度");
        assertEquals(light.interpolate(Color.WHITE, FMotion.SHIFT), FTextShimmer.dimOf(light),
            "浅色底底带向白偏移同一幅度");

        // 峰值不能回到纯白 / 纯黑：那正是之前「色差太大」的来源。
        assertNotEquals(Color.WHITE, FTextShimmer.peakOf(dark));
        assertNotEquals(Color.BLACK, FTextShimmer.peakOf(light));
    }

    /** 激活发生在入场景之前时，也要等到 CSS 生效后再记录基色。 */
    @Test
    void baseColorIsCssResolvedNotDefaultBlack() throws Exception {        FTextShimmer[] holder = new FTextShimmer[1];

        fx(() -> {
            Label label = new Label("审 UI 与原型一致");
            label.getStyleClass().add("f-status-row-name");

            FTextShimmer shimmer = new FTextShimmer(label);
            holder[0] = shimmer;
            // 模拟 FStatusRow：先开流光，再挂进场景（此时场景还没有样式表）。
            shimmer.setActive(true);

            StackPane root = new StackPane(label);
            Scene scene = new Scene(root, 600, 200);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css")) {
                scene.getStylesheets().add(
                    FTextShimmerTest.class.getResource("/com/fablecode/ui/" + path).toExternalForm());
            }
            root.applyCss();
            root.layout();
        });

        // 等待几帧：样式落地后的第一帧才记录基色并开始染色。
        Thread.sleep(300);

        fx(() -> {
            FTextShimmer shimmer = holder[0];
            assertTrue(shimmer.isRunning(), "挂进场景后应开始播放");
            Color base = assertInstanceOf(Color.class, shimmer.basePaint(),
                "应记录 CSS 解析后的文字色");
            assertNotEquals(Color.BLACK, base, "基色不能是默认黑");
            assertTrue(base.getBrightness() > 0.5, "深色主题的文字色应是亮色：" + base);
        });
    }
}
