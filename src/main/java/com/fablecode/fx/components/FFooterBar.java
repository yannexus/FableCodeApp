package com.fablecode.fx.components;

import javafx.beans.property.StringProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

/**
 * 底部操作条：左侧提示文本 + 右侧按钮组。
 *
 * <p>
 * 只负责「一行怎么排」，**不负责粘底** —— 放在 {@code BorderPane.bottom} 还是
 * 设置页内容的末尾由调用方决定。提示文本可切换普通 / 警示两种色调，
 * 用来表达「有未保存修改」这类状态，但组件本身不认识「保存」。
 * </p>
 *
 * <pre>{@code
 * FFooterBar footer = new FFooterBar();
 * footer.setHint("有未保存的修改", FFooterBar.HintTone.WARNING);
 * footer.addAction(FButton.of("取消", FButton.Variant.QUIET));
 * footer.addAction(FButton.of("保存", FButton.Variant.PRIMARY));
 * }</pre>
 */
public class FFooterBar extends HBox {

  /**
   * 提示文本色调。
   */
  public enum HintTone {
    /** 普通说明：次要文字色。 */
    SECONDARY(""),
    /** 警示：未保存 / 需要处理。 */
    WARNING("warning");

    /** 样式类后缀（空串表示用基类）。 */
    private final String suffix;

    HintTone(String suffix) {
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

  /** 左侧提示文本。 */
  private final Label hint = new Label();

  /** 右侧按钮组。 */
  private final HBox actions = new HBox(8);

  /** 当前提示色调。 */
  private HintTone hintTone = HintTone.SECONDARY;

  /**
   * 构造。
   */
  public FFooterBar() {
    getStyleClass().add("f-footer-bar");
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(10);

    hint.getStyleClass().add("f-footer-bar-hint");
    hint.setMinWidth(0);
    hint.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(hint, Priority.ALWAYS);

    actions.getStyleClass().add("f-footer-bar-actions");
    actions.setAlignment(Pos.CENTER_RIGHT);

    getChildren().addAll(hint, actions);
  }

  /**
   * 设置提示文本。
   *
   * @param text 文本（null 视为空串）
   */
  public void setHint(String text) {
    hint.setText(text == null ? "" : text);
  }

  /**
   * 一次设置提示文本与色调。
   *
   * @param text 文本（null 视为空串）
   * @param tone 色调
   */
  public void setHint(String text, HintTone tone) {
    setHint(text);
    setHintTone(tone);
  }

  /**
   * 提示文本。
   *
   * @return 文本
   */
  public String hint() {
    return hint.getText();
  }

  /**
   * 提示文本属性。
   *
   * @return 属性
   */
  public StringProperty hintProperty() {
    return hint.textProperty();
  }

  /**
   * 设置提示色调。
   *
   * @param tone 色调
   */
  public void setHintTone(HintTone tone) {
    hint.getStyleClass().remove("f-footer-bar-hint-" + hintTone.suffix());
    hintTone = tone == null ? HintTone.SECONDARY : tone;
    if (!hintTone.suffix().isEmpty()) {
      hint.getStyleClass().add("f-footer-bar-hint-" + hintTone.suffix());
    }
  }

  /**
   * 当前提示色调。
   *
   * @return 色调
   */
  public HintTone hintTone() {
    return hintTone;
  }

  /**
   * 右侧按钮组。
   *
   * @return 容器
   */
  public HBox actions() {
    return actions;
  }

  /**
   * 往右侧加节点。
   *
   * @param nodes 节点
   * @return this
   */
  public FFooterBar addAction(Node... nodes) {
    actions.getChildren().addAll(nodes);
    return this;
  }
}
