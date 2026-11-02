package com.fablecode.fx.components;

import java.util.Objects;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * 字段壳：标签在上、控件居中、提示/错误一行在下。
 *
 * <p>
 * 只解决「一个字段内部怎么排 + 标签怎么关联」，不解决「表单怎么排」：
 * 多字段请自己放进 {@code VBox} / {@code HBox} / {@code GridPane}，双列用两个字段并排。
 * 框架不提供 {@code FForm}，也不提供校验与绑定 API —— 控件值怎么来、怎么存，
 * 由调用方决定（推荐草稿模式，见 {@code USAGE.md} §6.5）。
 * </p>
 *
 * <p>
 * 用法：
 * </p>
 *
 * <pre>{@code
 * FField host = FField.of("工作目录", hostField).required(true).hint("留空使用当前项目");
 * host.error("路径不存在");   // 只显示，不判断
 * }</pre>
 *
 * <p>
 * 控件要填满整行时，调用方给控件设 {@code setMaxWidth(Double.MAX_VALUE)}；
 * 字段壳不替控件决定宽度（按钮和输入框的合理宽度不一样）。
 * </p>
 */
public final class FField extends VBox {

  /** 标签。 */
  private final Label label = new Label();

  /** 必填星号（独立节点，才能单独上色）。 */
  private final Label requiredMark = new Label("*");

  /** 被包裹的控件。 */
  private final Node control;

  /** 提示 / 错误行。 */
  private final FieldMessageLine message = new FieldMessageLine();

  /**
   * 构造。
   *
   * @param text    标签文案
   * @param control 控件（任意节点）
   * @throws NullPointerException 任一参数为 null
   */
  public FField(String text, Node control) {
    this.control = Objects.requireNonNull(control, "control");
    getStyleClass().add("f-field");
    setSpacing(5);
    setFillWidth(true);

    label.setText(Objects.requireNonNull(text, "text"));
    label.getStyleClass().add("f-field-label");
    // 读屏软件靠它把「标签」和「控件」连起来；手写时最容易漏
    label.setLabelFor(control);

    requiredMark.getStyleClass().add("f-field-required");
    requiredMark.setManaged(false);
    requiredMark.setVisible(false);

    HBox labelRow = new HBox(2, label, requiredMark);
    labelRow.setAlignment(Pos.BASELINE_LEFT);
    labelRow.getStyleClass().add("f-field-label-row");

    getChildren().addAll(labelRow, control, message);
  }

  /**
   * 快捷构造。
   *
   * @param text    标签文案
   * @param control 控件
   * @return 字段壳
   */
  public static FField of(String text, Node control) {
    return new FField(text, control);
  }

  /**
   * 设为必填（显示危险色星号）。
   *
   * @param value true 表示必填
   * @return this
   */
  public FField required(boolean value) {
    requiredMark.setManaged(value);
    requiredMark.setVisible(value);
    return this;
  }

  /**
   * 显示常态说明。
   *
   * @param text 文案；空白等于清除
   * @return this
   */
  public FField hint(String text) {
    message.show(FieldMessageLine.Level.HINT, text);
    return this;
  }

  /**
   * 显示校验通过。
   *
   * @param text 文案；空白等于清除
   * @return this
   */
  public FField success(String text) {
    message.show(FieldMessageLine.Level.SUCCESS, text);
    return this;
  }

  /**
   * 显示校验失败。
   *
   * @param text 文案；空白等于清除
   * @return this
   */
  public FField error(String text) {
    message.show(FieldMessageLine.Level.ERROR, text);
    return this;
  }

  /**
   * 清除提示 / 错误（行不占位）。
   *
   * @return this
   */
  public FField clearMessage() {
    message.clear();
    return this;
  }

  /**
   * 被包裹的控件。
   *
   * @return 控件
   */
  public Node control() {
    return control;
  }

  /**
   * 是否必填。
   *
   * @return true 表示必填
   */
  public boolean isRequired() {
    return requiredMark.isVisible();
  }

  /**
   * 当前提示文案。
   *
   * @return 文案（无消息时为空串）
   */
  public String messageText() {
    return message.getText();
  }

  /**
   * 当前提示级别（测试与样式排查用）。
   *
   * @return HINT / SUCCESS / ERROR；无消息时为 null
   */
  public String messageLevel() {
    FieldMessageLine.Level level = message.level();
    return level == null ? null : level.name();
  }

  /**
   * 取标签节点（业务要加图标或副标题时用）。
   *
   * @return 标签
   */
  public Label labelNode() {
    return label;
  }
}
