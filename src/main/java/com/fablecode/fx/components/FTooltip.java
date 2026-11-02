package com.fablecode.fx.components;

import javafx.scene.control.Tooltip;
import javafx.util.Duration;

/**
 * 工具提示：24 高、圆角 4、填充底 + 1px 边框，默认 500ms 后出现。
 *
 * <p>
 * 直接继承 JavaFX {@link Tooltip}，只换皮肤与延迟；位置、跟随、自动隐藏仍由 JavaFX 负责。
 * 颜色全部走 token（见 base.css 的 {@code .f-tooltip}），不写死主题色。
 * </p>
 *
 * <pre>{@code
 * FTooltip.install(runButton, FTooltip.of("运行当前文件 (F5)"));
 * }</pre>
 */
public class FTooltip extends Tooltip {

  /** 默认显示延迟（原型未画，按桌面习惯取 500ms）。 */
  private static final Duration SHOW_DELAY = Duration.millis(500);

  /** 默认隐藏延迟。 */
  private static final Duration HIDE_DELAY = Duration.millis(100);

  /**
   * 构造。
   *
   * @param text 提示文本
   */
  public FTooltip(String text) {
    super(text == null ? "" : text);
    getStyleClass().add("f-tooltip");
    setShowDelay(SHOW_DELAY);
    setHideDelay(HIDE_DELAY);
    setWrapText(true);
  }

  /**
   * 快捷构造。
   *
   * @param text 提示文本
   * @return 工具提示
   */
  public static FTooltip of(String text) {
    return new FTooltip(text);
  }

  /**
   * 装到某个节点上（覆盖原有 Tooltip）。
   *
   * @param node    目标节点
   * @param tooltip 提示
   */
  public static void install(javafx.scene.Node node, FTooltip tooltip) {
    if (node == null) {
      return;
    }
    Tooltip.install(node, tooltip);
  }
}
