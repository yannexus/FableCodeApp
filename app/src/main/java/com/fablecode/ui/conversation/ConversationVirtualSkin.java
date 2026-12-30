package com.fablecode.ui.conversation;

import java.util.BitSet;
import java.util.List;
import javafx.event.EventHandler;
import javafx.geometry.BoundingBox;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SkinBase;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

/**
 * 长会话专用滚动皮肤：在同一个布局趟里测高、窗口化物化、摆放并发布滚动条位置。
 *
 * <p>全部行几何仍只认消息列的实际子节点几何；与宿主之间只通过 {@link Host}
 * 读写跟底 / 程序化滚动等会话状态，保持原有事件时序与像素锚点语义。</p>
 */
final class ConversationVirtualSkin extends SkinBase<ScrollPane> {

  /** 皮肤与 {@link ConversationView} 之间的状态访问口。 */
  interface Host {
    boolean following();

    void setFollowing(boolean value);

    boolean programmaticScroll();

    void setProgrammaticScroll(boolean value);

    boolean scrollbarDragging();

    void includeLiveRows(BitSet desired);

    BitSet pinSelectionRows(BitSet desired);

    void rebuildChildren(BitSet desired);

    void updateJump();
  }

  /** 裁剪区域与独立滑块。 */
  private final StackPane viewport = new StackPane();
  private final Rectangle clip = new Rectangle();
  private final ScrollBar bar = new ScrollBar();
  private final ScrollPane scroll;
  private final StackPane holder;
  private final VBox thread;
  private final Node activityRow;
  private final List<ConversationRow> rows;
  private final BitSet materialized;
  private final Host host;

  /** 当前帧的行坐标、偏移与总高。 */
  private double[] tops = {};
  private double offset;
  private double contentHeight;
  /** 下一帧待消费的像素增量或滚动条比例。 */
  private double delta;
  private double target = Double.NaN;
  /** 屏蔽测量与摆放过程中的重复布局请求。 */
  private boolean layingOut;
  /** 手势开始时的坐标映射以及滑块请求位置。 */
  private double[] dragTops;
  private double dragRange;
  private double dragStartOffset;
  private double dragStartRatio;
  private double thumbValue = Double.NaN;
  /** 控件上的输入监听，切回普通会话时解绑。 */
  private final EventHandler<KeyEvent> keys = this::key;
  private final EventHandler<ScrollEvent> wheels = this::wheel;

