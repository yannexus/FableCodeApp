package com.fablecode.ui;

import com.fable.components.FTitleBar;
import com.fable.core.FableUI;
import com.fable.components.TitleBarSlotPosition;
import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.ui.workbench.StatusBar;
import com.fablecode.ui.workbench.TitleBarStrip;
import com.fablecode.ui.workbench.WorkbenchMetrics;
import com.fablecode.ui.workbench.WorkbenchPanel;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * 主窗口：自绘标题栏 + 工作台骨架 + 状态栏。
 *
 * <p>窗口只做装配与关闭编排：主题由 {@code FableCodeTheme} 在更早阶段安装，日志由
 * {@code App} 初始化。关闭时必须显式退出进程——FableUI 的自定义关闭按钮只会
 * {@code dispose()}，不写退出逻辑会留下后台线程。</p>
 */
public final class FableCodeWindow {

    /** 主窗口。 */
    private final JFrame frame = new JFrame();

    /** 工作台骨架。 */
    private final WorkbenchPanel workbench = new WorkbenchPanel();

    /** 状态栏。 */
    private final StatusBar statusBar;

    /** 关闭是否已执行，避免重复清理。 */
    private boolean closed;

    /**
     * 创建主窗口。
     */
    public FableCodeWindow() {
        statusBar = new StatusBar(null, null, this::toggleSourceControl);
        FStack root = new FStack(FStackDirection.VERTICAL, 0);
        root.setOpaque(true);
        root.addGrowing(workbench);
        root.add(statusBar);

        frame.setTitle(I18n.get(I18nKeys.APP_NAME));
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.setContentPane(root);
        frame.setMinimumSize(new Dimension(WorkbenchMetrics.MIN_WINDOW_WIDTH,
                WorkbenchMetrics.MIN_WINDOW_HEIGHT));
        frame.setSize(WorkbenchMetrics.WINDOW_WIDTH, WorkbenchMetrics.WINDOW_HEIGHT);
        frame.setLocationRelativeTo(null);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                shutdown();
            }

            @Override
            public void windowClosed(WindowEvent event) {
                shutdown();
            }
        });
        installTitleBar();
        syncStatusBar();
    }

    /**
     * 装配标题栏：清空默认标题文字，左侧放项目切换与会话摘要。
     */
    private void installTitleBar() {
        FTitleBar titleBar = FableUI.controllerOf(frame).getTitleBar();
        titleBar.setTitleText("");
        // 原型要求左内容从 8px 开始；框架默认会为「图标 + 标题」预留一段空白，
        // 因此接管整个内容区自行排布（窗口控制按钮仍由框架提供）。
        TitleBarStrip strip = new TitleBarStrip();
        strip.setBorder(BorderFactory.createEmptyBorder(0, TitleBarStrip.LEADING_PADDING, 0, 0));
        titleBar.addAccessoryComponent(strip, TitleBarSlotPosition.LEFT);
        titleBar.markInteractiveContent(strip);
    }

    /**
     * 切换右侧 Git 面板。
     */
    private void toggleSourceControl() {
        workbench.setSourceControlVisible(!workbench.isSourceControlVisible());
        syncStatusBar();
    }

    /**
     * 同步状态栏：任务状态 + 辅助面板开合状态。
     */
    private void syncStatusBar() {
        statusBar.setStatus(I18n.get(I18nKeys.UI_STATUS_READY), StatusBar.State.IDLE);
        statusBar.setToggles(false, false, workbench.isSourceControlVisible());
    }

    /**
     * 显示窗口。
     */
    public void show() {
        frame.setVisible(true);
    }

    /**
     * 关闭窗口并结束进程（幂等）。
     */
    private void shutdown() {
        if (closed) {
            return;
        }
        closed = true;
        AppLog.info(LogChannel.APP, "ui_closing");
        frame.dispose();
        System.exit(0);
    }
}
