package com.fablecode.ui;

import com.fable.components.FTextSurface;
import com.fable.components.FTitleBar;
import com.fable.core.FableUI;
import com.fable.components.TitleBarSlotPosition;
import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogSystem;
import com.fablecode.ui.conversation.ConversationState;
import com.fablecode.ui.diagnostics.DrawerTab;
import com.fablecode.ui.fixture.PreviewScenario;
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

    /** 标题栏内容（项目切换 + 会话摘要）。 */
    private transient TitleBarStrip titleStrip;

    /** 关闭是否已执行，避免重复清理。 */
    private boolean closed;

    /**
     * 创建主窗口。
     */
    public FableCodeWindow() {
        this(PreviewScenario.NONE);
    }

    /**
     * 创建主窗口，并按需加载 UI 评审预览场景。
     *
     * @param scenario 预览场景；{@link PreviewScenario#NONE} 表示生产路径
     */
    public FableCodeWindow(PreviewScenario scenario) {
        statusBar = new StatusBar(this::toggleLogsDrawer, this::toggleActivityDrawer,
                this::toggleSourceControl);
        FStack root = new FStack(FStackDirection.VERTICAL, 0);
        root.setOpaque(true);
        root.addGrowing(workbench);
        root.add(statusBar);

        frame.setTitle(I18n.get(I18nKeys.APP_NAME));
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        // 文字抗锯齿由框架的根容器统一设置一次，整个窗口的子孙组件通过 Graphics 继承。
        frame.setContentPane(new FTextSurface(root));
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
        syncPanelToggles();
        syncLogsNotice();
        // 会话状态变化时同步标题栏与状态栏，避免上下显示不同状态。
        workbench.center().onStateChanged(this::onConversationStateChanged);
        // 抽屉开合后同步状态栏按钮的激活态（Logs / Activity）。
        workbench.center().onDrawerChanged(this::syncPanelToggles);
        // 设置页开合时状态栏改为「Settings · 分区」，回到聊天再交还给会话状态。
        workbench.centerHost().settings().onSectionChanged(section ->
                statusBar.setStatus(com.fablecode.ui.settings.SettingsView.statusText(section),
                        StatusBar.State.READY));
        workbench.centerHost().onSettingsVisibilityChanged(visible -> {
            if (!visible) {
                onConversationStateChanged(currentConversationState());
            }
            syncPanelToggles();
        });
        // 输入器的「Manage agents…」跳到设置页 Agents 分区（§6.3）。
        workbench.center().composer().addManageAgentsListener(
                () -> workbench.openSettings(com.fablecode.ui.settings.SettingsSection.AGENTS));
        applyPreview(scenario);
    }

    /**
     * 取聊天视图当前持有的会话状态（用于从设置页返回时恢复状态栏）。
     *
     * <p>状态由聊天视图单点持有；这里不额外缓存一份，避免两处状态漂移。</p>
     *
     * @return 会话状态
     */
    private ConversationState currentConversationState() {
        return workbench.center().state();
    }

    /**
     * 加载 UI 评审预览场景（仅开发期使用，生产启动传入 {@link PreviewScenario#NONE}）。
     *
     * @param scenario 预览场景
     */
    private void applyPreview(PreviewScenario scenario) {
        if (scenario == null || !scenario.isActive()) {
            return;
        }
        workbench.center().setSessionTitle(scenario.title());
        workbench.center().setItems(scenario.items());
        // 抽屉只在预览里装载模拟数据；生产路径保持空列表与真实日志。
        workbench.center().drawer().setActivityItems(com.fablecode.ui.fixture.DrawerFixtures.activity());
        workbench.center().drawer().output().setOutput(com.fablecode.ui.fixture.DrawerFixtures.output());
        if (scenario.drawerTab() != null) {
            workbench.center().drawer().open(scenario.drawerTab());
        }
        if (scenario.state() != null) {
            workbench.center().setState(scenario.state());
            onConversationStateChanged(scenario.state());
        }
        // 设置页场景：装模拟配置并直接切到对应分区。
        if (scenario.settingsSection() != null) {
            applySettingsPreview(scenario);
            workbench.openSettings(scenario.settingsSection());
        }
        AppLog.info(LogChannel.APP, "ui_preview_scenario name={0}", scenario.name());
    }

    /**
     * 装入设置页的模拟数据（仅预览用；生产路径保持真实路径与空表格）。
     */
    private void applySettingsPreview(PreviewScenario scenario) {
        var settings = workbench.centerHost().settings();
        boolean readOnly = scenario.settingsReadOnly();
        settings.agents().setConfigPath(com.fablecode.ui.fixture.SettingsFixtures.CONFIG_PATH,
                true, readOnly);
        settings.agents().setAgents(scenario.settingsEmpty()
                ? java.util.List.of() : com.fablecode.ui.fixture.SettingsFixtures.AGENTS);
        if (!scenario.settingsEmpty()) {
            settings.agents().selectAgent("opencode");
        }
        if (scenario.settingsDirty()) {
            settings.agents().markDirty();
        }
        settings.logging().setLogDirectory(com.fablecode.ui.fixture.SettingsFixtures.LOG_DIRECTORY);
        settings.about().setRuntimeInfo(
                com.fablecode.ui.fixture.SettingsFixtures.VERSION,
                com.fablecode.ui.fixture.SettingsFixtures.RUNTIME,
                com.fablecode.ui.fixture.SettingsFixtures.PLATFORM,
                com.fablecode.ui.fixture.SettingsFixtures.CONFIG_PATH,
                com.fablecode.ui.fixture.SettingsFixtures.LOG_DIRECTORY,
                I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE_VALUE));
        settings.about().setLicenses(com.fablecode.ui.fixture.SettingsFixtures.LICENSES);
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
        this.titleStrip = strip;
        strip.setBorder(BorderFactory.createEmptyBorder(0, TitleBarStrip.LEADING_PADDING, 0, 0));
        // 标题栏的文字抗锯齿已由 FTitleBar 自己在绘制入口统一处理（框架 0.1.2），
        // 这里直接塞组件即可，不需要再包一层。
        titleBar.addAccessoryComponent(strip, TitleBarSlotPosition.LEFT);
        titleBar.markInteractiveContent(strip);
    }

    /**
     * 会话状态变化：标题栏摘要与状态栏文案一起刷新。
     *
     * @param state 新状态
     */
    private void onConversationStateChanged(ConversationState state) {
        if (titleStrip != null) {
            titleStrip.setSession(workbench.center().sessionTitle(),
                    workbench.center().agentName(), I18n.get(state.labelKey()),
                    stateColorOf(state));
        }
        statusBar.setStatus(I18n.get(state.labelKey()), statusStateOf(state));
    }

    /**
     * 会话状态到状态栏语义的映射（标题栏、会话头、状态栏三处必须同色）。
     *
     * @param state 会话状态
     * @return 状态栏语义
     */
    private static StatusBar.State statusStateOf(ConversationState state) {
        if (state.isTaskActive()) {
            return StatusBar.State.BUSY;
        }
        return switch (state) {
            case NO_SESSION -> StatusBar.State.IDLE;
            case FAILED -> StatusBar.State.FAILED;
            default -> StatusBar.State.READY;
        };
    }

    /**
     * 标题栏状态点颜色：与会话头保持同一套语义色。
     *
     * @param state 会话状态
     * @return 颜色
     */
    private static java.awt.Color stateColorOf(ConversationState state) {
        return switch (state) {
            case NO_SESSION -> com.fablecode.ui.theme.FableCodeTokens.borderStrong();
            case READY -> com.fablecode.ui.theme.FableCodeTokens.success();
            case RUNNING, WAITING_APPROVAL, CANCELLING ->
                    com.fablecode.ui.theme.FableCodeTokens.warning();
            case FAILED -> com.fablecode.ui.theme.FableCodeTokens.danger();
        };
    }

    /**
     * 切换右侧 Git 面板。
     */
    private void toggleSourceControl() {
        workbench.setSourceControlVisible(!workbench.isSourceControlVisible());
        syncPanelToggles();
    }

    /**
     * 状态栏 Logs 按钮：打开 / 收起抽屉的日志页。
     */
    private void toggleLogsDrawer() {
        workbench.center().drawer().toggle(DrawerTab.LOGS);
    }

    /**
     * 打开日志页（常驻提示的跳转目标；已经是日志页打开时就保持不动）。
     */
    private void showLogsDrawer() {
        workbench.center().drawer().open(DrawerTab.LOGS);
    }

    /**
     * 同步「日志不可写」常驻提示。
     *
     * <p>日志落盘失败属于功能降级而不是致命错误：窗口照常可用，但用户必须一直看得见，
     * 且能一键跳到日志页看详情（{@code UI_DESIGN.md} §10）。</p>
     */
    private void syncLogsNotice() {
        statusBar.setNotice(LogSystem.isWritable()
                ? null : I18n.get(I18nKeys.UI_STATUS_LOGS_UNWRITABLE), this::showLogsDrawer);
    }

    /**
     * 状态栏 Activity 按钮：打开 / 收起抽屉的活动页。
     */
    private void toggleActivityDrawer() {
        workbench.center().drawer().toggle(DrawerTab.ACTIVITY);
    }

    /**
     * 同步辅助面板的开合状态到状态栏按钮。
     *
     * <p>只动开合指示，不碰状态文本：状态文本由会话状态单点驱动，早前在这里顺手重置
     * 会把「运行中」刷回「就绪」。</p>
     */
    private void syncPanelToggles() {
        var drawer = workbench.center().drawer();
        statusBar.setToggles(drawer.isOpen() && drawer.activeTab() == DrawerTab.LOGS,
                drawer.isOpen() && drawer.activeTab() == DrawerTab.ACTIVITY,
                workbench.isSourceControlVisible());
    }

    /**
     * 取工作台（供应用层接线工作区、会话与抽屉）。
     *
     * @return 工作台
     */
    public WorkbenchPanel workbench() {
        return workbench;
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
