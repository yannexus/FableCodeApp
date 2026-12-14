package com.fableui.ui.components;

import com.fableui.ui.core.FxStrings;
import com.fableui.ui.testing.FxTestHarness;
import java.util.List;
import javafx.scene.control.IndexRange;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 输入框右键菜单回归：{@link FTextField} / {@link FTextArea} 右键必须弹出主题浮层，
 * 而不是 JavaFX 皮肤自带的原生 {@code ContextMenu}。
 *
 * <p>
 * 原生菜单的动作集合是皮肤内部生成的（Undo / Redo / Cut / Copy / Paste / Delete / Select All），
 * 这里断言的是我们自己的五项：复制 / 粘贴 / 撤销 / 全选 / 删除，且不可用的动作置灰。
 * 事件过滤器消费掉 {@link ContextMenuEvent} 后皮肤的处理函数收不到事件，原生菜单不会再显示。
 * </p>
 */
class FTextInputMenuTest {

  /** 初始化 JavaFX 工具包，不显示窗口。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** 右键弹出 FPopover，内容是按顺序排列的五项动作。 */
  @Test
  void rightClickOpensThemedMenuWithFiveActions() throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("hello world");
      VBox root = new VBox(field);
      FxTestHarness.scene(root, 320, 200);
      field.selectRange(0, 5);
      // 皮肤的原生菜单处理器就是注册在冒泡阶段的：事件被过滤器消费后它收不到，原生菜单才不弹。
      java.util.concurrent.atomic.AtomicBoolean bubblingHandlerRan =
          new java.util.concurrent.atomic.AtomicBoolean();
      field.addEventHandler(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
          handler -> bubblingHandlerRan.set(true));
      openMenu(field);
      assertFalse(bubblingHandlerRan.get(), "consumed context menu event must not reach bubbling handlers");

