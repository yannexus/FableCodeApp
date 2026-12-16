package com.fablecode.terminal.vt;

/**
 * 单元格文本属性（SGR 状态）。
 */
public record TerminalAttributes(
    TerminalColor foreground,
    TerminalColor background,
    boolean bold,
    boolean dim,
    boolean italic,
    boolean underline,
    boolean blink,
    boolean inverse,
    boolean hidden,
    boolean strikethrough) {

  public static final TerminalAttributes DEFAULT = new TerminalAttributes(
      TerminalColor.defaultColor(), TerminalColor.defaultColor(),
      false, false, false, false, false, false, false, false);

  public TerminalAttributes {
    if (foreground == null) {
      foreground = TerminalColor.defaultColor();
    }
    if (background == null) {
      background = TerminalColor.defaultColor();
    }
  }

  public TerminalAttributes withForeground(TerminalColor color) {
    return new TerminalAttributes(color, background, bold, dim, italic, underline, blink, inverse, hidden, strikethrough);
  }

  public TerminalAttributes withBackground(TerminalColor color) {
    return new TerminalAttributes(foreground, color, bold, dim, italic, underline, blink, inverse, hidden, strikethrough);
  }

  public TerminalAttributes withBold(boolean value) {
    return new TerminalAttributes(foreground, background, value, dim, italic, underline, blink, inverse, hidden, strikethrough);
  }

  public TerminalAttributes withDim(boolean value) {
    return new TerminalAttributes(foreground, background, bold, value, italic, underline, blink, inverse, hidden, strikethrough);
  }

  public TerminalAttributes withItalic(boolean value) {
    return new TerminalAttributes(foreground, background, bold, dim, value, underline, blink, inverse, hidden, strikethrough);
  }

  public TerminalAttributes withUnderline(boolean value) {
    return new TerminalAttributes(foreground, background, bold, dim, italic, value, blink, inverse, hidden, strikethrough);
  }

  public TerminalAttributes withBlink(boolean value) {
    return new TerminalAttributes(foreground, background, bold, dim, italic, underline, value, inverse, hidden, strikethrough);
  }

  public TerminalAttributes withInverse(boolean value) {
    return new TerminalAttributes(foreground, background, bold, dim, italic, underline, blink, value, hidden, strikethrough);
  }

  public TerminalAttributes withHidden(boolean value) {
    return new TerminalAttributes(foreground, background, bold, dim, italic, underline, blink, inverse, value, strikethrough);
  }

  public TerminalAttributes withStrikethrough(boolean value) {
    return new TerminalAttributes(foreground, background, bold, dim, italic, underline, blink, inverse, hidden, value);
  }

  /** 仅保留背景色、其余属性归零，用于擦除空白格（BCE）。 */
  public TerminalAttributes eraseDefaults() {
    return DEFAULT.withBackground(background);
  }
}