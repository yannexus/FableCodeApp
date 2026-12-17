package com.fableui.ui.components;

import com.fableui.ui.theme.FxThemeColors;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;

/**
 * 浮层菜单 / 气泡容器：圆角 8、内边距 5、贴边自动翻转、点外部关闭、Esc 关闭。
 *
 * <p>
 * <b>它是场景内的浮层，不是窗口。</b>内容由调用方给（标题、菜单行、分隔线、任意节点都行），
 * 展开时把自己挂到锚点所在<b>窗口根节点</b>上（{@code StackPane}，不受父容器布局约束），
 * 收起再从根节点摘掉。这样没有第二个 OS 窗口，也就不存在「浮层窗口的透明边吃掉触发按钮点击」
 * 这类窗口层问题（旧实现用 {@code Popup} 时实测：窗口比卡片大 33px，底部透明区正好盖住芯片，
 * 真实鼠标点芯片完全收不到事件）。
 * </p>
 *
 * <p>
 * <b>「触发按钮 + 浮层」是一个组件</b>：用 {@link #attach(Node, Placement)} 把浮层绑到按钮上，
 * 展开方向（{@link Placement#ABOVE 正上方} / {@link Placement#BELOW 正下方}）在绑定时定下来，
 * 点一下展开、再点一下收起。调用点不再写 {@code setOnAction}、不再自己判断 {@code isShowing()}、
 * 也不再手写位置。
 * </p>
 *
 * <p>
 * 位置统一规则：卡片**左缘与锚点左缘对齐**，纵向离锚点 {@value #SHOW_GAP} 像素；
 * 首选方向放不下就翻到另一侧，再夹进窗口。因为是在场景内同步布局，位置一次算准，不需要「先估算再校正」。
 * </p>
 *
 * <pre>{@code
 * FPopover pop = new FPopover().width(240).group("composer");
 * pop.addTitle("切换到分支");
 * pop.addItem("main").checked(true);
 * pop.addSeparator();
 * pop.attach(branchButton, FPopover.Placement.BELOW);   // 点按钮展开 / 再点收起
 *
 * // 内容随状态变的浮层：每次展开前重建，组件负责其它一切
 * pop.onBeforeShow(this::rebuildItems);
 * }</pre>
 */
public class FPopover extends StackPane {

  /** 阴影半径。 */
  private static final double SHADOW_RADIUS = 24;

  /** 阴影 y 偏移。 */
  private static final double SHADOW_OFFSET_Y = 10;

  /** 浮层与锚点的间距。 */
  private static final double SHOW_GAP = 4;

  /** 与窗口边缘的最小距离（翻转 / 夹取时预留）。 */
  private static final double EDGE_MARGIN = 8;

  /** 最小宽度（保证快捷键 / 勾选有贴右空间）。 */
  private static final double MIN_WIDTH = 180;

  /** 自动宽度上限：标题行不参与撑宽，菜单行过长时截断而不是无限变宽。 */
  private static final double MAX_WIDTH = 360;

  /**
   * 展开方向。
   */
  public enum Placement {
    /** 锚点正下方、卡片左缘对齐（工具条 / 页签菜单 / 分支条 / 下拉选择器）。 */
    BELOW,
    /** 锚点正上方、卡片左缘对齐（输入器 Agent / 模型 / 权限三个芯片）。 */
    ABOVE
  }

  /** 同组浮层（同时只允许一个展开）的登记表。 */
  private static final java.util.Map<String, List<java.lang.ref.WeakReference<FPopover>>> GROUPS =
      new java.util.HashMap<>();

  /** 「当前行」的伪类：不靠真焦点（浮层拿焦点会让真实点击失效）。 */
  private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active-item");

  /**
   * 阴影底层。
   *
   * <p>
   * 阴影不能挂在卡片上：{@code DropShadow} 会把节点的<b>可命中区域</b>一起放大
   * （实测卡片 346 高、可命中区 379 高），多出来的 33px 正好盖住触发按钮——
   * 点击落在那里就被浮层吃掉，表现为「再点一次关不掉」。
   * 所以阴影单独铺一层、{@code mouseTransparent}，卡片本身不挂 effect。
   * </p>
   */
  private final Region shadowLayer = new Region();

  /** 菜单卡片。 */
  private final VBox card = new VBox();

  /** 内容列。 */
  private final VBox body = new VBox();

  /** 固定在顶部的标题区：不随列表滚动。 */
  private final VBox header = new VBox();

  /** 内容滚动层：超过窗口高度上限时只在浮层内部滚动。 */
  private final FScrollPane bodyScroll = new FScrollPane(body);

  /** 外部按下探测：要能从场景上摘下，必须存成字段（{@code this::x} 每次都是新对象）。 */
  private final EventHandler<MouseEvent> outsidePress = this::trackOutsidePress;

  /** 同伴浮层：按在它内部不算「按到外面」（列表浮层上再叠一行右键菜单时用）。 */
  private FPopover companion;

  /** 键盘导航（浮层不拿焦点，方向键 / Esc 挂在锚点场景上）。 */
  private final EventHandler<KeyEvent> sceneKeys = this::trackSceneKey;

  /** 当前高亮行（键盘导航用；{@code null} 表示没有）。 */
  private PopoverItem activeItem;

  /** 是否展开中。 */
  private boolean showing;

  /** 固定宽度（{@link #width(double)} 设置；&lt;=0 表示按菜单行自适应）。 */
  private double fixedWidth = -1;

