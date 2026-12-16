package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fablecode.settings.AppSettings;
import com.fableui.ui.components.FTextField;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 内置命令控制台：真实执行命令、采集输出、工作目录、历史、停止与清屏。 */
class WorkbenchConsoleViewTest {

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

  private static <T> T fxGet(Supplier<T> supplier) throws Exception {
    java.util.concurrent.atomic.AtomicReference<T> ref = new java.util.concurrent.atomic.AtomicReference<>();
    fx(() -> ref.set(supplier.get()));
    return ref.get();
  }

  private static void waitFor(String what, BooleanSupplier condition) throws Exception {
    long deadline = System.currentTimeMillis() + 12_000;
    while (System.currentTimeMillis() < deadline) {
      if (fxGet(condition::getAsBoolean)) {
        return;
      }
      Thread.sleep(60);
    }
    assertTrue(fxGet(condition::getAsBoolean), "等待超时：" + what);
  }

  private static boolean windows() {
    return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
  }

  private static String echoCommand() {
    return windows()
        ? "Write-Output console-ok; (Get-Location).Path"
        : "printf 'console-ok\\n'; pwd";
  }

  private static String sleepCommand() {
    return windows() ? "Start-Sleep -Seconds 30" : "sleep 30";
  }

  private static String allOutput(Node pane) {
    StringBuilder text = new StringBuilder();
    for (Node node : pane.lookupAll(".fx-console-line")) {
      if (node instanceof Label label) {
        text.append(label.getText()).append('\n');
      }
    }
    return text.toString();
  }

  @Test
  void commandForWrapsPlatformShell() {
    List<String> win = WorkbenchConsoleView.commandFor("echo hi", "Windows 11",
        AppSettings.Console.SHELL_WINDOWS_POWERSHELL);
    assertEquals("powershell.exe", win.get(0));
    assertTrue(win.contains("-Command"));
    assertTrue(win.get(win.size() - 1).contains("echo hi"));
    assertEquals("pwsh", WorkbenchConsoleView.commandFor("echo hi", "Windows 11",
        AppSettings.Console.SHELL_PWSH).get(0));
    assertEquals(List.of("/bin/sh", "-c", "echo hi"),
        WorkbenchConsoleView.commandFor("echo hi", "Linux", AppSettings.Console.SHELL_PWSH));
    assertEquals("auto", new AppSettings.Console(" ", 0, "weird").shell());
    assertEquals(24, new AppSettings.Console("x", 99, "pwsh").fontSize());
    assertEquals("JetBrains Mono", new AppSettings.Console(" JetBrains Mono ", 12, "pwsh")
        .fontFamily());
  }

