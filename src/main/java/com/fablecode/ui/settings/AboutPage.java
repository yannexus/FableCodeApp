package com.fablecode.ui.settings;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.EllipsisLabel;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

/**
 * About 设置页（原型 {@code .settings-inner[data-pane=about]}）。
 *
 * <p>键值表分两段：运行信息（版本 / 运行时 / 平台 / 配置文件 / 日志目录 / 语言）
 * 与第三方许可。语言行是只读徽标而不是下拉框——首期固定 en-US，
 * 做一个点了没有效果的语言选择器属于「给未实现能力摆入口」（§16.4 不允许）。</p>
 *
 * <p>所有取值都由应用层传入（{@code Runtime} / 构建信息），页面不自己读系统属性，
 * 便于测试时注入固定值。</p>
 */
public final class AboutPage extends SettingsPage {

    /** 键列宽度（原型 132）。 */
    private static final int KEY_WIDTH = WorkbenchMetrics.SETTINGS_KV_KEY_WIDTH;

    /** 键与值间距（原型 10）。 */
    private static final int KV_GAP = WorkbenchMetrics.SETTINGS_KV_GAP;

    /** 行内按钮与值之间的间距。 */
    private static final int ACTION_GAP = 8;

    /** 运行信息表。 */
    private final transient KvList infoList = new KvList();

    /** 许可表。 */
    private final transient KvList licenseList = new KvList();

    /**
     * 创建 About 页。
     */
    public AboutPage() {
        super(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_TITLE), I18n.get(I18nKeys.UI_SETTINGS_ABOUT_DESC));

        sections().add(createSpacer(WorkbenchMetrics.SETTINGS_KV_TOP));
        sections().add(infoList);

