package com.fablecode.fx.components;

import java.util.function.Function;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;

/**
 * 通用列表：虚拟化滚动 + 单选 / 多选 + 空态，行内容由渲染器决定。
 *
 * <p>
 * 样式只接管「列表外壳、单元格背景、悬停、选中」，行内部建议用 {@link FListRow}。
 * 键盘上下移动、滚动条、命中测试都沿用 JavaFX {@link ListView}，不重写。
 * 滚动条样式与 {@link FScrollPane} 共用一套 CSS 规则（见 base.css）。
 * </p>
 *
 * <pre>{@code
 * FListView<Session> list = new FListView<>();
 * list.setItemRenderer(s -> FListRow.of(s.title()).subtitle(s.time()));
 * list.singleSelect();
 * list.setEmptyState(FSystemNote.info("还没有会话"));
 * }</pre>
 *
 * @param <T> 条目类型
 */
public class FListView<T> extends ListView<T> {

  /** 条目渲染器。 */
  private Function<T, Node> itemRenderer = item -> {
    Label label = new Label(String.valueOf(item));
    label.getStyleClass().add("f-list-text");
    return label;
  };

  /** 空态节点。 */
  private Node emptyState;

  /**
   * 构造。
   */
  public FListView() {
    getStyleClass().add("f-list-view");
    setCellFactory(list -> new ListCell<>() {
      @Override
      protected void updateItem(T item, boolean empty) {
        super.updateItem(item, empty);
        if (!getStyleClass().contains("f-list-cell")) {
          getStyleClass().add("f-list-cell");
        }
        if (empty || item == null) {
          setText(null);
          setGraphic(null);
        } else {
          setText(null);
          setGraphic(itemRenderer.apply(item));
        }
      }
    });
    setPlaceholder(null);
  }

  /**
   * 设置条目渲染器（每次更新单元格都会调用，必须返回新节点）。
   *
   * @param renderer 渲染器
   * @return this
   */
  public FListView<T> setItemRenderer(Function<T, Node> renderer) {
    if (renderer != null) {
      itemRenderer = renderer;
      refresh();
    }
    return this;
  }

  /**
   * 设置空态节点（null 表示不显示空态）。
   *
   * @param node 空态节点
   * @return this
   */
  public FListView<T> setEmptyState(Node node) {
    emptyState = node;
    setPlaceholder(node);
    return this;
  }

  /**
   * 用一行文字做空态。
   *
   * @param text 文本
   * @return this
   */
  public FListView<T> emptyText(String text) {
    if (text == null || text.isBlank()) {
      return setEmptyState(null);
    }
    Label label = new Label(text);
    label.getStyleClass().add("f-list-empty");
    return setEmptyState(label);
  }

  /**
   * 当前空态节点。
   *
   * @return 空态节点
   */
  public Node emptyState() {
    return emptyState;
  }

  /**
   * 单选。
   *
   * @return this
   */
  public FListView<T> singleSelect() {
    getSelectionModel().setSelectionMode(SelectionMode.SINGLE);
    return this;
  }

  /**
   * 多选。
   *
   * @return this
   */
  public FListView<T> multiSelect() {
    getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
    return this;
  }
}
