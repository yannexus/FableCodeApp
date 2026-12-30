package com.fablecode.git;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 并排 diff 对齐规则：删除 / 新增配对、多出的一侧留空、hunk 与说明行。
 */
class SideBySideDiffTest {

    /** 连续删除 / 新增按索引配对，多出的新增行右侧显示、左侧留空。 */
    @Test
    void pairsRemovedAndAddedLinesInOrder() {
        String diff = """
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1,3 +1,4 @@
                 keep
                -old one
                -old two
                +new one
                +new two
                +new three
                 tail
                """;
        List<SideBySideDiff.Row> rows = SideBySideDiff.align(DiffText.parse(diff));
        assertEquals(List.of(
                SideBySideDiff.Kind.HUNK,
                SideBySideDiff.Kind.CONTEXT,
                SideBySideDiff.Kind.CHANGE,
                SideBySideDiff.Kind.CHANGE,
                SideBySideDiff.Kind.ADD,
                SideBySideDiff.Kind.CONTEXT), rows.stream().map(SideBySideDiff.Row::kind).toList());
        SideBySideDiff.Row change = rows.get(2);
        assertEquals("old one", change.left().text());
        assertEquals("new one", change.right().text());
        SideBySideDiff.Row add = rows.get(4);
        assertNull(add.left());
        assertEquals("new three", add.right().text());
    }

    /** 只有删除时左侧显示、右侧留空。 */
    @Test
    void pureRemovalLeavesRightEmpty() {
        String diff = """
                @@ -1,2 +1,1 @@
                -gone
                 stay
                """;
        List<SideBySideDiff.Row> rows = SideBySideDiff.align(DiffText.parse(diff));
        assertEquals(SideBySideDiff.Kind.REMOVE, rows.get(1).kind());
        assertEquals("gone", rows.get(1).left().text());
        assertNull(rows.get(1).right());
    }

    /** 文件末尾无换行提示当作横跨两列的说明行。 */
    @Test
    void noNewlineBecomesNoteRow() {
        String diff = """
                @@ -1 +1 @@
                -old
                \\ No newline at end of file
                +new
                \\ No newline at end of file
                """;
        List<SideBySideDiff.Row> rows = SideBySideDiff.align(DiffText.parse(diff));
        assertEquals(SideBySideDiff.Kind.REMOVE, rows.get(1).kind());
        assertEquals(SideBySideDiff.Kind.NOTE, rows.get(2).kind());
        assertEquals(SideBySideDiff.Kind.ADD, rows.get(3).kind());
        assertEquals(SideBySideDiff.Kind.NOTE, rows.get(4).kind());
    }

    /** 连续变更行归为一个变更块，hunk / 上下文把它们隔开。 */
    @Test
    void groupsContiguousChangesIntoBlocks() {
        String diff = """
                @@ -1,2 +1,2 @@
                 keep
                -old
                +new
                +extra
                 tail
                @@ -20,2 +21,2 @@
                 keep2
                -old2
                +new2
                """;
        List<SideBySideDiff.Row> rows = SideBySideDiff.align(DiffText.parse(diff));
        assertEquals(List.of(2, 7), SideBySideDiff.changeStarts(rows));
    }
}