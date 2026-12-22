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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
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
 * <p>行内容分三块：左泳道图、中间两行文字（主题 / 参考胶囊）、右侧独立的时间列。时间列垂直居中、
 * 宽 34 起，格式为「本年 MM-dd / 跨年 yy-MM-dd」，完整时间进 tooltip——它不再和胶囊抢第二行的宽度。
 * 列表不做横向滚动：时间列一旦钉在右边，横滚就会让主题从时间列底下穿过（互相压字），
 * 所以超宽主题按省略号收尾、全文在行 tooltip 里；需要看完整路径的提交详情才用横向滚动。</p>
 *
 * <p>行不依赖「建行时的视口宽」：主题靠 HBox 分配宽度做省略，时间列只由文本决定，图形列只由
 * 泳道数决定，胶囊行（{@link ChipsRow}）在布局阶段按实际宽度决定露几个。因此拖分隔条改宽度
 * 只需重新定位，不用重建行——否则每帧整屏换节点，新行还没套上 CSS，文字先用默认字号画一帧
 * 再跳变，拖动时图形与文字会强烈闪动。</p>
 */
final class GraphLinesView extends Pane {

  /** 行高：两行内容（13px 主题 + 10.5px 胶囊）加行距与上下留白，给胶囊留出完整的内边距。 */
  static final double ROW_HEIGHT = 48;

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

  /** 最多显示几个参考胶囊，其余折成 {@code +N}（HEAD + 本地分支 + 远端分支是常态）。 */
  private static final int MAX_CHIPS = 3;

  /** 胶囊的最大宽度：远端分支名可能很长，超出省略。 */
  private static final double CHIP_MAX_WIDTH = 96;

  /** 胶囊之间的间距。 */
  private static final double CHIP_GAP = 5;

  /** 时间列最小宽度：够放本年 {@code MM-dd}，跨年会再宽一点。 */
  static final double DATE_MIN_WIDTH = 34;

  /** 主题与胶囊行之间的行距：两行都有边框/底色，留 4px 才不会粘在一起。 */
  private static final double TEXT_SPACING = 4;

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
  private final TreeMap<Integer, Row> rows = new TreeMap<>();

  /**
   * 行节点回收池：滚出窗口的行节点不丢弃，随后进窗口的行直接复用。
   *
   * <p>新建的行在布局阶段才挂进场景图，当帧还没走 CSS——主题文字是默认黑、泳道线段与
   * 节点是默认黑描边，快速拖动滚动条时视口边缘就会闪一片「黑影」。复用节点后只改文本、
   * 几何与样式类，主题色与描边早已解析好。</p>
   */
  private final Deque<Row> pool = new ArrayDeque<>();

  /** 回收池上限：一屏最多几十行，留一点余量，超出直接丢掉更省内存。 */
  private static final int MAX_POOL = 80;

  /** 布局结果。 */
  private List<CommitGraph.Row> data = List.of();

  /** 已推送到某个远端跟踪分支的提交 hash（不在集合里的行标「未推送」）。 */
  private Set<String> remoteHashes = Set.of();

  /** 全图泳道数（图形列宽度 = 泳道数 × 泳道宽）。 */
  private int laneCount;

  /** 当前选中行；-1 表示没有选中。 */
  private int selected = -1;

  /** Ctrl 多选的行号（用于批量 Cherry-pick）；为空表示单选。 */
  private final LinkedHashSet<Integer> multiSelected = new LinkedHashSet<>();

  /** 选中变化回调（键盘导航与点击都走它）。 */
  private IntConsumer onSelect = index -> { };

  /** 激活回调：双击或 Enter 打开提交详情。 */
  private IntConsumer onActivate = index -> { };

  /** 请求在当前提交上创建 tag 的回调。 */
  private Consumer<GitHistory.Commit> onCreateTag = commit -> { };

  /** 请求 Cherry-pick 一个或多个提交的回调（顺序为旧→新）。 */
  private Consumer<List<GitHistory.Commit>> onCherryPick = commits -> { };

