package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitHistory;
import com.fablecode.git.GitRemote;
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
import com.fableui.ui.components.FCheckBox;
import com.fableui.ui.components.FField;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.ui.notify.FNoticeCenter;
import com.fableui.ui.components.FPasswordField;
import com.fableui.ui.components.FSelect;
import com.fableui.ui.components.FTextArea;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Workbench 的 Git 写操作：分支切换、fetch / pull / commit / push、回滚与删除未跟踪。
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
        || branchSwitchPending || branchSwitching) {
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
        icon(remote ? LucideIcon.Glyph.DOWNLOAD : LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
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
        performCheckout(target, current, dirty, remote, false);
      }
    });
    dialog.addAction(cancel);
    if (dirty && !running) {
      // 脏工作区提供第三条路：先 stash（含未跟踪）再切换，避免制造临时提交。
      FButton stashSwitch = FButton.of(I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_ACTION));
      stashSwitch.setOnAction(event -> {
        branchSwitchPending = false;
        dialog.hide();
        if (java.util.Objects.equals(root, host.projectRoot())) {
          performCheckout(target, current, dirty, remote, true);
        }
      });
      dialog.addAction(stashSwitch);
    }
    dialog.addAction(confirm);
    branchDialog = dialog;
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
        || branchSwitchPending || branchSwitching || gitSyncRunning) {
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
        || branchSwitchPending || branchSwitching || gitSyncRunning) {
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
    branchSwitchPending = true;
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
          branchSwitchPending = false;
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
      branchSwitchPending = false;
      return;
    }
    SessionController controller = host.sessionController();
    boolean agentBusy = controller != null && controller.isBusy();
    boolean allowDuringTask = SettingsRuntime.current().git().allowSwitchDuringAgentTask();
    boolean running = agentBusy && !allowDuringTask;
    GitStatus git = workspace.git();
    boolean dirty = git != null && !git.clean();
    boolean conflicts = preview.supported() && !preview.clean();

    branchSwitchPending = true;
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
        .icon(icon(running || conflicts ? LucideIcon.Glyph.ALERT_CIRCLE
                : LucideIcon.Glyph.GIT_MERGE,
            running || conflicts ? "fx-branch-danger-icon" : "fx-branch-compare-icon"));

    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        branchCompareLabel(source, false),
        icon(LucideIcon.Glyph.CHEVRON_RIGHT, "fx-branch-compare-arrow"),
        icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"),
        branchCompareLabel(target, true));
    compare.getStyleClass().add("fx-branch-compare");
    VBox.setMargin(compare, new javafx.geometry.Insets(2, 0, 0, 0));
    dialog.addContent(compare);
    if (conflicts) {
      dialog.addContent(dangerFileList(preview.conflicts()));
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_MERGE_CONFLICT_NOTE, source, target,
          preview.conflicts().size()));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(icon(LucideIcon.Glyph.ALERT_CIRCLE, "fx-branch-danger-icon"));
      dialog.addContent(note);
    }
    if (dirty) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_NOTE, git.changes().size()));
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
    FButton confirm = FButton.of(I18n.get(conflicts
        ? I18nKeys.UI_GIT_MERGE_CONFLICT_ACTION : I18nKeys.UI_GIT_MERGE_ACTION, target));
    confirm.setDisable(running);
    confirm.setOnAction(event -> {
      branchSwitchPending = false;
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performBranchMerge(source, target, dirty);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    branchDialog = dialog;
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
        || branchSwitchPending || branchSwitching || gitSyncRunning) {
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
    branchDialog = dialog;
    branchCreatePending = true;
    dialog.onClosed(() -> branchCreatePending = false);
    dialog.show(host.overlay());
    javafx.application.Platform.runLater(field::selectAll);
  }

  private void confirmDelete(String name, String current, boolean force) {
    Path root = host.projectRoot();
    if (root == null) {
      return;
    }
    branchSwitchPending = true;
    String title = I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_TITLE);
    String subtitle = I18n.get(force ? I18nKeys.UI_GIT_BRANCH_DELETE_UNMERGED : I18nKeys.UI_GIT_BRANCH_DELETE_BODY,
        name);
    FxDialog dialog = FxDialog.of(title, subtitle)
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(icon(LucideIcon.Glyph.TRASH, "fx-branch-compare-icon"),
        branchCompareLabel(name, true));
    compare.getStyleClass().add("fx-branch-compare");
    dialog.addContent(compare);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> {
      branchSwitchPending = false;
      dialog.hide();
    });
    dialog.onClosed(() -> branchSwitchPending = false);
    FButton confirm = FButton.of(I18n.get(force
        ? I18nKeys.UI_GIT_BRANCH_DELETE_FORCE_ACTION : I18nKeys.UI_GIT_BRANCH_DELETE_ACTION));
    confirm.setOnAction(event -> {
      branchSwitchPending = false;
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performBranchDelete(name, current, force);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    branchDialog = dialog;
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
    branchSwitchPending = true;
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_DELETE_REMOTE_TITLE),
        I18n.get(I18nKeys.UI_GIT_DELETE_REMOTE_BODY, ref))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(icon(LucideIcon.Glyph.ALERT_CIRCLE, "fx-branch-danger-icon"));
    FFlex compare = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    compare.add(icon(LucideIcon.Glyph.DOWNLOAD, "fx-branch-compare-icon"),
        branchCompareLabel(ref, true));
    compare.getStyleClass().add("fx-branch-compare");
    dialog.addContent(compare);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> {
      branchSwitchPending = false;
      dialog.hide();
    });
    dialog.onClosed(() -> branchSwitchPending = false);
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_DELETE_REMOTE_ACTION));
    confirm.setOnAction(event -> {
      branchSwitchPending = false;
      dialog.hide();
      if (java.util.Objects.equals(root, host.projectRoot())) {
        performRemoteDelete(ref);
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
      branchNotice(FNotice.Level.WARNING, I18n.get(I18nKeys.UI_GIT_CREATE_RUNNING));
      return;
    }
    branchSwitching = true;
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
          branchNotice(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_GIT_CREATE_OK, name));
        } else {
          if (controller != null) {
            controller.branchSwitchFailed(name, result.messageKey());
          }
          String summary = I18n.get(result.messageKey());
          String detail = LogRedactor.redact(result.message());
          branchNotice(FNotice.Level.ERROR, summary + (detail.isBlank() ? "" : "\n"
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
    if (!beginBranchWrite(I18nKeys.UI_STATUS_TASK_SWITCHING_BRANCH)) {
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
            endBranchWrite();
            branchNotice(FNotice.Level.ERROR,
                I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_FAILED, gitDetail(stash.message())));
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
        endBranchWrite();
        if (result.ok()) {
          if (controller != null) {
            controller.branchSwitched(landed, didStash ? false : dirtyConfirmed);
          }
          branchNotice(FNotice.Level.SUCCESS, didStash
              ? I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_OK, landed)
              : I18n.get(I18nKeys.UI_GIT_SWITCH_OK, landed));
        } else {
          if (controller != null) {
            controller.branchSwitchFailed(landed, result.messageKey());
          }
          String error = branchErrorText(result);
          if (didStash) {
            error = error + " " + I18n.get(I18nKeys.UI_GIT_STASH_SWITCH_PARTIAL);
          }
          branchNotice(FNotice.Level.ERROR, error);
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
    if (!beginBranchWrite(I18nKeys.UI_STATUS_TASK_DELETING_BRANCH)) {
      return;
    }
    Path root = host.projectRoot();
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().deleteBranch(root, name, current, force);
      Platform.runLater(() -> {
        endBranchWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_OK, name));
        } else if (I18nKeys.UI_GIT_BRANCH_DELETE_UNMERGED.equals(result.messageKey()) && !force) {
          // 安全删除被拒：留一个明确的升级路径，不自动 -D。
          confirmDelete(name, current, true);
        } else {
          branchNotice(FNotice.Level.ERROR, branchErrorText(result));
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
    if (!beginBranchWrite(I18nKeys.UI_STATUS_TASK_DELETING_REMOTE_BRANCH)) {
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
        endBranchWrite();
        if (result.ok()) {
          if (pruned != null && !pruned.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_prune_failed detail={0}",
                LogRedactor.redact(pruned.message()));
          }
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_OK, ref));
        } else {
          branchNotice(FNotice.Level.ERROR, branchErrorText(result));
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
    if (!beginBranchWrite(I18nKeys.UI_STATUS_TASK_RENAMING_BRANCH)) {
      return;
    }
    Path root = host.projectRoot();
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().renameBranch(root, from, to, current);
      Platform.runLater(() -> {
        endBranchWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_RENAME_OK, from, to));
        } else {
          branchNotice(FNotice.Level.ERROR, branchErrorText(result));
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
    if (!beginBranchWrite(I18nKeys.UI_STATUS_TASK_MERGING_BRANCH)) {
      return;
    }
    Path root = host.projectRoot();
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().mergeInto(root, source, target, dirtyConfirmed);
      Platform.runLater(() -> {
        endBranchWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_MERGE_INTO_OK, source, target));
        } else {
          // 冲突也在源分支上原地处理，没有切换分支，不需要通知会话分支变化。
          branchNotice(FNotice.Level.ERROR, branchErrorText(result));
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 分支写操作的统一门禁：任务运行中（且设置未放开）直接拒绝，否则占位并起后台任务。
   *
   * @param statusKey 状态栏任务文案
   * @return true 表示已获准执行，调用方负责在完成后 {@link #endBranchWrite()}
   */
  private boolean beginBranchWrite(String statusKey) {
    Path root = host.projectRoot();
    if (root == null || branchSwitching) {
      return false;
    }
    // Stop 后 UI 先回 IDLE，控制器在协议终态到达前仍忙，必须检查控制器真状态。
    // 例外：设置页显式允许 Agent 任务中切换时，确认框已经承担风险提示。
    SessionController controller = host.sessionController();
    if (controller != null && controller.isBusy()
        && !SettingsRuntime.current().git().allowSwitchDuringAgentTask()) {
      AppLog.warn(LogChannel.GIT, "branch_write_blocked reason=agent_busy");
      branchNotice(FNotice.Level.WARNING, I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      return false;
    }
    branchSwitching = true;
    host.setInteractionDisabled(true);
    host.backgroundTasks().begin(Workbench.TASK_BRANCH_SWITCH,
        BackgroundTasks.PRIORITY_BRANCH_SWITCH, statusKey);
    return true;
  }

  /** 收尾分支写操作：复位门禁与后台任务。 */
  private void endBranchWrite() {
    branchSwitching = false;
    host.setInteractionDisabled(false);
    host.backgroundTasks().end(Workbench.TASK_BRANCH_SWITCH);
  }

  /**
   * 分支操作结果统一走 notice：点选动作后分支浮层会自动收起，
   * 只写在浮层里的提示关掉就看不到了；notice 浮在工作台右上角，错误停留最久且可手动关闭。
   *
   * @param level   级别
   * @param message 正文（可带脱敏后的 Git 原文；notice 正文超过三行截断，悬停看全文）
   */
  private void branchNotice(FNotice.Level level, String message) {
    host.notices().show(level, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), message);
  }

  /**
   * Git 同步（fetch / pull / commit / push / 发布）失败的统一摘要。
   *
   * <p>认证 / 权限类失败（本机没存账号密码、密码或令牌不对、SSH 公钥没权限）在原文前加一句
   * 可操作的提示；其余仍是一句可翻译摘要 + 脱敏并截断的 Git 原文。</p>
   *
   * @param operationLabel 已翻译的操作名（如 Push）
   * @param rawMessage     Git 原文输出
   * @return 给 notice / 面板错误条用的摘要
   */
  private static String syncFailureText(String operationLabel, String rawMessage) {
    String detail = LogRedactor.redact(rawMessage == null ? "" : rawMessage);
    String reason = detail.isBlank() ? "git" : detail.substring(0, Math.min(300, detail.length()));
    String summary = I18n.get(I18nKeys.UI_GIT_SYNC_FAILED, operationLabel, reason);
    return GitService.isAuthFailure(rawMessage)
        ? I18n.get(I18nKeys.UI_GIT_AUTH_FAILED) + "\n" + summary : summary;
  }

  /** 失败摘要：可翻译的一句话 + 脱敏后的 Git 原文（截断，避免撑爆浮层）。 */
  private static String branchErrorText(GitService.SwitchResult result) {
    String summary = I18n.get(result.messageKey());
    String detail = LogRedactor.redact(result.message());
    return summary + (detail.isBlank() ? "" : "\n"
        + detail.substring(0, Math.min(500, detail.length())));
  }

  /**
   * 启动后静默 fetch 一次：不改工作区、不弹成功/失败通知，只更新远端引用并重扫计数。
   *
   * <p>网络不可用或远端报错时只记日志，避免每次启动都弹错误打扰用户；
   * 若用户已经抢先触发了其他 Git 写操作则直接跳过，不打断手动操作。</p>
   */
  void autoFetchOnStartup() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || !Files.isDirectory(root)
        || branchSwitching || gitSyncRunning) {
      return;
    }
    gitSyncRunning = true;
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        gitTaskKey("fetch"));
    host.workspaceExecutor().execute(() -> {
      GitService.SyncResult result = null;
      RuntimeException failure = null;
      try {
        result = host.workspaceService().fetch(root);
      } catch (RuntimeException e) {
        failure = e;
      }
      final GitService.SyncResult fetchResult = result;
      final RuntimeException fetchFailure = failure;
      Platform.runLater(() -> {
        gitSyncRunning = false;
        host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
        if (fetchFailure != null) {
          AppLog.warn(LogChannel.GIT, "startup_fetch_failed error={0}",
              fetchFailure.getClass().getSimpleName());
        } else if (fetchResult == null || !fetchResult.ok()) {
          String detail = fetchResult == null || fetchResult.message() == null
              ? "" : LogRedactor.redact(fetchResult.message());
          AppLog.warn(LogChannel.GIT, "startup_fetch_failed detail={0}",
              detail.substring(0, Math.min(300, detail.length())));
        } else {
          AppLog.info(LogChannel.GIT, "startup_fetch_done output={0}",
              LogRedactor.redact(fetchResult.message()));
        }
        if (root.equals(host.projectRoot())) {
          host.refreshWorkspace();
        }
      });
    });
  }

  /**
   * 后台执行手动 Git 操作（fetch / pull / commit / push），完成后重扫工作区。
   *
   * <p>执行期间只挡重复触发，不禁用整个工作台、不加遮罩；失败在 Git 面板内就地显示，
   * 不弹窗、不铺 dim。commit 的提交信息来自面板内联输入框。</p>
   *
   * @param operation fetch / pull / commit / push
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
    if ("commit".equals(operation)) {
      // 提交只提交暂存区：先把「冲突未清 / 暂存区为空」拦在面板就地提示，不启动后台任务。
      GitSnapshot snapshot = host.panel().snapshot();
      if (snapshot != null && !snapshot.conflicts().isEmpty()) {
        host.panel().revealCommitArea();
        host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_COMMIT_CONFLICTS));
        return;
      }
      if (snapshot != null && snapshot.staged().isEmpty()) {
        host.panel().revealCommitArea();
        host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_STAGED));
        return;
      }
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
      String directRemote = "";
      String directBranch = "";
      if ("push".equals(operation) && !host.workspaceService().hasUpstream(root)) {
        boolean commits = host.workspaceService().hasCommits(root);
        List<String> remotes = host.workspaceService().listRemotes(root);
        String branch = host.workspaceService().currentBranch(root);
        if (canAutoPublishToOrigin(commits, branch, remotes)) {
          // 已有 origin 时直接按同名分支 push -u 并绑定 upstream，不再弹发布确认框。
          directRemote = "origin";
          directBranch = branch;
        } else {
          // 还没有 upstream 且不能直接走 origin（无提交 / 无 origin / detached HEAD）：
          // 不做「普通 push 再报 no upstream」，转到发布流程（补远端 + 绑 upstream）。
          String preferredRemote = host.workspaceService().defaultPublishRemote(root);
          // 已有远端时对话框要按远端 URL 决定是否显示账密输入区（只有 http / https 需要）。
          Map<String, String> remoteUrls = new LinkedHashMap<>();
          for (String name : remotes) {
            remoteUrls.put(name, host.workspaceService().remoteUrl(root, name));
          }
          Platform.runLater(() -> {
            gitSyncRunning = false;
            host.panel().setBusy(false);
            host.setToolsDisabled(false);
            host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
            requestPublishBranch(root, remotes, remoteUrls, commits, preferredRemote);
          });
          return;
        }
      }
      final String publishRemote = directRemote;
      final String publishBranch = directBranch;
      var result = !publishRemote.isEmpty()
          ? host.workspaceService().pushWithUpstream(root, publishRemote, publishBranch)
          : switch (operation) {
              case "fetch" -> host.workspaceService().fetch(root);
              case "pull" -> host.workspaceService().pull(root);
              case "commit" -> host.workspaceService().commit(root, text);
              case "push" -> host.workspaceService().push(root);
              default -> throw new IllegalArgumentException("Unsupported git operation: " + operation);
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
          String successText = publishRemote.isEmpty()
              ? gitSuccessText(operation)
              : I18n.get(I18nKeys.UI_GIT_PUBLISH_OK, publishBranch, publishRemote);
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              successText);
        } else {
          String keyed = gitKeyedFailure(result);
          String summary = keyed.isBlank()
              ? syncFailureText(gitOperationLabel(operation), result.message()) : keyed;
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
   * 暂存选中文件（右键菜单 / 分组动作）：后台执行，成功后重扫工作区；不改工作区内容。
   *
   * @param paths 相对仓库根的文件路径
   */
  /**
   * 头部 More 菜单：Manage remotes…（列出远端并提供 URL 编辑 / 重命名 / 删除 / 新增）。
   */
  void requestManageRemotes() {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.workspaceExecutor().execute(() -> {
      List<GitRemote> remotes = host.workspaceService().listRemoteDetails(root);
      Platform.runLater(() -> {
        finishGitWrite();
        if (!java.util.Objects.equals(root, host.projectRoot())) {
          return;
        }
        showManageRemotesDialog(root, remotes);
      });
    });
  }

  /** 远端管理列表对话框。 */
  private void showManageRemotesDialog(Path root, List<GitRemote> remotes) {
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REMOTE_MANAGE_TITLE),
            I18n.get(I18nKeys.UI_GIT_REMOTE_MANAGE_SUBTITLE))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.CLOUD, "fx-branch-compare-icon"));
    VBox list = new VBox(8);
    list.setFillWidth(true);
    if (remotes == null || remotes.isEmpty()) {
      Label empty = new Label(I18n.get(I18nKeys.UI_GIT_REMOTE_MANAGE_EMPTY));
      empty.getStyleClass().add("fx-branch-note");
      empty.setWrapText(true);
      list.getChildren().add(empty);
    } else {
      for (GitRemote remote : remotes) {
        Label name = new Label(remote.name());
        name.getStyleClass().add("fx-set-row-title");
        Label url = new Label(remote.url());
        url.getStyleClass().add("fx-set-row-desc");
        url.setWrapText(true);
        VBox labels = new VBox(2, name, url);
        FFlex.setGrow(labels, 1);
        FButton edit = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_MANAGE_EDIT))
            .buttonHeight(22);
        FButton rename = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_MANAGE_RENAME))
            .buttonHeight(22);
        FButton remove = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_MANAGE_REMOVE))
            .buttonHeight(22);
        FFlex row = FFlex.row().gap(6).align(FFlex.Align.CENTER);
        row.add(labels, FFlex.spacer(), edit, rename, remove);
        list.getChildren().add(row);
        edit.setOnAction(event -> {
          dialog.hide();
          requestEditRemoteUrl(root, remote);
        });
        rename.setOnAction(event -> {
          dialog.hide();
          requestRenameRemote(root, remote, remotes);
        });
        remove.setOnAction(event -> {
          dialog.hide();
          requestRemoveRemote(root, remote);
        });
      }
    }
    dialog.setContent(list);
    FButton close = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_CLOSE));
    close.setOnAction(event -> dialog.hide());
    FButton add = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_MANAGE_ADD),
        FButton.Variant.PRIMARY);
    add.setOnAction(event -> {
      dialog.hide();
      requestAddRemote(root, remotes == null ? List.of() : remotes.stream()
          .map(GitRemote::name).toList());
    });
    dialog.addAction(close);
    dialog.addAction(add);
    dialog.show(host.overlay());
  }

  /** 弹窗添加远端。 */
  private void requestAddRemote(Path root, List<String> existingNames) {
    FTextField nameInput = new FTextField();
    nameInput.setPromptText("origin");
    FField nameField = FField.of(I18n.get(I18nKeys.UI_GIT_REMOTE_NAME_LABEL), nameInput)
        .required(true);
    FTextField urlInput = new FTextField();
    urlInput.setPromptText("https://gitee.com/you/project.git");
    FField urlField = FField.of(I18n.get(I18nKeys.UI_GIT_REMOTE_URL_LABEL), urlInput)
        .required(true);
    VBox content = new VBox(10, nameField, urlField);
    content.setFillWidth(true);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REMOTE_ADD_TITLE),
            I18n.get(I18nKeys.UI_GIT_REMOTE_ADD_SUBTITLE))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.CLOUD, "fx-branch-compare-icon"));
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_ADD_ACTION),
        FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      String name = nameInput.getText() == null ? "" : nameInput.getText().trim();
      String url = urlInput.getText() == null ? "" : urlInput.getText().trim();
      nameField.clearMessage();
      nameInput.error(false);
      urlField.clearMessage();
      urlInput.error(false);
      boolean valid = true;
      if (!GitService.isValidRemoteName(name)) {
        nameField.error(I18n.get(I18nKeys.UI_GIT_REMOTE_INVALID));
        nameInput.error(true);
        valid = false;
      } else if (existingNames.contains(name)) {
        nameField.error(I18n.get(I18nKeys.UI_GIT_REMOTE_EXISTS));
        nameInput.error(true);
        valid = false;
      }
      if (!GitService.isValidRemoteUrl(url)) {
        urlField.error(I18n.get(I18nKeys.UI_GIT_REMOTE_URL_INVALID));
        urlInput.error(true);
        valid = false;
      }
      if (!valid) {
        return;
      }
      dialog.hide();
      runRemoteSwitchWrite(root, I18nKeys.UI_STATUS_TASK_UPDATING_REMOTE,
          () -> host.workspaceService().addRemote(root, name, url),
          () -> I18n.get(I18nKeys.UI_GIT_REMOTE_ADDED, name),
          I18nKeys.UI_GIT_REMOTE_ADD_FAILED, true);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 弹窗编辑远端 URL。 */
  private void requestEditRemoteUrl(Path root, GitRemote remote) {
    FTextField urlInput = new FTextField();
    urlInput.setText(remote.url());
    FField urlField = FField.of(I18n.get(I18nKeys.UI_GIT_REMOTE_URL_LABEL), urlInput)
        .required(true);
    VBox content = new VBox(10, urlField);
    content.setFillWidth(true);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REMOTE_EDIT_TITLE),
            I18n.get(I18nKeys.UI_GIT_REMOTE_EDIT_SUBTITLE, remote.name()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.CLOUD, "fx-branch-compare-icon"));
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_EDIT_ACTION),
        FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      String url = urlInput.getText() == null ? "" : urlInput.getText().trim();
      urlField.clearMessage();
      urlInput.error(false);
      if (!GitService.isValidRemoteUrl(url)) {
        urlField.error(I18n.get(I18nKeys.UI_GIT_REMOTE_URL_INVALID));
        urlInput.error(true);
        return;
      }
      dialog.hide();
      runRemoteSwitchWrite(root, I18nKeys.UI_STATUS_TASK_UPDATING_REMOTE,
          () -> host.workspaceService().setRemoteUrl(root, remote.name(), url),
          () -> I18n.get(I18nKeys.UI_GIT_REMOTE_UPDATED, remote.name()),
          I18nKeys.UI_GIT_REMOTE_UPDATE_FAILED, true);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 弹窗重命名远端。 */
  private void requestRenameRemote(Path root, GitRemote remote, List<GitRemote> existing) {
    FTextField nameInput = new FTextField();
    nameInput.setText(remote.name());
    FField nameField = FField.of(I18n.get(I18nKeys.UI_GIT_REMOTE_NAME_LABEL), nameInput)
        .required(true);
    VBox content = new VBox(10, nameField);
    content.setFillWidth(true);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REMOTE_RENAME_TITLE),
            I18n.get(I18nKeys.UI_GIT_REMOTE_RENAME_SUBTITLE, remote.name()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.CLOUD, "fx-branch-compare-icon"));
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_RENAME_ACTION),
        FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      String name = nameInput.getText() == null ? "" : nameInput.getText().trim();
      nameField.clearMessage();
      nameInput.error(false);
      if (!GitService.isValidRemoteName(name)) {
        nameField.error(I18n.get(I18nKeys.UI_GIT_REMOTE_INVALID));
        nameInput.error(true);
        return;
      }
      if (!name.equals(remote.name()) && existing.stream().anyMatch(r -> r.name().equals(name))) {
        nameField.error(I18n.get(I18nKeys.UI_GIT_REMOTE_EXISTS));
        nameInput.error(true);
        return;
      }
      dialog.hide();
      runRemoteSwitchWrite(root, I18nKeys.UI_STATUS_TASK_UPDATING_REMOTE,
          () -> host.workspaceService().renameRemote(root, remote.name(), name),
          () -> I18n.get(I18nKeys.UI_GIT_REMOTE_RENAMED, name),
          I18nKeys.UI_GIT_REMOTE_RENAME_FAILED, true);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 危险确认后删除远端。 */
  private void requestRemoveRemote(Path root, GitRemote remote) {
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REMOTE_REMOVE_TITLE),
            I18n.get(I18nKeys.UI_GIT_REMOTE_REMOVE_BODY, remote.name()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_REMOTE_REMOVE_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      runRemoteSwitchWrite(root, I18nKeys.UI_STATUS_TASK_UPDATING_REMOTE,
          () -> host.workspaceService().removeRemote(root, remote.name()),
          () -> I18n.get(I18nKeys.UI_GIT_REMOTE_REMOVED, remote.name()),
          I18nKeys.UI_GIT_REMOTE_REMOVE_FAILED, true);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 远端 SwitchResult 写操作通用后台流程。 */
  private void runRemoteSwitchWrite(Path root, String taskKey,
                                    Supplier<GitService.SwitchResult> action,
                                    Supplier<String> successText, String failKey,
                                    boolean reopenRemotes) {
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        taskKey);
    host.workspaceExecutor().execute(() -> {
      var result = action.get();
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              successText.get());
        } else {
          String summary = gitKeyedFailure(new GitService.SyncResult(false,
              result.message(), result.messageKey()));
          if (summary.isBlank()) {
            summary = I18n.get(failKey, gitDetail(result.message()));
          }
          showGitFailure(summary);
        }
        host.refreshWorkspace();
        if (result.ok() && reopenRemotes) {
          requestManageRemotes();
        }
      });
    });
  }

  /**
   * 头部 More 菜单的指定远端同步入口。
   *
   * @param kind fetch / pull / push / force / upstream
   */
  void requestRemoteSync(String kind) {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.workspaceExecutor().execute(() -> {
      List<GitRemote> remotes = host.workspaceService().listRemoteDetails(root);
      String branch = host.workspaceService().readStatus(root).branch();
      Platform.runLater(() -> {
        finishGitWrite();
        if (!java.util.Objects.equals(root, host.projectRoot())) {
          return;
        }
        if (remotes == null || remotes.isEmpty()) {
          showGitFailure(I18n.get(I18nKeys.UI_GIT_REMOTE_NO_REMOTE));
          return;
        }
        showRemoteSyncDialog(root, kind, remotes, branch);
      });
    });
  }

  /** 指定远端同步 / upstream 对话框。 */
  private void showRemoteSyncDialog(Path root, String kind, List<GitRemote> remotes,
                                    String currentBranch) {
    String fallbackRemote = remotes.stream().anyMatch(r -> r.name().equals("origin"))
        ? "origin" : remotes.get(0).name();
    String preferred = host.workspaceService().defaultPublishRemote(root);
    String defaultRemote = remotes.stream().anyMatch(r -> r.name().equals(preferred))
        ? preferred : fallbackRemote;
    FSelect<String> remoteSelect = new FSelect<String>()
        .setItems(remotes.stream().map(GitRemote::name).toList())
        .select(defaultRemote)
        .setTextProvider(remote -> remote);
    FField remoteField = FField.of(I18n.get(I18nKeys.UI_GIT_TAG_REMOTE_LABEL), remoteSelect);
    FTextField branchInput = new FTextField();
    branchInput.setText(currentBranch == null ? "" : currentBranch);
    FField branchField = FField.of(I18n.get(I18nKeys.UI_GIT_REMOTE_BRANCH_LABEL), branchInput)
        .required(true);
    boolean needsBranch = !"fetch".equals(kind);
    boolean needsUpstream = "push".equals(kind) || "force".equals(kind);
    FCheckBox upstreamBox = FCheckBox.of(I18n.get(I18nKeys.UI_GIT_REMOTE_SET_UPSTREAM_CHECKBOX),
        "push".equals(kind));
    VBox content = new VBox(10, remoteField);
    if (needsBranch) {
      content.getChildren().add(branchField);
    }
    if (needsUpstream) {
      content.getChildren().add(upstreamBox);
    }
    content.setFillWidth(true);
    boolean danger = "force".equals(kind);
    String titleKey = switch (kind) {
      case "pull" -> I18nKeys.UI_GIT_REMOTE_PULL_TITLE;
      case "push" -> I18nKeys.UI_GIT_REMOTE_PUSH_TITLE;
      case "force" -> I18nKeys.UI_GIT_REMOTE_FORCE_TITLE;
      case "upstream" -> I18nKeys.UI_GIT_REMOTE_UPSTREAM_TITLE;
      default -> I18nKeys.UI_GIT_REMOTE_FETCH_TITLE;
    };
    String subtitle = switch (kind) {
      case "pull" -> I18n.get(I18nKeys.UI_GIT_REMOTE_PULL_SUBTITLE);
      case "push" -> I18n.get(I18nKeys.UI_GIT_REMOTE_PUSH_SUBTITLE);
      case "force" -> I18n.get(I18nKeys.UI_GIT_REMOTE_FORCE_SUBTITLE,
          currentBranch == null || currentBranch.isBlank() ? "HEAD" : currentBranch);
      case "upstream" -> I18n.get(I18nKeys.UI_GIT_REMOTE_UPSTREAM_SUBTITLE);
      default -> I18n.get(I18nKeys.UI_GIT_REMOTE_FETCH_SUBTITLE);
    };
    String actionKey = switch (kind) {
      case "pull" -> I18nKeys.UI_GIT_REMOTE_PULL_ACTION;
      case "push" -> I18nKeys.UI_GIT_REMOTE_PUSH_ACTION;
      case "force" -> I18nKeys.UI_GIT_REMOTE_FORCE_ACTION;
      case "upstream" -> I18nKeys.UI_GIT_REMOTE_UPSTREAM_ACTION;
      default -> I18nKeys.UI_GIT_REMOTE_FETCH_ACTION;
    };
    FxDialog dialog = FxDialog.of(I18n.get(titleKey), subtitle)
        .size(FxDialog.Size.MEDIUM)
        .tone(danger ? FxDialog.Tone.DANGER : FxDialog.Tone.ACCENT)
        .icon(icon(danger ? LucideIcon.Glyph.ARROW_UP_TO_LINE : LucideIcon.Glyph.CLOUD,
            danger ? "fx-branch-danger-icon" : "fx-branch-compare-icon"));
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(actionKey),
        danger ? FButton.Variant.DEFAULT : FButton.Variant.PRIMARY);
    if (danger) {
      confirm.getStyleClass().add("f-button-danger");
    }
    confirm.setOnAction(event -> {
      String remote = remoteSelect.selected();
      if (remote == null || remote.isBlank()) {
        remote = defaultRemote;
      }
      String branch = branchInput.getText() == null ? "" : branchInput.getText().trim();
      if (needsBranch) {
        branchField.clearMessage();
        branchInput.error(false);
        if (!GitService.isValidBranchName(branch)) {
          branchField.error(I18n.get(I18nKeys.UI_GIT_BRANCH_INVALID));
          branchInput.error(true);
          return;
        }
      }
      String targetRemote = remote;
      String targetBranch = branch;
      boolean setUpstream = upstreamBox.isSelected();
      dialog.hide();
      runRemoteSync(root, kind, targetRemote, targetBranch, setUpstream, currentBranch);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 执行指定远端同步 / upstream 写操作。 */
  private void runRemoteSync(Path root, String kind, String remote, String branch,
                             boolean setUpstream, String currentBranch) {
    String taskKey = switch (kind) {
      case "fetch" -> I18nKeys.UI_STATUS_TASK_FETCHING_REMOTE;
      case "pull" -> I18nKeys.UI_STATUS_TASK_PULLING_REMOTE;
      case "push", "force" -> I18nKeys.UI_STATUS_TASK_PUSHING_REMOTE;
      default -> I18nKeys.UI_STATUS_TASK_UPDATING_REMOTE;
    };
    String failKey = "upstream".equals(kind)
        ? I18nKeys.UI_GIT_UPSTREAM_FAILED : I18nKeys.UI_GIT_REMOTE_SYNC_FAILED;
    String success = switch (kind) {
      case "fetch" -> I18n.get(I18nKeys.UI_GIT_REMOTE_FETCHED, remote);
      case "pull" -> I18n.get(I18nKeys.UI_GIT_REMOTE_PULLED, remote, branch);
      case "push" -> I18n.get(I18nKeys.UI_GIT_REMOTE_PUSHED, branch, remote, branch);
      case "force" -> I18n.get(I18nKeys.UI_GIT_REMOTE_FORCE_PUSHED, branch, remote, branch);
      default -> I18n.get(I18nKeys.UI_GIT_REMOTE_UPSTREAM_SET,
          currentBranch == null ? "" : currentBranch, remote, branch);
    };
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        taskKey);
    host.workspaceExecutor().execute(() -> {
      var result = switch (kind) {
        case "fetch" -> host.workspaceService().fetchRemote(root, remote);
        case "pull" -> host.workspaceService().pullFrom(root, remote, branch);
        case "push" -> host.workspaceService().pushTo(root, remote, branch, setUpstream, false);
        case "force" -> host.workspaceService().pushTo(root, remote, branch, setUpstream, true);
        default -> host.workspaceService().setUpstream(root, remote, branch);
      };
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              success);
        } else {
          String keyed = gitKeyedFailure(result);
          String summary = keyed.isBlank()
              ? I18n.get(failKey, gitDetail(result.message())) : keyed;
          if (GitService.isAuthFailure(result.message())) {
            summary = I18n.get(I18nKeys.UI_GIT_AUTH_FAILED) + "\n" + summary;
          }
          showGitFailure(summary);
        }
        host.refreshWorkspace();
      });
    });
  }

  void performStage(List<String> paths) {
    runStagingWrite(true, paths);
  }

  /**
   * 取消暂存选中文件：后台执行，成功后重扫工作区。
   *
   * @param paths 相对仓库根的文件路径
   */
  void performUnstage(List<String> paths) {
    runStagingWrite(false, paths);
  }

  /**
   * 暂存 / 取消暂存的统一后台流程：与其它 Git 写操作共用并发门禁、工具禁用与后台任务。
   *
   * @param stage true 暂存，false 取消暂存
   * @param paths 文件路径
   */
  private void runStagingWrite(boolean stage, List<String> paths) {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    if (paths == null || paths.isEmpty()) {
      return;
    }
    List<String> targets = List.copyOf(paths);
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        stage ? I18nKeys.UI_STATUS_TASK_STAGING : I18nKeys.UI_STATUS_TASK_UNSTAGING);
    host.workspaceExecutor().execute(() -> {
      var result = stage
          ? host.workspaceService().stage(root, targets)
          : host.workspaceService().unstage(root, targets);
      Platform.runLater(() -> {
        finishGitWrite();
        if (!result.ok()) {
          String summary = gitKeyedFailure(result);
          if (summary.isBlank()) {
            summary = I18n.get(stage ? I18nKeys.UI_GIT_STAGE_FAILED : I18nKeys.UI_GIT_UNSTAGE_FAILED,
                gitDetail(result.message()));
          }
          showGitFailure(summary);
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 提交区菜单「Amend last commit」：先在后台读取最近一次提交信息，再弹确认式编辑窗。
   *
   * <p>弹窗里可改摘要 + 正文，并可选是否把当前暂存改动并入；确认后按选项调用
   * {@code git commit --amend}（不并入时带 {@code --only}，暂存区原样保留）。</p>
   */
  void requestAmendLastCommit() {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.workspaceExecutor().execute(() -> {
      boolean hasCommits = host.workspaceService().hasCommits(root);
      String last = hasCommits ? host.workspaceService().lastCommitMessage(root) : "";
      Platform.runLater(() -> {
        gitSyncRunning = false;
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (!hasCommits || last == null || last.isBlank()) {
          showGitFailure(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_COMMITS));
          return;
        }
        showAmendDialog(root, last);
      });
    });
  }

  /**
   * Amend 编辑窗：预填最近提交信息，可选是否并入当前暂存改动；空信息就地在字段上报错、不关窗。
   *
   * @param root        仓库根
   * @param lastMessage 最近一次提交的完整信息
   */
  private void showAmendDialog(Path root, String lastMessage) {
    GitSnapshot snapshot = host.panel().snapshot();
    int stagedCount = snapshot == null ? 0 : snapshot.staged().size();
    boolean conflicts = snapshot != null && !snapshot.conflicts().isEmpty();
    boolean canInclude = stagedCount > 0 && !conflicts;

    FTextArea area = new FTextArea(lastMessage).autoGrow(88, 180);
    area.setMaxWidth(Double.MAX_VALUE);
    FField messageField = FField.of(I18n.get(I18nKeys.UI_GIT_AMEND_MESSAGE_LABEL), area)
        .required(true)
        .hint(I18n.get(I18nKeys.UI_GIT_AMEND_MESSAGE_PROMPT));
    FCheckBox includeBox = FCheckBox.of(canInclude
        ? I18n.get(I18nKeys.UI_GIT_AMEND_INCLUDE, stagedCount)
        : I18n.get(I18nKeys.UI_GIT_AMEND_INCLUDE_NONE), canInclude);
    includeBox.setDisable(!canInclude);
    VBox content = new VBox(10, messageField, includeBox);
    content.setFillWidth(true);

    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_AMEND_TITLE),
            I18n.get(I18nKeys.UI_GIT_AMEND_SUBTITLE))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.WARN)
        .icon(icon(LucideIcon.Glyph.PENCIL, "fx-branch-warning-icon"));
    dialog.setContent(content);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_AMEND_ACTION), FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      String text = area.getText() == null ? "" : area.getText();
      messageField.clearMessage();
      area.error(false);
      if (text.isBlank()) {
        // 弹窗保持打开、输入保留（UI_DESIGN §9.2）。
        messageField.error(I18n.get(I18nKeys.UI_GIT_COMMIT_INVALID_MESSAGE));
        area.error(true);
        return;
      }
      boolean include = includeBox.isSelected();
      dialog.hide();
      runAmend(root, text, include);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * 后台执行 Amend：成功通知并重扫工作区，失败按专用 key 就地提示。
   *
   * @param root          仓库根
   * @param message       新提交信息
   * @param includeStaged 是否并入当前暂存改动
   */
  private void runAmend(Path root, String message, boolean includeStaged) {
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_AMENDING);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().amend(root, message, includeStaged);
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_AMEND_OK));
        } else {
          String summary = gitKeyedFailure(result);
          if (summary.isBlank()) {
            summary = I18n.get(I18nKeys.UI_GIT_AMEND_FAILED, gitDetail(result.message()));
          }
          showGitFailure(summary);
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 提交区菜单「Undo last commit」：先确认，再后台执行 {@code reset --soft HEAD~1}，改动留在暂存区。
   */
  void requestUndoLastCommit() {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    GitSnapshot snapshot = host.panel().snapshot();
    String branch = snapshot == null || snapshot.branch().isBlank()
        ? I18n.get(I18nKeys.GIT_NO_REPO) : snapshot.branch();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_UNDO_COMMIT_TITLE),
            I18n.get(I18nKeys.UI_GIT_UNDO_COMMIT_SUBTITLE, branch))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.WARN)
        .icon(icon(LucideIcon.Glyph.UNDO, "fx-branch-warning-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_UNDO_COMMIT_ACTION));
    confirm.setOnAction(event -> {
      dialog.hide();
      runUndoLastCommit(root, branch);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * 后台执行「撤销最近提交」。
   *
   * @param root   仓库根
   * @param branch 当前分支名（成功通知用）
   */
  private void runUndoLastCommit(Path root, String branch) {
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_UNDOING_COMMIT);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().undoLastCommit(root);
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_UNDO_COMMIT_OK, branch));
        } else {
          String summary = gitKeyedFailure(result);
          if (summary.isBlank()) {
            summary = I18n.get(I18nKeys.UI_GIT_UNDO_COMMIT_FAILED, gitDetail(result.message()));
          }
          showGitFailure(summary);
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 提交区菜单「Stash changes…」：弹窗输入可选说明并选择是否包含未跟踪文件。
   */
  void requestStash() {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    GitSnapshot snapshot = host.panel().snapshot();
    if (snapshot != null && !snapshot.conflicts().isEmpty()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_STASH_CONFLICTS));
      return;
    }
    if (snapshot != null && snapshot.staged().isEmpty() && snapshot.unstaged().isEmpty()
        && snapshot.untracked().isEmpty()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_STASH_NOTHING));
      return;
    }
    FTextField messageInput = new FTextField();
    messageInput.setPromptText(I18n.get(I18nKeys.UI_GIT_STASH_MESSAGE_PROMPT));
    FField messageField = FField.of(I18n.get(I18nKeys.UI_GIT_STASH_MESSAGE_LABEL), messageInput)
        .hint(I18n.get(I18nKeys.UI_GIT_STASH_MESSAGE_PROMPT));
    FCheckBox includeBox = FCheckBox.of(I18n.get(I18nKeys.UI_GIT_STASH_INCLUDE_UNTRACKED), false);
    Label note = new Label(I18n.get(I18nKeys.UI_GIT_STASH_NOTE));
    note.getStyleClass().add("fx-branch-note");
    note.setWrapText(true);
    VBox content = new VBox(10, messageField, includeBox, note);
    content.setFillWidth(true);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_STASH_TITLE),
            I18n.get(I18nKeys.UI_GIT_STASH_SUBTITLE))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.ARCHIVE, "fx-branch-compare-icon"));
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_STASH_ACTION),
        FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      String text = messageInput.getText() == null ? "" : messageInput.getText();
      boolean includeUntracked = includeBox.isSelected();
      dialog.hide();
      runStashPush(root, text, includeUntracked);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * 后台保存 stash；成功通知并刷新，失败按专用 key 提示。
   *
   * @param root             仓库根
   * @param message          可选说明
   * @param includeUntracked 是否包含未跟踪文件
   */
  private void runStashPush(Path root, String message, boolean includeUntracked) {
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_STASHING);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().stashPush(root, message, includeUntracked);
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_STASH_SAVED));
        } else {
          showGitFailure(gitWriteFailure(result, I18nKeys.UI_GIT_STASH_FAILED));
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * Stash 行菜单：应用指定 stash（保留记录）。
   *
   * @param ref stash@{N}
   */
  void performStashApply(String ref) {
    runStashAction(ref, "apply");
  }

  /**
   * Stash 行菜单：弹出指定 stash。
   *
   * @param ref stash@{N}
   */
  void performStashPop(String ref) {
    runStashAction(ref, "pop");
  }

  /**
   * Stash 行菜单：丢弃指定 stash（先危险确认）。
   *
   * @param ref stash@{N}
   */
  void requestStashDrop(String ref) {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_STASH_DROP_TITLE),
            I18n.get(I18nKeys.UI_GIT_STASH_DROP_BODY, ref))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_STASH_DROP_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      runStashAction(ref, "drop");
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * 后台执行 stash apply / pop / drop。
   *
   * @param ref    stash@{N}
   * @param action apply / pop / drop
   */
  private void runStashAction(String ref, String action) {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    String taskKey = switch (action) {
      case "pop" -> I18nKeys.UI_STATUS_TASK_POPPING_STASH;
      case "drop" -> I18nKeys.UI_STATUS_TASK_DROPPING_STASH;
      default -> I18nKeys.UI_STATUS_TASK_APPLYING_STASH;
    };
    String failKey = switch (action) {
      case "pop" -> I18nKeys.UI_GIT_STASH_POP_FAILED;
      case "drop" -> I18nKeys.UI_GIT_STASH_DROP_FAILED;
      default -> I18nKeys.UI_GIT_STASH_APPLY_FAILED;
    };
    String doneKey = switch (action) {
      case "pop" -> I18nKeys.UI_GIT_STASH_POPPED;
      case "drop" -> I18nKeys.UI_GIT_STASH_DROPPED;
      default -> I18nKeys.UI_GIT_STASH_APPLIED;
    };
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        taskKey);
    host.workspaceExecutor().execute(() -> {
      var result = switch (action) {
        case "pop" -> host.workspaceService().stashPop(root, ref);
        case "drop" -> host.workspaceService().stashDrop(root, ref);
        default -> host.workspaceService().stashApply(root, ref);
      };
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(doneKey, ref));
        } else {
          showGitFailure(gitWriteFailure(result, failKey));
        }
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 请求在指定提交 / 分支上创建 tag：弹窗实时校验名称（合法 + 不重名），可选附注信息。
   *
   * @param target      目标 revision（提交 hash 或分支名）
   * @param targetLabel 对话框里展示的目标短标签
   */
  void requestCreateTag(String target, String targetLabel) {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)
        || target == null || target.isBlank()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    GitSnapshot snapshot = host.panel().snapshot();
    List<String> existing = new ArrayList<>();
    if (snapshot != null) {
      for (var tag : snapshot.tags()) {
        existing.add(tag.name());
      }
    }
    String label = targetLabel == null || targetLabel.isBlank() ? target : targetLabel;
    FTextField nameInput = new FTextField();
    nameInput.setPromptText(I18n.get(I18nKeys.UI_GIT_TAG_NAME_PROMPT));
    FField nameField = FField.of(I18n.get(I18nKeys.UI_GIT_TAG_NAME_LABEL), nameInput)
        .required(true);
    nameInput.textProperty().addListener((observable, oldValue, newValue) -> {
      String text = newValue == null ? "" : newValue.trim();
      if (text.isEmpty()) {
        nameField.clearMessage();
        nameInput.error(false);
      } else if (!GitService.isValidTagName(text)) {
        nameField.error(I18n.get(I18nKeys.UI_GIT_TAG_NAME_INVALID));
        nameInput.error(true);
      } else if (existing.contains(text)) {
        nameField.error(I18n.get(I18nKeys.UI_GIT_TAG_NAME_EXISTS));
        nameInput.error(true);
      } else {
        nameField.clearMessage();
        nameInput.error(false);
      }
    });
    FCheckBox annotatedBox = FCheckBox.of(I18n.get(I18nKeys.UI_GIT_TAG_ANNOTATED), false);
    FTextArea messageArea = new FTextArea().autoGrow(64, 140);
    messageArea.setMaxWidth(Double.MAX_VALUE);
    messageArea.setPromptText(I18n.get(I18nKeys.UI_GIT_TAG_MESSAGE_PROMPT));
    FField messageField = FField.of(I18n.get(I18nKeys.UI_GIT_TAG_MESSAGE_LABEL), messageArea)
        .hint(I18n.get(I18nKeys.UI_GIT_TAG_MESSAGE_PROMPT));
    messageField.setVisible(false);
    messageField.setManaged(false);
    annotatedBox.selectedProperty().addListener((observable, oldValue, selected) -> {
      messageField.setVisible(selected);
      messageField.setManaged(selected);
      if (!selected) {
        messageField.clearMessage();
        messageArea.error(false);
      }
    });
    VBox content = new VBox(10, nameField, annotatedBox, messageField);
    content.setFillWidth(true);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_TAG_CREATE_TITLE),
            I18n.get(I18nKeys.UI_GIT_TAG_CREATE_SUBTITLE, label))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.TAG, "fx-branch-compare-icon"));
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_TAG_CREATE_ACTION),
        FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      String name = nameInput.getText() == null ? "" : nameInput.getText().trim();
      nameField.clearMessage();
      nameInput.error(false);
      messageField.clearMessage();
      messageArea.error(false);
      boolean valid = true;
      if (!GitService.isValidTagName(name)) {
        nameField.error(I18n.get(I18nKeys.UI_GIT_TAG_NAME_INVALID));
        nameInput.error(true);
        valid = false;
      } else if (existing.contains(name)) {
        nameField.error(I18n.get(I18nKeys.UI_GIT_TAG_NAME_EXISTS));
        nameInput.error(true);
        valid = false;
      }
      boolean annotated = annotatedBox.isSelected();
      String message = messageArea.getText() == null ? "" : messageArea.getText();
      if (annotated && message.isBlank()) {
        messageField.error(I18n.get(I18nKeys.UI_GIT_TAG_MESSAGE_REQUIRED));
        messageArea.error(true);
        valid = false;
      }
      if (!valid) {
        return;
      }
      dialog.hide();
      runCreateTag(root, name, target, message, annotated);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 后台创建 tag。 */
  private void runCreateTag(Path root, String name, String target, String message,
                            boolean annotated) {
    runTagWrite(root, I18nKeys.UI_STATUS_TASK_CREATING_TAG,
        () -> host.workspaceService().createTag(root, name, target, message, annotated),
        () -> I18n.get(I18nKeys.UI_GIT_TAG_CREATED, name),
        I18nKeys.UI_GIT_TAG_CREATE_FAILED);
  }

  /**
   * Tag 行菜单：删除本地 tag（先危险确认）。
   *
   * @param name tag 名
   */
  void requestDeleteTag(String name) {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_TAG_DELETE_TITLE),
            I18n.get(I18nKeys.UI_GIT_TAG_DELETE_BODY, name))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_TAG_DELETE_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      runTagWrite(root, I18nKeys.UI_STATUS_TASK_DELETING_TAG,
          () -> host.workspaceService().deleteTag(root, name),
          () -> I18n.get(I18nKeys.UI_GIT_TAG_DELETED, name),
          I18nKeys.UI_GIT_TAG_DELETE_FAILED);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * Tag 行菜单：把指定 tag 推到远端（后台列出远端后弹确认 / 选择框）。
   *
   * @param name tag 名
   */
  void requestPushTag(String name) {
    prepareTagRemoteDialog(name, true);
  }

  /**
   * Tag 行菜单：从远端删除指定 tag（后台列出远端后弹危险确认 / 选择框）。
   *
   * @param name tag 名
   */
  void requestDeleteRemoteTag(String name) {
    prepareTagRemoteDialog(name, false);
  }

  /** 后台读取远端列表，再弹推送 / 删除远端 tag 对话框。 */
  private void prepareTagRemoteDialog(String name, boolean push) {
    Path root = host.projectRoot();
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.workspaceExecutor().execute(() -> {
      List<String> remotes = host.workspaceService().listRemotes(root);
      Platform.runLater(() -> {
        gitSyncRunning = false;
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (!java.util.Objects.equals(root, host.projectRoot())) {
          return;
        }
        if (remotes == null || remotes.isEmpty()) {
          showGitFailure(I18n.get(I18nKeys.UI_GIT_TAG_NO_REMOTE));
          return;
        }
        showTagRemoteDialog(root, name, remotes, push);
      });
    });
  }

  /** 推送 / 删除远端 tag 的确认框：只有一个远端时固定，多个时用下拉选择。 */
  private void showTagRemoteDialog(Path root, String name, List<String> remotes, boolean push) {
    String defaultRemote = remotes.contains("origin") ? "origin" : remotes.get(0);
    FSelect<String> remoteSelect = new FSelect<String>()
        .setItems(remotes)
        .select(defaultRemote)
        .setTextProvider(remote -> remote);
    FField remoteField = FField.of(I18n.get(I18nKeys.UI_GIT_TAG_REMOTE_LABEL), remoteSelect);
    VBox content = new VBox(10, remoteField);
    content.setFillWidth(true);
    FxDialog dialog = FxDialog.of(
            I18n.get(push ? I18nKeys.UI_GIT_TAG_PUSH_TITLE
                : I18nKeys.UI_GIT_TAG_DELETE_REMOTE_TITLE),
            push ? I18n.get(I18nKeys.UI_GIT_TAG_PUSH_BODY, name)
                : I18n.get(I18nKeys.UI_GIT_TAG_DELETE_REMOTE_BODY, name, defaultRemote))
        .size(FxDialog.Size.MEDIUM)
        .tone(push ? FxDialog.Tone.ACCENT : FxDialog.Tone.DANGER)
        .icon(icon(push ? LucideIcon.Glyph.ARROW_UP : LucideIcon.Glyph.TRASH,
            push ? "fx-branch-compare-icon" : "fx-branch-danger-icon"));
    dialog.setContent(content);
    if (!push) {
      remoteSelect.selectedProperty().addListener((observable, oldValue, newValue) ->
          dialog.subtitle(I18n.get(I18nKeys.UI_GIT_TAG_DELETE_REMOTE_BODY, name,
              newValue == null ? defaultRemote : newValue)));
    }
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(push ? I18nKeys.UI_GIT_TAG_PUSH_ACTION
        : I18nKeys.UI_GIT_TAG_DELETE_REMOTE_ACTION));
    if (!push) {
      confirm.getStyleClass().add("f-button-danger");
    }
    confirm.setOnAction(event -> {
      String remote = remoteSelect.selected();
      if (remote == null || remote.isBlank()) {
        remote = defaultRemote;
      }
      String targetRemote = remote;
      dialog.hide();
      if (push) {
        runTagWrite(root, I18nKeys.UI_STATUS_TASK_PUSHING_TAG,
            () -> host.workspaceService().pushTag(root, name, targetRemote),
            () -> I18n.get(I18nKeys.UI_GIT_TAG_PUSHED, name, targetRemote),
            I18nKeys.UI_GIT_TAG_PUSH_FAILED);
      } else {
        runTagWrite(root, I18nKeys.UI_STATUS_TASK_DELETING_REMOTE_TAG,
            () -> host.workspaceService().deleteRemoteTag(root, name, targetRemote),
            () -> I18n.get(I18nKeys.UI_GIT_TAG_DELETED_REMOTE, name, targetRemote),
            I18nKeys.UI_GIT_TAG_DELETE_REMOTE_FAILED);
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** tag 写操作的统一后台流程（并发门禁、任务条、通知与刷新）。 */
  private void runTagWrite(Path root, String taskKey,
                           Supplier<GitService.SyncResult> action,
                           Supplier<String> successText, String failKey) {
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        taskKey);
    host.workspaceExecutor().execute(() -> {
      var result = action.get();
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              successText.get());
        } else {
          showGitFailure(gitWriteFailure(result, failKey));
        }
        host.refreshWorkspace();
      });
    });
  }

  /** 写操作失败摘要：优先用结果里的专用 key，没有时按操作兜底 key 带 git 原文。 */
  private static String gitWriteFailure(GitService.SyncResult result, String fallbackKey) {
    String keyed = gitKeyedFailure(result);
    if (!keyed.isBlank()) {
      return keyed;
    }
    return I18n.get(fallbackKey, gitDetail(result.message()));
  }

  /** Git 写操作收尾：释放并发门禁、恢复按钮与后台任务条。 */
  private void finishGitWrite() {
    gitSyncRunning = false;
    host.panel().setBusy(false);
    host.setToolsDisabled(false);
    host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
  }

  /** 面板就地提示 + 错误通知（与既有 Git 写操作失败一致）。 */
  private void showGitFailure(String text) {
    host.panel().showSyncError(text);
    host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), text);
  }

  /**
   * 按结果里的专用提示 key 生成可读失败摘要；没有专用 key（旧操作 / 校验通过但 git 失败）返回空串。
   *
   * @param result Git 结果
   * @return 已翻译摘要；没有 key 时为空串
   */
  static String gitKeyedFailure(GitService.SyncResult result) {
    String key = result.messageKey();
    if (key == null || key.isBlank()) {
      return "";
    }
    return switch (key) {
      case I18nKeys.UI_GIT_COMMIT_WHITESPACE, I18nKeys.UI_GIT_AMEND_FAILED,
           I18nKeys.UI_GIT_UNDO_COMMIT_FAILED, I18nKeys.UI_GIT_STAGE_FAILED,
           I18nKeys.UI_GIT_UNSTAGE_FAILED, I18nKeys.UI_GIT_STASH_FAILED,
           I18nKeys.UI_GIT_STASH_APPLY_FAILED, I18nKeys.UI_GIT_STASH_POP_FAILED,
           I18nKeys.UI_GIT_STASH_DROP_FAILED, I18nKeys.UI_GIT_TAG_CREATE_FAILED,
           I18nKeys.UI_GIT_TAG_DELETE_FAILED, I18nKeys.UI_GIT_TAG_PUSH_FAILED,
           I18nKeys.UI_GIT_TAG_DELETE_REMOTE_FAILED,
           I18nKeys.UI_GIT_REMOTE_UPDATE_FAILED, I18nKeys.UI_GIT_REMOTE_RENAME_FAILED,
           I18nKeys.UI_GIT_REMOTE_REMOVE_FAILED, I18nKeys.UI_GIT_REMOTE_SYNC_FAILED,
           I18nKeys.UI_GIT_UPSTREAM_FAILED, I18nKeys.UI_GIT_IDENTITY_SAVE_FAILED,
           I18nKeys.UI_GIT_REVERT_FAILED, I18nKeys.UI_GIT_CHERRY_PICK_FAILED,
           I18nKeys.UI_GIT_RESET_FAILED, I18nKeys.UI_GIT_CONTINUE_OPERATION_FAILED,
           I18nKeys.UI_GIT_SKIP_OPERATION_FAILED, I18nKeys.UI_GIT_ABORT_MERGE_FAILED,
           I18nKeys.UI_GIT_REBASE_FAILED, I18nKeys.UI_GIT_HUNK_FAILED,
           I18nKeys.UI_GIT_CREATE_FAILED, I18nKeys.UI_GIT_IGNORE_FAILED ->
          I18n.get(key, gitDetail(result.message()));
      default -> I18n.get(key);
    };
  }

  /** 失败摘要里的 Git 原文：脱敏并截断，避免撑爆面板错误条。 */
  private static String gitDetail(String rawMessage) {
    String detail = LogRedactor.redact(rawMessage == null ? "" : rawMessage);
    return detail.isBlank() ? "git" : detail.substring(0, Math.min(300, detail.length()));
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
   * 推送时发现当前分支还没有 upstream：弹「发布」对话框补齐远端、上游绑定与（HTTPS 远端的）账号凭据。
   *
   * <p>三种情况分别处理：空分支（还没提交）先拦下并说明；仓库一个远端都没有就填 URL，
   * 加为 {@code origin} 再 {@code push -u}；已有远端但没有 upstream 就沿用 master / main
   * （或当前分支）的 remote，直接在当前分支上确认 {@code push -u}，不再让用户手选远端与分支。
   * 目标是 http / https 远端时才出现「用户名 / 密码或令牌」两格（SSH 用密钥，不需要密码）；
   * 留空表示用本机已存凭据，填了就在推送前交给 Git 凭据助手存盘（与命令行登录同一套机制）。</p>
   *
   * @param root            仓库根
   * @param remotes         已配置的远端名
   * @param remoteUrls      远端名 → URL
   * @param commits         当前分支是否已有提交
   * @param preferredRemote master / main 或当前分支使用的远端；无可用值时为空串
   */
  private void requestPublishBranch(Path root, List<String> remotes,
                                    Map<String, String> remoteUrls, boolean commits,
                                    String preferredRemote) {
    if (!java.util.Objects.equals(root, host.projectRoot())) {
      return;
    }
    WorkspaceSnapshot workspace = host.workspace();
    GitSnapshot snapshot = host.panel().snapshot();
    String branch = workspace != null && !workspace.branch().isBlank()
        ? workspace.branch() : (snapshot == null ? "" : snapshot.branch());
    if (branch.isBlank()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    if (!commits) {
      // 空分支推不上去（src refspec 不匹配）：给出原因，不弹输入框。
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_PUBLISH_NO_COMMITS));
      return;
    }
    boolean creating = remotes.isEmpty();
    String targetRemote = creating ? "origin"
        : (preferredRemote != null && remotes.contains(preferredRemote) ? preferredRemote
            : (remotes.contains("origin") ? "origin" : remotes.get(0)));
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_PUBLISH_TITLE),
            creating
                ? I18n.get(I18nKeys.UI_GIT_PUBLISH_URL_SUBTITLE, "origin", branch)
                : I18n.get(I18nKeys.UI_GIT_PUBLISH_PICK_SUBTITLE, branch, targetRemote))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.ARROW_UP_TO_LINE, "fx-branch-compare-icon"));

    FTextField urlField = new FTextField();
    urlField.setMaxWidth(Double.MAX_VALUE);
    urlField.setPromptText(I18n.get(I18nKeys.UI_GIT_PUBLISH_URL_PROMPT));
    Label urlHint = new Label(I18n.get(I18nKeys.UI_GIT_PUBLISH_URL_INVALID));
    urlHint.getStyleClass().add("fx-branch-note");
    urlHint.setWrapText(true);
    urlHint.setVisible(false);
    urlHint.setManaged(false);

    CredentialFields credentials = new CredentialFields();
    VBox content = new VBox(8);
    if (creating) {
      content.getChildren().addAll(urlField, urlHint);
    }
    content.getChildren().add(credentials.node);

    Supplier<String> targetUrl = () -> {
      if (creating) {
        String value = urlField.getText();
        return value == null ? "" : value.strip();
      }
      return remoteUrls.getOrDefault(targetRemote, "");
    };

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(creating
        ? I18nKeys.UI_GIT_PUBLISH_ADD_ACTION : I18nKeys.UI_GIT_PUBLISH_PICK_ACTION));

    Runnable refresh = () -> {
      String url = targetUrl.get();
      boolean urlValid = !creating || GitService.isValidRemoteUrl(url);
      boolean needsHttp = GitService.credentialTarget(url) != null;
      credentials.setShown(needsHttp);
      credentials.showIncomplete(needsHttp && credentials.incomplete());
      boolean badUrl = creating && !url.isEmpty() && !urlValid;
      urlHint.setVisible(badUrl);
      urlHint.setManaged(badUrl);
      confirm.setDisable(!urlValid || (needsHttp && credentials.incomplete()));
    };
    urlField.textProperty().addListener((observable, oldValue, value) -> refresh.run());
    credentials.username.textProperty().addListener((observable, oldValue, value) -> refresh.run());
    credentials.password.textProperty().addListener((observable, oldValue, value) -> refresh.run());

    confirm.setOnAction(event -> {
      String url = creating ? targetUrl.get() : "";
      if (creating && !GitService.isValidRemoteUrl(url)) {
        return;
      }
      String remote = targetRemote;
      String target = creating ? url : remoteUrls.getOrDefault(remote, "");
      String user = "";
      String pass = "";
      if (GitService.credentialTarget(target) != null && !credentials.empty()) {
        user = credentials.usernameValue();
        pass = credentials.passwordValue();
        if (!GitService.isValidCredentialUsername(user)
            || !GitService.isValidCredentialPassword(pass)) {
          return;
        }
      }
      dialog.hide();
      performPublishBranch(root, remote, url, branch, user, pass);
    });
    urlField.setOnAction(event -> {
      if (!confirm.isDisabled()) {
        confirm.fire();
      }
    });
    credentials.password.setOnAction(event -> {
      if (!confirm.isDisabled()) {
        confirm.fire();
      }
    });
    dialog.setContent(content);
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    refresh.run();
    dialog.show(host.overlay());
    if (creating) {
      Platform.runLater(urlField::requestFocus);
    }
  }

  /** 发布对话框里的可选凭据区（只对 http / https 远端显示）：用户名 + 密码 / 令牌。 */
  private static final class CredentialFields {

    /** 用户名输入。 */
    final FTextField username = new FTextField();

    /** 密码 / 令牌输入（圆点遮蔽）。 */
    final FPasswordField password = new FPasswordField();

    /** 只填了一边或有非法字符的提示。 */
    private final Label hint = new Label(I18n.get(I18nKeys.UI_GIT_PUBLISH_CREDENTIAL_INCOMPLETE));

    /** 整块容器（含说明行）。 */
    final VBox node = new VBox(6);

    /** 构造：标签、输入框、说明。 */
    CredentialFields() {
      username.setMaxWidth(Double.MAX_VALUE);
      username.setPromptText(I18n.get(I18nKeys.UI_GIT_PUBLISH_CREDENTIAL_USER_PROMPT));
      password.setMaxWidth(Double.MAX_VALUE);
      password.setPromptText(I18n.get(I18nKeys.UI_GIT_PUBLISH_CREDENTIAL_PASSWORD_PROMPT));
      Label userLabel = new Label(I18n.get(I18nKeys.UI_GIT_PUBLISH_CREDENTIAL_USER_LABEL));
      userLabel.getStyleClass().add("fx-branch-note");
      Label passwordLabel = new Label(I18n.get(
          I18nKeys.UI_GIT_PUBLISH_CREDENTIAL_PASSWORD_LABEL));
      passwordLabel.getStyleClass().add("fx-branch-note");
      hint.getStyleClass().add("fx-branch-note");
      hint.setWrapText(true);
      hint.setVisible(false);
      hint.setManaged(false);
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_PUBLISH_CREDENTIAL_NOTE));
      note.getStyleClass().add("fx-branch-note");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(icon(LucideIcon.Glyph.LOCK, "fx-branch-compare-icon"));
      node.getChildren().addAll(userLabel, username, passwordLabel, password, hint, note);
      setShown(false);
    }

    /** 用户名（去首尾空白）。 */
    String usernameValue() {
      return username.getText() == null ? "" : username.getText().strip();
    }

    /** 密码 / 令牌（原样保留，不去空白）。 */
    String passwordValue() {
      return password.getText() == null ? "" : password.getText();
    }

    /** 两格都空（留空表示用本机已存凭据）。 */
    boolean empty() {
      return usernameValue().isEmpty() && passwordValue().isEmpty();
    }

    /** 只填了一边，或值里有不能写入凭据助手的字符。 */
    boolean incomplete() {
      if (empty()) {
        return false;
      }
      return !GitService.isValidCredentialUsername(usernameValue())
          || !GitService.isValidCredentialPassword(passwordValue());
    }

    /** 整块显隐。 */
    void setShown(boolean shown) {
      node.setVisible(shown);
      node.setManaged(shown);
    }

    /** 提示行显隐。 */
    void showIncomplete(boolean shown) {
      hint.setVisible(shown);
      hint.setManaged(shown);
    }
  }

  /**
   * 后台执行发布：填了账密就先交给 Git 凭据助手存盘（{@code git credential approve}），
   * 再可选加远端，最后以 {@code push -u} 推送当前分支并绑定 upstream。
   *
   * @param root     仓库根
   * @param remote   远端名
   * @param url      远端地址；空表示远端已存在
   * @param branch   当前分支
   * @param username 用户名；空表示未填凭据（用本机已存凭据）
   * @param password 密码或私人令牌
   */
  private void performPublishBranch(Path root, String remote, String url, String branch,
                                    String username, String password) {
    boolean hasCredential = username != null && !username.isEmpty();
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_PUSHING);
    host.workspaceExecutor().execute(() -> {
      String pushUrl = url == null || url.isBlank()
          ? host.workspaceService().remoteUrl(root, remote) : url;
      String storeFailure = "";
      GitService.SyncResult result = null;
      if (hasCredential) {
        GitService.SwitchResult stored = host.workspaceService().storeCredential(
            root, pushUrl, username, password);
        if (!stored.ok()) {
          storeFailure = branchErrorText(stored);
        }
      }
      if (storeFailure.isEmpty()) {
        result = host.workspaceService().publishBranch(root, remote, url, branch);
        if (!result.ok() && hasCredential && GitService.isAuthFailure(result.message())) {
          // 刚存进去的账密被拒：让助手删掉，别让错误密码留在凭据管理器里拦住下一次。
          host.workspaceService().rejectCredential(root, pushUrl, username, password);
        }
      }
      String failureBeforePush = storeFailure;
      GitService.SyncResult outcome = result;
      Platform.runLater(() -> {
        gitSyncRunning = false;
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (!failureBeforePush.isEmpty()) {
          host.panel().showSyncError(failureBeforePush);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              failureBeforePush);
        } else if (outcome.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_PUBLISH_OK, branch, remote));
        } else {
          String summary = syncFailureText(I18n.get(I18nKeys.UI_GIT_PUSH), outcome.message());
          host.panel().showSyncError(summary);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), summary);
        }
        host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 请求在当前目录初始化 Git 仓库（只对「不是仓库」的目录可用）。
   *
   * <p>确认框里唯一的选择是「要不要写 .gitignore」：非仓库往往是个裸目录，包里可能已经有
   * {@code target} / {@code node_modules} 这类上万文件的产物，先给一份最小忽略规则比事后删引用体面。
   * 不做首次提交——空仓库的第一次提交内容应当由人看过再写。</p>
   */
  void requestInitRepository() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || !Files.isDirectory(root)
        || branchSwitching || gitSyncRunning) {
      return;
    }
    String folder = root.getFileName() == null ? root.toString() : root.getFileName().toString();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_INIT_TITLE),
            I18n.get(I18nKeys.UI_GIT_INIT_SUBTITLE, folder))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"));
    com.fableui.ui.components.FCheckBox gitignore = com.fableui.ui.components.FCheckBox.of(
        I18n.get(I18nKeys.UI_GIT_INIT_GITIGNORE), true);
    dialog.addContent(gitignore);
    Label note = new Label(I18n.get(I18nKeys.UI_GIT_INIT_NOTE));
    note.getStyleClass().add("fx-branch-note");
    note.setWrapText(true);
    note.setAlignment(Pos.TOP_LEFT);
    note.setGraphic(icon(LucideIcon.Glyph.INFO, "fx-branch-compare-icon"));
    dialog.addContent(note);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_INIT));
    confirm.setOnAction(event -> {
      dialog.hide();
      performInitRepository(root, gitignore.isSelected());
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 初始仓库时要写进 .gitignore 的最小集合：构建产物 + IDE 元数据 + 系统垃圾。 */
  private static final List<String> DEFAULT_GITIGNORE = List.of(
      "target/", "build/", "dist/", "out/", "bin/",
      "node_modules/", ".idea/", "*.iml", "*.class",
      ".DS_Store", "Thumbs.db", "*.log");

  /**
   * 后台初始化仓库：成功后重扫（面板会从「非仓库」切到未跟踪清单）。
   *
   * @param root       目录
   * @param gitignore  是否写 .gitignore
   */
  private void performInitRepository(Path root, boolean gitignore) {
    host.panel().showSyncError("");
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_INITIALIZING);
    List<String> lines = gitignore ? DEFAULT_GITIGNORE : List.of();
    host.workspaceExecutor().execute(() -> {
      GitService.SwitchResult result = host.workspaceService().initRepository(root, lines);
      boolean identity = result.ok() && host.workspaceService().hasCommitIdentity(root);
      String branch = result.ok() ? host.workspaceService().readStatus(root).branch() : "";
      Platform.runLater(() -> {
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_INIT_OK, branch));
          if (!identity) {
            // 只提示、不改配置：往用户全局里塞一个名字比报错更糟。
            host.notices().show(FNotice.Level.WARNING, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
                I18n.get(I18nKeys.UI_GIT_INIT_IDENTITY));
          }
        } else {
          String text = branchErrorText(result);
          host.panel().showSyncError(text);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), text);
        }
        host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 提交行右键 Cherry-pick：确认目标提交后后台执行；多提交按旧→新顺序传入。
   *
   * @param commits 选中的提交（旧→新）
   */
  void requestCherryPick(List<GitHistory.Commit> commits) {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || commits == null || commits.isEmpty()
            || branchSwitching || gitSyncRunning) {
      return;
    }
    List<GitHistory.Commit> targets = List.copyOf(commits);
    List<String> hashes = targets.stream().map(GitHistory.Commit::hash).toList();
    VBox list = new VBox(4);
    for (GitHistory.Commit commit : targets) {
      Label row = new Label(commit.shortHash() + "  " + commit.subject());
      row.getStyleClass().add("fx-branch-compare-from");
      row.setWrapText(true);
      list.getChildren().add(row);
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_CHERRY_PICK_TITLE),
            I18n.get(I18nKeys.UI_GIT_CHERRY_PICK_SUBTITLE, targets.size()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.GIT_COMMIT, "fx-branch-compare-icon"));
    dialog.addContent(list);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_CHERRY_PICK_ACTION),
        FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      dialog.hide();
      performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_CHERRY_PICKING,
          () -> host.workspaceService().cherryPick(root, hashes),
          I18nKeys.UI_GIT_CHERRY_PICK_OK, I18nKeys.UI_GIT_CHERRY_PICK_FAILED);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * 提交行右键 Revert：确认后后台生成反向提交，冲突进入统一操作横幅。
   *
   * @param commit 目标提交
   */
  void requestRevert(GitHistory.Commit commit) {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || commit == null
            || branchSwitching || gitSyncRunning) {
      return;
    }
    String hash = commit.hash();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REVERT_TITLE),
            I18n.get(I18nKeys.UI_GIT_REVERT_SUBTITLE, commit.shortHash()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.UNDO, "fx-branch-compare-icon"));
    Label subject = new Label(commit.subject());
    subject.getStyleClass().add("fx-branch-compare-from");
    subject.setWrapText(true);
    dialog.addContent(subject);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_REVERT_ACTION),
        FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      dialog.hide();
      performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_REVERTING,
          () -> host.workspaceService().revertCommit(root, hash),
          I18nKeys.UI_GIT_REVERT_OK, I18nKeys.UI_GIT_REVERT_FAILED);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * 提交行右键 Reset：选择 Soft / Mixed / Hard 并 danger 确认；Hard 列出会被丢弃的已跟踪改动。
   *
   * @param commit 目标提交
   */
  void requestReset(GitHistory.Commit commit) {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || commit == null
            || branchSwitching || gitSyncRunning) {
      return;
    }
    GitSnapshot snapshot = host.panel().snapshot();
    String branch = snapshot == null ? "" : snapshot.branch();
    FSelect<String> modeSelect = new FSelect<String>()
        .setItems(List.of("soft", "mixed", "hard"))
        .select("mixed")
        .setTextProvider(mode -> I18n.get(switch (mode) {
          case "soft" -> I18nKeys.UI_GIT_RESET_MODE_SOFT;
          case "hard" -> I18nKeys.UI_GIT_RESET_MODE_HARD;
          default -> I18nKeys.UI_GIT_RESET_MODE_MIXED;
        }));
    FField modeField = FField.of(I18n.get(I18nKeys.UI_GIT_RESET_MODE_LABEL), modeSelect);
    Label desc = new Label();
    desc.getStyleClass().add("fx-branch-note");
    desc.setWrapText(true);
    Runnable refreshDesc = () -> {
      String mode = modeSelect.selected() == null ? "mixed" : modeSelect.selected();
      desc.setText(I18n.get(switch (mode) {
        case "soft" -> I18nKeys.UI_GIT_RESET_DESC_SOFT;
        case "hard" -> I18nKeys.UI_GIT_RESET_DESC_HARD;
        default -> I18nKeys.UI_GIT_RESET_DESC_MIXED;
      }));
    };
    refreshDesc.run();
    modeSelect.selectedProperty().addListener((obs, oldValue, value) -> refreshDesc.run());

    List<String> tracked = new ArrayList<>();
    if (snapshot != null) {
      snapshot.staged().forEach(change -> tracked.add(change.path()));
      snapshot.unstaged().forEach(change -> {
        if (!tracked.contains(change.path())) {
          tracked.add(change.path());
        }
      });
    }
    Label hardRisk = new Label(tracked.isEmpty()
        ? I18n.get(I18nKeys.UI_GIT_RESET_HARD_RISK_CLEAN)
        : I18n.get(I18nKeys.UI_GIT_RESET_HARD_RISK, tracked.size()));
    hardRisk.getStyleClass().add("fx-branch-danger-note");
    hardRisk.setWrapText(true);
    VBox hardBox = new VBox(4, hardRisk);
    if (!tracked.isEmpty()) {
      hardBox.getChildren().add(dangerFileList(tracked));
    }
    Runnable refreshRisk = () -> {
      boolean hard = "hard".equals(modeSelect.selected());
      hardBox.setVisible(hard);
      hardBox.setManaged(hard);
    };
    refreshRisk.run();
    modeSelect.selectedProperty().addListener((obs, oldValue, value) -> refreshRisk.run());

    VBox content = new VBox(10, modeField, desc, hardBox);
    content.setFillWidth(true);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_RESET_TITLE),
            I18n.get(I18nKeys.UI_GIT_RESET_SUBTITLE, branch, commit.shortHash()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(icon(LucideIcon.Glyph.UNDO, "fx-branch-danger-icon"));
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_RESET_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      String mode = modeSelect.selected() == null ? "mixed" : modeSelect.selected();
      dialog.hide();
      performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_RESETTING,
          () -> host.workspaceService().resetTo(root, commit.hash(), mode),
          I18nKeys.UI_GIT_RESET_OK, I18nKeys.UI_GIT_RESET_FAILED);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 历史救援写操作（Revert / Cherry-pick / Reset）通用后台流程。 */
  private void performHistoryWrite(Path root, String taskKey,
                                   Supplier<GitService.SyncResult> action,
                                   String successKey, String failKey) {
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        taskKey);
    host.workspaceExecutor().execute(() -> {
      GitService.SyncResult result = action.get();
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(successKey));
        } else {
          String keyed = gitKeyedFailure(result);
          String text = keyed.isBlank()
              ? I18n.get(failKey, gitDetail(result.message())) : keyed;
          host.panel().showSyncError(text);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), text);
        }
        host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
        host.refreshWorkspace();
      });
    });
  }

  /** 跳过当前 Cherry-pick 冲突提交（统一横幅 Skip）。 */
  void requestSkipOperation() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || branchSwitching || gitSyncRunning) {
      return;
    }
    performMergeAction(root, MergeAction.SKIP, List.of());
  }

  /**
   * 放弃进行中的合并：先确认（会把冲突文件全部丢掉），再后台跑 {@code git merge --abort}。
   */
  void requestAbortMerge() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || branchSwitching || gitSyncRunning) {
      return;
    }
    WorkspaceSnapshot workspace = host.workspace();
    GitService.MergeState merge = workspace == null
        ? GitService.MergeState.none() : workspace.merge();
    int conflicts = merge.conflicts().size();
    GitSnapshot snapshot = host.panel().snapshot();
    String branch = snapshot == null ? "" : snapshot.branch();

    boolean cherryAbort = merge.operation() == GitService.MergeState.Operation.CHERRY_PICK;
    boolean revertAbort = merge.operation() == GitService.MergeState.Operation.REVERT;
    boolean rebaseAbort = merge.operation() == GitService.MergeState.Operation.REBASE;
    String title = cherryAbort ? I18n.get(I18nKeys.UI_GIT_ABORT_CHERRY_PICK_TITLE)
        : revertAbort ? I18n.get(I18nKeys.UI_GIT_ABORT_REVERT_TITLE)
        : rebaseAbort ? I18n.get(I18nKeys.UI_GIT_ABORT_REBASE_TITLE)
        : I18n.get(I18nKeys.UI_GIT_ABORT_MERGE_TITLE);
    String subtitle = cherryAbort || revertAbort || rebaseAbort
        ? I18n.get(I18nKeys.UI_GIT_ABORT_OPERATION_SUBTITLE,
            I18n.get(cherryAbort ? I18nKeys.UI_GIT_CONFLICT_OPERATION_CHERRY_PICK
                : revertAbort ? I18nKeys.UI_GIT_CONFLICT_OPERATION_REVERT
                : I18nKeys.UI_GIT_CONFLICT_OPERATION_REBASE),
            branch, conflicts)
        : I18n.get(I18nKeys.UI_GIT_ABORT_MERGE_SUBTITLE, branch, conflicts);
    FxDialog dialog = FxDialog.of(title, subtitle)
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(icon(LucideIcon.Glyph.UNDO, "fx-branch-danger-icon"));
    if (!merge.conflicts().isEmpty()) {
      dialog.addContent(dangerFileList(merge.conflicts()));
    }
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(cherryAbort ? I18nKeys.UI_GIT_ABORT_CHERRY_PICK
        : revertAbort ? I18nKeys.UI_GIT_ABORT_REVERT
        : rebaseAbort ? I18nKeys.UI_GIT_ABORT_REBASE
        : I18nKeys.UI_GIT_ABORT_MERGE));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      dialog.hide();
      performMergeAction(root, MergeAction.ABORT, List.of());
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * 把冲突文件标记为已解决（{@code git add}）：不改文件内容，只把「已手工改好」的结果放进暂存区。
   *
   * @param paths 冲突文件；空表示全部剩余冲突
   */
  void requestMarkMergeResolved(List<String> paths) {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || branchSwitching || gitSyncRunning) {
      return;
    }
    WorkspaceSnapshot workspace = host.workspace();
    List<String> targets = paths == null || paths.isEmpty()
        ? (workspace == null ? List.of() : workspace.merge().conflicts())
        : paths;
    if (targets.isEmpty()) {
      return;
    }
    performMergeAction(root, MergeAction.RESOLVE, targets);
  }

  /**
   * 收尾合并：{@code git commit --no-edit}，沿用 Git 写好的合并信息。
   */
  void requestContinueMerge() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || branchSwitching || gitSyncRunning) {
      return;
    }
    performMergeAction(root, MergeAction.CONTINUE, List.of());
  }

  /**
   * 冲突文件采用某一侧版本（ours＝当前分支，theirs＝被合入的分支）并暂存。
   *
   * @param paths 冲突文件；空表示全部剩余冲突
   * @param ours  true 采用当前分支版本，false 采用合入分支版本
   */
  void requestAcceptMergeSide(List<String> paths, boolean ours) {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || branchSwitching || gitSyncRunning) {
      return;
    }
    WorkspaceSnapshot workspace = host.workspace();
    List<String> targets = paths == null || paths.isEmpty()
        ? (workspace == null ? List.of() : workspace.merge().conflicts())
        : paths;
    if (targets.isEmpty()) {
      return;
    }
    performMergeAction(root, ours ? MergeAction.ACCEPT_OURS : MergeAction.ACCEPT_THEIRS, targets);
  }

  /** 合并态上的动作。 */
  private enum MergeAction {
    /** 放弃进行中的操作。 */
    ABORT,
    /** 标记冲突文件已解决。 */
    RESOLVE,
    /** 采用当前分支版本。 */
    ACCEPT_OURS,
    /** 采用合入分支版本。 */
    ACCEPT_THEIRS,
    /** 继续当前操作（合并 / Revert / Cherry-pick）。 */
    CONTINUE,
    /** 跳过当前 Cherry-pick 冲突提交。 */
    SKIP
  }

  /**
   * 后台执行合并态动作，完成后重扫工作区让横幅自己消失 / 更新。
   *
   * @param root   仓库根
   * @param action 动作
   * @param paths  标记已解决时的目标文件
   */
  private void performMergeAction(Path root, MergeAction action, List<String> paths) {
    GitSnapshot snapshot = host.panel().snapshot();
    String branch = snapshot == null ? "" : snapshot.branch();
    WorkspaceSnapshot workspaceBefore = host.workspace();
    GitService.MergeState.Operation beforeOp = workspaceBefore == null
        ? GitService.MergeState.Operation.NONE : workspaceBefore.merge().operation();
    host.panel().setBusy(true);
    host.panel().showSyncError("");
    host.setToolsDisabled(true);
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        beforeOp == GitService.MergeState.Operation.REBASE
            ? I18nKeys.UI_STATUS_TASK_REBASING : I18nKeys.UI_STATUS_TASK_MERGING);
    host.workspaceExecutor().execute(() -> {
      GitService.SwitchResult result = switch (action) {
        case ABORT -> host.workspaceService().abortMerge(root);
        case RESOLVE -> host.workspaceService().markMergeResolved(root, paths);
        case ACCEPT_OURS -> host.workspaceService().acceptMergeSide(root, paths, true);
        case ACCEPT_THEIRS -> host.workspaceService().acceptMergeSide(root, paths, false);
        case CONTINUE -> {
          GitService.SyncResult cont = host.workspaceService().continueOperation(root);
          yield new GitService.SwitchResult(cont.ok(), cont.message(), cont.messageKey());
        }
        case SKIP -> {
          GitService.SyncResult skip = host.workspaceService().skipOperation(root);
          yield new GitService.SwitchResult(skip.ok(), skip.message(), skip.messageKey());
        }
      };
      // Abort / Continue 成功后读取实际落点通知会话（新版合并全程不切分支，落点不变就不通知）。
      String nextBranch = branch;
      if (result.ok() && (action == MergeAction.ABORT || action == MergeAction.CONTINUE)) {
        GitStatus status = host.workspaceService().readStatus(root);
        if (status != null && status.branch() != null && !status.branch().isBlank()) {
          nextBranch = status.branch();
        }
      }
      final String landed = nextBranch;
      Platform.runLater(() -> {
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (result.ok()) {
          if (!java.util.Objects.equals(branch, landed)) {
            SessionController controller = host.sessionController();
            if (controller != null) {
              controller.branchSwitched(landed, false);
            }
          }
          String text = switch (action) {
            case ABORT -> switch (beforeOp) {
              case REVERT -> I18n.get(I18nKeys.UI_GIT_ABORT_REVERT_OK,
                  landed.isBlank() ? branch : landed);
              case CHERRY_PICK -> I18n.get(I18nKeys.UI_GIT_ABORT_CHERRY_PICK_OK,
                  landed.isBlank() ? branch : landed);
              case REBASE -> I18n.get(I18nKeys.UI_GIT_ABORT_REBASE_OK,
                  landed.isBlank() ? branch : landed);
              default -> I18n.get(I18nKeys.UI_GIT_ABORT_MERGE_OK,
                  landed.isBlank() ? branch : landed);
            };
            case RESOLVE -> I18n.get(I18nKeys.UI_GIT_RESOLVE_MERGE_OK, paths.size());
            case ACCEPT_OURS -> I18n.get(I18nKeys.UI_GIT_ACCEPT_OURS_OK, paths.size());
            case ACCEPT_THEIRS -> I18n.get(I18nKeys.UI_GIT_ACCEPT_THEIRS_OK, paths.size());
            case SKIP -> I18n.get(I18nKeys.UI_GIT_SKIP_OPERATION_OK);
            case CONTINUE -> switch (beforeOp) {
              case REVERT -> I18n.get(I18nKeys.UI_GIT_CONTINUE_REVERT_OK,
                  landed.isBlank() ? branch : landed);
              case CHERRY_PICK -> I18n.get(I18nKeys.UI_GIT_CONTINUE_CHERRY_PICK_OK,
                  landed.isBlank() ? branch : landed);
              case REBASE -> I18n.get(I18nKeys.UI_GIT_CONTINUE_REBASE_OK,
                  landed.isBlank() ? branch : landed);
              default -> I18n.get(I18nKeys.UI_GIT_CONTINUE_MERGE_OK,
                  landed.isBlank() ? branch : landed);
            };
          };
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), text);
        } else {
          String text = branchErrorText(result);
          host.panel().showSyncError(text);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), text);
        }
        host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
        host.refreshWorkspace();
      });
    });
  }

  // M5/M6: Rebase / 提交操作 / 分支比较 / 忽略规则 / Reflog / Hunk

  /** 把当前分支 Rebase 到指定提交（提交行右键）。 */
  void requestRebase(GitHistory.Commit commit) {
    Path root = host.projectRoot();
    if (commit == null || host.previewMode() || root == null || branchSwitching
            || gitSyncRunning) {
      return;
    }
    GitSnapshot snapshot = host.panel().snapshot();
    String branch = snapshot == null ? "" : snapshot.branch();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REBASE_TITLE),
        I18n.get(I18nKeys.UI_GIT_REBASE_SUBTITLE, branch, commit.shortHash()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_REBASE_ACTION));
    confirm.setOnAction(event -> {
      dialog.hide();
      performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_REBASING,
          () -> host.workspaceService().rebase(root, commit.hash()),
          I18nKeys.UI_GIT_REBASE_OK, I18nKeys.UI_GIT_REBASE_FAILED);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 在指定提交上创建本地分支（不切换）。 */
  void requestCreateBranchAt(GitHistory.Commit commit) {
    Path root = host.projectRoot();
    if (commit == null || host.previewMode() || root == null || branchSwitching
            || gitSyncRunning) {
      return;
    }
    WorkspaceSnapshot workspace = host.workspace();
    FTextField field = new FTextField();
    field.setMaxWidth(Double.MAX_VALUE);
    field.setPromptText(I18n.get(I18nKeys.UI_GIT_CREATE_PROMPT));
    VBox content = new VBox(8, field);
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_BRANCH_CREATE_HERE_TITLE),
        I18n.get(I18nKeys.UI_GIT_BRANCH_CREATE_HERE_SUBTITLE, commit.shortHash()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT);
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_CREATE_ACTION));
    confirm.setDisable(true);
    field.textProperty().addListener((obs, old, value) -> {
      String name = value == null ? "" : value.trim();
      boolean valid = GitService.isValidBranchName(name);
      boolean exists = valid && workspace != null && workspace.branches().contains(name);
      confirm.setDisable(!valid || exists);
    });
    confirm.setOnAction(event -> {
      String name = field.getText() == null ? "" : field.getText().trim();
      if (name.isEmpty()) {
        return;
      }
      dialog.hide();
      performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_CREATING_BRANCH,
          () -> host.workspaceService().createBranchAt(root, name, commit.hash()),
          I18nKeys.UI_GIT_BRANCH_CREATE_HERE_OK, I18nKeys.UI_GIT_CREATE_FAILED);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
    Platform.runLater(field::requestFocus);
  }

  /** 检出指定提交（detached HEAD），确认框明确提示此后新提交不属于任何分支。 */
  void requestCheckoutCommit(GitHistory.Commit commit) {
    Path root = host.projectRoot();
    if (commit == null || host.previewMode() || root == null || branchSwitching
            || gitSyncRunning) {
      return;
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_CHECKOUT_COMMIT_TITLE),
        I18n.get(I18nKeys.UI_GIT_CHECKOUT_COMMIT_SUBTITLE, commit.shortHash()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.WARN)
        .icon(icon(LucideIcon.Glyph.ALERT, "fx-branch-warning-icon"));
    Label note = new Label(I18n.get(I18nKeys.UI_GIT_CHECKOUT_COMMIT_NOTE));
    note.setWrapText(true);
    note.getStyleClass().add("fx-branch-note");
    dialog.addContent(note);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_CHECKOUT_COMMIT_ACTION));
    confirm.setOnAction(event -> {
      dialog.hide();
      performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_SWITCHING_BRANCH,
          () -> host.workspaceService().checkoutCommit(root, commit.hash()),
          I18nKeys.UI_GIT_CHECKOUT_COMMIT_OK, I18nKeys.UI_GIT_SWITCH_FAILED);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /** 比较当前分支与指定分支，弹出 ahead / behind、两侧提交与差异文件。 */
  void requestCompareBranch(String target) {
    Path root = host.projectRoot();
    if (target == null || target.isBlank() || host.previewMode() || root == null) {
      return;
    }
    WorkspaceSnapshot workspace = host.workspace();
    String base = workspace == null ? "" : workspace.branch();
    if (base.isBlank()) {
      return;
    }
    host.workspaceExecutor().execute(() -> {
      GitBranchCompare result = host.workspaceService().compareBranches(root, base, target);
      Platform.runLater(() -> {
        if (!root.equals(host.projectRoot())) {
          return;
        }
        if (!result.ok()) {
          String text = I18n.get(I18nKeys.UI_GIT_COMPARE_FAILED, result.error());
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              text);
          return;
        }
        FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_COMPARE_TITLE),
            I18n.get(I18nKeys.UI_GIT_COMPARE_SUBTITLE, base, target))
            .size(FxDialog.Size.MEDIUM)
            .tone(FxDialog.Tone.ACCENT);
        VBox body = new VBox(4);
        Label summary = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_SUMMARY,
            result.ahead(), result.behind()));
        summary.getStyleClass().add("fx-branch-note");
        body.getChildren().add(summary);
        body.getChildren().add(compareSection(I18n.get(I18nKeys.UI_GIT_COMPARE_AHEAD, base),
            result.aheadCommits()));
        body.getChildren().add(compareSection(I18n.get(I18nKeys.UI_GIT_COMPARE_BEHIND,
            target), result.behindCommits()));
        body.getChildren().add(compareFileSection(result.changedFiles()));
        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(body);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(260);
        dialog.setContent(scroll);
        FButton close = FButton.of(I18n.get(I18nKeys.UI_COMMON_CLOSE));
        close.setOnAction(event -> dialog.hide());
        dialog.addAction(close);
        dialog.show(host.overlay());
      });
    });
  }

  private static VBox compareSection(String title, List<GitHistory.Commit> commits) {
    VBox box = new VBox(2);
    Label head = new Label(title);
    head.getStyleClass().add("fx-git-group-title");
    box.getChildren().add(head);
    if (commits.isEmpty()) {
      Label empty = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
      empty.getStyleClass().add("fx-branch-note");
      box.getChildren().add(empty);
    } else {
      for (GitHistory.Commit commit : commits) {
        Label row = new Label(commit.shortHash() + "  " + commit.subject());
        row.getStyleClass().add("fx-branch-compare-from");
        row.setWrapText(true);
        box.getChildren().add(row);
      }
    }
    return box;
  }

  private static VBox compareFileSection(List<String> files) {
    VBox box = new VBox(2);
    Label head = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_FILES));
    head.getStyleClass().add("fx-git-group-title");
    box.getChildren().add(head);
    if (files.isEmpty()) {
      Label empty = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
      empty.getStyleClass().add("fx-branch-note");
      box.getChildren().add(empty);
    } else {
      for (String file : files) {
        Label row = new Label(file);
        row.getStyleClass().add("fx-branch-compare-from");
        row.setWrapText(true);
        box.getChildren().add(row);
      }
    }
    return box;
  }

  /** 把选中的未跟踪文件追加到 .gitignore，完成后重扫。 */
  void requestAddToIgnore(List<String> paths) {
    Path root = host.projectRoot();
    if (paths == null || paths.isEmpty() || host.previewMode() || root == null
            || branchSwitching || gitSyncRunning) {
      return;
    }
    performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_RESTORING,
        () -> host.workspaceService().addToGitignore(root, paths),
        I18nKeys.UI_GIT_IGNORE_SAVED, I18nKeys.UI_GIT_IGNORE_FAILED);
  }


  /** 查看 reflog，并可在此记录上创建分支或 Reset 当前分支。 */
  void requestReflog() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null) {
      return;
    }
    host.workspaceExecutor().execute(() -> {
      List<GitService.ReflogEntry> entries = host.workspaceService().readReflog(root, 100);
      Platform.runLater(() -> {
        if (!root.equals(host.projectRoot())) {
          return;
        }
        FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REFLOG_TITLE),
            I18n.get(I18nKeys.UI_GIT_REFLOG_SUBTITLE))
            .size(FxDialog.Size.MEDIUM)
            .tone(FxDialog.Tone.ACCENT);
        VBox list = new VBox(4);
        if (entries.isEmpty()) {
          Label empty = new Label(I18n.get(I18nKeys.UI_GIT_REFLOG_EMPTY));
          empty.getStyleClass().add("fx-branch-note");
          list.getChildren().add(empty);
        }
        for (GitService.ReflogEntry entry : entries) {
          Label text = new Label(entry.shortHash() + "  " + entry.selector() + "  "
              + entry.subject());
          text.getStyleClass().add("fx-branch-compare-from");
          text.setWrapText(true);
          FButton branch = FButton.of(I18n.get(I18nKeys.UI_GIT_REFLOG_CREATE_BRANCH))
              .buttonHeight(24);
          branch.setOnAction(event -> {
            dialog.hide();
            requestCreateBranchAt(commitOf(entry));
          });
          FButton reset = FButton.of(I18n.get(I18nKeys.UI_GIT_REFLOG_RESTORE))
              .buttonHeight(24);
          reset.setOnAction(event -> {
            dialog.hide();
            requestReset(commitOf(entry));
          });
          javafx.scene.layout.HBox row = new javafx.scene.layout.HBox(8, text, branch, reset);
          row.setAlignment(Pos.CENTER_LEFT);
          javafx.scene.layout.HBox.setHgrow(text, javafx.scene.layout.Priority.ALWAYS);
          list.getChildren().add(row);
        }
        javafx.scene.control.ScrollPane scroll =
            new javafx.scene.control.ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(360);
        dialog.setContent(scroll);
        FButton close = FButton.of(I18n.get(I18nKeys.UI_COMMON_CLOSE));
        close.setOnAction(event -> dialog.hide());
        dialog.addAction(close);
        dialog.show(host.overlay());
      });
    });
  }

  private static GitHistory.Commit commitOf(GitService.ReflogEntry entry) {
    return new GitHistory.Commit(entry.hash(), entry.shortHash(), List.of(), entry.author(),
        entry.time(), List.of(), entry.subject());
  }

  /** 对工作区 diff 页签中的单个 hunk 执行 Stage / Unstage / Discard。 */
  void requestHunkAction(String path, GitService.HunkAction action, int hunkIndex) {
    Path root = host.projectRoot();
    if (path == null || path.isBlank() || action == null || host.previewMode() || root == null
            || branchSwitching || gitSyncRunning) {
      return;
    }
    if (action == GitService.HunkAction.DISCARD) {
      FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_HUNK_DISCARD_TITLE),
          I18n.get(I18nKeys.UI_GIT_HUNK_DISCARD_SUBTITLE) + "\n" + path)
          .size(FxDialog.Size.MEDIUM)
          .tone(FxDialog.Tone.DANGER)
          .icon(icon(LucideIcon.Glyph.ALERT_CIRCLE, "fx-branch-danger-icon"));
      FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
      cancel.setOnAction(event -> dialog.hide());
      FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_HUNK_DISCARD_ACTION));
      confirm.getStyleClass().add("f-button-danger");
      confirm.setOnAction(event -> {
        dialog.hide();
        performHunkAction(root, path, action, hunkIndex);
      });
      dialog.addAction(cancel);
      dialog.addAction(confirm);
      dialog.show(host.overlay());
      return;
    }
    performHunkAction(root, path, action, hunkIndex);
  }

  private void performHunkAction(Path root, String path, GitService.HunkAction action,
                                 int hunkIndex) {
    performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_RESTORING,
        () -> host.workspaceService().performHunkAction(root, path, hunkIndex, action),
        I18nKeys.UI_GIT_HUNK_OK, I18nKeys.UI_GIT_HUNK_FAILED);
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
   * 无 upstream 时是否可以直接把当前分支推送到 {@code origin} 并绑定 upstream。
   *
   * <p>只有已存在 {@code origin}、当前分支至少有一个提交且处于具名分支上才走直推；
   * 其余情况（没有远端、没有 {@code origin}、空分支、detached HEAD）仍走发布对话框。</p>
   *
   * @param commits 当前分支是否已有提交
   * @param branch  当前分支名；detached HEAD 时为空
   * @param remotes 仓库已配置的远端名列表
   * @return true 表示可以直接执行 {@code git push -u origin <branch>}
   */
  static boolean canAutoPublishToOrigin(boolean commits, String branch, List<String> remotes) {
    return commits && branch != null && !branch.isBlank()
        && remotes != null && remotes.contains("origin");
  }

  /**
   * Git 操作对应的状态栏任务文案 key。
   *
   * @param operation fetch / pull / commit / push
   * @return i18n key
   */
  private static String gitTaskKey(String operation) {
    return switch (operation) {
      case "fetch" -> I18nKeys.UI_STATUS_TASK_FETCHING;
      case "pull" -> I18nKeys.UI_STATUS_TASK_PULLING;
      case "commit" -> I18nKeys.UI_STATUS_TASK_COMMITTING;
      case "push" -> I18nKeys.UI_STATUS_TASK_PUSHING;
      default -> throw new IllegalArgumentException("Unsupported git operation: " + operation);
    };
  }

  /** Git 操作的展示名（用于就地错误文案）。 */
  private static String gitOperationLabel(String operation) {
    return I18n.get(switch (operation) {
      case "fetch" -> I18nKeys.UI_GIT_FETCH;
      case "pull" -> I18nKeys.UI_GIT_PULL;
      case "commit" -> I18nKeys.UI_GIT_COMMIT;
      case "push" -> I18nKeys.UI_GIT_PUSH;
      default -> throw new IllegalArgumentException("Unsupported git operation: " + operation);
    });
  }

  /** Git 操作成功文案（通知正文）。 */
  private static String gitSuccessText(String operation) {
    return I18n.get(switch (operation) {
      case "fetch" -> I18nKeys.UI_GIT_FETCH_OK;
      case "pull" -> I18nKeys.UI_GIT_PULL_OK;
      case "commit" -> I18nKeys.UI_GIT_COMMIT_OK;
      case "push" -> I18nKeys.UI_GIT_PUSH_OK;
      default -> throw new IllegalArgumentException("Unsupported git operation: " + operation);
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
