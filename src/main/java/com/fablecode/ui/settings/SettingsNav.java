package com.fablecode.ui.settings;

import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Dimension;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 设置页左侧分类导航（原型 {@code .settings-nav}：宽 200、右侧 1px 边线）。
 *
 * <p>导航项是「同一层级的分区切换」，不是 Tabs：没有选中下划线、没有内容卡片的接缝，
 * 只有一行 {@code accent-soft} 底的选中项（§9.1）。</p>
 */
public final class SettingsNav extends FStack {

    /** 分区 → 导航按钮。 */
    private final transient Map<SettingsSection, NavItem> items = new LinkedHashMap<>();

    /** 点击回调。 */
    private transient Consumer<SettingsSection> onSelect;

    /** 当前选中分区。 */
    private SettingsSection active;

    /**
     * 创建导航。
     */
    public SettingsNav() {
        super(FStackDirection.VERTICAL, 2);
        setOpaque(true);
        setBackground(FableCodeTokens.surface());
        setPreferredSize(new Dimension(WorkbenchMetrics.SETTINGS_NAV_WIDTH, 0));
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 0, 1, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_NAV_PADDING_Y,
                        WorkbenchMetrics.SETTINGS_NAV_PADDING_X, WorkbenchMetrics.SETTINGS_NAV_PADDING_Y,
                        WorkbenchMetrics.SETTINGS_NAV_PADDING_X)));

        JLabel title = new JLabel(I18n.get(I18nKeys.UI_SETTINGS_NAV_TITLE));
        title.setFont(FableCodeTokens.fontMeta());
        title.setForeground(FableCodeTokens.textMuted());
        title.setBorder(BorderFactory.createEmptyBorder(0, WorkbenchMetrics.SETTINGS_NAV_ITEM_PADDING,
                WorkbenchMetrics.SETTINGS_SECTION_TITLE_BOTTOM, 0));
        // 标题是纯说明文字，不参与焦点链（导航里第一个 Tab 落点必须是 Agents）。
        title.setFocusable(false);
        add(title);

        for (SettingsSection section : SettingsSection.values()) {
            NavItem item = new NavItem(section);
            items.put(section, item);
            add(item);
        }
    }

    /**
     * 注册分区切换回调。
     *
     * @param listener 回调
     */
    public void onSelect(Consumer<SettingsSection> listener) {
        this.onSelect = listener;
    }

    /**
     * 设置选中分区。
     *
     * @param section 分区；null 表示无选中
     */
    public void setActive(SettingsSection section) {
        this.active = section;
        items.forEach((key, item) -> item.applySelected(key == section));
    }

    /**
     * 取当前选中分区。
     *
     * @return 分区
     */
    public SettingsSection active() {
        return active;
    }

    /**
     * 单个导航项（高 30、圆角 6）。
     */
    private final class NavItem extends JButton {

        /** 对应分区。 */
        private final transient SettingsSection section;

        /**
         * 创建导航项。
         *
         * @param section 分区
         */
        private NavItem(SettingsSection section) {
            super(I18n.get(section.labelKey()));
            this.section = section;
            // 左对齐：导航项是列表项而不是按钮标签（FButtonUI 沿用 BasicButtonUI 的
            // layoutCompoundLabel，因此 horizontalAlignment 生效）；左右内边距由度量给出，
            // FButtonUI 会按 paddingX 重建边框，所以不要另外 setBorder。
            setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
            FButtonUI.setMetrics(this, new FControlMetrics(
                    WorkbenchMetrics.SETTINGS_NAV_ITEM_HEIGHT,
                    WorkbenchMetrics.SETTINGS_NAV_ITEM_PADDING, 13, WorkbenchMetrics.RADIUS, 0));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, WorkbenchMetrics.SETTINGS_NAV_ITEM_HEIGHT));
            setFocusable(true);
            getAccessibleContext().setAccessibleName(I18n.get(section.labelKey()));
            addActionListener(event -> {
                if (onSelect != null) {
                    onSelect.accept(section);
                }
            });
        }

        /**
         * 应用选中态配色。
         *
         * @param selected 是否选中
         */
        private void applySelected(boolean selected) {
            setSelected(selected);
            getAccessibleContext().setAccessibleDescription(selected
                    ? I18n.get(section.labelKey()) + " (selected)" : I18n.get(section.labelKey()));
            FButtonUI.setColors(this, FControlColors.builder()
                    .normal(selected ? FableCodeTokens.accentSoft() : null, null,
                            selected ? FableCodeTokens.text() : FableCodeTokens.textSecondary())
                    .hover(selected ? FableCodeTokens.accentSoft() : FableCodeTokens.raised(), null,
                            FableCodeTokens.text())
                    .pressed(selected ? FableCodeTokens.accentSoft() : FableCodeTokens.raised(), null,
                            FableCodeTokens.text())
                    .build());
            repaint();
        }
    }

    /**
     * 供布局测试核对导航项数量的辅助方法。
     *
     * @return 导航项数量
     */
    int itemCount() {
        return items.size();
    }

    /**
     * 空的占位面板（保持与 {@link FStackAlignment} 的一致性）。
     *
     * @return 面板
     */
    static JPanel spacer() {
        JPanel panel = new JPanel();
        panel.setOpaque(false);
        return panel;
    }
}