        FStack licenseGroup = new FStack(FStackDirection.VERTICAL, 0);
        licenseGroup.setOpaque(false);
        licenseGroup.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_SECTION_TOP,
                0, 0, 0));
        JLabel licenseTitle = new JLabel(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LICENSES)
                .toUpperCase(java.util.Locale.ROOT));
        licenseTitle.setFont(FableCodeTokens.fontMeta().deriveFont(11f));
        licenseTitle.setForeground(FableCodeTokens.textMuted());
        licenseTitle.setBorder(BorderFactory.createEmptyBorder(0, 0,
                WorkbenchMetrics.SETTINGS_SECTION_TITLE_BOTTOM, 0));
        licenseGroup.add(licenseTitle);
        licenseGroup.add(createSpacer(WorkbenchMetrics.SETTINGS_KV_TOP));
        licenseGroup.add(licenseList);
        sections().add(licenseGroup);

        sections().add(createFoot());
    }

    /**
     * 填充运行信息。
     *
     * @param version     版本号
     * @param runtime     运行时描述（如 "Java 25.0.4.1 · Eclipse Adoptium"）
     * @param platform    平台描述（如 "Windows 11 · amd64"）
     * @param configFile  配置文件完整路径
     * @param logDirectory 日志目录完整路径
     * @param language    语言描述（如 "English (en-US)"）
     */
    public void setRuntimeInfo(String version, String runtime, String platform, String configFile,
                               String logDirectory, String language) {
        infoList.clear();
        infoList.addValue(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_VERSION), version);
        infoList.addValue(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_RUNTIME), runtime);
        infoList.addValue(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_PLATFORM), platform);
        infoList.addRow(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_CONFIG), configFile,
                new MiniButton(I18n.get(I18nKeys.UI_COMMON_COPY_PATH)),
                () -> ConfigPathRow.copyToClipboard(configFile));
        infoList.addRow(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LOGS), logDirectory,
                new MiniButton(I18n.get(I18nKeys.UI_COMMON_OPEN)), null);
        infoList.addBadgeRow(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE), language,
                new TokenBadge(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_READONLY), TokenBadge.Tone.MUTED));
        revalidate();
        repaint();
    }

    /**
     * 填充第三方许可。
     *
     * @param entries 键值对（名称 → 版本与许可）
     */
    public void setLicenses(List<String[]> entries) {
        licenseList.clear();
        for (String[] entry : entries) {
            licenseList.addValue(entry[0], entry[1]);
        }
        revalidate();
        repaint();
    }

    /**
     * 取运行信息表的行数（测试用）。
     *
     * @return 行数
     */
    int infoRowCount() {
        return infoList.rowCount();
    }

    /**
     * 取许可表的行数（测试用）。
     *
     * @return 行数
     */
    int licenseRowCount() {
        return licenseList.rowCount();
    }

    /**
     * 取运行信息表里某一行的值文本（测试用）。
     *
     * @param index 行下标
     * @return 值文本
     */
    String infoValueAt(int index) {
        return infoList.valueAt(index);
    }

    /**
     * 创建底部说明区（原型只有一行 legal 文案）。
     *
     * @return 底部容器
     */
    private JPanel createFoot() {
        FStack holder = new FStack(FStackDirection.VERTICAL, 0);
        holder.setOpaque(false);
        holder.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_FOOT_TOP, 0, 0, 0));
        JLabel note = new JLabel(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_FOOT_NOTE));
        note.setFont(FableCodeTokens.fontMeta().deriveFont(11.5f));
        note.setForeground(FableCodeTokens.textMuted());
        holder.add(note);
        return holder;
    }

    /**
     * 创建固定高度留白。
     *
     * @param height 高度
     * @return 留白面板
     */
    private static JPanel createSpacer(int height) {
        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        spacer.setPreferredSize(new java.awt.Dimension(0, height));
        spacer.setMinimumSize(new java.awt.Dimension(0, height));
        return spacer;
    }

    /**
     * 键值表（原型 {@code .kv-list}：外包 1px 边框，行间 1px 分隔线，最后一行无线）。
     */
    private static final class KvList extends JPanel {

        /**
         * 创建键值表。
         */
        private KvList() {
            super(null);
            setOpaque(false);
        }

        /**
         * 添加纯键值行。
         *
         * @param key   键
         * @param value 值
         */
        private void addValue(String key, String value) {
            addRow(key, value, null, null);
        }

        /**
         * 添加带动作按钮的键值行。
         *
         * @param key     键
         * @param value   值
         * @param action  右侧按钮；null 表示无
         * @param onClick 按钮动作；null 表示按钮无行为（例如打开目录由应用层接线）
         */
        private void addRow(String key, String value, MiniButton action, Runnable onClick) {
            add(new Row(key, value, action, onClick, null));
            revalidate();
        }

        /**
         * 添加带徽标的键值行。
         *
         * @param key   键
         * @param value 值
         * @param badge 徽标
         */
        private void addBadgeRow(String key, String value, TokenBadge badge) {
            add(new Row(key, value, null, null, badge));
            revalidate();
        }

        /**
         * 清空所有行。
         */
        private void clear() {
            removeAll();
            revalidate();
            repaint();
        }

        /**
         * 行数量。
         *
         * @return 行数
         */
        private int rowCount() {
            return getComponentCount();
        }

        /**
         * 取指定行的值文本。
         *
         * @param index 行下标
         * @return 值文本；越界返回空串
         */
        private String valueAt(int index) {
            if (index < 0 || index >= getComponentCount()) {
                return "";
            }
            return ((Row) getComponent(index)).valueText();
        }

        @Override
        public void doLayout() {
            int paddingX = WorkbenchMetrics.SETTINGS_KV_PADDING_X;
            int rowHeight = WorkbenchMetrics.SETTINGS_KV_PADDING_Y * 2 + 17;
            int width = Math.max(0, getWidth() - paddingX * 2);
            for (int index = 0; index < getComponentCount(); index++) {
                // 行内容左右缩进：否则右侧按钮会贴着 1px 边框，看起来像被裁掉。
                getComponent(index).setBounds(paddingX, index * rowHeight, width, rowHeight);
            }
        }

        @Override
        public java.awt.Dimension getPreferredSize() {
            int rowHeight = WorkbenchMetrics.SETTINGS_KV_PADDING_Y * 2 + 17;
            return new java.awt.Dimension(0, getComponentCount() * rowHeight + 1);
        }

        @Override
        public java.awt.Dimension getMinimumSize() {
            return getPreferredSize();
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                copy.setColor(FableCodeTokens.surface());
                copy.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                        WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);
                copy.setColor(FableCodeTokens.border());
                copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                        WorkbenchMetrics.RADIUS, WorkbenchMetrics.RADIUS);
            } finally {
                copy.dispose();
            }
            super.paintComponent(graphics);
        }

        /**
         * 单行：键（固定宽）+ 值（省略）+ 可选按钮/徽标。
         */
        private static final class Row extends JPanel {

            /** 值标签。 */
            private final transient EllipsisLabel valueLabel = new EllipsisLabel("");

            /** 右侧按钮。 */
            private final transient MiniButton action;

            /** 右侧徽标。 */
            private final transient TokenBadge badge;

            /**
             * 创建行。
             *
             * @param key     键
             * @param value   值
             * @param action  右侧按钮
             * @param onClick 按钮动作
             * @param badge   右侧徽标
             */
            private Row(String key, String value, MiniButton action, Runnable onClick,
                        TokenBadge badge) {
                super(null);
                this.action = action;
                this.badge = badge;
                setOpaque(false);

                JLabel keyLabel = new JLabel(key);
                keyLabel.setFont(FableCodeTokens.fontMeta());
                keyLabel.setForeground(FableCodeTokens.textMuted());
                add(keyLabel);

                valueLabel.setText(value);
                valueLabel.setFont(FableCodeTokens.fontMono());
                valueLabel.setForeground(FableCodeTokens.textSecondary());
                valueLabel.setToolTipText(value);
                add(valueLabel);

                if (action != null) {
                    add(action);
                    if (onClick != null) {
                        action.addActionListener(event -> onClick.run());
                    }
                }
                if (badge != null) {
                    add(badge);
                }
            }

            /**
             * 值文本。
             *
             * @return 值
             */
            private String valueText() {
                return valueLabel.getText();
            }

            @Override
            public void doLayout() {
                int height = getHeight();
                getComponent(0).setBounds(0, 0, KEY_WIDTH, height);

                // 右侧元素从右往左排：先徽标、再按钮，最后值占剩余宽度。
                // 之前把值宽度先算出来、再把按钮放到「值右边界 + 间距」，
                // 结果按钮总是溢出内容列右边界（截图里只露出左半截）。
                int right = getWidth();
                int badgeWidth = badge == null ? 0 : badge.getPreferredSize().width;
                int actionWidth = action == null ? 0 : action.getPreferredSize().width;

                int badgeX = right - badgeWidth;
                if (badge != null) {
                    badge.setBounds(badgeX, (height - WorkbenchMetrics.BADGE_HEIGHT) / 2,
                            badgeWidth, WorkbenchMetrics.BADGE_HEIGHT);
                    right = badgeX - ACTION_GAP;
                }
                if (action != null) {
                    int actionX = right - actionWidth;
                    action.setBounds(actionX, (height - action.getPreferredSize().height) / 2,
                            actionWidth, action.getPreferredSize().height);
                    right = actionX - ACTION_GAP;
                }

                int valueX = KEY_WIDTH + KV_GAP;
                int valueWidth = Math.max(0, right - valueX);
                valueLabel.setBounds(valueX, 0, valueWidth, height);
            }

            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                if (getParent() == null) {
                    return;
                }
                // 行分隔线：最后一行不画。
                int index = -1;
                for (int position = 0; position < getParent().getComponentCount(); position++) {
                    if (getParent().getComponent(position) == this) {
                        index = position;
                        break;
                    }
                }
                if (index >= 0 && index < getParent().getComponentCount() - 1) {
                    // 行自身已经内缩，分隔线横跨整行即可与原型一致。
                    graphics.setColor(FableCodeTokens.border());
                    graphics.fillRect(0, getHeight() - 1, getWidth(), 1);
                }
            }
        }
    }
}