  /** 本次展开实际使用的卡片宽度（自动模式下每次展开重算）。 */
  private double activeWidth = -1;

  /** 当前浮层的锚点（触发按钮）；收起后仍保留，用于识别「又按了同一个按钮」。 */
  private Node activeAnchor;

  /** 上一次「浮层开着时按在锚点上」是否留下了「这次点击想关闭」的意图。 */
  private boolean togglePending;

  /** 留下该意图的锚点。 */
  private Node toggleAnchor;

  /** 挂着按下探测的场景。 */
  private Scene pressScene;

  /**
   * 锚点位置变化的跟随监听。
   *
   * <p>
   * 浮层是场景内节点，位置是展开那一刻算出来的；锚点之后动了（窗口缩放、输入器长高把芯片顶上去、
   * 侧栏折叠）就会错位。挂这个监听跟住它 —— 原先用 {@code Popup} 时窗口坐标是死的，同样不跟，
   * 只是没人注意；现在浮层和锚点在同一场景里，不跟反而更显眼。
   * </p>
   */
  private final InvalidationListener followAnchor = obs -> followPlace();

  /** 承载层尺寸变化的跟随监听（窗口缩放后要重新夹取）。 */
  private final InvalidationListener followLayer = obs -> followPlace();

  /** 当前挂着的锚点变换属性（收起时摘掉监听）。 */
  private ReadOnlyObjectProperty<Transform> followedAnchor;

  /** 当前挂着的承载层。 */
  private Pane followedLayer;

  /** 绑定的触发节点；{@code null} 表示调用方自己调 {@code show / showAbove}。 */
  private Node trigger;

  /** 绑定的展开方向。 */
  private Placement placement = Placement.BELOW;

  /** 当前这次展开用的方向（{@link #place()} 用）。 */
  private Placement activePlacement = Placement.BELOW;

  /** 每次展开前重建内容的回调。 */
  private Runnable beforeShow;

  /** 互斥分组名。 */
  private String group;

  /** 触发器点击（{@code this::x} 每次都是新对象，摘监听必须用字段）。 */
  private final EventHandler<ActionEvent> triggerAction = this::onTriggerFired;

  /**
   * 构造。
   */
  public FPopover() {
    getStyleClass().add("f-popover-layer");
    // 自己不参与父容器布局、不拦截空白区点击：位置由 relocate 决定
    setManaged(false);
    setPickOnBounds(false);
    setVisible(false);

    card.getStyleClass().addAll("root", "f-popover");
    card.setFillWidth(true);
    // 不参与焦点：浮层一旦拿到焦点，Windows 会把随后发往主窗口的点击判给它，触发按钮就收不到点击
    card.setFocusTraversable(false);
    card.setMinWidth(MIN_WIDTH);
    card.setMaxHeight(Region.USE_PREF_SIZE);
    body.getStyleClass().add("f-popover-body");
    header.getStyleClass().add("f-popover-header");
    header.setFillWidth(true);
    bodyScroll.getStyleClass().add("f-popover-scroll");
    bodyScroll.setFitToWidth(true);
    bodyScroll.setFitToHeight(false);
    bodyScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    bodyScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
    bodyScroll.setFocusTraversable(false);
    bodyScroll.setMinHeight(0);
    bodyScroll.setMaxHeight(Region.USE_PREF_SIZE);
    // ScrollPane 默认给视口开 cache；缓存纹理是带透明的离屏图，Prism 在离屏图上
    // 不开 LCD 子像素平滑，菜单文字会退化成灰阶（看起来发虚）。浮层内容小、又全是文字，
    // 关掉这层缓存换取清晰度；皮肤被替换时重新关一次。
    bodyScroll.skinProperty().addListener((obs, old, skin) -> uncacheViewport());
    card.getChildren().addAll(header, bodyScroll);
    updateHeaderVisibility();
    shadowLayer.getStyleClass().add("f-popover-shadow");
    shadowLayer.setMouseTransparent(true);
    getChildren().addAll(shadowLayer, card);

    card.setOnKeyPressed(this::handleKey);
  }

  /**
   * 加标题行。
   *
   * @param text 标题
   * @return this
   */
  public FPopover addTitle(String text) {
    Label title = new Label(text == null ? "" : text);
    title.getStyleClass().add("f-popover-title");
    // 自动宽度只按菜单行算：标题超长时截断，不能反过来把卡片撑宽。
    title.setMinWidth(0);
    title.setMaxWidth(Double.MAX_VALUE);
    return addHeaderNode(title);
  }

  /**
   * 加带前置图标的标题行：图标与文字左对齐成组，图标在前、标题在后。
   *
   * @param text 标题
   * @param icon 前置图标（可为 null）
   * @return this
   */
  public FPopover addTitle(String text, Node icon) {
    HBox row = new HBox();
    row.getStyleClass().add("f-popover-title-row");
    row.setAlignment(Pos.CENTER_LEFT);
    row.setSpacing(6);
    if (icon != null) {
      row.getChildren().add(icon);
    }
    Label title = new Label(text == null ? "" : text);
    title.getStyleClass().add("f-popover-title");
    // 自动宽度只按菜单行算：标题超长时截断，不能反过来把卡片撑宽。
    title.setMinWidth(0);
    title.setMaxWidth(Double.MAX_VALUE);
    row.getChildren().add(title);
    HBox.setHgrow(title, Priority.ALWAYS);
    return addHeaderNode(row);
  }

