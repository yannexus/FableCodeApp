package com.fablecode.ui.shell;

import com.fablecode.settings.AppSettings;
import com.fablecode.terminal.ui.TerminalSessionView;
import java.nio.file.Path;
import java.util.List;

/**
 * {@link TerminalConsoleView} 的 PTY 会话启动器：默认实现解析 Shell 并启动原生 PTY；
 * 测试可注入假实现，或在启动失败时抛出异常触发旧控制台回退。
 */
@FunctionalInterface
interface TerminalSessionStarter {

  /**
   * 启动终端会话。
   *
   * @param command          解析后的 Shell 启动命令
   * @param workingDirectory 启动目录
   * @param settings         当前控制台偏好
   * @return 已启动的终端会话
   */
  TerminalSessionView start(List<String> command, Path workingDirectory,
                            AppSettings.Console settings);
}