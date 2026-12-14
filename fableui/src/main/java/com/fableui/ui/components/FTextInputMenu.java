package com.fableui.ui.components;

import com.fableui.ui.core.FxStrings;
import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.scene.control.IndexRange;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;

/**
 * 输入框右键菜单：把 {@link TextInputControl} 的原生 {@code ContextMenu} 统一成 {@link FPopover}。
 *
 * <p>
 * JavaFX 皮肤会给每个 {@code TextField} / {@code TextArea} 挂一套系统外观的右键菜单
 * （Undo / Redo / Cut / Copy / Paste / Delete / Select All），它的字体、底色、圆角、边距
 * 都不走主题，深色界面里尤其突兀，而且每个输入框都各自弹一个。
 * </p>
 *
 * <p>
 * 这里在控件上装一个 {@link ContextMenuEvent} 的<b>事件过滤器</b>并消费掉事件：皮肤的处理函数
 * 注册在冒泡阶段，过滤器先执行，原生菜单就不会再弹。菜单内容固定为
 * <b>复制 / 粘贴 / 撤销 / 全选 / 删除</b>，文案走 {@link FxStrings}，外观、宽度、翻边、
 * 键盘导航全部复用 {@link FPopover}，与页签、文件树、会话列表的右键菜单一致。
 * </p>
 *
 * <p>
 * 所有输入框共用一个浮层实例：浮层是场景内节点，同一时刻只会挂在一处，不需要每个输入框各建一个；
 * 右键时重新按当前控件的选区 / 剪贴板 / 可编辑状态生成菜单行，不可用的动作置灰而不是隐藏，
 * 菜单高度保持稳定。
 * </p>
 *
 * <pre>{@code
 * FTextInputMenu.install(field);   // FTextField / FTextArea 的构造里已经自动调用
 * }</pre>
 */
public final class FTextInputMenu {

  /** 控件上的一次性安装标记（防止重复挂过滤器）。 */
  private static final String INSTALLED = "fableui.text-input-menu";

  /** 当前平台是否为 macOS（快捷键文案用）。 */
  private static final boolean MAC =
      System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac");

  /** 共享实例（懒创建：构造 {@link FPopover} 需要 JavaFX 工具包已启动）。 */
  private static FTextInputMenu shared;

  /** 菜单浮层。 */
  private final FPopover popover = new FPopover().group("f-text-input-menu");

  /** 最近一次右键的输入控件（菜单动作作用于它；弱引用避免单例把整棵场景树留住）。 */
  private WeakReference<TextInputControl> target = new WeakReference<>(null);

  /**
   * 工具类：只允许通过 {@link #install(TextInputControl)} 使用。
   */
  private FTextInputMenu() {
  }

