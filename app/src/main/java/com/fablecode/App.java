package com.fablecode;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogSystem;
import com.fablecode.logging.ThirdPartyLogBridge;
import com.fablecode.runtime.AppPaths;
import com.fablecode.settings.AppSettings;
import com.fablecode.settings.SettingsRuntime;
import java.util.Locale;
import java.util.TimeZone;
import javafx.application.Application;

/**
 * FableCode 桌面应用入口。
 *
 * <p>
 * 启动顺序：日志子系统 → JavaFX 界面（{@link FxApp}）。
 * Swing 实现已于 2026-11-02 整体删除：窗口层是 {@code StageStyle.EXTENDED} + {@code HeaderBar}，
 * 组件全在 {@code com.fablecode.ui} 下，不再有 JNA、窗口过程、LAF 这些东西。
 * </p>
 */
public final class App {

    /** 退出前等待日志排空的最长时间（毫秒）。 */
    private static final long LOG_DRAIN_TIMEOUT_MS = 2_000L;

    /** 运行时是否已初始化（{@link #initRuntime()} 的幂等标记）。 */
    private static boolean runtimeReady;

    /** 工具类禁止实例化。 */
    private App() {
    }

    /**
     * 应用入口。
     *
     * @param args 透传给 JavaFX
     */
    public static void main(String[] args) {
        initRuntime();
        Application.launch(FxApp.class, args);
    }

    /**
     * 当前用户偏好。
     *
     * @return 偏好（不为 null）
     */
    static AppSettings settings() {
        return SettingsRuntime.current();
    }

    /**
     * 初始化与界面无关的运行时：日志、未捕获异常、退出时排空日志。
     *
     * <p>
     * 幂等：JavaFX 的 {@code Application} 可能在同进程里被 {@code launch} 一次以上（测试场景）。
     * </p>
     */
    static synchronized void initRuntime() {
        if (runtimeReady) {
            return;
        }
        runtimeReady = true;
        SettingsRuntime.initialize();
        // 第三方 JUL 日志统一走 APP 通道，避免绕过滚动、总量清理与脱敏。
        ThirdPartyLogBridge.install();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) ->
                AppLog.error(LogChannel.APP, "uncaught_exception thread={0}", error, thread.getName()));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LogSystem.awaitIdle(LOG_DRAIN_TIMEOUT_MS);
            LogSystem.shutdown();
        }, "fablecode-shutdown"));

        String version = System.getProperty("jpackage.app-version");
        if (version == null || version.isBlank()) {
            version = App.class.getPackage().getImplementationVersion();
        }
        if (version == null || version.isBlank()) {
            version = "dev";
        }
        AppLog.info(LogChannel.APP,
                "app_started version={0} os={1} java={2} locale={3} timezone={4} root={5} logs={6}",
                version,
                System.getProperty("os.name"),
                System.getProperty("java.version"),
                Locale.getDefault().toLanguageTag(),
                TimeZone.getDefault().getID(),
                AppPaths.appRoot(),
                AppPaths.logsDirectory());
    }
}
