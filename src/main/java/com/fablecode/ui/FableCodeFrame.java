package com.fablecode.ui;

import com.fable.components.FButtonUI;
import com.fable.components.FFileDialogs;
import com.fable.components.FSplitter;
import com.fable.components.FSplitterPanel;
import com.fable.components.FText;
import com.fable.components.FDivider;
import com.fable.config.FableControlSize;
import com.fable.layout.FContainer;
import com.fable.layout.FFooter;
import com.fable.layout.FHeader;
import com.fable.layout.FMain;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.git.GitStatus;
import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * FableCode 主窗口。
 *
 * <p>采用 IDE 工作台布局：左右活动栏 + 左右可调面板 + 持久中央工作区。左侧在
 * Workspace 与 Agent Session 之间切换；右侧展示 Git；中央对话区底部保留可折叠的
 * 活动/日志面板。</p>
 */
public final class FableCodeFrame {

    /** 主窗口初始尺寸。 */
    private static final Dimension INITIAL_SIZE = new Dimension(1440, 900);

    /** 主窗口最小尺寸。 */
    private static final Dimension MINIMUM_SIZE = new Dimension(1120, 700);

    /** 左侧面板初始宽度。 */
    private static final int LEFT_PANEL_WIDTH = 280;

    /** 左侧面板最小宽度。 */
    private static final int LEFT_PANEL_MIN_WIDTH = 200;

    /** 左侧面板最大宽度。 */
    private static final int LEFT_PANEL_MAX_WIDTH = 420;

    /** 右侧面板初始宽度。 */
    private static final int RIGHT_PANEL_WIDTH = 280;

    /** 右侧面板最小宽度。 */
    private static final int RIGHT_PANEL_MIN_WIDTH = 220;

    /** 右侧面板最大宽度。 */
    private static final int RIGHT_PANEL_MAX_WIDTH = 420;

    /** 中央工作区最小宽度。 */
    private static final int CENTER_MIN_WIDTH = 360;

    /** 主窗口。 */
    private final JFrame frame = new JFrame(I18n.get(I18nKeys.APP_NAME));

    /** 工作区路径输入框。 */
    private final JTextField workspaceField = new JTextField();

    /** 打开按钮。 */
    private final JButton openButton = new JButton(I18n.get(I18nKeys.UI_OPEN_WORKSPACE));

    /** 浏览按钮。 */
    private final JButton browseButton = new JButton(I18n.get(I18nKeys.UI_BROWSE));

    /** 工作区文件树。 */
    private final WorkspaceTree workspaceTree = new WorkspaceTree();

    /** 左侧分支快捷条。 */
    private final JButton branchButton = new JButton(I18n.get(I18nKeys.UI_BRANCH_LOADING));

    /** 对话面板。 */
    private final ChatPanel chatPanel;

    /** 底部活动/日志面板。 */
    private final BottomPanel bottomPanel = new BottomPanel();

    /** 左侧 Agent 会话面板。 */
    private final AgentSessionPanel agentPanel;

    /** 右侧 Git 面板。 */
    private final GitPanel gitPanel = new GitPanel();

    /** 状态栏文本。 */
    private final FText statusLabel = new FText(I18n.get(I18nKeys.UI_STATUS_READY));

    /** 底部面板显示/隐藏按钮。 */
    private final JButton bottomToggleButton = new JButton(I18n.get(I18nKeys.UI_BOTTOM_HIDE));

    /** 左侧面板宿主。 */
    private final FStack leftHost = new FStack(0);

    /** 工作区面板。 */
    private final FStack workspacePanel;

    /** 中央工作区，跨左右面板切换复用。 */
    private final FStack centerPanel;

    /** 左侧活动栏。 */
    private ActivityBar leftActivityBar;

    /** 右侧活动栏。 */
    private ActivityBar rightActivityBar;

    /** 左侧 Workspace 活动按钮。 */
    private JToggleButton workspaceActivityButton;

    /** 左侧 Agent Session 活动按钮。 */
    private JToggleButton agentActivityButton;

    /** 右侧 Git 活动按钮。 */
    private JToggleButton gitActivityButton;

    /** 中央主区域。 */
    private FMain main;

    /** 当前工作台分割器。 */
    private FSplitter workbench;

    /** 左侧内容面板是否展开。 */
    private boolean leftPanelVisible = true;

    /** 右侧内容面板是否展开。 */
    private boolean rightPanelVisible = true;

    /** 左侧当前是否显示 Workspace。 */
    private boolean leftShowsWorkspace = true;

