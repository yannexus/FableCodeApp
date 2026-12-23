package com.fableui.ui.components;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.scene.Node;
import javafx.util.Duration;

/**
 * 呼吸脉冲：目标节点透明度在 1 与 {@link FMotion#MIN_OPACITY} 之间往返。
 *
 * <p>给「思考中 / 排队 / 等待审批 / 连接中 / 取消中」这类没有实际产出的状态用；
 * 节点离开场景或被隐藏时自动停表并恢复不透明。最暗值与文字流光共用
 * {@link FMotion#SHIFT}，两种动效同屏时明暗落差一致。</p>
 */
public final class FPulse {

  /** 一次呼吸周期。 */
  private static final Duration PERIOD = Duration.millis(1100);

  /** 被呼吸的节点。 */
  private final Node target;

  /** 呼吸动画。 */
  private final FadeTransition fade;

  /** 是否处于活动状态（还需场景与可见性同时满足才会播放）。 */
  private boolean active;

  /**
   * 构造。
   *
   * @param target 被呼吸的节点
   */
  public FPulse(Node target) {
    this(target, PERIOD, FMotion.MIN_OPACITY);
  }

  /**
   * 自定义周期与最暗透明度的呼吸脉冲。
   *
   * <p>尺寸很小的状态圆点若只用 1 ↔ 0.70 的默认幅度，缩放下几乎看不出在动；
   * 调用方可传更大的明暗落差，文字类状态仍用默认构造。</p>
   *
   * @param target     被呼吸的节点
   * @param period     一次呼吸周期
   * @param minOpacity 最暗透明度（0–1）
   */
  public FPulse(Node target, Duration period, double minOpacity) {
    if (target == null) {
      throw new IllegalArgumentException("target must not be null");
    }
    if (period == null || period.lessThanOrEqualTo(Duration.ZERO)) {
      throw new IllegalArgumentException("period must be positive");
    }
    if (!Double.isFinite(minOpacity) || minOpacity < 0 || minOpacity > 1) {
      throw new IllegalArgumentException("minOpacity must be within 0..1");
    }
    this.target = target;
    fade = new FadeTransition(period, target);
    fade.setFromValue(1.0);
    fade.setToValue(minOpacity);
    fade.setAutoReverse(true);
    fade.setCycleCount(Animation.INDEFINITE);
    fade.setInterpolator(Interpolator.EASE_BOTH);
    target.sceneProperty().addListener((obs, oldScene, newScene) -> sync());
    target.visibleProperty().addListener((obs, oldValue, newValue) -> sync());
  }

  /**
   * 开关呼吸。
   *
   * @param value true 表示处于等待状态
   */
  public void setActive(boolean value) {
    if (active == value) {
      return;
    }
    active = value;
    sync();
  }

  /**
   * 是否处于活动状态。
   *
   * @return true 表示已开启
   */
  public boolean isActive() {
    return active;
  }

  /**
   * 动画是否真正在跑。
   *
   * @return true 表示正在播放
   */
  public boolean isRunning() {
    return fade.getStatus() == Animation.Status.RUNNING;
  }

  /** 按当前状态启停；停止时把透明度恢复到 1。 */
  private void sync() {
    boolean should = active && target.getScene() != null && target.isVisible();
    if (should) {
      if (fade.getStatus() != Animation.Status.RUNNING) {
        fade.play();
      }
    } else {
      fade.stop();
      target.setOpacity(1);
    }
  }
}
