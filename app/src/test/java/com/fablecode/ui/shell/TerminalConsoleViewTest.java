package com.fablecode.ui.shell;

import com.fablecode.settings.AppSettings;
import com.fablecode.terminal.pty.PtySession;
import com.fablecode.terminal.ui.TerminalCanvas;
import com.fablecode.terminal.ui.TerminalSessionView;
import com.fablecode.terminal.vt.VtTerminal;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * P4：PTY 终端视图接入 ConsoleDeck / 设置的集成测试（使用假 PTY，不依赖真实 ConPTY）。
 */
class TerminalConsoleViewTest {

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

  @Test
  void startsLazilyUsesSettingsRunsCommandsAppliesFontAndStops() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-terminal-");
    FakePty pty = new FakePty();
    pty.push("PS C:\\> ");
    AtomicReference<List<String>> commandRef = new AtomicReference<>();
    AtomicReference<Path> cwdRef = new AtomicReference<>();
    AtomicReference<AppSettings.Console> settings =
        new AtomicReference<>(new AppSettings.Console("Consolas", 16,
            AppSettings.Console.SHELL_WINDOWS_POWERSHELL));
    List<TerminalSessionView> created = new CopyOnWriteArrayList<>();
    TerminalSessionStarter starter = (command, cwd, currentSettings) -> {
      commandRef.set(command);
      cwdRef.set(cwd);
      TerminalSessionView session =
          new TerminalSessionView(command, cwd, new VtTerminal(80, 24));
      session.attach(pty);
      created.add(session);
      return session;
    };
    AtomicReference<TerminalConsoleView> viewRef = new AtomicReference<>();
    StackPane[] rootRef = new StackPane[1];
    fx(() -> {
      TerminalConsoleView view = new TerminalConsoleView(
          () -> workspace, settings::get, null, starter);
      viewRef.set(view);
      StackPane root = new StackPane(view.build());
      rootRef[0] = root;
      new Scene(root, 800, 300);
      root.applyCss();
      root.layout();
      view.refreshWorkspace();
      root.applyCss();
      root.layout();
    });
    TerminalConsoleView view = viewRef.get();
    waitFor("抽屉展开后应延迟启动终端会话", () -> created.size() == 1);
    fx(() -> {
      rootRef[0].applyCss();
      rootRef[0].layout();
    });
    assertEquals(1, created.size());
    assertTrue(fxGet(() -> view.terminalBacked()));
    List<String> command = commandRef.get();
    assertNotNull(command);
    assertTrue(command.get(0).toLowerCase().contains("powershell"), "Shell 命令：" + command);
    assertTrue(command.contains("-NoLogo"));
    assertEquals(workspace.toAbsolutePath().normalize(), cwdRef.get());

    TerminalCanvas canvas = fxGet(view::canvas);
    assertNotNull(canvas);
    assertEquals("Consolas", fxGet(canvas::fontFamily));
    assertEquals(16.0, fxGet(canvas::fontSize), 0.01);
    waitFor("终端收到初始输出",
        () -> view.session().terminal().rowText(0).contains("PS"));
    waitFor("终端画布随容器铺满并同步网格",
        () -> canvas.getWidth() > 760 && view.session().terminal().cols() > 80);

    fx(() -> view.runExternalCommand("Write-Output hi"));
    waitFor("命令写入 PTY",
        () -> pty.written.toString(StandardCharsets.UTF_8).contains("Write-Output hi\r"));
    assertTrue(fxGet(view::isRunning));

    fx(() -> view.applySettings(
        new AppSettings.Console("JetBrains Mono", 20, AppSettings.Console.SHELL_PWSH)));
    assertEquals("JetBrains Mono", fxGet(canvas::fontFamily));
    assertEquals(20.0, fxGet(canvas::fontSize), 0.01);
    assertEquals(1, created.size(), "改字号 / Shell 不应重启当前会话");
    assertEquals(AppSettings.Console.SHELL_PWSH, fxGet(() -> view.appearance().shell()));
    assertTrue(fxGet(view::isRunning));

