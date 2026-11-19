package com.fablecode.acp;

/**
 * ACP 通知日志聚合器：把同一方法的连续通知合并成一条带计数的日志。
 *
 * <p>{@code session/load} 回放时每条 {@code session/update} 都会产生一条通知日志，
 * 长会话可达上千条，日志抽屉与磁盘都被同样的文本刷满。聚合器按方法分组、以 1 秒
 * 为窗口结算：窗口内的重复通知只输出一行 {@code count=...} 摘要，方法切换、
 * 请求响应到达或连接结束时立即结算剩余窗口。</p>
 *
 * <p>只在 ACP 读取线程使用，不做同步。</p>
 */
final class NotificationLogAggregator {

    /** 单个聚合窗口的时长（纳秒）。 */
    private static final long WINDOW_NANOS = 1_000_000_000L;

    /** 当前窗口的方法名；空串表示没有待结算窗口。 */
    private String method = "";

    /** 当前窗口累计的通知条数。 */
    private int count;

    /** 窗口首条通知的时间。 */
    private long windowStartNanos;

    /** 窗口最后一条通知的时间。 */
    private long windowEndNanos;

    /**
     * 记录一条通知，返回本窗口需要输出的日志行。
     *
     * <p>同一方法且未空闲超过窗口时只累计计数；窗口到时、方法切换或空闲超过窗口时
     * 结算上一条日志行。首条通知不立即输出，避免回放刚开始就多一行只有
     * {@code count=1} 的噪声。</p>
     *
     * @param method   通知方法名
     * @param nowNanos 当前时间（{@link System#nanoTime()}）
     * @return 需要输出的日志行；窗口尚未结算时为 {@code null}
     */
    String record(String method, long nowNanos) {
        String value = method == null ? "" : method;
        if (value.equals(this.method) && nowNanos - windowEndNanos <= WINDOW_NANOS) {
            count++;
            windowEndNanos = nowNanos;
            if (nowNanos - windowStartNanos < WINDOW_NANOS) {
                return null;
            }
            String line = render();
            reset();
            return line;
        }
        String line = render();
        reset();
        this.method = value;
        this.count = 1;
        this.windowStartNanos = nowNanos;
        this.windowEndNanos = nowNanos;
        return line;
    }

    /**
     * 结算当前窗口（方法切换、请求响应到达或连接结束时调用）。
     *
     * @return 需要输出的日志行；没有待结算窗口时为 {@code null}
     */
    String flush() {
        String line = render();
        reset();
        return line;
    }

    /**
     * 渲染当前窗口；单条通知沿用原格式，多条附计数与窗口时长。
     *
     * @return 日志行；窗口为空时为 {@code null}
     */
    private String render() {
        if (method.isEmpty() || count == 0) {
            return null;
        }
        if (count == 1) {
            return "notification_received method=" + method;
        }
        long elapsedMs = Math.max(0L, (windowEndNanos - windowStartNanos) / 1_000_000L);
        return "notification_received method=" + method + " count=" + count
                + " window_ms=" + elapsedMs;
    }

    /** 清空窗口状态。 */
    private void reset() {
        method = "";
        count = 0;
        windowStartNanos = 0L;
        windowEndNanos = 0L;
    }
}
