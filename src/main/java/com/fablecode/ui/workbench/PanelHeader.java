package com.fablecode.ui.workbench;

import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Dimension;

/**
 * 面板头（高 40）：左侧区域标题，右侧工具按钮。
 *
 * <p>标题 13px、次要色；工具按钮 28 × 28 右对齐，间距 2。文案与可访问名称全部走
 * {@link I18n}，本类不接受硬编码用户可见字符串。</p>
 */
public final class PanelHeader extends FStack {

    /** 标题标签。 */
    private final JLabel titleLabel = new JLabel();

    /** 右侧工具按钮容器。 */
    private final FStack actions = new FStack(FStackDirection.HORIZONTAL, 2);

    /** 标题与按钮之间的弹性留白。 */
    private final JPanel spacer = new JPanel();

    /**
     * 创建面板头。
     *
     * @param titleKey 标题文案 key
     */
    public PanelHeader(String titleKey) {
        super(FStackDirection.HORIZONTAL, 2);
        setOpaque(false);
        setPreferredSize(new Dimension(0, WorkbenchMetrics.PANEL_HEAD_HEIGHT));
        setBorder(BorderFactory.createEmptyBorder(0, WorkbenchMetrics.PANEL_HEAD_PADDING_LEFT, 0,
                WorkbenchMetrics.PANEL_HEAD_PADDING_RIGHT));

        titleLabel.setText(I18n.get(titleKey));
        titleLabel.setFont(FableCodeTokens.fontControl());
        titleLabel.setForeground(FableCodeTokens.textSecondary());

        actions.setOpaque(false);
        spacer.setOpaque(false);

        add(titleLabel, FStackAlignment.CENTER);
        add(spacer);
        setGrow(spacer, true);
        add(actions, FStackAlignment.CENTER);
    }

    /**
     * 追加一个工具按钮。
     *
     * @param button 工具按钮
     */
    public void addTool(ToolButton button) {
        actions.add(button, FStackAlignment.CENTER);
    }
}
