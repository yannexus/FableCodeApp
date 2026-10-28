package com.fablecode.ui.conversation;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.ui.component.IconHolder;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JLabel;
import java.awt.Font;

/**
 * 系统提示行（原型 {@code .sys-note}）：图标 + 一句低强调说明。
 *
 * <p>用于分支切换、任务取消这类应用层事件：不冒充 Agent 消息，也不会发给 Agent
 * （{@code UI_DESIGN.md} §6.1）。文案全程走 i18n key，因此这里只负责拼装。</p>
 */
public final class SystemNoteRow extends FStack {

    /** 图标与文字的间距（原型 gap 7）。 */
    private static final int GAP = 7;

    /** 图标尺寸（原型 13）。 */
    private static final int ICON_SIZE = 13;

    /** 默认图标：信息提示。 */
    private static final IconName DEFAULT_ICON = IconName.INFO;

    /**
     * 创建系统提示行。
     *
     * @param note 系统提示模型
     */
    public SystemNoteRow(SystemNote note) {
        super(FStackDirection.HORIZONTAL, GAP);
        setOpaque(false);
        // 原型 padding-left 1，保持与正文视觉左沿对齐。
        setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 1, 0, 0));

        add(new IconHolder(iconOf(note.severity()), ICON_SIZE, iconColorOf(note.severity())),
                FStackAlignment.CENTER);

        JLabel label = new JLabel(I18n.get(note.messageKey(), note.arguments()));
        label.setFont(new Font(FableCodeTokens.fontMeta().getFamily(), Font.PLAIN, 12));
        label.setForeground(textColorOf(note.severity()));
        add(label, FStackAlignment.CENTER);
    }

    /**
     * 语义级别对应的图标：信息用圆形 i，警告用三角，危险用圆形感叹号。
     *
     * <p>同为「一行事实」，但图标形状先于颜色区分级别——色盲用户也能分辨（§5）。</p>
     *
     * @param severity 语义级别
     * @return 图标名
     */
    private static IconName iconOf(ErrorSeverity severity) {
        return switch (severity) {
            case INFO -> DEFAULT_ICON;
            case WARNING -> IconName.ALERT;
            case ERROR -> IconName.ALERT_CIRCLE;
        };
    }

    /**
     * 图标颜色。
     *
     * @param severity 语义级别
     * @return 颜色
     */
    private static java.awt.Color iconColorOf(ErrorSeverity severity) {
        return switch (severity) {
            case INFO -> FableCodeTokens.textMuted();
            case WARNING -> FableCodeTokens.warningStrong();
            case ERROR -> FableCodeTokens.dangerText();
        };
    }

    /**
     * 文字颜色（语义色派生角色，不拿填充基色当文字色）。
     *
     * @param severity 语义级别
     * @return 颜色
     */
    private static java.awt.Color textColorOf(ErrorSeverity severity) {
        return switch (severity) {
            case INFO -> FableCodeTokens.textMuted();
            case WARNING -> FableCodeTokens.warningText();
            case ERROR -> FableCodeTokens.dangerText();
        };
    }
}
