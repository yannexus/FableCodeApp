package com.fableui.ui.layout;

import com.fableui.ui.testing.FxTestHarness;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link FWrapRow} 的断行、行间距、行内伸缩与对齐回归。
 */
class FWrapRowTest {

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

  /** 三个 40 宽节点在 100 宽容器里断成两行。 */
  @Test
  void wrapsIntoLines() {
    FWrapRow row = FWrapRow.of().gap(8).lineGap(4);
    Region first = box(40, 20);
    Region second = box(40, 20);
    Region third = box(40, 20);
    row.add(first, second, third);

    row.resize(100, 100);
    row.layout();

    assertEquals(0, first.getLayoutX(), 0.01);
    assertEquals(48, second.getLayoutX(), 0.01);
    assertEquals(0, third.getLayoutX(), 0.01);
    assertEquals(0, first.getLayoutY(), 0.01);
    assertEquals(24, third.getLayoutY(), 0.01);
  }

  /** prefHeight(width) 按断行后的行高与行间距累加。 */
  @Test
  void prefHeightSumsLineHeightsAndLineGap() {
    FWrapRow row = FWrapRow.of().gap(8).lineGap(4);
    row.add(box(40, 20), box(40, 20), box(40, 20));

    assertEquals(44, row.prefHeight(100), 0.01);
  }

  /** 行内多余空间按 grow 权重分配。 */
  @Test
  void growDistributesWithinLine() {
    FWrapRow row = FWrapRow.of().fillCrossAxis(false);
    Region first = flexible(40, 20);
    Region second = flexible(40, 20);
    FFlex.setGrow(first, 1);
    FFlex.setGrow(second, 1);
    row.add(first, second);

    row.resize(200, 20);
    row.layout();

    assertEquals(100, first.getWidth(), 0.01);
    assertEquals(100, second.getWidth(), 0.01);
  }

  /** 行内主轴居中。 */
  @Test
  void justifyCenterWithinLine() {
    FWrapRow row = FWrapRow.of().justify(FFlex.Justify.CENTER);
    Region child = box(40, 20);
    row.add(child);

    row.resize(100, 40);
    row.layout();

    assertEquals(30, child.getLayoutX(), 0.01);
  }

  /** 行内交叉轴居中：行高取最高子节点。 */
  @Test
  void alignCenterWithinLine() {
    FWrapRow row = FWrapRow.of().align(FFlex.Align.CENTER).fillCrossAxis(false);
    Region tall = box(40, 30);
    Region shortChild = box(40, 20);
    row.add(tall, shortChild);

    row.resize(200, 60);
    row.layout();

    assertEquals(0, tall.getLayoutY(), 0.01);
    assertEquals(5, shortChild.getLayoutY(), 0.01);
  }

  /** 逐子节点 alignSelf 覆盖行内交叉轴对齐。 */
  @Test
  void alignSelfOverridesLineAlign() {
    FWrapRow row = FWrapRow.of().align(FFlex.Align.START).fillCrossAxis(false);
    Region normal = box(40, 30);
    Region bottom = box(40, 20);
    FFlex.setAlignSelf(bottom, FFlex.Align.END);
    row.add(normal, bottom);

    row.resize(200, 60);
    row.layout();

    assertEquals(0, normal.getLayoutY(), 0.01);
    assertEquals(10, bottom.getLayoutY(), 0.01);
  }

  /** 单个子节点宽于可用宽度时收缩到可用宽度。 */
  @Test
  void singleChildShrinksToAvailableWidth() {
    FWrapRow row = FWrapRow.of();
    Region child = flexible(200, 20);
    child.setMinWidth(50);
    row.add(child);

    row.resize(100, 40);
    row.layout();

    assertEquals(100, child.getWidth(), 0.01);
  }

  /** 样式表 {@code -fx-spacing} 与 {@code -fx-line-spacing} 生效。 */
  @Test
  void cssSpacingAndLineSpacingAreApplied() {
    FWrapRow row = FWrapRow.of();
    row.add(box(20, 20), box(20, 20));
    StackPane root = new StackPane(row);
    FxTestHarness.scene(root, 200, 100);

    row.setStyle("-fx-spacing: 6; -fx-line-spacing: 5;");
    root.applyCss();

    assertEquals(6, row.getGap(), 0.01);
    assertEquals(5, row.getLineGap(), 0.01);
  }

  /** prefWidth 是单行排布的总宽。 */
  @Test
  void prefWidthSumsChildrenAndGap() {
    FWrapRow row = FWrapRow.of().gap(8);
    row.add(box(40, 20), box(40, 20), box(40, 20));

    assertEquals(136, row.prefWidth(-1), 0.01);
  }
}
