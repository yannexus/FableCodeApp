package com.fablecode.ui.conversation;

import com.fablecode.ui.component.TextFit;
import com.fablecode.ui.conversation.markdown.MarkdownInline;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.text.AttributedCharacterIterator;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;

/**
 * 一段富文本（段落 / 标题 / 列表项）的自绘视图。
 *
 * <p>为什么不直接用 {@code JTextPane}：{@code JTextPane} 的富文本靠 StyledDocument +
 * HTML/CSS 子集实现，样式不可控且无法与主题 token 对齐；{@code JEditorPane} 会渲染 HTML，
 * 违反 {@code UI_DESIGN.md} §15.4 的「不要把 HTML 塞进 JEditorPane 当生产渲染」。
 * 因此这里用 {@link TextLayout} + {@link LineBreakMeasurer} 自己排版：换行、行高、
 * 行内代码底色、加粗全部可精确控制，且不会执行任何富文本内容。</p>
 *
 * <p>高度依赖宽度（换行结果随列宽变化），因此与 {@code FAlert} 一样在 {@code setBounds}
 * 里检测宽度变化并 {@code revalidate()}，保证「分配高度」与「绘制占用高度」一致。</p>
 */
public final class RichTextView extends JComponent {

    /** 宽度未知时用于试排的默认宽度（首次布局前）。 */
    private static final int DEFAULT_MEASURE_WIDTH = 640;

    /** 列表项缩进（原型 {@code ul} 的 padding-left 20）。 */
    private static final int LIST_INDENT = 20;

    /** 行内代码左右内边距（原型 {@code code} 的 padding 1px 5px）。 */
    private static final int INLINE_CODE_PADDING = 5;

    /** 行内代码圆角。 */
    private static final int INLINE_CODE_RADIUS = 4;

    /** 流式光标宽度。 */
    private static final int CARET_WIDTH = 2;

    /** 流式光标相对基线的高度比例（原型 14px 高、vertical-align 略降）。 */
    private static final int CARET_HEIGHT = 14;

    /** 行内片段。 */
    private final transient List<MarkdownInline> inlines;

    /** 正文基准字体。 */
    private final Font baseFont;

    /** 正文基准颜色。 */
    private final Color baseColor;

    /** 是否加粗（标题用）。 */
    private final boolean bold;

    /** 列表前缀（"•" 或 "1."），null 表示不是列表项。 */
    private final String bullet;

    /** 最近一次排版的可用宽度，-1 表示尚未排版。 */
    private transient int measuredWidth = -1;

    /** 排版结果：每一行的布局与纵向位置。 */
    private transient List<LaidOutLine> lines = List.of();

    /** 排版后的正文总高度（不含内边距）。 */
    private transient int contentHeight;

    /** 行内代码的字符区间（用于先铺底色再画字）。 */
    private transient List<int[]> codeRanges = List.of();

    /** 是否绘制尾部流式光标。 */
    private transient boolean caretVisible;

    /**
     * 排版用的字体渲染上下文。
     *
     * <p>{@link JComponent} 不直接暴露 {@code FontRenderContext}，因此首次绘制时从
     * {@link Graphics2D} 取一份缓存下来（含桌面抗锯齿与会话信息）；布局先于绘制发生时
     * 用一份等价默认值试排，绘制那一趟会用真实值重排一次，保证度量一致。</p>
     */
    private transient java.awt.font.FontRenderContext renderContext =
            new java.awt.font.FontRenderContext(null, true, false);

    /**
     * 创建富文本视图。
     *
     * @param inlines   行内片段
     * @param baseFont  基准字体
     * @param baseColor 基准颜色
     * @param bold      是否整体加粗
     * @param bullet    列表前缀，可为 null
     */
    public RichTextView(List<MarkdownInline> inlines, Font baseFont, Color baseColor, boolean bold,
                        String bullet) {
        this.inlines = List.copyOf(inlines);
        this.baseFont = baseFont;
        this.baseColor = baseColor;
        this.bold = bold;
        this.bullet = bullet;
        setOpaque(false);
    }

    /**
     * 创建段落视图。
     *
     * @param inlines 行内片段
     * @return 段落视图
     */
    public static RichTextView paragraph(List<MarkdownInline> inlines) {
        return new RichTextView(inlines, FableCodeTokens.fontBody(), FableCodeTokens.textBody(),
                false, null);
    }

