package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18nKeys;

/**
 * 审批结果。
 *
 * <p>四种结果在会话里都要留下痕迹供回溯（{@code UI_DESIGN.md} §7.2），语义各不相同：
 * {@link #CANCELLED} 是「整个请求被取消」，{@link #REJECTED} 是「按协议拒绝选项拒绝」，
 * Agent 可能对二者有不同反应，因此不能合并成一种展示。</p>
 */
public enum ApprovalDecision {

    /** 仅本次允许。 */
    ALLOWED_ONCE(I18nKeys.UI_APPROVAL_ALLOWED_ONCE),

    /** 本会话内持续允许。 */
    ALWAYS_ALLOWED(I18nKeys.UI_APPROVAL_ALWAYS_ALLOWED),

    /** 按拒绝选项拒绝了该请求。 */
    REJECTED(I18nKeys.UI_APPROVAL_REJECTED),

    /** 请求被取消（非拒绝）。 */
    CANCELLED(I18nKeys.UI_APPROVAL_CANCELLED);

    /** 结果标题的 message key。 */
    private final String labelKey;

    /**
     * 构造结果。
     *
     * @param labelKey 标题 message key
     */
    ApprovalDecision(String labelKey) {
        this.labelKey = labelKey;
    }

    /**
     * 结果标题的 message key。
     *
     * @return message key
     */
    public String labelKey() {
        return labelKey;
    }

    /**
     * 是否属于「已授权」语义（用于图标与强调色的选择）。
     *
     * @return true 表示允许（本次或持续）
     */
    public boolean isAllowed() {
        return this == ALLOWED_ONCE || this == ALWAYS_ALLOWED;
    }
}
