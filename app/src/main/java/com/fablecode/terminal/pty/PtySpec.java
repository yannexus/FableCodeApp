package com.fablecode.terminal.pty;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 启动一个伪终端会话所需的参数。
 *
 * @param command         命令行（程序 + 参数）
 * @param workingDirectory 工作目录
 * @param environment     追加 / 覆盖的环境变量（不改动父进程环境）
 * @param size            初始终端尺寸
 */
public record PtySpec(List<String> command, Path workingDirectory,
                      Map<String, String> environment, PtySize size) {

  public PtySpec {
    if (command == null || command.isEmpty()) {
      throw new IllegalArgumentException("PTY 命令行不能为空");
    }
    command = List.copyOf(command);
    environment = environment == null ? Map.of() : Map.copyOf(environment);
    size = size == null ? PtySize.DEFAULT : size;
  }

  /**
   * 构造带终端默认环境变量的参数。
   *
   * @param command          命令行
   * @param workingDirectory 工作目录，可为 null
   * @param size             初始尺寸，可为 null
   * @return PTY 启动参数
   */
  public static PtySpec of(List<String> command, Path workingDirectory, PtySize size) {
    Map<String, String> env = new LinkedHashMap<>();
    env.put("TERM", "xterm-256color");
    env.put("COLORTERM", "truecolor");
    return new PtySpec(command, workingDirectory, env, size);
  }
}