package com.fablecode.ui.conversation.markdown;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 首期 Markdown 子集解析器：把 Agent 正文切成块与行内片段。
 *
 * <p>支持范围严格按 {@code docs/UI_DESIGN.md} §6.2：段落、标题、无序/有序列表、
 * 围栏代码块与 GFM 管道表格，行内支持反引号代码与双星号加粗。其余语法（链接、图片、
 * 引用、斜体、删除线、HTML 表格）不解释、不吞内容，按原样留在普通文本里——
 * 「读得懂」优先于「渲染全」。</p>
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

    /** 列表嵌套层级上限：超过后按同一层渲染，避免脏缩进把正文推到看不见。 */
    private static final int MAX_LIST_DEPTH = 4;

    /** 表格分隔行每列至少的连字符数（GFM 允许 1 个，这里收紧到 3 以避开普通文本里的竖线）。 */
    private static final int MIN_TABLE_DASHES = 3;

    /** 工具类禁止实例化。 */
    private MarkdownParser() {
    }

    /**
     * 解析整段 Markdown 文本（历史回放 / 已完成消息）。
     *
     * @param markdown 原文，可为 null 或空串
     * @return 块列表；空输入返回空列表（不返回只有一个空段落的列表）
     */
    public static List<MarkdownBlock> parse(String markdown) {
        return parse(markdown, false);
    }

    /**
     * 解析 Markdown 文本，可按流式规则暂缓未收口的表格。
     *
     * <p>流式模式下，末尾尚未出现分隔行的表格候选行、以及还没有被空行 / 非表格行收口的
     * 表格块都不产出块：前者避免把原始 {@code |} / {@code ---} 当普通段落显示，后者保证
     * 表格只在行数定稿后一次性挂出，不会随追加行把正文高度一路顶高。消息完成后用
     * {@code streaming=false} 再解析一次，未收口的表格按最终行数出现。</p>
     *
     * @param markdown 原文，可为 null 或空串
     * @param streaming true 表示流式解析
     * @return 块列表；空输入返回空列表
     */
    public static List<MarkdownBlock> parse(String markdown, boolean streaming) {
        if (markdown == null || markdown.isEmpty()) {
            return List.of();
        }
        String[] lines = markdown.split("\r?\n", -1);
        return parseLines(lines, 0, lines.length, streaming, new ArrayDeque<>()).blocks();
    }

    /**
     * 解析行数组的一个区间：供整段解析与流式增量解析共用。
     *
     * <p>区间可以不是整篇文本：流式增量解析会把已经收口、不会再被后文改变的前缀切出去，
     * 只把「可能还在变」的尾部交给这里。调用方必须保证区间起点是空行之后的中性位置
     * （段落已冲刷、不在围栏 / 表格里），并通过 {@code initialIndents} 传入上一段结束时
     * 的列表缩进栈——空行不会清空缩进栈，跨段续写列表时必须沿用。</p>
     *
     * @param lines          全部行（最后一行可以是尚未收口的半行）
     * @param from           起始行下标（含）
     * @param to             结束行下标（不含）
     * @param streaming      true 表示按流式规则暂缓未收口的表格 / 表格候选行
     * @param initialIndents 区间开始时的列表缩进栈（栈顶在前）；空栈表示全新上下文
     * @return 区间内产出的块与结束时的缩进栈
     */
    static Segment parseLines(String[] lines, int from, int to, boolean streaming,
            Deque<Integer> initialIndents) {
        List<MarkdownBlock> blocks = new ArrayList<>();
        List<String> paragraph = new ArrayList<>();
        // 「上一块是可续写的列表项」：只由紧邻的列表项行置真，空行 / 标题 / 围栏都置假。
        // 不能拿有序序号当判据——无序列表项的缩进续行同样要并进上一项，否则会被拆成独立段落。
        boolean listContinuation = false;
        // 当前列表上下文的缩进栈（栈顶是最近一项的行首空格数）；离开列表时清空。
        Deque<Integer> listIndents = new ArrayDeque<>(initialIndents);
        int index = from;
        while (index < to) {
            String line = lines[index];
            String trimmed = line.strip();

            if (trimmed.startsWith(FENCE)) {
                flushParagraph(blocks, paragraph);
                index = readFence(lines, index, to, blocks);
                listContinuation = false;
                listIndents.clear();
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
                listIndents.clear();
                index++;
                continue;
            }
            String bullet = bulletContent(line);
            if (bullet != null) {
                flushParagraph(blocks, paragraph);
                blocks.add(new MarkdownBlock.ListItem(false, 0, listDepth(line, listIndents),
                        inline(bullet)));
                listContinuation = true;
                index++;
                continue;
            }
            int orderedNumber = orderedNumber(line);
            if (orderedNumber > 0) {
                flushParagraph(blocks, paragraph);
                String content = orderedContent(line);
                blocks.add(new MarkdownBlock.ListItem(true, orderedNumber,
                        listDepth(line, listIndents), inline(content)));
                listContinuation = true;
                index++;
                continue;
            }
            int tableEnd = tableEnd(lines, index, to);
            if (tableEnd > 0) {
                flushParagraph(blocks, paragraph);
                listContinuation = false;
                listIndents.clear();
                if (streaming && tableOpenAtEof(tableEnd, lines, to)) {
                    // 表格仍处在流式末尾，后续可能还有数据行：先不挂出，避免高度逐行增长。
                    index = to;
                    continue;
                }
                blocks.add(parseTable(lines, index, tableEnd));
                index = tableEnd;
                continue;
            }
            if (streaming && pendingTable(lines, index, to)) {
                // 表头 / 分隔行尚未到齐：候选表格行先不出块，不能让原始管道字符落到段落里。
                flushParagraph(blocks, paragraph);
                listContinuation = false;
                listIndents.clear();
                index = to;
                continue;
            }
            // 续行：紧跟在列表项之后的文本并入上一项（含缩进续行），避免长列表项被拆成段落。
            if (!paragraph.isEmpty() || blocks.isEmpty()) {
                listIndents.clear();
                paragraph.add(trimmed);
            } else {
                MarkdownBlock last = blocks.get(blocks.size() - 1);
                if (last instanceof MarkdownBlock.ListItem item && listContinuation) {
                    blocks.set(blocks.size() - 1, new MarkdownBlock.ListItem(item.ordered(),
                            item.index(), item.depth(), concat(item.inlines(), inline(trimmed))));
                } else {
                    listIndents.clear();
                    paragraph.add(trimmed);
                }
            }
            index++;
        }
        flushParagraph(blocks, paragraph);
        return new Segment(List.copyOf(blocks), List.copyOf(listIndents));
    }

    /**
     * 该行是否会开启 / 关闭围栏代码块（与解析循环的判定一致）。
     *
     * @param line 原行
     * @return true 表示去掉首尾空白后以三个反引号开头
     */
    static boolean isFenceLine(String line) {
        return line.strip().startsWith(FENCE);
    }

    /**
     * 一次分段解析的结果。
     *
     * @param blocks      区间内产出的块
     * @param listIndents 区间结束时的列表缩进栈（栈顶在前）
     */
    record Segment(List<MarkdownBlock> blocks, List<Integer> listIndents) {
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
     * 判断从某行开始是否是一张 GFM 管道表格，并返回表格结束后的行下标。
     *
     * <p>必须同时满足：表头行含未转义竖线、下一行是合法的分隔行、两者列数一致。
     * 只满足「有竖线」不够，否则普通文本里的 `a | b` 会被误判成表格。</p>
     *
     * @param lines 全部行
     * @param start 表头行下标
     * @param to    可读取到的结束行下标（不含）
     * @return 表格之后的第一行下标；不是表格时返回 -1
     */
    private static int tableEnd(String[] lines, int start, int to) {
        if (start + 1 >= to) {
            return -1;
        }
        List<String> header = splitTableRow(lines[start]);
        List<String> delimiter = splitTableRow(lines[start + 1]);
        if (header == null || delimiter == null || header.size() != delimiter.size()
                || parseAlignments(delimiter) == null) {
            return -1;
        }
        int index = start + 2;
        while (index < to) {
            String line = lines[index];
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith(FENCE)) {
                break;
            }
            List<String> cells = splitTableRow(line);
            if (cells == null) {
                break;
            }
            index++;
        }
        return index;
    }

    /**
     * 表格是否仍处于流式末尾：没有收口行，或只有最后一个换行带来的空行。
     *
     * <p>单个换行不是空行：{@code | a |\n} 只说明这一行结束了，下一片仍可能是
     * {@code | b |}；真正收口要等第二个换行（空行）或非表格行。否则表格会在
     * 每个分片末尾被误判成已定稿，然后又被下一行撑高。</p>
     *
     * @param end   {@link #tableEnd(String[], int, int)} 返回的下标
     * @param lines 全部行
     * @param to    可读取到的结束行下标（不含）
     * @return true 表示尚未收口
     */
    private static boolean tableOpenAtEof(int end, String[] lines, int to) {
        if (end >= to) {
            return true;
        }
        return end == to - 1 && lines[end].isBlank();
    }

    /**
     * 流式末尾是否是尚未成形的表格候选：从该行到文末的每个非空行都以 {@code |} 开头。
     *
     * <p>只用于 {@code streaming=true}：这种候选行如果按普通段落渲染，用户会先看到一串
     * {@code | File | Change |} 与 {@code | --- | --- |}，分隔行到齐后又突然变成表格。
     * 要求所有剩余非空行都以竖线开头，避免把普通句子里的单个 {@code a | b} 误吞。</p>
     *
     * @param lines 全部行
     * @param start 候选起始行下标
     * @param to    可读取到的结束行下标（不含）
     * @return true 表示应暂缓显示
     */
    private static boolean pendingTable(String[] lines, int start, int to) {
        String first = lines[start].strip();
        if (!first.startsWith("|")) {
            return false;
        }
        for (int index = start; index < to; index++) {
            String trimmed = lines[index].strip();
            if (!trimmed.isEmpty() && !trimmed.startsWith("|")) {
                return false;
            }
        }
        return true;
    }

    /**
     * 把一张已识别的表格解析成块。
     *
     * @param lines 全部行
     * @param start 表头行下标
     * @param end   表格之后的第一行下标
     * @return 表格块
     */
    private static MarkdownBlock.Table parseTable(String[] lines, int start, int end) {
        List<String> headerCells = splitTableRow(lines[start]);
        List<MarkdownBlock.Align> aligns = parseAlignments(splitTableRow(lines[start + 1]));
        int columns = headerCells.size();
        List<List<MarkdownInline>> header = tableRow(headerCells, columns);
        List<List<List<MarkdownInline>>> rows = new ArrayList<>();
        for (int index = start + 2; index < end; index++) {
            List<String> cells = splitTableRow(lines[index]);
            if (cells != null) {
                rows.add(tableRow(cells, columns));
            }
        }
        return new MarkdownBlock.Table(header, rows, aligns);
    }

    /**
     * 解析分隔行的列对齐。
     *
     * @param cells 分隔行单元格
     * @return 每列对齐；任一格不是合法分隔符时返回 null
     */
    private static List<MarkdownBlock.Align> parseAlignments(List<String> cells) {
        List<MarkdownBlock.Align> aligns = new ArrayList<>(cells.size());
        for (String raw : cells) {
            String value = raw.strip();
            boolean left = value.startsWith(":");
            boolean right = value.endsWith(":");
            String dashes = value;
            if (left) {
                dashes = dashes.substring(1);
            }
            if (right && !dashes.isEmpty()) {
                dashes = dashes.substring(0, dashes.length() - 1);
            }
            if (dashes.length() < MIN_TABLE_DASHES) {
                return null;
            }
            for (int index = 0; index < dashes.length(); index++) {
                if (dashes.charAt(index) != '-') {
                    return null;
                }
            }
            aligns.add(left && right ? MarkdownBlock.Align.CENTER
                    : right ? MarkdownBlock.Align.RIGHT : MarkdownBlock.Align.LEFT);
        }
        return List.copyOf(aligns);
    }

    /**
     * 按未转义、且不在行内代码里的竖线切分表格行。
     *
     * <p>首尾管道可省略；`\|` 还原成普通竖线；行内代码里的 `|` 不参与分列，
     * 否则 `` `a|b` `` 会被拆成两格。列数不足由调用方补空、超出的列由调用方截断。</p>
     *
     * @param line 原行
     * @return 单元格文本；没有任何未转义竖线时返回 null
     */
    private static List<String> splitTableRow(String line) {
        if (!hasTablePipe(line)) {
            return null;
        }
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        int index = 0;
        while (index < line.length()) {
            char current = line.charAt(index);
            if (current == '\\' && index + 1 < line.length() && line.charAt(index + 1) == '|') {
                cell.append('|');
                index += 2;
                continue;
            }
            if (current == '`') {
                int run = runLength(line, index);
                int close = findRun(line, index + run, run);
                if (close >= 0) {
                    cell.append(line, index, close + run);
                    index = close + run;
                    continue;
                }
                cell.append(line, index, index + run);
                index += run;
                continue;
            }
            if (current == '|') {
                cells.add(cell.toString().strip());
                cell.setLength(0);
                index++;
                continue;
            }
            cell.append(current);
            index++;
        }
        cells.add(cell.toString().strip());
        String leading = line.stripLeading();
        if (!cells.isEmpty() && cells.getFirst().isEmpty() && leading.startsWith("|")) {
            cells.removeFirst();
        }
        if (!cells.isEmpty() && cells.getLast().isEmpty() && endsWithUnescapedPipe(line)) {
            cells.removeLast();
        }
        return cells.isEmpty() ? null : List.copyOf(cells);
    }

    /**
     * 该行是否含未转义、且不在行内代码里的竖线。
     *
     * @param line 原行
     * @return true 表示含表格分列竖线
     */
    private static boolean hasTablePipe(String line) {
        int index = 0;
        while (index < line.length()) {
            char current = line.charAt(index);
            if (current == '\\' && index + 1 < line.length() && line.charAt(index + 1) == '|') {
                index += 2;
                continue;
            }
            if (current == '`') {
                int run = runLength(line, index);
                int close = findRun(line, index + run, run);
                if (close >= 0) {
                    index = close + run;
                    continue;
                }
                index += run;
                continue;
            }
            if (current == '|') {
                return true;
            }
            index++;
        }
        return false;
    }

    /**
     * 从指定位置开始数连续反引号的数量。
     *
     * @param text  文本
     * @param start 起始下标
     * @return 连续数量
     */
    private static int runLength(String text, int start) {
        int end = start;
        while (end < text.length() && text.charAt(end) == '`') {
            end++;
        }
        return end - start;
    }

    /**
     * 查找与指定长度相同的反引号串。
     *
     * @param text   文本
     * @param from   起始下标
     * @param length 反引号数量
     * @return 起始下标；找不到时返回 -1
     */
    private static int findRun(String text, int from, int length) {
        int index = from;
        while (index < text.length()) {
            if (text.charAt(index) == '`') {
                int run = runLength(text, index);
                if (run == length) {
                    return index;
                }
                index += run;
            } else {
                index++;
            }
        }
        return -1;
    }

    /**
     * 行尾是否是未转义的竖线（用于去掉首尾管道产生的空单元格）。
     *
     * @param line 原行
     * @return true 表示以未转义竖线结尾
     */
    private static boolean endsWithUnescapedPipe(String line) {
        String stripped = line.stripTrailing();
        if (stripped.isEmpty() || stripped.charAt(stripped.length() - 1) != '|') {
            return false;
        }
        int backslashes = 0;
        for (int index = stripped.length() - 2; index >= 0 && stripped.charAt(index) == '\\'; index--) {
            backslashes++;
        }
        return backslashes % 2 == 0;
    }

    /**
     * 把一行单元格文本补 / 截断到表头列数，并解析行内片段。
     *
     * @param cells   单元格文本
     * @param columns 表头列数
     * @return 行内片段列表
     */
    private static List<List<MarkdownInline>> tableRow(List<String> cells, int columns) {
        List<List<MarkdownInline>> row = new ArrayList<>(columns);
        for (int index = 0; index < columns; index++) {
            row.add(inline(index < cells.size() ? cells.get(index) : ""));
        }
        return List.copyOf(row);
    }

    /**
     * 读取一个围栏代码块并写入块列表。
     *
     * @param lines  全部行
     * @param start  围栏起始行下标
     * @param to     可读取到的结束行下标（不含）
     * @param blocks 输出列表
     * @return 围栏之后的第一行下标
     */
    private static int readFence(String[] lines, int start, int to, List<MarkdownBlock> blocks) {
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
        while (index < to) {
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
     * 列表项的嵌套层级。
     *
     * <p>按行首缩进相对上一项的位置判断：比上一项更深就进一层，回到同一缩进就留在本层，
     * 变浅就逐层出栈。这样 2 空格与 4 空格两种常见缩进写法都能得到同样的层级，
     * 不会因为缩进单位不同把一层子列表渲染成两层。上限 {@link #MAX_LIST_DEPTH}，
     * 避免脏缩进把正文推到看不见。</p>
     *
     * <p>只用于列表项；普通段落 / 续行的前导空格仍会被 {@code strip()} 去掉。</p>
     *
     * @param line    原行
     * @param indents 当前列表上下文的缩进栈（栈顶为最近一项的行首空格数）
     * @return 嵌套层级（0 为顶层）
     */
    private static int listDepth(String line, Deque<Integer> indents) {
        int indent = leadingIndent(line);
        while (!indents.isEmpty() && indent < indents.peek()) {
            indents.pop();
        }
        if (indents.isEmpty() || indent > indents.peek()) {
            indents.push(indent);
        }
        return Math.min(MAX_LIST_DEPTH, indents.size() - 1);
    }

    /**
     * 行首缩进宽度：制表符按 4 个空格计，避免 Agent 混用 tab 与空格时层级跳变。
     *
     * @param line 原行
     * @return 缩进空格数
     */
    private static int leadingIndent(String line) {
        int spaces = 0;
        for (int index = 0; index < line.length(); index++) {
            char current = line.charAt(index);
            if (current == ' ') {
                spaces++;
            } else if (current == '\t') {
                spaces += 4;
            } else {
                break;
            }
        }
        return spaces;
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
