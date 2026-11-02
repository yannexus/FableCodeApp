package com.fablecode.fx.components;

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
 * **不是 Markdown 渲染器**：只认 {@code **加粗**} 与反引号行内代码这两种行内标记，
 * 其余内容按纯文本处理（迁移文档 §12.5 明确不做完整 Markdown）。代码块请用
 * {@link FCodeBlock}，通过 {@link #addNode(Node)} 插进来。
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

  /** 行内标记：**加粗** 或 `代码`。 */
  private static final Pattern INLINE = Pattern.compile("(\\*\\*.+?\\*\\*|`[^`]+`)");

  /** 流式光标（2×14，主色，不闪烁；与原型 .caret 一致）。 */
  private final Region caret = new Region();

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
    TextFlow flow = new TextFlow();
    flow.getStyleClass().add("f-message-paragraph");
    appendInline(flow, text == null ? "" : text);
    getChildren().add(flow);
    return this;
  }

  /**
   * 加小标题（h3）。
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
   * 加一条无序列表项。
   *
   * @param text 文本（同样支持行内标记）
   * @return this
   */
  public FMessageBody bullet(String text) {
    Label dot = new Label("•");
    dot.getStyleClass().add("f-message-bullet-mark");
    TextFlow flow = new TextFlow();
    flow.getStyleClass().add("f-message-paragraph");
    appendInline(flow, text == null ? "" : text);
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
   * 把一行文本拆成 text / 加粗 / 行内代码三类 Text。
   *
   * @param flow 目标 TextFlow
   * @param text 源文本
   */
  private static void appendInline(TextFlow flow, String text) {
    Matcher matcher = INLINE.matcher(text);
    int index = 0;
    while (matcher.find()) {
      if (matcher.start() > index) {
        flow.getChildren().add(plain(text.substring(index, matcher.start())));
      }
      String token = matcher.group();
      if (token.startsWith("**")) {
        Text bold = new Text(token.substring(2, token.length() - 2));
        bold.getStyleClass().add("f-message-strong");
        flow.getChildren().add(bold);
      } else {
        Text code = new Text(token.substring(1, token.length() - 1));
        code.getStyleClass().add("f-message-inline-code");
        flow.getChildren().add(code);
      }
      index = matcher.end();
    }
    if (index < text.length()) {
      flow.getChildren().add(plain(text.substring(index)));
    }
  }

  /**
   * 普通文本片段。
   *
   * @param value 文本
   * @return Text
   */
  private static Text plain(String value) {
    Text text = new Text(value);
    text.getStyleClass().add("f-message-text");
    return text;
  }
}
