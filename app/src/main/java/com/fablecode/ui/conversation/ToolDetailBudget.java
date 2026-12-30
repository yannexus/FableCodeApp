package com.fablecode.ui.conversation;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/**
 * 会话内工具详情的常驻内存预算。
 *
 * <p>
 * 单条工具的 detail 已有长度上限，但长会话里工具条数没有上限；全部保留会在
 * 768 MB 堆内形成几十 MB 的常驻字符串。这里从最新消息向旧消息累计 detail 字符数，
 * 超出预算的旧工具只清空 {@code detailLines}，保留名称 / 目标 / 状态 / 耗时 / 增删统计
 * 等摘要信息；正常会话在预算内行为完全不变。</p>
 */
public final class ToolDetailBudget {

    /** 单会话保留的工具详情字符预算（UTF-16 字符数，约 2M 字符 / 4 MB 字符串）。 */
    public static final int MAX_RETAINED_DETAIL_CHARS = 2_000_000;

    private ToolDetailBudget() {
    }

    /**
     * 原地裁剪列表中的旧工具详情。
     *
     * @param items    会话条目列表（会被原地替换被裁剪的消息对象）
     * @param maxChars 保留的 detail 字符预算
     * @return 被替换的旧对象 → 新对象映射（按引用匹配，供视图层同步行模型）
     */
    public static IdentityHashMap<ConversationItem, ConversationItem> trimInPlace(
            List<ConversationItem> items, int maxChars) {
        IdentityHashMap<ConversationItem, ConversationItem> replaced = new IdentityHashMap<>();
        if (items == null || items.isEmpty() || maxChars <= 0) {
            return replaced;
        }
        int remaining = maxChars;
        for (int index = items.size() - 1; index >= 0; index--) {
            ConversationItem item = items.get(index);
            if (!(item instanceof ChatMessage message) || message.tools().isEmpty()) {
                continue;
            }
            List<ToolActivity> tools = message.tools();
            List<ToolActivity> trimmed = null;
            for (int toolIndex = tools.size() - 1; toolIndex >= 0; toolIndex--) {
                ToolActivity activity = tools.get(toolIndex);
                int chars = activity.detailChars();
                if (chars <= remaining) {
                    remaining -= chars;
                    continue;
                }
                if (trimmed == null) {
                    trimmed = new ArrayList<>(tools);
                }
                trimmed.set(toolIndex, activity.withoutDetails());
                // 超出预算后，更旧的工具都不再保留详情，避免逐条重建列表。
                remaining = 0;
            }
            if (trimmed != null) {
                ChatMessage reduced = message.withTools(trimmed);
                items.set(index, reduced);
                replaced.put(message, reduced);
            }
        }
        return replaced;
    }

    /**
     * 返回裁剪后的副本，不修改入参列表。
     *
     * @param items    原始条目
     * @param maxChars 保留的 detail 字符预算
     * @return 裁剪后的列表；无变化时返回原列表
     */
    public static List<ConversationItem> trim(List<ConversationItem> items, int maxChars) {
        if (items == null || items.isEmpty()) {
            return items == null ? List.of() : items;
        }
        List<ConversationItem> copy = new ArrayList<>(items);
        IdentityHashMap<ConversationItem, ConversationItem> replaced =
                trimInPlace(copy, maxChars);
        return replaced.isEmpty() ? items : copy;
    }
}
