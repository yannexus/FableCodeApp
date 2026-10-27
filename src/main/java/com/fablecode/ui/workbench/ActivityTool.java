package com.fablecode.ui.workbench;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

/**
 * 活动栏工具项。
 *
 * <p>左右活动栏各维护一组工具项；{@link Group#BOTTOM} 的项固定在活动栏底部
 * （当前只有 Settings）。文案与可访问名称全部走 {@link I18n}，不硬编码。</p>
 */
public enum ActivityTool {

    /** 左侧：工作区文件树。 */
    WORKSPACE(Group.TOP, IconName.FOLDER, I18nKeys.UI_ACTIVITY_WORKSPACE),

    /** 左侧：Agent 会话列表。 */
    SESSIONS(Group.TOP, IconName.MESSAGE, I18nKeys.UI_ACTIVITY_AGENT),

    /** 左侧底部：设置入口。 */
    SETTINGS(Group.BOTTOM, IconName.SETTINGS, I18nKeys.UI_ACTIVITY_SETTINGS),

    /** 右侧：源码管理（Git）。 */
    SOURCE_CONTROL(Group.TOP, IconName.GIT, I18nKeys.UI_ACTIVITY_GIT);

    /**
     * 工具项在活动栏中的分组。
     */
    public enum Group {
        /** 顶部主分组。 */
        TOP,
        /** 底部固定分组。 */
        BOTTOM
    }

    /** 所属分组。 */
    private final Group group;

    /** 图标名。 */
    private final IconName icon;

    /** 文案 key（同时用于 tooltip 与可访问名称）。 */
    private final String labelKey;

    /**
     * 创建工具项。
     *
     * @param group    分组
     * @param icon     图标名
     * @param labelKey 文案 key
     */
    ActivityTool(Group group, IconName icon, String labelKey) {
        this.group = group;
        this.icon = icon;
        this.labelKey = labelKey;
    }

    /**
     * 取分组。
     *
     * @return 分组
     */
    public Group group() {
        return group;
    }

    /**
     * 取图标名。
     *
     * @return 图标名
     */
    public IconName icon() {
        return icon;
    }

    /**
     * 取本地化文案。
     *
     * @return 本地化文案
     */
    public String label() {
        return I18n.get(labelKey);
    }
}
