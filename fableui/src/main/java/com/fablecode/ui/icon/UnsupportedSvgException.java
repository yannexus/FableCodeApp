package com.fablecode.ui.icon;

/**
 * SVG 中有框架不支持的写法时抛出。
 *
 * <p>
 * 这条约定来自旧实现（{@code UnsupportedSvgException}）并且**比旧实现更严**：凡是影响外观、又没有做映射的
 * 呈现属性（{@code stroke-linecap} / {@code stroke-linejoin} / {@code opacity} / {@code stroke-dasharray}
 * 之类），一律在解析期报错并点名「元素 + 属性」，绝不静默跳过。
 * </p>
 *
 * <p>
 * 理由：静默跳过的结果是「图标画出来就是长这样」，使用方永远不知道圆头线被画成了平头、转角被画成了尖角；
 * 排查成本全在使用方。宁可注册时就失败，并在消息里直接给出改法。
 * </p>
 */
public class UnsupportedSvgException extends RuntimeException {

  /** 序列化版本号（异常可能跨线程传递）。 */
  private static final long serialVersionUID = 1L;

  /**
   * 构造。
   *
   * @param message 说明（必须点名元素与属性，并给出改法）
   */
  public UnsupportedSvgException(String message) {
    super(message);
  }

  /**
   * 构造（带根因，例如 XML 语法错误）。
   *
   * @param message 说明
   * @param cause   根因
   */
  public UnsupportedSvgException(String message, Throwable cause) {
    super(message, cause);
  }
}
