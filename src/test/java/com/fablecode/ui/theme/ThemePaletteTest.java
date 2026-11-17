package com.fablecode.ui.theme;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 配色守卫：主题 token 必须与原型（`design/ui-prototype.html`）一致。
 *
 * <p>
 * <b>为什么要有这个测试</b>：JavaFX 迁移时把旧 FableUI 的 `theme.css` 整包搬了过来，
 * 全站配色变成蓝色主色 `#2B77C4` + 另一套灰阶（`#17181A` / `#26282B` / `#E5EAF3`），
 * 与原型完全对不上，而且没有任何一处会报错——只能靠人眼在截图里发现。
 * 这里把原型的关键取值钉死，并禁止旧配色回流。
 * </p>
 *
 * <p>
 * 取值出处：`design/prototype/css/design-01-tokens.css` 的 `:root`（canvas / surface / raised / sunken /
 * border / text / accent / 三个语义色），以及各组件文件里的字面量（`.btn-primary:active` 等）。
 * 改配色时请连这个测试一起改，并且先改原型——顺序反了就会「代码对、设计错」。
 * </p>
 */
class ThemePaletteTest {

    /** token 文件（明暗共用）。 */
    private static final String TOKENS = "/com/fablecode/ui/theme/tokens.css";

    /** 深色主题（原型唯一的一套）。 */
    private static final String THEME_DARK = "/com/fablecode/ui/theme/theme-dark.css";

    /** 结构性样式：只允许引用 token，不允许出现色值。 */
    private static final String BASE = "/com/fablecode/ui/theme/base.css";

    /** 页面级样式（fx-app.css 拆分后的六个文件）：同样只允许引用 token。 */
    private static final List<String> PAGES = List.of(
            "/com/fablecode/ui/pages/shell.css",
            "/com/fablecode/ui/pages/conversation.css",
            "/com/fablecode/ui/pages/file.css",
            "/com/fablecode/ui/pages/panels.css",
            "/com/fablecode/ui/pages/settings.css",
            "/com/fablecode/ui/pages/drawer.css",
      "/com/fablecode/ui/pages/interactions.css");

    /** 从 CSS 里抓 `-fx-fablecode-name: value;` 的声明。 */
    private static final Pattern DECLARATION =
            Pattern.compile("(-fx-fablecode-[a-z0-9-]+)\\s*:\\s*([^;]+);");

    /**
     * 深色主题的取值与原型一致。
     *
     * @throws IOException 资源读不到
     */
    @Test
    void darkThemeMatchesPrototype() throws IOException {
        // 先 tokens 后主题：模拟层叠，后者覆盖前者
        Map<String, String> tokens = new LinkedHashMap<>(parse(TOKENS));
        tokens.putAll(parse(THEME_DARK));

        // 背景四档 = 原型 --canvas / --surface / --raised / --sunken
        assertToken(tokens, "window-background", "#17181C");
        assertToken(tokens, "title-background", "#1C1D22");
        assertToken(tokens, "control-background", "#1C1D22");
        assertToken(tokens, "fill", "#23252C");
        assertToken(tokens, "sunken", "#121317");

        // 边框两档 = 原型 --border / --border-strong
        assertToken(tokens, "border", "#2A2C33");
        assertToken(tokens, "border-hover", "#3A3D47");
        assertToken(tokens, "border-strong", "#3A3D47");

        // 语义角色的浅底与描边 = 原型 --warning-faint / --danger-faint / --*-border
        assertToken(tokens, "warning-soft", "rgba(217,169,78,0.12)");
        assertToken(tokens, "warning-faint", "rgba(217,169,78,0.06)");
        assertToken(tokens, "warning-border", "rgba(217,169,78,0.32)");
        assertToken(tokens, "danger-soft", "rgba(228,106,106,0.12)");
        assertToken(tokens, "danger-faint", "rgba(228,106,106,0.06)");
        assertToken(tokens, "danger-border", "rgba(228,106,106,0.32)");
        // 危险实心按钮：与主按钮同样的实心结构，只换色
        assertToken(tokens, "color-danger", "#E46A6A");
        assertToken(tokens, "color-danger-hover", "#EE8585");
        assertToken(tokens, "color-danger-pressed", "#C95656");

        // 语法高亮是独立调色板，不引用语义色（原型 .tok-*）
        assertToken(tokens, "syntax-keyword", "#C6A0FF");
        assertToken(tokens, "syntax-string", "#A9D98A");
        assertToken(tokens, "syntax-number", "#E8A07A");
        assertToken(tokens, "syntax-comment", "#707786");
        assertToken(tokens, "syntax-plain", "#D3D6DE");

        // 文字 = 原型 --text / --text-2 / --text-3
        assertToken(tokens, "text-primary", "#E6E7EA");
        assertToken(tokens, "text-secondary", "#A2A6B0");
        assertToken(tokens, "text-placeholder", "#71757F");

        // 主色与语义色 = 原型 --accent / --success / --warning / --danger
        assertToken(tokens, "color-primary", "#7B7FF6");
        assertToken(tokens, "color-success", "#4CC38A");
        assertToken(tokens, "color-warning", "#D9A94E");
        assertToken(tokens, "accent-soft", "rgba(123,127,246,0.14)");
        assertToken(tokens, "accent-text", "#B9BCFF");
    }

