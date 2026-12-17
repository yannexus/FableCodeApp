package com.fablecode.terminal.vt;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 纯 Java VT 终端内核测试（P1）。
 */
class VtTerminalTest {

  private static final String ESC = "\u001b";

  private static String trimmed(VtTerminal terminal, int row) {
    return terminal.rowText(row).stripTrailing();
  }

  @Test
  void printsTextWrapsAndFeedsScrollback() {
    VtTerminal terminal = new VtTerminal(10, 3);
    terminal.feedText("hello\r\nworld\r\nabc\r\n123\r\n");

    assertEquals("abc", trimmed(terminal, 0));
    assertEquals("123", trimmed(terminal, 1));
    assertEquals("", trimmed(terminal, 2));
    assertEquals(2, terminal.scrollbackSize());
    assertEquals(List.of("hello     ", "world     "), terminal.scrollbackLines());
    assertEquals(2, terminal.cursorRow());
    assertEquals(0, terminal.cursorCol());
    assertEquals(10, terminal.rowText(0).length());
  }

  @Test
  void pendingWrapAndAutoWrapMode() {
    VtTerminal terminal = new VtTerminal(4, 2);
    terminal.feedText("abcd");
    assertEquals(3, terminal.cursorCol());
    terminal.feedText("e");
    assertEquals("abcd", trimmed(terminal, 0));
    assertEquals("e", trimmed(terminal, 1));

    VtTerminal noWrap = new VtTerminal(4, 2);
    noWrap.feedText(ESC + "[?7l");
    assertFalse(noWrap.autoWrap());
    noWrap.feedText("abcdef");
    assertEquals("abcf", trimmed(noWrap, 0));
    assertEquals("", trimmed(noWrap, 1));
    assertEquals(0, noWrap.cursorRow());
  }

  @Test
  void cursorMovementClampAndErase() {
    VtTerminal terminal = new VtTerminal(10, 5);
    terminal.feedText("0123456789");
    assertEquals(0, terminal.cursorRow());
    assertEquals(9, terminal.cursorCol());

    terminal.feedText(ESC + "[2;3H" + "X");
    assertEquals(1, terminal.cursorRow());
    assertEquals(3, terminal.cursorCol());
    assertEquals("X", terminal.cell(1, 2).text());

    terminal.feedText(ESC + "[K");
    assertEquals("  X", trimmed(terminal, 1));

    terminal.feedText(ESC + "[1K");
    assertEquals("", trimmed(terminal, 1));
    assertEquals("0123456789", trimmed(terminal, 0));

    terminal.feedText(ESC + "[99;99H");
    assertEquals(4, terminal.cursorRow());
    assertEquals(9, terminal.cursorCol());
    terminal.feedText(ESC + "[A");
    assertEquals(3, terminal.cursorRow());
    terminal.feedText(ESC + "[5D");
    assertEquals(4, terminal.cursorCol());
    terminal.feedText(ESC + "[G");
    assertEquals(0, terminal.cursorCol());
  }

  @Test
  void scrollRegionKeepsOutsideRowsAndScrollbackUntouched() {
    VtTerminal terminal = new VtTerminal(5, 5);
    terminal.feedText("r0" + ESC + "[2;1Hr1" + ESC + "[3;1Hr2" + ESC + "[4;1Hr3" + ESC + "[5;1Hr4");
    terminal.feedText(ESC + "[2;4r");
    assertEquals(1, terminal.scrollTop());
    assertEquals(3, terminal.scrollBottom());
    terminal.feedText(ESC + "[4;1HB\r\nC\r\nD\r\nE");

    assertEquals("r0", trimmed(terminal, 0));
    assertEquals("C", trimmed(terminal, 1));
    assertEquals("D", trimmed(terminal, 2));
    assertEquals("E", trimmed(terminal, 3));
    assertEquals("r4", trimmed(terminal, 4));
    assertEquals(0, terminal.scrollbackSize());
  }

  @Test
  void sgrColorsAndAttributes() {
    VtTerminal terminal = new VtTerminal(20, 2);
    terminal.feedText(ESC + "[1;3;4;31;44mA"
        + ESC + "[38;5;200;48;2;10;20;30mB"
        + ESC + "[38:2::1:2:3mC"
        + ESC + "[38;2;4;5;6mD"
        + ESC + "[0mE"
        + ESC + "[92;104mF");

    TerminalAttributes a = terminal.cell(0, 0).attributes();
    assertTrue(a.bold());
    assertTrue(a.italic());
    assertTrue(a.underline());
    assertEquals(TerminalColor.indexed(1), a.foreground());
    assertEquals(TerminalColor.indexed(4), a.background());

    TerminalAttributes b = terminal.cell(0, 1).attributes();
    assertEquals(TerminalColor.indexed(200), b.foreground());
    assertEquals(TerminalColor.rgb(10, 20, 30), b.background());
    assertTrue(b.bold());

    TerminalAttributes c = terminal.cell(0, 2).attributes();
    assertEquals(TerminalColor.rgb(1, 2, 3), c.foreground());

    TerminalAttributes d = terminal.cell(0, 3).attributes();
    assertEquals(TerminalColor.rgb(4, 5, 6), d.foreground());

    TerminalAttributes e = terminal.cell(0, 4).attributes();
    assertEquals(TerminalAttributes.DEFAULT, e);
    assertFalse(e.bold());
    assertFalse(e.underline());

    TerminalAttributes f = terminal.cell(0, 5).attributes();
    assertEquals(TerminalColor.indexed(10), f.foreground());
    assertEquals(TerminalColor.indexed(12), f.background());
  }

