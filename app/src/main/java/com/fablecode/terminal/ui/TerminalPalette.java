package com.fablecode.terminal.ui;

import com.fablecode.terminal.vt.TerminalColor;
import javafx.scene.paint.Color;

/**
 * 终端调色板：把 {@link TerminalColor} 解析为 JavaFX 颜色。
 *
 * <p>默认深色主题（近黑底 + 16 色 ANSI + xterm 256 色），后续可在 P4 按应用主题 / 设置切换。</p>
 */
public final class TerminalPalette {

  private static final TerminalPalette DARK = new TerminalPalette(
      Color.web("#0f1117"),
      Color.web("#d8dee9"),
      Color.web("#7aa2f7"),
      Color.web("#7aa2f7", 0.35),
      new Color[]{
          Color.web("#1b1f2a"), // 0 black
          Color.web("#f7768e"), // 1 red
          Color.web("#9ece6a"), // 2 green
          Color.web("#e0af68"), // 3 yellow
          Color.web("#7aa2f7"), // 4 blue
          Color.web("#bb9af7"), // 5 magenta
          Color.web("#7dcfff"), // 6 cyan
          Color.web("#c0caf5"), // 7 white
          Color.web("#4b526d"), // 8 bright black
          Color.web("#ff7a93"), // 9 bright red
          Color.web("#b9f27c"), // 10 bright green
          Color.web("#ffc777"), // 11 bright yellow
          Color.web("#8fb1ff"), // 12 bright blue
          Color.web("#c9a8ff"), // 13 bright magenta
          Color.web("#99e6ff"), // 14 bright cyan
          Color.web("#ffffff")  // 15 bright white
      });

  private final Color background;
  private final Color foreground;
  private final Color cursor;
  private final Color selection;
  private final Color[] indexed = new Color[256];

  private TerminalPalette(Color background, Color foreground, Color cursor, Color selection,
                          Color[] ansi16) {
    this.background = background;
    this.foreground = foreground;
    this.cursor = cursor;
    this.selection = selection;
    System.arraycopy(ansi16, 0, indexed, 0, Math.min(16, ansi16.length));
    int[] levels = {0, 95, 135, 175, 215, 255};
    for (int i = 16; i < 232; i++) {
      int value = i - 16;
      int r = levels[(value / 36) % 6];
      int g = levels[(value / 6) % 6];
      int b = levels[value % 6];
      indexed[i] = Color.rgb(r, g, b);
    }
    for (int i = 232; i < 256; i++) {
      int gray = 8 + (i - 232) * 10;
      indexed[i] = Color.rgb(gray, gray, gray);
    }
  }

  /** 默认深色终端调色板。 */
  public static TerminalPalette dark() {
    return DARK;
  }

  public Color background() {
    return background;
  }

  public Color foreground() {
    return foreground;
  }

  public Color cursor() {
    return cursor;
  }

  public Color selection() {
    return selection;
  }

  /** 256 索引色（0..255）。 */
  public Color indexed(int index) {
    return indexed[Math.max(0, Math.min(255, index))];
  }

  /** 解析前景色；默认色使用 {@link #foreground()}。 */
  public Color foreground(TerminalColor color) {
    if (color == null) {
      return foreground;
    }
    return switch (color.type()) {
      case DEFAULT -> foreground;
      case INDEXED -> indexed(color.index());
      case RGB -> Color.rgb(color.red(), color.green(), color.blue());
    };
  }

  /** 解析背景色；默认色使用 {@link #background()}。 */
  public Color background(TerminalColor color) {
    if (color == null) {
      return background;
    }
    return switch (color.type()) {
      case DEFAULT -> background;
      case INDEXED -> indexed(color.index());
      case RGB -> Color.rgb(color.red(), color.green(), color.blue());
    };
  }
}