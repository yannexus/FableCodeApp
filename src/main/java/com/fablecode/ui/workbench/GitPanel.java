package com.fablecode.ui.workbench;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.fixture.WorkbenchFixtures;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * 右侧源码管理（Git）面板：分支摘要 + 暂存/未暂存/未跟踪分组 + 只读说明。
 *
 * <p>骨架阶段使用模拟快照；M4 接入 {@code GitService} 后由工作台注入真实状态。
 * 面板严格只读：不提供暂存、提交或丢弃操作（§8）。</p>
 */
public final class GitPanel extends FStack {

    /** 状态字母列宽。 */
    private static final int STATUS_COLUMN_WIDTH = 14;

    /** 文件行左缩进（比组头多 18）。 */
    private static final int FILE_INDENT = 30;

    /** 分组名与文件数的间距。 */
    private static final int GROUP_GAP = 6;

    /** 说明区预估行数。 */
    private static final int NOTE_ROWS = 2;

    /**
     * 创建 Git 面板。
     */
    public GitPanel() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(true);
        setBackground(FableCodeTokens.SURFACE);

        PanelHeader header = new PanelHeader(I18nKeys.UI_GIT_SOURCE_CONTROL);
        header.addTool(new ToolButton(IconName.REFRESH, I18n.get(I18nKeys.UI_PANEL_REFRESH)));
        add(header);

        add(createBranchSummary());
        String[] groupTitles = {
                I18nKeys.UI_GIT_GROUP_STAGED,
                I18nKeys.UI_GIT_GROUP_UNSTAGED,
                I18nKeys.UI_GIT_GROUP_UNTRACKED
        };
        for (int index = 0; index < WorkbenchFixtures.GIT_GROUPS.size(); index++) {
            WorkbenchFixtures.GitGroup group = WorkbenchFixtures.GIT_GROUPS.get(index);
            add(new GroupHeader(I18n.get(groupTitles[index]), group.count()));
            for (WorkbenchFixtures.GitEntry file : group.files()) {
                add(new FileRow(file));
            }
        }

        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        add(spacer);
        setGrow(spacer, true);
        add(createNote());
    }

    /**
     * 创建分支摘要行：分支图标 + 分支名 + 同步计数。
     *
     * @return 摘要行
     */
    private JPanel createBranchSummary() {
        FStack row = new FStack(FStackDirection.HORIZONTAL, 7);
        row.setOpaque(false);
        row.setBorder(BorderFactory.createEmptyBorder(0, 12, 8, 12));
        row.add(new IconView(IconName.GIT, 15, FableCodeTokens.TEXT_MUTED), FStackAlignment.CENTER);
        JLabel branch = new JLabel(WorkbenchFixtures.BRANCH_NAME);
        branch.setFont(FableCodeTokens.FONT_META);
        branch.setForeground(FableCodeTokens.TEXT);
        row.add(branch);
        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        row.add(spacer);
        row.setGrow(spacer, true);
        JLabel counts = new JLabel(WorkbenchFixtures.GIT_COUNTS);
        counts.setFont(FableCodeTokens.FONT_MONO);
        counts.setForeground(FableCodeTokens.TEXT_MUTED);
        row.add(counts, FStackAlignment.CENTER);
        return row;
    }

    /**
     * 创建底部只读说明（自动换行，不靠 tooltip）。
     *
     * @return 说明区
     */
    private JPanel createNote() {
        JPanel wrapper = new JPanel();
        wrapper.setOpaque(false);
        wrapper.setLayout(null);
        wrapper.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, FableCodeTokens.BORDER),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));
        JTextArea note = new JTextArea(I18n.get(I18nKeys.UI_GIT_NOTE));
        note.setEditable(false);
        note.setFocusable(false);
        note.setOpaque(false);
        note.setLineWrap(true);
        note.setWrapStyleWord(true);
        note.setFont(FableCodeTokens.FONT_META);
        note.setForeground(FableCodeTokens.TEXT_MUTED);
        note.setRows(NOTE_ROWS);
        wrapper.add(note);
        wrapper.setPreferredSize(new Dimension(0, 20 + note.getPreferredSize().height));
        wrapper.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent event) {
                note.setBounds(0, 0, wrapper.getWidth(), wrapper.getHeight());
            }
        });
        return wrapper;
    }

    /**
     * 分组头（28 高）：展开箭头 + 组名 + 文件数。
     */
    private static final class GroupHeader extends FStack {

        /**
         * 创建分组头。
         *
         * @param title 组名
         * @param count 文件数
         */
        private GroupHeader(String title, String count) {
            super(FStackDirection.HORIZONTAL, GROUP_GAP);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(0, 12, 0, 12));
            setPreferredSize(new Dimension(0, WorkbenchMetrics.ROW_HEIGHT));
            add(new IconView(IconName.CHEVRON_DOWN, WorkbenchMetrics.TREE_CHEVRON_SIZE,
                    FableCodeTokens.TEXT_MUTED), FStackAlignment.CENTER);
            JLabel label = new JLabel(title);
            label.setFont(FableCodeTokens.FONT_META);
            label.setForeground(FableCodeTokens.TEXT_SECONDARY);
            add(label, FStackAlignment.CENTER);
            JLabel countLabel = new JLabel(count);
            countLabel.setFont(FableCodeTokens.FONT_MONO);
            countLabel.setForeground(FableCodeTokens.TEXT_MUTED);
            add(countLabel, FStackAlignment.CENTER);
        }
    }

    /**
     * 文件行（28 高）：状态字母 + 文件名 + 目录名。
     */
    private static final class FileRow extends FStack {

        /** 是否悬停。 */
        private boolean hovered;

        /**
         * 创建文件行。
         *
         * @param entry 模拟文件项
         */
        private FileRow(WorkbenchFixtures.GitEntry entry) {
            super(FStackDirection.HORIZONTAL, 8);
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(0, FILE_INDENT, 0, 12));
            setPreferredSize(new Dimension(0, WorkbenchMetrics.ROW_HEIGHT));

            JLabel status = new JLabel(entry.status());
            status.setFont(FableCodeTokens.FONT_MONO);
            status.setForeground(statusColor(entry.status()));
            status.setPreferredSize(new Dimension(STATUS_COLUMN_WIDTH, WorkbenchMetrics.ROW_HEIGHT));
            add(status, FStackAlignment.CENTER);

            JLabel file = new JLabel(entry.file());
            file.setFont(FableCodeTokens.FONT_META);
            file.setForeground(FableCodeTokens.TEXT);
            add(file, FStackAlignment.CENTER);

            JLabel directory = new JLabel(entry.directory());
            directory.setFont(FableCodeTokens.FONT_META);
            directory.setForeground(FableCodeTokens.TEXT_MUTED);
            add(directory, FStackAlignment.CENTER);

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
         * 状态字母颜色：M 警告、A/U 成功、D 危险。
         *
         * @param status 状态字母
         * @return 颜色
         */
        private static Color statusColor(String status) {
            return switch (status) {
                case "M" -> FableCodeTokens.WARNING;
                case "A", "U" -> FableCodeTokens.SUCCESS;
                case "D" -> FableCodeTokens.DANGER;
                default -> FableCodeTokens.TEXT_MUTED;
            };
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            if (hovered) {
                Graphics2D copy = (Graphics2D) graphics.create();
                try {
                    copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
                    copy.setColor(FableCodeTokens.RAISED);
                    copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS,
                            WorkbenchMetrics.RADIUS);
                } finally {
                    copy.dispose();
                }
            }
            super.paintComponent(graphics);
        }
    }
}