    /** 左侧面板当前宽度（收起后恢复）。 */
    private int leftPanelWidth = LEFT_PANEL_WIDTH;

    /** 右侧面板当前宽度（收起后恢复）。 */
    private int rightPanelWidth = RIGHT_PANEL_WIDTH;

    /** ACP 控制器。 */
    private final AcpChatController controller;

    /** 只读 Git 状态服务。 */
    private final GitService gitService = new GitService();

    /** Git 状态读取执行器。 */
    private final ExecutorService gitExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "fablecode-ui-git");
        thread.setDaemon(true);
        return thread;
    });

    /** 关闭幂等标记。 */
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    /** 底部面板是否可见。 */
    private boolean bottomVisible = true;

    /**
     * 创建主窗口。
     */
    public FableCodeFrame() {
        chatPanel = new ChatPanel(this::sendMessage, this::stopMessage);
        controller = new AcpChatController(new UiListener());
        agentPanel = new AgentSessionPanel(this::newSession);
        workspacePanel = createWorkspacePanel();
        centerPanel = createCenterPanel();
        leftActivityBar = createLeftActivityBar();
        rightActivityBar = createRightActivityBar();
        configureFrame();
        frame.setContentPane(createContent());
    }

    /**
     * 显示窗口并打开当前目录。
     */
    public void show() {
        frame.setVisible(true);
        Path initial = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        openWorkspace(initial);
        SwingUtilities.invokeLater(chatPanel::focusInput);
    }

    /**
     * 关闭窗口；实际的 ACP 清理由窗口关闭监听器执行。
     */
    public void close() {
        frame.dispose();
    }

    /**
     * 配置窗口属性。
     */
    private void configureFrame() {
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setSize(INITIAL_SIZE);
        frame.setMinimumSize(MINIMUM_SIZE);
        frame.setLocationRelativeTo(null);
        workspaceField.setToolTipText(I18n.get(I18nKeys.UI_WORKSPACE_PLACEHOLDER));
        workspaceField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(com.fable.core.FableUI.getThemeColors().controlBorderColor()),
                BorderFactory.createEmptyBorder(2, 8, 2, 8)));
        workspaceField.addActionListener(event -> openWorkspaceFromField());
        browseButton.addActionListener(event -> browseWorkspace());
        FButtonUI.setType(openButton, FButtonUI.FButtonType.PRIMARY);
        openButton.addActionListener(event -> openWorkspaceFromField());

        branchButton.setHorizontalAlignment(SwingConstants.LEFT);
        branchButton.setIcon(new ActivityIcon(ActivityIcon.Kind.GIT));
        branchButton.setToolTipText(I18n.get(I18nKeys.UI_BRANCH_SWITCH_LATER));
        branchButton.addActionListener(event ->
                chatPanel.appendNotice(I18nKeys.UI_BRANCH_SWITCH_LATER));
        branchButton.setVisible(false);

        bottomToggleButton.addActionListener(event -> toggleBottomPanel());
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
    }

    /**
     * 创建内容面板。
     *
     * @return 内容面板
     */
    private FContainer createContent() {
        FContainer page = new FContainer();
        page.add(createHeader());

        main = new FMain();
        workbench = createWorkbench();
        main.addGrowing(workbench);
        page.add(main);
        page.add(createFooter());
        return page;
    }

    /**
     * 创建左侧活动栏、双侧面板与中央工作区。
     *
     * @return 工作台分割器
     */
    private FSplitter createWorkbench() {
        FSplitter splitter = new FSplitter(FStackDirection.HORIZONTAL);
        splitter.addPanel(new FSplitterPanel(leftActivityBar)
                .setPanelSize(ActivityBar.WIDTH)
                .setMin(ActivityBar.WIDTH)
                .setMax(ActivityBar.WIDTH)
                .setResizable(false));
        if (leftPanelVisible) {
            splitter.addPanel(new FSplitterPanel(createLeftPanel())
                    .setPanelSize(leftPanelWidth)
                    .setMin(LEFT_PANEL_MIN_WIDTH)
                    .setMax(LEFT_PANEL_MAX_WIDTH));
        }
        splitter.addPanel(new FSplitterPanel(centerPanel)
                .setMin(CENTER_MIN_WIDTH));
        if (rightPanelVisible) {
            splitter.addPanel(new FSplitterPanel(createRightPanel())
                    .setPanelSize(rightPanelWidth)
                    .setMin(RIGHT_PANEL_MIN_WIDTH)
                    .setMax(RIGHT_PANEL_MAX_WIDTH));
        }
        splitter.addPanel(new FSplitterPanel(rightActivityBar)
                .setPanelSize(ActivityBar.WIDTH)
                .setMin(ActivityBar.WIDTH)
                .setMax(ActivityBar.WIDTH)
                .setResizable(false));
        return splitter;
    }

    /**
     * 重建工作台，用于展开/收起左右内容面板。
     */
    private void rebuildWorkbench() {
        if (leftHost.getWidth() > 0) {
            leftPanelWidth = leftHost.getWidth();
        }
        if (gitPanel.getWidth() > 0) {
            rightPanelWidth = gitPanel.getWidth();
        }
        FSplitter previous = workbench;
        FSplitter next = createWorkbench();
        main.remove(previous);
        main.addGrowing(next);
        workbench = next;
        main.revalidate();
        main.repaint();
    }

    /**
     * 创建头部工具栏。
     *
     * @return 头部
     */
    private FHeader createHeader() {
        FHeader header = new FHeader();
        header.setBorder(BorderFactory.createEmptyBorder(4, 14, 4, 14));
        FText title = new FText(I18n.get(I18nKeys.APP_NAME));
        title.setControlSize(FableControlSize.DEFAULT);
        header.add(title, FStackAlignment.CENTER);
        FDivider divider = new FDivider();
        divider.setOrientation(SwingConstants.VERTICAL);
        header.add(divider, FStackAlignment.CENTER);

        header.addGrowing(workspaceField);
        header.setAlignment(workspaceField, FStackAlignment.CENTER);
        header.add(browseButton, FStackAlignment.CENTER);
        header.add(openButton, FStackAlignment.CENTER);
        return header;
    }

    /**
     * 创建左侧活动栏。
     *
     * @return 活动栏
     */
    private ActivityBar createLeftActivityBar() {
        ActivityBar bar = new ActivityBar();
        workspaceActivityButton = bar.addItem(ActivityIcon.Kind.WORKSPACE,
                I18n.get(I18nKeys.UI_ACTIVITY_WORKSPACE));
        workspaceActivityButton.setSelected(true);
        workspaceActivityButton.addActionListener(event -> toggleLeftPanel(true));

        agentActivityButton = bar.addItem(ActivityIcon.Kind.AGENT,
                I18n.get(I18nKeys.UI_ACTIVITY_AGENT));
        agentActivityButton.addActionListener(event -> toggleLeftPanel(false));

        bar.addSpacer();
        bar.addAction(ActivityIcon.Kind.SETTINGS, I18n.get(I18nKeys.UI_ACTIVITY_SETTINGS))
                .addActionListener(event -> chatPanel.appendNotice(I18nKeys.UI_SETTINGS_LATER));
        return bar;
    }

    /**
     * 创建右侧活动栏。
     *
     * @return 活动栏
     */
    private ActivityBar createRightActivityBar() {
        ActivityBar bar = new ActivityBar();
        gitActivityButton = bar.addItem(ActivityIcon.Kind.GIT,
                I18n.get(I18nKeys.UI_ACTIVITY_GIT));
        gitActivityButton.setSelected(true);
        gitActivityButton.addActionListener(event -> toggleRightPanel());
        return bar;
    }

    /**
     * 创建左侧面板宿主。
     *
     * @return 宿主
     */
    private FStack createLeftPanel() {
        leftHost.addGrowing(workspacePanel);
        leftHost.addGrowing(agentPanel);
        workspacePanel.setVisible(leftShowsWorkspace);
        agentPanel.setVisible(!leftShowsWorkspace);
        return leftHost;
    }

    /**
     * 创建工作区面板。
     *
     * @return 工作区面板
     */
    private FStack createWorkspacePanel() {
        FStack panel = new FStack(10);
        panel.setBorder(BorderFactory.createEmptyBorder(12, 10, 10, 10));
        panel.add(branchButton, FStackAlignment.START);

        JScrollPane treeScroll = new JScrollPane(workspaceTree);
        treeScroll.setBorder(BorderFactory.createEmptyBorder());
        panel.addGrowing(treeScroll);
        return panel;
    }

    /**
     * 创建中央工作区。
     *
     * @return 中央工作区
     */
    private FStack createCenterPanel() {
        FStack panel = new FStack(8);
        panel.addGrowing(chatPanel);
        panel.add(bottomPanel);
        return panel;
    }

    /**
     * 创建右侧 Git 面板。
     *
     * @return 右侧面板
     */
    private FStack createRightPanel() {
        FStack panel = new FStack(0);
        panel.setBorder(BorderFactory.createMatteBorder(0, 1, 0, 0,
                com.fable.core.FableUI.getThemeColors().borderColorLight()));
        panel.addGrowing(gitPanel);
        return panel;
    }

    /**
     * 创建底部状态栏。
     *
     * @return 状态栏
     */
    private FFooter createFooter() {
        FFooter footer = new FFooter();
        footer.setBarHeight(32);
        statusLabel.setControlSize(FableControlSize.SMALL);
        statusLabel.setTruncated(true);
        footer.add(statusLabel, FStackAlignment.CENTER);

        FStack spacer = new FStack(0);
        footer.addGrowing(spacer);
        footer.add(bottomToggleButton, FStackAlignment.CENTER);
        return footer;
    }

    /**
     * 切换左侧内容面板：同一活动项再次点击时收起，否则展开并切换到对应内容。
     *
     * @param workspace 是否显示工作区
     */
    private void toggleLeftPanel(boolean workspace) {
        boolean visibilityChanged;
        if (leftPanelVisible && leftShowsWorkspace == workspace) {
            leftPanelVisible = false;
            workspaceActivityButton.setSelected(false);
            agentActivityButton.setSelected(false);
            visibilityChanged = true;
        } else {
            visibilityChanged = !leftPanelVisible;
            leftPanelVisible = true;
            leftShowsWorkspace = workspace;
            workspaceActivityButton.setSelected(workspace);
            agentActivityButton.setSelected(!workspace);
            workspacePanel.setVisible(workspace);
            agentPanel.setVisible(!workspace);
        }
        if (visibilityChanged) {
            rebuildWorkbench();
        } else {
            leftHost.revalidate();
            leftHost.repaint();
        }
    }

    /**
     * 切换右侧内容面板：同一活动项再次点击时收起。
     */
    private void toggleRightPanel() {
        rightPanelVisible = !rightPanelVisible;
        gitActivityButton.setSelected(rightPanelVisible);
        rebuildWorkbench();
    }

    /**
     * 切换底部面板。
     */
    private void toggleBottomPanel() {
        bottomVisible = !bottomVisible;
        bottomPanel.setVisible(bottomVisible);
        bottomToggleButton.setText(I18n.get(bottomVisible
                ? I18nKeys.UI_BOTTOM_HIDE
                : I18nKeys.UI_BOTTOM_SHOW));
        frame.getContentPane().revalidate();
        frame.getContentPane().repaint();
    }

    /**
     * 新建会话。
     */
    private void newSession() {
        Path workspace = controller.workspace();
        if (workspace == null) {
            chatPanel.appendNotice(I18nKeys.UI_ERROR_NO_SESSION);
            return;
        }
        if (controller.isBusy()) {
            chatPanel.appendNotice(I18nKeys.UI_ERROR_WORKSPACE_BUSY);
            return;
        }
        agentPanel.setSession(null);
        agentPanel.setBusy(false);
        controller.openWorkspace(workspace);
        SwingUtilities.invokeLater(chatPanel::focusInput);
    }

    /**
     * 从输入框打开工作区。
     */
    private void openWorkspaceFromField() {
        String value = workspaceField.getText();
        if (value == null || value.isBlank()) {
            chatPanel.appendNotice(I18nKeys.UI_ERROR_INVALID_WORKSPACE);
            return;
        }
        Path path;
        try {
            path = Path.of(value.trim()).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            chatPanel.appendNotice(I18nKeys.UI_ERROR_INVALID_WORKSPACE);
            return;
        }
        openWorkspace(path);
    }

    /**
     * 浏览选择工作区。
     */
    private void browseWorkspace() {
        File initial = currentWorkspace().toFile();
        File selected = FFileDialogs.openDirectory(frame,
                I18n.get(I18nKeys.UI_OPEN_WORKSPACE), initial);
        if (selected != null) {
            workspaceField.setText(selected.getAbsolutePath());
            openWorkspace(selected.toPath());
        }
    }

    /**
     * 打开工作区。
     *
     * @param directory 目录
     */
    private void openWorkspace(Path directory) {
        Path normalized = directory.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalized)) {
            chatPanel.appendNotice(I18nKeys.UI_ERROR_INVALID_WORKSPACE);
            return;
        }
        if (controller.isBusy()) {
            chatPanel.appendNotice(I18nKeys.UI_ERROR_WORKSPACE_BUSY);
            return;
        }
        workspaceField.setText(normalized.toString());
        workspaceTree.setRoot(normalized);
        workspaceTree.expandRow(0);
        agentPanel.setSession(null);
        agentPanel.setBusy(false);
        branchButton.setText(I18n.get(I18nKeys.UI_BRANCH_LOADING));
        branchButton.setVisible(false);
        gitPanel.setLoading();
        statusLabel.setText(I18n.get(I18nKeys.UI_STATUS_WORKSPACE, normalized));
        String folder = normalized.getFileName() == null
                ? normalized.toString()
                : normalized.getFileName().toString();
        String appName = I18n.get(I18nKeys.APP_NAME);
        frame.setTitle(folder.equals(appName) ? appName : appName + " — " + folder);
        refreshGit(normalized);
        controller.openWorkspace(normalized);
        SwingUtilities.invokeLater(chatPanel::focusInput);
    }

    /**
     * 后台读取 Git 状态。
     *
     * @param directory 工作区
     */
    private void refreshGit(Path directory) {
        if (shuttingDown.get()) {
            return;
        }
        try {
            gitExecutor.execute(() -> {
                GitStatus status = gitService.readStatus(directory);
                runOnEdt(() -> {
                    if (directory.equals(currentWorkspace())) {
                        applyGitStatus(status);
                    }
                });
            });
        } catch (RejectedExecutionException e) {
            // 窗口正在关闭，忽略迟到的刷新请求。
        }
    }

    /**
     * 把 Git 状态同步到分支条与右侧面板。
     *
     * @param status 状态
     */
    private void applyGitStatus(GitStatus status) {
        if (shuttingDown.get()) {
            return;
        }
        gitPanel.setStatus(status);
        if (!status.available()) {
            branchButton.setVisible(false);
            workspacePanel.revalidate();
            return;
        }
        String branch = status.branch().isBlank()
                ? I18n.get(I18nKeys.UI_GIT_UNKNOWN)
                : status.branch();
        String dirty = status.clean() ? "" : " *";
        branchButton.setText(I18n.get(I18nKeys.UI_BRANCH_CURRENT, branch, dirty));
        branchButton.setToolTipText(branch);
        branchButton.setVisible(true);
        workspacePanel.revalidate();
    }

    /**
     * 当前输入框中的工作区。
     *
     * @return 路径；无效时回退当前目录
     */
    private Path currentWorkspace() {
        try {
            Path path = Path.of(workspaceField.getText().trim()).toAbsolutePath().normalize();
            return Files.isDirectory(path) ? path : Path.of(System.getProperty("user.dir"));
        } catch (InvalidPathException e) {
            return Path.of(System.getProperty("user.dir"));
        }
    }

    /**
     * 发送消息。
     *
     * @param text 文本
     * @return 是否接受
     */
    private boolean sendMessage(String text) {
        return controller.send(text);
    }

    /**
     * 停止当前任务。
     */
    private void stopMessage() {
        controller.cancel();
    }

    /**
     * 更新状态栏。
     *
     * @param text 文本
     */
    private void setStatus(String text) {
        runOnEdt(() -> statusLabel.setText(text));
    }

    /**
     * 关闭 ACP 会话、Git 执行器并退出进程。
     */
    private void shutdown() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return;
        }
        bottomPanel.dispose();
        gitExecutor.shutdownNow();
        Thread thread = new Thread(() -> {
            try {
                controller.close();
            } finally {
                System.exit(0);
            }
        }, "fablecode-ui-shutdown");
        thread.setDaemon(false);
        thread.start();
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

    /**
     * ACP 更新到 Swing 的适配器。
     */
    private final class UiListener implements AcpChatController.Listener {

        @Override
        public void onStatus(String messageKey, Object... args) {
            setStatus(I18n.get(messageKey, args));
        }

        @Override
        public void onNotice(String messageKey, Object... args) {
            chatPanel.appendNotice(messageKey, args);
        }

        @Override
        public void onUserMessage(String text) {
            chatPanel.appendUser(text);
        }

        @Override
        public void onAgentText(String text) {
            chatPanel.appendAgentText(text);
        }

        @Override
        public void onToolUpdate(String title, String status) {
            chatPanel.appendTool(title, status);
            bottomPanel.appendActivity(I18n.get(I18nKeys.UI_CHAT_TOOL,
                    title == null || title.isBlank()
                            ? I18n.get(I18nKeys.CLI_TOOL_UNKNOWN) : title,
                    status == null ? "" : status));
        }

        @Override
        public void onSessionReady(String sessionId) {
            runOnEdt(() -> agentPanel.setSession(sessionId));
        }

        @Override
        public void onBusyChanged(boolean busy) {
            chatPanel.setBusy(busy);
            runOnEdt(() -> {
                agentPanel.setBusy(busy);
                openButton.setEnabled(!busy);
                browseButton.setEnabled(!busy);
            });
        }
    }
}