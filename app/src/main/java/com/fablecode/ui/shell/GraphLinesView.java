package com.fablecode.ui.shell;

import com.fablecode.git.CommitGraph;
import com.fablecode.git.GitHistory;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FileActions;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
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
import javafx.scene.text.Font;
import javafx.scene.text.Text;

/**
 * 提交图的虚拟化列表：固定行高，只保留视口附近的行。
 *
 * <p>与 {@link DiffLinesView} 同一套窗口化思路，区别是每行左侧是一列自绘的泳道图（线段 + 节点），
 * 右侧是主题 + 参考胶囊 / 日期。图形按 {@link CommitGraph.Row} 的线段画，行与行之间只靠
 * 「上一行底部 = 下一行顶部」对齐，因此每行都是自包含的。</p>
 *
 * <p>行内容分三块：左泳道图、中间两行文字（主题 / 参考胶囊）、右侧独立的时间列。时间列垂直居中、
 * 宽 34 起，格式为「本年 MM-dd / 跨年 yy-MM-dd」，完整时间进 tooltip——它不再和胶囊抢第二行的宽度。
 * 列表不做横向滚动：时间列一旦钉在右边，横滚就会让主题从时间列底下穿过（互相压字），
 * 所以超宽主题按省略号收尾、全文在行 tooltip 里；需要看完整路径的提交详情才用横向滚动。</p>
 */
final class GraphLinesView extends Pane {

  /** 行高：两行文字（13 + 11）加行距与上下留白。 */
  static final double ROW_HEIGHT = 38;

  /** 单根泳道宽度。 */
  static final double LANE_WIDTH = 12;

  /** 图形列左右留白（节点半径 + 描边不贴边）。 */
  static final double LANE_PAD = 12;

  /** 图形列与文字之间的间距。 */
  private static final double GRAPH_GAP = 10;

  /** 行右侧留白。 */
  private static final double RIGHT_PAD = 12;

  /** 视口上下各多渲染几行，快速滚动时不露白。 */
  private static final int OVERSCAN = 4;

  /** 最多显示几个参考胶囊，其余折成 {@code +N}。 */
  private static final int MAX_CHIPS = 2;

  /** 胶囊的最大宽度：远端分支名可能很长，超出省略。 */
  private static final double CHIP_MAX_WIDTH = 96;

  /** 胶囊之间的间距。 */
  private static final double CHIP_GAP = 5;

  /** 时间列最小宽度：够放本年 {@code MM-dd}，跨年会再宽一点。 */
  static final double DATE_MIN_WIDTH = 34;

  /** 主题与胶囊行之间的行距。 */
  private static final double TEXT_SPACING = 2;

  /** 视口宽变化超过这个量才重建行（浮点抖动不算）。 */
  private static final double WIDTH_EPSILON = 0.5;

  /** 时区：日期显示与时区无关地跟随系统本地时区。 */
  private static final ZoneId ZONE = ZoneId.systemDefault();

  /** 本年的提交只显示「月-日」：11px 的单列里 10 个字符太占地方。 */
  private static final DateTimeFormatter DATE_SHORT =
      DateTimeFormatter.ofPattern("MM-dd").withZone(ZONE);

  /** 跨年才补年份（两位），免得同一列里出现两个「01-05」。 */
  private static final DateTimeFormatter DATE_LONG =
      DateTimeFormatter.ofPattern("yy-MM-dd").withZone(ZONE);

