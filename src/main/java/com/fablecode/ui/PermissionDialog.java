package com.fablecode.ui;

import com.fable.components.FAlert;
import com.fable.components.FButtonUI;
import com.fable.components.FTag;
import com.fable.components.FText;
import com.fable.config.FableControlSize;
import com.fable.core.FableUI;
import com.fable.layout.FContainer;
import com.fable.layout.FFooter;
import com.fable.layout.FHeader;
import com.fable.layout.FMain;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.theme.FableSemanticType;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Objects;

/**
 * 权限审批对话框（M3 UI 骨架）。
 *
 * <p>展示 Agent 请求的工具、目标和原始详情，由用户选择协议提供的 option，或取消。
 * 取消与拒绝是不同结果：关闭窗口/按 Esc 返回 {@code null}，表示取消；拒绝必须通过
 * 明确的拒绝选项返回。该对话框暂未接入真实 ACP 权限回调。</p>
 */
public final class PermissionDialog {

    /** 对话框初始宽度。 */
    private static final int DIALOG_WIDTH = 680;

    /** 对话框初始高度。 */
    private static final int DIALOG_HEIGHT = 560;

    /** 对话框最小宽度。 */
    private static final int MIN_WIDTH = 520;

    /** 对话框最小高度。 */
    private static final int MIN_HEIGHT = 420;

    /** 详情区字体大小。 */
    private static final int DETAIL_FONT_SIZE = 12;

    /** 工具类禁止实例化。 */
    private PermissionDialog() {
    }

