package com.fablecode.terminal.ui;

import com.fablecode.settings.AppSettings;
import com.fablecode.terminal.pty.PtySession;
import com.fablecode.terminal.vt.VtTerminal;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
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
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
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
    sent.reset();

    fx(() -> fireKey(canvas, KeyEvent.KEY_TYPED, "x", "", KeyCode.UNDEFINED,
        false, false, false));
    assertEquals("x", sent.toString(StandardCharsets.UTF_8));
    sent.reset();

    fx(() -> fireKey(canvas, KeyEvent.KEY_TYPED, "\r", "", KeyCode.ENTER,
        false, false, false));
    assertEquals("", sent.toString(StandardCharsets.UTF_8));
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