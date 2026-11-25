package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 提问编解码策略：把不同 Agent 的提问报文翻译成统一的字段模型，并把用户答案编回协议回传内容。
 *
 * <p>FableCode 不自研 Agent，question 的报文形状由各家 Agent 决定；本接口把差异收拢到一处，
 * 让 {@link AcpSessionService} 与 UI 只面对统一的 {@link QuestionField} / 答案映射：</p>
 * <ul>
 *   <li>{@link OpenCodeQuestionCodec}：ACP {@code elicitation/create}，JSON Schema 表单
 *       （{@code oneOf[].const} / {@code items.anyOf} / 根级 {@code required} / {@code <key>_custom}）。</li>
 *   <li>{@link CodeBuddyQuestionCodec}：{@code AskUserQuestion} 经 {@code session/request_permission}
 *       携带的 {@code toolCall.rawInput.questions[]}。</li>
 * </ul>
 *
 * <p>选择策略见 {@link #forPayload(JsonNode)}：按报文形状探测，调用方也可显式指定。</p>
 */
public interface QuestionCodec {

    /** OpenCode 表单提问编解码器。 */
    QuestionCodec OPENCODE = new OpenCodeQuestionCodec();

    /** CodeBuddy AskUserQuestion 编解码器。 */
    QuestionCodec CODEBUDDY = new CodeBuddyQuestionCodec();

    /**
     * 策略标识（日志 / 回传分流用）。
     *
     * @return 标识
     */
    String id();

    /**
     * 是否能解析该报文。
     *
     * @param payload 协议原文（schema 或 toolCall.rawInput）
     * @return true 表示可解析
     */
    boolean supports(JsonNode payload);

    /**
     * 提取提问文案。
     *
     * @param payload 协议原文
     * @return 文案；没有时返回空串
     */
    String parseQuestion(JsonNode payload);

    /**
     * 把报文解析成统一字段。
     *
     * @param payload 协议原文
     * @return 字段列表；无法解析时返回空列表
     */
    java.util.List<AcpSessionService.QuestionField> parseFields(JsonNode payload);

    /**
     * 按报文形状推断使用哪个编解码器。
     *
     * @param payload 协议原文
     * @return 命中的编解码器；都没命中时按 OpenCode 处理（保持既有行为）
     */
    static QuestionCodec forPayload(JsonNode payload) {
        if (CODEBUDDY.supports(payload)) {
            return CODEBUDDY;
        }
        return OPENCODE;
    }
}
