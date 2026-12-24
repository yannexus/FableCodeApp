package com.fablecode.ui.components;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * 在外部运行脚本文件：Windows 用新控制台窗口启动，其余平台交给系统默认程序。
 *
 * <p>只负责发起进程，不等待结果、不捕获输出；脚本标准输出留在它自己的窗口里。</p>
 */
public final class ScriptRunner {

    /** 工具类禁止实例化。 */
    private ScriptRunner() {
    }

    /**
     * 外部运行脚本。
     *
     * @param script 脚本文件绝对路径
     * @return true 表示已发起运行；文件不存在或启动失败时返回 false
     */
    public static boolean run(Path script) {
        if (script == null) {
            AppLog.warn(LogChannel.PROCESS, "script_run_invalid reason=null_path");
            return false;
        }
        Path absolute;
        try {
            absolute = script.toAbsolutePath().normalize();
        } catch (RuntimeException invalid) {
            AppLog.warn(LogChannel.PROCESS, "script_run_invalid reason=path_error script={0} error={1}",
                    script, invalid.getClass().getSimpleName());
            return false;
        }
        if (!Files.isRegularFile(absolute)) {
            AppLog.warn(LogChannel.PROCESS, "script_run_invalid reason=not_regular_file path={0}", absolute);
            return false;
        }
        List<String> command = commandFor(absolute, System.getProperty("os.name", ""));
        if (command != null) {
            try {
                ProcessBuilder builder = new ProcessBuilder(command);
                Path parent = absolute.getParent();
                if (parent != null && Files.isDirectory(parent)) {
                    builder.directory(parent.toFile());
                }
                builder.start();
                AppLog.info(LogChannel.PROCESS, "script_run_started path={0} mode=process",
                        absolute);
                return true;
            } catch (IOException | RuntimeException failure) {
                // 启动外部解释器失败时退回系统默认打开方式，至少不是点了没反应。
                AppLog.warn(LogChannel.PROCESS,
                        "script_run_launch_failed path={0} mode=process error={1}:{2} fallback=default_open",
                        absolute, failure.getClass().getSimpleName(), failure.getMessage());
            }
        } else {
            AppLog.debug(LogChannel.PROCESS, "script_run_fallback path={0} mode=default_open reason=no_direct_interpreter",
                    absolute);
        }
        boolean opened = FileActions.open(absolute);
        if (!opened) {
            AppLog.warn(LogChannel.PROCESS, "script_run_failed path={0} mode=default_open",
                    absolute);
        }
        return opened;
    }

    /**
     * 组装在抽屉内置控制台里运行脚本的单条命令。
     *
     * <p>按脚本后缀选择解释器：PowerShell 脚本用调用运算符 {@code &} 在当前会话执行；
     * 批处理 / 类 Unix shell / cmdlet 风格脚本走对应解释器；路径按目标 Shell 规则转义。</p>
     *
     * @param script 脚本文件绝对路径
     * @param osName 平台名（{@code System.getProperty("os.name")}）
     * @return 可直接交给控制台 Shell 的命令；无法识别时返回 {@code null}
     */
    public static String internalCommand(Path script, String osName) {
        if (script == null) {
            return null;
        }
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        String fileName = script.getFileName() == null ? "" : script.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String ext = dot <= 0 || dot == fileName.length() - 1
            ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        String path = script.toString();
        if (os.contains("win")) {
            String ps = quotePowerShell(path);
            String sh = quoteShell(path);
            return switch (ext) {
                case "ps1", "psm1", "psd1", "bat", "cmd" -> "& " + ps;
                case "vbs", "vbe" -> "cscript //nologo " + ps;
                case "sh", "bash", "zsh", "fish", "ksh", "csh", "tcsh" -> "bash " + sh;
                case "awk" -> "awk -f " + sh;
                case "tcl" -> "tclsh " + sh;
                case "expect" -> "expect " + sh;
                default -> null;
            };
        }
        String sh = quoteShell(path);
        return switch (ext) {
            case "ps1", "psm1", "psd1" -> "pwsh -NoProfile -File " + sh;
            case "sh" -> "sh " + sh;
            case "bash" -> "bash " + sh;
            case "zsh" -> "zsh " + sh;
            case "fish" -> "fish " + sh;
            case "ksh" -> "ksh " + sh;
            case "csh" -> "csh " + sh;
            case "tcsh" -> "tcsh " + sh;
            case "awk" -> "awk -f " + sh;
            case "tcl" -> "tclsh " + sh;
            case "expect" -> "expect " + sh;
            case "bat", "cmd", "vbs", "vbe" -> null;
            default -> null;
        };
    }

    /** PowerShell 单引号字面量：内部单引号写两遍。 */
    private static String quotePowerShell(String value) {
        return "'" + value.replace("'", "''") + "'";
    }

    /** POSIX Shell 单引号字面量：内部单引号写成 '\''。 */
    private static String quoteShell(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    /**
     * 按平台与后缀组装启动命令（包内可见，便于测试）。
     *
     * @param script 脚本绝对路径
     * @param osName 平台名（{@code System.getProperty("os.name")}）
     * @return 命令数组；无法直接识别时返回 {@code null}（由调用方退回系统默认程序）
     */
    static List<String> commandFor(Path script, String osName) {
        if (script == null) {
            return null;
        }
        String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
        String fileName = script.getFileName() == null ? "" : script.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String ext = dot <= 0 || dot == fileName.length() - 1
            ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
        String path = script.toString();
        if (os.contains("win")) {
            return switch (ext) {
                case "bat", "cmd" -> List.of("cmd.exe", "/c", "start", "", "cmd.exe", "/k", "call", path);
                case "ps1", "psm1", "psd1" -> List.of("cmd.exe", "/c", "start", "",
                    "powershell.exe", "-NoExit", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", path);
                case "vbs", "vbe" -> List.of("cmd.exe", "/c", "start", "", "wscript.exe", path);
                case "sh", "bash", "zsh", "fish", "ksh", "csh", "tcsh" ->
                    List.of("cmd.exe", "/c", "start", "", "bash", path);
                default -> null;
            };
        }
        if (os.contains("mac")) {
            if (ext.equals("sh") || ext.equals("bash") || ext.equals("zsh") || ext.equals("fish")) {
                return List.of("open", "-a", "Terminal", path);
            }
            return null;
        }
        // Linux / 其它类 Unix：优先常见终端模拟器；不存在时退回默认程序。
        if (ext.equals("sh") || ext.equals("bash") || ext.equals("zsh") || ext.equals("fish")) {
            return List.of("x-terminal-emulator", "-e", "bash", path);
        }
        return null;
    }
}