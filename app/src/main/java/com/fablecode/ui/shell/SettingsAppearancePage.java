package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fablecode.ui.font.FontCatalog;
import com.fablecode.ui.font.SessionFontStyles;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FSelect;
import com.fableui.ui.components.FSegmentedControl;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * 设置页 Appearance 分区：会话正文字体、代码字体、字号与实时预览。
 *
 * <p>
 * 列表同时包含随包分发的 JetBrains Mono 与当前系统字体；空族名代表沿用原有字体栈。
 * 字体族只列出 JavaFX 能解析的项，避免选中后在会话里静默回退。预览只作用于设置页作用域，
 * Save 才调用注入的写盘回调。
 * </p>
 */
final class SettingsAppearancePage extends VBox {

  /** 系统默认项：空族名表示沿用原有字体栈。 */
  private static final FontCatalog.Family DEFAULT_FAMILY = new FontCatalog.Family("", false);

  /** 正文字体。 */
  private FSelect<FontCatalog.Family> bodyFont;

  /** 正文字号。 */
  private FTextField bodySize;

  /** 等宽字体。 */
  private FSelect<FontCatalog.Family> monoFont;

  /** 等宽字号。 */
  private FTextField monoSize;

  /** 字体平滑（Gray / LCD）。 */
  private FSegmentedControl smoothing;

  /** 文件编辑器字体。 */
  private FSelect<FontCatalog.Family> editorFont;

  /** 文件编辑器字号。 */
  private FTextField editorSize;

  /** 文件编辑器行高倍率。 */
  private FTextField editorLineHeight;

  /** 字体过滤输入。 */
  private FTextField fontFilter;

  /** 预览容器。 */
  private VBox fontPreview;

  /** 页脚。 */
  private SettingsFooter footer;

  /** 当前值（最近一次保存或载入）。 */
  private AppSettings.Fonts value = AppSettings.Fonts.defaults();

  /** 保存回调；返回 false 表示落盘失败。 */
  private Predicate<AppSettings.Fonts> saver;

  /** 文件编辑器字体当前值（最近一次保存或载入）。 */
  private AppSettings.EditorFont editorValue = AppSettings.EditorFont.defaults();

  /** 文件编辑器字体保存回调；返回 false 表示落盘失败。 */
  private Predicate<AppSettings.EditorFont> editorSaver;

  /** 回填字体控件时抑制脏标记。 */
  private boolean silent;

  /** 全量字体选项（含系统默认项）。 */
  private List<FontCatalog.Family> allFamilies = List.of();

  /** 最近一次真正写入预览的字体草稿，避免重复切换时反复重刷节点样式。 */
  private AppSettings.Fonts previewed;

  /** 构造。 */
  SettingsAppearancePage() {
    getStyleClass().add("fx-settings-inner");
    setPrefWidth(840);
    setMaxWidth(840);

    getChildren().add(SettingsChrome.heading(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_DESC)));

    allFamilies = new ArrayList<>();
    allFamilies.add(DEFAULT_FAMILY);
    allFamilies.addAll(FontCatalog.families());

