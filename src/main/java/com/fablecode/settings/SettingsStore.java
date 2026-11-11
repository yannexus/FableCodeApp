package com.fablecode.settings;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.UnaryOperator;

/**
 * {@code data/settings.json} 读写。
 *
 * <p>
 * 加载永不抛异常：文件缺失 / 损坏 / 字段未知都回退默认值（记录一条日志），
 * 避免偏好文件把应用挡在启动之前。保存走同目录临时文件 + 原子替换，覆盖前留 {@code .bak}。
 * </p>
 */
public final class SettingsStore {

    /** JSON 解析器：忽略未知字段，便于旧版本读新文件。 */
    private final ObjectMapper mapper = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    /** 偏好文件。 */
    private final Path file;

    /**
     * 创建读写器。
     *
     * @param file 偏好文件（{@code data/settings.json}）
     */
    public SettingsStore(Path file) {
        this.file = file;
    }

    /**
     * 偏好文件路径。
     *
     * @return 路径
     */
    public Path file() {
        return file;
    }

    /**
     * 读取偏好；文件不存在或无法解析时返回默认值。
     *
     * @return 偏好（不为 null）
     */
    public synchronized AppSettings load() {
        if (file == null || !Files.isRegularFile(file)) {
            return AppSettings.defaults();
        }
        try {
            AppSettings loaded = mapper.readValue(file.toFile(), AppSettings.class);
            AppLog.info(LogChannel.APP, "settings_loaded path={0}", file);
            return loaded == null ? AppSettings.defaults() : loaded;
        } catch (IOException | RuntimeException e) {
            AppLog.warn(LogChannel.APP, "settings_unreadable path={0} error={1}",
                    file, e.getClass().getSimpleName());
            return AppSettings.defaults();
        }
    }

    /**
     * 保存偏好；失败只记录日志并返回 {@code false}。
     *
     * @param settings 偏好
     * @return {@code true} 表示已落盘
     */
    public synchronized boolean save(AppSettings settings) {
        if (file == null || settings == null) {
            return false;
        }
        try {
            Path target = file.toAbsolutePath();
            Path dir = target.getParent();
            if (dir != null) {
                Files.createDirectories(dir);
            }
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Path backup = target.resolveSibling(target.getFileName() + ".bak");
            mapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), settings);
            if (Files.isRegularFile(target)) {
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            move(tmp, target);
            AppLog.info(LogChannel.APP, "settings_saved path={0}", target);
            return true;
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "settings_save_failed path={0} error={1}",
                    file, e.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * 读改写：先读磁盘最新值，应用变换后写回。
     *
     * <p>退出保存窗口几何时用它，避免覆盖期间设置页刚写入的日志偏好。</p>
     *
     * @param change 变换
     * @return 最新偏好；写失败时返回变换后的值
     */
    public synchronized AppSettings update(UnaryOperator<AppSettings> change) {
        AppSettings current = load();
        AppSettings next = change == null ? current : change.apply(current);
        save(next);
        return next;
    }

    /**
     * 原子替换：不支持原子移动的文件系统退化为普通替换。
     */
    private static void move(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
