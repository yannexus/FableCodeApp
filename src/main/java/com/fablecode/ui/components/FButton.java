package com.fablecode.ui.components;

import com.fablecode.ui.icon.FIconRegistry;
import java.util.Objects;
import javafx.css.PseudoClass;
import javafx.scene.control.Tooltip;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;

/**
 * 统一按钮：文字、图标+文字、纯图标三种内容模式。
 *
 * <p>
 * 变体决定「主次」：{@link Variant#PRIMARY} 主操作、{@link Variant#DEFAULT} 次操作、
 * {@link Variant#DANGER} 破坏性操作。次级操作一律用默认变体——原型没有「无底无边」的按钮。高度按原型：
 * {@link Size#NORMAL} 32（默认）、{@link Size#COMPACT} 30（输入区里用）、{@link Size#MINI} 24（表格行内）。
 * </p>
 *
 * <pre>{@code
 * FButton save = FButton.of("Save", FButton.Variant.PRIMARY);
 * FButton remove = FButton.of("Remove", FButton.Variant.DANGER).mini();
 * }</pre>
 */
public class FButton extends Button {

  /**
   * 变体。
   */
  public enum Variant {
    /** 次操作：填充底 + 描边（默认）。 */
    DEFAULT("f-button-default"),
    /** 主操作：主色底 + 白字。 */
    PRIMARY("f-button-primary"),
    /**
     * 无底无边的内联工具按钮：状态栏按钮（原型 {@code .sb-btn}）、代码块 Copy（{@code .copy-btn}）。
     *
     * <p>
     * 与 2026-11-02 删掉的 {@code .btn-quiet} 不是一回事：那个是**内容区的次级行动按钮**，原型把它删了，
     * 内容区一律用 {@link #DEFAULT}（有底有边）；这里只覆盖「工具性内联按钮」——它本来就没有底色与描边，
     * 靠悬停出底来表达可点。用错位置会让按钮在内容区「看起来不像按钮」。
     * </p>
     */
    BARE("f-button-bare"),
    /**
     * 破坏性操作：透明底 + 危险色描边与文字。
     *
     * <p>
     * 2026-11-02：原型删掉了「无底无边」的安静按钮（`.btn-quiet`），次级操作统一用 {@link #DEFAULT}。
     * 组件侧同步删除，避免原型与实现各有一套变体表。
     * </p>
     */
    DANGER("f-button-danger");

    /** 样式类。 */
    private final String styleClass;

    Variant(String styleClass) {
      this.styleClass = styleClass;
    }

    /**
     * 取样式类名。
     *
     * @return 样式类
     */
    public String styleClass() {
      return styleClass;
    }
  }

  /**
   * 高度档。
   *
   * <p>
   * 几何与字号都不在 Java 里写：高度由 {@code base.css} 的 {@code .f-button-*} 负责，
   * 字号由 {@code typography.css} 的 {@code .f-type-*} 负责（行内样式会盖掉 CSS，见 HB-027）。
   * 枚举里的 height 只作为设计值的文档与断言依据。
   * </p>
   */
  public enum Size {
    /** 32：默认。 */
    NORMAL(32, "f-button-normal", "f-type-body"),
    /** 30：输入区 / 工具行里。 */
    COMPACT(30, "f-button-compact", "f-type-label-lg"),
    /** 24：表格行内、字段旁。 */
    MINI(24, "f-button-mini", "f-type-small"),
    /** 20：状态栏内联按钮（原型 {@code .sb-btn} 的 height:20 / font-size:11.5）。 */
    TINY(20, "f-button-tiny", "f-type-small");

    /** 设计高度（像素），只用于文档与测试断言。 */
    private final double height;

    /** 高度档样式类（base.css）。 */
    private final String styleClass;

    /** 字号档样式类（typography.css）。 */
    private final String typeClass;

    Size(double height, String styleClass, String typeClass) {
      this.height = height;
      this.styleClass = styleClass;
      this.typeClass = typeClass;
    }

