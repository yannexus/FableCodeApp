package com.fablecode.ui.component;

import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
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
 * 输入器操作栏里的类型胶囊按钮（原型 {@code .agent-chip} / {@code .perm-chip}）。
 *
 * <p><b>为什么不用 FableUI 的 {@code FDropdown}</b>：它基于 {@code JPopupMenu}，条目只能是
 * 单行文字 + 图标，无法承载原型要求的「标题 + 说明 + 勾选 + 危险色 + 脚注」多行结构；
 * 风格也只能在 {@code FDropdownStyle} 的两种枚举里选。按 {@code RULES} 第 11 条，框架组件
 * （及继承它做 DIY）无法对齐原型时，改为项目级完全自绘 —— 本类即该决定的结果。</p>
 *
 * <p>结构：左侧可选图标 + 文本 + 右侧箭头，24 高、5 圆角、1px 描边，无填充。三种语义色
 * 由 {@link Tone} 决定，<b>靠图标与文字共同表达，不只靠颜色</b>（{@code UI_DESIGN.md} §11.3）：</p>
 * <ul>
 *   <li>{@link Tone#NEUTRAL}：默认，如 Agent 选择器；</li>
 *   <li>{@link Tone#GUARDED}：受限档位（只读 / 计划），描边与图标转警告色；</li>
 *   <li>{@link Tone#OPEN}：全放行档位，描边与图标转危险色 —— 它不该被视觉鼓励。</li>
 * </ul>
 */
public final class ChipButton extends JButton {

    /** 高度（原型 24）。 */
    private static final int HEIGHT = 24;

    /** 左右内边距（原型 8）。 */
    private static final int PADDING_X = 8;

    /** 圆角（原型 5）。 */
    private static final int RADIUS = 5;

    /** 图标尺寸（原型 13）。 */
    private static final int ICON_SIZE = 13;

    /** 图标与文字间距（原型 gap 5）。 */
    private static final int ICON_GAP = 5;

    /** 禁用态不透明度（原型 .45，用 alpha 近似）。 */
    private static final int DISABLED_ALPHA = 115;

    /** 图标色调。 */
    public enum Tone {
        /** 普通胶囊。 */
        NEUTRAL,
        /** 受限语义：警告色描边与图标。 */
        GUARDED,
        /** 放行语义：危险色描边与图标。 */
        OPEN
    }

    /** 左侧图标；{@code null} 表示不画。 */
    private transient IconName leadingIcon;

    /** 右侧是否显示下拉箭头。 */
    private final boolean arrowVisible;

    /** 语义色调。 */
    private Tone tone = Tone.NEUTRAL;

    /** 是否展开中（展开时保持按下态底色）。 */
    private boolean expanded;

    /**
     * 创建胶囊按钮。
     *
     * @param text        显示文本
     * @param leadingIcon 左侧图标；{@code null} 不显示
     * @param arrowVisible 是否显示右侧下拉箭头
     */
    public ChipButton(String text, IconName leadingIcon, boolean arrowVisible) {
        super(text);
        this.leadingIcon = leadingIcon;
        this.arrowVisible = arrowVisible;
        setFont(FableCodeTokens.fontMeta());
        setForeground(FableCodeTokens.textSecondary());
        setOpaque(false);
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setRolloverEnabled(true);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(0, PADDING_X, 0, PADDING_X));
        getAccessibleContext().setAccessibleName(text);
    }

    /**
     * 设置左侧图标。
     *
     * @param icon 图标；{@code null} 表示不画
     */
    public void setLeadingIcon(IconName icon) {
        this.leadingIcon = icon;
        repaint();
    }

    /**
     * 设置语义色调。
     *
     * @param newTone 色调
     */
    public void setTone(Tone newTone) {
        this.tone = newTone == null ? Tone.NEUTRAL : newTone;
        repaint();
    }

    /**
     * 设置是否处于展开态。
     *
     * @param value {@code true} 表示弹层已展开
     */
    public void setExpanded(boolean value) {
        this.expanded = value;
        repaint();
    }

    /** 边框色：按色调取，普通态用 --border。 */
    private java.awt.Color borderColor() {
        return switch (tone) {
            case GUARDED -> FableCodeTokens.alpha(FableCodeTokens.warning(), 89);
            case OPEN -> FableCodeTokens.alpha(FableCodeTokens.danger(), 89);
            case NEUTRAL -> FableCodeTokens.border();
        };
    }

    /** 图标色：按色调取，普通态用 --text-3。 */
    private java.awt.Color iconColor() {
        return switch (tone) {
            case GUARDED -> FableCodeTokens.warning();
            case OPEN -> FableCodeTokens.danger();
            case NEUTRAL -> FableCodeTokens.textMuted();
        };
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics metrics = getFontMetrics(getFont());
        Insets insets = getInsets();
        int width = metrics.stringWidth(getText()) + insets.left + insets.right;
        if (leadingIcon != null) {
            width += ICON_SIZE + ICON_GAP;
        }
        if (arrowVisible) {
            width += ICON_SIZE + ICON_GAP;
        }
        return new Dimension(width, HEIGHT);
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
            int width = getWidth();
            int height = getHeight();
            boolean hover = getModel().isRollover() && isEnabled();

            if (isEnabled() && (hover || expanded)) {
                copy.setColor(FableCodeTokens.raised());
                copy.fillRoundRect(0, 0, width, height, RADIUS * 2, RADIUS * 2);
            }
            copy.setColor(isEnabled()
                    ? (hover ? FableCodeTokens.borderStrong() : borderColor())
                    : FableCodeTokens.alpha(borderColor(), DISABLED_ALPHA));
            copy.drawRoundRect(0, 0, width - 1, height - 1, RADIUS * 2, RADIUS * 2);

            if (isFocusOwner()) {
                copy.setColor(FableCodeTokens.accent());
                copy.drawRoundRect(2, 2, width - 5, height - 5, RADIUS * 2, RADIUS * 2);
            }

            /* 图标与箭头自绘：文字交给 super，保证基线与 JButton 一致。 */
            int centerY = height / 2;
            Insets insets = getInsets();
            int cursorX = insets.left;
            if (leadingIcon != null) {
                drawIcon(copy, leadingIcon, cursorX, centerY);
                cursorX += ICON_SIZE + ICON_GAP;
            }
            if (arrowVisible) {
                drawIcon(copy, IconName.CHEVRON_DOWN,
                        width - insets.right - ICON_SIZE, centerY);
            }
        } finally {
            copy.dispose();
        }
        super.paintComponent(graphics);
    }

    /**
     * 画一个 13px 图标并垂直居中。
     *
     * @param graphics 画笔
     * @param icon     图标
     * @param x        左边界
     * @param centerY  垂直中心
     */
    private void drawIcon(Graphics2D graphics, IconName icon, int x, int centerY) {
        int y = centerY - ICON_SIZE / 2;
        java.awt.Color color = isEnabled() ? iconColor()
                : FableCodeTokens.alpha(iconColor(), DISABLED_ALPHA);
        FableCodeIcons.of(icon, ICON_SIZE, color).paintIcon(this, graphics, x, y);
    }

    @Override
    protected void paintBorder(Graphics graphics) {
        /* 边框在 paintComponent 里统一画，避免与圆角描边叠两层。 */
    }
}
