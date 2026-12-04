package com.fablecode.ui.conversation;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 滚动期间给消息节点开位图缓存，停止滚动后解除。
 *
 * <p>会话列是普通 VBox，滚动时每个可见节点都要重新栅格化文字；按节点开
 * {@code CacheHint.SPEED} 后滚动帧只移动已有纹理。缓存必须在停止滚动后解除，
 * 否则高 DPI 下文字会一直用缓存纹理（发虚）。</p>
 */
class ConversationScrollCacheTest {

  /** 初始化 JavaFX 工具包（离屏）。 */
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

  /** 滚动时节点带缓存，停止 160ms 后全部解除。 */
  @Test
  void scrollingCachesNodesAndIdleReleases() throws Exception {
    AtomicReference<ConversationView> ref = new AtomicReference<>();

    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 260);
      view.setItems(IntStream.range(0, 50)
          .mapToObj(i -> (ConversationItem) ChatMessage.agent("History " + i, "line\n".repeat(6)))
          .toList());
      root.applyCss();
      root.layout();
      ref.set(view);
    });
    fx(() -> {
    });

    fx(() -> {
      ConversationView view = ref.get();
      ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
      VBox thread = (VBox) view.lookup(".fx-thread");
      assertFalse(anyCached(thread), "初始不应有缓存节点");
      scroll.setVvalue(0.4);
      assertTrue(anyCached(thread), "滚动时应给消息节点开缓存");
    });

    // 停止滚动：等过 160ms 的停表 + 若干脉冲。
    Thread.sleep(400);

    fx(() -> {
      VBox thread = (VBox) ref.get().lookup(".fx-thread");
      assertFalse(anyCached(thread), "停止滚动后应解除缓存");
    });
  }

  /** 消息列里是否有节点处于缓存态。 */
  private static boolean anyCached(VBox thread) {
    for (Node node : thread.getChildren()) {
      if (node.isCache()) {
        return true;
      }
    }
    return false;
  }

  /** 在 JavaFX 线程执行断言。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }
}