package com.fablecode.fx.components;

import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 通用列表行：可选图标 + 主 / 副标题 + 尾部文本或状态点，28 / 32 / 44 三档行高。
 *
 * <p>
 * 只做行布局，不参与列表选择。可以直接放进任何 VBox，也可以作为
 * {@link FListView} 的渲染器；选中态通过 {@link #setSelected(boolean)} 由外部同步。
 * </p>
 *
 * <pre>{@code
 * FListRow row = FListRow.of("修复构建脚本")
 *     .subtitle("3 分钟前 · main")
 *     .status(FListRow.Status.RUN);
 * }</pre>
 */
public class FListRow extends HBox {

  /**
   * 行高档位。
   */
  public enum Size {
    /** 28：紧凑列表（会话、文件）。 */
    COMPACT(28, "compact"),
    /** 32：默认。 */
    NORMAL(32, "normal"),
    /** 44：带副标题的宽行。 */
    RELAXED(44, "relaxed");

    /** 行高。 */
    private final double height;

    /** 样式类后缀。 */
    private final String suffix;

    Size(double height, String suffix) {
      this.height = height;
      this.suffix = suffix;
    }

    /**
     * 行高。
     *
     * @return 行高
     */
    public double height() {
      return height;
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

  /**
   * 尾部状态点。
   */
  public enum Status {
    /** 不显示。 */
    NONE(null),
    /** 运行中：警示色。 */
    RUN("run"),
    /** 警告：警示色。 */
    WARN("warn"),
    /** 错误：危险色。 */
    ERROR("error");

    /** 样式类后缀。 */
    private final String suffix;

    Status(String suffix) {
      this.suffix = suffix;
    }
  }

  /** 选中伪类。 */
  private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

  /** 前置槽。 */
  private final StackPane leading = new StackPane();

  /** 主标题。 */
  private final Label title = new Label();

  /** 副标题。 */
  private final Label subtitle = new Label();

  /** 尾部槽。 */
  private final StackPane trailing = new StackPane();

  /** 尾部状态点。 */
  private final Region statusDot = new Region();

  /** 主体。 */
  private final VBox body = new VBox();

  /** 行高档位。 */
  private Size size;

  /** 尾部文本。 */
  private final Label trailingText = new Label();

  /** 是否选中。 */
  private boolean selected;

  /**
   * 构造。
   *
   * @param text 主标题
   * @param size 行高档位
   */
  public FListRow(String text, Size size) {
    this.size = size == null ? Size.NORMAL : size;
    getStyleClass().addAll("f-list-row", "f-list-row-" + this.size.suffix());
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(8);
    setMinHeight(this.size.height());
    setPrefHeight(this.size.height());
    setMaxHeight(this.size.height());

    leading.getStyleClass().add("f-list-leading");
    leading.setMinSize(16, 16);
    leading.setPrefSize(16, 16);
    leading.setMaxSize(16, 16);

    title.setText(text == null ? "" : text);
    title.getStyleClass().add("f-list-row-title");

    subtitle.getStyleClass().add("f-list-row-subtitle");
    subtitle.setVisible(false);
    subtitle.setManaged(false);

    body.getStyleClass().add("f-list-row-body");
    body.setSpacing(1);
    body.getChildren().addAll(title, subtitle);
    HBox.setHgrow(body, Priority.ALWAYS);

    trailing.getStyleClass().add("f-list-tail");
    trailing.setAlignment(Pos.CENTER_RIGHT);

    statusDot.getStyleClass().add("f-list-row-dot");
    statusDot.setMinSize(6, 6);
    statusDot.setPrefSize(6, 6);
    statusDot.setMaxSize(6, 6);
    statusDot.setVisible(false);
    statusDot.setManaged(false);

    trailingText.getStyleClass().add("f-list-row-tail-text");
    trailingText.setVisible(false);
    trailingText.setManaged(false);

    trailing.getChildren().addAll(trailingText, statusDot);

    getChildren().addAll(leading, body, trailing);
    setLeading(null);
  }

  /**
   * 默认档位。
   *
   * @param text 主标题
   * @return 行
   */
  public static FListRow of(String text) {
    return new FListRow(text, Size.NORMAL);
  }

  /**
   * 指定档位。
   *
   * @param text 主标题
   * @param size 档位
   * @return 行
   */
  public static FListRow of(String text, Size size) {
    return new FListRow(text, size);
  }

  /**
   * 设置前置图标（null 表示隐藏并让出宽度）。
   *
   * @param node 图标节点
   * @return this
   */
  public FListRow setLeading(Node node) {
    leading.getChildren().setAll(node == null ? new Node[0] : new Node[] {node});
    leading.setVisible(node != null);
    leading.setManaged(node != null);
    return this;
  }

  /**
   * 换主标题。
   *
   * @param text 主标题
   * @return this
   */
  public FListRow title(String text) {
    title.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 主标题。
   *
   * @return 主标题
   */
  public String title() {
    return title.getText();
  }

  /**
   * 设置副标题（空表示隐藏）。
   *
   * @param text 副标题
   * @return this
   */
  public FListRow subtitle(String text) {
    subtitle.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    subtitle.setVisible(visible);
    subtitle.setManaged(visible);
    return this;
  }

  /**
   * 副标题。
   *
   * @return 副标题
   */
  public String subtitle() {
    return subtitle.getText();
  }

  /**
   * 设置尾部文本（空表示隐藏）。
   *
   * @param text 文本
   * @return this
   */
  public FListRow trailingText(String text) {
    trailingText.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    trailingText.setVisible(visible);
    trailingText.setManaged(visible);
    return this;
  }

  /**
   * 设置尾部状态点（NONE 表示隐藏）。
   *
   * @param value 状态
   * @return this
   */
  public FListRow status(Status value) {
    Status actual = value == null ? Status.NONE : value;
    statusDot.getStyleClass().removeAll(
        "f-list-row-dot-run", "f-list-row-dot-warn", "f-list-row-dot-error");
    if (actual.suffix != null) {
      statusDot.getStyleClass().add("f-list-row-dot-" + actual.suffix);
      statusDot.setVisible(true);
      statusDot.setManaged(true);
    } else {
      statusDot.setVisible(false);
      statusDot.setManaged(false);
    }
    return this;
  }

  /**
   * 设置尾部任意节点（会替代尾部文本与状态点）。
   *
   * @param node 节点
   * @return this
   */
  public FListRow trailing(Node node) {
    trailing.getChildren().setAll(node == null ? new Node[] {trailingText, statusDot}
        : new Node[] {node});
    return this;
  }

  /**
   * 行高档位。
   *
   * @return 档位
   */
  public Size size() {
    return size;
  }

  /**
   * 设置行高档位。
   *
   * @param value 档位
   * @return this
   */
  public FListRow size(Size value) {
    getStyleClass().remove("f-list-row-" + size.suffix());
    size = value == null ? Size.NORMAL : value;
    getStyleClass().add("f-list-row-" + size.suffix());
    setMinHeight(size.height());
    setPrefHeight(size.height());
    setMaxHeight(size.height());
    return this;
  }

  /**
   * 设置选中态。
   *
   * @param value true 表示选中
   * @return this
   */
  public FListRow setSelected(boolean value) {
    selected = value;
    pseudoClassStateChanged(SELECTED, value);
    return this;
  }

  /**
   * 是否选中。
   *
   * @return true 表示选中
   */
  public boolean isSelected() {
    return selected;
  }

  /**
   * 主标题标签（高级用法）。
   *
   * @return 标签
   */
  public Label titleLabel() {
    return title;
  }
}
