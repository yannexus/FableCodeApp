package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fablecode.terminal.pty.PtyBackends;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.components.PopoverItem;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 抽屉 Console 页签的多会话宿主：顶部会话标签条（Console 1 / Console 2 … + 新建按钮），
 * 下面堆叠多个独立会话，默认优先使用 PTY 全屏终端 {@link TerminalConsoleView}（支持 TUI），
 * 平台不支持或启动失败时自动回退旧行模式 {@link WorkbenchConsoleView}。
 *
 * <p>「Run」优先复用当前空闲的 console 会话（不新增页签），当前会话正忙时才新开一个；
   * 关闭最后一个会话时自动补一个空控制台，保证 Console 页签始终可用。页签条可横向滚动
   * （滚轮 / 两端箭头），选中页签会自动滚进视口，+ 新建按钮固定在右侧不随页签滚走。</p>
 */
final class ConsoleDeck {

  /** 控制台后端选择：AUTO 优先 PTY 终端并允许回退；LEGACY 强制旧行模式控制台。 */
  enum Backend {
    AUTO,
    LEGACY
  }

  /** 溢出箭头一次翻动的视口比例。 */
  private static final double OVERFLOW_PAGE_RATIO = 0.8;

  /** 工作区目录来源。 */
  private final Supplier<Path> workspaceSupplier;

  /** 控制台偏好来源。 */
  private final Supplier<AppSettings.Console> consoleSettingsSupplier;

  /** 文本选区键位匹配器。 */
  private final FTextSelection.KeyMatcher keyMatcher;

  /** 后端选择。 */
  private final Backend backend;

  /** 测试 / 自定义 PTY 启动器；null 时使用默认启动器。 */
  private final TerminalSessionStarter terminalStarter;

  /** 根节点。 */
  private final VBox root = new VBox();

  /** 会话标签条宿主（滚动视口 + 固定新建按钮）。 */
  private final HBox sessionBar = new HBox();

  /** 会话页签横向滚动容器（滚动条隐藏，靠滚轮 / 两端箭头滚动）。 */
  private final FScrollPane sessionScroll = new FScrollPane();

  /** 会话页签条（实际放进滚动容器的内容）。 */
  private final HBox sessionStrip = new HBox();

  /** 会话内容堆叠。 */
  private final StackPane stack = new StackPane();

  /** 页签溢出左翻箭头（悬在视口左缘，只有左侧还有被裁页签时出现）。 */
  private final FButton overflowLeft;

  /** 页签溢出右翻箭头（悬在视口右缘，只有右侧还有被裁页签时出现）。 */
  private final FButton overflowRight;

  /** 新建会话按钮（固定在标签条右侧，始终可见）。 */
  private final FButton addButton;

  /** 控制台会话页签右键菜单（停止命令 / 关闭当前 / 关闭其它 / 关闭全部）。 */
  private final FPopover tabMenu = new FPopover().group("console-session-menu");

  /** 按打开顺序排列的会话。 */
  private final List<Session> sessions = new ArrayList<>();

  /** 下一个会话编号（只增不减，避免关闭后重名）。 */
  private int nextNumber = 1;

  /** 当前选中的会话。 */
  private Session active;

  /** 等待布局完成后滚进视口的会话（新建 / 选中时记录）。 */
  private Session pendingReveal;

  /** 是否已排队一次延迟滚入检查，避免布局监听重复排队。 */
  private boolean revealScheduled;

  /** 单个控制台会话。 */
  private static final class Session {
    private int number;
    private Button tab;
    private HBox stripItem;
    private ConsoleSession view;
    private Node node;
  }

  /**
   * 构造（自动后端：支持 PTY 时用新终端，否则旧控制台）。
   *
   * @param workspaceSupplier       工作区目录来源
   * @param consoleSettingsSupplier 控制台偏好来源
   * @param keyMatcher              选区键位匹配器，可为 null
   */
  ConsoleDeck(Supplier<Path> workspaceSupplier,
              Supplier<AppSettings.Console> consoleSettingsSupplier,
              FTextSelection.KeyMatcher keyMatcher) {
    this(workspaceSupplier, consoleSettingsSupplier, keyMatcher, Backend.AUTO, null);
  }

