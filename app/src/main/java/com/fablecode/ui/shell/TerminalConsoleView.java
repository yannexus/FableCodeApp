package com.fablecode.ui.shell;

import com.fablecode.settings.AppSettings;
import com.fablecode.terminal.ui.TerminalCanvas;
import com.fablecode.terminal.ui.TerminalSessionView;
import com.fablecode.terminal.ui.TerminalShell;
import com.fableui.ui.components.FTextSelection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 基于 PTY + VT 内核的现代终端会话视图（Console 抽屉的新默认会话）。
 *
 * <p>首次真正可见 / 需要交互时才懒启动原生 Shell，避免 Workbench 构造阶段工作区尚未确定
 * 就把终端开在错误目录。字体与字号实时生效；Shell 版本在新建会话时生效。
 * 若原生 PTY 启动失败（平台不支持、受限 Job 等），内部自动回退到旧行模式
 * {@link WorkbenchConsoleView}，对外仍保持同一套 {@link ConsoleSession} 接口。</p>
 */
final class TerminalConsoleView implements ConsoleSession {

  /** 工作区目录来源。 */
  private final Supplier<Path> workspaceSupplier;

  /** 控制台偏好来源。 */
  private final Supplier<AppSettings.Console> consoleSettingsSupplier;

  /** 文本选区键位匹配器（仅回退旧控制台时使用）。 */
  private final FTextSelection.KeyMatcher keyMatcher;

  /** PTY 会话启动器。 */
  private final TerminalSessionStarter starter;

  /** 根节点。 */
  private final VBox paneRoot = new VBox();

  /** 当前生效偏好。 */
  private AppSettings.Console appearance = AppSettings.Console.defaults();

  /** PTY 会话；懒启动前为 null。 */
  private TerminalSessionView session;

  /** 终端画布；懒启动前为 null。 */
  private TerminalCanvas canvas;

  /** 启动失败后接管会话的旧控制台；未回退时为 null。 */
  private WorkbenchConsoleView fallback;

  /** 启动失败原因；未失败时为 null。 */
  private Throwable startFailure;

  /** 会话运行期错误（测试 / 诊断用）。 */
  private Throwable sessionError;

  /** 是否已尝试启动（成功或回退都只发生一次）。 */
  private boolean startAttempted;

  /** 是否已构建。 */
  private boolean built;

  /** 是否已关闭。 */
  private boolean closed;

  TerminalConsoleView(Supplier<Path> workspaceSupplier,
                      Supplier<AppSettings.Console> consoleSettingsSupplier,
                      FTextSelection.KeyMatcher keyMatcher) {
    this(workspaceSupplier, consoleSettingsSupplier, keyMatcher, null);
  }

  TerminalConsoleView(Supplier<Path> workspaceSupplier,
                      Supplier<AppSettings.Console> consoleSettingsSupplier,
                      FTextSelection.KeyMatcher keyMatcher,
                      TerminalSessionStarter starter) {
    this.workspaceSupplier = workspaceSupplier;
    this.consoleSettingsSupplier = consoleSettingsSupplier;
    this.keyMatcher = keyMatcher;
    this.starter = starter != null ? starter : this::defaultStart;
    this.appearance = readSettings();
  }

  @Override
  public Node build() {
    if (built) {
      return paneRoot;
    }
    built = true;
    paneRoot.setMinSize(0, 0);
    paneRoot.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    paneRoot.getStyleClass().addAll("fx-drawer-pane", "fx-console-pane", "fx-terminal-pane");
    paneRoot.sceneProperty().addListener((observable, oldScene, newScene) -> {
      if (newScene != null) {
        Platform.runLater(this::ensureStartedIfReady);
      }
    });
    paneRoot.visibleProperty().addListener((observable, oldVisible, visible) -> {
      if (Boolean.TRUE.equals(visible)) {
        ensureStartedIfReady();
      }
    });
    return paneRoot;
  }

  @Override
  public Node node() {
    return built ? paneRoot : null;
  }

