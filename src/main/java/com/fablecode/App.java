package com.fablecode;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogConfig;
import com.fablecode.logging.LogSystem;
import com.fablecode.runtime.AppPaths;
import com.fablecode.ui.FableCodeWindow;
import com.fablecode.ui.fixture.PreviewScenario;
import com.fablecode.ui.theme.FableCodeTheme;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * FableCode 桌面应用入口。
 *
 * <p>启动顺序：日志子系统 → FableCode 主题 → 主窗口。日志在后台初始化，Swing 相关
 * 装配全部在 EDT 上执行，避免跨线程创建组件。</p>
 */
public final class App {

    /** 退出前等待日志排空的最长时间（毫秒）。 */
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
     * 预览场景系统属性名（开发期截图比对用；生产启动不设置即为真实空会话）。
     */
    public static final String PREVIEW_PROPERTY = "fablecode.preview";

    /**
     * 在 EDT 上安装主题并显示主窗口。
     */
    private static void startUi() {
        try {
            FableCodeTheme.install();
            PreviewScenario scenario =
                    PreviewScenario.fromProperty(System.getProperty(PREVIEW_PROPERTY));
            FableCodeWindow window = new FableCodeWindow(scenario);
            window.show();
            AppLog.info(LogChannel.APP, "ui_started");
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.APP, "ui_start_failed", e);
            JOptionPane.showMessageDialog(null, I18n.get(I18nKeys.UI_ERROR_STARTUP),
                    I18n.get(I18nKeys.APP_NAME), JOptionPane.ERROR_MESSAGE);
        }
    }
}
