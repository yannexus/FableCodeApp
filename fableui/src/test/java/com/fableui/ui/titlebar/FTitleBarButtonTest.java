package com.fableui.ui.titlebar;

import com.fableui.ui.testing.FxTestHarness;
import java.util.List;
import javafx.scene.Scene;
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
        FTitleBarButton.pixelRects(FTitleBarButton.Kind.MINIMIZE, false, 44, 40, 100, 50, 1, 1);
    assertEquals(1, rects.size());
    FTitleBarButton.PixelRect bar = rects.get(0);
    assertEquals(11, bar.x1() - bar.x0());
    assertEquals(1, bar.y1() - bar.y0());
  }

  /** 125% / 150% 下所有线段边缘都落在整数物理像素，线宽为 1px / 2px。 */
  @Test
  void edgesSnapToPhysicalPixelsAtFractionalScales() {
    for (double scale : new double[] {1.25, 1.5}) {
      long expectedThickness = Math.max(1, Math.round(scale));
      List<FTitleBarButton.PixelRect> maximize = FTitleBarButton.pixelRects(
          FTitleBarButton.Kind.MAXIMIZE, false, 44, 40, 13.3, 7.1, scale, scale);
      assertEquals(4, maximize.size());
      for (FTitleBarButton.PixelRect rect : maximize) {
        long width = rect.x1() - rect.x0();
        long height = rect.y1() - rect.y0();
        assertTrue(width == expectedThickness || height == expectedThickness,
            "每一条边至少有一个方向等于物理线宽");
      }
      long minX = maximize.stream().mapToLong(FTitleBarButton.PixelRect::x0).min().orElseThrow();
      long maxX = maximize.stream().mapToLong(FTitleBarButton.PixelRect::x1).max().orElseThrow();
      assertEquals(11 * scale, maxX - minX, 1.0,
          "外框宽度应按 11 逻辑像素换算并最多差 1 个设备像素");

      List<FTitleBarButton.PixelRect> restore = FTitleBarButton.pixelRects(
          FTitleBarButton.Kind.MAXIMIZE, true, 44, 40, 13.3, 7.1, scale, scale);
      assertEquals(6, restore.size());
      for (FTitleBarButton.PixelRect rect : restore) {
        long width = rect.x1() - rect.x0();
        long height = rect.y1() - rect.y0();
        assertTrue(width == expectedThickness || height == expectedThickness);
      }
    }
  }

  /** 150% 时线宽取 2 个物理像素，而不是 1.5 个像素抗锯齿摊成模糊的 2~3 像素。 */
  @Test
  void oneAndHalfScaleUsesTwoCrispDevicePixels() {
    FTitleBarButton.PixelRect bar =
        FTitleBarButton.pixelRects(FTitleBarButton.Kind.MINIMIZE, false, 44, 40, 0, 0, 1.5, 1.5)
            .get(0);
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
      maximize.setMaximized(true);
      String restorePath = maximize.iconContent();
      assertNotEquals(maximizePath, restorePath);
      maximize.setMaximized(false);
      assertEquals(maximizePath, maximize.iconContent());
    });
  }
}