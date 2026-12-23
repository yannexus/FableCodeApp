package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FSwitch;
import com.fableui.ui.components.FTextField;
import com.fablecode.git.GitIdentity;
import com.fableui.ui.layout.FFlex;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
import java.util.function.Predicate;
import javafx.geometry.Insets;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * 设置页 Git 分区：自动刷新开关 / 间隔 / Agent 任务中是否允许切换分支。
 *
 * <p>
 * 分区页自己持有草稿与保存状态：控件变化只标记未保存，Save 才调用注入的写盘回调；
 * Cancel 回到最近一次载入 / 保存的值。
 * </p>
 */
final class SettingsGitPage extends VBox {

  /** 自动刷新开关。 */
  private final FSwitch enabled;

  /** 启动时自动 fetch 开关。 */
  private final FSwitch autoFetch;

  /** 刷新间隔（秒）。 */
  private final FTextField interval;

  /** Git 可执行文件自定义路径；留空用 PATH 里的 git。 */
  private final FTextField runner;

  /** Agent 任务中允许切换分支开关。 */
  private final FSwitch allowSwitch;

  /** 页脚。 */
  private final SettingsFooter footer;

  /** 当前值（最近一次载入或保存）。 */
  private AppSettings.Git value = AppSettings.Git.defaults();

  /** 保存回调；返回 false 表示落盘失败。 */
  private Predicate<AppSettings.Git> saver;

  /** 提交身份草稿保存回调；返回空串表示成功，非空为错误文案。 */
  private Function<IdentityDraft, String> identitySaver;

  /** 提交身份输入：Global / Local 两级。 */
  private final FTextField globalName = new FTextField();
  private final FTextField globalEmail = new FTextField();
  private final FTextField localName = new FTextField();
  private final FTextField localEmail = new FTextField();

  /** 当前生效身份展示。 */
  private final javafx.scene.control.Label effective = new javafx.scene.control.Label();

  /** 当前工作区是否有 Git 仓库（决定 Local 是否可编辑）。 */
  private boolean localAvailable;

  /** 身份快照（最近一次载入 / 保存）。 */
  private GitIdentity identity = GitIdentity.empty();

  /** 提交身份草稿。 */
  record IdentityDraft(String globalName, String globalEmail, String localName,
                       String localEmail) {
  }

  /** 回填控件时抑制脏标记。 */
  private boolean silent;

