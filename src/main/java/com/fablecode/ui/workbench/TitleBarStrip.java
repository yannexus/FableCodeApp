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

    /**
     * 创建标题栏内容。
     */
    public TitleBarStrip() {
        super(FStackDirection.HORIZONTAL, 8);
        setOpaque(false);
        add(new ProjectButton(), FStackAlignment.CENTER);
        add(createSeparator(), FStackAlignment.CENTER);
        add(createSessionSummary(), FStackAlignment.CENTER);
    }

    /**
     * 创建竖分隔线（1 × 16）。
     *
     * @return 分隔线
     */
    private JPanel createSeparator() {
        JPanel separator = new JPanel();
        separator.setOpaque(true);
        separator.setBackground(FableCodeTokens.BORDER);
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
        summary.add(new StatusDot(FableCodeTokens.WARNING), FStackAlignment.CENTER);

        JLabel name = new JLabel(WorkbenchFixtures.SESSION_TITLE);
        name.setFont(FableCodeTokens.FONT_META);
        name.setForeground(FableCodeTokens.TEXT_SECONDARY);
        summary.add(name, FStackAlignment.CENTER);

        JLabel agent = new JLabel(I18n.get(I18nKeys.UI_TITLEBAR_SESSION,
                WorkbenchFixtures.AGENT_NAME, WorkbenchFixtures.SESSION_STATE));
        agent.setFont(FableCodeTokens.FONT_META);
        agent.setForeground(FableCodeTokens.TEXT_MUTED);
        summary.add(agent, FStackAlignment.CENTER);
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
            FontMetrics metrics = getFontMetrics(FableCodeTokens.FONT_CONTROL);
            int width = PADDING * 2 + ICON_SIZE + GAP + metrics.stringWidth(getText())
                    + GAP + CHEVRON_SIZE;
            return new Dimension(width, HEIGHT);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                if (getModel().isRollover() || getModel().isPressed()) {
                    copy.setColor(FableCodeTokens.RAISED);
                    copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS,
                            WorkbenchMetrics.RADIUS);
                }
                javax.swing.Icon folder = FableCodeIcons.of(IconName.FOLDER_OPEN, ICON_SIZE,
                        FableCodeTokens.TEXT_SECONDARY);
                folder.paintIcon(this, copy, PADDING, (getHeight() - folder.getIconHeight()) / 2);

                copy.setFont(FableCodeTokens.FONT_CONTROL);
                FontMetrics metrics = copy.getFontMetrics();
                int textX = PADDING + ICON_SIZE + GAP;
                copy.setColor(FableCodeTokens.TEXT);
                copy.drawString(getText(), textX,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());

                javax.swing.Icon chevron = FableCodeIcons.of(IconName.CHEVRON_DOWN, CHEVRON_SIZE,
                        FableCodeTokens.TEXT_MUTED);
                chevron.paintIcon(this, copy, textX + metrics.stringWidth(getText()) + GAP,
                        (getHeight() - chevron.getIconHeight()) / 2);

                if (isFocusOwner()) {
                    copy.setColor(FableCodeTokens.ACCENT);
                    copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                            WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);
                }
            } finally {
                copy.dispose();
            }
        }
    }
}
