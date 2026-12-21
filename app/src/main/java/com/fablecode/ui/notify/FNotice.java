package com.fablecode.ui.notify;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.theme.FxThemeColors;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;

/**
 * 一条应用内通知：语义标记 + 标题 + 正文 + 关闭按钮。
 *
 * <p>
 * 组件本身不决定出现位置、停留时间或是否发桌面提醒，那些由 {@link FNoticeCenter} 管理。
 * 这样同一条通知既能挂在窗口右下角，也能在测试或自定义宿主里单独使用。
 * </p>
 *
 * <p>
 * 通知组件归 FableCode 应用层所有（2026-12-21 从 fableui 迁入），可以自由使用应用的 i18n 与图标资源。
 * 默认标记是文字 {@code i / ✓ / ! / ×}，需要图标时用 {@link #icon(Node)} 换。
 * </p>
 */
public class FNotice extends StackPane {

  /** 语义级别：只影响标记颜色与默认标记，不改变结构。 */
  public enum Level {
    /** 信息：中性色，标记 i。 */
    INFO("i"),
    /** 成功：成功色，标记 ✓。 */
    SUCCESS("\u2713"),
    /** 警告：警告色，标记 !。 */
    WARNING("!"),
    /** 错误：危险色，标记 ×。 */
    ERROR("\u00d7");

    /** 默认文字标记。 */
    private final String mark;

    Level(String mark) {
      this.mark = mark;
    }
  }

  /** 通知固定宽度：太宽会压住工作台内容，太窄会让标题频繁换行。 */
  private static final double WIDTH = 340;

  /** 正文最多显示三行，超出部分截断并追加省略号；完整内容由 tooltip 补全。 */
  private static final int MESSAGE_MAX_LINES = 3;

  /** 行高测量样本：只用来量单行文字高度，不参与显示。 */
  private static final String LINE_SAMPLE = "Ag";

  /** 正文列宽兜底值：卡片 340 − 边框 2 − 内边距 24 − 标记 20 − 关闭 20 − 间距 20。 */
  private static final double MESSAGE_WIDTH_FALLBACK = 254;

  /** 阴影底层：只画与卡片同形的底，effect 由代码挂 DropShadow。 */
  private final Region shadow = new Region();

  /** 卡片本体。 */
  private final HBox card = new HBox();

  /** 标题与正文容器。 */
  private final VBox body = new VBox();

  /** 语义标记。 */
  private final Label mark = new Label("i");

  /** 标题。 */
  private final Label title = new Label();

  /** 正文。 */
  private final Label message = new Label();

  /** 正文完整原文：截断只影响展示，tooltip 与无障碍文本始终用全文。 */
  private String fullMessage = "";

  /** 正文实际可用宽度；布局后由监听器回填。 */
  private double messageWidth = MESSAGE_WIDTH_FALLBACK;

  /** 关闭按钮。 */
  private final Button close = new Button("\u00d7");

  /** 正文完整内容的 tooltip。 */
  private final Tooltip messageTip = new Tooltip();

  /** 关闭回调；默认什么都不做。 */
  private Runnable onClose = () -> {
  };

  /** 当前语义级别。 */
  private Level level = Level.INFO;

  /** 自定义标记节点；为 {@code null} 时使用文字标记。 */
  private Node iconNode;

