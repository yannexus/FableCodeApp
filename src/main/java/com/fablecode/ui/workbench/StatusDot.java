package com.fablecode.ui.workbench;

import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 状态圆点（6 × 6）。
 *
 * <p>状态栏与会话头共用：只表达“运行中 / 就绪 / 空闲”，语义必须同时由旁边的文字说明，
 * 不允许只靠颜色传达。</p>
 */
public final class StatusDot extends JPanel {

    /** 圆点直径。 */
    private static final int SIZE = 6;

    /** 当前颜色。 */
    private Color color = FableCodeTokens.textMuted();

    /**
     * 创建圆点。
     *
     * @param color 初始颜色
     */
    public StatusDot(Color color) {
        this.color = color;
        setOpaque(false);
        setPreferredSize(new Dimension(SIZE, SIZE));
        setMinimumSize(getPreferredSize());
        setMaximumSize(getPreferredSize());
    }

    /**
     * 设置颜色。
     *
     * @param color 颜色
     */
    public void setColor(Color color) {
        this.color = color;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(color);
            copy.fillOval(0, 0, SIZE, SIZE);
        } finally {
            copy.dispose();
        }
    }
}
