package com.fablecode.ui.conversation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fablecode.ui.TestStylesheets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Arc;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 「Jump to latest」运行态边框转圈：只在运行中且按钮可见时显示并旋转。 */
class JumpLatestSpinnerTest {

  /** 一格滚轮的基准位移。 */
  private static final double NOTCH_PX = 53;

  @BeforeAll
  static void startFx() throws Exception {
    FutureTask<Void> ready = new FutureTask<>(() -> null);
    try {
      Platform.startup(ready);
    } catch (IllegalStateException alreadyStarted) {
      Platform.runLater(ready);
    }
    ready.get(15, TimeUnit.SECONDS);
  }

  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(30, TimeUnit.SECONDS);
  }

  private static List<ConversationItem> longHistory(int size) {
    List<ConversationItem> items = new ArrayList<>();
    for (int index = 0; index < size; index++) {
      String body = index % 3 == 0
          ? "说明 " + index + "\n\n```java\n" + "int n = " + index + ";\n".repeat(14) + "```"
          : "message " + index;
      items.add(ChatMessage.agent(body, ""));
    }
    return items;
  }

  private static ScrollEvent wheel(double x, double y, double deltaY) {
    return new ScrollEvent(ScrollEvent.SCROLL, x, y, x, y,
        false, false, false, false, false, false,
        0, deltaY, 0, deltaY,
        ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
        ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
  }

  @Test
  void spinnerFollowsRunningAndJumpButtonVisibility() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      Scene scene = new Scene(root, 760, 480);
      for (String css : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/panels.css",
          "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(TestStylesheets.url(css));
      }
      view.setItems(longHistory(300));
      root.applyCss();
      root.layout();
      for (int i = 0; i < 3; i++) {
        root.applyCss();
        root.layout();
        view.runAfterLayoutForTest();
      }

      ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
      Bounds box = scroll.localToScene(
          new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
      Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
      Node viewportNode = scroll.lookup(".viewport");
      for (int step = 0; step < 3; step++) {
        viewportNode.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
        root.applyCss();
        root.layout();
        view.runAfterLayoutForTest();
      }

      Node button = view.lookup(".fx-jump-latest");
      Node spinner = view.lookup(".fx-jump-latest-spinner");
      assertNotNull(button, "找不到 Jump to latest 按钮");
      assertNotNull(spinner, "找不到运行态边框转圈层");
      assertTrue(button.isVisible(), "上滚后按钮应出现");
      assertFalse(spinner.isVisible(), "空闲态不显示转圈边框");
      assertFalse(view.isJumpSpinnerAnimating(), "空闲态不应播放转圈动画");
      assertTrue(spinner.isMouseTransparent(), "转圈层必须鼠标穿透，不抢按钮点击");

      // 运行中：按钮可见时边框转圈跟着出现并播放。
      view.setActivity("Working...", true);
      root.applyCss();
      root.layout();
      assertTrue(spinner.isVisible() && spinner.isManaged(), "运行中应显示转圈边框");
      assertTrue(view.isJumpSpinnerAnimating(), "运行中应播放转圈动画");
      assertEquals(ConversationView.JUMP_BUTTON_SIZE, spinner.getLayoutBounds().getWidth(), 0.01);
      assertEquals(ConversationView.JUMP_BUTTON_SIZE, spinner.getLayoutBounds().getHeight(), 0.01);
      assertEquals(button.localToScene(button.getLayoutBounds()),
          spinner.localToScene(spinner.getLayoutBounds()), "转圈层必须与按钮完全重合");

      // 几何回归：Arc 圆心必须落在按钮圆心，不能按弧段包围盒偏移（否则会走偏心轨迹）。
      Arc arc = (Arc) view.lookup(".fx-jump-latest-spinner-arc");
      assertNotNull(arc, "找不到转圈边框圆弧");
      assertFalse(arc.isManaged(), "圆弧不能参与 StackPane 布局重定位");
      Point2D buttonCenter = button.localToScene(new Point2D(
          button.getLayoutBounds().getWidth() / 2, button.getLayoutBounds().getHeight() / 2));
      Point2D arcCenter = arc.localToScene(new Point2D(arc.getCenterX(), arc.getCenterY()));
      assertEquals(buttonCenter.getX(), arcCenter.getX(), 0.01, "圆弧圆心横向必须与按钮圆心一致");
      assertEquals(buttonCenter.getY(), arcCenter.getY(), 0.01, "圆弧圆心纵向必须与按钮圆心一致");

      // 运行结束：转圈收起并停表。
      view.setActivity("", false);
      root.applyCss();
      root.layout();
      assertFalse(spinner.isVisible(), "运行结束后转圈边框应收起");
      assertFalse(view.isJumpSpinnerAnimating(), "运行结束后应停止转圈动画");

      // 运行中回到最新导致按钮隐藏：转圈也必须停掉。
      view.setActivity("Working...", true);
      root.applyCss();
      root.layout();
      assertTrue(view.isJumpSpinnerAnimating(), "再次运行应恢复转圈");
      view.scrollToLatest();
      root.applyCss();
      root.layout();
      assertFalse(button.isVisible(), "回到最新后按钮应隐藏");
      assertFalse(spinner.isVisible(), "按钮隐藏时转圈层也应隐藏");
      assertFalse(view.isJumpSpinnerAnimating(), "按钮隐藏后转圈动画必须停止");
    });
  }
}