  /**
   * 构造。
   *
   * @param level   语义级别（null 按 info）
   * @param title   标题
   * @param message 正文
   */
  public FNotice(Level level, String title, String message) {
    getStyleClass().add("f-notice");
    setPrefWidth(WIDTH);
    setMaxWidth(WIDTH);
    setMinWidth(260);
    setPickOnBounds(false);

    shadow.getStyleClass().add("f-notice-shadow");
    shadow.setMouseTransparent(true);

    card.getStyleClass().add("f-notice-card");
    card.setAlignment(Pos.TOP_LEFT);

    mark.getStyleClass().add("f-notice-mark");
    mark.setAlignment(Pos.CENTER);

    body.getStyleClass().add("f-notice-body");
    body.setAlignment(Pos.TOP_LEFT);
    body.setSpacing(2);
    HBox.setHgrow(body, Priority.ALWAYS);

    this.title.getStyleClass().add("f-notice-title");
    this.title.setWrapText(false);

    this.message.getStyleClass().add("f-notice-text");
    this.message.setWrapText(true);
    this.message.setMinHeight(Region.USE_PREF_SIZE);
    // 正文列宽固定（通知定宽），但字体 / 内边距随主题与 DPI 变化：
    // 两者变化都重新截断一次，保证换行结果与真实布局一致。
    this.message.fontProperty().addListener((observable, oldFont, font) -> refitMessage());
    this.message.widthProperty().addListener((observable, oldWidth, width) -> {
      double value = width.doubleValue();
      if (value > 1 && Math.abs(value - messageWidth) > 0.5) {
        messageWidth = value;
        refitMessage();
      }
    });

    close.getStyleClass().add("f-notice-close");
    close.setFocusTraversable(true);
    close.setAccessibleText(I18n.get(I18nKeys.UI_COMMON_CLOSE));
    close.setTooltip(new Tooltip(I18n.get(I18nKeys.UI_COMMON_CLOSE)));
    close.setOnAction(event -> onClose.run());

    body.getChildren().addAll(this.title, this.message);
    card.getChildren().addAll(mark, body, close);
    getChildren().addAll(shadow, card);

    sceneProperty().addListener((observable, oldScene, newScene) -> {
      if (newScene != null) {
        applyShadow(newScene);
      }
    });
    if (getScene() != null) {
      applyShadow(getScene());
    }

    setAccessibleRole(AccessibleRole.TEXT);
    setLevel(level);
    this.title.setText(title == null ? "" : title);
    text(message);
  }

  /**
   * 按主题阴影色给卡片挂投影。
   *
   * <p>投影挂在独立的 {@link #shadow} 层上，不挂在卡片上：{@code DropShadow} 会放大节点的
   * 可命中区域，挂在卡片上会挡住它下面的工作台内容。</p>
   *
   * @param scene 场景
   */
  private void applyShadow(Scene scene) {
    DropShadow effect = new DropShadow();
    effect.setRadius(24);
    effect.setOffsetY(8);
    effect.setSpread(0.08);
    effect.setColor(FxThemeColors.color(scene, "-fx-fableui-card-shadow", Color.TRANSPARENT));
    shadow.setEffect(effect);
  }

  /**
   * 普通信息通知。
   *
   * @param title   标题
   * @param message 正文
   * @return 通知
   */
  public static FNotice info(String title, String message) {
    return new FNotice(Level.INFO, title, message);
  }

  /**
   * 成功通知。
   *
   * @param title   标题
   * @param message 正文
   * @return 通知
   */
  public static FNotice success(String title, String message) {
    return new FNotice(Level.SUCCESS, title, message);
  }

  /**
   * 警告通知。
   *
   * @param title   标题
   * @param message 正文
   * @return 通知
   */
  public static FNotice warning(String title, String message) {
    return new FNotice(Level.WARNING, title, message);
  }

  /**
   * 错误通知。
   *
   * @param title   标题
   * @param message 正文
   * @return 通知
   */
  public static FNotice error(String title, String message) {
    return new FNotice(Level.ERROR, title, message);
  }

  /**
   * 设置语义级别。
   *
   * @param value 级别（null 按 info）
   * @return this
   */
  public FNotice setLevel(Level value) {
    level = value == null ? Level.INFO : value;
    getStyleClass().removeAll("f-notice-info", "f-notice-success",
        "f-notice-warning", "f-notice-error");
    getStyleClass().add(switch (level) {
      case INFO -> "f-notice-info";
      case SUCCESS -> "f-notice-success";
      case WARNING -> "f-notice-warning";
      case ERROR -> "f-notice-error";
    });
    if (iconNode == null) {
      mark.setText(level.mark);
    }
    return this;
  }

  /**
   * 当前语义级别。
   *
   * @return 级别
   */
  public Level level() {
    return level;
  }

  /**
   * 设置标题。
   *
   * @param value 标题
   * @return this
   */
  public FNotice title(String value) {
    title.setText(value == null ? "" : value);
    updateAccessibleText();
    return this;
  }

  /**
   * 当前标题。
   *
   * @return 标题
   */
  public String title() {
    return title.getText();
  }

