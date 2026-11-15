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

    /** 激活发生在入场景之前时，也要等到 CSS 生效后再记录基色。 */
    @Test
    void baseColorIsCssResolvedNotDefaultBlack() throws Exception {
        FTextShimmer[] holder = new FTextShimmer[1];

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
