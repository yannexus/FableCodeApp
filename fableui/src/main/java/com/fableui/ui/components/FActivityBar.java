package com.fableui.ui.components;

import com.fableui.ui.theme.FxThemeColors;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.effect.BlurType;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/**
 * 左右活动栏：44 宽，竖向图标按钮组，底部工具组用分隔线隔开。
 *
 * <p>
 * 只负责「按钮怎么排、当前哪个分区被选中」，不认分区语义（会话 / 文件 / 设置都由调用方给 id）。
 * 选中项外侧的 2px 主色指示条由样式表按停靠侧用背景层画（原型 {@code .act-btn.active::before}），
 * 按钮本身不知道停靠侧，所以这里只负责把侧别挂成 {@code f-activity-bar-left/right} 样式类。
 * 添加按钮不会自动选中任何一项；初始选中态必须由调用方通过 {@link #select(String)} 声明。
 * </p>
 *
 * <pre>{@code
 * FActivityBar bar = new FActivityBar(FActivityBar.Side.LEFT);
 * bar.addItem("sessions", sessionIcon, "会话");
 * bar.addItem("files", fileIcon, "文件");
 * bar.addBottomItem("settings", gearIcon, "设置");
 * bar.selectedIdProperty().addListener((obs, oldId, id) -> show(id));
 * bar.select("sessions");
 * }</pre>
 */
public class FActivityBar extends VBox {

  /*
   * 栏宽真源在 tokens.css 的 -fx-fableui-activity-width（= 关闭按钮 44），base.css 的 .f-activity-bar
   * 用它驱动 min/pref/max。Java 侧这两个常量必须与 token 同值，仅作无样式表时的兜底；
   * 有样式表时 AUTHOR 规则会覆盖下面的 setPrefWidth（见构造器注释），改宽度请改 token。
   */
  /** 栏宽（原型 {@code .activity} 44）。 */
  private static final double BAR_WIDTH = 44;

  /** 按钮项占位宽（与栏同宽 44，指示条才贴得到栏边缘；按钮本身 32 由 -fx-fableui-button-box-size 定）。 */
  private static final double ITEM_WIDTH = 44;

  /** 按钮项高（36；按钮盒 32 由 -fx-fableui-button-box-size 定）。 */
  private static final double ITEM_HEIGHT = 36;

  /** 底部工具组上方的分隔线宽（原型 24，不撑满整栏）。 */
  private static final double DIVIDER_WIDTH = 24;

  /** 选中伪类；同时挂在「项容器」和内部按钮上，CSS 可任选一层写。 */
  private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");

  /** 拖拽阈值（px）：按下后移动超过该距离才进入排序，普通点击不受影响。 */
  private static final double DRAG_THRESHOLD = 4;

  /** 内置 pressed 伪类引用：拖拽结束必须显式清掉，避免按钮停在按下态。 */
  private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

  /**
   * 停靠侧。
   */
  public enum Side {
    /** 左栏：右边一条分割线，指示条贴左边。 */
    LEFT("left"),
    /** 右栏：左边一条分割线，指示条贴右边。 */
    RIGHT("right");

    /** 样式类后缀。 */
    private final String suffix;

    Side(String suffix) {
      this.suffix = suffix;
    }

    /**
     * 样式类后缀。
     *
     * @return 后缀
     */
    public String suffix() {
      return suffix;
    }
  }

  /** 停靠侧。 */
  private final Side side;

  /** 上方分区按钮组。 */
  private final VBox topGroup = new VBox(2);

  /** 底部工具按钮组。 */
  private final VBox bottomGroup = new VBox(2);

  /** 把底部组压到最下面的弹性空隙。 */
  private final Region spacer = new Region();

  /** id → 项。保持插入顺序，键盘遍历与测试都依赖它。 */
  private final Map<String, Item> items = new LinkedHashMap<>();

  /** 独立开关项：不参与互斥选中，只通过 {@link #setToggleActive(String, boolean)} 亮灭。 */
  private final Map<String, Item> toggles = new LinkedHashMap<>();