    /**
     * 取设计高度。
     *
     * @return 高度（像素）
     */
    public double height() {
      return height;
    }

    /**
     * 取高度档样式类名。
     *
     * @return 样式类
     */
    public String styleClass() {
      return styleClass;
    }

    /**
     * 取字号档样式类名。
     *
     * @return 样式类
     */
    public String typeClass() {
      return typeClass;
    }
  }

  /** 纯图标尺寸档：保留工具栏/页签/活动栏既有几何。 */
  public enum IconSize {
    /** 18×18，推荐图标 12：页签关闭、行内操作。 */
    COMPACT(18, 12, "compact"),
    /** 28×28，推荐图标 16：工具栏和面板头。 */
    TOOL(28, 16, "tool"),
    /** 36×36，推荐图标 20：活动栏。 */
    ACTIVITY(36, 20, "activity");

    /** 按钮边长。 */
    private final double boxSize;
    /** 推荐图标边长。 */
    private final double iconSize;
    /** 样式后缀。 */
    private final String suffix;

    /** 绑定尺寸与样式。 */
    IconSize(double boxSize, double iconSize, String suffix) {
      this.boxSize = boxSize;
      this.iconSize = iconSize;
      this.suffix = suffix;
    }

    /** 按钮边长。 */
    public double boxSize() { return boxSize; }
    /** 推荐图标边长。 */
    public double iconSize() { return iconSize; }
  }

  /** 常驻激活态，与瞬时 pressed 分离。 */
  private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
  /** 纯图标模式尺寸；null 表示文字模式。 */
  private IconSize iconSize;
  /** 当前激活态。 */
  private boolean active;

  /** 当前变体。 */
  private Variant variant = Variant.DEFAULT;

  /** 当前高度档。 */
  private Size size = Size.NORMAL;

  /** 前置图标槽（没有图标时为空）。 */
  private final Label iconSlot = new Label();

  /**
   * 空按钮（给 {@code setText} 用）。
   */
  public FButton() {
    this("");
  }

  /**
   * 带文字的按钮。
   *
   * @param text 文字
   */
  public FButton(String text) {
    super(text);
    getStyleClass().add("f-button");
    setFocusTraversable(true);
    // 高度由 CSS 的 .f-button-* 决定；这里只声明「不随父容器拉伸」，不写具体数值
    setMaxHeight(Region.USE_PREF_SIZE);
    iconSlot.getStyleClass().add("f-button-icon");
    iconSlot.setMouseTransparent(true);
    iconSlot.setVisible(false);
    iconSlot.setManaged(false);
    setContentDisplay(ContentDisplay.LEFT);
    setGraphicTextGap(6);
    applyVariant();
    applySize();
  }

  /**
   * 快捷构造。
   *
   * @param text    文字
   * @param variant 变体
   * @return 按钮
   */
  public static FButton of(String text, Variant variant) {
    return new FButton(text).variant(variant);
  }

  /**
   * 快捷构造（默认变体）。
   *
   * @param text 文字
   * @return 按钮
   */
  public static FButton of(String text) {
    return new FButton(text);
  }

  /** 纯图标工厂，默认工具栏尺寸。 */
  public static FButton iconOnly(Node icon) {
    return iconOnly(icon, IconSize.TOOL);
  }

  /** 纯图标工厂：无文字间隔，保留方形尺寸和独立工具按钮外观。 */
  public static FButton iconOnly(Node icon, IconSize size) {
    Objects.requireNonNull(icon, "icon");
    Objects.requireNonNull(size, "size");
    FButton button = new FButton();
    button.iconSize = size;
    // 两种内容模式互斥挂类，避免普通按钮的边框、padding、高度影响图标模式。
    button.getStyleClass().removeAll("f-button", button.variant.styleClass());
    button.applySize();
    button.getStyleClass().addAll("f-button-icon-only", "f-button-icon-only-" + size.suffix);
    button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    button.setMnemonicParsing(false);
    button.setMinSize(size.boxSize, size.boxSize);
    button.setPrefSize(size.boxSize, size.boxSize);
    button.setMaxSize(size.boxSize, size.boxSize);
    button.icon(icon);
    return button;
  }