  /**
   * 标题固定在卡片顶部。首个标题进 header；出现在列表中间的标题（如「Recent」）
   * 仍留在可滚动 body 里，保持原有顺序。
   *
   * @param node 标题节点
   * @return this
   */
  private FPopover addHeaderNode(Node node) {
    if (body.getChildren().isEmpty()) {
      header.getChildren().add(node);
      updateHeaderVisibility();
    } else {
      body.getChildren().add(node);
    }
    return this;
  }

  /** 标题区为空时整块隐藏，避免占一行高度。 */
  private void updateHeaderVisibility() {
    boolean visible = !header.getChildren().isEmpty();
    header.setVisible(visible);
    header.setManaged(visible);
  }

  /**
   * 关掉视口缓存。
   *
   * <p>
   * ScrollPane 的默认皮肤会给 {@code .viewport} 开 {@code cache}：整块内容先画进一张带透明的
   * 离屏纹理，再合成到窗口。Prism 在离屏纹理上不做 LCD 子像素平滑，菜单文字就退化成灰阶，
   * 在 125% / 150% 缩放下尤其明显（同一条文字在触发按钮上是清晰彩边、进了浮层就发虚）。
   * 浮层内容少、又几乎全是文字，这里直接把缓存关掉，让文字参与窗口级的子像素渲染。
   * </p>
   */
  private void uncacheViewport() {
    Node viewport = bodyScroll.lookup(".viewport");
    if (viewport != null) {
      viewport.setCache(false);
      viewport.setCacheHint(CacheHint.DEFAULT);
    }
  }

  /**
   * 加一条菜单行（返回行本身，便于链式设置图标 / 快捷键 / 勾选）。
   *
   * @param text 标签
   * @return 菜单行
   */
  public PopoverItem addItem(String text) {
    PopoverItem item = new PopoverItem(text);
    addItem(item);
    return item;
  }

  /**
   * 加一条带图标的菜单行。
   *
   * @param text 标签
   * @param icon 图标
   * @return 菜单行
   */
  public PopoverItem addItem(String text, Node icon) {
    PopoverItem item = new PopoverItem(text).icon(icon);
    addItem(item);
    return item;
  }

  /**
   * 加一条带动作的菜单行。
   *
   * @param text   标签
   * @param icon   图标（可为 null）
   * @param action 点击动作
   * @return 菜单行
   */
  public PopoverItem addItem(String text, Node icon, Runnable action) {
    PopoverItem item = new PopoverItem(text).icon(icon);
    if (action != null) {
      item.setOnAction(event -> action.run());
    }
    addItem(item);
    return item;
  }

  /**
   * 加一条已经建好的菜单行。点击后默认关闭浮层。
   *
   * @param item 菜单行
   * @return this
   */
  public FPopover addItem(PopoverItem item) {
    if (item == null) {
      return this;
    }
    item.addEventHandler(ActionEvent.ACTION, event -> hide());
    body.getChildren().add(item);
    return this;
  }

  /**
   * 加分隔线。
   *
   * @return this
   */
  public FPopover addSeparator() {
    Region separator = new Region();
    separator.getStyleClass().add("f-popover-separator");
    separator.setMinHeight(1);
    separator.setPrefHeight(1);
    separator.setMaxHeight(1);
    VBox.setMargin(separator, new javafx.geometry.Insets(5, 2, 5, 2));
    body.getChildren().add(separator);
    return this;
  }

  /**
   * 加任意节点（说明文字、KV 列表等）。
   *
   * @param node 节点
   * @return this
   */
  public FPopover addNode(Node node) {
    if (node != null) {
      body.getChildren().add(node);
    }
    return this;
  }

  /**
   * 用单个节点替换全部内容（不再按菜单行排版时用）。
   *
   * @param node 内容
   * @return this
   */
  public FPopover content(Node node) {
    body.getChildren().clear();
    header.getChildren().clear();
    updateHeaderVisibility();
    return addNode(node);
  }

  /**
   * 清空内容。
   *
   * @return this
   */
  public FPopover clear() {
    body.getChildren().clear();
    header.getChildren().clear();
    updateHeaderVisibility();
    // 旧的行已经从内容里移除，高亮指针必须一起清掉：否则键盘 Enter 会触发一条
    // 已经不在菜单里的行（输入建议逐键过滤时会踩到）。
    activeItem = null;
    return this;
  }

  /**
   * 内容列（调用方要动态增删时用）。
   *
   * @return 内容列
   */
  public VBox body() {
    return body;
  }

  /**
   * 当前菜单行（只读，按添加顺序）。
   *
   * @return 菜单行
   */
  public List<PopoverItem> items() {
    List<PopoverItem> items = new ArrayList<>();
    for (Node node : body.getChildren()) {
      if (node instanceof PopoverItem item) {
        items.add(item);
      }
    }
    return items;
  }

  /**
   * 设置固定宽度（例如选择器浮层跟触发器同宽）。
   *
   * @param width 宽度（&lt;=0 表示按菜单行自适应）
   * @return this
   */
  public FPopover width(double width) {
    if (width > 0) {
      fixedWidth = Math.max(MIN_WIDTH, width);
      card.setMinWidth(fixedWidth);
      card.setPrefWidth(fixedWidth);
      card.setMaxWidth(fixedWidth);
    } else {
      fixedWidth = -1;
      card.setMinWidth(MIN_WIDTH);
      card.setPrefWidth(Region.USE_COMPUTED_SIZE);
      card.setMaxWidth(Region.USE_PREF_SIZE);
    }
    return this;
  }

