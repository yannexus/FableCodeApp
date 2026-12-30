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
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;

/**
 * 会话字体样式：把字体偏好生成一份仅作用于会话 / 预览区域的 CSS，追加到 Scene 最后。
 *
 * <p>JavaFX CSS 没有运行期变量，且正文、表格、代码各自有显式字号；改根节点字号不会覆盖
 * 这些声明。这里生成作用域更具体、加载顺序更靠后的样式表，逐组覆盖字体族与字号。</p>
 *
 * <p>文件放在 {@code data/fonts} 下，每次应用换一个新文件名，避免 JavaFX 按 URL 缓存旧内容；
 * 旧 URL 先从 Scene 移除，再删旧文件。</p>
 */
public final class SessionFontStyles {

  /** 会话作用域。 */
  private static final String CONVERSATION_SCOPE = ".fx-conversation";

  /** 设置页预览作用域。 */
  private static final String PREVIEW_SCOPE = ".fx-font-preview";

  /** 会话内所有文本选择器（正文、代码、表格、状态行与各类等宽细节共用同一族）。 */
  private static final String ALL_TEXT_SELECTORS = String.join(",\n",
      "SCOPE .f-message-text",
      "SCOPE .f-message-strong",
      "SCOPE .f-message-heading-text",
      "SCOPE .f-message-bullet-mark",
      "SCOPE .f-message-table-head-text",
      "SCOPE .f-message-table-head-code",
      "SCOPE .f-message-inline-code",
      "SCOPE .f-code-text",
      "SCOPE .f-tool-summary",
      "SCOPE .fx-conversation-activity-text",
      "SCOPE .f-status-row-name",
      "SCOPE .f-status-row-argument",
      "SCOPE .f-status-row-duration",
      "SCOPE .f-status-detail-text",
      "SCOPE .f-status-row-hint",
      "SCOPE .f-system-note-text",
      "SCOPE .f-key-value-mono",
      "SCOPE .fx-approval-mono",
      "SCOPE .fx-approval-command",
      "SCOPE .fx-session-details-value");

  /** 正文尺寸选择器：除表头 / 系统提示外都使用同一正文基准字号。 */
  private static final String TEXT_SIZE_SELECTORS = String.join(",\n",
      "SCOPE .f-message-text",
      "SCOPE .f-message-strong",
      "SCOPE .f-message-heading-text",
      "SCOPE .f-message-bullet-mark",
      "SCOPE .f-message-inline-code",
      "SCOPE .f-code-text",
      "SCOPE .f-tool-summary",
      "SCOPE .fx-conversation-activity-text",
      "SCOPE .f-status-row-name",
      "SCOPE .f-status-row-argument",
      "SCOPE .f-status-row-duration",
      "SCOPE .f-status-detail-text",
      "SCOPE .f-status-row-hint",
      "SCOPE .f-key-value-mono",
      "SCOPE .fx-approval-mono",
      "SCOPE .fx-approval-command",
      "SCOPE .fx-session-details-value");

  /** 表格头与系统提示选择器：比正文小一档。 */
  private static final String SMALL_TEXT_SELECTORS = String.join(",\n",
      "SCOPE .f-message-table-head-text",
      "SCOPE .f-message-table-head-code",
      "SCOPE .f-system-note-text");

  /** 预览子树里走会话正文族 / 字号的样式类。 */
  private static final List<String> TEXT_CLASSES = List.of(
      "f-message-text", "f-message-strong", "f-message-heading-text",
      "f-message-bullet-mark", "f-message-table-head-text", "f-message-table-head-code",
      "f-message-inline-code", "f-code-text",
      "f-tool-summary", "fx-conversation-activity-text", "f-status-row-name",
      "f-status-row-argument", "f-status-row-duration", "f-status-detail-text",
      "f-status-row-hint", "f-system-note-text", "f-key-value-mono",
      "fx-approval-mono", "fx-approval-command", "fx-session-details-value");

  /** 预览子树里比正文小一档的样式类。 */
  private static final List<String> SMALL_CLASSES = List.of(
      "f-message-table-head-text", "f-message-table-head-code", "f-system-note-text");
  /** 每个 Scene 当前应用的样式表 URL。 */
  private static final Map<Scene, String> APPLIED = Collections.synchronizedMap(new WeakHashMap<>());

  /** 每个 Scene 当前预览样式表 URL。 */
  private static final Map<Scene, String> PREVIEW = Collections.synchronizedMap(new WeakHashMap<>());

  /** 文件名序号。 */
  private static long sequence;

  /** 工具类禁止实例化。 */
  private SessionFontStyles() {
  }

  /**
   * 应用正式会话字体。
   *
   * @param scene 场景；null 时忽略
   * @param fonts 字体偏好
   */
  public static synchronized void apply(Scene scene, AppSettings.Fonts fonts) {
    if (scene == null || fonts == null) {
      return;
    }
    replace(scene, APPLIED, "applied", css(CONVERSATION_SCOPE, fonts));
  }

  /**
   * 更新设置页里的实时预览，不影响正式会话。
   *
   * @param scene 场景；null 时忽略
   * @param fonts 草稿字体
   */
  public static synchronized void preview(Scene scene, AppSettings.Fonts fonts) {
    if (scene == null || fonts == null) {
      return;
    }
    replace(scene, PREVIEW, "preview", css(PREVIEW_SCOPE, fonts));
  }

  /**
   * 移除某个 Scene 的正式 / 预览字体样式。
   *
   * @param scene 场景
   */
  public static synchronized void clear(Scene scene) {
    remove(scene, APPLIED);
    remove(scene, PREVIEW);
  }

