package com.fablecode.session;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话列表相对时间测试（时间由参数固定，不受真实时钟影响）。
 */
class SessionTimeFormatTest {

    /** 基准时刻。 */
    private static final Instant NOW = Instant.parse("2026-11-10T04:00:00Z");

    /**
     * 一分钟内算「刚刚」；未来时间也不显示负数。
     */
    @Test
    void withinMinuteIsNow() {
        assertEquals(I18n.get(I18nKeys.UI_SESSIONS_TIME_NOW),
                SessionTimeFormat.relative(NOW, NOW.minusSeconds(30)));
        assertEquals(I18n.get(I18nKeys.UI_SESSIONS_TIME_NOW),
                SessionTimeFormat.relative(NOW, NOW.plusSeconds(600)));
        assertEquals(I18n.get(I18nKeys.UI_SESSIONS_TIME_NOW),
                SessionTimeFormat.relative(NOW, null));
    }

    /**
     * 一小时内按分钟。
     */
    @Test
    void minutesWhenUnderHour() {
        assertEquals(I18n.get(I18nKeys.UI_SESSIONS_TIME_MINUTES, 5L),
                SessionTimeFormat.relative(NOW, NOW.minusSeconds(5 * 60)));
        assertEquals(I18n.get(I18nKeys.UI_SESSIONS_TIME_MINUTES, 59L),
                SessionTimeFormat.relative(NOW, NOW.minusSeconds(59 * 60)));
    }

    /**
     * 一天内按小时，一天到两天之间是「昨天」。
     */
    @Test
    void hoursThenYesterday() {
        assertEquals(I18n.get(I18nKeys.UI_SESSIONS_TIME_HOURS, 3L),
                SessionTimeFormat.relative(NOW, NOW.minusSeconds(3 * 3600)));
        assertEquals(I18n.get(I18nKeys.UI_SESSIONS_TIME_HOURS, 23L),
                SessionTimeFormat.relative(NOW, NOW.minusSeconds(23 * 3600)));
        assertEquals(I18n.get(I18nKeys.UI_SESSIONS_TIME_YESTERDAY),
                SessionTimeFormat.relative(NOW, NOW.minusSeconds(30 * 3600)));
    }

    /**
     * 超过两天显示日期；跨年补年份。
     */
    @Test
    void olderThanTwoDaysShowsDate() {
        ZonedDateTime local = NOW.atZone(ZoneId.systemDefault());
        Instant threeDaysAgo = NOW.minusSeconds(3 * 24 * 3600);

        assertEquals(threeDaysAgo.atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("MM-dd", java.util.Locale.ROOT)),
                SessionTimeFormat.relative(NOW, threeDaysAgo));

        Instant lastYear = local.minusYears(1).toInstant();
        assertTrue(SessionTimeFormat.relative(NOW, lastYear)
                .matches("\\d{4}-\\d{2}-\\d{2}"));
    }
}
