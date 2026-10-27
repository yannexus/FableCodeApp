package com.fablecode.ui.workbench;

import javax.swing.JPanel;
import java.awt.Component;
import java.awt.Dimension;

/**
 * 限宽居中列（消息区与输入器共用）。
 *
 * <p>内容宽度取 {@code min(最大宽度, 可用宽度 - 2 × 左右留白)}，水平居中；左右留白在
 * 中央区变窄时从 24 降到 16（§3.2）。本类只做几何，不画背景，委托子组件绘制。</p>
 */
public final class CenteredColumn extends JPanel {

    /** 最大内容宽度。 */
    private final int maxWidth;

    /** 宽屏左右留白。 */
    private static final int PADDING_WIDE = 24;

    /** 小屏左右留白。 */
    private static final int PADDING_NARROW = 16;

    /** 触发降留白的可用宽度阈值。 */
    private static final int NARROW_THRESHOLD = 720;

    /** 列内唯一子组件。 */
    private Component content;

    /**
     * 创建限宽列。
     *
     * @param maxWidth 最大内容宽度
     */
    public CenteredColumn(int maxWidth) {
        this.maxWidth = maxWidth;
        setOpaque(false);
        setLayout(null);
    }

    /**
     * 设置列内容。
     *
     * @param component 内容组件
     */
    public void setContent(Component component) {
        this.content = component;
        removeAll();
        add(component);
        revalidate();
    }

    @Override
    public void doLayout() {
        if (content == null) {
            return;
        }
        int padding = getWidth() < NARROW_THRESHOLD ? PADDING_NARROW : PADDING_WIDE;
        int available = Math.max(0, getWidth() - padding * 2);
        int width = Math.min(maxWidth, available);
        int x = padding + (available - width) / 2;
        content.setBounds(x, 0, width, getHeight());
    }

    @Override
    public Dimension getPreferredSize() {
        if (content == null) {
            return new Dimension(0, 0);
        }
        return new Dimension(content.getPreferredSize().width + PADDING_WIDE * 2,
                content.getPreferredSize().height);
    }
}
