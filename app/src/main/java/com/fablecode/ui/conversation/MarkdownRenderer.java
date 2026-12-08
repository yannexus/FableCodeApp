package com.fablecode.ui.conversation;

import com.fablecode.ui.components.FCodeBlock;
import com.fablecode.ui.components.FMessageBody;
import com.fablecode.ui.conversation.markdown.MarkdownBlock;
import com.fablecode.ui.conversation.markdown.MarkdownInline;
import com.fablecode.ui.conversation.markdown.MarkdownParser;
import com.fablecode.ui.conversation.markdown.MarkdownStreamParser;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.text.TextAlignment;

/**
 * Markdown → 消息正文的渲染器。
 *
 * <p>
 * 只做「块到组件」的翻译：{@link MarkdownParser} 负责语法，{@link FMessageBody} 负责排版，
 * 这里把两者接起来。五种块各自的落点：
 * </p>
 *
 * <ul>
 *   <li>{@link MarkdownBlock.Paragraph} → {@link FMessageBody#paragraph(List)}</li>
 *   <li>{@link MarkdownBlock.Heading} → {@link FMessageBody#heading(List)}</li>
 *   <li>{@link MarkdownBlock.ListItem} → {@link FMessageBody#listItem(String, List)}
 *       （无序用圆点，有序用 {@code "1."} 形式的序号）</li>
 *   <li>{@link MarkdownBlock.CodeFence} → {@link FCodeBlock}，语言标签取围栏后的语言；没有语言则不显示</li>
 *   <li>{@link MarkdownBlock.Table} → {@link FMessageBody#table(List, List, List)}（GFM 管道表格）</li>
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
      append(body, block);
    }
  }

  /**
   * 增量渲染（流式）：未收口的尾表先不出块，表格按定稿行数一次性挂出。
   *
   * @param body     目标正文
   * @param markdown Markdown 原文
   * @param rendered 上一次渲染的块列表（空表示需要整表重建）
   * @return 本次渲染的块列表，供下一次增量渲染使用
   */
  static List<MarkdownBlock> renderIncremental(FMessageBody body, String markdown,
      List<MarkdownBlock> rendered) {
    return renderIncremental(body, markdown, rendered, true);
  }

  /**
   * 增量渲染：已稳定的块不重建，只重建最后一个未闭合块与之后新增的块。
   *
   * <p>流式输出时每个分片都会让解析结果变长，但只有最后一块还在变化。整表
   * {@code clear()} + 重建不仅成本随正文线性增长，还会让正文高度瞬间塌陷再撑开，
   * 触发 ScrollPane 把跟底位置归零。这里保留前缀块节点，只替换尾部。</p>
   *
   * <p>{@code streaming=false} 用于消息定稿：此前为了不显示未成形表格 / 不逐步撑高而
   * 暂缓的尾表，会在这里按最终行数一次性补上。</p>
   *
   * @param body      目标正文
   * @param markdown  Markdown 原文
   * @param rendered  上一次渲染的块列表（空表示需要整表重建）
   * @param streaming true 表示流式阶段
   * @return 本次渲染的块列表，供下一次增量渲染使用
   */
  static List<MarkdownBlock> renderIncremental(FMessageBody body, String markdown,
      List<MarkdownBlock> rendered, boolean streaming) {
    return renderBlockList(body, MarkdownParser.parse(markdown, streaming), rendered);
  }

  /**
   * 增量渲染（流式增量解析版）：只重解析尾部，前缀块直接复用。
   *
   * <p>{@link MarkdownStreamParser} 已经负责切出稳定前缀；这里只做「块列表 → 节点」的对账，
   * 与字符串版共用同一套前缀比较逻辑。</p>
   *
   * @param body     目标正文
   * @param markdown 增量解析器（已追加到最新文本）
   * @param rendered 上一次渲染的块列表
   * @param streaming true 表示流式阶段
   * @return 本次渲染的块列表，供下一次增量渲染使用
   */
  static List<MarkdownBlock> renderIncremental(FMessageBody body, MarkdownStreamParser markdown,
      List<MarkdownBlock> rendered, boolean streaming) {
    return renderBlockList(body, markdown.blocks(streaming), rendered);
  }

  /**
   * 把新块列表与上一次的结果对账：稳定前缀保留节点，只重建尾块与新增块。
   *
   * @param body     目标正文
   * @param blocks   本次完整块列表
   * @param rendered 上一次渲染的块列表（空表示需要整表重建）
   * @return 本次渲染的块列表
   */
  private static List<MarkdownBlock> renderBlockList(FMessageBody body,
      List<MarkdownBlock> blocks, List<MarkdownBlock> rendered) {
    int keep = rendered == null ? 0 : rendered.size();
    if (keep == 0 || keep > blocks.size()) {
      rebuild(body, blocks);
      return blocks;
    }

    if (keep == blocks.size()) {
      // 块数不变：只要求「除尾块以外」的前缀稳定，尾块允许继续增长。
      // 不能把尾块也算进前缀——流式最常见的正是尾段落 / 尾列表项在变长，
      // 一旦纳入比较，每个分片都会退化成整表重建（节点全部换新、选区与滚动被重置）。
      boolean prefixStable = keep == 1
          || blocks.subList(0, keep - 1).equals(rendered.subList(0, keep - 1));
      if (!prefixStable) {
        rebuild(body, blocks);
        return blocks;
      }
      MarkdownBlock tail = blocks.get(keep - 1);
      if (tail instanceof MarkdownBlock.Paragraph paragraph
          && body.updateLastParagraph(inlines(paragraph.inlines()))) {
        return blocks;
      }
      if (tail instanceof MarkdownBlock.CodeFence fence
          && body.updateLastCodeBlock(fence.language(), fence.code())) {
        return blocks;
      }
      if (tail instanceof MarkdownBlock.Table table
          && body.updateLastTable(tableCells(table.header()), tableRows(table.rows()),
              alignments(table.aligns()))) {
        return blocks;
      }
      if (tail instanceof MarkdownBlock.ListItem item
          && body.updateLastListItem(item.ordered() ? item.index() + "." : "•", item.depth(),
              inlines(item.inlines()))) {
        return blocks;
      }
      // 尾块类型变了（例如段落回溯成列表 / 代码块）：只重建尾块。
      body.removeLastBlock();
      append(body, tail);
      return blocks;
    }

    // 新增块：旧尾块此时已经收口，整个旧前缀都必须一致，才能直接追加。
    boolean prefixStable = blocks.subList(0, keep).equals(rendered);
    if (!prefixStable) {
      rebuild(body, blocks);
      return blocks;
    }
    for (int index = keep; index < blocks.size(); index++) {
      append(body, blocks.get(index));
    }
    return blocks;
  }

  /**
   * 整表重建（结构回溯或首帧）。
   *
   * @param body   目标正文
   * @param blocks 完整块列表
   */
  private static void rebuild(FMessageBody body, List<MarkdownBlock> blocks) {
    body.clear();
    for (MarkdownBlock block : blocks) {
      append(body, block);
    }
  }

  /**
   * 追加单个块节点。
   *
   * @param body  目标正文
   * @param block 块
   */
  private static void append(FMessageBody body, MarkdownBlock block) {
    switch (block) {
      case MarkdownBlock.Paragraph paragraph -> body.paragraph(inlines(paragraph.inlines()));
      case MarkdownBlock.Heading heading -> body.heading(inlines(heading.inlines()));
      case MarkdownBlock.ListItem item -> body.listItem(
          item.ordered() ? item.index() + "." : "•", item.depth(), inlines(item.inlines()));
      case MarkdownBlock.CodeFence fence -> body.addNode(FCodeBlock.of(fence.language(), fence.code()));
      case MarkdownBlock.Table table -> body.table(tableCells(table.header()),
          tableRows(table.rows()), alignments(table.aligns()));
    }
  }

  /**
   * 表格单元格（Markdown 片段 → 正文片段）。
   *
   * @param cells 单元格
   * @return 正文单元格
   */
  private static List<List<FMessageBody.Inline>> tableCells(List<List<MarkdownInline>> cells) {
    List<List<FMessageBody.Inline>> result = new ArrayList<>(cells.size());
    for (List<MarkdownInline> cell : cells) {
      result.add(inlines(cell));
    }
    return result;
  }

  /**
   * 表格数据行（Markdown 片段 → 正文片段）。
   *
   * @param rows 表格行
   * @return 正文行
   */
  private static List<List<List<FMessageBody.Inline>>> tableRows(
      List<List<List<MarkdownInline>>> rows) {
    List<List<List<FMessageBody.Inline>>> result = new ArrayList<>(rows.size());
    for (List<List<MarkdownInline>> row : rows) {
      result.add(tableCells(row));
    }
    return result;
  }

  /**
   * 表格列对齐 → JavaFX 文本对齐。
   *
   * @param aligns Markdown 对齐
   * @return 文本对齐
   */
  private static List<TextAlignment> alignments(List<MarkdownBlock.Align> aligns) {
    List<TextAlignment> result = new ArrayList<>(aligns.size());
    for (MarkdownBlock.Align align : aligns) {
      result.add(switch (align) {
        case CENTER -> TextAlignment.CENTER;
        case RIGHT -> TextAlignment.RIGHT;
        case LEFT -> TextAlignment.LEFT;
      });
    }
    return result;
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
