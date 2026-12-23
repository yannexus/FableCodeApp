package com.fablecode.ui.components;

import com.fableui.ui.components.FTabStrip;
import com.fableui.ui.layout.FFlex;
import java.util.function.Consumer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * 底部抽屉：200 高，头部是静态标签条 + 右侧工具区，下面一个内容槽，可折叠。
 *
 * <p>
 * 只给「抽屉怎么排」：标签选择与内容切换由调用方接
 * {@code drawer.tabStrip().selectedIdProperty()} 完成，框架不接管内容生命周期。
 * 头部标签用 {@link FTabStrip}（无关闭、无拖动），不是中央区页签 {@code FTabBar}。
 * </p>
 *
 * <pre>{@code
 * FDrawer drawer = new FDrawer();
 * drawer.addTab("activity", "活动");
 * drawer.addTab("todo", "待办");
 * drawer.setContent(activityList);
 * drawer.tabStrip().selectedIdProperty().addListener((obs, oldId, id) -> swapContent(id));
 * }</pre>
 */
public class FDrawer extends VBox {

  /** 抽屉默认高度（原型 {@code .drawer} 200）。 */
  private static final double DRAWER_HEIGHT = 200;

  /** 抽屉最小高度（原型 §3.2）。 */
  private static final double DRAWER_MIN_HEIGHT = 140;

  /** 抽屉组件硬上限；实际运行上限由 Workbench 的中央区顶部 10px 安全距离决定。 */
  private static final double DRAWER_MAX_HEIGHT = 1000;

  /** 头部高度（原型 {@code .drawer-head} 32）。 */
  private static final double HEAD_HEIGHT = 32;

  /** 展开过渡时长与滑动距离（只改 opacity / translateY，不逐帧触发布局重排）。 */
  private static final Duration REVEAL_DURATION = Duration.millis(150);
  private static final double REVEAL_SLIDE = 10;

  /** 当前展开过渡；收起或重复展开时取消。 */
  private ParallelTransition revealTransition;

  /** 头部标签条。 */
  private final FTabStrip tabStrip = new FTabStrip();

  /** 头部右侧工具组。 */
  private final HBox tools = new HBox(2);

  /** 内容槽。 */
  private final StackPane body = new StackPane();

  /** 是否折叠。 */
  private final BooleanProperty collapsed = new SimpleBooleanProperty(this, "collapsed", false);

  /**
   * 构造。
   */
  public FDrawer() {
    getStyleClass().add("f-drawer");
    // 高度按 min / pref / max 三档，默认 200。min 先取 200：
    // VBox 空间不足时会把最后一个子节点压到 min，min=140 会让抽屉一启动就贴到底；
    // 拖动时 setDrawerHeight 会把 min 跟着目标高度一起放下来（最低 140）。
    setMinHeight(DRAWER_HEIGHT);
    setPrefHeight(DRAWER_HEIGHT);
    setMaxHeight(DRAWER_MAX_HEIGHT);

    tools.getStyleClass().add("f-drawer-tools");
    tools.setAlignment(Pos.CENTER_RIGHT);

    FFlex head = FFlex.row().gap(1).align(FFlex.Align.CENTER);
    head.add(tabStrip, FFlex.spacer(), tools);
    head.getStyleClass().add("f-drawer-head");
    head.setMinHeight(HEAD_HEIGHT);
    head.setPrefHeight(HEAD_HEIGHT);
    head.setMaxHeight(HEAD_HEIGHT);

    body.getStyleClass().add("f-drawer-body");
    VBox.setVgrow(body, Priority.ALWAYS);

    getChildren().addAll(head, body);

    // 折叠只隐藏，不销毁内容：展开后滚动位置与选中项都保留。
    collapsed.addListener((obs, oldValue, value) -> {
      stopRevealAnimation();
      if (value) {
        setVisible(false);
        setManaged(false);
      } else {
        setVisible(true);
        setManaged(true);
        playRevealAnimation();
      }
    });
  }

  /**
   * 展开过渡：淡入 + 从下方轻微上滑。仅在有真实显示窗口时播放，避免离屏测试 / 首帧布局被改透明。
   */
  private void playRevealAnimation() {
    if (getScene() == null || getScene().getWindow() == null
        || !getScene().getWindow().isShowing()) {
      return;
    }
    setOpacity(0);
    setTranslateY(REVEAL_SLIDE);
    FadeTransition fade = new FadeTransition(REVEAL_DURATION, this);
    fade.setFromValue(0);
    fade.setToValue(1);
    fade.setInterpolator(Interpolator.EASE_OUT);
    TranslateTransition slide = new TranslateTransition(REVEAL_DURATION, this);
    slide.setFromY(REVEAL_SLIDE);
    slide.setToY(0);
    slide.setInterpolator(Interpolator.EASE_OUT);
    revealTransition = new ParallelTransition(fade, slide);
    revealTransition.setOnFinished(event -> {
      revealTransition = null;
      resetRevealTransform();
    });
    revealTransition.play();
  }

