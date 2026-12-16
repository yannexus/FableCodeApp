package com.fablecode.terminal.vt;

/**
 * 终端字符显示宽度（wcwidth 的简化纯 Java 实现）。
 */
public final class TerminalWidth {

  private TerminalWidth() {
  }

  /**
   * 计算一个 Unicode 码点的终端列宽。
   *
   * @param codePoint Unicode 码点
   * @return 0（控制 / 组合字符）、1（普通）或 2（CJK / emoji 宽字符）
   */
  public static int of(int codePoint) {
    if (codePoint < 0x20 || (codePoint >= 0x7f && codePoint < 0xa0)) {
      return 0;
    }
    if (codePoint == 0x200b || codePoint == 0x200c || codePoint == 0x200d || codePoint == 0xfeff
        || (codePoint >= 0x0300 && codePoint <= 0x036f)
        || (codePoint >= 0x0483 && codePoint <= 0x0489)
        || (codePoint >= 0x0591 && codePoint <= 0x05bd)
        || (codePoint >= 0x0610 && codePoint <= 0x061a)
        || (codePoint >= 0x064b && codePoint <= 0x065f)
        || (codePoint >= 0x1ab0 && codePoint <= 0x1aff)
        || (codePoint >= 0x1dc0 && codePoint <= 0x1dff)
        || (codePoint >= 0x20d0 && codePoint <= 0x20ff)
        || (codePoint >= 0xfe00 && codePoint <= 0xfe0f)
        || (codePoint >= 0xfe20 && codePoint <= 0xfe2f)
        || (codePoint >= 0xe0100 && codePoint <= 0xe01ef)) {
      return 0;
    }
    if (isWide(codePoint)) {
      return 2;
    }
    return 1;
  }

  private static boolean isWide(int cp) {
    return (cp >= 0x1100 && cp <= 0x115f)
        || (cp >= 0x2329 && cp <= 0x232a)
        || (cp >= 0x2e80 && cp <= 0x303e)
        || (cp >= 0x3041 && cp <= 0x33ff)
        || (cp >= 0x3400 && cp <= 0x4dbf)
        || (cp >= 0x4e00 && cp <= 0x9fff)
        || (cp >= 0xa000 && cp <= 0xa4cf)
        || (cp >= 0xa960 && cp <= 0xa97f)
        || (cp >= 0xac00 && cp <= 0xd7a3)
        || (cp >= 0xf900 && cp <= 0xfaff)
        || (cp >= 0xfe10 && cp <= 0xfe19)
        || (cp >= 0xfe30 && cp <= 0xfe6f)
        || (cp >= 0xff00 && cp <= 0xff60)
        || (cp >= 0xffe0 && cp <= 0xffe6)
        || (cp >= 0x1f300 && cp <= 0x1faff)
        || (cp >= 0x20000 && cp <= 0x3fffd);
  }
}