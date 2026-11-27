package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 设置页 Shell runner：Browse / Clear 只改草稿，Save changes 才落盘，Cancel 回滚。
 */
class SettingsPaneCommandRunnerTest {

  /** 初始化 JavaFX 工具包（离屏，不显示窗口）。 */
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

  /** 在 JavaFX 线程执行断言。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }

  /** 建一个带单个 Agent 的设置页。 */
  private static SettingsPane pane() {
    AcpConfig config = new AcpConfig(1, "a",
        List.of(new AgentProfile("a", "A", "a", List.of(), true, Map.of())));
    SettingsPane pane = new SettingsPane(config, "C:/acp.json", "C:/logs");
    new Scene(new StackPane(pane), 900, 640);
    pane.setAgentsState("normal");
    return pane;
  }

  /** 选择 runner 不落盘；Save changes 才调用 saver；Cancel 回到上次保存值。 */
  @Test
  void runnerStagesUntilSaveAndCancelReverts() throws Exception {
    fx(() -> {
      SettingsPane pane = pane();
      AtomicInteger saves = new AtomicInteger();
      AtomicReference<String> savedValue = new AtomicReference<>();
      pane.setAgentSaver((draft, overwrite) -> SettingsPane.SaveOutcome.SAVED);
      pane.setCommandRunnerSaver(value -> {
        saves.incrementAndGet();
        savedValue.set(value);
        return true;
      });
      pane.setCommandRunner("C:/old/pwsh.exe");

      pane.stageCommandRunner("C:/new/pwsh.exe");
      assertEquals(0, saves.get(), "Browse / Clear 只改草稿，不立即落盘");
      assertTrue(pane.hasUnsavedChanges());
      assertEquals("C:/new/pwsh.exe", pane.runnerValue());

      pane.saveAgents();
      assertEquals(1, saves.get(), "Save changes 统一落盘 runner");
      assertEquals("C:/new/pwsh.exe", savedValue.get());
      assertFalse(pane.hasUnsavedChanges());

      pane.stageCommandRunner("C:/another.exe");
      assertTrue(pane.hasUnsavedChanges());
      pane.revertDraft();
      assertEquals("C:/new/pwsh.exe", pane.runnerValue(), "Cancel 回滚到上次保存值");
      assertFalse(pane.hasUnsavedChanges());
    });
  }

  /** runner 落盘失败：保留草稿与未保存提示，Save 仍可重试。 */
  @Test
  void runnerSaveFailureKeepsPageDirty() throws Exception {
    fx(() -> {
      SettingsPane pane = pane();
      pane.setAgentSaver((draft, overwrite) -> SettingsPane.SaveOutcome.SAVED);
      pane.setCommandRunnerSaver(value -> false);
      pane.setCommandRunner("");

      pane.stageCommandRunner("C:/broken.exe");
      pane.saveAgents();

      assertTrue(pane.hasUnsavedChanges(), "失败后不能把未保存提示清掉");
      assertEquals("C:/broken.exe", pane.runnerValue());
    });
  }
}
