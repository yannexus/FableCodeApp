package com.fablecode.ui.settings;

import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.JLabel;
import javax.swing.BorderFactory;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 小徽标（原型 {@code .badge}：高 19、圆角 10、10.5px 半粗文字）。
 *
 * <p>继承 {@link JLabel} 是为了拿到非 null 的 {@code AccessibleContext}：
 * 徽标要带可访问名称（例如「User file」），而 {@code JComponent} 直接子类上
 * {@code getAccessibleContext()} 返回 null（本项目已踩过一次）。</p>
 */
public final class TokenBadge extends JLabel {

    /**
     * 徽标语义（决定配色，不改文案）。
     */
    public enum Tone {
        /** 强调柔和底：来源为「用户文件」。 */
        ACCENT,
        /** 中性底：只读、内置等不需要强调的说明。 */
        MUTED,
        /** 警告柔和底：降级/需要注意。 */
        WARNING
    }

    /** 语义。 */
    private final transient Tone tone;

    /**
     * 创建徽标。
     *
     * @param text 已本地化文案
     * @param tone 语义
     */
    public TokenBadge(String text, Tone tone) {
        super(text);
        this.tone = tone;
        setFont(FableCodeTokens.fontMeta().deriveFont(10.5f));
        setForeground(foregroundOf(tone));
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(0, WorkbenchMetrics.BADGE_PADDING, 0,
                WorkbenchMetrics.BADGE_PADDING));
        getAccessibleContext().setAccessibleName(text);
    }

    /**
     * 语义配色。
     *
     * @param tone 语义
     * @return 文字色
     */
    private static Color foregroundOf(Tone tone) {
        return switch (tone) {
            case ACCENT -> FableCodeTokens.accentContrast();
            case WARNING -> FableCodeTokens.warningStrong();
            case MUTED -> FableCodeTokens.textMuted();
        };
    }

    /**
     * 语义底色。
     *
     * @param tone 语义
     * @return 背景色
     */
    private static Color backgroundOf(Tone tone) {
        return switch (tone) {
            case ACCENT -> FableCodeTokens.alpha(FableCodeTokens.accent(), 36);
            case WARNING -> FableCodeTokens.alpha(FableCodeTokens.warning(), 31);
            case MUTED -> FableCodeTokens.raised();
        };
    }

    @Override
    public Dimension getPreferredSize() {
        Dimension base = super.getPreferredSize();
        return new Dimension(base.width, WorkbenchMetrics.BADGE_HEIGHT);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    public Dimension getMaximumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(backgroundOf(tone));
            copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.BADGE_RADIUS,
                    WorkbenchMetrics.BADGE_RADIUS);
        } finally {
            copy.dispose();
        }
        super.paintComponent(graphics);
    }
}
