package com.fablecode.ui.components;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * 消息正文：段落 / 加粗 / 列表 / 小标题 / 行内代码五种块，外加流式光标。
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

  /** 无序列表项标记（原型 {@code ul > li} 的圆点）。 */
  private static final String BULLET = "•";

  /** 流式光标（2×14，主色，不闪烁；与原型 .caret 一致）。 */
  private final Region caret = new Region();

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
    setSpacing(0);
    caret.getStyleClass().add("f-message-caret");
    caret.setMinSize(2, 14);
    caret.setPrefSize(2, 14);
    caret.setMaxSize(2, 14);
    caret.setVisible(false);
    caret.setManaged(false);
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
    getChildren().add(flow);
    return this;
  }

  /**
   * 加小标题（h3）。
   *
   * <p>
   * 标题用 {@link Label} 承载以便由 CSS 统一给字号与颜色，因此这里只取纯文本：
   * 标题里出现加粗/行内代码时按原文输出，不做行内样式（原型里标题也没有行内样式）。
   * </p>
   *
   * @param text 标题
   * @return this
   */
  public FMessageBody heading(String text) {
    Label heading = new Label(text == null ? "" : text);
    heading.getStyleClass().add("f-message-heading");
    getChildren().add(heading);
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
    HBox.setHgrow(flow, Priority.ALWAYS);
    HBox row = new HBox(8, dot, flow);
    row.getStyleClass().add("f-message-bullet");
    getChildren().add(row);
    return this;
  }

  /**
   * 插入任意节点（代码块 / 状态行 / 表格等），节点自带间距。
   *
   * @param node 节点
   * @return this
   */
  public FMessageBody addNode(Node node) {
    if (node != null) {
      getChildren().add(node);
    }
    return this;
  }

  /**
   * 清空全部块。
   *
   * @return this
   */
  public FMessageBody clear() {
    getChildren().clear();
    caret.setVisible(false);
    caret.setManaged(false);
    return this;
  }

  /**
   * 流式输出中的光标：显示在正文末尾。
   *
   * @param value true 表示正在流式输出
   * @return this
   */
  public FMessageBody streaming(boolean value) {
    if (value) {
      if (!getChildren().contains(caret)) {
        getChildren().add(caret);
      }
      caret.setVisible(true);
      caret.setManaged(true);
    } else {
      caret.setVisible(false);
      caret.setManaged(false);
      getChildren().remove(caret);
    }
    return this;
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
        // 行内代码用 Label：原型的 code 有 background / border-radius / padding（浅底胶囊），
        // Text 只能给颜色，做不出底色；TextFlow 允许嵌非 Text 节点，正好当行内块用。
        Label chip = new Label(inline.text());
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
}
