package com.fableui.ui.layout;

import com.fableui.ui.testing.FxTestHarness;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link FFlex} 的测量、伸缩分配、对齐与 CSS 间距回归。
 */
class FFlexTest {

  /** 初始化 JavaFX 工具包，不显示窗口。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** 固定尺寸节点。 */
  private static Region box(double width, double height) {
    Region region = new Region();
    region.setMinSize(width, height);
    region.setPrefSize(width, height);
    region.setMaxSize(width, height);
    return region;
  }

  /** 可伸缩节点：最小 0、给定 pref、最大无限。 */
  private static Region flexible(double prefWidth, double prefHeight) {
    Region region = new Region();
    region.setMinSize(0, 0);
    region.setPrefSize(prefWidth, prefHeight);
    region.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    return region;
  }

  /** 行容器：pref 宽 = 子节点 pref 之和 + 间距；pref 高 = 最高子节点。 */
  @Test
  void rowSumsPrefWidthAndGap() {
    FFlex row = FFlex.row().gap(8);
    row.add(box(40, 20), box(40, 20));

    assertEquals(88, row.prefWidth(-1), 0.01);
    assertEquals(20, row.prefHeight(-1), 0.01);
  }

  /** 列容器：pref 高 = 子节点 pref 之和 + 间距；pref 宽 = 最宽子节点。 */
  @Test
  void columnSumsPrefHeightAndGap() {
    FFlex column = FFlex.column().gap(6);
    column.add(box(40, 30), box(60, 30));

    assertEquals(66, column.prefHeight(-1), 0.01);
    assertEquals(60, column.prefWidth(-1), 0.01);
  }

  /** 多余空间按 grow 权重分配。 */
  @Test
  void growDistributesExtraByWeight() {
    FFlex row = FFlex.row().fillCrossAxis(false);
    Region first = flexible(40, 20);
    Region second = flexible(40, 20);
    FFlex.setGrow(first, 1);
    FFlex.setGrow(second, 3);
    row.add(first, second);

    row.resize(200, 20);
    row.layout();

    assertEquals(70, first.getWidth(), 0.01);
    assertEquals(130, second.getWidth(), 0.01);
    assertEquals(0, first.getLayoutX(), 0.01);
    assertEquals(70, second.getLayoutX(), 0.01);
  }

  /** 空间不足时按 shrink 权重收缩，并停在 min。 */
  @Test
  void shrinkRespectsMinWidth() {
    FFlex row = FFlex.row().fillCrossAxis(false);
    Region first = box(50, 20);
    Region second = box(50, 20);
    first.setMinWidth(20);
    second.setMinWidth(20);
    row.add(first, second);

    row.resize(60, 20);
    row.layout();

    assertEquals(30, first.getWidth(), 0.01);
    assertEquals(30, second.getWidth(), 0.01);
  }

  /** grow 达到 max 后，剩余空间继续分给其它子节点。 */
  @Test
  void growStopsAtMaxWidth() {
    FFlex row = FFlex.row().fillCrossAxis(false);
    Region capped = flexible(40, 20);
    capped.setMaxWidth(60);
    Region rest = flexible(40, 20);
    FFlex.setGrow(capped, 1);
    FFlex.setGrow(rest, 1);
    row.add(capped, rest);

    row.resize(200, 20);
    row.layout();

    assertEquals(60, capped.getWidth(), 0.01);
    assertEquals(140, rest.getWidth(), 0.01);
  }

  /** 列容器按高度堆叠，交叉轴按对齐方式定位。 */
  @Test
  void columnStacksVertically() {
    FFlex column = FFlex.column().gap(6).fillCrossAxis(false).align(FFlex.Align.START);
    Region first = box(40, 30);
    Region second = box(40, 30);
    column.add(first, second);

    column.resize(100, 200);
    column.layout();

    assertEquals(0, first.getLayoutY(), 0.01);
    assertEquals(36, second.getLayoutY(), 0.01);
    assertEquals(30, first.getHeight(), 0.01);
    assertEquals(40, first.getWidth(), 0.01);
  }

