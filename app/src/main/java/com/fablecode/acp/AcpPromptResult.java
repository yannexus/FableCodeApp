package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;

/**
 * {@code session/prompt} 结果。
 *
 * @param stopReason 停止原因，如 {@code end_turn}、{@code cancelled}
 * @param raw        完整响应结果
 */
public record AcpPromptResult(String stopReason, JsonNode raw) {

    /** 解析 {@code errorMessage} 里嵌套的 JSON 错误对象。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 是否为失败型终态：Agent 明确拒绝或报错（配额耗尽、内容策略、上游服务错误等）。
     *
     * <p>这类回合不会产出正文内容，不能当成正常回合完成静默收尾。</p>
     *
     * @return true 表示本次提示词失败
     */
    public boolean refused() {
        return "refusal".equals(stopReason) || "error".equals(stopReason);
    }

    /**
     * Agent 在 {@code errorMessage} 中给出的可读失败说明；没有时为空串。
     *
     * <p>部分 Agent（如 CodeBuddy）把错误响应序列化成 JSON 字符串放在
     * {@code errorMessage}：{@code {"code":-32003,"message":"429 ...","data":{...}}}；
     * 这里优先取其中的 {@code message}，解析不了时退回原文。</p>
     *
     * @return 可读错误说明
     */
    public String errorDetail() {
        if (raw == null) {
            return "";
        }
        JsonNode message = raw.get("errorMessage");
        if (message == null || message.isNull()) {
            return "";
        }
        if (message.isObject()) {
            return message.path("message").asText("");
        }
        String text = message.asText("").strip();
        if (text.isEmpty()) {
            return "";
        }
        try {
            JsonNode parsed = MAPPER.readTree(text);
            if (parsed != null && parsed.isObject()) {
                String nested = parsed.path("message").asText("");
                if (!nested.isBlank()) {
                    return nested;
                }
                String errorNested = parsed.path("error").path("message").asText("");
                if (!errorNested.isBlank()) {
                    return errorNested;
                }
            }
        } catch (IOException ignored) {
            // 不是 JSON：按原文展示。
        }
        return text;
    }
}
