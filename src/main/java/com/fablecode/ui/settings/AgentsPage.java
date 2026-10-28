package com.fablecode.ui.settings;

import com.fable.components.FButtonUI;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Dimension;
import java.util.List;
import java.util.function.Consumer;

/**
 * Agents 设置页（原型 {@code .settings-inner[data-pane=agents]}）。
 *
 * <p>结构：标题 + 说明 → 配置路径行 →（可选）只读横幅 → 表格 → 工具栏 → 保存区。
 * 编辑动作只派发意图给应用层（{@link #onEditRequested} 等），页面自己不改配置：
 * 校验、外部修改检测与原子保存都在服务层（{@code UI_DESIGN.md} §9.3）。</p>
 *
 * <p>「未保存」可以由启用开关的改动触发，但页面从不假装保存成功——
 * 保存按钮只在应用层确认落盘之后才被 {@link #markSaved()} 清回。</p>
 */
public final class AgentsPage extends SettingsPage {

    /** 保存区左侧弹性留白。 */
    private static final int FOOT_GAP = 10;

    /** 配置路径行的宿主（装配顺序固定，替换行时不打乱其它小节）。 */
    private final transient FStack configHost = new FStack(FStackDirection.VERTICAL, 0);

    /** 配置路径行。 */
    private transient ConfigPathRow configRow;

    /** 只读横幅。 */
    private final transient ReadOnlyBanner banner;

    /** 表格。 */
    private final transient AgentTable table = new AgentTable();

    /** 工具栏。 */
    private final transient FStack toolbar = new FStack(FStackDirection.HORIZONTAL,
            WorkbenchMetrics.SETTINGS_TOOLBAR_GAP);

    /** 未保存提示。 */
    private final transient JLabel unsavedLabel = new JLabel(I18n.get(I18nKeys.UI_SETTINGS_UNSAVED));

    /** 保存按钮。 */
    private final transient JButton saveButton = new JButton(I18n.get(I18nKeys.UI_SETTINGS_SAVE));

