package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 抽屉最大化：撑满中央区替换页签区域，再次点击还原；打开新会话自动沉底。 */
class WorkbenchDrawerMaximizeTest {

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
    task.get(20, TimeUnit.SECONDS);
  }

  @Test
  void maximizeFillsCenterAndOpeningSessionSinksBack() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("console");
      try {
        StackPane root = new StackPane(workbench);
        new Scene(root, 1440, 900);
        workbench.openDrawer(Workbench.DRAWER_CONSOLE);
        root.applyCss();
        root.layout();

        VBox center = (VBox) workbench.lookup(".fx-center");
        assertNotNull(center);
        Node tabBar = center.getChildren().get(0);
        Node tabArea = center.getChildren().get(1);
        Node drawer = workbench.lookup(".f-drawer");
        assertNotNull(drawer);
        Button maximize = (Button) workbench.lookup(".fx-drawer-maximize");
        assertNotNull(maximize, "抽屉工具栏应有最大化按钮");
        assertTrue(tabArea.isVisible() && tabArea.isManaged(), "默认抽屉在底部，页签内容区可见");
        double dockedHeight = drawer.getBoundsInParent().getHeight();

        maximize.fire();
        assertTrue(workbench.isDrawerMaximized());
        assertFalse(tabBar.isManaged(), "最大化时页签栏应隐藏");
        assertFalse(tabArea.isVisible(), "最大化时页签内容区应隐藏");
        assertFalse(tabArea.isManaged(), "隐藏的页签内容区不占位");
        root.applyCss();
        root.layout();
        assertTrue(drawer.getBoundsInParent().getHeight() >= center.getHeight() - 1.0,
            "最大化后抽屉应撑满中央区：drawer=" + drawer.getBoundsInParent().getHeight()
                + " center=" + center.getHeight());
        assertTrue(drawer.getBoundsInParent().getMinY() <= 1.0,
            "最大化后抽屉应从中央区顶部开始：" + drawer.getBoundsInParent());

        maximize.fire();
        assertFalse(workbench.isDrawerMaximized());
        assertTrue(tabArea.isVisible() && tabArea.isManaged(), "再次点击应还原页签内容区");
        root.applyCss();
        root.layout();
        assertEquals(dockedHeight, drawer.getBoundsInParent().getHeight(), 1.0,
            "还原后抽屉应回到最大化前的高度");

        maximize.fire();
        assertTrue(workbench.isDrawerMaximized());
        root.applyCss();
        root.layout();
        workbench.newSession();
        assertFalse(workbench.isDrawerMaximized(), "打开新会话时抽屉应自动沉底");
        assertTrue(tabArea.isVisible() && tabArea.isManaged(), "沉底后页签区域恢复显示");
        root.applyCss();
        root.layout();
        assertTrue(drawer.getBoundsInParent().getHeight() < center.getHeight() / 2,
            "沉底后抽屉回到中央区底部：" + drawer.getBoundsInParent());
      } finally {
        workbench.close();
      }
    });
  }

  /** 最大化 Console 时双击已经在当前页签打开的会话，主区域仍应恢复并显示该会话。 */
  @Test
  void openingAlreadyActiveSessionSinksMaximizedDrawer() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("console");
      try {
        StackPane root = new StackPane(workbench);
        new Scene(root, 1440, 900);
        workbench.openDrawer(Workbench.DRAWER_CONSOLE);
        root.applyCss();
        root.layout();

        VBox center = (VBox) workbench.lookup(".fx-center");
        assertNotNull(center);
        Node tabBar = center.getChildren().get(0);
        Node tabArea = center.getChildren().get(1);
        workbench.newSession();
        SessionPane pane = workbench.activeSessionPaneForTest();
        assertNotNull(pane, "新建会话后应有激活的会话页");
        pane.setSessionId("ses-drawer-open");

        Button maximize = (Button) workbench.lookup(".fx-drawer-maximize");
        assertNotNull(maximize);
        maximize.fire();
        assertTrue(workbench.isDrawerMaximized());
        assertFalse(tabBar.isManaged());
        assertFalse(tabArea.isVisible());

        workbench.openSessionFromList(new WorkbenchModel.Session(
            "ses-drawer-open", pane.sessionTitle(), "OpenCode", "Just now",
            WorkbenchModel.SessionState.IDLE));
        assertFalse(workbench.isDrawerMaximized(), "重开当前已选中的会话页签时抽屉应沉底");
        assertTrue(tabArea.isVisible() && tabArea.isManaged(), "主区域应恢复显示会话视图");
        assertTrue(tabBar.isVisible() && tabBar.isManaged(), "页签栏应恢复显示");
      } finally {
        workbench.close();
      }
    });
  }

  /** 最大化 / 还原 Console 后应把焦点交回输入框并把光标放到输入末尾。 */
  @Test
  void maximizeAndRestoreRefocusConsoleInput() throws Exception {
    Workbench[] workbenchHolder = new Workbench[1];
    Button[] maximizeHolder = new Button[1];
    fx(() -> {
      Workbench workbench = new Workbench("console");
      StackPane root = new StackPane(workbench);
      new Scene(root, 1440, 900);
      workbench.openDrawer(Workbench.DRAWER_CONSOLE);
      root.applyCss();
      root.layout();
      var input = (com.fableui.ui.components.FTextField) workbench.lookup(".fx-console-input");
      assertNotNull(input, "Console 应存在输入框");
      input.setText("draft");
      input.positionCaret(0);
      workbenchHolder[0] = workbench;
      maximizeHolder[0] = (Button) workbench.lookup(".fx-drawer-maximize");
      workbench.getProperties().put("consoleInput", input);
    });
    // 等待 focusInput 里的 Platform.runLater 执行。
    fx(() -> {});
    fx(() -> {
      maximizeHolder[0].fire();
      assertTrue(workbenchHolder[0].isDrawerMaximized());
    });
    fx(() -> {});
    fx(() -> {
      var input = (com.fableui.ui.components.FTextField)
          workbenchHolder[0].getProperties().get("consoleInput");
      assertEquals(5, input.getCaretPosition(), "最大化后光标应回到 Console 输入框末尾");
      input.positionCaret(0);
      maximizeHolder[0].fire();
      assertFalse(workbenchHolder[0].isDrawerMaximized());
    });
    fx(() -> {});
    fx(() -> {
      var input = (com.fableui.ui.components.FTextField)
          workbenchHolder[0].getProperties().get("consoleInput");
      assertEquals(5, input.getCaretPosition(), "还原后光标应回到 Console 输入框末尾");
      workbenchHolder[0].close();
    });
  }
}