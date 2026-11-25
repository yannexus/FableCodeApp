package com.fablecode.ui.components;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 消息正文可以鼠标框选并复制；行内代码也是普通 Text，不再用带底色的 Label 打断选区。
 */
class FMessageBodySelectionTest {

    /** 初始化工具包，不显示窗口。 */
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

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 构造一个鼠标事件；坐标用场景坐标，与 FMessageBody 的命中逻辑一致。 */
    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    /** 段首按下、拖到第二段末尾、Ctrl+C：剪贴板拿到两段正文。 */
    @Test
    void dragAcrossParagraphsCopiesBoth() throws Exception {
        fx(() -> {
            FMessageBody body = new FMessageBody();
            body.paragraph("first alpha");
            body.paragraph("second beta");
            StackPane root = new StackPane(body);
            new Scene(root, 400, 200);
            root.applyCss();
            root.layout();

            java.util.List<TextFlow> flows = body.lookupAll(".f-message-paragraph").stream()
                .filter(TextFlow.class::isInstance).map(TextFlow.class::cast).toList();
            assertTrue(flows.size() >= 2, "two paragraphs should be laid out");
            Text first = (Text) flows.get(0).getChildren().getFirst();
            Text second = (Text) flows.get(1).getChildren().getFirst();

            Point2D start = first.localToScene(new Point2D(2, 2));
            Point2D end = second.localToScene(
                new Point2D(second.getLayoutBounds().getWidth() - 2, 2));
            body.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            body.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            assertTrue(first.getSelectionStart() >= 0 && first.getSelectionFill() != null,
                "dragged text should be highlighted, not only copied");

            body.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C,
                false, true, false, false));

            String copied = Clipboard.getSystemClipboard().getString();
            assertNotNull(copied, "Ctrl+C should put text on the clipboard");
            assertTrue(copied.contains("first alpha"), "first paragraph should be copied: " + copied);
            assertTrue(copied.contains("second beta"), "second paragraph should be copied: " + copied);
        });
    }

    /** 行内代码用 Text 承载，选中后也能一起复制。 */
    @Test
    void inlineCodeIsText() throws Exception {
        fx(() -> {
            FMessageBody body = new FMessageBody();
            body.paragraph("run `mvn test` now");
            StackPane root = new StackPane(body);
            new Scene(root, 400, 200);
            root.applyCss();
            root.layout();

            TextFlow flow = (TextFlow) body.lookup(".f-message-paragraph");
            assertNotNull(flow, "paragraph should exist");
            boolean inlineIsText = flow.getChildren().stream()
                .filter(node -> node instanceof Text text
                    && text.getStyleClass().contains("f-message-inline-code"))
                .findFirst().isPresent();
            assertTrue(inlineIsText, "inline code must be Text so it joins the selection");
        });
    }
}
