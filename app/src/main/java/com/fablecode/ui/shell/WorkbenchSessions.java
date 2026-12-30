package com.fablecode.ui.shell;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.runtime.AppPaths;
import com.fablecode.session.SessionIndex;
import com.fablecode.session.SessionRecord;
import com.fablecode.session.SessionSelection;
import com.fablecode.session.SessionSelectionMemory;
import com.fablecode.session.SessionTimeFormat;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.settings.KeyBindings;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.FTabBar;
import com.fableui.ui.components.FTabItem;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import com.fableui.ui.components.FButton;

/**
 * Workbench 的会话页签与会话列表：打开 / 后台 / 恢复 / 关闭、列表同步、重命名、删除与归档。
 *
 * <p>
 * 会话页签页面、控制器与后台延迟释放由本类自持；页签栏、列表视图、通知、执行器与回调通过
 * {@link Host} 注入，不直接持有 Workbench。当前激活会话页 / 控制器仍由 Workbench 持有，
 * 通过 {@link Host#activeSessionPane()} 与 {@link Host#setActiveSession} 同步。
 * </p>
 */
final class WorkbenchSessions {

  /** Workbench 侧的能力与状态。 */
  interface Host {

    boolean previewMode();

    boolean closed();

    Path projectRoot();

    List<Agent> configuredAgents();

    String currentAgentName();

    String agentIdOf(String displayName);

    String agentNameForId(String agentId, String fallback);

    SessionPane activeSessionPane();

    SessionController activeSessionController();

    void setActiveSession(SessionPane pane, SessionController controller);

    FTabBar tabBar();

    SessionsPanelView sessionsView();

    void syncSessionsPanel();

    void putPane(String id, Node node);

    Node emptyState(String title, String body);

    StackPane overlay();

    ExecutorService persistenceExecutor();

    void scheduleTreeStateSave();

    void sinkDrawerIfMaximized();

    void updateStatus();

    void openDrawer(String id);

    void openSettings(String paneId, String state);

    void switchWorkspace(Path target);

    void forceCloseTab(String tabId);

    void onSessionNotice(SessionController.Notice notice);
  }

  private final Host host;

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

  /** 后台会话结束后延迟释放的宽限时间，避开终态到队列续发之间的瞬时 Ready。 */
  private static final javafx.util.Duration BACKGROUND_RELEASE_DELAY =
      javafx.util.Duration.millis(1200);

  /** 已分配的页签后缀序号；关闭后重开不复用旧 id。 */
  private int sessionTabSeq;

  /** 待就地同步到左栏列表的会话 id（状态 / agent 高频变化，节流后合批）。 */
  private final Set<String> pendingSessionRowSync = new java.util.HashSet<>();

  /** 列表就地同步的节流定时器（FX 线程）。 */
  private final javafx.animation.PauseTransition sessionRowSyncDelay =
      new javafx.animation.PauseTransition(javafx.util.Duration.millis(150));

  /**
   * 会话页签：页面、控制器，以及它所属的工作区。
   *
   * @param id         页签 id
   * @param pane       会话页
   * @param controller 会话控制器（没有工作区时为 {@code null}）
   * @param workspace  创建时的工作区绝对路径；空串表示「还没有工作区时建的页签」
   */
  record SessionTab(String id, SessionPane pane, SessionController controller,
      String workspace) {
  }

  /** 会话索引（{@code data/sessions.json}）；预览路径为 {@code null}，不读不写。 */
  private SessionIndex sessionIndex;