  @Test
  void consoleSettingsApplyFontAndIntegratedInput() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-font");
    WorkbenchConsoleView[] holder = new WorkbenchConsoleView[1];
    Node[] paneHolder = new Node[1];
    fx(() -> {
      WorkbenchConsoleView view = new WorkbenchConsoleView(() -> workspace,
          () -> new AppSettings.Console("JetBrains Mono", 15, AppSettings.Console.SHELL_PWSH));
      Node pane = view.build();
      StackPane root = new StackPane(pane);
      new Scene(root, 900, 300);
      root.applyCss();
      root.layout();
      holder[0] = view;
      paneHolder[0] = pane;
    });
    Node pane = paneHolder[0];
    fx(() -> {
      FTextField input = (FTextField) pane.lookup(".fx-console-input");
      assertNotNull(input);
      assertTrue(input.getStyle().contains("15px"), "输入框应使用控制台字号：" + input.getStyle());
      assertTrue(input.getStyle().contains("JetBrains Mono"),
          "输入框应使用控制台字体：" + input.getStyle());
      Node inputRow = pane.lookup(".fx-console-input-row");
      assertNotNull(inputRow, "输入行应嵌在控制台内容里");
      Node scroll = pane.lookup(".fx-console-output-scroll");
      assertNotNull(scroll);
      assertTrue(isDescendant(scroll, inputRow), "输入行应在输出滚动容器内，与输出一体");
      assertEquals(null, pane.lookup(".fx-console-input-bar"), "不应再保留独立底部输入栏");
      assertEquals(null, pane.lookup(".fx-console-run-button"), "不应有 Run 按钮（Enter 执行）");
      assertEquals(null, pane.lookup(".fx-console-stop-button"), "不应有 Stop 按钮（Ctrl+C 停止）");
      assertEquals(null, pane.lookup(".fx-console-tools"), "不应有独立工具条，工作目录与命令同一行");
      Label prompt = (Label) pane.lookup(".fx-console-prompt");
      assertNotNull(prompt);
      assertTrue(prompt.getStyle().contains("15px"), "提示符应跟随控制台字号");
      assertTrue(prompt.getText().contains(workspace.getFileName().toString()),
          "提示符应在同一行显示工作目录：" + prompt.getText());

      holder[0].applySettings(new AppSettings.Console("Consolas", 18, "powershell"));
      assertTrue(input.getStyle().contains("18px"), "应用设置后输入框字号应立即更新");
      assertTrue(input.getStyle().contains("Consolas"), "应用设置后输入框字体应立即更新");
      assertTrue(prompt.getStyle().contains("Consolas"), "应用设置后提示符字体应立即更新");
    });
  }

  /** 多开：ConsoleDeck 可新建 / 切换独立会话，且新会话可直接由内部运行触发执行。 */
  @Test
  void deckSupportsMultipleSessionsAndRunsInNewSession() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-deck");
    ConsoleDeck[] deckHolder = new ConsoleDeck[1];
    Node[] rootHolder = new Node[1];
    fx(() -> {
      ConsoleDeck deck = new ConsoleDeck(() -> workspace, null, null);
      Node node = deck.build();
      StackPane root = new StackPane(node);
      new Scene(root, 900, 320);
      root.applyCss();
      root.layout();
      deckHolder[0] = deck;
      rootHolder[0] = node;
    });
    ConsoleDeck deck = deckHolder[0];
    Node rootNode = rootHolder[0];
    fx(() -> {
      assertEquals(1, deck.sessionCount(), "初始应有一个控制台会话");
      deck.newSession();
      assertEquals(2, deck.sessionCount(), "应能新建第二个控制台会话");
      assertEquals(2, rootNode.lookupAll(".fx-console-session-tab").size(),
          "每个会话应有独立标签");
    });
    fx(() -> deck.runInNewSession(echoCommand()));
    assertEquals(3, fxGet(deck::sessionCount), "内部运行应新开一个会话");
    waitFor("新会话输出", () -> allOutput(deck.activeView().node()).contains("console-ok")
        && !deck.activeView().isRunning());
    fx(() -> {
      Button add = (Button) rootNode.lookup(".fx-console-session-add");
      assertNotNull(add, "会话条应有新建按钮");
      deck.close();
    });
  }

  /** 判断 node 是否位于 ancestor 子树内。 */
  private static boolean isDescendant(Node ancestor, Node node) {
    for (Node current = node; current != null; current = current.getParent()) {
      if (current == ancestor) {
        return true;
      }
    }
    return false;
  }

  @Test
  void runsCommandInWorkspaceAndKeepsHistory() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-ws");
    WorkbenchConsoleView[] holder = new WorkbenchConsoleView[1];
    Node[] paneHolder = new Node[1];
    fx(() -> {
      WorkbenchConsoleView view = new WorkbenchConsoleView(() -> workspace);
      Node pane = view.build();
      StackPane root = new StackPane(pane);
      new Scene(root, 900, 300);
      root.applyCss();
      root.layout();
      holder[0] = view;
      paneHolder[0] = pane;
    });
    WorkbenchConsoleView view = holder[0];
    Node pane = paneHolder[0];
    String command = echoCommand();

    fx(() -> {
      FTextField input = (FTextField) pane.lookup(".fx-console-input");
      assertNotNull(input, "控制台应有命令输入框");
      input.setText(command);
      input.getOnAction().handle(new ActionEvent());
      assertTrue(view.isRunning(), "回车执行后应进入运行态");
    });

    waitFor("命令输出与退出码", () -> {
      String output = allOutput(pane);
      return output.contains("console-ok")
          && output.contains("Process exited with code 0")
          && !view.isRunning();
    });
    String output = fxGet(() -> allOutput(pane));
    assertTrue(output.contains("> " + command), "应回显用户命令：" + output);
    List<String> lines = output.lines().toList();
    Path normalizedWorkspace = workspace.toAbsolutePath().normalize();
    assertTrue(lines.stream().anyMatch(line -> {
      try {
        return Path.of(line.trim()).toAbsolutePath().normalize().equals(normalizedWorkspace);
      } catch (RuntimeException notPath) {
        return false;
      }
    }), "命令应在工作区目录执行：" + output);

    // 内置 clear 命令清屏，历史仍可 ↑ 调回（clear 本身也记入历史）。
    fx(() -> {
      FTextField input = (FTextField) pane.lookup(".fx-console-input");
      input.setText("clear");
      input.getOnAction().handle(new ActionEvent());
      assertEquals(0, pane.lookupAll(".fx-console-line").size(), "clear 后输出区应为空");
      input.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP,
          false, false, false, false));
      assertEquals("clear", input.getText(), "↑ 应先调出上一条 clear");
      input.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.UP,
          false, false, false, false));
      assertEquals(command, input.getText(), "↑ 应能继续调出更早的命令");
      input.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN,
          false, false, false, false));
      assertEquals("clear", input.getText(), "↓ 应回到下一条历史");
      input.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DOWN,
          false, false, false, false));
      assertEquals("", input.getText(), "↓ 应回到空草稿");
    });
  }

  @Test
  void ctrlCTerminatesRunningCommand() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-stop");
    WorkbenchConsoleView[] holder = new WorkbenchConsoleView[1];
    Node[] paneHolder = new Node[1];
    fx(() -> {
      WorkbenchConsoleView view = new WorkbenchConsoleView(() -> workspace);
      Node pane = view.build();
      StackPane root = new StackPane(pane);
      new Scene(root, 900, 300);
      root.applyCss();
      root.layout();
      holder[0] = view;
      paneHolder[0] = pane;
    });
    WorkbenchConsoleView view = holder[0];
    Node pane = paneHolder[0];

    fx(() -> {
      FTextField input = (FTextField) pane.lookup(".fx-console-input");
      input.setText(sleepCommand());
      input.getOnAction().handle(new ActionEvent());
      assertTrue(view.isRunning(), "长命令应处于运行态");
      input.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C,
          false, true, false, false));
    });

    waitFor("Ctrl+C 停止命令", () -> !view.isRunning()
        && allOutput(pane).contains("Process stopped"));
  }
}