  @Override
  public void applySettings(AppSettings.Console next) {
    AppSettings.Console resolved = next == null ? AppSettings.Console.defaults() : next;
    if (!Platform.isFxApplicationThread()) {
      Platform.runLater(() -> applySettings(resolved));
      return;
    }
    appearance = resolved;
    if (fallback != null) {
      fallback.applySettings(resolved);
      return;
    }
    if (canvas != null) {
      canvas.setFont(resolved.fontFamily(), resolved.fontSize());
    }
  }

  @Override
  public void refreshWorkspace() {
    if (closed) {
      return;
    }
    if (fallback != null) {
      fallback.refreshWorkspace();
      return;
    }
    ensureStartedIfReady();
  }

  @Override
  public void focusInput() {
    if (closed) {
      return;
    }
    if (fallback != null) {
      fallback.focusInput();
      return;
    }
    Platform.runLater(() -> {
      if (closed || paneRoot.getScene() == null || !isVisibleInTree(paneRoot)) {
        return;
      }
      if (fallback != null) {
        fallback.focusInput();
        return;
      }
      if (!startAttempted) {
        startNow();
      }
      if (fallback != null) {
        fallback.focusInput();
        return;
      }
      if (canvas != null) {
        canvas.requestFocus();
      }
    });
  }

  @Override
  public void runExternalCommand(String command) {
    if (command == null || command.isBlank() || closed) {
      return;
    }
    if (!Platform.isFxApplicationThread()) {
      Platform.runLater(() -> runExternalCommand(command));
      return;
    }
    if (fallback != null) {
      fallback.runExternalCommand(command);
      return;
    }
    if (!startAttempted) {
      startNow();
    }
    if (fallback != null) {
      fallback.runExternalCommand(command);
      return;
    }
    if (session == null || !session.isRunning()) {
      return;
    }
    session.writeText(command.trim() + "\r");
    if (canvas != null) {
      canvas.clearSelection();
      canvas.scrollBy(-Math.max(1, session.terminal().totalDisplayLines()));
    }
  }

  @Override
  public boolean isRunning() {
    if (closed) {
      return false;
    }
    if (fallback != null) {
      return fallback.isRunning();
    }
    return session != null && session.isRunning();
  }

  /**
   * PTY 终端复用当前会话：交互式 Shell 本身始终存活，外部 Run 直接把命令写到提示符；
   * 尚未启动时允许复用并在 runExternalCommand 内懒启动，Shell 已退出时则新开会话。
   */
  @Override
  public boolean canReuseForExternalCommand() {
    if (closed) {
      return false;
    }
    if (fallback != null) {
      return fallback.canReuseForExternalCommand();
    }
    return !startAttempted || (session != null && session.isRunning());
  }

  @Override
  public void stopCommand() {
    if (fallback != null) {
      fallback.stopCommand();
      return;
    }
    if (session != null) {
      session.stop();
    }
  }

  @Override
  public void close() {
    if (closed) {
      return;
    }
    closed = true;
    if (fallback != null) {
      fallback.close();
    }
    if (session != null) {
      session.close();
    }
  }

  @Override
  public boolean terminalBacked() {
    return fallback == null;
  }

  /** 启动失败原因；成功启动或尚未启动时为 null。 */
  Throwable startFailure() {
    return startFailure;
  }

  /** 当前 PTY 会话（测试用）；未启动 / 已回退时为 null。 */
  TerminalSessionView session() {
    return session;
  }

  /** 当前终端画布（测试用）；未启动 / 已回退时为 null。 */
  TerminalCanvas canvas() {
    return canvas;
  }

  /** 当前生效的控制台偏好（测试用）。 */
  AppSettings.Console appearance() {
    return appearance;
  }

  /** 会话运行期错误（测试 / 诊断用）。 */
  Throwable sessionError() {
    return sessionError;
  }

