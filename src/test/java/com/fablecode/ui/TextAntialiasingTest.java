package com.fablecode.ui;

import com.fable.components.FFormPainter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * 自绘文字的抗锯齿必须与框架一致。
 *
 * <p>背景：框架有两条文字绘制路径——不透明表面上用跟随平台的子像素抗锯齿（Windows 上即
 * ClearType），透明表面上用灰度。项目里的自绘组件此前一律硬编码 {@code VALUE_TEXT_ANTIALIAS_ON}
 * （灰度），于是同一屏上按钮文字是 ClearType、表格与日志文字是灰度，后者看起来发虚、笔画发灰。
 * 这条测试把「按表面自动判定」这个约定钉住。</p>
 */
class TextAntialiasingTest {

    /**
     * 不透明背景下必须解析成平台的子像素抗锯齿，而不是灰度。
     */
    @Test
    @DisplayName("不透明表面：使用平台子像素抗锯齿")
    void opaqueSurfaceUsesPlatformAntialiasing() {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            FFormPainter.applyOpaqueSurfaceTextHints(graphics);
            Object actual = graphics.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING);
            assertNotEquals(RenderingHints.VALUE_TEXT_ANTIALIAS_ON, actual,
                    "不透明表面不应退化成灰度抗锯齿（那正是文字发虚的原因）");
        } finally {
            graphics.dispose();
        }
    }

    /**
     * 透明背景下必须保持灰度：此时用子像素会出现彩色边缘。
     */
    @Test
    @DisplayName("透明表面：保持灰度抗锯齿")
    void transparentSurfaceStaysGrayscale() {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            FFormPainter.applyTextHints(graphics);
            assertEquals(RenderingHints.VALUE_TEXT_ANTIALIAS_ON,
                    graphics.getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING),
                    "透明表面必须用灰度，否则字形边缘会出现彩边");
        } finally {
            graphics.dispose();
        }
    }

    /**
     * 外观判定：不透明组件应判为「有不透明背景」，透明组件不应判为有。
     */
    @Test
    @DisplayName("表面判定：按组件与祖先链的不透明声明")
    void surfaceDetectionFollowsOpaqueFlag() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel opaqueParent = new JPanel();
            opaqueParent.setOpaque(true);
            JPanel transparentChild = new JPanel();
            transparentChild.setOpaque(false);
            opaqueParent.add(transparentChild);

            // 自身透明但祖先不透明 → 文字底下仍有底色，应该用子像素。
            assertEquals(true, FFormPainter.hasOpaqueBackdrop(transparentChild),
                    "祖先不透明时应判为有不透明背景");

            JPanel root = new JPanel();
            root.setOpaque(false);
            JPanel isolated = new JPanel();
            isolated.setOpaque(false);
            root.add(isolated);
            assertEquals(false, FFormPainter.hasOpaqueBackdrop(isolated),
                    "整条链都不透明声明为假时不应判为有不透明背景");
        });
    }
}
