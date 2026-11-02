package com.fablecode.fx.components;

import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * 键值列表：左键定宽、右值可换行 / 等宽，末行无下边框。
 *
 * <p>
 * 只做「一行一条键值」：键宽默认 92（原型 {@code .kv .k}），值可以是文本或任意节点。
 * 审批卡、错误详情、设置摘要都用它拼，不单独做业务卡片。
 * </p>
 *
 * <pre>{@code
 * FKeyValueList kv = new FKeyValueList()
 *     .add("命令", "mvn -o test", true)
 *     .add("目录", "D:/work/fablecode");
 * }</pre>
 */
public class FKeyValueList extends javafx.scene.layout.VBox {

  /** 默认键列宽（原型 92）。 */
  private static final double DEFAULT_KEY_WIDTH = 92;

  /** 所有行（用于维护「末行无边框」样式类）。 */
  private final List<HBox> rows = new ArrayList<>();

  /** 键列宽。 */
  private double keyWidth = DEFAULT_KEY_WIDTH;

  /**
   * 构造。
   */
  public FKeyValueList() {
    getStyleClass().add("f-key-value-list");
    setSpacing(0);
  }

  /**
   * 加一条文本值。
   *
   * @param key   键
   * @param value 值
   * @return this
   */
  public FKeyValueList add(String key, String value) {
    return add(key, value, false);
  }

  /**
   * 加一条文本值，可指定等宽。
   *
   * @param key   键
   * @param value 值
   * @param mono  是否等宽
   * @return this
   */
  public FKeyValueList add(String key, String value, boolean mono) {
    Label valueLabel = new Label(value == null ? "" : value);
    valueLabel.getStyleClass().add("f-key-value-value");
    valueLabel.setWrapText(true);
    valueLabel.setMinWidth(0);
    valueLabel.setMaxWidth(Double.MAX_VALUE);
    if (mono) {
      valueLabel.getStyleClass().add("f-key-value-mono");
    }
    HBox.setHgrow(valueLabel, Priority.ALWAYS);
    return addNode(key, valueLabel);
  }

  /**
   * 加一条节点值（按钮、徽标、副本等）。
   *
   * @param key   键
   * @param value 值节点
   * @return this
   */
  public FKeyValueList addNode(String key, Node value) {
    Label keyLabel = new Label(key == null ? "" : key);
    keyLabel.getStyleClass().add("f-key-value-key");
    applyKeyWidth(keyLabel);

    HBox row = new HBox(10, keyLabel, value);
    row.getStyleClass().add("f-key-value-row");
    row.setAlignment(Pos.TOP_LEFT);
    if (value instanceof Region region) {
      HBox.setHgrow(region, Priority.ALWAYS);
    }

    rows.add(row);
    getChildren().add(row);
    updateLastRow();
    return this;
  }

  /**
   * 设置键列宽。
   *
   * @param width 宽度（<=0 表示恢复默认）
   * @return this
   */
  public FKeyValueList keyWidth(double width) {
    keyWidth = width > 0 ? width : DEFAULT_KEY_WIDTH;
    for (HBox row : rows) {
      applyKeyWidth((Label) row.getChildren().get(0));
    }
    return this;
  }

  /**
   * 清空。
   *
   * @return this
   */
  public FKeyValueList clear() {
    rows.clear();
    getChildren().clear();
    return this;
  }

  /**
   * 应用键列宽。
   *
   * @param keyLabel 键标签
   */
  private void applyKeyWidth(Label keyLabel) {
    keyLabel.setMinWidth(keyWidth);
    keyLabel.setPrefWidth(keyWidth);
    keyLabel.setMaxWidth(keyWidth);
  }

  /**
   * 只给最后一行挂「无下边框」样式类。
   */
  private void updateLastRow() {
    for (int index = 0; index < rows.size(); index++) {
      rows.get(index).getStyleClass().remove("f-key-value-row-last");
    }
    if (!rows.isEmpty()) {
      rows.get(rows.size() - 1).getStyleClass().add("f-key-value-row-last");
    }
  }
}
