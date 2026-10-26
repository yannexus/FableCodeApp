package com.fablecode.ui;

import com.fable.layout.FStack;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogSystem;

import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.Dimension;
import java.awt.Font;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * 中央工作区底部面板：活动与日志。
 *
 * <p>日志内容来自内存环形缓冲，不读取文件，不阻塞 EDT。日志文本是开发者信息，
 * 保持英文原样，不翻译。</p>
 */
public final class BottomPanel extends FStack {

    /** 面板首选高度。 */
    private static final int PANEL_HEIGHT = 170;

    /** 日志刷新间隔（毫秒）。 */
    private static final int REFRESH_INTERVAL_MS = 800;

    /** 日志时间格式。 */
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.ROOT)
                    .withZone(ZoneId.systemDefault());

    /** 活动文本。 */
    private final JTextArea activityArea = new JTextArea();

    /** 日志文本。 */
    private final JTextArea logArea = new JTextArea();

    /** 日志刷新定时器。 */
    private final Timer logTimer;

    /** 上次日志快照大小。 */
    private int lastLogSize = -1;

    /** 上次日志最后时间戳。 */
    private long lastLogTimestamp = -1L;

    /**
     * 创建底部面板。
     */
    public BottomPanel() {
        super(0);
        setPreferredSize(new Dimension(0, PANEL_HEIGHT));
        configureArea(activityArea);
        configureArea(logArea);
        activityArea.setText(I18n.get(I18nKeys.UI_ACTIVITY_EMPTY) + "\n");
        logArea.setText(I18n.get(I18nKeys.UI_LOG_EMPTY) + "\n");

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab(I18n.get(I18nKeys.UI_ACTIVITY_TITLE), new JScrollPane(activityArea));
        tabs.addTab(I18n.get(I18nKeys.UI_LOG_TITLE), new JScrollPane(logArea));
        addGrowing(tabs);

        logTimer = new Timer(REFRESH_INTERVAL_MS, event -> refreshLogs());
        logTimer.start();
        refreshLogs();
    }

    /**
     * 追加一条活动记录。
     *
     * @param text 文本
     */
    public void appendActivity(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        runOnEdt(() -> {
            activityArea.append(text + "\n");
            activityArea.setCaretPosition(activityArea.getDocument().getLength());
        });
    }

    /**
     * 停止定时刷新。
     */
    public void dispose() {
        logTimer.stop();
    }

    /**
     * 刷新日志视图。
     */
    private void refreshLogs() {
        List<LogEvent> events = LogSystem.ringBuffer().snapshot();
        if (events.isEmpty()) {
            if (lastLogSize != 0) {
                lastLogSize = 0;
                lastLogTimestamp = -1L;
                logArea.setText(I18n.get(I18nKeys.UI_LOG_EMPTY) + "\n");
            }
            return;
        }
        LogEvent last = events.get(events.size() - 1);
        long lastTimestamp = last.timestamp().toEpochMilli();
        if (events.size() == lastLogSize && lastTimestamp == lastLogTimestamp) {
            return;
        }
        lastLogSize = events.size();
        lastLogTimestamp = lastTimestamp;

        StringBuilder builder = new StringBuilder(events.size() * 80);
        for (LogEvent event : events) {
            builder.append(TIME_FORMAT.format(event.timestamp()))
                    .append(' ')
                    .append(event.level().name())
                    .append(' ')
                    .append(event.channel().name())
                    .append(" - ")
                    .append(event.message().replace('\n', ' '))
                    .append('\n');
        }
        logArea.setText(builder.toString());
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    /**
     * 配置只读文本区。
     *
     * @param area 文本区
     */
    private static void configureArea(JTextArea area) {
        area.setEditable(false);
        area.setLineWrap(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
    }

    /**
     * 在 EDT 上执行。
     *
     * @param action 动作
     */
    private static void runOnEdt(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
        } else {
            SwingUtilities.invokeLater(action);
        }
    }
}
