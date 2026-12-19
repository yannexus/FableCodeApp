package com.fableui.ui.titlebar;

import com.fableui.ui.testing.FxTestHarness;
import java.util.List;
import javafx.scene.Scene;
import javafx.scene.shape.FillRule;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 标题栏系统按钮在分数 DPI 缩放下的物理像素对齐。
 */
class FTitleBarButtonTest {

  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** 100% 下最小化横线仍是 11×1 逻辑像素（与改造前一致）。 */
  @Test
  void minimizeMatchesOriginalGeometryAt100Percent() {
    List<FTitleBarButton.PixelRect> rects =
        FTitleBarButton.minimizeRects(44, 40, 100, 50, 1, 1);
    assertEquals(1, rects.size());
    FTitleBarButton.PixelRect bar = rects.get(0);
    assertEquals(11, bar.x1() - bar.x0());
    assertEquals(1, bar.y1() - bar.y0());
  }

  /** 最大化 / 还原方框只做轻微圆角，外沿尺寸与加圆角前保持一致。 */
  @Test
  void maximizeAndRestorePathsUseSlightRoundedCornersWithoutChangingFootprint() throws Exception {
    for (double scale : new double[] {1, 1.25, 1.5}) {
      String maximize = FTitleBarButton.maximizeIconPath(false, 44, 40, 13.3, 7.1, scale, scale);
      String restore = FTitleBarButton.maximizeIconPath(true, 44, 40, 13.3, 7.1, scale, scale);
      assertTrue(maximize.contains("A"), "最大化图标应包含圆角弧线");
      assertTrue(restore.contains("A"), "还原图标应包含圆角弧线");
      assertEquals(8, maximize.chars().filter(ch -> ch == 'A').count(),
          "圆角空心框应有 4 个外圆角 + 4 个内圆角");
      assertEquals(10, restore.chars().filter(ch -> ch == 'A').count(),
          "还原图标应有前框 8 个圆角 + 后框外角与内角 2 个圆角");
      assertTrue(restore.length() > maximize.length());
    }

    // 100% 下外沿尺寸不变：最大化 11×11，还原整体 13×13（前后框均为 10×10，错开 3px）。
    FxTestHarness.run(() -> {
      javafx.scene.shape.SVGPath max = new javafx.scene.shape.SVGPath();
      max.setStroke(null);
      max.setContent(FTitleBarButton.maximizeIconPath(false, 44, 40, 0, 0, 1, 1));
      assertEquals(11, max.getBoundsInLocal().getWidth(), 0.001);
      assertEquals(11, max.getBoundsInLocal().getHeight(), 0.001);

      javafx.scene.shape.SVGPath restore = new javafx.scene.shape.SVGPath();
      restore.setStroke(null);
      restore.setContent(FTitleBarButton.maximizeIconPath(true, 44, 40, 0, 0, 1, 1));
      assertEquals(13, restore.getBoundsInLocal().getWidth(), 0.001);
      assertEquals(13, restore.getBoundsInLocal().getHeight(), 0.001);
    });
  }

  /** 150% 时线宽取 2 个物理像素，而不是 1.5 个像素抗锯齿摊成模糊的 2~3 像素。 */
  @Test
  void oneAndHalfScaleUsesTwoCrispDevicePixels() {
    FTitleBarButton.PixelRect bar =
        FTitleBarButton.minimizeRects(44, 40, 0, 0, 1.5, 1.5).get(0);
    assertEquals(2, bar.y1() - bar.y0());
  }

  /** 布局后生成的图标路径来自像素栅格，最大化/还原切换会更新路径。 */
  @Test
  void layoutProducesPixelAlignedPathAndRestoreSwitchesContent() throws Exception {
    FxTestHarness.run(() -> {
      FTitleBar bar = new FTitleBar(new Stage());
      Scene scene = FxTestHarness.scene(bar, 400, 40);
      scene.getRoot().applyCss();
      scene.getRoot().layout();
      FTitleBarButton maximize = bar.maximizeButton();
      String maximizePath = maximize.iconContent();
      assertTrue(maximize.getWidth() > 0 && maximize.getHeight() > 0);
      assertNotEquals("M4 4 H14 V14 H4 Z", maximizePath,
          "布局后应使用按按钮坐标换算的填充路径");
      assertTrue(maximizePath.contains("A"), "布局后的最大化图标应带圆角");
      assertEquals(FillRule.EVEN_ODD, maximize.iconNode().getFillRule());
      maximize.setMaximized(true);
      String restorePath = maximize.iconContent();
      assertNotEquals(maximizePath, restorePath);
      assertTrue(restorePath.contains("A"), "还原图标应带圆角");
      maximize.setMaximized(false);
      assertEquals(maximizePath, maximize.iconContent());
    });
  }
}