package com.fableui.ui.components;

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
 * panel.tools().getChildren().add(FButton.iconOnly("lucide-more"));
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
    /** 左栏：默认 256，可拖 220–360。 */
    LEFT(256, 220, 360, "left"),
    /** 右栏：默认 288，可拖 240–400。 */
    RIGHT(288, 240, 400, "right");

    /** 默认宽度。 */
    private final double width;

    /** 最小宽度（原型 §3.2）。 */
    private final double minWidth;

    /** 最大宽度（原型 §3.2）。 */
    private final double maxWidth;

    /** 样式类后缀 / 停靠侧标识。 */
    private final String suffix;

    Side(double width, double minWidth, double maxWidth, String suffix) {
      this.width = width;
      this.minWidth = minWidth;
      this.maxWidth = maxWidth;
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
     * 最小宽度。
     *
     * @return 逻辑像素
     */
    public double minWidth() {
      return minWidth;
    }

    /**
     * 最大宽度。
     *
     * @return 逻辑像素
     */
    public double maxWidth() {
      return maxWidth;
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

  /** 头部左侧自定义槽（位于标题之前）；为空时不占位。 */
  private final HBox leading = new HBox(2);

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
    // 宽度按「min / pref / max」三档给：pref 是默认值，拖动只改 pref（HB-031 之后布局策略不变）。
    // 早先三个值都钉死默认宽，是为了防 HBox 按比例抢列；接上拖拽后 min 必须放开到 220 / 240，
    // 否则 HBox 空间不足时无法按 §3.2 的降级顺序收缩。
    setMinWidth(side.minWidth());
    setPrefWidth(side.width());
    setMaxWidth(side.maxWidth());

    titleLabel.getStyleClass().add("f-side-panel-title");
    titleLabel.setMinWidth(0);

    tools.getStyleClass().add("f-side-panel-tools");
    tools.setAlignment(Pos.CENTER_RIGHT);

    leading.getStyleClass().add("f-side-panel-leading");
    leading.setAlignment(Pos.CENTER_LEFT);
    leading.setMinWidth(0);
    // 让 HGrow 真正拉伸槽位：默认 maxWidth 是内容首选宽，分支摘要会被挤在左侧。
    leading.setMaxWidth(Double.MAX_VALUE);
    // 没有内容时不参与布局，避免给标题前多留一个 2px 间距。
    leading.setVisible(false);
    leading.setManaged(false);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    leading.getChildren().addListener((javafx.collections.ListChangeListener<Node>) change -> {
      boolean empty = leading.getChildren().isEmpty();
      leading.setVisible(!empty);
      leading.setManaged(!empty);
      // 有自定义左侧内容时让它接管弹性空间：内容左对齐、工具组仍贴右，
      // 否则固定宽度的 spacer 会把左侧长分支名挤到几乎不可见。
      HBox.setHgrow(leading, empty ? Priority.NEVER : Priority.ALWAYS);
      HBox.setHgrow(spacer, empty ? Priority.ALWAYS : Priority.NEVER);
    });

    HBox head = new HBox(2, leading, titleLabel, spacer, tools);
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
   * 头部右侧工具按钮组（调用方自己加 {@code FButton.iconOnly}）。
   *
   * @return 工具组
   */
  public HBox tools() {
    return tools;
  }

  /**
   * 头部左侧自定义节点槽（位于标题之前）；为空时不占位。
   *
   * <p>右栏用它承载当前分支与同步计数，省掉一条只放分支的独立行。</p>
   *
   * @return 头部左侧槽
   */
  public HBox leading() {
    return leading;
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
   * 当前面板宽度。
   *
   * @return 逻辑像素（未布局时取 pref）
   */
  public double panelWidth() {
    return getPrefWidth() > 0 ? getPrefWidth() : side.width();
  }

  /**
   * 设面板宽度（按 §3.2 的 min / max 钳制，拖拽只改 pref）。
   *
   * @param value 目标宽度
   */
  public void setPanelWidth(double value) {
    double clamped = Math.max(side.minWidth(), Math.min(side.maxWidth(), value));
    setPrefWidth(clamped);
  }

  /**
   * 复位到默认宽度。
   */
  public void resetPanelWidth() {
    setPrefWidth(side.width());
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
