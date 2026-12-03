package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.text.FontSmoothingType;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 浮层文字必须走 LCD 子像素平滑，不能因为视口缓存退化成灰阶。
 *
 * <p>
 * {@code ScrollPane} 默认皮肤会给 {@code .viewport} 开 {@code cache}：内容先画进一张带透明的
 * 离屏纹理再合成，而 Prism 在离屏纹理上不做 LCD 子像素平滑，菜单文字看起来就发虚。
 * 实测（同一字体、屏幕抓取文字像素的通道差）：缓存开启 avgSpread ≈ 11.8 / maxSpread ≈ 14，
 * 关掉后 ≈ 38.4 / 97，与普通 Label 一致。
 * </p>
 *
 * <p>
 * 这条测试盯机制而不是像素：浮层显示后视口缓存必须是关的，且菜单文字确实声明为 LCD 平滑。
 * 像素比对需要真实窗口 + 屏幕抓取，不适合放进常规回归。
 * </p>
 */
class PopoverTextSmoothingTest {

  /** 初始化 JavaFX。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** 显示后视口不得缓存，且菜单文字使用 LCD 平滑。 */
  @Test
  void viewportCacheIsOffSoTextKeepsLcdSmoothing() throws Exception {
    CountDownLatch done = new CountDownLatch(1);
    Throwable[] failure = new Throwable[1];
    Platform.runLater(() -> {
      Stage stage = null;
      try {
        StackPane root = new StackPane();
        root.setStyle("-fx-background-color: #17181C;");
        FxTestHarness.scene(root, 640, 480);
        Label anchor = new Label("anchor");
        anchor.setStyle("-fx-text-fill: #A2A6B0; -fx-font-size: 13px;");
        StackPane.setAlignment(anchor, Pos.TOP_LEFT);
        FPopover popover = new FPopover();
        popover.addItem("Smoothing Sample");
        popover.addItem("Smoothing Sample 2");
        root.getChildren().addAll(anchor, popover);
        root.applyCss();
        root.layout();

        stage = new Stage();
        stage.setScene(root.getScene());
        stage.show();
        popover.show(anchor);
        root.applyCss();
        root.layout();

        Node viewport = popover.lookup(".viewport");
        assertNotNull(viewport, "scroll viewport should exist once the popover is shown");
        assertFalse(viewport.isCache(),
            "viewport cache must be off, otherwise text loses LCD smoothing");

        List<Text> texts = new ArrayList<>();
        collectTexts(popover, texts);
        List<Text> menuTexts = texts.stream()
            .filter(text -> text.getText() != null && text.getText().contains("Smoothing Sample"))
            .toList();
        assertFalse(menuTexts.isEmpty(), "menu item text should be in the popover");
        for (Text text : menuTexts) {
          assertEquals(FontSmoothingType.LCD, text.getFontSmoothingType(),
              "popover text should keep LCD subpixel smoothing: " + text.getText());
        }
      } catch (Throwable error) {
        failure[0] = error;
      } finally {
        if (stage != null) {
          stage.close();
        }
        done.countDown();
      }
    });
    if (!done.await(30, TimeUnit.SECONDS)) {
      throw new AssertionError("test timed out");
    }
    if (failure[0] != null) {
      throw new AssertionError(failure[0]);
    }
  }

  /** 递归收集 {@link Text}。 */
  private static void collectTexts(Node node, List<Text> out) {
    if (node instanceof Text text) {
      out.add(text);
    }
    if (node instanceof Parent parent) {
      for (Node child : parent.getChildrenUnmodifiable()) {
        collectTexts(child, out);
      }
    }
  }
}
