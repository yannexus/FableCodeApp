package com.fablecode.ui.diagnostics;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.ToolButton;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;

/**
 * 底部辅助抽屉：Activity / Output / Logs 三个页签 + 收起按钮（原型 {@code .drawer}）。
 *
 * <p>默认收起（§3.2），展开高度取 {@link WorkbenchMetrics#DRAWER_HEIGHT}。三个页各自保留滚动
 * 位置与过滤状态：只切换可见性，不销毁也不重建页面，因此关掉再打开不会丢上下文。</p>
 *
 * <p>开合不抢输入焦点（§11.3）：本类只做显示/隐藏与 {@code revalidate}，不调用
 * {@code requestFocus}；焦点仍留在输入器里，用户想进抽屉时再 Tab 过去。</p>
 */
public final class DrawerPanel extends FStack {

    /** 页签按钮。 */
    private final transient List<DrawerTabButton> tabButtons = new ArrayList<>();

    /** 活动页。 */
    private final transient ActivityPane activityPane = new ActivityPane();

    /** 输出页。 */
    private final transient OutputPane outputPane = new OutputPane();

    /** 日志页。 */
    private final transient LogsPane logsPane = new LogsPane();

    /** 活动页的滚动容器。 */
    private final transient JScrollPane activityScroll;

    /** 页签容器（用于切换激活态）。 */
    private final transient FStack head;

    /** 当前激活页签。 */
    private transient DrawerTab activeTab = DrawerTab.ACTIVITY;

    /** 是否展开。 */
    private transient boolean open;

    /** 开合状态变化回调（状态栏按钮同步用）。 */
    private transient Runnable onVisibilityChanged;

    /**
     * 创建抽屉（默认收起）。
     */
    public DrawerPanel() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(true);
        setBackground(FableCodeTokens.surface());
        // 抽屉与上方内容之间只有一条 1px 分割线（原型 border-top）。
        setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, FableCodeTokens.border()));

        activityScroll = new JScrollPane(activityPane, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        activityScroll.setBorder(BorderFactory.createEmptyBorder());
        activityScroll.setOpaque(false);
        activityScroll.getViewport().setOpaque(false);
        activityScroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ACTIVITY_ROW_HEIGHT);

        head = createHead();
        add(head);

        add(activityScroll);
        setGrow(activityScroll, true);
        add(outputPane);
        setGrow(outputPane, true);
        add(logsPane);
        setGrow(logsPane, true);

        showPane(activeTab);
        setVisible(false);
    }

    /**
     * 展开并切到指定页签。
     *
     * @param tab 页签
     */
    public void open(DrawerTab tab) {
        this.activeTab = tab == null ? DrawerTab.ACTIVITY : tab;
        open = true;
        setVisible(true);
        showPane(activeTab);
        if (activeTab == DrawerTab.LOGS) {
            logsPane.refresh();
        }
        revalidate();
        repaint();
        notifyVisibilityChanged();
    }

    /**
     * 收起抽屉。
     */
    public void close() {
        if (!open) {
            return;
        }
        open = false;
        setVisible(false);
        revalidate();
        repaint();
        notifyVisibilityChanged();
    }

    /**
     * 切换到指定页签；若已在该页签则收起（状态栏按钮的开关语义）。
     *
     * @param tab 页签
     */
    public void toggle(DrawerTab tab) {
        if (open && activeTab == tab) {
            close();
        } else {
            open(tab);
        }
    }

    /**
     * 是否展开。
     *
     * @return true 表示展开
     */
    public boolean isOpen() {
        return open;
    }

    /**
     * 当前激活页签。
     *
     * @return 页签
     */
    public DrawerTab activeTab() {
        return activeTab;
    }

    /**
     * 活动页。
     *
     * @return 活动页
     */
    public ActivityPane activity() {
        return activityPane;
    }

    /**
     * 输出页。
     *
     * @return 输出页
     */
    public OutputPane output() {
        return outputPane;
    }

    /**
     * 日志页。
     *
     * @return 日志页
     */
    public LogsPane logs() {
        return logsPane;
    }

    /**
     * 整体替换活动列表。
     *
     * @param entries 活动条目
     */
    public void setActivityItems(List<ActivityEntry> entries) {
        activityPane.setItems(entries);
    }

    /**
     * 注册开合状态变化回调。
     *
     * @param listener 回调；null 表示取消
     */
    public void onVisibilityChanged(Runnable listener) {
        this.onVisibilityChanged = listener;
    }

    /**
     * 创建标签栏：三个页签 + 右侧收起按钮。
     *
     * @return 标签栏
     */
    private FStack createHead() {
        FStack bar = new FStack(FStackDirection.HORIZONTAL, 0);
        bar.setOpaque(true);
        bar.setBackground(FableCodeTokens.surface());
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(0, 4, 0, 8)));
        bar.setPreferredSize(new Dimension(0, WorkbenchMetrics.DRAWER_HEAD_HEIGHT));

        for (DrawerTab tab : DrawerTab.values()) {
            DrawerTabButton button = new DrawerTabButton(tab, this::open);
            button.setActive(tab == activeTab);
            tabButtons.add(button);
            bar.add(button, FStackAlignment.CENTER);
        }

        JLabel spacer = new JLabel();
        bar.add(spacer);
        bar.setGrow(spacer, true);

        ToolButton collapse = new ToolButton(IconName.CHEVRON_DOWN, I18n.get(I18nKeys.UI_DRAWER_COLLAPSE));
        collapse.addActionListener(event -> close());
        bar.add(collapse, FStackAlignment.CENTER);
        return bar;
    }

    /**
     * 切换可见页并同步页签激活态。
     *
     * @param tab 目标页签
     */
    private void showPane(DrawerTab tab) {
        activityScroll.setVisible(tab == DrawerTab.ACTIVITY);
        outputPane.setVisible(tab == DrawerTab.OUTPUT);
        logsPane.setVisible(tab == DrawerTab.LOGS);
        for (int index = 0; index < tabButtons.size(); index++) {
            tabButtons.get(index).setActive(DrawerTab.values()[index] == tab);
        }
        head.repaint();
    }

    /**
     * 通知开合状态变化。
     */
    private void notifyVisibilityChanged() {
        if (onVisibilityChanged != null) {
            onVisibilityChanged.run();
        }
    }

    @Override
    public Dimension getPreferredSize() {
        return open ? new Dimension(0, WorkbenchMetrics.DRAWER_HEIGHT) : new Dimension(0, 0);
    }

    @Override
    public Dimension getMinimumSize() {
        return open ? new Dimension(0, WorkbenchMetrics.DRAWER_HEIGHT) : new Dimension(0, 0);
    }
}
