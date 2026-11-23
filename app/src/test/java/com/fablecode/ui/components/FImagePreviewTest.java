package com.fablecode.ui.components;

import com.fableui.ui.core.FxTestMode;
import com.fableui.ui.dialog.FxDialog;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.image.WritableImage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 图片预览：随预览窗口等比适应，小图不放大。 */
class FImagePreviewTest {

    /** 初始化 JavaFX 工具包（离屏，不显示窗口）。 */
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

    /** 小图不放大：预览区比图片大时保持 100%。 */
    @Test
    void smallImageStaysAtActualSize() throws Exception {
        AtomicReference<FImagePreview> ref = new AtomicReference<>();
        runFx(() -> {
            FImagePreview preview = new FImagePreview(new WritableImage(200, 100));
            preview.resize(560, 430);
            preview.layout();
            ref.set(preview);
        });

        assertEquals(200, ref.get().imageView().getFitWidth(), 1e-6);
        assertEquals(100, ref.get().imageView().getFitHeight(), 1e-6);
    }

    /** 大图按预览区等比缩小；窗口拉大后回到 100%。 */
    @Test
    void imageFollowsPreviewSize() throws Exception {
        AtomicReference<FImagePreview> ref = new AtomicReference<>();
        runFx(() -> {
            FImagePreview preview = new FImagePreview(new WritableImage(1600, 1200));
            preview.resize(560, 430);
            preview.layout();
            ref.set(preview);
        });

        FImagePreview preview = ref.get();
        assertEquals(560, preview.imageView().getFitWidth(), 1e-6);
        assertEquals(420, preview.imageView().getFitHeight(), 1e-6);

        runFx(() -> {
            preview.resize(280, 215);
            preview.layout();
        });
        assertEquals(280, preview.imageView().getFitWidth(), 1e-6);
        assertEquals(210, preview.imageView().getFitHeight(), 1e-6);

        runFx(() -> {
            preview.resize(2000, 1600);
            preview.layout();
        });
        assertEquals(1600, preview.imageView().getFitWidth(), 1e-6);
        assertEquals(1200, preview.imageView().getFitHeight(), 1e-6);
    }

    /** 可缩放对话框把多出来的高度给正文：预览跟着窗口长高。 */
    @Test
    void dialogContentFillsResizedWindow() throws Exception {
        AtomicReference<Double> height = new AtomicReference<>();
        AtomicReference<FxDialog> opened = new AtomicReference<>();
        FxTestMode.setOffscreen(true);
        try {
            runFx(() -> {
                FxDialog dialog = FxDialog.of("Title", "image.png")
                    .size(FxDialog.Size.WIDE)
                    .resizable(true)
                    .minSize(360, 260)
                    .contentFill(true);
                FImagePreview preview = new FImagePreview(new WritableImage(1600, 1200));
                dialog.setContent(preview);
                dialog.show((Window) null);
                opened.set(dialog);

                Parent root = dialog.sceneRoot();
                root.resize(640, 900);
                root.applyCss();
                root.layout();
                height.set(preview.getHeight());
            });
        } finally {
            if (opened.get() != null) {
                runFx(() -> opened.get().hide());
            }
            FxTestMode.reset();
        }

        assertTrue(opened.get().isResizable(), "preview dialog must be resizable");
        assertTrue(height.get() > 700,
            "preview should fill the taller window, was " + height.get());
    }

    /** 在 JavaFX 线程执行并等待完成。 */
    private static void runFx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(action, null);
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}
