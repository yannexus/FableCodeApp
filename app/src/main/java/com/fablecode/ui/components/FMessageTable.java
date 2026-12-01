package com.fablecode.ui.components;

import com.fableui.ui.components.FScrollPane;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.TextFlow;

/**
 * 消息正文里的 GFM 管道表格。
 *
 * <p>
 * 只负责「表格数据 → 网格」的排版，不认识 Markdown：表头 / 数据行 / 对齐方式由
 * {@code MarkdownRenderer} 从 {@code MarkdownBlock.Table} 转换后传进来。单元格用
 * {@link TextFlow} + {@link Text} 承载，既能自动换行，也能进入会话的统一选区
 * （{@link com.fableui.ui.components.FTextSelection}）。
 * </p>
 *
 * <p>
 * 列宽策略：列数 ≤ {@value #SCROLL_COLUMN_THRESHOLD} 时按每列最长内容加权、铺满正文宽；
 * 超过时表格内部横向滚动，每列固定在 {@value #SCROLL_COLUMN_MIN}–{@value #SCROLL_COLUMN_MAX}px，
 * 不把正文撑破。列宽在首次构造时锁定，流式追加行不会让表格左右抖动。
 * </p>
 *
 * <pre>{@code
 * FMessageTable table = new FMessageTable(header, rows, alignments);
 * }</pre>
 */
public class FMessageTable extends VBox {

  /** 超过该列数后改为表格内横向滚动。 */
  private static final int SCROLL_COLUMN_THRESHOLD = 6;

  /** 横向滚动模式下每列的最小 / 最大宽度。 */
  private static final double SCROLL_COLUMN_MIN = 96;
  private static final double SCROLL_COLUMN_MAX = 240;

  /** 每列内容宽度的估算系数（13px 正文字符宽约 7.2px）与左右内边距。 */
  private static final double CHAR_WIDTH = 7.2;
  private static final double CELL_PADDING = 20;

  /** 网格。 */
  private final GridPane grid = new GridPane();

  /** 表头单元格。 */
  private final List<Cell> headerCells = new ArrayList<>();

  /** 数据行单元格。 */
  private final List<List<Cell>> bodyCells = new ArrayList<>();

  /** 列数。 */
  private final int columns;

  /** 是否使用横向滚动模式。 */
  private final boolean scrollMode;
  /**
   * 一个单元格：StackPane 负责底色 / 边框 / 内边距与纵向居中，TextFlow 只负责文字排版。
   *
   * <p>GridPane 默认会把子节点纵向拉满整行；TextFlow 的文字永远从顶部开始排，直接把它当单元格时，
   * 同一行里内容少的格子会顶在上沿。这里让 TextFlow 只占自身首选高度，由 StackPane 居中。</p>
   */
  private static final class Cell {

    /** 单元格容器（样式落点）。 */
    private final StackPane box = new StackPane();

    /** 文字流（选区仍然落在它上面）。 */
    private final TextFlow flow = new TextFlow();

    /**
     * 构造。
     *
     * @param header    是否表头
     * @param alignment 文字对齐
     */
    private Cell(boolean header, TextAlignment alignment) {
      box.getStyleClass().add("f-message-table-cell");
      if (header) {
        box.getStyleClass().add("f-message-table-head");
      }
      box.setAlignment(Pos.CENTER);
      // 单元格整块可拖选：padding 区域也给出 TEXT 光标，而不是只有文字墨迹上才变。
      box.setCursor(Cursor.TEXT);
      flow.getStyleClass().add("f-message-table-cell-text");
      flow.setMinWidth(0);
      flow.setMaxWidth(Double.MAX_VALUE);
      flow.setMaxHeight(Region.USE_PREF_SIZE);
      flow.setTextAlignment(alignment);
      box.getChildren().add(flow);
      GridPane.setFillWidth(box, true);
      GridPane.setFillHeight(box, true);
      GridPane.setHgrow(box, Priority.ALWAYS);
      GridPane.setValignment(box, VPos.CENTER);
    }

