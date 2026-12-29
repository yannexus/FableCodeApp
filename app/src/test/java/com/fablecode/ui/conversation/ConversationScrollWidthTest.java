package com.fablecode.ui.conversation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fablecode.ui.TestStylesheets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 会话虚拟滚动容器宽度回归：首次在宽中央区布局后再被左右栏压窄，滚动条必须仍在会话页内。
 */
class ConversationScrollWidthTest {

  /** 启动 JavaFX 工具包（无窗口离屏布局即可）。 */
  @BeforeAll
  static void initFx() throws Exception {
    FutureTask<Void> ready = new FutureTask<>(() -> null);
    try {
      Platform.startup(ready);
    } catch (IllegalStateException alreadyStarted) {
      Platform.runLater(ready);
    }
    ready.get(15, TimeUnit.SECONDS);
  }

  /** 模拟启动时中央区先占满、随后左右栏恢复展开压窄中央区。 */
  @Test
  void scrollBarStaysInsideAfterConversationShrinks() throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      Scene scene = new Scene(root, 1960, 768);
      for (String css : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(TestStylesheets.url(css));
      }
      List<ConversationItem> items = new ArrayList<>();
      for (int i = 0; i < 40; i++) {
        items.add(ChatMessage.agent("History " + i, ""));
      }
      view.setItems(items);

      view.resize(1960, 768);
      view.applyCss();
      view.layout();
      ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
      assertEquals("ConversationVirtualSkin", scroll.getSkin().getClass().getSimpleName());
      Node bar = scroll.lookup(".scroll-bar:vertical");
      assertTrue(bar != null && bar.isVisible(), "首次宽布局后纵向滚动条应可见");

      // 左右栏恢复展开：中央区从 1960 压窄到 1275，滚动容器必须跟着缩回。
      view.resize(1275, 768);
      view.applyCss();
      view.layout();

      assertEquals(1275.0, scroll.getWidth(), 1.0, "滚动容器不能残留首次布局的宽度");
      Bounds barScene = bar.localToScene(bar.getLayoutBounds());
      assertTrue(bar.isVisible(), "压窄后纵向滚动条仍应可见");
      assertEquals(1275.0, barScene.getMaxX(), 1.0, "滚动条必须贴在会话页右缘内侧");
      assertEquals(1265.0, barScene.getMinX(), 1.0, "10px 滚动条不能被顶出会话页");
      return null;
    });
    Platform.runLater(task);
    task.get(30, TimeUnit.SECONDS);
  }
}