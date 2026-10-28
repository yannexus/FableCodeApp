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
    private final StatusDot dot = new StatusDot(FableCodeTokens.textMuted());

    /** 状态文本。 */
    private final JLabel statusLabel = new JLabel();

    /** 日志按钮。 */
    private final StatusButton logsButton;

    /** 活动按钮。 */
    private final StatusButton activityButton;

    /** Git 按钮。 */
    private final StatusButton gitButton;

    /** 常驻提示（默认隐藏；用于日志不可写这类需要一直看见的降级）。 */
    private final StatusNotice notice = new StatusNotice();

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
        setBackground(FableCodeTokens.surface());
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(0, 12, 0, 8)));
        setGap(ITEM_GAP);

        statusLabel.setFont(FableCodeTokens.fontStatus());
        statusLabel.setForeground(FableCodeTokens.textMuted());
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
        add(notice, FStackAlignment.CENTER);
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
            case READY -> FableCodeTokens.success();
            case BUSY -> FableCodeTokens.warning();
            case FAILED -> FableCodeTokens.danger();
            case IDLE -> FableCodeTokens.textMuted();
        });
        statusLabel.setToolTipText(text);
    }

    /**
     * 设置常驻提示（例如日志文件不可写）：错误不得自动消失，这类降级同理，
     * 因此在状态栏一直可见，并可点击跳到详情（{@code UI_DESIGN.md} §10）。
     *
     * @param text    已本地化文案；null 或空白表示清除
     * @param onClick 点击动作（通常打开日志抽屉），可为 null 表示仅提示
     */
    public void setNotice(String text, Runnable onClick) {
        boolean visible = text != null && !text.isBlank();
        notice.apply(text, onClick);
        if (notice.isVisible() != visible) {
            notice.setVisible(visible);
            revalidate();
            repaint();
        }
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
        BUSY,
        /** 失败/连接失效：圆点用危险色，和会话头、标题栏保持一致。 */
        FAILED
    }

    /**
     * 状态栏常驻提示（警告色图标 + 单行文案，可点击跳转详情）。
     *
     * <p>用按钮而不是 {@code JLabel} + 鼠标监听：键盘也要能到（Tab + Enter），
     * 并且点击目标要有一个明确的可访问名称（{@code UI_DESIGN.md} §11.3）。</p>
     */
    private static final class StatusNotice extends JButton {

        /** 提示高度（与右侧辅助按钮同高）。 */
        private static final int NOTICE_HEIGHT = 20;

        /** 提示图标尺寸。 */
        private static final int NOTICE_ICON_SIZE = 12;

        /** 点击回调。 */
        private transient Runnable onClick;

        /**
         * 创建提示（默认隐藏）。
         */
        private StatusNotice() {
            setText("");
            FButtonUI.setBorderless(this, true);
            FButtonUI.setMetrics(this, new FControlMetrics(NOTICE_HEIGHT, 6, 12, 4, 0));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setVisible(false);
            addActionListener(event -> {
                if (onClick != null) {
                    onClick.run();
                }
            });
        }

        /**
         * 应用文案与点击动作。
         *
         * @param text    已本地化文案
         * @param action  点击动作，可为 null
         */
        private void apply(String text, Runnable action) {
            this.onClick = action;
            if (text == null || text.isBlank()) {
                setText("");
                setIcon(null);
                setToolTipText(null);
                getAccessibleContext().setAccessibleName("");
                return;
            }
            setText(text);
            setIcon(FableCodeIcons.of(IconName.ALERT, NOTICE_ICON_SIZE,
                    FableCodeTokens.warningStrong()));
            FButtonUI.setColors(this, FControlColors.builder()
                    .normal(null, null, FableCodeTokens.warningText())
                    .hover(FableCodeTokens.raised(), null, FableCodeTokens.warningStrong())
                    .build());
            setToolTipText(action == null ? text : I18n.get(I18nKeys.UI_ERROR_OPEN_LOGS));
            getAccessibleContext().setAccessibleName(text);
            setEnabled(action != null);
        }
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
                    selected ? FableCodeTokens.accentContrast() : FableCodeTokens.textMuted()));
            FButtonUI.setColors(this, selected
                    ? FControlColors.builder()
                        .normal(FableCodeTokens.accentSoft(), null, FableCodeTokens.accentContrast())
                        .build()
                    : null);
            repaint();
        }
    }
}
