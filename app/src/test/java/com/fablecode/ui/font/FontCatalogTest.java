package com.fablecode.ui.font;

import com.fablecode.runtime.AppPaths;
import com.fablecode.settings.AppSettings;
import com.fablecode.ui.components.FMessageBody;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 字体目录与运行期 CSS：内置字体能注册、列表标注来源、覆盖选择器覆盖正文 / 代码两组。
 */
class FontCatalogTest {

  /** 初始化 JavaFX 工具包。 */
  @BeforeAll
  static void startFx() throws Exception {
    FutureTask<Void> ready = new FutureTask<>(() -> null);
    try {
      Platform.startup(ready);
    } catch (IllegalStateException alreadyStarted) {
      Platform.runLater(ready);
    }
    ready.get(15, TimeUnit.SECONDS);
  }

  /** 在 JavaFX 线程执行。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }

  /**
   * 八个内置字面都能加载，且族出现在列表最前面并标记 Bundled。
   *
   * @throws Exception FX 任务超时
   */
  @Test
  void bundledFontIsRegisteredAndListedFirst() throws Exception {
    fx(() -> {
      FontCatalog.loadBundled();
      assertTrue(FontCatalog.hasBundled(), "JetBrains Mono 应能随应用加载");
      List<FontCatalog.Family> families = FontCatalog.families();
      assertFalse(families.isEmpty(), "至少应能看到系统字体");
      assertTrue(families.getFirst().bundled(), "内置字体应排在系统字体之前");
      assertEquals(FontCatalog.BUNDLED_FAMILY, families.getFirst().name());
      assertTrue(FontCatalog.hasFamily(FontCatalog.BUNDLED_FAMILY));
    });
  }

  /**
   * 控制台等宽字体列表：JetBrains Mono 在首位，列表里全部通过等宽测量，
   * 比例字体（Windows 上的 Microsoft YaHei 等）被过滤掉且旧配置回落到默认等宽字体。
   */
  @Test
  void monospaceFamiliesExcludeProportionalFonts() throws Exception {
    fx(() -> {
      FontCatalog.loadBundled();
      List<FontCatalog.Family> mono = FontCatalog.monospaceFamilies();
      assertFalse(mono.isEmpty(), "控制台至少应有内置等宽字体");
      assertEquals(FontCatalog.BUNDLED_FAMILY, mono.getFirst().name());
      for (FontCatalog.Family family : mono) {
        assertTrue(FontCatalog.isMonospace(family.name()),
            "列表里的字体必须等宽: " + family.name());
      }
      for (String proportional : List.of("Microsoft YaHei", "Microsoft YaHei UI",
          "Arial", "Segoe UI", "Times New Roman", "Calibri")) {
        if (FontCatalog.hasFamily(proportional)) {
          assertFalse(FontCatalog.isMonospace(proportional),
              "比例字体不能作为终端固定格宽字体: " + proportional);
          assertTrue(mono.stream().noneMatch(f -> f.name().equalsIgnoreCase(proportional)),
              "比例字体不应出现在控制台字体列表: " + proportional);
        }
      }
      for (String icon : List.of("Wingdings", "Webdings", "Marlett", "MT Extra",
          "Segoe MDL2 Assets", "Segoe Fluent Icons", "Kingsoft Symbol",
          "MingLiU-ExtB", "SimSun-ExtB", "SimSun-ExtG", "FFont-Family")) {
        if (FontCatalog.hasFamily(icon)) {
          assertFalse(FontCatalog.isMonospace(icon), "图标 / 符号 / 扩展字体不能作为控制台字体: " + icon);
          assertTrue(mono.stream().noneMatch(f -> f.name().equalsIgnoreCase(icon)),
              "图标 / 符号 / 扩展字体不应出现在控制台字体列表: " + icon);
        }
      }
      if (FontCatalog.hasFamily("Microsoft YaHei")) {
        assertEquals("", FontCatalog.resolveMonospaceFamily("Microsoft YaHei"));
      }
    });
  }

  /**
   * 过滤大小写不敏感，并保留来源标记。
   */
  @Test
  void filterIgnoresCase() throws Exception {
    fx(() -> {
      FontCatalog.loadBundled();
      List<FontCatalog.Family> families = FontCatalog.families();
      List<FontCatalog.Family> hits = FontCatalog.filter(families, "jetbrains");
      assertFalse(hits.isEmpty());
      assertTrue(hits.stream()
          .allMatch(family -> family.name().toLowerCase().contains("jetbrains")));
      assertTrue(hits.stream().anyMatch(FontCatalog.Family::bundled));
    });
  }

