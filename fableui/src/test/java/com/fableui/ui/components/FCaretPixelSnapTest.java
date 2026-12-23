package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import java.lang.reflect.Field;
import javafx.geometry.Point2D;
import javafx.scene.Parent;
import javafx.scene.control.Skin;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.VBox;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 输入框光标像素对齐回归。
 *
 * <p>
 * 原生光标是一条 1 逻辑像素竖线，但 x 坐标是排版浮点值，落在整像素与半像素上时抗锯齿结果不同，
 * 导致同一输入框内不同位置、单行框与多行框之间看起来粗细不一致。这里验证对齐后所有光标中心
 * 都落在设备像素网格上。
 * </p>
 */
class FCaretPixelSnapTest {

  /** 初始化 JavaFX 工具包。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** 单行与多行输入框在任意光标位置都应渲染成同样清晰的 1px 竖线。 */
  @Test
  void caretSnapsAcrossAllPositionsInBothInputTypes() throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("abcdefghij il1");
      FTextArea area = new FTextArea("abcdefghij\n中文 wide\n1234567890");
      VBox root = new VBox(12, field, area);
      FxTestHarness.scene(root, 600, 240);
      root.applyCss();
      root.layout();

      assertSnappedEverywhere(field, root);
      assertSnappedEverywhere(area, root);
    });
  }

  /** 容器发生小数像素位移后，光标仍要对齐到新的像素网格。 */
  @Test
  void caretFollowsFractionalParentTranslation() throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("abcdefghij");
      FTextArea area = new FTextArea("abcdefghij\nklmnop");
      VBox root = new VBox(12, field, area);
      FxTestHarness.scene(root, 600, 240);
      root.applyCss();
      root.layout();
      root.setTranslateX(0.3);
      field.requestLayout();
      area.requestLayout();
      root.applyCss();
      root.layout();

      assertCaretSnapped(field, 3);
      assertCaretSnapped(area, 3);
    });
  }

  /** 不同 DPI 缩放下都换算成整数物理像素，且中心落在对应的像素网格上。 */
  @Test
  void caretMetricsUseIntegerPhysicalWidthAtAnyScale() {
    assertEquals(1, CaretPixelSnap.physicalWidth(1.0));
    assertEquals(1, CaretPixelSnap.physicalWidth(1.25));
    assertEquals(2, CaretPixelSnap.physicalWidth(1.5));
    assertEquals(2, CaretPixelSnap.physicalWidth(2.0));

    // 1 物理像素：中心在 n + 0.5，左右边缘落在整像素边界
    assertEquals(12.5, CaretPixelSnap.snappedCenterDevice(12.2, 1), 1e-9);
    assertEquals(12.5, CaretPixelSnap.snappedCenterDevice(12.8, 1), 1e-9);
    // 2 物理像素：中心在 n + 1.0
    assertEquals(12.0, CaretPixelSnap.snappedCenterDevice(12.2, 2), 1e-9);
    assertEquals(13.0, CaretPixelSnap.snappedCenterDevice(12.8, 2), 1e-9);
  }

  /**
   * 逐个光标位置验证对齐结果。
   *
   * @param control 输入控件
   * @param root    场景根
   */
  private static void assertSnappedEverywhere(TextInputControl control, Parent root) {
    for (int i = 0; i <= control.getLength(); i++) {
      control.positionCaret(i);
      root.applyCss();
      root.layout();
      assertCaretSnapped(control, i);
    }
  }

  /**
   * 断言指定光标位置落在半像素中心（测试环境渲染缩放为 100%，1px 线宽应对齐到 n + 0.5）。
   *
   * @param control 输入控件
   * @param caret   光标位置
   */
  private static void assertCaretSnapped(TextInputControl control, int caret) {
    Path caretPath = caretPathOf(control.getSkin());
    assertNotNull(caretPath, "skin should expose caretPath");
    double localX = caretLocalX(caretPath);
    assertFalse(Double.isNaN(localX), "caret path should contain a vertical caret line");
    assertTrue(localX >= -0.001);

    Point2D center = caretPath.localToScene(localX, 0);
    double fraction = center.getX() - Math.floor(center.getX());
    assertEquals(0.5, fraction, 1e-4,
        control.getClass().getSimpleName() + " caret at " + caret
            + " should be centered on a device pixel, sceneX=" + center.getX());
    assertEquals(1.0, caretPath.getStrokeWidth(), 1e-4,
        "100% scale caret should be 1 physical pixel wide");
  }

  /**
   * 反射获取皮肤中的光标路径。
   *
   * @param skin 皮肤
   * @return 光标路径
   */
  private static Path caretPathOf(Skin<?> skin) {
    for (Class<?> type = skin.getClass(); type != null; type = type.getSuperclass()) {
      try {
        Field field = type.getDeclaredField("caretPath");
        field.setAccessible(true);
        return (Path) field.get(skin);
      } catch (NoSuchFieldException ignored) {
        // 向父类继续查找
      } catch (IllegalAccessException e) {
        throw new AssertionError(e);
      }
    }
    return null;
  }

  /**
   * 取光标路径竖线的局部 x。
   *
   * @param path 光标路径
   * @return 局部 x，无有效元素时为 NaN
   */
  private static double caretLocalX(Path path) {
    for (PathElement element : path.getElements()) {
      if (element instanceof MoveTo move) {
        return move.getX();
      }
      if (element instanceof LineTo line) {
        return line.getX();
      }
    }
    return Double.NaN;
  }
}