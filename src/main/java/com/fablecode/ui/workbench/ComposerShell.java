package com.fablecode.ui.workbench;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;

/**
 * 输入器外壳（骨架阶段不含发送行为）。
 *
 * <p>结构：圆角容器（8）内放多行输入区与底部工具条（提示文案 + 主按钮）。发送按钮当前
 * 处于禁用态——本阶段没有可用会话，不能用“看起来能发送”的假能力冒充真实功能（§12）。
 * 自动增高、Enter / Shift+Enter / IME 组合输入留到对话阶段。</p>
 */
public final class ComposerShell extends FStack {

    /** 输入区默认高度。 */
    private static final int INPUT_HEIGHT = WorkbenchMetrics.COMPOSER_MIN_HEIGHT;

    /** 主按钮高度。 */
    private static final int SEND_HEIGHT = 30;

    /** 主按钮图标尺寸。 */
    private static final int SEND_ICON_SIZE = 15;

    /** 主按钮左右内边距。 */
    private static final int SEND_PADDING = 11;

    /** 输入区文本域。 */
    private final PlaceholderArea input = new PlaceholderArea();

    /**
     * 创建输入器外壳。
     */
    public ComposerShell() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(false);

        input.setFont(FableCodeTokens.FONT_BODY);
        input.setForeground(FableCodeTokens.TEXT);
        input.setCaretColor(FableCodeTokens.TEXT);
        input.setOpaque(false);
        input.setBorder(BorderFactory.createEmptyBorder(11, 12, 2, 12));
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setRows(2);
        input.getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER));
        input.setToolTipText(I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER));
        input.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                repaint();
            }
        });

        JScrollPane inputScroll = new JScrollPane(input, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        inputScroll.setBorder(BorderFactory.createEmptyBorder());
        inputScroll.setOpaque(false);
        inputScroll.getViewport().setOpaque(false);
        inputScroll.setPreferredSize(new Dimension(0, INPUT_HEIGHT));
        add(inputScroll);

        FStack bar = new FStack(FStackDirection.HORIZONTAL, 8);
        bar.setOpaque(false);
        bar.setBorder(BorderFactory.createEmptyBorder(2, 12, 8, 8));
        JLabel hint = new JLabel(I18n.get(I18nKeys.UI_CHAT_COMPOSER_HINT));
        hint.setFont(FableCodeTokens.FONT_META);
        hint.setForeground(FableCodeTokens.TEXT_MUTED);
        bar.add(hint, FStackAlignment.CENTER);
        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        bar.add(spacer);
        bar.setGrow(spacer, true);
        bar.add(new SendButton(), FStackAlignment.CENTER);
        add(bar);
    }

    /**
     * 取输入区文本域（供后续对话阶段接线）。
     *
     * @return 文本域
     */
    public JTextArea input() {
        return input;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(FableCodeTokens.SURFACE);
            copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS_INPUT,
                    WorkbenchMetrics.RADIUS_INPUT);
            copy.setColor(input.isFocusOwner()
                    ? FableCodeTokens.alpha(FableCodeTokens.ACCENT, 140)
                    : FableCodeTokens.BORDER);
            copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                    WorkbenchMetrics.RADIUS_INPUT, WorkbenchMetrics.RADIUS_INPUT);
        } finally {
            copy.dispose();
        }
    }

    /**
     * 空文本时绘制占位文案的多行输入区。
     */
    private static final class PlaceholderArea extends JTextArea {

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (!getText().isEmpty()) {
                return;
            }
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                copy.setColor(FableCodeTokens.TEXT_MUTED);
                copy.setFont(getFont());
                FontMetrics metrics = copy.getFontMetrics();
                copy.drawString(I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER), getInsets().left,
                        getInsets().top + metrics.getAscent());
            } finally {
                copy.dispose();
            }
        }
    }

    /**
     * 主操作按钮：Send（30 高、主色实心，禁用时退为凹陷底 + 次要文字）。
     *
     * <p>0.1.0 起用框架按钮 + 四态配色：主色底、白字、悬停提亮、禁用灰化都由配色描述，
     * 不再自绘。骨架阶段没有可用会话，按钮保持禁用（§12：不假装可用）。</p>
     */
    private static final class SendButton extends JButton {

        /**
         * 创建按钮。
         */
        private SendButton() {
            setText(I18n.get(I18nKeys.UI_CHAT_SEND));
            FButtonUI.setType(this, FButtonUI.FButtonType.PRIMARY);
            FButtonUI.setMetrics(this, new FControlMetrics(SEND_HEIGHT, SEND_PADDING, 13,
                    WorkbenchMetrics.RADIUS, 0));
            // 原型主按钮无描边：只靠填充区分状态（实心主色 / 禁用凹陷底）。
            FButtonUI.setBorderWidth(this, 0f);
            FButtonUI.setColors(this, FControlColors.builder()
                    .normal(FableCodeTokens.ACCENT, null, Color.WHITE)
                    .hover(new Color(0x8B, 0x8E, 0xF8), null, Color.WHITE)
                    .disabled(FableCodeTokens.RAISED, null, FableCodeTokens.TEXT_MUTED)
                    .build());
            setEnabled(false);
            setToolTipText(I18n.get(I18nKeys.UI_CHAT_NOT_CONNECTED));
            getAccessibleContext().setAccessibleName(getText());
            updateIcon();
            addPropertyChangeListener("enabled", event -> updateIcon());
        }

        /**
         * 按启用状态刷新图标颜色（图标是静态对象，不随文字色自动变化）。
         */
        private void updateIcon() {
            setIcon(FableCodeIcons.of(IconName.ARROW_UP, SEND_ICON_SIZE,
                    isEnabled() ? Color.WHITE : FableCodeTokens.TEXT_MUTED));
        }
    }
}
