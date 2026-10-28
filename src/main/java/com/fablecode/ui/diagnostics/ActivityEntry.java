package com.fablecode.ui.diagnostics;

import com.fablecode.ui.conversation.ToolActivity;

/**
 * Activity 抽屉的一行：时间 + 与对话流共用的工具活动模型。
 *
 * <p>时间在对话流里不显示（原型只在抽屉里给时间列），因此不塞进 {@link ToolActivity}，
 * 而在抽屉这一层组合，避免为了一个视图改坏另一个视图的模型。</p>
 *
 * @param time     时间展示值（如 {@code 10:24:03}），可为空串表示不显示
 * @param activity 工具活动
 */
public record ActivityEntry(String time, ToolActivity activity) {

    /**
     * 规范化字段，避免视图层判空。
     */
    public ActivityEntry {
        time = time == null ? "" : time;
    }
}
