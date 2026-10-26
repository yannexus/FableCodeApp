package com.fablecode.i18n;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.ResourceBundle;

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
    void everyDeclaredKeyExistsInBundles() throws IllegalAccessException {
        ResourceBundle english = ResourceBundle.getBundle("i18n.messages", Locale.US);
        ResourceBundle base = ResourceBundle.getBundle("i18n.messages", Locale.ROOT);
        for (Field field : I18nKeys.class.getDeclaredFields()) {
            if (field.getType() != String.class || !Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            String key = (String) field.get(null);
            assertTrue(english.containsKey(key), () -> "Missing en-US message: " + key);
            assertTrue(base.containsKey(key), () -> "Missing base message: " + key);
        }
    }
}