  /**
   * 把浮层绑到触发按钮：点一下展开、再点一下收起，位置按 {@code placement} 固定。
   *
   * <p>
   * 绑定之后<b>不要</b>再给同一个按钮 {@code setOnAction}——这里用的是
   * {@code addEventHandler(ActionEvent.ACTION)}，两者会各触发一次。
   * </p>
   *
   * @param trigger   触发节点（按钮 / 芯片）
   * @param placement 展开方向（{@code null} 按 {@link Placement#BELOW}）
   * @return this
   */
  public FPopover attach(Node trigger, Placement placement) {
    if (this.trigger != null) {
      this.trigger.removeEventHandler(ActionEvent.ACTION, triggerAction);
    }
    this.trigger = trigger;
    this.placement = placement == null ? Placement.BELOW : placement;
    if (trigger != null) {
      trigger.addEventHandler(ActionEvent.ACTION, triggerAction);
    }
    return this;
  }

  /**
   * 绑到触发按钮，默认向下展开。
   *
   * @param trigger 触发节点
   * @return this
   */
  public FPopover attach(Node trigger) {
    return attach(trigger, Placement.BELOW);
  }

  /**
   * 每次展开前重建内容（内容随外部状态变时用；组件在布局之前调用它）。
   *
   * @param action 回调（可为 null）
   * @return this
   */
  public FPopover onBeforeShow(Runnable action) {
    beforeShow = action;
    return this;
  }

  /**
   * 声明同伴浮层：从它内部按下时，本浮层不当作「按到外面」而收起。
   *
   * <p>用于「列表浮层上再叠一行右键菜单」：菜单是自己的浮层，按下它会落在本浮层的
   * 外部按下探测里，没这条声明就会出现「右键一下，列表先关了」。</p>
   *
   * @param other 同伴浮层（null 表示解除）
   * @return this
   */
  public FPopover companion(FPopover other) {
    companion = other == null || other == this ? null : other;
    return this;
  }

  /**
   * 加入互斥分组：同组内打开一个，其它自动收起。
   *
   * @param name 组名（null 表示退出分组）
   * @return this
   */
  public FPopover group(String name) {
    if (group != null) {
      List<java.lang.ref.WeakReference<FPopover>> list = GROUPS.get(group);
      if (list != null) {
        list.removeIf(ref -> ref.get() == null || ref.get() == this);
      }
    }
    group = name;
    if (name != null) {
      GROUPS.computeIfAbsent(name, key -> new ArrayList<>())
          .add(new java.lang.ref.WeakReference<>(this));
    }
    return this;
  }

  /**
   * 绑定的展开方向。
   *
   * @return 方向
   */
  public Placement placement() {
    return placement;
  }

  /**
   * 是否展开中。
   *
   * @return true 表示已展开
   */
  public boolean isShowing() {
    return showing;
  }

  /**
   * 触发器点击：展开 / 收起。
   *
   * @param event 动作事件
   */
  private void onTriggerFired(ActionEvent event) {
    toggle();
  }

  /**
   * 按绑定的方向在触发节点上切换（没有绑定触发节点时什么都不做）。
   */
  public void toggle() {
    Node anchor = trigger;
    if (anchor == null) {
      return;
    }
    if (showing) {
      hide();
      return;
    }
    open(anchor, placement);
  }

  /**
   * 在锚点处按指定方向展开；已展开时改为收起。
   *
   * @param anchor    锚点节点
   * @param placement 展开方向（null 按 {@link Placement#BELOW}）
   */
  public void open(Node anchor, Placement placement) {
    open(anchor, placement, true);
  }

  /**
   * 按指定方向展开，并声明是否把「上次按在锚点上」当作关闭意图。
   *
   * <p>按钮触发的菜单需要后者（点按钮展开、再点按钮收起）；输入建议由文本变化驱动，
   * 用户点进输入框只是为了定位光标，不应被当成「关掉菜单」而吞掉下一次展开。</p>
   *
   * @param anchor                锚点节点
   * @param placement             展开方向（null 按 {@link Placement#BELOW}）
   * @param toggleOnAnchorPress   false 表示忽略锚点上的上次按下
   */
  public void open(Node anchor, Placement placement, boolean toggleOnAnchorPress) {
    if (anchor == null || anchor.getScene() == null) {
      return;
    }
    if (showing) {
      hide();
      return;
    }
    if (toggleOnAnchorPress && consumeTogglePress(anchor)) {
      return;
    }
    Pane layer = layerOf(anchor);
    if (layer == null) {
      return;
    }
    closeSiblings();
    if (beforeShow != null) {
      beforeShow.run();
    }
    prepare(anchor.getScene());
    activeAnchor = anchor;
    activePlacement = placement == null ? Placement.BELOW : placement;
    if (getParent() != layer) {
      detach();
      layer.getChildren().add(this);
    }
    toFront();
    showing = true;
    setVisible(true);
    // 场景内先量尺寸再定位；文本排版要等一次布局才定稿（实测首帧高度会差 28px），
    // 所以下一帧按定稿尺寸再摆一次，用户看不到这一帧（都在同一次脉冲里完成）。
    applyCss();
    activeWidth = -1;
    applyWidth(layer);
    layout();
    place();
    startFollow(anchor, layer);
    Platform.runLater(() -> {
      if (showing && activeAnchor == anchor) {
        applyCss();
        activeWidth = -1;
        applyWidth(layer);
        layout();
        place();
        scrollToChecked();
      }
    });
    // 展开时不预选第一行：原型只有键盘导航才出现 .is-active，鼠标未悬停时菜单应保持干净。
  }

