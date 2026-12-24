package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FBadge;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FSegmentedControl;
import com.fableui.ui.components.FSwitch;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import java.util.function.Predicate;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.VBox;

/**
 * 设置页 Logging 分区：当前级别、重启后生效的协议 / 内容记录与轮转参数。
 *
 * <p>
 * 分区页自己持有草稿与保存状态：控件变化只标记未保存，Save 才调用注入的写盘回调；
 * Cancel 回到最近一次载入 / 保存的值。
 * </p>
 */
final class SettingsLoggingPage extends VBox {

  /** 日志级别分段顺序（与界面文案一致）。 */
  private static final String[] LOG_LEVELS = {"ERROR", "WARN", "INFO", "DEBUG"};

  /** ACP 通道级别分段顺序。 */
  private static final String[] ACP_LEVELS = {"OFF", "INFO", "DEBUG"};

  /** 日志级别。 */
  private final FSegmentedControl level;

  /** ACP 通道级别。 */
  private final FSegmentedControl acpLevel;

  /** UI 缓冲行数。 */
  private final FTextField buffer;

  /** 记录协议报文。 */
  private final FSwitch payload;

  /** 记录用户内容。 */
  private final FSwitch content;

  /** 输出 JSON Lines。 */
  private final FSwitch jsonLines;

  /** 保留天数。 */
  private final FTextField days;

  /** 单文件大小。 */
  private final FTextField size;

  /** 单通道滚动文件数。 */
  private final FTextField maxRoll;

  /** 日志目录总容量上限。 */
  private final FTextField totalSize;

  /** 单条协议报文截断上限。 */
  private final FTextField payloadLimit;

  /** 异步队列容量。 */
  private final FTextField queueCapacity;

  /** stderr 总量上限。 */
  private final FTextField stderrCap;

  /** 页脚。 */
  private final SettingsFooter footer;

  /** 当前值（最近一次载入或保存）。 */
  private AppSettings.Logging value = AppSettings.Logging.defaults();

  /** 保存回调；返回 false 表示落盘失败。 */
  private Predicate<AppSettings.Logging> saver;

  /** 回填控件时抑制脏标记。 */
  private boolean silent;

  /**
   * 构造。
   *
   * @param logPath 日志目录展示路径
   */
  SettingsLoggingPage(String logPath) {
    getStyleClass().add("fx-settings-inner");
    setPrefWidth(840);
    setMaxWidth(840);

    getChildren().add(SettingsChrome.heading(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_LOGGING_DESC)));

