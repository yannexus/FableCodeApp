package com.fablecode.ui.settings;

import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import java.awt.Dimension;
import java.awt.Rectangle;

/**
 * 设置页内容区（原型 {@code .settings-body > .settings-inner}）。
 *
 * <p>几何规则：内容列最大 840、水平居中、四周内边距 24；外层纵向可滚动，横向永不滚动
 * ——设置页里没有任何需要横向滚动的内容，出现横向滚动条只会让「列宽 840」这条规则失效。</p>
 *
 * <p>为什么不用 {@code FCenterColumn}：那个类只负责「限宽居中」，高度等于内容高度，
 * 也没有实现 {@link Scrollable}；设置页需要「宽度跟随视口、高度随内容」，两者职责不同，
 * 硬拼会在首次布局时算错高度。</p>
 */
public final class SettingsBody extends JScrollPane {

    /** 页面内容栈。 */
    private final transient FStack content = new FStack(FStackDirection.VERTICAL, 0);

    /**
     * 创建内容区。
     */
    public SettingsBody() {
        super(new Column(), JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        setBorder(BorderFactory.createEmptyBorder());
        setOpaque(true);
        setViewportBorder(null);
        getViewport().setOpaque(true);
        getViewport().setBackground(FableCodeTokens.canvas());
        setBackground(FableCodeTokens.canvas());
        getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT * 2);
        ((Column) getViewport().getView()).attach(content);
    }

    /**
     * 取页面内容栈（后续往里加分区内容）。
     *
     * @return 内容栈
     */
    public FStack content() {
        return content;
    }

    /**
     * 宽度跟随视口、内容限宽居中的滚动列。
     */
    private static final class Column extends JPanel implements Scrollable {

        /** 页面内容。 */
        private transient FStack content;

        /**
         * 创建滚动列。
         */
        private Column() {
            // ADR-012：不使用 Swing 原生布局管理器，几何全部在 doLayout 里算。
            super(null);
            setOpaque(true);
            setBackground(FableCodeTokens.canvas());
        }

        /**
         * 绑定内容。
         *
         * @param content 内容栈
         */
        private void attach(FStack content) {
            this.content = content;
            removeAll();
            add(content);
            revalidate();
        }

        @Override
        public void doLayout() {
            if (content == null || getWidth() <= 0) {
                return;
            }
            int padding = WorkbenchMetrics.SETTINGS_CONTENT_PADDING;
            int available = Math.max(0, getWidth() - padding * 2);
            int width = Math.min(WorkbenchMetrics.SETTINGS_CONTENT_WIDTH, available);
            int x = padding + (available - width) / 2;
            int height = Math.max(getHeight(), content.getPreferredSize().height);
            content.setBounds(x, padding, width, Math.max(0, height - padding * 2));
        }

        @Override
        public Dimension getPreferredSize() {
            if (content == null) {
                return new Dimension(0, 0);
            }
            Dimension inner = content.getPreferredSize();
            int padding = WorkbenchMetrics.SETTINGS_CONTENT_PADDING;
            return new Dimension(
                    Math.min(WorkbenchMetrics.SETTINGS_CONTENT_WIDTH, inner.width) + padding * 2,
                    inner.height + padding * 2);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return orientation == SwingConstants.VERTICAL ? WorkbenchMetrics.ROW_HEIGHT * 2 : 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return orientation == SwingConstants.VERTICAL
                    ? Math.max(WorkbenchMetrics.ROW_HEIGHT, visibleRect.height - 24) : 16;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
