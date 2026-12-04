package com.fablecode.git;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link DiffText} 的解析约束：行类型、双行号、hunk 边界。
 */
class DiffTextTest {

    /** 修改文件的 diff：上下文、删除、新增都要有正确的两侧行号。 */
    @Test
    void parsesModifiedFile() {
        String diff = """
                diff --git a/src/A.java b/src/A.java
                index 1111111..2222222 100644
                --- a/src/A.java
                +++ b/src/A.java
                @@ -10,4 +10,5 @@ class A {
                 keep one
                -old line
                +new line
                +added line
                 keep two
                """;
        List<DiffText.Line> lines = DiffText.parse(diff);
        DiffText.Line first = find(lines, DiffText.Kind.CONTEXT, "keep one");
        assertEquals(10, first.oldLine());
        assertEquals(10, first.newLine());

        DiffText.Line removed = find(lines, DiffText.Kind.REMOVED, "old line");
        assertEquals(11, removed.oldLine());
        assertEquals(0, removed.newLine());

        DiffText.Line added = find(lines, DiffText.Kind.ADDED, "new line");
        assertEquals(0, added.oldLine());
        assertEquals(11, added.newLine());

        DiffText.Line added2 = find(lines, DiffText.Kind.ADDED, "added line");
        assertEquals(12, added2.newLine());

        DiffText.Line last = find(lines, DiffText.Kind.CONTEXT, "keep two");
        assertEquals(12, last.oldLine());
        assertEquals(13, last.newLine());
        assertTrue(lines.stream().anyMatch(line -> line.kind() == DiffText.Kind.HUNK));
        assertTrue(lines.stream().anyMatch(line -> line.kind() == DiffText.Kind.META));
    }

    /** 多个 hunk 各自重置行号，不能沿用上一段。 */
    @Test
    void resetsNumbersPerHunk() {
        String diff = """
                diff --git a/a.txt b/a.txt
                --- a/a.txt
                +++ b/a.txt
                @@ -1,2 +1,2 @@
                -one
                +ONE
                 tail
                @@ -40,2 +40,2 @@
                -two
                +TWO
                 tail
                """;
        List<DiffText.Line> lines = DiffText.parse(diff);
        assertEquals(1, find(lines, DiffText.Kind.REMOVED, "one").oldLine());
        assertEquals(40, find(lines, DiffText.Kind.REMOVED, "two").oldLine());
        // 两段 hunk 都有 "tail"：第二段必须接着 41，而不是回到第一段的 2。
        assertEquals(41, lines.stream()
                .filter(line -> line.kind() == DiffText.Kind.CONTEXT && line.text().equals("tail"))
                .skip(1)
                .findFirst()
                .orElseThrow()
                .oldLine());
    }

    /** 新文件：旧行号全部为 0，新行号从 1 递增。 */
    @Test
    void parsesNewFile() {
        String diff = """
                diff --git a/new.txt b/new.txt
                new file mode 100644
                --- /dev/null
                +++ b/new.txt
                @@ -0,0 +1,2 @@
                +first
                +second
                """;
        List<DiffText.Line> lines = DiffText.parse(diff);
        assertEquals(0, find(lines, DiffText.Kind.ADDED, "first").oldLine());
        assertEquals(1, find(lines, DiffText.Kind.ADDED, "first").newLine());
        assertEquals(2, find(lines, DiffText.Kind.ADDED, "second").newLine());
    }

    /** 合成未跟踪文件的 diff：能解析出与真实 git 一致的结构。 */
    @Test
    void synthesizesAddedFile() {
        String diff = DiffText.addedFile("docs/a.md", "line1\nline2\n");
        List<DiffText.Line> lines = DiffText.parse(diff);
        assertEquals(2, lines.stream().filter(line -> line.kind() == DiffText.Kind.ADDED).count());
        assertEquals(1, find(lines, DiffText.Kind.ADDED, "line1").newLine());
        assertEquals(2, find(lines, DiffText.Kind.ADDED, "line2").newLine());
        assertEquals(0, find(lines, DiffText.Kind.ADDED, "line1").oldLine());
    }

    /** 空文件只保留文件头，不产生空的 hunk。 */
    @Test
    void synthesizesEmptyFile() {
        List<DiffText.Line> lines = DiffText.parse(DiffText.addedFile("empty.txt", ""));
        assertTrue(lines.stream().noneMatch(line -> line.kind() == DiffText.Kind.HUNK));
        assertTrue(lines.stream().allMatch(line -> line.kind() == DiffText.Kind.META));
    }

    /** 空行与「文件末尾无换行」标记都要能识别。 */
    @Test
    void handlesBlankLineAndNoNewlineMarker() {
        String diff = """
                diff --git a/a.txt b/a.txt
                --- a/a.txt
                +++ b/a.txt
                @@ -1,2 +1,2 @@
                -a
                +b

                \\ No newline at end of file
                """;
        List<DiffText.Line> lines = DiffText.parse(diff);
        assertTrue(lines.stream().anyMatch(line -> line.kind() == DiffText.Kind.CONTEXT
                && line.text().isEmpty()));
        assertTrue(lines.stream().anyMatch(line -> line.kind() == DiffText.Kind.NO_NEWLINE));
    }

    /** CRLF 输入按行解析，不把回车带进文本。 */
    @Test
    void stripsCarriageReturns() {
        String diff = "diff --git a/a.txt b/a.txt\r\n--- a/a.txt\r\n+++ b/a.txt\r\n"
                + "@@ -1 +1 @@\r\n-old\r\n+new\r\n";
        assertEquals("new", find(DiffText.parse(diff), DiffText.Kind.ADDED, "new").text());
    }

    /** 空输入返回空列表，不抛异常。 */
    @Test
    void handlesEmptyInput() {
        assertTrue(DiffText.parse(null).isEmpty());
        assertTrue(DiffText.parse("").isEmpty());
        assertTrue(DiffText.parse("   ").isEmpty());
    }

    /** 按类型 + 文本找第一行。 */
    private static DiffText.Line find(List<DiffText.Line> lines, DiffText.Kind kind, String text) {
        return lines.stream()
                .filter(line -> line.kind() == kind && line.text().equals(text))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing " + kind + " [" + text + "] in " + lines));
    }
}