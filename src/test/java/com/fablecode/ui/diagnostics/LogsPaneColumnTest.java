package com.fablecode.ui.diagnostics;

import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 日志通道列宽测试：按当前可见内容自适应，短通道不留白，长通道才让宽。
 *
 * <p>固定 14 字符（{@code [agent-stderr]} 的长度）会把消息列在绝大多数时候都推右约 36px；
 * 反过来按内容算、再给一个 9 字符下限（原型 68px 通道列在等宽 12px 下的等效宽度），
 * 才能既对齐又不多占。</p>
 */
class LogsPaneColumnTest {

    /** 基准时间。 */
    private static final Instant BASE = Instant.parse("2026-10-28T04:00:00Z");

    /**
     * 构造一条日志事件。
     *
     * @param channel 通道
     * @return 事件
     */
    private static LogEvent event(LogChannel channel) {
        return new LogEvent(BASE, LogLevel.INFO, channel, "main", "test", "m", null);
    }

    /**
     * 空视图退回下限，避免首帧算出 0 宽。
     */
    @Test
    @DisplayName("空视图取下限 9")
    void emptyUsesMinimum() {
        assertEquals(9, LogsPane.channelWidthOf(List.of()));
    }

    /**
     * 短通道（app / acp / git）与 9 字符以内的通道都取下限。
     */
    @Test
    @DisplayName("短通道保持 9 字符下限")
    void shortChannelsUseMinimum() {
        assertEquals(9, LogsPane.channelWidthOf(List.of(
                event(LogChannel.APP), event(LogChannel.ACP), event(LogChannel.GIT))));
        // [process] 恰好 9 个字符，与下限相等
        assertEquals(9, LogsPane.channelWidthOf(List.of(event(LogChannel.PROCESS))));
        // [error] 7 个字符，被下限吃掉
        assertEquals(9, LogsPane.channelWidthOf(List.of(event(LogChannel.ERROR))));
    }

    /**
     * 出现更长的通道时按最长者让宽，且只让到需要的宽度。
     */
    @Test
    @DisplayName("长通道按最长者让宽")
    void longChannelWidensColumn() {
        assertEquals(14, LogsPane.channelWidthOf(List.of(event(LogChannel.AGENT_STDERR))));
        // 长通道与短通道混排时取最长，保证同一列对齐
        assertEquals(14, LogsPane.channelWidthOf(List.of(
                event(LogChannel.APP), event(LogChannel.AGENT_STDERR), event(LogChannel.ACP))));
    }
}
