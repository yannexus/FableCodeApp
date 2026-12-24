package com.fablecode.logging;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.logging.ConsoleHandler;
import java.util.logging.Filter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * 第三方 JUL 日志桥：把非 {@code fablecode.*} 的 JUL 记录汇总到 APP 通道。
 *
 * <p>只在应用运行时安装一次，替换默认 ConsoleHandler，避免第三方库日志绕过脱敏、
 * 滚动与总量清理直接打到控制台。</p>
 */
public final class ThirdPartyLogBridge {

    /** 应用 logger 前缀；这些日志已由分通道 Handler 接管，不能再次桥接。 */
    private static final String APP_LOGGER_PREFIX = "fablecode.";

    /** 是否已安装。 */
    private static boolean installed;

    /** 工具类禁止实例化。 */
    private ThirdPartyLogBridge() {
    }

    /**
     * 安装第三方日志桥；重复调用幂等。
     */
    public static synchronized void install() {
        if (installed) {
            return;
        }
        Logger root = Logger.getLogger("");
        for (Handler handler : root.getHandlers()) {
            if (handler instanceof ConsoleHandler) {
                root.removeHandler(handler);
            }
        }
        root.addHandler(createHandler());
        if (root.getLevel() == null || root.getLevel().intValue() > Level.INFO.intValue()) {
            root.setLevel(Level.INFO);
        }
        installed = true;
    }

    /**
     * 创建桥接 Handler；包内可见，便于测试。
     *
     * @return JUL Handler
     */
    static Handler createHandler() {
        BridgeHandler handler = new BridgeHandler();
        handler.setLevel(Level.INFO);
        handler.setFilter(new BridgeFilter());
        return handler;
    }

    /** 仅接收非应用包名的日志记录。 */
    private static final class BridgeFilter implements Filter {

        @Override
        public boolean isLoggable(LogRecord record) {
            if (record == null) {
                return false;
            }
            String name = record.getLoggerName();
            return name == null || !name.startsWith(APP_LOGGER_PREFIX);
        }
    }

    /** 转发到 APP 通道的 Handler。 */
    private static final class BridgeHandler extends Handler {

        @Override
        public void publish(LogRecord record) {
            if (!isLoggable(record)) {
                return;
            }
            String loggerName = record.getLoggerName() == null ? "" : record.getLoggerName();
            String message = messageOf(record);
            int level = record.getLevel() == null ? Level.INFO.intValue() : record.getLevel().intValue();
            if (level >= Level.SEVERE.intValue()) {
                if (record.getThrown() != null) {
                    AppLog.error(LogChannel.APP, "third_party_log logger={0} message={1}",
                            record.getThrown(), loggerName, message);
                } else {
                    AppLog.error(LogChannel.APP, "third_party_log logger={0} message={1}",
                            loggerName, message);
                }
            } else if (level >= Level.WARNING.intValue()) {
                AppLog.warn(LogChannel.APP, "third_party_log logger={0} message={1}",
                        loggerName, message);
            } else {
                AppLog.info(LogChannel.APP, "third_party_log logger={0} message={1}",
                        loggerName, message);
            }
        }

        @Override
        public void flush() {
            // 由 LogSystem 统一刷新
        }

        @Override
        public void close() {
            // 桥接 Handler 生命周期跟随 JVM
        }

        /** 按 JUL 占位符规则渲染消息；渲染失败时退回原始模板。 */
        private static String messageOf(LogRecord record) {
            String raw = record.getMessage();
            if (raw == null) {
                return "";
            }
            Object[] params = record.getParameters();
            if (params == null || params.length == 0) {
                return raw;
            }
            try {
                return new MessageFormat(raw, Locale.ROOT).format(params);
            } catch (RuntimeException invalidPattern) {
                return raw;
            }
        }
    }
}