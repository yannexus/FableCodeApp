package com.fablecode.fx.components;

import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/**
 * 上下文选择条：前置图标 + 当前值（超长省略）+ 可选尾部标记 + 右侧 chevron。
 *
 * <p>
 * <b>它只是一个触发器</b>：点击 / {@code Enter} 时把事件交给调用方（通常弹 {@code FPopover}），
 * 组件自己不含列表、不认任何业务字段（分支名、项目名都只是 {@link #setText(String) 文字}）。
 * </p>
 *
 * <pre>{@code
 * FSelectTrigger branch = FSelectTrigger.of(iconNode);
 * branch.textProperty().bind(model.branchNameProperty());
 * branch.setOnAction(event -> popover.show(branch));
 * }</pre>
 */
public class FSelectTrigger extends Button {

  /** 高度。 */
  private static final double HEIGHT = 32;

  /** 前置图标槽。 */
  private final StackPane iconSlot = new StackPane();

  /** 当前值文字。 */
  private final Label valueLabel = new Label();

  /** 尾部标记槽（脏标记之类）。 */
  private final StackPane trailingSlot = new StackPane();

  /** 右侧 chevron（向下的小箭头）。 */
  private final SVGPath chevron = new SVGPath();

  /** 内容容器。 */
  private final HBox content = new HBox();

  /**
   * 无前置图标的触发器。
   */
  public FSelectTrigger() {
    getStyleClass().add("f-select-trigger");
    setMinHeight(HEIGHT);
    setPrefHeight(HEIGHT);
    setMaxHeight(HEIGHT);
    setFocusTraversable(true);

    iconSlot.getStyleClass().add("f-select-trigger-icon");
    iconSlot.setMouseTransparent(true);
    iconSlot.setVisible(false);
    iconSlot.setManaged(false);

    valueLabel.getStyleClass().add("f-select-trigger-value");
    valueLabel.setMinWidth(0);
    HBox.setHgrow(valueLabel, Priority.ALWAYS);

    trailingSlot.getStyleClass().add("f-select-trigger-trailing");
    trailingSlot.setMouseTransparent(true);

    chevron.getStyleClass().add("f-select-trigger-chevron");
    chevron.setContent("M1 1 L5 5 L9 1");
    chevron.setStrokeWidth(1.4);
    chevron.setFill(null);
    chevron.setMouseTransparent(true);

    content.getStyleClass().add("f-select-trigger-content");
    content.setAlignment(Pos.CENTER_LEFT);
    content.setSpacing(6);
    content.getChildren().addAll(iconSlot, valueLabel, trailingSlot, chevron);
    content.setMouseTransparent(true);

    setGraphic(content);
    setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
  }

  /**
   * 带前置图标构造。
   *
   * @param icon 图标（可为 {@code null}）
   * @return 触发器
   */
  public static FSelectTrigger of(Node icon) {
    FSelectTrigger trigger = new FSelectTrigger();
    trigger.icon(icon);
    return trigger;
  }

  /**
   * 设前置图标。
   *
   * @param icon 图标（{@code null} 表示去掉）
   * @return this（链式）
   */
  public FSelectTrigger icon(Node icon) {
    iconSlot.getChildren().clear();
    if (icon != null) {
      iconSlot.getChildren().add(icon);
    }
    iconSlot.setVisible(icon != null);
    iconSlot.setManaged(icon != null);
    return this;
  }

  /**
   * 设尾部标记（例如「已修改」小圆点 / 计数徽标）。
   *
   * @param node 节点（{@code null} 表示去掉）
   * @return this（链式）
   */
  public FSelectTrigger trailing(Node node) {
    trailingSlot.getChildren().clear();
    if (node != null) {
      trailingSlot.getChildren().add(node);
    }
    trailingSlot.setVisible(node != null);
    trailingSlot.setManaged(node != null);
    return this;
  }

  /**
   * 当前值文字属性（可直接绑定）。
   *
   * @return 文字属性
   */
  public StringProperty valueProperty() {
    return valueLabel.textProperty();
  }

  /**
   * 取当前值。
   *
   * @return 文字
   */
  public String getValue() {
    return valueLabel.getText();
  }

  /**
   * 设当前值。
   *
   * @param value 文字
   */
  public void setValue(String value) {
    valueLabel.setText(value);
  }

  /**
   * 取当前值文字节点（需要换样式时用）。
   *
   * @return 标签
   */
  public Label valueLabel() {
    return valueLabel;
  }
}
