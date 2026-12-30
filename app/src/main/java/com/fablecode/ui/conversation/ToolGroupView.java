package com.fablecode.ui.conversation;

import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPulse;
import com.fableui.ui.components.FStatusRow;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.components.FTextShimmer;
import com.fablecode.ui.icon.LucideIcon;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.animation.Interpolator;
import javafx.animation.RotateTransition;
import javafx.util.Duration;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** 默认收起的连续工具组：总行实时展示当前工具 / 思考内容，总组和子行的展开状态各自保留。 */
public final class ToolGroupView extends VBox {
  /** 总行固定预留行数：所有状态（思考 / 工具 / 完成）始终预留同样高度，状态切换不改变虚拟布局。 */
  private static final int SUMMARY_RESERVED_LINES = 3;

  /** 总行最小预留高度：高度唯一来源是 Java，CSS 不再声明 min/pref/max-height。 */
  private static final double MIN_SUMMARY_HEIGHT = 24;

  /** 思考态按钮自身文本 / 无障碍文本的预览上限：完整内容只放在滚动视口，避免每帧大文本重排。 */
  private static final int THINKING_PREVIEW_CHARS = 300;

  /** 可键盘操作的汇总按钮。 */
  private final FButton summary = FButton.of("", FButton.Variant.BARE);

  /** 总行文字流光：运行中让文字渐变色扫过。 */
  private final FTextShimmer summaryShimmer;

  /** 总行呼吸：思考 / 排队 / 等待审批时使用。 */
  private final FPulse summaryPulse;

  /** 子工具列表，收起时不参与布局。 */
  private final VBox rows = new VBox();

  /** 展开箭头，不使用文本字符模拟图标。 */
  private final javafx.scene.shape.SVGPath chevron = new javafx.scene.shape.SVGPath();

  /** 思考态图标（Lucide sparkles），与箭头共用 14px 槽位。 */
  private final Node sparkles = LucideIcon.create(LucideIcon.Glyph.SPARKLES, 14,
      "fx-tool-summary-icon");

  /** 图标槽：同一位置切换箭头 / sparkles，不改变行高。 */
  private final StackPane iconSlot = new StackPane();

  /** 当前工具统计文本。 */
  private String statsText = "";

  /** 总行单行行高缓存（随字体变化重算）。 */
  private double summaryLineHeight = -1;

  /** 上次计算行高时使用的字体。 */
  private javafx.scene.text.Font summaryLineHeightFont;

  /** 已写入总行的固定高度；只在字体 / 内边距变化导致预留高度变化时重设，避免每个分片重复写入。 */
  private double appliedSummaryHeight = -1;

  /** 总行多行文本裁剪矩形：内容超出固定预留高度时裁掉，避免溢出影响相邻行。 */
  private final javafx.scene.shape.Rectangle summaryClip = new javafx.scene.shape.Rectangle();

  /** 是否有运行中 / 排队中的工具；有工具时统计优先于思考。 */
  private boolean toolsActive;

  /** 当前是否处于思考态。 */
  private boolean thinking;

  /** 当前思考原文（规范化后完整文本；滚动视口展示用）。 */
  private String thinkingDisplay = "";

  /** 思考文本的单行短预览（按钮文本与无障碍文本用）。 */
  private String thinkingPreview = "";

  /** 上次已写入的视口几何；避免每个分片重复设置相同宽高和 requestLayout。 */
  private double appliedGeometryWidth = -1;
  private double appliedGeometryHeight = -1;

  /** 思考态三行滚动视口。 */
  private final ToolThinkingViewport thinkingViewport = new ToolThinkingViewport();

  /** 思考态总行内容：图标槽 + 滚动视口，仅在思考态作为按钮 graphic。 */
  private final HBox thinkingRow = new HBox(6);

  /** 当前是否挂载思考态 graphic。 */
  private boolean thinkingGraphicActive;

  /** 当前组内子项展开状态按首次出现的序号保存，目标/标题变化不重置。 */
  private final Map<Integer, Boolean> expandedRows = new LinkedHashMap<>();

  /** 已创建的子行，按序号与 {@link #renderedTools} 对齐，用于只重建变化的行。 */
  private final java.util.List<FStatusRow> rowViews = new java.util.ArrayList<>();

  /** 每个已创建行当前的展示模型；与 {@link #rowViews} 一一对应。 */
  private final java.util.List<ToolActivity> renderedTools = new java.util.ArrayList<>();

