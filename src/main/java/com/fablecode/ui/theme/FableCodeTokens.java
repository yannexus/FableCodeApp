package com.fablecode.ui.theme;

import com.fable.core.FableUI;
import com.fable.theme.FableThemeColors;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FableCode 设计 token 的<b>语义层</b>：只给组件一个稳定的名字，值一律来自主题。
 *
 * <p>颜色的唯一来源是 {@code theme/fablecode-theme.css} 里的 {@code --fc-*} 变量：本类通过
 * 主题键（{@code fc.canvas} 等）读取，除缺键诊断色外不保存任何色值。这样同一套色板只写一遍，
 * 不会出现「CSS 改了、Java 没改」的静默漂移——2026-10-28 的系统按钮底色 bug 就是这种漂移。</p>
 *
 * <p>为什么是方法而不是 {@code static final} 常量：静态常量在类加载时定型，可能在主题安装
 * 之前就被求值，把框架默认色锁死；方法每次按当前主题读取，主题切换后新构建的组件立即正确。
 * 注意已成型的组件仍持有构造期取到的 Color 实例，运行期换主题需要组件自己重新应用
 * （框架的 {@code refreshTheme} 机制），这一点与改造前相同。</p>
 *
 * <p>字体仍写在这里，因为它是布局取值而不是配色，且 Swing 的字体回退模型与 CSS 不同：
 * 主题的 {@code --font-family} 会被框架解析成<b>单一已安装族</b>（并要求能显示中文，实际落到
 * Microsoft YaHei UI），而原型是「Segoe UI → YaHei → Arial」的逐字回退栈——直接采用会让
 * 所有拉丁文变成雅黑字形。逻辑字体 {@code Dialog} 才带逐字回退，是 CSS 字体栈在 Swing 里
 * 最接近的对应物（{@code UI_DESIGN.md} §4.2 同此约定）。</p>
 */
public final class FableCodeTokens {

    /** 中央阅读区底色（大面积最安静背景）。 */
    private static final String KEY_CANVAS = "fc.canvas";

    /** 工具面板/标题栏/状态栏底色。 */
    private static final String KEY_SURFACE = "fc.surface";

    /** 浮起层与 hover 底色。 */
    private static final String KEY_RAISED = "fc.raised";

    /** 凹陷区（日志/代码块内底）。 */
    private static final String KEY_SUNKEN = "fc.sunken";

    /** 分割线与代码块边界。 */
    private static final String KEY_BORDER = "fc.border";

    /** 强分割线与输入器聚焦前的可见边界。 */
    private static final String KEY_BORDER_STRONG = "fc.border.strong";

    /** 正文主色。 */
    private static final String KEY_TEXT = "fc.text";

    /** 次要信息（面板标题、树节点、图标常态）。 */
    private static final String KEY_TEXT_SECONDARY = "fc.text.secondary";

    /** 辅助信息（元数据、占位、禁用）。 */
    private static final String KEY_TEXT_MUTED = "fc.text.muted";

    /** 聊天正文色（比主文本略柔）。 */
    private static final String KEY_TEXT_BODY = "fc.text.body";

    /** 主操作/选中/焦点强调色。 */
    private static final String KEY_ACCENT = "fc.accent";

    /** 强调色的 hover 态（比基色亮一档）。 */
    private static final String KEY_ACCENT_HOVER = "fc.accent.hover";

    /** 强调色上的文字（状态栏激活按钮）。 */
    private static final String KEY_ACCENT_CONTRAST = "fc.accent.contrast";

    /** 成功语义色。 */
    private static final String KEY_SUCCESS = "fc.success";

    /** 警告/运行中/未提交语义色。 */
    private static final String KEY_WARNING = "fc.warning";

    /** 危险/错误语义色。 */
    private static final String KEY_DANGER = "fc.danger";

    /** 危险色作为文字时的浅色（描边按钮常态）。 */
    private static final String KEY_DANGER_TEXT = "fc.danger.text";

