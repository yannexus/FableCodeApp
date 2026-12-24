package com.fablecode.logging;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Handler;
import java.util.logging.Logger;

/**
 * 日志子系统入口：装配 JUL logger、通道 Handler 与异步 writer。
 *
 * <p>应用启动时调用 {@link #initialize(LogConfig)}；退出时调用 {@link #shutdown()}。
 * 未初始化时 JUL 默认输出到控制台，便于早期诊断。</p>
 */
public final class LogSystem {

    /** JUL logger 名称前缀。 */
    private static final String LOGGER_PREFIX = "fablecode.";

    /** 通道 → logger。 */
    private static final Map<LogChannel, Logger> LOGGERS = new EnumMap<>(LogChannel.class);

    /** 通道 → Handler。 */
    private static final Map<LogChannel, ChannelLogHandler> HANDLERS = new EnumMap<>(LogChannel.class);

    /** 当前异步 writer。 */
    private static AsyncLogWriter writer;

    /** 跨 writer 重建仍保持的 UI 订阅者。 */
    private static final Set<LogListener> LISTENERS = ConcurrentHashMap.newKeySet();

    static {
        for (LogChannel channel : LogChannel.values()) {
            LOGGERS.put(channel, Logger.getLogger(LOGGER_PREFIX + channel.name().toLowerCase(java.util.Locale.ROOT)));
        }
    }

    /** 工具类禁止实例化。 */
    private LogSystem() {
    }

    /**
     * 初始化日志子系统；重复调用会先关闭旧实例。
     *
     * @param config 日志配置
     */
    public static synchronized void initialize(LogConfig config) {
        shutdown();
        AsyncLogWriter newWriter = new AsyncLogWriter(config);
        writer = newWriter;
        LISTENERS.forEach(newWriter::addListener);
        for (LogChannel channel : LogChannel.values()) {
            Logger logger = LOGGERS.get(channel);
            logger.setUseParentHandlers(false);
            logger.setLevel(levelFor(channel, config));
            for (Handler handler : logger.getHandlers()) {
                logger.removeHandler(handler);
            }
            ChannelLogHandler handler = new ChannelLogHandler(channel, newWriter);
            logger.addHandler(handler);
            HANDLERS.put(channel, handler);
        }
        AppLog.info(LogChannel.APP, "log_system_initialized dir={0} level={1}",
                config.logDirectory(), config.level());
    }

    /**
     * 关闭日志子系统：移除 Handler、刷新并关闭 writer。
     */
    public static synchronized void shutdown() {
        // 先关闭 writer：关闭窗口内并发日志会由 closed 标记拦截并计入 discarded，
        // 不会因为 Handler 先移除而偷偷落到 JUL 控制台。
        if (writer != null) {
            writer.close();
            writer = null;
        }
        for (Map.Entry<LogChannel, ChannelLogHandler> entry : HANDLERS.entrySet()) {
            Logger logger = LOGGERS.get(entry.getKey());
            logger.removeHandler(entry.getValue());
            logger.setUseParentHandlers(true);
            logger.setLevel(null);
        }
        HANDLERS.clear();
    }

    /**
     * 注册当前 writer 的内存日志监听器；初始化后注册即可。
     *
     * @param listener 监听器
     */
    public static synchronized void addListener(LogListener listener) {
        if (listener != null) {
            LISTENERS.add(listener);
            if (writer != null) {
                writer.addListener(listener);
            }
        }
    }

    /**
     * 注销当前 writer 的内存日志监听器。
     *
     * @param listener 监听器
     */
    public static synchronized void removeListener(LogListener listener) {
        if (listener != null) {
            LISTENERS.remove(listener);
            if (writer != null) {
                writer.removeListener(listener);
            }
        }
    }

    /**
     * 清空 UI 内存缓冲，不影响已落盘日志。
     */
    public static synchronized void clearBuffer() {
        if (writer != null) {
            writer.ringBuffer().clear();
        }
    }

    /**
     * 刷新日志文件。
     */
    public static void flush() {
        AsyncLogWriter current = writer;
        if (current != null) {
            current.flush();
        }
    }

    /**
     * 等待异步队列排空并刷新，用于测试与退出前确认。
     *
     * @param timeoutMs 超时毫秒数
     * @return 在超时前排空为 {@code true}
     */
    public static boolean awaitIdle(long timeoutMs) {
        AsyncLogWriter current = writer;
        return current != null && current.awaitIdle(timeoutMs);
    }

    /**
     * 日志子系统是否已初始化。
     *
     * @return 已初始化为 {@code true}
     */
    public static synchronized boolean isInitialized() {
        return writer != null;
    }

    /**
     * 当前是否所有通道可写。
     *
     * @return 可写为 {@code true}
     */
    public static synchronized boolean isWritable() {
        return writer != null && writer.isAvailable();
    }

    /**
     * 内存环形缓冲。
     *
     * @return 环形缓冲；未初始化时返回空缓冲
     */
    public static synchronized LogRingBuffer ringBuffer() {
        return writer == null ? new LogRingBuffer(1) : writer.ringBuffer();
    }

    /**
     * 低级别日志丢弃计数。
     *
     * @return 条数
     */
    public static synchronized long droppedCount() {
        return writer == null ? 0L : writer.droppedCount();
    }

    /**
     * 获取通道对应的 JUL 级别。
     *
     * @param channel 通道
     * @param config  配置
     * @return JUL 级别
     */
    private static java.util.logging.Level levelFor(LogChannel channel, LogConfig config) {
        LogLevel level = channel == LogChannel.ACP ? config.acpProtocolLevel() : config.level();
        return level.julLevel();
    }
}
