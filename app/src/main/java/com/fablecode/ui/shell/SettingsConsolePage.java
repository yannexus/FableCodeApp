package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fablecode.ui.font.FontCatalog;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FSelect;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javafx.geometry.Insets;
import javafx.scene.layout.VBox;

/**
 * 设置页 Console 分区：内置控制台字体、字号与 PowerShell 版本。
 *
 * <p>字体族为空表示默认等宽栈；字号 8–24 px，步进 0.5；PowerShell 版本支持自动探测、
 * PowerShell 7+（pwsh）与 Windows PowerShell 5.1（powershell.exe）。控件只标脏，
 * Save 才落盘并立即刷新已打开的控制台。</p>
 */
final class SettingsConsolePage extends VBox {

  /** 系统默认项：空族名表示沿用默认等宽字体栈。 */
  private static final FontCatalog.Family DEFAULT_FAMILY = new FontCatalog.Family("", false);

  /** 控制台字体。 */
  private FSelect<FontCatalog.Family> font;

  /** 控制台字号。 */
  private FTextField fontSize;

  /** PowerShell 版本。 */
  private FSelect<String> shell;

  /** 页脚。 */
  private SettingsFooter footer;

  /** 当前值（最近一次载入或保存）。 */
  private AppSettings.Console value = AppSettings.Console.defaults();

  /** 保存回调；返回 false 表示落盘失败。 */
  private Predicate<AppSettings.Console> saver;

  /** 回填控件时抑制脏标记。 */
  private boolean silent;

  /** 全量字体选项（含系统默认项）。 */
  private List<FontCatalog.Family> allFamilies = List.of();

  /** 等宽字体列表是否已加载（首次展开字体下拉时才探测系统字体）。 */
  private boolean familiesLoaded;

  /** 构造。 */
  SettingsConsolePage() {
    getStyleClass().add("fx-settings-inner");
    setPrefWidth(840);
    setMaxWidth(840);

    getChildren().add(SettingsChrome.heading(I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_DESC)));

    allFamilies = new ArrayList<>();
    allFamilies.add(DEFAULT_FAMILY);
    // 终端按固定格宽渲染，比例字体（微软雅黑 / Arial / Segoe UI 等）会出现字距夸张错位，
    // 下拉只提供实际测量为等宽的字体族；探测耗时约 400ms，延迟到首次展开字体下拉时再做。

