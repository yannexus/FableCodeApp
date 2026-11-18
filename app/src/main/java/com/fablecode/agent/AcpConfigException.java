package com.fablecode.agent;

/**
 * Agent 配置加载或校验失败时抛出。
 */
public class AcpConfigException extends RuntimeException {

    /**
     * 创建配置异常。
     *
     * @param message 英文诊断信息
     * @param cause   原始异常
     */
    public AcpConfigException(String message, Throwable cause) {
        super(message, cause);
    }
}