  /**
   * 构造（指定后端，测试 / 预览用）。
   *
   * @param workspaceSupplier       工作区目录来源
   * @param consoleSettingsSupplier 控制台偏好来源
   * @param keyMatcher              选区键位匹配器，可为 null
   * @param backend                 后端选择
   */
  ConsoleDeck(Supplier<Path> workspaceSupplier,
              Supplier<AppSettings.Console> consoleSettingsSupplier,
              FTextSelection.KeyMatcher keyMatcher,
              Backend backend) {
    this(workspaceSupplier, consoleSettingsSupplier, keyMatcher, backend, null);
  }

  /**
   * 构造（完整参数）。
   *
   * @param workspaceSupplier       工作区目录来源
   * @param consoleSettingsSupplier 控制台偏好来源
   * @param keyMatcher              选区键位匹配器，可为 null
   * @param backend                 后端选择
   * @param terminalStarter         自定义 PTY 启动器；null 时使用默认启动器
   */
  ConsoleDeck(Supplier<Path> workspaceSupplier,
              Supplier<AppSettings.Console> consoleSettingsSupplier,
              FTextSelection.KeyMatcher keyMatcher,
              Backend backend,
              TerminalSessionStarter terminalStarter) {
    this.workspaceSupplier = workspaceSupplier;
    this.consoleSettingsSupplier = consoleSettingsSupplier;
    this.keyMatcher = keyMatcher;
    this.backend = backend == null ? Backend.AUTO : backend;
    this.terminalStarter = terminalStarter;
    addButton = FButton.iconOnly(FIcon.of(LucideIcon.Glyph.PLUS, "fx-console-session-add-icon"));
    addButton.getStyleClass().add("fx-console-session-add");
    addButton.tooltip(I18n.get(I18nKeys.UI_CONSOLE_NEW_SESSION));
    addButton.setAccessibleText(I18n.get(I18nKeys.UI_CONSOLE_NEW_SESSION));
    addButton.setOnAction(event -> newSession());

    overflowLeft = overflowButton(LucideIcon.Glyph.CHEVRON_LEFT, "fx-console-session-overflow-left");
    overflowRight = overflowButton(LucideIcon.Glyph.CHEVRON_RIGHT, "fx-console-session-overflow-right");
    overflowLeft.setOnAction(event -> scrollSessionBarBy(-OVERFLOW_PAGE_RATIO));
    overflowRight.setOnAction(event -> scrollSessionBarBy(OVERFLOW_PAGE_RATIO));
  }

  /**
   * 构建并返回会话宿主节点。
   *
   * @return 抽屉 Console 页签节点
   */
  Node build() {
    root.getStyleClass().add("fx-console-deck");

    sessionBar.getStyleClass().add("fx-console-session-bar");
    sessionBar.setAlignment(Pos.CENTER_LEFT);
    sessionBar.setSpacing(2);

    sessionStrip.getStyleClass().add("fx-console-session-strip");
    sessionStrip.setAlignment(Pos.CENTER_LEFT);
    sessionStrip.setSpacing(2);

    sessionScroll.setContent(sessionStrip);
    sessionScroll.setFitToWidth(false);
    sessionScroll.setFitToHeight(true);
    sessionScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    sessionScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    sessionScroll.setPannable(false);
    sessionScroll.setFocusTraversable(false);
    sessionScroll.getStyleClass().add("fx-console-session-scroll");
    FScrollPane.disableViewportCache(sessionScroll);
    sessionScroll.addEventFilter(ScrollEvent.SCROLL, this::handleSessionWheel);
    sessionScroll.hvalueProperty().addListener((observable, oldValue, newValue) -> updateOverflow());
    sessionScroll.viewportBoundsProperty().addListener((observable, oldValue, newValue) -> {
      scheduleReveal();
      updateOverflow();
    });
    sessionStrip.widthProperty().addListener((observable, oldValue, newValue) -> {
      scheduleReveal();
      updateOverflow();
    });

    StackPane scrollHost = new StackPane(sessionScroll, overflowLeft, overflowRight);
    StackPane.setAlignment(overflowLeft, Pos.CENTER_LEFT);
    StackPane.setAlignment(overflowRight, Pos.CENTER_RIGHT);
    HBox.setHgrow(scrollHost, Priority.ALWAYS);
    sessionBar.getChildren().addAll(scrollHost, addButton);

    VBox.setVgrow(stack, Priority.ALWAYS);
    root.getChildren().addAll(sessionBar, stack);
    if (sessions.isEmpty()) {
      Session first = createSession();
      selectSession(first);
    }
    return root;
  }

