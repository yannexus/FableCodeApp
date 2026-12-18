package com.fableui.ui.components;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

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
      topGroup.getChildren().add(node);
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
