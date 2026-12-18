package com.fableui.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fableui.ui.testing.FxTestHarness;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 行内系统提示必须完整换行显示，不能把长错误信息省略成一行。 */
class FSystemNoteTest {

  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  @Test
  void longErrorNoteWrapsWithoutEllipsis() throws Exception {
    FxTestHarness.run(() -> {
      String message = "Not added (this agent only reads files inside the session working "
          + "directory): ScreenShot_2026-12-18_155637_470.png";
      FSystemNote note = FSystemNote.error(message);
      StackPane root = new StackPane(note);
      FxTestHarness.scene(root, 360, 200);
      root.applyCss();
      root.layout();

      Label text = (Label) root.lookup(".f-system-note-text");
      assertTrue(text.isWrapText(), "system note text should wrap");
      assertEquals(message, text.getText(), "full message should be kept");
      assertTrue(text.getHeight() > 30, "long message should occupy multiple lines, height="
          + text.getHeight());
      assertTrue(text.getWidth() <= note.getWidth(), "label width must stay inside the note");
    });
  }
}