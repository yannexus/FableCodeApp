package com.fablecode.ui.dialog;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FButton;
import java.util.function.Consumer;
import javafx.scene.layout.StackPane;

/**
 * 消息框：一句话 + 取消 / 确认两键的模态确认。
 *
 * <p>
 * 只是 {@link FxDialog} 的固定组合，不新建视觉：标题 + 正文沿用对话框的头部、图标块与操作行。
 * 用于「删除 / 覆盖 / 放弃」这类必须显式确认的短消息；表单类交互仍直接用 {@link FxDialog}。
 * </p>
 *
 * <pre>{@code
 * FMessageBox.of(I18n.get(DeleteTitle), body)
 *     .tone(FxDialog.Tone.DANGER)
 *     .confirmText(I18n.get(DeleteAction))
 *     .confirmVariant(FButton.Variant.DANGER)
 *     .show(hostStack(), result -> {
 *       if (result == FMessageBox.Result.CONFIRMED) remove();
 *     });
 * }</pre>
 */
public final class FMessageBox {

  /**
   * 用户选择。
   */
  public enum Result {
    /** 点了确认。 */
    CONFIRMED,
    /** 取消、Esc 或关闭窗口。 */
    CANCELLED
  }

  /** 承载对话框。 */
  private final FxDialog dialog;

  /** 取消按钮。 */
  private final FButton cancel;

  /** 确认按钮。 */
  private final FButton confirm;

  /** 本次结果；{@code null} 表示还没结束。 */
  private Result result;

  /** 结果回调。 */
  private Consumer<Result> onResult = value -> {
  };

  /**
   * 构造。
   *
   * @param title   标题
   * @param message 正文
   */
  private FMessageBox(String title, String message) {
    dialog = FxDialog.of(title, message);
    cancel = FButton.of(I18n.get(I18nKeys.UI_COMMON_CANCEL));
    cancel.setOnAction(event -> close(Result.CANCELLED));
    confirm = FButton.of(I18n.get(I18nKeys.UI_COMMON_OK), FButton.Variant.PRIMARY);
    confirm.setOnAction(event -> close(Result.CONFIRMED));
    dialog.addAction(cancel);
    dialog.addAction(confirm);
    // 标题栏关闭 / Esc / 程序化 hide 统一回落为取消，回调只跑一次。
    dialog.onClosed(this::finish);
  }

  /**
   * 快捷构造。
   *
   * @param title   标题
   * @param message 正文
   * @return 消息框
   */
  public static FMessageBox of(String title, String message) {
    return new FMessageBox(title, message);
  }

  /**
   * 设置语义色。
   *
   * @param tone 语义色
   * @return this
   */
  public FMessageBox tone(FxDialog.Tone tone) {
    dialog.tone(tone);
    return this;
  }

  /**
   * 设置宽度档位。
   *
   * @param size 档位
   * @return this
   */
  public FMessageBox size(FxDialog.Size size) {
    dialog.size(size);
    return this;
  }

  /**
   * 设置是否允许缩放；消息框默认固定尺寸。
   *
   * @param value true 表示可缩放
   * @return this
   */
  public FMessageBox resizable(boolean value) {
    dialog.resizable(value);
    return this;
  }

  /**
   * 是否允许缩放。
   *
   * @return true 表示可缩放
   */
  public boolean isResizable() {
    return dialog.isResizable();
  }

  /**
   * 自定义确认按钮文案。
   *
   * @param text 文案
   * @return this
   */
  public FMessageBox confirmText(String text) {
    confirm.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 自定义取消按钮文案。
   *
   * @param text 文案
   * @return this
   */
  public FMessageBox cancelText(String text) {
    cancel.setText(text == null ? "" : text);
    return this;
  }

  /**
   * 设置确认按钮的视觉变体（破坏性操作用 {@link FButton.Variant#DANGER}）。
   *
   * @param variant 变体
   * @return this
   */
  public FMessageBox confirmVariant(FButton.Variant variant) {
    confirm.variant(variant == null ? FButton.Variant.PRIMARY : variant);
    return this;
  }

  /**
   * 显示消息框。
   *
   * @param host     工作台覆盖层
   * @param callback 结果回调（必被调用一次）
   */
  public void show(StackPane host, Consumer<Result> callback) {
    onResult = callback == null ? value -> {
    } : callback;
    result = null;
    dialog.show(host);
  }

  /** 立即收起并记录结果。 */
  private void close(Result value) {
    result = value;
    dialog.hide();
  }

  /** 窗口已关闭：没有显式结论时按取消处理。 */
  private void finish() {
    Result value = result == null ? Result.CANCELLED : result;
    onResult.accept(value);
  }
}
