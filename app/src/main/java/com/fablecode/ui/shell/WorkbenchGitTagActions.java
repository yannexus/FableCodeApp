package com.fablecode.ui.shell;

import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FCheckBox;
import com.fableui.ui.components.FField;
import com.fableui.ui.components.FSelect;
import com.fableui.ui.components.FTextArea;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Git Tag 操作：创建本地 tag、删除本地 tag、推送 tag 与删除远端 tag。
 */
final class WorkbenchGitTagActions {

  /** 共享上下文。 */
  private final WorkbenchGitSupport support;

  /** 宿主。 */
  private final WorkbenchGitActions.Host host;

  /**
   * 构造。
   *
   * @param support 共享上下文
   */
  WorkbenchGitTagActions(WorkbenchGitSupport support) {
    this.support = support;
    this.host = support.host();
  }

  /**
   * 请求在指定提交 / 分支上创建 tag：弹窗实时校验名称（合法 + 不重名），可选附注信息。
   *
   * @param target      目标 revision（提交 hash 或分支名）
   * @param targetLabel 对话框里展示的目标短标签
   */
  void requestCreateTag(String target, String targetLabel) {
    Path root = host.projectRoot();
    if (support.gitSyncRunning()) {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.TAG, "fx-branch-compare-icon"));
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
    if (support.gitSyncRunning()) {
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
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.TRASH, "fx-branch-danger-icon"));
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
      List<String> remotes = host.workspaceService().listRemotes(root);
      Platform.runLater(() -> {
        support.gitSyncRunning(false);
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (!java.util.Objects.equals(root, host.projectRoot())) {
          return;
        }
        if (remotes == null || remotes.isEmpty()) {
          support.showGitFailure(I18n.get(I18nKeys.UI_GIT_TAG_NO_REMOTE));
          return;
        }
        showTagRemoteDialog(root, name, remotes, push);
      });
    });
  }

  /** 推送 / 删除远端 tag 的确认框：只有一个远端时固定，多个时用下拉选择。 */
  private void showTagRemoteDialog(Path root, String name, List<String> remotes,
                                   boolean push) {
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
        .icon(WorkbenchGitSupport.icon(
            push ? LucideIcon.Glyph.ARROW_UP : LucideIcon.Glyph.TRASH,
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
          support.showGitFailure(WorkbenchGitSupport.gitWriteFailure(result, failKey));
        }
        host.refreshWorkspace();
      });
    });
  }
}
