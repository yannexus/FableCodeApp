package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Agent 发起的提问（ACP {@code elicitation/create}；OpenCode 的 {@code question} 工具走表单提问）。
 *
 * <p>与权限请求不同，提问带有自由字段集合：Agent 给出每个字段的标题 / 选项 / 自定义标记，
 * 由客户端（本应用）收集答案后回传。</p>
 *
 * @param sessionId    会话 ID
 * @param elicitationId 提问 ID
 * @param toolCallId   来源工具调用 ID；未知时为空串
 * @param message      提问文案（Agent 提供，不翻译）
 * @param requestedSchema 表单字段 schema（JSON Schema 对象形态）
 * @param raw          原始 params，便于日志与诊断
 */
public record AcpElicitationRequest(
        String sessionId,
        String elicitationId,
        String toolCallId,
        String message,
        JsonNode requestedSchema,
        JsonNode raw) {

    /**
     * 归一化必填字段。
     */
    public AcpElicitationRequest {
        sessionId = sessionId == null ? "" : sessionId;
        elicitationId = elicitationId == null ? "" : elicitationId;
        toolCallId = toolCallId == null ? "" : toolCallId;
        message = message == null ? "" : message;
    }
}
