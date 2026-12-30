package com.fablecode.ui.shell;

import com.fablecode.git.GitRemote;
import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogRedactor;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FCheckBox;
import com.fableui.ui.components.FField;
import com.fableui.ui.components.FSelect;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Git 远端与同步：启动静默 fetch、fetch / pull / commit / push、远端管理与指定远端同步。
 */
final class WorkbenchGitRemoteActions {

  /** 共享上下文。 */
  private final WorkbenchGitSupport support;

  /** 宿主。 */
  private final WorkbenchGitActions.Host host;

  /** 发布 / 凭据子控制器。 */
  private final WorkbenchGitPublishActions publishActions;

  /**
   * 构造。
   *
   * @param support        共享上下文
   * @param publishActions 发布 / 凭据子控制器
   */
  WorkbenchGitRemoteActions(WorkbenchGitSupport support,
                            WorkbenchGitPublishActions publishActions) {
    this.support = support;
    this.host = support.host();
    this.publishActions = publishActions;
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
        || support.branchSwitching() || support.gitSyncRunning()) {
      return;
    }
    support.gitSyncRunning(true);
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
        support.gitSyncRunning(false);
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
    if (support.gitSyncRunning()) {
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
    support.gitSyncRunning(true);
    host.panel().setBusy(true);
    // Git 操作进行中禁用全部工具按钮：同一仓库并发跑多个写操作会互相踩踏，
    // 让用户看到按钮不可用，而不是点了才得到一句 busy 提示。
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        gitTaskKey(operation));
    host.workspaceExecutor().execute(() -> {
      if ("push".equals(operation) && !host.workspaceService().hasUpstream(root)) {
        // 新分支没有 upstream：每次都弹发布对话框，要求手动填写远端 URL（及 HTTPS 账号），
        // 不再沿用 master / main 已配置的远端地址或本机凭据，也不自动直推 origin。
        boolean commits = host.workspaceService().hasCommits(root);
        Platform.runLater(() -> {
          support.gitSyncRunning(false);
          host.panel().setBusy(false);
          host.setToolsDisabled(false);
          host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
          publishActions.requestPublishBranch(root, commits);
        });
        return;
      }
      var result = switch (operation) {
        case "fetch" -> host.workspaceService().fetch(root);
        case "pull" -> host.workspaceService().pull(root);
        case "commit" -> host.workspaceService().commit(root, text);
        case "push" -> host.workspaceService().push(root);
        default -> throw new IllegalArgumentException(
            "Unsupported git operation: " + operation);
      };
      Platform.runLater(() -> {
        support.gitSyncRunning(false);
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
          String keyed = WorkbenchGitSupport.gitKeyedFailure(result);
          String summary = keyed.isBlank()
              ? WorkbenchGitSupport.syncFailureText(gitOperationLabel(operation),
                  result.message()) : keyed;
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
   * 头部 More 菜单：Manage remotes…（列出远端并提供 URL 编辑 / 重命名 / 删除 / 新增）。
   */
  void requestManageRemotes() {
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
      List<GitRemote> remotes = host.workspaceService().listRemoteDetails(root);
      Platform.runLater(() -> {
        support.finishGitWrite();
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.CLOUD, "fx-branch-compare-icon"));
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.CLOUD, "fx-branch-compare-icon"));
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
      runAddRemote(root, name, url);
    });
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    dialog.show(host.overlay());
  }

  /**
   * 添加远端，并在保存成功后自动 fetch 该远端一次。
   *
   * <p>fetch 失败不回滚远端配置，也不走失败流程：只记录日志并给 warning 提示；
   * 无论 fetch 结果如何都刷新工作区并回到远端管理对话框。</p>
   */
  private void runAddRemote(Path root, String name, String url) {
    if (support.gitSyncRunning()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    support.gitSyncRunning(true);
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_UPDATING_REMOTE);
    host.workspaceExecutor().execute(() -> {
      GitService.SwitchResult added = host.workspaceService().addRemote(root, name, url);
      GitService.SyncResult fetched = added.ok()
          ? host.workspaceService().fetchRemote(root, name) : null;
      Platform.runLater(() -> {
        support.finishGitWrite();
        if (added.ok()) {
          if (fetched == null || !fetched.ok()) {
            String detail = fetched == null ? "" : WorkbenchGitSupport.gitDetail(fetched.message());
            AppLog.warn(LogChannel.GIT, "remote_add_fetch_failed remote={0} detail={1}",
                name, detail);
            host.notices().show(FNotice.Level.WARNING,
                I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
                I18n.get(I18nKeys.UI_GIT_REMOTE_ADDED_FETCH_FAILED, name, detail));
          } else {
            AppLog.info(LogChannel.GIT, "remote_add_fetch_done remote={0} output={1}",
                name, LogRedactor.redact(fetched.message()));
            host.notices().show(FNotice.Level.SUCCESS,
                I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
                I18n.get(I18nKeys.UI_GIT_REMOTE_ADDED, name));
          }
        } else {
          String summary = WorkbenchGitSupport.gitKeyedFailure(new GitService.SyncResult(false,
              added.message(), added.messageKey()));
          if (summary.isBlank()) {
            summary = I18n.get(I18nKeys.UI_GIT_REMOTE_ADD_FAILED,
                WorkbenchGitSupport.gitDetail(added.message()));
          }
          support.showGitFailure(summary);
        }
        host.refreshWorkspace();
        if (added.ok()) {
          requestManageRemotes();
        }
      });
    });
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.CLOUD, "fx-branch-compare-icon"));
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.CLOUD, "fx-branch-compare-icon"));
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
      if (!name.equals(remote.name()) && existing.stream().anyMatch(
          r -> r.name().equals(name))) {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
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
    if (support.gitSyncRunning()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    support.gitSyncRunning(true);
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        taskKey);
    host.workspaceExecutor().execute(() -> {
      var result = action.get();
      Platform.runLater(() -> {
        support.finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              successText.get());
        } else {
          String summary = WorkbenchGitSupport.gitKeyedFailure(new GitService.SyncResult(false,
              result.message(), result.messageKey()));
          if (summary.isBlank()) {
            summary = I18n.get(failKey, WorkbenchGitSupport.gitDetail(result.message()));
          }
          support.showGitFailure(summary);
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
      List<GitRemote> remotes = host.workspaceService().listRemoteDetails(root);
      String branch = host.workspaceService().readStatus(root).branch();
      Platform.runLater(() -> {
        support.finishGitWrite();
        if (!java.util.Objects.equals(root, host.projectRoot())) {
          return;
        }
        if (remotes == null || remotes.isEmpty()) {
          support.showGitFailure(I18n.get(I18nKeys.UI_GIT_REMOTE_NO_REMOTE));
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
        .icon(WorkbenchGitSupport.icon(
            danger ? LucideIcon.Glyph.ARROW_UP_TO_LINE : LucideIcon.Glyph.CLOUD,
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
    support.gitSyncRunning(true);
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
        support.finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              success);
        } else {
          String keyed = WorkbenchGitSupport.gitKeyedFailure(result);
          String summary = keyed.isBlank()
              ? I18n.get(failKey, WorkbenchGitSupport.gitDetail(result.message())) : keyed;
          if (GitService.isAuthFailure(result.message())) {
            summary = I18n.get(I18nKeys.UI_GIT_AUTH_FAILED) + "\n" + summary;
          }
          support.showGitFailure(summary);
        }
        host.refreshWorkspace();
      });
    });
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
}