    /** 危险色作为文字时的 hover/pressed 态。 */
    private static final String KEY_DANGER_TEXT_STRONG = "fc.danger.text.strong";

    /** 警告色作为图标/小字时的更亮一档（审批块的图标与 Review request）。 */
    private static final String KEY_WARNING_STRONG = "fc.warning.strong";

    /** 警告语义的说明文字色（审批块内的 note 正文）。 */
    private static final String KEY_WARNING_TEXT = "fc.warning.text";

    /** 行内代码文字色。 */
    private static final String KEY_CODE_INLINE = "fc.code.inline";

    /** 代码块正文色。 */
    private static final String KEY_CODE_TEXT = "fc.code.text";

    /** 日志时间列（最低对比度的一档）。 */
    private static final String KEY_LOG_TIME = "fc.log.time";

    /** 日志通道列。 */
    private static final String KEY_LOG_CHANNEL = "fc.log.channel";

    /** 日志正文。 */
    private static final String KEY_LOG_MESSAGE = "fc.log.message";

    /** 日志 INFO 级别色。 */
    private static final String KEY_LOG_INFO = "fc.log.info";

    /** 日志 DEBUG 级别色。 */
    private static final String KEY_LOG_DEBUG = "fc.log.debug";

    /** 强调色柔和填充的不透明度（14%）。 */
    private static final int ACCENT_SOFT_ALPHA = 36;

    /** 正文 14px。 */
    private static final int SIZE_BODY = 14;

    /** 控件、树节点、面板标题 13px。 */
    private static final int SIZE_CONTROL = 13;

    /** 会话标题 18px。 */
    private static final int SIZE_TITLE = 18;

    /** 元信息与状态栏 12px。 */
    private static final int SIZE_META = 12;

    /** 代码与日志 12px 等宽。 */
    private static final int SIZE_MONO = 12;

    /** 代码块正文 13px 等宽。 */
    private static final int SIZE_CODE = 13;

    /** 日志时间/耗时 11px 等宽（原型 11，取整后保持可读）。 */
    private static final int SIZE_LOG_SMALL = 11;

    /**
     * 正文字体族：微软雅黑优先，缺失时回退。
     *
     * <p>本轮按设计要求把 UI 与代码统一到微软雅黑（原型 {@code --sans} / {@code --mono} 同此），
     * 先保证中英文观感一致；字形细节与等宽列对齐留到后续再调。逻辑字体 {@code Dialog}
     * 的「逐字回退」在这里会让拉丁文走别的族，与原型不一致，因此改用显式族名。</p>
     */
    private static final String SANS = resolveFamily("Microsoft YaHei UI",
            "Microsoft YaHei", "Segoe UI", "Microsoft JhengHei UI", Font.DIALOG);

    /** 等宽/代码字体族：本轮与界面统一为微软雅黑（见 {@link #SANS}）。 */
    private static final String MONO = SANS;

    /** 主题缺键时的显式错误色：宁可刺眼，也不要静默用错色。 */
    private static final Color MISSING = new Color(0xFF, 0x00, 0xFF);

    /** 已告警过的缺失键（同一键只告警一次，避免绘制期刷屏）。 */
    private static final Map<String, Boolean> REPORTED = new ConcurrentHashMap<>();

    /** 字体缓存：键为「族/字号/字重」，族随主题变化时旧键自然失效。 */
    private static final Map<String, Font> FONTS = new ConcurrentHashMap<>();

    /** 工具类禁止实例化。 */
    private FableCodeTokens() {
    }

    /**
     * 中央阅读区底色。
     *
     * @return 颜色
     */
    public static Color canvas() {
        return color(KEY_CANVAS);
    }

    /**
     * 工具面板/标题栏/状态栏底色。
     *
     * @return 颜色
     */
    public static Color surface() {
        return color(KEY_SURFACE);
    }

    /**
     * 浮起层与 hover 底色。
     *
     * @return 颜色
     */
    public static Color raised() {
        return color(KEY_RAISED);
    }

