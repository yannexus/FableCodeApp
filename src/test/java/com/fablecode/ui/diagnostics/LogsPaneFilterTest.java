package com.fablecode.ui.diagnostics;

import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志过滤规则测试：级别按「不低于」处理，通道精确匹配，Clear view 按时间点截断。
 */
class LogsPaneFilterTest {

    /** 基准时间。 */
    private static final Instant BASE = Instant.parse("2026-10-28T04:00:00Z");

    /**
     * 构造一条日志事件。
     *
     * @param seconds 相对基准时间的秒数
     * @param level   级别
     * @param channel 通道
     * @param message 文本
     * @return 事件
     */
    private static LogEvent event(int seconds, LogLevel level, LogChannel channel, String message) {
        return new LogEvent(BASE.plusSeconds(seconds), level, channel, "main", "test", message, null);
    }

    /**
     * 不设条件时全部保留，且顺序不变。
     */
    @Test
    @DisplayName("无过滤条件时原样返回")
    void keepsEverythingWithoutFilter() {
        List<LogEvent> events = List.of(
                event(0, LogLevel.DEBUG, LogChannel.ACP, "a"),
                event(1, LogLevel.INFO, LogChannel.APP, "b"),
                event(2, LogLevel.ERROR, LogChannel.PROCESS, "c"));
        assertEquals(events, LogsPane.filter(events, null, null, null));
    }

    /**
     * 级别过滤是「不低于」：选 WARN 时 WARN 与 ERROR 都在，INFO 与 DEBUG 不在。
     */
    @Test
    @DisplayName("级别过滤按不低于语义")
    void filtersByMinimumLevel() {
        List<LogEvent> events = List.of(
                event(0, LogLevel.DEBUG, LogChannel.APP, "debug"),
                event(1, LogLevel.INFO, LogChannel.APP, "info"),
                event(2, LogLevel.WARN, LogChannel.APP, "warn"),
                event(3, LogLevel.ERROR, LogChannel.APP, "error"));
        List<LogEvent> warn = LogsPane.filter(events, LogLevel.WARN, null, null);
        assertEquals(2, warn.size());
        assertEquals("warn", warn.get(0).message());
        assertEquals("error", warn.get(1).message());
    }

    /**
     * 通道过滤是精确匹配，不合并汇总通道。
     */
    @Test
    @DisplayName("通道过滤精确匹配")
    void filtersByChannel() {
        List<LogEvent> events = List.of(
                event(0, LogLevel.INFO, LogChannel.ACP, "acp"),
                event(1, LogLevel.INFO, LogChannel.APP, "app"));
        List<LogEvent> onlyAcp = LogsPane.filter(events, null, LogChannel.ACP, null);
        assertEquals(1, onlyAcp.size());
        assertTrue(onlyAcp.get(0).message().equals("acp"));
    }

    /**
     * Clear view 只隐藏时间点之前的记录（不删缓冲、不删文件）。
     */
    @Test
    @DisplayName("Clear view 按时间点截断")
    void filtersByClearedAt() {
        List<LogEvent> events = List.of(
                event(0, LogLevel.INFO, LogChannel.APP, "before"),
                event(5, LogLevel.INFO, LogChannel.APP, "after"));
        List<LogEvent> visible = LogsPane.filter(events, null, null, BASE.plusSeconds(2));
        assertEquals(1, visible.size());
        assertEquals("after", visible.get(0).message());
    }
}
