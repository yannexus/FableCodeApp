package com.fablecode.logging;

import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 应用日志门面。
 *
 * <p>通过 JUL 按通道输出；{@link LogSystem} 初始化后由异步 Handler 分通道落盘、脱敏与轮转，
 * 未初始化时使用 JUL 默认控制台输出。调用方只依赖本门面，不直接使用
 * {@code System.out} / {@code System.err} 或第三方日志库。</p>
 *
 * <p>约定：日志文本固定英文，只记录 message key 与参数，不记录 {@code I18n.get()} 的返回值。</p>
 */
public final class AppLog {

    /** JUL logger 名称前缀，按通道追加小写名称。 */
    private static final String LOGGER_PREFIX = "fablecode.";

    /** 工具类禁止实例化。 */
    private AppLog() {
    }

    /**
     * 记录 TRACE 日志。
     *
     * @param channel 日志通道
     * @param message 英文消息模板，占位符使用 {@code {0}}、{@code {1}} 形式
     * @param args    模板参数
     */
    public static void trace(LogChannel channel, String message, Object... args) {
        log(Level.FINEST, channel, message, args);
    }

    /**
     * 记录 DEBUG 日志。
     *
     * @param channel 日志通道
     * @param message 英文消息模板，占位符使用 {@code {0}}、{@code {1}} 形式
     * @param args    模板参数
     */
    public static void debug(LogChannel channel, String message, Object... args) {
        log(Level.FINE, channel, message, args);
    }

    /**
     * 记录 INFO 日志。
     *
     * @param channel 日志通道
     * @param message 英文消息模板，占位符使用 {@code {0}}、{@code {1}} 形式
     * @param args    模板参数
     */
    public static void info(LogChannel channel, String message, Object... args) {
        log(Level.INFO, channel, message, args);
    }

    /**
     * 记录已渲染的 INFO 日志（不经过 MessageFormat）。
     *
     * <p>用于第三方 stderr 原样内容或协议样本，避免其中的花括号被当作占位符。</p>
     *
     * @param channel 日志通道
     * @param message 已渲染的日志文本
     */
    public static void infoRaw(LogChannel channel, String message) {
        Logger logger = logger(channel);
        if (logger.isLoggable(Level.INFO)) {
            logger.log(Level.INFO, message);
        }
    }

    /**
     * 记录 WARNING 日志。
     *
     * @param channel 日志通道
     * @param message 英文消息模板
     * @param args    模板参数
     */
    public static void warn(LogChannel channel, String message, Object... args) {
        log(Level.WARNING, channel, message, args);
    }

    /**
     * 记录 SEVERE（ERROR）日志。
     *
     * @param channel 日志通道
     * @param message 英文消息模板
     * @param args    模板参数
     */
    public static void error(LogChannel channel, String message, Object... args) {
        log(Level.SEVERE, channel, message, args);
    }

    /**
     * 记录异常：保留异常类型、消息与堆栈，不只记录 {@code getMessage()}。
     *
     * @param channel 日志通道
     * @param message 英文消息模板
     * @param cause   异常
     * @param args    模板参数
     */
    public static void error(LogChannel channel, String message, Throwable cause, Object... args) {
        Logger logger = logger(channel);
        if (!logger.isLoggable(Level.SEVERE)) {
            return;
        }
        logger.log(Level.SEVERE, render(message, args), cause);
    }

    /**
     * 统一日志出口。
     *
     * @param level   日志级别
     * @param channel 日志通道
     * @param message 英文消息模板
     * @param args    模板参数
     */
    private static void log(Level level, LogChannel channel, String message, Object... args) {
        Logger logger = logger(channel);
        if (!logger.isLoggable(level)) {
            return;
        }
        logger.log(level, render(message, args));
    }

    /**
     * 渲染消息模板。
     *
     * <p>使用简单的 {@code {n}} 替换而非 {@code MessageFormat}，避免数字被本地化分组
     * （如 PID 被渲染为 {@code 17,440}），日志字段保持可直接检索。</p>
     *
     * @param message 英文消息模板
     * @param args    模板参数
     * @return 渲染后的日志文本
     */
    private static String render(String message, Object... args) {
        if (args == null || args.length == 0) {
            return message;
        }
        String result = message;
        for (int index = args.length - 1; index >= 0; index--) {
            result = result.replace("{" + index + "}", String.valueOf(args[index]));
        }
        return result;
    }

    /**
     * 获取通道对应的 JUL logger。
     *
     * @param channel 日志通道
     * @return logger 实例
     */
    private static Logger logger(LogChannel channel) {
        return Logger.getLogger(LOGGER_PREFIX + channel.name().toLowerCase(Locale.ROOT));
    }
}