  /** 取消进行中的展开过渡并恢复最终状态。 */
  private void stopRevealAnimation() {
    if (revealTransition != null) {
      revealTransition.stop();
      revealTransition = null;
    }
    resetRevealTransform();
  }

  /** 清除过渡留下的透明度 / 位移。 */
  private void resetRevealTransform() {
    setOpacity(1);
    setTranslateY(0);
  }

  /**
   * 当前抽屉高度。
   *
   * @return 逻辑像素（未布局时取 pref）
   */
  public double drawerHeight() {
    return getPrefHeight() > 0 ? getPrefHeight() : DRAWER_HEIGHT;
  }

  /**
   * 设抽屉高度（按 min / max 与调用方给的上限钳制）。
   *
   * @param value 目标高度
   * @param max   动态上限（35%、消息区余量等）
   */
  public void setDrawerHeight(double value, double max) {
    double limit = Math.max(DRAWER_MIN_HEIGHT, Math.min(DRAWER_MAX_HEIGHT, max));
    double height = Math.max(DRAWER_MIN_HEIGHT, Math.min(limit, value));
    // min 必须跟着 pref 一起走：VBox 空间不足时会先把最后一个子节点压到 minHeight，
    // 只改 pref 的话抽屉会被压回 140，看起来就是「拉不动」。
    setMinHeight(height);
    setPrefHeight(height);
  }

  /**
   * 复位到默认高度。
   */
  public void resetDrawerHeight() {
    setMinHeight(DRAWER_HEIGHT);
    setPrefHeight(DRAWER_HEIGHT);
  }

  /**
   * 是否铺满父容器（最大化）：开启后由父 VBox 的全部剩余高度分配给自己，
   * 关闭后恢复固定高度上限，调用方再用 {@link #setDrawerHeight(double, double)} 还原原高度。
   *
   * @param filled true 表示铺满父容器
   */
  public void setFilled(boolean filled) {
    if (filled) {
      if (!getStyleClass().contains("maximized")) {
        getStyleClass().add("maximized");
      }
      setMinHeight(0);
      setMaxHeight(Double.MAX_VALUE);
      VBox.setVgrow(this, Priority.ALWAYS);
    } else {
      getStyleClass().remove("maximized");
      VBox.setVgrow(this, Priority.NEVER);
      setMaxHeight(DRAWER_MAX_HEIGHT);
    }
  }

  /**
   * 头部标签条（选择模型在这里）。
   *
   * @return 标签条
   */
  public FTabStrip tabStrip() {
    return tabStrip;
  }

  /**
   * 头部右侧工具组。
   *
   * @return 工具组
   */
  public HBox tools() {
    return tools;
  }

  /**
   * 内容槽。
   *
   * @return 内容容器
   */
  public StackPane body() {
    return body;
  }

  /**
   * 替换内容（null 表示清空）。
   *
   * @param node 内容节点
   */
  public void setContent(Node node) {
    body.getChildren().setAll(node == null ? new Node[0] : new Node[] {node});
  }

  /**
   * 往头部标签条加标签（等价于 {@code tabStrip().addTab(...)}）。
   *
   * @param id   标签 id
   * @param text 标签文字
   * @return 标签按钮
   */
  public Button addTab(String id, String text) {
    return tabStrip.addTab(id, text);
  }

  /**
   * 往头部标签条加带图标的标签。
   *
   * @param id   标签 id
   * @param text 标签文字
   * @param icon 前置图标
   * @return 标签按钮
   */
  public Button addTab(String id, String text, Node icon) {
    return tabStrip.addTab(id, text, icon);
  }

  /**
   * 设置标签选中回调。
   *
   * @param callback 回调
   */
  public void setOnTabSelected(Consumer<String> callback) {
    tabStrip.setOnTabSelected(callback);
  }

  /**
   * 是否折叠。
   *
   * @return true 表示已折叠
   */
  public boolean isCollapsed() {
    return collapsed.get();
  }

  /**
   * 设置折叠。
   *
   * @param value true 表示折叠
   */
  public void setCollapsed(boolean value) {
    collapsed.set(value);
  }

  /**
   * 折叠属性。
   *
   * @return 属性
   */
  public BooleanProperty collapsedProperty() {
    return collapsed;
  }
}
