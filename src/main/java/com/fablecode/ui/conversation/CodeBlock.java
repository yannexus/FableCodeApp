package com.fablecode.ui.conversation;

import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.component.IconHolder;
import com.fablecode.ui.conversation.markdown.MarkdownBlock;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.Timer;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;

/**
 * 代码块（原型 {@code .code-block}）：头部（代码图标 + 文件名 + 语言 + Copy）+ 等宽正文。
 *
 * <p>要点：保留缩进、长行横向滚动不折行、Copy 后短暂文字反馈（1.6 s 后复原）。
 * 正文用 {@link JTextArea} 只因为它天生支持「不折行 + 横向滚动 + 可选中复制」；
 * 外观全部由本类与 token 控制，不依赖 LAF。</p>
 *
 * <p>高度策略：正文最多直接展开 {@link #MAX_BODY_ROWS} 行，超出后纵向滚动，
 * 避免一条超长代码把整段对话压到看不见。</p>
 */
public final class CodeBlock extends FStack {

    /** 宽度未知时用于试排的默认宽度。 */
    private static final int DEFAULT_WIDTH = 640;

    /** Copy 反馈显示时长（毫秒），与原型 1600 ms 一致。 */
    private static final int COPY_FEEDBACK_MS = 1_600;

    /** 头部左右内边距（原型 0 10）。 */
    private static final int HEAD_PADDING_X = 10;

    /** 头部元素间距。 */
    private static final int HEAD_GAP = 8;

    /** 头部图标尺寸。 */
    private static final int HEAD_ICON_SIZE = 13;

    /** Copy 按钮高度（原型 22）。 */
    private static final int COPY_HEIGHT = 22;

    /** Copy 按钮内边距。 */
    private static final int COPY_PADDING = 7;

    /** Copy 按钮图标尺寸。 */
    private static final int COPY_ICON_SIZE = 12;

    /** 正文最多直接展开的行数，超出后纵向滚动。 */
    private static final int MAX_BODY_ROWS = 18;

    /** 代码原文（复制与行数计算共用）。 */
    private final String code;

    /** 代码正文区。 */
    private final JTextArea codeArea;

    /** Copy 按钮。 */
    private final JButton copyButton;

    /** Copy 反馈复位定时器。 */
    private final transient Timer copyFeedbackTimer;

    /**
     * 创建代码块。
     *
     * @param fence 围栏代码块模型
     */
    public CodeBlock(MarkdownBlock.CodeFence fence) {
        this(fence.language(), fence.title(), fence.code());
    }

