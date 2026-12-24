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
     * Basic 认证、Cookie、JWT、私钥块和 URL 密码都要脱敏。
     */
    @Test
    void masksAdditionalCredentialFormats() {
        String basic = LogRedactor.redact("Authorization: Basic dXNlcjpwYXNz");
        assertFalse(basic.contains("dXNlcjpwYXNz"), basic);

        String cookie = LogRedactor.redact("Cookie: sessionid=abc123456789; theme=dark");
        assertFalse(cookie.contains("abc123456789"), cookie);

        String jwt = LogRedactor.redact(
                "token eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.abcdefghijklmnop");
        assertFalse(jwt.contains("eyJhbGciOiJIUzI1NiJ9"), jwt);

        String pem = LogRedactor.redact(
                "-----BEGIN RSA PRIVATE KEY-----\nMIIEowIBAAKCAQEA1234567890\n-----END RSA PRIVATE KEY-----");
        assertFalse(pem.contains("MIIEowIBAAKCAQEA1234567890"), pem);
        assertTrue(pem.contains("PRIVATE_KEY"), pem);

        String url = LogRedactor.redact("https://alice:s3cr3tPass@example.com/repo.git");
        assertFalse(url.contains("s3cr3tPass"), url);
        assertTrue(url.contains("alice:"), url);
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
