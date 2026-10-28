package com.fablecode.ui.conversation;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.ui.conversation.markdown.MarkdownBlock;
import com.fablecode.ui.conversation.markdown.MarkdownParser;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

/**
 * 一条消息（原型 {@code .msg}）：角色行（who + time）→ 正文 → 工具活动行。
 *
 * <p>按 {@code UI_DESIGN.md} §6.1 的结构要求：<b>不给每段包卡片</b>。用户消息只在
 * <em>正文</em>外裹一层轻底色气泡（surface + 6px 圆角 + 10/12 内边距），角色行留在气泡外；
 * Agent 正文直接落在 canvas 上。工具活动在正文之后作为紧凑行列表出现，上下用 1px
 * 分隔线收口（原型 {@code .tool-rows}）。</p>
 */
public final class MessageBlock extends FStack {

    /** 角色行与正文的间距（原型 {@code .msg} gap 8）。 */
    private static final int HEAD_GAP = WorkbenchMetrics.MESSAGE_HEAD_GAP;

    /** 段落之间的间距（原型 {@code p} margin-bottom 10）。 */
    private static final int PARAGRAPH_GAP = WorkbenchMetrics.PARAGRAPH_GAP;

    /** 标题上方留白（原型 {@code h3} margin-top 16）。 */
    private static final int HEADING_TOP_GAP = 16;

    /** 代码块上方间距（原型 {@code .code-block} margin-top 12）。 */
    private static final int CODE_TOP_GAP = 12;

    /** 列表项之间的间距（原型 {@code li} margin 3）。 */
    private static final int LIST_ITEM_GAP = 3;

    /** 工具活动区上方间距（原型 {@code .tool-rows} margin-top 12）。 */
    private static final int TOOL_TOP_GAP = 12;

    /** 工具活动区下方间距（原型 {@code .tool-rows} margin-bottom 2）。 */
    private static final int TOOL_BOTTOM_GAP = 2;

    /** 消息模型。 */
    private final transient ChatMessage message;

    /**
     * 创建消息块。
     *
     * @param message 消息模型
     */
    public MessageBlock(ChatMessage message) {
        super(FStackDirection.VERTICAL, HEAD_GAP);
        this.message = message;
        setOpaque(false);

        add(createHead());
        addBody();
        addTools();
    }

    /**
     * 取消息模型。
     *
     * @return 消息模型
     */
    public ChatMessage message() {
        return message;
    }

    /**
     * 创建角色行：who + time（原型 {@code .msg-head}）。
     *
     * @return 角色行
     */
    private FStack createHead() {
        FStack row = new FStack(FStackDirection.HORIZONTAL, HEAD_GAP);
        row.setOpaque(false);
        // Agent 消息显示 Agent 名称（原型里的 "OpenCode"），用户消息显示角色标签。
        String label = message.role() == MessageRole.AGENT && !message.author().isBlank()
                ? message.author() : I18n.get(message.role().labelKey());
        JLabel who = new JLabel(label);
        who.setFont(FableCodeTokens.fontControl());
        // 原型两个角色的 who 都取 text-2，靠正文本身的亮度区分主次。
        who.setForeground(FableCodeTokens.textSecondary());
        row.add(who, FStackAlignment.CENTER);
        if (!message.time().isBlank()) {
            JLabel time = new JLabel(message.time());
            time.setFont(FableCodeTokens.fontMeta());
            time.setForeground(FableCodeTokens.textMuted());
            row.add(time, FStackAlignment.CENTER);
        }
        return row;
    }

    /**
     * 装配正文：Markdown 原文 → 块视图；用户消息外包一层轻底色气泡。
     */
    private void addBody() {
        List<MarkdownBlock> blocks = MarkdownParser.parse(message.markdown());
        if (blocks.isEmpty()) {
            return;
        }
        FStack body = new FStack(FStackDirection.VERTICAL, PARAGRAPH_GAP);
        body.setOpaque(false);
        for (int index = 0; index < blocks.size(); index++) {
            MarkdownBlock block = blocks.get(index);
            JComponent view = switch (block) {
                case MarkdownBlock.Paragraph paragraph -> RichTextView.paragraph(paragraph.inlines());
                case MarkdownBlock.Heading heading -> RichTextView.heading(heading.inlines());
                case MarkdownBlock.ListItem item -> RichTextView.listItem(item.inlines(),
                        item.ordered(), item.index());
                case MarkdownBlock.CodeFence fence -> new CodeBlock(fence);
            };
            // 块级留白：标题上方 16、代码块上方 12、列表项上下 3；段落间距由 body 的 gap 统一给。
            if (block instanceof MarkdownBlock.Heading) {
                view.setBorder(BorderFactory.createEmptyBorder(index == 0 ? 0 : HEADING_TOP_GAP,
                        0, 0, 0));
            } else if (block instanceof MarkdownBlock.CodeFence) {
                view.setBorder(BorderFactory.createEmptyBorder(CODE_TOP_GAP, 0, 0, 0));
            } else if (block instanceof MarkdownBlock.ListItem) {
                view.setBorder(BorderFactory.createEmptyBorder(LIST_ITEM_GAP, 0, LIST_ITEM_GAP, 0));
            }
            if (view instanceof RichTextView rich && message.streaming()
                    && index == blocks.size() - 1) {
                rich.setCaretVisible(true);
            }
            body.add(view);
        }
        if (message.role() == MessageRole.USER) {
            UserBubble bubble = new UserBubble();
            bubble.add(body);
            add(bubble);
            return;
        }
        add(body);
    }

    /**
     * 装配工具活动行（原型 {@code .tool-rows}：上下 1px 边框收口，行间 1px 分隔）。
     */
    private void addTools() {
        if (message.tools().isEmpty()) {
            return;
        }
        FStack rows = new FStack(FStackDirection.VERTICAL, 0);
        rows.setOpaque(false);
        rows.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(TOOL_TOP_GAP, 0, TOOL_BOTTOM_GAP, 0),
                BorderFactory.createMatteBorder(1, 0, 1, 0, FableCodeTokens.border())));
        List<ToolActivityRow> toolRows = ToolActivityRow.rowsOf(message.tools());
        for (int index = 0; index < toolRows.size(); index++) {
            if (index > 0) {
                rows.add(divider());
            }
            rows.add(toolRows.get(index));
        }
        add(rows);
    }

    /**
     * 创建 1px 分隔线。
     *
     * @return 分隔线组件
     */
    private static JPanel divider() {
        JPanel divider = new JPanel();
        divider.setOpaque(true);
        divider.setBackground(FableCodeTokens.border());
        divider.setPreferredSize(new Dimension(0, 1));
        divider.setMinimumSize(new Dimension(0, 1));
        return divider;
    }

    /**
     * 用户消息气泡：只有正文使用轻底色与 6px 圆角，角色行不进入气泡。
     */
    private static final class UserBubble extends FStack {

        /**
         * 创建气泡容器。
         */
        private UserBubble() {
            super(FStackDirection.VERTICAL, 0);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.USER_BUBBLE_PADDING_Y,
                    WorkbenchMetrics.USER_BUBBLE_PADDING_X,
                    WorkbenchMetrics.USER_BUBBLE_PADDING_Y,
                    WorkbenchMetrics.USER_BUBBLE_PADDING_X));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                copy.setColor(FableCodeTokens.surface());
                copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS,
                        WorkbenchMetrics.RADIUS);
            } finally {
                copy.dispose();
            }
            super.paintComponent(graphics);
        }
    }
}
