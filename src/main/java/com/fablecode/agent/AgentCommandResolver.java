package com.fablecode.agent;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/**
 * 把 {@code AgentProfile.command} 解析成磁盘上的可执行文件（设置页「Check command」用）。
 *
 * <p>
 * 只做查找，不执行——配置里的 command 是用户输入，弹出任何进程都可能被当成执行入口。
 * 含路径分隔符的按路径判定；否则按 {@code PATH} 顺序找，Windows 再按 {@code PATHEXT} 补扩展名。
 * </p>
 */
public final class AgentCommandResolver {

    /** Windows 判定（只影响是否补 PATHEXT 扩展名）。 */
    private static final boolean WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    /** Windows 默认 PATHEXT（环境变量缺失时兜底）。 */
    private static final String DEFAULT_PATHEXT = ".COM;.EXE;.BAT;.CMD";

    private AgentCommandResolver() {
    }

    /**
     * 解析命令。
     *
     * @param command 可执行文件名或路径
     * @return 命中时返回绝对路径；找不到返回空
     */
    public static Optional<Path> resolve(String command) {
        if (command == null || command.isBlank()) {
            return Optional.empty();
        }
        String value = command.trim();
        // 带引号的路径（"C:\Program Files\x.exe"）：去掉引号再判定
        if (value.length() > 1 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        if (value.indexOf('/') >= 0 || value.indexOf('\\') >= 0) {
            return asFile(value);
        }
        String path = System.getenv("PATH");
        if (path == null || path.isBlank()) {
            return Optional.empty();
        }
        for (String dir : path.split(java.io.File.pathSeparator)) {
            if (dir.isBlank()) {
                continue;
            }
            Optional<Path> hit = asFile(Path.of(dir, value).toString());
            if (hit.isPresent()) {
                return hit;
            }
            if (WINDOWS) {
                for (String ext : extensions()) {
                    hit = asFile(Path.of(dir, value + ext).toString());
                    if (hit.isPresent()) {
                        return hit;
                    }
                }
            }
        }
        return Optional.empty();
    }

    /**
     * 路径存在且是可执行文件时返回绝对路径。
     */
    private static Optional<Path> asFile(String raw) {
        try {
            Path candidate = Path.of(raw).toAbsolutePath().normalize();
            if (!Files.isRegularFile(candidate)) {
                return Optional.empty();
            }
            // POSIX 看执行位；Windows 没有执行位，扩展名在 PATHEXT 里即视为可执行
            if (!WINDOWS || Files.isExecutable(candidate)) {
                return Optional.of(candidate);
            }
            return WINDOWS && hasExecutableExtension(candidate) ? Optional.of(candidate) : Optional.empty();
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    /**
     * 扩展名是否在 PATHEXT 里。
     */
    private static boolean hasExecutableExtension(Path file) {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        for (String ext : extensions()) {
            if (name.endsWith(ext.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    /**
     * PATHEXT 列表（统一带点、大写）。
     */
    private static String[] extensions() {
        String raw = System.getenv("PATHEXT");
        if (raw == null || raw.isBlank()) {
            raw = DEFAULT_PATHEXT;
        }
        String[] parts = raw.split(";");
        String[] result = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String value = parts[i].trim().toUpperCase(Locale.ROOT);
            result[i] = value.startsWith(".") ? value : "." + value;
        }
        return result;
    }
}
