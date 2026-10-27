package com.fablecode.ui.workbench;

import com.fable.components.FSplitter;
import com.fable.components.FSplitterPanel;
import com.fable.layout.FMain;
import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fable.layout.FStackLayout;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JPanel;
import java.util.List;

/**
 * 工作台骨架：左活动栏 + 左内容面板 + 中央区 + 右 Git 面板 + 右活动栏。
 *
 * <p>左右面板用框架 {@link FSplitter} 承载：宽度可拖（左 220–360、右 240–400）、折叠时
 * 面板实例保留并记住宽度、相邻分隔条自动隐藏，因此开合不会重建中央区（§3.3）。
 * 两侧状态独立：左侧只由活动栏控制，右侧只由源码管理按钮控制；默认左开、右收。</p>
 */
public final class WorkbenchPanel extends JPanel {

    /** 左侧活动栏。 */
    private final ActivityBar leftBar;

    /** 右侧活动栏。 */
    private final ActivityBar rightBar;

    /** 三栏分割器（左面板 / 中央 / Git）。 */
    private final transient FSplitter splitter = new FSplitter(FStackDirection.HORIZONTAL);

    /** 左侧面板（256，可折叠）。 */
    private final transient FSplitterPanel leftPanel;

    /** 右侧 Git 面板（288，默认折叠）。 */
    private final transient FSplitterPanel gitPanel;

    /** 工作区视图。 */
    private final transient WorkspacePanel workspacePanel = new WorkspacePanel();

    /** 会话列表视图。 */
    private final transient SessionsPanel sessionsPanel = new SessionsPanel();

    /** 左侧当前选中工具项；null 表示左侧面板已收起。 */
    private transient ActivityTool leftActive = ActivityTool.WORKSPACE;

    /** 右侧 Git 面板是否展开。 */
    private transient boolean rightVisible;

    /**
     * 创建并装配工作台。
     */
    public WorkbenchPanel() {
        super(new FStackLayout(FStackDirection.HORIZONTAL, 0));
        setOpaque(true);
        setBackground(FableCodeTokens.CANVAS);

        leftBar = new ActivityBar(ActivityBar.Side.LEFT,
                List.of(ActivityTool.WORKSPACE, ActivityTool.SESSIONS),
                List.of(ActivityTool.SETTINGS), this::onLeftToolSelected);
        rightBar = new ActivityBar(ActivityBar.Side.RIGHT,
                List.of(ActivityTool.SOURCE_CONTROL), List.of(), this::onRightToolSelected);

        FStack leftContent = new FStack(FStackDirection.VERTICAL, 0);
        leftContent.setOpaque(true);
        leftContent.setBackground(FableCodeTokens.SURFACE);
        leftContent.add(workspacePanel);
        leftContent.setGrow(workspacePanel, true);
        leftContent.add(sessionsPanel);
        leftContent.setGrow(sessionsPanel, true);
        sessionsPanel.setVisible(false);

        leftPanel = new FSplitterPanel(leftContent)
                .setPanelSize(WorkbenchMetrics.LEFT_PANEL_WIDTH)
                .setMin(WorkbenchMetrics.LEFT_PANEL_MIN_WIDTH)
                .setMax(WorkbenchMetrics.LEFT_PANEL_MAX_WIDTH);

        FMain centerHost = new FMain();
        centerHost.setMainPadding(0);
        centerHost.setOpaque(false);
        centerHost.addGrowing(new CenterPanel());
        FSplitterPanel centerPanel = new FSplitterPanel(centerHost).setMin(480);

        gitPanel = new FSplitterPanel(new GitPanel())
                .setPanelSize(WorkbenchMetrics.RIGHT_PANEL_WIDTH)
                .setMin(WorkbenchMetrics.RIGHT_PANEL_MIN_WIDTH)
                .setMax(WorkbenchMetrics.RIGHT_PANEL_MAX_WIDTH);

        // 紧凑分隔条：视觉只占 1px（与原型分割线一致），拖拽命中区仍保留 6px。
        splitter.setCompactBars(true);
        splitter.addPanel(leftPanel);
        splitter.addPanel(centerPanel);
        splitter.addPanel(gitPanel);
        splitter.setPanelCollapsed(gitPanel, true);

        add(leftBar);
        add(splitter);
        add(rightBar);

        FStackLayout.applyGrow(splitter, true);
        leftBar.setActive(ActivityTool.WORKSPACE);
    }

    /**
     * 左侧工具项被点击：再次点击当前项收起，点击其他项只切换左侧视图。
     *
     * @param tool 工具项
     */
    private void onLeftToolSelected(ActivityTool tool) {
        if (tool == ActivityTool.SETTINGS) {
            // 设置页在 M4 提供；此阶段不伪造页面，只保持原选中态。
            leftBar.setActive(leftActive);
            return;
        }
        boolean collapsing = tool == leftActive && !leftPanel.isCollapsed();
        if (collapsing) {
            splitter.setPanelCollapsed(leftPanel, true);
            leftActive = null;
            leftBar.setActive(null);
        } else {
            leftActive = tool;
            splitter.setPanelCollapsed(leftPanel, false);
            workspacePanel.setVisible(tool == ActivityTool.WORKSPACE);
            sessionsPanel.setVisible(tool == ActivityTool.SESSIONS);
            leftBar.setActive(tool);
        }
        splitter.revalidate();
        splitter.repaint();
    }

    /**
     * 右侧工具项被点击：切换 Git 面板开合。
     *
     * @param tool 工具项
     */
    private void onRightToolSelected(ActivityTool tool) {
        if (tool == ActivityTool.SOURCE_CONTROL) {
            setSourceControlVisible(!rightVisible);
        }
    }

    /**
     * 设置 Git 面板可见性，并同步右侧活动栏选中态。
     *
     * @param visible 是否可见
     */
    public void setSourceControlVisible(boolean visible) {
        this.rightVisible = visible;
        splitter.setPanelCollapsed(gitPanel, !visible);
        rightBar.setActive(visible ? ActivityTool.SOURCE_CONTROL : null);
        splitter.revalidate();
        splitter.repaint();
    }

    /**
     * 取 Git 面板当前可见性。
     *
     * @return true 表示展开
     */
    public boolean isSourceControlVisible() {
        return rightVisible;
    }
}
