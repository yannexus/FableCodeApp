package com.fablecode.ui.notify;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.brand.AppIcon;
import java.awt.AWTException;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import javafx.geometry.Point2D;
import javafx.scene.robot.Robot;

/**
 * 桌面提醒：把应用内通知同步成系统托盘气泡，并承载常驻托盘图标与右键菜单。
 *
 * <p>
 * 使用 JDK 自带的 AWT {@link SystemTray} + {@link TrayIcon#displayMessage}，不引入新依赖。
 * 系统托盘不可用（无托盘、通知被系统关闭、无图形环境）时静默降级，应用内通知不受影响。
 * </p>
 *
 * <p>
 * AWT 的初始化与气泡调用都放到单线程守护任务里，避免首次创建托盘图标时卡住 JavaFX 线程。
 * 托盘图标的点击 / 右键都来自 AWT 线程，统一经 {@link Platform#runLater} 交回 FX 线程。
 * 右键菜单不再用 AWT {@code PopupMenu}（原生菜单无法换肤），改用应用弹层风格的
 * {@link TrayMenu}（透明 JavaFX 窗口）。
 * </p>
 */
public final class DesktopNotifier implements FNoticeCenter.DesktopSink {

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

    /** 主窗口场景的样式表：右键菜单透明窗口复用同一套主题与组件样式。 */
    private volatile List<String> menuStylesheets = List.of();

    /** 自定义右键菜单（只在 FX 线程创建和使用）；尚未弹出过时为 {@code null}。 */
    private TrayMenu trayMenu;

    /** JavaFX 全局指针查询器（只在 FX 线程创建和使用）。 */
    private Robot pointerRobot;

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
     * 设置主窗口场景的样式表，供托盘右键菜单透明窗口复用。
     *
     * @param value 样式表 URL 列表；null 或空表示使用内置暗色主题 + 应用样式
     */
    public void setMenuStylesheets(List<String> value) {
        menuStylesheets = value == null ? List.of() : List.copyOf(value);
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
            TrayIcon icon = new TrayIcon(AppIcon.trayImage(), I18n.get(I18nKeys.APP_NAME));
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

                @Override
                public void mousePressed(MouseEvent event) {
                    showMenuIfPopupTrigger(event);
                }

                @Override
                public void mouseReleased(MouseEvent event) {
                    showMenuIfPopupTrigger(event);
                }
            });
            // 不调用 setPopupMenu：右键由自定义 JavaFX 透明菜单接管，才能使用应用弹层风格。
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

    /** AWT 右键事件（不同平台触发时机不同）：交回 FX 线程打开 / 收起自定义菜单。 */
    private void showMenuIfPopupTrigger(MouseEvent event) {
        if (!event.isPopupTrigger()) {
            return;
        }
        int fallbackX = event.getXOnScreen();
        int fallbackY = event.getYOnScreen();
        runOnFx(() -> toggleMenuAtPointer(fallbackX, fallbackY));
    }

    /** FX 线程：在真实鼠标位置打开右键菜单；已展开时收起。 */
    private void toggleMenuAtPointer(double fallbackX, double fallbackY) {
        if (disposed) {
            return;
        }
        if (trayMenu == null) {
            trayMenu = new TrayMenu(menuStylesheets, this::activate, () -> {
                Runnable handler = onExit;
                runOnFx(handler);
            });
        }
        if (trayMenu.isShowing()) {
            trayMenu.hide();
            return;
        }
        Point2D pointer = currentPointer(fallbackX, fallbackY);
        trayMenu.showAt(pointer.getX(), pointer.getY());
    }

    /**
     * 取当前鼠标在 JavaFX 屏幕坐标系里的位置。
     *
     * <p>不能直接用 AWT 托盘事件的 {@link MouseEvent#getXOnScreen()}：Windows 原生
     * {@code awt_TrayIcon.cpp} 通过 {@code GetCursorPos} 取的是物理像素，再原样塞进 MouseEvent；
     * 在 125% / 150% 缩放下会大于 JavaFX 的逻辑屏幕坐标，菜单被夹取到右下角。JavaFX
     * {@link Robot#getMousePosition()} 与 {@link javafx.stage.Screen} / {@code Stage.setX}
     * 使用同一套逻辑坐标；失败时退回 AWT {@link MouseInfo}（同样按用户空间缩放），最后才用事件值。</p>
     *
     * @param fallbackX AWT 事件坐标兜底 X
     * @param fallbackY AWT 事件坐标兜底 Y
     * @return JavaFX 逻辑屏幕坐标
     */
    private Point2D currentPointer(double fallbackX, double fallbackY) {
        try {
            if (pointerRobot == null) {
                pointerRobot = new Robot();
            }
            Point2D position = pointerRobot.getMousePosition();
            if (position != null && Double.isFinite(position.getX()) && Double.isFinite(position.getY())) {
                return position;
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Robot 不可用时走下面的兜底。
        }
        try {
            Point awt = MouseInfo.getPointerInfo() == null ? null
                    : MouseInfo.getPointerInfo().getLocation();
            if (awt != null) {
                return new Point2D(awt.x, awt.y);
            }
        } catch (RuntimeException ignored) {
            // 继续退回事件自带坐标。
        }
        return new Point2D(fallbackX, fallbackY);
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
        runOnFx(this::hideMenu);
    }

    /** FX 线程：收起并丢弃右键菜单（托盘被移除时清理窗口）。 */
    private void hideMenu() {
        if (trayMenu != null) {
            trayMenu.hide();
        }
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
}
