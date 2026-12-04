package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;

/** 状态栏上下文跟随：设置页内部切分区不改页签，左侧文案也必须同步。 */
class WorkbenchSettingsStatusTest {

  /** 初始化工具包，不显示窗口。 */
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

  /** 造一个已经完成布局的场景（带上主题与页面样式）。 */
  private static StackPane mount(Workbench workbench) {
    StackPane root = new StackPane(workbench);
    Scene scene = new Scene(root, 1440, 900);
    for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
        "theme/theme-dark.css", "components/components.css", "pages/panels.css", "pages/shell.css")) {
      scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
    }
    root.applyCss();
    root.layout();
    return root;
  }

  /** 点击设置页左栏的某个分区。 */
  private static void clickNav(StackPane root, String label) {
    for (Node node : root.lookupAll(".f-nav-item")) {
      if (node instanceof Button button && label.equals(button.getText())) {
        button.fire();
        return;
      }
    }
    fail("settings nav has no item labelled " + label);
  }

  /** 状态栏里的「Settings · 分区」文案。 */
  private static String settingsStatus(String paneKey) {
    return I18n.get(I18nKeys.UI_STATUS_SETTINGS, I18n.get(paneKey));
  }

  /** 状态栏文本。 */
  private static String statusBarText(StackPane root) {
    Label status = (Label) root.lookup(".f-status-text");
    assertNotNull(status, "status bar should have text");
    return status.getText();
  }

  /** 设置页左栏切换分区后，状态栏必须立刻显示新分区。 */
  @Test
  void switchingSettingsSectionUpdatesStatusBar() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("settings");
      StackPane root = mount(workbench);

      assertEquals(settingsStatus(I18nKeys.UI_SETTINGS_NAV_AGENTS), statusBarText(root),
          "settings tab should start on the Agents section");

      clickNav(root, I18n.get(I18nKeys.UI_SETTINGS_NAV_LOGGING));
      assertEquals(settingsStatus(I18nKeys.UI_SETTINGS_NAV_LOGGING), statusBarText(root),
          "status bar should follow the Logging section");

      clickNav(root, I18n.get(I18nKeys.UI_SETTINGS_NAV_APPEARANCE));
      assertEquals(settingsStatus(I18nKeys.UI_SETTINGS_NAV_APPEARANCE), statusBarText(root),
          "status bar should follow the Appearance section");

      clickNav(root, I18n.get(I18nKeys.UI_SETTINGS_NAV_ABOUT));
      assertEquals(settingsStatus(I18nKeys.UI_SETTINGS_NAV_ABOUT), statusBarText(root),
          "status bar should follow the About section");
    });
  }
}
