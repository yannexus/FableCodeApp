package com.fablecode.ui.conversation;

/**
 * 对话流中的一条条目（原型 {@code .thread} 的直接子元素）。
 *
 * <p>六种：消息（用户或 Agent，内含工具活动）、系统提示行、行内审批块、审批结果行、
 * 行内提问块、提问结果行、错误/降级提示块。用 sealed 而不是「任意 JPanel 塞进列表」：
 * 视图层的 switch 会在编译期提醒补分支，新增条目类型不会静默漏渲染。</p>
 */
public sealed interface ConversationItem
        permits ChatMessage, SystemNote, ApprovalRequest, ApprovalResult, ErrorNotice,
                QuestionRequest, QuestionResult {
}
