package com.fablecode.ui.shell;

import com.fablecode.attachment.ComposerPayload;
import com.fablecode.settings.KeyBindings;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.FButton;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 输入器键位绑定：默认 Enter 发送；用户覆盖后发送 / 换行随绑定生效。
 */
class SessionPaneKeyBindingsTest {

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

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 建一个可发送的会话页。 */
    private static SessionPane readyPane() {
        SessionPane pane = new SessionPane("Test");
        new Scene(new StackPane(pane), 900, 640);
        pane.setWorkspaceReady(true);
        return pane;
    }

    /** 默认绑定：空闲 Enter 直接发送。 */
    @Test
    void defaultBindingSendsOnEnter() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            AtomicReference<ComposerPayload> sent = new AtomicReference<>();
            pane.setOnSend(sent::set);
            pane.setKeyBindings(KeyBindings.defaults());
            pane.setState(SessionState.IDLE);
            pane.input().setText("hello");

            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false));
            assertNotNull(sent.get());
            assertEquals("hello", sent.get().text());
        });
    }

    /** 写一份临时键位文件并返回路径。 */
    private static Path writeTempKeybindings(String content) {
        try {
            Path file = Files.createTempFile("keybindings", ".json");
            Files.writeString(file, content);
            return file;
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** 删除临时键位文件。 */
    private static void deleteTempKeybindings(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (java.io.IOException ignored) {
            // 测试清理失败不影响断言。
        }
    }

    /**
     * 覆盖 chat.send = Ctrl+Enter：Enter 不再发送，Ctrl+Enter 才发送；Shift+Enter 按换行。
     */
    @Test
    void overriddenSendBindingMovesSendToCtrlEnter() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            AtomicReference<ComposerPayload> sent = new AtomicReference<>();
            pane.setOnSend(sent::set);
            Path file = writeTempKeybindings("""
                {
                  "version": 1,
                  "bindings": [
                    { "id": "chat.send", "key": { "code": "ENTER", "modifiers": ["CTRL"] } }
                  ]
                }
                """);
            pane.setKeyBindings(KeyBindings.load(file));
            deleteTempKeybindings(file);
            pane.setState(SessionState.IDLE);
            pane.input().setText("hello");

            // Enter（无修饰）不再命中发送绑定，也不进入换行（Shift 未按下）。
            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, false, false, false));
            assertNull(sent.get(), "未覆盖前 Enter 发送；现在发送键是 Ctrl+Enter");

            // Ctrl+Enter 命中覆盖后的发送绑定。
            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    false, true, false, false));
            assertNotNull(sent.get());
            assertEquals("hello", sent.get().text());

            // Shift+Enter 命中换行绑定：插入换行而不是发送。
            pane.input().setText("hello");
            sent.set(null);
            pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                    true, false, false, false));
            assertNull(sent.get(), "Shift+Enter 按换行绑定，不进入发送路径");
            assertTrue(pane.input().getText().contains("\n"), "Shift+Enter 应插入换行");
        });
    }
}
