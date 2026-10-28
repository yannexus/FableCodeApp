package com.fablecode.ui.settings;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.component.IconHolder;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.EllipsisLabel;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;

/**
 * 配置文件路径行（原型 {@code .config-row}：圆角 6 的单行条）。
 *
 * <p>左图标 + 等宽路径（超长省略、完整值进 tooltip）+ 来源徽标 + 右侧小按钮。
 * 只读时右侧动作降级为「Copy path」并额外提供「Open」，而不是留一个点了没反应的
 * 「Open」——{@code UI_DESIGN.md} §9.2 要求只读时 Open 降级为 Copy path。</p>
 */
final class ConfigPathRow extends JPanel {

    /** 元素间距（原型 gap 8）。 */
    private static final int GAP = 8;

    /** 左侧图标尺寸。 */
    private static final int ICON_SIZE = 15;

    /** 路径标签。 */
    private final transient EllipsisLabel pathLabel = new EllipsisLabel("");

    /** 来源徽标（可为 null）。 */
    private final transient TokenBadge badge;

    /** 右侧动作栈。 */
    private final transient FStack actions = new FStack(FStackDirection.HORIZONTAL,
            WorkbenchMetrics.SETTINGS_TOOLBAR_GAP);

    /**
     * 创建路径行。
     *
     * @param icon  左侧图标
     * @param path  完整路径（原样显示，不翻译）
     * @param badge 来源徽标；null 表示不显示
     */
    private ConfigPathRow(IconName icon, String path, TokenBadge badge) {
        super(null);
        this.badge = badge;
        setLayout(new com.fable.layout.FStackLayout(FStackDirection.HORIZONTAL, GAP));
        // 圆角底与边框自绘（见 paintComponent），因此本身不铺底。
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.SETTINGS_CONFIG_PADDING_Y,
                WorkbenchMetrics.SETTINGS_CONFIG_PADDING_X, WorkbenchMetrics.SETTINGS_CONFIG_PADDING_Y,
                WorkbenchMetrics.SETTINGS_CONFIG_PADDING_X));
        getAccessibleContext().setAccessibleName(path);

        add(new IconHolder(icon, ICON_SIZE, FableCodeTokens.textMuted()), FStackAlignment.CENTER);

        pathLabel.setText(path);
        pathLabel.setFont(FableCodeTokens.fontMono());
        pathLabel.setForeground(FableCodeTokens.textSecondary());
        pathLabel.setToolTipText(path);
        add(pathLabel);
        com.fable.layout.FStackLayout.applyGrow(pathLabel, true);

        if (badge != null) {
            add(badge, FStackAlignment.CENTER);
        }

        actions.setOpaque(false);
        add(actions, FStackAlignment.CENTER);
    }

    /**
     * 创建配置路径行。
     *
     * @param path       完整路径
     * @param readOnly   是否只读（只读时主行动变为 Copy path）
     * @param isUserFile 是否来自用户文件（决定徽标语义）
     * @param onOpen     「打开」动作；只读时只在 Open 上使用，可为 null
     * @return 路径行
     */
    static ConfigPathRow forConfig(String path, boolean readOnly, boolean isUserFile, Runnable onOpen) {
        return forConfig(path, readOnly, isUserFile, onOpen, null);
    }

    /**
     * 创建配置路径行（带 Reload）。
     *
     * @param path       完整路径
     * @param readOnly   是否只读
     * @param isUserFile 是否来自用户文件
     * @param onOpen     「打开」动作，可为 null
     * @param onReload   「重新加载」动作；全为 null 时不显示 Reload（原型在只读时也保留 Reload）
     * @return 路径行
     */
    static ConfigPathRow forConfig(String path, boolean readOnly, boolean isUserFile, Runnable onOpen,
                                   Runnable onReload) {
        TokenBadge badge = new TokenBadge(
                I18n.get(isUserFile ? I18nKeys.UI_SETTINGS_AGENTS_SOURCE_USER
                        : I18nKeys.UI_SETTINGS_AGENTS_SOURCE_BUILTIN),
                isUserFile ? TokenBadge.Tone.ACCENT : TokenBadge.Tone.MUTED);
        ConfigPathRow row = new ConfigPathRow(IconName.FILE, path, badge);
        if (onReload != null) {
            MiniButton reload = new MiniButton(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RELOAD));
            reload.addActionListener(event -> onReload.run());
            row.actions.add(reload, FStackAlignment.CENTER);
        }
        if (readOnly) {
            // 原型 #settings-readonly 定稿：只读时 Open 换成 Copy path（Reload 保留），
            // 不再额外保留一个点不动的 Open——横幅承诺「仍可复制路径」，就只留这一条真能用的路。
            MiniButton copy = new MiniButton(I18n.get(I18nKeys.UI_COMMON_COPY_PATH));
            copy.addActionListener(event -> copyToClipboard(path));
            row.actions.add(copy, FStackAlignment.CENTER);
        } else {
            MiniButton open = new MiniButton(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OPEN));
            open.addActionListener(event -> {
                if (onOpen != null) {
                    onOpen.run();
                }
            });
            row.actions.add(open, FStackAlignment.CENTER);
        }
        return row;
    }

    /**
     * 创建日志目录行（无徽标；Copy path + Open 两个动作都在）。
     *
     * @param path   日志目录
     * @param onOpen 打开目录动作
     * @return 路径行
     */
    static ConfigPathRow forLogs(String path, Runnable onOpen) {
        ConfigPathRow row = new ConfigPathRow(IconName.FOLDER, path, null);
        MiniButton copy = new MiniButton(I18n.get(I18nKeys.UI_COMMON_COPY_PATH));
        copy.addActionListener(event -> copyToClipboard(path));
        row.actions.add(copy, FStackAlignment.CENTER);
        MiniButton open = new MiniButton(I18n.get(I18nKeys.UI_COMMON_OPEN));
        open.addActionListener(event -> {
            if (onOpen != null) {
                onOpen.run();
            }
        });
        row.actions.add(open, FStackAlignment.CENTER);
        return row;
    }

    /**
     * 把文本写入系统剪贴板。
     *
     * @param text 文本
     */
    static void copyToClipboard(String text) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(text), null);
        } catch (IllegalStateException ignored) {
            // 剪贴板被其他进程占用时静默失败：复制路径是辅助动作，不该弹出错误对话框。
        }
    }

    /**
     * 右侧动作按钮数量（测试用）。
     *
     * @return 数量
     */
    int actionCount() {
        return actions.getComponentCount();
    }

    @Override
    public Dimension getPreferredSize() {
        int inset = WorkbenchMetrics.SETTINGS_CONFIG_PADDING_Y * 2;
        int height = Math.max(WorkbenchMetrics.MINI_BUTTON_HEIGHT, WorkbenchMetrics.BADGE_HEIGHT) + inset;
        return new Dimension(0, height);
    }

    @Override
    public Dimension getMinimumSize() {
        // 路径行只关心高度：宽度由外层内容列决定（否则长路径会把列撑爆）。
        return new Dimension(0, getPreferredSize().height);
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
     * 当前路径标签（测试用）。
     *
     * @return 标签
     */
    EllipsisLabel pathLabel() {
        return pathLabel;
    }

    /**
     * 当前徽标（测试用）。
     *
     * @return 徽标，可能为 null
     */
    TokenBadge badge() {
        return badge;
    }
}
