package com.fablecode.ui.components;

import com.fableui.ui.components.FTextSelection;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 列表圆点与正文共用基线；圆点是排版装饰，不进入选区与复制。
 */
class FMessageBodyListTest {

    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
    }

    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    /** 圆点用 TextFlow 排版后，基线与正文完全一致（不再落进符号字体回退）。 */
    @Test
    void bulletMarkSharesBaselineWithText() throws Exception {
        fx(() -> {
            FMessage message = FMessage.assistant("Claude", "10:24")
                .bullet("列表正文与圆点同基线");
            VBox root = new VBox(message);
            Scene scene = new Scene(root, 640, 200);
            root.applyCss();
            root.layout();
            assertTrue(scene.getRoot() == root);

            Text mark = (Text) root.lookup(".f-message-bullet-mark");
            Text body = (Text) root.lookup(".f-message-text");
            assertEquals(mark.getBaselineOffset(), body.getBaselineOffset(), 0.01,
                "mark and body must use the same font metrics");
            assertEquals(mark.localToScene(0, 0).getY(), body.localToScene(0, 0).getY(), 0.01,
                "mark and body must be top-aligned so their baselines coincide");
        });
    }

    /** 圆点是装饰：正文可选，圆点不进选区与复制文本。 */
    @Test
    void bulletMarkIsNotSelected() throws Exception {
        fx(() -> {
            FMessage message = FMessage.assistant("Claude", "10:24")
                .bullet("列表正文可选");
            VBox root = new VBox(message);
            FTextSelection selection = FTextSelection.install(root);
            new Scene(root, 640, 200);
            root.applyCss();
            root.layout();

            Text body = (Text) root.lookup(".f-message-text");
            double width = body.getLayoutBounds().getWidth();
            Point2D start = body.localToScene(1, 8);
            Point2D end = body.localToScene(width - 1, 8);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));

            assertTrue(selection.hasSelection());
            assertTrue(selection.selectedText().contains("列表正文可选"),
                selection.selectedText());
            assertFalse(selection.selectedText().contains("•"),
                "bullet mark must be excluded from the selection: " + selection.selectedText());
            for (Node mark : root.lookupAll(".f-message-bullet-mark")) {
                assertTrue(mark.getStyleClass().contains(FTextSelection.IGNORE_CLASS));
            }
        });
    }
}