  /** 请求 Revert 指定提交的回调。 */
  private Consumer<GitHistory.Commit> onRevert = commit -> { };

  /** 请求 Reset 当前分支到指定提交的回调。 */
  private Consumer<GitHistory.Commit> onRequestReset = commit -> { };

  /** 请求从提交创建本地分支的回调。 */
  private Consumer<GitHistory.Commit> onCreateBranchAt = commit -> { };

  /** 请求检出指定提交（detached HEAD）的回调。 */
  private Consumer<GitHistory.Commit> onCheckoutCommit = commit -> { };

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
   * 设置「在当前提交上创建 tag」的回调。
   *
   * @param value 回调（参数是该行提交）
   */
  void setOnRequestCreateTag(Consumer<GitHistory.Commit> value) {
    onCreateTag = value == null ? commit -> { } : value;
  }

  /** 设置 Cherry-pick 回调（参数按旧→新应用顺序）。 */
  void setOnCherryPick(Consumer<List<GitHistory.Commit>> value) {
    onCherryPick = value == null ? commits -> { } : value;
  }

  /** 设置 Revert 回调。 */
  void setOnRevert(Consumer<GitHistory.Commit> value) {
    onRevert = value == null ? commit -> { } : value;
  }

  /** 设置 Reset 回调。 */
  void setOnRequestReset(Consumer<GitHistory.Commit> value) {
    onRequestReset = value == null ? commit -> { } : value;
  }

  /** 设置「从此提交创建分支」回调。 */
  void setOnCreateBranchAt(Consumer<GitHistory.Commit> value) {
    onCreateBranchAt = value == null ? commit -> { } : value;
  }

  /** 设置「检出此提交」回调。 */
  void setOnCheckoutCommit(Consumer<GitHistory.Commit> value) {
    onCheckoutCommit = value == null ? commit -> { } : value;
  }

  /**
   * 装载布局结果。
   *
   * @param value 行；{@code null} 视为空
   */
  void setRows(List<CommitGraph.Row> value) {
    data = value == null ? List.of() : value;
    laneCount = Math.max(1, CommitGraph.maxLanes(data));
    List<GitHistory.Commit> commits = new ArrayList<>(data.size());
    for (CommitGraph.Row row : data) {
      commits.add(row.commit());
    }
    remoteHashes = GitHistory.remoteHashes(commits);
    selected = -1;
    multiSelected.clear();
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
    boolean changed = target != selected || !multiSelected.isEmpty();
    selected = target;
    multiSelected.clear();
    repaintSelection();
    if (changed) {
      onSelect.accept(selected);
    }
  }

  /** Ctrl 点击：切换该行在批量选择里的成员。 */
  void toggleMulti(int index) {
    if (index < 0 || index >= data.size()) {
      return;
    }
    if (multiSelected.isEmpty() && selected >= 0 && selected != index) {
      multiSelected.add(selected);
    }
    if (!multiSelected.remove(index)) {
      multiSelected.add(index);
      selected = index;
    } else if (selected == index) {
      selected = multiSelected.isEmpty() ? -1 : multiSelected.iterator().next();
    }
    repaintSelection();
    onSelect.accept(selected);
  }

  /** 当前选中行号（多选时升序；单选时只含当前行）。 */
  List<Integer> selectedIndices() {
    if (multiSelected.size() > 1) {
      List<Integer> list = new ArrayList<>(multiSelected);
      list.sort(Comparator.naturalOrder());
      return list;
    }
    return selected >= 0 && selected < data.size() ? List.of(selected) : List.of();
  }

