package com.fablecode.ui.settings;

import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.JButton;
import java.awt.Color;

/**
 * 次要按钮（设置页与弹窗里的 Cancel 一类）。
 *
 * <p>为什么不用 {@code borderless + transparent}：设置页与弹窗的底色本来就接近
 * {@code raised}，去掉底色和边框后只剩一行文字，用户读不出「这里可以点」。
 * 所以这里给一个比底色亮一档的填充 + 明确描边，与主行动按钮区分主次但不隐形。</p>
 *
 * <p>注意与 {@code GhostButton} 的区别：幽灵按钮用于工具栏图标位（本身有 hover 反馈的
 * 上下文），这里用于表单底部的成对动作，必须自带边界。</p>
 */
final class SecondaryButton extends JButton {

    /** 填充色比浮起层亮一档（在 canvas / surface / raised 三种底上都看得出边界）。 */
    private static final Color FILL = new Color(0x2E, 0x31, 0x3A);

    /** hover 填充。 */
    private static final Color FILL_HOVER = new Color(0x38, 0x3C, 0x46);

    /**
     * 创建次要按钮。
     *
     * @param text 文案（已本地化）
     */
    SecondaryButton(String text) {
        super(text);
        FButtonUI.setMetrics(this, new FControlMetrics(WorkbenchMetrics.STANDARD_BUTTON_HEIGHT,
                WorkbenchMetrics.STANDARD_BUTTON_PADDING, 13, WorkbenchMetrics.RADIUS, 0));
        FButtonUI.setColors(this, FControlColors.builder()
                .normal(FILL, FableCodeTokens.borderStrong(), FableCodeTokens.text())
                .hover(FILL_HOVER, FableCodeTokens.borderStrong(), FableCodeTokens.text())
                .pressed(FILL, FableCodeTokens.accent(), FableCodeTokens.text())
                .disabled(FILL, FableCodeTokens.border(), FableCodeTokens.textMuted())
                .build());
        setFont(FableCodeTokens.fontControl());
        setFocusable(true);
    }
}
