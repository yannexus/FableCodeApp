package com.fablecode.ui.workbench;

import com.fable.components.FButtonUI;
import com.fable.config.FControlMetrics;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JButton;

/**
 * 低强调文本按钮（可带图标，高 21）。
 *
 * <p>框架无边框形态：透明底、12px 次要色文字、悬停浅底；用于会话头 Details 一类次要动作。</p>
 */
public final class GhostButton extends JButton {

    /**
     * 创建文本按钮。
     *
     * @param icon  图标名，可为 null
     * @param label 已本地化文案
     */
    public GhostButton(IconName icon, String label) {
        setText(label);
        if (icon != null) {
            setIcon(FableCodeIcons.of(icon, 13, FableCodeTokens.textMuted()));
        }
        FButtonUI.setBorderless(this, true);
        FButtonUI.setMetrics(this, new FControlMetrics(21, 4, 12, 4, 0));
        setToolTipText(label);
        getAccessibleContext().setAccessibleName(label);
    }
}
