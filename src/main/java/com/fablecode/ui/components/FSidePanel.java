package com.fablecode.ui.components;

import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 侧栏面板：40 高的头部（标题 + 右侧工具按钮组）+ 一个内容槽，可折叠。
 *
 * <p>
 * 只提供「一块侧边区域怎么排」，不认里面放文件树、会话列表还是设置导航。
 * 默认宽度照原型：左栏 256、右栏 288；宽度可被 {@code FSplitter} 接管。
 * 折叠 = {@code visible/managed} 同时置 false，不占布局空隙（迁移文档 §12.3.1 第 9 条同一口径）。
 * </p>
 *
 * <pre>{@code
 * FSidePanel panel = new FSidePanel(FSidePanel.Side.LEFT);
 * panel.setTitle("文件");
 * panel.tools().getChildren().add(FIconButton.of("lucide-more"));
 * panel.setContent(new FFileTree());
 * }</pre>
 */
public class FSidePanel extends VBox {

  /** 头部高度（原型 {@code .panel-head} 40）。 */
  private static final double HEAD_HEIGHT = 40;

  /**
   * 停靠侧。
   */
  public enum Side {
    /** 左栏：默认 256 宽，右侧分割线。 */
    LEFT(256, "left"),
    /** 右栏：默认 288 宽，左侧分割线。 */
    RIGHT(288, "right");

    /** 默认宽度。 */
    private final double width;

    /** 样式类后缀 / 停靠侧标识。 */
    private final String suffix;

    Side(double width, String suffix) {
      this.width = width;
      this.suffix = suffix;
    }

    /**
     * 默认宽度。
     *
     * @return 逻辑像素
     */
    public double width() {
      return width;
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

  /** 停靠侧。 */
  private final Side side;

  /** 标题标签。 */
  private final Label titleLabel = new Label();

  /** 头部右侧工具按钮组。 */
  private final HBox tools = new HBox(2);

  /** 内容槽（只放一个内容节点）。 */
  private final StackPane content = new StackPane();

  /** 是否折叠。 */
  private final BooleanProperty collapsed = new SimpleBooleanProperty(this, "collapsed", false);

  /**
   * 构造。
   *
   * @param side 停靠侧
   */
  public FSidePanel(Side side) {
    this.side = Objects.requireNonNull(side, "side");
    getStyleClass().addAll("f-side-panel", "f-side-panel-" + side.suffix());
    // 面板宽度是「固定的一列」，不是可被父容器抢的弹性列：
    // 三个值都钉死默认宽，HBox 的收缩分配就动不了它（否则中央区 pref 一变大，
    // 左右面板会被按比例各抢走几十像素 —— 展开右栏时左栏从 256 缩到 175，看着像在晃，HB-031）。
    // 接 FSplitter 时只改 setMaxWidth / 拖动改 prefWidth，布局策略不变。
    setMinWidth(side.width());
    setPrefWidth(side.width());
    setMaxWidth(side.width());

    titleLabel.getStyleClass().add("f-side-panel-title");
    titleLabel.setMinWidth(0);

    tools.getStyleClass().add("f-side-panel-tools");
    tools.setAlignment(Pos.CENTER_RIGHT);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    HBox head = new HBox(2, titleLabel, spacer, tools);
    head.getStyleClass().add("f-side-panel-head");
    head.setAlignment(Pos.CENTER_LEFT);
    head.setMinHeight(HEAD_HEIGHT);
    head.setPrefHeight(HEAD_HEIGHT);
    head.setMaxHeight(HEAD_HEIGHT);

    content.getStyleClass().add("f-side-panel-content");
    VBox.setVgrow(content, Priority.ALWAYS);

    getChildren().addAll(head, content);

    // 折叠只改可视与布局标记，不销毁内容 —— 展开后滚动位置 / 选中项都还在。
    collapsed.addListener((obs, oldValue, value) -> {
      setVisible(!value);
      setManaged(!value);
    });
  }

  /**
   * 停靠侧。
   *
   * @return 侧
   */
  public Side side() {
    return side;
  }

  /**
   * 设置标题。
   *
   * @param value 标题文本
   */
  public void setTitle(String value) {
    titleLabel.setText(value);
  }

  /**
   * 标题文本。
   *
   * @return 标题
   */
  public String title() {
    return titleLabel.getText();
  }

  /**
   * 标题属性（可直接绑定）。
   *
   * @return 属性
   */
  public StringProperty titleProperty() {
    return titleLabel.textProperty();
  }

  /**
   * 头部右侧工具按钮组（调用方自己加 {@code FIconButton}）。
   *
   * @return 工具组
   */
  public HBox tools() {
    return tools;
  }

  /**
   * 内容槽。
   *
   * @return 内容容器
   */
  public StackPane content() {
    return content;
  }

  /**
   * 替换内容（null 表示清空）。
   *
   * @param node 内容节点
   */
  public void setContent(Node node) {
    content.getChildren().setAll(node == null ? new Node[0] : new Node[] {node});
  }

  /**
   * 是否折叠。
   *
   * @return true 表示已折叠
   */
  public boolean isCollapsed() {
    return collapsed.get();
  }

  /**
   * 设置折叠。
   *
   * @param value true 表示折叠
   */
  public void setCollapsed(boolean value) {
    collapsed.set(value);
  }

  /**
   * 折叠属性。
   *
   * @return 属性
   */
  public BooleanProperty collapsedProperty() {
    return collapsed;
  }
}
