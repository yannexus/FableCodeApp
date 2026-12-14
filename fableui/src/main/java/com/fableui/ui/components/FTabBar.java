package com.fableui.ui.components;

import com.fableui.ui.core.FxStrings;
import com.fableui.ui.theme.FxThemeColors;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.effect.BlurType;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;

/**
 * 中央区文档页签栏：会话 / 文件 / 设置共用一条，页签可关闭、可溢出滚动。
 *
 * <p>
 * <b>只提供选择模型，不提供内容容器</b>：页签的 id 由调用方映射到自己的内容节点
 * （通常用 {@code StackPane} + {@code selectedIdProperty()} 切换）。框架不接管内容懒加载、
 * 销毁、会话保活这些生命周期。
 * </p>
 *
 * <p>
 * 行为与原型一致：同 id 复用、关闭当前页签选右邻（无右选左）、中键关闭、右键菜单回调、
 * 溢出横向滚动、激活页签自动滚入可视区、{@code ←/→} 循环切换。页签栏本身常驻，
 * 关掉最后一个页签后只剩空栏，不隐藏。
 * </p>
 *
 * <pre>{@code
 * FTabBar bar = new FTabBar();
 * bar.addTab(FTabItem.of("ses-1", "Refactor cancel flow"));
 * bar.selectedIdProperty().addListener((obs, old, id) -> showPane(id));
 * }</pre>
 */
public final class FTabBar extends Region {

  /** 页签激活伪类。 */
  private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");

  /**
   * 拍快照用的「干净版」伪类：去掉顶部激活蓝线与右侧分隔线。
   *
   * <p>
   * 这两条都是「属于页签栏位置」的装饰（蓝线表示当前激活、分隔线表示相邻关系），
   * 不该跟着被拿起来的东西一起飞；拍完立刻复原，用户看不到这一帧。
   * </p>
   */
  private static final PseudoClass GHOST_SOURCE = PseudoClass.getPseudoClass("ghost-source");

  /**
   * 页签按下伪类；只由页签自己的按压分支点亮，不再走通用的 {@code f-row} 行反馈。
   *
   * <p>
   * 刻意不用 JavaFX 内置的 {@code :pressed}：{@link javafx.scene.Node} 在每次鼠标按下时会从事件
   * target 逐级向上把 {@code pressed} 置位，且发生在事件派发之前、{@code consume()} 拦不住。
   * 于是按关闭按钮时页签也会进入 {@code :pressed}，整枚页签被刷成 sunken。改用自定义伪类后，
   * 只有走「页签正文按压」分支才点亮；关闭按钮保留自己的 {@code :pressed} 反馈。
   * </p>
   */
  private static final PseudoClass TAB_PRESSED = PseudoClass.getPseudoClass("tab-pressed");

  /** 关闭按钮命中区在 18px 视觉盒外额外留的容差（像素）。 */
  private static final double CLOSE_HIT_SLOP = 4;

  /** 页签栏高度。 */
  private static final double HEIGHT = 36;

  /** 页签最小 / 最大宽度。 */
  private static final double MIN_TAB_WIDTH = 104;

  /** 页签最大宽度。 */
  private static final double MAX_TAB_WIDTH = 220;

  /** 拖动阈值：按下后横向移动超过这个距离才算拖动，避免点击被当成拖动。 */
  private static final double DRAG_THRESHOLD = 4;

  /** 指针离页签栏左右边缘多近开始自动滚动。 */
  private static final double AUTO_SCROLL_EDGE = 24;

  /** 每次拖动事件推进的滚动量（0~1 的 hvalue 比例）。 */
  private static final double AUTO_SCROLL_STEP = 0.04;

  /** 溢出翻页箭头的宽度。 */
  private static final double OVERFLOW_BUTTON_WIDTH = 26;

  /** 点一次箭头翻过的视口比例。 */
  private static final double OVERFLOW_PAGE_RATIO = 0.85;

  /** 页签横向滚动容器。 */
  private final ScrollPane scroll = new ScrollPane();

  /** 页签条。 */
  private final HBox strip = new HBox();

  /** 右侧工具区（更多 / 新建等，由调用方填）。 */
  private final HBox tools = new HBox();

  /** 左侧「还有被裁掉的页签」翻页箭头（只在 overflow 且未滚到最左时显示）。 */
  private final FButton overflowLeft =
      overflowButton(IconPaths.create(12, "f-tab-overflow-icon",
          new double[] {15, 6, 9, 12, 15, 18}), FxStrings.Keys.SCROLL_TABS_LEFT);

  /** 右侧翻页箭头（只在 overflow 且未滚到最右时显示）。 */
  private final FButton overflowRight =
      overflowButton(IconPaths.create(12, "f-tab-overflow-icon",
          new double[] {9, 6, 15, 12, 9, 18}), FxStrings.Keys.SCROLL_TABS_RIGHT);

  /** 页签项（按打开顺序）。 */
  private final List<FTabItem> items = new ArrayList<>();

  /** id → 页签项。 */
  private final Map<String, FTabItem> itemsById = new HashMap<>();

  /** id → 视图。 */
  private final Map<String, TabView> views = new HashMap<>();

  /** 当前选中的 id（无页签时为 null）。 */
  private final ReadOnlyObjectWrapper<String> selectedId =
      new ReadOnlyObjectWrapper<>(this, "selectedId");

  /** 是否没有页签：宿主据此隐藏整条页签栏（原型无页签时不留 36px 空栏）。 */
  private final ReadOnlyBooleanWrapper empty =
      new ReadOnlyBooleanWrapper(this, "empty", true);

  /** 关闭前询问（返回 false 可阻止关闭，用于未保存文件确认）。 */
  private Function<FTabItem, Boolean> closeRequested = item -> true;

  /** 页签右键菜单回调（M4 接 FPopover）。 */
  private BiConsumer<FTabItem, ContextMenuEvent> menuRequested;

  /** 关闭图标工厂（必须每次返回新节点；页签可能很多）。 */
  private Supplier<Node> closeIconFactory = FTabBar::defaultCloseIcon;

  /** 正在拖动的页签 id；null 表示没有拖动。 */
  private String dragTabId;

  /** 拖动起点（场景 X），用来判断是否越过阈值。 */
  private double dragStartSceneX;

