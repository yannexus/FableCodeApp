package com.fableui.ui.components;

import com.fableui.ui.core.FxStrings;
import com.fableui.ui.theme.FxThemeColors;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.animation.AnimationTimer;
import javafx.collections.ListChangeListener;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Control;
import javafx.scene.control.IndexRange;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.HLineTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import javafx.scene.shape.QuadCurveTo;
import javafx.scene.shape.VLineTo;
import javafx.scene.text.Font;
import javafx.scene.text.HitInfo;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Window;

/**
 * 会话文本选区：在任意 {@link Pane} 子树里跨组件选择文字，并在文字下方画蓝色选区背景。
 *
 * <p>
 * 与 JavaFX {@code Text} 自带的选区不同，这里**不改文字本身的填充色**：每个可选文本的宿主
 * {@link Pane} 里插入一个不参与布局、不接收鼠标的 {@link Path}，把 {@link Text#rangeShape(int, int)}
 * 给出的逐行矩形画成半透明蓝色背景，文字、字重、字号与行高保持原样。
 * </p>
 *
 * <p>
 * 它可以一次选择整棵子树里的 {@link Text} 与 {@link Label} 文本（包括 {@link TextFlow} 内被拆成
 * 多个 {@code Text} 的段落、代码块、工具行、审批与提问块），复制时按视觉行拼接：同一正文段直接
 * 拼接、同一视觉行上的相邻控件补空格、换行到下一视觉行补换行。作者名 / 时间、按钮、代码块语言
 * 与复制按钮、徽标等界面文字只要挂上 {@link #IGNORE_CLASS} 就不会进入选区。
 * </p>
 *
 * <p>
 * 交互：按下不立即选择，拖动超过 3px 才进入选区，因此工具行展开、提问选项单击等原有行为仍可用；
 * 拖动结束后的那一次点击被抑制。默认 {@code Ctrl/Cmd+C} 复制、{@code Esc} 取消，键位可由应用层的
 * {@code key_set.json} 覆盖（框架只按动作 id 询问绑定）；右键点在选区内时弹出含「复制 / 添加到输入框」
 * 的 {@link FPopover}。
 * </p>
 *
 * <pre>{@code
 * FTextSelection selection = FTextSelection.install(thread);
 * selection.copyLabel("Copy")
 *     .addToChatLabel("Add to chat input")
 *     .onAddToChat(text -> input.appendText(text));
 * }</pre>
 */
public final class FTextSelection {

  /** 标记在节点上：该节点及其子树不参与选区与复制。 */
  public static final String IGNORE_CLASS = "f-selection-ignore";

  /** 取消选区动作 id（与 key_set.json 共用）。 */
  public static final String ACTION_CANCEL_SELECTION = "chat.cancel_selection";

  /** 复制选区动作 id（与 key_set.json 共用）。 */
  public static final String ACTION_COPY_SELECTION = "chat.copy_selection";

  /** 键位匹配回调：框架只按动作 id 询问，键码与修饰要求由应用层提供。 */
  @FunctionalInterface
  public interface KeyMatcher {
    boolean matches(String action, KeyCode code, boolean shift, boolean ctrl, boolean alt);
  }

  /** 拖动超过这个距离才进入选区，避免单击被当成拖选。 */
  private static final double DRAG_THRESHOLD = 3;

  /** 指针离开视口多少像素后达到自动滚动全速。 */
  private static final double AUTO_SCROLL_EDGE = 48;

  /** 自动滚动刚越界时的速度（px/s）。 */
  private static final double AUTO_SCROLL_MIN_SPEED = 180;

  /** 自动滚动全速（px/s）。 */
  private static final double AUTO_SCROLL_MAX_SPEED = 1200;

  /** 单帧最大时间步长，避免卡顿后一帧跳很远。 */
  private static final double AUTO_SCROLL_MAX_STEP = 0.05;

  /** 选区找不到主题 token 时的兜底颜色（与 tokens.css 的选区色一致）。 */
  private static final Color FALLBACK_SELECTION = Color.rgb(123, 127, 246, 0.32);
  /**
   * 选区带在字体行高之外额外保留的总高度（上下各 1px）。
   *
   * <p>高亮带高度统一取「主字体行高 + 2」，并在原行盒里垂直居中：行内代码把行盒撑高时，
   * 只把多出来的高度从上下两侧各分一半，不再从顶边单方向截平。顶边单方向内缩会让文字在
   * 蓝色背景里整体下沉，行内代码行因为基线被撑高，下沉得更明显。</p>
   */
  private static final double BAND_PAD = 2.0;

  /**
   * CJK / emoji 回退字形的上升比主字体高约 0.07em、下降也略高；带顶和带高各让出这一段，
   * 否则中文字符会贴住甚至穿出高亮带上沿（JavaFX 的字体度量只按主字体上报）。
   */
  private static final double FALLBACK_ASCENT_RATIO = 0.07;

  /** 回退字形在基线下多出的一小段下降；只补带高，保持上下余量相等。 */
  private static final double FALLBACK_HEIGHT_RATIO = 0.08;

  /** 选区高亮 token。 */
  private static final String SELECTION_TOKEN = "-fx-fableui-text-selection-background";

  /**
   * 每种字体单独排一行时的行高。
   *
   * <p>TextFlow 的行盒取这一行所有 span 的最大上升 + 最大下降：行内代码的等宽字体下降更深，
   * 会把整行撑高。高亮照抄这样的行盒，文字在蓝底里就会「上紧下松」。绘制时按正文主字体的
   * 行高取固定高度，并在原行盒里垂直居中，就能让文字重新落在蓝底中间。</p>
   */
  private static final Map<Font, Double> FONT_LINE_HEIGHTS =
      Collections.synchronizedMap(new java.util.WeakHashMap<>());

  /** 选区根节点（会话消息列）。 */
  private final Node root;

  /** 右键菜单。 */
  private final FPopover menu = new FPopover().group("f-text-selection");

  /** 每个宿主 Pane 里的高亮图层。 */
  private final Map<Pane, Path> layers = new IdentityHashMap<>();

  /** 当前可选文本 run（文档顺序）。 */
  private final List<Run> runs = new ArrayList<>();

  /** 复制菜单文案。 */
  private String copyLabel = FxStrings.get(FxStrings.Keys.COPY);

  /** 添加到输入框的菜单文案；null / 空表示不显示该项。 */
  private String addToChatLabel;

  /** 添加到输入框回调。 */
  private Consumer<String> onAddToChat = text -> {
  };

  /** 追加的自定义右键菜单项；非空时即使没有选区右键也会弹出菜单。 */
  private final List<MenuAction> menuActions = new ArrayList<>();

  /** 一个自定义右键菜单项。 */
  private record MenuAction(String label, Runnable action) {
  }

  /** 高亮带是否按字形墨迹居中；默认按行盒居中。 */
  private boolean inkAligned;

  /** 固定行高宿主的整行选区带高度；<= 0 表示沿用字体行高 + BAND_PAD。 */
  private double rowBandHeight;

  /** 固定行高宿主的首行顶部 Y（宿主局部坐标）。 */
  private double rowBandOrigin;

  /** 相邻选区带垂直间隙不超过该值时桥接填满（宿主局部像素）；<= 0 表示关闭。 */
  private double bridgeGapLimit;

  /** 桥接矩形与上下选区带的重叠量（宿主局部像素），避免半透明抗锯齿留下细缝。 */
  private static final double BRIDGE_OVERLAP = 1.0;

  /** 浮点容差。 */
  private static final double BRIDGE_EPS = 0.01;

  /** 复制回调；默认写系统剪贴板。 */
  private Consumer<String> onCopy = FTextSelection::copyToClipboard;

  /** 键位匹配；未注入时用与内置 key_set.json 一致的默认行为。 */
  private KeyMatcher keyMatcher = this::defaultKeyMatches;

  /** 选区起点（全局字符偏移）。 */
  private int anchor = -1;

  /** 选区终点（全局字符偏移）。 */
  private int focus = -1;

  /** 按下时命中的 run。 */
  private Run pressRun;

  /** 按下时的段内字符偏移。 */
  private int pressIndex;

  /** 按在可选文字上，等待拖动越过阈值。 */
  private boolean pressedOnText;

  /** 已经进入拖选。 */
  private boolean dragging;

  /** 拖选到视口外时自动滚动的兜底容器（会话消息列）；null 表示不启用。 */
  private ScrollPane autoScrollPane;

  /** 本次拖选涉及的滚动容器（内 → 外），兜底容器在末尾；空表示不滚动。 */
  private List<ScrollPane> scrollChain = List.of();

  /** 自动滚动是否在运行。 */
  private boolean autoScrollRunning;

  /** 上一帧的时间戳（纳秒）；0 表示下一帧重新取基准。 */
  private long autoScrollLastNanos;

  /** 自动滚动节拍；指针越过视口边缘时运行。 */
  private final AnimationTimer autoScrollTimer = new AnimationTimer() {
    @Override
    public void handle(long now) {
      if (autoScrollLastNanos == 0) {
        autoScrollLastNanos = now;
        return;
      }
      double seconds = Math.min(AUTO_SCROLL_MAX_STEP,
          (now - autoScrollLastNanos) / 1_000_000_000.0);
      autoScrollLastNanos = now;
      if (!tickAutoScroll(seconds)) {
        stopAutoScroll();
      }
    }
  };

  /** 最近一次指针场景坐标；拖动期间用于判断是否越界并计算选区终点。 */
  private double pointerSceneX;
  private double pointerSceneY;

  /** 拖选起点所在的文本节点与段内偏移：窗口增删行后按它重算全局偏移。 */
  private Text anchorText;
  private int anchorInText;

  /** 消息列子节点变化后需要重新收集 run（偏移与包围盒都可能变）。 */
  private boolean structureDirty;

  /** 布局变化后是否需要重画（避免每个脉冲都遍历整棵会话）。 */
  private boolean dirty;

  /** 上一帧实际画出的字符区间；同一位置连续拖动时直接复用，不反复重建 Path。 */
  private int drawnFrom = -1;
  private int drawnTo = -1;

  /** 宿主上是否已经装过布局监听（用节点属性做标记，避免重复累积）。 */
  private static final String HOST_LISTENER_MARK = "f-text-selection-host-listener";

  /** 同一逻辑行被拆成多个文本节点（超长行折行）时，复制不在这组节点之间插换行。 */
  private static final String SAME_LINE_GROUP_KEY = "f-text-selection-same-line-group";

  /** 下一次点击要吞掉（拖选结束后系统仍会补一个 MOUSE_CLICKED）。 */
  private boolean suppressClick;

  /** 按下时的场景坐标。 */
  private double pressX;

  /** 按下时的场景坐标。 */
  private double pressY;

  /** 当前绑定键盘 / 布局监听的场景。 */
  private Scene boundScene;

  /** 场景键盘过滤器：必须用字段，摘监听时才是同一个对象。 */
  private final EventHandler<KeyEvent> sceneKeyFilter = this::onKeyPressed;

  /** 场景布局脉冲：文本重排后重画高亮。 */
  private final Runnable pulseRedraw = this::redrawOnPulse;

