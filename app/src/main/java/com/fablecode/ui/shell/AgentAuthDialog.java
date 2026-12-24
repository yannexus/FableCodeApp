package com.fablecode.ui.shell;

import com.fablecode.acp.AcpAuthMethod;
import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogRedactor;
import com.fablecode.terminal.ui.TerminalSessionView;
import com.fablecode.terminal.vt.VtTerminal;
import com.fableui.ui.components.FButton;
import com.fableui.ui.dialog.FxDialog;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * ACP 登录入口：按 Agent 声明的认证方式弹出选择窗口。
 *
 * <p>非终端型方式调用 {@code authenticate(methodId)} 并在窗口内等待结果；终端型方式
 * 关闭本窗口后打开内嵌 PTY 登录终端，退出码 0 时由控制器触发重连与自动续跑
 * （{@code DESIGN.md} §6.6）。</p>
 */
final class AgentAuthDialog {

  private AgentAuthDialog() {
  }

  /**
   * 打开认证方式窗口。
   *
   * @param controller 会话控制器
   * @param host       工作台覆盖层（取 owner 窗口）
   */
  static void open(SessionController controller, StackPane host) {
    if (controller == null) {
      return;
    }
    List<AcpAuthMethod> methods = controller.authMethods();
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_AUTH_TITLE),
            I18n.get(I18nKeys.UI_AUTH_SUBTITLE))
        .size(FxDialog.Size.WIDE)
        .onClosed(controller::clearAuthListener);

    VBox content = new VBox(10);
    content.setFillWidth(true);

    Label status = new Label(I18n.get(I18nKeys.UI_AUTH_WORKING));
    status.getStyleClass().add("f-field-message");
    status.setVisible(false);
    status.setManaged(false);

    Label error = new Label();
    error.getStyleClass().addAll("f-field-message", "f-field-message-error");
    error.setWrapText(true);
    error.setVisible(false);
    error.setManaged(false);

    List<FButton> buttons = new ArrayList<>();
    if (methods.isEmpty()) {
      Label empty = new Label(I18n.get(I18nKeys.UI_AUTH_NO_METHODS));
      empty.setWrapText(true);
      empty.getStyleClass().add("f-field-row-description");
      content.getChildren().add(empty);
    } else {
      for (AcpAuthMethod method : methods) {
        Label nameLabel = new Label(method.name().isBlank() ? method.id() : method.name());
        nameLabel.getStyleClass().add("f-field-label");
        nameLabel.setStyle("-fx-font-weight: bold;");
        VBox text = new VBox(2, nameLabel);
        if (!method.description().isBlank()) {
          Label desc = new Label(method.description());
          desc.setWrapText(true);
          desc.getStyleClass().add("f-field-row-description");
          text.getChildren().add(desc);
        }
        HBox.setHgrow(text, Priority.ALWAYS);

        FButton button = FButton.of(I18n.get(I18nKeys.UI_ERROR_SIGN_IN),
            FButton.Variant.PRIMARY).buttonHeight(28);
        button.setOnAction(event -> {
          if (method.terminal()) {
            dialog.hide();
            openTerminal(controller, method, host);
          } else {
            startAuthenticate(controller, dialog, method, buttons, status, error);
          }
        });
        buttons.add(button);

        HBox row = new HBox(12, text, button);
        row.setAlignment(Pos.CENTER_LEFT);
        content.getChildren().add(row);
      }
    }
    content.getChildren().addAll(status, error);
    dialog.setContent(content);
    dialog.show(host);
  }

  /**
   * 非终端型认证：禁用所有按钮并等待服务回调。
   */
  private static void startAuthenticate(SessionController controller, FxDialog dialog,
      AcpAuthMethod method, List<FButton> buttons, Label status, Label error) {
    for (FButton button : buttons) {
      button.setDisable(true);
    }
    error.setVisible(false);
    error.setManaged(false);
    status.setVisible(true);
    status.setManaged(true);
    controller.authenticate(method.id(), new SessionController.AuthListener() {
      @Override
      public void onAuthenticated(boolean resuming) {
        dialog.hide();
      }

      @Override
      public void onFailed(String detail) {
        for (FButton button : buttons) {
          button.setDisable(false);
        }
        status.setVisible(false);
        status.setManaged(false);
        String safe = detail == null ? "" : LogRedactor.redact(detail).trim();
        error.setText(safe.isBlank()
            ? I18n.get(I18nKeys.UI_AUTH_FAILED)
            : I18n.get(I18nKeys.UI_AUTH_FAILED) + " " + safe);
        error.setVisible(true);
        error.setManaged(true);
      }
    });
  }

  /**
   * 终端型认证：内嵌 PTY 运行 Agent 原启动命令 + 方式参数，退出码 0 后触发重连续跑。
   */
  private static void openTerminal(SessionController controller, AcpAuthMethod method,
      StackPane host) {
    AcpSessionService.TerminalAuthSpec spec = controller.terminalAuthSpec(method);
    if (spec == null || spec.command().isEmpty()) {
      AppLog.warn(LogChannel.ACP,
          "session_auth_terminal_spec_missing method={0} reason={1}",
          method.id(), spec == null ? "no_spec" : "empty_command");
      openTerminalError(host);
      return;
    }
    // 登录 TUI（如豆包二维码）通常需要 40+ 行才能完整显示；窗口可拖拽调整，
    // 默认高度保持紧凑（首显高度上限 620，约 628px 窗口），需要看完整二维码时拖高或滚动即可。
    TerminalSessionView view = new TerminalSessionView(
        spec.command(), spec.workingDirectory(), spec.environment(), new VtTerminal(110, 50));
    var canvas = view.canvas();
    // 终端网格不能随窗口缩小被压扁：登录二维码是一次性输出，缩小重排会把行裁掉且无法恢复。
    // 画布最小尺寸仍保留完整网格高度 780，窗口默认比它矮时由 FxDialog 外层滚动容器承接，拖高后恢复显示。
    canvas.setMinSize(580, 780);
    canvas.setPrefSize(604, 780);
    VBox.setVgrow(canvas, Priority.ALWAYS);

    Label hint = new Label(I18n.get(I18nKeys.UI_AUTH_TERMINAL_HINT));
    hint.setWrapText(true);
    hint.getStyleClass().add("f-field-row-description");

    Label failure = new Label();
    failure.getStyleClass().addAll("f-field-message", "f-field-message-error");
    failure.setWrapText(true);
    failure.setVisible(false);
    failure.setManaged(false);

    VBox box = new VBox(8, hint, canvas, failure);
    box.setPrefSize(620, 820);
    box.setFillWidth(true);

    FxDialog terminal = FxDialog.of(
            I18n.get(I18nKeys.UI_AUTH_TERMINAL_TITLE, method.name().isBlank()
                ? method.id() : method.name()), null)
        .size(FxDialog.Size.WIDE)
        .resizable(true)
        .minSize(480, 420)
        .initialHeight(620)
        .contentFill(true)
        .onClosed(view::close);
    terminal.setContent(box);

    view.setOnError(failureCause -> {
      AppLog.warn(LogChannel.ACP, "session_auth_terminal_error method={0} error={1}:{2}",
          method.id(), failureCause.getClass().getSimpleName(), failureCause.getMessage());
      Platform.runLater(() -> showFailure(failure,
          I18n.get(I18nKeys.UI_AUTH_TERMINAL_START_FAILED)));
    });
    view.setOnExit(() -> {
      int code = view.exitCode();
      AppLog.info(LogChannel.ACP, "session_auth_terminal_exit method={0} code={1}",
          method.id(), code);
      if (code == 0) {
        terminal.hide();
        try {
          controller.terminalAuthenticated();
        } catch (RuntimeException error) {
          AppLog.warn(LogChannel.ACP, "session_auth_resume_failed method={0} error={1}:{2}",
              method.id(), error.getClass().getSimpleName(), error.getMessage());
          showFailure(failure, I18n.get(I18nKeys.UI_AUTH_TERMINAL_START_FAILED));
        }
      } else {
        showFailure(failure, I18n.get(I18nKeys.UI_AUTH_TERMINAL_EXIT, code));
      }
    });
    terminal.show(host);
    // 先按窗口实际尺寸完成终端排版，把真实行列数交给 PTY，登录 TUI 首帧就按正确高度渲染。
    terminal.sceneRoot().applyCss();
    terminal.sceneRoot().layout();
    Platform.runLater(() -> {
      if (!view.start()) {
        AppLog.warn(LogChannel.ACP, "session_auth_terminal_start_failed method={0}",
            method.id());
        showFailure(failure, I18n.get(I18nKeys.UI_AUTH_TERMINAL_START_FAILED));
      } else {
        view.focus();
      }
    });
  }

  /** 无法为终端型认证构造启动参数时的提示窗口。 */
  private static void openTerminalError(StackPane host) {
    Label error = new Label(I18n.get(I18nKeys.UI_AUTH_TERMINAL_START_FAILED));
    error.setWrapText(true);
    error.getStyleClass().addAll("f-field-message", "f-field-message-error");
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_AUTH_TITLE), null)
        .tone(FxDialog.Tone.WARN)
        .size(FxDialog.Size.MEDIUM);
    dialog.setContent(error);
    dialog.show(host);
  }

  private static void showFailure(Label failure, String message) {
    failure.setText(message);
    failure.setVisible(true);
    failure.setManaged(true);
  }
}