package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogSystem;
import com.fablecode.runtime.AppPaths;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.LogEntry;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.components.PopoverItem;
import com.fableui.ui.layout.FFlex;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.TreeSet;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.animation.PauseTransition;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Workbench 的 Logs 抽屉：过滤条、日志行、实时增量节流与跟底。
 *
 * <p>
 * 抽屉收起时不接收实时增量：环形缓冲仍保留全文，打开时按快照整表重建；打开期间每 100ms
 * 合并一批，最多保留 200 行。预览场景吃固定 fixture，不接实时日志。
 * </p>
 */
final class WorkbenchLogsView {

  /** 日志抽屉最多保留的行数上限（防御性封顶，避免极端配置卡住界面）。 */
  private static final int LOG_UI_ROWS_MAX = 2000;

  /** 配置缺失时的日志抽屉行数回退值。 */
  private static final int LOG_UI_ROWS_FALLBACK = 200;

  /** 实时日志待处理队列上限；超出时只丢弃实时刷新，不影响环形缓冲与落盘。 */
  private static final int LOG_UI_QUEUE_MAX = 4096;

  /** 日志 UI 刷新最小间隔：恢复会话回放时把上千条日志合并成每 100ms 一次。 */
  private static final long LOG_UI_INTERVAL_NANOS = 100_000_000L;

  /** 日志时间 / 级别固定列；通道按内容宽度，消息起点不强行对齐。 */
  private static final double LOG_TIME_WIDTH = 82;
  private static final double LOG_LEVEL_WIDTH = 44;

  /** 预览模式判定；预览场景不接实时日志。 */
  private final BooleanSupplier previewMode;

  /** 打开日志目录的动作；测试可替换，避免真的拉起文件管理器。 */
  private Consumer<String> directoryOpener = FileActions::reveal;

  /** 导出诊断包的动作；由 Workbench 提供保存对话框，测试可替换。 */
  private Runnable diagnosticsExporter = () -> {
  };

  /** 日志行容器。 */
  private VBox logRows;

  /** 日志滚动容器。 */
  private FScrollPane logScroll;

  /** 日志正文选区：跨行拖选、Ctrl+C 复制、右键菜单；行是动态增删的，由它自己重收集。 */
  private FTextSelection selection;

  /** 应用层键位（复制 / 取消）；抽屉还没建时先存着，建好后补上。 */
  private FTextSelection.KeyMatcher keyMatcher;

  /** 日志计数标签。 */
  private Label logCount;

  /** Logs 的 Follow 图标按钮；上滚自动关闭时同步取消高亮。 */
  private FButton logFollowButton;

  /** Logs 级别过滤触发器（空串表示全部）。 */
  private FButton logLevelButton;

  /** Logs 通道过滤触发器（空串表示全部）。 */
  private FButton logChannelButton;

  /** Logs 过滤无匹配时的提示行。 */
  private Label logEmpty;

  /** Logs 当前级别过滤值（空串表示全部）。 */
  private String logLevelFilter = "";

  /** Logs 当前通道过滤值（空串表示全部）。 */
  private String logChannelFilter = "";

  /** Logs 是否自动跟随底部；Follow 是手动开关，不随滚动自动关闭。 */
  private boolean logFollowing = true;

  /** 清空 Logs 后使已排队的旧 UI 回调失效。 */
  private long logEpoch;

  /** 日志监听器已注册。 */
  private boolean listenerBound;

  /** 稳定的日志监听器引用，便于注销。 */
  private final com.fablecode.logging.LogListener logListener = this::onLogEvent;

  /** 日志实时增量队列（有界，满了丢弃最早的实时刷新，环形缓冲仍保留全文）；FX 线程按批合并。 */
  private final Queue<LogEvent> pendingLogEvents =
      new ArrayBlockingQueue<>(LOG_UI_QUEUE_MAX);

  /** 是否已经排了一次日志合并任务，避免每条日志各排一个 FX 任务。 */
  private final AtomicBoolean logDrainScheduled = new AtomicBoolean();

  /** 日志抽屉是否可见；仅 FX 线程写，日志线程只读，抽屉关闭时实时日志不进 UI。 */
  private volatile boolean logUiVisible;

  /** 上次把实时日志刷进抽屉的时间（纳秒）。 */
  private long lastLogUiNanos;

  /** 是否已排队一次节流窗口结束后的刷新。 */
  private boolean logDrainDelayed;

  /** 工作台已关闭：不再接收增量。 */
  private boolean closed;