  /**
   * 收起浮层（从窗口根节点上摘掉）。
   */
  public void hide() {
    if (!showing) {
      return;
    }
    showing = false;
    setVisible(false);
    stopFollow();
    detach();
  }

  /**
   * 内容变化后按当前锚点重新量高并定位（保持展开）。
   *
   * <p>{@link #open(Node, Placement)} 在已经展开时是收起语义，不能逐键调用。
   * 输入建议这类「展开期间过滤条件不断变化」的浮层先改内容，再调本方法重排即可，
   * 不用关掉重开，也就不会闪一下。</p>
   */
  public void refreshLayout() {
    if (!showing || !(getParent() instanceof Pane layer)) {
      return;
    }
    applyCss();
    activeWidth = -1;
    applyWidth(layer);
    layout();
    place();
  }

  /**
   * 永久释放：解除场景过滤器、触发按钮与分组登记。
   *
   * <p>收起只停跟随，场景过滤器仍常驻以完成「再次点击关闭」；宿主销毁时必须调用本方法，
   * 否则 Scene → handler → popover → trigger → 宿主 的强引用链会留住整棵会话树。</p>
   */
  public void dispose() {
    hide();
    if (pressScene != null) {
      pressScene.removeEventFilter(MouseEvent.MOUSE_PRESSED, outsidePress);
      pressScene.removeEventFilter(KeyEvent.KEY_PRESSED, sceneKeys);
      pressScene = null;
    }
    if (trigger != null) {
      trigger.removeEventHandler(ActionEvent.ACTION, triggerAction);
      trigger = null;
    }
    group(null);
    companion = null;
    activeAnchor = null;
    toggleAnchor = null;
    togglePending = false;
    activeItem = null;
    beforeShow = null;
  }

  /**
   * 从父容器上摘掉自己。
   */
  private void detach() {
    if (getParent() instanceof Pane pane) {
      pane.getChildren().remove(this);
    }
  }

  /**
   * 挂上「跟着锚点走」的监听。
   *
   * @param anchor 锚点
   * @param layer  承载层
   */
  private void startFollow(Node anchor, Pane layer) {
    stopFollow();
    followedAnchor = anchor.localToSceneTransformProperty();
    followedAnchor.addListener(followAnchor);
    followedLayer = layer;
    layer.layoutBoundsProperty().addListener(followLayer);
  }

  /**
   * 摘掉跟随监听。
   */
  private void stopFollow() {
    if (followedAnchor != null) {
      followedAnchor.removeListener(followAnchor);
      followedAnchor = null;
    }
    if (followedLayer != null) {
      followedLayer.layoutBoundsProperty().removeListener(followLayer);
      followedLayer = null;
    }
  }

  /**
   * 跟随重摆（只在展开态、且锚点还在时生效）。
   */
  private void followPlace() {
    if (showing && activeAnchor != null && activeAnchor.getScene() != null) {
      if (getParent() instanceof Pane layer) {
        applyWidth(layer);
      }
      place();
    }
  }

  /**
   * 找承载浮层的层：优先用场景根（{@link Pane}），否则退到锚点最近的 {@link Pane} 祖先。
   *
   * @param anchor 锚点
   * @return 承载层（找不到返回 null）
   */
  private static Pane layerOf(Node anchor) {
    Scene scene = anchor.getScene();
    if (scene == null) {
      return null;
    }
    Parent root = scene.getRoot();
    if (root instanceof Pane pane) {
      return pane;
    }
    Node cursor = anchor;
    while (cursor != null) {
      if (cursor.getParent() instanceof Pane pane) {
        return pane;
      }
      cursor = cursor.getParent();
    }
    return null;
  }

  /**
   * 按锚点位置与展开方向摆放自己，并夹进承载层范围。
   *
   * <p>卡片高度先按内容量测，再压到当前方向可用空间；
   * 只有内容确实超出窗口空间时才交给内部滚动层，并翻到空间更大的一侧。</p>
   */
  private void place() {
    if (!(getParent() instanceof Pane layer) || activeAnchor == null) {
      return;
    }
    Bounds inLayer = layer.sceneToLocal(
        activeAnchor.localToScene(activeAnchor.getBoundsInLocal()));
    double width = activeWidth > 0 ? activeWidth : Math.max(MIN_WIDTH, card.prefWidth(-1));
    double layerWidth = layer.getWidth();
    double layerHeight = layer.getHeight();
    if (layerWidth <= 0 || layerHeight <= 0) {
      return;
    }

    double aboveSpace = Math.max(0, inLayer.getMinY() - SHOW_GAP - EDGE_MARGIN);
    double belowSpace = Math.max(0, layerHeight - inLayer.getMaxY() - SHOW_GAP - EDGE_MARGIN);
    double natural = naturalHeight(width);
    boolean above = activePlacement == Placement.ABOVE;
    // 首选方向装不下时翻到空间更大的一侧；两侧都装不下也选更大的一侧再夹高度。
    if (above && natural > aboveSpace && belowSpace > aboveSpace) {
      above = false;
    } else if (!above && natural > belowSpace && aboveSpace > belowSpace) {
      above = true;
    }
    double available = above ? aboveSpace : belowSpace;
    double cap = available > 0 ? available : Math.max(0, layerHeight - 2 * EDGE_MARGIN);
    applySize(width, natural, cap);

    double height = getHeight() > 0 ? getHeight() : card.getHeight();
    double x = inLayer.getMinX();
    if (x + width + EDGE_MARGIN > layerWidth) {
      // 靠近右缘时改为右缘对齐锚点：硬夹到窗口边会让浮层和芯片脱节。
      x = inLayer.getMaxX() - width;
    }
    x = clamp(x, EDGE_MARGIN, layerWidth - width - EDGE_MARGIN);
    double y = above
        ? inLayer.getMinY() - SHOW_GAP - height
        : inLayer.getMaxY() + SHOW_GAP;
    y = clamp(y, EDGE_MARGIN, layerHeight - height - EDGE_MARGIN);
    relocate(x, y);
  }