  /** 按下点相对被拖页签左边缘的偏移，悬浮影靠它对齐指针。 */
  private double dragGrabOffset;

  /** 是否已越过阈值（真正进入了拖动）。 */
  private boolean dragActive;

  /** 按下时被拖页签在子节点里的下标（Esc 取消时回到这里）。 */
  private int dragOriginIndex;

  /** 拖动时的落点占位块（其它页签在它两侧自动合拢/让开）。 */
  private Region dragPlaceholder;

  /** 悬浮拖影（跟随指针的「拿起来」的页签快照）；没拖动时为 null。 */
  private Region dragGhost;

  /** 场景级拖动过滤器（挂在 Scene 上，页签重排不会打断手势）。 */
  private EventHandler<MouseEvent> dragFilter;

  /** 场景级松开过滤器。 */
  private EventHandler<MouseEvent> dragReleaseFilter;

  /** 场景级 Esc 取消过滤器。 */
  private EventHandler<KeyEvent> dragCancelFilter;

  /** 场景级「鼠标只是移动」过滤器：兜底收尾（松开发生在窗口外时收不到 MOUSE_RELEASED）。 */
  private EventHandler<MouseEvent> dragStrayMoveFilter;

  /** 过滤器是否已挂上（避免重复注册）。 */
  private boolean dragFiltersInstalled;

  public FTabBar() {
    getStyleClass().add("f-tab-bar");
    setMinHeight(HEIGHT);
    setPrefHeight(HEIGHT);
    setMaxHeight(HEIGHT);
    setFocusTraversable(true);

    strip.getStyleClass().add("f-tab-bar-strip");
    strip.setAlignment(Pos.CENTER_LEFT);
    strip.setFillHeight(true);

    scroll.setContent(strip);
    scroll.setFitToHeight(true);
    scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    scroll.setPannable(false);
    scroll.setFocusTraversable(false);
    scroll.getStyleClass().add("f-tab-bar-scroll");
    // 页签悬停 / 选中只改页签自身，不应让整条横向视口的缓存失效。
    FScrollPane.disableViewportCache(scroll);

    tools.getStyleClass().add("f-tab-bar-tools");
    tools.setAlignment(Pos.CENTER);
    tools.setSpacing(2);
    tools.setPadding(new Insets(0, 6, 0, 6));
    tools.getChildren().addListener((ListChangeListener<Node>) change -> updateToolsEmpty());
    updateToolsEmpty();

    overflowLeft.getStyleClass().add("f-tab-overflow-left");
    overflowRight.getStyleClass().add("f-tab-overflow-right");
    overflowLeft.setOnAction(event -> scrollBy(-OVERFLOW_PAGE_RATIO));
    overflowRight.setOnAction(event -> scrollBy(OVERFLOW_PAGE_RATIO));
    setOverflowShown(overflowLeft, false);
    setOverflowShown(overflowRight, false);

    getChildren().addAll(scroll, overflowLeft, overflowRight, tools);

    addEventHandler(KeyEvent.KEY_PRESSED, this::handleKey);
    scroll.addEventFilter(ScrollEvent.SCROLL, this::handleWheel);
    // 溢出箭头只看两个量：视口宽度与页签条总宽；滚动位置决定哪一侧还有内容。
    scroll.hvalueProperty().addListener((observable, oldValue, newValue) -> updateOverflow());
    scroll.viewportBoundsProperty().addListener(
        (observable, oldValue, newValue) -> updateOverflow());
    strip.widthProperty().addListener((observable, oldValue, newValue) -> updateOverflow());
  }

  @Override
  protected void layoutChildren() {
    double width = getWidth();
    double height = getHeight();
    double toolsWidth = tools.getChildren().isEmpty() ? 0 : Math.min(tools.prefWidth(-1), width);
    tools.resizeRelocate(width - toolsWidth, 0, toolsWidth, height);
    double scrollWidth = Math.max(0, width - toolsWidth);
    scroll.resizeRelocate(0, 0, scrollWidth, height);
    // 箭头压在页签条两端：只在该方向确实还有被裁掉的页签时出现，不占常驻宽度。
    double arrowWidth = Math.min(OVERFLOW_BUTTON_WIDTH, scrollWidth);
    overflowLeft.resizeRelocate(0, 0, arrowWidth, height);
    overflowRight.resizeRelocate(Math.max(0, scrollWidth - arrowWidth), 0, arrowWidth, height);
    updateOverflow();
  }

  /**
   * 造一个溢出翻页箭头。
   *
   * @param icon       图标
   * @param tooltipKey 文案 key（同时作为可访问名称）
   * @return 按钮
   */
  private static FButton overflowButton(Node icon, String tooltipKey) {
    FButton button = FButton.iconOnly(icon);
    button.getStyleClass().add("f-tab-overflow");
    button.setFocusTraversable(false);
    button.setManaged(false);
    String text = FxStrings.get(tooltipKey);
    button.tooltip(text);
    button.setAccessibleText(text);
    return button;
  }

  /**
   * 按视口 / 内容宽度与滚动位置更新两个箭头是否出现。
   */
  private void updateOverflow() {
    double viewport = scroll.getViewportBounds().getWidth();
    boolean overflow = viewport > 0 && strip.getWidth() - viewport > 0.5;
    double hvalue = scroll.getHvalue();
    setOverflowShown(overflowLeft, overflow && hvalue > 0.001);
    setOverflowShown(overflowRight, overflow && hvalue < 0.999);
  }

  /**
   * 显示 / 隐藏箭头。
   *
   * @param button 箭头
   * @param shown  是否显示
   */
  private static void setOverflowShown(Region button, boolean shown) {
    button.setVisible(shown);
  }

  /**
   * 按视口比例横向滚动。
   *
   * @param ratio 正数向右，负数向左（1 表示一屏）
   */
  private void scrollBy(double ratio) {
    double viewport = scroll.getViewportBounds().getWidth();
    double max = strip.getWidth() - viewport;
    if (viewport <= 0 || max <= 0) {
      return;
    }
    scroll.setHvalue(clamp(scroll.getHvalue() + ratio * viewport / max));
  }

