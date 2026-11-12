package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AcpConfigConflictException;
import com.fablecode.agent.AcpConfigRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogSystem;
import com.fablecode.session.SessionIndex;
import com.fablecode.session.SessionRecord;
import com.fablecode.session.SessionTimeFormat;
import com.fablecode.runtime.AppPaths;
import com.fablecode.settings.AppSettings;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.components.FActivityBar;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FDrawer;
import com.fablecode.ui.components.FIconButton;
import com.fablecode.ui.components.FPopover;
import com.fablecode.ui.components.FScrollPane;
import com.fablecode.ui.components.FSidePanel;
import com.fablecode.ui.components.FStatusBar;
import com.fablecode.ui.components.FTabBar;
import com.fablecode.ui.components.FTabItem;
import com.fablecode.ui.components.FTextField;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.dialog.FxDialog;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import com.fablecode.ui.shell.WorkbenchModel.LogEntry;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fablecode.workspace.FileContent;
import com.fablecode.workspace.WorkspaceService;
import com.fablecode.workspace.WorkspaceSnapshot;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;

/**
 * 工作台主体：标题栏内容 + 活动栏 + 左右面板 + 中央页签区 + 状态栏。
 *
 * <p>
 * 页签是中央区的唯一入口（{@code UI_DESIGN.md} §3.4）：会话、代码文件、设置共用一条页签栏；
 * 关掉最后一个页签进入空态，但页签栏保留。所有场景都由同一套真实控件搭出来，
 * 预览 fixture 只负责提供数据（{@code -Dfablecode.preview=...}）。
 * </p>
 */
public final class Workbench extends StackPane {

  /** 左面板：工作区。 */
  private static final String PANEL_WORKSPACE = "workspace";

  /** 左面板：会话列表。 */
  private static final String PANEL_SESSIONS = "sessions";

  /** 右面板：源码管理。 */
  private static final String PANEL_GIT = "git";

  /** 底部活动栏入口：设置。 */
  private static final String ITEM_SETTINGS = "settings";

  /** 抽屉页签 id：活动。 */
  private static final String DRAWER_ACTIVITY = "activity";

  /** 抽屉页签 id：输出。 */
  private static final String DRAWER_OUTPUT = "output";

  /** 抽屉页签 id：日志。 */
  private static final String DRAWER_LOGS = "logs";

  /** 状态栏按钮选中类。 */
  private static final String ON = "on";

  /** 状态栏图标边长。 */
  private static final double STATUS_ICON = 13;

  /** 抽屉图标边长。 */
  private static final double DRAWER_ICON = 14;

  /** 活动栏图标边长。 */
  private static final double ACTIVITY_ICON = 20;

  /** 面板空态图标边长。 */
  private static final double PANEL_ICON = 24;

  /** 会话空态图标边长。 */
  private static final double EMPTY_ICON = 28;

  /** 页签图标边长。 */
  private static final double TAB_ICON = 14;

  /** 根布局。 */
  private final VBox root = new VBox();

  /**
   * 模态子窗口的压暗层（不承载弹窗本体：弹窗是独立的 owned 窗口）。
   *
   * <p>
   * 只有 {@code FxDialog} 打开期间才被加上 {@code .f-dialog-dim}（半透明暗色），
   * 关闭即摘掉。平时完全透明、也不参与命中（{@code mouseTransparent}）。
   * </p>
   */
  private final StackPane overlay = new StackPane();

  /** 页签管理浮层（复用实例，见 {@link #rebuildTabMenu()}）。 */
  private final com.fablecode.ui.components.FPopover tabMenuPopover =
      new com.fablecode.ui.components.FPopover();

  /** 左侧活动栏。 */
  private final FActivityBar leftBar = new FActivityBar(FActivityBar.Side.LEFT);

  /** 右侧活动栏。 */
  private final FActivityBar rightBar = new FActivityBar(FActivityBar.Side.RIGHT);

  /** 左面板。 */
  private final FSidePanel leftPanel = new FSidePanel(FSidePanel.Side.LEFT);

  /** 右面板。 */
  private final FSidePanel rightPanel = new FSidePanel(FSidePanel.Side.RIGHT);

  /** 中央页签栏。 */
  private final FTabBar tabBar = new FTabBar();

  /** 页签内容宿主。 */
  private final StackPane paneHost = new StackPane();

  /** 状态栏。 */
  private final FStatusBar statusBar = new FStatusBar();

  /** 底部抽屉。 */
  private final FDrawer drawer = new FDrawer();

  /** 中央区（页签栏 + 内容 + 抽屉）；抽屉高度上限要读它的高度。 */
  private VBox centerBox;

  /** 页签 id → 内容。 */
  private final Map<String, Node> panes = new LinkedHashMap<>();

  /** 抽屉页签 id → 内容。 */
  private final Map<String, Node> drawerPanes = new LinkedHashMap<>();

  /** 生产抽屉：活动行容器（行按 toolCallId 就地替换）。 */
  private final VBox activityRows = new VBox();

  /** 生产抽屉：活动行节点缓存，键为 toolCallId。 */
  private final Map<String, Node> activityRowNodes = new LinkedHashMap<>();

  /** 生产抽屉：Agent stderr 行容器。 */
  private final VBox outputLines = new VBox();

  /** 生产抽屉：stderr 行环形队列（只保留最近 2000 行）。 */
  private final Deque<Node> outputQueue = new ArrayDeque<>();

  /** 生产抽屉：活动空态标签（有行时隐藏）。 */
  private Label activityEmpty;

  /** 生产抽屉：活动滚动容器。 */
  private FScrollPane activityScroll;

  /** 生产抽屉：输出滚动容器。 */
  private FScrollPane outputScroll;

  /** 生产抽屉：日志行容器。 */
  private VBox logRows;

  /** 生产抽屉：日志滚动容器。 */
  private FScrollPane logScroll;

  /** 生产抽屉：日志计数标签。 */
  private Label logCount;

  /** Logs 的 Follow 图标按钮；上滚自动关闭时同步取消高亮。 */
  private FIconButton logFollowButton;

  /** Logs 是否自动跟随底部。 */
  private boolean logFollowing = true;

  /** 正在程序化滚底：此期间的 vvalue 变化不是用户上滚，不关闭 Follow。 */
  private boolean logAutoScroll;

  /** 清空 Logs 后使已排队的旧 UI 回调失效。 */
  private long logEpoch;

  /** Activity / Output 是否自动跟随底部。 */
  private boolean activityFollowing = true;
  private boolean outputFollowing = true;

  /** 生产抽屉：日志监听器已注册。 */
  private boolean logListenerBound;

  /** 稳定的日志监听器引用，便于注销。 */
  private final com.fablecode.logging.LogListener logListener = this::onLogEvent;

  /** stderr 保留行数上限。 */
  private static final int OUTPUT_MAX_LINES = 2_000;

  /** 最近工作区最多展示 / 保存的数量。 */
  private static final int MAX_RECENT_WORKSPACES = 5;

  /** 工作区文件树。 */
  private final WorkspacePanelView workspaceView = new WorkspacePanelView();

  /** 会话列表。 */
  private final SessionsPanelView sessionsView = new SessionsPanelView();

  /** Git 面板。 */
  private final GitPanelView gitPanel = new GitPanelView();

  /** 当前会话页（没有会话页签时为 null）。 */
  private SessionPane sessionPane;

  /** 生产路径的会话服务接线；预览场景为 null（AGENTS.md §6.3 第 8 条：fixture 不接生产路径）。 */
  private SessionController sessionController;

  /** 分支确认框去重；执行期间阻止新任务和目录切换。 */
  private boolean branchSwitchPending;

  /** 当前分支确认窗口，关闭工作台时一并释放。 */
  private FxDialog branchDialog;

  /** 是否正在后台切换分支。 */
  private boolean branchSwitching;


  /** 标题栏项目按钮的浮层（Open folder… + 当前工作区）。 */
  private final FPopover projectPopover = new FPopover();

  /** 工作区服务：目录扫描 / 文件读取 / Git 汇总。 */
  private final WorkspaceService workspaceService = new WorkspaceService();

  /** 工作区后台线程：扫描与 Git 命令不占 JavaFX 应用线程。 */
  private final ExecutorService workspaceExecutor = Executors.newSingleThreadExecutor(runnable -> {
    Thread thread = new Thread(runnable, "fablecode-workspace");
    thread.setDaemon(true);
    return thread;
  });

  /** 当前项目根目录；预览场景为 null。 */
  private Path projectRoot;

  /** 最近一次工作区扫描结果。 */
  private WorkspaceSnapshot workspace;

  /** 配置里的 Agent（生产路径）。 */
  private List<Agent> configuredAgents = List.of();

  /** 默认 Agent id。 */
  private String defaultAgentId = "";

  /** Agent 目录：Agents 表格与输入器共用的投影（配置 → 表格行）。 */
  private AgentCatalog agentCatalog = new AgentCatalog(null);

  /** 当前生效的 Agent 配置（设置页打开时作为草稿起点）。 */
  private AcpConfig agentConfig = new AcpConfig(1, "", List.of());

  /** 会话索引（{@code data/sessions.json}）；预览路径为 {@code null}，不读不写。 */
  private SessionIndex sessionIndex;

  /** 最近一次读到的会话记录（点击恢复时需要 cwd / Agent）。 */
  private final Map<String, SessionRecord> sessionRecords = new LinkedHashMap<>();

  /** 左栏当前显示顺序；普通刷新不因时间文本变化而重排，只有最新活动才置顶。 */
  private final List<String> sessionOrder = new ArrayList<>();

  /** 载入 {@code acp.json} 时的 mtime；保存时作为冲突检测的期望值（{@code null} 表示文件不存在）。 */
  private Instant agentConfigMtime;

  /** 所有刷新入口共用的请求门禁，只在 JavaFX 线程访问。 */
  private final com.fablecode.workspace.WorkspaceRefreshGate workspaceRefreshGate =
      new com.fablecode.workspace.WorkspaceRefreshGate();

  /** Git / 工作区自动刷新定时器；间隔由 settings.git.statusRefreshIntervalSec 决定。 */
  private final javafx.animation.Timeline workspaceRefreshTimer = new javafx.animation.Timeline();

  /** 关闭后不再排队刷新。 */
  private boolean closed;

  /** 设置页。 */
  private SettingsPane settingsPane;

  /** 抽屉当前页签。 */
  private String activeDrawer = DRAWER_ACTIVITY;

  /** 标题栏会话名。 */
  private final Label titleSession = new Label();

  /** 标题栏会话状态。 */
  private final Label titleAgent = new Label();

  /** 标题栏状态点。 */
  private final Region titleDot = new Region();

  /** 标题栏项目名。 */
  private final Label projectName = new Label("fablecode");

  /** 预览场景名。 */
  private String preview = "";

  /** 程序化同步活动栏选中态时，抑制回调（避免「select → toggle → 收起」）。 */
  private boolean syncingBar;

  /** 状态栏按钮。 */
  private FButton statusActivity;
  private FButton statusGit;

  /**
   * 生产入口：没有会话、没有打开目录，界面如实显示空态。
   */
  public Workbench() {
    this("");
  }

  /**
   * 搭工作台，可选装预览场景。
   *
   * @param preview 预览场景名（空串＝生产空态）
   */
  public Workbench(String preview) {
    this.preview = preview == null ? "" : preview;
    getStyleClass().add("fx-workbench-shell");
    root.getStyleClass().add("fx-workbench");
    overlay.setPickOnBounds(false);
    overlay.setMouseTransparent(true);
    StackPane.setAlignment(overlay, Pos.CENTER);
    overlay.setVisible(true);

    centerBox = buildCenter();
    // 面板与中央区之间各夹一个 9px 命中带（StackPane 覆盖层，不占布局）：
    // 原型 .panel-resizer 贴面板内缘，默认透明，只在 hover / 聚焦 / 拖动时显 1px 强调线
    StackPane leftWrap = wrapPanel(leftPanel);
    StackPane rightWrap = wrapPanel(rightPanel);
    HBox main = new HBox(leftBar, leftWrap, centerBox, rightWrap, rightBar);
    HBox.setHgrow(centerBox, Priority.ALWAYS);
    centerBox.setPrefWidth(0);
    VBox.setVgrow(main, Priority.ALWAYS);
    root.getChildren().addAll(main, statusBar);

    getChildren().addAll(root, overlay);

    // 窗口变窄 / 展开关闭任一侧后，把已有宽度夹回动态上限
    // 只在窗口宽度有效时夹取：场景首次布局会先报 0 / 很小的宽度，
    // 那时夹一次会把两侧面板直接压到最小值，之后再也不会长回来。
    root.widthProperty().addListener((obs, oldValue, value) -> {
      if (value.doubleValue() >= 900) {
        clampPanelWidths();
      }
    });
    leftPanel.collapsedProperty().addListener((obs, oldValue, value) -> clampPanelWidths());
    rightPanel.collapsedProperty().addListener((obs, oldValue, value) -> clampPanelWidths());
    // 窗口变矮时把抽屉夹回上限（上缘距中央区顶部至少 10px，且不压穿会话宿主）。
    centerBox.heightProperty().addListener((obs, oldValue, value) -> {
      if (value.doubleValue() > 0 && !drawer.isCollapsed()) {
        double limit = maxDrawerHeight();
        if (drawer.drawerHeight() > limit) {
          drawer.setDrawerHeight(limit, limit);
        }
      }
    });

    initActivityBars();
    initPanels();
    initDrawer();
    if (preview.isBlank()) {
      bindLogStream();
    }
    initStatusBar();
    applyScene();
  }