  /**
   * 给输入控件装上统一右键菜单（重复调用无副作用）。
   *
   * @param control 输入控件（{@code FTextField} / {@code FTextArea} 构造时自动调用）
   */
  public static void install(TextInputControl control) {
    if (control == null || control.getProperties().containsKey(INSTALLED)) {
      return;
    }
    control.getProperties().put(INSTALLED, Boolean.TRUE);
    control.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
        event -> instance().show(control, event));
  }

  /**
   * 共享实例。
   *
   * @return 共享菜单
   */
  private static FTextInputMenu instance() {
    if (shared == null) {
      shared = new FTextInputMenu();
    }
    return shared;
  }

  /**
   * 在控件位置弹出菜单。
   *
   * @param control 输入控件
   * @param event   右键事件
   */
  private void show(TextInputControl control, ContextMenuEvent event) {
    if (control.getScene() == null) {
      return;
    }
    // 消费掉：皮肤的原生菜单处理函数在冒泡阶段，收不到这次事件就不会弹。
    event.consume();
    target = new WeakReference<>(control);
    // 浮层不拿焦点，但右键本身可能发生在输入框尚未聚焦时：先聚焦，动作才能作用在正确的光标 / 选区上。
    IndexRange selection = control.getSelection();
    int caret = control.getCaretPosition();
    if (!control.isFocused()) {
      control.requestFocus();
    }
    restoreSelection(control, selection, caret);
    rebuild();
    popover.showAt(control, event.getScreenX(), event.getScreenY());
    // showAt 会同步跑一次布局：首次上屏的输入框到这一刻才装皮肤，「聚焦全选」可能拖到这时才落地，再保一次。
    restoreSelection(control, selection, caret);
  }

  /**
   * 按当前控件的状态重建菜单行。
   */
  private void rebuild() {
    popover.clear();
    TextInputControl control = target.get();
    if (control == null) {
      return;
    }
    boolean editable = control.isEditable() && !control.isDisabled();
    boolean selected = hasSelection(control);
    boolean clipboard = Clipboard.getSystemClipboard().hasString();

    add(FxStrings.Keys.COPY, KeyCode.C, !selected, TextInputControl::copy);
    add(FxStrings.Keys.PASTE, KeyCode.V, !(editable && clipboard), TextInputControl::paste);
    add(FxStrings.Keys.UNDO, KeyCode.Z, !editable, TextInputControl::undo);
    add(FxStrings.Keys.SELECT_ALL, KeyCode.A, control.getLength() == 0, TextInputControl::selectAll);
    add(FxStrings.Keys.DELETE, null, !(editable && selected), FTextInputMenu::deleteSelection);
  }

  /**
   * 加一条菜单行。
   *
   * @param textKey    文案 key
   * @param accelerator 快捷键（{@code null} 表示不显示）
   * @param disabled   是否置灰
   * @param action     动作
   */
  private void add(String textKey, KeyCode accelerator, boolean disabled,
      Consumer<TextInputControl> action) {
    PopoverItem item = popover.addItem(FxStrings.get(textKey), null, () -> act(action));
    if (accelerator != null) {
      item.shortcut(shortcut(accelerator));
    }
    item.setDisable(disabled);
  }

  /**
   * 执行动作并把焦点交还输入框（菜单行是 Button，点击会抢焦点）。
   *
   * @param action 动作
   */
  private void act(Consumer<TextInputControl> action) {
    TextInputControl control = target.get();
    if (control == null || control.isDisabled()) {
      return;
    }
    action.accept(control);
    // 动作会把选区 / 光标改成结果态（例如粘贴后停在插入文字之后），聚焦后原样保回去。
    IndexRange selection = control.getSelection();
    int caret = control.getCaretPosition();
    if (!control.isFocused()) {
      control.requestFocus();
    }
    restoreSelection(control, selection, caret);
  }

  /**
   * 把选区 / 光标写回输入框。
   *
   * <p>
   * JavaFX 的 {@code TextInputControl} 在<b>获得焦点</b>时会把整段文字全选（输入框失焦 →
   * 点菜单行 → 再聚焦，就会看到全文变蓝，接着输入直接覆盖全文）。聚焦前记下 anchor / caret，
   * 聚焦后原样写回：有选区就恢复选区，没有选区就恢复光标位置。
   * </p>
   *
   * @param control   输入控件
   * @param selection 要恢复的选区
   * @param caret     没有选区时的光标位置
   */
  private static void restoreSelection(TextInputControl control, IndexRange selection, int caret) {
    int start = selection == null ? caret : selection.getStart();
    int end = selection == null ? caret : selection.getEnd();
    control.selectRange(start, end);
  }

  /**
   * 删除当前选区（菜单里的「删除」只对选区生效，与系统右键菜单一致）。
   *
   * @param control 输入控件
   */
  private static void deleteSelection(TextInputControl control) {
    IndexRange range = control.getSelection();
    if (range != null && range.getLength() > 0) {
      control.deleteText(range);
    }
  }

  /**
   * 是否有非空选区。
   *
   * @param control 输入控件
   * @return true 表示有选区
   */
  private static boolean hasSelection(TextInputControl control) {
    IndexRange range = control.getSelection();
    return range != null && range.getLength() > 0;
  }

  /**
   * 快捷键文案：macOS 用 ⌘，其它平台用 Ctrl+。
   *
   * @param code 键码
   * @return 文案（如 {@code Ctrl+C}）
   */
  private static String shortcut(KeyCode code) {
    return (MAC ? "\u2318" : "Ctrl+") + code.getName();
  }
}
