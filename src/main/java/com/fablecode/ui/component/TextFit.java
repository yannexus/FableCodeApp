package com.fablecode.ui.component;

import java.awt.FontMetrics;

/**
 * 单行文本宽度适配工具。
 *
 * <p>原型里所有长文本（树节点、会话标题、Git 文件名、工具活动行目标）都是
 * {@code text-overflow: ellipsis}。Swing 的原生标签只会硬裁，视觉上像是内容被切断，
 * 因此统一在这里做「按像素宽度截断并补省略号」，各组件只负责调用。</p>
 */
public final class TextFit {

    /** 单行省略号（U+2026，比三个句点更贴近原型）。 */
    private static final String ELLIPSIS = "\u2026";

    /** 工具类禁止实例化。 */
    private TextFit() {
    }

    /**
     * 按可用宽度截断文本，超出部分以省略号代替。
     *
     * <p>宽度已经够用或输入为空时原样返回，不做任何拷贝。</p>
     *
     * @param text      原文，可为 null
     * @param metrics   用于测量宽度的字体度量
     * @param available 可用宽度（像素），负数或 0 视为「完全放不下」
     * @return 截断后的文本；输入为 null 时返回空串
     */
    public static String ellipsize(String text, FontMetrics metrics, int available) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (available <= 0) {
            return "";
        }
        if (metrics.stringWidth(text) <= available) {
            return text;
        }
        int limit = Math.max(0, available - metrics.stringWidth(ELLIPSIS));
        int end = text.length();
        while (end > 0 && metrics.stringWidth(text.substring(0, end)) > limit) {
            end--;
        }
        // 一个字符都放不下时也要保留省略号，让用户知道这里被截断了。
        return text.substring(0, Math.max(0, end)) + ELLIPSIS;
    }
}
