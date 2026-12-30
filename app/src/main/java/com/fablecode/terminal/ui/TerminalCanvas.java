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
import javafx.animation.AnimationTimer;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodRequests;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontPosture;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.Window;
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
  /** 后台 PTY 输出最后一包之后静默多久再上屏，合并被拆成多包的同一帧 TUI 初始化画面。 */
  private static final long REDRAW_IDLE_NANOS = 25_000_000L;
  /** 持续流式输出时最长等待，避免节流到画面卡顿。 */
  private static final long REDRAW_MAX_WAIT_NANOS = 45_000_000L;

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
  private final Object frameDrawLock = new Object();
  private volatile boolean disposed;
  private volatile boolean frameDrawPending;
  private long framePendingSinceNanos;
  private long frameLastRequestNanos;
  private AnimationTimer frameTimer;
  private Runnable frameDrawnListener;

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

  /**
   * 已在 KEY_PRESSED 中处理过的按键码：JavaFX 在 KEY_PRESSED 被 consume 后仍可能补发一次或多次
   * KEY_TYPED（部分平台 / 输入法会丢失修饰位），在按键抬起前吞掉所有 typed 事件，避免控制字符、
   * 快捷键字符或修饰组合字符漏进 PTY。键盘抬起、失焦或下一次其它按键按下时清空。
   */
  private KeyCode suppressedTypedCode;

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
        suppressedTypedCode = null;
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

  /** 设置字体族与字号；空族名或非等宽字族回退默认等宽字体。 */
  public void setFont(String family, double size) {
    String requested = family == null || family.isBlank()
        ? "" : FontCatalog.resolveMonospaceFamily(family);
    String resolvedFamily = requested.isBlank() ? resolveDefaultFamily() : requested;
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

  /** 请求重绘；可从任意线程调用。后台线程等待输出静默后按帧合并，避免半帧状态被提前上屏。 */
  public void requestRedraw() {
    if (disposed) {
      return;
    }
    if (Platform.isFxApplicationThread()) {
      draw();
      return;
    }
    long now = System.nanoTime();
    synchronized (frameDrawLock) {
      if (!frameDrawPending) {
        frameDrawPending = true;
        framePendingSinceNanos = now;
      }
      frameLastRequestNanos = now;
    }
    if (redrawScheduled.compareAndSet(false, true)) {
      Platform.runLater(() -> {
        redrawScheduled.set(false);
        if (!disposed) {
          armFrameDraw();
        }
      });
    }
  }

  /**
   * 在下一批帧脉冲绘制合并后的最新终端状态：
   * 等待 PTY 输出静默至少 25ms（或累计等待 45ms）后再上屏，避免 opencode 等 TUI 的首屏
   * 被拆成多包连续到达时，先画出半帧随机图形再瞬间刷新为完整界面。
   */
  private void armFrameDraw() {
    if (frameTimer == null) {
      frameTimer = new AnimationTimer() {
        @Override
        public void handle(long now) {
          if (disposed) {
            stop();
            return;
          }
          boolean ready;
          synchronized (frameDrawLock) {
            if (!frameDrawPending) {
              stop();
              return;
            }
            long idle = now - frameLastRequestNanos;
            long waited = now - framePendingSinceNanos;
            ready = idle >= REDRAW_IDLE_NANOS || waited >= REDRAW_MAX_WAIT_NANOS;
            if (ready) {
              frameDrawPending = false;
            }
          }
          if (!ready) {
            return;
          }
          draw();
          synchronized (frameDrawLock) {
            if (!frameDrawPending) {
              stop();
            }
          }
        }
      };
    }
    frameTimer.start();
  }

  /** 在 FX 线程立即重绘（测试 / 截图用）。 */
  public void redrawNow() {
    if (!disposed) {
      draw();
    }
  }

  /** 测试用：注册每次整帧绘制完成回调。 */
  void setFrameDrawnListenerForTest(Runnable listener) {
    frameDrawnListener = listener;
  }

  /** 释放动画与浮层；应在 FX 线程调用或经 Platform.runLater 调度。 */
  public void dispose() {
    disposed = true;
    if (frameTimer != null) {
      frameTimer.stop();
      frameTimer = null;
    }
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
    // 水平格宽保留字体实际 advance，未特殊处理的字体 glyph（盲文 / 图标 / 其它框线字符）才能按原字距对齐；
    // 背景与图元在绘制阶段统一吸附整数逻辑像素，不再依赖整数格宽消除接缝。
    cellWidth = measuredWidth > 0.5 ? measuredWidth : Math.max(4, fontSize * 0.6);
    // 单元格行高与字体实际行高保持一致：块字符（█ ▀ ▄）和边框（┃ ─）才能上下/左右无缝拼接。
    // 单元格行高在字体行高基础上额外留 4px 上下安全边距：JavaFX 的 Text 度量只反映主字体，
    // 中文 fallback 字形可能比主字体高出 1–2px，紧贴首行时会被画布上边缘裁切；同时给字形顶部
    // 留出抗锯齿像素，视觉更干净。块字符与框线仍铺满整个格高，无缝拼接不受影响。
    double glyphHeight = bounds.getHeight();
    cellHeight = Math.max(6, Math.ceil((glyphHeight > 0.5 ? glyphHeight : fontSize) - 0.01) + 4);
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

    // 整帧在同一把终端锁内读取并绘制，避免读取一半时后台又 feed 下一帧造成撕裂 / 行列错位。
    synchronized (terminal) {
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
    Runnable listener = frameDrawnListener;
    if (listener != null) {
      listener.run();
    }
  }

  private void drawRow(GraphicsContext g, VtCell[] cells, int slot, int cols, int absLine) {
    double y = slot * cellHeight;
    // 第一遍：背景按同色连续段合并并吸附整数逻辑像素。
    // JavaFX Canvas 的内部栅格倍率是 ceil(屏幕推荐缩放)（整数倍），逻辑坐标落在整数像素上时，
    // 无论系统是 100% / 125% / 150% / 200%，都会精确映射到 Canvas 像素网格，不会因半像素抗锯齿产生漂移。
    drawBackgroundRuns(g, cells, cols, y);
    drawSelectionRuns(g, cells, cols, absLine, y);
    // 第二遍：所有文字与图形在背景之上绘制，避免下一格背景盖住上一格粗体 / 宽字符边缘。
    for (int c = 0; c < cols; c++) {
      VtCell cell = cellAt(cells, c);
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
      boolean hasText = !cell.text().isEmpty() && !cell.text().isBlank();
      if (hasText && !attrs.hidden()) {
        Color textColor = attrs.dim() ? fg.deriveColor(0, 1, 1, 0.65) : fg;
        if (!drawSpecialGlyph(g, cell.text(), x, y, cw, cellHeight, textColor)) {
          g.setFont(fontFor(attrs));
          g.setFill(textColor);
          // 字形原点吸附逻辑像素：Canvas 只能走灰阶抗锯齿，半像素位置会让笔画上下 / 左右发虚。
          g.fillText(cell.text(), snap(x), snap(y + baselineOffset));
        }
      }
    }
    // 第三遍：下划线 / 删除线单独按格绘制并对齐像素。
    drawDecorations(g, cells, cols, y);
  }

  private static VtCell cellAt(VtCell[] cells, int col) {
    return col >= 0 && col < cells.length ? cells[col] : VtCell.EMPTY;
  }

  private Color effectiveBackground(VtCell cell) {
    TerminalAttributes attrs = cell.attributes();
    return attrs.inverse()
        ? palette.foreground(attrs.foreground())
        : palette.background(attrs.background());
  }

  private Color effectiveForeground(VtCell cell) {
    TerminalAttributes attrs = cell.attributes();
    return attrs.inverse()
        ? palette.background(attrs.background())
        : palette.foreground(attrs.foreground());
  }

  private void drawBackgroundRuns(GraphicsContext g, VtCell[] cells, int cols, double y) {
    Color defaultBg = palette.background();
    int c = 0;
    while (c < cols) {
      VtCell cell = cellAt(cells, c);
      int span = Math.max(1, cell.width());
      Color bg = effectiveBackground(cell);
      if (cell.width() == 0 || bg.equals(defaultBg)) {
        c += span;
        continue;
      }
      int start = c;
      c += span;
      while (c < cols) {
        VtCell next = cellAt(cells, c);
        if (next.width() == 0) {
          break;
        }
        if (!effectiveBackground(next).equals(bg)) {
          break;
        }
        c += Math.max(1, next.width());
      }
      fillSnapped(g, start * cellWidth, y, (c - start) * cellWidth, cellHeight, bg);
    }
  }

  private void drawSelectionRuns(GraphicsContext g, VtCell[] cells, int cols, int absLine,
                                 double y) {
    if (!hasSelection) {
      return;
    }
    int c = 0;
    while (c < cols) {
      VtCell cell = cellAt(cells, c);
      if (!isCellSelected(absLine, c, Math.max(1, cell.width()))) {
        c++;
        continue;
      }
      int start = c;
      c++;
      while (c < cols && isCellSelected(absLine, c,
          Math.max(1, cellAt(cells, c).width()))) {
        c++;
      }
      fillSnapped(g, start * cellWidth, y, (c - start) * cellWidth, cellHeight,
          palette.selection());
    }
  }

  private void drawDecorations(GraphicsContext g, VtCell[] cells, int cols, double y) {
    for (int c = 0; c < cols; c++) {
      VtCell cell = cellAt(cells, c);
      if (cell.width() == 0) {
        continue;
      }
      TerminalAttributes attrs = cell.attributes();
      if (!attrs.underline() && !attrs.strikethrough()) {
        continue;
      }
      double x = c * cellWidth;
      double cw = cellWidth * cell.width();
      Color fg = effectiveForeground(cell);
      if (attrs.underline()) {
        fillSnapped(g, x, y + cellHeight - 2, cw, 1, fg);
      }
      if (attrs.strikethrough()) {
        fillSnapped(g, x, y + cellHeight * 0.55, cw, 1, fg);
      }
    }
  }

  private static double snap(double value) {
    return Math.round(value);
  }

  private void fillSnapped(GraphicsContext g, double x, double y, double w, double h,
                           Color color) {
    if (w <= 0 || h <= 0) {
      return;
    }
    double x0 = snap(x);
    double x1 = snap(x + w);
    double y0 = snap(y);
    double y1 = snap(y + h);
    if (x1 - x0 < 1) {
      x1 = x0 + 1;
    }
    if (y1 - y0 < 1) {
      y1 = y0 + 1;
    }
    g.setFill(color);
    g.fillRect(x0, y0, x1 - x0, y1 - y0);
  }

  /**
   * 绘制块元素与框线字符；返回 true 表示已由矢量图元绘制，调用方不再走字体 glyph。
   * 这些字符依赖字体绘制时容易因字体留白 / hinting 出现格间裂缝，改用手工像素对齐图元。
   */
  private boolean drawSpecialGlyph(GraphicsContext g, String text, double x, double y,
                                   double cw, double ch, Color fg) {
    if (text == null || text.isEmpty() || text.codePointCount(0, text.length()) != 1) {
      return false;
    }
    int cp = text.codePointAt(0);
    if (cp >= 0x2580 && cp <= 0x259F) {
      drawBlockElement(g, cp, x, y, cw, ch, fg);
      return true;
    }
    if (cp >= 0x2500 && cp <= 0x257F) {
      return drawBoxDrawing(g, cp, x, y, cw, ch, fg);
    }
    return false;
  }

  private void drawBlockElement(GraphicsContext g, int cp, double x, double y,
                                double cw, double ch, Color fg) {
    if (cp == 0x2588) {
      fillSnapped(g, x, y, cw, ch, fg);
      return;
    }
    if (cp >= 0x2589 && cp <= 0x258F) {
      int eighths = 0x2590 - cp; // ▉=7/8 ... ▏=1/8
      fillSnapped(g, x, y, cw * eighths / 8.0, ch, fg);
      return;
    }
    if (cp == 0x2590) {
      fillSnapped(g, x + cw / 2.0, y, cw / 2.0, ch, fg);
      return;
    }
    if (cp == 0x2594) {
      fillSnapped(g, x, y, cw, ch / 8.0, fg);
      return;
    }
    if (cp == 0x2595) {
      fillSnapped(g, x + cw * 7.0 / 8.0, y, cw / 8.0, ch, fg);
      return;
    }
    if (cp == 0x2580) {
      fillSnapped(g, x, y, cw, ch / 2.0, fg);
      return;
    }
    if (cp >= 0x2581 && cp <= 0x2587) {
      int eighths = cp - 0x2580; // ▁=1/8 ... ▇=7/8
      fillSnapped(g, x, y + ch * (8 - eighths) / 8.0, cw, ch * eighths / 8.0, fg);
      return;
    }
    if (cp >= 0x2591 && cp <= 0x2593) {
      double alpha = (cp - 0x2590) * 0.25; // ░ 25% / ▒ 50% / ▓ 75%
      Color shade = new Color(fg.getRed(), fg.getGreen(), fg.getBlue(),
          Math.min(1.0, fg.getOpacity() * alpha));
      fillSnapped(g, x, y, cw, ch, shade);
      return;
    }
    int quadrants = switch (cp) {
      case 0x2596 -> 0b0100; // lower-left
      case 0x2597 -> 0b0001; // lower-right
      case 0x2598 -> 0b1000; // upper-left
      case 0x2599 -> 0b1101; // upper-left + lower-left + lower-right
      case 0x259A -> 0b1001; // upper-left + lower-right
      case 0x259B -> 0b1110; // upper-left + upper-right + lower-left
      case 0x259C -> 0b1011; // upper-left + upper-right + lower-right
      case 0x259D -> 0b0010; // upper-right
      case 0x259E -> 0b0110; // upper-right + lower-left
      case 0x259F -> 0b0111; // upper-right + lower-left + lower-right
      default -> 0;
    };
    if (quadrants == 0) {
      return;
    }
    double halfW = cw / 2.0;
    double halfH = ch / 2.0;
    // 四个位依次：TL / TR / BL / BR
    if ((quadrants & 0b1000) != 0) {
      fillSnapped(g, x, y, halfW, halfH, fg);
    }
    if ((quadrants & 0b0010) != 0) {
      fillSnapped(g, x + halfW, y, halfW, halfH, fg);
    }
    if ((quadrants & 0b0100) != 0) {
      fillSnapped(g, x, y + halfH, halfW, halfH, fg);
    }
    if ((quadrants & 0b0001) != 0) {
      fillSnapped(g, x + halfW, y + halfH, halfW, halfH, fg);
    }
  }

  private boolean drawBoxDrawing(GraphicsContext g, int cp, double x, double y,
                                 double cw, double ch, Color fg) {
    int up = 0;
    int down = 0;
    int left = 0;
    int right = 0;
    boolean rounded = false;
    switch (cp) {
      case 0x2500 -> { left = 1; right = 1; }
      case 0x2501 -> { left = 2; right = 2; }
      case 0x2502 -> { up = 1; down = 1; }
      case 0x2503 -> { up = 2; down = 2; }
      case 0x250C -> { down = 1; right = 1; }
      case 0x250D -> { down = 1; right = 2; }
      case 0x250E -> { down = 2; right = 1; }
      case 0x250F -> { down = 2; right = 2; }
      case 0x2510 -> { down = 1; left = 1; }
      case 0x2511 -> { down = 1; left = 2; }
      case 0x2512 -> { down = 2; left = 1; }
      case 0x2513 -> { down = 2; left = 2; }
      case 0x2514 -> { up = 1; right = 1; }
      case 0x2515 -> { up = 1; right = 2; }
      case 0x2516 -> { up = 2; right = 1; }
      case 0x2517 -> { up = 2; right = 2; }
      case 0x2518 -> { up = 1; left = 1; }
      case 0x2519 -> { up = 1; left = 2; }
      case 0x251A -> { up = 2; left = 1; }
      case 0x251B -> { up = 2; left = 2; }
      case 0x251C -> { up = 1; down = 1; right = 1; }
      case 0x2524 -> { up = 1; down = 1; left = 1; }
      case 0x252C -> { left = 1; right = 1; down = 1; }
      case 0x2534 -> { left = 1; right = 1; up = 1; }
      case 0x253C -> { up = 1; down = 1; left = 1; right = 1; }
      case 0x2523 -> { up = 2; down = 2; right = 2; }
      case 0x252B -> { up = 2; down = 2; left = 2; }
      case 0x2533 -> { left = 2; right = 2; down = 2; }
      case 0x253B -> { left = 2; right = 2; up = 2; }
      case 0x254B -> { up = 2; down = 2; left = 2; right = 2; }
      case 0x256D -> { down = 1; right = 1; rounded = true; }
      case 0x256E -> { down = 1; left = 1; rounded = true; }
      case 0x256F -> { up = 1; left = 1; rounded = true; }
      case 0x2570 -> { up = 1; right = 1; rounded = true; }
      // 半线（opencode 输入框底部用 ┃ 收尾的半截重竖线 ╹ U+2579 等），必须与完整框线共用同一像素列。
      case 0x2574 -> { left = 1; }
      case 0x2575 -> { up = 1; }
      case 0x2576 -> { right = 1; }
      case 0x2577 -> { down = 1; }
      case 0x2578 -> { left = 2; }
      case 0x2579 -> { up = 2; }
      case 0x257A -> { right = 2; }
      case 0x257B -> { down = 2; }
      case 0x257C -> { left = 1; right = 2; }
      case 0x257D -> { up = 1; down = 2; }
      case 0x257E -> { left = 2; right = 1; }
      case 0x257F -> { up = 2; down = 1; }
      default -> {
        return false;
      }
    }
    if (rounded) {
      drawRoundedCorner(g, up, down, left, right, x, y, cw, ch, fg);
    } else {
      double cx = x + cw / 2.0;
      double cy = y + ch / 2.0;
      if (left > 0) {
        drawHorizontalArm(g, x, cx, cy, left, fg);
      }
      if (right > 0) {
        drawHorizontalArm(g, cx, x + cw, cy, right, fg);
      }
      if (up > 0) {
        drawVerticalArm(g, cx, y, cy, up, fg);
      }
      if (down > 0) {
        drawVerticalArm(g, cx, cy, y + ch, down, fg);
      }
      // 横竖臂分别吸附后可能在转角中心留下 1px 缺口（尤其格宽为小数时横臂与竖臂落在不同像素侧）。
      // 用横 / 竖线带的实际交集补齐转角 / T 型 / 十字交点，保证无论粗细都能连通。
      if ((left > 0 || right > 0) && (up > 0 || down > 0)) {
        double hStyle = Math.max(left, right);
        double vStyle = Math.max(up, down);
        double hThickness = hStyle == 2 ? 2.0 : 1.0;
        double vThickness = vStyle == 2 ? 2.0 : 1.0;
        double[] vSpan = centeredSpan(cx, vThickness);
        double[] hSpan = centeredSpan(cy, hThickness);
        fillSnapped(g, vSpan[0], hSpan[0], vSpan[1] - vSpan[0], hSpan[1] - hSpan[0], fg);
      }
    }
    return true;
  }

  private void drawHorizontalArm(GraphicsContext g, double x0, double x1, double cy,
                                 int style, Color fg) {
    double thickness = style == 2 ? 2.0 : 1.0;
    fillSnapped(g, x0, cy - thickness / 2.0, x1 - x0, thickness, fg);
  }

  private void drawVerticalArm(GraphicsContext g, double cx, double y0, double y1,
                               int style, Color fg) {
    double thickness = style == 2 ? 2.0 : 1.0;
    fillSnapped(g, cx - thickness / 2.0, y0, thickness, y1 - y0, fg);
  }

  private void drawRoundedCorner(GraphicsContext g, int up, int down, int left, int right,
                                 double x, double y, double cw, double ch, Color fg) {
    double cxRaw = x + cw / 2.0;
    double cyRaw = y + ch / 2.0;
    double[] vSpan = centeredSpan(cxRaw, 1.0);
    double[] hSpan = centeredSpan(cyRaw, 1.0);
    double vx = (vSpan[0] + vSpan[1]) / 2.0;
    double hy = (hSpan[0] + hSpan[1]) / 2.0;
    double radius = Math.max(1.0, Math.min(3.5, Math.min(cw, ch) / 2.0 - 1.0));
    double lineWidth = 1.0;

    // 直臂沿用普通过框线的吸附矩形，保证与相邻的 │ / ─ 完全同列 / 同行。
    double startX;
    double startY;
    if (down > 0 && right > 0) {
      startY = snap(hy + radius);
      startX = snap(vx + radius);
      drawVerticalArm(g, cxRaw, startY, y + ch, 1, fg);
      drawHorizontalArm(g, startX, x + cw, cyRaw, 1, fg);
    } else if (down > 0 && left > 0) {
      startY = snap(hy + radius);
      startX = snap(vx - radius);
      drawVerticalArm(g, cxRaw, startY, y + ch, 1, fg);
      drawHorizontalArm(g, x, startX, cyRaw, 1, fg);
    } else if (up > 0 && left > 0) {
      startY = snap(hy - radius);
      startX = snap(vx - radius);
      drawVerticalArm(g, cxRaw, y, startY, 1, fg);
      drawHorizontalArm(g, x, startX, cyRaw, 1, fg);
    } else {
      startY = snap(hy - radius);
      startX = snap(vx + radius);
      drawVerticalArm(g, cxRaw, y, startY, 1, fg);
      drawHorizontalArm(g, startX, x + cw, cyRaw, 1, fg);
    }

    // 只描转角弧线，且以直臂实际吸附后的线中心为圆心，避免半像素偏移。
    g.save();
    g.setStroke(fg);
    g.setLineWidth(lineWidth);
    g.setLineCap(StrokeLineCap.BUTT);
    g.beginPath();
    g.moveTo(vx, startY);
    g.quadraticCurveTo(vx, hy, startX, hy);
    g.stroke();
    g.restore();
  }

  /** 与 fillSnapped 一致的居中线段吸附范围（返回整数像素对齐后的起止坐标）。 */
  private static double[] centeredSpan(double center, double thickness) {
    double a = snap(center - thickness / 2.0);
    double b = snap(center + thickness / 2.0);
    if (b - a < 1) {
      b = a + 1;
    }
    return new double[]{a, b};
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
      fillSnapped(g, x, y, 2, cellHeight, palette.cursor());
    } else if (underline) {
      fillSnapped(g, x, y + cellHeight - 2, cw, 2, palette.cursor());
    } else {
      fillSnapped(g, x, y, cw, cellHeight, palette.cursor());
      if (!cell.text().isEmpty() && !cell.text().isBlank()) {
        if (!drawSpecialGlyph(g, cell.text(), x, y, cw, cellHeight,
            palette.background())) {
          g.setFont(fontFor(cell.attributes()));
          g.setFill(palette.background());
          g.fillText(cell.text(), snap(x), snap(y + baselineOffset));
        }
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
    addEventHandler(KeyEvent.KEY_RELEASED, this::handleKeyReleased);
    setOnInputMethodTextChanged(this::handleInputMethodTextChanged);
    setInputMethodRequests(new InputMethodRequests() {
      @Override
      public Point2D getTextLocation(int offset) {
        return cursorScreenLocation();
      }

      @Override
      public int getLocationOffset(int x, int y) {
        return 0;
      }

      @Override
      public void cancelLatestCommittedText() {
      }

      @Override
      public String getSelectedText() {
        return hasSelection ? selectionText() : null;
      }
    });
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

  /** 输入法候选窗定位：返回终端光标单元格底部的屏幕坐标。 */
  private Point2D cursorScreenLocation() {
    Scene scene = getScene();
    Window window = scene == null ? null : scene.getWindow();
    if (scene == null || window == null) {
      return new Point2D(0, 0);
    }
    int rows = Math.max(1, terminal.rows());
    int cols = Math.max(1, terminal.cols());
    int row = Math.max(0, Math.min(rows - 1, terminal.cursorRow()));
    int col = Math.max(0, Math.min(cols - 1, terminal.cursorCol()));
    VtCell cell = terminal.cell(row, col);
    if (cell.width() == 0 && col > 0) {
      col--;
    }
    double localX = col * cellWidth;
    double localY = Math.min(getHeight(), (row + 1) * cellHeight);
    Point2D scenePoint = localToScene(localX, localY);
    if (scenePoint == null) {
      return new Point2D(0, 0);
    }
    return new Point2D(
        window.getX() + scene.getX() + scenePoint.getX(),
        window.getY() + scene.getY() + scenePoint.getY());
  }

  private void handleInputMethodTextChanged(InputMethodEvent event) {
    if (disposed) {
      event.consume();
      return;
    }
    String committed = event.getCommitted();
    if (committed != null && !committed.isEmpty()) {
      send(TerminalKeyEncoder.encodeText(committed));
      scrollOffset = 0;
    }
    // 组合中的预编辑文本由输入法候选窗展示，提交后再写入 PTY，避免把拼音拆成命令字符。
    event.consume();
  }

  private void handleKeyPressed(KeyEvent event) {
    if (disposed) {
      return;
    }
    KeyCode code = event.getCode();
    // 单独按下修饰键不产生任何终端输入：KeyCode.getChar() 会把 CONTROL/ALT 的虚拟键码
    // 当成控制字符（Ctrl=0x11 '^Q'、Alt=0x12 '^R'），不能在后续编码中回退到该值。
    if (code != null && code.isModifierKey()) {
      event.consume();
      return;
    }
    boolean ctrl = event.isControlDown();
    boolean alt = event.isAltDown();
    boolean shift = event.isShiftDown();
    boolean meta = event.isMetaDown();
    boolean modifierShortcut = ctrl || alt || meta;

    // 上一个被消费按键的抬起事件可能丢失（切窗 / 失焦）；新的非纯修饰键按下时解除旧的抑制。
    if (suppressedTypedCode != null && code != suppressedTypedCode
        && code != KeyCode.CONTROL && code != KeyCode.SHIFT
        && code != KeyCode.ALT && code != KeyCode.META) {
      suppressedTypedCode = null;
    }

    // 复制 / 粘贴快捷键：除 Ctrl 组合外兼容 macOS Cmd 与 Windows 终端习惯的 Ctrl+Insert / Shift+Insert。
    // 选区存在时也兼容 Alt / Ctrl+Alt 修饰（部分键盘布局或远程桌面会把 Ctrl 组合映射成 Ctrl+Alt）。
    if ((ctrl && shift && code == KeyCode.C) || (meta && code == KeyCode.C)
        || (modifierShortcut && code == KeyCode.C && (hasSelection || shift))
        || (ctrl && code == KeyCode.INSERT)
        // 有选区时把 Ctrl(+Shift/Alt)+R 也按复制处理：终端里 Ctrl+R 是 0x12 (^R)，
        // 用户选中命令后习惯性按它“复制”时不应把控制字符写进 Shell；无选区仍保留历史反向搜索。
        || (modifierShortcut && code == KeyCode.R && hasSelection)) {
      copySelection();
      suppressTyped(code);
      event.consume();
      return;
    }
    if ((ctrl && shift && code == KeyCode.V) || (meta && code == KeyCode.V)
        || (shift && code == KeyCode.INSERT) || (ctrl && code == KeyCode.V)) {
      pasteClipboard();
      suppressTyped(code);
      event.consume();
      return;
    }

    TerminalKeyEncoder.Key key = mapKey(code);
    if (key != null) {
      send(TerminalKeyEncoder.encodeKey(key, ctrl, alt, shift, terminal.applicationCursorKeys()));
      suppressTyped(code);
      event.consume();
      return;
    }

    if (ctrl || alt) {
      // Ctrl+Alt 组合在 Windows / PowerShell 下会被当成带 Meta 前缀的控制字符，PSReadLine 把
      // ^Q / ^R 当作字面量写进命令行；这里直接吞掉，不向 PTY 发送，避免误触控制字符。
      if (ctrl && alt) {
        suppressTyped(code);
        event.consume();
        return;
      }
      char ch = modifierChar(event);
      if (ch != 0) {
        send(TerminalKeyEncoder.encodeChar(ch, ctrl, alt));
        suppressTyped(code);
        event.consume();
      }
    }
  }

  /** 记录已在 KEY_PRESSED 中处理的按键，吞掉它在抬起前补发的所有 KEY_TYPED。 */
  private void suppressTyped(KeyCode code) {
    suppressedTypedCode = code;
  }

  private void handleKeyReleased(KeyEvent event) {
    if (suppressedTypedCode != null && event.getCode() == suppressedTypedCode) {
      suppressedTypedCode = null;
    }
  }

  private void handleKeyTyped(KeyEvent event) {
    if (disposed) {
      return;
    }
    if (suppressedTypedCode != null) {
      // 该按键的输入已在 KEY_PRESSED 中处理，抬起前所有补发的 typed 都吞掉（可能不止一次）。
      event.consume();
      return;
    }
    if (event.isControlDown() || event.isAltDown() || event.isMetaDown()) {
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
    if (code == null || code.isModifierKey()) {
      return 0;
    }
    if (code == KeyCode.SPACE) {
      return ' ';
    }
    String base = code.getChar();
    if (base != null && base.length() == 1) {
      char ch = base.charAt(0);
      if (Character.isISOControl(ch)) {
        // 部分无文本按键（如控制键）会把虚拟键码作为 getChar() 返回，不能当输入发送。
        return 0;
      }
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
    int before = scrollOffset;
    scrollBy(delta > 0 ? lines : -lines);
    // 终端自身到达滚动边界（例如登录 TUI 没有回滚历史）时不要吞掉滚轮事件，
    // 让外层 ScrollPane 继续滚动；否则弹窗里的滚动条无法用滚轮驱动。
    if (scrollOffset != before) {
      event.consume();
    }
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