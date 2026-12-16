package com.fablecode.terminal.vt;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * 终端屏幕缓冲区（主屏 / 备用屏各一份）。
 */
final class VtScreenBuffer {

  private final int maxScrollback;
  private final boolean recordScrollback;
  private final ArrayDeque<VtCell[]> scrollback = new ArrayDeque<>();

  int cols;
  int rows;
  VtCell[][] lines;

  VtScreenBuffer(int cols, int rows, int maxScrollback, boolean recordScrollback) {
    this.cols = Math.max(1, cols);
    this.rows = Math.max(1, rows);
    this.maxScrollback = Math.max(0, maxScrollback);
    this.recordScrollback = recordScrollback;
    this.lines = newBlankLines(this.cols, this.rows, TerminalAttributes.DEFAULT.eraseDefaults());
  }

  VtCell cell(int row, int col) {
    if (row < 0 || row >= rows || col < 0 || col >= cols) {
      return VtCell.EMPTY;
    }
    return lines[row][col];
  }

  void set(int row, int col, VtCell cell) {
    if (row < 0 || row >= rows || col < 0 || col >= cols) {
      return;
    }
    lines[row][col] = cell == null ? VtCell.EMPTY : cell;
  }

  void clear(TerminalAttributes eraseAttrs) {
    for (int r = 0; r < rows; r++) {
      lines[r] = blankRow(cols, eraseAttrs);
    }
  }

  void clearScrollback() {
    scrollback.clear();
  }

  int scrollbackSize() {
    return scrollback.size();
  }

  List<VtCell[]> scrollbackRows() {
    List<VtCell[]> copy = new ArrayList<>(scrollback.size());
    for (VtCell[] line : scrollback) {
      copy.add(line.clone());
    }
    return copy;
  }

  /** 按索引（0 = 最旧）取一行滚回历史的副本；越界返回 null。 */
  VtCell[] scrollbackRow(int index) {
    if (index < 0 || index >= scrollback.size()) {
      return null;
    }
    int i = 0;
    for (VtCell[] line : scrollback) {
      if (i++ == index) {
        return line.clone();
      }
    }
    return null;
  }

  /**
   * 区域向上滚动（内容上移，底部补空行）。
   *
   * @param top         区域顶行（含）
   * @param bottom      区域底行（含）
   * @param count       滚动行数
   * @param eraseAttrs  新空行使用的属性（保留背景）
   */
  void scrollUp(int top, int bottom, int count, TerminalAttributes eraseAttrs) {
    if (top < 0) {
      top = 0;
    }
    if (bottom >= rows) {
      bottom = rows - 1;
    }
    if (top > bottom || count <= 0) {
      return;
    }
    int regionHeight = bottom - top + 1;
    count = Math.min(count, regionHeight);
    boolean wholeScreen = top == 0 && bottom == rows - 1;
    for (int i = 0; i < count; i++) {
      VtCell[] removed = lines[top];
      if (recordScrollback && wholeScreen && maxScrollback > 0) {
        scrollback.addLast(removed.clone());
        while (scrollback.size() > maxScrollback) {
          scrollback.removeFirst();
        }
      }
      for (int r = top; r < bottom; r++) {
        lines[r] = lines[r + 1];
      }
      lines[bottom] = blankRow(cols, eraseAttrs);
    }
  }

  /**
   * 区域向下滚动（内容下移，顶部补空行）。
   */
  void scrollDown(int top, int bottom, int count, TerminalAttributes eraseAttrs) {
    if (top < 0) {
      top = 0;
    }
    if (bottom >= rows) {
      bottom = rows - 1;
    }
    if (top > bottom || count <= 0) {
      return;
    }
    int regionHeight = bottom - top + 1;
    count = Math.min(count, regionHeight);
    for (int i = 0; i < count; i++) {
      for (int r = bottom; r > top; r--) {
        lines[r] = lines[r - 1];
      }
      lines[top] = blankRow(cols, eraseAttrs);
    }
  }

  /**
   * 调整缓冲区尺寸，尽量保留左上角内容。
   */
  void resize(int newCols, int newRows, TerminalAttributes eraseAttrs) {
    newCols = Math.max(1, newCols);
    newRows = Math.max(1, newRows);
    if (newCols == cols && newRows == rows) {
      return;
    }
    VtCell[][] resized = newBlankLines(newCols, newRows, eraseAttrs);
    int copyRows = Math.min(rows, newRows);
    for (int r = 0; r < copyRows; r++) {
      resized[r] = adjustRow(lines[r], newCols, eraseAttrs);
    }
    lines = resized;
    // 滚回历史行同步到新列宽，避免渲染层越界
    if (!scrollback.isEmpty()) {
      ArrayDeque<VtCell[]> adjusted = new ArrayDeque<>(scrollback.size());
      for (VtCell[] line : scrollback) {
        adjusted.addLast(adjustRow(line, newCols, eraseAttrs));
      }
      scrollback.clear();
      scrollback.addAll(adjusted);
    }
    cols = newCols;
    rows = newRows;
  }

  private static VtCell[][] newBlankLines(int cols, int rows, TerminalAttributes eraseAttrs) {
    VtCell[][] result = new VtCell[rows][];
    for (int r = 0; r < rows; r++) {
      result[r] = blankRow(cols, eraseAttrs);
    }
    return result;
  }

  private static VtCell[] blankRow(int cols, TerminalAttributes eraseAttrs) {
    VtCell blank = VtCell.blank(eraseAttrs);
    VtCell[] row = new VtCell[cols];
    for (int c = 0; c < cols; c++) {
      row[c] = blank;
    }
    return row;
  }

  private static VtCell[] adjustRow(VtCell[] source, int newCols, TerminalAttributes eraseAttrs) {
    VtCell[] row = blankRow(newCols, eraseAttrs);
    int copy = Math.min(source.length, newCols);
    System.arraycopy(source, 0, row, 0, copy);
    // 截断在宽字符中间时丢掉残片
    if (copy > 0 && row[copy - 1].width() == 0) {
      row[copy - 1] = VtCell.blank(eraseAttrs);
      if (copy >= 2 && row[copy - 2].width() == 2) {
        row[copy - 2] = VtCell.blank(eraseAttrs);
      }
    } else if (copy > 0 && row[copy - 1].width() == 2) {
      row[copy - 1] = VtCell.blank(eraseAttrs);
    }
    return row;
  }

  /** 可见行文本（含续格跳过、按列宽补齐尾部空格）。 */
  String rowText(int row) {
    if (row < 0 || row >= rows) {
      return "";
    }
    StringBuilder sb = new StringBuilder(cols);
    int visual = 0;
    for (int c = 0; c < cols; c++) {
      VtCell cell = lines[row][c];
      if (cell.width() == 0) {
        continue;
      }
      sb.append(cell.text());
      visual += cell.width();
    }
    while (visual < cols) {
      sb.append(' ');
      visual++;
    }
    return sb.toString();
  }
}