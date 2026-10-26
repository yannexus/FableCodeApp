package com.fablecode.logging;

import java.nio.file.Path;
import java.util.Objects;

/**
 * 日志子系统配置。
 *
 * <p>字段名与 {@code settings.json} 的 {@code logging} 分区对应；M1 先使用默认值，
 * 设置页持久化在 M4 接入。</p>
 *
 * @param logDirectory      日志目录
 * @param level             全局默认级别
 * @param acpProtocolLevel  ACP 通道独立级别
 * @param logAcpPayload     是否记录脱敏后的协议报文全文
 * @param maxPayloadLogKb   单条报文日志截断上限（KB）
 * @param logUserContent    是否记录用户消息内容
 * @param jsonLines         是否输出 JSON Lines
 * @param maxFileSizeMb     单文件滚动阈值（MB）
 * @param maxRollFiles      单通道滚动文件数
 * @param retainDays        日志保留天数
 * @param maxTotalSizeMb    日志目录总量上限（MB）
 * @param queueCapacity     异步队列容量
 * @param uiBufferLines     UI 环形缓冲行数
 * @param stderrMaxTotalMb  子进程 stderr 日志总量上限（MB）
 */
public record LogConfig(
        Path logDirectory,
        LogLevel level,
        LogLevel acpProtocolLevel,
        boolean logAcpPayload,
        int maxPayloadLogKb,
        boolean logUserContent,
        boolean jsonLines,
        int maxFileSizeMb,
        int maxRollFiles,
        int retainDays,
        int maxTotalSizeMb,
        int queueCapacity,
        int uiBufferLines,
        int stderrMaxTotalMb) {

    /** 单文件默认滚动阈值（MB）。 */
    public static final int DEFAULT_MAX_FILE_SIZE_MB = 8;

    /** 单通道默认滚动文件数。 */
    public static final int DEFAULT_MAX_ROLL_FILES = 5;

    /** 默认保留天数。 */
    public static final int DEFAULT_RETAIN_DAYS = 7;

    /** 默认日志目录总量上限（MB）。 */
    public static final int DEFAULT_MAX_TOTAL_SIZE_MB = 50;

    /** 默认异步队列容量。 */
    public static final int DEFAULT_QUEUE_CAPACITY = 8192;

    /** 默认 UI 环形缓冲行数。 */
    public static final int DEFAULT_UI_BUFFER_LINES = 2000;

    /** 默认 stderr 日志总量上限（MB）。 */
    public static final int DEFAULT_STDERR_MAX_TOTAL_MB = 20;

    /** 默认单条协议报文日志截断上限（KB）。 */
    public static final int DEFAULT_MAX_PAYLOAD_LOG_KB = 16;

    /**
     * 归一化配置，非法数值回退默认值。
     */
    public LogConfig {
        Objects.requireNonNull(logDirectory, "logDirectory");
        level = level == null ? LogLevel.INFO : level;
        acpProtocolLevel = acpProtocolLevel == null ? LogLevel.INFO : acpProtocolLevel;
        maxPayloadLogKb = maxPayloadLogKb > 0 ? maxPayloadLogKb : DEFAULT_MAX_PAYLOAD_LOG_KB;
        maxFileSizeMb = maxFileSizeMb > 0 ? maxFileSizeMb : DEFAULT_MAX_FILE_SIZE_MB;
        maxRollFiles = maxRollFiles >= 0 ? maxRollFiles : DEFAULT_MAX_ROLL_FILES;
        retainDays = retainDays >= 1 ? retainDays : DEFAULT_RETAIN_DAYS;
        maxTotalSizeMb = maxTotalSizeMb > 0 ? maxTotalSizeMb : DEFAULT_MAX_TOTAL_SIZE_MB;
        queueCapacity = queueCapacity > 0 ? queueCapacity : DEFAULT_QUEUE_CAPACITY;
        uiBufferLines = uiBufferLines > 0 ? uiBufferLines : DEFAULT_UI_BUFFER_LINES;
        stderrMaxTotalMb = stderrMaxTotalMb > 0 ? stderrMaxTotalMb : DEFAULT_STDERR_MAX_TOTAL_MB;
    }

    /**
     * 使用默认值创建配置。
     *
     * @param logDirectory 日志目录
     * @return 默认配置
     */
    public static LogConfig defaults(Path logDirectory) {
        return new LogConfig(
                logDirectory,
                LogLevel.INFO,
                LogLevel.INFO,
                false,
                DEFAULT_MAX_PAYLOAD_LOG_KB,
                false,
                false,
                DEFAULT_MAX_FILE_SIZE_MB,
                DEFAULT_MAX_ROLL_FILES,
                DEFAULT_RETAIN_DAYS,
                DEFAULT_MAX_TOTAL_SIZE_MB,
                DEFAULT_QUEUE_CAPACITY,
                DEFAULT_UI_BUFFER_LINES,
                DEFAULT_STDERR_MAX_TOTAL_MB);
    }

    /**
     * 单文件滚动阈值的字节数。
     *
     * @return 字节数
     */
    public long maxFileBytes() {
        return (long) maxFileSizeMb * 1024L * 1024L;
    }

    /**
     * 日志目录总量上限的字节数。
     *
     * @return 字节数
     */
    public long maxTotalBytes() {
        return (long) maxTotalSizeMb * 1024L * 1024L;
    }

    /**
     * stderr 日志总量上限的字节数。
     *
     * @return 字节数
     */
    public long stderrMaxBytes() {
        return (long) stderrMaxTotalMb * 1024L * 1024L;
    }
}