  /** 懒启动：只有节点已挂进场景且自身及祖先可见时才真正打开 PTY。 */
  private void ensureStartedIfReady() {
    if (closed || startAttempted || fallback != null) {
      return;
    }
    if (paneRoot.getScene() == null || !isVisibleInTree(paneRoot)) {
      return;
    }
    startNow();
  }

  /** 打开原生 PTY；失败则无声回退到旧控制台，保证 Console 页签始终可用。 */
  private void startNow() {
    if (startAttempted || closed) {
      return;
    }
    startAttempted = true;
    AppSettings.Console settings = readSettings();
    appearance = settings;
    Path cwd = resolveWorkspace();
    List<String> command = TerminalShell.command(settings, System.getProperty("os.name", ""));
    try {
      TerminalSessionView created = starter.start(command, cwd, settings);
      if (created == null) {
        throw new IllegalStateException("终端启动器未返回会话");
      }
      session = created;
      canvas = created.canvas();
      canvas.setFont(settings.fontFamily(), settings.fontSize());
      VBox.setVgrow(canvas, Priority.ALWAYS);
      paneRoot.getChildren().setAll(canvas);
      created.setOnExit(this::handleSessionExit);
      created.setOnError(failure -> sessionError = failure);
    } catch (RuntimeException failure) {
      startFailure = failure;
      com.fablecode.logging.AppLog.warn(com.fablecode.logging.LogChannel.PROCESS,
          "console_terminal_fallback reason={0}",
          failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage());
      installFallback();
    }
  }

  /** 默认启动器：解析 Shell 命令并通过原生 PTY 打开会话。 */
  private TerminalSessionView defaultStart(List<String> command, Path workingDirectory,
                                           AppSettings.Console settings) {
    TerminalSessionView view = new TerminalSessionView(command, workingDirectory);
    AtomicReference<Throwable> error = new AtomicReference<>();
    view.setOnError(error::set);
    if (!view.start()) {
      view.close();
      throw new IllegalStateException("PTY 终端启动失败", error.get());
    }
    return view;
  }

  /** 安装旧行模式控制台接管当前会话节点。 */
  private void installFallback() {
    if (closed) {
      return;
    }
    paneRoot.getStyleClass().remove("fx-terminal-pane");
    WorkbenchConsoleView legacy = new WorkbenchConsoleView(workspaceSupplier, consoleSettingsSupplier);
    legacy.setKeyMatcher(keyMatcher);
    Node legacyNode = legacy.build();
    VBox.setVgrow(legacyNode, Priority.ALWAYS);
    paneRoot.getChildren().setAll(legacyNode);
    fallback = legacy;
  }

  private void handleSessionExit() {
    if (closed) {
      return;
    }
    if (canvas != null) {
      canvas.requestRedraw();
    }
  }

  /** 当前命令执行目录：项目根目录优先，缺失时回退进程工作目录。 */
  private Path resolveWorkspace() {
    Path dir = null;
    try {
      dir = workspaceSupplier == null ? null : workspaceSupplier.get();
    } catch (RuntimeException ignored) {
      // 工作区读取失败按缺失处理
    }
    if (dir == null || !Files.isDirectory(dir)) {
      dir = Path.of(System.getProperty("user.dir", "."));
    }
    return dir.toAbsolutePath().normalize();
  }

  /** 读取最新控制台偏好；来源异常或为空时回退默认值。 */
  private AppSettings.Console readSettings() {
    if (consoleSettingsSupplier == null) {
      return AppSettings.Console.defaults();
    }
    try {
      AppSettings.Console next = consoleSettingsSupplier.get();
      return next == null ? AppSettings.Console.defaults() : next;
    } catch (RuntimeException ignored) {
      return AppSettings.Console.defaults();
    }
  }

  /** 节点自身及所有祖先都可见。 */
  private static boolean isVisibleInTree(Node node) {
    for (Node cursor = node; cursor != null; cursor = cursor.getParent()) {
      if (!cursor.isVisible()) {
        return false;
      }
    }
    return true;
  }
}