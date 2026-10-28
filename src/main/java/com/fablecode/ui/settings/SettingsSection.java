package com.fablecode.ui.settings;

import com.fablecode.i18n.I18nKeys;

/**
 * 设置页分区（{@code design/ui-prototype.html} 的 {@code .settings-nav .nav-item}）。
 *
 * <p>顺序即原型顺序，{@link SettingsNav} 直接按枚举序生成导航项，
 * 避免「枚举加了、导航忘了加」这类漏项。</p>
 */
public enum SettingsSection {

    /** Agent 配置：路径、只读横幅、表格、编辑弹窗。 */
    AGENTS(I18nKeys.UI_SETTINGS_NAV_AGENTS),

    /** 日志设置：级别、协议记录、轮转、目录。 */
    LOGGING(I18nKeys.UI_SETTINGS_NAV_LOGGING),

    /** 关于：版本、运行时、许可。 */
    ABOUT(I18nKeys.UI_SETTINGS_NAV_ABOUT);

    /** 导航项文案 key。 */
    private final String labelKey;

    /**
     * 绑定文案 key。
     *
     * @param labelKey 文案 key
     */
    SettingsSection(String labelKey) {
        this.labelKey = labelKey;
    }

    /**
     * 导航项文案 key。
     *
     * @return 文案 key
     */
    public String labelKey() {
        return labelKey;
    }
}
