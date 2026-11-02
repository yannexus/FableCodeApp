package com.fablecode.ui.conversation;

import com.fablecode.ui.components.FCodeBlock;
import com.fablecode.ui.components.FMessageBody;
import com.fablecode.ui.conversation.markdown.MarkdownBlock;
import com.fablecode.ui.conversation.markdown.MarkdownInline;
import com.fablecode.ui.conversation.markdown.MarkdownParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Markdown → 消息正文的渲染器。
 *
 * <p>
 * 只做「块到组件」的翻译：{@link MarkdownParser} 负责语法，{@link FMessageBody} 负责排版，
 * 这里把两者接起来。四种块各自的落点：
 * </p>
 *
 * <ul>
 *   <li>{@link MarkdownBlock.Paragraph} → {@link FMessageBody#paragraph(List)}</li>
 *   <li>{@link MarkdownBlock.Heading} → {@link FMessageBody#heading(List)}</li>
 *   <li>{@link MarkdownBlock.ListItem} → {@link FMessageBody#listItem(String, List)}
 *       （无序用圆点，有序用 {@code "1."} 形式的序号）</li>
 *   <li>{@link MarkdownBlock.CodeFence} → {@link FCodeBlock}，语言标签取围栏后的语言；没有语言则不显示</li>
 * </ul>
 *
 * <p>
 * 不认识的行内语法（链接、斜体等）在解析阶段已经降级成普通文本，所以这里没有「未知块」分支，
 * 也不会吞内容——{@code UI_DESIGN.md} §6.2 的「读得懂优先于渲染全」。
 * </p>
 */
final class MarkdownRenderer {

  /** 工具类禁止实例化。 */
  private MarkdownRenderer() {
  }

  /**
   * 把一段 Markdown 渲染进消息正文。
   *
   * @param body     目标正文
   * @param markdown Markdown 原文（可为 null）
   */
  static void render(FMessageBody body, String markdown) {
    for (MarkdownBlock block : MarkdownParser.parse(markdown)) {
      switch (block) {
        case MarkdownBlock.Paragraph paragraph -> body.paragraph(inlines(paragraph.inlines()));
        case MarkdownBlock.Heading heading -> body.heading(inlines(heading.inlines()));
        case MarkdownBlock.ListItem item -> body.listItem(
            item.ordered() ? item.index() + "." : "•", inlines(item.inlines()));
        case MarkdownBlock.CodeFence fence -> body.addNode(FCodeBlock.of(fence.language(), fence.code()));
      }
    }
  }

  /**
   * Markdown 行内片段 → 正文行内片段。
   *
   * @param source 解析结果
   * @return 正文片段
   */
  private static List<FMessageBody.Inline> inlines(List<MarkdownInline> source) {
    List<FMessageBody.Inline> inlines = new ArrayList<>();
    if (source == null) {
      return inlines;
    }
    for (MarkdownInline inline : source) {
      switch (inline) {
        case MarkdownInline.Text text -> inlines.add(FMessageBody.Inline.text(text.text()));
        case MarkdownInline.Bold bold -> inlines.add(FMessageBody.Inline.bold(bold.text()));
        case MarkdownInline.Code code -> inlines.add(FMessageBody.Inline.code(code.text()));
      }
    }
    return inlines;
  }
}
