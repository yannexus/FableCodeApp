package com.fablecode.ui.components;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Scale;

/**
 * 框架内部的最小图标绘制器：把 24 栅格折线按目标边长缩放。
 *
 * <p>
 * 框架不内置图标集（图标资源属于应用层，见 {@code docs/HANDOFF.md} §2），但页签关闭叉与状态行
 * 展开箭头是控件自身的 chrome —— 不自带就只能由调用方注入，否则换一套图标资源后控件画不出来。
 * 这里只画这两处需要的折线，不做通用 SVG 解析。
 * </p>
 *
 * <p>
 * 缩放与视口盒的处理照搬图标资源层的做法：节点自身的 {@code Scale} 不计入 {@code layoutBounds}，
 * 必须再套一个定尺寸 {@code Pane}，否则图标会向左上偏约 2px（HB-025 / HB-015）。
 * 图元也用 {@link Path} 而不是 {@code SVGPath}：与图标资源层同一条渲染路径，栅格化结果一致。
 * </p>
 */
final class IconPaths {

  /** 24 栅格下的描边宽度（与原型 {@code .ic} 的 {@code stroke-width:1.75} 一致）。 */
  private static final double STROKE = 1.75;

  /** 工具类不允许实例化。 */
  private IconPaths() {
  }

  /**
   * 造一个定尺寸的图标节点。
   *
   * @param size       目标边长
   * @param styleClass 图元上的样式类（决定描边色），可为 null
   * @param polylines  24 栅格下的折线，每条为 {@code x1,y1,x2,y2,…}
   * @return 图标节点
   */
  static Node create(double size, String styleClass, double[]... polylines) {
    Group group = new Group();
    for (double[] points : polylines) {
      Path shape = new Path();
      shape.getElements().add(new MoveTo(points[0], points[1]));
      for (int i = 2; i + 1 < points.length; i += 2) {
        shape.getElements().add(new LineTo(points[i], points[i + 1]));
      }
      shape.setFill(Color.TRANSPARENT);
      shape.setStrokeWidth(STROKE);
      shape.setStrokeLineCap(StrokeLineCap.ROUND);
      shape.setStrokeLineJoin(StrokeLineJoin.ROUND);
      if (styleClass != null) {
        shape.getStyleClass().add(styleClass);
      }
      group.getChildren().add(shape);
    }
    group.getTransforms().add(new Scale(size / 24.0, size / 24.0));

    Pane viewport = new Pane(group);
    viewport.setMinSize(size, size);
    viewport.setPrefSize(size, size);
    viewport.setMaxSize(size, size);
    viewport.setMouseTransparent(true);
    return viewport;
  }
}
