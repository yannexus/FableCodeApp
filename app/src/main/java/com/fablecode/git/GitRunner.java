package com.fablecode.git;

import com.fablecode.settings.SettingsRuntime;
import java.util.function.Function;

/**
 * Git 可执行文件解析：优先环境变量，其次设置页里的自定义路径，最后用 PATH 里的 {@code git}。
 *
 * <p>每次执行 Git 命令前现取一次（{@link #current()}），所以设置页保存后下一条命令立即生效，
 * 不需要重建 {@link GitService} 或重启应用。</p>
 */
public final class GitRunner {

    /** 首选环境变量：值为 git 可执行文件的绝对路径或命令名。 */
    public static final String ENV_VAR = "FABLECODE_GIT";

    /** 兼容环境变量：未设置 {@link #ENV_VAR} 时读取，方便沿用其他工具的习惯。 */
    public static final String FALLBACK_ENV_VAR = "GIT_EXECUTABLE";

    /** 兜底命令：交给操作系统在 PATH 中查找。 */
    public static final String DEFAULT_EXECUTABLE = "git";

    /** 工具类禁止实例化。 */
    private GitRunner() {
    }

    /**
     * 当前生效的 Git 可执行文件。
     *
     * @return 可执行文件路径或命令名（非空）
     */
    public static String current() {
        return resolve(System::getenv, SettingsRuntime.current().git().runner());
    }

    /**
     * 按优先级解析 Git 可执行文件。
     *
     * <p>优先级：{@code FABLECODE_GIT} → {@code GIT_EXECUTABLE} → 自定义路径 → {@code git}。
     * 空白值视为未设置，路径会去掉首尾空白。</p>
     *
     * @param env        环境变量读取函数（测试可注入）
     * @param configured 设置页保存的自定义路径
     * @return 可执行文件路径或命令名（非空）
     */
    public static String resolve(Function<String, String> env, String configured) {
        String fromEnv = trimToEmpty(env == null ? null : env.apply(ENV_VAR));
        if (!fromEnv.isEmpty()) {
            return fromEnv;
        }
        String fromFallback = trimToEmpty(env == null ? null : env.apply(FALLBACK_ENV_VAR));
        if (!fromFallback.isEmpty()) {
            return fromFallback;
        }
        String custom = trimToEmpty(configured);
        return custom.isEmpty() ? DEFAULT_EXECUTABLE : custom;
    }

    /** null 安全地取首尾去空白后的字符串。 */
    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}