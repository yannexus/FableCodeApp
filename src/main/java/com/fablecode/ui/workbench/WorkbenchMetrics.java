package com.fablecode.ui.workbench;

/**
 * 工作台几何常量。
 *
 * <p>全部取 {@code design/ui-prototype.html} 的实测值，单位逻辑像素；100% / 125% / 150%
 * 缩放下按 DPI 由 Swing 换算，不在此处乘系数。修改前先改文档与原型（§16.6）。</p>
 */
public final class WorkbenchMetrics {

    /** 默认窗口客户区尺寸（1440 × 900）。 */
    public static final int WINDOW_WIDTH = 1440;

    /** 默认窗口客户区高度。 */
    public static final int WINDOW_HEIGHT = 900;

    /** 支持的最小客户区宽度（960）。 */
    public static final int MIN_WINDOW_WIDTH = 960;

    /** 支持的最小客户区高度（640）。 */
    public static final int MIN_WINDOW_HEIGHT = 640;

    /** 标题栏高度（FableUI 自绘标题栏以自身实测值为准，此值仅作设计目标）。 */
    public static final int TITLE_BAR_HEIGHT = 40;

    /** 状态栏高度。 */
    public static final int STATUS_BAR_HEIGHT = 24;

    /** 左右活动栏宽度。 */
    public static final int ACTIVITY_BAR_WIDTH = 48;

    /** 活动栏按钮点击区尺寸。 */
    public static final int ACTIVITY_BUTTON_SIZE = 36;

    /** 活动栏图标尺寸。 */
    public static final int ACTIVITY_ICON_SIZE = 20;

    /** 活动栏选中指示条宽度。 */
    public static final int ACTIVITY_INDICATOR_WIDTH = 2;

    /** 左内容面板默认宽度。 */
    public static final int LEFT_PANEL_WIDTH = 256;

    /** 左内容面板最小宽度。 */
    public static final int LEFT_PANEL_MIN_WIDTH = 220;

    /** 左内容面板最大宽度。 */
    public static final int LEFT_PANEL_MAX_WIDTH = 360;

    /** 右内容面板默认宽度。 */
    public static final int RIGHT_PANEL_WIDTH = 288;

    /** 右内容面板最小宽度。 */
    public static final int RIGHT_PANEL_MIN_WIDTH = 240;

    /** 右内容面板最大宽度。 */
    public static final int RIGHT_PANEL_MAX_WIDTH = 400;

    /** 面板头高度。 */
    public static final int PANEL_HEAD_HEIGHT = 40;

    /** 面板头左侧内边距。 */
    public static final int PANEL_HEAD_PADDING_LEFT = 12;

    /** 面板头右侧内边距。 */
    public static final int PANEL_HEAD_PADDING_RIGHT = 8;

    /** 分支条高度。 */
    public static final int BRANCH_BAR_HEIGHT = 32;

    /** 树/列表行高。 */
    public static final int ROW_HEIGHT = 28;

    /** 工具按钮尺寸（面板头内）。 */
    public static final int TOOL_BUTTON_SIZE = 28;

    /** 面板头/树节点图标尺寸。 */
    public static final int SMALL_ICON_SIZE = 16;

    /** 树展开箭头图标尺寸。 */
    public static final int TREE_CHEVRON_SIZE = 13;

    /** 树每层缩进。 */
    public static final int TREE_INDENT = 14;

    /** 树首个层级左侧留白。 */
    public static final int TREE_ROOT_PADDING = 6;

    /** 消息与输入器的最大内容宽度。 */
    public static final int MESSAGE_COLUMN_WIDTH = 840;

    /** 中央区左右留白（小窗口降到 16）。 */
    public static final int CENTER_PADDING = 24;

    /** 输入器最小高度。 */
    public static final int COMPOSER_MIN_HEIGHT = 52;

    /** 输入器最大高度（超过后内部滚动）。 */
    public static final int COMPOSER_MAX_HEIGHT = 200;

    /** 辅助抽屉默认高度。 */
    public static final int DRAWER_HEIGHT = 200;

    /** 分支浮层宽度。 */
    public static final int BRANCH_POPOVER_WIDTH = 360;

    /** 通用圆角。 */
    public static final int RADIUS = 6;

    /** 输入类圆角。 */
    public static final int RADIUS_INPUT = 8;

    /** 工具类禁止实例化。 */
    private WorkbenchMetrics() {
    }
}