  /**
   * 工具区为空时去掉左边框（否则栏右侧会多一条 1px 线）。
   */
  private void updateToolsEmpty() {
    boolean empty = tools.getChildren().isEmpty();
    tools.getStyleClass().remove("f-tab-bar-tools-empty");
    if (empty) {
      tools.getStyleClass().add("f-tab-bar-tools-empty");
    }
  }

  /**
   * 右侧工具区（放「更多 / 新建」等按钮）。
   *
   * @return 工具区
   */
  public HBox tools() {
    return tools;
  }

  /**
   * 所有页签（只读视图，随打开 / 关闭实时变化）。
   *
   * @return 页签列表
   */
  public List<FTabItem> tabs() {
    return Collections.unmodifiableList(items);
  }

  /**
   * 是否没有页签（随打开 / 关闭实时变化）。
   *
   * @return 空态属性
   */
  public ReadOnlyBooleanProperty emptyProperty() {
    return empty.getReadOnlyProperty();
  }

  /**
   * 同步空态属性。
   */
  private void refreshEmpty() {
    empty.set(items.isEmpty());
  }

  /**
   * 打开页签并激活；同 id 已存在时复用并激活，不新增。
   *
   * @param item 页签
   * @return 实际生效的页签（已存在时返回已有项）
   * @throws NullPointerException item 为 null
   */
  public FTabItem addTab(FTabItem item) {
    return addTab(item, true);
  }

  /**
   * 打开页签。
   *
   * @param item   页签
   * @param select 是否立即激活
   * @return 实际生效的页签
   * @throws NullPointerException item 为 null
   */
  public FTabItem addTab(FTabItem item, boolean select) {
    Objects.requireNonNull(item, "item");
    FTabItem existing = itemsById.get(item.id());
    if (existing != null) {
      if (select) {
        select(existing.id());
      }
      return existing;
    }
    items.add(item);
    itemsById.put(item.id(), item);
    refreshEmpty();
    TabView view = new TabView(item);
    views.put(item.id(), view);
    strip.getChildren().add(view);
    if (select) {
      select(item.id());
    }
    return item;
  }

  /**
   * 按 id 取页签项。
   *
   * @param id id
   * @return 页签项；不存在时为 null
   */
  public FTabItem item(String id) {
    return id == null ? null : itemsById.get(id);
  }

  /**
   * 当前选中的 id。
   *
   * @return id；无页签时为 null
   */
  public String selectedId() {
    return selectedId.get();
  }

  /**
   * 当前选中的 id 属性（内容区监听它切换）。
   *
   * @return 只读属性
   */
  public ReadOnlyObjectProperty<String> selectedIdProperty() {
    return selectedId.getReadOnlyProperty();
  }

  /**
   * 当前选中的页签项。
   *
   * @return 页签项；无选中时为 null
   */
  public FTabItem selectedItem() {
    return item(selectedId.get());
  }

  /**
   * 选中页签（不存在时忽略）。
   *
   * @param id id；null 表示清空选中
   */
  public void select(String id) {
    if (id == null || !views.containsKey(id)) {
      if (id == null) {
        selectedId.set(null);
        views.values().forEach(view -> view.setActive(false));
      }
      return;
    }
    selectedId.set(id);
    views.forEach((key, view) -> view.setActive(key.equals(id)));
    ensureVisible(views.get(id));
  }

  /**
   * 把页签移动到指定下标（拖动排序与程序化排序共用）。
   *
   * @param id          id
   * @param targetIndex 目标下标（0 起；越界会夹到两端）
   * @return true 表示发生了移动
   */
  public boolean moveTab(String id, int targetIndex) {
    boolean moved = moveTabInternal(id, targetIndex);
    if (moved) {
      ensureVisible(views.get(id));
    }
    return moved;
  }

  /**
   * 移动页签但不抢滚动位置（拖动过程中由 {@code autoScroll} 接管滚动）。
   *
   * @param id          id
   * @param targetIndex 目标下标
   * @return true 表示发生了移动
   */
  private boolean moveTabInternal(String id, int targetIndex) {
    FTabItem item = itemsById.get(id);
    if (item == null) {
      return false;
    }
    int from = items.indexOf(item);
    if (from < 0) {
      return false;
    }
    int to = Math.max(0, Math.min(targetIndex, items.size() - 1));
    if (from == to) {
      return false;
    }
    items.remove(from);
    items.add(to, item);
    TabView view = views.get(id);
    if (view != null) {
      strip.getChildren().remove(view);
      strip.getChildren().add(to, view);
    }
    return true;
  }

  /**
   * 取页签视图（包内测试用）。
   *
   * @param id id
   * @return 视图；不存在时为 null
   */
  Node viewFor(String id) {
    return views.get(id);
  }

  /**
   * 拖动中落点占位块所在的槽位（包内测试用）。
   *
   * @return 槽位下标（0 起）；没在拖动时为 -1
   */
  int dragSlot() {
    if (dragPlaceholder == null) {
      return -1;
    }
    int slot = 0;
    for (Node node : strip.getChildren()) {
      if (node == dragPlaceholder) {
        return slot;
      }
      if (node.isManaged()) {
        slot++;
      }
    }
    return -1;
  }

  /**
   * 按 id 取当前下标（拖动排序测试用）。
   *
   * @param id id
   * @return 下标；不存在时为 -1
   */
  public int indexOf(String id) {
    FTabItem item = itemsById.get(id);
    return item == null ? -1 : items.indexOf(item);
  }

  /**
   * 关闭页签（会先询问 {@link #setOnTabCloseRequested(Function)}）。
   *
   * @param id id
   * @return true 表示已关闭（或不存在）；false 表示被拒绝
   */
  public boolean removeTab(String id) {
    FTabItem item = item(id);
    if (item == null) {
      return true;
    }
    if (!closeRequested.apply(item)) {
      return false;
    }
    removeTabInternal(id);
    return true;
  }

  /**
   * 关闭其它页签（逐个询问关闭回调）。
   *
   * @param keepId 保留的 id
   */
  public void closeOthers(String keepId) {
    List<FTabItem> snapshot = new ArrayList<>(items);
    for (FTabItem item : snapshot) {
      if (!item.id().equals(keepId)) {
        removeTab(item.id());
      }
    }
    if (item(keepId) != null) {
      select(keepId);
    }
  }

