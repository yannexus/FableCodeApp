package com.fablecode.ui.conversation;

/**
 * 工具活动的视觉状态。
 *
 * <p>只决定「颜色 + 图标」，具体状态文案由展示模型的 {@code statusKey} 提供——同是
 * {@link #COMPLETED}，命令类显示 {@code Exit 0}、编辑类显示 {@code Completed}，
 * 文案差异属于业务语义，不能由视图层猜。</p>
 */
public enum ToolState {

    /** 排队中：Agent 计划执行但还没开始。 */
    QUEUED("ui.chat.tool_status.queued"),

    /** 运行中：进行中的动效位（静态绘制，不做逐帧动画）。 */
    RUNNING("ui.chat.tool_status.running"),

    /** 等待审批：被行内审批块挡住，不抢焦点。 */
    WAITING_APPROVAL("ui.chat.tool_status.waiting"),

    /** 成功完成。 */
    COMPLETED("ui.chat.tool_status.completed"),

    /** 失败或被拒绝。 */
    FAILED("ui.chat.tool_status.failed"),

    /** 已取消：Agent 收到 Stop 后放弃执行，用中性色，不当作失败。 */
    CANCELLED("ui.chat.tool_status.cancelled");

    /** 默认状态文案 key（模型未显式给出时使用）。 */
    private final String defaultStatusKey;

    /**
     * 绑定默认状态文案 key。
     *
     * @param defaultStatusKey message key
     */
    ToolState(String defaultStatusKey) {
        this.defaultStatusKey = defaultStatusKey;
    }

    /**
     * 默认状态文案 key。
     *
     * @return message key
     */
    public String defaultStatusKey() {
        return defaultStatusKey;
    }

    /**
     * 是否仍在进行（含排队与等待审批）。
     *
     * @return true 表示未结束
     */
    public boolean isActive() {
        return this == QUEUED || this == RUNNING || this == WAITING_APPROVAL;
    }
}
