package com.fablecode.ui.shell;

import java.util.Arrays;
import java.util.List;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

/**
 * 代码行 / diff 行的宽度测量：给横向滚动条算一个内容宽度上界。
 *
 * <p>内容宽度只需要「最宽那一行有多宽」，不必逐行测量：等宽字体下字符数最多的行就是最宽的
 * 行。这里先按显示列宽（Tab 记 4 列、CJK 记 2 列）挑出最宽的几行，再用真实字体精确量一次，
 * 长度按行数线性扫一遍、像素只量 {@link #CANDIDATES} 次，大文件也不卡。</p>
 *
 * <p>字体要由调用方传入已渲染行的字体：CSS 应用前后字体不同，量出来的宽度也不同，调用方
 * 需要比对字体决定是否重量。</p>
 */
final class LineWidths {

    /** 参与精确测量的候选行数：覆盖中英混排、Tab 造成的列宽误差。 */
    private static final int CANDIDATES = 8;

    /** Tab 在等宽字里的显示列数（与编辑器默认制表位一致）。 */
    private static final int TAB_COLUMNS = 4;

    private LineWidths() {
    }

    /**
     * 按显示列宽挑出最宽的行下标（最多 {@link #CANDIDATES} 个）。
     *
     * @param lines 全部行
     * @return 候选行下标；没有行时为空数组
     */
    static int[] widestIndices(List<String> lines) {
        return widestIndices(lines, Integer.MAX_VALUE);
    }

    /**
     * 按显示列宽挑出最宽的行下标，忽略超过 {@code maxMeasuredLength} 的极长行。
     *
     * <p>极长行会被调用方折行显示，不再用单个 {@link Text} 排版，也就不应进入真实字体测量，
     * 否则把几 MB 的字符串塞给探针会直接卡死。</p>
     *
     * @param lines             全部行
     * @param maxMeasuredLength 参与测量的单行最大字符数
     * @return 候选行下标；没有行时为空数组
     */
    static int[] widestIndices(List<String> lines, int maxMeasuredLength) {
        if (lines.isEmpty()) {
            return new int[0];
        }
        int[] index = new int[CANDIDATES];
        long[] units = new long[CANDIDATES];
        Arrays.fill(index, -1);
        for (int line = 0; line < lines.size(); line++) {
            String text = lines.get(line);
            if (text.length() > maxMeasuredLength) {
                continue;
            }
            long width = displayColumns(text);
            int slot = -1;
            for (int candidate = 0; candidate < index.length; candidate++) {
                if (index[candidate] < 0) {
                    slot = candidate;
                    break;
                }
            }
            if (slot < 0) {
                // 候选已满：挤掉当前最窄的一个，候选集合始终是「最宽的 N 行」。
                slot = 0;
                for (int candidate = 1; candidate < units.length; candidate++) {
                    if (units[candidate] < units[slot]) {
                        slot = candidate;
                    }
                }
                if (width <= units[slot]) {
                    continue;
                }
            }
            index[slot] = line;
            units[slot] = width;
        }
        return Arrays.stream(index).filter(value -> value >= 0).toArray();
    }

    /**
     * 用真实字体量出候选行里最宽的一行。
     *
     * @param lines      全部行
     * @param candidates {@link #widestIndices(List)} 的结果
     * @param font       行字体
     * @return 像素宽；没有候选行时为 0
     */
    static double widestPixels(List<String> lines, int[] candidates, Font font) {
        Text probe = new Text();
        probe.setFont(font);
        double widest = 0;
        for (int candidate : candidates) {
            probe.setText(lines.get(candidate));
            widest = Math.max(widest, probe.getLayoutBounds().getWidth());
        }
        return widest;
    }

    /**
     * 一行的显示列宽：ASCII 记 1 列，CJK / 全角记 2 列，Tab 记 4 列。
     *
     * @param line 一行文本
     * @return 显示列数
     */
    static long displayColumns(String line) {
        long columns = 0;
        for (int index = 0; index < line.length(); ) {
            int codePoint = line.codePointAt(index);
            columns += columns(codePoint);
            index += Character.charCount(codePoint);
        }
        return columns;
    }

    /**
     * 单个码点占的显示列数：ASCII 记 1 列，CJK / 全角记 2 列，Tab 记 4 列。
     *
     * @param codePoint Unicode 码点
     * @return 显示列数
     */
    static int columns(int codePoint) {
        if (codePoint == '\t') {
            return TAB_COLUMNS;
        }
        return isWide(codePoint) ? 2 : 1;
    }

    /** 是否宽字符（CJK / 假名 / 谚文 / 全角标点 / 常见 emoji）。 */
    private static boolean isWide(int codePoint) {
        return (codePoint >= 0x1100 && codePoint <= 0x115F)
            || (codePoint >= 0x2E80 && codePoint <= 0xA4CF)
            || (codePoint >= 0xAC00 && codePoint <= 0xD7A3)
            || (codePoint >= 0xF900 && codePoint <= 0xFAFF)
            || (codePoint >= 0xFE30 && codePoint <= 0xFE6F)
            || (codePoint >= 0xFF00 && codePoint <= 0xFF60)
            || (codePoint >= 0xFFE0 && codePoint <= 0xFFE6)
            || (codePoint >= 0x1F000 && codePoint <= 0x1FAFF)
            || (codePoint >= 0x20000 && codePoint <= 0x3FFFF);
    }
}