    /**
     * 显示模态权限对话框。
     *
     * @param parent 父组件，可为 {@code null}
     * @param prompt 请求视图
     * @return 用户选择的 optionId；取消或关闭窗口返回 {@code null}
     */
    public static String showDialog(Component parent, PermissionPrompt prompt) {
        Objects.requireNonNull(prompt, "prompt");
        Window owner = parent instanceof Window window
                ? window
                : parent == null ? null : SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = createDialog(owner);
        Result result = new Result();
        dialog.setContentPane(createContent(dialog, prompt, result));
        dialog.getRootPane().setOpaque(true);
        dialog.getRootPane().setBackground(FableUI.getThemeColors().contentBackground());
        dialog.setBackground(FableUI.getThemeColors().contentBackground());
        dialog.setSize(DIALOG_WIDTH, DIALOG_HEIGHT);
        dialog.setMinimumSize(new Dimension(MIN_WIDTH, MIN_HEIGHT));
        dialog.setLocationRelativeTo(parent);
        dialog.getRootPane().registerKeyboardAction(
                event -> dialog.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.setVisible(true);
        return result.optionId;
    }

    /**
     * 创建对话框窗口。
     *
     * @param owner 父窗口
     * @return 模态对话框
     */
    private static JDialog createDialog(Window owner) {
        String title = I18n.get(I18nKeys.UI_PERMISSION_TITLE);
        JDialog dialog;
        if (owner instanceof Frame frame) {
            dialog = new JDialog(frame, title, true);
        } else if (owner instanceof Dialog parentDialog) {
            dialog = new JDialog(parentDialog, title, true);
        } else {
            dialog = new JDialog((Frame) null, title, true);
        }
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.setResizable(true);
        dialog.getAccessibleContext().setAccessibleName(title);
        return dialog;
    }

    /**
     * 创建对话框内容。
     *
     * @param dialog 对话框
     * @param prompt 请求视图
     * @param result 结果容器
     * @return 内容面板
     */
    private static FContainer createContent(JDialog dialog, PermissionPrompt prompt, Result result) {
        FContainer page = new FContainer();
        page.setOpaque(true);
        page.setBackground(FableUI.getThemeColors().contentBackground());
        page.add(createHeader(prompt));
        page.add(createBody(prompt));
        page.add(createFooter(dialog, prompt, result));
        return page;
    }

    /**
     * 创建标题栏区域。
     *
     * @param prompt 请求视图
     * @return 标题栏
     */
    private static FHeader createHeader(PermissionPrompt prompt) {
        FHeader header = new FHeader();
        FText title = new FText(I18n.get(I18nKeys.UI_PERMISSION_TITLE));
        title.setControlSize(FableControlSize.LARGE);
        header.add(title, FStackAlignment.CENTER);

        String tool = prompt.toolName().isBlank()
                ? I18n.get(I18nKeys.UI_PERMISSION_UNKNOWN_TOOL)
                : prompt.toolName();
        FTag tag = new FTag(tool);
        tag.setType(FableSemanticType.INFO);
        tag.setControlSize(FableControlSize.SMALL);
        header.add(tag, FStackAlignment.CENTER);
        return header;
    }

    /**
     * 创建主体内容。
     *
     * @param prompt 请求视图
     * @return 主体容器
     */
    private static FMain createBody(PermissionPrompt prompt) {
        FMain body = new FMain();
        body.setGap(12);
        body.setMainPadding(16);

        String requestTitle = prompt.title().isBlank()
                ? I18n.get(I18nKeys.UI_PERMISSION_UNTITLED_REQUEST)
                : prompt.title();
        FText title = new FText(requestTitle);
        title.setControlSize(FableControlSize.LARGE);
        title.setTruncated(true);
        title.setToolTipText(requestTitle);
        body.add(title);

        FText description = new FText(I18n.get(I18nKeys.UI_PERMISSION_DESCRIPTION));
        description.setControlSize(FableControlSize.SMALL);
        description.setTruncated(true);
        description.setToolTipText(I18n.get(I18nKeys.UI_PERMISSION_DESCRIPTION));
        body.add(description);

        FAlert warning = new FAlert(FableSemanticType.WARNING,
                I18n.get(I18nKeys.UI_PERMISSION_WARNING_TITLE));
        warning.setDescription(I18n.get(I18nKeys.UI_PERMISSION_WARNING));
        warning.setClosable(false);
        body.add(warning);

        body.add(createRow(I18n.get(I18nKeys.UI_PERMISSION_TOOL),
                prompt.toolName().isBlank()
                        ? I18n.get(I18nKeys.UI_PERMISSION_UNKNOWN_TOOL)
                        : prompt.toolName()));
        body.add(createRow(I18n.get(I18nKeys.UI_PERMISSION_TARGET),
                prompt.target().isBlank()
                        ? I18n.get(I18nKeys.UI_PERMISSION_NOT_SPECIFIED)
                        : prompt.target()));

        FText details = new FText(I18n.get(I18nKeys.UI_PERMISSION_DETAILS));
        details.setControlSize(FableControlSize.SMALL);
        body.add(details);
        body.addGrowing(createDetailArea(prompt.detail()));
        return body;
    }

    /**
     * 创建键值行。
     *
     * @param key   标签
     * @param value 值
     * @return 行容器
     */
    private static FStack createRow(String key, String value) {
        FStack row = FStack.horizontal(8);
        FText label = new FText(key);
        label.setControlSize(FableControlSize.SMALL);
        label.setType(FableSemanticType.INFO);
        row.add(label, FStackAlignment.CENTER);

        FText text = new FText(value);
        text.setControlSize(FableControlSize.SMALL);
        text.setTruncated(true);
        text.setToolTipText(value);
        row.addGrowing(text);
        return row;
    }

    /**
     * 创建可滚动详情区。
     *
     * @param detail 详情文本
     * @return 滚动容器
     */
    private static JScrollPane createDetailArea(String detail) {
        JTextArea area = new JTextArea(detail.isBlank()
                ? I18n.get(I18nKeys.UI_PERMISSION_NO_DETAILS)
                : detail);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, DETAIL_FONT_SIZE));
        area.setBackground(FableUI.getThemeColors().inputBackground());
        area.setForeground(FableUI.getThemeColors().textColorRegular());
        area.setCaretColor(FableUI.getThemeColors().textColorRegular());
        area.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        area.setCaretPosition(0);

        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(BorderFactory.createLineBorder(
                FableUI.getThemeColors().borderColor(), 1, true));
        scroll.getViewport().setBackground(FableUI.getThemeColors().inputBackground());
        return scroll;
    }

    /**
     * 创建底部操作区。
     *
     * @param dialog 对话框
     * @param prompt 请求视图
     * @param result 结果容器
     * @return 底部容器
     */
    private static FFooter createFooter(JDialog dialog, PermissionPrompt prompt, Result result) {
        FFooter footer = new FFooter();
        footer.setBarHeight(56);

        JButton cancel = new JButton(I18n.get(I18nKeys.UI_PERMISSION_CANCEL));
        cancel.addActionListener(event -> dialog.dispose());
        footer.add(cancel, FStackAlignment.CENTER);

        FStack spacer = new FStack(0);
        footer.addGrowing(spacer);

        if (prompt.options().isEmpty()) {
            footer.add(createOptionButton(dialog,
                    new PermissionPrompt.Option("reject", I18n.get(I18nKeys.UI_PERMISSION_REJECT),
                            PermissionPrompt.Option.Kind.REJECT),
                    result), FStackAlignment.CENTER);
        } else {
            for (PermissionPrompt.Option option : prompt.options()) {
                footer.add(createOptionButton(dialog, option, result), FStackAlignment.CENTER);
            }
        }

        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                cancel.requestFocusInWindow();
            }
        });
        return footer;
    }

    /**
     * 创建权限选项按钮。
     *
     * @param dialog 对话框
     * @param option 选项
     * @param result 结果容器
     * @return 按钮
     */
    private static JButton createOptionButton(JDialog dialog, PermissionPrompt.Option option,
            Result result) {
        JButton button = new JButton(option.label());
        FButtonUI.setType(button, switch (option.kind()) {
            case ALLOW -> FButtonUI.FButtonType.PRIMARY;
            case ALLOW_ALWAYS -> FButtonUI.FButtonType.SUCCESS;
            case REJECT -> FButtonUI.FButtonType.DANGER;
            case OTHER -> FButtonUI.FButtonType.DEFAULT;
        });
        button.addActionListener(event -> {
            result.optionId = option.id();
            dialog.dispose();
        });
        return button;
    }

    /**
     * 对话框结果容器。
     */
    private static final class Result {

        /** 选中的 optionId；null 表示取消。 */
        private String optionId;
    }
}
