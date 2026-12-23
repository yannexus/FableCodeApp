package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * 设置页只把当前分区挂进内容宿主。
 *
 * <p>五个分区页一次性全部进场景时，首次打开设置页的 CSS Pass 要 200ms+（Appearance 枚举
 * 系统字体、Agents 建表）。分区对象仍全部构造好，但只有当前页参与 CSS。</p>
 */
class SettingsPanePaneAttachmentTest {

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

  /** 任何时刻内容宿主只有一个分区页；切分区后换成对应的那一页。 */
  @Test
  void onlyActivePaneIsAttached() throws Exception {
    fx(() -> {
      SettingsPane pane = new SettingsPane(new AcpConfig(1, "", List.of()), "cfg.json", "logs");
      new Scene(new StackPane(pane), 1000, 700);
      pane.applyCss();
      pane.layout();

      Parent body = (Parent) pane.lookup(".fx-settings-body");
      assertNotNull(body, "content host not found");
      assertEquals(1, body.getChildrenUnmodifiable().size(),
          "只有当前分区页可以进内容宿主");
      Node first = body.getChildrenUnmodifiable().get(0);

      pane.showPane(SettingsPane.PANE_GIT);
      pane.applyCss();
      pane.layout();
      assertEquals(1, body.getChildrenUnmodifiable().size(),
          "切分区后仍只挂一页");
      Node second = body.getChildrenUnmodifiable().get(0);
      assertNotSame(first, second, "切到 Git 后应换成 Git 分区页");
      assertEquals(SettingsPane.PANE_GIT, pane.pane());

      pane.showPane(SettingsPane.PANE_APPEARANCE);
      pane.applyCss();
      pane.layout();
      assertSame(first, body.getChildrenUnmodifiable().get(0),
          "切回 Appearance 应挂回同一份分区页（状态不重建）");

      // 未打开过的分区不应被提前构造（Console 的等宽字体探测是首次打开的主要耗时）。
      try {
        java.lang.reflect.Field console = SettingsPane.class.getDeclaredField("consolePage");
        console.setAccessible(true);
        assertEquals(null, console.get(pane), "Console 分区页应延迟到首次打开时创建");
      } catch (ReflectiveOperationException e) {
        throw new AssertionError(e);
      }
    });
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