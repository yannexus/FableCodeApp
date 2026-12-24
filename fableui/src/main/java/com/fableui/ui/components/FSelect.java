package com.fableui.ui.components;

import com.fableui.ui.core.FxStrings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.scene.control.Label;

/**
 * 下拉选择器：{@link FSelectTrigger} + {@link FPopover} + {@link PopoverItem} 的组合。
 *
 * <p>
 * 只提供「当前值 + 选项 + 选中」三件事，不认业务类型：显示文本由
 * {@link #setTextProvider(Function)} 决定，选项可以是任意对象。选中后只改
 * {@link #selectedProperty()}，需要联动时由调用方监听；不额外发 ActionEvent。
 * </p>
 *
 * <pre>{@code
 * FSelect<String> branch = new FSelect<String>()
 *     .setItems(List.of("main", "feature/b3", "release/0.1"))
 *     .select("main");
 * branch.selectedProperty().addListener((obs, old, value) -> checkout(value));
 * }</pre>
 *
 * @param <T> 选项类型
 */
public class FSelect<T> extends FSelectTrigger {

  /** 选项。 */
  private final List<T> items = new ArrayList<>();

  /** 当前值。 */
  private final ObjectProperty<T> value = new SimpleObjectProperty<>();

  /** 浮层。 */
  private final FPopover popover = new FPopover();

  /** 文本映射。 */
  private Function<T, String> textProvider = item -> item == null ? "" : String.valueOf(item);

  /** 空选择时的占位文字。 */
  private String prompt = "";

  /** 展开前额外准备动作（如延迟加载选项），在重建选项之前执行。 */
  private Runnable beforeShow;

  /**
   * 构造。
   */
  public FSelect() {
    getStyleClass().add("f-select");
    value.addListener((obs, old, current) -> updateValueText());
    // 内容每次展开前重建（选项 / 当前值都可能变），位置与开关由 FPopover 统一负责
    popover.onBeforeShow(() -> {
      if (beforeShow != null) {
        beforeShow.run();
      }
      rebuildOptions();
    });
    addEventHandler(ActionEvent.ACTION, event -> toggle());
  }

  /**
   * 设置选项。
   *
   * @param values 选项
   * @return this
   */
  public FSelect<T> setItems(Collection<? extends T> values) {
    items.clear();
    if (values != null) {
      items.addAll(values);
    }
    if (value.get() != null && !items.contains(value.get())) {
      value.set(null);
    }
    return this;
  }

  /**
   * 展开前准备动作：在重建下拉选项之前执行，适合延迟加载大量选项。
   *
   * @param action 回调；null 表示无动作
   * @return this
   */
  public FSelect<T> onBeforeShow(Runnable action) {
    beforeShow = action;
    return this;
  }
  /**
   * 当前选项（只读）。
   *
   * @return 选项
   */
  public List<T> items() {
    return Collections.unmodifiableList(items);
  }

  /**
   * 当前值属性。
   *
   * @return 值属性
   */
  public ObjectProperty<T> selectedProperty() {
    return value;
  }

  /**
   * 当前值。
   *
   * @return 值（可能为 null）
   */
  public T selected() {
    return value.get();
  }

  /**
   * 设当前值。
   *
   * @param selected 值
   * @return this
   */
  public FSelect<T> select(T selected) {
    value.set(selected);
    return this;
  }

  /**
   * 设置显示文本映射。
   *
   * @param provider 映射（null 表示使用 String.valueOf）
   * @return this
   */
  public FSelect<T> setTextProvider(Function<T, String> provider) {
    textProvider = provider == null ? item -> item == null ? "" : String.valueOf(item) : provider;
    updateValueText();
    return this;
  }

  /**
   * 设置空选择时的占位文字。
   *
   * @param text 占位文字
   * @return this
   */
  public FSelect<T> promptText(String text) {
    prompt = text == null ? "" : text;
    updateValueText();
    return this;
  }

  /**
   * 打开 / 关闭浮层。
   */
  public void toggle() {
    popover.open(this, FPopover.Placement.BELOW);
  }

  /**
   * 浮层（测试 / 高级用法）。
   *
   * @return 浮层
   */
  public FPopover popover() {
    return popover;
  }

  /**
   * 重建选项内容（展开前由 {@link FPopover#onBeforeShow(Runnable)} 调用）。
   */
  private void rebuildOptions() {
    popover.clear();
    popover.width(Math.max(180, getWidth()));
    if (items.isEmpty()) {
      Label empty = new Label(FxStrings.get(FxStrings.Keys.NO_OPTIONS));
      empty.getStyleClass().add("f-popover-empty");
      popover.addNode(empty);
    } else {
      for (T item : items) {
        PopoverItem row = new PopoverItem(textProvider.apply(item));
        row.checked(Objects.equals(item, value.get()));
        row.setOnAction(event -> {
          value.set(item);
          popover.hide();
        });
        popover.addItem(row);
      }
    }
  }

  /**
   * 刷新触发器文字。
   */
  private void updateValueText() {
    T current = value.get();
    if (current == null) {
      setValueText(prompt);
    } else {
      String text = textProvider.apply(current);
      setValueText(text == null ? "" : text);
    }
  }

  /**
   * 绕过 {@link #setValue(String)} 的同名冲突，直接写触发器文字。
   *
   * @param text 文字
   */
  private void setValueText(String text) {
    super.setValue(text);
  }
}
