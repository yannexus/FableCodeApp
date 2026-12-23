package com.fablecode.acp.protocol;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * ACP 请求失败时抛出。
 *
 * <p>包含 JSON-RPC 错误码、原始错误消息与可选错误 {@code data}（例如 auth_required 的
 * {@code authMethods}）；异常消息用于日志定位，并作为失败事件的技术详情，
 * 经脱敏与限长后在错误块中展示（不直接拼进标题）。</p>
 */
public class AcpRequestException extends RuntimeException {

    /** JSON-RPC 错误码；非协议错误（超时、进程退出等）使用 -1。 */
    private final int code;

    /** JSON-RPC 错误 data；无数据时为 null。 */
    private final JsonNode data;

    /**
     * 创建协议错误。
     *
     * @param code    JSON-RPC 错误码
     * @param message 错误消息
     */
    public AcpRequestException(int code, String message) {
        this(code, message, (JsonNode) null);
    }

    /**
     * 创建协议错误并保留错误 data。
     *
     * @param code    JSON-RPC 错误码
     * @param message 错误消息
     * @param data    错误 data；可为 null
     */
    public AcpRequestException(int code, String message, JsonNode data) {
        super(message);
        this.code = code;
        this.data = data;
    }

    /**
     * 创建协议错误并保留原始原因。
     *
     * @param code    JSON-RPC 错误码
     * @param message 错误消息
     * @param cause   原始异常
     */
    public AcpRequestException(int code, String message, Throwable cause) {
        this(code, message, cause, null);
    }

    /**
     * 创建协议错误并同时保留原始原因与错误 data。
     *
     * @param code    JSON-RPC 错误码
     * @param message 错误消息
     * @param cause   原始异常
     * @param data    错误 data；可为 null
     */
    public AcpRequestException(int code, String message, Throwable cause, JsonNode data) {
        super(message, cause);
        this.code = code;
        this.data = data;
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
        this.data = null;
    }

    /**
     * 获取 JSON-RPC 错误码。
     *
     * @return 错误码
     */
    public int code() {
        return code;
    }

    /**
     * 获取 JSON-RPC 错误 data。
     *
     * @return 错误 data；没有时为 null
     */
    public JsonNode data() {
        return data;
    }
}