package com.fablecode.ui.conversation;

/**
 * 协议返回的一个审批选项。
 *
 * @param optionId 协议选项 ID（应答时原样回传，不能改写）
 * @param label    按钮文案，<b>原样展示 Agent 提供文本，不翻译</b>
 * @param kind     语义档位（仅用于视觉权重，不参与应答）
 */
public record ApprovalOption(String optionId, String label, ApprovalOptionKind kind) {

    /**
     * 规范化字段，避免视图层出现 null 分支。
     */
    public ApprovalOption {
        optionId = optionId == null ? "" : optionId;
        label = label == null ? "" : label;
        kind = kind == null ? ApprovalOptionKind.OTHER : kind;
    }

    /**
     * 创建允许一次选项。
     *
     * @param optionId 协议选项 ID
     * @param label    按钮文案
     * @return 选项
     */
    public static ApprovalOption allowOnce(String optionId, String label) {
        return new ApprovalOption(optionId, label, ApprovalOptionKind.ALLOW_ONCE);
    }

    /**
     * 创建始终允许选项。
     *
     * @param optionId 协议选项 ID
     * @param label    按钮文案
     * @return 选项
     */
    public static ApprovalOption allowAlways(String optionId, String label) {
        return new ApprovalOption(optionId, label, ApprovalOptionKind.ALLOW_ALWAYS);
    }

    /**
     * 创建拒绝选项。
     *
     * @param optionId 协议选项 ID
     * @param label    按钮文案
     * @return 选项
     */
    public static ApprovalOption reject(String optionId, String label) {
        return new ApprovalOption(optionId, label, ApprovalOptionKind.REJECT);
    }
}
