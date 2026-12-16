package com.fablecode.terminal.vt;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 键盘 / 粘贴编码测试（P1）。
 */
class TerminalKeyEncoderTest {

  private static String str(byte[] bytes) {
    return new String(bytes, StandardCharsets.UTF_8);
  }

  @Test
  void cursorKeysRespectApplicationModeAndModifiers() {
    assertEquals("\u001b[A", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.UP, false, false, false, false)));
    assertEquals("\u001bOA", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.UP, false, false, false, true)));
    assertEquals("\u001b[1;2B", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.DOWN, false, false, true, false)));
    assertEquals("\u001b[1;5C", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.RIGHT, true, false, false, true)));
    assertEquals("\u001b[1;3D", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.LEFT, false, true, false, false)));
    assertEquals("\u001b[H", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.HOME, false, false, false, false)));
    assertEquals("\u001bOF", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.END, false, false, false, true)));
  }

  @Test
  void editAndFunctionKeys() {
    assertEquals("\r", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.ENTER, false, false, false, false)));
    assertEquals("\u007f", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.BACKSPACE, false, false, false, false)));
    assertEquals("\t", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.TAB, false, false, false, false)));
    assertEquals("\u001b[Z", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.TAB, false, false, true, false)));
    assertEquals("\u001b[5~", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.PAGE_UP, false, false, false, false)));
    assertEquals("\u001b[6;5~", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.PAGE_DOWN, true, false, false, false)));
    assertEquals("\u001bOP", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.F1, false, false, false, false)));
    assertEquals("\u001b[15~", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.F5, false, false, false, false)));
    assertEquals("\u001b[24~", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.F12, false, false, false, false)));
    assertEquals("\u001b[1;2R", str(TerminalKeyEncoder.encodeKey(
        TerminalKeyEncoder.Key.F3, false, false, true, false)));
  }

  @Test
  void controlCharactersAndAlt() {
    assertArrayEquals(new byte[]{0x03}, TerminalKeyEncoder.encodeChar('c', true, false));
    assertArrayEquals(new byte[]{0x03}, TerminalKeyEncoder.encodeChar('C', true, false));
    assertArrayEquals(new byte[]{0x1b, 0x03}, TerminalKeyEncoder.encodeChar('c', true, true));
    assertArrayEquals(new byte[]{0x00}, TerminalKeyEncoder.encodeChar(' ', true, false));
    assertArrayEquals(new byte[]{0x1b}, TerminalKeyEncoder.encodeChar('[', true, false));
    assertArrayEquals(new byte[]{0x7f}, TerminalKeyEncoder.encodeChar('?', true, false));
    assertArrayEquals(new byte[]{'a'}, TerminalKeyEncoder.encodeChar('a', false, false));
    assertArrayEquals(new byte[]{0x1b, 'a'}, TerminalKeyEncoder.encodeChar('a', false, true));
  }

  @Test
  void pasteAndTextEncoding() {
    assertEquals("\u001b[200~hello\nworld\u001b[201~",
        str(TerminalKeyEncoder.encodePaste("hello\r\nworld", true)));
    assertEquals("hello\rworld", str(TerminalKeyEncoder.encodePaste("hello\r\nworld", false)));
    assertEquals("中文", str(TerminalKeyEncoder.encodeText("中文")));
  }

  @Test
  void mouseEncodingSupportsSgrAndLegacyX10() {
    assertEquals("\u001b[<0;5;3M",
        str(TerminalKeyEncoder.encodeMouse(0, 5, 3, true, false, true, false, false, false)));
    assertEquals("\u001b[<0;5;3m",
        str(TerminalKeyEncoder.encodeMouse(0, 5, 3, false, false, true, false, false, false)));
    assertEquals("\u001b[<35;2;4M",
        str(TerminalKeyEncoder.encodeMouse(3, 2, 4, true, true, true, false, false, false)));
    assertEquals("\u001b[<64;1;1M",
        str(TerminalKeyEncoder.encodeMouse(64, 1, 1, true, false, true, false, false, false)));
    assertEquals("\u001b[<68;1;1M",
        str(TerminalKeyEncoder.encodeMouse(64, 1, 1, true, false, true, true, false, false)));

    byte[] legacy = TerminalKeyEncoder.encodeMouse(0, 5, 3, true, false, false, false, false, false);
    assertEquals(6, legacy.length);
    assertEquals(0x1b, legacy[0]);
    assertEquals('[', legacy[1]);
    assertEquals('M', legacy[2]);
    assertEquals(32 + 0, legacy[3]);
    assertEquals(32 + 5, legacy[4]);
    assertEquals(32 + 3, legacy[5]);
    byte[] release = TerminalKeyEncoder.encodeMouse(0, 5, 3, false, false, false, false, false, false);
    assertEquals(32 + 3, release[3]);
  }
}