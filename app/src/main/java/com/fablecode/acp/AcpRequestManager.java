package com.fablecode.acp;

import com.fablecode.acp.protocol.AcpRequest;
import com.fablecode.acp.protocol.AcpResponse;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * ACP 请求 ID 生成与响应匹配。
 *
 * <p>每个请求注册一个 future；收到响应后按键移除并完成。超时可按请求指定，长请求（如
 * {@code session/prompt}）可以不设截止时间。连接关闭时统一失败，避免调用方无限等待。</p>
 */
public final class AcpRequestManager {

    /** 下一个请求 ID；首期从 1 开始，0 留给客户端自定义探测。 */
    private final AtomicLong nextId = new AtomicLong(1L);

    /** 待处理请求表：请求 ID → future。 */
    private final ConcurrentHashMap<Long, CompletableFuture<AcpResponse>> pending = new ConcurrentHashMap<>();

    /**
     * 创建并注册一个请求。
     *
     * @param method    方法名
     * @param params    参数
     * @param timeoutMs 超时毫秒数；{@code <= 0} 表示不设截止时间（靠取消或连接关闭结束）
     * @return 请求与待完成 future
     */
    public PendingRequest newRequest(String method, Object params, long timeoutMs) {
        long id = nextId.getAndIncrement();
        AcpRequest request = AcpRequest.of(id, method, params);
        CompletableFuture<AcpResponse> future = new CompletableFuture<>();
        if (timeoutMs > 0L) {
            future.orTimeout(timeoutMs, TimeUnit.MILLISECONDS);
        }
        pending.put(id, future);
        future.whenComplete((response, error) -> pending.remove(id));
        return new PendingRequest(request, future);
    }

    /**
     * 用响应完成对应请求。
     *
     * @param response 响应
     * @return 是否匹配到待处理请求
     */
    public boolean complete(AcpResponse response) {
        CompletableFuture<AcpResponse> future = pending.remove(response.id());
        if (future == null) {
            return false;
        }
        future.complete(response);
        return true;
    }

    /**
     * 让指定请求失败。
     *
     * @param id    请求 ID
     * @param cause 失败原因
     */
    public void fail(long id, Throwable cause) {
        CompletableFuture<AcpResponse> future = pending.remove(id);
        if (future != null) {
            future.completeExceptionally(cause);
        }
    }

    /**
     * 让所有待处理请求失败（连接关闭或进程退出）。
     *
     * @param cause 失败原因
     */
    public void failAll(Throwable cause) {
        pending.forEach((id, future) -> future.completeExceptionally(cause));
        pending.clear();
    }

    /**
     * 当前待处理请求数。
     *
     * @return 数量
     */
    public int pendingCount() {
        return pending.size();
    }

    /**
     * 待处理请求。
     *
     * @param request 请求对象
     * @param future  响应 future
     */
    public record PendingRequest(AcpRequest request, CompletableFuture<AcpResponse> future) {
    }
}