  /**
   * 量测内容自然高度。
   *
   * <p>不能直接量 {@code card.prefHeight}：卡片里是 {@link ScrollPane}，它向内容要 pref 高度时
   * 不传宽度，带换行的说明文字会被按单行计算，短菜单也会因此多出一条滚动条。这里直接按
   * 实际内容宽度量 header 与 body。</p>
   *
   * @param width 卡片宽度
   * @return 未夹取前的卡片高度
   */
  private double naturalHeight(double width) {
    double innerWidth = contentWidth(width);
    double bodyHeight = body.prefHeight(Math.max(0,
        innerWidth - bodyScroll.snappedLeftInset() - bodyScroll.snappedRightInset()));
    return chromeHeight(innerWidth) + bodyHeight;
  }

  /** 卡片除 body 之外的高度：边框 / 内边距 / 固定标题 / 滚动容器内边距。 */
  private double chromeHeight(double contentWidth) {
    double headerHeight = header.isManaged() ? header.prefHeight(contentWidth) : 0;
    return card.snappedTopInset() + card.snappedBottomInset()
        + bodyScroll.snappedTopInset() + bodyScroll.snappedBottomInset()
        + headerHeight;
  }

  /** 卡片内容区宽度（去掉边框与内边距）。 */
  private double contentWidth(double width) {
    return Math.max(0, width - card.snappedLeftInset() - card.snappedRightInset());
  }

  /**
   * 按上限设置卡片高度；超出部分由 {@link #bodyScroll} 承担。
   *
   * @param width   卡片宽度
   * @param natural 内容自然高度
   * @param cap     高度上限
   */
  private void applySize(double width, double natural, double cap) {
    double innerWidth = contentWidth(width);
    double chrome = chromeHeight(innerWidth);
    boolean overflow = natural > cap + 0.5;
    // 不溢出时直接禁掉纵向滚动条：避免字体 / DPI 取整导致视口比内容少 1px 就冒出滚动条。
    bodyScroll.setVbarPolicy(overflow ? ScrollPane.ScrollBarPolicy.AS_NEEDED
        : ScrollPane.ScrollBarPolicy.NEVER);
    double bodyHeight;
    if (overflow) {
      bodyHeight = Math.max(0, cap - chrome);
    } else {
      // 短内容显式给 1px 余量：避免布局取整让视口比正文少 1px。
      bodyHeight = Math.max(0, Math.ceil(natural - chrome)) + 1;
    }
    bodyScroll.setMinHeight(bodyHeight);
    bodyScroll.setPrefHeight(bodyHeight);
    bodyScroll.setMaxHeight(bodyHeight);
    // 卡片回到按内容自适应：高度由 header + 滚动层显式尺寸决定。
    card.setMinHeight(Region.USE_COMPUTED_SIZE);
    card.setPrefHeight(Region.USE_COMPUTED_SIZE);
    card.setMaxHeight(Region.USE_PREF_SIZE);
    // FPopover 是 StackPane：卡片尺寸确定后重新布局，才能拿到最终高度与滚动视口。
    autosize();
    layout();
  }

  /**
   * 自动宽度：只按菜单行（body）量，标题行不参与；上限 {@value #MAX_WIDTH} 与承载层可用宽度。
   *
   * @param layer 承载层（可为 null）
   * @return 卡片宽度
   */
  private double resolveWidth(Pane layer) {
    if (fixedWidth > 0) {
      return fixedWidth;
    }
    double chrome = card.snappedLeftInset() + card.snappedRightInset()
        + bodyScroll.snappedLeftInset() + bodyScroll.snappedRightInset();
    double natural = Math.max(0, body.prefWidth(-1)) + chrome;
    double max = MAX_WIDTH;
    if (layer != null && layer.getWidth() > 0) {
      max = Math.min(max, Math.max(MIN_WIDTH, layer.getWidth() - 2 * EDGE_MARGIN));
    }
    return Math.max(MIN_WIDTH, Math.min(natural, max));
  }

  /**
   * 把本次展开宽度落到卡片；自动模式下只在宽度变化时重新布局。
   *
   * @param layer 承载层
   */
  private void applyWidth(Pane layer) {
    double width = resolveWidth(layer);
    if (fixedWidth > 0) {
      activeWidth = width;
      return;
    }
    if (Math.abs(width - activeWidth) < 0.5) {
      return;
    }
    activeWidth = width;
    card.setMinWidth(width);
    card.setPrefWidth(width);
    card.setMaxWidth(width);
    autosize();
    layout();
  }

