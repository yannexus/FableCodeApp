package com.fablecode.ui.font;

import com.fablecode.runtime.AppPaths;
import com.fablecode.settings.AppSettings;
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
   * CSS 覆盖：族名带引号，正文 15、表头 14、代码 12.5，作用域只落在会话。
   */
  @Test
  void cssOverridesBodyAndMonoGroups() {
    AppSettings.Fonts fonts = new AppSettings.Fonts("JetBrains Mono", 15,
        "Consolas", 12.5);
    String css = SessionFontStyles.css(".fx-conversation", fonts);

    assertTrue(css.contains(".fx-conversation .f-message-text"));
    assertTrue(css.contains(".fx-conversation .f-code-text"));
    assertTrue(css.contains("-fx-font-family: \"JetBrains Mono\";"));
    assertTrue(css.contains("-fx-font-size: 15px;"));
    assertTrue(css.contains("-fx-font-size: 14px;"), "表头 / 系统提示应比正文小一档");
    assertTrue(css.contains("-fx-font-size: 12.5px;"));
    assertTrue(css.contains("-fx-font-smoothing-type: lcd;"));
    assertTrue(css.contains("* {"), "正式样式应打到全场景，覆盖标题栏与设置页");
  }

  /**
   * 平滑方式切到 Gray，且预览只影响预览子树。
   */
  @Test
  void smoothingIsConfigurableAndScopedForPreview() {
    AppSettings.Fonts fonts = new AppSettings.Fonts("Inter", 13, "Consolas", 12.5,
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
        SessionFontStyles.apply(scene, new AppSettings.Fonts(
            FontCatalog.BUNDLED_FAMILY, 15, FontCatalog.BUNDLED_FAMILY, 12.5));
        root.applyCss();
        root.layout();

        assertEquals(FontCatalog.BUNDLED_FAMILY, body.getFont().getFamily());
        assertEquals(15, body.getFont().getSize());
        assertEquals(FontCatalog.BUNDLED_FAMILY, code.getFont().getFamily());
        assertEquals(12.5, code.getFont().getSize());
      });
    } finally {
      if (oldHome == null) {
        System.clearProperty(AppPaths.HOME_PROPERTY);
      } else {
        System.setProperty(AppPaths.HOME_PROPERTY, oldHome);
      }
    }
  }
}
