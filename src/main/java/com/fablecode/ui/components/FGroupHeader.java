package com.fablecode.ui.components;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/**
 * 分组头：展开箭头 + 标题 + 计数（+ 右侧留白）。
 *
 * <p>
 * 常用于 Git 变更分组（「已暂存 2」「未暂存 1」）、日志分组、文件树分组。
 * **只发出展开/收起信号**，子内容由调用方自己显隐，组件不持有子项。
 * </p>
 *
 * <pre>{@code
 * FGroupHeader head = FGroupHeader.of("未暂存", 3)
 *     .onToggle(() -> list.setVisible(head.isExpanded()));
 * }</pre>
 */
public class FGroupHeader extends HBox {

  /** 行高（原型 {@code .git-group-head} 28）。 */
  private static final double HEIGHT = 28;

  /** 展开伪类。 */
  private static final PseudoClass EXPANDED = PseudoClass.getPseudoClass("expanded");

  /** 箭头。 */
  private final SVGPath arrow = new SVGPath();

  /** 箭头容器。 */
  private final StackPane twist = new StackPane(arrow);

  /** 标题。 */
  private final Label title = new Label();

  /** 计数。 */
  private final Label count = new Label();

  /** 是否展开。 */
  private boolean expanded = true;

  /** 切换回调。 */
  private Runnable onToggle;

  /**
   * 构造。
   *
   * @param titleText 标题
   * @param countText 计数文本（null / 空表示不显示）
   */
  public FGroupHeader(String titleText, String countText) {
    getStyleClass().add("f-group-header");
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(6);
    setMinHeight(HEIGHT);
    setPrefHeight(HEIGHT);
    setMaxHeight(HEIGHT);

    arrow.setContent("M0 0 L4 4 L0 8");
    arrow.getStyleClass().add("f-group-header-arrow");
    arrow.setFill(javafx.scene.paint.Color.TRANSPARENT);
    arrow.setStrokeWidth(1.2);
    arrow.setMouseTransparent(true);
    twist.getStyleClass().add("f-group-header-twist");
    twist.setMinSize(14, 14);
    twist.setPrefSize(14, 14);
    twist.setMaxSize(14, 14);

    title.setText(titleText == null ? "" : titleText);
    title.getStyleClass().add("f-group-header-title");

    count.setText(countText == null ? "" : countText);
    count.getStyleClass().add("f-group-header-count");
    count.setVisible(countText != null && !countText.isBlank());
    count.setManaged(count.isVisible());

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    getChildren().addAll(twist, title, count, spacer);
    setExpanded(true);
    setOnMouseClicked(event -> toggle());
  }

  /**
   * 快捷构造。
   *
   * @param title 标题
   * @param count 计数
   * @return 分组头
   */
  public static FGroupHeader of(String title, int count) {
    return new FGroupHeader(title, count < 0 ? null : String.valueOf(count));
  }

  /**
   * 换标题。
   *
   * @param text 标题
   * @return this
   */
  public FGroupHeader title(String text) {
    title.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 换计数（-1 表示隐藏）。
   *
   * @param value 计数
   * @return this
   */
  public FGroupHeader count(int value) {
    count.setText(value < 0 ? "" : String.valueOf(value));
    boolean visible = value >= 0;
    count.setVisible(visible);
    count.setManaged(visible);
    return this;
  }

  /**
   * 是否展开。
   *
   * @return true 表示展开
   */
  public boolean isExpanded() {
    return expanded;
  }

  /**
   * 设置展开态（只改视觉，不发回调）。
   *
   * @param value true 表示展开
   * @return this
   */
  public FGroupHeader setExpanded(boolean value) {
    expanded = value;
    pseudoClassStateChanged(EXPANDED, value);
    arrow.setRotate(value ? 90 : 0);
    return this;
  }

  /**
   * 设置切换回调。
   *
   * @param action 回调
   * @return this
   */
  public FGroupHeader onToggle(Runnable action) {
    onToggle = action;
    return this;
  }

  /**
   * 点击切换并回调。
   */
  public void toggle() {
    setExpanded(!expanded);
    if (onToggle != null) {
      onToggle.run();
    }
  }
}
