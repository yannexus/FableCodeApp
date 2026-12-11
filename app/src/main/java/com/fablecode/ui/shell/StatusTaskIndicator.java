package com.fablecode.ui.shell;

import com.fablecode.ui.icon.LucideIcon;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.RotateTransition;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.util.Duration;

/**
 * 状态栏左侧的后台任务指示：单弧环 + 匀速旋转。
 *
 * <p>只在有后台任务（含会话恢复 / Agent 启动）时淡入并旋转；空闲时立即收起并收掉占位，
 * 让状态文字回到栏左边距，和右侧按钮的墨迹对齐。旋转挂载在离屏或隐藏时停表，不在后台空转。</p>
 */
final class StatusTaskIndicator {

  /** 一圈耗时：比会话里的 900ms 慢一点，24px 状态栏上不刺眼。 */
  private static final Duration SPIN_DURATION = Duration.millis(1100);

  /** 淡入耗时。 */
  private static final Duration FADE_DURATION = Duration.millis(120);

  /** 进行中样式类（描边换成强调色）。 */
  private static final String ACTIVE = "active";

  /** 指示器节点：12×12 视口盒，旋转绕自身中心。 */
  private final Pane node;

  /** 匀速旋转。 */
  private final RotateTransition spin;

  /** 当前是否处于任务进行中。 */
  private boolean active;

  StatusTaskIndicator() {
    node = (Pane) LucideIcon.create(LucideIcon.Glyph.LOADER_CIRCLE, 12, "fx-status-task-icon");
    node.getStyleClass().add("fx-status-task");
    node.setMouseTransparent(true);
    node.setOpacity(0);
    node.setVisible(false);
    node.setManaged(false);
    spin = new RotateTransition(SPIN_DURATION, node);
    spin.setByAngle(360);
    spin.setCycleCount(RotateTransition.INDEFINITE);
    spin.setInterpolator(Interpolator.LINEAR);
    node.visibleProperty().addListener((obs, oldValue, visible) -> syncSpin());
    node.sceneProperty().addListener((obs, oldScene, newScene) -> syncSpin());
  }

  /** 状态栏左侧插槽用的节点。 */
  Node node() {
    return node;
  }

  /**
   * 切换进行中状态：有任务时占位淡入，空闲时立即收起占位并停转。
   *
   * <p>空闲不保留空槽：留着 12+6 的空槽会把状态文字推到离左边框 30 的位置，和右侧按钮的
   * 墨迹（约 12）明显不齐。收起占位会让文字横向移动 18，但任务开始 / 结束本来就伴随文案切换，
   * 视觉上不会读成「同一句话在跳」。</p>
   *
   * @param value true 表示有后台任务
   */
  void setActive(boolean value) {
    if (value == active) {
      return;
    }
    active = value;
    if (value) {
      if (!node.getStyleClass().contains(ACTIVE)) {
        node.getStyleClass().add(ACTIVE);
      }
      node.setManaged(true);
      node.setVisible(true);
      FadeTransition fade = new FadeTransition(FADE_DURATION, node);
      fade.setFromValue(node.getOpacity());
      fade.setToValue(1);
      fade.play();
    } else {
      node.getStyleClass().remove(ACTIVE);
      node.setOpacity(0);
      node.setVisible(false);
      node.setManaged(false);
    }
    syncSpin();
  }

  /** 当前是否进行中。 */
  boolean isActive() {
    return active;
  }

  /** 旋转是否在跑（回归用）。 */
  boolean isRunning() {
    return spin.getStatus() == javafx.animation.Animation.Status.RUNNING;
  }

  /** 只有「进行中 + 已挂载 + 可见」才转，离屏或隐藏时停表。 */
  private void syncSpin() {
    boolean shouldSpin = active && node.isVisible() && node.getScene() != null;
    if (shouldSpin) {
      if (spin.getStatus() != javafx.animation.Animation.Status.RUNNING) {
        spin.play();
      }
    } else {
      spin.stop();
      node.setRotate(0);
    }
  }
}
