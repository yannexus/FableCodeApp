package com.fablecode.ui.diagnostics;

import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.Dimension;

/**
 * Output 页签：Agent 进程 stderr 的脱敏内存视图。
 *
 * <p>只显示第三方技术输出，<b>不显示 ACP 协议报文</b>（协议流量在日志里按通道区分）。内容
 * 由应用层写入，本类不读磁盘、不做脱敏——脱敏是写入日志/缓冲区之前的事，视图只负责显示
 * 已脱敏文本。等宽、不自动换行，长行横向滚动，避免把命令输出揉成不可读的折行。</p>
 */
public final class OutputPane extends FStack {

    /** 正文左右内边距（原型 pre 的 12 / 8）。 */
    private static final int PADDING_X = 12;

    /** 正文上下内边距。 */
    private static final int PADDING_Y = 8;

    /** Output 正文。 */
    private final transient JTextArea output = new JTextArea();

    /** 正文滚动容器。 */
    private final transient JScrollPane scroll;

    /** 空态文案。 */
    private final transient JLabel emptyLabel = new JLabel(I18n.get(I18nKeys.UI_OUTPUT_EMPTY));

    /**
     * 创建 Output 页。
     */
    public OutputPane() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(true);
        setBackground(FableCodeTokens.surface());

        add(createNote());

        output.setEditable(false);
        output.setOpaque(false);
        output.setFont(FableCodeTokens.fontMono());
        output.setForeground(FableCodeTokens.logMessage());
        output.setCaretColor(FableCodeTokens.text());
        output.setLineWrap(false);
        output.setWrapStyleWord(false);
        output.setBorder(BorderFactory.createEmptyBorder(PADDING_Y, PADDING_X, PADDING_Y, PADDING_X));

        scroll = new JScrollPane(output, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT);
        scroll.getHorizontalScrollBar().setUnitIncrement(24);

        emptyLabel.setFont(FableCodeTokens.fontMeta());
        emptyLabel.setForeground(FableCodeTokens.textMuted());
        emptyLabel.setHorizontalAlignment(JLabel.CENTER);
        emptyLabel.setVerticalAlignment(JLabel.CENTER);
        emptyLabel.setOpaque(false);

        add(scroll);
        setGrow(scroll, true);
        add(emptyLabel);
        setGrow(emptyLabel, true);
        syncEmptyState();
    }

    /**
     * 设置输出内容（已脱敏的整段文本）；空串回到空态。
     *
     * @param text 文本
     */
    public void setOutput(String text) {
        output.setText(text == null ? "" : text);
        output.setCaretPosition(0);
        syncEmptyState();
        revalidate();
        repaint();
    }

    /**
     * 取当前输出文本（供测试断言）。
     *
     * @return 文本
     */
    public String output() {
        return output.getText();
    }

    /**
     * 顶部说明条：明确这是第三方输出且已脱敏。
     *
     * @return 说明条
     */
    private JLabel createNote() {
        JLabel note = new JLabel(I18n.get(I18nKeys.UI_DRAWER_OUTPUT_NOTE));
        note.setFont(FableCodeTokens.fontMeta());
        note.setForeground(FableCodeTokens.textMuted());
        note.setOpaque(true);
        note.setBackground(FableCodeTokens.surface());
        note.setPreferredSize(new Dimension(0, WorkbenchMetrics.DRAWER_TOOLBAR_HEIGHT));
        note.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(0, PADDING_X, 0, PADDING_X)));
        return note;
    }

    /**
     * 有内容显示正文，无内容显示空态；两者互斥，避免空态文案压在正文上。
     */
    private void syncEmptyState() {
        boolean empty = output.getText().isBlank();
        scroll.setVisible(!empty);
        emptyLabel.setVisible(empty);
    }
}
