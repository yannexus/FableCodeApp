package com.fablecode.ui.shell;

import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogLevel;
import com.fablecode.logging.LogRedactor;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 日志事件 → 抽屉行。
 *
 * <p>只读取内存环形缓冲，不碰日志文件；正文按落盘同一规则脱敏，结构化上下文作为前缀展示。</p>
 */
final class LogModelMapper {

    /** 抽屉时间列格式。 */
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
            .withZone(ZoneId.systemDefault());

    /** 工具类禁止实例化。 */
    private LogModelMapper() {
    }

    /**
     * 取最近若干条日志（保持时间顺序）。
     *
     * @param events 事件
     * @param limit  最多条数
     * @return 抽屉行
     */
    static List<WorkbenchModel.LogEntry> rows(List<LogEvent> events, int limit) {
        if (events == null || events.isEmpty()) {
            return List.of();
        }
        int from = Math.max(0, events.size() - Math.max(1, limit));
        List<WorkbenchModel.LogEntry> rows = new ArrayList<>(events.size() - from);
        for (LogEvent event : events.subList(from, events.size())) {
            rows.add(new WorkbenchModel.LogEntry(
                    TIME.format(event.timestamp()),
                    level(event.level()),
                    "[" + event.channel().name().toLowerCase(Locale.ROOT).replace('_', '-') + "]",
                    // 环形缓冲保存的是原文，展示前按落盘同一套规则脱敏并附带上下文。
                    message(event)));
        }
        return rows;
    }

    /**
     * 展示用正文：上下文前缀 + 脱敏消息。
     *
     * @param event 日志事件
     * @return 展示文本
     */
    private static String message(LogEvent event) {
        StringBuilder text = new StringBuilder();
        boolean hasContext = !event.sessionId().isBlank() || !event.agentId().isBlank()
                || !event.requestId().isBlank();
        if (hasContext) {
            text.append('[');
            boolean first = true;
            if (!event.sessionId().isBlank()) {
                text.append("session=").append(event.sessionId());
                first = false;
            }
            if (!event.agentId().isBlank()) {
                if (!first) {
                    text.append(' ');
                }
                text.append("agent=").append(event.agentId());
                first = false;
            }
            if (!event.requestId().isBlank()) {
                if (!first) {
                    text.append(' ');
                }
                text.append("request=").append(event.requestId());
            }
            text.append("] ");
        }
        text.append(LogRedactor.redact(event.message()));
        return text.toString();
    }

    /**
     * 级别展示值；TRACE 收进 DEBUG（抽屉没有 TRACE 样式）。
     *
     * @param level 级别
     * @return DEBUG / INFO / WARN / ERROR
     */
    private static String level(LogLevel level) {
        return switch (level) {
            case TRACE, DEBUG -> "DEBUG";
            case INFO -> "INFO";
            case WARN -> "WARN";
            case ERROR -> "ERROR";
        };
    }
}
