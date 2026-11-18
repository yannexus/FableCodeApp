package com.fablecode.ui.components;

import com.fablecode.ui.core.FStyleableDouble;
import com.fablecode.ui.icon.FIconRegistry;
import com.fablecode.ui.icon.LucideIcon;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javafx.css.CssMetaData;
import javafx.css.Styleable;
import javafx.css.StyleableDoubleProperty;
import javafx.css.StyleableProperty;
import javafx.css.converter.SizeConverter;
import javafx.scene.Node;
import javafx.scene.layout.Region;

/**
 * 统一图标节点：尺寸由 {@code -fx-fablecode-icon-size} 决定，颜色仍由形状上的样式类决定。
 *
 * <p>
 * 为什么需要它：{@link LucideIcon#create} 在构造时把尺寸烘进了 {@code Scale} 变换和视口
 * {@code Pane}，CSS 改数值图形不会重算。这里把尺寸做成可样式化属性，值变化时按新值重建
 * 内部图形，于是「改 CSS 就能改图标大小」成立。
 * </p>
 *
 * <p>
 * 用法：
 * </p>
 *
 * <pre>{@code
 * FIcon icon = FIcon.of(LucideIcon.Glyph.PLUS, "fx-tool-icon");
 * // CSS: .fx-tool-icon { -fx-fablecode-icon-size: 16; }
 * icon.setSize(20);        // 代码设值优先于 CSS
 * icon.resetSize();        // 交还 CSS
 * }</pre>
 *
 * <p>
 * 传入的样式类会同时挂在图标根节点（供 {@code -fx-fablecode-icon-size} 匹配）和每个形状上
 * （供既有 {@code -fx-stroke} / {@code -fx-fill} 规则匹配），因此旧样式表里的着色规则不需要改。
 * </p>
 */
public class FIcon extends Region {

  /** 唯一默认尺寸（无样式表时生效）。 */
  private static final double DEFAULT_SIZE = 16;

  /**
   * 尺寸属性。
   */
  private final StyleableDoubleProperty size =
      new FStyleableDouble(SIZE_META, this, "size", DEFAULT_SIZE);

  /** Lucide 字形（与 {@link #iconId} 二选一）。 */
  private LucideIcon.Glyph glyph;

  /** 注册表图标 id（与 {@link #glyph} 二选一）。 */
  private String iconId;

  /** 形状上的样式类（决定颜色）。 */
  private String shapeStyleClass;

  /**
   * 私有构造：统一从 {@link #of} 工厂进入。
   */
  private FIcon() {
    getStyleClass().add("f-icon");
    setMouseTransparent(true);
    size.addListener((observable, oldValue, newValue) -> rebuild());
  }

  /**
   * 用 Lucide 字形建图标。
   *
   * @param glyph      字形
   * @param styleClass 形状上的样式类（决定颜色），可为 {@code null}
   * @return 图标节点
   */
  public static FIcon of(LucideIcon.Glyph glyph, String styleClass) {
    FIcon icon = new FIcon();
    icon.glyph = Objects.requireNonNull(glyph, "glyph");
    icon.shapeStyleClass = styleClass;
    if (styleClass != null && !styleClass.isBlank()) {
      icon.getStyleClass().add(styleClass);
    }
    icon.rebuild();
    return icon;
  }

  /**
   * 用注册表图标建图标。
   *
   * @param id         图标 id
   * @param styleClass 附加样式类，可为 {@code null}
   * @return 图标节点
   */
  public static FIcon of(String id, String styleClass) {
    FIcon icon = new FIcon();
    icon.iconId = Objects.requireNonNull(id, "id");
    icon.shapeStyleClass = styleClass;
    if (styleClass != null && !styleClass.isBlank()) {
      icon.getStyleClass().add(styleClass);
    }
    icon.rebuild();
    return icon;
  }

  /**
   * 取图标尺寸。
   *
   * @return 边长（逻辑像素）
   */
  public double getSize() {
    return size.get();
  }

  /**
   * 设置图标尺寸（代码设值优先于 CSS）。
   *
   * @param value 边长
   */
  public void setSize(double value) {
    size.set(value);
  }

  /**
   * 链式设置尺寸。
   *
   * @param value 边长
   * @return this
   */
  public FIcon size(double value) {
    setSize(value);
    return this;
  }

  /**
   * 交还 CSS：恢复跟随样式类（没有样式表时回到 16）。
   */
  public void resetSize() {
    ((FStyleableDouble) size).resetToStyle();
  }

  /**
   * 尺寸属性（只读给外部监听；写请走 {@link #setSize}）。
   *
   * @return 尺寸属性
   */
  public StyleableDoubleProperty sizeProperty() {
    return size;
  }

  /**
   * 按当前尺寸重建内部图形。
   */
  private void rebuild() {
    Node content;
    if (glyph != null) {
      content = LucideIcon.create(glyph, size.get(), shapeStyleClass);
    } else if (iconId != null) {
      content = FIconRegistry.of(iconId, size.get());
      if (shapeStyleClass != null && !shapeStyleClass.isBlank()) {
        content.getStyleClass().add(shapeStyleClass);
      }
    } else {
      return;
    }
    getChildren().setAll(content);
  }

  @Override
  protected double computeMinWidth(double height) {
    return size.get();
  }

  @Override
  protected double computeMinHeight(double width) {
    return size.get();
  }

  @Override
  protected double computePrefWidth(double height) {
    return size.get();
  }

  @Override
  protected double computePrefHeight(double width) {
    return size.get();
  }

  @Override
  protected double computeMaxWidth(double height) {
    return size.get();
  }

  @Override
  protected double computeMaxHeight(double width) {
    return size.get();
  }

  @Override
  protected void layoutChildren() {
    double side = size.get();
    for (Node child : getChildren()) {
      if (child instanceof Region region) {
        region.resizeRelocate(0, 0, side, side);
      }
    }
  }

  /* ==================== CSS 元数据 ==================== */

  /** {@code -fx-fablecode-icon-size}。 */
  private static final CssMetaData<FIcon, Number> SIZE_META =
      new CssMetaData<>("-fx-fablecode-icon-size", SizeConverter.getInstance(), DEFAULT_SIZE) {
        @Override
        public boolean isSettable(FIcon node) {
          return !node.size.isBound();
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(FIcon node) {
          return node.size;
        }
      };

  /** 完整元数据列表：必须拼接父类，否则丢 Region 自己的属性。 */
  private static final List<CssMetaData<? extends Styleable, ?>> STYLEABLES;

  static {
    List<CssMetaData<? extends Styleable, ?>> list = new ArrayList<>(Region.getClassCssMetaData());
    list.add(SIZE_META);
    STYLEABLES = List.copyOf(list);
  }

  @Override
  public List<CssMetaData<? extends Styleable, ?>> getCssMetaData() {
    return STYLEABLES;
  }
}
