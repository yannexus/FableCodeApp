package com.fablecode.terminal.ui;

import com.fablecode.terminal.pty.PtyBackends;
import com.fablecode.terminal.pty.PtySession;
import com.fablecode.terminal.pty.PtySize;
import com.fablecode.terminal.pty.PtySpec;
import com.fablecode.terminal.vt.VtTerminal;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javafx.application.Platform;

/**
 * 终端会话视图：把 {@link PtySession}、{@link VtTerminal} 与 {@link TerminalCanvas} 接线。
 *
 * <p>读线程持续把 PTY 字节送入 VT 内核并请求重绘；Canvas 的键盘 / 粘贴 / 鼠标输入写回 PTY；
 * 终端尺寸变化同步 resize PTY；终端应答（DSR / DA 等）也回写 PTY。退出时回调宿主的
 * {@code onExit}，启动失败回调 {@code onError}。</p>
 */
public final class TerminalSessionView {

  private final List<String> command;
  private final Path workingDirectory;
  private final Map<String, String> environment;
  private final VtTerminal terminal;
  private final TerminalCanvas canvas;
  private final Object writeLock = new Object();
  private final AtomicBoolean exitNotified = new AtomicBoolean();

  private volatile PtySession session;
  private volatile boolean closed;
  private Thread readerThread;
  private Thread watcherThread;
  private Runnable onExit = () -> {
  };
  private Consumer<Throwable> onError = failure -> {
  };

  public TerminalSessionView(List<String> command, Path workingDirectory) {
    this(command, workingDirectory, Map.of(), new VtTerminal(100, 30));
  }

  public TerminalSessionView(List<String> command, Path workingDirectory, VtTerminal terminal) {
    this(command, workingDirectory, Map.of(), terminal);
  }

  /**
   * 带追加环境变量的终端会话（ACP 终端型登录用）。
   *
   * @param command          命令行
   * @param workingDirectory 工作目录
   * @param environment      追加 / 覆盖的环境变量
   */
  public TerminalSessionView(List<String> command, Path workingDirectory,
                             Map<String, String> environment) {
    this(command, workingDirectory, environment, new VtTerminal(100, 30));
  }

  public TerminalSessionView(List<String> command, Path workingDirectory,
                             Map<String, String> environment, VtTerminal terminal) {
    if (command == null || command.isEmpty()) {
      throw new IllegalArgumentException("终端启动命令不能为空");
    }
    this.command = List.copyOf(command);
    this.workingDirectory = workingDirectory;
    this.environment = environment == null ? Map.of() : Map.copyOf(environment);
    this.terminal = Objects.requireNonNull(terminal, "terminal");
    this.canvas = new TerminalCanvas(terminal);
    this.canvas.setInputHandler(this::write);
    this.canvas.setResizeHandler(this::resizePty);
    this.terminal.setResponseHandler(response -> write(response.getBytes(StandardCharsets.UTF_8)));
  }

  /** 终端视图节点。 */
  public TerminalCanvas canvas() {
    return canvas;
  }

  /** 终端内核。 */
  public VtTerminal terminal() {
    return terminal;
  }

  /** 启动真实 PTY；当前平台不支持或创建失败时回调 onError 并返回 false。 */
  public boolean start() {
    if (session != null && !closed) {
      return true;
    }
    try {
      Map<String, String> env = new LinkedHashMap<>();
      env.put("TERM", "xterm-256color");
      env.put("COLORTERM", "truecolor");
      env.putAll(environment);
      PtySession opened = PtyBackends.open(new PtySpec(
          command, workingDirectory, env, new PtySize(terminal.cols(), terminal.rows())));
      attach(opened);
      return true;
    } catch (IOException | RuntimeException failure) {
      reportError(failure);
      return false;
    }
  }

  /**
   * 绑定一个已打开的 PTY 会话并开始读取线程（测试 / 外部注入用）。
   *
   * @param opened 已打开的 PTY 会话
   */
  public void attach(PtySession opened) {
    Objects.requireNonNull(opened, "opened");
    synchronized (writeLock) {
      if (session != null && !closed) {
        throw new IllegalStateException("终端会话已启动");
      }
      closed = false;
      session = opened;
      exitNotified.set(false);
    }
    readerThread = new Thread(this::readLoop, "fablecode-terminal-reader");
    readerThread.setDaemon(true);
    readerThread.start();
    watcherThread = new Thread(this::watchExit, "fablecode-terminal-exit-watcher");
    watcherThread.setDaemon(true);
    watcherThread.start();
  }