  /** 最近一次快照；收起时不建行，展开时再按它补建。 */
  private java.util.List<ToolActivity> lastTools = java.util.List.of();

  /** 收起期间快照已变化，展开时需要重建子行。 */
  private boolean rowsDirty;

  /** 总组是否展开，增量更新不修改它。 */
  private boolean expanded;

  /** 新建默认收起的工具组。 */
  public ToolGroupView() {
    getStyleClass().add("fx-tool-group");
    summary.getStyleClass().addAll("fx-tool-summary", "f-tool-summary");
    chevron.setContent("M0 0 L4 4 L0 8");
    chevron.setFill(javafx.scene.paint.Color.TRANSPARENT);
    chevron.setStrokeWidth(1.2);
    chevron.getStyleClass().addAll("fx-tool-summary-icon", "fx-tool-summary-chevron");
    sparkles.getStyleClass().add("fx-tool-summary-sparkles");
    sparkles.setVisible(false);
    sparkles.setManaged(false);
    iconSlot.setMinSize(14, 14);
    iconSlot.setPrefSize(14, 14);
    iconSlot.setMaxSize(14, 14);
    iconSlot.getChildren().addAll(chevron, sparkles);
    summary.setGraphic(iconSlot);
    summary.setWrapText(false);
    summary.setTextOverrun(OverrunStyle.ELLIPSIS);
    summary.setAlignment(Pos.CENTER_LEFT);
    summary.setMaxWidth(Double.MAX_VALUE);
    summaryClip.widthProperty().bind(summary.widthProperty());
    summaryClip.heightProperty().bind(summary.heightProperty());
    summary.setClip(summaryClip);
    summary.setOnAction(event -> setExpanded(!expanded));
    rows.getStyleClass().add("fx-tool-rows");
    thinkingRow.getStyleClass().add("fx-tool-summary-thinking-row");
    thinkingRow.setAlignment(Pos.TOP_LEFT);
    thinkingRow.setMinWidth(0);
    thinkingRow.setMaxWidth(Double.MAX_VALUE);
    thinkingViewport.textNode().fontProperty().bind(summary.fontProperty());
    thinkingViewport.textNode().textFillProperty().bind(summary.textFillProperty());
    HBox.setHgrow(thinkingViewport, Priority.ALWAYS);
    summary.widthProperty().addListener((obs, oldWidth, newWidth) -> syncThinkingGeometry());
    summary.heightProperty().addListener((obs, oldHeight, newHeight) -> syncThinkingGeometry());
    summaryShimmer = new FTextShimmer(summary);
    summaryPulse = new FPulse(summary);
    getChildren().addAll(summary, rows);
    applySummaryHeight(reservedSummaryHeight(SUMMARY_RESERVED_LINES));
    summary.fontProperty().addListener((obs, oldFont, newFont) -> {
      applySummaryHeight(reservedSummaryHeight(SUMMARY_RESERVED_LINES));
      syncThinkingGeometry();
    });
    setExpanded(false);
  }

  /**
   * 更新快照：保留总组展开状态，子行按调用次序保留。
   *
   * <p>总组收起时只更新汇总与统计，不创建子行；展开后按最新快照补建，
   * 后续只替换内容变化的行，未变化的行保留节点与展开状态。</p>
   *
   * @param tools 当前组工具（顺序稳定）
   */
  public void update(List<ToolActivity> tools) {
    lastTools = tools == null ? List.of() : List.copyOf(tools);
    statsText = normalize(ToolSummary.text(lastTools));
    toolsActive = lastTools.stream().anyMatch(tool ->
        tool.state() == ToolState.RUNNING || tool.state() == ToolState.QUEUED);
    refreshSummary();
    rowsDirty = true;
    if (expanded) {
      rebuildRows();
    }
  }

  /** 按最新快照增量刷新子行：未变化的行不动，新增行追加，多余行移除。 */
  private void rebuildRows() {
    rowsDirty = false;
    for (int index = 0; index < lastTools.size(); index++) {
      ToolActivity tool = lastTools.get(index);
      if (index < rowViews.size() && sameRow(renderedTools.get(index), tool)) {
        continue;
      }
      FStatusRow row = buildRow(tool, index);
      if (index < rowViews.size()) {
        rowViews.set(index, row);
        renderedTools.set(index, tool);
        rows.getChildren().set(index, row);
      } else {
        rowViews.add(row);
        renderedTools.add(tool);
        rows.getChildren().add(row);
      }
    }
    while (rowViews.size() > lastTools.size()) {
      int last = rowViews.size() - 1;
      rowViews.remove(last);
      renderedTools.remove(last);
      rows.getChildren().remove(last);
    }
  }

