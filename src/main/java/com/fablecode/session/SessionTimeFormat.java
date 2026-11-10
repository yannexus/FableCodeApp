package com.fablecode.session;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * 会话列表里的相对时间：{@code Now} / {@code 5m ago} / {@code 3h ago} / {@code Yesterday} / 日期。
 *
 * <p>
 * 纯函数（时间由参数给），便于单测；用的是**系统时区**，因为给用户看的是本地钟点。
 * 超过两天的记录退回日期，避免出现「73h ago」这种没人能换算的文案。
 * </p>
 */
public final class SessionTimeFormat {

    /** 一分钟。 */
    private static final Duration MINUTE = Duration.ofMinutes(1);

    /** 一小时。 */
    private static final Duration HOUR = Duration.ofHours(1);

    /** 两天：再久就显示日期。 */
    private static final Duration TWO_DAYS = Duration.ofDays(2);

    /** 同年只显示月日。 */
    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MM-dd", Locale.ROOT);

    /** 跨年补年份。 */
    private static final DateTimeFormatter FULL_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT);

    private SessionTimeFormat() {
    }

    /**
     * 格式化相对时间。
     *
     * @param now 当前时间
     * @param at  事件时间
     * @return 展示文案
     */
    public static String relative(Instant now, Instant at) {
        Instant current = now == null ? Instant.now() : now;
        if (at == null) {
            return I18n.get(I18nKeys.UI_SESSIONS_TIME_NOW);
        }
        // 时钟回拨 / 未来时间：当作刚发生，不显示负数
        Duration age = at.isAfter(current) ? Duration.ZERO : Duration.between(at, current);
        if (age.compareTo(MINUTE) < 0) {
            return I18n.get(I18nKeys.UI_SESSIONS_TIME_NOW);
        }
        if (age.compareTo(HOUR) < 0) {
            return I18n.get(I18nKeys.UI_SESSIONS_TIME_MINUTES, age.toMinutes());
        }
        if (age.compareTo(TWO_DAYS) < 0) {
            long hours = age.toHours();
            if (hours < 24) {
                return I18n.get(I18nKeys.UI_SESSIONS_TIME_HOURS, hours);
            }
            return I18n.get(I18nKeys.UI_SESSIONS_TIME_YESTERDAY);
        }
        ZonedDateTime local = at.atZone(ZoneId.systemDefault());
        ZonedDateTime nowLocal = current.atZone(ZoneId.systemDefault());
        return local.getYear() == nowLocal.getYear()
                ? local.format(MONTH_DAY)
                : local.format(FULL_DATE);
    }
}