  /** 新建并选中一个空控制台会话。 */
  void newSession() {
    selectSession(createSession());
  }

  /**
   * 在当前控制台执行命令：优先复用当前空闲会话（不新增页签）；当前会话正忙或尚未就绪时
   * 才新开一个会话，避免把命令输入到运行中的进程里。
   *
   * @param command 已组装好的 Shell 命令
   */
  void runInConsole(String command) {
    if (command == null || command.isBlank()) {
      return;
    }
    Session session = active;
    if (session == null || !session.view.canReuseForExternalCommand()) {
      session = createSession();
    }
    selectSession(session);
    session.view.refreshWorkspace();
    session.view.runExternalCommand(command);
    session.view.focusInput();
  }

  /** 刷新所有会话的提示符工作目录。 */
  void refreshWorkspace() {
    for (Session session : sessions) {
      session.view.refreshWorkspace();
    }
  }

  /** 聚焦当前会话输入框。 */
  void focusInput() {
    if (active != null) {
      active.view.focusInput();
    }
  }

  /**
   * 应用控制台偏好到全部会话。
   *
   * @param next 新偏好
   */
  void applySettings(AppSettings.Console next) {
    for (Session session : sessions) {
      session.view.applySettings(next);
    }
  }

  /** 应用退出：终止所有会话里的活跃进程并收起右键菜单。 */
  void close() {
    tabMenu.hide();
    for (Session session : sessions) {
      session.view.close();
    }
  }

  /** 当前会话数量（测试用）。 */
  int sessionCount() {
    return sessions.size();
  }

  /** 当前会话视图（测试用）。 */
  ConsoleSession activeView() {
    return active == null ? null : active.view;
  }

  /** 新建一个会话节点并挂进堆叠区（尚未选中）。 */
  private Session createSession() {
    Session session = new Session();
    session.number = nextNumber++;
    if (preferTerminal()) {
      TerminalConsoleView terminal = new TerminalConsoleView(
          workspaceSupplier, consoleSettingsSupplier, keyMatcher, terminalStarter);
      session.view = terminal;
      session.node = terminal.build();
    } else {
      WorkbenchConsoleView legacy =
          new WorkbenchConsoleView(workspaceSupplier, consoleSettingsSupplier);
      legacy.setKeyMatcher(keyMatcher);
      session.view = legacy;
      session.node = legacy.build();
    }
    session.node.setManaged(false);
    session.node.setVisible(false);
    stack.getChildren().add(session.node);

    Button tab = new Button(I18n.get(I18nKeys.UI_CONSOLE_SESSION, session.number));
    tab.getStyleClass().add("fx-console-session-tab");
    tab.setFocusTraversable(false);
    tab.setOnAction(event -> selectSession(session));
    Button close = new Button("\u00d7");
    close.getStyleClass().add("fx-console-session-close");
    close.setFocusTraversable(false);
    close.setAccessibleText(I18n.get(I18nKeys.UI_CONSOLE_CLOSE_SESSION));
    close.setOnAction(event -> closeSession(session));
    HBox item = new HBox(tab, close);
    item.getStyleClass().add("fx-console-session-item");
    item.setAlignment(Pos.CENTER);
    item.setOnContextMenuRequested(event -> {
      selectSession(session);
      showSessionMenu(session, item, event);
      event.consume();
    });
    session.tab = tab;
    session.stripItem = item;
    // 页签首次完成布局后宽度才非零，此时若仍是待揭示会话则补做滚入视口。
    item.boundsInParentProperty().addListener((observable, oldBounds, newBounds) -> {
      if (pendingReveal == session) {
        scheduleReveal();
      }
    });
    sessions.add(session);
    sessionStrip.getChildren().add(item);
    updateTabs();
    return session;
  }

