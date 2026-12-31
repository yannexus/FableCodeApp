package com.fableui.ui.components;

import com.fableui.ui.layout.FFlex;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 浮层选项行：图标 + 标题（+ 可选描述）+ 勾选 / 快捷键。
 *
 * <p>
 * 它是 {@link Button} 的子类，点击、空格 / 回车、禁用语义直接复用 JavaFX；
 * 单行时固定 30 高，调用 {@link #description(String)} 后切成两行自适应高度
 * （原型 {@code .mode-pop .pop-item} 的标题 + 描述版式）。
 * 三个输入器浮层（Agent / 模型 / 模式）与 {@link FSelect} 共用这一个组件，
 * 不另造菜单行类。
 * </p>
 *
 * <pre>{@code
 * PopoverItem item = PopoverItem.of("Allow file edits", icon)
 *     .description("Edits inside the workspace proceed; commands still ask.")
 *     .checked(true);
 * }</pre>
 *
 * @see FPopover
 */
public class PopoverItem extends Button {

  /** 单行行高（原型 {@code .pop-item} 30）。 */
  private static final double SINGLE_HEIGHT = 30;

  /**
   * 最小行宽（浮层自动宽度时给快捷键 / 勾选留贴右空间）。
   *
   * <p>必须小于最窄浮层的可用内容宽：卡片 180 − 左右边框 2 − 左右内边距 10 = 168，
   * 行最小宽度若取 170 会比内容区宽 2px，撑出卡片右侧，表现为悬停底色左右留白不对称。</p>
   */
  private static final double MIN_WIDTH = 150;

  /** 图标槽。 */
  private final StackPane iconSlot = new StackPane();

  /** 标题与描述的纵向容器。 */
  private final VBox textBox = new VBox(2);

  /** 标题。 */
  private final Label title = new Label();

  /** 紧跟标题的内联标记（如 ACP），不贴右缘。 */
  private final Label tag = new Label();

  /** 标题 + 内联标记的横向容器。 */
  private final HBox titleRow = new HBox(6);

  /** 描述（可选），由文字列分配宽度并自动换行。 */
  private final Label description = new Label();

  /** 快捷键。 */
  private final Label shortcut = new Label();

  /** 勾选标记。 */
  private final Label check = new Label("\u2713");

  /** 内容容器。 */
  private final FFlex content = FFlex.row().gap(8).align(FFlex.Align.CENTER).fillCrossAxis(false);

  /** 是否可勾选。 */
  private boolean checkable;

  /** 是否已勾选。 */
  private boolean checked;

  /**
   * 构造。
   *
   * @param text 标题
   */
  public PopoverItem(String text) {
    // 菜单行不参与焦点：浮层是独立的 popup 窗口，只要有可聚焦节点，Scene 就会把焦点给它，
    // 窗口随之被激活——Windows 会把之后发往主窗口的点击当成「激活窗口」吃掉，
    // 触发按钮再也收不到点击（表现为「再点一次关不掉」）。高亮由 FPopover 的 :active-item 维护。
    setFocusTraversable(false);
    getStyleClass().add("f-popover-item");
    setMinHeight(SINGLE_HEIGHT);
    setPrefHeight(SINGLE_HEIGHT);
    setMaxHeight(SINGLE_HEIGHT);
    setMinWidth(MIN_WIDTH);
    setMaxWidth(Double.MAX_VALUE);
    setAlignment(Pos.CENTER_LEFT);
    setMnemonicParsing(false);
    setFocusTraversable(true);

    iconSlot.getStyleClass().add("f-popover-item-icon");
    iconSlot.setMinSize(15, 15);
    iconSlot.setPrefSize(15, 15);
    iconSlot.setMaxSize(15, 15);
    iconSlot.setVisible(false);
    iconSlot.setManaged(false);

    title.setText(text == null ? "" : text);
    title.getStyleClass().add("f-popover-item-title");
    title.setMinWidth(0);
    title.setMaxWidth(Double.MAX_VALUE);

    tag.getStyleClass().add("f-popover-item-tag");
    tag.setVisible(false);
    tag.setManaged(false);
    tag.setMinWidth(Region.USE_PREF_SIZE);
    tag.setMaxWidth(Region.USE_PREF_SIZE);

    titleRow.getStyleClass().add("f-popover-item-title-row");
    titleRow.setAlignment(Pos.CENTER_LEFT);
    titleRow.setMinWidth(0);
    titleRow.setMaxWidth(Double.MAX_VALUE);
    titleRow.getChildren().addAll(title, tag);

    description.getStyleClass().add("f-popover-item-desc");
    description.setWrapText(true);
    description.setMinWidth(0);
    description.setMaxWidth(Double.MAX_VALUE);
    description.setVisible(false);
    description.setManaged(false);

    textBox.getStyleClass().add("f-popover-item-text");
    textBox.setMinWidth(0);
    textBox.setAlignment(Pos.CENTER_LEFT);
    textBox.getChildren().addAll(titleRow, description);
    FFlex.setGrow(textBox, 1);
    FFlex.setShrink(textBox, 1);
    FFlex.setShrink(iconSlot, 0);

    shortcut.getStyleClass().add("f-popover-item-shortcut");
    shortcut.setVisible(false);
    shortcut.setManaged(false);
    FFlex.setShrink(shortcut, 0);

    check.getStyleClass().add("f-popover-item-check");
    check.setVisible(false);
    check.setManaged(false);
    FFlex.setShrink(check, 0);

    content.getStyleClass().add("f-popover-item-content");
    // 勾选始终放在最右侧；快捷键在勾选之前，内联标记在标题文字后面。
    content.add(iconSlot, textBox, shortcut, check);
    content.setMouseTransparent(true);
    // Button 不会自动把 graphic 拉到整行宽；绑定到按钮内容宽，勾选 / 快捷键才会贴右。
    content.prefWidthProperty().bind(Bindings.createDoubleBinding(
        () -> Math.max(0, getWidth() - snappedLeftInset() - snappedRightInset()),
        widthProperty(), insetsProperty()));

    setGraphic(content);
    setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
  }

  /**
   * 快捷构造。
   *
   * @param text 标题
   * @return 选项行
   */
  public static PopoverItem of(String text) {
    return new PopoverItem(text);
  }

  /**
   * 带图标的快捷构造。
   *
   * @param text 标题
   * @param icon 图标
   * @return 选项行
   */
  public static PopoverItem of(String text, Node icon) {
    return new PopoverItem(text).icon(icon);
  }

  /**
   * 设置图标（null 表示隐藏并让出宽度）。
   *
   * @param icon 图标节点
   * @return this
   */
  public PopoverItem icon(Node icon) {
    iconSlot.getChildren().setAll(icon == null ? new Node[0] : new Node[] {icon});
    iconSlot.setVisible(icon != null);
    iconSlot.setManaged(icon != null);
    return this;
  }

  /**
   * 设置描述文案；非空时按文字列宽度换行并自适应高度。
   *
   * @param text 描述文案；null / 空表示回到单行
   * @return this
   */
  public PopoverItem description(String text) {
    description.setText(text == null ? "" : text);
    boolean twoLine = text != null && !text.isBlank();
    description.setVisible(twoLine);
    description.setManaged(twoLine);
    textBox.setAlignment(twoLine ? Pos.TOP_LEFT : Pos.CENTER_LEFT);
    if (twoLine) {
      getStyleClass().add("f-popover-item-two-line");
      setMinHeight(Region.USE_PREF_SIZE);
      setPrefHeight(Region.USE_COMPUTED_SIZE);
      setMaxHeight(Double.MAX_VALUE);
    } else {
      getStyleClass().remove("f-popover-item-two-line");
      setMinHeight(SINGLE_HEIGHT);
      setPrefHeight(SINGLE_HEIGHT);
      setMaxHeight(SINGLE_HEIGHT);
    }
    return this;
  }

  /**
   * 设置快捷键文本（空表示隐藏）。
   *
   * @param text 快捷键
   * @return this
   */
  public PopoverItem shortcut(String text) {
    shortcut.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    shortcut.setVisible(visible);
    shortcut.setManaged(visible);
    return this;
  }

  /**
   * 设置紧随标题的内联标记（例如协议名 ACP）；空表示隐藏并让出宽度。
   *
   * <p>标记留在文字列内紧跟标题，不参与右侧对齐；勾选标记仍固定在最右侧。</p>
   *
   * @param text 标记文案
   * @return this
   */
  public PopoverItem tag(String text) {
    tag.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    tag.setVisible(visible);
    tag.setManaged(visible);
    return this;
  }

  /**
   * 设置是否可勾选（不可勾选时隐藏勾选标记）。
   *
   * @param value true 表示可勾选
   * @return this
   */
  public PopoverItem checkable(boolean value) {
    checkable = value;
    if (!value) {
      checked = false;
    }
    updateCheck();
    return this;
  }

  /**
   * 设置勾选态。
   *
   * @param value true 表示勾选
   * @return this
   */
  public PopoverItem checked(boolean value) {
    checkable = true;
    checked = value;
    updateCheck();
    return this;
  }

  /**
   * 是否已勾选。
   *
   * @return true 表示勾选
   */
  public boolean isChecked() {
    return checked;
  }

  /**
   * 标题文本节点（需要改文案 / 绑定时用）。
   *
   * @return 标题 Label
   */
  public Label label() {
    return title;
  }

  /** 描述开启换行时，父布局须先分配宽度再测量行高。 */
  @Override
  public Orientation getContentBias() {
    return description.isManaged() ? Orientation.HORIZONTAL : super.getContentBias();
  }

  /**
   * 菜单行首选宽度：按图标 + 文字 + 勾选 + 快捷键计算。
   *
   * <p>不能沿用 Button 默认的 graphic 测量：内容列宽度绑定在按钮自身上，
   * 默认实现会把首选宽度压回最小宽（150），浮层自动宽度就只能被标题行撑开。
   * 这里按文字列真实宽度算，浮层才能「由菜单行自适应」。</p>
   */
  @Override
  protected double computePrefWidth(double height) {
    double width = snappedLeftInset() + snappedRightInset();
    int visible = 1;
    if (iconSlot.isManaged()) {
      width += iconSlot.prefWidth(-1);
      visible++;
    }
    width += textBox.prefWidth(-1);
    if (check.isManaged()) {
      width += check.prefWidth(-1);
      visible++;
    }
    if (shortcut.isManaged()) {
      width += shortcut.prefWidth(-1);
      visible++;
    }
    return width + Math.max(0, visible - 1) * 8;
  }

  /**
   * 刷新勾选标记。
   */
  private void updateCheck() {
    boolean visible = checkable && checked;
    check.setVisible(visible);
    check.setManaged(visible);
  }
}
