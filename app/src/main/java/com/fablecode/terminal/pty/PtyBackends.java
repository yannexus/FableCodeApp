package com.fablecode.terminal.pty;

import java.io.IOException;
import java.util.Locale;

/**
 * 按当前平台选择伪终端实现。
 */
public final class PtyBackends {

  private static final boolean WINDOWS =
      System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

  private PtyBackends() {
  }

  /**
   * 当前平台是否已有可用的原生 PTY 实现。
   *
   * @return true 表示可打开 PTY 会话
   */
  public static boolean isSupported() {
    if (WINDOWS) {
      return WindowsConPty.isSupported();
    }
    return UnixPty.isSupported();
  }

  /**
   * 打开一个伪终端会话。
   *
   * @param spec 启动参数
   * @return PTY 会话
   * @throws IOException 启动失败或平台不支持
   */
  public static PtySession open(PtySpec spec) throws IOException {
    if (WINDOWS) {
      return WindowsConPty.open(spec);
    }
    return UnixPty.open(spec);
  }
}