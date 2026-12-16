package com.fablecode.terminal.ui;

import com.fablecode.settings.AppSettings;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * 交互式终端默认 Shell 解析：按 Console 设置（auto / pwsh / powershell）与平台给出启动命令。
 */
public final class TerminalShell {

  private TerminalShell() {
  }

  /**
   * 解析交互式终端启动命令。
   *
   * @param settings 控制台设置（可为 null，按默认 auto）
   * @param osName   平台名（{@code System.getProperty("os.name")}）
   * @return 可直接交给 {@code PtySpec} 的命令行（程序 + 参数）
   */
  public static List<String> command(AppSettings.Console settings, String osName) {
    String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
    if (os.contains("win")) {
      String shell = settings == null ? AppSettings.Console.SHELL_AUTO : settings.shell();
      String exe = resolveWindowsPowerShell(shell);
      return List.of(exe, "-NoLogo");
    }
    String envShell = System.getenv("SHELL");
    if (envShell != null && !envShell.isBlank() && Files.isExecutable(Path.of(envShell))) {
      return List.of(envShell);
    }
    if (Files.isExecutable(Path.of("/bin/bash"))) {
      return List.of("/bin/bash");
    }
    return List.of("/bin/sh");
  }

  private static String resolveWindowsPowerShell(String shellSetting) {
    String shell = shellSetting == null ? "" : shellSetting.trim().toLowerCase(Locale.ROOT);
    if (AppSettings.Console.SHELL_PWSH.equals(shell)) {
      String found = findPwsh();
      return found == null ? "pwsh.exe" : found;
    }
    if (AppSettings.Console.SHELL_WINDOWS_POWERSHELL.equals(shell)) {
      String found = findWindowsPowerShell();
      return found == null ? "powershell.exe" : found;
    }
    String pwsh = findPwsh();
    if (pwsh != null) {
      return pwsh;
    }
    String powershell = findWindowsPowerShell();
    return powershell == null ? "powershell.exe" : powershell;
  }

  private static String findPwsh() {
    String onPath = findOnPath("pwsh");
    if (onPath != null) {
      return onPath;
    }
    String[] candidates = {
        "C:\\Program Files\\PowerShell\\7\\pwsh.exe",
        "C:\\Program Files\\PowerShell\\7-preview\\pwsh.exe"
    };
    for (String candidate : candidates) {
      if (Files.isRegularFile(Path.of(candidate))) {
        return candidate;
      }
    }
    return null;
  }

  private static String findWindowsPowerShell() {
    String systemRoot = System.getenv("SystemRoot");
    String root = (systemRoot == null || systemRoot.isBlank()) ? "C:\\Windows" : systemRoot;
    String candidate = root + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
    if (Files.isRegularFile(Path.of(candidate))) {
      return candidate;
    }
    return findOnPath("powershell.exe");
  }

  private static String findOnPath(String name) {
    String pathEnv = System.getenv("PATH");
    if (pathEnv == null || pathEnv.isBlank()) {
      return null;
    }
    for (String entry : pathEnv.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
      if (entry == null || entry.isBlank()) {
        continue;
      }
      try {
        Path dir = Path.of(entry.trim());
        for (String candidate : List.of(name, name + ".exe")) {
          Path file = dir.resolve(candidate);
          if (Files.isRegularFile(file)) {
            return file.toAbsolutePath().toString();
          }
        }
      } catch (RuntimeException ignored) {
        // 忽略非法 PATH 项
      }
    }
    return null;
  }
}