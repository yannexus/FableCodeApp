package com.fablecode.ui.components;

import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.core.FxStrings;
import com.fableui.ui.layout.FFlex;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * 代码块：语言标签 + 复制按钮 + 可横向滚动的等宽正文。
 *
 * <p>
 * 不做语法高亮（原型里的 {@code tok-*} 不上，见迁移文档 §12.5）；只保证代码不被折行、可横向滚动、
 * 复制后按钮短暂显示「已复制」。正文既可用右上角按钮整块复制，也可并入会话的鼠标框选。
 * </p>
 *
 * <pre>{@code
 * FCodeBlock code = FCodeBlock.of("java", "int x = 1;");
 * }</pre>
 */
public class FCodeBlock extends VBox {

  /** 头部高度（原型 {@code .code-head} 32）。 */
  private static final double HEAD_HEIGHT = 32;

  /** 「已复制」提示持续时间。 */
  private static final Duration COPIED_HINT = Duration.millis(1500);

  /** 语言标签。 */
  private final Label language = new Label();

  /** 正文。 */
  private final Label code = new Label();

  /** 复制按钮。 */
  private final FButton copy =
      FButton.of(FxStrings.get(FxStrings.Keys.COPY), FButton.Variant.BARE).buttonHeight(24);

  /** 复制提示的复位动画。 */
  private final PauseTransition reset = new PauseTransition(COPIED_HINT);

  /**
   * 构造。
   *
   * @param languageText 语言标签（null / 空表示不显示）
   * @param codeText     代码
   */
  public FCodeBlock(String languageText, String codeText) {
    getStyleClass().add("f-code-block");
    setFillWidth(true);

    language.setText(languageText == null ? "" : languageText);
    language.getStyleClass().add("f-code-language");
    language.setVisible(languageText != null && !languageText.isBlank());
    language.setManaged(language.isVisible());

    copy.getStyleClass().add("f-code-copy");
    copy.setOnAction(event -> copyToClipboard());

    reset.setOnFinished(event -> copy.setText(FxStrings.get(FxStrings.Keys.COPY)));

    FFlex head = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    head.add(language, FFlex.spacer(), copy);
    head.getStyleClass().add("f-code-head");
    // 语言标签与 Copy 是代码块的界面装饰，不进入会话选区。
    head.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    head.setMinHeight(HEAD_HEIGHT);
    head.setPrefHeight(HEAD_HEIGHT);
    head.setMaxHeight(HEAD_HEIGHT);

    code.setText(codeText == null ? "" : codeText);
    code.getStyleClass().add("f-code-text");
    code.setWrapText(false);
    code.setMaxWidth(Region.USE_PREF_SIZE);

    // 正文包一层 StackPane：会话选区的高亮画布要塞在文字下面，
    // 而 .f-code-scroll 自带底色，画在滚动容器的 viewport 里会被底色盖住。
    StackPane codeHost = new StackPane(code);
    codeHost.getStyleClass().add("f-code-content");
    codeHost.setAlignment(Pos.TOP_LEFT);
    codeHost.setMaxWidth(Region.USE_PREF_SIZE);

    FScrollPane scroll = FScrollPane.of(codeHost).horizontalOnly().fitToWidth(false);
    scroll.getStyleClass().add("f-code-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);

    getChildren().addAll(head, scroll);
  }

  /**
   * 快捷构造。
   *
   * @param language 语言
   * @param code     代码
   * @return 代码块
   */
  public static FCodeBlock of(String language, String code) {
    return new FCodeBlock(language, code);
  }

  /**
   * 换代码。
   *
   * @param text 新代码
   * @return this
   */
  public FCodeBlock code(String text) {
    code.setText(text == null ? "" : text);
    copy.setText(FxStrings.get(FxStrings.Keys.COPY));
    return this;
  }

  /**
   * 同时换语言与代码（流式尾部更新，不重建代码块节点）。
   *
   * @param languageText 新语言标签
   * @param text         新代码
   * @return this
   */
  public FCodeBlock code(String languageText, String text) {
    language.setText(languageText == null ? "" : languageText);
    boolean showLanguage = languageText != null && !languageText.isBlank();
    language.setVisible(showLanguage);
    language.setManaged(showLanguage);
    return code(text);
  }

  /**
   * 当前代码。
   *
   * @return 代码
   */
  public String code() {
    return code.getText();
  }

  /**
   * 换语言标签。
   *
   * @param text 语言
   * @return this
   */
  public FCodeBlock language(String text) {
    language.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    language.setVisible(visible);
    language.setManaged(visible);
    return this;
  }

  /**
   * 当前语言。
   *
   * @return 语言
   */
  public String language() {
    return language.getText();
  }

  /**
   * 复制按钮（调用方可改文案 / 加图标）。
   *
   * @return 按钮
   */
  public FButton copyButton() {
    return copy;
  }

  /**
   * 复制正文并给出 1.5s 反馈。
   */
  private void copyToClipboard() {
    ClipboardContent content = new ClipboardContent();
    content.putString(code.getText());
    Clipboard.getSystemClipboard().setContent(content);
    copy.setText(FxStrings.get(FxStrings.Keys.COPIED));
    reset.playFromStart();
  }
}
