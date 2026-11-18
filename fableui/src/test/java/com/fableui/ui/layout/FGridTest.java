package com.fableui.ui.layout;

import com.fableui.ui.testing.FxTestHarness;
import javafx.geometry.Pos;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link FGrid} 的列宽权重、行列间距、跨列、行高与单元格对齐回归。
 */
class FGridTest {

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

  /** 可拉伸节点。 */
  private static Region flexible(double prefWidth, double prefHeight) {
    Region region = new Region();
    region.setMinSize(0, 0);
    region.setPrefSize(prefWidth, prefHeight);
    region.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    return region;
  }

  /** 2×2 网格的位置与行列间距。 */
  @Test
  void twoByTwoGridPositions() {
    FGrid grid = FGrid.of(2).gap(8);
    Region first = box(40, 20);
    Region second = box(40, 20);
    Region third = box(40, 20);
    Region fourth = box(40, 20);
    grid.add(first, 0, 0);
    grid.add(second, 0, 1);
    grid.add(third, 1, 0);
    grid.add(fourth, 1, 1);

    grid.resize(100, 100);
    grid.layout();

    assertEquals(0, first.getLayoutX(), 0.01);
    assertEquals(54, second.getLayoutX(), 0.01);
    assertEquals(0, third.getLayoutX(), 0.01);
    assertEquals(54, fourth.getLayoutX(), 0.01);
    assertEquals(0, first.getLayoutY(), 0.01);
    assertEquals(28, third.getLayoutY(), 0.01);
  }

  /** 权重列把剩余宽度按 1:3 分配。 */
  @Test
  void weightedColumnsFillWidth() {
    FGrid grid = FGrid.of(2).columnWeights(1, 3);
    Region first = flexible(40, 20);
    Region second = flexible(40, 20);
    grid.add(first, 0, 0);
    grid.add(second, 0, 1);

    grid.resize(200, 100);
    grid.layout();

    assertEquals(70, first.getWidth(), 0.01);
    assertEquals(130, second.getWidth(), 0.01);
  }

  /** 行高取该行最高子节点。 */
  @Test
  void rowHeightIsMaxChild() {
    FGrid grid = FGrid.of(1).gap(8);
    Region shortChild = box(40, 20);
    Region tall = box(40, 30);
    grid.add(shortChild, 0, 0);
    grid.add(tall, 1, 0);

    grid.resize(100, 100);
    grid.layout();

    assertEquals(20, shortChild.getHeight(), 0.01);
    assertEquals(30, tall.getHeight(), 0.01);
    assertEquals(28, tall.getLayoutY(), 0.01);
  }

  /** 跨两列的单元格拿到两列加中间间距的宽度。 */
  @Test
  void columnSpanUsesCombinedWidth() {
    FGrid grid = FGrid.of(2).gap(8);
    Region spanning = flexible(40, 20);
    grid.add(spanning, 0, 0, 1, 2);

    grid.resize(100, 100);
    grid.layout();

    assertEquals(100, spanning.getWidth(), 0.01);
  }

  /** 单元格对齐在跨列区域内居中。 */
  @Test
  void cellAlignmentCenters() {
    FGrid grid = FGrid.of(2);
    Region tall = box(40, 60);
    Region small = box(40, 20);
    FGrid.setAlignment(small, Pos.CENTER);
    grid.add(tall, 0, 0);
    grid.add(small, 0, 1);

    grid.resize(200, 100);
    grid.layout();

    assertEquals(130, small.getLayoutX(), 0.01);
    assertEquals(20, small.getLayoutY(), 0.01);
  }

  /** fillWidth=false 时保留 pref 宽。 */
  @Test
  void fillWidthFalseUsesPrefWidth() {
    FGrid grid = FGrid.of(1);
    Region child = box(40, 20);
    FGrid.setFillWidth(child, false);
    grid.add(child, 0, 0);

    grid.resize(100, 100);
    grid.layout();

    assertEquals(40, child.getWidth(), 0.01);
  }

  /** CSS `-fx-hgap` / `-fx-vgap` 生效。 */
  @Test
  void cssGapsAreApplied() {
    FGrid grid = FGrid.of(2);
    grid.add(box(20, 20), 0, 0);
    grid.add(box(20, 20), 0, 1);
    StackPane root = new StackPane(grid);
    FxTestHarness.scene(root, 200, 100);

    grid.setStyle("-fx-hgap: 6; -fx-vgap: 4;");
    root.applyCss();

    assertEquals(6, grid.getColumnGap(), 0.01);
    assertEquals(4, grid.getRowGap(), 0.01);
  }

  /** prefHeight(width) 按最终列宽与行高累加。 */
  @Test
  void prefHeightForWidth() {
    FGrid grid = FGrid.of(2).gap(8);
    grid.add(box(40, 20), 0, 0);
    grid.add(box(40, 20), 0, 1);
    grid.add(box(40, 20), 1, 0);
    grid.add(box(40, 20), 1, 1);

    assertEquals(48, grid.prefHeight(200), 0.01);
  }

  /** 从父节点移除后可以重新加入别的单元格。 */
  @Test
  void removedNodeCanBeAddedAgain() {
    FGrid grid = FGrid.of(2);
    Region child = box(20, 20);
    grid.add(child, 0, 0);
    grid.getChildren().remove(child);
    grid.add(child, 1, 1);

    grid.resize(100, 100);
    grid.layout();

    assertEquals(40, child.getLayoutX(), 0.01);
  }
}
