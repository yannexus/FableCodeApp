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
import javax.swing.JTextField;
import java.awt.Dimension;
import java.util.List;
import java.util.function.Consumer;

/**
 * Logging 设置页（原型 {@code .settings-inner[data-pane=logging]}）。
 *
 * <p>两组按其生效时机分开：「即时生效」（级别、缓冲行数）与「下次启动生效」
 * （协议报文、内容记录、轮转）——{@code UI_DESIGN.md} §9.4 明确要求分组说明，
 * 因为这直接决定用户改完要不要重启。</p>
 *
 * <p>协议报文与会话内容两个开关默认关闭：它们会把文件内容与会话正文写盘，
 * 默认打开等于「默默记录用户与 Agent 的全部对话」。</p>
 */
public final class LoggingPage extends SettingsPage {

    /** 设置行标签与控件之间的间距（原型 gap 16）。 */
    private static final int ROW_GAP = WorkbenchMetrics.SETTINGS_ROW_GAP;

    /** 缓冲行数默认值（与 {@code LogConfig.DEFAULT_UI_BUFFER_LINES} 一致）。 */
    private static final int DEFAULT_BUFFER_LINES = 2000;

    /** 保留天数默认值。 */
    private static final int DEFAULT_RETAIN_DAYS = 7;

    /** 单文件大小默认值（MB）。 */
    private static final int DEFAULT_MAX_FILE_SIZE_MB = 8;

    /** 日志级别选项（显示值，与 LogLevel 枚举同名）。 */
    private static final List<String> LEVELS = List.of("Error", "Warn", "Info", "Debug");

    /** ACP 协议级别选项（原型含 Off）。 */
    private static final List<String> ACP_LEVELS = List.of("Off", "Info", "Debug");

    /** 日志目录行宿主（路径由应用层在 setLogDirectory 时注入）。 */
    private final transient FStack directoryHost = new FStack(FStackDirection.VERTICAL, 0);

    /** 日志级别分段控件。 */
    private final transient SegmentedControl levelControl;

    /** 协议级别分段控件。 */
    private final transient SegmentedControl acpLevelControl;

    /** 缓冲行数输入框。 */
    private final transient JTextField bufferField = new JTextField();

    /** 协议报文记录开关。 */
    private final transient SwitchToggle protocolSwitch;

    /** 会话内容记录开关。 */
    private final transient SwitchToggle contentSwitch;

    /** 保留天数输入框。 */
    private final transient JTextField retainField = new JTextField();

    /** 单文件大小输入框。 */
    private final transient JTextField sizeField = new JTextField();

    /** 未保存提示。 */
    private final transient JLabel unsavedLabel = new JLabel(I18n.get(I18nKeys.UI_SETTINGS_UNSAVED));

    /** 保存按钮。 */
    private final transient JButton saveButton = new JButton(I18n.get(I18nKeys.UI_SETTINGS_SAVE));

