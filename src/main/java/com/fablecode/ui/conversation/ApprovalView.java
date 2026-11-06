package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FBadge;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FIconButton;
import com.fablecode.ui.icon.LucideIcon;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 行内权限审批块（原型 {@code .approval}，{@code UI_DESIGN.md} §7）。
 *
 * <p>
 * 只呈现协议实际给出的选项：{@link ApprovalRequest#options()} 为空时按钮区只留「取消」，
 * 视图不会自行补出 allow / reject。未知选项按 Agent 提供的原文展示，{@code optionId} 原样回传。
 * </p>
 */
public final class ApprovalView extends VBox {

  /** 选择回调（默认不做事，预览时用）。 */
  private Consumer<ApprovalOption> onDecision = option -> {
  };

  /** 取消回调。 */
  private Runnable onCancel = () -> {
  };

  /**
   * 构造。
   *
   * @param request 待处理请求
   */
  public ApprovalView(ApprovalRequest request) {
    getStyleClass().add("fx-approval");
    setFillWidth(true);
    setMaxWidth(Double.MAX_VALUE);

    getChildren().addAll(head(request), body(request), foot(request));
  }

  /**
   * 设置选择回调。
   *
   * @param callback 回调
   * @return this
   */
  public ApprovalView onDecision(Consumer<ApprovalOption> callback) {
    onDecision = callback == null ? option -> {
    } : callback;
    return this;
  }

  /**
   * 设置取消回调。
   *
   * @param callback 回调
   * @return this
   */
  public ApprovalView onCancel(Runnable callback) {
    onCancel = callback == null ? () -> {
    } : callback;
    return this;
  }

  /**
   * 头部：图标 + 标题/说明 + 待处理计数。
   */
  private Node head(ApprovalRequest request) {
    Label mark = new Label();
    mark.setGraphic(LucideIcon.create(LucideIcon.Glyph.ALERT, 15, "fx-approval-icon-shape"));
    mark.getStyleClass().add("fx-approval-mark");

    Label title = new Label(I18n.get(I18nKeys.UI_APPROVAL_TITLE));
    title.getStyleClass().add("fx-approval-title");

    Label sub = new Label(I18n.get(I18nKeys.UI_APPROVAL_SUBTITLE,
        I18n.get(I18nKeys.UI_APPROVAL_AGENT_FALLBACK)));
    sub.getStyleClass().add("fx-approval-sub");
    sub.setWrapText(true);

    VBox titles = new VBox(2, title, sub);
    HBox.setHgrow(titles, Priority.ALWAYS);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    HBox head = new HBox(10, mark, titles, spacer);
    head.getStyleClass().add("fx-approval-head");
    head.setAlignment(Pos.TOP_LEFT);
    if (request.pendingCount() > 0) {
      head.getChildren().add(FBadge.of(
          I18n.get(I18nKeys.UI_APPROVAL_PENDING_MORE, request.pendingCount()), FBadge.Variant.MUTED));
    }
    return head;
  }

  /**
   * 正文：工具、目标、原始请求、说明。
   */
  private Node body(ApprovalRequest request) {
    VBox body = new VBox();
    body.getStyleClass().add("fx-approval-body");

    body.getChildren().add(kv(I18n.get(I18nKeys.UI_APPROVAL_TOOL),
        new Label(request.toolName().isBlank()
            ? I18n.get(I18nKeys.UI_APPROVAL_TARGET_UNSPECIFIED) : request.toolName()),
        false));

    Label target = new Label(request.target().isBlank()
        ? I18n.get(I18nKeys.UI_APPROVAL_TARGET_UNSPECIFIED) : request.target());
    target.getStyleClass().add("fx-approval-mono");
    target.setWrapText(true);
    FIconButton copy = new FIconButton(
        LucideIcon.create(LucideIcon.Glyph.COPY, 13, "fx-approval-copy-icon"),
        FIconButton.Size.TOOL);
    copy.getStyleClass().add("fx-approval-copy");
    copy.tooltip(I18n.get(I18nKeys.UI_APPROVAL_COPY_TARGET));
    HBox targetValue = new HBox(4, target, copy);
    targetValue.setAlignment(Pos.CENTER_LEFT);
    HBox.setHgrow(target, Priority.ALWAYS);
    body.getChildren().add(kv(I18n.get(I18nKeys.UI_APPROVAL_TARGET), targetValue, true));

    if (!request.requestText().isBlank()) {
      Label section = new Label(I18n.get(I18nKeys.UI_APPROVAL_REQUEST));
      section.getStyleClass().add("fx-approval-section");
      Label command = new Label(request.requestText());
      command.getStyleClass().add("fx-approval-command");
      command.setWrapText(true);
      body.getChildren().addAll(section, command);
    }

    Label noteIcon = new Label();
    noteIcon.setGraphic(LucideIcon.create(LucideIcon.Glyph.INFO, 13, "fx-approval-note-icon"));
    noteIcon.getStyleClass().add("fx-approval-note-mark");
    Label note = new Label(I18n.get(I18nKeys.UI_APPROVAL_NOTE));
    note.getStyleClass().add("fx-approval-note-text");
    note.setWrapText(true);
    HBox.setHgrow(note, Priority.ALWAYS);
    HBox noteRow = new HBox(7, noteIcon, note);
    noteRow.getStyleClass().add("fx-approval-note");
    noteRow.setAlignment(Pos.TOP_LEFT);
    body.getChildren().add(noteRow);
    return body;
  }

  /**
   * 底部：取消 + 协议选项。
   */
  private Node foot(ApprovalRequest request) {
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_APPROVAL_CANCEL), FButton.Variant.DEFAULT)
        .size(FButton.Size.COMPACT);
    cancel.setOnAction(event -> onCancel.run());

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    HBox options = new HBox(8);
    options.setAlignment(Pos.CENTER_RIGHT);
    for (ApprovalOption option : request.options()) {
      FButton button = FButton.of(option.label(), variantOf(option.kind()))
          .size(FButton.Size.COMPACT);
      button.setOnAction(event -> onDecision.accept(option));
      options.getChildren().add(button);
    }

    HBox foot = new HBox(6, cancel, spacer, options);
    foot.getStyleClass().add("fx-approval-foot");
    foot.setAlignment(Pos.CENTER_LEFT);
    return foot;
  }

  /**
   * 选项语义到按钮变体的映射：只有 allow-once 是主按钮，未知选项保持默认权重。
   */
  private static FButton.Variant variantOf(ApprovalOptionKind kind) {
    return switch (kind) {
      case ALLOW_ONCE -> FButton.Variant.PRIMARY;
      case REJECT -> FButton.Variant.DANGER;
      case ALLOW_ALWAYS, OTHER -> FButton.Variant.DEFAULT;
    };
  }

  /**
   * 一条键值行。
   */
  private static HBox kv(String key, Node value, boolean mono) {
    Label keyLabel = new Label(key);
    keyLabel.getStyleClass().add("fx-approval-key");
    HBox.setHgrow(value, Priority.ALWAYS);
    HBox row = new HBox(10, keyLabel, value);
    row.getStyleClass().add("fx-approval-kv");
    row.setAlignment(Pos.TOP_LEFT);
    if (value instanceof Label label && mono) {
      label.getStyleClass().add("fx-approval-mono");
    }
    return row;
  }

  /**
   * 已决定结果行（原型 {@code .approval-result}）。
   */
  public static Node result(ApprovalResult result) {
    boolean neutral = result.decision() == null;
    LucideIcon.Glyph glyph = neutral ? LucideIcon.Glyph.X : LucideIcon.Glyph.CHECK_CIRCLE;

    Label mark = new Label();
    mark.setGraphic(LucideIcon.create(glyph, 14,
        neutral ? "fx-approval-result-neutral-icon" : "fx-approval-result-icon-shape"));
    mark.getStyleClass().add("fx-approval-result-mark");
    if (neutral) {
      mark.getStyleClass().add("fx-approval-result-mark-neutral");
    }

    String titleText = result.decision() != null
        ? I18n.get(result.decision().labelKey())
        : result.label();
    Label title = new Label(titleText);
    title.getStyleClass().add("fx-approval-result-title");

    String subText = result.target().isBlank()
        ? result.toolName()
        : result.toolName() + " \u00b7 " + result.target();
    Label sub = new Label(subText);
    sub.getStyleClass().add("fx-approval-result-sub");

    VBox text = new VBox(1, title, sub);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    HBox row = new HBox(10, mark, text, spacer);
    row.getStyleClass().add("fx-approval-result");
    if (neutral) {
      row.getStyleClass().add("fx-approval-result-neutral");
    }
    row.setAlignment(Pos.CENTER_LEFT);
    row.setMaxWidth(Double.MAX_VALUE);
    return row;
  }
}