  /**
   * 创建一行；仅在内容确实变化时调用。
   *
   * @param tool  工具活动
   * @param index 序号（用于恢复子项展开状态）
   * @return 行
   */
  private FStatusRow buildRow(ToolActivity tool, int index) {
    FStatusRow row = FStatusRow.of(tool.displayName()).argument(tool.target())
        .hint(tool.command()).compact().arrowSlot(true);
    row.getStyleClass().add("fx-tool-row");
    // 运行中扫光，排队 / 等待审批呼吸；完成与失败保持静止。
    row.shimmer(tool.state() == ToolState.RUNNING);
    row.pulse(tool.state() == ToolState.QUEUED || tool.state() == ToolState.WAITING_APPROVAL);
    List<Node> tail = new java.util.ArrayList<>();
    if (tool.kind() == ToolKind.SUBAGENT && tool.state() == ToolState.RUNNING) {
      tail.add(subagentLoader());
    }
    Node badge = stateBadge(tool);
    if (badge != null) {
      tail.add(badge);
    }
    if (tool.hasLineStats()) {
      tail.add(diffStats(tool.additions(), tool.deletions()));
    }
    String duration = rowDuration(tool);
    if (!duration.isEmpty()) {
      tail.add(durationLabel(duration));
    }
    if (!tail.isEmpty()) {
      HBox meta = new HBox(6);
      meta.getStyleClass().add("fx-tool-row-meta");
      meta.setAlignment(Pos.CENTER_RIGHT);
      meta.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
      meta.getChildren().addAll(tail);
      row.trailing(meta);
    }
    if (!tool.detailLines().isEmpty()) {
      row.detail(String.join("\n", tool.detailLines()));
      // detail 自身边框与上方工具行之间必须有真实外间距。
      VBox.setMargin(row.detailContainer(), new Insets(8, 0, 10, 0));
      row.setExpanded(expandedRows.getOrDefault(index, false));
    }
    row.onExpanded(value -> expandedRows.put(index, value));
    return row;
  }

  /** 分项失败 / 取消状态词：失败用危险色，取消用中性色；完成与运行中不额外加词。 */
  private static Node stateBadge(ToolActivity tool) {
    if (tool.state() != ToolState.FAILED && tool.state() != ToolState.CANCELLED) {
      return null;
    }
    Label label = new Label(com.fablecode.i18n.I18n.get(tool.state().defaultStatusKey()));
    label.getStyleClass().addAll("f-status-row-state",
        tool.state() == ToolState.FAILED ? "f-status-row-state-fail" : "f-status-row-state-idle",
        FTextSelection.IGNORE_CLASS);
    label.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
    return label;
  }

  /** 分项耗时：命令 / 子代理或 ≥1 秒的操作显示；编辑行的增删统计优先，不再重复耗时。 */
  private static String rowDuration(ToolActivity tool) {
    String duration = tool.duration();
    if (duration == null || duration.isBlank() || tool.hasLineStats()) {
      return "";
    }
    if (tool.kind() == ToolKind.COMMAND || tool.kind() == ToolKind.SUBAGENT) {
      return duration;
    }
    return durationSeconds(duration) >= 1.0 ? duration : "";
  }

  /** 简短耗时文本（如 {@code 1.2s}）转秒数；无法解析时按 0 处理。 */
  private static double durationSeconds(String duration) {
    String value = duration.strip();
    if (value.endsWith("s") || value.endsWith("S")) {
      try {
        return Double.parseDouble(value.substring(0, value.length() - 1));
      } catch (NumberFormatException ignored) {
        return 0;
      }
    }
    return 0;
  }

  /** 行尾耗时标签：等宽次要文字，不参与选区。 */
  private static Node durationLabel(String duration) {
    Label label = new Label(duration);
    label.getStyleClass().addAll("f-status-row-duration", FTextSelection.IGNORE_CLASS);
    label.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
    return label;
  }

