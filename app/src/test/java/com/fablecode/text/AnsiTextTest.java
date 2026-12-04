package com.fablecode.text;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AnsiText} 的行为约束：去掉终端控制序列，保留可打印内容。
 */
class AnsiTextTest {

    /** SGR 颜色码整段移除，前后文字按原顺序拼接。 */
    @Test
    void stripsSgrColors() {
        assertEquals("if: error", AnsiText.strip("\u001B[31;1mif: \u001B[0merror"));
        assertEquals("ok", AnsiText.strip("\u001B[32mok\u001B[m"));
    }

    /** 擦除行、移动光标这类 CSI 序列同样移除，不留下可见字符。 */
    @Test
    void stripsCursorAndEraseSequences() {
        assertEquals("ab", AnsiText.strip("a\u001B[2K\u001B[1Gb"));
        assertEquals("x", AnsiText.strip("\u001B[?25lx"));
    }

    /** OSC 8 超链接（BEL 结尾）只保留链接文字。 */
    @Test
    void stripsOscHyperlinkEndedByBell() {
        assertEquals("docs", AnsiText.strip("\u001B]8;;https://example.com\u0007docs\u001B]8;;\u0007"));
    }

    /** OSC 以字符串终止符（ESC 反斜杠）结尾时也要整段吃掉。 */
    @Test
    void stripsOscEndedByStringTerminator() {
        assertEquals("text", AnsiText.strip("\u001B]0;window title\u001B\\text"));
    }

    /** DCS 这类字符串序列与两字节 / 带中间字节的转义都要移除。 */
    @Test
    void stripsDcsAndShortEscapes() {
        assertEquals("ok", AnsiText.strip("\u001BP1;2|payload\u001B\\ok"));
        assertEquals("ab", AnsiText.strip("a\u001Bcb"));
        assertEquals("ab", AnsiText.strip("a\u001B(Bb"));
    }

    /** 输出被截断在转义序列中间时，残段整段丢弃，不能把半截参数画出来。 */
    @Test
    void dropsTruncatedEscapeTail() {
        assertEquals("abc", AnsiText.strip("abc\u001B[31"));
        assertEquals("abc", AnsiText.strip("abc\u001B]8;;http://x"));
    }

    /** CR 与 CRLF 统一成 LF：终端里的「回车覆盖」在静态文本里没有意义。 */
    @Test
    void normalizesCarriageReturns() {
        assertEquals("a\nb\nc", AnsiText.strip("a\r\nb\rc"));
    }

    /** 其余控制字符丢弃，换行与制表符保留。 */
    @Test
    void dropsInvisibleControlsButKeepsLayout() {
        assertEquals("abc", AnsiText.strip("\u0000a\u0007b\u007F\u0085c"));
        assertEquals("a\tb\nc", AnsiText.strip("a\tb\nc"));
    }

    /** 中日韩、emoji、组合符原样保留。 */
    @Test
    void keepsPrintableText() {
        String value = "中文 English 😀 e\u0301 \uD83D\uDC68\u200D\uD83D\uDCBB";
        assertEquals(value, AnsiText.strip(value));
    }

    /** 空入参不会产生 null。 */
    @Test
    void handlesNullAndEmpty() {
        assertEquals("", AnsiText.strip(null));
        assertEquals("", AnsiText.strip(""));
    }

    /** 批量清洗保持条数、顺序与空行占位。 */
    @Test
    void stripAllKeepsOrderAndCount() {
        List<String> cleaned = AnsiText.stripAll(List.of("\u001B[31ma\u001B[0m", "", "b"));
        assertEquals(List.of("a", "", "b"), cleaned);
        assertTrue(AnsiText.stripAll(null).isEmpty());
    }

    /** 真实 PowerShell 表格输出（会话里出现过的形态）清洗后不再含转义码。 */
    @Test
    void cleansRealPowerShellTable() {
        String raw = "\u001B[32;1mName          \u001B[0m\u001B[32;1mSource   \u001B[0m\r\n"
                + "\u001B[32;1m----          \u001B[0m\u001B[32;1m------   \u001B[0m\r\n"
                + "pwsh.exe      D:\\PowerShell\\7\\pwsh.exe";
        String cleaned = AnsiText.strip(raw);

        assertFalse(cleaned.contains("\u001B"), "残留 ESC");
        assertFalse(cleaned.contains("[32;1m"), "残留 SGR 参数");
        assertTrue(cleaned.startsWith("Name"));
        assertTrue(cleaned.contains("pwsh.exe      D:\\PowerShell\\7\\pwsh.exe"));
        assertEquals(3, cleaned.split("\n", -1).length, "CRLF 只算一次换行");
    }
}