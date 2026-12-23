package com.fableui.ui.dialog;

import com.fableui.ui.core.FxTestMode;
import com.fableui.ui.testing.FxTestHarness;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对话框缩放开关：默认固定尺寸，只有显式开启才允许拖拽边缘。
 */
class FxDialogTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /** 默认不可缩放；显式开启后窗口属性同步。 */
    @Test
    void resizableIsOptIn() throws Exception {
        FxTestHarness.run(() -> {
            FxDialog dialog = FxDialog.of("Title", "Message");
            assertFalse(dialog.isResizable());
            assertFalse(dialog.stage().isResizable(), "window should not be resizable after construction");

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
        FxTestHarness.run(() -> {
            FMessageBox box = FMessageBox.of("Delete", "Remove this agent?");
            assertFalse(box.isResizable());
            box.resizable(true);
            assertTrue(box.isResizable());
        });
    }

    /** 可缩放的对话框才显示最大化按钮；固定尺寸的不显示。 */
    @Test
    void resizableTogglesMaximizeButtonVisibility() throws Exception {
        FxTestHarness.run(() -> {
            FxDialog dialog = FxDialog.of("Title", "Message");
            assertFalse(dialog.window().titleBar().maximizeButton().isVisible());
            dialog.resizable(true);
            assertTrue(dialog.window().titleBar().maximizeButton().isVisible());
            dialog.resizable(false);
            assertFalse(dialog.window().titleBar().maximizeButton().isVisible());
        });
    }

    /** 弹窗不再给宿主覆盖层加遮罩，且内容未超过窗口上限时不启用纵向滚动条。 */
    @Test
    void dialogDoesNotDimHostAndDisablesScrollBarWhenContentFits() throws Exception {
        FxTestHarness.run(() -> {
            boolean previous = FxTestMode.isOffscreen();
            FxTestMode.setOffscreen(true);
            try {
                StackPane host = new StackPane();
                FxDialog dialog = FxDialog.of("Title", "Short message");
                dialog.show(host);
                assertFalse(host.getStyleClass().contains("f-dialog-dim"),
                    "dialog must not add a dim/overlay class to the host");
                ScrollPane scroll = (ScrollPane) dialog.sceneRoot().lookup(".f-dialog-scroll");
                assertNotNull(scroll);
                assertEquals(ScrollPane.ScrollBarPolicy.NEVER, scroll.getVbarPolicy(),
                    "fitting dialog content should not use a vertical scroll bar");
                dialog.hide();
            } finally {
                FxTestMode.setOffscreen(previous);
            }
        });
    }

    /** 可缩放对话框必须按需显示滚动条：用户缩到内容最小尺寸以下时不能被裁掉内容。 */
    @Test
    void resizableDialogUsesAutoScrollBars() throws Exception {
        FxTestHarness.run(() -> {
            boolean previous = FxTestMode.isOffscreen();
            FxTestMode.setOffscreen(true);
            try {
                StackPane host = new StackPane();
                FxDialog dialog = FxDialog.of("Title", "Resizable content").resizable(true);
                dialog.show(host);
                ScrollPane scroll = (ScrollPane) dialog.sceneRoot().lookup(".f-dialog-scroll");
                assertNotNull(scroll);
                assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED, scroll.getVbarPolicy(),
                    "resizable dialog must keep vertical scroll bars available");
                assertEquals(ScrollPane.ScrollBarPolicy.AS_NEEDED, scroll.getHbarPolicy(),
                    "resizable dialog must keep horizontal scroll bars available");
                dialog.hide();
            } finally {
                FxTestMode.setOffscreen(previous);
            }
        });
    }

    /** 可缩放对话框可按首显高度上限紧凑打开，同时不压缩内容最小高度，改由滚动区承接。 */
    @Test
    void initialHeightCapsFirstShowWithoutShrinkingContent() throws Exception {
        FxTestHarness.run(() -> {
            boolean previous = FxTestMode.isOffscreen();
            FxTestMode.setOffscreen(true);
            try {
                Region content = new Region();
                content.setMinSize(580, 780);
                content.setPrefSize(604, 780);
                VBox box = new VBox(content);
                box.setPrefHeight(820);
                FxDialog dialog = FxDialog.of("Title", null)
                    .resizable(true)
                    .initialHeight(620)
                    .contentFill(true);
                dialog.setContent(box);
                dialog.show(new StackPane());
                assertEquals(620.0, dialog.sceneRoot().getLayoutBounds().getHeight(), 1.0,
                    "initialHeight must cap first-show window content height");
                assertEquals(780.0, content.getHeight(), 1.0,
                    "capped dialog must scroll instead of shrinking content below its min height");
                dialog.hide();
            } finally {
                FxTestMode.setOffscreen(previous);
            }
        });
    }

    /** modal 对话框不显示最小化；非 modal 才显示。 */
    @Test
    void modalTogglesMinimizeVisibility() throws Exception {
        FxTestHarness.run(() -> {
            FxDialog dialog = FxDialog.of("Title", "Message");
            assertTrue(dialog.isModal());
            assertFalse(dialog.window().titleBar().minimizeButton().isVisible());
            dialog.modal(false);
            assertFalse(dialog.isModal());
            assertTrue(dialog.window().titleBar().minimizeButton().isVisible());
            dialog.modal(true);
            assertTrue(dialog.isModal());
            assertFalse(dialog.window().titleBar().minimizeButton().isVisible());
        });
    }
}
