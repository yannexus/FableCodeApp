package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 细滚动条皮肤：长内容下滑块仍保留 40px 最小长度。
 */
class FScrollBarSkinTest {

  /** 启动 JavaFX。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
    // 两个测试都自己开关窗口；最后一个窗口关闭时不能让工具包退出。
    Platform.setImplicitExit(false);
  }

  /** 垂直条在 1% 可见比例下仍保留 40px 滑块。 */
  @Test
  void verticalThumbKeepsMinimumLength() throws Exception {
    FxTestHarness.run(() -> {
      ScrollBar bar = bar(Orientation.VERTICAL);
      bar.setMinHeight(300);
      bar.setPrefHeight(300);
      bar.setMaxHeight(300);

      StackPane root = new StackPane(bar);
      Scene scene = FxTestHarness.scene(root, 120, 320);
      Stage stage = show(scene);
      try {
        root.applyCss();
        root.layout();

        assertTrue(bar.getSkin() instanceof FScrollBarSkin, "应使用 FableUI 滚动条皮肤");
        Region thumb = (Region) bar.lookup(".thumb");
        assertNotNull(thumb, "thumb not found");
        assertEquals(40, thumb.getLayoutBounds().getHeight(), 0.5,
            "长内容下滑块不得缩成 JavaFX 默认的 15px");
      } finally {
        stage.hide();
      }
    });
  }

  /** 水平条同样保留 40px。 */
  @Test
  void horizontalThumbKeepsMinimumLength() throws Exception {
    FxTestHarness.run(() -> {
      ScrollBar bar = bar(Orientation.HORIZONTAL);
      bar.setMinWidth(300);
      bar.setPrefWidth(300);
      bar.setMaxWidth(300);

      StackPane root = new StackPane(bar);
      Scene scene = FxTestHarness.scene(root, 320, 80);
      Stage stage = show(scene);
      try {
        root.applyCss();
        root.layout();

        Region thumb = (Region) bar.lookup(".thumb");
        assertNotNull(thumb, "thumb not found");
        assertEquals(40, thumb.getLayoutBounds().getWidth(), 0.5,
            "水平条滑块同样不得短于 40px");
      } finally {
        stage.hide();
      }
    });
  }

  /** 构造 1% 可见比例、值在中间的滚动条。 */
  private static ScrollBar bar(Orientation orientation) {
    ScrollBar bar = new ScrollBar();
    bar.setOrientation(orientation);
    bar.setMin(0);
    bar.setMax(1);
    bar.setValue(0.5);
    bar.setVisibleAmount(0.01);
    return bar;
  }

  /** 显示窗口，强制 CSS / 皮肤走真实布局路径。 */
  private static Stage show(Scene scene) {
    Stage stage = new Stage();
    stage.setScene(scene);
    stage.show();
    return stage;
  }
}
