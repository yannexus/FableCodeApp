package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Workbench 内置命令控制台（底部抽屉 Console 页签）。
 *
 * <p>
 * 单命令执行：在工作区目录用系统 Shell 启动进程，分别流式收集 stdout / stderr 到界面；
 * 支持停止、清屏、历史命令（↑ / ↓）与退出码。只做命令级控制台，不实现完整 PTY 终端。
 * </p>
 */
final class WorkbenchConsoleView implements ConsoleSession {

  /** 控制台最多保留的输出行数。 */
  private static final int MAX_OUTPUT_LINES = 600;

  /** 每次 FX 脉冲最多消费的输出行数，避免大量输出把界面长时间占住。 */
  private static final int DRAIN_BATCH = 200;

  /** 历史命令保留条数。 */
  private static final int HISTORY_LIMIT = 100;

  /** 输出行类型。 */
  private enum LineKind {
    /** 用户输入的命令回显。 */
    INPUT("fx-console-input-line"),
    /** 标准输出。 */
    STDOUT("fx-console-stdout-line"),
    /** 标准错误。 */
    STDERR("fx-console-stderr-line"),
    /** 状态 / 退出码等元信息。 */
    META("fx-console-meta-line");

    /** 附加样式类。 */
    private final String styleClass;

    LineKind(String styleClass) {
      this.styleClass = styleClass;
    }
  }

  /** 待刷入 UI 的一行输出（携带所属运行 token，旧任务残留输出直接丢弃）。 */
  private record OutputLine(long token, String text, LineKind kind) {
  }

  /** 工作区目录来源（运行时取最新 projectRoot）。 */
  private final Supplier<Path> workspaceSupplier;

  /** 控制台偏好来源（字体、字号、PowerShell 版本）。 */
  private final Supplier<AppSettings.Console> consoleSettingsSupplier;

  /** 当前生效的控制台偏好。 */
  private AppSettings.Console appearance = AppSettings.Console.defaults();

  /** 命令历史（最新的在末尾）。 */
  private final List<String> history = new ArrayList<>();

  /** 当前会话所在目录（cd 后保留，后续命令都在新目录执行）。 */
  private Path currentDirectory;

  /** 上次同步的项目工作区，用来区分“切换工作区”与“会话内 cd”。 */
  private Path syncedWorkspace;

  /** 输出行节点（按插入顺序，超上限删最早）。 */
  private final Deque<Label> lineNodes = new ArrayDeque<>();

  /** 后台线程到 FX 线程的输出队列。 */
  private final Queue<OutputLine> pendingLines = new ConcurrentLinkedQueue<>();

  /** 是否已经安排了一次 FX 批量落行。 */
  private final AtomicBoolean drainScheduled = new AtomicBoolean();

  /** 输出行容器。 */
  private VBox rows;

  /** 输出滚动容器。 */
  private FScrollPane scroll;

  /** 正文选区：支持拖选 / Ctrl+C / 右键复制输出。 */
  private FTextSelection selection;

  /** 应用层键位匹配器（延迟到 build 后补上）。 */
  private FTextSelection.KeyMatcher keyMatcher;

  /** 根节点（build 后非空，供多会话宿主 / 测试获取）。 */
  private VBox paneRoot;

  /** 命令输入框。 */
  private FTextField input;

  /** 输入行（提示符 + 输入框）：命令运行期间隐藏，退出后恢复显示下一轮提示符。 */
  private FFlex inputRow;

  /** 工作目录提示符（同一行显示 cwd + 提示符，与命令行不分隔）。 */
  private Label promptLabel;

  /** 提示符 tooltip（显示完整工作目录）。 */
  private Tooltip promptTooltip;

  /** 当前运行的进程；空闲时为 null。 */
  private Process activeProcess;

  /** 每次成功启动命令递增，用于丢弃旧进程的迟到输出。 */
  private volatile long runToken;

  /** 当前命令是否由用户点 Stop 终止。 */
  private volatile boolean stoppedByUser;

  /** 当前是否有一条命令在跑（仅 FX 线程写，测试读取）。 */
  private boolean running;

  /** 当前历史导航位置；等于 history.size() 表示草稿行。 */
  private int historyIndex;

  /** 进入历史导航前用户正在输入的草稿。 */
  private String historyDraft = "";

  /** 工作台已关闭：丢弃回调并杀掉仍在跑的进程。 */
  private boolean closed;

  /**
   * 兼容旧调用的构造：控制台偏好使用默认值。
   *
   * @param workspaceSupplier 工作区目录来源
   */
  WorkbenchConsoleView(Supplier<Path> workspaceSupplier) {
    this(workspaceSupplier, null);
  }

