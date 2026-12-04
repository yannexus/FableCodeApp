package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AcpConfigConflictException;
import com.fablecode.agent.AcpConfigRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogSystem;
import com.fablecode.session.SessionIndex;
import com.fablecode.session.SessionRecord;
import com.fablecode.session.SessionSelection;
import com.fablecode.session.SessionSelectionMemory;
import com.fablecode.session.SessionTimeFormat;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.runtime.AppPaths;
import com.fablecode.settings.AppSettings;
import com.fablecode.settings.KeyBindings;
import com.fablecode.settings.WorkspaceTreeStateStore;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.font.SessionFontStyles;
import com.fableui.ui.components.FActivityBar;
import com.fableui.ui.components.FButton;
import com.fablecode.ui.components.FFileTree;
import com.fablecode.ui.components.FDrawer;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.components.FImageThumb;
import com.fableui.ui.components.FNotice;
import com.fableui.ui.components.FNoticeCenter;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FSidePanel;
import com.fableui.ui.components.FStatusBar;
import com.fableui.ui.components.FTabBar;
import com.fableui.ui.components.FTabItem;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.components.PopoverItem;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.DesktopNotifier;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.LogEntry;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fablecode.workspace.FileContent;
import com.fablecode.workspace.WorkspaceFile;
import com.fablecode.workspace.WorkspaceService;
import com.fablecode.workspace.WorkspaceSnapshot;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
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

  /** 抽屉页签 id：输出。 */
  private static final String DRAWER_OUTPUT = "output";

  /** 抽屉页签 id：日志。 */
  private static final String DRAWER_LOGS = "logs";

  /** 状态栏按钮选中类。 */
  private static final String ON = "on";

  /** 后台任务 id：工作区扫描。 */
  private static final String TASK_WORKSPACE_SCAN = "workspace-scan";

  /** 后台任务 id：Git 写操作（同步 / 回滚删除）。 */
  private static final String TASK_GIT_WRITE = "git-write";

  /** 后台任务 id：分支切换。 */
  private static final String TASK_BRANCH_SWITCH = "branch-switch";

  /** 预览场景的示例项目名（与原型 .btn-project 的 pname 一致，仅开发期 fixture 使用）。 */
  private static final String PREVIEW_PROJECT_NAME = "fablecode";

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

  /** 右下角应用内通知；空白区域不参与命中。 */
  private final FNoticeCenter noticeCenter = new FNoticeCenter();

  /** 桌面托盘提醒：只在主窗口最小化 / 失焦时由通知中心调用。 */
  private final DesktopNotifier desktopNotifier = new DesktopNotifier();

  /** 后台任务注册表：状态栏显示工作区扫描 / Git / 分支切换 / 会话恢复。 */
  private final BackgroundTasks backgroundTasks = new BackgroundTasks();

  /** 页签右键菜单：复用 FPopover，不引入原生 ContextMenu 的第二套外观。 */
  private final com.fableui.ui.components.FPopover tabContextPopover =
      new com.fableui.ui.components.FPopover().group("tab-menu");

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

  /** 生产抽屉：Agent stderr 行容器。 */
  private final VBox outputLines = new VBox();

  /** 生产抽屉：stderr 行环形队列（只保留最近 2000 行）。 */
  private final Deque<Node> outputQueue = new ArrayDeque<>();

  /** 生产抽屉：输出滚动容器。 */
  private FScrollPane outputScroll;

  /** 生产抽屉：日志行容器。 */
  private VBox logRows;

  /** 生产抽屉：日志滚动容器。 */
  private FScrollPane logScroll;

  /** 生产抽屉：日志计数标签。 */
  private Label logCount;

  /** Logs 的 Follow 图标按钮；上滚自动关闭时同步取消高亮。 */
  private FButton logFollowButton;

  /** Logs 级别过滤触发器（空串表示全部）。 */
  private FButton logLevelButton;

  /** Logs 通道过滤触发器（空串表示全部）。 */
  private FButton logChannelButton;

  /** Logs 过滤无匹配时的提示行。 */
  private Label logEmpty;

  /** Logs 当前级别过滤值（空串表示全部）。 */
  private String logLevelFilter = "";

  /** Logs 当前通道过滤值（空串表示全部）。 */
  private String logChannelFilter = "";

  /** Logs 是否自动跟随底部；Follow 是手动开关，不随滚动自动关闭。 */
  private boolean logFollowing = true;

  /** 清空 Logs 后使已排队的旧 UI 回调失效。 */
  private long logEpoch;

  /** Output 是否自动跟随底部。 */
  private boolean outputFollowing = true;

  /** 生产抽屉：日志监听器已注册。 */
  private boolean logListenerBound;

  /** 稳定的日志监听器引用，便于注销。 */
  private final com.fablecode.logging.LogListener logListener = this::onLogEvent;

  /** 日志抽屉最多保留的行数。 */
  private static final int LOG_UI_ROWS = 200;

  /** 实时日志待处理队列上限；超出时只丢弃实时刷新，不影响环形缓冲与落盘。 */
  private static final int LOG_UI_QUEUE_MAX = 4096;

  /** 日志 UI 刷新最小间隔：恢复会话回放时把上千条日志合并成每 100ms 一次。 */
  private static final long LOG_UI_INTERVAL_NANOS = 100_000_000L;

  /** 日志实时增量队列（有界，满了丢弃最早的实时刷新，环形缓冲仍保留全文）；FX 线程按批合并。 */
  private final Queue<LogEvent> pendingLogEvents =
      new java.util.concurrent.ArrayBlockingQueue<>(LOG_UI_QUEUE_MAX);

  /** 是否已经排了一次日志合并任务，避免每条日志各排一个 FX 任务。 */
  private final AtomicBoolean logDrainScheduled = new AtomicBoolean();

  /** 日志抽屉是否可见；仅 FX 线程写，日志线程只读，抽屉关闭时实时日志不进 UI。 */
  private volatile boolean logUiVisible;

  /** Output 抽屉是否可见；抽屉收起时 stderr 只进缓冲，不建节点也不布局。 */
  private boolean outputUiVisible;

  /** Output 抽屉收起期间缓冲的 stderr 行；打开时一次补齐。 */
  private final Deque<String> pendingOutputLines = new ArrayDeque<>();

  /** 上次把实时日志刷进抽屉的时间（纳秒）。 */
  private long lastLogUiNanos;

  /** 是否已排队一次节流窗口结束后的刷新。 */
  private boolean logDrainDelayed;

  /** stderr 保留行数上限。 */
  private static final int OUTPUT_MAX_LINES = 2_000;

  /** 日志时间 / 级别固定列；通道按内容宽度，消息起点不强行对齐。 */
  // HH:mm:ss.SSS 共 12 个等宽字符，11px 下需要约 73px；原型给 82px，留足字体回退余量。
  private static final double LOG_TIME_WIDTH = 82;
  private static final double LOG_LEVEL_WIDTH = 44;

  /** 最近工作区最多展示 / 保存的数量。 */
  private static final int MAX_RECENT_WORKSPACES = 5;

  /** 工作区文件树。 */
  private final WorkspacePanelView workspaceView = new WorkspacePanelView();

  /** 工作区面板头：在文件管理器中打开目录。 */
  private FButton openWorkspaceButton;

  /** 工作区面板头：折叠 / 展开全部按钮；图标与提示随文件树状态变化。 */
  private FButton treeFoldButton;

  /** 会话列表。 */
  private final SessionsPanelView sessionsView = new SessionsPanelView();

  /** Git 面板。 */
  private final GitPanelView gitPanel = new GitPanelView();

  /** 右栏 Git 工具：拉取远端引用。 */
  private FButton gitFetchTool;

  /** 右栏 Git 工具：拉取并合并上游。 */
  private FButton gitPullTool;

  /** 右栏 Git 工具：合并上游。 */
  private FButton gitMergeTool;

  /** 右栏 Git 工具：提交（`git add -A` 后提交全部改动）。 */
  private FButton gitCommitTool;

  /** 右栏 Git 工具：推送到当前分支上游。 */
  private FButton gitPushTool;

  /** 右栏 Git 工具：重新扫描工作区。 */
  private FButton gitRefreshTool;

  /** 路径 → Git 状态字母（M / A / D / U）；文件页签标题按它着色。 */
  private final Map<String, String> gitMarks = new LinkedHashMap<>();

  /** 当前会话页（最近激活的会话页签；没有会话页签时为 null）。 */
  private SessionPane sessionPane;

  /** 生产路径的会话服务接线；预览场景为 null（AGENTS.md §6.3 第 8 条：fixture 不接生产路径）。 */
  private SessionController sessionController;

  /** 首个会话页签 id；后续会话页签为 {@code session:2}、{@code session:3}… */
  private static final String SESSION_TAB = "session";

  /** 已打开的会话页签（id → 页 + 控制器）；预览场景控制器为 null。 */
  private final Map<String, SessionTab> sessionTabs = new LinkedHashMap<>();

  /** 真实会话 id → 页签 id；从列表再次打开同一会话时只聚焦，不新建页签。 */
  private final Map<String, String> sessionTabBySession = new LinkedHashMap<>();

  /** 已分配的页签后缀序号；关闭后重开不复用旧 id。 */
  private int sessionTabSeq;

  /** 待就地同步到左栏列表的会话 id（状态 / agent 高频变化，节流后合批）。 */
  private final java.util.Set<String> pendingSessionRowSync = new java.util.HashSet<>();

  /** 列表就地同步的节流定时器（FX 线程）。 */
  private final javafx.animation.PauseTransition sessionRowSyncDelay =
      new javafx.animation.PauseTransition(javafx.util.Duration.millis(150));

  /**
   * 一个已打开的会话页签。
   *
   * @param id         页签 id
   * @param pane       会话页
   * @param controller 生产路径的控制器；预览场景为 null
   */
  private record SessionTab(String id, SessionPane pane, SessionController controller) {
  }

  /** 分支确认框去重；执行期间阻止新任务和目录切换。 */
  private boolean branchSwitchPending;

  /** 当前分支确认窗口，关闭工作台时一并释放。 */
  private FxDialog branchDialog;

  /** 是否正在后台切换分支。 */
  private boolean branchSwitching;

  /** 是否正在执行 fetch / pull / merge / commit / push，防止并发写同一个工作区。 */
  private boolean gitSyncRunning;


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

  /** 文件预览读取：磁盘 IO 走虚拟线程，JavaFX 节点仍只在应用线程创建。 */
  private final ExecutorService fileReadExecutor = Executors.newVirtualThreadPerTaskExecutor();

  /** 会话索引串行读写：同一份 JSON 不能同时被 FX 线程和后台任务修改。 */
  private final ExecutorService persistenceExecutor = Executors.newSingleThreadExecutor(runnable -> {
    Thread thread = new Thread(runnable, "fablecode-session-index");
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

  /** 会话级配置选择的内存缓存；恢复读取直接命中，落盘交给会话索引。 */
  private final Map<String, SessionSelection> sessionSelections = new ConcurrentHashMap<>();

  /** 服务层使用的选择读写：先更新内存，再串行写回 {@code sessions.json}。 */
  private final SessionSelectionMemory selectionMemory = new SessionSelectionMemory() {
    @Override
    public SessionSelection find(String sessionId) {
      return sessionId == null || sessionId.isBlank()
          ? SessionSelection.EMPTY : sessionSelections.getOrDefault(sessionId, SessionSelection.EMPTY);
    }

    @Override
    public void remember(String sessionId, SessionSelection selection) {
      if (sessionId == null || sessionId.isBlank() || selection == null || selection.isBlank()) {
        return;
      }
      sessionSelections.put(sessionId, selection);
      persistenceExecutor.execute(() -> {
        SessionRecord updated = sessionIndex == null ? null : sessionIndex.updateSelection(sessionId, selection);
        if (updated != null) {
          Platform.runLater(() -> sessionRecords.put(updated.id(), updated));
        }
      });
    }
  };

  /** 左栏当前显示顺序；普通刷新不因时间文本变化而重排，只有最新活动才置顶。 */
  private final List<String> sessionOrder = new ArrayList<>();

  /** 会话列表刷新请求序号；后台读盘返回时只应用最新一次。 */
  private long sessionListRequest;

  /** 载入 {@code acp.json} 时的 mtime；保存时作为冲突检测的期望值（{@code null} 表示文件不存在）。 */
  private Instant agentConfigMtime;

  /** 所有刷新入口共用的请求门禁，只在 JavaFX 线程访问。 */
  private final com.fablecode.workspace.WorkspaceRefreshGate workspaceRefreshGate =
      new com.fablecode.workspace.WorkspaceRefreshGate();

  /** Git / 工作区自动刷新定时器；间隔由 settings.git.statusRefreshIntervalSec 决定。 */
  private final javafx.animation.Timeline workspaceRefreshTimer = new javafx.animation.Timeline();

  /** 关闭后不再排队刷新。 */
  private boolean closed;

  /** 标题栏分支切换器（项目名之后，取代左侧面板的分支条）。 */
  private final BranchSwitcherView branchSwitcher = new BranchSwitcherView();

  /** 文件树视图状态存储（data/workspace.json）；没有工作区时不读不写。 */
  private WorkspaceTreeStateStore treeStateStore;

  /** 应用记忆的展开 / 选中状态期间抑制写盘。 */
  private boolean restoringTreeState;

  /** 待恢复的文件页签（按保存顺序）与需要激活的路径。 */
  private List<String> pendingRestoreFiles = List.of();
  private String pendingRestoreActive = "";

  /** 当前打开的文件页签路径（按页签顺序）。 */
  private final List<String> openFilePaths = new ArrayList<>();

  /** 树状态写盘节流：连续展开 / 选中只写最后一次。 */
  private final javafx.animation.PauseTransition treeStateSaveDelay =
      new javafx.animation.PauseTransition(javafx.util.Duration.millis(500));

  /** 设置页。 */
  private SettingsPane settingsPane;

  /** 抽屉当前页签。 */
  private String activeDrawer = DRAWER_OUTPUT;

  /** 标题栏项目名：未打开工作区时显示空态标题，不再用应用名冒充项目名。 */
  private final Label projectName = new Label(I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE));

  /** 预览场景名。 */
  private String preview = "";

  /** 程序化同步活动栏选中态时，抑制回调（避免「select → toggle → 收起」）。 */
  private boolean syncingBar;

  /** 程序化同步右侧活动栏选中态时，抑制回调（避免收起面板时又触发 toggle）。 */
  private boolean syncingRightBar;

  /** 状态栏按钮。 */
  private FButton statusDrawer;
  private FButton statusGit;

  /** 状态栏 Copy path：只在文件页签激活时出现。 */
  private FButton statusCopyPath;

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
    FFlex main = FFlex.row().gap(0).align(FFlex.Align.START);
    main.add(leftBar, leftWrap, centerBox, rightWrap, rightBar);
    FFlex.setGrow(centerBox, 1);
    centerBox.setPrefWidth(0);
    VBox.setVgrow(main, Priority.ALWAYS);
    root.getChildren().addAll(main, statusBar);

    getChildren().addAll(root, overlay);

    // 应用内通知：固定在右下角，距右 16 / 距底 32（避开状态栏）；层本身不参与命中。
    noticeCenter.setDesktopSink(desktopNotifier);
    StackPane.setAlignment(noticeCenter, Pos.BOTTOM_RIGHT);
    StackPane.setMargin(noticeCenter, new Insets(0, 16, 32, 0));
    getChildren().add(noticeCenter);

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
    // 后台任务变化（扫描 / Git / 分支切换）时刷新状态栏；会话恢复由 setState 回调触发。
    backgroundTasks.setOnChange(this::updateStatus);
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
    // 88 = 2 × 44（左右活动栏宽度，跟随 -fx-fableui-activity-width；原为 2 × 48）
    double free = Math.max(0, root.getWidth() - 88);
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
    // 页签栏不再放常驻工具按钮；右键页签仍是唯一的页签管理入口。
    tabBar.setOnTabMenuRequested(this::showTabContextMenu);
    // 没有页签时整条页签栏不出现：空态页直接贴到中央区顶部，不留 36px 空栏。
    tabBar.visibleProperty().bind(tabBar.emptyProperty().not());
    tabBar.managedProperty().bind(tabBar.visibleProperty());
    paneHost.getStyleClass().add("fx-panes");
    VBox.setVgrow(paneHost, Priority.ALWAYS);

    tabBar.selectedIdProperty().addListener((obs, oldValue, id) -> activateTab(id));
    tabBar.setOnTabCloseRequested(item -> {
      Node removed = panes.remove(item.id());
      if (removed == settingsPane) settingsPane = null;
      SessionTab session = sessionTabs.remove(item.id());
      if (session != null) {
        // 先留 id：关闭控制器 / 销毁页面后再取可能被清空，列表行就不知道该回落哪一行。
        String sessionId = session.pane().sessionId();
        if (session.controller() != null) {
          session.controller().close();
        }
        // 浮层在场景上挂了常驻过滤器，销毁页面前必须解除，否则 Scene 会留住整棵会话树。
        session.pane().dispose();
        if (sessionId != null && !sessionId.isBlank()) {
          sessionTabBySession.remove(sessionId);
          // 页签关了就没有任何实时活动；列表行立即回落 Ready，不能等下一次索引刷新或节流同步。
          sessionsView.updateState(sessionId, stateOf(sessionId));
        }
        if (sessionPane == session.pane()) {
          // 关掉当前会话后，左栏仍应指向一个真实存在的会话；若接下来激活的是文件页，
          // 选中态就停在最近打开的那个会话页签上，而不是悬空。
          SessionTab fallback = lastSessionTab();
          sessionPane = fallback == null ? null : fallback.pane();
          sessionController = fallback == null ? null : fallback.controller();
        }
        if (sessionTabs.isEmpty()) {
          // 没有会话页签就没有「当前会话」，列表不能残留上一行的选中态。
          sessionsView.select(null);
        }
      }
      if (item.id().startsWith("file:")) {
        workspaceView.select(null);
        openFilePaths.remove(item.id().substring("file:".length()));
        scheduleTreeStateSave();
      }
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
   * 页签右键菜单：关闭当前 / 关闭其它 / 全部关闭 / 新建会话。
   *
   * <p>用 {@link com.fableui.ui.components.FPopover} 而不是 JavaFX {@code ContextMenu}：
   * 原生菜单是系统外观，与主题 token、键盘导航和「同组互斥」都不一致。</p>
   *
   * @param item  被右击的页签
   * @param event 右键事件（提供屏幕坐标与锚点）
   */
  private void showTabContextMenu(FTabItem item, javafx.scene.input.ContextMenuEvent event) {
    tabContextPopover.clear();
    tabContextPopover.addTitle(item.title());
    tabContextPopover.addItem(I18n.get(I18nKeys.UI_COMMON_CLOSE), null,
        () -> tabBar.removeTab(item.id()));
    tabContextPopover.addItem(I18n.get(I18nKeys.UI_TAB_CLOSE_OTHERS), null,
        () -> closeOthers(item.id()));
    tabContextPopover.addItem(I18n.get(I18nKeys.UI_TAB_CLOSE_ALL), null, tabBar::closeAll);
    tabContextPopover.addSeparator();
    tabContextPopover.addItem(I18n.get(I18nKeys.UI_TAB_NEW_SESSION), null, this::newSession);
    javafx.scene.Node anchor = event.getSource() instanceof javafx.scene.Node node
        ? node : tabBar;
    tabContextPopover.showAt(anchor, event.getScreenX(), event.getScreenY());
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
    gitPanel.select(id != null && id.startsWith("file:") ? id.substring(5) : null);
    if (ITEM_SETTINGS.equals(id)) {
      setBarSelection(ITEM_SETTINGS);
    } else if (ITEM_SETTINGS.equals(leftBar.selectedId())) {
      setBarSelection(leftPanel.isCollapsed() ? null : (String) leftPanel.getUserData());
    }
    if (id == null) {
      // 没有页签就没有打开的会话，左栏列表必须保持无选中。
      sessionsView.select(null);
      paneHost.getChildren().setAll(emptyPane());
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
    SessionTab session = sessionTabs.get(id);
    if (session != null) {
      // 多会话页签：激活谁，标题栏 / 状态栏 / 分支切换 / 抽屉就用谁的控制器。
      sessionPane = session.pane();
      sessionController = session.controller();
    }
    // 会话页签激活时选当前会话；其它页签激活但会话页签仍存在时保留列表选中，
    // 只有「没有任何会话页签」才清空，避免列表出现无主的选中行。
    if (session != null) {
      sessionsView.select(openSessionId());
    } else if (sessionTabs.isEmpty()) {
      sessionsView.select(null);
    }
    updateStatus();
  }

  /** 真正新建上下文：新开一个会话页签，已打开的会话页签保持不动。 */
  void newSession() {
    openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        List.of(), SessionState.IDLE, currentAgentName());
  }

  /**
   * 分配会话页签 id：首个沿用 {@code session}，后续为 {@code session:2}、{@code session:3}…
   *
   * @return 未被占用的页签 id
   */
  private String nextSessionTabId() {
    if (!sessionTabs.containsKey(SESSION_TAB)) {
      return SESSION_TAB;
    }
    do {
      sessionTabSeq++;
    } while (sessionTabs.containsKey(SESSION_TAB + ":" + sessionTabSeq));
    return SESSION_TAB + ":" + sessionTabSeq;
  }

  /**
   * 打开一个新会话页签。
   */
  private SessionPane openSessionTab(String title, String emptyTitle,
      List<com.fablecode.ui.conversation.ConversationItem> items, SessionState state, String agentName) {
    return openSessionTab(nextSessionTabId(), title, emptyTitle, items, state, agentName);
  }

  /**
   * 打开（或复用）指定 id 的会话页签。
   *
   * @param id         页签 id
   * @param title      页签标题
   * @param emptyTitle 空态标题
   * @param items      历史条目
   * @param state      会话状态
   * @param agentName  Agent 显示名
   * @return 会话页
   */
  private SessionPane openSessionTab(String id, String title, String emptyTitle,
      List<com.fablecode.ui.conversation.ConversationItem> items, SessionState state, String agentName) {
    SessionTab existing = sessionTabs.get(id);
    SessionPane pane = existing == null ? null : existing.pane();
    if (pane == null) {
      pane = new SessionPane(title);
      pane.setKeyBindings(KeyBindings.load());
      SessionTab tab = wireSessionPane(id, pane);
      // 先登记再选中：选中触发的 activateTab 要能查到这一页对应的控制器。
      sessionTabs.put(id, tab);
      panes.put(id, pane);
      tabBar.addTab(FTabItem.of(id, title,
          FIcon.of(LucideIcon.Glyph.MESSAGE, "fx-tab-icon")), true);
    } else {
      pane.setSessionTitle(title);
      if (tabBar.item(id) != null) {
        tabBar.item(id).title(title);
      }
    }
    pane.setState(state);
    if (items.isEmpty()) {
      // 没有工作区时不画「开始对话」：发送已禁用，正文必须说清下一步是打开文件夹。
      boolean noWorkspace = preview.isBlank() && projectRoot == null;
      pane.showEmpty(noWorkspace
          ? emptyState(I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE),
              I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY))
          : emptyState(emptyTitle, agentName == null || agentName.isBlank()
              ? I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY_NO_AGENT)
              : I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, agentName)));
    } else {
      pane.setItems(items);
    }
    tabBar.select(id);
    return pane;
  }

  /**
   * 给新会话页接上回调、Agent 目录与控制器。
   *
   * <p>每个页签一个 {@link SessionController}（各自懒启动 Agent 子进程），不再像单页签时代
   * 那样在新建时关掉旧控制器——旧页签的回合必须继续跑。</p>
   *
   * @param tabId 页签 id
   * @param pane  新会话页
   * @return 页签登记信息
   */
  private SessionTab wireSessionPane(String tabId, SessionPane pane) {
    pane.setOnErrorAction(kind -> {
      if (kind == com.fablecode.ui.conversation.ErrorActionKind.OPEN_LOGS) {
        openDrawer(DRAWER_LOGS);
      }
    });
    pane.setOnApproval((request, option) -> {
    }, request -> {
    });
    // Composer 的 Manage agents 直接落到设置页 Agents 分区，不再留空菜单项。
    pane.setOnManageAgents(() -> openSettings(SettingsPane.PANE_AGENTS, "normal"));
    pane.setOnStateChanged(this::updateStatus);
    // 状态 / agent 变化时把最新值就地同步到左栏列表行（节流、不重建整表、不磁盘 IO）。
    pane.setOnSessionMetaChanged(() -> queueSessionRowSync(pane));
    // 新建 / 历史回放拿到会话 id 后，列表选中态跟着当前会话走；清空 id 时同步取消选中。
    pane.setOnSessionIdChanged(sessionId -> {
      sessionTabBySession.values().removeIf(tabId::equals);
      if (sessionId != null && !sessionId.isBlank()) {
        sessionTabBySession.put(sessionId, tabId);
      }
      if (pane == sessionPane) {
        sessionsView.select(sessionId == null || sessionId.isBlank() ? null : sessionId);
      }
    });
    SessionController controller = null;
    if (preview.isBlank()) {
      // 真实 Agent 目录、当前 Agent 名、工作目录必须注入，否则三个芯片只剩权限档位，
      // 控制器也会拿不到 Send / Stop / 审批所需的上下文。
      pane.setAgents(configuredAgents);
      pane.setAgentName(currentAgentName());
      controller = attachSessionController(pane);
      // 没有工作区就不创建 ACP 会话：只禁用发送并提示先打开文件夹，输入区保持常规外观。
      pane.setWorkspaceReady(controller != null);
    } else {
      // 预览路径不接生产数据，但新开的页签也要有芯片，否则评审场景里是一片空输入器。
      pane.setAgents(PreviewFixtures.agentPicker());
      pane.setAgentName("OpenCode");
      pane.setModelOptions(PreviewFixtures.modelOptions(), PreviewFixtures.currentModel());
      pane.setThoughtLevels(PreviewFixtures.thoughtLevels(), PreviewFixtures.currentThoughtLevel());
      pane.setContextUsage(PreviewFixtures.contextUsed(), PreviewFixtures.contextSize());
      String[] details = PreviewFixtures.sessionDetails();
      pane.setSessionDetails(details[0], details[1], details[2]);
    }
    return new SessionTab(tabId, pane, controller);
  }

  /**
   * 给会话页挂上生产控制器（工作目录必须已经就绪）。
   *
   * <p>首次启动没有工作区时页签先以「未就绪」状态存在；用户选中目录后由
   * {@link #switchWorkspace(Path)} 补建控制器，否则页签会永久停在 No folder open。</p>
   *
   * @param pane 会话页
   * @return 控制器；没有工作区时返回 {@code null}
   */
  private SessionController attachSessionController(SessionPane pane) {
    if (pane == null || projectRoot == null) {
      return null;
    }
    pane.setSessionCwd(projectRoot.toString());
    pane.setSessionDetails("", projectRoot.toString(), "");
    SessionController controller = new SessionController(pane, projectRoot);
    // 会话 id 拿到后写索引：Started 带提示词（生成标题），每轮收尾刷新时间
    controller.setOnSessionActivity(this::onSessionActivity);
    // 模型 / 档位 / 权限模式的选择直接合并进 sessions.json 的会话记录。
    controller.setSelectionMemory(selectionMemory);
    controller.setOnNotice(this::onSessionNotice);
    // Output 抽屉接真实数据；首个会话负责建抽屉，后续会话共用同一份输出，不清空旧行。
    if (outputScroll == null) {
      bindProductionDrawers();
    }
    controller.setOnStderr(this::onAgentStderr);
    pane.setWorkspaceReady(true);
    return controller;
  }

  /**
   * 最后一个打开的会话页签（关闭当前页时的回退）。
   *
   * @return 页签；没有会话页签时为 null
   */
  private SessionTab lastSessionTab() {
    SessionTab last = null;
    for (SessionTab tab : sessionTabs.values()) {
      last = tab;
    }
    return last;
  }

  /**
   * 当前会话页签对应的真实会话 id；没有会话页签 / 尚未建会话时返回 null。
   *
   * @return 会话 id
   */
  private String openSessionId() {
    if (sessionPane == null || activeSessionTabId() == null) {
      return null;
    }
    String id = sessionPane.sessionId();
    return id == null || id.isBlank() ? null : id;
  }

  /**
   * 当前激活的会话页签 id。
   *
   * @return 页签 id；当前页不是会话页时为 null
   */
  private String activeSessionTabId() {
    for (SessionTab tab : sessionTabs.values()) {
      if (tab.pane() == sessionPane) {
        return tab.id();
      }
    }
    return null;
  }

  /**
   * 会话页对应的控制器（预览场景为 null）。
   *
   * @param pane 会话页
   * @return 控制器
   */
  private SessionController controllerOf(SessionPane pane) {
    for (SessionTab tab : sessionTabs.values()) {
      if (tab.pane() == pane) {
        return tab.controller();
      }
    }
    return null;
  }

  /**
   * 控制器当前是否正盯着指定会话（恢复或发送中）。
   *
   * <p>用于判断「打开列表里的这一行」是否等于对当前页重复发起同一会话的恢复：
   * 只有这种重复才需要拦住，别的会话可以另开页签并行。</p>
   *
   * @param controller 控制器
   * @param sessionId  列表行的会话 id
   * @return true 表示同一会话且正忙
   */
  private static boolean sameSession(SessionController controller, String sessionId) {
    if (controller == null || sessionId == null || sessionId.isBlank()) {
      return false;
    }
    return sessionId.equals(controller.sessionId());
  }

  /**
   * 在系统资源管理器中打开工作区内的文件 / 目录；文件显示其所在目录。
   *
   * @param path 树内相对路径
   */
  private void revealWorkspacePath(String path) {
    Path target = resolveWorkspacePath(path);
    if (target == null) {
      return;
    }
    if (!FileActions.reveal(target)) {
      noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
          I18n.get(I18nKeys.UI_FILE_REVEAL_FAILED));
    }
  }

  /**
   * 把工作区文件加入当前会话的待发送附件，并切到该会话让 chip 可见。
   *
   * @param path 树内相对路径
   */
  private void attachWorkspaceFile(String path) {
    Path target = resolveWorkspacePath(path);
    if (target == null) {
      return;
    }
    if (!Files.isRegularFile(target)) {
      return;
    }
    if (sessionPane == null) {
      noticeCenter.show(FNotice.Level.WARNING, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
          I18n.get(I18nKeys.UI_FILE_NO_CONVERSATION));
      return;
    }
    String tabId = activeSessionTabId();
    if (tabId != null) {
      tabBar.select(tabId);
    }
    sessionPane.attachFiles(List.of(target));
  }

  /** 把树内相对路径解析成工作区绝对路径；无工作区或路径非法时返回 null。 */
  private Path resolveWorkspacePath(String path) {
    if (projectRoot == null || path == null || path.isBlank()) {
      return null;
    }
    try {
      return projectRoot.resolve(path).normalize();
    } catch (RuntimeException invalid) {
      return null;
    }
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
    if (!preview.isBlank()) {
      showFileTab(path, PreviewFixtures.filePreview(path));
      return;
    }
    if (workspace == null || projectRoot == null) {
      return;
    }
    // 磁盘读取不能占 FX；节点创建仍回到应用线程，且只接受仍属于当前工作区根的结果。
    boolean modified = !gitMarks.getOrDefault(path.replace('\\', '/'), "").isBlank();
    Path root = projectRoot;
    fileReadExecutor.execute(() -> {
      Optional<FileContent> content = workspaceService.readFile(root, path, modified);
      if (content.isEmpty()) {
        return;
      }
      WorkbenchModel.FilePreview file = toPreview(content.get());
      Platform.runLater(() -> {
        if (root.equals(projectRoot)) {
          showFileTab(path, file);
        }
      });
    });
  }

  /**
   * 把已读入的文件内容转成预览模型。
   *
   * @param file 文件内容
   * @return 预览
   */
  private static WorkbenchModel.FilePreview toPreview(FileContent file) {
    String text = file.binary() ? I18n.get(I18nKeys.UI_FILE_BINARY) : file.content();
    if (file.truncated()) {
      text = text + "\n\n" + I18n.get(I18nKeys.UI_FILE_TRUNCATED);
    }
    return new WorkbenchModel.FilePreview(file.path(), file.language(), text, file.modified());
  }

  /**
   * 在应用线程创建只读代码页签。
   *
   * @param path 相对路径
   * @param file 预览；{@code null} 时忽略
   */
  private void showFileTab(String path, WorkbenchModel.FilePreview file) {
    if (file == null) {
      return;
    }
    String id = "file:" + path;
    if (tabBar.item(id) != null) {
      tabBar.select(id);
      return;
    }
    FilePane pane = new FilePane();
    pane.setRoot(projectRoot);
    pane.setFile(file);
    panes.put(id, pane);
    String title = path.substring(path.lastIndexOf('/') + 1);
    FTabItem item = FTabItem.of(id, title,
            FIcon.of(LucideIcon.Glyph.FILE_CODE, "fx-tab-icon"))
        .tooltip(path)
        .labelStyleClass(tabGitStyle(gitMarks.get(path)));
    tabBar.addTab(item, true);
    openFilePaths.add(path);
    if (!pendingRestoreActive.isBlank() && pendingRestoreActive.equals(path)) {
      tabBar.select(id);
      pendingRestoreActive = "";
    }
    scheduleTreeStateSave();
  }

  /**
   * Git 状态字母 → 文件页签标题样式类。
   *
   * @param status M / A / D / U
   * @return 样式类；无状态时为空串
   */
  private static String tabGitStyle(String status) {
    if (status == null || status.isBlank()) {
      return "";
    }
    return switch (status.toUpperCase(java.util.Locale.ROOT)) {
      case "M" -> "fx-tab-git-m";
      case "A" -> "fx-tab-git-a";
      case "D" -> "fx-tab-git-d";
      case "U" -> "fx-tab-git-u";
      default -> "";
    };
  }

  /**
   * 记录最新 Git 状态，并把已打开文件页签的标题颜色同步过去。
   *
   * <p>同一路径可能同时出现在暂存与未暂存组：工作区状态优先，其次暂存，最后未跟踪。</p>
   *
   * @param git Git 快照
   */
  private void applyGitMarks(WorkbenchModel.GitSnapshot git) {
    gitMarks.clear();
    if (git != null) {
      for (WorkbenchModel.GitChange change : git.untracked()) {
        gitMarks.put(change.path(), change.status());
      }
      for (WorkbenchModel.GitChange change : git.staged()) {
        gitMarks.put(change.path(), change.status());
      }
      for (WorkbenchModel.GitChange change : git.unstaged()) {
        gitMarks.put(change.path(), change.status());
      }
    }
    for (FTabItem item : tabBar.tabs()) {
      if (item.id().startsWith("file:")) {
        item.labelStyleClass(tabGitStyle(gitMarks.get(item.id().substring("file:".length()))));
      }
    }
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
      // 设置页内部的左栏切分区不改页签，状态栏只能靠这条回调跟随。
      pane.setOnPaneChanged(this::updateStatus);
      if (!previewMode) {
        // 只有生产路径写盘：预览的 24 个场景必须保持纯展示
        pane.setAgentSaver(this::saveAgentConfig);
        pane.setAgentReloader(this::reloadAgentConfig);
        pane.setLogging(SettingsRuntime.current().logging());
        pane.setLoggingSaver(this::saveLoggingSettings);
        pane.setGitSaver(this::saveGitSettings);
        pane.setCommandRunnerSaver(this::saveCommandRunner);
        pane.setFontSaver(this::saveFontSettings);
      }
      // 预览也要显示当前 Git 偏好（默认值），只是不写盘；只在新建时回填，
      // 与 Logging 一致，避免切走页签再回来把未保存草稿冲掉。
      pane.setGit(SettingsRuntime.current().git());
      pane.setCommandRunner(SettingsRuntime.current().commandRunner());
      pane.setFonts(SettingsRuntime.current().ui().fonts());
      settingsPane = pane;
      panes.put(id, pane);
      tabBar.addTab(FTabItem.of(id, I18n.get(I18nKeys.ACTIVITY_SETTINGS),
          FIcon.of(LucideIcon.Glyph.SETTINGS, "fx-tab-icon")), true);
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
    Node icon = FIcon.of(LucideIcon.Glyph.PANEL_LEFT, "fx-empty-icon");
    Label title = new Label(I18n.get(I18nKeys.UI_EMPTY_PANE_TITLE));
    title.getStyleClass().add("fx-empty-title");
    Label body = new Label(I18n.get(I18nKeys.UI_EMPTY_PANE_BODY));
    body.getStyleClass().add("fx-empty-body");
    body.setWrapText(true);
    body.setMaxWidth(420);

    FButton newSession = FButton.of(I18n.get(I18nKeys.UI_EMPTY_PANE_NEW_SESSION))
        .icon(FIcon.of(LucideIcon.Glyph.PLUS, "fx-button-icon-shape"));
    newSession.setOnAction(event -> newSession());
    String openTarget = emptyPaneFile();
    FButton openFile = FButton.of(I18n.get(I18nKeys.UI_EMPTY_PANE_OPEN_FILE,
            fileNameOf(openTarget)))
        .icon(FIcon.of(LucideIcon.Glyph.FILE_CODE, "fx-button-icon-shape"));
    openFile.setOnAction(event -> openFileTab(openTarget));
    openFile.setVisible(!openTarget.isBlank());
    openFile.setManaged(!openTarget.isBlank());

    FFlex actions = FFlex.row().gap(8)
        .justify(FFlex.Justify.CENTER).align(FFlex.Align.CENTER);
    actions.add(newSession, openFile);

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
    Node icon = FIcon.of(LucideIcon.Glyph.MESSAGE, "fx-empty-icon");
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
    leftBar.addItem(PANEL_WORKSPACE, lucide(LucideIcon.Glyph.FOLDER, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_WORKSPACE));
    leftBar.addItem(PANEL_SESSIONS, lucide(LucideIcon.Glyph.MESSAGE, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_SESSIONS));
    leftBar.addBottomItem(ITEM_SETTINGS,
        lucide(LucideIcon.Glyph.SETTINGS, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_SETTINGS));
    leftBar.setOnSelected(id -> {
      if (syncingBar) {
        return;
      }
      if (ITEM_SETTINGS.equals(id)) {
        openSettings(SettingsPane.PANE_APPEARANCE, "normal");
        return;
      }
      toggleLeftPanel(id);
    });

    rightBar.addItem(PANEL_GIT, lucide(LucideIcon.Glyph.GIT, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_GIT));
    rightBar.setOnSelected(id -> {
      // 程序化清空选中时不应再切换面板；用户点击才 toggle。
      if (syncingRightBar || id == null) {
        return;
      }
      rightPanel.setCollapsed(!rightPanel.isCollapsed());
    });
    // 右侧图标是「面板开关」而不是「当前页签」：面板收起时必须同步清空高亮，
    // 否则会出现截图中「没有面板打开但 Git 仍选中」的假状态。
    rightPanel.collapsedProperty().addListener((obs, oldValue, collapsed) -> syncRightBarSelection());
    // 左侧同理：恢复布局时面板可能被直接收起，选中态不能残留。
    leftPanel.collapsedProperty().addListener((obs, oldValue, collapsed) ->
        setBarSelection(collapsed ? null : (String) leftPanel.getUserData()));
    syncRightBarSelection();
  }

  /**
   * 右侧活动栏选中态跟随 Git 面板开合（程序化设置，不触发 toggle）。
   */
  private void syncRightBarSelection() {
    syncingRightBar = true;
    try {
      rightBar.select(rightPanel.isCollapsed() ? null : PANEL_GIT);
    } finally {
      syncingRightBar = false;
    }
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
    workspaceView.setOnOpenInExplorer(this::revealWorkspacePath);
    workspaceView.setOnAttachToConversation(this::attachWorkspaceFile);
    workspaceView.tree().setOnStateChanged(this::onTreeStateChanged);
    // 浅扫描只给顶层；展开目录时由后台线程补扫该目录的直接子项。
    workspaceView.tree().setDirectoryLoader(this::loadDirectoryEntries, workspaceExecutor);
    branchSwitcher.setOnBranchSelected(this::requestBranchSwitch);
    gitPanel.setOnOpen(this::openFileTab);
    // 文件行右键：回滚 / 删除未跟踪文件都是破坏性动作，先确认再执行。
    gitPanel.setOnRollback(this::requestRollback);
    gitPanel.setOnDeleteUntracked(this::requestDeleteUntracked);
    sessionsView.setOnSelect(session -> {
      // 单击只选择，不改变当前会话页签或触发历史回放。
    });
    sessionsView.setOnCopySessionPath(session -> {
      if (session == null || session.id() == null || session.id().isBlank() || !preview.isBlank()) {
        return;
      }
      SessionTranscriptStore store = new SessionTranscriptStore(new ObjectMapper(),
          AppPaths.sessionTranscriptsDirectory());
      Path path = store.snapshotPath(session.id());
      if (path != null) {
        FileActions.copy(path.toString());
      }
    });
    sessionsView.setOnOpen(session -> {
      // 双击本身就是一次校对：行节点里可能缓存着上一次恢复期的 Connecting，
      // 先按当前页签真源落状态；没有页签则立即回落 Ready，不能被旧快照带进新页签。
      if (preview.isBlank()) {
        sessionsView.updateState(session.id(), stateOf(session.id()));
      }
      // 同一会话只保留一个页签：已打开时直接聚焦，不新建、也不打断正在跑的回合。
      String opened = sessionTabBySession.get(session.id());
      if (opened != null && tabBar.item(opened) != null) {
        tabBar.select(opened);
        return;
      }
      // 每个页签各自一个控制器：别的页签在跑不影响这里开新会话。
      // 只拦「当前页正在恢复同一会话」——那种情况下再 restore 一次会被 SessionController 静默忽略，
      // 用户看到的就是点了没反应。
      if (sessionController != null && sessionController.isBusy()
          && sameSession(sessionController, session.id())) {
        String active = activeSessionTabId();
        if (active != null) {
          tabBar.select(active);
        }
        return;
      }
      SessionRecord record = sessionRecords.get(session.id());
      // 历史会话的 cwd 可能不是当前工作区：先切工作区，服务才能用同一 cwd 恢复。
      // 工作区切换不再关闭页签，正在跑的回合与历史展示都保留。
      if (preview.isBlank() && record != null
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
      String recordedAgent = record == null ? session.agent() : record.agent();
      String agentId = agentIdOf(recordedAgent);
      boolean agentUnavailable = record != null
          && recordedAgent != null && !recordedAgent.isBlank() && agentId.isBlank();
      SessionPane pane = openSessionTab(session.title(), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
          List.of(), stateOf(session.id()), agentUnavailable ? "" : recordedAgent);
      SessionController controller = controllerOf(pane);
      if (preview.isBlank() && record != null && controller != null) {
        if (agentUnavailable) {
          // 记录里的 Agent 已被删除 / 禁用：只展示本地快照并要求用户手选，不用默认 Agent 顶替。
          controller.restoreUnavailable(record.id());
        } else {
          controller.restore(record.id(), agentId, recordedAgent);
        }
      }
    });

    leftPanel.setTitle(I18n.get(I18nKeys.WORKSPACE_TITLE));
    leftPanel.setContent(workspaceView);
    leftPanel.setUserData(PANEL_WORKSPACE);

    // 右栏不设标题行：面板由活动栏的 Git 图标唯一标识，重复面板名没有信息量。
    // 头部左侧承载当前分支与同步计数（不再占内容区一行），右侧是工具按钮组。
    rightPanel.setContent(gitPanel);
    Node branchSummary = gitPanel.branchSummary();
    javafx.scene.layout.HBox.setHgrow(branchSummary, javafx.scene.layout.Priority.ALWAYS);
    rightPanel.leading().getChildren().add(branchSummary);
    gitPanel.setOnCommit(message -> performGitOperation("commit", message));
    gitFetchTool = panelTool(LucideIcon.Glyph.ARROW_DOWN, I18n.get(I18nKeys.UI_GIT_FETCH),
        () -> performGitOperation("fetch", ""));
    gitPullTool = panelTool(LucideIcon.Glyph.ARROW_DOWN_TO_LINE, I18n.get(I18nKeys.UI_GIT_PULL),
        () -> performGitOperation("pull", ""));
    gitMergeTool = panelTool(LucideIcon.Glyph.GIT_MERGE, I18n.get(I18nKeys.UI_GIT_MERGE),
        () -> performGitOperation("merge", ""));
    gitCommitTool = panelTool(LucideIcon.Glyph.GIT_COMMIT, I18n.get(I18nKeys.UI_GIT_COMMIT),
        () -> performGitOperation("commit", gitPanel.commitMessage()));
    gitPushTool = panelTool(LucideIcon.Glyph.ARROW_UP_TO_LINE, I18n.get(I18nKeys.UI_GIT_PUSH),
        () -> performGitOperation("push", ""));
    gitRefreshTool = panelTool(LucideIcon.Glyph.REFRESH, I18n.get(I18nKeys.UI_GIT_REFRESH),
        this::refreshWorkspace);
    // 六个工具缩到 24：40 高头部左侧要让给分支名与同步计数，工具仍保留 16px 图标与 tooltip。
    for (FButton tool : new FButton[] {gitFetchTool, gitPullTool, gitMergeTool,
            gitCommitTool, gitPushTool, gitRefreshTool}) {
      tool.boxSize(24);
    }
    rightPanel.tools().getChildren().addAll(gitFetchTool, gitPullTool, gitMergeTool,
        gitCommitTool, gitPushTool, gitRefreshTool);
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
      openWorkspaceButton = null;
      treeFoldButton = null;
      leftPanel.setTitle(I18n.get(I18nKeys.SESSIONS_TITLE));
      leftPanel.setContent(sessionsView.count() == 0 ? SessionsPanelView.emptyState() : sessionsView);
      leftPanel.tools().getChildren().clear();
      leftPanel.tools().getChildren().add(panelTool(LucideIcon.Glyph.PLUS,
          I18n.get(I18nKeys.UI_PANEL_NEW_SESSION), this::newSession));
      return;
    }
    leftPanel.setTitle(I18n.get(I18nKeys.WORKSPACE_TITLE));
    // 打开的空文件夹仍然是已打开工作区：只有「没有根目录且预览也没有 fixture 文件」才显示 No folder open。
    leftPanel.setContent(hasOpenWorkspace()
        ? workspaceView
        : panelEmpty(LucideIcon.Glyph.FOLDER, I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE),
            I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)));
    leftPanel.tools().getChildren().clear();
    // 与标题栏的项目切换区分：这里用外链图标，含义是「到系统文件管理器里打开当前目录」。
    openWorkspaceButton = panelTool(LucideIcon.Glyph.EXTERNAL,
        I18n.get(I18nKeys.UI_PANEL_OPEN_WORKSPACE), this::revealWorkspace);
    leftPanel.tools().getChildren().add(openWorkspaceButton);
    treeFoldButton = panelTool(LucideIcon.Glyph.COLLAPSE_ALL,
        I18n.get(I18nKeys.UI_PANEL_COLLAPSE_ALL), null);
    treeFoldButton.setOnAction(event -> {
      workspaceView.collapseAll();
      syncWorkspaceTools();
    });
    leftPanel.tools().getChildren().add(treeFoldButton);
    leftPanel.tools().getChildren().add(panelTool(LucideIcon.Glyph.REFRESH,
        I18n.get(I18nKeys.UI_PANEL_REFRESH), this::refreshWorkspace));
    syncWorkspaceTools();
  }

  /**
   * 是否已经打开工作区。
   *
   * <p>不能用文件树是否为空判断：空文件夹也会得到空树，但它有真实根目录，仍然是打开状态。
   * 预览场景没有 projectRoot，但会注入 fixture 文件，因此树非空也算打开。扫描失败时不能把
   * 旧树或空树当成有效结果，仍回到空态。</p>
   *
   * @return true 表示工作区已打开
   */
  private boolean hasOpenWorkspace() {
    return hasOpenWorkspace(projectRoot, !workspaceView.tree().roots().isEmpty(),
        workspace == null || workspace.available());
  }

  /**
   * 工作区打开判定（可单测）。
   *
   * @param root          真实工作区根目录；null 表示没有打开目录
   * @param hasTreeRoots  预览 fixture 是否已注入文件
   * @param scanAvailable 最近一次扫描是否成功；尚无快照时传 true
   * @return true 表示工作区已打开
   */
  static boolean hasOpenWorkspace(Path root, boolean hasTreeRoots, boolean scanAvailable) {
    return scanAvailable && ((root != null && Files.isDirectory(root)) || hasTreeRoots);
  }

  /**
   * 面板头工具按钮。
   *
   * @param glyph   图标
   * @param tooltip 提示文字
   * @param action  点击动作（null＝暂不绑定）
   * @return 按钮
   */
  private FButton panelTool(LucideIcon.Glyph glyph, String tooltip, Runnable action) {
    FButton button = FButton.iconOnly(lucide(glyph, "fx-tool-icon"));
    button.tooltip(tooltip);
    if (action != null) {
      button.setOnAction(event -> action.run());
    }
    return button;
  }

  /**
   * 在文件管理器中打开当前工作区目录；没有工作区时静默忽略。
   */
  private void revealWorkspace() {
    if (projectRoot != null && Files.isDirectory(projectRoot)) {
      FileActions.reveal(projectRoot);
    }
  }

  /**
   * 同步工作区面板头按钮：打开目录的可用性，折叠 / 展开全部的图标、提示与可用性。
   */
  private void syncWorkspaceTools() {
    boolean hasRoot = projectRoot != null && Files.isDirectory(projectRoot);
    if (openWorkspaceButton != null) {
      openWorkspaceButton.setDisable(!hasRoot);
    }
    if (treeFoldButton == null) {
      return;
    }
    boolean hasTree = !workspaceView.tree().roots().isEmpty();
    // 只剩「折叠全部」：默认全折叠，一键展开会在大仓库上一次建出上万行。
    treeFoldButton.setGraphic(lucide(LucideIcon.Glyph.COLLAPSE_ALL, "fx-tool-icon"));
    treeFoldButton.tooltip(I18n.get(I18nKeys.UI_PANEL_COLLAPSE_ALL));
    treeFoldButton.setDisable(!hasTree || workspaceView.tree().allCollapsed());
  }

  /**
   * 面板空态（原型 {@code .panel-empty}）。
   */
  private Node panelEmpty(LucideIcon.Glyph glyph, String title, String body) {
    Node icon = lucide(glyph, "fx-panel-empty-icon");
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
   * 抽屉：输出 + 日志两个页签。
   */
  private void initDrawer() {
    drawer.addTab(DRAWER_OUTPUT, I18n.get(I18nKeys.DRAWER_OUTPUT),
        lucide(LucideIcon.Glyph.TERMINAL, "fx-drawer-tab-icon"));
    drawer.addTab(DRAWER_LOGS, I18n.get(I18nKeys.DRAWER_LOGS),
        lucide(LucideIcon.Glyph.SCROLL, "fx-drawer-tab-icon"));

    FButton collapse = FButton.iconOnly(
        lucide(LucideIcon.Glyph.CHEVRON_DOWN, "fx-activity-icon"));
    collapse.tooltip(I18n.get(I18nKeys.UI_DRAWER_COLLAPSE));
    collapse.setOnAction(event -> drawer.setCollapsed(true));
    drawer.tools().getChildren().add(collapse);

    drawerPanes.put(DRAWER_OUTPUT, drawerEmpty(I18n.get(I18nKeys.UI_OUTPUT_EMPTY)));
    drawerPanes.put(DRAWER_LOGS, preview.isBlank()
        ? buildLogsPane(realLogs()) : drawerEmpty(I18n.get(I18nKeys.UI_LOG_EMPTY)));
    drawer.setOnTabSelected(id -> {
      activeDrawer = id;
      drawer.setContent(drawerPanes.get(id));
      syncDrawerUi();
      if (DRAWER_LOGS.equals(id) && logFollowing) {
        scrollToLogsEnd();
      }
    });
    // 抽屉收起后两个页签都不再实时刷新：恢复回放的日志 / stderr 只进缓冲。
    drawer.collapsedProperty().addListener((obs, oldValue, value) -> syncDrawerUi());
    drawer.tabStrip().select(DRAWER_OUTPUT);
    drawer.setContent(drawerPanes.get(DRAWER_OUTPUT));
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
    // 状态栏只承载工作区 / 分支信息：Agent 状态与活动文案由会话头、页签和底部活动行表达。
    statusBar.setDotVisible(false);
    statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_NO_PROJECT));

    // 日志入口只保留抽屉里的 Logs 页签（原型 v2.7 去重），状态栏不再放第二个
    statusCopyPath = statusButton(LucideIcon.Glyph.COPY,
        I18n.get(I18nKeys.UI_FILE_COPY_PATH), this::copyActiveFilePath);
    statusCopyPath.getStyleClass().add("fx-status-copy");
    statusCopyPath.setVisible(false);
    statusCopyPath.setManaged(false);
    statusDrawer = statusButton(LucideIcon.Glyph.CLOCK, I18n.get(I18nKeys.UI_STATUS_DRAWER),
        () -> setDrawerOpen(drawer.isCollapsed()));
    statusGit = statusButton(LucideIcon.Glyph.GIT, I18n.get(I18nKeys.UI_STATUS_GIT),
        () -> rightPanel.setCollapsed(!rightPanel.isCollapsed()));

    drawer.collapsedProperty().addListener((obs, oldValue, collapsed) ->
        setOn(statusDrawer, !collapsed));
    rightPanel.collapsedProperty().addListener((obs, oldValue, collapsed) ->
        setOn(statusGit, !collapsed));
    setOn(statusDrawer, !drawer.isCollapsed());
    setOn(statusGit, !rightPanel.isCollapsed());
    statusBar.addRight(statusCopyPath, statusDrawer, statusGit);
  }

  /**
   * 复制当前文件页签的绝对路径；非文件页签忽略。
   */
  private void copyActiveFilePath() {
    String id = tabBar.selectedId();
    if (id == null || !id.startsWith("file:")) {
      return;
    }
    Node pane = panes.get(id);
    if (pane instanceof FilePane file) {
      FileActions.copy(file.absolutePath());
    }
  }

  /**
   * 状态栏按钮。
   */
  private FButton statusButton(LucideIcon.Glyph glyph, String text, Runnable action) {
    FButton button = FButton.of(text, FButton.Variant.BARE)
        .icon(lucide(glyph, "fx-status-icon"));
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
   * 标题栏内容（仅项目按钮）。
   *
   * <p>会话名称与状态点已删除：标题栏只保留项目切换入口，会话状态由页签、会话头与活动行表达；
   * 中间留空保持 {@code FTitleBar} 可拖动（HB-018）。</p>
   *
   * @return 节点
   */
  public Node titleBarContent() {
    FFlex project = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    project.add(lucide(LucideIcon.Glyph.FOLDER_OPEN, "fx-title-project-icon"),
        projectName,
        lucide(LucideIcon.Glyph.CHEVRON_DOWN, "fx-title-project-chevron"));
    project.getStyleClass().add("fx-title-project");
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

    FFlex box = FFlex.row().gap(12).align(FFlex.Align.CENTER);
    box.add(project, branchSwitcher);
    box.getStyleClass().add("fx-title-content");
    return box;
  }

  /**
   * 状态栏文案：后台任务优先，空闲时回退到当前上下文。
   */
  private void updateStatus() {
    if (statusCopyPath == null) {
      return;
    }
    // 后台任务优先：取最高优先级任务，多个任务时在文案后追加计数。
    BackgroundTasks.Task top = backgroundTasks.top();
    String connectKey = sessionConnectTaskKey();
    String taskKey = top == null ? null : top.labelKey();
    int taskPriority = top == null ? Integer.MAX_VALUE : top.priority();
    if (connectKey != null && BackgroundTasks.PRIORITY_SESSION_CONNECT < taskPriority) {
      taskKey = connectKey;
    }
    int taskCount = backgroundTasks.count() + (connectKey == null ? 0 : 1);
    if (taskKey != null) {
      String label = I18n.get(taskKey);
      if (taskCount > 1) {
        label = label + " \u00b7 " + taskCount;
      }
      statusBar.setStatus(FStatusBar.Status.READY, label);
      statusCopyPath.setVisible(false);
      statusCopyPath.setManaged(false);
      return;
    }

    String id = tabBar.selectedId();
    boolean fileTab = id != null && id.startsWith("file:");
    statusCopyPath.setVisible(fileTab);
    statusCopyPath.setManaged(fileTab);
    if (id == null) {
      statusBar.setStatus(FStatusBar.Status.READY,
          I18n.get(projectRoot == null ? I18nKeys.STATUS_NO_PROJECT : I18nKeys.STATUS_READY));
      return;
    }
    if (id.startsWith("file:")) {
      // 文件页签没有顶部头部：仓库内路径与修改标记回到状态栏，Copy path 是右侧无障碍按钮。
      FilePane pane = panes.get(id) instanceof FilePane file ? file : null;
      WorkbenchModel.FilePreview file = pane == null ? null : pane.preview();
      if (file == null) {
        statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_READY));
        return;
      }
      // Modified 取实时 Git 状态，与页签标题颜色同源；预览自带的 modified 是打开那一刻的快照，
      // 之后磁盘 / Agent 的改动不会回写，继续用它会让状态栏长期停在旧结论。
      String path = file.path().replace('\\', '/');
      boolean modified = !gitMarks.getOrDefault(path, "").isBlank();
      statusBar.setStatus(FStatusBar.Status.READY,
          detail(file.path(), modified ? I18n.get(I18nKeys.UI_FILE_MODIFIED) : ""));
      return;
    }
    if ("settings".equals(id)) {
      statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.UI_STATUS_SETTINGS,
          settingsPane == null ? I18n.get(I18nKeys.UI_SETTINGS_NAV_AGENTS) : settingsPane.paneLabel()));
      return;
    }
    SessionTab session = sessionTabs.get(id);
    if (session == null) {
      // 页签已选中但登记信息还没就位（或类型未知）：不能保留上一个页签的文案。
      statusBar.setStatus(FStatusBar.Status.READY,
          I18n.get(projectRoot == null ? I18nKeys.STATUS_NO_PROJECT : I18nKeys.STATUS_READY));
      return;
    }
    SessionPane pane = session.pane();
    if (projectRoot == null) {
      // 便携版首次启动：没有工作区，状态栏不编造 Ready / 分支信息。
      statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_NO_PROJECT));
      return;
    }
    // 分支名不再进状态栏（标题栏已有）；空闲会话只保留空消息提示。
    statusBar.setStatus(FStatusBar.Status.READY,
        pane.isEmpty() ? I18n.get(I18nKeys.UI_STATUS_NO_MESSAGES) : I18n.get(I18nKeys.STATUS_READY));
  }

  /**
   * 会话恢复 / Agent 启动进行中时的任务文案 key。
   *
   * <p>恢复走 {@code CONNECTING + isRestoring}；新建 / 换 Agent 走输入器加载态。</p>
   *
   * @return i18n key；没有进行中的会话连接时为 {@code null}
   */
  private String sessionConnectTaskKey() {
    boolean restoring = false;
    boolean starting = false;
    for (SessionTab tab : sessionTabs.values()) {
      SessionPane pane = tab.pane();
      if (pane == null) {
        continue;
      }
      if (pane.state() == WorkbenchModel.SessionState.CONNECTING && pane.isRestoring()) {
        restoring = true;
      } else if (pane.isComposerLoading()) {
        starting = true;
      }
    }
    if (restoring) {
      return I18nKeys.UI_STATUS_TASK_RESTORING;
    }
    if (starting) {
      return I18nKeys.UI_STATUS_TASK_STARTING_AGENT;
    }
    return null;
  }

  /**
   * 状态栏「主状态 · 细节」；细节为空时只留主状态。
   */
  private static String detail(String base, String extra) {
    return extra == null || extra.isBlank() ? base : base + " \u00b7 " + extra;
  }

  /**
   * 接线托盘交互：点击图标 / 系统气泡回窗，右键菜单退出。
   *
   * <p>只在生产入口调用；预览 / 离屏截图不创建常驻托盘。</p>
   *
   * @param activate 回窗回调（FX 线程执行）
   * @param exit     退出回调（FX 线程执行）
   */
  public void setWindowActions(Runnable activate, Runnable exit) {
    desktopNotifier.setOnActivate(activate);
    desktopNotifier.setOnExit(exit);
    desktopNotifier.start();
  }

  /**
   * 后台任务注册表（包内可见，供状态栏测试注入模拟任务）。
   *
   * @return 注册表
   */
  BackgroundTasks backgroundTasks() {
    return backgroundTasks;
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
    treeStateSaveDelay.stop();
    flushTreeState();
    workspaceRefreshGate.close();
    sessionRowSyncDelay.stop();
    pendingSessionRowSync.clear();
    // 多会话页签：每个页签一个控制器，退出时全部释放，不能只关当前页。
    for (SessionTab tab : List.copyOf(sessionTabs.values())) {
      if (tab.controller() != null) {
        tab.controller().close();
      }
      tab.pane().dispose();
    }
    sessionTabs.clear();
    sessionTabBySession.clear();
    sessionController = null;
    sessionPane = null;
    noticeCenter.dispose();
    desktopNotifier.dispose();
    if (branchDialog != null) { branchDialog.hide(); }
    workspaceExecutor.shutdownNow();
    fileReadExecutor.shutdownNow();
    persistenceExecutor.shutdownNow();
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
   * 启动工作区：`-Dfablecode.project` 优先，其次 workspace.json 里上次打开的目录，最后进程目录。
   *
   * @return 绝对路径
   */
  private Path resolveStartupWorkspace() {
    if (!System.getProperty(AppPaths.PROJECT_PROPERTY, "").isBlank()) {
      return AppPaths.projectRoot();
    }
    // 逐条检查最近工作区：第一条可能已被删除（临时目录、拔掉的移动硬盘），
    // 跳过失效项继续找，而不是直接回退到进程目录。
    if (treeStateStore != null) {
      for (String saved : treeStateStore.rememberedWorkspaces()) {
        try {
          Path path = Path.of(saved).toAbsolutePath().normalize();
          if (Files.isDirectory(path)) {
            return path;
          }
        } catch (RuntimeException e) {
          // 非法路径按未保存处理
        }
      }
    }
    // 便携版首次启动没有保存过工作区：保持空工作区，让用户显式选择。
    // 进程目录是安装目录（含 runtime），把它当工作区会显示一堆运行时文件。
    if (AppPaths.isPackaged()) {
      return null;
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
   * 切换工作区：更新标题 / 文件树 / Git，并把会话页签整体迁到新 cwd。
   *
   * <p>页签与控制器都保留：正在跑的回合按旧目录跑完，历史展示不被清空；
   * 只把服务后续使用的 cwd 换成新目录。工作区下没有任何会话页签时才补开一个空会话。</p>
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
    // 切走前先把旧工作区的树状态写盘；新工作区首次回填时再按它自己的记忆恢复。
    flushTreeState();
    pendingRestoreFiles = List.of();
    pendingRestoreActive = "";
    openFilePaths.clear();
    projectRoot = next;
    workspaceRefreshGate.switchRoot(next);
    workspace = null;
    workspaceView.setFiles(List.of());
    syncWorkspaceTools();
    // 之前可能是「No folder open」空态：切换后立刻挂回文件树（扫描期间显示 Loading），
    // 不让旧空态一直留到后台扫描结束。
    if (PANEL_WORKSPACE.equals(leftPanel.getUserData())) {
      leftPanel.setContent(workspaceView);
    }
    Path name = next.getFileName();
    projectName.setText(name == null ? next.toString() : name.toString());
    // 工作区变了：后续会话都要用新 cwd，但这里的页签不关——
    // 关页签会走页签关闭回调进而 close() 控制器，把正在跑的回合直接杀掉。
    for (Map.Entry<String, SessionTab> entry : sessionTabs.entrySet()) {
      SessionTab session = entry.getValue();
      if (session.controller() != null) {
        session.controller().rebind(next);
      } else if (session.pane() != null) {
        // 首次启动时没有工作区，页签只有界面、没有控制器；选中目录后必须补建，
        // 否则发送永久禁用、正文也一直停在 No folder open。
        SessionController controller = attachSessionController(session.pane());
        if (controller != null) {
          sessionTabs.put(entry.getKey(),
              new SessionTab(entry.getKey(), session.pane(), controller));
          if (session.pane() == sessionPane) {
            sessionController = controller;
          }
          if (session.pane().isEmpty()) {
            session.pane().showEmpty(emptyState(I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
                currentAgentName().isBlank()
                    ? I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY_NO_AGENT)
                    : I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, currentAgentName())));
          }
        }
      }
    }
    // 新目录记为「上次打开的工作区」；保留它自己已有的展开 / 页签状态，不用空状态覆盖。
    if (treeStateStore != null) {
      treeStateStore.remember(next.toString());
    }
    if (sessionTabs.isEmpty()) {
      openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
          List.of(), SessionState.IDLE, currentAgentName());
    }
    refreshWorkspace();
    updateStatus();

    List<String> recent = new ArrayList<>();
    recent.add(next.toString());
    if (previous != null) {
      recent.add(previous.toString());
    }
    recent.addAll(SettingsRuntime.current().ui().recentWorkspaces());
    SettingsRuntime.remember(SettingsRuntime.current()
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
      // 只有仍存在且启用的 Agent 才算「可用」：历史记录里的 Agent 被删除或禁用后
      // 不能再静默拿默认 Agent 顶替，恢复时要显式要求用户手选。
      if (agent.enabled() && agent.name().equalsIgnoreCase(displayName)) {
        return agent.id();
      }
    }
    return "";
  }

  /**
   * 会话列表行 / 历史恢复时展示的 Agent 文案。
   *
   * <p>记录里的 Agent 已被删除或禁用时返回统一的 {@code Agent unavailable}，
   * 不再把已不存在的名字留在列表里造成歧义。</p>
   *
   * @param recordedName 会话记录里的 Agent 显示名
   * @return 展示文案；记录本身为空时返回空串
   */
  private String sessionAgentLabel(String recordedName) {
    if (recordedName == null || recordedName.isBlank()) {
      return "";
    }
    return agentIdOf(recordedName).isBlank()
        ? I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE)
        : recordedName;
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
            running ? "fx-branch-danger-icon" : "fx-branch-warning-icon"));

    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(lucide(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        branchCompareLabel(current, false),
        lucide(LucideIcon.Glyph.CHEVRON_RIGHT, "fx-branch-compare-arrow"),
        lucide(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        branchCompareLabel(target, true));
    compare.getStyleClass().add("fx-branch-compare");
    VBox.setMargin(compare, new javafx.geometry.Insets(2, 0, 0, 0));
    dialog.addContent(compare);
    if (dirty) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_NOTE, changes));
      note.getStyleClass().add("fx-branch-note");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(lucide(LucideIcon.Glyph.ALERT, "fx-branch-warning-icon"));
      dialog.addContent(note);
    }
    if (running) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(lucide(LucideIcon.Glyph.ALERT_CIRCLE, "fx-branch-danger-icon"));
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
    FFlex.setGrow(label, 1);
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
      branchSwitcher.showError(I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      return;
    }
    branchSwitching = true;
    branchSwitcher.showError("");
    setDisable(true);
    backgroundTasks.begin(TASK_BRANCH_SWITCH, BackgroundTasks.PRIORITY_BRANCH_SWITCH,
        I18nKeys.UI_STATUS_TASK_SWITCHING_BRANCH);
    workspaceExecutor.execute(() -> {
      var result = workspaceService.switchBranch(root, target, current, dirtyConfirmed);
      Platform.runLater(() -> {
        branchSwitching = false;
        setDisable(false);
        backgroundTasks.end(TASK_BRANCH_SWITCH);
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
          branchSwitcher.showError(summary + (detail.isBlank() ? "" : "\n"
              + detail.substring(0, Math.min(500, detail.length()))));
        }
        // 外部 Git 也可能改变状态；成功与失败都重新读取，避免界面保留旧快照。
        refreshWorkspace();
      });
    });
  }

  /**
   * 后台执行手动 Git 操作（fetch / pull / merge / commit / push），完成后重扫工作区。
   *
   * <p>执行期间只挡重复触发，不禁用整个工作台、不加遮罩；失败在 Git 面板内就地显示，
   * 不弹窗、不铺 dim。commit 的提交信息来自面板内联输入框。</p>
   *
   * @param operation fetch / pull / merge / commit / push
   * @param message   commit 信息；其它操作传空串
   */
  private void performGitOperation(String operation, String message) {
    Path root = projectRoot;
    if (gitSyncRunning) {
      gitPanel.showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (!preview.isBlank() || root == null || !Files.isDirectory(root)) {
      gitPanel.showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    String text = message == null ? "" : message.strip();
    if ("commit".equals(operation) && text.isBlank()) {
      // 提交区可能被收起：先展开输入框，再就地提示。
      gitPanel.revealCommitArea();
      gitPanel.showSyncError(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_MESSAGE));
      return;
    }
    gitSyncRunning = true;
    gitPanel.setBusy(true);
    // Git 操作进行中禁用全部工具按钮：同一仓库并发跑多个写操作会互相踩踏，
    // 让用户看到按钮不可用，而不是点了才得到一句 busy 提示。
    setGitToolsDisabled(true);
    gitPanel.showSyncError("");
    backgroundTasks.begin(TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE, gitTaskKey(operation));
    workspaceExecutor.execute(() -> {
      var result = switch (operation) {
        case "fetch" -> workspaceService.fetch(root);
        case "pull" -> workspaceService.pull(root);
        case "commit" -> workspaceService.commit(root, text);
        case "push" -> workspaceService.push(root);
        default -> workspaceService.merge(root);
      };
      Platform.runLater(() -> {
        gitSyncRunning = false;
        gitPanel.setBusy(false);
        setGitToolsDisabled(false);
        if (result.ok()) {
          if ("commit".equals(operation)) {
            gitPanel.clearCommitMessage();
          }
          AppLog.info(LogChannel.GIT, "git_sync_done op={0} output={1}", operation,
              com.fablecode.logging.LogRedactor.redact(result.message()));
          noticeCenter.show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              gitSuccessText(operation));
        } else {
          String detail = com.fablecode.logging.LogRedactor.redact(result.message());
          String reason = detail.isBlank() ? "git"
              : detail.substring(0, Math.min(300, detail.length()));
          String summary = I18n.get(I18nKeys.UI_GIT_SYNC_FAILED,
              gitOperationLabel(operation), reason);
          gitPanel.showSyncError(summary);
          noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), summary);
        }
        backgroundTasks.end(TASK_GIT_WRITE);
        refreshWorkspace();
      });
    });
  }

  /**
   * Git 操作对应的状态栏任务文案 key。
   *
   * @param operation fetch / pull / merge / commit / push
   * @return i18n key
   */
  private static String gitTaskKey(String operation) {
    return switch (operation) {
      case "fetch" -> I18nKeys.UI_STATUS_TASK_FETCHING;
      case "pull" -> I18nKeys.UI_STATUS_TASK_PULLING;
      case "commit" -> I18nKeys.UI_STATUS_TASK_COMMITTING;
      case "push" -> I18nKeys.UI_STATUS_TASK_PUSHING;
      default -> I18nKeys.UI_STATUS_TASK_MERGING;
    };
  }

  /**
   * Git 工具按钮的可用性：任一 Git 操作执行期间全部禁用。
   *
   * <p>只禁用右栏 Git 工具按钮本身（面板内的 Commit 按钮由 {@code GitPanelView.setBusy}
   * 单独管），工作台其余部分保持可用——不禁用整个工作台、不加遮罩。</p>
   *
   * @param disabled true 表示禁用全部 Git 工具按钮
   */
  private void setGitToolsDisabled(boolean disabled) {
    for (FButton tool : List.of(gitFetchTool, gitPullTool, gitMergeTool, gitCommitTool,
        gitPushTool, gitRefreshTool)) {
      if (tool != null) {
        tool.setDisable(disabled);
      }
    }
  }

  /**
   * 右键回滚选中文件：先分类，再确认，最后在后台执行。
   *
   * <p>
   * 已暂存的新增文件（HEAD 里没有）取消暂存后会变成未跟踪文件，只有删掉才算真正回到 HEAD，
   * 因此单独归入删除列表；其余已跟踪文件走 {@code git restore}。
   * </p>
   *
   * @param paths 选中的已跟踪文件（相对仓库根）
   */
  private void requestRollback(List<String> paths) {
    Path root = projectRoot;
    if (!preview.isBlank() || root == null || paths == null || paths.isEmpty()) {
      return;
    }
    if (gitSyncRunning) {
      // 与工具栏同一套并发约束：同一仓库不能同时跑两个写操作。
      gitPanel.showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    GitSnapshot snapshot = gitPanel.snapshot();
    List<String> restore = new ArrayList<>();
    List<String> added = new ArrayList<>();
    for (String path : paths) {
      if (isStagedAddition(snapshot, path)) {
        added.add(path);
      } else {
        restore.add(path);
      }
    }
    if (restore.isEmpty() && added.isEmpty()) {
      return;
    }
    int total = restore.size() + added.size();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_ROLLBACK_TITLE),
            I18n.get(I18nKeys.UI_GIT_ROLLBACK_BODY, total))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(lucide(LucideIcon.Glyph.UNDO, "fx-branch-danger-icon"));
    dialog.addContent(dangerFileList(paths));
    if (!added.isEmpty()) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_ROLLBACK_DELETE_NOTE, added.size()));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(lucide(LucideIcon.Glyph.ALERT_CIRCLE, "fx-branch-danger-icon"));
      dialog.addContent(note);
    }
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_ROLLBACK_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      runDiscard(root, restore, added);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(overlay);
  }

  /**
   * 右键删除未跟踪文件：确认后删除（不可撤销）。
   *
   * @param paths 选中的未跟踪文件（相对仓库根）
   */
  private void requestDeleteUntracked(List<String> paths) {
    Path root = projectRoot;
    if (!preview.isBlank() || root == null || paths == null || paths.isEmpty()) {
      return;
    }
    if (gitSyncRunning) {
      gitPanel.showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_DELETE_TITLE),
            I18n.get(I18nKeys.UI_GIT_DELETE_BODY, paths.size()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(lucide(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    dialog.addContent(dangerFileList(paths));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_DELETE_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      runDiscard(root, List.of(), paths);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(overlay);
  }

  /**
   * 该路径是否为「已暂存的新增文件」（HEAD 里没有，回滚等于删除）。
   *
   * @param snapshot 当前快照
   * @param path     相对路径
   * @return true 表示需要连带删除
   */
  private static boolean isStagedAddition(GitSnapshot snapshot, String path) {
    return snapshot != null && snapshot.staged().stream()
        .anyMatch(change -> change.path().equals(path) && "A".equals(change.status()));
  }

  /**
   * 确认弹窗里的待处理文件清单（最多显示 10 行，其余折成一行计数）。
   *
   * @param paths 文件路径
   * @return 节点
   */
  private Node dangerFileList(List<String> paths) {
    VBox list = new VBox(2);
    list.getStyleClass().add("fx-branch-note");
    int shown = Math.min(paths.size(), 10);
    for (int i = 0; i < shown; i++) {
      Label row = new Label(paths.get(i));
      row.getStyleClass().add("fx-branch-compare-from");
      row.setWrapText(true);
      list.getChildren().add(row);
    }
    if (paths.size() > shown) {
      Label more = new Label("+" + (paths.size() - shown));
      more.getStyleClass().add("fx-branch-compare-to");
      list.getChildren().add(more);
    }
    return list;
  }

  /**
   * 后台执行回滚 / 删除：期间禁用 Git 工具按钮，完成后重扫工作区。
   *
   * @param root    仓库根目录
   * @param restore 退回 HEAD 的已跟踪文件
   * @param delete  删除的已暂存新增 / 未跟踪文件
   */
  private void runDiscard(Path root, List<String> restore, List<String> delete) {
    setGitToolsDisabled(true);
    gitPanel.setBusy(true);
    gitPanel.showSyncError("");
    backgroundTasks.begin(TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_ROLLING_BACK);
    int total = restore.size() + delete.size();
    workspaceExecutor.execute(() -> {
      var result = workspaceService.rollback(root, restore, delete);
      Platform.runLater(() -> {
        gitPanel.setBusy(false);
        setGitToolsDisabled(false);
        if (result.ok()) {
          noticeCenter.show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_ROLLBACK_OK, total));
        } else {
          String detail = com.fablecode.logging.LogRedactor.redact(result.message());
          String reason = detail.isBlank() ? "git"
              : detail.substring(0, Math.min(300, detail.length()));
          String summary = I18n.get(I18nKeys.UI_GIT_ROLLBACK_FAILED, reason);
          gitPanel.showSyncError(summary);
          noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), summary);
        }
        backgroundTasks.end(TASK_GIT_WRITE);
        refreshWorkspace();
      });
    });
  }

  /** Git 操作的展示名（用于就地错误文案）。 */
  private static String gitOperationLabel(String operation) {
    return I18n.get(switch (operation) {
      case "fetch" -> I18nKeys.UI_GIT_FETCH;
      case "pull" -> I18nKeys.UI_GIT_PULL;
      case "commit" -> I18nKeys.UI_GIT_COMMIT;
      case "push" -> I18nKeys.UI_GIT_PUSH;
      default -> I18nKeys.UI_GIT_MERGE;
    });
  }

  /** Git 操作成功文案（通知正文）。 */
  private static String gitSuccessText(String operation) {
    return I18n.get(switch (operation) {
      case "fetch" -> I18nKeys.UI_GIT_FETCH_OK;
      case "pull" -> I18nKeys.UI_GIT_PULL_OK;
      case "commit" -> I18nKeys.UI_GIT_COMMIT_OK;
      case "push" -> I18nKeys.UI_GIT_PUSH_OK;
      default -> I18nKeys.UI_GIT_MERGE_OK;
    });
  }

  /**
   * 重建项目浮层：Open folder + 最近工作区（当前项勾选）。
   */
  private void rebuildProjectMenu() {
    projectPopover.clear();
    projectPopover.addItem(I18n.get(I18nKeys.UI_TITLEBAR_OPEN_FOLDER),
        lucide(LucideIcon.Glyph.FOLDER_OPEN, "fx-popover-icon"), this::chooseWorkspace);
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
              lucide(LucideIcon.Glyph.FOLDER, "fx-popover-icon"), () -> switchWorkspace(dir))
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

    // 预览场景始终模拟「已打开示例项目」，项目名与原型 .btn-project 保持一致。
    projectName.setText(PREVIEW_PROJECT_NAME);
    // 预览不接系统托盘：离屏截图 / 演示场景不应在操作系统里留下气泡。
    noticeCenter.setDesktopSink(null);
    SceneSpec spec = SceneSpec.of(preview);
    applyGitMarks(spec.git());
    showLeftPanel(spec.left());
    if (spec.leftEmptyWorkspace()) {
      leftPanel.setContent(panelEmpty(LucideIcon.Glyph.FOLDER,
          I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE), I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)));
    } else if (PANEL_WORKSPACE.equals(spec.left())) {
      workspaceView.setFiles(PreviewFixtures.workspaceFiles());
      workspaceView.setFolders(PreviewFixtures.workspaceFolders());
      workspaceView.expandAll();
      branchSwitcher.setBranches(PreviewFixtures.branches());
      branchSwitcher.setSnapshot(spec.git());
      branchSwitcher.showError(spec.branchError());
      leftPanel.setContent(workspaceView);
      syncWorkspaceTools();
    }
    if (spec.leftEmptySessions()) {
      leftPanel.setContent(SessionsPanelView.emptyState());
    } else {
      sessionsView.setSessions(PreviewFixtures.sessions());
    }

    openSessionTab(spec.sessionTitle(), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        spec.items(), spec.state(), "OpenCode");
    // 预览 running 场景固定展示运行中的命令工具，与原型 `Running...` 对齐。
    if (spec.state() == SessionState.RUNNING) {
      sessionPane.setAgentActivity(WorkbenchModel.AgentActivity.RUNNING_TOOL,
          I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND));
    }
    // 思考态预览：底部活动行显示 Thinking...，与工具汇总行的思考文本区分。
    if ("activity-thinking".equals(preview)) {
      sessionPane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING, "");
    }
    // 等待首个响应 / 正在输出回答：验证底部按流式阶段细分，不再整轮停在 Thinking。
    if ("activity-waiting".equals(preview)) {
      sessionPane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING,
          I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING));
    }
    if ("activity-responding".equals(preview)) {
      sessionPane.setAgentActivity(WorkbenchModel.AgentActivity.WORKING,
          I18n.get(I18nKeys.UI_AGENT_STATUS_RESPONDING));
    }
    sessionPane.setSessionModes(PreviewFixtures.sessionModes(), spec.mode());
    sessionPane.setOnModeSelected(mode ->
        sessionPane.setSessionModes(PreviewFixtures.sessionModes(), mode));
    sessionPane.setOnThoughtLevelSelected(value ->
        sessionPane.setThoughtLevels(PreviewFixtures.thoughtLevels(), value));
    sessionPane.setAgents(PreviewFixtures.agentPicker());
    sessionPane.setAgentName("OpenCode");
    sessionPane.setModelOptions(PreviewFixtures.modelOptions(), PreviewFixtures.currentModel());
    sessionPane.setThoughtLevels(PreviewFixtures.thoughtLevels(), PreviewFixtures.currentThoughtLevel());
    sessionPane.setContextUsage(PreviewFixtures.contextUsed(), PreviewFixtures.contextSize());
    String[] details = PreviewFixtures.sessionDetails();
    sessionPane.setSessionDetails(details[0], details[1], details[2]);
    // 加载态单独一个预览场景：验证各组件被一行流光文字替代。
    if ("composer-loading".equals(preview)) {
      sessionPane.setComposerLoading(true);
    }
    // 长模型列表：验证浮层高度上限、内部滚动与选中项自动定位。
    // 浮层需要在根节点完成布局后展开，所以延后一帧（截图场景配 -Dfablecode.shot.wait）。
    if ("model-long-list".equals(preview)) {
      List<String> models = PreviewFixtures.longModelOptions();
      sessionPane.setModelOptions(models, models.get(models.size() - 1));
      javafx.application.Platform.runLater(() -> {
        javafx.scene.Node chip = sessionPane.lookup(".fx-model-chip");
        if (chip instanceof javafx.scene.control.Button button) {
          button.fire();
        }
      });
    }
    // 短菜单：验证只有两条模式 + 说明时不会出现多余滚动条。
    if ("mode-picker".equals(preview)) {
      javafx.application.Platform.runLater(() -> {
        javafx.scene.Node chip = sessionPane.lookup(".fx-mode-chip");
        if (chip instanceof javafx.scene.control.Button button) {
          button.fire();
        }
      });
    }
    // 思考强度浮层：验证档位顺序、选中勾与底部说明。
    if ("effort-picker".equals(preview)) {
      javafx.application.Platform.runLater(() -> {
        javafx.scene.Node chip = sessionPane.lookup(".fx-effort-chip");
        if (chip instanceof javafx.scene.control.Button button) {
          button.fire();
        }
      });
    }
    // 输入器图片条：验证 96×64 缩略图与 14px 删除角标。
    if ("composer-images".equals(preview)) {
      sessionPane.previewPendingImages(java.util.List.of(
          PreviewFixtures.previewImage(), PreviewFixtures.previewImage()));
    }
    // 输入器文件条：验证 26 高 chip、文件名省略与删除角标。
    if ("composer-files".equals(preview)) {
      sessionPane.previewPendingFiles(PreviewFixtures.previewFiles());
    }
    // 聊天队列：运行中输入框上方显示队列条，暂停态出现 Send queue。
    if ("composer-queue".equals(preview)) {
      sessionPane.setState(SessionState.RUNNING);
      sessionPane.input().setText(I18n.get(I18nKeys.UI_PREVIEW_COMPOSER_QUEUE_TEXT));
      sessionPane.previewQueuedPrompts(java.util.List.of(
          new SessionPane.QueuedPrompt(1, "Add the README notes for the queue behavior", 0, 0),
          new SessionPane.QueuedPrompt(2, "Run mvn -pl app -am test after the fix", 1, 2),
          new SessionPane.QueuedPrompt(3, "Then update docs/UI_DESIGN.md §6.3", 0, 1)),
          true);
    }
    // 拖拽覆盖层：验证主色底、虚线框与提示文案。
    if ("composer-drop".equals(preview)) {
      sessionPane.previewDropOverlay(true);
    }
    // 通知：验证右下角堆叠、语义标记与关闭按钮；预览里不自动消失。
    if ("notices".equals(preview)) {
      javafx.application.Platform.runLater(() -> {
        noticeCenter.show(FNotice.Level.SUCCESS,
            I18n.get(I18nKeys.UI_NOTICE_TURN_COMPLETED_TITLE),
            I18n.get(I18nKeys.UI_NOTICE_TURN_COMPLETED_BODY,
                I18n.get(I18nKeys.CONVERSATION_AGENT)), javafx.util.Duration.ZERO);
        noticeCenter.show(FNotice.Level.WARNING,
            I18n.get(I18nKeys.UI_NOTICE_WAITING_APPROVAL_TITLE),
            I18n.get(I18nKeys.UI_NOTICE_WAITING_APPROVAL_BODY, "write_file"),
            javafx.util.Duration.ZERO);
        // 失败正文是 Agent 原文，可能很长：验证正文三行截断与 tooltip。
        noticeCenter.show(FNotice.Level.ERROR,
            I18n.get(I18nKeys.UI_NOTICE_FAILED_TITLE),
            "Unexpected end of JSON input while loading session 9f3c2a: the agent "
                + "process exited before completing the response (code 1).",
            javafx.util.Duration.ZERO);
      });
    }
    // 图片预览：验证适应窗口、缩放工具条与拖拽平移的静态外观。
    if ("image-preview".equals(preview)) {
      javafx.application.Platform.runLater(() -> FImageThumb.showPreview(
          PreviewFixtures.previewImage(),
          sessionPane.getScene() == null ? null : sessionPane.getScene().getWindow()));
    }
    // 预览 fixture 的详情 id 与列表 id 是两套数据；显式选中第一行，模拟「当前会话已打开」。
    sessionsView.select(PreviewFixtures.sessions().get(0).id());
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

    updateStatus();
  }

  /**
   * 生产入口：接真实数据源，不加载任何 fixture。
   *
   * <p>Agent 来自 {@code <appRoot>/acp/acp.json}（缺失或非法时为空），工作区与 Git 来自
   * {@link AppPaths#projectRoot()}，模型列表等 ACP {@code session/new} 的 configOptions 回填，
   * 日志来自内存环形缓冲。目录扫描与 git 命令走后台线程，结果回到 JavaFX 线程后一次性回填
   * （DESIGN.md §12）。</p>
   */
  private void initProduction() {
    // 先建状态存储：启动工作区要从 workspace.json 的第一个条目读取。
    treeStateStore = new WorkspaceTreeStateStore(new ObjectMapper(),
        AppPaths.workspaceStateFile());
    treeStateSaveDelay.setOnFinished(event -> saveTreeState());
    projectRoot = resolveStartupWorkspace();
    if (projectRoot != null && Files.isDirectory(projectRoot)) {
      Path name = projectRoot.getFileName();
      projectName.setText(name == null ? projectRoot.toString() : name.toString());
    } else {
      // 便携版首次启动允许没有工作区：标题栏必须说清「还没有项目」，不能继续显示 fablecode。
      projectName.setText(I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE));
    }
    loadAgentCatalog();
    sessionIndex = new SessionIndex(new ObjectMapper(), AppPaths.sessionIndexFile());

    // 启动不自动开空会话页签（2026-11-27）：空页签会常驻一个 Agent 子进程，而用户往往
    // 只是想直接打开某个历史会话。中央区走「No open tabs」空态（`emptyPane`，带 New session
    // 主行动）；点空态 / 左栏 + / 从列表双击打开时才创建会话页签并建连接。
    activateTab(null);
    showLeftPanel(PANEL_WORKSPACE);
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
   * 这里只负责「读文件 + 异常兜底 + 记住 mtime」（保存时用它做冲突检测）。</p>
   */
  private void loadAgentCatalog() {
    AcpConfig config;
    try {
      config = acpConfigRepository().loadFromAppRoot(AppPaths.appRoot());
    } catch (RuntimeException e) {
      // 读取异常时不能让界面起不来：列表为空，空态走 no-agent 文案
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
    String fallbackAgentId = fallbackAgentId();
    String fallbackName = currentAgentName();
    for (Node node : panes.values()) {
      if (node instanceof SessionPane pane) {
        pane.setAgents(configuredAgents);
        SessionController controller = controllerOf(pane);
        String currentId = controller == null ? "" : controller.agentId();
        if (currentId.isBlank() || !isAgentUsable(currentId)) {
          // 当前 Agent 已被删除 / 禁用：旧 Agent 的模型 / 思考强度 / 模式 / 上下文芯片不再成立，
          // 必须清掉并按新的当前 Agent 重新预加载，否则输入器会一直挂着已删除 Agent 的列表。
          // 未建连（currentId 为空）的页签交给它自己的构造预加载，不在这里重复触发。
          if (!currentId.isBlank()) {
            pane.setAgentName(fallbackName);
            if (controller == null || controller.isBusy()) {
              // 回合进行中不动连接（不能打断在跑的 turn），先清芯片避免继续误导。
              pane.clearAgentConfig();
            } else if (fallbackAgentId.isBlank()) {
              pane.clearAgentConfig();
            } else {
              // selectAgent 会清芯片 + 置加载态 + 按新 Agent 重新预加载（并退役旧子进程）。
              controller.selectAgent(fallbackAgentId);
            }
          }
        }
      }
    }
  }

  /**
   * 当前可用的默认 Agent 配置 id（默认项被删除 / 禁用时回退第一个启用项）。
   *
   * @return Agent 配置 id；没有可用 Agent 时为空串
   */
  private String fallbackAgentId() {
    return configuredAgents.stream()
        .filter(agent -> agent.enabled() && agent.id().equals(defaultAgentId))
        .findFirst()
        .or(() -> configuredAgents.stream().filter(Agent::enabled).findFirst())
        .map(Agent::id)
        .orElse("");
  }

  /**
   * 判断某个 Agent 配置是否仍存在且启用。
   *
   * @param agentId 配置 id
   * @return 可用为 {@code true}
   */
  private boolean isAgentUsable(String agentId) {
    return configuredAgents.stream().anyMatch(agent -> agent.enabled() && agent.id().equals(agentId));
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
    String title = SessionRecord.titleOf(activity.prompt());
    // 首次提示词前可能已经改过模型 / 档位 / 模式：索引刚创建时要把内存里的选择补进去。
    SessionSelection pendingSelection = sessionSelections.get(activity.sessionId());
    // 索引的 load+save 是磁盘 IO：放到串行后台线程，完成后只把 UI 更新切回 FX。
    persistenceExecutor.execute(() -> {
      SessionRecord updated = sessionIndex.record(activity.sessionId(), title,
          activity.agentName(), projectRoot == null ? "" : projectRoot.toString(), activity.at());
      if (updated != null && pendingSelection != null && !pendingSelection.isBlank()) {
        SessionRecord withSelection =
            sessionIndex.updateSelection(activity.sessionId(), pendingSelection);
        if (withSelection != null) {
          updated = withSelection;
        }
      }
      final SessionRecord result = updated;
      Platform.runLater(() -> {
        // 先更新内存缓存：150ms 就地同步不必等磁盘刷新就能拿到最新标题 / Agent / 时间。
        if (result != null) {
          sessionRecords.put(result.id(), result);
        }
        refreshSessionList(activity.sessionId());
        syncSessionTabTitle(activity.sessionId(), title);
      });
    });
  }

  /**
   * 会话通知：映射成右下角应用内通知；窗口不可见时由通知中心同步发桌面气泡。
   *
   * <p>审批与提问仍在对话流内保留原块，这里只是「需要你注意」的提醒，不替代原块。</p>
   *
   * @param notice 会话事件
   */
  private void onSessionNotice(SessionController.Notice notice) {
    if (notice == null) {
      return;
    }
    switch (notice.kind()) {
      case TURN_COMPLETED -> noticeCenter.show(FNotice.Level.SUCCESS,
          I18n.get(I18nKeys.UI_NOTICE_TURN_COMPLETED_TITLE),
          I18n.get(I18nKeys.UI_NOTICE_TURN_COMPLETED_BODY, agentLabel(notice.detail())));
      case WAITING_APPROVAL -> noticeCenter.show(FNotice.Level.WARNING,
          I18n.get(I18nKeys.UI_NOTICE_WAITING_APPROVAL_TITLE),
          I18n.get(I18nKeys.UI_NOTICE_WAITING_APPROVAL_BODY, notice.detail()));
      case WAITING_QUESTION -> noticeCenter.show(FNotice.Level.WARNING,
          I18n.get(I18nKeys.UI_NOTICE_WAITING_QUESTION_TITLE),
          I18n.get(I18nKeys.UI_NOTICE_WAITING_QUESTION_BODY, notice.detail()));
      case FAILED -> noticeCenter.show(FNotice.Level.ERROR,
          I18n.get(I18nKeys.UI_NOTICE_FAILED_TITLE), notice.detail());
    }
  }

  /** 正文里的 Agent 名；空名回落到通用称呼，避免出现「 finished the turn.」。 */
  private static String agentLabel(String value) {
    return value == null || value.isBlank() ? I18n.get(I18nKeys.CONVERSATION_AGENT) : value;
  }

  /**
   * 把会话活动带回的标题回写到 tab 与会话页（左列表由 {@link #refreshSessionList(String)} 负责）。
   *
   * <p>只有 Started 带提示词时才有标题；每轮收尾 / 失败的 activity 提示词为空，空标题不覆盖
   * 已有名称，与 {@link SessionRecord#touched(String, String, java.time.Instant)} 的语义一致。
   * 会话 id → 页签的映射在 {@code setOnSessionIdChanged} 回调里建立，Started 先回填 id 再
   * 上报 activity，因此此处能查到对应页签。</p>
   *
   * @param sessionId 会话 id
   * @param title     活动标题；空串表示保留原值
   */
  void syncSessionTabTitle(String sessionId, String title) {
    if (sessionId == null || sessionId.isBlank() || title == null || title.isBlank()) {
      return;
    }
    String tabId = sessionTabBySession.get(sessionId);
    if (tabId == null) {
      return;
    }
    SessionTab tab = sessionTabs.get(tabId);
    if (tab == null) {
      return;
    }
    tab.pane().setSessionTitle(title);
    FTabItem item = tabBar.item(tabId);
    if (item != null) {
      item.title(title);
    }
  }

  /**
   * 把某个会话页的实时 agent / 状态入队，节流后就地同步到左栏列表行。
   *
   * @param pane 会话页
   */
  private void queueSessionRowSync(SessionPane pane) {
    // 预览场景列表是 fixture，不接生产会话索引，跳过以免污染评审场景。
    if (!preview.isBlank() || closed) {
      return;
    }
    String sessionId = pane.sessionId();
    if (sessionId == null || sessionId.isBlank()) {
      return;
    }
    pendingSessionRowSync.add(sessionId);
    // 状态是页签的实时投影，先就地落一次：不等 150ms 节流，也不依赖索引记录 / 页签映射仍在。
    // 这样会话刚结束、页签刚关闭或 Started 空 id 摘掉映射时，列表行不会停在旧的 Connecting / Running。
    sessionsView.updateState(sessionId, stateOf(sessionId));
    sessionRowSyncDelay.setOnFinished(event -> flushSessionRowSync());
    sessionRowSyncDelay.playFromStart();
  }

  /**
   * 节流到期：按待同步 id 从索引记录取标题 / agent，从当前页签取实时状态，逐行就地更新列表。
   *
   * <p>状态先独立落行：即使索引记录或 session id → 页签映射暂时缺失，也只能保留旧标题 / agent /
   * 时间，不能让旧状态留在行上。标题与 agent 都取索引记录，状态由 {@link #stateOf(String)}
   * 统一取，时间重新格式化。agent 不能取页签当前值：恢复 / 预加载期间页签显示的还是默认 Agent，
   * 会借这条就地同步把列表行改错（用户实测「恢复会话后 agent 被重置为 codex」）；真正的 agent
   * 切换会由 Started 回写索引，再由 {@link #refreshSessionList(String)} 用记录值刷新，不会丢失。</p>
   */
  private void flushSessionRowSync() {
    if (closed || sessionIndex == null) {
      pendingSessionRowSync.clear();
      return;
    }
    Instant now = Instant.now();
    for (String sessionId : List.copyOf(pendingSessionRowSync)) {
      SessionState state = stateOf(sessionId);
      sessionsView.updateState(sessionId, state);
      SessionRecord record = sessionRecords.get(sessionId);
      if (record == null) {
        continue;
      }
      String agent = sessionAgentLabel(record.agent());
      String title = record.title().isBlank()
          ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : record.title();
      sessionsView.update(sessionId, new Session(sessionId, title, agent,
          SessionTimeFormat.relative(now, record.updatedAt()), state));
    }
    pendingSessionRowSync.clear();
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
    // 读盘放到串行后台线程；连续刷新只应用最后一次结果，避免旧结果覆盖新顺序。
    long request = ++sessionListRequest;
    persistenceExecutor.execute(() -> {
      List<SessionRecord> records = sessionIndex.load();
      Platform.runLater(() -> {
        if (!closed && request == sessionListRequest) {
          applySessionRecords(records, promoteId);
        }
      });
    });
  }

  /**
   * 列表显示顺序：按最近活动时间倒序，同一时间戳（或写入竞争）时把本次活动会话置顶。
   *
   * <p>索引本身已按 {@code updatedAt} 倒序返回；这里再排一次兜住外部写入与测试夹具，并保持
   * 「顺序由数据决定」，不再沿用首次加载后冻结、只靠单条 promote 挪动的 {@code sessionOrder}。</p>
   *
   * @param records   索引记录
   * @param promoteId 本次活动会话 id；null / 空白表示没有额外要置顶的会话
   * @return 会话 id 顺序
   */
  static List<String> orderSessionIds(Collection<SessionRecord> records, String promoteId) {
    Map<String, SessionRecord> byId = new LinkedHashMap<>();
    for (SessionRecord record : records) {
      byId.put(record.id(), record);
    }
    List<SessionRecord> byRecent = new ArrayList<>(byId.values());
    byRecent.sort(Comparator.comparing(SessionRecord::updatedAt).reversed());
    List<String> ids = new ArrayList<>();
    for (SessionRecord record : byRecent) {
      ids.add(record.id());
    }
    if (promoteId != null && byId.containsKey(promoteId)) {
      ids.remove(promoteId);
      ids.add(0, promoteId);
    }
    return ids;
  }

  /** 在 FX 线程把索引记录合并进左栏列表。 */
  private void applySessionRecords(List<SessionRecord> records, String promoteId) {
    Instant now = Instant.now();
    Map<String, SessionRecord> loaded = new LinkedHashMap<>();
    for (SessionRecord record : records) loaded.put(record.id(), record);
    sessionOrder.clear();
    sessionOrder.addAll(orderSessionIds(loaded.values(), promoteId));
    List<Session> sessions = new ArrayList<>();
    sessionRecords.clear();
    for (String id : sessionOrder) {
      SessionRecord record = loaded.get(id);
      if (record == null) continue;
      sessionRecords.put(record.id(), record);
      // 索引里已有的选择进入内存缓存；不覆盖刚写入但尚未落盘的新值。
      if (!record.selection().isBlank()) {
        sessionSelections.putIfAbsent(record.id(), record.selection());
      }
      sessions.add(new Session(record.id(),
          record.title().isBlank() ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : record.title(),
          sessionAgentLabel(record.agent()),
          SessionTimeFormat.relative(now, record.updatedAt()),
          stateOf(record.id())));
    }
    AppLog.info(LogChannel.APP, "session_list_refreshed records={0}", sessions.size());
    // 列表重建后重新落选中态：当前会话页签有真实 id 才选中，否则保持无选中。
    sessionsView.setSessions(sessions);
    sessionsView.select(openSessionId());
    if (PANEL_SESSIONS.equals(leftPanel.getUserData())) {
      leftPanel.setContent(sessions.isEmpty() ? SessionsPanelView.emptyState() : sessionsView);
    }
  }

  /**
   * 会话列表里的运行态：只有当前打开的会话才可能有非 IDLE 状态。
   *
   * @param id 会话 id
   * @return 状态；其它会话为 IDLE
   */
  private SessionState stateOf(String id) {
    for (SessionTab tab : sessionTabs.values()) {
      if (id != null && id.equals(tab.pane().sessionId())) {
        SessionState state = tab.pane().state();
        if (state == null) {
          return SessionState.IDLE;
        }
        // 防御：回放期间若其它路径把页签置成 RUNNING，列表仍按「连接中」展示。
        if (tab.pane().isRestoring() && state == SessionState.RUNNING) {
          return SessionState.CONNECTING;
        }
        return state;
      }
    }
    return SessionState.IDLE;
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
    // 落盘同步返回结果；日志重启（关闭旧 writer 并 join）在后台线程执行。
    return SettingsRuntime.saveAsync(SettingsRuntime.current().withLogging(logging));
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
   * 保存会话字体：先落盘，再替换 Scene 末尾的字体样式表，已打开会话立即重排。
   *
   * @param fonts 新字体偏好
   * @return {@code false} 表示写盘失败
   */
  private boolean saveFontSettings(AppSettings.Fonts fonts) {
    AppSettings current = SettingsRuntime.current();
    if (!SettingsRuntime.remember(current.withUi(current.ui().withFonts(fonts)))) {
      return false;
    }
    SessionFontStyles.apply(getScene(), fonts);
    return true;
  }

  /**
   * 保存命令行解释器：只影响之后新建的 Agent 子进程，已在跑的回合不受影响。
   *
   * @param runner 解释器可执行文件路径；空串表示用平台默认
   * @return {@code false} 表示写盘失败
   */
  private boolean saveCommandRunner(String runner) {
    return SettingsRuntime.remember(SettingsRuntime.current().withCommandRunner(runner));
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
    // 首次装载还没有任何快照：先显示一行扫光占位，避免扫描期间左栏整块空白
    if (workspace == null) {
      workspaceView.setLoading(true);
    }
    // 只在 FX 线程取一次：已展开过的目录需要跟着刷新，未展开的目录不必扫。
    final List<String> loadedDirs = new ArrayList<>(workspaceView.tree().loadedDirectoryPaths());
    // 自动刷新默认每 5 秒一次：只在手动 / 操作后的扫描登记状态栏任务，避免周期性闪烁。
    if (manual) {
      backgroundTasks.begin(TASK_WORKSPACE_SCAN, BackgroundTasks.PRIORITY_WORKSPACE_SCAN,
          I18nKeys.UI_STATUS_TASK_SCANNING);
    }
    workspaceExecutor.submit(() -> {
      WorkspaceSnapshot result = null;
      Map<String, List<FFileTree.DirEntry>> children = new HashMap<>();
      try {
        result = workspaceService.scanShallow(ticket.root(),
            () -> !workspaceRefreshGate.accepts(ticket));
        if (result != null) {
          Path root = ticket.root();
          for (String dir : loadedDirs) {
            if (!workspaceRefreshGate.accepts(ticket)) {
              break;
            }
            children.put(dir, entriesOf(workspaceService.listDirectory(root, dir)));
          }
        }
      } catch (RuntimeException e) {
        AppLog.warn(LogChannel.GIT, "workspace_refresh_failed type={0}", e.getClass().getSimpleName());
      }
      final WorkspaceSnapshot snapshot = result;
      final Map<String, List<FFileTree.DirEntry>> loadedChildren = children;
      Platform.runLater(() -> {
        try {
          if (snapshot != null && workspaceRefreshGate.accepts(ticket) && !branchSwitching) {
            applyWorkspace(snapshot);
            applyLoadedChildren(loadedChildren);
          }
        } finally {
          if (snapshot == null) {
            // 扫描失败时收起占位，不能让 Loading 卡在左栏
            workspaceView.setLoading(false);
          }
          if (manual) {
            backgroundTasks.end(TASK_WORKSPACE_SCAN);
          }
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
    workspaceView.setLoading(false);
    WorkspaceSnapshot previous = workspace;
    if (snapshot.equals(previous)) return;
    workspace = snapshot;
    WorkbenchModel.GitSnapshot git = WorkspaceModelMapper.snapshot(snapshot);
    applyGitMarks(git);
    if (previous == null || !git.equals(WorkspaceModelMapper.snapshot(previous))) {
      gitPanel.setSnapshot(git);
      branchSwitcher.setSnapshot(git);
    }
    if (!snapshot.available()) {
      workspaceView.setFiles(List.of());
      branchSwitcher.setBranches(List.of());
      branchSwitcher.setSnapshot(git);
      syncWorkspaceTools();
      if (PANEL_WORKSPACE.equals(leftPanel.getUserData())) {
        leftPanel.setContent(panelEmpty(LucideIcon.Glyph.FOLDER,
            I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE), I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)));
      }
      // 扫描失败不等于「没有打开项目」：当前页签的上下文仍然成立，统一交给 updateStatus 判断。
      updateStatus();
      return;
    }
    // 空文件夹是有效工作区：files 为空也继续走下面的通用回填，
    // 保留分支条与文件树（树自身显示 No files），不退回 No folder open。
    boolean firstFill = previous == null;
    if (firstFill || !previous.folders().equals(snapshot.folders())
        || !samePaths(previous.files(), snapshot.files())) {
      applyTreeContent(snapshot, firstFill);
    }
    // Git 标记只影响文件名颜色：就地换样式，不重建节点；未展开目录的标记等展开时再取。
    workspaceView.setMarks(treeMarkEntries());
    if (firstFill) {
      restoreOpenFileTabs();
    }
    if (previous == null || !previous.branches().equals(snapshot.branches())
        || !previous.branch().equals(snapshot.branch())) {
      branchSwitcher.setBranches(WorkspaceModelMapper.branches(snapshot.branches(), snapshot.branch()));
    }
    if (PANEL_WORKSPACE.equals(leftPanel.getUserData())) {
      leftPanel.setContent(workspaceView);
    }
    syncWorkspaceTools();
    // 自动刷新不覆盖正在运行 / 等待审批 / 文件页签的状态文案。
    updateStatus();
  }

  /**
   * 回填文件树：首次装载应用记忆的展开 / 选中，后续刷新沿用当前视图状态。
   *
   * @param snapshot  工作区快照
   * @param firstFill 是否首次回填
   */
  private void applyTreeContent(WorkspaceSnapshot snapshot, boolean firstFill) {
    List<String[]> files = WorkspaceModelMapper.files(snapshot.files());
    if (!firstFill) {
      workspaceView.setWorkspace(files, snapshot.folders(), null, null, true);
      return;
    }
    WorkspaceTreeStateStore.State state = projectRoot == null || treeStateStore == null
        ? WorkspaceTreeStateStore.State.empty()
        : treeStateStore.load(projectRoot.toString());
    pendingRestoreFiles = state.openFiles();
    pendingRestoreActive = state.activeFile();
    restoringTreeState = true;
    try {
      workspaceView.setWorkspace(files, snapshot.folders(), state.expanded(), state.selected(),
          true);
    } finally {
      restoringTreeState = false;
    }
  }

  /** 重开上次打开的文件页签：只恢复仍存在于当前快照里的路径。 */
  private void restoreOpenFileTabs() {
    List<String> paths = pendingRestoreFiles;
    pendingRestoreFiles = List.of();
    if (paths.isEmpty() || workspace == null) {
      pendingRestoreActive = "";
      return;
    }
    List<String> existing = new ArrayList<>(paths.size());
    for (String path : paths) {
      if (path != null && !path.isBlank() && existsInWorkspace(path)) {
        existing.add(path);
        openFileTab(path);
      }
    }
    // 记住的激活页签若已不在磁盘上就放弃，避免停在错误页上。
    if (!existsInWorkspace(pendingRestoreActive)) {
      pendingRestoreActive = "";
    }
  }

  /** 路径是否仍在当前工作区磁盘上（浅扫描不持有深层文件清单）。 */
  private boolean existsInWorkspace(String relativePath) {
    if (projectRoot == null || relativePath == null || relativePath.isBlank()) {
      return false;
    }
    Path base = projectRoot.toAbsolutePath().normalize();
    Path file = base.resolve(relativePath.replace('\\', '/')).normalize();
    return file.startsWith(base) && Files.isRegularFile(file);
  }

  /** 已加载目录的新扫描结果回填（新增 / 删除 / 重命名文件）。 */
  private void applyLoadedChildren(Map<String, List<FFileTree.DirEntry>> children) {
    if (children.isEmpty()) {
      return;
    }
    for (Map.Entry<String, List<FFileTree.DirEntry>> entry : children.entrySet()) {
      workspaceView.tree().setChildren(entry.getKey(), entry.getValue());
    }
    syncWorkspaceTools();
  }

  /** 后台线程用：把一个目录的直接子项转成树条目。 */
  private List<FFileTree.DirEntry> loadDirectoryEntries(String relativeDir) {
    if (projectRoot == null) {
      return List.of();
    }
    return entriesOf(workspaceService.listDirectory(projectRoot, relativeDir));
  }

  /** 扫描结果 → 树条目（目录在前，文件取单段名称）。 */
  private static List<FFileTree.DirEntry> entriesOf(WorkspaceService.DirectoryListing listing) {
    List<FFileTree.DirEntry> entries = new ArrayList<>(
        listing.folders().size() + listing.files().size());
    for (String folder : listing.folders()) {
      entries.add(new FFileTree.DirEntry(folder, true));
    }
    for (WorkspaceFile file : listing.files()) {
      entries.add(new FFileTree.DirEntry(file.path(), false));
    }
    return entries;
  }

  /** Git 标记 → 树标记参数（只含有标记的路径，通常几十条）。 */
  private List<String[]> treeMarkEntries() {
    List<String[]> entries = new ArrayList<>(gitMarks.size());
    for (Map.Entry<String, String> entry : gitMarks.entrySet()) {
      entries.add(new String[] {entry.getKey(), entry.getValue()});
    }
    return entries;
  }

  /** 用户展开 / 收起目录：先刷新工具栏可用态，再延后写盘。 */
  private void onTreeStateChanged() {
    syncWorkspaceTools();
    scheduleTreeStateSave();
  }

  /** 树状态变化后延后写盘：连续展开 / 折叠只写最后一次。 */
  private void scheduleTreeStateSave() {
    if (restoringTreeState || !preview.isBlank() || treeStateStore == null
        || projectRoot == null) {
      return;
    }
    treeStateSaveDelay.playFromStart();
  }

  /** 立即写盘：展开目录、选中文件、打开的页签与激活页签。 */
  private void saveTreeState() {
    if (!preview.isBlank() || treeStateStore == null || projectRoot == null) {
      return;
    }
    treeStateSaveDelay.stop();
    String active = "";
    String id = tabBar.selectedId();
    if (id != null && id.startsWith("file:")) {
      active = id.substring("file:".length());
    }
    treeStateStore.save(projectRoot.toString(), new WorkspaceTreeStateStore.State(
        workspaceView.tree().expandedPaths(),
        workspaceView.tree().selectedPath(),
        List.copyOf(openFilePaths),
        active));
  }

  /** 退出 / 切换工作区前同步写一次，节流窗口内的改动不能丢。 */
  private void flushTreeState() {
    treeStateSaveDelay.stop();
    saveTreeState();
  }

  /**
   * 两个快照的文件路径序列是否完全一致（忽略 Git 标记）。
   */
  private static boolean samePaths(List<WorkspaceFile> left, List<WorkspaceFile> right) {
    if (left.size() != right.size()) {
      return false;
    }
    for (int index = 0; index < left.size(); index++) {
      if (!left.get(index).path().equals(right.get(index).path())) {
        return false;
      }
    }
    return true;
  }

  /**
   * 填抽屉内容（只在预览场景调用）。
   */
  private void fillDrawer() {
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
   * 生产路径的 Output 抽屉：首次建节点，之后每次换会话清空旧行。
   */
  private void bindProductionDrawers() {
    if (outputScroll == null) {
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
    outputLines.getChildren().clear();
    outputQueue.clear();
    pendingOutputLines.clear();
    outputFollowing = true;
    drawerPanes.put(DRAWER_OUTPUT, outputScroll);
    if (DRAWER_OUTPUT.equals(activeDrawer)) {
      drawer.setContent(drawerPanes.get(activeDrawer));
    }
  }

  /**
   * Agent stderr 一行：Output 抽屉可见时追加，隐藏时只进缓冲。
   *
   * <p>恢复会话时 Agent 可能在 stderr 上连续输出；抽屉收起时每行都建 Label 并
   * 对整个 Output 抽屉跑一次 {@code applyCss + layout}，会成倍放大成卡顿。</p>
   *
   * @param line 已脱敏文本
   */
  private void onAgentStderr(String line) {
    if (line == null || line.isBlank()) {
      return;
    }
    if (!outputUiVisible || outputScroll == null) {
      pendingOutputLines.addLast(line);
      while (pendingOutputLines.size() > OUTPUT_MAX_LINES) {
        pendingOutputLines.removeFirst();
      }
      return;
    }
    appendOutputLine(line);
    if (outputFollowing) {
      scrollToTail(outputScroll, () -> outputFollowing);
    }
  }

  /**
   * 追加一行 stderr 节点，超出上限丢最早的行。
   *
   * @param line 已脱敏文本
   */
  private void appendOutputLine(String line) {
    Label label = new Label(line);
    label.getStyleClass().add("fx-drawer-output");
    label.setWrapText(true);
    outputLines.getChildren().add(label);
    outputQueue.addLast(label);
    while (outputQueue.size() > OUTPUT_MAX_LINES) {
      outputLines.getChildren().remove(outputQueue.removeFirst());
    }
  }

  /**
   * 把抽屉收起期间缓冲的 stderr 行一次补齐。
   */
  private void flushOutputLines() {
    if (outputScroll == null || pendingOutputLines.isEmpty()) {
      return;
    }
    while (!pendingOutputLines.isEmpty()) {
      appendOutputLine(pendingOutputLines.removeFirst());
    }
    if (outputFollowing) {
      scrollToTail(outputScroll, () -> outputFollowing);
    }
  }

  /**
   * 日志抽屉：过滤条 + 日志行。
   *
   * @param logs 日志行
   */
  private Node buildLogsPane(List<LogEntry> logs) {
    VBox pane = new VBox();
    pane.getStyleClass().addAll("fx-drawer-pane", "fx-log-pane");

    FButton level = logFilterButton(I18n.get(I18nKeys.UI_LOG_LEVEL_ALL), "fx-log-level-filter");
    FPopover levelPopover = new FPopover().group("log-filters");
    levelPopover.onBeforeShow(() -> rebuildLogLevelMenu(levelPopover));
    levelPopover.attach(level, FPopover.Placement.BELOW);
    FButton channel = logFilterButton(I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL), "fx-log-channel-filter");
    FPopover channelPopover = new FPopover().group("log-filters");
    channelPopover.onBeforeShow(() -> rebuildLogChannelMenu(channelPopover));
    channelPopover.attach(channel, FPopover.Placement.BELOW);
    FButton follow = FButton.iconOnly(
        lucide(LucideIcon.Glyph.ARROW_DOWN, "fx-log-follow-icon"));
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
    Region spacer = FFlex.spacer();
    Label count = new Label(I18n.get(I18nKeys.UI_LOG_BUFFER, logs.size()));
    count.getStyleClass().add("fx-log-count");
    FButton clear = FButton.iconOnly(
        lucide(LucideIcon.Glyph.TRASH, "fx-log-tool-icon"));
    clear.tooltip(I18n.get(I18nKeys.UI_LOG_CLEAR));
    clear.setOnAction(event -> {
      logEpoch++;
      if (logRows != null) {
        logRows.getChildren().clear();
      }
      LogSystem.clearBuffer();
      applyLogFilter();
    });
    FButton open = FButton.iconOnly(
        lucide(LucideIcon.Glyph.FOLDER_OPEN, "fx-log-tool-icon"));
    open.tooltip(I18n.get(I18nKeys.UI_LOG_OPEN_DIR));
    FButton export = FButton.iconOnly(
        lucide(LucideIcon.Glyph.EXTERNAL, "fx-log-tool-icon"));
    export.tooltip(I18n.get(I18nKeys.UI_LOG_EXPORT));
    export.setDisable(true);

    FFlex tools = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    tools.add(level, channel, spacer, count, follow, clear, open, export);
    tools.getStyleClass().add("fx-log-tools");

    Label empty = new Label();
    empty.getStyleClass().add("fx-drawer-empty");
    empty.setVisible(false);
    empty.setManaged(false);
    pane.getChildren().addAll(tools, empty);

    VBox rows = new VBox();
    rows.getStyleClass().add("fx-log-rows");
    for (LogEntry entry : logs) {
      rows.getChildren().add(logRow(entry));
    }
    FScrollPane scroll = FScrollPane.of(rows).fitToWidth(true).verticalOnly();
    VBox.setVgrow(scroll, Priority.ALWAYS);
    pane.getChildren().add(scroll);
    logRows = rows;
    logScroll = scroll;
    logCount = count;
    logFollowButton = follow;
    logLevelButton = level;
    logChannelButton = channel;
    logEmpty = empty;
    applyLogFilter();
    // Follow 默认开启：先直接置底，再在布局完成后补一次，避免首次打开停在顶部。
    scroll.setVvalue(1.0);
    scrollToLogsEnd();
    return pane;
  }

  /**
   * 日志过滤器触发器：文字 + 右侧 chevron，点开 FPopover。
   */
  private FButton logFilterButton(String text, String styleClass) {
    FButton button = FButton.of(text, FButton.Variant.DEFAULT)
        .icon(lucide(LucideIcon.Glyph.CHEVRON_DOWN, "fx-log-filter-icon"));
    button.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
    button.getStyleClass().addAll("fx-log-filter", styleClass);
    return button;
  }

  /** 展开前重建级别选项，保证勾选态与当前过滤值一致。 */
  private void rebuildLogLevelMenu(FPopover popover) {
    popover.clear();
    popover.width(Math.max(180, logLevelButton == null ? 0 : logLevelButton.getWidth()));
    addLogFilterItem(popover, I18n.get(I18nKeys.UI_LOG_LEVEL_ALL), "", logLevelFilter,
        this::setLogLevelFilter);
    for (String level : List.of("INFO", "WARN", "ERROR", "DEBUG")) {
      addLogFilterItem(popover, level, level, logLevelFilter, this::setLogLevelFilter);
    }
  }

  /** 展开前重建通道选项；基础通道来自 LogChannel，预览 fixture 的额外通道按行补充。 */
  private void rebuildLogChannelMenu(FPopover popover) {
    popover.clear();
    popover.width(Math.max(180, logChannelButton == null ? 0 : logChannelButton.getWidth()));
    addLogFilterItem(popover, I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL), "", logChannelFilter,
        this::setLogChannelFilter);
    for (String channel : logChannels()) {
      addLogFilterItem(popover, logChannelLabel(channel), channel, logChannelFilter,
          this::setLogChannelFilter);
    }
  }

  /** 添加一条带勾选态的过滤项。 */
  private void addLogFilterItem(FPopover popover, String label, String value, String selected,
                                java.util.function.Consumer<String> apply) {
    PopoverItem item = new PopoverItem(label);
    item.checked(value.equals(selected));
    item.setOnAction(event -> apply.accept(value));
    popover.addItem(item);
  }

  /** 设置级别过滤并刷新列表。 */
  private void setLogLevelFilter(String value) {
    logLevelFilter = value == null ? "" : value;
    if (logLevelButton != null) {
      logLevelButton.setText(logLevelFilter.isBlank()
          ? I18n.get(I18nKeys.UI_LOG_LEVEL_ALL) : logLevelFilter);
    }
    applyLogFilter();
  }

  /** 设置通道过滤并刷新列表。 */
  private void setLogChannelFilter(String value) {
    logChannelFilter = value == null ? "" : value;
    if (logChannelButton != null) {
      logChannelButton.setText(logChannelFilter.isBlank()
          ? I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL) : logChannelLabel(logChannelFilter));
    }
    applyLogFilter();
  }

  /** 日志通道显示值：去掉行内的方括号，和原型 select 的选项一致。 */
  private static String logChannelLabel(String channel) {
    if (channel != null && channel.length() >= 2
        && channel.charAt(0) == '[' && channel.charAt(channel.length() - 1) == ']') {
      return channel.substring(1, channel.length() - 1);
    }
    return channel == null ? "" : channel;
  }

  /** 可选通道：LogChannel 全量 + 当前行里出现的额外通道（预览 fixture 的 activity / audit）。 */
  private List<String> logChannels() {
    java.util.TreeSet<String> channels = new java.util.TreeSet<>();
    for (LogChannel channel : LogChannel.values()) {
      channels.add("[" + channel.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-') + "]");
    }
    if (logRows != null) {
      for (Node node : logRows.getChildren()) {
        if (node.getUserData() instanceof LogEntry entry && entry.channel() != null
            && !entry.channel().isBlank()) {
          channels.add(entry.channel());
        }
      }
    }
    return new ArrayList<>(channels);
  }

  /** 按当前级别 / 通道过滤行；计数和无匹配提示同步更新。 */
  private void applyLogFilter() {
    if (logRows == null) {
      return;
    }
    int visible = 0;
    for (Node node : logRows.getChildren()) {
      boolean match = true;
      if (node.getUserData() instanceof LogEntry entry) {
        match = (logLevelFilter.isBlank() || logLevelFilter.equals(entry.level()))
            && (logChannelFilter.isBlank() || logChannelFilter.equals(entry.channel()));
      }
      node.setVisible(match);
      node.setManaged(match);
      if (match) {
        visible++;
      }
    }
    if (logCount != null) {
      logCount.setText(I18n.get(I18nKeys.UI_LOG_BUFFER, visible));
    }
    if (logEmpty != null) {
      boolean empty = visible == 0;
      logEmpty.setText(I18n.get(logRows.getChildren().isEmpty()
          ? I18nKeys.UI_LOG_EMPTY : I18nKeys.UI_LOG_FILTER_EMPTY));
      logEmpty.setVisible(empty);
      logEmpty.setManaged(empty);
    }
    if (logFollowing && visible > 0) {
      scrollToLogsEnd();
    }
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
   * 收到一条实时日志：只在 Logs 抽屉可见时入队，由 FX 线程按批合并。
   *
   * <p>恢复会话时 `session/load` 会回放上千条 `session/update`，每条都会产生一行日志。
   * 抽屉关着时不需要实时刷新：环形缓冲仍保留全文，打开 Logs 时整表重建；
   * 抽屉开着时按 100ms 节流合并，避免每条日志各做一次过滤与滚动。</p>
   */
  private void onLogEvent(LogEvent event) {
    if (event == null || closed || !logUiVisible) {
      return;
    }
    pendingLogEvents.offer(event);
    // 节流窗口内已有一次延迟刷新，它会一次带走队列里所有事件。
    if (logDrainDelayed) {
      return;
    }
    if (logDrainScheduled.compareAndSet(false, true)) {
      Platform.runLater(this::drainLogEvents);
    }
  }

  /**
   * 在 FX 线程按批消费日志增量：一批日志只做一次过滤与滚动。
   */
  private void drainLogEvents() {
    logDrainScheduled.set(false);
    if (closed || !logUiVisible || logRows == null) {
      pendingLogEvents.clear();
      return;
    }
    long now = System.nanoTime();
    if (now - lastLogUiNanos < LOG_UI_INTERVAL_NANOS) {
      scheduleLogDrainLater();
      return;
    }
    lastLogUiNanos = now;
    long epoch = logEpoch;
    // 只保留最新的若干条：更早的实时刷新没有展示价值。
    while (pendingLogEvents.size() > LOG_UI_ROWS) {
      pendingLogEvents.poll();
    }
    List<LogEvent> batch = new ArrayList<>(LOG_UI_ROWS);
    for (LogEvent event = pendingLogEvents.poll(); event != null;
         event = pendingLogEvents.poll()) {
      batch.add(event);
    }
    if (epoch != logEpoch) {
      // 抽屉已清空 / 重新绑定：旧批次直接丢弃。
      return;
    }
    for (LogEntry entry : LogModelMapper.rows(batch, LOG_UI_ROWS)) {
      logRows.getChildren().add(logRow(entry));
    }
    while (logRows.getChildren().size() > LOG_UI_ROWS) {
      logRows.getChildren().remove(0);
    }
    applyLogFilter();
    if (!pendingLogEvents.isEmpty()) {
      scheduleLogDrainLater();
    }
  }

  /**
   * 节流窗口结束后再刷新一次；窗口内到达的日志合并到同一次刷新。
   */
  private void scheduleLogDrainLater() {
    if (logDrainDelayed) {
      return;
    }
    logDrainDelayed = true;
    javafx.animation.PauseTransition pause = new javafx.animation.PauseTransition(
        javafx.util.Duration.millis(100));
    pause.setOnFinished(event -> {
      logDrainDelayed = false;
      drainLogEvents();
    });
    pause.play();
  }

  /**
   * 同步两个抽屉页签的可见性：隐藏时缓冲增量，显示时整表重建 / 补齐。
   */
  private void syncDrawerUi() {
    boolean open = !drawer.isCollapsed();
    syncLogUiVisible(open && DRAWER_LOGS.equals(activeDrawer));
    syncOutputUiVisible(open && DRAWER_OUTPUT.equals(activeDrawer));
  }

  /**
   * 同步「Logs 抽屉是否可见」：可见时按环形缓冲整表重建，隐藏时丢弃实时增量。
   *
   * <p>抽屉内容按页签懒挂载，隐藏期间保持 200 行节点会让恢复回放的每条日志都触发
   * 一次过滤与滚动；打开时重建一次即可，代价与恢复规模无关。</p>
   *
   * @param visible 是否可见
   */
  private void syncLogUiVisible(boolean visible) {
    if (visible == logUiVisible) {
      return;
    }
    logUiVisible = visible;
    if (visible) {
      refreshLogRows();
    } else {
      pendingLogEvents.clear();
    }
  }

  /**
   * 同步「Output 抽屉是否可见」：由隐藏转可见时一次补齐缓冲的 stderr 行。
   *
   * @param visible 是否可见
   */
  private void syncOutputUiVisible(boolean visible) {
    if (visible == outputUiVisible) {
      return;
    }
    outputUiVisible = visible;
    if (visible) {
      flushOutputLines();
    }
  }

  /**
   * 按环形缓冲重建日志行（打开 Logs 抽屉时调用）。
   *
   * <p>预览场景用固定 fixture，不接实时日志，重建会清空评审数据。</p>
   */
  private void refreshLogRows() {
    if (logRows == null || !preview.isBlank()) {
      return;
    }
    logRows.getChildren().clear();
    for (LogEntry entry : realLogs()) {
      logRows.getChildren().add(logRow(entry));
    }
    applyLogFilter();
  }

  /**
   * 回归测试入口：模拟日志线程投递一条实时日志。
   *
   * @param event 日志事件
   */
  void acceptLogEvent(LogEvent event) {
    onLogEvent(event);
  }

  /**
   * 回归测试：Logs 抽屉当前是否接收实时日志。
   *
   * @return true 表示会实时刷新
   */
  boolean logUiLive() {
    return logUiVisible;
  }

  /**
   * 回归测试：已排队但尚未刷进抽屉的实时日志条数。
   *
   * @return 条数
   */
  int pendingLogEventCount() {
    return pendingLogEvents.size();
  }

  /**
   * 回归测试入口：模拟 Agent stderr 一行。
   *
   * @param line 已脱敏文本
   */
  void acceptStderr(String line) {
    onAgentStderr(line);
  }

  /**
   * 回归测试：当前会话页是否已挂上生产控制器。
   *
   * @return true 表示发送 / 恢复所需的服务已就绪
   */
  boolean activeSessionHasController() {
    return sessionController != null;
  }

  /**
   * 回归测试：Output 抽屉收起期间缓冲的 stderr 行数。
   *
   * @return 行数
   */
  int pendingOutputLineCount() {
    return pendingOutputLines.size();
  }

  /** 将 Logs 视图跟随到末尾。 */
  private void scrollToLogsEnd() {
    // 追加行后需要等布局完成，vvalue 才会对应新的内容高度；连续两帧兜住换行导致的高度变化。
    scrollToTail(logScroll, () -> logFollowing);
  }

  /**
   * 抽屉跟底：先让本帧布局完成，再补一帧，覆盖长行换行导致的内容高度变化。
   *
   * @param scroll    滚动容器
   * @param following 仍然跟随时返回 true；用户已上滚时放弃
   */
  private static void scrollToTail(FScrollPane scroll, java.util.function.BooleanSupplier following) {
    Platform.runLater(() -> {
      if (scroll == null || !following.getAsBoolean()) {
        return;
      }
      scroll.applyCss();
      scroll.layout();
      scroll.setVvalue(1.0);
      Platform.runLater(() -> {
        if (following.getAsBoolean()) {
          scroll.setVvalue(1.0);
        }
      });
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
   * 一条日志。
   */
  private Node logRow(LogEntry entry) {
    Label time = new Label(entry.time());
    time.getStyleClass().add("fx-log-time");
    // 时间 / 级别 / 通道是固定列：统一宽度，后续消息起点才不会逐行漂移。
    time.setMinWidth(LOG_TIME_WIDTH);
    time.setPrefWidth(LOG_TIME_WIDTH);
    Label level = new Label(entry.level());
    level.getStyleClass().addAll("fx-log-level", "fx-log-level-"
        + entry.level().toLowerCase(java.util.Locale.ROOT));
    level.setMinWidth(LOG_LEVEL_WIDTH);
    level.setPrefWidth(LOG_LEVEL_WIDTH);
    // 通道按自身文字宽度占位：不再用固定列把每条消息推到同一条竖线上。
    // 通道标签与消息之间保持 HBox 的 8px 固定间距即可。
    Label channel = new Label(entry.channel());
    channel.getStyleClass().add("fx-log-channel");
    // 只拒绝低于自身文字宽度的压缩，不设固定列宽；消息列负责吸收剩余宽度。
    channel.setMinWidth(Region.USE_PREF_SIZE);
    Label message = new Label(entry.message());
    message.getStyleClass().add("fx-log-msg");
    message.setWrapText(true);
    message.setMinWidth(0);
    FFlex.setGrow(message, 1);
    message.setMaxWidth(Double.MAX_VALUE);

    FFlex row = FFlex.row().gap(8).align(FFlex.Align.START);
    row.add(time, level, channel, message);
    row.getStyleClass().add("fx-log-line");
    row.setUserData(entry);
    return row;
  }

  /**
   * 造一个 Lucide 图标。
   */
  private FIcon lucide(LucideIcon.Glyph glyph, String style) {
    return FIcon.of(glyph, style);
  }

  /**
   * 预览场景声明。
   */
  private record SceneSpec(String sessionTitle, List<com.fablecode.ui.conversation.ConversationItem> items,
                           SessionState state, String left, boolean leftEmptyWorkspace,
                           boolean leftEmptySessions, boolean right, String drawer,
                           boolean settings, String settingsPane, String agentsState,
                           String mode, WorkbenchModel.GitSnapshot git,
                           List<String> files, String activeFile, int jump,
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
      String mode = "build";
      var git = PreviewFixtures.gitChanges();
      List<String> files = List.of();
      String activeFile = null;
      int jump = 0;
      String branchError = "";

      List<com.fablecode.ui.conversation.ConversationItem> items =
          PreviewFixtures.standard();
      SessionState state = SessionState.IDLE;

      switch (name) {
        case "empty" -> {
          title = I18n.get(I18nKeys.SESSIONS_NEW);
          items = PreviewFixtures.empty();
        }
        case "no-project" -> {
          title = I18n.get(I18nKeys.SESSIONS_NEW);
          items = PreviewFixtures.empty();
          emptyWorkspace = true;
        }
        case "no-sessions" -> {
          title = I18n.get(I18nKeys.SESSIONS_NEW);
          items = PreviewFixtures.empty();
          left = PANEL_SESSIONS;
          emptySessions = true;
        }
        case "long" -> {
          title = "Permission round-trip";
          items = PreviewFixtures.longThread();
        }
        case "running" -> {
          items = PreviewFixtures.running();
          state = SessionState.RUNNING;
          drawer = DRAWER_OUTPUT;
        }
        case "activity-thinking" -> {
          items = PreviewFixtures.running();
          state = SessionState.RUNNING;
          drawer = DRAWER_OUTPUT;
        }
        case "activity-waiting", "activity-responding" -> {
          items = PreviewFixtures.running();
          state = SessionState.RUNNING;
          drawer = DRAWER_OUTPUT;
        }
        case "jump" -> {
          items = PreviewFixtures.longThread();
          state = SessionState.RUNNING;
          drawer = DRAWER_OUTPUT;
          jump = 2;
        }
        case "permission" -> {
          items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("standard"));
          state = SessionState.WAITING;
          drawer = DRAWER_OUTPUT;
        }
        case "permission-custom" -> {
          items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("custom"));
          state = SessionState.WAITING;
          drawer = DRAWER_OUTPUT;
        }
        case "permission-none" -> {
          items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("none"));
          state = SessionState.WAITING;
          drawer = DRAWER_OUTPUT;
        }
        case "question" -> {
          items = PreviewFixtures.question();
          state = SessionState.WAITING_QUESTION;
          drawer = DRAWER_OUTPUT;
        }
        case "mode-build" -> mode = "build";
        case "mode-plan" -> mode = "plan";
        case "failed" -> {
          items = PreviewFixtures.failed();
          state = SessionState.FAILED;
          drawer = DRAWER_LOGS;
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
          settingsPane = SettingsPane.PANE_AGENTS;
        }
        case "settings-logging" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_LOGGING;
        }
        case "settings-git" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_GIT;
        }
        case "settings-appearance" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_APPEARANCE;
        }
        case "settings-about" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_ABOUT;
        }
        case "settings-readonly" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_AGENTS;
          agentsState = "readonly";
        }
        case "settings-dirty" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_AGENTS;
          agentsState = "dirty";
        }
        case "settings-invalid" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_AGENTS;
          agentsState = "invalid";
        }
        case "settings-empty" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_AGENTS;
          agentsState = "empty";
        }
        case "settings-check-ok" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_AGENTS;
          agentsState = "check-ok";
        }
        case "settings-check-fail" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_AGENTS;
          agentsState = "check-fail";
        }
        case "drawer" -> drawer = DRAWER_OUTPUT;
        default -> {
          // standard 及其它未知值都落在标准会话
        }
      }
      return new SceneSpec(title, items, state, left, emptyWorkspace, emptySessions, right,
          drawer, settings, settingsPane, agentsState, mode, git, files, activeFile,
          jump, branchError);
    }
  }
}
