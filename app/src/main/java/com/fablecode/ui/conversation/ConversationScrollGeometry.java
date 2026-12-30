package com.fablecode.ui.conversation;

import java.util.Arrays;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.ScrollPane;

/** 会话滚动几何与滚动条命中判定的纯辅助方法。 */
final class ConversationScrollGeometry {

  private ConversationScrollGeometry() {
  }

  /** 判定「已到底」的像素容差：滚动条贴底与 vvalue 的亚像素误差不应让按钮误出现。 */
  static final double BOTTOM_TOLERANCE_PX = 2;

  /** 视口上下各多物化的行数，抵消滚动过程中的测量/吸附抖动。 */
  static final int WINDOW_OVERSCAN_ROWS = 6;

  /** 在行顶坐标数组中查找位置所在行。 */
  static int rowAt(double[] coordinates, double position) {
    int index = Arrays.binarySearch(coordinates, position);
    return Math.clamp(index < 0 ? -index - 2 : index, 0, coordinates.length - 2);
  }

  /** 从抓住的位置向两端映射，重新抓住滑块时不会改变当前阅读位置。 */
  static double dragOffset(double ratio, double startRatio, double startOffset, double range) {
    if (ratio < startRatio) {
      return startOffset * ratio / startRatio;
    }
    if (ratio > startRatio) {
      return startOffset + (range - startOffset)
          * (ratio - startRatio) / (1 - startRatio);
    }
    return startOffset;
  }

  /** 事件目标是否落在指定 ScrollPane 的纵向滚动条上（含滑块与轨道）。 */
  static boolean isOnVerticalScrollBar(Object target, ScrollPane scroll) {
    for (Node node = target instanceof Node candidate ? candidate : null;
         node != null && node != scroll; node = node.getParent()) {
      if (node instanceof ScrollBar bar) {
        return bar.getParent() == scroll && bar.getOrientation() == Orientation.VERTICAL;
      }
    }
    return false;
  }
}
