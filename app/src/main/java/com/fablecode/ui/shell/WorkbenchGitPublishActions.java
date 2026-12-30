package com.fablecode.ui.shell;

import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.FNotice;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.workspace.WorkspaceSnapshot;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPasswordField;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FxDialog;
import java.nio.file.Path;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Git 发布与凭据：无 upstream 时补齐远端 / 上游绑定，以及可选的 HTTPS 账号凭据存盘。
 */
final class WorkbenchGitPublishActions {

  /** 共享上下文。 */
  private final WorkbenchGitSupport support;

  /** 宿主。 */
  private final WorkbenchGitActions.Host host;

  /**
   * 构造。
   *
   * @param support 共享上下文
   */
  WorkbenchGitPublishActions(WorkbenchGitSupport support) {
    this.support = support;
    this.host = support.host();
  }

  /**
   * 推送时发现当前分支还没有 upstream：弹「发布」对话框，要求每次手动填写远端 URL
   * 与（http / https 远端的）账号凭据，不再沿用 master / main 的远端地址或本机已存凭据。
   *
   * <p>空分支（还没提交）先拦下并说明；填写的 URL 已存在同名远端时直接使用该远端，
   * 否则以唯一命名新增远端，再 {@code push -u} 把当前分支推上去并绑定 upstream。
   * 目标是 http / https 远端时必须填写「用户名 / 密码或令牌」两格（SSH 用密钥，不需要密码）；
   * 填了就在推送前交给 Git 凭据助手存盘（与命令行登录同一套机制）。</p>
   *
   * @param root    仓库根
   * @param commits 当前分支是否已有提交
   */
  void requestPublishBranch(Path root, boolean commits) {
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
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_GIT_PUBLISH_TITLE),
            I18n.get(I18nKeys.UI_GIT_PUBLISH_URL_SUBTITLE, branch))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.ACCENT)
        .icon(WorkbenchGitSupport.icon(LucideIcon.Glyph.ARROW_UP_TO_LINE,
            "fx-branch-compare-icon"));

    FTextField urlField = new FTextField();
    urlField.setMaxWidth(Double.MAX_VALUE);
    urlField.setPromptText(I18n.get(I18nKeys.UI_GIT_PUBLISH_URL_PROMPT));
    Label urlHint = new Label(I18n.get(I18nKeys.UI_GIT_PUBLISH_URL_INVALID));
    urlHint.getStyleClass().add("fx-branch-note");
    urlHint.setWrapText(true);
    urlHint.setVisible(false);
    urlHint.setManaged(false);

    CredentialFields credentials = new CredentialFields();
    VBox content = new VBox(8, urlField, urlHint, credentials.node);

    Supplier<String> targetUrl = () -> {
      String value = urlField.getText();
      return value == null ? "" : value.strip();
    };

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton confirm = FButton.of(I18n.get(I18nKeys.UI_GIT_PUBLISH_PICK_ACTION));

    Runnable refresh = () -> {
      String url = targetUrl.get();
      boolean urlValid = GitService.isValidRemoteUrl(url);
      boolean needsHttp = urlValid && GitService.credentialTarget(url) != null;
      credentials.setShown(needsHttp);
      boolean credentialsOk = !needsHttp || credentials.complete();
      credentials.showIncomplete(needsHttp && !credentials.empty() && !credentials.complete());
      boolean badUrl = !url.isEmpty() && !urlValid;
      urlHint.setVisible(badUrl);
      urlHint.setManaged(badUrl);
      confirm.setDisable(!urlValid || !credentialsOk);
    };
    urlField.textProperty().addListener((observable, oldValue, value) -> refresh.run());
    credentials.username.textProperty().addListener((observable, oldValue, value) ->
        refresh.run());
    credentials.password.textProperty().addListener((observable, oldValue, value) ->
        refresh.run());

    confirm.setOnAction(event -> {
      String url = targetUrl.get();
      if (!GitService.isValidRemoteUrl(url)) {
        return;
      }
      boolean needsHttp = GitService.credentialTarget(url) != null;
      if (needsHttp && !credentials.complete()) {
        return;
      }
      String user = needsHttp ? credentials.usernameValue() : "";
      String pass = needsHttp ? credentials.passwordValue() : "";
      dialog.hide();
      performPublishBranch(root, url, branch, user, pass);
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
    Platform.runLater(urlField::requestFocus);
  }

  /** 发布对话框里的可选凭据区（只对 http / https 远端显示）：用户名 + 密码 / 令牌。 */
  private static final class CredentialFields {

    /** 用户名输入。 */
    final FTextField username = new FTextField();

    /** 密码 / 令牌输入（圆点遮蔽）。 */
    final FPasswordField password = new FPasswordField();

    /** 只填了一边或有非法字符的提示。 */
    private final Label hint = new Label(
        I18n.get(I18nKeys.UI_GIT_PUBLISH_CREDENTIAL_INCOMPLETE));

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
      note.setGraphic(WorkbenchGitSupport.icon(LucideIcon.Glyph.LOCK,
          "fx-branch-compare-icon"));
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

    /** 两格都空。 */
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

    /** 两格都已填写且合法；http(s) 远端每次推送都必须重新填写。 */
    boolean complete() {
      return !empty() && !incomplete();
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
   * 再按手动输入的 URL 找到或新增命名远端，最后以 {@code push -u} 推送当前分支并绑定 upstream。
   *
   * @param root     仓库根
   * @param url      手动输入的远端地址
   * @param branch   当前分支
   * @param username 用户名（http / https 必填）
   * @param password 密码或私人令牌（http / https 必填）
   */
  private void performPublishBranch(Path root, String url, String branch,
                                    String username, String password) {
    boolean hasCredential = username != null && !username.isEmpty();
    support.gitSyncRunning(true);
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        I18nKeys.UI_STATUS_TASK_PUSHING);
    host.workspaceExecutor().execute(() -> {
      String pushUrl = url;
      String storeFailure = "";
      GitService.SyncResult result = null;
      String publishedTo = pushUrl;
      if (hasCredential) {
        GitService.SwitchResult stored = host.workspaceService().storeCredential(
            root, pushUrl, username, password);
        if (!stored.ok()) {
          storeFailure = WorkbenchGitSupport.branchErrorText(stored);
        }
      }
      if (storeFailure.isEmpty()) {
        String remote = host.workspaceService().ensureRemoteForUrl(root, pushUrl);
        if (remote.isBlank()) {
          result = new GitService.SyncResult(false, "Could not add remote: " + pushUrl);
        } else {
          publishedTo = remote;
          result = host.workspaceService().pushWithUpstream(root, remote, branch);
        }
        if (!result.ok() && hasCredential && GitService.isAuthFailure(result.message())) {
          // 刚存进去的账密被拒：让助手删掉，别让错误密码留在凭据管理器里拦住下一次。
          host.workspaceService().rejectCredential(root, pushUrl, username, password);
        }
      }
      String failureBeforePush = storeFailure;
      GitService.SyncResult outcome = result;
      String targetLabel = publishedTo;
      Platform.runLater(() -> {
        support.gitSyncRunning(false);
        host.panel().setBusy(false);
        host.setToolsDisabled(false);
        if (!failureBeforePush.isEmpty()) {
          host.panel().showSyncError(failureBeforePush);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              failureBeforePush);
        } else if (outcome.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(I18nKeys.UI_GIT_PUBLISH_OK, branch, targetLabel));
        } else {
          String summary = WorkbenchGitSupport.syncFailureText(
              I18n.get(I18nKeys.UI_GIT_PUSH), outcome.message());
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