    /**
     * 凹陷区（日志/代码块内底）。
     *
     * @return 颜色
     */
    public static Color sunken() {
        return color(KEY_SUNKEN);
    }

    /**
     * 分割线与代码块边界。
     *
     * @return 颜色
     */
    public static Color border() {
        return color(KEY_BORDER);
    }

    /**
     * 强分割线与输入器聚焦前的可见边界。
     *
     * @return 颜色
     */
    public static Color borderStrong() {
        return color(KEY_BORDER_STRONG);
    }

    /**
     * 正文主色。
     *
     * @return 颜色
     */
    public static Color text() {
        return color(KEY_TEXT);
    }

    /**
     * 次要信息色（面板标题、树节点、图标常态）。
     *
     * @return 颜色
     */
    public static Color textSecondary() {
        return color(KEY_TEXT_SECONDARY);
    }

    /**
     * 辅助信息色（元数据、占位、禁用）。
     *
     * @return 颜色
     */
    public static Color textMuted() {
        return color(KEY_TEXT_MUTED);
    }

    /**
     * 聊天正文色（比主文本略柔）。
     *
     * @return 颜色
     */
    public static Color textBody() {
        return color(KEY_TEXT_BODY);
    }

    /**
     * 主操作/选中/焦点强调色。
     *
     * @return 颜色
     */
    public static Color accent() {
        return color(KEY_ACCENT);
    }

    /**
     * 强调色的柔和填充（选中态背景，14% 不透明度）。
     *
     * @return 颜色
     */
    public static Color accentSoft() {
        return alpha(accent(), ACCENT_SOFT_ALPHA);
    }

    /**
     * 强调色的 hover 态（比基色亮一档）。
     *
     * @return 颜色
     */
    public static Color accentHover() {
        return color(KEY_ACCENT_HOVER);
    }

    /**
     * 强调色上的文字。
     *
     * @return 颜色
     */
    public static Color accentContrast() {
        return color(KEY_ACCENT_CONTRAST);
    }

    /**
     * 成功语义色。
     *
     * @return 颜色
     */
    public static Color success() {
        return color(KEY_SUCCESS);
    }

    /**
     * 警告/运行中/未提交语义色。
     *
     * @return 颜色
     */
    public static Color warning() {
        return color(KEY_WARNING);
    }

    /**
     * 危险/错误语义色。
     *
     * @return 颜色
     */
    public static Color danger() {
        return color(KEY_DANGER);
    }

    /**
     * 危险色作为文字时的浅色（描边按钮常态）。
     *
     * @return 颜色
     */
    public static Color dangerText() {
        return color(KEY_DANGER_TEXT);
    }

    /**
     * 危险色作为文字时的 hover/pressed 态。
     *
     * @return 颜色
     */
    public static Color dangerTextStrong() {
        return color(KEY_DANGER_TEXT_STRONG);
    }

    /**
     * 警告色作为图标与小字时的更亮一档。
     *
     * @return 颜色
     */
    public static Color warningStrong() {
        return color(KEY_WARNING_STRONG);
    }

    /**
     * 警告语义的说明文字色。
     *
     * @return 颜色
     */
    public static Color warningText() {
        return color(KEY_WARNING_TEXT);
    }

    /**
     * 行内代码文字色。
     *
     * @return 颜色
     */
    public static Color codeInline() {
        return color(KEY_CODE_INLINE);
    }

    /**
     * 代码块正文色。
     *
     * @return 颜色
     */
    public static Color codeText() {
        return color(KEY_CODE_TEXT);
    }

    /**
     * 日志时间列颜色。
     *
     * @return 颜色
     */
    public static Color logTime() {
        return color(KEY_LOG_TIME);
    }

    /**
     * 日志通道列颜色。
     *
     * @return 颜色
     */
    public static Color logChannel() {
        return color(KEY_LOG_CHANNEL);
    }

    /**
     * 日志正文颜色。
     *
     * @return 颜色
     */
    public static Color logMessage() {
        return color(KEY_LOG_MESSAGE);
    }

