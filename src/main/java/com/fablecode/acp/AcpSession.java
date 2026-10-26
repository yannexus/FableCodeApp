package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * {@code session/new} 结果。
 *
 * @param sessionId     会话 ID
 * @param configOptions 会话配置选项原始 JSON（模型、推理强度、模式等）
 */
public record AcpSession(String sessionId, JsonNode configOptions) {
}
