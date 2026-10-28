package com.fablecode.ui.settings;

import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 单行「标签 + 说明」设置项（原型 {@code .set-label}）。
 *
 * <p>说明文字必须折行（运行期窗口变窄时会被压扁），因此用继承 {@link JLabel} 的
 * 自绘多行文本而不是普通标签。行高由两段文字的实际高度相加得到，父级 FStack
 * 按首选高度排布。</p>
 */
final class SettingLabel extends JLabel {

    /** 标签行高倍数。 */
    private static final float TITLE_LINE_HEIGHT = 1.4f;

    /** 说明行高倍数（原型 {@code .d} 的 1.5）。 */
    private static final float DESC_LINE_HEIGHT = 1.5f;

    /** 说明与标签的间距（原型 margin-top 3）。 */
    private static final int DESC_GAP = WorkbenchMetrics.SETTINGS_ROW_LABEL_GAP;

    /** 说明文字。 */
    private transient String descriptionText;

    /** 最近一次排版宽度。 */
    private transient int measuredWidth = -1;

    /** 说明文字折行结果。 */
    private transient java.util.List<java.awt.font.TextLayout> descLines = java.util.List.of();

    /** 说明文字总高。 */
    private transient int descHeight;

    /** 唯一一次绘制用的字体渲染上下文。 */
    private transient java.awt.font.FontRenderContext renderContext =
            new java.awt.font.FontRenderContext(null, true, false);

    /**
     * 创建设置项标签。
     *
     * @param title       标签文字（已本地化）
     * @param description 说明文字（已本地化，可为 null）
     */
    SettingLabel(String title, String description) {
        super(title);
        this.descriptionText = description == null ? "" : description;
        setFont(FableCodeTokens.fontControl());
        setForeground(FableCodeTokens.text());
        setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
    }

    /**
     * 更新说明文字。
     *
     * @param description 说明文字
     */
    void setDescription(String description) {
        String next = description == null ? "" : description;
        if (next.equals(descriptionText)) {
            return;
        }
        descriptionText = next;
        measuredWidth = -1;
        revalidate();
        repaint();
    }

    @Override
    public java.awt.Dimension getPreferredSize() {
        int width = getWidth() > 0 ? getWidth() : 360;
        ensureLayout(width);
        java.awt.FontMetrics titleMetrics = getFontMetrics(getFont());
        int titleHeight = Math.round(getFont().getSize2D() * TITLE_LINE_HEIGHT);
        return new java.awt.Dimension(width, titleHeight + (descHeight == 0 ? 0 : DESC_GAP + descHeight));
    }

    @Override
    public java.awt.Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        boolean widthChanged = width != getWidth();
        super.setBounds(x, y, width, height);
        if (widthChanged) {
            measuredWidth = -1;
            revalidate();
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            if (!copy.getFontRenderContext().equals(renderContext)) {
                renderContext = copy.getFontRenderContext();
                measuredWidth = -1;
            }
            ensureLayout(getWidth());
            int titleHeight = Math.round(getFont().getSize2D() * TITLE_LINE_HEIGHT);
            copy.setFont(getFont());
            copy.setColor(getForeground());
            java.awt.FontMetrics titleMetrics = copy.getFontMetrics();
            int baseline = (titleHeight - titleMetrics.getHeight()) / 2 + titleMetrics.getAscent();
            copy.drawString(getText(), 0, baseline);

            if (descLines.isEmpty()) {
                return;
            }
            copy.setFont(FableCodeTokens.fontMeta());
            copy.setColor(FableCodeTokens.textMuted());
            int top = titleHeight + DESC_GAP;
            int lineAdvance = Math.max(1, Math.round(FableCodeTokens.fontMeta().getSize2D()
                    * DESC_LINE_HEIGHT));
            for (java.awt.font.TextLayout layout : descLines) {
                float slack = lineAdvance - layout.getAscent() - layout.getDescent();
                int lineBaseline = top + Math.round(layout.getAscent() + Math.max(0f, slack / 2f));
                layout.draw(copy, 0, lineBaseline);
                top += lineAdvance;
            }
        } finally {
            copy.dispose();
        }
    }

    /**
     * 按可用宽度折行说明文字。
     *
     * @param width 可用宽度
     */
    private void ensureLayout(int width) {
        int available = Math.max(1, width);
        if (measuredWidth == available) {
            return;
        }
        measuredWidth = available;
        descLines = java.util.List.of();
        descHeight = 0;
        if (descriptionText.isEmpty()) {
            return;
        }
        java.text.AttributedString attributed = new java.text.AttributedString(descriptionText);
        attributed.addAttribute(java.awt.font.TextAttribute.FONT, FableCodeTokens.fontMeta());
        java.awt.font.LineBreakMeasurer measurer = new java.awt.font.LineBreakMeasurer(
                attributed.getIterator(), renderContext);
        java.util.List<java.awt.font.TextLayout> result = new java.util.ArrayList<>();
        int end = attributed.getIterator().getEndIndex();
        while (measurer.getPosition() < end) {
            java.awt.font.TextLayout layout = measurer.nextLayout(available);
            if (layout == null) {
                break;
            }
            result.add(layout);
        }
        descLines = java.util.List.copyOf(result);
        descHeight = Math.max(1, Math.round(FableCodeTokens.fontMeta().getSize2D() * DESC_LINE_HEIGHT))
                * descLines.size();
    }

    /**
     * 取当前说明文字（测试用）。
     *
     * @return 说明文字
     */
    String descriptionText() {
        return descriptionText;
    }

    /**
     * 当前使用的次要文字色（供测试核对没有把强调色用在这里）。
     *
     * @return 颜色
     */
    static Color descriptionColor() {
        return FableCodeTokens.textMuted();
    }
}