    /**
     * 日志 INFO 级别色。
     *
     * @return 颜色
     */
    public static Color logInfo() {
        return color(KEY_LOG_INFO);
    }

    /**
     * 日志 DEBUG 级别色。
     *
     * @return 颜色
     */
    public static Color logDebug() {
        return color(KEY_LOG_DEBUG);
    }

    /**
     * 聊天正文 14px。
     *
     * @return 字体
     */
    public static Font fontBody() {
        return font(SIZE_BODY, false, false);
    }

    /**
     * 控件、树节点、面板标题 13px。
     *
     * @return 字体
     */
    public static Font fontControl() {
        return font(SIZE_CONTROL, false, false);
    }

    /**
     * 会话标题 18px。
     *
     * @return 字体
     */
    public static Font fontTitle() {
        return font(SIZE_TITLE, false, false);
    }

    /**
     * 元信息 12px。
     *
     * @return 字体
     */
    public static Font fontMeta() {
        return font(SIZE_META, false, false);
    }

    /**
     * 状态栏小号文字 12px。
     *
     * @return 字体
     */
    public static Font fontStatus() {
        return font(SIZE_META, false, false);
    }

    /**
     * 代码与日志 12px 等宽。
     *
     * @return 字体
     */
    public static Font fontMono() {
        return font(SIZE_MONO, false, true);
    }

    /**
     * 代码块正文 13px 等宽。
     *
     * @return 字体
     */
    public static Font fontCode() {
        return font(SIZE_CODE, false, true);
    }

    /**
     * 行内代码 13px 等宽。
     *
     * @return 字体
     */
    public static Font fontCodeInline() {
        return font(SIZE_CODE, false, true);
    }

    /**
     * 工具活动行文字（与控件同档）。
     *
     * @return 字体
     */
    public static Font fontTool() {
        return fontControl();
    }

    /**
     * 日志时间 / 耗时的 11px 等宽。
     *
     * @return 字体
     */
    public static Font fontLogSmall() {
        return font(SIZE_LOG_SMALL, false, true);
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

    /**
     * 按点分键读取主题颜色；缺键时返回显式错误色并告警一次。
     *
     * @param key 主题键（对应 CSS 变量 {@code --fc-xxx}）
     * @return 颜色
     */
    private static Color color(String key) {
        FableThemeColors colors = FableUI.getThemeColors();
        Color value = colors == null ? null : colors.color(key, null);
        if (value != null) {
            return value;
        }
        if (REPORTED.putIfAbsent(key, Boolean.TRUE) == null) {
            AppLog.warn(LogChannel.APP, "ui_token_missing key={0}; check theme/fablecode-theme.css", key);
        }
        return MISSING;
    }

    /**
     * 取字体：族固定为逻辑字体（带逐字回退），字号与字重由调用方给定。
     *
     * @param size  字号
     * @param bold  是否加粗
     * @param mono  是否等宽
     * @return 字体
     */
    /**
     * 按顺序挑出第一个真实存在的字体族。
     *
     * <p>{@code new Font(name, ...)} 对不存在的族不会报错，只会静默落到默认字体，
     * 那样「字体设置生效了没有」就无从判断。这里显式比对已安装族，全部缺失时用
     * 逻辑字体兜底（逻辑字体一定存在，且带逐字回退）。</p>
     *
     * @param candidates 候选族名，按优先级排列
     * @return 可用族名
     */
    private static String resolveFamily(String... candidates) {
        Set<String> installed = new HashSet<>(List.of(
                GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String candidate : candidates) {
            if (installed.contains(candidate)) {
                return candidate;
            }
        }
        return Font.DIALOG;
    }

    private static Font font(int size, boolean bold, boolean mono) {
        String family = mono ? MONO : SANS;
        String cacheKey = family + '/' + size + (bold ? "b" : "");
        Font cached = FONTS.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        Font created = new Font(family, bold ? Font.BOLD : Font.PLAIN, size);
        FONTS.put(cacheKey, created);
        return created;
    }
}
