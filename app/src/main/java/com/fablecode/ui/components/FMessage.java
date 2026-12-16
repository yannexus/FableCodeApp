package com.fablecode.ui.components;

import com.fableui.ui.components.FTextSelection;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.Cursor;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 一条消息：头部（名称 + 时间）+ 正文，区分用户 / 助手两种样式。
 *
 * <p>
 * 只负责排版与身份样式，不认会话协议：名称、时间、正文都由调用方给。
 * 用户消息的正文会带一档 `raised` 底和圆角（原型 {@code .msg.user}），助手消息直接铺在画布上。
 * </p>
 *
 * <pre>{@code
 * FMessage msg = FMessage.assistant("Claude", "10:24")
 *     .paragraph("已修改 **3 个文件**。")
 *     .heading("下一步");
 * }</pre>
 */
public class FMessage extends VBox {

  /**
   * 消息身份。
   */
  public enum Role {
    /** 助手：无底色，直接铺在画布上。 */
    ASSISTANT("assistant"),
    /** 用户：正文带 surface 底 + 圆角。 */
    USER("user");

    /** 样式类后缀。 */
    private final String suffix;

    Role(String suffix) {
      this.suffix = suffix;
    }

    /**
     * 样式类后缀。
     *
     * @return 后缀
     */
    public String suffix() {
      return suffix;
    }
  }

  /** 身份。 */
  private final Role role;

  /** 名称。 */
  private final Label who = new Label();

  /** 时间。 */
  private final Label time = new Label();

  /** 身份行：名称 + 时间。 */
  private final HBox head = new HBox(8);

  /** 身份行叠层：放身份行与右上角动作节点，动作不参与身份行高度计算。 */
  private final StackPane headLayer = new StackPane();

  /** 当前右上角动作节点（重复设置时替换旧节点）。 */
  private Node actionNode;

  /** 正文。 */
  private final FMessageBody body = new FMessageBody();

  /**
   * 构造。
   *
   * @param role 身份
   * @param name 名称
   * @param time 时间（null 表示不显示）
   */
  public FMessage(Role role, String name, String time) {
    this.role = role == null ? Role.ASSISTANT : role;
    getStyleClass().addAll("f-message", "f-message-" + this.role.suffix());
    setSpacing(8);

    who.setText(name == null ? "" : name);
    who.getStyleClass().add("f-message-who");
    this.time.setText(time == null ? "" : time);
    this.time.getStyleClass().add("f-message-time");
    this.time.setVisible(time != null && !time.isBlank());
    this.time.setManaged(this.time.isVisible());

    head.getChildren().addAll(who, this.time);
    head.getStyleClass().add("f-message-head");
    // 作者名与时间是身份装饰，不参与会话选区。
    head.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    // 身份行不参与选区，别继承会话列的文字光标。
    head.setCursor(Cursor.DEFAULT);
    head.setAlignment(Pos.BASELINE_LEFT);

    headLayer.getStyleClass().add("f-message-head-layer");
    headLayer.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    headLayer.setAlignment(Pos.CENTER_LEFT);
    headLayer.setMaxWidth(Double.MAX_VALUE);
    headLayer.getChildren().add(head);

    getChildren().addAll(headLayer, body);
  }

  /**
   * 助手消息。
   *
   * @param name 名称
   * @param time 时间
   * @return 消息
   */
  public static FMessage assistant(String name, String time) {
    return new FMessage(Role.ASSISTANT, name, time);
  }

  /**
   * 用户消息。
   *
   * @param name 名称
   * @param time 时间
   * @return 消息
   */
  public static FMessage user(String name, String time) {
    return new FMessage(Role.USER, name, time);
  }

  /**
   * 身份。
   *
   * @return 身份
   */
  public Role role() {
    return role;
  }

  /**
   * 正文。
   *
   * @return 正文
   */
  public FMessageBody body() {
    return body;
  }

  /**
   * 设置名称。
   *
   * @param text 名称
   * @return this
   */
  public FMessage name(String text) {
    who.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 设置时间（空表示隐藏）。
   *
   * @param text 时间
   * @return this
   */
  public FMessage time(String text) {
    time.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    time.setVisible(visible);
    time.setManaged(visible);
    return this;
  }

  /**
   * 在身份行右端挂一个动作节点（如消息菜单按钮）；重复调用会替换上一个动作。
   *
   * @param node 动作节点；null 表示移除
   * @return this
   */
  public FMessage action(Node node) {
    if (actionNode != null) {
      headLayer.getChildren().remove(actionNode);
    }
    actionNode = node;
    if (node == null) {
      return this;
    }
    StackPane.setAlignment(node, Pos.TOP_RIGHT);
    if (!headLayer.getChildren().contains(node)) {
      headLayer.getChildren().add(node);
    }
    return this;
  }

  /**
   * 加一段正文。
   *
   * @param text 文本
   * @return this
   */
  public FMessage paragraph(String text) {
    body.paragraph(text);
    return this;
  }

  /**
   * 加小标题。
   *
   * @param text 标题
   * @return this
   */
  public FMessage heading(String text) {
    body.heading(text);
    return this;
  }

  /**
   * 加列表项。
   *
   * @param text 文本
   * @return this
   */
  public FMessage bullet(String text) {
    body.bullet(text);
    return this;
  }

  /**
   * 插任意正文节点。
   *
   * @param node 节点
   * @return this
   */
  public FMessage add(Node node) {
    body.addNode(node);
    return this;
  }
}
