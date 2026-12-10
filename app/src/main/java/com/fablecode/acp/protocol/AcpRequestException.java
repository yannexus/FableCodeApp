package com.fablecode.acp.protocol;

/**
 * ACP 请求失败时抛出。
 *
 * <p>包含 JSON-RPC 错误码与原始错误消息；异常消息用于日志定位，并作为失败事件的技术详情，
 * 经脱敏与限长后在错误块中展示（不直接拼进标题）。</p>
 */
public class AcpRequestException extends RuntimeException {

    /** JSON-RPC 错误码；非协议错误（超时、进程退出等）使用 -1。 */
    private final int code;

    /**
     * 创建协议错误。
     *
     * @param code    JSON-RPC 错误码
     * @param message 错误消息
     */
    public AcpRequestException(int code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * 创建协议错误并保留原始原因。
     *
     * @param code    JSON-RPC 错误码
     * @param message 错误消息
     * @param cause   原始异常
     */
    public AcpRequestException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    /**
     * 创建传输层错误。
     *
     * @param message 错误消息
     * @param cause   原始异常
     */
    public AcpRequestException(String message, Throwable cause) {
        super(message, cause);
        this.code = -1;
    }

    /**
     * 获取 JSON-RPC 错误码。
     *
     * @return 错误码
     */
    public int code() {
        return code;
    }
}
