package com.fablecode.ui.components;

import javafx.scene.control.Label;

/**
 * 字段壳里的提示行（包内共用，不对外）。
 *
 * <p>
 * 一行只显示一条消息：`hint` 是常态说明，`success` / `error` 是校验结果。
 * 不做校验，也不排队——同时来两条时后者覆盖前者，优先级由调用方决定。
 * </p>
 */
final class FieldMessageLine extends Label {

  /** 消息级别。 */
  enum Level {

    /** 常态说明。 */
    HINT("f-field-message-hint"),

    /** 校验通过。 */
    SUCCESS("f-field-message-success"),

    /** 校验失败。 */
    ERROR("f-field-message-error");

    /** 对应的 CSS class。 */
    private final String styleClass;

    /**
     * 构造。
     *
     * @param styleClass CSS class
     */
    Level(String styleClass) {
      this.styleClass = styleClass;
    }

    /**
     * 取 CSS class。
     *
     * @return class 名
     */
    String styleClass() {
      return styleClass;
    }
  }

  /** 三个级别对应的 class（切换时先全部摘掉）。 */
  private static final String[] ALL_LEVEL_CLASSES = {
      Level.HINT.styleClass(), Level.SUCCESS.styleClass(), Level.ERROR.styleClass()
  };

  /** 当前级别（无消息时为 null）。 */
  private Level level;

  /**
   * 构造空消息行（默认隐藏且不占位）。
   */
  FieldMessageLine() {
    getStyleClass().add("f-field-message");
    setWrapText(true);
    setMaxWidth(Double.MAX_VALUE);
    setManaged(false);
    setVisible(false);
  }

  /**
   * 显示一条消息。
   *
   * @param value   级别
   * @param message 文案（空白视为清除）
   */
  void show(Level value, String message) {
    if (message == null || message.isBlank()) {
      clear();
      return;
    }
    this.level = value;
    setText(message);
    getStyleClass().removeAll(ALL_LEVEL_CLASSES);
    getStyleClass().add(value.styleClass());
    setManaged(true);
    setVisible(true);
  }

  /**
   * 清除消息（同时不占位）。
   */
  void clear() {
    level = null;
    setText("");
    getStyleClass().removeAll(ALL_LEVEL_CLASSES);
    setManaged(false);
    setVisible(false);
  }

  /**
   * 当前级别。
   *
   * @return 级别；无消息时为 null
   */
  Level level() {
    return level;
  }
}
