package com.fablecode.ui.component;

import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 固定尺寸图标的组件形态。
 *
 * <p>{@code FStack} 只接受组件，而 {@link FableCodeIcons} 产出的是 {@code Icon}，
 * 直接塞进去会被当成「没有首选尺寸的空白面板」。这里把图标包成最小可布局组件，
 * 尺寸在构造期固定，颜色可变（悬停/选中时切换）。</p>
 *
 * <p>与 {@code ui.workbench.IconView} 的区别：本类属于共享组件，供对话模块等跨面板复用；
 * workbench 内的那份随后续重构并入本类（同一职责不应两处实现）。</p>
 */
public final class IconHolder extends JComponent {

    /** 图标名。 */
    private transient IconName icon;

    /** 图标边长。 */
    private final int size;

    /** 当前颜色。 */
    private Color color;

    /**
     * 创建图标组件。
     *
     * @param icon  图标名
     * @param size  边长（像素）
     * @param color 颜色
     */
    public IconHolder(IconName icon, int size, Color color) {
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

    /**
     * 切换图标本身（展开/折叠箭头这类同尺寸替换）。
     *
     * @param icon 新图标名
     */
    public void setIcon(IconName icon) {
        if (this.icon == icon) {
            return;
        }
        this.icon = icon;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            FableCodeIcons.of(icon, size, color).paintIcon(this, copy, 0, 0);
        } finally {
            copy.dispose();
        }
    }
}
