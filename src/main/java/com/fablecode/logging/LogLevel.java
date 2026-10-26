package com.fablecode.logging;

import java.util.logging.Level;

/**
 * 应用日志级别。
 *
 * <p>映射到 {@code java.util.logging}：TRACE→FINEST、DEBUG→FINE、INFO→INFO、
 * WARN→WARNING、ERROR→SEVERE。</p>
 */
public enum LogLevel {

    /** 最细粒度诊断。 */
    TRACE(Level.FINEST, 0),
    /** 调试信息。 */
    DEBUG(Level.FINE, 1),
    /** 正常运行信息。 */
    INFO(Level.INFO, 2),
    /** 警告，需要关注但不影响运行。 */
    WARN(Level.WARNING, 3),
    /** 错误，功能失败或需要人工处理。 */
    ERROR(Level.SEVERE, 4);

    /** 对应的 JUL 级别。 */
    private final Level julLevel;

    /** 严重程度序号，用于比较。 */
    private final int severity;

    /**
     * 创建日志级别。
     *
     * @param julLevel 对应 JUL 级别
     * @param severity 严重程度序号
     */
    LogLevel(Level julLevel, int severity) {
        this.julLevel = julLevel;
        this.severity = severity;
    }

    /**
     * 对应的 JUL 级别。
     *
     * @return JUL 级别
     */
    public Level julLevel() {
        return julLevel;
    }

    /**
     * 是否达到指定级别。
     *
     * @param other 目标级别
     * @return 当前级别不低于目标级别时为 {@code true}
     */
    public boolean isAtLeast(LogLevel other) {
        return severity >= other.severity;
    }

    /**
     * 由 JUL 级别映射为应用级别。
     *
     * @param level JUL 级别
     * @return 应用级别
     */
    public static LogLevel fromJul(Level level) {
        int value = level.intValue();
        if (value >= Level.SEVERE.intValue()) {
            return ERROR;
        }
        if (value >= Level.WARNING.intValue()) {
            return WARN;
        }
        if (value >= Level.INFO.intValue()) {
            return INFO;
        }
        if (value >= Level.FINE.intValue()) {
            return DEBUG;
        }
        return TRACE;
    }
}
