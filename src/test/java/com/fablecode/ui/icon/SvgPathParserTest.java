package com.fablecode.ui.icon;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import javax.swing.Icon;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link SvgPathParser} 与 {@link LucideIcon} 的单元测试。
 *
 * <p>只校验几何数据与绘制结果，全部在 headless 模式下进行：图标绘制到
 * {@link BufferedImage}，不需要创建窗口。</p>
 */
class SvgPathParserTest {

    /** 视口边长，路径边界允许的越界容差以此为准。 */
    private static final double VIEW_BOX = 24.0;

    /** 边界校验容差：圆弧拟合与浮点误差允许的半像素偏移。 */
    private static final double TOLERANCE = 0.5;

    /**
     * 所有枚举图标的每一段路径都必须可解析，且几何落在 24×24 视口附近。
     */
    @Test
    @DisplayName("每个图标的路径都能解析且落在 24×24 视口附近")
    void allIconPathsParseWithinViewBox() {
        for (IconName name : IconName.values()) {
            String[] data = name.paths();
            assertTrue(data.length > 0, name + " 至少需要一段路径数据");
            for (String d : data) {
                Path2D.Double path = assertDoesNotThrow(() -> SvgPathParser.parse(d),
                        name + " 的路径应能解析：" + d);
                Rectangle2D bounds = path.getBounds2D();
                String where = name + " 的路径越界：" + d + " -> " + bounds;
                assertTrue(bounds.getMinX() >= -TOLERANCE, where);
                assertTrue(bounds.getMinY() >= -TOLERANCE, where);
                assertTrue(bounds.getMaxX() <= VIEW_BOX + TOLERANCE, where);
                assertTrue(bounds.getMaxY() <= VIEW_BOX + TOLERANCE, where);
            }
        }
    }

    /**
     * FOLDER 的主体轮廓含多段圆弧，解析后应覆盖图标的大部分宽度与高度。
     */
    @Test
    @DisplayName("含圆弧的 FOLDER 路径解析后尺寸正确")
    void folderArcPathHasExpectedSize() {
        Path2D.Double path = SvgPathParser.parse(IconName.FOLDER.paths()[0]);
        Rectangle2D bounds = path.getBounds2D();
        assertTrue(bounds.getWidth() > 10.0, "FOLDER 宽度应大于 10，实际为 " + bounds.getWidth());
        assertTrue(bounds.getHeight() > 10.0, "FOLDER 高度应大于 10，实际为 " + bounds.getHeight());
    }

    /**
     * m 之后的坐标对按隐式 l 处理，且负号可直接充当分隔符。
     */
    @Test
    @DisplayName("相对指令与隐式重复指令产生正确终点")
    void implicitRepeatedRelativeCommandsEndAtExpectedPoint() {
        Path2D.Double path = SvgPathParser.parse("m6 9 6 6 6-6");
        double[] end = lastAnchorPoint(path);
        assertArrayEquals(new double[]{18.0, 9.0}, end, 1e-9, "终点应为 (18, 9)");
        assertEquals(3, segmentCount(path), "应产生 1 个 moveto 与 2 个 lineto");
    }

    /**
     * 语法错误必须抛出 IllegalArgumentException，并在消息中带上指令位置信息。
     */
    @Test
    @DisplayName("非法路径抛出带指令位置的 IllegalArgumentException")
    void invalidPathReportsCommandPosition() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> SvgPathParser.parse("M10 10 L"));
        String message = error.getMessage();
        assertTrue(message.contains("L"), "异常消息应包含指令名：" + message);
        assertTrue(message.contains("偏移"), "异常消息应包含偏移信息：" + message);
    }

    /**
     * 图标在 BufferedImage 上绘制后必须留下非透明像素，且不得污染调用方的画笔状态。
     */
    @Test
    @DisplayName("LucideIcon 绘制后存在非透明像素且不污染画笔")
    void paintsPixelsOnBufferedImage() {
        Icon icon = FableCodeIcons.of(IconName.FOLDER, 32, Color.WHITE);
        assertEquals(32, icon.getIconWidth(), "图标宽度应等于构造时指定的尺寸");
        assertEquals(32, icon.getIconHeight(), "图标高度应等于构造时指定的尺寸");

        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        Color originalColor = graphics.getColor();
        Stroke originalStroke = graphics.getStroke();
        try {
            icon.paintIcon(null, graphics, 0, 0);
            assertSame(originalStroke, graphics.getStroke(), "paintIcon 不应改变调用方的描边");
            assertEquals(originalColor, graphics.getColor(), "paintIcon 不应改变调用方的颜色");
        } finally {
            graphics.dispose();
        }

        int painted = 0;
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                if ((image.getRGB(x, y) >>> 24) != 0) {
                    painted++;
                }
            }
        }
        assertTrue(painted > 0, "绘制结果应包含非透明像素");
    }

    /**
     * 取路径最后一个锚点（moveto 或 lineto 的终点）。
     *
     * @param path 已解析路径
     * @return 长度 2 的数组，依次为 x 与 y
     */
    private static double[] lastAnchorPoint(Path2D.Double path) {
        double[] last = new double[]{Double.NaN, Double.NaN};
        double[] coords = new double[6];
        for (PathIterator it = path.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(coords);
            if (type == PathIterator.SEG_MOVETO || type == PathIterator.SEG_LINETO) {
                last[0] = coords[0];
                last[1] = coords[1];
            }
        }
        return last;
    }

    /**
     * 统计路径段数，闭合段也计入。
     *
     * @param path 已解析路径
     * @return 段数
     */
    private static int segmentCount(Path2D.Double path) {
        int count = 0;
        double[] coords = new double[6];
        for (PathIterator it = path.getPathIterator(null); !it.isDone(); it.next()) {
            it.currentSegment(coords);
            count++;
        }
        return count;
    }
}
