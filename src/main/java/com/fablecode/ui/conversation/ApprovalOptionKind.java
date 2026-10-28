package com.fablecode.ui.conversation;

/**
 * 审批选项的语义档位。
 *
 * <p>只用于决定按钮的视觉权重与排列，<b>不参与协议应答</b>——应答时必须回传
 * {@link ApprovalOption#optionId()} 原文（{@code UI_DESIGN.md} §7.2：不能创建协议不存在的
 * reject/allow ID）。因此未知的自定义选项一律归入 {@link #OTHER}，按原始名称展示。</p>
 */
public enum ApprovalOptionKind {

    /** 仅允许本次请求（视觉主按钮）。 */
    ALLOW_ONCE,

    /** 本会话内对该工具持续允许（<b>不是</b>主按钮，也不用成功绿）。 */
    ALLOW_ALWAYS,

    /** 拒绝该请求（与「取消整个请求」是不同语义）。 */
    REJECT,

    /** 协议自定义选项：按原始名称展示，不加视觉倾向。 */
    OTHER
}
