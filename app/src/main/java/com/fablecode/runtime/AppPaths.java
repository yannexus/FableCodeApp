package com.fablecode.runtime;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 应用路径定位。
 *
 * <p>默认根目录为 {@code user.home/.fablecode}，配置、日志、会话索引都从该根目录读取。
 * 启动脚本 / 便携版可通过 {@code -Dfablecode.home=<dir>} 显式覆盖（优先级最高）。
 * 配置位于 {@code acp/}，数据位于 {@code data/}。</p>
 */
public final class AppPaths {

    /** 应用根目录系统属性名。 */
    public static final String HOME_PROPERTY = "fablecode.home";

    /** 项目工作目录覆盖属性名；缺省取进程当前目录。 */
    public static final String PROJECT_PROPERTY = "fablecode.project";

    /** ACP 配置目录名。 */
    public static final String ACP_DIRECTORY = "acp";

    /** ACP 配置文件名。 */
    public static final String ACP_CONFIG_FILE = "acp.json";

    /** 数据目录名。 */
    public static final String DATA_DIRECTORY = "data";

    /** 日志目录名。 */
    public static final String LOGS_DIRECTORY = "logs";

    /** 会话索引文件名。 */
    public static final String SESSION_INDEX_FILE = "sessions.json";

    /** 本地会话正文目录名（位于 {@code data/} 下）。 */
    public static final String SESSION_TRANSCRIPTS_DIRECTORY = "sessions";

    /** 会话图片附件目录名（位于 {@code data/} 下）。 */
    public static final String ATTACHMENTS_DIRECTORY = "attachments";

    /** 用户偏好文件名。 */
    public static final String SETTINGS_FILE = "settings.json";

    /** 文件树视图状态文件名（按工作区记住展开目录、选中文件与打开的页签）。 */
    public static final String WORKSPACE_FILE = "workspace.json";

    /** 用户键位绑定文件名（位于 data/ 下，快捷键映射 JSON）。 */
    public static final String KEY_SET_FILE = "key_set.json";

    /** 工具类禁止实例化。 */
    private AppPaths() {
    }

    /**
     * 应用根目录。
     *
     * @return 绝对路径
     */
    public static Path appRoot() {
        return resolve(System.getProperty(HOME_PROPERTY),
                Path.of(System.getProperty("user.home"), ".fablecode"));
    }

    /**
     * 确保应用根目录及其子目录存在（首次运行时只建空目录，不写任何配置）。
     *
     * <p>幂等：目录已存在时不做任何改动。{@code -Dfablecode.home} 覆盖同样生效。</p>
     */
    public static void ensureAppRoot() {
        Path root = appRoot();
        try {
            Files.createDirectories(root);
            Files.createDirectories(root.resolve(ACP_DIRECTORY));
            Files.createDirectories(root.resolve(DATA_DIRECTORY));
            Files.createDirectories(root.resolve(DATA_DIRECTORY).resolve(LOGS_DIRECTORY));
            Files.createDirectories(sessionTranscriptsDirectory());
            Files.createDirectories(attachmentsDirectory());
        } catch (IOException e) {
            throw new UncheckedIOException("failed to create app root " + root, e);
        }
    }

    /**
     * 是否运行在 jpackage 产出的应用映像中。
     *
     * <p>便携版启动时进程目录是安装目录，绝不能把它当成工作区；开发运行时应用根目录回退到 user.home/.fablecode，工作目录才回退到当前目录。
     * jpackage 会在启动配置里写入 {@code jpackage.app-version} / {@code jpackage.app-path}。</p>
     *
     * @return true 表示便携/安装包运行
     */
    public static boolean isPackaged() {
        return !System.getProperty("jpackage.app-version", "").isBlank()
                || !System.getProperty("jpackage.app-path", "").isBlank();
    }

    /**
     * 项目工作目录：{@code -Dfablecode.project=<dir>} 优先，否则进程当前目录。
     *
     * @return 绝对路径（可能不存在）
     */
    public static Path projectRoot() {
        return resolve(System.getProperty(PROJECT_PROPERTY), Path.of("").toAbsolutePath());
    }

    /**
     * ACP 配置文件路径 {@code <appRoot>/acp/acp.json}。
     *
     * @return 配置文件路径
     */
    public static Path acpConfigFile() {
        return appRoot().resolve(ACP_DIRECTORY).resolve(ACP_CONFIG_FILE);
    }

    /**
     * 数据目录 {@code <appRoot>/data}。
     *
     * @return 数据目录
     */
    public static Path dataDirectory() {
        return appRoot().resolve(DATA_DIRECTORY);
    }

    /**
     * 会话索引文件 {@code <appRoot>/data/sessions.json}。
     *
     * @return 索引文件路径（可能不存在）
     */
    public static Path sessionIndexFile() {
        return dataDirectory().resolve(SESSION_INDEX_FILE);
    }

    /**
     * 本地会话正文目录 {@code <appRoot>/data/sessions}。
     *
     * @return 会话正文目录（可能不存在）
     */
    public static Path sessionTranscriptsDirectory() {
        return dataDirectory().resolve(SESSION_TRANSCRIPTS_DIRECTORY);
    }

    /**
     * 会话图片附件目录 {@code <appRoot>/data/attachments}。
     *
     * @return 附件目录（可能不存在）
     */
    public static Path attachmentsDirectory() {
        return dataDirectory().resolve(ATTACHMENTS_DIRECTORY);
    }

    /**
     * 用户偏好文件 {@code <appRoot>/data/settings.json}。
     *
     * @return 偏好文件路径（可能不存在）
     */
    public static Path settingsFile() {
        return dataDirectory().resolve(SETTINGS_FILE);
    }

    /**
     * 文件树视图状态文件 {@code <appRoot>/data/workspace.json}。
     *
     * @return 状态文件路径（可能不存在）
     */
    public static Path workspaceStateFile() {
        return dataDirectory().resolve(WORKSPACE_FILE);
    }

    /**
     * 用户键位绑定文件 {@code <appRoot>/data/key_set.json}。
     *
     * @return 键位绑定文件路径（可能不存在）
     */
    public static Path keySetFile() {
        return dataDirectory().resolve(KEY_SET_FILE);
    }

    /**
     * 日志目录 {@code <appRoot>/data/logs}。
     *
     * @return 日志目录
     */
    public static Path logsDirectory() {
        return dataDirectory().resolve(LOGS_DIRECTORY);
    }

    /**
     * 解析根目录：优先使用显式覆盖值，否则使用回退目录。
     *
     * @param override 覆盖值；可为 null 或空白
     * @param fallback 回退目录
     * @return 绝对路径
     */
    static Path resolve(String override, Path fallback) {
        Path base = override == null || override.isBlank() ? fallback : Path.of(override);
        return base.toAbsolutePath().normalize();
    }
}
