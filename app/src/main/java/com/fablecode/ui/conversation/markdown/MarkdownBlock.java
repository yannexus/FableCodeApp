package com.fablecode.ui.conversation.markdown;

import java.util.List;

/**
 * 块级 Markdown 片段（首期支持的子集）。
 *
 * <p>渲染顺序即列表顺序；渲染器只认这四种块，遇到别的语法时解析器已把它降级成
 * {@link Paragraph}，因此渲染器不需要「未知块」分支。</p>
 */
public sealed interface MarkdownBlock {

    /**
     * 段落：行内片段按阅读顺序排列。
     *
     * @param inlines 行内片段
     */
    record Paragraph(List<MarkdownInline> inlines) implements MarkdownBlock {
    }

    /**
     * 标题（原型的 {@code h3}，字号与正文同大、加粗、上留白更大）。
     *
     * @param inlines 标题内容
     */
    record Heading(List<MarkdownInline> inlines) implements MarkdownBlock {
    }

    /**
     * 列表项。
     *
     * @param ordered 是否为有序列表项
     * @param index   有序列表项在当前列表中的序号（从 1 开始）；无序时无意义
     * @param inlines 列表项内容
     */
    record ListItem(boolean ordered, int index, List<MarkdownInline> inlines)
            implements MarkdownBlock {
    }

    /**
     * 围栏代码块。
     *
     * @param language 语言标签（可为空串）
     * @param title    代码块标题（通常为文件名，可为空串）
     * @param code     代码原文（保留缩进，不含围栏行）
     */
    record CodeFence(String language, String title, String code) implements MarkdownBlock {
    }
}