    /**
     * 创建标题视图（原型 {@code h3}：字号与正文同大、加粗、主体色）。
     *
     * @param inlines 行内片段
     * @return 标题视图
     */
    public static RichTextView heading(List<MarkdownInline> inlines) {
        return new RichTextView(inlines, FableCodeTokens.fontBody(), FableCodeTokens.text(),
                true, null);
    }

    /**
     * 创建列表项视图。
     *
     * @param inlines 行内片段
     * @param ordered 是否有序
     * @param index   有序序号
     * @return 列表项视图
     */
    public static RichTextView listItem(List<MarkdownInline> inlines, boolean ordered, int index) {
        String marker = ordered ? index + "." : "\u2022";
        return new RichTextView(inlines, FableCodeTokens.fontBody(), FableCodeTokens.textBody(),
                false, marker);
    }

    /**
     * 设置是否绘制尾部流式光标（不闪烁，仅在增量期间显示）。
     *
     * @param visible 是否显示
     */
    public void setCaretVisible(boolean visible) {
        if (caretVisible == visible) {
            return;
        }
        caretVisible = visible;
        repaint();
    }

    /**
     * 计算首选尺寸：宽度取可用宽度，高度取换行后的总高。
     *
     * @return 首选尺寸
     */
    @Override
    public Dimension getPreferredSize() {
        int measureWidth = getWidth() > 0 ? getWidth() : DEFAULT_MEASURE_WIDTH;
        ensureLayout(measureWidth);
        return new Dimension(measureWidth, contentHeight);
    }

