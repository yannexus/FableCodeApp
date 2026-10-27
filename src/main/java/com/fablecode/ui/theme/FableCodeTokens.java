package com.fablecode.ui.theme;

import java.awt.Color;
import java.awt.Font;

/**
 * FableCode 设计 token（颜色与字体）。
 *
 * <p>取值来源：{@code docs/UI_DESIGN.md} §4.1 与 {@code design/ui-prototype.html} 的
 * {@code :root} 变量。这里是应用层唯一的颜色/字体来源：自绘组件一律取本类常量，
 * 不在类里散落字面量；FableUI 自带控件的外观由 {@code theme/fablecode-theme.css}
 * 映射同一套取值。</p>
 */
public final class FableCodeTokens {

    /** 中央阅读区底色（大面积最安静背景）。 */
    public static final Color CANVAS = new Color(0x17, 0x18, 0x1C);

    /** 工具面板/标题栏/状态栏底色。 */
    public static final Color SURFACE = new Color(0x1C, 0x1D, 0x22);

    /** 浮起层与 hover 底色。 */
    public static final Color RAISED = new Color(0x23, 0x25, 0x2C);

    /** 凹陷区（日志/代码块内底）。 */
    public static final Color SUNKEN = new Color(0x12, 0x13, 0x17);

    /** 分割线与代码块边界。 */
    public static final Color BORDER = new Color(0x2A, 0x2C, 0x33);

    /** 强分割线与输入器聚焦前的可见边界。 */
    public static final Color BORDER_STRONG = new Color(0x3A, 0x3D, 0x47);

    /** 正文主色。 */
    public static final Color TEXT = new Color(0xE6, 0xE7, 0xEA);

    /** 次要信息（面板标题、树节点、图标常态）。 */
    public static final Color TEXT_SECONDARY = new Color(0xA2, 0xA6, 0xB0);

    /** 辅助信息（元数据、占位、禁用）。 */
    public static final Color TEXT_MUTED = new Color(0x71, 0x75, 0x7F);

    /** 主操作/选中/焦点强调色。 */
    public static final Color ACCENT = new Color(0x7B, 0x7F, 0xF6);

    /** 强调色的柔和填充（选中态背景），14% 不透明度。 */
    public static final Color ACCENT_SOFT = new Color(123, 127, 246, 36);

    /** 强调色上的文字（状态栏激活按钮）。 */
    public static final Color ACCENT_TEXT = new Color(0xB9, 0xBC, 0xFF);

    /** 成功语义色。 */
    public static final Color SUCCESS = new Color(0x4C, 0xC3, 0x8A);

    /** 警告/运行中/未提交语义色。 */
    public static final Color WARNING = new Color(0xD9, 0xA9, 0x4E);

    /** 危险/错误语义色。 */
    public static final Color DANGER = new Color(0xE4, 0x6A, 0x6A);

    /** 关闭按钮 hover 底色（比危险色更暗一档，符合原型）。 */
    public static final Color CLOSE_HOVER = new Color(0xC9, 0x4A, 0x4A);

    /** 正文逻辑字体（Dialog：映射到系统 UI 字体）。 */
    private static final String SANS = Font.DIALOG;

    /** 等宽逻辑字体（Monospaced：日志/代码）。 */
    private static final String MONO = Font.MONOSPACED;

    /** 聊天正文 14px。 */
    public static final Font FONT_BODY = new Font(SANS, Font.PLAIN, 14);

    /** 控件、树节点、面板标题 13px。 */
    public static final Font FONT_CONTROL = new Font(SANS, Font.PLAIN, 13);

    /** 会话标题 18px。 */
    public static final Font FONT_TITLE = new Font(SANS, Font.PLAIN, 18);

    /** 元信息 12px。 */
    public static final Font FONT_META = new Font(SANS, Font.PLAIN, 12);

    /** 状态栏小号按钮 11.5px 取整为 12px。 */
    public static final Font FONT_STATUS = new Font(SANS, Font.PLAIN, 12);

    /** 代码与日志 12px 等宽。 */
    public static final Font FONT_MONO = new Font(MONO, Font.PLAIN, 12);

    /** 工具类禁止实例化。 */
    private FableCodeTokens() {
    }

    /**
     * 生成半透明颜色。
     *
     * @param base  基色
     * @param alpha 不透明度（0–255）
     * @return 带透明度的颜色
     */
    public static Color alpha(Color base, int alpha) {
        return new Color(base.getRed(), base.getGreen(), base.getBlue(), alpha);
    }
}
