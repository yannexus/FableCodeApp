package com.fablecode.ui.settings;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;

/**
 * Agent 配置表（原型的 {@code .agent-table}）。
 *
 * <p>为什么不用 {@code FTable}：框架表格的行高固定 40、单元格左右内边距 12，
 * 且 {@code Default} 列需要画 14px 圆点、{@code Enabled} 列需要画 30 × 17 的开关
 * ——用 {@code TableCellRenderer} 塞这些自绘控件要重写每个单元格的尺寸协议，
 * 而本表只有「行选择」一种交互，没有任何排序/编辑/列宽拖拽需求。
 * 因此这里用 {@link FStack} 自排（ADR-012：不引入 Swing 原生布局管理器）。</p>
 *
 * <p>结构与原型一致：表头一行 + 数据行；最后一行不画底部分隔线；选中行用强调柔和底。</p>
 */
final class AgentTable extends JPanel {

    /** 列宽配额权重：Name 弹性、ID / Command 等宽、Default / Enabled 固定。 */
    private static final int COL_ID_WEIGHT = 130;

    /** Command 列宽。 */
    private static final int COL_COMMAND_WEIGHT = 170;

    /** Default 列宽（原型约 76）。 */
    private static final int COL_DEFAULT_WIDTH = 76;

    /** Enabled 列宽（原型约 76）。 */
    private static final int COL_ENABLED_WIDTH = 76;

    /** 单元格左右内边距（原型 10）。 */
    private static final int CELL_PADDING = WorkbenchMetrics.SETTINGS_TABLE_CELL_PADDING;

    /** 表头。 */
    private final transient HeaderRow header = new HeaderRow();

    /** 空态（无 Agent 时替代数据行，原型 {@code #agentEmpty}）。 */
    private final transient EmptyState emptyState = new EmptyState();

    /**
     * 数据行容器。
     *
     * <p>刻意用空布局而不是 {@link FStack}：行的首选高度取决于列宽（Name 列要按宽度省略），
     * 交给布局管理器就多了一轮「先按 0 宽算、再按真实宽重算」的抖动，而这里所有行都是
     * 等高定宽，几何在 {@link #doLayout()} 一次算清更直观。</p>
     */
    private final transient JPanel rows = new JPanel(null);

    /** 当前行数据。 */
    private final transient List<AgentRow> data = new ArrayList<>();

    /** 行启用开关变化回调。 */
    private transient java.util.function.BiConsumer<AgentRow, Boolean> onEnabledChanged;

    /** 选中行变化回调。 */
    private transient java.util.function.Consumer<AgentRow> onSelectionChanged;

    /** 当前选中行下标（-1 表示未选中）。 */
    private int selectedIndex = -1;

    /** 启用开关列表（与 {@link #data} 同序）。 */
    private final transient List<SwitchToggle> switches = new ArrayList<>();

    /**
     * 创建表格。
     */
    AgentTable() {
        super(null);
        setOpaque(false);
        setBorder(BorderFactory.createLineBorder(FableCodeTokens.border(), 1, true));
        add(header);
        add(rows);
        rows.setOpaque(false);
        rows.setLayout(null);
        add(emptyState);
        emptyState.setVisible(false);
    }

    /**
     * 注册启用开关变化回调。
     *
     * @param listener 回调（行、新状态）
     */
    void onEnabledChanged(java.util.function.BiConsumer<AgentRow, Boolean> listener) {
        this.onEnabledChanged = listener;
    }

    /**
     * 注册选中行变化回调。
     *
     * @param listener 回调（被选中的行）
     */
    void onSelectionChanged(java.util.function.Consumer<AgentRow> listener) {
        this.onSelectionChanged = listener;
    }

    /**
     * 整体替换数据。
     *
     * @param rows 行数据
     */
    void setRows(List<AgentRow> rows) {
        data.clear();
        data.addAll(rows == null ? List.of() : rows);
        rebuild();
    }

    /**
     * 取当前行数据副本。
     *
     * @return 行数据
     */
    public List<AgentRow> rows() {
        return List.copyOf(data);
    }

