package com.fablecode.settings;

import java.nio.file.Files;
import java.nio.file.Path;
import javafx.scene.input.KeyCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 键位绑定 JSON：默认值、用户覆盖、version / 非法条目容错。
 */
class KeyBindingsTest {

    /** 临时目录。 */
    @TempDir
    Path dir;

    /** 写一份键位文件并返回路径。 */
    private Path writeKeybindings(String content) throws Exception {
        Path file = dir.resolve("key_set.json");
        Files.writeString(file, content);
        return file;
    }

    /**
     * 内置默认：Ctrl+Enter 发送、Enter 换行、Ctrl/Cmd+V 自定义粘贴，且未被用户覆盖。
     */
    @Test
    void defaultsCoverChatActions() {
        KeyBindings defaults = KeyBindings.defaults();

        KeyBinding send = defaults.forAction(KeyBinding.Action.CHAT_SEND);
        KeyBinding newline = defaults.forAction(KeyBinding.Action.CHAT_NEWLINE);
        KeyBinding paste = defaults.forAction(KeyBinding.Action.CHAT_PASTE);

        assertEquals(KeyBinding.Action.CHAT_SEND, send.action());
        assertEquals(KeyCode.ENTER, send.key());
        assertTrue(send.ctrl());
        assertFalse(send.shift());
        assertFalse(defaults.isOverridden(KeyBinding.Action.CHAT_SEND));

        assertEquals(KeyBinding.Action.CHAT_NEWLINE, newline.action());
        assertEquals(KeyCode.ENTER, newline.key());
        assertFalse(newline.shift());
        assertFalse(newline.ctrl());

        assertEquals(KeyBinding.Action.CHAT_PASTE, paste.action());
        assertEquals(KeyCode.V, paste.key());
        assertTrue(paste.ctrl());

        KeyBinding cancel = defaults.forAction(KeyBinding.Action.CHAT_CANCEL_SELECTION);
        KeyBinding copy = defaults.forAction(KeyBinding.Action.CHAT_COPY_SELECTION);
        assertEquals(KeyCode.ESCAPE, cancel.key());
        assertFalse(cancel.shift());
        assertFalse(cancel.ctrl());
        assertEquals(KeyCode.C, copy.key());
        assertTrue(copy.ctrl());
    }

    /**
     * 选区动作 id 与 fableui 框架常量一致，避免两份配置漂移。
     */
    @Test
    void selectionActionIdsMatchFrameworkConstants() {
        assertEquals(com.fableui.ui.components.FTextSelection.ACTION_CANCEL_SELECTION,
            KeyBinding.Action.CHAT_CANCEL_SELECTION.id());
        assertEquals(com.fableui.ui.components.FTextSelection.ACTION_COPY_SELECTION,
            KeyBinding.Action.CHAT_COPY_SELECTION.id());
    }

    /**
     * 按动作 id 匹配：默认 Esc 取消 / Ctrl+C 复制，用户覆盖后旧组合不再命中。
     */
    @Test
    void matchesByActionIdFollowsBindings() throws Exception {
        String cancel = com.fableui.ui.components.FTextSelection.ACTION_CANCEL_SELECTION;
        String copy = com.fableui.ui.components.FTextSelection.ACTION_COPY_SELECTION;
        KeyBindings defaults = KeyBindings.defaults();
        assertTrue(defaults.matches(cancel, KeyCode.ESCAPE, false, false, false));
        assertTrue(defaults.matches(copy, KeyCode.C, false, true, false));
        assertFalse(defaults.matches(copy, KeyCode.C, false, false, false));

        Path file = writeKeybindings("""
            {
              "version": 1,
              "bindings": [
                { "id": "chat.cancel_selection", "key": { "code": "F1", "modifiers": [] } },
                { "id": "chat.copy_selection", "key": { "code": "Y", "modifiers": ["CTRL"] } }
              ]
            }
            """);
        KeyBindings loaded = KeyBindings.load(file);
        assertFalse(loaded.matches(cancel, KeyCode.ESCAPE, false, false, false));
        assertTrue(loaded.matches(cancel, KeyCode.F1, false, false, false));
        assertFalse(loaded.matches(copy, KeyCode.C, false, true, false));
        assertTrue(loaded.matches(copy, KeyCode.Y, false, true, false));
    }

    /**
     * 用户文件覆盖 chat.send 为 Alt+Enter：覆盖生效且其余动作仍走默认。
     */
    @Test
    void loadAppliesUserOverrides() throws Exception {
        Path file = writeKeybindings("""
            {
              "version": 1,
              "bindings": [
                {
                  "id": "chat.send",
                  "key": { "code": "ENTER", "modifiers": ["ALT"] }
                }
              ]
            }
            """);

        KeyBindings loaded = KeyBindings.load(file);

        assertTrue(loaded.isOverridden(KeyBinding.Action.CHAT_SEND));
        KeyBinding send = loaded.forAction(KeyBinding.Action.CHAT_SEND);
        assertEquals(KeyCode.ENTER, send.key());
        assertFalse(send.ctrl());
        assertFalse(send.shift());
        assertTrue(send.alt());
        assertFalse(loaded.isOverridden(KeyBinding.Action.CHAT_NEWLINE));
    }

    /**
     * 文件缺失时返回默认值。
     */
    @Test
    void loadFallsBackToDefaultsWhenFileMissing() {
        KeyBindings loaded = KeyBindings.load(dir.resolve("missing-key_set.json"));

        assertFalse(loaded.isOverridden(KeyBinding.Action.CHAT_SEND));
        assertEquals(KeyCode.ENTER, loaded.forAction(KeyBinding.Action.CHAT_SEND).key());
    }

    /**
     * version 不符时整文件回退到默认值。
     */
    @Test
    void loadFallsBackToDefaultsOnWrongVersion() throws Exception {
        Path file = writeKeybindings("""
            {
              "version": 2,
              "bindings": [
                { "id": "chat.send", "key": { "code": "ENTER", "modifiers": [] } }
              ]
            }
            """);

        KeyBindings loaded = KeyBindings.load(file);

        assertFalse(loaded.isOverridden(KeyBinding.Action.CHAT_SEND));
        assertEquals(KeyCode.ENTER, loaded.forAction(KeyBinding.Action.CHAT_SEND).key());
    }

    /**
     * 非法条目跳过，合法条目仍生效；整体不抛异常。
     */
    @Test
    void loadSkipsInvalidEntries() throws Exception {
        Path file = writeKeybindings("""
            {
              "version": 1,
              "bindings": [
                { "id": "chat.nope", "key": { "code": "ENTER", "modifiers": [] } },
                { "id": "chat.send", "key": { "code": "NOPE", "modifiers": [] } }
              ]
            }
            """);

        KeyBindings loaded = KeyBindings.load(file);

        assertFalse(loaded.isOverridden(KeyBinding.Action.CHAT_SEND));
        KeyBinding send = loaded.forAction(KeyBinding.Action.CHAT_SEND);
        assertEquals(KeyCode.ENTER, send.key());
        assertTrue(send.ctrl());
    }
}
