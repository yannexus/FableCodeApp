package com.fablecode.ui.shell;

import com.fablecode.attachment.ComposerPayload;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** 输入器剪贴板图片：图片优先、不粘文本、随文本一起发送。 */
class SessionPaneImagePasteTest {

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

    /** Ctrl+V 把图片放进待发送列表，文本不受影响；发送时一起带出。 */
    @Test
    void pastesImageAndSendsWithCaption() throws Exception {
        AtomicReference<ComposerPayload> received = new AtomicReference<>();
        FutureTask<Void> task = new FutureTask<>(() -> {
            SessionPane pane = new SessionPane("Test");
            new Scene(new StackPane(pane), 900, 640);
            pane.setImageAttachmentsSupported(true);
            pane.setOnSend(received::set);

            WritableImage image = new WritableImage(6, 4);
            ClipboardContent content = new ClipboardContent();
            content.putImage(image);
            Clipboard.getSystemClipboard().setContent(content);

            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.V,
                    false, true, false, false));
            assertEquals("", pane.input().getText(), "text in clipboard must not be pasted");

            // 双击缩略图应打开预览（离屏模式下 FxDialog 只登记不弹窗），不能抛异常。
            var thumbs = pane.lookupAll(".fx-image-thumb");
            assertEquals(1, thumbs.size());
            var thumb = thumbs.iterator().next();
            // 输入器缩略图收小到 96×64（历史消息里的 160×100 不受影响）。
            assertEquals(96, thumb.prefWidth(-1), 1e-6);
            assertEquals(64, thumb.prefHeight(-1), 1e-6);
            assertEquals(1, pane.lookupAll(".fx-image-thumb-remove").size());
            thumb.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED,
                    0, 0, 0, 0, MouseButton.PRIMARY, 2,
                    false, false, false, false,
                    true, false, false, true, false, false, null));

            pane.input().setText("caption");
            // 默认键位为 Ctrl+Enter 发送（Enter 换行）。
            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, true, false, false));
            Clipboard.getSystemClipboard().setContent(new ClipboardContent());
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);

        assertNotNull(received.get());
        assertEquals("caption", received.get().text());
        assertEquals(1, received.get().images().size());
    }
}
