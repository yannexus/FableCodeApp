package com.fablecode.terminal.vt;

/**
 * 终端颜色（P1 终端内核）。
 *
 * <p>保留 SGR 语义：默认色、256 索引色、24 位真彩；具体调色板 / 主题由视图层解析。</p>
 */
public record TerminalColor(Type type, int index, int red, int green, int blue) {

  /** 颜色类别。 */
  public enum Type {
    /** 终端默认前景 / 背景色。 */
    DEFAULT,
    /** 0..255 索引色（0..15 为基础 / 高亮色，16..231 为 6x6x6 立方，232..255 为灰阶）。 */
    INDEXED,
    /** 24 位真彩。 */
    RGB
  }

  public static final TerminalColor DEFAULT_COLOR = new TerminalColor(Type.DEFAULT, 0, 0, 0, 0);

  public TerminalColor {
    if (type == null) {
      throw new IllegalArgumentException("颜色类型不能为空");
    }
    switch (type) {
      case DEFAULT -> {
        index = 0;
        red = 0;
        green = 0;
        blue = 0;
      }
      case INDEXED -> {
        if (index < 0 || index > 255) {
          throw new IllegalArgumentException("索引色必须在 0..255：" + index);
        }
        red = 0;
        green = 0;
        blue = 0;
      }
      case RGB -> {
        if (red < 0 || red > 255 || green < 0 || green > 255 || blue < 0 || blue > 255) {
          throw new IllegalArgumentException("RGB 分量必须在 0..255");
        }
        index = 0;
      }
    }
  }

  /** 默认色。 */
  public static TerminalColor defaultColor() {
    return DEFAULT_COLOR;
  }

  /** 索引色（0..255）。 */
  public static TerminalColor indexed(int index) {
    return new TerminalColor(Type.INDEXED, Math.max(0, Math.min(255, index)), 0, 0, 0);
  }

  /** 24 位真彩。 */
  public static TerminalColor rgb(int red, int green, int blue) {
    return new TerminalColor(Type.RGB, 0, clamp(red), clamp(green), clamp(blue));
  }

  public boolean isDefault() {
    return type == Type.DEFAULT;
  }

  private static int clamp(int value) {
    return Math.max(0, Math.min(255, value));
  }
}