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
