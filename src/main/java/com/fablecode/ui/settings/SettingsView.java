package com.fablecode.ui.settings;

import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JPanel;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 设置视图（原型 {@code .settings-view}：左侧分类导航 + 右侧内容）。
 *
 * <p>装配在中央工作区，与聊天视图互斥显示。切换分区只改可见性，不销毁页面：
 * 从 Agents 切到 Logging 再切回来，未保存的改动与表格选中行必须还在
 * （{@code UI_DESIGN.md} §9.1「离开/重载/关闭先确认」的前提就是状态还在）。</p>
 *
 * <p>状态栏文案由 {@link #onSectionChanged} 派发，视图自身不碰状态栏。</p>
 */
public final class SettingsView extends JPanel {

    /** 导航。 */
    private final transient SettingsNav nav = new SettingsNav();

    /** 内容区。 */
    private final transient SettingsBody body = new SettingsBody();

    /** 分区 → 页面。 */
    private final transient Map<SettingsSection, SettingsPage> pages = new EnumMap<>(SettingsSection.class);

    /** 分区切换回调。 */
    private transient Consumer<SettingsSection> onSectionChanged;

    /** Agents 页。 */
    private final transient AgentsPage agentsPage = new AgentsPage();

    /** Logging 页。 */
    private final transient LoggingPage loggingPage = new LoggingPage();

    /** About 页。 */
    private final transient AboutPage aboutPage = new AboutPage();

    /**
     * 创建设置视图。
     */
    public SettingsView() {
        // ADR-012：不用 BorderLayout，横向两栏自行排布。
        super(null);
        setOpaque(true);
        setBackground(FableCodeTokens.canvas());

        pages.put(SettingsSection.AGENTS, agentsPage);
        pages.put(SettingsSection.LOGGING, loggingPage);
        pages.put(SettingsSection.ABOUT, aboutPage);

        FStack stack = body.content();
        for (SettingsPage page : pages.values()) {
            page.setVisible(false);
            stack.add(page);
        }

        nav.onSelect(this::showSection);

        add(nav);
        add(body);
    }

    /**
     * 取 Agents 页。
     *
     * @return Agents 页
     */
    public AgentsPage agents() {
        return agentsPage;
    }

    /**
     * 取 Logging 页。
     *
     * @return Logging 页
     */
    public LoggingPage logging() {
        return loggingPage;
    }

    /**
     * 取 About 页。
     *
     * @return About 页
     */
    public AboutPage about() {
        return aboutPage;
    }

    /**
     * 取导航（供应用层同步选中项）。
     *
     * @return 导航
     */
    public SettingsNav nav() {
        return nav;
    }

    /**
     * 注册分区切换回调（状态栏文案同步用）。
     *
     * @param listener 回调
     */
    public void onSectionChanged(Consumer<SettingsSection> listener) {
        this.onSectionChanged = listener;
    }

    /**
     * 切换到指定分区。
     *
     * @param section 分区
     */
    public void showSection(SettingsSection section) {
        if (section == null) {
            return;
        }
        pages.forEach((key, page) -> page.setVisible(key == section));
        nav.setActive(section);
        if (onSectionChanged != null) {
            onSectionChanged.accept(section);
        }
        body.getViewport().setViewPosition(new java.awt.Point(0, 0));
        body.revalidate();
        body.repaint();
    }

    /**
     * 取当前分区。
     *
     * @return 分区；未初始化时为 Agents
     */
    public SettingsSection activeSection() {
        SettingsSection active = nav.active();
        return active == null ? SettingsSection.AGENTS : active;
    }

    /**
     * 取内容区（供测试核对滚动行为）。
     *
     * @return 内容区
     */
    SettingsBody body() {
        return body;
    }

    /**
     * 状态栏文案：Settings · 分区名。
     *
     * @param section 分区
     * @return 已本地化文案
     */
    public static String statusText(SettingsSection section) {
        return I18n.get(I18nKeys.UI_SETTINGS_STATUS, I18n.get(section.labelKey()));
    }

    @Override
    public void doLayout() {
        // 窗口极窄时导航可以让位，但不能为 0：一旦为 0 用户就再也切不回其它分区。
        int navWidth = Math.min(com.fablecode.ui.workbench.WorkbenchMetrics.SETTINGS_NAV_WIDTH,
                Math.max(120, getWidth() / 3));
        navWidth = Math.min(navWidth, getWidth());
        nav.setBounds(0, 0, navWidth, getHeight());
        body.setBounds(navWidth, 0, Math.max(0, getWidth() - navWidth), getHeight());
    }
}