    /**
     * 改文字对齐。
     *
     * @param alignment 对齐
     */
    private void alignment(TextAlignment alignment) {
      flow.setTextAlignment(alignment);
    }
  }

  /**
   * 构造。
   *
   * @param header      表头单元格（每格是行内片段）
   * @param rows        数据行
   * @param alignments  每列对齐；不足时按左对齐
   */
  public FMessageTable(List<List<FMessageBody.Inline>> header,
      List<List<List<FMessageBody.Inline>>> rows, List<TextAlignment> alignments) {
    List<List<FMessageBody.Inline>> safeHeader = header == null ? List.of() : header;
    List<List<List<FMessageBody.Inline>>> safeRows = rows == null ? List.of() : rows;
    columns = Math.max(1, safeHeader.size());
    scrollMode = columns > SCROLL_COLUMN_THRESHOLD;

    getStyleClass().add("f-message-table");
    setFillWidth(true);
    setMinWidth(0);
    setMaxWidth(Double.MAX_VALUE);
    // 外框圆角靠裁剪实现：表头底色与横向滚动条都会越过圆角。
    Rectangle clip = new Rectangle();
    clip.setArcWidth(12);
    clip.setArcHeight(12);
    clip.widthProperty().bind(widthProperty());
    clip.heightProperty().bind(heightProperty());
    setClip(clip);

    grid.getStyleClass().add("f-message-table-grid");
    grid.setMinWidth(0);
    grid.setMaxWidth(Double.MAX_VALUE);
    grid.setHgap(0);
    grid.setVgap(0);

    buildColumns(safeHeader, safeRows);
    buildHeader(safeHeader, alignments);
    for (List<List<FMessageBody.Inline>> row : safeRows) {
      addRow(row, alignments);
    }
    refreshLastRowClass();

    if (scrollMode) {
      FScrollPane scroll = FScrollPane.of(grid).horizontalOnly().fitToWidth(false);
      scroll.getStyleClass().add("f-message-table-scroll");
      scroll.setMinWidth(0);
      scroll.setMaxWidth(Double.MAX_VALUE);
      getChildren().add(scroll);
    } else {
      getChildren().add(grid);
    }
  }

  /**
   * 就地更新表格内容（流式尾块）。
   *
   * @param header     表头
   * @param rows       数据行
   * @param alignments 每列对齐
   * @return true 表示已更新；列数变化时返回 false，由调用方重建
   */
  public boolean update(List<List<FMessageBody.Inline>> header,
      List<List<List<FMessageBody.Inline>>> rows, List<TextAlignment> alignments) {
    if (header == null || header.size() != columns) {
      return false;
    }
    List<List<List<FMessageBody.Inline>>> safeRows = rows == null ? List.of() : rows;
    for (List<List<FMessageBody.Inline>> row : safeRows) {
      if (row == null || row.size() != columns) {
        return false;
      }
    }
    for (int column = 0; column < columns; column++) {
      Cell cell = headerCells.get(column);
      cell.alignment(alignmentAt(alignments, column));
      fillFlow(cell.flow, header.get(column), true);
    }
    for (List<Cell> row : bodyCells) {
      for (int column = 0; column < columns; column++) {
        row.get(column).alignment(alignmentAt(alignments, column));
      }
    }
    while (bodyCells.size() > safeRows.size()) {
      removeLastRow();
    }
    while (bodyCells.size() < safeRows.size()) {
      addRow(safeRows.get(bodyCells.size()), alignments);
    }
    for (int row = 0; row < safeRows.size(); row++) {
      fillRow(bodyCells.get(row), safeRows.get(row));
    }
    refreshLastRowClass();
    return true;
  }

  /**
   * 表格纯文本（按行、单元格用 {@code |} 分隔），用于测试与无障碍摘要。
   *
   * @return 纯文本
   */
  public String plainText() {
    StringBuilder out = new StringBuilder();
    appendRowText(out, headerCells);
    for (List<Cell> row : bodyCells) {
      out.append('\n');
      appendRowText(out, row);
    }
    return out.toString();
  }

  /**
   * 是否使用表格内横向滚动。
   *
   * @return true 表示列数超过阈值
   */
  public boolean scrollsHorizontally() {
    return scrollMode;
  }

