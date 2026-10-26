package com.fablecode.ui;

import com.fable.components.FButtonUI;
import com.fable.core.FableUI;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FJustify;
import com.fable.theme.FableSemanticType;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultEditorKit;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Objects;
import java.util.function.Function;

/**
 * 对话面板：消息视图 + 输入框 + 发送/停止。
 *
 * <p>所有视图更新都切回 Swing EDT；发送回调返回 {@code true} 时才清空输入框，避免
 * 无会话或任务运行中丢失用户输入。</p>
 */
public final class ChatPanel extends FStack {

    /** 输入框首选高度。 */
    private static final int INPUT_HEIGHT = 82;

    /** 输入框行数。 */
    private static final int INPUT_ROWS = 3;

    /** 发送回调。 */
    private final Function<String, Boolean> sendHandler;

    /** 停止回调。 */
    private final Runnable stopHandler;

    /** 消息视图。 */
    private final JTextPane transcript = new JTextPane();

    /** 消息滚动条。 */
    private final JScrollPane transcriptScroll;

    /** 输入框占位文案。 */
    private final String placeholder = I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER);

    /** 输入框；空且未聚焦时绘制占位文案。 */
    private final JTextArea input = new JTextArea(INPUT_ROWS, 40) {
        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (!getText().isEmpty() || isFocusOwner()) {
                return;
            }
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setColor(FableUI.getThemeColors().textColorPlaceholder());
                Insets insets = getInsets();
                copy.drawString(placeholder, insets.left,
                        insets.top + getFontMetrics(getFont()).getAscent());
            } finally {
                copy.dispose();
            }
        }
    };

    /** 发送按钮。 */
    private final JButton sendButton = new JButton();

    /** 停止按钮。 */
    private final JButton stopButton = new JButton();

    /** 基础字体。 */
    private final Font baseFont;

    /** 用户消息样式。 */
    private final SimpleAttributeSet userStyle = new SimpleAttributeSet();

    /** Agent 消息样式。 */
    private final SimpleAttributeSet agentStyle = new SimpleAttributeSet();

    /** 工具/提示样式。 */
    private final SimpleAttributeSet noticeStyle = new SimpleAttributeSet();

    /** 正文样式。 */
    private final SimpleAttributeSet bodyStyle = new SimpleAttributeSet();

    /** 当前是否处于 Agent 文本块中。 */
    private boolean agentStreaming;

    /**
     * 创建对话面板。
     *
     * @param sendHandler 发送回调，返回是否接受
     * @param stopHandler 停止回调
     */
    public ChatPanel(Function<String, Boolean> sendHandler, Runnable stopHandler) {
        super(8);
        this.sendHandler = Objects.requireNonNull(sendHandler, "sendHandler");
        this.stopHandler = Objects.requireNonNull(stopHandler, "stopHandler");
        this.baseFont = resolveBaseFont();
        configureStyles();
        configureTranscript();
        this.transcriptScroll = new JScrollPane(transcript);

        addGrowing(transcriptScroll);
        add(createInput());
        add(createButtons(), FStackAlignment.END);
        setBusy(false);
        appendHint(I18n.get(I18nKeys.UI_CHAT_EMPTY));
    }

    /**
     * 追加用户消息。
     *
     * @param text 文本
     */
    public void appendUser(String text) {
        runOnEdt(() -> {
            endAgentBlock();
            appendLine(I18n.get(I18nKeys.UI_CHAT_USER), userStyle);
            appendText(text + "\n\n", bodyStyle);
        });
    }

    /**
     * 追加 Agent 文本增量。
     *
     * @param text 文本片段
     */
    public void appendAgentText(String text) {
        runOnEdt(() -> {
            if (!agentStreaming) {
                endAgentBlock();
                appendLine(I18n.get(I18nKeys.UI_CHAT_AGENT), agentStyle);
                agentStreaming = true;
            }
            appendText(text, bodyStyle);
        });
    }

    /**
     * 追加工具状态。
     *
     * @param title  工具标题
     * @param status 状态
     */
    public void appendTool(String title, String status) {
        runOnEdt(() -> {
            endAgentBlock();
            appendLine(I18n.get(I18nKeys.UI_CHAT_TOOL,
                    title == null || title.isBlank()
                            ? I18n.get(I18nKeys.CLI_TOOL_UNKNOWN) : title,
                    status == null ? "" : status), noticeStyle);
        });
    }

    /**
     * 追加已本地化的提示。
     *
     * @param text 文本
     */
    public void appendHint(String text) {
        runOnEdt(() -> {
            endAgentBlock();
            appendLine(text, noticeStyle);
        });
    }

    /**
     * 按 message key 追加提示。
     *
     * @param messageKey 文案 key
     * @param args       参数
     */
    public void appendNotice(String messageKey, Object... args) {
        appendHint(I18n.get(messageKey, args));
    }

    /**
     * 设置运行状态。
     *
     * @param busy 是否运行中
     */
    public void setBusy(boolean busy) {
        sendButton.setEnabled(!busy);
        stopButton.setEnabled(busy);
    }

    /**
     * 将焦点移到输入框。
     */
    public void focusInput() {
        input.requestFocusInWindow();
    }

    /**
     * 清空对话视图。
     */
    public void clear() {
        runOnEdt(() -> {
            transcript.setText("");
            agentStreaming = false;
        });
    }

    /**
     * 创建输入框。
     *
     * @return 输入区域
     */
    private JScrollPane createInput() {
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        input.setBackground(FableUI.getThemeColors().inputBackground());
        input.setForeground(FableUI.getThemeColors().textColorRegular());
        input.setCaretColor(FableUI.getThemeColors().textColorRegular());
        input.setToolTipText(placeholder);
        input.getAccessibleContext().setAccessibleName(placeholder);
        input.getInputMap().put(
                KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "send-message");
        input.getInputMap().put(
                KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.CTRL_DOWN_MASK), "send-message");
        input.getInputMap().put(
                KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, InputEvent.SHIFT_DOWN_MASK),
                DefaultEditorKit.insertBreakAction);
        input.getActionMap().put("send-message", new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                sendCurrent();
            }
        });
        input.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                input.repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                input.repaint();
            }
        });
        input.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                input.repaint();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                input.repaint();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                input.repaint();
            }
        });

        JScrollPane scroll = new JScrollPane(input);
        scroll.setPreferredSize(new java.awt.Dimension(0, INPUT_HEIGHT));
        scroll.setBorder(BorderFactory.createLineBorder(
                FableUI.getThemeColors().borderColor(), 1, true));
        return scroll;
    }

    /**
     * 创建发送/停止按钮行。
     *
     * @return 按钮行
     */
    private FStack createButtons() {
        sendButton.setText(I18n.get(I18nKeys.UI_CHAT_SEND));
        FButtonUI.setType(sendButton, FButtonUI.FButtonType.PRIMARY);
        sendButton.addActionListener(event -> sendCurrent());

        stopButton.setText(I18n.get(I18nKeys.UI_CHAT_STOP));
        FButtonUI.setType(stopButton, FButtonUI.FButtonType.DANGER);
        stopButton.addActionListener(event -> stopHandler.run());

        FStack row = FStack.horizontal(8);
        row.setJustify(FJustify.END);
        row.add(stopButton, FStackAlignment.CENTER);
        row.add(sendButton, FStackAlignment.CENTER);
        return row;
    }

    /**
     * 发送当前输入。
     */
    private void sendCurrent() {
        String text = input.getText();
        if (text == null || text.isBlank()) {
            return;
        }
        if (Boolean.TRUE.equals(sendHandler.apply(text))) {
            input.setText("");
            input.requestFocusInWindow();
        }
    }

    /**
     * 配置消息视图。
     */
    private void configureTranscript() {
        transcript.setEditable(false);
        transcript.setMargin(new Insets(12, 12, 12, 12));
        transcript.setFont(baseFont);
        transcript.setBackground(FableUI.getThemeColors().contentBackground());
        transcript.setForeground(FableUI.getThemeColors().textColorRegular());
        transcript.setCaretColor(FableUI.getThemeColors().textColorRegular());
    }

    /**
     * 初始化富文本样式。
     */
    private void configureStyles() {
        applyBase(bodyStyle, FableUI.getThemeColors().textColorRegular(), false);
        applyBase(userStyle, FableUI.getThemeColors().semanticTextColor(FableSemanticType.PRIMARY), true);
        applyBase(agentStyle, FableUI.getThemeColors().semanticTextColor(FableSemanticType.SUCCESS), true);
        applyBase(noticeStyle, FableUI.getThemeColors().semanticTextColor(FableSemanticType.WARNING), false);
    }

    /**
     * 应用基础样式。
     *
     * @param style 样式
     * @param color 颜色
     * @param bold  是否加粗
     */
    private void applyBase(SimpleAttributeSet style, java.awt.Color color, boolean bold) {
        StyleConstants.setFontFamily(style, baseFont.getFamily());
        StyleConstants.setFontSize(style, baseFont.getSize());
        StyleConstants.setForeground(style, color);
        StyleConstants.setBold(style, bold);
    }

    /**
     * 追加一行带样式的文本。
     *
     * @param text  文本
     * @param style 样式
     */
    private void appendLine(String text, SimpleAttributeSet style) {
        appendText(text + "\n", style);
    }

    /**
     * 追加文本并滚动到底部。
     *
     * @param text  文本
     * @param style 样式
     */
    private void appendText(String text, SimpleAttributeSet style) {
        if (text == null || text.isEmpty()) {
            return;
        }
        StyledDocument document = transcript.getStyledDocument();
        try {
            document.insertString(document.getLength(), text, style);
        } catch (BadLocationException e) {
            // 追加位置由文档长度计算，正常不会失败；失败时保留已有消息。
            return;
        }
        JScrollBar bar = transcriptScroll.getVerticalScrollBar();
        bar.setValue(bar.getMaximum());
    }

    /**
     * 结束当前 Agent 文本块。
     */
    private void endAgentBlock() {
        if (agentStreaming) {
            appendText("\n\n", bodyStyle);
            agentStreaming = false;
        }
    }

    /**
     * 在 EDT 上执行。
     *
     * @param action 动作
     */
    private static void runOnEdt(Runnable action) {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
        } else {
            SwingUtilities.invokeLater(action);
        }
    }

    /**
     * 获取 LAF 字体。
     *
     * @return 基础字体
     */
    private static Font resolveBaseFont() {
        Font font = javax.swing.UIManager.getFont("TextArea.font");
        return font == null ? new Font(Font.SANS_SERIF, Font.PLAIN, 14) : font;
    }
}
