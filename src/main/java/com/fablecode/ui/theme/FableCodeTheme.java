package com.fablecode.ui.theme;

import com.fable.core.FableUI;
import com.fable.theme.FableTheme;
import com.fable.theme.ThemeMode;

/**
 * FableCode 主题安装入口。
 *
 * <p>以 FableUI 内置深色主题为基底，叠加 {@code theme/fablecode-theme.css} 的差异取值，
 * 再交给 {@link FableUI} 全局生效。必须在创建任何窗口之前调用。</p>
 */
public final class FableCodeTheme {

    /** 自定义主题 id（同时是 CSS 里的 {@code .theme-<id>} 选择器）。 */
    private static final String THEME_ID = "fablecode";

    /** 自定义主题样式表（类路径绝对路径）。 */
    private static final String THEME_CSS = "/theme/fablecode-theme.css";

    /** 工具类禁止实例化。 */
    private FableCodeTheme() {
    }

    /**
     * 安装并应用 FableCode 主题。
     */
    public static void install() {
        FableTheme theme = FableTheme.deriveFrom(FableTheme.of(ThemeMode.DARK), THEME_CSS, THEME_ID);
        FableUI.setup(theme);
    }
}
