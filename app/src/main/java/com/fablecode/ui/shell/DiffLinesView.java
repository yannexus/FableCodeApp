package com.fablecode.ui.shell;

import com.fablecode.git.DiffText;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;

/**
 * diff 行的虚拟化容器：固定行高，只保留视口附近的行。
 *
 * <p>与 {@link CodeLinesView} 同一套思路，区别是每行多一列旧行号、一列新行号和一个
 * {@code +} / {@code -} 标记；行背景按增删类型着色。文件头行（{@code diff --git} /
 * {@code index} 等）在装载时被过滤掉，只显示 hunk 之后的内容。</p>
 *
 * <p>行文字同样可以拖选、复制；行号与 {@code +} / {@code -} 标记是装饰列，不进入选区。
 * 拖选期间已物化的行会被钉住，滚动补行时选区不会断。</p>
 */
final class DiffLinesView extends Pane {

    /** 行高，与代码视图一致，两处切换时视觉不跳。 */
    static final double ROW_HEIGHT = 19.4;

    /** 视口上下各多渲染几行，快速滚动时不露白。 */
    private static final int OVERSCAN = 4;

    /** 拖选时最多钉住的行数；超过后停止扩大钉住集合，避免大 diff 把整份内容物化。 */
    private static final int MAX_PINNED_ROWS = 500;

    /** 行号列最少预留的位数，避免 1 位数时空列过窄。 */
    private static final int MIN_DIGITS = 3;

    /** 单个行号字符的宽度上界（12.5px 等宽字实测约 7.1px，留余量防止放大后裁字）。 */
    private static final double NUMBER_CHAR_WIDTH = 8.0;

    /** 行号列右侧留白。 */
    private static final double NUMBER_GAP = 8;

    /** 增删标记列宽。 */
    private static final double MARK_WIDTH = 16;

    /** 外侧滚动容器；视口高度与滚动位置都从它读取。 */
    private final FScrollPane scroll;

    /** 已建好的行，按行号索引。 */
    private final TreeMap<Integer, HBox> rows = new TreeMap<>();

    /** 拖选期间钉住的行：窗口移走后仍保留节点，选区起点与已拖过的内容不会断。 */
    private final TreeSet<Integer> pinnedRows = new TreeSet<>();

    /** 选区控制器（行文字可选、可复制）。 */
    private final FTextSelection selection;

    /** 全部行（已过滤文件头）。 */
    private List<DiffText.Line> lines = List.of();

    /** 行号列要显示几位：按最大行号的位数算，左右两列共用。 */
    private int digits = MIN_DIGITS;

    /** 单侧行号列宽（像素）：固定值，保证左右两列严格对齐。 */
    private double gutter = MIN_DIGITS * NUMBER_CHAR_WIDTH + NUMBER_GAP;

    /**
     * 构造。
     *
     * @param scroll 承载本视图的滚动容器
     */
    DiffLinesView(FScrollPane scroll) {
        this.scroll = scroll;
        getStyleClass().add("fx-diff-lines");
        // diff 正文可选：行尾空白保持 I 形光标，行号 / 标记列用默认箭头。
        setCursor(Cursor.TEXT);
        selection = FTextSelection.install(this)
                .autoScroll(scroll)
                .copyLabel(I18n.get(I18nKeys.CONVERSATION_SELECTION_COPY));
        scroll.vvalueProperty().addListener((observable, oldValue, newValue) -> requestLayout());
        scroll.viewportBoundsProperty().addListener((observable, oldValue, newValue) -> requestLayout());
    }