  @Test
  void privateCsiFinalMDoesNotMutateSgrAttributes() {
    VtTerminal terminal = new VtTerminal(10, 2);
    // opencode 进入 TUI 时会发送 CSI > 4 ; 1 m（xterm modifyOtherKeys）。
    // 若误按 SGR 解析，会把后续清屏空格染成全屏下划线 / 加粗。
    terminal.feedText(ESC + "[>4;1m     ");
    TerminalAttributes blank = terminal.cell(0, 0).attributes();
    assertFalse(blank.underline());
    assertFalse(blank.bold());
    assertEquals(TerminalAttributes.DEFAULT, blank);

    terminal.feedText(ESC + "[1;4mX");
    TerminalAttributes styled = terminal.cell(0, 5).attributes();
    assertTrue(styled.bold());
    assertTrue(styled.underline());
  }

  @Test
  void alternateScreenSavesAndRestoresMainScreen() {
    VtTerminal terminal = new VtTerminal(10, 5);
    terminal.feedText("MAIN" + ESC + "[2;5H");
    terminal.feedText(ESC + "[?1049h");
    assertTrue(terminal.alternateScreen());
    assertEquals("", trimmed(terminal, 0));
    terminal.feedText("ALT");
    assertEquals("ALT", trimmed(terminal, 1).strip());

    terminal.feedText(ESC + "[?1049l");
    assertFalse(terminal.alternateScreen());
    assertEquals("MAIN", trimmed(terminal, 0));
    assertEquals(1, terminal.cursorRow());
    assertEquals(4, terminal.cursorCol());
  }

  @Test
  void terminalModesAndReset() {
    VtTerminal terminal = new VtTerminal(10, 3);
    terminal.feedText(ESC + "[?1h" + ESC + "[?25l" + ESC + "[?2004h"
        + ESC + "[?1000h" + ESC + "[?1006h" + ESC + "[?2026h");
    assertTrue(terminal.applicationCursorKeys());
    assertFalse(terminal.cursorVisible());
    assertTrue(terminal.bracketedPaste());
    assertEquals(1000, terminal.mouseTrackingMode());
    assertTrue(terminal.mouseSgr());
    assertTrue(terminal.synchronizedOutput());

    terminal.feedText(ESC + "[?1000l");
    assertEquals(0, terminal.mouseTrackingMode());
    terminal.feedText(ESC + "[?1002h");
    assertEquals(1002, terminal.mouseTrackingMode());
    terminal.feedText(ESC + "[?1002l");

    terminal.feedText(ESC + "[?2026l" + ESC + "[2 q");
    assertEquals(2, terminal.cursorStyle());

    terminal.reset();
    assertTrue(terminal.cursorVisible());
    assertTrue(terminal.autoWrap());
    assertFalse(terminal.applicationCursorKeys());
    assertFalse(terminal.bracketedPaste());
    assertEquals(0, terminal.mouseTrackingMode());
    assertEquals(0, terminal.cursorRow());
    assertEquals(0, terminal.cursorCol());
    assertEquals("", trimmed(terminal, 0));
  }

  @Test
  void wideCharsCombiningAndWrap() {
    VtTerminal terminal = new VtTerminal(6, 2);
    terminal.feedText("中A");
    VtCell han = terminal.cell(0, 0);
    assertEquals("中", han.text());
    assertEquals(2, han.width());
    assertTrue(terminal.cell(0, 1).isContinuation());
    assertEquals("A", terminal.cell(0, 2).text());
    assertTrue(terminal.rowText(0).startsWith("中A"));

    terminal.feedText("\r\ne\u0301");
    assertEquals("e\u0301", terminal.cell(1, 0).text());

    VtTerminal narrow = new VtTerminal(3, 2);
    narrow.feedText("ab中");
    assertEquals("ab ", narrow.rowText(0));
    assertEquals("中 ", narrow.rowText(1));
    assertEquals(1, narrow.cursorRow());
  }

