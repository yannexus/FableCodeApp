package com.fablecode.ui.settings;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.ui.component.IconHolder;
import com.fablecode.ui.component.WrapText;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 只读说明横幅（原型 {@code .readonly-banner}：警告色柔和底 + 边框）。
 *
 * <p>只读不是错误，是降级：用警告色而不是危险色，文案说清「能做什么」（可复制路径），
 * 不说「操作失败」。{@code UI_DESIGN.md} §9.2 要求它能常驻显示只读原因。</p>
 */
final class ReadOnlyBanner extends JPanel {

    /** 图标与文字间距（原型 gap 8）。 */
    private static final int GAP = 8;

    /** 图标尺寸（原型 14）。 */
    private static final int ICON_SIZE = 14;

    /** 横幅容器。 */
    private final transient FStack row = new FStack(FStackDirection.HORIZONTAL, GAP);

    /** 文案视图（需要折行）。 */
    private final transient WrapText text;

    /** 边框与底色。 */
    private static final int PADDING_Y = WorkbenchMetrics.SETTINGS_BANNER_PADDING_Y;

    /** 左右内边距。 */
    private static final int PADDING_X = WorkbenchMetrics.SETTINGS_BANNER_PADDING_X;

    /**
     * 创建横幅。
     *
     * @param message 已本地化文案
     */
    ReadOnlyBanner(String message) {
        super(null);
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(PADDING_Y, PADDING_X, PADDING_Y, PADDING_X));

        row.setOpaque(false);
        row.add(new IconHolder(IconName.LOCK, ICON_SIZE, FableCodeTokens.warning()),
                FStackAlignment.CENTER);
        text = new WrapText(message, FableCodeTokens.fontMeta(), FableCodeTokens.warningText(), 1.5f);
        row.add(text);
        com.fable.layout.FStackLayout.applyGrow(text, true);
        add(row);
    }

    /**
     * 替换文案。
     *
     * @param message 已本地化文案
     */
    void setMessage(String message) {
        text.setText(message);
    }

    /**
     * 取当前文案（测试用）。
     *
     * @return 文案
     */
    String message() {
        return text.getText();
    }

    @Override
    public void doLayout() {
        int x = getInsets().left;
        int y = getInsets().top;
        int width = Math.max(0, getWidth() - getInsets().left - getInsets().right);
        int height = Math.max(0, getHeight() - getInsets().top - getInsets().bottom);
        row.setBounds(x, y, width, height);
    }

    @Override
    public Dimension getPreferredSize() {
        int width = getWidth() > 0 ? getWidth() - PADDING_X * 2 : 480;
        int contentHeight = Math.max(ICON_SIZE, text.getPreferredSize().height);
        return new Dimension(0, contentHeight + PADDING_Y * 2);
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
            copy.setColor(FableCodeTokens.alpha(FableCodeTokens.warning(), 15));
            copy.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                    WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);
            copy.setColor(FableCodeTokens.alpha(FableCodeTokens.warning(), 71));
            copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                    WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);
        } finally {
            copy.dispose();
        }
        super.paintComponent(graphics);
    }
}
