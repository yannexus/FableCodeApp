package com.fablecode.ui.conversation;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.ui.component.IconHolder;
import com.fablecode.ui.component.TextFit;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * 工具活动行（原型 {@code .tool-row}）：单行紧凑摘要 + 可展开详情。
 *
 * <p>摘要行固定 {@link WorkbenchMetrics#TOOL_ROW_HEIGHT} 高：展开箭头 + 工具图标 + 工具名 +
 * 目标（等宽、超长省略）+ 状态（图标 + 文案，按状态着色）+ 耗时。点击任意位置切换详情，
 * 详情为已脱敏的原始输入/结果摘要（等宽、可滚动）。</p>
 *
 * <p>与底部 Activity 抽屉共用同一 {@link ToolActivity} 模型，保证两处状态永远一致
 * （{@code UI_DESIGN.md} §6.2）。</p>
 */
public final class ToolActivityRow extends FStack {

    /** 元素间距。 */
    private static final int GAP = 8;

    /** 状态内图标与文字的间距。 */
    private static final int STATE_GAP = 5;

    /** 状态图标尺寸（原型 13）。 */
    private static final int STATE_ICON_SIZE = 13;

    /** 摘要行左右内边距（原型 0 2）。 */
    private static final int ROW_PADDING_X = 2;

    /** 详情区左右内边距（原型 2 24 10）。 */
    private static final int DETAIL_PADDING_X = WorkbenchMetrics.TOOL_DETAIL_INDENT;

    /** 详情区上下内边距。 */
    private static final int DETAIL_PADDING_Y = 2;

    /** 详情区底部内边距。 */
    private static final int DETAIL_PADDING_BOTTOM = 10;

    /** 展开箭头尺寸。 */
    private static final int CHEVRON_SIZE = 14;

    /** 展示模型。 */
    private final transient ToolActivity activity;

    /** 展开箭头。 */
    private final IconHolder chevron;

    /** 详情容器（展开时才可见）。 */
    private final JPanel detail;

    /** 摘要行容器。 */
    private final FStack summaryRow;

    /** 详情是否展开。 */
    private boolean expanded;

    /**
     * 创建工具活动行。
     *
     * @param activity 展示模型
     */
    public ToolActivityRow(ToolActivity activity) {
        super(FStackDirection.VERTICAL, 0);
        this.activity = activity;
        setOpaque(false);

        chevron = new IconHolder(IconName.CHEVRON_RIGHT, CHEVRON_SIZE, FableCodeTokens.textMuted());
        summaryRow = createSummaryRow();

        detail = createDetail();
        detail.setVisible(false);

        add(summaryRow);
        add(detail);
    }

    /**
     * 创建摘要行。
     *
     * @return 摘要行容器
     */
    private FStack createSummaryRow() {
        FStack row = new FStack(FStackDirection.HORIZONTAL, GAP);
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(0, ROW_PADDING_X, 0, ROW_PADDING_X));
        row.setPreferredSize(new Dimension(0, WorkbenchMetrics.TOOL_ROW_HEIGHT));

        row.add(chevron, FStackAlignment.CENTER);
        row.add(new IconHolder(iconOf(activity.kind()), WorkbenchMetrics.TOOL_ROW_ICON_SIZE,
                FableCodeTokens.textSecondary()), FStackAlignment.CENTER);

        JLabel name = new JLabel(resolveName());
        name.setFont(FableCodeTokens.fontTool());
        name.setForeground(FableCodeTokens.textSecondary());
        row.add(name, FStackAlignment.CENTER);

        // 目标吃掉中间剩余宽度：这样省略号才有意义（与树节点同一处理）。
        TargetLabel target = new TargetLabel(activity.target());
        target.setFont(FableCodeTokens.fontMono());
        target.setForeground(FableCodeTokens.textMuted());
        row.add(target);
        row.setGrow(target, true);

        row.add(createStateView(), FStackAlignment.CENTER);

        if (!activity.duration().isBlank()) {
            JLabel duration = new JLabel(activity.duration());
            duration.setFont(FableCodeTokens.fontMono());
            duration.setForeground(FableCodeTokens.textMuted());
            row.add(duration, FStackAlignment.CENTER);
        }

        if (activity.hasDetail()) {
            takeClicks(row);
        }
        return row;
    }

    /**
     * 创建状态视图：图标 + 文案，颜色随状态变化（状态不只靠颜色表达，文案同时给出结论）。
     *
     * @return 状态组件
     */
    private JComponent createStateView() {
        Color color = stateColor();
        FStack state = new FStack(FStackDirection.HORIZONTAL, STATE_GAP);
        state.setOpaque(false);
        state.add(new IconHolder(stateIcon(), STATE_ICON_SIZE, color), FStackAlignment.CENTER);
        JLabel label = new JLabel(I18n.get(resolveStatusKey()));
        label.setFont(FableCodeTokens.fontMeta());
        label.setForeground(color);
        state.add(label, FStackAlignment.CENTER);
        return state;
    }

    /**
     * 创建详情区（每行一条、等宽）。
     *
     * @return 详情容器
     */
    private JPanel createDetail() {
        FStack body = new FStack(FStackDirection.VERTICAL, 2);
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(DETAIL_PADDING_Y, DETAIL_PADDING_X,
                DETAIL_PADDING_BOTTOM, DETAIL_PADDING_X));
        for (String line : activity.detailLines()) {
            JLabel label = new JLabel(line);
            label.setFont(FableCodeTokens.fontMono());
            label.setForeground(FableCodeTokens.textSecondary());
            body.add(label);
        }
        return body;
    }

    /**
     * 为整行安装点击行为：点击切换详情，悬停时给出手型（表示可点）。
     *
     * @param row 摘要行
     */
    private void takeClicks(FStack row) {
        row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        MouseAdapter handler = new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                setExpanded(!expanded);
            }
        };
        installRecursively(row, handler);
    }

    /**
     * 递归给摘要行的所有子组件安装同一监听（否则点在标签上没反应）。
     *
     * @param node    当前组件
     * @param handler 监听器
     */
    private void installRecursively(java.awt.Component node, MouseAdapter handler) {
        node.addMouseListener(handler);
        if (node instanceof java.awt.Container container) {
            for (java.awt.Component child : container.getComponents()) {
                installRecursively(child, handler);
            }
        }
    }

    /**
     * 展开/收起详情。
     *
     * @param expanded 是否展开
     */
    public void setExpanded(boolean expanded) {
        if (!activity.hasDetail() || this.expanded == expanded) {
            return;
        }
        this.expanded = expanded;
        detail.setVisible(expanded);
        chevron.setIcon(expanded ? IconName.CHEVRON_DOWN : IconName.CHEVRON_RIGHT);
        revalidate();
        repaint();
    }

    /**
     * 判断详情是否展开。
     *
     * @return true 表示展开
     */
    public boolean isExpanded() {
        return expanded;
    }

    /**
     * 取展示模型。
     *
     * @return 展示模型
     */
    public ToolActivity activity() {
        return activity;
    }

    /**
     * 工具名：模型给出具体名称时用原文（Agent 数据不翻译），否则用缺省文案。
     *
     * @return 显示名
     */
    private String resolveName() {
        if (activity.name() != null && !activity.name().isBlank()) {
            return activity.name();
        }
        String key = activity.nameKey() != null && !activity.nameKey().isBlank()
                ? activity.nameKey() : activity.kind().defaultNameKey();
        return I18n.get(key);
    }

    /**
     * 状态文案 key。
     *
     * @return message key
     */
    private String resolveStatusKey() {
        return activity.statusKey() != null && !activity.statusKey().isBlank()
                ? activity.statusKey() : activity.state().defaultStatusKey();
    }

    /**
     * 状态图标。
     *
     * @return 图标名
     */
    private IconName stateIcon() {
        return switch (activity.state()) {
            case QUEUED -> IconName.CLOCK;
            case RUNNING -> IconName.LOADER;
            case WAITING_APPROVAL -> IconName.CLOCK;
            case COMPLETED -> IconName.CHECK;
            case FAILED -> IconName.X;
        };
    }

    /**
     * 状态颜色：完成用成功色、运行/等待用警告色、失败用危险色。
     *
     * @return 颜色
     */
    private Color stateColor() {
        return switch (activity.state()) {
            case COMPLETED -> FableCodeTokens.success();
            case RUNNING, WAITING_APPROVAL -> FableCodeTokens.warning();
            case FAILED -> FableCodeTokens.danger();
            case QUEUED -> FableCodeTokens.textMuted();
        };
    }

    /**
     * 工具图标。
     *
     * @param kind 图标档位
     * @return 图标名
     */
    private static IconName iconOf(ToolKind kind) {
        return switch (kind) {
            case EDIT -> IconName.PENCIL;
            case COMMAND -> IconName.TERMINAL;
            case READ -> IconName.FILE_CODE;
            case OTHER -> IconName.TERMINAL;
        };
    }

    /**
     * 批量构造工具活动行（供消息块装配）。
     *
     * @param activities 展示模型列表
     * @return 行列表
     */
    static List<ToolActivityRow> rowsOf(List<ToolActivity> activities) {
        List<ToolActivityRow> rows = new ArrayList<>(activities.size());
        for (ToolActivity activity : activities) {
            rows.add(new ToolActivityRow(activity));
        }
        return rows;
    }

    /**
     * 目标标签：单行、等宽、超长省略、完整值进 tooltip。
     *
     * <p>继承 {@link JLabel} 只是为了拿到可用的 {@code AccessibleContext}（屏幕阅读器需要
     * 名称）；绘制完全自绘，因为目标必须吃掉剩余宽度并把省略号算准。</p>
     */
    private static final class TargetLabel extends JLabel {

        /** 完整目标文本。 */
        private final String text;

        /**
         * 创建目标标签。
         *
         * @param text 目标文本
         */
        private TargetLabel(String text) {
            super("");
            this.text = text == null ? "" : text;
            setOpaque(false);
            setPreferredSize(new Dimension(0, WorkbenchMetrics.ROW_HEIGHT));
            setMinimumSize(new Dimension(0, WorkbenchMetrics.ROW_HEIGHT));
            if (!this.text.isBlank()) {
                setToolTipText(this.text);
                getAccessibleContext().setAccessibleName(this.text);
            }
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            if (text.isEmpty()) {
                return;
            }
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                copy.setFont(getFont());
                copy.setColor(getForeground());
                FontMetrics metrics = copy.getFontMetrics();
                String shown = TextFit.ellipsize(text, metrics, getWidth());
                copy.drawString(shown, 0,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
            } finally {
                copy.dispose();
            }
        }
    }
}
