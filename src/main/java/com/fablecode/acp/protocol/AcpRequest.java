package com.fablecode.acp.protocol;

/**
 * JSON-RPC 请求。
 *
 * @param jsonrpc 协议版本
 * @param id      请求 ID，由客户端递增生成
 * @param method  方法名，如 {@code initialize}、{@code session/new}
 * @param params  参数对象；允许为 null
 */
public record AcpRequest(String jsonrpc, long id, String method, Object params) implements JsonRpcMessage {

    /**
     * 归一化协议版本，避免调用方重复填写。
     */
    public AcpRequest {
        jsonrpc = jsonrpc == null ? JSON_RPC_VERSION : jsonrpc;
    }

    /**
     * 创建标准 JSON-RPC 2.0 请求。
     *
     * @param id     请求 ID
     * @param method 方法名
     * @param params 参数对象
     * @return 请求
     */
    public static AcpRequest of(long id, String method, Object params) {
        return new AcpRequest(JSON_RPC_VERSION, id, method, params);
    }
}
