package com.fablecode.ui.components;

import com.fablecode.ui.core.FStyleableDouble;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javafx.css.CssMetaData;
import javafx.css.PseudoClass;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableProperty;
import javafx.css.converter.SizeConverter;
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
 * {@link Variant#BARE} 工具性内联按钮、{@link Variant#DANGER} 破坏性操作。
 * </p>
 *
 * <p>
 * <b>尺寸只有一个默认值，场景差异由 CSS 表达</b>：文字模式高度由
 * {@code -fx-fablecode-button-height}（默认 32）驱动，纯图标模式边长由
 * {@code -fx-fablecode-button-box-size}（默认 28）驱动。组件里没有
 * {@code Size} / {@code IconSize} 之类的「枚举 → 像素」对照表；需要小一号时，
 * 给按钮挂一个样式类并在 CSS 里写属性，或直接 {@code buttonHeight(24)} / {@code boxSize(18)}。
 * </p>
 *
 * <p>
 * <b>宽度没有默认值，跟着内容走</b>：文字模式宽度由文本、图标、{@code graphicTextGap} 与 padding
 * 计算得出（JavaFX 的 {@code USE_COMPUTED_SIZE}），纯图标模式宽度等于 {@link #getBoxSize()}。
 * 需要固定宽度时用 CSS {@code -fx-pref-width} 或 {@link javafx.scene.layout.Region#setPrefWidth(double)}；
 * 需要填满父级时再给 {@code setMaxWidth(Double.MAX_VALUE)}。
 * </p>
 *
 * <p>
 * 宽度刻意不做成 {@link FStyleableDouble} 语义属性：它是布局结果而不是设计常量，固定宽度还会和
 * i18n 文案长度天然冲突。注意宽度仍走 {@code Region} 标准属性，样式表的 {@code -fx-pref-width}
 * 会压过 {@code setPrefWidth}——「set 优先于 CSS」只覆盖高度与纯图标盒边长。
 * </p>
 *
 * <p>
 * {@code set} 优先于 CSS：属性由 {@link FStyleableDouble} 承载，代码设过值之后样式表不再覆盖；
 * {@code resetXxx()} 交还控制权。
 * </p>
 *
 * <pre>{@code
 * FButton save = FButton.of("Save", FButton.Variant.PRIMARY);
 * FButton remove = FButton.of("Remove", FButton.Variant.DANGER).buttonHeight(24);
 * FButton more = FButton.iconOnly(FIcon.of(LucideIcon.Glyph.PLUS, "fx-tool-icon"));
 * // 需要固定宽（例如对话框底栏）时：
 * FButton fixed = FButton.of("OK");
 * fixed.setPrefWidth(80);
 * }</pre>
 */
public class FButton extends Button {

  /**
   * 变体（只带样式类，不带任何尺寸数值）。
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

  /* ==================== 唯一一份默认值（不再提供档位枚举） ==================== */

  /** 文字模式默认高度（原型 32）。 */
  private static final double DEFAULT_BUTTON_HEIGHT = 32;

  /** 纯图标模式默认边长（工具栏 / 面板头 28）。 */
  private static final double DEFAULT_BOX_SIZE = 28;

  /** 文字按钮字号默认档（typography.css）。 */
  private static final String DEFAULT_TYPE_CLASS = "f-type-body";

  /** 常驻激活态，与瞬时 pressed 分离。 */
  private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");

  /** 文字模式高度；CSS：{@code -fx-fablecode-button-height}。 */
  private final StyleableDoubleProperty buttonHeight =
      new FStyleableDouble(HEIGHT_META, this, "buttonHeight", DEFAULT_BUTTON_HEIGHT);

  /** 纯图标模式边长；CSS：{@code -fx-fablecode-button-box-size}。 */
  private final StyleableDoubleProperty boxSize =
      new FStyleableDouble(BOX_SIZE_META, this, "boxSize", DEFAULT_BOX_SIZE);

  /** 是否纯图标模式。 */
  private boolean iconOnly;

  /** 当前激活态。 */
  private boolean active;

  /** 当前变体。 */
  private Variant variant = Variant.DEFAULT;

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
    getStyleClass().addAll("f-button", DEFAULT_TYPE_CLASS);
    setFocusTraversable(true);
    iconSlot.getStyleClass().add("f-button-icon");
    iconSlot.setMouseTransparent(true);
    iconSlot.setVisible(false);
    iconSlot.setManaged(false);
    setContentDisplay(ContentDisplay.LEFT);
    setGraphicTextGap(6);
    buttonHeight.addListener((observable, oldValue, newValue) -> applyHeight());
    boxSize.addListener((observable, oldValue, newValue) -> applyHeight());
    applyVariant();
    applyHeight();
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

  /**
   * 纯图标工厂（默认边长 28，可用 CSS 或 {@link #boxSize} 覆盖）。
   *
   * @param icon 图标节点
   * @return 按钮
   */
  public static FButton iconOnly(Node icon) {
    Objects.requireNonNull(icon, "icon");
    FButton button = new FButton();
    button.iconOnly = true;
    // 两种内容模式互斥挂类，避免普通按钮的边框、padding、高度影响图标模式。
    button.getStyleClass().removeAll("f-button", DEFAULT_TYPE_CLASS, button.variant.styleClass());
    button.getStyleClass().add("f-button-icon-only");
    button.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    button.setMnemonicParsing(false);
    button.applyHeight();
    button.icon(icon);
    return button;
  }

  /**
   * 用注册图标创建工具栏按钮。
   *
   * @param iconId 图标 id
   * @return 按钮
   */
  public static FButton iconOnly(String iconId) {
    Objects.requireNonNull(iconId, "iconId");
    return iconOnly(FIcon.of(iconId, null));
  }

  /**
   * 是否纯图标模式。
   *
   * @return 纯图标返回 {@code true}
   */
  public boolean isIconOnly() {
    return iconOnly;
  }

  /**
   * 取文字模式高度。
   *
   * @return 高度（逻辑像素）
   */
  public double getButtonHeight() {
    return buttonHeight.get();
  }

  /**
   * 设置文字模式高度（代码设值优先于 CSS）。
   *
   * @param value 高度
   */
  public void setButtonHeight(double value) {
    buttonHeight.set(value);
  }

  /**
   * 链式设置文字模式高度。
   *
   * @param value 高度
   * @return this
   */
  public FButton buttonHeight(double value) {
    setButtonHeight(value);
    return this;
  }

  /**
   * 交还 CSS：文字高度恢复跟随样式类。
   */
  public void resetButtonHeight() {
    ((FStyleableDouble) buttonHeight).resetToStyle();
  }

  /**
   * 取纯图标模式边长。
   *
   * @return 边长（逻辑像素）
   */
  public double getBoxSize() {
    return boxSize.get();
  }

  /**
   * 设置纯图标模式边长（代码设值优先于 CSS）。
   *
   * @param value 边长
   */
  public void setBoxSize(double value) {
    boxSize.set(value);
  }

  /**
   * 链式设置纯图标模式边长。
   *
   * @param value 边长
   * @return this
   */
  public FButton boxSize(double value) {
    setBoxSize(value);
    return this;
  }

  /**
   * 交还 CSS：纯图标边长恢复跟随样式类。
   */
  public void resetBoxSize() {
    ((FStyleableDouble) boxSize).resetToStyle();
  }

  /**
   * 文字模式高度属性（供监听；写请走 {@link #setButtonHeight}）。
   *
   * @return 高度属性
   */
  public StyleableDoubleProperty buttonHeightProperty() {
    return buttonHeight;
  }

  /**
   * 纯图标边长属性（供监听；写请走 {@link #setBoxSize}）。
   *
   * @return 边长属性
   */
  public StyleableDoubleProperty boxSizeProperty() {
    return boxSize;
  }

  /**
   * 当前激活态。
   *
   * @return 是否激活
   */
  public boolean isActive() {
    return active;
  }

  /**
   * 设置常驻激活态，供活动栏和 Follow 使用。
   *
   * @param value 是否激活
   */
  public void setActive(boolean value) {
    active = value;
    pseudoClassStateChanged(ACTIVE, value);
  }

  /**
   * 链式激活态。
   *
   * @param value 是否激活
   * @return this
   */
  public FButton active(boolean value) {
    setActive(value);
    return this;
  }

  /**
   * tooltip 同时提供纯图标按钮的可访问名称；文字按钮保留既有名称。
   *
   * @param text 提示文字
   * @return this
   */
  public FButton tooltip(String text) {
    setTooltip(text == null || text.isBlank() ? null : FTooltip.of(text));
    if (iconOnly) {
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
    if (!iconOnly) {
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
   * 设前置图标（{@code null} 表示去掉）。
   *
   * @param icon 图标节点（通常来自 {@link FIcon} 或 {@code FIconRegistry}）
   * @return this（链式）
   */
  public FButton icon(Node icon) {
    if (iconOnly) {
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
   * 刷新变体相关的结构差异（变体本身完全由样式类表达）。
   */
  private void applyVariant() {
    setWrapText(false);
  }

  /**
   * 把语义尺寸落到布局属性：这里是唯一的数值写入口。
   */
  private void applyHeight() {
    if (iconOnly) {
      double side = boxSize.get();
      setMinSize(side, side);
      setPrefSize(side, side);
      setMaxSize(side, side);
    } else {
      setMinHeight(buttonHeight.get());
      setPrefHeight(buttonHeight.get());
      setMaxHeight(Region.USE_PREF_SIZE);
    }
  }

  /* ==================== CSS 元数据 ==================== */

  /** {@code -fx-fablecode-button-height}。 */
  private static final CssMetaData<FButton, Number> HEIGHT_META =
      new CssMetaData<>("-fx-fablecode-button-height", SizeConverter.getInstance(),
          DEFAULT_BUTTON_HEIGHT) {
        @Override
        public boolean isSettable(FButton button) {
          return !button.buttonHeight.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(FButton button) {
          return button.buttonHeight;
        }
      };

  /** {@code -fx-fablecode-button-box-size}。 */
  private static final CssMetaData<FButton, Number> BOX_SIZE_META =
      new CssMetaData<>("-fx-fablecode-button-box-size", SizeConverter.getInstance(),
          DEFAULT_BOX_SIZE) {
        @Override
        public boolean isSettable(FButton button) {
          return !button.boxSize.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(FButton button) {
          return button.boxSize;
        }
      };

  /** 完整元数据列表：必须拼接父类，否则丢 Button / Control / Region 自己的属性。 */
  private static final List<CssMetaData<? extends Styleable, ?>> STYLEABLES;

  static {
    List<CssMetaData<? extends Styleable, ?>> list = new ArrayList<>(Button.getClassCssMetaData());
    list.add(HEIGHT_META);
    list.add(BOX_SIZE_META);
    STYLEABLES = List.copyOf(list);
  }

  /**
   * Control 的 {@code getCssMetaData()} 是 final；重写受保护的
   * {@code getControlCssMetaData()}，由 Control 负责拼接 skin 元数据。
   *
   * @return 元数据列表
   */
  @Override
  public List<CssMetaData<? extends Styleable, ?>> getControlCssMetaData() {
    return STYLEABLES;
  }
}
