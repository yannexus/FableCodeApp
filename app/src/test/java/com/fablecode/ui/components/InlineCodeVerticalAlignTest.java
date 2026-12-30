package com.fablecode.ui.components;

import com.fablecode.ui.TestStylesheets;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 行内代码 / 文件名 / 命令与正文共用同一正文字体与字号，必须自然共用基线、视觉中线一致。
 *
 * <p>
 * 2026-12-30 起会话只保留一套正文字体与字号（不再有独立小号等宽代码字体），
 * 行内代码不再需要历史字号差补偿抬升（{@code FMessageBody.INLINE_CODE_LIFT = 0}）。
 * 这里仍按颜色数像素，盯住「代码墨迹不越出正文墨迹范围、重心不偏」这条底线。
 * </p>
 */
class InlineCodeVerticalAlignTest {

    /** 行内代码的抬升量（与 {@code FMessageBody.INLINE_CODE_LIFT} 一致，单正文字体下为 0）。 */
    private static final double EXPECTED_LIFT = 0;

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
        Platform.setImplicitExit(false);
    }

    /** 行内代码被抬升，且墨迹落在正文墨迹范围内、重心不沉底。 */
    @Test
    void inlineCodeSharesBodyTextCenterLine() throws Exception {
        fx(() -> {
            FMessage message = FMessage.assistant("Claude", "10:24");
            message.body().paragraph(List.of(
                FMessageBody.Inline.text("body text sample"),
                FMessageBody.Inline.code("docs/UI_DESIGN.md"),
                FMessageBody.Inline.text("结尾")));
            VBox root = new VBox(message);
            // 深色主题 token 挂在窗口根样式上，否则气泡是浅色，背景会被算成文字。
            root.getStyleClass().add("f-window-root");
            root.setPadding(new Insets(8));
            Scene scene = new Scene(root, 480, 90);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css")) {
                scene.getStylesheets().add(TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            TextFlow flow = null;
            Text codeRun = null;
            for (Node block : message.body().getChildren()) {
                if (!(block instanceof TextFlow candidate)) {
                    continue;
                }
                flow = candidate;
                for (Node child : candidate.getChildren()) {
                    if (child instanceof Text text
                        && text.getStyleClass().contains("f-message-inline-code")) {
                        codeRun = text;
                    }
                }
            }
            assertTrue(flow != null, "paragraph TextFlow not found");
            assertTrue(codeRun != null, "inline code run not found");
            // 单正文字体下与正文共用基线：不抬升也不下沉。
            assertEquals(-EXPECTED_LIFT, codeRun.getTranslateY(), 0.01,
                "inline code shares the body baseline with no extra lift");

            WritableImage image = root.snapshot(null, null);
            PixelReader reader = image.getPixelReader();
            Bounds band = flow.localToScene(flow.getBoundsInLocal());
            double codeSum = 0;
            double codeCount = 0;
            double codeMin = Double.MAX_VALUE;
            double codeMax = -1;
            double textSum = 0;
            double textCount = 0;
            double textMin = Double.MAX_VALUE;
            double textMax = -1;
            int yFrom = Math.max(0, (int) Math.floor(band.getMinY()) - 2);
            int yTo = Math.min((int) image.getHeight(), (int) Math.ceil(band.getMaxY()) + 2);
            for (int y = yFrom; y < yTo; y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int argb = reader.getArgb(x, y);
                    int r = (argb >> 16) & 0xff;
                    int g = (argb >> 8) & 0xff;
                    int b = argb & 0xff;
                    if (b > r + 20 && b > 140) {
                        // 行内代码：强调色 #B9BCFF（蓝显著高于红绿）。
                        codeSum += y;
                        codeCount++;
                        codeMin = Math.min(codeMin, y);
                        codeMax = Math.max(codeMax, y);
                    } else if (Math.abs(r - g) < 14 && Math.abs(g - b) < 14 && r > 160) {
                        // 正文：近中性灰 #D9DBE1。
                        textSum += y;
                        textCount++;
                        textMin = Math.min(textMin, y);
                        textMax = Math.max(textMax, y);
                    }
                }
            }
            assertTrue(codeCount > 20, "inline code pixels should be found, got " + codeCount);
            assertTrue(textCount > 20, "body text pixels should be found, got " + textCount);

            // 代码墨迹不得越出正文墨迹的上下沿（容差 1.5px 留给 「/」「_」这类带下伸的字符）：
            // 越出上沿显得上浮，越出下沿就是「沉底」。
            assertTrue(codeMin >= textMin - 1.5,
                "inline code ink must not rise above body ink: code=" + codeMin + " text=" + textMin);
            assertTrue(codeMax <= textMax + 1.5,
                "inline code ink must not sink below body ink: code=" + codeMax + " text=" + textMax);

            // 重心容差 1.5px：既能挡住「完全按基线对齐」（差值约 2px），也给光学居中留余量。
            double codeCenter = codeSum / codeCount;
            double textCenter = textSum / textCount;
            assertEquals(textCenter, codeCenter, 1.5,
                "行内代码重心不能沉底：code=" + codeCenter + " text=" + textCenter
                    + " codeRange=" + codeMin + ".." + codeMax
                    + " textRange=" + textMin + ".." + textMax);
        });
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}
