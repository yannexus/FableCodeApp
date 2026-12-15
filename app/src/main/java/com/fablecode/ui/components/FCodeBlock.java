package com.fablecode.ui.components;

import com.fablecode.ui.syntax.SyntaxHighlighter;
import com.fablecode.ui.syntax.SyntaxHighlighter.Span;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.core.FxStrings;
import com.fableui.ui.layout.FFlex;
import java.util.List;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;

/**
 * 代码块：语言标签 + 复制按钮 + 可横向滚动、带语法着色的等宽正文。
 *
 * <p>
 * 正文按语言做轻量着色（注释 / 字符串 / 关键字 / 数字，见 {@link SyntaxHighlighter}），
 * 但不着色时也必须逐字可读：所有片段按原文顺序拼接，复制、选区与代码块高度都不受切分影响。
 * </p>
 *
 * <p>
 * 流式输出会让同一个代码块被高频改写：短块直接同步重排，超过 {@link #SYNC_LIMIT} 的长块改走
 * 120ms 节流，避免每来几个字符就把上万字的代码重新切词、重建节点。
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

  /** 超过这个字符数就改走节流渲染。 */
  private static final int SYNC_LIMIT = 8 * 1024;

  /** 长代码块的渲染节流间隔。 */
  private static final Duration RENDER_THROTTLE = Duration.millis(120);

  /** 语言标签。 */
  private final Label language = new Label();

  /** 着色正文：每个 token 一个 Text，保留 TextFlow 的自动换行关闭与横向滚动。 */
  private final TextFlow flow = new TextFlow();

  /** 复制按钮。 */
  private final FButton copy =
      FButton.of(FxStrings.get(FxStrings.Keys.COPY), FButton.Variant.BARE).buttonHeight(24);

  /** 复制提示的复位动画。 */
  private final PauseTransition reset = new PauseTransition(COPIED_HINT);

  /** 长代码块的渲染节流。 */
  private final PauseTransition throttle = new PauseTransition(RENDER_THROTTLE);

  /** 当前代码原文（复制与 code() 用，不读 Text 节点，避免切词后拼接误差）。 */
  private String codeText = "";

  /** 当前着色用的语言标签。 */
  private String languageTag = "";

  /** 节流期间是否还有未渲染的新内容。 */
  private boolean renderPending;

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
    throttle.setOnFinished(event -> {
      renderPending = false;
      renderCode();
    });

    FFlex head = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    head.add(language, FFlex.spacer(), copy);
    head.getStyleClass().add("f-code-head");
    // 语言标签与 Copy 是代码块的界面装饰，不进入会话选区。
    head.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    head.setMinHeight(HEAD_HEIGHT);
    head.setPrefHeight(HEAD_HEIGHT);
    head.setMaxHeight(HEAD_HEIGHT);

    flow.getStyleClass().add("f-code-text");
    flow.setTextAlignment(TextAlignment.LEFT);
    flow.setLineSpacing(0);
    flow.setMaxWidth(Region.USE_PREF_SIZE);

    // 正文包一层 StackPane：会话选区的高亮画布要塞在文字下面，
    // 而 .f-code-scroll 自带底色，画在滚动容器的 viewport 里会被底色盖住。
    StackPane codeHost = new StackPane(flow);
    codeHost.getStyleClass().add("f-code-content");
    codeHost.setAlignment(Pos.TOP_LEFT);
    codeHost.setMaxWidth(Region.USE_PREF_SIZE);

    FScrollPane scroll = FScrollPane.of(codeHost).horizontalOnly().fitToWidth(false);
    scroll.getStyleClass().add("f-code-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);

    getChildren().addAll(head, scroll);

    this.languageTag = languageText == null ? "" : languageText;
    this.codeText = codeText == null ? "" : codeText;
    renderCode();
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
    codeText = text == null ? "" : text;
    copy.setText(FxStrings.get(FxStrings.Keys.COPY));
    requestRender();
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
    languageTag = languageText == null ? "" : languageText;
    return code(text);
  }

  /**
   * 当前代码。
   *
   * @return 代码
   */
  public String code() {
    return codeText;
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
    languageTag = text == null ? "" : text;
    requestRender();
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
   * 请求重排正文：短块同步，长块合并到节流窗口末尾。
   */
  private void requestRender() {
    if (codeText.length() <= SYNC_LIMIT) {
      renderCode();
      return;
    }
    renderPending = true;
    if (throttle.getStatus() != Animation.Status.RUNNING) {
      throttle.playFromStart();
    }
  }

  /**
   * 把原文切成着色片段并重建 Text 节点；整体替换而非增量插入，保证与原文一致。
   */
  private void renderCode() {
    List<Span> spans = SyntaxHighlighter.highlight(languageTag, codeText);
    flow.getChildren().clear();
    for (Span span : spans) {
      Text text = new Text(span.text());
      text.getStyleClass().add("f-code-" + span.type().cssSuffix());
      flow.getChildren().add(text);
    }
  }

  /**
   * 复制正文并给出 1.5s 反馈。
   */
  private void copyToClipboard() {
    ClipboardContent content = new ClipboardContent();
    content.putString(codeText);
    Clipboard.getSystemClipboard().setContent(content);
    copy.setText(FxStrings.get(FxStrings.Keys.COPIED));
    reset.playFromStart();
  }
}
