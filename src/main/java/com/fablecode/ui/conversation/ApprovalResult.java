package com.fablecode.ui.conversation;

/**
 * 一条已决定的审批结果（原型 {@code .approval-result}）。
 *
 * <p>决定后审批块就地收起成这一行，留在会话里供回溯：不弹成功 toast，也不把结果包装成
 * Agent 消息（{@code UI_DESIGN.md} §7.2）。</p>
 *
 * @param toolName 工具名（不翻译）
 * @param target   目标（不翻译，空串表示未指定）
 * @param decision 结果语义；{@code null} 表示协议自定义选项（语义未知，按中性呈现）
 * @param label    自定义选项的原始文案（Agent 提供，不翻译）；已知语义时为空串
 */
public record ApprovalResult(String toolName, String target, ApprovalDecision decision,
                             String label) implements ConversationItem {

    /**
     * 规范化：语义与文案至少要有一个，否则退回「已取消」这一确定状态。
     */
    public ApprovalResult {
        toolName = toolName == null ? "" : toolName;
        target = target == null ? "" : target;
        label = label == null ? "" : label;
        if (decision == null && label.isBlank()) {
            decision = ApprovalDecision.CANCELLED;
        }
    }

    /**
     * 创建已知语义的结果。
     *
     * @param toolName 工具名
     * @param target   目标
     * @param decision 结果
     * @return 结果
     */
    public static ApprovalResult of(String toolName, String target, ApprovalDecision decision) {
        return new ApprovalResult(toolName, target, decision, "");
    }

    /**
     * 创建协议自定义选项的结果（语义未知，只保留原始文案）。
     *
     * @param toolName 工具名
     * @param target   目标
     * @param label    选项原始文案
     * @return 结果
     */
    public static ApprovalResult custom(String toolName, String target, String label) {
        return new ApprovalResult(toolName, target, null, label);
    }

    /**
     * 是否为协议自定义选项（无 allow/reject 语义）。
     *
     * @return true 表示语义未知
     */
    public boolean isCustom() {
        return decision == null;
    }

    /**
     * 结果行副标题：{@code tool · target}（目标缺失时只显示工具名）。
     *
     * @param separator 分隔符（原型为 {@code " · "}）
     * @return 副标题文本
     */
    public String summary(String separator) {
        if (target.isBlank()) {
            return toolName;
        }
        return toolName.isBlank() ? target : toolName + separator + target;
    }
}
