package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.List;

/**
 * 预览场景声明：把 {@code -Dfablecode.preview=<name>} 解析成工作台要应用的一组状态。
 *
 * <p>
 * 只描述数据，不碰控件：场景名到 fixture 的映射集中在这里，生产路径不会用到。
 * 工作台的面板 / 抽屉 id 仍由 {@link Workbench} 定义，避免预览层自造一套标识。
 * </p>
 *
 * @param sessionTitle       会话页签标题
 * @param items              会话条目
 * @param state              会话状态
 * @param left               左栏面板 id
 * @param leftEmptyWorkspace 是否展示空工作区
 * @param leftEmptySessions  是否展示空会话列表
 * @param right              是否展开右侧 Git 面板
 * @param graph              右侧面板是否展示提交图（{@code right} 必须同时为 true）
 * @param graphDetail        提交图是否直接进入第一条提交的详情（{@code graph} 必须同时为 true）
 * @param drawer             要展开的抽屉 id；{@code null} 表示不展开
 * @param settings           是否打开设置页签
 * @param settingsPane       设置页签的分区 id
 * @param agentsState        Agents 分区状态
 * @param mode               输入器当前模式
 * @param git                Git 快照
 * @param files              要打开的文件页签
 * @param activeFile         最终激活的文件页签；{@code null} 表示不指定
 * @param jump               会话跳转到指定条目的距离（0 表示不跳）
 * @param branchError        分支条错误文案
 */
record PreviewScene(String sessionTitle, List<ConversationItem> items,
                    SessionState state, String left, boolean leftEmptyWorkspace,
                    boolean leftEmptySessions, boolean right, boolean graph, boolean graphDetail,
                    String drawer,
                    boolean settings, String settingsPane, String agentsState,
                    String mode, GitSnapshot git,
                    List<String> files, String activeFile, int jump,
                    String branchError) {

  /**
   * 解析场景名。
   *
   * @param name 场景名；未知值按标准会话处理
   * @return 场景声明
   */
  static PreviewScene of(String name) {
    String title = "Refactor cancel flow";
    String left = Workbench.PANEL_WORKSPACE;
    boolean emptyWorkspace = false;
    boolean emptySessions = false;
    boolean right = false;
    boolean graph = false;
    boolean graphDetail = false;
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

    List<ConversationItem> items = PreviewFixtures.standard();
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
        left = Workbench.PANEL_SESSIONS;
        emptySessions = true;
      }
      case "long" -> {
        title = "Permission round-trip";
        items = PreviewFixtures.longThread();
      }
      case "running" -> {
        items = PreviewFixtures.running();
        state = SessionState.RUNNING;
        drawer = Workbench.DRAWER_OUTPUT;
      }
      case "activity-thinking" -> {
        items = PreviewFixtures.running();
        state = SessionState.RUNNING;
        drawer = Workbench.DRAWER_OUTPUT;
      }
      case "activity-waiting", "activity-responding" -> {
        items = PreviewFixtures.running();
        state = SessionState.RUNNING;
        drawer = Workbench.DRAWER_OUTPUT;
      }
      case "jump" -> {
        items = PreviewFixtures.longThread();
        state = SessionState.RUNNING;
        drawer = Workbench.DRAWER_OUTPUT;
        jump = 2;
      }
      case "permission" -> {
        items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("standard"));
        state = SessionState.WAITING;
        drawer = Workbench.DRAWER_OUTPUT;
      }
      case "permission-custom" -> {
        items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("custom"));
        state = SessionState.WAITING;
        drawer = Workbench.DRAWER_OUTPUT;
      }
      case "permission-none" -> {
        items = PreviewFixtures.permission(PreviewFixtures.approvalOptions("none"));
        state = SessionState.WAITING;
        drawer = Workbench.DRAWER_OUTPUT;
      }
      case "question" -> {
        items = PreviewFixtures.question();
        state = SessionState.WAITING_QUESTION;
        drawer = Workbench.DRAWER_OUTPUT;
      }
      case "mode-build" -> mode = "build";
      case "mode-plan" -> mode = "plan";
      case "failed" -> {
        items = PreviewFixtures.failed();
        state = SessionState.FAILED;
        drawer = Workbench.DRAWER_LOGS;
      }
      case "console" -> drawer = Workbench.DRAWER_CONSOLE;
      case "notes" -> items = PreviewFixtures.notes();
      case "git" -> {
        right = true;
        drawer = Workbench.DRAWER_LOGS;
      }
      case "git-clean" -> {
        right = true;
        git = PreviewFixtures.gitClean();
      }
      case "git-graph" -> {
        right = true;
        graph = true;
      }
      case "git-graph-detail" -> {
        right = true;
        graph = true;
        graphDetail = true;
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
      case "settings-console" -> {
        settings = true;
        settingsPane = SettingsPane.PANE_CONSOLE;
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
      case "drawer" -> drawer = Workbench.DRAWER_OUTPUT;
      default -> {
        // standard 及其它未知值都落在标准会话
      }
    }
    return new PreviewScene(title, items, state, left, emptyWorkspace, emptySessions, right,
        graph, graphDetail, drawer, settings, settingsPane, agentsState, mode, git, files,
        activeFile, jump, branchError);
  }
}
