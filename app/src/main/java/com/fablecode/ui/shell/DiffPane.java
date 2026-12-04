package com.fablecode.ui.shell;

import com.fablecode.git.DiffText;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 只读 diff 页签：顶部一行提示（空 / 二进制 / 超限 / 失败），下面是 diff 行。
 *
 * <p>与 {@link FilePane} 平级，都是页签里的内容面板；数据由 Git 层提供，本类只负责
 * 把 {@link com.fablecode.git.GitService.DiffResult} 翻译成界面状态。</p>
 */
public final class DiffPane extends VBox {

    /** diff 行容器。 */
    private final DiffLinesView lines;

    /** 承载 diff 行的滚动容器。 */
    private final FScrollPane scroll;

    /** 空 / 二进制 / 超限 / 失败提示。 */
    private final Label notice = new Label();

    /** 构造。 */
    public DiffPane() {
        getStyleClass().add("fx-diff-pane");

        notice.getStyleClass().add("fx-diff-notice");
        notice.setWrapText(true);
        notice.setVisible(false);
        notice.setManaged(false);

        scroll = FScrollPane.of(null).verticalOnly().fitToWidth(true);
        scroll.getStyleClass().add("fx-diff-scroll");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        lines = new DiffLinesView(scroll);
        scroll.setContent(lines);

        getChildren().addAll(notice, scroll);
    }

    /**
     * 装载一次 diff 结果。
     *
     * @param text      unified diff 文本
     * @param binary    是否二进制
     * @param truncated 是否被截断
     * @param error     失败原因；空串表示成功
     */
    public void setDiff(String text, boolean binary, boolean truncated, String error) {
        String message = message(text, binary, truncated, error);
        boolean hasMessage = !message.isEmpty();
        notice.setText(message);
        notice.setVisible(hasMessage);
        notice.setManaged(hasMessage);

        List<DiffText.Line> parsed = error == null || error.isEmpty()
                ? DiffText.parse(text)
                : List.<DiffText.Line>of();
        lines.setLines(parsed);
        boolean showLines = parsed.stream().anyMatch(line -> line.kind() != DiffText.Kind.META);
        scroll.setVisible(showLines);
        scroll.setManaged(showLines);
    }

    /**
     * 当前提示文案（回归用）。
     *
     * @return 提示；无提示时为空串
     */
    String noticeText() {
        return notice.isVisible() ? notice.getText() : "";
    }

    /** 当前 diff 行数（回归用）。 */
    int totalLineCount() {
        return lines.totalLineCount();
    }

    /** 已渲染行数（回归用）。 */
    int renderedLineCount() {
        return lines.renderedLineCount();
    }

    /** 第一行可见行号（回归用）。 */
    int firstRenderedLine() {
        return lines.firstRenderedLine();
    }

    /** 最后一行可见行号（回归用）。 */
    int lastRenderedLine() {
        return lines.lastRenderedLine();
    }

    /** 滚动容器（回归用）。 */
    FScrollPane diffScroll() {
        return scroll;
    }

    /** 是否正在显示 diff 行（回归用）。 */
    boolean showingLines() {
        return scroll.isVisible();
    }

    /**
     * 把结果翻译成提示文案。
     *
     * @param text      diff 文本
     * @param binary    是否二进制
     * @param truncated 是否被截断
     * @param error     失败原因
     * @return 文案；正常内容时为空串
     */
    private static String message(String text, boolean binary, boolean truncated, String error) {
        if (error != null && !error.isEmpty()) {
            return I18n.get(I18nKeys.UI_GIT_DIFF_FAILED, error);
        }
        if (binary) {
            return I18n.get(I18nKeys.UI_GIT_DIFF_BINARY);
        }
        if (text == null || text.isBlank()) {
            return I18n.get(I18nKeys.UI_GIT_DIFF_EMPTY);
        }
        return truncated ? I18n.get(I18nKeys.UI_GIT_DIFF_TRUNCATED) : "";
    }
}