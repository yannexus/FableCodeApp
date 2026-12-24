package com.fablecode.logging;

import java.util.logging.Handler;
import java.util.logging.LogRecord;

/**
 * 单通道 JUL Handler：把 {@link LogRecord} 转换为 {@link LogEvent} 并交给异步 writer。
 *
 * <p>Handler 只做级别过滤与事件构造，不做磁盘 IO。</p>
 */
final class ChannelLogHandler extends Handler {

    /** 所属通道。 */
    private final LogChannel channel;

    /** 异步 writer。 */
    private final AsyncLogWriter writer;

    /**
     * 创建通道 Handler。
     *
     * @param channel 通道
     * @param writer  异步 writer
     */
    ChannelLogHandler(LogChannel channel, AsyncLogWriter writer) {
        this.channel = channel;
        this.writer = writer;
        setLevel(java.util.logging.Level.ALL);
    }

    /**
     * 发布一条日志记录。
     *
     * @param record JUL 日志记录
     */
    @Override
    public void publish(LogRecord record) {
        if (record == null || !isLoggable(record)) {
            return;
        }
        LogContext.Context context = LogContext.current();
        LogEvent event = new LogEvent(
                record.getInstant(),
                LogLevel.fromJul(record.getLevel()),
                channel,
                Thread.currentThread().getName(),
                record.getLoggerName(),
                record.getMessage(),
                record.getThrown(),
                context.sessionId(),
                context.agentId(),
                context.requestId());
        writer.submit(event);
    }

    /**
     * 刷新异步 writer。
     */
    @Override
    public void flush() {
        writer.flush();
    }

    /**
     * Handler 关闭；writer 生命周期由 {@link LogSystem} 管理。
     */
    @Override
    public void close() {
        // 不在此关闭共享 writer
    }
}
