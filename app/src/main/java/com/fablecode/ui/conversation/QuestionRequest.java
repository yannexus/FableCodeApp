package com.fablecode.ui.conversation;

import java.util.List;

/**
 * 一条待处理的提问（行内问题块，原型 {@code .approval} 同族）。
 *
 * <p>它不是权限审批：Agent 是在提问而不是请求执行权限，用户需要对若干字段作答后
 * Agent 才会继续。仍插在触发它的工具活动之后，由用户决定作答 / 取消。</p>
 *
 * @param requestId 应用内请求 ID（应答时回传，不展示）
 * @param toolName  触发提问的工具名（Agent 原文，不翻译）
 * @param question  提问文案（Agent 提供，不翻译）
 * @param fields    提问字段（选项 / 自定义标记 / 类型）
 * @param pendingCount 除本条之外仍在排队的提问数
 */
public record QuestionRequest(String requestId, String toolName, String question,
                              List<QuestionField> fields, int pendingCount)
        implements ConversationItem {

    /**
     * 规范化字段：文本不为 null，字段不可变，计数不为负。
     */
    public QuestionRequest {
        requestId = requestId == null ? "" : requestId;
        toolName = toolName == null ? "" : toolName;
        question = question == null ? "" : question;
        fields = fields == null ? List.of() : List.copyOf(fields);
        pendingCount = Math.max(0, pendingCount);
    }

    /**
     * 是否还有排队的提问。
     *
     * @return true 表示存在额外待处理提问
     */
    public boolean hasPendingMore() {
        return pendingCount > 0;
    }

    /**
     * 是否提供可作答的字段。
     *
     * @return true 表示至少有一个字段
     */
    public boolean hasFields() {
        return !fields.isEmpty();
    }
}
