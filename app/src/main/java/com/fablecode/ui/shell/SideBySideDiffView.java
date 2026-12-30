package com.fablecode.ui.shell;

import com.fablecode.git.SideBySideDiff;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.ArrayDeque;
import java.util.Collections;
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
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * 并排 diff 行视图：左侧基准分支、右侧目标分支，同一行对齐显示。
 *
 * <p>与 {@link DiffLinesView} 一样按固定行高虚拟化，只保留视口附近的行。</p>
 */
final class SideBySideDiffView extends Pane {

    static final double ROW_HEIGHT = DiffLinesView.ROW_HEIGHT;
    private static final int OVERSCAN = 4;
    private static final int MAX_PINNED_ROWS = 500;
    private static final int MAX_POOL = 160;
    private static final int MIN_DIGITS = 3;
    private static final double NUMBER_CHAR_WIDTH = 8.0;
    private static final double NUMBER_GAP = 8;
    private static final double DIVIDER_WIDTH = 1;
    private static final double SIDE_PADDING = 12;

    private final FScrollPane scroll;
    private final TreeMap<Integer, Row> rows = new TreeMap<>();
    private final Deque<Row> pool = new ArrayDeque<>();
    private final TreeSet<Integer> pinnedRows = new TreeSet<>();
    private final FTextSelection selection;
    private final Text measureText = new Text();

    private List<SideBySideDiff.Row> model = List.of();
    private List<String> leftTexts = List.of();
    private List<String> rightTexts = List.of();
    private int[] leftCandidates = new int[0];
    private int[] rightCandidates = new int[0];
    private int digits = MIN_DIGITS;
    private double gutter = MIN_DIGITS * NUMBER_CHAR_WIDTH + NUMBER_GAP;
    private double leftWidest = 0;
    private double rightWidest = 0;
    private Font measuredFont;
    private boolean measured;
    private List<SideBySideDiff.InlineDiff> inlineDiffs = List.of();
    private List<Integer> changeStarts = List.of();
    private int changeCursor = -1;
    private int highlightedRow = -1;
    private Runnable onNavigationChanged = () -> { };

    SideBySideDiffView(FScrollPane scroll) {
        this.scroll = scroll;
        getStyleClass().add("fx-sbs-lines");
        setCursor(Cursor.TEXT);
        selection = FTextSelection.install(this)
                .autoScroll(scroll)
                .copyLabel(I18n.get(I18nKeys.CONVERSATION_SELECTION_COPY));
        measureText.getStyleClass().addAll("fx-diff-measure", FTextSelection.IGNORE_CLASS);
        measureText.setManaged(false);
        measureText.setVisible(false);
        getChildren().add(measureText);
        scroll.vvalueProperty().addListener((observable, oldValue, newValue) -> requestLayout());
        scroll.viewportBoundsProperty().addListener((observable, oldValue, newValue) -> requestLayout());
    }

