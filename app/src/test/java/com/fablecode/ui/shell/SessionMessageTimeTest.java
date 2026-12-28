package com.fablecode.ui.shell;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话消息时间展示格式：带日期与时间（yyyy-MM-dd HH:mm）。
 */
class SessionMessageTimeTest {

    /** 消息身份行时间包含完整日期与时间。 */
    @Test
    void messageTimeIncludesDateAndClock() {
        assertEquals("2026-12-28 12:20",
                SessionController.formatMessageTime(LocalDateTime.of(2026, 12, 28, 12, 20)));
        String now = SessionController.formatMessageTime(LocalDateTime.now());
        assertTrue(now.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"), now);
        assertEquals("", SessionController.formatMessageTime(null));
    }
}
