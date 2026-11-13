package com.fablecode.runtime;

import java.nio.file.Path;

/**
 * 应用路径定位。
 *
 * <p>便携版根目录由启动脚本通过 {@code -Dfablecode.home=<dir>} 指定；开发环境回退到当前
 * 工作目录。配置位于 {@code acp/}，数据位于 {@code data/}。</p>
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

    /** 用户偏好文件名。 */
    public static final String SETTINGS_FILE = "settings.json";

    /** 工具类禁止实例化。 */
    private AppPaths() {
    }

    /**
     * 应用根目录。
     *
     * @return 绝对路径
     */
    public static Path appRoot() {
        return resolve(System.getProperty(HOME_PROPERTY), Path.of("").toAbsolutePath());
    }

    /**
     * 是否运行在 jpackage 产出的应用映像中。
     *
     * <p>便携版启动时进程目录是安装目录，绝不能把它当成工作区；开发运行仍允许回退到当前目录。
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
     * 用户偏好文件 {@code <appRoot>/data/settings.json}。
     *
     * @return 偏好文件路径（可能不存在）
     */
    public static Path settingsFile() {
        return dataDirectory().resolve(SETTINGS_FILE);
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