      FPopover menu = menuOf(root);
      List<PopoverItem> items = menu.items();
      assertEquals(5, items.size(), "menu should contain exactly five actions");
      assertEquals(FxStrings.get(FxStrings.Keys.COPY), labelOf(items, 0));
      assertEquals(FxStrings.get(FxStrings.Keys.PASTE), labelOf(items, 1));
      assertEquals(FxStrings.get(FxStrings.Keys.UNDO), labelOf(items, 2));
      assertEquals(FxStrings.get(FxStrings.Keys.SELECT_ALL), labelOf(items, 3));
      assertEquals(FxStrings.get(FxStrings.Keys.DELETE), labelOf(items, 4));
      assertFalse(items.get(0).isDisabled(), "copy enabled with a selection");
      assertFalse(items.get(4).isDisabled(), "delete enabled with a selection");
      javafx.scene.control.ContextMenu nativeMenu = field.getContextMenu();
      assertTrue(nativeMenu == null || !nativeMenu.isShowing(),
          "native JavaFX context menu must not show");
    });
  }

  /** 没有选区时「复制」「删除」置灰；有选区后重新右键恢复可用。 */
  @Test
  void copyAndDeleteFollowSelection() throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("hello");
      VBox root = new VBox(field);
      FxTestHarness.scene(root, 320, 200);

      openMenu(field);
      List<PopoverItem> items = menuOf(root).items();
      assertTrue(items.get(0).isDisabled(), "copy disabled without selection");
      assertTrue(items.get(4).isDisabled(), "delete disabled without selection");
      assertFalse(items.get(3).isDisabled(), "select all enabled for non-empty text");

      menuOf(root).hide();
      field.selectAll();
      openMenu(field);
      items = menuOf(root).items();
      assertFalse(items.get(0).isDisabled(), "copy enabled after selecting");
      assertFalse(items.get(4).isDisabled(), "delete enabled after selecting");
    });
  }

  /** 键盘 / 只读输入框：不可编辑时「粘贴」「撤销」「删除」置灰，「复制」「全选」仍可用。 */
  @Test
  void readOnlyFieldKeepsCopyAndSelectAll() throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("read only");
      field.setEditable(false);
      VBox root = new VBox(field);
      FxTestHarness.scene(root, 320, 200);
      field.selectAll();
      openMenu(field);

      List<PopoverItem> items = menuOf(root).items();
      assertFalse(items.get(0).isDisabled(), "copy stays available");
      assertTrue(items.get(1).isDisabled(), "paste disabled when not editable");
      assertTrue(items.get(2).isDisabled(), "undo disabled when not editable");
      assertFalse(items.get(3).isDisabled(), "select all stays available");
      assertTrue(items.get(4).isDisabled(), "delete disabled when not editable");
    });
  }

  /** 点「复制」把选区写进系统剪贴板。 */
  @Test
  void copyWritesSelectionToClipboard() throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("hello world");
      VBox root = new VBox(field);
      FxTestHarness.scene(root, 320, 200);
      field.selectRange(6, 11);
      openMenu(field);

      menuOf(root).items().get(0).fire();
      assertEquals("world", Clipboard.getSystemClipboard().getString());
    });
  }

  /** 点「粘贴」把剪贴板文字插入光标处。 */
  @Test
  void pasteInsertsClipboardText() throws Exception {
    FxTestHarness.run(() -> {
      ClipboardContent content = new ClipboardContent();
      content.putString("pasted");
      Clipboard.getSystemClipboard().setContent(content);

      FTextField field = new FTextField("ab");
      VBox root = new VBox(field);
      FxTestHarness.scene(root, 320, 200);
      field.positionCaret(1);
      openMenu(field);

      PopoverItem paste = menuOf(root).items().get(1);
      assertFalse(paste.isDisabled(), "paste enabled when clipboard holds text");
      paste.fire();
      assertEquals("apastedb", field.getText());
    });
  }

  /** 点「全选」选中全部文字，再点「删除」清空选区。 */
  @Test
  void selectAllThenDeleteClearsText() throws Exception {
    FxTestHarness.run(() -> {
      FTextField field = new FTextField("abc");
      VBox root = new VBox(field);
      FxTestHarness.scene(root, 320, 200);

      openMenu(field);
      menuOf(root).items().get(3).fire();
      assertEquals(new IndexRange(0, 3), field.getSelection());

      openMenu(field);
      menuOf(root).items().get(4).fire();
      assertEquals("", field.getText());
    });
  }

  /** 多行输入框同样走统一菜单。 */
  @Test
  void textAreaUsesTheSameMenu() throws Exception {
    FxTestHarness.run(() -> {
      FTextArea area = new FTextArea("line one\nline two");
      VBox root = new VBox(area);
      FxTestHarness.scene(root, 360, 240);
      area.selectAll();
      openMenu(area);

      FPopover menu = menuOf(root);
      assertEquals(5, menu.items().size());
      assertFalse(menu.items().get(0).isDisabled(), "copy enabled in text area");
    });
  }

  /**
   * 在控件上发一次右键事件。
   *
   * @param control 输入控件
   */
  private static void openMenu(javafx.scene.control.TextInputControl control) {
    // 真实窗口里的输入框早已完成布局：先跑一次 CSS / 布局，避免「第一次布局才装皮肤」的特殊时序。
    if (control.getScene() != null) {
      control.getScene().getRoot().applyCss();
      control.getScene().getRoot().layout();
    }
    control.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
        0, 0, 0, 0, false, null));
  }

  /**
   * 取挂在场景根上的右键菜单浮层。
   *
   * @param root 场景根
   * @return 浮层
   */
  private static FPopover menuOf(VBox root) {
    return assertInstanceOf(FPopover.class, root.lookup(".f-popover-layer"),
        "input context menu should be an FPopover");
  }

  /**
   * 取指定下标的菜单行文案。
   *
   * @param items 菜单行
   * @param index 下标
   * @return 文案
   */
  private static String labelOf(List<PopoverItem> items, int index) {
    return items.get(index).label().getText();
  }
}
