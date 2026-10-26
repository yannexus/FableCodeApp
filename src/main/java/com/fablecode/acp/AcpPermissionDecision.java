package com.fablecode.acp;

/**
 * 权限决策。
 *
 * @param optionId 选中的选项 ID；{@code null} 表示取消（cancelled outcome）
 */
public record AcpPermissionDecision(String optionId) {

    /**
     * 选择某个选项。
     *
     * @param optionId 选项 ID
     * @return 决策
     */
    public static AcpPermissionDecision select(String optionId) {
        if (optionId == null || optionId.isBlank()) {
            throw new IllegalArgumentException("optionId must not be blank");
        }
        return new AcpPermissionDecision(optionId);
    }

    /**
     * 取消当前权限请求。
     *
     * @return 取消决策
     */
    public static AcpPermissionDecision cancelled() {
        return new AcpPermissionDecision(null);
    }

    /**
     * 是否为取消。
     *
     * @return 取消为 {@code true}
     */
    public boolean isCancelled() {
        return optionId == null;
    }
}