  /**
   * 设置正文。
   *
   * @param value 正文
   * @return this
   */
  public FNotice text(String value) {
    fullMessage = value == null ? "" : value;
    boolean hasText = !fullMessage.isBlank();
    message.setVisible(hasText);
    message.setManaged(hasText);
    if (hasText) {
      messageTip.setText(fullMessage);
      message.setTooltip(messageTip);
    } else {
      message.setText("");
      message.setTooltip(null);
    }
    refitMessage();
    updateAccessibleText();
    return this;
  }

  /**
   * 当前正文完整原文。
   *
   * @return 正文
   */
  public String text() {
    return fullMessage;
  }

  /**
   * 按三行上限重排正文：放不下时截到能放下的最后一个词并追加省略号。
   */
  private void refitMessage() {
    if (fullMessage.isBlank()) {
      if (!message.getText().isEmpty()) {
        message.setText("");
      }
      return;
    }
    String fitted = fitToLines(fullMessage, messageWidth);
    if (!fitted.equals(message.getText())) {
      message.setText(fitted);
    }
  }

  /**
   * 截断到指定行数。
   *
   * <p>用临时 {@link Text} 测量换行后的高度，与真实正文用同一套字体 / 换行规则；
   * 二分查找能放下的最长前缀，保证截断点落在词边界上。</p>
   *
   * @param text  完整正文
   * @param width 正文列宽
   * @return 可显示的正文（必要时带省略号）
   */
  private String fitToLines(String text, double width) {
    Text probe = new Text();
    probe.setFont(message.getFont());
    probe.setWrappingWidth(width);
    probe.setText(LINE_SAMPLE);
    double maxHeight = probe.getLayoutBounds().getHeight() * MESSAGE_MAX_LINES;

    probe.setText(text);
    if (probe.getLayoutBounds().getHeight() <= maxHeight + 0.5) {
      return text;
    }

    int low = 0;
    int high = text.length();
    String best = "\u2026";
    while (low < high) {
      int mid = (low + high + 1) >>> 1;
      String candidate = cutAtWord(text, mid) + "\u2026";
      probe.setText(candidate);
      if (probe.getLayoutBounds().getHeight() <= maxHeight + 0.5) {
        best = candidate;
        low = mid;
      } else {
        high = mid - 1;
      }
    }
    return best;
  }

  /**
   * 把截断位置回退到最近的词边界。
   *
   * @param text  完整正文
   * @param limit 期望的截断位置
   * @return 截到词边界的前缀（去掉尾部空白）
   */
  private static String cutAtWord(String text, int limit) {
    int end = Math.min(Math.max(limit, 1), text.length());
    if (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
      int space = end - 1;
      while (space > 0 && !Character.isWhitespace(text.charAt(space))) {
        space--;
      }
      if (space > 0) {
        end = space;
      }
    }
    return text.substring(0, end).stripTrailing();
  }

  /**
   * 换标记节点（默认是文字 i / ✓ / ! / ×）。
   *
   * @param icon 节点（null 表示恢复文字标记）
   * @return this
   */
  public FNotice icon(Node icon) {
    iconNode = icon;
    if (icon == null) {
      card.getChildren().set(0, mark);
      mark.setText(level.mark);
    } else {
      HBox iconBox = new HBox(icon);
      iconBox.getStyleClass().add("f-notice-icon");
      iconBox.setAlignment(Pos.CENTER);
      card.getChildren().set(0, iconBox);
    }
    return this;
  }

  /**
   * 是否显示关闭按钮。
   *
   * @param value true 表示显示
   * @return this
   */
  public FNotice dismissible(boolean value) {
    close.setVisible(value);
    close.setManaged(value);
    return this;
  }

  /**
   * 设置关闭回调。
   *
   * @param action 回调
   * @return this
   */
  public FNotice onClose(Runnable action) {
    onClose = action == null ? () -> {
    } : action;
    return this;
  }

  /** 标题与正文一起作为可访问文本；正文用完整原文，不受省略号截断影响。 */
  private void updateAccessibleText() {
    String value = title.getText();
    if (!fullMessage.isBlank()) {
      value = value.isBlank() ? fullMessage : value + ". " + fullMessage;
    }
    setAccessibleText(value);
  }
}