    /**
     * 取当前选中的行。
     *
     * @return 选中行；未选中时为 null
     */
    public AgentRow selectedRow() {
        return selectedIndex >= 0 && selectedIndex < data.size() ? data.get(selectedIndex) : null;
    }

    /**
     * 按 id 选中一行。
     *
     * @param id Agent id；找不到时清空选中
     */
    public void selectById(String id) {
        int index = -1;
        for (int position = 0; position < data.size(); position++) {
            if (data.get(position).id().equals(id)) {
                index = position;
                break;
            }
        }
        selectIndex(index);
    }

    /**
     * 按下标选中行。
     *
     * @param index 下标；-1 表示清空
     */
    private void selectIndex(int index) {
        if (index == selectedIndex) {
            return;
        }
        selectedIndex = index;
        for (int position = 0; position < rows.getComponentCount(); position++) {
            if (rows.getComponent(position) instanceof DataRow row) {
                row.refreshSelection(position == index);
            }
        }
        if (onSelectionChanged != null && index >= 0 && index < data.size()) {
            onSelectionChanged.accept(data.get(index));
        }
        repaint();
    }

    /**
     * 重建行组件。
     */
    private void rebuild() {
        // 空列表：换成居中空态，而不是留一个只有表头的空表格（原型 #settings-empty）。
        boolean empty = data.isEmpty();
        header.setVisible(!empty);
        rows.setVisible(!empty);
        emptyState.setVisible(empty);
        // 原型里空态是表格「之外」的一段说明（#agentEmpty 在 .agent-table 之后），
        // 所以空列表时整块不再画表格边框与底色。
        setBorder(empty ? BorderFactory.createEmptyBorder()
                : BorderFactory.createLineBorder(FableCodeTokens.border(), 1, true));
        rows.removeAll();
        switches.clear();
        for (int index = 0; index < data.size(); index++) {
            AgentRow row = data.get(index);
            SwitchToggle toggle = new SwitchToggle(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_ENABLED)
                    + " " + row.displayName());
            toggle.setSelected(row.enabled());
            toggle.addItemListener(event -> {
                int position = data.indexOf(row);
                if (position < 0) {
                    return;
                }
                boolean enabled = toggle.isSelected();
                data.set(position, row.withEnabled(enabled));
                if (onEnabledChanged != null) {
                    onEnabledChanged.accept(row, enabled);
                }
            });
            switches.add(toggle);
            DataRow component = new DataRow(index, row, toggle);
            component.refreshSelection(index == selectedIndex);
            rows.add(component);
        }
        revalidate();
        repaint();
    }

    /**
     * 设置启用开关的可用性（只读时禁用）。
     *
     * @param enabled 是否可用
     */
    void setEditingEnabled(boolean enabled) {
        for (SwitchToggle toggle : switches) {
            toggle.setEnabled(enabled);
        }
    }

    @Override
    public void doLayout() {
        int inset = getInsets().left;
        int width = Math.max(0, getWidth() - getInsets().left - getInsets().right);
        int y = getInsets().top;
        if (data.isEmpty()) {
            emptyState.setBounds(inset, y, width, WorkbenchMetrics.EMPTY_TABLE_HEIGHT);
            return;
        }
        header.setBounds(inset, y, width, WorkbenchMetrics.SETTINGS_TABLE_HEADER_HEIGHT);
        y += WorkbenchMetrics.SETTINGS_TABLE_HEADER_HEIGHT;
        int rowHeight = WorkbenchMetrics.SETTINGS_TABLE_ROW_HEIGHT;
        int rowsHeight = rows.getComponentCount() * rowHeight;
        rows.setBounds(inset, y, width, rowsHeight);
        for (int index = 0; index < rows.getComponentCount(); index++) {
            rows.getComponent(index).setBounds(0, index * rowHeight, width, rowHeight);
        }
    }

    @Override
    public Dimension getPreferredSize() {
        int height = data.isEmpty()
                ? WorkbenchMetrics.EMPTY_TABLE_HEIGHT
                : WorkbenchMetrics.SETTINGS_TABLE_HEADER_HEIGHT
                + data.size() * WorkbenchMetrics.SETTINGS_TABLE_ROW_HEIGHT;
        return new Dimension(0, height);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    /**
     * 五列的横向位置与宽度（表头与数据行共用，保证列首严格对齐）。
     *
     * @param totalWidth 可用宽度
     * @return 各列宽度数组
     */
    static int[] columnWidths(int totalWidth) {
        int fixed = COL_DEFAULT_WIDTH + COL_ENABLED_WIDTH;
        int remaining = Math.max(0, totalWidth - fixed);
        int idWidth = COL_ID_WEIGHT;
        int commandWidth = COL_COMMAND_WEIGHT;
        int nameWidth = Math.max(60, remaining - idWidth - commandWidth);
        return new int[]{nameWidth, idWidth, commandWidth, COL_DEFAULT_WIDTH, COL_ENABLED_WIDTH};
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (!data.isEmpty()) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                copy.setColor(FableCodeTokens.surface());
                copy.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                        WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);
            } finally {
                copy.dispose();
            }
        }
        super.paintComponent(graphics);
    }

    /**
     * 空态（原型 {@code .agent-empty}：一句标题 + 一句下一步说明，居中）。
     *
     * <p>只说明「现在没有」和「下一步做什么」，不摆一个点了没反应的按钮：
     * 新建入口由工具栏的 Add 承担。</p>
     */
    private static final class EmptyState extends JPanel {

        /**
         * 创建空态。
         */
        private EmptyState() {
            super(null);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                String title = I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EMPTY_TITLE);
                String body = I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EMPTY_BODY);
                int centerY = getHeight() / 2;

                copy.setFont(FableCodeTokens.fontControl());
                copy.setColor(FableCodeTokens.textSecondary());
                FontMetrics titleMetrics = copy.getFontMetrics();
                copy.drawString(title, (getWidth() - titleMetrics.stringWidth(title)) / 2,
                        centerY - 6);

                copy.setFont(FableCodeTokens.fontMeta());
                copy.setColor(FableCodeTokens.textMuted());
                FontMetrics bodyMetrics = copy.getFontMetrics();
                copy.drawString(body, (getWidth() - bodyMetrics.stringWidth(body)) / 2,
                        centerY - 6 + 18);
            } finally {
                copy.dispose();
            }
        }
    }

    /**
     * 表头行。
     */
    private static final class HeaderRow extends JPanel {

        /** 列标题。 */
        private static final String[] TITLES = {
                I18nKeys.UI_SETTINGS_AGENTS_COL_NAME,
                I18nKeys.UI_SETTINGS_AGENTS_COL_ID,
                I18nKeys.UI_SETTINGS_AGENTS_COL_COMMAND,
                I18nKeys.UI_SETTINGS_AGENTS_COL_DEFAULT,
                I18nKeys.UI_SETTINGS_AGENTS_COL_ENABLED
        };

        /**
         * 创建表头。
         */
        private HeaderRow() {
            super(null);
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                copy.setColor(FableCodeTokens.surface());
                copy.fillRect(0, 0, getWidth(), getHeight());
                copy.setColor(FableCodeTokens.border());
                copy.fillRect(0, getHeight() - 1, getWidth(), 1);

                copy.setFont(FableCodeTokens.fontMeta());
                copy.setColor(FableCodeTokens.textMuted());
                int[] widths = columnWidths(getWidth());
                int x = 0;
                int baseline = (getHeight() - copy.getFontMetrics().getHeight()) / 2
                        + copy.getFontMetrics().getAscent();
                for (int column = 0; column < TITLES.length && column < widths.length; column++) {
                    copy.drawString(I18n.get(TITLES[column]), x + CELL_PADDING, baseline);
                    x += widths[column];
                }
            } finally {
                copy.dispose();
            }
        }
    }

    /**
     * 数据行。
     */
    private final class DataRow extends JPanel {

        /** 行下标。 */
        private final transient int index;

        /** 行数据。 */
        private final transient AgentRow row;

        /** 选中态。 */
        private transient boolean selected;

        /**
         * 创建数据行。
         *
         * @param index  下标
         * @param row    行数据
         * @param toggle 启用开关
         */
        private DataRow(int index, AgentRow row, SwitchToggle toggle) {
            super(null);
            this.index = index;
            this.row = row;
            setOpaque(false);
            add(toggle);
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mousePressed(java.awt.event.MouseEvent event) {
                    selectIndex(index);
                }
            });
            getAccessibleContext().setAccessibleName(row.displayName() + " (" + row.id() + ")");
        }

        /**
         * 刷新选中态。
         *
         * @param selected 是否选中
         */
        void refreshSelection(boolean selected) {
            this.selected = selected;
            repaint();
        }

        @Override
        public void doLayout() {
            int[] widths = columnWidths(getWidth());
            int x = widths[0] + widths[1] + widths[2] + widths[3];
            Component toggle = getComponent(0);
            int toggleWidth = toggle.getPreferredSize().width;
            // Enabled 列按单元格左内边距对齐（与表头文字同一列首）。
            toggle.setBounds(x + CELL_PADDING, (getHeight() - toggle.getPreferredSize().height) / 2,
                    toggleWidth, toggle.getPreferredSize().height);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                if (selected) {
                    copy.setColor(FableCodeTokens.accentSoft());
                    copy.fillRect(0, 0, getWidth(), getHeight());
                }
                copy.setColor(FableCodeTokens.border());
                copy.fillRect(0, getHeight() - 1, getWidth(), 1);

                int[] widths = columnWidths(getWidth());

                // Name：13px 正文色，超长省略。
                copy.setFont(FableCodeTokens.fontControl());
                copy.setColor(FableCodeTokens.textSecondary());
                int nameBaseline = (getHeight() - copy.getFontMetrics().getHeight()) / 2
                        + copy.getFontMetrics().getAscent();
                drawEllipsized(copy, row.displayName(), 0, widths[0], nameBaseline);

                // ID / Command：12px 等宽。
                copy.setFont(FableCodeTokens.fontMono());
                copy.setColor(FableCodeTokens.text());
                int monoBaseline = (getHeight() - copy.getFontMetrics().getHeight()) / 2
                        + copy.getFontMetrics().getAscent();
                int x = widths[0];
                drawEllipsized(copy, row.id(), x, widths[1], monoBaseline);
                x += widths[1];
                copy.setColor(FableCodeTokens.textSecondary());
                drawEllipsized(copy, row.commandLine(), x, widths[2], monoBaseline);

                // Default：14px 圆点。
                int dotX = x + widths[2] + CELL_PADDING;
                int dotSize = WorkbenchMetrics.RADIO_DOT_SIZE;
                int dotY = (getHeight() - dotSize) / 2;
                copy.setColor(row.isDefault() ? FableCodeTokens.accent()
                        : FableCodeTokens.borderStrong());
                copy.setStroke(new java.awt.BasicStroke(1.5f));
                copy.draw(new java.awt.geom.Ellipse2D.Float(dotX, dotY, dotSize, dotSize));
                if (row.isDefault()) {
                    copy.setColor(FableCodeTokens.accent());
                    copy.fill(new java.awt.geom.Ellipse2D.Float(dotX + 3, dotY + 3,
                            dotSize - 6, dotSize - 6));
                }

                // Enabled 列的开关由子组件绘制，这里只保留分隔线。
            } finally {
                copy.dispose();
            }
        }

        /**
         * 画一段可能被截断的文本。
         *
         * @param graphics 画笔
         * @param text     文本
         * @param x        列起点
         * @param width    列宽
         * @param baseline 基线
         */
        private void drawEllipsized(Graphics2D graphics, String text, int x, int width, int baseline) {
            int available = Math.max(0, width - CELL_PADDING * 2);
            Font current = graphics.getFont();
            String fitted = com.fablecode.ui.component.TextFit.ellipsize(text,
                    graphics.getFontMetrics(current), available);
            graphics.drawString(fitted, x + CELL_PADDING, baseline);
        }
    }
}
