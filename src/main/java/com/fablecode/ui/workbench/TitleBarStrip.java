package com.fablecode.ui.workbench;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.fixture.WorkbenchFixtures;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 标题栏左侧内容：项目切换入口 + 分隔线 + 当前会话摘要。
 *
 * <p>标题栏由 FableUI 自绘（窗口控制按钮由框架提供），本类只承载“当前在哪个项目 /
 * 正在用哪个 Agent、什么状态”两个问题。项目切换浮层在 M2 逻辑阶段补齐。</p>
 */
public final class TitleBarStrip extends FStack {

    /** 标题栏左侧留白（与原型 padding-left: 8 一致）。 */
    public static final int LEADING_PADDING = 8;

    /** 分隔线高度。 */
    private static final int SEPARATOR_HEIGHT = 16;

    /** 图标尺寸。 */
    private static final int ICON_SIZE = 16;

    /** 下拉箭头尺寸。 */
    private static final int CHEVRON_SIZE = 14;

    /** 会话摘要里的状态点。 */
    private final transient StatusDot sessionDot = new StatusDot(FableCodeTokens.textMuted());

    /** 会话名称标签（超长省略，避免高 DPI 下挤到窗口控制按钮）。 */
    private final EllipsisLabel sessionName = new EllipsisLabel("");

    /** Agent 与状态摘要标签（同上）。 */
    private final EllipsisLabel sessionMeta = new EllipsisLabel("");

    /** 会话名称最大宽度（逻辑像素）：给窗口控制按钮留出余量。 */
    private static final int NAME_MAX_WIDTH = 220;

    /** 摘要最大宽度。 */
    private static final int META_MAX_WIDTH = 240;

    /**
     * 创建标题栏内容。
     */
    public TitleBarStrip() {
        super(FStackDirection.HORIZONTAL, 8);
        setOpaque(false);
        add(new ProjectButton(), FStackAlignment.CENTER);
        add(createSeparator(), FStackAlignment.CENTER);
        add(createSessionSummary(), FStackAlignment.CENTER);
        setSession(WorkbenchFixtures.SESSION_TITLE, WorkbenchFixtures.AGENT_NAME,
                I18n.get(I18nKeys.UI_SESSION_IDLE), FableCodeTokens.textMuted());
    }

    /**
     * 更新会话摘要（标题、Agent、状态文本与状态点颜色）。
     *
     * <p>标题栏必须与会话头保持同一份状态，否则会出现「上面写 Working、下面写 Ready」
     * 这种自相矛盾的界面（§5.1 要求标题栏只表达当前会话的简要状态）。</p>
     *
     * @param title 会话标题，可为 null
     * @param agent Agent 名称，可为 null
     * @param state 状态文案（已本地化）
     * @param dot   状态点颜色
     */
    public void setSession(String title, String agent, String state, java.awt.Color dot) {
        String meta = I18n.get(I18nKeys.UI_TITLEBAR_SESSION,
                agent == null ? "" : agent, state == null ? "" : state);
        sessionName.setText(title == null ? "" : title);
        sessionName.setToolTipText(title);
        sessionMeta.setText(meta);
        sessionMeta.setToolTipText(meta);
        capWidth(sessionName, NAME_MAX_WIDTH);
        capWidth(sessionMeta, META_MAX_WIDTH);
        sessionDot.setColor(dot);
    }

    /**
     * 给省略标签一个上限宽度：内容更短时按内容取宽，更长时按上限并由标签自己画省略号。
     *
     * @param label 标签
     * @param cap   上限宽度（像素）
     */
    private static void capWidth(JLabel label, int cap) {
        java.awt.FontMetrics metrics = label.getFontMetrics(label.getFont());
        int width = Math.min(cap, metrics.stringWidth(label.getText()) + 2);
        label.setPreferredSize(new java.awt.Dimension(Math.max(1, width),
                label.getPreferredSize().height));
    }

    /**
     * 创建竖分隔线（1 × 16）。
     *
     * @return 分隔线
     */
    private JPanel createSeparator() {
        JPanel separator = new JPanel();
        separator.setOpaque(true);
        separator.setBackground(FableCodeTokens.border());
        separator.setPreferredSize(new Dimension(1, SEPARATOR_HEIGHT));
        return separator;
    }

    /**
     * 创建会话摘要：状态点 + 会话名 + Agent 与状态。
     *
     * @return 摘要面板
     */
    private JPanel createSessionSummary() {
        FStack summary = new FStack(FStackDirection.HORIZONTAL, 7);
        summary.setOpaque(false);
        summary.add(sessionDot, FStackAlignment.CENTER);

        sessionName.setFont(FableCodeTokens.fontMeta());
        sessionName.setForeground(FableCodeTokens.textSecondary());
        summary.add(sessionName, FStackAlignment.CENTER);

        sessionMeta.setFont(FableCodeTokens.fontMeta());
        sessionMeta.setForeground(FableCodeTokens.textMuted());
        summary.add(sessionMeta, FStackAlignment.CENTER);
        return summary;
    }

    /**
     * 项目切换入口：文件夹图标 + 项目名 + 下拉箭头（高 28）。
     */
    private static final class ProjectButton extends JButton {

        /** 左右内边距。 */
        private static final int PADDING = 8;

        /** 元素间距。 */
        private static final int GAP = 7;

        /** 按钮高度。 */
        private static final int HEIGHT = 28;

        /**
         * 创建按钮。
         */
        private ProjectButton() {
            setText(WorkbenchFixtures.PROJECT_NAME);
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(WorkbenchFixtures.PROJECT_PATH);
            getAccessibleContext().setAccessibleName(WorkbenchFixtures.PROJECT_NAME);
            getAccessibleContext().setAccessibleDescription(
                    I18n.get(I18nKeys.UI_TITLEBAR_PROJECT_SWITCH));
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics metrics = getFontMetrics(FableCodeTokens.fontControl());
            int width = PADDING * 2 + ICON_SIZE + GAP + metrics.stringWidth(getText())
                    + GAP + CHEVRON_SIZE;
            return new Dimension(width, HEIGHT);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                // 标题栏与 hover 底色都不透明 → 用跟随平台的子像素抗锯齿，与按钮文字一致。
                com.fable.components.FFormPainter.applyOpaqueSurfaceTextHints(copy);
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                if (getModel().isRollover() || getModel().isPressed()) {
                    copy.setColor(FableCodeTokens.raised());
                    copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS,
                            WorkbenchMetrics.RADIUS);
                }
                javax.swing.Icon folder = FableCodeIcons.of(IconName.FOLDER_OPEN, ICON_SIZE,
                        FableCodeTokens.textSecondary());
                folder.paintIcon(this, copy, PADDING, (getHeight() - folder.getIconHeight()) / 2);

                copy.setFont(FableCodeTokens.fontControl());
                FontMetrics metrics = copy.getFontMetrics();
                int textX = PADDING + ICON_SIZE + GAP;
                copy.setColor(FableCodeTokens.text());
                copy.drawString(getText(), textX,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());

                javax.swing.Icon chevron = FableCodeIcons.of(IconName.CHEVRON_DOWN, CHEVRON_SIZE,
                        FableCodeTokens.textMuted());
                chevron.paintIcon(this, copy, textX + metrics.stringWidth(getText()) + GAP,
                        (getHeight() - chevron.getIconHeight()) / 2);

                if (isFocusOwner()) {
                    copy.setColor(FableCodeTokens.accent());
                    copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                            WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);
                }
            } finally {
                copy.dispose();
            }
        }
    }
}