  /** 主轴居中、交叉轴靠终点。 */
  @Test
  void justifyCenterAndAlignEnd() {
    FFlex row = FFlex.row().fillCrossAxis(false)
        .justify(FFlex.Justify.CENTER).align(FFlex.Align.END);
    Region child = box(40, 20);
    row.add(child);

    row.resize(200, 100);
    row.layout();

    assertEquals(80, child.getLayoutX(), 0.01);
    assertEquals(80, child.getLayoutY(), 0.01);
  }

  /** 主轴 space-between 把剩余空间只放在子节点之间。 */
  @Test
  void spaceBetweenDistributesOnlyBetweenChildren() {
    FFlex row = FFlex.row().fillCrossAxis(false).justify(FFlex.Justify.SPACE_BETWEEN);
    Region first = box(40, 20);
    Region second = box(40, 20);
    row.add(first, second);

    row.resize(200, 20);
    row.layout();

    assertEquals(0, first.getLayoutX(), 0.01);
    assertEquals(160, second.getLayoutX(), 0.01);
  }

  /** 逐子节点 alignSelf 覆盖容器交叉轴对齐。 */
  @Test
  void alignSelfOverridesContainerAlign() {
    FFlex row = FFlex.row().fillCrossAxis(false).align(FFlex.Align.START);
    Region normal = box(40, 20);
    Region bottom = box(40, 20);
    FFlex.setAlignSelf(bottom, FFlex.Align.END);
    row.add(normal, bottom);

    row.resize(200, 100);
    row.layout();

    assertEquals(0, normal.getLayoutY(), 0.01);
    assertEquals(80, bottom.getLayoutY(), 0.01);
  }

  /** 样式表 {@code -fx-spacing} 驱动间距；代码 set 之后不再被 CSS 打回。 */
  @Test
  void cssSpacingIsAppliedAndCodeSetWins() {
    FFlex row = FFlex.row();
    row.add(box(20, 20), box(20, 20));
    StackPane root = new StackPane(row);
    FxTestHarness.scene(root, 200, 100);

    row.setStyle("-fx-spacing: 12;");
    root.applyCss();
    assertEquals(12, row.getGap(), 0.01);

    row.setGap(4);
    root.applyCss();
    assertEquals(4, row.getGap(), 0.01);
  }

  /** 弹性占位节点吃掉全部剩余空间。 */
  @Test
  void spacerConsumesRemainingSpace() {
    FFlex row = FFlex.row().fillCrossAxis(false);
    Region first = box(40, 20);
    Region spacer = FFlex.spacer();
    Region last = box(40, 20);
    row.add(first, spacer, last);

    row.resize(200, 20);
    row.layout();

    assertEquals(40, first.getWidth(), 0.01);
    assertEquals(120, spacer.getWidth(), 0.01);
    assertEquals(40, last.getWidth(), 0.01);
  }

  /** 重复布局结果稳定，不出现正反馈抖动。 */
  @Test
  void repeatedLayoutIsStable() {
    FFlex row = FFlex.row().gap(8);
    Region first = flexible(40, 20);
    Region second = flexible(40, 20);
    FFlex.setGrow(first, 1);
    FFlex.setGrow(second, 2);
    row.add(first, second);

    row.resize(200, 40);
    row.layout();
    double firstWidth = first.getWidth();
    double secondWidth = second.getWidth();

    row.layout();
    assertEquals(firstWidth, first.getWidth(), 0.01);
    assertEquals(secondWidth, second.getWidth(), 0.01);
  }

  /** 单 grow 子节点、交叉轴居中的场景与 HBox 逐项等价。 */
  @Test
  void matchesHBoxForGrowAndCenterAlignment() {
    HBox hbox = new HBox(8);
    Region hbFirst = flexible(40, 20);
    Region hbSecond = box(40, 20);
    hbox.getChildren().addAll(hbFirst, hbSecond);
    hbox.setAlignment(Pos.CENTER_LEFT);
    HBox.setHgrow(hbFirst, Priority.ALWAYS);
    layoutInScene(hbox, 200, 40);

    FFlex flex = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    Region fxFirst = flexible(40, 20);
    Region fxSecond = box(40, 20);
    flex.add(fxFirst, fxSecond);
    FFlex.setGrow(fxFirst, 1);
    layoutInScene(flex, 200, 40);

    assertSameGeometry(hbFirst, fxFirst);
    assertSameGeometry(hbSecond, fxSecond);
  }

