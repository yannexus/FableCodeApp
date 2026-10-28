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

import javax.swing.BorderFactory;
import javax.swing.JComponent;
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
 * 左侧 Workspace 面板：面板头 + 分支条 + 文件树。
 *
 * <p>骨架阶段使用 {@link WorkbenchFixtures} 的模拟树，不访问磁盘、不解析 Git；展开、
 * 切换分支、打开文件等交互留到后续里程碑。面板只负责排布与视觉状态。</p>
 */
public final class WorkspacePanel extends FStack {

    /** 分支条左右外边距。 */
    private static final int BRANCH_BAR_MARGIN = 8;

    /** 分支条下方间距。 */
    private static final int BRANCH_BAR_GAP = 4;

    /**
     * 创建 Workspace 面板。
     */
    public WorkspacePanel() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(true);
        setBackground(FableCodeTokens.surface());

        PanelHeader header = new PanelHeader(I18nKeys.UI_WORKSPACE_TITLE);
        header.addTool(new ToolButton(IconName.PLUS, I18n.get(I18nKeys.UI_PANEL_NEW_FILE)));
        header.addTool(new ToolButton(IconName.REFRESH, I18n.get(I18nKeys.UI_PANEL_REFRESH)));
        add(header);

        FStack branchWrap = new FStack(FStackDirection.VERTICAL, 0);
        branchWrap.setOpaque(false);
        branchWrap.setBorder(BorderFactory.createEmptyBorder(0, BRANCH_BAR_MARGIN,
                BRANCH_BAR_GAP, BRANCH_BAR_MARGIN));
        BranchBar branchBar = new BranchBar();
        branchBar.setPreferredSize(new Dimension(0, WorkbenchMetrics.BRANCH_BAR_HEIGHT));
        branchBar.setMinimumSize(branchBar.getPreferredSize());
        branchWrap.add(branchBar);
        add(branchWrap);

