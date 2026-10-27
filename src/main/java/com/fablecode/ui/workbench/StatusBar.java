package com.fablecode.ui.workbench;

import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fable.layout.FFooter;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 状态栏（高 24）。
 *
 * <p>左侧一个状态项（圆点 + 单行文本），右侧三个辅助面板开合按钮（Logs / Activity / Git）。
 * 圆点颜色表达状态：默认次要色、运行中警告色、就绪成功色；状态不能只靠颜色，
 * 文本同时给出结论。</p>
 */
public final class StatusBar extends FFooter {

    /** 状态项间距。 */
    private static final int ITEM_GAP = 12;

    /** 右侧按钮图标尺寸。 */
    private static final int BUTTON_ICON_SIZE = 13;

    /** 右侧按钮高度。 */
    private static final int BUTTON_HEIGHT = 20;

    /** 右侧按钮左右内边距。 */
    private static final int BUTTON_PADDING = 7;

    /** 状态圆点。 */
    private final StatusDot dot = new StatusDot(FableCodeTokens.TEXT_MUTED);

    /** 状态文本。 */
    private final JLabel statusLabel = new JLabel();

    /** 日志按钮。 */
    private final StatusButton logsButton;

    /** 活动按钮。 */
    private final StatusButton activityButton;

    /** Git 按钮。 */
    private final StatusButton gitButton;

    /**
     * 创建状态栏。
     *
     * @param onLogs     点击 Logs
     * @param onActivity 点击 Activity
     * @param onGit      点击 Git
     */
    public StatusBar(Runnable onLogs, Runnable onActivity, Runnable onGit) {
        super();
        setBarHeight(WorkbenchMetrics.STATUS_BAR_HEIGHT);
        setOpaque(true);
        setBackground(FableCodeTokens.SURFACE);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, FableCodeTokens.BORDER),
                BorderFactory.createEmptyBorder(0, 12, 0, 8)));
        setGap(ITEM_GAP);

        statusLabel.setFont(FableCodeTokens.FONT_STATUS);
        statusLabel.setForeground(FableCodeTokens.TEXT_MUTED);
        statusLabel.setText(I18n.get(I18nKeys.UI_STATUS_READY));

        FStack leading = new FStack(FStackDirection.HORIZONTAL, 6);
        leading.setOpaque(false);
        leading.add(dot, FStackAlignment.CENTER);
        leading.add(statusLabel, FStackAlignment.CENTER);

        logsButton = new StatusButton(IconName.SCROLL, I18n.get(I18nKeys.UI_STATUS_LOGS), onLogs);
        activityButton = new StatusButton(IconName.TERMINAL, I18n.get(I18nKeys.UI_STATUS_ACTIVITY),
                onActivity);
        gitButton = new StatusButton(IconName.GIT, I18n.get(I18nKeys.UI_STATUS_GIT), onGit);

        JPanel spacer = new JPanel();
        spacer.setOpaque(false);

        add(leading, FStackAlignment.CENTER);
        add(spacer);
        setGrow(spacer, true);
        add(logsButton, FStackAlignment.CENTER);
        add(activityButton, FStackAlignment.CENTER);
        add(gitButton, FStackAlignment.CENTER);
    }

    /**
     * 更新状态文本与圆点语义。
     *
     * @param text  已本地化的状态文本
     * @param state 状态语义
     */
    public void setStatus(String text, State state) {
        statusLabel.setText(text);
        dot.setColor(switch (state) {
            case READY -> FableCodeTokens.SUCCESS;
            case BUSY -> FableCodeTokens.WARNING;
            case IDLE -> FableCodeTokens.TEXT_MUTED;
        });
        statusLabel.setToolTipText(text);
    }

    /**
     * 切换右侧辅助按钮的激活态。
     *
     * @param logs     日志抽屉是否打开
     * @param activity 活动抽屉是否打开
     * @param git      右侧 Git 面板是否展开
     */
    public void setToggles(boolean logs, boolean activity, boolean git) {
        logsButton.setSelected(logs);
        activityButton.setSelected(activity);
        gitButton.setSelected(git);
    }

    /**
     * 状态栏状态语义。
     */
    public enum State {
        /** 空闲/无任务。 */
        IDLE,
        /** 就绪/已连接。 */
        READY,
        /** 运行中（等待审批也归此类）。 */
        BUSY
    }

    /**
     * 状态栏右侧小按钮（高 20、圆角 4、12px）：框架无边框按钮 + 自定义度量。
     *
     * <p>激活态换成强调色柔和底与强调色文字；图标同步换色，避免「底变了字没变」。</p>
     */
    private static final class StatusButton extends JButton {

        /** 按钮图标名。 */
        private final transient IconName icon;

        /** 已本地化文案。 */
        private final String label;

        /**
         * 创建按钮。
         *
         * @param icon    图标名
         * @param label   已本地化文案
         * @param onClick 点击动作；null 表示该面板尚未提供（按钮禁用）
         */
        private StatusButton(IconName icon, String label, Runnable onClick) {
            this.icon = icon;
            this.label = label;
            setText(label);
            FButtonUI.setBorderless(this, true);
            FButtonUI.setMetrics(this, new FControlMetrics(BUTTON_HEIGHT, BUTTON_PADDING, 12, 4, 0));
            setCursor(Cursor.getPredefinedCursor(onClick == null
                    ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
            // 面板尚未提供的按钮保持禁用，避免给出可用假象（§12）。
            setEnabled(onClick != null);
            setToolTipText(onClick == null ? I18n.get(I18nKeys.UI_STATUS_LATER) : label);
            getAccessibleContext().setAccessibleName(label);
            if (onClick != null) {
                addActionListener(event -> onClick.run());
            }
            applyState(false);
        }

        /**
         * 切换激活态。
         *
         * @param selected 是否激活
         */
        private void setActive(boolean selected) {
            applyState(selected);
        }

        /**
         * 应用配色与图标颜色。
         *
         * @param selected 是否激活
         */
        private void applyState(boolean selected) {
            setIcon(FableCodeIcons.of(icon, BUTTON_ICON_SIZE,
                    selected ? FableCodeTokens.ACCENT_TEXT : FableCodeTokens.TEXT_MUTED));
            FButtonUI.setColors(this, selected
                    ? FControlColors.builder()
                        .normal(FableCodeTokens.ACCENT_SOFT, null, FableCodeTokens.ACCENT_TEXT)
                        .build()
                    : null);
            repaint();
        }
    }
}
