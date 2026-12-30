package com.fablecode.ui.conversation;

/**
 * 会话滚动诊断：手工创建 {@code ~/.fablecode/scroll-trace.on} 即把会话滚动轨迹追加到
 * 同目录 {@code scroll-trace.log}；删掉开关文件立即停止。也可用
 * {@code -Dfablecode.scroll.debug=true} 同时输出到控制台。
 *
 * <p>开关无需重启。轨迹记录布局完成后的滚动范围与位置。</p>
 */
final class ConversationScrollTrace {

  private ConversationScrollTrace() {
  }

  /** 滚动诊断目录（默认 {@code ~/.fablecode}；可用 {@code -Dfablecode.scroll.trace.dir} 覆盖）。 */
  private static java.nio.file.Path scrollTraceDir() {
    String override = System.getProperty("fablecode.scroll.trace.dir");
    if (override != null && !override.isBlank()) {
      return java.nio.file.Path.of(override);
    }
    return java.nio.file.Path.of(System.getProperty("user.home"), ".fablecode");
  }

  /** 滚动诊断开关文件。 */
  private static java.nio.file.Path scrollTraceSwitch() {
    return scrollTraceDir().resolve("scroll-trace.on");
  }

  /** 滚动诊断输出文件（与开关同目录）。 */
  private static java.nio.file.Path scrollTraceLog() {
    return scrollTraceDir().resolve("scroll-trace.log");
  }

  private static final boolean SCROLL_DEBUG = Boolean.getBoolean("fablecode.scroll.debug");

  /** 测试里允许写文件轨迹（默认测试进程不写用户目录，避免污染真实环境）。 */
  private static boolean scrollTraceInTest() {
    return Boolean.getBoolean("fablecode.scroll.trace.test");
  }

  /** 诊断输出写入器；开关关闭时置空，下次调用重新判断。 */
  private static java.io.BufferedWriter scrollTrace;

  private static final java.time.format.DateTimeFormatter SCROLL_TRACE_TIME =
      java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

  /** 是否打开滚动诊断。 */
  static boolean on() {
    // 测试进程默认不写用户目录：避免 surefire 跑测试时污染真实环境的 scroll-trace.log。
    // 需要看测试轨迹时用 -Dfablecode.scroll.debug=true 走控制台，
    // 或 -Dfablecode.scroll.trace.test=true 写文件（自检用）。
    if (underTest() && !scrollTraceInTest()) {
      return SCROLL_DEBUG;
    }
    try {
      return SCROLL_DEBUG || java.nio.file.Files.exists(scrollTraceSwitch());
    } catch (RuntimeException ignored) {
      return SCROLL_DEBUG;
    }
  }

  /** 是否跑在 surefire 测试进程里。 */
  private static boolean underTest() {
    return System.getProperty("surefire.test.class.path") != null;
  }

  /** 写一行滚动诊断；开关关闭时什么都不做。 */
  static void debug(String message, Object... args) {
    if (!on()) {
      scrollTrace = null;
      return;
    }
    String line;
    try {
      line = java.text.MessageFormat.format(message, args);
    } catch (RuntimeException brokenFormat) {
      line = message;
    }
    if (SCROLL_DEBUG) {
      System.out.println("[scroll] " + line);
    }
    try {
      if (scrollTrace == null) {
        scrollTrace = java.nio.file.Files.newBufferedWriter(scrollTraceLog(),
            java.nio.charset.StandardCharsets.UTF_8,
            java.nio.file.StandardOpenOption.CREATE,
            java.nio.file.StandardOpenOption.APPEND);
      }
      scrollTrace.write(SCROLL_TRACE_TIME.format(java.time.LocalTime.now()) + "  " + line);
      scrollTrace.newLine();
      scrollTrace.flush();
    } catch (java.io.IOException ignored) {
      scrollTrace = null;
    }
  }
}
