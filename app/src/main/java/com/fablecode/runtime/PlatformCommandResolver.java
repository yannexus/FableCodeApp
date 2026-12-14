package com.fablecode.runtime;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 平台命令解析。
 *
 * <p>Windows 下 {@code opencode} 通常由 npm 生成 {@code opencode.cmd}；ProcessBuilder
 * 不能直接执行批处理，因此解析到 {@code .cmd}/{@code .bat} 时用 {@code cmd.exe /d /c}
 * 包装。参数始终以数组传递，不拼接成单一命令行字符串。</p>
 *
 * <p><b>拆壳</b>：npm 的 cmd shim 只是转发器（最后一行调用真正的 exe / node 脚本），
 * 因此先把壳「拆开」直接起目标。这样省掉一个中间进程，也避免 PowerShell 管道
 * 按系统代码页重编码标准输入（非 ASCII 提示词会变成非法 JSON）。</p>
 *
 * <p><b>runner</b>：拆不开时（壳里跑的不是 exe，例如 {@code node script.js}）
 * 才需要解释器。此时用用户配置的 runner（设置页「Command runner」）；
 * 未配置则回退平台默认（Windows 为 cmd.exe，其它平台直接执行，不套 shell）。</p>
 */
public final class PlatformCommandResolver {

    /** 当前平台是否为 Windows。 */
    private static final boolean WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    /** Windows 可执行扩展名按优先级排列；忽略 npm 生成的无扩展名 sh 脚本。 */
    private static final List<String> WINDOWS_EXTENSIONS = List.of(".exe", ".cmd", ".bat", ".com");

    /** Windows 批处理文件扩展名。 */
    private static final List<String> WINDOWS_SCRIPT_EXTENSIONS = List.of(".cmd", ".bat");

    /** 批处理脚本最大读取字节数；超大的脚本不拆壳，直接回退解释器包装。 */
    private static final long MAX_SCRIPT_BYTES = 64L * 1024L;

    /** 行首的可执行文件名（带引号或不带引号），按 exe 后缀匹配。 */
    private static final Pattern EXE_TOKEN = Pattern.compile("\"?([^\"\\s]+\\.exe)\"?",
            Pattern.CASE_INSENSITIVE);

    /** npm 在 cmd 壳里记录 node 路径的变量赋值：{@code SET "_prog=%dp0%\node.exe"}。 */
    private static final Pattern PROG_SETTING = Pattern.compile(
            "SET\\s+\"?_prog=([^\"\\r\\n]+)\"?", Pattern.CASE_INSENSITIVE);

    /**
     * npm 用 {@code "%_prog%" "目标" %*} 转发脚本（{@code node.exe} 在变量里，不是行首）。
     *
     * <p>目标可能带引号也可能裸写，且**不一定带扩展名**：CodeBuddy 这类包的 shim 转发的是
     * {@code node_modules\...\bin\codebuddy}（无扩展名，首行 {@code #!/usr/bin/env node}）。
     * 只认 {@code .js} 一类的后缀会漏拆，落到 PowerShell runner 后非 ASCII 提示词就被重编码。</p>
     */
    private static final Pattern PROG_SCRIPT = Pattern.compile(
            "\"%_prog%\"\\s+(?:\"([^\"]+)\"|([^\\s\"]+))", Pattern.CASE_INSENSITIVE);

    /**
     * 批处理壳拆出来的真实启动目标。
     *
     * @param executable  可执行文件
     * @param leadingArgs 可执行文件之前需要带上的参数（例如 node 的脚本路径）
     */
    private record BatchTarget(Path executable, List<String> leadingArgs) {
    }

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
                    ? Optional.of(candidate)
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
     * 将命令与参数解析为 ProcessBuilder 可直接使用的命令数组（平台默认解释器）。
     *
     * @param command 可执行文件名或路径
     * @param args    启动参数
     * @return 命令数组；命令未找到时原样返回，由 ProcessBuilder 报错
     */
    public static List<String> resolve(String command, List<String> args) {
        return resolve(command, args, "");
    }

