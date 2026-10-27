package com.fablecode.ui.workbench;

import com.fable.components.FButtonUI;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.fixture.WorkbenchFixtures;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * 左侧 Agent 会话面板：面板头 + 会话列表 + 底部新建会话。
 *
 * <p>骨架阶段使用模拟会话；切换、新建等行为留到 M2 逻辑。选中态同时用背景与边框表达，
 * 运行中状态另有文字，不只靠颜色。</p>
 */
public final class SessionsPanel extends FStack {

    /**
     * 创建会话面板。
     */
    public SessionsPanel() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(true);
        setBackground(FableCodeTokens.SURFACE);

        PanelHeader header = new PanelHeader(I18nKeys.UI_ACTIVITY_AGENT);
        header.addTool(new ToolButton(IconName.PLUS, I18n.get(I18nKeys.UI_PANEL_NEW_SESSION)));
        add(header);

        FStack list = new FStack(FStackDirection.VERTICAL, 0);
        list.setOpaque(false);
        list.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        for (WorkbenchFixtures.SessionEntry entry : WorkbenchFixtures.SESSIONS) {
            list.add(new SessionItem(entry));
        }
        JScrollPane scroll = new JScrollPane(list, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT);
        add(scroll);
        setGrow(scroll, true);

        JPanel footer = new JPanel();
        footer.setOpaque(false);
        footer.setLayout(null);
        footer.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        footer.setPreferredSize(new Dimension(0, 48));
        NewSessionButton newSession = new NewSessionButton();
        footer.add(newSession);
        footer.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent event) {
                newSession.setBounds(0, 0, footer.getWidth(), 32);
            }
        });
        add(footer);
    }

    /**
     * 会话列表项：标题 + 元信息（Agent · 时间 · 状态）。
     */
    private static final class SessionItem extends FStack {

        /** 是否悬停。 */
        private boolean hovered;

        /** 是否为当前会话。 */
        private final transient boolean active;

        /**
         * 创建会话项。
         *
         * @param entry 模拟会话
         */
        private SessionItem(WorkbenchFixtures.SessionEntry entry) {
            super(FStackDirection.VERTICAL, 2);
            this.active = entry.active();
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

            JLabel title = new JLabel(entry.title());
            title.setFont(FableCodeTokens.FONT_CONTROL);
            title.setForeground(FableCodeTokens.TEXT);
            add(title);

            FStack meta = new FStack(FStackDirection.HORIZONTAL, 6);
            meta.setOpaque(false);
            meta.add(label(entry.agent(), FableCodeTokens.TEXT_MUTED), FStackAlignment.CENTER);
            meta.add(label("\u00b7", FableCodeTokens.BORDER_STRONG), FStackAlignment.CENTER);
            meta.add(label(entry.when(), FableCodeTokens.TEXT_MUTED), FStackAlignment.CENTER);
            meta.add(label("\u00b7", FableCodeTokens.BORDER_STRONG), FStackAlignment.CENTER);
            meta.add(label(I18n.get(entry.running() ? I18nKeys.UI_SESSION_BUSY : I18nKeys.UI_SESSION_IDLE),
                    entry.running() ? FableCodeTokens.WARNING : FableCodeTokens.TEXT_SECONDARY),
                    FStackAlignment.CENTER);
            add(meta);

            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent event) {
                    hovered = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent event) {
                    hovered = false;
                    repaint();
                }
            });
        }

        /**
         * 创建元信息标签。
         *
         * @param text  文本
         * @param color 颜色
         * @return 标签
         */
        private static JLabel label(String text, Color color) {
            JLabel label = new JLabel(text);
            label.setFont(FableCodeTokens.FONT_META);
            label.setForeground(color);
            return label;
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                if (active) {
                    copy.setColor(FableCodeTokens.ACCENT_SOFT);
                    copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS,
                            WorkbenchMetrics.RADIUS);
                    copy.setColor(FableCodeTokens.alpha(FableCodeTokens.ACCENT, 71));
                    copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                            WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);
                } else if (hovered) {
                    copy.setColor(FableCodeTokens.RAISED);
                    copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS,
                            WorkbenchMetrics.RADIUS);
                }
            } finally {
                copy.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    /**
     * 底部“新建会话”按钮：整宽、32 高、1px 边框，文字与图标居中。
     *
     * <p>框架无边框形态 + 显式描边：保留原型的「透明底 + 细边」，悬停由主题填充。</p>
     */
    private static final class NewSessionButton extends JButton {

        /**
         * 创建按钮。
         */
        private NewSessionButton() {
            setText(I18n.get(I18nKeys.UI_SESSION_NEW));
            setIcon(FableCodeIcons.of(IconName.PLUS, 15, FableCodeTokens.TEXT_SECONDARY));
            FButtonUI.setBorderless(this, true);
            FButtonUI.setBorderColor(this, FableCodeTokens.BORDER);
            FButtonUI.setBorderWidth(this, 1f);
            FButtonUI.setMetrics(this, new FControlMetrics(32, 10, 12, WorkbenchMetrics.RADIUS, 0));
            setToolTipText(getText());
            getAccessibleContext().setAccessibleName(getText());
        }
    }
}
