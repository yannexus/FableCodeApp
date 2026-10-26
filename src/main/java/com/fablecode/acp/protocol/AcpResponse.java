package com.fablecode.acp.protocol;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * JSON-RPC 响应。
 *
 * <p>{@code result} 与 {@code error} 互斥；成功时 {@code error} 为 null。</p>
 *
 * @param jsonrpc 协议版本
 * @param id      对应请求 ID
 * @param result  成功结果
 * @param error   错误对象
 */
public record AcpResponse(String jsonrpc, long id, JsonNode result, JsonRpcError error)
        implements JsonRpcMessage {

    /**
     * 归一化协议版本。
     */
    public AcpResponse {
        jsonrpc = jsonrpc == null ? JSON_RPC_VERSION : jsonrpc;
    }

    /**
     * 是否成功。
     *
     * @return 无错误对象时为 {@code true}
     */
    public boolean isSuccess() {
        return error == null;
    }
}