  /** 按 selected / multiSelected 刷新可见行的选中伪类。 */
  private void repaintSelection() {
    for (Map.Entry<Integer, Row> entry : rows.entrySet()) {
      boolean on = entry.getKey() == selected || multiSelected.contains(entry.getKey());
      entry.getValue().box.pseudoClassStateChanged(SELECTED, on);
    }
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
    List<Row> added = new ArrayList<>();
    Iterator<Map.Entry<Integer, Row>> iterator = rows.entrySet().iterator();
    while (iterator.hasNext()) {
      Map.Entry<Integer, Row> entry = iterator.next();
      if (entry.getKey() < first || entry.getKey() >= last) {
        getChildren().remove(entry.getValue().box);
        recycle(entry.getValue());
        iterator.remove();
        structureChanged = true;
      }
    }
    for (int index = first; index < last; index++) {
      if (!rows.containsKey(index)) {
        Row row = takeRow(index);
        rows.put(index, row);
        added.add(row);
        structureChanged = true;
      }
    }
    if (structureChanged) {
      List<Node> all = new ArrayList<>(rows.size());
      for (Row row : rows.values()) {
        all.add(row.box);
      }
      getChildren().setAll(all);
      // 行到这一刻才在场景里，applyCss 也才有效：挂之前补 CSS 是空操作，那一帧就会画成默认黑。
      for (Row row : added) {
        row.applyPendingCss();
      }
    }

    double width = Math.max(0, getWidth() - insets.getLeft() - insets.getRight());
    double y = insets.getTop() + first * ROW_HEIGHT;
    for (int index = first; index < last; index++, y += ROW_HEIGHT) {
      rows.get(index).box.resizeRelocate(insets.getLeft(), y, width, ROW_HEIGHT);
    }
  }

  /** 取一行渲染：优先复用池里的节点（已带主题色与描边），池空才新建。 */
  private Row takeRow(int index) {
    Row row = pool.pollFirst();
    if (row == null) {
      row = new Row();
    }
    row.bind(index);
    return row;
  }

  /** 行节点进回收池；池满则丢弃，由 GC 收走。 */
  private void recycle(Row row) {
    if (pool.size() < MAX_POOL) {
      pool.addLast(row);
    }
  }

  /** 回收全部行节点（节点进池子，换数据后直接复用）。 */
  private void clearRows() {
    for (Row row : rows.values()) {
      getChildren().remove(row.box);
      recycle(row);
    }
    rows.clear();
  }

  /**
   * 一行：左边泳道图，中间两行文字（主题 / 胶囊），右边独立的时间列。
   *
   * <p>行节点会被复用，{@link #bind(int)} 只改文本、图形几何与样式类，节点本身不重建：
   * 新进窗口的行在当帧渲染时就已经带着主题色与描边，不会先按默认黑画一帧。图形也按线段
   * 复用节点——线段数是固定的（每个提交最多两条），换行时改端点即可。</p>
   */
  private final class Row {

    /** 行盒。 */
    private final HBox box;

    /** 图形列：线段与节点都挂在这里。 */
    private final Pane canvas = new Pane();

    /** 复用的线段节点，与 {@link CommitGraph.Row#segments()} 一一对应。 */
    private final List<Shape> edges = new ArrayList<>();

    /** 复用的节点圆。 */
    private final Circle node = new Circle();

    private final Label subject = new Label();

    private final ChipsRow chips = new ChipsRow();

    private final Label date = new Label();

    /** 未推送标记：提交不在任何远端跟踪分支上时显示。 */
    private final Label remoteBadge = new Label();

    private final Tooltip remoteTip = new Tooltip();

    private final Tooltip dateTip = new Tooltip();

    private final Tooltip rowTip = new Tooltip();

    /** 当前行号：鼠标回调里用它，行复用后自动指向新行。 */
    private int index = -1;

    /** 是否已经绑过内容（首次绑定整行都是新节点，必须套一次 CSS）。 */
    private boolean bound;

    /** 这一帧有没有新建节点 / 换样式类：等行挂进场景后再补一次 CSS。 */
    private boolean cssPending;

