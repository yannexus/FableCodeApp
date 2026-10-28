package com.fablecode.ui.diagnostics;

import com.fablecode.i18n.I18n;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.Icon;
import javax.swing.JLabel;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

/**
 * 抽屉页签按钮（原型 {@code .dtab}）：图标 + 文案 + 激活态下划线。
 *
 * <p>自绘而不是用 {@code JButton}：下划线要压在标签栏底边上（原型用负外边距叠 1px 线），
 * 按钮的边框/底色体系表达不了，硬套会在按钮内部多出一条线。</p>
 */
final class DrawerTabButton extends JLabel {

    /** 页签对应的枚举。 */
    private final transient DrawerTab tab;

    /** 已本地化文案。 */
    private final String label;

    /** 点击回调。 */
    private final transient Consumer<DrawerTab> onSelect;

    /** 是否处于激活态。 */
    private transient boolean active;

    /** 鼠标是否悬停。 */
    private transient boolean hover;

    /**
     * 创建页签按钮。
     *
     * @param tab      页签
     * @param onSelect 点击回调
     */
    DrawerTabButton(DrawerTab tab, Consumer<DrawerTab> onSelect) {
        super("");
        this.tab = tab;
        this.label = I18n.get(tab.labelKey());
        this.onSelect = onSelect;
        setOpaque(false);
        setFocusable(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        getAccessibleContext().setAccessibleName(label);
        getAccessibleContext().setAccessibleDescription(label);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                hover = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent event) {
                hover = false;
                repaint();
            }

            @Override
            public void mousePressed(MouseEvent event) {
                requestFocusInWindow();
                if (event.getButton() == MouseEvent.BUTTON1) {
                    onSelect.accept(tab);
                }
            }
        });
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.VK_ENTER || event.getKeyCode() == KeyEvent.VK_SPACE) {
                    onSelect.accept(tab);
                    event.consume();
                }
            }
        });
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                repaint();
            }
        });
    }

    /**
     * 设置激活态。
     *
     * @param active 是否激活
     */
    void setActive(boolean active) {
        if (this.active != active) {
            this.active = active;
            repaint();
        }
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(FableCodeTokens.fontMeta());
        int width = WorkbenchMetrics.DRAWER_TAB_PADDING * 2
                + WorkbenchMetrics.DRAWER_TAB_ICON_SIZE + WorkbenchMetrics.DRAWER_TAB_GAP
                + metrics.stringWidth(label);
        return new Dimension(width, WorkbenchMetrics.DRAWER_HEAD_HEIGHT);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            java.awt.Color textColor = active ? FableCodeTokens.text()
                    : hover ? FableCodeTokens.textSecondary() : FableCodeTokens.textMuted();

            int iconSize = WorkbenchMetrics.DRAWER_TAB_ICON_SIZE;
            int textWidth = getFontMetrics(FableCodeTokens.fontMeta()).stringWidth(label);
            int contentWidth = iconSize + WorkbenchMetrics.DRAWER_TAB_GAP + textWidth;
            int x = (getWidth() - contentWidth) / 2;
            int centerY = getHeight() / 2;

            Icon icon = FableCodeIcons.of(tab.icon(), iconSize, textColor);
            icon.paintIcon(this, copy, x, centerY - iconSize / 2);

            copy.setFont(FableCodeTokens.fontMeta());
            copy.setColor(textColor);
            FontMetrics metrics = copy.getFontMetrics();
            copy.drawString(label, x + iconSize + WorkbenchMetrics.DRAWER_TAB_GAP,
                    centerY - metrics.getHeight() / 2 + metrics.getAscent());

            if (active) {
                // 下划线压在标签栏底边上（原型 margin-bottom:-1px + border-bottom 1px）。
                copy.setColor(FableCodeTokens.accent());
                copy.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
            if (isFocusOwner()) {
                copy.setColor(FableCodeTokens.accent());
                copy.drawRect(1, 1, getWidth() - 3, getHeight() - 3);
            }
        } finally {
            copy.dispose();
        }
    }
}