  /** 数值夹取；上限小于下限时返回下限（窗口过窄的极端情况）。 */
  private static double clamp(double value, double min, double max) {
    return max < min ? min : Math.max(min, Math.min(value, max));
  }

  /**
   * 展开后把当前勾选行滚进视口；没有勾选行时保持顶部。
   */
  private void scrollToChecked() {
    PopoverItem checked = null;
    for (PopoverItem item : items()) {
      if (item.isChecked()) {
        checked = item;
        break;
      }
    }
    if (checked != null) {
      ensureVisible(checked);
    }
  }

  /**
   * 让指定行出现在滚动视口内（键盘导航与展开定位共用）。
   *
   * @param item 目标行
   */
  private void ensureVisible(PopoverItem item) {
    Bounds viewport = bodyScroll.getViewportBounds();
    double viewHeight = viewport.getHeight();
    double contentHeight = body.getBoundsInLocal().getHeight();
    if (viewHeight <= 0 || contentHeight <= viewHeight) {
      return;
    }
    Bounds bounds = item.getBoundsInParent();
    double span = contentHeight - viewHeight;
    double top = bodyScroll.getVvalue() * span;
    double bottom = top + viewHeight;
    if (bounds.getMinY() < top) {
      bodyScroll.setVvalue(bounds.getMinY() / span);
    } else if (bounds.getMaxY() > bottom) {
      bodyScroll.setVvalue((bounds.getMaxY() - viewHeight) / span);
    }
  }

  /**
   * 收起同组的其它浮层。
   */
  private void closeSiblings() {
    if (group == null) {
      return;
    }
    List<java.lang.ref.WeakReference<FPopover>> list = GROUPS.get(group);
    if (list == null) {
      return;
    }
    list.removeIf(ref -> ref.get() == null || ref.get() == this);
    for (java.lang.ref.WeakReference<FPopover> ref : List.copyOf(list)) {
      FPopover other = ref.get();
      if (other != null && other.isShowing()) {
        other.hide();
      }
    }
  }

  /**
   * 贴在锚点下方显示（{@link Placement#BELOW} 的便捷写法）；已展开时改为关闭。
   *
   * @param anchor 锚点节点
   */
  public void show(Node anchor) {
    open(anchor, Placement.BELOW);
  }

  /**
   * 贴在锚点正上方显示（{@link Placement#ABOVE} 的便捷写法）；已展开时改为关闭。
   *
   * @param anchor 锚点节点
   */
  public void showAbove(Node anchor) {
    open(anchor, Placement.ABOVE);
  }

  /**
   * 在屏幕坐标处显示（右键菜单用）。
   *
   * @param anchor  锚点节点（用来拿场景与承载层）
   * @param screenX 屏幕 x
   * @param screenY 屏幕 y
   */
  public void showAt(Node anchor, double screenX, double screenY) {
    if (anchor == null || anchor.getScene() == null) {
      return;
    }
    Pane layer = layerOf(anchor);
    if (layer == null) {
      return;
    }
    prepare(anchor.getScene());
    activeAnchor = anchor;
    if (getParent() != layer) {
      detach();
      layer.getChildren().add(this);
    }
    toFront();
    showing = true;
    setVisible(true);
    applyCss();
    activeWidth = -1;
    applyWidth(layer);
    double width = activeWidth > 0 ? activeWidth : Math.max(MIN_WIDTH, card.prefWidth(-1));
    double natural = naturalHeight(width);
    applySize(width, natural, Math.max(0, layer.getHeight() - 2 * EDGE_MARGIN));
    Point2D point = layer.screenToLocal(screenX, screenY);
    if (point == null) {
      // 无窗口场景（离屏测试）拿不到屏幕坐标：保持浮层不可见，调用方仍可检查内容。
      return;
    }
    double height = getHeight() > 0 ? getHeight() : card.getHeight();
    double x = clamp(point.getX(), EDGE_MARGIN, layer.getWidth() - width - EDGE_MARGIN);
    double y = clamp(point.getY(), EDGE_MARGIN, layer.getHeight() - height - EDGE_MARGIN);
    relocate(x, y);
  }

  /**
   * 取菜单卡片（测试 / 高级样式用）。
   *
   * @return 卡片
   */
  public VBox card() {
    return card;
  }

  /**
   * 可用菜单行（未禁用、可见）。
   *
   * @return 菜单行
   */
  private List<PopoverItem> enabledItems() {
    List<PopoverItem> enabled = new ArrayList<>();
    for (PopoverItem item : items()) {
      if (!item.isDisabled() && item.isVisible()) {
        enabled.add(item);
      }
    }
    return enabled;
  }

  /**
   * 设置当前高亮行（只有一个）。
   *
   * @param target 目标行（null 表示都不高亮）
   */
  private void setActiveItem(PopoverItem target) {
    for (PopoverItem item : items()) {
      item.pseudoClassStateChanged(ACTIVE, item == target);
    }
    activeItem = target;
    if (target != null) {
      ensureVisible(target);
    }
  }

