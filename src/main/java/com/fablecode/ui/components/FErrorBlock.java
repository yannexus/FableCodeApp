package com.fablecode.ui.components;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 行内错误块：摘要 → 影响 → 技术详情 → 动作行，四段按需出现。
 *
 * <p>
 * 危险态（默认）用红色左边条 + 淡红底；{@link #warn(boolean)} 切换为警示色，用于「可能失败 / 降级」。
 * 技术详情是等宽、可横向滚动的只读区，最长 140px 后自身滚动（原型 {@code .e-detail}）。
 * </p>
 *
 * <pre>{@code
 * FErrorBlock error = FErrorBlock.of("构建失败", "依赖解析在离线模式下不可用。")
 *     .detail("Could not resolve dependencies ...")
 *     .addAction(FButton.of("重试", FButton.Variant.PRIMARY));
 * }</pre>
 */
public class FErrorBlock extends HBox {

  /** 详情区最大高度（原型 140）。 */
  private static final double DETAIL_MAX_HEIGHT = 140;

  /** 图标。 */
  private final Label icon = new Label("!");

  /** 标题。 */
  private final Label title = new Label();

  /** 影响说明。 */
  private final Label impact = new Label();

  /** 动作行。 */
  private final HBox actions = new HBox(8);

  /** 主列。 */
  private final VBox main = new VBox();

  /** 是否警示态。 */
  private boolean warn;

  /** 详情节点（未设置为 null）。 */
  private Node detail;

  /**
   * 构造。
   *
   * @param titleText  摘要
   * @param impactText 影响说明
   */
  public FErrorBlock(String titleText, String impactText) {
    getStyleClass().add("f-error-block");
    setSpacing(10);
    setAlignment(Pos.TOP_LEFT);
    setFillHeight(false);

    icon.getStyleClass().add("f-error-icon");

    title.setText(titleText == null ? "" : titleText);
    title.getStyleClass().add("f-error-title");
    title.setWrapText(true);

    impact.setText(impactText == null ? "" : impactText);
    impact.getStyleClass().add("f-error-impact");
    impact.setWrapText(true);
    impact.setVisible(impactText != null && !impactText.isBlank());
    impact.setManaged(impact.isVisible());

    actions.getStyleClass().add("f-error-actions");
    actions.setAlignment(Pos.CENTER_LEFT);
    actions.setVisible(false);
    actions.setManaged(false);

    main.getStyleClass().add("f-error-main");
    main.setSpacing(0);
    main.getChildren().addAll(title, impact);
    HBox.setHgrow(main, Priority.ALWAYS);

    getChildren().addAll(icon, main);
  }

  /**
   * 快捷构造。
   *
   * @param title  摘要
   * @param impact 影响说明
   * @return 错误块
   */
  public static FErrorBlock of(String title, String impact) {
    return new FErrorBlock(title, impact);
  }

  /**
   * 换摘要。
   *
   * @param text 摘要
   * @return this
   */
  public FErrorBlock title(String text) {
    title.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 换影响说明（空表示隐藏）。
   *
   * @param text 影响说明
   * @return this
   */
  public FErrorBlock impact(String text) {
    impact.setText(text == null ? "" : text);
    boolean visible = text != null && !text.isBlank();
    impact.setVisible(visible);
    impact.setManaged(visible);
    return this;
  }

  /**
   * 设置技术详情（等宽、可横向滚动）。
   *
   * @param text 详情
   * @return this
   */
  public FErrorBlock detail(String text) {
    removeDetail();
    if (text == null || text.isBlank()) {
      return this;
    }
    Label label = new Label(text);
    label.getStyleClass().add("f-error-detail-text");
    label.setWrapText(false);
    label.setMaxWidth(Region.USE_PREF_SIZE);

    FScrollPane scroll = FScrollPane.of(label).fitToWidth(false);
    scroll.getStyleClass().add("f-error-detail");
    scroll.setMaxHeight(DETAIL_MAX_HEIGHT);
    scroll.setPrefHeight(Math.min(DETAIL_MAX_HEIGHT, 76));
    scroll.setMinHeight(40);
    VBox.setMargin(scroll, new javafx.geometry.Insets(10, 0, 0, 0));

    detail = scroll;
    main.getChildren().add(1 + (impact.isManaged() ? 1 : 0), scroll);
    return this;
  }

  /**
   * 加动作按钮（第一个动作出现时动作行才显示）。
   *
   * @param node 按钮 / 节点
   * @return this
   */
  public FErrorBlock addAction(Node node) {
    if (node == null) {
      return this;
    }
    if (!actions.isManaged()) {
      actions.setVisible(true);
      actions.setManaged(true);
      VBox.setMargin(actions, new javafx.geometry.Insets(10, 0, 0, 0));
      main.getChildren().add(actions);
    }
    actions.getChildren().add(node);
    return this;
  }

  /**
   * 切换警示态。
   *
   * @param value true 表示警示（黄）而非错误（红）
   * @return this
   */
  public FErrorBlock warn(boolean value) {
    warn = value;
    getStyleClass().remove("f-error-block-warn");
    if (value) {
      getStyleClass().add("f-error-block-warn");
    }
    icon.setText(value ? "!" : "\u00d7");
    return this;
  }

  /**
   * 是否警示态。
   *
   * @return true 表示警示
   */
  public boolean isWarn() {
    return warn;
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
   * 移除当前详情节点。
   */
  private void removeDetail() {
    if (detail != null) {
      main.getChildren().remove(detail);
      detail = null;
    }
  }
}
