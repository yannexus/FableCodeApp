package com.fablecode.fx.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;

/**
 * 系统提示行：一个小标记 + 一行说明，{@code warn} 变体整行转警示色。
 *
 * <p>
 * 用在「已自动重试」「上下文已压缩」「当前为只读模式」这类不打断阅读的系统消息上。
 * 默认标记是文字 {@code i} / {@code !}（框架不内置图标集），需要图标时用 {@link #icon(Node)} 换。
 * </p>
 *
 * @see FCallout 需要带底色 / 动作区的提示时用它
 */
public class FSystemNote extends HBox {

  /** 标记。 */
  private final Label mark = new Label("i");

  /** 文本。 */
  private final Label text = new Label();

  /** 是否警示态。 */
  private boolean warn;

  /**
   * 构造。
   *
   * @param message 文本
   * @param warn    true 表示警示态
   */
  public FSystemNote(String message, boolean warn) {
    getStyleClass().add("f-system-note");
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(7);

    mark.getStyleClass().add("f-system-note-mark");
    mark.setText(warn ? "!" : "i");

    text.setText(message == null ? "" : message);
    text.getStyleClass().add("f-system-note-text");
    text.setWrapText(false);

    getChildren().addAll(mark, text);
    setWarn(warn);
  }

  /**
   * 普通提示。
   *
   * @param message 文本
   * @return 提示行
   */
  public static FSystemNote info(String message) {
    return new FSystemNote(message, false);
  }

  /**
   * 警示提示。
   *
   * @param message 文本
   * @return 提示行
   */
  public static FSystemNote warn(String message) {
    return new FSystemNote(message, true);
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
   * 设置警示态。
   *
   * @param value true 表示警示
   * @return this
   */
  public FSystemNote setWarn(boolean value) {
    warn = value;
    getStyleClass().remove("f-system-note-warn");
    if (value) {
      getStyleClass().add("f-system-note-warn");
    }
    mark.setText(value ? "!" : "i");
    return this;
  }

  /**
   * 是否警示态。
   *
   * @return true 表示警示
   */
  public boolean isWarn() {
    return warn;
  }

  /**
   * 换标记节点（默认是文字 i / !）。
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
