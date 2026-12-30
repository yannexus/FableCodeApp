package com.fablecode.ui.shell;

import com.fablecode.git.DiffText;
import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.function.BiConsumer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Font;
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
    private final TreeMap<Integer, Row> rows = new TreeMap<>();

    /**
     * 行节点回收池：滚出窗口的行节点不丢弃，随后进窗口的行直接复用。
     *
     * <p>新建的行在布局阶段才挂进场景图，当帧还没走 CSS，画出去是默认黑字、默认字体，
     * 滚动时视口边缘就会闪一行「黑影」。复用节点后只改文本与样式类，主题色早已解析好。</p>
     */
    private final Deque<Row> pool = new ArrayDeque<>();

    /** 回收池上限：滚动一次最多多出一屏行，超出说明在抖动，多出来的直接丢掉更省内存。 */
    private static final int MAX_POOL = 160;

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

    /** 全部行的正文（与 {@link #lines} 一一对应）：算宽度时按文本扫一遍。 */
    private List<String> texts = List.of();

    /** 最宽一行的像素宽；负数表示还没量过（等 CSS 字体应用后再量）。 */
    private double widestText = -1;

    /** 参与精确测量的候选行下标：装载时按显示列宽挑一次。 */
    private int[] widestCandidates = new int[0];

    /** 上次测量用的行字体：字体（主题 / 字号）变了要重量内容宽度。 */
    private Font measuredFont;

    /** 上次测量用的行尾留白（{@code .fx-diff-text} 没有 padding，通常为 0）。 */
    private double measuredTrailing = -1;

    /** 隐藏的测量探针文本：挂在场景里才能继承 CSS 的行字体，不进布局、不进选区。 */
    private final Text measureText = new Text();

    /** 当前显示行对应的 hunk 序号（0 起；-1 表示不在 hunk 内）。 */
    private int[] hunkOfLine = new int[0];

    /** 连续增删变更块的起始行下标。 */
    private List<Integer> changeStarts = List.of();

    /** 当前定位到的变更块下标；尚未定位时为 -1。 */
    private int changeCursor = -1;

    /** 搜索命中的高亮行下标；-1 表示无。 */
    private int highlightedRow = -1;

    /** 变更定位状态变化回调。 */
    private Runnable onNavigationChanged = () -> { };

    /** 右键菜单触发的 hunk 动作回调（动作, hunk 序号）。 */
    private BiConsumer<GitService.HunkAction, Integer> onHunkAction = (action, index) -> {
    };

    /** hunk 右键菜单。 */
    private final FPopover hunkMenu = new FPopover().group("diff-hunk");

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
        // 测量探针：不可见、不参与布局、不参与复制，只为了在首帧布局前就拿到 CSS 的行字体。
        measureText.getStyleClass().addAll("fx-diff-measure", FTextSelection.IGNORE_CLASS);
        measureText.setManaged(false);
        measureText.setVisible(false);
        getChildren().add(measureText);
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

    /**
     * 注册 hunk 级操作回调；仅工作区 diff 页签启用。
     *
     * @param handler 回调（动作, hunk 序号）
     */
    void setOnHunkAction(BiConsumer<GitService.HunkAction, Integer> handler) {
        onHunkAction = handler == null ? (action, index) -> {
        } : handler;
    }

    /** 行右键菜单：Stage / Unstage / Discard 当前 hunk（回归用）。 */
    FPopover hunkMenuFor(int lineIndex) {
        fillHunkMenu(lineIndex);
        return hunkMenu;
    }

    private void fillHunkMenu(int lineIndex) {
        hunkMenu.clear();
        if (lineIndex < 0 || lineIndex >= hunkOfLine.length || hunkOfLine[lineIndex] < 0) {
            return;
        }
        int hunk = hunkOfLine[lineIndex];
        hunkMenu.addItem(I18n.get(I18nKeys.UI_GIT_HUNK_STAGE), null,
            () -> onHunkAction.accept(GitService.HunkAction.STAGE, hunk));
        hunkMenu.addItem(I18n.get(I18nKeys.UI_GIT_HUNK_UNSTAGE), null,
            () -> onHunkAction.accept(GitService.HunkAction.UNSTAGE, hunk));
        hunkMenu.addItem(I18n.get(I18nKeys.UI_GIT_HUNK_DISCARD), null,
            () -> onHunkAction.accept(GitService.HunkAction.DISCARD, hunk));
    }

    /** 选区控制器（回归用）。 */
    FTextSelection textSelection() {
        return selection;
    }

    /** 设置变更定位状态变化回调（用于刷新上一处 / 下一处按钮与位置文案）。 */
    void setOnNavigationChanged(Runnable action) {
        onNavigationChanged = action == null ? () -> { } : action;
    }

    /** 变更块数量。 */
    int changeCount() {
        return changeStarts.size();
    }

    /** 当前定位到的变更块下标；尚未定位时为 {@code -1}。 */
    int changeCursor() {
        return changeCursor;
    }

    /** 跳到下一处差异；已到最后一处时原地重定位。 */
    boolean nextChange() {
        if (changeStarts.isEmpty()) {
            return false;
        }
        int next = changeCursor < 0 ? 0 : Math.min(changeCursor + 1, changeStarts.size() - 1);
        return jumpToChange(next);
    }

    /** 跳到上一处差异；已经在第一处时返回 false。 */
    boolean previousChange() {
        if (changeCursor <= 0 || changeStarts.isEmpty()) {
            return false;
        }
        return jumpToChange(changeCursor - 1);
    }

    private boolean jumpToChange(int index) {
        if (index < 0 || index >= changeStarts.size()) {
            return false;
        }
        changeCursor = index;
        scrollToRow(changeStarts.get(index));
        onNavigationChanged.run();
        return true;
    }

    /**
     * 把某一行滚动到视口上方附近（搜索定位 / 差异导航共用）。
     *
     * @param rowIndex 可见行下标（{@code lines} 内，0 起）
     */
    void scrollToRow(int rowIndex) {
        Insets insets = getInsets();
        double contentHeight = insets.getTop() + insets.getBottom() + lines.size() * ROW_HEIGHT;
        double viewportHeight = scroll.getViewportBounds().getHeight();
        double max = contentHeight - viewportHeight;
        if (max <= 0) {
            scroll.setVvalue(0);
            return;
        }
        double rowTop = insets.getTop() + Math.max(0, rowIndex) * ROW_HEIGHT;
        double target = Math.max(0, rowTop - ROW_HEIGHT * 1.5);
        scroll.setVvalue(Math.min(1, target / max));
    }

    /**
     * 高亮搜索命中的行；-1 清除高亮。
     *
     * @param rowIndex 可见行下标
     */
    void setHighlightedRow(int rowIndex) {
        if (highlightedRow == rowIndex) {
            return;
        }
        int previous = highlightedRow;
        highlightedRow = rowIndex;
        Row oldRow = rows.get(previous);
        if (oldRow != null) {
            oldRow.box.getStyleClass().remove("fx-search-hit");
        }
        Row newRow = rows.get(rowIndex);
        if (newRow != null) {
            newRow.box.getStyleClass().add("fx-search-hit");
        }
    }

    /** 当前高亮行（回归用）。 */
    int highlightedRow() {
        return highlightedRow;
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
        hunkOfLine = new int[visible.size()];
        int hunk = -1;
        for (int i = 0; i < visible.size(); i++) {
            if (visible.get(i).kind() == DiffText.Kind.HUNK) {
                hunk++;
            }
            hunkOfLine[i] = hunk;
        }
        List<Integer> starts = new ArrayList<>();
        boolean inChange = false;
        for (int i = 0; i < visible.size(); i++) {
            DiffText.Kind kind = visible.get(i).kind();
            boolean change = kind == DiffText.Kind.ADDED || kind == DiffText.Kind.REMOVED;
            if (change && !inChange) {
                starts.add(i);
            }
            inChange = change;
        }
        changeStarts = List.copyOf(starts);
        changeCursor = -1;
        highlightedRow = -1;
        int max = 0;
        for (DiffText.Line line : visible) {
            max = Math.max(max, Math.max(line.oldLine(), line.newLine()));
        }
        digits = Math.max(MIN_DIGITS, String.valueOf(Math.max(1, max)).length());
        gutter = digits * NUMBER_CHAR_WIDTH + NUMBER_GAP;
        // 正文只取一次，宽度测量和行节点共用；新内容不能沿用上一份 diff 的宽度。
        texts = visible.stream().map(DiffText.Line::text).toList();
        widestCandidates = LineWidths.widestIndices(texts);
        widestText = -1;
        measuredFont = null;
        measuredTrailing = -1;
        // 旧行节点即将丢弃：先收掉指向它们的选区与钉住集合。
        selection.clear();
        pinnedRows.clear();
        clearRows();
        requestLayout();
        scroll.requestLayout();
        onNavigationChanged.run();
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
    protected double computePrefWidth(double height) {
        // 在算 prefWidth 的时机测量：这里只是查询，不改布局；结果直接决定这次布局里
        // 滚动容器给内容多宽，也就决定了要不要出现横向滚动条。
        measureContentWidth();
        Insets insets = getInsets();
        // 内容宽 = 两列行号 + 标记列 + 最宽一行；比视口窄时撑满视口，
        // 短 diff 的行底色仍铺满整宽，也不会凭空长出横向滚动条。
        double content = insets.getLeft() + insets.getRight() + gutter * 2 + MARK_WIDTH
            + Math.max(0, widestText);
        return Math.max(content, viewportWidth());
    }

    @Override
    protected void layoutChildren() {
        Insets insets = getInsets();
        // 选区带铺满整行高（宿主是每一行 HBox，行内坐标从 0 起），避免多行选中时 diff 行间露出横向断裂带。
        selection.bandRows(ROW_HEIGHT, 0);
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
        Iterator<Map.Entry<Integer, Row>> iterator = rows.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Row> entry = iterator.next();
            if ((entry.getKey() < first || entry.getKey() >= last)
                    && !pinnedRows.contains(entry.getKey())) {
                getChildren().remove(entry.getValue().box);
                recycle(entry.getValue());
                iterator.remove();
                structureChanged = true;
            }
        }

        double width = Math.max(0, getWidth() - insets.getLeft() - insets.getRight());
        List<Row> added = new ArrayList<>();
        for (int index = first; index < last; index++) {
            if (rows.containsKey(index)) {
                continue;
            }
            Row row = takeRow(index);
            rows.put(index, row);
            added.add(row);
            structureChanged = true;
        }
        if (structureChanged) {
            // 复制按场景图顺序拼接文本：向上滚动时新补的行必须插回行号顺序，不能一律追加到末尾。
            syncChildren();
            // 行到这一刻才在场景里，applyCss 也才有效：挂之前补 CSS 是空操作，那一帧就会画成默认黑。
            for (Row row : added) {
                row.applyPendingCss();
            }
        }

        double y = insets.getTop() + first * ROW_HEIGHT;
        for (int index = first; index < last; index++, y += ROW_HEIGHT) {
            rows.get(index).box.resizeRelocate(insets.getLeft(), y, width, ROW_HEIGHT);
        }
        // 被钉住但已在窗口外的行保持在原行位置；宽度变化时一并跟随。
        for (int index : pinnedRows) {
            if (index >= first && index < last) {
                continue;
            }
            Row row = rows.get(index);
            if (row != null) {
                row.box.resizeRelocate(insets.getLeft(), insets.getTop() + index * ROW_HEIGHT, width,
                        ROW_HEIGHT);
            }
        }
    }

    /** 取一行渲染：优先复用池里的节点（已带主题色与字体），池空才新建。 */
    private Row takeRow(int index) {
        Row row = pool.pollFirst();
        if (row == null) {
            row = new Row();
        }
        row.bind(index);
        return row;
    }

    /** 行节点进回收池；池满则丢弃，由 GC 收走。 */
    private void recycle(Row row) {
        if (pool.size() < MAX_POOL) {
            pool.addLast(row);
        }
    }

    /**
     * 量一次内容宽度（最宽一行）；字体取自隐藏探针的 CSS 结果，不用等行节点建出来。
     */
    private void measureContentWidth() {
        if (lines.isEmpty()) {
            widestText = 0;
            return;
        }
        Font font = measureText.getFont();
        if (font == null) {
            return;
        }
        // {@code .fx-diff-text} 没有行尾 padding，行宽就是字宽本身。
        double trailing = 0;
        if (font.equals(measuredFont) && trailing == measuredTrailing && widestText >= 0) {
            return;
        }
        measuredFont = font;
        measuredTrailing = trailing;
        widestText = LineWidths.widestPixels(texts, widestCandidates, font) + trailing;
    }

    /** 视口宽；还没布局出视口时退化为滚动容器自身的宽度。 */
    private double viewportWidth() {
        double viewport = scroll.getViewportBounds().getWidth();
        return viewport > 0 ? viewport : scroll.getWidth();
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

    /** 回收全部行节点（节点进池子，换 diff 后直接复用）。 */
    private void clearRows() {
        for (Row row : rows.values()) {
            getChildren().remove(row.box);
            recycle(row);
        }
        rows.clear();
    }

    /** 行节点按行号顺序重建场景图；测量探针始终留在最后（不可见、不参与布局）。 */
    private void syncChildren() {
        List<Node> all = new ArrayList<>(rows.size() + 1);
        for (Row row : rows.values()) {
            all.add(row.box);
        }
        all.add(measureText);
        getChildren().setAll(all);
    }

    /**
     * 一行：旧行号 + 新行号 + 标记 + 正文。
     *
     * <p>行节点会被复用，{@link #bind(int)} 只改文本与样式类，节点本身不重建：新进窗口的行
     * 在当帧渲染时就已经带着主题色和行字体，不会先按默认黑画一帧。</p>
     */
    private final class Row {

        /** 行盒：高度固定，宽度交给布局阶段。 */
        private final HBox box;

        private final Text oldNumber = new Text();

        private final Text newNumber = new Text();

        private final StackPane oldCell = cell(oldNumber);

        private final StackPane newCell = cell(newNumber);

        private final Text glyph = new Text();

        private final StackPane mark = new StackPane(glyph);

        private final Text body = new Text();

        /** 当前行的增删样式类：复用行换了类型要把它换掉。 */
        private String kindClass = "fx-diff-line-context";

        /** 当前行下标（bind 更新，右键菜单用）。 */
        private int rowIndex = -1;

        /** 是否已经绑过内容（首次绑定整行都是新节点，必须补一次 CSS）。 */
        private boolean bound;

        /** 这一帧有没有新建节点 / 换样式类：等行挂进场景后再补一次 CSS。 */
        private boolean cssPending;

        Row() {
            mark.setAlignment(Pos.CENTER);
            mark.setMinWidth(MARK_WIDTH);
            mark.setPrefWidth(MARK_WIDTH);
            mark.setMaxWidth(MARK_WIDTH);
            glyph.getStyleClass().add("fx-diff-mark");
            // 行号与 +/- 标记是界面装饰：不进选区、不参与复制，也不显示文本光标。
            oldCell.getStyleClass().add(FTextSelection.IGNORE_CLASS);
            newCell.getStyleClass().add(FTextSelection.IGNORE_CLASS);
            mark.getStyleClass().add(FTextSelection.IGNORE_CLASS);
            oldCell.setCursor(Cursor.DEFAULT);
            newCell.setCursor(Cursor.DEFAULT);
            mark.setCursor(Cursor.DEFAULT);
            applyGutter();

            body.getStyleClass().add("fx-diff-text");
            HBox.setHgrow(body, Priority.ALWAYS);

            box = new HBox(oldCell, newCell, mark, body);
            box.getStyleClass().addAll("fx-diff-line", kindClass);
            // hover / 增删底色铺满整行时，正文与各列在行盒里垂直居中。
            box.setAlignment(Pos.CENTER_LEFT);
            box.setMinHeight(ROW_HEIGHT);
            box.setPrefHeight(ROW_HEIGHT);
            box.setMaxHeight(ROW_HEIGHT);
            box.setOnContextMenuRequested(event -> {
                fillHunkMenu(rowIndex);
                if (!hunkMenu.items().isEmpty()) {
                    hunkMenu.showAt(box, event.getScreenX(), event.getScreenY());
                }
                event.consume();
            });
        }

        /** 让本行显示第 {@code index} 行（0 起）的内容。 */
        private void bind(int index) {
            rowIndex = index;
            if (highlightedRow == index) {
                if (!box.getStyleClass().contains("fx-search-hit")) {
                    box.getStyleClass().add("fx-search-hit");
                }
            } else {
                box.getStyleClass().remove("fx-search-hit");
            }
            DiffText.Line line = lines.get(index);
            oldNumber.setText(line.oldLine() <= 0 ? "" : String.valueOf(line.oldLine()));
            newNumber.setText(line.newLine() <= 0 ? "" : String.valueOf(line.newLine()));
            glyph.setText(markOf(line.kind()));
            body.setText(line.text().isEmpty() ? " " : line.text());
            applyGutter();
            boolean restyled = !bound;
            bound = true;
            String next = styleClassOf(line.kind());
            if (!next.equals(kindClass)) {
                box.getStyleClass().remove(kindClass);
                box.getStyleClass().add(next);
                kindClass = next;
                restyled = true;
            }
            cssPending = restyled;
        }

        /**
         * 行挂进场景图之后补一次 CSS。
         *
         * <p>必须在 {@code syncChildren()} 之后再调：{@code applyCss()} 只对已在 {@code Scene}
         * 里的节点有效，对还没挂上去的行是空操作——那一帧就会按默认黑画出去。</p>
         */
        private void applyPendingCss() {
            if (cssPending) {
                cssPending = false;
                box.applyCss();
            }
        }

        /** 行号列宽随位数变（换 diff 时），复用行要跟着改。 */
        private void applyGutter() {
            if (oldCell.getMinWidth() == gutter) {
                return;
            }
            oldCell.setMinWidth(gutter);
            oldCell.setPrefWidth(gutter);
            oldCell.setMaxWidth(gutter);
            newCell.setMinWidth(gutter);
            newCell.setPrefWidth(gutter);
            newCell.setMaxWidth(gutter);
        }

        /** 一列行号：固定宽度、右对齐；0 表示这一侧没有对应行，留空但列宽不变。 */
        private StackPane cell(Text text) {
            text.getStyleClass().add("fx-diff-number");
            StackPane cell = new StackPane(text);
            cell.setAlignment(Pos.CENTER_RIGHT);
            cell.setPadding(new Insets(0, NUMBER_GAP, 0, 0));
            return cell;
        }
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