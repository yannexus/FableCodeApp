package com.fablecode.ui.components;

import com.fablecode.ui.theme.FxThemeColors;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Popup;
import javafx.stage.Window;

/**
 * 浮层菜单 / 气泡容器：圆角 8、内边距 5、贴边自动翻转、点外部关闭、Esc 关闭。
 *
 * <p>
 * 它是 {@link Popup} 的薄封装，不是 Node：内容由调用方给（标题、菜单行、分隔线、任意节点都行）。
 * 外层多留 16px 透明边给阴影，所以 {@link #show(Node)} 的视觉位置仍然紧贴锚点。
 * 样式表从锚点所在场景复制，主题 token 才能在浮层里解析。
 * </p>
 *
 * <pre>{@code
 * FPopover pop = new FPopover();
 * pop.addTitle("切换到分支");
 * pop.addItem("main").checked(true);
 * pop.addItem("feature/b3").shortcut("⌘1");
 * pop.addSeparator();
 * pop.addItem("新建分支…", null, this::createBranch);
 * branchButton.setOnAction(event -> pop.show(branchButton));
 * }</pre>
 */
public class FPopover extends Popup {

  /** 透明边（给 DropShadow 留空间）。 */
  private static final double SHADOW_PAD = 16;

  /** 阴影半径。 */
  private static final double SHADOW_RADIUS = 24;

  /** 阴影 y 偏移。 */
  private static final double SHADOW_OFFSET_Y = 10;

  /** 菜单行下方间距。 */
  private static final double SHOW_GAP = 4;

  /** 最小宽度（保证快捷键 / 勾选有贴右空间）。 */
  private static final double MIN_WIDTH = 180;

  /** 菜单卡片。 */
  private final VBox card = new VBox();

  /** 透明外框（阴影空间）。 */
  private final StackPane holder = new StackPane(card);

  /** 内容列。 */
  private final VBox body = new VBox();

  /**
   * 构造。
   */
  public FPopover() {
    card.getStyleClass().addAll("root", "f-popover");
    card.setFillWidth(true);
    card.setFocusTraversable(true);
    card.setMinWidth(MIN_WIDTH);
    card.setMaxHeight(Region.USE_PREF_SIZE);
    body.getStyleClass().add("f-popover-body");
    card.getChildren().add(body);

    holder.setPadding(new Insets(SHADOW_PAD));
    holder.setPickOnBounds(false);

    getContent().add(holder);
    setAutoFix(true);
    setAutoHide(true);
    setHideOnEscape(true);
    setConsumeAutoHidingEvents(false);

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
    body.getChildren().add(title);
    return this;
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
    VBox.setMargin(separator, new Insets(5, 2, 5, 2));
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
    return addNode(node);
  }

  /**
   * 清空内容。
   *
   * @return this
   */
  public FPopover clear() {
    body.getChildren().clear();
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
   * @param width 宽度（&lt;=0 表示按内容自适应）
   * @return this
   */
  public FPopover width(double width) {
    if (width > 0) {
      double actual = Math.max(MIN_WIDTH, width);
      card.setMinWidth(actual);
      card.setPrefWidth(actual);
      card.setMaxWidth(actual);
    } else {
      card.setMinWidth(MIN_WIDTH);
      card.setPrefWidth(Region.USE_COMPUTED_SIZE);
      card.setMaxWidth(Region.USE_PREF_SIZE);
    }
    return this;
  }

  /**
   * 贴在锚点下方显示（空间不够时自动翻转）。
   *
   * @param anchor 锚点节点
   */
  public void show(Node anchor) {
    if (anchor == null || anchor.getScene() == null || anchor.getScene().getWindow() == null) {
      return;
    }
    Bounds bounds = anchor.localToScreen(anchor.getBoundsInLocal());
    if (bounds == null) {
      return;
    }
    prepare(anchor.getScene());
    super.show(anchor, bounds.getMinX() - SHADOW_PAD,
        bounds.getMaxY() + SHOW_GAP - SHADOW_PAD);
    focusFirst();
  }

  /**
   * 在屏幕坐标处显示（右键菜单用）。
   *
   * @param anchor  锚点节点（只用来拿 owner / 样式表）
   * @param screenX 屏幕 x
   * @param screenY 屏幕 y
   */
  public void showAt(Node anchor, double screenX, double screenY) {
    if (anchor == null || anchor.getScene() == null || anchor.getScene().getWindow() == null) {
      return;
    }
    prepare(anchor.getScene());
    super.show(anchor.getScene().getWindow(), screenX - SHADOW_PAD, screenY - SHADOW_PAD);
    focusFirst();
  }

  /**
   * 在屏幕坐标处显示（已拿到 owner 时用）。
   *
   * @param owner   宿主窗口
   * @param screenX 屏幕 x
   * @param screenY 屏幕 y
   */
  public void showAt(Window owner, double screenX, double screenY) {
    if (owner == null) {
      return;
    }
    prepare(owner.getScene());
    super.show(owner, screenX - SHADOW_PAD, screenY - SHADOW_PAD);
    focusFirst();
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
   * 让第一枚可用菜单行拿到焦点。
   */
  private void focusFirst() {
    Platform.runLater(() -> {
      for (PopoverItem item : items()) {
        if (!item.isDisabled() && item.isVisible()) {
          item.requestFocus();
          return;
        }
      }
      card.requestFocus();
    });
  }

  /**
   * 复制锚点场景的样式表并准备阴影。
   *
   * @param scene 锚点场景（可为 null）
   */
  private void prepare(Scene scene) {
    if (scene != null) {
      holder.getStylesheets().setAll(scene.getStylesheets());
    }
    DropShadow shadow = new DropShadow();
    shadow.setRadius(SHADOW_RADIUS);
    shadow.setOffsetY(SHADOW_OFFSET_Y);
    shadow.setColor(FxThemeColors.color(scene, "-fx-fablex-drag-shadow",
        Color.TRANSPARENT));
    card.setEffect(shadow);
  }

  /**
   * 键盘导航：上下 / Home / End / Esc。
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
    if (code != KeyCode.UP && code != KeyCode.DOWN && code != KeyCode.HOME
        && code != KeyCode.END) {
      return;
    }
    List<PopoverItem> enabled = items().stream()
        .filter(item -> !item.isDisabled() && item.isVisible())
        .toList();
    if (enabled.isEmpty()) {
      return;
    }
    int current = -1;
    for (int index = 0; index < enabled.size(); index++) {
      if (enabled.get(index).isFocused()) {
        current = index;
        break;
      }
    }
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
    enabled.get(next).requestFocus();
    event.consume();
  }
}