    /** 取消按钮。 */
    private final transient JButton cancelButton = new SecondaryButton(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));

    /** 打开日志目录回调。 */
    private transient Runnable onOpenDirectory;

    /** 保存请求回调。 */
    private transient Consumer<LoggingDraft> onSaveRequested;

    /**
     * 日志设置的草稿值（保存时回传给应用层；应用层负责落盘）。
     *
     * @param level           日志级别（Error/Warn/Info/Debug）
     * @param acpLevel        ACP 协议级别（Off/Info/Debug）
     * @param bufferLines     内存缓冲行数
     * @param logProtocol     是否记录协议报文
     * @param logContent      是否记录会话内容
     * @param retainDays      日志保留天数
     * @param maxFileSizeMb   单文件大小上限（MB）
     */
    public record LoggingDraft(String level, String acpLevel, int bufferLines, boolean logProtocol,
                               boolean logContent, int retainDays, int maxFileSizeMb) {
    }

    /**
     * 创建 Logging 页。
     */
    public LoggingPage() {
        super(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_TITLE), I18n.get(I18nKeys.UI_SETTINGS_LOGGING_DESC));

        levelControl = new SegmentedControl(LEVELS, "Info", I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL));
        acpLevelControl = new SegmentedControl(ACP_LEVELS, "Info",
                I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL));
        protocolSwitch = new SwitchToggle(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL));
        contentSwitch = new SwitchToggle(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT));
        // 默认关闭：两个开关都会把内容写到磁盘。
        protocolSwitch.setSelected(false);
        contentSwitch.setSelected(false);

        // 注意：这里传的是 key，不是已本地化文案——styleNumberField 内部会取一次。
        bufferField.setText(String.valueOf(DEFAULT_BUFFER_LINES));
        retainField.setText(String.valueOf(DEFAULT_RETAIN_DAYS));
        sizeField.setText(String.valueOf(DEFAULT_MAX_FILE_SIZE_MB));
        styleNumberField(bufferField, I18nKeys.UI_SETTINGS_LOGGING_BUFFER);
        styleNumberField(retainField, I18nKeys.UI_SETTINGS_LOGGING_RETAIN_DAYS);
        styleNumberField(sizeField, I18nKeys.UI_SETTINGS_LOGGING_MAX_SIZE);

        sections().add(createSectionGroup(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_NOW), true, List.of(
                new RowSpec(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL),
                        I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL_DESC), levelControl),
                new RowSpec(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL),
                        I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL_DESC), acpLevelControl),
                new RowSpec(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_BUFFER),
                        I18n.get(I18nKeys.UI_SETTINGS_LOGGING_BUFFER_DESC), bufferField))));

        JPanel rotationControl = createRotationControl();
        sections().add(createSectionGroup(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_RESTART), true, List.of(
                new RowSpec(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL),
                        I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL_DESC), protocolSwitch),
                new RowSpec(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT),
                        I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT_DESC), contentSwitch),
                new RowSpec(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ROTATION),
                        I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ROTATION_DESC), rotationControl))));

        sections().add(createSpacer(WorkbenchMetrics.SETTINGS_CONFIG_TOP));
        sections().add(directoryHost);
        sections().add(createFooter());
    }

    /**
     * 装配日志目录（由应用层给出真实路径）。
     *
     * @param path 日志目录完整路径
     */
    public void setLogDirectory(String path) {
        directoryHost.removeAll();
        directoryHost.setOpaque(false);
        directoryHost.add(ConfigPathRow.forLogs(path, () -> {
            if (onOpenDirectory != null) {
                onOpenDirectory.run();
            }
        }));
        revalidate();
        repaint();
    }

    /**
     * 用已有配置回填控件（打开页面时调用）。
     *
     * @param level        日志级别
     * @param acpLevel     ACP 协议级别
     * @param bufferLines  缓冲行数
     * @param logProtocol  是否记录协议报文
     * @param logContent   是否记录会话内容
     * @param retainDays   保留天数
     * @param maxFileSizeMb 单文件大小上限
     */
    public void setValues(String level, String acpLevel, int bufferLines, boolean logProtocol,
                          boolean logContent, int retainDays, int maxFileSizeMb) {
        levelControl.setSelectedValue(level);
        acpLevelControl.setSelectedValue(acpLevel);
        bufferField.setText(String.valueOf(bufferLines));
        protocolSwitch.setSelected(logProtocol);
        contentSwitch.setSelected(logContent);
        retainField.setText(String.valueOf(retainDays));
        sizeField.setText(String.valueOf(maxFileSizeMb));
        markSaved();
    }

    /**
     * 取当前控件值组成的草稿。
     *
     * @return 草稿
     */
    public LoggingDraft draft() {
        return new LoggingDraft(levelControl.selectedValue(), acpLevelControl.selectedValue(),
                parseInt(bufferField.getText(), DEFAULT_BUFFER_LINES), protocolSwitch.isSelected(),
                contentSwitch.isSelected(), parseInt(retainField.getText(), DEFAULT_RETAIN_DAYS),
                parseInt(sizeField.getText(), DEFAULT_MAX_FILE_SIZE_MB));
    }

    /**
     * 注册打开日志目录回调。
     *
     * @param listener 回调
     */
    public void onOpenDirectory(Runnable listener) {
        this.onOpenDirectory = listener;
    }

    /**
     * 注册保存请求回调。
     *
     * @param listener 回调（草稿）
     */
    public void onSaveRequested(Consumer<LoggingDraft> listener) {
        this.onSaveRequested = listener;
    }

    /**
     * 标记未保存（任一控件改动即触发）。
     */
    public void markDirty() {
        unsavedLabel.setVisible(true);
        saveButton.setEnabled(true);
    }

    /**
     * 标记已保存。
     */
    public void markSaved() {
        unsavedLabel.setVisible(false);
        saveButton.setEnabled(false);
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
     * 测试辅助：取「Log protocol messages」开关。
     *
     * @return 开关
     */
    SwitchToggle loggingSwitchForTest() {
        return protocolSwitch;
    }

    /**
     * 创建一组设置行。
     *
     * @param title      分组标题
     * @param withTopGap 是否在分组上方留白
     * @param rows       设置行
     * @return 分组容器
     */
    private JPanel createSectionGroup(String title, boolean withTopGap, List<RowSpec> rows) {
        FStack group = new FStack(FStackDirection.VERTICAL, 0);
        group.setOpaque(false);
        if (withTopGap) {
            group.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_SECTION_TOP, 0, 0, 0));
        }
        JLabel titleLabel = new JLabel(title.toUpperCase(java.util.Locale.ROOT));
        titleLabel.setFont(FableCodeTokens.fontMeta().deriveFont(11f));
        titleLabel.setForeground(FableCodeTokens.textMuted());
        titleLabel.setBorder(BorderFactory.createEmptyBorder(0, 0,
                WorkbenchMetrics.SETTINGS_SECTION_TITLE_BOTTOM, 0));
        group.add(titleLabel);

        for (int index = 0; index < rows.size(); index++) {
            RowSpec spec = rows.get(index);
            group.add(new SettingRow(spec, index == 0, index == rows.size() - 1));
        }
        return group;
    }

    /**
     * 创建轮转控件（保留天数 + 单文件大小）。
     *
     * @return 控件容器
     */
    private JPanel createRotationControl() {
        FStack row = new FStack(FStackDirection.HORIZONTAL, 6);
        row.setOpaque(false);
        row.add(unitLabel(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_KEEP)), FStackAlignment.CENTER);
        row.add(retainField, FStackAlignment.CENTER);
        row.add(unitLabel(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_DAYS)), FStackAlignment.CENTER);
        row.add(sizeField, FStackAlignment.CENTER);
        row.add(unitLabel(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_MB)), FStackAlignment.CENTER);
        return row;
    }

    /**
     * 创建单位说明标签。
     *
     * @param text 文案
     * @return 标签
     */
    private static JLabel unitLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(FableCodeTokens.fontMeta());
        label.setForeground(FableCodeTokens.textMuted());
        return label;
    }

    /**
     * 创建底部工具栏与保存区。
     *
     * @return 容器
     */
    private JPanel createFooter() {
        FStack holder = new FStack(FStackDirection.VERTICAL, 0);
        holder.setOpaque(false);

        MiniButton openDir = new MiniButton(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_OPEN_DIR));
        openDir.addActionListener(event -> {
            if (onOpenDirectory != null) {
                onOpenDirectory.run();
            }
        });
        FStack toolbar = new FStack(FStackDirection.HORIZONTAL, WorkbenchMetrics.SETTINGS_TOOLBAR_GAP);
        toolbar.setOpaque(false);
        toolbar.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_TOOLBAR_TOP, 0, 0, 0));
        toolbar.add(openDir, FStackAlignment.CENTER);
        holder.add(toolbar);

        FStack foot = new FStack(FStackDirection.HORIZONTAL, 10);
        foot.setOpaque(false);
        foot.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_FOOT_TOP, 0, 0, 0));

        unsavedLabel.setFont(FableCodeTokens.fontMeta());
        unsavedLabel.setForeground(FableCodeTokens.warning());
        unsavedLabel.setVisible(false);
        foot.add(unsavedLabel, FStackAlignment.CENTER);

        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        foot.add(spacer);
        foot.setGrow(spacer, true);

        JLabel note = new JLabel(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_FOOT_NOTE));
        note.setFont(FableCodeTokens.fontMeta().deriveFont(11.5f));
        note.setForeground(FableCodeTokens.textMuted());
        foot.add(note, FStackAlignment.CENTER);

        cancelButton.addActionListener(event -> markSaved());
        foot.add(cancelButton, FStackAlignment.CENTER);

        FButtonUI.setType(saveButton, FButtonUI.FButtonType.PRIMARY);
        // 度量必须显式给：FButtonUI 绘制文字用 metrics.fontSize，布局文字用 button.getFont()，
        // 两者不一致时文字会被画进按另一个字号算出的框里，视觉上就是「没居中」。
        // 这里与 Cancel 用同一套度量（32 / 12 / 13），与原型 .btn 的 0 12 对齐。
        FButtonUI.setMetrics(saveButton, new FControlMetrics(WorkbenchMetrics.STANDARD_BUTTON_HEIGHT,
                WorkbenchMetrics.STANDARD_BUTTON_PADDING, 13, WorkbenchMetrics.RADIUS, 0));
        saveButton.setFont(FableCodeTokens.fontControl());
        saveButton.setEnabled(false);
        saveButton.addActionListener(event -> {
            if (onSaveRequested != null) {
                onSaveRequested.accept(draft());
            }
        });
        foot.add(saveButton, FStackAlignment.CENTER);

        holder.add(foot);

        // 任一控件改动 → 标记未保存（只在用户操作时触发）。
        levelControl.onSelected(value -> markDirty());
        acpLevelControl.onSelected(value -> markDirty());
        protocolSwitch.addItemListener(event -> markDirty());
        contentSwitch.addItemListener(event -> markDirty());
        javax.swing.event.DocumentListener dirty = new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent event) {
                markDirty();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent event) {
                markDirty();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent event) {
                markDirty();
            }
        };
        bufferField.getDocument().addDocumentListener(dirty);
        retainField.getDocument().addDocumentListener(dirty);
        sizeField.getDocument().addDocumentListener(dirty);

        return holder;
    }

    /**
     * 样式化紧凑数字输入框。
     *
     * @param field            输入框
     * @param accessibleNameKey 可访问名称
     */
    private static void styleNumberField(JTextField field, String accessibleNameKey) {
        field.setFont(FableCodeTokens.fontMono());
        field.setForeground(FableCodeTokens.text());
        field.setBackground(FableCodeTokens.sunken());
        field.setCaretColor(FableCodeTokens.text());
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(FableCodeTokens.borderStrong(), 1, true),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        Dimension size = new Dimension(WorkbenchMetrics.COMPACT_INPUT_WIDTH,
                WorkbenchMetrics.COMPACT_INPUT_HEIGHT);
        field.setPreferredSize(size);
        field.setMinimumSize(size);
        field.setMaximumSize(size);
        field.getAccessibleContext().setAccessibleName(I18n.get(accessibleNameKey));
    }

    /**
     * 解析整数（非法或越界回退默认值）。
     *
     * @param text         文本
     * @param defaultValue 默认值
     * @return 解析结果
     */
    private static int parseInt(String text, int defaultValue) {
        try {
            int value = Integer.parseInt(text.trim());
            return value > 0 ? value : defaultValue;
        } catch (NumberFormatException e) {
            return defaultValue;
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

    /**
     * 一行设置项的描述。
     *
     * @param title       标签
     * @param description 说明
     * @param control     右侧控件
     */
    private record RowSpec(String title, String description, java.awt.Component control) {
    }

    /**
     * 单行设置项（原型 {@code .set-row}：标签弹性 + 右侧控件，行间 1px 分隔线）。
     */
    private static final class SettingRow extends JPanel {

        /** 行描述。 */
        private final transient RowSpec spec;

        /** 是否首行（画顶部线）。 */
        private final transient boolean first;

        /** 是否末行（不画底部线）。 */
        private final transient boolean last;

        /** 标签。 */
        private final transient SettingLabel label;

        /**
         * 创建设置行。
         *
         * @param spec  行描述
         * @param first 是否首行
         * @param last  是否末行
         */
        private SettingRow(RowSpec spec, boolean first, boolean last) {
            super(null);
            this.spec = spec;
            this.first = first;
            this.last = last;
            setOpaque(false);
            label = new SettingLabel(spec.title(), spec.description());
            add(label);
            if (spec.control() != null) {
                add(spec.control());
            }
            // 说明文字换行会改变行高，必须跟着重新布局。
            label.addComponentListener(new java.awt.event.ComponentAdapter() {
                @Override
                public void componentResized(java.awt.event.ComponentEvent event) {
                    revalidate();
                    getParent().revalidate();
                }
            });
        }

        @Override
        public void doLayout() {
            int paddingY = WorkbenchMetrics.SETTINGS_ROW_PADDING_Y;
            int width = getWidth();
            int controlWidth = spec.control() == null ? 0 : spec.control().getPreferredSize().width;
            int controlHeight = spec.control() == null ? 0 : spec.control().getPreferredSize().height;
            int labelWidth = Math.max(0, width - controlWidth - ROW_GAP);
            int available = Math.max(0, getHeight() - paddingY * 2);

            label.setBounds(0, paddingY, labelWidth, Math.max(available, label.getPreferredSize().height));
            if (spec.control() != null) {
                int controlX = width - controlWidth;
                int controlY = paddingY + Math.max(0, (available - controlHeight) / 2);
                spec.control().setBounds(controlX, controlY, controlWidth, controlHeight);
            }
        }

        @Override
        public Dimension getPreferredSize() {
            int paddingY = WorkbenchMetrics.SETTINGS_ROW_PADDING_Y;
            int labelWidth = Math.max(120, getWidth() - (spec.control() == null ? 0
                    : spec.control().getPreferredSize().width + ROW_GAP));
            int labelHeight = label.getPreferredSize().height;
            int controlHeight = spec.control() == null ? 0 : spec.control().getPreferredSize().height;
            int content = Math.max(labelHeight, controlHeight);
            return new Dimension(0, content + paddingY * 2);
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(java.awt.Graphics graphics) {
            super.paintComponent(graphics);
            if (first) {
                graphics.setColor(FableCodeTokens.border());
                graphics.fillRect(0, 0, getWidth(), 1);
            }
            if (!last) {
                graphics.setColor(FableCodeTokens.border());
                graphics.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        }
    }
}