    Row() {
      canvas.getStyleClass().add("fx-graph-canvas");
      canvas.setMinHeight(ROW_HEIGHT);
      canvas.setPrefHeight(ROW_HEIGHT);
      canvas.setMaxHeight(ROW_HEIGHT);
      canvas.setMouseTransparent(true);

      subject.getStyleClass().add("fx-graph-subject");
      // 主题单行、超宽按省略号收尾：完整主题在行 tooltip 里（列表不做横滚，见类注释）。
      subject.setMinWidth(0);
      subject.setMaxWidth(Double.MAX_VALUE);

      // 时间列独立成右侧一列并垂直居中：不再和胶囊抢第二行的宽度。
      date.getStyleClass().add("fx-graph-date");
      date.setMinWidth(DATE_MIN_WIDTH);
      date.setMaxWidth(Region.USE_PREF_SIZE);
      date.setAlignment(Pos.CENTER_RIGHT);

      chips.setMinWidth(0);
      chips.setMaxWidth(Double.MAX_VALUE);

      remoteBadge.getStyleClass().add("fx-graph-unpushed");
      remoteBadge.setText(I18n.get(I18nKeys.UI_GIT_GRAPH_UNPUSHED));
      remoteTip.setText(I18n.get(I18nKeys.UI_GIT_GRAPH_UNPUSHED_TIP));
      remoteBadge.setTooltip(remoteTip);
      remoteBadge.setVisible(false);
      remoteBadge.setManaged(false);

      VBox textBox = new VBox(TEXT_SPACING, subject, chips);
      textBox.getStyleClass().add("fx-graph-text");
      textBox.setAlignment(Pos.CENTER_LEFT);
      textBox.setMinWidth(0);

      HBox trailing = new HBox(6, remoteBadge, date);
      trailing.setAlignment(Pos.CENTER_RIGHT);
      trailing.setMinWidth(Region.USE_PREF_SIZE);
      trailing.setMaxWidth(Region.USE_PREF_SIZE);

      box = new HBox(GRAPH_GAP, canvas, textBox, trailing);
      HBox.setHgrow(textBox, Priority.ALWAYS);
      box.getStyleClass().add("fx-graph-row");
      box.setAlignment(Pos.CENTER_LEFT);
      box.setMinHeight(ROW_HEIGHT);
      box.setPrefHeight(ROW_HEIGHT);
      box.setMaxHeight(ROW_HEIGHT);
      box.setPadding(new Insets(0, RIGHT_PAD, 0, 0));
      Tooltip.install(box, rowTip);
      // 单击只选中，双击才打开详情：窄栏里「点一下就换视图」会让人来不及看清选中了哪条。
      box.setOnMouseClicked(event -> {
        if (event.getButton() != MouseButton.PRIMARY) {
          return;
        }
        if (event.isShortcutDown() || event.isControlDown()) {
          toggleMulti(index);
          requestFocus();
          return;
        }
        select(index);
        requestFocus();
        if (event.getClickCount() >= 2) {
          activate(index);
        }
      });
      // 右键：点在多选之外的行上时先切成单选；多选内保持选择再弹菜单。
      box.setOnContextMenuRequested(event -> {
        int row = index;
        if (row < 0) {
          return;
        }
        if (!multiSelected.contains(row) || multiSelected.size() <= 1) {
          select(row);
        }
        requestFocus();
        showRowMenu(box, event.getScreenX(), event.getScreenY(), row);
        event.consume();
      });
    }

    /** 让本行显示第 {@code index} 行（0 起）的内容。 */
    private void bind(int position) {
      index = position;
      CommitGraph.Row row = data.get(position);
      GitHistory.Commit commit = row.commit();
      boolean restyled = !bound;
      bound = true;

      String text = commit.subject().isBlank()
          ? I18n.get(I18nKeys.UI_GIT_GRAPH_NO_SUBJECT) : commit.subject();
      if (!text.equals(subject.getText())) {
        subject.setText(text);
      }
      boolean unpushed = !remoteHashes.contains(commit.hash());
      if (remoteBadge.isVisible() != unpushed) {
        remoteBadge.setVisible(unpushed);
        remoteBadge.setManaged(unpushed);
      }
      rowTip.setText(commit.shortHash() + " · " + commit.author()
          + (commit.subject().isBlank() ? "" : " · " + commit.subject())
          + (unpushed ? " · " + I18n.get(I18nKeys.UI_GIT_GRAPH_UNPUSHED) : ""));

      date.setText(dateText(commit.authorTime()));
      if (commit.authorTime() > 0) {
        dateTip.setText(DATE_FULL.format(Instant.ofEpochSecond(commit.authorTime())));
        if (date.getTooltip() == null) {
          // Label 是 Control：直接挂 tooltip 属性（Tooltip.install 对 Control 不写这个属性）。
          date.setTooltip(dateTip);
        }
      } else if (date.getTooltip() != null) {
        date.setTooltip(null);
      }

      restyled |= chips.bind(commit.refs(), row.color());
      restyled |= bindGraph(row);
      box.pseudoClassStateChanged(SELECTED, position == selected
          || multiSelected.contains(position));
      cssPending = restyled;
    }

