package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.git.GitService;
import com.fablecode.git.GitStatus;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogRedactor;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.workspace.WorkspaceService;
import com.fablecode.workspace.WorkspaceSnapshot;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FNotice;
import com.fableui.ui.components.FNoticeCenter;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Workbench 的 Git 写操作：分支切换、fetch / pull / merge / commit / push、回滚与删除未跟踪。
 *
 * <p>
 * 控制器只做「确认 → 后台执行 → 完成后重扫」；面板、覆盖层、任务中心、执行器与通知都由
 * {@link Host} 注入，不直接持有 Workbench。分支切换期间的门禁对工作区切换和自动刷新可见，
 * 避免两个写操作同时改仓库。所有失败都在 Git 面板就地提示，不弹窗、不铺 dim。
 * </p>
 */
final class WorkbenchGitActions {

  /** Workbench 侧的能力与状态。 */
  interface Host {

    /**
     * 是否预览模式（预览不写盘、不执行 Git）。
     *
     * @return true 表示预览
     */
    boolean previewMode();

    /**
     * 当前工作区根目录。
     *
     * @return 根目录；没有打开时返回 {@code null}
     */
    Path projectRoot();

    /**
     * 当前工作区快照。
     *
     * @return 快照；尚未扫描时返回 {@code null}
     */
    WorkspaceSnapshot workspace();

    /**
     * 当前会话控制器（可能为空）。
     *
     * @return 控制器
     */
    SessionController sessionController();

    /**
     * 右栏 Git 面板。
     *
     * @return 面板
     */
    GitPanelView panel();

    /**
     * 标题栏分支切换器。
     *
     * @return 切换器
     */
    BranchSwitcherView switcher();

    /**
     * 模态弹窗的压暗层。
     *
     * @return 覆盖层
     */
    StackPane overlay();

    /**
     * 状态栏后台任务中心。
     *
     * @return 任务中心
     */
    BackgroundTasks backgroundTasks();

    /**
     * Git 写操作执行器。
     *
     * @return 执行器
     */
    ExecutorService workspaceExecutor();

    /**
     * 工作区 / Git 服务。
     *
     * @return 服务
     */
    WorkspaceService workspaceService();

    /**
     * 右上角通知中心。
     *
     * @return 通知中心
     */
    FNoticeCenter notices();

    /**
     * 临时禁用工作台交互（分支切换期间）。
     *
     * @param disabled true 表示禁用
     */
    void setInteractionDisabled(boolean disabled);

    /**
     * 禁用 / 恢复右栏 Git 工具按钮。
     *
     * @param disabled true 表示禁用
     */
    void setToolsDisabled(boolean disabled);

    /** 完成后重新扫描工作区与 Git 状态。 */
    void refreshWorkspace();
  }

  /** 宿主。 */
  private final Host host;

  /** 分支切换确认框是否已经弹出（防止重复点击叠加）。 */
  private boolean branchSwitchPending;

  /** 新建分支对话框是否已经弹出。 */
  private boolean branchCreatePending;

  /** 分支切换进行中：工作区切换与自动刷新都要让路。 */
  private boolean branchSwitching;

  /** 任一 Git 写操作进行中：同一仓库不允许并发写。 */
  private boolean gitSyncRunning;

  /** 当前分支切换确认框。 */
  private FxDialog branchDialog;

  /**
   * 构造。
   *
   * @param host 宿主能力
   */
  WorkbenchGitActions(Host host) {
    this.host = host;
  }

  /**
   * 分支切换进行中。
   *
   * @return true 表示正在切分支
   */
  boolean branchSwitching() {
    return branchSwitching;
  }

  /** 关闭时收起尚未完成的确认框。 */
  void close() {
    if (branchDialog != null) {
      branchDialog.hide();
    }
  }

