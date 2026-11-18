package com.fableui.ui.core;

import javafx.application.Platform;

/**
 * UI 线程工具（对应迁移文档决策 4：线程模型统一到 JavaFX Application Thread）。
 *
 * <p>
 * 框架与业务的一切 UI 变更都必须在 JavaFX Application Thread 上发生。本类只做两件事：
 * </p>
 *
 * <ul>
 * <li>{@link #runOnUi(Runnable)} —— 已在 UI 线程时<b>直接执行</b>，不在时才 {@code Platform.runLater}。
 * 这样从 UI 线程发起的调用不会多排一次队（排队本身还可能让「先改后读」的顺序倒过来）。</li>
 * <li>{@link #checkUiThread(String)} —— 框架内部的前置断言，开发期尽早暴露「在后台线程碰节点」的错误。</li>
 * </ul>
 *
 * <p>
 * <b>禁止</b>用本类包装「同步返回值」的取值方法：那会让调用方在 UI 线程上排队等自己，直接死锁。
 * 需要在后台线程读 UI 状态时，走 {@code Platform.runLater} + {@code Future}/{@code CountDownLatch}
 * 由调用方自己控制阻塞范围，而不是把这种模式藏进框架取值方法里。
 * </p>
 */
public final class FxThread {

  /**
   * 工具类不允许实例化。
   */
  private FxThread() {
  }

  /**
   * 判断当前线程是否为 JavaFX Application Thread。
   *
   * @return true 表示当前就在 UI 线程上。
   */
  public static boolean isUiThread() {
    return Platform.isFxApplicationThread();
  }

  /**
   * 在 UI 线程上执行动作：已在 UI 线程则立即执行，否则投递到 FX 事件队列。
   *
   * @param action 待执行动作。
   * @throws NullPointerException 动作为空时抛出（空动作通常是调用方的逻辑错误，不静默吞掉）。
   */
  public static void runOnUi(Runnable action) {
    if (action == null) {
      throw new NullPointerException("action must not be null");
    }
    if (Platform.isFxApplicationThread()) {
      action.run();
      return;
    }
    Platform.runLater(action);
  }

  /**
   * 断言当前位于 UI 线程，否则抛 {@link IllegalStateException}。
   *
   * <p>
   * 框架内部在「必须同步操作节点」的入口调用它：宁可开发期直接失败，也不要让节点在后台线程被改出一个
   * 难以复现的渲染异常。
   * </p>
   *
   * @param action 正在做的事（写进异常消息，便于定位）。
   * @throws IllegalStateException 当前不在 UI 线程时抛出。
   */
  public static void checkUiThread(String action) {
    if (!Platform.isFxApplicationThread()) {
      throw new IllegalStateException(
          "must be executed on the JavaFX Application Thread: " + action + " (current thread: " + Thread.currentThread().getName() + ")");
    }
  }
}