    /**
     * 行挂进场景图之后补一次 CSS。
     *
     * <p>必须在 {@code setAll()} 之后再调：{@code applyCss()} 只对已在 {@code Scene} 里的节点
     * 有效，对还没挂上去的行是空操作——那一帧主题文字与泳道描边都会按默认黑画出去。</p>
     */
    private void applyPendingCss() {
      if (cssPending) {
        cssPending = false;
        box.applyCss();
      }
    }

    /**
     * 把泳道图摆成本行要的样子：复用线段节点，只改端点、曲率点与泳道样式类。
     *
     * @param row 布局行
     * @return 是否新建 / 换了节点或样式类（需要补一次 CSS）
     */
    private boolean bindGraph(CommitGraph.Row row) {
      boolean restyled = false;
      double width = LANE_PAD * 2 + laneCount * LANE_WIDTH;
      if (canvas.getMinWidth() != width) {
        canvas.setMinWidth(width);
        canvas.setPrefWidth(width);
        canvas.setMaxWidth(width);
      }
      List<CommitGraph.Segment> segments = row.segments();
      for (int i = 0; i < segments.size(); i++) {
        CommitGraph.Segment segment = segments.get(i);
        double x1 = LANE_PAD + segment.fromLane() * LANE_WIDTH;
        double y1 = segment.fromY() * ROW_HEIGHT;
        double x2 = LANE_PAD + segment.toLane() * LANE_WIDTH;
        double y2 = segment.toY() * ROW_HEIGHT;
        boolean straight = segment.fromLane() == segment.toLane();
        Shape edge = i < edges.size() ? edges.get(i) : null;
        boolean matches = edge != null && (edge instanceof Line) == straight;
        if (!matches) {
          // 直线 / 曲线互换（或这一位置还没建过）：换一个同位置的节点。
          // 跨泳道走 S 形：两端保持竖直切线，合并 / 分叉处不会出现折角。
          Shape fresh = straight ? new Line() : new CubicCurve();
          fresh.getStyleClass().add("fx-graph-edge");
          if (edge != null) {
            canvas.getChildren().remove(edge);
            edges.set(i, fresh);
          } else {
            edges.add(fresh);
          }
          canvas.getChildren().add(Math.min(i, canvas.getChildren().size()), fresh);
          edge = fresh;
          restyled = true;
        }
        if (!edge.isVisible()) {
          edge.setVisible(true);
        }
        if (edge instanceof Line line) {
          line.setStartX(x1);
          line.setStartY(y1);
          line.setEndX(x2);
          line.setEndY(y2);
        } else if (edge instanceof CubicCurve curve) {
          curve.setStartX(x1);
          curve.setStartY(y1);
          curve.setControlX1(x1);
          curve.setControlY1((y1 + y2) / 2);
          curve.setControlX2(x2);
          curve.setControlY2((y1 + y2) / 2);
          curve.setEndX(x2);
          curve.setEndY(y2);
        }
        restyled |= restyleEdge(edge, segment.color());
      }
      // 上一行线段更多时，多余的线段只藏起来：留在原位等着复用，不重建也不摘节点。
      for (int i = segments.size(); i < edges.size(); i++) {
        Shape extra = edges.get(i);
        if (extra.isVisible()) {
          extra.setVisible(false);
        }
      }
      double cx = LANE_PAD + row.lane() * LANE_WIDTH;
      double cy = ROW_HEIGHT / 2;
      double radius = row.merge() ? 3.8 : 3.0;
      if (node.getCenterX() != cx) {
        node.setCenterX(cx);
      }
      if (node.getCenterY() != cy) {
        node.setCenterY(cy);
      }
      if (node.getRadius() != radius) {
        node.setRadius(radius);
      }
      if (node.getParent() == null) {
        node.getStyleClass().add("fx-graph-node");
        canvas.getChildren().add(node);
        restyled = true;
      }
      restyled |= restyleLane(node, row.color());
      restyled |= setClass(node, "fx-graph-node-merge", row.merge());
      return restyled;
    }

