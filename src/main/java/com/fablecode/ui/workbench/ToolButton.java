package com.fablecode.ui.workbench;

import com.fable.components.FButtonUI;
import com.fable.config.FControlMetrics;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JButton;

/**
 * 面板头工具按钮（28 × 28，纯图标）。
 *
 * <p>0.1.0 起直接用框架按钮：无边框形态 + 度量 28，悬停浅底、焦点环与禁用态由
 * {@code FButtonUI} 提供，不再自绘。</p>
 */
public final class ToolButton extends JButton {

    /**
     * 创建工具按钮。
     *
     * @param icon  图标名
     * @param label 已本地化的文案（tooltip 与可访问名称）
     */
    public ToolButton(IconName icon, String label) {
        setIcon(FableCodeIcons.of(icon, WorkbenchMetrics.SMALL_ICON_SIZE, FableCodeTokens.textMuted()));
        FButtonUI.setBorderless(this, true);
        FButtonUI.setMetrics(this, new FControlMetrics(WorkbenchMetrics.TOOL_BUTTON_SIZE, 0, 12,
                WorkbenchMetrics.RADIUS, 0));
        setToolTipText(label);
        getAccessibleContext().setAccessibleName(label);
    }
}
