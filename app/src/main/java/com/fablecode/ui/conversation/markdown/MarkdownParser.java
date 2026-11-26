package com.fablecode.ui.conversation.markdown;

import java.util.ArrayList;
import java.util.List;

/**
 * 首期 Markdown 子集解析器：把 Agent 正文切成块与行内片段。
 *
 * <p>支持范围严格按 {@code docs/UI_DESIGN.md} §6.2：段落、标题、无序/有序列表、
 * 围栏代码块，行内支持反引号代码与双星号加粗。其余语法（链接、图片、表格、引用、
 * 斜体、删除线）不解释、不吞内容，按原样留在普通文本里——「读得懂」优先于「渲染全」。</p>
 *
 * <p><b>流式容忍</b>：不完整的输入（末尾只有 {@code ```}、行内标记只有左半）必须能解析出
 * 结果而不是抛异常；未闭合的围栏按「到文末为止」处理，这样增量到达时先按代码块显示，
 * 闭合后再收口，不会出现文字跳动到段落里再跳回去。</p>
 *
 * <p>本类无状态、线程安全，纯函数式：相同输入必得相同输出。</p>
 */
public final class MarkdownParser {

    /** 围栏标记（三个反引号）。 */
    private static final String FENCE = "```";

    /** 行内代码标记（单个反引号）。 */
    private static final String BACKTICK = "`";

    /** 加粗标记（双星号）。 */
    private static final String BOLD = "**";

    /** 标题前缀（只识别三级以内，与原型 h3 层级一致）。 */
    private static final String HEADING_PREFIX = "#";

    /** 无序列表前缀。 */
    private static final String[] BULLET_PREFIXES = {"- ", "* ", "+ "};

    /** 有序列表的最小判定长度（"{数字}. " 至少 3 个字符）。 */
    private static final int MIN_ORDERED_PREFIX = 3;

    /** 工具类禁止实例化。 */
    private MarkdownParser() {
    }

    /**
     * 解析整段 Markdown 文本。
     *
     * @param markdown 原文，可为 null 或空串
     * @return 块列表；空输入返回空列表（不返回只有一个空段落的列表）
     */
    public static List<MarkdownBlock> parse(String markdown) {
        List<MarkdownBlock> blocks = new ArrayList<>();
        if (markdown == null || markdown.isEmpty()) {
            return blocks;
        }
        String[] lines = markdown.split("\r?\n", -1);
        List<String> paragraph = new ArrayList<>();
        // 「上一块是可续写的列表项」：只由紧邻的列表项行置真，空行 / 标题 / 围栏都置假。
        // 不能拿有序序号当判据——无序列表项的缩进续行同样要并进上一项，否则会被拆成独立段落。
        boolean listContinuation = false;
        int index = 0;
        while (index < lines.length) {
            String line = lines[index];
            String trimmed = line.strip();

            if (trimmed.startsWith(FENCE)) {
                flushParagraph(blocks, paragraph);
                index = readFence(lines, index, blocks);
                listContinuation = false;
                continue;
            }
            if (trimmed.isEmpty()) {
                flushParagraph(blocks, paragraph);
                listContinuation = false;
                index++;
                continue;
            }
            int headingLevel = headingLevel(trimmed);
            if (headingLevel > 0) {
                flushParagraph(blocks, paragraph);
                String content = trimmed.substring(headingLevel).strip();
                blocks.add(new MarkdownBlock.Heading(inline(content)));
                listContinuation = false;
                index++;
                continue;
            }
            String bullet = bulletContent(line);
            if (bullet != null) {
                flushParagraph(blocks, paragraph);
                blocks.add(new MarkdownBlock.ListItem(false, 0, inline(bullet)));
                listContinuation = true;
                index++;
                continue;
            }
            int orderedNumber = orderedNumber(line);
            if (orderedNumber > 0) {
                flushParagraph(blocks, paragraph);
                String content = orderedContent(line);
                blocks.add(new MarkdownBlock.ListItem(true, orderedNumber, inline(content)));
                listContinuation = true;
                index++;
                continue;
            }
            // 续行：紧跟在列表项之后的文本并入上一项（含缩进续行），避免长列表项被拆成段落。
            if (!paragraph.isEmpty() || blocks.isEmpty()) {
                paragraph.add(trimmed);
            } else {
                MarkdownBlock last = blocks.get(blocks.size() - 1);
                if (last instanceof MarkdownBlock.ListItem item && listContinuation) {
                    blocks.set(blocks.size() - 1, new MarkdownBlock.ListItem(item.ordered(),
                            item.index(), concat(item.inlines(), inline(trimmed))));
                } else {
                    paragraph.add(trimmed);
                }
            }
            index++;
        }
        flushParagraph(blocks, paragraph);
        return List.copyOf(blocks);
    }

