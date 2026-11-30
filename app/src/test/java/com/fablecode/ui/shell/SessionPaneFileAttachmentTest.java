package com.fablecode.ui.shell;

import com.fablecode.attachment.ComposerPayload;
import com.fablecode.attachment.FileAttachment;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 输入器文件 chip：无文本可发送、文件随载荷带出。 */
class SessionPaneFileAttachmentTest {

    @TempDir
    Path tempDir;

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

    /** 只有文件时 Enter 也能发送，并带上路径与展示名。 */
    @Test
    void sendsFilesWithoutText() throws Exception {
        Path file = Files.writeString(tempDir.resolve("notes.txt"), "hello");
        FileAttachment attachment = FileAttachment.of(file, tempDir);

        AtomicReference<ComposerPayload> received = new AtomicReference<>();
        FutureTask<Void> task = new FutureTask<>(() -> {
            SessionPane pane = new SessionPane("Test");
            new Scene(new StackPane(pane), 900, 640);
            pane.setWorkspaceReady(true);
            pane.setOnSend(received::set);
            pane.previewPendingFiles(List.of(attachment));

            assertEquals(1, pane.lookupAll(".fx-file-chip").size());
            assertEquals(1, pane.lookupAll(".fx-composer-attach").size());
            assertEquals(1, pane.lookupAll(".fx-file-chip-remove").size());

            // 默认键位为 Ctrl+Enter 发送（Enter 换行）。
            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, true, false, false));
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);

        assertNotNull(received.get());
        assertEquals("", received.get().text());
        assertEquals(1, received.get().files().size());
        assertEquals("notes.txt", received.get().files().get(0).name());
        assertTrue(received.get().files().get(0).uri().startsWith("file:"));
    }
}