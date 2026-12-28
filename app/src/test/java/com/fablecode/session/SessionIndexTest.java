package com.fablecode.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话索引读写测试。
 */
class SessionIndexTest {

    /** 临时目录。 */
    @TempDir
    Path tempDir;

    /**
     * 首次记录：目录不存在时自动建，写入后能读回。
     */
    @Test
    void recordsIntoMissingDirectory() {
        Path file = tempDir.resolve("data").resolve("sessions.json");
        SessionIndex index = new SessionIndex(new ObjectMapper(), file);
        Instant at = Instant.parse("2026-11-10T04:00:00Z");

        SessionRecord written = index.record("ses_1", "Fix login bug", "OpenCode",
                "C:\\work\\demo", at);

        assertNotNull(written);
        assertTrue(Files.isRegularFile(file));
        List<SessionRecord> loaded = index.load();
        assertEquals(1, loaded.size());
        assertEquals("ses_1", loaded.get(0).id());
        assertEquals("Fix login bug", loaded.get(0).title());
        assertEquals("OpenCode", loaded.get(0).agent());
        assertEquals("C:\\work\\demo", loaded.get(0).cwd());
        assertEquals(at, loaded.get(0).createdAt());
        assertEquals(at, loaded.get(0).updatedAt());
    }

    /**
     * 同一会话再次活动：不新增条目，createdAt 保留，updatedAt 前进；空标题不覆盖原值。
     */
    @Test
    void touchingSameSessionKeepsCreatedAt() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        Instant first = Instant.parse("2026-11-10T04:00:00Z");
        Instant second = Instant.parse("2026-11-10T05:30:00Z");

        index.record("ses_1", "First prompt", "OpenCode", "/work", first);
        index.record("ses_1", "", "OpenCode", "/work", second);