  /** 顶部可排序入口的当前顺序；底部工具不参与排序。 */
  private final List<String> topOrder = new ArrayList<>();

  /** 用户拖拽改变顺序后的回调（程序化 {@link #setTopOrder(List)} 不触发）。 */
  private Consumer<List<String>> onOrderChanged;

  /** 当前被按住的顶部入口 id；null 表示没有进行中的按压 / 拖动。 */
  private String dragItemId;

  /** 当前被拖项。 */
  private Item dragItem;

  /** 拖动起点（场景坐标），用来判断是否越过阈值。 */
  private double dragStartSceneX;
  private double dragStartSceneY;

  /** 按下点相对项容器左上角的偏移，悬浮影靠它对指针保持抓取位置。 */
  private double dragGrabOffsetX;
  private double dragGrabOffsetY;

  /** 按下时所拖项在 topGroup 中的下标（Esc 取消时回到这里）。 */
  private int dragOriginIndex;

  /** 是否已越过阈值、真正进入拖动。 */
  private boolean dragActive;

  /** 落点占位块（半透明快照），其它图标在它两侧让开 / 合拢。 */
  private StackPane dragPlaceholder;

  /** 跟随指针的悬浮拖影（快照 + 投影）。 */
  private StackPane dragGhost;

  /** 场景级过滤器：手势期间始终挂在 Scene 上，重排节点不会打断拖动。 */
  private EventHandler<MouseEvent> dragFilter;
  private EventHandler<MouseEvent> dragReleaseFilter;
  private EventHandler<MouseEvent> dragStrayMoveFilter;
  private EventHandler<KeyEvent> dragCancelFilter;
  private boolean dragFiltersInstalled;

  /** 当前选中 id；null 表示没有选中项。 */
  private final ReadOnlyStringWrapper selectedId =
      new ReadOnlyStringWrapper(this, "selectedId", null);

  /** 选中变化回调（可选，和属性监听二选一）。 */
  private Consumer<String> onSelected;

  /** 底部工具组的分隔线是否已经插过（只插一次）。 */
  private boolean bottomDividerAdded;

  /**
   * 构造。
   *
   * @param side 停靠侧
   */
  public FActivityBar(Side side) {
    this.side = Objects.requireNonNull(side, "side");
    getStyleClass().addAll("f-activity-bar", "f-activity-bar-" + side.suffix());
    setAlignment(Pos.TOP_CENTER);
    // 宽度真源在 CSS（tokens.css → base.css 的 .f-activity-bar），AUTHOR 样式表会覆盖这里的
    // setter；以下三行只是无样式表时的兜底，BAR_WIDTH 必须与 -fx-fableui-activity-width 同值。
    setMinWidth(BAR_WIDTH);
    setPrefWidth(BAR_WIDTH);
    setMaxWidth(BAR_WIDTH);
    setSpacing(0);

    topGroup.setAlignment(Pos.TOP_CENTER);
    bottomGroup.setAlignment(Pos.TOP_CENTER);
    VBox.setVgrow(spacer, Priority.ALWAYS);
    getChildren().addAll(topGroup, spacer, bottomGroup);

    // 选择变化统一在这里刷状态：程序化 select 与点击走同一条路径，避免两处漏改。
    selectedId.addListener((obs, oldId, id) -> {
      updateSelection();
      if (onSelected != null) {
        onSelected.accept(id);
      }
    });
  }

  /**
   * 添加上方分区按钮。
   *
   * @param id      分区 id（唯一）
   * @param icon    图标节点
   * @param tooltip 提示文本（空 / null 表示没有）
   * @return 内部按钮，调用方可继续挂事件
   * @throws IllegalArgumentException id 重复
   */
  public FButton addItem(String id, Node icon, String tooltip) {
    return add(id, icon, tooltip, false, false);
  }

  /**
   * 添加底部工具按钮（第一次调用时自动在上方插一条短分隔线）。
   *
   * @param id      工具 id（唯一）
   * @param icon    图标节点
   * @param tooltip 提示文本
   * @return 内部按钮
   * @throws IllegalArgumentException id 重复
   */
  public FButton addBottomItem(String id, Node icon, String tooltip) {
    return add(id, icon, tooltip, true, false);
  }