    /** 线段只保留 {@code fx-graph-edge} + 当前泳道类，换行时不再堆一长串旧类。 */
    private boolean restyleEdge(Shape edge, int color) {
      boolean changed = false;
      if (!edge.getStyleClass().contains("fx-graph-edge")) {
        edge.getStyleClass().add(0, "fx-graph-edge");
        changed = true;
      }
      return restyleLane(edge, color) || changed;
    }

    /** 把图形的泳道样式类换成当前颜色的那一个。 */
    private boolean restyleLane(Shape shape, int color) {
      String lane = laneClass(color);
      boolean changed = false;
      for (Iterator<String> it = shape.getStyleClass().iterator(); it.hasNext(); ) {
        String value = it.next();
        if (value.startsWith("fx-graph-lane-") && !value.equals(lane)) {
          it.remove();
          changed = true;
        }
      }
      if (!shape.getStyleClass().contains(lane)) {
        shape.getStyleClass().add(lane);
        changed = true;
      }
      return changed;
    }

    /** 单纯开关一个样式类，返回是否真的变了。 */
    private boolean setClass(Node target, String styleClass, boolean on) {
      boolean present = target.getStyleClass().contains(styleClass);
      if (present == on) {
        return false;
      }
      if (on) {
        target.getStyleClass().add(styleClass);
      } else {
        target.getStyleClass().remove(styleClass);
      }
      return true;
    }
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
   * 行右键菜单：复制完整 hash 到剪贴板。
   *
   * @param anchor  锚点行
   * @param screenX 屏幕 x
   * @param screenY 屏幕 y
   * @param index   行号
   */
  private void showRowMenu(Node anchor, double screenX, double screenY, int index) {
    fillRowMenu(index);
    rowMenu.showAt(anchor, screenX, screenY);
  }

  /**
   * 按提交装填右键菜单（不显示；测试用）。
   *
   * @param index 行号
   * @return 菜单
   */
  FPopover rowMenuFor(int index) {
    fillRowMenu(index);
    return rowMenu;
  }

  /** 装填行右键菜单：复制 hash、创建 tag、Cherry-pick、Revert 与 Reset。 */
  private void fillRowMenu(int index) {
    if (index < 0 || index >= data.size()) {
      return;
    }
    GitHistory.Commit commit = data.get(index).commit();
    List<GitHistory.Commit> cherryTargets = cherryPickTargets(index);
    String cherryLabel = cherryTargets.size() > 1
        ? I18n.get(I18nKeys.UI_GIT_GRAPH_CHERRY_PICK_MANY, cherryTargets.size())
        : I18n.get(I18nKeys.UI_GIT_GRAPH_CHERRY_PICK);
    rowMenu.clear();
    rowMenu.addTitle(commit.shortHash());
    rowMenu.addItem(I18n.get(I18nKeys.UI_GIT_GRAPH_COPY_HASH), null,
        () -> FileActions.copy(commit.hash()));
    rowMenu.addItem(I18n.get(I18nKeys.UI_GIT_GRAPH_COPY_SHORT_HASH), null,
        () -> FileActions.copy(commit.shortHash()));
    rowMenu.addItem(I18n.get(I18nKeys.UI_GIT_TAG_CREATE_ENTRY), null,
        () -> onCreateTag.accept(commit));
    rowMenu.addItem(I18n.get(I18nKeys.UI_GIT_GRAPH_CREATE_BRANCH), null,
        () -> onCreateBranchAt.accept(commit));
    rowMenu.addSeparator();
    rowMenu.addItem(cherryLabel, null, () -> onCherryPick.accept(cherryTargets));
    rowMenu.addItem(I18n.get(I18nKeys.UI_GIT_GRAPH_REVERT), null,
        () -> onRevert.accept(commit));
    rowMenu.addItem(I18n.get(I18nKeys.UI_GIT_GRAPH_RESET), null,
        () -> onRequestReset.accept(commit));
    rowMenu.addSeparator();
    rowMenu.addItem(I18n.get(I18nKeys.UI_GIT_GRAPH_CHECKOUT), null,
        () -> onCheckoutCommit.accept(commit));
  }

