package com.fablecode.i18n;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
