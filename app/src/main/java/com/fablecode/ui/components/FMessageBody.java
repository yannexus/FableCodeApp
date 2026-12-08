package com.fablecode.ui.components;

import com.fableui.ui.layout.FFlex;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.geometry.Insets;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.TextFlow;

/**
 * 消息正文：段落 / 加粗 / 列表 / 小标题 / 行内代码五种块。
 *
 * <p>
 * **不是 Markdown 渲染器**：块级结构（标题、列表、围栏代码）由调用方拆好再逐块调这里的方法，
 * 行内只认 {@link Inline} 三种片段（文本 / 加粗 / 行内代码）。这样本类不认识任何 Markdown 语法，
 * 语法解析归 {@code ui.conversation.markdown.MarkdownParser}。
 * </p>
 *
 * <p>
 * 为了方便调用方，字符串入口（{@link #paragraph(String)} 等）会就地识别 {@code **加粗**} 与
 * 反引号行内代码；已经解析成 {@link Inline} 列表的调用方走列表入口，不经过正则，不会二次解释。
 * </p>
 *
 * <pre>{@code
 * FMessageBody body = new FMessageBody()
 *     .paragraph("已修改 **3 个文件**，命令 `mvn test` 通过。")
 *     .heading("下一步")
 *     .bullet("补测试")
 *     .addNode(FCodeBlock.of("java", "int x = 1;"));
 * }</pre>
 */
public class FMessageBody extends VBox {

  /** 行内标记：**加粗** 或 `代码`（仅字符串入口使用）。 */
  private static final Pattern INLINE = Pattern.compile("(\\*\\*.+?\\*\\*|`[^`]+`)");

  /** 代码块与后续正文块之间的外部留白（原型代码块的 12px 间距刻度）。 */
  private static final double CODE_BLOCK_FOLLOWING_GAP = 12;

  /** 无序列表项标记（原型 {@code ul > li} 的圆点）。 */
  private static final String BULLET = "•";

  /**
   * 列表标记列的固定宽度。
   *
   * <p>
   * 取值要能容下两位数序号（{@code "10."} 在 14px 下约 20px），否则 10 项以上的列表里
   * 标记会把列撑宽，正文左缘从第 10 项起整体右移——那正是「缩进不一致」的来源。
   * 圆点与 1–2 位序号都右对齐在这一列里，因此正文左缘恒为 20 + {@link #MARKER_GAP}。
   * </p>
   */
  private static final double MARKER_COLUMN_WIDTH = 20;

  /** 标记列与正文之间的间距；与标记列宽度相加即列表正文左缘（22.5px）。 */
  private static final double MARKER_GAP = 2.5;

  /** 每嵌套一层列表追加的缩进（原型嵌套 {@code ul / ol} 再 +20px）。 */
  private static final double LIST_DEPTH_INDENT = 20;

  /**
   * 行内代码相对正文的垂直抬升量（正数，向上）。
   *
   * <p>
   * 两种字号共用基线时，等宽字体的可见墨迹明显小于正文字体（正文 14px、等宽 12.5px），
   * 按基线对齐看起来就是「沉底」，用户描述为「只有底部对齐」。
   * </p>
   *
   * <p>
   * 取值来自离屏 A/B 实测，而不是字体度量盒：度量盒算出的差值是 2.3px，但等宽字体的墨迹
   * 比度量盒小一圈，抬 2.3 会反而显得上浮；在 0.8 / 1.2 / 1.6 三档对照里 1.2 才是两者
   * 视觉中线重合的位置。改字号或换字体时需要重新比对，`InlineCodeVerticalAlignTest` 会盯住
   * 「代码墨迹不越出正文墨迹范围」这条底线。
   * </p>
   */
  private static final double INLINE_CODE_LIFT = 1.2;

  /**
   * 行内片段：普通文本 / 加粗 / 行内代码。
   *
   * <p>
   * 只描述「这段文字怎么排版」，不描述语法——反引号与双星号在解析阶段就已经去掉了。
   * </p>
   *
   * @param text 文本（已去掉标记符）
   * @param bold 是否加粗
   * @param code 是否行内代码
   */
  public record Inline(String text, boolean bold, boolean code) {

