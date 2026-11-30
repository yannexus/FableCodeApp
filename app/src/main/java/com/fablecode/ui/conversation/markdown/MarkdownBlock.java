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
     * @param depth   嵌套层级（0 为顶层）
     * @param inlines 列表项内容
     */
    record ListItem(boolean ordered, int index, int depth, List<MarkdownInline> inlines)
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

    /**
     * GFM 管道表格。
     *
     * @param header 表头单元格（每格是行内片段）
     * @param rows   数据行（行 → 单元格 → 行内片段；每行单元格数与表头一致）
     * @param aligns 每列对齐方式（长度与表头一致）
     */
    record Table(List<List<MarkdownInline>> header, List<List<List<MarkdownInline>>> rows,
            List<Align> aligns) implements MarkdownBlock {

        /**
         * 构造并冻结三个列表，避免调用方后续修改影响块相等性。
         */
        public Table {
            header = List.copyOf(header);
            rows = List.copyOf(rows);
            aligns = List.copyOf(aligns);
        }
    }

    /**
     * 表格列对齐。
     */
    enum Align {
        /** 左对齐。 */
        LEFT,
        /** 居中。 */
        CENTER,
        /** 右对齐。 */
        RIGHT
    }
}
