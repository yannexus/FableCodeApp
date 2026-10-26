package com.fablecode.acp.protocol;

/**
 * JSON-RPC 2.0 消息顶层类型。
 */
public sealed interface JsonRpcMessage permits AcpRequest, AcpResponse, AcpNotification {

    /** JSON-RPC 协议版本，固定为 2.0。 */
    String JSON_RPC_VERSION = "2.0";

    /**
     * 协议版本字段。
     *
     * @return 固定为 {@code 2.0}
     */
    String jsonrpc();
}