    /**
     * 普通文本。
     *
     * @param value 文本
     * @return 片段
     */
    public static Inline text(String value) {
      return new Inline(value == null ? "" : value, false, false);
    }

    /**
     * 加粗文本。
     *
     * @param value 文本
     * @return 片段
     */
    public static Inline bold(String value) {
      return new Inline(value == null ? "" : value, true, false);
    }

    /**
     * 行内代码。
     *
     * @param value 文本
     * @return 片段
     */
    public static Inline code(String value) {
      return new Inline(value == null ? "" : value, false, true);
    }
  }

  /**
   * 构造。
   */
  public FMessageBody() {
    getStyleClass().add("f-message-body");
    // 段落之间的空白 / 行尾留白也属于可选区域；控件（代码 Copy、表格滚动条）保留自己的光标。
    setCursor(Cursor.TEXT);
    setSpacing(0);
  }

  /**
   * 加一段正文（支持行内加粗与代码）。
   *
   * @param text 文本
   * @return this
   */
  public FMessageBody paragraph(String text) {
    return paragraph(parseInline(text));
  }

  /**
   * 加一段正文。
   *
   * @param inlines 行内片段
   * @return this
   */
  public FMessageBody paragraph(List<Inline> inlines) {
    TextFlow flow = new TextFlow();
    flow.getStyleClass().add("f-message-paragraph");
    // 光标在创建时定好：无选区时 refresh() 不再扫描整棵树补光标。
    flow.setCursor(Cursor.TEXT);
    appendInline(flow, inlines);
    appendBlock(flow);
    return this;
  }

  /**
   * 加小标题（h3）。
   *
   * <p>
   * 标题用单段 {@link TextFlow} 承载以便由 CSS 统一给字号与颜色，因此这里只取纯文本：
   * 标题里出现加粗/行内代码时按原文输出，不做行内样式（原型里标题也没有行内样式）。
   * </p>
   *
   * @param text 标题
   * @return this
   */
  public FMessageBody heading(String text) {
    Text label = new Text(text == null ? "" : text);
    label.getStyleClass().add("f-message-heading-text");
    label.setCursor(Cursor.TEXT);
    TextFlow heading = new TextFlow(label);
    heading.getStyleClass().add("f-message-heading");
    heading.setCursor(Cursor.TEXT);
    appendBlock(heading);
    return this;
  }

  /**
   * 加小标题（取行内片段的纯文本）。
   *
   * @param inlines 行内片段
   * @return this
   */
  public FMessageBody heading(List<Inline> inlines) {
    return heading(plainText(inlines));
  }

  /**
   * 加一条无序列表项。
   *
   * @param text 文本（同样支持行内标记）
   * @return this
   */
  public FMessageBody bullet(String text) {
    return listItem(BULLET, parseInline(text));
  }

  /**
   * 加一条无序列表项。
   *
   * @param inlines 行内片段
   * @return this
   */
  public FMessageBody bullet(List<Inline> inlines) {
    return listItem(BULLET, inlines);
  }

  /**
   * 加一条顶层列表项。
   *
   * @param mark    列表标记（圆点或序号）
   * @param inlines 行内片段
   * @return this
   */
  public FMessageBody listItem(String mark, List<Inline> inlines) {
    return listItem(mark, 0, inlines);
  }