  /** 用注册图标创建工具栏按钮。 */
  public static FButton iconOnly(String iconId) {
    return iconOnly(iconId, IconSize.TOOL);
  }

  /** 用注册图标及对应推荐边长创建纯图标按钮。 */
  public static FButton iconOnly(String iconId, IconSize size) {
    Objects.requireNonNull(size, "size");
    return iconOnly(FIconRegistry.of(iconId, size.iconSize), size);
  }

  /** 纯图标尺寸；文字模式返回 null，不混用文字高度档。 */
  public IconSize iconSize() { return iconSize; }

  /** 当前激活态。 */
  public boolean isActive() { return active; }

  /** 设置常驻激活态，供活动栏和 Follow 使用。 */
  public void setActive(boolean value) {
    active = value;
    pseudoClassStateChanged(ACTIVE, value);
  }

  /** 链式激活态。 */
  public FButton active(boolean value) {
    setActive(value);
    return this;
  }

  /** tooltip 同时提供纯图标按钮的可访问名称；文字按钮保留既有名称。 */
  public FButton tooltip(String text) {
    setTooltip(text == null || text.isBlank() ? null : new Tooltip(text));
    if (iconSize != null) {
      setAccessibleText(text == null ? "" : text);
    }
    return this;
  }

  /**
   * 换变体。
   *
   * @param value 变体
   * @return this（链式）
   */
  public FButton variant(Variant value) {
    if (variant != null) {
      getStyleClass().remove(variant.styleClass());
    }
    variant = value == null ? Variant.DEFAULT : value;
    if (iconSize == null) {
      getStyleClass().add(variant.styleClass());
    }
    applyVariant();
    return this;
  }

  /**
   * 取变体。
   *
   * @return 变体
   */
  public Variant variant() {
    return variant;
  }

  /**
   * 换高度档。
   *
   * @param value 高度档
   * @return this（链式）
   */
  public FButton size(Size value) {
    size = value == null ? Size.NORMAL : value;
    applySize();
    return this;
  }

  /**
   * 取高度档。
   *
   * @return 高度档
   */
  public Size size() {
    return size;
  }

  /**
   * 切成 24 高的小按钮。
   *
   * @return this（链式）
   */
  public FButton mini() {
    return size(Size.MINI);
  }

  /**
   * 设前置图标（{@code null} 表示去掉）。
   *
   * @param icon 图标节点（通常来自 {@code FIconRegistry}）
   * @return this（链式）
   */
  public FButton icon(Node icon) {
    if (iconSize != null) {
      setGraphic(Objects.requireNonNull(icon, "icon"));
      return this;
    }
    iconSlot.setGraphic(icon);
    iconSlot.setVisible(icon != null);
    iconSlot.setManaged(icon != null);
    setGraphic(icon == null ? null : iconSlot);
    return this;
  }

  /**
   * 刷新变体相关的行内样式（变体主要靠样式类，这里只处理「有没有图标」这类结构差异）。
   */
  private void applyVariant() {
    // 变体完全由 CSS 表达；保留方法以便将来加结构差异（例如 loading 时的遮罩层）
    setWrapText(false);
  }

  /**
   * 应用高度档。
   *
   * <p>
   * 只挂样式类，不写行内样式也不写数值：高度在 {@code base.css}（.f-button-*）、
   * 字号在 {@code typography.css}（.f-type-*）。行内样式优先级高于样式表，写一次就把
   * 所有 CSS 档位都盖死了（HB-027）。
   * </p>
   */
  private void applySize() {
    // 先摘掉全部档位类，避免多次切换后残留（同时保证构造期 NORMAL 只挂一次）
    for (Size candidate : Size.values()) {
      getStyleClass().removeAll(candidate.styleClass(), candidate.typeClass());
    }
    if (iconSize == null) {
      getStyleClass().addAll(size.styleClass(), size.typeClass());
    }
  }
}
