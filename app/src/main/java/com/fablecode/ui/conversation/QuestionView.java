package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FBadge;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FRadioDot;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.icon.LucideIcon;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

/**
 * 行内提问块（原型 {@code .approval} 同族；ACP {@code elicitation/create}，OpenCode {@code question} 工具）。
 *
 * <p>
 * 与权限审批块的区别：这里不是「允许 / 拒绝工具执行」，而是「向 Agent 收集若干字段的答案」。
 * 仍插在触发它的工具活动之后，由用户决定作答 / 取消；作答成功后块就地收起成
 * {@link QuestionResult}，取消则作答为 {@code false}。
 * </p>
 *
 * <p>
 * 只呈现协议实际给出的字段：{@link QuestionField#options()} 为空时渲染自由文本框，
 * 有选项时渲染带 radio 圆点的选项行（单选互斥、多选可多个点亮）；
 * {@link QuestionField#custom()} 为 true 时额外渲染自定义答案框。
 * 视图不替 Agent 补出必填项之外的选项，必填未作答时提交按钮保持不可用。
 * </p>
 */
public final class QuestionView extends VBox {

  /** 提交答案回调。 */
  public interface AnswerHandler {
    void answer(QuestionRequest request, Map<String, Object> content);
  }

  /** 取消回调。 */
  public interface CancelHandler {
    void cancel(QuestionRequest request);
  }

  /** 待处理提问。 */
  private final QuestionRequest request;

  /** 逐字段的可作答状态。 */
  private final List<FieldUi> fieldUis = new ArrayList<>();

  /** 提交答案回调；默认空操作。 */
  private AnswerHandler answerHandler = (request, content) -> {
  };

  /** 取消回调；默认空操作。 */
  private CancelHandler cancelHandler = (request) -> {
  };

  /** 提交按钮；字段状态变化时同步启用 / 禁用。 */
  private FButton answerButton;

  /**
   * 构造提问块。
   *
   * @param request 待处理提问
   */
  public QuestionView(QuestionRequest request) {
    getStyleClass().add("fx-approval");
    setFillWidth(true);
    setMaxWidth(Double.MAX_VALUE);
    this.request = request;
    for (QuestionField field : request.fields()) {
      fieldUis.add(new FieldUi(field));
    }
    getChildren().addAll(head(), body(), foot());
    refreshAnswer();
  }

  /**
   * 设置提交答案回调。
   *
   * @param handler 回调
   * @return this（链式）
   */
  public QuestionView onAnswer(AnswerHandler handler) {
    this.answerHandler = handler == null ? (request, content) -> {
    } : handler;
    return this;
  }

  /**
   * 设置取消回调。
   *
   * @param handler 回调
   * @return this（链式）
   */
  public QuestionView onCancel(CancelHandler handler) {
    this.cancelHandler = handler == null ? request -> {
    } : handler;
    return this;
  }

  /**
   * 头部：图标 + 标题 / 副标题 + 待处理计数。
   *
   * @return 头部节点
   */
  private Node head() {
    Label mark = new Label();
    mark.setGraphic(LucideIcon.create(LucideIcon.Glyph.QUESTION, 15, "fx-approval-icon-shape"));
    mark.getStyleClass().add("fx-approval-mark");

    Label title = new Label(I18n.get(I18nKeys.UI_QUESTION_TITLE));
    title.getStyleClass().add("fx-approval-title");

    Label sub = new Label(I18n.get(I18nKeys.UI_QUESTION_SUBTITLE,
        I18n.get(I18nKeys.UI_QUESTION_AGENT_FALLBACK)));
    sub.getStyleClass().add("fx-approval-sub");
    sub.setWrapText(true);

    VBox titles = new VBox(2, title, sub);
    FFlex.setGrow(titles, 1);

    FFlex headRow = FFlex.row().gap(10).align(FFlex.Align.START);
    headRow.add(mark, titles, FFlex.spacer());
    headRow.getStyleClass().add("fx-approval-head");
    // 图标、标题、副标题与待处理计数都是块级界面文案，不进入会话选区。
    headRow.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    if (request.pendingCount() > 0) {
      headRow.getChildren().add(FBadge.of(
          I18n.get(I18nKeys.UI_QUESTION_PENDING_MORE, request.pendingCount()), FBadge.Variant.MUTED));
    }
    return headRow;
  }

