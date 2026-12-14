package com.fablecode.ui.shell;

import com.fablecode.session.SessionRecord;
import com.fablecode.session.SessionSelection;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话跟工作区走：左栏列表只显示属于当前工作区的会话。
 */
class WorkbenchSessionWorkspaceTest {

    /** 基准时间。 */
    private static final Instant BASE = Instant.parse("2026-12-14T02:00:00Z");

    /** 工作区 A。 */
    private static final Path WORKSPACE_A = Path.of("D:\\work\\a");

    /** 工作区 B。 */
    private static final Path WORKSPACE_B = Path.of("D:\\work\\b");

    /** 造一条记录。 */
    private static SessionRecord record(String id, String cwd, Instant at) {
        return new SessionRecord(id, id, "OpenCode", cwd, at, at, SessionSelection.EMPTY);
    }

    /** 只留下 cwd 等于当前工作区的记录，别的项目的会话不进来。 */
    @Test
    void keepsOnlyCurrentWorkspace() {
        List<SessionRecord> records = List.of(
                record("a1", WORKSPACE_A.toString(), BASE),
                record("b1", WORKSPACE_B.toString(), BASE.minusSeconds(10)),
                record("a2", WORKSPACE_A.toString(), BASE.minusSeconds(20)));

        List<SessionRecord> scoped = Workbench.sessionsOfWorkspace(records, WORKSPACE_A);

        assertEquals(List.of("a1", "a2"), scoped.stream().map(SessionRecord::id).toList(),
                "只有 A 工作区的会话留在列表里，顺序不变");
    }

    /** 末尾分隔符、大小写、相对写法不该把同一目录拆成两个工作区。 */
    @Test
    void toleratesPathSpellingDifferences() {
        List<SessionRecord> records = List.of(
                record("trailing", WORKSPACE_A + "\\", BASE),
                record("lower", WORKSPACE_A.toString().toLowerCase(), BASE.minusSeconds(5)),
                record("dotted", WORKSPACE_A + "\\sub\\..", BASE.minusSeconds(10)));

        assertEquals(3, Workbench.sessionsOfWorkspace(records, WORKSPACE_A).size(),
                "规范化后是同一目录的记录都应保留");
    }

    /** 没有打开工作区时只显示无处归属的旧记录，不把某个项目的会话当成「全局」。 */
    @Test
    void withoutWorkspaceShowsOnlyUnscopedRecords() {
        List<SessionRecord> records = List.of(
                record("legacy", "", BASE),
                record("a1", WORKSPACE_A.toString(), BASE.minusSeconds(5)));

        assertEquals(List.of("legacy"),
                Workbench.sessionsOfWorkspace(records, null).stream().map(SessionRecord::id).toList(),
                "无工作区时只显示还没归档的旧会话");
    }

    /** 有工作区时，空 cwd 的旧记录不混进来（它们不属于这个项目）。 */
    @Test
    void legacyRecordStaysOutOfWorkspaceList() {
        List<SessionRecord> records = List.of(
                record("legacy", "", BASE),
                record("a1", WORKSPACE_A.toString(), BASE.minusSeconds(5)));

        assertEquals(List.of("a1"),
                Workbench.sessionsOfWorkspace(records, WORKSPACE_A).stream()
                        .map(SessionRecord::id).toList());
    }

    /** 坏 cwd（非法路径）只影响它自己，不炸整份列表。 */
    @Test
    void invalidCwdIsIgnored() {
        assertFalse(Workbench.belongsToWorkspace("\u0000bad", WORKSPACE_A), "非法路径不算归属");
        assertFalse(Workbench.belongsToWorkspace("", WORKSPACE_A), "空 cwd 不算归属");
        assertFalse(Workbench.belongsToWorkspace(null, WORKSPACE_A), "null cwd 不算归属");
        assertTrue(Workbench.belongsToWorkspace(WORKSPACE_A.toString(), WORKSPACE_A));
        assertEquals(1, Workbench.sessionsOfWorkspace(
                List.of(record("bad", "\u0000bad", BASE),
                        record("a1", WORKSPACE_A.toString(), BASE.minusSeconds(5))),
                WORKSPACE_A).size(), "坏记录被跳过，好记录保留");
    }

    /** 空输入与空工作区的边界。 */
    @Test
    void handlesEmptyInput() {
        assertTrue(Workbench.sessionsOfWorkspace(List.of(), WORKSPACE_A).isEmpty());
        assertTrue(Workbench.sessionsOfWorkspace(null, WORKSPACE_A).isEmpty());
        assertTrue(Workbench.sessionsOfWorkspace(List.of(), null).isEmpty());
    }
}
