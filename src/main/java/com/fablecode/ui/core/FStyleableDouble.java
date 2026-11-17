package com.fablecode.ui.core;

import javafx.css.CssMetaData;
import javafx.css.SimpleStyleableDoubleProperty;
import javafx.css.StyleOrigin;
import javafx.css.Styleable;

/**
 * 组件语义尺寸属性：<b>代码 set 优先于样式表</b>。
 *
 * <p>
 * JavaFX 默认的样式来源优先级是 {@code AUTHOR（样式表）/ INLINE（行内） > USER（代码设值）}。
 * 如果组件把「设计高度」直接暴露成 {@code StyleableDoubleProperty}，那么一旦 CSS 里写了值，
 * 代码的 {@code setXxx(...)} 会在下一次样式应用时被静默压回——{@code FDrawer} 拖不动就是
 * 这个机制（{@code base.css} 里 {@code .f-drawer} 的注释有当时的取证）。
 * </p>
 *
 * <p>
 * 这里加一道 {@code userSet} 闸门：只要调用过 {@link #set(double)}，本实例就不再接受
 * {@link StyleOrigin#AUTHOR} / {@link StyleOrigin#INLINE} 的值；{@link #resetToStyle()}
 * 交还控制权，恢复到最近一次样式值（没有样式时回到构造默认值）。
 * </p>
 *
 * <p>
 * 语义约定（写进 {@code docs/UI_DESIGN.md}）：
 * </p>
 *
 * <ul>
 *   <li>从未 {@code set} → 跟随 CSS 类与主题，切主题/切密度即时生效；</li>
 *   <li>{@code setXxx(v)} → 本实例进入 USER 态，CSS 不再覆盖；</li>
 *   <li>{@code resetXxx()} → 回到 CSS。</li>
 * </ul>
 */
public class FStyleableDouble extends SimpleStyleableDoubleProperty {

  /** 构造默认值；reset 且从未被 CSS 覆盖时回到这里。 */
  private final double initialValue;

  /** 是否被代码显式设过（USER 态）。 */
  private boolean userSet;

  /** 最近一次样式表（或内联样式）给的值；reset 时用它恢复。 */
  private Number lastStyleValue;

  /** 正在执行样式应用：此时的 {@link #set(double)} 不算用户设置。 */
  private boolean applyingStyle;

  /**
   * 构造。
   *
   * @param cssMetaData  对应的 CSS 元数据
   * @param bean         属性宿主
   * @param name         属性名
   * @param initialValue 构造默认值
   */
  public FStyleableDouble(CssMetaData<? extends Styleable, Number> cssMetaData,
                          Object bean, String name, double initialValue) {
    super(cssMetaData, bean, name, initialValue);
    this.initialValue = initialValue;
  }

  /**
   * 代码设值：进入 USER 态，此后样式表不再覆盖。
   *
   * @param value 新值
   */
  @Override
  public void set(double value) {
    if (!applyingStyle) {
      userSet = true;
    }
    super.set(value);
  }

  /**
   * 样式应用：记录样式值；USER 态下忽略 AUTHOR / INLINE。
   *
   * <p>
   * 父类 {@code applyStyle} 内部走的是虚调用 {@code set(...)}，不设闸门的话一次样式应用
   * 就会把属性误标成 USER 态，之后同类覆盖全部失效。JavaFX 27 把内联样式单独记成
   * {@link StyleOrigin#INLINE}，语义上仍属于「CSS」，同样不能压过 {@code set}。
   * </p>
   *
   * @param origin 样式来源
   * @param value  样式值
   */
  @Override
  public void applyStyle(StyleOrigin origin, Number value) {
    if (origin == StyleOrigin.AUTHOR || origin == StyleOrigin.INLINE) {
      lastStyleValue = value;
      if (userSet) {
        return;
      }
    }
    applyingStyle = true;
    try {
      super.applyStyle(origin, value);
    } finally {
      applyingStyle = false;
    }
  }

  /**
   * 交还控制权：恢复跟随样式表（没有样式时回到构造默认值）。
   */
  public void resetToStyle() {
    userSet = false;
    applyingStyle = true;
    try {
      if (lastStyleValue != null) {
        super.applyStyle(StyleOrigin.AUTHOR, lastStyleValue);
      } else {
        super.set(initialValue);
      }
    } finally {
      applyingStyle = false;
    }
  }

  /**
   * 当前是否处于 USER 态（代码显式设过值）。
   *
   * @return 是否被代码设过
   */
  public boolean isUserSet() {
    return userSet;
  }

  /**
   * 构造默认值。
   *
   * @return 默认值
   */
  public double getInitialValue() {
    return initialValue;
  }

  /**
   * 最近一次样式值（从未应用样式时为 {@code null}）。
   *
   * @return 样式值
   */
  public Number getStyleValue() {
    return lastStyleValue;
  }
}
