package com.fablecode.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * 应用侧样式守卫：组件样式（`components/components.css`）与页面样式（`pages/*.css`）。
 *
 * <p>
 * 2026-11-18 把应用专用组件与页面样式从框架 `theme/base.css` 拆到 app 模块后，框架侧的
 * `CssIntegrityTest` / `ThemePaletteTest` 只查框架四层；这里用同一套纪律查应用侧，避免
 * 「拆出去就没人管」：
 * </p>
 *
 * <ol>
 *   <li>引用到的 {@code -fx-fableui-*} 必须有定义（否则属性被静默忽略）。</li>
 *   <li>{@code -fx-font-family} 只允许出现在框架的 {@code typography.css}。</li>
 *   <li>{@code -fx-font-size} 只能用 {@code typography.css} 声明过的档位。</li>
 *   <li>不许出现色值字面量与旧 FableUI 配色。</li>
 *   <li>{@code components.css} 是组件外观，不许出现页面类 {@code .fx-*}。</li>
 * </ol>
 */
class AppCssGuardTest {

  /** 框架主题层（token 定义来源）。 */
  private static final String TOKENS = "/com/fableui/ui/theme/tokens.css";

  /** 框架排版层（字体族与字号档位来源）。 */
  private static final String TYPOGRAPHY = "/com/fableui/ui/theme/typography.css";

  /** 框架明暗覆盖（也定义 token）。 */
  private static final List<String> THEME_FILES = List.of(
      "/com/fableui/ui/theme/theme-dark.css",
      "/com/fableui/ui/theme/theme-light.css");

  /** 应用侧组件样式。 */
  private static final String COMPONENTS = "/com/fablecode/ui/components/components.css";

  /** 页面样式。 */
  private static final List<String> PAGES = List.of(
      "/com/fablecode/ui/pages/shell.css",
      "/com/fablecode/ui/pages/conversation.css",
      "/com/fablecode/ui/pages/file.css",
      "/com/fablecode/ui/pages/panels.css",
      "/com/fablecode/ui/pages/settings.css",
      "/com/fablecode/ui/pages/drawer.css",
      "/com/fablecode/ui/pages/interactions.css");

  /** 应用侧全部样式表。 */
  private static final List<String> ALL = buildAll();

  /** token 定义：`-fx-fableui-name: value;`。 */
  private static final Pattern TOKEN_DEFINITION =
      Pattern.compile("(-fx-fableui-[a-z0-9-]+)\\s*:");

  /** token 引用。 */
  private static final Pattern TOKEN_REFERENCE =
      Pattern.compile("-fx-fableui-[a-z0-9-]+");

  /** 组件自定义属性（由组件 CssMetaData 声明，不需要 token 定义）。 */
  private static final Set<String> COMPONENT_PROPERTIES = Set.of(
      "-fx-fableui-button-height",
      "-fx-fableui-button-box-size",
      "-fx-fableui-icon-size");

  /** 字体族声明。 */
  private static final Pattern FONT_FAMILY = Pattern.compile("-fx-font-family\\s*:");

  /** 字号声明。 */
  private static final Pattern FONT_SIZE = Pattern.compile("-fx-font-size\\s*:\\s*([0-9.]+)px");

  /** 色值字面量（只查声明右侧）。 */
  private static final Pattern COLOR_LITERAL =
      Pattern.compile(":\\s*[^;]*(#[0-9a-fA-F]{3,8}|rgba?\\()");

  /** 旧 FableUI 配色（禁止回流）。 */
  private static final List<String> BANNED_COLORS = List.of(
      "#2B77C4", "#4C8F28", "#C9861E", "#D9453F", "#17181A",
      "#26282B", "#1F2123", "#E5EAF3", "#A3A6AD", "#8D9095", "#4C4D4F");

  /** 组装应用侧样式清单。 */
  private static List<String> buildAll() {
    List<String> all = new ArrayList<>();
    all.add(COMPONENTS);
    all.addAll(PAGES);
    return List.copyOf(all);
  }

