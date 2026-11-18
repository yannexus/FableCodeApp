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
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 竖向导航列表（设置页左栏那种）：图标 + 文字 + 选中态。
 *
 * <p>
 * 只给选择模型：{@code selectedIdProperty()} + 左侧 2px 主色指示条，**不含内容区、不含底栏**。
 * 需要分组标题用 {@link #addSection(String)}；业务语义（设置项叫什么）留在使用方。
 * </p>
 *
 * <pre>{@code
 * FNavList nav = new FNavList();
 * nav.addSection("通用");
 * nav.addItem("general", "常规", gearIcon);
 * nav.addItem("logging", "日志");
 * nav.selectedIdProperty().addListener((obs, oldId, id) -> showPage(id));
 * }</pre>
 */
public class FNavList extends VBox {

  /** 默认宽度（原型 {@code .settings-nav} 200）。 */
  private static final double DEFAULT_WIDTH = 200;

  /** 条目高度（原型 {@code .nav-item} 30）。 */
  private static final double ITEM_HEIGHT = 30;

  /** 选中伪类（CSS 写 {@code .f-nav-item:on}）。 */
  private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

  /** id → 条目。 */
  private final Map<String, Item> items = new LinkedHashMap<>();

  /** 当前选中 id。 */
  private final ReadOnlyStringWrapper selectedId =
      new ReadOnlyStringWrapper(this, "selectedId", null);

  /** 选中回调。 */
  private Consumer<String> onSelected;

  /**
   * 构造。
   */
  public FNavList() {
    getStyleClass().add("f-nav-list");
    setMinWidth(0);
    setPrefWidth(DEFAULT_WIDTH);
    setSpacing(2);
    setPadding(new Insets(16, 8, 16, 8));

    selectedId.addListener((obs, oldId, id) -> {
      updateSelection();
      if (onSelected != null) {
        onSelected.accept(id);
      }
    });
  }

  /**
   * 加分组标题。
   *
   * @param text 标题文本
   * @return 标题节点
   */
  public Label addSection(String text) {
    Label label = new Label(text == null ? "" : text);
    label.getStyleClass().add("f-nav-section");
    label.setMaxWidth(Double.MAX_VALUE);
    getChildren().add(label);
    return label;
  }

  /**
   * 加导航项（无图标）。
   *
   * @param id   项 id（唯一）
   * @param text 显示文字
   * @return 条目
   * @throws IllegalArgumentException id 重复
   */
  public Item addItem(String id, String text) {
    return addItem(id, text, null);
  }

  /**
   * 加导航项。
   *
   * @param id   项 id（唯一）
   * @param text 显示文字
   * @param icon 前置图标（null 表示没有）
   * @return 条目
   * @throws IllegalArgumentException id 重复
   */
  public Item addItem(String id, String text, Node icon) {
    Objects.requireNonNull(id, "id");
    if (items.containsKey(id)) {
      throw new IllegalArgumentException("nav item id already registered: " + id);
    }
    Item item = new Item(id, text, icon, this::select);
    items.put(id, item);
    getChildren().add(item);

    if (selectedId.get() == null) {
      select(id);
    }
    return item;
  }

  /**
   * 选中项；id 为 null 表示清空。
   *
   * @param id 项 id
   * @throws IllegalArgumentException id 不存在
   */
  public void select(String id) {
    if (id != null && !items.containsKey(id)) {
      throw new IllegalArgumentException("nav list has no such id: " + id);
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
   * 取条目。
   *
   * @param id 项 id
   * @return 条目；不存在时 null
   */
  public Item item(String id) {
    return items.get(id);
  }

  /**
   * 设置选中回调。
   *
   * @param callback 回调，可为 null
   */
  public void setOnSelected(Consumer<String> callback) {
    this.onSelected = callback;
  }

  /**
   * 按当前 id 刷新所有条目的选中伪类。
   */
  private void updateSelection() {
    String current = selectedId.get();
    for (Item item : items.values()) {
      item.pseudoClassStateChanged(ON, item.id.equals(current));
    }
  }

  /**
   * 导航条目：本质上是一个左对齐的扁平按钮。
   *
   * <p>
   * 用 {@code Button} 而不是自绘 {@code HBox}，是为了白拿键盘焦点、回车触发与禁用态；
   * 外观全部由 CSS 覆盖（无底、无边框、左对齐）。
   * </p>
   */
  public static final class Item extends Button {

    /** 条目 id。 */
    private final String id;

    /**
     * 构造（只允许外层创建）。
     *
     * @param id       项 id
     * @param text     显示文字
     * @param icon     前置图标
     * @param onSelect 点击时的选中回调
     */
    private Item(String id, String text, Node icon, Consumer<String> onSelect) {
      super(text == null ? "" : text);
      this.id = id;
      getStyleClass().add("f-nav-item");
      setMnemonicParsing(false);
      setContentDisplay(ContentDisplay.LEFT);
      setGraphicTextGap(8);
      setGraphic(icon);
      setAlignment(Pos.CENTER_LEFT);
      setPadding(new Insets(0, 10, 0, 10));
      setMinHeight(ITEM_HEIGHT);
      setPrefHeight(ITEM_HEIGHT);
      setMaxHeight(ITEM_HEIGHT);
      setMaxWidth(Double.MAX_VALUE);
      VBox.setVgrow(this, Priority.NEVER);
      setOnAction(event -> onSelect.accept(id));
    }

    /**
     * 条目 id。
     *
     * @return id
     */
    public String id() {
      return id;
    }

    /**
     * 换前置图标。
     *
     * @param icon 图标节点（null 表示去掉）
     * @return this
     */
    public Item icon(Node icon) {
      setGraphic(icon);
      return this;
    }
  }
}