  /** 行尾增删行统计：绿色 +N、红色 -N，整块不进入文字选区。 */
  private static Node diffStats(int additions, int deletions) {
    Label add = new Label("+" + additions);
    add.getStyleClass().addAll("fx-tool-diff-add", FTextSelection.IGNORE_CLASS);
    Label del = new Label("-" + deletions);
    del.getStyleClass().addAll("fx-tool-diff-del", FTextSelection.IGNORE_CLASS);
    HBox box = new HBox(4, add, del);
    box.getStyleClass().addAll("fx-tool-diff-stats", FTextSelection.IGNORE_CLASS);
    box.setAlignment(Pos.CENTER_RIGHT);
    return box;
  }

  /** 两行展示内容是否完全一致；一致就不重建节点，保住滚动与选区。 */
  private static boolean sameRow(ToolActivity previous, ToolActivity current) {
    return previous.displayName().equals(current.displayName())
        && previous.target().equals(current.target())
        && previous.command().equals(current.command())
        && previous.kind() == current.kind()
        && previous.state() == current.state()
        && previous.duration().equals(current.duration())
        && previous.additions() == current.additions()
        && previous.deletions() == current.deletions()
        && previous.detailLines().equals(current.detailLines());
  }

  /**
   * 进入思考态：总行显示推理文本尾部，箭头切换为 sparkles。
   *
   * <p>工具运行 / 排队时仍优先显示工具统计；思考文本只影响“没有工具在跑”的间隙。</p>
   *
   * @param text 当前推理全文；空串表示退出思考态
   */
  public void setThinking(String text) {
    String value = normalizeThinking(text);
    if (value.isBlank()) {
      clearThinking();
      return;
    }
    if (thinking && value.equals(thinkingDisplay)) {
      return;
    }
    // 保留当前推理段完整文本：不再从头部截断，避免每帧改变 Label 换行起点导致重排和错位。
    thinkingDisplay = value;
    thinkingPreview = singleLinePreview(value, THINKING_PREVIEW_CHARS);
    thinking = true;
    refreshSummary();
  }

  /** 退出思考态，总行回到工具统计，图标恢复为箭头。 */
  public void clearThinking() {
    if (!thinking && thinkingDisplay.isBlank()) {
      return;
    }
    thinking = false;
    thinkingDisplay = "";
    thinkingPreview = "";
    refreshSummary();
  }

  /**
   * 是否处于思考态（验收与回归用）。
   *
   * @return true 表示总行正在展示推理文本
   */
  public boolean isThinking() {
    return thinking;
  }

  /**
   * 总行扫光是否在跑（验收用）。
   *
   * @return true 表示正在播放
   */
  public boolean isShimmering() {
    return summaryShimmer.isRunning();
  }

  /**
   * 总行呼吸是否在跑（验收用）。
   *
   * @return true 表示正在播放
   */
  public boolean isPulsing() {
    return summaryPulse.isRunning();
  }

  /**
   * 设置总行固定高度；值未变化时直接跳过，避免内容流每个分片重复触发样式 / 布局。
   *
   * <p>总行高度只由 Java 管理：`.f-tool-summary` 不再声明 `-fx-min/pref/max-height`，
   * 否则作者样式表会静默覆盖 setter，真实界面里固定高度失效并导致底部跟随时页面抖动。</p>
   *
   * @param height 逻辑像素高度
   */
  private void applySummaryHeight(double height) {
    if (appliedSummaryHeight > 0 && Math.abs(appliedSummaryHeight - height) < 0.01) {
      return;
    }
    appliedSummaryHeight = height;
    summary.setMinHeight(height);
    summary.setPrefHeight(height);
    summary.setMaxHeight(height);
  }

  /** 按“工具运行优先、其次思考、最后统计”的规则刷新总行。 */
  private void refreshSummary() {
    boolean showThinking = thinking && !thinkingDisplay.isBlank() && !toolsActive;
    // 高度始终预留 3 行，思考 / 工具 / 完成状态切换不改变总行高度，避免贴底跟随时整页跳动；
    // 普通活动摘要只渲染单行文本，超出省略。
    applySummaryHeight(reservedSummaryHeight(SUMMARY_RESERVED_LINES));
    String text = showThinking ? thinkingDisplay : statsText;
    summary.setAccessibleText(showThinking ? thinkingPreview : text);
    if (showThinking) {
      showThinkingSummary(text);
    } else {
      showStatsSummary(text);
    }
    chevron.setVisible(!showThinking);
    chevron.setManaged(!showThinking);
    sparkles.setVisible(showThinking);
    sparkles.setManaged(showThinking);

    // 运行中扫光；思考 / 排队 / 等待脉冲；失败保持静止。
    boolean running = lastTools.stream().anyMatch(tool -> tool.state() == ToolState.RUNNING);
    boolean waiting = lastTools.stream().anyMatch(tool ->
        tool.state() == ToolState.QUEUED || tool.state() == ToolState.WAITING_APPROVAL);
    summaryShimmer.setActive(running);
    summaryPulse.setActive(!running && (showThinking || waiting));
  }

