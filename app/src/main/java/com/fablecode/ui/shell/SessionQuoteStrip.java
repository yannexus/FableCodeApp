package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FTooltip;
import java.util.ArrayList;
import java.util.List;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 输入器上方的引用消息卡片条，以及引用文本与 Markdown 引用块之间的编解码。
 *
 * <p>只持有待发送引用列表与卡片节点；聚焦输入框通过构造函数回调交还
 * {@link SessionPane}，避免与输入器形成双向依赖。</p>
 */
final class SessionQuoteStrip {

  private final ObservableList<String> quotes = FXCollections.observableArrayList();
  private final VBox strip = new VBox();
  private final Runnable onFocusInput;

  /**
   * @param onFocusInput 删除引用卡片后把焦点还给输入器的回调
   */
  SessionQuoteStrip(Runnable onFocusInput) {
    this.onFocusInput = onFocusInput == null ? () -> {
    } : onFocusInput;
  }

  /** 挂在输入器上方的卡片条节点；显隐与可见性绑定由宿主负责。 */
  VBox node() {
    return strip;
  }

  /** 待发送引用列表；供宿主绑定节点显隐。 */
  ObservableList<String> quotes() {
    return quotes;
  }

  /**
   * 加入一条引用消息并刷新卡片。
   *
   * @param text 被引用的消息文本
   */
  void add(String text) {
    if (text == null || text.isBlank()) {
      return;
    }
    quotes.add(normalizeQuoteText(text));
    refresh();
  }

  /**
   * 预览专用：批量加入非空引用并刷新卡片。
   *
   * @param values 引用原文列表
   */
  void addPreview(List<String> values) {
    if (values != null) {
      for (String quote : values) {
        if (quote != null && !quote.isBlank()) {
          quotes.add(normalizeQuoteText(quote));
        }
      }
    }
    refresh();
  }

  /**
   * 从恢复的草稿中拆出前导引用块：取出的引用回到卡片列表，剩余正文原样返回。
   *
   * @param text 草稿文本
   * @return 去掉前导引用块后剩余的正文
   */
  String restoreLeadingQuotes(String text) {
    RestoredDraft draft = splitLeadingQuotes(text);
    if (!draft.quotes().isEmpty()) {
      quotes.addAll(draft.quotes());
      refresh();
    }
    return draft.text();
  }

  /** 清空待发送引用与卡片。 */
  void clear() {
    quotes.clear();
    refresh();
  }

  /**
   * 把引用卡片与正文拼成最终发给 Agent 的 Markdown 文本：引用块在前，用户输入在后。
   *
   * @param typed 输入框文本
   * @return 提交给 Agent 的完整文本
   */
  String composePayloadText(String typed) {
    StringBuilder out = new StringBuilder();
    for (int i = 0; i < quotes.size(); i++) {
      if (i > 0) {
        out.append("\n\n");
      }
      out.append(markdownQuote(quotes.get(i)));
    }
    if (typed != null && !typed.isBlank()) {
      if (!out.isEmpty()) {
        out.append("\n\n");
      }
      out.append(typed);
    }
    return out.toString();
  }

  /** 刷新输入器上方的引用卡片条。 */
  private void refresh() {
    strip.getChildren().clear();
    for (int i = 0; i < quotes.size(); i++) {
      strip.getChildren().add(buildCard(quotes.get(i), i));
    }
  }

