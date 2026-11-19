package com.fablecode.acp;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 通知日志聚合：回放产生的重复通知只能留下一行带计数的摘要。
 */
class NotificationLogAggregatorTest {

    /** 一毫秒的纳秒数。 */
    private static final long MS = 1_000_000L;

    /**
     * 一秒内的上千条重复通知只结算一行，并带总数与窗口时长。
     */
    @Test
    void burstWithinOneSecondCollapsesIntoOneLine() {
        NotificationLogAggregator aggregator = new NotificationLogAggregator();
        for (int index = 0; index < 1500; index++) {
            assertNull(aggregator.record("session/update", index * 200_000L));
        }

        assertEquals("notification_received method=session/update count=1500 window_ms=299",
                aggregator.flush());
        assertNull(aggregator.flush(), "结算后不能重复输出同一窗口");
    }

    /**
     * 单条通知保持原格式，不额外附 count。
     */
    @Test
    void singleNotificationKeepsOriginalFormat() {
        NotificationLogAggregator aggregator = new NotificationLogAggregator();
        assertNull(aggregator.record("session/update", 0L));

        assertEquals("notification_received method=session/update", aggregator.flush());
    }

    /**
     * 持续超过一秒的通知流按窗口分段，每段最多一行。
     */
    @Test
    void longStreamSettlesOncePerWindow() {
        NotificationLogAggregator aggregator = new NotificationLogAggregator();
        assertNull(aggregator.record("session/update", 0L));
        assertNull(aggregator.record("session/update", 100 * MS));

        assertEquals("notification_received method=session/update count=3 window_ms=1100",
                aggregator.record("session/update", 1100 * MS));
        assertNull(aggregator.record("session/update", 1200 * MS));
        assertEquals("notification_received method=session/update", aggregator.flush());
    }

    /**
     * 方法切换时先结算上一条窗口，避免摘要被后一种方法覆盖。
     */
    @Test
    void methodChangeFlushesPreviousWindow() {
        NotificationLogAggregator aggregator = new NotificationLogAggregator();
        assertNull(aggregator.record("session/update", 0L));

        assertEquals("notification_received method=session/update",
                aggregator.record("session/update_v2", 10 * MS));
        assertEquals("notification_received method=session/update_v2", aggregator.flush());
    }

    /**
     * 空闲超过窗口后，下一条通知先结算旧窗口，再开新窗口。
     */
    @Test
    void idleGapStartsNewWindow() {
        NotificationLogAggregator aggregator = new NotificationLogAggregator();
        assertNull(aggregator.record("session/update", 0L));

        assertEquals("notification_received method=session/update",
                aggregator.record("session/update", 2000 * MS));
        assertNull(aggregator.record("session/update", 2100 * MS));
        assertEquals("notification_received method=session/update count=2 window_ms=100",
                aggregator.flush());
    }
}