  /**
   * 生成 CSS 文本（测试也直接用这个入口核对选择器与数值）。
   *
   * @param scope 作用域选择器
   * @param fonts 字体偏好
   * @return 完整 CSS
   */
  static String css(String scope, AppSettings.Fonts fonts) {
    StringBuilder out = new StringBuilder(512);
    out.append("/* generated session font override; do not edit */\n");
    // 字体平滑不继承；正式会话打到全场景（含标题栏 / 抽屉 / 设置页），预览只打预览子树。
    rule(out, CONVERSATION_SCOPE.equals(scope) ? "*" : scope + " *",
        "-fx-font-smoothing-type: " + fonts.smoothing().cssValue() + ";");
    if (!resolvedFamily(fonts).isEmpty()) {
      rule(out, ALL_TEXT_SELECTORS.replace("SCOPE", scope),
          "-fx-font-family: " + quote(resolvedFamily(fonts)) + ";");
    }
    rule(out, TEXT_SIZE_SELECTORS.replace("SCOPE", scope),
        "-fx-font-size: " + px(fonts.bodySize()) + ";");
    rule(out, SMALL_TEXT_SELECTORS.replace("SCOPE", scope),
        "-fx-font-size: " + px(Math.max(10, fonts.bodySize() - 1)) + ";");
    return out.toString();
  }

  /**
   * 实际写入 CSS 的会话字体族。
   *
   * <p>空族名返回空串，沿用 JavaFX 系统逻辑字体（中文 Windows 下中文为微软雅黑 UI）；
   * 显式选择的字体不含常用中文字形时，整段回退到 Microsoft YaHei，避免 JavaFX 的
   * 缺字回退链落到 SimSun。</p>
   *
   * @param fonts 会话字体偏好
   * @return 可用字体族或空串
   */
  static String resolvedFamily(AppSettings.Fonts fonts) {
    String family = fonts == null ? "" : fonts.bodyFamily();
    if (family.isEmpty()) {
      return "";
    }
    if (FontCatalog.supportsCjk(family)) {
      return family;
    }
    return FontCatalog.hasFamily(FontCatalog.CJK_FALLBACK_FAMILY)
        ? FontCatalog.CJK_FALLBACK_FAMILY : "";
  }

  /**
   * 直接给设置页预览子树写内联字体样式。
   *
   * <p>
   * 旧实现往整个 Scene 追加临时样式表并调用 root.applyCss()/layout()，改一个字就会让整个
   * 工作台重算 CSS，输入字号时明显掉帧。预览只涉及十几个节点，这里按样式类直接写内联样式，
   * 不碰 Scene 样式表、不落盘，也不触发布局以外的全局 CSS 重算。</p>
   *
   * @param previewRoot 预览根节点（.fx-font-preview）
   * @param fonts       草稿字体
   */
  public static void preview(Node previewRoot, AppSettings.Fonts fonts) {
    if (previewRoot == null || fonts == null) {
      return;
    }
    applyInlinePreview(previewRoot, fonts);
    if (previewRoot instanceof Parent parent) {
      for (Node child : parent.getChildrenUnmodifiable()) {
        preview(child, fonts);
      }
    }
  }

  /** 给单个预览节点拼内联样式；样式没变时不重复 setStyle，避免无谓的 CSS 失效。 */
  private static void applyInlinePreview(Node node, AppSettings.Fonts fonts) {
    List<String> classes = node.getStyleClass();
    boolean text = hasAnyClass(classes, TEXT_CLASSES);
    boolean small = hasAnyClass(classes, SMALL_CLASSES);

    StringBuilder style = new StringBuilder(96);
    style.append("-fx-font-smoothing-type: ").append(fonts.smoothing().cssValue()).append(';');
    String family = resolvedFamily(fonts);
    if (text && !family.isEmpty()) {
      style.append("-fx-font-family: ").append(quote(family)).append(';');
    }
    if (text) {
      double size = small ? Math.max(10, fonts.bodySize() - 1) : fonts.bodySize();
      style.append("-fx-font-size: ").append(px(size)).append(';');
    }
    String next = style.toString();
    if (!next.equals(node.getStyle())) {
      node.setStyle(next);
    }
  }

  /** 节点是否带指定样式类之一。 */
  private static boolean hasAnyClass(List<String> classes, List<String> targets) {
    for (String target : targets) {
      if (classes.contains(target)) {
        return true;
      }
    }
    return false;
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
  private static void replace(Scene scene, Map<Scene, String> registry, String kind, String content) {
    remove(scene, registry);
    Path file;
    try {
      Path dir = AppPaths.dataDirectory().resolve("fonts");
      Files.createDirectories(dir);
      file = dir.resolve("session-font-" + kind + "-" + (++sequence) + ".css");
      Files.writeString(file, content, StandardCharsets.UTF_8);
    } catch (IOException | RuntimeException error) {
      AppLog.warn(LogChannel.APP, "session_font_css_failed kind={0} error={1}",
          kind, error.getClass().getSimpleName());
      return;
    }
    String url = file.toUri().toString();
    scene.getStylesheets().add(url);
    registry.put(scene, url);
    if (scene.getRoot() != null) {
      scene.getRoot().applyCss();
      scene.getRoot().layout();
    }
  }

  /** 移除并删除旧样式表文件。 */
  private static void remove(Scene scene, Map<Scene, String> registry) {
    String old = registry.remove(scene);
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
