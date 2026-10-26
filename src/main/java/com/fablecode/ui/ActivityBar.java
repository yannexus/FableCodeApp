package com.fablecode.ui;

import com.fable.components.FButtonUI;
import com.fable.core.FableUI;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JToggleButton;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * 左右活动栏：固定宽度的纵向工具入口。
 *
 * <p>工具按钮只负责切换对应侧面板，不承载业务逻辑。图标由 {@link ActivityIcon}
 * 以 Java2D 绘制，避免依赖系统字体中的符号字形。</p>
 */
public final class ActivityBar extends FStack {

    /** 活动栏宽度。 */
    public static final int WIDTH = 56;

    /** 按钮尺寸。 */
    private static final int BUTTON_SIZE = 40;

    /** 选中背景圆角。 */
    private static final int SELECTION_ARC = 8;

    /** 工具按钮组。 */
    private final ButtonGroup group = new ButtonGroup();

    /**
     * 创建活动栏。
     */
    public ActivityBar() {
        super(6);
        setPreferredSize(new Dimension(WIDTH, 0));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        setOpaque(true);
        setBackground(FableUI.getThemeColors().contentBackground());
    }

    /**
     * 添加工具体按钮。
     *
     * @param kind    图标类型
     * @param tooltip 工具提示
     * @return 按钮
     */
    public JToggleButton addItem(ActivityIcon.Kind kind, String tooltip) {
        JToggleButton button = new JToggleButton(new ActivityIcon(kind)) {
            @Override
            protected void paintComponent(Graphics graphics) {
                if (isSelected()) {
                    Graphics2D copy = (Graphics2D) graphics.create();
                    try {
                        copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                                RenderingHints.VALUE_ANTIALIAS_ON);
                        java.awt.Color accent = FableUI.getThemeColors().colorPrimaryLight9();
                        copy.setColor(new java.awt.Color(accent.getRed(), accent.getGreen(),
                                accent.getBlue(), 56));
                        copy.fillRoundRect(0, 0, getWidth(), getHeight(),
                                SELECTION_ARC, SELECTION_ARC);
                    } finally {
                        copy.dispose();
                    }
                }
                super.paintComponent(graphics);
            }
        };
        configureButton(button, tooltip);
        group.add(button);
        add(button, FStackAlignment.CENTER);
        return button;
    }

    /**
     * 添加操作按钮（不参与选中组）。
     *
     * @param kind    图标类型
     * @param tooltip 工具提示
     * @return 按钮
     */
    public JButton addAction(ActivityIcon.Kind kind, String tooltip) {
        JButton button = new JButton(new ActivityIcon(kind));
        configureButton(button, tooltip);
        add(button, FStackAlignment.CENTER);
        return button;
    }

    /**
     * 添加可吸收剩余空间的弹性间隔。
     */
    public void addSpacer() {
        FStack spacer = new FStack(0);
        addGrowing(spacer);
    }

    /**
     * 配置无边框图标按钮。
     *
     * @param button  按钮
     * @param tooltip 工具提示
     */
    private static void configureButton(AbstractButton button, String tooltip) {
        button.setToolTipText(tooltip);
        button.getAccessibleContext().setAccessibleName(tooltip);
        button.getAccessibleContext().setAccessibleDescription(tooltip);
        button.setFocusable(false);
        button.setPreferredSize(new Dimension(BUTTON_SIZE, BUTTON_SIZE));
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        FButtonUI.setBorderless(button, true);
    }
}