  /**
   * 正文：只逐字段渲染。
   *
   * <p>不再单独展示整条提问文案：Agent 的 elicitation message 常与字段标题重复
   * （例如只写 `Questions`），块标题已经表明这是一次提问，重复展示只会增加噪音。</p>
   *
   * @return 正文节点
   */
  private Node body() {
    VBox body = new VBox();
    body.getStyleClass().add("fx-approval-body");

    for (FieldUi ui : fieldUis) {
      body.getChildren().add(fieldRow(ui));
    }
    return body;
  }

  /**
   * 单字段行：标题 + 选项按钮 / 自定义答案框。
   *
   * @param ui 字段视图
   * @return 字段行节点
   */
  private Node fieldRow(FieldUi ui) {
    VBox row = new VBox(4);
    row.getStyleClass().add("fx-approval-field");

    Label title = new Label(ui.field.title());
    title.getStyleClass().add("fx-approval-field-title");
    row.getChildren().add(title);

    if (!ui.field.description().isBlank()) {
      Label description = new Label(ui.field.description());
      description.getStyleClass().add("fx-approval-field-description");
      description.setWrapText(true);
      row.getChildren().add(description);
    }

    if (!ui.optionRows.isEmpty()) {
      FFlex options = FFlex.column().gap(3).align(FFlex.Align.START);
      options.getStyleClass().add("fx-question-options");
      for (FFlex optionRow : ui.optionRows) {
        options.getChildren().add(optionRow);
      }
      row.getChildren().add(options);
    }
    if (ui.field.allowsCustomAnswer()) {
      FTextField custom = new FTextField();
      custom.getStyleClass().add("f-text-field");
      custom.getStyleClass().add("fx-approval-field-custom");
      custom.setPromptText(I18n.get(I18nKeys.UI_QUESTION_CUSTOM));
      custom.textProperty().addListener((obs, oldValue, newValue) -> {
        ui.setCustom(newValue);
        refreshAnswer();
      });
      row.getChildren().add(custom);
    }
    return row;
  }

