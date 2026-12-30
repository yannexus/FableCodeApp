package com.fablecode.terminal.ui;

import com.fablecode.settings.AppSettings;
import com.fablecode.ui.font.FontCatalog;
import com.fablecode.terminal.pty.PtySession;
import com.fablecode.terminal.vt.TerminalColor;
import com.fablecode.terminal.vt.VtTerminal;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.geometry.Point2D;
import javafx.scene.input.InputMethodEvent;
import javafx.scene.input.InputMethodRequests;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JavaFX Canvas 终端视图与 PTY 会话视图测试（P3）。
 */
class TerminalCanvasTest {

  @BeforeAll
  static void startFx() throws Exception {
    FutureTask<Void> ready = new FutureTask<>(() -> null);
    try {
      Platform.startup(ready);
    } catch (IllegalStateException alreadyStarted) {
      Platform.runLater(ready);
    }
    ready.get(15, TimeUnit.SECONDS);
  }

  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(20, TimeUnit.SECONDS);
  }

  private static <T> T fxGet(Supplier<T> supplier) throws Exception {
    AtomicReference<T> ref = new AtomicReference<>();
    fx(() -> ref.set(supplier.get()));
    return ref.get();
  }

  private static void waitFor(String what, BooleanSupplier condition) throws Exception {
    long deadline = System.currentTimeMillis() + 8000;
    while (System.currentTimeMillis() < deadline) {
      if (fxGet(condition::getAsBoolean)) {
        return;
      }
      Thread.sleep(40);
    }
    assertTrue(fxGet(condition::getAsBoolean), "等待超时：" + what);
  }

  private static void fireKey(TerminalCanvas canvas, javafx.event.EventType<KeyEvent> type,
                              String character, String text, KeyCode code,
                              boolean shift, boolean ctrl, boolean alt) {
    Event.fireEvent(canvas, new KeyEvent(type, character, text, code, shift, ctrl, alt, false));
  }

  /** 带 Meta（macOS Cmd）修饰的按键事件。 */
  private static void fireKeyWithMeta(TerminalCanvas canvas,
                                      javafx.event.EventType<KeyEvent> type,
                                      String character, String text, KeyCode code,
                                      boolean shift, boolean ctrl, boolean alt, boolean meta) {
    Event.fireEvent(canvas, new KeyEvent(type, character, text, code, shift, ctrl, alt, meta));
  }

  /** 旧配置里保存的比例字体（如微软雅黑）不能继续按固定格宽绘制，自动回退默认等宽字体。 */
  @Test
  void proportionalFontFallsBackToMonospace() throws Exception {
    AtomicReference<TerminalCanvas> canvasRef = new AtomicReference<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(80, 24);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setFont("Microsoft YaHei", 13);
      canvasRef.set(canvas);
    });
    TerminalCanvas canvas = canvasRef.get();
    String actual = fxGet(canvas::fontFamily);
    assertNotEquals("Microsoft YaHei", actual, "微软雅黑不能作为终端固定格宽字体");
    assertTrue(FontCatalog.isMonospace(actual), "回退后必须是等宽字体：" + actual);
    double cellWidth = fxGet(canvas::cellWidth);
    assertTrue(cellWidth > 4 && cellWidth < 16, "13px 等宽字体格宽不应夸张：" + cellWidth);
  }

  @Test
  void layoutComputesGridNotifiesResizeAndFontChangeRecalculates() throws Exception {
    AtomicReference<TerminalCanvas> canvasRef = new AtomicReference<>();
    AtomicReference<VtTerminal> terminalRef = new AtomicReference<>();
    List<String> resizeCalls = new CopyOnWriteArrayList<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(100, 30);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setResizeHandler((cols, rows) -> resizeCalls.add(cols + "x" + rows));
      canvas.resize(600, 300);
      canvas.layout();
      canvasRef.set(canvas);
      terminalRef.set(terminal);
    });
    TerminalCanvas canvas = canvasRef.get();
    VtTerminal terminal = terminalRef.get();
    int cols = fxGet(terminal::cols);
    int rows = fxGet(terminal::rows);
    assertTrue(cols > 10, "列数应大于 10：" + cols);
    assertTrue(rows > 5, "行数应大于 5：" + rows);
    assertEquals(cols + "x" + rows, resizeCalls.get(resizeCalls.size() - 1));
    assertEquals(canvas.getWidth(), fxGet(() -> canvas.getWidth()));

    fx(() -> {
      canvas.setFont("JetBrains Mono", 28);
      canvas.resize(600, 300);
      canvas.layout();
    });
    int colsAfter = fxGet(terminal::cols);
    assertTrue(colsAfter < cols, "字体变大后列数应减少：" + cols + " -> " + colsAfter);
    assertEquals(colsAfter + "x" + fxGet(terminal::rows),
        resizeCalls.get(resizeCalls.size() - 1));
  }

  @Test
  void rendersColoredWideInverseAndCursorToImage() throws Exception {
    AtomicReference<WritableImage> imageRef = new AtomicReference<>();
    AtomicReference<Color> backgroundRef = new AtomicReference<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(80, 20);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      StackPane root = new StackPane(canvas);
      Scene scene = new Scene(root, 640, 320);
      root.applyCss();
      root.layout();
      terminal.feedText("\u001b[31mRED\u001b[0m 中文 \u001b[1;44mBOLD\u001b[0m \u001b[7mINV\u001b[0m");
      canvas.redrawNow();
      root.applyCss();
      root.layout();
      canvas.redrawNow();
      WritableImage image = new WritableImage(640, 320);
      SnapshotParameters parameters = new SnapshotParameters();
      root.snapshot(parameters, image);
      imageRef.set(image);
      backgroundRef.set(canvas.palette().background());
    });
    WritableImage image = imageRef.get();
    assertTrue(image != null && image.getWidth() == 640 && image.getHeight() == 320);
    PixelReader reader = image.getPixelReader();
    Color background = backgroundRef.get();
    int nonBackground = 0;
    int redish = 0;
    int blueish = 0;
    for (int y = 0; y < 100; y += 2) {
      for (int x = 0; x < 400; x += 2) {
        Color color = reader.getColor(x, y);
        if (!color.equals(background)) {
          nonBackground++;
          if (color.getRed() > color.getGreen() + 0.15 && color.getRed() > color.getBlue() + 0.15) {
            redish++;
          }
          if (color.getBlue() > color.getRed() + 0.15) {
            blueish++;
          }
        }
      }
    }
    assertTrue(nonBackground > 100, "应绘制出文字 / 背景，非背景像素=" + nonBackground);
    assertTrue(redish > 0, "应出现 SGR 31 红色像素");
    assertTrue(blueish > 0, "应出现背景 / 反显蓝色像素");
    assertNotEquals(Color.TRANSPARENT, background);
  }

  @Test
  void blockAndBoxGlyphsFillCellsWithoutSeams() throws Exception {
    AtomicReference<WritableImage> imageRef = new AtomicReference<>();
    AtomicReference<Color> backgroundRef = new AtomicReference<>();
    AtomicReference<Color> foregroundRef = new AtomicReference<>();
    double[] grid = new double[4];
    fx(() -> {
      VtTerminal terminal = new VtTerminal(8, 3);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setFont("Consolas", 14);
      double cw = canvas.cellWidth();
      double ch = canvas.cellHeight();
      double w = cw * 8;
      double h = ch * 3;
      StackPane root = new StackPane(canvas);
      root.setPrefSize(w, h);
      root.setMinSize(w, h);
      root.setMaxSize(w, h);
      Scene scene = new Scene(root, w, h);
      root.applyCss();
      root.layout();
      terminal.feedText("\u001b[?25l");
      terminal.feedText("████████\r\n");
      terminal.feedText("┌──────┐\r\n");
      terminal.feedText("└──────┘");
      canvas.redrawNow();
      WritableImage image = new WritableImage((int) Math.round(w), (int) Math.round(h));
      root.snapshot(new SnapshotParameters(), image);
      imageRef.set(image);
      backgroundRef.set(canvas.palette().background());
      foregroundRef.set(canvas.palette().foreground(TerminalColor.defaultColor()));
      grid[0] = cw;
      grid[1] = ch;
      grid[2] = w;
      grid[3] = h;
    });
    WritableImage image = imageRef.get();
    PixelReader reader = image.getPixelReader();
    Color background = backgroundRef.get();
    Color foreground = foregroundRef.get();
    int cw = (int) Math.round(grid[0]);
    int ch = (int) Math.round(grid[1]);
    int w = (int) Math.round(grid[2]);
    assertTrue(image != null && image.getWidth() >= w && image.getHeight() >= ch * 3);
    // 第一行全是全块字符 █：每一列像素都必须是前景色，不能出现格间背景缝或半透明混色缝。
    int badBlockPixels = 0;
    for (int y = 0; y < ch; y++) {
      for (int x = 0; x < w; x++) {
        if (!foreground.equals(reader.getColor(x, y))) {
          badBlockPixels++;
        }
      }
    }
    assertEquals(0, badBlockPixels, "全块字符应无缝铺满整行单元格");

    // 第二行中间的 ─ 横线应连续穿过所有中间单元格，不能在格边界断开。
    int lineY = ch + ch / 2;
    int gapPixels = 0;
    for (int x = cw; x < w - cw; x++) {
      if (background.equals(reader.getColor(x, lineY))) {
        gapPixels++;
      }
    }
    assertEquals(0, gapPixels, "框线横线在格边界不应断开");

    // 左边 ┌ / └ 的竖线应经过行边界连成一条，不能缺竖臂或跑到别的列。
    int columnX = (int) Math.floor(grid[0] / 2.0);
    int verticalGaps = 0;
    for (int y = ch + ch / 2; y < 2 * ch + ch / 2; y++) {
      if (background.equals(reader.getColor(columnX, y))) {
        verticalGaps++;
      }
    }
    assertEquals(0, verticalGaps, "框线竖线在行边界不应断开");
  }

  @Test
  void roundedCornerStemsAlignWithStraightBoxLines() throws Exception {
    AtomicReference<WritableImage> imageRef = new AtomicReference<>();
    AtomicReference<Color> backgroundRef = new AtomicReference<>();
    AtomicReference<Color> foregroundRef = new AtomicReference<>();
    double[] grid = new double[2];
    fx(() -> {
      VtTerminal terminal = new VtTerminal(5, 3);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setFont("Consolas", 14);
      double cw = canvas.cellWidth();
      double ch = canvas.cellHeight();
      double w = cw * 5;
      double h = ch * 3;
      StackPane root = new StackPane(canvas);
      root.setPrefSize(w, h);
      root.setMinSize(w, h);
      root.setMaxSize(w, h);
      new Scene(root, w, h);
      root.applyCss();
      root.layout();
      terminal.feedText("\u001b[?25l");
      terminal.feedText("╭───╮\r\n│   │\r\n╰───╯");
      canvas.redrawNow();
      WritableImage image = new WritableImage((int) Math.round(w), (int) Math.round(h));
      root.snapshot(new SnapshotParameters(), image);
      imageRef.set(image);
      backgroundRef.set(canvas.palette().background());
      foregroundRef.set(canvas.palette().foreground(TerminalColor.defaultColor()));
      grid[0] = cw;
      grid[1] = ch;
    });
    WritableImage image = imageRef.get();
    PixelReader reader = image.getPixelReader();
    Color background = backgroundRef.get();
    Color foreground = foregroundRef.get();
    int cw = (int) Math.floor(grid[0]);
    int ch = (int) Math.round(grid[1]);
    int columnX = (int) Math.floor(grid[0] / 2.0);
    int lineY = (int) Math.floor(grid[1] / 2.0);

    // 中间行直竖线与圆角上下竖臂必须落在同一像素列、且是实心前景色（不能半像素抗锯齿偏移）。
    for (int y = ch + 1; y < 2 * ch - 1; y++) {
      assertEquals(foreground, reader.getColor(columnX, y), "直竖线像素不实心 y=" + y);
    }
    for (int y = ch - 4; y < ch; y++) {
      assertEquals(foreground, reader.getColor(columnX, y), "上圆角竖臂错位 y=" + y);
    }
    for (int y = 2 * ch; y < 2 * ch + 4; y++) {
      assertEquals(foreground, reader.getColor(columnX, y), "下圆角竖臂错位 y=" + y);
    }
    // 横线在中间直段必须实心且不断开。
    for (int x = cw + 1; x < (int) Math.floor(grid[0] * 4) - 1; x++) {
      assertEquals(foreground, reader.getColor(x, lineY), "横线像素不实心 x=" + x);
      assertFalse(background.equals(reader.getColor(x, lineY)));
    }
  }

  @Test
  void verticalBoxLinesStayPixelAlignedWithFractionalCellWidth() throws Exception {
    // Consolas 在不同字号下的 advance 常是小数（如 14 号约 7.7px）。框线必须吸附到整数逻辑像素，
    // 才能命中 JavaFX Canvas 的整数内部栅格倍率；逐像素检查每一列竖线在所有行都落在同一像素区间。
    double[] sizes = {12.0, 13.0, 14.0, 15.0, 16.0, 17.0};
    for (double size : sizes) {
      AtomicReference<WritableImage> imageRef = new AtomicReference<>();
      AtomicReference<Color> backgroundRef = new AtomicReference<>();
      AtomicReference<Color> foregroundRef = new AtomicReference<>();
      double[] metrics = new double[3];
      StringBuilder lines = new StringBuilder();
      for (int row = 0; row < 6; row++) {
        if (row > 0) {
          lines.append("\r\n");
        }
        lines.append("│  │  │  │  ");
      }
      fx(() -> {
        VtTerminal terminal = new VtTerminal(12, 6);
        TerminalCanvas canvas = new TerminalCanvas(terminal);
        canvas.setFont("Consolas", size);
        double cw = canvas.cellWidth();
        double ch = canvas.cellHeight();
        double w = cw * 12;
        double h = ch * 6;
        StackPane root = new StackPane(canvas);
        root.setPrefSize(w, h);
        root.setMinSize(w, h);
        root.setMaxSize(w, h);
        new Scene(root, w, h);
        root.applyCss();
        root.layout();
        terminal.feedText("\u001b[?25l");
        terminal.feedText(lines.toString());
        canvas.redrawNow();
        WritableImage image = new WritableImage(
            (int) Math.ceil(w), (int) Math.ceil(h));
        root.snapshot(new SnapshotParameters(), image);
        imageRef.set(image);
        backgroundRef.set(canvas.palette().background());
        foregroundRef.set(canvas.palette().foreground(TerminalColor.defaultColor()));
        metrics[0] = cw;
        metrics[1] = ch;
        metrics[2] = size;
      });
      WritableImage image = imageRef.get();
      PixelReader reader = image.getPixelReader();
      Color background = backgroundRef.get();
      Color foreground = foregroundRef.get();
      double cw = metrics[0];
      double ch = metrics[1];
      int[] columns = {0, 3, 6, 9};
      for (int slot = 0; slot < 6; slot++) {
        int y0 = (int) Math.round(slot * ch) + 2;
        int y1 = (int) Math.round((slot + 1) * ch) - 2;
        for (int col : columns) {
          double cx = (col + 0.5) * cw;
          int a = (int) Math.round(cx - 0.5);
          int b = (int) Math.round(cx + 0.5);
          if (b - a < 1) {
            b = a + 1;
          }
          for (int y = y0; y <= y1; y++) {
            for (int x = Math.max(0, a - 2); x <= Math.min(image.getWidth() - 1, b + 2); x++) {
              Color color = reader.getColor(x, y);
              if (x >= a && x < b) {
                assertEquals(foreground, color,
                    "fontSize=" + metrics[2] + " row=" + slot + " col=" + col
                        + " x=" + x + " y=" + y + " 竖线应为实心前景");
              } else {
                assertEquals(background, color,
                    "fontSize=" + metrics[2] + " row=" + slot + " col=" + col
                        + " x=" + x + " y=" + y + " 竖画漂移/抗锯齿溢出");
              }
            }
          }
        }
      }
    }
  }

  @Test
  void heavyVerticalHalfLineAtBottomAlignsWithFullHeavyBorder() throws Exception {
    // opencode 输入框左侧是 ┃（U+2503）重竖线，底部最后一行用 ╹（U+2579，上半格重竖线）+ ▀ 收尾。
    // 半线必须走矢量绘制，并与上方 ┃ 落在同一整数像素列；回退字体 glyph 会因字宽 / 抗锯齿导致错位与模糊。
    AtomicReference<WritableImage> imageRef = new AtomicReference<>();
    AtomicReference<Color> backgroundRef = new AtomicReference<>();
    AtomicReference<Color> foregroundRef = new AtomicReference<>();
    double[] grid = new double[2];
    fx(() -> {
      VtTerminal terminal = new VtTerminal(4, 4);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setFont("Consolas", 14);
      double cw = canvas.cellWidth();
      double ch = canvas.cellHeight();
      double w = cw * 4;
      double h = ch * 4;
      StackPane root = new StackPane(canvas);
      root.setPrefSize(w, h);
      root.setMinSize(w, h);
      root.setMaxSize(w, h);
      new Scene(root, w, h);
      root.applyCss();
      root.layout();
      terminal.feedText("\u001b[?25l");
      terminal.feedText("┃   \r\n┃   \r\n┃   \r\n╹   ");
      canvas.redrawNow();
      WritableImage image = new WritableImage(
          (int) Math.ceil(w), (int) Math.ceil(h));
      root.snapshot(new SnapshotParameters(), image);
      imageRef.set(image);
      backgroundRef.set(canvas.palette().background());
      foregroundRef.set(canvas.palette().foreground(TerminalColor.defaultColor()));
      grid[0] = cw;
      grid[1] = ch;
    });
    WritableImage image = imageRef.get();
    PixelReader reader = image.getPixelReader();
    Color background = backgroundRef.get();
    Color foreground = foregroundRef.get();
    double cw = grid[0];
    double ch = grid[1];
    double cx = 0.5 * cw;
    int a = (int) Math.round(cx - 1.0);
    int b = (int) Math.round(cx + 1.0);
    if (b - a < 2) {
      b = a + 2;
    }
    int chInt = (int) Math.round(ch);
    int halfEnd = (int) Math.round(ch / 2.0);

    for (int slot = 0; slot < 3; slot++) {
      int y0 = slot * chInt;
      int y1 = y0 + chInt;
      for (int y = y0; y < y1; y++) {
        for (int x = Math.max(0, a - 2); x <= b + 2; x++) {
          Color color = reader.getColor(x, y);
          if (x >= a && x < b) {
            assertEquals(foreground, color, "┃ row=" + slot + " x=" + x + " y=" + y);
          } else {
            assertEquals(background, color,
                "┃ 边缘漂移 row=" + slot + " x=" + x + " y=" + y);
          }
        }
      }
    }
    int bottomRow = 3 * chInt;
    // ╹ 只占上半格，且横向像素区间与上方 ┃ 完全一致。
    for (int y = bottomRow; y < bottomRow + chInt; y++) {
      for (int x = Math.max(0, a - 2); x <= b + 2; x++) {
        Color color = reader.getColor(x, y);
        boolean inTopHalf = y < bottomRow + halfEnd;
        boolean inLine = x >= a && x < b;
        if (inTopHalf && inLine) {
          assertEquals(foreground, color, "╹ 竖线错位/模糊 x=" + x + " y=" + y);
        } else if (!inLine) {
          assertEquals(background, color,
              "╹ 两侧出现字体抗锯齿溢出 x=" + x + " y=" + y);
        } else {
          assertEquals(background, color,
              "╹ 下半格不应有竖线 x=" + x + " y=" + y);
        }
      }
    }
  }

  @Test
  void backgroundRedrawCoalescesSplitInitialTuiFrame() throws Exception {
    AtomicReference<TerminalCanvas> canvasRef = new AtomicReference<>();
    AtomicReference<VtTerminal> terminalRef = new AtomicReference<>();
    AtomicInteger draws = new AtomicInteger();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(20, 3);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setFont("Consolas", 14);
      double w = canvas.cellWidth() * 20;
      double h = canvas.cellHeight() * 3;
      StackPane root = new StackPane(canvas);
      root.setPrefSize(w, h);
      root.setMinSize(w, h);
      root.setMaxSize(w, h);
      new Scene(root, w, h);
      root.applyCss();
      root.layout();
      terminal.feedText("\u001b[?25l");
      canvas.redrawNow();
      canvas.setFrameDrawnListenerForTest(draws::incrementAndGet);
      draws.set(0);
      canvasRef.set(canvas);
      terminalRef.set(terminal);
    });
    TerminalCanvas canvas = canvasRef.get();
    VtTerminal terminal = terminalRef.get();
    CountDownLatch partialSent = new CountDownLatch(1);
    CountDownLatch releaseFull = new CountDownLatch(1);
    Thread producer = new Thread(() -> {
      try {
        terminal.feedText("PARTIAL");
        canvas.requestRedraw();
        partialSent.countDown();
        releaseFull.await(2, TimeUnit.SECONDS);
        terminal.feedText("\r\nFULL");
        canvas.requestRedraw();
      } catch (InterruptedException ignored) {
        Thread.currentThread().interrupt();
      }
    }, "terminal-split-frame-test");
    producer.start();
    assertTrue(partialSent.await(2, TimeUnit.SECONDS), "半帧未发送");
    assertEquals(0, draws.get(), "后台半帧不应立即上屏，应等待后续输出合并");
    releaseFull.countDown();
    producer.join(3000);
    waitFor("合并后的整帧重绘", () -> draws.get() > 0);
    assertEquals(1, draws.get(), "两包输出应合并为一次重绘");
  }

  @Test
  void boxJunctionsStayConnectedAcrossRowsAndColumns() throws Exception {
    AtomicReference<WritableImage> imageRef = new AtomicReference<>();
    AtomicReference<Color> backgroundRef = new AtomicReference<>();
    AtomicReference<Color> foregroundRef = new AtomicReference<>();
    double[] grid = new double[2];
    fx(() -> {
      VtTerminal terminal = new VtTerminal(9, 5);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setFont("Consolas", 14);
      double cw = canvas.cellWidth();
      double ch = canvas.cellHeight();
      double w = cw * 9;
      double h = ch * 5;
      StackPane root = new StackPane(canvas);
      root.setPrefSize(w, h);
      root.setMinSize(w, h);
      root.setMaxSize(w, h);
      new Scene(root, w, h);
      root.applyCss();
      root.layout();
      terminal.feedText("\u001b[?25l");
      terminal.feedText("┌───┬───┐\r\n│   │   │\r\n├───┼───┤\r\n│   │   │\r\n└───┴───┘");
      canvas.redrawNow();
      WritableImage image = new WritableImage(
          (int) Math.ceil(w), (int) Math.ceil(h));
      root.snapshot(new SnapshotParameters(), image);
      imageRef.set(image);
      backgroundRef.set(canvas.palette().background());
      foregroundRef.set(canvas.palette().foreground(TerminalColor.defaultColor()));
      grid[0] = cw;
      grid[1] = ch;
    });
    WritableImage image = imageRef.get();
    PixelReader reader = image.getPixelReader();
    Color background = backgroundRef.get();
    Color foreground = foregroundRef.get();
    double cw = grid[0];
    double ch = grid[1];
    int h = (int) Math.round(ch * 5);

    // 三条竖线在框体覆盖的整段高度（首行中心 → 末行中心）都必须落在同一整数像素区间。
    int verticalFrom = (int) Math.round(ch * 0.5);
    int verticalTo = (int) Math.round(h - ch * 0.5);
    for (int col : new int[]{0, 4, 8}) {
      double cx = (col + 0.5) * cw;
      int a = (int) Math.round(cx - 0.5);
      int b = (int) Math.round(cx + 0.5);
      if (b - a < 1) {
        b = a + 1;
      }
      for (int y = verticalFrom; y < verticalTo; y++) {
        for (int x = a; x < b; x++) {
          assertEquals(foreground, reader.getColor(x, y),
              "col=" + col + " x=" + x + " y=" + y + " 竖线断开或偏移");
        }
      }
      // 没有横线的行（第 1 / 3 行）检查竖线两侧不能出现抗锯齿溢出。
      for (int slot : new int[]{1, 3}) {
        int y0 = (int) Math.round(slot * ch) + 1;
        int y1 = (int) Math.round((slot + 1) * ch) - 1;
        for (int y = y0; y < y1; y++) {
          for (int x = Math.max(0, a - 2); x <= Math.min(image.getWidth() - 1, b + 2); x++) {
            if (x < a || x >= b) {
              assertEquals(background, reader.getColor(x, y),
                  "col=" + col + " x=" + x + " y=" + y + " 竖线两侧出现漂移溢出");
            }
          }
        }
      }
    }

    // 顶 / 中 / 底三条横线必须在框体全宽上连续（含 ┬ / ┼ / ┴ 交点），不能断一格。
    int firstCol = (int) Math.round((0.5) * cw - 0.5);
    int lastCol = (int) Math.round((8.5) * cw + 0.5);
    for (int slot : new int[]{0, 2, 4}) {
      double cy = (slot + 0.5) * ch;
      int a = (int) Math.round(cy - 0.5);
      int b = (int) Math.round(cy + 0.5);
      if (b - a < 1) {
        b = a + 1;
      }
      for (int y = a; y < b; y++) {
        for (int x = firstCol; x < lastCol; x++) {
          assertEquals(foreground, reader.getColor(x, y),
              "slot=" + slot + " x=" + x + " y=" + y + " 横线在交点/格边界断开");
        }
      }
    }
  }

  @Test
  void keyboardEncodesSpecialKeysModifiersAndText() throws Exception {
    ByteArrayOutputStream sent = new ByteArrayOutputStream();
    AtomicReference<TerminalCanvas> canvasRef = new AtomicReference<>();
    AtomicReference<VtTerminal> terminalRef = new AtomicReference<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(40, 10);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setInputHandler(bytes -> {
        try {
          sent.write(bytes);
        } catch (IOException ignored) {
        }
      });
      canvasRef.set(canvas);
      terminalRef.set(terminal);
    });
    TerminalCanvas canvas = canvasRef.get();

    fx(() -> fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
        false, false, false));
    assertEquals("\r", sent.toString(StandardCharsets.UTF_8));
    sent.reset();

    fx(() -> fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.UP,
        false, false, false));
    assertEquals("\u001b[A", sent.toString(StandardCharsets.UTF_8));
    sent.reset();

    fx(() -> terminalRef.get().feedText("\u001b[?1h"));
    fx(() -> fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.UP,
        false, false, false));
    assertEquals("\u001bOA", sent.toString(StandardCharsets.UTF_8));
    sent.reset();

    fx(() -> fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.TAB,
        true, false, false));
    assertEquals("\u001b[Z", sent.toString(StandardCharsets.UTF_8));
    sent.reset();

    fx(() -> fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.C,
        false, true, false));
    assertEquals(List.of((byte) 0x03), List.of(sent.toByteArray()[0]));
    assertEquals(1, sent.size());
    sent.reset();

    fx(() -> fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.A,
        false, false, true));
    assertEquals("\u001ba", sent.toString(StandardCharsets.UTF_8));
    fx(() -> fireKey(canvas, KeyEvent.KEY_RELEASED, "", "", KeyCode.A,
        false, false, true));
    sent.reset();

    fx(() -> fireKey(canvas, KeyEvent.KEY_TYPED, "x", "", KeyCode.UNDEFINED,
        false, false, false));
    assertEquals("x", sent.toString(StandardCharsets.UTF_8));
    sent.reset();

    fx(() -> fireKey(canvas, KeyEvent.KEY_TYPED, "\r", "", KeyCode.ENTER,
        false, false, false));
    assertEquals("", sent.toString(StandardCharsets.UTF_8));
  }

  /** 复制快捷键消费按键本身：不向 PTY 写任何字节，补发的 KEY_TYPED 也不漏字符。 */
  @Test
  void copyShortcutsDoNotLeakKeysToTerminal() throws Exception {
    ByteArrayOutputStream sent = new ByteArrayOutputStream();
    AtomicReference<TerminalCanvas> canvasRef = new AtomicReference<>();
    AtomicReference<VtTerminal> terminalRef = new AtomicReference<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(40, 8);
      terminal.feedText("echo copy-me");
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setInputHandler(bytes -> {
        try {
          sent.write(bytes);
        } catch (IOException ignored) {
        }
      });
      canvas.selectAll();
      canvasRef.set(canvas);
      terminalRef.set(terminal);
    });
    TerminalCanvas canvas = canvasRef.get();

    // Ctrl+Shift+C：复制后平台/输入法补发的 KEY_TYPED（即使修饰位丢失）必须被吞掉。
    fx(() -> {
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.C, true, true, false);
      fireKey(canvas, KeyEvent.KEY_TYPED, "c", "c", KeyCode.UNDEFINED, false, false, false);
      fireKey(canvas, KeyEvent.KEY_RELEASED, "", "", KeyCode.C, true, true, false);
    });
    assertEquals("", sent.toString(StandardCharsets.UTF_8), "Ctrl+Shift+C 不应向终端输入任何字符");

    // Ctrl+C / Ctrl+Insert / Cmd+C 有选区时也是纯复制。
    KeyCode[] copyCodes = {KeyCode.C, KeyCode.INSERT, KeyCode.C};
    boolean[][] copyModifiers = {
        {false, true, false, false},  // Ctrl+C
        {false, true, false, false},  // Ctrl+Insert
        {false, false, false, true}}; // Meta+C
    for (int i = 0; i < copyCodes.length; i++) {
      KeyCode code = copyCodes[i];
      boolean shift = copyModifiers[i][0];
      boolean ctrl = copyModifiers[i][1];
      boolean alt = copyModifiers[i][2];
      boolean meta = copyModifiers[i][3];
      sent.reset();
      fx(() -> {
        fireKeyWithMeta(canvas, KeyEvent.KEY_PRESSED, "", "", code, shift, ctrl, alt, meta);
        fireKeyWithMeta(canvas, KeyEvent.KEY_RELEASED, "", "", code, shift, ctrl, alt, meta);
      });
      assertEquals(0, sent.size(), "复制快捷键不应把按键写给 PTY");
    }

    // 有选区时 Ctrl+R 按复制处理，不再写入 0x12 (^R)。
    sent.reset();
    fx(() -> {
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.R, false, true, false);
      fireKey(canvas, KeyEvent.KEY_RELEASED, "", "", KeyCode.R, false, true, false);
    });
    assertEquals(0, sent.size(), "选区存在时 Ctrl+R 不应写入 ^R");

    // 无选区时 Ctrl+R 仍是终端历史反向搜索（0x12），且抬起前补发的多次 typed 都不能漏字符。
    sent.reset();
    fx(canvas::clearSelection);
    fx(() -> {
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.R, false, true, false);
      fireKey(canvas, KeyEvent.KEY_TYPED, "r", "r", KeyCode.UNDEFINED, false, false, false);
      fireKey(canvas, KeyEvent.KEY_TYPED, "\u0012", "\u0012", KeyCode.UNDEFINED, false, false, false);
      fireKey(canvas, KeyEvent.KEY_RELEASED, "", "", KeyCode.R, false, true, false);
    });
    assertEquals(1, sent.size());
    assertEquals(0x12, sent.toByteArray()[0] & 0xff, "无选区 Ctrl+R 仍发送历史搜索控制字符");

    // Ctrl+Alt 组合不发送控制字符：Windows 下会被 PowerShell 渲染为字面量 ^Q / ^R。
    for (KeyCode code : new KeyCode[]{KeyCode.Q, KeyCode.R}) {
      sent.reset();
      fx(() -> {
        fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", code, false, true, true);
        fireKey(canvas, KeyEvent.KEY_TYPED, "", "", KeyCode.UNDEFINED, false, false, false);
        fireKey(canvas, KeyEvent.KEY_RELEASED, "", "", code, false, true, true);
      });
      assertEquals(0, sent.size(), "Ctrl+Alt 组合不应向终端写入控制字符");
    }

    // 单独按下 Ctrl / Alt 等修饰键不能产生任何输入：JavaFX 的 KeyCode.getChar() 对控制键会
    // 返回虚拟键码（CONTROL=0x11、ALT=0x12），曾导致按 Ctrl 输出 ^Q、按 Alt 输出 ESC+^R。
    sent.reset();
    fx(() -> {
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.CONTROL, false, true, false);
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.ALT, false, true, true);
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.ALT, false, false, true);
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.SHIFT, true, false, false);
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.ALT_GRAPH, false, true, true);
      fireKeyWithMeta(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.META, false, false, false, true);
    });
    assertEquals(0, sent.size(), "单独按修饰键不应向终端写入 ^Q / ^R 等控制字符");

    // 有选区时 Ctrl+Alt+C 也按复制处理，不泄漏控制字符。
    sent.reset();
    fx(() -> {
      canvas.selectAll();
      fireKey(canvas, KeyEvent.KEY_PRESSED, "", "", KeyCode.C, false, true, true);
      fireKey(canvas, KeyEvent.KEY_RELEASED, "", "", KeyCode.C, false, true, true);
    });
    assertEquals(0, sent.size(), "有选区 Ctrl+Alt+C 不应向终端输入控制字符");
  }

  @Test
  void scrollbackSelectAllAndClearTerminal() throws Exception {
    AtomicReference<TerminalCanvas> canvasRef = new AtomicReference<>();
    AtomicReference<VtTerminal> terminalRef = new AtomicReference<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(10, 3);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      double cw = canvas.cellWidth();
      double ch = canvas.cellHeight();
      canvas.resize(cw * 10, ch * 3);
      canvas.layout();
      terminal.feedText("l0\r\nl1\r\nl2\r\nl3\r\nl4\r\n");
      canvasRef.set(canvas);
      terminalRef.set(terminal);
    });
    TerminalCanvas canvas = canvasRef.get();
    VtTerminal terminal = terminalRef.get();
    assertEquals(10, fxGet(terminal::cols));
    assertEquals(3, fxGet(terminal::rows));
    assertTrue(fxGet(terminal::scrollbackSize) >= 3);

    fx(() -> canvas.scrollBy(2));
    assertEquals(2, fxGet(canvas::scrollOffset));
    fx(() -> canvas.scrollBy(999));
    assertEquals(fxGet(() -> Math.max(0,
        terminal.totalDisplayLines() - terminal.rows())), fxGet(canvas::scrollOffset));

    fx(canvas::selectAll);
    assertTrue(fxGet(canvas::hasSelection));
    String selected = fxGet(canvas::selectionText);
    assertTrue(selected.contains("l0"), "选区应包含滚回历史：" + selected);
    assertTrue(selected.contains("l4"), "选区应包含屏幕内容：" + selected);
    fx(canvas::clearSelection);
    assertFalse(fxGet(canvas::hasSelection));

    fx(canvas::clearTerminal);
    fx(() -> {
      canvas.scrollBy(-999);
    });
    assertEquals(0, fxGet(terminal::scrollbackSize));
    assertEquals(0, fxGet(canvas::scrollOffset));
    assertTrue(fxGet(() -> terminal.rowText(0).isBlank()));
  }

  @Test
  void wheelBubblesWhenTerminalCannotScroll() throws Exception {
    AtomicReference<TerminalCanvas> canvasRef = new AtomicReference<>();
    AtomicReference<VtTerminal> terminalRef = new AtomicReference<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(10, 3);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.resize(canvas.cellWidth() * 10, canvas.cellHeight() * 3);
      canvas.layout();
      new Scene(new StackPane(canvas), 300, 200);
      terminal.feedText("hello");
      canvasRef.set(canvas);
      terminalRef.set(terminal);
    });
    TerminalCanvas canvas = canvasRef.get();

    AtomicBoolean consumedWithoutScrollback = new AtomicBoolean(true);
    fx(() -> {
      canvas.addEventHandler(ScrollEvent.SCROLL,
          event -> consumedWithoutScrollback.set(event.isConsumed()));
      Event.fireEvent(canvas, wheelEvent(-40));
    });
    assertFalse(consumedWithoutScrollback.get(),
        "终端没有可滚动历史时必须让滚轮事件冒泡到外层 ScrollPane");
    assertEquals(0, fxGet(canvas::scrollOffset));

    fx(() -> terminalRef.get().feedText("\r\nl0\r\nl1\r\nl2\r\nl3\r\nl4\r\n"));
    assertTrue(fxGet(terminalRef.get()::scrollbackSize) > 0);
    AtomicBoolean consumedWithScrollback = new AtomicBoolean();
    fx(() -> {
      ScrollEvent event = wheelEvent(40);
      assertEquals(40.0, event.getDeltaY(), 0.001);
      canvas.addEventHandler(ScrollEvent.SCROLL,
          e -> consumedWithScrollback.set(e.isConsumed()));
      Event.fireEvent(canvas, event);
    });
    assertEquals(3, fxGet(canvas::scrollOffset), "终端有滚动历史时应滚回 3 行");
    assertTrue(consumedWithScrollback.get(), "终端自身滚动历史时应消费滚轮事件");
  }

  private static ScrollEvent wheelEvent(double deltaY) {
    return new ScrollEvent(ScrollEvent.SCROLL, 5, 5, 5, 5,
        false, false, false, false, false, false,
        0, deltaY, 0, deltaY,
        ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
        ScrollEvent.VerticalTextScrollUnits.NONE, 0,
        0, null);
  }

  @Test
  void sessionViewBindsPtyOutputInputResizeAndResponses() throws Exception {
    FakePty pty = new FakePty(new byte[][]{
        "\u001b[32mHELLO\u001b[0m".getBytes(StandardCharsets.UTF_8)
    });
    AtomicReference<TerminalSessionView> sessionRef = new AtomicReference<>();
    fx(() -> {
      TerminalSessionView view = new TerminalSessionView(
          List.of("fake"), null, new VtTerminal(20, 5));
      sessionRef.set(view);
      view.attach(pty);
    });
    TerminalSessionView view = sessionRef.get();
    waitFor("终端收到 HELLO", () -> view.terminal().rowText(0).contains("HELLO"));

    fx(() -> view.canvas().fireEvent(new KeyEvent(KeyEvent.KEY_TYPED, "x", "",
        KeyCode.UNDEFINED, false, false, false, false)));
    waitFor("输入写回 PTY", () -> pty.written.toString(StandardCharsets.UTF_8).contains("x"));

    fx(() -> {
      view.canvas().resize(400, 180);
      view.canvas().layout();
    });
    waitFor("尺寸变化同步 PTY", () -> !pty.resized.isEmpty());

    fx(() -> view.terminal().feedText("\u001b[6n"));
    waitFor("终端应答写回 PTY",
        () -> pty.written.toString(StandardCharsets.UTF_8).contains("\u001b["));

    fx(view::close);
    assertTrue(pty.closed);
  }

  @Test
  void sessionViewNotifiesExitWhenPtyReadStaysBlockedAfterProcessExit() throws Exception {
    StalledReadPty pty = new StalledReadPty();
    AtomicReference<TerminalSessionView> sessionRef = new AtomicReference<>();
    AtomicBoolean exited = new AtomicBoolean();
    AtomicInteger exitCode = new AtomicInteger(Integer.MIN_VALUE);
    fx(() -> {
      TerminalSessionView view = new TerminalSessionView(
          List.of("fake"), null, new VtTerminal(20, 5));
      view.setOnExit(() -> {
        exitCode.set(view.exitCode());
        exited.set(true);
      });
      sessionRef.set(view);
      view.attach(pty);
    });
    Thread.sleep(120);
    assertFalse(exited.get(), "子进程仍在运行时不应提前触发退出");

    // 模拟 Windows ConPTY：子进程退出后输出管道不会 EOF，读线程仍阻塞在 read()。
    pty.markExited(0);
    waitFor("ConPTY 读线程阻塞时仍触发 onExit", exited::get);
    assertEquals(0, exitCode.get());
    fx(sessionRef.get()::close);
  }

  @Test
  void inputMethodTracksCursorAndCommitsText() throws Exception {
    ByteArrayOutputStream sent = new ByteArrayOutputStream();
    AtomicReference<Point2D> location = new AtomicReference<>();
    AtomicReference<Point2D> expected = new AtomicReference<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(80, 20);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setInputHandler(bytes -> {
        synchronized (sent) {
          sent.writeBytes(bytes);
        }
      });
      StackPane root = new StackPane(canvas);
      Scene scene = new Scene(root, 640, 320);
      Stage stage = new Stage();
      stage.setX(120);
      stage.setY(80);
      stage.setScene(scene);
      root.applyCss();
      root.layout();
      canvas.resize(640, 320);
      canvas.layout();
      terminal.feedText("\u001b[4;8H");

      InputMethodRequests requests = canvas.getInputMethodRequests();
      assertTrue(requests != null, "终端节点必须提供输入法请求以正确定位候选窗");
      assertTrue(canvas.getOnInputMethodTextChanged() != null, "终端节点必须接住输入法提交事件");
      location.set(requests.getTextLocation(0));
      expected.set(new Point2D(
          120 + 7 * canvas.cellWidth(),
          80 + 4 * canvas.cellHeight()));

      Event.fireEvent(canvas, new InputMethodEvent(
          InputMethodEvent.INPUT_METHOD_TEXT_CHANGED, List.of(), "你好", 2));
      stage.close();
    });
    assertEquals(expected.get().getX(), location.get().getX(), 0.5);
    assertEquals(expected.get().getY(), location.get().getY(), 0.5);
    assertEquals("你好", sent.toString(StandardCharsets.UTF_8));
  }

  /** 首行中英文混排顶部必须留出安全边距，不能被画布上边缘裁掉。 */
  @Test
  void firstLineTextHasTopInsetAndIsNotClipped() throws Exception {
    AtomicReference<WritableImage> imageRef = new AtomicReference<>();
    AtomicReference<Color> backgroundRef = new AtomicReference<>();
    fx(() -> {
      VtTerminal terminal = new VtTerminal(30, 2);
      TerminalCanvas canvas = new TerminalCanvas(terminal);
      canvas.setFont("JetBrains Mono", 12);
      double w = canvas.cellWidth() * 30;
      double h = canvas.cellHeight() * 2;
      StackPane root = new StackPane(canvas);
      root.setPrefSize(w, h);
      root.setMinSize(w, h);
      root.setMaxSize(w, h);
      new Scene(root, w, h);
      root.applyCss();
      root.layout();
      terminal.feedText("\u001b[?25l");
      terminal.feedText("模块 6 个 / classpath 3 项");
      canvas.redrawNow();
      WritableImage image = new WritableImage((int) Math.ceil(w), (int) Math.ceil(h));
      root.snapshot(new SnapshotParameters(), image);
      imageRef.set(image);
      backgroundRef.set(canvas.palette().background());
    });
    WritableImage image = imageRef.get();
    PixelReader reader = image.getPixelReader();
    Color background = backgroundRef.get();
    int topRowInk = 0;
    int textInk = 0;
    for (int y = 0; y < (int) image.getHeight(); y++) {
      for (int x = 0; x < (int) image.getWidth(); x++) {
        if (!background.equals(reader.getColor(x, y))) {
          if (y == 0) {
            topRowInk++;
          }
          textInk++;
        }
      }
    }
    assertEquals(0, topRowInk, "首行文字顶部应有内边距，不能在画布第 0 行出现像素");
    assertTrue(textInk > 50, "首行文字应正常绘制，非背景像素=" + textInk);
  }

  @Test
  void shellCommandRespectsSettingsAndPlatform() {
    List<String> powershell = TerminalShell.command(
        new AppSettings.Console("", 12, AppSettings.Console.SHELL_WINDOWS_POWERSHELL), "Windows 11");
    assertTrue(powershell.get(0).toLowerCase().contains("powershell"));
    assertTrue(powershell.contains("-NoLogo"));

    List<String> unix = TerminalShell.command(
        new AppSettings.Console("", 12, AppSettings.Console.SHELL_AUTO), "Linux");
    assertFalse(unix.isEmpty());
    assertFalse(unix.get(0).isBlank());
  }

  /** 子进程退出后 read() 仍保持阻塞的假 PTY（复现 Windows ConPTY 无 EOF 行为）。 */
  private static final class StalledReadPty implements PtySession {
    private final CountDownLatch closedLatch = new CountDownLatch(1);
    volatile boolean alive = true;
    volatile int code = -1;

    void markExited(int exitCode) {
      code = exitCode;
      alive = false;
    }

    @Override
    public void write(byte[] data) {
    }

    @Override
    public byte[] read() {
      try {
        closedLatch.await();
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
      }
      return null;
    }

    @Override
    public void resize(int cols, int rows) {
    }

    @Override
    public boolean isAlive() {
      return alive;
    }

    @Override
    public int exitCode() {
      return alive ? -1 : code;
    }

    @Override
    public void terminate() {
      alive = false;
    }

    @Override
    public void close() {
      alive = false;
      closedLatch.countDown();
    }
  }

  /** 假 PTY 会话：一次吐出给定字节块后 EOF，记录写入与 resize。 */
  private static final class FakePty implements PtySession {
    private final byte[][] chunks;
    private int index;
    final ByteArrayOutputStream written = new ByteArrayOutputStream();
    final List<String> resized = new CopyOnWriteArrayList<>();
    volatile boolean alive = true;
    volatile boolean closed;
    volatile int exitCode = 0;

    FakePty(byte[][] chunks) {
      this.chunks = chunks;
    }

    @Override
    public void write(byte[] data) {
      synchronized (written) {
        written.writeBytes(data);
      }
    }

    @Override
    public byte[] read() {
      if (index < chunks.length) {
        return chunks[index++];
      }
      alive = false;
      return null;
    }

    @Override
    public void resize(int cols, int rows) {
      resized.add(cols + "x" + rows);
    }

    @Override
    public boolean isAlive() {
      return alive;
    }

    @Override
    public int exitCode() {
      return alive ? -1 : exitCode;
    }

    @Override
    public void terminate() {
      alive = false;
    }

    @Override
    public void close() {
      closed = true;
      alive = false;
    }
  }
}