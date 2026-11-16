package com.fablecode.ui.components;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 深色主题表单项回归：FField 里的输入控件实际输入文字不能回落成黑色。
 *
 * <p>
 * 早前的选择器 `.f-field:disabled .f-field-label`（祖先带伪类的后代选择器）会让 JavaFX
 * 跳过同一子树里 TextInputControl 皮肤级属性的应用：字段的 background / padding 正常，
 * 但 `-fx-text-fill`、`-fx-prompt-text-fill` 全部回落到默认值，于是深色底上出现黑字
 * （弹窗表单里最明显，因为那里每个输入框都套着 FField）。
 * </p>
 *
 * <p>
 * 所以这里不能只测孤立控件（那种测法在缺陷存在时也会通过），必须连同标签一起构造
 * 真实的字段结构。
 * </p>
 */
class FFieldTextColorTest {

  /** 深色主题主文字色，来源于 theme-dark.css。 */
  private static final Color DARK_TEXT = Color.web("#E6E7EA");

  /** 深色主题禁用文字色，来源于 theme-dark.css。 */
  private static final Color DISABLED_TEXT = Color.web("#71757F");

  /** 初始化 JavaFX 工具包，不显示窗口。 */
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

  /** 字段结构里的单行 / 多行输入框都用主文字色绘制已输入内容。 */
  @Test
  void fieldTextUsesDarkThemePrimaryColor() throws Exception {
    renderScenario(true);
  }

  /** 整块禁用时输入文字转成禁用色，而不是回落到黑色。 */
  @Test
  void disabledFieldTextUsesDisabledColor() throws Exception {
    renderScenario(false);
  }

  /**
   * 渲染一个 FField 并断言其中输入框的文字颜色。
   *
   * @param enabled true 表示正常态，false 表示整块禁用
   */
  private void renderScenario(boolean enabled) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      FTextField field = new FTextField("OpenCode");
      FTextArea area = new FTextArea("opencode\n--verbose");
      VBox form = new VBox(
          FField.of("Display name", field),
          FField.of("Arguments", area).hint("One argument per line."));
      form.setDisable(!enabled);
      Scene scene = new Scene(form, 480, 240);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css")) {
        scene.getStylesheets().add(getClass().getResource("/com/fablecode/ui/" + path).toExternalForm());
      }
      form.applyCss();
      form.layout();

      Color expected = enabled ? DARK_TEXT : DISABLED_TEXT;
      assertEquals(expected, textFillOf(field), "FTextField 输入文字颜色");
      assertEquals(expected, textFillOf(area), "FTextArea 输入文字颜色");

      // 标签按语义色绘制：正常态用次要文字色，整块禁用时转禁用色
      Label label = (Label) form.lookup(".f-field-label");
      assertNotNull(label, "FField 必须渲染出标签");
      assertEquals(enabled ? Color.web("#A2A6B0") : DISABLED_TEXT, label.getTextFill(), "标签文字颜色");
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }

  /**
   * 取控件皮肤里实际绘制文字的那个 Text 节点的颜色。
   *
   * @param control 输入控件
   * @return 文字颜色
   */
  private static Color textFillOf(TextInputControl control) {
    List<Text> texts = control.lookupAll(".text").stream()
        .filter(Text.class::isInstance)
        .map(Text.class::cast)
        .toList();
    assertFalse(texts.isEmpty(), "控件皮肤必须存在文本节点");
    return (Color) texts.get(0).getFill();
  }
}
