package com.fablecode.ui.core;

import java.util.function.Consumer;

/**
 * 框架最薄日志入口（默认零依赖：只写 {@code System.err}）。
 *
 * <p>
 * 存在的意义是<b>消灭「空 catch」</b>：框架里大量「可预期失败后降级」的分支（Win32 能力探测、
 * DWM 特性探测、取 HWND 失败、无桌面环境下的查询等）如果静默 {@code catch (Throwable ignored) {}}，
 * 一旦线上表现异常就完全无从定位。统一走本类后：
 * </p>
 *
 * <ul>
 * <li>{@link #debug(String, String, Throwable)} —— 默认<b>不输出</b>，面向「在旧系统 / 无头环境下
 * 必然失败」的高频探测；排查时用 {@link #setDebugEnabled(boolean)} 打开即可看到完整堆栈。</li>
 * <li>{@link #warn(String, String, Throwable)} —— 默认输出到 {@code System.err}，面向
 * 「不该发生但发生了」的异常（原生调用失败、异常越过 JNA 回调边界等）。</li>
 * </ul>
 *
 * <p>
 * 业务方可用 {@link #setSink(Consumer)} 把日志接到自己的日志系统（传 {@code null} 恢复默认）。
 * 默认输出为单行（异常类型 + 消息），不打印堆栈，避免刷屏；打开 DEBUG 后才会带出堆栈。
 * </p>
 */
public final class FxLog {

  // 默认输出目标：标准错误。不引入 java.util.logging / slf4j，避免给库使用者强加依赖。
  private static final Consumer<String> DEFAULT_SINK = message -> System.err.println("[FableCode] " + message);

  // 当前输出目标，可被使用方替换。
  private static volatile Consumer<String> sink = DEFAULT_SINK;

  // 是否输出 DEBUG 级日志（默认关闭，避免 Win32 探测类日志刷屏）。
  private static volatile boolean debugEnabled;

  /**
   * 工具类不允许实例化。
   */
  private FxLog() {
  }

  /**
   * 设置日志输出目标（传 {@code null} 恢复默认的 {@code System.err}）。
   *
   * @param customSink 自定义输出目标。
   */
  public static void setSink(Consumer<String> customSink) {
    sink = customSink == null ? DEFAULT_SINK : customSink;
  }

  /**
   * 判断 DEBUG 级日志是否开启。
   *
   * @return true 表示开启。
   */
  public static boolean isDebugEnabled() {
    return debugEnabled;
  }

  /**
   * 打开 / 关闭 DEBUG 级日志（关闭时 {@link #debug(String, String, Throwable)} 直接返回，零开销）。
   *
   * @param enabled 是否开启。
   */
  public static void setDebugEnabled(boolean enabled) {
    debugEnabled = enabled;
  }

  /**
   * 记录 DEBUG 级日志：默认不输出，仅在 {@link #setDebugEnabled(boolean) 打开 DEBUG} 后可见。
   *
   * <p>
   * 用于「在旧系统 / 无头环境下必然失败、降级是预期行为」的探测分支。
   * </p>
   *
   * @param where  发生位置（通常为类名）。
   * @param action 正在做什么（失败后的降级说明）。
   * @param cause  原始异常，可为 {@code null}。
   */
  public static void debug(String where, String action, Throwable cause) {
    if (!debugEnabled) {
      return;
    }
    write("DEBUG", where, action, cause);
  }

  /**
   * 记录 WARN 级日志并输出（默认走 {@code System.err}）。
   *
   * <p>
   * 用于「不该发生但发生了」的异常：原生调用失败、异常越过 JNA 回调边界等。
   * </p>
   *
   * @param where  发生位置（通常为类名）。
   * @param action 正在做什么（失败后的降级说明）。
   * @param cause  原始异常，可为 {@code null}。
   */
  public static void warn(String where, String action, Throwable cause) {
    write("WARN", where, action, cause);
  }

  /**
   * 记录 INFO 级日志并输出（默认走 {@code System.err}）。
   *
   * <p>
   * 只用于「用户需要知道的能力降级」这类一次性提示（例如「JNA 不可用，退回纯 JavaFX 无边框」），
   * 不要用它打流程日志。
   * </p>
   *
   * @param where  发生位置（通常为类名）。
   * @param action 动作说明。
   */
  public static void info(String where, String action) {
    write("INFO", where, action, null);
  }

  /**
   * 组装并投递一条日志。
   *
   * @param level  级别文本。
   * @param where  发生位置。
   * @param action 动作说明。
   * @param cause  原始异常，可为 {@code null}。
   */
  private static void write(String level, String where, String action, Throwable cause) {
    StringBuilder builder = new StringBuilder(level).append(' ').append(where).append(": ").append(action);
    if (cause != null) {
      // 默认只给「异常类型 + 消息」一行，避免刷屏；DEBUG 打开时才附完整堆栈。
      builder.append(" —— ").append(cause.getClass().getName());
      String message = cause.getMessage();
      if (message != null && !message.isEmpty()) {
        builder.append(": ").append(message);
      }
      if (debugEnabled) {
        for (StackTraceElement element : cause.getStackTrace()) {
          builder.append(System.lineSeparator()).append("    at ").append(element);
        }
      }
    }
    sink.accept(builder.toString());
  }
}
