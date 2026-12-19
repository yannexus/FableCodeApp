package com.fablecode.ui.shell;

import com.fablecode.settings.AppSettings;
import javafx.scene.Node;

/**
 * 抽屉 Console 会话的统一接口：兼容旧行模式控制台 {@link WorkbenchConsoleView} 与
 * PTY 全屏终端 {@link TerminalConsoleView}。
 */
interface ConsoleSession {

  /** 构建并返回会话节点。 */
  Node build();

  /** 已构建的根节点；未构建时为 null。 */
  Node node();

  /** 应用控制台偏好（字体 / 字号 / Shell）。 */
  void applySettings(AppSettings.Console next);

  /** 刷新工作区提示 / 懒启动终端。 */
  void refreshWorkspace();

  /** 聚焦当前会话输入。 */
  void focusInput();

  /** 在会话内运行一条已组装好的 Shell 命令。 */
  void runExternalCommand(String command);

  /** 当前是否有活跃进程。 */
  boolean isRunning();

  /** 是否可直接复用当前会话执行外部 Run 命令（空闲 / 位于提示符时复用，避免每次新开页签）。 */
  default boolean canReuseForExternalCommand() {
    return false;
  }

  /** 强制终止当前命令 / 进程。 */
  void stopCommand();

  /** 应用退出 / 页签关闭：结束进程并释放资源。 */
  void close();

  /** 是否由 PTY 全屏终端承载（旧控制台或终端启动失败回退时为 false）。 */
  default boolean terminalBacked() {
    return false;
  }
}