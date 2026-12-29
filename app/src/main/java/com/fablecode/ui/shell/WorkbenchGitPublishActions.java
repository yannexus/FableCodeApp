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
import java.util.List;
import java.util.Map;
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
  void requestPublishBranch(Path root, List<String> remotes,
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
    credentials.username.textProperty().addListener((observable, oldValue, value) ->
        refresh.run());
    credentials.password.textProperty().addListener((observable, oldValue, value) ->
        refresh.run());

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
    support.gitSyncRunning(true);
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
          storeFailure = WorkbenchGitSupport.branchErrorText(stored);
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
        support.gitSyncRunning(false);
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
