package com.fablecode.ui.conversation;

import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputMethodEvent;
import java.awt.event.InputMethodListener;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * 输入器（原型 {@code .composer}）：轻边框圆角容器 = 多行输入区 + 底部操作栏。
 *
 * <p>行为按 {@code docs/UI_DESIGN.md} §6.3 / §6.4：</p>
 * <ul>
 *   <li>高度随内容增长（52 → 200），超过上限内部滚动，最多占中央区高度的 30% 由外层约束；</li>
 *   <li>Enter 发送、Shift+Enter 换行、Ctrl+Enter 也发送；输入法组合期间 Enter 不发送；</li>
 *   <li>空白不能发送；未就绪/取消中禁用发送；运行中主按钮变为 Stop（宽度稳定，不抖动）；</li>
 *   <li>提交被应用层接受前不清空草稿（由 {@link #clearDraft()} 由调用方在真正接受后触发）。</li>
 * </ul>
 *
 * <p>本类只持有草稿与按钮状态，不含任何 ACP 逻辑：发送与停止通过监听器交给应用层。</p>
 */
public final class ComposerPanel extends JPanel {

    /** 输入区最小高度（原型 min-height 52）。 */
    private static final int MIN_INPUT_HEIGHT = WorkbenchMetrics.COMPOSER_MIN_HEIGHT;

    /** 输入区最大高度（原型 max-height 200）。 */
    private static final int MAX_INPUT_HEIGHT = WorkbenchMetrics.COMPOSER_MAX_HEIGHT;

    /** 输入区左右内边距（原型 11 12 2）。 */
    private static final int INPUT_PADDING_X = 12;

    /** 输入区上内边距。 */
    private static final int INPUT_PADDING_TOP = 11;

    /** 输入区下内边距。 */
    private static final int INPUT_PADDING_BOTTOM = 2;

    /** 操作栏高度（原型按钮 30 + 上下留白）。 */
    private static final int BAR_HEIGHT = 40;

    /** 主按钮高度（原型 .composer .btn 30）。 */
    private static final int ACTION_HEIGHT = 30;

    /** 主按钮左右内边距。 */
    private static final int ACTION_PADDING = 11;

    /** 主按钮图标尺寸（原型 15）。 */
    private static final int ACTION_ICON_SIZE = 15;

    /** 操作栏左右内边距（原型 2 8 8 12）。 */
    private static final int BAR_PADDING_LEFT = 12;

    /** 操作栏右内边距。 */
    private static final int BAR_PADDING_RIGHT = 8;

    /** 草稿输入区。 */
    private final transient PlaceholderArea input = new PlaceholderArea();

    /** 主按钮（Send / Stop 共用同一实例，保证宽度稳定不跳动）。 */
    private final transient ActionButton actionButton = new ActionButton();

    /** 底部提示文案。 */
    private final transient JLabel hintLabel = new JLabel();

    /** 输入区滚动容器。 */
    private final transient JScrollPane inputScroll;

    /** 发送监听器。 */
    private final transient List<Consumer<String>> sendListeners = new CopyOnWriteArrayList<>();

    /** 停止监听器。 */
    private final transient List<Runnable> stopListeners = new CopyOnWriteArrayList<>();

    /** 当前会话状态。 */
    private transient ConversationState state = ConversationState.READY;

    /** 当前 Agent 名称（用于占位文案 "Message OpenCode…"，来自配置，不翻译）。 */
    private transient String agentName = "";

    /** 输入法是否正在组合（组合期间 Enter 不发送）。 */
    private transient boolean composing;

    /**
     * 创建输入器。
     */
    public ComposerPanel() {
        super(new com.fable.layout.FStackLayout(FStackDirection.VERTICAL, 0));
        setOpaque(false);

        input.setFont(FableCodeTokens.fontBody());
        input.setForeground(FableCodeTokens.text());
        input.setCaretColor(FableCodeTokens.text());
        input.setOpaque(false);
        input.setBorder(BorderFactory.createEmptyBorder(INPUT_PADDING_TOP, INPUT_PADDING_X,
                INPUT_PADDING_BOTTOM, INPUT_PADDING_X));
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setRows(1);
        // 可访问名称与占位文案分开：占位只是提示，名称要在输入后依然可读。
        input.getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_CHAT_INPUT_LABEL));
        input.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                onDraftChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                onDraftChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                onDraftChanged();
            }
        });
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
        input.addInputMethodListener(new InputMethodListener() {
            @Override
            public void inputMethodTextChanged(InputMethodEvent event) {
                // 组合中 = 送到输入法的字符数多于「已提交」数；全部提交后立即复位，
                // 这样「回车确认候选词」不会被当成发送，而英文输入的回车照常发送。
                int committed = event.getCommittedCharacterCount();
                int total = 0;
                if (event.getText() != null) {
                    total = event.getText().getEndIndex() - event.getText().getBeginIndex();
                }
                composing = total > committed;
            }

            @Override
            public void caretPositionChanged(InputMethodEvent event) {
                // 与本类行为无关。
            }
        });
        installKeyBindings();

        inputScroll = new JScrollPane(input, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        inputScroll.setBorder(BorderFactory.createEmptyBorder());
        inputScroll.setOpaque(false);
        inputScroll.getViewport().setOpaque(false);
        inputScroll.setPreferredSize(new Dimension(0, MIN_INPUT_HEIGHT));
        add(inputScroll);

        add(createBar());
        syncState();
    }

    /**
     * 安装键位：Enter 发送、Shift+Enter 换行、Ctrl/Cmd+Enter 发送。
     *
     * <p>用 InputMap/ActionMap 而不是 KeyListener，避免焦点移动或输入法吞键时丢事件。</p>
     */
    private void installKeyBindings() {
        input.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "composer.send");
        input.getActionMap().put("composer.send", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (composing) {
                    // 输入法组合期间 Enter 属于「确认候选词」，绝不能被当成发送。
                    return;
                }
                submit();
            }
        });
        input.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, KeyEvent.CTRL_DOWN_MASK),
                "composer.send");
        input.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER,
                KeyEvent.META_DOWN_MASK), "composer.send");
        // Shift+Enter 走「插入换行」的默认行为，这里显式绑定以免被上层键位覆盖。
        input.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, KeyEvent.SHIFT_DOWN_MASK),
                "composer.newline");
        input.getActionMap().put("composer.newline", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                input.insert("\n", input.getCaretPosition());
            }
        });
    }

    /**
     * 创建底部操作栏：提示文案 + 主按钮。
     *
     * @return 操作栏
     */
    private JPanel createBar() {
        FStack bar = new FStack(FStackDirection.HORIZONTAL, 8);
        bar.setOpaque(false);
        bar.setPreferredSize(new Dimension(0, BAR_HEIGHT));
        bar.setBorder(BorderFactory.createEmptyBorder(2, BAR_PADDING_LEFT, 8, BAR_PADDING_RIGHT));

        hintLabel.setFont(FableCodeTokens.fontMeta());
        hintLabel.setForeground(FableCodeTokens.textMuted());
        bar.add(hintLabel, FStackAlignment.CENTER);

        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        bar.add(spacer);
        bar.setGrow(spacer, true);

        bar.add(actionButton, FStackAlignment.CENTER);
        return bar;
    }

    /**
     * 注册发送监听器。
     *
     * @param listener 收到「已通过本地校验」的草稿文本
     */
    public void addSendListener(Consumer<String> listener) {
        if (listener != null) {
            sendListeners.add(listener);
        }
    }

    /**
     * 注册停止监听器。
     *
     * @param listener 停止回调
     */
    public void addStopListener(Runnable listener) {
        if (listener != null) {
            stopListeners.add(listener);
        }
    }

    /**
     * 设置会话状态：驱动提示文案、主按钮形态与可编辑性（§6.4 状态矩阵）。
     *
     * @param state 会话状态
     */
    public void setState(ConversationState state) {
        this.state = state == null ? ConversationState.READY : state;
        syncState();
    }

    /**
     * 取当前状态。
     *
     * @return 会话状态
     */
    public ConversationState getState() {
        return state;
    }

    /**
     * 取当前草稿。
     *
     * @return 草稿文本
     */
    public String draft() {
        return input.getText();
    }

    /**
     * 设置草稿（不触发发送；用于「Restore to input」与草稿隔离恢复）。
     *
     * @param text 草稿文本，可为 null
     */
    public void setDraft(String text) {
        input.setText(text == null ? "" : text);
        input.setCaretPosition(input.getText().length());
        resizeInput();
    }

    /**
     * 清空草稿并复位高度（仅在应用层接受本轮提交后调用）。
     */
    public void clearDraft() {
        input.setText("");
        resizeInput();
    }

    /**
     * 把焦点放到输入区。
     */
    public void focusInput() {
        input.requestFocusInWindow();
    }

    /**
     * 取输入区（供测试与上层做 IME / 选区相关处理）。
     *
     * @return 文本域
     */
    JTextArea inputArea() {
        return input;
    }

    /**
     * 取主按钮（供测试断言发送/停止形态）。
     *
     * @return 主按钮
     */
    JButton actionButton() {
        return actionButton;
    }

    /**
     * 草稿变化：重算高度与按钮可用性。
     */
    private void onDraftChanged() {
        resizeInput();
        syncActionEnabled();
    }

    /**
     * 按内容行数调整输入区高度（52 → 200，超出后内部滚动）。
     *
     * <p>行数用 {@code FontMetrics} 估算而不是取 {@code scrollHeight}：Swing 的文本域
     * 在换行后没有现成的「已排版高度」API，按「显式换行数 + 宽度溢出额外行数」计算
     * 最稳定，也不会在增量输入时抖动。</p>
     */
    private void resizeInput() {
        int height = Math.max(MIN_INPUT_HEIGHT, Math.min(MAX_INPUT_HEIGHT, measureContentHeight()));
        if (inputScroll.getPreferredSize().height != height) {
            inputScroll.setPreferredSize(new Dimension(0, height));
            inputScroll.revalidate();
            revalidate();
        }
    }

    /**
     * 估算输入区需要的高度（含内边距）。
     *
     * @return 高度（像素）
     */
    private int measureContentHeight() {
        FontMetrics metrics = input.getFontMetrics(input.getFont());
        int lineHeight = metrics.getHeight();
        int available = Math.max(1, inputScroll.getWidth() > 0
                ? inputScroll.getWidth() : WorkbenchMetrics.MESSAGE_COLUMN_WIDTH);
        int textWidth = Math.max(1, available - INPUT_PADDING_X * 2 - 16);
        int rows = 0;
        String text = input.getText();
        if (text.isEmpty()) {
            rows = 1;
        } else {
            for (String line : text.split("\r?\n", -1)) {
                rows += Math.max(1, (int) Math.ceil(
                        (double) metrics.stringWidth(line.isEmpty() ? " " : line) / textWidth));
            }
        }
        return rows * lineHeight + INPUT_PADDING_TOP + INPUT_PADDING_BOTTOM;
    }

    /**
     * 同步状态相关外观：提示文案、主按钮形态、输入区可编辑性。
     */
    private void syncState() {
        hintLabel.setText(I18n.get(state.hintKey()));
        input.setEditable(state.isDraftEditable());
        input.setToolTipText(placeholderText());
        actionButton.applyState(state);
        syncActionEnabled();
        repaint();
    }

    /**
     * 设置 Agent 名称并刷新占位文案。
     *
     * @param name Agent 名称（来自配置，不翻译），可为 null
     */
    public void setAgentName(String name) {
        this.agentName = name == null ? "" : name;
        input.setToolTipText(placeholderText());
        input.repaint();
    }

    /**
     * 按状态与 Agent 名称解析占位文案（原型按 idle / running / waiting 三档切换）。
     *
     * @return 占位文案
     */
    private String placeholderText() {
        return switch (state) {
            case RUNNING -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_RUNNING);
            case WAITING_APPROVAL -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_WAITING);
            case CANCELLING, FAILED, NO_SESSION, READY -> agentName.isBlank()
                    ? I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER)
                    : I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_AGENT, agentName);
        };
    }

    /**
     * 同步主按钮可用性：可发送时按草稿是否为空；任务中（Stop）恒可点（取消中除外）。
     */
    private void syncActionEnabled() {
        if (state == ConversationState.CANCELLING) {
            actionButton.setEnabled(false);
            return;
        }
        if (state.isTaskActive()) {
            actionButton.setEnabled(true);
            return;
        }
        actionButton.setEnabled(state.isSendable() && !input.getText().isBlank());
    }

    /**
     * 本地校验并派发一次发送。
     */
    private void submit() {
        if (!state.isSendable()) {
            return;
        }
        String text = input.getText();
        if (text.isBlank()) {
            return;
        }
        // 应用层接受前不清空草稿（§6.3），由调用方在确认接受后调 clearDraft()。
        for (Consumer<String> listener : sendListeners) {
            listener.accept(text);
        }
    }

    /**
     * 派发一次停止。
     */
    private void requestStop() {
        for (Runnable listener : stopListeners) {
            listener.run();
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(FableCodeTokens.surface());
            copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS_INPUT,
                    WorkbenchMetrics.RADIUS_INPUT);
            // 聚焦时边框提亮为强调色（原型 focus-within），其余时候是普通边框。
            copy.setColor(input.isFocusOwner()
                    ? FableCodeTokens.alpha(FableCodeTokens.accent(), 140)
                    : FableCodeTokens.border());
            copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1,
                    WorkbenchMetrics.RADIUS_INPUT, WorkbenchMetrics.RADIUS_INPUT);
        } finally {
            copy.dispose();
        }
        super.paintComponent(graphics);
    }

    /**
     * 空文本时绘制占位文案的多行输入区；占位内容由外部按状态提供。
     */
    private final class PlaceholderArea extends JTextArea {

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
                copy.setColor(FableCodeTokens.textMuted());
                copy.setFont(getFont());
                FontMetrics metrics = copy.getFontMetrics();
                copy.drawString(placeholderText(), getInsets().left,
                        getInsets().top + metrics.getAscent());
            } finally {
                copy.dispose();
            }
        }
    }

    /**
     * 主操作按钮：可发送时 Send（主色实心）、任务中 Stop（低强调危险描边）。
     *
     * <p>同一个实例切换形态，宽度按最大文案固定，避免「Send ↔ Stop」时按钮跳动
     * （§4.3「加载时保持宽度」的同一原则）。</p>
     */
    private final class ActionButton extends JButton {

        /** 图标与文字之间的间距（与框架按钮内部一致，用于估算稳定宽度）。 */
        private static final int ICON_TEXT_GAP = 6;

        /**
         * 创建按钮。
         */
        private ActionButton() {
            FButtonUI.setMetrics(this, new FControlMetrics(ACTION_HEIGHT, ACTION_PADDING, 13,
                    WorkbenchMetrics.RADIUS, 0));
            FButtonUI.setBorderWidth(this, 0f);
            FButtonUI.setColors(this, FControlColors.builder()
                    .normal(FableCodeTokens.accent(), null, Color.WHITE)
                    .hover(FableCodeTokens.accentHover(), null, Color.WHITE)
                    .pressed(FableCodeTokens.accent(), null, Color.WHITE)
                    .disabled(FableCodeTokens.raised(), null, FableCodeTokens.textMuted())
                    .build());
            setText(I18n.get(I18nKeys.UI_CHAT_SEND));
            setIcon(FableCodeIcons.of(IconName.ARROW_UP, ACTION_ICON_SIZE, Color.WHITE));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            syncStableWidth();
            getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_CHAT_SEND));
            addActionListener(event -> {
                if (state.isTaskActive()) {
                    requestStop();
                } else {
                    submit();
                }
            });
        }

        /**
         * 按会话状态切换形态（文案、图标、配色、可访问名称）。
         *
         * @param state 会话状态
         */
        private void applyState(ConversationState state) {
            boolean stop = state.isTaskActive();
            boolean primary = !stop;
            setText(I18n.get(stop ? I18nKeys.UI_CHAT_STOP : I18nKeys.UI_CHAT_SEND));
            if (state == ConversationState.CANCELLING) {
                setText(I18n.get(I18nKeys.UI_CHAT_STOPPING));
            }
            // 图标颜色跟随文字：主色实心上是白字，Stop 是危险描边配浅红字（原型 btn-danger）。
            Color iconColor = primary ? Color.WHITE : FableCodeTokens.danger();
            setIcon(FableCodeIcons.of(stop ? IconName.SQUARE : IconName.ARROW_UP, ACTION_ICON_SIZE,
                    iconColor));
            if (primary) {
                FButtonUI.setBorderWidth(this, 0f);
                FButtonUI.setColors(this, FControlColors.builder()
                        .normal(FableCodeTokens.accent(), null, Color.WHITE)
                        .hover(FableCodeTokens.accentHover(), null, Color.WHITE)
                        .pressed(FableCodeTokens.accent(), null, Color.WHITE)
                        .disabled(FableCodeTokens.raised(), null, FableCodeTokens.textMuted())
                        .build());
            } else {
                // Stop：透明底 + 危险色描边与文字（原型 .btn-danger），不用主色抢视觉。
                FButtonUI.setBorderWidth(this, 1f);
                FButtonUI.setBorderColor(this, FableCodeTokens.alpha(FableCodeTokens.danger(), 115));
                FButtonUI.setColors(this, FControlColors.builder()
                        .normal(null, null, FableCodeTokens.dangerText())
                        .hover(FableCodeTokens.alpha(FableCodeTokens.danger(), 26),
                                FableCodeTokens.alpha(FableCodeTokens.danger(), 165),
                                FableCodeTokens.dangerTextStrong())
                        .pressed(FableCodeTokens.alpha(FableCodeTokens.danger(), 40),
                                FableCodeTokens.alpha(FableCodeTokens.danger(), 180),
                                FableCodeTokens.dangerTextStrong())
                        .disabled(null, FableCodeTokens.border(), FableCodeTokens.textMuted())
                        .build());
            }
            syncStableWidth();
            setToolTipText(I18n.get(stop ? I18nKeys.UI_CHAT_STOP_HINT : I18nKeys.UI_CHAT_SEND_HINT));
            getAccessibleContext().setAccessibleName(getText());
            revalidate();
            repaint();
        }

        /**
         * 首选宽度取「三种形态里最宽的那个文案」，且每次都用**当前**字体度量现算。
         *
         * <p>不能构造期算一次就写死：高 DPI 下字体度量会变大，写死的宽度会把 "Send" 裁成
         * "Se…"。{@code FButtonUI.setMinWidth} 自 0.1.1 复查起对 PRIMARY 形态已生效，但那是
         * 一次性取值，字体变化后仍会留下旧下限；这里每次布局现算，Send ↔ Stop ↔ Stopping
         * 切换与缩放变化都不会跳动。</p>
         *
         * @return 首选尺寸
         */
        @Override
        public Dimension getPreferredSize() {
            Dimension base = super.getPreferredSize();
            FontMetrics metrics = getFontMetrics(getFont());
            int widest = 0;
            for (String key : new String[] {I18nKeys.UI_CHAT_SEND, I18nKeys.UI_CHAT_STOP,
                    I18nKeys.UI_CHAT_STOPPING}) {
                widest = Math.max(widest, metrics.stringWidth(I18n.get(key)));
            }
            int stable = widest + ACTION_ICON_SIZE + ICON_TEXT_GAP + ACTION_PADDING * 2;
            return new Dimension(Math.max(base.width, stable), ACTION_HEIGHT);
        }

        /**
         * 形态切换后让父级重新取宽度（保证切换时不残留旧宽度）。
         */
        private void syncStableWidth() {
            revalidate();
        }
    }

    /**
     * 状态提示：供外部（状态栏）读取当前主行动的说明文案。
     *
     * @return 提示文案
     */
    public String hintText() {
        return hintLabel.getText();
    }

    /**
     * 判断输入区是否获得焦点（供预览截图与测试使用）。
     *
     * @return true 表示聚焦
     */
    public boolean isInputFocused() {
        return input.isFocusOwner();
    }

    /**
     * 取某个状态对应的主按钮图标（供测试核对形态）。
     *
     * @param state 会话状态
     * @return 图标名
     */
    static IconName iconNameOf(ConversationState state) {
        return state.isTaskActive() ? IconName.SQUARE : IconName.ARROW_UP;
    }
}
