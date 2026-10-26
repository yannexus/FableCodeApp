package com.fablecode.acp;

/**
 * Agent 发起的请求处理器。
 *
 * <p>M1 阶段由 {@link AcpClient} 统一回复「方法不支持」；权限审批在 M3 接入。</p>
 */
@FunctionalInterface
public interface AcpIncomingRequestHandler {

    /**
     * 处理 Agent 请求。
     *
     * @param request    请求
     * @param connection 当前连接，用于回传结果或错误
     */
    void handle(AcpIncomingRequest request, AcpConnection connection);
}
