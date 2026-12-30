package com.fablecode.git;

import java.util.ArrayList;
import java.util.List;

/**
 * 把 unified diff 转成并排 diff 行模型（纯逻辑，不碰 UI）。
 *
 * <p>每个 hunk 内连续删除 / 新增的行按顺序左右配对；配对不上的行另一侧留空。</p>
 */
public final class SideBySideDiff {

    /** 并排行类型。 */
    public enum Kind {
        /** 两侧相同的上下文行。 */
        CONTEXT,
        /** 两侧都有内容：左侧删除、右侧新增。 */
        CHANGE,
        /** 仅左侧有删除行。 */
        REMOVE,
        /** 仅右侧有新增行。 */
        ADD,
        /** hunk 头，横跨两列显示。 */
        HUNK,
        /** 其他说明行（例如文件末尾无换行）。 */
        NOTE
    }

    /**
     * 一行并排 diff。
     *
     * @param kind  行类型
     * @param left  左侧（基准分支）行；无内容时为 {@code null}
     * @param right 右侧（目标分支）行；无内容时为 {@code null}
     */
    public record Row(Kind kind, DiffText.Line left, DiffText.Line right) {
    }

    /** 工具类禁止实例化。 */
    private SideBySideDiff() {
    }

    /**
     * 对齐 unified diff 行。
     *
     * @param lines {@link DiffText#parse(String)} 的结果
     * @return 并排 diff 行列表
     */
    public static List<Row> align(List<DiffText.Line> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        List<Row> rows = new ArrayList<>();
        List<DiffText.Line> removed = new ArrayList<>();
        List<DiffText.Line> added = new ArrayList<>();
        for (DiffText.Line line : lines) {
            if (line == null) {
                continue;
            }
            switch (line.kind()) {
                case META -> {
                    // 文件头不显示
                }
                case HUNK -> {
                    flush(removed, added, rows);
                    rows.add(new Row(Kind.HUNK, line, null));
                }
                case REMOVED -> removed.add(line);
                case ADDED -> added.add(line);
                case CONTEXT -> {
                    flush(removed, added, rows);
                    rows.add(new Row(Kind.CONTEXT, line, line));
                }
                case NO_NEWLINE -> {
                    flush(removed, added, rows);
                    rows.add(new Row(Kind.NOTE, line, null));
                }
            }
        }
        flush(removed, added, rows);
        return List.copyOf(rows);
    }

    /**
     * 行内差异片段：一段文本是否属于变化部分。
     *
     * @param text    片段文字
     * @param changed 是否变化
     */
    public record Segment(String text, boolean changed) {
    }

    /**
     * 两段文本的行内差异结果。
     *
     * @param left  左侧片段（拼接后等于原文）
     * @param right 右侧片段（拼接后等于原文）
     */
    public record InlineDiff(List<Segment> left, List<Segment> right) {
    }