    fx(view::stopCommand);
    waitFor("停止后不再运行", () -> !view.isRunning());
    fx(view::close);
    assertTrue(pty.closed);
  }

  @Test
  void defersStartUntilSceneVisibleAndUsesLatestWorkspace() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-lazy-");
    AtomicReference<Path> workspaceRef = new AtomicReference<>(null);
    FakePty pty = new FakePty();
    AtomicReference<Path> cwdRef = new AtomicReference<>();
    List<TerminalSessionView> created = new CopyOnWriteArrayList<>();
    TerminalSessionStarter starter = (command, cwd, settings) -> {
      cwdRef.set(cwd);
      TerminalSessionView session =
          new TerminalSessionView(command, cwd, new VtTerminal(80, 24));
      session.attach(pty);
      created.add(session);
      return session;
    };
    AtomicReference<TerminalConsoleView> viewRef = new AtomicReference<>();
    fx(() -> {
      TerminalConsoleView view = new TerminalConsoleView(
          workspaceRef::get, null, null, starter);
      viewRef.set(view);
      StackPane root = new StackPane(view.build());
      view.refreshWorkspace();
      assertTrue(created.isEmpty(), "未挂入场景前不应启动 PTY");

      workspaceRef.set(workspace);
      new Scene(root, 800, 300);
      root.applyCss();
      root.layout();
      view.refreshWorkspace();
      root.applyCss();
    });
    waitFor("可见后应延迟启动终端会话", () -> created.size() == 1);
    assertEquals(1, created.size());
    assertEquals(workspace.toAbsolutePath().normalize(), cwdRef.get());
    fx(() -> viewRef.get().close());
  }

  @Test
  void startFailureFallsBackToLegacyConsole() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-fallback-");
    AtomicReference<TerminalConsoleView> viewRef = new AtomicReference<>();
    StackPane[] rootRef = new StackPane[1];
    fx(() -> {
      TerminalConsoleView view = new TerminalConsoleView(
          () -> workspace, null, null, (command, cwd, settings) -> {
            throw new IllegalStateException("no pty");
          });
      viewRef.set(view);
      StackPane root = new StackPane(view.build());
      rootRef[0] = root;
      new Scene(root, 800, 300);
      root.applyCss();
      root.layout();
      view.refreshWorkspace();
      root.applyCss();
      root.layout();
    });
    TerminalConsoleView view = viewRef.get();
    waitFor("启动失败后应回退旧视图", () -> !view.terminalBacked());
    fx(() -> {
      rootRef[0].applyCss();
      rootRef[0].layout();
    });
    assertFalse(fxGet(view::terminalBacked));
    assertNotNull(fxGet(view::startFailure));
    assertNotNull(fxGet(() -> view.node().lookup(".fx-console-input")),
        "回退后应出现旧控制台输入框");
    fx(view::close);
  }

  @Test
  void consoleDeckUsesTerminalSessionsAppliesSettingsAndStops() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-deck-pty-");
    List<FakePty> ptys = new CopyOnWriteArrayList<>();
    List<TerminalSessionView> sessions = new CopyOnWriteArrayList<>();
    List<List<String>> commands = new CopyOnWriteArrayList<>();
    List<Path> cwds = new CopyOnWriteArrayList<>();
    AtomicReference<AppSettings.Console> settings =
        new AtomicReference<>(new AppSettings.Console("Consolas", 14,
            AppSettings.Console.SHELL_AUTO));
    TerminalSessionStarter starter = (command, cwd, currentSettings) -> {
      commands.add(command);
      cwds.add(cwd);
      FakePty pty = new FakePty();
      ptys.add(pty);
      TerminalSessionView session =
          new TerminalSessionView(command, cwd, new VtTerminal(80, 24));
      session.attach(pty);
      sessions.add(session);
      return session;
    };
    AtomicReference<ConsoleDeck> deckRef = new AtomicReference<>();
    StackPane[] rootRef = new StackPane[1];
    fx(() -> {
      ConsoleDeck deck = new ConsoleDeck(() -> workspace, settings::get, null,
          ConsoleDeck.Backend.AUTO, starter);
      deckRef.set(deck);
      StackPane root = new StackPane(deck.build());
      rootRef[0] = root;
      new Scene(root, 900, 500);
      root.applyCss();
      root.layout();
      deck.refreshWorkspace();
      root.applyCss();
      root.layout();
    });
    ConsoleDeck deck = deckRef.get();
    waitFor("首个终端会话启动", () -> !sessions.isEmpty());
    fx(() -> {
      rootRef[0].applyCss();
      rootRef[0].layout();
    });
    assertTrue(fxGet(() -> deck.activeView().terminalBacked()));
    waitFor("控制台终端铺满抽屉区域",
        () -> sessions.get(0).canvas().getWidth() > 850
            && sessions.get(0).terminal().cols() > 100);

    fx(() -> deck.runInConsole("Write-Output deck"));
    assertEquals(1, fxGet(deck::sessionCount), "PTY 当前会话应直接复用，不新增 Console 页签");
    waitFor("命令写入当前会话 PTY",
        () -> ptys.get(0).written.toString(StandardCharsets.UTF_8)
            .contains("Write-Output deck\r"));
    assertEquals(workspace.toAbsolutePath().normalize(), cwds.get(0));
    assertTrue(fxGet(() -> deck.activeView().isRunning()));

    fx(() -> deck.applySettings(new AppSettings.Console("JetBrains Mono", 18,
        AppSettings.Console.SHELL_PWSH)));
    waitFor("会话字体同步", () -> sessions.get(0).canvas().fontSize() == 18.0);
    assertEquals("JetBrains Mono", fxGet(() -> sessions.get(0).canvas().fontFamily()));

    fx(() -> deckRef.get().activeView().stopCommand());
    waitFor("活动会话已终止", () -> !deck.activeView().isRunning());
    fx(deck::close);
    assertTrue(ptys.get(0).closed);
  }

  @Test
  void consoleDeckFallsBackToLegacyWhenStarterFails() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-deck-fallback-");
    AtomicReference<ConsoleDeck> deckRef = new AtomicReference<>();
    StackPane[] rootRef = new StackPane[1];
    fx(() -> {
      ConsoleDeck deck = new ConsoleDeck(() -> workspace, null, null,
          ConsoleDeck.Backend.AUTO, (command, cwd, settings) -> {
            throw new IllegalStateException("no pty");
          });
      deckRef.set(deck);
      StackPane root = new StackPane(deck.build());
      rootRef[0] = root;
      new Scene(root, 900, 500);
      root.applyCss();
      root.layout();
      deck.refreshWorkspace();
      root.applyCss();
      root.layout();
    });
    ConsoleDeck deck = deckRef.get();
    waitFor("控制台回退到旧视图",
        () -> deck.activeView() != null && !deck.activeView().terminalBacked());
    fx(() -> {
      rootRef[0].applyCss();
      rootRef[0].layout();
    });
    assertNotNull(fxGet(() -> deck.activeView().node().lookup(".fx-console-input")));
    fx(deck::close);
  }

  /** 阻塞式假 PTY：保持存活直到 terminate / close，记录写入与 resize。 */
  private static final class FakePty implements PtySession {
    private static final Object EOF = new Object();
    private final LinkedBlockingQueue<Object> queue = new LinkedBlockingQueue<>();
    final ByteArrayOutputStream written = new ByteArrayOutputStream();
    final List<String> resized = new CopyOnWriteArrayList<>();
    volatile boolean alive = true;
    volatile boolean closed;
    volatile int exitCode;

    void push(String text) {
      queue.offer(text.getBytes(StandardCharsets.UTF_8));
    }

    private void wake() {
      queue.offer(EOF);
    }

    @Override
    public void write(byte[] data) {
      synchronized (written) {
        written.writeBytes(data);
      }
    }

    @Override
    public byte[] read() {
      try {
        Object item = queue.take();
        if (item == EOF) {
          alive = false;
          return null;
        }
        return (byte[]) item;
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        return null;
      }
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
      wake();
    }

    @Override
    public void close() {
      closed = true;
      alive = false;
      wake();
    }
  }
}