  /**
   * 请求切换分支：脏工作区 / 运行中的任务按原型 §8.3 出确认框。
   *
   * @param target 目标分支
   */
  void requestBranchSwitch(String target) {
    WorkspaceSnapshot workspace = host.workspace();
    if (host.previewMode() || target == null || target.isBlank() || workspace == null
        || branchSwitchPending || branchSwitching) {
      return;
    }
    String current = workspace.branch();
    if (target.equals(current)) {
      return;
    }
    SessionController controller = host.sessionController();
    boolean agentBusy = controller != null && controller.isBusy();
    boolean allowDuringTask = SettingsRuntime.current().git().allowSwitchDuringAgentTask();
    // 偏好允许时不再把「任务运行中」当作阻止条件；默认仍阻止。
    boolean running = agentBusy && !allowDuringTask;
    if (running) {
      AppLog.warn(LogChannel.GIT, "branch_switch_blocked reason=agent_busy to={0}", target);
    } else if (agentBusy) {
      AppLog.info(LogChannel.GIT, "branch_switch_allowed reason=agent_busy to={0}", target);
    }
    GitStatus git = workspace.git();
    boolean dirty = git != null && !git.clean();
    int changes = git == null ? 0 : git.changes().size();
    // 干净且空闲时直接切换；只有风险或阻止状态需要确认界面。
    if (!running && !dirty) {
      performBranchSwitch(target, current, false);
      return;
    }

    Path root = host.projectRoot();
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
        .icon(icon(running ? LucideIcon.Glyph.ALERT_CIRCLE : LucideIcon.Glyph.ALERT,
            running ? "fx-branch-danger-icon" : "fx-branch-warning-icon"));

    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        branchCompareLabel(current, false),
        icon(LucideIcon.Glyph.CHEVRON_RIGHT, "fx-branch-compare-arrow"),
        icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        branchCompareLabel(target, true));
    compare.getStyleClass().add("fx-branch-compare");
    VBox.setMargin(compare, new javafx.geometry.Insets(2, 0, 0, 0));
    dialog.addContent(compare);
    if (dirty) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_NOTE, changes));
      note.getStyleClass().add("fx-branch-note");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(icon(LucideIcon.Glyph.ALERT, "fx-branch-warning-icon"));
      dialog.addContent(note);
    }
    if (running) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(icon(LucideIcon.Glyph.ALERT_CIRCLE, "fx-branch-danger-icon"));
      dialog.addContent(note);
    }

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> {
      branchSwitchPending = false;
      dialog.hide();
    });
    dialog.onClosed(() -> branchSwitchPending = false);
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_SWITCH_ACTION));
    confirm.setDisable(running);
    confirm.setOnAction(event -> {
      branchSwitchPending = false;
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performBranchSwitch(target, current, dirty);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    branchDialog = dialog;
    dialog.show(host.overlay());
  }

  /**
   * 请求新建分支：先弹名字输入框（预览 / 切换中 / Git 写操作中直接忽略）。
   *
   * <p>新建 = 从当前分支拉一条新分支并切过去，未提交的更改会跟着过去。名字先按
   * {@link GitService#isValidBranchName(String)} 校验，确认后由服务端再复检重名与源分支。</p>
   */
  void requestBranchCreate() {
    if (host.previewMode() || branchSwitchPending || branchSwitching || gitSyncRunning) {
      return;
    }
    Path root = host.projectRoot();
    WorkspaceSnapshot workspace = host.workspace();
    if (root == null || workspace == null) {
      return;
    }
    String current = workspace.branch();
    SessionController controller = host.sessionController();
    boolean agentBusy = controller != null && controller.isBusy();
    boolean allowDuringTask = SettingsRuntime.current().git().allowSwitchDuringAgentTask();
    boolean running = agentBusy && !allowDuringTask;
    GitStatus git = workspace.git();
    boolean dirty = git != null && !git.clean();

    FTextField field = new FTextField();
    field.setMaxWidth(Double.MAX_VALUE);
    field.setPromptText(I18n.get(I18nKeys.UI_GIT_CREATE_PROMPT));
    Label hint = new Label(I18n.get(I18nKeys.UI_GIT_CREATE_INVALID));
    hint.getStyleClass().add("fx-branch-note");
    hint.setWrapText(true);
    hint.setVisible(false);
    hint.setManaged(false);
    VBox content = new VBox(8, field, hint);

    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_CREATE_TITLE),
        I18n.get(I18nKeys.UI_GIT_CREATE_SUBTITLE, current))
        .size(FxDialog.Size.MEDIUM)
        .tone(running ? FxDialog.Tone.DANGER : FxDialog.Tone.ACCENT);
    dialog.setContent(content);
    if (dirty) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_NOTE, git.changes().size()));
      note.getStyleClass().add("fx-branch-note");
      note.setWrapText(true);
      note.setGraphic(icon(LucideIcon.Glyph.ALERT, "fx-branch-warning-icon"));
      dialog.addContent(note);
    }
    if (running) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_CREATE_RUNNING));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setGraphic(icon(LucideIcon.Glyph.ALERT_CIRCLE, "fx-branch-danger-icon"));
      dialog.addContent(note);
    }

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_CREATE_ACTION));
    confirm.setDisable(true);
    // 输入法组合期间不要抢先判定：只在文本真正变化时重算可用性与提示。
    field.textProperty().addListener((observable, oldValue, value) -> {
      String name = value == null ? "" : value.trim();
      boolean valid = GitService.isValidBranchName(name);
      boolean exists = valid && workspace.branches().contains(name);
      confirm.setDisable(running || !valid || exists);
      boolean showHint = !name.isEmpty() && (!valid || exists);
      hint.setText(I18n.get(exists ? I18nKeys.UI_GIT_CREATE_EXISTS : I18nKeys.UI_GIT_CREATE_INVALID));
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
      if (name.isEmpty()) {
        return;
      }
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performBranchCreate(name, current, dirty);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    branchDialog = dialog;
    branchCreatePending = true;
    dialog.onClosed(() -> branchCreatePending = false);
    dialog.show(host.overlay());
    javafx.application.Platform.runLater(field::requestFocus);
  }

  /**
   * 后台执行 {@code git switch -c}，完成后重扫；失败在分支条下显示摘要。
   *
   * @param name           新分支名
   * @param current        源分支
   * @param dirtyConfirmed 是否已确认未提交更改会跟过去
   */
  private void performBranchCreate(String name, String current, boolean dirtyConfirmed) {
    Path root = host.projectRoot();
    if (root == null || branchSwitching) {
      return;
    }
    SessionController controller = host.sessionController();
    if (controller != null && controller.isBusy()
        && !SettingsRuntime.current().git().allowSwitchDuringAgentTask()) {
      AppLog.warn(LogChannel.GIT, "branch_create_blocked reason=agent_busy to={0}", name);
      host.switcher().showError(I18n.get(I18nKeys.UI_GIT_CREATE_RUNNING));
      return;
    }
    branchSwitching = true;
    host.switcher().showError("");
    host.setInteractionDisabled(true);
    host.backgroundTasks().begin(Workbench.TASK_BRANCH_SWITCH,
        BackgroundTasks.PRIORITY_BRANCH_SWITCH, I18nKeys.UI_STATUS_TASK_CREATING_BRANCH);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().createBranch(root, name, current, dirtyConfirmed);
      Platform.runLater(() -> {
        branchSwitching = false;
        host.setInteractionDisabled(false);
        host.backgroundTasks().end(Workbench.TASK_BRANCH_SWITCH);
        if (result.ok()) {
          if (controller != null) {
            controller.branchSwitched(name, dirtyConfirmed);
          }
        } else {
          if (controller != null) {
            controller.branchSwitchFailed(name, result.messageKey());
          }
          String summary = I18n.get(result.messageKey());
          String detail = LogRedactor.redact(result.message());
          host.switcher().showError(summary + (detail.isBlank() ? "" : "\n"
              + detail.substring(0, Math.min(500, detail.length()))));
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 后台执行 git switch，完成后重扫；失败在分支条下显示摘要。
   *
   * @param target 目标分支
   */
  private void performBranchSwitch(String target, String current, boolean dirtyConfirmed) {
    Path root = host.projectRoot();
    if (root == null || branchSwitching) {
      return;
    }
    // Stop 后 UI 先回 IDLE，控制器在协议终态到达前仍忙，必须检查控制器真状态。
    // 例外：设置页显式允许 Agent 任务中切换时，确认框已经承担风险提示。
    SessionController controller = host.sessionController();
    if (controller != null && controller.isBusy()
        && !SettingsRuntime.current().git().allowSwitchDuringAgentTask()) {
      AppLog.warn(LogChannel.GIT, "branch_switch_blocked reason=agent_busy to={0}", target);
      host.switcher().showError(I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      return;
    }
    branchSwitching = true;
    host.switcher().showError("");
    host.setInteractionDisabled(true);
    host.backgroundTasks().begin(Workbench.TASK_BRANCH_SWITCH,
        BackgroundTasks.PRIORITY_BRANCH_SWITCH, I18nKeys.UI_STATUS_TASK_SWITCHING_BRANCH);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().switchBranch(root, target, current, dirtyConfirmed);
      Platform.runLater(() -> {
        branchSwitching = false;
        host.setInteractionDisabled(false);
        host.backgroundTasks().end(Workbench.TASK_BRANCH_SWITCH);
        if (result.ok()) {
          if (controller != null) {
            controller.branchSwitched(target, dirtyConfirmed);
          }
        } else {
          if (controller != null) {
            controller.branchSwitchFailed(target, result.messageKey());
          }
          String summary = I18n.get(result.messageKey());
          String detail = LogRedactor.redact(result.message());
          host.switcher().showError(summary + (detail.isBlank() ? "" : "\n"
              + detail.substring(0, Math.min(500, detail.length()))));
        }
        // 外部 Git 也可能改变状态；成功与失败都重新读取，避免界面保留旧快照。
        host.refreshWorkspace();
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
  void performGitOperation(String operation, String message) {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    String text = message == null ? "" : message.strip();
    if ("commit".equals(operation) && text.isBlank()) {
      // 提交区可能被收起：先展开输入框，再就地提示。
      host.panel().revealCommitArea();
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_MESSAGE));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    // Git 操作进行中禁用全部工具按钮：同一仓库并发跑多个写操作会互相踩踏，
    // 让用户看到按钮不可用，而不是点了才得到一句 busy 提示。
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        gitTaskKey(operation));
    host.workspaceExecutor().execute(() -> {
      var result = switch (operation) {
        case "fetch" -> host.workspaceService().fetch(root);
        case "pull" -> host.workspaceService().pull(root);
        case "commit" -> host.workspaceService().commit(root, text);
        case "push" -> host.workspaceService().push(root);
        default -> host.workspaceService().merge(root);
      };
      Platform.runLater(() -> {
        gitSyncRunning = false;
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (result.ok()) {
          if ("commit".equals(operation)) {
            host.panel().clearCommitMessage();
          }
          AppLog.info(LogChannel.GIT, "git_sync_done op={0} output={1}", operation,
              LogRedactor.redact(result.message()));
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              gitSuccessText(operation));
        } else {
          String detail = LogRedactor.redact(result.message());
          String reason = detail.isBlank() ? "git"
              : detail.substring(0, Math.min(300, detail.length()));
          String summary = I18n.get(I18nKeys.UI_GIT_SYNC_FAILED,
              gitOperationLabel(operation), reason);
          host.panel().showSyncError(summary);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              summary);
        }
        host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
        host.refreshWorkspace();
      });
    });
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
  void requestRollback(List<String> paths) {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || paths == null || paths.isEmpty()) {
      return;
    }
    if (gitSyncRunning) {
      // 与工具栏同一套并发约束：同一仓库不能同时跑两个写操作。
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    GitSnapshot snapshot = host.panel().snapshot();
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
        .icon(icon(LucideIcon.Glyph.UNDO, "fx-branch-danger-icon"));
    dialog.addContent(dangerFileList(paths));
    if (!added.isEmpty()) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_ROLLBACK_DELETE_NOTE, added.size()));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(icon(LucideIcon.Glyph.ALERT_CIRCLE, "fx-branch-danger-icon"));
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
    dialog.show(host.overlay());
  }

  /**
   * 右键删除未跟踪文件：确认后删除（不可撤销）。
   *
   * @param paths 选中的未跟踪文件（相对仓库根）
   */
  void requestDeleteUntracked(List<String> paths) {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || paths == null || paths.isEmpty()) {
      return;
    }
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_DELETE_TITLE),
            I18n.get(I18nKeys.UI_GIT_DELETE_BODY, paths.size()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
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
    dialog.show(host.overlay());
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
  private static Node dangerFileList(List<String> paths) {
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
    host.setToolsDisabled(true);
    host.panel().setBusy(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_ROLLING_BACK);
    int total = restore.size() + delete.size();
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().rollback(root, restore, delete);
      Platform.runLater(() -> {
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_ROLLBACK_OK, total));
        } else {
          String detail = LogRedactor.redact(result.message());
          String reason = detail.isBlank() ? "git"
              : detail.substring(0, Math.min(300, detail.length()));
          String summary = I18n.get(I18nKeys.UI_GIT_ROLLBACK_FAILED, reason);
          host.panel().showSyncError(summary);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              summary);
        }
        host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
        host.refreshWorkspace();
      });
    });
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
   * 造一个 Lucide 图标。
   *
   * @param glyph 图标
   * @param style 样式类
   * @return 图标节点
   */
  private static FIcon icon(LucideIcon.Glyph glyph, String style) {
    return FIcon.of(glyph, style);
  }
}
