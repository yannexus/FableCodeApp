package com.fablecode.ui.icon;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.Objects;
import javax.swing.Icon;

/**
 * 把 Lucide 图标绘制成 Swing {@link Icon}。
 *
 * <p>渲染规则对齐 Lucide 默认值：24×24 视口、描边宽度 2、圆线帽、圆拐角、只描边不填充。
 * 绘制时把路径按 size/24 缩放到目标尺寸，描边宽度同步取 2×size/24，视觉比例与原始视口一致。
 * 缩放作用在路径而非画笔上，避免描边宽度被二次缩放。</p>
 *
 * <p>所有状态改动都发生在 {@link Graphics} 的副本上，并在 finally 中释放，不会污染调用方的画笔。</p>
 */
public final class LucideIcon implements Icon {

    /** Lucide 原始视口边长（viewBox 为 0 0 24 24）。 */
    private static final double VIEW_BOX = 24.0;

    /** Lucide 默认描边宽度，单位为视口单位。 */
    private static final double BASE_STROKE_WIDTH = 2.0;

    /** 目标绘制边长（像素）。 */
    private final int size;

    /** 描边颜色。 */
    private final Color color;

    /** 该图标的路径，已按视口坐标解析完成。 */
    private final List<Path2D.Double> paths;

    /** 预构建的描边样式；尺寸固定，可复用。 */
    private final BasicStroke stroke;

    /**
     * 创建图标。
     *
     * @param name  图标名称
     * @param size  目标边长（像素），必须为正数
     * @param color 描边颜色
     * @throws IllegalArgumentException size 非正数时抛出
     * @throws NullPointerException     name 或 color 为 null 时抛出
     */
    public LucideIcon(IconName name, int size, Color color) {
        if (size <= 0) {
            throw new IllegalArgumentException("图标尺寸必须为正数：" + size);
        }
        this.size = size;
        this.color = Objects.requireNonNull(color, "color 不能为空");
        this.paths = FableCodeIcons.pathsOf(Objects.requireNonNull(name, "name 不能为空"));
        // 视口单位换算到目标像素：2 * size / 24
        this.stroke = new BasicStroke((float) (BASE_STROKE_WIDTH * size / VIEW_BOX),
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    /**
     * 图标宽度。
     *
     * @return 目标边长
     */
    @Override
    public int getIconWidth() {
        return size;
    }

    /**
     * 图标高度。
     *
     * @return 目标边长
     */
    @Override
    public int getIconHeight() {
        return size;
    }

    /**
     * 在指定位置绘制图标；只描边、不填充。
     *
     * @param c 绘制目标组件；Swing 约定可为 null，本实现不使用
     * @param g 画笔，方法内部只操作其副本
     * @param x 绘制区域左上角 x
     * @param y 绘制区域左上角 y
     */
    @Override
    public void paintIcon(Component c, Graphics g, int x, int y) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(color);
            copy.setStroke(stroke);
            AffineTransform scale = new AffineTransform();
            scale.translate(x, y);
            scale.scale(size / VIEW_BOX, size / VIEW_BOX);
            for (Path2D.Double path : paths) {
                copy.draw(scale.createTransformedShape(path));
            }
        } finally {
            copy.dispose();
        }
    }
}
