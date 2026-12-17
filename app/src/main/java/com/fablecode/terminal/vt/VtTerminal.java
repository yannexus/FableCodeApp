package com.fablecode.terminal.vt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * 纯 Java VT 终端内核（P1）。
 *
 * <p>解析 UTF-8 字节流中的 VT100 / xterm 控制序列，维护主屏 / 备用屏、光标、
 * 滚动区域、滚回历史、SGR 颜色与属性，以及终端模式（光标键模式、bracketed paste、
 * 鼠标追踪、同步输出等）。不依赖 JavaFX 或原生代码，供后续终端视图与 ConsoleDeck 使用。</p>
 *
 * <p>所有公开方法均加锁，读线程可调用 {@link #feed(byte[])}，UI 线程可读取快照。</p>
 */
public final class VtTerminal {

  public static final int DEFAULT_MAX_SCROLLBACK = 2000;

  private static final int MAX_CSI_LENGTH = 512;
  private static final int MAX_OSC_LENGTH = 4096;

  private final int maxScrollback;
  private final VtScreenBuffer main;
  private final VtScreenBuffer alt;
  private VtScreenBuffer active;

  private int cols;
  private int rows;
  private boolean alternate;
  private int cursorRow;
  private int cursorCol;
  private boolean pendingWrap;
  private TerminalAttributes attributes = TerminalAttributes.DEFAULT;
  private int scrollTop;
  private int scrollBottom;
  private boolean autoWrap = true;
  private boolean originMode;
  private boolean insertMode;
  private boolean newLineMode;
  private boolean cursorVisible = true;
  private boolean applicationCursorKeys;
  private boolean applicationKeypad;
  private boolean bracketedPaste;
  private int mouseTrackingMode;
  private boolean mouseSgr;
  private boolean synchronizedOutput;
  private int cursorStyle;
  private boolean[] tabStops;

  private int savedRow;
  private int savedCol;
  private TerminalAttributes savedAttributes = TerminalAttributes.DEFAULT;
  private boolean savedOrigin;
  private boolean savedAutoWrap = true;
  private boolean savedPendingWrap;

  private String title = "";
  private long bellCount;
  private int lastPrintedCodePoint = ' ';

  private Consumer<String> responseHandler;

  private enum ParserState {
    GROUND,
    ESCAPE,
    ESCAPE_INTERMEDIATE,
    CSI,
    OSC,
    OSC_ESCAPE,
    STRING_IGNORE,
    STRING_IGNORE_ESCAPE
  }

  private ParserState state = ParserState.GROUND;
  private final StringBuilder csiParams = new StringBuilder();
  private final StringBuilder csiIntermediates = new StringBuilder();
  private final StringBuilder oscBuffer = new StringBuilder();
  private char escapeIntermediate;

  private final int[] utf8Bytes = new int[4];
  private int utf8Length;
  private int utf8Expected;

  public VtTerminal(int cols, int rows) {
    this(cols, rows, DEFAULT_MAX_SCROLLBACK);
  }

  public VtTerminal(int cols, int rows, int maxScrollback) {
    if (cols <= 0 || rows <= 0) {
      throw new IllegalArgumentException("终端尺寸必须大于 0：" + cols + "x" + rows);
    }
    this.cols = cols;
    this.rows = rows;
    this.maxScrollback = Math.max(0, maxScrollback);
    this.main = new VtScreenBuffer(cols, rows, this.maxScrollback, true);
    this.alt = new VtScreenBuffer(cols, rows, 0, false);
    this.active = main;
    this.scrollTop = 0;
    this.scrollBottom = rows - 1;
    resetTabStops();
  }

  // ---------------------------------------------------------------------------
  // 输入：字节流 / 字符流
  // ---------------------------------------------------------------------------

  /** 送入一段终端输出字节（UTF-8 流式解码，允许一个多字节字符跨两次 read）。 */
  public synchronized void feed(byte[] data) {
    if (data == null) {
      return;
    }
    for (byte b : data) {
      decodeUtf8Byte(b & 0xff);
    }
  }

  /** 直接送入已解码文本（测试 / 内部使用）。 */
  public synchronized void feedText(CharSequence text) {
    if (text == null) {
      return;
    }
    int i = 0;
    int length = text.length();
    while (i < length) {
      int cp = Character.codePointAt(text, i);
      processCodePoint(cp);
      i += Character.charCount(cp);
    }
  }

  private void decodeUtf8Byte(int b) {
    if (utf8Length == 0) {
      if (b < 0x80) {
        processCodePoint(b);
        return;
      }
      if (b >= 0xc2 && b <= 0xdf) {
        utf8Bytes[0] = b;
        utf8Length = 1;
        utf8Expected = 2;
        return;
      }
      if (b >= 0xe0 && b <= 0xef) {
        utf8Bytes[0] = b;
        utf8Length = 1;
        utf8Expected = 3;
        return;
      }
      if (b >= 0xf0 && b <= 0xf4) {
        utf8Bytes[0] = b;
        utf8Length = 1;
        utf8Expected = 4;
        return;
      }
      processCodePoint(0xfffd);
      return;
    }
    if ((b & 0xc0) != 0x80) {
      // 多字节序列被非法字节打断：输出替换字符，再重新处理当前字节
      utf8Length = 0;
      utf8Expected = 0;
      processCodePoint(0xfffd);
      decodeUtf8Byte(b);
      return;
    }
    utf8Bytes[utf8Length++] = b;
    if (utf8Length == utf8Expected) {
      int cp = decodeUtf8CodePoint();
      utf8Length = 0;
      utf8Expected = 0;
      processCodePoint(cp);
    }
  }

  private int decodeUtf8CodePoint() {
    int cp;
    switch (utf8Expected) {
      case 2 -> {
        cp = ((utf8Bytes[0] & 0x1f) << 6) | (utf8Bytes[1] & 0x3f);
        return cp >= 0x80 ? cp : 0xfffd;
      }
      case 3 -> {
        cp = ((utf8Bytes[0] & 0x0f) << 12)
            | ((utf8Bytes[1] & 0x3f) << 6)
            | (utf8Bytes[2] & 0x3f);
        if (cp < 0x800 || (cp >= 0xd800 && cp <= 0xdfff)) {
          return 0xfffd;
        }
        return cp;
      }
      case 4 -> {
        cp = ((utf8Bytes[0] & 0x07) << 18)
            | ((utf8Bytes[1] & 0x3f) << 12)
            | ((utf8Bytes[2] & 0x3f) << 6)
            | (utf8Bytes[3] & 0x3f);
        return (cp >= 0x10000 && cp <= 0x10ffff) ? cp : 0xfffd;
      }
      default -> {
        return 0xfffd;
      }
    }
  }

  private void processCodePoint(int cp) {
    // C1 控制字符（部分程序会以 UTF-8 形式发出）
    if (state == ParserState.GROUND && cp >= 0x80 && cp <= 0x9f) {
      switch (cp) {
        case 0x9b -> {
          enterCsi();
          return;
        }
        case 0x9d -> {
          enterOsc();
          return;
        }
        case 0x90, 0x98, 0x9e, 0x9f -> {
          state = ParserState.STRING_IGNORE;
          return;
        }
        case 0x9c -> {
          state = ParserState.GROUND;
          return;
        }
        default -> {
          return;
        }
      }
    }
    switch (state) {
      case GROUND -> {
        if (cp == 0x1b) {
          state = ParserState.ESCAPE;
        } else if (cp < 0x20 || cp == 0x7f || (cp >= 0x80 && cp <= 0x9f)) {
          executeControl(cp);
        } else {
          print(cp);
        }
      }
      case ESCAPE -> handleEscape(cp);
      case ESCAPE_INTERMEDIATE -> {
        state = ParserState.GROUND;
        handleEscapeIntermediate(escapeIntermediate, cp);
      }
      case CSI -> handleCsiChar(cp);
      case OSC -> handleOscChar(cp);
      case OSC_ESCAPE -> {
        if (cp == '\\') {
          finishOsc();
          state = ParserState.GROUND;
        } else {
          if (oscBuffer.length() < MAX_OSC_LENGTH) {
            oscBuffer.append('\u001b');
            oscBuffer.appendCodePoint(cp);
          }
          state = ParserState.OSC;
        }
      }
      case STRING_IGNORE -> {
        if (cp == 0x1b) {
          state = ParserState.STRING_IGNORE_ESCAPE;
        } else if (cp == 0x9c || cp == 0x07) {
          state = ParserState.GROUND;
        }
      }
      case STRING_IGNORE_ESCAPE -> {
        if (cp == '\\') {
          state = ParserState.GROUND;
        } else if (cp != 0x1b) {
          state = ParserState.STRING_IGNORE;
        }
      }
      default -> {
        state = ParserState.GROUND;
      }
    }
  }

  private void handleEscape(int cp) {
    state = ParserState.GROUND;
    switch (cp) {
      case 0x1b -> {
        state = ParserState.ESCAPE;
        return;
      }
      case '[' -> {
        enterCsi();
        return;
      }
      case ']' -> {
        enterOsc();
        return;
      }
      case 'P', '^', '_', 'X' -> {
        state = ParserState.STRING_IGNORE;
        return;
      }
      case '(', ')', '*', '+', '#', ' ' -> {
        escapeIntermediate = (char) cp;
        state = ParserState.ESCAPE_INTERMEDIATE;
        return;
      }
      case '7' -> saveCursor();
      case '8' -> restoreCursor();
      case 'D' -> {
        index();
        pendingWrap = false;
      }
      case 'E' -> {
        cursorCol = 0;
        index();
        pendingWrap = false;
      }
      case 'M' -> {
        reverseIndex();
        pendingWrap = false;
      }
      case 'c' -> reset();
      case '=' -> applicationKeypad = true;
      case '>' -> applicationKeypad = false;
      case 'H' -> setTabStop(cursorCol);
      case 'Z' -> respond("\u001b[?1;2c");
      default -> {
      }
    }
  }

  private void handleEscapeIntermediate(char intermediate, int cp) {
    if (intermediate == '#' && cp == '8') {
      decaln();
    }
    // 其余为字符集选择 / 行属性等，忽略
  }

  private void enterCsi() {
    csiParams.setLength(0);
    csiIntermediates.setLength(0);
    state = ParserState.CSI;
  }

  private void enterOsc() {
    oscBuffer.setLength(0);
    state = ParserState.OSC;
  }

  private void handleCsiChar(int cp) {
    if (cp == 0x1b) {
      state = ParserState.ESCAPE;
      return;
    }
    if (cp == 0x18 || cp == 0x1a) {
      state = ParserState.GROUND;
      return;
    }
    if (cp >= 0x40 && cp <= 0x7e) {
      state = ParserState.GROUND;
      dispatchCsi(cp);
      return;
    }
    if (cp >= 0x30 && cp <= 0x3f) {
      if (csiParams.length() < MAX_CSI_LENGTH) {
        csiParams.append((char) cp);
      }
      return;
    }
    if (cp >= 0x20 && cp <= 0x2f) {
      if (csiIntermediates.length() < 8) {
        csiIntermediates.append((char) cp);
      }
      return;
    }
    // CSI 中其它控制字符执行，其余忽略
    if (cp < 0x20) {
      executeControl(cp);
    }
  }

  private void handleOscChar(int cp) {
    if (cp == 0x07 || cp == 0x9c) {
      finishOsc();
      state = ParserState.GROUND;
    } else if (cp == 0x1b) {
      state = ParserState.OSC_ESCAPE;
    } else if (cp == 0x18 || cp == 0x1a) {
      state = ParserState.GROUND;
    } else if (oscBuffer.length() < MAX_OSC_LENGTH) {
      oscBuffer.appendCodePoint(cp);
    }
  }

  private void finishOsc() {
    String osc = oscBuffer.toString();
    oscBuffer.setLength(0);
    int semicolon = osc.indexOf(';');
    String command = semicolon >= 0 ? osc.substring(0, semicolon) : osc;
    String payload = semicolon >= 0 ? osc.substring(semicolon + 1) : "";
    if ("0".equals(command) || "2".equals(command)) {
      title = payload;
    }
    // 1 / 8（超链接） / 52（剪贴板）等暂不处理
  }

  private void executeControl(int cp) {
    switch (cp) {
      case 0x07 -> bellCount++;
      case 0x08 -> {
        if (cursorCol > 0) {
          cursorCol--;
        }
        pendingWrap = false;
      }
      case 0x09 -> tabForward(1);
      case 0x0a, 0x0b, 0x0c -> {
        index();
        if (newLineMode) {
          cursorCol = 0;
        }
        pendingWrap = false;
      }
      case 0x0d -> {
        cursorCol = 0;
        pendingWrap = false;
      }
      default -> {
        // NUL / SO / SI 等忽略
      }
    }
  }

  // ---------------------------------------------------------------------------
  // 打印与换行
  // ---------------------------------------------------------------------------

  private void print(int cp) {
    if (cp < 0x20 || cp == 0x7f) {
      executeControl(cp);
      return;
    }
    int width = TerminalWidth.of(cp);
    if (width == 0) {
      appendCombining(cp);
      return;
    }
    if (pendingWrap) {
      if (autoWrap) {
        cursorCol = 0;
        index();
      }
      pendingWrap = false;
    }
    if (width == 2 && cursorCol == cols - 1) {
      if (autoWrap) {
        cursorCol = 0;
        index();
      } else {
        width = 1;
      }
    }
    if (insertMode) {
      insertCellsAt(cursorRow, cursorCol, width);
    }
    clearWideAt(cursorRow, cursorCol);
    if (width == 2 && cursorCol + 1 < cols) {
      clearWideAt(cursorRow, cursorCol + 1);
    }
    String text = new String(Character.toChars(cp));
    active.set(cursorRow, cursorCol, new VtCell(text, attributes, width));
    if (width == 2 && cursorCol + 1 < cols) {
      active.set(cursorRow, cursorCol + 1, VtCell.continuation(attributes));
    }
    lastPrintedCodePoint = cp;
    cursorCol += width;
    if (cursorCol >= cols) {
      cursorCol = cols - 1;
      if (autoWrap) {
        pendingWrap = true;
      } else {
        cursorCol = cols - 1;
      }
    }
  }

  private void appendCombining(int cp) {
    int baseCol = pendingWrap ? cols - 1 : cursorCol - 1;
    if (baseCol < 0) {
      return;
    }
    if (active.cell(cursorRow, baseCol).width() == 0 && baseCol > 0) {
      baseCol--;
    }
    VtCell base = active.cell(cursorRow, baseCol);
    if (base.width() == 0) {
      return;
    }
    String combined = base.text() + new String(Character.toChars(cp));
    active.set(cursorRow, baseCol, new VtCell(combined, base.attributes(), base.width()));
  }

  private void index() {
    if (cursorRow == scrollBottom) {
      active.scrollUp(scrollTop, scrollBottom, 1, eraseBlankAttrs());
    } else if (cursorRow < rows - 1) {
      cursorRow++;
    }
  }

  private void reverseIndex() {
    if (cursorRow == scrollTop) {
      active.scrollDown(scrollTop, scrollBottom, 1, eraseBlankAttrs());
    } else if (cursorRow > 0) {
      cursorRow--;
    }
  }

  private VtCell eraseBlank() {
    return VtCell.blank(eraseBlankAttrs());
  }

  private TerminalAttributes eraseBlankAttrs() {
    return attributes.eraseDefaults();
  }

  // ---------------------------------------------------------------------------
  // CSI 分发
  // ---------------------------------------------------------------------------

  private void dispatchCsi(int finalChar) {
    String raw = csiParams.toString();
    char prefix = 0;
    int start = 0;
    if (!raw.isEmpty()) {
      char first = raw.charAt(0);
      if (first == '?' || first == '>' || first == '!' || first == '<' || first == '=') {
        prefix = first;
        start = 1;
      }
    }
    String paramPart = raw.substring(start);
    List<String> tokens;
    if (paramPart.isEmpty()) {
      tokens = List.of("");
    } else {
      tokens = Arrays.asList(paramPart.split(";", -1));
    }
    String intermediates = csiIntermediates.toString();
    csiParams.setLength(0);
    csiIntermediates.setLength(0);

    switch (finalChar) {
      case 'A' -> {
        moveRelativeRow(-positive(tokens, 0, 1));
        pendingWrap = false;
      }
      case 'B', 'e' -> {
        moveRelativeRow(positive(tokens, 0, 1));
        pendingWrap = false;
      }
      case 'C', 'a' -> {
        cursorCol = Math.min(cols - 1, cursorCol + positive(tokens, 0, 1));
        pendingWrap = false;
      }
      case 'D' -> {
        cursorCol = Math.max(0, cursorCol - positive(tokens, 0, 1));
        pendingWrap = false;
      }
      case 'E' -> {
        moveRelativeRow(positive(tokens, 0, 1));
        cursorCol = 0;
        pendingWrap = false;
      }
      case 'F' -> {
        moveRelativeRow(-positive(tokens, 0, 1));
        cursorCol = 0;
        pendingWrap = false;
      }
      case 'G', '`' -> {
        cursorCol = clamp(positive(tokens, 0, 1) - 1, 0, cols - 1);
        pendingWrap = false;
      }
      case 'H', 'f' -> {
        cursorPosition(positive(tokens, 0, 1), positive(tokens, 1, 1));
      }
      case 'd' -> {
        cursorPosition(positive(tokens, 0, 1), cursorCol + 1);
      }
      case 'I' -> tabForward(positive(tokens, 0, 1));
      case 'Z' -> tabBackward(positive(tokens, 0, 1));
      case 'J' -> eraseDisplay(param(tokens, 0, 0));
      case 'K' -> eraseLine(param(tokens, 0, 0));
      case 'X' -> eraseChars(positive(tokens, 0, 1));
      case 'P' -> deleteChars(positive(tokens, 0, 1));
      case '@' -> insertChars(positive(tokens, 0, 1));
      case 'L' -> insertLines(positive(tokens, 0, 1));
      case 'M' -> deleteLines(positive(tokens, 0, 1));
      case 'S' -> active.scrollUp(scrollTop, scrollBottom, positive(tokens, 0, 1), eraseBlankAttrs());
      case 'T' -> active.scrollDown(scrollTop, scrollBottom, positive(tokens, 0, 1), eraseBlankAttrs());
      case 'm' -> {
        // 仅普通 CSI m 是 SGR。xterm 的 CSI > 4 ; 1 m（modifyOtherKeys）等私有序列
        // 参数里也常含 4 / 1，绝不能被误当成 SGR 4（下划线）和 SGR 1（加粗）。
        if (prefix == 0 && intermediates.isEmpty()) {
          applySgr(tokens);
        }
      }
      case 'r' -> setScrollRegion(tokens);
      case 's' -> {
        if (tokens.size() == 1 && tokens.get(0).isEmpty()) {
          saveCursor();
        }
      }
      case 'u' -> restoreCursor();
      case 'h' -> setModes(prefix == '?', true, tokens);
      case 'l' -> setModes(prefix == '?', false, tokens);
      case 'g' -> clearTabStops(param(tokens, 0, 0));
      case 'b' -> repeatLastChar(positive(tokens, 0, 1));
      case 'c' -> {
        if (prefix == '>') {
          respond("\u001b[>0;0;0c");
        } else if (prefix != '?') {
          respond("\u001b[?1;2c");
        }
      }
      case 'n' -> deviceStatusReport(prefix == '?', param(tokens, 0, 0));
      case 'q' -> {
        if (" ".equals(intermediates)) {
          cursorStyle = clamp(param(tokens, 0, 1), 0, 6);
        }
      }
      case 'p' -> {
        if ("!".equals(intermediates)) {
          softReset();
        }
      }
      default -> {
        // 未实现的序列忽略
      }
    }
  }

  private static int param(List<String> tokens, int index, int defaultValue) {
    if (index >= tokens.size()) {
      return defaultValue;
    }
    String token = tokens.get(index);
    int colon = token.indexOf(':');
    if (colon >= 0) {
      token = token.substring(0, colon);
    }
    if (token.isEmpty()) {
      return defaultValue;
    }
    try {
      int value = Integer.parseInt(token);
      return Math.max(0, value);
    } catch (NumberFormatException e) {
      return defaultValue;
    }
  }

  private static int positive(List<String> tokens, int index, int defaultValue) {
    int value = param(tokens, index, defaultValue);
    return value <= 0 ? defaultValue : value;
  }

  private static int parseIntSafe(String text, int defaultValue) {
    if (text == null || text.isEmpty() || ":".equals(text)) {
      return defaultValue;
    }
    int colon = text.indexOf(':');
    if (colon >= 0) {
      text = text.substring(0, colon);
    }
    if (text.isEmpty()) {
      return defaultValue;
    }
    try {
      return Math.max(0, Integer.parseInt(text));
    } catch (NumberFormatException e) {
      return defaultValue;
    }
  }

  private static int clamp(int value, int min, int max) {
    if (value < min) {
      return min;
    }
    return Math.min(value, max);
  }

  private void moveRelativeRow(int delta) {
    int top = 0;
    int bottom = rows - 1;
    if (cursorRow >= scrollTop && cursorRow <= scrollBottom) {
      top = scrollTop;
      bottom = scrollBottom;
    }
    cursorRow = clamp(cursorRow + delta, top, bottom);
  }

  private void cursorPosition(int rowOneBased, int colOneBased) {
    int row = rowOneBased - 1;
    int col = colOneBased - 1;
    if (originMode) {
      row = clamp(scrollTop + row, scrollTop, scrollBottom);
    } else {
      row = clamp(row, 0, rows - 1);
    }
    cursorRow = row;
    cursorCol = clamp(col, 0, cols - 1);
    pendingWrap = false;
  }

  private void homeCursor() {
    cursorRow = originMode ? scrollTop : 0;
    cursorCol = 0;
    pendingWrap = false;
  }

  private void setScrollRegion(List<String> tokens) {
    if (tokens.size() == 1 && tokens.get(0).isEmpty()) {
      scrollTop = 0;
      scrollBottom = rows - 1;
    } else {
      int top = clamp(positive(tokens, 0, 1) - 1, 0, rows - 1);
      int bottom = clamp(positive(tokens, 1, rows) - 1, 0, rows - 1);
      if (top < bottom) {
        scrollTop = top;
        scrollBottom = bottom;
      }
    }
    homeCursor();
  }

  private void insertLines(int count) {
    if (cursorRow < scrollTop || cursorRow > scrollBottom) {
      return;
    }
    int n = Math.min(count, scrollBottom - cursorRow + 1);
    active.scrollDown(cursorRow, scrollBottom, n, eraseBlankAttrs());
    cursorCol = 0;
    pendingWrap = false;
  }

  private void deleteLines(int count) {
    if (cursorRow < scrollTop || cursorRow > scrollBottom) {
      return;
    }
    int n = Math.min(count, scrollBottom - cursorRow + 1);
    active.scrollUp(cursorRow, scrollBottom, n, eraseBlankAttrs());
    cursorCol = 0;
    pendingWrap = false;
  }

  private void insertCellsAt(int row, int col, int count) {
    VtCell[] cells = active.lines[row];
    if (count <= 0 || col >= cols) {
      return;
    }
    int n = Math.min(count, cols - col);
    for (int c = cols - 1; c >= col + n; c--) {
      cells[c] = cells[c - n];
    }
    VtCell blank = eraseBlank();
    for (int c = col; c < col + n && c < cols; c++) {
      cells[c] = blank;
    }
    fixWideRow(cells);
  }

  private void insertChars(int count) {
    insertCellsAt(cursorRow, cursorCol, count);
  }

  private void deleteChars(int count) {
    VtCell[] cells = active.lines[cursorRow];
    int n = Math.min(count, cols - cursorCol);
    if (n <= 0) {
      return;
    }
    for (int c = cursorCol; c < cols - n; c++) {
      cells[c] = cells[c + n];
    }
    VtCell blank = eraseBlank();
    for (int c = cols - n; c < cols; c++) {
      cells[c] = blank;
    }
    fixWideRow(cells);
  }

  private void eraseChars(int count) {
    int end = Math.min(cols - 1, cursorCol + count - 1);
    eraseRange(cursorRow, cursorCol, end);
  }

  private void eraseDisplay(int mode) {
    VtCell blank = eraseBlank();
    switch (mode) {
      case 0 -> {
        eraseRange(cursorRow, cursorCol, cols - 1);
        for (int r = cursorRow + 1; r < rows; r++) {
          fillRow(r, 0, cols - 1, blank);
        }
      }
      case 1 -> {
        for (int r = 0; r < cursorRow; r++) {
          fillRow(r, 0, cols - 1, blank);
        }
        eraseRange(cursorRow, 0, cursorCol);
      }
      case 2, 3 -> {
        if (mode == 2) {
          active.clear(eraseBlankAttrs());
        } else {
          active.clearScrollback();
        }
      }
      default -> {
      }
    }
  }

  private void eraseLine(int mode) {
    switch (mode) {
      case 0 -> eraseRange(cursorRow, cursorCol, cols - 1);
      case 1 -> eraseRange(cursorRow, 0, cursorCol);
      case 2 -> eraseRange(cursorRow, 0, cols - 1);
      default -> {
      }
    }
  }

  private void eraseRange(int row, int fromCol, int toCol) {
    if (row < 0 || row >= rows) {
      return;
    }
    int from = clamp(fromCol, 0, cols - 1);
    int to = clamp(toCol, 0, cols - 1);
    if (from > to) {
      return;
    }
    fillRow(row, from, to, eraseBlank());
  }

  private void fillRow(int row, int fromCol, int toCol, VtCell blank) {
    VtCell[] cells = active.lines[row];
    for (int c = fromCol; c <= toCol && c < cols; c++) {
      cells[c] = blank;
    }
    fixWideRow(cells);
  }

  private void clearWideAt(int row, int col) {
    VtCell cell = active.cell(row, col);
    if (cell.width() == 0 && col > 0) {
      active.set(row, col - 1, eraseBlank());
      active.set(row, col, eraseBlank());
    } else if (cell.width() == 2) {
      active.set(row, col, eraseBlank());
      if (col + 1 < cols) {
        active.set(row, col + 1, eraseBlank());
      }
    }
  }

  /** 修正一行中被截断的宽字符（孤立续格 / 缺少续格的宽字符都清成空格）。 */
  private void fixWideRow(VtCell[] cells) {
    int c = 0;
    while (c < cols) {
      VtCell cell = cells[c];
      if (cell.width() == 0) {
        cells[c] = eraseBlank();
        c++;
      } else if (cell.width() == 2) {
        if (c + 1 < cols && cells[c + 1].width() == 0) {
          c += 2;
        } else {
          cells[c] = eraseBlank();
          c++;
        }
      } else {
        c++;
      }
    }
  }

  // ---------------------------------------------------------------------------
  // SGR
  // ---------------------------------------------------------------------------

  private void applySgr(List<String> tokens) {
    if (tokens.isEmpty()) {
      attributes = TerminalAttributes.DEFAULT;
      return;
    }
    for (int i = 0; i < tokens.size(); i++) {
      String token = tokens.get(i);
      if (token.isEmpty()) {
        attributes = TerminalAttributes.DEFAULT;
        continue;
      }
      if (token.indexOf(':') >= 0) {
        applyColonSgr(token);
        continue;
      }
      int code = parseIntSafe(token, 0);
      switch (code) {
        case 0 -> attributes = TerminalAttributes.DEFAULT;
        case 1 -> attributes = attributes.withBold(true);
        case 2 -> attributes = attributes.withDim(true);
        case 3 -> attributes = attributes.withItalic(true);
        case 4 -> attributes = attributes.withUnderline(true);
        case 5, 6 -> attributes = attributes.withBlink(true);
        case 7 -> attributes = attributes.withInverse(true);
        case 8 -> attributes = attributes.withHidden(true);
        case 9 -> attributes = attributes.withStrikethrough(true);
        case 21 -> attributes = attributes.withUnderline(true);
        case 22 -> attributes = attributes.withBold(false).withDim(false);
        case 23 -> attributes = attributes.withItalic(false);
        case 24 -> attributes = attributes.withUnderline(false);
        case 25 -> attributes = attributes.withBlink(false);
        case 27 -> attributes = attributes.withInverse(false);
        case 28 -> attributes = attributes.withHidden(false);
        case 29 -> attributes = attributes.withStrikethrough(false);
        case 30, 31, 32, 33, 34, 35, 36, 37 ->
            attributes = attributes.withForeground(TerminalColor.indexed(code - 30));
        case 39 -> attributes = attributes.withForeground(TerminalColor.defaultColor());
        case 40, 41, 42, 43, 44, 45, 46, 47 ->
            attributes = attributes.withBackground(TerminalColor.indexed(code - 40));
        case 49 -> attributes = attributes.withBackground(TerminalColor.defaultColor());
        case 90, 91, 92, 93, 94, 95, 96, 97 ->
            attributes = attributes.withForeground(TerminalColor.indexed(code - 90 + 8));
        case 100, 101, 102, 103, 104, 105, 106, 107 ->
            attributes = attributes.withBackground(TerminalColor.indexed(code - 100 + 8));
        case 38, 48 -> {
          boolean foreground = code == 38;
          if (i + 1 < tokens.size()) {
            int mode = parseIntSafe(tokens.get(++i), -1);
            if (mode == 5 && i + 1 < tokens.size()) {
              int index = parseIntSafe(tokens.get(++i), 0);
              setColor(foreground, TerminalColor.indexed(index));
            } else if (mode == 2 && i + 3 < tokens.size()) {
              int red = parseIntSafe(tokens.get(i + 1), 0);
              int green = parseIntSafe(tokens.get(i + 2), 0);
              int blue = parseIntSafe(tokens.get(i + 3), 0);
              i += 3;
              setColor(foreground, TerminalColor.rgb(red, green, blue));
            }
          }
        }
        default -> {
          // 未实现的 SGR 忽略
        }
      }
    }
  }

  private void applyColonSgr(String token) {
    String[] parts = token.split(":", -1);
    int head = parseIntSafe(parts[0], 0);
    if (head == 38 || head == 48) {
      boolean foreground = head == 38;
      if (parts.length >= 2) {
        int mode = parseIntSafe(parts[1], -1);
        if (mode == 5 && parts.length >= 3) {
          setColor(foreground, TerminalColor.indexed(parseIntSafe(parts[2], 0)));
        } else if (mode == 2) {
          // 38:2:r:g:b 或 38:2:colorspace:r:g:b
          int base = parts.length >= 6 ? 3 : 2;
          if (parts.length > base + 2) {
            int red = parseIntSafe(parts[base], 0);
            int green = parseIntSafe(parts[base + 1], 0);
            int blue = parseIntSafe(parts[base + 2], 0);
            setColor(foreground, TerminalColor.rgb(red, green, blue));
          }
        }
      }
    } else if (head == 4) {
      // 4:0 关闭下划线，4:1..5 打开（单 / 双 / 波浪等）
      if (parts.length >= 2 && "0".equals(parts[1])) {
        attributes = attributes.withUnderline(false);
      } else {
        attributes = attributes.withUnderline(true);
      }
    }
  }

  private void setColor(boolean foreground, TerminalColor color) {
    attributes = foreground ? attributes.withForeground(color) : attributes.withBackground(color);
  }

  // ---------------------------------------------------------------------------
  // 模式 / 备用屏
  // ---------------------------------------------------------------------------

  private void setModes(boolean privateMode, boolean enable, List<String> tokens) {
    for (String token : tokens) {
      int mode = parseIntSafe(token, -1);
      if (mode < 0) {
        continue;
      }
      if (privateMode) {
        applyPrivateMode(mode, enable);
      } else {
        switch (mode) {
          case 4 -> insertMode = enable;
          case 20 -> newLineMode = enable;
          default -> {
          }
        }
      }
    }
  }

  private void applyPrivateMode(int mode, boolean enable) {
    switch (mode) {
      case 1 -> applicationCursorKeys = enable;
      case 6 -> {
        originMode = enable;
        homeCursor();
      }
      case 7 -> autoWrap = enable;
      case 25 -> cursorVisible = enable;
      case 47, 1047, 1049 -> applyAlternateScreen(mode, enable);
      case 2004 -> bracketedPaste = enable;
      case 1000, 1002, 1003 -> {
        if (enable) {
          mouseTrackingMode = mode;
        } else if (mouseTrackingMode == mode) {
          mouseTrackingMode = 0;
        }
      }
      case 1006 -> mouseSgr = enable;
      case 2026 -> synchronizedOutput = enable;
      default -> {
        // 光标闪烁、焦点事件等暂无对应行为
      }
    }
  }

  private void applyAlternateScreen(int mode, boolean enable) {
    if (mode == 47) {
      if (enable) {
        if (!alternate) {
          alternate = true;
          active = alt;
          pendingWrap = false;
        }
      } else if (alternate) {
        alternate = false;
        active = main;
        pendingWrap = false;
      }
      return;
    }
    if (mode == 1047) {
      if (enable) {
        if (!alternate) {
          alternate = true;
          active = alt;
          alt.clear(TerminalAttributes.DEFAULT.eraseDefaults());
          pendingWrap = false;
        }
      } else if (alternate) {
        alternate = false;
        active = main;
        if (alt != null) {
          alt.clear(TerminalAttributes.DEFAULT.eraseDefaults());
        }
        pendingWrap = false;
      }
      return;
    }
    // 1049：保存光标切换备用屏并清屏；退出时恢复光标
    if (enable) {
      if (!alternate) {
        saveCursor();
        alternate = true;
        active = alt;
        alt.clear(TerminalAttributes.DEFAULT.eraseDefaults());
        pendingWrap = false;
      }
    } else if (alternate) {
      alternate = false;
      active = main;
      restoreCursor();
    }
  }

  // ---------------------------------------------------------------------------
  // 光标存取 / 制表位 / 复位
  // ---------------------------------------------------------------------------

  private void saveCursor() {
    savedRow = cursorRow;
    savedCol = cursorCol;
    savedAttributes = attributes;
    savedOrigin = originMode;
    savedAutoWrap = autoWrap;
    savedPendingWrap = pendingWrap;
  }

  private void restoreCursor() {
    cursorRow = clamp(savedRow, 0, rows - 1);
    cursorCol = clamp(savedCol, 0, cols - 1);
    attributes = savedAttributes == null ? TerminalAttributes.DEFAULT : savedAttributes;
    originMode = savedOrigin;
    autoWrap = savedAutoWrap;
    pendingWrap = savedPendingWrap;
  }

  private void resetTabStops() {
    tabStops = new boolean[cols];
    for (int c = 0; c < cols; c++) {
      tabStops[c] = c % 8 == 0;
    }
  }

  private void resizeTabStops(int newCols, int oldCols) {
    boolean[] resized = new boolean[newCols];
    int copy = Math.min(oldCols, newCols);
    if (tabStops != null) {
      System.arraycopy(tabStops, 0, resized, 0, Math.min(copy, tabStops.length));
    }
    for (int c = copy; c < newCols; c++) {
      resized[c] = c % 8 == 0;
    }
    tabStops = resized;
  }

  private void setTabStop(int col) {
    if (col >= 0 && col < cols) {
      tabStops[col] = true;
    }
  }

  private void clearTabStops(int mode) {
    if (mode == 0) {
      setTabStopRaw(cursorCol, false);
    } else if (mode == 3) {
      Arrays.fill(tabStops, false);
    }
  }

  private void setTabStopRaw(int col, boolean value) {
    if (col >= 0 && col < cols) {
      tabStops[col] = value;
    }
  }

  private void tabForward(int count) {
    for (int i = 0; i < count; i++) {
      int next = -1;
      for (int c = cursorCol + 1; c < cols; c++) {
        if (tabStops[c]) {
          next = c;
          break;
        }
      }
      cursorCol = next >= 0 ? next : cols - 1;
    }
    pendingWrap = false;
  }

  private void tabBackward(int count) {
    for (int i = 0; i < count; i++) {
      int prev = -1;
      for (int c = cursorCol - 1; c >= 0; c--) {
        if (tabStops[c]) {
          prev = c;
          break;
        }
      }
      cursorCol = prev >= 0 ? prev : 0;
    }
    pendingWrap = false;
  }

  private void repeatLastChar(int count) {
    for (int i = 0; i < count; i++) {
      print(lastPrintedCodePoint);
    }
  }

  private void decaln() {
    VtCell e = new VtCell("E", TerminalAttributes.DEFAULT, 1);
    for (int r = 0; r < rows; r++) {
      Arrays.fill(active.lines[r], e);
    }
    scrollTop = 0;
    scrollBottom = rows - 1;
    cursorRow = 0;
    cursorCol = 0;
    pendingWrap = false;
  }

  private void deviceStatusReport(boolean privateMode, int code) {
    if (code == 5) {
      respond("\u001b[0n");
    } else if (code == 6) {
      respond("\u001b[" + (cursorRow + 1) + ";" + (cursorCol + 1) + "R");
    } else if (code == 15) {
      respond("\u001b[?12n");
    }
  }

  private void respond(String response) {
    if (responseHandler != null) {
      responseHandler.accept(response);
    }
  }

  /** 复位（RIS，ESC c）。 */
  public synchronized void reset() {
    attributes = TerminalAttributes.DEFAULT;
    cursorRow = 0;
    cursorCol = 0;
    pendingWrap = false;
    scrollTop = 0;
    scrollBottom = rows - 1;
    autoWrap = true;
    originMode = false;
    insertMode = false;
    newLineMode = false;
    cursorVisible = true;
    applicationCursorKeys = false;
    applicationKeypad = false;
    bracketedPaste = false;
    mouseTrackingMode = 0;
    mouseSgr = false;
    synchronizedOutput = false;
    cursorStyle = 0;
    alternate = false;
    active = main;
    main.clear(TerminalAttributes.DEFAULT.eraseDefaults());
    main.clearScrollback();
    alt.clear(TerminalAttributes.DEFAULT.eraseDefaults());
    savedRow = 0;
    savedCol = 0;
    savedAttributes = TerminalAttributes.DEFAULT;
    savedOrigin = false;
    savedAutoWrap = true;
    savedPendingWrap = false;
    lastPrintedCodePoint = ' ';
    resetTabStops();
    state = ParserState.GROUND;
    csiParams.setLength(0);
    csiIntermediates.setLength(0);
    oscBuffer.setLength(0);
    utf8Length = 0;
    utf8Expected = 0;
  }

  /** 软复位（DECSTR，CSI ! p）。 */
  public synchronized void softReset() {
    attributes = TerminalAttributes.DEFAULT;
    cursorVisible = true;
    originMode = false;
    autoWrap = true;
    insertMode = false;
    newLineMode = false;
    applicationCursorKeys = false;
    applicationKeypad = false;
    scrollTop = 0;
    scrollBottom = rows - 1;
    savedRow = cursorRow;
    savedCol = cursorCol;
    savedAttributes = TerminalAttributes.DEFAULT;
    savedOrigin = false;
    savedAutoWrap = true;
    savedPendingWrap = false;
  }

  /** 调整终端尺寸（保留主屏 / 备用屏内容与滚回历史，不做重排）。 */
  public synchronized void resize(int newCols, int newRows) {
    if (newCols <= 0 || newRows <= 0) {
      throw new IllegalArgumentException("终端尺寸必须大于 0：" + newCols + "x" + newRows);
    }
    if (newCols == cols && newRows == rows) {
      return;
    }
    TerminalAttributes blankAttrs = TerminalAttributes.DEFAULT.eraseDefaults();
    int oldCols = cols;
    main.resize(newCols, newRows, blankAttrs);
    alt.resize(newCols, newRows, blankAttrs);
    cols = newCols;
    rows = newRows;
    scrollTop = 0;
    scrollBottom = rows - 1;
    cursorRow = clamp(cursorRow, 0, rows - 1);
    cursorCol = clamp(cursorCol, 0, cols - 1);
    savedRow = clamp(savedRow, 0, rows - 1);
    savedCol = clamp(savedCol, 0, cols - 1);
    pendingWrap = false;
    resizeTabStops(newCols, oldCols);
  }

  // ---------------------------------------------------------------------------
  // 读取接口（UI / 测试）
  // ---------------------------------------------------------------------------

  public synchronized void setResponseHandler(Consumer<String> handler) {
    responseHandler = handler;
  }

  public synchronized int cols() {
    return cols;
  }

  public synchronized int rows() {
    return rows;
  }

  public synchronized int cursorRow() {
    return cursorRow;
  }

  public synchronized int cursorCol() {
    return cursorCol;
  }

  public synchronized boolean cursorVisible() {
    return cursorVisible;
  }

  public synchronized int cursorStyle() {
    return cursorStyle;
  }

  public synchronized TerminalAttributes attributes() {
    return attributes;
  }

  public synchronized boolean alternateScreen() {
    return alternate;
  }

  public synchronized boolean autoWrap() {
    return autoWrap;
  }

  public synchronized boolean originMode() {
    return originMode;
  }

  public synchronized boolean insertMode() {
    return insertMode;
  }

  public synchronized boolean newLineMode() {
    return newLineMode;
  }

  public synchronized boolean applicationCursorKeys() {
    return applicationCursorKeys;
  }

  public synchronized boolean applicationKeypad() {
    return applicationKeypad;
  }

  public synchronized boolean bracketedPaste() {
    return bracketedPaste;
  }

  public synchronized int mouseTrackingMode() {
    return mouseTrackingMode;
  }

  public synchronized boolean mouseSgr() {
    return mouseSgr;
  }

  public synchronized boolean synchronizedOutput() {
    return synchronizedOutput;
  }

  public synchronized int scrollTop() {
    return scrollTop;
  }

  public synchronized int scrollBottom() {
    return scrollBottom;
  }

  public synchronized String title() {
    return title;
  }

  public synchronized long bellCount() {
    return bellCount;
  }

  public synchronized int scrollbackSize() {
    return main.scrollbackSize();
  }

  public synchronized VtCell cell(int row, int col) {
    return active.cell(row, col);
  }

  /** 当前可见屏幕一行的文本（宽字符续格跳过，尾部按列宽补空格）。 */
  public synchronized String rowText(int row) {
    return active.rowText(row);
  }

  /** 当前可见屏幕全部行的文本。 */
  public synchronized List<String> visibleLines() {
    List<String> lines = new ArrayList<>(rows);
    for (int r = 0; r < rows; r++) {
      lines.add(active.rowText(r));
    }
    return lines;
  }

  /** 当前可见屏幕全部单元格的只读副本（每行一个数组）。 */
  public synchronized List<VtCell[]> visibleCells() {
    List<VtCell[]> copy = new ArrayList<>(rows);
    for (int r = 0; r < rows; r++) {
      copy.add(active.lines[r].clone());
    }
    return copy;
  }

  /** 滚回历史单元格的只读副本（旧 -> 新）。 */
  public synchronized List<VtCell[]> scrollbackCells() {
    return main.scrollbackRows();
  }

  /** 滚回历史文本（旧 -> 新）。 */
  public synchronized List<String> scrollbackLines() {
    List<VtCell[]> rowsCopy = main.scrollbackRows();
    List<String> result = new ArrayList<>(rowsCopy.size());
    for (VtCell[] line : rowsCopy) {
      result.add(textOfRow(line));
    }
    return result;
  }

  /**
   * 可供渲染的总行数：主屏为滚回历史 + 当前可见行；备用屏只有当前可见行（不显示滚回历史）。
   */
  public synchronized int totalDisplayLines() {
    return alternate ? rows : main.scrollbackSize() + rows;
  }

  /**
   * 取渲染视图中的一行单元格副本：先滚回历史（最旧为 0），再当前可见屏幕。
   *
   * @param line 显示行索引
   * @return 单元格数组副本；越界返回 null
   */
  public synchronized VtCell[] displayLine(int line) {
    if (line < 0) {
      return null;
    }
    if (alternate) {
      if (line >= rows) {
        return null;
      }
      return active.lines[line].clone();
    }
    int history = main.scrollbackSize();
    if (line < history) {
      return main.scrollbackRow(line);
    }
    int row = line - history;
    if (row < 0 || row >= rows) {
      return null;
    }
    return active.lines[row].clone();
  }

  private String textOfRow(VtCell[] row) {
    StringBuilder sb = new StringBuilder(cols);
    int visual = 0;
    for (int c = 0; c < row.length && c < cols; c++) {
      VtCell cell = row[c];
      if (cell.width() == 0) {
        continue;
      }
      sb.append(cell.text());
      visual += cell.width();
    }
    while (visual < cols) {
      sb.append(' ');
      visual++;
    }
    return sb.toString();
  }
}