  /**
   * 建立列约束。
   *
   * @param header     表头
   * @param rows       数据行
   * @param alignments 对齐
   */
  private void buildColumns(List<List<FMessageBody.Inline>> header,
      List<List<List<FMessageBody.Inline>>> rows) {
    int[] weights = columnWeights(header, rows);
    if (scrollMode) {
      double total = 0;
      double[] widths = new double[columns];
      for (int column = 0; column < columns; column++) {
        widths[column] = Math.max(SCROLL_COLUMN_MIN,
            Math.min(SCROLL_COLUMN_MAX, weights[column] * CHAR_WIDTH + CELL_PADDING));
        total += widths[column];
      }
      for (int column = 0; column < columns; column++) {
        ColumnConstraints constraints = new ColumnConstraints(widths[column]);
        constraints.setMinWidth(widths[column]);
        constraints.setPrefWidth(widths[column]);
        constraints.setMaxWidth(widths[column]);
        grid.getColumnConstraints().add(constraints);
      }
      grid.setMinWidth(total);
      grid.setPrefWidth(total);
      grid.setMaxWidth(total);
      return;
    }
    // 压缩模式：按内容权重分配百分比，单列最多 45%，避免一个长路径吃掉整张表。
    double[] shares = new double[columns];
    for (int column = 0; column < columns; column++) {
      shares[column] = Math.max(8, weights[column]);
    }
    for (int pass = 0; pass < 2; pass++) {
      double total = 0;
      for (double share : shares) {
        total += share;
      }
      for (int column = 0; column < columns; column++) {
        shares[column] = Math.min(shares[column], total * 0.45);
      }
    }
    double total = 0;
    for (double share : shares) {
      total += share;
    }
    for (int column = 0; column < columns; column++) {
      ColumnConstraints constraints = new ColumnConstraints();
      constraints.setPercentWidth(shares[column] / total * 100);
      constraints.setFillWidth(true);
      constraints.setHgrow(Priority.ALWAYS);
      grid.getColumnConstraints().add(constraints);
    }
  }

  /**
   * 建立表头行。
   *
   * @param header     表头
   * @param alignments 对齐
   */
  private void buildHeader(List<List<FMessageBody.Inline>> header,
      List<TextAlignment> alignments) {
    for (int column = 0; column < columns; column++) {
      Cell cell = createCell(true, column, alignments);
      headerCells.add(cell);
      grid.add(cell.box, column, 0);
      fillFlow(cell.flow, column < header.size() ? header.get(column) : List.of(), true);
    }
  }

  /**
   * 追加一行数据。
   *
   * @param row        数据
   * @param alignments 对齐
   */
  private void addRow(List<List<FMessageBody.Inline>> row, List<TextAlignment> alignments) {
    List<Cell> cells = new ArrayList<>(columns);
    int gridRow = bodyCells.size() + 1;
    for (int column = 0; column < columns; column++) {
      Cell cell = createCell(false, column, alignments);
      grid.add(cell.box, column, gridRow);
      cells.add(cell);
    }
    bodyCells.add(cells);
    fillRow(cells, row);
  }

  /**
   * 摘掉最后一行。
   */
  private void removeLastRow() {
    List<Cell> row = bodyCells.removeLast();
    grid.getChildren().removeAll(row.stream().map(cell -> cell.box).toList());
  }

  /**
   * 建立单个单元格。
   *
   * @param header     是否表头
   * @param column     列下标
   * @param alignments 对齐
   * @return 单元格
   */
  private Cell createCell(boolean header, int column, List<TextAlignment> alignments) {
    return new Cell(header, alignmentAt(alignments, column));
  }

  /**
   * 填一行单元格。
   *
   * @param flows 单元格
   * @param row   行内片段
   */
  private void fillRow(List<Cell> cells, List<List<FMessageBody.Inline>> row) {
    List<List<FMessageBody.Inline>> safeRow = row == null ? List.of() : row;
    for (int column = 0; column < cells.size(); column++) {
      fillFlow(cells.get(column).flow,
          column < safeRow.size() ? safeRow.get(column) : List.of(), false);
    }
  }

