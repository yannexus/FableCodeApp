package com.fablecode.acp;

/**
 * 权限决策处理器。
 *
 * <p>桌面端由审批对话框实现；M1 测试可使用自动选择或拒绝策略。实现可能阻塞，因此
 * 由 {@link AcpClient} 在独立的权限线程上调用，不阻塞协议读线程。</p>
 */
@FunctionalInterface
public interface AcpPermissionHandler {

    /**
     * 决定权限请求。
     *
     * @param request 权限请求
     * @return 决策；不得返回 {@code null}
     */
    AcpPermissionDecision decide(AcpPermissionRequest request);

    /**
     * 默认拒绝策略：优先选择 reject_once / reject_always，没有拒绝选项时返回 cancelled。
     *
     * <p>这是安全默认值，绝不自动允许工具执行。</p>
     *
     * @return 拒绝处理器
     */
    static AcpPermissionHandler denyAll() {
        return request -> request.firstOption("reject_once")
                .or(() -> request.firstOption("reject_always"))
                .map(option -> AcpPermissionDecision.select(option.optionId()))
                .orElseGet(AcpPermissionDecision::cancelled);
    }
}
