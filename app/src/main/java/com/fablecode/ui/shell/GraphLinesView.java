package com.fablecode.ui.shell;

import com.fablecode.git.CommitGraph;
import com.fablecode.git.GitHistory;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FileActions;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntConsumer;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.CubicCurve;
import javafx.scene.shape.Line;
import javafx.scene.shape.Shape;

/**
 * 提交图的虚拟化列表：固定行高，只保留视口附近的行。
 *
 * <p>与 {@link DiffLinesView} 同一套窗口化思路，区别是每行左侧是一列自绘的泳道图（线段 + 节点），
 * 右侧是主题 + 参考胶囊 / 日期。图形按 {@link CommitGraph.Row} 的线段画，行与行之间只靠
 * 「上一行底部 = 下一行顶部」对齐，因此每行都是自包含的。</p>
 *
 * <p>面板最窄 240、最宽 400：行内容按两行排（主题在上、胶囊与日期在下），窄栏里也不挤掉分支名；
 * 作者与完整 hash 进 tooltip。图形是装饰，线段与节点不参与鼠标命中。</p>
 */
final class GraphLinesView extends Pane {

  /** 行高：两行文字（12.5 + 10.5）加行距，取 34。 */
  static final double ROW_HEIGHT = 34;

  /** 单根泳道宽度。 */
  static final double LANE_WIDTH = 12;

  /** 图形列左右留白（节点半径 + 描边不贴边）。 */
  static final double LANE_PAD = 10;

  /** 视口上下各多渲染几行，快速滚动时不露白。 */
  private static final int OVERSCAN = 4;

  /** 最多显示几个参考胶囊，其余折成 {@code +N}。 */
  private static final int MAX_CHIPS = 2;

  /** 胶囊的最大宽度：远端分支名可能很长，超出省略。 */
  private static final double CHIP_MAX_WIDTH = 92;

  /** 日期列宽。 */
  private static final double DATE_WIDTH = 62;