    /**
     * 解析一段行内文本为片段列表。
     *
     * @param text 单行文本，可为 null
     * @return 片段列表；空输入返回空列表
     */
    public static List<MarkdownInline> inline(String text) {
        List<MarkdownInline> result = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return result;
        }
        StringBuilder plain = new StringBuilder();
        int cursor = 0;
        while (cursor < text.length()) {
            char current = text.charAt(cursor);
            if (current == '`') {
                int end = text.indexOf('`', cursor + 1);
                if (end > cursor + 1) {
                    flushPlain(result, plain);
                    result.add(new MarkdownInline.Code(text.substring(cursor + 1, end)));
                    cursor = end + 1;
                    continue;
                }
                // 未闭合反引号：按普通字符继续，流式增量期间不能吞掉后文。
                plain.append(current);
                cursor++;
                continue;
            }
            if (text.startsWith(BOLD, cursor)) {
                int end = text.indexOf(BOLD, cursor + BOLD.length());
                if (end > cursor + BOLD.length()) {
                    flushPlain(result, plain);
                    result.add(new MarkdownInline.Bold(text.substring(cursor + BOLD.length(), end)));
                    cursor = end + BOLD.length();
                    continue;
                }
                plain.append(BOLD);
                cursor += BOLD.length();
                continue;
            }
            plain.append(current);
            cursor++;
        }
        flushPlain(result, plain);
        return List.copyOf(result);
    }

    /**
     * 读取一个围栏代码块并写入块列表。
     *
     * @param lines  全部行
     * @param start  围栏起始行下标
     * @param blocks 输出列表
     * @return 围栏之后的第一行下标
     */
    private static int readFence(String[] lines, int start, List<MarkdownBlock> blocks) {
        String header = lines[start].strip().substring(FENCE.length()).strip();
        String language = "";
        String title = "";
        if (!header.isEmpty()) {
            // 头部形如 "java file=ChatPanel.java" 或 "java ChatPanel.java"：第一个词是语言，
            // 其余按「标题」展示，具体约定见 UI_DESIGN §6.2（头部含文件名 + 语言标签）。
            int space = header.indexOf(' ');
            if (space < 0) {
                language = header;
            } else {
                language = header.substring(0, space);
                title = header.substring(space + 1).strip();
            }
        }
        StringBuilder code = new StringBuilder();
        int index = start + 1;
        // 用「是否已是第一行」判断换行，不能看 code 长度：首行为空行时长度仍为 0，
        // 会把开头的空行吞掉（Agent 输出的脚本 / diff 常以空行开头）。
        boolean firstLine = true;
        while (index < lines.length) {
            if (lines[index].strip().startsWith(FENCE)) {
                index++;
                break;
            }
            if (!firstLine) {
                code.append('\n');
            }
            code.append(lines[index]);
            firstLine = false;
            index++;
        }
        blocks.add(new MarkdownBlock.CodeFence(language, title, code.toString()));
        return index;
    }

    /**
     * 判断标题层级。
     *
     * @param trimmed 已去除首尾空白的行
     * @return 1–3 表示标题层级，0 表示不是标题
     */
    private static int headingLevel(String trimmed) {
        int level = 0;
        while (level < trimmed.length() && level < 3 && trimmed.charAt(level) == '#') {
            level++;
        }
        if (level == 0 || level >= trimmed.length() || trimmed.charAt(level) != ' ') {
            return 0;
        }
        return level;
    }

    /**
     * 取无序列表项内容。
     *
     * @param line 原行
     * @return 内容（不含前缀）；不是无序列表项时返回 null
     */
    private static String bulletContent(String line) {
        String stripped = line.stripLeading();
        for (String prefix : BULLET_PREFIXES) {
            if (stripped.startsWith(prefix)) {
                return stripped.substring(prefix.length()).strip();
            }
        }
        return null;
    }

    /**
     * 取有序列表项的序号。
     *
     * @param line 原行
     * @return 序号（从 1 开始）；不是有序列表项时返回 0
     */
    private static int orderedNumber(String line) {
        String stripped = line.stripLeading();
        if (stripped.length() < MIN_ORDERED_PREFIX) {
            return 0;
        }
        int digits = 0;
        while (digits < stripped.length() && Character.isDigit(stripped.charAt(digits))) {
            digits++;
        }
        if (digits == 0 || digits + 1 >= stripped.length()) {
            return 0;
        }
        if (stripped.charAt(digits) != '.' || stripped.charAt(digits + 1) != ' ') {
            return 0;
        }
        try {
            return Integer.parseInt(stripped.substring(0, digits));
        } catch (NumberFormatException e) {
            // 位数溢出（如极长的数字）按非列表处理，不能因为脏数据让整段渲染失败。
            return 0;
        }
    }

    /**
     * 取有序列表项内容。
     *
     * @param line 原行
     * @return 内容（不含 "n. " 前缀）
     */
    private static String orderedContent(String line) {
        String stripped = line.stripLeading();
        int digits = 0;
        while (digits < stripped.length() && Character.isDigit(stripped.charAt(digits))) {
            digits++;
        }
        return stripped.substring(digits + 2).strip();
    }

    /**
     * 把当前累积的段落行合并成一个段落块。
     *
     * @param blocks    输出列表
     * @param paragraph 段落行缓冲
     */
    private static void flushParagraph(List<MarkdownBlock> blocks, List<String> paragraph) {
        if (paragraph.isEmpty()) {
            return;
        }
        // 软换行合并成空格：Markdown 的段内换行不产生视觉换行。
        String joined = String.join(" ", paragraph);
        paragraph.clear();
        List<MarkdownInline> inlines = inline(joined);
        if (!inlines.isEmpty()) {
            blocks.add(new MarkdownBlock.Paragraph(inlines));
        }
    }

    /**
     * 把累积的纯文本写入结果列表。
     *
     * @param result 输出列表
     * @param plain  纯文本缓冲
     */
    private static void flushPlain(List<MarkdownInline> result, StringBuilder plain) {
        if (plain.isEmpty()) {
            return;
        }
        result.add(new MarkdownInline.Text(plain.toString()));
        plain.setLength(0);
    }

    /**
     * 拼接两段行内片段（列表项续行使用）。
     *
     * @param first  前段
     * @param second 后段
     * @return 拼接结果
     */
    private static List<MarkdownInline> concat(List<MarkdownInline> first, List<MarkdownInline> second) {
        List<MarkdownInline> merged = new ArrayList<>(first.size() + second.size() + 1);
        merged.addAll(first);
        merged.add(new MarkdownInline.Text(" "));
        merged.addAll(second);
        return List.copyOf(merged);
    }
}