        List<SessionRecord> loaded = index.load();
        assertEquals(1, loaded.size());
        assertEquals("First prompt", loaded.get(0).title());
        assertEquals(first, loaded.get(0).createdAt());
        assertEquals(second, loaded.get(0).updatedAt());
    }

    /**
     * 没有工作区时记下的会话（cwd 为空）在第一次真实活动时补上目录，之后就能归入该工作区列表。
     */
    @Test
    void blankCwdIsAdoptedOnNextActivity() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        Instant first = Instant.parse("2026-11-10T04:00:00Z");
        Instant second = Instant.parse("2026-11-10T05:30:00Z");

        index.record("ses_1", "First prompt", "OpenCode", "", first);
        index.record("ses_1", "Second prompt", "OpenCode", "D:\\work\\demo", second);

        assertEquals("D:\\work\\demo", index.load().get(0).cwd(),
                "空 cwd 的旧记录应补上第一次真实目录");
    }

    /**
     * 已有目录不被改写：会话留在它自己的工作区里，不会因为切过工作区就搬过去。
     */
    @Test
    void existingCwdIsNotOverwritten() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        Instant first = Instant.parse("2026-11-10T04:00:00Z");
        Instant second = Instant.parse("2026-11-10T05:30:00Z");

        index.record("ses_1", "First prompt", "OpenCode", "D:\\work\\a", first);
        index.record("ses_1", "", "OpenCode", "D:\\work\\b", second);

        assertEquals("D:\\work\\a", index.load().get(0).cwd(),
                "已有 cwd 的会话不应被后来的工作区覆盖");
    }

    /**
     * 列表按最近活动倒序。
     */    @Test
    void loadsNewestFirst() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        index.record("old", "Old", "OpenCode", "/work", Instant.parse("2026-11-09T01:00:00Z"));
        index.record("new", "New", "OpenCode", "/work", Instant.parse("2026-11-10T01:00:00Z"));

        assertEquals(List.of("new", "old"),
                index.load().stream().map(SessionRecord::id).toList());
    }

    /**
     * 损坏文件回退空表，不抛异常；下一次写入能把它修好。
     */
    @Test
    void corruptFileFallsBackToEmpty() throws IOException {
        Path file = tempDir.resolve("sessions.json");
        Files.writeString(file, "{ not json");
        SessionIndex index = new SessionIndex(new ObjectMapper(), file);

        assertTrue(index.load().isEmpty());

        index.record("ses_1", "Recovered", "OpenCode", "/work", Instant.parse("2026-11-10T04:00:00Z"));
        assertEquals(1, index.load().size());
    }

    /**
     * 超过上限时先丢最久未活动的条目（没有归档会话时所有条目一视同仁）。
     */
    @Test
    void trimsToMaxEntries() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        Instant base = Instant.parse("2026-11-01T00:00:00Z");
        index.save(seed(SessionIndex.MAX_ENTRIES + 4, base, 0));

        // 第 MAX+5 条活动触发截断
        SessionIndex.RecordResult outcome = index.record("ses_new", "New", "OpenCode", "/work",
                base.plusSeconds(10_000L * 60L), Set.of());

        List<SessionRecord> loaded = index.load();
        assertEquals(SessionIndex.MAX_ENTRIES, loaded.size());
        // 最早的五条被丢掉
        assertEquals(List.of("ses_0", "ses_1", "ses_2", "ses_3", "ses_4"), outcome.evicted());
        assertFalse(loaded.stream().anyMatch(record -> record.id().equals("ses_0")));
        assertEquals("ses_new", loaded.get(0).id());
    }

    /**
     * 超限时先淘汰已归档会话，未归档的（正在用的）尽量保住。
     */
    @Test
    void evictsArchivedBeforeActiveSessions() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        Instant base = Instant.parse("2026-11-01T00:00:00Z");
        // 前 5 条是归档的，而且时间比谁都早：按旧的「只按活动时间」策略必然先丢它们，
        // 这里要验证的是「即使归档会话并不最老，也优先丢归档」。
        List<SessionRecord> records = new ArrayList<>(seed(SessionIndex.MAX_ENTRIES - 1, base, 0));
        for (int i = 0; i < 5; i++) {
            String id = "arch_" + i;
            records.add(new SessionRecord(id, "Archived " + i, "OpenCode", "/work",
                    base, base.plusSeconds(1_000_000L + i), SessionSelection.EMPTY)
                    .withArchived(true));
        }
        index.save(records);

        SessionIndex.RecordResult outcome = index.record("ses_new", "New", "OpenCode", "/work",
                base.plusSeconds(2_000_000L), Set.of());

        List<String> remaining = index.load().stream().map(SessionRecord::id).toList();
        assertEquals(SessionIndex.MAX_ENTRIES, remaining.size());
        assertEquals(5, outcome.evicted().size());
        assertTrue(outcome.evicted().stream().allMatch(id -> id.startsWith("arch_")),
                "应优先淘汰归档会话，实际：" + outcome.evicted());
        assertTrue(remaining.stream().noneMatch(id -> id.startsWith("arch_")),
                "归档会话应全部让位");
        assertTrue(remaining.contains("ses_0"), "未归档会话应保住");
    }

    /**
     * 受保护的会话（还有页签打开的）即使已归档、即使超限也不被淘汰，改由其他会话让位。
     */
    @Test
    void protectedSessionsAreNeverEvicted() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        Instant base = Instant.parse("2026-11-01T00:00:00Z");
        List<SessionRecord> records = new ArrayList<>(seed(SessionIndex.MAX_ENTRIES - 1, base, 0));
        records.add(new SessionRecord("arch_open", "Open in tab", "OpenCode", "/work",
                base, base.plusSeconds(500_000L), SessionSelection.EMPTY).withArchived(true));
        index.save(records);

        SessionIndex.RecordResult outcome = index.record("ses_new", "New", "OpenCode", "/work",
                base.plusSeconds(2_000_000L), Set.of("arch_open"));

        List<String> remaining = index.load().stream().map(SessionRecord::id).toList();
        assertEquals(SessionIndex.MAX_ENTRIES, remaining.size());
        assertTrue(remaining.contains("arch_open"), "受保护会话不能被淘汰");
        assertEquals(List.of("ses_0"), outcome.evicted(), "改由最久未活动的未归档会话让位");
    }

    /**
     * 没超限时不会误报淘汰，也照常返回写入的记录。
     */
    @Test
    void underCapEvictsNothing() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));

        SessionIndex.RecordResult outcome = index.record("ses_1", "Only", "OpenCode", "/work",
                Instant.parse("2026-11-10T04:00:00Z"), Set.of());

        assertNotNull(outcome.record());
        assertEquals("ses_1", outcome.record().id());
        assertTrue(outcome.evicted().isEmpty());
    }

    /**
     * 造 {@code count} 条未归档记录，{@code updatedAt} 按序号递增（序号越大越新）。
     *
     * @param count 条数
     * @param base  基准时间
     * @param from  起始序号
     * @return 记录列表
     */
    private static List<SessionRecord> seed(int count, Instant base, int from) {
        List<SessionRecord> records = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Instant at = base.plusSeconds((from + i) * 60L);
            records.add(new SessionRecord("ses_" + (from + i), "Session " + (from + i),
                    "OpenCode", "/work", at, at, SessionSelection.EMPTY));
        }
        return records;
    }

    /**
     * 空白 id 不写盘。
     */
    @Test
    void blankIdIsIgnored() {
        Path file = tempDir.resolve("sessions.json");
        SessionIndex index = new SessionIndex(new ObjectMapper(), file);

        assertNull(index.record("  ", "Title", "OpenCode", "/work", Instant.now()));
        assertFalse(Files.exists(file));
    }

    /**
     * 标题超长截断，保留省略号。
     */
    @Test
    void truncatesLongTitle() {
        String longTitle = "a".repeat(SessionRecord.TITLE_MAX_LENGTH + 20);

        String truncated = SessionRecord.truncateTitle(longTitle);

        assertEquals(SessionRecord.TITLE_MAX_LENGTH, truncated.length());
        assertTrue(truncated.endsWith("\u2026"));
    }

    /**
     * 标题取提示词第一个非空行（多行需求贴进来时不能整段塞进列表）。
     */
    @Test
    void titleOfTakesFirstNonBlankLine() {
        assertEquals("Fix login bug", SessionRecord.titleOf("\n\n  Fix login bug  \nsecond line"));
        assertEquals("", SessionRecord.titleOf("   \n\t\n"));
        assertEquals("", SessionRecord.titleOf(null));
        assertEquals(SessionRecord.TITLE_MAX_LENGTH,
                SessionRecord.titleOf("b".repeat(SessionRecord.TITLE_MAX_LENGTH + 5)).length());
    }

    /**
     * 文件缺失时返回空表。
     */
    @Test
    void missingFileReturnsEmpty() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("nope.json"));

        assertTrue(index.load().isEmpty());
    }

    /** 旧版 sessions.json 没有 selection 字段时按空选择读入，不影响升级。 */
    @Test
    void oldFormatWithoutSelectionLoadsAsEmpty() throws Exception {
        Path file = tempDir.resolve("sessions.json");
        Files.writeString(file, "[{\"id\":\"s1\",\"title\":\"T\",\"agent\":\"A\",\"cwd\":\"/w\","
                + "\"createdAt\":\"2026-11-10T01:00:00Z\",\"updatedAt\":\"2026-11-10T02:00:00Z\"}]");

        SessionIndex index = new SessionIndex(new ObjectMapper(), file);

        assertEquals(1, index.load().size());
        assertEquals(SessionSelection.EMPTY, index.load().get(0).selection());
    }

    /** 会话选择随 sessions.json 往返；更新选择不改标题与活动时间。 */
    @Test
    void selectionRoundTripsWithoutTouchingMetadata() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        SessionRecord base = index.record("s1", "Title", "CodeBuddy", "/work",
                Instant.parse("2026-11-10T01:00:00Z"));
        SessionSelection selection = new SessionSelection("hy4std", List.of("hy4std"),
                "high", List.of(new SessionThoughtLevel("high", "High", "")),
                "default", List.of(new SessionMode("default", "Always Ask", "")));

        SessionRecord updated = index.updateSelection("s1", selection);

        assertNotNull(updated);
        SessionRecord loaded = index.load().get(0);
        assertEquals(selection, loaded.selection());
        assertEquals("Title", loaded.title());
        assertEquals(base.updatedAt(), loaded.updatedAt(), "选择变化不改活动时间");
    }

    /**
     * 显式保存整份索引（reload 之外的另一条路径）也能读回。
     */
    @Test
    void savesWholeList() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        List<SessionRecord> records = new ArrayList<>();
        records.add(new SessionRecord("a", "A", "OpenCode", "/work",
                Instant.parse("2026-11-10T01:00:00Z"), Instant.parse("2026-11-10T02:00:00Z"),
                SessionSelection.EMPTY));

        index.save(records);

        assertEquals(1, index.load().size());
        assertEquals("A", index.load().get(0).title());
    }

    /** 重命名落盘，并且后续回合的提示词不再覆盖手工标题。 */
    @Test
    void renameLocksTitleAgainstPromptTitles() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        Instant first = Instant.parse("2026-11-10T01:00:00Z");
        index.record("s1", "First prompt", "OpenCode", "/work", first);
        Instant second = Instant.parse("2026-11-10T02:00:00Z");

        SessionRecord renamed = index.rename("s1", "  Login refactor  ");

        assertNotNull(renamed);
        assertEquals("Login refactor", renamed.title());
        assertTrue(renamed.customTitle());
        assertEquals(first, renamed.updatedAt(), "重命名不改活动时间");

        index.record("s1", "Second prompt", "OpenCode", "/work", second);

        SessionRecord loaded = index.load().get(0);
        assertEquals("Login refactor", loaded.title(), "手工标题不能被下一轮提示词覆盖");
        assertEquals(second, loaded.updatedAt());
    }

    /** 重命名未知会话返回 null 且不写盘。 */
    @Test
    void renameUnknownSessionIsIgnored() {
        Path file = tempDir.resolve("sessions.json");
        SessionIndex index = new SessionIndex(new ObjectMapper(), file);

        assertNull(index.rename("missing", "Title"));
        assertFalse(Files.exists(file));
    }

    /** 归档标记往返，取消归档后回到主列表。 */
    @Test
    void archiveFlagRoundTrips() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        index.record("s1", "Title", "OpenCode", "/work", Instant.parse("2026-11-10T01:00:00Z"));

        SessionRecord archived = index.setArchived("s1", true);

        assertTrue(archived.archived());
        assertTrue(index.load().get(0).archived());
        assertEquals("Title", index.load().get(0).title());

        index.setArchived("s1", false);

        assertFalse(index.load().get(0).archived());
    }

    /** 批量归档一次处理多条记录，未选中的会话保持不变。 */
    @Test
    void batchArchiveUpdatesSelectedRecords() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        index.record("s1", "One", "OpenCode", "/work", Instant.parse("2026-11-10T01:00:00Z"));
        index.record("s2", "Two", "OpenCode", "/work", Instant.parse("2026-11-10T02:00:00Z"));
        index.record("s3", "Three", "OpenCode", "/work", Instant.parse("2026-11-10T03:00:00Z"));

        List<SessionRecord> updated = index.setArchived(List.of("s1", "s3"), true);

        assertEquals(2, updated.size());
        assertTrue(updated.stream().allMatch(SessionRecord::archived));
        assertTrue(index.load().stream().filter(SessionRecord::archived)
                .map(SessionRecord::id).toList().containsAll(List.of("s1", "s3")));
        assertFalse(index.load().stream().filter(r -> r.id().equals("s2")).findFirst()
                .orElseThrow().archived());
        assertEquals(2, index.setArchived(List.of("s1", "s3"), false).size());
        assertTrue(index.load().stream().noneMatch(SessionRecord::archived));
    }

    /** 删除记录：只影响这一条，其余保持原样。 */
    @Test
    void deleteRemovesOnlyThatRecord() {
        SessionIndex index = new SessionIndex(new ObjectMapper(), tempDir.resolve("sessions.json"));
        index.record("keep", "Keep", "OpenCode", "/work", Instant.parse("2026-11-10T01:00:00Z"));
        index.record("drop", "Drop", "OpenCode", "/work", Instant.parse("2026-11-10T02:00:00Z"));

        assertTrue(index.delete("drop"));

        assertEquals(List.of("keep"), index.load().stream().map(SessionRecord::id).toList());
        assertFalse(index.delete("drop"), "重复删除应返回 false");
    }

    /** 旧版记录没有 customTitle / archived 字段时按 false 读入。 */
    @Test
    void oldFormatWithoutTitleFlagsLoadsAsDefaults() throws Exception {
        Path file = tempDir.resolve("sessions.json");
        Files.writeString(file, "[{\"id\":\"s1\",\"title\":\"T\",\"agent\":\"A\",\"cwd\":\"/w\","
                + "\"createdAt\":\"2026-11-10T01:00:00Z\",\"updatedAt\":\"2026-11-10T02:00:00Z\"}]");

        SessionRecord loaded = new SessionIndex(new ObjectMapper(), file).load().get(0);

        assertFalse(loaded.customTitle());
        assertFalse(loaded.archived());
    }
}
