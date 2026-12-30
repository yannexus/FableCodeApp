package com.fablecode.ui.conversation;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 会话消息身份行时间展示：当天只显示时分，同年省略年份，跨年保留完整日期。
 */
class ConversationMessageTimeTest {

    /** 当天只显示 HH:mm。 */
    @Test
    void todayShowsClockOnly() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 28, 15, 30);
        assertEquals("12:20", ConversationView.formatMessageTime("2026-12-28 12:20", now));
    }

    /** 当年非当天省略年份。 */
    @Test
    void sameYearOmitsYear() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 28, 15, 30);
        assertEquals("03-05 09:07", ConversationView.formatMessageTime("2026-03-05 09:07", now));
    }

    /** 跨年保留完整日期。 */
    @Test
    void otherYearKeepsFullDate() {
        LocalDateTime now = LocalDateTime.of(2026, 1, 2, 8, 0);
        assertEquals("2025-12-31 23:59",
            ConversationView.formatMessageTime("2025-12-31 23:59", now));
    }

    /** 旧快照只有时分或空值时原样保留。 */
    @Test
    void legacyOrBlankStaysAsIs() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 28, 15, 30);
        assertEquals("09:42", ConversationView.formatMessageTime("09:42", now));
        assertEquals("", ConversationView.formatMessageTime("", now));
        assertEquals("", ConversationView.formatMessageTime(null, now));
    }
}
