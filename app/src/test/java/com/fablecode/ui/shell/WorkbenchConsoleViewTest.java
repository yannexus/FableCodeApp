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
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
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

  /** 多开：ConsoleDeck 可新建 / 切换独立会话；空闲时「Run」复用当前会话，不反复新增页签。 */
  @Test
  void deckSupportsMultipleSessionsAndReusesIdleSession() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-deck");
    ConsoleDeck[] deckHolder = new ConsoleDeck[1];
    Node[] rootHolder = new Node[1];
    fx(() -> {
      ConsoleDeck deck = new ConsoleDeck(() -> workspace, null, null, ConsoleDeck.Backend.LEGACY);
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
    fx(() -> deck.runInConsole(echoCommand()));
    assertEquals(2, fxGet(deck::sessionCount), "空闲的当前会话应直接复用，不新增页签");
    waitFor("新会话输出", () -> allOutput(deck.activeView().node()).contains("console-ok")
        && !deck.activeView().isRunning());
    fx(() -> {
      Button add = (Button) rootNode.lookup(".fx-console-session-add");
      assertNotNull(add, "会话条应有新建按钮");
      deck.close();
    });
  }

  /** Console 页签右键可强行停止运行中的命令；仅剩一个会话时也有关闭按钮，关闭后自动补新会话。 */
  @Test
  void consoleTabMenuStopsRunningCommandAndSingleTabCanClose() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-tab-menu");
    ConsoleDeck[] deckHolder = new ConsoleDeck[1];
    Node[] rootHolder = new Node[1];
    fx(() -> {
      ConsoleDeck deck = new ConsoleDeck(() -> workspace, null, null, ConsoleDeck.Backend.LEGACY);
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
      Button close = (Button) rootNode.lookup(".fx-console-session-close");
      assertNotNull(close, "会话条应有闭合按钮");
      assertTrue(close.isVisible() && close.isManaged(), "仅剩一个 Console 页签时也应显示关闭按钮");

      FTextField input = (FTextField) deck.activeView().node().lookup(".fx-console-input");
      input.setText(sleepCommand());
      input.getOnAction().handle(new ActionEvent());
      assertTrue(deck.activeView().isRunning(), "长命令应处于运行态");

      Button tab = (Button) rootNode.lookup(".fx-console-session-tab");
      javafx.geometry.Point2D point = tab.localToScene(2, 2);
      tab.fireEvent(new javafx.scene.input.ContextMenuEvent(
          javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
          point.getX(), point.getY(), 100, 100, false, null));
      rootNode.getScene().getRoot().applyCss();
      rootNode.getScene().getRoot().layout();
      List<com.fableui.ui.components.PopoverItem> menu =
          rootNode.getScene().getRoot().lookupAll(".f-popover-item").stream()
              .filter(com.fableui.ui.components.PopoverItem.class::isInstance)
              .map(com.fableui.ui.components.PopoverItem.class::cast)
              .toList();
      var stop = menu.stream()
          .filter(item -> item.label().getText() != null
              && item.label().getText().contains("Stop current command"))
          .findFirst().orElseThrow(() -> new AssertionError("右键菜单应包含 Stop current command"));
      assertFalse(stop.isDisabled(), "运行中 Stop current command 应可用");
      assertTrue(menu.stream().anyMatch(item -> item.label().getText() != null
          && item.label().getText().contains("Close console")), "右键菜单应包含 Close console");
      stop.fire();
    });

    waitFor("右键停止命令", () -> !deck.activeView().isRunning()
        && allOutput(deck.activeView().node()).contains("Process stopped"));

    fx(() -> {
      Button close = (Button) rootNode.lookup(".fx-console-session-close");
      assertNotNull(close);
      close.fire();
      assertEquals(1, deck.sessionCount(), "关闭唯一会话后应自动补一个空控制台");
      Button replacement = (Button) rootNode.lookup(".fx-console-session-tab");
      assertNotNull(replacement);
      assertTrue(replacement.getText().contains("2"), "补出的新会话应使用新编号：" + replacement.getText());
      deck.close();
    });
  }

  /** Console 页签右键可 Close others（保留当前）与 Close all（清空后补新会话）。 */
  @Test
  void consoleTabMenuClosesOthersAndAll() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-close-menu");
    ConsoleDeck[] deckHolder = new ConsoleDeck[1];
    Node[] rootHolder = new Node[1];
    fx(() -> {
      ConsoleDeck deck = new ConsoleDeck(() -> workspace, null, null, ConsoleDeck.Backend.LEGACY);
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
      deck.newSession();
      deck.newSession();
      assertEquals(3, deck.sessionCount());

      Button tab2 = rootNode.lookupAll(".fx-console-session-tab").stream()
          .filter(Button.class::isInstance)
          .map(Button.class::cast)
          .filter(button -> button.getText().contains("2"))
          .findFirst().orElseThrow(() -> new AssertionError("找不到 Console 2 页签"));
      List<com.fableui.ui.components.PopoverItem> menu = openSessionMenu(rootNode, tab2);
      var closeOthers = findMenuItem(menu, "Close others");
      assertFalse(closeOthers.isDisabled(), "多个会话时 Close others 应可用");
      closeOthers.fire();

      assertEquals(1, deck.sessionCount(), "Close others 只保留当前会话");
      Button remaining = (Button) rootNode.lookup(".fx-console-session-tab");
      assertNotNull(remaining);
      assertEquals("Console 2", remaining.getText());

      List<com.fableui.ui.components.PopoverItem> menuAfter = openSessionMenu(rootNode, remaining);
      var closeAll = findMenuItem(menuAfter, "Close all");
      closeAll.fire();
      assertEquals(1, deck.sessionCount(), "Close all 后自动补一个空控制台");
      Button replacement = (Button) rootNode.lookup(".fx-console-session-tab");
      assertNotNull(replacement);
      assertEquals("Console 4", replacement.getText());
      deck.close();
    });
  }

  /** 会话过多时页签条横向滚动、显示溢出箭头，选中 / 新建页签会自动滚进视口。 */
  @Test
  void consoleSessionBarScrollsAndRevealsActiveTabOnOverflow() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-overflow");
    ConsoleDeck[] deckHolder = new ConsoleDeck[1];
    Node[] rootHolder = new Node[1];
    fx(() -> {
      ConsoleDeck deck = new ConsoleDeck(() -> workspace, null, null, ConsoleDeck.Backend.LEGACY);
      Node node = deck.build();
      StackPane root = new StackPane(node);
      new Scene(root, 190, 260);
      root.applyCss();
      root.layout();
      deckHolder[0] = deck;
      rootHolder[0] = node;
    });
    ConsoleDeck deck = deckHolder[0];
    Node rootNode = rootHolder[0];

    fx(() -> {
      for (int i = 0; i < 9; i++) {
        deck.newSession();
      }
      assertEquals(10, deck.sessionCount());
      // 无窗口的场景不会自动触发 pulse 布局，手动布局以得到真实视口与页签条宽度。
      rootNode.getScene().getRoot().applyCss();
      rootNode.getScene().getRoot().layout();
    });

    waitFor("末尾会话自动滚进视口并显示左翻箭头", () -> {
      ScrollPane scroll = (ScrollPane) rootNode.lookup(".fx-console-session-scroll");
      Node left = rootNode.lookup(".fx-console-session-overflow-left");
      return scroll != null && left != null && scroll.getHvalue() > 0.9 && left.isVisible();
    });

    fx(() -> {
      ScrollPane scroll = (ScrollPane) rootNode.lookup(".fx-console-session-scroll");
      Button left = (Button) rootNode.lookup(".fx-console-session-overflow-left");
      left.fire();
      assertTrue(scroll.getHvalue() < 1.0, "点击左箭头应向左滚动");
      Node right = rootNode.lookup(".fx-console-session-overflow-right");
      assertNotNull(right);
      assertTrue(right.isVisible(), "向左滚动后右侧应显示右翻箭头");
      deck.close();
    });
  }

  /** 在某会话页签上派发右键事件并返回弹出的菜单项。 */
  private static List<com.fableui.ui.components.PopoverItem> openSessionMenu(Node rootNode, Button tab) {
    javafx.geometry.Point2D point = tab.localToScene(2, 2);
    tab.fireEvent(new javafx.scene.input.ContextMenuEvent(
        javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
        point.getX(), point.getY(), 100, 100, false, null));
    rootNode.getScene().getRoot().applyCss();
    rootNode.getScene().getRoot().layout();
    return rootNode.getScene().getRoot().lookupAll(".f-popover-item").stream()
        .filter(com.fableui.ui.components.PopoverItem.class::isInstance)
        .map(com.fableui.ui.components.PopoverItem.class::cast)
        .toList();
  }

  /** 按标签文本找右键菜单项。 */
  private static com.fableui.ui.components.PopoverItem findMenuItem(
      List<com.fableui.ui.components.PopoverItem> menu, String label) {
    return menu.stream()
        .filter(item -> item.label().getText() != null && item.label().getText().contains(label))
        .findFirst().orElseThrow(() -> new AssertionError("右键菜单缺少 " + label));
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
  void directoryChangeTargetParsesCdCommands() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-cd").toAbsolutePath().normalize();
    Path sub = Files.createDirectories(workspace.resolve("sub dir")).toAbsolutePath().normalize();
    assertEquals(sub, WorkbenchConsoleView.directoryChangeTarget("cd \"sub dir\"", workspace,
        "Windows 11"));
    assertEquals(sub, WorkbenchConsoleView.directoryChangeTarget("Set-Location -Path \"sub dir\"",
        workspace, "Windows 11"));
    assertEquals(sub, WorkbenchConsoleView.directoryChangeTarget("sl 'sub dir'",
        workspace, "Windows 11"));
    assertEquals(workspace, WorkbenchConsoleView.directoryChangeTarget("cd ..", sub, "Windows 11"));
    assertEquals(null, WorkbenchConsoleView.directoryChangeTarget("cd sub dir", workspace,
        "Windows 11"));
    assertEquals(null, WorkbenchConsoleView.directoryChangeTarget("cd missing", workspace,
        "Windows 11"));
    assertEquals(null, WorkbenchConsoleView.directoryChangeTarget("cd sub && pwd", workspace,
        "Windows 11"));
    assertEquals(null, WorkbenchConsoleView.directoryChangeTarget("echo hi", workspace,
        "Windows 11"));
    Path home = Path.of(System.getProperty("user.home")).toAbsolutePath().normalize();
    if (Files.isDirectory(home)) {
      assertEquals(home, WorkbenchConsoleView.directoryChangeTarget("cd", workspace, "Windows 11"));
    }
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
    Path realWorkspace = workspace.toRealPath();
    assertTrue(lines.stream().anyMatch(line -> {
      try {
        return Path.of(line.trim()).toRealPath().equals(realWorkspace);
      } catch (Exception notPath) {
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

  /** 行模式控制台：cd 后会话当前目录和后续命令执行目录都必须切到目标子目录。 */
  @Test
  void cdPersistsAcrossCommandsInLegacyConsole() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-cd-run");
    Path sub = Files.createDirectories(workspace.resolve("scripts"));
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
      input.setText("cd scripts");
      input.getOnAction().handle(new ActionEvent());
    });
    waitFor("cd 后提示符切换目录", () -> {
      Label prompt = (Label) pane.lookup(".fx-console-prompt");
      return !view.isRunning() && prompt.getText().contains("scripts")
          && allOutput(pane).contains("Process exited with code 0");
    });

    fx(() -> {
      FTextField input = (FTextField) pane.lookup(".fx-console-input");
      input.setText(echoCommand());
      input.getOnAction().handle(new ActionEvent());
    });
    waitFor("后续命令在子目录执行", () -> !view.isRunning()
        && allOutput(pane).contains("console-ok"));
    String output = fxGet(() -> allOutput(pane));
    Path realSub = sub.toRealPath();
    assertTrue(output.lines().anyMatch(line -> {
      try {
        return Path.of(line.trim()).toRealPath().equals(realSub);
      } catch (Exception notPath) {
        return false;
      }
    }), "cd 后后续命令应在子目录执行：" + output);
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
      // 输入行已隐藏、焦点在面板上：Ctrl+C 事件应在面板层被接住并终止命令。
      pane.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C,
          false, true, false, false));
    });

    waitFor("Ctrl+C 停止命令", () -> !view.isRunning()
        && allOutput(pane).contains("Process stopped"));
  }

  /** 输出里的 ANSI 颜色控制序列应被剥掉，界面只显示纯文本。 */
  @Test
  void stripsAnsiEscapeSequencesFromProcessOutput() {
    assertEquals("Source", WorkbenchConsoleView.stripAnsi("\u001B[32;1mSource\u001B[0m"));
    assertEquals("hi: 术语 'hi' 不会被识别为 cmdlet。",
        WorkbenchConsoleView.stripAnsi(
            "\u001B[31;1mhi: \u001B[31;1m术语 'hi' 不会被识别为 cmdlet。\u001B[0m"));
    assertEquals("plain", WorkbenchConsoleView.stripAnsi("plain"));
    assertEquals("", WorkbenchConsoleView.stripAnsi("\u001B[0m"));
  }

  /** 初始提示符行（尚未执行任何命令）也应能拖选复制；运行中隐藏提示符行，结束后再显示。 */
  @Test
  void promptRowSelectableAndHiddenWhileRunning() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-prompt");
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
      Label prompt = (Label) pane.lookup(".fx-console-prompt");
      assertNotNull(prompt);
      Bounds bounds = prompt.localToScene(prompt.getBoundsInLocal());
      assertTrue(bounds.getWidth() > 0 && bounds.getHeight() > 0, "提示符应有布局尺寸");
      double y = (bounds.getMinY() + bounds.getMaxY()) / 2.0;
      javafx.event.Event.fireEvent(prompt, mouse(MouseEvent.MOUSE_PRESSED, bounds.getMinX() + 1, y));
      javafx.event.Event.fireEvent(prompt, mouse(MouseEvent.MOUSE_DRAGGED, bounds.getMaxX() - 1, y));
      javafx.event.Event.fireEvent(prompt, mouse(MouseEvent.MOUSE_RELEASED, bounds.getMaxX() - 1, y));
      String selected = view.textSelection().selectedText();
      assertFalse(selected.isBlank(), "初始提示符行应可拖选：" + view.textSelection().debugState());
      assertTrue(selected.contains(workspace.getFileName().toString()),
          "应能选中提示符文字：selected=" + selected + " prompt=" + prompt.getText());
    });

    fx(() -> {
      FTextField input = (FTextField) pane.lookup(".fx-console-input");
      Node inputRow = pane.lookup(".fx-console-input-row");
      assertTrue(inputRow.isVisible(), "空闲时应显示提示符输入行");
      input.setText(sleepCommand());
      input.getOnAction().handle(new ActionEvent());
      assertTrue(view.isRunning(), "长命令应处于运行态");
      assertFalse(inputRow.isVisible(), "命令运行期间不应提前显示下一轮起始提示符行");
      assertFalse(inputRow.isManaged(), "隐藏的提示符行不应占位");
      pane.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C,
          false, true, false, false));
    });
    waitFor("停止后恢复提示符行", () -> !view.isRunning());
    fx(() -> assertTrue(pane.lookup(".fx-console-input-row").isVisible(),
        "命令结束后应恢复显示新的提示符行"));
  }

  /** 控制台右键（无选区也可）应弹出 Clear 菜单并清空输出。 */
  @Test
  void rightClickMenuProvidesClear() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-menu");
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
      input.setText(echoCommand());
      input.getOnAction().handle(new ActionEvent());
    });
    waitFor("命令输出", () -> !view.isRunning() && allOutput(pane).contains("console-ok"));

    fx(() -> {
      Label line = (Label) pane.lookup(".fx-console-line");
      assertNotNull(line, "应有一条输出行");
      view.textSelection().clear();
      javafx.geometry.Point2D point = line.localToScene(2, 2);
      line.fireEvent(new javafx.scene.input.ContextMenuEvent(
          javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED,
          point.getX(), point.getY(), point.getX(), point.getY(), false, null));
      List<com.fableui.ui.components.PopoverItem> items = view.textSelection().menu().items();
      assertFalse(items.isEmpty(), "右键控制台应弹出菜单");
      assertTrue(items.stream().anyMatch(item -> item.label().getText() != null
          && item.label().getText().toLowerCase(Locale.ROOT).contains("clear")),
          "右键菜单应包含 Clear：" + items.stream().map(item -> item.label().getText()).toList());
      items.get(0).fire();
      assertTrue(allOutput(pane).isBlank(), "点击 Clear 后输出区应清空");
      view.textSelection().menu().hide();
    });
  }

  /** 点击输出区 / 空白区域应把焦点交回输入框（不一定非要精准点到输入行）。 */
  @Test
  void clickingConsoleAreaFocusesInput() throws Exception {
    Path workspace = Files.createTempDirectory("fablecode-console-click-focus");
    WorkbenchConsoleView[] viewHolder = new WorkbenchConsoleView[1];
    Node[] paneHolder = new Node[1];
    fx(() -> {
      WorkbenchConsoleView view = new WorkbenchConsoleView(() -> workspace);
      Node pane = view.build();
      StackPane root = new StackPane(pane);
      new Scene(root, 900, 300);
      root.applyCss();
      root.layout();
      viewHolder[0] = view;
      paneHolder[0] = pane;
    });
    Node pane = paneHolder[0];
    fx(() -> {
      FTextField input = (FTextField) pane.lookup(".fx-console-input");
      Node rows = pane.lookup(".fx-console-rows");
      assertNotNull(input);
      assertNotNull(rows);
      input.setText("draft");
      input.positionCaret(0);
      javafx.event.Event.fireEvent(rows, mouse(MouseEvent.MOUSE_CLICKED, 20, 20));
      assertEquals(5, input.getCaretPosition(), "点击输出区域后光标应放到输入末尾");

      input.positionCaret(0);
      javafx.event.Event.fireEvent(pane, mouse(MouseEvent.MOUSE_CLICKED, 800, 250));
      assertEquals(5, input.getCaretPosition(), "点击控制台空白区域后光标应放到输入末尾");
      viewHolder[0].close();
    });
  }

  private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
    return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
        false, false, false, false, true, false, false, false, false, true, null);
  }
}