    /**
     * 创建代码块。
     *
     * @param language 语言标签（可为空串）
     * @param title    标题（通常为文件名，可为空串）
     * @param code     代码原文
     */
    public CodeBlock(String language, String title, String code) {
        super(FStackDirection.VERTICAL, 0);
        this.code = code == null ? "" : code;
        setOpaque(false);

        copyButton = createCopyButton();
        copyFeedbackTimer = new Timer(COPY_FEEDBACK_MS, event -> resetCopyLabel());
        copyFeedbackTimer.setRepeats(false);

        FStack head = createHead(language, title);
        head.add(copyButton, FStackAlignment.CENTER);
        add(head);

        codeArea = new JTextArea(this.code);
        codeArea.setEditable(false);
        codeArea.setOpaque(false);
        codeArea.setFont(FableCodeTokens.fontCode());
        codeArea.setForeground(FableCodeTokens.codeText());
        codeArea.setCaretColor(FableCodeTokens.text());
        codeArea.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.CODE_PADDING_Y,
                WorkbenchMetrics.CODE_PADDING_X, WorkbenchMetrics.CODE_PADDING_Y,
                WorkbenchMetrics.CODE_PADDING_X));
        // 不折行：长行横向滚动（§6.2「不把每个代码字符换行」）。
        codeArea.setLineWrap(false);
        codeArea.setWrapStyleWord(false);
        codeArea.setTabSize(4);

        JScrollPane scroll = new JScrollPane(codeArea,
                countRows() <= MAX_BODY_ROWS
                        ? JScrollPane.VERTICAL_SCROLLBAR_NEVER
                        : JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getHorizontalScrollBar().setUnitIncrement(24);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT);
        scroll.setPreferredSize(new Dimension(DEFAULT_WIDTH, bodyHeight()));
        add(scroll);
        setGrow(scroll, true);
    }

    /**
     * 首选高度：头部 + 正文（行数封顶后内部滚动）。
     *
     * <p>宽度在首次布局前返回 0，交由父级消息列决定（代码块必须与消息列同宽，
     * 自己主张宽度会让窄窗口出现横向溢出）。</p>
     *
     * @return 首选尺寸
     */
    @Override
    public Dimension getPreferredSize() {
        return new Dimension(Math.max(0, getWidth()),
                WorkbenchMetrics.CODE_HEAD_HEIGHT + bodyHeight());
    }

    /**
     * 最小高度与首选一致：代码块高度只取决于行数，不该被父布局压缩。
     *
     * @return 最小尺寸
     */
    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setColor(FableCodeTokens.surface());
            copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS,
                    WorkbenchMetrics.RADIUS);
            copy.setColor(FableCodeTokens.border());
            copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, WorkbenchMetrics.RADIUS,
                    WorkbenchMetrics.RADIUS);
        } finally {
            copy.dispose();
        }
        // 子组件透明，本类先铺底再交给它们绘制。
        super.paintComponent(graphics);
    }

    /**
     * 正文首选高度（按行数计算，封顶后交给内部滚动）。
     *
     * <p>长行需要横向滚动时会额外占掉一条滚动条的高度；不留出来，最后一行就会被压到
     * 滚动条下面（看起来像被裁掉）。</p>
     *
     * @return 高度（像素）
     */
    private int bodyHeight() {
        FontMetrics metrics = codeArea.getFontMetrics(codeArea.getFont());
        int rows = Math.min(Math.max(1, countRows()), MAX_BODY_ROWS);
        int height = rows * metrics.getHeight() + WorkbenchMetrics.CODE_PADDING_Y * 2;
        return height + horizontalScrollbarReserve(metrics);
    }

    /**
     * 是否需要为横向滚动条预留高度。
     *
     * @param metrics 代码区字体度量
     * @return 需要时返回滚动条高度，否则 0
     */
    private int horizontalScrollbarReserve(FontMetrics metrics) {
        int available = getWidth();
        if (available <= 0) {
            return 0;
        }
        int contentWidth = WorkbenchMetrics.CODE_PADDING_X * 2;
        for (String line : code.split("\r?\n", -1)) {
            contentWidth = Math.max(contentWidth, metrics.stringWidth(line)
                    + WorkbenchMetrics.CODE_PADDING_X * 2);
        }
        if (contentWidth <= available) {
            return 0;
        }
        javax.swing.JScrollBar bar = new javax.swing.JScrollBar(javax.swing.JScrollBar.HORIZONTAL);
        return bar.getPreferredSize().height;
    }

    /**
     * 统计代码行数。
     *
     * @return 行数（至少 1）
     */
    private int countRows() {
        return code.isEmpty() ? 1 : code.split("\r?\n", -1).length;
    }

    /**
     * 创建头部：代码图标 + 标题 + 语言标签。
     *
     * @param language 语言标签
     * @param title    标题
     * @return 头部面板
     */
    private FStack createHead(String language, String title) {
        FStack head = new FStack(FStackDirection.HORIZONTAL, HEAD_GAP);
        head.setOpaque(false);
        head.setPreferredSize(new Dimension(0, WorkbenchMetrics.CODE_HEAD_HEIGHT));
        head.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(0, HEAD_PADDING_X, 0, HEAD_PADDING_X)));

        head.add(new IconHolder(IconName.CODE, HEAD_ICON_SIZE, FableCodeTokens.textMuted()),
                FStackAlignment.CENTER);

        boolean hasTitle = title != null && !title.isBlank();
        boolean hasLanguage = language != null && !language.isBlank();
        // 标题为空时退回语言标签；两者都空时给出占位标题，避免头部只剩一个图标。
        String display = hasTitle ? title
                : hasLanguage ? language : I18n.get(I18nKeys.UI_CHAT_CODE_UNTITLED);
        JLabel name = new JLabel(display);
        name.setFont(FableCodeTokens.fontMeta());
        name.setForeground(FableCodeTokens.textMuted());
        head.add(name, FStackAlignment.CENTER);

        if (hasTitle && hasLanguage) {
            JLabel lang = new JLabel(language);
            lang.setFont(FableCodeTokens.fontMeta());
            lang.setForeground(FableCodeTokens.textMuted());
            head.add(lang, FStackAlignment.CENTER);
        }

        JPanel spacer = new JPanel();
        spacer.setOpaque(false);
        head.add(spacer);
        head.setGrow(spacer, true);
        return head;
    }

    /**
     * 创建 Copy 按钮（图标 + 文案，点击后短暂变为 Copied）。
     *
     * @return 复制按钮
     */
    private JButton createCopyButton() {
        JButton button = new JButton(I18n.get(I18nKeys.UI_CHAT_COPY),
                FableCodeIcons.of(IconName.COPY, COPY_ICON_SIZE, FableCodeTokens.textMuted()));
        // 走框架无边框按钮：四态配色、焦点环、命中区都由 FButtonUI 给出，不自绘。
        FButtonUI.setBorderless(button, true);
        FButtonUI.setMetrics(button, new FControlMetrics(COPY_HEIGHT, COPY_PADDING, 12,
                WorkbenchMetrics.RADIUS, 0));
        FButtonUI.setColors(button, FControlColors.builder()
                .normal(null, null, FableCodeTokens.textMuted())
                .hover(FableCodeTokens.raised(), null, FableCodeTokens.text())
                .pressed(FableCodeTokens.border(), null, FableCodeTokens.text())
                .build());
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setToolTipText(I18n.get(I18nKeys.UI_CHAT_COPY));
        button.getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_CHAT_COPY));
        button.addActionListener(event -> copyToClipboard());
        return button;
    }

    /**
     * 复制代码并给出短暂文字反馈。
     */
    private void copyToClipboard() {
        String label = I18n.get(I18nKeys.UI_CHAT_COPIED);
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(code), null);
        } catch (IllegalStateException e) {
            // 剪贴板被其他进程占用：如实说明，不弹窗打断阅读（§6.3 不制造模态噪声）。
            label = I18n.get(I18nKeys.UI_CHAT_COPY_FAILED);
        }
        setCopyLabel(label);
        copyFeedbackTimer.restart();
    }

    /**
     * 复位 Copy 文案。
     */
    private void resetCopyLabel() {
        setCopyLabel(I18n.get(I18nKeys.UI_CHAT_COPY));
    }

    /**
     * 更新 Copy 按钮文案（框架按钮会按文案自行重算首选宽度）。
     *
     * @param label 文案
     */
    private void setCopyLabel(String label) {
        copyButton.setText(label);
        copyButton.revalidate();
        copyButton.repaint();
    }

    /**
     * 取内部代码区（供测试与后续流式更新使用）。
     *
     * @return 代码区
     */
    JTextArea codeArea() {
        return codeArea;
    }

    /**
     * 取 Copy 按钮（供测试断言反馈文案）。
     *
     * @return 复制按钮
     */
    JButton copyButton() {
        return copyButton;
    }
}
