package com.fablecode.runtime;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 平台命令解析。
 *
 * <p>Windows 下 {@code opencode} 通常由 npm 生成 {@code opencode.cmd}；ProcessBuilder
 * 不能直接执行批处理，因此解析到 {@code .cmd}/{@code .bat} 时用 {@code cmd.exe /d /c}
 * 包装。参数始终以数组传递，不拼接成单一命令行字符串。</p>
 */
public final class PlatformCommandResolver {

    /** 当前平台是否为 Windows。 */
    private static final boolean WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    /** Windows 可执行扩展名按优先级排列；忽略 npm 生成的无扩展名 sh 脚本。 */
    private static final List<String> WINDOWS_EXTENSIONS = List.of(".exe", ".cmd", ".bat", ".com");

    /** Windows 批处理文件扩展名。 */
    private static final List<String> WINDOWS_SCRIPT_EXTENSIONS = List.of(".cmd", ".bat");

    /** 工具类禁止实例化。 */
    private PlatformCommandResolver() {
    }

    /**
     * 在 {@code PATH} 中查找可执行文件。
     *
     * @param command 命令名或路径
     * @return 解析到的绝对路径；未找到时为空
     */
    public static Optional<Path> findExecutable(String command) {
        if (command == null || command.isBlank()) {
            return Optional.empty();
        }
        Path direct = Path.of(command);
        if (direct.isAbsolute() || command.contains("/") || command.contains("\\")) {
            return Files.isRegularFile(direct) ? Optional.of(direct.toAbsolutePath()) : Optional.empty();
        }
        String pathValue = System.getenv("PATH");
        if (pathValue == null || pathValue.isBlank()) {
            return Optional.empty();
        }
        for (String entry : pathValue.split(File.pathSeparator)) {
            if (entry.isBlank()) {
                continue;
            }
            Path directory = Path.of(entry);
            Optional<Path> candidate = findInDirectory(directory, command);
            if (candidate.isPresent()) {
                return candidate;
            }
        }
        return Optional.empty();
    }

    /**
     * 将命令与参数解析为 ProcessBuilder 可直接使用的命令数组。
     *
     * @param command 可执行文件名或路径
     * @param args    启动参数
     * @return 命令数组；命令未找到时原样返回，由 ProcessBuilder 报错
     */
    public static List<String> resolve(String command, List<String> args) {
        List<String> arguments = args == null ? List.of() : args;
        Optional<Path> executable = findExecutable(command);
        if (executable.isEmpty()) {
            List<String> unresolved = new ArrayList<>();
            unresolved.add(command);
            unresolved.addAll(arguments);
            return List.copyOf(unresolved);
        }
        Path path = executable.get();
        if (WINDOWS && isWindowsScript(path)) {
            List<String> wrapped = new ArrayList<>();
            wrapped.add(comspec());
            wrapped.add("/d");
            wrapped.add("/c");
            wrapped.add(path.toString());
            wrapped.addAll(arguments);
            return List.copyOf(wrapped);
        }
        List<String> resolved = new ArrayList<>();
        resolved.add(path.toString());
        resolved.addAll(arguments);
        return List.copyOf(resolved);
    }

    /**
     * 在单个目录中按平台规则查找命令。
     *
     * @param directory 目录
     * @param command   命令名
     * @return 匹配的可执行文件
     */
    private static Optional<Path> findInDirectory(Path directory, String command) {
        if (!WINDOWS) {
            Path candidate = directory.resolve(command);
            return Files.isRegularFile(candidate) && Files.isExecutable(candidate)
                    ? Optional.of(candidate.toAbsolutePath())
                    : Optional.empty();
        }
        if (hasWindowsExtension(command)) {
            Path exact = directory.resolve(command);
            return Files.isRegularFile(exact) ? Optional.of(exact.toAbsolutePath()) : Optional.empty();
        }
        for (String extension : WINDOWS_EXTENSIONS) {
            Path candidate = directory.resolve(command + extension);
            if (Files.isRegularFile(candidate)) {
                return Optional.of(candidate.toAbsolutePath());
            }
        }
        return Optional.empty();
    }

    /**
     * 判断命令是否已带 Windows 可执行扩展名。
     *
     * @param command 命令名
     * @return 已带扩展名时为 {@code true}
     */
    private static boolean hasWindowsExtension(String command) {
        String lower = command.toLowerCase(Locale.ROOT);
        return WINDOWS_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    /**
     * 判断路径是否为需要 cmd.exe 包装的批处理脚本。
     *
     * @param path 可执行文件路径
     * @return 批处理脚本为 {@code true}
     */
    private static boolean isWindowsScript(Path path) {
        String lower = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return WINDOWS_SCRIPT_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    /**
     * 获取 Windows 命令解释器路径。
     *
     * @return {@code ComSpec} 或默认 {@code cmd.exe}
     */
    private static String comspec() {
        String comspec = System.getenv("ComSpec");
        return comspec == null || comspec.isBlank() ? "cmd.exe" : comspec;
    }
}