  /** 是否优先使用 PTY 全屏终端：自定义启动器或当前平台支持原生 PTY。 */
  private boolean preferTerminal() {
    if (backend == Backend.LEGACY) {
      return false;
    }
    return terminalStarter != null || PtyBackends.isSupported();
  }

  /**
   * 控制台页签右键菜单：停止当前命令、关闭当前 / 其它 / 全部会话。
   *
   * @param session 被右击的控制台会话
   * @param anchor  页签节点（提供浮层承载层）
   * @param event   右键事件
   */
  private void showSessionMenu(Session session, Node anchor, ContextMenuEvent event) {
    tabMenu.clear();
    tabMenu.addTitle(I18n.get(I18nKeys.UI_CONSOLE_SESSION, session.number));
    PopoverItem stop = tabMenu.addItem(I18n.get(I18nKeys.UI_CONSOLE_STOP_COMMAND), null,
        () -> session.view.stopCommand());
    stop.setDisable(!session.view.isRunning());
    tabMenu.addItem(I18n.get(I18nKeys.UI_CONSOLE_CLOSE_SESSION), null,
        () -> closeSession(session));
    PopoverItem closeOthers = tabMenu.addItem(I18n.get(I18nKeys.UI_CONSOLE_CLOSE_OTHERS), null,
        () -> closeOtherSessions(session));
    closeOthers.setDisable(sessions.size() <= 1);
    tabMenu.addItem(I18n.get(I18nKeys.UI_CONSOLE_CLOSE_ALL), null, this::closeAllSessions);
    tabMenu.showAt(anchor, event.getScreenX(), event.getScreenY());
  }

  /** 选中指定会话：只显示它的内容节点，并刷新标签条选中态与视口位置。 */
  private void selectSession(Session session) {
    if (session == null || !sessions.contains(session)) {
      return;
    }
    active = session;
    for (Session candidate : sessions) {
      boolean selected = candidate == session;
      candidate.node.setVisible(selected);
      candidate.node.setManaged(selected);
    }
    updateTabs();
    session.view.focusInput();
  }

  /** 关闭会话：结束其活跃进程；若关闭的是当前会话则切到相邻会话，空时补新会话。 */
  private void closeSession(Session session) {
    if (session == null || !sessions.contains(session)) {
      return;
    }
    int index = sessions.indexOf(session);
    boolean wasActive = session == active;
    sessions.remove(session);
    stack.getChildren().remove(session.node);
    sessionStrip.getChildren().remove(session.stripItem);
    session.view.close();
    if (sessions.isEmpty()) {
      active = null;
      Session replacement = createSession();
      selectSession(replacement);
      return;
    }
    updateTabs();
    if (wasActive) {
      selectSession(sessions.get(Math.min(index, sessions.size() - 1)));
    }
  }

  /**
   * 关闭除指定会话外的全部会话，保留并选中当前右击的会话。
   *
   * @param keep 要保留的会话
   */
  private void closeOtherSessions(Session keep) {
    if (keep == null || !sessions.contains(keep)) {
      return;
    }
    for (Session candidate : new ArrayList<>(sessions)) {
      if (candidate != keep) {
        closeSession(candidate);
      }
    }
    if (sessions.contains(keep)) {
      selectSession(keep);
    }
  }

  /** 关闭全部会话，并补一个新的空控制台。 */
  private void closeAllSessions() {
    List<Session> snapshot = new ArrayList<>(sessions);
    sessions.clear();
    active = null;
    for (Session session : snapshot) {
      stack.getChildren().remove(session.node);
      sessionStrip.getChildren().remove(session.stripItem);
      session.view.close();
    }
    Session replacement = createSession();
    selectSession(replacement);
  }

  /** 刷新标签选中态，并确保当前页签滚进可见区域。 */
  private void updateTabs() {
    for (Session session : sessions) {
      session.tab.getStyleClass().remove("on");
      if (session == active) {
        session.tab.getStyleClass().add("on");
      }
      Node close = session.stripItem.getChildren().size() > 1
          ? session.stripItem.getChildren().get(1) : null;
      if (close != null) {
        close.setVisible(true);
        close.setManaged(true);
      }
    }
    Session selected = active;
    if (selected != null) {
      pendingReveal = selected;
    }
    scheduleReveal();
    Platform.runLater(this::updateOverflow);
  }

