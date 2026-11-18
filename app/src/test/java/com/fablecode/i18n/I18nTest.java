package com.fablecode.i18n;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 国际化门面与英文资源加载测试。
 */
class I18nTest {

    /**
     * 已知 key 返回英文文案。
     */
    @Test
    void returnsConfiguredMessage() {
        assertEquals("FableCode", I18n.get(I18nKeys.APP_NAME));
    }

    /**
     * 占位符按 MessageFormat 规则渲染。
     */
    @Test
    void formatsArguments() {
        assertEquals("ACP connection initialized (protocol 1).",
                I18n.get(I18nKeys.ACP_STATUS_INITIALIZED, 1));
    }

    /**
     * 缺失 key 返回 key 本身，避免空白按钮或 !key!。
     */
    @Test
    void missingKeyFallsBackToKey() {
        assertEquals("acp.missing.key", I18n.get("acp.missing.key"));
    }

    /**
     * 所有声明的 key 都必须在英文 bundle 与基础 bundle 中存在，避免发布后出现空文案。
     */
    @Test
    void everyDeclaredKeyExistsInBundles() throws IllegalAccessException, IOException {
        Properties base = load("messages.properties");
        Properties english = load("messages_en.properties");
        for (Field field : I18nKeys.class.getDeclaredFields()) {
            if (field.getType() != String.class || !Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            String key = (String) field.get(null);
            assertTrue(english.containsKey(key), () -> "Missing en-US message: " + key);
            assertTrue(base.containsKey(key), () -> "Missing base message: " + key);
        }
    }

    /**
     * 两份资源必须一一对应：不能只靠 ResourceBundle 的父级兜底掩盖英文缺失。
     */
    @Test
    void englishAndBaseBundlesHaveTheSameKeys() throws IOException {
        Properties base = load("messages.properties");
        Properties english = load("messages_en.properties");
        TreeSet<String> baseKeys = new TreeSet<>(base.stringPropertyNames());
        TreeSet<String> englishKeys = new TreeSet<>(english.stringPropertyNames());
        assertEquals(baseKeys, englishKeys, "messages_en.properties and messages.properties key sets are inconsistent");
    }

    /**
     * 读取原始 properties（不经 ResourceBundle 父级兜底）。
     *
     * @param name 文件名
     * @return 资源
     */
    private static Properties load(String name) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = I18nTest.class.getResourceAsStream("/i18n/" + name)) {
            assertTrue(in != null, () -> "Missing resource: " + name);
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return properties;
    }
}
