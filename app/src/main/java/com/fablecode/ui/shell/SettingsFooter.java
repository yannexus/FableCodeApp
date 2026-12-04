package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FButton;
import com.fableui.ui.layout.FFlex;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 设置分区页脚：未保存提示 + 取消 / 保存 + 错误行 + 说明。
 *
 * <p>
 * 页脚只负责展示与两个动作回调，未保存 / 错误状态由各分区页按自己的草稿模型驱动。
 * 「取消」是丢弃草稿回到上次保存值，「保存」的落盘与失败提示仍由分区页负责。
 * </p>
 */
final class SettingsFooter extends VBox {

  /** 未保存提示。 */
  private final Label unsaved = new Label(I18n.get(I18nKeys.UI_SETTINGS_UNSAVED));

  /** 保存失败 / 冲突后的错误行。 */
  private final Label error = new Label();

  /** 保存按钮。 */
  private final FButton save = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_SAVE),
      FButton.Variant.PRIMARY);

  /**
   * 构造。
   *
   * @param footNoteKey 页脚说明文案 key
   * @param onCancel    取消动作（丢弃草稿）
   * @param onSave      保存动作
   */
  SettingsFooter(String footNoteKey, Runnable onCancel, Runnable onSave) {
    setSpacing(8);
    getStyleClass().add("fx-settings-foot");
    unsaved.getStyleClass().add("fx-settings-unsaved");
    unsaved.setVisible(false);
    unsaved.setManaged(false);
    error.getStyleClass().add("fx-settings-error");
    error.setVisible(false);
    error.setManaged(false);

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));
    cancel.setOnAction(event -> onCancel.run());
    save.setDisable(true);
    save.setOnAction(event -> onSave.run());

    // 页脚只让中间留白伸缩：未保存提示、错误和两个按钮都按内容宽度显示，窗口窄时也不截成省略号。
    unsaved.setMinWidth(Region.USE_PREF_SIZE);
    error.setWrapText(true);
    error.setMaxWidth(Double.MAX_VALUE);
    cancel.setMinWidth(Region.USE_PREF_SIZE);
    save.setMinWidth(Region.USE_PREF_SIZE);
    FFlex actions = FFlex.row().gap(10).align(FFlex.Align.CENTER);
    actions.add(unsaved, FFlex.spacer(), cancel, save);

    // 长说明独占下一行并换行；不再和按钮抢同一行的宽度。
    Label legal = new Label(I18n.get(footNoteKey));
    legal.getStyleClass().add("fx-settings-legal");
    legal.setWrapText(true);
    legal.setMaxWidth(Double.MAX_VALUE);
    getChildren().addAll(actions, error, legal);
  }

  /**
   * 显示 / 收起未保存提示。
   *
   * @param value true 表示有未保存改动
   */
  void showUnsaved(boolean value) {
    unsaved.setVisible(value);
    unsaved.setManaged(value);
  }

  /**
   * 显示错误行；错误出现时未保存提示让位。
   *
   * @param message 错误文案
   */
  void showError(String message) {
    error.setText(message);
    error.setVisible(true);
    error.setManaged(true);
    showUnsaved(false);
  }

  /** 收起错误行。 */
  void clearError() {
    error.setText("");
    error.setVisible(false);
    error.setManaged(false);
  }

  /**
   * 设置保存按钮可用性。
   *
   * @param value true 表示可保存
   */
  void setSaveEnabled(boolean value) {
    save.setDisable(!value);
  }

  /**
   * 保存按钮当前是否可用。
   *
   * @return true 表示有未保存改动
   */
  boolean isSaveEnabled() {
    return !save.isDisable();
  }
}
