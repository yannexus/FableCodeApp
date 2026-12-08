package com.fablecode.ui.conversation.markdown;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 流式 Markdown 增量解析器：只重解析仍会变化的尾部，已完成的前缀直接复用。
 *
 * <p>{@link MarkdownParser#parse(String, boolean)} 每次都要切分全文并重新扫描所有行；
 * 流式输出每来一个分片就整篇重解析，成本随消息长度线性增长，单条超长回复会越来越慢。
 * 本类把「已经收口、后续追加也不可能改变」的行切出去，只让尾部进入解析器。</p>
 *
 * <p><b>安全切点</b>：空行之后的下一行。空行会冲刷段落、结束列表续写与表格，是天然的中性
 * 位置。只满足这个还不够：</p>
 *
 * <ul>
 *   <li>围栏代码块内部的空行不算——围栏要等闭合后才能切。</li>
 *   <li>最后一个非空行含 {@code |} 时不切：后文如果全是管道行，整段可能被
 *       {@code pendingTable} 吞掉，或重新识别成表格；已经切出去的段落不能再被改写。</li>
 *   <li>列表缩进栈不会被空行清空（只有段落 / 标题 / 围栏 / 表格会清），所以切点要保存
 *       当时的缩进栈，尾部解析时原样恢复，跨空行续写的嵌套列表层级才不会变浅。</li>
 * </ul>
 *
 * <p>切出去的区间用非流式规则解析（它已经不在流式末尾，表格可以定稿），尾部继续按
 * {@code streaming} 规则解析；两者拼接的结果与 {@link MarkdownParser#parse(String, boolean)}
 * 完全一致。类本身有状态，只能在 JavaFX 线程上串行调用。</p>
 */
public final class MarkdownStreamParser {

  /** 已完整收到换行的行（不含行尾 {@code \r}）。 */
  private final List<String> completeLines = new ArrayList<>();

  /** 最后一个尚未收到换行的半行；分片可能把一行拆开，必须留到下一片。 */
  private final StringBuilder partial = new StringBuilder();

  /** 已切出去的前缀块，后续追加不会再改变。 */
  private List<MarkdownBlock> committedBlocks = List.of();

  /** 尾部第一行的下标；之前的行都已切进 {@link #committedBlocks}。 */
  private int checkpointLine;

  /** 切点处的列表缩进栈（栈顶在前）。 */
  private List<Integer> checkpointIndents = List.of();

  /** 已扫描到的行下标（用于增量寻找切点，避免每片重扫全文）。 */
  private int scanLine;

  /** 扫描到 {@link #scanLine} 时是否处在围栏代码块内。 */
  private boolean scanInFence;

  /** 扫描到的最后一个非空行是否含 {@code |}（判断切点是否安全）。 */
  private boolean lastNonEmptyHasPipe;

  /**
   * 追加一段流式文本。
   *
   * @param chunk 文本片段，可为 null 或空串
   */
  public void append(String chunk) {
    if (chunk == null || chunk.isEmpty()) {
      return;
    }
    // 只扫描新追加的部分：半行可能很长（压缩 JSON 等），不能每片都从头找换行。
    int searchFrom = partial.length();
    partial.append(chunk);
    int lineStart = 0;
    int newline;
    while ((newline = partial.indexOf("\n", searchFrom)) >= 0) {
      int end = newline;
      if (end > lineStart && partial.charAt(end - 1) == '\r') {
        end--;
      }
      completeLines.add(partial.substring(lineStart, end));
      lineStart = newline + 1;
      searchFrom = lineStart;
    }
    if (lineStart > 0) {
      partial.delete(0, lineStart);
    }
  }

  /**
   * 按当前累积文本解析块列表。
   *
   * @param streaming true 表示流式阶段（未收口表格暂缓）；false 用于消息定稿
   * @return 与 {@link MarkdownParser#parse(String, boolean)} 相同的结果
   */
  public List<MarkdownBlock> blocks(boolean streaming) {
    if (completeLines.isEmpty() && partial.isEmpty()) {
      return List.of();
    }
    String[] lines = new String[completeLines.size() + 1];
    completeLines.toArray(lines);
    lines[completeLines.size()] = partial.toString();
    advanceCheckpoint(lines);
    MarkdownParser.Segment tail = MarkdownParser.parseLines(lines, checkpointLine, lines.length,
        streaming, new ArrayDeque<>(checkpointIndents));
    if (committedBlocks.isEmpty()) {
      return tail.blocks();
    }
    if (tail.blocks().isEmpty()) {
      return committedBlocks;
    }
    List<MarkdownBlock> all = new ArrayList<>(committedBlocks.size() + tail.blocks().size());
    all.addAll(committedBlocks);
    all.addAll(tail.blocks());
    return List.copyOf(all);
  }

  /**
   * 当前累积的完整原文（用于测试 / 调试；不参与解析）。
   *
   * @return Markdown 原文
   */
  public String text() {
    StringBuilder builder = new StringBuilder();
    for (String line : completeLines) {
      builder.append(line).append('\n');
    }
    builder.append(partial);
    return builder.toString();
  }

  /**
   * 丢弃全部状态，开始下一条消息的流式解析。
   */
  public void reset() {
    completeLines.clear();
    partial.setLength(0);
    committedBlocks = List.of();
    checkpointLine = 0;
    checkpointIndents = List.of();
    scanLine = 0;
    scanInFence = false;
    lastNonEmptyHasPipe = false;
  }

  /**
   * 从上次扫描位置继续找安全切点，并把切点之前的前缀解析掉。
   *
   * @param lines 当前全部行（末尾是可能还在增长的半行）
   */
  private void advanceCheckpoint(String[] lines) {
    // 只有收到换行的行才能作为切点：切点必须落在行首，半行随时会变长。
    int limit = completeLines.size();
    int candidate = -1;
    for (int index = scanLine; index < limit; index++) {
      String line = lines[index];
      if (MarkdownParser.isFenceLine(line)) {
        scanInFence = !scanInFence;
        lastNonEmptyHasPipe = false;
      } else if (!scanInFence && line.isBlank()) {
        if (!lastNonEmptyHasPipe) {
          candidate = index + 1;
        }
      } else if (!scanInFence && !line.isBlank()) {
        lastNonEmptyHasPipe = line.indexOf('|') >= 0;
      }
    }
    scanLine = limit;
    if (candidate <= checkpointLine) {
      return;
    }
    MarkdownParser.Segment committed = MarkdownParser.parseLines(lines, checkpointLine, candidate,
        false, new ArrayDeque<>(checkpointIndents));
    List<MarkdownBlock> merged = new ArrayList<>(
        committedBlocks.size() + committed.blocks().size());
    merged.addAll(committedBlocks);
    merged.addAll(committed.blocks());
    committedBlocks = List.copyOf(merged);
    checkpointLine = candidate;
    checkpointIndents = committed.listIndents();
  }
}
