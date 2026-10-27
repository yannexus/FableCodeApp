package com.fablecode.ui.workbench;

import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 固定尺寸的矢量图标视图。
 *
 * <p>把 {@link FableCodeIcons} 的图标包成可参与 FableUI 布局的组件（图标本身不是组件，
 * 直接放进 {@code FStack} 会被当按钮）。颜色可在悬停/选中时切换，切换后立即重绘。</p>
 */
public final class IconView extends JComponent {

    /** 图标名。 */
    private final transient IconName icon;

    /** 图标边长。 */
    private final int size;

    /** 当前颜色。 */
    private Color color;

    /**
     * 创建图标视图。
     *
     * @param icon  图标名
     * @param size  边长
     * @param color 颜色
     */
    public IconView(IconName icon, int size, Color color) {
        this.icon = icon;
        this.size = size;
        this.color = color;
        setOpaque(false);
        setPreferredSize(new Dimension(size, size));
        setMinimumSize(getPreferredSize());
        setMaximumSize(getPreferredSize());
    }

    /**
     * 设置图标颜色。
     *
     * @param color 颜色
     */
    public void setIconColor(Color color) {
        this.color = color;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            javax.swing.Icon painted = FableCodeIcons.of(icon, size, color);
            painted.paintIcon(this, copy, 0, 0);
        } finally {
            copy.dispose();
        }
    }
}
