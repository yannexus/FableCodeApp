package com.fablecode.ui.conversation;

/**
 * 消息角色（决定角色标签文案与是否使用轻底色气泡）。
 */
public enum MessageRole {

    /** 用户消息：轻底色气泡，正文左对齐。 */
    USER("ui.chat.user"),

    /** Agent 消息：连续画布，不加卡片。 */
    AGENT("ui.chat.agent");

    /** 角色标签 message key。 */
    private final String labelKey;

    /**
     * 绑定角色标签 key。
     *
     * @param labelKey message key
     */
    MessageRole(String labelKey) {
        this.labelKey = labelKey;
    }

    /**
     * 角色标签 message key。
     *
     * @return message key
     */
    public String labelKey() {
        return labelKey;
    }
}
