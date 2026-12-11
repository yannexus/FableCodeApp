package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * 代码行的虚拟化容器：只保留视口附近的行节点，滚动时复用并重建窗口内的行。
 *
 * <p>行高固定（{@link #ROW_HEIGHT}），因此总高度和可见区间都由行号直接算出，
 * 不需要测量每一行。内容宽度跟随视口（{@code fitToWidth=true}）；单行不换行，
 * 超出视口的部分由 {@link javafx.scene.control.ScrollPane} 的视口裁掉。</p>
 *
 * <p>行文字可以像会话正文一样拖选、Ctrl+C 复制：选区由 {@link FTextSelection} 安装在
 * 本容器上。拖选期间已物化的行会被钉住（不随窗口回收），否则滚动补行时选区起点所在的
 * 节点会被丢掉。行号列不参与选区与复制。</p>
 */
final class CodeLinesView extends Pane {

  /** 行高（含行内留白）；这是行高的唯一来源，CSS 不再重复定义 {@code min-height}。 */
  static final double ROW_HEIGHT = 19.4;

  /** 视口上下各多渲染几行，快速滚动时不露白。 */
  private static final int OVERSCAN = 4;

  /** 拖选时最多钉住的行数；超过后停止扩大钉住集合，避免长文件把整份文本物化。 */
  private static final int MAX_PINNED_ROWS = 500;

  /** 行号列最少预留的位数，避免 1 位数时空列过窄。 */
  private static final int MIN_DIGITS = 3;

  /** 单个行号字符的宽度上界（12.5px 等宽字实测约 7.1px，留余量防止放大后裁字）。 */
  private static final double NUMBER_CHAR_WIDTH = 8.0;

  /** 行号列左侧留白。 */
  private static final double NUMBER_GAP_LEFT = 12;

  /** 行号列右侧留白。 */
  private static final double NUMBER_GAP_RIGHT = 16;

  /** 高亮 token：注释 / 字符串 / 关键字 / 数字。 */
  private static final Pattern TOKEN = Pattern.compile(
      "(//.*$)|(\"(?:\\\\.|[^\"\\\\])*\")|('(?:\\\\.|[^'\\\\])*')|"
          + "(\\b(?:package|import|public|private|protected|static|final|class|interface|record|"
          + "enum|extends|implements|new|return|if|else|for|while|switch|case|try|catch|"
          + "throw|throws|void|boolean|int|long|double|float|char|byte|short|null|true|false|"
          + "this|super)\\b)|(\\b\\d+(?:\\.\\d+)?\\b)");

  /** 外侧滚动容器；视口高度与滚动位置都从它读取。 */
  private final FScrollPane scroll;

  /** 已建好的行，按行号索引。 */
  private final TreeMap<Integer, HBox> rows = new TreeMap<>();

  /** 拖选期间钉住的行：窗口移走后仍保留节点，选区起点与已拖过的内容不会断。 */
  private final TreeSet<Integer> pinnedRows = new TreeSet<>();

  /** 选区控制器（行文字可选、可复制）。 */
  private final FTextSelection selection;

  /** 全部行（未渲染的也在内）。 */
  private String[] lines = new String[0];

  /** 行号列要显示几位：按总行数的位数算，决定列宽。 */
  private int digits = MIN_DIGITS;

  /** 行号列宽（像素）：固定值，保证同一列严格对齐。 */
  private double gutter = NUMBER_GAP_LEFT + NUMBER_GAP_RIGHT + MIN_DIGITS * NUMBER_CHAR_WIDTH;

  /**
   * 构造。
   *
   * @param scroll 承载本视图的滚动容器
   */
  CodeLinesView(FScrollPane scroll) {
    this.scroll = scroll;
    getStyleClass().add("fx-code-lines");
    // 行尾空白也是可选文本面：整块保持 I 形光标，只有行号列用默认箭头。
    setCursor(Cursor.TEXT);
    selection = FTextSelection.install(this)
        .autoScroll(scroll)
        .bandInkAligned()
        .copyLabel(I18n.get(I18nKeys.CONVERSATION_SELECTION_COPY));
    // 滚动位置变化时只要重新摆一次窗口内的行，不重建全部内容。
    scroll.vvalueProperty().addListener((observable, oldValue, newValue) -> requestLayout());
    scroll.viewportBoundsProperty().addListener((observable, oldValue, newValue) -> requestLayout());
  }

  /**
   * 设置选区键位（复制 / 取消）；由应用层把 {@code key_set.json} 的绑定接进来。
   *
   * @param matcher 键位匹配回调
   */
  void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
    selection.keyMatcher(matcher);
  }

  /** 选区控制器（回归用）。 */
  FTextSelection textSelection() {
    return selection;
  }

  /**
   * 装载内容。
   *
   * @param content 文件文本
   */
  void setContent(String content) {
    String normalized = content.replace("\r\n", "\n");
    // 末尾换行表示最后一行结束，不额外造一个空行。
    if (normalized.endsWith("\n")) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    lines = normalized.split("\n", -1);
    digits = Math.max(MIN_DIGITS, String.valueOf(Math.max(1, lines.length)).length());
    gutter = NUMBER_GAP_LEFT + NUMBER_GAP_RIGHT + digits * NUMBER_CHAR_WIDTH;
    // 旧行节点即将丢弃：先收掉指向它们的选区与钉住集合。
    selection.clear();
    pinnedRows.clear();
    clearRows();
    requestLayout();
    scroll.requestLayout();
  }

  /** 已渲染的行数（回归用）。 */
  int renderedLineCount() {
    return rows.size();
  }

  /** 第一个已渲染行的行号（从 1 开始，回归用）。 */
  int firstRenderedLine() {
    return rows.isEmpty() ? 0 : rows.firstKey() + 1;
  }

  /** 最后一个已渲染行的行号（从 1 开始，回归用）。 */
  int lastRenderedLine() {
    return rows.isEmpty() ? 0 : rows.lastKey() + 1;
  }

  /** 总行数（回归用）。 */
  int totalLineCount() {
    return lines.length;
  }

  @Override
  protected double computePrefHeight(double width) {
    Insets insets = getInsets();
    return insets.getTop() + insets.getBottom() + lines.length * ROW_HEIGHT;
  }

  @Override
  protected void layoutChildren() {
    Insets insets = getInsets();
    double viewportHeight = scroll.getViewportBounds().getHeight();
    double totalHeight = insets.getTop() + insets.getBottom() + lines.length * ROW_HEIGHT;
    double offset = scroll.getVvalue() * Math.max(0, totalHeight - viewportHeight);

    int first = Math.max(0,
        (int) Math.floor((offset - insets.getTop()) / ROW_HEIGHT) - OVERSCAN);
    first = Math.min(first, lines.length);
    int last = Math.min(lines.length,
        (int) Math.ceil((offset + viewportHeight - insets.getTop()) / ROW_HEIGHT) + OVERSCAN);
    last = Math.max(first, last);

    // 有选区 / 正在拖选时，窗口里已经物化的行不再回收，跨行选区才不会断。
    updatePinnedRows();

    // 移出窗口且未被钉住的行直接丢掉节点，窗口外不保留多余行。
    boolean structureChanged = false;
    Iterator<Map.Entry<Integer, HBox>> iterator = rows.entrySet().iterator();
    while (iterator.hasNext()) {
      Map.Entry<Integer, HBox> entry = iterator.next();
      if ((entry.getKey() < first || entry.getKey() >= last)
          && !pinnedRows.contains(entry.getKey())) {
        getChildren().remove(entry.getValue());
        iterator.remove();
        structureChanged = true;
      }
    }

    double width = Math.max(0, getWidth() - insets.getLeft() - insets.getRight());
    for (int index = first; index < last; index++) {
      if (rows.containsKey(index)) {
        continue;
      }
      HBox row = buildRow(index);
      rows.put(index, row);
      structureChanged = true;
    }
    if (structureChanged) {
      // 复制按场景图顺序拼接文本：向上滚动时新补的行必须插回行号顺序，不能一律追加到末尾。
      getChildren().setAll(rows.values());
    }

    double y = insets.getTop() + first * ROW_HEIGHT;
    for (int index = first; index < last; index++, y += ROW_HEIGHT) {
      rows.get(index).resizeRelocate(insets.getLeft(), y, width, ROW_HEIGHT);
    }
    // 被钉住但已在窗口外的行保持在原行位置；宽度变化（例如窗口缩放）时一并跟随。
    for (int index : pinnedRows) {
      if (index >= first && index < last) {
        continue;
      }
      HBox row = rows.get(index);
      if (row != null) {
        row.resizeRelocate(insets.getLeft(), insets.getTop() + index * ROW_HEIGHT, width, ROW_HEIGHT);
      }
    }
  }

  /** 选区存在时把已物化的行全部钉住；选区收掉后清空。 */
  private void updatePinnedRows() {
    if (!selection.isDragging() && !selection.hasSelection()) {
      pinnedRows.clear();
      return;
    }
    for (int index : rows.keySet()) {
      if (pinnedRows.size() >= MAX_PINNED_ROWS) {
        return;
      }
      pinnedRows.add(index);
    }
  }

  /** 丢弃全部行节点。 */
  private void clearRows() {
    getChildren().removeAll(rows.values());
    rows.clear();
  }

  /** 建一行：行号 + 着色文本；高度固定，宽度交给布局阶段。 */
  private HBox buildRow(int index) {
    // 固定宽度的列 + 右对齐 Text：宽度不依赖 Label 皮肤，也不靠补空格对齐
    // （文本排版会压缩成串空格），因此同一列严格对齐，且永远不会出现省略号。
    StackPane number = new StackPane(new Text(String.valueOf(index + 1)));
    number.setAlignment(Pos.CENTER_RIGHT);
    number.setPadding(new Insets(0, NUMBER_GAP_RIGHT, 0, NUMBER_GAP_LEFT));
    number.setMinWidth(gutter);
    number.setPrefWidth(gutter);
    number.setMaxWidth(gutter);
    // 行号是界面装饰：不进选区、不参与复制，也不显示文本光标。
    number.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    number.setCursor(Cursor.DEFAULT);
    if (number.getChildren().get(0) instanceof Text digit) {
      digit.getStyleClass().add("fx-code-line-number");
    }

    TextFlow text = highlight(lines[index]);
    text.getStyleClass().add("fx-code-line-text");
    // 单行不换行：最小宽度取自身理想宽度，宽度不足时裁切而不是折行。
    text.setMinWidth(Region.USE_PREF_SIZE);
    HBox.setHgrow(text, Priority.ALWAYS);

    HBox row = new HBox(number, text);
    row.getStyleClass().add("fx-code-line");
    // hover 背景铺满整行时，文字与行号都在行盒里垂直居中。TextFlow 是可拉伸的 Region，
    // 默认 fillHeight 会把它拉满行高、字形仍贴在顶部；关掉填充，让 alignment 真正生效。
    row.setFillHeight(false);
    row.setAlignment(Pos.CENTER_LEFT);
    row.setMinHeight(ROW_HEIGHT);
    row.setPrefHeight(ROW_HEIGHT);
    row.setMaxHeight(ROW_HEIGHT);
    return row;
  }

  /** 逐行着色。 */
  private TextFlow highlight(String line) {
    TextFlow flow = new TextFlow();
    if (line.isEmpty()) {
      flow.getChildren().add(styled(" ", "fx-code-plain"));
      return flow;
    }
    Matcher matcher = TOKEN.matcher(line);
    int index = 0;
    while (matcher.find()) {
      if (matcher.start() > index) {
        flow.getChildren().add(styled(line.substring(index, matcher.start()), "fx-code-plain"));
      }
      String token = matcher.group();
      String style;
      if (matcher.group(1) != null || matcher.group(2) != null || matcher.group(3) != null) {
        style = matcher.group(1) != null ? "fx-code-comment" : "fx-code-string";
      } else if (matcher.group(4) != null) {
        style = "fx-code-keyword";
      } else {
        style = "fx-code-number";
      }
      flow.getChildren().add(styled(token, style));
      index = matcher.end();
    }
    if (index < line.length()) {
      flow.getChildren().add(styled(line.substring(index), "fx-code-plain"));
    }
    return flow;
  }

  /** 一段着色文本。 */
  private static Text styled(String text, String styleClass) {
    Text node = new Text(text);
    node.getStyleClass().add(styleClass);
    return node;
  }
}
