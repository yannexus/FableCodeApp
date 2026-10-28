package com.fablecode.ui.component;

import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.text.AttributedCharacterIterator;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;

/**
 * 自动换行的纯文本视图（单一段落，单一字体与颜色）。
 *
 * <p>为什么不用 {@code JTextArea}：{@code JTextArea} 设置 {@code setLineWrap(true)} 之后
 * 首选高度仍然按「未换行时的行数」给出，只能靠 {@code setRows(n)} 硬编码行数；
 * 一旦文案或窗口宽度变化就会漏行或留白。而设置页的说明文字全部需要「按可用宽度折行、
 * 高度随内容走」，因此这里与 {@code RichTextView} 走同一套 {@link TextLayout} +
 * {@link LineBreakMeasurer} 排版，只是不做富文本。</p>
 *
 * <p>本类只负责排版与绘制，不接收用户输入、不参与焦点链。</p>
 */
public final class WrapText extends JComponent {

    /** 宽度未知时用于试排的默认宽度（首次布局前）。 */
    private static final int DEFAULT_MEASURE_WIDTH = 480;

    /** 单行文本。 */
    private String text;

    /** 字体。 */
    private final Font font;

    /** 颜色。 */
    private Color color;

    /** 行高倍数（相对字号）。 */
    private final float lineHeight;

    /** 最近一次排版的可用宽度，-1 表示尚未排版。 */
    private transient int measuredWidth = -1;

    /** 排版结果。 */
    private transient List<TextLayout> lines = List.of();

    /** 排版后的总高度。 */
    private transient int contentHeight;

    /**
     * 排版用的字体渲染上下文。
     *
     * <p>JComponent 不暴露 {@code FontRenderContext}，首次绘制时从画笔取一份真实值；
     * 绘制前先用等价默认值试排一次，保证布局先于绘制发生时也有高度。</p>
     */
    private transient FontRenderContext renderContext = new FontRenderContext(null, true, false);

    /**
     * 创建换行文本。
     *
     * @param text  文本，可为 null
     * @param font  字体
     * @param color 颜色
     */
    public WrapText(String text, Font font, Color color) {
        this(text, font, color, 1.5f);
    }

    /**
     * 创建换行文本。
     *
     * @param text       文本，可为 null
     * @param font       字体
     * @param color      颜色
     * @param lineHeight 行高倍数（相对字号）
     */
    public WrapText(String text, Font font, Color color, float lineHeight) {
        this.text = text == null ? "" : text;
        this.font = font;
        this.color = color;
        this.lineHeight = lineHeight <= 0f ? 1.5f : lineHeight;
        setOpaque(false);
    }

    /**
     * 替换文本（高度会随内容变化，因此重置排版缓存并触发重新布局）。
     *
     * @param text 新文本，可为 null
     */
    public void setText(String text) {
        String next = text == null ? "" : text;
        if (next.equals(this.text)) {
            return;
        }
        this.text = next;
        measuredWidth = -1;
        revalidate();
        repaint();
    }

    /**
     * 设置颜色。
     *
     * @param color 颜色
     */
    public void setTextColor(Color color) {
        this.color = color;
        repaint();
    }

    /**
     * 取当前文本。
     *
     * @return 文本
     */
    public String getText() {
        return text;
    }

    @Override
    public Dimension getPreferredSize() {
        int measureWidth = getWidth() > 0 ? getWidth() : DEFAULT_MEASURE_WIDTH;
        ensureLayout(measureWidth);
        return new Dimension(measureWidth, contentHeight);
    }

    @Override
    public Dimension getMinimumSize() {
        // 换行结果不能靠压缩宽度再变，最小高度与首选一致。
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
            copy.setColor(color);
            int top = 0;
            int lineAdvance = lineAdvance();
            for (TextLayout layout : lines) {
                float slack = lineAdvance - layout.getAscent() - layout.getDescent();
                int baseline = top + Math.round(layout.getAscent() + Math.max(0f, slack / 2f));
                layout.draw(copy, 0, baseline);
                top += lineAdvance;
            }
        } finally {
            copy.dispose();
        }
    }

    /**
     * 单行行距（像素）。
     *
     * @return 行距
     */
    private int lineAdvance() {
        return Math.max(1, Math.round(font.getSize2D() * lineHeight));
    }

    /**
     * 按可用宽度重新排版（宽度未变时复用上次结果）。
     *
     * @param width 可用宽度
     */
    private void ensureLayout(int width) {
        int available = Math.max(1, width);
        if (measuredWidth == available && !lines.isEmpty()) {
            return;
        }
        measuredWidth = available;
        lines = List.of();
        contentHeight = 0;
        if (text.isEmpty()) {
            // 空串也要占一行高度，避免「有这一行」与「没有这一行」的布局来回跳。
            contentHeight = lineAdvance();
            return;
        }
        AttributedString attributed = new AttributedString(text);
        attributed.addAttribute(TextAttribute.FONT, font);
        AttributedCharacterIterator iterator = attributed.getIterator();
        LineBreakMeasurer measurer = new LineBreakMeasurer(iterator, renderContext);
        List<TextLayout> result = new ArrayList<>();
        while (measurer.getPosition() < iterator.getEndIndex()) {
            TextLayout layout = measurer.nextLayout(available);
            if (layout == null) {
                break;
            }
            result.add(layout);
        }
        lines = List.copyOf(result);
        contentHeight = lineAdvance() * lines.size();
    }

    /**
     * 便捷构造：正文说明（12px 次要色、行高 1.55）。
     *
     * @param text 文本
     * @return 视图
     */
    public static WrapText hint(String text) {
        return new WrapText(text, com.fablecode.ui.theme.FableCodeTokens.fontMeta(),
                com.fablecode.ui.theme.FableCodeTokens.textMuted(),
                (float) WorkbenchMetrics.SETTINGS_DESC_LINE_HEIGHT);
    }
}
