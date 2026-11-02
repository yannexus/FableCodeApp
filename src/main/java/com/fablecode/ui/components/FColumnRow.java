package com.fablecode.ui.components;

import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * 定宽多列行：日志、构建输出、审计流水这类「每列宽度固定、最后一列吃掉剩余空间」的行。
 *
 * <p>
 * 只负责列宽、对齐与状态色。列定义在构造时一次给全；后续用 {@link #text(int, String)}
 * 改某一格。状态色默认落在第 2 列（日志的 level 列），可用 {@link #statusColumn(int)} 改。
 * </p>
 *
 * <pre>{@code
 * FColumnRow row = new FColumnRow(
 *         FColumnRow.Column.fixed(82, Pos.CENTER_LEFT),
 *         FColumnRow.Column.fixed(44, Pos.CENTER_LEFT),
 *         FColumnRow.Column.grow(Pos.CENTER_LEFT))
 *     .text(0, "10:24:31")
 *     .text(1, "ERROR")
 *     .text(2, "依赖解析失败")
 *     .status(FColumnRow.Status.DANGER);
 * }</pre>
 */
public class FColumnRow extends HBox {

  /** 行高（原型 {@code .log-line}：11.5px × 1.55 + 上下 4 ≈ 22）。 */
  private static final double ROW_HEIGHT = 22;

  /**
   * 行状态：只影响状态列的文字颜色。
   */
  public enum Status {
    /** 正常：成功色。 */
    OK("ok"),
    /** 运行中：警示色。 */
    RUN("run"),
    /** 警告：警示色。 */
    WARN("warn"),
    /** 错误：危险色。 */
    DANGER("danger"),
    /** 弱化：次要文字色。 */
    MUTED("muted");

    /** 样式类后缀。 */
    private final String suffix;

    Status(String suffix) {
      this.suffix = suffix;
    }

    /**
     * 样式类后缀。
     *
     * @return 后缀
     */
    public String suffix() {
      return suffix;
    }
  }

  /**
   * 列定义：固定宽或弹性宽 + 对齐。
   */
  public static final class Column {

    /** 宽度；小于等于 0 表示弹性列。 */
    private final double width;

    /** 对齐。 */
    private final Pos align;

    /**
     * 构造。
     *
     * @param width 宽度（&lt;=0 表示弹性）
     * @param align 对齐
     */
    private Column(double width, Pos align) {
      this.width = width;
      this.align = align == null ? Pos.CENTER_LEFT : align;
    }

    /**
     * 固定宽列。
     *
     * @param width 宽度
     * @param align 对齐
     * @return 列
     */
    public static Column fixed(double width, Pos align) {
      return new Column(width, align);
    }

    /**
     * 弹性列（吃掉剩余宽度）。
     *
     * @param align 对齐
     * @return 列
     */
    public static Column grow(Pos align) {
      return new Column(0, align);
    }

    /**
     * 是否弹性列。
     *
     * @return true 表示弹性
     */
    public boolean growable() {
      return width <= 0;
    }
  }

  /** 单元格。 */
  private final List<Label> cells = new ArrayList<>();

  /** 状态列下标。 */
  private int statusColumn = 1;

  /** 当前状态。 */
  private Status status;

  /**
   * 构造。
   *
   * @param columns 列定义
   */
  public FColumnRow(Column... columns) {
    getStyleClass().add("f-column-row");
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(8);
    setMinHeight(ROW_HEIGHT);
    setPrefHeight(ROW_HEIGHT);
    setMaxHeight(ROW_HEIGHT);

    if (columns != null) {
      for (Column column : columns) {
        Label cell = new Label();
        cell.getStyleClass().add("f-column-cell");
        cell.setAlignment(column.align);
        if (column.growable()) {
          cell.setMaxWidth(Double.MAX_VALUE);
          cell.setMinWidth(0);
          HBox.setHgrow(cell, Priority.ALWAYS);
        } else {
          cell.setMinWidth(column.width);
          cell.setPrefWidth(column.width);
          cell.setMaxWidth(column.width);
        }
        cells.add(cell);
        getChildren().add(cell);
      }
    }
    if (!cells.isEmpty()) {
      cells.get(0).getStyleClass().add("f-column-cell-first");
    }
    if (cells.size() > 1) {
      cells.get(1).getStyleClass().add("f-column-cell-status");
    }
  }

  /**
   * 设置某一格的文本。
   *
   * @param index 下标
   * @param text  文本
   * @return this
   */
  public FColumnRow text(int index, String text) {
    if (index >= 0 && index < cells.size()) {
      cells.get(index).setText(text == null ? "" : text);
    }
    return this;
  }

  /**
   * 取某一格的文本。
   *
   * @param index 下标
   * @return 文本（越界返回空串）
   */
  public String text(int index) {
    return index >= 0 && index < cells.size() ? cells.get(index).getText() : "";
  }

  /**
   * 设置状态列下标（默认 1）。
   *
   * @param index 下标
   * @return this
   */
  public FColumnRow statusColumn(int index) {
    if (cells.isEmpty()) {
      return this;
    }
    cells.get(Math.max(0, Math.min(statusColumn, cells.size() - 1)))
        .getStyleClass()
        .remove("f-column-cell-status");
    statusColumn = Math.max(0, Math.min(index, cells.size() - 1));
    cells.get(statusColumn).getStyleClass().add("f-column-cell-status");
    if (status != null) {
      applyStatus(status);
    }
    return this;
  }

  /**
   * 设置整行状态（落在状态列上）。
   *
   * @param value 状态
   * @return this
   */
  public FColumnRow status(Status value) {
    this.status = value;
    applyStatus(value);
    return this;
  }

  /**
   * 当前状态。
   *
   * @return 状态（可能为 null）
   */
  public Status status() {
    return status;
  }

  /**
   * 全行等宽。
   *
   * @param value true 表示等宽
   * @return this
   */
  public FColumnRow mono(boolean value) {
    for (Label cell : cells) {
      cell.getStyleClass().remove("f-column-cell-mono");
      if (value) {
        cell.getStyleClass().add("f-column-cell-mono");
      }
    }
    return this;
  }

  /**
   * 应用状态样式类。
   *
   * @param value 状态
   */
  private void applyStatus(Status value) {
    if (cells.isEmpty()) {
      return;
    }
    for (Label cell : cells) {
      for (Status candidate : Status.values()) {
        cell.getStyleClass().remove("f-column-cell-" + candidate.suffix());
      }
    }
    if (value != null) {
      cells.get(Math.min(statusColumn, cells.size() - 1))
          .getStyleClass()
          .add("f-column-cell-" + value.suffix());
    }
  }

  /**
   * 取某一格（高级用法：加图标、提示等）。
   *
   * @param index 下标
   * @return 标签（越界返回 null）
   */
  public Label cell(int index) {
    return index >= 0 && index < cells.size() ? cells.get(index) : null;
  }
}
