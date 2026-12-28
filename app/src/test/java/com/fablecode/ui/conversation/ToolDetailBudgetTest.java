package com.fablecode.ui.conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 工具详情预算：只裁剪超出预算的旧工具 detail，摘要字段保持不变。 */
class ToolDetailBudgetTest {

    /** 在预算内不裁剪任何消息。 */
    @Test
    void keepsEverythingWithinBudget() {
        ChatMessage old = agentWith("old", "12345");
        ChatMessage recent = agentWith("recent", "67890");
        List<ConversationItem> items = new ArrayList<>(List.of(old, recent));

        Map<ConversationItem, ConversationItem> replaced = ToolDetailBudget.trimInPlace(items, 10);

        assertTrue(replaced.isEmpty());
        assertEquals(old, items.get(0));
        assertEquals(recent, items.get(1));
    }

    /** 超出预算时从最旧工具开始清空 detailLines，新工具详情与摘要字段保留。 */
    @Test
    void dropsOldDetailsBeyondBudget() {
        ChatMessage old = agentWith("old", "1234567890");
        ChatMessage recent = agentWith("recent", "abcdefghij");
        List<ConversationItem> items = new ArrayList<>(List.of(old, recent));

        Map<ConversationItem, ConversationItem> replaced = ToolDetailBudget.trimInPlace(items, 10);

        assertEquals(1, replaced.size());
        ChatMessage trimmedOld = (ChatMessage) items.get(0);
        ChatMessage keptRecent = (ChatMessage) items.get(1);
        assertFalse(trimmedOld.tools().get(0).hasDetail(), "旧工具详情应被清空");
        assertEquals("old", trimmedOld.tools().get(0).target(), "摘要字段必须保留");
        assertEquals("1.1s", trimmedOld.tools().get(0).duration(), "耗时必须保留");
        assertTrue(keptRecent.tools().get(0).hasDetail(), "最新工具详情应保留");
        assertEquals("abcdefghij", keptRecent.tools().get(0).detailLines().get(0));
    }

    /** 返回副本的 trim 不修改原列表。 */
    @Test
    void trimCopyLeavesSourceUntouched() {
        ChatMessage message = agentWith("old", "1234567890");
        List<ConversationItem> source = List.of(message);

        List<ConversationItem> trimmed = ToolDetailBudget.trim(source, 5);

        assertTrue(message.tools().get(0).hasDetail(), "原条目不应被修改");
        assertFalse(((ChatMessage) trimmed.get(0)).tools().get(0).hasDetail());
    }

    private static ChatMessage agentWith(String target, String detail) {
        ToolActivity tool = new ToolActivity("Read", "", target, ToolKind.READ, ToolState.COMPLETED,
                null, "1.1s", List.of(detail));
        return ChatMessage.agent("", "12:00", List.of(tool), false);
    }
}
