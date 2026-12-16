package com.fablecode.terminal.ui;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.terminal.vt.TerminalAttributes;
import com.fablecode.terminal.vt.TerminalKeyEncoder;
import com.fablecode.terminal.vt.VtCell;
import com.fablecode.terminal.vt.VtTerminal;
import com.fablecode.ui.font.FontCatalog;
import com.fableui.ui.components.FPopover;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * JavaFX Canvas 终端视图（P3）。
 *
 * <p>直接按 {@link VtTerminal} 的单元格快照绘制：支持 SGR 颜色 / 加粗 / 斜体 / 下划线 / 反显、
 * 256 色与真彩、CJK 宽字符与组合字符、块 / 下划线 / 竖条光标及闪烁、滚回历史（滚轮向上）、
 * 鼠标拖选与复制 / 粘贴、右键菜单，以及 TUI 的鼠标追踪（?1000/1002/1003 + ?1006 SGR）
 * 和键盘编码（交给 {@link TerminalKeyEncoder}）。</p>
 *
 * <p>视图本身不持有 PTY：输入字节通过 {@link #setInputHandler} 发出，尺寸变化通过
 * {@link #setResizeHandler} 通知宿主，由 {@code TerminalSessionView} / ConsoleDeck 接线。</p>
 */
public final class TerminalCanvas extends Region {

  private static final double CURSOR_BLINK_MS = 530;
  private static final double MIN_FONT_SIZE = 6;
  private static final double MAX_FONT_SIZE = 48;

  private final VtTerminal terminal;
  private final TerminalPalette palette;
  private final Canvas canvas = new Canvas();

  private String fontFamily;
  private double fontSize = 12;
  private Font regularFont;
  private Font boldFont;
  private Font italicFont;
  private Font boldItalicFont;
  private double cellWidth = 8;
  private double cellHeight = 16;
  private double baselineOffset = 12;

  private Consumer<byte[]> inputHandler = bytes -> {
  };
  private BiConsumer<Integer, Integer> resizeHandler;

  private final AtomicBoolean redrawScheduled = new AtomicBoolean();
  private volatile boolean disposed;

  /** 向上滚回的行数（0 表示跟随底部）。 */
  private int scrollOffset;

  /** 最近一帧顶部行号（显示坐标系，0 = 最旧历史行）。 */
  private int topLine;

  private boolean selecting;
  private boolean hasSelection;
  private int selAnchorLine;
  private int selAnchorCol;
  private int selFocusLine;
  private int selFocusCol;

  private Timeline blinkTimeline;
  private boolean blinkOn = true;

  private FPopover contextMenu;

  public TerminalCanvas(VtTerminal terminal) {
    this(terminal, TerminalPalette.dark());
  }

  public TerminalCanvas(VtTerminal terminal, TerminalPalette palette) {
    this.terminal = Objects.requireNonNull(terminal, "terminal");
    this.palette = Objects.requireNonNull(palette, "palette");
    this.fontFamily = resolveDefaultFamily();
    getStyleClass().add("fx-terminal-view");
    setFocusTraversable(true);
    setMinSize(0, 0);
    setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    setCursor(Cursor.DEFAULT);
    canvas.setManaged(false);
    getChildren().add(canvas);
    rebuildFonts();
    installHandlers();
    focusedProperty().addListener((observable, oldValue, focused) -> {
      if (focused) {
        startBlink();
      } else {
        stopBlink();
        blinkOn = true;
      }
      requestRedraw();
    });
  }

  // ---------------------------------------------------------------------------
  // 公开配置 / 状态
  // ---------------------------------------------------------------------------

  public VtTerminal terminal() {
    return terminal;
  }

  public TerminalPalette palette() {
    return palette;
  }

  /** 输入字节回调（键盘 / 粘贴 / 鼠标事件），由宿主写入 PTY。 */
  public void setInputHandler(Consumer<byte[]> handler) {
    inputHandler = handler == null ? bytes -> {
    } : handler;
  }

  /** 终端网格尺寸变化回调（cols, rows），由宿主调整 PTY 大小。 */
  public void setResizeHandler(BiConsumer<Integer, Integer> handler) {
    resizeHandler = handler;
  }

  public String fontFamily() {
    return fontFamily;
  }

  public double fontSize() {
    return fontSize;
  }

  public double cellWidth() {
    return cellWidth;
  }

  public double cellHeight() {
    return cellHeight;
  }

  /** 设置字体族与字号；空族名回退默认等宽字体。 */
  public void setFont(String family, double size) {
    String resolvedFamily = family == null || family.isBlank()
        ? resolveDefaultFamily() : family.trim();
    double resolvedSize = Math.max(MIN_FONT_SIZE, Math.min(MAX_FONT_SIZE, size));
    if (resolvedFamily.equals(fontFamily) && Math.abs(resolvedSize - fontSize) < 1e-6) {
      return;
    }
    fontFamily = resolvedFamily;
    fontSize = resolvedSize;
    rebuildFonts();
    requestLayout();
    requestRedraw();
  }

  /** 当前向上滚回的显示行数。 */
  public int scrollOffset() {
    return scrollOffset;
  }

  /** 向上（正数）/ 向下（负数）滚动滚回历史，夹到可用范围。 */
  public void scrollBy(int lines) {
    int total = terminal.totalDisplayLines();
    int rows = terminal.rows();
    int max = Math.max(0, total - rows);
    int next = Math.max(0, Math.min(max, scrollOffset + lines));
    if (next != scrollOffset) {
      scrollOffset = next;
      requestRedraw();
    }
  }

  /** 是否已有选区。 */
  public boolean hasSelection() {
    return hasSelection;
  }

  /** 清空选区。 */
  public void clearSelection() {
    if (!hasSelection) {
      return;
    }
    hasSelection = false;
    selecting = false;
    requestRedraw();
  }

  /** 全选当前滚回历史 + 可见屏幕内容。 */
  public void selectAll() {
    int total = terminal.totalDisplayLines();
    if (total <= 0) {
      return;
    }
    hasSelection = true;
    selecting = false;
    selAnchorLine = 0;
    selAnchorCol = 0;
    selFocusLine = total - 1;
    selFocusCol = Math.max(0, terminal.cols() - 1);
    requestRedraw();
  }

  /** 当前选区文本（多行以 \n 连接，行尾空白裁掉）。 */
  public String selectionText() {
    if (!hasSelection) {
      return "";
    }
    int startLine;
    int startCol;
    int endLine;
    int endCol;
    if (selAnchorLine < selFocusLine
        || (selAnchorLine == selFocusLine && selAnchorCol <= selFocusCol)) {
      startLine = selAnchorLine;
      startCol = selAnchorCol;
      endLine = selFocusLine;
      endCol = selFocusCol;
    } else {
      startLine = selFocusLine;
      startCol = selFocusCol;
      endLine = selAnchorLine;
      endCol = selAnchorCol;
    }
    int total = terminal.totalDisplayLines();
    if (total <= 0) {
      return "";
    }
    startLine = clamp(startLine, 0, total - 1);
    endLine = clamp(endLine, 0, total - 1);
    StringBuilder result = new StringBuilder();
    for (int line = startLine; line <= endLine; line++) {
      VtCell[] cells = terminal.displayLine(line);
      if (cells == null) {
        continue;
      }
      int from = (line == startLine) ? Math.max(0, startCol) : 0;
      int to = (line == endLine) ? Math.min(Math.max(0, endCol), cells.length - 1)
          : cells.length - 1;
      StringBuilder row = new StringBuilder();
      for (int c = from; c <= to && c < cells.length; c++) {
        VtCell cell = cells[c];
        if (cell.width() == 0) {
          continue;
        }
        row.append(cell.text());
      }
      result.append(row.toString().stripTrailing());
      if (line < endLine) {
        result.append('\n');
      }
    }
    return result.toString();
  }

  /** 复制选区到系统剪贴板。 */
  public void copySelection() {
    if (!hasSelection) {
      return;
    }
    ClipboardContent content = new ClipboardContent();
    content.putString(selectionText());
    Clipboard.getSystemClipboard().setContent(content);
  }

  /** 把系统剪贴板文本粘贴到终端（尊重 bracketed paste 模式）。 */
  public void pasteClipboard() {
    String text = Clipboard.getSystemClipboard().getString();
    if (text == null || text.isEmpty()) {
      return;
    }
    send(TerminalKeyEncoder.encodePaste(text, terminal.bracketedPaste()));
    scrollOffset = 0;
    requestRedraw();
  }

  /** 清屏并清空滚回历史（等价于 xterm 的 CSI 3J / 2J / H）。 */
  public void clearTerminal() {
    terminal.feedText("\u001b[3J\u001b[2J\u001b[H");
    scrollOffset = 0;
    clearSelection();
    requestRedraw();
  }

  /** 请求重绘；可从任意线程调用，自动切换到 FX 线程并合并多次请求。 */
  public void requestRedraw() {
    if (disposed) {
      return;
    }
    if (Platform.isFxApplicationThread()) {
      draw();
      return;
    }
    if (redrawScheduled.compareAndSet(false, true)) {
      Platform.runLater(() -> {
        redrawScheduled.set(false);
        if (!disposed) {
          draw();
        }
      });
    }
  }

  /** 在 FX 线程立即重绘（测试 / 截图用）。 */
  public void redrawNow() {
    if (!disposed) {
      draw();
    }
  }

  /** 释放动画与浮层；应在 FX 线程调用或经 Platform.runLater 调度。 */
  public void dispose() {
    disposed = true;
    stopBlink();
    if (contextMenu != null) {
      contextMenu.hide();
    }
  }

  // ---------------------------------------------------------------------------
  // 字体与布局
  // ---------------------------------------------------------------------------

  private static String resolveDefaultFamily() {
    try {
      if (FontCatalog.hasBundled()) {
        return FontCatalog.BUNDLED_FAMILY;
      }
    } catch (RuntimeException ignored) {
      // 字体目录不可用时继续走平台回退
    }
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    if (os.contains("win")) {
      return "Consolas";
    }
    if (os.contains("mac")) {
      return "Menlo";
    }
    return "Monospace";
  }

  private void rebuildFonts() {
    String family = fontFamily;
    regularFont = Font.font(family, FontWeight.NORMAL, fontSize);
    boldFont = Font.font(family, FontWeight.BOLD, fontSize);
    italicFont = Font.font(family, FontWeight.NORMAL, FontPosture.ITALIC, fontSize);
    boldItalicFont = Font.font(family, FontWeight.BOLD, FontPosture.ITALIC, fontSize);

    Text probe = new Text("Mg");
    probe.setFont(regularFont);
    Bounds bounds = probe.getLayoutBounds();
    Text ten = new Text("MMMMMMMMMM");
    ten.setFont(regularFont);
    double measuredWidth = ten.getLayoutBounds().getWidth() / 10.0;
    cellWidth = measuredWidth > 0.5 ? measuredWidth : Math.max(4, fontSize * 0.6);
    // 单元格行高与字体实际行高保持一致：块字符（█ ▀ ▄）和边框（┃ ─）才能上下/左右无缝拼接。
    double glyphHeight = bounds.getHeight();
    cellHeight = Math.max(6, Math.ceil(glyphHeight > 0.5 ? glyphHeight : fontSize));
    baselineOffset = (cellHeight - glyphHeight) / 2.0 - bounds.getMinY();
  }

  private Font fontFor(TerminalAttributes attributes) {
    boolean bold = attributes.bold();
    boolean italic = attributes.italic();
    if (bold && italic) {
      return boldItalicFont;
    }
    if (bold) {
      return boldFont;
    }
    if (italic) {
      return italicFont;
    }
    return regularFont;
  }

  @Override
  protected double computeMinWidth(double height) {
    return 1;
  }

  @Override
  protected double computeMinHeight(double width) {
    return 1;
  }

  @Override
  protected double computePrefWidth(double height) {
    return 720;
  }

  @Override
  protected double computePrefHeight(double width) {
    return 360;
  }

  @Override
  protected void layoutChildren() {
    double w = getWidth();
    double h = getHeight();
    if (w <= 0 || h <= 0) {
      return;
    }
    if (Math.abs(canvas.getWidth() - w) > 0.01 || Math.abs(canvas.getHeight() - h) > 0.01) {
      canvas.setWidth(w);
      canvas.setHeight(h);
    }
    int newCols = Math.max(1, (int) Math.floor(w / cellWidth));
    int newRows = Math.max(1, (int) Math.floor(h / cellHeight));
    if (newCols != terminal.cols() || newRows != terminal.rows()) {
      terminal.resize(newCols, newRows);
      hasSelection = false;
      selecting = false;
      scrollOffset = 0;
      if (resizeHandler != null) {
        resizeHandler.accept(newCols, newRows);
      }
    }
    draw();
  }

  // ---------------------------------------------------------------------------
  // 绘制
  // ---------------------------------------------------------------------------

  private void draw() {
    double w = canvas.getWidth();
    double h = canvas.getHeight();
    if (w <= 0 || h <= 0) {
      return;
    }
    GraphicsContext g = canvas.getGraphicsContext2D();
    g.setFill(palette.background());
    g.fillRect(0, 0, w, h);

    int rows = terminal.rows();
    int cols = terminal.cols();
    int total = terminal.totalDisplayLines();
    int maxOffset = Math.max(0, total - rows);
    if (scrollOffset > maxOffset) {
      scrollOffset = maxOffset;
    }
    if (scrollOffset < 0) {
      scrollOffset = 0;
    }
    int top = Math.max(0, total - rows - scrollOffset);
    topLine = top;

    for (int slot = 0; slot < rows; slot++) {
      int absLine = top + slot;
      if (absLine >= total) {
        break;
      }
      VtCell[] cells = terminal.displayLine(absLine);
      if (cells == null) {
        continue;
      }
      drawRow(g, cells, slot, cols, absLine);
    }
    drawCursor(g, rows, cols, top);
  }

  private void drawRow(GraphicsContext g, VtCell[] cells, int slot, int cols, int absLine) {
    double y = slot * cellHeight;
    for (int c = 0; c < cols; c++) {
      VtCell cell = c < cells.length ? cells[c] : VtCell.EMPTY;
      if (cell.width() == 0) {
        continue;
      }
      double x = c * cellWidth;
      double cw = cellWidth * cell.width();
      TerminalAttributes attrs = cell.attributes();
      Color fg = palette.foreground(attrs.foreground());
      Color bg = palette.background(attrs.background());
      if (attrs.inverse()) {
        Color swap = fg;
        fg = bg;
        bg = swap;
      }
      if (!bg.equals(palette.background())) {
        g.setFill(bg);
        g.fillRect(x, y, cw, cellHeight);
      }
      if (isCellSelected(absLine, c, cell.width())) {
        g.setFill(palette.selection());
        g.fillRect(x, y, cw, cellHeight);
      }
      boolean hasText = !cell.text().isEmpty() && !cell.text().isBlank();
      if (hasText && !attrs.hidden()) {
        Color textColor = attrs.dim() ? fg.deriveColor(0, 1, 1, 0.65) : fg;
        g.setFont(fontFor(attrs));
        g.setFill(textColor);
        g.fillText(cell.text(), x, y + baselineOffset);
      }
      if (attrs.underline()) {
        g.setStroke(fg);
        g.setLineWidth(1);
        double ly = y + cellHeight - 2;
        g.strokeLine(x, ly, x + cw, ly);
      }
      if (attrs.strikethrough()) {
        g.setStroke(fg);
        g.setLineWidth(1);
        double ly = y + cellHeight * 0.55;
        g.strokeLine(x, ly, x + cw, ly);
      }
    }
  }

  private void drawCursor(GraphicsContext g, int rows, int cols, int top) {
    if (scrollOffset > 0 || !terminal.cursorVisible()) {
      return;
    }
    int row = terminal.cursorRow();
    int col = terminal.cursorCol();
    if (row < 0 || row >= rows || col < 0 || col >= cols) {
      return;
    }
    int style = terminal.cursorStyle();
    boolean blinking = style == 0 || style == 1 || style == 3 || style == 5;
    if (blinking && isFocused() && !blinkOn) {
      return;
    }
    VtCell cell = terminal.cell(row, col);
    if (cell.width() == 0 && col > 0) {
      col--;
      cell = terminal.cell(row, col);
    }
    int widthCells = Math.max(1, cell.width());
    double x = col * cellWidth;
    double y = row * cellHeight;
    double cw = widthCells * cellWidth;
    boolean bar = style == 5 || style == 6;
    boolean underline = style == 3 || style == 4;
    if (bar) {
      g.setFill(palette.cursor());
      g.fillRect(x, y, 2, cellHeight);
    } else if (underline) {
      g.setFill(palette.cursor());
      g.fillRect(x, y + cellHeight - 2, cw, 2);
    } else {
      g.setFill(palette.cursor());
      g.fillRect(x, y, cw, cellHeight);
      if (!cell.text().isEmpty() && !cell.text().isBlank()) {
        g.setFont(fontFor(cell.attributes()));
        g.setFill(palette.background());
        g.fillText(cell.text(), x, y + baselineOffset);
      }
    }
  }

  // ---------------------------------------------------------------------------
  // 选区
  // ---------------------------------------------------------------------------

  private boolean isCellSelected(int line, int col, int width) {
    if (!hasSelection) {
      return false;
    }
    int startLine;
    int startCol;
    int endLine;
    int endCol;
    if (selAnchorLine < selFocusLine
        || (selAnchorLine == selFocusLine && selAnchorCol <= selFocusCol)) {
      startLine = selAnchorLine;
      startCol = selAnchorCol;
      endLine = selFocusLine;
      endCol = selFocusCol;
    } else {
      startLine = selFocusLine;
      startCol = selFocusCol;
      endLine = selAnchorLine;
      endCol = selAnchorCol;
    }
    if (line < startLine || line > endLine) {
      return false;
    }
    int cellEnd = col + Math.max(1, width) - 1;
    if (line == startLine && cellEnd < startCol) {
      return false;
    }
    if (line == endLine && col > endCol) {
      return false;
    }
    return true;
  }

  private int currentTopLine() {
    int total = terminal.totalDisplayLines();
    int rows = terminal.rows();
    int max = Math.max(0, total - rows);
    int offset = Math.max(0, Math.min(max, scrollOffset));
    return Math.max(0, total - rows - offset);
  }

  private int cellColAt(double x) {
    return clamp((int) Math.floor(x / cellWidth), 0, Math.max(0, terminal.cols() - 1));
  }

  private int cellSlotAt(double y) {
    return clamp((int) Math.floor(y / cellHeight), 0, Math.max(0, terminal.rows() - 1));
  }

  private int cellLineAt(double y) {
    return currentTopLine() + cellSlotAt(y);
  }

  // ---------------------------------------------------------------------------
  // 输入事件
  // ---------------------------------------------------------------------------

  private void installHandlers() {
    addEventHandler(KeyEvent.KEY_PRESSED, this::handleKeyPressed);
    addEventHandler(KeyEvent.KEY_TYPED, this::handleKeyTyped);
    addEventHandler(MouseEvent.MOUSE_PRESSED, this::handleMousePressed);
    addEventHandler(MouseEvent.MOUSE_DRAGGED, this::handleMouseDragged);
    addEventHandler(MouseEvent.MOUSE_RELEASED, this::handleMouseReleased);
    addEventHandler(MouseEvent.MOUSE_MOVED, this::handleMouseMoved);
    addEventHandler(ScrollEvent.SCROLL, this::handleScroll);
  }

  private void send(byte[] data) {
    if (data == null || data.length == 0 || disposed) {
      return;
    }
    inputHandler.accept(data);
  }

  private void handleKeyPressed(KeyEvent event) {
    if (disposed) {
      return;
    }
    KeyCode code = event.getCode();
    boolean ctrl = event.isControlDown();
    boolean alt = event.isAltDown();
    boolean shift = event.isShiftDown();

    // 复制 / 粘贴快捷键
    if (ctrl && shift && code == KeyCode.C) {
      copySelection();
      event.consume();
      return;
    }
    if (ctrl && shift && code == KeyCode.V) {
      pasteClipboard();
      event.consume();
      return;
    }
    if (ctrl && !alt && code == KeyCode.C && hasSelection) {
      copySelection();
      event.consume();
      return;
    }
    if (ctrl && code == KeyCode.INSERT) {
      copySelection();
      event.consume();
      return;
    }
    if (shift && code == KeyCode.INSERT) {
      pasteClipboard();
      event.consume();
      return;
    }

    TerminalKeyEncoder.Key key = mapKey(code);
    if (key != null) {
      send(TerminalKeyEncoder.encodeKey(key, ctrl, alt, shift, terminal.applicationCursorKeys()));
      event.consume();
      return;
    }

    if (ctrl || alt) {
      char ch = modifierChar(event);
      if (ch != 0) {
        send(TerminalKeyEncoder.encodeChar(ch, ctrl, alt));
        event.consume();
      }
    }
  }

  private void handleKeyTyped(KeyEvent event) {
    if (disposed || event.isControlDown() || event.isAltDown()) {
      event.consume();
      return;
    }
    String text = event.getCharacter();
    if (text == null || text.isEmpty()) {
      return;
    }
    char ch = text.charAt(0);
    if (ch < 0x20 || ch == 0x7f) {
      // Enter / Tab / Backspace / Esc 已在 KEY_PRESSED 处理，忽略控制字符
      event.consume();
      return;
    }
    send(TerminalKeyEncoder.encodeText(text));
    scrollOffset = 0;
    event.consume();
  }

  private static TerminalKeyEncoder.Key mapKey(KeyCode code) {
    return switch (code) {
      case ENTER -> TerminalKeyEncoder.Key.ENTER;
      case BACK_SPACE -> TerminalKeyEncoder.Key.BACKSPACE;
      case TAB -> TerminalKeyEncoder.Key.TAB;
      case ESCAPE -> TerminalKeyEncoder.Key.ESCAPE;
      case UP -> TerminalKeyEncoder.Key.UP;
      case DOWN -> TerminalKeyEncoder.Key.DOWN;
      case LEFT -> TerminalKeyEncoder.Key.LEFT;
      case RIGHT -> TerminalKeyEncoder.Key.RIGHT;
      case HOME -> TerminalKeyEncoder.Key.HOME;
      case END -> TerminalKeyEncoder.Key.END;
      case PAGE_UP -> TerminalKeyEncoder.Key.PAGE_UP;
      case PAGE_DOWN -> TerminalKeyEncoder.Key.PAGE_DOWN;
      case INSERT -> TerminalKeyEncoder.Key.INSERT;
      case DELETE -> TerminalKeyEncoder.Key.DELETE;
      case F1 -> TerminalKeyEncoder.Key.F1;
      case F2 -> TerminalKeyEncoder.Key.F2;
      case F3 -> TerminalKeyEncoder.Key.F3;
      case F4 -> TerminalKeyEncoder.Key.F4;
      case F5 -> TerminalKeyEncoder.Key.F5;
      case F6 -> TerminalKeyEncoder.Key.F6;
      case F7 -> TerminalKeyEncoder.Key.F7;
      case F8 -> TerminalKeyEncoder.Key.F8;
      case F9 -> TerminalKeyEncoder.Key.F9;
      case F10 -> TerminalKeyEncoder.Key.F10;
      case F11 -> TerminalKeyEncoder.Key.F11;
      case F12 -> TerminalKeyEncoder.Key.F12;
      default -> null;
    };
  }

  private static char modifierChar(KeyEvent event) {
    String text = event.getText();
    if (text != null && text.length() == 1 && !Character.isISOControl(text.charAt(0))) {
      return text.charAt(0);
    }
    KeyCode code = event.getCode();
    if (code == KeyCode.SPACE) {
      return ' ';
    }
    String base = code.getChar();
    if (base != null && base.length() == 1) {
      char ch = base.charAt(0);
      if (Character.isLetter(ch)) {
        return event.isShiftDown() ? Character.toUpperCase(ch) : Character.toLowerCase(ch);
      }
      return ch;
    }
    return 0;
  }

  private void handleMousePressed(MouseEvent event) {
    if (disposed) {
      return;
    }
    requestFocus();
    if (terminal.mouseTrackingMode() != 0) {
      int button = switch (event.getButton()) {
        case PRIMARY -> 0;
        case MIDDLE -> 1;
        case SECONDARY -> 2;
        default -> -1;
      };
      if (button >= 0) {
        sendMouseEvent(button, event, true, false);
      }
      event.consume();
      return;
    }
    if (event.getButton() == MouseButton.PRIMARY) {
      selecting = true;
      hasSelection = true;
      selAnchorCol = cellColAt(event.getX());
      selAnchorLine = cellLineAt(event.getY());
      selFocusCol = selAnchorCol;
      selFocusLine = selAnchorLine;
      requestRedraw();
      event.consume();
    } else if (event.getButton() == MouseButton.SECONDARY) {
      showContextMenu(event);
      event.consume();
    }
  }

  private void handleMouseDragged(MouseEvent event) {
    if (disposed) {
      return;
    }
    if (terminal.mouseTrackingMode() != 0) {
      int mode = terminal.mouseTrackingMode();
      if (mode == 1002 || mode == 1003) {
        int button = event.isPrimaryButtonDown() ? 0
            : event.isMiddleButtonDown() ? 1 : event.isSecondaryButtonDown() ? 2 : 3;
        sendMouseEvent(button, event, true, true);
      }
      event.consume();
      return;
    }
    if (selecting) {
      selFocusCol = cellColAt(event.getX());
      selFocusLine = cellLineAt(event.getY());
      requestRedraw();
      event.consume();
    }
  }

  private void handleMouseReleased(MouseEvent event) {
    if (disposed) {
      return;
    }
    if (terminal.mouseTrackingMode() != 0) {
      int button = switch (event.getButton()) {
        case PRIMARY -> 0;
        case MIDDLE -> 1;
        case SECONDARY -> 2;
        default -> 3;
      };
      if (button >= 0 && event.getButton() != MouseButton.NONE) {
        sendMouseEvent(button, event, false, false);
      }
      event.consume();
      return;
    }
    if (selecting) {
      selecting = false;
      if (selAnchorLine == selFocusLine && selAnchorCol == selFocusCol) {
        hasSelection = false;
      }
      requestRedraw();
      event.consume();
    }
  }

  private void handleMouseMoved(MouseEvent event) {
    if (disposed || terminal.mouseTrackingMode() != 1003) {
      return;
    }
    sendMouseEvent(3, event, true, true);
  }

  private void handleScroll(ScrollEvent event) {
    if (disposed) {
      return;
    }
    double delta = Math.abs(event.getDeltaY()) >= Math.abs(event.getDeltaX())
        ? event.getDeltaY() : event.getDeltaX();
    if (delta == 0) {
      return;
    }
    if (terminal.mouseTrackingMode() != 0) {
      int button = delta > 0 ? 64 : 65;
      int times = Math.max(1, (int) Math.min(5, Math.round(Math.abs(delta) / 40.0)));
      for (int i = 0; i < times; i++) {
        int col = cellColAt(event.getX()) + 1;
        int row = cellSlotAt(event.getY()) + 1;
        byte[] data = TerminalKeyEncoder.encodeMouse(button, col, row, true, false,
            terminal.mouseSgr(), event.isShiftDown(), event.isAltDown(), event.isControlDown());
        send(data);
      }
      event.consume();
      return;
    }
    int lines = Math.max(1, (int) Math.round(Math.abs(delta) / 40.0)) * 3;
    scrollBy(delta > 0 ? lines : -lines);
    event.consume();
  }

  private void sendMouseEvent(int button, MouseEvent event, boolean press, boolean motion) {
    int col = cellColAt(event.getX()) + 1;
    int row = cellSlotAt(event.getY()) + 1;
    byte[] data = TerminalKeyEncoder.encodeMouse(button, col, row, press, motion,
        terminal.mouseSgr(), event.isShiftDown(), event.isAltDown(), event.isControlDown());
    send(data);
  }

  private void showContextMenu(MouseEvent event) {
    if (getScene() == null) {
      return;
    }
    if (contextMenu == null) {
      contextMenu = new FPopover().group("terminal-context-menu");
    }
    contextMenu.clear();
    var copy = contextMenu.addItem(I18n.get(I18nKeys.UI_TERMINAL_COPY), null, this::copySelection);
    copy.setDisable(!hasSelection);
    contextMenu.addItem(I18n.get(I18nKeys.UI_TERMINAL_PASTE), null, this::pasteClipboard);
    contextMenu.addItem(I18n.get(I18nKeys.UI_TERMINAL_SELECT_ALL), null, this::selectAll);
    contextMenu.addItem(I18n.get(I18nKeys.UI_TERMINAL_CLEAR), null, this::clearTerminal);
    contextMenu.showAt(this, event.getScreenX(), event.getScreenY());
  }

  // ---------------------------------------------------------------------------
  // 光标闪烁
  // ---------------------------------------------------------------------------

  private void startBlink() {
    if (blinkTimeline == null) {
      blinkTimeline = new Timeline(new KeyFrame(Duration.millis(CURSOR_BLINK_MS), event -> {
        blinkOn = !blinkOn;
        requestRedraw();
      }));
      blinkTimeline.setCycleCount(Animation.INDEFINITE);
    }
    blinkOn = true;
    blinkTimeline.play();
  }

  private void stopBlink() {
    if (blinkTimeline != null) {
      blinkTimeline.stop();
    }
  }

  private static int clamp(int value, int min, int max) {
    if (value < min) {
      return min;
    }
    return Math.min(value, max);
  }
}