  /**
   * 构造。
   *
   * @param workspaceSupplier       工作区目录来源；null 或目录不存在时回退进程工作目录
   * @param consoleSettingsSupplier 控制台偏好来源；null 时使用默认值
   */
  WorkbenchConsoleView(Supplier<Path> workspaceSupplier,
                       Supplier<AppSettings.Console> consoleSettingsSupplier) {
    this.workspaceSupplier = workspaceSupplier;
    this.consoleSettingsSupplier = consoleSettingsSupplier;
    this.appearance = readSettings();
  }

  /**
   * 应用新的控制台偏好（字体族 / 字号 / PowerShell 版本）；已在屏幕上的输出与输入同步换字体。
   *
   * @param next 新偏好；null 视为默认值
   */
  @Override
  public void applySettings(AppSettings.Console next) {
    AppSettings.Console resolved = next == null ? AppSettings.Console.defaults() : next;
    if (!Platform.isFxApplicationThread()) {
      Platform.runLater(() -> applySettings(resolved));
      return;
    }
    appearance = resolved;
    applyFontStyles();
  }

  /**
   * 构建控制台面板（只有一体化终端区，无工具条 / Run / Stop 按钮）。
   *
   * @return 抽屉节点
   */
  @Override
  public Node build() {
    VBox pane = new VBox();
    pane.getStyleClass().addAll("fx-drawer-pane", "fx-console-pane");

    // 输出区与输入行放在同一个滚动容器里：工作目录作为输入行提示符，视觉上与原始终端一致。
    VBox output = new VBox();
    output.getStyleClass().add("fx-console-rows");
    output.setCursor(Cursor.TEXT);

    Label prompt = new Label(">");
    prompt.getStyleClass().add("fx-console-prompt");
    prompt.setTextOverrun(OverrunStyle.LEADING_ELLIPSIS);
    prompt.setMaxWidth(360);
    promptTooltip = new Tooltip("");
    Tooltip.install(prompt, promptTooltip);
    FTextField command = new FTextField();
    command.getStyleClass().add("fx-console-input");
    command.setPrefWidth(0);
    command.setMaxWidth(Double.MAX_VALUE);
    command.setOnAction(event -> runCommand());
    command.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
      if (event.getCode() == KeyCode.C && event.isControlDown()) {
        if (running) {
          stopCommand();
          event.consume();
        } else if (input != null && input.getSelectedText() != null
            && !input.getSelectedText().isEmpty()) {
          input.copy();
          event.consume();
        }
      } else if (event.getCode() == KeyCode.UP) {
        historyPrevious();
        event.consume();
      } else if (event.getCode() == KeyCode.DOWN) {
        historyNext();
        event.consume();
      }
    });
    FFlex row = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    row.getStyleClass().add("fx-console-input-row");
    row.add(prompt, command);
    FFlex.setGrow(command, 1);

    VBox terminal = new VBox(output, row);
    terminal.getStyleClass().add("fx-console-terminal");
    FScrollPane outputScroll = FScrollPane.of(terminal).fitToWidth(true).verticalOnly();
    outputScroll.getStyleClass().add("fx-console-output-scroll");
    VBox.setVgrow(outputScroll, Priority.ALWAYS);
    // 选区根覆盖整个终端（输出行 + 输入行提示符）：初始提示符行在未执行过命令时也能拖选复制；
    // 输入框是 Control，选区收集会自动跳过，不影响输入编辑。
    selection = FTextSelection.install(terminal)
        .autoScroll(outputScroll)
        .copyLabel(I18n.get(I18nKeys.CONVERSATION_SELECTION_COPY));
    selection.addMenuAction(I18n.get(I18nKeys.UI_CONSOLE_CLEAR), this::clearOutput);
    if (keyMatcher != null) {
      selection.keyMatcher(keyMatcher);
    }

    // 面板自身可获焦：运行中隐藏输入行后焦点落在面板上，键事件仍走控制台子树，
    // Ctrl+C 才能终止当前命令（也避免后台会话误收其它会话的 Ctrl+C）。
    pane.setFocusTraversable(true);
    pane.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
      if (running && event.getCode() == KeyCode.C && event.isControlDown()
          && !event.isAltDown() && !event.isShiftDown()) {
        stopCommand();
        event.consume();
      }
    });

    pane.getChildren().add(outputScroll);
    // 点击输出文字或空白区域也把焦点交回输入框（更接近原生终端任意位置点击出光标）；
    // 拖选结束时 FTextSelection 会在过滤器里消费 clicked，不会把选区焦点抢走。
    pane.addEventHandler(MouseEvent.MOUSE_CLICKED, this::handleConsoleClicked);
    paneRoot = pane;
    rows = output;
    scroll = outputScroll;
    input = command;
    inputRow = row;
    promptLabel = prompt;
    applyFontStyles();
    refreshWorkspace();
    return pane;
  }

  /** 构建后的根节点；未 build 时为 null。 */
  @Override
  public Node node() {
    return paneRoot;
  }

  /** 刷新输入行提示符里的工作目录（切工作区 / 展开 Console 页签时调用）。 */
  @Override
  public void refreshWorkspace() {
    if (promptLabel == null) {
      syncWorkspaceDirectory();
      return;
    }
    Path dir = resolveCurrentDirectory();
    promptLabel.setText(promptFor(dir, System.getProperty("os.name", "")));
    if (promptTooltip != null) {
      promptTooltip.setText(dir.toString());
    }
    if (selection != null) {
      selection.refresh();
    }
  }

  /** 原生风格提示符：Windows 为 {@code PS <cwd>>}，其它平台为 {@code <cwd> $}。 */
  static String promptFor(Path dir, String osName) {
    String path = dir == null ? "" : dir.toString();
    String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
    return os.contains("win") ? "PS " + path + ">" : path + " $";
  }

  /** 展开 Console 页签 / 命令结束时把焦点交回控制台：空闲时聚焦输入框（光标出现），运行中聚焦面板本身。 */
  @Override
  public void focusInput() {
    if (paneRoot == null) {
      return;
    }
    Platform.runLater(() -> {
      if (paneRoot == null || paneRoot.getScene() == null || !isVisibleInTree(paneRoot)) {
        return;
      }
      if (running || inputRow == null || !inputRow.isVisible()) {
        paneRoot.requestFocus();
      } else if (input != null) {
        input.requestFocus();
        String text = input.getText();
        input.positionCaret(text == null ? 0 : text.length());
      }
    });
  }

  /** 节点自身及所有祖先都可见（页签隐藏 / 抽屉收起时不抢焦点）。 */
  private static boolean isVisibleInTree(Node node) {
    for (Node cursor = node; cursor != null; cursor = cursor.getParent()) {
      if (!cursor.isVisible()) {
        return false;
      }
    }
    return true;
  }

  /**
   * 控制台区域点击：点击输出 / 空白 / 提示符时聚焦输入框并把光标放到末尾；
   * 点击输入框本身与滚动条保持控件默认行为，拖选由选区控制器消费点击事件。
   *
   * @param event 鼠标点击事件
   */
  private void handleConsoleClicked(MouseEvent event) {
    if (event.getButton() != MouseButton.PRIMARY || event.isConsumed()) {
      return;
    }
    if (event.getTarget() instanceof Node target) {
      if (isWithin(input, target) || ancestorOfType(target, ScrollBar.class) != null) {
        return;
      }
    }
    if (running) {
      if (paneRoot != null) {
        paneRoot.requestFocus();
      }
      return;
    }
    if (input == null || inputRow == null || !inputRow.isVisible()) {
      return;
    }
    input.requestFocus();
    String text = input.getText();
    input.positionCaret(text == null ? 0 : text.length());
  }

  /** 判断 node 是否位于 ancestor 子树内（含自身）。 */
  private static boolean isWithin(Node ancestor, Node node) {
    if (ancestor == null || node == null) {
      return false;
    }
    for (Node current = node; current != null; current = current.getParent()) {
      if (current == ancestor) {
        return true;
      }
    }
    return false;
  }

  /** 向上查找指定类型的祖先节点，找不到返回 null。 */
  private static <T extends Node> T ancestorOfType(Node node, Class<T> type) {
    for (Node current = node; current != null; current = current.getParent()) {
      if (type.isInstance(current)) {
        return type.cast(current);
      }
    }
    return null;
  }

  /** 当前是否有命令在运行。 */
  @Override
  public boolean isRunning() {
    return running;
  }

  /** 旧行模式控制台空闲（没有命令运行）时可复用，避免「Run」反复新增页签。 */
  @Override
  public boolean canReuseForExternalCommand() {
    return !closed && !running;
  }

  /** 选区控制器（回归测试用）；未 build 时为 null。 */
  FTextSelection textSelection() {
    return selection;
  }

  /**
   * 设置选区键位（复制 / 取消）；由 Workbench 把应用键位绑定接进来。
   *
   * @param matcher 键位匹配回调
   */
  void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
    keyMatcher = matcher;
    if (selection != null) {
      selection.keyMatcher(matcher);
    }
  }

  /** 应用退出：杀掉仍在运行的子进程并停止接收迟到输出。 */
  @Override
  public void close() {
    closed = true;
    pendingLines.clear();
    destroyProcess(activeProcess);
    activeProcess = null;
    running = false;
  }

  /**
   * 执行输入框里的命令；空白或已有命令运行时忽略。
   */
  void runCommand() {
    if (closed || running || input == null) {
      return;
    }
    String command = input.getText() == null ? "" : input.getText().trim();
    if (command.isEmpty()) {
      return;
    }
    input.clear();
    executeCommand(command);
  }

  /**
   * 由工作台触发运行一条命令（例如文件树 / 页签的「Run in Console」）；需在 FX 线程调用。
   *
   * @param command 已组装好的 Shell 命令
   */
  @Override
  public void runExternalCommand(String command) {
    if (command == null || command.isBlank() || closed) {
      return;
    }
    if (!Platform.isFxApplicationThread()) {
      Platform.runLater(() -> runExternalCommand(command));
      return;
    }
    if (running) {
      return;
    }
    refreshWorkspace();
    executeCommand(command.trim());
  }

  /** 提交一条命令：内置清屏命令直接处理，其余启动 Shell 并回显提示符 + 命令。 */
  private void executeCommand(String command) {
    rememberHistory(command);
    historyIndex = history.size();
    historyDraft = "";
    if ("clear".equalsIgnoreCase(command) || "cls".equalsIgnoreCase(command)) {
      clearOutput();
      return;
    }
    if (selection != null) {
      // 清掉旧选区：运行中 Ctrl+C 应终止命令，而不是被选区键位当成复制吞掉。
      selection.clear();
    }
    Path dir = resolveCurrentDirectory();
    refreshWorkspace();
    String echo = promptLabel == null ? "> " + command : promptLabel.getText() + " " + command;
    String osName = System.getProperty("os.name", "");
    Path directoryAfter = directoryChangeTarget(command, dir, osName);
    Process process;
    try {
      ProcessBuilder builder = new ProcessBuilder(
          commandFor(command, osName, currentSettings().shell()));
      builder.directory(dir.toFile());
      process = builder.start();
    } catch (IOException | RuntimeException failure) {
      appendLine(echo, LineKind.INPUT, true);
      appendLine(I18n.get(I18nKeys.UI_CONSOLE_START_FAILED, safeMessage(failure)),
          LineKind.STDERR, true);
      return;
    }

    long token = ++runToken;
    activeProcess = process;
    stoppedByUser = false;
    running = true;
    setInputRowVisible(false);
    if (paneRoot != null) {
      // 输入行隐藏会丢失焦点：把焦点交给面板，Ctrl+C 事件才能继续进入控制台子树。
      paneRoot.requestFocus();
    }
    appendLine(echo, LineKind.INPUT, true);

    Thread outReader = readerThread("fablecode-console-out", process.getInputStream(),
        LineKind.STDOUT, token);
    Thread errReader = readerThread("fablecode-console-err", process.getErrorStream(),
        LineKind.STDERR, token);
    outReader.start();
    errReader.start();

    Thread waiter = new Thread(() -> {
      int exitCode = -1;
      try {
        exitCode = process.waitFor();
      } catch (InterruptedException interrupted) {
        Thread.currentThread().interrupt();
      }
      joinQuietly(outReader);
      joinQuietly(errReader);
      final int code = exitCode;
      Platform.runLater(() -> finishRun(token, process, code, directoryAfter));
    }, "fablecode-console-wait");
    waiter.setDaemon(true);
    waiter.start();
  }

  /** 停止当前命令（Ctrl+C / Console 页签右键强行停止）：先结束子进程树，再杀 Shell 进程；等待线程收尾后恢复可用。 */
  @Override
  public void stopCommand() {
    Process process = activeProcess;
    if (process == null || !running) {
      return;
    }
    stoppedByUser = true;
    destroyProcess(process);
  }

  /** 清空输出区（只清界面，不影响正在运行的命令）。 */
  private void clearOutput() {
    pendingLines.clear();
    if (rows != null) {
      // 只移除输出行：选区高亮层是挂在 rows 上的辅助节点，不能整表清空。
      for (Label line : lineNodes) {
        rows.getChildren().remove(line);
      }
    }
    lineNodes.clear();
    if (selection != null) {
      selection.clear();
    }
    if (scroll != null) {
      scroll.setVvalue(1.0);
    }
  }

  /**
   * 当前命令退出后在 FX 线程收尾：补齐队列里剩余输出、写退出码、恢复按钮状态。
   *
   * @param token   启动时分配的运行 token
   * @param process 退出的进程
   * @param code    退出码
   */
  private void finishRun(long token, Process process, int code, Path directoryAfter) {
    if (closed || token != runToken || activeProcess != process) {
      return;
    }
    drainPendingForToken(token);
    boolean stopped = stoppedByUser;
    activeProcess = null;
    running = false;
    stoppedByUser = false;
    if (stopped) {
      appendLine(I18n.get(I18nKeys.UI_CONSOLE_STOPPED), LineKind.META, true);
    } else if (code == 0) {
      appendLine(I18n.get(I18nKeys.UI_CONSOLE_EXITED, code), LineKind.META, true);
    } else {
      appendLine(I18n.get(I18nKeys.UI_CONSOLE_EXITED, code), LineKind.STDERR, true);
    }
    if (!stopped && code == 0 && directoryAfter != null && Files.isDirectory(directoryAfter)) {
      currentDirectory = directoryAfter;
    }
    refreshWorkspace();
    // 命令结束（输出已补齐）后才显示下一轮提示符行，并自动把光标交回输入框。
    setInputRowVisible(true);
    focusInput();
  }

  /** 显示 / 隐藏输入行：运行中隐藏，避免命令未完成就提前出现新的起始提示符。 */
  private void setInputRowVisible(boolean visible) {
    if (inputRow == null) {
      return;
    }
    inputRow.setVisible(visible);
    inputRow.setManaged(visible);
    if (selection != null) {
      selection.refresh();
    }
  }

  /** 同步消耗队列中属于当前 token 的全部输出，保证退出码行排在它们后面。 */
  private void drainPendingForToken(long token) {
    OutputLine line;
    while ((line = pendingLines.poll()) != null) {
      if (line.token() == token) {
        appendLine(line.text(), line.kind(), false);
      }
    }
    scrollToTail();
  }

  /** 后台线程读取进程流，逐行投递到 FX 线程。 */
  private Thread readerThread(String name, InputStream stream, LineKind kind, long token) {
    Thread thread = new Thread(() -> {
      try (BufferedReader reader = new BufferedReader(
          new InputStreamReader(stream, StandardCharsets.UTF_8))) {
        String line;
        while ((line = reader.readLine()) != null) {
          enqueueLine(token, line, kind);
        }
      } catch (IOException failure) {
        if (!stoppedByUser && !closed) {
          enqueueLine(token, safeMessage(failure), LineKind.STDERR);
        }
      }
    }, name);
    thread.setDaemon(true);
    return thread;
  }

  /** 后台线程入队一行，按需安排一次 FX 批量落行。 */
  private void enqueueLine(long token, String text, LineKind kind) {
    if (closed) {
      return;
    }
    pendingLines.offer(new OutputLine(token, stripAnsi(text == null ? "" : text), kind));
    if (drainScheduled.compareAndSet(false, true)) {
      Platform.runLater(this::drainLines);
    }
  }

  /** FX 线程分批消费输出队列；用户停在底部时跟随到最新。 */
  private void drainLines() {
    drainScheduled.set(false);
    if (closed || rows == null) {
      pendingLines.clear();
      return;
    }
    boolean follow = lineNodes.isEmpty() || scroll.getVvalue() >= 0.98;
    int processed = 0;
    OutputLine item;
    while (processed < DRAIN_BATCH && (item = pendingLines.poll()) != null) {
      processed++;
      if (item.token() == runToken) {
        appendLine(item.text(), item.kind(), false);
      }
    }
    if (follow) {
      scrollToTail();
    }
    if (!pendingLines.isEmpty() && drainScheduled.compareAndSet(false, true)) {
      Platform.runLater(this::drainLines);
    }
  }

  /**
   * 追加一行输出（仅 FX 线程调用），超出上限淘汰最早一行。
   *
   * @param text   文本
   * @param kind   行类型
   * @param scroll 追加后是否跟底
   */
  private void appendLine(String text, LineKind kind, boolean scroll) {
    if (rows == null) {
      return;
    }
    Label line = new Label(text == null ? "" : text);
    line.getStyleClass().addAll("fx-console-line", kind.styleClass);
    line.setStyle(lineFontStyle());
    line.setWrapText(true);
    line.setMaxWidth(Double.MAX_VALUE);
    rows.getChildren().add(line);
    lineNodes.addLast(line);
    while (lineNodes.size() > MAX_OUTPUT_LINES) {
      rows.getChildren().remove(lineNodes.removeFirst());
      if (selection != null && selection.hasSelection()) {
        selection.clear();
      }
    }
    if (selection != null) {
      // 选区根是整个终端，行是挂在内部 output 容器上的；追加后主动刷新已存在的选区。
      selection.refresh();
    }
    if (scroll) {
      scrollToTail();
    }
  }

  /** 跟随输出底部：先让布局落一帧，再补一帧覆盖自动换行导致的高度变化。 */
  private void scrollToTail() {
    if (scroll == null) {
      return;
    }
    Platform.runLater(() -> {
      if (scroll == null) {
        return;
      }
      scroll.applyCss();
      scroll.layout();
      scroll.setVvalue(1.0);
      Platform.runLater(() -> {
        if (scroll != null) {
          scroll.setVvalue(1.0);
        }
      });
    });
  }

  /** 把命令记入历史（相邻重复不重复记录）。 */
  private void rememberHistory(String command) {
    if (!history.isEmpty() && history.get(history.size() - 1).equals(command)) {
      historyIndex = history.size();
      return;
    }
    history.add(command);
    while (history.size() > HISTORY_LIMIT) {
      history.remove(0);
    }
    historyIndex = history.size();
  }

  /** ↑ 上一条历史命令；首次上翻时保存当前草稿。 */
  private void historyPrevious() {
    if (history.isEmpty() || input == null) {
      return;
    }
    if (historyIndex >= history.size()) {
      historyDraft = input.getText() == null ? "" : input.getText();
    }
    if (historyIndex > 0) {
      historyIndex--;
      setInputText(history.get(historyIndex));
    }
  }

  /** ↓ 下一条历史命令；越过末尾回到草稿。 */
  private void historyNext() {
    if (history.isEmpty() || input == null || historyIndex >= history.size()) {
      return;
    }
    if (historyIndex < history.size() - 1) {
      historyIndex++;
      setInputText(history.get(historyIndex));
    } else {
      historyIndex = history.size();
      setInputText(historyDraft);
    }
  }

  /** 写入输入框并把光标放到末尾。 */
  private void setInputText(String text) {
    input.setText(text == null ? "" : text);
    input.positionCaret(input.getText().length());
  }

  /** 当前会话目录：首次使用或切换项目工作区时取工作区，会话内 cd 后保留新目录。 */
  private Path resolveCurrentDirectory() {
    syncWorkspaceDirectory();
    return currentDirectory;
  }

  /** 项目切换到新工作区或原目录失效时重置会话目录。 */
  private void syncWorkspaceDirectory() {
    Path workspace = resolveWorkspace();
    if (syncedWorkspace == null || !syncedWorkspace.equals(workspace)) {
      syncedWorkspace = workspace;
      currentDirectory = workspace;
    } else if (currentDirectory == null || !Files.isDirectory(currentDirectory)) {
      currentDirectory = workspace;
    }
  }

  /** 项目根目录优先，缺失时回退进程工作目录。 */
  private Path resolveWorkspace() {
    Path dir = null;
    try {
      dir = workspaceSupplier == null ? null : workspaceSupplier.get();
    } catch (RuntimeException ignored) {
      // 工作区读取失败按缺失处理，不让控制台不可用。
    }
    if (dir == null || !Files.isDirectory(dir)) {
      dir = Path.of(System.getProperty("user.dir", "."));
    }
    return dir.toAbsolutePath().normalize();
  }

  /**
   * 解析单纯切换目录的命令（cd / chdir / Set-Location / sl）得到目标目录；
   * 复合命令或非目录命令返回 null。行模式控制台每条命令独立起进程，
   * 需要由会话自己记住 cd 的目标目录，后续命令才能在子目录继续执行。
   *
   * @param command          用户命令
   * @param currentDirectory 当前会话目录
   * @param osName           平台名
   * @return 目标目录（存在且为目录）或 null
   */
  static Path directoryChangeTarget(String command, Path currentDirectory, String osName) {
    if (command == null || currentDirectory == null) {
      return null;
    }
    List<String> words = splitShellWords(command.trim());
    if (words.isEmpty()) {
      return null;
    }
    String name = words.get(0).toLowerCase(Locale.ROOT);
    if (!List.of("cd", "chdir", "set-location", "sl").contains(name)) {
      return null;
    }
    String targetText = null;
    for (int i = 1; i < words.size(); i++) {
      String word = words.get(i);
      String lower = word.toLowerCase(Locale.ROOT);
      if (lower.equals("-path") || lower.equals("-literalpath")
          || lower.equals("-l") || lower.equals("-p")) {
        continue;
      }
      if (word.startsWith("-") && !word.equals("-")) {
        // 其它开关（如 -PassThru）不尝试持久化目录。
        return null;
      }
      if (targetText != null) {
        return null;
      }
      targetText = word;
    }
    if (targetText == null || targetText.isBlank()) {
      // PowerShell / sh 中裸 cd 回到用户主目录。
      Path home = Path.of(System.getProperty("user.home", ".")).toAbsolutePath().normalize();
      return Files.isDirectory(home) ? home : null;
    }
    Path target;
    try {
      if (targetText.equals("~") || targetText.startsWith("~/") || targetText.startsWith("~\\")) {
        Path home = Path.of(System.getProperty("user.home", "."));
        target = targetText.length() <= 2 ? home : home.resolve(targetText.substring(2));
      } else {
        target = Path.of(targetText);
      }
      if (!target.isAbsolute()) {
        target = currentDirectory.resolve(target);
      }
      target = target.toAbsolutePath().normalize();
    } catch (RuntimeException invalidPath) {
      return null;
    }
    return Files.isDirectory(target) ? target : null;
  }

  /** 简单 Shell 分词：支持单/双引号；出现 ; | & < > 等复合语法时返回空列表。 */
  private static List<String> splitShellWords(String command) {
    if (command == null || command.isEmpty()) {
      return List.of();
    }
    List<String> words = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    boolean hasToken = false;
    boolean inSingle = false;
    boolean inDouble = false;
    for (int i = 0; i < command.length(); i++) {
      char ch = command.charAt(i);
      if (inSingle) {
        if (ch == '\'') {
          inSingle = false;
        } else {
          current.append(ch);
        }
        continue;
      }
      if (inDouble) {
        if (ch == '"') {
          inDouble = false;
        } else {
          current.append(ch);
        }
        continue;
      }
      if (ch == '\'') {
        inSingle = true;
        hasToken = true;
        continue;
      }
      if (ch == '"') {
        inDouble = true;
        hasToken = true;
        continue;
      }
      if (ch == ';' || ch == '|' || ch == '&' || ch == '<' || ch == '>') {
        return List.of();
      }
      if (Character.isWhitespace(ch)) {
        if (hasToken) {
          words.add(current.toString());
          current.setLength(0);
          hasToken = false;
        }
        continue;
      }
      current.append(ch);
      hasToken = true;
    }
    if (inSingle || inDouble) {
      return List.of();
    }
    if (hasToken) {
      words.add(current.toString());
    }
    return words;
  }

  /** 读取最新的控制台偏好；来源异常或为空时回退当前值。 */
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

  /** 运行命令前取当前偏好（shell 版本以最新设置为准）。 */
  private AppSettings.Console currentSettings() {
    return consoleSettingsSupplier == null ? appearance : readSettings();
  }

  /** 把当前字体偏好同步到已创建的输出行、输入框和提示符。 */
  private void applyFontStyles() {
    String lineStyle = lineFontStyle();
    if (rows != null) {
      for (Label line : lineNodes) {
        line.setStyle(lineStyle);
      }
    }
    if (input != null) {
      input.setStyle(inputFontStyle());
    }
    if (promptLabel != null) {
      promptLabel.setStyle(fontCss());
    }
  }

  /** 输出行字体样式：自定义字体族 + 字号 + 随字号增长的行高。 */
  private String lineFontStyle() {
    double size = appearance.fontSize();
    return fontCss() + " -fx-min-height: " + number(Math.max(17, size + 5)) + "px;";
  }

  /** 输入框字体样式：与输出行同字号同字体，内嵌在控制台最后一行。 */
  private String inputFontStyle() {
    double size = appearance.fontSize();
    String height = number(Math.max(18, size + 6)) + "px;";
    return fontCss() + " -fx-min-height: " + height + " -fx-pref-height: " + height;
  }

  /** 字体族与字号声明；字体族为空时不写，沿用全局等宽字体栈。 */
  private String fontCss() {
    StringBuilder css = new StringBuilder();
    String family = appearance.fontFamily();
    if (family != null && !family.isBlank()) {
      String monospace = com.fablecode.ui.font.FontCatalog.resolveMonospaceFamily(family);
      if (!monospace.isBlank()) {
        family = monospace;
      } else {
        family = "";
      }
    }
    if (family != null && !family.isBlank()) {
      css.append("-fx-font-family: \"")
          .append(family.replace("\\", "\\\\").replace("\"", "\\\""))
          .append("\", monospace; ");
    }
    css.append("-fx-font-size: ").append(number(appearance.fontSize())).append("px;");
    return css.toString();
  }

  /** 去掉多余的 .0，保留 0.5。 */
  private static String number(double value) {
    return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
  }

  /**
   * 按平台组装单条命令的 Shell 启动参数（包内可见，便于测试）。
   *
   * @param command 用户命令
   * @param osName  平台名（{@code System.getProperty("os.name")}）
   * @return 进程参数列表
   */
  static List<String> commandFor(String command, String osName) {
    return commandFor(command, osName, AppSettings.Console.SHELL_AUTO);
  }

  /**
   * 按平台与 PowerShell 版本设置组装启动参数。
   *
   * @param command      用户命令
   * @param osName       平台名
   * @param shellSetting auto / pwsh / powershell
   * @return 进程参数列表
   */
  static List<String> commandFor(String command, String osName, String shellSetting) {
    String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
    String safe = command == null ? "" : command;
    if (os.contains("win")) {
      // 固定 UTF-8 输出，避免 Windows PowerShell 5.1 的中文输出按 OEM 代码页乱码；
      // PowerShell 7+ 关闭格式化输出的 ANSI 颜色（否则界面会显示 [32;1m 之类的转义残片）。
      String wrapped = "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8; "
          + "$OutputEncoding=[System.Text.Encoding]::UTF8; "
          + "if ($PSVersionTable.PSVersion.Major -ge 7) "
          + "{ $PSStyle.OutputRendering = 'PlainText' }; " + safe;
      return List.of(powerShellExecutable(shellSetting), "-NoProfile", "-ExecutionPolicy",
          "Bypass", "-Command", wrapped);
    }
    return List.of("/bin/sh", "-c", safe);
  }

  /**
   * 按设置选 PowerShell 可执行文件：auto 优先 PATH 中的 pwsh，找不到回退 powershell.exe。
   *
   * @param shellSetting auto / pwsh / powershell
   * @return 可执行文件名
   */
  static String powerShellExecutable(String shellSetting) {
    String shell = shellSetting == null ? "" : shellSetting.trim().toLowerCase(Locale.ROOT);
    if (AppSettings.Console.SHELL_PWSH.equals(shell)) {
      return "pwsh";
    }
    if (AppSettings.Console.SHELL_WINDOWS_POWERSHELL.equals(shell)) {
      return "powershell.exe";
    }
    return onPath("pwsh") ? "pwsh" : "powershell.exe";
  }

  /** 扫描 PATH 判断可执行文件是否存在（用于 auto 选择 PowerShell 7+）。 */
  private static boolean onPath(String name) {
    String pathEnv = System.getenv("PATH");
    if (pathEnv == null || pathEnv.isBlank()) {
      return false;
    }
    for (String entry : pathEnv.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
      if (entry == null || entry.isBlank()) {
        continue;
      }
      try {
        Path dir = Path.of(entry.trim());
        for (String candidate : List.of(name, name + ".exe", name + ".cmd", name + ".bat")) {
          if (Files.isRegularFile(dir.resolve(candidate))) {
            return true;
          }
        }
      } catch (RuntimeException ignored) {
        // 非法 PATH 项直接跳过。
      }
    }
    return false;
  }

  /** 结束进程树：先子后父，任何平台异常都不让它冒到 UI 线程。 */
  private static void destroyProcess(Process process) {
    if (process == null) {
      return;
    }
    try {
      List<ProcessHandle> descendants = new ArrayList<>();
      process.descendants().forEach(descendants::add);
      for (ProcessHandle child : descendants) {
        try {
          child.destroyForcibly();
        } catch (RuntimeException ignored) {
          // 子进程可能已先退出。
        }
      }
    } catch (RuntimeException ignored) {
      // 平台不支持 descendants 时仍继续杀主进程。
    }
    try {
      process.destroyForcibly();
    } catch (RuntimeException ignored) {
      // 进程已退出。
    }
  }

  /** 等待读取线程收尾，避免进程退出但最后几行输出被丢掉。 */
  private static void joinQuietly(Thread thread) {
    if (thread == null) {
      return;
    }
    try {
      thread.join(1500);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  /** 异常消息兜底：空消息用类名，避免界面出现空白错误行。 */
  private static String safeMessage(Throwable throwable) {
    if (throwable == null) {
      return "";
    }
    String message = throwable.getMessage();
    return message == null || message.isBlank()
        ? throwable.getClass().getSimpleName() : message;
  }

  /** ANSI CSI 序列（ESC [ ... 字母终结，含 8 位 CSI）。 */
  private static final java.util.regex.Pattern ANSI_CSI = java.util.regex.Pattern.compile(
      "(?:\\u001B\\[|\\u009B)[0-?]*[ -/]*[@-~]");

  /** ANSI OSC 序列（ESC ] ... BEL 或 ESC \\）。 */
  private static final java.util.regex.Pattern ANSI_OSC = java.util.regex.Pattern.compile(
      "\\u001B\\][^\\u0007\\u001B]*(?:\\u0007|\\u001B\\\\)");

  /** 其它两字节 ESC 转义。 */
  private static final java.util.regex.Pattern ANSI_ESC = java.util.regex.Pattern.compile(
      "\\u001B[@-Z\\\\-_]");

  /**
   * 去掉进程输出里的 ANSI 控制序列（颜色、清行、标题设置等），避免控制台显示 {@code [32;1m}
   * 这类转义残片。
   *
   * @param text 原始文本
   * @return 纯文本
   */
  static String stripAnsi(String text) {
    if (text == null || text.isEmpty()
        || (text.indexOf('\u001B') < 0 && text.indexOf('\u009B') < 0)) {
      return text;
    }
    String cleaned = ANSI_OSC.matcher(text).replaceAll("");
    cleaned = ANSI_CSI.matcher(cleaned).replaceAll("");
    cleaned = ANSI_ESC.matcher(cleaned).replaceAll("");
    return cleaned.indexOf('\u001B') < 0 ? cleaned : cleaned.replace("\u001B", "");
  }
}