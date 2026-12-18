package com.fablecode.ui.shell;

import com.fablecode.git.DiffText;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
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

    /** 空 diff 的提示覆盖：提交内 diff 的「没有改动」与工作区 diff 不是一回事。 */
    private String emptyMessage = "";

    /** 构造。 */
    public DiffPane() {
        getStyleClass().add("fx-diff-pane");

        notice.getStyleClass().add("fx-diff-notice");
        // 提示是状态说明，不是 diff 正文：不进入选区与复制。
        notice.getStyleClass().add(FTextSelection.IGNORE_CLASS);
        notice.setWrapText(true);
        notice.setVisible(false);
        notice.setManaged(false);

        // 与文件页签一致：内容保持自身宽度（fitToWidth=false），长行靠横向滚动条完整看到，
        // 而不是被视口裁掉。
        scroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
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
     * 设置正文选区的键位（复制 / 取消）；由应用层把用户改过的 {@code key_set.json} 接进来。
     *
     * @param matcher 键位匹配回调
     */
    public void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
        lines.setKeyMatcher(matcher);
    }

    /**
     * 设置 hunk 级操作回调；仅工作区 diff 页签启用。
     *
     * @param handler 回调（动作, hunk 序号）
     */
    public void setOnHunkAction(
            java.util.function.BiConsumer<com.fablecode.git.GitService.HunkAction, Integer> handler) {
        lines.setOnHunkAction(handler);
    }

    /** 行右键菜单（回归用）。 */
    com.fableui.ui.components.FPopover hunkMenuFor(int lineIndex) {
        return lines.hunkMenuFor(lineIndex);
    }

    /** 正文选区控制器（回归用）。 */
    FTextSelection textSelection() {
        return lines.textSelection();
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
     * 覆盖「没有可显示的改动」的提示文案。
     *
     * @param value 文案；空串表示用默认的工作区文案
     */
    public void setEmptyMessage(String value) {
        emptyMessage = value == null ? "" : value;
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
    private String message(String text, boolean binary, boolean truncated, String error) {
        if (error != null && !error.isEmpty()) {
            return I18n.get(I18nKeys.UI_GIT_DIFF_FAILED, error);
        }
        if (binary) {
            return I18n.get(I18nKeys.UI_GIT_DIFF_BINARY);
        }
        if (text == null || text.isBlank()) {
            return emptyMessage.isEmpty() ? I18n.get(I18nKeys.UI_GIT_DIFF_EMPTY) : emptyMessage;
        }
        return truncated ? I18n.get(I18nKeys.UI_GIT_DIFF_TRUNCATED) : "";
    }
}