  /**
   * 构建单条引用卡片：左侧竖线 + 引号图标 + 标题 / 摘要 + 移除按钮。
   *
   * @param raw   引用原文
   * @param index 在待发送引用列表中的下标
   * @return 卡片节点
   */
  private HBox buildCard(String raw, int index) {
    HBox card = new HBox(8);
    card.setAlignment(Pos.CENTER_LEFT);
    card.getStyleClass().add("fx-composer-quote");
    card.setAccessibleText(I18n.get(I18nKeys.UI_COMPOSER_QUOTE_LABEL) + ": " + raw);

    FIcon icon = FIcon.of(LucideIcon.Glyph.QUOTE, "fx-composer-quote-icon");
    // Lucide QUOTE 原语方向相反，水平翻转后开口朝向正文一侧。
    icon.setScaleX(-1);

    VBox body = new VBox(1);
    body.setMinWidth(0);
    body.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(body, Priority.ALWAYS);

    Label heading = new Label(I18n.get(I18nKeys.UI_COMPOSER_QUOTE_LABEL));
    heading.getStyleClass().add("fx-composer-quote-label");

    Label excerpt = new Label(quoteExcerpt(raw));
    excerpt.getStyleClass().add("fx-composer-quote-text");
    excerpt.setMinWidth(0);
    excerpt.setMaxWidth(Double.MAX_VALUE);
    excerpt.setTextOverrun(OverrunStyle.ELLIPSIS);
    Tooltip.install(excerpt, FTooltip.of(raw));
    body.getChildren().addAll(heading, excerpt);

    FButton remove = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.X, "fx-composer-quote-remove-icon"));
    remove.boxSize(18);
    remove.getStyleClass().add("fx-composer-quote-remove");
    String removeLabel = I18n.get(I18nKeys.UI_COMPOSER_QUOTE_REMOVE);
    remove.setAccessibleText(removeLabel);
    remove.tooltip(removeLabel);
    remove.setOnAction(event -> {
      if (index >= 0 && index < quotes.size()) {
        quotes.remove(index);
      }
      refresh();
      onFocusInput.run();
    });

    card.getChildren().addAll(icon, body, remove);
    return card;
  }

  /** 引用卡片摘要：压成单行、压缩空白，按码点截断并加省略号；完整原文放 tooltip。 */
  private static String quoteExcerpt(String raw) {
    String oneLine = raw.replaceAll("\\s+", " ").strip();
    int maxCodePoints = 140;
    if (oneLine.codePointCount(0, oneLine.length()) <= maxCodePoints) {
      return oneLine;
    }
    int end = oneLine.offsetByCodePoints(0, maxCodePoints);
    return oneLine.substring(0, end) + "\u2026";
  }

  /** 统一引用原文换行并去掉首尾空白。 */
  private static String normalizeQuoteText(String text) {
    return text.replace("\r\n", "\n").replace('\r', '\n').strip();
  }

  /** 把一段引用原文转成 Markdown 引用块：每行前缀 {@code >}。 */
  private static String markdownQuote(String text) {
    String normalized = normalizeQuoteText(text);
    String[] lines = normalized.split("\n", -1);
    StringBuilder quote = new StringBuilder();
    for (String line : lines) {
      if (!quote.isEmpty()) {
        quote.append('\n');
      }
      quote.append(line.isEmpty() ? ">" : "> " + line);
    }
    return quote.toString();
  }

  /**
   * 从草稿开头拆出引用块：取回消息重新编辑时，还原引用卡片而不是 Markdown。
   *
   * @param text 草稿文本
   * @return 拆出来的引用原文列表 + 剩余正文
   */
  private static RestoredDraft splitLeadingQuotes(String text) {
    List<String> quotes = new ArrayList<>();
    String remaining = text == null ? "" : text;
    while (remaining.startsWith(">")) {
      int separator = remaining.indexOf("\n\n");
      String block = separator >= 0 ? remaining.substring(0, separator) : remaining;
      if (!isMarkdownQuoteBlock(block)) {
        break;
      }
      quotes.add(unquoteBlock(block));
      remaining = separator >= 0 ? remaining.substring(separator + 2) : "";
    }
    return new RestoredDraft(quotes, remaining);
  }

  /** 判断一段文本是否全部由 Markdown 引用行组成。 */
  private static boolean isMarkdownQuoteBlock(String block) {
    if (block == null || block.isBlank()) {
      return false;
    }
    for (String line : block.split("\n", -1)) {
      if (!line.startsWith(">")) {
        return false;
      }
    }
    return true;
  }

  /** 去掉引用块每行 {@code >} 前缀，还原原文。 */
  private static String unquoteBlock(String block) {
    StringBuilder out = new StringBuilder();
    String[] lines = block.split("\n", -1);
    for (int i = 0; i < lines.length; i++) {
      if (i > 0) {
        out.append('\n');
      }
      String line = lines[i];
      if (line.equals(">")) {
        continue;
      }
      out.append(line.startsWith("> ") ? line.substring(2) : line.substring(1));
    }
    return out.toString();
  }

  /** 草稿拆出的引用列表与剩余正文。 */
  private record RestoredDraft(List<String> quotes, String text) {
  }
}
