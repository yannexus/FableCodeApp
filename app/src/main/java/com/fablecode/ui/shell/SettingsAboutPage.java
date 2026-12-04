package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FKeyValueList;
import com.fableui.ui.layout.FFlex;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * 设置页 About 分区：版本、运行环境、配置 / 日志路径与第三方许可。
 *
 * <p>纯展示分区，不持有可编辑状态。</p>
 */
final class SettingsAboutPage extends VBox {

  /**
   * 构造。
   *
   * @param configPath 配置文件展示路径
   * @param logPath    日志目录展示路径
   */
  SettingsAboutPage(String configPath, String logPath) {
    getStyleClass().add("fx-settings-inner");
    setPrefWidth(840);
    setMaxWidth(840);
    getChildren().add(SettingsChrome.heading(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_ABOUT_DESC)));

    FKeyValueList facts = new FKeyValueList();
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_VERSION), applicationVersion());
    // 运行环境从 JVM / 系统读取：硬编码版本与平台在不同机器上会显示错误信息。
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_RUNTIME),
        "Java " + System.getProperty("java.version", "") + " \u00b7 "
            + System.getProperty("java.vendor", ""));
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_PLATFORM),
        System.getProperty("os.name", "") + " \u00b7 " + System.getProperty("os.arch", ""));
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_CONFIG), configPath, true);
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LOGS), logPath, true);
    // 语言值走与其它行相同的 f-key-value-value（text-secondary），不再单独挂 Label
    // 导致颜色回落到默认文字色；Read-only 徽标已取消。
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE),
        I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE_VALUE));
    getChildren().add(facts);

    VBox licenses = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LICENSES));
    FKeyValueList list = new FKeyValueList();
    list.add("Lucide", "Icons \u00b7 ISC");
    list.add("JetBrains Mono", "1.0.3 \u00b7 Apache-2.0");
    list.add("Jackson", "2.22.4 \u00b7 Apache-2.0");
    list.add("JUnit", "5.14.4 \u00b7 EPL-2.0");
    list.add("JavaFX", "27 \u00b7 GPL-2.0");
    licenses.getChildren().add(list);
    getChildren().add(licenses);

    Label legal = new Label(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_FOOT_NOTE));
    legal.getStyleClass().add("fx-settings-legal");
    FFlex footer = FFlex.row().gap(10)
        .justify(FFlex.Justify.END).align(FFlex.Align.CENTER);
    footer.add(legal);
    footer.getStyleClass().add("fx-settings-foot");
    VBox.setMargin(footer, new Insets(16, 0, 0, 0));
    getChildren().add(footer);
  }

  /**
   * 应用版本：优先读 jar 清单，开发 / 测试运行无清单时回退 0.1.0。
   *
   * @return 版本号
   */
  private static String applicationVersion() {
    String version = SettingsAboutPage.class.getPackage() == null
        ? null : SettingsAboutPage.class.getPackage().getImplementationVersion();
    return version == null || version.isBlank() ? "0.1.0" : version;
  }
}
