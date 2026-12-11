package com.fablecode.ui.shell;

import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 设置页共用排版：标题、配置行、分区容器、设置行、单位与小按钮。
 *
 * <p>
 * 只负责结构与样式类，不持有任何设置状态；五个分区页和后续拆出的页面类共用这一套，
 * 保证「标题 + 说明 + 配置行 + 设置行 + 页脚」在各页一致。
 * </p>
 */
final class SettingsChrome {

  /** 工具类，不允许实例化。 */
  private SettingsChrome() {
  }

  /**
   * 分区标题 + 说明。
   *
   * @param title       标题
   * @param description 说明
   * @return 节点
   */
  static Node heading(String title, String description) {
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-settings-title");
    Label desc = new Label(description);
    desc.getStyleClass().add("fx-settings-desc");
    desc.setWrapText(true);
    VBox box = new VBox(4, titleLabel, desc);
    return box;
  }

  /**
   * 配置行：图标 + 路径 + 徽标 + 动作。
   *
   * @param glyph   图标
   * @param path    展示路径
   * @param badge   徽标节点；{@code null} 表示不显示
   * @param actions 右侧动作
   * @return 节点
   */
  static Node configRow(LucideIcon.Glyph glyph, String path, Node badge, Node... actions) {
    Label pathLabel = new Label(path);
    pathLabel.getStyleClass().add("fx-config-path");
    pathLabel.setMaxWidth(Double.MAX_VALUE);
    FFlex.setGrow(pathLabel, 1);
    FFlex row = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    row.add(LucideIcon.create(glyph, 14, "fx-config-icon"), pathLabel);
    if (badge != null) {
      row.add(badge);
    }
    row.add(FFlex.spacer());
    row.getChildren().addAll(actions);
    row.getStyleClass().add("fx-config-row");
    return row;
  }

  /**
   * 设置分区容器。
   *
   * @param title 分区标题
   * @return 容器
   */
  static VBox section(String title) {
    Label label = new Label(title);
    label.getStyleClass().add("fx-settings-section-title");
    VBox box = new VBox();
    box.getStyleClass().add("fx-settings-section");
    box.getChildren().add(label);
    return box;
  }

  /**
   * 一行设置：左说明 + 右控件。
   *
   * @param title       标题
   * @param description 说明
   * @param control     右侧控件
   * @param first       是否分区首行
   * @param last        是否分区末行
   * @return 节点
   */
  static Node setRow(String title, String description, Node control, boolean first,
                     boolean last) {
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-set-row-title");
    Label desc = new Label(description);
    desc.getStyleClass().add("fx-set-row-desc");
    desc.setWrapText(true);
    VBox labels = new VBox(2, titleLabel, desc);
    FFlex.setGrow(labels, 1);

    // 960 宽时右侧控件会被按比例压缩，分段控件只剩「E… W… I… De…」。
    // 控件是固定文案的可交互元素，宽度不足由左侧可换行的说明承担（UI_DESIGN §3 降级规则）。
    if (control instanceof Region region) {
      region.setMinWidth(Region.USE_PREF_SIZE);
    }
    FFlex row = FFlex.row().gap(16).align(FFlex.Align.CENTER);
    row.add(labels, FFlex.spacer(), control);
    row.getStyleClass().add("fx-set-row");
    if (first) {
      row.getStyleClass().add("fx-set-row-first");
    }
    if (last) {
      row.getStyleClass().add("fx-set-row-last");
    }
    return row;
  }

  /**
   * 说明单位。
   *
   * @param text 单位文本
   * @return 标签
   */
  static Label unit(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("fx-set-row-unit");
    return label;
  }

  /**
   * 小号工具按钮。
   *
   * @param text 按钮文本
   * @return 按钮
   */
  static FButton mini(String text) {
    return FButton.of(text).buttonHeight(24);
  }

  /**
   * 解析正整数；空串 / 非数字时回退。
   *
   * @param field    输入框
   * @param fallback 回退值
   * @return 解析结果或回退值
   */
  static int parseInt(FTextField field, int fallback) {
    try {
      return Integer.parseInt(field.getText().trim());
    } catch (NumberFormatException error) {
      return fallback;
    }
  }
}
