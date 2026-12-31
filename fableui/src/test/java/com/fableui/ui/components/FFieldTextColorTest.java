package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.Region;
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
    FxTestHarness.startFx();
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
   * 多行输入框去掉 Modena content 的默认内边距，只保留 1px 内边距防止行首光标被 viewport 裁剪；
   * 外层 padding 相应减 1，文字总边距仍与单行输入框一样是 9px。
   */
  @Test
  void multilinePaddingMatchesTextField() throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("x");
      FTextArea area = new FTextArea("x\ny");
      VBox form = new VBox(field, area);
      FxTestHarness.scene(form, 480, 240);
      form.applyCss();
      form.layout();

      Region content = (Region) area.lookup(".content");
      assertNotNull(content, "TextArea skin should expose the content region");
      assertEquals(1.0, content.getPadding().getLeft(), 0.01,
          "content keeps a 1px inset so the caret at x=0 is not clipped by the viewport");
      assertEquals(1.0, content.getPadding().getRight(), 0.01,
          "content keeps a 1px inset on both sides");
      assertEquals(0.0, content.getPadding().getTop(), 0.01,
          "Modena content top padding must be cleared");
      assertEquals(8.0, area.getPadding().getLeft(), 0.01);
      assertEquals(area.getPadding().getLeft() + content.getPadding().getLeft(),
          field.getPadding().getLeft(), 0.01,
          "multiline and single-line inputs should share the same horizontal text inset");
      assertEquals(9.0, field.getPadding().getLeft(), 0.01);
      assertEquals(6.0, area.getPadding().getTop(), 0.01);
    });
  }

  /**
   * 渲染一个 FField 并断言其中输入框的文字颜色。
   *
   * @param enabled true 表示正常态，false 表示整块禁用
   */
  private void renderScenario(boolean enabled) throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("OpenCode");
      FTextArea area = new FTextArea("opencode\n--verbose");
      VBox form = new VBox(
          FField.of("Display name", field),
          FField.of("Arguments", area).hint("One argument per line."));
      form.setDisable(!enabled);
      FxTestHarness.scene(form, 480, 240);
      form.applyCss();
      form.layout();

      Color expected = enabled ? DARK_TEXT : DISABLED_TEXT;
      assertEquals(expected, textFillOf(field), "FTextField input text color");
      assertEquals(expected, textFillOf(area), "FTextArea input text color");

      // 标签按语义色绘制：正常态用次要文字色，整块禁用时转禁用色
      Label label = (Label) form.lookup(".f-field-label");
      assertNotNull(label, "FField should render a label");
      assertEquals(enabled ? Color.web("#A2A6B0") : DISABLED_TEXT, label.getTextFill(), "label text color");
    });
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
    assertFalse(texts.isEmpty(), "control skin should have text nodes");
    return (Color) texts.get(0).getFill();
  }
}