    VBox text = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SECTION_FONTS));
    fontFilter = new FTextField();
    fontFilter.setPromptText(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SEARCH));
    fontFilter.setMaxWidth(320);
    bodyFont = fontSelect();
    monoFont = fontSelect();
    bodySize = new FTextField("13").mono();
    bodySize.setMaxWidth(58);
    monoSize = new FTextField("12.5").mono();
    monoSize.setMaxWidth(58);
    smoothing = new FSegmentedControl(
        I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SMOOTHING_GRAY),
        I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SMOOTHING_LCD));
    smoothing.setSelectedIndex(1);

    FontCatalog.Family defaultFamily = DEFAULT_FAMILY;
    bodyFont.select(defaultFamily);
    monoFont.select(defaultFamily);
    text.getChildren().addAll(
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SEARCH),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SEARCH_DESC), fontFilter, true, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_BODY_FONT),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_BODY_FONT_DESC), bodyFont, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_BODY_SIZE),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_BODY_SIZE_DESC),
            sizeControl(bodySize, AppSettings.Fonts.MIN_BODY_SIZE,
                AppSettings.Fonts.MAX_BODY_SIZE), false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_MONO_FONT),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_MONO_FONT_DESC), monoFont, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_MONO_SIZE),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_MONO_SIZE_DESC),
            sizeControl(monoSize, AppSettings.Fonts.MIN_MONO_SIZE,
                AppSettings.Fonts.MAX_MONO_SIZE), false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SMOOTHING),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SMOOTHING_DESC), smoothing, false, true));
    getChildren().add(text);

    VBox editor = SettingsChrome.section(
        I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SECTION_EDITOR));
    editorFont = editorFontSelect();
    editorFont.select(defaultFamily);
    editorSize = new FTextField("12.5").mono();
    editorSize.setMaxWidth(58);
    editorLineHeight = new FTextField("1.55").mono();
    editorLineHeight.setMaxWidth(58);
    editor.getChildren().addAll(
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_EDITOR_FONT),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_EDITOR_FONT_DESC),
            editorFont, false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_EDITOR_SIZE),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_EDITOR_SIZE_DESC),
            sizeControl(editorSize, AppSettings.EditorFont.MIN_SIZE,
                AppSettings.EditorFont.MAX_SIZE), false, false),
        SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_EDITOR_LINE_HEIGHT),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_EDITOR_LINE_HEIGHT_DESC),
            lineHeightControl(editorLineHeight), false, true));
    getChildren().add(editor);

    VBox previewSection = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_PREVIEW));
    Label previewDesc = new Label(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_PREVIEW_DESC));
    previewDesc.getStyleClass().add("fx-settings-desc");
    previewDesc.setWrapText(true);
    fontPreview = buildFontPreview();
    VBox.setMargin(fontPreview, new Insets(10, 0, 0, 0));
    previewSection.getChildren().addAll(previewDesc, fontPreview);
    getChildren().add(previewSection);
    fontPreview.sceneProperty().addListener((obs, old, scene) -> {
      if (scene != null) {
        updateFontPreview(fontDraft() == null ? value : fontDraft());
      }
    });

    fontFilter.textProperty().addListener((obs, old, next) -> applyFontFilter());
    wireDirty();

    footer = new SettingsFooter(I18nKeys.UI_SETTINGS_APPEARANCE_FOOT_NOTE,
        this::resetControls, this::save);
    VBox.setMargin(footer, new Insets(16, 0, 0, 0));
    getChildren().add(footer);
    resetControls();
  }

  /**
   * 注入当前会话字体偏好。
   *
   * @param next 偏好
   */
  void setValue(AppSettings.Fonts next) {
    value = next == null ? AppSettings.Fonts.defaults() : next;
    resetControls();
  }

  /**
   * 注入字体保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  void setSaver(Predicate<AppSettings.Fonts> handler) {
    saver = handler;
  }

  /**
   * 注入文件编辑器字体偏好。
   *
   * @param next 偏好
   */
  void setEditorValue(AppSettings.EditorFont next) {
    editorValue = next == null ? AppSettings.EditorFont.defaults() : next;
    resetEditorControls();
  }

  /**
   * 注入文件编辑器字体保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  void setEditorSaver(Predicate<AppSettings.EditorFont> handler) {
    editorSaver = handler;
  }

  /** 切到本分区时刷新预览（草稿非法时回落到最近保存值）。 */
  void onShown() {
    updateFontPreview(fontDraft() == null ? value : fontDraft());
  }

  /** 字体下拉：统一来源标注与展示宽度。 */
  private FSelect<FontCatalog.Family> fontSelect() {
    FSelect<FontCatalog.Family> select = new FSelect<FontCatalog.Family>()
        .setItems(allFamilies)
        .setTextProvider(this::fontFamilyLabel)
        .promptText(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_DEFAULT_FAMILY));
    select.setPrefWidth(300);
    select.setMaxWidth(300);
    return select;
  }

  /** 文件编辑器字体下拉：空项表示跟随会话代码字体。 */
  private FSelect<FontCatalog.Family> editorFontSelect() {
    FSelect<FontCatalog.Family> select = new FSelect<FontCatalog.Family>()
        .setItems(allFamilies)
        .setTextProvider(this::editorFontFamilyLabel)
        .promptText(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_EDITOR_INHERIT));
    select.setPrefWidth(300);
    select.setMaxWidth(300);
    return select;
  }

  /** 编辑器字体下拉项文案：跟随代码字体 / 族名 + 来源。 */
  private String editorFontFamilyLabel(FontCatalog.Family family) {
    if (family == null || family.name() == null || family.name().isBlank()) {
      return I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_EDITOR_INHERIT);
    }
    return fontFamilyLabel(family);
  }

  /** 下拉项文案：族名 + Bundled / System。 */
  private String fontFamilyLabel(FontCatalog.Family family) {
    if (family == null || family.name() == null || family.name().isBlank()) {
      return I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_DEFAULT_FAMILY);
    }
    String source = I18n.get(family.bundled()
        ? I18nKeys.UI_SETTINGS_APPEARANCE_BUNDLED
        : I18nKeys.UI_SETTINGS_APPEARANCE_SYSTEM);
    return family.name() + "  \u00b7  " + source;
  }

  /** 按搜索词过滤两套列表，同时保留当前选中项，避免输入时选择被清空。 */
  private void applyFontFilter() {
    if (bodyFont == null || monoFont == null || editorFont == null) {
      return;
    }
    List<FontCatalog.Family> filtered = new ArrayList<>();
    filtered.add(DEFAULT_FAMILY);
    String query = fontFilter == null ? "" : fontFilter.getText();
    for (FontCatalog.Family family : FontCatalog.filter(allFamilies, query)) {
      if (!family.name().isBlank() && !filtered.contains(family)) {
        filtered.add(family);
      }
    }
    addSelectedIfMissing(filtered, bodyFont.selected());
    addSelectedIfMissing(filtered, monoFont.selected());
    addSelectedIfMissing(filtered, editorFont.selected());
    bodyFont.setItems(filtered);
    monoFont.setItems(filtered);
    editorFont.setItems(filtered);
  }

  /** 当前选中项不在过滤结果时补回列表头部。 */
  private static void addSelectedIfMissing(List<FontCatalog.Family> list,
                                           FontCatalog.Family selected) {
    if (selected != null && !selected.name().isBlank() && !list.contains(selected)) {
      list.add(1, selected);
    }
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

  /** 行高控件：减 / 输入 / 加 / 倍率。 */
  private FFlex lineHeightControl(FTextField field) {
    FButton minus = SettingsChrome.mini("\u2212");
    minus.setOnAction(event -> nudgeLineHeight(field, -0.05,
        AppSettings.EditorFont.MIN_LINE_HEIGHT, AppSettings.EditorFont.MAX_LINE_HEIGHT));
    FButton plus = SettingsChrome.mini("+");
    plus.setOnAction(event -> nudgeLineHeight(field, 0.05,
        AppSettings.EditorFont.MIN_LINE_HEIGHT, AppSettings.EditorFont.MAX_LINE_HEIGHT));
    minus.setMinWidth(44);
    minus.setPrefWidth(44);
    plus.setMinWidth(44);
    plus.setPrefWidth(44);
    FFlex box = FFlex.row().gap(4).align(FFlex.Align.CENTER);
    box.add(minus, field, plus, SettingsChrome.unit("\u00d7"));
    return box;
  }

  /** 按 0.05 步进调整行高倍率并夹到范围。 */
  private static void nudgeLineHeight(FTextField field, double delta, double min, double max) {
    double current;
    try {
      current = Double.parseDouble(field.getText().trim());
    } catch (NumberFormatException error) {
      current = delta < 0 ? max : min;
    }
    current = Math.max(min, Math.min(max, current + delta));
    current = Math.round(current * 20) / 20.0;
    field.setText(sizeText(current));
  }

  /** 预览：正文 + 行内代码、表格、代码块、状态行、系统提示。 */
  private VBox buildFontPreview() {
    VBox preview = new VBox();
    preview.getStyleClass().add("fx-font-preview");
    preview.setSpacing(10);

    TextFlow paragraph = new TextFlow();
    paragraph.getStyleClass().add("f-message-paragraph");
    Text sample = new Text(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SAMPLE));
    sample.getStyleClass().add("f-message-text");
    Text cjk = new Text("  字体设置会立即影响所有已打开的会话。");
    cjk.getStyleClass().add("f-message-text");
    Text code = new Text(" AppSettings.Fonts ");
    code.getStyleClass().add("f-message-inline-code");
    Text tail = new Text("keeps prose and code independent.");
    tail.getStyleClass().add("f-message-text");
    paragraph.getChildren().addAll(sample, cjk, code, tail);

    VBox table = new VBox();
    table.getStyleClass().add("f-message-table");
    table.getChildren().addAll(
        fontTableRow(true, false, "File", "Kind", false),
        fontTableRow(false, true, "SettingsPane.java", "Java", true));

    Label codeLine = new Label("Font font = Font.font(\"JetBrains Mono\", 13);");
    codeLine.getStyleClass().add("f-code-text");
    VBox codeBlock = new VBox(codeLine);
    codeBlock.getStyleClass().add("f-code-block");
    codeBlock.setPadding(new Insets(10, 12, 10, 12));

    HBox status = new HBox(8);
    status.getStyleClass().addAll("f-status-row", "f-status-line");
    status.setAlignment(Pos.CENTER_LEFT);
    Label statusName = new Label("Read");
    statusName.getStyleClass().add("f-status-row-name");
    Label statusArg = new Label("SessionPane.java");
    statusArg.getStyleClass().add("f-status-row-argument");
    Label statusDetail = new Label("2.4 KB");
    statusDetail.getStyleClass().add("f-status-detail-text");
    status.getChildren().addAll(statusName, statusArg, statusDetail, FFlex.spacer());

    Label note = new Label("A font without CJK glyphs falls back per character.");
    note.getStyleClass().add("f-system-note-text");
    note.setWrapText(true);

    preview.getChildren().addAll(paragraph, table, codeBlock, status, note);
    return preview;
  }

  /** 预览表格行：单元格文字用 TextFlow，才能吃到 -fx-fill 字号样式。 */
  private HBox fontTableRow(boolean head, boolean last, String left, String right,
                            boolean rightMono) {
    HBox row = new HBox();
    if (head) {
      row.getStyleClass().add("f-message-table-head");
    }
    if (last) {
      row.getStyleClass().add("f-message-table-row-last");
    }
    row.getChildren().addAll(
        fontTableCell(left, head, false),
        fontTableCell(right, head, rightMono));
    return row;
  }

  /** 预览表格单元格。 */
  private StackPane fontTableCell(String textValue, boolean head, boolean mono) {
    Text text = new Text(textValue);
    text.getStyleClass().add(head ? "f-message-table-head-text"
        : mono ? "f-message-inline-code" : "f-message-text");
    TextFlow flow = new TextFlow(text);
    StackPane cell = new StackPane(flow);
    cell.getStyleClass().add("f-message-table-cell");
    cell.setAlignment(Pos.CENTER_LEFT);
    cell.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(cell, Priority.ALWAYS);
    return cell;
  }

  /** 解析字号文本；非法返回 null。 */
  private static Double parseSize(FTextField field) {
    try {
      return Double.parseDouble(field.getText().trim());
    } catch (NumberFormatException error) {
      return null;
    }
  }

  /** 当前控件对应的字体草稿；任一字号非法返回 null。 */
  private AppSettings.Fonts fontDraft() {
    Double bodyValue = parseSize(bodySize);
    Double monoValue = parseSize(monoSize);
    if (bodyValue == null || monoValue == null) {
      return null;
    }
    return new AppSettings.Fonts(familyName(bodyFont.selected()), bodyValue,
        familyName(monoFont.selected()), monoValue,
        smoothing != null && smoothing.getSelectedIndex() == 0
            ? AppSettings.Fonts.Smoothing.GRAY
            : AppSettings.Fonts.Smoothing.LCD);
  }

  /** 当前控件对应的文件编辑器字体草稿；字号或行高非法返回 null。 */
  private AppSettings.EditorFont editorDraft() {
    Double sizeValue = parseSize(editorSize);
    Double lineValue = parseSize(editorLineHeight);
    if (sizeValue == null || lineValue == null) {
      return null;
    }
    return new AppSettings.EditorFont(familyName(editorFont.selected()), sizeValue, lineValue);
  }

  /** 下拉值转族名；空项表示继承默认字体栈或代码字体族。 */
  private static String familyName(FontCatalog.Family family) {
    return family == null ? "" : family.name();
  }

  /** 监听字体控件：改预览、脏标记与保存可用性。 */
  private void wireDirty() {
    bodyFont.selectedProperty().addListener((obs, old, next) -> onEdited());
    monoFont.selectedProperty().addListener((obs, old, next) -> onEdited());
    bodySize.textProperty().addListener((obs, old, next) -> onEdited());
    monoSize.textProperty().addListener((obs, old, next) -> onEdited());
    smoothing.selectedIndexProperty().addListener((obs, old, next) -> onEdited());
    editorFont.selectedProperty().addListener((obs, old, next) -> onEdited());
    editorSize.textProperty().addListener((obs, old, next) -> onEdited());
    editorLineHeight.textProperty().addListener((obs, old, next) -> onEdited());
  }

  /** 字体控件变化后的统一处理。 */
  private void onEdited() {
    if (silent) {
      return;
    }
    AppSettings.Fonts draft = fontDraft();
    AppSettings.EditorFont editorDraft = editorDraft();
    boolean sessionValid = draft != null;
    boolean editorValid = editorDraft != null;
    bodySize.error(!sessionValid);
    monoSize.error(!sessionValid);
    editorSize.error(!editorValid);
    editorLineHeight.error(!editorValid);
    boolean dirty = !sessionValid || !editorValid
        || !draft.equals(value) || !editorDraft.equals(editorValue);
    footer.showUnsaved(dirty);
    footer.setSaveEnabled(dirty && sessionValid && editorValid);
    if (sessionValid && editorValid) {
      footer.clearError();
      updateFontPreview(draft);
    }
  }

  /** 回填全套控件到最近保存值，并刷新预览。 */
  private void resetControls() {
    silent = true;
    try {
      bodyFont.select(findFamily(value.bodyFamily()));
      monoFont.select(findFamily(value.monoFamily()));
      bodySize.setText(sizeText(value.bodySize()));
      monoSize.setText(sizeText(value.monoSize()));
      smoothing.setSelectedIndex(
          value.smoothing() == AppSettings.Fonts.Smoothing.GRAY ? 0 : 1);
      bodySize.error(false);
      monoSize.error(false);
      resetEditorControls();
      if (fontFilter != null) {
        fontFilter.clear();
      }
    } finally {
      silent = false;
    }
    footer.clearError();
    footer.showUnsaved(false);
    footer.setSaveEnabled(false);
    updateFontPreview(value);
  }

  /** 回填文件编辑器字体控件，不改其它分区状态。 */
  private void resetEditorControls() {
    boolean wasSilent = silent;
    silent = true;
    try {
      editorFont.select(findFamily(editorValue.family()));
      editorSize.setText(sizeText(editorValue.size()));
      editorLineHeight.setText(sizeText(editorValue.lineHeight()));
      editorSize.error(false);
      editorLineHeight.error(false);
    } finally {
      silent = wasSilent;
    }
  }

  /** 按族名找回列表项；缺失或空串回落到系统默认。 */
  private FontCatalog.Family findFamily(String name) {
    String resolved = FontCatalog.resolveFamily(name);
    for (FontCatalog.Family family : allFamilies) {
      if (family.name().equalsIgnoreCase(resolved)) {
        return family;
      }
    }
    return DEFAULT_FAMILY;
  }

  /** 把草稿写进场景预览（只在设置页作用域内生效）。 */
  private void updateFontPreview(AppSettings.Fonts fonts) {
    if (fontPreview == null || fonts == null || fonts.equals(previewed)) {
      return;
    }
    SessionFontStyles.preview(fontPreview, fonts);
    previewed = fonts;
  }

  /** 保存字体偏好。 */
  private void save() {
    AppSettings.Fonts draft = fontDraft();
    AppSettings.EditorFont editorDraft = editorDraft();
    if (draft == null || editorDraft == null) {
      bodySize.error(draft == null);
      monoSize.error(draft == null);
      editorSize.error(editorDraft == null);
      editorLineHeight.error(editorDraft == null);
      footer.showError(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SAVE_FAILED));
      return;
    }
    if (saver != null && !saver.test(draft)) {
      footer.showError(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SAVE_FAILED));
      return;
    }
    if (editorSaver != null && !editorSaver.test(editorDraft)) {
      footer.showError(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SAVE_FAILED));
      return;
    }
    value = draft;
    editorValue = editorDraft;
    silent = true;
    try {
      bodySize.setText(sizeText(draft.bodySize()));
      monoSize.setText(sizeText(draft.monoSize()));
      editorSize.setText(sizeText(editorDraft.size()));
      editorLineHeight.setText(sizeText(editorDraft.lineHeight()));
      bodySize.error(false);
      monoSize.error(false);
      editorSize.error(false);
      editorLineHeight.error(false);
    } finally {
      silent = false;
    }
    footer.clearError();
    footer.showUnsaved(false);
    footer.setSaveEnabled(false);
    updateFontPreview(draft);
  }

  /** 字号文本：13 而不是 13.0，12.5 保留半档。 */
  private static String sizeText(double value) {
    return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
  }
}