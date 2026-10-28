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

    /** 抽屉头部（标签栏）高度。 */
    public static final int DRAWER_HEAD_HEIGHT = 32;

    /** 抽屉标签左右内边距。 */
    public static final int DRAWER_TAB_PADDING = 10;

    /** 抽屉标签图标与文字间距。 */
    public static final int DRAWER_TAB_GAP = 6;

    /** 抽屉标签图标尺寸。 */
    public static final int DRAWER_TAB_ICON_SIZE = 14;

    /** 抽屉内容左右内边距。 */
    public static final int DRAWER_PADDING_X = 12;

    /** 抽屉内工具条高度（日志过滤条 / Output 说明条）。 */
    public static final int DRAWER_TOOLBAR_HEIGHT = 32;

    /** 活动行高度（原型 .act-line）。 */
    public static final int ACTIVITY_ROW_HEIGHT = 28;

    /** 活动行时间列宽。 */
    public static final int ACTIVITY_TIME_WIDTH = 78;

    /** 活动行状态图标尺寸（区别于左侧活动栏的 ACTIVITY_ICON_SIZE）。 */
    public static final int ACTIVITY_STATUS_ICON_SIZE = 13;

    /** 活动行工具名最小宽度。 */
    public static final int ACTIVITY_TOOL_MIN_WIDTH = 52;

    /** 日志行垂直内边距（原型 2）。 */
    public static final int LOG_ROW_PADDING_Y = 2;

    /** 日志时间列宽。 */
    public static final int LOG_TIME_WIDTH = 82;

    /** 日志级别列宽。 */
    public static final int LOG_LEVEL_WIDTH = 44;

    /** 日志通道列宽。 */
    public static final int LOG_CHANNEL_WIDTH = 68;

    /** 日志列间距。 */
    public static final int LOG_COLUMN_GAP = 8;

    /** 日志视图最多渲染的行数（原型 "2,000 lines"）。 */
    public static final int LOG_VIEW_CAPACITY = 2000;

    /** 分支浮层宽度。 */
    public static final int BRANCH_POPOVER_WIDTH = 360;

    /** 审批块左侧强调竖条宽度（原型 border-left 3px）。 */
    public static final int APPROVAL_ACCENT_WIDTH = 3;

    /** 审批块头部内边距：上 12 / 左右 14 / 下 8。 */
    public static final int APPROVAL_HEAD_PADDING_TOP = 12;

    /** 审批块头部左右内边距。 */
    public static final int APPROVAL_HEAD_PADDING_X = 14;

    /** 审批块头部下内边距。 */
    public static final int APPROVAL_HEAD_PADDING_BOTTOM = 8;

    /** 审批块头部图标与文字的间距。 */
    public static final int APPROVAL_HEAD_GAP = 10;

    /** 审批块头部图标底座尺寸（原型 26）。 */
    public static final int APPROVAL_ICON_BOX = 26;

    /** 审批块头部图标尺寸（原型 15）。 */
    public static final int APPROVAL_ICON_SIZE = 15;

    /** 审批块详情区最大高度（超出在块内滚动，操作行保持可见）。 */
    public static final int APPROVAL_BODY_MAX_HEIGHT = 240;

    /** 审批块详情区下内边距。 */
    public static final int APPROVAL_BODY_PADDING_BOTTOM = 4;

    /** 审批块操作行的上下内边距。 */
    public static final int APPROVAL_FOOT_PADDING_Y = 10;

    /** 审批块操作行的按钮间距。 */
    public static final int APPROVAL_FOOT_GAP = 6;

    /** 审批块操作行按钮高度。 */
    public static final int APPROVAL_BUTTON_HEIGHT = 30;

    /** 键值行的键列宽度（原型 92）。 */
    public static final int APPROVAL_KEY_WIDTH = 92;

    /** 键值行的键值间距。 */
    public static final int APPROVAL_KV_GAP = 10;

    /** 键值行上下内边距。 */
    public static final int APPROVAL_KV_PADDING_Y = 6;

    /** 小节标题上方间距（原型 16）。 */
    public static final int APPROVAL_SECTION_TOP = 16;

    /** 小节标题下方间距（原型 8）。 */
    public static final int APPROVAL_SECTION_BOTTOM = 8;

    /** 请求原文框上方间距（原型 10）。 */
    public static final int APPROVAL_COMMAND_TOP = 10;

    /** 请求原文框内边距：上下 10 / 左右 12。 */
    public static final int APPROVAL_COMMAND_PADDING_Y = 10;

    /** 请求原文框左右内边距。 */
    public static final int APPROVAL_COMMAND_PADDING_X = 12;

    /** 请求原文最多展示的行数（超出在框内滚动，避免一条命令撑满详情区）。 */
    public static final int APPROVAL_COMMAND_MAX_ROWS = 6;

    /** 说明条上方间距（原型 12）。 */
    public static final int APPROVAL_NOTE_TOP = 12;

    /** 说明条内边距：上下 9 / 左右 10。 */
    public static final int APPROVAL_NOTE_PADDING_Y = 9;

    /** 说明条左右内边距。 */
    public static final int APPROVAL_NOTE_PADDING_X = 10;

    /** 说明条图标与文字间距。 */
    public static final int APPROVAL_NOTE_GAP = 8;

    /** 说明条图标尺寸（原型 14）。 */
    public static final int APPROVAL_NOTE_ICON_SIZE = 14;

    /** 待处理计数胶囊高度（原型 20）。 */
    public static final int APPROVAL_CHIP_HEIGHT = 20;

    /** 待处理计数胶囊左右内边距。 */
    public static final int APPROVAL_CHIP_PADDING_X = 7;

    /** 结果行内边距：上下 10 / 左右 12。 */
    public static final int APPROVAL_RESULT_PADDING_Y = 10;

    /** 结果行左右内边距。 */
    public static final int APPROVAL_RESULT_PADDING_X = 12;

    /** 结果行图标与文字间距。 */
    public static final int APPROVAL_RESULT_GAP = 10;

    /** 结果行图标底座尺寸（原型 22）。 */
    public static final int APPROVAL_RESULT_ICON_BOX = 22;

    /** 结果行图标尺寸（原型 14）。 */
    public static final int APPROVAL_RESULT_ICON_SIZE = 14;

    /** 对话消息块之间的垂直间距（原型 {@code .thread} 的 gap）。 */
    public static final int MESSAGE_GAP = 24;

    /** 消息角色行与正文之间的间距（原型 {@code .msg} 的 gap）。 */
    public static final int MESSAGE_HEAD_GAP = 8;

    /** 消息列上下留白（原型 {@code .thread} 的 padding 24 / 8）。 */
    public static final int THREAD_PADDING_TOP = 24;

    /** 消息列底部留白。 */
    public static final int THREAD_PADDING_BOTTOM = 8;

    /** 聊天正文行高倍数（原型 line-height 1.5）。 */
    public static final double BODY_LINE_HEIGHT = 1.5;

    /** 段落之间的间距（原型 {@code .msg-body p} 的 margin-bottom 10）。 */
    public static final int PARAGRAPH_GAP = 10;

    /** 用户消息气泡的内边距（原型 10 × 12）。 */
    public static final int USER_BUBBLE_PADDING_Y = 10;

    /** 用户消息气泡左右内边距。 */
    public static final int USER_BUBBLE_PADDING_X = 12;

    /** 工具活动行高度（原型 {@code .tool-line}）。 */
    public static final int TOOL_ROW_HEIGHT = 34;

    /** 工具活动行图标尺寸。 */
    public static final int TOOL_ROW_ICON_SIZE = 14;

    /** 工具详情区左右缩进（原型 {@code .tool-detail} 的 padding-left 24）。 */
    public static final int TOOL_DETAIL_INDENT = 24;

    /** 代码块头部高度（原型 {@code .code-head}）。 */
    public static final int CODE_HEAD_HEIGHT = 32;

    /** 代码块左右内边距（原型 {@code .code-block pre} 的 12 / 14）。 */
    public static final int CODE_PADDING_Y = 12;

    /** 代码块水平内边距。 */
    public static final int CODE_PADDING_X = 14;

    /** 代码块行距倍数（原型 line-height 1.45）。 */
    public static final double CODE_LINE_HEIGHT = 1.45;

    /** 设置页：左侧分类导航宽度（原型 {@code .settings-nav} 200）。 */
    public static final int SETTINGS_NAV_WIDTH = 200;

    /** 设置页：导航内边距（原型 padding 16 8）。 */
    public static final int SETTINGS_NAV_PADDING_Y = 16;

    /** 设置页：导航左右内边距。 */
    public static final int SETTINGS_NAV_PADDING_X = 8;

    /** 设置页：导航项高度（原型 30）。 */
    public static final int SETTINGS_NAV_ITEM_HEIGHT = 30;

    /** 设置页：导航项左右内边距。 */
    public static final int SETTINGS_NAV_ITEM_PADDING = 10;

    /** 设置页：内容列最大宽度（原型 {@code .settings-inner} 840）。 */
    public static final int SETTINGS_CONTENT_WIDTH = 840;

    /** 设置页：内容区内边距（原型 24）。 */
    public static final int SETTINGS_CONTENT_PADDING = 24;

    /** 设置页：页面标题下方描述的行距倍数（原型 line-height 1.55）。 */
    public static final double SETTINGS_DESC_LINE_HEIGHT = 1.55;

    /** 设置页：配置路径行上方间距（原型 margin-top 16）。 */
    public static final int SETTINGS_CONFIG_TOP = 16;

    /** 设置页：配置路径行内边距（原型 9 10）。 */
    public static final int SETTINGS_CONFIG_PADDING_Y = 9;

    /** 设置页：配置路径行左右内边距。 */
    public static final int SETTINGS_CONFIG_PADDING_X = 10;

    /** 设置页：只读横幅上方间距（原型 margin-top 10）。 */
    public static final int SETTINGS_BANNER_TOP = 10;

    /** 设置页：只读横幅内边距（原型 8 10）。 */
    public static final int SETTINGS_BANNER_PADDING_Y = 8;

    /** 设置页：只读横幅左右内边距。 */
    public static final int SETTINGS_BANNER_PADDING_X = 10;

    /** 设置页：表格上方间距（原型 margin-top 16）。 */
    public static final int SETTINGS_TABLE_TOP = 16;

    /** 设置页：表格行高（原型 td padding 9 → 约 34）。 */
    public static final int SETTINGS_TABLE_ROW_HEIGHT = 34;

    /** 设置页：表格表头高度（原型 th padding 8 → 约 32）。 */
    public static final int SETTINGS_TABLE_HEADER_HEIGHT = 32;

    /** 设置页：表格单元格左右内边距（原型 10）。 */
    public static final int SETTINGS_TABLE_CELL_PADDING = 10;

    /** 设置页：工具栏上方间距（原型 margin-top 12）。 */
    public static final int SETTINGS_TOOLBAR_TOP = 12;

    /** 设置页：工具栏按钮间距（原型 gap 6）。 */
    public static final int SETTINGS_TOOLBAR_GAP = 6;

    /** 设置页：保存区上方间距（原型 margin-top 16）。 */
    public static final int SETTINGS_FOOT_TOP = 16;

    /** 设置页：保存区上内边距（原型 padding-top 14）。 */
    public static final int SETTINGS_FOOT_PADDING_TOP = 14;

    /** 设置页：分区上方间距（原型 {@code .settings-section} margin-top 22）。 */
    public static final int SETTINGS_SECTION_TOP = 22;

    /** 设置页：分区标题下方间距（原型 padding-bottom 6）。 */
    public static final int SETTINGS_SECTION_TITLE_BOTTOM = 6;

    /** 设置页：设置行上下内边距（原型 11）。 */
    public static final int SETTINGS_ROW_PADDING_Y = 11;

    /** 设置页：设置行标签与控件间距（原型 gap 16）。 */
    public static final int SETTINGS_ROW_GAP = 16;

    /** 设置页：设置行标签行到说明的间距（原型 margin-top 3）。 */
    public static final int SETTINGS_ROW_LABEL_GAP = 3;

    /** 设置页：键值表上方间距（原型 margin-top 12）。 */
    public static final int SETTINGS_KV_TOP = 12;

    /** 设置页：键值行上下内边距（原型 8）。 */
    public static final int SETTINGS_KV_PADDING_Y = 8;

    /** 设置页：键值行左右内边距（原型 12）。 */
    public static final int SETTINGS_KV_PADDING_X = 12;

    /** 设置页：键值表键列宽度（原型 132）。 */
    public static final int SETTINGS_KV_KEY_WIDTH = 132;

    /** 设置页：键与值间距（原型 gap 10）。 */
    public static final int SETTINGS_KV_GAP = 10;

    /** 设置页空表格高度（原型 {@code .agent-empty} 上下留白 26 + 两行文字）。 */
    public static final int EMPTY_TABLE_HEIGHT = 96;

    /** 小按钮高度（原型 {@code .mini} 24）。 */
    public static final int MINI_BUTTON_HEIGHT = 24;

    /** 小按钮左右内边距（原型 8）。 */
    public static final int MINI_BUTTON_PADDING = 8;

    /** 小按钮圆角（原型 5）。 */
    public static final int MINI_BUTTON_RADIUS = 5;

    /** 标准按钮高度（原型 {@code .btn} 32）。 */
    public static final int STANDARD_BUTTON_HEIGHT = 32;

    /** 标准按钮左右内边距。 */
    public static final int STANDARD_BUTTON_PADDING = 12;

    /** 分段控件高度（原型 {@code .segmented button} 26）。 */
    public static final int SEGMENTED_HEIGHT = 26;

    /** 分段控件按钮左右内边距（原型 10）。 */
    public static final int SEGMENTED_PADDING = 10;

    /** 紧凑输入框宽度（原型 {@code .input.compact} 64）。 */
    public static final int COMPACT_INPUT_WIDTH = 64;

    /** 紧凑输入框高度。 */
    public static final int COMPACT_INPUT_HEIGHT = 26;

    /** 徽标高度（原型 {@code .badge} 19）。 */
    public static final int BADGE_HEIGHT = 19;

    /** 徽标左右内边距（原型 7）。 */
    public static final int BADGE_PADDING = 7;

    /** 徽标圆角（原型 10）。 */
    public static final int BADGE_RADIUS = 10;

    /** 开关轨道宽度（原型 {@code .switch} 30）。 */
    public static final int SWITCH_WIDTH = 30;

    /** 开关轨道高度（原型 17）。 */
    public static final int SWITCH_HEIGHT = 17;

    /** 默认项单选圆点直径（原型 {@code .radio-dot} 14）。 */
    public static final int RADIO_DOT_SIZE = 14;

    /** 弹窗宽度（原型 {@code .modal} 640）。 */
    public static final int MODAL_WIDTH = 640;

    /** 弹窗面板整体内边距（原型 {@code .modal} padding 16 18 18）。 */
    public static final int MODAL_PANEL_PADDING_TOP = 16;

    /** 弹窗面板左右内边距。 */
    public static final int MODAL_PANEL_PADDING_X = 18;

    /** 弹窗面板下内边距。 */
    public static final int MODAL_PANEL_PADDING_BOTTOM = 18;

    /** 弹窗头部下内边距（原型 10）。 */
    public static final int MODAL_HEAD_PADDING_BOTTOM = 10;

    /** 弹窗正文内边距：上（原型 2）。 */
    public static final int MODAL_BODY_PADDING_TOP = 2;

    /** 弹窗正文左右内边距（面板已给，内容层为 0）。 */
    public static final int MODAL_BODY_PADDING_X = 0;

    /** 弹窗正文下内边距（面板已给，内容层为 0）。 */
    public static final int MODAL_BODY_PADDING_BOTTOM = 0;

    /** 弹窗操作行与正文的间距（原型 {@code .modal-actions} margin-top 16）。 */
    public static final int MODAL_ACTIONS_TOP = 16;

    /** 弹窗操作行按钮之间的间距（原型 gap 8）。 */
    public static final int MODAL_ACTIONS_GAP = 8;

    /** 弹窗高度下限（字段再少也保证标题与操作行不被压扁）。 */
    public static final int MODAL_MIN_HEIGHT = 320;

    /** 弹窗高度上限相对屏幕可用高度留出的余量（任务栏 + 视觉边距）。 */
    public static final int MODAL_SCREEN_MARGIN = 120;

    /** 弹窗首选高度需额外补的余量（框架标题栏与内容区之间的非显式扣减）。 */
    public static final int MODAL_TITLEBAR_ALLOWANCE = 8;

    /** 表单字段下方间距（原型 {@code .field} margin-bottom 12）。 */
    public static final int FORM_FIELD_GAP = 12;

    /** 表单标签与输入框间距（原型 margin-bottom 5）。 */
    public static final int FORM_LABEL_GAP = 5;

    /** 表单说明文字上方间距（原型 margin-top 4）。 */
    public static final int FORM_HINT_GAP = 4;

    /** 表单输入框高度（原型 padding 7 + 13px 行高 → 约 33）。 */
    public static final int FORM_INPUT_HEIGHT = 33;

    /** 表单输入框左右内边距（原型 9）。 */
    public static final int FORM_INPUT_PADDING = 9;

    /** 表单多行输入框高度（原型 textarea min-height 66）。 */
    public static final int FORM_TEXTAREA_HEIGHT = 66;

    /** 通用圆角。 */
    public static final int RADIUS = 6;

    /** 输入类圆角。 */
    public static final int RADIUS_INPUT = 8;

    /** 工具类禁止实例化。 */
    private WorkbenchMetrics() {
    }
}