  /**
   * 造一个页签溢出翻页箭头。
   *
   * @param glyph         图标（左 / 右 chevron）
   * @param directionClass 方向样式类
   * @return 箭头按钮
   */
  private static FButton overflowButton(LucideIcon.Glyph glyph, String directionClass) {
    FButton button = FButton.iconOnly(FIcon.of(glyph, "fx-console-session-overflow-icon"));
    button.getStyleClass().addAll("fx-console-session-overflow", directionClass);
    button.setFocusTraversable(false);
    button.setVisible(false);
    return button;
  }

  /** 按视口比例横向滚动画廊。 */
  private void scrollSessionBarBy(double ratio) {
    double viewport = sessionScroll.getViewportBounds().getWidth();
    double max = sessionStrip.getWidth() - viewport;
    if (viewport <= 0 || max <= 0) {
      return;
    }
    sessionScroll.setHvalue(clamp(sessionScroll.getHvalue() + ratio * viewport / max));
  }

  /**
   * 滚轮映射为页签条横向滚动；竖向滚轮优先，平板横向滑动也支持。
   *
   * @param event 滚动事件
   */
  private void handleSessionWheel(ScrollEvent event) {
    double delta = Math.abs(event.getDeltaY()) >= Math.abs(event.getDeltaX())
        ? event.getDeltaY() : event.getDeltaX();
    if (delta == 0) {
      return;
    }
    double viewport = sessionScroll.getViewportBounds().getWidth();
    double max = sessionStrip.getWidth() - viewport;
    if (max <= 0) {
      return;
    }
    sessionScroll.setHvalue(clamp(sessionScroll.getHvalue() + delta / max));
    event.consume();
  }

  /** 按当前滚动位置更新左右溢出箭头的显隐。 */
  private void updateOverflow() {
    double viewport = sessionScroll.getViewportBounds().getWidth();
    boolean overflow = viewport > 0 && sessionStrip.getWidth() - viewport > 0.5;
    double hvalue = sessionScroll.getHvalue();
    overflowLeft.setVisible(overflow && hvalue > 0.001);
    overflowRight.setVisible(overflow && hvalue < 0.999);
  }

  /** 排队在下一次事件循环（布局完成后）尝试滚入当前会话并刷新箭头。 */
  private void scheduleReveal() {
    if (pendingReveal == null || revealScheduled) {
      return;
    }
    revealScheduled = true;
    Platform.runLater(() -> {
      revealScheduled = false;
      revealPending();
      updateOverflow();
    });
  }

  /**
   * 尝试把待揭示的会话滚进视口；布局前视口 / 页签条宽度为 0 或页签尚未排好位置时保留待办，
   * 等后续布局监听再次触发，避免新建会话时滚到错误位置或完全不滚。
   */
  private void revealPending() {
    Session session = pendingReveal;
    if (session == null) {
      return;
    }
    if (!sessions.contains(session)) {
      pendingReveal = null;
      return;
    }
    double viewport = sessionScroll.getViewportBounds().getWidth();
    double max = sessionStrip.getWidth() - viewport;
    if (viewport <= 0 || max <= 0) {
      return;
    }
    javafx.geometry.Bounds bounds = session.stripItem.getBoundsInParent();
    if (bounds.getWidth() <= 0) {
      return;
    }
    pendingReveal = null;
    double left = sessionScroll.getHvalue() * max;
    double right = left + viewport;
    double itemLeft = bounds.getMinX();
    double itemRight = bounds.getMaxX();
    if (itemLeft < left) {
      sessionScroll.setHvalue(clamp((itemLeft - 6) / max));
    } else if (itemRight > right) {
      sessionScroll.setHvalue(clamp((itemRight - viewport + 6) / max));
    }
  }

  /** 夹到 [0,1]。 */
  private static double clamp(double value) {
    return Math.max(0, Math.min(1, value));
  }
}