  /**
   * CSS 覆盖：所有会话文本共用正文字体族与字号，表头 / 系统提示小一档，作用域只落在会话。
   */
  @Test
  void cssOverridesAllConversationTextWithSingleBodyFont() {
    AppSettings.Fonts fonts = new AppSettings.Fonts("Microsoft YaHei", 15);
    String css = SessionFontStyles.css(".fx-conversation", fonts);

    assertTrue(css.contains(".fx-conversation .f-message-text"));
    assertTrue(css.contains(".fx-conversation .f-code-text"));
    assertTrue(css.contains(".fx-conversation .f-message-inline-code"));
    assertTrue(css.contains(".fx-conversation .f-status-row-argument"));
    assertTrue(css.contains("-fx-font-family: \"Microsoft YaHei\";"));
    assertTrue(css.contains("-fx-font-size: 15px;"));
    assertTrue(css.contains("-fx-font-size: 14px;"), "表头 / 系统提示应比正文小一档");
    assertTrue(css.contains("-fx-font-smoothing-type: lcd;"));
    assertTrue(css.contains("* {"), "正式样式应打到全场景，覆盖标题栏与设置页");
  }

  /**
   * 选择不含中文字形的字体（如内置 JetBrains Mono）时，会话正文族自动回退到微软雅黑。
   */
  @Test
  void nonCjkBodyFontFallsBackToMicrosoftYaHei() {
    String css = SessionFontStyles.css(".fx-conversation",
        new AppSettings.Fonts(FontCatalog.BUNDLED_FAMILY, 15));
    if (FontCatalog.hasFamily("Microsoft YaHei")) {
      assertTrue(css.contains("-fx-font-family: \"Microsoft YaHei\";"),
          "不含 CJK 的正文字体应整体回退到微软雅黑，避免落到宋体");
      assertFalse(css.contains("-fx-font-family: \"" + FontCatalog.BUNDLED_FAMILY + "\";"));
    } else {
      assertFalse(css.contains("-fx-font-family"),
          "系统没有微软雅黑时回退到系统逻辑字体");
    }
  }

  /**
   * 平滑方式切到 Gray，且预览只影响预览子树。
   */
  @Test
  void smoothingIsConfigurableAndScopedForPreview() {
    AppSettings.Fonts fonts = new AppSettings.Fonts("Microsoft YaHei", 13,
        AppSettings.Fonts.Smoothing.GRAY);
    String applied = SessionFontStyles.css(".fx-conversation", fonts);
    assertTrue(applied.contains("-fx-font-smoothing-type: gray;"));
    assertFalse(applied.contains("-fx-font-smoothing-type: lcd;"));

    String preview = SessionFontStyles.css(".fx-font-preview", fonts);
    assertTrue(preview.contains(".fx-font-preview * {"));
    assertTrue(preview.contains("-fx-font-smoothing-type: gray;"));
  }

  /**
   * 默认值只覆盖字号、不写字体族，保留原有系统字体栈。
   */
  @Test
  void defaultsKeepSystemFamily() {
    String css = SessionFontStyles.css(".fx-conversation", AppSettings.Fonts.defaults());
    assertTrue(css.contains("-fx-font-size: 13px;"));
    assertTrue(css.contains("-fx-font-size: 12px;"));
    assertFalse(css.contains("-fx-font-family"));
  }

