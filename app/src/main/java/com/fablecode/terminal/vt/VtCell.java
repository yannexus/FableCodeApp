package com.fablecode.terminal.vt;

/**
 * 终端屏幕上的一个单元格。
 *
 * @param text       单元格文本（一个字符或字素簇，如 "A"、"中"、"e\u0301"；续格为空串）
 * @param attributes 文本属性
 * @param width      列宽：0 表示宽字符的续格，1 普通，2 宽字符（CJK / emoji）
 */
public record VtCell(String text, TerminalAttributes attributes, int width) {

  public static final VtCell EMPTY = new VtCell(" ", TerminalAttributes.DEFAULT, 1);

  public VtCell {
    text = text == null ? " " : text;
    attributes = attributes == null ? TerminalAttributes.DEFAULT : attributes;
    if (width != 0 && width != 1 && width != 2) {
      throw new IllegalArgumentException("单元格宽度只能是 0 / 1 / 2：" + width);
    }
  }

  /** 默认属性的空格。 */
  public static VtCell blank() {
    return EMPTY;
  }

  /** 带属性的空格（擦除时保留背景色）。 */
  public static VtCell blank(TerminalAttributes attributes) {
    if (attributes == null || attributes.equals(TerminalAttributes.DEFAULT)) {
      return EMPTY;
    }
    return new VtCell(" ", attributes, 1);
  }

  /** 宽字符的续格。 */
  public static VtCell continuation(TerminalAttributes attributes) {
    return new VtCell("", attributes, 0);
  }

  public boolean isContinuation() {
    return width == 0;
  }

  public boolean isBlank() {
    return width == 1 && " ".equals(text);
  }
}