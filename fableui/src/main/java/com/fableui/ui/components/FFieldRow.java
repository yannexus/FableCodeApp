package com.fableui.ui.components;

import java.util.Objects;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 设置行壳：标签 / 说明在左，控件靠右，提示 / 错误在控件下方。
 *
 * <p>
 * 与 {@link FField} 的分工：{@code FField} 是「标签在上」的表单字段（对话框、双列表单）；
 * 本类是「标签在左」的设置行（设置页那种一行一项）。两者都不含表单容器、校验与绑定。
 * </p>
 *
 * <p>
 * 用法：
 * </p>
 *
 * <pre>{@code
 * FFieldRow level = FFieldRow.of("日志级别", levelControl)
 *     .description("修改后立即生效");
 * }</pre>
 *
 * <p>
 * 默认标签列宽 160；设置页需要更窄/更宽时用 {@link #labelWidth(double)}。
 * 控件默认靠右；需要占满右侧时给控件设 {@code setMaxWidth(Double.MAX_VALUE)}。
 * </p>
 */
public final class FFieldRow extends GridPane {

  /** 默认标签列宽。 */
  private static final double DEFAULT_LABEL_WIDTH = 160;

  /** 标签。 */
  private final Label label = new Label();

  /** 必填星号。 */
  private final Label requiredMark = new Label("*");

  /** 说明（标签下方，可隐藏）。 */
  private final Label description = new Label();

  /** 被包裹的控件。 */
  private final Node control;

  /** 提示 / 错误行。 */
  private final FieldMessageLine message = new FieldMessageLine();

  /** 标签列约束（改宽度时改它）。 */
  private final ColumnConstraints labelColumn = new ColumnConstraints();

  /**
   * 构造。
   *
   * @param text    标签文案
   * @param control 控件（任意节点）
   * @throws NullPointerException 任一参数为 null
   */
  public FFieldRow(String text, Node control) {
    this.control = Objects.requireNonNull(control, "control");
    getStyleClass().add("f-field-row");
    setHgap(16);
    setVgap(4);

    label.setText(Objects.requireNonNull(text, "text"));
    label.getStyleClass().add("f-field-label");
    label.setLabelFor(control);

    requiredMark.getStyleClass().add("f-field-required");
    requiredMark.setManaged(false);
    requiredMark.setVisible(false);

    HBox labelRow = new HBox(2, label, requiredMark);
    labelRow.setAlignment(Pos.BASELINE_LEFT);
    labelRow.getStyleClass().add("f-field-label-row");

    description.getStyleClass().add("f-field-row-description");
    description.setWrapText(true);
    description.setMaxWidth(Double.MAX_VALUE);
    description.setManaged(false);
    description.setVisible(false);

    VBox labelBox = new VBox(2, labelRow, description);
    labelBox.setFillWidth(true);

    labelColumn.setMinWidth(120);
    labelColumn.setPrefWidth(DEFAULT_LABEL_WIDTH);
    labelColumn.setMaxWidth(DEFAULT_LABEL_WIDTH);

    ColumnConstraints controlColumn = new ColumnConstraints();
    controlColumn.setHgrow(Priority.ALWAYS);

    getColumnConstraints().addAll(labelColumn, controlColumn);

    add(labelBox, 0, 0, 1, 2);
    add(control, 1, 0);
    add(message, 1, 1);

    GridPane.setValignment(labelBox, VPos.TOP);
    GridPane.setValignment(control, VPos.TOP);
    GridPane.setValignment(message, VPos.TOP);
    GridPane.setHalignment(control, HPos.RIGHT);
    GridPane.setHalignment(message, HPos.LEFT);
    GridPane.setHgrow(control, Priority.NEVER);
  }

  /**
   * 快捷构造。
   *
   * @param text    标签文案
   * @param control 控件
   * @return 设置行壳
   */
  public static FFieldRow of(String text, Node control) {
    return new FFieldRow(text, control);
  }

  /**
   * 设为必填（显示危险色星号）。
   *
   * @param value true 表示必填
   * @return this
   */
  public FFieldRow required(boolean value) {
    requiredMark.setManaged(value);
    requiredMark.setVisible(value);
    return this;
  }

  /**
   * 设置标签下方的说明文字（空白等于隐藏）。
   *
   * @param text 文案
   * @return this
   */
  public FFieldRow description(String text) {
    boolean show = text != null && !text.isBlank();
    description.setText(show ? text : "");
    description.setManaged(show);
    description.setVisible(show);
    return this;
  }

  /**
   * 改标签列宽。
   *
   * @param width 逻辑像素（&gt;= 0）
   * @return this
   */
  public FFieldRow labelWidth(double width) {
    if (width < 0) {
      throw new IllegalArgumentException("labelWidth must not be negative: " + width);
    }
    labelColumn.setMinWidth(Math.min(120, width));
    labelColumn.setPrefWidth(width);
    labelColumn.setMaxWidth(width);
    return this;
  }

  /**
   * 显示常态说明。
   *
   * @param text 文案；空白等于清除
   * @return this
   */
  public FFieldRow hint(String text) {
    message.show(FieldMessageLine.Level.HINT, text);
    return this;
  }

  /**
   * 显示校验通过。
   *
   * @param text 文案；空白等于清除
   * @return this
   */
  public FFieldRow success(String text) {
    message.show(FieldMessageLine.Level.SUCCESS, text);
    return this;
  }

  /**
   * 显示校验失败。
   *
   * @param text 文案；空白等于清除
   * @return this
   */
  public FFieldRow error(String text) {
    message.show(FieldMessageLine.Level.ERROR, text);
    return this;
  }

  /**
   * 清除提示 / 错误。
   *
   * @return this
   */
  public FFieldRow clearMessage() {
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
   * 当前标签列宽。
   *
   * @return 逻辑像素
   */
  public double labelWidth() {
    return labelColumn.getPrefWidth();
  }

  /**
   * 取标签节点（业务要加图标时用）。
   *
   * @return 标签
   */
  public Label labelNode() {
    return label;
  }
}
