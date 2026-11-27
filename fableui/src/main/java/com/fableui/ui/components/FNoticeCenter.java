package com.fableui.ui.components;

import java.util.ArrayList;
import java.util.List;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Pos;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * 应用内通知宿主：右下角堆叠、自动消失、最多保留若干条。
 *
 * <p>
 * 只负责通知的呈现与生命周期，不关心业务事件。宿主在窗口最小化 / 失焦时可以通过
 * {@link #setDesktopSink(DesktopSink)} 注入桌面提醒；框架本身不依赖 AWT，也不依赖
 * 应用的 i18n：标题与正文都由调用方传入已本地化的字符串。
 * </p>
 */
public final class FNoticeCenter extends StackPane {

  /** 桌面提醒出口；由宿主注入，未注入时只在应用内显示。 */
  @FunctionalInterface
  public interface DesktopSink {

    /**
     * 发一条桌面提醒。
     *
     * @param level   语义级别
     * @param title   标题
     * @param message 正文
     */
    void notify(FNotice.Level level, String title, String message);
  }

  /** 同屏最多保留的通知条数。 */
  private static final int MAX_VISIBLE = 4;

  /** 信息 / 成功通知停留时间。 */
  private static final Duration INFO_DURATION = Duration.seconds(4);

  /** 警告通知停留时间。 */
  private static final Duration WARNING_DURATION = Duration.seconds(6);

  /** 错误通知停留时间：比警告更长，但同样自动关闭，避免常驻挡住内容。 */
  private static final Duration ERROR_DURATION = Duration.seconds(8);

  /** 出现动画时长。 */
  private static final Duration ENTER_DURATION = Duration.millis(180);

  /** 关闭动画时长。 */
  private static final Duration EXIT_DURATION = Duration.millis(150);

  /** 通知堆叠容器。 */
  private final VBox stack = new VBox();

  /** 当前可见通知。 */
  private final List<Entry> entries = new ArrayList<>();

  /** 桌面提醒出口。 */
  private DesktopSink desktopSink;

  /**
   * 构造。
   */
  public FNoticeCenter() {
    getStyleClass().add("f-notice-center");
    setPickOnBounds(false);
    setAlignment(Pos.BOTTOM_RIGHT);

    stack.getStyleClass().add("f-notice-stack");
    stack.setPickOnBounds(false);
    stack.setAlignment(Pos.BOTTOM_RIGHT);
    stack.setFillWidth(false);

    getChildren().add(stack);
    StackPane.setAlignment(stack, Pos.BOTTOM_RIGHT);
  }

  /**
   * 显示一条通知，使用该级别的默认停留时间。
   *
   * @param level   语义级别（null 按 info）
   * @param title   标题
   * @param message 正文
   * @return 已加入的通知
   */
  public FNotice show(FNotice.Level level, String title, String message) {
    return show(level, title, message, defaultDuration(level));
  }

  /**
   * 显示一条通知。
   *
   * @param level    语义级别（null 按 info）
   * @param title    标题
   * @param message  正文
   * @param duration 停留时间；{@link Duration#ZERO} 表示不自动消失
   * @return 已加入的通知
   */
  public FNotice show(FNotice.Level level, String title, String message, Duration duration) {
    FNotice notice = new FNotice(level, title, message);
    notice.onClose(() -> dismiss(notice));

    Entry entry = new Entry(notice, duration == null ? Duration.ZERO : duration);
    entries.add(entry);
    stack.getChildren().add(notice);
    while (entries.size() > MAX_VISIBLE) {
      removeNow(entries.get(0));
    }

    animateIn(notice);
    if (entry.duration.greaterThan(Duration.ZERO)) {
      entry.timer = new PauseTransition(entry.duration);
      entry.timer.setOnFinished(event -> dismiss(notice));
      entry.timer.play();
      notice.setOnMouseEntered(event -> entry.timer.pause());
      notice.setOnMouseExited(event -> {
        if (entries.contains(entry)) {
          entry.timer.play();
        }
      });
    }

    notifyDesktop(level, title, message);
    return notice;
  }

  /**
   * 关闭一条通知（带淡出动画）。
   *
   * @param notice 通知
   */
  public void dismiss(FNotice notice) {
    Entry entry = find(notice);
    if (entry == null) {
      return;
    }
    entries.remove(entry);
    if (entry.timer != null) {
      entry.timer.stop();
    }

    FadeTransition fade = new FadeTransition(EXIT_DURATION, notice);
    fade.setFromValue(notice.getOpacity());
    fade.setToValue(0);
    TranslateTransition move = new TranslateTransition(EXIT_DURATION, notice);
    move.setFromY(notice.getTranslateY());
    move.setToY(6);
    ParallelTransition exit = new ParallelTransition(fade, move);
    exit.setOnFinished(event -> stack.getChildren().remove(notice));
    exit.play();
  }

  /**
   * 立即移除全部通知。
   */
  public void clear() {
    for (Entry entry : List.copyOf(entries)) {
      removeNow(entry);
    }
  }

  /**
   * 当前可见通知条数。
   *
   * @return 条数
   */
  public int visibleCount() {
    return entries.size();
  }

  /**
   * 注入桌面提醒出口。
   *
   * @param sink 出口；null 表示关闭桌面提醒
   */
  public void setDesktopSink(DesktopSink sink) {
    desktopSink = sink;
  }

  /**
   * 释放通知与桌面出口（窗口关闭时调用）。
   */
  public void dispose() {
    clear();
    desktopSink = null;
  }

  /**
   * 某级别的默认停留时间：错误停留最久，但同样自动消失。
   *
   * @param level 语义级别
   * @return 停留时间
   */
  public static Duration defaultDuration(FNotice.Level level) {
    return switch (level == null ? FNotice.Level.INFO : level) {
      case ERROR -> ERROR_DURATION;
      case WARNING -> WARNING_DURATION;
      case INFO, SUCCESS -> INFO_DURATION;
    };
  }

  /** 出现：淡入 + 8px 上移。 */
  private static void animateIn(FNotice notice) {
    notice.setOpacity(0);
    notice.setTranslateY(8);
    FadeTransition fade = new FadeTransition(ENTER_DURATION, notice);
    fade.setFromValue(0);
    fade.setToValue(1);
    TranslateTransition move = new TranslateTransition(ENTER_DURATION, notice);
    move.setFromY(8);
    move.setToY(0);
    new ParallelTransition(fade, move).play();
  }

  /** 查找通知对应的条目。 */
  private Entry find(FNotice notice) {
    for (Entry entry : entries) {
      if (entry.notice == notice) {
        return entry;
      }
    }
    return null;
  }

  /** 立即移除一条，不播动画。 */
  private void removeNow(Entry entry) {
    entries.remove(entry);
    if (entry.timer != null) {
      entry.timer.stop();
    }
    stack.getChildren().remove(entry.notice);
  }

  /** 只在窗口不可见 / 最小化 / 失焦时发桌面提醒，避免重复打扰。 */
  private void notifyDesktop(FNotice.Level level, String title, String message) {
    if (desktopSink == null || !needsDesktopAttention()) {
      return;
    }
    desktopSink.notify(level == null ? FNotice.Level.INFO : level,
        title == null ? "" : title, message == null ? "" : message);
  }

  /** 当前窗口是否需要桌面提醒。 */
  private boolean needsDesktopAttention() {
    Window window = getScene() == null ? null : getScene().getWindow();
    if (window == null || !window.isShowing() || !window.isFocused()) {
      return true;
    }
    return window instanceof Stage stage && stage.isIconified();
  }

  /** 一条通知的运行时状态。 */
  private static final class Entry {

    /** 通知。 */
    private final FNotice notice;

    /** 停留时间。 */
    private final Duration duration;

    /** 自动关闭计时器；不自动消失时为 {@code null}。 */
    private PauseTransition timer;

    /** 构造。 */
    private Entry(FNotice notice, Duration duration) {
      this.notice = notice;
      this.duration = duration;
    }
  }
}
