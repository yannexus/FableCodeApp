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
                .append(event.loggerName());
        appendTextContext(line, event);
        line.append(" - ")
                .append(LogRedactor.redact(event.message()));
        if (event.thrown() != null) {
            line.append(System.lineSeparator()).append(LogRedactor.redactThrowable(event.thrown()));
        }
        line.append(System.lineSeparator());
        return line.toString();
    }

    /**
     * 文本格式：仅在存在结构化上下文时追加 [session=... agent=... request=...]。
     *
     * @param line  日志行缓冲
     * @param event 日志事件
     */
    private static void appendTextContext(StringBuilder line, LogEvent event) {
        boolean hasSession = !event.sessionId().isBlank();
        boolean hasAgent = !event.agentId().isBlank();
        boolean hasRequest = !event.requestId().isBlank();
        if (!hasSession && !hasAgent && !hasRequest) {
            return;
        }
        line.append(" [");
        boolean first = true;
        if (hasSession) {
            line.append("session=").append(event.sessionId());
            first = false;
        }
        if (hasAgent) {
            if (!first) {
                line.append(' ');
            }
            line.append("agent=").append(event.agentId());
            first = false;
        }
        if (hasRequest) {
            if (!first) {
                line.append(' ');
            }
            line.append("request=").append(event.requestId());
        }
        line.append(']');
    }

    /**
     * JSON Lines 格式；序列化失败时回退结构化兜底行。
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
        putJsonContext(fields, event);
        if (event.thrown() != null) {
            fields.put("throwable", LogRedactor.redactThrowable(event.thrown()));
        }
        try {
            return objectMapper.writeValueAsString(fields) + System.lineSeparator();
        } catch (JsonProcessingException e) {
            // JSON Lines 文件必须保持一行一个 JSON，不能回退成纯文本破坏结构。
            return jsonFallbackLine(event, e);
        }
    }

    /**
     * JSON 序列化失败时的结构化兜底行。
     *
     * @param event   日志事件
     * @param failure 序列化异常
     * @return 单行 JSON
     */
    String jsonFallbackLine(LogEvent event, Throwable failure) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("timestamp", timestamp(event));
        fields.put("level", event.level().name());
        fields.put("channel", event.channel().name());
        fields.put("thread", event.threadName());
        fields.put("logger", event.loggerName());
        fields.put("message", LogRedactor.redact(event.message()));
        putJsonContext(fields, event);
        if (event.thrown() != null) {
            fields.put("throwable", LogRedactor.redactThrowable(event.thrown()));
        }
        fields.put("log_error", "serialization_failed");
        fields.put("log_error_type", failure == null ? "unknown" : failure.getClass().getSimpleName());
        StringBuilder line = new StringBuilder(256).append('{');
        boolean first = true;
        for (Map.Entry<String, String> entry : fields.entrySet()) {
            if (!first) {
                line.append(',');
            }
            first = false;
            appendJsonString(line, entry.getKey());
            line.append(':');
            appendJsonString(line, entry.getValue());
        }
        return line.append('}').append(System.lineSeparator()).toString();
    }

    /**
     * 追加非空的 JSON 上下文字段。
     *
     * @param fields 目标字段表
     * @param event  日志事件
     */
    private static void putJsonContext(Map<String, ? super String> fields, LogEvent event) {
        if (!event.sessionId().isBlank()) {
            fields.put("sessionId", event.sessionId());
        }
        if (!event.agentId().isBlank()) {
            fields.put("agentId", event.agentId());
        }
        if (!event.requestId().isBlank()) {
            fields.put("requestId", event.requestId());
        }
    }

    /**
     * 追加 JSON 字符串字面量。
     *
     * @param output 输出
     * @param value  原值
     */
    private static void appendJsonString(StringBuilder output, String value) {
        output.append('"');
        String text = value == null ? "" : value;
        for (int index = 0; index < text.length(); index++) {
            char ch = text.charAt(index);
            switch (ch) {
                case '"' -> output.append("\\\"");
                case '\\' -> output.append("\\\\");
                case '\b' -> output.append("\\b");
                case '\f' -> output.append("\\f");
                case '\n' -> output.append("\\n");
                case '\r' -> output.append("\\r");
                case '\t' -> output.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        output.append(String.format("\\u%04x", (int) ch));
                    } else {
                        output.append(ch);
                    }
                }
            }
        }
        output.append('"');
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
