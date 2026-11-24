package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FBadge;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.icon.LucideIcon;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.scene.Node;
import javafx.scene.control.Label;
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
 * 有选项时渲染选项按钮；{@link QuestionField#custom()} 为 true 时额外渲染自定义答案框。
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
    if (request.pendingCount() > 0) {
      headRow.getChildren().add(FBadge.of(
          I18n.get(I18nKeys.UI_QUESTION_PENDING_MORE, request.pendingCount()), FBadge.Variant.MUTED));
    }
    return headRow;
  }

  /**
   * 正文：提问文案 + 字段列表。
   *
   * @return 正文节点
   */
  private Node body() {
    VBox body = new VBox();
    body.getStyleClass().add("fx-approval-body");

    if (!request.question().isBlank()) {
      Label question = new Label(request.question());
      question.getStyleClass().add("fx-approval-question-text");
      question.setWrapText(true);
      body.getChildren().add(question);
    }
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

    if (!ui.options.isEmpty()) {
      FFlex options = FFlex.row().gap(8).align(FFlex.Align.CENTER);
      options.getStyleClass().add("fx-approval-field-options");
      for (FButton button : ui.optionButtons) {
        options.getChildren().add(button);
      }
      row.getChildren().add(options);
    }
    if (ui.field.allowsCustomAnswer()) {
      FTextField custom = new FTextField();
      custom.getStyleClass().add("f-text-field");
      custom.getStyleClass().add("fx-approval-field-custom");
      custom.setPromptText(I18n.get(I18nKeys.UI_QUESTION_CUSTOM));
      custom.textProperty().addListener((obs, oldValue, newValue) -> ui.setCustom(newValue));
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

    FButton answer = FButton.of(I18n.get(I18nKeys.UI_QUESTION_ANSWER), FButton.Variant.PRIMARY)
        .buttonHeight(30);
    answer.setDisable(!isComplete());
    answer.setOnAction(event -> answerHandler.answer(request, collectAnswer()));
    answer.setAccessibleText(I18n.get(I18nKeys.UI_QUESTION_ANSWER));

    FFlex footRow = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    footRow.add(cancel, FFlex.spacer(), answer);
    footRow.getStyleClass().add("fx-approval-foot");
    return footRow;
  }

  /**
   * 是否所有必填字段都已作答。
   *
   * @return true 表示可提交
   */
  private boolean isComplete() {
    for (FieldUi ui : fieldUis) {
      if (answered(ui)) {
        continue;
      }
      if (ui.field.required()) {
        return false;
      }
    }
    return true;
  }

  /**
   * 判断单个字段是否已作答（选中选项 / 自定义文本都算）。
   *
   * @param ui 字段视图
   * @return true 表示已作答
   */
  private boolean answered(FieldUi ui) {
    if (ui.hasCustomAnswer()) {
      return true;
    }
    int count = ui.multi ? ui.selectedValues.size() : (ui.selectedValue == null ? 0 : 1);
    int needed = ui.field.neededSelections();
    return needed <= 0 || count >= needed;
  }

  /**
   * 收集字段答案内容：选中项直接以字段键回传，自定义文本以 {@code <key>_custom} 回传。
   *
   * @return 答案内容映射
   */
  private Map<String, Object> collectAnswer() {
    Map<String, Object> content = new LinkedHashMap<>();
    for (FieldUi ui : fieldUis) {
      String key = ui.field.key();
      if (ui.multi) {
        Set<String> values = ui.selectedValues;
        if (!values.isEmpty()) {
          content.put(key, new ArrayList<>(values));
        } else if (ui.hasCustomAnswer()) {
          content.put(key + "_custom", ui.customText);
        }
      } else if (ui.selectedValue != null && !ui.selectedValue.isBlank()) {
        content.put(key, ui.selectedValue);
      } else if (ui.hasCustomAnswer()) {
        content.put(key + "_custom", ui.customText);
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
    if (!answered) {
      mark.getStyleClass().add("fx-approval-result-mark-neutral");
    }

    String titleText = answered
        ? I18n.get(I18nKeys.UI_QUESTION_ANSWERED)
        : I18n.get(I18nKeys.UI_QUESTION_CANCELLED);
    Label title = new Label(titleText);
    title.getStyleClass().add("fx-approval-result-title");

    String subText = result.toolName();
    Label sub = new Label(subText);
    sub.getStyleClass().add("fx-approval-result-sub");

    VBox text = new VBox(1, title, sub);

    FFlex row = FFlex.row().gap(10).align(FFlex.Align.CENTER);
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
  private static final class FieldUi {
    /** 字段定义。 */
    private final QuestionField field;

    /** 字段可选答案；无选项时表示自由文本。 */
    private final List<QuestionOption> options;

    /** 选项按钮；无选项时为空（自由文本）。 */
    private final List<FButton> optionButtons = new ArrayList<>();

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
          FButton button = FButton.of(option.label(), FButton.Variant.DEFAULT)
              .buttonHeight(30);
          String value = option.value();
          button.setOnAction(event -> {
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
          });
          optionButtons.add(button);
        }
      }
    }

    /**
     * 是否有自定义答案文本。
     *
     * @return true 表示有文本
     */
    boolean hasCustomAnswer() {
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
     * 刷新单个字段的选项按钮选中态。
     */
    void refresh() {
      for (int index = 0; index < optionButtons.size(); index++) {
        FButton button = optionButtons.get(index);
        QuestionOption option = options.get(index);
        boolean selected = multi ? selectedValues.contains(option.value())
            : selectedValue != null && selectedValue.equals(option.value());
        button.variant(selected ? FButton.Variant.PRIMARY : FButton.Variant.DEFAULT);
      }
    }
  }
}
