package com.fablecode.logging;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志格式化测试。
 */
class LogFormatterTest {

    /**
     * 文本格式包含时间、级别、通道、线程、logger 与消息。
     */
    @Test
    void formatsTextLine() {
        LogFormatter formatter = new LogFormatter(false);
        String line = formatter.format(event());

        assertTrue(line.contains("INFO"), line);
        assertTrue(line.contains("[APP]"), line);
        assertTrue(line.contains("[test-thread]"), line);
        assertTrue(line.contains("test.logger"), line);
        assertTrue(line.contains("hello token="), line);
        assertFalse(line.contains("supersecret1234"), line);
    }

    /**
     * JSON Lines 模式输出可解析的单行 JSON，并保留脱敏结果。
     */
    @Test
    void formatsJsonLine() {
        LogFormatter formatter = new LogFormatter(true);
        String line = formatter.format(event());

        assertTrue(line.startsWith("{"), line);
        assertTrue(line.contains("\"level\":\"INFO\""), line);
        assertTrue(line.contains("\"channel\":\"APP\""), line);
        assertFalse(line.contains("supersecret1234"), line);
        assertFalse(line.contains(System.lineSeparator() + "{"), line);
    }

    /**
     * JSON 序列化失败时的兜底行仍然是合法单行 JSON，且已脱敏。
     *
     * @throws Exception 解析 JSON 失败
     */
    @Test
    void fallbackLineRemainsValidJson() throws Exception {
        LogFormatter formatter = new LogFormatter(true);
        LogEvent event = new LogEvent(Instant.parse("2026-10-26T02:00:00.123Z"), LogLevel.INFO,
                LogChannel.APP, "test-thread", "test.logger",
                "line1\nline2 token=supersecret1234 \"quoted\"", null);
        String line = formatter.jsonFallbackLine(event, new IllegalStateException("boom"));

        assertTrue(line.endsWith(System.lineSeparator()), line);
        JsonNode parsed = new ObjectMapper().readTree(line);
        assertTrue(parsed.isObject(), line);
        assertTrue("serialization_failed".equals(parsed.path("log_error").asText()), line);
        assertFalse(parsed.path("message").asText().contains("supersecret1234"), line);
        assertTrue(parsed.path("message").asText().contains("line1\nline2"), line);
    }

    /**
     * 文本和 JSON 模式都在存在上下文时输出 session / agent / request。
     */
    @Test
    void formatsStructuredContext() throws Exception {
        LogEvent event = new LogEvent(Instant.parse("2026-10-26T02:00:00.123Z"), LogLevel.INFO,
                LogChannel.ACP, "worker", "test.logger", "hello", null,
                "session-1", "agent-1", "req-9");
        String text = new LogFormatter(false).format(event);
        assertTrue(text.contains("[session=session-1 agent=agent-1 request=req-9]"), text);

        String json = new LogFormatter(true).format(event);
        JsonNode parsed = new ObjectMapper().readTree(json);
        assertTrue("session-1".equals(parsed.path("sessionId").asText()), json);
        assertTrue("agent-1".equals(parsed.path("agentId").asText()), json);
        assertTrue("req-9".equals(parsed.path("requestId").asText()), json);
    }

    /**
     * 构造测试事件。
     *
     * @return 日志事件
     */
    private static LogEvent event() {
        return new LogEvent(Instant.parse("2026-10-26T02:00:00.123Z"), LogLevel.INFO,
                LogChannel.APP, "test-thread", "test.logger", "hello token=supersecret1234", null);
    }
}
