package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import java.util.Set;
import javafx.application.Platform;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.skin.ScrollPaneSkin;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 滚动视口必须按脏区直接绘制，不能沿用 {@link ScrollPaneSkin} 的整视口位图缓存。
 *
 * <p>
 * 缓存开启时，文件树一行 hover 也会让整张视口纹理失效并重画全部节点；核显机器上
 * 单帧会吃掉 60Hz 的预算。这里守住机制：首次建皮肤、皮肤被替换、原生
 * {@link ScrollPane} 接入三种情况下，{@code .viewport} 的 {@code cache} 都必须是关的。
 * </p>
 */
class FScrollPaneViewportCacheTest {

  /** 启动 JavaFX；测试自己开关窗口，最后一个窗口关闭时不能让工具包退出。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
    Platform.setImplicitExit(false);
  }

  /** 首次创建皮肤后，FScrollPane 的视口不得缓存。 */
  @Test
  void fScrollPaneDisablesViewportCache() throws Exception {
    FxTestHarness.run(() -> {
      FScrollPane pane = new FScrollPane(content());
      Stage stage = show(pane);
      try {
        assertUncached(pane);
      } finally {
        stage.hide();
      }
    });
  }

  /** 皮肤被替换时会新建视口，必须重新关掉缓存。 */
  @Test
  void replacingSkinDisablesViewportCacheAgain() throws Exception {
    FxTestHarness.run(() -> {
      FScrollPane pane = new FScrollPane(content());
      Stage stage = show(pane);
      try {
        pane.setSkin(new ScrollPaneSkin(pane));
        pane.applyCss();
        pane.layout();

        assertUncached(pane);
      } finally {
        stage.hide();
      }
    });
  }

  /** 必须保留原生 ScrollPane 的位置也走同一入口。 */
  @Test
  void nativeScrollPaneCanUseTheSameGuard() throws Exception {
    FxTestHarness.run(() -> {
      ScrollPane pane = new ScrollPane(content());
      FScrollPane.disableViewportCache(pane);
      Stage stage = show(pane);
      try {
        assertUncached(pane);
      } finally {
        stage.hide();
      }
    });
  }

  /** 断言当前皮肤里的所有视口都不缓存，且缓存提示为默认档。 */
  private static void assertUncached(ScrollPane pane) {
    Set<Node> viewports = pane.lookupAll(".viewport");
    assertFalse(viewports.isEmpty(), "viewport should exist after layout");
    for (Node viewport : viewports) {
      assertFalse(viewport.isCache(),
          "viewport must not cache, otherwise any small hover rebuilds the whole viewport");
      assertEquals(CacheHint.DEFAULT, viewport.getCacheHint(),
          "cache hint should be neutral once the viewport cache is off");
    }
  }

  /** 足够长的内容，保证视口存在且可滚动。 */
  private static VBox content() {
    VBox box = new VBox();
    for (int i = 0; i < 40; i++) {
      box.getChildren().add(new Label("row " + i));
    }
    return box;
  }

  /** 放入场景并显示窗口，触发皮肤创建与布局。 */
  private static Stage show(ScrollPane pane) {
    StackPane root = new StackPane(pane);
    Scene scene = FxTestHarness.scene(root, 320, 240);
    Stage stage = new Stage();
    stage.setScene(scene);
    stage.show();
    root.applyCss();
    root.layout();
    return stage;
  }
}
