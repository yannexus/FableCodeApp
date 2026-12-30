package com.fablecode.ui.font;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.runtime.AppPaths;
import com.fablecode.settings.AppSettings;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import javafx.scene.Scene;

/**
 * 文件编辑器字体样式：把独立的文件编辑器字体偏好生成一份仅作用于文件页签的 CSS，
 * 追加到 Scene 最后，加载顺序晚于会话字体样式。
 *
 * <p>编辑器字体族为空时跟随会话正文字体族；字号、行高由 {@link AppSettings.EditorFont}
 * 独立控制，不受会话正文字号影响。</p>
 */
public final class EditorFontStyles {

  /** 文件页签里的代码正文、语法片段、行号与测量探针。 */
  private static final String FILE_SELECTORS = String.join(",\n",
      ".fx-file-pane .fx-code-line-number",
      ".fx-file-pane .fx-code-plain",
      ".fx-file-pane .fx-code-comment",
      ".fx-file-pane .fx-code-string",
      ".fx-file-pane .fx-code-keyword",
      ".fx-file-pane .fx-code-number");

  /** 每个 Scene 当前应用的编辑器字体样式表 URL。 */
  private static final Map<Scene, String> APPLIED =
      Collections.synchronizedMap(new WeakHashMap<>());

  /** 文件名序号。 */
  private static long sequence;

  /** 工具类禁止实例化。 */
  private EditorFontStyles() {
  }

  /**
   * 应用文件编辑器字体。
   *
   * @param scene       场景；null 时忽略
   * @param editor      文件编辑器字体偏好
   * @param sessionFonts 会话字体，仅在编辑器字体族为空时提供继承来源；可为 null
   */
  public static synchronized void apply(Scene scene, AppSettings.EditorFont editor,
      AppSettings.Fonts sessionFonts) {
    if (scene == null) {
      return;
    }
    replace(scene, css(editor == null ? AppSettings.EditorFont.defaults() : editor,
        sessionFonts));
  }

  /**
   * 移除某个 Scene 的编辑器字体样式。
   *
   * @param scene 场景
   */
  public static synchronized void clear(Scene scene) {
    remove(scene);
  }

  /**
   * 生成 CSS 文本（测试也直接用这个入口核对选择器与数值）。
   *
   * @param editor       文件编辑器字体偏好
   * @param sessionFonts 会话字体，用于空字体族时继承正文族
   * @return 完整 CSS
   */
  static String css(AppSettings.EditorFont editor, AppSettings.Fonts sessionFonts) {
    AppSettings.EditorFont value =
        editor == null ? AppSettings.EditorFont.defaults() : editor;
    StringBuilder out = new StringBuilder(256);
    out.append("/* generated file editor font override; do not edit */\n");
    rule(out, FILE_SELECTORS, "-fx-font-size: " + px(value.size()) + ";");
    String family = value.family().isEmpty()
        ? SessionFontStyles.resolvedFamily(sessionFonts) : value.family();
    if (!family.isEmpty()) {
      rule(out, FILE_SELECTORS, "-fx-font-family: " + quote(family) + ";");
    }
    return out.toString();
  }

  /** 写一条规则。 */
  private static void rule(StringBuilder out, String selectors, String declaration) {
    out.append(selectors).append(" {\n    ").append(declaration).append("\n}\n");
  }

  /** CSS 字符串转义。 */
  private static String quote(String value) {
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
  }

  /** 去掉多余的 .0，保留 0.5。 */
  private static String px(double value) {
    return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() + "px";
  }

  /** 替换某个 Scene 的样式表。 */
  private static void replace(Scene scene, String content) {
    remove(scene);
    Path file;
    try {
      Path dir = AppPaths.dataDirectory().resolve("fonts");
      Files.createDirectories(dir);
      file = dir.resolve("editor-font-" + (++sequence) + ".css");
      Files.writeString(file, content, StandardCharsets.UTF_8);
    } catch (IOException | RuntimeException error) {
      AppLog.warn(LogChannel.APP, "editor_font_css_failed error={0}",
          error.getClass().getSimpleName());
      return;
    }
    String url = file.toUri().toString();
    scene.getStylesheets().add(url);
    APPLIED.put(scene, url);
    if (scene.getRoot() != null) {
      scene.getRoot().applyCss();
      scene.getRoot().layout();
    }
  }

  /** 移除并删除旧样式表文件。 */
  private static void remove(Scene scene) {
    String old = APPLIED.remove(scene);
    if (old == null) {
      return;
    }
    scene.getStylesheets().remove(old);
    try {
      Path path = Path.of(java.net.URI.create(old));
      Files.deleteIfExists(path);
    } catch (IOException | RuntimeException ignored) {
      // 样式文件残留不影响下一次生成，下次启动可连同旧文件一起清理。
    }
  }
}