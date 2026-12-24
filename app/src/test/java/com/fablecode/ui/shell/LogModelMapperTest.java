package com.fablecode.ui.shell;

import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogLevel;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志事件 → 抽屉行。
 */
class LogModelMapperTest {

    /**
     * TRACE 收进 DEBUG，通道名小写连字符并带方括号。
     */
    @Test
    void rowsNormalizeLevelAndChannel() {
        List<WorkbenchModel.LogEntry> rows = LogModelMapper.rows(List.of(
                event(LogLevel.TRACE, LogChannel.AGENT_STDERR, "stderr line")), 200);
        assertEquals(1, rows.size());
        assertEquals("DEBUG", rows.get(0).level());
        assertEquals("[agent-stderr]", rows.get(0).channel());
        assertEquals("stderr line", rows.get(0).message());
    }

    /**
     * 限额只保留最近 N 条，且维持时间顺序。
     */
    @Test
    void rowsKeepMostRecentWithinLimit() {
        List<LogEvent> events = List.of(
                event(LogLevel.INFO, LogChannel.APP, "first"),
                event(LogLevel.WARN, LogChannel.GIT, "second"),
                event(LogLevel.ERROR, LogChannel.PROCESS, "third"));
        List<WorkbenchModel.LogEntry> rows = LogModelMapper.rows(events, 2);
        assertEquals(2, rows.size());
        assertEquals("second", rows.get(0).message());
        assertEquals("WARN", rows.get(0).level());
        assertEquals("third", rows.get(1).message());
    }

    /**
     * 内存环形缓冲保存原文，抽屉展示前必须与落盘一样脱敏。
     */
    @Test
    void rowsRedactSensitiveValues() {
        List<WorkbenchModel.LogEntry> rows = LogModelMapper.rows(List.of(
                event(LogLevel.ERROR, LogChannel.ACP,
                        "session_service_prompt_failed detail=token=abcdef123456")), 1);
        assertFalse(rows.get(0).message().contains("abcdef123456"));
        assertTrue(rows.get(0).message().contains("****"));
    }

    /**
     * 有结构化上下文时，抽屉正文带上下文前缀。
     */
    @Test
    void rowsPrefixStructuredContext() {
        LogEvent event = new LogEvent(Instant.parse("2026-11-10T09:30:00Z"), LogLevel.INFO,
                LogChannel.ACP, "worker", "test", "prompt_started", null,
                "s1", "a1", "r2");
        List<WorkbenchModel.LogEntry> rows = LogModelMapper.rows(List.of(event), 1);
        assertEquals("[session=s1 agent=a1 request=r2] prompt_started", rows.get(0).message());
    }

    /**
     * 空输入返回空列表，抽屉显示既有空态。
     */
    @Test
    void rowsHandleEmptyInput() {
        assertTrue(LogModelMapper.rows(null, 200).isEmpty());
        assertTrue(LogModelMapper.rows(List.of(), 200).isEmpty());
    }

    /**
     * 造一条日志事件。
     *
     * @param level   级别
     * @param channel 通道
     * @param message 消息
     * @return 事件
     */
    private static LogEvent event(LogLevel level, LogChannel channel, String message) {
        return new LogEvent(Instant.parse("2026-11-10T09:30:00Z"), level, channel,
                "main", "test", message, null);
    }
}