  /**
   * 安装到一个子树上。
   *
   * @param root 选区根节点（通常是会话消息列）
   * @return 选区控制器
   */
  public static FTextSelection install(Node root) {
    return new FTextSelection(root);
  }

  /**
   * 构造。
   *
   * @param root 选区根节点
   */
  private FTextSelection(Node root) {
    if (root == null) {
      throw new IllegalArgumentException("root must not be null");
    }
    this.root = root;
    root.addEventFilter(MouseEvent.MOUSE_PRESSED, this::onMousePressed);
    root.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onMouseDragged);
    root.addEventFilter(MouseEvent.MOUSE_RELEASED, this::onMouseReleased);
    root.addEventFilter(MouseEvent.MOUSE_CLICKED, this::onMouseClicked);
    root.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, this::onContextMenu);
    root.sceneProperty().addListener((obs, oldScene, newScene) -> bindScene(newScene));
    if (root instanceof Pane pane) {
      // 会话历史 / 新消息是后来挂上来的；子节点一变就收集，光标不用等第一次点击。
      pane.getChildren().addListener((ListChangeListener<Node>) change -> {
        if (anchor < 0 && focus < 0) {
          collectRuns();
        } else {
          // 拖选期间窗口会增删行：偏移与包围盒都变了，下一次拖动 / 滚动帧前重新收集。
          structureDirty = true;
        }
      });
    }
    if (root.getScene() != null) {
      bindScene(root.getScene());
    }
  }

  /**
   * 设置复制菜单文案。
   *
   * @param text 文案（null / 空恢复框架默认）
   * @return this
   */
  public FTextSelection copyLabel(String text) {
    copyLabel = text == null || text.isBlank()
        ? FxStrings.get(FxStrings.Keys.COPY) : text;
    return this;
  }

  /**
   * 标记一组文本节点属于同一逻辑行：复制时组内直接拼接，不因节点分属不同视觉行而插换行。
   *
   * @param node  可选文本节点（TextFlow 里的子 {@link Text}）
   * @param group 同一逻辑行共用的组对象；null 表示清除标记
   */
  public static void sameLineGroup(Node node, Object group) {
    if (node == null) {
      return;
    }
    if (group == null) {
      node.getProperties().remove(SAME_LINE_GROUP_KEY);
    } else {
      node.getProperties().put(SAME_LINE_GROUP_KEY, group);
    }
  }

  /**
   * 设置「添加到输入框」菜单文案。
   *
   * @param text 文案（null / 空表示不显示该菜单项）
   * @return this
   */
  public FTextSelection addToChatLabel(String text) {
    addToChatLabel = text == null || text.isBlank() ? null : text;
    return this;
  }

  /**
   * 设置「添加到输入框」回调。
   *
   * @param callback 回调
   * @return this
   */
  public FTextSelection onAddToChat(Consumer<String> callback) {
    onAddToChat = callback == null ? text -> {
    } : callback;
    return this;
  }

  /**
   * 设置复制回调（默认写系统剪贴板）。
   *
   * @param callback 回调
   * @return this
   */
  public FTextSelection onCopy(Consumer<String> callback) {
    onCopy = callback == null ? FTextSelection::copyToClipboard : callback;
    return this;
  }

  /**
   * 追加一个右键菜单动作（如控制台的「Clear」）。有选区时排在「复制」之后；
   * 没有选区时只要存在自定义动作，右键也会弹出菜单只显示这些动作。
   *
   * @param label  菜单文案
   * @param action 点击回调
   * @return this
   */
  public FTextSelection addMenuAction(String label, Runnable action) {
    if (label != null && !label.isBlank() && action != null) {
      menuActions.add(new MenuAction(label, action));
    }
    return this;
  }

  /**
   * 设置键位匹配回调；为 null 时恢复框架默认行为。
   *
   * @param matcher 键位匹配回调
   * @return this
   */
  public FTextSelection keyMatcher(KeyMatcher matcher) {
    keyMatcher = matcher == null ? this::defaultKeyMatches : matcher;
    return this;
  }

  /**
   * 把高亮带从「行盒中心」上移到「字形墨迹中心」。
   *
   * <p>默认高亮带以 {@code TextFlow} 的行盒为中心。行盒高度等于字体上升 + 下降 + 行距，
   * 而字形的墨迹只占上升与下降的一部分：行距整段落在基线下方，深色高亮带因此会显得
   * 偏下，文字像贴在底色顶端（等宽代码字体的小字号最明显）。</p>
   *
   * <p>开启后每行再上移「行盒高度 − 字体自身行高」的一半，把行距的空白均分到上下；
   * 选区所在行含 CJK / emoji 时，回退字形的上升比主字体更高，带顶再让出约 0.07em、
   * 带高补 0.08em，中文才不会贴住上沿。只改变高亮带的绘制位置，不动文字位置、
   * 行高与复制内容。会话正文保持默认。</p>
   *
   * @return this
   */
  public FTextSelection bandInkAligned() {
    inkAligned = true;
    return this;
  }

  /**
   * 固定行高视图（代码行 / diff 行）使用整行选区带：按宿主里的行网格铺满每行高度，
   * 相邻选中行的色带首尾相接，不因字体行高小于行高而在行间露出横向断裂带。
   *
   * <p>只在宿主布局阶段传入当前行高与首行顶部；值未变化时直接返回，不触发重绘。</p>
   *
   * @param rowHeight 行高（像素）
   * @param originY   首行顶部在宿主坐标系里的 Y（含 padding-top）
   * @return this
   */
  public FTextSelection bandRows(double rowHeight, double originY) {
    if (!(rowHeight > 0) || !Double.isFinite(rowHeight) || !Double.isFinite(originY)) {
      return this;
    }
    if (Math.abs(rowBandHeight - rowHeight) < 0.01
        && Math.abs(rowBandOrigin - originY) < 0.01) {
      return this;
    }
    rowBandHeight = rowHeight;
    rowBandOrigin = originY;
    dirty = true;
    return this;
  }

  /**
   * 桥接同一宿主 Path 内相邻选区带之间的小间隙（例如会话正文的段落、列表项、标题间距）。
   *
   * <p>
   * 仅当上下两条选区带垂直间隙不超过 {@code maxGap} 且水平范围有交叠时，才在交叠区间内补一块
   * 桥接矩形；两个独立段落 / 消息间距过大或左右完全错开时保持断开。桥接上下边界吸附到设备像素，
   * 并与原选区带重叠 1px，避免半透明抗锯齿留下细缝。默认关闭，仅会话正文优先开启。
   * </p>
   *
   * @param maxGap 允许桥接的最大垂直间隙（像素）；<= 0 或非有限值表示关闭
   * @return this
   */
  public FTextSelection bridgeGaps(double maxGap) {
    double normalized = Double.isFinite(maxGap) && maxGap > 0 ? maxGap : 0;
    if (Math.abs(normalized - bridgeGapLimit) < BRIDGE_EPS) {
      return this;
    }
    bridgeGapLimit = normalized;
    dirty = true;
    return this;
  }

  /**
   * 是否已有选区。
   *
   * @return true 表示有选区
   */
  public boolean hasSelection() {
    return anchor >= 0 && focus >= 0 && anchor != focus;
  }

  /**
   * 启用拖选自动滚动：拖动时按指针所在的滚动容器逐层滚动（内层优先），
   * 每一层横向、纵向都按各自视口的越界距离推进；内层滚到头后接力外层。
   *
   * @param pane 兜底的滚动容器（会话消息列所在的 {@link ScrollPane}）
   * @return this
   */
  public FTextSelection autoScroll(ScrollPane pane) {
    autoScrollPane = pane;
    return this;
  }

  /**
   * 是否正在拖选（按下并越过了拖动阈值，尚未抬起）。
   *
   * @return true 表示拖动中
   */
  public boolean isDragging() {
    return dragging;
  }

  /**
   * 选区状态：只含偏移与计数，不含用户文本；用于测试失败信息。
   *
   * @return 单行状态
   */
  public String debugState() {
    return "runs=" + runs.size()
        + " anchor=" + anchor
        + " focus=" + focus
        + " layers=" + layers.size()
        + " drawn=" + drawnFrom + ".." + drawnTo
        + " pressed=" + pressedOnText
        + " dragging=" + dragging
        + " dirty=" + dirty;
  }

  /**
   * 当前选区文本（没有选区时为空串）。
   *
   * @return 纯文本
   */
  public String selectedText() {
    if (!hasSelection()) {
      return "";
    }
    String stream = stream();
    int rawFrom = Math.min(anchor, focus);
    int rawTo = Math.max(anchor, focus);
    int from = Math.max(0, Math.min(rawFrom, stream.length()));
    int to = Math.max(from, Math.min(rawTo, stream.length()));
    return stream.substring(from, to);
  }

  /**
   * 清除选区与全部高亮。
   */
  public void clear() {
    anchor = -1;
    focus = -1;
    pressedOnText = false;
    pressRun = null;
    dragging = false;
    suppressClick = false;
    anchorText = null;
    anchorInText = 0;
    structureDirty = false;
    stopAutoScroll();
    runs.clear();
    if (boundScene != null) {
      boundScene.removePostLayoutPulseListener(pulseRedraw);
    }
    dirty = false;
    drawnFrom = -1;
    drawnTo = -1;
    clearLayers();
  }

  /**
   * 文本变化 / 重新布局后重算选区。
   *
   * <p>没有选区时直接返回；有选区时只刷新高亮，不清选区、不动焦点。</p>
   *
   * @return this
   */
  public FTextSelection refresh() {
    if (anchor < 0 || focus < 0) {
      // 无选区不扫描文本树：流式每来一片就全树 collectRuns() 会白算包围盒。
      // TEXT 光标由文本节点创建时设置（FMessageBody / FMessageTable 等），
      // 结构变化由构造器里的子节点监听补收；按下 / 拖选时 hit() 会按需收集。
      return this;
    }
    collectRuns();
    structureDirty = false;
    if (dragging) {
      remapAnchor();
    }
    if (anchor < 0 || focus < 0) {
      return this;
    }
    if (!runs.isEmpty()) {
      // 内容被替换成更短的块时，旧偏移可能越界：收进新文本长度再画。
      int length = runs.getLast().start + runs.getLast().text().length();
      anchor = Math.min(anchor, length);
      focus = Math.min(focus, length);
    }
    dirty = false;
    drawnFrom = -1;
    drawnTo = -1;
    drawSelection();
    return this;
  }

  /**
   * 右键菜单（测试 / 高级样式用）。
   *
   * @return 浮层
   */
  public FPopover menu() {
    return menu;
  }

  // ------------------------------------------------------------------
  // 事件
  // ------------------------------------------------------------------

  /** 场景切换：键盘过滤器与布局脉冲跟着换。 */
  private void bindScene(Scene scene) {
    if (boundScene != null) {
      boundScene.removeEventFilter(KeyEvent.KEY_PRESSED, sceneKeyFilter);
      boundScene.removeEventFilter(MouseEvent.MOUSE_RELEASED, sceneReleaseFilter);
      boundScene.removePostLayoutPulseListener(pulseRedraw);
    }
    boundScene = scene;
    if (scene != null) {
      scene.addEventFilter(KeyEvent.KEY_PRESSED, sceneKeyFilter);
      // 松开鼠标可能落在消息列之外（窗口重建把按下节点回收时尤其如此）；
      // 只在 root 上监听会漏掉它，拖选状态和自动滚动会一直卡住。
      scene.addEventFilter(MouseEvent.MOUSE_RELEASED, sceneReleaseFilter);
      // 新树挂上场景时先收集一次：可选文字立刻拿到 TEXT 光标，不用等第一次点击。
      collectRuns();
    }
  }

  /** 按下：只记录候选，不立即进入选区，保证单击行为（工具行展开等）不被破坏。 */
  private void onMousePressed(MouseEvent event) {
    if (event.getButton() != MouseButton.PRIMARY) {
      // 右键不清选区：随后可能要在选区上弹菜单。
      return;
    }
    pointerSceneX = event.getSceneX();
    pointerSceneY = event.getSceneY();
    stopAutoScroll();
    if (insideInteractiveControl(event.getTarget())) {
      // 按钮 / 输入框 / 滚动条：保留现有选区（文档要求这些点击不清除选区）。
      return;
    }
    collectRuns();
    structureDirty = false;
    Hit hit = hit(event.getSceneX(), event.getSceneY());
    if (hit == null) {
      // 点在正文空白处：按浏览器习惯清除旧选区，但不进入选择。
      clear();
      return;
    }
    anchor = -1;
    focus = -1;
    anchorText = null;
    anchorInText = 0;
    clearLayers();
    drawnFrom = -1;
    drawnTo = -1;
    pressRun = hit.run();
    pressIndex = hit.run().anchorIndex(hit.index(), event.getSceneX(), event.getSceneY());
    pressX = event.getSceneX();
    pressY = event.getSceneY();
    pressedOnText = true;
    dragging = false;
    suppressClick = false;
  }

  /** 拖动：越过阈值后更新终点并消费事件，避免工具行被拖动误触。 */
  private void onMouseDragged(MouseEvent event) {
    pointerSceneX = event.getSceneX();
    pointerSceneY = event.getSceneY();
    if (!pressedOnText) {
      return;
    }
    if (!dragging) {
      double dx = event.getSceneX() - pressX;
      double dy = event.getSceneY() - pressY;
      if (dx * dx + dy * dy < DRAG_THRESHOLD * DRAG_THRESHOLD) {
        return;
      }
      dragging = true;
      anchor = pressRun.start + pressIndex;
      focus = anchor;
      anchorText = pressRun.textNode;
      anchorInText = pressIndex;
      installPulse();
      // 真正进入拖选才拿走焦点：单击正文不打断输入框里的编辑。
      root.requestFocus();
    }
    syncRunsIfStructureChanged();
    Hit hit = hit(pointerSceneX, pointerSceneY);
    if (hit != null) {
      focus = hit.run().start + hit.index();
      // 指针所在的滚动容器可能变（拖进代码块 / 工具详情再拖出来），每帧按命中位置重收一次。
      scrollChain = scrollChainFor(hit.run());
    } else if (scrollChain.isEmpty() && pressRun != null) {
      // 指针暂时落到所有文字之外：沿用按下时命中的容器，别让自动滚动中途停掉。
      scrollChain = scrollChainFor(pressRun);
    }
    drawSelection();
    updateAutoScroll();
    event.consume();
  }

  /** 抬起：结束本次拖动，并抑制随后补发的点击。 */
  private void onMouseReleased(MouseEvent event) {
    stopAutoScroll();
    if (dragging) {
      suppressClick = true;
      dragging = false;
    }
    pressedOnText = false;
    pressRun = null;
    if (anchor >= 0 && anchor == focus) {
      // 只拖了一点点又回到原处：没有实际选区，收干净。
      clear();
    }
  }

  /** 点击：拖选结束后吞掉一次，避免工具行展开 / 选项切换。 */
  private void onMouseClicked(MouseEvent event) {
    if (suppressClick) {
      suppressClick = false;
      event.consume();
    }
  }

  /** 鼠标抬起（场景级）：拖动中即使消息列节点被窗口回收、事件没落到 root，也要结束拖选。 */
  private final EventHandler<MouseEvent> sceneReleaseFilter = event -> {
    if (event.getButton() == MouseButton.PRIMARY) {
      onMouseReleased(event);
    }
  };

  /** 键盘：按动作绑定复制 / 取消选区（默认 Ctrl/Cmd+C 复制、Esc 取消）。 */
  private void onKeyPressed(KeyEvent event) {
    KeyCode code = event.getCode();
    boolean ctrl = event.isControlDown() || event.isMetaDown();
    boolean shift = event.isShiftDown();
    boolean alt = event.isAltDown();
    if (keyMatcher.matches(ACTION_CANCEL_SELECTION, code, shift, ctrl, alt)) {
      // 菜单打开时取消键先收菜单，再按一次才取消选区。
      if (menu.isShowing()) {
        menu.hide();
        event.consume();
        return;
      }
      if (hasSelection()) {
        clear();
        event.consume();
      }
      return;
    }
    if (keyMatcher.matches(ACTION_COPY_SELECTION, code, shift, ctrl, alt)) {
      if (!hasSelection() || textInputHasOwnSelection()) {
        return;
      }
      copySelection();
      event.consume();
    }
  }

  /** 未注入配置时的默认键位：与内置 key_set.json 一致。 */
  private boolean defaultKeyMatches(String action, KeyCode code, boolean shift, boolean ctrl, boolean alt) {
    if (ACTION_CANCEL_SELECTION.equals(action)) {
      return code == KeyCode.ESCAPE && !shift && !ctrl && !alt;
    }
    if (ACTION_COPY_SELECTION.equals(action)) {
      return code == KeyCode.C && !shift && ctrl && !alt;
    }
    return false;
  }

  /** 右键：有选区时弹出「复制 / 添加到输入框」；配置了自定义动作时无选区也可右键弹出。 */
  private void onContextMenu(ContextMenuEvent event) {
    if (insideInteractiveControl(event.getTarget())) {
      return;
    }
    boolean hasActions = !menuActions.isEmpty();
    if (!hasSelection() && !hasActions) {
      return;
    }
    Hit hit = hit(event.getSceneX(), event.getSceneY());
    if (hasSelection()) {
      boolean inside = false;
      if (hit != null) {
        int offset = hit.run().start + hit.index();
        int from = Math.min(anchor, focus);
        int to = Math.max(anchor, focus);
        inside = offset >= from && offset <= to;
      }
      if (!inside && !hasActions) {
        return;
      }
    } else if (hit == null && !hasActions) {
      return;
    }
    buildMenu();
    menu.showAt(root, event.getScreenX(), event.getScreenY());
    event.consume();
  }

  /** 重建菜单内容。 */
  private void buildMenu() {
    menu.clear();
    if (hasSelection()) {
      menu.addItem(copyLabel, null, this::copySelection);
      if (addToChatLabel != null) {
        menu.addItem(addToChatLabel, null, this::addSelectionToChat);
      }
    }
    for (MenuAction action : menuActions) {
      menu.addItem(action.label(), null, action.action());
    }
  }

  // ------------------------------------------------------------------
  // 复制
  // ------------------------------------------------------------------

  /** 复制选区。 */
  private void copySelection() {
    String text = selectedText();
    if (text.isEmpty()) {
      return;
    }
    onCopy.accept(text);
  }

  /** 把选区追加到输入框。 */
  private void addSelectionToChat() {
    String text = selectedText();
    if (text.isEmpty()) {
      return;
    }
    onAddToChat.accept(text);
  }

  /** 写系统剪贴板。 */
  private static void copyToClipboard(String text) {
    ClipboardContent content = new ClipboardContent();
    content.putString(text);
    Clipboard.getSystemClipboard().setContent(content);
  }

  /** 文本输入控件自己有一段选区：Ctrl+C 归它，不抢会话选区。 */
  private boolean textInputHasOwnSelection() {
    Scene scene = root.getScene();
    if (scene == null) {
      return false;
    }
    if (scene.getFocusOwner() instanceof TextInputControl input) {
      IndexRange range = input.getSelection();
      return range != null && range.getLength() > 0;
    }
    return false;
  }

  // ------------------------------------------------------------------
  // 文本收集
  // ------------------------------------------------------------------

  /** 按场景图顺序收集当前可见、已布局的文本 run。 */
  private void collectRuns() {
    runs.clear();
    collect(root, runs);
    int offset = 0;
    Run previous = null;
    for (Run run : runs) {
      String text = run.text();
      if (text == null || text.isEmpty()) {
        run.active = false;
        continue;
      }
      Bounds bounds = textBoundsInRoot(run);
      if (bounds == null || bounds.getWidth() <= 0 || bounds.getHeight() <= 0) {
        run.active = false;
        continue;
      }
      run.bounds = bounds;
      String separator = previous == null ? "" : separator(previous, run);
      offset += separator.length();
      run.start = offset;
      run.separator = separator;
      offset += text.length();
      run.active = true;
      previous = run;
    }
    // 末尾清掉未激活的 run，避免命中测试访问没有 start 的节点。
    runs.removeIf(run -> !run.active);
    // 收集为空可能只是消息正在重建：不要顺手 clear 掉用户选区，
    // 否则流式 / 重排的一瞬间背景会整个消失；等下一个刷新再重画。
  }

  /** 递归收集；忽略标记子树、其它控件与未显示的节点。 */
  private void collect(Node node, List<Run> out) {
    if (node == null || !isTreeVisible(node)) {
      return;
    }
    if (node.getStyleClass().contains(IGNORE_CLASS)) {
      return;
    }
    if (node instanceof Label label) {
      label.setCursor(Cursor.TEXT);
      Run run = labelRun(label);
      if (run != null) {
        out.add(run);
      }
      return;
    }
    if (node instanceof TextFlow flow) {
      flow.setCursor(Cursor.TEXT);
      collectFlow(flow, out);
      return;
    }
    if (node instanceof Text text) {
      text.setCursor(Cursor.TEXT);
      out.add(new Run(text, text, null, 0, text, bandHeight(text.getFont())));
      return;
    }
    if (node instanceof ScrollPane scroll) {
      // 代码块 / 工具详情的正文在滚动内容里：只进入 content，不让滚动条参与选区。
      collect(scroll.getContent(), out);
      return;
    }
    if (node instanceof Control) {
      // 按钮、输入框等控件自带交互，不把内部文字并进会话选区。
      return;
    }
    if (node instanceof Parent parent) {
      for (Node child : parent.getChildrenUnmodifiable()) {
        collect(child, out);
      }
    }
  }

  /**
   * 收集一个正文段里的 {@link Text}。
   *
   * <p>TextFlow 内部由它自己的 {@code TextLayout} 统一排版，子 {@link Text} 只是 span：
   * 子节点上的 {@code rangeShape} 会把段内偏移当成整段的偏移，跨行时返回错位或缺失的矩形。
   * 所以这里记下每个 span 在整段文本里的起始偏移，画高亮时改问
   * {@link TextFlow#getRangeShape(int, int, boolean)}。</p>
   *
   * @param flow 正文段
   * @param out  收集结果
   */
  private void collectFlow(TextFlow flow, List<Run> out) {
    // 行盒被行内代码撑高时，按主字体行高取一条统一高度的蓝底，并在原行盒里居中。
    // 不能单方向截平：行内代码的上升比正文高，基线被推低，top-anchored 的蓝底会让文字下沉。
    double bandHeight = bandHeight(bandFont(flow));
    int offset = 0;
    for (Node child : flow.getChildrenUnmodifiable()) {
      if (child instanceof Text text) {
          text.setCursor(Cursor.TEXT);
        out.add(new Run(text, text, flow, offset, flow, bandHeight));
        offset += text.getText() == null ? 0 : text.getText().length();
        continue;
      }
      // 嵌入节点在 TextFlow 的排版文本里占一个替换字符（U+FFFC）。
      if (child instanceof Label label) {
        Run run = labelRun(label);
        if (run != null) {
          out.add(run);
        }
      } else if (isTreeVisible(child)
          && !child.getStyleClass().contains(IGNORE_CLASS)) {
        collect(child, out);
      }
      offset += 1;
    }
  }

  /** 一段正文里字号最大的字体：通常是正文字体，行内代码比它小。 */
  private static Font bandFont(TextFlow flow) {
    Font largest = null;
    for (Node child : flow.getChildrenUnmodifiable()) {
      if (child instanceof Text text) {
        Font font = text.getFont();
        if (font != null && (largest == null || font.getSize() > largest.getSize())) {
          largest = font;
        }
      }
    }
    return largest;
  }

  /** 单个字体独占一行时的行高；用它把被行内代码撑高的行盒截回正文高度。 */
  private static double fontLineHeight(Font font) {
    if (font == null) {
      return 0;
    }
    Double cached = FONT_LINE_HEIGHTS.get(font);
    if (cached != null) {
      return cached;
    }
    Text probe = new Text("Xg");
    probe.setFont(font);
    double height = probe.getLayoutBounds().getHeight();
    FONT_LINE_HEIGHTS.put(font, height);
    return height;
  }

  /** 统一蓝底高度：该字体独占一行的行高再加 {@link #BAND_PAD}。 */
  private static double bandHeight(Font font) {
    double lineHeight = fontLineHeight(font);
    return lineHeight <= 0 ? 0 : lineHeight + BAND_PAD;
  }

  /** 把 Label 内部的 {@code LabeledText} 当作可选文本；皮肤还没建好时返回 null。 */
  private static Run labelRun(Label label) {
    if (label.getText() == null || label.getText().isEmpty()) {
      return null;
    }
    Node textNode = label.lookup(".text");
    if (textNode instanceof Text text && text.getText() != null && !text.getText().isEmpty()) {
      text.setCursor(Cursor.TEXT);
      // Label 的 LabeledText 只承载一种字体，行盒已包含 Label 自己的行距；
      // 再按字体行高截短会削掉行盒上下留白（代码块尤其明显），保留完整行盒。
      return new Run(label, text, null, 0, text, 0);
    }
    return null;
  }

  /** 节点及其祖先都可见且有实际不透明度。 */
  private static boolean isTreeVisible(Node node) {
    Node cursor = node;
    while (cursor != null) {
      if (!cursor.isVisible() || cursor.getOpacity() < 0.01) {
        return false;
      }
      cursor = cursor.getParent();
    }
    return node.getScene() != null;
  }

  /** 两个 run 之间的分隔符：同一正文段直接拼接，同一视觉行补空格，否则换行。 */
  private String separator(Run previous, Run current) {
    if (previous.flowKey == current.flowKey) {
      return "";
    }
    // 超长行折行后同一逻辑行被拆到多行，复制时仍应拼回一行，不能凭空插入换行。
    Object previousGroup = previous.node.getProperties().get(SAME_LINE_GROUP_KEY);
    if (previousGroup != null && previousGroup.equals(
        current.node.getProperties().get(SAME_LINE_GROUP_KEY))) {
      return "";
    }
    Bounds a = previous.bounds;
    Bounds b = current.bounds;
    double overlap = Math.min(a.getMaxY(), b.getMaxY()) - Math.max(a.getMinY(), b.getMinY());
    double smaller = Math.min(a.getHeight(), b.getHeight());
    return smaller > 0 && overlap >= smaller * 0.5 ? " " : "\n";
  }

  /** 选区文本流：各 run 的显示文本按分隔符拼接。 */
  private String stream() {
    StringBuilder out = new StringBuilder();
    for (Run run : runs) {
      out.append(run.separator);
      out.append(run.text());
    }
    return out.toString();
  }

  // ------------------------------------------------------------------
  // 命中
  // ------------------------------------------------------------------

  /**
   * 把场景坐标映射到最近的文本位置。
   *
   * @param sceneX 场景 x
   * @param sceneY 场景 y
   * @return 命中；没有可选文本时 null
   */
  private Hit hit(double sceneX, double sceneY) {
    if (runs.isEmpty()) {
      collectRuns();
    }
    if (runs.isEmpty()) {
      return null;
    }
    Point2D point = root.sceneToLocal(sceneX, sceneY);

    // 被滚动容器裁掉的文字（表格横向滚动、代码块纵向滚动）仍然保留完整布局盒。
    // 如果让它们参与命中，鼠标明明落在下方正文上，焦点却会跳到看不见的上一行，
    // 表现就是拖选时蓝色背景时有时无。只保留当前点没有被祖先 clip 裁掉的 run。
    List<Run> ordered = new ArrayList<>();
    for (Run run : runs) {
      if (!clippedAt(run)) {
        ordered.add(run);
      }
    }
    if (ordered.isEmpty()) {
      return null;
    }
    // 先按纵向距离排序：同一行或同一段落内文字优先，行尾右侧留白不能跳到上方的表格。
    ordered.sort((a, b) -> {
      int vertical = Double.compare(verticalDistance(a, point), verticalDistance(b, point));
      return vertical != 0 ? vertical : Double.compare(
          horizontalDistance(a, point), horizontalDistance(b, point));
    });
    // 先找真正盖住鼠标的那个 run：同一段落里跨行文本的包围盒会互相重叠，
    // 只按包围盒取最近会把落点算到别的 span 上。
    for (Run run : ordered) {
      if (contains(run, sceneX, sceneY)) {
        int index = insertionIndex(run, sceneX, sceneY);
        return new Hit(run, index);
      }
    }
    Run nearest = ordered.isEmpty() ? null : ordered.getFirst();
    return nearest == null ? null
        : new Hit(nearest, insertionIndex(nearest, sceneX, sceneY));
  }

  /** run 的文字行盒是否整段落在某个祖先节点的 clip 之外。 */
  private boolean clippedAt(Run run) {
    Bounds runScene = run.bounds == null
        ? run.textNode.localToScene(run.textNode.getLayoutBounds())
        : root.localToScene(run.bounds);
    // Label 的皮肤会给自己加一个裁剪框，但 LabeledText 的行盒本来就在框内；
    // 代码块 / 工具行靠 Label 自身裁切，不能把它的 clip 当成滚动裁剪处理。
    Node cursor = run.textNode.getParent();
    while (cursor != null) {
      Node clip = cursor.getClip();
      if (clip != null && !(cursor instanceof Label)
          && (insideScrollPane(cursor)
              || cursor.getStyleClass().contains("f-message-table"))) {
        // clip 节点不在场景图里，clip.localToScene 不会带上被裁节点的位移；
        // 必须用被裁节点自己的坐标系数场景点。
        Bounds runLocal = sceneBoundsInLocal(cursor, runScene);
        Bounds clipBounds = clip.getBoundsInLocal();
        double overlapX = Math.min(runLocal.getMaxX(), clipBounds.getMaxX())
            - Math.max(runLocal.getMinX(), clipBounds.getMinX());
        double overlapY = Math.min(runLocal.getMaxY(), clipBounds.getMaxY())
            - Math.max(runLocal.getMinY(), clipBounds.getMinY());
        // 整行被滚出视口：布局盒还留着，但屏幕上一点都看不到，不能参与命中。
        // 多行 Label 只要还有一行在视口里就保留，否则详情展开动画期间会选不中。
        if (overlapX < 1 || overlapY < 1) {
          return true;
        }
      }
      cursor = cursor.getParent();
    }
    return false;
  }

  /** 场景点是否在 run 的滚动裁剪区里（多行文字只算当前点这一行）。 */
  private boolean visibleAt(Run run, double sceneX, double sceneY) {
    Node cursor = run.textNode.getParent();
    while (cursor != null) {
      Node clip = cursor.getClip();
      if (clip != null && !(cursor instanceof Label)
          && (insideScrollPane(cursor)
              || cursor.getStyleClass().contains("f-message-table"))) {
        Point2D local = cursor.sceneToLocal(sceneX, sceneY);
        Bounds bounds = clip.getBoundsInLocal();

        if (local.getX() < bounds.getMinX() - 1 || local.getX() > bounds.getMaxX() + 1
            || local.getY() < bounds.getMinY() - 1 || local.getY() > bounds.getMaxY() + 1) {
          return false;
        }
      }
      cursor = cursor.getParent();
    }
    return true;
  }

  /** 把场景坐标里的包围盒换算到指定节点的局部坐标。 */
  private static Bounds sceneBoundsInLocal(Node node, Bounds sceneBounds) {
    Point2D min = node.sceneToLocal(sceneBounds.getMinX(), sceneBounds.getMinY());
    Point2D max = node.sceneToLocal(sceneBounds.getMaxX(), sceneBounds.getMaxY());
    return new BoundingBox(min.getX(), min.getY(), max.getX() - min.getX(),
        max.getY() - min.getY());
  }
  /** 该节点是否在滚动容器内（滚动视口会裁剪内容，但内容布局盒仍然保留）。 */
  private static boolean insideScrollPane(Node node) {
    Node cursor = node;
    while (cursor != null) {
      if (cursor instanceof ScrollPane) {
        return true;
      }
      cursor = cursor.getParent();
    }
    return false;
  }

  /** 场景坐标是否落在 run 的某个可见文字行盒里。 */
  private boolean contains(Run run, double sceneX, double sceneY) {
    String text = run.text();
    if (text.isEmpty() || !visibleAt(run, sceneX, sceneY)) {
      return false;
    }
    for (Bounds box : pathBoxes(run.shapeElements(0, text.length()))) {
      Point2D topLeft = run.shapeNode.localToScene(box.getMinX(), box.getMinY());
      Point2D bottomRight = run.shapeNode.localToScene(box.getMaxX(), box.getMaxY());
      if (sceneX >= topLeft.getX() && sceneX <= bottomRight.getX()
          && sceneY >= topLeft.getY() && sceneY <= bottomRight.getY()) {
        return true;
      }
    }
    return false;
  }

  /**
   * 把场景坐标映射成 run 的段内插入索引。
   *
   * <p>TextFlow 里的子 Text 是“span”：{@code Text.hitTest} 会把点再换算到父节点坐标，
   * 但 TextFlow 的文字排版坐标并不包含它自己的内边距，子 Text 的 layoutX / layoutY 却包含。
   * 表格单元格有 6px 上下、10px 左右内边距，直接传子 Text 的局部点会让命中整体右移，
   * 看上去就是“鼠标要提前很多才能选中第一个字”。这里先减掉 TextFlow 的 insets 再命中。</p>
   */
  private static int insertionIndex(Run run, double sceneX, double sceneY) {
    Point2D local = run.textNode.sceneToLocal(sceneX, sceneY);
    if (run.flow != null) {
      Insets insets = run.flow.getInsets();
      local = local.subtract(insets.getLeft(), insets.getTop());
    }
    HitInfo info = run.textNode.hitTest(local);
    int index = info == null ? 0 : info.getInsertionIndex();
    return Math.max(0, Math.min(run.text().length(), index));
  }

  /** 点到 run 的纵向距离；同一行文字优先于其它块。 */
  private static double verticalDistance(Run run, Point2D point) {
    Bounds bounds = run.bounds;
    return axisDistance(point.getY(), bounds.getMinY(), bounds.getMaxY());
  }

  /** 点到 run 的横向距离。 */
  private static double horizontalDistance(Run run, Point2D point) {
    Bounds bounds = run.bounds;
    return axisDistance(point.getX(), bounds.getMinX(), bounds.getMaxX());
  }

  /** 点到区间的距离（在区间内为 0）。 */
  private static double axisDistance(double value, double min, double max) {
    if (value < min) {
      return min - value;
    }
    if (value > max) {
      return value - max;
    }
    return 0;
  }

  // ------------------------------------------------------------------
  // 高亮
  // ------------------------------------------------------------------

  /** 按当前 anchor / focus 重画高亮。 */
  private void drawSelection() {
    if (anchor < 0 || focus < 0) {
      return;
    }
    int from = Math.min(anchor, focus);
    int to = Math.max(anchor, focus);
    if (from == drawnFrom && to == drawnTo && !layers.isEmpty()) {
      return;
    }
    if (from == to) {
      clearLayers();
      drawnFrom = from;
      drawnTo = to;
      return;
    }
    // 先在每个宿主自己的缓冲里拼好整帧，再一次性换进 Path：拖动时不会出现“已清空、
    // 还没画完”的中间帧，也不会因为同一位置连续拖动而反复闪。
    Map<Pane, List<PathElement>> next = new IdentityHashMap<>();
    for (Run run : runs) {
      String text = run.text();
      int runStart = run.start;
      int runEnd = runStart + text.length();
      int start = Math.max(from, runStart) - runStart;
      int end = Math.min(to, runEnd) - runStart;
      if (end <= start) {
        continue;
      }
      Pane host = hostOf(run);
      if (host == null) {
        continue;
      }
      List<PathElement> elements = next.computeIfAbsent(host, key -> new ArrayList<>());
      appendRange(elements, host, run, start, end);
    }
    next.values().removeIf(List::isEmpty);
    if (bridgeGapLimit > 0) {
      for (Map.Entry<Pane, List<PathElement>> entry : next.entrySet()) {
        bridgeGapsInHost(entry.getKey(), entry.getValue());
      }
    }

    if (next.isEmpty()) {
      // 流式重建的瞬间可能暂时收集不到 run：保留上一帧，等下个刷新再换，
      // 不能在这里把背景清掉，否则拖动 / 流式时会闪一下甚至一直空。
      if (!runs.isEmpty()) {
        clearLayers();
        drawnFrom = -1;
        drawnTo = -1;
      } else {
      }
      return;
    }
    Color fill = selectionColor();
    for (Map.Entry<Pane, List<PathElement>> entry : next.entrySet()) {
      Path layer = layers.computeIfAbsent(entry.getKey(), this::createLayer);
      layer.setFill(fill);
      layer.getElements().setAll(entry.getValue());
    }
    // 不再参与选区的宿主：整帧换完后再摘走，旧高亮不会残留。
    layers.entrySet().removeIf(entry -> {
      if (next.containsKey(entry.getKey())) {
        return false;
      }
      Path layer = entry.getValue();
      layer.getElements().clear();
      if (layer.getParent() instanceof Pane parent) {
        parent.getChildren().remove(layer);
      }
      return true;
    });
    drawnFrom = from;
    drawnTo = to;
    int count = next.values().stream().mapToInt(List::size).sum();
  }

  /** 插入宿主的一张贴底高亮图层。 */
  private Path createLayer(Pane host) {
    Path layer = new Path();
    layer.setManaged(false);
    layer.setMouseTransparent(true);
    layer.setPickOnBounds(false);
    layer.setStroke(null);
    layer.setFill(selectionColor());
    layer.getStyleClass().add("f-text-selection-layer");
    host.getChildren().add(0, layer);
    if (host.getProperties().put(HOST_LISTENER_MARK, Boolean.TRUE) == null) {
      // 换行 / 缩放后宿主尺寸变化：标脏，由布局脉冲统一重算，避免拖动结束后高亮错位。
      host.layoutBoundsProperty().addListener((obs, oldBounds, newBounds) -> dirty = true);
    }
    return layer;
  }

  /**
   * 把一段文字的选区形状换算到宿主坐标，追加到整帧缓冲区。
   *
   * <p>{@link javafx.scene.text.Text#rangeShape(int, int)} 与 {@link TextFlow#getRangeShape}
   * 返回的是各自坐标系里的逐行矩形；这里先把每行换成固定高度、在原行盒里垂直居中的
   * 高亮带，最后逐个点换算到宿主局部坐标。同一行里的多个 run 使用同一顶边，仍然
   * 严丝合缝地拼在一起。</p>
   *
   * @param out   整帧路径缓冲区
   * @param host  宿主
   * @param run   文本 run
   * @param start 段内起始偏移（含）
   * @param end   段内结束偏移（不含）
   */
  private void appendRange(List<PathElement> out, Pane host, Run run, int start, int end) {
    PathElement[] elements = run.shapeElements(start, end);
    if (elements == null || elements.length == 0) {
      return;
    }
    if (rowBandHeight > 0) {
      appendRowBands(out, host, run, elements);
      return;
    }
    // 同一行里的多个 span 必须共用同一条带子：按整段文字判断是否有回退字形，而不是只看当前 run。
    double extraTop = 0;
    double extraHeight = 0;
    if (inkAligned && isTightLineBox(run) && hasFallbackGlyphs(run.lineText())) {
      double fontHeight = Math.max(0, run.bandHeight - BAND_PAD);
      extraTop = fontHeight * FALLBACK_ASCENT_RATIO;
      extraHeight = fontHeight * FALLBACK_HEIGHT_RATIO;
    }
    for (PathElement element : clampBand(elements, run.bandHeight + extraHeight,
        Math.max(0, run.bandHeight - BAND_PAD), inkAligned, extraTop)) {
      PathElement mapped = map(element, run.shapeNode, host);
      if (mapped != null) {
        out.add(mapped);
      }
    }
  }

  /**
   * 固定行高视图：把一行矩形按宿主行网格铺满整行高度。
   *
   * @param out      整帧路径缓冲区
   * @param host     宿主
   * @param run      文本 run
   * @param elements rangeShape 返回的逐行矩形路径
   */
  private void appendRowBands(List<PathElement> out, Pane host, Run run,
      PathElement[] elements) {
    List<PathElement> subpath = new ArrayList<>();
    for (PathElement element : elements) {
      if (element instanceof MoveTo && !subpath.isEmpty()) {
        appendRowBand(out, host, run, subpath);
        subpath.clear();
      }
      subpath.add(element);
      if (element instanceof ClosePath) {
        appendRowBand(out, host, run, subpath);
        subpath.clear();
      }
    }
    if (!subpath.isEmpty()) {
      appendRowBand(out, host, run, subpath);
    }
  }

  /** 把单个行矩形映射到宿主坐标并扩成行网格里的整行色带。 */
  private void appendRowBand(List<PathElement> out, Pane host, Run run,
      List<PathElement> subpath) {
    Bounds bounds = subpathBounds(subpath);
    if (bounds == null) {
      return;
    }
    Point2D topLeft = mapPoint(bounds.getMinX(), bounds.getMinY(), run.shapeNode, host);
    Point2D bottomRight = mapPoint(bounds.getMaxX(), bounds.getMaxY(), run.shapeNode, host);
    double x0 = Math.min(topLeft.getX(), bottomRight.getX());
    double x1 = Math.max(topLeft.getX(), bottomRight.getX());
    double centerY = (topLeft.getY() + bottomRight.getY()) / 2.0;
    int row = (int) Math.floor((centerY - rowBandOrigin) / rowBandHeight + 0.0001);
    double rowTop = rowBandOrigin + row * rowBandHeight;
    // 把整行色带的上下边界吸附到设备像素网格：相邻行的色带在场景里共用同一条
    // 像素边界，既不因各自抗锯齿留出暗缝，也不会因半透明色重叠出现更亮的接缝。
    double top = snapHostY(host, rowTop);
    double bottom = snapHostY(host, rowTop + rowBandHeight);
    out.add(new MoveTo(x0, top));
    out.add(new LineTo(x1, top));
    out.add(new LineTo(x1, bottom));
    out.add(new LineTo(x0, bottom));
    out.add(new ClosePath());
  }

  /**
   * 把宿主局部 Y 吸附到设备像素边界后换回宿主局部坐标。
   *
   * @param host   宿主
   * @param localY 宿主局部 Y
   * @return 吸附后的宿主局部 Y
   */
  private static double snapHostY(Node host, double localY) {
    Scene scene = host.getScene();
    Window window = scene == null ? null : scene.getWindow();
    double renderY = window == null ? 1.0 : window.getRenderScaleY();
    if (!(renderY > 0.01) || !Double.isFinite(renderY)) {
      renderY = 1.0;
    }
    Point2D scenePoint = host.localToScene(0, localY);
    double snappedSceneY = Math.round(scenePoint.getY() * renderY) / renderY;
    return host.sceneToLocal(0, snappedSceneY).getY();
  }

  /**
   * 桥接单个宿主里相邻选区带之间的窄缝。
   *
   * @param host     宿主（桥接矩形使用宿主局部坐标）
   * @param elements 宿主的整帧路径元素（会被追加桥接矩形）
   */
  private void bridgeGapsInHost(Pane host, List<PathElement> elements) {
    List<BandRect> bands = new ArrayList<>();
    List<PathElement> subpath = new ArrayList<>();
    for (PathElement element : elements) {
      if (element instanceof MoveTo && !subpath.isEmpty()) {
        addBandRect(bands, subpath);
        subpath.clear();
      }
      subpath.add(element);
      if (element instanceof ClosePath) {
        addBandRect(bands, subpath);
        subpath.clear();
      }
    }
    if (!subpath.isEmpty()) {
      addBandRect(bands, subpath);
    }
    if (bands.size() < 2) {
      return;
    }
    bands.sort(Comparator.comparingDouble(BandRect::minY)
        .thenComparingDouble(BandRect::minX));
    List<PathElement> bridges = new ArrayList<>();
    for (int i = 0; i < bands.size(); i++) {
      BandRect upper = bands.get(i);
      for (int j = i + 1; j < bands.size(); j++) {
        BandRect lower = bands.get(j);
        if (lower.minY() > upper.maxY() + bridgeGapLimit + BRIDGE_EPS) {
          break;
        }
        double gap = lower.minY() - upper.maxY();
        if (gap <= BRIDGE_EPS || gap > bridgeGapLimit + BRIDGE_EPS) {
          continue;
        }
        double x0 = Math.max(upper.minX(), lower.minX());
        double x1 = Math.min(upper.maxX(), lower.maxX());
        if (x1 - x0 <= BRIDGE_EPS) {
          continue;
        }
        double top = snapHostY(host, upper.maxY()) - BRIDGE_OVERLAP;
        double bottom = snapHostY(host, lower.minY()) + BRIDGE_OVERLAP;
        if (bottom <= top) {
          continue;
        }
        bridges.add(new MoveTo(x0, top));
        bridges.add(new LineTo(x1, top));
        bridges.add(new LineTo(x1, bottom));
        bridges.add(new LineTo(x0, bottom));
        bridges.add(new ClosePath());
      }
    }
    elements.addAll(bridges);
  }

  /** 记录一个直线路径的包围盒；曲线路径不参与桥接。 */
  private static void addBandRect(List<BandRect> bands, List<PathElement> subpath) {
    Bounds bounds = subpathBounds(subpath);
    if (bounds != null) {
      bands.add(new BandRect(bounds.getMinX(), bounds.getMinY(),
          bounds.getMaxX(), bounds.getMaxY()));
    }
  }

  /** 宿主局部坐标里的选区带矩形。 */
  private record BandRect(double minX, double minY, double maxX, double maxY) {
  }

  /**
   * 把逐行矩形换成固定高度、在原行盒里垂直居中的高亮带。
   *
   * <p>TextFlow 的行盒取整行所有 span 的最大上升 / 下降，行内代码的等宽字体把行盒撑高时，
   * 蓝底照抄行盒会在文字下方多出一截。这里统一取正文主字体行高 + {@link #BAND_PAD}，
   * 上下各留一半余量，不再从顶边单方向截平。只处理直线矩形，曲线形状原样保留。</p>
   *
   * <p>Label 的 LabeledText 只承载一种字体，rangeShape 行盒已包含 Label 自己的行距；
   * 调用方传 0 保留完整行盒，避免按字体行高削掉上下留白。</p>
   *
   * <p>{@code inkAligned} 打开时，按行盒比字体行高多出的行距再上移一半：行距全在基线下，
   * 只按行盒居中会让带子偏下（见 {@link #bandInkAligned()}）。</p>
   *
   * @param elements   逐行矩形
   * @param bandHeight 固定带高；0 表示保留原行盒
   * @param fontHeight 字体自身行高（不含 {@link #BAND_PAD}），用来量行距
   * @param inkAligned 是否按字形墨迹居中
   * @param extraTop   带顶额外上移（回退字形比主字体高出的部分）
   */
  private static PathElement[] clampBand(PathElement[] elements, double bandHeight,
      double fontHeight, boolean inkAligned, double extraTop) {
    if (bandHeight <= 0 || elements.length == 0) {
      return elements;
    }
    List<PathElement> out = new ArrayList<>(elements.length);
    List<PathElement> subpath = new ArrayList<>();
    for (PathElement element : elements) {
      if (element instanceof MoveTo && !subpath.isEmpty()) {
        appendClamped(out, subpath, bandHeight, fontHeight, inkAligned, extraTop);
        subpath.clear();
      }
      subpath.add(element);
      if (element instanceof ClosePath) {
        appendClamped(out, subpath, bandHeight, fontHeight, inkAligned, extraTop);
        subpath.clear();
      }
    }
    if (!subpath.isEmpty()) {
      appendClamped(out, subpath, bandHeight, fontHeight, inkAligned, extraTop);
    }
    return out.toArray(new PathElement[0]);
  }

  /** 一行高亮：以原行盒中心为基准，取固定高度；曲线形状原样保留。 */
  private static void appendClamped(List<PathElement> out, List<PathElement> subpath,
      double bandHeight, double fontHeight, boolean inkAligned, double extraTop) {
    Bounds bounds = subpathBounds(subpath);
    if (bounds == null || bandHeight <= 0) {
      out.addAll(subpath);
      return;
    }
    double top = bounds.getMinY() + (bounds.getHeight() - bandHeight) / 2.0;
    if (inkAligned && fontHeight > 0) {
      // 行盒高出的行距全部落在基线下方：上移一半，上下余量才相等。
      top -= Math.max(0, bounds.getHeight() - fontHeight) / 2.0;
    }
    top -= extraTop;
    out.add(new MoveTo(bounds.getMinX(), top));
    out.add(new LineTo(bounds.getMaxX(), top));
    out.add(new LineTo(bounds.getMaxX(), top + bandHeight));
    out.add(new LineTo(bounds.getMinX(), top + bandHeight));
    out.add(new ClosePath());
  }

  /**
   * 主字体的行盒是否紧凑到放不下回退字形。
   *
   * <p>Consolas 的行盒正好等于字号（12.5px），中文字形会高出约 1.4px；JetBrains Mono
   * 等现代等宽字体行盒约为 1.3em，本身就包住了中文。只有紧凑字体才需要额外让带顶。</p>
   *
   * @param run 文本 run
   * @return true 表示需要为回退字形补余量
   */
  private static boolean isTightLineBox(Run run) {
    Font font = run.textNode.getFont();
    if (font == null || font.getSize() <= 0) {
      return true;
    }
    return run.bandHeight - BAND_PAD <= font.getSize() * 1.1;
  }

  private static boolean hasFallbackGlyphs(String text) {
    return hasFallbackGlyphs(text, 0, text == null ? 0 : text.length());
  }

  /**
   * 选区里是否有主字体覆盖不到、会走回退字形的字符（CJK / 假名 / 谚文 / emoji）。
   *
   * <p>JavaFX 的 {@link Font} 度量只按主字体上报，回退字形的上升更大却查不到；
   * 代码页用统一的等宽字体，靠字符区间判断是否需要给带顶多留一点。</p>
   *
   * @param text  整段文字
   * @param start 段内起始偏移（含）
   * @param end   段内结束偏移（不含）
   * @return true 表示包含回退字形
   */
  private static boolean hasFallbackGlyphs(String text, int start, int end) {
    if (text == null || text.isEmpty()) {
      return false;
    }
    int from = Math.max(0, start);
    int to = Math.min(text.length(), end);
    for (int index = from; index < to; ) {
      int codePoint = text.codePointAt(index);
      if (isTallFallback(codePoint)) {
        return true;
      }
      index += Character.charCount(codePoint);
    }
    return false;
  }

  /** 上升高于主字体行盒的回退字形区间。 */
  private static boolean isTallFallback(int codePoint) {
    return (codePoint >= 0x2E80 && codePoint <= 0x9FFF)
        || (codePoint >= 0xF900 && codePoint <= 0xFAFF)
        || (codePoint >= 0xFE30 && codePoint <= 0xFE4F)
        || (codePoint >= 0xFF00 && codePoint <= 0xFFEF)
        || (codePoint >= 0x3000 && codePoint <= 0x303F)
        || (codePoint >= 0x3040 && codePoint <= 0x30FF)
        || (codePoint >= 0xAC00 && codePoint <= 0xD7AF)
        || (codePoint >= 0x1F000 && codePoint <= 0x1FAFF)
        || (codePoint >= 0x20000 && codePoint <= 0x3FFFF);
  }

  /** 直线子路径的包围盒；含曲线 / 弧线时返回 null，交给原路径处理。 */
  private static Bounds subpathBounds(List<PathElement> subpath) {
    double minX = Double.MAX_VALUE;
    double minY = Double.MAX_VALUE;
    double maxX = -Double.MAX_VALUE;
    double maxY = -Double.MAX_VALUE;
    for (PathElement element : subpath) {
      if (element instanceof MoveTo move) {
        minX = Math.min(minX, move.getX());
        maxX = Math.max(maxX, move.getX());
        minY = Math.min(minY, move.getY());
        maxY = Math.max(maxY, move.getY());
      } else if (element instanceof LineTo line) {
        minX = Math.min(minX, line.getX());
        maxX = Math.max(maxX, line.getX());
        minY = Math.min(minY, line.getY());
        maxY = Math.max(maxY, line.getY());
      } else if (element instanceof HLineTo line) {
        minX = Math.min(minX, line.getX());
        maxX = Math.max(maxX, line.getX());
      } else if (element instanceof VLineTo line) {
        minY = Math.min(minY, line.getY());
        maxY = Math.max(maxY, line.getY());
      } else if (!(element instanceof ClosePath)) {
        return null;
      }
    }
    return maxX > minX && maxY > minY
        ? new BoundingBox(minX, minY, maxX - minX, maxY - minY) : null;
  }

  /** 把一个路径段从文本坐标系换算到宿主坐标系。 */
  private static PathElement map(PathElement element, Node source, Node host) {
    if (element instanceof MoveTo move) {
      Point2D point = mapPoint(move.getX(), move.getY(), source, host);
      return new MoveTo(point.getX(), point.getY());
    }
    if (element instanceof LineTo line) {
      Point2D point = mapPoint(line.getX(), line.getY(), source, host);
      return new LineTo(point.getX(), point.getY());
    }
    if (element instanceof HLineTo line) {
      return new HLineTo(mapPoint(line.getX(), 0, source, host).getX());
    }
    if (element instanceof VLineTo line) {
      return new VLineTo(mapPoint(0, line.getY(), source, host).getY());
    }
    if (element instanceof QuadCurveTo curve) {
      Point2D control = mapPoint(curve.getControlX(), curve.getControlY(), source, host);
      Point2D point = mapPoint(curve.getX(), curve.getY(), source, host);
      return new QuadCurveTo(control.getX(), control.getY(), point.getX(), point.getY());
    }
    if (element instanceof CubicCurveTo curve) {
      Point2D control1 = mapPoint(curve.getControlX1(), curve.getControlY1(), source, host);
      Point2D control2 = mapPoint(curve.getControlX2(), curve.getControlY2(), source, host);
      Point2D point = mapPoint(curve.getX(), curve.getY(), source, host);
      return new CubicCurveTo(control1.getX(), control1.getY(),
          control2.getX(), control2.getY(), point.getX(), point.getY());
    }
    if (element instanceof ArcTo arc) {
      Point2D point = mapPoint(arc.getX(), arc.getY(), source, host);
      return new ArcTo(arc.getRadiusX(), arc.getRadiusY(), arc.getXAxisRotation(),
          point.getX(), point.getY(), arc.isLargeArcFlag(), arc.isSweepFlag());
    }
    if (element instanceof ClosePath) {
      return new ClosePath();
    }
    return null;
  }

  /** 文本坐标系里的点换算到宿主局部坐标。 */
  private static Point2D mapPoint(double x, double y, Node source, Node host) {
    return host.sceneToLocal(source.localToScene(x, y));
  }

  /** 主题选区色；主题没加载时用兜底色。 */
  private Color selectionColor() {
    Scene scene = root.getScene();
    return scene == null ? FALLBACK_SELECTION
        : FxThemeColors.color(scene, SELECTION_TOKEN, FALLBACK_SELECTION);
  }

  /** 把 rangeShape 返回的路径拆成每行一个包围盒。 */
  private static List<Bounds> pathBoxes(PathElement[] elements) {
    List<Bounds> boxes = new ArrayList<>();
    if (elements == null || elements.length == 0) {
      return boxes;
    }
    double minX = 0;
    double minY = 0;
    double maxX = 0;
    double maxY = 0;
    boolean open = false;
    for (PathElement element : elements) {
      if (element instanceof MoveTo move) {
        if (open) {
          addBox(boxes, minX, minY, maxX, maxY);
        }
        minX = maxX = move.getX();
        minY = maxY = move.getY();
        open = true;
      } else if (element instanceof LineTo line && open) {
        minX = Math.min(minX, line.getX());
        maxX = Math.max(maxX, line.getX());
        minY = Math.min(minY, line.getY());
        maxY = Math.max(maxY, line.getY());
      } else if (element instanceof HLineTo line && open) {
        minX = Math.min(minX, line.getX());
        maxX = Math.max(maxX, line.getX());
      } else if (element instanceof VLineTo line && open) {
        minY = Math.min(minY, line.getY());
        maxY = Math.max(maxY, line.getY());
      } else if (element instanceof QuadCurveTo curve && open) {
        minX = Math.min(minX, Math.min(curve.getControlX(), curve.getX()));
        maxX = Math.max(maxX, Math.max(curve.getControlX(), curve.getX()));
        minY = Math.min(minY, Math.min(curve.getControlY(), curve.getY()));
        maxY = Math.max(maxY, Math.max(curve.getControlY(), curve.getY()));
      } else if (element instanceof CubicCurveTo curve && open) {
        minX = Math.min(minX, Math.min(curve.getControlX1(),
            Math.min(curve.getControlX2(), curve.getX())));
        maxX = Math.max(maxX, Math.max(curve.getControlX1(),
            Math.max(curve.getControlX2(), curve.getX())));
        minY = Math.min(minY, Math.min(curve.getControlY1(),
            Math.min(curve.getControlY2(), curve.getY())));
        maxY = Math.max(maxY, Math.max(curve.getControlY1(),
            Math.max(curve.getControlY2(), curve.getY())));
      } else if (element instanceof ClosePath) {
        addBox(boxes, minX, minY, maxX, maxY);
        open = false;
      }
    }
    if (open) {
      addBox(boxes, minX, minY, maxX, maxY);
    }
    return boxes;
  }

  /** 收集一个非空包围盒。 */
  private static void addBox(List<Bounds> boxes, double minX, double minY, double maxX, double maxY) {
    if (maxX > minX && maxY > minY) {
      boxes.add(new BoundingBox(minX, minY, maxX - minX, maxY - minY));
    }
  }

  /** 取文本最近的画布宿主：跳过 TextFlow 与 Label 等控件本身。 */
  private static Pane hostOf(Run run) {
    Node cursor = run.node.getParent();
    while (cursor != null) {
      if (cursor instanceof TextFlow) {
        cursor = cursor.getParent();
        continue;
      }
      if (cursor instanceof Pane pane) {
        return pane;
      }
      cursor = cursor.getParent();
    }
    return null;
  }

  /** 清掉所有图层。 */
  private void clearLayers() {
    for (Path layer : layers.values()) {
      layer.getElements().clear();
      if (layer.getParent() instanceof Pane parent) {
        parent.getChildren().remove(layer);
      }
    }
    layers.clear();
  }

  /** 选区存在且布局变过时重画，流式增长 / 换行后高亮不滞后。 */
  private void redrawOnPulse() {
    if (hasSelection() && dirty) {
      dirty = false;
      drawnFrom = -1;
      drawnTo = -1;
      collectRuns();
      structureDirty = false;
      if (dragging) {
        // 窗口刚增删过行：先按起点文本节点修正偏移，避免用旧数字偏移画到邻行。
        remapAnchor();
        if (anchor < 0 || focus < 0) {
          return;
        }
      }
      drawSelection();
    }
  }

  /** 安装布局脉冲监听（只在有选区时安装）。 */
  private void installPulse() {
    Scene scene = root.getScene();
    if (scene != null && boundScene == scene) {
      scene.removePostLayoutPulseListener(pulseRedraw);
      scene.addPostLayoutPulseListener(pulseRedraw);
    }
  }

  // ------------------------------------------------------------------
  // 拖选自动滚动
  // ------------------------------------------------------------------

  /**
   * 指针越界时启动 / 停止自动滚动；每次拖动事件后调用。
   *
   * <p>鼠标停住不动时不会再有 {@code MOUSE_DRAGGED} 事件，靠这个停止条件让
   * 指针回到视口内立即收住；越界期间由 {@link #autoScrollTimer} 持续滚动。</p>
   *
   * <p>判据是「链条上任意一层在这一帧还能滚」：内层（代码块 / 工具详情的滚动容器）先滚，
   * 滚到底它就不再有需求，才轮到外层的会话列。</p>
   */
  private void updateAutoScroll() {
    if (!dragging || scrollChain.isEmpty()) {
      stopAutoScroll();
      return;
    }
    if (!hasScrollDemand()) {
      stopAutoScroll();
      return;
    }
    startAutoScroll();
  }

  /**
   * 指针所在文字到根节点的滚动容器链：内层在前，兜底容器在末尾。
   *
   * @param run 指针命中的文本 run
   * @return 滚动容器列表；没有可滚动的容器时为空
   */
  private List<ScrollPane> scrollChainFor(Run run) {
    List<ScrollPane> chain = new ArrayList<>(3);
    Node cursor = run == null ? null : run.textNode.getParent();
    while (cursor != null) {
      if (cursor instanceof ScrollPane pane && !chain.contains(pane)) {
        chain.add(pane);
      }
      cursor = cursor.getParent();
    }
    // 兜底容器（会话消息列）必须排在最后：内层滚到头之后才接力它。
    if (autoScrollPane != null && !chain.contains(autoScrollPane)) {
      chain.add(autoScrollPane);
    }
    return chain;
  }

  /** 链条上是否还有一层没滚到头（否则指针停着也会空转节拍）。 */
  private boolean hasScrollDemand() {
    for (ScrollPane pane : scrollChain) {
      Bounds view = viewportSceneBounds(pane);
      if (view == null) {
        continue;
      }
      if (scrollDemand(pane, true, view)
          || scrollDemand(pane, false, view)) {
        return true;
      }
    }
    return false;
  }

  /** 某一层某个方向上指针越界且还能继续滚。 */
  private boolean scrollDemand(ScrollPane pane, boolean horizontal, Bounds view) {
    double overshoot = horizontal
        ? horizontalOvershoot(pointerSceneX, view.getMinX(), view.getMaxX())
        : verticalOvershoot(pointerSceneY, view.getMinY(), view.getMaxY());
    if (overshoot == 0) {
      return false;
    }
    return canScroll(pane, horizontal, Math.signum(overshoot));
  }

  /** 该方向还有多少可滚距离（内容尺寸 - 视口尺寸）。 */
  private static double scrollableExtent(ScrollPane pane, boolean horizontal) {
    Node content = pane.getContent();
    if (content == null) {
      return 0;
    }
    double viewport = horizontal ? pane.getViewportBounds().getWidth()
        : pane.getViewportBounds().getHeight();
    double extent = horizontal ? content.getBoundsInLocal().getWidth()
        : content.getBoundsInLocal().getHeight();
    return extent - viewport;
  }

  /** 该方向的滚动值还能不能朝着 direction 走。 */
  private static boolean canScroll(ScrollPane pane, boolean horizontal, double direction) {
    if (scrollableExtent(pane, horizontal) <= 1) {
      return false;
    }
    double value = horizontal ? pane.getHvalue() : pane.getVvalue();
    return direction > 0 ? value < 1 - 1e-9 : value > 1e-9;
  }

  /** 视口在场景坐标里的矩形；还没布局时返回 null。 */
  private static Bounds viewportSceneBounds(ScrollPane pane) {
    if (pane == null) {
      return null;
    }
    double width = pane.getViewportBounds().getWidth();
    double height = pane.getViewportBounds().getHeight();
    if (width <= 0 || height <= 0) {
      return null;
    }
    Insets insets = pane.getInsets();
    return pane.localToScene(
        new BoundingBox(insets.getLeft(), insets.getTop(), width, height));
  }

  /** 启动自动滚动节拍；已在运行时保持原时间基准，避免速度跳动。 */
  private void startAutoScroll() {
    if (autoScrollRunning) {
      return;
    }
    autoScrollRunning = true;
    autoScrollLastNanos = 0;
    autoScrollTimer.start();
  }

  /** 停止自动滚动节拍。 */
  private void stopAutoScroll() {
    if (autoScrollRunning) {
      autoScrollRunning = false;
      autoScrollTimer.stop();
    }
    autoScrollLastNanos = 0;
    scrollChain = List.of();
  }

  /**
   * 推进一帧自动滚动：滚动视口并把选区终点跟到指针处的最近可见文字。
   *
   * @param seconds 距上一帧的秒数
   * @return true 表示这一帧发生了滚动
   */
  boolean tickAutoScroll(double seconds) {
    if (!dragging || anchor < 0 || focus < 0 || root.getScene() == null) {
      return false;
    }
    syncRunsIfStructureChanged();
    if (!stepAutoScroll(seconds)) {
      return false;
    }
    // 滚动把文字挪了位置：包围盒、裁剪判断与命中都得按新坐标重算，否则焦点还停在滚动前的字上。
    collectRuns();
    remapAnchor();
    if (anchor < 0 || focus < 0) {
      return false;
    }
    updateFocusFromPointer();
    return true;
  }

  /**
   * 按指针越界距离滚动链条上的滚动容器（内层优先，两轴独立）。
   *
   * <p>每一帧、每个轴只让**一层**滚动：内层还能滚就由它吃掉，滚到头才把下一帧的机会交给外层。
   * 否则内层与外层同时滚，内容会「跳两倍」。</p>
   *
   * @param seconds 时间步长（秒）
   * @return true 表示至少有一个容器实际滚动了
   */
  private boolean stepAutoScroll(double seconds) {
    boolean movedX = false;
    boolean movedY = false;
    for (ScrollPane pane : scrollChain) {
      Bounds view = viewportSceneBounds(pane);
      if (view == null) {
        continue;
      }
      if (!movedX && scrollAxis(pane, true, view, pointerSceneX, seconds)) {
        movedX = true;
      }
      if (!movedY && scrollAxis(pane, false, view, pointerSceneY, seconds)) {
        movedY = true;
      }
      if (movedX && movedY) {
        break;
      }
    }
    return movedX || movedY;
  }

  /**
   * 让一层容器在某个轴上滚一帧。
   *
   * @param pane       容器
   * @param horizontal true 表示横向（hvalue），false 表示纵向（vvalue）
   * @param view       该容器视口的场景矩形
   * @param pointer    指针在该轴上的场景坐标
   * @param seconds    时间步长（秒）
   * @return true 表示这一个轴真的滚动了（没滚到说明到头了，交给链条下一层）
   */
  private boolean scrollAxis(ScrollPane pane, boolean horizontal, Bounds view, double pointer,
      double seconds) {
    double overshoot = horizontal
        ? horizontalOvershoot(pointer, view.getMinX(), view.getMaxX())
        : verticalOvershoot(pointer, view.getMinY(), view.getMaxY());
    if (overshoot == 0) {
      return false;
    }
    double scrollable = scrollableExtent(pane, horizontal);
    if (scrollable <= 1) {
      return false;
    }
    double pixels = autoScrollPixels(overshoot, seconds);
    if (pixels == 0) {
      return false;
    }
    double current = horizontal ? pane.getHvalue() : pane.getVvalue();
    double next = Math.max(0, Math.min(1, current + pixels / scrollable));
    if (Math.abs(next - current) < 1e-9) {
      return false;
    }
    if (horizontal) {
      pane.setHvalue(next);
    } else {
      pane.setVvalue(next);
    }
    return true;
  }

  /** 按当前指针位置更新选区终点并重画；指针在视口外时命中自然落到最近可见行。 */
  private void updateFocusFromPointer() {
    Hit hit = hit(pointerSceneX, pointerSceneY);
    if (hit != null) {
      focus = hit.run().start + hit.index();
    }
    drawSelection();
  }

  /**
   * 指针横向越界距离：在视口内为 0，向左为负、向右为正。
   *
   * @param pointerX 指针场景 x
   * @param left     视口左沿场景 x
   * @param right    视口右沿场景 x
   * @return 有符号越界距离
   */
  static double horizontalOvershoot(double pointerX, double left, double right) {
    if (pointerX < left) {
      return pointerX - left;
    }
    if (pointerX > right) {
      return pointerX - right;
    }
    return 0;
  }

  /**
   * 指针纵向越界距离：在视口内为 0，向上为负、向下为正。
   *
   * @param pointerY 指针场景 y
   * @param top      视口上沿场景 y
   * @param bottom   视口下沿场景 y
   * @return 有符号越界距离
   */
  static double verticalOvershoot(double pointerY, double top, double bottom) {
    if (pointerY < top) {
      return pointerY - top;
    }
    if (pointerY > bottom) {
      return pointerY - bottom;
    }
    return 0;
  }

  /**
   * 把越界距离换算成这一帧的滚动像素：越界越远越快，上限 {@link #AUTO_SCROLL_MAX_SPEED}。
   *
   * @param overshoot 有符号越界距离
   * @param seconds   时间步长（秒）
   * @return 有符号滚动像素
   */
  static double autoScrollPixels(double overshoot, double seconds) {
    if (overshoot == 0 || seconds <= 0) {
      return 0;
    }
    double ratio = Math.min(1, Math.abs(overshoot) / AUTO_SCROLL_EDGE);
    double speed = AUTO_SCROLL_MIN_SPEED + ratio * (AUTO_SCROLL_MAX_SPEED - AUTO_SCROLL_MIN_SPEED);
    return Math.signum(overshoot) * speed * seconds;
  }

  /** 子节点增删后重新收集 run，并按起点节点重算 anchor 的全局偏移。 */
  private void syncRunsIfStructureChanged() {
    if (!structureDirty) {
      return;
    }
    structureDirty = false;
    collectRuns();
    remapAnchor();
    if (anchor < 0 || focus < 0) {
      return;
    }
    drawnFrom = -1;
    drawnTo = -1;
    drawSelection();
  }

  /**
   * 按起点所在的文本节点重算 anchor。
   *
   * <p>窗口化在拖选期间向下 / 向上补行时，root 里的节点顺序或前面内容会变，run 的全局
   * 偏移随之平移；只存数字偏移会让选区起点漂到别的文字上。以文本节点为锚点重算，
   * 节点被回收时才降级清除选区。</p>
   */
  private void remapAnchor() {
    if (anchorText == null || runs.isEmpty()) {
      return;
    }
    for (Run run : runs) {
      if (run.textNode == anchorText) {
        anchor = run.start + Math.min(anchorInText, run.text().length());
        return;
      }
    }
    // 起点所在节点已被窗口回收：无法继续维护跨块选区。
    clear();
  }

  // ------------------------------------------------------------------
  // 命中判断
  // ------------------------------------------------------------------

  /** 事件目标是否位于自带交互的控件上（按钮 / 输入框 / 滚动条等）。 */
  private boolean insideInteractiveControl(EventTarget target) {
    Node cursor = target instanceof Node node ? node : null;
    while (cursor != null) {
      if (cursor instanceof TextInputControl || cursor instanceof ButtonBase
          || cursor instanceof ScrollBar || cursor instanceof ComboBoxBase
          || cursor instanceof Spinner) {
        return true;
      }
      if (cursor == root) {
        break;
      }
      cursor = cursor.getParent();
    }
    return false;
  }

  // ------------------------------------------------------------------
  // 数据结构
  // ------------------------------------------------------------------

  /** 一个可选文本节点。 */
  private static final class Run {

    /** 外层节点（Text 或 Label）。 */
    private final Node node;

    /** 实际绘制文本的节点（Text 或 LabeledText）。 */
    private final Text textNode;

    /** 所属正文段：TextFlow 或 Label 本身。 */
    private final Object flowKey;

    /** 所在 TextFlow；不是 TextFlow 的子文本时为 null。 */
    private final TextFlow flow;

    /** 在 TextFlow 排版文本里的起始字符偏移（仅 flow 非 null 时有效）。 */
    private final int flowStart;

    /** 求范围形状的坐标系节点：TextFlow 或文本自身。 */
    private final Node shapeNode;

    /** 高亮带高度：该 run 所在行的主字体行高 + {@link #BAND_PAD}；0 表示保留原始行盒。 */
    private final double bandHeight;

    /** 在选区文本流里的起始偏移。 */
    private int start;

    /** 与上一个 run 之间的分隔符。 */
    private String separator = "";

    /** 在根节点坐标里的包围盒。 */
    private Bounds bounds;

    /** 是否参与本次选区（已布局且有文字）。 */
    private boolean active;

    /**
     * 构造。
     *
     * @param node      外层节点
     * @param textNode  绘制文本的节点
     * @param flow      所在 TextFlow（不在正文段里时为 null）
     * @param flowStart 在 TextFlow 排版文本里的起始偏移
     * @param shapeNode  范围形状的坐标系节点
     * @param bandHeight 高亮带高度（正文主字体的行高；0 表示不截平）
     */
    Run(Node node, Text textNode, TextFlow flow, int flowStart, Node shapeNode,
        double bandHeight) {
      this.node = node;
      this.textNode = textNode;
      this.flow = flow;
      this.flowStart = flowStart;
      this.shapeNode = shapeNode;
      this.bandHeight = bandHeight;
      this.flowKey = flow == null ? node : flow;
    }

    /** 当前显示文本。 */
    String text() {
      return textNode.getText() == null ? "" : textNode.getText();
    }

    /** 所在正文段的整段文字；不在 TextFlow 里时就是自身文本。用于按行统一选区带几何。 */
    String lineText() {
      if (flow == null) {
        return text();
      }
      StringBuilder line = new StringBuilder();
      for (Node child : flow.getChildrenUnmodifiable()) {
        if (child instanceof Text span && span.getText() != null) {
          line.append(span.getText());
        }
      }
      return line.toString();
    }

    /**
     * 选区起点插入索引：按在首字符字形内部时把起点夹到字符 0。
     *
     * <p>TextFlow 的 span 命中经过内边距修正后，靠近首字符右半边仍可能返回索引 1 或 2；
     * 只要按点确实落在首字符的实际字形框里，起点就应该从该 run 的第一个字开始。这里不看
     * {@code index}，直接比较字形框：表格单元格有内边距，首字符的包围盒从内边距之后开始。
     * 只在起点（anchor）做夹取：终点仍按真实插入边界走，否则在首字符内部短拖会退化成零长度选区。</p>
     *
     * @param index   命中插入索引
     * @param sceneX  场景 x
     * @param sceneY  场景 y
     * @return 起点索引；落在首字符字形内部时返回 0
     */
    int anchorIndex(int index, double sceneX, double sceneY) {
      if (index == 0 || text().isEmpty()) {
        return index;
      }
      Point2D point = shapeNode.sceneToLocal(sceneX, sceneY);
      for (Bounds box : pathBoxes(shapeElements(0, 1))) {
        if (point.getX() >= box.getMinX() - 1
            && point.getX() <= box.getMaxX() + 0.5
            && point.getY() >= box.getMinY() - 2
            && point.getY() <= box.getMaxY() + 2) {
          return 0;
        }
      }
      return index;
    }

    /**
     * 段内字符范围对应的矩形路径。
     *
     * <p>TextFlow 的子文本必须整段求形状：直接问子 Text 会把段内偏移当成整段偏移，
     * 跨行时返回错位或缺失的矩形。</p>
     *
     * @param from 段内起始偏移（含）
     * @param to   段内结束偏移（不含）
     * @return 路径元素；无内容时为空数组
     */
    PathElement[] shapeElements(int from, int to) {
      if (flow != null) {
        return flow.getRangeShape(flowStart + from, flowStart + to, false);
      }
      return textNode.rangeShape(from, to);
    }
  }

  /** 命中结果：run + 段内字符偏移。 */
  private record Hit(Run run, int index) {
  }

  /** 取 run 在根坐标里的真实文字包围盒；TextFlow 子 span 不能用自己的 localToScene。 */
  private Bounds textBoundsInRoot(Run run) {
    if (run.flow == null) {
      return boundsInRoot(run.textNode);
    }
    List<Bounds> boxes = pathBoxes(run.shapeElements(0, run.text().length()));
    if (boxes.isEmpty()) {
      return boundsInRoot(run.textNode);
    }
    double minX = Double.MAX_VALUE;
    double minY = Double.MAX_VALUE;
    double maxX = -Double.MAX_VALUE;
    double maxY = -Double.MAX_VALUE;
    for (Bounds box : boxes) {
      minX = Math.min(minX, box.getMinX());
      minY = Math.min(minY, box.getMinY());
      maxX = Math.max(maxX, box.getMaxX());
      maxY = Math.max(maxY, box.getMaxY());
    }
    return root.sceneToLocal(run.shapeNode.localToScene(
        new BoundingBox(minX, minY, maxX - minX, maxY - minY)));
  }
  /** 取节点在根坐标里的包围盒。 */
  private Bounds boundsInRoot(Node node) {
    Bounds local = node.getBoundsInLocal();
    if (local == null || local.getWidth() <= 0 || local.getHeight() <= 0) {
      return null;
    }
    return root.sceneToLocal(node.localToScene(local));
  }
}
