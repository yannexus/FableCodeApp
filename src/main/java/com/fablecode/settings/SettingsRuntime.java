package com.fablecode.settings;

import com.fablecode.logging.LogSystem;
import com.fablecode.runtime.AppPaths;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 偏好的进程级入口：启动加载 + 日志子系统套用 + 保存。
 *
 * <p>UI 只认这个类；{@link SettingsStore} 只负责文件读写，不碰日志子系统。</p>
 */
public final class SettingsRuntime {

    /**
     * 日志热切换线程：关闭旧 writer 会 join 数秒，不能占 JavaFX 应用线程。
     *
     * <p>单线程保证多次保存按提交顺序套用，不会出现旧配置后落地。</p>
     */
    private static final ExecutorService LOG_APPLIER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "fablecode-logging-apply");
        thread.setDaemon(true);
        return thread;
    });

    /** 当前偏好。 */
    private static volatile AppSettings current = AppSettings.defaults();

    /** 读写器；{@link #initialize()} 之前为 null。 */
    private static volatile SettingsStore store;

    /** 工具类禁止实例化。 */
    private SettingsRuntime() {
    }

    /**
     * 启动初始化：读偏好并按 {@code logging} 分区启动日志子系统。
     */
    public static synchronized void initialize() {
        AppPaths.ensureAppRoot();
        store = new SettingsStore(AppPaths.settingsFile());
        current = store.load();
        LogSystem.initialize(current.logging().toLogConfig(AppPaths.logsDirectory()));
    }

    /**
     * 当前偏好。
     *
     * @return 偏好（不为 null）
     */
    public static AppSettings current() {
        return current;
    }

    /**
     * 读写器（退出保存布局时用）。
     *
     * @return 读写器
     */
    public static SettingsStore store() {
        SettingsStore value = store;
        if (value == null) {
            value = new SettingsStore(AppPaths.settingsFile());
            store = value;
        }
        return value;
    }

    /**
     * 保存偏好并立即套用日志配置。
     *
     * @param next 新偏好
     * @return {@code false} 表示落盘失败（内存值不变）
     */
    public static synchronized boolean save(AppSettings next) {
        if (next == null || !store().save(next)) {
            return false;
        }
        current = next;
        LogSystem.initialize(next.logging().toLogConfig(AppPaths.logsDirectory()));
        return true;
    }

    /**
     * 保存偏好并把日志热切换排到后台线程。
     *
     * <p>落盘是同步的（小文件、需要立即返回结果）；日志重启会关闭旧 writer 并 join，
     * 必须异步，否则设置页保存会冻结界面数秒。</p>
     *
     * @param next 新偏好
     * @return {@code false} 表示落盘失败（内存值不变，日志不切换）
     */
    public static synchronized boolean saveAsync(AppSettings next) {
        if (next == null || !store().save(next)) {
            return false;
        }
        current = next;
        LOG_APPLIER.execute(() ->
                LogSystem.initialize(next.logging().toLogConfig(AppPaths.logsDirectory())));
        return true;
    }

    /**
     * 保存偏好但不重启日志子系统（工作区 / 窗口几何等非日志字段用）。
     *
     * @param next 新偏好
     * @return {@code false} 表示落盘失败（内存值不变）
     */
    public static synchronized boolean remember(AppSettings next) {
        if (next == null || !store().save(next)) {
            return false;
        }
        current = next;
        return true;
    }
}
