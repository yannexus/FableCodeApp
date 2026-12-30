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