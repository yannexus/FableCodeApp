package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fableui.ui.components.FSegmentedControl;
import com.fableui.ui.components.FSelect;
import com.fableui.ui.components.FSwitch;
import com.fableui.ui.components.FTextField;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 设置页 Logging / Git / Appearance 分区：控件编辑只标脏，页脚 Save 才落盘，Cancel 回滚。
 *
 * <p>
 * 直接驱动分区页里的真实控件（按 CSS 类查找），不依赖 Shell 的测试钩子；落盘结果通过
 * 注入的 saver 断言。
 * </p>
 */
class SettingsPagesTest {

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

  /** 按 CSS 类找节点（保持文档顺序）。 */
  private static <T extends Node> List<T> nodes(Node root, String styleClass, Class<T> type) {
    Set<Node> hits = root.lookupAll("." + styleClass);
    List<T> list = new ArrayList<>();
    for (Node node : hits) {
      if (type.isInstance(node)) {
        list.add(type.cast(node));
      }
    }
    return list;
  }

  /** 找页脚里文字匹配的按钮。 */
  private static Button button(Node root, String text) {
    for (Button candidate : nodes(root, "f-button", Button.class)) {
      if (text.equals(candidate.getText())) {
        return candidate;
      }
    }
    throw new AssertionError("找不到按钮: " + text);
  }