  /** 构造。 */
  SettingsGitPage() {
    getStyleClass().add("fx-settings-inner");
    setPrefWidth(840);
    setMaxWidth(840);

    getChildren().add(SettingsChrome.heading(I18n.get(I18nKeys.UI_SETTINGS_GIT_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_GIT_DESC)));

    VBox refresh = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_GIT_SECTION_REFRESH));
    enabled = new FSwitch();
    autoFetch = new FSwitch();
    autoFetch.setId("gitAutoFetchSwitch");
    interval = new FTextField(Integer.toString(AppSettings.Git.DEFAULT_REFRESH_SECONDS)).mono();
    interval.setMaxWidth(64);
    FFlex intervalRow = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    intervalRow.add(interval, SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_GIT_SECONDS)));
    // 自动刷新关闭时间隔没有意义，直接禁用，避免误以为仍在定时扫描。
    interval.disableProperty().bind(enabled.selectedProperty().not());
    refresh.getChildren().addAll(
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_ENABLED),
            I18n.get(I18nKeys.UI_SETTINGS_GIT_ENABLED_DESC), enabled, true, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_INTERVAL),
            I18n.get(I18nKeys.UI_SETTINGS_GIT_INTERVAL_DESC), intervalRow, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_AUTO_FETCH),
            I18n.get(I18nKeys.UI_SETTINGS_GIT_AUTO_FETCH_DESC), autoFetch, false, true));
    getChildren().add(refresh);

    VBox executable = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_GIT_SECTION_RUNNER));
    runner = new FTextField("").mono();
    runner.setPrefWidth(300);
    runner.setPromptText(I18n.get(I18nKeys.UI_SETTINGS_GIT_RUNNER_DEFAULT));
    FButton browse = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_GIT_RUNNER_BROWSE));
    browse.setOnAction(event -> chooseRunner());
    FButton clear = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_GIT_RUNNER_CLEAR));
    clear.setOnAction(event -> runner.setText(""));
    FFlex runnerRow = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    runnerRow.add(runner, browse, clear);
    executable.getChildren().add(SettingsChrome.setRow(
        I18n.get(I18nKeys.UI_SETTINGS_GIT_RUNNER),
        I18n.get(I18nKeys.UI_SETTINGS_GIT_RUNNER_DESC), runnerRow, true, true));
    getChildren().add(executable);

    VBox switching = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_GIT_SECTION_SWITCH));
    allowSwitch = new FSwitch();
    switching.getChildren().add(SettingsChrome.setRow(
        I18n.get(I18nKeys.UI_SETTINGS_GIT_ALLOW_SWITCH),
        I18n.get(I18nKeys.UI_SETTINGS_GIT_ALLOW_SWITCH_DESC), allowSwitch, true, true));
    getChildren().add(switching);

    VBox identitySection = SettingsChrome.section(
        I18n.get(I18nKeys.UI_SETTINGS_GIT_SECTION_IDENTITY));
    effective.getStyleClass().add("fx-set-row-desc");
    effective.setWrapText(true);
    for (FTextField field : new FTextField[] {globalName, globalEmail, localName, localEmail}) {
      field.setPrefWidth(260);
      field.setMaxWidth(260);
    }
    identitySection.getChildren().addAll(
        effective,
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_IDENTITY_GLOBAL_NAME), "",
            globalName, true, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_IDENTITY_GLOBAL_EMAIL), "",
            globalEmail, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_IDENTITY_LOCAL_NAME), "",
            localName, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_IDENTITY_LOCAL_EMAIL),
            I18n.get(I18nKeys.UI_SETTINGS_GIT_IDENTITY_LOCAL_UNAVAILABLE),
            localEmail, false, true));
    getChildren().add(identitySection);

    wireDirty();
    footer = new SettingsFooter(I18nKeys.UI_SETTINGS_GIT_FOOT_NOTE,
        this::resetControls, this::save);
    VBox.setMargin(footer, new Insets(16, 0, 0, 0));
    getChildren().add(footer);
    resetControls();
  }

  /**
   * 回填 Git 偏好。
   *
   * @param next 偏好
   */
  void setValue(AppSettings.Git next) {
    value = next == null ? AppSettings.Git.defaults() : next;
    resetControls();
  }

  /**
   * 设置保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  void setSaver(Predicate<AppSettings.Git> handler) {
    saver = handler;
  }

  /**
   * 回填提交身份快照（Global / Local / 生效值）。
   *
   * @param snapshot 身份快照
   * @param hasRepo  当前工作区是否为 Git 仓库（Local 可编辑）
   */
  void setIdentity(GitIdentity snapshot, boolean hasRepo) {
    identity = snapshot == null ? GitIdentity.empty() : snapshot;
    localAvailable = hasRepo;
    resetIdentityControls();
  }

  /**
   * 设置提交身份保存回调；返回空串表示成功。
   *
   * @param handler 回调
   */
  void setIdentitySaver(Function<IdentityDraft, String> handler) {
    identitySaver = handler;
  }

  /** 仅回填身份区，不动 Git 偏好草稿。 */
  private void resetIdentityControls() {
    silent = true;
    try {
      globalName.setText(identity.globalName());
      globalEmail.setText(identity.globalEmail());
      localName.setText(identity.localName());
      localEmail.setText(identity.localEmail());
      localName.setDisable(!localAvailable);
      localEmail.setDisable(!localAvailable);
      effective.setText(I18n.get(I18nKeys.UI_SETTINGS_GIT_IDENTITY_EFFECTIVE,
          effectiveText(identity.effectiveName(), identity.effectiveEmail())));
    } finally {
      silent = false;
    }
  }

  /** 生效身份的展示文案。 */
  private static String effectiveText(String name, String email) {
    if ((name == null || name.isBlank()) && (email == null || email.isBlank())) {
      return I18n.get(I18nKeys.UI_SETTINGS_GIT_IDENTITY_NOT_CONFIGURED);
    }
    String plainName = name == null ? "" : name.strip();
    String plainEmail = email == null ? "" : email.strip();
    return plainEmail.isBlank() ? plainName : plainName + " <" + plainEmail + ">";
  }

  /** 控件变化 → 脏标记（回填期间抑制）。 */
  private void wireDirty() {
    enabled.selectedProperty().addListener((obs, oldValue, next) -> markDirty());
    autoFetch.selectedProperty().addListener((obs, oldValue, next) -> markDirty());
    interval.textProperty().addListener((obs, oldValue, next) -> markDirty());
    runner.textProperty().addListener((obs, oldValue, next) -> markDirty());
    allowSwitch.selectedProperty().addListener((obs, oldValue, next) -> markDirty());
    globalName.textProperty().addListener((obs, oldValue, next) -> markDirty());
    globalEmail.textProperty().addListener((obs, oldValue, next) -> markDirty());
    localName.textProperty().addListener((obs, oldValue, next) -> markDirty());
    localEmail.textProperty().addListener((obs, oldValue, next) -> markDirty());
  }

  /** 显示未保存状态并放开 Save。 */
  private void markDirty() {
    if (silent) {
      return;
    }
    footer.clearError();
    footer.showUnsaved(true);
    footer.setSaveEnabled(true);
  }

  /** 清掉未保存状态。 */
  private void hideDirty() {
    footer.showUnsaved(false);
    footer.setSaveEnabled(false);
  }

  /** 把 {@link #value} 回填到控件（已是保存后的规范化值）。 */
  private void resetControls() {
    silent = true;
    try {
      enabled.setSelected(value.enabled());
      autoFetch.setSelected(Boolean.TRUE.equals(value.autoFetchOnStartup()));
      interval.setText(Integer.toString(value.statusRefreshIntervalSec()));
      runner.setText(value.runner());
      allowSwitch.setSelected(value.allowSwitchDuringAgentTask());
      globalName.setText(identity.globalName());
      globalEmail.setText(identity.globalEmail());
      localName.setText(identity.localName());
      localEmail.setText(identity.localEmail());
      localName.setDisable(!localAvailable);
      localEmail.setDisable(!localAvailable);
      effective.setText(I18n.get(I18nKeys.UI_SETTINGS_GIT_IDENTITY_EFFECTIVE,
          effectiveText(identity.effectiveName(), identity.effectiveEmail())));
    } finally {
      silent = false;
    }
    footer.clearError();
    hideDirty();
  }

  /** 收集控件值并保存；间隔越界由模型层夹到 2–300 秒，保存后回填夹取结果。 */
  private void save() {
    AppSettings.Git next = new AppSettings.Git(enabled.isSelected(),
        SettingsChrome.parseInt(interval, value.statusRefreshIntervalSec()),
        allowSwitch.isSelected(), runner.getText() == null ? "" : runner.getText().trim(),
        autoFetch.isSelected());
    if (saver != null && !saver.test(next)) {
      footer.showError(I18n.get(I18nKeys.UI_SETTINGS_GIT_SAVE_FAILED));
      return;
    }
    IdentityDraft draft = new IdentityDraft(trimmed(globalName), trimmed(globalEmail),
        trimmed(localName), trimmed(localEmail));
    if (identitySaver != null) {
      String error = identitySaver.apply(draft);
      if (error != null && !error.isBlank()) {
        footer.showError(error);
        return;
      }
      String effectiveName = draft.localName().isBlank() && localAvailable
          ? draft.globalName() : draft.localName();
      String effectiveEmail = draft.localEmail().isBlank() && localAvailable
          ? draft.globalEmail() : draft.localEmail();
      if (!localAvailable) {
        effectiveName = draft.globalName();
        effectiveEmail = draft.globalEmail();
      }
      identity = new GitIdentity(draft.globalName(), draft.globalEmail(),
          localAvailable ? draft.localName() : identity.localName(),
          localAvailable ? draft.localEmail() : identity.localEmail(),
          effectiveName, effectiveEmail);
    }
    value = next;
    resetControls();
  }

  private static String trimmed(FTextField field) {
    return field.getText() == null ? "" : field.getText().strip();
  }

  /** 打开系统文件选择框挑选 Git 可执行文件。 */
  private void chooseRunner() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(I18n.get(I18nKeys.UI_SETTINGS_GIT_RUNNER_CHOOSE));
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
        I18n.get(I18nKeys.UI_SETTINGS_GIT_RUNNER_FILTER), "*.exe", "*.cmd", "*.bat", "*.com"));
    String current = runner.getText() == null ? "" : runner.getText().trim();
    if (!current.isBlank()) {
      try {
        Path parent = Path.of(current).getParent();
        if (parent != null && Files.isDirectory(parent)) {
          chooser.setInitialDirectory(parent.toFile());
        }
      } catch (RuntimeException error) {
        // 路径不可用时用系统默认目录，不影响选择。
      }
    }
    File chosen = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
    if (chosen != null) {
      runner.setText(chosen.getAbsolutePath());
    }
  }
}
