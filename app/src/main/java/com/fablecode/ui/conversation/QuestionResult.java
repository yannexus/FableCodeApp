package com.fablecode.ui.conversation;

/**
 * 一次提问的已决结果（行内问题块收起后的回溯行）。
 *
 * <p>决定后问题块就地收起成这一行：作答成功 / 用户取消都保留在会话里供回溯，不弹成功 toast，
 * 也不把结果包装成 Agent 消息。</p>
 *
 * @param toolName 工具名（不翻译）
 * @param question 提问文案（不翻译）
 * @param answered 是否被用户作答
 */
public record QuestionResult(String toolName, String question, boolean answered)
        implements ConversationItem {

    /**
     * 规范化字段，避免视图层出现 null 分支。
     */
    public QuestionResult {
        toolName = toolName == null ? "" : toolName;
        question = question == null ? "" : question;
    }
}
