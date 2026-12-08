package com.fablecode.ui.conversation.markdown;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * {@link MarkdownStreamParser} 的等价性测试。
 *
 * <p>增量解析必须与「每次拿全文重新解析」逐块一致：只要分片顺序不同就出现差异，
 * 用户看到的就是文字结构回溯、表格闪成管道、列表层级变浅。这里把语料按单字符
 * 逐片喂入，每一步都对照一次全文解析。</p>
 */
class MarkdownStreamParserTest {

    /** 覆盖段落、列表跨空行、围栏、表格与各种流式中间态。 */
    private static final List<String> CORPUS = List.of(
            "Hello world.",
            "line one\nline two\n\nsecond para",
            "### Heading\n\nbody **bold** and `code`",
            "- item one\n  continued line\n- item two",
            "- item one\n\nafter list",
            // 空行不清列表缩进栈：跨空行续写的嵌套列表必须保持层级。
            "- top\n  - child\n\n    - grandchild after blank",
            "1. top\n  - child\n    - grandchild\n2. top again",
            "Intro\n| a |\n| --- |\n| 1 |\n\nafter",
            "| A | B |\n| --- | --- |\n| only |\n| 1 | 2 | 3 |",
            // 分隔行没到齐、未收口、被空行收口三种表格中间态。
            "| Name | Status |\n| --",
            "| Name | Status |\n| --- | --- |\n| A | done |",
            "| Name | Status |\n| --- | --- |\n| A | done |\n",
            "| Name | Status |\n| --- | --- |\n| A | done |\n\nafter",
            // 省略首尾管道的表格行。
            "A | B\n--- | ---\n1 | 2\n\nend",
            // 管道候选跨空行：是否吞掉取决于后文，切点不能越过它。
            "| a |\n\n| b |",
            "| a |\n\n| b |\nreal",
            "Intro\n\n| a |\n",
            "Intro\n\n| a |\nreal",
            // 围栏：已闭合、未闭合、内部含空行、连续两个围栏。
            "```java ChatPanel.java\nif (a) {\n    b();\n}\n```\n\nafter",
            "```\n\nx\n```",
            "```java\nint a = 1;",
            "```\nopen\n\nstill code\n\n```\n\npara",
            "```\nfirst\n```\n\n```\nsecond\n```\n\nend",
            // 表格被非表格行收口，而不是空行。
            "A | B\n--- | ---\n1 | 2\nreal\n\nnext",
            // 列表缩进栈被标题 / 围栏清空：后面的深缩进列表从顶层重新开始。
            "- a\n- b\n\n### H\n\n    - after heading",
            "```\ncode\n```\n\n    - after fence",
            // 末尾连续空行。
            "alpha\n\n\n",
            // 段落里夹竖线 / 行内代码里的竖线。
            "use a | b in prose\n\nnext",
            "use `a|b` inline\n\nnext",
            // Windows 换行：分片可能把 \r 与 \n 拆到两片。
            "first\r\n\r\nsecond **bold**\r\n",
            // 混合长文。
            "# Title\n\nintro\n\n- one\n- two\n\n```py\nprint(1)\n```\n\n"
                    + "| A | B |\n| --- | --- |\n| 1 | 2 |\n\nclosing");

    /** 单字符逐片追加，每一步都与全文解析一致；定稿结果也一致。 */
    @Test
    @DisplayName("Incremental parse matches full parse after every chunk")
    void incrementalMatchesFullParseAfterEveryChunk() {
        for (String markdown : CORPUS) {
            MarkdownStreamParser parser = new MarkdownStreamParser();
            for (int index = 0; index < markdown.length(); index++) {
                parser.append(markdown.substring(index, index + 1));
                assertStreamingMatches(markdown, parser);
            }
            assertEquals(markdown.replace("\r\n", "\n"), parser.text(),
                    "accumulated text must round-trip (line endings normalized)");
            assertEquals(MarkdownParser.parse(markdown, false), parser.blocks(false),
                    "final parse must match the whole-text parse for: " + escape(markdown));
        }
    }