  /**
   * 底部：取消 + 提交答案。
   *
   * @return 底部节点
   */
  private Node foot() {
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_QUESTION_CANCEL), FButton.Variant.DEFAULT)
        .buttonHeight(30);
    cancel.setOnAction(event -> cancelHandler.cancel(request));

    answerButton = FButton.of(I18n.get(I18nKeys.UI_QUESTION_ANSWER), FButton.Variant.PRIMARY)
        .buttonHeight(30);
    answerButton.setOnAction(event -> answerHandler.answer(request, collectAnswer()));
    answerButton.setAccessibleText(I18n.get(I18nKeys.UI_QUESTION_ANSWER));

    FFlex footRow = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    footRow.add(cancel, FFlex.spacer(), answerButton);
    footRow.getStyleClass().add("fx-approval-foot");
    return footRow;
  }

  /**
   * 必填 / 多选数量变化后立即刷新提交按钮；只在构造时算一次会让必填题永远不可提交。
   */
  private void refreshAnswer() {
    if (answerButton != null) {
      answerButton.setDisable(!isComplete());
    }
  }

  /**
   * 是否所有字段都满足提交条件。
   *
   * <p>
   * 必填字段未作答、多选未达到 {@code minItems} 都不可提交；可选字段完全空着不阻止提交。
   * 已经作答但违反多选数量约束时也要阻止，否则会发出 Agent 一定拒绝的 content。
   * </p>
   *
   * @return true 表示可提交
   */
  private boolean isComplete() {
    for (FieldUi ui : fieldUis) {
      if (!answered(ui)) {
        return false;
      }
    }
    return true;
  }

  /**
   * 判断单个字段是否已作答（选中选项 / 自定义文本都算）。
   *
   * <p>
   * 必填单选 / 自由文本必须给出答案；多选按 {@code minItems} 计算最少数量，
   * 自定义答案在多选里按一个额外候选项计数（ACP 会把 {@code <key>_custom} 追加到数组）。
   * </p>
   *
   * @param ui 字段视图
   * @return true 表示满足提交条件
   */
  private boolean answered(FieldUi ui) {
    if (ui.multi) {
      int selected = ui.selectedValues.size() + (ui.hasText() ? 1 : 0);
      if (selected == 0) {
        return !ui.field.required();
      }
      return selected >= Math.max(1, ui.field.minItems());
    }
    if (ui.hasText()) {
      return true;
    }
    if (!ui.field.required()) {
      return true;
    }
    return ui.selectedValue != null && !ui.selectedValue.isBlank();
  }

  /**
   * 收集字段答案内容。
   *
   * <p>
   * 有选项的字段：选中项以字段键回传，自定义文本以 {@code <key>_custom} 回传；两者必须同时写入，
   * ACP / OpenCode 对单选会用自定义文本覆盖选项，对多选会把自定义文本追加到数组。
   * 无选项的自由文本字段没有派生键，答案直接写到字段键，不能写成 {@code <key>_custom}。
   * </p>
   *
   * @return 答案内容映射
   */
  private Map<String, Object> collectAnswer() {
    Map<String, Object> content = new LinkedHashMap<>();
    for (FieldUi ui : fieldUis) {
      String key = ui.field.key();
      boolean derivedCustom = ui.usesDerivedCustomKey();
      if (ui.multi) {
        List<String> values = new ArrayList<>(ui.selectedValues);
        if (!derivedCustom && ui.hasText()) {
          values.add(ui.customText);
        }
        if (!values.isEmpty()) {
          content.put(key, values);
        }
        if (derivedCustom && ui.hasText()) {
          content.put(key + "_custom", ui.customText);
        }
      } else {
        if (ui.selectedValue != null && !ui.selectedValue.isBlank()) {
          content.put(key, ui.selectedValue);
        } else if (!derivedCustom && ui.hasText()) {
          content.put(key, ui.customText);
        }
        if (derivedCustom && ui.hasText()) {
          content.put(key + "_custom", ui.customText);
        }
      }
    }
    return content;
  }

  /**
   * 把提问块就地收起成结果行（作答成功 / 取消都保留在会话历史里供回溯）。
   *
   * @param result 结果
   * @return 结果行节点
   */
  public static Node result(QuestionResult result) {
    boolean answered = result.answered();

    Label mark = new Label();
    mark.setGraphic(LucideIcon.create(answered ? LucideIcon.Glyph.CHECK_CIRCLE
        : LucideIcon.Glyph.X, 14,
        answered ? "fx-approval-result-icon-shape" : "fx-approval-result-neutral-icon"));
    mark.getStyleClass().add("fx-approval-result-mark");
    mark.getStyleClass().add(FTextSelection.IGNORE_CLASS);
    if (!answered) {
      mark.getStyleClass().add("fx-approval-result-mark-neutral");
    }

    String titleText = answered
        ? I18n.get(I18nKeys.UI_QUESTION_ANSWERED)
        : I18n.get(I18nKeys.UI_QUESTION_CANCELLED);
    Label title = new Label(titleText);
    title.getStyleClass().add("fx-approval-result-title");

    String subText = result.toolName();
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
    if (!answered) {
      row.getStyleClass().add("fx-approval-result-neutral");
    }
    row.setMaxWidth(Double.MAX_VALUE);
    return row;
  }

  /**
   * 一个字段的可作答状态：选项按钮 + 自定义文本框。
   */
  private final class FieldUi {
    /** 字段定义。 */
    private final QuestionField field;

    /** 字段可选答案；无选项时表示自由文本。 */
    private final List<QuestionOption> options;

    /** 选项行（radio 圆点 + 文案）；无选项时为空（自由文本）。 */
    private final List<FFlex> optionRows = new ArrayList<>();

    /** 各选项行的 radio 圆点，与 {@link #optionRows} 同序，供刷新选中态。 */
    private final List<FRadioDot> optionDots = new ArrayList<>();

    /** 是否多选。 */
    private final boolean multi;

    /** 自由文本内容。 */
    private String customText = "";

    /** 单选被选中的值。 */
    private String selectedValue;

    /** 多选被选中的值集合。 */
    private final Set<String> selectedValues = new java.util.LinkedHashSet<>();

    /**
     * 构造字段视图。
     *
     * @param field 字段定义
     */
    FieldUi(QuestionField field) {
      this.field = field;
      this.options = field.options();
      this.multi = "multiselect".equalsIgnoreCase(field.type());
      if (!options.isEmpty()) {
        for (QuestionOption option : options) {
          String value = option.value();
          FRadioDot dot = FRadioDot.of(false).clickable(false);

          Label text = new Label(option.label());
          text.getStyleClass().add("fx-question-option-label");
          if (!option.description().isBlank()) {
            text.setTooltip(new Tooltip(option.description()));
          }

          FFlex row = FFlex.row().gap(9).align(FFlex.Align.CENTER);
          row.getStyleClass().add("fx-question-option");
          row.add(dot, text);
          // 整行可点：FRadioDot 本身置为不可点（仅指示），由行统一处理选中/取消。
          row.setOnMouseClicked(event -> {
            select(value);
            event.consume();
          });
          row.setFocusTraversable(true);
          row.setOnKeyPressed(event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.SPACE
                || event.getCode() == javafx.scene.input.KeyCode.ENTER) {
              select(value);
              event.consume();
            }
          });

          optionRows.add(row);
          optionDots.add(dot);
        }
      }
    }

    /**
     * 是否向 OpenCode 的派生自定义键 `<key>_custom` 写答案。
     *
     * <p>
     * OpenCode 只在 {@code e.custom} 为真时生成派生键，且只在
     * {@code qs(e) = type=="multiselect" || options!==undefined} 时合并它。
     * 因此普通字符串自由文本（没有 options）必须写 {@code key} 本身，
     * 多选或带选项的字段才写 {@code <key>_custom}。
     * </p>
     *
     * @return true 表示使用派生键
     */
    boolean usesDerivedCustomKey() {
      return field.custom() && (multi || !options.isEmpty());
    }

    /**
     * 是否输入了文本（自由文本字段的答案或选项字段的自定义答案）。
     *
     * @return true 表示有文本
     */
    boolean hasText() {
      return field.allowsCustomAnswer() && customText != null && !customText.isBlank();
    }

    /**
     * 设置自定义答案文本。
     *
     * @param text 文本
     */
    void setCustom(String text) {
      customText = text == null ? "" : text;
    }

    /**
     * 选中 / 取消一个选项：单选互斥、多选可多个点亮。
     *
     * @param value 选项值
     */
    void select(String value) {
      if (multi) {
        if (selectedValues.contains(value)) {
          selectedValues.remove(value);
        } else {
          selectedValues.add(value);
        }
      } else {
        selectedValue = value;
      }
      refresh();
      refreshAnswer();
    }

    /**
     * 刷新单个字段各选项行的 radio 圆点选中态。
     */
    void refresh() {
      for (int index = 0; index < optionDots.size(); index++) {
        FRadioDot dot = optionDots.get(index);
        QuestionOption option = options.get(index);
        boolean selected = multi ? selectedValues.contains(option.value())
            : selectedValue != null && selectedValue.equals(option.value());
        dot.setSelected(selected);
      }
    }
  }
}
