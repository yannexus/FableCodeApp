package com.fablecode.ui.shell;

import com.fablecode.git.GitService;
import com.fablecode.git.GitStatus;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogRedactor;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.workspace.WorkspaceSnapshot;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FTextField;
import com.fablecode.ui.shell.WorkbenchModel.Branch;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import java.nio.file.Path;
import java.util.List;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Git 分支操作：切换 / 检出远程分支、合并、新建、重命名、删除本地与远程分支。
 */
final class WorkbenchGitBranchActions {

  /** 共享上下文。 */
  private final WorkbenchGitSupport support;

  /** 宿主。 */
  private final WorkbenchGitActions.Host host;

  /**
   * 构造。
   *
   * @param support 共享上下文
   */
  WorkbenchGitBranchActions(WorkbenchGitSupport support) {
    this.support = support;
    this.host = support.host();
  }

  /**
   * 请求切换分支：脏工作区 / 运行中的任务按原型 §8.3 出确认框。
   *
   * @param target 目标分支
   */
  void requestBranchSwitch(String target) {
    requestCheckout(target, false);
  }

  /**
   * 请求检出远程分支（本地有同名分支时等价于切过去）。
   *
   * @param ref 远程分支全名，如 {@code origin/feature}
   */
  void requestRemoteCheckout(String ref) {
    requestCheckout(ref, true);
  }