  /** tooltip 里的完整时间：日期列压缩后仍要能查到年月日时分。 */
  private static final DateTimeFormatter DATE_FULL =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZONE);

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

  /** 胶囊 / 时间列测宽探针（字号一档，胶囊与时间共用）。 */
  private final Text measureChip = new Text();

  /** 建行时的视口宽；宽度变化时行要重建（胶囊数量与时间列位置都跟着视口走）。 */
  private double builtViewportWidth = -1;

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

    // 探针只用来取 CSS 字号与量文本宽度：不进布局、不可见、不参与选区。
    measureChip.getStyleClass().addAll("fx-graph-measure-chip", FTextSelection.IGNORE_CLASS);
    measureChip.setManaged(false);
    measureChip.setVisible(false);
    getChildren().add(measureChip);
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
    // 换数据后胶囊与时间列都要重算：可用宽度取决于图形列（泳道数）。
    builtViewportWidth = -1;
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

    // 视口宽度变了（拖面板 / 缩放）：胶囊数量与时间列位置都跟着视口走，行必须重建。
    if (Math.abs(viewportWidth() - builtViewportWidth) > WIDTH_EPSILON) {
      clearRows();
      builtViewportWidth = viewportWidth();
    }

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
      // 测宽探针必须留在 children 里（字体来自 CSS），不能跟着 setAll 被一起清掉。
      List<Node> children = new ArrayList<>(rows.values());
      children.add(measureChip);
      getChildren().setAll(children);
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

  /** 建一行：左边泳道图，中间两行文字（主题 / 胶囊），右边独立的时间列。 */
  private HBox buildRow(int index) {
    CommitGraph.Row row = data.get(index);
    GitHistory.Commit commit = row.commit();

    String text = commit.subject().isBlank()
        ? I18n.get(I18nKeys.UI_GIT_GRAPH_NO_SUBJECT) : commit.subject();
    Label subject = new Label(text);
    subject.getStyleClass().add("fx-graph-subject");
    // 主题单行、超宽按省略号收尾：完整主题在行 tooltip 里（列表不做横滚，见类注释）。
    subject.setMinWidth(0);
    subject.setMaxWidth(Double.MAX_VALUE);

    // 时间列独立成右侧一列并垂直居中：不再和胶囊抢第二行的宽度。
    String dateValue = dateText(commit.authorTime());
    Label date = new Label(dateValue);
    date.getStyleClass().add("fx-graph-date");
    date.setMinWidth(DATE_MIN_WIDTH);
    date.setMaxWidth(Region.USE_PREF_SIZE);
    date.setAlignment(Pos.CENTER_RIGHT);
    if (commit.authorTime() > 0) {
      // Label 是 Control：直接挂 tooltip 属性（Tooltip.install 对新版 JavaFX 的 Control 不写这个属性）。
      date.setTooltip(new Tooltip(DATE_FULL.format(Instant.ofEpochSecond(commit.authorTime()))));
    }
    double dateWidth = Math.max(DATE_MIN_WIDTH, textWidth(dateValue));

    HBox meta = new HBox(CHIP_GAP);
    meta.setAlignment(Pos.CENTER_LEFT);
    meta.setMinWidth(0);
    meta.getChildren().add(chips(commit.refs(), chipsWidth(dateWidth)));

    VBox textBox = new VBox(TEXT_SPACING, subject, meta);
    textBox.getStyleClass().add("fx-graph-text");
    textBox.setAlignment(Pos.CENTER_LEFT);
    textBox.setMinWidth(0);

    HBox box = new HBox(GRAPH_GAP, graphColumn(row), textBox, date);
    HBox.setHgrow(textBox, Priority.ALWAYS);
    box.getStyleClass().add("fx-graph-row");
    box.setAlignment(Pos.CENTER_LEFT);
    box.setMinHeight(ROW_HEIGHT);
    box.setPrefHeight(ROW_HEIGHT);
    box.setMaxHeight(ROW_HEIGHT);
    box.setPadding(new Insets(0, RIGHT_PAD, 0, 0));
    Tooltip.install(box, new Tooltip(commit.shortHash() + " · " + commit.author()
        + (commit.subject().isBlank() ? "" : " · " + commit.subject())));
    box.pseudoClassStateChanged(SELECTED, index == selected);
    // 单击只选中，双击才打开详情：窄栏里「点一下就换视图」会让人来不及看清选中了哪条。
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
   * 图形列右侧到文字起点的距离。
   *
   * @return 文字起始 x
   */
  private double textLeft() {
    return LANE_PAD * 2 + laneCount * LANE_WIDTH + GRAPH_GAP;
  }

  /**
   * 胶囊行可用宽度：视口宽扣掉图形列、时间列与两侧留白。
   *
   * @param dateWidth 本行时间列宽度
   * @return 宽度（不小于 0）
   */
  private double chipsWidth(double dateWidth) {
    return Math.max(0, viewportWidth() - textLeft() - dateWidth - RIGHT_PAD - GRAPH_GAP);
  }

  /** 视口宽；还没布局出视口时退化为滚动容器自身的宽度。 */
  private double viewportWidth() {
    double width = scroll.getViewportBounds().getWidth();
    return width > 0 ? width : scroll.getWidth();
  }

  /**
   * 时间列文案：本年只给「月-日」，跨年补两位年份。
   *
   * @param epochSeconds 提交时间；{@code <=0} 返回空串
   * @return 文案
   */
  private static String dateText(long epochSeconds) {
    if (epochSeconds <= 0) {
      return "";
    }
    java.time.ZonedDateTime time = java.time.Instant.ofEpochSecond(epochSeconds).atZone(ZONE);
    return (time.getYear() == java.time.LocalDate.now(ZONE).getYear()
        ? DATE_SHORT : DATE_LONG).format(time);
  }

  /**
   * 量一段文本的宽度（不带任何内边距）。
   *
   * @param text 文本
   * @return 宽度；CSS 还没生效时返回 0（调用方自带下限）
   */
  private double textWidth(String text) {
    if (measureChip.getFont() == null) {
      return 0;
    }
    measureChip.setText(text);
    return measureChip.getLayoutBounds().getWidth();
  }

  /**
   * 量一段胶囊文本的宽度（不超过 {@link #CHIP_MAX_WIDTH}）。
   *
   * @param name 文本
   * @return 宽度
   */
  private double chipWidth(String name) {
    Font font = measureChip.getFont();
    if (font == null) {
      // 还没套上 CSS：按最大宽保守算，宁可少放一个胶囊也不让它把时间列顶出去。
      return CHIP_MAX_WIDTH;
    }
    // 胶囊自身内边距（CSS 的 1 5）左右各算 5，圆角与描边再留 2。
    return Math.min(CHIP_MAX_WIDTH, textWidth(name) + 12);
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

  /**
   * 参考胶囊：最多两个，其余折成 {@code +N}；胶囊是装饰，不参与点击与选中。
   *
   * <p>宽度按内容宽实时算：240 宽的栏里放不下两个远端分支名时自动退成一个 {@code +N}，
   * 而不是把胶囊压成半截。</p>
   *
   * @param refs      参考
   * @param available 胶囊行可用宽度
   * @return 胶囊行
   */
  private HBox chips(List<GitHistory.Ref> refs, double available) {
    HBox box = new HBox(CHIP_GAP);
    box.setAlignment(Pos.CENTER_LEFT);
    box.setMouseTransparent(true);
    if (refs == null || refs.isEmpty()) {
      return box;
    }
    double used = 0;
    int shown = 0;
    for (int index = 0; index < Math.min(MAX_CHIPS, refs.size()); index++) {
      GitHistory.Ref ref = refs.get(index);
      double width = chipWidth(ref.name());
      // 还有未展示的参考时要给 +N 留位，否则最后一个胶囊会把它挤出去。
      boolean more = index + 1 < refs.size();
      double reserve = more ? chipWidth("+" + (refs.size() - index)) + CHIP_GAP : 0;
      double next = used + (shown == 0 ? 0 : CHIP_GAP) + width;
      if (next + reserve > available) {
        break;
      }
      Label chip = new Label(ref.name());
      chip.getStyleClass().addAll("fx-graph-chip", chipClass(ref.kind()));
      chip.setMaxWidth(CHIP_MAX_WIDTH);
      box.getChildren().add(chip);
      used = next;
      shown++;
    }
    int hidden = refs.size() - shown;
    if (hidden > 0) {
      Label more = new Label("+" + hidden);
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
}
