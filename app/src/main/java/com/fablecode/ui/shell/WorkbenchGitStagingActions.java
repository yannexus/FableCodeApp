package com.fablecode.ui.shell;

import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.LogRedactor;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FCheckBox;
import com.fableui.ui.components.FField;
import com.fableui.ui.components.FTextArea;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Git 暂存 / 提交 / 修改工作区：Stage / Unstage、Amend、撤销最近提交、回滚、删除未跟踪、
 * 初始化仓库、忽略规则与 hunk 操作。
 */
final class WorkbenchGitStagingActions {

  /** 初始仓库时要写进 .gitignore 的最小集合：构建产物 + IDE 元数据 + 系统垃圾。 */
  private static final List<String> DEFAULT_GITIGNORE = List.of(
      "target/", "build/", "dist/", "out/", "bin/",
      "node_modules/", ".idea/", "*.iml", "*.class",
      ".DS_Store", "Thumbs.db", "*.log");

  /** 共享上下文。 */
  private final WorkbenchGitSupport support;

  /** 宿主。 */
  private final WorkbenchGitActions.Host host;

  /**
   * 构造。
   *
   * @param support 共享上下文
   */
  WorkbenchGitStagingActions(WorkbenchGitSupport support) {
    this.support = support;
    this.host = support.host();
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
    if (support.gitSyncRunning()) {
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
    support.gitSyncRunning(true);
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
        support.finishGitWrite();
        if (!result.ok()) {
          String summary = WorkbenchGitSupport.gitKeyedFailure(result);
          if (summary.isBlank()) {
            summary = I18n.get(stage ? I18nKeys.UI_GIT_STAGE_FAILED
                : I18nKeys.UI_GIT_UNSTAGE_FAILED,
                WorkbenchGitSupport.gitDetail(result.message()));
          }
          support.showGitFailure(summary);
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
    if (support.gitSyncRunning()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    if (host.previewMode() || root == null || !Files.isDirectory(root)) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_NO_REPO));
      return;
    }
    support.gitSyncRunning(true);
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.workspaceExecutor().execute(() -> {
      boolean hasCommits = host.workspaceService().hasCommits(root);
      String last = hasCommits ? host.workspaceService().lastCommitMessage(root) : "";
      Platform.runLater(() -> {
        support.gitSyncRunning(false);
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (!hasCommits || last == null || last.isBlank()) {
          support.showGitFailure(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_COMMITS));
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.PENCIL, "fx-branch-warning-icon"));
    dialog.setContent(content);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_AMEND_ACTION),
        FButton.Variant.PRIMARY);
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
    if (support.gitSyncRunning()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    support.gitSyncRunning(true);
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_AMENDING);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().amend(root, message, includeStaged);
      Platform.runLater(() -> {
        support.finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_AMEND_OK));
        } else {
          String summary = WorkbenchGitSupport.gitKeyedFailure(result);
          if (summary.isBlank()) {
            summary = I18n.get(I18nKeys.UI_GIT_AMEND_FAILED,
                WorkbenchGitSupport.gitDetail(result.message()));
          }
          support.showGitFailure(summary);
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
    if (support.gitSyncRunning()) {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.UNDO, "fx-branch-warning-icon"));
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
    support.gitSyncRunning(true);
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_UNDOING_COMMIT);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().undoLastCommit(root);
      Platform.runLater(() -> {
        support.finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_UNDO_COMMIT_OK, branch));
        } else {
          String summary = WorkbenchGitSupport.gitKeyedFailure(result);
          if (summary.isBlank()) {
            summary = I18n.get(I18nKeys.UI_GIT_UNDO_COMMIT_FAILED,
                WorkbenchGitSupport.gitDetail(result.message()));
          }
          support.showGitFailure(summary);
        }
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
    if (support.gitSyncRunning()) {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.UNDO, "fx-branch-danger-icon"));
    dialog.addContent(WorkbenchGitSupport.dangerFileList(paths));
    if (!added.isEmpty()) {
      Label note = new Label(I18n.get(I18nKeys.UI_GIT_ROLLBACK_DELETE_NOTE, added.size()));
      note.getStyleClass().addAll("fx-branch-note", "fx-branch-note-danger");
      note.setWrapText(true);
      note.setAlignment(Pos.TOP_LEFT);
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT_CIRCLE,
          "fx-branch-danger-icon"));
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
    if (support.gitSyncRunning()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_DELETE_TITLE),
            I18n.get(I18nKeys.UI_GIT_DELETE_BODY, paths.size()))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.DANGER)
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
    dialog.addContent(WorkbenchGitSupport.dangerFileList(paths));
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
   * 请求在当前目录初始化 Git 仓库（只对「不是仓库」的目录可用）。
   *
   * <p>确认框里唯一的选择是「要不要写 .gitignore」：非仓库往往是个裸目录，包里可能已经有
   * {@code target} / {@code node_modules} 这类上万文件的产物，先给一份最小忽略规则比事后删引用体面。
   * 不做首次提交——空仓库的第一次提交内容应当由人看过再写。</p>
   */
  void requestInitRepository() {
    Path root = host.projectRoot();
    if (host.previewMode() || root == null || !Files.isDirectory(root)
        || support.branchSwitching() || support.gitSyncRunning()) {
      return;
    }
    String folder = root.getFileName() == null ? root.toString() : root.getFileName().toString();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_INIT_TITLE),
            I18n.get(I18nKeys.UI_GIT_INIT_SUBTITLE, folder))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.GIT, "fx-branch-compare-icon"));
    FCheckBox gitignore = FCheckBox.of(
        I18n.get(I18nKeys.UI_GIT_INIT_GITIGNORE), true);
    dialog.addContent(gitignore);
    Label note = new Label(I18n.get(I18nKeys.UI_GIT_INIT_NOTE));
    note.getStyleClass().add("fx-branch-note");
    note.setWrapText(true);
    note.setAlignment(Pos.TOP_LEFT);
    note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.INFO,
        "fx-branch-compare-icon"));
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
                I18n.get(I18nKeys.UI_GIT_INIT_GITIGNORE));
          }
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

  /** 把选中的未跟踪文件追加到 .gitignore，完成后重扫。 */
  void requestAddToIgnore(List<String> paths) {
    Path root = host.projectRoot();
    if (paths == null || paths.isEmpty() || host.previewMode() || root == null
            || support.branchSwitching() || support.gitSyncRunning()) {
      return;
    }
    support.performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_RESTORING,
        () -> host.workspaceService().addToGitignore(root, paths),
        I18nKeys.UI_GIT_IGNORE_SAVED, I18nKeys.UI_GIT_IGNORE_FAILED);
  }

  /** 对工作区 diff 页签中的单个 hunk 执行 Stage / Unstage / Discard。 */
  void requestHunkAction(String path, GitService.HunkAction action, int hunkIndex) {
    Path root = host.projectRoot();
    if (path == null || path.isBlank() || action == null || host.previewMode() || root == null
            || support.branchSwitching() || support.gitSyncRunning()) {
      return;
    }
    if (action == GitService.HunkAction.DISCARD) {
      FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_HUNK_DISCARD_TITLE),
          I18n.get(I18nKeys.UI_GIT_HUNK_DISCARD_SUBTITLE) + "\n" + path)
          .size(FxDialog.Size.MEDIUM)
          .tone(FxDialog.Tone.DANGER)
          .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.ALERT_CIRCLE,
              "fx-branch-danger-icon"));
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
    support.performHistoryWrite(root, I18nKeys.UI_STATUS_TASK_RESTORING,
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
}
