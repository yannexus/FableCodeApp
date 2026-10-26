package com.fablecode.acp.protocol;

/**
 * JSON-RPC 2.0 标准错误码。
 */
public final class AcpErrorCodes {

    /** 解析错误。 */
    public static final int PARSE_ERROR = -32700;

    /** 无效请求。 */
    public static final int INVALID_REQUEST = -32600;

    /** 方法不存在。 */
    public static final int METHOD_NOT_FOUND = -32601;

    /** 参数无效。 */
    public static final int INVALID_PARAMS = -32602;

    /** 内部错误。 */
    public static final int INTERNAL_ERROR = -32603;

    /** 工具类禁止实例化。 */
    private AcpErrorCodes() {
    }
}
