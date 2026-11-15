package com.fablecode.ui.components;

import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;

/**
 * 浮层选项行：图标 + 标题（+ 可选描述）+ 快捷键 / 勾选。
 *
 * <p>
 * 它是 {@link Button} 的子类，点击、空格 / 回车、禁用语义直接复用 JavaFX；
 * 单行时固定 30 高，调用 {@link #description(String)} 后切成两行自适应高度
 * （原型 {@code .perm-pop .pop-item} 的标题 + 行为说明版式）。
 * 三个输入器浮层（Agent / 模型 / 权限档位）与 {@link FSelect} 共用这一个组件，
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

  /** 左右内边距合计（与 base.css 的 0 8 对应）。 */
  private static final double HORIZONTAL_PADDING = 16;

  /** 描述换行宽度要扣掉的侧边占位（图标 + 勾选 + 间距）。 */
  private static final double DESCRIPTION_SIDE_SPACE = 48;

  /** 图标槽。 */
  private final StackPane iconSlot = new StackPane();

  /** 标题与描述的纵向容器。 */
  private final VBox textBox = new VBox(2);

  /** 标题。 */
  private final Label title = new Label();

  /** 描述（可选，两行版式时显示）；Text 的 wrappingWidth 绑定容器宽度后才会换行。 */
  private final Text description = new Text();

  /** 快捷键。 */
  private final Label shortcut = new Label();

  /** 勾选标记。 */
  private final Label check = new Label("\u2713");

  /** 内容容器。 */
  private final HBox content = new HBox(8);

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

    description.getStyleClass().add("f-popover-item-desc");
    // 绑 content 的 prefWidth（确定值）而不是 textBox.width：后者会与 Text 的
    // prefWidth 互相影响，形成循环把浮层撑宽。
    description.wrappingWidthProperty().bind(
        Bindings.max(120, content.prefWidthProperty().subtract(DESCRIPTION_SIDE_SPACE)));
    description.setVisible(false);
    description.setManaged(false);

    textBox.getStyleClass().add("f-popover-item-text");
    // HBox 的 fillHeight 默认会把 textBox 拉到整行高；VBox 默认顶部对齐，
    // 单行条目的标题就会贴在上沿、下方留白明显偏大。单行时让内容居中，
    // 两行版式在 description() 里改回顶部对齐（标题 + 描述仍需自上而下排）。
    textBox.setAlignment(Pos.CENTER_LEFT);
    textBox.getChildren().addAll(title, description);
    HBox.setHgrow(textBox, Priority.ALWAYS);

    shortcut.getStyleClass().add("f-popover-item-shortcut");
    shortcut.setVisible(false);
    shortcut.setManaged(false);

    check.getStyleClass().add("f-popover-item-check");
    check.setVisible(false);
    check.setManaged(false);

    content.getStyleClass().add("f-popover-item-content");
    content.setAlignment(Pos.CENTER_LEFT);
    content.getChildren().addAll(iconSlot, textBox, shortcut, check);
    content.setMouseTransparent(true);
    // Button 不会自动把 graphic 拉到整行宽；绑定到按钮内容宽，快捷键 / 勾选才会贴右。
    content.prefWidthProperty().bind(
        Bindings.max(0, widthProperty().subtract(HORIZONTAL_PADDING)));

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
   * 设置描述文案；非空时切成两行自适应高度（原型权限档位版式）。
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
      // Text 已按 wrappingWidth 换行，prefHeight 能算准，直接交给布局引擎自适应；
      // 固定高度会裁掉第三行、导致相邻档位重叠。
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

  /**
   * 刷新勾选标记。
   */
  private void updateCheck() {
    boolean visible = checkable && checked;
    check.setVisible(visible);
    check.setManaged(visible);
  }
}
