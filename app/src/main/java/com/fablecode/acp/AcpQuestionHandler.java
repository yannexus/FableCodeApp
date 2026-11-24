package com.fablecode.acp;

/**
 * 提问决策处理器。
 *
 * <p>桌面端由用户通过行内问题块作答；与权限审批同理，实现可能阻塞，由
 * {@link AcpClient} 在独立的决策线程上调用，不阻塞协议读线程。</p>
 */
@FunctionalInterface
public interface AcpQuestionHandler {

    /**
     * 决定一次提问的回答。
     *
     * @param request 提问请求
     * @return 回答；取消时返回 {@link AcpQuestionAnswer#cancelled()}
     */

    AcpQuestionAnswer decide(AcpElicitationRequest request);

    /**
     * 默认拒绝策略：所有提问都自动取消，不自动作答。
     *
     * @return 取消处理器
     */
    static AcpQuestionHandler cancelledAll() {
        return request -> AcpQuestionAnswer.cancelled();
    }
}
