package com.fablecode.text;

import java.util.ArrayList;
import java.util.List;

/**
 * 终端文本清洗：剥离 ANSI 转义序列与不可见控制字符。
 *
 * <p>工具输出（PowerShell、bash、git、构建工具等）经常带 SGR 颜色、光标控制、
 * OSC 超链接等转义序列。这些字节在终端里有意义，但交给 JavaFX 的
 * {@code Label} / {@code Text} 只会画成 {@code [31;1m} 之类的乱码；控制字符还会
 * 被一起送进 DirectWrite 排版。展示前统一调用 {@link #strip(String)}。</p>
 *
 * <p>只做「去控制」这一件事：换行、制表符保留，其余字符（含 emoji、中日韩、
 * 组合符）原样返回；不做换行归一化以外的任何重排。</p>
 */
public final class AnsiText {

    /** 转义引导符 ESC（U+001B）。 */
    private static final char ESC = '\u001B';

    /** 响铃符 BEL（U+0007），OSC / DCS 的一种终止符。 */
    private static final char BEL = '\u0007';

    /** 单字节形式的 CSI（U+009B）。 */
    private static final char C1_CSI = '\u009B';

    /** 单字节形式的 OSC（U+009D）。 */
    private static final char C1_OSC = '\u009D';

    /** 工具类禁止实例化。 */
    private AnsiText() {
    }

    /**
     * 清洗一段终端文本。
     *
     * <p>规则：</p>
     * <ul>
     *   <li>整段去掉 CSI / OSC / DCS 等转义序列（含未写完的残段）；</li>
     *   <li>CR 与 CRLF 统一成 LF（终端的「回车覆盖」在静态文本里没有意义）；</li>
     *   <li>换行与制表符保留，其余 C0 / DEL / C1 控制字符丢弃；</li>
     *   <li>可打印字符原样保留。</li>
     * </ul>
     *
     * @param value 原始文本，可为 {@code null}
     * @return 清洗后的文本；{@code null} 返回空串
     */
    public static String strip(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder(value.length());
        int index = 0;
        while (index < value.length()) {
            char current = value.charAt(index);
            if (current == ESC) {
                index = skipEscape(value, index);
                continue;
            }
            if (current == C1_CSI) {
                index = skipCsi(value, index + 1);
                continue;
            }
            if (current == C1_OSC) {
                index = skipOsc(value, index + 1);
                continue;
            }
            if (current == '\r') {
                out.append('\n');
                index++;
                // CRLF 只算一次换行，避免详情里出现空行。
                if (index < value.length() && value.charAt(index) == '\n') {
                    index++;
                }
                continue;
            }
            if (current == '\n' || current == '\t') {
                out.append(current);
                index++;
                continue;
            }
            if (isInvisible(current)) {
                index++;
                continue;
            }
            out.append(current);
            index++;
        }
        return out.toString();
    }

    /**
     * 逐条清洗一组文本，保持顺序与条数不变。
     *
     * @param values 原始文本列表，可为 {@code null}
     * @return 清洗后的列表；入参为空时返回空列表
     */
    public static List<String> stripAll(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> cleaned = new ArrayList<>(values.size());
        for (String value : values) {
            cleaned.add(strip(value));
        }
        return cleaned;
    }

    /**
     * 跳过一段以 ESC 开头的转义序列。
     *
     * @param value 原始文本
     * @param index ESC 所在下标
     * @return 序列之后的下标；残段直接返回文本末尾
     */
    private static int skipEscape(String value, int index) {
        int next = index + 1;
        if (next >= value.length()) {
            return value.length();
        }
        char kind = value.charAt(next);
        if (kind == '[') {
            return skipCsi(value, next + 1);
        }
        if (kind == ']') {
            return skipOsc(value, next + 1);
        }
        if (kind == 'P' || kind == 'X' || kind == '^' || kind == '_') {
            return skipControlString(value, next + 1);
        }
        if (kind >= 0x20 && kind <= 0x2F) {
            // 中间字节（如 ESC ( B 的字符集选择）后面再跟一个终止字节。
            int cursor = next;
            while (cursor < value.length()
                    && value.charAt(cursor) >= 0x20 && value.charAt(cursor) <= 0x2F) {
                cursor++;
            }
            if (cursor < value.length()
                    && value.charAt(cursor) >= 0x30 && value.charAt(cursor) <= 0x7E) {
                cursor++;
            }
            return cursor;
        }
        if (kind >= 0x30 && kind <= 0x7E) {
            // 两字节转义，如 ESC c（复位）、ESC 7（保存光标）。
            return next + 1;
        }
        // 孤立的 ESC：只丢引导符，保留后面的正常字符。
        return next;
    }

    /**
     * 跳过 CSI 序列的剩余部分（引导符已消费）。
     *
     * @param value 原始文本
     * @param index 参数首字节下标
     * @return 终止字节之后的下标
     */
    private static int skipCsi(String value, int index) {
        int cursor = index;
        while (cursor < value.length()) {
            char current = value.charAt(cursor);
            if (current >= 0x40 && current <= 0x7E) {
                return cursor + 1;
            }
            cursor++;
        }
        return value.length();
    }

    /**
     * 跳过 OSC 序列（超链接、窗口标题等），终止符是 BEL 或 ST。
     *
     * @param value 原始文本
     * @param index 内容首字节下标
     * @return 终止符之后的下标
     */
    private static int skipOsc(String value, int index) {
        int cursor = index;
        while (cursor < value.length()) {
            char current = value.charAt(cursor);
            if (current == BEL) {
                return cursor + 1;
            }
            if (current == ESC && cursor + 1 < value.length() && value.charAt(cursor + 1) == '\\') {
                return cursor + 2;
            }
            cursor++;
        }
        return value.length();
    }

    /**
     * 跳过 DCS / SOS / PM / APC 这类字符串序列，终止符是 ST（容错接受 BEL）。
     *
     * @param value 原始文本
     * @param index 内容首字节下标
     * @return 终止符之后的下标
     */
    private static int skipControlString(String value, int index) {
        int cursor = index;
        while (cursor < value.length()) {
            char current = value.charAt(cursor);
            if (current == BEL) {
                return cursor + 1;
            }
            if (current == ESC && cursor + 1 < value.length() && value.charAt(cursor + 1) == '\\') {
                return cursor + 2;
            }
            cursor++;
        }
        return value.length();
    }

    /**
     * 是否为不该进入界面的不可见字符。
     *
     * <p>换行与制表符已在调用处单独放过，这里只剩其它 C0、DEL 与 C1。</p>
     *
     * @param value 字符
     * @return true 表示应丢弃
     */
    private static boolean isInvisible(char value) {
        return value < 0x20 || value == 0x7F || (value >= 0x80 && value <= 0x9F);
    }
}