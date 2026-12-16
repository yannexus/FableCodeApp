package com.fablecode.terminal.pty;

import java.io.IOException;

/**
 * 平台无关的伪终端会话。
 *
 * <p>读写与进程生命周期由调用方驱动：输出读取是阻塞调用，应放在独立线程；
 * {@link #close()} 必须可重复调用，并释放伪终端、进程与原生内存。</p>
 */
public interface PtySession extends AutoCloseable {

  /**
   * 向终端输入写入字节（键盘输入 / 文本粘贴）。
   *
   * @param data 待写入字节
   * @throws IOException 写入失败或会话已关闭
   */
  void write(byte[] data) throws IOException;

  /**
   * 阻塞读取一段终端输出。
   *
   * @return 本次读到的字节；终端关闭 / 读到 EOF 时返回 null
   * @throws IOException 读取失败
   */
  byte[] read() throws IOException;

  /**
   * 调整伪终端窗口尺寸。
   *
   * @param cols 列数
   * @param rows 行数
   * @throws IOException 调整失败
   */
  void resize(int cols, int rows) throws IOException;

  /**
   * 子进程是否仍在运行。
   *
   * @return true 表示仍在运行
   */
  boolean isAlive();

  /**
   * 子进程退出码。
   *
   * @return 已退出时返回退出码；仍在运行或无法获取时返回 -1
   */
  int exitCode();

  /**
   * 强制结束子进程及其进程树（不关闭会话句柄，调用方仍需 {@link #close()}）。
   */
  void terminate();

  @Override
  void close();
}