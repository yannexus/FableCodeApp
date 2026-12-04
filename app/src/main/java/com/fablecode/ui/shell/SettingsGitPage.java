package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fableui.ui.components.FSwitch;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import java.util.function.Predicate;
import javafx.geometry.Insets;
import javafx.scene.layout.VBox;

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

  /** 刷新间隔（秒）。 */
  private final FTextField interval;

  /** Agent 任务中允许切换分支开关。 */
  private final FSwitch allowSwitch;

  /** 页脚。 */
  private final SettingsFooter footer;

  /** 当前值（最近一次载入或保存）。 */
  private AppSettings.Git value = AppSettings.Git.defaults();

  /** 保存回调；返回 false 表示落盘失败。 */
  private Predicate<AppSettings.Git> saver;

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
            I18n.get(I18nKeys.UI_SETTINGS_GIT_INTERVAL_DESC), intervalRow, false, true));
    getChildren().add(refresh);

    VBox switching = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_GIT_SECTION_SWITCH));
    allowSwitch = new FSwitch();
    switching.getChildren().add(SettingsChrome.setRow(
        I18n.get(I18nKeys.UI_SETTINGS_GIT_ALLOW_SWITCH),
        I18n.get(I18nKeys.UI_SETTINGS_GIT_ALLOW_SWITCH_DESC), allowSwitch, true, true));
    getChildren().add(switching);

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

  /** 控件变化 → 脏标记（回填期间抑制）。 */
  private void wireDirty() {
    enabled.selectedProperty().addListener((obs, oldValue, next) -> markDirty());
    interval.textProperty().addListener((obs, oldValue, next) -> markDirty());
    allowSwitch.selectedProperty().addListener((obs, oldValue, next) -> markDirty());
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
      interval.setText(Integer.toString(value.statusRefreshIntervalSec()));
      allowSwitch.setSelected(value.allowSwitchDuringAgentTask());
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
        allowSwitch.isSelected());
    if (saver != null && !saver.test(next)) {
      footer.showError(I18n.get(I18nKeys.UI_SETTINGS_GIT_SAVE_FAILED));
      return;
    }
    value = next;
    resetControls();
  }
}
