package com.fablecode.ui.components;

import com.fablecode.ui.TestStylesheets;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.layout.FFlex;
import java.util.ArrayList;
import java.util.List;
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
import javafx.scene.text.TextFlow;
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

    /**
     * 长正文不能压缩标记列：序号保持单行，且各列表项正文左缘按层级对齐。
     */
    @Test
    void listMarkersKeepTheirColumnAndIndent() throws Exception {
        fx(() -> {
            FMessage message = FMessage.assistant("Claude", "10:24");
            message.body().listItem("1.", 0, List.of(FMessageBody.Inline.text("短内容")));
            message.body().listItem("2.", 0,
                List.of(FMessageBody.Inline.text("长内容".repeat(60))));
            message.body().bullet("圆点项");
            message.body().listItem("•", 1, List.of(FMessageBody.Inline.text("嵌套项")));
            message.body().listItem("10.", 0,
                List.of(FMessageBody.Inline.text("两位序号".repeat(40))));

            VBox root = new VBox(message);
            // 参照文本与标记同字体：标记被压窄时 "2." 会折成两行，高度随之翻倍。
            Text reference = new Text("2.");
            reference.getStyleClass().add("f-message-bullet-mark");
            root.getChildren().add(reference);
            Scene scene = new Scene(root, 500, 600);
            scene.getStylesheets().add(TestStylesheets.url("components/components.css"));
            root.applyCss();
            root.layout();

            List<FFlex> rows = new ArrayList<>();
            for (Node node : message.body().getChildren()) {
                if (node instanceof FFlex row && row.getStyleClass().contains("f-message-bullet")) {
                    rows.add(row);
                }
            }
            assertEquals(5, rows.size());
            double[] expectedX = {22.5, 22.5, 22.5, 42.5};
            for (int index = 0; index < expectedX.length; index++) {
                FFlex row = rows.get(index);
                TextFlow content = (TextFlow) row.getChildren().get(1);
                assertEquals(expectedX[index], content.getLayoutX(), 0.51,
                    "list row " + index + " should align on the shared marker column");
                Text mark = (Text) ((TextFlow) row.getChildren().get(0)).getChildren().get(0);
                assertEquals(reference.getLayoutBounds().getHeight(),
                    mark.getLayoutBounds().getHeight(), 0.51,
                    "marker '" + mark.getText() + "' must stay on one line");
            }
            Text longMark = (Text) ((TextFlow) rows.get(1).getChildren().get(0)).getChildren().get(0);
            assertEquals(reference.getLayoutBounds().getWidth(),
                longMark.getLayoutBounds().getWidth(), 0.51,
                "the '.' of '2.' must not be pushed to a second line");
            // 两位数序号与一位数共用同一条正文左缘：标记列按两位数取宽，第 10 项不得整体右移。
            TextFlow twoDigit = (TextFlow) rows.get(4).getChildren().get(1);
            assertEquals(expectedX[0], twoDigit.getLayoutX(), 0.51,
                "two-digit marker must not shift the text column: " + twoDigit.getLayoutX());
            Text twoDigitMark = (Text) ((TextFlow) rows.get(4).getChildren().get(0))
                .getChildren().get(0);
            assertEquals(reference.getLayoutBounds().getHeight(),
                twoDigitMark.getLayoutBounds().getHeight(), 0.51,
                "two-digit marker must stay on one line");
        });
    }
}
