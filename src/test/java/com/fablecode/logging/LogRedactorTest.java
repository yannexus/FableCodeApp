package com.fablecode.logging;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志脱敏测试。
 */
class LogRedactorTest {

    /**
     * 键值对中的密钥、令牌与密码必须被掩码。
     */
    @Test
    void masksSensitiveKeyValues() {
        String redacted = LogRedactor.redact(
                "api_key=abcdef1234567890 token=supersecret1234 password=hunter2");

        assertFalse(redacted.contains("abcdef1234567890"));
        assertFalse(redacted.contains("supersecret1234"));
        assertFalse(redacted.contains("hunter2"));
        assertTrue(redacted.contains("api_key="));
        assertTrue(redacted.contains("****"));
    }

    /**
     * Bearer 令牌只保留认证方案名称。
     */
    @Test
    void masksBearerToken() {
        String redacted = LogRedactor.redact("Authorization: Bearer abc.def.ghi");

        assertFalse(redacted.contains("abc.def.ghi"));
        assertTrue(redacted.contains("****"));
    }

    /**
     * JSON 形式的敏感字段同样必须掩码。
     */
    @Test
    void masksJsonStyleSensitiveValues() {
        String redacted = LogRedactor.redact("{\"token\":\"supersecret1234\",\"ok\":1}");

        assertFalse(redacted.contains("supersecret1234"));
        assertTrue(redacted.contains("****"));
        assertTrue(redacted.contains("\"ok\":1"));
    }

    /**
     * 常见密钥前缀后的长串必须整体替换。
     */
    @Test
    void masksKnownSecretPrefixes() {
        assertFalse(LogRedactor.redact("sk-1234567890abcdef").contains("1234567890abcdef"));
        assertFalse(LogRedactor.redact("ghp_1234567890abcdef").contains("1234567890abcdef"));
        assertFalse(LogRedactor.redact("xoxb-1234567890abcdef").contains("1234567890abcdef"));
    }

    /**
     * 异常堆栈中的密钥同样必须脱敏。
     */
    @Test
    void masksSecretsInsideThrowableStack() {
        IllegalStateException error = new IllegalStateException("token=supersecret1234");
        String redacted = LogRedactor.redactThrowable(error);

        assertFalse(redacted.contains("supersecret1234"));
        assertTrue(redacted.contains("IllegalStateException"));
    }
}
