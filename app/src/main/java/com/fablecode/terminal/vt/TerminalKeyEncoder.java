package com.fablecode.terminal.vt;

import java.nio.charset.StandardCharsets;

/**
 * 将键盘 / 粘贴输入编码为终端字节序列。
 *
 * <p>支持普通键盘、应用光标键模式（DECCKM / ?1）、修饰键、功能键以及 bracketed paste（?2004）。</p>
 */
public final class TerminalKeyEncoder {

  /** 终端特殊按键。 */
  public enum Key {
    ENTER,
    BACKSPACE,
    TAB,
    ESCAPE,
    SPACE,
    UP,
    DOWN,
    LEFT,
    RIGHT,
    HOME,
    END,
    PAGE_UP,
    PAGE_DOWN,
    INSERT,
    DELETE,
    F1,
    F2,
    F3,
    F4,
    F5,
    F6,
    F7,
    F8,
    F9,
    F10,
    F11,
    F12
  }

  private TerminalKeyEncoder() {
  }

  /**
   * 编码特殊按键。
   *
   * @param key                   按键
   * @param ctrl                  Ctrl 是否按下
   * @param alt                   Alt 是否按下
   * @param shift                 Shift 是否按下
   * @param applicationCursorKeys 终端当前是否处于应用光标键模式（?1 / DECCKM）
   * @return 发送给 PTY 的字节
   */
  public static byte[] encodeKey(Key key, boolean ctrl, boolean alt, boolean shift,
                                 boolean applicationCursorKeys) {
    if (key == null) {
      return new byte[0];
    }
    int mod = 1 + (shift ? 1 : 0) + (alt ? 2 : 0) + (ctrl ? 4 : 0);
    boolean hasModifier = mod > 1;
    String sequence;
    switch (key) {
      case ENTER -> sequence = "\r";
      case BACKSPACE -> sequence = ctrl ? "\u0008" : "\u007f";
      case TAB -> {
        if (shift) {
          sequence = "\u001b[Z";
        } else {
          sequence = "\t";
        }
      }
      case ESCAPE -> sequence = "\u001b";
      case SPACE -> sequence = " ";
      case UP -> sequence = cursorKey('A', mod, hasModifier, applicationCursorKeys);
      case DOWN -> sequence = cursorKey('B', mod, hasModifier, applicationCursorKeys);
      case RIGHT -> sequence = cursorKey('C', mod, hasModifier, applicationCursorKeys);
      case LEFT -> sequence = cursorKey('D', mod, hasModifier, applicationCursorKeys);
      case HOME -> sequence = homeEndKey('H', mod, hasModifier, applicationCursorKeys);
      case END -> sequence = homeEndKey('F', mod, hasModifier, applicationCursorKeys);
      case INSERT -> sequence = tildeKey(2, mod, hasModifier);
      case DELETE -> sequence = tildeKey(3, mod, hasModifier);
      case PAGE_UP -> sequence = tildeKey(5, mod, hasModifier);
      case PAGE_DOWN -> sequence = tildeKey(6, mod, hasModifier);
      case F1 -> sequence = functionKey(1, 'P', mod, hasModifier);
      case F2 -> sequence = functionKey(2, 'Q', mod, hasModifier);
      case F3 -> sequence = functionKey(3, 'R', mod, hasModifier);
      case F4 -> sequence = functionKey(4, 'S', mod, hasModifier);
      case F5 -> sequence = tildeKey(15, mod, hasModifier);
      case F6 -> sequence = tildeKey(17, mod, hasModifier);
      case F7 -> sequence = tildeKey(18, mod, hasModifier);
      case F8 -> sequence = tildeKey(19, mod, hasModifier);
      case F9 -> sequence = tildeKey(20, mod, hasModifier);
      case F10 -> sequence = tildeKey(21, mod, hasModifier);
      case F11 -> sequence = tildeKey(23, mod, hasModifier);
      case F12 -> sequence = tildeKey(24, mod, hasModifier);
      default -> sequence = "";
    }
    if (alt && needsAltPrefix(key)) {
      sequence = "\u001b" + sequence;
    }
    return sequence.getBytes(StandardCharsets.UTF_8);
  }

  private static boolean needsAltPrefix(Key key) {
    return switch (key) {
      case ENTER, BACKSPACE, TAB, ESCAPE, SPACE -> true;
      default -> false;
    };
  }

  private static String cursorKey(char letter, int mod, boolean hasModifier, boolean applicationCursorKeys) {
    if (hasModifier) {
      return "\u001b[1;" + mod + letter;
    }
    return applicationCursorKeys ? "\u001bO" + letter : "\u001b[" + letter;
  }

  private static String homeEndKey(char letter, int mod, boolean hasModifier, boolean applicationCursorKeys) {
    if (hasModifier) {
      return "\u001b[1;" + mod + letter;
    }
    return applicationCursorKeys ? "\u001bO" + letter : "\u001b[" + letter;
  }