    VBox now = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_NOW));
    level = new FSegmentedControl(
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_ERROR),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_WARN),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_INFO),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_DEBUG));
    acpLevel = new FSegmentedControl(I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_OFF),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_INFO),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_DEBUG));
    buffer = new FTextField("2000").mono();
    now.getChildren().addAll(
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL_DESC), level, true, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL_DESC), acpLevel, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_BUFFER),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_BUFFER_DESC), buffer, false, true));
    getChildren().add(now);

    VBox next = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_RESTART));
    payload = new FSwitch();
    content = new FSwitch();
    jsonLines = new FSwitch();
    days = new FTextField("14").mono();
    days.setMaxWidth(64);
    size = new FTextField("20").mono();
    size.setMaxWidth(64);
    maxRoll = new FTextField("5").mono();
    maxRoll.setMaxWidth(56);
    totalSize = new FTextField("50").mono();
    totalSize.setMaxWidth(72);
    payloadLimit = new FTextField("16").mono();
    payloadLimit.setMaxWidth(64);
    queueCapacity = new FTextField("8192").mono();
    queueCapacity.setMaxWidth(88);
    stderrCap = new FTextField("20").mono();
    stderrCap.setMaxWidth(72);

    FFlex rotation = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    rotation.add(SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_KEEP)), days,
        SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_DAYS)), size,
        SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_MB)));
    FFlex limits = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    limits.add(maxRoll, SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_FILES)),
        totalSize, SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_MB)));
    FFlex payloadRow = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    payloadRow.add(payloadLimit, SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_KB)));
    FFlex buffers = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    buffers.add(queueCapacity, SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_RECORDS)),
        SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_STDERR)), stderrCap,
        SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_MB)));

    next.getChildren().addAll(
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL_DESC), payload, true, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT_DESC), content, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_JSONLINES),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_JSONLINES_DESC), jsonLines, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ROTATION),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ROTATION_DESC), rotation, false, true),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LIMITS),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LIMITS_DESC), limits, false, true),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PAYLOAD_LIMIT),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PAYLOAD_LIMIT_DESC), payloadRow, false, true),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_QUEUE),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_QUEUE_DESC), buffers, false, true));
    getChildren().add(next);
    wireDirty();

    FBadge muted = FBadge.of(I18n.get(I18nKeys.UI_SETTINGS_CONFIG_USER), FBadge.Variant.USER);
    FButton copyLog = SettingsChrome.mini(I18n.get(I18nKeys.UI_COMMON_COPY_PATH));
    copyLog.setOnAction(event -> FileActions.copy(logPath));
    FButton openLog = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OPEN));
    openLog.setOnAction(event -> FileActions.reveal(logPath));
    openLog.setDisable(!FileActions.canReveal());
    Node logConfig = SettingsChrome.configRow(LucideIcon.Glyph.FOLDER, logPath, muted,
        copyLog, openLog);
    VBox.setMargin(logConfig, new Insets(16, 0, 0, 0));
    getChildren().add(logConfig);

    footer = new SettingsFooter(this::resetControls, this::save);
    VBox.setMargin(footer, new Insets(16, 0, 0, 0));
    getChildren().add(footer);
    resetControls();
  }

  /**
   * 回填日志偏好。
   *
   * @param next 偏好
   */
  void setValue(AppSettings.Logging next) {
    value = next == null ? AppSettings.Logging.defaults() : next;
    resetControls();
  }

  /**
   * 设置保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  void setSaver(Predicate<AppSettings.Logging> handler) {
    saver = handler;
  }

  /** 控件变化 → 脏标记（回填期间抑制）。 */
  private void wireDirty() {
    level.selectedIndexProperty().addListener((obs, oldValue, next) -> markDirty());
    acpLevel.selectedIndexProperty().addListener((obs, oldValue, next) -> markDirty());
    payload.selectedProperty().addListener((obs, oldValue, next) -> markDirty());
    content.selectedProperty().addListener((obs, oldValue, next) -> markDirty());
    jsonLines.selectedProperty().addListener((obs, oldValue, next) -> markDirty());
    buffer.textProperty().addListener((obs, oldValue, next) -> markDirty());
    days.textProperty().addListener((obs, oldValue, next) -> markDirty());
    size.textProperty().addListener((obs, oldValue, next) -> markDirty());
    maxRoll.textProperty().addListener((obs, oldValue, next) -> markDirty());
    totalSize.textProperty().addListener((obs, oldValue, next) -> markDirty());
    payloadLimit.textProperty().addListener((obs, oldValue, next) -> markDirty());
    queueCapacity.textProperty().addListener((obs, oldValue, next) -> markDirty());
    stderrCap.textProperty().addListener((obs, oldValue, next) -> markDirty());
  }

  /** 显示未保存状态并放开 Save。 */
  private void markDirty() {
    if (silent) {
      return;
    }
    footer.showUnsaved(true);
    footer.setSaveEnabled(true);
  }

  /** 清掉未保存状态。 */
  private void hideDirty() {
    footer.showUnsaved(false);
    footer.setSaveEnabled(false);
  }

  /** 把 {@link #value} 回填到控件。 */
  private void resetControls() {
    silent = true;
    try {
      level.setSelectedIndex(indexOf(LOG_LEVELS, value.level(), 2));
      acpLevel.setSelectedIndex(indexOf(ACP_LEVELS, value.acpProtocolLevel(), 1));
      buffer.setText(Integer.toString(value.uiBufferLines()));
      payload.setSelected(value.logAcpPayload());
      content.setSelected(value.logUserContent());
      jsonLines.setSelected(value.jsonLines());
      days.setText(Integer.toString(value.retainDays()));
      size.setText(Integer.toString(value.maxFileSizeMb()));
      maxRoll.setText(Integer.toString(value.maxRollFiles()));
      totalSize.setText(Integer.toString(value.maxTotalSizeMb()));
      payloadLimit.setText(Integer.toString(value.maxPayloadLogKb()));
      queueCapacity.setText(Integer.toString(value.queueCapacity()));
      stderrCap.setText(Integer.toString(value.stderrMaxTotalMb()));
    } finally {
      silent = false;
    }
    hideDirty();
  }

  /** 收集控件值并保存；数值非法时用当前值（模型层再做一次范围钳制）。 */
  private void save() {
    AppSettings.Logging next = new AppSettings.Logging(
        LOG_LEVELS[level.getSelectedIndex()],
        ACP_LEVELS[acpLevel.getSelectedIndex()],
        payload.isSelected(),
        content.isSelected(),
        jsonLines.isSelected(),
        SettingsChrome.parseInt(payloadLimit, value.maxPayloadLogKb()),
        SettingsChrome.parseInt(size, value.maxFileSizeMb()),
        SettingsChrome.parseInt(maxRoll, value.maxRollFiles()),
        SettingsChrome.parseInt(days, value.retainDays()),
        SettingsChrome.parseInt(totalSize, value.maxTotalSizeMb()),
        SettingsChrome.parseInt(queueCapacity, value.queueCapacity()),
        SettingsChrome.parseInt(buffer, value.uiBufferLines()),
        SettingsChrome.parseInt(stderrCap, value.stderrMaxTotalMb()));
    if (saver == null || saver.test(next)) {
      value = next;
      hideDirty();
    }
  }

  /**
   * 在枚举数组中找下标。
   *
   * @param values  候选值
   * @param value   当前值
   * @param fallback 回退下标
   * @return 下标
   */
  private static int indexOf(String[] values, String value, int fallback) {
    for (int i = 0; i < values.length; i++) {
      if (values[i].equals(value)) {
        return i;
      }
    }
    return fallback;
  }
}
