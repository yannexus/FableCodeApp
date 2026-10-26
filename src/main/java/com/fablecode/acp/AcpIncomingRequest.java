package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Agent 发起的 JSON-RPC 请求（客户端需响应）。
 *
 * @param id     请求 ID（原样回传）
 * @param method 方法名，如 {@code session/request_permission}
 * @param params 参数
 */
public record AcpIncomingRequest(JsonNode id, String method, JsonNode params) {
}
