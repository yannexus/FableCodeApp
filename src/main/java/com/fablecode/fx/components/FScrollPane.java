package com.fablecode.fx.components;

import javafx.scene.Node;
import javafx.scene.control.ScrollPane;

/**
 * 框架统一滚动容器：透明轨道 + 圆角滑块，是全框架滚动条的唯一样式来源。
 *
 * <p>
 * JavaFX 原生 {@link ScrollPane} 的滚动条是 Modena 皮肤，放进深色界面会露出一圈浅灰轨道。
 * 这里只做三件事：挂 {@code f-scroll-pane} 样式类、按内容方向给默认的拉伸策略、
 * 让 CSS 统一接管滚动条外观。**布局算法仍由 JavaFX 负责**，不重写。
 * </p>
 *
 * <pre>{@code
 * FScrollPane pane = FScrollPane.of(listView);   // 默认 fitToWidth
 * FScrollPane code = new FScrollPane(codeBlock).horizontalOnly().fitToWidth(false);
 * }</pre>
 */
public class FScrollPane extends ScrollPane {

  /**
   * 构造一个空滚动容器。
   */
  public FScrollPane() {
    this(null);
  }

  /**
   * 构造并放入内容。
   *
   * @param content 内容节点（可为 null，之后再 {@link #setContent(Node)}）
   */
  public FScrollPane(Node content) {
    super(content);
    getStyleClass().add("f-scroll-pane");
    // 面板类内容默认横向撑满，避免内容比视口窄时右侧留一条空白带；
    // 纵向是否撑满由调用方按场景决定（代码预览通常要保留原高）。
    setFitToWidth(true);
    setFitToHeight(false);
    setHbarPolicy(ScrollBarPolicy.AS_NEEDED);
    setVbarPolicy(ScrollBarPolicy.AS_NEEDED);
  }

  /**
   * 快捷构造。
   *
   * @param content 内容节点
   * @return 滚动容器
   */
  public static FScrollPane of(Node content) {
    return new FScrollPane(content);
  }

  /**
   * 设置内容（等价于 {@link #setContent(Node)}，返回 this 便于链式调用）。
   *
   * @param content 内容节点
   * @return this
   */
  public FScrollPane content(Node content) {
    setContent(content);
    return this;
  }

  /**
   * 是否让内容宽度跟随视口。
   *
   * @param value true 表示撑满
   * @return this
   */
  public FScrollPane fitToWidth(boolean value) {
    setFitToWidth(value);
    return this;
  }

  /**
   * 是否让内容高度跟随视口。
   *
   * @param value true 表示撑满
   * @return this
   */
  public FScrollPane fitToHeight(boolean value) {
    setFitToHeight(value);
    return this;
  }

  /**
   * 只允许横向滚动：纵向条永久隐藏（代码行、宽表格用）。
   *
   * @return this
   */
  public FScrollPane horizontalOnly() {
    setVbarPolicy(ScrollBarPolicy.NEVER);
    setHbarPolicy(ScrollBarPolicy.AS_NEEDED);
    return this;
  }

  /**
   * 只允许纵向滚动：横向条永久隐藏（列表、文档用）。
   *
   * @return this
   */
  public FScrollPane verticalOnly() {
    setHbarPolicy(ScrollBarPolicy.NEVER);
    setVbarPolicy(ScrollBarPolicy.AS_NEEDED);
    return this;
  }
}