  /**
   * 关闭全部页签（逐个询问关闭回调）。
   */
  public void closeAll() {
    List<FTabItem> snapshot = new ArrayList<>(items);
    for (FTabItem item : snapshot) {
      removeTab(item.id());
    }
  }

  /**
   * 关闭前询问；返回 false 阻止关闭（未保存确认）。
   *
   * @param handler 回调
   */
  public void setOnTabCloseRequested(Function<FTabItem, Boolean> handler) {
    this.closeRequested = handler == null ? item -> true : handler;
  }

  /**
   * 页签右键菜单回调。
   *
   * @param handler 回调（页签项 + 事件；屏幕坐标在事件里）
   */
  public void setOnTabMenuRequested(BiConsumer<FTabItem, ContextMenuEvent> handler) {
    this.menuRequested = handler;
  }

  /**
   * 设置关闭图标工厂（必须每次返回新节点）。
   *
   * @param factory 工厂
   */
  public void setCloseIconFactory(Supplier<Node> factory) {
    this.closeIconFactory = factory == null ? FTabBar::defaultCloseIcon : factory;
    views.values().forEach(view -> view.setCloseIcon(closeIconFactory.get()));
  }

  /**
   * 内部关闭：不重复询问。
   *
   * @param id id
   */
  private void removeTabInternal(String id) {
    FTabItem item = itemsById.remove(id);
    if (item == null) {
      return;
    }
    int index = items.indexOf(item);
    boolean wasActive = id.equals(selectedId.get());
    TabView view = views.remove(id);
    if (view != null) {
      strip.getChildren().remove(view);
      view.dispose();
    }
    items.remove(item);
    refreshEmpty();

    if (items.isEmpty()) {
      selectedId.set(null);
      return;
    }
    if (wasActive) {
      // 右邻；没有右邻就左邻（index 已越界时 min 取最后一个）
      select(items.get(Math.min(index, items.size() - 1)).id());
    }
  }

  /**
   * 开始拖动：建悬浮拖影，把被拖页签暂时移出布局，原地换成一个落点占位块。
   *
   * <p>
   * 关键点：被拖的那个页签**始终留在场景图里**（只是 {@code managed=false}、不可见），
   * 拖动的整段时间都不做「摘下来再插进去」。一旦把它从父节点摘掉，JavaFX 的鼠标状态机会
   * 认为手势结束了（补发 MOUSE_RELEASED，之后每次移动又当成新的按下），一次拖动就被切成
   * 好几段——这正是「只能换一格、不能跨多个页签」的另一半原因。
   * </p>
   *
   * @param view 被拖的页签视图
   */
  private void startDragVisual(TabView view) {
    dragOriginIndex = strip.getChildren().indexOf(view);
    Image shot = snapshotOf(view);
    double width = shot != null ? shot.getWidth()
        : Math.max(view.getWidth(), view.prefWidth(-1));

    // 1) 拖影：快照 + 投影，跟着指针走（等价于浏览器的 drag image，「拿起来」的感觉）
    StackPane ghost = new StackPane(visualOf(shot, view));
    ghost.getStyleClass().add("f-tab-ghost");
    ghost.setManaged(false);
    ghost.setMouseTransparent(true);
    ghost.setPickOnBounds(false);
    Color shadow = FxThemeColors.color(getScene(), "-fx-fableui-drag-shadow",
        Color.TRANSPARENT);
    ghost.setEffect(new DropShadow(BlurType.GAUSSIAN, shadow, 12, 0.2, 0, 4));
    dragGhost = ghost;
    getChildren().add(ghost);

    // 2) 占位：同一张快照的半透明副本，只负责在落点上占位
    //    （看起来就是「原页签变淡留在原地」，与原型 .tab.dragging 的观感一致）
    StackPane placeholder = new StackPane(visualOf(shot, view));
    placeholder.getStyleClass().add("f-tab-placeholder");
    placeholder.setMinSize(width, HEIGHT);
    placeholder.setPrefSize(width, HEIGHT);
    placeholder.setMaxSize(width, HEIGHT);
    placeholder.setMouseTransparent(true);
    dragPlaceholder = placeholder;

    int at = Math.max(0, Math.min(dragOriginIndex, strip.getChildren().size()));
    strip.getChildren().add(at, placeholder);
    view.setManaged(false);
    view.setVisible(false);
    if (getScene() != null) {
      getScene().setCursor(Cursor.CLOSED_HAND);
    }
    dragActive = true;
  }

  /**
   * 按指针位置挪动落点占位块：数「中线在指针左边的其它页签」，占位就插在那儿。
   *
   * @param sceneX 指针场景 X
   */
  private void movePlaceholder(double sceneX) {
    if (dragPlaceholder == null) {
      return;
    }
    double localX = strip.sceneToLocal(sceneX, 0).getX();
    List<Node> others = new ArrayList<>();
    for (Node node : strip.getChildren()) {
      if (node != dragPlaceholder && node.isManaged()) {
        others.add(node);
      }
    }
    int slot = 0;
    for (Node node : others) {
      if (node.getBoundsInParent().getCenterX() < localX) {
        slot++;
      }
    }
    strip.getChildren().remove(dragPlaceholder);
    if (slot >= others.size()) {
      int index = others.isEmpty() ? strip.getChildren().size()
          : strip.getChildren().indexOf(others.get(others.size() - 1)) + 1;
      strip.getChildren().add(Math.min(index, strip.getChildren().size()), dragPlaceholder);
    } else {
      strip.getChildren().add(strip.getChildren().indexOf(others.get(slot)), dragPlaceholder);
    }
  }

  /**
   * 按下页签：只记录起点并挂上场景级过滤器，越过阈值才算拖动。
   *
   * <p>
   * 过滤器挂在 {@code Scene} 上而不是页签节点上：拖动过程中页签会被重排（先摘后插），
   * 挂在节点上的话手势当场就断了——这正是「只能换一格、不能跨多个页签」的成因。
   * </p>
   *
   * @param id     页签 id
   * @param event  按下事件
   * @param view   页签视图
   */
  private void beginTabPress(String id, MouseEvent event, TabView view) {
    if (event.getButton() != MouseButton.PRIMARY || dragActive) {
      return;
    }
    dragTabId = id;
    dragStartSceneX = event.getSceneX();
    dragActive = false;
    Bounds bounds = view.localToScene(view.getBoundsInLocal());
    dragGrabOffset = event.getSceneX() - bounds.getMinX();
    installDragFilters();
  }

