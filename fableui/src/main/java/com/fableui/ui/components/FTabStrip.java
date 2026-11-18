package com.fableui.ui.components;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/**
 * 静态下划线标签条（抽屉头、面板内分组切换）。
 *
 * <p>
 * 与 {@code FTabBar} 的分工：这里**没有生命周期**，不关闭、不拖动、不溢出滚动，
 * 只画标签与选中项底部的 1px 主色线；内容切换由调用方监听 {@link #selectedIdProperty()} 自己做。
 * 中央区文档页签请用 {@code FTabBar}。
 * </p>
 *
 * <pre>{@code
 * FTabStrip strip = new FTabStrip();
 * strip.addTab("activity", "活动");
 * strip.addTab("todo", "待办");
 * strip.selectedIdProperty().addListener((obs, oldId, id) -> show(id));
 * }</pre>
 */
public class FTabStrip extends HBox {

  /** 标签条高度（原型 {@code .drawer-head} / {@code .dtab} 32）。 */
  private static final double STRIP_HEIGHT = 32;

  /** 选中伪类（CSS 写 {@code .f-tab-strip-item:on}）。 */
  private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

  /** id → 标签按钮。 */
  private final Map<String, Button> tabs = new LinkedHashMap<>();

  /** 当前选中 id。 */
  private final ReadOnlyStringWrapper selectedId =
      new ReadOnlyStringWrapper(this, "selectedId", null);

  /** 选中回调。 */
  private Consumer<String> onTabSelected;

  /**
   * 构造。
   */
  public FTabStrip() {
    getStyleClass().add("f-tab-strip");
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(1);
    setMinHeight(STRIP_HEIGHT);
    setPrefHeight(STRIP_HEIGHT);
    setMaxHeight(STRIP_HEIGHT);

    selectedId.addListener((obs, oldId, id) -> {
      updateSelection();
      if (onTabSelected != null) {
        onTabSelected.accept(id);
      }
    });

    // 键盘事件从标签按钮冒泡到这里：←/→ 循环，Home/End 到首尾。
    addEventHandler(KeyEvent.KEY_PRESSED, this::handleKey);
  }

  /**
   * 添加标签。
   *
   * @param id   标签 id（唯一）
   * @param text 标签文字
   * @return 标签按钮（调用方可继续挂上下文菜单等）
   * @throws IllegalArgumentException id 重复
   */
  public Button addTab(String id, String text) {
    return addTab(id, text, null);
  }

  /**
   * 添加带图标的标签。
   *
   * @param id   标签 id（唯一）
   * @param text 标签文字
   * @param icon 前置图标（null 表示没有）
   * @return 标签按钮
   * @throws IllegalArgumentException id 重复
   */
  public Button addTab(String id, String text, Node icon) {
    Objects.requireNonNull(id, "id");
    if (tabs.containsKey(id)) {
      throw new IllegalArgumentException("tab id already registered: " + id);
    }

    Button tab = new Button(text == null ? "" : text);
    tab.getStyleClass().add("f-tab-strip-item");
    tab.setMnemonicParsing(false);
    tab.setContentDisplay(ContentDisplay.LEFT);
    tab.setGraphicTextGap(6);
    tab.setGraphic(icon);
    tab.setPadding(new Insets(0, 10, 0, 10));
    tab.setMinHeight(STRIP_HEIGHT);
    tab.setPrefHeight(STRIP_HEIGHT);
    tab.setMaxHeight(STRIP_HEIGHT);
    tab.setMaxWidth(Region.USE_PREF_SIZE);
    tab.setOnAction(event -> select(id));

    tabs.put(id, tab);
    getChildren().add(tab);

    if (selectedId.get() == null) {
      select(id);
    }
    return tab;
  }

  /**
   * 选中标签；id 为 null 表示清空。
   *
   * @param id 标签 id
   * @throws IllegalArgumentException id 不存在
   */
  public void select(String id) {
    if (id != null && !tabs.containsKey(id)) {
      throw new IllegalArgumentException("tab strip has no such id: " + id);
    }
    selectedId.set(id);
  }

  /**
   * 当前选中 id。
   *
   * @return id 或 null
   */
  public String selectedId() {
    return selectedId.get();
  }

  /**
   * 选中属性。
   *
   * @return 只读属性
   */
  public ReadOnlyStringProperty selectedIdProperty() {
    return selectedId.getReadOnlyProperty();
  }

  /**
   * 取标签按钮。
   *
   * @param id 标签 id
   * @return 按钮；不存在时 null
   */
  public Button tab(String id) {
    return tabs.get(id);
  }

  /**
   * 设置选中回调。
   *
   * @param callback 回调，可为 null
   */
  public void setOnTabSelected(Consumer<String> callback) {
    this.onTabSelected = callback;
  }

  /**
   * 按当前 id 刷新选中伪类。
   */
  private void updateSelection() {
    String current = selectedId.get();
    for (Map.Entry<String, Button> entry : tabs.entrySet()) {
      entry.getValue().pseudoClassStateChanged(ON, entry.getKey().equals(current));
    }
  }

  /**
   * 键盘切换。
   *
   * @param event 键盘事件
   */
  private void handleKey(KeyEvent event) {
    if (tabs.isEmpty()) {
      return;
    }
    int index = indexOf(selectedId.get());
    int target = switch (event.getCode()) {
      case LEFT -> index <= 0 ? tabs.size() - 1 : index - 1;
      case RIGHT -> index < 0 || index >= tabs.size() - 1 ? 0 : index + 1;
      case HOME -> 0;
      case END -> tabs.size() - 1;
      default -> -1;
    };
    if (target >= 0) {
      select(tabs.keySet().stream().skip(target).findFirst().orElse(null));
      event.consume();
    }
  }

  /**
   * 取 id 在插入顺序中的位置。
   *
   * @param id 标签 id
   * @return 下标；不存在返回 -1
   */
  private int indexOf(String id) {
    int index = 0;
    for (String candidate : tabs.keySet()) {
      if (candidate.equals(id)) {
        return index;
      }
      index++;
    }
    return -1;
  }
}
