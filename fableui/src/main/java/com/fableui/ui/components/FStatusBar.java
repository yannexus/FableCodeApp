package com.fableui.ui.components;

import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * 状态栏：24 高，左侧状态点 + 文本，右侧按钮组。
 *
 * <p>
 * 只回答「状态怎么摆」：{@link Status} 决定状态点颜色，文本超长自动省略；
 * 右侧按钮由调用方给（日志提示、语言、编码这类都算普通工具按钮）。
 * 状态点表达「整体是否在忙」，不表达业务进度，业务进度请用内容区组件。
 * </p>
 *
 * <pre>{@code
 * FStatusBar bar = new FStatusBar();
 * bar.setStatus(FStatusBar.Status.BUSY, "正在分析 12 个文件…");
 * bar.addRight(FButton.of("Logs").buttonHeight(24));
 * }</pre>
 */
public class FStatusBar extends HBox {

  /** 状态栏高度（原型 {@code .statusbar} 24）。 */
  private static final double BAR_HEIGHT = 24;

  /** 状态点直径（原型 6）。 */
  private static final double DOT_SIZE = 6;

  /**
   * 状态。
   */
  public enum Status {
    /** 空闲：中性灰点。 */
    IDLE("idle"),
    /** 忙碌：警示色点。 */
    BUSY("busy"),
    /** 就绪：成功色点。 */
    READY("ready"),
    /** 错误：危险色点。 */
    ERROR("error");

    /** 样式类后缀。 */
    private final String suffix;

    Status(String suffix) {
      this.suffix = suffix;
    }

    /**
     * 样式类后缀。
     *
     * @return 后缀
     */
    public String suffix() {
      return suffix;
    }
  }

  /** 状态点。 */
  private final Region dot = new Region();

  /** 左侧分组（可选前导节点 + 状态点 + 文本）。 */
  private final HBox left = new HBox(6);

  /** 可选前导节点（后台任务指示这类），排在状态点之前。 */
  private Node leading;

  /** 状态文本。 */
  private final Label text = new Label();

  /** 右侧按钮组。 */
  private final HBox right = new HBox(4);

  /** 当前状态。 */
  private final ObjectProperty<Status> status =
      new SimpleObjectProperty<>(this, "status", Status.IDLE);

  /** 状态点是否显示：只表达文字的调用方可以关掉圆点。 */
  private final BooleanProperty dotVisible =
      new SimpleBooleanProperty(this, "dotVisible", true);

  /**
   * 构造。
   */
  public FStatusBar() {
    getStyleClass().add("f-status-bar");
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(12);
    setMinHeight(BAR_HEIGHT);
    setPrefHeight(BAR_HEIGHT);
    setMaxHeight(BAR_HEIGHT);

    dot.getStyleClass().addAll("f-status-dot", "f-status-dot-idle");
    dot.setMinSize(DOT_SIZE, DOT_SIZE);
    dot.setPrefSize(DOT_SIZE, DOT_SIZE);
    dot.setMaxSize(DOT_SIZE, DOT_SIZE);
    dot.visibleProperty().bind(dotVisible);
    dot.managedProperty().bind(dotVisible);

    text.getStyleClass().add("f-status-text");
    text.setMinWidth(0);
    text.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(text, Priority.ALWAYS);

    left.getChildren().addAll(dot, text);
    left.getStyleClass().add("f-status-group");
    left.setAlignment(Pos.CENTER_LEFT);
    left.setMinWidth(0);
    left.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(left, Priority.ALWAYS);

    right.getStyleClass().add("f-status-actions");
    right.setAlignment(Pos.CENTER_RIGHT);

    getChildren().addAll(left, right);

    status.addListener((obs, oldValue, value) -> applyStatus(value));
    applyStatus(status.get());
  }

  /**
   * 一次设置状态与文本。
   *
   * @param value 状态
   * @param text  文本（null 视为空串）
   */
  public void setStatus(Status value, String text) {
    setStatus(value);
    setText(text);
  }

  /**
   * 设置状态（只换点颜色）。
   *
   * @param value 状态
   */
  public void setStatus(Status value) {
    status.set(value == null ? Status.IDLE : value);
  }

  /**
   * 当前状态。
   *
   * @return 状态
   */
  public Status status() {
    return status.get();
  }

  /**
   * 状态属性。
   *
   * @return 属性
   */
  public ObjectProperty<Status> statusProperty() {
    return status;
  }

  /**
   * 设置状态点是否可见。
   *
   * <p>状态栏只承载工作区 / 分支这类纯文字信息时关掉圆点，避免读者把颜色误读成 Agent 状态。</p>
   *
   * @param value true 表示显示状态点
   */
  public void setDotVisible(boolean value) {
    dotVisible.set(value);
  }

  /**
   * 状态点是否可见。
   *
   * @return true 表示显示状态点
   */
  public boolean isDotVisible() {
    return dotVisible.get();
  }

  /**
   * 状态点可见性属性。
   *
   * @return 属性
   */
  public BooleanProperty dotVisibleProperty() {
    return dotVisible;
  }

  /**
   * 设置状态文本。
   *
   * @param value 文本
   */
  public void setText(String value) {
    text.setText(value == null ? "" : value);
  }

  /**
   * 状态文本。
   *
   * @return 文本
   */
  public String text() {
    return text.getText();
  }

  /**
   * 文本属性。
   *
   * @return 属性
   */
  public StringProperty textProperty() {
    return text.textProperty();
  }

  /**
   * 右侧按钮组（调用方自己加节点）。
   *
   * @return 按钮组
   */
  public HBox right() {
    return right;
  }

  /**
   * 设置左侧前导节点（排在状态点与文本之前）。
   *
   * <p>用于「后台任务进行中」这类动态指示：调用方自己决定显示与动画，状态栏只负责位置。
   * 节点常驻布局槽，由调用方用透明度 / 可见性切换，避免文字左右跳动。</p>
   *
   * @param node 前导节点；{@code null} 表示移除
   * @return this
   */
  public FStatusBar setLeading(Node node) {
    if (leading != null) {
      left.getChildren().remove(leading);
    }
    leading = node;
    if (node != null) {
      left.getChildren().add(0, node);
    }
    return this;
  }

  /**
   * 左侧前导节点。
   *
   * @return 节点；没有时为 {@code null}
   */
  public Node leading() {
    return leading;
  }

  /**
   * 往右侧加节点（等价于 {@code right().getChildren().add(...)}）。
   *
   * @param nodes 节点
   * @return this
   */
  public FStatusBar addRight(Node... nodes) {
    right.getChildren().addAll(nodes);
    return this;
  }

  /**
   * 把状态枚举映射到状态点样式类。
   *
   * @param value 状态
   */
  private void applyStatus(Status value) {
    Objects.requireNonNull(value, "status");
    for (Status candidate : Status.values()) {
      dot.getStyleClass().remove("f-status-dot-" + candidate.suffix());
    }
    dot.getStyleClass().add("f-status-dot-" + value.suffix());
  }
}