    /**
     * 将命令与参数解析为 ProcessBuilder 可直接使用的命令数组。
     *
     * @param command       可执行文件名或路径
     * @param args          启动参数
     * @param commandRunner 用户指定的命令行解释器路径；空串表示用平台默认
     * @return 命令数组；命令未找到时原样返回，由 ProcessBuilder 报错
     */
    public static List<String> resolve(String command, List<String> args, String commandRunner) {
        List<String> arguments = args == null ? List.of() : args;
        Optional<Path> executable = findExecutable(command);
        if (executable.isEmpty()) {
            List<String> unresolved = new ArrayList<>();
            unresolved.add(command);
            unresolved.addAll(arguments);
            return List.copyOf(unresolved);
        }
        Path path = executable.get();
        // 非 Windows、以及 Windows 下的 .exe/.com：一律直接执行，不套 shell。
        if (!WINDOWS || !isWindowsScript(path)) {
            return direct(path, arguments);
        }
        // 批处理壳：先拆出它真正要执行的命令，直接起目标（省掉 cmd.exe）。
        Optional<BatchTarget> target = unwrapBatchTarget(path);
        if (target.isPresent()) {
            List<String> resolved = new ArrayList<>();
            resolved.add(target.get().executable().toString());
            resolved.addAll(target.get().leadingArgs());
            resolved.addAll(arguments);
            return List.copyOf(resolved);
        }
        // 拆不开才需要解释器。
        return shellWrap(path, arguments, commandRunner);
    }

    /**
     * 直接执行目标文件。
     */
    private static List<String> direct(Path path, List<String> args) {
        List<String> resolved = new ArrayList<>();
        resolved.add(path.toString());
        resolved.addAll(args);
        return List.copyOf(resolved);
    }

    /**
     * 从批处理壳里找出它真正要执行的命令。
     *
     * <p>npm 生成的 cmd shim 有三种形态：</p>
     * <ol>
     *   <li>最后一行直接是 {@code "%dp0%\node_modules\...\tool.exe" %*}——
     *       从脚本末尾往前找第一行「以 exe 结尾的可执行名开头」的行，展开
     *       {@code %~dp0} / {@code %dp0%} 后校验文件真实存在。</li>
     *   <li>先 {@code SET "_prog=..."} 记录解释器，再用
     *       {@code "%_prog%" "%dp0%\...\run.cjs" %*} 转发脚本（豆包 CLI 就是这种）。
     *       这种壳必须把变量还原成真实的 {@code node.exe}：否则会落到配置的
     *       PowerShell runner，而 PowerShell 的管道读入会按系统代码页解码标准输入，
     *       非 ASCII 提示词被破坏后变成非法 JSON（2026-12-10 实测 Parse error）。</li>
     *   <li>同一种转发，但目标是**无扩展名**的 bin 入口（CodeBuddy 的
     *       {@code node_modules\@tencent-ai\codebuddy-code\bin\codebuddy}）。
     *       此前只认 {@code .js/.cjs/.mjs}，这类壳拆不开，同样掉进 PowerShell runner，
     *       中文提示词被按 GBK 重编码成乱码、部分报文变成非法 JSON（2026-12-14，HB-104）。</li>
     * </ol>
     *
     * @param script 批处理脚本路径
     * @return 拆出来的启动目标；找不到时为空
     */
    private static Optional<BatchTarget> unwrapBatchTarget(Path script) {
        for (List<String> lines : readScriptLines(script)) {
            for (int i = lines.size() - 1; i >= 0; i--) {
                Optional<Path> candidate = batchExeCandidate(lines.get(i), script.getParent());
                if (candidate.isPresent()) {
                    return Optional.of(new BatchTarget(candidate.get(), List.of()));
                }
            }
            Optional<BatchTarget> forwarded = batchProgCandidate(lines, script.getParent());
            if (forwarded.isPresent()) {
                return forwarded;
            }
        }
        return Optional.empty();
    }