  /** 思考态：把图标槽与三行滚动视口挂到总行按钮上，并同步文本。 */
  private void showThinkingSummary(String text) {
    if (!thinkingGraphicActive) {
      summary.setGraphic(null);
      thinkingRow.getChildren().setAll(iconSlot, thinkingViewport);
      summary.setGraphic(thinkingRow);
      summary.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
      thinkingGraphicActive = true;
    }
    // 按钮自身文本使用单行短预览（无障碍 / 旧断言兼容），不再每帧写入完整长文本；
    // 滚动视口保留推理原文的分段换行。
    summary.setText(thinkingPreview);
    thinkingViewport.setText(text);
    syncThinkingGeometry();
  }

  /** 普通活动摘要：单行显示，换行折叠为空格，超宽由按钮省略号截断。 */
  private void showStatsSummary(String text) {
    if (thinkingGraphicActive) {
      thinkingViewport.clear();
      thinkingRow.getChildren().clear();
      summary.setGraphic(null);
      summary.setGraphic(iconSlot);
      summary.setContentDisplay(ContentDisplay.LEFT);
      thinkingGraphicActive = false;
    }
    summary.setText(text == null ? "" : text.replaceAll("\\s+", " ").trim());
  }

  /**
   * 思考态视口对齐总行按钮的可用内容宽高；高度固定为整三行字高（不含预留高度里用于
   * 视觉余量的额外像素），避免视口高度不是行高整数倍时顶部露出上一行的一小条下沿。
   * 尺寸未变时不重复触发布局。
   */
  private void syncThinkingGeometry() {
    if (!thinkingGraphicActive) {
      return;
    }
    javafx.geometry.Insets insets = summary.getInsets();
    double contentWidth = summary.getWidth() - insets.getLeft() - insets.getRight();
    double contentHeight = summary.getHeight() - insets.getTop() - insets.getBottom();
    if (contentWidth > 0 && Math.abs(contentWidth - appliedGeometryWidth) > 0.5) {
      appliedGeometryWidth = contentWidth;
      thinkingRow.setPrefWidth(contentWidth);
    }
    if (contentHeight > 0) {
      double viewportHeight = summaryLineHeight > 0
          ? Math.min(contentHeight, summaryLineHeight * SUMMARY_RESERVED_LINES)
          : contentHeight;
      if (Math.abs(viewportHeight - appliedGeometryHeight) > 0.5) {
        appliedGeometryHeight = viewportHeight;
        thinkingRow.setMinHeight(viewportHeight);
        thinkingRow.setPrefHeight(viewportHeight);
        thinkingRow.setMaxHeight(viewportHeight);
        thinkingViewport.setMinHeight(viewportHeight);
        thinkingViewport.setPrefHeight(viewportHeight);
        thinkingViewport.setMaxHeight(viewportHeight);
        thinkingViewport.requestLayout();
      }
    }
  }

  /**
   * 总行固定预留高度：按当前字体行高预留 {@link #SUMMARY_RESERVED_LINES} 行 + 内边距。
   *
   * <p>普通摘要、运行中工具文本、思考文本共用同一高度：普通摘要严格单行并由省略号截断，
   * 思考文本在三行滚动视口内展示；任何内容变化都不改变总行高度。</p>
   *
   * @return 逻辑像素高度
   */
  private double reservedSummaryHeight(int lines) {
    javafx.scene.text.Font font = summary.getFont() == null
        ? javafx.scene.text.Font.getDefault() : summary.getFont();
    if (summaryLineHeight <= 0 || !font.equals(summaryLineHeightFont)) {
      javafx.scene.text.Text probe = new javafx.scene.text.Text("Xg");
      probe.setFont(font);
      summaryLineHeight = Math.ceil(probe.getLayoutBounds().getHeight());
      summaryLineHeightFont = font;
    }
    javafx.geometry.Insets insets = summary.getInsets();
    double verticalPadding = Math.max(6, insets.getTop() + insets.getBottom());
    return Math.max(MIN_SUMMARY_HEIGHT,
        Math.ceil(summaryLineHeight * lines + verticalPadding + 2));
  }

