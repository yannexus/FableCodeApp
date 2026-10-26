package com.fablecode.ui;

import com.fable.components.FButtonUI;
import com.fable.core.FableUI;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FJustify;
import com.fable.components.FText;
import com.fable.config.FableControlSize;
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
import java.awt.FontMetrics;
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
    private static final int INPUT_HEIGHT = 96;

    /** 输入区最大宽度，避免宽屏下输入行过长。 */
    private static final int COMPOSER_MAX_WIDTH = 920;

    /** 会话标题栏底边内距。 */
    private static final int HEADER_BOTTOM_GAP = 10;

    /** 输入框行数。 */
    private static final int INPUT_ROWS = 3;

    /** 发送回调。 */
    private final Function<String, Boolean> sendHandler;

    /** 停止回调。 */
    private final Runnable stopHandler;

    /** 消息视图。 */
    private final JTextPane transcript;

    /** 消息滚动条。 */
    private final JScrollPane transcriptScroll;

    /** 输入框占位文案。 */
    private final String placeholder = I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER);

    /** 输入框；空且未聚焦时绘制占位文案。 */
    private final JTextArea input = new JTextArea(INPUT_ROWS, 40) {
        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            if (!getText().isEmpty()) {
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

    /** 标题下方的实时会话状态。 */
    private final FText sessionStatus = new FText(I18n.get(I18nKeys.UI_STATUS_READY));

    /** 基础字体。 */
    private final Font baseFont;

    /** 用户消息样式。 */
    private final SimpleAttributeSet userStyle = new SimpleAttributeSet();

    /** Agent 消息样式。 */
    private final SimpleAttributeSet agentStyle = new SimpleAttributeSet();

    /** 工具/提示样式。 */
    private final SimpleAttributeSet noticeStyle = new SimpleAttributeSet();

    /** 错误提示样式。 */
    private final SimpleAttributeSet errorStyle = new SimpleAttributeSet();

    /** 正文样式。 */
    private final SimpleAttributeSet bodyStyle = new SimpleAttributeSet();

    /** 代码块样式。 */
    private final SimpleAttributeSet codeStyle = new SimpleAttributeSet();

    /** 当前是否处于 Agent 文本块中。 */
    private boolean agentStreaming;

    /** 当前是否处于 Markdown 代码块中。 */
    private boolean agentCodeBlock;

    /** 当前是否位于行首（用于识别三反引号围栏）。 */
    private boolean agentAtLineStart = true;

    /** 当前是否正在跳过围栏行的语言标记。 */
    private boolean agentFenceLine;

    /** 行首已收集的反引号数量。 */
    private int agentFenceProbe;

    /**
     * 创建对话面板。
     *
     * @param sendHandler 发送回调，返回是否接受
     * @param stopHandler 停止回调
     */
    public ChatPanel(Function<String, Boolean> sendHandler, Runnable stopHandler) {
        super(0);
        this.sendHandler = Objects.requireNonNull(sendHandler, "sendHandler");
        this.stopHandler = Objects.requireNonNull(stopHandler, "stopHandler");
        this.baseFont = resolveBaseFont();
        this.transcript = new JTextPane() {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                if (getDocument().getLength() == 0) {
                    paintEmptyState(graphics);
                }
            }
        };
        configureStyles();
        configureTranscript();
        this.transcriptScroll = new JScrollPane(transcript);
        configureScrollPane(transcriptScroll);

        add(createSessionHeader());
        addGrowing(transcriptScroll);
        add(createComposer());
        setBusy(false);
    }

    /**
     * 追加用户消息。
     *
     * @param text 文本
     */
    public void appendUser(String text) {
        runOnEdt(() -> {
            endAgentBlock();
            appendRole(I18n.get(I18nKeys.UI_CHAT_USER), userStyle);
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
                appendRole(I18n.get(I18nKeys.UI_CHAT_AGENT), agentStyle);
                agentStreaming = true;
                agentAtLineStart = true;
                agentFenceProbe = 0;
                agentFenceLine = false;
                agentCodeBlock = false;
            }
            appendAgentChunk(text == null ? "" : text);
        });
    }

    /**
     * 逐块渲染 Agent 文本，识别 Markdown 三反引号代码围栏。
     *
     * <p>只在行首识别围栏，避免把行内反引号误判为代码块；围栏行本身不显示，
     * 代码内容使用等宽字体和浅色底。</p>
     *
     * @param text 文本片段
     */
    private void appendAgentChunk(String text) {
        StringBuilder pending = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (agentFenceLine) {
                if (current == '\n') {
                    agentFenceLine = false;
                    agentAtLineStart = true;
                }
                continue;
            }
            if (agentAtLineStart) {
                if (current == '`' && agentFenceProbe < 3) {
                    flushAgentPending(pending);
                    agentFenceProbe++;
                    if (agentFenceProbe == 3) {
                        agentCodeBlock = !agentCodeBlock;
                        agentFenceLine = true;
                        agentAtLineStart = false;
                        agentFenceProbe = 0;
                    }
                    continue;
                }
                if (agentFenceProbe > 0) {
                    pending.append("`".repeat(agentFenceProbe));
                    agentFenceProbe = 0;
                }
                if (current == '\n') {
                    flushAgentPending(pending);
                    appendText("\n", currentAgentStyle());
                    agentAtLineStart = true;
                    continue;
                }
                agentAtLineStart = false;
            }
            if (current == '\n') {
                flushAgentPending(pending);
                appendText("\n", currentAgentStyle());
                agentAtLineStart = true;
            } else {
                pending.append(current);
            }
        }
        flushAgentPending(pending);
    }

    /**
     * 刷新待写入文本。
     *
     * @param pending 待写入缓冲
     */
    private void flushAgentPending(StringBuilder pending) {
        if (pending.isEmpty()) {
            return;
        }
        appendText(pending.toString(), currentAgentStyle());
        pending.setLength(0);
    }

    /**
     * 当前 Agent 文本样式。
     *
     * @return 代码块或正文样式
     */
    private SimpleAttributeSet currentAgentStyle() {
        return agentCodeBlock ? codeStyle : bodyStyle;
    }

    /**
     * 追加角色标签。
     *
     * @param text  标签文本
     * @param style 标签样式
     */
    private void appendRole(String text, SimpleAttributeSet style) {
        appendText(" " + text + " ", style);
        appendText("\n", bodyStyle);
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
        appendStyledHint(text, noticeStyle);
    }

    /**
     * 按 message key 追加提示。错误 key（包含 {@code .error.}）使用危险色。
     *
     * @param messageKey 文案 key
     * @param args       参数
     */
    public void appendNotice(String messageKey, Object... args) {
        SimpleAttributeSet style = messageKey != null && messageKey.contains(".error.")
                ? errorStyle
                : noticeStyle;
        appendStyledHint(I18n.get(messageKey, args), style);
    }

    /**
     * 追加指定样式的提示。
     *
     * @param text  文本
     * @param style 样式
     */
    private void appendStyledHint(String text, SimpleAttributeSet style) {
        runOnEdt(() -> {
            endAgentBlock();
            appendLine(text, style);
        });
    }

    /**
     * 设置运行状态。
     *
     * @param busy 是否运行中
     */
    public void setBusy(boolean busy) {
        runOnEdt(() -> {
            sendButton.setEnabled(!busy);
            stopButton.setEnabled(busy);
        });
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
            resetAgentState();
        });
    }

    /**
     * 创建会话标题栏，给工作区提供稳定的标题与在线状态锚点。
     *
     * @return 标题栏
     */
    private FStack createSessionHeader() {
        FStack header = FStack.horizontal(12);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, FableUI.getThemeColors().borderColorLight()),
                BorderFactory.createEmptyBorder(12, 20, HEADER_BOTTOM_GAP, 20)));
        FStack titleStack = new FStack(2);
        FText title = new FText(I18n.get(I18nKeys.UI_CHAT_TITLE));
        title.setControlSize(FableControlSize.DEFAULT);
        title.setType(FableSemanticType.PRIMARY);
        sessionStatus.setControlSize(FableControlSize.SMALL);
        sessionStatus.setType(FableSemanticType.INFO);
        sessionStatus.setTruncated(true);
        titleStack.add(title);
        titleStack.add(sessionStatus);
        header.addGrowing(titleStack);
        header.setAlignment(titleStack, FStackAlignment.CENTER);
        return header;
    }

    /**
     * 创建受宽度约束的消息编辑区及操作行。
     *
     * @return 输入区域
     */
    private FStack createComposer() {
        FStack outer = FStack.horizontal(0);
        outer.setBorder(BorderFactory.createEmptyBorder(8, 20, 14, 20));
        FStack inner = new FStack(8);
        inner.setMaximumSize(new java.awt.Dimension(COMPOSER_MAX_WIDTH, Integer.MAX_VALUE));
        inner.add(createInput());
        inner.add(createButtons(), FStackAlignment.END);
        outer.addGrowing(inner);
        outer.setAlignment(inner, FStackAlignment.CENTER);
        return outer;
    }

    /**
     * 配置消息滚动视口，去掉 Swing 默认边框并保证底色与画布一致。
     *
     * @param scroll 滚动容器
     */
    private static void configureScrollPane(JScrollPane scroll) {
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(FableUI.getThemeColors().contentBackground());
    }

    /**
     * 创建输入框。
     *
     * @return 输入区域
     */
    private JScrollPane createInput() {
        input.setLineWrap(true);
        input.setWrapStyleWord(true);
        input.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        input.setFont(baseFont);
        input.setBackground(FableUI.getThemeColors().inputBackground());
        input.setForeground(FableUI.getThemeColors().textColorRegular());
        input.setCaretColor(FableUI.getThemeColors().textColorRegular());
        input.getAccessibleContext().setAccessibleName(placeholder);
        input.getAccessibleContext().setAccessibleDescription(placeholder);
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
                FableUI.getThemeColors().controlBorderColor(), 1, true));
        scroll.getViewport().setBackground(FableUI.getThemeColors().inputBackground());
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
        transcript.setMargin(new Insets(24, 28, 24, 28));
        transcript.setFont(baseFont);
        transcript.setBackground(FableUI.getThemeColors().contentBackground());
        transcript.setForeground(FableUI.getThemeColors().textColorRegular());
        transcript.setCaretColor(FableUI.getThemeColors().textColorRegular());
    }

    /**
     * 绘制空对话状态。
     *
     * @param graphics 绘图上下文
     */
    private void paintEmptyState(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            String title = I18n.get(I18nKeys.UI_CHAT_TITLE);
            String hint = I18n.get(I18nKeys.UI_CHAT_EMPTY);
            Font titleFont = baseFont.deriveFont(Font.BOLD, baseFont.getSize2D() + 4f);
            Font hintFont = baseFont.deriveFont(Font.PLAIN);
            FontMetrics titleMetrics = copy.getFontMetrics(titleFont);
            FontMetrics hintMetrics = copy.getFontMetrics(hintFont);
            int gap = 10;
            int totalHeight = titleMetrics.getHeight() + gap + hintMetrics.getHeight();
            int baseline = Math.max(24, (getHeight() - totalHeight) / 2) + titleMetrics.getAscent();
            copy.setFont(titleFont);
            copy.setColor(FableUI.getThemeColors().textColorPrimary());
            copy.drawString(title, (getWidth() - titleMetrics.stringWidth(title)) / 2, baseline);
            baseline += titleMetrics.getHeight() - titleMetrics.getAscent()
                    + hintMetrics.getAscent() + gap;
            copy.setFont(hintFont);
            copy.setColor(FableUI.getThemeColors().textColorPlaceholder());
            copy.drawString(hint, (getWidth() - hintMetrics.stringWidth(hint)) / 2, baseline);
        } finally {
            copy.dispose();
        }
    }

    /**
     * 初始化富文本样式。
     */
    private void configureStyles() {
        applyBase(bodyStyle, FableUI.getThemeColors().textColorRegular(), false);
        StyleConstants.setBackground(bodyStyle, FableUI.getThemeColors().contentBackground());
        StyleConstants.setLineSpacing(bodyStyle, 0.24f);
        StyleConstants.setLeftIndent(bodyStyle, 4);
        StyleConstants.setRightIndent(bodyStyle, 4);
        StyleConstants.setSpaceBelow(bodyStyle, 10);

        applyBase(userStyle, FableUI.getThemeColors().semanticTextColor(FableSemanticType.PRIMARY), true);
        StyleConstants.setBackground(userStyle,
                FableUI.getThemeColors().semanticLight(FableSemanticType.PRIMARY, 9));
        StyleConstants.setLeftIndent(userStyle, 8);
        StyleConstants.setSpaceAbove(userStyle, 16);
        StyleConstants.setSpaceBelow(userStyle, 2);

        applyBase(agentStyle, FableUI.getThemeColors().semanticTextColor(FableSemanticType.SUCCESS), true);
        StyleConstants.setBackground(agentStyle,
                FableUI.getThemeColors().semanticLight(FableSemanticType.SUCCESS, 9));
        StyleConstants.setLeftIndent(agentStyle, 8);
        StyleConstants.setSpaceAbove(agentStyle, 16);
        StyleConstants.setSpaceBelow(agentStyle, 2);

        applyBase(noticeStyle, FableUI.getThemeColors().semanticTextColor(FableSemanticType.WARNING), false);
        StyleConstants.setBackground(noticeStyle, FableUI.getThemeColors().contentBackground());
        StyleConstants.setLeftIndent(noticeStyle, 12);
        StyleConstants.setSpaceAbove(noticeStyle, 6);
        StyleConstants.setSpaceBelow(noticeStyle, 4);

        applyBase(errorStyle, FableUI.getThemeColors().semanticTextColor(FableSemanticType.DANGER), false);
        StyleConstants.setBackground(errorStyle, FableUI.getThemeColors().contentBackground());
        StyleConstants.setLeftIndent(errorStyle, 12);
        StyleConstants.setSpaceAbove(errorStyle, 6);
        StyleConstants.setSpaceBelow(errorStyle, 4);

        applyBase(codeStyle, FableUI.getThemeColors().textColorRegular(), false);
        StyleConstants.setFontFamily(codeStyle, Font.MONOSPACED);
        StyleConstants.setFontSize(codeStyle, Math.max(11, baseFont.getSize() - 1));
        StyleConstants.setBackground(codeStyle, FableUI.getThemeColors().fillColorLight());
        StyleConstants.setLeftIndent(codeStyle, 20);
        StyleConstants.setRightIndent(codeStyle, 16);
        StyleConstants.setSpaceAbove(codeStyle, 4);
        StyleConstants.setSpaceBelow(codeStyle, 4);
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
        if (!agentStreaming) {
            return;
        }
        if (agentFenceProbe > 0) {
            appendText("`".repeat(agentFenceProbe), currentAgentStyle());
        }
        if (agentCodeBlock) {
            appendText("\n", codeStyle);
        }
        appendText("\n\n", bodyStyle);
        resetAgentState();
    }

    /**
     * 重置 Agent 流式渲染状态。
     */
    private void resetAgentState() {
        agentStreaming = false;
        agentCodeBlock = false;
        agentAtLineStart = true;
        agentFenceLine = false;
        agentFenceProbe = 0;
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
