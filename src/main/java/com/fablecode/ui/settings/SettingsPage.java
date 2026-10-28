package com.fablecode.ui.settings;

import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.ui.component.WrapText;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JLabel;

/**
 * 设置页单个分区的公共骨架：页面标题 + 说明 + 分区内容。
 *
 * <p>标题 18px 常规字重、说明 13px 次要色且按宽度折行（§9.1 的「层级固定」）。
 * 折行用 {@link WrapText} 而不是 {@code JTextArea}：说明文字必须随窗口变窄而增高，
 * 不能靠固定行数。</p>
 */
public class SettingsPage extends FStack {

    /** 标题与说明之间的间距（原型 h1 与 .desc 的 margin-top 4）。 */
    private static final int TITLE_DESC_GAP = 4;

    /** 分区内容栈。 */
    private final transient FStack sections = new FStack(FStackDirection.VERTICAL, 0);

    /** 页面说明（需要随文案变化时改它）。 */
    private final transient WrapText description;

    /**
     * 创建分区页面。
     *
     * @param title       已本地化标题
     * @param description 已本地化说明
     */
    public SettingsPage(String title, String description) {
        super(FStackDirection.VERTICAL, TITLE_DESC_GAP);
        setOpaque(false);

        JLabel titleLabel = new JLabel(title);
        titleLabel.setFont(FableCodeTokens.fontTitle());
        titleLabel.setForeground(FableCodeTokens.text());
        add(titleLabel);

        this.description = new WrapText(description, FableCodeTokens.fontControl(),
                FableCodeTokens.textMuted(), (float) WorkbenchMetrics.SETTINGS_DESC_LINE_HEIGHT);
        this.description.setBorder(BorderFactory.createEmptyBorder(TITLE_DESC_GAP, 0, 0, 0));
        add(this.description);

        add(sections);
    }

    /**
     * 取分区内容栈（供子类继续追加内容）。
     *
     * @return 内容栈
     */
    protected FStack sections() {
        return sections;
    }

    /**
     * 替换页面说明（只读原因等场景会变）。
     *
     * @param text 已本地化说明
     */
    protected void setDescription(String text) {
        description.setText(text);
    }
}
