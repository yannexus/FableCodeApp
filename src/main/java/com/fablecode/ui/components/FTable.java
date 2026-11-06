package com.fablecode.ui.components;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 轻量数据表：列定义 + 单选行 + 空态，可选首列单选圆点。
 *
 * <p>
 * 没有用 {@link javafx.scene.control.TableView}：FableX 的表格都很小（代理列表、权限摘要），
 * 更需要「固定行高 + 单选圆点 + 简单 CSS」而不是虚拟化与可编辑列。行由 HBox 拼，
 * 列宽与表头共用同一份定义，保证对齐。数据量大的场景请用 TableView 自行封装。
 * </p>
 *
 * <pre>{@code
 * FTable<Agent> table = new FTable<>();
 * table.radioColumn();
 * table.addColumn("名称", 160, Agent::name);
 * table.addColumn("模型", 0, Agent::model, true);
 * table.setItems(agents);
 * table.selectedItemProperty().addListener((obs, old, agent) -> show(agent));
 * }</pre>
 *
 * @param <T> 行数据类型
 */
public class FTable<T> extends VBox {

  /** 选中伪类。 */
  private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

  /** 单选列宽。 */
  private static final double RADIO_WIDTH = 34;

  /** 表头高度。 */
  private static final double HEADER_HEIGHT = 32;

  /** 默认行高。 */
  private static final double DEFAULT_ROW_HEIGHT = 36;

  /**
   * 列定义。
   *
   * @param <T> 行类型
   */
  public static final class Column<T> {

    /** 表头。 */
    private final String title;

    /** 宽度；&lt;=0 表示弹性列。 */
    private final double width;

    /** 取值函数。 */
    private final Function<T, String> value;

    /** 是否等宽。 */
    private boolean mono;

    /** 对齐。 */
    private Pos align = Pos.CENTER_LEFT;

    /**
     * 构造。
     *
     * @param title 表头
     * @param width 宽度（&lt;=0 表示弹性）
     * @param value 取值函数
     */
    public Column(String title, double width, Function<T, String> value) {
      this.title = title == null ? "" : title;
      this.width = width;
      this.value = value;
    }

    /**
     * 设置等宽。
     *
     * @param value true 表示等宽
     * @return this
     */
    public Column<T> mono(boolean value) {
      mono = value;
      return this;
    }

    /**
     * 设置对齐。
     *
     * @param value 对齐
     * @return this
     */
    public Column<T> align(Pos value) {
      align = value == null ? Pos.CENTER_LEFT : value;
      return this;
    }

    /**
     * 是否弹性列。
     *
     * @return true 表示弹性
     */
    public boolean growable() {
      return width <= 0;
    }
  }

  /**
   * 已渲染行。
   */
  private static final class Row<T> {

    /** 数据。 */
    private final T item;

    /** 行节点。 */
    private final HBox node;

    /** 单选圆点（未启用时为 null）。 */
    private final FRadioDot dot;

    Row(T item, HBox node, FRadioDot dot) {
      this.item = item;
      this.node = node;
      this.dot = dot;
    }
  }

  /** 表头。 */
  private final HBox header = new HBox();

  /** 行容器。 */
  private final VBox body = new VBox();

  /** 滚动容器。 */
  private final FScrollPane scroll = FScrollPane.of(body).verticalOnly().fitToWidth(true);

  /** 列定义。 */
  private final List<Column<T>> columns = new ArrayList<>();

  /** 数据。 */
  private final List<T> items = new ArrayList<>();

  /** 已渲染行。 */
  private final List<Row<T>> rows = new ArrayList<>();

  /** 当前选中项。 */
  private final ReadOnlyObjectWrapper<T> selectedItem = new ReadOnlyObjectWrapper<>();

  /** 是否启用首列单选圆点。 */
  private boolean radioColumn;

  /** 行高。 */
  private double rowHeight = DEFAULT_ROW_HEIGHT;

  /** 空态节点。 */
  private Node emptyState;