    /**
     * 设置选区键位（复制 / 取消）；由应用层把 {@code key_set.json} 的绑定接进来。
     *
     * @param matcher 键位匹配回调
     */
    void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
        selection.keyMatcher(matcher);
    }

    /** 选区控制器（回归用）。 */
    FTextSelection textSelection() {
        return selection;
    }

    /**
     * 装载 diff 行。
     *
     * @param value 解析后的行；文件头行会被过滤
     */
    void setLines(List<DiffText.Line> value) {
        List<DiffText.Line> visible = value == null ? List.of() : value.stream()
                .filter(line -> line.kind() != DiffText.Kind.META)
                .toList();
        lines = visible;
        int max = 0;
        for (DiffText.Line line : visible) {
            max = Math.max(max, Math.max(line.oldLine(), line.newLine()));
        }
        digits = Math.max(MIN_DIGITS, String.valueOf(Math.max(1, max)).length());
        gutter = digits * NUMBER_CHAR_WIDTH + NUMBER_GAP;
        // 旧行节点即将丢弃：先收掉指向它们的选区与钉住集合。
        selection.clear();
        pinnedRows.clear();
        clearRows();
        requestLayout();
        scroll.requestLayout();
    }

    /** 当前渲染出的行数（回归用）。 */
    int renderedLineCount() {
        return rows.size();
    }

    /** 第一行可见行的下标（从 1 开始，回归用）。 */
    int firstRenderedLine() {
        return rows.isEmpty() ? 0 : rows.firstKey() + 1;
    }

    /** 最后一行可见行的下标（从 1 开始，回归用）。 */
    int lastRenderedLine() {
        return rows.isEmpty() ? 0 : rows.lastKey() + 1;
    }

    /** 总行数（回归用）。 */
    int totalLineCount() {
        return lines.size();
    }

    @Override
    protected double computePrefHeight(double width) {
        Insets insets = getInsets();
        return insets.getTop() + insets.getBottom() + lines.size() * ROW_HEIGHT;
    }

    @Override
    protected void layoutChildren() {
        Insets insets = getInsets();
        double viewportHeight = scroll.getViewportBounds().getHeight();
        double totalHeight = insets.getTop() + insets.getBottom() + lines.size() * ROW_HEIGHT;
        double offset = scroll.getVvalue() * Math.max(0, totalHeight - viewportHeight);

        int first = Math.max(0,
                (int) Math.floor((offset - insets.getTop()) / ROW_HEIGHT) - OVERSCAN);
        first = Math.min(first, lines.size());
        int last = Math.min(lines.size(),
                (int) Math.ceil((offset + viewportHeight - insets.getTop()) / ROW_HEIGHT) + OVERSCAN);
        last = Math.max(first, last);

        // 有选区 / 正在拖选时，窗口里已经物化的行不再回收，跨行选区才不会断。
        updatePinnedRows();

        boolean structureChanged = false;
        Iterator<Map.Entry<Integer, HBox>> iterator = rows.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, HBox> entry = iterator.next();
            if ((entry.getKey() < first || entry.getKey() >= last)
                    && !pinnedRows.contains(entry.getKey())) {
                getChildren().remove(entry.getValue());
                iterator.remove();
                structureChanged = true;
            }
        }

        double width = Math.max(0, getWidth() - insets.getLeft() - insets.getRight());
        for (int index = first; index < last; index++) {
            if (rows.containsKey(index)) {
                continue;
            }
            HBox row = buildRow(index);
            rows.put(index, row);
            structureChanged = true;
        }
        if (structureChanged) {
            // 复制按场景图顺序拼接文本：向上滚动时新补的行必须插回行号顺序，不能一律追加到末尾。
            getChildren().setAll(rows.values());
        }

        double y = insets.getTop() + first * ROW_HEIGHT;
        for (int index = first; index < last; index++, y += ROW_HEIGHT) {
            rows.get(index).resizeRelocate(insets.getLeft(), y, width, ROW_HEIGHT);
        }
        // 被钉住但已在窗口外的行保持在原行位置；宽度变化时一并跟随。
        for (int index : pinnedRows) {
            if (index >= first && index < last) {
                continue;
            }
            HBox row = rows.get(index);
            if (row != null) {
                row.resizeRelocate(insets.getLeft(), insets.getTop() + index * ROW_HEIGHT, width,
                        ROW_HEIGHT);
            }
        }
    }

    /** 选区存在时把已物化的行全部钉住；选区收掉后清空。 */
    private void updatePinnedRows() {
        if (!selection.isDragging() && !selection.hasSelection()) {
            pinnedRows.clear();
            return;
        }
        for (int index : rows.keySet()) {
            if (pinnedRows.size() >= MAX_PINNED_ROWS) {
                return;
            }
            pinnedRows.add(index);
        }
    }

    /** 丢弃全部行节点。 */
    private void clearRows() {
        getChildren().removeAll(rows.values());
        rows.clear();
    }

    /** 建一行：旧行号 + 新行号 + 标记 + 文本。 */
    private HBox buildRow(int index) {
        DiffText.Line line = lines.get(index);

        // 固定宽度的列 + 右对齐 Text：宽度不依赖 Label 皮肤，也不靠补空格（文本排版
        // 会压缩成串空格），因此左右两列严格对齐，且永远不会出现省略号。
        StackPane oldNumber = column(line.oldLine());
        StackPane newNumber = column(line.newLine());
        StackPane mark = new StackPane(new Text(markOf(line.kind())));
        mark.setAlignment(Pos.CENTER);
        mark.setMinWidth(MARK_WIDTH);
        mark.setPrefWidth(MARK_WIDTH);
        mark.setMaxWidth(MARK_WIDTH);
        if (mark.getChildren().get(0) instanceof Text glyph) {
            glyph.getStyleClass().add("fx-diff-mark");
        }
        // 行号与 +/- 标记是界面装饰：不进选区、不参与复制。
        oldNumber.getStyleClass().add(FTextSelection.IGNORE_CLASS);
        newNumber.getStyleClass().add(FTextSelection.IGNORE_CLASS);
        mark.getStyleClass().add(FTextSelection.IGNORE_CLASS);
        oldNumber.setCursor(Cursor.DEFAULT);
        newNumber.setCursor(Cursor.DEFAULT);
        mark.setCursor(Cursor.DEFAULT);

        Text text = new Text(line.text().isEmpty() ? " " : line.text());
        text.getStyleClass().add("fx-diff-text");
        HBox.setHgrow(text, Priority.ALWAYS);

        HBox row = new HBox(oldNumber, newNumber, mark, text);
        row.getStyleClass().addAll("fx-diff-line", styleClassOf(line.kind()));
        // hover / 增删底色铺满整行时，正文与各列在行盒里垂直居中。
        row.setAlignment(Pos.CENTER_LEFT);
        row.setMinHeight(ROW_HEIGHT);
        row.setPrefHeight(ROW_HEIGHT);
        row.setMaxHeight(ROW_HEIGHT);
        return row;
    }

    /**
     * 一列行号：固定宽度、右对齐；0 表示这一侧没有对应行，留空但列宽不变。
     *
     * @param value 行号
     * @return 行号列
     */
    private StackPane column(int value) {
        Text text = new Text(value <= 0 ? "" : String.valueOf(value));
        text.getStyleClass().add("fx-diff-number");
        StackPane cell = new StackPane(text);
        cell.setAlignment(Pos.CENTER_RIGHT);
        cell.setPadding(new Insets(0, NUMBER_GAP, 0, 0));
        cell.setMinWidth(gutter);
        cell.setPrefWidth(gutter);
        cell.setMaxWidth(gutter);
        return cell;
    }

    /** 增删标记。 */
    private static String markOf(DiffText.Kind kind) {
        return switch (kind) {
            case ADDED -> "+";
            case REMOVED -> "-";
            default -> "";
        };
    }

    /** 行样式类。 */
    private static String styleClassOf(DiffText.Kind kind) {
        return switch (kind) {
            case ADDED -> "fx-diff-line-add";
            case REMOVED -> "fx-diff-line-del";
            case HUNK -> "fx-diff-line-hunk";
            case NO_NEWLINE -> "fx-diff-line-note";
            default -> "fx-diff-line-context";
        };
    }
}