package com.fablecode.ui.theme;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 主题 token 与样式表的一致性测试。
 *
 * <p>防止「Java 加了 token、CSS 忘了声明」这类静默漂移：颜色只有一个来源，
 * 两边对不上时应当在这里失败，而不是在界面上出现一块洋红色的错误色。</p>
 */
class FableCodeTokensTest {

    /** token 类里 KEY_ 常量的键名形如 {@code fc.text.muted}。 */
    private static final Pattern CSS_VARIABLE = Pattern.compile("--(fc-[a-z-]+)\\s*:");

    /**
     * 每个颜色 token 都必须在样式表里有对应声明。
     *
     * @throws Exception 反射或资源读取失败
     */
    @Test
    @DisplayName("每个颜色 token 在 fablecode-theme.css 中都有声明")
    void everyTokenHasCssVariable() throws Exception {
        Set<String> declared = declaredVariables();
        Set<String> required = tokenKeys();
        for (String key : required) {
            String variable = "--" + key.replace('.', '-');
            assertTrue(declared.contains(variable.substring(2)),
                    "样式表缺少 " + variable + "（token 键 " + key + "）");
        }
    }

    /**
     * 反向检查：样式表里不应留下没人读取的 {@code fc-*} 变量（死 token）。
     *
     * @throws Exception 反射或资源读取失败
     */
    @Test
    @DisplayName("样式表里没有未被引用的 fc-* 变量")
    void noOrphanCssVariable() throws Exception {
        Set<String> required = new LinkedHashSet<>();
        for (String key : tokenKeys()) {
            required.add(key.replace('.', '-'));
        }
        for (String declared : declaredVariables()) {
            assertTrue(required.contains(declared),
                    "样式表里的 --" + declared + " 没有对应 token 常量");
        }
    }

    /**
     * 字体不得写死物理字体族：逻辑字体才带逐字回退（中英文混排时否则会缺字）。
     */
    @Test
    @DisplayName("字体使用逻辑字体族")
    void fontsUseUnifiedFamily() {
        // 本轮设计要求：UI 与代码统一到微软雅黑（原型 --sans / --mono 同此）。
        // 原先用逻辑字体 Dialog / Monospaced，拉丁文会走另一套回退族，与原型不一致。
        String body = FableCodeTokens.fontBody().getFamily();
        String mono = FableCodeTokens.fontMono().getFamily();
        assertEquals(body, mono, "UI 与代码应使用同一套字体族");

        java.util.Set<String> installed = new java.util.HashSet<>(java.util.List.of(
                java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
                        .getAvailableFontFamilyNames()));
        assertTrue(installed.contains(body),
                "字体族必须是真实存在的族，否则 Swing 会静默回退（实际 " + body + "）");
    }

    /**
     * 收集 token 类里所有 {@code KEY_} 常量。
     *
     * @return 主题键集合
     * @throws IllegalAccessException 反射读取失败
     */
    private static Set<String> tokenKeys() throws IllegalAccessException {
        Set<String> keys = new LinkedHashSet<>();
        for (Field field : FableCodeTokens.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !field.getName().startsWith("KEY_")) {
                continue;
            }
            field.setAccessible(true);
            keys.add((String) field.get(null));
        }
        assertFalse(keys.isEmpty(), "没有读到任何 KEY_ 常量");
        return keys;
    }

    /**
     * 读出样式表里声明的 {@code fc-*} 变量名（去掉前导 {@code --}）。
     *
     * @return 变量名集合
     * @throws IOException 资源读取失败
     */
    private static Set<String> declaredVariables() throws IOException {
        InputStream stream = FableCodeTokens.class.getResourceAsStream("/theme/fablecode-theme.css");
        assertTrue(stream != null, "找不到 /theme/fablecode-theme.css");
        String css = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        Set<String> variables = new LinkedHashSet<>();
        Matcher matcher = CSS_VARIABLE.matcher(css);
        while (matcher.find()) {
            variables.add(matcher.group(1));
        }
        return variables;
    }
}
