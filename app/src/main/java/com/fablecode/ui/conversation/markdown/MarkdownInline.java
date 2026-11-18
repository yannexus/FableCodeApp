package com.fablecode.ui.conversation.markdown;

/**
 * 行内富文本片段（{@code docs/UI_DESIGN.md} §6.2 的 Markdown 子集）。
 *
 * <p>只用 sealed 三态表达首期支持的语法：普通文本、行内代码、加粗。其余语法
 * （链接、斜体、删除线、表格、图片）一律按可读纯文本落在 {@link Text} 里，
 * 不吞内容、也不假装渲染。</p>
 */
public sealed interface MarkdownInline {

    /**
     * 该片段对应的纯文本（含标记符号以外的原文）。
     *
     * @return 纯文本
     */
    String text();

    /**
     * 普通文本片段。
     *
     * @param text 文本内容
     */
    record Text(String text) implements MarkdownInline {
    }

    /**
     * 行内代码片段（反引号包裹）。
     *
     * @param text 代码内容（不含反引号）
     */
    record Code(String text) implements MarkdownInline {
    }

    /**
     * 加粗片段（双星号包裹）。
     *
     * @param text 加粗文本（不含星号）
     */
    record Bold(String text) implements MarkdownInline {
    }
}