  @Test
  void utf8SplitAcrossReadsAndInvalidBytes() {
    VtTerminal terminal = new VtTerminal(8, 2);
    byte[] bytes = "中".getBytes(StandardCharsets.UTF_8);
    terminal.feed(new byte[]{bytes[0]});
    terminal.feed(new byte[]{bytes[1], bytes[2]});
    assertEquals("中", terminal.cell(0, 0).text());
    assertTrue(terminal.cell(0, 1).isContinuation());

    terminal.feed(new byte[]{(byte) 0xff});
    assertEquals("\ufffd", terminal.cell(0, 2).text());
  }

  @Test
  void oscTitleAndDsrResponses() {
    VtTerminal terminal = new VtTerminal(10, 5);
    StringBuilder responses = new StringBuilder();
    terminal.setResponseHandler(responses::append);

    terminal.feedText(ESC + "]0;My Title\u0007");
    assertEquals("My Title", terminal.title());
    terminal.feedText(ESC + "]2;Title2" + ESC + "\\");
    assertEquals("Title2", terminal.title());

    terminal.feedText(ESC + "[3;4H" + ESC + "[6n");
    assertEquals(ESC + "[3;4R", responses.toString());

    responses.setLength(0);
    terminal.feedText(ESC + "[c");
    assertTrue(responses.toString().startsWith(ESC + "[?"));
    responses.setLength(0);
    terminal.feedText(ESC + "[>c");
    assertEquals(ESC + "[>0;0;0c", responses.toString());
  }

  @Test
  void insertDeleteRepeatAndOriginMode() {
    VtTerminal terminal = new VtTerminal(8, 3);
    terminal.feedText("abcdef" + ESC + "[1;3H" + ESC + "[2@");
    assertEquals("ab  cdef", trimmed(terminal, 0));
    terminal.feedText(ESC + "[2P");
    assertEquals("abcdef", trimmed(terminal, 0));
    terminal.feedText(ESC + "[1;1H" + ESC + "[2X");
    assertEquals("  cdef", trimmed(terminal, 0));

    VtTerminal rep = new VtTerminal(8, 2);
    rep.feedText("x" + ESC + "[3b");
    assertEquals("xxxx", trimmed(rep, 0));

    VtTerminal insert = new VtTerminal(8, 2);
    insert.feedText("abc" + ESC + "[1;2H" + ESC + "[4hZ");
    assertEquals("aZbc", trimmed(insert, 0));

    VtTerminal origin = new VtTerminal(8, 5);
    origin.feedText(ESC + "[2;4r" + ESC + "[?6h" + ESC + "[1;1H");
    assertEquals(1, origin.cursorRow());
    origin.feedText(ESC + "[99;1H");
    assertEquals(3, origin.cursorRow());
    origin.feedText(ESC + "[?6l");
    assertEquals(0, origin.cursorRow());
  }

  @Test
  void insertDeleteLinesAndResize() {
    VtTerminal terminal = new VtTerminal(6, 4);
    terminal.feedText("r0" + ESC + "[2;1Hr1" + ESC + "[3;1Hr2" + ESC + "[4;1Hr3");
    terminal.feedText(ESC + "[2;1H" + ESC + "[L");
    assertEquals("r0", trimmed(terminal, 0));
    assertEquals("", trimmed(terminal, 1));
    assertEquals("r1", trimmed(terminal, 2));
    assertEquals("r2", trimmed(terminal, 3));
    terminal.feedText(ESC + "[2;1H" + ESC + "[M");
    assertEquals("r1", trimmed(terminal, 1));
    assertEquals("r2", trimmed(terminal, 2));
    assertEquals("", trimmed(terminal, 3));

    VtTerminal scroll = new VtTerminal(6, 2);
    scroll.feedText("a\r\nb\r\nc\r\n");
    assertEquals(2, scroll.scrollbackSize());
    scroll.resize(4, 3);
    assertEquals(4, scroll.cols());
    assertEquals(3, scroll.rows());
    assertEquals("c   ", scroll.rowText(0));
    assertEquals(2, scroll.scrollbackSize());

    scroll.resize(2, 1);
    assertEquals(2, scroll.cols());
    assertEquals(1, scroll.rows());
    assertEquals("c", trimmed(scroll, 0));
  }

  @Test
  void decalnAndSoftReset() {
    VtTerminal terminal = new VtTerminal(4, 2);
    terminal.feedText(ESC + "#8");
    assertEquals("EEEE", terminal.rowText(0));
    assertEquals("EEEE", terminal.rowText(1));
    assertEquals(0, terminal.cursorRow());

    terminal.feedText(ESC + "[1;31m" + ESC + "[?25l" + ESC + "[?6h" + ESC + "[!p");
    assertTrue(terminal.cursorVisible());
    assertFalse(terminal.originMode());
    assertEquals(TerminalAttributes.DEFAULT, terminal.attributes());
  }
}