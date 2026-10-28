package com.fablecode.ui.settings;

import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JButton;

/**
 * 设置页小按钮（原型 {@code .mini}：高 24、左右内边距 8、圆角 5、11.5px 文字）。
 *
 * <p>与主行动按钮（32 高）刻意不同档：设置页的工具栏是「一堆并列的次要动作」，
 * 全用标准按钮会把保存按钮的层级压平。框架按钮形态 + 自定义度量即可，
 * 不重写 {@code paintComponent}。</p>
 */
public final class MiniButton extends JButton {

    /**
     * 创建小按钮。
     *
     * @param label 已本地化文案
     */
    public MiniButton(String label) {
        super(label);
        FButtonUI.setMetrics(this, new FControlMetrics(
                com.fablecode.ui.workbench.WorkbenchMetrics.MINI_BUTTON_HEIGHT,
                com.fablecode.ui.workbench.WorkbenchMetrics.MINI_BUTTON_PADDING,
                12,
                com.fablecode.ui.workbench.WorkbenchMetrics.MINI_BUTTON_RADIUS,
                0));
        // 原型 .mini 是「透明底 + 强边框」，靠边框而不是底色与表头/表格区分。
        FButtonUI.setColors(this, FControlColors.builder()
                .normal(null, FableCodeTokens.borderStrong(), FableCodeTokens.textSecondary())
                .hover(FableCodeTokens.raised(), FableCodeTokens.borderStrong(), FableCodeTokens.text())
                .build());
        getAccessibleContext().setAccessibleName(label);
    }
}
