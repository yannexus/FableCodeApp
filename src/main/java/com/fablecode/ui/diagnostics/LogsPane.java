package com.fablecode.ui.diagnostics;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogLevel;
import com.fablecode.logging.LogSystem;
import com.fablecode.runtime.AppPaths;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.ToolButton;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.Timer;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Dimension;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Logs 页签：应用日志的内存环形缓冲视图。
 *
 * <p>数据源是 {@link LogSystem#ringBuffer()}，<b>不读磁盘日志文件</b>——面板刷新不能带磁盘 IO。
 * 级别过滤按「不低于所选级别」处理（选 WARN 会同时看到 ERROR），通道过滤精确匹配；Clear view
 * 只清视图（记录一个时间点后重绘），不删文件、不清缓冲。</p>
 *
 * <p>正文用 {@link JTextPane} 而不是自绘行：日志需要复制选区与横向滚动，自绘行两样都得自己实现。
 * 列对齐靠等宽字体 + 定宽填充（时间 12 字符、级别 5、通道列自适应），与原型 grid 的
 * 82/44/68 像素列在等宽 12px 下基本等效。</p>
 */
public final class LogsPane extends FStack {

    /** 时间列格式。 */
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    /** 级别列的字符宽度（含右侧留白）。 */
    private static final int LEVEL_PADDING = 5;

    /**
     * 通道列宽下限（字符数）。
     *
     * <p>取 9：原型 {@code .log-line} 的通道列是 68px，等宽 12px 下约 9 个字符。作为下限可以
     * 让 {@code [app]} / {@code [acp]} 这类短通道不至于把消息列拉到比原型更靠左；出现更长的
     * 通道（{@code [agent-stderr]} 14）时再按内容让宽。</p>
     */
    private static final int CHANNEL_MIN_WIDTH = 9;

    /** 自动刷新间隔（仅在可见时生效）。 */
    private static final int REFRESH_INTERVAL_MS = 1500;

    /** 正文左右内边距（原型 12）。 */
    private static final int PADDING_X = 12;

    /** 级别过滤下拉。 */
    private final transient JComboBox<String> levelBox;

    /** 通道过滤下拉。 */
    private final transient JComboBox<String> channelBox;

    /** 跟随末尾开关。 */
    private final transient JCheckBox followBox = new JCheckBox(I18n.get(I18nKeys.UI_LOG_FOLLOW), true);

    /** 当前行数标签。 */
    private final transient JLabel countLabel = new JLabel();

    /** 日志正文。 */
    private final transient JTextPane view;

    /** 正文文档。 */
    private final transient StyledDocument document;

    /** 时间列样式。 */
    private final transient SimpleAttributeSet timeStyle = new SimpleAttributeSet();

    /** 通道列样式。 */
    private final transient SimpleAttributeSet channelStyle = new SimpleAttributeSet();

    /** 正文样式。 */
    private final transient SimpleAttributeSet messageStyle = new SimpleAttributeSet();

    /** 各级别样式，索引与 {@link LogLevel#ordinal()} 一致。 */
    private final transient SimpleAttributeSet[] levelStyles = new SimpleAttributeSet[LogLevel.values().length];

    /** 级别过滤选项；null 表示全部。 */
    private final transient LogLevel[] levelOptions;

    /** 通道过滤选项；null 表示全部。 */
    private final transient LogChannel[] channelOptions;

    /** 已渲染的事件（用于增量追加判断）。 */
    private transient List<LogEvent> rendered = List.of();

    /** Clear view 的时间点：早于它的事件不再显示。 */
    private transient Instant clearedAt = Instant.MIN;

    /** 当前通道列宽（字符数）：由视图内最长的通道名决定，短通道时不留白。 */
    private transient int channelWidth = CHANNEL_MIN_WIDTH;

    /** 可见时的定时刷新。 */
    private final transient Timer refreshTimer;

    /**
     * 创建 Logs 页。
     */
    public LogsPane() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(true);
        setBackground(FableCodeTokens.surface());

        levelOptions = new LogLevel[] {null, LogLevel.INFO, LogLevel.WARN, LogLevel.ERROR};
        channelOptions = filterableChannels();
        levelBox = createFilter(levelLabels());
        channelBox = createFilter(channelLabels());
        // 过滤条件变化要立即重算（级别/通道都不是「往下滚就会自然更新」的状态）。
        levelBox.addActionListener(event -> refresh());
        channelBox.addActionListener(event -> refresh());

        view = new JTextPane() {
            @Override
            public boolean getScrollableTracksViewportWidth() {
                // 不要按视口宽度折行：日志长行必须横向滚动，否则列会错位。
                return false;
            }
        };
        document = view.getStyledDocument();
        view.setEditable(false);
        view.setOpaque(true);
        view.setBackground(FableCodeTokens.surface());
        view.setFont(FableCodeTokens.fontMono());
        view.setForeground(FableCodeTokens.logMessage());
        view.setCaretColor(FableCodeTokens.text());
        view.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.LOG_ROW_PADDING_Y, PADDING_X,
                WorkbenchMetrics.LOG_ROW_PADDING_Y, PADDING_X));
        configureStyles();

        add(createToolbar());

        JScrollPane scroll = new JScrollPane(view, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT);
        scroll.getHorizontalScrollBar().setUnitIncrement(24);
        add(scroll);
        setGrow(scroll, true);

        refreshTimer = new Timer(REFRESH_INTERVAL_MS, event -> {
            if (isShowing()) {
                refresh();
            }
        });
        refresh();
    }

    /**
     * 从环形缓冲重建视图（保留过滤条件与 Clear view 状态）。
     */
    public void refresh() {
        List<LogEvent> events = LogSystem.ringBuffer().snapshot();
        List<LogEvent> filtered = filter(events, minLevel(), selectedChannel(), clearedAt);
        if (filtered.size() > WorkbenchMetrics.LOG_VIEW_CAPACITY) {
            filtered = new ArrayList<>(filtered.subList(
                    filtered.size() - WorkbenchMetrics.LOG_VIEW_CAPACITY, filtered.size()));
        }
        // 通道列宽由当前可见内容决定。宽度一变，已有行按旧宽度补的空格就不再对齐，
        // 必须整篇重排——只会在出现「更长的通道」或过滤掉它时发生，不是每次都重排。
        int width = channelWidthOf(filtered);
        boolean prefixIntact = filtered.size() >= rendered.size()
                && filtered.subList(0, rendered.size()).equals(rendered);
        boolean widthChanged = width != channelWidth;

        if (widthChanged || !prefixIntact) {
            reload(filtered, width, widthChanged && prefixIntact);
        } else {
            append(filtered.subList(rendered.size(), filtered.size()));
            rendered = filtered;
        }
        countLabel.setText(I18n.get(I18nKeys.UI_LOG_BUFFER, filtered.size()));
        if (followBox.isSelected()) {
            view.setCaretPosition(document.getLength());
        }
    }

    /**
     * 整篇重建文档。
     *
     * @param filtered     可见事件（已按容量截断）
     * @param width        新的通道列宽
     * @param keepPosition 是否保住当前阅读位置（仅「内容没变、只是列宽变了」时为 true）
     */
    private void reload(List<LogEvent> filtered, int width, boolean keepPosition) {
        // 翻历史时来一条长通道日志不该把视图弹回顶部；跟随末尾时本来就该贴底，不需要记忆。
        int keepLine = keepPosition && !followBox.isSelected() ? firstVisibleLine() : -1;
        try {
            document.remove(0, document.getLength());
        } catch (BadLocationException e) {
            // 空文档长度变化导致的位置越界：忽略即可，下面会整体重建。
            AppLog.warn(LogChannel.APP, "log_view_clear_failed");
        }
        rendered = List.of();
        channelWidth = width;
        append(filtered);
        rendered = filtered;
        if (keepLine >= 0) {
            scrollToLine(keepLine);
        }
    }

    /**
     * 取视口顶部那一行的索引（取不到时返回 -1）。
     *
     * @return 行索引
     */
    private int firstVisibleLine() {
        try {
            java.awt.Rectangle visible = view.getVisibleRect();
            int offset = view.viewToModel2D(new java.awt.Point(visible.x, visible.y));
            return offset < 0 ? -1 : document.getDefaultRootElement().getElementIndex(offset);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /**
     * 把指定行滚到视口顶部（重排后恢复阅读位置）。
     *
     * @param line 行索引
     */
    private void scrollToLine(int line) {
        javax.swing.text.Element root = document.getDefaultRootElement();
        if (line < 0 || line >= root.getElementCount()) {
            return;
        }
        try {
            java.awt.geom.Rectangle2D bounds =
                    view.modelToView2D(root.getElement(line).getStartOffset());
            if (bounds != null) {
                view.scrollRectToVisible(bounds.getBounds());
            }
        } catch (BadLocationException e) {
            // 位置失效时保持默认位置即可，不值得为它打断日志查看。
            AppLog.warn(LogChannel.APP, "log_view_scroll_restore_failed");
        }
    }

    /**
     * 当前渲染的行数（供测试断言）。
     *
     * @return 行数
     */
    public int lineCount() {
        return rendered.size();
    }

    /**
     * 按级别 / 通道 / Clear view 时间点过滤日志。
     *
     * @param events   原始事件（按时间顺序）
     * @param minLevel 最低级别；null 表示不过滤
     * @param channel  通道；null 表示不过滤
     * @param after    只保留晚于该时间点的记录；null 表示不过滤
     * @return 过滤后的事件
     */
    static List<LogEvent> filter(List<LogEvent> events, LogLevel minLevel, LogChannel channel,
                                 Instant after) {
        List<LogEvent> result = new ArrayList<>();
        for (LogEvent event : events) {
            if (minLevel != null && !event.level().isAtLeast(minLevel)) {
                continue;
            }
            if (channel != null && event.channel() != channel) {
                continue;
            }
            if (after != null && !event.timestamp().isAfter(after)) {
                continue;
            }
            result.add(event);
        }
        return result;
    }

    /**
     * 把事件追加到文档末尾。
     *
     * @param events 待追加事件
     */
    private void append(List<LogEvent> events) {
        for (LogEvent event : events) {
            String time = TIME_FORMAT.format(event.timestamp().atZone(ZoneId.systemDefault()));
            String level = pad(event.level().name(), LEVEL_PADDING);
            String channel = pad(channelText(event.channel()), channelWidth);
            try {
                document.insertString(document.getLength(), time + " ", timeStyle);
                document.insertString(document.getLength(), level,
                        levelStyles[event.level().ordinal()]);
                document.insertString(document.getLength(), " ", timeStyle);
                document.insertString(document.getLength(), channel, channelStyle);
                document.insertString(document.getLength(), " " + event.message() + "\n", messageStyle);
            } catch (BadLocationException e) {
                AppLog.warn(LogChannel.APP, "log_view_append_failed");
                return;
            }
        }
    }

    /**
     * 计算通道列宽：视图内最长通道名的字符数，但不小于 {@link #CHANNEL_MIN_WIDTH}。
     *
     * @param events 当前可见事件
     * @return 列宽（字符数）
     */
    static int channelWidthOf(List<LogEvent> events) {
        int width = CHANNEL_MIN_WIDTH;
        for (LogEvent event : events) {
            width = Math.max(width, channelText(event.channel()).length());
        }
        return width;
    }

    /**
     * 通道的方括号展示文本（{@code [agent-stderr]}）。
     *
     * @param channel 通道
     * @return 展示文本
     */
    private static String channelText(LogChannel channel) {
        return "[" + channelLabel(channel) + "]";
    }

    /**
     * 配置等宽样式：时间 / 通道 / 正文 / 各级别。
     */
    private void configureStyles() {
        configure(timeStyle, FableCodeTokens.logTime(), false);
        configure(channelStyle, FableCodeTokens.logChannel(), false);
        configure(messageStyle, FableCodeTokens.logMessage(), false);
        for (LogLevel level : LogLevel.values()) {
            SimpleAttributeSet style = new SimpleAttributeSet();
            configure(style, levelColor(level), level == LogLevel.INFO || level == LogLevel.ERROR);
            levelStyles[level.ordinal()] = style;
        }
    }

    /**
     * 配置单个样式：等宽字体 + 颜色 + 可选粗体。
     *
     * @param style 样式
     * @param color 颜色
     * @param bold  是否加粗
     */
    private static void configure(SimpleAttributeSet style, Color color, boolean bold) {
        StyleConstants.setFontFamily(style, FableCodeTokens.fontMono().getFamily());
        StyleConstants.setFontSize(style, FableCodeTokens.fontMono().getSize());
        StyleConstants.setForeground(style, color);
        StyleConstants.setBold(style, bold);
    }

    /**
     * 级别对应的颜色（原型里 WARN/ERROR 复用语义色）。
     *
     * @param level 级别
     * @return 颜色
     */
    private static Color levelColor(LogLevel level) {
        return switch (level) {
            case TRACE, DEBUG -> FableCodeTokens.logDebug();
            case INFO -> FableCodeTokens.logInfo();
            case WARN -> FableCodeTokens.warning();
            case ERROR -> FableCodeTokens.danger();
        };
    }

    /**
     * 创建过滤工具条。
     *
     * @return 工具条
     */
    private FStack createToolbar() {
        FStack bar = new FStack(FStackDirection.HORIZONTAL, 6);
        bar.setOpaque(true);
        bar.setBackground(FableCodeTokens.surface());
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(2, 10, 2, 8)));
        bar.setPreferredSize(new Dimension(0, WorkbenchMetrics.DRAWER_TOOLBAR_HEIGHT));

        bar.add(levelBox, FStackAlignment.CENTER);
        bar.add(channelBox, FStackAlignment.CENTER);
        bar.add(createFollowGroup(), FStackAlignment.CENTER);

        JLabel spacer = new JLabel();
        bar.add(spacer);
        bar.setGrow(spacer, true);

        countLabel.setFont(FableCodeTokens.fontLogSmall());
        countLabel.setForeground(FableCodeTokens.textMuted());
        bar.add(countLabel, FStackAlignment.CENTER);

        ToolButton clear = new ToolButton(IconName.TRASH, I18n.get(I18nKeys.UI_LOG_CLEAR));
        clear.addActionListener(event -> {
            clearedAt = Instant.now();
            rendered = List.of();
            refresh();
        });
        bar.add(clear, FStackAlignment.CENTER);

        ToolButton openDir = new ToolButton(IconName.FOLDER_OPEN, I18n.get(I18nKeys.UI_LOG_OPEN_DIR));
        openDir.setEnabled(canOpenDirectory());
        openDir.addActionListener(event -> openLogDirectory());
        bar.add(openDir, FStackAlignment.CENTER);

        // 导出能力尚未实现：按钮保持禁用并说明原因，不给「点了没反应」的假动作（§10）。
        ToolButton export = new ToolButton(IconName.EXTERNAL, I18n.get(I18nKeys.UI_LOG_EXPORT));
        export.setEnabled(false);
        // 无边框按钮的图标是静态 Icon，框架不会随禁用态调暗；显式换成 40% 不透明度
        // （原型 .tool-btn:disabled{opacity:.4}），否则禁用与可用看起来一模一样。
        export.setIcon(FableCodeIcons.of(IconName.EXTERNAL, WorkbenchMetrics.SMALL_ICON_SIZE,
                FableCodeTokens.alpha(FableCodeTokens.textMuted(), 102)));
        export.setToolTipText(I18n.get(I18nKeys.UI_LOG_EXPORT_UNAVAILABLE));
        bar.add(export, FStackAlignment.CENTER);
        return bar;
    }

    /**
     * 创建「Follow」开关组：勾选框 + 独立文案。
     *
     * <p>不用 {@code JCheckBox} 自带的文字：框架在选中态把标签文字画成强调色（这是表单里的
     * 语义），但抽屉里它是一个常驻开关，文字应当是次要信息色，与原型 {@code .follow} 一致。</p>
     *
     * @return 开关组
     */
    private FStack createFollowGroup() {
        FStack group = new FStack(FStackDirection.HORIZONTAL, 4);
        group.setOpaque(false);

        followBox.setText("");
        followBox.setOpaque(false);
        followBox.setFocusPainted(false);
        followBox.getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_LOG_FOLLOW));
        followBox.addActionListener(event -> {
            if (followBox.isSelected()) {
                view.setCaretPosition(document.getLength());
            }
        });

        JLabel label = new JLabel(I18n.get(I18nKeys.UI_LOG_FOLLOW));
        label.setFont(FableCodeTokens.fontMeta());
        label.setForeground(FableCodeTokens.textMuted());
        label.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        label.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent event) {
                followBox.doClick();
            }
        });

        group.add(followBox, FStackAlignment.CENTER);
        group.add(label, FStackAlignment.CENTER);
        return group;
    }

    /**
     * 创建过滤下拉。
     *
     * @param items 选项文案
     * @return 下拉
     */
    private static JComboBox<String> createFilter(String[] items) {
        JComboBox<String> box = new JComboBox<>(items);
        box.setFont(FableCodeTokens.fontMeta());
        box.setPreferredSize(new Dimension(box.getPreferredSize().width, 22));
        box.setMaximumSize(box.getPreferredSize());
        return box;
    }

    /**
     * 级别下拉文案。
     *
     * @return 文案数组
     */
    private static String[] levelLabels() {
        return new String[] {I18n.get(I18nKeys.UI_LOG_LEVEL_ALL), "Info", "Warn", "Error"};
    }

    /**
     * 通道下拉文案（All + 真实通道，排除汇总通道 ERROR）。
     *
     * @return 文案数组
     */
    private static String[] channelLabels() {
        LogChannel[] channels = filterableChannels();
        String[] labels = new String[channels.length + 1];
        labels[0] = I18n.get(I18nKeys.UI_LOG_CHANNEL_ALL);
        for (int index = 0; index < channels.length; index++) {
            labels[index + 1] = channelLabel(channels[index]);
        }
        return labels;
    }

    /**
     * 可过滤的通道：排除 WARNING 及以上的汇总通道（它与各通道内容重复）。
     *
     * @return 通道数组
     */
    private static LogChannel[] filterableChannels() {
        List<LogChannel> channels = new ArrayList<>();
        for (LogChannel channel : LogChannel.values()) {
            if (channel != LogChannel.ERROR) {
                channels.add(channel);
            }
        }
        return channels.toArray(new LogChannel[0]);
    }

    /**
     * 通道的展示名（小写连字符，与原型的 {@code [acp]} / {@code [agent-stderr]} 一致）。
     *
     * @param channel 通道
     * @return 展示名
     */
    private static String channelLabel(LogChannel channel) {
        return channel.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
    }

    /**
     * 当前选中的最低级别。
     *
     * @return 级别；null 表示全部
     */
    private LogLevel minLevel() {
        int index = levelBox.getSelectedIndex();
        return index <= 0 ? null : levelOptions[index];
    }

    /**
     * 当前选中的通道。
     *
     * @return 通道；null 表示全部
     */
    private LogChannel selectedChannel() {
        int index = channelBox.getSelectedIndex();
        return index <= 0 ? null : channelOptions[index - 1];
    }

    /**
     * 等宽填充（不足补空格）。
     *
     * @param text  文本
     * @param width 目标宽度
     * @return 填充后的文本
     */
    private static String pad(String text, int width) {
        return text.length() >= width ? text : text + " ".repeat(width - text.length());
    }

    /**
     * 是否支持打开目录。
     *
     * @return true 表示可用
     */
    private static boolean canOpenDirectory() {
        return Desktop.isDesktopSupported()
                && Desktop.getDesktop().isSupported(Desktop.Action.OPEN);
    }

    /**
     * 打开日志目录（真实动作；失败只记日志，不静默）。
     */
    private static void openLogDirectory() {
        try {
            Desktop.getDesktop().open(AppPaths.logsDirectory().toFile());
        } catch (IOException | UnsupportedOperationException e) {
            AppLog.warn(LogChannel.APP, "open_log_directory_failed error={0}", e.getClass().getSimpleName());
        }
    }

    @Override
    public void addNotify() {
        super.addNotify();
        refresh();
        refreshTimer.start();
    }

    @Override
    public void removeNotify() {
        refreshTimer.stop();
        super.removeNotify();
    }
}
