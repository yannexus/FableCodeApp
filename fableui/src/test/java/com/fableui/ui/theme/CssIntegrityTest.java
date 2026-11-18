package com.fableui.ui.theme;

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
 * 样式完整性守卫：token、字体族、字号三条纪律的静态检查。
 *
 * <p>
 * <b>为什么要有这个测试</b>：JavaFX 的样式错误不会抛异常——写了未定义的 token 只是一片黑，
 * 字号写错档位也没人发现，重复的字体栈能一直活下去。UI 评审靠截图，截图看不出「哪个类没定义」。
 * 这里把三条可机检的纪律钉死，改样式时一旦越界立即失败。
 * </p>
 *
 * <p>
 * 四条纪律（与 {@code docs/UI_DESIGN.md} §4.2 / §12 对应）：
 * </p>
 * <ol>
 *   <li>引用到的 {@code -fx-fableui-*} 必须有定义（否则该属性被静默忽略）。</li>
 *   <li>{@code -fx-font-family} 只允许出现在 {@code typography.css}（改字体只改一处）。</li>
 *   <li>{@code -fx-font-size} 只能用 {@code typography.css} 里声明过的档位值。</li>
 *   <li>{@code base.css} 不得出现页面类 {@code .fx-*}：框架样式不认识应用页面。</li>
 * </ol>
 */
class CssIntegrityTest {

  /** 主题层：token 定义与明暗覆盖。 */
  private static final String TOKENS = "/com/fableui/ui/theme/tokens.css";

  /** 排版层：字体族与字号档位的唯一来源。 */
  private static final String TYPOGRAPHY = "/com/fableui/ui/theme/typography.css";

  /** 组件层：只允许引用 token。 */
  private static final String BASE = "/com/fableui/ui/theme/base.css";

  /** 深色主题。 */
  private static final String THEME_DARK = "/com/fableui/ui/theme/theme-dark.css";

  /** 浅色主题。 */
  private static final String THEME_LIGHT = "/com/fableui/ui/theme/theme-light.css";

  /**
   * 参与检查的全部样式表。
   *
   * <p>2026-11-18 起应用侧组件样式与页面样式已拆到 app 模块（`components.css` + `pages/*.css`），
   * 由 app 侧的 `AppCssGuardTest` 守；这里只查框架自己的四层。</p>
   */
  private static final List<String> ALL = List.of(
      TOKENS, TYPOGRAPHY, BASE, THEME_DARK, THEME_LIGHT);

  /** token 定义：`-fx-fableui-name: value;`。 */
  private static final Pattern TOKEN_DEFINITION =
      Pattern.compile("(-fx-fableui-[a-z0-9-]+)\\s*:");

  /** token 引用（含 values 里的间接引用）。 */
  private static final Pattern TOKEN_REFERENCE =
      Pattern.compile("-fx-fableui-[a-z0-9-]+");

  /**
   * 组件自定义属性：由组件的 {@code CssMetaData} 声明，不属于 token，不需要在 tokens.css 定义。
   *
   * <p>新增组件属性时同步加到这里；命名必须是 {@code -fx-fableui-<组件>-<量>}。</p>
   */
  private static final Set<String> COMPONENT_PROPERTIES = Set.of(
      "-fx-fableui-button-height",
      "-fx-fableui-button-box-size",
      "-fx-fableui-icon-size");

  /** 字体族声明。 */
  private static final Pattern FONT_FAMILY = Pattern.compile("-fx-font-family\\s*:");

  /** 字号声明。 */
  private static final Pattern FONT_SIZE = Pattern.compile("-fx-font-size\\s*:\\s*([0-9.]+)px");

