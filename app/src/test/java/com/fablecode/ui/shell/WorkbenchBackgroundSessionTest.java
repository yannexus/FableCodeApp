package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fablecode.runtime.AppPaths;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.FTabBar;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 关闭运行中的会话页签：会话转入后台继续运行，重开时原样接回，空闲后释放。 */
class WorkbenchBackgroundSessionTest {

  private String previousProject;
  private String previousHome;
  private Path workspace;
  private Workbench workbench;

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

  @BeforeEach
  void setUp() throws Exception {
    previousProject = System.getProperty(AppPaths.PROJECT_PROPERTY);
    previousHome = System.getProperty("fablecode.home");
    workspace = Files.createTempDirectory("fablecode-bg-session-ws");
    Path home = Files.createTempDirectory("fablecode-bg-session-home");
    System.setProperty(AppPaths.PROJECT_PROPERTY, workspace.toString());
    System.setProperty("fablecode.home", home.toString());
    fx(() -> {
      workbench = new Workbench("");
      StackPane root = new StackPane(workbench);
      Scene scene = new Scene(root, 1280, 800);
      root.applyCss();
      root.layout();
    });
  }

  @AfterEach
  void tearDown() throws Exception {
    if (workbench != null) {
      fx(() -> workbench.close());
      workbench = null;
    }
    restoreProperty(AppPaths.PROJECT_PROPERTY, previousProject);
    restoreProperty("fablecode.home", previousHome);
  }

  private static void restoreProperty(String key, String value) {
    if (value == null) {
      System.clearProperty(key);
    } else {
      System.setProperty(key, value);
    }
  }

  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(30, TimeUnit.SECONDS);
  }

  @Test
  void runningSessionSurvivesTabCloseAndReattachesOnReopen() throws Exception {
    fx(() -> {
      workbench.newSession();
      FTabBar tabs = (FTabBar) workbench.lookup(".f-tab-bar");
      assertNotNull(tabs, "找不到页签栏");
      SessionPane pane = workbench.activeSessionPaneForTest();
      assertNotNull(pane, "新建会话后应有激活的会话页");
      String tabId = tabs.selectedItem().id();
      pane.setSessionId("ses-bg-1");
      pane.setState(SessionState.RUNNING);

      // 关闭运行中的页签：只移出页签栏，会话仍在后台运行，列表状态保持 Running。
      assertTrue(tabs.removeTab(tabId), "运行中的会话页签应允许关闭");
      assertEquals(0, tabs.tabs().size(), "页签应从页签栏移除");
      assertEquals(1, workbench.backgroundSessionCountForTest(), "运行中的会话应转入后台");
      assertEquals(SessionState.RUNNING, workbench.sessionStateForTest("ses-bg-1"),
          "后台会话在列表里应继续显示 Running");

      // 后台运行态变化（等待审批）仍同步到列表真源。
      pane.setState(SessionState.WAITING);
      assertEquals(SessionState.WAITING, workbench.sessionStateForTest("ses-bg-1"));

      // 从会话列表重新打开：复用同一页面/控制器，不新建页签、不丢现场。
      workbench.openSessionFromList(new Session("ses-bg-1", "后台会话", "OpenCode", "Just now",
          SessionState.WAITING));
      assertEquals(0, workbench.backgroundSessionCountForTest(), "重开后后台记录应被接回");
      assertEquals(1, tabs.tabs().size(), "重开应恢复原页签");
      assertEquals(tabId, tabs.selectedItem().id(), "应沿用原页签 id");
      assertSame(pane, workbench.activeSessionPaneForTest(), "应复用原来的会话页面");
      assertEquals("ses-bg-1", pane.sessionId(), "会话 id 不应丢失");

      // 再次关闭并在后台跑完后，过了宽限期应自动释放后台会话。
      assertTrue(tabs.removeTab(tabId));
      assertEquals(1, workbench.backgroundSessionCountForTest());
      pane.setState(SessionState.IDLE);
      assertEquals(SessionState.IDLE, workbench.sessionStateForTest("ses-bg-1"));
    });

    long deadline = System.currentTimeMillis() + 6000;
    while (System.currentTimeMillis() < deadline) {
      int[] count = new int[1];
      fx(() -> count[0] = workbench.backgroundSessionCountForTest());
      if (count[0] == 0) {
        return;
      }
      Thread.sleep(150);
    }
    fx(() -> assertEquals(0, workbench.backgroundSessionCountForTest(),
        "后台会话空闲后应自动释放"));
  }

  @Test
  void idleSessionClosesImmediatelyWithoutBackgroundRetention() throws Exception {
    fx(() -> {
      workbench.newSession();
      FTabBar tabs = (FTabBar) workbench.lookup(".f-tab-bar");
      SessionPane pane = workbench.activeSessionPaneForTest();
      String tabId = tabs.selectedItem().id();
      pane.setSessionId("ses-idle-1");
      pane.setState(SessionState.IDLE);

      assertTrue(tabs.removeTab(tabId));
      assertEquals(0, workbench.backgroundSessionCountForTest(), "空闲会话关闭不应留后台");
      assertFalse(tabs.tabs().stream().anyMatch(item -> tabId.equals(item.id())));
    });
  }
}