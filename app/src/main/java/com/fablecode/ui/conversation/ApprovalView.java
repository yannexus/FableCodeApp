package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FBadge;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.control.Label;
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
    FFlex.setGrow(titles, 1);

    FFlex head = FFlex.row().gap(10).align(FFlex.Align.START);
    head.add(mark, titles, FFlex.spacer());
    head.getStyleClass().add("fx-approval-head");
    // 图标、标题、副标题与待处理计数都是块级界面文案，不进入会话选区。
    head.getStyleClass().add(FTextSelection.IGNORE_CLASS);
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
            ? I18n.get(I18nKeys.UI_APPROVAL_TARGET_UNSPECIFIED) : request.toolName())));

    Label target = new Label(request.target().isBlank()
        ? I18n.get(I18nKeys.UI_APPROVAL_TARGET_UNSPECIFIED) : request.target());
    target.getStyleClass().add("fx-approval-mono");
    target.setWrapText(true);
    target.setMaxWidth(Double.MAX_VALUE);
    FButton copy = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.COPY, "fx-approval-copy-icon"));
    copy.getStyleClass().add("fx-approval-copy");
    copy.tooltip(I18n.get(I18nKeys.UI_APPROVAL_COPY_TARGET));
    FFlex targetRow = kvRow(I18n.get(I18nKeys.UI_APPROVAL_TARGET));
    FFlex.setGrow(target, 1);
    targetRow.add(target, copy);
    body.getChildren().add(targetRow);

    if (!request.requestText().isBlank()) {
      Label section = new Label(I18n.get(I18nKeys.UI_APPROVAL_REQUEST));
      section.getStyleClass().add("fx-approval-section");
      section.getStyleClass().add(FTextSelection.IGNORE_CLASS);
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
    FFlex.setGrow(note, 1);
    FFlex noteRow = FFlex.row().gap(7).align(FFlex.Align.START);
    noteRow.add(noteIcon, note);
    noteRow.getStyleClass().add("fx-approval-note");
    noteRow.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    body.getChildren().add(noteRow);
    return body;
  }

  /**
   * 底部：取消 + 协议选项。
   */
  private Node foot(ApprovalRequest request) {
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_APPROVAL_CANCEL), FButton.Variant.DEFAULT)
        .buttonHeight(30);
    cancel.setOnAction(event -> onCancel.run());

    FFlex options = FFlex.row().gap(8)
        .justify(FFlex.Justify.END).align(FFlex.Align.CENTER);
    for (ApprovalOption option : request.options()) {
      FButton button = FButton.of(option.label(), variantOf(option.kind()))
          .buttonHeight(30);
      button.setOnAction(event -> onDecision.accept(option));
      options.getChildren().add(button);
    }

    FFlex foot = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    foot.add(cancel, FFlex.spacer(), options);
    foot.getStyleClass().add("fx-approval-foot");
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
   * 一条键值行：键列固定宽，值区与键垂直居中（值含复制按钮或换行时仍保持首行对齐）。
   */
  private static FFlex kv(String key, Node value) {
    FFlex row = kvRow(key);
    FFlex.setGrow(value, 1);
    row.add(value);
    return row;
  }

  /** 建立键列与空值容器，调用方继续向行尾追加一个或多个值节点。 */
  private static FFlex kvRow(String key) {
    Label keyLabel = new Label(key);
    keyLabel.getStyleClass().add("fx-approval-key");
    keyLabel.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    FFlex row = FFlex.row().gap(10).align(FFlex.Align.CENTER);
    row.add(keyLabel);
    row.getStyleClass().add("fx-approval-kv");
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
    mark.getStyleClass().add(FTextSelection.IGNORE_CLASS);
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
    VBox text = new VBox(1, title);
    // 副标题为空时不占行：空 Label 仍有行高，会把单行标题顶到行上半部。
    if (!subText.isBlank()) {
      Label sub = new Label(subText);
      sub.getStyleClass().add("fx-approval-result-sub");
      text.getChildren().add(sub);
    }

    // 关闭交叉轴拉伸，否则文字容器被填满高度、align(CENTER) 失效，标题会贴在行上半部。
    FFlex row = FFlex.row().gap(10).align(FFlex.Align.CENTER).fillCrossAxis(false);
    row.add(mark, text, FFlex.spacer());
    row.getStyleClass().add("fx-approval-result");
    if (neutral) {
      row.getStyleClass().add("fx-approval-result-neutral");
    }
    row.setMaxWidth(Double.MAX_VALUE);
    return row;
  }
}
