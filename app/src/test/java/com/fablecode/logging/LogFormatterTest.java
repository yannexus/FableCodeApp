package com.fablecode.logging;

import org.junit.jupiter.api.Test;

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
     * 构造测试事件。
     *
     * @return 日志事件
     */
    private static LogEvent event() {
        return new LogEvent(Instant.parse("2026-10-26T02:00:00.123Z"), LogLevel.INFO,
                LogChannel.APP, "test-thread", "test.logger", "hello token=supersecret1234", null);
    }
}
