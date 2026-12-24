package com.fablecode.settings;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话字体偏好：默认字号 13 / 12.5，非法值回默认并按 0.5 夹到范围。
 */
class AppSettingsFontsTest {

  /**
   * 默认正文 13、代码 12.5，族为空表示沿用原有字体栈。
   */
  @Test
  void defaultsUseThirteenForBody() {
    AppSettings.Fonts fonts = AppSettings.Fonts.defaults();
    assertEquals(13, fonts.bodySize());
    assertEquals(12.5, fonts.monoSize());
    assertEquals("", fonts.bodyFamily());
    assertEquals("", fonts.monoFamily());
    assertEquals(AppSettings.Fonts.Smoothing.LCD, fonts.smoothing());
    assertFalse(fonts.customFamily());
  }

  /**
   * 字号按 0.5 取整并夹到 10–22 / 8–20。
   */
  @Test
  void sizesAreRoundedAndClamped() {
    AppSettings.Fonts fonts = new AppSettings.Fonts(" ", 9.2, null, 25);
    assertEquals("", fonts.bodyFamily());
    assertEquals("", fonts.monoFamily());
    assertEquals(10, fonts.bodySize());
    assertEquals(20, fonts.monoSize());

    AppSettings.Fonts rounded = new AppSettings.Fonts("Inter", 13.26, "Consolas", 12.74);
    assertEquals(13.5, rounded.bodySize());
    assertEquals(12.5, rounded.monoSize());
    assertTrue(rounded.customFamily());
  }

  /**
   * 0、NaN、Infinity 都回默认，避免坏文件把布局撑坏。
   */
  @Test
  void nonFiniteSizesFallBack() {
    assertEquals(13, new AppSettings.Fonts("", 0, "", 0).bodySize());
    assertEquals(12.5, new AppSettings.Fonts("", Double.NaN, "", Double.NaN).monoSize());
    assertEquals(13, new AppSettings.Fonts("", Double.POSITIVE_INFINITY, "", 0).bodySize());
  }

  /**
   * 平滑方式缺省 / null 时回 LCD，显式 Gray 保留。
   */
  @Test
  void smoothingDefaultsToLcd() {
    assertEquals(AppSettings.Fonts.Smoothing.LCD,
        new AppSettings.Fonts("", 13, "", 12.5, null).smoothing());
    assertEquals("gray", AppSettings.Fonts.Smoothing.GRAY.cssValue());
    assertEquals("lcd", AppSettings.Fonts.Smoothing.LCD.cssValue());
  }

  /**
   * Ui.withFonts 保留其余界面字段。
   */
  @Test
  void uiReplacementKeepsOtherFields() {
    AppSettings.Ui ui = AppSettings.Ui.defaults()
        .withRecentWorkspaces(java.util.List.of("D:/work/demo"))
        .withFonts(new AppSettings.Fonts("Inter", 14, "Consolas", 12));
    assertEquals("D:/work/demo", ui.recentWorkspaces().getFirst());
    assertEquals("Inter", ui.fonts().bodyFamily());
    assertEquals("dark", ui.theme());
  }
  /** 文件编辑器字体：默认字号 12.5 / 行高 1.55，坏值回默认，按步进取整并夹范围。 */
  @Test
  void editorFontNormalizesAndClamps() {
    AppSettings.EditorFont defaults = AppSettings.EditorFont.defaults();
    assertEquals("", defaults.family());
    assertEquals(12.5, defaults.size());
    assertEquals(1.55, defaults.lineHeight());
    assertEquals("Consolas", defaults.resolvedFamily(
        new AppSettings.Fonts("", 13, "Consolas", 12)));

    AppSettings.EditorFont clamped = new AppSettings.EditorFont(" ", 1, 9.0);
    assertEquals("", clamped.family());
    assertEquals(8, clamped.size());
    assertEquals(2.4, clamped.lineHeight());

    AppSettings.EditorFont rounded = new AppSettings.EditorFont("JetBrains Mono", 16.26, 1.574);
    assertEquals(16.5, rounded.size());
    assertEquals(1.55, rounded.lineHeight());
    assertEquals("JetBrains Mono", rounded.resolvedFamily(AppSettings.Fonts.defaults()));

    AppSettings.EditorFont bad = new AppSettings.EditorFont(null, Double.NaN, 0);
    assertEquals(12.5, bad.size());
    assertEquals(1.55, bad.lineHeight());
  }

  /** Ui.withEditorFont 只替换编辑器字体并保留其余字段。 */
  @Test
  void uiEditorFontReplacementKeepsOtherFields() {
    AppSettings.Ui ui = AppSettings.Ui.defaults()
        .withFonts(new AppSettings.Fonts("Inter", 14, "Consolas", 12))
        .withEditorFont(new AppSettings.EditorFont("JetBrains Mono", 15, 1.7));
    assertEquals(14, ui.fonts().bodySize());
    assertEquals(15, ui.editorFont().size());
    assertEquals(1.7, ui.editorFont().lineHeight());
  }
}