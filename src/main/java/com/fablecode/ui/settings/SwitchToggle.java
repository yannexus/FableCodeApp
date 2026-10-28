package com.fablecode.ui.settings;

import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.JToggleButton;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

/**
 * 紧凑开关（原型 {@code .switch}：轨道 30 × 17、滑块 13、选中为强调色）。
 *
 * <p>为什么不用框架的 {@code FSwitch}：它的首选尺寸里预留了
 * {@code CONTROL_FOCUS_PADDING} 的焦点描边空间，用来把 30 × 17 的轨道塞进
 * 设置行（行高 26）会额外撑高约 6px，整行被迫变高，与原型「文字两行、控件单行」
 * 的排布对不上。这里保留 {@link JToggleButton} 的语义（空格切换、可访问状态、
 * 禁用态），只接管绘制与尺寸。</p>
 *
 * <p>开关表示「立即切换并标记未保存」，不暗示已落盘：文案层由所在行说明，
 * 控件本身不出现「已保存」一类反馈（{@code UI_DESIGN.md} §9.2）。</p>
 */
public final class SwitchToggle extends JToggleButton {

    /** 滑块相对轨道的内边距（原型 top/left 2）。 */
    private static final int KNOB_INSET = 2;

    /** 滑块直径（原型 13）。 */
    private static final int KNOB_SIZE = 13;

    /** 关闭态轨道色（原型 #3a3d46）。 */
    private static final Color TRACK_OFF = FableCodeTokens.borderStrong();

    /** 滑块过渡时长（毫秒，§16.4 允许 100–160）。 */
    private static final int ANIMATION_MS = 120;

    /** 动画步长（毫秒）。 */
    private static final int ANIMATION_STEP_MS = 15;

    /** 当前滑块位置比例：0 = 关，1 = 开。 */
    private transient float knobProgress;

    /** 过渡动画。 */
    private transient Timer animation;

    /**
     * 创建开关。
     *
     * @param accessibleName 可访问名称（已本地化）
     */
    public SwitchToggle(String accessibleName) {
        setOpaque(false);
        setBorder(null);
        setContentAreaFilled(false);
        setFocusPainted(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setPreferredSize(new Dimension(WorkbenchMetrics.SWITCH_WIDTH, WorkbenchMetrics.SWITCH_HEIGHT));
        setMinimumSize(getPreferredSize());
        setMaximumSize(getPreferredSize());
        getAccessibleContext().setAccessibleName(accessibleName);
        addItemListener(event -> {
            updateAccessibleDescription();
            animateTo(isSelected() ? 1f : 0f);
        });
        knobProgress = 0f;
        updateAccessibleDescription();
    }

    @Override
    public void setSelected(boolean selected) {
        knobProgress = selected ? 1f : 0f;
        super.setSelected(selected);
        updateAccessibleDescription();
    }

    /**
     * 更新可访问状态描述（选中态不能只靠颜色）。
     */
    private void updateAccessibleDescription() {
        String label = getAccessibleContext().getAccessibleName();
        String state = isSelected() ? "On" : "Off";
        getAccessibleContext().setAccessibleDescription(
                label == null || label.isBlank() ? state : label + " (" + state + ")");
    }

    /**
     * 启动滑块过渡动画。
     *
     * @param target 目标比例
     */
    private void animateTo(float target) {
        if (animation != null) {
            animation.stop();
        }
        float from = knobProgress;
        if (Math.abs(from - target) < 0.001f) {
            return;
        }
        long start = System.currentTimeMillis();
        animation = new Timer(ANIMATION_STEP_MS, event -> {
            float elapsed = System.currentTimeMillis() - start;
            float ratio = Math.min(1f, elapsed / ANIMATION_MS);
            knobProgress = from + (target - from) * ratio;
            repaint();
            if (ratio >= 1f) {
                animation.stop();
            }
        });
        animation.start();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            int width = WorkbenchMetrics.SWITCH_WIDTH;
            int height = WorkbenchMetrics.SWITCH_HEIGHT;
            int x = (getWidth() - width) / 2;
            int y = (getHeight() - height) / 2;
            if (x < 0) {
                x = 0;
                width = getWidth();
            }
            if (y < 0) {
                y = 0;
                height = getHeight();
            }
            Color track = blend(TRACK_OFF, FableCodeTokens.accent(), knobProgress);
            if (!isEnabled()) {
                track = FableCodeTokens.alpha(track, 110);
            }
            copy.setColor(track);
            copy.fill(new RoundRectangle2D.Float(x, y, width, height, height, height));

            int travel = width - KNOB_SIZE - KNOB_INSET * 2;
            float knobX = x + KNOB_INSET + travel * knobProgress;
            float knobY = y + (height - KNOB_SIZE) / 2f;
            copy.setColor(isEnabled() ? Color.WHITE : FableCodeTokens.textMuted());
            copy.fill(new Ellipse2D.Float(knobX, knobY, KNOB_SIZE, KNOB_SIZE));

            if (isFocusOwner()) {
                copy.setColor(FableCodeTokens.accent());
                copy.setStroke(new BasicStroke(1.5f));
                copy.draw(new RoundRectangle2D.Float(x - 1.5f, y - 1.5f, width + 3f, height + 3f,
                        height + 3f, height + 3f));
            }
        } finally {
            copy.dispose();
        }
    }

    /**
     * 按比例混合两个颜色。
     *
     * @param from  起点色
     * @param to    终点色
     * @param ratio 比例（0–1）
     * @return 混合色
     */
    private static Color blend(Color from, Color to, float ratio) {
        float clamped = Math.max(0f, Math.min(1f, ratio));
        return new Color(
                Math.round(from.getRed() + (to.getRed() - from.getRed()) * clamped),
                Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * clamped),
                Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * clamped));
    }
}
