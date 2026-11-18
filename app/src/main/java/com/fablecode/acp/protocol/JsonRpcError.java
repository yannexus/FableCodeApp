package com.fablecode.acp.protocol;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * JSON-RPC 错误对象。
 *
 * @param code    错误码
 * @param message 错误消息（协议原文，不翻译）
 * @param data    附加数据；允许为 null
 */
public record JsonRpcError(int code, String message, JsonNode data) {
}
