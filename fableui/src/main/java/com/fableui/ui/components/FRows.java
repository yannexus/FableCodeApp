package com.fableui.ui.components;

import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

/**
 * 可点击行的「按下态」支持（原型 {@code 10-interactions.css}）。
 *
 * <p>
 * 行节点是 {@code HBox} / {@code Region}，不是 {@code ButtonBase}，所以 {@code :pressed} 不会自动置位；
 * 直接在 CSS 里写 {@code .row:pressed} 是一条死规则。这里在鼠标按下 / 抬起 / 移出时维护伪类，
 * 让 CSS 的 {@code :pressed} 真正命中。
 * </p>
 *
 * <p>
 * 复位点：{@code MOUSE_RELEASED} 与 {@code MOUSE_EXITED}。前者处理正常点击与拖出行外抬手，
 * 后者处理按下后移出（含移出窗口）——只监听抬起的写法会让行卡在深色底上。
 * 不 {@code consume()} 事件：行的点击逻辑与祖先的拖拽 / 折叠仍要继续收到事件。
 * </p>
 */
public final class FRows {

  /** 按下伪类（与 CSS 的 {@code :pressed} 同名）。 */
  private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

  /** 可点击行的通用类名，CSS 用它写按下态。 */
  public static final String ROW_CLASS = "f-row";

  /**
   * 工具类不允许实例化。
   */
  private FRows() {
  }

  /**
   * 把节点标记成「可点击行」并接上按下态。
   *
   * <p>
   * 只负责视觉反馈，不接管点击行为——原有的 {@code setOnMouseClicked} 保持不变。
   * 对只读行（例如 Git 文件行）不要调用。
   * </p>
   *
   * @param node 行节点
   * @return 传入的节点，便于链式使用
   */
  public static Node install(Node node) {
    return install(node, event -> true);
  }

  /**
   * 把节点标记成「可点击行」并接上按下态，可排除内部子控件。
   *
   * <p>
   * 子控件（例如页签关闭按钮）自己有点击反馈时，整行不应跟着进入 {@code :pressed}。
   * 过滤器只决定「是否给本行置按下态」，不消费事件，子控件仍能正常收到按下 / 抬起。
   * </p>
   *
   * @param node        行节点
   * @param pressFilter true 表示这次按下应点亮整行
   * @return 传入的节点，便于链式使用
   */
  public static Node install(Node node, java.util.function.Predicate<MouseEvent> pressFilter) {
    if (node == null || node.getStyleClass().contains(ROW_CLASS)) {
      return node;
    }
    node.getStyleClass().add(ROW_CLASS);
    // 只响应主键：右键菜单不应让整行闪一下
    node.addEventHandler(MouseEvent.MOUSE_PRESSED, event -> {
      if (event.getButton() == MouseButton.PRIMARY
          && (pressFilter == null || pressFilter.test(event))) {
        node.pseudoClassStateChanged(PRESSED, true);
      }
    });
    node.addEventHandler(MouseEvent.MOUSE_RELEASED,
        event -> node.pseudoClassStateChanged(PRESSED, false));
    node.addEventHandler(MouseEvent.MOUSE_EXITED,
        event -> node.pseudoClassStateChanged(PRESSED, false));
    return node;
  }
}
