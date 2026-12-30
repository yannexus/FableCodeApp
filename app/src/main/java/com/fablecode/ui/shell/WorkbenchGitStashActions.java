package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FCheckBox;
import com.fableui.ui.components.FField;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import java.nio.file.Files;
import java.nio.file.Path;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Git Stash 操作：保存、应用、弹出与丢弃。
 */
final class WorkbenchGitStashActions {

  /** 共享上下文。 */
  private final WorkbenchGitSupport support;

  /** 宿主。 */
  private final WorkbenchGitActions.Host host;

  /**
   * 构造。
   *
   * @param support 共享上下文
   */
  WorkbenchGitStashActions(WorkbenchGitSupport support) {
    this.support = support;
    this.host = support.host();
  }

  /**
   * 提交区菜单「Stash changes…」：弹窗输入可选说明并选择是否包含未跟踪文件。
   */
  void requestStash() {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.ARCHIVE, "fx-branch-compare-icon"));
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
    if (support.gitSyncRunning()) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    support.gitSyncRunning(true);
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_STASHING);
    host.workspaceExecutor().execute(() -> {
      var result = host.workspaceService().stashPush(root, message, includeUntracked);
      Platform.runLater(() -> {
        support.finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_STASH_SAVED));
        } else {
          support.showGitFailure(WorkbenchGitSupport.gitWriteFailure(result,
              I18nKeys.UI_GIT_STASH_FAILED));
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
    if (support.gitSyncRunning()) {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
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
    if (support.gitSyncRunning()) {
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
    support.gitSyncRunning(true);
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
        support.finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(doneKey, ref));
        } else {
          support.showGitFailure(WorkbenchGitSupport.gitWriteFailure(result, failKey));
        }
        host.refreshWorkspace();
      });
    });
  }
}
