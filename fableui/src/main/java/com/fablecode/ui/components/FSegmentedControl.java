package com.fablecode.ui.components;

import java.util.ArrayList;
import java.util.List;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;

/**
 * 分段选择器：一条边框里排若干个互斥选项，高 26，选中项用 {@code accent-soft} 底。
 *
 * <p>
 * 只做「互斥选择 + 通知」，不承载任何业务语义：选项文字与图标由调用方给，
 * 选中变化走 {@link #selectedIndexProperty()}。
 * </p>
 *
 * <pre>{@code
 * FSegmentedControl bar = new FSegmentedControl("Light", "Dark", "System");
 * bar.selectedIndexProperty().addListener((obs, old, index) -> apply(index.intValue()));
 * }</pre>
 */
public class FSegmentedControl extends HBox {

  /** 选中项伪类。 */
  private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

  /** 高度。 */
  private static final double HEIGHT = 26;

  /** 选项按钮。 */
  private final List<Button> items = new ArrayList<>();

  /** 选中下标（-1 表示未选）。 */
  private final IntegerProperty selectedIndex = new SimpleIntegerProperty(this, "selectedIndex", -1);

  /**
   * 构造空控件。
   */
  public FSegmentedControl() {
    getStyleClass().add("f-segmented");
    setAlignment(Pos.CENTER_LEFT);
    setMinHeight(HEIGHT);
    setPrefHeight(HEIGHT);
    setMaxHeight(HEIGHT);
    selectedIndex.addListener((observable, oldValue, newValue) -> refreshSelection());
  }

  /**
   * 用一组文字构造。
   *
   * @param labels 选项文字
   */
  public FSegmentedControl(String... labels) {
    this();
    for (String label : labels) {
      addItem(label, null);
    }
    if (!items.isEmpty()) {
      setSelectedIndex(0);
    }
  }

  /**
   * 追加一个选项。
   *
   * @param text 文字
   * @param icon 前置图标（可为 {@code null}）
   * @return 该选项的按钮（可继续改样式）
   */
  public Button addItem(String text, Node icon) {
    int index = items.size();
    Button button = new Button(text);
    button.getStyleClass().add("f-segmented-item");
    if (index > 0) {
      // 选项之间的 1px 分隔线只加在「非第一项」的左边，避免末端与容器边框重叠成 2px
      button.getStyleClass().add("f-segmented-item-sep");
    }
    button.setFocusTraversable(true);
    button.setMinHeight(HEIGHT);
    button.setPrefHeight(HEIGHT);
    button.setMaxHeight(HEIGHT);
    if (icon != null) {
      button.setGraphic(icon);
      button.setGraphicTextGap(5);
    }
    button.setOnAction(event -> setSelectedIndex(index));
    items.add(button);
    getChildren().add(button);
    refreshEdgeClasses();
    refreshSelection();
    return button;
  }

  /**
   * 选项数量。
   *
   * @return 数量
   */
  public int itemCount() {
    return items.size();
  }

  /**
   * 取某个选项的按钮（改文字 / 图标用）。
   *
   * @param index 下标
   * @return 按钮
   */
  public Button item(int index) {
    return items.get(index);
  }

  /**
   * 取当前选中下标。
   *
   * @return 下标；未选为 -1
   */
  public int getSelectedIndex() {
    return selectedIndex.get();
  }

  /**
   * 设置选中下标（越界会被夹到 -1 ~ size-1）。
   *
   * @param value 下标
   */
  public void setSelectedIndex(int value) {
    int clamped = Math.max(-1, Math.min(value, items.size() - 1));
    selectedIndex.set(clamped);
  }

  /**
   * 选中下标属性（可监听、可绑定）。
   *
   * @return 只读属性
   */
  public ReadOnlyIntegerProperty selectedIndexProperty() {
    return selectedIndex;
  }

  /**
   * 给首尾选项打类：容器是圆角，选项的底色必须跟着圆角，否则 hover / 按下时会露出直角。
   *
   * <p>
   * JavaFX CSS 没有 {@code :first-child}，所以只能在添加时自己标记。
   * </p>
   */
  private void refreshEdgeClasses() {
    for (int i = 0; i < items.size(); i++) {
      Button item = items.get(i);
      item.getStyleClass().removeAll("f-segmented-item-first", "f-segmented-item-last");
      if (i == 0) {
        item.getStyleClass().add("f-segmented-item-first");
      }
      if (i == items.size() - 1) {
        item.getStyleClass().add("f-segmented-item-last");
      }
    }
  }

  /**
   * 同步选中伪类。
   */
  private void refreshSelection() {
    for (int i = 0; i < items.size(); i++) {
      items.get(i).pseudoClassStateChanged(ON, i == selectedIndex.get());
    }
  }
}