  private static String tildeKey(int number, int mod, boolean hasModifier) {
    if (hasModifier) {
      return "\u001b[" + number + ";" + mod + "~";
    }
    return "\u001b[" + number + "~";
  }

  private static String functionKey(int number, char ss3Letter, int mod, boolean hasModifier) {
    if (hasModifier) {
      return "\u001b[1;" + mod + ss3Letter;
    }
    return number <= 4 ? "\u001bO" + ss3Letter : "";
  }

  /**
   * 编码字符输入（可带 Ctrl / Alt 修饰）。
   */
  public static byte[] encodeChar(char ch, boolean ctrl, boolean alt) {
    int code = ch;
    if (ctrl) {
      if (ch >= 'a' && ch <= 'z') {
        code = ch - 'a' + 1;
      } else if (ch >= 'A' && ch <= 'Z') {
        code = ch - 'A' + 1;
      } else if (ch == '@' || ch == ' ' || ch == '2') {
        code = 0;
      } else if (ch >= '3' && ch <= '7') {
        // ^3..^7 在传统终端里对应 ESC FS GS RS US 的近似映射不统一，这里保留常见值
        switch (ch) {
          case '3' -> code = 0x1b;
          case '4' -> code = 0x1c;
          case '5' -> code = 0x1d;
          case '6' -> code = 0x1e;
          case '7' -> code = 0x1f;
          default -> code = ch;
        }
      } else if (ch >= '[' && ch <= '_') {
        code = ch - '[' + 0x1b;
      } else if (ch == '?') {
        code = 0x7f;
      } else if (ch == '/') {
        code = 0x1f;
      }
    }
    String text = new String(Character.toChars(code));
    if (alt) {
      return ("\u001b" + text).getBytes(StandardCharsets.UTF_8);
    }
    return text.getBytes(StandardCharsets.UTF_8);
  }

  /** 编码普通文本（如输入法上屏的整段文字）。 */
  public static byte[] encodeText(String text) {
    if (text == null || text.isEmpty()) {
      return new byte[0];
    }
    return text.getBytes(StandardCharsets.UTF_8);
  }

  /**
   * 编码粘贴内容。
   *
   * @param text     粘贴文本
   * @param bracketed 终端当前是否启用 bracketed paste（?2004）
   */
  public static byte[] encodePaste(String text, boolean bracketed) {
    if (text == null || text.isEmpty()) {
      return new byte[0];
    }
    String normalized = normalizeNewlines(text, bracketed ? "\n" : "\r");
    if (bracketed) {
      return ("\u001b[200~" + normalized + "\u001b[201~").getBytes(StandardCharsets.UTF_8);
    }
    return normalized.getBytes(StandardCharsets.UTF_8);
  }

  private static String normalizeNewlines(String text, String replacement) {
    return text.replace("\r\n", "\n").replace('\r', '\n').replace("\n", replacement);
  }

  /**
   * 编码鼠标事件（供全屏 TUI 启用鼠标追踪时使用）。
   *
   * @param button  0 左键 / 1 中键 / 2 右键 / 3 无按键（移动）/ 64 滚轮上 / 65 滚轮下
   * @param col     1 起始列
   * @param row     1 起始行
   * @param press   true 按下 / 移动；false 释放
   * @param motion  是否为移动事件
   * @param sgr     终端是否启用 SGR 鼠标格式（?1006）
   * @param shift   Shift 是否按下
   * @param alt     Alt 是否按下
   * @param ctrl    Ctrl 是否按下
   * @return 发送给 PTY 的字节
   */
  public static byte[] encodeMouse(int button, int col, int row, boolean press, boolean motion,
                                   boolean sgr, boolean shift, boolean alt, boolean ctrl) {
    int cb = button;
    if (motion) {
      cb += 32;
    }
    if (shift) {
      cb += 4;
    }
    if (alt) {
      cb += 8;
    }
    if (ctrl) {
      cb += 16;
    }
    int safeCol = Math.max(1, col);
    int safeRow = Math.max(1, row);
    if (sgr) {
      String seq = "\u001b[<" + cb + ";" + safeCol + ";" + safeRow + (press ? "M" : "m");
      return seq.getBytes(StandardCharsets.UTF_8);
    }
    // 传统 X10 编码：坐标与按钮都偏移 32，坐标上限 223
    int x = Math.min(223, safeCol) + 32;
    int y = Math.min(223, safeRow) + 32;
    int legacyButton = cb;
    if (!press && !motion) {
      legacyButton = 3 + (shift ? 4 : 0) + (alt ? 8 : 0) + (ctrl ? 16 : 0);
    }
    byte[] bytes = new byte[]{
        (byte) 0x1b, (byte) '[', (byte) 'M',
        (byte) (32 + legacyButton), (byte) x, (byte) y
    };
    return bytes;
  }
}