package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * 代码行的虚拟化容器：只保留视口附近的行节点，滚动时复用并重建窗口内的行。
 *
 * <p>行高固定（{@link #rowHeight}），因此总高度和可见区间都由行号直接算出，
 * 不需要测量每一行。内容宽度取「行号列 + 最宽一行」，比视口窄时撑满视口、比视口宽时
 * 交给 {@link javafx.scene.control.ScrollPane} 出横向滚动条：单行不换行，长行可以横向
 * 滚到底，不会被右侧面板或边框裁掉。</p>
 *
 * <p>行文字可以像会话正文一样拖选、Ctrl+C 复制：选区由 {@link FTextSelection} 安装在
 * 本容器上。拖选期间已物化的行会被钉住（不随窗口回收），否则滚动补行时选区起点所在的
 * 节点会被丢掉。行号列不参与选区与复制。</p>
 */
final class CodeLinesView extends Pane {

  /** 默认行高（12.5px 字体、1.55 倍行高）；实际行高由字号 × 行高倍率计算。 */
  static final double ROW_HEIGHT = 19.4;

  /** 默认行高倍率。 */
  static final double DEFAULT_LINE_HEIGHT = 1.55;

  /** 当前字体对应的行高（含行内留白）。 */
  private double rowHeight = ROW_HEIGHT;

  /** 当前行高倍率（文件编辑器独立配置）。 */
  private double lineHeight = DEFAULT_LINE_HEIGHT;

  /** 当前字号对应的单个行号字符宽度上界。 */
  private double numberCharWidth = 8.0;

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

  /** 着色关键字集合。 */
  private static final Set<String> KEYWORDS = Set.of(
      "package", "import", "public", "private", "protected", "static", "final", "class",
      "interface", "record", "enum", "extends", "implements", "new", "return", "if", "else",
      "for", "while", "switch", "case", "try", "catch", "throw", "throws", "void", "boolean",
      "int", "long", "double", "float", "char", "byte", "short", "null", "true", "false",
      "this", "super");

  /**
   * 单行超过这个长度就不再切分着色段，整行按普通文本渲染。
   *
   * <p>压缩后的 HTML / JS 一行几万字符、上千个引号，切成上千个 Text 节点后文本排版、选区
   * 测量会被拖到逐帧卡顿；整行一个节点既保持完整内容，也不影响滚动帧率。</p>
   */
  private static final int MAX_HIGHLIGHT_LINE = 4000;

  /**
   * 单行超过这个字符数就按视口宽度折成多条视觉行显示。
   *
   * <p>几 MB 压成一行的 JS 即使不语法着色，整串塞给一个 {@link Text} 也会让文本排版和
   * 宽度测量失控。折行后每段只有一屏宽，交给行虚拟化正常回收；普通长行（包括几万字符的
   * 压缩 HTML 行）仍保持单行横向滚动，不改变已有手感。</p>
   */
  private static final int WRAP_THRESHOLD = 64 * 1024;

  /** 折行时每段至少容纳的显示列数，防止窗口极窄时按一个字一行拆出天文数字的行。 */
  private static final int MIN_WRAP_COLUMNS = 32;

  /** 折行列数按 8 列量化，窗口拖动缩放时不必每移动 1px 就重排整条长行。 */
  private static final int WRAP_COLUMN_STEP = 8;

  /** 超长行按当前视口宽度折成的视觉行；没有超长行时为 null，保持逻辑行与视觉行一一对应。 */
  private int[] segmentLine;

  private int[] segmentStart;

  private int[] segmentEnd;

  /** 本次折行用的显示列数；-1 表示尚未折行。 */
  private int wrapColumns = -1;

  /** 本次折行用的字体。 */
  private Font wrappedFont;

  /** 文件里有超过 {@link #WRAP_THRESHOLD} 的极长行，需要在拿到字体 / 视口宽后折行。 */
  private boolean hasLongLines;

  /** 折行参数变了，已物化的行节点要在下一次布局按新视觉行重绑。 */
  private boolean rowsStale;

  /** 外侧滚动容器；视口高度与滚动位置都从它读取。 */
  private final FScrollPane scroll;

  /** 已建好的行，按行号索引。 */
  private final TreeMap<Integer, Row> rows = new TreeMap<>();

  /**
   * 行节点回收池：滚出窗口的行节点不丢弃，随后进窗口的行直接复用。
   *
   * <p>新建的行在布局阶段才挂进场景图，当帧还没走 CSS，画出去是默认黑字、默认字体，
   * 滚动时视口边缘就会闪一行「黑影」。复用节点后只改文本，主题色与等宽字体早已解析好。</p>
   */
  private final Deque<Row> pool = new ArrayDeque<>();

  /** 回收池上限：滚动一次最多多出一屏行，超出说明在抖动，多出来的直接丢掉更省内存。 */
  private static final int MAX_POOL = 160;

  /** 拖选期间钉住的行：窗口移走后仍保留节点，选区起点与已拖过的内容不会断。 */
  private final TreeSet<Integer> pinnedRows = new TreeSet<>();

  /** 选区控制器（行文字可选、可复制）。 */
  private final FTextSelection selection;

  /** 全部行（未渲染的也在内）。 */
  private String[] lines = new String[0];

  /** 原始换行符（编辑后保存时沿用文件原本的换行风格）。 */
  private String lineSeparator = "\n";

  /** 文件末尾是否带换行（末尾空行不单独渲染，但保存时必须保留）。 */
  private boolean trailingNewline;

  /** 是否允许编辑。 */
  private boolean editable;

  /** 相对上次保存 / 载入是否有改动。 */
  private boolean dirty;

  /** 载入 / 保存时的正文快照，用来判断撤销后是否回到未修改状态。 */
  private String savedContent = "";

  /** 光标所在逻辑行（0 起）。 */
  private int caretLine;

  /** 光标在当前行的字符列（0 起，UTF-16 索引）。 */
  private int caretColumn;

  /** 插入光标竖线。 */
  private final Region caret = new Region();

  /** 测量光标前缀宽度用的探针文本（不挂进场景图）。 */
  private final Text caretProbe = new Text();

  /** 当前闪烁相位是否显示光标。 */
  private boolean caretBlinkOn = true;

  /** 光标当前逻辑行是否在视口内。 */
  private boolean caretInViewport = true;

  /** 与原生 TextInputControl 一致的 500ms 亮 / 500ms 灭光标闪烁。 */
  private final Timeline caretBlink = new Timeline(
      new KeyFrame(Duration.ZERO, event -> setCaretBlinkOn(true)),
      new KeyFrame(Duration.millis(500), event -> setCaretBlinkOn(false)),
      new KeyFrame(Duration.millis(1000), event -> setCaretBlinkOn(true)));

  /** 撤销 / 重做栈；每次修改前存一份行数组浅拷贝与光标位置。 */
  private final Deque<EditSnapshot> undoStack = new ArrayDeque<>();

  /** 重做栈。 */
  private final Deque<EditSnapshot> redoStack = new ArrayDeque<>();

  /** 编辑动作上限。 */
  private static final int MAX_UNDO = 200;

  /** 正文被编辑后的回调（用于更新脏标记、页签标题等）。 */
  private Runnable onEdited = () -> { };

  /** 脏状态变化回调。 */
  private Runnable onDirtyChanged = () -> { };

  /** 请求保存回调（Ctrl/Cmd+S）。 */
  private Runnable onSaveRequested = () -> { };

  /** 撤销 / 重做用的一帧快照。 */
  private record EditSnapshot(String[] lines, boolean trailingNewline, int caretLine, int caretColumn) { }

  /** 行号列要显示几位：按总行数的位数算，决定列宽。 */
  private int digits = MIN_DIGITS;

  /** 行号列宽（像素）：固定值，保证同一列严格对齐。 */
  private double gutter = NUMBER_GAP_LEFT + NUMBER_GAP_RIGHT + MIN_DIGITS * numberCharWidth;

  /** 当前代码字体独占一行的行高（像素）：光标高度与选区蓝底共用这一度量。 */
  private double fontLineHeight;

  /** 最宽一行的像素宽（含行尾留白）；负数表示还没量过（等 CSS 字体应用后再量）。 */
  private double widestText = -1;

  /** 参与精确测量的候选行下标：装载时按显示列宽挑一次。 */
  private int[] widestCandidates = new int[0];

  /** 上次测量用的行字体：字体（主题 / 字号）变了要重量内容宽度。 */
  private Font measuredFont;

  /** 上次测量用的行尾留白（{@code .fx-code-line-text} 的 padding-right）。 */
  private double measuredTrailing = -1;

  /** 隐藏的测量探针文本：挂在场景里才能继承 CSS 的行字体，不进布局、不进选区。 */
  private final Text measureText = new Text();

  /** 探针外层：借用 {@code .fx-code-line-text} 的行尾留白，量出的宽度和真实行一致。 */
  private final TextFlow measureFlow = new TextFlow(measureText);

  /** 字形墨迹测量探针（VISUAL bounds，不挂场景、不参与布局）。 */
  private final Text inkProbe = new Text();

  /** 主字体的光学中心相对基线的偏移（负值在基线上方）；用于把文字视觉中心对齐行中心。 */
  private double opticalCenter;

  /** 中文回退字形相对主字体光学中心的垂直修正（正数向下）。 */
  private double cjkOpticalShift;

  /** emoji 回退字形相对主字体光学中心的垂直修正（正数向下）。 */
  private double emojiOpticalShift;

  /** 括号类高符号（()[]{}）的垂直修正：对齐小写 x-height 视觉中心，避免比正文明显偏高。 */
  private double delimiterOpticalShift;

  /** 数字行号的光学中心相对基线的偏移。 */
  private double digitOpticalCenter;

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
    setFocusTraversable(true);
    selection = FTextSelection.install(this)
        .autoScroll(scroll)
        .bandInkAligned()
        .copyLabel(I18n.get(I18nKeys.CONVERSATION_SELECTION_COPY));
    caret.getStyleClass().add("fx-code-caret");
    caret.setManaged(false);
    caret.setMouseTransparent(true);
    caret.setVisible(false);
    caretBlink.setCycleCount(Animation.INDEFINITE);
    caretProbe.setManaged(false);
    caretProbe.setVisible(false);
    caretProbe.getStyleClass().addAll("fx-code-plain", FTextSelection.IGNORE_CLASS);
    inkProbe.setManaged(false);
    inkProbe.setVisible(false);
    inkProbe.setBoundsType(javafx.scene.text.TextBoundsType.VISUAL);
    // 测量探针：不可见、不参与布局、不参与复制，只为了在首帧布局前就拿到 CSS 的行字体。
    measureText.getStyleClass().add("fx-code-plain");
    // CSS 字体变化（切换等宽字体族 / 字号）会作用到探针字体上，借此同步行高与行号列宽。
    measureText.fontProperty().addListener((observable, oldFont, newFont) -> updateFontMetrics(newFont));
    measureFlow.getStyleClass().addAll("fx-code-measure", FTextSelection.IGNORE_CLASS);
    measureFlow.setManaged(false);
    measureFlow.setVisible(false);
    getChildren().addAll(caret, measureFlow);
    // 滚动位置变化时只要重新摆一次窗口内的行，不重建全部内容。
    scroll.vvalueProperty().addListener((observable, oldValue, newValue) -> requestLayout());
    scroll.viewportBoundsProperty().addListener((observable, oldValue, newValue) -> requestLayout());
    focusedProperty().addListener((observable, oldValue, focused) -> {
      if (focused) {
        startCaretBlink();
      } else {
        stopCaretBlink();
      }
      requestLayout();
    });
    sceneProperty().addListener((observable, oldScene, newScene) -> {
      if (newScene == null) {
        stopCaretBlink();
      }
    });
    addEventFilter(MouseEvent.MOUSE_PRESSED, this::handleMousePressed);
    addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
      if (editable && event.getButton() == MouseButton.PRIMARY) {
        restoreEditorFocus();
      }
    });
    addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);
    addEventFilter(KeyEvent.KEY_TYPED, this::handleKeyTyped);
    // JavaFX ScrollPane 默认会在点击视口时把焦点拿走：键盘过滤同时挂在滚动容器上，
    // 并在收到按键时把焦点抢回编辑区，避免“光标闪烁但打不了字”。
    scroll.addEventFilter(KeyEvent.KEY_PRESSED, this::handleKeyPressed);
    scroll.addEventFilter(KeyEvent.KEY_TYPED, this::handleKeyTyped);
    // 可编辑时 ScrollPane 永远不保留焦点：一旦被它拿走就立刻转回编辑区。
    scroll.focusedProperty().addListener((observable, oldValue, focused) -> {
      if (focused && editable && getScene() != null) {
        requestFocus();
      }
    });
  }

  /**
   * 开启 / 关闭编辑能力；关闭时仍保留拖选复制。
   *
   * @param value 是否可编辑
   */
  void setEditable(boolean value) {
    if (editable == value) {
      return;
    }
    editable = value;
    if (!editable) {
      selection.clear();
      stopCaretBlink();
    } else if (isFocused()) {
      startCaretBlink();
    }
    updateCaretVisibility();
    requestLayout();
  }

  /** 是否可编辑（回归用）。 */
  boolean isEditable() {
    return editable;
  }

  /** 是否有未保存改动（回归用）。 */
  boolean isDirty() {
    return dirty;
  }

  /** 当前完整正文（保留原换行风格与末尾换行）。 */
  String text() {
    StringBuilder builder = new StringBuilder();
    for (int i = 0; i < lines.length; i++) {
      if (i > 0) {
        builder.append(lineSeparator);
      }
      builder.append(lines[i]);
    }
    if (trailingNewline) {
      builder.append(lineSeparator);
    }
    return builder.toString();
  }

  /** 标记当前正文为已保存基线。 */
  void markSaved() {
    markSaved(text());
  }

  /**
   * 用已写入磁盘的正文内容标记保存基线。
   *
   * <p>保存是异步的：写盘期间用户可能继续输入。基线取写盘时的快照，而不是完成时的
   * 当前正文；这样新输入仍保持脏标记，不会被误判为已保存。</p>
   *
   * @param saved 已成功写入磁盘的正文快照
   */
  void markSaved(String saved) {
    savedContent = saved == null ? "" : saved;
    boolean nextDirty = !text().equals(savedContent);
    if (dirty != nextDirty) {
      dirty = nextDirty;
      onDirtyChanged.run();
    }
  }

  /**
   * 正文编辑回调。
   *
   * @param action 回调
   */
  void setOnEdited(Runnable action) {
    onEdited = action == null ? () -> { } : action;
  }

  /**
   * 脏状态变化回调。
   *
   * @param action 回调
   */
  void setOnDirtyChanged(Runnable action) {
    onDirtyChanged = action == null ? () -> { } : action;
  }

  /**
   * Ctrl/Cmd+S 保存请求回调。
   *
   * @param action 回调
   */
  void setOnSaveRequested(Runnable action) {
    onSaveRequested = action == null ? () -> { } : action;
  }

  /** 当前光标逻辑行（回归用）。 */
  int caretLine() {
    return caretLine;
  }

  /** 当前光标列（回归用）。 */
  int caretColumn() {
    return caretColumn;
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
    String raw = content == null ? "" : content;
    lineSeparator = raw.contains("\r\n") ? "\r\n" : "\n";
    String normalized = raw.replace("\r\n", "\n").replace('\r', '\n');
    trailingNewline = normalized.endsWith("\n");
    // 末尾换行表示最后一行结束，不额外造一个空行。
    if (trailingNewline) {
      normalized = normalized.substring(0, normalized.length() - 1);
    }
    lines = normalized.split("\n", -1);
    caretLine = 0;
    caretColumn = 0;
    undoStack.clear();
    redoStack.clear();
    savedContent = raw;
    if (dirty) {
      dirty = false;
      onDirtyChanged.run();
    }
    hasLongLines = false;
    for (String line : lines) {
      if (line.length() > WRAP_THRESHOLD) {
        hasLongLines = true;
        break;
      }
    }
    segmentLine = null;
    segmentStart = null;
    segmentEnd = null;
    wrapColumns = -1;
    wrappedFont = null;
    rowsStale = false;
    digits = Math.max(MIN_DIGITS, String.valueOf(Math.max(1, lines.length)).length());
    gutter = NUMBER_GAP_LEFT + NUMBER_GAP_RIGHT + digits * numberCharWidth;
    // 新内容要重新量宽度：极长行会被折行，不参与单行宽度测量；旧字体 / 旧宽度都不能沿用。
    widestCandidates = LineWidths.widestIndices(Arrays.asList(lines), WRAP_THRESHOLD);
    widestText = -1;
    measuredFont = null;
    measuredTrailing = -1;
    // 旧行节点即将丢弃：先收掉指向它们的选区与钉住集合。
    selection.clear();
    pinnedRows.clear();
    clearRows();
    resetCaretBlink();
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
    ensureWrappedRows();
    Insets insets = getInsets();
    return insets.getTop() + insets.getBottom() + rowCount() * rowHeight;
  }

  @Override
  protected double computePrefWidth(double height) {
    ensureWrappedRows();
    // 在算 prefWidth 的时机测量：这里只是查询，不改布局；测量结果直接决定这次布局里
    // 滚动容器给内容多宽，也就决定了要不要出现横向滚动条。
    measureContentWidth();
    Insets insets = getInsets();
    // 内容宽 = 行号列 + 最宽一行；比视口窄时撑满视口，
    // 这样短文件的行底色仍铺满整宽，又不会凭空长出一条横向滚动条。
    double content = insets.getLeft() + insets.getRight() + gutter + Math.max(0, widestText);
    return Math.max(content, viewportWidth());
  }

  @Override
  protected void layoutChildren() {
    ensureWrappedRows();
    if (rowsStale) {
      // 折行参数变化后视觉行数变了：旧行绑定的是旧段，先清空重建。
      selection.clear();
      pinnedRows.clear();
      clearRows();
      rowsStale = false;
    }
    Insets insets = getInsets();
    // 选区带铺满整行高（宿主是每一行 HBox，行内坐标从 0 起），避免多行选中时行间露出横向断裂带。
    selection.bandRows(rowHeight, 0);
    int totalRows = rowCount();
    double viewportHeight = scroll.getViewportBounds().getHeight();
    double totalHeight = insets.getTop() + insets.getBottom() + totalRows * rowHeight;
    double offset = scroll.getVvalue() * Math.max(0, totalHeight - viewportHeight);

    int first = Math.max(0,
        (int) Math.floor((offset - insets.getTop()) / rowHeight) - OVERSCAN);
    first = Math.min(first, totalRows);
    int last = Math.min(totalRows,
        (int) Math.ceil((offset + viewportHeight - insets.getTop()) / rowHeight) + OVERSCAN);
    last = Math.max(first, last);

    // 有选区 / 正在拖选时，窗口里已经物化的行不再回收，跨行选区才不会断。
    updatePinnedRows();

    // 移出窗口且未被钉住的行回收进池子：节点留着给随后进窗口的行复用，窗口外不保留行。
    boolean structureChanged = false;
    Iterator<Map.Entry<Integer, Row>> iterator = rows.entrySet().iterator();
    while (iterator.hasNext()) {
      Map.Entry<Integer, Row> entry = iterator.next();
      if ((entry.getKey() < first || entry.getKey() >= last)
          && !pinnedRows.contains(entry.getKey())) {
        getChildren().remove(entry.getValue().box);
        recycle(entry.getValue());
        iterator.remove();
        structureChanged = true;
      }
    }

    double width = Math.max(0, getWidth() - insets.getLeft() - insets.getRight());
    List<Row> added = new ArrayList<>();
    for (int index = first; index < last; index++) {
      if (rows.containsKey(index)) {
        continue;
      }
      Row row = takeRow(index);
      rows.put(index, row);
      added.add(row);
      structureChanged = true;
    }
    if (structureChanged) {
      // 复制按场景图顺序拼接文本：向上滚动时新补的行必须插回行号顺序，不能一律追加到末尾。
      syncChildren();
      // 行到这一刻才在场景里，applyCss 也才有效：挂之前补 CSS 是空操作，那一帧就会画成默认黑。
      for (Row row : added) {
        row.applyPendingCss();
      }
    }

    double y = insets.getTop() + first * rowHeight;
    for (int index = first; index < last; index++, y += rowHeight) {
      Row row = rows.get(index);
      row.box.resizeRelocate(insets.getLeft(), y, width, rowHeight);
      row.applyOpticalShift();
    }
    // 被钉住但已在窗口外的行保持在原行位置；宽度变化（例如窗口缩放）时一并跟随。
    for (int index : pinnedRows) {
      if (index >= first && index < last) {
        continue;
      }
      Row row = rows.get(index);
      if (row != null) {
        row.box.resizeRelocate(insets.getLeft(), insets.getTop() + index * rowHeight, width,
            rowHeight);
        row.applyOpticalShift();
      }
    }
    positionCaret(insets, first, last);
  }

  /**
   * 把光标竖线摆到当前逻辑行 / 列对应的像素位置；窗口外时隐藏。
   *
   * @param insets 容器内边距
   * @param first  当前窗口首个视觉行
   * @param last   当前窗口末尾视觉行（不含）
   */
  private void positionCaret(Insets insets, int first, int last) {
    if (!editable) {
      caretInViewport = false;
      updateCaretVisibility();
      return;
    }
    int visualRow = visualRowOfCaret();
    caretInViewport = visualRow >= first && visualRow < last;
    if (!caretInViewport) {
      updateCaretVisibility();
      return;
    }
    double x = insets.getLeft() + gutter + measurePrefix(lines[caretLine], caretColumn);
    // 光标跟随 TextFlow 的实际行盒与字体自身行高，而不是用固定 +2 / -4 去猜：
    // HBox 把 TextFlow 垂直居中后，选区蓝底正是以「流顶部 + 字体行高 / 2」为中心。
    // 光标采用同一中心与高度，才能在任意字体 / 行高倍率下都落在蓝底正中。
    double rowTop = insets.getTop() + visualRow * rowHeight;
    Row row = rows.get(visualRow);
    double lineHeightPx = fontLineHeight > 0 ? fontLineHeight : rowHeight;
    double flowTop = (rowHeight - lineHeightPx) / 2.0;
    if (row != null) {
      if (row.box.isNeedsLayout()) {
        row.box.layout();
      }
      Bounds flowBounds = row.flow.getBoundsInParent();
      if (flowBounds != null && flowBounds.getHeight() > 0 && Double.isFinite(flowBounds.getMinY())) {
        flowTop = flowBounds.getMinY();
      }
    }
    double caretHeight = Math.max(1.0, Math.min(lineHeightPx, rowHeight));
    double centerY = flowTop + lineHeightPx / 2.0;
    double y = rowTop + centerY - caretHeight / 2.0;
    placeSnappedCaret(x, y, caretHeight);
    updateCaretVisibility();
  }

  /**
   * 把光标竖条对齐到设备像素网格，并取整数物理像素宽度（与输入框的 CaretPixelSnap 一致）。
   *
   * @param localX          未对齐时在 CodeLinesView 坐标系里的左边界
   * @param localY          未对齐时在 CodeLinesView 坐标系里的上边界
   * @param preferredHeight 期望的逻辑高度
   */
  private void placeSnappedCaret(double localX, double localY, double preferredHeight) {
    Scene scene = getScene();
    Window window = scene == null ? null : scene.getWindow();
    double renderX = window == null ? 1.0 : window.getRenderScaleX();
    double renderY = window == null ? 1.0 : window.getRenderScaleY();
    if (!(renderX > 0.01) || !Double.isFinite(renderX)) {
      renderX = 1.0;
    }
    if (!(renderY > 0.01) || !Double.isFinite(renderY)) {
      renderY = 1.0;
    }
    Point2D origin = localToScene(localX, localY);
    Point2D unitX = localToScene(localX + 1, localY);
    Point2D unitY = localToScene(localX, localY + 1);
    Point2D zero = localToScene(0, 0);
    double scaleX = unitX.getX() - origin.getX();
    double scaleY = unitY.getY() - origin.getY();
    if (!(scaleX > 0.01) || !(scaleY > 0.01)
        || !Double.isFinite(scaleX) || !Double.isFinite(scaleY)) {
      caret.resizeRelocate(localX, localY, 1, preferredHeight);
      return;
    }
    double deviceScaleX = scaleX * renderX;
    double deviceScaleY = scaleY * renderY;
    int physicalWidth = Math.max(1, (int) Math.round(deviceScaleX));
    int physicalHeight = Math.max(1, (int) Math.round(preferredHeight * deviceScaleY));
    double targetSceneX = Math.round(origin.getX() * renderX) / renderX;
    double targetSceneY = Math.round(origin.getY() * renderY) / renderY;
    double localLeft = (targetSceneX - zero.getX()) / scaleX;
    double localTop = (targetSceneY - zero.getY()) / scaleY;
    caret.resizeRelocate(localLeft, localTop,
        physicalWidth / deviceScaleX, physicalHeight / deviceScaleY);
  }

  /** 按可编辑、焦点、视口与闪烁相位更新光标可见性。 */
  private void updateCaretVisibility() {
    boolean show = editable && isFocused() && getScene() != null
        && caretInViewport && caretBlinkOn;
    if (caret.isVisible() != show) {
      caret.setVisible(show);
    }
  }

  /** 闪烁帧切换：只改可见性，不重新布局。 */
  private void setCaretBlinkOn(boolean on) {
    if (caretBlinkOn == on) {
      return;
    }
    caretBlinkOn = on;
    updateCaretVisibility();
  }

  /** 开始闪烁：从“可见”相位起跑（和原生输入框一致）。 */
  private void startCaretBlink() {
    caretBlink.stop();
    caretBlinkOn = true;
    if (editable && isFocused() && getScene() != null) {
      caretBlink.playFromStart();
    }
    updateCaretVisibility();
  }

  /** 停止闪烁并回到可见相位，失焦 / 只读 / 销毁时调用。 */
  private void stopCaretBlink() {
    caretBlink.stop();
    caretBlinkOn = true;
    updateCaretVisibility();
  }

  /** 输入或移动光标后重置闪烁周期：光标先保持实心 500ms。 */
  private void resetCaretBlink() {
    caretBlinkOn = true;
    if (editable && isFocused() && getScene() != null) {
      caretBlink.playFromStart();
    }
    updateCaretVisibility();
  }

  /** 光标所在视觉行（普通文件就是逻辑行；超长折行时找包含光标列的那一段）。 */
  private int visualRowOfCaret() {
    if (segmentLine == null) {
      return Math.max(0, Math.min(caretLine, lines.length - 1));
    }
    int fallback = 0;
    for (int row = 0; row < segmentLine.length; row++) {
      if (segmentLine[row] < caretLine) {
        continue;
      }
      if (segmentLine[row] > caretLine) {
        break;
      }
      fallback = row;
      if (caretColumn < segmentEnd[row]) {
        return row;
      }
    }
    return fallback;
  }

  /**
   * 等宽字体变化后按字号比例更新行高、行号列宽与内容宽度缓存。
   *
   * @param font 当前代码正文样式解析出的字体
   */
  /**
   * 设置文件编辑器行高倍率；不改变字体族与字号，只重算行高、行号列与滚动位置。
   *
   * @param value 行高倍率
   */
  void setLineHeight(double value) {
    if (!Double.isFinite(value) || value <= 0 || Math.abs(value - lineHeight) < 0.001) {
      return;
    }
    lineHeight = value;
    Font font = measureText.getFont();
    if (font != null) {
      updateFontMetrics(font);
    }
  }

  private void updateFontMetrics(Font font) {
    if (font == null || !(font.getSize() > 0)) {
      return;
    }
    double scale = font.getSize() / 12.5;
    double nextRowHeight = Math.max(12.0,
        Math.round(font.getSize() * lineHeight * 10.0) / 10.0);
    double nextCharWidth = Math.max(4.0,
        Math.round(NUMBER_CHAR_WIDTH * scale * 100.0) / 100.0);
    double nextFontLineHeight = measureFontLineHeight(font);
    double capCenter = visualCenter(font, "H");
    double xCenter = visualCenter(font, "x");
    double nextOpticalCenter = Double.isFinite(capCenter) && Double.isFinite(xCenter)
        ? (capCenter + xCenter) / 2.0 : 0.0;
    double cjkCenter = visualCenter(font, "\u4E2D");
    double emojiCenter = visualCenter(font, "\uD83D\uDE00");
    double digitCenter = visualCenter(font, "0");
    double delimiterCenter = visualCenter(font, "(");
    double nextCjkShift = Double.isFinite(cjkCenter) ? nextOpticalCenter - cjkCenter : 0.0;
    double nextEmojiShift = Double.isFinite(emojiCenter) ? nextOpticalCenter - emojiCenter : 0.0;
    double nextDelimiterShift = Double.isFinite(xCenter) && Double.isFinite(delimiterCenter)
        ? xCenter - delimiterCenter : 0.0;
    double nextDigitCenter = Double.isFinite(digitCenter) ? digitCenter : nextOpticalCenter;
    if (Math.abs(nextRowHeight - rowHeight) < 0.05
        && Math.abs(nextCharWidth - numberCharWidth) < 0.01
        && Math.abs(nextFontLineHeight - fontLineHeight) < 0.05
        && Math.abs(nextOpticalCenter - opticalCenter) < 0.02
        && Math.abs(nextCjkShift - cjkOpticalShift) < 0.02
        && Math.abs(nextEmojiShift - emojiOpticalShift) < 0.02
        && Math.abs(nextDelimiterShift - delimiterOpticalShift) < 0.02
        && Math.abs(nextDigitCenter - digitOpticalCenter) < 0.02) {
      return;
    }
    rowHeight = nextRowHeight;
    numberCharWidth = nextCharWidth;
    fontLineHeight = nextFontLineHeight;
    opticalCenter = nextOpticalCenter;
    cjkOpticalShift = nextCjkShift;
    emojiOpticalShift = nextEmojiShift;
    delimiterOpticalShift = nextDelimiterShift;
    digitOpticalCenter = nextDigitCenter;
    gutter = NUMBER_GAP_LEFT + NUMBER_GAP_RIGHT + digits * numberCharWidth;
    widestText = -1;
    measuredFont = null;
    measuredTrailing = -1;
    segmentLine = null;
    segmentStart = null;
    segmentEnd = null;
    wrapColumns = -1;
    wrappedFont = null;
    rowsStale = hasLongLines;
    for (Row row : rows.values()) {
      row.applyGutter();
      row.applyRowHeight();
      row.rebind();
    }
    for (Row row : pool) {
      row.applyGutter();
      row.applyRowHeight();
      row.rebind();
    }
    updateCaretVisibility();
    requestLayout();
    scroll.requestLayout();
    scrollCaretIntoView();
  }

  /** 取一行渲染：优先复用池里的节点（已带主题色与字体），池空才新建。 */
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

  /**
   * 量一次内容宽度（最宽一行 + 行尾留白）。
   *
   * <p>字体取自隐藏探针的 CSS 结果，因此不用等行节点建出来；只有字体或行尾留白变了
   * （主题切换、字号变化、CSS 刚刚应用）才真的重算一次。</p>
   */
  private void measureContentWidth() {
    if (lines.length == 0) {
      widestText = 0;
      return;
    }
    Font font = measureText.getFont();
    if (font == null) {
      return;
    }
    double trailing = measureFlow.getInsets().getRight();
    if (font.equals(measuredFont) && trailing == measuredTrailing && widestText >= 0) {
      return;
    }
    measuredFont = font;
    measuredTrailing = trailing;
    widestText = LineWidths.widestPixels(Arrays.asList(lines), widestCandidates, font) + trailing;
  }

  /** 视觉行数：普通文件等于逻辑行数，含极长行时等于折行后的段数。 */
  private int rowCount() {
    return segmentLine == null ? lines.length : segmentLine.length;
  }

  /**
   * 确保极长行按当前字体与视口宽度折成视觉行。
   *
   * <p>只重建分段表，不在这里动场景图：{@code computePrefHeight} 会在布局前查询总高度，
   * 若这时清空子节点会打断父容器的遍历；真正回收旧行交给下一次 {@code layoutChildren}。</p>
   */
  private void ensureWrappedRows() {
    if (!hasLongLines) {
      segmentLine = null;
      return;
    }
    Font font = measureText.getFont();
    if (font == null) {
      font = Font.getDefault();
    }
    double charWidth = charWidth(font);
    double viewport = viewportWidth();
    if (viewport <= 0) {
      viewport = 800;
    }
    double trailing = Math.max(4, measureFlow.getInsets().getRight());
    double available = viewport - gutter - trailing - charWidth * 2;
    int rawColumns = (int) Math.floor(Math.max(0, available) / charWidth);
    int columns = Math.max(MIN_WRAP_COLUMNS,
        (rawColumns / WRAP_COLUMN_STEP) * WRAP_COLUMN_STEP);
    if (segmentLine != null && columns == wrapColumns && font.equals(wrappedFont)) {
      return;
    }
    wrapColumns = columns;
    wrappedFont = font;
    rebuildSegments(columns);
    rowsStale = true;
  }

  /** 鼠标左键放置光标（拖选仍由 FTextSelection 处理，两者互不拦截）。 */
  private void handleMousePressed(MouseEvent event) {
    if (!editable || event.getButton() != MouseButton.PRIMARY) {
      return;
    }
    restoreEditorFocus();
    Insets insets = getInsets();
    int total = Math.max(1, rowCount());
    int visual = (int) Math.floor((event.getY() - insets.getTop()) / rowHeight);
    visual = Math.max(0, Math.min(total - 1, visual));
    int lineIndex;
    int baseColumn;
    int endColumn;
    if (segmentLine == null) {
      lineIndex = Math.min(visual, lines.length - 1);
      baseColumn = 0;
      endColumn = lines[lineIndex].length();
    } else {
      lineIndex = segmentLine[visual];
      baseColumn = segmentStart[visual];
      endColumn = segmentEnd[visual];
    }
    double localX = event.getX() - insets.getLeft() - gutter;
    String segment = lines[lineIndex].substring(baseColumn, endColumn);
    setCaret(lineIndex, baseColumn + columnAtX(segment, localX));
  }

  /** 让编辑区重新拿回键盘焦点；ScrollPane 在鼠标事件末尾可能再次抢走，所以在下一帧兜底一次。 */
  private void restoreEditorFocus() {
    if (!editable) {
      return;
    }
    if (!isFocused()) {
      requestFocus();
    }
    Platform.runLater(() -> {
      if (editable && getScene() != null && !isFocused()) {
        requestFocus();
      }
    });
  }

  /**
   * 当前键盘事件是否属于编辑区：焦点必须落在滚动容器内部，滚动条上的按键不抢。
   *
   * @return true 表示可以按编辑键处理
   */
  private boolean ownsKeyboardFocus() {
    Scene scene = getScene();
    if (scene == null) {
      return true;
    }
    Node owner = scene.getFocusOwner();
    if (owner == null) {
      return true;
    }
    if (owner == this) {
      return true;
    }
    Node node = owner;
    while (node != null && node != scroll) {
      if (node instanceof ScrollBar || node.getStyleClass().contains("scroll-bar")) {
        return false;
      }
      node = node.getParent();
    }
    return node == scroll;
  }

  /** 键盘按下：保存请求、光标移动、编辑键与撤销重做。 */
  private void handleKeyPressed(KeyEvent event) {
    KeyCode code = event.getCode();
    if (code == KeyCode.S && (event.isShortcutDown() || event.isControlDown() || event.isMetaDown())) {
      onSaveRequested.run();
      event.consume();
      return;
    }
    if (!editable || !ownsKeyboardFocus()) {
      return;
    }
    if (!isFocused()) {
      requestFocus();
    }
    boolean shortcut = event.isShortcutDown() || event.isControlDown() || event.isMetaDown();
    boolean handled = true;
    if (shortcut && code == KeyCode.V) {
      paste();
    } else if (shortcut && code == KeyCode.Z) {
      if (event.isShiftDown()) {
        redo();
      } else {
        undo();
      }
    } else if (shortcut && code == KeyCode.Y) {
      redo();
    } else if (shortcut) {
      handled = false;
    } else {
      switch (code) {
        case LEFT -> moveLeft();
        case RIGHT -> moveRight();
        case UP -> moveLine(-1);
        case DOWN -> moveLine(1);
        case HOME -> setCaret(caretLine, 0);
        case END -> setCaret(caretLine, lines[caretLine].length());
        case BACK_SPACE -> backspace();
        case DELETE -> deleteForward();
        case ENTER -> insertText("\n");
        case TAB -> insertText("  ");
        case PAGE_UP -> movePage(-1);
        case PAGE_DOWN -> movePage(1);
        default -> handled = false;
      }
    }
    if (handled) {
      event.consume();
    }
  }

  /** 字符输入（含输入法提交的字符）。 */
  private void handleKeyTyped(KeyEvent event) {
    if (!editable || !ownsKeyboardFocus()) {
      return;
    }
    if (!isFocused()) {
      requestFocus();
    }
    if (event.isControlDown() || event.isMetaDown()
        || event.isShortcutDown() || event.isAltDown()) {
      return;
    }
    String ch = event.getCharacter();
    if (ch == null || ch.isEmpty()) {
      return;
    }
    char first = ch.charAt(0);
    if (first < 0x20 || first == 0x7f) {
      return;
    }
    insertText(ch);
    event.consume();
  }

  /**
   * 在当前光标处插入文本（可包含换行）。
   *
   * @param text 待插入文本
   */
  void insertText(String text) {
    if (!editable || text == null || text.isEmpty()) {
      return;
    }
    String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
    pushUndo();
    if (selection.hasSelection() || selection.isDragging()) {
      selection.clear();
    }
    String line = lines[caretLine];
    String before = line.substring(0, caretColumn);
    String after = line.substring(caretColumn);
    int newline = normalized.indexOf('\n');
    if (newline < 0) {
      lines[caretLine] = before + normalized + after;
      caretColumn += normalized.length();
    } else {
      String[] parts = normalized.split("\n", -1);
      int added = parts.length - 1;
      String[] next = new String[lines.length + added];
      System.arraycopy(lines, 0, next, 0, caretLine);
      next[caretLine] = before + parts[0];
      for (int i = 1; i < parts.length - 1; i++) {
        next[caretLine + i] = parts[i];
      }
      next[caretLine + added] = parts[parts.length - 1] + after;
      System.arraycopy(lines, caretLine + 1, next, caretLine + added + 1,
          lines.length - caretLine - 1);
      lines = next;
      caretLine += added;
      caretColumn = parts[parts.length - 1].length();
    }
    afterEdit();
  }

  /** 退格：删光标前一个字符；位于行首时与上一行合并。 */
  void backspace() {
    if (!editable) {
      return;
    }
    if (caretColumn > 0) {
      pushUndo();
      clearSelectionOnEdit();
      String line = lines[caretLine];
      int delta = caretColumn >= 2
          && Character.isLowSurrogate(line.charAt(caretColumn - 1))
          && Character.isHighSurrogate(line.charAt(caretColumn - 2)) ? 2 : 1;
      lines[caretLine] = line.substring(0, caretColumn - delta) + line.substring(caretColumn);
      caretColumn -= delta;
      afterEdit();
    } else if (caretLine > 0) {
      pushUndo();
      clearSelectionOnEdit();
      String merged = lines[caretLine - 1] + lines[caretLine];
      int prevLength = lines[caretLine - 1].length();
      String[] next = new String[lines.length - 1];
      System.arraycopy(lines, 0, next, 0, caretLine - 1);
      next[caretLine - 1] = merged;
      System.arraycopy(lines, caretLine + 1, next, caretLine, lines.length - caretLine - 1);
      lines = next;
      caretLine--;
      caretColumn = prevLength;
      afterEdit();
    }
  }

  /** Delete：删光标后一个字符；位于行尾时与下一行合并。 */
  void deleteForward() {
    if (!editable) {
      return;
    }
    String line = lines[caretLine];
    if (caretColumn < line.length()) {
      pushUndo();
      clearSelectionOnEdit();
      int delta = caretColumn + 1 < line.length()
          && Character.isHighSurrogate(line.charAt(caretColumn))
          && Character.isLowSurrogate(line.charAt(caretColumn + 1)) ? 2 : 1;
      lines[caretLine] = line.substring(0, caretColumn) + line.substring(caretColumn + delta);
      afterEdit();
    } else if (caretLine < lines.length - 1) {
      pushUndo();
      clearSelectionOnEdit();
      int currentLength = line.length();
      String merged = line + lines[caretLine + 1];
      String[] next = new String[lines.length - 1];
      System.arraycopy(lines, 0, next, 0, caretLine);
      next[caretLine] = merged;
      System.arraycopy(lines, caretLine + 2, next, caretLine + 1,
          lines.length - caretLine - 2);
      lines = next;
      caretColumn = currentLength;
      afterEdit();
    }
  }

  /** 粘贴系统剪贴板里的文本。 */
  private void paste() {
    String clip = Clipboard.getSystemClipboard().getString();
    if (clip != null && !clip.isEmpty()) {
      insertText(clip);
    }
  }

  /** 左移一个字符（跨行到上一行行尾）。 */
  private void moveLeft() {
    if (caretColumn > 0) {
      String line = lines[caretLine];
      int delta = caretColumn >= 2
          && Character.isLowSurrogate(line.charAt(caretColumn - 1))
          && Character.isHighSurrogate(line.charAt(caretColumn - 2)) ? 2 : 1;
      setCaret(caretLine, caretColumn - delta);
    } else if (caretLine > 0) {
      setCaret(caretLine - 1, lines[caretLine - 1].length());
    }
  }

  /** 右移一个字符（跨行到下一行行首）。 */
  private void moveRight() {
    String line = lines[caretLine];
    if (caretColumn < line.length()) {
      int delta = caretColumn + 1 < line.length()
          && Character.isHighSurrogate(line.charAt(caretColumn))
          && Character.isLowSurrogate(line.charAt(caretColumn + 1)) ? 2 : 1;
      setCaret(caretLine, caretColumn + delta);
    } else if (caretLine < lines.length - 1) {
      setCaret(caretLine + 1, 0);
    }
  }

  /** 上下移动一行（列尽量保持，超出行尾则夹到行尾）。 */
  private void moveLine(int delta) {
    setCaret(caretLine + delta, caretColumn);
  }

  /** 上下翻页。 */
  private void movePage(int direction) {
    double viewport = scroll.getViewportBounds().getHeight();
    int pageRows = Math.max(1, (int) Math.floor(viewport / rowHeight) - 1);
    setCaret(caretLine + direction * pageRows, caretColumn);
  }

  /**
   * 直接移动光标（测试与点击/键盘共用）。
   *
   * @param line   逻辑行（0 起）
   * @param column 字符列（0 起）
   */
  void setCaret(int line, int column) {
    int targetLine = Math.max(0, Math.min(line, lines.length - 1));
    int maxColumn = lines[targetLine].length();
    int targetColumn = Math.max(0, Math.min(column, maxColumn));
    // 不要把光标停在代理对中间，否则下一次输入会拆坏字符。
    if (targetColumn > 0 && targetColumn < maxColumn
        && Character.isLowSurrogate(lines[targetLine].charAt(targetColumn))
        && Character.isHighSurrogate(lines[targetLine].charAt(targetColumn - 1))) {
      targetColumn--;
    }
    caretLine = targetLine;
    caretColumn = targetColumn;
    if (selection.hasSelection() || selection.isDragging()) {
      selection.clear();
    }
    resetCaretBlink();
    requestLayout();
    scrollCaretIntoView();
  }

  /** 撤销。 */
  void undo() {
    if (undoStack.isEmpty()) {
      return;
    }
    redoStack.addLast(snapshot());
    restore(undoStack.removeLast());
  }

  /** 重做。 */
  void redo() {
    if (redoStack.isEmpty()) {
      return;
    }
    undoStack.addLast(snapshot());
    restore(redoStack.removeLast());
  }

  /** 当前状态快照。 */
  private EditSnapshot snapshot() {
    return new EditSnapshot(lines.clone(), trailingNewline, caretLine, caretColumn);
  }

  /** 编辑前记录撤销点。 */
  private void pushUndo() {
    undoStack.addLast(snapshot());
    if (undoStack.size() > MAX_UNDO) {
      undoStack.removeFirst();
    }
    redoStack.clear();
  }

  /** 恢复快照。 */
  private void restore(EditSnapshot state) {
    lines = state.lines().clone();
    trailingNewline = state.trailingNewline();
    caretLine = state.caretLine();
    caretColumn = state.caretColumn();
    boolean wasDirty = dirty;
    dirty = !text().equals(savedContent);
    refreshAfterMutation();
    if (wasDirty != dirty) {
      onDirtyChanged.run();
    }
  }

  /** 普通编辑后置脏并刷新可见行。 */
  private void afterEdit() {
    boolean wasDirty = dirty;
    dirty = true;
    refreshAfterMutation();
    if (!wasDirty) {
      onDirtyChanged.run();
    }
  }

  /** 编辑前清掉旧的拖选选区（文字节点原地变文本后选区区间失效）。 */
  private void clearSelectionOnEdit() {
    if (selection.hasSelection() || selection.isDragging()) {
      selection.clear();
    }
  }

  /** 正文变化后重绑已物化行、更新宽度测量与光标，不重建整份节点。 */
  private void refreshAfterMutation() {
    clearSelectionOnEdit();
    caretLine = Math.max(0, Math.min(caretLine, lines.length - 1));
    caretColumn = Math.max(0, Math.min(caretColumn, lines[caretLine].length()));
    hasLongLines = false;
    for (String line : lines) {
      if (line.length() > WRAP_THRESHOLD) {
        hasLongLines = true;
        break;
      }
    }
    segmentLine = null;
    segmentStart = null;
    segmentEnd = null;
    wrapColumns = -1;
    wrappedFont = null;
    rowsStale = hasLongLines;
    digits = Math.max(MIN_DIGITS, String.valueOf(Math.max(1, lines.length)).length());
    gutter = NUMBER_GAP_LEFT + NUMBER_GAP_RIGHT + digits * numberCharWidth;
    widestCandidates = LineWidths.widestIndices(Arrays.asList(lines), WRAP_THRESHOLD);
    widestText = -1;
    measuredFont = null;
    measuredTrailing = -1;
    if (!rowsStale) {
      Iterator<Map.Entry<Integer, Row>> iterator = rows.entrySet().iterator();
      while (iterator.hasNext()) {
        Map.Entry<Integer, Row> entry = iterator.next();
        if (entry.getKey() < 0 || entry.getKey() >= lines.length) {
          getChildren().remove(entry.getValue().box);
          recycle(entry.getValue());
          iterator.remove();
        } else {
          entry.getValue().bind(entry.getKey());
        }
      }
    }
    resetCaretBlink();
    requestLayout();
    scroll.requestLayout();
    scrollCaretIntoView();
    onEdited.run();
  }

  /** 让光标保持在视口内（纵向优先，横向按已量内容宽度夹取）。 */
  private void scrollCaretIntoView() {
    if (getScene() == null) {
      return;
    }
    Insets insets = getInsets();
    int visualRow = visualRowOfCaret();
    double viewportHeight = scroll.getViewportBounds().getHeight();
    double totalHeight = insets.getTop() + insets.getBottom()
        + Math.max(1, rowCount()) * rowHeight;
    double verticalRange = totalHeight - viewportHeight;
    if (viewportHeight > 0 && verticalRange > 0) {
      double offset = scroll.getVvalue() * verticalRange;
      double top = insets.getTop() + visualRow * rowHeight;
      double bottom = top + rowHeight;
      double margin = rowHeight;
      if (top < offset) {
        scroll.setVvalue(clamp01((top - margin) / verticalRange));
      } else if (bottom > offset + viewportHeight) {
        scroll.setVvalue(clamp01((bottom + margin - viewportHeight) / verticalRange));
      }
    }
    double viewportWidth = scroll.getViewportBounds().getWidth();
    if (viewportWidth <= 0 || widestText < 0) {
      return;
    }
    double contentWidth = insets.getLeft() + insets.getRight() + gutter
        + Math.max(0, widestText);
    double horizontalRange = contentWidth - viewportWidth;
    if (horizontalRange <= 0) {
      return;
    }
    double offset = scroll.getHvalue() * horizontalRange;
    double caretX = insets.getLeft() + gutter + measurePrefix(lines[caretLine], caretColumn);
    double margin = 32;
    if (caretX < offset + margin) {
      scroll.setHvalue(clamp01((caretX - margin) / horizontalRange));
    } else if (caretX > offset + viewportWidth - margin) {
      scroll.setHvalue(clamp01((caretX + margin - viewportWidth) / horizontalRange));
    }
  }

  private static double clamp01(double value) {
    return Math.max(0, Math.min(1, value));
  }

  /** 测量一行前缀的像素宽（等宽 / CJK 回退都按真实字体测量）。 */
  private double measurePrefix(String text, int column) {
    int end = Math.max(0, Math.min(column, text.length()));
    if (end == 0) {
      return 0;
    }
    Font font = measureText.getFont();
    if (font == null) {
      font = Font.getDefault();
    }
    caretProbe.setFont(font);
    caretProbe.setText(text.substring(0, end));
    double width = caretProbe.getLayoutBounds().getWidth();
    return Double.isFinite(width) ? width : 0;
  }

  /** 按像素 x 找最接近的字符列。 */
  private int columnAtX(String text, double x) {
    if (text.isEmpty() || x <= 0) {
      return 0;
    }
    double total = measurePrefix(text, text.length());
    if (x >= total) {
      return text.length();
    }
    int low = 0;
    int high = text.length();
    while (low < high) {
      int mid = (low + high) >>> 1;
      if (measurePrefix(text, mid) < x) {
        low = mid + 1;
      } else {
        high = mid;
      }
    }
    int best = low;
    if (best > 0) {
      double left = measurePrefix(text, best - 1);
      double right = measurePrefix(text, best);
      if (x - left <= right - x) {
        best--;
      }
    }
    if (best > 0 && best < text.length()
        && Character.isLowSurrogate(text.charAt(best))
        && Character.isHighSurrogate(text.charAt(best - 1))) {
      best--;
    }
    return best;
  }
  /**
   * 用 VISUAL bounds 测量一个字样相对基线的墨迹垂直中心。
   *
   * @param font   当前行字体
   * @param sample 测量样例
   * @return 相对基线的墨迹中心偏移（负值在基线上方）；测量失败返回 NaN
   */
  private double visualCenter(Font font, String sample) {
    if (font == null) {
      return Double.NaN;
    }
    inkProbe.setFont(font);
    inkProbe.setText(sample);
    Bounds bounds = inkProbe.getLayoutBounds();
    if (bounds == null || bounds.getHeight() <= 0 || !Double.isFinite(bounds.getMinY())) {
      return Double.NaN;
    }
    return (bounds.getMinY() + bounds.getMaxY()) / 2.0;
  }

  /** 字体独占一行的行高（与选区蓝底使用同一探针文本，保证光标 / 蓝底同源）。 */
  private static double measureFontLineHeight(Font font) {
    if (font == null) {
      return 0;
    }
    Text probe = new Text("Xg");
    probe.setFont(font);
    double height = probe.getLayoutBounds().getHeight();
    return height > 0 && Double.isFinite(height) ? height : 0;
  }

  /** 等宽字体单字符像素宽；字体度量失败时退化为 7.5px。 */
  private static double charWidth(Font font) {
    Text probe = new Text("MMMMMMMMMM");
    probe.setFont(font);
    double width = probe.getLayoutBounds().getWidth() / 10.0;
    return width > 0 && Double.isFinite(width) ? width : 7.5;
  }

  /** 把文本切成显示列数不超过 {@code columns} 的段；普通行保持一段不变。 */
  private void rebuildSegments(int columns) {
    int capacity = Math.max(16, lines.length);
    int[] lineIndexes = new int[capacity];
    int[] starts = new int[capacity];
    int[] ends = new int[capacity];
    int count = 0;
    for (int lineIndex = 0; lineIndex < lines.length; lineIndex++) {
      String line = lines[lineIndex];
      if (line.length() <= WRAP_THRESHOLD) {
        if (count == lineIndexes.length) {
          int next = lineIndexes.length * 2;
          lineIndexes = Arrays.copyOf(lineIndexes, next);
          starts = Arrays.copyOf(starts, next);
          ends = Arrays.copyOf(ends, next);
        }
        lineIndexes[count] = lineIndex;
        starts[count] = 0;
        ends[count] = line.length();
        count++;
        continue;
      }
      int from = 0;
      int index = 0;
      int used = 0;
      while (index < line.length()) {
        int codePoint = line.codePointAt(index);
        int width = LineWidths.columns(codePoint);
        if (index > from && used + width > columns) {
          if (count == lineIndexes.length) {
            int next = lineIndexes.length * 2;
            lineIndexes = Arrays.copyOf(lineIndexes, next);
            starts = Arrays.copyOf(starts, next);
            ends = Arrays.copyOf(ends, next);
          }
          lineIndexes[count] = lineIndex;
          starts[count] = from;
          ends[count] = index;
          count++;
          from = index;
          used = 0;
        }
        used += width;
        index += Character.charCount(codePoint);
      }
      if (from < line.length()) {
        if (count == lineIndexes.length) {
          int next = lineIndexes.length * 2;
          lineIndexes = Arrays.copyOf(lineIndexes, next);
          starts = Arrays.copyOf(starts, next);
          ends = Arrays.copyOf(ends, next);
        }
        lineIndexes[count] = lineIndex;
        starts[count] = from;
        ends[count] = line.length();
        count++;
      }
    }
    segmentLine = Arrays.copyOf(lineIndexes, count);
    segmentStart = Arrays.copyOf(starts, count);
    segmentEnd = Arrays.copyOf(ends, count);
  }

  /** 视口宽；还没布局出视口时退化为滚动容器自身的宽度。 */
  private double viewportWidth() {
    double viewport = scroll.getViewportBounds().getWidth();
    return viewport > 0 ? viewport : scroll.getWidth();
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

  /** 回收全部行节点（节点进池子，换文件后直接复用）。 */
  private void clearRows() {
    for (Row row : rows.values()) {
      getChildren().remove(row.box);
      recycle(row);
    }
    rows.clear();
  }

  /** 行节点按行号顺序重建场景图；测量探针始终留在最后（不可见、不参与布局）。 */
  private void syncChildren() {
    List<Node> all = new ArrayList<>(rows.size() + 1);
    for (Row row : rows.values()) {
      all.add(row.box);
    }
    all.add(caret);
    all.add(measureFlow);
    getChildren().setAll(all);
  }

  /** 一行语法着色后的一段文字。 */
  private record Token(String text, String style) {}

  /** 最终渲染的一段文字：在语法片段基础上按回退字形拆开并带垂直修正。 */
  private record Span(String text, String style, double shift) {}

  /** 把语法片段展开为渲染片段：CJK / emoji 回退字形单独成段并带上光学垂直修正。 */
  private List<Span> withFallbackShifts(List<Token> tokens) {
    List<Span> out = new ArrayList<>(tokens.size() + 2);
    for (Token token : tokens) {
      String value = token.text();
      int length = value.length();
      if (length == 0) {
        out.add(new Span("", token.style(), 0));
        continue;
      }
      int start = 0;
      int kind = 0;
      for (int index = 0; index < length; ) {
        int codePoint = value.codePointAt(index);
        int next = index + Character.charCount(codePoint);
        int nextKind = fallbackKind(codePoint);
        if (nextKind < 0) {
          nextKind = kind;
        }
        if (nextKind != kind) {
          if (index > start) {
            out.add(new Span(value.substring(start, index), token.style(), shiftFor(kind)));
          }
          start = index;
          kind = nextKind;
        }
        index = next;
      }
      if (start < length) {
        out.add(new Span(value.substring(start), token.style(), shiftFor(kind)));
      }
    }
    return out;
  }

  /** 回退字形类别对应的垂直修正。 */
  private double shiftFor(int kind) {
    if (kind == 1) {
      return cjkOpticalShift;
    }
    if (kind == 2) {
      return emojiOpticalShift;
    }
    return kind == 3 ? delimiterOpticalShift : 0.0;
  }

  /**
   * 字形类别：0 主字体（拉丁 / 常见符号），1 CJK / 全角，2 emoji / 杂项符号，
   * 3 括号类高符号；变体选择符与 ZWJ 返回 -1，跟随前一个字符。
   */
  private static int fallbackKind(int codePoint) {
    if (codePoint == 0xFE0F || codePoint == 0xFE0E || codePoint == 0x200D
        || (codePoint >= 0xFE00 && codePoint <= 0xFE0F)) {
      return -1;
    }
    if (codePoint == '(' || codePoint == ')' || codePoint == '[' || codePoint == ']'
        || codePoint == '{' || codePoint == '}') {
      return 3;
    }
    if ((codePoint >= 0x1F000 && codePoint <= 0x1FAFF)
        || (codePoint >= 0x1F1E6 && codePoint <= 0x1F1FF)
        || (codePoint >= 0x2600 && codePoint <= 0x27BF)) {
      return 2;
    }
    if ((codePoint >= 0x2E80 && codePoint <= 0x9FFF)
        || (codePoint >= 0xF900 && codePoint <= 0xFAFF)
        || (codePoint >= 0xFE30 && codePoint <= 0xFE4F)
        || (codePoint >= 0xFF00 && codePoint <= 0xFFEF)
        || (codePoint >= 0x3000 && codePoint <= 0x303F)
        || (codePoint >= 0x3040 && codePoint <= 0x30FF)
        || (codePoint >= 0xAC00 && codePoint <= 0xD7AF)
        || (codePoint >= 0x20000 && codePoint <= 0x2FA1F)) {
      return 1;
    }
    return 0;
  }

  /**
   * 把一行按词法切成着色段；空行给一个空格，保证行高成立。
   *
   * <p>手写线性扫描而不是正则：Java 正则的 {@code (?:...)*} 对长引号串每字符递归一层，
   * 压缩 HTML 里三万多字符的行会直接 {@link StackOverflowError}，异常从布局阶段抛出后
   * 正在重建的行窗口只完成一半，滚动时就表现为行丢失 / 后面内容不再显示。手工扫描没有
   * 递归深度问题，也不会回溯。</p>
   */
  private static List<Token> tokenize(String line) {
    if (line.isEmpty()) {
      return List.of(new Token(" ", "fx-code-plain"));
    }
    if (line.length() > MAX_HIGHLIGHT_LINE) {
      return List.of(new Token(line, "fx-code-plain"));
    }
    List<Token> tokens = new ArrayList<>();
    int length = line.length();
    int plainStart = 0;
    int index = 0;
    while (index < length) {
      char ch = line.charAt(index);
      int end = -1;
      String style = null;
      if (ch == '/' && index + 1 < length && line.charAt(index + 1) == '/') {
        end = length;
        style = "fx-code-comment";
      } else if (ch == '"' || ch == '\'') {
        end = quotedEnd(line, index);
        if (end > index) {
          style = "fx-code-string";
        }
      } else if (isDigit(ch)) {
        int wordEnd = index + 1;
        while (wordEnd < length && isDigit(line.charAt(wordEnd))) {
          wordEnd++;
        }
        if (wordEnd + 1 < length && line.charAt(wordEnd) == '.'
            && isDigit(line.charAt(wordEnd + 1))) {
          wordEnd += 2;
          while (wordEnd < length && isDigit(line.charAt(wordEnd))) {
            wordEnd++;
          }
        }
        if (wordEnd < length && isWordPart(line.charAt(wordEnd))) {
          // 123abc 这类带后缀的不算数字，整段按普通文本跳过，避免从中间切出关键字。
          index = wordEnd;
          while (index < length && isWordPart(line.charAt(index))) {
            index++;
          }
          continue;
        }
        end = wordEnd;
        style = "fx-code-number";
      } else if (isWordStart(ch)) {
        int wordEnd = index + 1;
        while (wordEnd < length && isWordPart(line.charAt(wordEnd))) {
          wordEnd++;
        }
        if (KEYWORDS.contains(line.substring(index, wordEnd))) {
          end = wordEnd;
          style = "fx-code-keyword";
        } else {
          // 普通标识符保持在当前普通文本片段里，不单独切段。
          index = wordEnd;
          continue;
        }
      }
      if (style == null) {
        index++;
        continue;
      }
      if (index > plainStart) {
        tokens.add(new Token(line.substring(plainStart, index), "fx-code-plain"));
      }
      tokens.add(new Token(line.substring(index, end), style));
      index = end;
      plainStart = end;
      if ("fx-code-comment".equals(style)) {
        break;
      }
    }
    if (plainStart < length) {
      tokens.add(new Token(line.substring(plainStart), "fx-code-plain"));
    }
    return tokens;
  }

  /** 引号串的结束下标（含右引号）；没有闭合引号时返回 -1。 */
  private static int quotedEnd(String line, int quoteIndex) {
    char quote = line.charAt(quoteIndex);
    int length = line.length();
    for (int index = quoteIndex + 1; index < length; index++) {
      char ch = line.charAt(index);
      if (ch == '\\') {
        index++;
      } else if (ch == quote) {
        return index + 1;
      }
    }
    return -1;
  }

  private static boolean isDigit(char value) {
    return value >= '0' && value <= '9';
  }

  private static boolean isWordStart(char value) {
    return (value >= 'a' && value <= 'z') || (value >= 'A' && value <= 'Z') || value == '_';
  }

  private static boolean isWordPart(char value) {
    return isWordStart(value) || isDigit(value);
  }

  /**
   * 一行：行号列 + 着色文本流。
   *
   * <p>行节点会被复用，{@link #bind(int)} 只改文本与样式类，节点本身不重建：新进窗口的行
   * 在当帧渲染时就已经带着主题色和等宽字体，不会先按默认黑画一帧。</p>
   */
  private final class Row {

    /** 行盒：高度固定，宽度交给布局阶段。 */
    private final HBox box;

    /** 行号列：固定宽度的列 + 右对齐 Text，不依赖 Label 皮肤，同一列严格对齐。 */
    private final StackPane numberCell = new StackPane();

    private final Text number = new Text();

    private final TextFlow flow = new TextFlow();

    /** 已建好的着色文本节点；复用时不重建，只改文字与样式类。 */
    private final List<Text> tokens = new ArrayList<>();

    /** 这一帧有没有新建节点 / 换样式类：等行挂进场景后再补一次 CSS。 */
    private boolean cssPending;

    /** 已应用的流/行号垂直光学修正，避免每次布局重复写 translateY。 */
    private double appliedFlowShift;

    private double appliedNumberShift;

    /** 最近一次绑定的视觉行号，用于字体变化后重新绑定样式 / 修正。 */
    private int boundIndex = -1;

    Row() {
      number.getStyleClass().add("fx-code-line-number");
      numberCell.getChildren().add(number);
      numberCell.setAlignment(Pos.CENTER_RIGHT);
      numberCell.setPadding(new Insets(0, NUMBER_GAP_RIGHT, 0, NUMBER_GAP_LEFT));
      applyGutter();
      // 行号是界面装饰：不进选区、不参与复制，也不显示文本光标。
      numberCell.getStyleClass().add(FTextSelection.IGNORE_CLASS);
      numberCell.setCursor(Cursor.DEFAULT);

      flow.getStyleClass().add("fx-code-line-text");
      // 单行不换行：最小宽度取自身理想宽度，宽度不足时裁切而不是折行。
      flow.setMinWidth(Region.USE_PREF_SIZE);
      HBox.setHgrow(flow, Priority.ALWAYS);

      box = new HBox(numberCell, flow);
      box.getStyleClass().add("fx-code-line");
      // hover 背景铺满整行时，文字与行号都在行盒里垂直居中。TextFlow 是可拉伸的 Region，
      // 默认 fillHeight 会把它拉满行高、字形仍贴在顶部；关掉填充，让 alignment 真正生效。
      box.setFillHeight(false);
      box.setAlignment(Pos.CENTER_LEFT);
      applyRowHeight();
    }

    /** 让行盒高度跟随当前等宽字号（新建、复用或切换字号时调用）。 */
    private void applyRowHeight() {
      if (box.getMinHeight() == rowHeight && box.getPrefHeight() == rowHeight
          && box.getMaxHeight() == rowHeight) {
        return;
      }
      box.setMinHeight(rowHeight);
      box.setPrefHeight(rowHeight);
      box.setMaxHeight(rowHeight);
    }

    /** 按当前光学度量重新绑定本行（字体变化后调用）。 */
    private void rebind() {
      if (boundIndex >= 0 && boundIndex < rowCount()) {
        bind(boundIndex);
      }
    }

    /**
     * 按主字体光学中心重定位代码行与行号：居中视觉墨迹而不是只居中字体度量盒。
     *
     * <p>HBox 只负责把度量盒放进行高；这里再量一次实际基线位置，把文字流与行号分别
     * 平移到行高的视觉中心。CJK / emoji 回退字形的修正已在各 span 的 translateY 上。</p>
     */
    private void applyOpticalShift() {
      if (box.isNeedsLayout()) {
        box.layout();
      }
      double flowBaseline = flow.getLayoutY() + flow.getBaselineOffset();
      double flowShift = rowHeight / 2.0 - (flowBaseline + opticalCenter);
      if (Math.abs(flowShift - appliedFlowShift) > 0.001) {
        appliedFlowShift = flowShift;
        flow.setTranslateY(flowShift);
      }
      double numberTop = numberCell.getLayoutY() + number.getBoundsInParent().getMinY();
      double numberBaseline = numberTop + number.getBaselineOffset();
      double numberShift = rowHeight / 2.0 - (numberBaseline + digitOpticalCenter);
      if (Math.abs(numberShift - appliedNumberShift) > 0.001) {
        appliedNumberShift = numberShift;
        numberCell.setTranslateY(numberShift);
      }
    }

    /** 让本行显示第 {@code displayIndex} 条视觉行（0 起）的内容。 */
    private void bind(int displayIndex) {
      boundIndex = displayIndex;
      int lineIndex;
      String text;
      boolean continuation = false;
      Object lineGroup = null;
      if (segmentLine == null) {
        lineIndex = displayIndex;
        text = lines[lineIndex];
      } else {
        lineIndex = segmentLine[displayIndex];
        int from = segmentStart[displayIndex];
        int to = segmentEnd[displayIndex];
        text = lines[lineIndex].substring(from, to);
        continuation = from > 0;
        if (lines[lineIndex].length() > WRAP_THRESHOLD) {
          lineGroup = Integer.valueOf(lineIndex);
        }
      }
      number.setText(continuation ? "" : String.valueOf(lineIndex + 1));
      applyGutter();
      applyRowHeight();
      List<Token> raw = lines[lineIndex].length() > MAX_HIGHLIGHT_LINE
          ? List.of(new Token(text.isEmpty() ? " " : text, "fx-code-plain"))
          : tokenize(text);
      List<Span> target = withFallbackShifts(raw);
      boolean restyled = false;
      for (int i = 0; i < target.size(); i++) {
        Span token = target.get(i);
        Text node;
        if (i < tokens.size()) {
          node = tokens.get(i);
        } else {
          node = new Text();
          tokens.add(node);
          flow.getChildren().add(node);
          restyled = true;
        }
        if (!token.text().equals(node.getText())) {
          node.setText(token.text());
        }
        if (!node.getStyleClass().contains(token.style())) {
          node.getStyleClass().setAll(token.style());
          restyled = true;
        }
        node.setTranslateY(token.shift());
        FTextSelection.sameLineGroup(node, lineGroup);
        node.setVisible(true);
      }
      for (int i = target.size(); i < tokens.size(); i++) {
        Text node = tokens.get(i);
        node.setText("");
        node.setTranslateY(0);
        node.setVisible(false);
        FTextSelection.sameLineGroup(node, null);
      }
      cssPending = restyled;
    }

    /**
     * 行挂进场景图之后补一次 CSS。
     *
     * <p>必须在 {@code syncChildren()} 之后再调：{@code applyCss()} 只对已在 {@code Scene} 里的
     * 节点有效，对还没挂上去的行是空操作——那一帧就会按默认黑、默认字体画出去。</p>
     */
    private void applyPendingCss() {
      if (cssPending) {
        cssPending = false;
        box.applyCss();
      }
    }

    /** 行号列宽随位数变（换文件时），复用行要跟着改。 */
    private void applyGutter() {
      if (numberCell.getMinWidth() == gutter) {
        return;
      }
      numberCell.setMinWidth(gutter);
      numberCell.setPrefWidth(gutter);
      numberCell.setMaxWidth(gutter);
    }
  }
}
