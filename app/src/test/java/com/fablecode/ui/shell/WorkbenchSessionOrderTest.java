package com.fablecode.ui.shell;

import com.fablecode.session.SessionRecord;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 会话列表顺序由最近活动时间决定，而不是首次加载时的顺序或传入顺序。
 */
class WorkbenchSessionOrderTest {

    /** 基准时间。 */
    private static final Instant BASE = Instant.parse("2026-11-25T10:00:00Z");

    /**
     * 造一条记录：createdAt 与 updatedAt 相同，测排序只看 updatedAt。
     */
    private static SessionRecord record(String id, Instant updatedAt) {
        return new SessionRecord(id, id, "OpenCode", "", updatedAt, updatedAt,
                com.fablecode.session.SessionSelection.EMPTY);
    }

    /** 乱序输入也按 updatedAt 倒序输出。 */
    @Test
    void ordersByMostRecentActivity() {
        List<SessionRecord> records = List.of(
                record("old", BASE.minusSeconds(120)),
                record("new", BASE),
                record("mid", BASE.minusSeconds(60)));
        assertEquals(List.of("new", "mid", "old"), Workbench.orderSessionIds(records, null));
    }

    /** 旧会话被再次对话（updatedAt 变新）必须移到最前，即使它的输入位置没变。 */
    @Test
    void touchedOlderSessionMovesToFront() {
        List<SessionRecord> records = List.of(
                record("a", BASE),
                record("b", BASE.plusSeconds(10)),
                record("c", BASE.plusSeconds(20)));
        assertEquals(List.of("c", "b", "a"), Workbench.orderSessionIds(records, "c"));
        assertEquals(List.of("c", "b", "a"), Workbench.orderSessionIds(records, null));
    }

    /** 同一时间戳时本次活动会话置顶；不存在的 id 不影响顺序。 */
    @Test
    void promoteWinsOnEqualTimestamps() {
        List<SessionRecord> records = List.of(
                record("a", BASE), record("b", BASE), record("c", BASE));
        assertEquals(List.of("b", "a", "c"), Workbench.orderSessionIds(records, "b"));
        assertEquals(List.of("a", "b", "c"), Workbench.orderSessionIds(records, "missing"));
    }
}
