package com.fablecode.ui.workbench;

import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 单侧活动栏（宽 48）。
 *
 * <p>按钮本身用框架的无边框按钮（36 × 36、图标 20），选中态通过 {@link FControlColors} 换成
 * 强调色柔和底；选中指示条仍由活动栏统一绘制（2px，贴本侧边缘），保证跨按钮对齐。</p>
 */
public final class ActivityBar extends FStack {

    /**
     * 活动栏位于窗口的哪一侧，决定分割线与指示条的位置。
     */
    public enum Side {
        /** 左侧活动栏：分割线在右、指示条贴左边缘。 */
        LEFT,
        /** 右侧活动栏：分割线在左、指示条贴右边缘。 */
        RIGHT
    }

    /** 本侧活动栏。 */
    private final Side side;

    /** 全部按钮，用于统一切换选中态。 */
    private final List<ActivityButton> buttons = new ArrayList<>();

    /** 当前选中工具项，可为 null（表示本侧面板收起）。 */
    private ActivityTool active;

    /** 点击回调。 */
    private final transient Consumer<ActivityTool> onSelect;

    /**
     * 创建活动栏。
     *
     * @param side     所在侧
     * @param top      顶部工具项
     * @param bottom   底部工具项
     * @param onSelect 点击回调
     */
    public ActivityBar(Side side, List<ActivityTool> top, List<ActivityTool> bottom,
                       Consumer<ActivityTool> onSelect) {
        super(FStackDirection.VERTICAL, 2);
        this.side = side;
        this.onSelect = onSelect;
        setOpaque(true);
        setBackground(FableCodeTokens.surface());
        setPreferredSize(new Dimension(WorkbenchMetrics.ACTIVITY_BAR_WIDTH, 0));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, side == Side.RIGHT ? 1 : 0, 0,
                        side == Side.LEFT ? 1 : 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(6, 0, 6, 0)));
        addButtons(top);
        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        add(spacer);
        setGrow(spacer, true);
        if (!bottom.isEmpty()) {
            add(createDivider(), FStackAlignment.CENTER);
            addButtons(bottom);
        }
    }

    /**
     * 按分组把工具项加入活动栏。
     *
     * @param tools 工具项
     */
    private void addButtons(List<ActivityTool> tools) {
        for (ActivityTool tool : tools) {
            ActivityButton button = new ActivityButton(tool);
            buttons.add(button);
            add(button, FStackAlignment.CENTER);
        }
    }

    /**
     * 创建分组分隔线（24 × 1）。
     *
     * @return 分隔线组件
     */
    private JPanel createDivider() {
        JPanel divider = new JPanel();
        divider.setOpaque(true);
        divider.setBackground(FableCodeTokens.border());
        divider.setPreferredSize(new Dimension(24, 1));
        return divider;
    }

    /**
     * 设置选中工具项。
     *
     * @param tool 工具项；null 表示本侧无选中
     */
    public void setActive(ActivityTool tool) {
        this.active = tool;
        for (ActivityButton button : buttons) {
            button.refreshState(tool);
        }
        repaint();
    }

    /**
     * 取当前选中工具项。
     *
     * @return 工具项；可能为 null
     */
    public ActivityTool getActive() {
        return active;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (active == null) {
            return;
        }
        ActivityButton button = null;
        for (ActivityButton candidate : buttons) {
            if (candidate.tool() == active) {
                button = candidate;
                break;
            }
        }
        if (button == null || button.getHeight() <= 0) {
            return;
        }
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(FableCodeTokens.accent());
            int x = side == Side.LEFT ? 0 : getWidth() - WorkbenchMetrics.ACTIVITY_INDICATOR_WIDTH;
            int y = button.getY() + 9;
            int height = Math.max(1, button.getHeight() - 18);
            copy.fillRoundRect(x, y, WorkbenchMetrics.ACTIVITY_INDICATOR_WIDTH, height, 1, 1);
        } finally {
            copy.dispose();
        }
    }

    /**
     * 活动栏图标按钮：36 × 36、图标 20，选中态用框架配色替换背景与前景。
     */
    private final class ActivityButton extends JButton {

        /** 对应的工具项。 */
        private final transient ActivityTool tool;

        /**
         * 创建按钮。
         *
         * @param tool 工具项
         */
        private ActivityButton(ActivityTool tool) {
            this.tool = tool;
            FButtonUI.setBorderless(this, true);
            FButtonUI.setMetrics(this, new FControlMetrics(WorkbenchMetrics.ACTIVITY_BUTTON_SIZE, 0,
                    12, WorkbenchMetrics.RADIUS, 0));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(tool.label());
            getAccessibleContext().setAccessibleName(tool.label());
            addActionListener(event -> onSelect.accept(tool));
            applyState(false);
        }

        /**
         * 取对应工具项。
         *
         * @return 工具项
         */
        private ActivityTool tool() {
            return tool;
        }

        /**
         * 按当前选中项刷新配色与可访问描述。
         *
         * @param current 当前选中项
         */
        private void refreshState(ActivityTool current) {
            boolean selected = tool == current;
            getAccessibleContext().setAccessibleDescription(
                    selected ? tool.label() + " (selected)" : tool.label());
            applyState(selected);
        }

        /**
         * 应用选中 / 未选中配色。
         *
         * @param selected 是否选中
         */
        private void applyState(boolean selected) {
            Color iconColor = selected ? FableCodeTokens.text() : FableCodeTokens.textMuted();
            setIcon(FableCodeIcons.of(tool.icon(), WorkbenchMetrics.ACTIVITY_ICON_SIZE, iconColor));
            FButtonUI.setColors(this, selected
                    ? FControlColors.builder()
                        .normal(FableCodeTokens.accentSoft(), null, FableCodeTokens.text())
                        .build()
                    : null);
            repaint();
        }
    }
}