    /**
     * 最小尺寸与首选同高（换行结果不能靠压缩宽度再变）。
     *
     * @return 最小尺寸
     */
    @Override
    public Dimension getMinimumSize() {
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
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            // 首次绘制时取真实 FontRenderContext 重排一次，之后宽度不变就不再重排。
            if (!copy.getFontRenderContext().equals(renderContext)) {
                renderContext = copy.getFontRenderContext();
                measuredWidth = -1;
            }
            ensureLayout(getWidth());
            paintBullet(copy);
            paintInlineCodeBackgrounds(copy);
            for (LaidOutLine line : lines) {
                line.layout().draw(copy, line.x(), line.baseline());
            }
            paintCaret(copy);
        } finally {
            copy.dispose();
        }
    }

    /**
     * 绘制列表前缀（圆点或序号），与首行基线对齐。
     *
     * @param graphics 画笔
     */
    private void paintBullet(Graphics2D graphics) {
        if (bullet == null || lines.isEmpty()) {
            return;
        }
        graphics.setFont(baseFont);
        graphics.setColor(FableCodeTokens.textMuted());
        FontMetrics metrics = graphics.getFontMetrics();
        LaidOutLine first = lines.get(0);
        String text = TextFit.ellipsize(bullet, metrics, LIST_INDENT - 4);
        graphics.drawString(text, LIST_INDENT - 4 - metrics.stringWidth(text),
                first.baseline());
    }

    /**
     * 绘制行内代码底色（先铺底再画字，避免底色盖住同行的其他文字）。
     *
     * @param graphics 画笔
     */
    private void paintInlineCodeBackgrounds(Graphics2D graphics) {
        if (codeRanges.isEmpty() || lines.isEmpty()) {
            return;
        }
        graphics.setColor(FableCodeTokens.raised());
        for (LaidOutLine line : lines) {
            int lineStart = line.start();
            int lineEnd = line.end();
            for (int[] range : codeRanges) {
                int from = Math.max(range[0], lineStart);
                int to = Math.min(range[1], lineEnd);
                if (from >= to) {
                    continue;
                }
                java.awt.Shape shape = line.layout().getLogicalHighlightShape(from - lineStart,
                        to - lineStart);
                java.awt.Rectangle bounds = shape.getBounds();
                graphics.fillRoundRect(line.x() + bounds.x - INLINE_CODE_PADDING,
                        line.baseline() + bounds.y,
                        bounds.width + INLINE_CODE_PADDING * 2, bounds.height,
                        INLINE_CODE_RADIUS, INLINE_CODE_RADIUS);
            }
        }
    }

    /**
     * 绘制尾部流式光标（不闪烁，符合 §6.2「不做无意义动画」）。
     *
     * @param graphics 画笔
     */
    private void paintCaret(Graphics2D graphics) {
        if (!caretVisible || lines.isEmpty()) {
            return;
        }
        LaidOutLine last = lines.get(lines.size() - 1);
        int x = Math.min(last.x() + (int) last.layout().getAdvance(), getWidth() - CARET_WIDTH);
        graphics.setColor(FableCodeTokens.accent());
        graphics.fillRoundRect(x + 2, last.baseline() - CARET_HEIGHT + 3, CARET_WIDTH,
                CARET_HEIGHT, 1, 1);
    }

    /**
     * 按可用宽度重新排版（宽度未变时直接复用上次结果）。
     *
     * @param width 可用宽度
     */
    private void ensureLayout(int width) {
        int available = Math.max(1, width - (bullet == null ? 0 : LIST_INDENT));
        if (measuredWidth == available && !lines.isEmpty()) {
            return;
        }
        measuredWidth = available;
        lines = List.of();
        contentHeight = 0;
        AttributedString attributed = buildAttributed();
        if (attributed == null) {
            return;
        }
        int lineAdvance = Math.max(1, Math.round(baseFont.getSize2D()
                * (float) WorkbenchMetrics.BODY_LINE_HEIGHT));
        List<LaidOutLine> result = new ArrayList<>();
        AttributedCharacterIterator iterator = attributed.getIterator();
        LineBreakMeasurer measurer = new LineBreakMeasurer(iterator, renderContext);
        int top = 0;
        int x = bullet == null ? 0 : LIST_INDENT;
        while (measurer.getPosition() < iterator.getEndIndex()) {
            int start = measurer.getPosition();
            TextLayout layout = measurer.nextLayout(available);
            if (layout == null) {
                break;
            }
            int end = measurer.getPosition();
            // 行高统一取 1.5 倍字号：TextLayout 的 ascent+descent 不含 CSS 的 line-height 余量，
            // 直接用会让多行正文挤在一起。余量上下各半，基线因此下移半个行距差。
            float slack = lineAdvance - layout.getAscent() - layout.getDescent();
            int baseline = top + Math.round(layout.getAscent() + Math.max(0f, slack / 2f));
            result.add(new LaidOutLine(layout, x, baseline, start, end));
            top += lineAdvance;
        }
        lines = List.copyOf(result);
        contentHeight = top;
    }

    /**
     * 按行内片段构建带字体与颜色的 {@link AttributedString}。
     *
     * @return 属性字符串；无内容时返回 null
     */
    private AttributedString buildAttributed() {
        StringBuilder plain = new StringBuilder();
        List<int[]> ranges = new ArrayList<>();
        for (MarkdownInline inline : inlines) {
            plain.append(inline.text());
        }
        if (plain.isEmpty()) {
            return null;
        }
        AttributedString attributed = new AttributedString(plain.toString());
        attributed.addAttribute(TextAttribute.FONT, baseFont);
        attributed.addAttribute(TextAttribute.FOREGROUND, baseColor);
        if (bold) {
            attributed.addAttribute(TextAttribute.FONT,
                    baseFont.deriveFont(Font.BOLD));
        }
        int cursor = 0;
        for (MarkdownInline inline : inlines) {
            int from = cursor;
            int to = cursor + inline.text().length();
            switch (inline) {
                case MarkdownInline.Code code -> {
                    attributed.addAttribute(TextAttribute.FONT, FableCodeTokens.fontCodeInline(),
                            from, to);
                    attributed.addAttribute(TextAttribute.FOREGROUND, FableCodeTokens.codeInline(),
                            from, to);
                    ranges.add(new int[]{from, to});
                }
                case MarkdownInline.Bold text -> {
                    // 用真字体加粗而不是 WEIGHT 属性：中文界面字体常没有独立的半粗字面，
                    // WEIGHT 会被无声忽略，看起来像「加粗没生效」。
                    attributed.addAttribute(TextAttribute.FONT, baseFont.deriveFont(Font.BOLD),
                            from, to);
                    attributed.addAttribute(TextAttribute.FOREGROUND, FableCodeTokens.text(),
                            from, to);
                }
                case MarkdownInline.Text text -> {
                    // 普通文本无需额外属性。
                }
            }
            cursor = to;
        }
        codeRanges = List.copyOf(ranges);
        return attributed;
    }

    /**
     * 一行排版结果：布局对象、横向起点、首行基线、字符区间。
     *
     * @param layout   文本布局
     * @param x        横向起点
     * @param baseline 基线 y
     * @param start    本行起始字符下标
     * @param end      本行结束字符下标（不含）
     */
    private record LaidOutLine(TextLayout layout, int x, int baseline, int start, int end) {
    }
}