  /**
   * 设置页预览写内联样式：只改预览子树字体，不动 Scene 样式表。
   *
   * @throws Exception FX 任务超时
   */
  @Test
  void inlinePreviewChangesRenderedFontWithoutTouchingSceneStylesheets() throws Exception {
    fx(() -> {
      FontCatalog.loadBundled();
      Text body = new Text("body text");
      body.getStyleClass().add("f-message-text");
      TextFlow flow = new TextFlow(body);
      flow.getStyleClass().add("f-message-paragraph");
      Label code = new Label("int x = 1;");
      code.getStyleClass().add("f-code-text");
      VBox preview = new VBox(flow, code);
      preview.getStyleClass().add("fx-font-preview");

      Scene scene = new Scene(preview, 320, 200);
      int before = scene.getStylesheets().size();
      SessionFontStyles.preview(preview, new AppSettings.Fonts("Microsoft YaHei", 15));
      scene.getRoot().applyCss();
      scene.getRoot().layout();

      assertEquals("Microsoft YaHei", body.getFont().getFamily());
      assertEquals(15, body.getFont().getSize(), 1e-4);
      assertEquals("Microsoft YaHei", code.getFont().getFamily());
      assertEquals(15, code.getFont().getSize(), 1e-4,
          "会话只保留一套正文字体，代码块不再使用独立代码字号");
      assertEquals(before, scene.getStylesheets().size(),
          "预览应只写内联样式，不能向 Scene 追加样式表");
    });
  }
  /**
   * 生成文件追加到 Scene 后，正文与代码真的换族换字号（不是只写了文本）。
   *
   * @param dir 临时应用根，避免污染用户 data/fonts
   * @throws Exception FX 任务超时
   */
  @Test
  void appliedStylesheetChangesRenderedFont(@TempDir Path dir) throws Exception {
    String oldHome = System.getProperty(AppPaths.HOME_PROPERTY);
    System.setProperty(AppPaths.HOME_PROPERTY, dir.toString());
    try {
      fx(() -> {
        FontCatalog.loadBundled();
        VBox root = new VBox();
        root.getStyleClass().add("fx-conversation");
        Text body = new Text("body text");
        body.getStyleClass().add("f-message-text");
        TextFlow flow = new TextFlow(body);
        flow.getStyleClass().add("f-message-paragraph");
        Label code = new Label("int x = 1;");
        code.getStyleClass().add("f-code-text");
        root.getChildren().addAll(flow, code);

        Scene scene = new Scene(root, 320, 200);
        SessionFontStyles.apply(scene, new AppSettings.Fonts("Microsoft YaHei", 15));
        root.applyCss();
        root.layout();

        assertEquals("Microsoft YaHei", body.getFont().getFamily());
        assertEquals(15, body.getFont().getSize());
        assertEquals("Microsoft YaHei", code.getFont().getFamily());
        assertEquals(15, code.getFont().getSize(),
            "代码块与正文共用正文字体与字号");
      });
    } finally {
      if (oldHome == null) {
        System.clearProperty(AppPaths.HOME_PROPERTY);
      } else {
        System.setProperty(AppPaths.HOME_PROPERTY, oldHome);
      }
    }
  }
  /**
   * 工具总行、活动行与行内代码统一使用同一正文字体族与字号，不再区分代码字体。
   *
   * @param dir 临时应用根，避免污染用户 data/fonts
   * @throws Exception FX 任务超时
   */
  @Test
  void summaryActivityAndInlineCodeShareSingleBodyFont(@TempDir Path dir) throws Exception {
    String oldHome = System.getProperty(AppPaths.HOME_PROPERTY);
    System.setProperty(AppPaths.HOME_PROPERTY, dir.toString());
    try {
      fx(() -> {
        FontCatalog.loadBundled();
        VBox root = new VBox();
        root.getStyleClass().add("fx-conversation");
        Label summary = new Label("总行 中文");
        summary.getStyleClass().add("f-tool-summary");
        Label activity = new Label("活动 中文");
        activity.getStyleClass().add("fx-conversation-activity-text");
        FMessageBody body = new FMessageBody();
        body.paragraph(List.of(FMessageBody.Inline.code("中文 foo 输出")));
        root.getChildren().addAll(summary, activity, body);

        Scene scene = new Scene(root, 360, 160);
        SessionFontStyles.apply(scene, new AppSettings.Fonts("Microsoft YaHei", 15));
        root.applyCss();
        root.layout();

        assertEquals("Microsoft YaHei", summary.getFont().getFamily(),
            "工具总行应使用会话正文字体");
        assertEquals("Microsoft YaHei", activity.getFont().getFamily(),
            "Agent 活动行应使用会话正文字体");

        TextFlow flow = (TextFlow) body.getChildren().getFirst();
        assertEquals(1, flow.getChildren().size(), "行内代码不再按 CJK / 拉丁拆段");
        Text code = (Text) flow.getChildren().getFirst();
        assertEquals("中文 foo 输出", code.getText());
        assertTrue(code.getStyleClass().contains("f-message-inline-code"));
        assertEquals("Microsoft YaHei", code.getFont().getFamily(),
            "行内代码应跟随会话正文字体族");
        assertEquals(15, code.getFont().getSize(), 1e-4,
            "行内代码应跟随会话正文字号");
        assertEquals(0, code.getTranslateY(), 1e-6,
            "行内代码与正文同族同号，不再做历史字号差补偿抬升");
      });
    } finally {
      if (oldHome == null) {
        System.clearProperty(AppPaths.HOME_PROPERTY);
      } else {
        System.setProperty(AppPaths.HOME_PROPERTY, oldHome);
      }
    }
  }

  /** 文件编辑器字体独立生成 CSS：字号独立；族为空时才继承会话正文字体。 */
  @Test
  void editorFontStylesAreIndependent() {
    AppSettings.Fonts session = new AppSettings.Fonts("Microsoft YaHei", 13);
    String inherit = EditorFontStyles.css(AppSettings.EditorFont.defaults(), session);
    assertTrue(inherit.contains(".fx-file-pane .fx-code-plain"));
    assertTrue(inherit.contains("-fx-font-size: 12.5px;"));
    assertTrue(inherit.contains("-fx-font-family: \"Microsoft YaHei\";"));

    String own = EditorFontStyles.css(
        new AppSettings.EditorFont("JetBrains Mono", 16, 1.8), session);
    assertTrue(own.contains("-fx-font-family: \"JetBrains Mono\";"));
    assertTrue(own.contains("-fx-font-size: 16px;"));
    assertFalse(SessionFontStyles.css(".fx-conversation", session).contains(".fx-file-pane"),
        "会话字体不再覆盖文件页签");

    String defaults = EditorFontStyles.css(
        AppSettings.EditorFont.defaults(), AppSettings.Fonts.defaults());
    assertFalse(defaults.contains("-fx-font-family"), "默认不写字体族");
  }
}