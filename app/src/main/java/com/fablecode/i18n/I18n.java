package com.fablecode.i18n;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * 应用国际化门面。
 *
 * <p>首期固定 en-US，读取 UTF-8 的 {@code i18n/messages_en.properties}。缺失 key 时返回
 * key 本身并记录 WARN，禁止返回空白或 {@code !key!}。</p>
 *
 * <p>Agent 返回的文本、代码、命令、路径、分支名与协议字段一律不翻译。</p>
 */
public final class I18n {

    /** ResourceBundle 基名（位于 {@code app/src/main/resources/i18n/}）。 */
    private static final String BUNDLE_NAME = "i18n.messages";

    /** 首期默认 locale。 */
    private static final Locale DEFAULT_LOCALE = Locale.US;

    /** 已加载的文案资源；首期不提供运行时语言切换。 */
    private static final ResourceBundle BUNDLE =
            ResourceBundle.getBundle(BUNDLE_NAME, DEFAULT_LOCALE);

    /** 工具类禁止实例化。 */
    private I18n() {
    }

    /**
     * 获取文案并按需格式化占位符。
     *
     * @param key  message key，必须来自 {@link I18nKeys}
     * @param args {@link MessageFormat} 占位符参数，可为空
     * @return 本地化文本；缺失 key 时返回 key 本身
     */
    public static String get(String key, Object... args) {
        String pattern;
        try {
            pattern = BUNDLE.getString(key);
        } catch (MissingResourceException e) {
            AppLog.warn(LogChannel.APP, "i18n_missing_key key={0}", key);
            return key;
        }
        if (args == null || args.length == 0) {
            return pattern;
        }
        return MessageFormat.format(pattern, args);
    }
}