    /** 不规则分片（1–13 字符）同样必须一致。 */
    @Test
    @DisplayName("Incremental parse matches full parse for uneven chunk sizes")
    void incrementalMatchesFullParseForUnevenChunks() {
        for (String markdown : CORPUS) {
            MarkdownStreamParser parser = new MarkdownStreamParser();
            int index = 0;
            int size = 1;
            while (index < markdown.length()) {
                int end = Math.min(markdown.length(), index + size);
                parser.append(markdown.substring(index, end));
                assertStreamingMatches(markdown, parser);
                index = end;
                size = size == 13 ? 1 : size + 1;
            }
            assertEquals(MarkdownParser.parse(markdown, false), parser.blocks(false),
                    "final parse must match for: " + escape(markdown));
        }
    }

    /** 已经切出去的前缀块对象必须复用，不能每片重新解析。 */
    @Test
    @DisplayName("Committed prefix blocks are reused across appends")
    void committedPrefixIsReused() {
        MarkdownStreamParser parser = new MarkdownStreamParser();
        parser.append("first\n\n");
        List<MarkdownBlock> first = parser.blocks(true);
        assertEquals(1, first.size());
        MarkdownBlock stable = first.get(0);

        parser.append("second\n\n");
        List<MarkdownBlock> second = parser.blocks(true);
        assertEquals(2, second.size());
        assertSame(stable, second.get(0), "first paragraph must not be re-parsed");
        MarkdownBlock secondBlock = second.get(1);

        parser.append("third");
        List<MarkdownBlock> third = parser.blocks(true);
        assertEquals(3, third.size());
        assertSame(stable, third.get(0));
        assertSame(secondBlock, third.get(1), "second paragraph must not be re-parsed");
    }

    /** 空行不会清空列表缩进栈：跨空行续写的嵌套层级不能变浅。 */
    @Test
    @DisplayName("Nested list depth survives a blank line")
    void nestedListDepthSurvivesBlankLine() {
        MarkdownStreamParser parser = new MarkdownStreamParser();
        parser.append("- top\n  - child\n\n    - grandchild after blank");
        List<MarkdownBlock> blocks = parser.blocks(true);
        assertEquals(3, blocks.size());
        assertEquals(0, assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(0)).depth());
        assertEquals(1, assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(1)).depth());
        assertEquals(2, assertInstanceOf(MarkdownBlock.ListItem.class, blocks.get(2)).depth());
    }

    /** 随机行序列 + 随机分片：覆盖语料没穷举到的组合。 */
    @Test
    @DisplayName("Random line sequences stay equivalent under random chunking")
    void randomLineSequencesStayEquivalent() {
        String[] tokens = {
                "", "text", "more text", "# Heading", "## Sub", "- item", "  - nested",
                "    - deeper", "1. one", "2. two", "> quote", "a | b", "| a | b |",
                "| --- | --- |", "| 1 | 2 |", "```", "```java", "code line", "  continued",
                "**bold**", "`code`", "\t- tabbed", "", ""
        };
        java.util.Random random = new java.util.Random(20261208L);
        for (int round = 0; round < 120; round++) {
            StringBuilder text = new StringBuilder();
            int lines = random.nextInt(12);
            for (int line = 0; line < lines; line++) {
                if (line > 0) {
                    text.append('\n');
                }
                text.append(tokens[random.nextInt(tokens.length)]);
            }
            String markdown = text.toString();
            MarkdownStreamParser parser = new MarkdownStreamParser();
            int index = 0;
            while (index < markdown.length()) {
                int end = Math.min(markdown.length(), index + 1 + random.nextInt(5));
                parser.append(markdown.substring(index, end));
                assertEquals(MarkdownParser.parse(parser.text(), true), parser.blocks(true),
                        "streaming mismatch for: " + escape(markdown));
                index = end;
            }
            assertEquals(MarkdownParser.parse(markdown, false), parser.blocks(false),
                    "final mismatch for: " + escape(markdown));
        }
    }

    /** 断言当前累积文本的流式解析结果与全文解析一致。 */
    private static void assertStreamingMatches(String markdown, MarkdownStreamParser parser) {
        assertEquals(MarkdownParser.parse(parser.text(), true), parser.blocks(true),
                "streaming parse mismatch after chunk for: " + escape(markdown));
    }

    /** 把换行显示出来，失败信息才看得懂。 */
    private static String escape(String text) {
        return text.replace("\n", "\\n");
    }
}
