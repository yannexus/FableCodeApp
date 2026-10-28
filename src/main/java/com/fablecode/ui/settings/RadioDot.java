package com.fablecode.ui.settings;

import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;

/**
 * 默认项单选圆点（原型 {@code .radio-dot}：14 × 14，选中为强调色描边 + 内实心点）。
 *
 * <p>仅用于「展示哪一项是默认 Agent」的只读指示；切换默认项走工具栏按钮，
 * 因此这里不是 {@code JRadioButton}——表格里每行一个可点单选钮会诱导用户
 * 以为「点一下就已经保存」，而实际保存要经过保存区。</p>
 */
public final class RadioDot extends JComponent {

    /** 描边宽度（原型 1.5）。 */
    private static final float STROKE_WIDTH = 1.5f;

    /** 选中态内点相对外径的收缩量（原型 inset 2.5）。 */
    private static final int INNER_INSET = 3;

    /** 是否选中。 */
    private boolean selected;

    /**
     * 创建圆点。
     *
     * @param selected 是否选中
     */
    public RadioDot(boolean selected) {
        this.selected = selected;
        setOpaque(false);
        setPreferredSize(new Dimension(WorkbenchMetrics.RADIO_DOT_SIZE, WorkbenchMetrics.RADIO_DOT_SIZE));
        setMinimumSize(getPreferredSize());
        setMaximumSize(getPreferredSize());
        getAccessibleContext().setAccessibleName(selected ? "default" : "");
    }

    /**
     * 设置选中态。
     *
     * @param selected 是否选中
     */
    public void setSelectedDot(boolean selected) {
        this.selected = selected;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            int size = Math.min(getWidth(), getHeight());
            if (size <= 0) {
                return;
            }
            float inset = STROKE_WIDTH / 2f;
            copy.setColor(selected ? FableCodeTokens.accent() : FableCodeTokens.borderStrong());
            copy.setStroke(new java.awt.BasicStroke(STROKE_WIDTH));
            copy.draw(new Ellipse2D.Float(inset, inset, size - STROKE_WIDTH, size - STROKE_WIDTH));
            if (selected) {
                copy.setColor(FableCodeTokens.accent());
                float inner = INNER_INSET;
                copy.fill(new Ellipse2D.Float(inner, inner, size - inner * 2, size - inner * 2));
            }
        } finally {
            copy.dispose();
        }
    }

    /**
     * 取当前使用的强调色（供测试核对未把强调色泄漏到非选中态）。
     *
     * @return 颜色
     */
    static Color accentColor() {
        return FableCodeTokens.accent();
    }
}
