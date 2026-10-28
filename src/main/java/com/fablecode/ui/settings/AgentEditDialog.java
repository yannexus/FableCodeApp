package com.fablecode.ui.settings;

import com.fable.components.FButtonUI;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.component.IconHolder;
import com.fablecode.ui.component.WrapText;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import java.awt.Dimension;
import java.awt.Window;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Agent 编辑弹窗（原型 {@code #agentEditModal}：宽 640，字段依次为
 * id / displayName / command / args / env / enabled）。
 *
 * <p>三条硬约束（{@code UI_DESIGN.md} §9.2）：</p>
 * <ol>
 *   <li>args <b>原样保存</b>，不按空格拆分——用户写的 {@code --header "a b"} 必须保持一个参数；</li>
 *   <li>env 区显式提示「不要在这里存密钥」，本弹窗不提供加密存储；</li>
 *   <li>校验失败时<b>保留输入、不关闭弹窗</b>，错误显示在字段下方。</li>
 * </ol>
 *
 * <p>弹窗只做字段收集与原样回传（{@link #onSave}）；真正的校验规则与写盘在服务层
 * （GUI 校验不能替代服务层）。</p>
 */
public final class AgentEditDialog {

    /** 并排字段之间的间距（原型 {@code .form-grid} 的 gap 12）。 */
    private static final int FORM_GRID_GAP = 12;

    /** 错误文字颜色偏移（原型 {@code .field-error}）。 */
    private static final int ERROR_ICON_SIZE = 12;

    /** 弹窗。 */
    private final transient JDialog dialog;

    /** ID 输入。 */
    private final transient JTextField idField = new JTextField();

    /** 显示名输入。 */
    private final transient JTextField nameField = new JTextField();

    /** 命令输入。 */
    private final transient JTextField commandField = new JTextField();

    /** 参数输入（每行一个）。 */
    private final transient JTextArea argsArea = new JTextArea(3, 0);

    /** 环境变量行容器。 */
    private final transient FStack envRows = new FStack(FStackDirection.VERTICAL, 6);

    /** 环境变量行（键输入 + 值输入 + 移除按钮）。 */
    private final transient List<EnvRow> envEntries = new ArrayList<>();

    /** 启用开关。 */
    private final transient SwitchToggle enabledSwitch;

    /** ID 字段错误提示。 */
    private final transient ErrorLine idError = new ErrorLine();

    /** 命令字段错误提示。 */
    private final transient ErrorLine commandError = new ErrorLine();

    /** 保存回调。 */
    private transient Consumer<AgentEditResult> onSave;

    /**
     * 编辑结果（仅字段值，不含校验结论）。
     *
     * @param id          唯一标识
     * @param displayName 显示名
     * @param command     命令
     * @param args        参数列表（原样、按行读取）
     * @param env         环境变量
     * @param enabled     是否启用
     */
    public record AgentEditResult(String id, String displayName, String command, List<String> args,
                                  Map<String, String> env, boolean enabled) {
    }

    /**
     * 创建弹窗。
     *
     * @param owner 父窗口，可为 null
     */
    public AgentEditDialog(Window owner) {
        dialog = new JDialog(owner, I18n.get(I18nKeys.UI_AGENT_EDIT_TITLE),
                java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        enabledSwitch = new SwitchToggle(I18n.get(I18nKeys.UI_AGENT_EDIT_ENABLED));
        enabledSwitch.setSelected(true);

        // 单一面板：标题、字段、操作按钮都在同一层流式排布，不再拆头部 / 正文 / 底部
        // 三段。分段会让底部的分隔线看起来像另一个容器，小窗口下固定高度的底部
        // 还会被内容挤出可视区（实测整块消失）。
        JPanel panel = new JPanel(null) {
            @Override
            public void doLayout() {
                layoutPanel(this);
            }
        };
        panel.setOpaque(true);
        panel.setBackground(FableCodeTokens.raised());
        panel.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.MODAL_PANEL_PADDING_TOP,
                WorkbenchMetrics.MODAL_PANEL_PADDING_X, WorkbenchMetrics.MODAL_PANEL_PADDING_BOTTOM,
                WorkbenchMetrics.MODAL_PANEL_PADDING_X));
        panel.add(createHead());
        panel.add(createBodyScroll());
        panel.add(createActions());
        // 框架会自动给 JDialog 装自绘标题栏；弹窗正文里已经有标题，
        // 标题栏再显示一次就成了同一个标题连着出现两遍——清空它只留窗口按钮。
        com.fable.core.FableUI.controllerOf(dialog).getTitleBar().setTitleText("");
        dialog.setContentPane(panel);

        // 尺寸交给 pack()。注意框架把标题栏叠在内容区之上并从内容区高度里扣掉，
        // 所以首选高度必须把这部分补回来，否则正文永远差一截、一打开就挂滚动条。
        int titleBarHeight = com.fable.core.FableUI.controllerOf(dialog).getTitleBar()
                .getPreferredSize().height;
        panel.setPreferredSize(new Dimension(WorkbenchMetrics.MODAL_WIDTH,
                preferredHeightOf(panel) + titleBarHeight
                        + WorkbenchMetrics.MODAL_TITLEBAR_ALLOWANCE));
        dialog.pack();
        dialog.setMinimumSize(new Dimension(480, WorkbenchMetrics.MODAL_MIN_HEIGHT));
        dialog.setLocationRelativeTo(owner);
    }

    /**
     * 面板装下全部内容所需的高度（含滚动区内的表单）。
     *
     * <p>上限取屏幕可用高度减去余量：超过上限时正文才滚动，操作按钮始终可见。</p>
     *
     * @param panel 面板
     * @return 高度（像素）
     */
    private static int preferredHeightOf(JPanel panel) {
        java.awt.Insets insets = panel.getInsets();
        java.awt.Component head = panel.getComponent(0);
        java.awt.Component bodyScroll = panel.getComponent(1);
        java.awt.Component actions = panel.getComponent(2);

        int contentHeight = bodyScroll.getPreferredSize().height;
        int total = insets.top + head.getPreferredSize().height + contentHeight
                + actions.getPreferredSize().height + insets.bottom;

        // 屏幕放不下时封顶，超出部分由正文滚动承接（操作行始终留在底部可见）。
        int screenHeight = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getDefaultScreenDevice().getDefaultConfiguration().getBounds().height;
        int maxHeight = screenHeight - WorkbenchMetrics.MODAL_SCREEN_MARGIN;
        return Math.min(total, Math.max(WorkbenchMetrics.MODAL_MIN_HEIGHT, maxHeight));
    }

    /**
     * 注册保存回调。
     *
     * @param listener 回调（字段值）
     */
    public void onSave(Consumer<AgentEditResult> listener) {
        this.onSave = listener;
    }

    /**
     * 用现有行回填字段（null 表示新建）。
     *
     * @param row 现有行；可为 null
     */
    public void setValues(AgentRow row) {
        idField.setText(row == null ? "" : row.id());
        nameField.setText(row == null ? "" : row.displayName());
        commandField.setText(row == null ? "" : row.command());
        argsArea.setText(row == null ? "" : String.join("\n", row.args()));
        enabledSwitch.setSelected(row == null || row.enabled());
        envRows.removeAll();
        envEntries.clear();
        if (row != null) {
            // 表格展示模型不带 env（表格不展示 env），这里留空即可：
            // 真实编辑时由应用层把完整 profile 传进来。
        }
        addEnvRow("", "");
        clearErrors();
        dialog.revalidate();
        dialog.repaint();
    }

    /**
     * 用完整字段回填（应用层有完整 profile 时用这个）。
     *
     * @param id          id
     * @param displayName 显示名
     * @param command     命令
     * @param args        参数
     * @param env         环境变量
     * @param enabled     是否启用
     */
    public void setValues(String id, String displayName, String command, List<String> args,
                          Map<String, String> env, boolean enabled) {
        idField.setText(id == null ? "" : id);
        nameField.setText(displayName == null ? "" : displayName);
        commandField.setText(command == null ? "" : command);
        argsArea.setText(args == null ? "" : String.join("\n", args));
        enabledSwitch.setSelected(enabled);
        envRows.removeAll();
        envEntries.clear();
        if (env == null || env.isEmpty()) {
            addEnvRow("", "");
        } else {
            env.forEach(this::addEnvRow);
        }
        clearErrors();
        dialog.revalidate();
        dialog.repaint();
    }

    /**
     * 显示弹窗。
     */
    public void show() {
        dialog.setVisible(true);
    }

    /**
     * 关闭弹窗。
     */
    public void close() {
        dialog.dispose();
    }

    /**
     * 取当前弹窗（测试用）。
     *
     * @return 弹窗
     */
    JDialog dialog() {
        return dialog;
    }

    /**
     * 创建头部（图标 + 标题 + 副标题）。
     *
     * <p>不在这里画关闭按钮：对话框由框架装自绘标题栏，右侧已有原生关闭按钮，
     * 正文再画一个就是同一个动作出现两次（原型同步移除了这一处）。</p>
     *
     * @return 头部
     */
    private JPanel createHead() {
        FStack head = new FStack(FStackDirection.HORIZONTAL, 10);
        head.setOpaque(false);
        // 内边距由外层面板统一给，这里只留下方与内容之间的间距。
        head.setBorder(BorderFactory.createEmptyBorder(0, 0, WorkbenchMetrics.MODAL_HEAD_PADDING_BOTTOM, 0));

        head.add(new IconHolder(IconName.SETTINGS, 16, FableCodeTokens.accentContrast()),
                FStackAlignment.CENTER);

        FStack titles = new FStack(FStackDirection.VERTICAL, 2);
        titles.setOpaque(false);
        JLabel title = new JLabel(I18n.get(I18nKeys.UI_AGENT_EDIT_TITLE));
        title.setFont(FableCodeTokens.fontControl().deriveFont(15f));
        title.setForeground(FableCodeTokens.text());
        titles.add(title);
        JLabel subtitle = new JLabel(I18n.get(I18nKeys.UI_AGENT_EDIT_SUBTITLE));
        subtitle.setFont(FableCodeTokens.fontMeta());
        subtitle.setForeground(FableCodeTokens.textMuted());
        titles.add(subtitle);
        head.add(titles);

        return head;
    }

    /**
     * 创建正文（表单字段）。
     *
     * @return 正文
     */
    private JPanel createBody() {
        FStack body = new FStack(FStackDirection.VERTICAL, WorkbenchMetrics.FORM_FIELD_GAP);
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.MODAL_BODY_PADDING_TOP,
                WorkbenchMetrics.MODAL_BODY_PADDING_X, WorkbenchMetrics.MODAL_BODY_PADDING_BOTTOM,
                WorkbenchMetrics.MODAL_BODY_PADDING_X));

        // ID 与 Display name 并排（原型 .form-grid：两栏各占一半，间距 12）。
        // 这里用等分容器而不是让 FStack 按首选宽度分配：输入框的首选宽度接近 0，
        // 交给布局管理器会把两栏压成各 8px 宽（实测截图里 ID 输入框窄成一条）。
        JPanel grid = new JPanel(null) {
            @Override
            public void doLayout() {
                int gap = FORM_GRID_GAP;
                int column = Math.max(80, (getWidth() - gap) / 2);
                int height = getHeight();
                getComponent(0).setBounds(0, 0, column, height);
                getComponent(1).setBounds(column + gap, 0, Math.max(0, getWidth() - column - gap),
                        height);
            }

            @Override
            public Dimension getPreferredSize() {
                Dimension left = getComponent(0).getPreferredSize();
                Dimension right = getComponent(1).getPreferredSize();
                return new Dimension(left.width + FORM_GRID_GAP + right.width,
                        Math.max(left.height, right.height));
            }
        };
        grid.setOpaque(false);
        JPanel idFieldGroup = createField(I18n.get(I18nKeys.UI_AGENT_EDIT_ID), true, idField,
                idError, true);
        JPanel nameFieldGroup = createField(I18n.get(I18nKeys.UI_AGENT_EDIT_NAME), false, nameField,
                null, false);
        grid.add(idFieldGroup);
        grid.add(nameFieldGroup);
        body.add(grid);

        styleInput(idField, true);
        styleInput(nameField, false);

        JPanel commandGroup = createField(I18n.get(I18nKeys.UI_AGENT_EDIT_COMMAND), true,
                commandField, commandError, true);
        body.add(commandGroup);
        styleInput(commandField, true);
        body.add(createHint(I18n.get(I18nKeys.UI_AGENT_EDIT_COMMAND_HINT)));

        argsArea.setFont(FableCodeTokens.fontMono());
        argsArea.setLineWrap(false);
        argsArea.setWrapStyleWord(false);
        argsArea.setBackground(FableCodeTokens.sunken());
        argsArea.setForeground(FableCodeTokens.text());
        argsArea.setCaretColor(FableCodeTokens.text());
        argsArea.setBorder(BorderFactory.createEmptyBorder(6, 9, 6, 9));
        JScrollPane argsScroll = new JScrollPane(argsArea, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        argsScroll.setBorder(BorderFactory.createLineBorder(FableCodeTokens.borderStrong(), 1, true));
        argsScroll.setPreferredSize(null);
        argsScroll.setMinimumSize(new Dimension(0, WorkbenchMetrics.FORM_TEXTAREA_HEIGHT));
        argsScroll.getViewport().setBackground(FableCodeTokens.sunken());
        JPanel argsGroup = createField(I18n.get(I18nKeys.UI_AGENT_EDIT_ARGS), false, argsScroll,
                null, false);
        argsGroup.setPreferredSize(null);
        body.add(argsGroup);
        body.add(createHint(I18n.get(I18nKeys.UI_AGENT_EDIT_ARGS_HINT)));

        // 环境变量区。
        FStack envGroup = new FStack(FStackDirection.VERTICAL, 6);
        envGroup.setOpaque(false);
        JLabel envLabel = new JLabel(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV));
        envLabel.setFont(FableCodeTokens.fontMeta().deriveFont(12f));
        envLabel.setForeground(FableCodeTokens.textSecondary());
        envGroup.add(envLabel);
        envGroup.add(envRows);
        MiniButton addVar = new MiniButton(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_ADD));
        addVar.addActionListener(event -> {
            addEnvRow("", "");
            envRows.revalidate();
            envRows.repaint();
        });
        FStack addRow = new FStack(FStackDirection.HORIZONTAL, 0);
        addRow.setOpaque(false);
        addRow.add(addVar, FStackAlignment.CENTER);
        JPanel addSpacer = new JPanel();
        addSpacer.setOpaque(false);
        addRow.add(addSpacer);
        addRow.setGrow(addSpacer, true);
        envGroup.add(addRow);
        envGroup.add(createHint(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_HINT)));
        body.add(envGroup);
        // 初始至少一行，避免「空区块」看起来像没做完。
        addEnvRow("", "");

        FStack enabledRow = new FStack(FStackDirection.HORIZONTAL, 8);
        enabledRow.setOpaque(false);
        JLabel enabledLabel = new JLabel(I18n.get(I18nKeys.UI_AGENT_EDIT_ENABLED));
        enabledLabel.setFont(FableCodeTokens.fontMeta().deriveFont(12f));
        enabledLabel.setForeground(FableCodeTokens.textSecondary());
        enabledRow.add(enabledLabel, FStackAlignment.CENTER);
        enabledRow.add(enabledSwitch, FStackAlignment.CENTER);
        body.add(enabledRow);

        body.setOpaque(false);
        return body;
    }

    /**
     * 正文放进滚动区（表单比窗口高时只滚字段，操作按钮始终留在面板底部可见）。
     *
     * @return 滚动容器
     */
    private JScrollPane createBodyScroll() {
        JScrollPane scroll = new JScrollPane(createBody(), JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setAlignmentX(0f);
        return scroll;
    }

    /**
     * 面板布局：标题在上、正文滚动区吃满中间、操作按钮固定在底部右侧。
     *
     * <p>不用 {@code FStack}：这里只有三段且中间一段要精确吃满剩余高度，
     * 一个显式的两数相减比让布局管理器再推导一遍更可控。</p>
     *
     * @param panel 面板
     */
    private void layoutPanel(JPanel panel) {
        java.awt.Insets insets = panel.getInsets();
        int width = Math.max(0, panel.getWidth() - insets.left - insets.right);
        int height = Math.max(0, panel.getHeight() - insets.top - insets.bottom);

        java.awt.Component head = panel.getComponent(0);
        java.awt.Component bodyScroll = panel.getComponent(1);
        java.awt.Component actions = panel.getComponent(2);

        int headHeight = head.getPreferredSize().height;
        int actionsHeight = actions.getPreferredSize().height;
        head.setBounds(insets.left, insets.top, width, headHeight);

        int bodyTop = insets.top + headHeight;
        int bodyHeight = Math.max(0, height - headHeight - actionsHeight);
        bodyScroll.setBounds(insets.left, bodyTop, width, bodyHeight);
        actions.setBounds(insets.left, bodyTop + bodyHeight, width, actionsHeight);
    }

    /**
     * 创建一组字段（标签 + 控件 + 可选错误行）。
     *
     * @param label    标签
     * @param required 是否必填（显示 *）
     * @param control  控件
     * @param error    错误行，可为 null
     * @param grow     控件是否吸收多余宽度
     * @return 字段容器
     */
    private JPanel createField(String label, boolean required, java.awt.Component control,
                               ErrorLine error, boolean grow) {
        FStack field = new FStack(FStackDirection.VERTICAL, WorkbenchMetrics.FORM_LABEL_GAP);
        field.setOpaque(false);
        JLabel labelView = new JLabel(required ? label + " *" : label);
        labelView.setFont(FableCodeTokens.fontMeta().deriveFont(12f));
        labelView.setForeground(FableCodeTokens.textSecondary());
        if (required) {
            labelView.getAccessibleContext().setAccessibleDescription(
                    label + ", " + I18n.get(I18nKeys.UI_AGENT_EDIT_REQUIRED));
        }
        field.add(labelView);
        if (control instanceof JPanel panel && panel.getLayout() == null) {
            field.add(control);
        } else {
            field.add(control);
        }
        if (error != null) {
            field.add(error);
        }
        return field;
    }

    /**
     * 创建字段说明文字。
     *
     * @param text 文案
     * @return 说明视图
     */
    private JPanel createHint(String text) {
        JPanel holder = new JPanel(null);
        holder.setOpaque(false);
        WrapText hint = WrapText.hint(text);
        holder.add(hint);
        holder.setPreferredSize(new Dimension(0, 18));
        holder.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent event) {
                hint.setBounds(0, 0, holder.getWidth(), holder.getHeight());
            }
        });
        return holder;
    }

    /**
     * 添加一行环境变量。
     *
     * @param key   键
     * @param value 值
     */
    private void addEnvRow(String key, String value) {
        EnvRow row = new EnvRow(key, value);
        envEntries.add(row);
        envRows.add(row);
    }

    /**
     * 样式化文本输入框。
     *
     * @param field 输入框
     * @param mono  是否等宽
     */
    private void styleInput(JTextField field, boolean mono) {
        field.setFont(mono ? FableCodeTokens.fontMono() : FableCodeTokens.fontControl());
        field.setForeground(FableCodeTokens.text());
        field.setBackground(FableCodeTokens.sunken());
        field.setCaretColor(FableCodeTokens.text());
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(FableCodeTokens.borderStrong(), 1, true),
                BorderFactory.createEmptyBorder(7, 9, 7, 9)));
    }

    /**
     * 清空所有字段错误。
     */
    private void clearErrors() {
        idError.setMessage(null);
        commandError.setMessage(null);
        com.fable.components.FControlBorder.setError(idField, false);
        com.fable.components.FControlBorder.setError(commandField, false);
    }

    /**
     * 显示字段错误（保留输入、不关闭弹窗）。
     *
     * @param idMessage      ID 字段错误；null 表示无
     * @param commandMessage 命令字段错误；null 表示无
     */
    public void showValidationErrors(String idMessage, String commandMessage) {
        idError.setMessage(idMessage);
        commandError.setMessage(commandMessage);
        com.fable.components.FControlBorder.setError(idField, idMessage != null);
        com.fable.components.FControlBorder.setError(commandField, commandMessage != null);
        dialog.revalidate();
        dialog.repaint();
    }

    /**
     * 创建操作行（取消 + 保存）。
     *
     * <p>两个按钮成组靠右紧挨着，不做成左右两端：它们是同一组决策，
     * 分成两端会让人以为分属两个区域。这一行没有上边框、没有独立底色，
     * 就是面板内容流的最后一行。</p>
     *
     * @return 操作行
     */
    private JPanel createActions() {
        JPanel actions = new JPanel(null) {
            @Override
            public void doLayout() {
                layoutActions(this);
            }

            @Override
            public Dimension getPreferredSize() {
                return new Dimension(0, WorkbenchMetrics.STANDARD_BUTTON_HEIGHT
                        + WorkbenchMetrics.MODAL_ACTIONS_TOP);
            }
        };
        actions.setOpaque(false);

        JButton cancel = new SecondaryButton(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));
        cancel.addActionListener(event -> close());
        actions.add(cancel);

        JButton save = new JButton(I18n.get(I18nKeys.UI_AGENT_EDIT_SAVE));
        FButtonUI.setType(save, FButtonUI.FButtonType.PRIMARY);
        FButtonUI.setMetrics(save, new FControlMetrics(WorkbenchMetrics.STANDARD_BUTTON_HEIGHT,
                WorkbenchMetrics.STANDARD_BUTTON_PADDING, 13, WorkbenchMetrics.RADIUS, 0));
        save.setFont(FableCodeTokens.fontControl());
        save.addActionListener(event -> submit());
        actions.add(save);
        return actions;
    }

    /**
     * 操作行布局：从右往左依次贴放（主行动在最右）。
     *
     * @param actions 操作行
     */
    private static void layoutActions(JPanel actions) {
        int x = actions.getWidth();
        int top = WorkbenchMetrics.MODAL_ACTIONS_TOP;
        for (int index = actions.getComponentCount() - 1; index >= 0; index--) {
            java.awt.Component child = actions.getComponent(index);
            Dimension size = child.getPreferredSize();
            x -= size.width;
            child.setBounds(x, top, size.width, size.height);
            x -= WorkbenchMetrics.MODAL_ACTIONS_GAP;
        }
    }

    /**
     * 收集字段值并派发给保存回调。
     *
     * <p>不做「看起来像校验」的本地放行：id / command 为空时直接标错并留在弹窗里，
     * 其余规则（唯一性、长度、env 名称合法性）由服务层判定后再回传错误。</p>
     */
    private void submit() {
        clearErrors();
        String id = idField.getText().strip();
        String command = commandField.getText().strip();
        boolean valid = true;
        if (id.isEmpty()) {
            idError.setMessage(I18n.get(I18nKeys.UI_AGENT_EDIT_REQUIRED));
            com.fable.components.FControlBorder.setError(idField, true);
            valid = false;
        }
        if (command.isEmpty()) {
            commandError.setMessage(I18n.get(I18nKeys.UI_AGENT_EDIT_REQUIRED));
            com.fable.components.FControlBorder.setError(commandField, true);
            valid = false;
        }
        if (!valid) {
            dialog.revalidate();
            dialog.repaint();
            return;
        }

        List<String> args = new ArrayList<>();
        for (String line : argsArea.getText().split("\n", -1)) {
            // 原样保留每一行（含空行？空行没有意义，跳过）；不按空格拆分。
            if (!line.isEmpty()) {
                args.add(line);
            }
        }
        Map<String, String> env = new LinkedHashMap<>();
        for (EnvRow row : envEntries) {
            String key = row.keyText().strip();
            if (!key.isEmpty()) {
                env.put(key, row.valueText());
            }
        }
        if (onSave != null) {
            onSave.accept(new AgentEditResult(id, nameField.getText().strip(), command,
                    List.copyOf(args), Map.copyOf(env), enabledSwitch.isSelected()));
        }
    }

    /**
     * 一行环境变量。
     */
    private final class EnvRow extends FStack {

        /** 键输入。 */
        private final transient JTextField keyField = new JTextField();

        /** 值输入。 */
        private final transient JTextField valueField = new JTextField();

        /**
         * 创建环境变量行。
         *
         * @param key   键
         * @param value 值
         */
        private EnvRow(String key, String value) {
            super(FStackDirection.HORIZONTAL, 6);
            setOpaque(false);
            keyField.setText(key);
            keyField.putClientProperty("JTextField.placeholderText",
                    I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_KEY));
            keyField.getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_KEY));
            styleInput(keyField, true);
            Dimension keySize = new Dimension(150, WorkbenchMetrics.FORM_INPUT_HEIGHT);
            keyField.setPreferredSize(keySize);
            keyField.setMinimumSize(keySize);
            keyField.setMaximumSize(keySize);

            valueField.setText(value);
            valueField.getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_VALUE));
            styleInput(valueField, true);

            MiniButton remove = new MiniButton(I18n.get(I18nKeys.UI_AGENT_EDIT_ENV_REMOVE));
            remove.addActionListener(event -> {
                envEntries.remove(this);
                envRows.remove(this);
                envRows.revalidate();
                envRows.repaint();
            });

            add(keyField, FStackAlignment.CENTER);
            add(valueField);
            setGrow(valueField, true);
            add(remove, FStackAlignment.CENTER);
        }

        /**
         * 键文本。
         *
         * @return 键
         */
        private String keyText() {
            return keyField.getText();
        }

        /**
         * 值文本。
         *
         * @return 值
         */
        private String valueText() {
            return valueField.getText();
        }
    }

    /**
     * 字段错误行（原型 {@code .field-error}：12px 危险色 + 图标）。
     */
    private static final class ErrorLine extends JPanel {

        /** 错误文案。 */
        private transient String message;

        /**
         * 创建错误行。
         */
        private ErrorLine() {
            super(null);
            setOpaque(false);
            setVisible(false);
        }

        /**
         * 设置错误文案（null 表示隐藏）。
         *
         * @param message 文案
         */
        private void setMessage(String message) {
            this.message = message;
            setVisible(message != null && !message.isBlank());
            revalidate();
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            return isVisible() ? new Dimension(0, 16) : new Dimension(0, 0);
        }

        @Override
        protected void paintComponent(java.awt.Graphics graphics) {
            if (message == null || message.isBlank()) {
                return;
            }
            java.awt.Graphics2D copy = (java.awt.Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                com.fablecode.ui.icon.FableCodeIcons.of(IconName.ALERT_CIRCLE, ERROR_ICON_SIZE,
                                FableCodeTokens.dangerText())
                        .paintIcon(this, copy, 0, (getHeight() - ERROR_ICON_SIZE) / 2);
                copy.setFont(FableCodeTokens.fontMeta().deriveFont(11.5f));
                copy.setColor(FableCodeTokens.dangerText());
                java.awt.FontMetrics metrics = copy.getFontMetrics();
                copy.drawString(message, ERROR_ICON_SIZE + 5,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
            } finally {
                copy.dispose();
            }
        }
    }
}