  /**
   * 引用到的 token 必须都有定义。
   *
   * @throws IOException 资源读不到
   */
  @Test
  void everyTokenReferenceIsDefined() throws IOException {
    Set<String> defined = new LinkedHashSet<>();
    for (String path : List.of(TOKENS, THEME_DARK, THEME_LIGHT, TYPOGRAPHY)) {
      Matcher matcher = TOKEN_DEFINITION.matcher(stripComments(read(path)));
      while (matcher.find()) {
        defined.add(matcher.group(1));
      }
    }
    assertFalse(defined.isEmpty(), "no token parsed, check the parsing logic");

    List<String> missing = new ArrayList<>();
    for (String path : ALL) {
      Matcher matcher = TOKEN_REFERENCE.matcher(stripComments(read(path)));
      while (matcher.find()) {
        String token = matcher.group();
        if (COMPONENT_PROPERTIES.contains(token)) {
          continue;
        }
        if (!defined.contains(token) && !missing.contains(path + " → " + token)) {
          missing.add(path + " → " + token);
        }
      }
    }
    assertTrue(missing.isEmpty(), "referenced undefined tokens (properties will be silently ignored): " + missing);
  }

  /**
   * 字体族只允许出现在排版层。
   *
   * @throws IOException 资源读不到
   */
  @Test
  void fontFamilyOnlyInTypography() throws IOException {
    for (String path : ALL) {
      if (TYPOGRAPHY.equals(path)) {
        continue;
      }
      boolean found = FONT_FAMILY.matcher(stripComments(read(path))).find();
      assertFalse(found, path + " has -fx-font-family; the font stack is maintained in typography.css");
    }
    // 排版层自己必须真的有字体栈，否则上面那条检查等于空转
    assertTrue(FONT_FAMILY.matcher(stripComments(read(TYPOGRAPHY))).find(),
        "typography.css has no -fx-font-family, the monospace font falls back to the system font");
  }

  /**
   * 字号只能取排版层声明过的档位。
   *
   * @throws IOException 资源读不到
   */
  @Test
  void fontSizeUsesDeclaredScale() throws IOException {
    Set<String> scale = new LinkedHashSet<>();
    Matcher scaleMatcher = FONT_SIZE.matcher(stripComments(read(TYPOGRAPHY)));
    while (scaleMatcher.find()) {
      scale.add(scaleMatcher.group(1));
    }
    assertFalse(scale.isEmpty(), "typography.css declares no font size scale");

    List<String> offenders = new ArrayList<>();
    for (String path : ALL) {
      if (TYPOGRAPHY.equals(path)) {
        continue;
      }
      Matcher matcher = FONT_SIZE.matcher(stripComments(read(path)));
      while (matcher.find()) {
        String size = matcher.group(1);
        if (!scale.contains(size) && !offenders.contains(path + " → " + size + "px")) {
          offenders.add(path + " → " + size + "px");
        }
      }
    }
    assertTrue(offenders.isEmpty(),
        "font size is not in the typography.css scale (add a step in the typography layer first, then use it): "
            + offenders + "; existing steps: " + scale);
  }

  /**
   * 组件层不得出现页面类：{@code base.css} 只允许 {@code f-*}。
   *
   * <p>
   * 页面类写进框架样式后，组件单独抽出时会带着一堆不存在的宿主类；这些规则的归属
   * 是 {@code pages/*.css}（见 UI_DESIGN §12 样式分层）。
   * </p>
   *
   * @throws IOException 资源读不到
   */
  @Test
  void baseCssHasNoPageClasses() throws IOException {
    Matcher pageClass = Pattern.compile("\\.fx-[a-z0-9-]+")
        .matcher(stripComments(read(BASE)));
    assertFalse(pageClass.find(),
        "base.css has page class .fx-*; page styles should go to pages/*.css (framework styles do not recognize app pages)");
  }

  /**
   * 去掉注释，避免注释里的示例值干扰判断。
   *
   * @param css 原样式
   * @return 去注释后的样式
   */
  private static String stripComments(String css) {
    return css.replaceAll("(?s)/\\*.*?\\*/", "");
  }

  /**
   * 读 classpath 资源。
   *
   * @param path 资源路径
   * @return 文本
   * @throws IOException 资源读不到
   */
  private static String read(String path) throws IOException {
    try (InputStream in = CssIntegrityTest.class.getResourceAsStream(path)) {
      assertTrue(in != null, "stylesheet resource not found: " + path);
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
