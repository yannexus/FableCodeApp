package com.fablecode.settings;

import javafx.scene.input.KeyCode;
import java.util.Objects;

/**
 * 键位绑定：动作 + 组合键。
 *
 * <p>key 是触发键；shift / ctrl / alt 是修饰键要求。ctrl 同时表达「Ctrl / Cmd」（macOS 等价），
 * 便于把用户配置的「Ctrl」映射到 Mac 的 Cmd。动作由调用方决定行为语义（发 / 入队 / 换行 / 粘贴），
 * 键位本身不写死在调用方。</p>
 */
public final class KeyBinding {

    /** 绑定背后的行为动作。 */
    public enum Action {
        /** 发送：空闲发 / 运行中入队。 */
        CHAT_SEND("chat.send"),
        /** 换行。 */
        CHAT_NEWLINE("chat.newline"),
        /** 自定义粘贴：位图 / 文件 / 文本。 */
        CHAT_PASTE("chat.paste"),
        /** 取消会话正文选区。 */
        CHAT_CANCEL_SELECTION("chat.cancel_selection"),
        /** 复制会话正文选区。 */
        CHAT_COPY_SELECTION("chat.copy_selection");

        private final String id;

        Action(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        /** 从 JSON 里的动作 id（如 {@code chat.send}）恢复动作；未知 id 返回 null。 */
        public static Action fromId(String id) {
            if (id == null) {
                return null;
            }
            return switch (id) {
                case "chat.send" -> CHAT_SEND;
                case "chat.newline" -> CHAT_NEWLINE;
                case "chat.paste" -> CHAT_PASTE;
                case "chat.cancel_selection" -> CHAT_CANCEL_SELECTION;
                case "chat.copy_selection" -> CHAT_COPY_SELECTION;
                default -> null;
            };
        }
    }

    private final String id;
    private final Action action;
    private final KeyCode key;
    private final boolean shift;
    private final boolean ctrl;
    private final boolean alt;

    private KeyBinding(String id, Action action, KeyCode key, boolean shift, boolean ctrl, boolean alt) {
        this.id = id;
        this.action = action;
        this.key = key;
        this.shift = shift;
        this.ctrl = ctrl;
        this.alt = alt;
    }

    /** 构造一条绑定：action 语义 + 触发键 + 修饰要求。 */
    public static KeyBinding of(Action action, KeyCode key, boolean shift, boolean ctrl, boolean alt) {
        return new KeyBinding(action.id(), action, key, shift, ctrl, alt);
    }

    public String id() {
        return id;
    }

    public Action action() {
        return action;
    }

    public KeyCode key() {
        return key;
    }

    /** 是否要求 Shift 修饰。 */
    public boolean shift() {
        return shift;
    }

    /** 是否要求 Ctrl / Cmd 修饰。 */
    public boolean ctrl() {
        return ctrl;
    }

    /** 是否要求 Alt 修饰。 */
    public boolean alt() {
        return alt;
    }

    /** 组合键是否命中（code + shift + ctrl + alt；ctrl 表示 Ctrl / Cmd）。 */
    public boolean matches(KeyCode code, boolean shift, boolean ctrl, boolean alt) {
        return this.key == code && this.shift == shift && this.ctrl == ctrl && this.alt == alt;
    }

    /** 用于文案展示：如 {@code Shift+Enter} / {@code Ctrl+Enter} / {@code Enter}。 */
    public String keyLabel() {
        StringBuilder label = new StringBuilder();
        if (shift) {
            label.append("Shift+");
        }
        if (ctrl) {
            label.append("Ctrl+");
        }
        label.append(keyName(key));
        return label.toString();
    }

    private static String keyName(KeyCode code) {
        if (code == KeyCode.ENTER) {
            return "Enter";
        }
        if (code == KeyCode.ESCAPE) {
            return "Esc";
        }
        if (code == KeyCode.SPACE) {
            return "Space";
        }
        if (code == KeyCode.TAB) {
            return "Tab";
        }
        return code.getName();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof KeyBinding that)) {
            return false;
        }
        return action == that.action && key == that.key && shift == that.shift && ctrl == that.ctrl
            && alt == that.alt;
    }

    @Override
    public int hashCode() {
        return java.util.Objects.hash(action, key, shift, ctrl, alt);
    }
}