  /**
   * 面板包装：面板 + 内缘 9px 命中带。
   *
   * <p>
   * 命中带不参与布局（StackPane 覆盖在面板边缘），所以默认截图零位移；
   * 宽度只改面板的 prefWidth，min / max 仍按 §3.2 的 220-360 / 240-400 钳制。
   * </p>
   *
   * @param panel 面板
   * @return 包装层
   */
  private StackPane wrapPanel(FSidePanel panel) {
    boolean atRight = panel.side() == FSidePanel.Side.LEFT;
    Region handle = new Region();
    handle.getStyleClass().addAll("f-panel-resizer",
        atRight ? "f-panel-resizer-right" : "f-panel-resizer-left");
    // 命中带宽度按面板侧别：左面板内缘同侧站着纵向滚动条，9px 会把 6px 的滑块整条压住
    // （点滚动条变成拖宽度），收窄到 4px——只压住滑块外侧 2px，剩 4px 仍可拖动；
    // 右面板命中带在左缘、那里是 12px 的空白内边距，保持 9px。原型 .panel.left .panel-resizer 同步。
    double bandWidth = atRight ? 4 : 9;
    handle.setMinWidth(bandWidth);
    handle.setPrefWidth(bandWidth);
    handle.setMaxWidth(bandWidth);
    handle.setCursor(javafx.scene.Cursor.H_RESIZE);
    handle.setFocusTraversable(true);

    StackPane wrap = new StackPane(panel, handle);
    StackPane.setAlignment(handle, atRight ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
    // 折叠时整列（含命中带）一起让位
    wrap.visibleProperty().bind(panel.visibleProperty());
    wrap.managedProperty().bind(panel.managedProperty());

    final double[] start = new double[2];
    final javafx.css.PseudoClass resizing = javafx.css.PseudoClass.getPseudoClass("resizing");
    handle.setOnMousePressed(event -> {
      start[0] = event.getSceneX();
      start[1] = panel.panelWidth();
      handle.pseudoClassStateChanged(resizing, true);
      event.consume();
    });
    handle.setOnMouseDragged(event -> {
      double delta = event.getSceneX() - start[0];
      double target = atRight ? start[1] + delta : start[1] - delta;
      panel.setPanelWidth(Math.min(target, maxPanelWidth(panel)));
      event.consume();
    });
    handle.setOnMouseReleased(event -> handle.pseudoClassStateChanged(resizing, false));
    handle.setOnMouseClicked(event -> {
      if (event.getClickCount() == 2) {
        panel.resetPanelWidth();
      }
    });
    handle.setOnKeyPressed(event -> {
      double step = event.isShiftDown() ? 48 : 16;
      switch (event.getCode()) {
        case LEFT -> panel.setPanelWidth(panel.panelWidth() + (atRight ? -step : step));
        case RIGHT -> panel.setPanelWidth(panel.panelWidth() + (atRight ? step : -step));
        case HOME -> panel.resetPanelWidth();
        default -> {
          return;
        }
      }
      event.consume();
    });
    return wrap;
  }

  /**
   * 面板的动态上限：可用宽 - 另一侧宽 - 中央区硬底 320（原型 §3.2）。
   *
   * @param panel 面板
   * @return 上限（不小于该面板的最小宽度）
   */
  private double maxPanelWidth(FSidePanel panel) {
    FSidePanel other = panel == leftPanel ? rightPanel : leftPanel;
    double free = Math.max(0, root.getWidth() - 96);
    double otherWidth = other.isCollapsed() ? 0 : other.panelWidth();
    double dynamic = free - otherWidth - 320;
    return Math.max(panel.side().minWidth(),
        Math.min(panel.side().maxWidth(), dynamic));
  }

  /**
   * 把两侧面板宽度夹回动态上限（窗口变窄 / 另一侧展开后调用）。
   */
  private void clampPanelWidths() {
    // 窗口还没布局（宽度 0 / 很小）时不算：否则启动期一次夹取会把面板直接压到最小值
    if (root.getWidth() < 900) {
      return;
    }
    // 降级顺序（原型 §3.2）：先委屈右侧、再委屈左侧；上限随另一侧宽度与窗口宽变化
    if (!rightPanel.isCollapsed()) {
      rightPanel.setPanelWidth(Math.min(rightPanel.panelWidth(), maxPanelWidth(rightPanel)));
    }
    if (!leftPanel.isCollapsed()) {
      leftPanel.setPanelWidth(Math.min(leftPanel.panelWidth(), maxPanelWidth(leftPanel)));
    }
  }

  /**
   * 中央内容包装：内容宿主 + 下缘 9px 抽屉命中带。
   *
   * <p>
   * 命中带要留在抽屉**外侧**（原型 §3.2）：抽屉上缘是自己的 32px 标签条，
   * 覆盖上去会让点页签的上半截变成拖高度。落在内容宿主下缘即输入器的底部留白，
   * 不占布局，默认截图零位移。
   * </p>
   *
   * @return 包装层
   */
  private StackPane wrapPaneHost() {
    Region handle = new Region();
    handle.getStyleClass().add("f-drawer-resizer");
    handle.setMinHeight(9);
    handle.setPrefHeight(9);
    handle.setMaxHeight(9);
    handle.setMaxWidth(Double.MAX_VALUE);
    handle.setCursor(javafx.scene.Cursor.V_RESIZE);
    handle.setFocusTraversable(true);

    StackPane wrap = new StackPane(paneHost, handle);
    // 保留会话头 / 输入器的最小布局空间；抽屉不能通过压缩 paneHost 让内容溢出并遮住页签栏。
    wrap.setMinHeight(0);
    wrap.setMaxHeight(Double.MAX_VALUE);
    wrap.setClip(new javafx.scene.shape.Rectangle());
    javafx.scene.shape.Rectangle clip = (javafx.scene.shape.Rectangle) wrap.getClip();
    clip.widthProperty().bind(wrap.widthProperty());
    clip.heightProperty().bind(wrap.heightProperty());
    StackPane.setAlignment(handle, Pos.BOTTOM_CENTER);
    // 抽屉折叠时命中带一起隐藏：此时抽屉由状态栏打开，没有可拖的上缘
    handle.visibleProperty().bind(drawer.visibleProperty());
    handle.managedProperty().bind(drawer.visibleProperty());

    final double[] start = new double[2];
    final javafx.css.PseudoClass resizing = javafx.css.PseudoClass.getPseudoClass("resizing");
    handle.setOnMousePressed(event -> {
      start[0] = event.getSceneY();
      start[1] = drawer.drawerHeight();
      handle.pseudoClassStateChanged(resizing, true);
      event.consume();
    });
    handle.setOnMouseDragged(event -> {
      double delta = event.getSceneY() - start[0];
      drawer.setDrawerHeight(start[1] - delta, maxDrawerHeight());
      event.consume();
    });
    handle.setOnMouseReleased(event -> handle.pseudoClassStateChanged(resizing, false));
    handle.setOnMouseClicked(event -> {
      if (event.getClickCount() == 2) {
        drawer.resetDrawerHeight();
      }
    });
    handle.setOnKeyPressed(event -> {
      double step = event.isShiftDown() ? 48 : 16;
      switch (event.getCode()) {
        case UP -> drawer.setDrawerHeight(drawer.drawerHeight() + step, maxDrawerHeight());
        case DOWN -> drawer.setDrawerHeight(drawer.drawerHeight() - step, maxDrawerHeight());
        case HOME -> drawer.resetDrawerHeight();
        default -> {
          return;
        }
      }
      event.consume();
    });
    return wrap;
  }

  /**
   * 抽屉的动态上限：不超过中央区高度，并让抽屉上缘与中央区顶部保持 10px 距离。
   *
   * @return 上限
   */
  private double maxDrawerHeight() {
    double centerHeight = centerBox == null ? 0 : centerBox.getHeight();
    if (centerHeight <= 0) {
      return 320;
    }
    // 抽屉上缘最多到中央区顶部下方 10px；仍保留消息区最小高度与组件硬上限。
    // paneHost 属于 tabbar 下方的独立区域；抽屉只允许占用其剩余空间，不能改变 tabbar 的布局位置。
    // 为 session-head / 消息区保留 200px，抽屉上缘距离 paneHost 顶部至少 10px。
    double available = centerHeight - (tabBar == null ? 36 : tabBar.getHeight()) - 200 - 10;
    return Math.max(140, available <= 0 ? 320 : available);
  }

  /**
   * 中央区：页签栏 → 内容宿主 → 抽屉。
   */
  private VBox buildCenter() {
    initTabTools();
    paneHost.getStyleClass().add("fx-panes");
    VBox.setVgrow(paneHost, Priority.ALWAYS);

    tabBar.selectedIdProperty().addListener((obs, oldValue, id) -> activateTab(id));
    tabBar.setOnTabCloseRequested(item -> {
      Node removed = panes.remove(item.id());
      if (removed == settingsPane) settingsPane = null;
      if (removed == sessionPane) {
        if (sessionController != null) sessionController.close();
        sessionController = null;
        sessionPane = null;
      }
      if (item.id().startsWith("file:")) workspaceView.select(null);
      if (ITEM_SETTINGS.equals(item.id()) && ITEM_SETTINGS.equals(leftBar.selectedId())) {
        setBarSelection(leftPanel.isCollapsed() ? null : (String) leftPanel.getUserData());
      }
      return true;
    });

    StackPane paneWrap = wrapPaneHost();
    // 内容宿主原来靠 VGrow 撑满中央区；外面多包了一层 StackPane，撑满要挂在包装层上
    VBox.setVgrow(paneWrap, Priority.ALWAYS);
    VBox center = new VBox(tabBar, paneWrap, drawer);
    center.getStyleClass().add("fx-center");
    return center;
  }

  /**
   * 页签栏右侧工具：更多 + 新建会话。
   */
  private void initTabTools() {
    FIconButton more = new FIconButton(
        LucideIcon.create(LucideIcon.Glyph.MORE, 16, "fx-tab-tool-icon"));
    more.tooltip(I18n.get(I18nKeys.UI_TAB_MORE));
    // 绑到按钮：展开方向、位置、再点收起全由 FPopover 负责，内容展开前重建
    tabMenuPopover.attach(more, com.fablecode.ui.components.FPopover.Placement.BELOW)
        .onBeforeShow(this::rebuildTabMenu);

    FIconButton create = new FIconButton(
        LucideIcon.create(LucideIcon.Glyph.PLUS, 16, "fx-tab-tool-icon"));
    create.tooltip(I18n.get(I18nKeys.UI_TAB_NEW_SESSION));
    create.setOnAction(event -> openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW),
        I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE), List.of(), SessionState.IDLE,
        currentAgentName()));

    tabBar.tools().getChildren().addAll(more, create);
  }

  /**
   * 重建页签管理浮层的内容（{@link #tabMenuPopover} 展开前调用）。
   */
  private void rebuildTabMenu() {
    com.fablecode.ui.components.FPopover popover = tabMenuPopover;
    popover.clear();
    popover.addTitle(I18n.get(I18nKeys.UI_TAB_LIST));
    for (FTabItem item : tabBar.tabs()) {
      popover.addItem(item.title(), null, () -> tabBar.select(item.id()));
    }
    popover.addSeparator();
    popover.addItem(I18n.get(I18nKeys.UI_TAB_CLOSE_OTHERS), null,
        () -> closeOthers(tabBar.selectedId()));
    popover.addItem(I18n.get(I18nKeys.UI_TAB_CLOSE_ALL), null, tabBar::closeAll);
  }

  /**
   * 关闭其它页签。
   */
  private void closeOthers(String keepId) {
    for (FTabItem item : List.copyOf(tabBar.tabs())) {
      if (!item.id().equals(keepId)) {
        tabBar.removeTab(item.id());
      }
    }
  }

  /**
   * 激活页签内容。
   */
  private void activateTab(String id) {
    workspaceView.select(id != null && id.startsWith("file:") ? id.substring(5) : null);
    if (ITEM_SETTINGS.equals(id)) {
      setBarSelection(ITEM_SETTINGS);
    } else if (ITEM_SETTINGS.equals(leftBar.selectedId())) {
      setBarSelection(leftPanel.isCollapsed() ? null : (String) leftPanel.getUserData());
    }
    if (id == null) {
      paneHost.getChildren().setAll(emptyPane());
      updateTitleBar(null);
      updateStatus();
      return;
    }
    Node pane = panes.get(id);
    if (pane == null) {
      return;
    }
    paneHost.getChildren().setAll(pane);
    if (pane instanceof SettingsPane settings) {
      settingsPane = settings;
    }
    if (pane instanceof SessionPane session) {
      sessionPane = session;
    }
    updateTitleBar(id);
    updateStatus();
  }

  /**
   * 打开（或复用）会话页签。
   */
  private SessionPane openSessionTab(String title, String emptyTitle, List<com.fablecode.ui.conversation.ConversationItem> items,
                                     SessionState state, String agentName) {
    String id = "session";
    SessionPane pane = sessionPane;
    if (pane == null || tabBar.item(id) == null) {
      pane = new SessionPane(title);
      pane.setOnErrorAction(kind -> {
        if (kind == com.fablecode.ui.conversation.ErrorActionKind.OPEN_LOGS) {
          openDrawer(DRAWER_LOGS);
        }
      });
      pane.setOnApproval((request, option) -> {
      }, request -> {
      });
      pane.setOnStateChanged(this::updateStatus);
      sessionPane = pane;
      if (preview.isBlank()) {
        // 关闭全部页签后再「新建会话」会走这里重新造 SessionPane：必须把真实
        // Agent 目录、当前 Agent 名、工作目录重新注入，否则三个芯片只剩权限档位，
        // 会话控制器也还绑在旧 pane 上（Send / Stop / 审批全部失效）。
        pane.setAgents(configuredAgents);
        pane.setAgentName(currentAgentName());
        if (projectRoot != null) {
          pane.setSessionDetails("", projectRoot.toString(), "");
        }
        if (sessionController != null) {
          sessionController.close();
        }
        sessionController = new SessionController(pane, projectRoot);
        // 会话 id 拿到后写索引：Started 带提示词（生成标题），每轮收尾刷新时间
        sessionController.setOnSessionActivity(this::onSessionActivity);
        // Activity / Output 抽屉接真实数据；换会话页时清空旧行
        bindProductionDrawers();
        sessionController.setOnToolActivity(this::onToolActivity);
        sessionController.setOnStderr(this::onAgentStderr);
      }
      panes.put(id, pane);
      tabBar.addTab(FTabItem.of(id, title,
          LucideIcon.create(LucideIcon.Glyph.MESSAGE, TAB_ICON, "fx-tab-icon")), true);
    } else {
      pane.setSessionTitle(title);
      if (tabBar.item(id) != null) {
        tabBar.item(id).title(title);
      }
    }
    pane.setState(state);
    if (items.isEmpty()) {
      pane.showEmpty(emptyState(emptyTitle, agentName == null || agentName.isBlank()
          ? I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY_NO_AGENT)
          : I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, agentName)));
    } else {
      pane.setItems(items);
    }
    tabBar.select(id);
    return pane;
  }

  /**
   * 打开只读代码页签。
   *
   * @param path 相对路径
   */
  private void openFileTab(String path) {
    String id = "file:" + path;
    if (tabBar.item(id) != null) {
      tabBar.select(id);
      return;
    }
    WorkbenchModel.FilePreview file = previewFile(path);
    if (file == null) {
      return;
    }
    FilePane pane = new FilePane();
    pane.setFile(file);
    panes.put(id, pane);
    String title = path.substring(path.lastIndexOf('/') + 1);
    FTabItem item = FTabItem.of(id, title,
            LucideIcon.create(LucideIcon.Glyph.FILE_CODE, TAB_ICON, "fx-tab-icon"))
        .tooltip(path);
    if (file.modified()) {
      item.status(FTabItem.Status.MOD);
    }
    tabBar.addTab(item, true);
  }

  /**
   * 取文件预览：预览场景读 fixture，生产路径读真实工作区。
   *
   * @param path 相对路径
   * @return 预览；文件不存在 / 路径非法时返回 null
   */
  private WorkbenchModel.FilePreview previewFile(String path) {
    if (!preview.isBlank()) {
      return PreviewFixtures.filePreview(path);
    }
    if (workspace == null || projectRoot == null) {
      return null;
    }
    boolean modified = workspace.modified(path);
    Optional<FileContent> content = workspaceService.readFile(projectRoot, path, modified);
    if (content.isEmpty()) {
      return null;
    }
    FileContent file = content.get();
    String text = file.binary() ? I18n.get(I18nKeys.UI_FILE_BINARY) : file.content();
    if (file.truncated()) {
      text = text + "\n\n" + I18n.get(I18nKeys.UI_FILE_TRUNCATED);
    }
    return new WorkbenchModel.FilePreview(file.path(), file.language(), text, file.modified());
  }

  /**
   * 无页签空态里的「打开文件」目标：预览用原型路径，生产用真实工作区文件。
   *
   * @return 相对路径；没有可选文件时为空串
   */
  private String emptyPaneFile() {
    if (!preview.isBlank()) {
      return "src/main/java/com/fablecode/acp/AcpClient.java";
    }
    if (workspace == null || workspace.files().isEmpty()) {
      return "";
    }
    for (var file : workspace.files()) {
      if ("README.md".equalsIgnoreCase(file.path())) {
        return file.path();
      }
    }
    return workspace.files().get(0).path();
  }

  /**
   * 路径最后一段。
   *
   * @param path 路径
   * @return 文件名
   */
  private static String fileNameOf(String path) {
    if (path == null || path.isBlank()) {
      return "";
    }
    String normalized = path.replace('\\', '/');
    return normalized.substring(normalized.lastIndexOf('/') + 1);
  }

  /**
   * 打开设置页签。
   */
  private SettingsPane openSettings(String paneId, String state) {
    String id = "settings";
    SettingsPane pane = settingsPane;
    if (pane == null || tabBar.item(id) == null) {
      boolean previewMode = !preview.isBlank();
      pane = new SettingsPane(
          previewMode ? PreviewFixtures.agentsConfig() : agentConfig,
          previewMode ? PreviewFixtures.configPath() : AppPaths.acpConfigFile().toString(),
          previewMode ? PreviewFixtures.logDirectory() : AppPaths.logsDirectory().toString());
      // 模态弹窗要压暗整个内容区（不是只压暗这张页签），把覆盖层交给设置页
      pane.setModalHost(overlay);
      if (!previewMode) {
        // 只有生产路径写盘：预览的 24 个场景必须保持纯展示
        pane.setAgentSaver(this::saveAgentConfig);
        pane.setAgentReloader(this::reloadAgentConfig);
        pane.setLogging(SettingsRuntime.current().logging());
        pane.setLoggingSaver(this::saveLoggingSettings);
        pane.setGitSaver(this::saveGitSettings);
      }
      // 预览也要显示当前 Git 偏好（默认值），只是不写盘；只在新建时回填，
      // 与 Logging 一致，避免切走页签再回来把未保存草稿冲掉。
      pane.setGit(SettingsRuntime.current().git());
      settingsPane = pane;
      panes.put(id, pane);
      tabBar.addTab(FTabItem.of(id, I18n.get(I18nKeys.ACTIVITY_SETTINGS),
          LucideIcon.create(LucideIcon.Glyph.SETTINGS, TAB_ICON, "fx-tab-icon")), true);
    }
    pane.showPane(paneId);
    pane.setAgentsState(state);
    // 配置目录不可写时降级只读（放在 setAgentsState 之后，否则会被场景状态覆盖）
    if (preview.isBlank()) {
      pane.setConfigWritable(AcpConfigRepository.isWritable(AppPaths.acpConfigFile()));
    }
    tabBar.select(id);
    leftPanel.setCollapsed(true);
    setBarSelection(ITEM_SETTINGS);
    rightPanel.setCollapsed(true);
    drawer.setCollapsed(true);
    if ("invalid".equals(state)) {
      pane.showAgentEditInvalid(overlay);
    }
    updateStatus();
    return pane;
  }

  /**
   * 无页签空态（原型 {@code .empty-pane}）。
   */
  private Node emptyPane() {
    Node icon = LucideIcon.create(LucideIcon.Glyph.PANEL_LEFT, EMPTY_ICON, "fx-empty-icon");
    Label title = new Label(I18n.get(I18nKeys.UI_EMPTY_PANE_TITLE));
    title.getStyleClass().add("fx-empty-title");
    Label body = new Label(I18n.get(I18nKeys.UI_EMPTY_PANE_BODY));
    body.getStyleClass().add("fx-empty-body");
    body.setWrapText(true);
    body.setMaxWidth(420);

    FButton newSession = FButton.of(I18n.get(I18nKeys.UI_EMPTY_PANE_NEW_SESSION))
        .icon(LucideIcon.create(LucideIcon.Glyph.PLUS, 15, "fx-button-icon-shape"));
    newSession.setOnAction(event -> openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW),
        I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE), List.of(), SessionState.IDLE,
        currentAgentName()));
    String openTarget = emptyPaneFile();
    FButton openFile = FButton.of(I18n.get(I18nKeys.UI_EMPTY_PANE_OPEN_FILE,
            fileNameOf(openTarget)))
        .icon(LucideIcon.create(LucideIcon.Glyph.FILE_CODE, 15, "fx-button-icon-shape"));
    openFile.setOnAction(event -> openFileTab(openTarget));
    openFile.setVisible(!openTarget.isBlank());
    openFile.setManaged(!openTarget.isBlank());

    HBox actions = new HBox(8, newSession, openFile);
    actions.setAlignment(Pos.CENTER);

    VBox box = new VBox(6, icon, title, body, actions);
    box.getStyleClass().add("fx-empty-pane-inner");
    box.setAlignment(Pos.CENTER);
    VBox.setMargin(actions, new javafx.geometry.Insets(10, 0, 0, 0));

    StackPane pane = new StackPane(box);
    pane.getStyleClass().add("fx-empty-pane");
    return pane;
  }

  /**
   * 会话空态（原型 {@code .empty}）。
   */
  private Node emptyState(String title, String body) {
    Node icon = LucideIcon.create(LucideIcon.Glyph.MESSAGE, EMPTY_ICON, "fx-empty-icon");
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-empty-title");
    Label bodyLabel = new Label(body);
    bodyLabel.getStyleClass().add("fx-empty-body");
    bodyLabel.setWrapText(true);
    bodyLabel.setMaxWidth(420);
    VBox box = new VBox(6, icon, titleLabel, bodyLabel);
    box.getStyleClass().add("fx-empty");
    box.setAlignment(Pos.CENTER);
    return box;
  }

  /**
   * 初始化活动栏。
   */
  private void initActivityBars() {
    leftBar.addItem(PANEL_WORKSPACE, lucide(LucideIcon.Glyph.FOLDER, ACTIVITY_ICON, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_WORKSPACE));
    leftBar.addItem(PANEL_SESSIONS, lucide(LucideIcon.Glyph.MESSAGE, ACTIVITY_ICON, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_SESSIONS));
    leftBar.addBottomItem(ITEM_SETTINGS,
        lucide(LucideIcon.Glyph.SETTINGS, ACTIVITY_ICON, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_SETTINGS));
    leftBar.setOnSelected(id -> {
      if (syncingBar) {
        return;
      }
      if (ITEM_SETTINGS.equals(id)) {
        openSettings(SettingsPane.PANE_AGENTS, "normal");
        return;
      }
      toggleLeftPanel(id);
    });

    rightBar.addItem(PANEL_GIT, lucide(LucideIcon.Glyph.GIT, ACTIVITY_ICON, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_GIT));
    rightBar.setOnSelected(id -> rightPanel.setCollapsed(!rightPanel.isCollapsed()));
  }

  /**
   * 左栏开合：同面板再次点击收起（原型 {@code toggleLeft}）。
   */
  private void toggleLeftPanel(String id) {
    if (syncingBar || id == null) {
      return;
    }
    boolean same = (PANEL_WORKSPACE.equals(id) && PANEL_WORKSPACE.equals(leftPanel.getUserData()))
        || (PANEL_SESSIONS.equals(id) && PANEL_SESSIONS.equals(leftPanel.getUserData()));
    if (same && !leftPanel.isCollapsed() && !"settings".equals(tabBar.selectedId())) {
      leftPanel.setCollapsed(true);
      setBarSelection(null);
      return;
    }
    showLeftPanel(id);
  }

  /**
   * 程序化选中活动栏（不触发 toggle 回调）。
   */
  private void setBarSelection(String id) {
    syncingBar = true;
    try {
      leftBar.select(id);
    } finally {
      syncingBar = false;
    }
  }

  /**
   * 初始化左右面板。
   */
  private void initPanels() {
    workspaceView.setOnOpen(this::openFileTab);
    workspaceView.setOnBranchSelected(this::requestBranchSwitch);
    sessionsView.setOnSelect(session -> {
      // 单击只选择，不改变当前会话页签或触发历史回放。
    });
    sessionsView.setOnOpen(session -> {
      // 回放 / 发送期间双击不能先把正文换成空态，再被 restore 的 busy 检查拒绝。
      if (sessionController != null && sessionController.isBusy()) {
        tabBar.select("session");
        return;
      }
      SessionRecord record = sessionRecords.get(session.id());
      // 历史会话的 cwd 可能不是当前工作区：先切工作区，服务才能用同一 cwd 恢复
      if (preview.isBlank() && record != null && projectRoot != null
          && record.cwd() != null && !record.cwd().isBlank()) {
        try {
          Path cwd = Path.of(record.cwd()).toAbsolutePath().normalize();
          if (!cwd.equals(projectRoot)) {
            switchWorkspace(cwd);
          }
        } catch (RuntimeException e) {
          AppLog.warn(LogChannel.APP, "session_restore_bad_cwd id={0} error={1}",
              record.id(), e.getClass().getSimpleName());
        }
      }
      if (sessionPane != null) {
        sessionPane.setSessionTitle(session.title());
        if (tabBar.item("session") != null) {
          tabBar.item("session").title(session.title());
        }
      }
      openSessionTab(session.title(), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
          List.of(), session.state(), session.agent());
      if (preview.isBlank() && record != null && sessionController != null) {
        sessionController.restore(record.id(), agentIdOf(record.agent()));
      }
    });

    leftPanel.setTitle(I18n.get(I18nKeys.WORKSPACE_TITLE));
    leftPanel.setContent(workspaceView);
    leftPanel.setUserData(PANEL_WORKSPACE);

    rightPanel.setTitle(I18n.get(I18nKeys.GIT_TITLE));
    rightPanel.setContent(gitPanel);
    FIconButton refresh = new FIconButton(
        LucideIcon.create(LucideIcon.Glyph.REFRESH, 16, "fx-tool-icon"));
    refresh.tooltip(I18n.get(I18nKeys.UI_GIT_REFRESH));
    refresh.setOnAction(event -> refreshWorkspace());
    rightPanel.tools().getChildren().add(refresh);
    rightPanel.setCollapsed(true);
  }

  /**
   * 切左面板。
   */
  private void showLeftPanel(String id) {
    leftPanel.setCollapsed(false);
    leftPanel.setUserData(id);
    setBarSelection(id);
    if (PANEL_SESSIONS.equals(id)) {
      leftPanel.setTitle(I18n.get(I18nKeys.SESSIONS_TITLE));
      leftPanel.setContent(sessionsView.count() == 0 ? SessionsPanelView.emptyState() : sessionsView);
      setPanelTools(I18n.get(I18nKeys.UI_PANEL_NEW_SESSION), null);
      return;
    }
    leftPanel.setTitle(I18n.get(I18nKeys.WORKSPACE_TITLE));
    leftPanel.setContent(workspaceView.tree().roots().isEmpty()
        ? panelEmpty(LucideIcon.Glyph.FOLDER, I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE),
            I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY))
        : workspaceView);
    setPanelTools(I18n.get(I18nKeys.UI_PANEL_NEW_FILE), I18n.get(I18nKeys.UI_PANEL_REFRESH));
  }

  /**
   * 面板头工具按钮。
   */
  private void setPanelTools(String firstTooltip, String secondTooltip) {
    leftPanel.tools().getChildren().clear();
    FIconButton add = new FIconButton(lucide(LucideIcon.Glyph.PLUS, 16, "fx-tool-icon"));
    add.tooltip(firstTooltip);
    leftPanel.tools().getChildren().add(add);
    if (secondTooltip != null) {
      FIconButton refresh = new FIconButton(lucide(LucideIcon.Glyph.REFRESH, 16, "fx-tool-icon"));
      refresh.tooltip(secondTooltip);
      refresh.setOnAction(event -> refreshWorkspace());
      leftPanel.tools().getChildren().add(refresh);
    }
  }

  /**
   * 面板空态（原型 {@code .panel-empty}）。
   */
  private Node panelEmpty(LucideIcon.Glyph glyph, String title, String body) {
    Node icon = lucide(glyph, PANEL_ICON, "fx-panel-empty-icon");
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-panel-empty-title");
    Label bodyLabel = new Label(body);
    bodyLabel.getStyleClass().add("fx-panel-empty-body");
    bodyLabel.setWrapText(true);
    bodyLabel.setMaxWidth(196);
    VBox box = new VBox(6, icon, titleLabel, bodyLabel);
    box.getStyleClass().add("fx-panel-empty");
    box.setAlignment(Pos.CENTER);
    return box;
  }

  /**
   * 抽屉：三个页签 + 折叠按钮。
   */
  private void initDrawer() {
    drawer.addTab(DRAWER_ACTIVITY, I18n.get(I18nKeys.DRAWER_ACTIVITY),
        lucide(LucideIcon.Glyph.CLOCK, DRAWER_ICON, "fx-drawer-tab-icon"));
    drawer.addTab(DRAWER_OUTPUT, I18n.get(I18nKeys.DRAWER_OUTPUT),
        lucide(LucideIcon.Glyph.TERMINAL, DRAWER_ICON, "fx-drawer-tab-icon"));
    drawer.addTab(DRAWER_LOGS, I18n.get(I18nKeys.DRAWER_LOGS),
        lucide(LucideIcon.Glyph.SCROLL, DRAWER_ICON, "fx-drawer-tab-icon"));

    FIconButton collapse = new FIconButton(
        lucide(LucideIcon.Glyph.CHEVRON_DOWN, DRAWER_ICON, "fx-activity-icon"),
        FIconButton.Size.TOOL);
    collapse.tooltip(I18n.get(I18nKeys.UI_DRAWER_COLLAPSE));
    collapse.setOnAction(event -> drawer.setCollapsed(true));
    drawer.tools().getChildren().add(collapse);

    drawerPanes.put(DRAWER_ACTIVITY, drawerEmpty(I18n.get(I18nKeys.UI_ACTIVITY_EMPTY)));
    drawerPanes.put(DRAWER_OUTPUT, drawerEmpty(I18n.get(I18nKeys.UI_OUTPUT_EMPTY)));
    drawerPanes.put(DRAWER_LOGS, preview.isBlank()
        ? buildLogsPane(realLogs()) : drawerEmpty(I18n.get(I18nKeys.UI_LOG_EMPTY)));
    drawer.setOnTabSelected(id -> {
      activeDrawer = id;
      drawer.setContent(drawerPanes.get(id));
      if (DRAWER_LOGS.equals(id) && logFollowing) {
        scrollToLogsEnd();
      }
    });
    drawer.tabStrip().select(DRAWER_ACTIVITY);
    drawer.setContent(drawerPanes.get(DRAWER_ACTIVITY));
    drawer.setCollapsed(true);
  }

  /**
   * 抽屉空态。
   */
  private Node drawerEmpty(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("fx-drawer-empty");
    label.setWrapText(true);
    VBox box = new VBox(label);
    box.getStyleClass().add("fx-drawer-pane");
    return box;
  }

  /**
   * 状态栏。
   */
  private void initStatusBar() {
    statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_NO_PROJECT));

    // 日志入口只保留抽屉里的 Logs 页签（原型 v2.7 去重），状态栏不再放第二个
    statusActivity = statusButton(LucideIcon.Glyph.CLOCK, I18n.get(I18nKeys.UI_STATUS_ACTIVITY),
        () -> setDrawerOpen(drawer.isCollapsed()));
    statusGit = statusButton(LucideIcon.Glyph.GIT, I18n.get(I18nKeys.UI_STATUS_GIT),
        () -> rightPanel.setCollapsed(!rightPanel.isCollapsed()));

    drawer.collapsedProperty().addListener((obs, oldValue, collapsed) ->
        setOn(statusActivity, !collapsed));
    rightPanel.collapsedProperty().addListener((obs, oldValue, collapsed) ->
        setOn(statusGit, !collapsed));
    setOn(statusActivity, !drawer.isCollapsed());
    setOn(statusGit, !rightPanel.isCollapsed());
    statusBar.addRight(statusActivity, statusGit);
  }

  /**
   * 状态栏按钮。
   */
  private FButton statusButton(LucideIcon.Glyph glyph, String text, Runnable action) {
    FButton button = FButton.of(text, FButton.Variant.BARE)
        .icon(lucide(glyph, STATUS_ICON, "fx-status-icon"))
        .size(FButton.Size.TINY);
    button.getStyleClass().add("fx-status-btn");
    button.setOnAction(event -> action.run());
    return button;
  }

  /**
   * 切换 {@code .on}。
   */
  private void setOn(FButton button, boolean on) {
    if (on) {
      if (!button.getStyleClass().contains(ON)) {
        button.getStyleClass().add(ON);
      }
    } else {
      button.getStyleClass().remove(ON);
    }
  }

  /**
   * 打开抽屉并切页签。
   */
  private void openDrawer(String id) {
    activeDrawer = id;
    drawer.tabStrip().select(id);
    drawer.setContent(drawerPanes.get(id));
    drawer.setCollapsed(false);
    if (DRAWER_LOGS.equals(id) && logFollowing) {
      scrollToLogsEnd();
    }
  }

  /**
   * 生产路径：内存环形缓冲里的真实日志行。
   *
   * @return 最近 200 条
   */
  private static List<LogEntry> realLogs() {
    return LogModelMapper.rows(LogSystem.ringBuffer().snapshot(), 200);
  }

  /**
   * 开合抽屉。
   */
  private void setDrawerOpen(boolean open) {
    if (open) {
      openDrawer(activeDrawer);
    } else {
      drawer.setCollapsed(true);
    }
  }

  /**
   * 标题栏内容（项目按钮 + 分隔线 + 会话状态）。
   *
   * @return 节点
   */
  public Node titleBarContent() {
    HBox project = new HBox(7,
        lucide(LucideIcon.Glyph.FOLDER_OPEN, 16, "fx-title-project-icon"),
        projectName,
        lucide(LucideIcon.Glyph.CHEVRON_DOWN, 14, "fx-title-project-chevron"));
    project.getStyleClass().add("fx-title-project");
    project.setAlignment(Pos.CENTER_LEFT);
    // 项目按钮：原型 .btn-project 打开 .project-pop（Open folder… + 当前工作区）
    project.setFocusTraversable(true);
    project.setAccessibleRole(AccessibleRole.BUTTON);
    project.setAccessibleText(I18n.get(I18nKeys.UI_TITLEBAR_PROJECT_SWITCH));
    project.setOnMouseClicked(event -> projectPopover.toggle());
    project.setOnKeyPressed(event -> {
      if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
        projectPopover.toggle();
        event.consume();
      }
    });
    projectPopover.attach(project, FPopover.Placement.BELOW).onBeforeShow(this::rebuildProjectMenu);

    Region sep = new Region();
    sep.getStyleClass().add("fx-title-sep");

    titleDot.getStyleClass().add("fx-title-dot");
    titleDot.setMinSize(6, 6);
    titleDot.setPrefSize(6, 6);
    titleDot.setMaxSize(6, 6);

    titleSession.getStyleClass().add("fx-title-session");
    titleAgent.getStyleClass().add("fx-title-agent");

    HBox session = new HBox(7, titleDot, titleSession, titleAgent);
    session.getStyleClass().add("fx-title-session-box");
    session.setAlignment(Pos.CENTER_LEFT);

    HBox box = new HBox(8, project, sep, session);
    box.getStyleClass().add("fx-title-content");
    box.setAlignment(Pos.CENTER_LEFT);
    return box;
  }

  /**
   * 更新标题栏会话信息。
   */
  private void updateTitleBar(String id) {
    titleDot.getStyleClass().removeAll("fx-title-dot-ready", "fx-title-dot-busy",
        "fx-title-dot-wait", "fx-title-dot-error");
    if (id == null) {
      titleSession.setText(I18n.get(I18nKeys.UI_EMPTY_PANE_TITLE));
      titleAgent.setText("");
      return;
    }
    if (id.startsWith("file:")) {
      String path = id.substring("file:".length());
      titleSession.setText(path.substring(path.lastIndexOf('/') + 1));
      titleAgent.setText("");
      titleDot.getStyleClass().add("fx-title-dot-ready");
      return;
    }
    if ("settings".equals(id)) {
      titleSession.setText(I18n.get(I18nKeys.ACTIVITY_SETTINGS));
      titleAgent.setText("");
      titleDot.getStyleClass().add("fx-title-dot-ready");
      return;
    }
    if (sessionPane != null) {
      titleSession.setText(sessionPane.sessionTitle());
      titleAgent.setText(sessionPane.metaText());
      titleDot.getStyleClass().add(switch (sessionPane.state()) {
        case IDLE -> "fx-title-dot-ready";
        case RUNNING, WAITING -> "fx-title-dot-busy";
        case FAILED -> "fx-title-dot-error";
      });
    }
  }

  /**
   * 状态栏文案。
   */
  private void updateStatus() {
    String id = tabBar.selectedId();
    if (id == null) {
      statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_READY));
      return;
    }
    if (id.startsWith("file:")) {
      String path = id.substring("file:".length());
      Node pane = panes.get(id);
      boolean modified = pane instanceof FilePane file && file.preview() != null
          && file.preview().modified();
      statusBar.setStatus(FStatusBar.Status.READY,
          path + (modified ? " \u00b7 " + I18n.get(I18nKeys.UI_FILE_MODIFIED) : ""));
      return;
    }
    if ("settings".equals(id)) {
      statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.UI_STATUS_SETTINGS,
          settingsPane == null ? I18n.get(I18nKeys.UI_SETTINGS_NAV_AGENTS) : settingsPane.paneLabel()));
      return;
    }
    if (sessionPane != null) {
      switch (sessionPane.state()) {
        case IDLE -> statusBar.setStatus(FStatusBar.Status.READY, sessionPane.isEmpty()
            ? I18n.get(I18nKeys.UI_STATUS_NO_MESSAGES)
            : detail(I18n.get(I18nKeys.STATUS_READY), workspaceView.branchName()));
        case RUNNING -> statusBar.setStatus(FStatusBar.Status.READY,
            detail(sessionPane.activityText(), sessionPane.runningSummary()));
        case WAITING -> statusBar.setStatus(FStatusBar.Status.READY,
            detail(I18n.get(I18nKeys.UI_SESSION_WAITING_APPROVAL), sessionPane.pendingTool()));
        case FAILED -> statusBar.setStatus(FStatusBar.Status.ERROR,
            I18n.get(I18nKeys.UI_SESSION_FAILED));
      }
    }
  }

  /**
   * 状态栏「主状态 · 细节」；细节为空时只留主状态。
   */
  private static String detail(String base, String extra) {
    return extra == null || extra.isBlank() ? base : base + " \u00b7 " + extra;
  }

  /**
   * 应用退出：关闭真实会话服务（预览场景没有 controller，空操作）。
   */
  public void close() {
    closed = true;
    if (logListenerBound) {
      LogSystem.removeListener(logListener);
      logListenerBound = false;
    }
    workspaceRefreshTimer.stop();
    workspaceRefreshGate.close();
    if (sessionController != null) {
      sessionController.close();
    }
    if (branchDialog != null) { branchDialog.hide(); }
    workspaceExecutor.shutdownNow();
  }

  /**
   * 应用上次保存的面板 / 抽屉布局（生产入口启动时调用）。
   *
   * @param layout 布局偏好
   */
  public void applyLayout(AppSettings.Layout layout) {
    if (layout == null) {
      return;
    }
    showLeftPanel(PANEL_SESSIONS.equals(layout.leftPanel()) ? PANEL_SESSIONS : PANEL_WORKSPACE);
    leftPanel.setPanelWidth(layout.leftWidth());
    rightPanel.setPanelWidth(layout.rightWidth());
    leftPanel.setCollapsed(layout.leftCollapsed());
    rightPanel.setCollapsed(layout.rightCollapsed());
    drawer.setDrawerHeight(layout.drawerHeight(), maxDrawerHeight());

    String tab = layout.drawerTab();
    if (!tab.equals(activeDrawer) && drawerPanes.containsKey(tab)) {
      drawer.tabStrip().select(tab);
      drawer.setContent(drawerPanes.get(tab));
    }
  }

  /**
   * 当前布局快照（退出时写入 settings.json）。
   *
   * @return 布局偏好
   */
  public AppSettings.Layout layoutSnapshot() {
    return new AppSettings.Layout(leftPanel.panelWidth(), rightPanel.panelWidth(),
        drawer.drawerHeight(), activeDrawer, String.valueOf(leftPanel.getUserData()),
        leftPanel.isCollapsed(), rightPanel.isCollapsed());
  }

  /**
   * 启动工作区：`-Dfablecode.project` 优先，其次上次保存的目录，最后进程目录。
   *
   * @return 绝对路径
   */
  private Path resolveStartupWorkspace() {
    if (!System.getProperty(AppPaths.PROJECT_PROPERTY, "").isBlank()) {
      return AppPaths.projectRoot();
    }
    String saved = SettingsRuntime.current().ui().workspace();
    if (!saved.isBlank()) {
      try {
        Path path = Path.of(saved).toAbsolutePath().normalize();
        if (Files.isDirectory(path)) {
          return path;
        }
      } catch (RuntimeException e) {
        // 非法路径按未保存处理
      }
    }
    return AppPaths.projectRoot();
  }

  /**
   * 当前工作区。
   *
   * @return 绝对路径，可能为 null
   */
  public Path workspaceRoot() {
    return projectRoot;
  }

  /**
   * 选择工作区目录（生产入口）。
   */
  private void chooseWorkspace() {
    if (!preview.isBlank()) {
      return;
    }
    DirectoryChooser chooser = new DirectoryChooser();
    chooser.setTitle(I18n.get(I18nKeys.UI_TITLEBAR_CHOOSE_FOLDER));
    if (projectRoot != null && Files.isDirectory(projectRoot)) {
      chooser.setInitialDirectory(projectRoot.toFile());
    }
    File chosen = chooser.showDialog(getScene() == null ? null : getScene().getWindow());
    if (chosen != null) {
      switchWorkspace(chosen.toPath());
    }
  }

  /**
   * 切换工作区：更新标题 / 文件树 / Git，关闭旧页签并开一个绑定新 cwd 的会话。
   *
   * @param target 新目录
   */
  void switchWorkspace(Path target) {
    if (!preview.isBlank() || target == null || branchSwitching) {
      return;
    }
    Path next = target.toAbsolutePath().normalize();
    if (!Files.isDirectory(next) || next.equals(projectRoot)) {
      return;
    }
    Path previous = projectRoot;
    projectRoot = next;
    workspaceRefreshGate.switchRoot(next);
    workspace = null;
    workspaceView.setFiles(List.of());
    Path name = next.getFileName();
    projectName.setText(name == null ? next.toString() : name.toString());
    // 工作区变了：旧会话 cwd、文件树、Git 快照都失效，关掉全部页签后重新开会话
    tabBar.closeAll();
    panes.clear();
    sessionPane = null;
    settingsPane = null;
    openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        List.of(), SessionState.IDLE, currentAgentName());
    refreshWorkspace();
    updateTitleBar(tabBar.selectedId());
    updateStatus();

    List<String> recent = new ArrayList<>();
    recent.add(next.toString());
    if (previous != null) {
      recent.add(previous.toString());
    }
    recent.addAll(SettingsRuntime.current().ui().recentWorkspaces());
    SettingsRuntime.remember(SettingsRuntime.current()
        .withWorkspace(next.toString())
        .withRecentWorkspaces(recent));
  }

  /**
   * 会话记录里的 Agent 显示名 → 配置 id。
   *
   * @param displayName 显示名
   * @return 配置 id；找不到返回空串（用默认 Agent）
   */
  private String agentIdOf(String displayName) {
    if (displayName == null || displayName.isBlank()) {
      return "";
    }
    for (Agent agent : configuredAgents) {
      if (agent.name().equalsIgnoreCase(displayName)) {
        return agent.id();
      }
    }
    return "";
  }

  /**
   * 请求切换分支：脏工作区 / 运行中的任务按原型 §8.3 出确认框。
   *
   * @param target 目标分支
   */
  private void requestBranchSwitch(String target) {
    if (!preview.isBlank() || target == null || target.isBlank() || workspace == null
        || branchSwitchPending || branchSwitching) {
      return;
    }
    String current = workspace.branch();
    if (target.equals(current)) {
      return;
    }
    boolean agentBusy = sessionController != null && sessionController.isBusy();
    boolean allowDuringTask = SettingsRuntime.current().git().allowSwitchDuringAgentTask();
    // 偏好允许时不再把「任务运行中」当作阻止条件；默认仍阻止。
    boolean running = agentBusy && !allowDuringTask;
    if (running) {
      AppLog.warn(LogChannel.GIT, "branch_switch_blocked reason=agent_busy to={0}", target);
    } else if (agentBusy) {
      AppLog.info(LogChannel.GIT, "branch_switch_allowed reason=agent_busy to={0}", target);
    }
    boolean dirty = !workspace.git().clean();
    int changes = workspace.git().changes().size();
    // 干净且空闲时直接切换；只有风险或阻止状态需要确认界面。
    if (!running && !dirty) {
      performBranchSwitch(target, current, false);
      return;
    }

    Path root = projectRoot;
    branchSwitchPending = true;
    String subtitle;
    if (running) {
      subtitle = I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING);
    } else if (dirty) {
      subtitle = I18n.get(I18nKeys.UI_GIT_SWITCH_DIRTY);
    } else {
      subtitle = I18n.get(I18nKeys.UI_GIT_SWITCH_CLEAN, target);
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_SWITCH_TITLE), subtitle)
        .size(FxDialog.Size.MEDIUM)
        .tone(running ? FxDialog.Tone.DANGER
            : dirty ? FxDialog.Tone.WARN : FxDialog.Tone.ACCENT)
        .icon(lucide(running ? LucideIcon.Glyph.ALERT_CIRCLE : LucideIcon.Glyph.ALERT,
            16, running ? "fx-branch-danger-icon" : "fx-branch-warning-icon"));

    HBox compare = new HBox(8,
        lucide(LucideIcon.Glyph.GIT, 13, "fx-branch-compare-icon"),
        branchCompareLabel(current, false),
        lucide(LucideIcon.Glyph.CHEVRON_RIGHT, 13, "fx-branch-compare-arrow"),
        lucide(LucideIcon.Glyph.GIT, 13, "fx-branch-compare-icon"),
        branchCompareLabel(target, true));
    compare.getStyleClass().add("fx-branch-compare");
    compare.setAlignment(Pos.CENTER_LEFT);
    VBox.setMargin(compare, new javafx.geometry.Insets(2, 0, 0, 0));
    dialog.addContent(compare);
    if (dirty) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_NOTE, changes));
      note.getStyleClass().add("fx-branch-note");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(lucide(LucideIcon.Glyph.ALERT, 14, "fx-branch-warning-icon"));
      dialog.addContent(note);
    }
    if (running) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(lucide(LucideIcon.Glyph.ALERT_CIRCLE, 14, "fx-branch-danger-icon"));
      dialog.addContent(note);
    }

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> { branchSwitchPending = false; dialog.hide(); });
    dialog.onClosed(() -> branchSwitchPending = false);
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_SWITCH_ACTION));
    confirm.setDisable(running);
    confirm.setOnAction(event -> {
      branchSwitchPending = false;
      dialog.hide();
      if (java.util.Objects.equals(root, projectRoot)) {
        performBranchSwitch(target, current, dirty);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    branchDialog = dialog;
    dialog.show(overlay);
  }

  /**
   * 对比行里的分支名。
   */
  private static Label branchCompareLabel(String branch, boolean target) {
    Label label = new Label(branch);
    label.getStyleClass().add(target ? "fx-branch-compare-to" : "fx-branch-compare-from");
    label.setMinWidth(0);
    label.setTextOverrun(javafx.scene.control.OverrunStyle.CENTER_ELLIPSIS);
    label.setTooltip(new javafx.scene.control.Tooltip(branch));
    HBox.setHgrow(label, Priority.ALWAYS);
    return label;
  }

  /**
   * 后台执行 git switch，完成后重扫；失败在分支条下显示摘要。
   *
   * @param target 目标分支
   */
  private void performBranchSwitch(String target, String current, boolean dirtyConfirmed) {
    Path root = projectRoot;
    if (root == null || branchSwitching) {
      return;
    }
    // Stop 后 UI 先回 IDLE，控制器在协议终态到达前仍忙，必须检查控制器真状态。
    // 例外：设置页显式允许 Agent 任务中切换时，确认框已经承担风险提示。
    if (sessionController != null && sessionController.isBusy()
        && !SettingsRuntime.current().git().allowSwitchDuringAgentTask()) {
      AppLog.warn(LogChannel.GIT, "branch_switch_blocked reason=agent_busy to={0}", target);
      workspaceView.showBranchError(I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      return;
    }
    branchSwitching = true;
    workspaceView.showBranchError("");
    setDisable(true);
    workspaceExecutor.execute(() -> {
      var result = workspaceService.switchBranch(root, target, current, dirtyConfirmed);
      Platform.runLater(() -> {
        branchSwitching = false;
        setDisable(false);
        if (result.ok()) {
          if (sessionController != null) {
            sessionController.branchSwitched(target, dirtyConfirmed);
          }
        } else {
          if (sessionController != null) {
            sessionController.branchSwitchFailed(target, result.messageKey());
          }
          String summary = I18n.get(result.messageKey());
          String detail = com.fablecode.logging.LogRedactor.redact(result.message());
          workspaceView.showBranchError(summary + (detail.isBlank() ? "" : "\n"
              + detail.substring(0, Math.min(500, detail.length()))));
        }
        // 外部 Git 也可能改变状态；成功与失败都重新读取，避免界面保留旧快照。
        refreshWorkspace();
      });
    });
  }

  /**
   * 重建项目浮层：Open folder + 最近工作区（当前项勾选）。
   */
  private void rebuildProjectMenu() {
    projectPopover.clear();
    projectPopover.addItem(I18n.get(I18nKeys.UI_TITLEBAR_OPEN_FOLDER),
        lucide(LucideIcon.Glyph.FOLDER_OPEN, 14, "fx-popover-icon"), this::chooseWorkspace);
    projectPopover.addSeparator();
    projectPopover.addTitle(I18n.get(I18nKeys.UI_TITLEBAR_RECENT));

    // 当前工作区永远在列表里（即使还没写进最近列表），再按最近顺序补其它目录
    java.util.LinkedHashSet<String> candidates = new java.util.LinkedHashSet<>();
    if (projectRoot != null) {
      candidates.add(projectRoot.toString());
    }
    candidates.addAll(SettingsRuntime.current().ui().recentWorkspaces());

    int shown = 0;
    for (String value : candidates) {
      Path dir;
      try {
        dir = Path.of(value).toAbsolutePath().normalize();
      } catch (RuntimeException e) {
        continue;
      }
      if (!Files.isDirectory(dir)) {
        continue;
      }
      Path name = dir.getFileName();
      boolean current = projectRoot != null && dir.equals(projectRoot);
      projectPopover.addItem(name == null ? dir.toString() : name.toString(),
              lucide(LucideIcon.Glyph.FOLDER, 14, "fx-popover-icon"), () -> switchWorkspace(dir))
          .checkable(true)
          .checked(current);
      if (++shown >= MAX_RECENT_WORKSPACES) {
        break;
      }
    }
  }

  /**
   * 应用预览场景；生产路径走空态。
   */
  private void applyScene() {
    if (preview.isBlank()) {
      initProduction();
      return;
    }

    SceneSpec spec = SceneSpec.of(preview);
    showLeftPanel(spec.left());
    if (spec.leftEmptyWorkspace()) {
      leftPanel.setContent(panelEmpty(LucideIcon.Glyph.FOLDER,
          I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE), I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)));
    } else if (PANEL_WORKSPACE.equals(spec.left())) {
      workspaceView.setFiles(PreviewFixtures.workspaceFiles());
      workspaceView.setFolders(PreviewFixtures.workspaceFolders());
      workspaceView.expandAll();
      workspaceView.setBranches(PreviewFixtures.branches());
      workspaceView.setSnapshot(spec.git());
      workspaceView.showBranchError(spec.branchError());
      leftPanel.setContent(workspaceView);
    }
    if (spec.leftEmptySessions()) {
      leftPanel.setContent(SessionsPanelView.emptyState());
    } else {
      sessionsView.setSessions(PreviewFixtures.sessions());
    }

    openSessionTab(spec.sessionTitle(), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        spec.items(), spec.state(), "OpenCode");
    // 预览 running 场景固定展示运行中的命令工具，与原型 `Running command` 对齐。
    if (spec.state() == SessionState.RUNNING) {
      sessionPane.setAgentActivity(WorkbenchModel.AgentActivity.RUNNING_TOOL,
          I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND));
    }
    sessionPane.setPermissionMode(spec.permission());
    sessionPane.setAgents(PreviewFixtures.agentPicker());
    sessionPane.setAgentName("OpenCode");
    sessionPane.setModelOptions(PreviewFixtures.modelOptions(), PreviewFixtures.currentModel());
    String[] details = PreviewFixtures.sessionDetails();
    sessionPane.setSessionDetails(details[0], details[1], details[2]);
    if (spec.jump() > 0) {
      sessionPane.conversation().previewJump(spec.jump());
    }

    if (spec.settings()) {
      openSettings(spec.settingsPane(), spec.agentsState());
    }

    if (spec.right()) {
      rightPanel.setCollapsed(false);
      gitPanel.setSnapshot(spec.git());
      rightPanel.setContent(gitPanel);
    }

    fillDrawer();
    if (spec.drawer() != null) {
      openDrawer(spec.drawer());
    }

    for (String file : spec.files()) {
      openFileTab(file);
    }
    if (spec.activeFile() != null) {
      tabBar.select("file:" + spec.activeFile());
    } else if (!spec.settings()) {
      tabBar.select("session");
    }

    statusBar.setStatus(spec.state() == SessionState.FAILED
        ? FStatusBar.Status.ERROR : FStatusBar.Status.READY, spec.statusText());
    updateTitleBar(tabBar.selectedId());
    updateStatus();
  }

  /**
   * 生产入口：接真实数据源，不加载任何 fixture。
   *
   * <p>Agent 来自 {@code acp/acp.json}（缺失或非法时回退内置模板），工作区与 Git 来自
   * {@link AppPaths#projectRoot()}，模型列表等 ACP {@code session/new} 的 configOptions 回填，
   * 日志来自内存环形缓冲。目录扫描与 git 命令走后台线程，结果回到 JavaFX 线程后一次性回填
   * （DESIGN.md §12）。</p>
   */
  private void initProduction() {
    projectRoot = resolveStartupWorkspace();
    if (Files.isDirectory(projectRoot)) {
      Path name = projectRoot.getFileName();
      if (name != null) {
        projectName.setText(name.toString());
      }
    }
    loadAgentCatalog();
    sessionIndex = new SessionIndex(new ObjectMapper(), AppPaths.sessionIndexFile());

    // openSessionTab 的新建分支会注入真实 Agent 目录并挂载 SessionController
    openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW),
        I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE), List.of(), SessionState.IDLE,
        currentAgentName());
    showLeftPanel(PANEL_WORKSPACE);
    updateTitleBar("session");
    refreshSessionList();
    refreshWorkspace();
    configureWorkspaceRefreshTimer();
  }

  /** 按用户偏好启动或停用自动刷新；手动刷新始终可用。 */
  private void configureWorkspaceRefreshTimer() {
    workspaceRefreshTimer.stop();
    workspaceRefreshTimer.getKeyFrames().setAll(new javafx.animation.KeyFrame(
        javafx.util.Duration.seconds(SettingsRuntime.current().git().statusRefreshIntervalSec()),
        event -> refreshWorkspace(false)));
    workspaceRefreshTimer.setCycleCount(javafx.animation.Animation.INDEFINITE);
    if (SettingsRuntime.current().git().enabled() && !closed) {
      workspaceRefreshTimer.play();
    }
  }

  /**
   * 从真实配置构造 Settings 表格与输入器 Agent 选择器共用的列表。
   *
   * <p>映射规则在 {@link AgentCatalog}：transport 固定 stdio、Endpoint 由 command + args 拼出。
   * 这里只负责「读文件 + 失败兜底 + 记住 mtime」（保存时用它做冲突检测）。</p>
   */
  private void loadAgentCatalog() {
    AcpConfig config;
    try {
      config = acpConfigRepository().loadFromAppRoot(AppPaths.appRoot());
    } catch (RuntimeException e) {
      // 内置模板也读不到时不能让界面起不来：列表为空，空态走 no-agent 文案
      config = new AcpConfig(1, "", List.of());
    }
    applyAgentConfig(config, AcpConfigRepository.lastModified(AppPaths.acpConfigFile()));
  }

  /**
   * 套用一份配置：刷新目录、默认 Agent、已打开会话页的 Agent 选择器。
   *
   * @param config     配置
   * @param modifiedAt 读取时的 mtime
   */
  private void applyAgentConfig(AcpConfig config, Instant modifiedAt) {
    agentCatalog = new AgentCatalog(config);
    agentConfig = agentCatalog.config();
    agentConfigMtime = modifiedAt;
    configuredAgents = agentCatalog.rows();
    defaultAgentId = agentCatalog.defaultAgentId();
    for (Node node : panes.values()) {
      if (node instanceof SessionPane pane) {
        pane.setAgents(configuredAgents);
        pane.setAgentName(currentAgentName());
      }
    }
  }

  /**
   * 会话活动：写索引并刷新左栏列表。
   *
   * @param activity 会话 id / Agent / 本轮提示词 / 时间
   */
  private void onSessionActivity(SessionController.SessionActivity activity) {
    if (sessionIndex == null || activity == null || activity.sessionId().isBlank()) {
      return;
    }
    sessionIndex.record(activity.sessionId(), SessionRecord.titleOf(activity.prompt()),
        activity.agentName(), projectRoot == null ? "" : projectRoot.toString(), activity.at());
    refreshSessionList(activity.sessionId());
  }

  /**
   * 按索引重建左栏会话列表（启动、写入后、切到会话面板时调用）。
   *
   * <p>预览路径不碰索引：24 个评审场景的列表仍用 fixture。</p>
   */
  private void refreshSessionList() {
    refreshSessionList(null);
  }

  /** 刷新列表；只有 promoteId 非空时才改变已有显示顺序。 */
  private void refreshSessionList(String promoteId) {
    if (sessionIndex == null || !preview.isBlank()) {
      return;
    }
    Instant now = Instant.now();
    List<SessionRecord> records = sessionIndex.load();
    Map<String, SessionRecord> loaded = new LinkedHashMap<>();
    for (SessionRecord record : records) loaded.put(record.id(), record);
    if (sessionOrder.isEmpty()) sessionOrder.addAll(loaded.keySet());
    sessionOrder.removeIf(id -> !loaded.containsKey(id));
    for (String id : loaded.keySet()) if (!sessionOrder.contains(id)) sessionOrder.add(id);
    if (promoteId != null && loaded.containsKey(promoteId)) {
      sessionOrder.remove(promoteId);
      sessionOrder.add(0, promoteId);
    }
    List<Session> sessions = new ArrayList<>();
    sessionRecords.clear();
    for (String id : sessionOrder) {
      SessionRecord record = loaded.get(id);
      if (record == null) continue;
      sessionRecords.put(record.id(), record);
      sessions.add(new Session(record.id(),
          record.title().isBlank() ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : record.title(),
          record.agent(),
          SessionTimeFormat.relative(now, record.updatedAt()),
          SessionState.IDLE));
    }
    AppLog.info(LogChannel.APP, "session_list_refreshed records={0}", sessions.size());
    sessionsView.setSessions(sessions);
    if (PANEL_SESSIONS.equals(leftPanel.getUserData())) {
      leftPanel.setContent(sessions.isEmpty() ? SessionsPanelView.emptyState() : sessionsView);
    }
  }

  /**
   * 设置页保存：校验 → mtime 冲突检测 → 原子写入 + .bak（UI_DESIGN §9.3）。
   *
   * <p>设置页已经把增删改都做进草稿配置里，这里不再做行 → profile 的合并，直接落盘。</p>
   *
   * @param draft     设置页的草稿配置
   * @param overwrite {@code true} 表示忽略冲突直接覆盖
   * @return 保存结果
   */
  private SettingsPane.SaveOutcome saveAgentConfig(AcpConfig draft, boolean overwrite) {
    Path file = AppPaths.acpConfigFile();
    try {
      AcpConfigRepository.SaveResult result = acpConfigRepository()
          .save(file, draft, overwrite ? null : agentConfigMtime);
      applyAgentConfig(draft, result.modifiedAt());
      return SettingsPane.SaveOutcome.SAVED;
    } catch (AcpConfigConflictException e) {
      return SettingsPane.SaveOutcome.CONFLICT;
    } catch (RuntimeException e) {
      AppLog.warn(LogChannel.APP, "acp_config_save_failed path={0} error={1}", file, e.getMessage());
      return SettingsPane.SaveOutcome.FAILED;
    }
  }

  /**
   * 保存日志偏好：落盘 + 立即套用级别 / 缓冲等运行期配置。
   *
   * @param logging 新偏好
   * @return {@code false} 表示写盘失败
   */
  private boolean saveLoggingSettings(AppSettings.Logging logging) {
    return SettingsRuntime.save(SettingsRuntime.current().withLogging(logging));
  }

  /**
   * 保存 Git 偏好：落盘后立即按新间隔 / 开关重建刷新定时器；分支切换策略下一次请求即生效。
   *
   * @param git 新偏好
   * @return {@code false} 表示写盘失败
   */
  private boolean saveGitSettings(AppSettings.Git git) {
    if (!SettingsRuntime.remember(SettingsRuntime.current().withGit(git))) {
      return false;
    }
    configureWorkspaceRefreshTimer();
    return true;
  }

  /**
   * 设置页 Reload：从磁盘重读配置。
   *
   * @return 新配置；读取失败返回 {@code null}
   */
  private AcpConfig reloadAgentConfig() {
    try {
      AcpConfig config = acpConfigRepository().loadFromAppRoot(AppPaths.appRoot());
      applyAgentConfig(config, AcpConfigRepository.lastModified(AppPaths.acpConfigFile()));
      return config;
    } catch (RuntimeException e) {
      return null;
    }
  }

  /**
   * 配置仓库（每个调用点新建：无状态，只包一个 ObjectMapper）。
   */
  private static AcpConfigRepository acpConfigRepository() {
    return new AcpConfigRepository(new ObjectMapper());
  }

  /**
   * 当前 Agent 显示名：优先配置里的默认项，其次第一个启用项。
   *
   * @return 名称；没有可用 Agent 时为空串（空态用 no-agent 文案）
   */
  private String currentAgentName() {
    return configuredAgents.stream()
        .filter(agent -> agent.enabled() && agent.id().equals(defaultAgentId))
        .findFirst()
        .or(() -> configuredAgents.stream().filter(Agent::enabled).findFirst())
        .map(Agent::name)
        .orElse("");
  }

  /**
   * 重新扫描工作区：首屏、左栏刷新、右栏 Git 刷新共用同一条路径。
   *
   * <p>扫描中手动请求最多合并一次补刷，定时请求不排队；目录版本与关闭门禁过滤旧结果。</p>
   */
  private void refreshWorkspace() {
    refreshWorkspace(true);
  }

  /** 定时与手动刷新共用后台执行器；异常也必须释放门禁。 */
  private void refreshWorkspace(boolean manual) {
    if (closed || !preview.isBlank() || projectRoot == null || branchSwitching) return;
    if (!manual && !SettingsRuntime.current().git().enabled()) return;
    workspaceRefreshGate.switchRoot(projectRoot);
    var ticket = workspaceRefreshGate.request(manual);
    if (ticket == null) return;
    workspaceExecutor.submit(() -> {
      WorkspaceSnapshot result = null;
      try {
        result = workspaceService.scan(ticket.root());
      } catch (RuntimeException e) {
        AppLog.warn(LogChannel.GIT, "workspace_refresh_failed type={0}", e.getClass().getSimpleName());
      }
      final WorkspaceSnapshot snapshot = result;
      Platform.runLater(() -> {
        try {
          if (snapshot != null && workspaceRefreshGate.accepts(ticket) && !branchSwitching) {
            applyWorkspace(snapshot);
          }
        } finally {
          if (workspaceRefreshGate.complete()) refreshWorkspace();
        }
      });
    });
  }

  /**
   * 把扫描结果回填到文件树 / 分支条 / Git 面板。
   *
   * @param snapshot 工作区快照
   */
  private void applyWorkspace(WorkspaceSnapshot snapshot) {
    WorkspaceSnapshot previous = workspace;
    if (snapshot.equals(previous)) return;
    workspace = snapshot;
    WorkbenchModel.GitSnapshot git = WorkspaceModelMapper.snapshot(snapshot);
    if (previous == null || !git.equals(WorkspaceModelMapper.snapshot(previous))) {
      gitPanel.setSnapshot(git);
      workspaceView.setSnapshot(git);
    }
    if (!snapshot.available() || snapshot.files().isEmpty()) {
      workspaceView.setFiles(List.of());
      workspaceView.setBranches(List.of());
      workspaceView.setSnapshot(git);
      if (PANEL_WORKSPACE.equals(leftPanel.getUserData())) {
        leftPanel.setContent(panelEmpty(LucideIcon.Glyph.FOLDER,
            I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE), I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)));
      }
      statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_NO_PROJECT));
      return;
    }
    if (previous == null || !previous.files().equals(snapshot.files())) {
      workspaceView.setFiles(WorkspaceModelMapper.files(snapshot.files()));
    }
    if (previous == null || !previous.branches().equals(snapshot.branches())
        || !previous.branch().equals(snapshot.branch())) {
      workspaceView.setBranches(WorkspaceModelMapper.branches(snapshot.branches(), snapshot.branch()));
    }
    if (PANEL_WORKSPACE.equals(leftPanel.getUserData())) {
      leftPanel.setContent(workspaceView);
    }
    // 自动刷新不覆盖正在运行 / 等待审批 / 文件页签的状态文案。
    updateStatus();
  }

  /**
   * 填抽屉内容（只在预览场景调用）。
   */
  private void fillDrawer() {
    VBox activity = new VBox();
    activity.getStyleClass().add("fx-drawer-pane");
    activity.getChildren().addAll(
        activityRow("10:24:03", "ok", "Read", "src/main/java/com/fablecode/ui/ChatPanel.java", "0.4s"),
        activityRow("10:24:05", "ok", "Edit", "src/main/java/com/fablecode/acp/AcpClient.java", "1.1s"),
        activityRow("10:24:06", "ok", "Edit", "src/main/java/com/fablecode/ui/ChatPanel.java", "1.8s"),
        activityRow("10:24:08", "ok", "Run", "mvn -q -DskipTests compile", "12.4s"),
        activityRow("10:24:21", "fail", "Run", "mvn -q -DskipTests compile", "0.9s"));
    drawerPanes.put(DRAWER_ACTIVITY, activity);

    Label note = new Label(I18n.get(I18nKeys.UI_DRAWER_OUTPUT_NOTE));
    note.getStyleClass().add("fx-drawer-note");
    note.setWrapText(true);
    Label output = new Label(PreviewFixtures.output());
    output.getStyleClass().add("fx-drawer-output");
    VBox outputPane = new VBox(note, output);
    outputPane.getStyleClass().add("fx-drawer-pane");
    drawerPanes.put(DRAWER_OUTPUT, outputPane);

    drawerPanes.put(DRAWER_LOGS, buildLogsPane(PreviewFixtures.logs()));
    drawer.setContent(drawerPanes.get(activeDrawer));
  }

  /**
   * 生产路径的 Activity / Output 抽屉：首次建节点，之后每次换会话清空旧行。
   */
  private void bindProductionDrawers() {
    if (activityScroll == null) {
      activityRows.getStyleClass().add("fx-drawer-pane");
      activityEmpty = new Label(I18n.get(I18nKeys.UI_ACTIVITY_EMPTY));
      activityEmpty.getStyleClass().add("fx-drawer-empty");
      activityEmpty.setWrapText(true);
      VBox activityContent = new VBox(activityEmpty, activityRows);
      activityContent.getStyleClass().add("fx-drawer-pane");
      activityScroll = FScrollPane.of(activityContent).fitToWidth(true).verticalOnly();
      activityScroll.vvalueProperty().addListener((obs, oldValue, value) ->
          activityFollowing = value.doubleValue() >= 0.98);


      outputLines.getStyleClass().add("fx-drawer-pane");
      Label note = new Label(I18n.get(I18nKeys.UI_DRAWER_OUTPUT_NOTE));
      note.getStyleClass().add("fx-drawer-note");
      note.setWrapText(true);
      VBox outputContent = new VBox(note, outputLines);
      outputContent.getStyleClass().add("fx-drawer-pane");
      outputScroll = FScrollPane.of(outputContent).fitToWidth(true).verticalOnly();
      outputScroll.vvalueProperty().addListener((obs, oldValue, value) ->
          outputFollowing = value.doubleValue() >= 0.98);
    }
    activityRows.getChildren().clear();
    activityRowNodes.clear();
    activityEmpty.setVisible(true);
    activityEmpty.setManaged(true);
    outputLines.getChildren().clear();
    outputQueue.clear();
    activityFollowing = true;
    outputFollowing = true;
    drawerPanes.put(DRAWER_ACTIVITY, activityScroll);
    drawerPanes.put(DRAWER_OUTPUT, outputScroll);
    if (DRAWER_ACTIVITY.equals(activeDrawer) || DRAWER_OUTPUT.equals(activeDrawer)) {
      drawer.setContent(drawerPanes.get(activeDrawer));
    }
  }

  /**
   * 工具活动刷新：同一 toolCallId 就地替换行，保持时间顺序。
   *
   * @param update 工具活动
   */
  private void onToolActivity(SessionController.ToolActivityUpdate update) {
    if (update == null || activityScroll == null) {
      return;
    }
    Node row = activityRow(update.activity(), update.time());
    Node previous = activityRowNodes.put(update.toolCallId(), row);
    int index = previous == null ? -1 : activityRows.getChildren().indexOf(previous);
    if (index >= 0) {
      activityRows.getChildren().set(index, row);
    } else {
      activityRows.getChildren().add(row);
    }
    activityEmpty.setVisible(false);
    activityEmpty.setManaged(false);
    if (activityFollowing) {
      activityScroll.setVvalue(1.0);
    }
  }

  /**
   * Agent stderr 一行：追加到 Output 抽屉，超出上限丢最早的行。
   *
   * @param line 已脱敏文本
   */
  private void onAgentStderr(String line) {
    if (line == null || line.isBlank() || outputScroll == null) {
      return;
    }
    Label label = new Label(line);
    label.getStyleClass().add("fx-drawer-output");
    label.setWrapText(true);
    outputLines.getChildren().add(label);
    outputQueue.addLast(label);
    while (outputQueue.size() > OUTPUT_MAX_LINES) {
      outputLines.getChildren().remove(outputQueue.removeFirst());
    }
    if (outputFollowing) {
      outputScroll.setVvalue(1.0);
    }
  }

  /**
   * 一条真实工具活动行（原型 {@code .act-line}）。
   *
   * @param activity 工具活动
   * @param time     开始时间
   * @return 节点
   */
  private Node activityRow(ToolActivity activity, String time) {
    Label timeLabel = new Label(time);
    timeLabel.getStyleClass().add("fx-act-time");
    Node icon = switch (activity.state()) {
      case COMPLETED -> lucide(LucideIcon.Glyph.CHECK_CIRCLE, 13, "fx-act-ok");
      case FAILED -> lucide(LucideIcon.Glyph.ALERT_CIRCLE, 13, "fx-act-fail");
      case RUNNING -> lucide(LucideIcon.Glyph.LOADER, 13, "fx-act-run");
      case CANCELLED -> lucide(LucideIcon.Glyph.X, 13, null);
      default -> lucide(LucideIcon.Glyph.CLOCK, 13, null);
    };
    Label toolLabel = new Label(activity.displayName());
    toolLabel.getStyleClass().add("fx-act-tool");
    Label argLabel = new Label(activity.target());
    argLabel.getStyleClass().add("fx-act-arg");
    HBox.setHgrow(argLabel, Priority.ALWAYS);
    argLabel.setMaxWidth(Double.MAX_VALUE);
    Label durationLabel = new Label(activityRightText(activity));
    durationLabel.getStyleClass().add("fx-act-dur");

    HBox row = new HBox(timeLabel, icon, toolLabel, argLabel, durationLabel);
    row.getStyleClass().add("fx-act-line");
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  /**
   * 活动行右侧文案：已结束优先耗时，未结束用状态文案（原型 Cancelled / Running）。
   *
   * @param activity 工具活动
   * @return 展示值
   */
  private static String activityRightText(ToolActivity activity) {
    if (activity.state() == ToolState.COMPLETED || activity.state() == ToolState.FAILED) {
      if (!activity.duration().isBlank()) {
        return activity.duration();
      }
    }
    String key = activity.statusKey();
    return I18n.get(key == null || key.isBlank()
        ? activity.state().defaultStatusKey() : key);
  }

  /**
   * 日志抽屉：过滤条 + 日志行。
   *
   * @param logs 日志行
   */
  private Node buildLogsPane(List<LogEntry> logs) {
    VBox pane = new VBox();
    pane.getStyleClass().addAll("fx-drawer-pane", "fx-log-pane");

    FButton level = FButton.of(I18n.get(I18nKeys.UI_LOG_LEVEL_ALL), FButton.Variant.DEFAULT)
        .icon(lucide(LucideIcon.Glyph.CHEVRON_DOWN, 12, "fx-log-filter-icon"))
        .size(FButton.Size.MINI);
    FButton channel = FButton.of(I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL), FButton.Variant.DEFAULT)
        .icon(lucide(LucideIcon.Glyph.CHEVRON_DOWN, 12, "fx-log-filter-icon"))
        .size(FButton.Size.MINI);
    FIconButton follow = new FIconButton(
        lucide(LucideIcon.Glyph.ARROW_DOWN, 14, "fx-log-follow-icon"), FIconButton.Size.COMPACT);
    follow.getStyleClass().add("fx-log-follow-button");
    follow.tooltip(I18n.get(I18nKeys.UI_LOG_FOLLOW));
    follow.setAccessibleText(I18n.get(I18nKeys.UI_LOG_FOLLOW));
    follow.setActive(logFollowing);
    follow.setOnAction(event -> {
      setLogFollowing(!logFollowing);
      if (logFollowing) {
        scrollToLogsEnd();
      }
    });
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    Label count = new Label(I18n.get(I18nKeys.UI_LOG_BUFFER, logs.size()));
    count.getStyleClass().add("fx-log-count");
    FIconButton clear = new FIconButton(
        lucide(LucideIcon.Glyph.TRASH, 14, "fx-log-tool-icon"), FIconButton.Size.COMPACT);
    clear.tooltip(I18n.get(I18nKeys.UI_LOG_CLEAR));
    clear.setOnAction(event -> {
      logEpoch++;
      if (logRows != null) {
        logRows.getChildren().clear();
      }
      LogSystem.clearBuffer();
      if (logCount != null) {
        logCount.setText(I18n.get(I18nKeys.UI_LOG_BUFFER, 0));
      }
    });
    FIconButton open = new FIconButton(
        lucide(LucideIcon.Glyph.FOLDER_OPEN, 14, "fx-log-tool-icon"), FIconButton.Size.COMPACT);
    open.tooltip(I18n.get(I18nKeys.UI_LOG_OPEN_DIR));
    FIconButton export = new FIconButton(
        lucide(LucideIcon.Glyph.EXTERNAL, 14, "fx-log-tool-icon"), FIconButton.Size.COMPACT);
    export.tooltip(I18n.get(I18nKeys.UI_LOG_EXPORT));
    export.setDisable(true);

    HBox tools = new HBox(6, level, channel, spacer, count, follow, clear, open, export);
    tools.getStyleClass().add("fx-log-tools");
    tools.setAlignment(Pos.CENTER_LEFT);
    pane.getChildren().add(tools);

    VBox rows = new VBox();
    rows.getStyleClass().add("fx-log-rows");
    for (LogEntry entry : logs) {
      rows.getChildren().add(logRow(entry));
    }
    FScrollPane scroll = FScrollPane.of(rows).fitToWidth(true).verticalOnly();
    // 只处理用户上滚：程序化滚到底或内容未超过视口时不关闭 Follow。
    scroll.vvalueProperty().addListener((obs, oldValue, value) -> {
      if (logAutoScroll || !logFollowing || value.doubleValue() >= 0.98
          || logContentFits(scroll)) {
        return;
      }
      setLogFollowing(false);
    });
    VBox.setVgrow(scroll, Priority.ALWAYS);
    pane.getChildren().add(scroll);
    logRows = rows;
    logScroll = scroll;
    logCount = count;
    logFollowButton = follow;
    // Follow 默认开启：先直接置底，再在布局完成后补一次，避免首次打开停在顶部。
    logAutoScroll = true;
    scroll.setVvalue(1.0);
    scrollToLogsEnd();
    return pane;
  }

  /**
   * 绑定日志环形缓冲的实时增量；回调线程只做事件转发，节点更新回到 JavaFX 线程。
   */
  private void bindLogStream() {
    if (logListenerBound) {
      return;
    }
    LogSystem.addListener(logListener);
    logListenerBound = true;
  }

  /**
   * 收到一条实时日志。
   */
  private void onLogEvent(com.fablecode.logging.LogEvent event) {
    if (event == null || closed) {
      return;
    }
    long epoch = logEpoch;
    Platform.runLater(() -> {
      if (closed || logRows == null || epoch != logEpoch) {
        return;
      }
      LogEntry entry = LogModelMapper.rows(List.of(event), 1).stream().findFirst().orElse(null);
      if (entry == null) {
        return;
      }
      logRows.getChildren().add(logRow(entry));
      while (logRows.getChildren().size() > 200) {
        logRows.getChildren().remove(0);
      }
      if (logCount != null) {
        logCount.setText(I18n.get(I18nKeys.UI_LOG_BUFFER, logRows.getChildren().size()));
      }
      if (logFollowing) {
        scrollToLogsEnd();
      }
    });
  }

  /** 将 Logs 视图跟随到末尾。 */
  private void scrollToLogsEnd() {
    // 追加行后需要等一次布局，vvalue 才会对应新的内容高度；期间产生的 vvalue 变化不算用户上滚。
    logAutoScroll = true;
    Platform.runLater(() -> {
      if (logFollowing && logScroll != null) {
        logScroll.setVvalue(1.0);
      }
      Platform.runLater(() -> logAutoScroll = false);
    });
  }

  /**
   * 更新 Follow 状态并同步图标高亮。
   *
   * @param value 是否跟随
   */
  private void setLogFollowing(boolean value) {
    logFollowing = value;
    if (logFollowButton != null) {
      logFollowButton.setActive(value);
    }
  }

  /**
   * 日志内容是否还没超出视口（此时没有可滚动空间，不应关闭 Follow）。
   *
   * @param scroll 日志滚动容器
   * @return true 表示内容可完整显示
   */
  private static boolean logContentFits(FScrollPane scroll) {
    if (scroll == null || scroll.getContent() == null) {
      return true;
    }
    double contentHeight = scroll.getContent().getBoundsInLocal().getHeight();
    double viewportHeight = scroll.getViewportBounds().getHeight();
    return viewportHeight <= 0 || contentHeight <= viewportHeight + 1;
  }

  /**
   * 一条日志。
   */
  private Node logRow(LogEntry entry) {
    Label time = new Label(entry.time());
    time.getStyleClass().add("fx-log-time");
    // 时间 / 级别 / 通道是固定列，不参与压缩；消息再长也只让消息换行。
    time.setMinWidth(Region.USE_PREF_SIZE);
    Label level = new Label(entry.level());
    level.getStyleClass().addAll("fx-log-level", "fx-log-level-"
        + entry.level().toLowerCase(java.util.Locale.ROOT));
    level.setMinWidth(Region.USE_PREF_SIZE);
    Label channel = new Label(entry.channel());
    channel.getStyleClass().add("fx-log-channel");
    channel.setMinWidth(Region.USE_PREF_SIZE);
    Label message = new Label(entry.message());
    message.getStyleClass().add("fx-log-msg");
    message.setWrapText(true);
    HBox.setHgrow(message, Priority.ALWAYS);
    message.setMaxWidth(Double.MAX_VALUE);

    HBox row = new HBox(8, time, level, channel, message);
    row.getStyleClass().add("fx-log-line");
    // 多行日志从顶部对齐，时间与首行文字保持同一基线。
    row.setAlignment(Pos.TOP_LEFT);
    return row;
  }

  /**
   * 抽屉活动行。
   */
  private Node activityRow(String time, String state, String tool, String arg, String duration) {
    Label timeLabel = new Label(time);
    timeLabel.getStyleClass().add("fx-act-time");
    Node icon = lucide("fail".equals(state) ? LucideIcon.Glyph.ALERT_CIRCLE
        : LucideIcon.Glyph.CHECK_CIRCLE, 13, "fail".equals(state) ? "fx-act-fail" : "fx-act-ok");
    Label toolLabel = new Label(tool);
    toolLabel.getStyleClass().add("fx-act-tool");
    Label argLabel = new Label(arg);
    argLabel.getStyleClass().add("fx-act-arg");
    HBox.setHgrow(argLabel, Priority.ALWAYS);
    argLabel.setMaxWidth(Double.MAX_VALUE);
    Label durationLabel = new Label(duration);
    durationLabel.getStyleClass().add("fx-act-dur");

    HBox row = new HBox(timeLabel, icon, toolLabel, argLabel, durationLabel);
    row.getStyleClass().add("fx-act-line");
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  /**
   * 造一个 Lucide 图标。
   */
  private Node lucide(LucideIcon.Glyph glyph, double size, String style) {
    return LucideIcon.create(glyph, size, style);
  }

  /**
   * 预览场景声明。
   */
  private record SceneSpec(String sessionTitle, List<com.fablecode.ui.conversation.ConversationItem> items,
                           SessionState state, String left, boolean leftEmptyWorkspace,
                           boolean leftEmptySessions, boolean right, String drawer,
                           boolean settings, String settingsPane, String agentsState,
                           SessionPane.PermissionMode permission, WorkbenchModel.GitSnapshot git,
                           List<String> files, String activeFile, String statusText, int jump,
                           String branchError) {

    /**
     * 解析场景名。
     */
    static SceneSpec of(String name) {
      String title = "Refactor cancel flow";
      String left = PANEL_WORKSPACE;
      boolean emptyWorkspace = false;
      boolean emptySessions = false;
      boolean right = false;
      String drawer = null;
      boolean settings = false;
      String settingsPane = SettingsPane.PANE_AGENTS;
      String agentsState = "normal";
      SessionPane.PermissionMode permission = SessionPane.PermissionMode.EDITS;
      var git = PreviewFixtures.gitChanges();
      List<String> files = List.of();
      String activeFile = null;
      String status = I18n.get(I18nKeys.STATUS_READY);
      int jump = 0;
      String branchError = "";

      List<com.fablecode.ui.conversation.ConversationItem> items =
          PreviewFixtures.standard();
      SessionState state = SessionState.IDLE;

      switch (name) {
        case "empty" -> {
          title = I18n.get(I18nKeys.SESSIONS_NEW);
          items = PreviewFixtures.empty();
          status = I18n.get(I18nKeys.UI_STATUS_NO_MESSAGES);
        }
        case "no-project" -> {
          title = I18n.get(I18nKeys.SESSIONS_NEW);
          items = PreviewFixtures.empty();
          emptyWorkspace = true;
          status = I18n.get(I18nKeys.UI_STATUS_NO_MESSAGES);
        }
        case "no-sessions" -> {
          title = I18n.get(I18nKeys.SESSIONS_NEW);
          items = PreviewFixtures.empty();
          left = PANEL_SESSIONS;
          emptySessions = true;
          status = I18n.get(I18nKeys.UI_STATUS_NO_MESSAGES);
        }
        case "long" -> {
          title = "Permission round-trip";
          items = PreviewFixtures.longThread();
        }
        case "running" -> {
          items = PreviewFixtures.running();
          state = SessionState.RUNNING;
          drawer = DRAWER_ACTIVITY;
          status = I18n.get(I18nKeys.UI_SESSION_BUSY);
        }
        case "jump" -> {
          items = PreviewFixtures.running();
          state = SessionState.RUNNING;
          drawer = DRAWER_ACTIVITY;
          status = I18n.get(I18nKeys.UI_SESSION_BUSY);
          jump = 2;
        }
        case "permission" -> {
          items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("standard"));
          state = SessionState.WAITING;
          drawer = DRAWER_ACTIVITY;
          status = I18n.get(I18nKeys.UI_SESSION_WAITING_APPROVAL);
        }
        case "permission-custom" -> {
          items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("custom"));
          state = SessionState.WAITING;
          drawer = DRAWER_ACTIVITY;
          status = I18n.get(I18nKeys.UI_SESSION_WAITING_APPROVAL);
        }
        case "permission-none" -> {
          items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("none"));
          state = SessionState.WAITING;
          drawer = DRAWER_ACTIVITY;
          status = I18n.get(I18nKeys.UI_SESSION_WAITING_APPROVAL);
        }
        case "perm-open" -> permission = SessionPane.PermissionMode.ALL;
        case "perm-plan" -> permission = SessionPane.PermissionMode.PLAN;
        case "failed" -> {
          items = PreviewFixtures.failed();
          state = SessionState.FAILED;
          drawer = DRAWER_LOGS;
          status = I18n.get(I18nKeys.UI_SESSION_FAILED);
        }
        case "notes" -> items = PreviewFixtures.notes();
        case "git" -> {
          right = true;
          drawer = DRAWER_LOGS;
        }
        case "git-clean" -> {
          right = true;
          git = PreviewFixtures.gitClean();
        }
        case "git-norepo" -> {
          right = true;
          git = PreviewFixtures.gitNoRepo();
        }
        case "branch-error" -> branchError = I18n.get(
            I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCH_FAILED, "release/0.1",
            I18n.get(I18nKeys.UI_GIT_SWITCH_CHANGED));
        case "tabs" -> {
          files = List.of(
              "src/main/java/com/fablecode/acp/AcpClient.java",
              "src/main/java/com/fablecode/ui/ChatPanel.java",
              "src/main/resources/i18n/messages_en.properties");
          activeFile = "src/main/java/com/fablecode/acp/AcpClient.java";
        }
        case "settings" -> {
          settings = true;
        }
        case "settings-agents" -> {
          // preview-ui.ps1 用 settings-agents 指 Agents 分区；与原型场景名保持一致。
          settings = true;
        }
        case "settings-logging" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_LOGGING;
        }
        case "settings-git" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_GIT;
        }
        case "settings-about" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_ABOUT;
        }
        case "settings-readonly" -> {
          settings = true;
          agentsState = "readonly";
        }
        case "settings-dirty" -> {
          settings = true;
          agentsState = "dirty";
        }
        case "settings-invalid" -> {
          settings = true;
          agentsState = "invalid";
        }
        case "settings-empty" -> {
          settings = true;
          agentsState = "empty";
        }
        case "settings-check-ok" -> {
          settings = true;
          agentsState = "check-ok";
        }
        case "settings-check-fail" -> {
          settings = true;
          agentsState = "check-fail";
        }
        case "drawer" -> drawer = DRAWER_ACTIVITY;
        default -> {
          // standard 及其它未知值都落在标准会话
        }
      }
      return new SceneSpec(title, items, state, left, emptyWorkspace, emptySessions, right,
          drawer, settings, settingsPane, agentsState, permission, git, files, activeFile, status,
          jump, branchError);
    }
  }
}