  /** 页脚 Save 是否可用（等价于「有未保存改动且可保存」）。 */
  private static boolean dirty(Node page) {
    return !button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).isDisabled();
  }

  /** 挂进场景，lookup 才能按 CSS 类工作。 */
  private static <T extends javafx.scene.Parent> T scene(T page) {
    new Scene(new StackPane(page), 900, 640);
    return page;
  }

  /** Git：改控件只标脏，Save 才落盘；Cancel 回到载入值。 */
  @Test
  void gitSavesOnDemandAndCancelReverts() throws Exception {
    fx(() -> {
      SettingsGitPage page = scene(new SettingsGitPage());
      page.setValue(AppSettings.Git.defaults());
      assertFalse(dirty(page), "载入后不应有未保存改动");

      List<FSwitch> switches = nodes(page, "f-switch", FSwitch.class);
      FTextField interval = nodes(page, "f-text-field", FTextField.class).get(0);
      AtomicReference<AppSettings.Git> saved = new AtomicReference<>();
      page.setSaver(next -> {
        saved.set(next);
        return true;
      });

      switches.get(0).setSelected(false);
      interval.setText("30");
      assertTrue(dirty(page), "拨开关 / 改间隔都要标脏");

      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();
      assertEquals(new AppSettings.Git(false, 30, false), saved.get());
      assertFalse(dirty(page), "保存成功后清掉未保存状态");

      interval.setText("15");
      assertTrue(dirty(page));
      button(page, I18n.get(I18nKeys.UI_SETTINGS_CANCEL)).fire();
      assertEquals("30", interval.getText(), "Cancel 回到上次保存值");
      assertFalse(dirty(page));
    });
  }

  /** Git：启动自动 fetch 默认开启，可关闭并随保存回传。 */
  @Test
  void gitAutoFetchDefaultsOnAndSavesChoice() throws Exception {
    fx(() -> {
      SettingsGitPage page = scene(new SettingsGitPage());
      page.setValue(AppSettings.Git.defaults());
      FSwitch autoFetch = (FSwitch) page.lookup("#gitAutoFetchSwitch");
      assertNotNull(autoFetch, "auto fetch switch should exist");
      assertTrue(autoFetch.isSelected(), "默认开启");
      assertFalse(dirty(page));

      AtomicReference<AppSettings.Git> saved = new AtomicReference<>();
      page.setSaver(next -> {
        saved.set(next);
        return true;
      });
      autoFetch.setSelected(false);
      assertTrue(dirty(page));
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();
      assertFalse(saved.get().autoFetchOnStartup(), "关闭后应保存 false");
      assertFalse(dirty(page));

      page.setValue(new AppSettings.Git(true, 5, false, "", false));
      assertFalse(autoFetch.isSelected(), "回填后应反映已保存的关闭状态");
    });
  }

  /** Git：间隔越界由模型夹取，保存后控件回填夹取结果。 */
  @Test
  void gitClampsIntervalAfterSave() throws Exception {
    fx(() -> {
      SettingsGitPage page = scene(new SettingsGitPage());
      page.setValue(AppSettings.Git.defaults());
      AtomicReference<AppSettings.Git> saved = new AtomicReference<>();
      page.setSaver(next -> {
        saved.set(next);
        return true;
      });

      FTextField interval = nodes(page, "f-text-field", FTextField.class).get(0);
      interval.setText("1");
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();

      assertEquals(2, saved.get().statusRefreshIntervalSec(), "模型把间隔夹到下限 2 秒");
      assertEquals("2", interval.getText(), "保存后回填夹取结果");
      assertFalse(dirty(page));
    });
  }

  /** Git：自定义 runner 路径随设置保存，Cancel 回到已保存值。 */
  @Test
  void gitRunnerSavesOnDemandAndCancelReverts() throws Exception {
    fx(() -> {
      SettingsGitPage page = scene(new SettingsGitPage());
      page.setValue(new AppSettings.Git(true, 5, false, "C:/tools/git.exe"));
      assertFalse(dirty(page));
      List<FTextField> fields = nodes(page, "f-text-field", FTextField.class);
      FTextField runner = fields.get(1);
      assertEquals("C:/tools/git.exe", runner.getText());
      AtomicReference<AppSettings.Git> saved = new AtomicReference<>();
      page.setSaver(next -> {
        saved.set(next);
        return true;
      });

      runner.setText("D:/Git/bin/git.exe");
      assertTrue(dirty(page), "改 runner 要标脏");
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();
      assertEquals("D:/Git/bin/git.exe", saved.get().runner());
      assertFalse(dirty(page));

      runner.setText("E:/other/git.exe");
      button(page, I18n.get(I18nKeys.UI_SETTINGS_CANCEL)).fire();
      assertEquals("D:/Git/bin/git.exe", runner.getText(), "Cancel 回到上次保存值");
      assertFalse(dirty(page));
    });
  }

  /** Git 身份区：Global / Local 回填、Local 不可用禁用、保存回调传出草稿。 */
  @Test
  void gitIdentityLoadsEditsAndSavesDraft() throws Exception {
    fx(() -> {
      SettingsGitPage page = scene(new SettingsGitPage());
      page.setValue(AppSettings.Git.defaults());
      page.setIdentity(new com.fablecode.git.GitIdentity(
          "Global Name", "global@example.invalid", "", "", "Global Name",
          "global@example.invalid"), true);
      List<FTextField> fields = nodes(page, "f-text-field", FTextField.class);
      assertEquals("Global Name", fields.get(2).getText());
      assertEquals("global@example.invalid", fields.get(3).getText());
      assertFalse(fields.get(4).isDisabled(), "local fields should be editable in a repo");
      AtomicReference<SettingsGitPage.IdentityDraft> saved = new AtomicReference<>();
      page.setSaver(next -> true);
      page.setIdentitySaver(draft -> {
        saved.set(draft);
        return "";
      });

      fields.get(4).setText("Local Name");
      fields.get(5).setText("local@example.invalid");
      assertTrue(dirty(page));
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();
      assertEquals("Local Name", saved.get().localName());
      assertEquals("local@example.invalid", saved.get().localEmail());
      assertFalse(dirty(page));

      page.setIdentity(com.fablecode.git.GitIdentity.empty(), false);
      assertTrue(nodes(page, "f-text-field", FTextField.class).get(4).isDisabled(),
          "local fields should be disabled outside a repo");
    });
  }

  /** Logging：分段 / 开关 / 数值一起提交；非法数字回退当前值。 */
  @Test
  void loggingSavesDraftAndFallsBackOnInvalidNumber() throws Exception {
    fx(() -> {
      SettingsLoggingPage page = scene(new SettingsLoggingPage("C:/logs"));
      page.setValue(AppSettings.Logging.defaults());
      assertFalse(dirty(page));
      assertNull(page.lookup(".f-badge"), "Logging 路径行不应再显示 User file 徽标");

      List<FSegmentedControl> segments = nodes(page, "f-segmented", FSegmentedControl.class);
      List<FSwitch> switches = nodes(page, "f-switch", FSwitch.class);
      List<FTextField> fields = nodes(page, "f-text-field", FTextField.class);
      AtomicReference<AppSettings.Logging> saved = new AtomicReference<>();
      page.setSaver(next -> {
        saved.set(next);
        return true;
      });

      segments.get(0).setSelectedIndex(0);
      segments.get(1).setSelectedIndex(2);
      switches.get(0).setSelected(true);
      switches.get(2).setSelected(true);
      fields.get(0).setText("5000");
      fields.get(1).setText("abc");
      fields.get(3).setText("2");
      fields.get(4).setText("80");
      fields.get(5).setText("32");
      fields.get(6).setText("4096");
      fields.get(7).setText("12");
      assertTrue(dirty(page), "任何一项改动都要标脏");

      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();
      AppSettings.Logging next = saved.get();
      assertEquals("ERROR", next.level());
      assertEquals("DEBUG", next.acpProtocolLevel());
      assertTrue(next.logAcpPayload());
      assertTrue(next.jsonLines());
      assertEquals(5000, next.uiBufferLines());
      assertEquals(2, next.maxRollFiles());
      assertEquals(80, next.maxTotalSizeMb());
      assertEquals(32, next.maxPayloadLogKb());
      assertEquals(4096, next.queueCapacity());
      assertEquals(12, next.stderrMaxTotalMb());
      assertEquals(AppSettings.Logging.defaults().retainDays(), next.retainDays(),
          "非法天数回退当前值，而不是写成 0");
      assertFalse(dirty(page));
    });
  }

  /** Logging：落盘失败保留草稿与未保存状态，允许重试。 */
  @Test
  void loggingSaveFailureKeepsDraftDirty() throws Exception {
    fx(() -> {
      SettingsLoggingPage page = scene(new SettingsLoggingPage("C:/logs"));
      page.setValue(AppSettings.Logging.defaults());
      page.setSaver(next -> false);

      List<FTextField> fields = nodes(page, "f-text-field", FTextField.class);
      fields.get(0).setText("4000");
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();

      assertTrue(dirty(page), "失败后仍可重试");
      assertEquals("4000", fields.get(0).getText(), "失败时保留草稿");
    });
  }

  /** Appearance：非法字号标脏但不允许保存；合法值保存后清状态。 */
  @Test
  void appearanceValidatesBeforeSave() throws Exception {
    fx(() -> {
      SettingsAppearancePage page = scene(new SettingsAppearancePage());
      page.setValue(AppSettings.Fonts.defaults());
      assertFalse(dirty(page));

      FTextField bodySize = (FTextField) page.lookup("#appearanceBodySize");
      assertNotNull(bodySize, "正文字号输入框应存在");
      bodySize.setText("abc");
      assertTrue(button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).isDisabled(),
          "非法字号不能进保存");
      assertTrue(nodes(page, "fx-settings-unsaved", Node.class).get(0).isVisible(),
          "非法字号仍显示未保存提示");

      AtomicReference<AppSettings.Fonts> saved = new AtomicReference<>();
      page.setSaver(next -> {
        saved.set(next);
        return true;
      });
      bodySize.setText("20");
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();
      assertEquals(20, saved.get().bodySize(), 0.0001);
      assertFalse(dirty(page));
    });
  }

  /** Console：字号校验、PowerShell 版本随草稿保存；Cancel 回滚。 */
  @Test
  void consoleSavesFontAndShellAndRejectsInvalidSize() throws Exception {
    fx(() -> {
      SettingsConsolePage page = scene(new SettingsConsolePage());
      page.setValue(AppSettings.Console.defaults());
      assertFalse(dirty(page));

      List<FTextField> fields = nodes(page, "f-text-field", FTextField.class);
      FTextField fontSize = fields.get(0);
      AtomicReference<AppSettings.Console> saved = new AtomicReference<>();
      page.setSaver(next -> {
        saved.set(next);
        return true;
      });

      fontSize.setText("abc");
      assertTrue(button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).isDisabled(),
          "非法字号不能保存");
      assertTrue(nodes(page, "fx-settings-unsaved", Node.class).get(0).isVisible());

      fontSize.setText("15.5");
      List<FSelect> selects = nodes(page, "f-select", FSelect.class);
      @SuppressWarnings("unchecked")
      FSelect<String> shell = (FSelect<String>) selects.get(1);
      shell.select(AppSettings.Console.SHELL_PWSH);
      assertTrue(dirty(page), "改字号 / PowerShell 版本要标脏");
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();
      assertEquals(15.5, saved.get().fontSize(), 0.0001);
      assertEquals(AppSettings.Console.SHELL_PWSH, saved.get().shell());
      assertFalse(dirty(page));

      fontSize.setText("20");
      assertTrue(dirty(page));
      button(page, I18n.get(I18nKeys.UI_SETTINGS_CANCEL)).fire();
      assertEquals("15.5", fontSize.getText(), "Cancel 回到上次保存值");
      assertFalse(dirty(page));
    });
  }

  /** Appearance：保存失败保留草稿与未保存状态。 */
  @Test
  void appearanceSaveFailureKeepsDraft() throws Exception {
    fx(() -> {
      SettingsAppearancePage page = scene(new SettingsAppearancePage());
      page.setValue(AppSettings.Fonts.defaults());
      page.setSaver(next -> false);

      FTextField bodySize = (FTextField) page.lookup("#appearanceBodySize");
      assertNotNull(bodySize, "正文字号输入框应存在");
      bodySize.setText("18");
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();

      assertTrue(dirty(page), "失败后仍可重试");
      assertEquals("18", bodySize.getText());
    });
  }
  /** Appearance 文件编辑器字体：独立保存、校验字号/行高，Cancel 回滚。 */
  @Test
  void appearanceSavesEditorFontIndependently() throws Exception {
    fx(() -> {
      SettingsAppearancePage page = scene(new SettingsAppearancePage());
      page.setValue(AppSettings.Fonts.defaults());
      page.setEditorValue(AppSettings.EditorFont.defaults());
      assertFalse(dirty(page));

      FTextField editorSize = (FTextField) page.lookup("#appearanceEditorSize");
      FTextField editorLineHeight = (FTextField) page.lookup("#appearanceEditorLineHeight");
      assertNotNull(editorSize, "编辑器字号输入框应存在");
      assertNotNull(editorLineHeight, "编辑器行高输入框应存在");
      editorSize.setText("abc");
      assertTrue(button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).isDisabled(),
          "非法编辑器字号不能保存");
      editorSize.setText("16");
      editorLineHeight.setText("1.8");

      AtomicReference<AppSettings.Fonts> savedSession = new AtomicReference<>();
      AtomicReference<AppSettings.EditorFont> savedEditor = new AtomicReference<>();
      page.setSaver(next -> {
        savedSession.set(next);
        return true;
      });
      page.setEditorSaver(next -> {
        savedEditor.set(next);
        return true;
      });
      button(page, I18n.get(I18nKeys.UI_SETTINGS_SAVE)).fire();

      assertTrue(savedSession.get() != null, "会话字体保存回调仍应执行");
      assertEquals(16, savedEditor.get().size(), 0.0001);
      assertEquals(1.8, savedEditor.get().lineHeight(), 0.0001);
      assertFalse(dirty(page));

      editorSize.setText("18");
      assertTrue(dirty(page));
      button(page, I18n.get(I18nKeys.UI_SETTINGS_CANCEL)).fire();
      assertEquals("16", editorSize.getText(), "Cancel 回到上次保存的编辑器字号");
      assertFalse(dirty(page));
    });
  }
}