  /**
   * 切换 / 检出共用的确认流程：干净且空闲时直接执行，否则按风险出确认框。
   *
   * @param target 本地分支名或远程分支全名
   * @param remote 是否远程分支
   */
  private void requestCheckout(String target, boolean remote) {
    WorkspaceSnapshot workspace = host.workspace();
    if (host.previewMode() || target == null || target.isBlank() || workspace == null
        || support.branchSwitchPending() || support.branchSwitching()) {
      return;
    }
    String current = workspace.branch();
    if (remote) {
      if (!workspace.remoteBranches().contains(target)) {
        return;
      }
    } else if (target.equals(current)) {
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
      performCheckout(target, current, false, remote, false);
      return;
    }

    Path root = host.projectRoot();
    support.branchSwitchPending(true);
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
        .icon(WorkbenchGitSupport.icon(
            running ? LucideIcon.Glyph.ALERT_CIRCLE : LucideIcon.Glyph.ALERT,
            running ? "fx-branch-danger-icon" : "fx-branch-warning-icon"));

    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(WorkbenchGitSupport.icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        WorkbenchGitSupport.branchCompareLabel(current, false),
        WorkbenchGitSupport.icon(LucideIcon.Glyph.CHEVRON_RIGHT, "fx-branch-compare-arrow"),
        WorkbenchGitSupport.icon(remote ? LucideIcon.Glyph.DOWNLOAD : LucideIcon.Glyph.GIT,
            "fx-branch-compare-icon"),
        WorkbenchGitSupport.branchCompareLabel(target, true));
    compare.getStyleClass().add("fx-branch-compare");
    VBox.setMargin(compare, new javafx.geometry.Insets(2, 0, 0, 0));
    dialog.addContent(compare);
    if (dirty) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_NOTE, changes));
      note.getStyleClass().add("fx-branch-note");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT,
          "fx-branch-warning-icon"));
      dialog.addContent(note);
    }
    if (running) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT_CIRCLE,
          "fx-branch-danger-icon"));
      dialog.addContent(note);
    }

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> {
      support.branchSwitchPending(false);
      dialog.hide();
    });
    dialog.onClosed(() -> support.branchSwitchPending(false));
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_SWITCH_ACTION));
    confirm.setDisable(running);
    confirm.setOnAction(event -> {
      support.branchSwitchPending(false);
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performCheckout(target, current, dirty, remote, false);
      }
    });
    dialog.addAction(cancel);
    if (dirty && !running) {
      // 脏工作区提供第三条路：先 stash（含未跟踪）再切换，避免制造临时提交。
      FButton stashSwitch = FButton.of(I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_ACTION));
      stashSwitch.setOnAction(event -> {
        support.branchSwitchPending(false);
        dialog.hide();
        if (java.util.Objects.equals(root, host.projectRoot())) {
          performCheckout(target, current, dirty, remote, true);
        }
      });
      dialog.addAction(stashSwitch);
    }
    dialog.addAction(confirm);
    support.branchDialog(dialog);
    dialog.show(host.overlay());
  }

  /**
   * 请求删除分支：本地给普通确认（未合并时再升一级强制删除），远程给独立的危险确认。
   *
   * @param branch 分支
   */
  void requestBranchDelete(WorkbenchModel.Branch branch) {
    WorkspaceSnapshot workspace = host.workspace();
    if (host.previewMode() || branch == null || workspace == null || branch.current()
        || support.branchSwitchPending() || support.branchSwitching()
        || support.gitSyncRunning()) {
      return;
    }
    if (branch.remote()) {
      confirmDeleteRemote(branch.name());
      return;
    }
    confirmDelete(branch.name(), workspace.branch(), false);
  }

  /**
   * 请求把当前分支合并进指定本地分支（先切到目标分支再 merge）。
   *
   * <p>先后台跑一次 {@code merge-tree} 预演：会冲突就只列出文件、什么都不动，
   * 让用户决定取消还是照旧合并；预演不可用（git 太旧）时按老路径直接弹确认。</p>
   *
   * @param target 目标分支
   */
  void requestBranchMerge(WorkbenchModel.Branch target) {
    WorkspaceSnapshot workspace = host.workspace();
    if (host.previewMode() || target == null || target.remote() || workspace == null
        || support.branchSwitchPending() || support.branchSwitching()
        || support.gitSyncRunning()) {
      return;
    }
    String current = workspace.branch();
    if (target.current() || target.name().equals(current)) {
      return;
    }
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    String targetName = target.name();
    support.branchSwitchPending(true);
    host.backgroundTasks().begin(Workbench.TASK_BRANCH_PREVIEW,
        BackgroundTasks.PRIORITY_BRANCH_SWITCH, I18nKeys.UI_STATUS_TASK_PREVIEWING_MERGE);
    host.workspaceExecutor().execute(() -> {
      GitService.MergePreview preview;
      try {
        preview = host.workspaceService().previewMerge(root, targetName, current);
      } catch (RuntimeException failure) {
        // 预演只是加速判断，不能因为它自己出错就把合并卡住：退回「无法预判」。
        preview = new GitService.MergePreview(false, java.util.List.of(),
            String.valueOf(failure.getMessage()));
      }
      GitService.MergePreview result = preview;
      Platform.runLater(() -> {
        host.backgroundTasks().end(Workbench.TASK_BRANCH_PREVIEW);
        if (!java.util.Objects.equals(root, host.projectRoot())) {
          support.branchSwitchPending(false);
          return;
        }
        // 预演本身不需要界面等待：它只读对象库，不会改工作区。
        confirmBranchMerge(current, targetName, result);
      });
    });
  }

  /**
   * 合并确认框：预演干净时是普通确认，预演出冲突时改列冲突文件并降级为 danger。
   *
   * @param source  源分支（当前分支）
   * @param target  目标分支
   * @param preview 预演结果
   */
  private void confirmBranchMerge(String source, String target,
                                  GitService.MergePreview preview) {
    Path root = host.projectRoot();
    WorkspaceSnapshot workspace = host.workspace();
    if (root == null || workspace == null) {
      support.branchSwitchPending(false);
      return;
    }
    SessionController controller = host.sessionController();
    boolean agentBusy = controller != null && controller.isBusy();
    boolean allowDuringTask = SettingsRuntime.current().git().allowSwitchDuringAgentTask();
    boolean running = agentBusy && !allowDuringTask;
    GitStatus git = workspace.git();
    boolean dirty = git != null && !git.clean();
    boolean conflicts = preview.supported() && !preview.clean();

    support.branchSwitchPending(true);
    String title = conflicts
        ? I18n.get(I18nKeys.UI_GIT_MERGE_CONFLICT_TITLE)
        : I18n.get(I18nKeys.UI_GIT_MERGE_TITLE);
    String subtitle = conflicts
        ? I18n.get(I18nKeys.UI_GIT_MERGE_CONFLICT_SUBTITLE, source, target,
            preview.conflicts().size())
        : I18n.get(I18nKeys.UI_GIT_MERGE_SUBTITLE, source, target);
    FxDialog dialog = FxDialog.of(title, subtitle)
        .size(FxDialog.Size.MEDIUM)
        .tone(running || conflicts ? FxDialog.Tone.DANGER
            : dirty ? FxDialog.Tone.WARN : FxDialog.Tone.ACCENT)
        .icon(WorkbenchGitSupport.icon(
            running || conflicts ? LucideIcon.Glyph.ALERT_CIRCLE : LucideIcon.Glyph.GIT_MERGE,
            running || conflicts ? "fx-branch-danger-icon" : "fx-branch-compare-icon"));

    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(WorkbenchGitSupport.icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        WorkbenchGitSupport.branchCompareLabel(source, false),
        WorkbenchGitSupport.icon(LucideIcon.Glyph.CHEVRON_RIGHT, "fx-branch-compare-arrow"),
        WorkbenchGitSupport.icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        WorkbenchGitSupport.branchCompareLabel(target, true));
    compare.getStyleClass().add("fx-branch-compare");
    VBox.setMargin(compare, new javafx.geometry.Insets(2, 0, 0, 0));
    dialog.addContent(compare);
    if (conflicts) {
      dialog.addContent(WorkbenchGitSupport.dangerFileList(preview.conflicts()));
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_MERGE_CONFLICT_NOTE, source, target,
          preview.conflicts().size()));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT_CIRCLE,
          "fx-branch-danger-icon"));
      dialog.addContent(note);
    }
    if (dirty) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_NOTE, git.changes().size()));
      note.getStyleClass().add("fx-branch-note");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT,
          "fx-branch-warning-icon"));
      dialog.addContent(note);
    }
    if (running) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT_CIRCLE,
          "fx-branch-danger-icon"));
      dialog.addContent(note);
    }

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> {
      support.branchSwitchPending(false);
      dialog.hide();
    });
    dialog.onClosed(() -> support.branchSwitchPending(false));
    FButton confirm = FButton.of(I18n.get(conflicts
        ? I18nKeys.UI_GIT_MERGE_CONFLICT_ACTION : I18nKeys.UI_GIT_MERGE_ACTION, target));
    confirm.setDisable(running);
    confirm.setOnAction(event -> {
      support.branchSwitchPending(false);
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performBranchMerge(source, target, dirty);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    support.branchDialog(dialog);
    dialog.show(host.overlay());
  }

  /**
   * 请求重命名本地分支：名字输入与实时预检都在对话框里，确认后由服务端复检。
   *
   * <p>改名不动工作区与 HEAD 的提交，所以不弹脏工作区确认；当前分支也允许改名。</p>
   *
   * @param branch 分支
   */
  void requestBranchRename(WorkbenchModel.Branch branch) {
    WorkspaceSnapshot workspace = host.workspace();
    if (host.previewMode() || branch == null || branch.remote() || workspace == null
        || support.branchSwitchPending() || support.branchSwitching()
        || support.gitSyncRunning()) {
      return;
    }
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    String current = workspace.branch();
    List<String> local = workspace.branches();

    FTextField field = new FTextField();
    field.setMaxWidth(Double.MAX_VALUE);
    field.setText(branch.name());
    field.setPromptText(I18n.get(I18nKeys.UI_GIT_RENAME_PROMPT));
    Label hint = new Label(I18n.get(I18nKeys.UI_GIT_RENAME_INVALID));
    hint.getStyleClass().add("fx-branch-note");
    hint.setWrapText(true);
    hint.setVisible(false);
    hint.setManaged(false);
    VBox content = new VBox(8, field, hint);

    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_RENAME_TITLE),
        I18n.get(I18nKeys.UI_GIT_RENAME_SUBTITLE, branch.name()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT);
    dialog.setContent(content);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_RENAME_ACTION));
    field.textProperty().addListener((observable, oldValue, value) -> {
      String name = value == null ? "" : value.trim();
      boolean valid = GitService.isValidBranchName(name);
      boolean exists = valid && !name.equals(branch.name()) && local.contains(name);
      boolean same = valid && name.equals(branch.name());
      confirm.setDisable(!valid || exists || same);
      String key = exists ? I18nKeys.UI_GIT_RENAME_EXISTS
          : same ? I18nKeys.UI_GIT_RENAME_SAME : I18nKeys.UI_GIT_RENAME_INVALID;
      boolean showHint = !name.isEmpty() && (!valid || exists || same);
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
      if (name.isEmpty() || name.equals(branch.name())) {
        return;
      }
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performBranchRename(branch.name(), name, current);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    support.branchDialog(dialog);
    support.branchCreatePending(true);
    dialog.onClosed(() -> support.branchCreatePending(false));
    dialog.show(host.overlay());
    Platform.runLater(field::selectAll);
  }

  private void confirmDelete(String name, String current, boolean force) {
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    support.branchSwitchPending(true);
    String title = I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_TITLE);
    String subtitle = I18n.get(force ? I18nKeys.UI_GIT_BRANCH_DELETE_UNMERGED
        : I18nKeys.UI_GIT_BRANCH_DELETE_BODY, name);
    FxDialog dialog = FxDialog.of(title, subtitle)
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(WorkbenchGitSupport.icon(LucideIcon.Glyph.TRASH, "fx-branch-compare-icon"),
        WorkbenchGitSupport.branchCompareLabel(name, true));
    compare.getStyleClass().add("fx-branch-compare");
    dialog.addContent(compare);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> {
      support.branchSwitchPending(false);
      dialog.hide();
    });
    dialog.onClosed(() -> support.branchSwitchPending(false));
    FButton confirm = FButton.of(I18n.get(force
        ? I18nKeys.UI_GIT_BRANCH_DELETE_FORCE_ACTION : I18nKeys.UI_GIT_BRANCH_DELETE_ACTION));
    confirm.setOnAction(event -> {
      support.branchSwitchPending(false);
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performBranchDelete(name, current, force);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    support.branchDialog(dialog);
    dialog.show(host.overlay());
  }

  /**
   * 删除远程分支的确认框：远程侧不可回退，单独一套文案与按钮。
   *
   * @param ref 远程分支全名
   */
  private void confirmDeleteRemote(String ref) {
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    support.branchSwitchPending(true);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_DELETE_REMOTE_TITLE),
        I18n.get(I18nKeys.UI_GIT_DELETE_REMOTE_BODY, ref))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT_CIRCLE,
            "fx-branch-danger-icon"));
    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(WorkbenchGitSupport.icon(LucideIcon.Glyph.DOWNLOAD, "fx-branch-compare-icon"),
        WorkbenchGitSupport.branchCompareLabel(ref, true));
    compare.getStyleClass().add("fx-branch-compare");
    dialog.addContent(compare);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> {
      support.branchSwitchPending(false);
      dialog.hide();
    });
    dialog.onClosed(() -> support.branchSwitchPending(false));
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_DELETE_REMOTE_ACTION));
    confirm.setOnAction(event -> {
      support.branchSwitchPending(false);
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performRemoteDelete(ref);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    support.branchDialog(dialog);
    dialog.show(host.overlay());
  }

  /**
   * 请求新建分支：先弹名字输入框（预览 / 切换中 / Git 写操作中直接忽略）。
   *
   * <p>新建 = 从当前分支拉一条新分支并切过去，未提交的更改会跟着过去。名字先按
   * {@link GitService#isValidBranchName(String)} 校验，确认后由服务端再复检重名与源分支。</p>
   */
  void requestBranchCreate() {
    if (host.previewMode() || support.branchSwitchPending() || support.branchSwitching()
        || support.gitSyncRunning()) {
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
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT,
          "fx-branch-warning-icon"));
      dialog.addContent(note);
    }
    if (running) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_CREATE_RUNNING));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT_CIRCLE,
          "fx-branch-danger-icon"));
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
      hint.setText(I18n.get(exists ? I18nKeys.UI_GIT_CREATE_EXISTS
          : I18nKeys.UI_GIT_CREATE_INVALID));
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
    support.branchDialog(dialog);
    support.branchCreatePending(true);
    dialog.onClosed(() -> support.branchCreatePending(false));
    dialog.show(host.overlay());
    Platform.runLater(field::requestFocus);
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
    if (root == null || support.branchSwitching()) {
      return;
    }
    SessionController controller = host.sessionController();
    if (controller != null && controller.isBusy()
        && !SettingsRuntime.current().git().allowSwitchDuringAgentTask()) {
      AppLog.warn(LogChannel.GIT, "branch_create_blocked reason=agent_busy to={0}", name);
      support.branchNotice(FNotice.Level.WARNING, I18n.get(I18nKeys.UI_GIT_CREATE_RUNNING));
      return;
    }
    support.branchSwitching(true);
    host.setInteractionDisabled(true);
    host.backgroundTasks().begin(Workbench.TASK_BRANCH_SWITCH,
        BackgroundTasks.PRIORITY_BRANCH_SWITCH, I18nKeys.UI_STATUS_TASK_CREATING_BRANCH);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().createBranch(root, name, current, dirtyConfirmed);
      Platform.runLater(() -> {
        support.branchSwitching(false);
        host.setInteractionDisabled(false);
        host.backgroundTasks().end(Workbench.TASK_BRANCH_SWITCH);
        if (result.ok()) {
          if (controller != null) {
            controller.branchSwitched(name, dirtyConfirmed);
          }
          support.branchNotice(FNotice.Level.SUCCESS,
              I18n.get(I18nKeys.UI_GIT_CREATE_OK, name));
        } else {
          if (controller != null) {
            controller.branchSwitchFailed(name, result.messageKey());
          }
          String summary = I18n.get(result.messageKey());
          String detail = LogRedactor.redact(result.message());
          support.branchNotice(FNotice.Level.ERROR, summary + (detail.isBlank() ? "" : "\n"
              + detail.substring(0, Math.min(500, detail.length()))));
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 后台执行切换 / 检出远程分支，完成后重扫；失败在分支条下显示摘要。
   *
   * @param target         本地分支名或远程分支全名
   * @param current        源分支
   * @param dirtyConfirmed 是否已确认未提交更改风险
   * @param remote         是否远程分支
   * @param stashFirst     是否先 stash（含未跟踪）再切换
   */
  private void performCheckout(String target, String current, boolean dirtyConfirmed,
                               boolean remote, boolean stashFirst) {
    if (!support.beginBranchWrite(I18nKeys.UI_STATUS_TASK_SWITCHING_BRANCH)) {
      return;
    }
    SessionController controller = host.sessionController();
    // 远程检出后落到本地分支：短名就是远程引用里最后一段。
    String landed = remote ? target.substring(target.indexOf('/') + 1) : target;
    Path root = host.projectRoot();
    host.workspaceExecutor().execute(() -> {
      boolean stashed = false;
      if (stashFirst) {
        var stash = host.workspaceService().stashPush(root,
            I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_MESSAGE, landed), true);
        if (stash.ok()) {
          stashed = true;
        } else if (!I18nKeys.UI_GIT_STASH_NOTHING.equals(stash.messageKey())) {
          // stash 失败就不切换，工作区保持原样。
          Platform.runLater(() -> {
            support.endBranchWrite();
            support.branchNotice(FNotice.Level.ERROR,
                I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_FAILED,
                    WorkbenchGitSupport.gitDetail(stash.message())));
            host.refreshWorkspace();
          });
          return;
        }
      }
      final boolean didStash = stashed;
      var result = remote
          ? host.workspaceService().checkoutRemote(root, target, current, false)
          : host.workspaceService().switchBranch(root, target, current, false);
      Platform.runLater(() -> {
        support.endBranchWrite();
        if (result.ok()) {
          if (controller != null) {
            controller.branchSwitched(landed, didStash ? false : dirtyConfirmed);
          }
          support.branchNotice(FNotice.Level.SUCCESS, didStash
              ? I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_OK, landed)
              : I18n.get(I18nKeys.UI_GIT_SWITCH_OK, landed));
        } else {
          if (controller != null) {
            controller.branchSwitchFailed(landed, result.messageKey());
          }
          String error = WorkbenchGitSupport.branchErrorText(result);
          if (didStash) {
            error = error + " " + I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_PARTIAL);
          }
          support.branchNotice(FNotice.Level.ERROR, error);
        }
        // 外部 Git 也可能改变状态；成功与失败都重新读取，避免界面保留旧快照。
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 后台删除本地分支；被 Git 判为「未合并」时升级成强制删除确认。
   *
   * @param name    分支名
   * @param current 当前分支
   * @param force   是否强制删除
   */
  private void performBranchDelete(String name, String current, boolean force) {
    if (!support.beginBranchWrite(I18nKeys.UI_STATUS_TASK_DELETING_BRANCH)) {
      return;
    }
    Path root = host.projectRoot();
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().deleteBranch(root, name, current, force);
      Platform.runLater(() -> {
        support.endBranchWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_OK, name));
        } else if (I18nKeys.UI_GIT_BRANCH_DELETE_UNMERGED.equals(result.messageKey())
            && !force) {
          // 安全删除被拒：留一个明确的升级路径，不自动 -D。
          confirmDelete(name, current, true);
        } else {
          support.branchNotice(FNotice.Level.ERROR, WorkbenchGitSupport.branchErrorText(result));
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 后台删除远程分支；成功后顺手 prune 一次，让本地的 {@code origin/*} 引用同步消失。
   *
   * @param ref 远程分支全名
   */
  private void performRemoteDelete(String ref) {
    if (!support.beginBranchWrite(I18nKeys.UI_STATUS_TASK_DELETING_REMOTE_BRANCH)) {
      return;
    }
    Path root = host.projectRoot();
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().deleteRemoteBranch(root, ref);
      // push --delete 通常会自己删掉本地跟踪引用，但别的远程 / 陈旧引用还在，prune 兜一次底。
      if (result.ok()) {
        // 删除本身完成后通常还要走一次网络 prune，状态栏改显示更新远程引用。
        Platform.runLater(() -> host.backgroundTasks().begin(Workbench.TASK_BRANCH_SWITCH,
            BackgroundTasks.PRIORITY_BRANCH_SWITCH, I18nKeys.UI_STATUS_TASK_PRUNING_REMOTES));
      }
      var pruned = result.ok() ? host.workspaceService().pruneRemotes(root) : null;
      Platform.runLater(() -> {
        support.endBranchWrite();
        if (result.ok()) {
          if (pruned != null && !pruned.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_prune_failed detail={0}",
                LogRedactor.redact(pruned.message()));
          }
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_OK, ref));
        } else {
          support.branchNotice(FNotice.Level.ERROR, WorkbenchGitSupport.branchErrorText(result));
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 后台重命名本地分支。
   *
   * @param from    原分支名
   * @param to      新分支名
   * @param current 当前分支（用于服务端复检源分支未变）
   */
  private void performBranchRename(String from, String to, String current) {
    if (!support.beginBranchWrite(I18nKeys.UI_STATUS_TASK_RENAMING_BRANCH)) {
      return;
    }
    Path root = host.projectRoot();
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().renameBranch(root, from, to, current);
      Platform.runLater(() -> {
        support.endBranchWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_RENAME_OK, from, to));
        } else {
          support.branchNotice(FNotice.Level.ERROR, WorkbenchGitSupport.branchErrorText(result));
        }
        // 开关分支改了名字也要重扫：标题栏的分支名来自快照。
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 后台把源分支合并进目标分支；全程停在源分支，冲突也原地解决，不切换当前分支。
   *
   * @param source         源分支（合并前的当前分支）
   * @param target         目标分支
   * @param dirtyConfirmed 是否已确认未提交更改风险
   */
  private void performBranchMerge(String source, String target, boolean dirtyConfirmed) {
    if (!support.beginBranchWrite(I18nKeys.UI_STATUS_TASK_MERGING_BRANCH)) {
      return;
    }
    Path root = host.projectRoot();
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().mergeInto(root, source, target, dirtyConfirmed);
      Platform.runLater(() -> {
        support.endBranchWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_MERGE_INTO_OK, source, target));
        } else {
          // 冲突也在源分支上原地处理，没有切换分支，不需要通知会话分支变化。
          support.branchNotice(FNotice.Level.ERROR, WorkbenchGitSupport.branchErrorText(result));
        }
        host.refreshWorkspace();
      });
    });
  }
}