  /** 把换行 / 制表符折成单行，避免普通活动摘要被显式换行撑高。 */
  private static String normalize(String text) {
    return text == null ? "" : text.replaceAll("\\s+", " ").trim();
  }

  /**
   * 思考原文归一化：保留段落换行（滚动视口会按宽度换行展示），统一换行符、折叠行内空白、
   * 去掉首尾空行。单趟字符扫描，不再每帧 split + 正则。
   */
  private static String normalizeThinking(String text) {
    if (text == null) {
      return "";
    }
    StringBuilder out = new StringBuilder(text.length());
    boolean pendingSpace = false;
    boolean lineStart = true;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c == '\r') {
        if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
          i++;
        }
        c = '\n';
      }
      if (c == '\n') {
        out.append('\n');
        pendingSpace = false;
        lineStart = true;
        continue;
      }
      if (c == ' ' || c == '\t' || c == '\f') {
        if (!lineStart) {
          pendingSpace = true;
        }
        continue;
      }
      if (pendingSpace) {
        out.append(' ');
        pendingSpace = false;
      }
      out.append(c);
      lineStart = false;
    }
    int start = 0;
    int end = out.length();
    while (start < end && out.charAt(start) == '\n') {
      start++;
    }
    while (end > start && out.charAt(end - 1) == '\n') {
      end--;
    }
    return out.substring(start, end);
  }

  /**
   * 生成思考文本的单行短预览：折叠空白、去掉首尾空白，最多保留 {@code max} 个字符，
   * 避免按钮 / 无障碍文本每帧处理完整长思考。
   */
  private static String singleLinePreview(String text, int max) {
    if (text == null || max <= 0) {
      return "";
    }
    StringBuilder out = new StringBuilder(Math.min(text.length(), max));
    boolean pendingSpace = false;
    for (int i = 0; i < text.length() && out.length() < max; i++) {
      char c = text.charAt(i);
      if (Character.isWhitespace(c)) {
        pendingSpace = !out.isEmpty();
        continue;
      }
      if (pendingSpace) {
        if (out.length() + 1 >= max) {
          break;
        }
        out.append(' ');
        pendingSpace = false;
      }
      out.append(c);
    }
    if (!out.isEmpty() && Character.isHighSurrogate(out.charAt(out.length() - 1))) {
      out.setLength(out.length() - 1);
    }
    return out.toString();
  }

  /** 子代理加载动效仅在总组展开且节点挂载时运行；移除子行时自动停表。 */
  private Node subagentLoader() {
    Node icon = LucideIcon.create(LucideIcon.Glyph.LOADER, 12, "fx-tool-loader");
    RotateTransition spin = new RotateTransition(Duration.millis(900), icon);
    spin.setByAngle(360);
    spin.setCycleCount(RotateTransition.INDEFINITE);
    spin.setInterpolator(Interpolator.LINEAR);
    Runnable update = () -> {
      if (rows.isVisible() && icon.getScene() != null) {
        spin.play();
      } else {
        spin.stop();
      }
    };
    javafx.beans.value.ChangeListener<Boolean> listener = (obs, oldValue, newValue) -> update.run();
    rows.visibleProperty().addListener(listener);
    icon.sceneProperty().addListener((obs, oldScene, newScene) -> {
      if (newScene == null) {
        rows.visibleProperty().removeListener(listener);
      }
      update.run();
    });
    return icon;
  }

  /** 设置总组展开状态；不会重置组内详情。 */
  public void setExpanded(boolean value) {
    expanded = value;
    rows.setVisible(value);
    rows.setManaged(value);
    chevron.setRotate(value ? 90 : 0);
    summary.setAccessibleHelp(com.fablecode.i18n.I18n.get(value
        ? com.fablecode.i18n.I18nKeys.UI_TOOLS_COLLAPSE : com.fablecode.i18n.I18nKeys.UI_TOOLS_EXPAND));
    if (value && rowsDirty) {
      rebuildRows();
    }
  }

  /** 是否展开（用于验收及调用方恢复状态）。 */
  public boolean isExpanded() {
    return expanded;
  }

  /** 已创建的子行数；收起时为 0（回归用）。 */
  int rowCount() {
    return rowViews.size();
  }

  /** 指定序号的子行（回归用）。 */
  javafx.scene.Node rowAt(int index) {
    return rowViews.get(index);
  }

  /** 思考态滚动视口（测试钩子）。 */
  ToolThinkingViewport thinkingViewport() {
    return thinkingViewport;
  }
}