    /**
     * 对一对配对的修改行做词级差异（按词 / 标点 / 单个 CJK 字符切分，公共前后缀先裁掉）。
     *
     * @param left  左侧文本
     * @param right 右侧文本
     * @return 两侧的片段列表；拼接后与输入完全一致
     */
    public static InlineDiff inlineDiff(String left, String right) {
        String leftValue = left == null ? "" : left;
        String rightValue = right == null ? "" : right;
        List<String> a = tokens(leftValue);
        List<String> b = tokens(rightValue);
        int n = a.size();
        int m = b.size();
        int prefix = 0;
        while (prefix < n && prefix < m && a.get(prefix).equals(b.get(prefix))) {
            prefix++;
        }
        int suffix = 0;
        while (suffix < n - prefix && suffix < m - prefix
                && a.get(n - 1 - suffix).equals(b.get(m - 1 - suffix))) {
            suffix++;
        }
        Segments leftOut = new Segments();
        Segments rightOut = new Segments();
        addTokens(leftOut, a, 0, prefix, false);
        addTokens(rightOut, b, 0, prefix, false);

        int leftStart = prefix;
        int leftEnd = n - suffix;
        int rightStart = prefix;
        int rightEnd = m - suffix;
        int leftMid = leftEnd - leftStart;
        int rightMid = rightEnd - rightStart;
        if ((long) leftMid * rightMid > 250_000L) {
            addTokens(leftOut, a, leftStart, leftEnd, true);
            addTokens(rightOut, b, rightStart, rightEnd, true);
        } else if (leftMid > 0 && rightMid > 0) {
            int[][] lcs = new int[leftMid + 1][rightMid + 1];
            for (int i = leftMid - 1; i >= 0; i--) {
                for (int j = rightMid - 1; j >= 0; j--) {
                    if (a.get(leftStart + i).equals(b.get(rightStart + j))) {
                        lcs[i][j] = lcs[i + 1][j + 1] + 1;
                    } else {
                        lcs[i][j] = Math.max(lcs[i + 1][j], lcs[i][j + 1]);
                    }
                }
            }
            int i = 0;
            int j = 0;
            while (i < leftMid && j < rightMid) {
                if (a.get(leftStart + i).equals(b.get(rightStart + j))
                        && lcs[i][j] == lcs[i + 1][j + 1] + 1) {
                    leftOut.add(a.get(leftStart + i), false);
                    rightOut.add(b.get(rightStart + j), false);
                    i++;
                    j++;
                } else if (lcs[i + 1][j] >= lcs[i][j + 1]) {
                    leftOut.add(a.get(leftStart + i), true);
                    i++;
                } else {
                    rightOut.add(b.get(rightStart + j), true);
                    j++;
                }
            }
            while (i < leftMid) {
                leftOut.add(a.get(leftStart + i++), true);
            }
            while (j < rightMid) {
                rightOut.add(b.get(rightStart + j++), true);
            }
        } else {
            addTokens(leftOut, a, leftStart, leftEnd, true);
            addTokens(rightOut, b, rightStart, rightEnd, true);
        }

        addTokens(leftOut, a, n - suffix, n, false);
        addTokens(rightOut, b, m - suffix, m, false);
        return new InlineDiff(leftOut.build(), rightOut.build());
    }

    private static void addTokens(Segments out, List<String> tokens, int from, int to,
                                  boolean changed) {
        for (int index = from; index < to; index++) {
            out.add(tokens.get(index), changed);
        }
    }

    private static List<String> tokens(String text) {
        List<String> result = new ArrayList<>();
        int index = 0;
        while (index < text.length()) {
            int start = index;
            char current = text.charAt(index);
            if (Character.isWhitespace(current)) {
                while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
                    index++;
                }
            } else if (isWordChar(current)) {
                while (index < text.length() && isWordChar(text.charAt(index))) {
                    index++;
                }
            } else {
                index++;
            }
            result.add(text.substring(start, index));
        }
        return result;
    }

    private static boolean isWordChar(char value) {
        return value < 0x2E80 && (Character.isLetterOrDigit(value) || value == '_');
    }

    /** 合并相邻同类型片段。 */
    private static final class Segments {
        private final List<Segment> items = new ArrayList<>();

        void add(String text, boolean changed) {
            if (text == null || text.isEmpty()) {
                return;
            }
            if (!items.isEmpty()) {
                Segment last = items.get(items.size() - 1);
                if (last.changed() == changed) {
                    items.set(items.size() - 1, new Segment(last.text() + text, changed));
                    return;
                }
            }
            items.add(new Segment(text, changed));
        }

        List<Segment> build() {
            return List.copyOf(items);
        }
    }

    /**
     * 连续变更块（{@link Kind#CHANGE} / {@link Kind#REMOVE} / {@link Kind#ADD}）的起始行下标。
     *
     * @param rows 并排 diff 行
     * @return 变更块起始行下标（升序）
     */
    public static List<Integer> changeStarts(List<Row> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<Integer> starts = new ArrayList<>();
        boolean inChange = false;
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            boolean change = row != null && (row.kind() == Kind.CHANGE
                    || row.kind() == Kind.REMOVE || row.kind() == Kind.ADD);
            if (change && !inChange) {
                starts.add(index);
            }
            inChange = change;
        }
        return List.copyOf(starts);
    }

    private static void flush(List<DiffText.Line> removed, List<DiffText.Line> added,
                              List<Row> rows) {
        if (removed.isEmpty() && added.isEmpty()) {
            return;
        }
        int max = Math.max(removed.size(), added.size());
        for (int i = 0; i < max; i++) {
            DiffText.Line left = i < removed.size() ? removed.get(i) : null;
            DiffText.Line right = i < added.size() ? added.get(i) : null;
            if (left != null && right != null) {
                rows.add(new Row(Kind.CHANGE, left, right));
            } else if (left != null) {
                rows.add(new Row(Kind.REMOVE, left, null));
            } else {
                rows.add(new Row(Kind.ADD, null, right));
            }
        }
        removed.clear();
        added.clear();
    }
}