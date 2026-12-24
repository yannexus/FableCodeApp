package com.fablecode.logging;

import java.time.Instant;
import java.util.Objects;

/**
 * 一条结构化日志事件。
 *
 * @param timestamp  发生时间
 * @param level      级别
 * @param channel    通道
 * @param threadName 线程名
 * @param loggerName logger 名称
 * @param message    已渲染的日志文本（英文）
 * @param thrown     异常；允许为 null
 * @param sessionId  会话 id；未知为空串
 * @param agentId    Agent id；未知为空串
 * @param requestId  请求 / 回合 id；未知为空串
 */
public record LogEvent(
        Instant timestamp,
        LogLevel level,
        LogChannel channel,
        String threadName,
        String loggerName,
        String message,
        Throwable thrown,
        String sessionId,
        String agentId,
        String requestId) {

    /**
     * 兼容旧调用：不携带结构化上下文。
     */
    public LogEvent(Instant timestamp, LogLevel level, LogChannel channel, String threadName,
                    String loggerName, String message, Throwable thrown) {
        this(timestamp, level, channel, threadName, loggerName, message, thrown, "", "", "");
    }

    /**
     * 归一化必填字段，避免写入阶段出现 null。
     */
    public LogEvent {
        Objects.requireNonNull(timestamp, "timestamp");
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(channel, "channel");
        threadName = threadName == null ? "" : threadName;
        loggerName = loggerName == null ? "" : loggerName;
        message = message == null ? "" : message;
        sessionId = sessionId == null ? "" : sessionId;
        agentId = agentId == null ? "" : agentId;
        requestId = requestId == null ? "" : requestId;
    }
}
