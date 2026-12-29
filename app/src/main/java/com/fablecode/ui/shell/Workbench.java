package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AcpConfigConflictException;
import com.fablecode.agent.AcpConfigRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.DiagnosticsExporter;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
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
import com.fablecode.ui.font.EditorFontStyles;
import com.fablecode.ui.font.SessionFontStyles;
import com.fableui.ui.components.FActivityBar;
import com.fableui.ui.components.FButton;
import com.fablecode.ui.components.FFileTree;
import com.fablecode.ui.components.FDrawer;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.components.FImageThumb;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.ui.notify.FNoticeCenter;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FSidePanel;
import com.fableui.ui.components.FStatusBar;
import com.fableui.ui.components.FTabBar;
import com.fableui.ui.components.FTabItem;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.brand.AppIcon;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.components.ScriptRunner;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.DesktopNotifier;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fablecode.git.CommitDetail;
import com.fablecode.git.DiffText;
import com.fablecode.git.GitHistory;
import com.fablecode.git.GitIdentity;
import com.fablecode.git.GitService;
import com.fablecode.workspace.FileContent;
import com.fablecode.workspace.ImageContent;
import com.fablecode.workspace.WorkspaceFile;
import com.fablecode.workspace.WorkspaceFileOps;
import com.fablecode.workspace.WorkspaceService;
import com.fablecode.workspace.WorkspaceSnapshot;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.stage.DirectoryChooser;
import javax.imageio.ImageIO;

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

  /** 左面板：工作区（预览场景解析也要用，包内可见）。 */
  static final String PANEL_WORKSPACE = "workspace";

  /** 左面板：会话列表（预览场景解析也要用，包内可见）。 */
  static final String PANEL_SESSIONS = "sessions";

  /** 右面板：源码管理（预览场景解析也要用，包内可见）。 */
  static final String PANEL_GIT = "git";

  /** 右面板：提交图（所有分支的提交历史，只读；预览场景解析也要用，包内可见）。 */
  static final String PANEL_GRAPH = "graph";

  /** 底部活动栏独立开关：控制台抽屉。 */
  static final String ITEM_CONSOLE = "console";

  /** 底部活动栏入口：设置。 */
  private static final String ITEM_SETTINGS = "settings";

  /** 抽屉页签 id：日志（预览场景解析也要用，包内可见）。 */
  static final String DRAWER_LOGS = "logs";
  /** 抽屉页签 id：内置命令控制台。 */
  static final String DRAWER_CONSOLE = "console";

  /** 预览场景名：右栏展示提交图 fixture。 */
  private static final String PREVIEW_GIT_GRAPH = "git-graph";

  /** 后台任务 id：工作区扫描。 */
  private static final String TASK_WORKSPACE_SCAN = "workspace-scan";

  /** 后台任务 id：Git 写操作（同步 / 回滚删除）。 */
  static final String TASK_GIT_WRITE = "git-write";

  /** 后台任务 id：分支切换。 */
  static final String TASK_BRANCH_SWITCH = "branch-switch";

  /** 后台任务：合并前预演（merge-tree 只读检查）。 */
  static final String TASK_BRANCH_PREVIEW = "branch-preview";

  /** 预览场景的示例项目名（与原型 .btn-project 的 pname 一致，仅开发期 fixture 使用）。 */
  private static final String PREVIEW_PROJECT_NAME = "fablecode";

  /**
   * 中央区硬底：输入器操作栏在紧凑模式下的真实最小宽度。
   *
   * <p>原型 §3.2 写 320，上一版按「紧凑后 ≈ 384」取 400——那是拿短文案量的。实测真实文案
   * （`OpenCode` / `gpt-5.1-codex` / `High` / `Build` + 附件 / 发送）在紧凑模式下仍要
   * 495，加输入器左右内边距 50，中央区低于 545 时操作栏就会顶出输入器、压到右栏下面
   * （HB-101 复现：1000 宽时中央区 400，操作栏右侧溢出 149px）。这里按 552 取整，
   * 宁可先收面板，也不让控件被裁。</p>
   */
  private static final double CENTER_FLOOR = 552;

  /** 根布局。 */
  private final VBox root = new VBox();

  /**
   * 弹窗宿主定位层（不承载弹窗本体：弹窗是独立的 owned 窗口）。
   *
   * <p>
   * 只用于给 {@code FxDialog} 提供 owner 窗口与场景定位；不加遮罩、不压暗，
   * 平时完全透明、也不参与命中（{@code mouseTransparent}）。
   * </p>
   */
  private final StackPane overlay = new StackPane();

  /** 场景宽度监听器：窗口缩放时按真实可用宽度收面板（见 {@link #clampPanelWidths()}）。 */
  private final javafx.beans.value.ChangeListener<Number> sceneWidthListener =
      (obs, oldValue, value) -> clampPanelWidths();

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

  /** 状态栏左侧后台任务指示（单弧环 + 旋转）。 */
  private StatusTaskIndicator statusTask;

  /** 底部抽屉。 */
  private final FDrawer drawer = new FDrawer();

  /** 中央区内容包装（paneHost + 抽屉拖高命中带）；抽屉最大化时隐藏。 */
  private StackPane centerPaneWrap;

  /** 抽屉最大化：占满中央区并隐藏页签栏与内容宿主。 */
  private boolean drawerMaximized;

  /** 最大化前的抽屉高度，还原时恢复。 */
  private double drawerHeightBeforeMaximize;

  /** 抽屉工具栏上的最大化 / 还原按钮。 */
  private FButton drawerMaximizeButton;

  /** 中央区（页签栏 + 内容 + 抽屉）；抽屉高度上限要读它的高度。 */
  private VBox centerBox;

  /** 页签 id → 内容。 */
  private final Map<String, Node> panes = new LinkedHashMap<>();

  /** 抽屉页签 id → 内容。 */
  private final Map<String, Node> drawerPanes = new LinkedHashMap<>();

  /** Logs 抽屉视图（过滤、实时增量、跟底）。 */
  private final WorkbenchLogsView logsView;
  /** 底部抽屉内置命令控制台。 */
  private final ConsoleDeck consoleDeck;

  /** 最近工作区最多展示 / 保存的数量。 */
  private static final int MAX_RECENT_WORKSPACES = 5;

  /** 工作区文件树。 */
  private final WorkspacePanelView workspaceView = new WorkspacePanelView();

  /** 工作区面板头：在文件管理器中打开目录。 */
  private FButton openWorkspaceButton;

  /** 工作区面板头：折叠 / 展开全部按钮；图标与提示随文件树状态变化。 */
  private FButton treeFoldButton;

  /**
   * 右栏是否只是「被窗口挤掉」：窗口变窄时自动收起，宽度回来后自动恢复。
   *
   * <p>用户手动收起 / 展开（活动栏、状态栏按钮、恢复布局）会清掉这个标记，不会被回弹。</p>
   */
  private boolean rightAutoCollapsed;

  /** 正在夹取面板宽度：避免 setCollapsed 触发的监听重入（收起 / 恢复都走这里）。 */
  private boolean clampingPanels;

  /** 右栏被挤掉之前的宽度；恢复时连宽度一起还原，不让面板越挤越窄。 */
  private double rightWidthBeforeSqueeze;

  /** 会话列表。 */
  private final SessionsPanelView sessionsView = new SessionsPanelView();

  /** Git 面板。 */
  private final GitPanelView gitPanel = new GitPanelView();

  /** 提交图面板（P1 只读：泳道图 + 提交列表）。 */
  private final GitGraphPane graphPane = new GitGraphPane();

  /** 右栏 Git 工具：重新扫描工作区。 */
  private FButton gitRefreshTool;

  /** 右栏 Git 工具：远端 / upstream 更多菜单。 */
  private FButton gitMoreTool;

  /** 分支摘要同步胶囊的菜单：Fetch / Pull / Push。 */
  private final FPopover gitSyncMenu = new FPopover().group("git-sync-menu");

  /** Git 头部 More 菜单（Manage remotes / 指定远端同步 / upstream）。 */
  private final FPopover gitMoreMenu = new FPopover().group("git-more-menu");

  /** 右栏提交图工具：重新读取历史。 */
  private FButton graphRefreshTool;

  /** 提交图最近一次应用的数据：5 秒轮询用它去重，内容没变就不重建列表。 */
  private GitHistory.Snapshot appliedGraph;

  /** 提交图是否有读盘在飞：5 秒一拍，慢仓库上不能排队叠读。 */
  private boolean graphLoading;

  /** 读盘期间又来了手动刷新（切分支 / 合并 / 切工作区）：完成后必须按最新仓库再读一次。 */
  private boolean graphReloadPendingManual;

  /** 路径 → Git 状态字母（M / A / D / U）；文件页签标题按它着色。 */
  private final Map<String, String> gitMarks = new LinkedHashMap<>();

  /** 已打开的 diff 页签：文件路径 → 面板；Git 刷新时逐个重载。 */
  private final Map<String, DiffPane> diffPanes = new LinkedHashMap<>();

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

  /** 已关闭页签但仍在后台运行的会话（tabId → 会话）；重开时复用同一页面与控制器。 */
  private final Map<String, SessionTab> backgroundSessions = new LinkedHashMap<>();

  /** 后台会话结束后的延迟释放检查器（tabId → 定时器）。 */
  private final Map<String, javafx.animation.PauseTransition> backgroundReleases = new java.util.HashMap<>();

  /** 强制关闭的页签 id（删除会话 / 切工作区 / 退出）：即使正在运行也不转入后台。 */
  /** 已经用户确认（保存完成 / 放弃修改）的脏文件页签 id；关闭回调据此跳过二次询问。 */
  private final java.util.Set<String> approvedCloseTabIds = new java.util.HashSet<>();

  private final java.util.Set<String> forceCloseTabIds = new java.util.HashSet<>();

  /** 后台会话结束后延迟释放的宽限时间，避开终态到队列续发之间的瞬时 Ready。 */
  private static final javafx.util.Duration BACKGROUND_RELEASE_DELAY =
      javafx.util.Duration.millis(1200);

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
  /**
   * 会话页签：页面、控制器，以及它所属的工作区。
   *
   * @param id         页签 id
   * @param pane       会话页
   * @param controller 会话控制器（没有工作区时为 {@code null}）
   * @param workspace  创建时的工作区绝对路径；空串表示「还没有工作区时建的页签」
   */
  private record SessionTab(String id, SessionPane pane, SessionController controller,
      String workspace) {
  }

  /** Git 写操作（分支切换 / fetch 等 / 回滚 / 删除未跟踪）。 */
  private final WorkbenchGitActions gitActions;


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

  /** 会话快照存储（懒建）：复制路径、删除、淘汰孤儿快照共用一份。 */
  private SessionTranscriptStore sessionTranscripts;

  /**
   * 会话快照存储（懒建）。
   *
   * @return 快照存储
   */
  private SessionTranscriptStore transcripts() {
    if (sessionTranscripts == null) {
      sessionTranscripts = new SessionTranscriptStore(new ObjectMapper(),
          AppPaths.sessionTranscriptsDirectory());
    }
    return sessionTranscripts;
  }

  /** 是否已排过旧长文件名快照的后台迁移，避免每次刷新列表都扫目录。 */
  private boolean legacySnapshotRenameQueued;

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

  /** 应用启动后待执行一次自动 fetch；等首个工作区扫描完成再判断是否有 Git 仓库。 */
  private boolean startupAutoFetchPending;

  /** 标题栏分支切换器（项目名之后，取代左侧面板的分支条）。 */
  private final BranchSwitcherView branchSwitcher = new BranchSwitcherView();

  /** 文件树视图状态存储（data/workspace.json）；没有工作区时不读不写。 */
  private WorkspaceTreeStateStore treeStateStore;

  /** 应用记忆的展开 / 选中状态期间抑制写盘。 */
  private boolean restoringTreeState;

  /** 待恢复的文件页签（按保存顺序）与需要激活的路径。 */
  private List<String> pendingRestoreFiles = List.of();
  private String pendingRestoreActive = "";

  /** 待恢复的会话页签（按保存顺序的会话 id）与需要激活的会话 id。 */
  private List<String> pendingRestoreSessions = List.of();
  private String pendingRestoreActiveSession = "";

  /** 布局（文件 / 会话页签）恢复期间抑制树状态写盘，避免用半恢复状态覆盖已保存的页签。 */
  private boolean restoringLayoutTabs;

  /** 切换工作区后置位，直到新工作区首次扫描与页签恢复完成；期间不落盘以免覆盖保存的页签。 */
  private boolean workspaceRestorePending;

  /** 当前打开的文件页签路径（按页签顺序）。 */
  private final List<String> openFilePaths = new ArrayList<>();

  /** 已打开文件页签的外部变更重读是否在跑；在跑时再收到刷新请求合并成补刷一次。 */
  private boolean fileReloadRunning;
  private boolean fileReloadPending;

  /** 图片页签上次读取时的磁盘签名；刷新时未变化的图片跳过重读与解码。 */
  private final Map<String, WorkspaceService.ImageSignature> imageSignatures = new HashMap<>();

  /** 树状态写盘节流：连续展开 / 选中只写最后一次。 */
  private final javafx.animation.PauseTransition treeStateSaveDelay =
      new javafx.animation.PauseTransition(javafx.util.Duration.millis(500));

  /** 设置页。 */
  private SettingsPane settingsPane;

  /** 抽屉当前页签。 */
  private String activeDrawer = DRAWER_CONSOLE;

  /** 标题栏项目名：未打开工作区时显示空态标题，不再用应用名冒充项目名。 */
  private final Label projectName = new Label(I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE));

  /** 预览场景名。 */
  private String preview = "";

  /** 程序化同步活动栏选中态时，抑制回调（避免「select → toggle → 收起」）。 */
  private boolean syncingBar;

  /** 程序化同步右侧活动栏选中态时，抑制回调（避免收起面板时又触发 toggle）。 */
  private boolean syncingRightBar;

  /** 状态栏通知收纳按钮与未读圆点。 */
  private FButton noticeButton;
  private Region noticeDot;

  /** 状态栏通知收纳浮层。 */
  private FPopover noticePopover;

  /** 状态栏当前文件编码标签（无文件 / 二进制时隐藏）。 */
  private Label encodingLabel;

  /** 状态栏当前文件只读标记（文件页签激活时显示）。 */
  private Label readonlyLabel;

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
    this.logsView = new WorkbenchLogsView(() -> !this.preview.isBlank());
    this.logsView.setKeyMatcher(KeyBindings.load()::matches);
    this.logsView.setDiagnosticsExporter(this::exportDiagnostics);
    this.consoleDeck = new ConsoleDeck(() -> this.projectRoot,
        () -> SettingsRuntime.current().console(), KeyBindings.load()::matches,
        preview.isBlank() ? ConsoleDeck.Backend.AUTO : ConsoleDeck.Backend.LEGACY);
    this.gitActions = new WorkbenchGitActions(new WorkbenchGitActions.Host() {
      @Override
      public boolean previewMode() {
        return !Workbench.this.preview.isBlank();
      }

      @Override
      public Path projectRoot() {
        return Workbench.this.projectRoot;
      }

      @Override
      public WorkspaceSnapshot workspace() {
        return Workbench.this.workspace;
      }

      @Override
      public SessionController sessionController() {
        return Workbench.this.sessionController;
      }

      @Override
      public GitPanelView panel() {
        return gitPanel;
      }

      @Override
      public BranchSwitcherView switcher() {
        return branchSwitcher;
      }

      @Override
      public StackPane overlay() {
        return overlay;
      }

      @Override
      public BackgroundTasks backgroundTasks() {
        return backgroundTasks;
      }

      @Override
      public ExecutorService workspaceExecutor() {
        return workspaceExecutor;
      }

      @Override
      public WorkspaceService workspaceService() {
        return workspaceService;
      }

      @Override
      public FNoticeCenter notices() {
        return noticeCenter;
      }

      @Override
      public void setInteractionDisabled(boolean disabled) {
        Workbench.this.setDisable(disabled);
      }

      @Override
      public void setToolsDisabled(boolean disabled) {
        setGitToolsDisabled(disabled);
      }

      @Override
      public void refreshWorkspace() {
        Workbench.this.refreshWorkspace();
      }
    });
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
    root.widthProperty().addListener((obs, oldValue, value) -> clampPanelWidths());
    // 窗口宽度变了但内容宽度不变（已被撑到最小布局宽）时，root 宽度不会再触发；
    // 这里盯场景宽度，保证「窗口变窄 → 面板让位」始终成立（2026-12-08）。
    sceneProperty().addListener((obs, oldScene, newScene) -> {
      if (oldScene != null) {
        oldScene.widthProperty().removeListener(sceneWidthListener);
      }
      if (newScene != null) {
        newScene.widthProperty().addListener(sceneWidthListener);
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
      logsView.bindStream();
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
    double free = Math.max(0, availableWidth() - 88);
    double otherWidth = other.isCollapsed() ? 0 : other.panelWidth();
    double dynamic = free - otherWidth - CENTER_FLOOR;
    return Math.max(panel.side().minWidth(),
        Math.min(panel.side().maxWidth(), dynamic));
  }

  /**
   * 把两侧面板宽度夹回动态上限（窗口变窄 / 另一侧展开后调用）。
   *
   * <p>右栏因预算不足被自动收起时记 {@link #rightAutoCollapsed}，窗口重新够宽会自己回来；
   * 用户手动收起的右栏不会被这条规则打开。</p>
   */
  private void clampPanelWidths() {
    if (clampingPanels) {
      return;
    }
    clampingPanels = true;
    try {
      clampPanelWidthsOnce();
    } finally {
      clampingPanels = false;
    }
  }

  /** {@link #clampPanelWidths} 的实际夹取；收起 / 恢复都会经由 {@code setCollapsed} 重新进监听，靠外层布尔挡掉。 */
  private void clampPanelWidthsOnce() {
    // 用场景宽度（= 窗口内容区）做预算：溢出时 root.getWidth() 已经被撑到最小布局宽，
    // 拿它当预算永远算不出「超了」，面板就不会收缩（2026-12-08 会话系统按钮被裁掉）。
    double available = availableWidth();
    if (available < 200) {
      return;
    }
    // 空间重新够放「自动收起的右栏」时先恢复：宽度按挤掉之前的那一档算，不是收起后的 0。
    if (rightAutoCollapsed) {
      double target = rightWidthBeforeSqueeze > 0 ? rightWidthBeforeSqueeze : rightPanel.panelWidth();
      target = Math.min(target, maxPanelWidth(rightPanel));
      if (88 + panelWidth(leftPanel) + target + CENTER_FLOOR <= available + 0.5) {
        rightAutoCollapsed = false;
        rightPanel.setPanelWidth(target);
        rightPanel.setCollapsed(false);
      }
    }
    if (!rightPanel.isCollapsed()) {
      rightWidthBeforeSqueeze = rightPanel.panelWidth();
    }
    // 预算顺序按原型 §3.2：先让右侧、再让左侧；面板宽度一变就重新夹取。
    if (!rightPanel.isCollapsed()) {
      rightPanel.setPanelWidth(Math.min(rightPanel.panelWidth(), maxPanelWidth(rightPanel)));
    }
    if (!leftPanel.isCollapsed()) {
      leftPanel.setPanelWidth(Math.min(leftPanel.panelWidth(), maxPanelWidth(leftPanel)));
    }
    // 预算里的 CENTER_FLOOR 是输入器紧凑后的真实下限；仍放不下时按面板最小宽兜底：
    // 先压到面板最小宽，再不行就收起右栏。否则输入器会顶出中央区、压到右栏下面（HB-101）。
    if (88 + panelWidth(leftPanel) + panelWidth(rightPanel) + CENTER_FLOOR <= available + 0.5) {
      return;
    }
    if (!rightPanel.isCollapsed()) {
      rightPanel.setPanelWidth(rightPanel.side().minWidth());
    }
    if (88 + panelWidth(leftPanel) + panelWidth(rightPanel) + CENTER_FLOOR <= available + 0.5) {
      return;
    }
    if (!leftPanel.isCollapsed()) {
      leftPanel.setPanelWidth(leftPanel.side().minWidth());
    }
    if (!rightPanel.isCollapsed()
        && 88 + panelWidth(leftPanel) + panelWidth(rightPanel) + CENTER_FLOOR > available + 0.5) {
      rightAutoCollapsed = true;
      rightPanel.setCollapsed(true);
    }
  }

  /** 面板占用的宽度；收起时为 0。 */
  private static double panelWidth(FSidePanel panel) {
    return panel.isCollapsed() ? 0 : panel.panelWidth();
  }

  /**
   * 当前可用宽度：窗口真的上屏后取场景宽度，其余情况取自身宽度。
   *
   * <p>必须取场景宽度的情况：窗口溢出时场景根会被撑到最小布局宽，拿自身宽度当预算算不出「超了」
   * （2026-12-08 系统按钮被裁掉）。反过来，离屏截图里窗口从不上屏（{@code isShowing()==false}），
   * 场景停在构造时的默认 960，只有被显式 resize 的自身宽度才是真实可用宽；单测同样没有窗口。</p>
   */
  private double availableWidth() {
    javafx.scene.Scene scene = getScene();
    if (scene != null && scene.getWindow() != null && scene.getWindow().isShowing()
        && scene.getWidth() > 0) {
      return scene.getWidth();
    }
    if (getWidth() > 0) {
      return getWidth();
    }
    return scene == null ? 0 : scene.getWidth();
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
      boolean forced = forceCloseTabIds.remove(item.id());
      boolean approved = approvedCloseTabIds.remove(item.id());
      if (!forced && !approved && dirtyFilePane(item.id()) != null) {
        confirmCloseDirtyFile(item.id(), () -> { });
        return false;
      }
      return closeTabInternal(item, forced);
    });

    StackPane paneWrap = wrapPaneHost();
    centerPaneWrap = paneWrap;
    // 内容宿主原来靠 VGrow 撑满中央区；外面多包了一层 StackPane，撑满要挂在包装层上
    VBox.setVgrow(paneWrap, Priority.ALWAYS);
    // 最大化时用户点收起：先还原布局再折叠，避免整个中央区空白。
    drawer.collapsedProperty().addListener((obs, oldValue, collapsed) -> {
      if (collapsed && drawerMaximized) {
        setDrawerMaximized(false);
      }
    });
    VBox center = new VBox(tabBar, paneWrap, drawer);
    center.getStyleClass().add("fx-center");
    // 中央区允许被压窄：窗口最小宽度下打开两栏时，宁可会话列变窄，也不能把整个
    // 工作台（连带标题栏三枚系统按钮）撑到窗口外（2026-12-08）。
    center.setMinWidth(0);
    return center;
  }

  /**
   * 真正关闭页签并清理所属页面、会话或文件状态（未保存确认已通过）。
   *
   * @param item   页签项
   * @param forced true 表示强制关闭（切工作区 / 删除会话等，运行中的会话也不转后台）
   * @return true 表示关闭完成
   */
  private boolean closeTabInternal(FTabItem item, boolean forced) {
    Node removed = panes.remove(item.id());
    if (removed == settingsPane) {
      settingsPane = null;
    }
    SessionTab session = sessionTabs.remove(item.id());
    if (session != null) {
      // 进行中的会话关页签不结束：页面与控制器转入后台继续跑，重开同一会话时原样接回。
      if (!forced && session.controller() != null && isSessionInProgress(session)) {
        backgroundSessions.put(item.id(), session);
        cancelBackgroundRelease(item.id());
        scheduleBackgroundRelease(session);
        if (session.pane() == sessionPane) {
          SessionTab fallback = lastSessionTab();
          sessionPane = fallback == null ? null : fallback.pane();
          sessionController = fallback == null ? null : fallback.controller();
        }
        if (sessionTabs.isEmpty()) {
          // 没有可见会话页签就取消列表选中，但后台会话的状态仍在列表行上继续显示。
          sessionsView.select(null);
        }
        String backgroundId = session.pane().sessionId();
        if (backgroundId != null && !backgroundId.isBlank()) {
          sessionsView.updateState(backgroundId, stateOf(backgroundId));
        }
        scheduleTreeStateSave();
        return true;
      }
      disposeSession(session);
      if (session.pane() == sessionPane) {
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
      scheduleTreeStateSave();
    }
    if (item.id().startsWith("file:")) {
      workspaceView.select(null);
      String closedPath = item.id().substring("file:".length());
      openFilePaths.remove(closedPath);
      imageSignatures.remove(closedPath);
      scheduleTreeStateSave();
    }
    if (item.id().startsWith("diff:")) {
      diffPanes.remove(item.id().substring("diff:".length()));
    }
    if (ITEM_SETTINGS.equals(item.id()) && ITEM_SETTINGS.equals(leftBar.selectedId())) {
      setBarSelection(leftPanel.isCollapsed() ? null : (String) leftPanel.getUserData());
    }
    return true;
  }

  /**
   * 脏文件页签：返回有未保存修改的编辑页；非文件页、图片、已保存页返回 null。
   *
   * @param tabId 页签 id
   * @return 脏文件页；不需要确认时返回 null
   */
  private FilePane dirtyFilePane(String tabId) {
    if (tabId == null || !tabId.startsWith("file:")) {
      return null;
    }
    return panes.get(tabId) instanceof FilePane file && file.isDirty() ? file : null;
  }

  /**
   * 关闭前确认未保存修改：保存并关闭 / 不保存 / 取消。
   *
   * @param tabId   文件页签 id
   * @param proceed 该页签成功关闭后的后续动作（批量关闭时继续下一个）
   */
  private void confirmCloseDirtyFile(String tabId, Runnable proceed) {
    FilePane pane = dirtyFilePane(tabId);
    if (pane == null) {
      if (closeApproved(tabId)) {
        proceed.run();
      }
      return;
    }
    String path = tabId.substring("file:".length());
    String name = fileNameOf(path);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_FILE_UNSAVED_TITLE),
        I18n.get(I18nKeys.UI_FILE_UNSAVED_BODY, name))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.WARN);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton discard = FButton.of(I18n.get(I18nKeys.UI_FILE_UNSAVED_DISCARD));
    discard.setOnAction(event -> {
      dialog.hide();
      if (closeApproved(tabId)) {
        proceed.run();
      }
    });
    FButton save = FButton.of(I18n.get(I18nKeys.UI_FILE_UNSAVED_SAVE), FButton.Variant.PRIMARY);
    save.setOnAction(event -> {
      dialog.hide();
      saveFileTab(path, pane, saved -> {
        if (!saved || closed) {
          return;
        }
        if (tabBar.item(tabId) == null) {
          proceed.run();
          return;
        }
        if (dirtyFilePane(tabId) != null) {
          // 写盘期间用户又改了内容（新改动尚未落盘），重新确认，不能关掉丢字。
          confirmCloseDirtyFile(tabId, proceed);
          return;
        }
        if (closeApproved(tabId)) {
          proceed.run();
        }
      });
    });
    dialog.addAction(cancel);
    dialog.addAction(discard);
    dialog.addAction(save);
    dialog.show(overlay);
  }

  /**
   * 用户确认后关闭单个页签：绕过脏检查，但仍走统一关闭回调完成清理。
   *
   * @param tabId 页签 id
   * @return true 表示已关闭
   */
  private boolean closeApproved(String tabId) {
    if (tabId == null || tabBar.item(tabId) == null) {
      return false;
    }
    approvedCloseTabIds.add(tabId);
    boolean closed = tabBar.removeTab(tabId);
    if (!closed) {
      approvedCloseTabIds.remove(tabId);
    }
    return closed;
  }

  /**
   * 依次关闭一组页签；遇到脏文件先询问，取消或保存失败则停住，后续页签保持打开。
   *
   * @param ids   页签 id 快照
   * @param index 当前处理下标
   */
  private void requestCloseTabs(List<String> ids, int index) {
    int cursor = index;
    while (cursor < ids.size()) {
      String id = ids.get(cursor++);
      if (tabBar.item(id) == null) {
        continue;
      }
      if (dirtyFilePane(id) != null) {
        int next = cursor;
        confirmCloseDirtyFile(id, () -> requestCloseTabs(ids, next));
        return;
      }
      if (!closeApproved(id)) {
        return;
      }
    }
  }

  /**
   * 设置抽屉最大化：最大化时隐藏页签栏与内容宿主，抽屉撑满中央区；还原后回到中央区底部。
   *
   * @param maximized true 表示最大化
   */
  void setDrawerMaximized(boolean maximized) {
    if (drawerMaximized == maximized) {
      return;
    }
    drawerMaximized = maximized;
    if (maximized) {
      if (drawer.isCollapsed()) {
        drawer.setCollapsed(false);
      }
      drawerHeightBeforeMaximize = drawer.drawerHeight();
      drawer.setFilled(true);
      if (centerPaneWrap != null) {
        centerPaneWrap.setVisible(false);
        centerPaneWrap.setManaged(false);
      }
      tabBar.visibleProperty().unbind();
      tabBar.managedProperty().unbind();
      tabBar.setVisible(false);
      tabBar.setManaged(false);
    } else {
      tabBar.visibleProperty().bind(tabBar.emptyProperty().not());
      tabBar.managedProperty().bind(tabBar.visibleProperty());
      if (centerPaneWrap != null) {
        centerPaneWrap.setVisible(true);
        centerPaneWrap.setManaged(true);
      }
      drawer.setFilled(false);
      double restore = drawerHeightBeforeMaximize > 0 ? drawerHeightBeforeMaximize : 200;
      drawer.setDrawerHeight(restore, restore);
      drawerHeightBeforeMaximize = 0;
    }
    updateDrawerMaximizeButton();
    // 点击最大化 / 还原按钮会把焦点留在按钮上，Console 页签可见时把焦点交回控制台输入框。
    if (consoleDeck != null && !drawer.isCollapsed() && DRAWER_CONSOLE.equals(activeDrawer)) {
      consoleDeck.focusInput();
    }
  }

  /** 当前抽屉是否最大化（测试用）。 */
  boolean isDrawerMaximized() {
    return drawerMaximized;
  }

  /** 刷新最大化按钮的图标与提示文案（最大化 ↔ 还原）。 */
  private void updateDrawerMaximizeButton() {
    if (drawerMaximizeButton == null) {
      return;
    }
    String key = drawerMaximized ? I18nKeys.UI_DRAWER_RESTORE : I18nKeys.UI_DRAWER_MAXIMIZE;
    LucideIcon.Glyph glyph = drawerMaximized
        ? LucideIcon.Glyph.MINIMIZE_2 : LucideIcon.Glyph.MAXIMIZE_2;
    drawerMaximizeButton.icon(lucide(glyph, "fx-activity-icon"));
    drawerMaximizeButton.tooltip(I18n.get(key));
    drawerMaximizeButton.setAccessibleText(I18n.get(key));
  }

  /** 打开文件 / 会话等主区域页签前，若抽屉最大化则自动沉底回到底部停靠。 */
  private void sinkDrawerIfMaximized() {
    if (drawerMaximized) {
      setDrawerMaximized(false);
    }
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
    String path = tabFilePath(item.id());
    if (path != null && !path.isBlank()) {
      String name = fileNameOf(path);
      tabContextPopover.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_COPY_NAME), null,
          () -> FileActions.copy(name));
      Path absolute = resolveTabFilePath(path);
      if (absolute != null) {
        tabContextPopover.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_COPY_PATH), null,
            () -> FileActions.copy(absolute.toString()));
        if (WorkspacePanelView.isScriptFile(name) && Files.isRegularFile(absolute)) {
          tabContextPopover.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_RUN_IN_CONSOLE), null,
              () -> runScriptInternal(absolute));
          tabContextPopover.addItem(I18n.get(I18nKeys.UI_FILE_CONTEXT_RUN_EXTERNAL), null,
              () -> runScriptExternal(absolute));
        }
      }
      tabContextPopover.addSeparator();
    }
    tabContextPopover.addItem(I18n.get(I18nKeys.UI_COMMON_CLOSE), null,
        () -> tabBar.removeTab(item.id()));
    tabContextPopover.addItem(I18n.get(I18nKeys.UI_TAB_CLOSE_OTHERS), null,
        () -> closeOthers(item.id()));
    tabContextPopover.addItem(I18n.get(I18nKeys.UI_TAB_CLOSE_ALL), null, this::closeAllTabs);
    tabContextPopover.addSeparator();
    tabContextPopover.addItem(I18n.get(I18nKeys.UI_TAB_NEW_SESSION), null, this::newSession);
    javafx.scene.Node anchor = event.getSource() instanceof javafx.scene.Node node
        ? node : tabBar;
    tabContextPopover.showAt(anchor, event.getScreenX(), event.getScreenY());
  }

  /**
   * 页签 id → 工作区相对文件路径；非文件类页签（会话 / 设置等）返回 {@code null}。
   *
   * <p>支持文件预览页签（{@code file:}）、工作区 diff 页签（{@code diff:}）与提交 diff 页签
   * （{@code commit:<hash>:<path>}）。</p>
   *
   * @param id 页签 id
   * @return 相对文件路径；不是文件类页签时为 {@code null}
   */
  static String tabFilePath(String id) {
    if (id == null || id.isBlank()) {
      return null;
    }
    if (id.startsWith("file:") || id.startsWith("diff:")) {
      String path = id.substring(id.indexOf(':') + 1);
      return path.isBlank() ? null : path;
    }
    if (id.startsWith("commit:")) {
      int separator = id.indexOf(':', "commit:".length());
      if (separator < 0 || separator + 1 >= id.length()) {
        return null;
      }
      String path = id.substring(separator + 1);
      return path.isBlank() ? null : path;
    }
    return null;
  }

  /** 文件类页签路径 → 磁盘绝对路径；无工作区且路径本身不是绝对路径时返回 null。 */
  private Path resolveTabFilePath(String path) {
    Path resolved = resolveWorkspacePath(path);
    if (resolved != null) {
      return resolved;
    }
    try {
      Path direct = Path.of(path);
      return direct.isAbsolute() ? direct.normalize() : null;
    } catch (RuntimeException invalid) {
      return null;
    }
  }

  /**
   * 关闭其它页签。
   */
  private void closeOthers(String keepId) {
    List<String> ids = new ArrayList<>();
    for (FTabItem item : List.copyOf(tabBar.tabs())) {
      if (!item.id().equals(keepId)) {
        ids.add(item.id());
      }
    }
    if (tabBar.item(keepId) != null) {
      tabBar.select(keepId);
    }
    requestCloseTabs(ids, 0);
  }

  /** 关闭全部页签；逐个确认脏文件，取消后保留剩余页签。 */
  private void closeAllTabs() {
    List<String> ids = new ArrayList<>();
    for (FTabItem item : List.copyOf(tabBar.tabs())) {
      ids.add(item.id());
    }
    requestCloseTabs(ids, 0);
  }

  /**
   * 激活页签内容。
   */
  private void activateTab(String id) {
    if (id != null) {
      sinkDrawerIfMaximized();
    }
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
      // 从上次页签延迟恢复的会话：第一次激活时才连接 Agent。
      if (sessionController != null && sessionController.isDeferredRestore()) {
        sessionController.resumeDeferredRestore();
      }
    }
    // 会话页签激活时选当前会话；其它页签激活但会话页签仍存在时保留列表选中，
    // 只有「没有任何会话页签」才清空，避免列表出现无主的选中行。
    if (session != null) {
      sessionsView.select(openSessionId());
    } else if (sessionTabs.isEmpty()) {
      sessionsView.select(null);
    }
    scheduleTreeStateSave();
    updateStatus();
  }

  /** 真正新建上下文：新开一个会话页签，已打开的会话页签保持不动。 */
  void newSession() {
    AppLog.info(LogChannel.APP, "session_new_requested agent={0}", currentAgentName());
    openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        List.of(), SessionState.IDLE, currentAgentName());
  }

  /**
   * 分配会话页签 id：首个沿用 {@code session}，后续为 {@code session:2}、{@code session:3}…
   *
   * @return 未被占用的页签 id
   */
  private String nextSessionTabId() {
    if (!isSessionTabIdInUse(SESSION_TAB)) {
      return SESSION_TAB;
    }
    do {
      sessionTabSeq++;
    } while (isSessionTabIdInUse(SESSION_TAB + ":" + sessionTabSeq));
    return SESSION_TAB + ":" + sessionTabSeq;
  }

  /** 页签 id 是否仍被可见页签或后台会话占用（后台会话重开时沿用原 id）。 */
  private boolean isSessionTabIdInUse(String id) {
    return sessionTabs.containsKey(id) || backgroundSessions.containsKey(id);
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
    sinkDrawerIfMaximized();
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
    scheduleTreeStateSave();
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
    return wireSessionPane(tabId, pane, true);
  }

  /**
   * 给会话页接上回调与控制器，可选是否在构造期预加载 Agent。
   *
   * @param tabId        页签 id
   * @param pane         会话页
   * @param preloadAgent true 表示创建控制器时预加载默认 Agent；延迟恢复传 false
   * @return 页签登记信息
   */
  private SessionTab wireSessionPane(String tabId, SessionPane pane, boolean preloadAgent) {
    pane.setUserAlias(SettingsRuntime.current().ui().userAlias());
    pane.setOnErrorAction(kind -> {
      if (kind == com.fablecode.ui.conversation.ErrorActionKind.OPEN_LOGS) {
        openDrawer(DRAWER_LOGS);
      } else if (kind == com.fablecode.ui.conversation.ErrorActionKind.AUTH) {
        AgentAuthDialog.open(controllerOf(pane), overlay);
      }
    });
    pane.setOnApproval((request, option) -> {
    }, request -> {
    });
    // Composer 的 Manage agents 直接落到设置页 Agents 分区，不再留空菜单项。
    pane.setOnManageAgents(() -> openSettings(SettingsPane.PANE_AGENTS, "normal"));
    pane.setOnStateChanged(() -> {
      updateStatus();
      syncBackgroundSessionState(pane);
    });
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
      scheduleTreeStateSave();
    });
    SessionController controller = null;
    if (preview.isBlank()) {
      // 真实 Agent 目录、当前 Agent 名、工作目录必须注入，否则三个芯片只剩权限档位，
      // 控制器也会拿不到 Send / Stop / 审批所需的上下文。
      pane.setAgents(configuredAgents);
      pane.setAgentName(currentAgentName());
      controller = attachSessionController(pane, preloadAgent);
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
    return new SessionTab(tabId, pane, controller,
        projectRoot == null ? "" : projectRoot.toString());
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
    return attachSessionController(pane, true);
  }

  /**
   * 给会话页挂上生产控制器，可选是否在构造期预加载 Agent。
   *
   * @param pane         会话页
   * @param preloadAgent true 表示构造时预加载默认 Agent；延迟恢复传 false
   * @return 控制器；没有工作区时返回 {@code null}
   */
  private SessionController attachSessionController(SessionPane pane, boolean preloadAgent) {
    if (pane == null || projectRoot == null) {
      return null;
    }
    pane.setSessionCwd(projectRoot.toString());
    pane.setSessionDetails("", projectRoot.toString(), "");
    SessionController controller = new SessionController(pane, projectRoot, preloadAgent);
    // 会话 id 拿到后写索引：Started 带提示词（生成标题），每轮收尾刷新时间
    controller.setOnSessionActivity(this::onSessionActivity);
    // 模型 / 档位 / 权限模式的选择直接合并进 sessions.json 的会话记录。
    controller.setSelectionMemory(selectionMemory);
    controller.setOnNotice(this::onSessionNotice);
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
    SessionTab active = activeSessionTab();
    if (active == null) {
      return null;
    }
    String id = sessionIdOf(active);
    return id == null || id.isBlank() ? null : id;
  }

  /** 当前激活会话页签；当前页不是会话页时为 null。 */
  private SessionTab activeSessionTab() {
    if (sessionPane == null) {
      return null;
    }
    for (SessionTab tab : sessionTabs.values()) {
      if (tab.pane() == sessionPane) {
        return tab;
      }
    }
    return null;
  }

  /**
   * 页签对应的会话 id：优先页签展示 id，缺失时回退控制器记录的 transcript id。
   *
   * <p>登录 / 恢复过程中偶发的 Started 空 id 或配置重载不能把正在运行的会话从列表里
   * 摘掉，否则 stateOf 找不到页签、运行中的行会被刷成 Ready。</p>
   */
  private static String sessionIdOf(SessionTab tab) {
    if (tab == null || tab.pane() == null) {
      return "";
    }
    String id = tab.pane().sessionId();
    if (id != null && !id.isBlank()) {
      return id;
    }
    SessionController controller = tab.controller();
    String fallback = controller == null ? "" : controller.sessionId();
    return fallback == null ? "" : fallback;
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

  /** 会话页的当前 id：页签 id 为空时回退它所属控制器记录的会话 id。 */
  private String paneSessionId(SessionPane pane) {
    if (pane == null) {
      return "";
    }
    String id = pane.sessionId();
    if (id != null && !id.isBlank()) {
      return id;
    }
    for (SessionTab tab : sessionTabs.values()) {
      if (tab.pane() == pane) {
        return sessionIdOf(tab);
      }
    }
    for (SessionTab tab : backgroundSessions.values()) {
      if (tab.pane() == pane) {
        return sessionIdOf(tab);
      }
    }
    return "";
  }

  /**
   * 会话是否正在进行中：运行 / 等审批 / 等回答，或控制器仍有一轮在途。
   *
   * <p>历史恢复中的 CONNECTING 不算进行中：那只是回放，关页签应直接释放；
   * 只有真正跑着的回合才转入后台继续。</p>
   *
   * @param session 会话页签
   * @return true 表示需要保持运行
   */
  private static boolean isSessionInProgress(SessionTab session) {
    if (session == null || session.controller() == null) {
      return false;
    }
    SessionPane pane = session.pane();
    SessionState state = pane.state();
    if (state == SessionState.RUNNING || state == SessionState.WAITING
        || state == SessionState.WAITING_QUESTION) {
      return true;
    }
    return session.controller().isBusy() && !pane.isRestoring();
  }

  /**
   * 立即释放一个会话页：关闭控制器（落盘快照）、销毁页面、移除会话 id 映射并刷新列表状态。
   *
   * @param session 会话页签
   */
  private void disposeSession(SessionTab session) {
    if (session == null) {
      return;
    }
    String sessionId = session.pane().sessionId();
    if (session.controller() != null) {
      session.controller().close();
    }
    // 浮层在场景上挂了常驻过滤器，销毁页面前必须解除，否则 Scene 会留住整棵会话树。
    session.pane().dispose();
    sessionTabBySession.values().removeIf(session.id()::equals);
    if (!closed && sessionId != null && !sessionId.isBlank()) {
      // 页签关了且没有后台页接管：列表行立即回落 Ready，不能等下一次索引刷新或节流同步。
      sessionsView.updateState(sessionId, stateOf(sessionId));
    }
  }

  /**
   * 页状态变化时同步后台会话的延迟释放：仍进行中则取消释放，空闲后再进入宽限计时。
   *
   * @param pane 会话页
   */
  private void syncBackgroundSessionState(SessionPane pane) {
    if (closed || backgroundSessions.isEmpty()) {
      return;
    }
    for (SessionTab session : backgroundSessions.values()) {
      if (session.pane() == pane) {
        scheduleBackgroundRelease(session);
        return;
      }
    }
  }

  /**
   * 安排后台会话释放：进行中不释放；进入空闲 / 失败后延迟检查，宽限期内重新运行则取消。
   *
   * @param session 后台会话
   */
  private void scheduleBackgroundRelease(SessionTab session) {
    if (closed || session == null || backgroundSessions.get(session.id()) != session) {
      return;
    }
    if (isSessionInProgress(session)) {
      cancelBackgroundRelease(session.id());
      return;
    }
    if (backgroundReleases.containsKey(session.id())) {
      return;
    }
    String tabId = session.id();
    javafx.animation.PauseTransition delay =
        new javafx.animation.PauseTransition(BACKGROUND_RELEASE_DELAY);
    delay.setOnFinished(event -> {
      backgroundReleases.remove(tabId);
      SessionTab current = backgroundSessions.get(tabId);
      if (current != null && !isSessionInProgress(current)) {
        releaseBackgroundSession(tabId);
      }
    });
    backgroundReleases.put(tabId, delay);
    delay.playFromStart();
  }

  /** 取消指定后台页签的延迟释放定时器。 */
  private void cancelBackgroundRelease(String tabId) {
    if (tabId == null) {
      return;
    }
    javafx.animation.PauseTransition pending = backgroundReleases.remove(tabId);
    if (pending != null) {
      pending.stop();
    }
  }

  /**
   * 释放一个后台会话（切工作区 / 删除 / 运行结束后的延迟释放 / 应用退出）。
   *
   * @param tabId 页签 id
   */
  private void releaseBackgroundSession(String tabId) {
    if (tabId == null) {
      return;
    }
    cancelBackgroundRelease(tabId);
    SessionTab session = backgroundSessions.remove(tabId);
    if (session != null) {
      disposeSession(session);
    }
  }

  /**
   * 把后台运行中的会话重新挂回页签栏，复用原有页面与控制器。
   *
   * @param session 后台会话
   * @param title   列表里的最新标题
   * @return 会话页
   */
  private SessionPane reattachBackgroundSession(SessionTab session, String title) {
    cancelBackgroundRelease(session.id());
    backgroundSessions.remove(session.id());
    SessionPane pane = session.pane();
    String nextTitle = title == null || title.isBlank() ? pane.sessionTitle() : title;
    pane.setSessionTitle(nextTitle);
    // 先登记再选中：选中触发的 activateTab 要能查到这一页对应的控制器。
    sessionTabs.put(session.id(), session);
    panes.put(session.id(), pane);
    String sessionId = pane.sessionId();
    if (sessionId != null && !sessionId.isBlank()) {
      sessionTabBySession.put(sessionId, session.id());
    }
    tabBar.addTab(FTabItem.of(session.id(), nextTitle,
        FIcon.of(LucideIcon.Glyph.MESSAGE, "fx-tab-icon")), true);
    tabBar.select(session.id());
    return pane;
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
   * 在外部运行脚本文件（新控制台窗口 / 系统默认程序）。
   *
   * @param path 树内相对路径
   */
  private void runWorkspaceScript(String path) {
    Path target = resolveWorkspacePath(path);
    if (target != null) {
      runScriptExternal(target);
    }
  }

  /**
   * 在抽屉 Console 内部运行脚本文件（自动展开 Console 并新开一个控制台会话）。
   *
   * @param path 树内相对路径
   */
  private void runWorkspaceScriptInternal(String path) {
    Path target = resolveWorkspacePath(path);
    if (target != null) {
      runScriptInternal(target);
    }
  }

  /** 外部运行脚本文件；失败给错误 notice。 */
  private void runScriptExternal(Path target) {
    if (target == null || !Files.isRegularFile(target)) {
      return;
    }
    if (!ScriptRunner.run(target)) {
      noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
          I18n.get(I18nKeys.UI_FILE_RUN_FAILED));
    }
  }

  /** 在抽屉控制台内部运行脚本文件：展开 Console，新开头会话执行并聚焦输入。 */
  private void runScriptInternal(Path target) {
    if (target == null || !Files.isRegularFile(target)) {
      return;
    }
    String command = ScriptRunner.internalCommand(target, System.getProperty("os.name", ""));
    if (command == null) {
      noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
          I18n.get(I18nKeys.UI_FILE_RUN_FAILED));
      return;
    }
    openDrawer(DRAWER_CONSOLE);
    consoleDeck.refreshWorkspace();
    consoleDeck.runInConsole(command);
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

  /**
   * 文件树粘贴（复制 / 剪切）：后台执行磁盘操作，回到应用线程反馈并刷新文件树。
   *
   * @param request 粘贴请求（源路径列表、目标目录、是否剪切）
   */
  private void pasteWorkspacePaths(FFileTree.PasteRequest request) {
    if (request == null || !preview.isBlank()) {
      return;
    }
    Path root = projectRoot;
    if (root == null) {
      return;
    }
    boolean cut = request.cut();
    List<String> sources = request.sources();
    String targetDir = request.targetDir();
    fileReadExecutor.execute(() -> {
      WorkspaceFileOps.Result result = cut
          ? workspaceService.movePaths(root, sources, targetDir)
          : workspaceService.copyPaths(root, sources, targetDir);
      Platform.runLater(() -> {
        if (closed || !root.equals(projectRoot)) {
          return;
        }
        applyPasteResult(result, cut, targetDir);
      });
    });
  }

  /**
   * 粘贴结果反馈：失败按原因给错误通知并保留剪贴板；成功静默（不弹应用内通知），
   * 只清剪切状态、展开目标目录、刷新工作区并在树中选中新落盘的条目。
   *
   * @param result    操作结果
   * @param cut       是否为剪切
   * @param targetDir 目标目录相对路径
   */
  private void applyPasteResult(WorkspaceFileOps.Result result, boolean cut, String targetDir) {
    if (!result.ok()) {
      noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
          fileOpErrorText(result.error()));
      return;
    }
    if (cut) {
      workspaceView.tree().clearClipboard();
    }
    if (targetDir != null && !targetDir.isBlank()) {
      workspaceView.tree().expanded(targetDir, true);
    }
    refreshWorkspace();
    if (!result.paths().isEmpty()) {
      workspaceView.tree().select(result.paths().get(0));
    }
  }

  /**
   * 请求重命名文件 / 文件夹：弹输入框预填当前名称，确认后在后台执行重命名。
   *
   * @param path 树内相对路径
   */
  private void renameWorkspacePath(String path) {
    if (path == null || path.isBlank() || !preview.isBlank()) {
      return;
    }
    Path root = projectRoot;
    if (root == null) {
      return;
    }
    String currentName = fileNameOf(path);
    if (currentName.isBlank()) {
      return;
    }
    FTextField field = new FTextField(currentName);
    field.setMaxWidth(Double.MAX_VALUE);
    field.setPromptText(I18n.get(I18nKeys.UI_FILE_RENAME_PROMPT));
    Label hint = new Label();
    hint.getStyleClass().add("fx-branch-note");
    hint.setWrapText(true);
    hint.setVisible(false);
    hint.setManaged(false);
    VBox content = new VBox(8, field, hint);

    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_FILE_RENAME_TITLE),
        I18n.get(I18nKeys.UI_FILE_RENAME_SUBTITLE, currentName))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT);
    dialog.setContent(content);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_FILE_RENAME_ACTION), FButton.Variant.PRIMARY);
    confirm.setDisable(true);
    field.textProperty().addListener((observable, oldValue, value) -> {
      String name = value == null ? "" : value.trim();
      boolean valid = WorkspaceFileOps.isValidName(name);
      boolean same = valid && name.equals(currentName);
      confirm.setDisable(!valid || same);
      String key = same ? I18nKeys.UI_FILE_RENAME_SAME : I18nKeys.UI_FILE_OP_INVALID_NAME;
      boolean showHint = !name.isEmpty() && (!valid || same);
      hint.setText(I18n.get(key));
      hint.setVisible(showHint);
      hint.setManaged(showHint);
    });
    field.setOnAction(event -> {
      if (!confirm.isDisabled()) {
        confirm.fire();
      }
    });
    confirm.setOnAction(event -> {
      String name = field.getText() == null ? "" : field.getText().trim();
      if (!WorkspaceFileOps.isValidName(name) || name.equals(currentName)) {
        return;
      }
      dialog.hide();
      if (java.util.Objects.equals(root, projectRoot)) {
        performRenameWorkspacePath(root, path, name);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(overlay);
    Platform.runLater(() -> {
      field.requestFocus();
      field.selectAll();
    });
  }

  /**
   * 后台执行重命名，回到应用线程反馈并刷新文件树。
   *
   * @param root    工作区根
   * @param path    源相对路径
   * @param newName 新名称
   */
  private void performRenameWorkspacePath(Path root, String path, String newName) {
    fileReadExecutor.execute(() -> {
      WorkspaceFileOps.Result result = workspaceService.renamePath(root, path, newName);
      Platform.runLater(() -> {
        if (closed || !root.equals(projectRoot)) {
          return;
        }
        applyRenameResult(result);
      });
    });
  }

  /**
   * 重命名结果反馈：失败按原因给错误通知；成功静默（不弹应用内通知），
   * 只刷新工作区并在树中选中新路径。
   *
   * @param result 操作结果
   */
  private void applyRenameResult(WorkspaceFileOps.Result result) {
    if (!result.ok()) {
      noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
          fileOpErrorText(result.error()));
      return;
    }
    refreshWorkspace();
    if (!result.paths().isEmpty()) {
      workspaceView.tree().select(result.paths().get(0));
    }
  }

  /**
   * 请求删除文件 / 文件夹：弹危险确认框（说明永久删除、不可撤销），确认后在后台执行删除。
   *
   * @param path 树内相对路径
   */
  private void confirmDeleteWorkspacePath(String path) {
    if (path == null || path.isBlank() || !preview.isBlank()) {
      return;
    }
    Path root = projectRoot;
    if (root == null) {
      return;
    }
    Path target = resolveWorkspacePath(path);
    if (target == null || !Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
      return;
    }
    String name = fileNameOf(path);
    boolean folder = Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_FILE_DELETE_TITLE, name),
        I18n.get(folder ? I18nKeys.UI_FILE_DELETE_FOLDER_BODY : I18nKeys.UI_FILE_DELETE_FILE_BODY, name))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(lucide(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_FILE_DELETE_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      if (java.util.Objects.equals(root, projectRoot)) {
        performDeleteWorkspacePath(root, path);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(overlay);
  }

  /**
   * 后台执行删除，回到应用线程反馈并刷新文件树。
   *
   * @param root 工作区根
   * @param path 源相对路径
   */
  private void performDeleteWorkspacePath(Path root, String path) {
    fileReadExecutor.execute(() -> {
      WorkspaceFileOps.Result result = workspaceService.deletePath(root, path);
      Platform.runLater(() -> {
        if (closed || !root.equals(projectRoot)) {
          return;
        }
        applyDeleteResult(result);
      });
    });
  }

  /**
   * 删除结果反馈：失败给错误通知；成功静默（不弹应用内通知），
   * 清理指向已删除条目的剪贴板与已打开的文件页签，刷新工作区。
   *
   * @param result 操作结果
   */
  private void applyDeleteResult(WorkspaceFileOps.Result result) {
    if (!result.ok()) {
      noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
          deleteErrorText(result.error()));
      return;
    }
    String deleted = result.paths().isEmpty() ? "" : result.paths().get(0);
    if (!deleted.isBlank()) {
      String prefix = deleted + "/";
      for (String clipboardPath : workspaceView.tree().clipboardPaths()) {
        if (clipboardPath.equals(deleted) || clipboardPath.startsWith(prefix)) {
          workspaceView.tree().clearClipboard();
          break;
        }
      }
      List<String> staleTabs = new ArrayList<>();
      for (FTabItem item : tabBar.tabs()) {
        if (!item.id().startsWith("file:")) {
          continue;
        }
        String tabPath = item.id().substring("file:".length());
        if (tabPath.equals(deleted) || tabPath.startsWith(prefix)) {
          staleTabs.add(item.id());
        }
      }
      for (String id : staleTabs) {
        // 文件已从磁盘删除：不存在可保存的内容，强制收掉旧页签，不再弹未保存确认。
        forceCloseTabIds.add(id);
        try {
          tabBar.removeTab(id);
        } finally {
          forceCloseTabIds.remove(id);
        }
      }
    }
    refreshWorkspace();
  }

  /** 删除失败原因 → 可读文案。 */
  private static String deleteErrorText(WorkspaceFileOps.Error error) {
    return switch (error) {
      case INVALID_SOURCE -> I18n.get(I18nKeys.UI_FILE_OP_INVALID_SOURCE);
      default -> I18n.get(I18nKeys.UI_FILE_DELETE_FAILED);
    };
  }

  /** 粘贴 / 重命名失败原因 → 可读文案。 */
  private static String fileOpErrorText(WorkspaceFileOps.Error error) {
    return switch (error) {
      case INVALID_SOURCE -> I18n.get(I18nKeys.UI_FILE_OP_INVALID_SOURCE);
      case INVALID_TARGET -> I18n.get(I18nKeys.UI_FILE_OP_INVALID_TARGET);
      case INTO_SELF -> I18n.get(I18nKeys.UI_FILE_OP_INTO_SELF);
      case INVALID_NAME -> I18n.get(I18nKeys.UI_FILE_OP_INVALID_NAME);
      case NAME_TAKEN -> I18n.get(I18nKeys.UI_FILE_OP_NAME_TAKEN);
      default -> I18n.get(I18nKeys.UI_FILE_OP_FAILED);
    };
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
  void openFileTab(String path) {
    openFileTab(path, true);
  }

  /**
   * 打开文件页签；恢复普通历史文件页签时传 {@code select=false}，避免异步加载完成后抢走
   * 已恢复的激活会话页签。
   *
   * @param path   相对路径
   * @param select 加载完成后是否激活该页签
   */
  private void openFileTab(String path, boolean select) {
    sinkDrawerIfMaximized();
    String id = "file:" + path;
    if (tabBar.item(id) != null) {
      if (select) {
        tabBar.select(id);
      }
      refreshOpenFileTabs();
      return;
    }
    if (!preview.isBlank()) {
      showFileTab(path, PreviewFixtures.filePreview(path), null, "", false, select);
      return;
    }
    if (workspace == null || projectRoot == null) {
      return;
    }
    if (WorkspaceService.isImageFile(path)) {
      openImageTab(path, select);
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
          showFileTab(path, file, null, "", false, select);
        }
      });
    });
  }

  /**
   * 后台读取并解码图片，回到应用线程打开图片页签。
   *
   * @param path 相对路径
   */
  private void openImageTab(String path, boolean select) {
    boolean modified = !gitMarks.getOrDefault(path.replace('\\', '/'), "").isBlank();
    Path root = projectRoot;
    fileReadExecutor.execute(() -> {
      Optional<ImageContent> content = workspaceService.readImage(root, path);
      if (content.isEmpty()) {
        return;
      }
      ImageContent data = content.get();
      ImageLoad load = decodeImageContent(data);
      WorkspaceService.ImageSignature signature =
          new WorkspaceService.ImageSignature(data.lastModified(), data.size());
      Platform.runLater(() -> {
        if (closed || !root.equals(projectRoot)) {
          return;
        }
        imageSignatures.put(path, signature);
        showImageTab(path, toImagePreview(data, modified), load.image(),
            resolveImageError(load), select);
      });
    });
  }

  /** 后台解码图片字节：超限 / 无法解码时返回对应错误 key。 */
  private static ImageLoad decodeImageContent(ImageContent data) {
    if (data.tooLarge()) {
      return new ImageLoad(null, I18nKeys.UI_FILE_IMAGE_TOO_LARGE);
    }
    if (data.bytes().length == 0) {
      return new ImageLoad(null, I18nKeys.UI_FILE_IMAGE_UNSUPPORTED);
    }
    byte[] bytes = data.bytes();
    Image image = null;
    // WebP 直接走 ImageIO 扩展解码，避免 JavaFX 原生解码器对 RIFF/WEBP 报错。
    // 其它格式先保持 JavaFX 原生解码；遇到不支持的 JPEG 变体 / 错扩展名文件再兜底到 ImageIO。
    if (!isWebp(bytes)) {
      image = decodeWithJavaFx(bytes);
    }
    if (image == null) {
      image = decodeWithImageIo(bytes);
    }
    return image == null
        ? new ImageLoad(null, I18nKeys.UI_FILE_IMAGE_UNSUPPORTED)
        : new ImageLoad(image, "");
  }

  /** 文件头是否为 RIFF....WEBP（扩展名可能被错误改成 .jpg）。 */
  private static boolean isWebp(byte[] bytes) {
    return bytes.length >= 12
        && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
        && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
  }

  /** JavaFX 原生图片解码。 */
  private static Image decodeWithJavaFx(byte[] bytes) {
    try {
      Image image = new Image(new ByteArrayInputStream(bytes), 0, 0, true, true, false);
      if (image.isError() || image.getWidth() <= 0 || image.getHeight() <= 0) {
        return null;
      }
      return image;
    } catch (RuntimeException e) {
      return null;
    }
  }

  /** ImageIO 解码兜底：覆盖 WebP、CMYK / 渐进式 JPEG 等 JavaFX 原生不支持的格式。 */
  private static Image decodeWithImageIo(byte[] bytes) {
    try {
      BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
      if (decoded == null || decoded.getWidth() <= 0 || decoded.getHeight() <= 0) {
        return null;
      }
      int width = decoded.getWidth();
      int height = decoded.getHeight();
      int[] pixels = decoded.getRGB(0, 0, width, height, null, 0, width);
      WritableImage image = new WritableImage(width, height);
      image.getPixelWriter().setPixels(0, 0, width, height,
          PixelFormat.getIntArgbInstance(), pixels, 0, width);
      return image;
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  /** 把解码结果的错误 key 转成当前语言文案；成功时为空串。 */
  private static String resolveImageError(ImageLoad load) {
    String key = load.errorKey();
    return key == null || key.isBlank() ? "" : I18n.get(key);
  }

  /** 图片解码结果：成功时 errorKey 为空，失败时 image 为 null。 */
  private record ImageLoad(Image image, String errorKey) { }

  /**
   * 后台重读所有已打开的文件页签：外部编辑、Agent 写文件、切换分支后让内容跟上磁盘。
   *
   * <p>只在 FX 线程调用；磁盘读取放到 {@code fileReadExecutor}，结果回到 FX 线程后按路径
   * 找回仍然存在的页签，通过 {@link FilePane#updateFile} 更新（内容没变不重建正文）。
   * 同一时刻只跑一轮，扫描期间触发的刷新合并成一次补刷。</p>
   */
  private void refreshOpenFileTabs() {
    if (closed || !preview.isBlank() || projectRoot == null) {
      return;
    }
    List<String> textPaths = new ArrayList<>();
    List<String> imagePaths = new ArrayList<>();
    for (String id : panes.keySet()) {
      if (!id.startsWith("file:")) {
        continue;
      }
      String path = id.substring("file:".length());
      if (panes.get(id) instanceof FilePane openFile && openFile.isDirty()) {
        continue;
      }
      if (WorkspaceService.isImageFile(path)) {
        imagePaths.add(path);
      } else {
        textPaths.add(path);
      }
    }
    if (textPaths.isEmpty() && imagePaths.isEmpty()) {
      return;
    }
    if (fileReloadRunning) {
      fileReloadPending = true;
      return;
    }
    fileReloadRunning = true;
    fileReloadPending = false;
    Path root = projectRoot;
    Map<String, Boolean> modified = new HashMap<>();
    for (String path : textPaths) {
      String key = path.replace('\\', '/');
      modified.put(path, !gitMarks.getOrDefault(key, "").isBlank());
    }
    for (String path : imagePaths) {
      String key = path.replace('\\', '/');
      modified.put(path, !gitMarks.getOrDefault(key, "").isBlank());
    }
    Map<String, WorkspaceService.ImageSignature> signatures = new HashMap<>(imageSignatures);
    fileReadExecutor.execute(() -> {
      Map<String, Optional<FileContent>> contents = new LinkedHashMap<>();
      for (String path : textPaths) {
        contents.put(path, workspaceService.readFile(root, path,
            modified.getOrDefault(path, false)));
      }
      Map<String, Optional<ImageRefresh>> images = new LinkedHashMap<>();
      for (String path : imagePaths) {
        images.put(path, reloadImage(root, path, signatures.get(path)));
      }
      Platform.runLater(() -> {
        fileReloadRunning = false;
        try {
          if (!closed && root.equals(projectRoot)) {
            for (Map.Entry<String, Optional<FileContent>> entry : contents.entrySet()) {
              applyReloadedFile(root, entry.getKey(), entry.getValue());
            }
            for (Map.Entry<String, Optional<ImageRefresh>> entry : images.entrySet()) {
              boolean isModified = modified.getOrDefault(entry.getKey(), false);
              applyReloadedImage(root, entry.getKey(), entry.getValue(), isModified);
            }
            updateStatus();
          }
        } finally {
          if (fileReloadPending) {
            fileReloadPending = false;
            refreshOpenFileTabs();
          }
        }
      });
    });
  }

  /**
   * 后台检查并重读一张已打开图片：签名未变、文件缺失时返回空，调用方据此跳过更新。
   *
   * @param root       工作区根
   * @param path       相对路径
   * @param known      上次成功读取时的磁盘签名；未知时为空
   * @return 图片有新内容 / 缺失时的刷新结果；未变化时为空
   */
  private Optional<ImageRefresh> reloadImage(Path root, String path,
      WorkspaceService.ImageSignature known) {
    Optional<WorkspaceService.ImageSignature> current =
        workspaceService.imageSignature(root, path);
    if (current.isEmpty()) {
      return Optional.of(ImageRefresh.absent());
    }
    if (known != null && known.equals(current.get())) {
      return Optional.empty();
    }
    Optional<ImageContent> content = workspaceService.readImage(root, path);
    if (content.isEmpty()) {
      return Optional.of(ImageRefresh.absent());
    }
    ImageContent data = content.get();
    ImageLoad load = decodeImageContent(data);
    WorkspaceService.ImageSignature signature =
        new WorkspaceService.ImageSignature(data.lastModified(), data.size());
    return Optional.of(new ImageRefresh(data, load, signature));
  }

  /**
   * 把一次重读结果写回对应图片页签。
   *
   * @param root     读取时的工作区根（用于丢弃切工作区后的旧结果）
   * @param path     相对路径
   * @param refresh  刷新结果；未变化时为空
   * @param modified 是否有未提交修改
   */
  private void applyReloadedImage(Path root, String path,
      Optional<ImageRefresh> refresh, boolean modified) {
    if (!root.equals(projectRoot) || refresh.isEmpty()) {
      return;
    }
    Node node = panes.get("file:" + path);
    if (!(node instanceof FilePane pane)) {
      return;
    }
    ImageRefresh result = refresh.get();
    if (result.missing()) {
      imageSignatures.remove(path);
      pane.updateImage(new WorkbenchModel.FilePreview(path, "Image", "", false, ""),
          null, I18n.get(I18nKeys.UI_FILE_MISSING));
      return;
    }
    imageSignatures.put(path, result.signature());
    pane.updateImage(toImagePreview(result.data(), modified), result.load().image(),
        resolveImageError(result.load()));
  }

  /** 图片页签刷新结果：data 为 null 表示文件已缺失。 */
  private record ImageRefresh(ImageContent data, ImageLoad load,
                              WorkspaceService.ImageSignature signature) {
    static ImageRefresh absent() {
      return new ImageRefresh(null, new ImageLoad(null, ""), null);
    }

    boolean missing() {
      return data == null;
    }
  }

  /**
   * 把一次重读结果写回对应文件页签。
   *
   * @param root    读取时的工作区根（用于丢弃切工作区后的旧结果）
   * @param path    相对路径
   * @param content 最新内容；文件已删除 / 不可读时为空
   */
  private void applyReloadedFile(Path root, String path, Optional<FileContent> content) {
    if (!root.equals(projectRoot)) {
      return;
    }
    Node node = panes.get("file:" + path);
    if (!(node instanceof FilePane pane)) {
      return;
    }
    if (pane.isDirty()) {
      return;
    }
    if (content.isPresent()) {
      FileContent latest = content.get();
      if (pane.updateFile(toPreview(latest))) {
        pane.setEditable(preview.isBlank() && !latest.binary() && !latest.truncated());
      }
      return;
    }
    WorkbenchModel.FilePreview previous = pane.preview();
    String missing = I18n.get(I18nKeys.UI_FILE_MISSING);
    if (previous == null || !missing.equals(previous.content())) {
      pane.updateFile(new WorkbenchModel.FilePreview(path,
          previous == null ? "Text" : previous.language(), missing, false, "", false));
      pane.setEditable(false);
    }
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
    return new WorkbenchModel.FilePreview(file.path(), file.language(), text, file.modified(),
        file.binary() ? "" : file.encoding(), !file.binary() && !file.truncated());
  }

  /**
   * 把图片元数据转成预览模型（图片正文不进入文本框，内容留空）。
   *
   * @param data     图片数据
   * @param modified 是否有未提交修改
   * @return 预览
   */
  private static WorkbenchModel.FilePreview toImagePreview(ImageContent data,
      boolean modified) {
    return new WorkbenchModel.FilePreview(data.path(), "Image", "", modified, "");
  }

  /**
   * 在应用线程创建只读代码页签。
   *
   * @param path 相对路径
   * @param file 预览；{@code null} 时忽略
   */
  private void showFileTab(String path, WorkbenchModel.FilePreview file) {
    showFileTab(path, file, null, "", false, true);
  }

  /**
   * 在应用线程创建图片页签。
   *
   * @param path         相对路径
   * @param file         预览元数据
   * @param image        已解码图片；加载失败时为 null
   * @param errorMessage 图片不可预览提示；成功时为空串
   */
  private void showImageTab(String path, WorkbenchModel.FilePreview file, Image image,
      String errorMessage, boolean select) {
    showFileTab(path, file, image, errorMessage, true, select);
  }

  /**
   * 在应用线程创建只读文件页签（文本或图片）。
   *
   * @param path         相对路径
   * @param file         预览；{@code null} 时忽略
   * @param image        图片；文本模式为 null
   * @param errorMessage 图片错误提示
   * @param imageMode    是否图片模式
   */
  private void showFileTab(String path, WorkbenchModel.FilePreview file, Image image,
      String errorMessage, boolean imageMode, boolean select) {
    if (file == null) {
      return;
    }
    sinkDrawerIfMaximized();
    String id = "file:" + path;
    if (tabBar.item(id) != null) {
      if (select) {
        tabBar.select(id);
      }
      return;
    }
    FilePane pane = new FilePane();
    pane.setKeyMatcher(KeyBindings.load()::matches);
    pane.setRoot(projectRoot);
    pane.setEditorLineHeight(SettingsRuntime.current().ui().editorFont().lineHeight());
    if (imageMode) {
      pane.setImage(file, image, errorMessage);
      pane.setEditable(false);
    } else {
      pane.setFile(file);
      pane.setEditable(preview.isBlank() && file.editable());
      pane.setOnSaveRequested(() -> saveFileTab(path, pane));
      pane.setOnDirtyChanged(dirty -> {
        if (closed || panes.get(id) != pane) {
          return;
        }
        updateFileTabTitle(path, pane);
        updateEncodingLabel(id);
      });
    }
    panes.put(id, pane);
    String title = path.substring(path.lastIndexOf('/') + 1);
    FTabItem item = FTabItem.of(id, title,
            FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
        .tooltip(path)
        .labelStyleClass(tabGitStyle(gitMarks.get(path)));
    tabBar.addTab(item, select);
    openFilePaths.add(path);
    // 恢复普通历史文件页签时不抢已恢复的会话页签；但若所有恢复完成后仍没有任何选中页签
    // （上次激活的是 diff / 设置等不持久化页签且无可恢复会话），第一个文件页签兜底激活，
    // 避免中央区停在「No tabs open」空态。
    if (!select && tabBar.selectedId() == null) {
      tabBar.select(id);
    }
    if (select && !pendingRestoreActive.isBlank() && pendingRestoreActive.equals(path)) {
      tabBar.select(id);
      pendingRestoreActive = "";
    }
    scheduleTreeStateSave();
  }

  /**
   * 刷新文本页签标题上的未保存标记（有改动时在文件名后加 {@code *}）。
   *
   * @param path 相对路径
   * @param pane 文件页签
   */
  private void updateFileTabTitle(String path, FilePane pane) {
    FTabItem item = tabBar.item("file:" + path);
    if (item == null) {
      return;
    }
    String title = path.substring(path.lastIndexOf('/') + 1);
    item.title(pane.isDirty() ? title + " *" : title);
  }

  /**
   * 后台保存当前文本页签，成功后回到应用线程清除脏状态并刷新工作区。
   *
   * @param path 相对路径
   * @param pane 文件页签
   */
  private void saveFileTab(String path, FilePane pane) {
    saveFileTab(path, pane, null);
  }

  /**
   * 后台保存文本页签，成功后按写盘快照清除脏状态、刷新标题与工作区，并回调保存结果。
   *
   * @param path     相对路径
   * @param pane     文件页签
   * @param onResult 保存结果回调（可为 null）；成功且页签仍打开时为 true
   */
  private void saveFileTab(String path, FilePane pane, java.util.function.Consumer<Boolean> onResult) {
    if (closed || !preview.isBlank() || projectRoot == null
        || !pane.isEditable() || !pane.isDirty()) {
      if (onResult != null) {
        onResult.accept(false);
      }
      return;
    }
    WorkbenchModel.FilePreview current = pane.preview();
    if (current == null) {
      if (onResult != null) {
        onResult.accept(false);
      }
      return;
    }
    Path root = projectRoot;
    String text = pane.editedText();
    String encoding = current.encoding();
    String id = "file:" + path;
    fileReadExecutor.execute(() -> {
      boolean saved = workspaceService.saveTextFile(root, path, text, encoding);
      Platform.runLater(() -> {
        if (closed) {
          if (onResult != null) {
            onResult.accept(false);
          }
          return;
        }
        if (!root.equals(projectRoot) || panes.get(id) != pane) {
          if (onResult != null) {
            onResult.accept(false);
          }
          return;
        }
        if (saved) {
          // 以写盘快照作为干净基线：保存期间输入的新内容不会被误清脏标记。
          pane.markSaved(text);
          updateFileTabTitle(path, pane);
          updateEncodingLabel(id);
          refreshWorkspace();
        } else {
          noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_FILE_ACTION_TITLE),
              I18n.get(I18nKeys.UI_FILE_SAVE_FAILED, fileNameOf(path)));
        }
        if (onResult != null) {
          onResult.accept(saved);
        }
      });
    });
  }

  /**
   * 打开只读 diff 页签：工作区（含已暂存）相对 HEAD 的改动。
   *
   * <p>同一文件只保留一个页签；未跟踪文件没有 git diff，改为读文件并合成「全部新增」。
   * 内容在后台线程读取，避免大仓库卡住 FX 线程。</p>
   *
   * @param path 文件相对路径
   */
  private void openDiffTab(String path) {
    sinkDrawerIfMaximized();
    String id = "diff:" + path;
    if (tabBar.item(id) != null) {
      tabBar.select(id);
      return;
    }
    if (!preview.isBlank()) {
      DiffPane pane = new DiffPane();
      pane.setKeyMatcher(KeyBindings.load()::matches);
      panes.put(id, pane);
      FTabItem item = FTabItem.of(id, I18n.get(I18nKeys.UI_GIT_DIFF_TAB, fileNameOf(path)),
              FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
          .tooltip(path);
      tabBar.addTab(item, true);
      pane.setDiff(PreviewFixtures.diffPreview(path), false, false, "");
      return;
    }
    if (workspace == null || projectRoot == null) {
      return;
    }
    DiffPane pane = new DiffPane();
    pane.setKeyMatcher(KeyBindings.load()::matches);
    pane.setOnHunkAction((action, hunkIndex) ->
        gitActions.requestHunkAction(path, action, hunkIndex));
    panes.put(id, pane);
    diffPanes.put(path, pane);
    FTabItem item = FTabItem.of(id, I18n.get(I18nKeys.UI_GIT_DIFF_TAB, fileNameOf(path)),
            FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
        .tooltip(path);
    tabBar.addTab(item, true);
    reloadDiff(path, pane);
  }

  /**
   * 打开提交详情：先把头部切过去，正文与文件清单在后台读。
   *
   * <p>提交是不可变对象，所以这里没有「刷新后重读」的问题；但结果回到应用线程时仍要确认
   * 面板还停在这条提交上——用户可能已经按 Esc 回列表、或切了工作区（DESIGN.md §12）。</p>
   *
   * @param commit 选中的提交
   */
  private void openCommitDetail(GitHistory.Commit commit) {
    if (commit == null) {
      return;
    }
    Path root = projectRoot;
    graphPane.showDetailLoading(commit);
    if (!preview.isBlank()) {
      graphPane.setDetail(PreviewFixtures.commitDetail(commit));
      return;
    }
    if (root == null) {
      graphPane.setDetail(CommitDetail.failed("no workspace"));
      return;
    }
    String hash = commit.hash();
    fileReadExecutor.execute(() -> {
      CommitDetail detail = workspaceService.readCommitDetail(root, hash);
      Platform.runLater(() -> {
        if (!closed && root.equals(projectRoot) && hash.equals(graphPane.currentHash())) {
          graphPane.setDetail(detail);
        }
      });
    });
  }

  /**
   * 打开某个提交内单个文件的只读 diff 页签（{@code commit:<hash>:<path>}）。
   *
   * <p>提交内容不会变，所以这类页签不像工作区 diff 那样登记进 {@link #diffPanes} 等待重读；
   * 同一个 hash + 路径只保留一个页签。</p>
   *
   * @param path 文件相对路径
   */
  private void openCommitDiffTab(String path) {
    sinkDrawerIfMaximized();
    String hash = graphPane.currentHash();
    if (path == null || path.isBlank() || hash.isBlank()) {
      return;
    }
    String id = "commit:" + hash + ":" + path;
    if (tabBar.item(id) != null) {
      tabBar.select(id);
      return;
    }
    DiffPane pane = new DiffPane();
    pane.setKeyMatcher(KeyBindings.load()::matches);
    pane.setEmptyMessage(I18n.get(I18nKeys.UI_GIT_COMMIT_DIFF_EMPTY));
    panes.put(id, pane);
    String shortHash = hash.length() > 7 ? hash.substring(0, 7) : hash;
    FTabItem item = FTabItem.of(id,
            I18n.get(I18nKeys.UI_GIT_COMMIT_DIFF_TAB, fileNameOf(path), shortHash),
            FIcon.of(WorkspacePanelView.fileGlyph(path), "fx-tab-icon"))
        .tooltip(path + " @ " + shortHash);
    tabBar.addTab(item, true);
    if (!preview.isBlank()) {
      pane.setDiff(PreviewFixtures.diffPreview(path), false, false, "");
      return;
    }
    Path root = projectRoot;
    if (root == null) {
      return;
    }
    fileReadExecutor.execute(() -> {
      GitService.DiffResult result = workspaceService.readCommitDiff(root, hash, path);
      Platform.runLater(() -> {
        if (!closed && root.equals(projectRoot) && panes.get(id) == pane) {
          pane.setDiff(result.text(), result.binary(), result.truncated(), result.error());
        }
      });
    });
  }

  /**
   * 重新读取一个 diff 页签的内容。
   *
   * @param path 文件相对路径
   * @param pane 目标面板
   */
  private void reloadDiff(String path, DiffPane pane) {
    Path root = projectRoot;
    if (root == null) {
      return;
    }
    boolean untracked = "U".equals(gitMarks.get(path));
    fileReadExecutor.execute(() -> {
      GitService.DiffResult result;
      if (untracked) {
        Optional<FileContent> content = workspaceService.readFile(root, path, false);
        if (content.isEmpty()) {
          result = new GitService.DiffResult("", false, false, "");
        } else {
          FileContent file = content.get();
          result = new GitService.DiffResult(
              DiffText.addedFile(path, file.content()), file.binary(), file.truncated(), "");
        }
      } else {
        result = workspaceService.readDiff(root, path);
      }
      GitService.DiffResult value = result;
      Platform.runLater(() -> {
        if (root.equals(projectRoot) && diffPanes.get(path) == pane) {
          pane.setDiff(value.text(), value.binary(), value.truncated(), value.error());
        }
      });
    });
  }

  /** Git 刷新后重载所有已打开的 diff 页签。 */
  private void reloadDiffTabs() {
    if (diffPanes.isEmpty()) {
      return;
    }
    for (Map.Entry<String, DiffPane> entry : List.copyOf(diffPanes.entrySet())) {
      reloadDiff(entry.getKey(), entry.getValue());
    }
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
    reloadDiffTabs();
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
    sinkDrawerIfMaximized();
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
        pane.setGitIdentitySaver(this::saveGitIdentity);
        pane.setCommandRunnerSaver(this::saveCommandRunner);
        pane.setFontSaver(this::saveFontSettings);
        pane.setEditorFontSaver(this::saveEditorFontSettings);
        pane.setUserAliasSaver(this::saveUserAliasSettings);
        pane.setConsoleSaver(this::saveConsoleSettings);
      }
      // 预览也要显示当前 Git 偏好（默认值），只是不写盘；只在新建时回填，
      // 与 Logging 一致，避免切走页签再回来把未保存草稿冲掉。
      pane.setGit(SettingsRuntime.current().git());
      pane.setCommandRunner(SettingsRuntime.current().commandRunner());
      pane.setFonts(SettingsRuntime.current().ui().fonts());
      pane.setEditorFont(SettingsRuntime.current().ui().editorFont());
      pane.setUserAlias(SettingsRuntime.current().ui().userAlias());
      pane.setConsole(SettingsRuntime.current().console());
      settingsPane = pane;
      panes.put(id, pane);
      // Git 身份读取要拉起多次 git 子进程（Windows 上约 300~500ms），不能同步堵在打开设置页的
      // 路径上。先让设置页立即弹出，身份快照在后台读取完成后回填（Git 分区通常还没点开）。
      SettingsPane targetPane = pane;
      if (previewMode) {
        pane.setGitIdentity(GitIdentity.empty(), false);
      } else {
        Path identityRoot = projectRoot;
        fileReadExecutor.execute(() -> {
          GitIdentity identity = GitIdentity.empty();
          boolean repo = false;
          try {
            repo = identityRoot != null && workspaceService.isRepository(identityRoot);
            identity = workspaceService.readIdentity(repo ? identityRoot : null);
          } catch (RuntimeException ignored) {
            // 读取失败保持空身份，不阻塞设置页展示
          }
          GitIdentity loadedIdentity = identity;
          boolean loadedRepo = repo;
          Platform.runLater(() -> {
            if (settingsPane == targetPane) {
              targetPane.setGitIdentity(loadedIdentity, loadedRepo);
            }
          });
        });
      }      tabBar.addTab(FTabItem.of(id, I18n.get(I18nKeys.ACTIVITY_SETTINGS),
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
    // 左侧入口顺序：会话在第一位，工作区在第二位；拖拽排序的持久化另行设计。
    leftBar.addItem(PANEL_SESSIONS, lucide(LucideIcon.Glyph.MESSAGE, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_SESSIONS));
    leftBar.addItem(PANEL_WORKSPACE, lucide(LucideIcon.Glyph.FOLDER, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_WORKSPACE));
    leftBar.addBottomToggleItem(ITEM_CONSOLE,
        lucide(LucideIcon.Glyph.SQUARE_TERMINAL, "fx-activity-icon"),
        I18n.get(I18nKeys.DRAWER_CONSOLE));
    leftBar.addBottomItem(ITEM_SETTINGS,
        lucide(LucideIcon.Glyph.SETTINGS, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_SETTINGS));
    leftBar.setOnSelected(id -> {
      if (syncingBar) {
        return;
      }
      if (ITEM_CONSOLE.equals(id)) {
        toggleConsoleDrawer();
        return;
      }
      if (ITEM_SETTINGS.equals(id)) {
        openSettings(SettingsPane.PANE_APPEARANCE, "normal");
        return;
      }
      toggleLeftPanel(id);
    });
    leftBar.setOnOrderChanged(order -> persistActivityOrder());

    rightBar.addItem(PANEL_GIT, lucide(LucideIcon.Glyph.GIT, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_GIT));
    rightBar.addItem(PANEL_GRAPH, lucide(LucideIcon.Glyph.GIT_COMMIT, "fx-activity-icon"),
        I18n.get(I18nKeys.ACTIVITY_GIT_GRAPH));
    rightBar.setOnSelected(id -> {
      // 程序化清空选中时不应再切换面板；用户点击才 toggle。
      if (syncingRightBar || id == null) {
        return;
      }
      // 用户手动开合：意图优先，取消「被挤掉」标记，窗口变宽后不再替他打开 / 关闭。
      rightAutoCollapsed = false;
      // 同一个面板再点一次 = 收起；点另一个 = 展开并换内容（共用同一个右栏）。
      if (id.equals(rightPanel.getUserData()) && !rightPanel.isCollapsed()) {
        rightPanel.setCollapsed(true);
        syncRightBarSelection();
        return;
      }
      showRightPanel(id);
    });
    rightBar.setOnOrderChanged(order -> persistActivityOrder());
    // 右侧图标是「面板开关」而不是「当前页签」：面板收起时必须同步清空高亮，
    // 否则会出现截图中「没有面板打开但 Git 仍选中」的假状态。
    rightPanel.collapsedProperty().addListener((obs, oldValue, collapsed) -> syncRightBarSelection());
    // 左侧同理：恢复布局时面板可能被直接收起，选中态不能残留。
    leftPanel.collapsedProperty().addListener((obs, oldValue, collapsed) ->
        setBarSelection(collapsed ? null : (String) leftPanel.getUserData()));
    syncRightBarSelection();
  }

  /**
   * 右侧活动栏选中态跟随右栏开合与当前面板（程序化设置，不触发 toggle）。
   */
  private void syncRightBarSelection() {
    syncingRightBar = true;
    try {
      Object current = rightPanel.getUserData();
      rightBar.select(rightPanel.isCollapsed() ? null
          : (current instanceof String id ? id : PANEL_GIT));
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
    workspaceView.setOnRunScript(this::runWorkspaceScript);
    workspaceView.setOnRunScriptInternal(this::runWorkspaceScriptInternal);
    workspaceView.setOnAttachToConversation(this::attachWorkspaceFile);
    workspaceView.setOnPaste(this::pasteWorkspacePaths);
    workspaceView.setOnRename(this::renameWorkspacePath);
    workspaceView.setOnDelete(this::confirmDeleteWorkspacePath);
    workspaceView.setOnAddToGitignore(path -> gitActions.requestAddToIgnore(List.of(path)));
    // 文件行拖到会话输入器：树里存的是相对路径，拖拽内容要绝对路径。
    workspaceView.tree().setPathResolver(this::resolveWorkspacePath);
    workspaceView.tree().setOnStateChanged(this::onTreeStateChanged);
    // 浅扫描只给顶层；展开目录时由后台线程补扫该目录的直接子项。
    workspaceView.tree().setDirectoryLoader(this::loadDirectoryEntries, workspaceExecutor);
    branchSwitcher.setOnBranchSelected(gitActions::requestBranchSwitch);
    // 远程分行：点它 = 检出（本地有同名分支就切过去，否则建跟踪分支）。
    branchSwitcher.setOnRemoteBranchSelected(gitActions::requestRemoteCheckout);
    // 分支行右键：删除（本地 / 远程各一套确认）与「把当前分支合并进来」。
    branchSwitcher.setOnBranchDelete(gitActions::requestBranchDelete);
    branchSwitcher.setOnBranchMerge(gitActions::requestBranchMerge);
    branchSwitcher.setOnBranchCompare(branch -> gitActions.requestCompareBranch(branch.name()));
    branchSwitcher.setOnBranchRename(gitActions::requestBranchRename);
    // 分支行右键「Create tag…」：目标为该分支指向的提交。
    branchSwitcher.setOnCreateTag(branch ->
        gitActions.requestCreateTag(branch.name(), branch.name()));
    // 分支浮层顶部的「新建分支」入口：名字输入与预检都在 gitActions 的对话框里。
    branchSwitcher.setOnCreateBranch(gitActions::requestBranchCreate);
    gitPanel.setOnOpen(this::openFileTab);
    gitPanel.setOnOpenDiff(this::openDiffTab);
    // 提交图：双击 / Enter 读提交详情；详情里双击文件打开该提交内的 diff 页签。
    graphPane.setOnActivate(this::openCommitDetail);
    graphPane.setOnOpenFile(this::openCommitDiffTab);
    // 提交行右键「Create tag…」：目标为该提交 hash。
    graphPane.setOnRequestCreateTag(commit ->
        gitActions.requestCreateTag(commit.hash(), commit.shortHash()));
    graphPane.setOnCherryPick(gitActions::requestCherryPick);
    graphPane.setOnRevert(gitActions::requestRevert);
    graphPane.setOnRequestReset(gitActions::requestReset);
    graphPane.setOnCreateBranchAt(gitActions::requestCreateBranchAt);
    graphPane.setOnCheckoutCommit(gitActions::requestCheckoutCommit);
    graphPane.setOnPathFilter(path -> {
      Path root = projectRoot;
      if (root == null || graphLoading) {
        return;
      }
      graphLoading = true;
      fileReadExecutor.execute(() -> {
        GitHistory.Snapshot read = workspaceService.readHistory(root,
            GitHistory.DEFAULT_LIMIT, path);
        Platform.runLater(() -> {
          graphLoading = false;
          if (!closed && root.equals(projectRoot)) {
            appliedGraph = read;
            graphPane.setHistory(read, false);
          }
        });
      });
    });
    // 文件行右键：Stage / Unstage 只改索引；回滚 / 删除未跟踪文件是破坏性动作，先确认再执行。
    gitPanel.setOnStage(gitActions::performStage);
    gitPanel.setOnUnstage(gitActions::performUnstage);
    gitPanel.setOnRollback(gitActions::requestRollback);
    gitPanel.setOnDeleteUntracked(gitActions::requestDeleteUntracked);
    gitPanel.setOnAddToIgnore(gitActions::requestAddToIgnore);
    // 提交区菜单：Amend last commit（确认式编辑窗）/ Undo last commit（确认后 soft 回退）。
    gitPanel.setOnRequestAmend(gitActions::requestAmendLastCommit);
    gitPanel.setOnRequestUndoCommit(gitActions::requestUndoLastCommit);
    // Stash 保存 / 列表 / Apply / Pop / Drop 与 Tag 行菜单动作。
    gitPanel.setOnRequestStash(gitActions::requestStash);
    gitPanel.setOnStashApply(gitActions::performStashApply);
    gitPanel.setOnStashPop(gitActions::performStashPop);
    gitPanel.setOnRequestStashDrop(gitActions::requestStashDrop);
    gitPanel.setOnTagPush(gitActions::requestPushTag);
    gitPanel.setOnRequestTagDelete(gitActions::requestDeleteTag);
    gitPanel.setOnRequestTagDeleteRemote(gitActions::requestDeleteRemoteTag);
    // 合并态横幅：放弃合并 / 标记冲突已解决 / 收尾提交。
    gitPanel.setOnAbortMerge(gitActions::requestAbortMerge);
    gitPanel.setOnMarkResolved(gitActions::requestMarkMergeResolved);
    gitPanel.setOnAcceptOurs(paths -> gitActions.requestAcceptMergeSide(paths, true));
    gitPanel.setOnAcceptTheirs(paths -> gitActions.requestAcceptMergeSide(paths, false));
    gitPanel.setOnContinueMerge(gitActions::requestContinueMerge);
    gitPanel.setOnSkipOperation(gitActions::requestSkipOperation);
    // 非仓库目录：从空状态卡片直接初始化一个仓库。
    gitPanel.setOnInitRepository(gitActions::requestInitRepository);
    sessionsView.setOnSelect(session -> {
      // 单击只选择，不改变当前会话页签或触发历史回放。
    });
    sessionsView.setOnCopySessionPath(session -> {
      if (session == null || session.id() == null || session.id().isBlank() || !preview.isBlank()) {
        return;
      }
      SessionTranscriptStore store = transcripts();
      Path path = store.snapshotPath(session.id());
      if (path != null) {
        FileActions.copy(path.toString());
      }
    });
    sessionsView.setOnRename(this::renameSession);
    sessionsView.setOnDelete(this::requestDeleteSession);
    sessionsView.setOnDeleteMany(this::requestDeleteSessions);
    sessionsView.setOnArchivedChanged(this::setSessionArchived);
    sessionsView.setOnArchivedChangedMany(this::setSessionsArchived);
    sessionsView.setOnOpen(this::openSessionFromList);

    leftPanel.setTitle(I18n.get(I18nKeys.WORKSPACE_TITLE));
    leftPanel.setContent(workspaceView);
    leftPanel.setUserData(PANEL_WORKSPACE);

    // 右栏不设标题行：面板由活动栏图标唯一标识，重复面板名没有信息量。
    // 头部左侧承载「分支 + 同步胶囊」，右侧只放 Refresh 与 More；Fetch/Pull/Push 收进同步胶囊菜单，
    // 避免 6 个图标把分支名挤成省略号。提交图面板复用同一个头部，只是换成「提交数 + 刷新」。
    rightPanel.setContent(gitPanel);
    rightPanel.setUserData(PANEL_GIT);
    Node branchSummary = gitPanel.branchSummary();
    javafx.scene.layout.HBox.setHgrow(branchSummary, javafx.scene.layout.Priority.ALWAYS);
    rightPanel.leading().getChildren().add(branchSummary);
    gitPanel.setOnCommit(message -> gitActions.performGitOperation("commit", message));
    gitPanel.syncButton().setOnAction(
        event -> gitSyncMenu.open(gitPanel.syncButton(), FPopover.Placement.BELOW));
    gitSyncMenu.onBeforeShow(this::rebuildGitSyncMenu);
    rebuildGitSyncMenu();
    gitRefreshTool = panelTool(LucideIcon.Glyph.REFRESH, I18n.get(I18nKeys.UI_GIT_REFRESH),
        this::refreshWorkspace);
    gitRefreshTool.setId("gitRefreshTool");
    gitMoreTool = panelTool(LucideIcon.Glyph.MORE, I18n.get(I18nKeys.UI_GIT_MORE),
        () -> gitMoreMenu.open(gitMoreTool, FPopover.Placement.BELOW));
    gitMoreTool.setId("gitMoreTool");
    // 不要再用 attach 绑同一个按钮：attach 会再加一个 ACTION 处理器，和 setOnAction 一起
    // 触发两次 toggle（展开后立刻收起），表现为点击 More 没反应。
    gitMoreMenu.onBeforeShow(this::rebuildGitMoreMenu);
    graphRefreshTool = panelTool(LucideIcon.Glyph.REFRESH, I18n.get(I18nKeys.UI_GIT_REFRESH),
        this::reloadGraph);
    // 头部工具缩到 24：给分支名与同步胶囊留出整行宽度。
    for (FButton tool : new FButton[] {gitRefreshTool, gitMoreTool, graphRefreshTool}) {
      tool.boxSize(24);
    }
    rightPanel.tools().getChildren().addAll(gitRefreshTool, gitMoreTool);
    rightPanel.setCollapsed(true);
  }

  /**
   * 切右面板：源码管理（Git）与提交图共用同一个右栏，只换内容、头部左侧与工具组。
   *
   * @param id {@link #PANEL_GIT} 或 {@link #PANEL_GRAPH}
   */
  void showRightPanel(String id) {
    if (PANEL_GRAPH.equals(id)) {
      Node leading = graphPane.headerLeading();
      javafx.scene.layout.HBox.setHgrow(leading, javafx.scene.layout.Priority.ALWAYS);
      rightPanel.leading().getChildren().setAll(leading);
      rightPanel.tools().getChildren().setAll(
          graphPane.filterTool(), graphPane.copyTool(), graphRefreshTool);
      rightPanel.setContent(graphPane);
      rightPanel.setUserData(PANEL_GRAPH);
    } else {
      Node summary = gitPanel.branchSummary();
      javafx.scene.layout.HBox.setHgrow(summary, javafx.scene.layout.Priority.ALWAYS);
      rightPanel.leading().getChildren().setAll(summary);
      rightPanel.tools().getChildren().setAll(gitRefreshTool, gitMoreTool);
      rightPanel.setContent(gitPanel);
      rightPanel.setUserData(PANEL_GIT);
    }
    rightPanel.setCollapsed(false);
    syncRightBarSelection();
    if (PANEL_GRAPH.equals(id)) {
      reloadGraph();
    }
  }

  /**
   * 读取（或重读）提交图数据。
   *
   * <p>面板没显示、没有工作区、预览模式都不读盘；结果回到应用线程时还要确认工作区与面板都没变，
   * 否则会把 A 项目的历史画到 B 项目的面板上。</p>
   */
  private void reloadGraph() {
    reloadGraph(true);
  }

  /**
   * 读取（或重读）提交图数据。
   *
   * <p>面板没显示、没有工作区、预览模式都不读盘；结果回到应用线程时还要确认工作区与面板都没变，
   * 否则会把 A 项目的历史画到 B 项目的面板上。</p>
   *
   * <p>自动轮询（{@code manual = false}）走静默模式：不写「加载中」、正在看提交详情时不打扰、
   * 数据与上一次完全一致时什么都不做。否则每 5 秒重建一次列表，选中行与滚动位置都会被顶回第一行。</p>
   *
   * @param manual 是否用户主动刷新（刷新按钮 / 切面板 / 切工作区）
   */
  private void reloadGraph(boolean manual) {
    Path root = projectRoot;
    if (!PANEL_GRAPH.equals(rightPanel.getUserData()) || rightPanel.isCollapsed()) {
      return;
    }
    if (!preview.isBlank()) {
      // 预览没有真实仓库：只有 git-graph 场景喂 fixture，其余场景明确显示「不是仓库」。
      graphPane.setHistory(PREVIEW_GIT_GRAPH.equals(preview)
          ? PreviewFixtures.gitHistory() : GitHistory.Snapshot.noRepository());
      return;
    }
    if (root == null) {
      appliedGraph = null;
      graphPane.setHistory(GitHistory.Snapshot.noRepository());
      return;
    }
    // 上一拍还没读完时：手动刷新（切分支 / 合并 / 切工作区 / 点刷新）不能丢，
    // 记下来等当前这次读完立刻按最新状态重读；5 秒定时轮询则跳过，避免慢仓库上排队。
    if (graphLoading) {
      if (manual) {
        graphReloadPendingManual = true;
      }
      return;
    }
    if (!manual && graphPane.detailVisible()) {
      // 用户正停在某条提交的详情里：轮询把他拽回列表是最难受的一种「自动刷新」。
      return;
    }
    graphReloadPendingManual = false;
    if (manual) {
      graphPane.setLoading();
    }
    graphLoading = true;
    fileReadExecutor.execute(() -> {
      GitHistory.Snapshot read;
      try {
        read = workspaceService.readHistory(root, GitHistory.DEFAULT_LIMIT);
      } catch (RuntimeException failure) {
        // 读盘异常也必须回调复位 graphLoading，否则之后所有刷新都会被当成「上一拍还没读完」。
        read = new GitHistory.Snapshot(GitHistory.State.ERROR, List.of(), false,
            failure.getMessage() == null ? failure.getClass().getSimpleName() : failure.getMessage());
      }
      final GitHistory.Snapshot snapshot = read;
      Platform.runLater(() -> {
        graphLoading = false;
        boolean pendingManual = graphReloadPendingManual;
        graphReloadPendingManual = false;
        if (pendingManual) {
          // 在飞的这次可能读于切分支 / 合并之前，丢掉旧快照，直接按当前仓库重读。
          reloadGraph(true);
          return;
        }
        if (closed || !root.equals(projectRoot)
            || !PANEL_GRAPH.equals(rightPanel.getUserData())) {
          return;
        }
        if (!manual && (graphPane.detailVisible() || sameHistory(snapshot, appliedGraph))) {
          return;
        }
        appliedGraph = snapshot;
        // 静默刷新按 hash 找回原来的选中行；手动刷新照旧回到第一行（数据刚变过，行号已不可信）。
        graphPane.setHistory(snapshot, !manual);
      });
    });
  }

  /**
   * 两份历史是否等价（5 秒轮询的去重口径）。
   *
   * <p>比状态、截断标记、错误文案与逐条 hash 及参考：仓库没动时列表节点一模一样，重建一次纯属白扔
   * 选中行与滚动位置。父提交、主题这类字段随 hash 一起变，不必单独比；但参考（分支 / 标签 /
   * 远端跟踪引用）会在不产生新提交时变化——push、fetch、建删分支、切换分支——必须一起比，
   * 否则提交图上的远端状态要等到下一条提交才刷新。</p>
   *
   * @param a 上一份
   * @param b 这一份
   * @return 等价返回 true
   */
  static boolean sameHistory(GitHistory.Snapshot a, GitHistory.Snapshot b) {
    if (a == b) {
      return true;
    }
    if (a == null || b == null) {
      return false;
    }
    if (a.state() != b.state() || a.truncated() != b.truncated()
        || !a.error().equals(b.error())
        || a.commits().size() != b.commits().size()) {
      return false;
    }
    for (int index = 0; index < a.commits().size(); index++) {
      GitHistory.Commit left = a.commits().get(index);
      GitHistory.Commit right = b.commits().get(index);
      if (!left.hash().equals(right.hash()) || !left.refs().equals(right.refs())) {
        return false;
      }
    }
    return true;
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
      leftPanel.setContent(sessionsView.hasSessions() ? sessionsView : SessionsPanelView.emptyState());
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
   * Git 工具按钮的可用性：任一 Git 操作执行期间全部禁用。
   *
   * <p>只禁用右栏 Git 工具按钮本身（面板内的 Commit 按钮由 {@code GitPanelView.setBusy}
   * 单独管），工作台其余部分保持可用——不禁用整个工作台、不加遮罩。</p>
   *
   * @param disabled true 表示禁用全部 Git 工具按钮
   */
  private void setGitToolsDisabled(boolean disabled) {
    for (FButton tool : List.of(gitRefreshTool, gitMoreTool)) {
      if (tool != null) {
        tool.setDisable(disabled);
      }
    }
  }

  /** 重建同步胶囊菜单：Fetch / Pull / Push（纯文字，无前置图标）。 */
  void rebuildGitSyncMenu() {
    gitSyncMenu.clear();
    gitSyncMenu.addItem(I18n.get(I18nKeys.UI_GIT_FETCH), null,
        () -> gitActions.performGitOperation("fetch", ""));
    gitSyncMenu.addItem(I18n.get(I18nKeys.UI_GIT_PULL), null,
        () -> gitActions.performGitOperation("pull", ""));
    gitSyncMenu.addItem(I18n.get(I18nKeys.UI_GIT_PUSH), null,
        () -> gitActions.performGitOperation("push", ""));
  }

  /** 同步胶囊菜单（回归测试用，包内可见）。 */
  FPopover gitSyncMenu() {
    return gitSyncMenu;
  }

  /** 重建 Git 头部 More 菜单。 */
  void rebuildGitMoreMenu() {
    gitMoreMenu.clear();
    gitMoreMenu.addItem(I18n.get(I18nKeys.UI_GIT_MORE_REMOTES), null,
        gitActions::requestManageRemotes);
    gitMoreMenu.addSeparator();
    gitMoreMenu.addItem(I18n.get(I18nKeys.UI_GIT_MORE_FORCE_PUSH), null,
        () -> gitActions.requestRemoteSync("force"));
    gitMoreMenu.addItem(I18n.get(I18nKeys.UI_GIT_MORE_UPSTREAM), null,
        () -> gitActions.requestRemoteSync("upstream"));
    gitMoreMenu.addSeparator();
    gitMoreMenu.addItem(I18n.get(I18nKeys.UI_GIT_MORE_REFLOG), null, gitActions::requestReflog);
  }

  /** 测试用：Git 头部 More 菜单。 */
  FPopover gitMoreMenu() {
    return gitMoreMenu;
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
   * 抽屉：Console + 日志两个页签（Console 在第一位，默认展开 Console）。
   */
  private void initDrawer() {
    drawer.addTab(DRAWER_CONSOLE, I18n.get(I18nKeys.DRAWER_CONSOLE),
        lucide(LucideIcon.Glyph.SQUARE_TERMINAL, "fx-drawer-tab-icon"));
    drawer.addTab(DRAWER_LOGS, I18n.get(I18nKeys.DRAWER_LOGS),
        lucide(LucideIcon.Glyph.SCROLL, "fx-drawer-tab-icon"));

    FButton maximize = FButton.iconOnly(
        lucide(LucideIcon.Glyph.MAXIMIZE_2, "fx-activity-icon"));
    maximize.getStyleClass().add("fx-drawer-maximize");
    maximize.tooltip(I18n.get(I18nKeys.UI_DRAWER_MAXIMIZE));
    maximize.setAccessibleText(I18n.get(I18nKeys.UI_DRAWER_MAXIMIZE));
    maximize.setOnAction(event -> setDrawerMaximized(!drawerMaximized));
    drawerMaximizeButton = maximize;

    FButton collapse = FButton.iconOnly(
        lucide(LucideIcon.Glyph.CHEVRON_DOWN, "fx-activity-icon"));
    collapse.tooltip(I18n.get(I18nKeys.UI_DRAWER_COLLAPSE));
    collapse.setOnAction(event -> drawer.setCollapsed(true));
    drawer.tools().getChildren().addAll(maximize, collapse);

    drawerPanes.put(DRAWER_LOGS, preview.isBlank()
        ? logsView.build(WorkbenchLogsView.realLogs())
        : drawerEmpty(I18n.get(I18nKeys.UI_LOG_EMPTY)));
    // Console 面板延迟到首次展开再构建：启动阶段不创建控制台节点 / 会话页签。
    drawer.setOnTabSelected(id -> {
      activeDrawer = id;
      if (drawer.isCollapsed()) {
        syncDrawerUi();
        return;
      }
      Node pane = drawerPane(id);
      if (pane != null) {
        drawer.setContent(pane);
      }
      syncDrawerUi();
      if (DRAWER_LOGS.equals(id) && logsView.following()) {
        logsView.scrollToEnd();
      }
      if (DRAWER_CONSOLE.equals(id)) {
        consoleDeck.refreshWorkspace();
        consoleDeck.focusInput();
      }
    });
    // 抽屉收起后 Logs 页签不再实时刷新：恢复回放的日志只进缓冲。
    drawer.collapsedProperty().addListener((obs, oldValue, value) -> syncDrawerUi());
    drawer.tabStrip().select(DRAWER_CONSOLE);
    drawer.setContent(null);
    drawer.setCollapsed(true);
  }

  /**
   * 取抽屉面板；Console 首次访问时才构建并缓存，日志面板沿用初始化时构建的节点。
   */
  private Node drawerPane(String id) {
    Node pane = drawerPanes.get(id);
    if (pane != null || !DRAWER_CONSOLE.equals(id)) {
      return pane;
    }
    Node built = consoleDeck.build();
    drawerPanes.put(id, built);
    return built;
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
    // 后台任务指示：常驻 12px 槽，空闲淡出占位，任务开始时淡入并旋转（HB 文档见 UI_DESIGN 状态栏）。
    statusTask = new StatusTaskIndicator();
    statusBar.setLeading(statusTask.node());

    // 右侧最右：通知收纳。打开时标记全部已读并重建历史列表。
    noticeButton = FButton.iconOnly(lucide(LucideIcon.Glyph.BELL, "fx-status-icon"));
    noticeButton.boxSize(20);
    noticeButton.getStyleClass().addAll("fx-status-btn", "fx-status-notice-btn");
    noticeDot = new Region();
    noticeDot.getStyleClass().add("fx-status-notice-dot");
    noticeDot.setMouseTransparent(true);
    noticeDot.setMinSize(6, 6);
    noticeDot.setPrefSize(6, 6);
    noticeDot.setMaxSize(6, 6);
    StackPane noticeSlot = new StackPane(noticeButton, noticeDot);
    noticeSlot.getStyleClass().add("fx-status-notice");
    noticeSlot.setAlignment(Pos.CENTER_LEFT);
    StackPane.setAlignment(noticeButton, Pos.CENTER_LEFT);
    StackPane.setAlignment(noticeDot, Pos.TOP_RIGHT);
    StackPane.setMargin(noticeDot, new Insets(1, 1, 0, 0));
    noticeSlot.setMinWidth(Region.USE_PREF_SIZE);
    noticeSlot.setMaxWidth(Region.USE_PREF_SIZE);

    noticePopover = new FPopover().width(340).group("status-notices");
    noticePopover.onBeforeShow(() -> {
      noticeCenter.markAllRead();
      rebuildNoticePopover();
    });
    noticePopover.attach(noticeButton, FPopover.Placement.ABOVE);

    // 只读标记位于最左：打开任何文件页签先明确当前预览不可编辑；非文件页签隐藏。
    readonlyLabel = new Label(I18n.get(I18nKeys.UI_STATUS_READONLY));
    readonlyLabel.getStyleClass().add("fx-status-readonly");
    readonlyLabel.setMinWidth(Region.USE_PREF_SIZE);
    readonlyLabel.setVisible(false);
    readonlyLabel.setManaged(false);

    // 编码标签位于通知按钮左侧；文件页签激活时由 updateStatus() 刷新，无文件 / 二进制时隐藏。
    encodingLabel = new Label();
    encodingLabel.getStyleClass().add("fx-status-encoding");
    encodingLabel.setTooltip(new Tooltip(I18n.get(I18nKeys.UI_STATUS_ENCODING)));
    encodingLabel.setMinWidth(Region.USE_PREF_SIZE);
    encodingLabel.setVisible(false);
    encodingLabel.setManaged(false);

    // 右侧：只读标记、编码标签在前，通知收纳固定在最右（与窗口右边缘保持对称留白）。
    statusBar.addRight(readonlyLabel, encodingLabel, noticeSlot);
    noticeCenter.setOnChanged(this::syncNoticeButton);
    syncNoticeButton();
    updateEncodingLabel(tabBar.selectedId());
  }

  /** 刷新通知收纳按钮的未读圆点与提示文案。 */
  private void syncNoticeButton() {
    if (noticeButton == null) {
      return;
    }
    int unread = noticeCenter.unreadCount();
    String label = I18n.get(I18nKeys.UI_STATUS_NOTIFICATIONS);
    if (unread > 0) {
      label = label + " \u00b7 " + unread;
    }
    noticeButton.tooltip(label);
    if (noticeDot != null) {
      noticeDot.setVisible(unread > 0);
    }
  }

  /** 重建通知收纳浮层内容。 */
  private void rebuildNoticePopover() {
    if (noticePopover == null) {
      return;
    }
    noticePopover.clear();
    noticePopover.addTitle(I18n.get(I18nKeys.UI_NOTICE_HISTORY_TITLE),
        lucide(LucideIcon.Glyph.BELL, "fx-notice-pop-title-icon"));
    List<FNoticeCenter.NoticeRecord> records = noticeCenter.history();
    if (records.isEmpty()) {
      Label empty = new Label(I18n.get(I18nKeys.UI_NOTICE_HISTORY_EMPTY));
      empty.getStyleClass().add("f-popover-empty");
      noticePopover.addNode(empty);
      return;
    }
    HBox clearRow = new HBox();
    clearRow.getStyleClass().add("fx-notice-clear-row");
    clearRow.setAlignment(Pos.CENTER_RIGHT);
    FButton clear = FButton.of(I18n.get(I18nKeys.UI_NOTICE_HISTORY_CLEAR), FButton.Variant.BARE);
    clear.getStyleClass().add("fx-notice-clear");
    clear.setOnAction(event -> {
      noticeCenter.clearHistory();
      noticePopover.hide();
    });
    clearRow.getChildren().add(clear);
    noticePopover.addNode(clearRow);

    VBox list = new VBox();
    list.getStyleClass().add("fx-notice-list");
    for (FNoticeCenter.NoticeRecord item : records) {
      list.getChildren().add(noticeRow(item));
    }
    noticePopover.addNode(list);
  }

  /** 一条通知收纳记录：级别点 + 标题 + 时间 + 正文。 */
  private Node noticeRow(FNoticeCenter.NoticeRecord item) {
    VBox row = new VBox(3);
    row.getStyleClass().add("fx-notice-item");
    HBox head = new HBox(6);
    head.getStyleClass().add("fx-notice-item-head");
    head.setAlignment(Pos.CENTER_LEFT);
    Region dot = new Region();
    dot.getStyleClass().addAll("fx-notice-item-dot", "fx-notice-item-dot-" + switch (item.level()) {
      case INFO -> "info";
      case SUCCESS -> "success";
      case WARNING -> "warning";
      case ERROR -> "error";
    });
    Label title = new Label(item.title().isBlank() ? item.message() : item.title());
    title.getStyleClass().add("fx-notice-item-title");
    title.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(title, Priority.ALWAYS);
    Label time = new Label(formatNoticeTime(item.at()));
    time.getStyleClass().add("fx-notice-item-time");
    head.getChildren().addAll(dot, title, time);
    row.getChildren().add(head);
    if (!item.message().isBlank() && !item.title().isBlank()) {
      Label body = new Label(item.message());
      body.getStyleClass().add("fx-notice-item-body");
      body.setWrapText(true);
      body.setMaxWidth(Double.MAX_VALUE);
      row.getChildren().add(body);
    }
    return row;
  }

  /** 通知时间：当天只显示时分，跨天补日期。 */
  private static String formatNoticeTime(Instant at) {
    java.time.ZonedDateTime time = at.atZone(java.time.ZoneId.systemDefault());
    java.time.ZonedDateTime now = java.time.ZonedDateTime.now();
    java.time.format.DateTimeFormatter format = java.time.format.DateTimeFormatter.ofPattern(
        time.toLocalDate().equals(now.toLocalDate()) ? "HH:mm" : "MM-dd HH:mm");
    return time.format(format);
  }

  /** 刷新状态栏当前文件编码标签与只读标记。 */
  private void updateEncodingLabel(String id) {
    if (encodingLabel == null) {
      return;
    }
    boolean fileTab = id != null && id.startsWith("file:");
    FilePane filePane = fileTab && panes.get(id) instanceof FilePane file ? file : null;
    String encoding = "";
    if (fileTab) {
      WorkbenchModel.FilePreview preview = filePane == null ? null : filePane.preview();
      encoding = preview == null ? "" : preview.encoding();
    }
    boolean show = encoding != null && !encoding.isBlank();
    encodingLabel.setText(show ? encoding : "");
    encodingLabel.setVisible(show);
    encodingLabel.setManaged(show);
    if (readonlyLabel != null) {
      // 可编辑的文本文件隐藏只读标记；图片 / 二进制 / 预览页签仍标记只读。
      boolean readonly = fileTab && (filePane == null || !filePane.isEditable());
      readonlyLabel.setVisible(readonly);
      readonlyLabel.setManaged(readonly);
    }
  }

  /**
   * 打开抽屉并切页签。
   */
  void openDrawer(String id) {
    activeDrawer = id;
    Node pane = drawerPane(id);
    if (!id.equals(drawer.tabStrip().selectedId())) {
      drawer.tabStrip().select(id);
    }
    if (pane != null
        && (drawer.body().getChildren().isEmpty()
            || drawer.body().getChildren().get(0) != pane)) {
      drawer.setContent(pane);
    }
    drawer.setCollapsed(false);
    if (DRAWER_CONSOLE.equals(id)) {
      consoleDeck.refreshWorkspace();
      consoleDeck.focusInput();
    }
    if (DRAWER_LOGS.equals(id) && logsView.following()) {
      logsView.scrollToEnd();
    }
    syncDrawerUi();
  }

  /** 左侧活动栏控制台开关：抽屉收起或停在 Logs 时打开 / 切到 Console，已在 Console 时收起。 */
  private void toggleConsoleDrawer() {
    if (!drawer.isCollapsed() && DRAWER_CONSOLE.equals(activeDrawer)) {
      drawer.setCollapsed(true);
    } else {
      openDrawer(DRAWER_CONSOLE);
    }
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
    // 品牌图标放最左：EXTENDED 标题栏没有系统图标位，这里就是窗口的身份标记。
    // 用矢量标记而不是 16px 位图：非整数 DPI 下位图会被插值放大，边缘发糊。
    Node brand = AppIcon.brandMark(16);
    brand.getStyleClass().add("fx-title-brand");
    box.add(brand, project, branchSwitcher);
    box.getStyleClass().add("fx-title-content");
    return box;
  }

  /**
   * 状态栏文案：后台任务优先，空闲时回退到当前上下文。
   */
  private void updateStatus() {
    // 编码标签跟随当前页签，不随后台任务文案切换而消失。
    updateEncodingLabel(tabBar.selectedId());
    // 后台任务优先：取最高优先级任务，多个任务时在文案后追加计数。
    BackgroundTasks.Task top = backgroundTasks.top();
    String connectKey = sessionConnectTaskKey();
    String taskKey = top == null ? null : top.labelKey();
    int taskPriority = top == null ? Integer.MAX_VALUE : top.priority();
    if (connectKey != null && BackgroundTasks.PRIORITY_SESSION_CONNECT < taskPriority) {
      taskKey = connectKey;
    }
    int taskCount = backgroundTasks.count() + (connectKey == null ? 0 : 1);
    if (statusTask != null) {
      // 会话恢复 / Agent 启动也算后台任务：同一分支统一控制指示器，任务结束自动淡出停转。
      statusTask.setActive(taskKey != null);
    }
    if (taskKey != null) {
      String label = I18n.get(taskKey);
      if (taskCount > 1) {
        label = label + " \u00b7 " + taskCount;
      }
      statusBar.setStatus(FStatusBar.Status.READY, label);
      return;
    }

    String id = tabBar.selectedId();
    if (id == null) {
      statusBar.setStatus(FStatusBar.Status.READY,
          I18n.get(projectRoot == null ? I18nKeys.STATUS_NO_PROJECT : I18nKeys.STATUS_READY));
      return;
    }
    if (id.startsWith("file:")) {
      // 文件页签没有顶部头部：仓库内路径与修改标记回到状态栏。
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
   * 接线托盘交互：点击图标 / 系统气泡回窗，右键菜单复用应用样式并可退出。
   *
   * <p>只在生产入口调用；预览 / 离屏截图不创建常驻托盘。</p>
   *
   * @param activate     回窗回调（FX 线程执行）
   * @param exit         退出回调（FX 线程执行）
   * @param menuStylesheets 主窗口样式表列表（托盘右键菜单透明窗口复用）
   */
  public void setWindowActions(Runnable activate, Runnable exit, List<String> menuStylesheets) {
    desktopNotifier.setMenuStylesheets(menuStylesheets);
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

  /** 测试用：应用内通知中心（含历史收纳）。 */
  FNoticeCenter noticeCenter() {
    return noticeCenter;
  }

  /** 状态栏后台任务指示（回归用；状态栏未初始化时为 null）。 */
  StatusTaskIndicator statusTask() {
    return statusTask;
  }

  /**
   * 应用退出：关闭真实会话服务（预览场景没有 controller，空操作）。
   */
  public void close() {
    closed = true;
    logsView.close();
    consoleDeck.close();
    workspaceRefreshTimer.stop();
    treeStateSaveDelay.stop();
    flushTreeState();
    workspaceRefreshGate.close();
    sessionRowSyncDelay.stop();
    pendingSessionRowSync.clear();
    // 后台运行的会话（页签已关但回合仍在跑）也要在退出时真正结束。
    for (javafx.animation.PauseTransition pending : List.copyOf(backgroundReleases.values())) {
      pending.stop();
    }
    backgroundReleases.clear();
    for (String tabId : List.copyOf(backgroundSessions.keySet())) {
      releaseBackgroundSession(tabId);
    }
    backgroundSessions.clear();
    forceCloseTabIds.clear();
    approvedCloseTabIds.clear();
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
    gitActions.close();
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
    leftBar.setTopOrder(layout.leftActivityOrder());
    rightBar.setTopOrder(layout.rightActivityOrder());
    showLeftPanel(PANEL_SESSIONS.equals(layout.leftPanel()) ? PANEL_SESSIONS : PANEL_WORKSPACE);
    leftPanel.setPanelWidth(layout.leftWidth());
    rightPanel.setPanelWidth(layout.rightWidth());
    leftPanel.setCollapsed(layout.leftCollapsed());
    // 恢复的是用户上次的选择：先清掉「被挤掉」标记，窗口变宽时不要擅自改回。
    rightAutoCollapsed = false;
    rightPanel.setCollapsed(layout.rightCollapsed());
    drawer.setDrawerHeight(layout.drawerHeight(), maxDrawerHeight());

    String tab = layout.drawerTab();
    if (!tab.equals(activeDrawer) && (DRAWER_CONSOLE.equals(tab) || drawerPanes.containsKey(tab))) {
      drawer.tabStrip().select(tab);
      if (!drawer.isCollapsed()) {
        Node pane = drawerPane(tab);
        if (pane != null) {
          drawer.setContent(pane);
        }
        if (DRAWER_CONSOLE.equals(tab)) {
          consoleDeck.refreshWorkspace();
        }
      }
    }
    consoleDeck.refreshWorkspace();
  }

  /**
   * 当前布局快照（退出时写入 settings.json）。
   *
   * @return 布局偏好
   */
  public AppSettings.Layout layoutSnapshot() {
    return new AppSettings.Layout(leftPanel.panelWidth(), rightPanel.panelWidth(),
        drawer.drawerHeight(), activeDrawer, String.valueOf(leftPanel.getUserData()),
        leftPanel.isCollapsed(), rightPanel.isCollapsed(),
        leftBar.topItemIds(), rightBar.topItemIds());
  }

  /**
   * 活动栏拖拽排序后立即异步保存布局；预览模式不写用户设置。
   */
  private void persistActivityOrder() {
    if (!preview.isBlank() || closed) {
      return;
    }
    AppSettings.Layout snapshot = layoutSnapshot();
    persistenceExecutor.execute(() ->
        SettingsRuntime.remember(SettingsRuntime.current().withLayout(snapshot)));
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
   * 生产启动入口：请求在首个工作区扫描完成后自动 fetch 一次。
   *
   * <p>只由 {@link com.fablecode.FxApp} 在真实启动时调用；预览 / 离屏截图与测试不调用。
   * 是否真正执行仍以当前偏好 {@code git.autoFetchOnStartup} 为准。</p>
   */
  public void scheduleStartupAutoFetch() {
    if (preview.isBlank() && !closed) {
      startupAutoFetchPending = true;
    }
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
    if (!preview.isBlank() || target == null || gitActions.branchSwitching()) {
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
    pendingRestoreSessions = List.of();
    pendingRestoreActiveSession = "";
    openFilePaths.clear();
    imageSignatures.clear();
    // 新工作区扫描与页签恢复完成前不落盘，避免关旧页签 / 补空页签把保存的页签覆盖掉。
    workspaceRestorePending = true;
    boolean hasSavedSessionTabs = treeStateStore != null
        && !treeStateStore.load(next.toString()).openSessions().isEmpty();
    projectRoot = next;
    AppLog.info(LogChannel.APP, "workspace_switched from={0} to={1}", previous, next);
    consoleDeck.refreshWorkspace();
    workspaceRefreshGate.switchRoot(next);
    workspace = null;
    workspaceView.setFiles(List.of());
    syncWorkspaceTools();
    // 会话跟工作区走：左栏列表只显示属于新工作区的会话，切完立刻重算一次。
    refreshSessionList();
    // 之前可能是「No folder open」空态：切换后立刻挂回文件树（扫描期间显示 Loading），
    // 不让旧空态一直留到后台扫描结束。
    if (PANEL_WORKSPACE.equals(leftPanel.getUserData())) {
      leftPanel.setContent(workspaceView);
    }
    Path name = next.getFileName();
    projectName.setText(name == null ? next.toString() : name.toString());
    // 切项目即收工：别的项目的会话页签在这里关掉，控制器随之 close()，正在跑的回合直接结束。
    // 没有工作区时建的页签（workspace 为空串）不算「别的项目」，留着并在下面绑定新目录。
    closeForeignSessionTabs(next);
    // 剩下的是本工作区的页签与无主的空页签：后续会话都要用新 cwd。
    for (Map.Entry<String, SessionTab> entry : sessionTabs.entrySet()) {
      SessionTab session = entry.getValue();
      if (session.controller() != null) {
        session.controller().rebind(next);
        sessionTabs.put(entry.getKey(), new SessionTab(entry.getKey(), session.pane(),
            session.controller(), next.toString()));
      } else if (session.pane() != null) {
        // 首次启动时没有工作区，页签只有界面、没有控制器；选中目录后必须补建，
        // 否则发送永久禁用、正文也一直停在 No folder open。
        SessionController controller = attachSessionController(session.pane());
        if (controller != null) {
          sessionTabs.put(entry.getKey(), new SessionTab(entry.getKey(), session.pane(),
              controller, next.toString()));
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
    if (sessionTabs.isEmpty() && !hasSavedSessionTabs) {
      openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
          List.of(), SessionState.IDLE, currentAgentName());
    }
    refreshWorkspace();
    // 工作区换了：提交图如果正开着，必须按新仓库重读；没开时 reloadGraph 自己会跳过。
    reloadGraph();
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
   * 关掉属于其它工作区的会话页签。
   *
   * <p>切换工作区就是换项目：旧项目的会话不再属于当前上下文，页签连同控制器一起收掉
   * （{@code SessionController.close()} 会结束本轮 Agent 进程，正在跑的回合直接停）。
   * 「没有工作区时建的页签」{@code workspace} 为空串，不算别的项目，留给调用方绑定新目录。</p>
   *
   * @param workspace 新工作区（已绝对化并规范化）
   */
  private void closeForeignSessionTabs(Path workspace) {
    if (workspace == null || tabBar == null) {
      return;
    }
    String root = workspace.toString();
    List<String> foreign = new ArrayList<>();
    for (Map.Entry<String, SessionTab> entry : sessionTabs.entrySet()) {
      String owner = entry.getValue().workspace();
      if (owner != null && !owner.isBlank() && !owner.equals(root)) {
        foreign.add(entry.getKey());
      }
    }
    for (String tabId : foreign) {
      // 切工作区必须真正收工：强制关闭，不允许转入后台继续跑旧项目的会话。
      forceCloseTabIds.add(tabId);
      try {
        tabBar.removeTab(tabId);
      } finally {
        forceCloseTabIds.remove(tabId);
      }
    }
    List<String> foreignBackground = new ArrayList<>();
    for (Map.Entry<String, SessionTab> entry : backgroundSessions.entrySet()) {
      String owner = entry.getValue().workspace();
      if (owner != null && !owner.isBlank() && !owner.equals(root)) {
        foreignBackground.add(entry.getKey());
      }
    }
    for (String tabId : foreignBackground) {
      releaseBackgroundSession(tabId);
    }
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
    String agentId = agentIdOf(recordedName);
    return agentId.isBlank()
        ? I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE)
        : agentNameForId(agentId, recordedName);
  }

  /**
   * 按配置 id 取当前显示名；显示名被修改后，已有会话与列表也跟随新名称。
   *
   * @param agentId  配置 id
   * @param fallback 找不到配置项时的回退值
   * @return 当前显示名
   */
  private String agentNameForId(String agentId, String fallback) {
    if (agentId == null || agentId.isBlank()) {
      return fallback == null ? "" : fallback;
    }
    return configuredAgents.stream()
        .filter(agent -> agent.enabled() && agent.id().equals(agentId))
        .map(Agent::name)
        .findFirst()
        .orElse(fallback == null ? "" : fallback);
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
    PreviewScene spec = PreviewScene.of(preview);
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
    // 输入器引用卡片：验证引用条、摘要截断与移除按钮。
    if ("composer-quote".equals(preview)) {
      sessionPane.previewQuotes(java.util.List.of(
          "Can you explain why java.exe writes the version banner to stderr and how to suppress it?",
          "第一行引用\n第二行引用"));
      sessionPane.input().setText(I18n.get(I18nKeys.UI_PREVIEW_COMPOSER_QUOTE_REPLY));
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
      rightAutoCollapsed = false;
      gitPanel.setSnapshot(spec.git());
      if (spec.graph()) {
        showRightPanel(PANEL_GRAPH);
        if (spec.graphDetail()) {
          // 详情态：预览没有真实仓库，直接用第一条提交的 fixture 打开详情视图。
          openCommitDetail(PreviewFixtures.gitHistory().commits().get(0));
        }
      } else {
        rightPanel.setCollapsed(false);
        rightPanel.setContent(gitPanel);
        rightPanel.setUserData(PANEL_GIT);
        syncRightBarSelection();
      }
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
        if (currentId.isBlank() && controller != null) {
          // 延迟恢复页签尚未 selectAgent：按页签当前显示名反查配置 id，才能同步改名。
          currentId = agentIdOf(pane.agentName());
        }
        if (!currentId.isBlank() && isAgentUsable(currentId)) {
          // 只改了显示名：同步页签与恢复记录里的名称，不动正在运行的连接。
          String nextName = agentNameForId(currentId, pane.agentName());
          if (controller != null) {
            controller.refreshAgentDisplayName(nextName);
          } else {
            pane.setAgentName(nextName);
          }
        } else if (currentId.isBlank() || !isAgentUsable(currentId)) {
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
      SessionIndex.RecordResult outcome = sessionIndex.record(activity.sessionId(), title,
          activity.agentName(), projectRoot == null ? "" : projectRoot.toString(), activity.at(),
          // 仍然开着页签的会话不许被淘汰：那是用户手上正在用的会话。
          sessionTabBySession.keySet());
      SessionRecord updated = outcome.record();
      List<String> evicted = outcome.evicted();
      if (!evicted.isEmpty()) {
        // 超出上限被移出索引的会话，正文快照也一并清掉，别在 data/sessions 里留孤儿文件。
        for (String gone : evicted) {
          transcripts().delete(gone);
        }
        AppLog.info(LogChannel.APP, "session_index_evicted count={0} ids={1}",
            evicted.size(), evicted);
      }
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
        for (String gone : evicted) {
          sessionRecords.remove(gone);
          sessionSelections.remove(gone);
        }
        refreshSessionList(activity.sessionId());
        // 用户重命名过的标题不再被提示词覆盖：页签与列表都沿用记录里的手工标题。
        if (result == null || !result.customTitle()) {
          syncSessionTabTitle(activity.sessionId(), title);
        }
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
   * 从会话列表打开一行：已打开页签直接聚焦；后台运行中的会话接回原页签；否则正常恢复历史。
   *
   * @param session 列表行
   */
  void openSessionFromList(Session session) {
    if (session == null || session.id() == null || session.id().isBlank()) {
      return;
    }
    // 双击本身就是一次校对：行节点里可能缓存着上一次恢复期的 Connecting，
    // 先按当前页签真源落状态；没有页签则立即回落 Ready，不能被旧快照带进新页签。
    if (preview.isBlank()) {
      sessionsView.updateState(session.id(), stateOf(session.id()));
    }
    // 同一会话只保留一个页签：已打开时直接聚焦；后台运行中则原样接回，不打断正在跑的回合。
    String opened = sessionTabBySession.get(session.id());
    if (opened != null && tabBar.item(opened) != null) {
      // 若该页签本来就是选中页，tabBar.select 不会触发 selectedId 变化与 activateTab，
      // 必须先主动把最大化的抽屉沉底，否则主区域仍被隐藏，看起来像双击没反应。
      sinkDrawerIfMaximized();
      tabBar.select(opened);
      return;
    }
    if (opened != null) {
      SessionTab background = backgroundSessions.get(opened);
      if (background != null) {
        reattachBackgroundSession(background, session.title());
        return;
      }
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
    String displayAgent = agentId.isBlank()
        ? recordedAgent : agentNameForId(agentId, recordedAgent);
    boolean agentUnavailable = record != null
        && recordedAgent != null && !recordedAgent.isBlank() && agentId.isBlank();
    SessionPane pane = openSessionTab(session.title(), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        List.of(), stateOf(session.id()), agentUnavailable ? "" : displayAgent);
    SessionController controller = controllerOf(pane);
    if (preview.isBlank() && record != null && controller != null) {
      if (agentUnavailable) {
        // 记录里的 Agent 已被删除 / 禁用：只展示本地快照并要求用户手选，不用默认 Agent 顶替。
        controller.restoreUnavailable(record.id());
      } else {
        controller.restore(record.id(), agentId, displayAgent);
      }
    }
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
      tab = backgroundSessions.get(tabId);
    }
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
    String sessionId = paneSessionId(pane);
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
    if (!legacySnapshotRenameQueued && preview.isBlank()) {
      legacySnapshotRenameQueued = true;
      SessionTranscriptStore store = transcripts();
      persistenceExecutor.execute(store::migrateLegacyFileNames);
    }
    if (sessionIndex == null || !preview.isBlank()) {
      return;
    }
    // 工作区在读取期间可能已经切走：把当前的根捕获下来，连同记录一起交给后台线程过滤，
    // 避免「读盘时在 A、应用时已经在 B」的串味。
    Path root = projectRoot;
    // 读盘放到串行后台线程；连续刷新只应用最后一次结果，避免旧结果覆盖新顺序。
    long request = ++sessionListRequest;
    persistenceExecutor.execute(() -> {
      List<SessionRecord> records = sessionsOfWorkspace(sessionIndex.load(), root);
      Platform.runLater(() -> {
        if (!closed && request == sessionListRequest) {
          applySessionRecords(records, promoteId);
        }
      });
    });
  }

  /**
   * 只保留属于当前工作区的会话记录：会话跟工作区走，别人工作区的会话不进当前列表。
   *
   * <p>归属按索引里的 {@code cwd} 判断（绝对化 + 规范化后比较，Windows 上大小写不敏感）。
   * 没有打开工作区时，只显示还没有 {@code cwd} 的旧记录——它们本来就无处归属，
   * 一旦在某个工作区里重新活动就会被 {@link SessionRecord#adoptCwd(String)} 补上目录。</p>
   *
   * @param records   索引里的全部记录
   * @param workspace 当前工作区；null 表示没有打开工作区
   * @return 当前工作区可见的记录（保持入参顺序）
   */
  static List<SessionRecord> sessionsOfWorkspace(List<SessionRecord> records, Path workspace) {
    if (records == null || records.isEmpty()) {
      return List.of();
    }
    if (workspace == null) {
      List<SessionRecord> unscoped = new ArrayList<>();
      for (SessionRecord record : records) {
        if (record.cwd() == null || record.cwd().isBlank()) {
          unscoped.add(record);
        }
      }
      return List.copyOf(unscoped);
    }
    Path root = workspace.toAbsolutePath().normalize();
    List<SessionRecord> scoped = new ArrayList<>();
    for (SessionRecord record : records) {
      if (belongsToWorkspace(record.cwd(), root)) {
        scoped.add(record);
      }
    }
    return List.copyOf(scoped);
  }

  /**
   * 判断记录里的 cwd 是否就是该工作区。
   *
   * @param cwd       记录里的工作目录
   * @param workspace 已绝对化并规范化的当前工作区
   * @return 同一个目录为 {@code true}
   */
  static boolean belongsToWorkspace(String cwd, Path workspace) {
    if (cwd == null || cwd.isBlank() || workspace == null) {
      return false;
    }
    try {
      return Path.of(cwd).toAbsolutePath().normalize().equals(workspace);
    } catch (RuntimeException invalid) {
      // 非法路径（例如含 NUL）当作不属于任何工作区，不让一条坏记录影响整份列表。
      return false;
    }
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

  /** 在 FX 线程把索引记录合并进左栏列表（未归档与归档两段）。 */
  private void applySessionRecords(List<SessionRecord> records, String promoteId) {
    Instant now = Instant.now();
    Map<String, SessionRecord> loaded = new LinkedHashMap<>();
    for (SessionRecord record : records) loaded.put(record.id(), record);
    sessionOrder.clear();
    sessionOrder.addAll(orderSessionIds(loaded.values(), promoteId));
    List<Session> sessions = new ArrayList<>();
    List<Session> archivedSessions = new ArrayList<>();
    sessionRecords.clear();
    for (String id : sessionOrder) {
      SessionRecord record = loaded.get(id);
      if (record == null) continue;
      sessionRecords.put(record.id(), record);
      // 索引里已有的选择进入内存缓存；不覆盖刚写入但尚未落盘的新值。
      if (!record.selection().isBlank()) {
        sessionSelections.putIfAbsent(record.id(), record.selection());
      }
      Session session = new Session(record.id(),
          record.title().isBlank() ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : record.title(),
          sessionAgentLabel(record.agent()),
          SessionTimeFormat.relative(now, record.updatedAt()),
          stateOf(record.id()));
      (record.archived() ? archivedSessions : sessions).add(session);
    }
    AppLog.info(LogChannel.APP, "session_list_refreshed records={0} archived={1}",
        sessions.size(), archivedSessions.size());
    // 列表重建后重新落选中态：当前会话页签有真实 id 才选中，否则保持无选中。
    sessionsView.setSessions(sessions);
    sessionsView.setArchivedSessions(archivedSessions);
    sessionsView.select(openSessionId());
    if (PANEL_SESSIONS.equals(leftPanel.getUserData())) {
      leftPanel.setContent(sessionsView.hasSessions()
          ? sessionsView : SessionsPanelView.emptyState());
    }
  }

  /**
   * 会话列表里的运行态：当前打开的页签与关页签后仍在后台运行的会话都可能非 IDLE。
   *
   * @param id 会话 id
   * @return 状态；其它会话为 IDLE
   */
  private SessionState stateOf(String id) {
    if (id == null || id.isBlank()) {
      return SessionState.IDLE;
    }
    for (SessionTab tab : sessionTabs.values()) {
      if (id.equals(sessionIdOf(tab))) {
        return sessionTabState(tab);
      }
    }
    for (SessionTab tab : backgroundSessions.values()) {
      if (id.equals(sessionIdOf(tab))) {
        return sessionTabState(tab);
      }
    }
    return SessionState.IDLE;
  }

  /** 单个会话页签对外的列表状态（恢复回放期间 RUNNING 防御为 CONNECTING）。 */
  private static SessionState sessionTabState(SessionTab tab) {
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

  /** 主动触发一次工作区刷新（回归测试用）。 */
  void refreshWorkspaceForTest() {
    refreshWorkspace();
  }

  /** 指定路径已打开的文件页签（回归测试用）。 */
  FilePane openFilePaneForTest(String path) {
    return panes.get("file:" + path) instanceof FilePane file ? file : null;
  }

  /** 页签栏（回归测试用，用来触发关闭按钮 / 右键关闭同一条回调）。 */
  FTabBar tabBarForTest() {
    return tabBar;
  }

  /** 当前后台运行的会话数量（包内可见，供关闭页签保留运行态回归测试）。 */
  int backgroundSessionCountForTest() {
    return backgroundSessions.size();
  }

  /** 当前打开的会话页签数量（包内可见，供启动恢复回归测试）。 */
  int openSessionTabCountForTest() {
    return sessionTabs.size();
  }

  /** 指定会话的页签是否仍停在延迟恢复状态（尚未连接 Agent）。 */
  boolean sessionTabDeferredForTest(String sessionId) {
    String tabId = sessionTabBySession.get(sessionId);
    SessionTab tab = tabId == null ? null : sessionTabs.get(tabId);
    return tab != null && tab.controller() != null && tab.controller().isDeferredRestore();
  }

  /** 当前激活的会话页（包内可见，供回归测试）。 */
  SessionPane activeSessionPaneForTest() {
    return sessionPane;
  }

  /** 指定会话的列表实时状态（包内可见，供回归测试）。 */
  SessionState sessionStateForTest(String sessionId) {
    return stateOf(sessionId);
  }

  /**
   * 重命名会话：弹窗改本地标题，写入索引并锁住后续提示词覆盖。
   *
   * @param session 会话
   */
  private void renameSession(Session session) {
    if (session == null || session.id().isBlank() || !preview.isBlank() || sessionIndex == null) {
      return;
    }
    String current = session.title().isBlank()
        ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : session.title();
    FTextField field = new FTextField(current);
    field.setMaxWidth(Double.MAX_VALUE);
    VBox content = new VBox(8, field);

    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_SESSION_RENAME_TITLE),
        I18n.get(I18nKeys.UI_SESSION_RENAME_SUBTITLE))
        .size(FxDialog.Size.MEDIUM);
    dialog.setContent(content);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton save = FButton.of(I18n.get(I18nKeys.UI_SESSION_RENAME_SAVE), FButton.Variant.PRIMARY);
    save.setDisable(current.isBlank());
    field.textProperty().addListener((observable, oldValue, next) ->
        save.setDisable(next == null || next.isBlank()));
    field.setOnAction(event -> {
      if (!save.isDisabled()) {
        save.fire();
      }
    });
    save.setOnAction(event -> {
      String title = field.getText();
      if (title == null || title.isBlank()) {
        return;
      }
      dialog.hide();
      applySessionRename(session.id(), title);
    });
    dialog.addAction(cancel);
    dialog.addAction(save);
    dialog.show(overlay);
    Platform.runLater(() -> {
      field.requestFocus();
      field.selectAll();
    });
  }

  /**
   * 后台写入新标题，成功后就地更新列表行与页签标题。
   *
   * @param id    会话 id
   * @param title 新标题
   */
  private void applySessionRename(String id, String title) {
    persistenceExecutor.execute(() -> {
      SessionRecord updated = sessionIndex == null ? null : sessionIndex.rename(id, title);
      if (updated == null) {
        AppLog.warn(LogChannel.APP, "session_rename_failed id={0}", id);
        return;
      }
      AppLog.info(LogChannel.APP, "session_renamed id={0}", id);
      Platform.runLater(() -> {
        if (closed) {
          return;
        }
        sessionRecords.put(updated.id(), updated);
        sessionsView.update(updated.id(), new Session(updated.id(), updated.title(),
            sessionAgentLabel(updated.agent()),
            SessionTimeFormat.relative(Instant.now(), updated.updatedAt()), stateOf(updated.id())));
        syncSessionTabTitle(updated.id(), updated.title());
      });
    });
  }

  /**
   * 删除会话前确认：删除的是本地历史快照与列表记录，不是 Agent 侧会话。
   *
   * @param session 会话
   */
  private void requestDeleteSession(Session session) {
    if (session == null || session.id().isBlank() || !preview.isBlank() || sessionIndex == null) {
      return;
    }
    String title = session.title().isBlank()
        ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : session.title();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_SESSION_DELETE_TITLE),
        I18n.get(I18nKeys.UI_SESSION_DELETE_BODY, title))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(lucide(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_SESSION_DELETE_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      sessionsView.clearMultiSelection();
      deleteSession(session.id());
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(overlay);
  }

  /**
   * 多选删除确认：整批只确认一次，删除的是本地历史与列表记录，不动 Agent 侧会话。
   *
   * <p>确认框是异步的，这里始终返回 false，让面板在用户取消时保留多选高亮；
   * 用户确认后由本方法显式调用 {@link SessionsPanelView#clearMultiSelection()}。</p>
   *
   * @param sessions 选中的会话
   * @return 始终为 false（异步确认，由确认回调清空多选）
   */
  private boolean requestDeleteSessions(List<Session> sessions) {
    if (sessions == null || sessions.isEmpty() || !preview.isBlank() || sessionIndex == null) {
      return false;
    }
    List<Session> targets = new ArrayList<>();
    java.util.Set<String> seen = new java.util.HashSet<>();
    for (Session session : sessions) {
      if (session != null && session.id() != null && !session.id().isBlank()
          && seen.add(session.id())) {
        targets.add(session);
      }
    }
    if (targets.isEmpty()) {
      return false;
    }
    if (targets.size() == 1) {
      requestDeleteSession(targets.get(0));
      return false;
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_SESSION_DELETE_MANY_TITLE),
        I18n.get(I18nKeys.UI_SESSION_DELETE_MANY_BODY, targets.size()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(lucide(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_SESSION_DELETE_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      sessionsView.clearMultiSelection();
      deleteSessions(targets.stream().map(Session::id).toList());
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(overlay);
    return false;
  }

  /**
   * 删除会话：先关页签（关闭会回写一次快照），再删索引与本地快照，最后重建列表。
   *
   * @param id 会话 id
   */
  private void deleteSession(String id) {
    if (id == null || id.isBlank()) {
      return;
    }
    deleteSessions(List.of(id));
  }

  /**
   * 批量删除会话：一次后台任务删完索引与快照，再统一刷新会话列表。
   *
   * @param ids 会话 id 列表
   */
  private void deleteSessions(List<String> ids) {
    if (ids == null || ids.isEmpty() || sessionIndex == null) {
      return;
    }
    List<String> targets = new ArrayList<>();
    java.util.Set<String> seen = new java.util.HashSet<>();
    for (String id : ids) {
      if (id != null && !id.isBlank() && seen.add(id)) {
        targets.add(id);
      }
    }
    if (targets.isEmpty()) {
      return;
    }
    for (String id : targets) {
      closeSessionTabForDelete(id);
    }
    SessionTranscriptStore store = transcripts();
    persistenceExecutor.execute(() -> {
      for (String id : targets) {
        boolean indexRemoved = sessionIndex.delete(id);
        boolean snapshotRemoved = store.delete(id);
        AppLog.info(LogChannel.APP, "session_deleted id={0} index={1} snapshot={2}",
            id, indexRemoved, snapshotRemoved);
      }
      Platform.runLater(() -> {
        if (closed) {
          return;
        }
        for (String id : targets) {
          sessionRecords.remove(id);
          sessionSelections.remove(id);
          pendingSessionRowSync.remove(id);
        }
        refreshSessionList();
      });
    });
  }

  /** 删除前关闭该会话的页签或后台会话（在 FX 线程执行）。 */
  private void closeSessionTabForDelete(String id) {
    String tabId = sessionTabBySession.get(id);
    if (tabId == null) {
      return;
    }
    if (tabBar.item(tabId) != null) {
      // 删除会话必须真正终止 Agent，不能因为正在运行就转入后台。
      forceCloseTabIds.add(tabId);
      try {
        tabBar.removeTab(tabId);
      } finally {
        forceCloseTabIds.remove(tabId);
      }
    } else if (backgroundSessions.containsKey(tabId)) {
      releaseBackgroundSession(tabId);
    }
  }

  /**
   * 归档 / 取消归档：只改索引里的可见性标记，快照与页签都不动。
   *
   * @param session  会话
   * @param archived true 表示归档
   */
  private void setSessionArchived(Session session, boolean archived) {
    if (session == null || session.id().isBlank() || !preview.isBlank() || sessionIndex == null) {
      return;
    }
    String id = session.id();
    persistenceExecutor.execute(() -> {
      SessionRecord updated = sessionIndex.setArchived(id, archived);
      if (updated == null) {
        AppLog.warn(LogChannel.APP, "session_archive_failed id={0} archived={1}", id, archived);
        return;
      }
      AppLog.info(LogChannel.APP, "session_archived id={0} archived={1}", id, archived);
      Platform.runLater(() -> {
        if (closed) {
          return;
        }
        sessionRecords.put(updated.id(), updated);
        refreshSessionList();
      });
    });
  }

  /**
   * 批量归档 / 取消归档：一次读表写盘，完成后更新索引缓存并重建列表。
   *
   * @param sessions 选中的会话
   * @param archived true 表示归档
   */
  private void setSessionsArchived(List<Session> sessions, boolean archived) {
    if (sessions == null || sessions.isEmpty() || !preview.isBlank() || sessionIndex == null) {
      return;
    }
    List<String> ids = new ArrayList<>();
    java.util.Set<String> seen = new java.util.HashSet<>();
    for (Session session : sessions) {
      if (session != null && session.id() != null && !session.id().isBlank()
          && seen.add(session.id())) {
        ids.add(session.id());
      }
    }
    if (ids.isEmpty()) {
      return;
    }
    persistenceExecutor.execute(() -> {
      List<SessionRecord> updated = sessionIndex.setArchived(ids, archived);
      if (updated.isEmpty()) {
        AppLog.warn(LogChannel.APP, "session_archive_failed ids={0} archived={1}",
            ids.size(), archived);
        return;
      }
      AppLog.info(LogChannel.APP, "session_archived count={0} archived={1}",
          updated.size(), archived);
      Platform.runLater(() -> {
        if (closed) {
          return;
        }
        for (SessionRecord record : updated) {
          sessionRecords.put(record.id(), record);
        }
        refreshSessionList();
      });
    });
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

  /** 保存提交身份（Global + 当前仓库 Local）；返回空串表示成功。 */
  private String saveGitIdentity(SettingsGitPage.IdentityDraft draft) {
    Path root = projectRoot;
    GitService.SyncResult global = workspaceService.saveIdentity(root, true,
        draft.globalName(), draft.globalEmail());
    if (!global.ok()) {
      return identityFailure(global);
    }
    if (root != null && workspaceService.isRepository(root)) {
      GitService.SyncResult local = workspaceService.saveIdentity(root, false,
          draft.localName(), draft.localEmail());
      if (!local.ok()) {
        return identityFailure(local);
      }
    }
    return "";
  }

  /** 身份保存失败文案：专用 key 优先，否则带 Git 原文。 */
  private static String identityFailure(GitService.SyncResult result) {
    String key = result.messageKey();
    if (key != null && !key.isBlank()) {
      return I18n.get(key);
    }
    String detail = result.message() == null ? "" : result.message();
    return I18n.get(I18nKeys.UI_GIT_IDENTITY_SAVE_FAILED,
        detail.substring(0, Math.min(300, detail.length())));
  }

  /**
   * 保存会话字体：先落盘，再替换 Scene 末尾的字体样式表，已打开会话立即重排。
   *
   * @param fonts 新字体偏好
   * @return {@code false} 表示写盘失败
   */
  private boolean saveFontSettings(AppSettings.Fonts fonts) {
    AppSettings current = SettingsRuntime.current();
    AppSettings next = current.withUi(current.ui().withFonts(fonts));
    if (!SettingsRuntime.remember(next)) {
      return false;
    }
    SessionFontStyles.apply(getScene(), fonts);
    // 编辑器字体族为空时继承等宽字体族，因此会话等宽变化也要同步重算编辑器样式。
    EditorFontStyles.apply(getScene(), next.ui().editorFont(), fonts);
    return true;
  }

  /**
   * 保存文件编辑器字体：独立落盘并刷新样式表，只影响已打开的文件页签，不影响会话。
   *
   * @param editor 文件编辑器字体偏好
   * @return {@code false} 表示写盘失败
   */
  private boolean saveEditorFontSettings(AppSettings.EditorFont editor) {
    AppSettings current = SettingsRuntime.current();
    AppSettings next = current.withUi(current.ui().withEditorFont(editor));
    if (!SettingsRuntime.remember(next)) {
      return false;
    }
    EditorFontStyles.apply(getScene(), editor, next.ui().fonts());
    for (String id : panes.keySet()) {
      if (id.startsWith("file:") && panes.get(id) instanceof FilePane filePane) {
        filePane.setEditorLineHeight(editor.lineHeight());
      }
    }
    return true;
  }

  /**
   * 保存用户消息显示名：落盘后立即刷新所有已打开会话的消息身份行。
   *
   * @param alias 显示名；空串表示默认 You
   * @return {@code false} 表示写盘失败
   */
  private boolean saveUserAliasSettings(String alias) {
    AppSettings current = SettingsRuntime.current();
    AppSettings next = current.withUi(current.ui().withUserAlias(alias));
    if (!SettingsRuntime.remember(next)) {
      return false;
    }
    for (Node node : panes.values()) {
      if (node instanceof SessionPane sessionPane) {
        sessionPane.setUserAlias(next.ui().userAlias());
      }
    }
    return true;
  }

  /**
   * 保存控制台偏好：落盘后立即刷新已打开的控制台字体 / 字号，PowerShell 版本在新建控制台会话时生效。
   *
   * @param console 新偏好
   * @return {@code false} 表示写盘失败
   */
  private boolean saveConsoleSettings(AppSettings.Console console) {
    if (!SettingsRuntime.remember(SettingsRuntime.current().withConsole(console))) {
      return false;
    }
    consoleDeck.applySettings(console);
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
    if (closed || !preview.isBlank() || projectRoot == null
        || gitActions.branchSwitching()) return;
    if (!manual && !SettingsRuntime.current().git().enabled()) return;
    // 外部编辑、Agent 写入或切分支后，已打开的文件页签内容也要跟上磁盘最新状态。
    refreshOpenFileTabs();
    // 提交图独立于工作区扫描门禁：切分支、合并等操作后即使上一次目录扫描还没结束，
    // 也必须立刻按最新引用重读，否则图上的分支 / 合并结果会停在旧状态。
    reloadGraph(manual);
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
          if (snapshot != null && workspaceRefreshGate.accepts(ticket)
              && !gitActions.branchSwitching()) {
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
    boolean triggerStartupFetch = false;
    if (startupAutoFetchPending && previous == null) {
      startupAutoFetchPending = false;
      triggerStartupFetch = snapshot.available() && snapshot.git().available()
          && !snapshot.branch().isBlank()
          && Boolean.TRUE.equals(SettingsRuntime.current().git().autoFetchOnStartup());
    }
    if (snapshot.equals(previous)) return;
    workspace = snapshot;
    WorkbenchModel.GitSnapshot git = WorkspaceModelMapper.snapshot(snapshot);
    applyGitMarks(git);
    if (previous == null || !git.equals(WorkspaceModelMapper.snapshot(previous))) {
      gitPanel.setSnapshot(git);
      branchSwitcher.setSnapshot(git);
    }
    if (!snapshot.available()) {
      workspaceRestorePending = false;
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
      restoringLayoutTabs = true;
      try {
        restoreOpenFileTabs();
        restoreSessionTabs();
      } finally {
        restoringLayoutTabs = false;
      }
      workspaceRestorePending = false;
    }
    if (previous == null || !previous.branches().equals(snapshot.branches())
        || !previous.remoteBranches().equals(snapshot.remoteBranches())
        || !previous.branch().equals(snapshot.branch())) {
      branchSwitcher.setBranches(
          WorkspaceModelMapper.branches(snapshot.branches(), snapshot.remoteBranches(),
              snapshot.branch()));
    }
    if (PANEL_WORKSPACE.equals(leftPanel.getUserData())) {
      leftPanel.setContent(workspaceView);
    }
    syncWorkspaceTools();
    // 自动刷新不覆盖正在运行 / 等待审批 / 文件页签的状态文案。
    updateStatus();
    if (triggerStartupFetch) {
      gitActions.autoFetchOnStartup();
    }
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
    pendingRestoreSessions = state.openSessions();
    pendingRestoreActiveSession = state.activeSession();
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
        // 只有上次激活的文件页签才在异步加载完成后激活；普通文件页签不能抢走会话页签。
        openFileTab(path, path.equals(pendingRestoreActive));
      }
    }
    // 记住的激活页签若已不在磁盘上就放弃，避免停在错误页上。
    if (!existsInWorkspace(pendingRestoreActive)) {
      pendingRestoreActive = "";
    }
  }

  /**
   * 重开上次保存的会话页签：只恢复索引里仍存在且属于当前工作区的会话。
   *
   * <p>第一版只重建页签外壳并展示本地快照，不在这里连接 Agent；激活页签时由
   * {@link SessionController#resumeDeferredRestore()} 真正恢复连接。</p>
   */
  private void restoreSessionTabs() {
    List<String> ids = pendingRestoreSessions;
    pendingRestoreSessions = List.of();
    String activeSession = pendingRestoreActiveSession;
    pendingRestoreActiveSession = "";
    if (!preview.isBlank() || ids.isEmpty() || sessionIndex == null || projectRoot == null) {
      return;
    }
    Map<String, SessionRecord> records = new LinkedHashMap<>();
    for (SessionRecord record : sessionIndex.load()) {
      records.put(record.id(), record);
    }
    Path root = projectRoot.toAbsolutePath().normalize();
    List<String> restored = new ArrayList<>();
    for (String id : ids) {
      if (id == null || id.isBlank() || sessionTabBySession.containsKey(id)) {
        continue;
      }
      SessionRecord record = records.get(id);
      if (record == null || !belongsToWorkspace(record.cwd(), root)) {
        continue;
      }
      String recordedAgent = record.agent();
      String agentId = agentIdOf(recordedAgent);
      boolean unavailable = !recordedAgent.isBlank() && agentId.isBlank();
      restored.add(openDeferredSessionTab(record, agentId, unavailable));
    }
    if (!activeSession.isBlank()) {
      String activeTab = sessionTabBySession.get(activeSession);
      if (activeTab != null && restored.contains(activeTab)) {
        tabBar.select(activeTab);
        return;
      }
    }
    // 关闭时激活的是 diff / 设置等不持久化页签，或记录的激活会话已失效：
    // 至少要选中一个恢复出来的页签，不能让中央区停在「No tabs open」。
    if (tabBar.selectedId() == null && !restored.isEmpty()) {
      tabBar.select(restored.get(restored.size() - 1));
    }
  }

  /**
   * 创建一个延迟恢复的会话页签：只建界面与控制器外壳，不预加载 Agent、不选中。
   *
   * @param record           会话记录
   * @param agentId          Agent 配置 id；空串表示记录里没有可用 Agent
   * @param agentUnavailable Agent 是否已被删除 / 禁用
   * @return 新页签 id
   */
  private String openDeferredSessionTab(SessionRecord record, String agentId,
      boolean agentUnavailable) {
    String title = record.title().isBlank()
        ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : record.title();
    String tabId = nextSessionTabId();
    SessionPane pane = new SessionPane(title);
    pane.setKeyBindings(KeyBindings.load());
    SessionTab tab = wireSessionPane(tabId, pane, false);
    sessionTabs.put(tabId, tab);
    panes.put(tabId, pane);
    tabBar.addTab(FTabItem.of(tabId, title,
        FIcon.of(LucideIcon.Glyph.MESSAGE, "fx-tab-icon")), false);
    pane.setState(SessionState.IDLE);
    String displayAgent = agentUnavailable ? ""
        : (agentId.isBlank()
            ? (record.agent().isBlank() ? currentAgentName() : record.agent())
            : agentNameForId(agentId, record.agent()));
    pane.showEmpty(emptyState(I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        displayAgent.isBlank()
            ? I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY_NO_AGENT)
            : I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, displayAgent)));
    if (tab.controller() != null) {
      tab.controller().restoreDeferred(record.id(), agentId, displayAgent, agentUnavailable);
    }
    return tabId;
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
    // 一次批量替换：多个已展开目录只做一次可见行刷新，内容没变的目录直接跳过。
    workspaceView.tree().setChildren(children);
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
    if (restoringTreeState || restoringLayoutTabs || workspaceRestorePending
        || !preview.isBlank() || treeStateStore == null || projectRoot == null) {
      return;
    }
    treeStateSaveDelay.playFromStart();
  }

  /** 立即写盘：展开目录、选中文件、打开的文件 / 会话页签与激活页签。 */
  private void saveTreeState() {
    if (!preview.isBlank() || treeStateStore == null || projectRoot == null) {
      return;
    }
    treeStateSaveDelay.stop();
    String activeFile = "";
    String activeSession = "";
    String id = tabBar.selectedId();
    if (id != null && id.startsWith("file:")) {
      activeFile = id.substring("file:".length());
    } else if (id != null && sessionTabs.containsKey(id)) {
      String sessionId = sessionTabs.get(id).pane().sessionId();
      if (sessionId != null && !sessionId.isBlank()) {
        activeSession = sessionId;
      }
    }
    List<String> openSessions = new ArrayList<>();
    for (FTabItem item : tabBar.tabs()) {
      SessionTab tab = sessionTabs.get(item.id());
      if (tab == null) {
        continue;
      }
      String sessionId = tab.pane().sessionId();
      if (sessionId != null && !sessionId.isBlank() && !openSessions.contains(sessionId)) {
        openSessions.add(sessionId);
      }
    }
    treeStateStore.save(projectRoot.toString(), new WorkspaceTreeStateStore.State(
        workspaceView.tree().expandedPaths(),
        workspaceView.tree().selectedPath(),
        List.copyOf(openFilePaths),
        activeFile,
        openSessions,
        activeSession));
  }

  /** 退出 / 切换工作区前同步写一次，节流窗口内的改动不能丢。 */
  private void flushTreeState() {
    treeStateSaveDelay.stop();
    if (workspaceRestorePending) {
      return;
    }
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
    drawerPanes.put(DRAWER_LOGS, logsView.build(PreviewFixtures.logs()));
    drawer.setContent(drawerPane(activeDrawer));
  }

  /**
   * 同步 Logs 抽屉可见性：隐藏时不接实时增量，显示后补齐 / 重建。
   */
  private void syncDrawerUi() {
    boolean open = !drawer.isCollapsed();
    logsView.setVisible(open && DRAWER_LOGS.equals(activeDrawer));
    leftBar.setToggleActive(ITEM_CONSOLE, open && DRAWER_CONSOLE.equals(activeDrawer));
  }

  /**
   * 回归测试入口：模拟日志线程投递一条实时日志。
   *
   * @param event 日志事件
   */
  void acceptLogEvent(LogEvent event) {
    logsView.accept(event);
  }

  /**
   * 回归测试：Logs 抽屉当前是否接收实时日志。
   *
   * @return true 表示会实时刷新
   */
  boolean logUiLive() {
    return logsView.live();
  }

  /**
   * 回归测试：已排队但尚未刷进抽屉的实时日志条数。
   *
   * @return 条数
   */
  int pendingLogEventCount() {
    return logsView.pendingEvents();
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
   * 导出诊断包：弹保存对话框并调用 {@link DiagnosticsExporter}，脱敏后的 zip 不含工作区源码。
   */
  private void exportDiagnostics() {
    javafx.stage.FileChooser chooser = new javafx.stage.FileChooser();
    chooser.setTitle(I18n.get(I18nKeys.UI_LOG_EXPORT));
    chooser.setInitialFileName(DiagnosticsExporter.suggestedFileName());
    chooser.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Zip", "*.zip"));
    java.io.File chosen = chooser.showSaveDialog(
        getScene() == null ? null : getScene().getWindow());
    if (chosen == null) {
      return;
    }
    try {
      DiagnosticsExporter.export(chosen.toPath());
      noticeCenter.show(FNotice.Level.INFO, I18n.get(I18nKeys.UI_LOG_EXPORT),
          I18n.get(I18nKeys.UI_LOG_EXPORT_OK, chosen.getName()));
    } catch (IOException e) {
      AppLog.warn(LogChannel.APP, "diagnostics_export_failed error={0}:{1}",
              e.getClass().getSimpleName(), e.getMessage());
      noticeCenter.show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_LOG_EXPORT),
          I18n.get(I18nKeys.UI_LOG_EXPORT_FAILED));
    }
  }

  /**
   * 造一个 Lucide 图标。
   */
  private FIcon lucide(LucideIcon.Glyph glyph, String style) {
    return FIcon.of(glyph, style);
  }

}
