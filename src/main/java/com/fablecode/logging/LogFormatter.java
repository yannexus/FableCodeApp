package com.fablecode.logging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 日志格式化：默认单行文本，可选 JSON Lines。
 *
 * <p>文本格式：{@code ISO-8601 时间 级别 [通道] [线程] logger - 消息}；异常另起堆栈。
 * 日志固定英文，写入前统一脱敏。</p>
 */
public final class LogFormatter {

    /** 时间格式：毫秒 + 时区偏移。 */
    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");

    /** 本地时区。 */
    private final ZoneId zoneId;

    /** 是否输出 JSON Lines。 */
    private final boolean jsonLines;

    /** JSON 序列化器；仅 JSON Lines 模式使用。 */
    private final ObjectMapper objectMapper;

    /**
     * 使用系统默认时区与文本格式创建格式化器。
     */
    public LogFormatter() {
        this(ZoneId.systemDefault(), false);
    }

    /**
     * 创建格式化器。
     *
     * @param jsonLines 是否输出 JSON Lines
     */
    public LogFormatter(boolean jsonLines) {
        this(ZoneId.systemDefault(), jsonLines);
    }

    /**
     * 指定时区与格式创建格式化器。
     *
     * @param zoneId    时区
     * @param jsonLines 是否输出 JSON Lines
     */
    public LogFormatter(ZoneId zoneId, boolean jsonLines) {
        this.zoneId = zoneId == null ? ZoneId.systemDefault() : zoneId;
        this.jsonLines = jsonLines;
        this.objectMapper = jsonLines ? new ObjectMapper() : null;
    }

    /**
     * 格式化一条日志事件。
     *
     * @param event 日志事件
     * @return 单行文本或 JSON 行；异常堆栈附加在后续行
     */
    public String format(LogEvent event) {
        return jsonLines ? formatJson(event) : formatText(event);
    }

    /**
     * 文本格式。
     *
     * @param event 日志事件
     * @return 文本行
     */
    private String formatText(LogEvent event) {
        StringBuilder line = new StringBuilder(192);
        line.append(timestamp(event))
                .append(' ')
                .append(String.format("%-5s", event.level().name()))
                .append(" [")
                .append(event.channel().name())
                .append("] [")
                .append(event.threadName())
                .append("] ")
                .append(event.loggerName())
                .append(" - ")
                .append(LogRedactor.redact(event.message()));
        if (event.thrown() != null) {
            line.append(System.lineSeparator()).append(LogRedactor.redactThrowable(event.thrown()));
        }
        line.append(System.lineSeparator());
        return line.toString();
    }

    /**
     * JSON Lines 格式；序列化失败时回退文本格式。
     *
     * @param event 日志事件
     * @return JSON 行
     */
    private String formatJson(LogEvent event) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("timestamp", timestamp(event));
        fields.put("level", event.level().name());
        fields.put("channel", event.channel().name());
        fields.put("thread", event.threadName());
        fields.put("logger", event.loggerName());
        fields.put("message", LogRedactor.redact(event.message()));
        if (event.thrown() != null) {
            fields.put("throwable", LogRedactor.redactThrowable(event.thrown()));
        }
        try {
            return objectMapper.writeValueAsString(fields) + System.lineSeparator();
        } catch (JsonProcessingException e) {
            return formatText(event);
        }
    }

    /**
     * 格式化时间戳。
     *
     * @param event 日志事件
     * @return ISO-8601 时间
     */
    private String timestamp(LogEvent event) {
        return TIMESTAMP_FORMAT.format(event.timestamp().atZone(zoneId));
    }
}