  /** 是否有活跃子进程。 */
  public boolean isRunning() {
    PtySession current = session;
    return current != null && !closed && current.isAlive();
  }

  /** 子进程退出码；未退出 / 已关闭返回 -1。 */
  public int exitCode() {
    PtySession current = session;
    return current == null || closed ? -1 : current.exitCode();
  }

  /** 聚焦终端画布。 */
  public void focus() {
    canvas.requestFocus();
  }

  /**
   * 向终端写入文本（按 UTF-8 编码），用于「Run in Console」等外部触发的命令输入。
   *
   * @param text 文本；null / 空串忽略
   */
  public void writeText(String text) {
    if (text == null || text.isEmpty()) {
      return;
    }
    write(text.getBytes(StandardCharsets.UTF_8));
  }

  public void setOnExit(Runnable handler) {
    onExit = handler == null ? () -> {
    } : handler;
  }

  public void setOnError(Consumer<Throwable> handler) {
    onError = handler == null ? failure -> {
    } : handler;
  }

  /** 结束子进程树（保持会话对象以便宿主稍后 close）。 */
  public void stop() {
    PtySession current = session;
    if (current != null) {
      try {
        current.terminate();
      } catch (RuntimeException ignored) {
        // 进程可能已自行退出
      }
    }
  }

  /** 关闭会话：终止子进程、关闭 PTY、等读取线程退出并释放 Canvas 资源。 */
  public void close() {
    if (closed) {
      return;
    }
    closed = true;
    Thread watcher = watcherThread;
    if (watcher != null && watcher != Thread.currentThread()) {
      watcher.interrupt();
    }
    PtySession current = session;
    if (current != null) {
      try {
        current.close();
      } catch (RuntimeException ignored) {
        // 重复关闭 / 进程已退出
      }
    }
    Thread thread = readerThread;
    if (thread != null && thread != Thread.currentThread()) {
      try {
        thread.join(800);
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
      }
    }
    if (Platform.isFxApplicationThread()) {
      canvas.dispose();
    } else {
      try {
        Platform.runLater(canvas::dispose);
      } catch (IllegalStateException ignored) {
        canvas.dispose();
      }
    }
  }

  private void readLoop() {
    PtySession current = session;
    if (current == null) {
      return;
    }
    try {
      while (!closed) {
        byte[] data = current.read();
        if (data == null) {
          break;
        }
        if (closed) {
          break;
        }
        terminal.feed(data);
        // TUI 同步输出（DEC 2026）期间暂不重绘，等一帧拼装完成后再上屏，避免半帧撕裂/断层。
        if (!terminal.synchronizedOutput()) {
          canvas.requestRedraw();
        }
      }
    } catch (IOException failure) {
      if (!closed) {
        reportError(failure);
      }
    } finally {
      if (!closed) {
        notifyExit();
      }
    }
  }

  /**
   * 子进程存活轮询：Windows ConPTY 的子进程退出后输出管道仍由 conhost 持有，
   * 阻塞中的 {@code read()} 不会返回 EOF；只靠读线程收尾会永远漏掉 {@code onExit}。
   * 这里独立观察进程状态，确保登录终端等短命命令退出后能立即回调。
   */
  private void watchExit() {
    PtySession current = session;
    if (current == null) {
      return;
    }
    while (!closed) {
      if (!current.isAlive()) {
        notifyExit();
        return;
      }
      try {
        Thread.sleep(40);
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
        return;
      }
    }
  }

  private void notifyExit() {
    if (!exitNotified.compareAndSet(false, true)) {
      return;
    }
    try {
      Platform.runLater(() -> {
        if (closed) {
          return;
        }
        canvas.requestRedraw();
        onExit.run();
      });
    } catch (IllegalStateException ignored) {
      // FX 工具包已停止
    }
  }

  private void write(byte[] data) {
    if (data == null || data.length == 0) {
      return;
    }
    synchronized (writeLock) {
      PtySession current = session;
      if (closed || current == null) {
        return;
      }
      try {
        current.write(data);
      } catch (IOException failure) {
        if (!closed) {
          reportError(failure);
        }
      }
    }
  }

  private void resizePty(int cols, int rows) {
    synchronized (writeLock) {
      PtySession current = session;
      if (closed || current == null) {
        return;
      }
      try {
        current.resize(cols, rows);
      } catch (IOException failure) {
        if (!closed) {
          reportError(failure);
        }
      }
    }
  }

  private void reportError(Throwable failure) {
    try {
      onError.accept(failure);
    } catch (RuntimeException ignored) {
      // 回调异常不影响终端读线程
    }
  }
}