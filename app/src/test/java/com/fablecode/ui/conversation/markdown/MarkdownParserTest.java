package com.fablecode.ui.conversation.markdown;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MarkdownParser} 的单元测试。
 *
 * <p>覆盖首期支持的语法、流式容错（未闭合围栏/标记）与「不吞内容」原则：
 * 不认识的语法必须降级成可读文本，不能消失。</p>
 */
class MarkdownParserTest {

    /**
     * 纯文本解析为单个段落。
     */
    @Test
    @DisplayName("Plain paragraph parses as a Paragraph")
    void parsesSingleParagraph() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("Hello world.");
        assertEquals(1, blocks.size());
        MarkdownBlock.Paragraph paragraph = assertInstanceOf(MarkdownBlock.Paragraph.class,
                blocks.get(0));
        assertEquals("Hello world.", plainOf(paragraph.inlines()));
    }

    /**
     * 空输入返回空列表（不是含空段落的列表）。
     */
    @Test
    @DisplayName("Empty input returns an empty list")
    void emptyInputYieldsNoBlocks() {
        assertTrue(MarkdownParser.parse("").isEmpty());
        assertTrue(MarkdownParser.parse(null).isEmpty());
        assertTrue(MarkdownParser.parse("\n\n  \n").isEmpty());
    }

    /**
     * 三级标题被识别为 Heading，且不保留 # 前缀。
     */
    @Test
    @DisplayName("Heading strips the # prefix")
    void parsesHeading() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("### Permission round-trip");
        MarkdownBlock.Heading heading = assertInstanceOf(MarkdownBlock.Heading.class, blocks.get(0));
        assertEquals("Permission round-trip", plainOf(heading.inlines()));
    }

    /**
     * 无序与有序列表项分别识别，序号保留在模型中。
     */
    @Test
    @DisplayName("Ordered and unordered list items are recognized separately")
    void parsesLists() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                - first
                - second

                1. one
                2. two
                """);
        assertEquals(4, blocks.size());
        MarkdownBlock.ListItem first = assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(0));
        assertFalse(first.ordered());
        assertEquals("first", plainOf(first.inlines()));
        MarkdownBlock.ListItem ordered = assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(2));
        assertTrue(ordered.ordered());
        assertEquals(1, ordered.index());
    }

    /**
     * 嵌套列表按行首缩进记录 depth，顶层仍为 0。
     */
    @Test
    @DisplayName("Nested list items keep their depth")
    void parsesNestedListDepth() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                1. top
                  - child
                    - grandchild
                2. top again
                """);
        assertEquals(4, blocks.size());
        MarkdownBlock.ListItem top = assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(0));
        MarkdownBlock.ListItem child = assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(1));
        MarkdownBlock.ListItem grandchild = assertInstanceOf(MarkdownBlock.ListItem.class,
                blocks.get(2));
        MarkdownBlock.ListItem topAgain = assertInstanceOf(MarkdownBlock.ListItem.class,
                blocks.get(3));
        assertEquals(0, top.depth());
        assertEquals(1, child.depth());
        assertEquals(2, grandchild.depth());
        assertEquals(0, topAgain.depth());
    }

    /**
     * 4 空格缩进同样只算一层：层级跟随相对缩进，而不是固定按 2 空格折算。
     */
    @Test
    @DisplayName("Four-space indentation still means one level")
    void fourSpaceIndentMeansOneLevel() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                - top
                    - child
                        - grandchild
                - top again
                """);
        assertEquals(4, blocks.size());
        assertEquals(0, ((MarkdownBlock.ListItem) blocks.get(0)).depth());
        assertEquals(1, ((MarkdownBlock.ListItem) blocks.get(1)).depth());
        assertEquals(2, ((MarkdownBlock.ListItem) blocks.get(2)).depth());
        assertEquals(0, ((MarkdownBlock.ListItem) blocks.get(3)).depth());
    }

    /**
     * 列表被段落打断后，缩进栈要重置：新列表从顶层重新开始。
     */
    @Test
    @DisplayName("A paragraph resets the list indentation stack")
    void paragraphResetsListDepth() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                - top
                  - child

                a paragraph

                    - new top
                """);
        assertEquals(4, blocks.size());
        assertEquals(0, ((MarkdownBlock.ListItem) blocks.get(0)).depth());
        assertEquals(1, ((MarkdownBlock.ListItem) blocks.get(1)).depth());
        assertInstanceOf(MarkdownBlock.Paragraph.class, blocks.get(2));
        assertEquals(0, ((MarkdownBlock.ListItem) blocks.get(3)).depth());
    }

    /**
     * 围栏代码块保留缩进与换行，并解析语言与标题。
     */
    @Test
    @DisplayName("Fenced code block keeps indentation and parses language / title")
    void parsesCodeFence() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                ```java ChatPanel.java
                if (a) {
                    b();
                }
                ```
                """);
        MarkdownBlock.CodeFence fence = assertInstanceOf(MarkdownBlock.CodeFence.class,
                blocks.get(0));
        assertEquals("java", fence.language());
        assertEquals("ChatPanel.java", fence.title());
        assertEquals("if (a) {\n    b();\n}", fence.code());
    }

    /**
     * 未闭合围栏（流式增量中间态）按「到文末为止」解析，不能抛异常也不能吞掉内容。
     */
    @Test
    @DisplayName("Unclosed fence handled as streaming intermediate state")
    void unclosedFenceIsTolerated() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("```java\nint a = 1;");
        MarkdownBlock.CodeFence fence = assertInstanceOf(MarkdownBlock.CodeFence.class,
                blocks.get(0));
        assertEquals("int a = 1;", fence.code());
    }

    /**
     * 行内代码与加粗被拆成独立片段，标记符号不进入文本。
     */
    @Test
    @DisplayName("Inline code and bold split into independent fragments")
    void parsesInlineSpans() {
        List<MarkdownInline> inlines = MarkdownParser.inline(
                "wire it to `session/cancel` and keep **AcpClient** safe");
        assertEquals(5, inlines.size());
        assertEquals("wire it to ", inlines.get(0).text());
        assertInstanceOf(MarkdownInline.Code.class, inlines.get(1));
        assertEquals("session/cancel", inlines.get(1).text());
        assertInstanceOf(MarkdownInline.Bold.class, inlines.get(3));
        assertEquals("AcpClient", inlines.get(3).text());
    }

    /**
     * 未闭合的行内标记按普通字符保留（流式增量期间不能吞掉后文）。
     */
    @Test
    @DisplayName("Unclosed inline marks are kept as plain text")
    void unclosedInlineMarkersAreKept() {
        List<MarkdownInline> inlines = MarkdownParser.inline("a `b and **c");
        assertEquals("a `b and **c", plainOf(inlines));
    }

    /**
     * 不支持的语法（链接、斜体、表格）降级为可读文本，不丢内容。
     */
    @Test
    @DisplayName("Unsupported syntax falls back to readable text")
    void unsupportedSyntaxStaysReadable() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("[link](https://example.com) *it*");
        assertEquals("[link](https://example.com) *it*", plainOf(
                assertInstanceOf(MarkdownBlock.Paragraph.class, blocks.get(0)).inlines()));
    }

    /**
     * 段内软换行合并为空格，段落之间彼此独立。
     */
    @Test
    @DisplayName("Soft line breaks merge within a paragraph, paragraphs stay separate")
    void softWrapsJoinWithinParagraph() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("line one\nline two\n\nsecond para");
        assertEquals(2, blocks.size());
        assertEquals("line one line two",
                plainOf(assertInstanceOf(MarkdownBlock.Paragraph.class, blocks.get(0)).inlines()));
    }

    /**
     * 无序列表项的缩进续行并入上一项：不能因为「序号为 0」被拆成独立段落。
     */
    @Test
    @DisplayName("Unordered list continuation lines join the previous item")
    void unorderedListContinuationJoinsItem() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("- item one\n  continued line");
        assertEquals(1, blocks.size());
        MarkdownBlock.ListItem item = assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(0));
        assertEquals("item one continued line", plainOf(item.inlines()));
    }

    /**
     * 空行结束列表续写：其后的文本另起段落，不能粘进上一项。
     */
    @Test
    @DisplayName("A blank line ends list continuation")
    void blankLineEndsListContinuation() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("- item one\n\nafter list");
        assertEquals(2, blocks.size());
        MarkdownBlock.ListItem item = assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(0));
        assertEquals("item one", plainOf(item.inlines()));
        assertEquals("after list",
                plainOf(assertInstanceOf(MarkdownBlock.Paragraph.class, blocks.get(1)).inlines()));
    }

    /**
     * 围栏代码块的首行为空行时原样保留：脚本 / diff 常以空行开头，不能被吞掉。
     */
    @Test
    @DisplayName("Fenced code block keeps its leading blank line")
    void fencedBlockKeepsLeadingBlankLine() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("```\n\nx\n```");
        MarkdownBlock.CodeFence fence = assertInstanceOf(MarkdownBlock.CodeFence.class,
                blocks.get(0));
        assertEquals("\nx", fence.code());
    }

    /**
     * GFM 管道表格解析出表头、数据行与三种列对齐。
     */
    @Test
    @DisplayName("GFM pipe table parses header, rows and alignments")
    void parsesTable() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                | Name | Status | Lines |
                | :--- | :---: | ---: |
                | A.java | **done** | 12 |
                | B.java | `ok` | 7 |
                """);
        assertEquals(1, blocks.size());
        MarkdownBlock.Table table = assertInstanceOf(MarkdownBlock.Table.class, blocks.get(0));
        assertEquals(3, table.header().size());
        assertEquals("Name", plainOf(table.header().get(0)));
        assertEquals(2, table.rows().size());
        assertEquals("A.java", plainOf(table.rows().get(0).get(0)));
        assertEquals("done", plainOf(table.rows().get(0).get(1)));
        assertEquals(MarkdownBlock.Align.LEFT, table.aligns().get(0));
        assertEquals(MarkdownBlock.Align.CENTER, table.aligns().get(1));
        assertEquals(MarkdownBlock.Align.RIGHT, table.aligns().get(2));
    }

    /**
     * 转义竖线与行内代码里的竖线都不分列。
     */
    @Test
    @DisplayName("Escaped and inline-code pipes stay inside a cell")
    void tableCellsKeepEscapedAndCodePipes() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                | A | B |
                | --- | --- |
                | `a|b` | x \\| y |
                """);
        MarkdownBlock.Table table = assertInstanceOf(MarkdownBlock.Table.class, blocks.get(0));
        List<MarkdownInline> first = table.rows().get(0).get(0);
        assertEquals(1, first.size());
        assertInstanceOf(MarkdownInline.Code.class, first.get(0));
        assertEquals("a|b", first.get(0).text());
        assertEquals("x | y", plainOf(table.rows().get(0).get(1)));
    }

    /**
     * 数据行缺列补空、多列截断，保持表头列数。
     */
    @Test
    @DisplayName("Uneven table rows are padded or truncated to the header width")
    void tableRowsPadAndTruncate() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                | A | B |
                | --- | --- |
                | only |
                | 1 | 2 | 3 |
                """);
        MarkdownBlock.Table table = assertInstanceOf(MarkdownBlock.Table.class, blocks.get(0));
        assertEquals(2, table.rows().size());
        assertEquals(2, table.rows().get(0).size());
        assertEquals("", plainOf(table.rows().get(0).get(1)));
        assertEquals("2", plainOf(table.rows().get(1).get(1)));
    }

    /**
     * 没有合法分隔行时保持普通段落，不能把含竖线的文本误判成表格。
     */
    @Test
    @DisplayName("Pipes without a delimiter row stay a paragraph")
    void pipesWithoutDelimiterStayParagraph() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("| a | b |\nnot a table");
        assertEquals(1, blocks.size());
        assertEquals("| a | b | not a table",
                plainOf(assertInstanceOf(MarkdownBlock.Paragraph.class, blocks.get(0)).inlines()));
    }

    /**
     * 表格可以被前面的段落打断，空行结束表格。
     */
    @Test
    @DisplayName("A paragraph can precede a table and a blank line ends it")
    void tableInterruptsParagraphAndEndsAtBlankLine() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("""
                Intro
                | a |
                | --- |
                | 1 |

                after
                """);
        assertEquals(3, blocks.size());
        assertInstanceOf(MarkdownBlock.Paragraph.class, blocks.get(0));
        MarkdownBlock.Table table = assertInstanceOf(MarkdownBlock.Table.class, blocks.get(1));
        assertEquals(1, table.rows().size());
        assertInstanceOf(MarkdownBlock.Paragraph.class, blocks.get(2));
    }

    /**
     * 流式中间态：分隔行没到齐时按段落显示，到齐后切成表格。
     */
    @Test
    @DisplayName("An incomplete delimiter row stays a paragraph until it completes")
    void incompleteTableStaysParagraph() {
        List<MarkdownBlock> partial = MarkdownParser.parse("| a | b |\n| --");
        assertInstanceOf(MarkdownBlock.Paragraph.class, partial.get(0));

        List<MarkdownBlock> complete = MarkdownParser.parse("| a | b |\n| --- | --- |");
        MarkdownBlock.Table table = assertInstanceOf(MarkdownBlock.Table.class, complete.get(0));
        assertEquals(2, table.header().size());
        assertTrue(table.rows().isEmpty());
    }

    /**
     * 流式中间态不能把未成形的表格行当段落挂出来，否则会先闪原始竖线。
     */
    @Test
    @DisplayName("Streaming hides an unfinished table candidate instead of showing pipes")
    void streamingHidesUnfinishedTableCandidate() {
        assertTrue(MarkdownParser.parse("| Name | Status |", true).isEmpty());
        assertTrue(MarkdownParser.parse("| Name | Status |\n| --", true).isEmpty());
        assertTrue(MarkdownParser.parse(
                "| Name | Status |\n| --- | --- |\n| A.java | done |", true).isEmpty());
        assertTrue(MarkdownParser.parse(
                "| Name | Status |\n| --- | --- |\n| A.java | done |\n", true).isEmpty(),
                "a single trailing newline is a line ending, not the table terminator");
    }

    /**
     * 表格被空行 / 非表格行收口后才一次性挂出；以表格结尾的文本在非流式定稿时仍出表。
     */
    @Test
    @DisplayName("Streaming emits a table only after it is closed")
    void streamingEmitsClosedTable() {
        List<MarkdownBlock> closed = MarkdownParser.parse(
                "| Name | Status |\n| --- | --- |\n| A.java | done |\n\nafter", true);
        assertEquals(2, closed.size());
        MarkdownBlock.Table table = assertInstanceOf(MarkdownBlock.Table.class, closed.get(0));
        assertEquals(1, table.rows().size());

        List<MarkdownBlock> finalText = MarkdownParser.parse(
                "| Name | Status |\n| --- | --- |\n| A.java | done |", false);
        assertInstanceOf(MarkdownBlock.Table.class, finalText.get(0));
    }

    /**
     * 不完整表格仍可被前面的正文打断：正文保留，候选表格行整段不出块。
     */
    @Test
    @DisplayName("Streaming keeps prose before an unfinished table")
    void streamingKeepsProseBeforeUnfinishedTable() {
        List<MarkdownBlock> blocks = MarkdownParser.parse("Intro\n| A | B |", true);
        assertEquals(1, blocks.size());
        assertEquals("Intro",
                plainOf(assertInstanceOf(MarkdownBlock.Paragraph.class, blocks.get(0)).inlines()));
    }

    /**
     * 拼接片段为纯文本，便于断言。
     *
     * @param inlines 片段
     * @return 纯文本
     */
    private static String plainOf(List<MarkdownInline> inlines) {
        StringBuilder builder = new StringBuilder();
        for (MarkdownInline inline : inlines) {
            builder.append(inline.text());
        }
        return builder.toString();
    }
}
