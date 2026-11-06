package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FActivityBar;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FDrawer;
import com.fablecode.ui.components.FIconButton;
import com.fablecode.ui.components.FScrollPane;
import com.fablecode.ui.components.FSidePanel;
import com.fablecode.ui.components.FStatusBar;
import com.fablecode.ui.components.FTabBar;
import com.fablecode.ui.components.FTabItem;
import com.fablecode.ui.components.FTextField;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.LogEntry;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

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

  /** 弹窗宿主。 */
  private final StackPane overlay = new StackPane();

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

  /** 页签 id → 内容。 */
  private final Map<String, Node> panes = new LinkedHashMap<>();

  /** 抽屉页签 id → 内容。 */
  private final Map<String, Node> drawerPanes = new LinkedHashMap<>();

  /** 工作区文件树。 */
  private final WorkspacePanelView workspaceView = new WorkspacePanelView();

  /** 会话列表。 */
  private final SessionsPanelView sessionsView = new SessionsPanelView();

  /** Git 面板。 */
  private final GitPanelView gitPanel = new GitPanelView();

  /** 当前会话页（没有会话页签时为 null）。 */
  private SessionPane sessionPane;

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
    overlay.getStyleClass().add("fx-modal-layer");
    overlay.setPickOnBounds(false);
    StackPane.setAlignment(overlay, Pos.CENTER);
    overlay.setVisible(true);

    VBox center = buildCenter();
    HBox main = new HBox(leftBar, leftPanel, center, rightPanel, rightBar);
    HBox.setHgrow(center, Priority.ALWAYS);
    center.setPrefWidth(0);
    VBox.setVgrow(main, Priority.ALWAYS);
    root.getChildren().addAll(main, statusBar);

    getChildren().addAll(root, overlay);

    initActivityBars();
    initPanels();
    initDrawer();
    initStatusBar();
    applyScene();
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
      panes.remove(item.id());
      return true;
    });

    VBox center = new VBox(tabBar, paneHost, drawer);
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
    more.setOnAction(event -> showTabMenu());

    FIconButton create = new FIconButton(
        LucideIcon.create(LucideIcon.Glyph.PLUS, 16, "fx-tab-tool-icon"));
    create.tooltip(I18n.get(I18nKeys.UI_TAB_NEW_SESSION));
    create.setOnAction(event -> openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW),
        I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE), List.of(), SessionState.IDLE));

    tabBar.tools().getChildren().addAll(more, create);
  }

  /**
   * 页签管理浮层（更多按钮）。
   */
  private void showTabMenu() {
    com.fablecode.ui.components.FPopover popover = new com.fablecode.ui.components.FPopover();
    popover.addTitle(I18n.get(I18nKeys.UI_TAB_LIST));
    for (FTabItem item : tabBar.tabs()) {
      popover.addItem(item.title(), null, () -> tabBar.select(item.id()));
    }
    popover.addSeparator();
    popover.addItem(I18n.get(I18nKeys.UI_TAB_CLOSE_OTHERS), null,
        () -> closeOthers(tabBar.selectedId()));
    popover.addItem(I18n.get(I18nKeys.UI_TAB_CLOSE_ALL), null, tabBar::closeAll);
    popover.show(tabBar.tools());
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
                                     SessionState state) {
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
      sessionPane = pane;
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
      pane.showEmpty(emptyState(emptyTitle,
          I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, "OpenCode")));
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
    FilePane pane = new FilePane();
    WorkbenchModel.FilePreview file = PreviewFixtures.filePreview(path);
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
   * 打开设置页签。
   */
  private SettingsPane openSettings(String paneId, String state) {
    String id = "settings";
    SettingsPane pane = settingsPane;
    if (pane == null) {
      pane = new SettingsPane(PreviewFixtures.agents(), PreviewFixtures.configPath(),
          PreviewFixtures.logDirectory());
      settingsPane = pane;
      panes.put(id, pane);
      tabBar.addTab(FTabItem.of(id, I18n.get(I18nKeys.ACTIVITY_SETTINGS),
          LucideIcon.create(LucideIcon.Glyph.SETTINGS, TAB_ICON, "fx-tab-icon")), true);
    }
    pane.showPane(paneId);
    pane.setAgentsState(state);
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
        I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE), List.of(), SessionState.IDLE));
    FButton openFile = FButton.of(I18n.get(I18nKeys.UI_EMPTY_PANE_OPEN_FILE, "AcpClient.java"))
        .icon(LucideIcon.create(LucideIcon.Glyph.FILE_CODE, 15, "fx-button-icon-shape"));
    openFile.setOnAction(event -> openFileTab(
        "src/main/java/com/fablecode/acp/AcpClient.java"));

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
    sessionsView.setOnSelect(session -> {
      if (sessionPane != null) {
        sessionPane.setSessionTitle(session.title());
        if (tabBar.item("session") != null) {
          tabBar.item("session").title(session.title());
        }
      }
      openSessionTab(session.title(), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
          List.of(), session.state());
    });

    leftPanel.setTitle(I18n.get(I18nKeys.WORKSPACE_TITLE));
    leftPanel.setContent(workspaceView);
    leftPanel.setUserData(PANEL_WORKSPACE);

    rightPanel.setTitle(I18n.get(I18nKeys.GIT_TITLE));
    rightPanel.setContent(gitPanel);
    FIconButton refresh = new FIconButton(
        LucideIcon.create(LucideIcon.Glyph.REFRESH, 16, "fx-tool-icon"));
    refresh.tooltip(I18n.get(I18nKeys.UI_GIT_REFRESH));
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
    drawerPanes.put(DRAWER_LOGS, drawerEmpty(I18n.get(I18nKeys.UI_LOG_EMPTY)));
    drawer.setOnTabSelected(id -> {
      activeDrawer = id;
      drawer.setContent(drawerPanes.get(id));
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

    FButton logs = statusButton(LucideIcon.Glyph.SCROLL, I18n.get(I18nKeys.UI_STATUS_LOGS),
        () -> openDrawer(DRAWER_LOGS));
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
    statusBar.addRight(logs, statusActivity, statusGit);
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
            detail(I18n.get(I18nKeys.UI_SESSION_WORKING), sessionPane.runningSummary()));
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
   * 应用预览场景；生产路径走空态。
   */
  private void applyScene() {
    if (preview.isBlank()) {
      openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
          List.of(), SessionState.IDLE);
      showLeftPanel(PANEL_WORKSPACE);
      leftPanel.setContent(panelEmpty(LucideIcon.Glyph.FOLDER,
          I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE), I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)));
      statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_NO_PROJECT));
      updateTitleBar("session");
      return;
    }

    SceneSpec spec = SceneSpec.of(preview);
    showLeftPanel(spec.left());
    if (spec.leftEmptyWorkspace()) {
      leftPanel.setContent(panelEmpty(LucideIcon.Glyph.FOLDER,
          I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE), I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)));
    } else if (PANEL_WORKSPACE.equals(spec.left())) {
      workspaceView.setFiles(PreviewFixtures.workspaceFiles());
      workspaceView.setBranches(PreviewFixtures.branches());
      workspaceView.setSnapshot(spec.git());
      leftPanel.setContent(workspaceView);
    }
    if (spec.leftEmptySessions()) {
      leftPanel.setContent(SessionsPanelView.emptyState());
    } else {
      sessionsView.setSessions(PreviewFixtures.sessions());
    }

    openSessionTab(spec.sessionTitle(), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        spec.items(), spec.state());
    sessionPane.setPermissionMode(spec.permission());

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

    drawerPanes.put(DRAWER_LOGS, buildLogsPane());
    drawer.setContent(drawerPanes.get(activeDrawer));
  }

  /**
   * 日志抽屉：过滤条 + 日志行。
   */
  private Node buildLogsPane() {
    VBox pane = new VBox();
    pane.getStyleClass().addAll("fx-drawer-pane", "fx-log-pane");

    FButton level = FButton.of(I18n.get(I18nKeys.UI_LOG_LEVEL_ALL), FButton.Variant.DEFAULT)
        .icon(lucide(LucideIcon.Glyph.CHEVRON_DOWN, 12, "fx-log-filter-icon"))
        .size(FButton.Size.MINI);
    FButton channel = FButton.of(I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL), FButton.Variant.DEFAULT)
        .icon(lucide(LucideIcon.Glyph.CHEVRON_DOWN, 12, "fx-log-filter-icon"))
        .size(FButton.Size.MINI);
    Label follow = new Label("\u2713 " + I18n.get(I18nKeys.UI_LOG_FOLLOW));
    follow.getStyleClass().add("fx-log-follow");
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    List<LogEntry> logs = PreviewFixtures.logs();
    Label count = new Label(I18n.get(I18nKeys.UI_LOG_BUFFER, logs.size()));
    count.getStyleClass().add("fx-log-count");
    FIconButton clear = new FIconButton(
        lucide(LucideIcon.Glyph.TRASH, 14, "fx-log-tool-icon"), FIconButton.Size.COMPACT);
    clear.tooltip(I18n.get(I18nKeys.UI_LOG_CLEAR));
    FIconButton open = new FIconButton(
        lucide(LucideIcon.Glyph.FOLDER_OPEN, 14, "fx-log-tool-icon"), FIconButton.Size.COMPACT);
    open.tooltip(I18n.get(I18nKeys.UI_LOG_OPEN_DIR));
    FIconButton export = new FIconButton(
        lucide(LucideIcon.Glyph.EXTERNAL, 14, "fx-log-tool-icon"), FIconButton.Size.COMPACT);
    export.tooltip(I18n.get(I18nKeys.UI_LOG_EXPORT));
    export.setDisable(true);

    HBox tools = new HBox(6, level, channel, follow, spacer, count, clear, open, export);
    tools.getStyleClass().add("fx-log-tools");
    tools.setAlignment(Pos.CENTER_LEFT);
    pane.getChildren().add(tools);

    VBox rows = new VBox();
    rows.getStyleClass().add("fx-log-rows");
    for (LogEntry entry : logs) {
      rows.getChildren().add(logRow(entry));
    }
    FScrollPane scroll = FScrollPane.of(rows).fitToWidth(true).verticalOnly();
    VBox.setVgrow(scroll, Priority.ALWAYS);
    pane.getChildren().add(scroll);
    return pane;
  }

  /**
   * 一条日志。
   */
  private Node logRow(LogEntry entry) {
    Label time = new Label(entry.time());
    time.getStyleClass().add("fx-log-time");
    Label level = new Label(entry.level());
    level.getStyleClass().addAll("fx-log-level", "fx-log-level-"
        + entry.level().toLowerCase(java.util.Locale.ROOT));
    Label channel = new Label(entry.channel());
    channel.getStyleClass().add("fx-log-channel");
    Label message = new Label(entry.message());
    message.getStyleClass().add("fx-log-msg");
    HBox.setHgrow(message, Priority.ALWAYS);
    message.setMaxWidth(Double.MAX_VALUE);

    HBox row = new HBox(8, time, level, channel, message);
    row.getStyleClass().add("fx-log-line");
    row.setAlignment(Pos.CENTER_LEFT);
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
                           List<String> files, String activeFile, String statusText) {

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
        case "settings-logging" -> {
          settings = true;
          settingsPane = SettingsPane.PANE_LOGGING;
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
        case "drawer" -> drawer = DRAWER_ACTIVITY;
        default -> {
          // standard 及其它未知值都落在标准会话
        }
      }
      return new SceneSpec(title, items, state, left, emptyWorkspace, emptySessions, right,
          drawer, settings, settingsPane, agentsState, permission, git, files, activeFile, status);
    }
  }
}