  /** 单 grow 子节点、交叉轴靠起点的场景与 VBox 逐项等价。 */
  @Test
  void matchesVBoxForGrowAndStartAlignment() {
    VBox vbox = new VBox(6);
    Region vbFirst = flexible(40, 20);
    Region vbSecond = box(40, 20);
    vbox.getChildren().addAll(vbFirst, vbSecond);
    vbox.setAlignment(Pos.TOP_LEFT);
    VBox.setVgrow(vbFirst, Priority.ALWAYS);
    layoutInScene(vbox, 200, 120);

    FFlex flex = FFlex.column().gap(6).align(FFlex.Align.START);
    Region fxFirst = flexible(40, 20);
    Region fxSecond = box(40, 20);
    flex.add(fxFirst, fxSecond);
    FFlex.setGrow(fxFirst, 1);
    layoutInScene(flex, 200, 120);

    assertSameGeometry(vbFirst, fxFirst);
    assertSameGeometry(vbSecond, fxSecond);
  }

  /** 无 grow、HBox CENTER_LEFT（水平靠左、垂直居中）的场景逐项等价。 */
  @Test
  void matchesHBoxCenterLeftWithoutGrow() {
    HBox hbox = new HBox(8);
    Region hbChild = box(40, 20);
    hbox.getChildren().add(hbChild);
    hbox.setAlignment(Pos.CENTER_LEFT);
    layoutInScene(hbox, 200, 100);

    FFlex flex = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    Region fxChild = box(40, 20);
    flex.add(fxChild);
    layoutInScene(flex, 200, 100);

    assertSameGeometry(hbChild, fxChild);
  }

  /** 子节点高于交叉轴可用空间时，居中仍允许负偏移，与 HBox 一致。 */
  @Test
  void matchesHBoxWhenCenteredChildOverflowsCrossAxis() {
    HBox hbox = new HBox();
    Region hbChild = box(40, 24);
    hbox.getChildren().add(hbChild);
    hbox.setAlignment(Pos.CENTER_LEFT);
    layoutInScene(hbox, 100, 19);

    FFlex flex = FFlex.row().align(FFlex.Align.CENTER);
    Region fxChild = box(40, 24);
    flex.add(fxChild);
    layoutInScene(flex, 100, 19);

    assertSameGeometry(hbChild, fxChild);
  }

  /** 换行文本在给定宽度下的 prefHeight 与 HBox 一致（测量阶段先分配宽度再测高）。 */
  @Test
  void wrappingChildPrefHeightMatchesHBox() {
    String longText = "The quick brown fox jumps over the lazy dog and keeps running for a while.";
    Label hbText = new Label(longText);
    hbText.setWrapText(true);
    Label hbShort = new Label("OK");
    HBox hbox = new HBox(8, hbText, hbShort);
    hbox.setFillHeight(false);
    double hbPref = hbox.prefHeight(140);

    Label fxText = new Label(longText);
    fxText.setWrapText(true);
    Label fxShort = new Label("OK");
    FFlex flex = FFlex.row().gap(8).fillCrossAxis(false);
    flex.add(fxText, fxShort);
    double fxPref = flex.prefHeight(140);

    assertEquals(hbPref, fxPref, 0.01);
  }

  /** 把节点放进铺满场景的 StackPane，触发一次真实布局。 */
  private static void layoutInScene(Region node, double width, double height) {
    StackPane root = new StackPane(node);
    Scene scene = FxTestHarness.scene(root, width, height);
    scene.getRoot().applyCss();
    scene.getRoot().layout();
  }

  /** 断言两个节点的几何完全一致。 */
  private static void assertSameGeometry(Region expected, Region actual) {
    assertEquals(expected.getLayoutX(), actual.getLayoutX(), 0.01);
    assertEquals(expected.getLayoutY(), actual.getLayoutY(), 0.01);
    assertEquals(expected.getWidth(), actual.getWidth(), 0.01);
    assertEquals(expected.getHeight(), actual.getHeight(), 0.01);
  }
}
