package com.fablecode.git;

import java.util.ArrayList;
import java.util.List;

/**
 * unified diff 的纯文本解析。
 *
 * <p>只做「git 输出 → 行模型」这一件事，不碰 UI、不碰进程，方便单测。视图按
 * {@link Kind} 决定行样式，按 {@link Line#oldLine()} / {@link Line#newLine()} 画双行号。</p>
 */
public final class DiffText {

    /** 行类型。 */
    public enum Kind {
        /** 文件头（{@code diff --git} / {@code index} / {@code ---} / {@code +++} 等），不显示。 */
        META,
        /** hunk 头（{@code @@ -a,b +c,d @@}）。 */
        HUNK,
        /** 上下文行（两侧行号都有）。 */
        CONTEXT,
        /** 新增行（只有新行号）。 */
        ADDED,
        /** 删除行（只有旧行号）。 */
        REMOVED,
        /** {@code \ No newline at end of file}。 */
        NO_NEWLINE
    }

    /**
     * 一行 diff。
     *
     * @param kind    行类型
     * @param oldLine 旧文件行号；无对应行时为 0
     * @param newLine 新文件行号；无对应行时为 0
     * @param text    行内容（已去掉 diff 前缀）
     */
    public record Line(Kind kind, int oldLine, int newLine, String text) {
    }

    /** 工具类禁止实例化。 */
    private DiffText() {
    }

    /**
     * 解析一段 unified diff。
     *
     * @param diff git 输出；{@code null} 或空白返回空列表
     * @return 不可变行列表，顺序与原文本一致
     */
    public static List<Line> parse(String diff) {
        if (diff == null || diff.isBlank()) {
            return List.of();
        }
        List<Line> lines = new ArrayList<>();
        int oldNo = 0;
        int newNo = 0;
        boolean inHunk = false;
        String[] rawLines = diff.split("\n", -1);
        int count = rawLines.length;
        // 末尾换行只是行结束符，不算一行；否则每个 diff 都会多出一条空上下文行。
        if (count > 0 && rawLines[count - 1].isEmpty()) {
            count--;
        }
        for (int index = 0; index < count; index++) {
            String raw = rawLines[index];
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.startsWith("diff --git ")) {
                lines.add(new Line(Kind.META, 0, 0, line));
                inHunk = false;
                continue;
            }
            if (line.startsWith("@@")) {
                int[] start = parseHunkHeader(line);
                oldNo = start[0];
                newNo = start[1];
                inHunk = true;
                lines.add(new Line(Kind.HUNK, 0, 0, line));
                continue;
            }
            if (!inHunk) {
                lines.add(new Line(Kind.META, 0, 0, line));
                continue;
            }
            if (line.startsWith("\\")) {
                lines.add(new Line(Kind.NO_NEWLINE, 0, 0, line));
                continue;
            }
            if (line.startsWith("+")) {
                lines.add(new Line(Kind.ADDED, 0, newNo, line.substring(1)));
                newNo++;
                continue;
            }
            if (line.startsWith("-")) {
                lines.add(new Line(Kind.REMOVED, oldNo, 0, line.substring(1)));
                oldNo++;
                continue;
            }
            if (line.startsWith(" ") || line.isEmpty()) {
                lines.add(new Line(Kind.CONTEXT, oldNo, newNo,
                        line.isEmpty() ? "" : line.substring(1)));
                oldNo++;
                newNo++;
                continue;
            }
            // 不认识的元信息（例如 hunk 之后的签名行）：按文件头处理并退出 hunk。
            lines.add(new Line(Kind.META, 0, 0, line));
            inHunk = false;
        }
        return List.copyOf(lines);
    }

    /**
     * 为未跟踪文件合成一段「全部新增」的 diff，让视图只有一条渲染路径。
     *
     * @param path    文件相对路径（{@code /} 分隔）
     * @param content 文件文本
     * @return unified diff 文本；空文件只保留文件头
     */
    public static String addedFile(String path, String content) {
        String normalized = content == null ? "" : content.replace("\r\n", "\n");
        if (normalized.endsWith("\n")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        String[] lines = normalized.isEmpty() ? new String[0] : normalized.split("\n", -1);
        StringBuilder out = new StringBuilder();
        out.append("diff --git a/").append(path).append(" b/").append(path).append('\n');
        out.append("new file mode 100644\n");
        out.append("--- /dev/null\n");
        out.append("+++ b/").append(path).append('\n');
        if (lines.length > 0) {
            out.append("@@ -0,0 +1,").append(lines.length).append(" @@\n");
            for (String line : lines) {
                out.append('+').append(line).append('\n');
            }
        }
        return out.toString();
    }

    /**
     * 取出 {@code @@ -a,b +c,d @@} 里两侧的起始行号。
     *
     * @param header hunk 头
     * @return {@code [旧起始, 新起始]}，解析失败时为 {@code [1, 1]}
     */
    private static int[] parseHunkHeader(String header) {
        int minus = header.indexOf('-', 2);
        int plus = header.indexOf('+', Math.max(0, minus));
        if (minus < 0 || plus < 0) {
            return new int[] {1, 1};
        }
        return new int[] {numberAfter(header, minus + 1), numberAfter(header, plus + 1)};
    }

    /**
     * 读一段连续数字。
     *
     * @param text  文本
     * @param index 起始下标
     * @return 数字；没有数字时为 0
     */
    private static int numberAfter(String text, int index) {
        int cursor = index;
        while (cursor < text.length() && !Character.isDigit(text.charAt(cursor))) {
            cursor++;
        }
        int value = 0;
        while (cursor < text.length() && Character.isDigit(text.charAt(cursor))) {
            value = value * 10 + (text.charAt(cursor) - '0');
            cursor++;
        }
        return value;
    }
}