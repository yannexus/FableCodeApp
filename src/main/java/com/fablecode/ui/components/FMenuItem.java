package com.fablecode.ui.components;

import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;

/**
 * 浮层菜单行：图标 + 标签 + 快捷键 / 勾选，30 高，悬停 / 选中 / 禁用三态。
 *
 * <p>
 * 它是 {@link Button} 的子类，所以点击、空格 / 回车、禁用语义都直接复用 JavaFX；
 * 视觉上只保留一行内容（图标槽 + 文本 + 右侧快捷键 / 勾选）。不认具体命令，
 * 点下去要做什么由调用方 {@code setOnAction} 决定。
 * </p>
 *
 * <pre>{@code
 * FMenuItem item = FMenuItem.of("重命名", icon).shortcut("F2");
 * item.setOnAction(event -> rename());
 * }</pre>
 *
 * @see FPopover
 */
public class FMenuItem extends Button {

  /** 行高（原型 {@code .pop-item} 30）。 */
  private static final double HEIGHT = 30;

  /** 最小行宽（浮层自动宽度时给快捷键 / 勾选留贴右空间）。 */
  private static final double MIN_WIDTH = 170;

  /** 左右内边距合计（与 base.css 的 0 8 对应）。 */
  private static final double HORIZONTAL_PADDING = 16;

  /** 图标槽。 */
  private final StackPane iconSlot = new StackPane();

  /** 文本。 */
  private final Label label = new Label();

  /** 快捷键。 */
  private final Label shortcut = new Label();

  /** 勾选标记。 */
  private final Label check = new Label("\u2713");

  /** 内容容器。 */
  private final HBox content = new HBox(8);

  /** 是否可勾选。 */
  private boolean checkable;

  /** 是否已勾选。 */
  private boolean checked;

  /**
   * 构造。
   *
   * @param text 标签
   */
  public FMenuItem(String text) {
    getStyleClass().add("f-menu-item");
    setMinHeight(HEIGHT);
    setPrefHeight(HEIGHT);
    setMaxHeight(HEIGHT);
    setMinWidth(MIN_WIDTH);
    setMaxWidth(Double.MAX_VALUE);
    setAlignment(Pos.CENTER_LEFT);
    setMnemonicParsing(false);
    setFocusTraversable(true);

    iconSlot.getStyleClass().add("f-menu-item-icon");
    iconSlot.setMinSize(15, 15);
    iconSlot.setPrefSize(15, 15);
    iconSlot.setMaxSize(15, 15);
    iconSlot.setVisible(false);
    iconSlot.setManaged(false);

    label.setText(text == null ? "" : text);
    label.getStyleClass().add("f-menu-item-label");
    label.setMinWidth(0);
    label.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(label, Priority.ALWAYS);

    shortcut.getStyleClass().add("f-menu-item-shortcut");
    shortcut.setVisible(false);
    shortcut.setManaged(false);

    check.getStyleClass().add("f-menu-item-check");
    check.setVisible(false);
    check.setManaged(false);

    content.getStyleClass().add("f-menu-item-content");
    content.setAlignment(Pos.CENTER_LEFT);
    content.getChildren().addAll(iconSlot, label, shortcut, check);
    content.setMouseTransparent(true);
    // Button 不会自动把 graphic 拉到整行宽；绑定到按钮内容宽，快捷键 / 勾选才会贴右。
    content.prefWidthProperty().bind(
        Bindings.max(0, widthProperty().subtract(HORIZONTAL_PADDING)));

    setGraphic(content);
    setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
  }

  /**
   * 快捷构造。
   *
   * @param text 标签
   * @return 菜单行
   */
  public static FMenuItem of(String text) {
    return new FMenuItem(text);
  }

  /**
   * 带图标的快捷构造。
   *
   * @param text 标签
   * @param icon 图标
   * @return 菜单行
   */
  public static FMenuItem of(String text, Node icon) {
    return new FMenuItem(text).icon(icon);
  }

  /**
   * 设置图标（null 表示隐藏并让出宽度）。
   *
   * @param icon 图标节点
   * @return this
   */
  public FMenuItem icon(Node icon) {
    iconSlot.getChildren().setAll(icon == null ? new Node[0] : new Node[] {icon});
    iconSlot.setVisible(icon != null);
    iconSlot.setManaged(icon != null);
    return this;
  }

  /**
   * 设置快捷键文本（空表示隐藏）。
   *
   * @param text 快捷键
   * @return this
   */
  public FMenuItem shortcut(String text) {
    shortcut.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    shortcut.setVisible(visible);
    shortcut.setManaged(visible);
    return this;
  }

  /**
   * 设置是否可勾选（不可勾选时隐藏勾选标记）。
   *
   * @param value true 表示可勾选
   * @return this
   */
  public FMenuItem checkable(boolean value) {
    checkable = value;
    if (!value) {
      checked = false;
    }
    updateCheck();
    return this;
  }

  /**
   * 设置勾选态。
   *
   * @param value true 表示勾选
   * @return this
   */
  public FMenuItem checked(boolean value) {
    checkable = true;
    checked = value;
    updateCheck();
    return this;
  }

  /**
   * 是否已勾选。
   *
   * @return true 表示勾选
   */
  public boolean isChecked() {
    return checked;
  }

  /**
   * 标签文本（需要改文案 / 绑定时用）。
   *
   * @return 标签
   */
  public Label label() {
    return label;
  }

  /**
   * 刷新勾选标记。
   */
  private void updateCheck() {
    boolean visible = checkable && checked;
    check.setVisible(visible);
    check.setManaged(visible);
  }
}
