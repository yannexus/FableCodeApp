package com.fablecode.ui.conversation;

import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FTextField;
import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 行内提问块的 JavaFX 离屏回归：必填 / 多选 / 自定义答案。 */
class QuestionViewTest {

  /** 初始化工具包，不显示窗口。 */
  @BeforeAll
  static void startFx() throws Exception {
    FutureTask<Void> ready = new FutureTask<>(() -> null);
    try {
      Platform.startup(ready);
    } catch (IllegalStateException alreadyStarted) {
      Platform.runLater(ready);
    }
    ready.get(15, TimeUnit.SECONDS);
  }

  /** 在 JavaFX 线程执行断言，并把异常传回测试线程。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }

  /** 把提问块挂进带样式表的临时场景，保证控件皮肤与样式类可用。 */
  private static Scene mount(QuestionView view) {
    Scene scene = new Scene(new StackPane(view), 700, 500);
    for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
        "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
      scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
    }
    scene.getRoot().applyCss();
    scene.getRoot().layout();
    return scene;
  }

  /** 按文字找按钮。 */
  private static FButton button(Parent root, String text) {
    for (Node node : root.lookupAll(".f-button")) {
      if (node instanceof FButton button && text.equals(button.getText())) {
        return button;
      }
    }
    return null;
  }

  /** 按文案找选项行（radio 圆点 + 文案）并触发点击。 */
  private static void clickOption(Parent root, String label) {
    for (Node node : root.lookupAll(".fx-question-option")) {
      for (Node child : node.lookupAll(".fx-question-option-label")) {
        if (child instanceof javafx.scene.control.Label text && label.equals(text.getText())) {
          node.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
              MouseButton.PRIMARY, 1, false, false, false, false,
              true, false, false, true, false, false, null));
          return;
        }
      }
    }
    throw new AssertionError("option not found: " + label);
  }

  /** 找自定义答案输入框。 */
  private static FTextField customField(Parent root) {
    for (Node node : root.lookupAll(".fx-approval-field-custom")) {
      if (node instanceof FTextField field) {
        return field;
      }
    }
    return null;
  }

  /** 必填单选：初始不可提交，选中一项后必须解禁。 */
  @Test
  void requiredOptionEnablesAnswerAfterSelection() throws Exception {
    fx(() -> {
      QuestionRequest request = new QuestionRequest("q-1", "question", "Pick", List.of(
          new QuestionField("choice", "Pick one", "", "string",
              List.of(new QuestionOption("a", "A"), new QuestionOption("b", "B")),
              true, false, 0)), 0);
      QuestionView view = new QuestionView(request);
      mount(view);

      FButton answer = button(view, "Answer");
      assertNotNull(answer);
      assertTrue(answer.isDisabled(), "unanswered required field must disable Answer");

      clickOption(view, "A");
      assertFalse(answer.isDisabled(), "after selecting an option Answer must enable");
    });
  }

  /** 选项渲染成 radio 圆点行：点击切换 :on、单选互斥。 */
  @Test
  void optionsRenderAsRadioDotsWithSingleSelection() throws Exception {
    fx(() -> {
      QuestionRequest request = new QuestionRequest("q-radio", "question", "Pick", List.of(
          new QuestionField("choice", "Pick one", "", "string",
              List.of(new QuestionOption("a", "A"), new QuestionOption("b", "B")),
              true, false, 0)), 0);
      QuestionView view = new QuestionView(request);
      mount(view);

      List<Node> rows = List.copyOf(view.lookupAll(".fx-question-option"));
      assertEquals(2, rows.size(), "each option should be a radio row");
      assertEquals(2, view.lookupAll(".f-radio-dot").size(), "each option should host a radio dot");
      javafx.css.PseudoClass on = javafx.css.PseudoClass.getPseudoClass("on");

      Node dotA = rows.get(0).lookup(".f-radio-dot");
      Node dotB = rows.get(1).lookup(".f-radio-dot");
      assertFalse(dotA.getPseudoClassStates().contains(on));
      assertFalse(dotB.getPseudoClassStates().contains(on));

      clickOption(view, "A");
      assertTrue(dotA.getPseudoClassStates().contains(on), "selected option lights up");
      assertFalse(dotB.getPseudoClassStates().contains(on));

      clickOption(view, "B");
      assertTrue(dotB.getPseudoClassStates().contains(on), "single selection moves to B");
      assertFalse(dotA.getPseudoClassStates().contains(on), "A must be unselected (mutual exclusion)");
    });
  }

  /** 必填自由文本：输入前不可提交，输入后必须解禁。 */
  @Test
  void requiredFreeTextEnablesAnswerAfterTyping() throws Exception {
    fx(() -> {
      QuestionRequest request = new QuestionRequest("q-2", "question", "Name", List.of(
          new QuestionField("name", "Name", "", "string", List.of(), true, false, 0)), 0);
      QuestionView view = new QuestionView(request);
      mount(view);

      FButton answer = button(view, "Answer");
      FTextField input = customField(view);
      assertNotNull(input);
      assertTrue(answer.isDisabled(), "empty required text must disable Answer");

      input.setText("Ada");
      assertFalse(answer.isDisabled(), "typing a required answer must enable Answer");
    });
  }

  /** 自定义答案与已选选项同时回传，不能互相覆盖。 */
  @Test
  void submitsOptionAndCustomAnswerTogether() throws Exception {
    fx(() -> {
      AtomicReference<Map<String, Object>> submitted = new AtomicReference<>();
      QuestionRequest request = new QuestionRequest("q-3", "question", "Pick", List.of(
          new QuestionField("choice", "Pick one", "", "string",
              List.of(new QuestionOption("a", "A"), new QuestionOption("b", "B")),
              true, true, 0)), 0);
      QuestionView view = new QuestionView(request)
          .onAnswer((pending, content) -> submitted.set(content));
      mount(view);

      clickOption(view, "A");
      customField(view).setText("Other");
      button(view, "Answer").fire();

      assertNotNull(submitted.get());
      assertEquals("a", submitted.get().get("choice"));
      assertEquals("Other", submitted.get().get("choice_custom"));
    });
  }

  /** 无选项的自由文本字段没有派生键：答案必须写到字段键本身。 */
  @Test
  void submitsFreeTextUnderFieldKey() throws Exception {
    fx(() -> {
      AtomicReference<Map<String, Object>> submitted = new AtomicReference<>();
      QuestionRequest request = new QuestionRequest("q-5", "question", "Name", List.of(
          new QuestionField("name", "Name", "", "string", List.of(), true, false, 0)), 0);
      QuestionView view = new QuestionView(request)
          .onAnswer((pending, content) -> submitted.set(content));
      mount(view);

      customField(view).setText("Ada");
      button(view, "Answer").fire();

      assertNotNull(submitted.get());
      assertEquals("Ada", submitted.get().get("name"));
      assertFalse(submitted.get().containsKey("name_custom"));
    });
  }

  /** 多选的自定义答案以派生键回传，选项仍保留在数组里。 */
  @Test
  void multiselectAppendsCustomAnswer() throws Exception {
    fx(() -> {
      AtomicReference<Map<String, Object>> submitted = new AtomicReference<>();
      QuestionRequest request = new QuestionRequest("q-6", "question", "Tags", List.of(
          new QuestionField("tags", "Tags", "", "multiselect",
              List.of(new QuestionOption("x", "X"), new QuestionOption("y", "Y")),
              true, true, 1)), 0);
      QuestionView view = new QuestionView(request)
          .onAnswer((pending, content) -> submitted.set(content));
      mount(view);

      clickOption(view, "X");
      customField(view).setText("other tag");
      button(view, "Answer").fire();

      assertNotNull(submitted.get());
      assertEquals(List.of("x"), submitted.get().get("tags"));
      assertEquals("other tag", submitted.get().get("tags_custom"));
    });
  }

  /** 多选按 minItems 校验：选够数量前 Answer 保持禁用。 */
  @Test
  void multiselectEnforcesMinItems() throws Exception {
    fx(() -> {
      QuestionRequest request = new QuestionRequest("q-4", "question", "Tags", List.of(
          new QuestionField("tags", "Tags", "", "multiselect",
              List.of(new QuestionOption("x", "X"), new QuestionOption("y", "Y"),
                  new QuestionOption("z", "Z")),
              true, false, 2)), 0);
      QuestionView view = new QuestionView(request);
      mount(view);

      FButton answer = button(view, "Answer");
      assertTrue(answer.isDisabled(), "no selection must disable Answer");

      clickOption(view, "X");
      assertTrue(answer.isDisabled(), "one of two required selections must stay disabled");

      clickOption(view, "Y");
      assertFalse(answer.isDisabled(), "meeting minItems must enable Answer");
    });
  }

  /** 不再重复展示 Agent 的整条提问文案（例如 elicitation message 为 `Questions`）。 */
  @Test
  void overallQuestionMessageIsNotRendered() throws Exception {
    fx(() -> {
      QuestionRequest request = new QuestionRequest("q-msg", "question", "Questions", List.of(
          new QuestionField("choice", "Pick one", "", "string",
              List.of(new QuestionOption("a", "A")), true, false, 0)), 0);
      QuestionView view = new QuestionView(request);
      mount(view);

      assertTrue(view.lookupAll(".fx-approval-question-text").isEmpty(),
          "the whole elicitation message must not be rendered above the fields");
      assertEquals("Pick one", ((javafx.scene.control.Label) view
          .lookup(".fx-approval-field-title")).getText(), "field titles still render");
    });
  }

  /** 结果行没有副标题时，标题必须仍在行内垂直居中。 */
  @Test
  void resultRowCentersTitleWhenSubtitleIsBlank() throws Exception {
    fx(() -> {
      Node row = QuestionView.result(new QuestionResult("", "", true));
      // 真实会话里结果行由 VBox 按首选高度排布；用 StackPane 会被拉满高度。
      Scene scene = new Scene(new javafx.scene.layout.VBox(row), 700, 200);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      scene.getRoot().applyCss();
      scene.getRoot().layout();

      assertTrue(row.lookupAll(".fx-approval-result-sub").isEmpty(),
          "blank subtitle must not occupy a line");
      Node title = row.lookup(".fx-approval-result-title");
      double rowCenter = row.localToScene(row.getLayoutBounds()).getCenterY();
      double titleCenter = title.localToScene(title.getLayoutBounds()).getCenterY();
      assertTrue(Math.abs(rowCenter - titleCenter) <= 1.5,
          "title center " + titleCenter + " must align with row center " + rowCenter);
    });
  }

  /** 可选多选一旦作答，也要满足 minItems，不能把半截答案发给 Agent。 */
  @Test
  void optionalMultiselectStillEnforcesMinItems() throws Exception {
    fx(() -> {
      QuestionRequest request = new QuestionRequest("q-7", "question", "Tags", List.of(
          new QuestionField("tags", "Tags", "", "multiselect",
              List.of(new QuestionOption("x", "X"), new QuestionOption("y", "Y")),
              false, false, 2)), 0);
      QuestionView view = new QuestionView(request);
      mount(view);

      FButton answer = button(view, "Answer");
      assertFalse(answer.isDisabled(), "empty optional field must allow submit");

      clickOption(view, "X");
      assertTrue(answer.isDisabled(), "partial selection below minItems must disable Answer");

      clickOption(view, "Y");
      assertFalse(answer.isDisabled(), "meeting minItems must enable Answer");
    });
  }
}
