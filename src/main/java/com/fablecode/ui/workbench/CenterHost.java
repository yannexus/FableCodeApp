package com.fablecode.ui.workbench;

import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.runtime.AppPaths;
import com.fablecode.ui.settings.SettingsSection;
import com.fablecode.ui.settings.SettingsView;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JPanel;
import java.awt.Dimension;
import java.util.function.Consumer;

/**
 * 中央区宿主：在「聊天」与「设置」两个视图之间切换（原型 {@code #chatView} / {@code #settingsView}）。
 *
 * <p>为什么用宿主而不是把设置页塞进 CenterPanel：聊天区内部已经有会话头 / 消息流 /
 * 输入器 / 抽屉四段固定结构，把设置页作为「第五段」插进去会让状态与焦点到处串。
 * 两个视图互斥、各自持有滚动与焦点，切回来不销毁（§9.1：回到聊天不销毁会话）。</p>
 *
 * <p>本类只做切换与装配顺序，业务动作（读配置、写配置、打开目录）由应用层接线。</p>
 */
public final class CenterHost extends JPanel {

    /** 聊天视图。 */
    private final transient CenterPanel center;

    /** 设置视图。 */
    private final transient SettingsView settings = new SettingsView();

    /** 是否正在显示设置页。 */
    private boolean settingsVisible;

    /** 视图切换回调（供应用层同步左活动栏与状态栏）。 */
    private transient Consumer<Boolean> onSettingsVisibilityChanged;

    /**
     * 创建宿主。
     *
     * @param center 聊天视图
     */
    public CenterHost(CenterPanel center) {
        // ADR-012：不使用 Swing 原生布局管理器。
        super(null);
        this.center = center;
        setOpaque(true);
        setBackground(FableCodeTokens.canvas());
        add(center);
        add(settings);
        settings.setVisible(false);
        center.setBounds(0, 0, 0, 0);
        settings.setBounds(0, 0, 0, 0);
    }

    /**
     * 取聊天视图。
     *
     * @return 聊天视图
     */
    public CenterPanel center() {
        return center;
    }

    /**
     * 取设置视图。
     *
     * @return 设置视图
     */
    public SettingsView settings() {
        return settings;
    }

    /**
     * 打开设置页并切到指定分区。
     *
     * @param section 分区
     */
    public void openSettings(SettingsSection section) {
        settingsVisible = true;
        center.setVisible(false);
        settings.setVisible(true);
        settings.showSection(section);
        // 打开设置时收起抽屉：抽屉属于聊天，留在设置页下方会让人以为它跟着设置走。
        center.drawer().close();
        layoutChildren();
        if (onSettingsVisibilityChanged != null) {
            onSettingsVisibilityChanged.accept(true);
        }
    }

    /**
     * 关闭设置页，回到聊天。
     */
    public void closeSettings() {
        settingsVisible = false;
        settings.setVisible(false);
        center.setVisible(true);
        layoutChildren();
        if (onSettingsVisibilityChanged != null) {
            onSettingsVisibilityChanged.accept(false);
        }
    }

    /**
     * 是否正在显示设置页。
     *
     * @return true 表示设置页可见
     */
    public boolean isSettingsVisible() {
        return settingsVisible;
    }

    /**
     * 注册设置页开合回调。
     *
     * @param listener 回调（true 表示已打开）
     */
    public void onSettingsVisibilityChanged(Consumer<Boolean> listener) {
        this.onSettingsVisibilityChanged = listener;
    }

    /**
     * 切换设置页开合（再次点击设置图标即关闭）。
     */
    public void toggleSettings() {
        if (settingsVisible) {
            closeSettings();
        } else {
            openSettings(SettingsSection.AGENTS);
        }
    }

    /**
     * 装配设置页的静态信息（路径与版本来自运行时，不读文件系统内容）。
     *
     * <p>配置路径与日志目录是「应用已知路径」，不涉及读写，因此可以直接给出；
     * 配置内容、只读状态与日志设置值仍由应用层在逻辑阶段注入。</p>
     */
    public void installSettingsPaths() {
        String configPath = AppPaths.acpConfigFile().toString();
        settings.agents().setConfigPath(configPath, false, false);
        settings.logging().setLogDirectory(AppPaths.logsDirectory().toString());
        settings.about().setRuntimeInfo(
                buildVersion(),
                System.getProperty("java.version") + " \u00b7 " + System.getProperty("java.vendor"),
                System.getProperty("os.name") + " \u00b7 " + System.getProperty("os.arch"),
                configPath,
                AppPaths.logsDirectory().toString(),
                I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE_VALUE));
    }

    /**
     * 取构建版本（首期读 pom 里的实现版本，缺失时回退 0.1.0）。
     *
     * @return 版本号
     */
    private static String buildVersion() {
        String version = CenterHost.class.getPackage().getImplementationVersion();
        return version == null || version.isBlank() ? "0.1.0" : version;
    }

    @Override
    public void doLayout() {
        layoutChildren();
    }

    /**
     * 铺满当前可见的视图。
     */
    private void layoutChildren() {
        int width = getWidth();
        int height = getHeight();
        center.setBounds(0, 0, width, height);
        settings.setBounds(0, 0, width, height);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(WorkbenchMetrics.WINDOW_WIDTH, WorkbenchMetrics.WINDOW_HEIGHT);
    }
}