  /**
   * 自己接管「点外部关闭」。
   *
   * <p>
   * 浮层是场景内节点，所以外部点击就是一个普通的场景事件：这里负责收起，并记下
   * 「这一下按的是不是当前浮层的锚点」。触发按钮的 action 随后到达，由
   * {@link #consumeTogglePress(Node)} 决定「就这样关着，还是重新打开」。
   * </p>
   *
   * <p>
   * 这里不消费事件：触发按钮要照常拿到这次点击。
   * </p>
   *
   * @param event 鼠标按下事件
   */
  private void trackOutsidePress(MouseEvent event) {
    if (!showing) {
      // 浮层没开：这次按下与「关闭」无关，顺手清掉上一次交互可能留下的标记
      clearToggle();
      return;
    }
    if (isWithin(event.getTarget(), this)) {
      // 按在浮层自己身上：不收起（菜单行的 action 自己关）
      return;
    }
    if (companion != null && companion.isShowing() && isWithin(event.getTarget(), companion)) {
      // 按在同伴浮层里（例如列表浮层上叠出来的行右键菜单）：算「还在本浮层里」，不收起。
      return;
    }
    Node anchor = activeAnchor;
    boolean onAnchor = isWithin(event.getTarget(), anchor);
    togglePending = onAnchor;
    toggleAnchor = onAnchor ? anchor : null;
    // 收起浮层：语义与窗口 popup 的 autoHide 一致，只是时机由我们掌握（按下即收）
    hide();
  }

  /**
   * 清掉「这次点击想关闭」的标记。
   */
  private void clearToggle() {
    togglePending = false;
    toggleAnchor = null;
  }

  /**
   * 判断「这次 show 其实是点击触发按钮想关闭」，并消费掉这次标记。
   *
   * <p>
   * 判定条件只有一条：刚才那一下按在<b>当前浮层的同一个锚点</b>上。
   * 记录一经读取立即清空——否则「关掉后马上再点开」会被上一次的记录吞掉；
   * 浮层没开时的任何按下也会清空它。
   * </p>
   *
   * @param anchor 触发按钮
   * @return true 表示这次点击应当视为「关闭」，不要再展开
   */
  private boolean consumeTogglePress(Node anchor) {
    boolean pending = togglePending;
    Node recorded = toggleAnchor;
    clearToggle();
    return pending && recorded != null && recorded == anchor;
  }

  /**
   * 判断事件目标是某个节点的自己或后代。
   *
   * @param target   事件目标
   * @param ancestor 祖先节点
   * @return true 表示命中
   */
  private static boolean isWithin(Object target, Node ancestor) {
    if (ancestor == null || !(target instanceof Node node)) {
      return false;
    }
    Node cursor = node;
    while (cursor != null) {
      if (cursor == ancestor) {
        return true;
      }
      cursor = cursor.getParent();
    }
    return false;
  }

  /**
   * 在锚点场景上挂按下 / 键盘探测（常驻：浮层收起后仍要能清掉残留标记）。
   *
   * @param scene 锚点场景
   */
  private void startTracking(Scene scene) {
    if (scene == null || scene == pressScene) {
      return;
    }
    if (pressScene != null) {
      pressScene.removeEventFilter(MouseEvent.MOUSE_PRESSED, outsidePress);
      pressScene.removeEventFilter(KeyEvent.KEY_PRESSED, sceneKeys);
    }
    scene.addEventFilter(MouseEvent.MOUSE_PRESSED, outsidePress);
    scene.addEventFilter(KeyEvent.KEY_PRESSED, sceneKeys);
    pressScene = scene;
  }

  /**
   * 准备阴影与场景监听（样式表随场景继承，不需要再复制）。
   *
   * @param scene 锚点场景
   */
  private void prepare(Scene scene) {
    DropShadow shadow = new DropShadow();
    shadow.setRadius(SHADOW_RADIUS);
    shadow.setOffsetY(SHADOW_OFFSET_Y);
    shadow.setColor(FxThemeColors.color(scene, "-fx-fableui-drag-shadow", Color.TRANSPARENT));
    shadowLayer.setEffect(shadow);
    startTracking(scene);
    uncacheViewport();
  }

  /**
   * 锚点场景上的键盘事件（浮层不拿焦点，所以键盘走这里）。
   *
   * @param event 键盘事件
   */
  private void trackSceneKey(KeyEvent event) {
    if (!showing) {
      return;
    }
    handleKey(event);
  }

  /**
   * 键盘导航：上下 / Home / End / Enter / 空格 / Esc。
   *
   * @param event 键盘事件
   */
  private void handleKey(KeyEvent event) {
    KeyCode code = event.getCode();
    if (code == KeyCode.ESCAPE) {
      hide();
      event.consume();
      return;
    }
    // 带修饰键的 Enter（如输入器的 Ctrl+Enter 发送）不属于菜单导航：让它继续传给宿主，
    // 否则菜单里恰好高亮着一行时，发送快捷键会变成「选中这一行」。
    if (event.isControlDown() || event.isMetaDown() || event.isAltDown() || event.isShortcutDown()) {
      return;
    }
    List<PopoverItem> enabled = enabledItems();
    if (enabled.isEmpty()) {
      return;
    }
    if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
      if (activeItem != null && !activeItem.isDisabled()) {
        activeItem.fire();
        event.consume();
      }
      return;
    }
    if (code != KeyCode.UP && code != KeyCode.DOWN && code != KeyCode.HOME
        && code != KeyCode.END) {
      return;
    }
    int current = enabled.indexOf(activeItem);
    int next;
    if (code == KeyCode.HOME) {
      next = 0;
    } else if (code == KeyCode.END) {
      next = enabled.size() - 1;
    } else if (code == KeyCode.UP) {
      next = current <= 0 ? enabled.size() - 1 : current - 1;
    } else {
      next = current < 0 || current >= enabled.size() - 1 ? 0 : current + 1;
    }
    setActiveItem(enabled.get(next));
    event.consume();
  }
}