  /** 引用到的 token 必须都有定义。 */
  @Test
  void everyTokenReferenceIsDefined() throws IOException {
    Set<String> defined = new LinkedHashSet<>();
    List<String> definitionSources = new ArrayList<>(List.of(TOKENS, TYPOGRAPHY));
    definitionSources.addAll(THEME_FILES);
    for (String path : definitionSources) {
      Matcher matcher = TOKEN_DEFINITION.matcher(stripComments(read(path)));
      while (matcher.find()) {
        defined.add(matcher.group(1));
      }
    }
    assertFalse(defined.isEmpty(), "no tokens were resolved, check the parsing logic");

    List<String> missing = new ArrayList<>();
    for (String path : ALL) {
      Matcher matcher = TOKEN_REFERENCE.matcher(stripComments(read(path)));
      while (matcher.find()) {
        String token = matcher.group();
        if (!COMPONENT_PROPERTIES.contains(token) && !defined.contains(token)) {
          missing.add(path + " → " + token);
        }
      }
    }
    assertTrue(missing.isEmpty(), "references undefined tokens (attributes will be silently ignored): " + missing);
  }

  /** 应用侧样式不许写字体族。 */
  @Test
  void fontFamilyOnlyInTypography() throws IOException {
    for (String path : ALL) {
      assertFalse(FONT_FAMILY.matcher(stripComments(read(path))).find(),
          path + " uses -fx-font-family; the font stack is only maintained in the framework typography.css");
    }
  }

  /** 字号只能取排版层声明过的档位。 */
  @Test
  void fontSizeUsesDeclaredScale() throws IOException {
    Set<String> scale = new LinkedHashSet<>();
    Matcher scaleMatcher = FONT_SIZE.matcher(stripComments(read(TYPOGRAPHY)));
    while (scaleMatcher.find()) {
      scale.add(scaleMatcher.group(1));
    }
    assertFalse(scale.isEmpty(), "typography.css declares no font sizes");

    List<String> offenders = new ArrayList<>();
    for (String path : ALL) {
      Matcher matcher = FONT_SIZE.matcher(stripComments(read(path)));
      while (matcher.find()) {
        String size = matcher.group(1);
        if (!scale.contains(size)) {
          offenders.add(path + " → " + size + "px");
        }
      }
    }
    assertTrue(offenders.isEmpty(),
        "font size is not on the typography.css scale: " + offenders + "; existing scale " + scale);
  }

  /** 应用侧样式不许出现色值字面量与旧配色。 */
  @Test
  void noColorLiterals() throws IOException {
    for (String path : ALL) {
      String css = stripComments(read(path));
      Matcher matcher = COLOR_LITERAL.matcher(css);
      if (matcher.find()) {
        throw new AssertionError(path + " still contains a color literal: " + matcher.group().trim());
      }
      String upper = css.toUpperCase();
      for (String color : BANNED_COLORS) {
        assertFalse(upper.contains(color), path + " still has the old FableUI color " + color);
      }
    }
  }

  /** 组件样式不许出现页面类。 */
  @Test
  void componentStylesHaveNoPageClasses() throws IOException {
    Matcher pageClass = Pattern.compile("\\.fx-[a-z0-9-]+")
        .matcher(stripComments(read(COMPONENTS)));
    assertFalse(pageClass.find(),
        "components.css contains a page class .fx-*; page styles should go to pages/*.css");
  }

  /** 去掉注释，避免注释里的示例值干扰判断。 */
  private static String stripComments(String css) {
    return css.replaceAll("(?s)/\\*.*?\\*/", "");
  }

  /** 读 classpath 资源。 */
  private static String read(String path) throws IOException {
    try (InputStream in = AppCssGuardTest.class.getResourceAsStream(path)) {
      assertTrue(in != null, "styles resource not found: " + path);
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
