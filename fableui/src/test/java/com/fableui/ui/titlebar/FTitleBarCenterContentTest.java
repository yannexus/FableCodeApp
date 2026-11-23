package com.fableui.ui.titlebar;

import com.fableui.ui.testing.FxTestHarness;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 标题栏 center content：裸 Label 应按水平居中放置在标题栏中央。
 *
 * <p>
 * 背景：图片预览对话框把文件名放进 title bar 中部（{@code FImageThumb.showPreview} →
 * {@code FTitleBar.setCenterContent}）。用 Pane 包 Label 时会让 HeaderBar 不按 CENTER 居中
 * （label 贴 center region 左缘），裸 Label 才被正确置中。本测试把这条不变量锁死。
 * </p>
 */
class FTitleBarCenterContentTest {

    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /** 裸 Label 作为 center content 时应水平居中。 */
    @Test
    void bareLabelCenterContentIsHorizontallyCentered() throws Exception {
        FxTestHarness.run(() -> {
            FTitleBar bar = new FTitleBar(new Stage());
            Label label = new Label("logo.png");
            label.getStyleClass().add("f-title-text");
            bar.setCenterContent(label);
            Scene scene = FxTestHarness.scene(bar, 400, 38);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            double center = label.getBoundsInParent().getMinX()
                + label.getBoundsInParent().getWidth() / 2.0;
            assertEquals(bar.getWidth() / 2.0, center, 0.5,
                "center content should be horizontally centered in the title bar");
        });
    }
}
