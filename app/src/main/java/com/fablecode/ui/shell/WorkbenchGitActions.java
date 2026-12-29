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

  /** Git 写操作共享上下文与并发门禁。 */
  private final WorkbenchGitSupport support;

  /** 各职责子控制器。 */
  private final WorkbenchGitBranchActions branchActions;
  private final WorkbenchGitRemoteActions remoteActions;
  private final WorkbenchGitStagingActions stagingActions;
  private final WorkbenchGitStashActions stashActions;
  private final WorkbenchGitTagActions tagActions;

  /**
   * 构造。
   *
   * @param host 宿主能力
   */
  WorkbenchGitActions(Host host) {
    this.host = host;
    this.support = new WorkbenchGitSupport(host);
    this.branchActions = new WorkbenchGitBranchActions(support);
    WorkbenchGitPublishActions publishActions = new WorkbenchGitPublishActions(support);
    this.remoteActions = new WorkbenchGitRemoteActions(support, publishActions);
    this.stagingActions = new WorkbenchGitStagingActions(support);
    this.stashActions = new WorkbenchGitStashActions(support);
    this.tagActions = new WorkbenchGitTagActions(support);
  }

  /** 分支切换进行中。 */
  boolean branchSwitching() {
    return support.branchSwitching();
  }

  /** 关闭时收起尚未完成的确认框。 */
  void close() {
    support.close();
  }

  // 分支操作
  void requestBranchSwitch(String target) {
    branchActions.requestBranchSwitch(target);
  }

  void requestRemoteCheckout(String ref) {
    branchActions.requestRemoteCheckout(ref);
  }

  void requestBranchDelete(WorkbenchModel.Branch branch) {
    branchActions.requestBranchDelete(branch);
  }

  void requestBranchMerge(WorkbenchModel.Branch target) {
    branchActions.requestBranchMerge(target);
  }

  void requestBranchRename(WorkbenchModel.Branch branch) {
    branchActions.requestBranchRename(branch);
  }

  void requestBranchCreate() {
    branchActions.requestBranchCreate();
  }

  // 远端与同步
  void autoFetchOnStartup() {
    remoteActions.autoFetchOnStartup();
  }

  void performGitOperation(String operation, String message) {
    remoteActions.performGitOperation(operation, message);
  }

  void requestManageRemotes() {
    remoteActions.requestManageRemotes();
  }

  void requestRemoteSync(String kind) {
    remoteActions.requestRemoteSync(kind);
  }

  // 暂存 / 提交 / 回滚
  void performStage(List<String> paths) {
    stagingActions.performStage(paths);
  }

  void performUnstage(List<String> paths) {
    stagingActions.performUnstage(paths);
  }

  void requestAmendLastCommit() {
    stagingActions.requestAmendLastCommit();
  }

  void requestUndoLastCommit() {
    stagingActions.requestUndoLastCommit();
  }

  void requestRollback(List<String> paths) {
    stagingActions.requestRollback(paths);
  }

  void requestDeleteUntracked(List<String> paths) {
    stagingActions.requestDeleteUntracked(paths);
  }

  void requestInitRepository() {
    stagingActions.requestInitRepository();
  }

  void requestAddToIgnore(List<String> paths) {
    stagingActions.requestAddToIgnore(paths);
  }

  void requestHunkAction(String path, GitService.HunkAction action, int hunkIndex) {
    stagingActions.requestHunkAction(path, action, hunkIndex);
  }

  // Stash
  void requestStash() {
    stashActions.requestStash();
  }

  void performStashApply(String ref) {
    stashActions.performStashApply(ref);
  }

  void performStashPop(String ref) {
    stashActions.performStashPop(ref);
  }

  void requestStashDrop(String ref) {
    stashActions.requestStashDrop(ref);
  }

  // Tag
  void requestCreateTag(String target, String targetLabel) {
    tagActions.requestCreateTag(target, targetLabel);
  }

  void requestDeleteTag(String name) {
    tagActions.requestDeleteTag(name);
  }

  void requestPushTag(String name) {
    tagActions.requestPushTag(name);
  }

  void requestDeleteRemoteTag(String name) {
    tagActions.requestDeleteRemoteTag(name);
  }

  /** 按结果里的专用提示 key 生成可读失败摘要；委托共享工具。 */
  static String gitKeyedFailure(GitService.SyncResult result) {
    return WorkbenchGitSupport.gitKeyedFailure(result);
  }

  /** 无 upstream 时是否可以直接把当前分支推送到 {@code origin} 并绑定 upstream。 */
  static boolean canAutoPublishToOrigin(boolean commits, String branch, List<String> remotes) {
    return WorkbenchGitSupport.canAutoPublishToOrigin(commits, branch, remotes);
  }

  /**
   * 提交行右键 Cherry-pick：确认目标提交后后台执行；多提交按旧→新顺序传入。
   *
   * @param commits 选中的提交（旧→新）
   */
  void requestCherryPick(List<GitHistory.Commit> commits) {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || commits == null || commits.isEmpty()
            || support.branchSwitching() || support.gitSyncRunning()) {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.GIT_COMMIT, "fx-branch-compare-icon"));
    dialog.addContent(list);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_CHERRY_PICK_ACTION),
        FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> {
      dialog.hide();
      support.performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_CHERRY_PICKING,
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
            || support.branchSwitching() || support.gitSyncRunning()) {
      return;
    }
    String hash = commit.hash();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REVERT_TITLE),
            I18n.get(I18nKeys.UI_GIT_REVERT_SUBTITLE, commit.shortHash()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.UNDO, "fx-branch-compare-icon"));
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
      support.performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_REVERTING,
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
            || support.branchSwitching() || support.gitSyncRunning()) {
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
      hardBox.getChildren().add(WorkbenchGitSupport.dangerFileList(tracked));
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.UNDO, "fx-branch-danger-icon"));
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_RESET_ACTION));
    confirm.getStyleClass().add("f-button-danger");
    confirm.setOnAction(event -> {
      String mode = modeSelect.selected() == null ? "mixed" : modeSelect.selected();
      dialog.hide();
      support.performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_RESETTING,
          () -> host.workspaceService().resetTo(root, commit.hash(), mode),
          I18nKeys.UI_GIT_RESET_OK, I18nKeys.UI_GIT_RESET_FAILED);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }


  /** 跳过当前 Cherry-pick 冲突提交（统一横幅 Skip）。 */
  void requestSkipOperation() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || support.branchSwitching() || support.gitSyncRunning()) {
      return;
    }
    performMergeAction(root, MergeAction.SKIP, List.of());
  }

  /**
   * 放弃进行中的合并：先确认（会把冲突文件全部丢掉），再后台跑 {@code git merge --abort}。
   */
  void requestAbortMerge() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || support.branchSwitching() || support.gitSyncRunning()) {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.UNDO, "fx-branch-danger-icon"));
    if (!merge.conflicts().isEmpty()) {
      dialog.addContent(WorkbenchGitSupport.dangerFileList(merge.conflicts()));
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
    if (host.previewMode() || root == null || support.branchSwitching() || support.gitSyncRunning()) {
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
    if (host.previewMode() || root == null || support.branchSwitching() || support.gitSyncRunning()) {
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
    if (host.previewMode() || root == null || support.branchSwitching() || support.gitSyncRunning()) {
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
          String text = WorkbenchGitSupport.branchErrorText(result);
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
    if (commit == null || host.previewMode() || root == null || support.branchSwitching()
            || support.gitSyncRunning()) {
      return;
    }
    GitSnapshot snapshot = host.panel().snapshot();
    String branch = snapshot == null ? "" : snapshot.branch();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_REBASE_TITLE),
        I18n.get(I18nKeys.UI_GIT_REBASE_SUBTITLE, branch, commit.shortHash()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"));
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_REBASE_ACTION));
    confirm.setOnAction(event -> {
      dialog.hide();
      support.performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_REBASING,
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
    if (commit == null || host.previewMode() || root == null || support.branchSwitching()
            || support.gitSyncRunning()) {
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
      support.performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_CREATING_BRANCH,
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
    if (commit == null || host.previewMode() || root == null || support.branchSwitching()
            || support.gitSyncRunning()) {
      return;
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_CHECKOUT_COMMIT_TITLE),
        I18n.get(I18nKeys.UI_GIT_CHECKOUT_COMMIT_SUBTITLE, commit.shortHash()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.WARN)
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT, "fx-branch-warning-icon"));
    Label note = new Label(I18n.get(I18nKeys.UI_GIT_CHECKOUT_COMMIT_NOTE));
    note.setWrapText(true);
    note.getStyleClass().add("fx-branch-note");
    dialog.addContent(note);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_CHECKOUT_COMMIT_ACTION));
    confirm.setOnAction(event -> {
      dialog.hide();
      support.performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_SWITCHING_BRANCH,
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
}
