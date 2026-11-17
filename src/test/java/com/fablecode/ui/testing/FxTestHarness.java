package com.fablecode.ui.testing;

import com.fablecode.ui.core.FxStrings;
import com.fablecode.ui.core.FxTestMode;
import com.fablecode.ui.theme.FxTheme;
import com.fablecode.ui.theme.FxThemes;
import java.util.Objects;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;

/**
 * 组件测试基座：JavaFX 启动、线程切换、带主题的场景。
 *
 * <p>
 * 组件测试不应该各自复制 {@code Platform.startup} 与样式表路径。这里把三件事收在一处：
 * </p>
 *
 * <ul>
 *   <li>{@link #startFx()} —— 幂等启动工具包，不显示窗口；</li>
 *   <li>{@link #run(Runnable)} / {@link #call(Supplier)} —— 在 JavaFX 线程执行断言，异常回传测试线程；</li>
 *   <li>{@link #scene(Parent, double, double)} —— 建场景并装上框架主题（token → 排版 → 组件 → 主题覆盖）。</li>
 * </ul>
 *
 * <p>
 * 应用页面样式（{@code pages/*.css}）不在这里装：组件测试只应依赖框架主题，
 * 需要页面样式的测试由应用侧自行追加，这正是解耦的验收点之一。
 * </p>
 */
public final class FxTestHarness {

  /** 等待 JavaFX 线程的超时秒数。 */
  private static final long TIMEOUT_SECONDS = 15;

  /** 工具类不允许实例化。 */
  private FxTestHarness() {
  }

  /**
   * 启动 JavaFX 工具包（幂等，不显示窗口）。
   *
   * @throws Exception 启动超时或线程异常
   */
  public static void startFx() throws Exception {
    FutureTask<Void> ready = new FutureTask<>(() -> null);
    try {
      Platform.startup(ready);
    } catch (IllegalStateException alreadyStarted) {
      Platform.runLater(ready);
    }
    ready.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
  }

  /**
   * 在 JavaFX 线程执行动作并等待完成。
   *
   * @param action 待执行动作
   * @throws Exception 动作抛出的异常或等待超时
   */
  public static void run(Runnable action) throws Exception {
    call(() -> {
      action.run();
      return null;
    });
  }

  /**
   * 在 JavaFX 线程取值并等待结果。
   *
   * @param action 取值动作
   * @param <T>    返回值类型
   * @return 动作结果
   * @throws Exception 动作抛出的异常或等待超时
   */
  public static <T> T call(Supplier<T> action) throws Exception {
    Objects.requireNonNull(action, "action");
    FutureTask<T> task = new FutureTask<>(action::get);
    Platform.runLater(task);
    return task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
  }

  /**
   * 新建场景并安装内置暗色主题。
   *
   * @param root   场景根
   * @param width  宽
   * @param height 高
   * @return 已装主题的场景
   */
  public static Scene scene(Parent root, double width, double height) {
    return scene(root, width, height, FxThemes.dark());
  }

  /**
   * 新建场景并安装指定主题。
   *
   * @param root   场景根
   * @param width  宽
   * @param height 高
   * @param theme  主题
   * @return 已装主题的场景
   */
  public static Scene scene(Parent root, double width, double height, FxTheme theme) {
    Objects.requireNonNull(root, "root");
    Objects.requireNonNull(theme, "theme");
    Scene scene = new Scene(root, width, height);
    theme.apply(scene);
    return scene;
  }

  /**
   * 复位框架级全局状态，避免测试之间互相污染。
   *
   * <p>
   * 只复位可以安全重置的入口：文案提供者与离屏开关；主题是场景级状态，随场景丢弃。
   * </p>
   */
  public static void resetGlobals() {
    FxStrings.reset();
    FxTestMode.reset();
  }
}
