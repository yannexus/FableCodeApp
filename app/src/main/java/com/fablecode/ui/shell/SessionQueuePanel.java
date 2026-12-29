package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.SessionPane.QueuedPrompt;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.layout.FFlex;
import java.util.List;
import java.util.function.LongConsumer;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 输入器上方的待发队列面板：标题栏、最多 3 行可视的滚动列表与单行操作。
 *
 * <p>只负责节点构造和交互回调；队列数据、暂停态与发送门禁仍由 {@link SessionPane} 持有。</p>
 */
final class SessionQueuePanel {

  /** 单行固定高度；列表最多同时显示 3 行，超出后内部滚动。 */
  private static final double ROW_HEIGHT = 28;

  /** 列表可见行数上限。 */
  private static final int VISIBLE_ROWS = 3;

  private final VBox panel = new VBox(4);
  private final FFlex header = FFlex.row().gap(8).align(FFlex.Align.CENTER);
  private final Label title = new Label();
  private final FButton resume = FButton.of(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_SEND),
      FButton.Variant.BARE).buttonHeight(22);
  private final FButton clear = FButton.of(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_CLEAR),
      FButton.Variant.BARE).buttonHeight(22);
  private final VBox rows = new VBox(2);
  private final ScrollPane scroll = new ScrollPane(rows);

  private LongConsumer onRemove = id -> {
  };
  private LongConsumer onEdit = id -> {
  };
  private LongConsumer onForce = id -> {
  };
  private Runnable onClear = () -> {
  };
  private Runnable onResume = () -> {
  };

  /** 构建空队列面板（默认隐藏且不占位）。 */
  SessionQueuePanel() {
    panel.getStyleClass().add("fx-composer-queue");
    panel.setVisible(false);
    panel.setManaged(false);

    title.getStyleClass().add("fx-composer-queue-title");
    for (FButton action : new FButton[] {resume, clear}) {
      action.getStyleClass().add("fx-composer-queue-action");
    }
    resume.setOnAction(event -> onResume.run());
    clear.setOnAction(event -> onClear.run());

    header.getStyleClass().add("fx-composer-queue-header");
    header.add(title, FFlex.spacer(), resume, clear);

    rows.getStyleClass().add("fx-composer-queue-rows");
    rows.setSpacing(0);
    scroll.getStyleClass().add("fx-composer-queue-scroll");
    scroll.setFitToWidth(true);
    scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
    scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
    scroll.setPrefViewportHeight(ROW_HEIGHT);
    scroll.setMinHeight(ROW_HEIGHT);
    scroll.setPrefHeight(ROW_HEIGHT);
    scroll.setMaxHeight(ROW_HEIGHT * VISIBLE_ROWS);
    // 行内悬停 / 删除同样被视口缓存截获，需关闭缓存。
    FScrollPane.disableViewportCache(scroll);

    panel.getChildren().addAll(header, scroll);
  }

  /** 返回挂在输入器顶部的面板节点。 */
  VBox node() {
    return panel;
  }

  void setOnRemove(LongConsumer callback) {
    onRemove = callback == null ? id -> {
    } : callback;
  }

  void setOnEdit(LongConsumer callback) {
    onEdit = callback == null ? id -> {
    } : callback;
  }

  void setOnForce(LongConsumer callback) {
    onForce = callback == null ? id -> {
    } : callback;
  }

  void setOnClear(Runnable callback) {
    onClear = callback == null ? () -> {
    } : callback;
  }

  void setOnResume(Runnable callback) {
    onResume = callback == null ? () -> {
    } : callback;
  }

  /**
   * 重建队列列表并同步可见性与暂停态。
   *
   * @param prompts 按发送顺序排列的队列
   * @param paused  Stop / 失败后暂停时显示 Send queue
   */
  void setPrompts(List<QueuedPrompt> prompts, boolean paused) {
    rows.getChildren().clear();
    for (QueuedPrompt prompt : prompts) {
      rows.getChildren().add(buildRow(prompt));
    }
    boolean visible = !prompts.isEmpty();
    panel.setVisible(visible);
    panel.setManaged(visible);
    // 直接按可见行数设置视口高度：队列首次为空时会被算成一行，之后再收缩。
    double viewportHeight = Math.max(ROW_HEIGHT,
        Math.min(VISIBLE_ROWS, prompts.size()) * ROW_HEIGHT);
    scroll.setPrefViewportHeight(viewportHeight);
    scroll.setMinHeight(viewportHeight);
    scroll.setPrefHeight(viewportHeight);
    scroll.setMaxHeight(ROW_HEIGHT * VISIBLE_ROWS);
    title.setText(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_TITLE, prompts.size()));
    resume.setVisible(paused);
    resume.setManaged(paused);
  }

  /**
   * 一条排队消息：行头 + 文本摘要 + 附件数 + 立即发送 + 删除，整行点击取回编辑。
   *
   * @param prompt 展示数据
   * @return 行节点
   */
  private Node buildRow(QueuedPrompt prompt) {
    FFlex row = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    row.getStyleClass().add("fx-composer-queue-row");
    row.setMinHeight(ROW_HEIGHT);
    row.setPrefHeight(ROW_HEIGHT);
    row.setMaxHeight(ROW_HEIGHT);
    row.setCursor(Cursor.HAND);
    row.setAccessibleText(prompt.text());

    Label text = new Label(prompt.text());
    text.getStyleClass().add("fx-composer-queue-text");
    text.setMinWidth(0);
    FFlex.setGrow(text, 1);

    int attachments = prompt.images() + prompt.files();
    Label meta = null;
    if (attachments > 0) {
      meta = new Label(I18n.get(I18nKeys.UI_COMPOSER_QUEUE_ATTACHMENTS, attachments));
      meta.getStyleClass().add("fx-composer-queue-meta");
      meta.setMinWidth(Region.USE_PREF_SIZE);
    }

    FButton force = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.ZAP, "fx-composer-queue-force-icon")).boxSize(18);
    force.getStyleClass().add("fx-composer-queue-force");
    String forceText = I18n.get(I18nKeys.UI_COMPOSER_QUEUE_FORCE);
    force.setAccessibleText(forceText);
    force.tooltip(forceText);
    force.setOnAction(event -> {
      onForce.accept(prompt.id());
      event.consume();
    });
    force.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> event.consume());

    FButton remove = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.X, "fx-composer-queue-remove-icon")).boxSize(18);
    remove.getStyleClass().add("fx-composer-queue-remove");
    String removeText = I18n.get(I18nKeys.UI_COMPOSER_QUEUE_REMOVE);
    remove.setAccessibleText(removeText);
    remove.tooltip(removeText);
    remove.setOnAction(event -> {
      onRemove.accept(prompt.id());
      event.consume();
    });
    // 删除按钮在行内，点击冒泡会触发行级「取回编辑」。
    remove.addEventFilter(MouseEvent.MOUSE_CLICKED, event -> event.consume());

    row.getChildren().add(FIcon.of(LucideIcon.Glyph.ARROW_UP, "fx-composer-queue-icon"));
    row.getChildren().add(text);
    if (meta != null) {
      row.getChildren().add(meta);
    }
    row.getChildren().add(force);
    row.getChildren().add(remove);
    row.setOnMouseClicked(event -> {
      if (event.getButton() == MouseButton.PRIMARY) {
        onEdit.accept(prompt.id());
        event.consume();
      }
    });
    return row;
  }
}