    /**
     * 旧框架的配色不许回流。
     *
     * <p>
     * 这条比上一条更重要：上一轮的错不是「值写错了」，而是「整包搬了另一套配色」。
     * 只要这些颜色还出现，就说明又有人从旧项目里复制了一版样式。
     * </p>
     *
     * @throws IOException 资源读不到
     */
    @Test
    void oldFrameworkPaletteIsGone() throws IOException {
        List<String> banned = List.of(
                "#2B77C4", // 旧主色（蓝）
                "#4C8F28", // 旧成功色
                "#C9861E", // 旧警示色
                "#D9453F", // 旧危险色 / 旧关闭按钮
                "#17181A", // 旧窗口底色
                "#26282B", // 旧标题栏底色
                "#1F2123", // 旧控件底色
                "#E5EAF3", // 旧主文字
                "#A3A6AD", // 旧次要文字
                "#8D9095", // 旧占位文字
                "#4C4D4F" // 旧边框
        );
        for (String path : allCss()) {
            // 注释里可以写「旧配色是 #2B77C4」这类说明，注释不会上色，不参与判断
            String css = stripComments(read(path)).toUpperCase();
            for (String color : banned) {
                assertFalse(css.contains(color), path + " 里仍有旧 FableUI 配色 " + color);
            }
        }
    }

    /**
     * 结构性样式里不许出现色值字面量。
     *
     * <p>
     * base.css 一旦写了色值，换主题就漏一块——这正是颜色必须走 token 的原因。
     * 允许 `#` 出现在注释里，所以只检查声明右侧。
     * </p>
     *
     * @throws IOException 资源读不到
     */
    @Test
    void baseHasNoColorLiterals() throws IOException {
        Pattern colorLiteral = Pattern.compile(":\\s*[^;]*(#[0-9a-fA-F]{3,8}|rgba?\\()");
        for (String path : allCss()) {
            String css = stripComments(read(path));
            Matcher matcher = colorLiteral.matcher(css);
            boolean found = matcher.find();
            String evidence = found ? matcher.group().trim() : "";
            assertFalse(found, path + " 出现了色值字面量：" + evidence);
        }
    }

    /**
     * 需要检查色值字面量的样式表（组件层 + 页面层）。
     *
     * @return 样式表路径
     */
    private static List<String> allCss() {
        List<String> all = new java.util.ArrayList<>();
        all.add(BASE);
        all.addAll(PAGES);
        return all;
    }

    /**
     * 断言某个 token 的取值。
     *
     * @param tokens 全部 token
     * @param name   token 名（不含 {@code -fx-fablecode-} 前缀）
     * @param expect 期望值（十六进制统一大写、rgba 去空格后比较）
     */
    private static void assertToken(Map<String, String> tokens, String name, String expect) {
        String key = "-fx-fablecode-" + name;
        String actual = tokens.get(key);
        assertTrue(actual != null, "缺少 token " + key);
        assertEquals(normalize(expect), normalize(actual), key + " 与原型取值不一致");
    }

    /**
     * 归一化：去空格、十六进制转大写。
     *
     * @param value 原值
     * @return 归一化后的值
     */
    private static String normalize(String value) {
        return value.trim().replace(" ", "").toUpperCase();
    }

    /**
     * 解析 CSS 里的 token 声明。
     *
     * @param path 资源路径
     * @return token 名 → 值
     * @throws IOException 资源读不到
     */
    private static Map<String, String> parse(String path) throws IOException {
        String css = stripComments(read(path));
        Map<String, String> result = new LinkedHashMap<>();
        Matcher matcher = DECLARATION.matcher(css);
        while (matcher.find()) {
            result.put(matcher.group(1), matcher.group(2).trim());
        }
        return result;
    }

    /**
     * 去掉注释，避免注释里的示例色值干扰判断。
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
        try (InputStream in = ThemePaletteTest.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("找不到资源 " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
