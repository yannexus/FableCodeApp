package com.fablecode.ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 提示卡：左侧语义色条 + 内容槽 + 可选动作行。
 *
 * <p>
 * 比 {@link FSystemNote} 重一档：有底色、有左侧色条、能放动作。适合权限审批、模式提示、
 * 「需要用户确认」这类需要视觉停一下的内容。内容与动作都交给调用方，组件不认业务字段。
 * </p>
 *
 * <pre>{@code
 * FCallout callout = FCallout.warning()
 *     .setContent(new FKeyValueList().add("命令", "rm -rf build", true))
 *     .addAction(FButton.of("允许", FButton.Variant.PRIMARY))
 *     .addAction(FButton.of("拒绝"));
 * }</pre>
 */
public class FCallout extends HBox {

  /**
   * 语义色。
   */
  public enum Tone {
    /** 信息：主色。 */
    INFO("info"),
    /** 成功：成功色。 */
    SUCCESS("success"),
    /** 警示：警示色。 */
    WARNING("warning"),
    /** 危险：危险色。 */
    DANGER("danger");

    /** 样式类后缀。 */
    private final String suffix;

    Tone(String suffix) {
      this.suffix = suffix;
    }

    /**
     * 样式类后缀。
     *
     * @return 后缀
     */
    public String suffix() {
      return suffix;
    }
  }

  /** 左侧色条。 */
  private final Region bar = new Region();

  /** 内容列（内容 + 动作行）。 */
  private final VBox content = new VBox(8);

  /** 内容槽。 */
  private final VBox slot = new VBox();

  /** 动作行。 */
  private final HBox actions = new HBox(8);

  /** 当前语义色。 */
  private Tone tone;

  /**
   * 构造。
   *
   * @param tone 语义色
   */
  public FCallout(Tone tone) {
    this.tone = tone == null ? Tone.INFO : tone;
    getStyleClass().addAll("f-callout", "f-callout-" + this.tone.suffix());
    setSpacing(12);
    setAlignment(Pos.TOP_LEFT);
    setFillHeight(true);

    bar.getStyleClass().add("f-callout-bar");
    bar.setMinWidth(3);
    bar.setPrefWidth(3);
    bar.setMaxWidth(3);

    slot.getStyleClass().add("f-callout-slot");
    slot.setSpacing(8);
    VBox.setVgrow(slot, Priority.ALWAYS);

    actions.getStyleClass().add("f-callout-actions");
    actions.setAlignment(Pos.CENTER_LEFT);
    actions.setVisible(false);
    actions.setManaged(false);

    content.getStyleClass().add("f-callout-content");
    content.getChildren().addAll(slot, actions);
    HBox.setHgrow(content, Priority.ALWAYS);

    getChildren().addAll(bar, content);
  }

  /**
   * 信息提示。
   *
   * @return 提示卡
   */
  public static FCallout info() {
    return new FCallout(Tone.INFO);
  }

  /**
   * 成功提示。
   *
   * @return 提示卡
   */
  public static FCallout success() {
    return new FCallout(Tone.SUCCESS);
  }

  /**
   * 警示提示。
   *
   * @return 提示卡
   */
  public static FCallout warning() {
    return new FCallout(Tone.WARNING);
  }

  /**
   * 危险提示。
   *
   * @return 提示卡
   */
  public static FCallout danger() {
    return new FCallout(Tone.DANGER);
  }

  /**
   * 设置内容节点（替换原内容）。
   *
   * @param node 内容
   * @return this
   */
  public FCallout setContent(Node node) {
    slot.getChildren().setAll(node == null ? new Node[0] : new Node[] {node});
    return this;
  }

  /**
   * 加一段内容节点（内容槽可多段）。
   *
   * @param node 内容
   * @return this
   */
  public FCallout addContent(Node node) {
    if (node != null) {
      slot.getChildren().add(node);
    }
    return this;
  }

  /**
   * 内容槽（调用方要动态增删时用）。
   *
   * @return 内容槽
   */
  public VBox contentSlot() {
    return slot;
  }

  /**
   * 加动作按钮（第一个动作出现时动作行才显示）。
   *
   * @param node 按钮 / 节点
   * @return this
   */
  public FCallout addAction(Node node) {
    if (node == null) {
      return this;
    }
    if (!actions.isManaged()) {
      actions.setVisible(true);
      actions.setManaged(true);
    }
    actions.getChildren().add(node);
    return this;
  }

  /**
   * 动作行（调用方要动态增删时用）。
   *
   * @return 动作行
   */
  public HBox actions() {
    return actions;
  }

  /**
   * 切换语义色。
   *
   * @param value 语义色
   * @return this
   */
  public FCallout tone(Tone value) {
    getStyleClass().remove("f-callout-" + tone.suffix());
    tone = value == null ? Tone.INFO : value;
    getStyleClass().add("f-callout-" + tone.suffix());
    return this;
  }

  /**
   * 当前语义色。
   *
   * @return 语义色
   */
  public Tone tone() {
    return tone;
  }
}
