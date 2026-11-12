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
 * <p>只读取内存环形缓冲，不碰日志文件；文本已在写入侧渲染，UI 不再拼接。</p>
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
                    // 环形缓冲保存的是原文，展示前按落盘同一套规则脱敏。
                    LogRedactor.redact(event.message())));
        }
        return rows;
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
