package com.fablecode.ui.workbench;

import javax.swing.JLabel;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.FontMetrics;
import java.awt.RenderingHints;

/**
 * 单行省略标签：宽度不足时用「…」截断，完整文本放 tooltip。
 *
 * <p>原型里所有长名字（树节点、会话标题、Git 文件名）都是 {@code text-overflow: ellipsis}；
 * 原生 {@link JLabel} 只会硬裁，视觉上像是内容被切断，因此单独实现。</p>
 */
public final class EllipsisLabel extends JLabel {

    /** 省略号。 */
    private static final String ELLIPSIS = "\u2026";

    /**
     * 创建标签。
     *
     * @param text 文本
     */
    public EllipsisLabel(String text) {
        super(text);
        setToolTipText(text);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            copy.setFont(getFont());
            copy.setColor(getForeground());
            FontMetrics metrics = copy.getFontMetrics();
            int available = getWidth() - getInsets().left - getInsets().right;
            int baseline = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
            copy.drawString(ellipsize(getText(), metrics, available), getInsets().left, baseline);
        } finally {
            copy.dispose();
        }
    }

    /**
     * 按可用宽度截断文本。
     *
     * @param text      原文
     * @param metrics   字体度量
     * @param available 可用宽度
     * @return 截断后的文本
     */
    private static String ellipsize(String text, FontMetrics metrics, int available) {
        if (text == null || text.isEmpty() || available <= 0
                || metrics.stringWidth(text) <= available) {
            return text == null ? "" : text;
        }
        int ellipsisWidth = metrics.stringWidth(ELLIPSIS);
        int limit = Math.max(0, available - ellipsisWidth);
        int end = text.length();
        while (end > 0 && metrics.stringWidth(text.substring(0, end)) > limit) {
            end--;
        }
        return text.substring(0, Math.max(0, end)) + ELLIPSIS;
    }
}
