package com.fablecode.logging;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志脱敏。
 *
 * <p>作用于「写文件」与「诊断导出」两条路径。宁可多脱敏，不得原样输出密钥、令牌、
 * Bearer 头与敏感环境变量值。</p>
 */
public final class LogRedactor {

    /** 敏感字段名 + 值：api_key / token / secret / password / authorization / cookie 等。 */
    private static final Pattern KEY_VALUE = Pattern.compile(
            "(?i)([\"']?[a-z0-9_-]*(?:api[_-]?key|apikey|token|secret|password|authorization|cookie|set-cookie|session[_-]?id|csrf)[a-z0-9_-]*[\"']?)\\s*[:=]\\s*[\"']?([^\"'\\s,;}]+)");

    /** Bearer / Basic 认证头。 */
    private static final Pattern AUTH_SCHEME = Pattern.compile(
            "(?i)((?:Bearer|Basic)\\s+)([A-Za-z0-9._+/=\\-]+)");

    /** 常见密钥前缀：sk- / ghp_ / gho_ / xoxb- 等后接长串。 */
    private static final Pattern SECRET_PREFIX = Pattern.compile(
            "(?i)\\b(sk-|ghp_|gho_|xoxb-)([A-Za-z0-9_\\-]{8,})");

    /** 独立 JWT：三段 base64url 且首段以 eyJ 开头。 */
    private static final Pattern JWT = Pattern.compile(
            "\\beyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\b");

    /** PEM 私钥块（含 RSA / EC / OPENSSH 等常见标题）。 */
    private static final Pattern PRIVATE_KEY_BLOCK = Pattern.compile(
            "-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z0-9 ]*PRIVATE KEY-----");

    /** URL 中的用户信息：保留用户名，掩掉密码。 */
    private static final Pattern URL_USERINFO = Pattern.compile(
            "(?i)([a-z][a-z0-9+.-]*://)([^\\s/@:]+):([^\\s/@]+)@");

    /** 私钥块替换标记。 */
    private static final String REDACTED_PRIVATE_KEY = "****PRIVATE_KEY****";

    /** 脱敏后的固定标记。 */
    private static final String MASK = "****";

    /** 保留前缀/后缀的长度；过短则整体替换。 */
    private static final int VISIBLE_EDGE = 4;

    /** 工具类禁止实例化。 */
    private LogRedactor() {
    }

    /**
     * 脱敏任意文本。
     *
     * @param text 原始文本
     * @return 脱敏后的文本
     */
    public static String redact(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        // 私钥块跨行且范围大，先整体替换；再处理认证头，避免 Authorization 键值规则
        // 只掩掉 "Bearer" / "Basic" 而漏掉后面的凭据。
        String result = PRIVATE_KEY_BLOCK.matcher(text).replaceAll(REDACTED_PRIVATE_KEY);
        result = replaceAuthSchemes(result);
        result = replaceSecretPrefixes(result);
        result = JWT.matcher(result).replaceAll(MASK);
        result = URL_USERINFO.matcher(result).replaceAll("$1$2:" + MASK + "@");
        result = replaceKeyValues(result);
        return result;
    }

    /**
     * 将异常堆栈脱敏为文本。
     *
     * @param thrown 异常
     * @return 脱敏后的堆栈文本
     */
    public static String redactThrowable(Throwable thrown) {
        if (thrown == null) {
            return "";
        }
        StringWriter writer = new StringWriter();
        thrown.printStackTrace(new PrintWriter(writer));
        return redact(writer.toString());
    }

    /**
     * 替换键值对中的敏感值。
     *
     * @param text 原始文本
     * @return 替换后的文本
     */
    private static String replaceKeyValues(String text) {
        Matcher matcher = KEY_VALUE.matcher(text);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(buffer,
                    Matcher.quoteReplacement(matcher.group(1) + "=" + mask(matcher.group(2))));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    /**
     * 替换 Bearer / Basic 认证凭据。
     *
     * @param text 原始文本
     * @return 替换后的文本
     */
    private static String replaceAuthSchemes(String text) {
        return AUTH_SCHEME.matcher(text).replaceAll("$1" + MASK);
    }

    /**
     * 替换常见密钥前缀后的长串。
     *
     * @param text 原始文本
     * @return 替换后的文本
     */
    private static String replaceSecretPrefixes(String text) {
        return SECRET_PREFIX.matcher(text).replaceAll(MASK);
    }

    /**
     * 对敏感值做掩码：长值保留前 4 位与后 4 位，短值整体替换。
     *
     * @param value 原始值
     * @return 掩码后的值
     */
    private static String mask(String value) {
        if (value.length() <= VISIBLE_EDGE * 2) {
            return MASK;
        }
        return value.substring(0, VISIBLE_EDGE) + MASK + value.substring(value.length() - VISIBLE_EDGE);
    }
}
