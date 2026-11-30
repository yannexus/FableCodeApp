package com.fablecode.ui.notify;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FNotice;
import com.fableui.ui.components.FNoticeCenter;
import java.awt.AWTException;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;

/**
 * 桌面提醒：把应用内通知同步成系统托盘气泡，并承载常驻托盘图标。
 *
 * <p>
 * 使用 JDK 自带的 AWT {@link SystemTray} + {@link TrayIcon#displayMessage}，不引入新依赖。
 * 系统托盘不可用（无托盘、通知被系统关闭、无图形环境）时静默降级，应用内通知不受影响。
 * </p>
 *
 * <p>
 * AWT 的初始化与气泡调用都放到单线程守护任务里，避免首次创建托盘图标时卡住 JavaFX 线程。
 * 托盘图标的点击 / 右键菜单回调都来自 AWT 线程，统一经 {@link Platform#runLater} 交回 FX 线程。
 * </p>
 */
public final class DesktopNotifier implements FNoticeCenter.DesktopSink {

    /** 托盘图标尺寸：32 在 100%–200% 缩放下都够清晰，Windows 会自行缩放。 */
    private static final int ICON_SIZE = 32;

    /** 托盘图标底色，与主题主色一致。 */
    private static final Color ACCENT = new Color(0x7B, 0x7F, 0xF6);

