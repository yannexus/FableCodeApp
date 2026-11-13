package com.fablecode.ui.dialog;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对话框缩放开关：默认固定尺寸，只有显式开启才允许拖拽边缘。
 */
class FxDialogTest {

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

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 默认不可缩放；显式开启后窗口属性同步。 */
    @Test
    void resizableIsOptIn() throws Exception {
        fx(() -> {
            FxDialog dialog = FxDialog.of("Title", "Message");
            assertFalse(dialog.isResizable());
            assertFalse(dialog.stage().isResizable(), "构造后窗口也不应可缩放");

            dialog.resizable(true);
            assertTrue(dialog.isResizable());
            assertTrue(dialog.stage().isResizable());

            dialog.resizable(false);
            assertFalse(dialog.stage().isResizable());
        });
    }

    /** 消息框沿用同一默认值，并可按需放开。 */
    @Test
    void messageBoxDefaultsToFixedSize() throws Exception {
        fx(() -> {
            FMessageBox box = FMessageBox.of("Delete", "Remove this agent?");
            assertFalse(box.isResizable());
            box.resizable(true);
            assertTrue(box.isResizable());
        });
    }
}