  /** 当前行作为右键目标时的 Cherry-pick 提交列表：多选含该行则全部按旧→新返回。 */
  private List<GitHistory.Commit> cherryPickTargets(int index) {
    List<Integer> indices = selectedIndices();
    if (indices.size() <= 1 || !indices.contains(index)) {
      return List.of(data.get(index).commit());
    }
    List<GitHistory.Commit> ordered = new ArrayList<>();
    indices.stream().sorted(Comparator.reverseOrder())
        .forEach(i -> ordered.add(data.get(i).commit()));
    return ordered;
  }

  /**
   * 参考类型对应的胶囊样式。
   */
  private static String chipClass(GitHistory.RefKind kind) {
    return switch (kind) {
      case HEAD -> "fx-graph-chip-head";
      case LOCAL -> "fx-graph-chip-local";
      case REMOTE -> "fx-graph-chip-remote";
      case TAG -> "fx-graph-chip-tag";
    };
  }

  /** 分支名称胶囊的色调类：与所在行泳道 / 节点共用同一个 graph-N token。 */
  private static String chipToneClass(int color) {
    return "fx-graph-chip-tone-" + (Math.floorMod(color, CommitGraph.COLOR_COUNT) + 1);
  }

  /**
   * 胶囊行：一次建好全部胶囊，每次布局按当前宽度决定露几个，剩下的折成 {@code +N}。
   *
   * <p>行因此不依赖「建行时的视口宽」，拖分隔条改宽度时不需要重建行。重建是整屏换节点，
   * 而新行在当帧还没套上 CSS——文字会先用默认字号画一帧，连着几帧重建就是拖拽时满屏闪
   * （泳道图与文字一起抖）。这里只在布局阶段改「谁参与排列」，节点本身一直复用。</p>
   *
   * <p>用 HBox 而不是自绘 Pane：Label 的宽度来自它的 skin，skin 要到 CSS 落地后才建好，
   * 自绘 Pane 拿到的会是 0 宽；HBox 则在子节点度量变化时会被自动标脏重排，永远用得到
   * 现成的宽度。</p>
   */
  private static final class ChipsRow extends HBox {

    /** 全部参考胶囊（含复用后当前行没用到的那几个），顺序与 {@code git log --decorate} 一致。 */
    private final List<Label> chips = new ArrayList<>();

    /** 放不下时折成的 {@code +N}。 */
    private final Label more = new Label();

    /** 当前行真正有几个参考：多的胶囊留着复用，但不参与排列。 */
    private int used;

    /** 造一行空胶囊；内容由 {@link #bind(List)} 装。 */
    ChipsRow() {
      super(CHIP_GAP);
      setAlignment(Pos.CENTER_LEFT);
      setMouseTransparent(true);
      setMinWidth(0);
      more.getStyleClass().addAll("fx-graph-chip", "fx-graph-chip-more");
      more.setManaged(false);
      more.setVisible(false);
      getChildren().add(more);
    }