  /**
   * 构造。
   */
  public FTable() {
    getStyleClass().add("f-table");
    header.getStyleClass().add("f-table-header");
    body.getStyleClass().add("f-table-body");
    scroll.getStyleClass().add("f-table-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);
    getChildren().addAll(header, scroll);
    refresh();
  }

  /**
   * 加一列（默认左对齐、非等宽）。
   *
   * @param title 表头
   * @param width 宽度（&lt;=0 表示弹性）
   * @param value 取值函数
   * @return 列定义（可继续设置 mono / align）
   */
  public Column<T> addColumn(String title, double width, Function<T, String> value) {
    return addColumn(new Column<>(title, width, value));
  }

  /**
   * 加一列。
   *
   * @param title 表头
   * @param width 宽度（&lt;=0 表示弹性）
   * @param value 取值函数
   * @param mono  是否等宽
   * @return 列定义
   */
  public Column<T> addColumn(String title, double width, Function<T, String> value, boolean mono) {
    return addColumn(new Column<>(title, width, value).mono(mono));
  }

  /**
   * 加一列（带完整定义）。
   *
   * @param column 列定义
   * @return 列定义
   */
  public Column<T> addColumn(Column<T> column) {
    if (column == null || column.value == null) {
      return null;
    }
    columns.add(column);
    refresh();
    return column;
  }

  /**
   * 启用首列单选圆点（只做指示，行点击决定选中）。
   *
   * @return this
   */
  public FTable<T> radioColumn() {
    radioColumn = true;
    refresh();
    return this;
  }

  /**
   * 设置数据。
   *
   * @param values 数据（null 视为空）
   * @return this
   */
  public FTable<T> setItems(Collection<? extends T> values) {
    items.clear();
    if (values != null) {
      items.addAll(values);
    }
    T selected = selectedItem.get();
    if (selected != null && !items.contains(selected)) {
      selectedItem.set(null);
    }
    refresh();
    return this;
  }

  /**
   * 当前数据（只读）。
   *
   * @return 数据
   */
  public List<T> items() {
    return Collections.unmodifiableList(items);
  }

  /**
   * 刷新（数据或列定义变化后调用）。
   */
  public void refresh() {
    rebuildHeader();
    rebuildBody();
  }

  /**
   * 当前选中项。
   *
   * @return 选中项属性
   */
  public ReadOnlyObjectProperty<T> selectedItemProperty() {
    return selectedItem.getReadOnlyProperty();
  }

  /**
   * 当前选中项。
   *
   * @return 选中项（可能为 null）
   */
  public T selectedItem() {
    return selectedItem.get();
  }

  /**
   * 选中一行。
   *
   * @param index 下标
   * @return this
   */
  public FTable<T> select(int index) {
    if (index >= 0 && index < items.size()) {
      selectedItem.set(items.get(index));
      updateSelection();
    }
    return this;
  }

  /**
   * 清空选择。
   *
   * @return this
   */
  public FTable<T> clearSelection() {
    selectedItem.set(null);
    updateSelection();
    return this;
  }

  /**
   * 当前选中行下标。
   *
   * @return 下标（未选返回 -1）
   */
  public int selectedIndex() {
    T selected = selectedItem.get();
    return selected == null ? -1 : items.indexOf(selected);
  }

  /**
   * 设置行高。
   *
   * @param value 行高
   * @return this
   */
  public FTable<T> rowHeight(double value) {
    rowHeight = value > 0 ? value : DEFAULT_ROW_HEIGHT;
    refresh();
    return this;
  }

  /**
   * 设置空态节点（null 表示用默认「暂无数据」）。
   *
   * @param node 空态节点
   * @return this
   */
  public FTable<T> setEmptyState(Node node) {
    emptyState = node;
    refresh();
    return this;
  }

  /**
   * 重建表头。
   */
  private void rebuildHeader() {
    header.getChildren().clear();
    header.setMinHeight(HEADER_HEIGHT);
    header.setPrefHeight(HEADER_HEIGHT);
    header.setMaxHeight(HEADER_HEIGHT);
    if (radioColumn) {
      header.getChildren().add(radioHeaderCell());
    }
    for (Column<T> column : columns) {
      Label cell = new Label(column.title);
      cell.getStyleClass().add("f-table-header-cell");
      cell.setAlignment(column.align);
      applyWidth(cell, column);
      header.getChildren().add(cell);
    }
  }

  /**
   * 重建所有行。
   */
  private void rebuildBody() {
    body.getChildren().clear();
    rows.clear();
    if (items.isEmpty()) {
      body.getChildren().add(emptyNode());
      return;
    }
    for (T item : items) {
      FRadioDot dot = null;
      HBox row = new HBox();
      row.getStyleClass().add("f-table-row");
      row.setAlignment(Pos.CENTER_LEFT);
      row.setMinHeight(rowHeight);
      row.setPrefHeight(rowHeight);
      row.setMaxHeight(rowHeight);

      if (radioColumn) {
        dot = new FRadioDot().clickable(false);
        StackPane radio = new StackPane(dot);
        radio.getStyleClass().add("f-table-radio-cell");
        radio.setMinWidth(RADIO_WIDTH);
        radio.setPrefWidth(RADIO_WIDTH);
        radio.setMaxWidth(RADIO_WIDTH);
        row.getChildren().add(radio);
      }

      for (Column<T> column : columns) {
        String text = column.value.apply(item);
        Label cell = new Label(text == null ? "" : text);
        cell.getStyleClass().add("f-table-cell");
        cell.setAlignment(column.align);
        if (column.mono) {
          cell.getStyleClass().add("f-table-cell-mono");
        }
        applyWidth(cell, column);
        row.getChildren().add(cell);
      }

      row.setOnMouseClicked(event -> {
        selectedItem.set(item);
        updateSelection();
      });

      rows.add(new Row<>(item, row, dot));
      body.getChildren().add(row);
    }
    updateSelection();
  }

  /**
   * 同步所有行 / 圆点的选中态。
   */
  private void updateSelection() {
    T selected = selectedItem.get();
    for (Row<T> row : rows) {
      boolean on = selected != null && Objects.equals(row.item, selected);
      row.node.pseudoClassStateChanged(SELECTED, on);
      if (row.dot != null) {
        row.dot.setSelected(on);
      }
    }
  }

  /**
   * 表头单选列占位。
   *
   * @return 占位节点
   */
  private Node radioHeaderCell() {
    StackPane cell = new StackPane();
    cell.getStyleClass().add("f-table-radio-head");
    cell.setMinWidth(RADIO_WIDTH);
    cell.setPrefWidth(RADIO_WIDTH);
    cell.setMaxWidth(RADIO_WIDTH);
    return cell;
  }

  /**
   * 空态节点。
   *
   * @return 节点
   */
  private Node emptyNode() {
    if (emptyState != null) {
      return emptyState;
    }
    Label empty = new Label(I18n.get(I18nKeys.UI_COMMON_NO_DATA));
    empty.getStyleClass().add("f-table-empty");
    return empty;
  }

  /**
   * 应用列宽 / 弹性。
   *
   * @param node   单元格
   * @param column 列定义
   */
  private static void applyWidth(Label node, Column<?> column) {
    if (column.growable()) {
      node.setMinWidth(0);
      node.setMaxWidth(Double.MAX_VALUE);
      HBox.setHgrow(node, Priority.ALWAYS);
    } else {
      node.setMinWidth(column.width);
      node.setPrefWidth(column.width);
      node.setMaxWidth(column.width);
    }
  }
}
