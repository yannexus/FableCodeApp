package com.fablecode.acp;

/**
 * Agent 代读文件失败：带 JSON-RPC 错误码，由 {@link AcpClient} 原样回传给 Agent。
 *
 * <p>参数类问题（路径非法、越界、二进制、过大）统一用 {@code -32602}，让 Agent 能把
 * 「这个文件读不了」与客户端内部故障区分开。</p>
 */
final class AcpFileAccessException extends RuntimeException {

    /** JSON-RPC 错误码。 */
    private final int code;

    /**
     * 创建异常。
     *
     * @param code    JSON-RPC 错误码
     * @param message 错误说明（会回传给 Agent，不含本机敏感路径以外的信息）
     */
    AcpFileAccessException(int code, String message) {
        super(message);
        this.code = code;
    }

    /**
     * JSON-RPC 错误码。
     *
     * @return 错误码
     */
    int code() {
        return code;
    }
}