  /**
   * 构造。
   *
   * @param previewMode 预览模式判定
   */
  WorkbenchLogsView(BooleanSupplier previewMode) {
    this.previewMode = previewMode == null ? () -> false : previewMode;
  }

  /**
   * 建 Logs 抽屉（过滤条 + 行列表）。
   *
   * @param logs 初始日志行
   * @return 抽屉节点
   */
  Node build(List<LogEntry> logs) {
    VBox pane = new VBox();
    pane.getStyleClass().addAll("fx-drawer-pane", "fx-log-pane");

    FButton level = logFilterButton(I18n.get(I18nKeys.UI_LOG_LEVEL_ALL), "fx-log-level-filter");
    FPopover levelPopover = new FPopover().group("log-filters");
    levelPopover.onBeforeShow(() -> rebuildLogLevelMenu(levelPopover));
    levelPopover.attach(level, FPopover.Placement.BELOW);
    FButton channel = logFilterButton(I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL),
        "fx-log-channel-filter");
    FPopover channelPopover = new FPopover().group("log-filters");
    channelPopover.onBeforeShow(() -> rebuildLogChannelMenu(channelPopover));
    channelPopover.attach(channel, FPopover.Placement.BELOW);
    FButton follow = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.ARROW_DOWN, "fx-log-follow-icon"));
    follow.getStyleClass().add("fx-log-follow-button");
    follow.tooltip(I18n.get(I18nKeys.UI_LOG_FOLLOW));
    follow.setAccessibleText(I18n.get(I18nKeys.UI_LOG_FOLLOW));
    follow.setActive(logFollowing);
    follow.setOnAction(event -> {
      setLogFollowing(!logFollowing);
      if (logFollowing) {
        scrollToLogsEnd();
      }
    });
    Region spacer = FFlex.spacer();
    Label count = new Label(I18n.get(I18nKeys.UI_LOG_BUFFER, logs.size()));
    count.getStyleClass().add("fx-log-count");
    FButton clear = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.TRASH, "fx-log-tool-icon"));
    clear.tooltip(I18n.get(I18nKeys.UI_LOG_CLEAR));
    clear.setOnAction(event -> {
      logEpoch++;
      if (selection != null) {
        selection.clear();
      }
      if (logRows != null) {
        logRows.getChildren().clear();
      }
      LogSystem.clearBuffer();
      applyLogFilter();
    });
    FButton open = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.EXTERNAL, "fx-log-tool-icon"));
    open.getStyleClass().add("fx-log-open-button");
    open.tooltip(I18n.get(I18nKeys.UI_LOG_OPEN_DIR));
    open.setOnAction(event -> revealLogDirectory());
    open.setDisable(!FileActions.canReveal());
    FButton export = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.DOWNLOAD, "fx-log-tool-icon"));
    export.getStyleClass().add("fx-log-export-button");
    export.tooltip(I18n.get(I18nKeys.UI_LOG_EXPORT));
    export.setAccessibleText(I18n.get(I18nKeys.UI_LOG_EXPORT));
    export.setDisable(previewMode.getAsBoolean());
    export.setOnAction(event -> diagnosticsExporter.run());

    FFlex tools = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    tools.add(level, channel, spacer, count, follow, clear, open, export);
    tools.getStyleClass().add("fx-log-tools");

    Label empty = new Label();
    empty.getStyleClass().add("fx-drawer-empty");
    empty.setVisible(false);
    empty.setManaged(false);
    pane.getChildren().addAll(tools, empty);

    VBox rows = new VBox();
    rows.getStyleClass().add("fx-log-rows");
    for (LogEntry entry : logs) {
      rows.getChildren().add(logRow(entry));
    }
    FScrollPane scroll = FScrollPane.of(rows).fitToWidth(true).verticalOnly();
    VBox.setVgrow(scroll, Priority.ALWAYS);
    pane.getChildren().add(scroll);
    logRows = rows;
    logScroll = scroll;
    // 日志正文可选：时间 / 级别 / 通道 / 消息都是文本，拖选后按视觉行拼接成一整条日志，
    // 复制到剪贴板即可直接贴进 issue。行会随时增删，选区自己会在下一次拖动 / 滚动前重收集。
    rows.setCursor(Cursor.TEXT);
    selection = FTextSelection.install(rows)
        .autoScroll(scroll)
        .copyLabel(I18n.get(I18nKeys.CONVERSATION_SELECTION_COPY));
    if (keyMatcher != null) {
      selection.keyMatcher(keyMatcher);
    }
    logCount = count;
    logFollowButton = follow;
    logLevelButton = level;
    logChannelButton = channel;
    logEmpty = empty;
    applyLogFilter();
    // Follow 默认开启：先直接置底，再在布局完成后补一次，避免首次打开停在顶部。
    scroll.setVvalue(1.0);
    scrollToLogsEnd();
    return pane;
  }

  /**
   * 绑定日志环形缓冲的实时增量；回调线程只做事件转发，节点更新回到 JavaFX 线程。
   */
  void bindStream() {
    if (listenerBound) {
      return;
    }
    LogSystem.addListener(logListener);
    listenerBound = true;
  }

  /**
   * 收到一条实时日志：只在 Logs 抽屉可见时入队，由 FX 线程按批合并。
   *
   * @param event 日志事件
   */
  void accept(LogEvent event) {
    onLogEvent(event);
  }

  /**
   * Logs 抽屉当前是否接收实时日志。
   *
   * @return true 表示会实时刷新
   */
  boolean live() {
    return logUiVisible;
  }

  /**
   * 已排队但尚未刷进抽屉的实时日志条数。
   *
   * @return 条数
   */
  int pendingEvents() {
    return pendingLogEvents.size();
  }

  /**
   * 同步「Logs 抽屉是否可见」：可见时按环形缓冲整表重建，隐藏时丢弃实时增量。
   *
   * @param visible 是否可见
   */
  void setVisible(boolean visible) {
    if (visible == logUiVisible) {
      return;
    }
    logUiVisible = visible;
    if (visible) {
      refreshLogRows();
    } else {
      pendingLogEvents.clear();
    }
  }

  /**
   * 当前是否跟随底部。
   *
   * @return true 表示 Follow 打开
   */
  boolean following() {
    return logFollowing;
  }

  /** 日志行数（不含选区高亮层等辅助节点）。 */
  private int logRowCount() {
    int count = 0;
    for (Node node : logRows.getChildren()) {
      if (node.getUserData() instanceof LogEntry) {
        count++;
      }
    }
    return count;
  }

  /** 删掉最老的一行日志；没有日志行时返回 false。 */
  private boolean removeOldestLogRow() {
    for (Node node : logRows.getChildren()) {
      if (node.getUserData() instanceof LogEntry) {
        logRows.getChildren().remove(node);
        return true;
      }
    }
    return false;
  }

  /** 将 Logs 视图跟随到末尾（{@link #scrollToLogsEnd()}）。 */
  void scrollToEnd() {
    scrollToLogsEnd();
  }

  /** 工作台关闭：注销监听并停止接收增量。 */
  void close() {
    closed = true;
    if (listenerBound) {
      LogSystem.removeListener(logListener);
      listenerBound = false;
    }
    pendingLogEvents.clear();
  }

  /**
   * 替换打开日志目录的动作（测试 / 预览可注入，避免真的拉起文件管理器）。
   *
   * @param handler 接收目录路径的回调；{@code null} 恢复默认
   */
  void setDirectoryOpener(Consumer<String> handler) {
    directoryOpener = handler == null ? FileActions::reveal : handler;
  }

  /**
   * 注入导出诊断包的动作（测试可替换，避免真的弹保存对话框）。
   *
   * @param handler 导出回调
   */
  void setDiagnosticsExporter(Runnable handler) {
    diagnosticsExporter = handler == null ? () -> {
    } : handler;
  }

  /**
   * 设置选区键位（复制 / 取消）；由应用层把 {@code key_set.json} 的绑定接进来。
   *
   * @param matcher 键位匹配回调
   */
  void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
    keyMatcher = matcher;
    if (selection != null) {
      selection.keyMatcher(matcher);
    }
  }

  /** 选区控制器（回归用）；抽屉还没建时为 {@code null}。 */
  FTextSelection textSelection() {
    return selection;
  }

  /** 打开当前日志目录；预览场景使用 fixture 路径。 */
  private void revealLogDirectory() {
    directoryOpener.accept(previewMode.getAsBoolean()
        ? PreviewFixtures.logDirectory() : AppPaths.logsDirectory().toString());
  }

  /**
   * 生产路径：内存环形缓冲里的真实日志行。
   *
   * @return 最近若干条（受 uiBufferLines 控制，封顶 2000）
   */
  static List<LogEntry> realLogs() {
    return LogModelMapper.rows(LogSystem.ringBuffer().snapshot(), uiLogRows());
  }

  /**
   * 日志抽屉显示行数：与设置里的 uiBufferLines 一致，并做界面安全封顶。
   *
   * @return 行数
   */
  static int uiLogRows() {
    try {
      int configured = SettingsRuntime.current().logging().uiBufferLines();
      return Math.max(100, Math.min(LOG_UI_ROWS_MAX, configured));
    } catch (RuntimeException unavailable) {
      return Math.min(LOG_UI_ROWS_MAX, LOG_UI_ROWS_FALLBACK);
    }
  }

  /**
   * 日志工具条状态后缀：队列丢弃数与磁盘降级提示。
   *
   * @return 追加文本（无异常时为空串）
   */
  private String logStatusSuffix() {
    if (previewMode.getAsBoolean()) {
      return "";
    }
    StringBuilder suffix = new StringBuilder();
    long dropped = LogSystem.droppedCount();
    if (dropped > 0) {
      suffix.append(" · ").append(I18n.get(I18nKeys.UI_LOG_DROPPED, dropped));
    }
    if (LogSystem.isInitialized() && !LogSystem.isWritable()) {
      suffix.append(" · ").append(I18n.get(I18nKeys.UI_LOG_DEGRADED));
    }
    return suffix.toString();
  }

  /**
   * 日志过滤器触发器：文字 + 右侧 chevron，点开 FPopover。
   */
  private FButton logFilterButton(String text, String styleClass) {
    FButton button = FButton.of(text, FButton.Variant.DEFAULT)
        .icon(FIcon.of(LucideIcon.Glyph.CHEVRON_DOWN, "fx-log-filter-icon"));
    button.setContentDisplay(javafx.scene.control.ContentDisplay.RIGHT);
    button.getStyleClass().addAll("fx-log-filter", styleClass);
    return button;
  }

  /** 展开前重建级别选项，保证勾选态与当前过滤值一致。 */
  private void rebuildLogLevelMenu(FPopover popover) {
    popover.clear();
    popover.width(Math.max(180, logLevelButton == null ? 0 : logLevelButton.getWidth()));
    addLogFilterItem(popover, I18n.get(I18nKeys.UI_LOG_LEVEL_ALL), "", logLevelFilter,
        this::setLogLevelFilter);
    for (String level : List.of("INFO", "WARN", "ERROR", "DEBUG")) {
      addLogFilterItem(popover, level, level, logLevelFilter, this::setLogLevelFilter);
    }
  }

  /** 展开前重建通道选项；基础通道来自 LogChannel，预览 fixture 的额外通道按行补充。 */
  private void rebuildLogChannelMenu(FPopover popover) {
    popover.clear();
    popover.width(Math.max(180, logChannelButton == null ? 0 : logChannelButton.getWidth()));
    addLogFilterItem(popover, I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL), "", logChannelFilter,
        this::setLogChannelFilter);
    for (String channel : logChannels()) {
      addLogFilterItem(popover, logChannelLabel(channel), channel, logChannelFilter,
          this::setLogChannelFilter);
    }
  }

  /** 添加一条带勾选态的过滤项。 */
  private void addLogFilterItem(FPopover popover, String label, String value, String selected,
                                java.util.function.Consumer<String> apply) {
    PopoverItem item = new PopoverItem(label);
    item.checked(value.equals(selected));
    item.setOnAction(event -> apply.accept(value));
    popover.addItem(item);
  }

  /** 设置级别过滤并刷新列表。 */
  private void setLogLevelFilter(String value) {
    logLevelFilter = value == null ? "" : value;
    if (logLevelButton != null) {
      logLevelButton.setText(logLevelFilter.isBlank()
          ? I18n.get(I18nKeys.UI_LOG_LEVEL_ALL) : logLevelFilter);
    }
    applyLogFilter();
  }

  /** 设置通道过滤并刷新列表。 */
  private void setLogChannelFilter(String value) {
    logChannelFilter = value == null ? "" : value;
    if (logChannelButton != null) {
      logChannelButton.setText(logChannelFilter.isBlank()
          ? I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL) : logChannelLabel(logChannelFilter));
    }
    applyLogFilter();
  }

  /** 日志通道显示值：去掉行内的方括号，和原型 select 的选项一致。 */
  private static String logChannelLabel(String channel) {
    if (channel != null && channel.length() >= 2
        && channel.charAt(0) == '[' && channel.charAt(channel.length() - 1) == ']') {
      return channel.substring(1, channel.length() - 1);
    }
    return channel == null ? "" : channel;
  }

  /** 可选通道：LogChannel 全量 + 当前行里出现的额外通道（预览 fixture 的 activity / audit）。 */
  private List<String> logChannels() {
    TreeSet<String> channels = new TreeSet<>();
    for (LogChannel channel : LogChannel.values()) {
      channels.add("[" + channel.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-') + "]");
    }
    if (logRows != null) {
      for (Node node : logRows.getChildren()) {
        if (node.getUserData() instanceof LogEntry entry && entry.channel() != null
            && !entry.channel().isBlank()) {
          channels.add(entry.channel());
        }
      }
    }
    return new ArrayList<>(channels);
  }

  /** 按当前级别 / 通道过滤行；计数和无匹配提示同步更新。 */
  private void applyLogFilter() {
    if (logRows == null) {
      return;
    }
    int visible = 0;
    int total = 0;
    for (Node node : logRows.getChildren()) {
      // 选区高亮层也挂在行容器里（unmanaged、不接收鼠标）：只按日志行改可见性，
      // 否则它会被改成 managed 参与 VBox 布局。
      if (!(node.getUserData() instanceof LogEntry entry)) {
        continue;
      }
      total++;
      boolean match = (logLevelFilter.isBlank() || logLevelFilter.equals(entry.level()))
          && (logChannelFilter.isBlank() || logChannelFilter.equals(entry.channel()));
      node.setVisible(match);
      node.setManaged(match);
      if (match) {
        visible++;
      }
    }
    if (logCount != null) {
      logCount.setText(I18n.get(I18nKeys.UI_LOG_BUFFER, visible) + logStatusSuffix());
    }
    if (logEmpty != null) {
      boolean empty = visible == 0;
      logEmpty.setText(I18n.get(total == 0
          ? I18nKeys.UI_LOG_EMPTY : I18nKeys.UI_LOG_FILTER_EMPTY));
      logEmpty.setVisible(empty);
      logEmpty.setManaged(empty);
    }
    if (logFollowing && visible > 0) {
      scrollToLogsEnd();
    }
  }

  /**
   * 收到一条实时日志：只在 Logs 抽屉可见时入队，由 FX 线程按批合并。
   *
   * <p>恢复会话时 `session/load` 会回放上千条 `session/update`，每条都会产生一行日志。
   * 抽屉关着时不需要实时刷新：环形缓冲仍保留全文，打开 Logs 时整表重建；
   * 抽屉开着时按 100ms 节流合并，避免每条日志各做一次过滤与滚动。</p>
   */
  private void onLogEvent(LogEvent event) {
    if (event == null || closed || !logUiVisible) {
      return;
    }
    pendingLogEvents.offer(event);
    // 节流窗口内已有一次延迟刷新，它会一次带走队列里所有事件。
    if (logDrainDelayed) {
      return;
    }
    if (logDrainScheduled.compareAndSet(false, true)) {
      Platform.runLater(this::drainLogEvents);
    }
  }

  /**
   * 在 FX 线程按批消费日志增量：一批日志只做一次过滤与滚动。
   */
  private void drainLogEvents() {
    logDrainScheduled.set(false);
    if (closed || !logUiVisible || logRows == null) {
      pendingLogEvents.clear();
      return;
    }
    long now = System.nanoTime();
    if (now - lastLogUiNanos < LOG_UI_INTERVAL_NANOS) {
      scheduleLogDrainLater();
      return;
    }
    lastLogUiNanos = now;
    long epoch = logEpoch;
    int uiRows = uiLogRows();
    // 只保留最新的若干条：更早的实时刷新没有展示价值。
    while (pendingLogEvents.size() > uiRows) {
      pendingLogEvents.poll();
    }
    List<LogEvent> batch = new ArrayList<>(uiRows);
    for (LogEvent event = pendingLogEvents.poll(); event != null;
         event = pendingLogEvents.poll()) {
      batch.add(event);
    }
    if (epoch != logEpoch) {
      // 抽屉已清空 / 重新绑定：旧批次直接丢弃。
      return;
    }
    for (LogEntry entry : LogModelMapper.rows(batch, uiRows)) {
      logRows.getChildren().add(logRow(entry));
    }
    boolean evicted = false;
    while (logRowCount() > uiRows) {
      // 只淘汰日志行：选区高亮层挂在 0 号位时不能被当成最老一行删掉。
      if (!removeOldestLogRow()) {
        break;
      }
      evicted = true;
    }
    if (evicted && selection != null && selection.hasSelection()) {
      // 选区的锚点是字符偏移，前面整行被淘汰后偏移会指向别的日志：直接收掉，
      // 与长会话窗口化时淘汰已物化行一致。
      selection.clear();
    }
    applyLogFilter();
    if (!pendingLogEvents.isEmpty()) {
      scheduleLogDrainLater();
    }
  }

  /**
   * 节流窗口结束后再刷新一次；窗口内到达的日志合并到同一次刷新。
   */
  private void scheduleLogDrainLater() {
    if (logDrainDelayed) {
      return;
    }
    logDrainDelayed = true;
    PauseTransition pause = new PauseTransition(Duration.millis(100));
    pause.setOnFinished(event -> {
      logDrainDelayed = false;
      drainLogEvents();
    });
    pause.play();
  }

  /**
   * 按环形缓冲重建日志行（打开 Logs 抽屉时调用）。
   *
   * <p>预览场景用固定 fixture，不接实时日志，重建会清空评审数据。</p>
   */
  private void refreshLogRows() {
    if (logRows == null || previewMode.getAsBoolean()) {
      return;
    }
    // 旧行即将整体丢弃：先收掉指向它们的选区。
    if (selection != null) {
      selection.clear();
    }
    logRows.getChildren().clear();
    for (LogEntry entry : realLogs()) {
      logRows.getChildren().add(logRow(entry));
    }
    applyLogFilter();
  }

  /** 将 Logs 视图跟随到末尾。 */
  private void scrollToLogsEnd() {
    // 追加行后需要等布局完成，vvalue 才会对应新的内容高度；连续两帧兜住换行导致的高度变化。
    scrollToTail(logScroll, () -> logFollowing);
  }

  /**
   * 抽屉跟底：先让本帧布局完成，再补一帧，覆盖长行换行导致的内容高度变化。
   *
   * @param scroll    滚动容器
   * @param following 仍然跟随时返回 true；用户已上滚时放弃
   */
  private static void scrollToTail(FScrollPane scroll, BooleanSupplier following) {
    Platform.runLater(() -> {
      if (scroll == null || !following.getAsBoolean()) {
        return;
      }
      scroll.applyCss();
      scroll.layout();
      scroll.setVvalue(1.0);
      Platform.runLater(() -> {
        if (following.getAsBoolean()) {
          scroll.setVvalue(1.0);
        }
      });
    });
  }

  /**
   * 更新 Follow 状态并同步图标高亮。
   *
   * @param value 是否跟随
   */
  private void setLogFollowing(boolean value) {
    logFollowing = value;
    if (logFollowButton != null) {
      logFollowButton.setActive(value);
    }
  }

  /**
   * 一条日志。
   */
  private Node logRow(LogEntry entry) {
    Label time = new Label(entry.time());
    time.getStyleClass().add("fx-log-time");
    // 时间 / 级别 / 通道是固定列：统一宽度，后续消息起点才不会逐行漂移。
    time.setMinWidth(LOG_TIME_WIDTH);
    time.setPrefWidth(LOG_TIME_WIDTH);
    Label level = new Label(entry.level());
    level.getStyleClass().addAll("fx-log-level", "fx-log-level-"
        + entry.level().toLowerCase(java.util.Locale.ROOT));
    level.setMinWidth(LOG_LEVEL_WIDTH);
    level.setPrefWidth(LOG_LEVEL_WIDTH);
    // 通道按自身文字宽度占位：不再用固定列把每条消息推到同一条竖线上。
    // 通道标签与消息之间保持 HBox 的 8px 固定间距即可。
    Label channel = new Label(entry.channel());
    channel.getStyleClass().add("fx-log-channel");
    // 只拒绝低于自身文字宽度的压缩，不设固定列宽；消息列负责吸收剩余宽度。
    channel.setMinWidth(Region.USE_PREF_SIZE);
    Label message = new Label(entry.message());
    message.getStyleClass().add("fx-log-msg");
    message.setWrapText(true);
    message.setMinWidth(0);
    FFlex.setGrow(message, 1);
    message.setMaxWidth(Double.MAX_VALUE);

    FFlex row = FFlex.row().gap(8).align(FFlex.Align.START);
    row.add(time, level, channel, message);
    row.getStyleClass().add("fx-log-line");
    row.setUserData(entry);
    return row;
  }
}