  /**
   * 添加底部独立开关（例如控制台抽屉入口）：不占互斥选中位，不熄灭当前分区高亮。
   *
   * <p>点击始终回调 {@link #setOnSelected(Consumer)}，激活态由调用方按真实面板状态通过
   * {@link #setToggleActive(String, boolean)} 同步。</p>
   *
   * @param id      项 id（唯一）
   * @param icon    图标节点
   * @param tooltip 提示文本
   * @return 内部按钮
   * @throws IllegalArgumentException id 重复
   */
  public FButton addBottomToggleItem(String id, Node icon, String tooltip) {
    return add(id, icon, tooltip, true, true);
  }

  /**
   * 实际添加逻辑。
   *
   * @param id       id
   * @param icon     图标
   * @param tooltip  提示
   * @param atBottom 是否放底部组
   * @param toggle   是否独立开关项
   * @return 按钮
   */
  private FButton add(String id, Node icon, String tooltip, boolean atBottom, boolean toggle) {
    Objects.requireNonNull(id, "id");
    if (items.containsKey(id) || toggles.containsKey(id)) {
      throw new IllegalArgumentException("activity bar id already registered: " + id);
    }

    // 按钮 32×32 居中在 44 的项里（原型 .act-btn 在 .activity 里 align-items:center，两侧各留 6）。
    // 不要放宽 max 宽：StackPane 会把子节点撑到可用宽度，激活底色就会从 32×32 变成整条 44。
    FButton button = FButton.iconOnly(icon);
    button.tooltip(tooltip);

    // 选中指示条不建节点：原型是 .act-btn.active::before（2×18、圆角 1、贴栏边缘），
    // 等价于项容器的背景层，由 base.css 按左右停靠侧给 -fx-background-insets。
    // 建一个 2 宽的 Region 反而会被 StackPane 的对齐拉去压住按钮，且半像素处会被抗锯齿摊开。
    StackPane node = new StackPane(button);
    node.getStyleClass().add("f-activity-item");
    node.setAlignment(Pos.CENTER);
    node.setMinWidth(ITEM_WIDTH);
    node.setPrefWidth(ITEM_WIDTH);
    node.setMaxWidth(ITEM_WIDTH);
    node.setMinHeight(ITEM_HEIGHT);
    node.setPrefHeight(ITEM_HEIGHT);
    node.setMaxHeight(ITEM_HEIGHT);

    button.setOnAction(event -> {
      if (toggle) {
        // 独立开关每次点击都只是一次动作，不改变左侧当前分区选中态。
        if (onSelected != null) onSelected.accept(id);
      } else if (id.equals(selectedId.get())) {
        // 再次点击当前项仍是一次动作（例如收起面板或聚焦设置页）。
        if (onSelected != null) onSelected.accept(id);
      } else {
        select(id);
      }
    });

    Item item = new Item(id, button, node);
    if (toggle) {
      toggles.put(id, item);
    } else {
      items.put(id, item);
    }

    if (atBottom) {
      ensureBottomDivider();
      bottomGroup.getChildren().add(node);
    } else {
      topOrder.add(id);
      topGroup.getChildren().add(node);
      installDragReorder(node, button, id);
    }

    // 不在添加时自动选中：活动栏只反映调用方声明的真实状态。
    // 例如右侧 Git 面板默认收起，图标就不该因为「它是第一项」而亮起。
    return button;
  }

  /**
   * 底部组第一次出现时插短分隔线。
   */
  private void ensureBottomDivider() {
    if (bottomDividerAdded) {
      return;
    }
    FDivider divider = FDivider.horizontal();
    divider.getStyleClass().add("f-activity-divider");
    divider.setMaxWidth(DIVIDER_WIDTH);
    // 原型 .activity .divider 有 margin:5px 0，叠加组内 2px 间距
    VBox.setMargin(divider, new Insets(5, 0, 5, 0));
    bottomGroup.getChildren().add(divider);
    bottomDividerAdded = true;
  }