        FStack tree = new FStack(FStackDirection.VERTICAL, 0);
        tree.setOpaque(false);
        tree.setBorder(BorderFactory.createEmptyBorder(2, 6, 12, 6));
        for (WorkbenchFixtures.TreeEntry entry : WorkbenchFixtures.TREE) {
            tree.add(new TreeRow(entry));
        }
        JScrollPane scroll = new JScrollPane(tree, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT);
        add(scroll);
        setGrow(scroll, true);
    }

    /**
     * 分支快捷条（32 高）：git 图标 + 分支名 + 脏标记 + 展开箭头。
     *
     * <p>骨架阶段点击无行为，只给出 M5 提示；整条自绘，不依赖子组件。</p>
     */
    private static final class BranchBar extends JButton {

        /** 左右内边距。 */
        private static final int PADDING = 8;

        /** 元素间距。 */
        private static final int GAP = 8;

        /**
         * 创建分支条。
         */
        private BranchBar() {
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(WorkbenchFixtures.BRANCH_NAME);
            getAccessibleContext().setAccessibleName(WorkbenchFixtures.BRANCH_NAME);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                // 分支栏自己填了不透明底色 → 用跟随平台的子像素抗锯齿。
                com.fable.components.FFormPainter.applyOpaqueSurfaceTextHints(copy);
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                boolean hover = getModel().isRollover();
                copy.setColor(hover ? FableCodeTokens.raised() : FableCodeTokens.surface());
                copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS,
                        WorkbenchMetrics.RADIUS);
                copy.setColor(FableCodeTokens.border());
                copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                        WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);

                javax.swing.Icon git = FableCodeIcons.of(IconName.GIT,
                        WorkbenchMetrics.SMALL_ICON_SIZE, FableCodeTokens.textMuted());
                git.paintIcon(this, copy, PADDING, (getHeight() - git.getIconHeight()) / 2);

                copy.setFont(FableCodeTokens.fontMeta());
                FontMetrics metrics = copy.getFontMetrics();
                int textX = PADDING + WorkbenchMetrics.SMALL_ICON_SIZE + GAP;
                copy.setColor(hover ? FableCodeTokens.text() : FableCodeTokens.textSecondary());
                copy.drawString(WorkbenchFixtures.BRANCH_NAME, textX,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());

                if (WorkbenchFixtures.BRANCH_DIRTY) {
                    int dirtyX = textX + metrics.stringWidth(WorkbenchFixtures.BRANCH_NAME) + GAP;
                    copy.setColor(FableCodeTokens.warning());
                    copy.drawString("*", dirtyX,
                            (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
                }

                javax.swing.Icon chevron = FableCodeIcons.of(IconName.CHEVRON_DOWN, 14,
                        FableCodeTokens.textMuted());
                chevron.paintIcon(this, copy, getWidth() - PADDING - chevron.getIconWidth(),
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

    /**
     * 文件树行（高 28）：缩进 + 展开箭头 + 文件图标 + 名称 + 脏标记。
     */
    private static final class TreeRow extends FStack {

        /** 是否悬停。 */
        private boolean hovered;

        /**
         * 创建树行。
         *
         * @param entry 模拟节点
         */
        private TreeRow(WorkbenchFixtures.TreeEntry entry) {
            super(FStackDirection.HORIZONTAL, 6);
            setOpaque(false);
            int indent = WorkbenchMetrics.TREE_ROOT_PADDING
                    + entry.depth() * WorkbenchMetrics.TREE_INDENT;
            setBorder(BorderFactory.createEmptyBorder(0, indent, 0, 6));
            add(createChevron(entry.kind()), FStackAlignment.CENTER);
            add(new IconView(iconOf(entry.kind()), WorkbenchMetrics.SMALL_ICON_SIZE,
                    FableCodeTokens.textMuted()), FStackAlignment.CENTER);

            JLabel name = new EllipsisLabel(entry.name());
            name.setFont(FableCodeTokens.fontControl());
            name.setForeground(FableCodeTokens.textSecondary());
            add(name, FStackAlignment.CENTER);
            // 名称吃掉剩余宽度：这样省略号才有意义（否则标签保持首选宽度，被视口硬裁）。
            setGrow(name, true);

            if (entry.marker() != null) {
                JLabel marker = new JLabel(entry.marker());
                marker.setFont(FableCodeTokens.fontMeta());
                marker.setForeground(FableCodeTokens.warning());
                add(marker, FStackAlignment.CENTER);
            }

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
         * 宽度取内容首选宽（滚动容器据此判断横向溢出并显示横向滚动条），高度钉在行高。
         */
        @Override
        public Dimension getPreferredSize() {
            return new Dimension(super.getPreferredSize().width, WorkbenchMetrics.ROW_HEIGHT);
        }

        /**
         * 取节点图标。
         *
         * @param kind 节点类型
         * @return 图标名
         */
        private static IconName iconOf(WorkbenchFixtures.TreeEntry.Kind kind) {
            return switch (kind) {
                case DIRECTORY_OPEN, DIRECTORY_CLOSED -> IconName.FOLDER;
                case CODE_FILE -> IconName.FILE_CODE;
                case FILE -> IconName.FILE;
            };
        }

        /**
         * 创建展开箭头占位（叶子节点留空保持对齐）。
         *
         * @param kind 节点类型
         * @return 组件
         */
        private static JComponent createChevron(WorkbenchFixtures.TreeEntry.Kind kind) {
            IconName chevron = switch (kind) {
                case DIRECTORY_OPEN -> IconName.CHEVRON_DOWN;
                case DIRECTORY_CLOSED -> IconName.CHEVRON_RIGHT;
                case CODE_FILE, FILE -> null;
            };
            if (chevron == null) {
                JPanel holder = new JPanel();
                holder.setOpaque(false);
                holder.setPreferredSize(new Dimension(WorkbenchMetrics.TREE_CHEVRON_SIZE,
                        WorkbenchMetrics.TREE_CHEVRON_SIZE));
                return holder;
            }
            return new IconView(chevron, WorkbenchMetrics.TREE_CHEVRON_SIZE,
                    FableCodeTokens.textMuted());
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            if (hovered) {
                Graphics2D copy = (Graphics2D) graphics.create();
                try {
                    copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                            RenderingHints.VALUE_ANTIALIAS_ON);
                    copy.setColor(FableCodeTokens.raised());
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
