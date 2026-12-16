package com.fablecode.terminal.pty;

/**
 * 伪终端字符网格尺寸（列 × 行）。
 *
 * @param cols 列数
 * @param rows 行数
 */
public record PtySize(int cols, int rows) {

  /** 默认尺寸。 */
  public static final PtySize DEFAULT = new PtySize(100, 30);

  public PtySize {
    if (cols <= 0 || rows <= 0) {
      throw new IllegalArgumentException("PTY 尺寸必须为正数：" + cols + "x" + rows);
    }
    if (cols > Short.MAX_VALUE || rows > Short.MAX_VALUE) {
      throw new IllegalArgumentException("PTY 尺寸超出 COORD 范围：" + cols + "x" + rows);
    }
  }
}