  /**
   * 填充一个单元格；空单元格不插入占位空格，靠 CSS 最小高度撑住行高。
   *
   * @param flow    单元格
   * @param inlines 行内片段
   * @param header  是否表头
   */
  private void fillFlow(TextFlow flow, List<FMessageBody.Inline> inlines, boolean header) {
    flow.getChildren().clear();
    if (inlines == null || inlines.isEmpty()) {
      return;
    }
    for (FMessageBody.Inline inline : inlines) {
      Text text = new Text(inline.text());
      if (header) {
        text.getStyleClass().add("f-message-table-head-text");
        if (inline.code()) {
          text.getStyleClass().add("f-message-table-head-code");
        }
      } else if (inline.code()) {
        text.getStyleClass().add("f-message-inline-code");
      } else if (inline.bold()) {
        text.getStyleClass().add("f-message-strong");
      } else {
        text.getStyleClass().add("f-message-text");
      }
      flow.getChildren().add(text);
    }
  }

  /**
   * 给最后一行挂样式类，去掉最后一行底部分隔线。
   */
  private void refreshLastRowClass() {
    for (List<Cell> row : bodyCells) {
      for (Cell cell : row) {
        cell.box.getStyleClass().remove("f-message-table-row-last");
      }
    }
    if (!bodyCells.isEmpty()) {
      for (Cell cell : bodyCells.getLast()) {
        cell.box.getStyleClass().add("f-message-table-row-last");
      }
    }
  }

  /**
   * 每列最长内容宽度（CJK 按 2 个字符计）。
   *
   * @param header 表头
   * @param rows   数据行
   * @return 每列权重
   */
  private int[] columnWeights(List<List<FMessageBody.Inline>> header,
      List<List<List<FMessageBody.Inline>>> rows) {
    int[] weights = new int[columns];
    for (int column = 0; column < Math.min(columns, header.size()); column++) {
      accumulateWeights(weights, column, header.get(column));
    }
    for (List<List<FMessageBody.Inline>> row : rows) {
      if (row == null) {
        continue;
      }
      for (int column = 0; column < Math.min(columns, row.size()); column++) {
        accumulateWeights(weights, column, row.get(column));
      }
    }
    return weights;
  }

  /**
   * 累计单个单元格宽度。
   *
   * @param weights 权重
   * @param column  列下标
   * @param cell    单元格行内片段
   */
  private void accumulateWeights(int[] weights, int column, List<FMessageBody.Inline> cell) {
    if (cell == null) {
      return;
    }
    int width = 0;
    for (FMessageBody.Inline inline : cell) {
      width += displayWidth(inline.text());
    }
    weights[column] = Math.max(weights[column], width);
  }

  /**
   * 估算文本显示宽度：CJK / 全角按 2，其余按 1。
   *
   * @param text 文本
   * @return 显示宽度
   */
  private static int displayWidth(String text) {
    if (text == null) {
      return 0;
    }
    int width = 0;
    for (int index = 0; index < text.length(); index++) {
      char current = text.charAt(index);
      width += current >= 0x2E80 ? 2 : 1;
    }
    return width;
  }

  /**
   * 取某列对齐，缺省左对齐。
   *
   * @param alignments 对齐列表
   * @param column     列下标
   * @return 对齐
   */
  private static TextAlignment alignmentAt(List<TextAlignment> alignments, int column) {
    if (alignments == null || column >= alignments.size() || alignments.get(column) == null) {
      return TextAlignment.LEFT;
    }
    return alignments.get(column);
  }

  /**
   * 把一行单元格文字拼进输出。
   *
   * @param out   输出
   * @param flows 单元格
   */
  private static void appendRowText(StringBuilder out, List<Cell> cells) {
    for (int column = 0; column < cells.size(); column++) {
      if (column > 0) {
        out.append(" | ");
      }
      for (javafx.scene.Node child : cells.get(column).flow.getChildren()) {
        if (child instanceof Text text) {
          out.append(text.getText());
        }
      }
    }
  }

}