  /**
   * 挂场景级拖动 / 松开 / Esc 过滤器。
   */
  private void installDragFilters() {
    Scene scene = getScene();
    if (scene == null || dragFiltersInstalled) {
      return;
    }
    if (dragFilter == null) {
      dragFilter = this::handleDrag;
      dragReleaseFilter = this::handleDragRelease;
      dragCancelFilter = this::handleDragKey;
      dragStrayMoveFilter = this::handleStrayMove;
    }
    scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, dragFilter);
    scene.addEventFilter(MouseEvent.MOUSE_RELEASED, dragReleaseFilter);
    scene.addEventFilter(MouseEvent.MOUSE_MOVED, dragStrayMoveFilter);
    scene.addEventFilter(KeyEvent.KEY_PRESSED, dragCancelFilter);
    dragFiltersInstalled = true;
  }

  /**
   * 摘掉场景级过滤器。
   */
  private void uninstallDragFilters() {
    Scene scene = getScene();
    if (scene != null && dragFiltersInstalled) {
      scene.removeEventFilter(MouseEvent.MOUSE_DRAGGED, dragFilter);
      scene.removeEventFilter(MouseEvent.MOUSE_RELEASED, dragReleaseFilter);
      scene.removeEventFilter(MouseEvent.MOUSE_MOVED, dragStrayMoveFilter);
      scene.removeEventFilter(KeyEvent.KEY_PRESSED, dragCancelFilter);
    }
    dragFiltersInstalled = false;
  }

  /**
   * 场景级拖动：过阈值后建拖影，之后每帧跟着指针走并实时重排。
   *
   * @param event 拖动事件
   */
  private void handleDrag(MouseEvent event) {
    if (dragTabId == null) {
      return;
    }
    if (!event.isPrimaryButtonDown()) {
      finishDrag(false);
      return;
    }
    TabView view = views.get(dragTabId);
    if (view == null) {
      finishDrag(false);
      return;
    }
    if (!dragActive) {
      if (Math.abs(event.getSceneX() - dragStartSceneX) < DRAG_THRESHOLD) {
        return;
      }
      startDragVisual(view);
    }
    updateGhost(event.getSceneX(), event.getSceneY());
    movePlaceholder(event.getSceneX());
    autoScroll(event.getSceneX());
  }

  /**
   * 场景级松开：结束拖动（没真正拖动过就只是清状态，不影响点击）。
   *
   * @param event 松开事件
   */
  private void handleDragRelease(MouseEvent event) {
    if (dragTabId == null) {
      return;
    }
    finishDrag(false);
  }

  /**
   * 兜底：收到 MOUSE_MOVED 说明按键已经不在了（按下时只会来 MOUSE_DRAGGED）。
   *
   * <p>
   * 松开如果发生在窗口外，{@code MOUSE_RELEASED} 可能根本收不到，拖动状态会一直挂着
   * （拖影残留、页签消失）；靠这条把状态收干净。
   * </p>
   *
   * @param event 移动事件
   */
  private void handleStrayMove(MouseEvent event) {
    if (dragTabId != null && !event.isPrimaryButtonDown()) {
      finishDrag(false);
    }
  }

  /**
   * 场景级 Esc：取消本次拖动，顺序还原。
   *
   * @param event 按键事件
   */
  private void handleDragKey(KeyEvent event) {
    if (dragTabId == null || event.getCode() != KeyCode.ESCAPE) {
      return;
    }
    finishDrag(true);
    event.consume();
  }

  /**
   * 结束拖动：把被拖页签放回占位处（或原位）、去掉拖影与占位、摘过滤器。
   *
   * @param cancel true 表示 Esc 取消，回到按下时的位置
   */
  private void finishDrag(boolean cancel) {
    TabView view = dragTabId == null ? null : views.get(dragTabId);
    if (view != null) {
      // 只有**真正拖动过**才重新落位：单击只是「选中」，动一下顺序就是 bug
      if (dragActive && dragPlaceholder != null) {
        int target = cancel ? dragOriginIndex : strip.getChildren().indexOf(dragPlaceholder);
        strip.getChildren().remove(dragPlaceholder);
        dragPlaceholder = null;
        strip.getChildren().remove(view);
        if (target < 0) {
          target = strip.getChildren().size();
        }
        strip.getChildren().add(Math.min(target, strip.getChildren().size()), view);
        syncItemsFromChildren();
      }
      view.setManaged(true);
      view.setVisible(true);
    }
    if (dragGhost != null) {
      getChildren().remove(dragGhost);
      dragGhost = null;
    }
    if (getScene() != null) {
      getScene().setCursor(null);
    }
    dragActive = false;
    dragTabId = null;
    uninstallDragFilters();
  }

  /**
   * 按子节点顺序同步 {@link #items}（拖动落位后调用，保证模型与视图一致）。
   */
  private void syncItemsFromChildren() {
    List<FTabItem> ordered = new ArrayList<>();
    for (Node node : strip.getChildren()) {
      if (node instanceof TabView tabView && !ordered.contains(tabView.item)) {
        ordered.add(tabView.item);
      }
    }
    for (FTabItem item : items) {
      if (!ordered.contains(item)) {
        ordered.add(item);
      }
    }
    items.clear();
    items.addAll(ordered);
    refreshEmpty();
  }

  /**
   * 给页签拍一张快照（拖影与占位共用同一张，省一次渲染）。
   *
   * @param view 页签视图
   * @return 快照；拍不出来时为 null
   */
  private Image snapshotOf(TabView view) {
    try {
      view.pseudoClassStateChanged(GHOST_SOURCE, true);
      SnapshotParameters params = new SnapshotParameters();
      params.setFill(Color.TRANSPARENT);
      // snapshot 内部会同步 CSS 与布局，所以伪类这一帧生效、拍完立刻复原
      return view.snapshot(params, null);
    } catch (RuntimeException | Error snapshotFailed) {
      return null;
    } finally {
      view.pseudoClassStateChanged(GHOST_SOURCE, false);
    }
  }

  /**
   * 快照 → 显示节点；没有快照时退化成纯文字块（至少还能看出在拖什么）。
   *
   * @param shot 快照，可为 null
   * @param view 页签视图
   * @return 显示节点
   */
  private Node visualOf(Image shot, TabView view) {
    if (shot != null) {
      return new ImageView(shot);
    }
    Label fallback = new Label(view.item.title());
    fallback.getStyleClass().add("f-tab-ghost-fallback");
    return fallback;
  }

  /**
   * 把拖影摆到指针下方（略高于页签栏，读起来像「掀起来」）。
   *
   * @param sceneX 指针场景 X
   * @param sceneY 指针场景 Y
   */
  private void updateGhost(double sceneX, double sceneY) {
    if (dragGhost == null) {
      return;
    }
    dragGhost.autosize();
    Point2D local = sceneToLocal(sceneX, sceneY);
    dragGhost.setLayoutX(local.getX() - dragGrabOffset);
    dragGhost.setLayoutY(local.getY() - HEIGHT / 2 - 2);
  }

  /**
   * 指针靠近页签栏左右边缘时横向自动滚动，便于把页签拖到看不见的位置。
   *
   * @param sceneX 指针场景 X
   */
  private void autoScroll(double sceneX) {
    double viewport = scroll.getWidth();
    if (viewport <= 0) {
      return;
    }
    double localX = sceneToLocal(sceneX, 0).getX();
    if (localX < AUTO_SCROLL_EDGE) {
      scroll.setHvalue(Math.max(0, scroll.getHvalue() - AUTO_SCROLL_STEP));
    } else if (localX > viewport - AUTO_SCROLL_EDGE) {
      scroll.setHvalue(Math.min(1, scroll.getHvalue() + AUTO_SCROLL_STEP));
    }
  }

  /**
   * 让页签滚入可视区。
   *
   * @param view 页签视图
   */
  private void ensureVisible(TabView view) {
    if (view == null) {
      return;
    }
    Platform.runLater(() -> {
      if (view.getParent() == null || strip.getWidth() <= 0) {
        return;
      }
      double viewport = scroll.getViewportBounds().getWidth();
      double max = strip.getWidth() - viewport;
      if (viewport <= 0 || max <= 0) {
        return;
      }
      Bounds bounds = view.getBoundsInParent();
      double left = scroll.getHvalue() * max;
      double tabLeft = bounds.getMinX();
      double tabRight = tabLeft + bounds.getWidth();
      if (tabLeft < left) {
        scroll.setHvalue(clamp(tabLeft / max));
      } else if (tabRight > left + viewport) {
        scroll.setHvalue(clamp((tabRight - viewport) / max));
      }
    });
  }

  /**
   * 滚轮转横向滚动。
   *
   * @param event 滚动事件
   */
  private void handleWheel(ScrollEvent event) {
    // 竖向滚轮与触控板横向滑动都映射成页签横向滚动；竖直优先，避免两者打架。
    double delta = Math.abs(event.getDeltaY()) >= Math.abs(event.getDeltaX())
        ? event.getDeltaY() : event.getDeltaX();
    if (delta == 0) {
      return;
    }
    double viewport = scroll.getViewportBounds().getWidth();
    double max = strip.getWidth() - viewport;
    if (max <= 0) {
      return;
    }
    scroll.setHvalue(clamp(scroll.getHvalue() + delta / max));
    event.consume();
  }

  /**
   * 左右键循环切换、Home/End 到首尾。
   *
   * @param event 键盘事件
   */
  private void handleKey(KeyEvent event) {
    if (items.isEmpty()) {
      return;
    }
    int index = items.indexOf(selectedItem());
    int next;
    if (event.getCode() == KeyCode.LEFT) {
      next = index <= 0 ? items.size() - 1 : index - 1;
    } else if (event.getCode() == KeyCode.RIGHT) {
      next = index < 0 || index >= items.size() - 1 ? 0 : index + 1;
    } else if (event.getCode() == KeyCode.HOME) {
      next = 0;
    } else if (event.getCode() == KeyCode.END) {
      next = items.size() - 1;
    } else {
      return;
    }
    select(items.get(next).id());
    event.consume();
  }

  /**
   * 夹到 [0,1]。
   *
   * @param value 值
   * @return 夹取结果
   */
  private static double clamp(double value) {
    return Math.max(0, Math.min(1, value));
  }

  /**
   * 默认关闭图标（12px 视口内的叉）。
   *
   * <p>控件自带的 chrome，不依赖应用层图标资源（框架不内置图标集）；几何照抄原型的 x。</p>
   *
   * @return 图标节点
   */
  private static Node defaultCloseIcon() {
    return IconPaths.create(12, "f-tab-close-icon",
        new double[] {18, 6, 6, 18}, new double[] {6, 6, 18, 18});
  }

  /**
   * 单个页签视图。
   */
  private final class TabView extends HBox {

    /** 数据项。 */
    private final FTabItem item;

    /** 图标槽。 */
    private final StackPane iconBox = new StackPane();

    /** 标题。 */
    private final Label label = new Label();

    /** 关闭按钮。 */
    private final FButton close;

    /** 字段监听器（dispose 时摘掉，防止 item 反向持有视图）。 */
    private final ChangeListener<String> titleListener;
    private final ChangeListener<Node> iconListener;
    private final ChangeListener<Boolean> closableListener;
    private final ChangeListener<String> tooltipListener;
    private final ChangeListener<String> labelStyleListener;

    /** 已挂到标题上的额外样式类（换值前先摘掉）。 */
    private String labelStyle = "";

    /** 当前 tooltip。 */
    private Tooltip tooltip;

    /** 是否激活。 */
    private boolean active;

    /** 本次手势是否从关闭按钮开始（不依赖 target / pickResult / isPressed 的时序）。 */
    private boolean closePressActive;

    /** 关闭按钮已按下：按下被截断在按钮上，抬起由页签补一次关闭。 */
    private boolean closePressed;

    /** 本次按下是否落在关闭按钮的命中区（含 4px 容差），抬起时据此补一次关闭。 */
    private boolean closeIntent;

    /**
     * 构造。
     *
     * @param item 数据项
     */
    private TabView(FTabItem item) {
      this.item = item;
      getStyleClass().add("f-tab");
      setAlignment(Pos.CENTER_LEFT);
      setSpacing(6);
      setPadding(new Insets(0, 4, 0, 10));
      setMinWidth(MIN_TAB_WIDTH);
      setMaxWidth(MAX_TAB_WIDTH);
      setMinHeight(HEIGHT);
      setPrefHeight(HEIGHT);
      setMaxHeight(HEIGHT);

      iconBox.getStyleClass().add("f-tab-icon");
      iconBox.setMinSize(14, 14);
      iconBox.setPrefSize(14, 14);
      iconBox.setMaxSize(14, 14);
      iconBox.setMouseTransparent(true);

      label.getStyleClass().add("f-tab-label");
      label.setMinWidth(0);
      label.setMaxWidth(Double.MAX_VALUE);
      label.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
      HBox.setHgrow(label, Priority.ALWAYS);

      close = FButton.iconOnly(closeIconFactory.get());
      close.getStyleClass().add("f-tab-close");
      close.tooltip(FxStrings.get(FxStrings.Keys.CLOSE));
      close.setFocusTraversable(false);
      close.setOpacity(0);
      close.setMouseTransparent(true);
      close.setOnAction(event -> FTabBar.this.removeTab(item.id()));
      // 关闭按钮自己记录手势起点：真实鼠标事件经过皮肤后 target / pickResult 都可能失真，
      // 但关闭按钮一定是事件派发链上的一环，这里置位最可靠。父级页签按压判断直接读它。
      close.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
        if (event.getButton() == MouseButton.PRIMARY) {
          closePressActive = true;
          closePressed = true;
        }
      });
      close.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> closePressActive = false);
      close.addEventFilter(MouseEvent.MOUSE_EXITED, event -> {
        closePressActive = false;
        closePressed = false;
      });
      // 按下被截断后，按钮自身的 action 不可靠：抬起仍在按钮上就由这里补一次关闭。
      close.addEventHandler(MouseEvent.MOUSE_RELEASED, event -> {
        if (event.getButton() == MouseButton.PRIMARY && closePressed) {
          closePressed = false;
          removeTab(item.id());
        }
      });
      // 截断按下向 TabView 的冒泡：页签的按压分支不执行，就不会选中、拖动或点亮 tab-pressed。
      // 注意 Node 的内置 :pressed 是派发前逐级向上传播的，consume 拦不住；页签视觉因此不用
      // 内置 :pressed，见 TAB_PRESSED 的说明。抬起仍继续冒泡，由 TabView 的 MOUSE_RELEASED
      // 补一次 removeTab（按钮自身 action 会被这里的按下拦截影响，不能依赖它）。
      close.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
        if (event.getButton() == MouseButton.PRIMARY) {
          event.consume();
        }
      });

      getChildren().addAll(iconBox, label, close);

      titleListener = (observable, oldValue, newValue) -> label.setText(newValue);
      iconListener = (observable, oldValue, newValue) -> updateIcon();
      closableListener = (observable, oldValue, newValue) -> updateClosable();
      tooltipListener = (observable, oldValue, newValue) -> updateTooltip();
      labelStyleListener = (observable, oldValue, newValue) -> updateLabelStyle();
      item.titleProperty().addListener(titleListener);
      item.iconProperty().addListener(iconListener);
      item.closableProperty().addListener(closableListener);
      item.tooltipProperty().addListener(tooltipListener);
      item.labelStyleClassProperty().addListener(labelStyleListener);

      hoverProperty().addListener((observable, oldValue, newValue) -> updateCloseVisibility());
      // 指针进入关闭按钮时，父 HBox 的 hover 在部分皮肤下会瞬时为 false；关闭按钮自己的 hover
      // 也要参与显隐，避免 X 在指针下消失、把按下事件漏给页签。
      close.hoverProperty().addListener(
          (observable, oldValue, newValue) -> updateCloseVisibility());
      setOnMousePressed(event -> {
        // 不走 FRows：页签一旦挂 f-row，应用层 `.f-row:pressed` 会把整枚页签刷成 sunken。
        // tab-pressed 只在这里的“非关闭手势”分支点亮，避免和关闭按钮自己的按下反馈打架。
        if (event.getButton() != MouseButton.PRIMARY) {
          return;
        }
        // 几何命中区优先：只要按在 X 的槽位（视觉盒外扩 4px），无论事件 target 被皮肤
        // 重定向到谁、关闭按钮当前是否已淡入，都不点亮整枚页签。这样正文的 .f-tab:tab-pressed
        // 不会因为关闭按钮的事件链时序而误亮。
        closeIntent = inCloseHitZone(event) || isCloseGesture(event);
        if (closeIntent) {
          // 关闭按钮自己负责按下反馈；页签不选中、不进入 tab-pressed。
          pseudoClassStateChanged(TAB_PRESSED, false);
          return;
        }
        pseudoClassStateChanged(TAB_PRESSED, true);
        requestFocus();
        select(item.id());
        beginTabPress(item.id(), event, this);
      });
      setOnMouseReleased(event -> {
        pseudoClassStateChanged(TAB_PRESSED, false);
        // 关闭按钮的命中区比 18px 视觉盒略宽：真实鼠标常落在 X 边缘 1–4px 外，
        // 此时事件 target 是页签，按钮自己的 action 不会触发。按下已判定为关闭手势，抬起仍在命中区，就补一次关闭。
        if (event.getButton() == MouseButton.PRIMARY && (closeIntent || closePressed)
            && item.isClosable() && inCloseHitZone(event)) {
          closeIntent = false;
          closePressed = false;
          removeTab(item.id());
          return;
        }
        closeIntent = false;
        closePressed = false;
      });
      setOnMouseExited(event -> {
        pseudoClassStateChanged(TAB_PRESSED, false);
        closeIntent = false;
        closePressed = false;
      });
      setOnMouseClicked(event -> {
        if (event.getButton() == MouseButton.MIDDLE) {
          removeTab(item.id());
        }
      });
      setOnContextMenuRequested(event -> {
        if (menuRequested != null) {
          menuRequested.accept(item, event);
          event.consume();
        }
      });

      label.setText(item.title());
      updateIcon();
      updateClosable();
      updateTooltip();
      updateLabelStyle();
    }

    /**
     * 设置激活态。
     *
     * @param value true 表示激活
     */
    private void setActive(boolean value) {
      active = value;
      pseudoClassStateChanged(ACTIVE, value);
      updateCloseVisibility();
    }

    /**
     * 换关闭图标。
     *
     * @param icon 图标
     */
    private void setCloseIcon(Node icon) {
      close.icon(icon);
    }

    /**
     * 刷新图标槽。
     */
    private void updateIcon() {
      Node icon = item.icon();
      iconBox.getChildren().clear();
      if (icon != null) {
        iconBox.getChildren().add(icon);
        iconBox.setManaged(true);
        iconBox.setVisible(true);
      } else {
        iconBox.setManaged(false);
        iconBox.setVisible(false);
      }
    }

    /**
     * 刷新可关闭状态。
     */
    private void updateClosable() {
      close.setManaged(item.isClosable());
      close.setVisible(item.isClosable());
      updateCloseVisibility();
    }

    /**
     * 悬停 / 激活时显示关闭按钮（保持占位，避免页签宽度跳变）。
     */
    private void updateCloseVisibility() {
      boolean show = item.isClosable() && (active || isHover() || close.isHover());
      close.setOpacity(show ? 1 : 0);
      close.setMouseTransparent(!show);
      close.setFocusTraversable(show);
    }

    /**
     * 刷新标题额外样式类。
     */
    private void updateLabelStyle() {
      String value = item.labelStyleClass();
      if (value == null) {
        value = "";
      }
      if (labelStyle.equals(value)) {
        return;
      }
      if (!labelStyle.isBlank()) {
        label.getStyleClass().remove(labelStyle);
      }
      labelStyle = value;
      if (!labelStyle.isBlank()) {
        label.getStyleClass().add(labelStyle);
      }
    }

    /**
     * 刷新 tooltip。
     */
    private void updateTooltip() {
      if (tooltip != null) {
        Tooltip.uninstall(this, tooltip);
        tooltip = null;
      }
      String text = item.tooltip();
      if (text != null && !text.isBlank()) {
        tooltip = FTooltip.of(text);
        Tooltip.install(this, tooltip);
      }
    }

    /**
     * 解绑：停动画、摘监听、释放图标节点。
     */
    private void dispose() {
      item.titleProperty().removeListener(titleListener);
      item.iconProperty().removeListener(iconListener);
      item.closableProperty().removeListener(closableListener);
      item.tooltipProperty().removeListener(tooltipListener);
      item.labelStyleClassProperty().removeListener(labelStyleListener);
      if (tooltip != null) {
        Tooltip.uninstall(this, tooltip);
        tooltip = null;
      }
      Node icon = item.icon();
      if (icon != null && icon.getParent() == iconBox) {
        iconBox.getChildren().remove(icon);
      }
    }

    /**
     * 关闭按钮是否应被视为可点：可见、可关闭，且处于激活 / 悬停 / 已经淡入。
     *
     * <p>不用 {@code mouseTransparent} 作为条件——悬停刚发生时可见性监听可能还没跑完，
     * 但按钮已经按 opacity 显示出来，此时用户点的仍是关闭按钮。</p>
     *
     * @return true 表示这次按下应按关闭手势处理
     */
    private boolean closeShown() {
      return close.isVisible() && item.isClosable()
          && (active || isHover() || close.isHover() || close.getOpacity() > 0);
    }

    /**
     * 判断一次按下是否落在关闭按钮上。
     *
     * <p>真实鼠标事件经过 Button 皮肤后，target 可能被重定向到页签本身，{@code close.isPressed()}
     * 的置位时序也不可靠。这里用四重来源：关闭按钮自身过滤器维护的 {@code closePressActive}、
     * {@code close.isPressed()}、按下点落在可见关闭按钮的几何范围、target / pickResult 是否在关闭子树。
     * 任一命中都按关闭手势处理，页签不选中、不进入 :tab-pressed。</p>
     *
     * @param event 鼠标按下事件
     * @return true 表示应交给关闭按钮
     */
    private boolean isCloseGesture(MouseEvent event) {
      if (closePressActive || close.isPressed()) {
        return true;
      }
      // 几何兜底：无论 target / pickResult 被皮肤重定向到哪，只要按下点落在关闭按钮的命中区，
      // 就按关闭手势处理。命中区比 18px 视觉盒左右各宽 4px，用来吸收真实鼠标落在 X 边缘的偏差。
      // 这里不读 mouseTransparent：悬停刚触发、可见性监听尚未跑完时它可能仍是 true。
      if (closeShown() && inCloseHitZone(event)) {
        return true;
      }
      Node picked = event.getPickResult() == null
          ? null : event.getPickResult().getIntersectedNode();
      return isInside(event.getTarget(), close) || isInside(picked, close);
    }

    /**
     * 判断按下点是否落在关闭按钮的命中区（视觉盒外扩 {@link #CLOSE_HIT_SLOP} 像素）。
     *
     * @param event 鼠标事件
     * @return true 表示在命中区内
     */
    private boolean inCloseHitZone(MouseEvent event) {
      if (!item.isClosable() || close.getScene() == null) {
        return false;
      }
      Bounds bounds = close.localToScene(close.getBoundsInLocal());
      if (bounds == null) {
        return false;
      }
      double x = event.getSceneX();
      double y = event.getSceneY();
      return x >= bounds.getMinX() - CLOSE_HIT_SLOP
          && x <= bounds.getMaxX() + CLOSE_HIT_SLOP
          && y >= bounds.getMinY() - CLOSE_HIT_SLOP
          && y <= bounds.getMaxY() + CLOSE_HIT_SLOP;
    }

    /**
     * 判断事件目标是否在某个节点内。
     *
     * @param target   事件目标
     * @param ancestor 祖先节点
     * @return true 表示在内部
     */
    private boolean isInside(EventTarget target, Node ancestor) {
      if (!(target instanceof Node node)) {
        return false;
      }
      Node current = node;
      while (current != null) {
        if (current == ancestor) {
          return true;
        }
        current = current.getParent();
      }
      return false;
    }
  }
}