    /**
     * 解析 npm 的 {@code SET "_prog=..."} + {@code "%_prog%" "script.js"} 转发形态。
     *
     * @param lines   脚本文本行
     * @param baseDir 脚本所在目录（{@code %~dp0} 展开成它）
     * @return 启动目标；不是这种形态或目标不存在时为空
     */
    private static Optional<BatchTarget> batchProgCandidate(List<String> lines, Path baseDir) {
        List<String> progs = new ArrayList<>();
        String forwarded = null;
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            Matcher setter = PROG_SETTING.matcher(line);
            if (setter.find()) {
                progs.add(setter.group(1).trim());
                continue;
            }
            Matcher scriptMatcher = PROG_SCRIPT.matcher(line);
            if (scriptMatcher.find()) {
                String quoted = scriptMatcher.group(1);
                forwarded = (quoted != null ? quoted : scriptMatcher.group(2)).trim();
            }
        }
        if (progs.isEmpty() || forwarded == null) {
            return Optional.empty();
        }
        Path scriptPath = expandDp0(forwarded, baseDir);
        if (!Files.isRegularFile(scriptPath)) {
            return Optional.empty();
        }
        for (String prog : progs) {
            Path executable = resolveProgram(prog, baseDir);
            if (executable != null) {
                return Optional.of(new BatchTarget(executable,
                        List.of(scriptPath.toAbsolutePath().toString())));
            }
        }
        return Optional.empty();
    }

    /**
     * 把 {@code _prog} 的取值还原成真实可执行文件。
     *
     * @param prog    shim 里记录的取值，可能是路径，也可能是 {@code node} 这样的命令名
     * @param baseDir 脚本所在目录
     * @return 可执行文件；无法定位时为 {@code null}
     */
    private static Path resolveProgram(String prog, Path baseDir) {
        Path expanded = expandDp0(prog, baseDir);
        if (Files.isRegularFile(expanded)) {
            return expanded.toAbsolutePath();
        }
        if (prog.contains("/") || prog.contains("\\")) {
            return null;
        }
        return findExecutable(prog).orElse(null);
    }

    /**
     * 读取脚本文本；UTF-8 与字节保真两种解码都试一遍，避免非 ASCII 路径被误判。
     *
     * @param script 脚本路径
     * @return 各解码下的脚本行；读取失败时为空列表
     */
    private static List<List<String>> readScriptLines(Path script) {
        byte[] bytes;
        try {
            if (Files.size(script) > MAX_SCRIPT_BYTES) {
                return List.of();
            }
            bytes = Files.readAllBytes(script);
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
        List<List<String>> decoded = new ArrayList<>();
        for (java.nio.charset.Charset charset : List.of(StandardCharsets.UTF_8,
                StandardCharsets.ISO_8859_1)) {
            decoded.add(List.of(new String(bytes, charset).split("\r?\n", -1)));
        }
        return decoded;
    }

    /**
     * 判断某一行是否以 exe 开头，并解析出该 exe 的真实路径。
     *
     * @param line     脚本行
     * @param baseDir  脚本所在目录（{@code %~dp0} 展开成它）
     * @return 可执行的 exe 路径；该行不是 exe 开头或文件不存在时为空
     */
    private static Optional<Path> batchExeCandidate(String line, Path baseDir) {
        if (line == null) {
            return Optional.empty();
        }
        String trimmed = line.trim();
        // 去掉行首的 @ （echo 抑制），批处理命令行允许它。
        if (trimmed.startsWith("@")) {
            trimmed = trimmed.substring(1).trim();
        }
        if (trimmed.isEmpty() || trimmed.startsWith("::")) {
            return Optional.empty();
        }
        Matcher matcher = EXE_TOKEN.matcher(trimmed);
        if (!matcher.lookingAt()) {
            return Optional.empty();
        }
        String token = matcher.group(1);
        if (!token.toLowerCase(Locale.ROOT).endsWith(".exe")) {
            return Optional.empty();
        }
        Path resolved = expandDp0(token, baseDir);
        return Files.isRegularFile(resolved) ? Optional.of(resolved.toAbsolutePath()) : Optional.empty();
    }

    /**
     * 展开批处理里的 {@code %~dp0} / {@code %dp0%} 为脚本所在目录。
     *
     * @param token   原始路径串
     * @param baseDir 脚本所在目录
     * @return 展开后的路径；无法解析时返回原串对应的相对路径
     */
    private static Path expandDp0(String token, Path baseDir) {
        String prefix = baseDir == null ? "" : baseDir.toAbsolutePath().toString();
        if (!prefix.isEmpty() && !prefix.endsWith(File.separator)) {
            prefix = prefix + File.separator;
        }
        String expanded = token
                .replace("%~dp0", prefix)
                .replace("%dp0%", prefix)
                .replace("%dp0", prefix);
        try {
            Path path = Path.of(expanded);
            if (path.isAbsolute() || baseDir == null) {
                return path;
            }
            return baseDir.resolve(expanded);
        } catch (RuntimeException e) {
            return Path.of(expanded);
        }
    }

    /**
     * 需要解释器时按 runner 组装命令。
     *
     * @param script        脚本路径
     * @param args          启动参数
     * @param commandRunner 用户指定的解释器；空串表示平台默认
     * @return 命令数组
     */
    private static List<String> shellWrap(Path script, List<String> args, String commandRunner) {
        String runner = commandRunner == null ? "" : commandRunner.trim();
        if (runner.isEmpty()) {
            return cmdWrap(comspec(), script, args);
        }
        Optional<Path> runnerPath = findExecutable(runner);
        String executable = runnerPath.map(Path::toString).orElse(runner);
        switch (RunnerKind.of(executable)) {
            case POWERSHELL -> {
                // PowerShell 只能解释 .ps1：批处理改用同名的 .ps1 壳；没有就回退 cmd.exe。
                if (isBatch(script)) {
                    Optional<Path> ps1 = sibling(script, ".ps1");
                    if (ps1.isEmpty()) {
                        return cmdWrap(comspec(), script, args);
                    }
                    return powershellWrap(executable, ps1.get(), args);
                }
                return powershellWrap(executable, script, args);
            }
            case CMD -> {
                return cmdWrap(executable, script, args);
            }
            default -> {
                // POSIX shell：批处理改用同名的无扩展名 sh 壳；没有就回退 cmd.exe。
                if (isBatch(script)) {
                    Optional<Path> sh = sibling(script, "");
                    if (sh.isEmpty()) {
                        return cmdWrap(comspec(), script, args);
                    }
                    return List.copyOf(prefixed(executable, sh.get(), args));
                }
                return List.copyOf(prefixed(executable, script, args));
            }
        }
    }

    /**
     * 用 cmd.exe 执行批处理。
     */
    private static List<String> cmdWrap(String cmdExe, Path script, List<String> args) {
        List<String> command = new ArrayList<>();
        command.add(cmdExe);
        command.add("/d");
        command.add("/c");
        command.add(script.toString());
        command.addAll(args);
        return List.copyOf(command);
    }

    /**
     * 用 PowerShell 执行脚本。
     */
    private static List<String> powershellWrap(String runner, Path script, List<String> args) {
        List<String> command = new ArrayList<>();
        command.add(runner);
        command.add("-NoProfile");
        command.add("-File");
        command.add(script.toString());
        command.addAll(args);
        return List.copyOf(command);
    }

    /**
     * 以「解释器 + 脚本 + 参数」的形式组装命令。
     */
    private static List<String> prefixed(String runner, Path script, List<String> args) {
        List<String> command = new ArrayList<>();
        command.add(runner);
        command.add(script.toString());
        command.addAll(args);
        return command;
    }

    /**
     * 找同名兄弟文件（npm 会同时生成 {@code .cmd} / {@code .ps1} / 无扩展名 sh）。
     *
     * @param script 脚本路径
     * @param suffix 目标后缀（空串表示无扩展名）
     * @return 兄弟文件；不存在时为空
     */
    private static Optional<Path> sibling(Path script, String suffix) {
        Path parent = script.getParent();
        if (parent == null) {
            return Optional.empty();
        }
        String name = script.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        Path candidate = parent.resolve(base + suffix);
        return Files.isRegularFile(candidate) ? Optional.of(candidate) : Optional.empty();
    }

    /**
     * 判断路径是否为批处理脚本。
     */
    private static boolean isBatch(Path path) {
        String lower = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return WINDOWS_SCRIPT_EXTENSIONS.stream().anyMatch(lower::endsWith);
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

    /**
     * 解释器类型；由可执行文件名推断，决定参数模板。
     */
    enum RunnerKind {

        /** PowerShell（pwsh / powershell）。 */
        POWERSHELL,

        /** Windows 命令提示符。 */
        CMD,

        /** POSIX shell（bash / zsh / sh …）。 */
        POSIX,

        /** 无法识别的自定义可执行文件，按「解释器 + 脚本」形式调用。 */
        GENERIC;

        /**
         * 按可执行文件名推断类型。
         *
         * @param runner 解释器路径或命令名
         * @return 推断出的类型
         */
        static RunnerKind of(String runner) {
            String name = Path.of(runner).getFileName().toString().toLowerCase(Locale.ROOT);
            // 顺序要紧：powershell 里含 "sh"，必须先判 PowerShell。
            if (name.contains("pwsh") || name.contains("powershell")) {
                return POWERSHELL;
            }
            if (name.contains("cmd")) {
                return CMD;
            }
            if (name.equals("sh") || name.startsWith("sh.") || name.startsWith("sh-")
                    || name.startsWith("bash") || name.startsWith("zsh") || name.startsWith("dash")
                    || name.startsWith("ksh") || name.startsWith("fish")) {
                return POSIX;
            }
            return GENERIC;
        }
    }
}