  /** 会话快照存储（懒建）：复制路径、删除、淘汰孤儿快照共用一份。 */
  private SessionTranscriptStore sessionTranscripts;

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
      host.persistenceExecutor().execute(() -> {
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

  /** 待恢复的会话页签（按保存顺序的会话 id）与需要激活的会话 id。 */
  private List<String> pendingRestoreSessions = List.of();
  private String pendingRestoreActiveSession = "";

  WorkbenchSessions(Host host) {
    this.host = host;
  }

  /** 初始化会话索引存储（生产路径）。 */
  void initIndex() {
    sessionIndex = new SessionIndex(new ObjectMapper(), AppPaths.sessionIndexFile());
  }

  SessionTranscriptStore transcripts() {
    if (sessionTranscripts == null) {
      sessionTranscripts = new SessionTranscriptStore(new ObjectMapper(),
          AppPaths.sessionTranscriptsDirectory());
    }
    return sessionTranscripts;
  }

  void setPendingRestoreSessions(List<String> ids, String active) {
    pendingRestoreSessions = ids == null ? List.of() : ids;
    pendingRestoreActiveSession = active == null ? "" : active;
  }

  void clearPendingRestoreSessions() {
    pendingRestoreSessions = List.of();
    pendingRestoreActiveSession = "";
  }

  SessionTab sessionTab(String id) {
    return id == null ? null : sessionTabs.get(id);
  }

  Collection<SessionTab> tabs() {
    return List.copyOf(sessionTabs.values());
  }

  boolean isEmpty() {
    return sessionTabs.isEmpty();
  }

  int tabCount() {
    return sessionTabs.size();
  }

  int backgroundCount() {
    return backgroundSessions.size();
  }

  boolean deferred(String sessionId) {
    String tabId = sessionTabBySession.get(sessionId);
    SessionTab tab = tabId == null ? null : sessionTabs.get(tabId);
    return tab != null && tab.controller() != null && tab.controller().isDeferredRestore();
  }

  SessionPane activePane() {
    return host.activeSessionPane();
  }

  SessionController controllerOf(SessionPane pane) {
    for (SessionTab tab : sessionTabs.values()) {
      if (tab.pane() == pane) {
        return tab.controller();
      }
    }
    return null;
  }

  String openSessionId() {
    SessionTab active = activeSessionTab();
    if (active == null) {
      return null;
    }
    String id = sessionIdOf(active);
    return id == null || id.isBlank() ? null : id;
  }

  String activeSessionTabId() {
    for (SessionTab tab : sessionTabs.values()) {
      if (tab.pane() == host.activeSessionPane()) {
        return tab.id();
      }
    }
    return null;
  }

  /** 当前激活会话页签；当前页不是会话页时为 null。 */
  private SessionTab activeSessionTab() {
    if (host.activeSessionPane() == null) {
      return null;
    }
    for (SessionTab tab : sessionTabs.values()) {
      if (tab.pane() == host.activeSessionPane()) {
        return tab;
      }
    }
    return null;
  }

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

  /** 真正新建上下文：新开一个会话页签，已打开的会话页签保持不动。 */
  void newSession() {
    AppLog.info(LogChannel.APP, "session_new_requested agent={0}", host.currentAgentName());
    openSessionTab(I18n.get(I18nKeys.SESSIONS_NEW), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        List.of(), SessionState.IDLE, host.currentAgentName());
  }

  private String nextSessionTabId() {
    if (!isSessionTabIdInUse(SESSION_TAB)) {
      return SESSION_TAB;
    }
    do {
      sessionTabSeq++;
    } while (isSessionTabIdInUse(SESSION_TAB + ":" + sessionTabSeq));
    return SESSION_TAB + ":" + sessionTabSeq;
  }

  private boolean isSessionTabIdInUse(String id) {
    return sessionTabs.containsKey(id) || backgroundSessions.containsKey(id);
  }

  /**
   * 打开一个新会话页签。
   */
  SessionPane openSessionTab(String title, String emptyTitle,
      List<com.fablecode.ui.conversation.ConversationItem> items, SessionState state, String agentName) {
    return openSessionTab(nextSessionTabId(), title, emptyTitle, items, state, agentName);
  }

  /**
   * 打开（或复用）指定 id 的会话页签。
   */
  SessionPane openSessionTab(String id, String title, String emptyTitle,
      List<com.fablecode.ui.conversation.ConversationItem> items, SessionState state, String agentName) {
    host.sinkDrawerIfMaximized();
    SessionTab existing = sessionTabs.get(id);
    SessionPane pane = existing == null ? null : existing.pane();
    if (pane == null) {
      pane = new SessionPane(title);
      pane.setKeyBindings(KeyBindings.load());
      SessionTab tab = wireSessionPane(id, pane);
      // 先登记再选中：选中触发的 activateTab 要能查到这一页对应的控制器。
      sessionTabs.put(id, tab);
      host.putPane(id, pane);
      host.tabBar().addTab(FTabItem.of(id, title,
          FIcon.of(LucideIcon.Glyph.MESSAGE, "fx-tab-icon")), true);
    } else {
      pane.setSessionTitle(title);
      if (host.tabBar().item(id) != null) {
        host.tabBar().item(id).title(title);
      }
    }
    pane.setState(state);
    if (items.isEmpty()) {
      // 没有工作区时不画「开始对话」：发送已禁用，正文必须说清下一步是打开文件夹。
      boolean noWorkspace = !host.previewMode() && host.projectRoot() == null;
      pane.showEmpty(noWorkspace
          ? host.emptyState(I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE),
              I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY))
          : host.emptyState(emptyTitle, agentName == null || agentName.isBlank()
              ? I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY_NO_AGENT)
              : I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, agentName)));
    } else {
      pane.setItems(items);
    }
    host.tabBar().select(id);
    host.scheduleTreeStateSave();
    return pane;
  }

  private SessionTab wireSessionPane(String tabId, SessionPane pane) {
    return wireSessionPane(tabId, pane, true);
  }

  private SessionTab wireSessionPane(String tabId, SessionPane pane, boolean preloadAgent) {
    pane.setUserAlias(SettingsRuntime.current().ui().userAlias());
    pane.setOnErrorAction(kind -> {
      if (kind == com.fablecode.ui.conversation.ErrorActionKind.OPEN_LOGS) {
        host.openDrawer(Workbench.DRAWER_LOGS);
      } else if (kind == com.fablecode.ui.conversation.ErrorActionKind.AUTH) {
        AgentAuthDialog.open(controllerOf(pane), host.overlay());
      }
    });
    pane.setOnApproval((request, option) -> {
    }, request -> {
    });
    // Composer 的 Manage agents 直接落到设置页 Agents 分区，不再留空菜单项。
    pane.setOnManageAgents(() -> host.openSettings(SettingsPane.PANE_AGENTS, "normal"));
    pane.setOnStateChanged(() -> {
      host.updateStatus();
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
      if (pane == host.activeSessionPane()) {
        host.sessionsView().select(sessionId == null || sessionId.isBlank() ? null : sessionId);
      }
      host.scheduleTreeStateSave();
    });
    SessionController controller = null;
    if (!host.previewMode()) {
      // 真实 Agent 目录、当前 Agent 名、工作目录必须注入，否则三个芯片只剩权限档位，
      // 控制器也会拿不到 Send / Stop / 审批所需的上下文。
      pane.setAgents(host.configuredAgents());
      pane.setAgentName(host.currentAgentName());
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
        host.projectRoot() == null ? "" : host.projectRoot().toString());
  }

  private SessionController attachSessionController(SessionPane pane, boolean preloadAgent) {
    if (pane == null || host.projectRoot() == null) {
      return null;
    }
    pane.setSessionCwd(host.projectRoot().toString());
    pane.setSessionDetails("", host.projectRoot().toString(), "");
    SessionController controller = new SessionController(pane, host.projectRoot(), preloadAgent);
    // 会话 id 拿到后写索引：Started 带提示词（生成标题），每轮收尾刷新时间
    controller.setOnSessionActivity(this::onSessionActivity);
    // 模型 / 档位 / 权限模式的选择直接合并进 sessions.json 的会话记录。
    controller.setSelectionMemory(selectionMemory);
    controller.setOnNotice(host::onSessionNotice);
    pane.setWorkspaceReady(true);
    return controller;
  }

  private SessionTab lastSessionTab() {
    SessionTab last = null;
    for (SessionTab tab : sessionTabs.values()) {
      last = tab;
    }
    return last;
  }

  private static boolean sameSession(SessionController controller, String sessionId) {
    if (controller == null || sessionId == null || sessionId.isBlank()) {
      return false;
    }
    return sessionId.equals(controller.sessionId());
  }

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
    if (!host.closed() && sessionId != null && !sessionId.isBlank()) {
      // 页签关了且没有后台页接管：列表行立即回落 Ready，不能等下一次索引刷新或节流同步。
      host.sessionsView().updateState(sessionId, stateOf(sessionId));
    }
  }

  /**
   * 关闭会话页签（未保存确认已通过）：进行中的转入后台，否则立即释放。
   */
  void closeTab(String tabId, boolean forced) {
    SessionPane activePane = host.activeSessionPane();
    SessionTab session = sessionTabs.remove(tabId);
    if (session == null) {
      return;
    }
    // 进行中的会话关页签不结束：页面与控制器转入后台继续跑，重开同一会话时原样接回。
    if (!forced && session.controller() != null && isSessionInProgress(session)) {
      backgroundSessions.put(tabId, session);
      cancelBackgroundRelease(tabId);
      scheduleBackgroundRelease(session);
      if (session.pane() == activePane) {
        SessionTab fallback = lastSessionTab();
        host.setActiveSession(fallback == null ? null : fallback.pane(),
            fallback == null ? null : fallback.controller());
      }
      if (sessionTabs.isEmpty()) {
        // 没有可见会话页签就取消列表选中，但后台会话的状态仍在列表行上继续显示。
        host.sessionsView().select(null);
      }
      String backgroundId = session.pane().sessionId();
      if (backgroundId != null && !backgroundId.isBlank()) {
        host.sessionsView().updateState(backgroundId, stateOf(backgroundId));
      }
      host.scheduleTreeStateSave();
      return;
    }
    disposeSession(session);
    if (session.pane() == activePane) {
      // 关掉当前会话后，左栏仍应指向一个真实存在的会话；若接下来激活的是文件页，
      // 选中态就停在最近打开的那个会话页签上，而不是悬空。
      SessionTab fallback = lastSessionTab();
      host.setActiveSession(fallback == null ? null : fallback.pane(),
          fallback == null ? null : fallback.controller());
    }
    if (sessionTabs.isEmpty()) {
      // 没有会话页签就没有「当前会话」，列表不能残留上一行的选中态。
      host.sessionsView().select(null);
    }
    host.scheduleTreeStateSave();
  }

  private void syncBackgroundSessionState(SessionPane pane) {
    if (host.closed() || backgroundSessions.isEmpty()) {
      return;
    }
    for (SessionTab session : backgroundSessions.values()) {
      if (session.pane() == pane) {
        scheduleBackgroundRelease(session);
        return;
      }
    }
  }

  private void scheduleBackgroundRelease(SessionTab session) {
    if (host.closed() || session == null || backgroundSessions.get(session.id()) != session) {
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

  private void cancelBackgroundRelease(String tabId) {
    if (tabId == null) {
      return;
    }
    javafx.animation.PauseTransition pending = backgroundReleases.remove(tabId);
    if (pending != null) {
      pending.stop();
    }
  }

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

  private SessionPane reattachBackgroundSession(SessionTab session, String title) {
    cancelBackgroundRelease(session.id());
    backgroundSessions.remove(session.id());
    SessionPane pane = session.pane();
    String nextTitle = title == null || title.isBlank() ? pane.sessionTitle() : title;
    pane.setSessionTitle(nextTitle);
    // 先登记再选中：选中触发的 activateTab 要能查到这一页对应的控制器。
    sessionTabs.put(session.id(), session);
    host.putPane(session.id(), pane);
    String sessionId = pane.sessionId();
    if (sessionId != null && !sessionId.isBlank()) {
      sessionTabBySession.put(sessionId, session.id());
    }
    host.tabBar().addTab(FTabItem.of(session.id(), nextTitle,
        FIcon.of(LucideIcon.Glyph.MESSAGE, "fx-tab-icon")), true);
    host.tabBar().select(session.id());
    return pane;
  }

  void closeForeignSessionTabs(Path workspace) {
    if (workspace == null || host.tabBar() == null) {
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
      host.forceCloseTab(tabId);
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

  /** 工作区切换后把本工作区的页签与控制器迁到新 cwd。 */
  void rebindWorkspace(Path next) {
    for (Map.Entry<String, SessionTab> entry : sessionTabs.entrySet()) {
      SessionTab session = entry.getValue();
      if (session.controller() != null) {
        session.controller().rebind(next);
        sessionTabs.put(entry.getKey(), new SessionTab(entry.getKey(), session.pane(),
            session.controller(), next.toString()));
      } else if (session.pane() != null) {
        // 首次启动时没有工作区，页签只有界面、没有控制器；选中目录后必须补建，
        // 否则发送永久禁用、正文也一直停在 No folder open。
        SessionController controller = attachSessionController(session.pane(), true);
        if (controller != null) {
          sessionTabs.put(entry.getKey(), new SessionTab(entry.getKey(), session.pane(),
              controller, next.toString()));
          if (session.pane() == host.activeSessionPane()) {
            host.setActiveSession(session.pane(), controller);
          }
          if (session.pane().isEmpty()) {
            session.pane().showEmpty(host.emptyState(I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
                host.currentAgentName().isBlank()
                    ? I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY_NO_AGENT)
                    : I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, host.currentAgentName())));
          }
        }
      }
    }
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
    if (!host.previewMode()) {
      host.sessionsView().updateState(session.id(), stateOf(session.id()));
    }
    // 同一会话只保留一个页签：已打开时直接聚焦；后台运行中则原样接回，不打断正在跑的回合。
    String opened = sessionTabBySession.get(session.id());
    if (opened != null && host.tabBar().item(opened) != null) {
      // 若该页签本来就是选中页，tabBar.select 不会触发 selectedId 变化与 activateTab，
      // 必须先主动把最大化的抽屉沉底，否则主区域仍被隐藏，看起来像双击没反应。
      host.sinkDrawerIfMaximized();
      host.tabBar().select(opened);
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
    SessionController activeController = host.activeSessionController();
    if (activeController != null && activeController.isBusy()
        && sameSession(activeController, session.id())) {
      String active = activeSessionTabId();
      if (active != null) {
        host.tabBar().select(active);
      }
      return;
    }
    SessionRecord record = sessionRecords.get(session.id());
    // 历史会话的 cwd 可能不是当前工作区：先切工作区，服务才能用同一 cwd 恢复。
    // 工作区切换不再关闭页签，正在跑的回合与历史展示都保留。
    if (!host.previewMode() && record != null
        && record.cwd() != null && !record.cwd().isBlank()) {
      try {
        Path cwd = Path.of(record.cwd()).toAbsolutePath().normalize();
        if (!cwd.equals(host.projectRoot())) {
          host.switchWorkspace(cwd);
        }
      } catch (RuntimeException e) {
        AppLog.warn(LogChannel.APP, "session_restore_bad_cwd id={0} error={1}",
            record.id(), e.getClass().getSimpleName());
      }
    }
    String recordedAgent = record == null ? session.agent() : record.agent();
    String agentId = host.agentIdOf(recordedAgent);
    String displayAgent = agentId.isBlank()
        ? recordedAgent : host.agentNameForId(agentId, recordedAgent);
    boolean agentUnavailable = record != null
        && recordedAgent != null && !recordedAgent.isBlank() && agentId.isBlank();
    SessionPane pane = openSessionTab(session.title(), I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        List.of(), stateOf(session.id()), agentUnavailable ? "" : displayAgent);
    SessionController controller = controllerOf(pane);
    if (!host.previewMode() && record != null && controller != null) {
      if (agentUnavailable) {
        // 记录里的 Agent 已被删除 / 禁用：只展示本地快照并要求用户手选，不用默认 Agent 顶替。
        controller.restoreUnavailable(record.id());
      } else {
        controller.restore(record.id(), agentId, displayAgent);
      }
    }
  }

  /**
   * 把会话活动带回的标题回写到 tab 与会话页。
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
    FTabItem item = host.tabBar().item(tabId);
    if (item != null) {
      item.title(title);
    }
  }

  private void queueSessionRowSync(SessionPane pane) {
    // 预览场景列表是 fixture，不接生产会话索引，跳过以免污染评审场景。
    if (host.previewMode() || host.closed()) {
      return;
    }
    String sessionId = paneSessionId(pane);
    if (sessionId == null || sessionId.isBlank()) {
      return;
    }
    pendingSessionRowSync.add(sessionId);
    // 状态是页签的实时投影，先就地落一次：不等 150ms 节流，也不依赖索引记录 / 页签映射仍在。
    // 这样会话刚结束、页签刚关闭或 Started 空 id 摘掉映射时，列表行不会停在旧的 Connecting / Running。
    host.sessionsView().updateState(sessionId, stateOf(sessionId));
    sessionRowSyncDelay.setOnFinished(event -> flushSessionRowSync());
    sessionRowSyncDelay.playFromStart();
  }

  private void flushSessionRowSync() {
    if (host.closed() || sessionIndex == null) {
      pendingSessionRowSync.clear();
      return;
    }
    Instant now = Instant.now();
    for (String sessionId : List.copyOf(pendingSessionRowSync)) {
      SessionState state = stateOf(sessionId);
      host.sessionsView().updateState(sessionId, state);
      SessionRecord record = sessionRecords.get(sessionId);
      if (record == null) {
        continue;
      }
      String agent = sessionAgentLabel(record.agent());
      String title = record.title().isBlank()
          ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : record.title();
      host.sessionsView().update(sessionId, new Session(sessionId, title, agent,
          SessionTimeFormat.relative(now, record.updatedAt()), state));
    }
    pendingSessionRowSync.clear();
  }

  /**
   * 按索引重建左栏会话列表（启动、写入后、切到会话面板时调用）。
   */
  void refreshSessionList() {
    refreshSessionList(null);
  }

  /** 刷新列表；只有 promoteId 非空时才改变已有显示顺序。 */
  void refreshSessionList(String promoteId) {
    if (!legacySnapshotRenameQueued && !host.previewMode()) {
      legacySnapshotRenameQueued = true;
      SessionTranscriptStore store = transcripts();
      host.persistenceExecutor().execute(store::migrateLegacyFileNames);
    }
    if (sessionIndex == null || host.previewMode()) {
      return;
    }
    // 工作区在读取期间可能已经切走：把当前的根捕获下来，连同记录一起交给后台线程过滤，
    // 避免「读盘时在 A、应用时已经在 B」的串味。
    Path root = host.projectRoot();
    // 读盘放到串行后台线程；连续刷新只应用最后一次结果，避免旧结果覆盖新顺序。
    long request = ++sessionListRequest;
    host.persistenceExecutor().execute(() -> {
      List<SessionRecord> records = sessionsOfWorkspace(sessionIndex.load(), root);
      Platform.runLater(() -> {
        if (!host.closed() && request == sessionListRequest) {
          applySessionRecords(records, promoteId);
        }
      });
    });
  }

  /**
   * 只保留属于当前工作区的会话记录：会话跟工作区走，别人工作区的会话不进当前列表。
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
    host.sessionsView().setSessions(sessions);
    host.sessionsView().setArchivedSessions(archivedSessions);
    host.sessionsView().select(openSessionId());
    host.syncSessionsPanel();
  }

  /**
   * 会话列表里的运行态：当前打开的页签与关页签后仍在后台运行的会话都可能非 IDLE。
   */
  SessionState stateOf(String id) {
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

  /**
   * 会话活动：写索引并刷新左栏列表。
   */
  private void onSessionActivity(SessionController.SessionActivity activity) {
    if (sessionIndex == null || activity == null || activity.sessionId().isBlank()) {
      return;
    }
    String title = SessionRecord.titleOf(activity.prompt());
    // 首次提示词前可能已经改过模型 / 档位 / 模式：索引刚创建时要把内存里的选择补进去。
    SessionSelection pendingSelection = sessionSelections.get(activity.sessionId());
    // 索引的 load+save 是磁盘 IO：放到串行后台线程，完成后只把 UI 更新切回 FX。
    host.persistenceExecutor().execute(() -> {
      SessionIndex.RecordResult outcome = sessionIndex.record(activity.sessionId(), title,
          activity.agentName(), host.projectRoot() == null ? "" : host.projectRoot().toString(),
          activity.at(),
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

  /** 会话记录里的 Agent 显示名 → 配置 id。 */
  String agentIdOf(String displayName) {
    if (displayName == null || displayName.isBlank()) {
      return "";
    }
    for (Agent agent : host.configuredAgents()) {
      // 只有仍存在且启用的 Agent 才算「可用」：历史记录里的 Agent 被删除或禁用后
      // 不能再静默拿默认 Agent 顶替，恢复时要显式要求用户手选。
      if (agent.enabled() && agent.name().equalsIgnoreCase(displayName)) {
        return agent.id();
      }
    }
    return "";
  }

  /** 会话列表行 / 历史恢复时展示的 Agent 文案。 */
  String sessionAgentLabel(String recordedName) {
    if (recordedName == null || recordedName.isBlank()) {
      return "";
    }
    String agentId = agentIdOf(recordedName);
    return agentId.isBlank()
        ? I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE)
        : agentNameForId(agentId, recordedName);
  }

  /** 按配置 id 取当前显示名；显示名被修改后，已有会话与列表也跟随新名称。 */
  String agentNameForId(String agentId, String fallback) {
    if (agentId == null || agentId.isBlank()) {
      return fallback == null ? "" : fallback;
    }
    return host.configuredAgents().stream()
        .filter(agent -> agent.enabled() && agent.id().equals(agentId))
        .map(Agent::name)
        .findFirst()
        .orElse(fallback == null ? "" : fallback);
  }

  /**
   * 重命名会话：弹窗改本地标题，写入索引并锁住后续提示词覆盖。
   */
  private void renameSession(Session session) {
    if (session == null || session.id().isBlank() || host.previewMode() || sessionIndex == null) {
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
    dialog.show(host.overlay());
    Platform.runLater(() -> {
      field.requestFocus();
      field.selectAll();
    });
  }

  private void applySessionRename(String id, String title) {
    host.persistenceExecutor().execute(() -> {
      SessionRecord updated = sessionIndex == null ? null : sessionIndex.rename(id, title);
      if (updated == null) {
        AppLog.warn(LogChannel.APP, "session_rename_failed id={0}", id);
        return;
      }
      AppLog.info(LogChannel.APP, "session_renamed id={0}", id);
      Platform.runLater(() -> {
        if (host.closed()) {
          return;
        }
        sessionRecords.put(updated.id(), updated);
        host.sessionsView().update(updated.id(), new Session(updated.id(), updated.title(),
            sessionAgentLabel(updated.agent()),
            SessionTimeFormat.relative(Instant.now(), updated.updatedAt()), stateOf(updated.id())));
        syncSessionTabTitle(updated.id(), updated.title());
      });
    });
  }

  /**
   * 删除会话前确认：删除的是本地历史快照与列表记录，不是 Agent 侧会话。
   */
  private void requestDeleteSession(Session session) {
    if (session == null || session.id().isBlank() || host.previewMode() || sessionIndex == null) {
      return;
    }
    String title = session.title().isBlank()
        ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : session.title();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_SESSION_DELETE_TITLE),
        I18n.get(I18nKeys.UI_SESSION_DELETE_BODY, title))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(FIcon.of(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_SESSION_DELETE_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      host.sessionsView().clearMultiSelection();
      deleteSession(session.id());
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  private boolean requestDeleteSessions(List<Session> sessions) {
    if (sessions == null || sessions.isEmpty() || host.previewMode() || sessionIndex == null) {
      return false;
    }
    List<Session> targets = new ArrayList<>();
    Set<String> seen = new java.util.HashSet<>();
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
        .icon(FIcon.of(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_SESSION_DELETE_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      host.sessionsView().clearMultiSelection();
      deleteSessions(targets.stream().map(Session::id).toList());
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
    return false;
  }

  private void deleteSession(String id) {
    if (id == null || id.isBlank()) {
      return;
    }
    deleteSessions(List.of(id));
  }

  private void deleteSessions(List<String> ids) {
    if (ids == null || ids.isEmpty() || sessionIndex == null) {
      return;
    }
    List<String> targets = new ArrayList<>();
    Set<String> seen = new java.util.HashSet<>();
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
    host.persistenceExecutor().execute(() -> {
      for (String id : targets) {
        boolean indexRemoved = sessionIndex.delete(id);
        boolean snapshotRemoved = store.delete(id);
        AppLog.info(LogChannel.APP, "session_deleted id={0} index={1} snapshot={2}",
            id, indexRemoved, snapshotRemoved);
      }
      Platform.runLater(() -> {
        if (host.closed()) {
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

  private void closeSessionTabForDelete(String id) {
    String tabId = sessionTabBySession.get(id);
    if (tabId == null) {
      return;
    }
    if (host.tabBar().item(tabId) != null) {
      // 删除会话必须真正终止 Agent，不能因为正在运行就转入后台。
      host.forceCloseTab(tabId);
    } else if (backgroundSessions.containsKey(tabId)) {
      releaseBackgroundSession(tabId);
    }
  }

  /**
   * 归档 / 取消归档：只改索引里的可见性标记，快照与页签都不动。
   */
  private void setSessionArchived(Session session, boolean archived) {
    if (session == null || session.id().isBlank() || host.previewMode() || sessionIndex == null) {
      return;
    }
    String id = session.id();
    host.persistenceExecutor().execute(() -> {
      SessionRecord updated = sessionIndex.setArchived(id, archived);
      if (updated == null) {
        AppLog.warn(LogChannel.APP, "session_archive_failed id={0} archived={1}", id, archived);
        return;
      }
      AppLog.info(LogChannel.APP, "session_archived id={0} archived={1}", id, archived);
      Platform.runLater(() -> {
        if (host.closed()) {
          return;
        }
        sessionRecords.put(updated.id(), updated);
        refreshSessionList();
      });
    });
  }

  private void setSessionsArchived(List<Session> sessions, boolean archived) {
    if (sessions == null || sessions.isEmpty() || host.previewMode() || sessionIndex == null) {
      return;
    }
    List<String> ids = new ArrayList<>();
    Set<String> seen = new java.util.HashSet<>();
    for (Session session : sessions) {
      if (session != null && session.id() != null && !session.id().isBlank()
          && seen.add(session.id())) {
        ids.add(session.id());
      }
    }
    if (ids.isEmpty()) {
      return;
    }
    host.persistenceExecutor().execute(() -> {
      List<SessionRecord> updated = sessionIndex.setArchived(ids, archived);
      if (updated.isEmpty()) {
        AppLog.warn(LogChannel.APP, "session_archive_failed ids={0} archived={1}",
            ids.size(), archived);
        return;
      }
      AppLog.info(LogChannel.APP, "session_archived count={0} archived={1}",
          updated.size(), archived);
      Platform.runLater(() -> {
        if (host.closed()) {
          return;
        }
        for (SessionRecord record : updated) {
          sessionRecords.put(record.id(), record);
        }
        refreshSessionList();
      });
    });
  }

  /** 重开上次保存的会话页签：只恢复索引里仍存在且属于当前工作区的会话。 */
  void restoreSessionTabs() {
    List<String> ids = pendingRestoreSessions;
    pendingRestoreSessions = List.of();
    String activeSession = pendingRestoreActiveSession;
    pendingRestoreActiveSession = "";
    if (host.previewMode() || ids.isEmpty() || sessionIndex == null || host.projectRoot() == null) {
      return;
    }
    Map<String, SessionRecord> records = new LinkedHashMap<>();
    for (SessionRecord record : sessionIndex.load()) {
      records.put(record.id(), record);
    }
    Path root = host.projectRoot().toAbsolutePath().normalize();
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
      String agentId = host.agentIdOf(recordedAgent);
      boolean unavailable = !recordedAgent.isBlank() && agentId.isBlank();
      restored.add(openDeferredSessionTab(record, agentId, unavailable));
    }
    if (!activeSession.isBlank()) {
      String activeTab = sessionTabBySession.get(activeSession);
      if (activeTab != null && restored.contains(activeTab)) {
        host.tabBar().select(activeTab);
        return;
      }
    }
    // 关闭时激活的是 diff / 设置等不持久化页签，或记录的激活会话已失效：
    // 至少要选中一个恢复出来的页签，不能让中央区停在「No tabs open」。
    if (host.tabBar().selectedId() == null && !restored.isEmpty()) {
      host.tabBar().select(restored.get(restored.size() - 1));
    }
  }

  private String openDeferredSessionTab(SessionRecord record, String agentId,
      boolean agentUnavailable) {
    String title = record.title().isBlank()
        ? I18n.get(I18nKeys.UI_SESSIONS_UNTITLED) : record.title();
    String tabId = nextSessionTabId();
    SessionPane pane = new SessionPane(title);
    pane.setKeyBindings(KeyBindings.load());
    SessionTab tab = wireSessionPane(tabId, pane, false);
    sessionTabs.put(tabId, tab);
    host.putPane(tabId, pane);
    host.tabBar().addTab(FTabItem.of(tabId, title,
        FIcon.of(LucideIcon.Glyph.MESSAGE, "fx-tab-icon")), false);
    pane.setState(SessionState.IDLE);
    String displayAgent = agentUnavailable ? ""
        : (agentId.isBlank()
            ? (record.agent().isBlank() ? host.currentAgentName() : record.agent())
            : host.agentNameForId(agentId, record.agent()));
    pane.showEmpty(host.emptyState(I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE),
        displayAgent.isBlank()
            ? I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY_NO_AGENT)
            : I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, displayAgent)));
    if (tab.controller() != null) {
      tab.controller().restoreDeferred(record.id(), agentId, displayAgent, agentUnavailable);
    }
    return tabId;
  }

  /** 关闭时释放定时器、后台会话与全部会话页。 */
  void close() {
    sessionRowSyncDelay.stop();
    pendingSessionRowSync.clear();
    for (javafx.animation.PauseTransition pending : List.copyOf(backgroundReleases.values())) {
      pending.stop();
    }
    backgroundReleases.clear();
    for (String tabId : List.copyOf(backgroundSessions.keySet())) {
      releaseBackgroundSession(tabId);
    }
    backgroundSessions.clear();
    // 多会话页签：每个页签一个控制器，退出时全部释放，不能只关当前页。
    for (SessionTab tab : List.copyOf(sessionTabs.values())) {
      if (tab.controller() != null) {
        tab.controller().close();
      }
      tab.pane().dispose();
    }
    sessionTabs.clear();
    sessionTabBySession.clear();
    host.setActiveSession(null, null);
  }

  /** 供测试与 Workbench 使用的面板钩子。 */
  SessionPane activeSessionPaneForTest() {
    return host.activeSessionPane();
  }

  SessionState sessionStateForTest(String sessionId) {
    return stateOf(sessionId);
  }

  void rename(Session session) {
    renameSession(session);
  }

  void requestDelete(Session session) {
    requestDeleteSession(session);
  }

  boolean requestDeleteMany(List<Session> sessions) {
    return requestDeleteSessions(sessions);
  }

  void setArchived(Session session, boolean archived) {
    setSessionArchived(session, archived);
  }

  void setArchivedMany(List<Session> sessions, boolean archived) {
    setSessionsArchived(sessions, archived);
  }
}
