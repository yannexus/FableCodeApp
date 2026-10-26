package com.fablecode.acp.protocol;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * JSON-RPC 通知（无 id，不需要响应）。
 *
 * @param jsonrpc 协议版本
 * @param method  方法名，如 {@code session/update}
 * @param params  参数对象
 */
public record AcpNotification(String jsonrpc, String method, JsonNode params)
        implements JsonRpcMessage {

    /**
     * 归一化协议版本。
     */
    public AcpNotification {
        jsonrpc = jsonrpc == null ? JSON_RPC_VERSION : jsonrpc;
    }
}