    VBox text = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SECTION_FONT));
    font = new FSelect<FontCatalog.Family>()
        .setItems(allFamilies)
        .setTextProvider(this::fontFamilyLabel)
        .promptText(I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_FONT_DEFAULT))
        .onBeforeShow(this::ensureFontFamiliesLoaded);
    font.setPrefWidth(300);
    font.setMaxWidth(300);
    font.select(DEFAULT_FAMILY);
    fontSize = new FTextField("12").mono();
    fontSize.setMaxWidth(58);
    text.getChildren().addAll(
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_FONT),
            I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_FONT_DESC), font, true, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SIZE),
            I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SIZE_DESC),
            sizeControl(fontSize, AppSettings.Console.MIN_FONT_SIZE,
                AppSettings.Console.MAX_FONT_SIZE), false, true));
    getChildren().add(text);

    VBox shellSection = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SECTION_SHELL));
    shell = new FSelect<String>()
        .setItems(List.of(AppSettings.Console.SHELL_AUTO, AppSettings.Console.SHELL_PWSH,
            AppSettings.Console.SHELL_WINDOWS_POWERSHELL))
        .setTextProvider(this::shellLabel)
        .promptText(shellLabel(AppSettings.Console.SHELL_AUTO));
    shell.setPrefWidth(260);
    shell.setMaxWidth(260);
    shellSection.getChildren().add(SettingsChrome.setRow(
        I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_POWERSHELL),
        I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_POWERSHELL_DESC), shell, true, true));
    getChildren().add(shellSection);

    wireDirty();
    footer = new SettingsFooter(I18nKeys.UI_SETTINGS_CONSOLE_FOOT_NOTE,
        this::resetControls, this::save);
    VBox.setMargin(footer, new Insets(16, 0, 0, 0));
    getChildren().add(footer);
    resetControls();
  }

  /**
   * 回填控制台偏好。
   *
   * @param next 偏好
   */
  void setValue(AppSettings.Console next) {
    value = next == null ? AppSettings.Console.defaults() : next;
    resetControls();
  }

  /**
   * 设置保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  void setSaver(Predicate<AppSettings.Console> handler) {
    saver = handler;
  }

  /** 字体下拉文案：族名 + Bundled / System。 */
  private String fontFamilyLabel(FontCatalog.Family family) {
    if (family == null || family.name() == null || family.name().isBlank()) {
      return I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_FONT_DEFAULT);
    }
    String source = I18n.get(family.bundled()
        ? I18nKeys.UI_SETTINGS_APPEARANCE_BUNDLED
        : I18nKeys.UI_SETTINGS_APPEARANCE_SYSTEM);
    return family.name() + "  \u00b7  " + source;
  }

  /** PowerShell 下拉文案。 */
  private String shellLabel(String option) {
    if (AppSettings.Console.SHELL_PWSH.equals(option)) {
      return I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SHELL_PWSH);
    }
    if (AppSettings.Console.SHELL_WINDOWS_POWERSHELL.equals(option)) {
      return I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SHELL_POWERSHELL);
    }
    return I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SHELL_AUTO);
  }

  /** 字号控件：减 / 输入 / 加 / 单位。 */
  private FFlex sizeControl(FTextField field, double min, double max) {
    FButton minus = SettingsChrome.mini("\u2212");
    minus.setOnAction(event -> nudgeSize(field, -0.5, min, max));
    FButton plus = SettingsChrome.mini("+");
    plus.setOnAction(event -> nudgeSize(field, 0.5, min, max));
    minus.setMinWidth(44);
    minus.setPrefWidth(44);
    plus.setMinWidth(44);
    plus.setPrefWidth(44);
    FFlex box = FFlex.row().gap(4).align(FFlex.Align.CENTER);
    box.add(minus, field, plus,
        SettingsChrome.unit(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_PX)));
    return box;
  }

  /** 按步进调整字号并夹到范围。 */
  private static void nudgeSize(FTextField field, double delta, double min, double max) {
    double current;
    try {
      current = Double.parseDouble(field.getText().trim());
    } catch (NumberFormatException error) {
      current = delta < 0 ? max : min;
    }
    current = Math.max(min, Math.min(max, current + delta));
    current = Math.round(current * 2) / 2.0;
    field.setText(sizeText(current));
  }

  /** 解析字号文本；非法返回 null。 */
  private static Double parseSize(FTextField field) {
    try {
      return Double.parseDouble(field.getText().trim());
    } catch (NumberFormatException error) {
      return null;
    }
  }

  /** 当前控件对应的草稿；字号非法返回 null。 */
  private AppSettings.Console draft() {
    Double size = parseSize(fontSize);
    if (size == null) {
      return null;
    }
    String family = font.selected() == null ? "" : font.selected().name();
    String shellValue = shell.selected() == null
        ? AppSettings.Console.SHELL_AUTO : shell.selected();
    return new AppSettings.Console(family, size, shellValue);
  }

  /** 监听控件：改脏标记与保存可用性。 */
  private void wireDirty() {
    font.selectedProperty().addListener((obs, old, next) -> onEdited());
    fontSize.textProperty().addListener((obs, old, next) -> onEdited());
    shell.selectedProperty().addListener((obs, old, next) -> onEdited());
  }

  /** 控件变化后的统一处理。 */
  private void onEdited() {
    if (silent) {
      return;
    }
    AppSettings.Console draft = draft();
    fontSize.error(draft == null);
    boolean dirty = draft == null || !draft.equals(value);
    footer.showUnsaved(dirty);
    footer.setSaveEnabled(dirty && draft != null);
    if (draft != null) {
      footer.clearError();
    }
  }

  /** 回填控件到最近保存值。 */
  private void resetControls() {
    silent = true;
    try {
      font.select(findFamily(value.fontFamily()));
      fontSize.setText(sizeText(value.fontSize()));
      shell.select(value.shell());
      fontSize.error(false);
    } finally {
      silent = false;
    }
    footer.clearError();
    footer.showUnsaved(false);
    footer.setSaveEnabled(false);
  }

  /** 首次需要时加载等宽字体列表（系统字体探测较重，不能在 Console 页构造时同步做）。 */
  private void ensureFontFamiliesLoaded() {
    if (familiesLoaded) {
      return;
    }
    familiesLoaded = true;
    ensureFontListIncludesCatalog();
  }

  /** 把等宽字体目录补进下拉项。 */
  private void ensureFontListIncludesCatalog() {
    if (allFamilies.size() > 1) {
      return;
    }
    allFamilies.addAll(FontCatalog.monospaceFamilies());
    if (font != null) {
      font.setItems(allFamilies);
    }
  }

  /** 按族名找回列表项；缺失、已卸载或非等宽字体（旧配置里的比例字体）回落到系统默认。 */
  private FontCatalog.Family findFamily(String name) {
    if (name == null || name.isBlank()) {
      return DEFAULT_FAMILY;
    }
    String resolved = FontCatalog.resolveMonospaceFamily(name);
    ensureFontFamiliesLoaded();
    for (FontCatalog.Family family : allFamilies) {
      if (family.name().equalsIgnoreCase(resolved)) {
        return family;
      }
    }
    return DEFAULT_FAMILY;
  }
  /** 保存控制台偏好；模型层负责把字号 / 选项规范化并回填。 */
  private void save() {
    AppSettings.Console draft = draft();
    if (draft == null) {
      fontSize.error(true);
      footer.showError(I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SAVE_FAILED));
      return;
    }
    if (saver != null && !saver.test(draft)) {
      footer.showError(I18n.get(I18nKeys.UI_SETTINGS_CONSOLE_SAVE_FAILED));
      return;
    }
    value = draft;
    resetControls();
  }

  /** 字号文本：13 而不是 13.0，12.5 保留半档。 */
  private static String sizeText(double value) {
    return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
  }
}