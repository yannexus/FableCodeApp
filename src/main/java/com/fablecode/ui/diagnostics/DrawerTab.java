package com.fablecode.ui.diagnostics;

import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.IconName;

/**
 * 辅助抽屉的页签。
 *
 * <p>顺序即原型 {@code .drawer-head} 的顺序：Activity → Output → Logs。图标沿用 Lucide
 * 语义（时钟 / 终端 / 卷轴），不各造一套。</p>
 */
public enum DrawerTab {

    /** 工具活动列表：与对话流内的工具行共用同一事件模型。 */
    ACTIVITY(IconName.CLOCK, I18nKeys.UI_ACTIVITY_TITLE),

    /** Agent stderr 的脱敏内存视图（不含 ACP 协议原文）。 */
    OUTPUT(IconName.TERMINAL, I18nKeys.UI_OUTPUT_TITLE),

    /** 应用日志：内存环形缓冲的增量视图。 */
    LOGS(IconName.SCROLL, I18nKeys.UI_LOG_TITLE);

    /** 页签图标。 */
    private final IconName icon;

    /** 页签文案 message key。 */
    private final String labelKey;

    /**
     * 绑定图标与文案 key。
     *
     * @param icon     图标
     * @param labelKey 文案 key
     */
    DrawerTab(IconName icon, String labelKey) {
        this.icon = icon;
        this.labelKey = labelKey;
    }

    /**
     * 页签图标。
     *
     * @return 图标名
     */
    public IconName icon() {
        return icon;
    }

    /**
     * 页签文案 key。
     *
     * @return message key
     */
    public String labelKey() {
        return labelKey;
    }
}
