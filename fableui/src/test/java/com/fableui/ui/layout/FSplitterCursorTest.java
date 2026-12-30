package com.fableui.ui.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fableui.ui.testing.FxTestHarness;
import javafx.event.EventType;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 分隔条拖完后必须把场景光标交还给节点，而不是锁成默认箭头。
 */
class FSplitterCursorTest {

  /** 初始化 JavaFX 工具包，不显示窗口。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** 构造一个鼠标事件；坐标用场景坐标。 */
  private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
    return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
        false, false, false, false, true, false, false, false, false, true, null);
  }

  /** 拖完分隔条后场景光标应回到 null，让可选文字自己的 TEXT 生效。 */
  @Test
  void releaseClearsSceneCursorInsteadOfPinDefault() throws Exception {
    FxTestHarness.run(() -> {
      Region side = new Region();
      side.setMinWidth(120);
      side.setPrefWidth(120);
      Region content = new Region();
      HBox.setHgrow(content, Priority.ALWAYS);

      FSplitter splitter = new FSplitter(FSplitter.Side.LEFT, side);
      HBox row = new HBox(side, splitter, content);
      Scene scene = FxTestHarness.scene(row, 600, 300);
      row.applyCss();
      row.layout();

      assertEquals(Cursor.H_RESIZE, splitter.getCursor(),
          "hovering the splitter should show the resize cursor before dragging");
      splitter.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 300, 100));
      assertEquals(Cursor.H_RESIZE, scene.getCursor(), "dragging should use the resize cursor");

      splitter.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, 300, 100));
      assertNull(scene.getCursor(),
          "scene cursor must be released to null so node TEXT cursors can show");
    });
  }

  /** 场景原本有显式光标时，仍应恢复原值而不是强制 DEFAULT。 */
  @Test
  void releaseRestoresPreviousExplicitCursor() throws Exception {
    FxTestHarness.run(() -> {
      Region side = new Region();
      Region content = new Region();
      FSplitter splitter = new FSplitter(FSplitter.Side.LEFT, side);
      HBox row = new HBox(side, splitter, content);
      Scene scene = FxTestHarness.scene(row, 600, 300);
      scene.setCursor(Cursor.CROSSHAIR);

      splitter.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 300, 100));
      splitter.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, 300, 100));
      assertEquals(Cursor.CROSSHAIR, scene.getCursor(), "previous custom cursor must be restored");
    });
  }
}