  /**
   * 选中指定分区；id 为 null 表示清空选中。
   *
   * @param id 分区 id
   * @throws IllegalArgumentException id 不存在
   */
  public void select(String id) {
    if (id != null && !items.containsKey(id)) {
      throw new IllegalArgumentException("activity bar has no such id: " + id);
    }
    selectedId.set(id);
  }

  /**
   * 当前选中 id（只读；清空为 null）。
   *
   * @return 属性
   */
  public ReadOnlyStringProperty selectedIdProperty() {
    return selectedId.getReadOnlyProperty();
  }

  /**
   * 当前选中 id。
   *
   * @return id 或 null
   */
  public String selectedId() {
    return selectedId.get();
  }

  /**
   * 取某个分区的内部按钮。
   *
   * @param id 分区 id
   * @return 按钮；不存在时 null
   */
  public FButton item(String id) {
    Item item = items.get(id);
    if (item == null) {
      item = toggles.get(id);
    }
    return item == null ? null : item.button;
  }

  /**
   * 顶部入口当前顺序（只读副本）。
   *
   * @return id 列表
   */
  public List<String> topItemIds() {
    return List.copyOf(topOrder);
  }

  /**
   * 程序化设置顶部入口顺序（不触发顺序变化回调）。
   *
   * <p>未知 / 重复 id 会被忽略，缺失项按当前顺序补到末尾，保证不会丢入口。</p>
   *
   * @param order 目标顺序
   */
  public void setTopOrder(List<String> order) {
    if (topOrder.isEmpty()) {
      return;
    }
    LinkedHashSet<String> next = new LinkedHashSet<>();
    if (order != null) {
      for (String id : order) {
        if (id != null && topOrder.contains(id)) {
          next.add(id);
        }
      }
    }
    next.addAll(topOrder);
    List<String> target = new ArrayList<>(next);
    if (target.equals(topOrder)) {
      return;
    }
    applyTopOrder(target);
  }

  /**
   * 移动一个顶部入口到目标下标（会触发顺序变化回调）。
   *
   * @param id          入口 id
   * @param targetIndex 目标下标，自动夹到合法范围
   * @return true 表示顺序发生了变化
   */
  public boolean moveTopItem(String id, int targetIndex) {
    int from = topOrder.indexOf(id);
    if (from < 0) {
      return false;
    }
    int target = Math.max(0, Math.min(topOrder.size() - 1, targetIndex));
    if (from == target) {
      return false;
    }
    topOrder.remove(from);
    topOrder.add(target, id);
    applyTopOrder(List.copyOf(topOrder));
    if (onOrderChanged != null) {
      onOrderChanged.accept(List.copyOf(topOrder));
    }
    return true;
  }

  /**
   * 设置顶部入口顺序变化回调（拖拽或 {@link #moveTopItem(String, int)} 触发）。
   *
   * @param callback 回调，可为 null
   */
  public void setOnOrderChanged(Consumer<List<String>> callback) {
    this.onOrderChanged = callback;
  }

  /**
   * 按顺序重排顶部组节点。
   *
   * @param order 合法且完整的顺序
   */
  private void applyTopOrder(List<String> order) {
    topOrder.clear();
    topOrder.addAll(order);
    List<Node> ordered = new ArrayList<>(topOrder.size());
    for (String id : topOrder) {
      Item item = items.get(id);
      if (item != null) {
        ordered.add(item.node);
      }
    }
    topGroup.getChildren().setAll(ordered);
  }