  /**
   * 加一条列表项。
   *
   * <p>
   * 有序列表把 {@code "1."} 之类当标记传进来；标记列不参与换行，正文在右侧独立折行。
   * 标记列固定宽度并右对齐，长短内容与 1–2 位序号都从同一列正文左缘开始；
   * {@code depth} 控制嵌套缩进（0 为顶层）。
   * </p>
   *
   * @param mark    列表标记（圆点或序号）
   * @param depth   嵌套层级（0 为顶层）
   * @param inlines 行内片段
   * @return this
   */
  public FMessageBody listItem(String mark, int depth, List<Inline> inlines) {
    // 圆点单独放在一个 TextFlow 里：TextFlow 会按正文字体给它排版，基线才和正文一致。
    // 用 Label 承载 "•" 时 JavaFX 会落到符号字体的回退字形（行高 19 / 基线 15），
    // 与正文（行高 17.78 / 基线 14.22）错开，看起来没和文字在同一基线上。
    TextFlow markFlow = new TextFlow();
    Text markText = new Text(mark == null ? BULLET : mark);
    markText.getStyleClass().addAll("f-message-bullet-mark",
        com.fableui.ui.components.FTextSelection.IGNORE_CLASS);
    markFlow.getChildren().add(markText);
    // 标记列：固定最小宽度 + 右对齐，禁止被 FFlex 按 shrink 权重压缩。
    // 之前标记与正文都是 shrink=1，长段落把标记压到 0 宽，"2." 的小数点被挤到下一行，
    // 同时短行与长行的正文左缘不一致。列宽按两位数序号取，10 项以上的列表也不会把列撑宽。
    markFlow.setMinWidth(MARKER_COLUMN_WIDTH);
    markFlow.setTextAlignment(TextAlignment.RIGHT);
    FFlex.setShrink(markFlow, 0);
    // 列表圆点是排版标记（浏览器复制列表也不带它），整段不进入会话选区。
    markFlow.getStyleClass().add(com.fableui.ui.components.FTextSelection.IGNORE_CLASS);
    TextFlow flow = new TextFlow();
    // 保留 f-message-paragraph 以复用正文行内样式；列表内容不再继承段落的 10px 下边距
    // （由 .f-message-list-text 覆盖），行间距统一交给列表行自己的 padding。
    flow.getStyleClass().addAll("f-message-paragraph", "f-message-list-text");
    flow.setCursor(Cursor.TEXT);
    appendInline(flow, inlines);
    FFlex.setGrow(flow, 1);
    FFlex row = FFlex.row().gap(MARKER_GAP).align(FFlex.Align.START);
    row.add(markFlow, flow);
    row.getStyleClass().add("f-message-bullet");
    // 缩进按层级在 Java 侧设置；CSS 不再声明 -fx-padding（AUTHOR 会压过 setter）。
    // 顶层正文左缘 = 标记列 20 + 间距 2.5 = 22.5（比原型 20 宽 2.5px，换取 1–2 位序号共用同一左缘）。
    // 行间留白放在正文 TextFlow 的下内边距（.f-message-list-text），用户气泡的
    // 容器 spacing 已经负责间距，那条规则会把这里的 6px 覆盖成 0，避免双倍空隙。
    row.setPadding(new Insets(0, 0, 0, depthIndent(depth)));
    appendBlock(row);
    return this;
  }

  /**
   * 加一张 GFM 管道表格。
   *
   * @param header     表头单元格
   * @param rows       数据行
   * @param alignments 每列对齐
   * @return this
   */
  public FMessageBody table(List<List<Inline>> header, List<List<List<Inline>>> rows,
      List<TextAlignment> alignments) {
    FMessageTable table = new FMessageTable(header, rows, alignments);
    // 与段落一致：表格后保留 10px 块间距；表格自身边框不带内边距。
    VBox.setMargin(table, new Insets(0, 0, 10, 0));
    appendBlock(table);
    return this;
  }

  /**
   * 就地更新最后一张表格（流式尾块）。
   *
   * @param header     表头
   * @param rows       数据行
   * @param alignments 每列对齐
   * @return true 表示已更新；最后一块不是表格或列数变化时返回 false
   */
  public boolean updateLastTable(List<List<Inline>> header, List<List<List<Inline>>> rows,
      List<TextAlignment> alignments) {
    if (getChildren().isEmpty() || !(getChildren().getLast() instanceof FMessageTable table)) {
      return false;
    }
    return table.update(header, rows, alignments);
  }