  /** 日期格式：绝对日期，避免「3 天前」这类需要复数 / 本地化的相对文案。 */
  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault());

  /** 选中伪类：与文件树同名，样式可共用选择器。 */
  private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

  /** 外侧滚动容器；视口高度与滚动位置都从它读取。 */
  private final FScrollPane scroll;

  /** 已建好的行，按行号索引。 */
  private final TreeMap<Integer, HBox> rows = new TreeMap<>();

  /** 布局结果。 */
  private List<CommitGraph.Row> data = List.of();

  /** 全图泳道数（图形列宽度 = 泳道数 × 泳道宽）。 */
  private int laneCount;

  /** 当前选中行；-1 表示没有选中。 */
  private int selected = -1;

  /** 选中变化回调（键盘导航与点击都走它）。 */
  private IntConsumer onSelect = index -> { };

  /** 激活回调：双击或 Enter 打开提交详情。 */
  private IntConsumer onActivate = index -> { };

  /** 行右键菜单：与 Git 面板文件行共用 FPopover 外观。 */
  private final FPopover rowMenu = new FPopover().group("git-graph-row");

  /**
   * 构造。
   *
   * @param scroll 承载本视图的滚动容器
   */
  GraphLinesView(FScrollPane scroll) {
    this.scroll = scroll;
    getStyleClass().add("fx-graph-lines");
    setFocusTraversable(true);
    setOnMousePressed(event -> requestFocus());
    setOnKeyPressed(event -> {
      if (handleKey(event.getCode())) {
        event.consume();
      }
    });
    scroll.vvalueProperty().addListener((observable, oldValue, newValue) -> requestLayout());
    scroll.viewportBoundsProperty().addListener((observable, oldValue, newValue) -> requestLayout());
  }

  /**
   * 设置选中变化回调。
   *
   * @param value 回调（参数是行号）
   */
  void setOnSelect(IntConsumer value) {
    onSelect = value == null ? index -> { } : value;
  }

  /**
   * 设置激活回调（双击 / Enter）。
   *
   * @param value 回调（参数是行号）
   */
  void setOnActivate(IntConsumer value) {
    onActivate = value == null ? index -> { } : value;
  }

  /**
   * 装载布局结果。
   *
   * @param value 行；{@code null} 视为空
   */
  void setRows(List<CommitGraph.Row> value) {
    data = value == null ? List.of() : value;
    laneCount = Math.max(1, CommitGraph.maxLanes(data));
    selected = -1;
    clearRows();
    requestLayout();
    scroll.requestLayout();
  }

  /** 总行数（回归用）。 */
  int totalRowCount() {
    return data.size();
  }

  /** 已物化的行数（回归用）。 */
  int renderedRowCount() {
    return rows.size();
  }

  /** 第一行可见行号（从 0 开始，回归用）。 */
  int firstRenderedRow() {
    return rows.isEmpty() ? -1 : rows.firstKey();
  }

  /** 最后一行可见行号（从 0 开始，回归用）。 */
  int lastRenderedRow() {
    return rows.isEmpty() ? -1 : rows.lastKey();
  }

  /** 当前选中行（回归用）。 */
  int selectedIndex() {
    return selected;
  }

  /** 当前图形列宽（回归用）。 */
  double graphWidth() {
    return LANE_PAD * 2 + laneCount * LANE_WIDTH;
  }

  /**
   * 选中一行（不滚动）。
   *
   * @param index 行号；越界按取消选中处理
   */
  void select(int index) {
    int target = index >= 0 && index < data.size() ? index : -1;
    if (target == selected) {
      return;
    }
    HBox previous = rows.get(selected);
    selected = target;
    if (previous != null) {
      previous.pseudoClassStateChanged(SELECTED, false);
    }
    HBox current = rows.get(selected);
    if (current != null) {
      current.pseudoClassStateChanged(SELECTED, true);
    }
    onSelect.accept(selected);
  }

  /**
   * 键盘导航：上下 / Home / End / 翻页。
   *
   * @param code 按键
   * @return 是否消费了这个按键
   */
  boolean handleKey(KeyCode code) {
    // Enter 只负责打开详情：它不移动选中，所以放在「有没有数据」之前也无所谓，但必须
    // 先于下面的导航 switch，否则会被当成未知按键吞掉。
    if (code == KeyCode.ENTER) {
      return activate(selected);
    }
    if (data.isEmpty()) {
      return false;
    }
    int page = Math.max(1, (int) (scroll.getViewportBounds().getHeight() / ROW_HEIGHT) - 1);
    int from = selected < 0 ? (code == KeyCode.END ? data.size() : -1) : selected;
    int target = switch (code) {
      case DOWN -> from + 1;
      case UP -> from - 1;
      case PAGE_DOWN -> from + page;
      case PAGE_UP -> from - page;
      case HOME -> 0;
      case END -> data.size() - 1;
      default -> Integer.MIN_VALUE;
    };
    if (target == Integer.MIN_VALUE) {
      return false;
    }
    select(Math.max(0, Math.min(data.size() - 1, target)));
    scrollTo(selected);
    return true;
  }

  /**
   * 激活某一行（双击 / Enter）：交给调用方读详情。
   *
   * @param index 行号
   * @return 是否真的激活了（越界 / 没有选中时为 false）
   */
  boolean activate(int index) {
    if (index < 0 || index >= data.size()) {
      return false;
    }
    onActivate.accept(index);
    return true;
  }

  /**
   * 把某一行滚进视口（已可见时不动）。
   *
   * @param index 行号
   */
  void scrollTo(int index) {
    if (index < 0 || index >= data.size()) {
      return;
    }
    Insets insets = getInsets();
    double content = insets.getTop() + insets.getBottom() + data.size() * ROW_HEIGHT;
    double viewport = scroll.getViewportBounds().getHeight();
    double scrollable = Math.max(1, content - viewport);
    double top = insets.getTop() + index * ROW_HEIGHT;
    double current = scroll.getVvalue() * scrollable;
    if (top < current) {
      scroll.setVvalue(top / scrollable);
    } else if (top + ROW_HEIGHT > current + viewport) {
      scroll.setVvalue((top + ROW_HEIGHT - viewport) / scrollable);
    }
  }

  @Override
  protected double computePrefHeight(double width) {
    Insets insets = getInsets();
    return insets.getTop() + insets.getBottom() + data.size() * ROW_HEIGHT;
  }

  @Override
  protected void layoutChildren() {
    Insets insets = getInsets();
    double viewportHeight = scroll.getViewportBounds().getHeight();
    double totalHeight = insets.getTop() + insets.getBottom() + data.size() * ROW_HEIGHT;
    double offset = scroll.getVvalue() * Math.max(0, totalHeight - viewportHeight);

    int first = Math.max(0, (int) Math.floor((offset - insets.getTop()) / ROW_HEIGHT) - OVERSCAN);
    first = Math.min(first, data.size());
    int last = Math.min(data.size(),
        (int) Math.ceil((offset + viewportHeight - insets.getTop()) / ROW_HEIGHT) + OVERSCAN);
    last = Math.max(first, last);

    boolean structureChanged = false;
    Iterator<Map.Entry<Integer, HBox>> iterator = rows.entrySet().iterator();
    while (iterator.hasNext()) {
      Map.Entry<Integer, HBox> entry = iterator.next();
      if (entry.getKey() < first || entry.getKey() >= last) {
        getChildren().remove(entry.getValue());
        iterator.remove();
        structureChanged = true;
      }
    }
    for (int index = first; index < last; index++) {
      if (!rows.containsKey(index)) {
        rows.put(index, buildRow(index));
        structureChanged = true;
      }
    }
    if (structureChanged) {
      getChildren().setAll(new ArrayList<>(rows.values()));
    }

    double width = Math.max(0, getWidth() - insets.getLeft() - insets.getRight());
    double y = insets.getTop() + first * ROW_HEIGHT;
    for (int index = first; index < last; index++, y += ROW_HEIGHT) {
      rows.get(index).resizeRelocate(insets.getLeft(), y, width, ROW_HEIGHT);
    }
  }

  /** 丢弃全部行节点。 */
  private void clearRows() {
    getChildren().removeAll(rows.values());
    rows.clear();
  }

  /** 建一行：左边泳道图，右边两行文字（主题 / 胶囊 + 日期）。 */
  private HBox buildRow(int index) {
    CommitGraph.Row row = data.get(index);
    GitHistory.Commit commit = row.commit();

    Label subject = new Label(commit.subject().isBlank()
        ? I18n.get(I18nKeys.UI_GIT_GRAPH_NO_SUBJECT) : commit.subject());
    subject.getStyleClass().add("fx-graph-subject");
    subject.setMaxWidth(Double.MAX_VALUE);
    subject.setMinWidth(0);

    HBox meta = new HBox(6);
    meta.setAlignment(Pos.CENTER_LEFT);
    meta.setMinWidth(0);
    meta.getChildren().add(chips(commit.refs()));
    meta.getChildren().add(FFlexSpacer.create());
    Label date = new Label(commit.authorTime() <= 0 ? "" : DATE.format(
        Instant.ofEpochSecond(commit.authorTime())));
    date.getStyleClass().add("fx-graph-meta");
    date.setMinWidth(DATE_WIDTH);
    date.setPrefWidth(DATE_WIDTH);
    date.setAlignment(Pos.CENTER_RIGHT);
    meta.getChildren().add(date);

    VBox text = new VBox(0, subject, meta);
    text.getStyleClass().add("fx-graph-text");
    text.setAlignment(Pos.CENTER_LEFT);
    text.setMinWidth(0);
    HBox.setHgrow(text, Priority.ALWAYS);

    HBox box = new HBox(8, graphColumn(row), text);
    box.getStyleClass().add("fx-graph-row");
    box.setAlignment(Pos.CENTER_LEFT);
    box.setMinHeight(ROW_HEIGHT);
    box.setPrefHeight(ROW_HEIGHT);
    box.setMaxHeight(ROW_HEIGHT);
    box.setPadding(new Insets(0, 10, 0, 0));
    Tooltip.install(box, new Tooltip(commit.shortHash() + " · " + commit.author()
        + (commit.subject().isBlank() ? "" : " · " + commit.subject())));
    box.pseudoClassStateChanged(SELECTED, index == selected);
    // 单击只选中，双击才打开详情：288px 宽的栏里「点一下就换视图」会让人来不及看清选中了哪条。
    box.setOnMouseClicked(event -> {
      if (event.getButton() != MouseButton.PRIMARY) {
        return;
      }
      select(index);
      requestFocus();
      if (event.getClickCount() >= 2) {
        activate(index);
      }
    });
    // 右键：点在未选中的行上时先切成选中，再弹「复制 hash」。
    box.setOnContextMenuRequested(event -> {
      select(index);
      requestFocus();
      showRowMenu(box, event.getScreenX(), event.getScreenY(), index);
      event.consume();
    });
    return box;
  }

  /**
   * 行右键菜单：复制完整 hash 到剪贴板。
   *
   * @param anchor  锚点行
   * @param screenX 屏幕 x
   * @param screenY 屏幕 y
   * @param index   行号
   */
  private void showRowMenu(Node anchor, double screenX, double screenY, int index) {
    GitHistory.Commit commit = data.get(index).commit();
    rowMenu.clear();
    rowMenu.addTitle(commit.shortHash());
    rowMenu.addItem(I18n.get(I18nKeys.UI_GIT_GRAPH_COPY_HASH), null,
        () -> FileActions.copy(commit.hash()));
    rowMenu.showAt(anchor, screenX, screenY);
  }

  /** 参考胶囊：最多两个，其余折成 {@code +N}；胶囊是装饰，不参与点击与选中。 */
  private static HBox chips(List<GitHistory.Ref> refs) {
    HBox box = new HBox(4);
    box.setAlignment(Pos.CENTER_LEFT);
    box.setMouseTransparent(true);
    if (refs == null) {
      return box;
    }
    for (int index = 0; index < Math.min(MAX_CHIPS, refs.size()); index++) {
      GitHistory.Ref ref = refs.get(index);
      Label chip = new Label(ref.name());
      chip.getStyleClass().addAll("fx-graph-chip", chipClass(ref.kind()));
      chip.setMaxWidth(CHIP_MAX_WIDTH);
      box.getChildren().add(chip);
    }
    if (refs.size() > MAX_CHIPS) {
      Label more = new Label("+" + (refs.size() - MAX_CHIPS));
      more.getStyleClass().addAll("fx-graph-chip", "fx-graph-chip-more");
      box.getChildren().add(more);
    }
    return box;
  }

  /** 参考类型对应的胶囊样式。 */
  private static String chipClass(GitHistory.RefKind kind) {
    return switch (kind) {
      case HEAD -> "fx-graph-chip-head";
      case LOCAL -> "fx-graph-chip-local";
      case REMOTE -> "fx-graph-chip-remote";
      case TAG -> "fx-graph-chip-tag";
    };
  }

  /** 泳道图：线段 + 节点，全部装饰，鼠标穿透。 */
  private Region graphColumn(CommitGraph.Row row) {
    Pane pane = new Pane();
    pane.getStyleClass().add("fx-graph-canvas");
    double width = LANE_PAD * 2 + laneCount * LANE_WIDTH;
    pane.setMinWidth(width);
    pane.setPrefWidth(width);
    pane.setMaxWidth(width);
    pane.setMinHeight(ROW_HEIGHT);
    pane.setPrefHeight(ROW_HEIGHT);
    pane.setMaxHeight(ROW_HEIGHT);
    pane.setMouseTransparent(true);

    for (CommitGraph.Segment segment : row.segments()) {
      double x1 = LANE_PAD + segment.fromLane() * LANE_WIDTH;
      double y1 = segment.fromY() * ROW_HEIGHT;
      double x2 = LANE_PAD + segment.toLane() * LANE_WIDTH;
      double y2 = segment.toY() * ROW_HEIGHT;
      Shape edge;
      if (segment.fromLane() == segment.toLane()) {
        edge = new Line(x1, y1, x2, y2);
      } else {
        // 跨泳道走 S 形：两端保持竖直切线，合并 / 分叉处不会出现折角。
        edge = new CubicCurve(x1, y1, x1, (y1 + y2) / 2, x2, (y1 + y2) / 2, x2, y2);
      }
      edge.getStyleClass().addAll("fx-graph-edge", laneClass(segment.color()));
      pane.getChildren().add(edge);
    }

    Circle node = new Circle(LANE_PAD + row.lane() * LANE_WIDTH, ROW_HEIGHT / 2,
        row.merge() ? 3.8 : 3.0);
    node.getStyleClass().addAll("fx-graph-node", laneClass(row.color()));
    if (row.merge()) {
      node.getStyleClass().add("fx-graph-node-merge");
    }
    pane.getChildren().add(node);
    return pane;
  }

  /** 泳道颜色样式类（tokens.css 的 graph-1..8，下标从 0 起）。 */
  private static String laneClass(int color) {
    return "fx-graph-lane-" + (Math.floorMod(color, CommitGraph.COLOR_COUNT) + 1);
  }

  /** 元信息行里的弹性留白。 */
  private static final class FFlexSpacer {

    private FFlexSpacer() {
    }

    /** 建一个可以吞掉剩余宽度的空节点。 */
    static Node create() {
      Region spacer = new Region();
      HBox.setHgrow(spacer, Priority.ALWAYS);
      spacer.setMinWidth(0);
      return spacer;
    }
  }
}