    /** 取消按钮。 */
    private final transient JButton cancelButton = new SecondaryButton(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));

    /** 编辑请求回调。 */
    private transient Consumer<AgentRow> onEditRequested;

    /** 保存请求回调。 */
    private transient Consumer<List<AgentRow>> onSaveRequested;

    /** 重载请求回调。 */
    private transient Runnable onReloadRequested;

    /** 打开配置目录回调。 */
    private transient Runnable onOpenConfigRequested;

    /** 只读状态。 */
    private boolean readOnly;

    /**
     * 创建 Agents 页。
     */
    public AgentsPage() {
        super(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_TITLE), I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DESC));
        banner = new ReadOnlyBanner("");
        banner.setVisible(false);

        configHost.setOpaque(false);
        sections().add(createSpacer(WorkbenchMetrics.SETTINGS_CONFIG_TOP));
        sections().add(configHost);
        sections().add(banner);
        sections().add(createSpacer(WorkbenchMetrics.SETTINGS_TABLE_TOP));
        sections().add(table);
        sections().add(createToolbar());
        sections().add(createFoot());

        table.onEnabledChanged((row, enabled) -> markDirty());
    }

    /**
     * 装配配置路径行（路径与来源由应用层给出，不在页面里读文件系统）。
     *
     * @param path       配置文件完整路径
     * @param isUserFile 是否来自用户文件
     * @param readOnly   是否只读
     */
    public void setConfigPath(String path, boolean isUserFile, boolean readOnly) {
        this.readOnly = readOnly;
        configHost.removeAll();
        configRow = ConfigPathRow.forConfig(path, readOnly, isUserFile, () -> {
            if (onOpenConfigRequested != null) {
                onOpenConfigRequested.run();
            }
        }, () -> {
            if (onReloadRequested != null) {
                onReloadRequested.run();
            }
        });
        configHost.add(configRow);
        banner.setVisible(readOnly);
        banner.setMessage(readOnly
                ? I18n.get(I18nKeys.UI_SETTINGS_AGENTS_READONLY, parentOf(path)) : "");
        table.setEditingEnabled(!readOnly);
        applyEditingState();
        revalidate();
        repaint();
    }

    /**
     * 取父目录（用于只读横幅文案）。
     *
     * @param path 文件路径
     * @return 父目录路径；无法解析时原样返回
     */
    private static String parentOf(String path) {
        if (path == null) {
            return "";
        }
        int index = Math.max(path.lastIndexOf('\\'), path.lastIndexOf('/'));
        return index > 0 ? path.substring(0, index) : path;
    }

    /**
     * 整体替换表格数据（每次读取配置后调用）。
     *
     * @param rows 行数据
     */
    public void setAgents(List<AgentRow> rows) {
        table.setRows(rows);
        markSaved();
        revalidate();
        repaint();
    }

    /**
     * 取当前表格数据（保存时回传给应用层）。
     *
     * @return 行数据
     */
    public List<AgentRow> agents() {
        return table.rows();
    }

    /**
     * 注册编辑请求回调。
     *
     * @param listener 回调（被编辑的行）
     */
    public void onEditRequested(Consumer<AgentRow> listener) {
        this.onEditRequested = listener;
    }

    /**
     * 注册保存请求回调。
     *
     * @param listener 回调（当前全部行）
     */
    public void onSaveRequested(Consumer<List<AgentRow>> listener) {
        this.onSaveRequested = listener;
    }

    /**
     * 注册重载请求回调。
     *
     * @param listener 回调
     */
    public void onReloadRequested(Runnable listener) {
        this.onReloadRequested = listener;
    }

    /**
     * 注册「打开配置目录」回调。
     *
     * @param listener 回调
     */
    public void onOpenConfigRequested(Runnable listener) {
        this.onOpenConfigRequested = listener;
    }

    /**
     * 标记有未保存改动（启用开关、编辑弹窗保存等）。
     */
    public void markDirty() {
        unsavedLabel.setVisible(true);
        applyEditingState();
    }

    /**
     * 标记已保存（应用层确认落盘后调用）。
     */
    public void markSaved() {
        unsavedLabel.setVisible(false);
        applyEditingState();
    }

    /**
     * 是否还有未保存改动。
     *
     * @return true 表示有改动
     */
    public boolean isDirty() {
        return unsavedLabel.isVisible();
    }

    /**
     * 按 id 选中表格里的某一行（应用层同步「当前编辑对象」时用）。
     *
     * @param id Agent id；找不到时清空选中
     */
    public void selectAgent(String id) {
        table.selectById(id);
    }

    /**
     * 当前选中行的 id。
     *
     * @return id；无选中时为 null
     */
    public String selectedAgentId() {
        AgentRow row = table.selectedRow();
        return row == null ? null : row.id();
    }

    /**
     * 当前表格（测试用）。
     *
     * @return 表格
     */
    AgentTable table() {
        return table;
    }

    /**
     * 创建工具栏（原型 {@code .settings-toolbar}：五个小按钮）。
     *
     * @return 工具栏
     */
    private JPanel createToolbar() {
        FStack holder = new FStack(FStackDirection.VERTICAL, 0);
        holder.setOpaque(false);
        holder.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_TOOLBAR_TOP, 0, 0, 0));

        MiniButton add = new MiniButton(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_ADD));
        MiniButton edit = new MiniButton(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EDIT));
        MiniButton delete = new MiniButton(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DELETE));
        MiniButton setDefault = new MiniButton(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SET_DEFAULT));
        MiniButton check = new MiniButton(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK));

        edit.addActionListener(event -> {
            AgentRow selected = table.selectedRow();
            if (selected != null && onEditRequested != null) {
                onEditRequested.accept(selected);
            }
        });

        toolbar.setOpaque(false);
        toolbar.add(add, FStackAlignment.CENTER);
        toolbar.add(edit, FStackAlignment.CENTER);
        toolbar.add(delete, FStackAlignment.CENTER);
        toolbar.add(setDefault, FStackAlignment.CENTER);
        toolbar.add(check, FStackAlignment.CENTER);
        holder.add(toolbar);
        return holder;
    }

    /**
     * 创建保存区（原型 {@code .settings-foot}：未保存提示 + 说明 + 取消 + 保存）。
     *
     * @return 保存区
     */
    private JPanel createFoot() {
        FStack holder = new FStack(FStackDirection.VERTICAL, 0);
        holder.setOpaque(false);
        holder.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_FOOT_TOP, 0, 0, 0)));

        FStack row = new FStack(FStackDirection.HORIZONTAL, FOOT_GAP);
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_FOOT_PADDING_TOP, 0, 0, 0));

        unsavedLabel.setFont(FableCodeTokens.fontMeta());
        unsavedLabel.setForeground(FableCodeTokens.warning());
        unsavedLabel.setVisible(false);
        row.add(unsavedLabel, FStackAlignment.CENTER);

        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        row.add(spacer);
        row.setGrow(spacer, true);

        JLabel note = new JLabel(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_FOOT_NOTE));
        note.setFont(FableCodeTokens.fontMeta().deriveFont(11.5f));
        note.setForeground(FableCodeTokens.textMuted());
        row.add(note, FStackAlignment.CENTER);

        cancelButton.addActionListener(event -> markSaved());
        row.add(cancelButton, FStackAlignment.CENTER);

        FButtonUI.setType(saveButton, FButtonUI.FButtonType.PRIMARY);
        // 度量必须显式给：FButtonUI 绘制文字用 metrics.fontSize，布局文字用 button.getFont()，
        // 两者不一致时文字会被画进按另一个字号算出的框里，视觉上就是「没居中」。
        // 这里与 Cancel 用同一套度量（32 / 12 / 13），与原型 .btn 的 0 12 对齐。
        FButtonUI.setMetrics(saveButton, new FControlMetrics(WorkbenchMetrics.STANDARD_BUTTON_HEIGHT,
                WorkbenchMetrics.STANDARD_BUTTON_PADDING, 13, WorkbenchMetrics.RADIUS, 0));
        saveButton.setFont(FableCodeTokens.fontControl());
        saveButton.addActionListener(event -> {
            if (onSaveRequested != null) {
                onSaveRequested.accept(table.rows());
            }
        });
        row.add(saveButton, FStackAlignment.CENTER);

        holder.add(row);
        return holder;
    }

    /**
     * 按只读与未保存状态刷新按钮可用性。
     *
     * <p>只读时保存与编辑都禁用：留一个能点的保存按钮会让人以为改动能落盘。</p>
     */
    private void applyEditingState() {
        boolean canSave = !readOnly && unsavedLabel.isVisible();
        saveButton.setEnabled(canSave);
        if (readOnly) {
            for (java.awt.Component child : toolbar.getComponents()) {
                if (child instanceof JButton button) {
                    button.setEnabled(false);
                }
            }
        }
    }

    /**
     * 创建固定高度留白。
     *
     * @param height 高度
     * @return 留白面板
     */
    private static JPanel createSpacer(int height) {
        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        spacer.setPreferredSize(new Dimension(0, height));
        spacer.setMinimumSize(new Dimension(0, height));
        return spacer;
    }
}