  /**
   * 插入任意节点（代码块 / 状态行 / 表格等）。代码块后若继续追加块，自动保留原型要求的外部间距。
   *
   * @param node 节点
   * @return this
   */
  public FMessageBody addNode(Node node) {
    if (node != null) {
      appendBlock(node);
    }
    return this;
  }

  /**
   * 在正文最前面插入一个块（已发送图片的缩略图放在文字之前）。
   *
   * @param node 节点
   * @return this
   */
  public FMessageBody addNodeFirst(Node node) {
    if (node != null) {
      getChildren().add(0, node);
    }
    return this;
  }

  /**
   * 追加一个正文块，并在代码块与后续块之间建立外部间距。
   *
   * @param node 要追加的块
   */
  private void appendBlock(Node node) {
    Node previous = getChildren().isEmpty() ? null : getChildren().getLast();
    if (previous instanceof FCodeBlock) {
      // 外部间距挂在前一个代码块上：代码块位于消息末尾时不凭空增加底部留白。
      VBox.setMargin(previous, new Insets(0, 0, CODE_BLOCK_FOLLOWING_GAP, 0));
    }
    getChildren().add(node);
  }

  /**
   * 清空全部块。
   *
   * @return this
   */
  public FMessageBody clear() {
    getChildren().clear();
    return this;
  }

  /**
   * 摘掉最后一个块（流式增量渲染时只重建尾部）。
   *
   * @return this
   */
  public FMessageBody removeLastBlock() {
    if (!getChildren().isEmpty()) {
      getChildren().removeLast();
    }
    return this;
  }

  /**
   * 就地更新最后一段正文（流式尾部）。
   *
   * <p>段落节点未变、只是文字增长时只改 {@link Text} 内容，不重建 TextFlow：
   * 高频流式下这是最热的路径。节点类型不符或行内结构变化时返回 {@code false}，
   * 由调用方退回重建。</p>
   *
   * @param inlines 新的行内片段
   * @return true 表示已就地更新
   */
  public boolean updateLastParagraph(List<Inline> inlines) {
    if (getChildren().isEmpty()) {
      return false;
    }
    Node last = getChildren().getLast();
    if (!(last instanceof TextFlow flow) || !flow.getStyleClass().contains("f-message-paragraph")) {
      return false;
    }
    return updateFlow(flow, inlines);
  }

  /**
   * 就地更新最后一个列表项（流式尾部）。
   *
   * <p>
   * 保留标记节点与层级缩进，只改右侧正文；但**标记或层级变了必须让调用方退回重建**——
   * 流式分片里缩进空格可能比标记晚到，序号也可能从 {@code 9.} 跨到 {@code 10.}，
   * 只改正文会把旧标记和旧缩进留在行上。
   * </p>
   *
   * @param mark    列表标记（圆点或序号）
   * @param depth   嵌套层级（0 为顶层）
   * @param inlines 新的行内片段
   * @return true 表示已就地更新
   */
  public boolean updateLastListItem(String mark, int depth, List<Inline> inlines) {
    if (getChildren().isEmpty()) {
      return false;
    }
    Node last = getChildren().getLast();
    if (!(last instanceof FFlex row) || !row.getStyleClass().contains("f-message-bullet")
        || row.getChildren().size() != 2) {
      return false;
    }
    Node content = row.getChildren().get(1);
    if (!(content instanceof TextFlow flow)
        || !flow.getStyleClass().contains("f-message-list-text")) {
      return false;
    }
    Node marker = row.getChildren().get(0);
    if (!(marker instanceof TextFlow markFlow) || markFlow.getChildren().size() != 1
        || !(markFlow.getChildren().getFirst() instanceof Text markText)) {
      return false;
    }
    String expected = mark == null ? BULLET : mark;
    if (!expected.equals(markText.getText())) {
      return false;
    }
    if (Math.abs(row.getPadding().getLeft() - depthIndent(depth)) > 0.01) {
      return false;
    }
    return updateFlow(flow, inlines);
  }

  /**
   * 某一嵌套层级对应的左缩进。
   *
   * @param depth 嵌套层级（负数按 0 处理）
   * @return 左内边距
   */
  private static double depthIndent(int depth) {
    return Math.max(0, depth) * LIST_DEPTH_INDENT;
  }

