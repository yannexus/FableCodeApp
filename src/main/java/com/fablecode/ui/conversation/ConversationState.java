package com.fablecode.ui.conversation;

/**
 * 对话会话的运行状态（{@code docs/UI_DESIGN.md} §6.4 状态矩阵的展示侧取值）。
 *
 * <p>只表达「界面该显示什么」，不含任何 ACP 协议语义：权限等待是独立的一档，因为它的
 * 输入器提示、会话头文案与主按钮都与其他档不同。真实状态由服务层映射而来，
 * 视图层不得自行推断。</p>
 */
public enum ConversationState {

    /** 尚未建立会话：可输入草稿，但发送禁用（骨架阶段与连接前都落在这里）。 */
    NO_SESSION("ui.session.empty", "ui.chat.not_connected"),

    /** 就绪：可以输入与发送（含空会话）。 */
    READY("ui.session.idle", "ui.chat.composer_hint"),

    /** 运行中：Agent 正在产出，输入器显示 Stop，提示可继续编辑草稿。 */
    RUNNING("ui.session.busy", "ui.chat.composer_running"),

    /** 等待权限：对话流内有行内审批块，输入器显示 Stop，提示文案切到等待审批。 */
    WAITING_APPROVAL("ui.session.waiting_approval", "ui.chat.composer_waiting"),

    /** 取消中：已发出取消、等协议确认，禁止重复操作。 */
    CANCELLING("ui.session.cancelling", "ui.chat.composer_stopping"),

    /** 失败：连接或请求失败，需要用户明确重试。 */
    FAILED("ui.session.failed", "ui.chat.composer_failed");

    /** 会话头与会话列表使用的状态文案 key。 */
    private final String labelKey;

    /** 输入器底部提示文案 key。 */
    private final String hintKey;

    /**
     * 绑定两个文案 key。
     *
     * @param labelKey 状态文案 key
     * @param hintKey  输入器提示 key
     */
    ConversationState(String labelKey, String hintKey) {
        this.labelKey = labelKey;
        this.hintKey = hintKey;
    }

    /**
     * 状态文案 key（走 {@code I18n.get(key)}）。
     *
     * @return message key
     */
    public String labelKey() {
        return labelKey;
    }

    /**
     * 输入器提示文案 key。
     *
     * @return message key
     */
    public String hintKey() {
        return hintKey;
    }

    /**
     * 是否允许编辑草稿（运行中、等待审批、取消中都能继续写下一句；无会话时也保留草稿）。
     *
     * @return true 表示输入区可编辑
     */
    public boolean isDraftEditable() {
        return this != CANCELLING;
    }

    /**
     * 是否允许发送：只有就绪与失败（用户明确重试后）才可发。
     *
     * @return true 表示可发送
     */
    public boolean isSendable() {
        return this == READY || this == FAILED;
    }

    /**
     * 是否处于「任务未结束」形态：主按钮为 Stop，发送被暂停。
     *
     * @return true 表示显示 Stop
     */
    public boolean isTaskActive() {
        return this == RUNNING || this == WAITING_APPROVAL || this == CANCELLING;
    }
}
