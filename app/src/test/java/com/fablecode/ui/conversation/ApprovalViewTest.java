package com.fablecode.ui.conversation;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** 行内权限审批块的键值行排版回归：键标签与值内容保持同一水平中线。 */
class ApprovalViewTest {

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

  @Test
  void kvLabelAndValueShareSameVerticalCenter() throws Exception {
    runFx(() -> {
      ApprovalView view = new ApprovalView(new ApprovalRequest(
          "req-1", "Edit", "D:\\IdeaProjects\\FableCode\\demo.md", "", List.of(), 0));
      Scene scene = mount(view);

      List<Node> rows = scene.getRoot().lookupAll(".fx-approval-kv").stream().toList();
      assertEquals(2, rows.size(), "应包含 Tool / Target 两行键值");
      for (Node rowNode : rows) {
        Parent row = (Parent) rowNode;
        Label key = (Label) row.lookup(".fx-approval-key");
        assertNotNull(key, "每行应有键标签");
        Label value = null;
        for (Node child : row.getChildrenUnmodifiable()) {
          if (child instanceof Label label && label != key) {
            value = label;
            break;
          }
        }
        assertNotNull(value, "每行应有值文字");
        Bounds keyBounds = key.localToParent(key.getBoundsInLocal());
        Bounds valueBounds = value.localToParent(value.getBoundsInLocal());
        assertEquals(keyBounds.getCenterY(), valueBounds.getCenterY(), 0.5,
            "键标签与值文字应处于同一水平中线：" + key.getText() + " / " + value.getText());
      }
    });
  }

  private static Scene mount(Parent view) {
    Scene scene = new Scene(new StackPane(view), 700, 500);
    for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
        "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
      scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
    }
    scene.getRoot().applyCss();
    scene.getRoot().layout();
    return scene;
  }

  private static void runFx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }
}