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
        initRuntime();
        if (USE_SWING.equals(System.getProperty(UI_PROPERTY))) {
            // 迁移期保留的旧路径：Swing 界面。逐屏迁完之后删掉这条分支与整个 ui 包
            SwingUtilities.invokeLater(App::startUi);
            return;
        }
        // 默认走 JavaFX：窗口层已经是 EXTENDED + HeaderBar，不再有 JNA
        javafx.application.Application.launch(FxApp.class, args);
    }

    /** 界面实现选择用的系统属性名。 */
    public static final String UI_PROPERTY = "fablecode.ui";

    /** {@link #UI_PROPERTY} 的取值：走旧 Swing 界面。 */
    public static final String USE_SWING = "swing";

    /**
     * 初始化与界面无关的运行时：日志、未捕获异常、退出时排空日志。
     *
     * <p>
     * 两个入口（Swing {@link #main} 与 JavaFX {@link FxApp}）都要调，且必须<b>幂等</b> ——
     * JavaFX 的 {@code Application} 可能在同进程里被 {@code launch} 一次以上（测试场景）。
     * </p>
     */
    static synchronized void initRuntime() {
        if (runtimeReady) {
            return;
        }
        runtimeReady = true;
        LogSystem.initialize(LogConfig.defaults(AppPaths.logsDirectory()));
        Thread.setDefaultUncaughtExceptionHandler((thread, error) ->
                AppLog.error(LogChannel.APP, "uncaught_exception thread={0}", error, thread.getName()));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LogSystem.awaitIdle(LOG_DRAIN_TIMEOUT_MS);
            LogSystem.shutdown();
        }, "fablecode-shutdown"));

        AppLog.info(LogChannel.APP, "app_started os={0} java={1} ui={2}",
                System.getProperty("os.name"), System.getProperty("java.version"),
                System.getProperty(UI_PROPERTY, "fx"));
    }

    /** 运行时是否已初始化（{@link #initRuntime()} 的幂等标记）。 */
    private static boolean runtimeReady;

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
