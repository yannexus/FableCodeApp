package com.fableui.ui.components;

import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.Node;

/**
 * 中央区页签的数据项（{@link FTabBar} 的输入）。
 *
 * <p>
 * 只有「怎么显示」需要的字段：id、标题、图标、状态点、是否可关闭、tooltip、标题额外样式类。
 * **不含业务字段**（没有 session / file / settings 之类），内容由调用方用 id 自己映射；
 * 页签栏只负责选择，不负责内容生命周期。
 * </p>
 *
 * <p>
 * 字段全部是 JavaFX 属性：运行时改标题 / 状态点，页签栏会跟着刷新，不需要重建页签。
 * </p>
 */
public final class FTabItem {

  /** 状态点（同一个位置只表达一件事，优先级由调用方决定）。 */
  public enum Status {

    /** 不显示状态点。 */
    NONE(""),

    /** 已修改（文件页签）。 */
    MOD("mod"),

    /** 运行中（会话页签）。 */
    RUN("run"),

    /** 等待审批（会话页签）。 */
    WAIT("wait"),

    /** 失败（会话页签）。 */
    ERROR("err");

    /** 样式类后缀。 */
    private final String styleSuffix;

    /**
     * 构造。
     *
     * @param styleSuffix 样式类后缀
     */
    Status(String styleSuffix) {
      this.styleSuffix = styleSuffix;
    }

    /**
     * 样式类后缀。
     *
     * @return 后缀（{@code ""} 表示不显示）
     */
    public String styleSuffix() {
      return styleSuffix;
    }
  }

  /** 唯一 id（同一 id 在一条页签栏里只允许一个页签）。 */
  private final String id;

  /** 标题。 */
  private final StringProperty title = new SimpleStringProperty(this, "title", "");

  /** 图标（可为 null；推荐 14px）。 */
  private final ObjectProperty<Node> icon = new SimpleObjectProperty<>(this, "icon");

  /** 状态点。 */
  private final ObjectProperty<Status> status =
      new SimpleObjectProperty<>(this, "status", Status.NONE);

  /** 是否可关闭。 */
  private final BooleanProperty closable = new SimpleBooleanProperty(this, "closable", true);

  /** tooltip（可为 null）。 */
  private final StringProperty tooltip = new SimpleStringProperty(this, "tooltip");

  /**
   * 标题额外样式类（可为空）。
   *
   * <p>
   * 框架只负责把类挂到 {@code .f-tab-label} 上，颜色由样式表决定；调用方用它表达
   * 「文件名按 Git 状态着色」这类业务语义，不把 Git 概念带进页签模型。
   * </p>
   */
  private final StringProperty labelStyleClass =
      new SimpleStringProperty(this, "labelStyleClass", "");

  /**
   * 构造。
   *
   * @param id    唯一 id
   * @param title 标题
   * @throws NullPointerException id 或 title 为 null
   * @throws IllegalArgumentException id 为空白
   */
  public FTabItem(String id, String title) {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("页签 id 不能为空白");
    }
    this.id = id;
    this.title.set(Objects.requireNonNull(title, "title"));
  }

  /**
   * 快捷构造。
   *
   * @param id    唯一 id
   * @param title 标题
   * @return 页签项
   */
  public static FTabItem of(String id, String title) {
    return new FTabItem(id, title);
  }

  /**
   * 快捷构造（带图标）。
   *
   * @param id    唯一 id
   * @param title 标题
   * @param icon  图标节点（推荐 14px）
   * @return 页签项
   */
  public static FTabItem of(String id, String title, Node icon) {
    FTabItem item = new FTabItem(id, title);
    item.icon(icon);
    return item;
  }

  /**
   * 唯一 id。
   *
   * @return id
   */
  public String id() {
    return id;
  }

  /**
   * 标题属性。
   *
   * @return 属性
   */
  public StringProperty titleProperty() {
    return title;
  }

  /**
   * 取标题。
   *
   * @return 标题
   */
  public String title() {
    return title.get();
  }

  /**
   * 设置标题。
   *
   * @param value 标题
   * @return this
   */
  public FTabItem title(String value) {
    title.set(value);
    return this;
  }

  /**
   * 图标属性。
   *
   * @return 属性
   */
  public ObjectProperty<Node> iconProperty() {
    return icon;
  }

  /**
   * 取图标。
   *
   * @return 图标（可能为 null）
   */
  public Node icon() {
    return icon.get();
  }

  /**
   * 设置图标。
   *
   * @param value 图标（推荐 14px）
   * @return this
   */
  public FTabItem icon(Node value) {
    icon.set(value);
    return this;
  }

  /**
   * 状态点属性。
   *
   * @return 属性
   */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }

  /**
   * 取状态点。
   *
   * @return 状态
   */
  public Status status() {
    return status.get();
  }

  /**
   * 设置状态点。
   *
   * @param value 状态
   * @return this
   */
  public FTabItem status(Status value) {
    status.set(value == null ? Status.NONE : value);
    return this;
  }

  /**
   * 是否可关闭属性。
   *
   * @return 属性
   */
  public BooleanProperty closableProperty() {
    return closable;
  }

  /**
   * 是否可关闭。
   *
   * @return true 表示可关闭
   */
  public boolean isClosable() {
    return closable.get();
  }

  /**
   * 设置是否可关闭。
   *
   * @param value true 表示可关闭
   * @return this
   */
  public FTabItem closable(boolean value) {
    closable.set(value);
    return this;
  }

  /**
   * tooltip 属性。
   *
   * @return 属性
   */
  public StringProperty tooltipProperty() {
    return tooltip;
  }

  /**
   * 取 tooltip。
   *
   * @return 文案（可能为 null）
   */
  public String tooltip() {
    return tooltip.get();
  }

  /**
   * 设置 tooltip（完整路径 / 标题）。
   *
   * @param value 文案
   * @return this
   */
  public FTabItem tooltip(String value) {
    tooltip.set(value);
    return this;
  }

  /**
   * 标题额外样式类属性。
   *
   * @return 属性
   */
  public StringProperty labelStyleClassProperty() {
    return labelStyleClass;
  }

  /**
   * 标题额外样式类。
   *
   * @return 样式类；空串表示无
   */
  public String labelStyleClass() {
    return labelStyleClass.get();
  }

  /**
   * 设置标题额外样式类。
   *
   * @param value 样式类（null / 空串表示无）
   * @return this
   */
  public FTabItem labelStyleClass(String value) {
    labelStyleClass.set(value == null ? "" : value);
    return this;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof FTabItem that && id.equals(that.id);
  }

  @Override
  public int hashCode() {
    return id.hashCode();
  }

  @Override
  public String toString() {
    return "FTabItem{" + id + ", " + title.get() + ", " + status.get() + '}';
  }
}
