package com.fablecode.ui;

import com.fable.components.FButtonUI;
import com.fable.components.FFileDialogs;
import com.fable.components.FTree;
import com.fable.config.FableControlSize;
import com.fable.layout.FContainer;
import com.fable.layout.FFooter;
import com.fable.layout.FHeader;
import com.fable.layout.FMain;
import com.fable.components.FSplitter;
import com.fable.components.FSplitterPanel;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fable.components.FText;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * FableCode 主窗口。
 *
 * <p>布局使用 FableUI 的 {@code com.fable.layout}：纵向骨架为 header / main / footer，
 * 中央为工作区树与对话区横向分栏，对话区底部为活动/日志面板。</p>
 */
public final class FableCodeFrame {

    /** 主窗口初始尺寸。 */
    private static final Dimension INITIAL_SIZE = new Dimension(1280, 840);

    /** 主窗口最小尺寸。 */
    private static final Dimension MINIMUM_SIZE = new Dimension(960, 640);

    /** 左侧工作区面板初始宽度。 */
    private static final int WORKSPACE_PANEL_WIDTH = 280;

    /** 左侧工作区面板最小宽度。 */
    private static final int WORKSPACE_PANEL_MIN_WIDTH = 180;

    /** 左侧工作区面板最大宽度。 */
    private static final int WORKSPACE_PANEL_MAX_WIDTH = 420;

    /** 主窗口。 */
    private final JFrame frame = new JFrame(I18n.get(I18nKeys.APP_NAME));

    /** 工作区路径输入框。 */
    private final JTextField workspaceField = new JTextField();

    /** 打开按钮。 */
    private final JButton openButton = new JButton(I18n.get(I18nKeys.UI_OPEN_WORKSPACE));

    /** 浏览按钮。 */
    private final JButton browseButton = new JButton(I18n.get(I18nKeys.UI_BROWSE));

    /** 工作区文件树。 */
    private final FTree workspaceTree = new FTree();

    /** 对话面板。 */
    private final ChatPanel chatPanel;

    /** 底部活动/日志面板。 */
    private final BottomPanel bottomPanel = new BottomPanel();

    /** 状态栏文本。 */
    private final FText statusLabel = new FText(I18n.get(I18nKeys.UI_STATUS_READY));

    /** ACP 控制器。 */
    private final AcpChatController controller;

    /**
     * 创建主窗口。
     */
    public FableCodeFrame() {
        chatPanel = new ChatPanel(this::sendMessage, this::stopMessage);
        controller = new AcpChatController(new UiListener());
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
    }

    /**
     * 关闭窗口与 ACP 会话。
     */
    public void close() {
        bottomPanel.dispose();
        controller.close();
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
        workspaceField.addActionListener(event -> openWorkspaceFromField());
        browseButton.addActionListener(event -> browseWorkspace());
        FButtonUI.setType(openButton, FButtonUI.FButtonType.PRIMARY);
        openButton.addActionListener(event -> openWorkspaceFromField());
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                bottomPanel.dispose();
                controller.close();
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

        FMain main = new FMain();
        FSplitter splitter = new FSplitter(FStackDirection.HORIZONTAL);
        splitter.addPanel(new FSplitterPanel(createWorkspacePanel())
                .setPanelSize(WORKSPACE_PANEL_WIDTH)
                .setMin(WORKSPACE_PANEL_MIN_WIDTH)
                .setMax(WORKSPACE_PANEL_MAX_WIDTH));
        splitter.addPanel(new FSplitterPanel(createConversationPanel()));
        main.addGrowing(splitter);
        page.add(main);

        FFooter footer = new FFooter();
        footer.setBarHeight(32);
        statusLabel.setControlSize(FableControlSize.SMALL);
        statusLabel.setTruncated(true);
        footer.add(statusLabel, FStackAlignment.CENTER);
        page.add(footer);
        return page;
    }

    /**
     * 创建头部工具栏。
     *
     * @return 头部
     */
    private FHeader createHeader() {
        FHeader header = new FHeader();
        FText title = new FText(I18n.get(I18nKeys.APP_NAME));
        title.setControlSize(FableControlSize.LARGE);
        header.add(title, FStackAlignment.CENTER);

        header.addGrowing(workspaceField);
        header.setAlignment(workspaceField, FStackAlignment.CENTER);
        header.add(browseButton, FStackAlignment.CENTER);
        header.add(openButton, FStackAlignment.CENTER);
        return header;
    }

    /**
     * 创建工作区面板。
     *
     * @return 工作区面板
     */
    private FStack createWorkspacePanel() {
        FStack panel = new FStack(8);
        FText title = new FText(I18n.get(I18nKeys.UI_WORKSPACE_TITLE));
        title.setControlSize(FableControlSize.SMALL);
        panel.add(title, FStackAlignment.START);

        JScrollPane treeScroll = new JScrollPane(workspaceTree);
        treeScroll.setBorder(BorderFactory.createEmptyBorder());
        panel.addGrowing(treeScroll);
        return panel;
    }

    /**
     * 创建对话与底部面板。
     *
     * @return 对话区域
     */
    private FStack createConversationPanel() {
        FStack panel = new FStack(8);
        panel.addGrowing(chatPanel);
        panel.add(bottomPanel);
        return panel;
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
        workspaceTree.setFileSystemRoot(normalized.toFile(), 2);
        chatPanel.appendNotice(I18nKeys.UI_WORKSPACE_OPENED, normalized);
        statusLabel.setText(I18n.get(I18nKeys.UI_STATUS_WORKSPACE, normalized));
        controller.openWorkspace(normalized);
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
        public void onBusyChanged(boolean busy) {
            chatPanel.setBusy(busy);
            runOnEdt(() -> {
                openButton.setEnabled(!busy);
                browseButton.setEnabled(!busy);
            });
        }
    }
}