  /**
   * 就地更新一个正文 TextFlow：单片段走改文字的快路径，结构变化时只重建片段。
   *
   * @param flow    目标正文
   * @param inlines 新的行内片段
   * @return true 表示已更新
   */
  private static boolean updateFlow(TextFlow flow, List<Inline> inlines) {
    List<Inline> next = inlines == null ? List.of() : inlines;
    if (flow.getChildren().size() == 1 && flow.getChildren().getFirst() instanceof Text text
        && next.size() == 1 && !next.getFirst().code()) {
      Inline inline = next.getFirst();
      text.setText(inline.text());
      text.getStyleClass().removeAll("f-message-strong", "f-message-text");
      text.getStyleClass().add(inline.bold() ? "f-message-strong" : "f-message-text");
      return true;
    }
    if (flow.getChildren().isEmpty() && next.isEmpty()) {
      return true;
    }
    // 行内结构变化（加粗 / 行内代码开关）：只重建这一段的片段，段落节点保留。
    flow.getChildren().clear();
    appendInline(flow, next);
    return true;
  }

  /**
   * 就地更新最后一个代码块（流式尾部）。
   *
   * @param language 语言标签
   * @param code     代码原文
   * @return true 表示已就地更新
   */
  public boolean updateLastCodeBlock(String language, String code) {
    if (getChildren().isEmpty()) {
      return false;
    }
    if (getChildren().getLast() instanceof FCodeBlock block) {
      block.code(language, code);
      return true;
    }
    return false;
  }

  /**
   * 把行内片段按顺序塞进 TextFlow。
   *
   * @param flow    目标 TextFlow
   * @param inlines 片段
   */
  private static void appendInline(TextFlow flow, List<Inline> inlines) {
    if (inlines == null) {
      return;
    }
    for (Inline inline : inlines) {
      if (inline.code()) {
        // 行内代码也是 Text：紫色文字但不再画底色胶囊，同时整段正文可以被框选复制。
        Text chip = new Text(inline.text());
        chip.getStyleClass().add("f-message-inline-code");
        chip.setCursor(Cursor.TEXT);
        // 行内代码比正文小一档，按基线对齐时它的视觉中线会低 2~3px（看起来像贴底）。
        // 抬到与正文同一视觉中线；translate 不参与行高，选区高亮按 localToScene 映射，会一起移动。
        chip.setTranslateY(-INLINE_CODE_LIFT);
        flow.getChildren().add(chip);
        continue;
      }
      Text text = new Text(inline.text());
      text.getStyleClass().add(inline.bold() ? "f-message-strong" : "f-message-text");
      text.setCursor(Cursor.TEXT);
      flow.getChildren().add(text);
    }
  }

  /**
   * 把一段带行内标记的文本拆成片段（字符串入口用）。
   *
   * @param text 源文本
   * @return 片段列表
   */
  private static List<Inline> parseInline(String text) {
    List<Inline> inlines = new ArrayList<>();
    String source = text == null ? "" : text;
    Matcher matcher = INLINE.matcher(source);
    int index = 0;
    while (matcher.find()) {
      if (matcher.start() > index) {
        inlines.add(Inline.text(source.substring(index, matcher.start())));
      }
      String token = matcher.group();
      if (token.startsWith("**")) {
        inlines.add(Inline.bold(token.substring(2, token.length() - 2)));
      } else {
        inlines.add(Inline.code(token.substring(1, token.length() - 1)));
      }
      index = matcher.end();
    }
    if (index < source.length()) {
      inlines.add(Inline.text(source.substring(index)));
    }
    return inlines;
  }

  /**
   * 行内片段的纯文本（标题用）。
   *
   * @param inlines 片段
   * @return 纯文本
   */
  private static String plainText(List<Inline> inlines) {
    if (inlines == null) {
      return "";
    }
    StringBuilder out = new StringBuilder();
    for (Inline inline : inlines) {
      out.append(inline.text());
    }
    return out.toString();
  }
}