    /** 托盘气泡异步出口。 */
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "fablecode-desktop-notice");
        thread.setDaemon(true);
        return thread;
    });

    /** 托盘图标；尚未初始化或不可用时为 {@code null}。 */
    private TrayIcon trayIcon;

    /** 系统托盘；尚未初始化或不可用时为 {@code null}。 */
    private SystemTray tray;

    /** 是否已释放：释放后不再弹气泡。 */
    private volatile boolean disposed;

    /** 点击托盘 / 气泡后回窗的回调（在 FX 线程执行）。 */
    private volatile Runnable onActivate = () -> {
    };

    /** 右键菜单「退出」的回调（在 FX 线程执行）。 */
    private volatile Runnable onExit = () -> {
    };

    @Override
    public void notify(FNotice.Level level, String title, String message) {
        if (disposed || worker.isShutdown()) {
            return;
        }
        String safeTitle = title == null ? "" : title;
        String safeMessage = message == null ? "" : message;
        worker.execute(() -> deliver(level, safeTitle, safeMessage));
    }

    /**
     * 启动即安装常驻托盘图标（失败静默降级）。
     *
     * <p>可以重复调用；托盘不可用时什么都不做。</p>
     */
    public void start() {
        if (disposed || worker.isShutdown()) {
            return;
        }
        worker.execute(this::ensureTray);
    }

    /**
     * 设置点击托盘图标 / 系统气泡后的回窗回调。
     *
     * @param handler 回调；null 表示忽略点击
     */
    public void setOnActivate(Runnable handler) {
        onActivate = handler == null ? () -> {
        } : handler;
    }

    /**
     * 设置右键菜单「退出」的回调。
     *
     * @param handler 回调；null 表示不退出
     */
    public void setOnExit(Runnable handler) {
        onExit = handler == null ? () -> {
        } : handler;
    }

    /**
     * 释放托盘图标并停止后台任务。
     *
     * <p>可以重复调用；重复调用不再做任何事。</p>
     */
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        if (!worker.isShutdown()) {
            worker.execute(this::removeTray);
            worker.shutdown();
        }
    }

    /** 在后台任务里安装托盘并弹气泡。 */
    private synchronized void deliver(FNotice.Level level, String title, String message) {
        if (disposed || !ensureTray()) {
            return;
        }
        try {
            trayIcon.displayMessage(title, message, messageType(level));
        } catch (RuntimeException e) {
            // 系统通知被策略拦截时只放弃这一条，并移除托盘图标，避免留下无法操作的空图标。
            removeTray();
        }
    }

    /**
     * 懒安装托盘图标。
     *
     * @return true 表示托盘可用
     */
    private synchronized boolean ensureTray() {
        if (trayIcon != null) {
            return true;
        }
        try {
            if (!SystemTray.isSupported()) {
                return false;
            }
            SystemTray systemTray = SystemTray.getSystemTray();
            TrayIcon icon = new TrayIcon(createIcon(), I18n.get(I18nKeys.APP_NAME));
            icon.setImageAutoSize(true);
            icon.setToolTip(I18n.get(I18nKeys.APP_NAME));
            // 点气泡（部分平台）与双击图标都走 ActionListener；单击再补一个鼠标监听，
            // 两个入口都调用回窗，重复触发无副作用。
            icon.addActionListener(event -> activate());
            icon.addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent event) {
                    if (event.getButton() == MouseEvent.BUTTON1) {
                        activate();
                    }
                }
            });
            icon.setPopupMenu(createMenu());
            systemTray.add(icon);
            tray = systemTray;
            trayIcon = icon;
            return true;
        } catch (AWTException | SecurityException
                 | UnsupportedOperationException | LinkageError e) {
            tray = null;
            trayIcon = null;
            return false;
        }
    }

    /** 右键菜单：Show / Exit。 */
    private PopupMenu createMenu() {
        PopupMenu menu = new PopupMenu();
        MenuItem show = new MenuItem(I18n.get(I18nKeys.UI_TRAY_SHOW));
        show.addActionListener(event -> activate());
        MenuItem exit = new MenuItem(I18n.get(I18nKeys.UI_TRAY_EXIT));
        exit.addActionListener(event -> {
            Runnable handler = onExit;
            runOnFx(handler);
        });
        menu.add(show);
        menu.addSeparator();
        menu.add(exit);
        return menu;
    }

    /** AWT 线程点击托盘 / 气泡：交回 FX 线程回窗。 */
    private void activate() {
        Runnable handler = onActivate;
        runOnFx(handler);
    }

    /** 交回 FX 线程；应用正在退出（工具包已关闭）时静默忽略。 */
    private static void runOnFx(Runnable handler) {
        try {
            Platform.runLater(handler);
        } catch (IllegalStateException toolkitShutdown) {
            // 工具包已关闭：托盘正在移除，忽略这次点击。
        }
    }

    /** 退出时移除托盘图标，避免进程结束后残留幽灵图标。 */
    private synchronized void removeTray() {
        if (tray != null && trayIcon != null) {
            try {
                tray.remove(trayIcon);
            } catch (RuntimeException e) {
                // 托盘已被系统回收时忽略。
            }
        }
        tray = null;
        trayIcon = null;
    }

    /**
     * 语义级别映射到系统气泡类型。
     *
     * <p>成功没有独立类型，用 info；错误与警告保留系统自身的视觉差异。</p>
     *
     * @param level 语义级别
     * @return 系统气泡类型
     */
    private static TrayIcon.MessageType messageType(FNotice.Level level) {
        return switch (level == null ? FNotice.Level.INFO : level) {
            case ERROR -> TrayIcon.MessageType.ERROR;
            case WARNING -> TrayIcon.MessageType.WARNING;
            case INFO, SUCCESS -> TrayIcon.MessageType.INFO;
        };
    }

    /**
     * 生成托盘图标：圆角主色底 + 白色 F。
     *
     * <p>应用没有内置位图图标，这里用几何图形生成，避免为托盘单独增加图片资源。</p>
     *
     * @return 图标
     */
    private static BufferedImage createIcon() {
        BufferedImage image = new BufferedImage(ICON_SIZE, ICON_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(ACCENT);
            g.fillRoundRect(1, 1, ICON_SIZE - 2, ICON_SIZE - 2, 8, 8);
            g.setColor(Color.WHITE);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
            FontMetrics metrics = g.getFontMetrics();
            String mark = "F";
            int x = (ICON_SIZE - metrics.stringWidth(mark)) / 2;
            int y = (ICON_SIZE - metrics.getHeight()) / 2 + metrics.getAscent();
            g.drawString(mark, x, y);
        } finally {
            g.dispose();
        }
        return image;
    }
}
