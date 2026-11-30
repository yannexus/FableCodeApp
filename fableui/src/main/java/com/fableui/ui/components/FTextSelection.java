package com.fableui.ui.components;

import com.fableui.ui.core.FxStrings;
import com.fableui.ui.theme.FxThemeColors;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javafx.event.EventHandler;
import javafx.event.EventTarget;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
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

  /** 选区找不到主题 token 时的兜底颜色（与 tokens.css 的选区色一致）。 */
  private static final Color FALLBACK_SELECTION = Color.rgb(123, 127, 246, 0.32);
  /**
   * 行盒比字体行高多出的正常抗锯齿余量。
   *
   * <p>Text 的 rangeShape 会在字体行高之外再带约 1–2px 的抗锯齿边；这段属于正常行盒，
   * 不能按“行内代码撑高”处理。只有超出这个余量（行内代码的深下降通常多出 4px 左右）
   * 才需要截平。</p>
   */
  private static final double BAND_SLACK = 2.5;
  /** 单字体 TextFlow 的高亮向上抬 3px：行盒下方自带下沉余量，不能再对称加。 */
  private static final double FLOW_BAND_LIFT = 3.0;
  /** 代码正文 Label 的高亮向上抬 2px；其行盒同样底部偏重。 */
  private static final double CODE_BAND_LIFT = 2.0;

  /** 选区高亮 token。 */
  private static final String SELECTION_TOKEN = "-fx-fableui-text-selection-background";

  /**
   * 每种字体单独排一行时的行高。
   *
   * <p>TextFlow 的行盒取这一行所有 span 的最大上升 + 最大下降：行内代码的等宽字体下降更深，
   * 会把整行撑高。高亮照抄这样的行盒，文字在蓝底里就会「上紧下松」。绘制时把高亮按正文主
   * 字体的行高截断，就能让文字重新落在蓝底中间。</p>
   */
  private static final Map<Font, Double> FONT_LINE_HEIGHTS = new HashMap<>();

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

  /** 布局变化后是否需要重画（避免每个脉冲都遍历整棵会话）。 */
  private boolean dirty;

  /** 宿主上是否已经装过布局监听（用节点属性做标记，避免重复累积）。 */
  private static final String HOST_LISTENER_MARK = "f-text-selection-host-listener";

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
   * 是否已有选区。
   *
   * @return true 表示有选区
   */
  public boolean hasSelection() {
    return anchor >= 0 && focus >= 0 && anchor != focus;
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
    runs.clear();
    if (boundScene != null) {
      boundScene.removePostLayoutPulseListener(pulseRedraw);
    }
    dirty = false;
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
      return this;
    }
    collectRuns();
    if (!runs.isEmpty()) {
      // 内容被替换成更短的块时，旧偏移可能越界：收进新文本长度再画。
      int length = runs.getLast().start + runs.getLast().text().length();
      anchor = Math.min(anchor, length);
      focus = Math.min(focus, length);
    }
    dirty = false;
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
      boundScene.removePostLayoutPulseListener(pulseRedraw);
    }
    boundScene = scene;
    if (scene != null) {
      scene.addEventFilter(KeyEvent.KEY_PRESSED, sceneKeyFilter);
    }
  }

  /** 按下：只记录候选，不立即进入选区，保证单击行为（工具行展开等）不被破坏。 */
  private void onMousePressed(MouseEvent event) {
    if (event.getButton() != MouseButton.PRIMARY) {
      // 右键不清选区：随后可能要在选区上弹菜单。
      return;
    }
    if (insideInteractiveControl(event.getTarget())) {
      // 按钮 / 输入框 / 滚动条：保留现有选区（文档要求这些点击不清除选区）。
      return;
    }
    collectRuns();
    Hit hit = hit(event.getSceneX(), event.getSceneY());
    if (hit == null) {
      // 点在正文空白处：按浏览器习惯清除旧选区，但不进入选择。
      clear();
      return;
    }
    anchor = -1;
    focus = -1;
    clearLayers();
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
      installPulse();
      // 真正进入拖选才拿走焦点：单击正文不打断输入框里的编辑。
      root.requestFocus();
    }
    Hit hit = hit(event.getSceneX(), event.getSceneY());
    if (hit != null) {
      focus = hit.run().start + hit.index();
    }
    drawSelection();
    event.consume();
  }

  /** 抬起：结束本次拖动，并抑制随后补发的点击。 */
  private void onMouseReleased(MouseEvent event) {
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

  /** 右键：点在选区内时弹出「复制 / 添加到输入框」。 */
  private void onContextMenu(ContextMenuEvent event) {
    if (!hasSelection()) {
      return;
    }
    Hit hit = hit(event.getSceneX(), event.getSceneY());
    if (hit == null) {
      return;
    }
    int offset = hit.run().start + hit.index();
    int from = Math.min(anchor, focus);
    int to = Math.max(anchor, focus);
    if (offset < from || offset > to) {
      return;
    }
    buildMenu();
    menu.showAt(root, event.getScreenX(), event.getScreenY());
    event.consume();
  }

  /** 重建菜单内容。 */
  private void buildMenu() {
    menu.clear();
    menu.addItem(copyLabel, null, this::copySelection);
    if (addToChatLabel != null) {
      menu.addItem(addToChatLabel, null, this::addSelectionToChat);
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
      Bounds bounds = boundsInRoot(run.textNode);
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
    if (runs.isEmpty()) {
      if (anchor >= 0) {
        clear();
      }
    }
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
      Run run = labelRun(label);
      if (run != null) {
        out.add(run);
      }
      return;
    }
    if (node instanceof TextFlow flow) {
      collectFlow(flow, out);
      return;
    }
    if (node instanceof Text text) {
      out.add(new Run(text, text, null, 0, text, fontLineHeight(text.getFont())));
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
    // 只有「正文 + 行内代码」混排的行才需要按正文主字体截平：代码的深下降会把行盒撑高。
    // 单字体正文（段落、表格单元格、表头）rangeShape 就是完整行盒，再截平只会削掉字脚。
    double bandHeight = mixedCodeAndText(flow) ? fontLineHeight(bandFont(flow)) : 0;
    int offset = 0;
    for (Node child : flow.getChildrenUnmodifiable()) {
      if (child instanceof Text text) {
        out.add(new Run(text, text, flow, offset, flow, bandHeight,
            bandHeight > 0 ? 0 : FLOW_BAND_LIFT));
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

  /** 该 TextFlow 是否同时含有正文与行内代码：只有这种混排行盒需要截平。 */
  private static boolean mixedCodeAndText(TextFlow flow) {
    boolean code = false;
    boolean plain = false;
    for (Node child : flow.getChildrenUnmodifiable()) {
      if (child instanceof Text text) {
        if (isInlineCode(text)) {
          code = true;
        } else {
          plain = true;
        }
      }
    }
    return code && plain;
  }

  /** Text 是否是行内代码（正文代码 / 表头代码）。 */
  private static boolean isInlineCode(Text text) {
    return text.getStyleClass().contains("f-message-inline-code")
        || text.getStyleClass().contains("f-message-table-head-code");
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

  /** 把 Label 内部的 {@code LabeledText} 当作可选文本；皮肤还没建好时返回 null。 */
  private static Run labelRun(Label label) {
    if (label.getText() == null || label.getText().isEmpty()) {
      return null;
    }
    Node textNode = label.lookup(".text");
    if (textNode instanceof Text text && text.getText() != null && !text.getText().isEmpty()) {
      // Label 的 LabeledText 只承载一种字体，rangeShape 已是完整行盒；
      // 再按 TextFlow 的正文行高截平会削掉底部，蓝底贴住字脚。
      // 代码正文的行盒底部偏重，高亮只向上抬，避免文字贴在蓝底上沿。
      double lift = label.getStyleClass().contains("f-code-text") ? CODE_BAND_LIFT : 0;
      return new Run(label, text, null, 0, text, 0, lift);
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
    List<Run> ordered = new ArrayList<>(runs);
    ordered.sort((a, b) -> Double.compare(
        distance(a, point), distance(b, point)));
    // 先找真正盖住鼠标的那个 run：同一段落里跨行文本的包围盒会互相重叠，
    // 只按包围盒取最近会把落点算到别的 span 上。
    for (Run run : ordered) {
      if (distance(run, point) > 0) {
        break;
      }
      if (contains(run, sceneX, sceneY)) {
        int index = insertionIndex(run, sceneX, sceneY);
        return new Hit(run, index);
      }
    }
    Run nearest = ordered.isEmpty() ? null : ordered.getFirst();
    return nearest == null ? null
        : new Hit(nearest, insertionIndex(nearest, sceneX, sceneY));
  }

  /** 场景坐标是否落在 run 的某个可见文字行盒里。 */
  private boolean contains(Run run, double sceneX, double sceneY) {
    String text = run.text();
    if (text.isEmpty()) {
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

  /** 点到 run 包围盒的距离（在盒内为 0）。 */
  private static double distance(Run run, Point2D point) {
    Bounds bounds = run.bounds;
    double dx = axisDistance(point.getX(), bounds.getMinX(), bounds.getMaxX());
    double dy = axisDistance(point.getY(), bounds.getMinY(), bounds.getMaxY());
    return dx * dx + dy * dy;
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
    if (from == to) {
      clearLayers();
      return;
    }
    // 先清掉上一帧：拖动缩小选区时，仍在用的宿主不能残留旧矩形。
    for (Path layer : layers.values()) {
      layer.getElements().clear();
    }
    Set<Pane> used = Collections.newSetFromMap(new IdentityHashMap<>());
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
      Path layer = layers.computeIfAbsent(host, this::createLayer);
      used.add(host);
      appendRange(layer, host, run, start, end);
    }
    // 不再参与选区的宿主：清掉并摘走图层，别让旧高亮留在屏幕上。
    layers.entrySet().removeIf(entry -> {
      if (used.contains(entry.getKey())) {
        return false;
      }
      Path layer = entry.getValue();
      layer.getElements().clear();
      if (layer.getParent() instanceof Pane parent) {
        parent.getChildren().remove(layer);
      }
      return true;
    });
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
   * 把一段文字的选区形状追加到宿主图层。
   *
   * <p>{@link javafx.scene.text.Text#rangeShape(int, int)} 与 {@link TextFlow#getRangeShape}
   * 返回的是各自坐标系里的逐行矩形；这里逐个点换算到宿主局部坐标，一次填充整段路径，
   * 高亮盒与文字行盒完全一致（同一行里的多个 run 也严丝合缝地拼在一起）。</p>
   *
   * @param layer 宿主图层
   * @param host  宿主
   * @param run   文本 run
   * @param start 段内起始偏移（含）
   * @param end   段内结束偏移（不含）
   */
  private void appendRange(Path layer, Pane host, Run run, int start, int end) {
    PathElement[] elements = run.shapeElements(start, end);
    if (elements == null || elements.length == 0) {
      return;
    }
    layer.setFill(selectionColor());
    if (run.bandLift > 0) {
      elements = padBand(elements, run.bandLift);
    }
    for (PathElement element : clampBand(elements, run.bandHeight)) {
      PathElement mapped = map(element, run.shapeNode, host);
      if (mapped != null) {
        layer.getElements().add(mapped);
      }
    }
  }

  /**
   * 把逐行矩形向上扩。
   *
   * <p>JavaFX 的行盒在字形下方留了较宽的下沉余量，文字看起来会贴住蓝底上沿；
   * 只向上扩这一段，不能再对称加底部，否则会加重上沿贴字。</p>
   */
  private static PathElement[] padBand(PathElement[] elements, double pad) {
    if (pad <= 0 || elements.length == 0) {
      return elements;
    }
    List<PathElement> out = new ArrayList<>(elements.length);
    List<PathElement> subpath = new ArrayList<>();
    for (PathElement element : elements) {
      if (element instanceof MoveTo && !subpath.isEmpty()) {
        appendPadded(out, subpath, pad);
        subpath.clear();
      }
      subpath.add(element);
      if (element instanceof ClosePath) {
        appendPadded(out, subpath, pad);
        subpath.clear();
      }
    }
    if (!subpath.isEmpty()) {
      appendPadded(out, subpath, pad);
    }
    return out.toArray(new PathElement[0]);
  }

  /** 一行高亮：只向上扩 pad px；含曲线时原样写出。 */
  private static void appendPadded(List<PathElement> out, List<PathElement> subpath, double pad) {
    boolean curved = subpath.stream().anyMatch(element -> element instanceof CubicCurveTo
        || element instanceof QuadCurveTo || element instanceof ArcTo);
    Bounds bounds = subpathBounds(subpath);
    if (bounds == null || curved) {
      out.addAll(subpath);
      return;
    }
    double minY = bounds.getMinY() - pad;
    double maxY = bounds.getMaxY();
    out.add(new MoveTo(bounds.getMinX(), minY));
    out.add(new LineTo(bounds.getMaxX(), minY));
    out.add(new LineTo(bounds.getMaxX(), maxY));
    out.add(new LineTo(bounds.getMinX(), maxY));
    out.add(new ClosePath());
  }

  /**
   * 把逐行矩形截到正文主字体的行高。
   *
   * <p>TextFlow 的行盒取整行所有 span 的最大下降，行内代码的等宽字体下降更深时会把行盒撑高；
   * 蓝底照抄行盒就会在文字下方多出一截，短行看着像没垂直居中。这里只截直线矩形，曲线形状
   * 原样保留。</p>
   *
   * <p>Label 的 LabeledText 只承载一种字体，rangeShape 已是完整行盒；传入 0 表示不截平，
   * 否则会削掉行盒底部，蓝底贴住字脚。</p>
   */
  private static PathElement[] clampBand(PathElement[] elements, double bandHeight) {
    if (bandHeight <= 0 || elements.length == 0) {
      return elements;
    }
    List<PathElement> out = new ArrayList<>(elements.length);
    List<PathElement> subpath = new ArrayList<>();
    for (PathElement element : elements) {
      if (element instanceof MoveTo && !subpath.isEmpty()) {
        appendClamped(out, subpath, bandHeight);
        subpath.clear();
      }
      subpath.add(element);
      if (element instanceof ClosePath) {
        appendClamped(out, subpath, bandHeight);
        subpath.clear();
      }
    }
    if (!subpath.isEmpty()) {
      appendClamped(out, subpath, bandHeight);
    }
    return out.toArray(new PathElement[0]);
  }

  /** 一行高亮：超出主字体行高与正常抗锯齿余量时，才按左上角截平。 */
  private static void appendClamped(List<PathElement> out, List<PathElement> subpath,
      double bandHeight) {
    Bounds bounds = subpathBounds(subpath);
    if (bounds == null || bounds.getHeight() <= bandHeight + BAND_SLACK) {
      out.addAll(subpath);
      return;
    }
    out.add(new MoveTo(bounds.getMinX(), bounds.getMinY()));
    out.add(new LineTo(bounds.getMaxX(), bounds.getMinY()));
    out.add(new LineTo(bounds.getMaxX(), bounds.getMinY() + bandHeight));
    out.add(new LineTo(bounds.getMinX(), bounds.getMinY() + bandHeight));
    out.add(new ClosePath());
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
      collectRuns();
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

    /** 高亮带高度：混排行内代码的 TextFlow 用正文主字体行高截平；0 表示 Label 或单字体 TextFlow 不截平。 */
    private final double bandHeight;

    /** 高亮带向上抬升量：行盒下方自带下沉余量，只补顶部，不再对称加底。 */
    private final double bandLift;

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
      this(node, textNode, flow, flowStart, shapeNode, bandHeight, 0);
    }

    /**
     * 构造带顶部抬升的 run。
     *
     * @param node      外层节点
     * @param textNode  绘制文本的节点
     * @param flow      所在 TextFlow（不在正文段里时为 null）
     * @param flowStart 在 TextFlow 排版文本里的起始偏移
     * @param shapeNode 范围形状的坐标系节点
     * @param bandHeight 高亮带高度（0 表示不截平）
     * @param bandLift   高亮带向上抬升量
     */
    Run(Node node, Text textNode, TextFlow flow, int flowStart, Node shapeNode,
        double bandHeight, double bandLift) {
      this.node = node;
      this.textNode = textNode;
      this.flow = flow;
      this.flowStart = flowStart;
      this.shapeNode = shapeNode;
      this.bandHeight = bandHeight;
      this.bandLift = bandLift;
      this.flowKey = flow == null ? node : flow;
    }

    /** 当前显示文本。 */
    String text() {
      return textNode.getText() == null ? "" : textNode.getText();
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

  /** 取节点在根坐标里的包围盒。 */
  private Bounds boundsInRoot(Node node) {
    Bounds local = node.getBoundsInLocal();
    if (local == null || local.getWidth() <= 0 || local.getHeight() <= 0) {
      return null;
    }
    return root.sceneToLocal(node.localToScene(local));
  }
}
