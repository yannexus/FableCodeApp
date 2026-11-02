package com.fablecode.fx.components;

import com.fablecode.fx.icon.FIconRegistry;
import java.util.Objects;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Tooltip;

/**
 * 纯图标按钮（工具条、活动栏、页签关闭、面板头都用它）。
 *
 * <p>
 * 只做「一个方形按钮 + 一个图标」：尺寸三档（18 / 28 / 36），图标随主题着色，
 * 悬停 / 按下 / 激活 / 禁用四态由 CSS 负责。**不带文字** —— 需要「图标 + 文字」请用
 * {@code FButton} 或自己拼 {@code HBox}，否则这个类的 API 会被文字排版撑爆。
 * </p>
 *
 * <p>
 * 图标推荐从 {@link FIconRegistry} 取：{@code FIconButton.of("lucide-settings", Size.TOOL)}
 * 会按档位自动选 12 / 16 / 20 的图标边长。也可以直接给任意 {@link Node}。
 * </p>
 *
 * <p>
 * 激活态用自定义伪类 {@code :active}（不是 {@code :pressed}）：活动栏的「当前分区」是常驻状态，
 * 按下只是瞬时反馈，两者不能共用一个伪类。
 * </p>
 */
public final class FIconButton extends Button {

  /** 激活伪类（CSS 写 {@code .f-icon-button:active}）。 */
  private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");

  /** 尺寸档。 */
  public enum Size {

    /** 18×18，图标 12：页签关闭、行内小按钮。 */
    COMPACT(18, 12, "compact"),

    /** 28×28，图标 16：面板头 / 工具条。 */
    TOOL(28, 16, "tool"),

    /** 36×36，图标 20：左右活动栏。 */
    ACTIVITY(36, 20, "activity");

    /** 按钮边长。 */
    private final double boxSize;

    /** 推荐图标边长。 */
    private final double iconSize;

    /** 样式类后缀。 */
    private final String styleSuffix;

    /**
     * 构造。
     *
     * @param boxSize     按钮边长
     * @param iconSize    推荐图标边长
     * @param styleSuffix 样式类后缀
     */
    Size(double boxSize, double iconSize, String styleSuffix) {
      this.boxSize = boxSize;
      this.iconSize = iconSize;
      this.styleSuffix = styleSuffix;
    }

    /**
     * 按钮边长。
     *
     * @return 逻辑像素
     */
    public double boxSize() {
      return boxSize;
    }

    /**
     * 推荐图标边长。
     *
     * @return 逻辑像素
     */
    public double iconSize() {
      return iconSize;
    }

    /**
     * 样式类后缀。
     *
     * @return 后缀
     */
    public String styleSuffix() {
      return styleSuffix;
    }
  }

  /** 尺寸档。 */
  private final Size size;

  /** 当前图标。 */
  private Node icon;

  /** 是否激活。 */
  private boolean active;

  /**
   * 构造（默认 28×28）。
   *
   * @param icon 图标节点
   * @throws NullPointerException 图标为 null
   */
  public FIconButton(Node icon) {
    this(icon, Size.TOOL);
  }

  /**
   * 构造。
   *
   * @param icon 图标节点
   * @param size 尺寸档
   * @throws NullPointerException 任一参数为 null
   */
  public FIconButton(Node icon, Size size) {
    this.size = Objects.requireNonNull(size, "size");
    setIcon(Objects.requireNonNull(icon, "icon"));

    getStyleClass().addAll("f-icon-button", "f-icon-button-" + size.styleSuffix);
    setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    setMnemonicParsing(false);
    setFocusTraversable(true);
    setPadding(Insets.EMPTY);
    setMinSize(size.boxSize, size.boxSize);
    setPrefSize(size.boxSize, size.boxSize);
    setMaxSize(size.boxSize, size.boxSize);
  }

  /**
   * 用已注册图标 id 构造（默认 28×28，图标 16）。
   *
   * @param iconId 图标 id
   * @return 按钮
   */
  public static FIconButton of(String iconId) {
    return of(iconId, Size.TOOL);
  }

  /**
   * 用已注册图标 id 构造，按档位取推荐图标边长。
   *
   * @param iconId 图标 id
   * @param size   尺寸档
   * @return 按钮
   */
  public static FIconButton of(String iconId, Size size) {
    Objects.requireNonNull(size, "size");
    return new FIconButton(FIconRegistry.of(iconId, size.iconSize()), size);
  }

  /**
   * 尺寸档。
   *
   * @return 档位
   */
  public Size size() {
    return size;
  }

  /**
   * 当前图标。
   *
   * @return 图标节点
   */
  public Node icon() {
    return icon;
  }

  /**
   * 换图标（同一按钮换语义时用，尺寸档不变）。
   *
   * @param value 新图标
   * @throws NullPointerException 为 null
   */
  public void setIcon(Node value) {
    this.icon = Objects.requireNonNull(value, "icon");
    setGraphic(value);
  }

  /**
   * 是否激活（活动栏的当前分区、页签的当前项）。
   *
   * @return true 表示激活
   */
  public boolean isActive() {
    return active;
  }

  /**
   * 设置激活态。
   *
   * @param value true 表示激活
   */
  public void setActive(boolean value) {
    if (active == value) {
      return;
    }
    active = value;
    pseudoClassStateChanged(ACTIVE, value);
  }

  /**
   * 链式设置激活态。
   *
   * @param value true 表示激活
   * @return this
   */
  public FIconButton active(boolean value) {
    setActive(value);
    return this;
  }

  /**
   * 链式设置 tooltip（空文本等于移除）。
   *
   * @param text 提示文本
   * @return this
   */
  public FIconButton tooltip(String text) {
    if (text == null || text.isBlank()) {
      setTooltip(null);
    } else {
      setTooltip(new Tooltip(text));
    }
    return this;
  }

  /**
   * 取 CSS 用的激活伪类（测试与样式排查用）。
   *
   * @return 伪类
   */
  public static PseudoClass activePseudoClass() {
    return ACTIVE;
  }
}