    /**
     * 装本行的参考：胶囊按需增补、复用的只改文字与样式类。
     *
     * @param refs  参考列表；{@code null} 视为没有
     * @param color 本行泳道颜色下标；HEAD / 本地 / 远端分支胶囊与泳道同色
     * @return 是否新建了胶囊或换了样式类（需要补一次 CSS）
     */
    private boolean bind(List<GitHistory.Ref> refs, int color) {
      int count = refs == null ? 0 : refs.size();
      boolean restyled = false;
      String tone = chipToneClass(color);
      while (chips.size() < count) {
        Label chip = new Label();
        chip.getStyleClass().add("fx-graph-chip");
        chip.setMaxWidth(CHIP_MAX_WIDTH);
        // 先不进排列：露几个由 layoutChildren 按宽度决定。
        chip.setManaged(false);
        chip.setVisible(false);
        chips.add(chip);
        // more 永远排在最后。
        getChildren().add(getChildren().size() - 1, chip);
        restyled = true;
      }
      for (int i = 0; i < count; i++) {
        GitHistory.Ref ref = refs.get(i);
        Label chip = chips.get(i);
        if (!ref.name().equals(chip.getText())) {
          chip.setText(ref.name());
        }
        String kind = chipClass(ref.kind());
        String wantedTone = ref.kind() == GitHistory.RefKind.TAG ? "" : tone;
        for (Iterator<String> it = chip.getStyleClass().iterator(); it.hasNext(); ) {
          String value = it.next();
          if (value.startsWith("fx-graph-chip-") && !value.equals(kind)
              && !value.equals(wantedTone)) {
            it.remove();
            restyled = true;
          }
        }
        if (!chip.getStyleClass().contains(kind)) {
          chip.getStyleClass().add(kind);
          restyled = true;
        }
        if (!wantedTone.isEmpty() && !chip.getStyleClass().contains(wantedTone)) {
          chip.getStyleClass().add(wantedTone);
          restyled = true;
        }
      }
      for (int i = count; i < chips.size(); i++) {
        show(chips.get(i), false);
      }
      if (used != count) {
        used = count;
      }
      // 文字变了宽度就变，本行必须重排一次。
      requestLayout();
      return restyled;
    }

    /** 没有参考时高 0，和原来的空 HBox 一致。 */
    @Override
    protected double computePrefHeight(double width) {
      return used == 0 ? 0 : super.computePrefHeight(width);
    }

    @Override
    protected void layoutChildren() {
      decide(getWidth());
      super.layoutChildren();
    }

    /**
     * 按可用宽度决定露几个胶囊：要么放开去排，要么收起（不可见也不参与排列）。
     *
     * @param available 可用宽度
     */
    private void decide(double available) {
      for (Label chip : chips) {
        show(chip, false);
      }
      show(more, false);
      // 先按「全部折起来」的 +N 量宽度：这是 +N 最宽的样子，用它预留位置不会出现
      // 「最后一个胶囊塞进来了、+N 随后又把它顶出去」的来回抖。
      if (used > 0) {
        String widest = "+" + used;
        if (!widest.equals(more.getText())) {
          more.setText(widest);
        }
      }
      double reserve = used == 0 ? 0 : more.prefWidth(-1) + CHIP_GAP;
      double usedWidth = 0;
      int shown = 0;
      for (int index = 0; index < used && shown < MAX_CHIPS; index++) {
        Label chip = chips.get(index);
        double width = Math.min(CHIP_MAX_WIDTH, chip.prefWidth(-1));
        // 还有没展示的参考时要给 +N 留位，否则最后一个胶囊会把它挤出去。
        double tail = index + 1 < used ? reserve : 0;
        double left = usedWidth + (shown == 0 ? 0 : CHIP_GAP);
        if (left + width + tail > available) {
          break;
        }
        show(chip, true);
        usedWidth = left + width;
        shown++;
      }
      int hidden = used - shown;
      if (hidden > 0) {
        String text = "+" + hidden;
        if (!text.equals(more.getText())) {
          more.setText(text);
        }
        show(more, true);
      }
    }

    /** 只在状态真的变时才动，反复设置会一直把父面板标脏。 */
    private static void show(Node node, boolean value) {
      if (node.isManaged() != value) {
        node.setManaged(value);
      }
      if (node.isVisible() != value) {
        node.setVisible(value);
      }
    }
  }

  /** 泳道颜色样式类（tokens.css 的 graph-1..8，下标从 0 起）。 */
  private static String laneClass(int color) {
    return "fx-graph-lane-" + (Math.floorMod(color, CommitGraph.COLOR_COUNT) + 1);
  }
}
