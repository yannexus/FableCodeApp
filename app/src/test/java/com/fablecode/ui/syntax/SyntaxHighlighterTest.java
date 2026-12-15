package com.fablecode.ui.syntax;

import com.fablecode.ui.syntax.SyntaxHighlighter.Span;
import com.fablecode.ui.syntax.SyntaxHighlighter.TokenType;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 语法着色：片段拼回原文、关键字 / 注释 / 字符串 / 数字分类正确、未知语言不乱猜注释。
 */
class SyntaxHighlighterTest {

    /** 各种语言下，片段拼接都必须等于原文（复制与选区依赖这个契约）。 */
    @Test
    void spansAlwaysReassembleInput() {
        List<String> samples = List.of(
            "class A { // hi\n  String s = \"x//y\"; /* b */ int n = 42; }",
            "def f(x):\n    \"\"\"doc\n    more\"\"\"\n    return x + 1  # note",
            "SELECT * FROM t WHERE id = 1 -- note",
            "#!/bin/bash\nfor f in *.md; do echo \"$f\"; done",
            "{\"a\": [1, 2.5, true, null]}",
            "<div class=\"x\"><!-- c -->text</div>",
            "a: 1 # yaml\nb: \"two\"",
            "fn main() { let x = Some(1); }",
            "plain text with \"quotes\" and 12",
            "中文注释 // 混排\nemoji 🚀 42",
            ""
        );
        for (String language : List.of("java", "python", "sql", "bash", "json", "html", "yaml",
            "rust", "text", "kotlin", "unknown-lang")) {
            for (String sample : samples) {
                String joined = String.join("", SyntaxHighlighter.highlight(language, sample)
                    .stream().map(Span::text).toList());
                assertEquals(sample, joined, language + " must round-trip");
            }
        }
    }

    /** Java：关键字、注释、字符串、数字各归其类，URL 里的 // 不被当注释。 */
    @Test
    void classifiesJavaTokens() {
        List<Span> spans = SyntaxHighlighter.highlight("java",
            "class A { String url = \"https://a\"; } // note\nint n = 42;");

        assertHas(spans, "class", TokenType.KEYWORD);
        assertTrue(spans.stream().anyMatch(span -> span.type() == TokenType.PLAIN
            && span.text().contains("String")), "type name stays plain");
        assertHas(spans, "int", TokenType.KEYWORD);
        assertHas(spans, "\"https://a\"", TokenType.STRING);
        assertHas(spans, "// note", TokenType.COMMENT);
        assertHas(spans, "42", TokenType.NUMBER);
        for (Span span : spans) {
            assertFalse(span.type() == TokenType.COMMENT && span.text().contains("https"),
                "URL inside string must not become a comment");
        }
    }

    /** Python 三引号字符串跨行，且内部的 # 不触发注释。 */
    @Test
    void classifiesPythonTripleQuotedString() {
        List<Span> spans = SyntaxHighlighter.highlight("python",
            "def f():\n    \"\"\"doc # not comment\n    end\"\"\"\n    return 1  # real");

        assertHas(spans, "def", TokenType.KEYWORD);
        assertTrue(spans.stream().anyMatch(span -> span.type() == TokenType.STRING
            && span.text().startsWith("\"\"\"doc # not comment")), "triple-quoted docstring");
        assertHas(spans, "# real", TokenType.COMMENT);
    }

    /** SQL 关键字大小写不敏感，-- 注释到行尾。 */
    @Test
    void classifiesSqlCaseInsensitively() {
        List<Span> spans = SyntaxHighlighter.highlight("sql",
            "SELECT id FROM t -- pick\nwhere Name = 'x'");

        assertHas(spans, "SELECT", TokenType.KEYWORD);
        assertHas(spans, "where", TokenType.KEYWORD);
        assertHas(spans, "'x'", TokenType.STRING);
        assertHas(spans, "-- pick", TokenType.COMMENT);
    }

    /** JSON 只认 true / false / null 与字符串，不把键名之外的东西乱涂。 */
    @Test
    void classifiesJsonLiterals() {
        List<Span> spans = SyntaxHighlighter.highlight("json",
            "{\"ok\": true, \"n\": 3}");

        assertHas(spans, "true", TokenType.KEYWORD);
        assertHas(spans, "\"ok\"", TokenType.STRING);
        assertHas(spans, "3", TokenType.NUMBER);
    }

    /** 未知语言不猜注释：{@code //} 保持普通文本，避免把路径整段灰掉。 */
    @Test
    void unknownLanguageKeepsSlashSlashPlain() {
        List<Span> spans = SyntaxHighlighter.highlight("mystery",
            "path // still text");

        assertTrue(spans.stream().allMatch(span -> span.type() != TokenType.COMMENT));
    }

    /** 空输入给出一个空片段，调用方不必处理 null。 */
    @Test
    void emptyInputYieldsSingleEmptySpan() {
        List<Span> spans = SyntaxHighlighter.highlight("java", "");
        assertEquals(1, spans.size());
        assertEquals("", spans.getFirst().text());
        assertEquals(TokenType.PLAIN, spans.getFirst().type());
    }

    /** 断言存在指定片段。 */
    private static void assertHas(List<Span> spans, String text, TokenType type) {
        assertTrue(spans.stream().anyMatch(span -> span.type() == type && span.text().equals(text)),
            "expected " + type + " '" + text + "' in " + spans);
    }
}
