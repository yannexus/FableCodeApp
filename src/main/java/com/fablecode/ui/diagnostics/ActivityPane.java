package com.fablecode.ui.diagnostics;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.component.TextFit;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.Scrollable;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.util.List;

/**
 * Activity 页签：工具活动的时间线（原型 {@code .act-line}）。
 *
 * <p>列宽固定（时间 78 / 图标 13 / 工具名 ≥52 / 目标自适应 / 耗时右对齐），因此自绘而不是
 * 拼标签：拼标签时「目标列吃掉剩余宽度并把省略号算准」需要三层嵌套容器，滚动与悬停还要
 * 逐行接事件，反而更重。数据模型与对话流内的工具行共用 {@link ToolActivity}。</p>
 */
public final class ActivityPane extends JComponent implements Scrollable {

    /** 列间距（原型 gap 8）。 */
    private static final int GAP = 8;

    /** 当前活动列表。 */
    private transient List<ActivityEntry> items = List.of();

    /** 鼠标所在行下标；-1 表示无。 */
    private transient int hoverIndex = -1;

    /**
     * 创建活动列表。
     */
    public ActivityPane() {
        setOpaque(true);
        setBackground(FableCodeTokens.surface());
        // 目标文本可能很长：悬停给出完整值（§4.2 长路径中间省略 + tooltip）。
        javax.swing.ToolTipManager.sharedInstance().registerComponent(this);
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                int index = event.getY() / WorkbenchMetrics.ACTIVITY_ROW_HEIGHT;
                int next = index >= 0 && index < items.size() ? index : -1;
                if (next != hoverIndex) {
                    hoverIndex = next;
                    repaint();
                }
            }
        });
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent event) {
                hoverIndex = -1;
                repaint();
            }
        });
    }

    /**
     * 整体替换活动列表。
     *
     * @param entries 活动条目（按发生顺序）
     */
    public void setItems(List<ActivityEntry> entries) {
        this.items = entries == null ? List.of() : List.copyOf(entries);
        hoverIndex = -1;
        revalidate();
        repaint();
    }

    /**
     * 活动条目数量（供测试断言）。
     *
     * @return 条目数
     */
    public int itemCount() {
        return items.size();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setColor(FableCodeTokens.surface());
            copy.fillRect(0, 0, getWidth(), getHeight());
            // 本组件自己先填 surface 底色再画字，表面确定不透明 → 用跟随平台的子像素抗锯齿。
            com.fable.components.FFormPainter.applyOpaqueSurfaceTextHints(copy);
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (items.isEmpty()) {
                paintEmpty(copy);
                return;
            }
            int rowHeight = WorkbenchMetrics.ACTIVITY_ROW_HEIGHT;
            for (int index = 0; index < items.size(); index++) {
                int top = index * rowHeight;
                if (top > getHeight()) {
                    break;
                }
                paintRow(copy, items.get(index), top, rowHeight, index == hoverIndex);
            }
        } finally {
            copy.dispose();
        }
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        int index = event.getY() / WorkbenchMetrics.ACTIVITY_ROW_HEIGHT;
        if (index < 0 || index >= items.size()) {
            return null;
        }
        String target = items.get(index).activity().target();
        return target.isBlank() ? null : target;
    }

    /**
     * 绘制一行活动。
     *
     * @param graphics 画笔
     * @param entry    条目
     * @param top      行顶坐标
     * @param height   行高
     * @param hovered  是否悬停
     */
    private void paintRow(Graphics2D graphics, ActivityEntry entry, int top, int height, boolean hovered) {
        if (hovered) {
            graphics.setColor(FableCodeTokens.raised());
            graphics.fillRect(0, top, getWidth(), height);
        }
        ToolActivity activity = entry.activity();
        int left = WorkbenchMetrics.DRAWER_PADDING_X;
        int right = getWidth() - WorkbenchMetrics.DRAWER_PADDING_X;
        int centerY = top + height / 2;

        // 时间列
        graphics.setFont(FableCodeTokens.fontLogSmall());
        graphics.setColor(FableCodeTokens.logTime());
        FontMetrics timeMetrics = graphics.getFontMetrics();
        drawCentered(graphics, entry.time(), left, centerY, timeMetrics);

        // 状态图标
        int iconSize = WorkbenchMetrics.ACTIVITY_STATUS_ICON_SIZE;
        int iconX = left + WorkbenchMetrics.ACTIVITY_TIME_WIDTH + GAP;
        Icon icon = FableCodeIcons.of(iconOf(activity.state()), iconSize, colorOf(activity.state()));
        icon.paintIcon(this, graphics, iconX, centerY - iconSize / 2);

        // 工具名（原型 500 字重，Swing 用粗体近似）
        graphics.setFont(FableCodeTokens.fontControl().deriveFont(Font.BOLD));
        graphics.setColor(FableCodeTokens.text());
        FontMetrics toolMetrics = graphics.getFontMetrics();
        String toolName = activity.name() == null || activity.name().isBlank()
                ? (activity.nameKey() == null ? "" : I18n.get(activity.nameKey()))
                : activity.name();
        int toolX = iconX + iconSize + GAP;
        int toolWidth = Math.max(WorkbenchMetrics.ACTIVITY_TOOL_MIN_WIDTH, toolMetrics.stringWidth(toolName));
        graphics.drawString(toolName, toolX, centerY - toolMetrics.getHeight() / 2 + toolMetrics.getAscent());

        // 耗时右对齐；运行中没有耗时，用状态文案（原型 dur 列显示 "Running"）
        String duration = activity.duration();
        if (duration.isBlank() && activity.state().isActive()) {
            duration = I18n.get(activity.statusKey() == null
                    ? activity.state().defaultStatusKey() : activity.statusKey());
        }
        int durationWidth = 0;
        if (!duration.isBlank()) {
            graphics.setFont(FableCodeTokens.fontLogSmall());
            graphics.setColor(FableCodeTokens.textMuted());
            FontMetrics durationMetrics = graphics.getFontMetrics();
            durationWidth = durationMetrics.stringWidth(duration);
            graphics.drawString(duration, right - durationWidth,
                    centerY - durationMetrics.getHeight() / 2 + durationMetrics.getAscent());
        }

        // 目标：吃掉剩余宽度并省略
        int argLeft = toolX + toolWidth + GAP;
        int argRight = right - (durationWidth == 0 ? 0 : durationWidth + GAP);
        int argWidth = Math.max(0, argRight - argLeft);
        String target = activity.target();
        if (argWidth > 0 && !target.isBlank()) {
            graphics.setFont(FableCodeTokens.fontMono());
            graphics.setColor(FableCodeTokens.textMuted());
            FontMetrics argMetrics = graphics.getFontMetrics();
            graphics.drawString(TextFit.ellipsize(target, argMetrics, argWidth), argLeft,
                    centerY - argMetrics.getHeight() / 2 + argMetrics.getAscent());
        }
    }

    /**
     * 绘制空态文案（水平居中）。
     *
     * @param graphics 画笔
     */
    private void paintEmpty(Graphics2D graphics) {
        int top = WorkbenchMetrics.ACTIVITY_ROW_HEIGHT * 2;
        graphics.setFont(FableCodeTokens.fontMeta());
        graphics.setColor(FableCodeTokens.textMuted());
        FontMetrics metrics = graphics.getFontMetrics();
        String text = I18n.get(I18nKeys.UI_ACTIVITY_EMPTY);
        graphics.drawString(text, (getWidth() - metrics.stringWidth(text)) / 2,
                top + metrics.getAscent());
    }

    /**
     * 按基线居中绘制一段单行文本。
     *
     * @param graphics 画笔
     * @param text     文本
     * @param left     左边界
     * @param centerY  行中心
     * @param metrics  字体度量
     */
    private static void drawCentered(Graphics2D graphics, String text, int left, int centerY,
                                     FontMetrics metrics) {
        graphics.drawString(text, left, centerY - metrics.getHeight() / 2 + metrics.getAscent());
    }

    /**
     * 状态对应的图标。
     *
     * @param state 状态
     * @return 图标名
     */
    private static IconName iconOf(ToolState state) {
        return switch (state) {
            case QUEUED, WAITING_APPROVAL -> IconName.CLOCK;
            case RUNNING -> IconName.LOADER;
            case COMPLETED -> IconName.CHECK_CIRCLE;
            case FAILED -> IconName.ALERT_CIRCLE;
        };
    }

    /**
     * 状态对应的语义色。
     *
     * @param state 状态
     * @return 颜色
     */
    private static Color colorOf(ToolState state) {
        return switch (state) {
            case QUEUED, WAITING_APPROVAL -> FableCodeTokens.textMuted();
            case RUNNING -> FableCodeTokens.warning();
            case COMPLETED -> FableCodeTokens.success();
            case FAILED -> FableCodeTokens.danger();
        };
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(0, items.size() * WorkbenchMetrics.ACTIVITY_ROW_HEIGHT);
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return new Dimension(600, WorkbenchMetrics.DRAWER_HEIGHT - WorkbenchMetrics.DRAWER_HEAD_HEIGHT);
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
        return WorkbenchMetrics.ACTIVITY_ROW_HEIGHT;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
        return Math.max(WorkbenchMetrics.ACTIVITY_ROW_HEIGHT,
                visibleRect.height - WorkbenchMetrics.ACTIVITY_ROW_HEIGHT);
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
