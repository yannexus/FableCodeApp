package com.fablecode.ui.workbench;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;

/**
 * 会话头的「Review request」胶囊按钮（原型 {@code .approval-jump}）。
 *
 * <p>只在存在待处理审批时出现，作用是<b>回到那条请求</b>——用户上滚阅读后，新请求不会强行
 * 改变滚动位置（{@code UI_DESIGN.md} §7.1），所以必须有一个显式入口把他带回去。</p>
 *
 * <p>用警告色而不是强调色：它是一个「有待你决策」的提示，不是一个普通的行动号召。</p>
 */
public final class ApprovalJumpButton extends JButton {

    /** 按钮高度（原型 21）。 */
    private static final int HEIGHT = 21;

    /** 左右内边距（原型 8）。 */
    private static final int PADDING_X = 8;

    /** 圆角（原型 10，胶囊）。 */
    private static final int RADIUS = 10;

    /** 边框不透明度（原型 rgba(217,169,78,.3)）。 */
    private static final int BORDER_ALPHA = 77;

    /** 常态底色不透明度（原型 .08）。 */
    private static final int FILL_ALPHA = 20;

    /** 悬停底色不透明度（原型 .14）。 */
    private static final int HOVER_ALPHA = 36;

    /**
     * 创建按钮。
     */
    public ApprovalJumpButton() {
        super(I18n.get(I18nKeys.UI_APPROVAL_REVIEW));
        setFont(FableCodeTokens.fontMeta());
        setForeground(FableCodeTokens.warningStrong());
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(0, PADDING_X, 0, PADDING_X));
        setToolTipText(I18n.get(I18nKeys.UI_APPROVAL_REVIEW));
        getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_APPROVAL_REVIEW));
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(getFont());
        Insets insets = getInsets();
        return new Dimension(metrics.stringWidth(getText()) + insets.left + insets.right, HEIGHT);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            int width = getWidth();
            int height = getHeight();
            copy.setColor(FableCodeTokens.alpha(FableCodeTokens.warning(),
                    getModel().isRollover() ? HOVER_ALPHA : FILL_ALPHA));
            copy.fillRoundRect(0, 0, width, height, RADIUS * 2, RADIUS * 2);
            copy.setColor(FableCodeTokens.alpha(FableCodeTokens.warning(), BORDER_ALPHA));
            copy.drawRoundRect(0, 0, width - 1, height - 1, RADIUS * 2, RADIUS * 2);
            if (isFocusOwner()) {
                copy.setColor(FableCodeTokens.accent());
                copy.drawRoundRect(2, 2, width - 5, height - 5, RADIUS * 2, RADIUS * 2);
            }
        } finally {
            copy.dispose();
        }
        super.paintComponent(graphics);
    }
}
