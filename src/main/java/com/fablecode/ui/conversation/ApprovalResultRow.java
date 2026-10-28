package com.fablecode.ui.conversation;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * 审批结果行（原型 {@code .approval-result}）。
 *
 * <p>一行、低强调、就地替换掉审批块：用户能回溯「这条请求最后被怎么处理了」，
 * 但它不该像消息一样占据对话的注意力（{@code UI_DESIGN.md} §7.2）。</p>
 *
 * <p>颜色与图标按语义区分而不只靠红绿：允许用对勾、拒绝用叉、取消用短横（中性）。
 * 协议自定义选项没有 allow/reject 语义，按中性呈现并原样显示选项文案。</p>
 */
public final class ApprovalResultRow extends JPanel {

    /** 图标底座圆角（原型 5）。 */
    private static final int ICON_BOX_RADIUS = 5;

    /** 允许态图标底色的不透明度（原型 rgba(76,195,138,.1)）。 */
    private static final int ALLOWED_FILL_ALPHA = 26;

    /** 拒绝态图标底色的不透明度。 */
    private static final int REJECTED_FILL_ALPHA = 26;

    /** 结果模型。 */
    private final transient ApprovalResult result;

    /**
     * 创建结果行。
     *
     * @param result 结果模型
     */
    public ApprovalResultRow(ApprovalResult result) {
        super(null);
        this.result = result;
        setOpaque(false);
        setLayout(new com.fable.layout.FStackLayout(FStackDirection.HORIZONTAL, 0));

        FStack row = new FStack(FStackDirection.HORIZONTAL, WorkbenchMetrics.APPROVAL_RESULT_GAP);
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.APPROVAL_RESULT_PADDING_Y,
                WorkbenchMetrics.APPROVAL_RESULT_PADDING_X, WorkbenchMetrics.APPROVAL_RESULT_PADDING_Y,
                WorkbenchMetrics.APPROVAL_RESULT_PADDING_X));

        row.add(new ResultBadge(iconOf(result), tintOf(result), fillOf(result)),
                FStackAlignment.CENTER);

        FStack text = new FStack(FStackDirection.VERTICAL, 1);
        text.setOpaque(false);
        JLabel title = new JLabel(titleOf(result));
        title.setFont(FableCodeTokens.fontControl());
        title.setForeground(FableCodeTokens.text());
        text.add(title);

        JLabel sub = new JLabel(result.summary(" \u00b7 "));
        sub.setFont(FableCodeTokens.fontMono());
        sub.setForeground(FableCodeTokens.textMuted());
        sub.setToolTipText(result.summary(" \u00b7 "));
        text.add(sub);

        row.add(text, FStackAlignment.CENTER);
        add(row);
    }

    /**
     * 取结果模型。
     *
     * @return 结果模型
     */
    public ApprovalResult result() {
        return result;
    }

    /**
     * 结果标题：已知语义走 i18n，自定义选项原样显示 Agent 文案。
     *
     * @param result 结果
     * @return 标题文本
     */
    private static String titleOf(ApprovalResult result) {
        if (!result.label().isBlank()) {
            return result.label();
        }
        return I18n.get(result.decision().labelKey());
    }

    /**
     * 结果图标。
     *
     * @param result 结果
     * @return 图标名
     */
    private static IconName iconOf(ApprovalResult result) {
        if (result.isCustom()) {
            return IconName.MINUS;
        }
        return switch (result.decision()) {
            case ALLOWED_ONCE, ALWAYS_ALLOWED -> IconName.CHECK_CIRCLE;
            case REJECTED -> IconName.ALERT_CIRCLE;
            case CANCELLED -> IconName.MINUS;
        };
    }

    /**
     * 结果强调色：允许绿 / 拒绝红 / 取消与自定义为中性。
     *
     * @param result 结果
     * @return 颜色
     */
    private static Color tintOf(ApprovalResult result) {
        if (result.isCustom()) {
            return FableCodeTokens.textSecondary();
        }
        return switch (result.decision()) {
            case ALLOWED_ONCE, ALWAYS_ALLOWED -> FableCodeTokens.success();
            case REJECTED -> FableCodeTokens.danger();
            case CANCELLED -> FableCodeTokens.textSecondary();
        };
    }

    /**
     * 图标底座填充色。
     *
     * @param result 结果
     * @return 填充色
     */
    private static Color fillOf(ApprovalResult result) {
        if (result.isCustom() || result.decision() == ApprovalDecision.CANCELLED) {
            return FableCodeTokens.raised();
        }
        return result.decision() == ApprovalDecision.REJECTED
                ? FableCodeTokens.alpha(FableCodeTokens.danger(), REJECTED_FILL_ALPHA)
                : FableCodeTokens.alpha(FableCodeTokens.success(), ALLOWED_FILL_ALPHA);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            int width = getWidth();
            int height = getHeight();
            int diameter = WorkbenchMetrics.RADIUS * 2;
            // 与审批块同一套轮廓：左侧贴一条强调色，右侧圆角。
            Area surface = new Area(new RoundRectangle2D.Float(0, 0, width, height, diameter,
                    diameter));
            surface.add(new Area(new Rectangle2D.Float(0, 0, WorkbenchMetrics.RADIUS, height)));
            copy.setColor(FableCodeTokens.surface());
            copy.fill(surface);

            copy.setColor(accentOf(result));
            copy.fillRect(0, 0, WorkbenchMetrics.APPROVAL_ACCENT_WIDTH, height);
        } finally {
            copy.dispose();
        }
    }

    /**
     * 左侧强调竖条颜色。
     *
     * @param result 结果
     * @return 颜色
     */
    private static Color accentOf(ApprovalResult result) {
        if (result.isCustom()) {
            return FableCodeTokens.borderStrong();
        }
        return switch (result.decision()) {
            case ALLOWED_ONCE, ALWAYS_ALLOWED -> FableCodeTokens.success();
            case REJECTED -> FableCodeTokens.danger();
            case CANCELLED -> FableCodeTokens.borderStrong();
        };
    }

    /**
     * 图标底座：22×22 圆角方块 + 14px 语义图标。
     */
    private static final class ResultBadge extends JPanel {

        /** 图标名。 */
        private final transient IconName icon;

        /** 图标色。 */
        private final transient Color tint;

        /** 底座填充色。 */
        private final transient Color fill;

        /**
         * 创建底座。
         *
         * @param icon 图标名
         * @param tint 图标色
         * @param fill 底座填充色
         */
        private ResultBadge(IconName icon, Color tint, Color fill) {
            super(null);
            this.icon = icon;
            this.tint = tint;
            this.fill = fill;
            setOpaque(false);
            setLayout(new com.fable.layout.FStackLayout(FStackDirection.VERTICAL, 0));
            setPreferredSize(new Dimension(WorkbenchMetrics.APPROVAL_RESULT_ICON_BOX,
                    WorkbenchMetrics.APPROVAL_RESULT_ICON_BOX));
            setMinimumSize(getPreferredSize());
            setMaximumSize(getPreferredSize());
            add(new com.fablecode.ui.component.IconHolder(icon,
                    WorkbenchMetrics.APPROVAL_RESULT_ICON_SIZE, tint));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                copy.setColor(fill);
                copy.fillRoundRect(0, 0, getWidth(), getHeight(), ICON_BOX_RADIUS * 2,
                        ICON_BOX_RADIUS * 2);
            } finally {
                copy.dispose();
            }
        }
    }
}
