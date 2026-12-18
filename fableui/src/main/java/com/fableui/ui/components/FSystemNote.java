package com.fableui.ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * 系统提示行：一个小标记 + 一行说明，支持 info / warn / error 三档语义色。
 *
 * <p>
 * 用在「已自动重试」「上下文已压缩」「当前为只读模式」这类不打断阅读的系统消息上。
 * 默认标记是文字 {@code i} / {@code !} / {@code ×}（框架不内置图标集），需要图标时用 {@link #icon(Node)} 换。
 * </p>
 */
public class FSystemNote extends HBox {

  /** 语义级别：只影响颜色与标记，不改变「一行事实」的形态。 */
  public enum Level {
    /** 信息：中性色，标记 i。 */
    INFO("i"),
    /** 警告：警告色，标记 !。 */
    WARN("!"),
    /** 错误：危险色，标记 ×。 */
    ERROR("\u00d7");

    /** 默认文字标记。 */
    private final String mark;

    Level(String mark) {
      this.mark = mark;
    }
  }

  /** 标记。 */
  private final Label mark = new Label("i");

  /** 文本。 */
  private final Label text = new Label();

  /** 当前语义级别。 */
  private Level level = Level.INFO;

  /**
   * 构造。
   *
   * @param message 文本
   * @param warn    true 表示警示态
   */
  public FSystemNote(String message, boolean warn) {
    this(message, warn ? Level.WARN : Level.INFO);
  }

  /**
   * 构造。
   *
   * @param message 文本
   * @param level   语义级别（null 按 info）
   */
  public FSystemNote(String message, Level level) {
    getStyleClass().add("f-system-note");
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(7);

    mark.getStyleClass().add("f-system-note-mark");
    mark.getStyleClass().add(FTextSelection.IGNORE_CLASS);

    text.setText(message == null ? "" : message);
    text.getStyleClass().add("f-system-note-text");
    // 行内系统提示（尤其附件/操作错误）包含完整路径或原因，必须允许换行展示全文，
    // 不能单行省略；配合 Hgrow + maxWidth，让 Label 拿到可用宽度后自动折行。
    text.setWrapText(true);
    text.setMinWidth(0);
    text.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(text, Priority.ALWAYS);

    setMinWidth(0);
    setMaxWidth(Double.MAX_VALUE);
    setFillHeight(true);
    getChildren().addAll(mark, text);
    setLevel(level);
  }

  /**
   * 普通提示。
   *
   * @param message 文本
   * @return 提示行
   */
  public static FSystemNote info(String message) {
    return new FSystemNote(message, Level.INFO);
  }

  /**
   * 警示提示。
   *
   * @param message 文本
   * @return 提示行
   */
  public static FSystemNote warn(String message) {
    return new FSystemNote(message, Level.WARN);
  }

  /**
   * 错误提示：危险色，用于需要用户知晓的失败事实。
   *
   * @param message 文本
   * @return 提示行
   */
  public static FSystemNote error(String message) {
    return new FSystemNote(message, Level.ERROR);
  }

  /**
   * 设置文本。
   *
   * @param message 文本
   * @return this
   */
  public FSystemNote text(String message) {
    text.setText(message == null ? "" : message);
    return this;
  }

  /**
   * 当前文本。
   *
   * @return 文本
   */
  public String text() {
    return text.getText();
  }

  /**
   * 设置语义级别。
   *
   * @param value 级别（null 按 info）
   * @return this
   */
  public FSystemNote setLevel(Level value) {
    level = value == null ? Level.INFO : value;
    getStyleClass().removeAll("f-system-note-warn", "f-system-note-error");
    switch (level) {
      case WARN -> getStyleClass().add("f-system-note-warn");
      case ERROR -> getStyleClass().add("f-system-note-error");
      case INFO -> {
        // info 是基础样式，不挂额外类。
      }
    }
    mark.setText(level.mark);
    return this;
  }

  /**
   * 当前语义级别。
   *
   * @return 级别
   */
  public Level level() {
    return level;
  }

  /**
   * 设置警示态（兼容旧调用）。
   *
   * @param value true 表示警示；false 回到 info
   * @return this
   */
  public FSystemNote setWarn(boolean value) {
    return setLevel(value ? Level.WARN : Level.INFO);
  }

  /**
   * 是否警示态。
   *
   * @return true 表示警示
   */
  public boolean isWarn() {
    return level == Level.WARN;
  }

  /**
   * 换标记节点（默认是文字 i / ! / ×）。
   *
   * @param icon 节点（null 表示恢复文字标记）
   * @return this
   */
  public FSystemNote icon(Node icon) {
    if (icon == null) {
      getChildren().set(0, mark);
    } else {
      HBox iconBox = new HBox(icon);
      iconBox.getStyleClass().add("f-system-note-icon");
      iconBox.setAlignment(Pos.CENTER);
      getChildren().set(0, iconBox);
    }
    return this;
  }
}
