package com.fablecode.acp;

import java.util.Map;

/**
 * 提问的回答结果。
 *
 * <p>{@code accepted=true} 时 {@code content} 携带字段键 → 答案的映射（含自定义答案键），
 * 由客户端拼出后原样回传给 Agent；{@code accepted=false} 表示用户取消 / 拒绝，Agent 据此取消提问。</p>
 *
 * @param accepted 是否接受回答（用户作答后为 true；取消为 false）
 * @param content  字段答案内容；未接受时为空
 */
public record AcpQuestionAnswer(boolean accepted, Map<String, Object> content) {

    /**
     * 创建一次接受回答的结果。
     *
     * @param content 字段答案内容
     * @return 回答结果
     */
    public static AcpQuestionAnswer accepted(Map<String, Object> content) {
        return new AcpQuestionAnswer(true, content == null ? Map.of() : content);
    }

    /**
     * 创建取消回答的结果。
     *
     * @return 取消结果
     */
    public static AcpQuestionAnswer cancelled() {
        return new AcpQuestionAnswer(false, Map.of());
    }

    /**
     * 是否接受回答。
     *
     * @return true 表示接受
     */
    public boolean isAccepted() {
        return accepted;
    }
}
