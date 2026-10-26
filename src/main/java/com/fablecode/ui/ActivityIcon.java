package com.fablecode.ui;

import com.fable.core.FableUI;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;

/**
 * 活动栏图标。
 *
 * <p>几何数据来自 Feather Icons 官方 SVG 的 24×24 视口，按 18 px 渲染并统一线宽。
 * 使用图标：{@code folder}、{@code message-square}、{@code git-branch}、
 * {@code sliders}。来源与许可证见 {@code src/main/resources/icons/THIRD_PARTY.md}。</p>
 */
public final class ActivityIcon implements Icon {

    /** 图标语义。 */
    public enum Kind {
        /** 工作区文件树（Feather folder）。 */
        WORKSPACE,
        /** Agent 会话（Feather message-square）。 */
        AGENT,
        /** Git（Feather git-branch）。 */
        GIT,
        /** 设置（Feather sliders）。 */
        SETTINGS
    }

    /** 绘制尺寸。 */
    private static final int SIZE = 18;

    /** 原始 SVG 视口。 */
    private static final double VIEWBOX = 24.0;

    /** 原始 SVG 线宽。 */
    private static final float STROKE_WIDTH = 2.0f;

    /** 图形类型。 */
    private final Kind kind;

    /** 线条颜色。 */
    private final Color color;

    /**
     * 创建图标。
     *
     * @param kind 类型
     */
    public ActivityIcon(Kind kind) {
        this.kind = kind;
        this.color = FableUI.getThemeColors().textColorRegular();
    }

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.translate(x, y);
            copy.scale(SIZE / VIEWBOX, SIZE / VIEWBOX);
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(color);
            copy.setStroke(new BasicStroke(STROKE_WIDTH, BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND));
            switch (kind) {
                case WORKSPACE -> paintWorkspace(copy);
                case AGENT -> paintAgent(copy);
                case GIT -> paintGit(copy);
                case SETTINGS -> paintSettings(copy);
            }
        } finally {
            copy.dispose();
        }
    }

    /**
     * Feather folder。
     *
     * @param graphics 图形上下文
     */
    private static void paintWorkspace(Graphics2D graphics) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(22, 19);
        path.quadTo(22, 21, 20, 21);
        path.lineTo(4, 21);
        path.quadTo(2, 21, 2, 19);
        path.lineTo(2, 5);
        path.quadTo(2, 3, 4, 3);
        path.lineTo(9, 3);
        path.lineTo(11, 6);
        path.lineTo(20, 6);
        path.quadTo(22, 6, 22, 8);
        path.closePath();
        graphics.draw(path);
    }

    /**
     * Feather message-square。
     *
     * @param graphics 图形上下文
     */
    private static void paintAgent(Graphics2D graphics) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(21, 15);
        path.quadTo(21, 17, 19, 17);
        path.lineTo(7, 17);
        path.lineTo(3, 21);
        path.lineTo(3, 5);
        path.quadTo(3, 3, 5, 3);
        path.lineTo(19, 3);
        path.quadTo(21, 3, 21, 5);
        path.closePath();
        graphics.draw(path);
    }

    /**
     * Feather git-branch。
     *
     * @param graphics 图形上下文
     */
    private static void paintGit(Graphics2D graphics) {
        graphics.draw(new Line2D.Double(6, 3, 6, 15));
        graphics.draw(new Ellipse2D.Double(15, 3, 6, 6));
        graphics.draw(new Ellipse2D.Double(3, 15, 6, 6));
        graphics.draw(new Arc2D.Double(0, 0, 18, 18, 0, -90, Arc2D.OPEN));
    }

    /**
     * Feather sliders。
     *
     * @param graphics 图形上下文
     */
    private static void paintSettings(Graphics2D graphics) {
        graphics.draw(new Line2D.Double(4, 21, 4, 14));
        graphics.draw(new Line2D.Double(4, 10, 4, 3));
        graphics.draw(new Line2D.Double(12, 21, 12, 12));
        graphics.draw(new Line2D.Double(12, 8, 12, 3));
        graphics.draw(new Line2D.Double(20, 21, 20, 16));
        graphics.draw(new Line2D.Double(20, 12, 20, 3));
        graphics.draw(new Line2D.Double(1, 14, 7, 14));
        graphics.draw(new Line2D.Double(9, 8, 15, 8));
        graphics.draw(new Line2D.Double(17, 16, 23, 16));
    }

    @Override
    public int getIconWidth() {
        return SIZE;
    }

    @Override
    public int getIconHeight() {
        return SIZE;
    }
}