    void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
        selection.keyMatcher(matcher);
    }

    void setRows(List<SideBySideDiff.Row> value) {
        model = value == null ? List.of() : value;
        leftTexts = model.stream()
                .map(row -> row.left() == null ? "" : row.left().text())
                .toList();
        rightTexts = model.stream()
                .map(row -> row.right() == null ? "" : row.right().text())
                .toList();
        leftCandidates = LineWidths.widestIndices(leftTexts);
        rightCandidates = LineWidths.widestIndices(rightTexts);
        int max = 0;
        for (SideBySideDiff.Row row : model) {
            if (row.left() != null) {
                max = Math.max(max, row.left().oldLine());
            }
            if (row.right() != null) {
                max = Math.max(max, row.right().newLine());
            }
        }
        digits = Math.max(MIN_DIGITS, String.valueOf(Math.max(1, max)).length());
        gutter = digits * NUMBER_CHAR_WIDTH + NUMBER_GAP;
        measured = false;
        measuredFont = null;
        leftWidest = 0;
        rightWidest = 0;
        selection.clear();
        pinnedRows.clear();
        clearRows();
        List<SideBySideDiff.InlineDiff> diffs = new ArrayList<>(model.size());
        for (SideBySideDiff.Row row : model) {
            if (row.kind() == SideBySideDiff.Kind.CHANGE
                    && row.left() != null && row.right() != null) {
                diffs.add(SideBySideDiff.inlineDiff(row.left().text(), row.right().text()));
            } else {
                diffs.add(null);
            }
        }
        inlineDiffs = Collections.unmodifiableList(diffs);
        changeStarts = SideBySideDiff.changeStarts(model);
        changeCursor = -1;
        highlightedRow = -1;
        requestLayout();
        scroll.requestLayout();
        onNavigationChanged.run();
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
     * @param rowIndex 行下标（0 起）
     */
    void scrollToRow(int rowIndex) {
        Insets insets = getInsets();
        double contentHeight = insets.getTop() + insets.getBottom() + model.size() * ROW_HEIGHT;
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
     * @param rowIndex 行下标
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

    int totalRowCount() {
        return model.size();
    }

    int renderedRowCount() {
        return rows.size();
    }

    int firstRenderedRow() {
        return rows.isEmpty() ? 0 : rows.firstKey() + 1;
    }

    int lastRenderedRow() {
        return rows.isEmpty() ? 0 : rows.lastKey() + 1;
    }

    FTextSelection textSelection() {
        return selection;
    }

    @Override
    protected double computePrefHeight(double width) {
        Insets insets = getInsets();
        return insets.getTop() + insets.getBottom() + model.size() * ROW_HEIGHT;
    }

    @Override
    protected double computePrefWidth(double height) {
        measureContentWidth();
        Insets insets = getInsets();
        double natural = gutter * 2 + leftWidest + rightWidest + SIDE_PADDING * 2 + DIVIDER_WIDTH;
        double content = insets.getLeft() + insets.getRight() + natural;
        return Math.max(content, viewportWidth());
    }

    @Override
    protected void layoutChildren() {
        Insets insets = getInsets();
        selection.bandRows(ROW_HEIGHT, 0);
        double viewportHeight = scroll.getViewportBounds().getHeight();
        double totalHeight = insets.getTop() + insets.getBottom() + model.size() * ROW_HEIGHT;
        double offset = scroll.getVvalue() * Math.max(0, totalHeight - viewportHeight);
        int first = Math.max(0,
                (int) Math.floor((offset - insets.getTop()) / ROW_HEIGHT) - OVERSCAN);
        first = Math.min(first, model.size());
        int last = Math.min(model.size(),
                (int) Math.ceil((offset + viewportHeight - insets.getTop()) / ROW_HEIGHT) + OVERSCAN);
        last = Math.max(first, last);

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
            syncChildren();
            for (Row row : added) {
                row.box.applyCss();
            }
        }
        double[] columns = columnWidths(width);
        double y = insets.getTop() + first * ROW_HEIGHT;
        for (int index = first; index < last; index++, y += ROW_HEIGHT) {
            Row row = rows.get(index);
            row.box.resizeRelocate(insets.getLeft(), y, width, ROW_HEIGHT);
            row.applyColumns(columns[0], columns[1]);
        }
        for (int index : pinnedRows) {
            if (index >= first && index < last) {
                continue;
            }
            Row row = rows.get(index);
            if (row != null) {
                row.box.resizeRelocate(insets.getLeft(), insets.getTop() + index * ROW_HEIGHT,
                        width, ROW_HEIGHT);
                row.applyColumns(columns[0], columns[1]);
            }
        }
    }

    private double[] columnWidths(double totalWidth) {
        double available = Math.max(0, totalWidth - DIVIDER_WIDTH);
        double naturalLeft = gutter + leftWidest + SIDE_PADDING;
        double naturalRight = gutter + rightWidest + SIDE_PADDING;
        if (naturalLeft + naturalRight <= available) {
            double half = available / 2;
            return new double[] {half, available - half};
        }
        return new double[] {naturalLeft, Math.max(naturalLeft, available - naturalLeft)};
    }

    private Row takeRow(int index) {
        Row row = pool.pollFirst();
        if (row == null) {
            row = new Row();
        }
        row.bind(index);
        return row;
    }

    private void recycle(Row row) {
        if (pool.size() < MAX_POOL) {
            pool.addLast(row);
        }
    }

    private void measureContentWidth() {
        if (model.isEmpty()) {
            leftWidest = 0;
            rightWidest = 0;
            return;
        }
        Font font = measureText.getFont();
        if (font == null) {
            return;
        }
        if (measured && font.equals(measuredFont)) {
            return;
        }
        measured = true;
        measuredFont = font;
        leftWidest = LineWidths.widestPixels(leftTexts, leftCandidates, font);
        rightWidest = LineWidths.widestPixels(rightTexts, rightCandidates, font);
    }

    private double viewportWidth() {
        double viewport = scroll.getViewportBounds().getWidth();
        return viewport > 0 ? viewport : scroll.getWidth();
    }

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

    private void clearRows() {
        for (Row row : rows.values()) {
            getChildren().remove(row.box);
            recycle(row);
        }
        rows.clear();
    }

    private void syncChildren() {
        List<Node> all = new ArrayList<>(rows.size() + 1);
        for (Row row : rows.values()) {
            all.add(row.box);
        }
        all.add(measureText);
        getChildren().setAll(all);
    }

    private final class Row {
        private int rowIndex = -1;
        private final HBox box = new HBox();
        private final HBox leftPane = new HBox();
        private final HBox rightPane = new HBox();
        private final Region divider = new Region();
        private final Text leftNum = new Text();
        private final Text rightNum = new Text();
        private final TextFlow leftBody = new TextFlow();
        private final TextFlow rightBody = new TextFlow();
        private final Text centerText = new Text();
        private final StackPane leftNumCell = cell(leftNum);
        private final StackPane rightNumCell = cell(rightNum);
        private final List<String> sideClasses = new ArrayList<>();

        Row() {
            leftPane.setAlignment(Pos.CENTER_LEFT);
            rightPane.setAlignment(Pos.CENTER_LEFT);
            divider.getStyleClass().add("fx-sbs-divider");
            divider.setMinWidth(DIVIDER_WIDTH);
            divider.setPrefWidth(DIVIDER_WIDTH);
            divider.setMaxWidth(DIVIDER_WIDTH);
            leftNumCell.getStyleClass().add(FTextSelection.IGNORE_CLASS);
            rightNumCell.getStyleClass().add(FTextSelection.IGNORE_CLASS);
            leftNumCell.setCursor(Cursor.DEFAULT);
            rightNumCell.setCursor(Cursor.DEFAULT);
            leftBody.getStyleClass().add("fx-sbs-text-flow");
            rightBody.getStyleClass().add("fx-sbs-text-flow");
            leftBody.setMinWidth(Region.USE_PREF_SIZE);
            leftBody.setMaxWidth(Region.USE_PREF_SIZE);
            rightBody.setMinWidth(Region.USE_PREF_SIZE);
            rightBody.setMaxWidth(Region.USE_PREF_SIZE);
            centerText.getStyleClass().add("fx-diff-text");
            box.getStyleClass().add("fx-sbs-row");
            box.setAlignment(Pos.CENTER_LEFT);
            box.setMinHeight(ROW_HEIGHT);
            box.setPrefHeight(ROW_HEIGHT);
            box.setMaxHeight(ROW_HEIGHT);
            applyGutter();
        }

        private void bind(int index) {
            rowIndex = index;
            if (highlightedRow == index) {
                if (!box.getStyleClass().contains("fx-search-hit")) {
                    box.getStyleClass().add("fx-search-hit");
                }
            } else {
                box.getStyleClass().remove("fx-search-hit");
            }
            SideBySideDiff.Row row = model.get(index);
            boolean split = row.kind() != SideBySideDiff.Kind.HUNK
                    && row.kind() != SideBySideDiff.Kind.NOTE;
            if (!split) {
                box.getChildren().setAll(centerText);
                box.getStyleClass().removeAll("fx-diff-line-hunk", "fx-diff-line-note");
                box.getStyleClass().add(row.kind() == SideBySideDiff.Kind.HUNK
                        ? "fx-diff-line-hunk" : "fx-diff-line-note");
                centerText.setText(row.left() == null ? "" : row.left().text());
                return;
            }
            box.getStyleClass().removeAll("fx-diff-line-hunk", "fx-diff-line-note");
            box.getChildren().setAll(leftPane, divider, rightPane);
            leftPane.getChildren().setAll(leftNumCell, leftBody);
            rightPane.getChildren().setAll(rightNumCell, rightBody);
            String lText = row.left() == null ? "" : row.left().text();
            String rText = row.right() == null ? "" : row.right().text();
            leftNum.setText(row.left() == null || row.left().oldLine() <= 0
                    ? "" : String.valueOf(row.left().oldLine()));
            rightNum.setText(row.right() == null || row.right().newLine() <= 0
                    ? "" : String.valueOf(row.right().newLine()));
            SideBySideDiff.InlineDiff inline = row.kind() == SideBySideDiff.Kind.CHANGE
                    && index < inlineDiffs.size() ? inlineDiffs.get(index) : null;
            setBody(leftBody, lText, inline == null ? null : inline.left(), "fx-sbs-inline-del");
            setBody(rightBody, rText, inline == null ? null : inline.right(), "fx-sbs-inline-add");
            applySideClass(leftPane, leftClass(row.kind()));
            applySideClass(rightPane, rightClass(row.kind()));
            applyGutter();
        }

        private void setBody(TextFlow flow, String text,
                             List<SideBySideDiff.Segment> segments, String changedClass) {
            flow.getChildren().clear();
            if (segments == null) {
                flow.getChildren().add(span(text.isEmpty() ? " " : text, false, changedClass));
                return;
            }
            if (segments.isEmpty()) {
                flow.getChildren().add(span(" ", false, changedClass));
                return;
            }
            for (SideBySideDiff.Segment segment : segments) {
                flow.getChildren().add(span(segment.text(), segment.changed(), changedClass));
            }
        }

        private Text span(String text, boolean changed, String changedClass) {
            Text span = new Text(text);
            span.getStyleClass().add("fx-diff-text");
            if (changed) {
                span.getStyleClass().add(changedClass);
            }
            return span;
        }

        private void applySideClass(HBox pane, String styleClass) {
            if (!styleClass.isEmpty() && !pane.getStyleClass().contains(styleClass)) {
                pane.getStyleClass().add(styleClass);
            }
            List<String> remove = new ArrayList<>();
            for (String existing : pane.getStyleClass()) {
                if (existing.startsWith("fx-sbs-side-") && !existing.equals(styleClass)) {
                    remove.add(existing);
                }
            }
            pane.getStyleClass().removeAll(remove);
        }

        private void applyGutter() {
            if (leftNumCell.getMinWidth() == gutter && leftNumCell.getPrefWidth() == gutter) {
                return;
            }
            leftNumCell.setMinWidth(gutter);
            leftNumCell.setPrefWidth(gutter);
            leftNumCell.setMaxWidth(gutter);
            rightNumCell.setMinWidth(gutter);
            rightNumCell.setPrefWidth(gutter);
            rightNumCell.setMaxWidth(gutter);
        }

        private void applyColumns(double leftWidth, double rightWidth) {
            if (box.getChildren().size() < 3) {
                return;
            }
            leftPane.setMinWidth(leftWidth);
            leftPane.setPrefWidth(leftWidth);
            leftPane.setMaxWidth(leftWidth);
            rightPane.setMinWidth(rightWidth);
            rightPane.setPrefWidth(rightWidth);
            rightPane.setMaxWidth(rightWidth);
        }

        private StackPane cell(Text text) {
            text.getStyleClass().add("fx-diff-number");
            StackPane cell = new StackPane(text);
            cell.setAlignment(Pos.CENTER_RIGHT);
            cell.setPadding(new Insets(0, NUMBER_GAP, 0, 0));
            return cell;
        }
    }

    private static String leftClass(SideBySideDiff.Kind kind) {
        return switch (kind) {
            case CHANGE, REMOVE -> "fx-sbs-side-del";
            case ADD -> "fx-sbs-side-empty";
            default -> "fx-sbs-side-context";
        };
    }

    private static String rightClass(SideBySideDiff.Kind kind) {
        return switch (kind) {
            case CHANGE, ADD -> "fx-sbs-side-add";
            case REMOVE -> "fx-sbs-side-empty";
            default -> "fx-sbs-side-context";
        };
    }
}