  /**
   * 顶部入口拖拽排序：按下时先记录起点，移动超过阈值后生成悬浮影和占位块，
   * 指针越过其它图标中线时占位块实时换位；松开或 Esc 时落位并恢复按钮状态。
   *
   * <p>用场景级鼠标过滤器而不是 JavaFX Dragboard：拖拽期间节点会重排，节点级手势容易中断，
   * 也容易出现按钮 release 丢失、{@code :pressed} 卡住的问题。</p>
   *
   * @param node   项容器
   * @param button 内部按钮
   * @param id     入口 id
   */
  private void installDragReorder(StackPane node, FButton button, String id) {
    node.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
      if (event.getButton() != MouseButton.PRIMARY || dragItemId != null
          || !topOrder.contains(id)) {
        return;
      }
      event.consume();
      beginPress(id, node, button, event);
    });
  }

  /**
   * 记录按压起点并安装场景级过滤器；此阶段还不算拖动，不改变布局。
   */
  private void beginPress(String id, StackPane node, FButton button, MouseEvent event) {
    Item item = items.get(id);
    if (item == null) {
      return;
    }
    dragItemId = id;
    dragItem = item;
    dragStartSceneX = event.getSceneX();
    dragStartSceneY = event.getSceneY();
    Bounds bounds = node.localToScene(node.getBoundsInLocal());
    dragGrabOffsetX = bounds == null ? ITEM_WIDTH / 2.0 : event.getSceneX() - bounds.getMinX();
    dragGrabOffsetY = bounds == null ? ITEM_HEIGHT / 2.0 : event.getSceneY() - bounds.getMinY();
    dragActive = false;
    // Node 在事件派发前会把 :pressed 挂到目标及祖先；这里显式置位，结束时统一清掉。
    node.pseudoClassStateChanged(PRESSED, true);
    button.pseudoClassStateChanged(PRESSED, true);
    button.disarm();
    if (button.getTooltip() != null) {
      button.getTooltip().hide();
    }
    installDragFilters();
  }

  /**
   * 挂场景级拖动 / 松开 / 兜底移动 / Esc 过滤器。
   */
  private void installDragFilters() {
    Scene scene = getScene();
    if (scene == null || dragFiltersInstalled) {
      return;
    }
    if (dragFilter == null) {
      dragFilter = this::handleDrag;
      dragReleaseFilter = this::handleDragRelease;
      dragStrayMoveFilter = this::handleStrayMove;
      dragCancelFilter = this::handleDragKey;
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
   * 场景级拖动：过阈值后建拖影 / 占位，随后每帧跟随指针并实时移动占位块。
   */
  private void handleDrag(MouseEvent event) {
    if (dragItemId == null) {
      return;
    }
    if (!event.isPrimaryButtonDown()) {
      finishDrag(false);
      return;
    }
    double dx = event.getSceneX() - dragStartSceneX;
    double dy = event.getSceneY() - dragStartSceneY;
    if (!dragActive) {
      if (Math.hypot(dx, dy) < DRAG_THRESHOLD) {
        event.consume();
        return;
      }
      if (dragItem == null) {
        finishDrag(false);
        return;
      }
      startDragVisual(dragItem);
    }
    updateGhost(event.getSceneX(), event.getSceneY());
    movePlaceholder(event.getSceneY());
    event.consume();
  }

  /**
   * 场景级松开：拖动过则落位；没真正拖动过且指针仍在项内则触发一次普通点击。
   */
  private void handleDragRelease(MouseEvent event) {
    if (dragItemId == null) {
      return;
    }
    if (event.getButton() != MouseButton.PRIMARY) {
      return;
    }
    Item item = dragItem;
    boolean click = !dragActive && item != null
        && inside(item.node, event.getSceneX(), event.getSceneY());
    finishDrag(false);
    event.consume();
    if (click) {
      item.button.fire();
    }
  }

  /**
   * 兜底：松开发生在窗口外时可能收不到 MOUSE_RELEASED，用无按键的 MOUSE_MOVED 收尾。
   */
  private void handleStrayMove(MouseEvent event) {
    if (dragItemId != null && !event.isPrimaryButtonDown()) {
      finishDrag(false);
    }
  }

  /**
   * Esc 取消拖动，顺序回到按下时的位置。
   */
  private void handleDragKey(KeyEvent event) {
    if (dragItemId == null || event.getCode() != KeyCode.ESCAPE) {
      return;
    }
    finishDrag(true);
    event.consume();
  }

  /**
   * 开始拖动视觉：快照做悬浮拖影和半透明占位块；原项留在场景图里但不可见、不参与布局。
   */
  private void startDragVisual(Item item) {
    dragOriginIndex = topGroup.getChildren().indexOf(item.node);
    item.button.pseudoClassStateChanged(PRESSED, false);
    item.node.pseudoClassStateChanged(PRESSED, false);
    Image shot = snapshotOf(item.node);
    double width = shot != null ? shot.getWidth() : ITEM_WIDTH;
    double height = shot != null ? shot.getHeight() : ITEM_HEIGHT;

    StackPane ghost = new StackPane(visualOf(shot, item));
    ghost.getStyleClass().add("f-activity-ghost");
    ghost.setMinSize(width, height);
    ghost.setPrefSize(width, height);
    ghost.setMaxSize(width, height);
    ghost.setManaged(false);
    ghost.setMouseTransparent(true);
    ghost.setPickOnBounds(false);
    Color shadow = FxThemeColors.color(getScene(), "-fx-fableui-drag-shadow", Color.TRANSPARENT);
    ghost.setEffect(new DropShadow(BlurType.GAUSSIAN, shadow, 12, 0.2, 0, 4));
    dragGhost = ghost;
    getChildren().add(ghost);

    StackPane placeholder = new StackPane(visualOf(shot, item));
    placeholder.getStyleClass().add("f-activity-placeholder");
    placeholder.setMinSize(width, height);
    placeholder.setPrefSize(width, height);
    placeholder.setMaxSize(width, height);
    placeholder.setMouseTransparent(true);
    dragPlaceholder = placeholder;

    int at = Math.max(0, Math.min(dragOriginIndex, topGroup.getChildren().size()));
    topGroup.getChildren().add(at, placeholder);
    item.node.setManaged(false);
    item.node.setVisible(false);
    if (getScene() != null) {
      getScene().setCursor(Cursor.CLOSED_HAND);
    }
    dragActive = true;
  }

  /**
   * 指针越过其它顶部图标中线时，把占位块挪到对应槽位，其它图标自动让开 / 合拢。
   */
  private void movePlaceholder(double sceneY) {
    if (dragPlaceholder == null) {
      return;
    }
    double localY = topGroup.sceneToLocal(0, sceneY).getY();
    List<Node> others = new ArrayList<>();
    for (Node node : topGroup.getChildren()) {
      if (node != dragPlaceholder && node.isManaged()) {
        others.add(node);
      }
    }
    int slot = 0;
    for (Node node : others) {
      if (node.getBoundsInParent().getCenterY() < localY) {
        slot++;
      }
    }
    topGroup.getChildren().remove(dragPlaceholder);
    if (slot >= others.size()) {
      int index = others.isEmpty() ? topGroup.getChildren().size()
          : topGroup.getChildren().indexOf(others.get(others.size() - 1)) + 1;
      topGroup.getChildren().add(Math.min(index, topGroup.getChildren().size()), dragPlaceholder);
    } else {
      topGroup.getChildren().add(topGroup.getChildren().indexOf(others.get(slot)), dragPlaceholder);
    }
  }

  /**
   * 把悬浮拖影摆到指针下方（保持按下时的抓取偏移）。
   */
  private void updateGhost(double sceneX, double sceneY) {
    if (dragGhost == null) {
      return;
    }
    dragGhost.autosize();
    Point2D local = sceneToLocal(sceneX, sceneY);
    dragGhost.setLayoutX(local.getX() - dragGrabOffsetX);
    dragGhost.setLayoutY(local.getY() - dragGrabOffsetY);
  }

  /**
   * 结束拖动：把原项放回占位处（Esc 回原位），移除拖影 / 占位并清理按压态。
   *
   * @param cancel true 表示 Esc 取消
   */
  private void finishDrag(boolean cancel) {
    Item item = dragItem;
    if (item != null) {
      if (dragActive && dragPlaceholder != null) {
        int target = cancel ? dragOriginIndex : topGroup.getChildren().indexOf(dragPlaceholder);
        topGroup.getChildren().remove(dragPlaceholder);
        dragPlaceholder = null;
        topGroup.getChildren().remove(item.node);
        if (target < 0) {
          target = topGroup.getChildren().size();
        }
        topGroup.getChildren().add(Math.min(target, topGroup.getChildren().size()), item.node);
        syncTopOrderFromChildren(!cancel);
      } else if (dragPlaceholder != null) {
        topGroup.getChildren().remove(dragPlaceholder);
        dragPlaceholder = null;
      }
      item.node.setManaged(true);
      item.node.setVisible(true);
      // 拖拽期间 release 被场景过滤器接管，必须手动清掉 pressed / armed，防止图标卡在按下态。
      item.node.pseudoClassStateChanged(PRESSED, false);
      item.button.pseudoClassStateChanged(PRESSED, false);
      item.button.disarm();
    }
    if (dragGhost != null) {
      getChildren().remove(dragGhost);
      dragGhost = null;
    }
    if (getScene() != null) {
      getScene().setCursor(null);
    }
    dragActive = false;
    dragItemId = null;
    dragItem = null;
    uninstallDragFilters();
  }

  /**
   * 按 topGroup 子节点顺序同步 topOrder，并在顺序变化时通知调用方。
   */
  private void syncTopOrderFromChildren(boolean notify) {
    List<String> ordered = new ArrayList<>();
    for (Node child : topGroup.getChildren()) {
      for (Item item : items.values()) {
        if (item.node == child) {
          ordered.add(item.id);
          break;
        }
      }
    }
    for (String id : topOrder) {
      if (!ordered.contains(id)) {
        ordered.add(id);
      }
    }
    boolean changed = !ordered.equals(topOrder);
    topOrder.clear();
    topOrder.addAll(ordered);
    if (changed && notify && onOrderChanged != null) {
      onOrderChanged.accept(List.copyOf(topOrder));
    }
  }

  /**
   * 给项容器拍快照（拖影与占位共用）。
   */
  private Image snapshotOf(StackPane node) {
    try {
      SnapshotParameters params = new SnapshotParameters();
      params.setFill(Color.TRANSPARENT);
      return node.snapshot(params, null);
    } catch (RuntimeException | Error snapshotFailed) {
      return null;
    }
  }

  /**
   * 快照 → 显示节点；快照失败时退化成纯文字提示块。
   */
  private Node visualOf(Image shot, Item item) {
    if (shot != null) {
      return new ImageView(shot);
    }
    String tip = item.button.getTooltip() == null ? "" : item.button.getTooltip().getText();
    Label fallback = new Label(tip);
    fallback.getStyleClass().add("f-activity-ghost-fallback");
    return fallback;
  }

  /**
   * 场景坐标是否落在项容器内。
   */
  private static boolean inside(Node node, double sceneX, double sceneY) {
    Bounds bounds = node.localToScene(node.getBoundsInLocal());
    return bounds != null && bounds.contains(sceneX, sceneY);
  }

  /**
   * 设置独立开关项的激活态（与当前分区选中态互不影响）。
   *
   * @param id     开关项 id
   * @param active true 表示亮起
   */
  public void setToggleActive(String id, boolean active) {
    Item item = toggles.get(id);
    if (item == null) {
      return;
    }
    item.node.pseudoClassStateChanged(ACTIVE, active);
    item.button.setActive(active);
  }

  /**
   * 设置选中回调（与 {@link #selectedIdProperty()} 等价，便于不写监听器）。
   *
   * @param callback 回调，可为 null
   */
  public void setOnSelected(Consumer<String> callback) {
    this.onSelected = callback;
  }

  /**
   * 按当前 id 刷新所有项的激活态。
   */
  private void updateSelection() {
    String current = selectedId.get();
    for (Item item : items.values()) {
      boolean active = item.id.equals(current);
      item.node.pseudoClassStateChanged(ACTIVE, active);
      item.button.setActive(active);
    }
  }

  /**
   * 活动栏项：id + 内部按钮 + 项容器（承载指示条）。
   *
   * @param id     分区 id
   * @param button 图标按钮
   * @param node   项容器
   */
  private record Item(String id, FButton button, StackPane node) {
  }
}
