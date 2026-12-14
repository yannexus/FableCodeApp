package com.fableui.ui.components;

import java.util.Objects;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;

/**
 * 框架统一滚动容器：透明轨道 + 圆角滑块，是全框架滚动条的唯一样式来源。
 *
 * <p>
 * JavaFX 原生 {@link ScrollPane} 的滚动条是 Modena 皮肤，放进深色界面会露出一圈浅灰轨道。
 * 这里负责：挂 {@code f-scroll-pane} 样式类、按内容方向给默认的拉伸策略、
 * 让 CSS 统一接管滚动条外观，以及关掉皮肤默认的视口缓存。
 * **布局算法仍由 JavaFX 负责**，不重写。
 * </p>
 *
 * <p>
 * {@code ScrollPaneSkin} 默认给 {@code .viewport} 开 {@code cache}，界面里任何一个小改动
 * （行 hover、光标、追加一行）都会让整张视口纹理失效并重画全部节点。核显机器上这一步
 * 足以吃掉一帧，鼠标反馈会慢半拍。{@link #disableViewportCache(ScrollPane)} 把缓存交给
 * 脏区绘制；皮肤替换后会自动再关一次。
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
    disableViewportCache(this);
  }

  /**
   * 关闭滚动容器的视口缓存，改为按脏区直接绘制。
   *
   * <p>
   * {@code ScrollPaneSkin} 在构造时执行 {@code viewRect.setCache(true)}，缓存的是整个
   * 视口位图。视口内只要有一行 hover 或一个光标变化，整张纹理就会失效并重画全部节点；
   * 在 UHD 630 这类核显上，文件树一次行 hover 就要 15ms，刚好错过 60Hz 的一帧预算。
   * 关掉后只重画实际变化的区域，同时视口内文字恢复窗口级 LCD 子像素平滑。皮肤被替换
   * （主题或 {@code -fx-skin} 变化）时会重新创建视口，所以监听 {@code skinProperty}
   * 再关一次。
   * </p>
   *
   * <p>
   * 这是框架级行为，面板应统一使用 {@link FScrollPane}；少数必须保留原生
   * {@code ScrollPane} 的地方（页签横向条、会话队列）显式调用本方法接入。
   * </p>
   *
   * @param scrollPane 目标滚动容器
   */
  public static void disableViewportCache(ScrollPane scrollPane) {
    Objects.requireNonNull(scrollPane, "scrollPane");
    scrollPane.skinProperty().addListener((obs, oldSkin, newSkin) -> applyUncachedViewport(scrollPane));
    applyUncachedViewport(scrollPane);
  }

  /** 把当前皮肤里的视口缓存关掉；皮肤还没创建时由监听器稍后补上。 */
  private static void applyUncachedViewport(ScrollPane scrollPane) {
    // 皮肤替换时旧视口可能尚未移除，lookupAll 保证新旧节点都命中。
    for (Node viewport : scrollPane.lookupAll(".viewport")) {
      viewport.setCache(false);
      viewport.setCacheHint(CacheHint.DEFAULT);
    }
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
   * 横向与纵向都按需显示滚动条（代码、diff 这类长行内容用）。
   *
   * <p>与 {@link #horizontalOnly()} / {@link #verticalOnly()} 的区别是不再隐藏任何方向的条：
   * 内容宽超出视口时出现横向条，高超出视口时出现纵向条。配合 {@code fitToWidth(false)}，
   * 内容保持自己的宽度，长行可以靠横向滚动完整看到，而不是被视口裁掉。</p>
   *
   * @return this
   */
  public FScrollPane bothDirections() {
    setHbarPolicy(ScrollBarPolicy.AS_NEEDED);
    setVbarPolicy(ScrollBarPolicy.AS_NEEDED);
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
