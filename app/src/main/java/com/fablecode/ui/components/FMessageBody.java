package com.fablecode.ui.components;

import com.fableui.ui.layout.FFlex;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.HitInfo;
import javafx.scene.text.Text;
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

  /** 鼠标框选高亮色（半透明，叠在正文之上仍能读清文字）。 */
  private static final Color SELECTION_FILL = Color.rgb(96, 132, 255, 0.32);

  /** 选择起点；null 表示当前没有选择。 */
  private SelectionPoint anchor;

  /** 选择终点。 */
  private SelectionPoint focus;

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

  /** 选择位置：可选择的 TextFlow 序号 + 段内字符偏移。 */
  private record SelectionPoint(int flow, int offset) {
  }

  /**
   * 构造。
   */
  public FMessageBody() {
    getStyleClass().add("f-message-body");
    setSpacing(0);
    // 正文是只读文本，但要能接收键盘 Copy 与鼠标框选。
    setFocusTraversable(true);
    setOnMousePressed(this::onMousePressed);
    setOnMouseDragged(this::onMouseDragged);
    setOnKeyPressed(this::onKeyPressed);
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
    TextFlow heading = new TextFlow(label);
    heading.getStyleClass().add("f-message-heading");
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
   * 加一条列表项。
   *
   * <p>
   * 有序列表把 {@code "1."} 之类当标记传进来；标记列不参与换行，正文在右侧独立折行。
   * </p>
   *
   * @param mark    列表标记（圆点或序号）
   * @param inlines 行内片段
   * @return this
   */
  public FMessageBody listItem(String mark, List<Inline> inlines) {
    Label dot = new Label(mark == null ? BULLET : mark);
    dot.getStyleClass().add("f-message-bullet-mark");
    TextFlow flow = new TextFlow();
    flow.getStyleClass().add("f-message-paragraph");
    appendInline(flow, inlines);
    FFlex.setGrow(flow, 1);
    FFlex row = FFlex.row().gap(8).align(FFlex.Align.START);
    row.add(dot, flow);
    row.getStyleClass().add("f-message-bullet");
    appendBlock(row);
    return this;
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
    clearSelection();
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
      clearSelection();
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
    clearSelection();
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
        flow.getChildren().add(chip);
        continue;
      }
      Text text = new Text(inline.text());
      text.getStyleClass().add(inline.bold() ? "f-message-strong" : "f-message-text");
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

  /** 按下左键：在命中的正文字符上落锚点。 */
  private void onMousePressed(MouseEvent event) {
    if (event.getButton() != MouseButton.PRIMARY) {
      return;
    }
    SelectionPoint point = hit(event);
    if (point == null) {
      return;
    }
    clearSelection();
    anchor = point;
    focus = point;
    requestFocus();
    renderSelection();
  }

  /** 拖动：更新终点，跨段落时也高亮中间整段。 */
  private void onMouseDragged(MouseEvent event) {
    if (anchor == null) {
      return;
    }
    SelectionPoint point = hit(event);
    if (point == null) {
      return;
    }
    focus = point;
    renderSelection();
  }

  /** Ctrl/Cmd+C：把选中的正文写进剪贴板。 */
  private void onKeyPressed(KeyEvent event) {
    if (event.getCode() != KeyCode.C || !(event.isControlDown() || event.isMetaDown())) {
      return;
    }
    if (anchor == null) {
      return;
    }
    copySelection();
    event.consume();
  }

  /**
   * 把鼠标位置映射到「第几段 + 段内字符偏移」；不在可选正文上返回 null。
   */
  private SelectionPoint hit(MouseEvent event) {
    List<TextFlow> flows = selectableFlows();
    for (int index = 0; index < flows.size(); index++) {
      TextFlow flow = flows.get(index);
      Point2D local = flow.sceneToLocal(event.getSceneX(), event.getSceneY());
      if (local.getX() < 0 || local.getY() < 0
          || local.getX() > flow.getWidth() || local.getY() > flow.getHeight()) {
        continue;
      }
      int offset = 0;
      for (Node child : flow.getChildren()) {
        if (!(child instanceof Text text)) {
          continue;
        }
        Point2D point = text.sceneToLocal(event.getSceneX(), event.getSceneY());
        var bounds = text.getLayoutBounds();
        if (point.getX() >= -1 && point.getX() <= bounds.getWidth() + 1
            && point.getY() >= -1 && point.getY() <= bounds.getHeight() + 1) {
          HitInfo info = text.hitTest(point);
          return new SelectionPoint(index, offset + info.getInsertionIndex());
        }
        offset += text.getText().length();
      }
      // 点在段落内但没落在任何 Text 上（例如行尾空白）：吸附到段尾。
      return new SelectionPoint(index, textLength(flow));
    }
    return null;
  }

  /** 当前消息里的全部可选正文段，按文档顺序。 */
  private List<TextFlow> selectableFlows() {
    List<TextFlow> flows = new ArrayList<>();
    collectFlows(this, flows);
    return flows;
  }

  /** 递归收集段落 / 标题的 TextFlow；列表项嵌在行容器里，所以不能只看直接子节点。 */
  private static void collectFlows(Node node, List<TextFlow> out) {
    if (node instanceof TextFlow flow
        && (flow.getStyleClass().contains("f-message-paragraph")
            || flow.getStyleClass().contains("f-message-heading"))) {
      out.add(flow);
      return;
    }
    if (node instanceof Parent parent) {
      for (Node child : parent.getChildrenUnmodifiable()) {
        collectFlows(child, out);
      }
    }
  }

  /** 按锚点与终点给每段正文写选中范围。 */
  private void renderSelection() {
    List<TextFlow> flows = selectableFlows();
    if (anchor == null || focus == null) {
      clearSelection();
      return;
    }
    int fromFlow = Math.min(anchor.flow(), focus.flow());
    int toFlow = Math.max(anchor.flow(), focus.flow());
    for (int index = 0; index < flows.size(); index++) {
      TextFlow flow = flows.get(index);
      if (index < fromFlow || index > toFlow) {
        applySelection(flow, -1, -1);
        continue;
      }
      int length = textLength(flow);
      if (anchor.flow() == focus.flow()) {
        applySelection(flow, Math.min(anchor.offset(), focus.offset()),
            Math.max(anchor.offset(), focus.offset()));
      } else if (index == anchor.flow()) {
        applySelection(flow, anchor.offset(), length);
      } else if (index == focus.flow()) {
        applySelection(flow, 0, focus.offset());
      } else {
        applySelection(flow, 0, length);
      }
    }
  }

  /** 把一段的字符区间映射到它的 Text 子节点上；区间无效则清空高亮。 */
  private static void applySelection(TextFlow flow, int start, int end) {
    int offset = 0;
    for (Node child : flow.getChildren()) {
      if (!(child instanceof Text text)) {
        continue;
      }
      int length = text.getText().length();
      int from = Math.max(start - offset, 0);
      int to = Math.min(end - offset, length);
      if (end > start && to > from) {
        text.setSelectionStart(from);
        text.setSelectionEnd(to);
        text.setSelectionFill(SELECTION_FILL);
      } else {
        text.setSelectionStart(-1);
        text.setSelectionEnd(-1);
        text.setSelectionFill(null);
      }
      offset += length;
    }
  }

  /** 复制选区：段内取精确区间，跨段时中间整段照抄，段与段之间补一个换行。 */
  private void copySelection() {
    List<TextFlow> flows = selectableFlows();
    int fromFlow = Math.min(anchor.flow(), focus.flow());
    int toFlow = Math.max(anchor.flow(), focus.flow());
    StringBuilder out = new StringBuilder();
    for (int index = fromFlow; index <= toFlow; index++) {
      TextFlow flow = flows.get(index);
      String text = flowText(flow);
      int start;
      int end;
      if (anchor.flow() == focus.flow()) {
        start = Math.min(anchor.offset(), focus.offset());
        end = Math.max(anchor.offset(), focus.offset());
      } else if (index == anchor.flow()) {
        start = anchor.offset();
        end = text.length();
      } else if (index == focus.flow()) {
        start = 0;
        end = focus.offset();
      } else {
        start = 0;
        end = text.length();
      }
      String part = text.substring(Math.max(0, Math.min(start, text.length())),
          Math.max(0, Math.min(end, text.length())));
      if (part.isEmpty()) {
        continue;
      }
      if (out.length() > 0) {
        out.append('\n');
      }
      out.append(part);
    }
    if (out.length() > 0) {
      FileActions.copy(out.toString());
    }
  }

  /** 清掉本消息的高亮与选择状态。 */
  private void clearSelection() {
    anchor = null;
    focus = null;
    for (TextFlow flow : selectableFlows()) {
      applySelection(flow, -1, -1);
    }
  }

  /** 一段正文的纯文本（所有 Text 子节点顺序拼接）。 */
  private static String flowText(TextFlow flow) {
    StringBuilder out = new StringBuilder();
    for (Node child : flow.getChildren()) {
      if (child instanceof Text text) {
        out.append(text.getText());
      }
    }
    return out.toString();
  }

  /** 一段正文的字符数。 */
  private static int textLength(TextFlow flow) {
    return flowText(flow).length();
  }
}
