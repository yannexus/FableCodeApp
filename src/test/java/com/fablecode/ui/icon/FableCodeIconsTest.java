package com.fablecode.ui.icon;

import org.junit.jupiter.api.Test;

import javax.swing.Icon;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 图标工厂测试：全部图标都能通过框架注册表渲染，且尺寸与可见像素符合预期。
 */
class FableCodeIconsTest {

    /** 每个图标都能取到，并且尺寸等于请求值。 */
    @Test
    void everyIconRendersAtRequestedSize() {
        for (IconName name : IconName.values()) {
            Icon icon = FableCodeIcons.of(name, 20, Color.WHITE);
            assertEquals(20, icon.getIconWidth(), name + " 宽度");
            assertEquals(20, icon.getIconHeight(), name + " 高度");
        }
    }

    /** 图标必须真的画出像素（headless 渲染）。 */
    @Test
    void iconPaintsVisiblePixels() {
        BufferedImage image = new BufferedImage(20, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            FableCodeIcons.of(IconName.FOLDER, 20, Color.WHITE).paintIcon(null, graphics, 0, 0);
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
        assertTrue(painted > 20, "文件夹图标应绘制出可见像素，实际 " + painted);
    }
}
