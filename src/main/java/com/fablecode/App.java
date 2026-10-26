package com.fablecode;

import com.fable.core.FableUI;
import com.fable.theme.ThemeMode;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogConfig;
import com.fablecode.logging.LogSystem;
import com.fablecode.runtime.AppPaths;
import com.fablecode.ui.FableCodeFrame;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * FableCode 桌面应用入口。
 *
 * <p>启动顺序：日志子系统 → FableUI LAF → 主窗口。日志路径、主题与窗口均在 EDT 上
 * 初始化的部分分别处理，避免在非 EDT 上创建 Swing 组件。</p>
 */
public final class App {

    /** 日志排空等待时间（毫秒）。 */
    private static final long LOG_DRAIN_TIMEOUT_MS = 2_000L;

    /** 工具类禁止实例化。 */
    private App() {
    }

    /**
     * 应用入口。
     *
     * @param args 忽略
     */
    public static void main(String[] args) {
        LogSystem.initialize(LogConfig.defaults(AppPaths.logsDirectory()));
        Thread.setDefaultUncaughtExceptionHandler((thread, error) ->
                AppLog.error(LogChannel.APP, "uncaught_exception thread={0}", error, thread.getName()));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LogSystem.awaitIdle(LOG_DRAIN_TIMEOUT_MS);
            LogSystem.shutdown();
        }, "fablecode-shutdown"));

        AppLog.info(LogChannel.APP, "app_started os={0} java={1}",
                System.getProperty("os.name"), System.getProperty("java.version"));
        SwingUtilities.invokeLater(App::startUi);
    }

    /**
     * 在 EDT 上初始化 LAF 并显示主窗口。
     */
    private static void startUi() {
        try {
            FableUI.setup(ThemeMode.DARK);
            FableCodeFrame frame = new FableCodeFrame();
            frame.show();
            AppLog.info(LogChannel.APP, "ui_started");
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.APP, "ui_start_failed", e);
            JOptionPane.showMessageDialog(null, I18n.get(I18nKeys.UI_ERROR_STARTUP),
                    I18n.get(I18nKeys.APP_NAME), JOptionPane.ERROR_MESSAGE);
        }
    }
}