  ConversationVirtualSkin(ScrollPane scroll, StackPane holder, VBox thread, Node activityRow,
      List<ConversationRow> rows, BitSet materialized, Host host) {
    super(scroll);
    this.scroll = scroll;
    this.holder = holder;
    this.thread = thread;
    this.activityRow = activityRow;
    this.rows = rows;
    this.materialized = materialized;
    this.host = host;
    viewport.getStyleClass().setAll("viewport");
    viewport.setClip(clip);
    holder.setManaged(false);
    viewport.getChildren().add(holder);
    bar.setOrientation(Orientation.VERTICAL);
    bar.setMax(1);
    bar.setFocusTraversable(false);
    bar.setUnitIncrement(0.01);
    bar.setBlockIncrement(0.1);
    bar.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
      dragTops = tops;
      dragRange = range();
      dragStartOffset = offset;
      dragStartRatio = bar.getValue();
    });
    bar.valueProperty().addListener((obs, old, value) -> {
      if (!host.programmaticScroll()) {
        thumbValue = host.scrollbarDragging() ? value.doubleValue() : Double.NaN;
        request(value.doubleValue());
      }
    });
    scroll.addEventHandler(ScrollEvent.SCROLL, wheels);
    scroll.addEventHandler(KeyEvent.KEY_PRESSED, keys);
    getChildren().setAll(viewport, bar);
  }

  @Override
  public void dispose() {
    scroll.removeEventHandler(ScrollEvent.SCROLL, wheels);
    scroll.removeEventHandler(KeyEvent.KEY_PRESSED, keys);
    viewport.getChildren().clear();
    holder.setManaged(true);
    getChildren().removeAll(viewport, bar);
    super.dispose();
  }

  /** 接收公开属性上的拖选与程序化跳转。 */
  void acceptValue(double value, boolean user) {
    if (!user && host.following()) {
      scroll.requestLayout();
      return;
    }
    thumbValue = Double.NaN;
    request(value);
  }

  /** 记录跳转，立即更新跟底意图，避免同帧收到的新消息抢回位置。 */
  private void request(double value) {
    target = Math.clamp(value, 0, 1);
    delta = 0;
    host.setFollowing(target == 1 || range() > 0
        && (1 - target) * range() <= ConversationScrollGeometry.BOTTOM_TOLERANCE_PX);
    scroll.requestLayout();
  }

  private void move(double pixels) {
    thumbValue = Double.NaN;
    delta += pixels;
    host.setFollowing(pixels > 0
        && offset + delta >= range() - ConversationScrollGeometry.BOTTOM_TOLERANCE_PX);
    scroll.requestLayout();
  }

  /** 显式回底或换会话时丢弃旧位置的输入与滑块映射。 */
  void resetInput() {
    dragTops = null;
    thumbValue = Double.NaN;
    target = Double.NaN;
    delta = 0;
  }

  private void wheel(ScrollEvent event) {
    if (!event.isShiftDown() && event.getDeltaY() != 0) {
      move(-event.getDeltaY());
      event.consume();
    }
  }

  private void key(KeyEvent event) {
    if (event.getTarget() != scroll || event.isShortcutDown() || event.isAltDown()) {
      return;
    }
    switch (event.getCode()) {
      case UP -> move(-40);
      case DOWN -> move(40);
      case PAGE_UP -> move(-viewport.getHeight());
      case PAGE_DOWN -> move(viewport.getHeight());
      case HOME -> request(0);
      case END -> request(1);
      default -> { return; }
    }
    event.consume();
  }

  @Override
  protected void layoutChildren(double x, double y, double width, double height) {
    if (width <= 0 || height <= 0 || rows.isEmpty()) {
      return;
    }
    layingOut = true;
    try {
      layoutViewport(x, y, width, height);
    } finally {
      layingOut = false;
    }
  }

  /** 先按已提交的坐标解释输入，再测量本帧所有将显示的行。 */
  private void layoutViewport(double x, double y, double width, double height) {
    double barWidth = snapSizeX(bar.prefWidth(-1));
    double viewWidth = Math.max(0, width - barWidth);
    double columnWidth = Math.min(viewWidth, thread.maxWidth(-1));
    double innerWidth = Math.max(0, columnWidth - thread.snappedLeftInset()
        - thread.snappedRightInset());
    double spacing = thread.snapSpaceY(thread.getSpacing());
    double[] next = new double[rows.size() + 1];
    double total = geometry(next, spacing, innerWidth);
    double[] basis = tops.length < 2 ? next : tops;
    double requested = offset + delta;
    if (!Double.isNaN(target)) {
      if (!Double.isNaN(thumbValue) && dragTops != null && dragTops.length > 1) {
        basis = dragTops;
        requested = dragOffset(target) + delta;
      } else {
        requested = target * (tops.length < 2 ? Math.max(0, total - height) : range()) + delta;
      }
    }
    int anchor = Math.min(rows.size() - 1, rowAt(basis, requested));
    double inRow = requested - basis[anchor];
    boolean atTop = requested <= 0;
    BitSet desired = new BitSet();
    host.includeLiveRows(desired);
    BitSet measured = new BitSet();
    while (true) {
      offset = host.following() ? Math.max(0, total - height) : atTop ? 0 : Math.clamp(
          next[anchor] + Math.min(inRow, next[anchor + 1] - next[anchor]),
          0, Math.max(0, total - height));
      desired.set(Math.max(0, rowAt(next, offset) - ConversationScrollGeometry.WINDOW_OVERSCAN_ROWS),
          Math.min(rows.size(), rowAt(next, offset + height)
              + ConversationScrollGeometry.WINDOW_OVERSCAN_ROWS + 1));
      desired = host.pinSelectionRows(desired);
      if (!desired.equals(materialized)) {
        host.rebuildChildren(desired);
      }
      BitSet pending = (BitSet) desired.clone();
      pending.andNot(measured);
      if (pending.isEmpty()) {
        break;
      }
      thread.applyCss();
      for (int index = pending.nextSetBit(0); index >= 0; index = pending.nextSetBit(index + 1)) {
        ConversationRow row = rows.get(index);
        if (row.node != null) {
          row.height = nodeHeight(row.node, innerWidth);
        }
      }
      measured.or(pending);
      total = geometry(next, spacing, innerWidth);
    }

    viewport.resizeRelocate(x, y, viewWidth, height);
    clip.setWidth(viewWidth);
    clip.setHeight(height);
    holder.resizeRelocate(0, -snapPositionY(offset), viewWidth, total);
    thread.resizeRelocate(snapPositionX((viewWidth - columnWidth) / 2), 0, columnWidth, total);
    for (int index = materialized.nextSetBit(0); index >= 0;
         index = materialized.nextSetBit(index + 1)) {
      ConversationRow row = rows.get(index);
      if (row.node != null) {
        place(row.node, innerWidth, next[index], row.height());
      }
    }
    if (activityRow.getParent() == thread) {
      place(activityRow, innerWidth, next[rows.size()], nodeHeight(activityRow, innerWidth));
    }
    tops = next;
    contentHeight = total;
    if (!host.scrollbarDragging()) {
      dragTops = null;
    }
    target = Double.NaN;
    delta = 0;
    publish(x, y, width, height, viewWidth, barWidth);
  }

  /** 行距和像素取整同时用于摆放与位置查询。 */
  private double geometry(double[] next, double spacing, double width) {
    next[0] = thread.snappedTopInset();
    for (int i = 0; i < rows.size(); i++) {
      next[i + 1] = next[i] + thread.snapSizeY(rows.get(i).height()) + spacing;
    }
    return next[rows.size()] + thread.snappedBottomInset()
        + (activityRow.getParent() == thread ? nodeHeight(activityRow, width) : -spacing);
  }

  /** 测高和摆放使用同一宽度。 */
  private double nodeHeight(Node node, double width) {
    double actualWidth = Math.min(width, node.maxWidth(-1));
    return thread.snapSizeY(Math.clamp(node.prefHeight(actualWidth), node.minHeight(actualWidth),
        Math.max(node.minHeight(actualWidth), node.maxHeight(actualWidth))));
  }

  private void place(Node node, double width, double y, double height) {
    node.resizeRelocate(thread.snappedLeftInset(), y, Math.min(width, node.maxWidth(-1)), height);
    if (node instanceof javafx.scene.Parent parent) {
      parent.layout();
    }
  }

  /** 发布兼容属性与滑块位置，跳过用户输入监听。 */
  private void publish(double x, double y, double width, double height, double viewWidth,
                       double barWidth) {
    boolean previous = host.programmaticScroll();
    host.setProgrammaticScroll(true);
    try {
      scroll.setViewportBounds(new BoundingBox(0, 0, viewWidth, height));
      double ratio = range() > 0 ? offset / range() : 1;
      scroll.setVvalue(ratio);
      bar.setVisible(range() > 0);
      if (!host.scrollbarDragging() && Double.isNaN(thumbValue)) {
        bar.setVisibleAmount(Math.min(1, height / contentHeight));
      }
      bar.setValue(host.following() || Double.isNaN(thumbValue) ? ratio : thumbValue);
      bar.resizeRelocate(x + width - barWidth, y, barWidth, height);
    } finally {
      host.setProgrammaticScroll(previous);
    }
    host.updateJump();
    if (ConversationScrollTrace.on()) {
      ConversationScrollTrace.debug(
          "layout after following={0} v={1} content={2} viewport={3} offset={4}",
          host.following(), scroll.getVvalue(), contentHeight, height, offset);
    }
  }

  /** 从抓住的位置向两端映射，重新抓住滑块时不会改变当前阅读位置。 */
  private double dragOffset(double ratio) {
    return ConversationScrollGeometry.dragOffset(ratio, dragStartRatio, dragStartOffset, dragRange);
  }

  private int rowAt(double[] coordinates, double position) {
    return ConversationScrollGeometry.rowAt(coordinates, position);
  }

  private double range() {
    return Math.max(0, contentHeight - viewport.getHeight());
  }

  boolean isLayingOut() {
    return layingOut;
  }

  double contentHeight() {
    return contentHeight;
  }
}
