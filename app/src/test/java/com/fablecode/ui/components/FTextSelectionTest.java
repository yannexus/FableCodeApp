package com.fablecode.ui.components;

import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationView;
import com.fableui.ui.components.FStatusRow;
import com.fableui.ui.components.FSystemNote;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.components.PopoverItem;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话文本选区：整个消息列一套选区、蓝色背景画在文字下方、跨块复制与右键动作。
 */
class FTextSelectionTest {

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

    /** 构造一个鼠标事件；坐标用场景坐标。 */
    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    /** 一个带正文、代码块、工具行和系统提示的会话列。 */
    private static Fixture fixture(AtomicReference<String> added) {
        VBox root = new VBox(10);
        FMessage message = FMessage.assistant("Claude", "10:24")
            .paragraph("first alpha")
            .paragraph("second beta");
        FCodeBlock code = FCodeBlock.of("java", "int x = 1;");
        FStatusRow tool = FStatusRow.of("mvn test")
            .argument("-pl app")
            .status(FStatusRow.Status.OK, "ok")
            .duration("1.2s");
        FSystemNote note = FSystemNote.info("system note");
        root.getChildren().addAll(message, code, tool, note);
        FTextSelection selection = FTextSelection.install(root)
            .addToChatLabel("Add to chat input")
            .onAddToChat(added::set);
        Scene scene = new Scene(root, 640, 420);
        root.applyCss();
        root.layout();
        return new Fixture(root, scene, selection, message, code, note);
    }

    /** 从第一段开头拖到系统提示末尾。 */
    private static void selectWholeThread(Fixture fixture) {
        Text first = firstParagraph(fixture.message());
        Label note = noteText(fixture.root());
        Point2D start = first.localToScene(1, 2);
        Point2D end = note.localToScene(
            note.getLayoutBounds().getWidth() - 1, note.getLayoutBounds().getHeight() - 1);
        fixture.root().fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
        fixture.root().fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
        fixture.root().fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
    }

    /** 第一段正文的 Text。 */
    private static Text firstParagraph(FMessage message) {
        for (Node child : message.body().getChildren()) {
            if (child instanceof TextFlow flow) {
                return (Text) flow.getChildren().getFirst();
            }
        }
        throw new IllegalStateException("message has no paragraph");
    }

    /** 系统提示的文本 Label。 */
    private static Label noteText(Node root) {
        return (Label) root.lookup(".f-system-note-text");
    }

    /** 整个消息列可跨段、跨组件选择，高亮是文字下方的画布。 */
    @Test
    void dragAcrossBlocksHighlightsBehindTextAndCopiesContent() throws Exception {
        fx(() -> {
            Fixture fixture = fixture(new AtomicReference<>());
            javafx.scene.paint.Paint fill = firstParagraph(fixture.message()).getFill();
            selectWholeThread(fixture);
            FTextSelection selection = fixture.selection();

            assertTrue(selection.hasSelection(), "drag should create a selection");
            String selected = selection.selectedText();
            assertTrue(selected.contains("first alpha"), selected);
            assertTrue(selected.contains("second beta"), selected);
            assertTrue(selected.contains("int x = 1;"), selected);
            assertTrue(selected.contains("mvn test -pl app"), selected);
            assertTrue(selected.contains("system note"), selected);
            assertFalse(selected.contains("Claude"), "author name is chrome: " + selected);
            assertFalse(selected.contains("10:24"), "time is chrome: " + selected);
            assertFalse(selected.contains("java"), "code language is chrome: " + selected);
            assertFalse(selected.contains("Copy"), "copy button is chrome: " + selected);
            assertFalse(selected.contains("1.2s"), "duration is chrome: " + selected);

            List<Node> layers = fixture.root().lookupAll(".f-text-selection-layer").stream().toList();
            assertFalse(layers.isEmpty(), "a highlight canvas should be mounted");
            assertTrue(layers.stream().anyMatch(node -> node instanceof javafx.scene.shape.Path path
                && path.getBoundsInParent().getWidth() > 0
                && path.getBoundsInParent().getHeight() > 0),
                "highlight layer should have a drawn area");

            Text text = firstParagraph(fixture.message());
            assertEquals(-1, text.getSelectionStart(),
                "selection must not use Text.selectionFill (it recolors glyphs only)");
            assertEquals(fill, text.getFill(), "text fill must stay unchanged");

            fixture.root().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C,
                false, true, false, false));
            String copied = Clipboard.getSystemClipboard().getString();
            assertNotNull(copied, "Ctrl+C should put text on the clipboard");
            assertTrue(copied.contains("first alpha"), copied);
            assertTrue(copied.contains("system note"), copied);
        });
    }

    /** 拖选结束后的那次点击被吞掉，工具行不会误展开。 */
    @Test
    void dragSuppressesFollowingClick() throws Exception {
        fx(() -> {
            Fixture fixture = fixture(new AtomicReference<>());
            AtomicInteger clicks = new AtomicInteger();
            fixture.root().addEventHandler(MouseEvent.MOUSE_CLICKED,
                event -> clicks.incrementAndGet());
            selectWholeThread(fixture);

            fixture.root().fireEvent(mouse(MouseEvent.MOUSE_CLICKED, 5, 5));
            assertEquals(0, clicks.get(), "the click after a drag must be suppressed");
        });
    }

    /** 单击文字不进入选区，原有单击行为（工具行展开等）不受影响。 */
    @Test
    void simpleClickKeepsExistingBehavior() throws Exception {
        fx(() -> {
            Fixture fixture = fixture(new AtomicReference<>());
            AtomicInteger clicks = new AtomicInteger();
            fixture.root().addEventHandler(MouseEvent.MOUSE_CLICKED,
                event -> clicks.incrementAndGet());
            Text first = firstParagraph(fixture.message());
            Point2D point = first.localToScene(2, 2);
            fixture.root().fireEvent(mouse(MouseEvent.MOUSE_PRESSED, point.getX(), point.getY()));
            fixture.root().fireEvent(mouse(MouseEvent.MOUSE_RELEASED, point.getX(), point.getY()));
            fixture.root().fireEvent(mouse(MouseEvent.MOUSE_CLICKED, point.getX(), point.getY()));

            assertFalse(fixture.selection().hasSelection(), "click without drag must not select");
            assertEquals(1, clicks.get(), "click must still reach its normal handler");
        });
    }

    /** 点击按钮不清除选区。 */
    @Test
    void clickingButtonKeepsSelection() throws Exception {
        fx(() -> {
            Fixture fixture = fixture(new AtomicReference<>());
            selectWholeThread(fixture);
            assertTrue(fixture.selection().hasSelection());

            Button button = new Button("action");
            fixture.root().getChildren().add(button);
            fixture.root().applyCss();
            fixture.root().layout();
            button.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 4, 4));
            assertTrue(fixture.selection().hasSelection(),
                "pressing a button must not clear the conversation selection");
        });
    }

    /** 右键选区弹菜单，第二条把纯文本交给应用层输入框。 */
    @Test
    void contextMenuAddsSelectionToChatInput() throws Exception {
        fx(() -> {
            AtomicReference<String> added = new AtomicReference<>();
            Fixture fixture = fixture(added);
            selectWholeThread(fixture);
            String expected = fixture.selection().selectedText();

            // 事件目标是正文里的 Label，而不是选区根节点：确认菜单路径在任意后代上都能命中。
            Label note = noteText(fixture.root());
            Point2D point = note.localToScene(2, 2);
            note.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                point.getX(), point.getY(), point.getX(), point.getY(), false, null));

            List<PopoverItem> items = fixture.selection().menu().items();
            assertEquals(2, items.size(), "menu should contain copy and add-to-chat");
            assertEquals(expected, fixture.selection().selectedText());
            items.get(1).fire();
            assertEquals(expected, added.get(), "add-to-chat receives the selected plain text");
        });
    }

    /** 会话视图把整套消息列交给一个选区控制器，重建时清空选区。 */
    @Test
    void conversationViewSharesSelectionAcrossMessages() throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            Scene scene = new Scene(view, 640, 480);
            view.setItems(List.of(
                ChatMessage.user("hello from user", "10:00"),
                ChatMessage.agent("world from agent", "10:01")));
            view.applyCss();
            view.layout();

            FTextSelection selection = view.textSelection();
            List<TextFlow> paragraphs = view.lookupAll(".f-message-paragraph").stream()
                .filter(node -> node instanceof TextFlow)
                .map(node -> (TextFlow) node)
                .toList();
            assertEquals(2, paragraphs.size());
            Text first = (Text) paragraphs.getFirst().getChildren().getFirst();
            Text last = (Text) paragraphs.getLast().getChildren().getLast();
            Point2D start = first.localToScene(1, 2);
            Point2D end = last.localToScene(
                last.getLayoutBounds().getWidth() - 1,
                last.getLayoutBounds().getHeight() - 1);
            first.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            last.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            last.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));

            assertTrue(selection.hasSelection(), "conversation view must install one shared selection");
            String selected = selection.selectedText();
            assertTrue(selected.contains("hello from user"), selected);
            assertTrue(selected.contains("world from agent"), selected);

            view.setItems(List.of(ChatMessage.user("replaced", "10:02")));
            view.applyCss();
            view.layout();
            assertFalse(selection.hasSelection(), "replacing the transcript must clear the selection");
            assertTrue(scene.getRoot() == view);
        });
    }

    /** Esc 取消选区。 */
    @Test
    void escapeClearsSelection() throws Exception {
        fx(() -> {
            Fixture fixture = fixture(new AtomicReference<>());
            selectWholeThread(fixture);
            assertTrue(fixture.selection().hasSelection());

            fixture.root().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.ESCAPE, false, false, false, false));
            assertFalse(fixture.selection().hasSelection(), "Esc must cancel the selection");
        });
    }

    /** 键位按动作 id 注入：改绑后默认 Esc / Ctrl+C 不再生效，新绑定生效。 */
    @Test
    void keyMatcherOverridesDefaultShortcuts() throws Exception {
        fx(() -> {
            Fixture fixture = fixture(new AtomicReference<>());
            AtomicReference<String> copied = new AtomicReference<>();
            fixture.selection()
                .onCopy(copied::set)
                .keyMatcher((action, code, shift, ctrl, alt) -> {
                    if (FTextSelection.ACTION_CANCEL_SELECTION.equals(action)) {
                        return code == KeyCode.F1 && !shift && !ctrl && !alt;
                    }
                    if (FTextSelection.ACTION_COPY_SELECTION.equals(action)) {
                        return code == KeyCode.Y && !shift && ctrl && !alt;
                    }
                    return false;
                });
            selectWholeThread(fixture);
            assertTrue(fixture.selection().hasSelection());

            fixture.root().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                false, false, false, false));
            assertTrue(fixture.selection().hasSelection(), "unbound Esc must not clear the selection");
            fixture.root().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.C,
                false, true, false, false));
            assertNull(copied.get(), "unbound Ctrl+C must not copy");

            fixture.root().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F1,
                false, false, false, false));
            assertFalse(fixture.selection().hasSelection(), "bound cancel key must clear the selection");

            selectWholeThread(fixture);
            copied.set(null);
            fixture.root().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.Y,
                false, true, false, false));
            assertNotNull(copied.get(), "bound copy key must copy");
            assertTrue(copied.get().contains("first alpha"), copied.get());
        });
    }

    /** 普通段落是单字体 TextFlow，高亮同样要补回 Text.rangeShape 的上下抗锯齿边。 */
    @Test
    void paragraphSelectionKeepsFullLineBox() throws Exception {
        fx(() -> {
            FMessageBody body = new FMessageBody().paragraph("正文 only");
            VBox root = new VBox(body);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 600, 300);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            TextFlow flow = (TextFlow) root.lookup(".f-message-paragraph");
            Text text = (Text) flow.getChildren().getFirst();
            Point2D start = flow.localToScene(1, 7);
            Point2D end = flow.localToScene(flow.getWidth() - 1, 7);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
            assertEquals("正文 only", selection.selectedText());

            List<Node> layers = root.lookupAll(".f-text-selection-layer").stream().toList();
            assertEquals(1, layers.size(), "paragraph should have one highlight host");
            javafx.scene.shape.Path raw = new javafx.scene.shape.Path();
            raw.getElements().setAll(text.rangeShape(0, text.getText().length()));
            double rawHeight = raw.getBoundsInLocal().getHeight();
            assertTrue(layers.getFirst().getBoundsInParent().getHeight() >= rawHeight - 0.5,
                "paragraph highlight must keep the full TextFlow line box: raw=" + rawHeight
                    + " highlight=" + layers.getFirst().getBoundsInParent().getHeight());
        });
    }
    /** 代码正文 Label 的行盒底部偏重，高亮必须向上抬，不能贴住文字上沿。 */
    @Test
    void codeBlockSelectionLeavesTopGap() throws Exception {
        fx(() -> {
            FCodeBlock code = FCodeBlock.of("text", "line one\nline two");
            VBox root = new VBox(code);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 600, 220);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            Label label = (Label) code.lookup(".f-code-text");
            Text text = (Text) label.lookup(".text");
            Point2D start = text.localToScene(1, 2);
            Point2D end = text.localToScene(text.getLayoutBounds().getWidth() - 1, 2);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
            assertEquals("line one", selection.selectedText());

            Point2D lineTop = text.localToScene(text.getBoundsInLocal().getMinX(),
                text.getBoundsInLocal().getMinY());
            List<Node> layers = root.lookupAll(".f-text-selection-layer").stream().toList();
            assertEquals(1, layers.size(), "code block should have one highlight host");
            Bounds layerScene = layers.getFirst().localToScene(layers.getFirst().getBoundsInLocal());
            assertTrue(layerScene.getMinY() <= lineTop.getY() - 1.5,
                "code highlight must leave top padding: lineTop=" + lineTop.getY()
                    + " highlightTop=" + layerScene.getMinY());
        });
    }
    /** 表格单元格是单字体 TextFlow，高亮不能被当成行内代码混排而截短。 */
    @Test
    void tableCellSelectionKeepsFullLineBox() throws Exception {
        fx(() -> {
            FMessageTable table = new FMessageTable(
                List.of(List.of(FMessageBody.Inline.text("Name"))),
                List.of(List.of(List.of(FMessageBody.Inline.text("Alpha")))),
                List.of(javafx.scene.text.TextAlignment.LEFT));
            VBox root = new VBox(table);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 600, 300);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            TextFlow flow = table.lookupAll(".f-message-table-cell-text").stream()
                .map(node -> (TextFlow) node)
                .filter(candidate -> ((Text) candidate.getChildren().getFirst()).getText().equals("Alpha"))
                .findFirst().orElseThrow();
            Text text = (Text) flow.getChildren().getFirst();
            Point2D start = flow.localToScene(1, 7);
            Point2D end = flow.localToScene(flow.getWidth() - 1, 7);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
            assertEquals("Alpha", selection.selectedText());

            List<Node> layers = root.lookupAll(".f-text-selection-layer").stream().toList();
            assertEquals(1, layers.size(), "one table cell should have one highlight host");
            javafx.scene.shape.Path raw = new javafx.scene.shape.Path();
            raw.getElements().setAll(text.rangeShape(0, text.getText().length()));
            double rawHeight = raw.getBoundsInLocal().getHeight();
            assertTrue(layers.getFirst().getBoundsInParent().getHeight() >= rawHeight - 0.5,
                "cell highlight must keep the full TextFlow line box: raw=" + rawHeight
                    + " highlight=" + layers.getFirst().getBoundsInParent().getHeight());
            Point2D lineTop = text.localToScene(text.getBoundsInLocal().getMinX(),
                text.getBoundsInLocal().getMinY());
            Bounds layerScene = layers.getFirst().localToScene(layers.getFirst().getBoundsInLocal());
            assertTrue(layerScene.getMinY() <= lineTop.getY() - 2.5,
                "cell highlight must leave top padding: lineTop=" + lineTop.getY()
                    + " highlightTop=" + layerScene.getMinY());
        });
    }
    /** 工具行 / detail 的 Label 文字：高亮必须用 LabeledText 的完整行盒，不能再按字体行高截平。 */
    @Test
    void labelSelectionKeepsFullLabelLineBox() throws Exception {
        fx(() -> {
            assertLabelSelectionBand(false);
            assertLabelSelectionBand(true);
        });
    }

    /** 选中单行名称或三行 detail，断言高亮高度不小于 LabeledText 的完整行盒。 */
    private static void assertLabelSelectionBand(boolean detail) {
        VBox root = new VBox(10);
        FStatusRow row = FStatusRow.of("读取文件").argument("docs/UI_DESIGN.md")
            .compact().arrowSlot(true);
        if (detail) {
            row.detail("line one\nline two\nline three");
        }
        root.getChildren().add(row);
        FTextSelection selection = FTextSelection.install(root);
        new Scene(root, 640, 220);
        root.applyCss();
        root.layout();
        row.setExpanded(detail);
        root.applyCss();
        root.layout();

        Label label = (Label) row.lookup(detail ? ".f-status-detail-text" : ".f-status-row-name");
        Text text = (Text) label.lookup(".text");
        Point2D start = label.localToScene(2, detail ? 10 : label.getHeight() / 2);
        Point2D end = label.localToScene(label.getWidth() - 2,
            detail ? label.getHeight() - 10 : label.getHeight() / 2);
        root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
        root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
        root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
        assertTrue(selection.selectedText().contains(text.getText()), selection.selectedText());

        List<Node> layers = root.lookupAll(".f-text-selection-layer").stream().toList();
        assertEquals(1, layers.size(), "one label should have one highlight host");
        double textBoxHeight = text.getBoundsInLocal().getHeight();
        assertTrue(layers.getFirst().getBoundsInParent().getHeight() >= textBoxHeight - 0.5,
            "highlight must cover the full LabeledText line box: text=" + textBoxHeight
                + " highlight=" + layers.getFirst().getBoundsInParent().getHeight());
    }
    /** 选中范围内的文字色不被选区影响。 */
    @Test
    void highlightDoesNotRecolorText() throws Exception {
        fx(() -> {
            Fixture fixture = fixture(new AtomicReference<>());
            Text first = firstParagraph(fixture.message());
            javafx.scene.paint.Paint before = first.getFill();
            selectWholeThread(fixture);
            assertEquals(before, first.getFill());
            assertEquals(-1, first.getSelectionStart());
            assertEquals(-1, first.getSelectionEnd());
        });
    }

    /** 行内代码撑高行盒时，高亮仍按正文行高居中，不在文字下方多出一截。 */
    @Test
    void inlineCodeKeepsHighlightCenteredOnBodyText() throws Exception {
        fx(() -> {
            VBox root = new VBox(10);
            FMessage message = FMessage.assistant("Claude", "10:24")
                .bullet("`9b7ed7a` 完成会话内容文本选中修复");
            root.getChildren().add(message);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 640, 200);
            root.applyCss();
            root.layout();
            assertTrue(scene.getRoot() == root);

            TextFlow flow = (TextFlow) root.lookup(".f-message-paragraph");
            Text code = (Text) flow.getChildren().getFirst();
            Text body = (Text) flow.getChildren().getLast();
            double textWidth = code.getLayoutBounds().getWidth() + body.getLayoutBounds().getWidth();
            Point2D start = flow.localToScene(1, 8);
            Point2D end = flow.localToScene(textWidth - 2, 8);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));

            assertTrue(selection.selectedText().contains(code.getText()));
            assertTrue(selection.selectedText().contains(body.getText()));
            List<Node> layers = root.lookupAll(".f-text-selection-layer").stream().toList();
            assertEquals(1, layers.size());
            Text probe = new Text("Xg");
            probe.setFont(body.getFont());
            double bodyLineHeight = probe.getLayoutBounds().getHeight();
            assertEquals(bodyLineHeight, layers.getFirst().getBoundsInParent().getHeight(), 0.5,
                "highlight must use the body line height, not the deeper inline-code line box");
        });
    }

    /** 表格单元格带内边距时，按在首字符内部或左侧内边距起拖，首字符都不能被丢掉。 */
    @Test
    void tableCellFirstCharacterIsSelectable() throws Exception {
        fx(() -> {
            for (javafx.scene.text.TextAlignment alignment : List.of(
                javafx.scene.text.TextAlignment.LEFT,
                javafx.scene.text.TextAlignment.CENTER,
                javafx.scene.text.TextAlignment.RIGHT)) {
                VBox root = new VBox();
                FMessageTable table = new FMessageTable(
                    List.of(List.of(FMessageBody.Inline.text("Name")),
                        List.of(FMessageBody.Inline.text("Status"))),
                    List.of(List.of(List.of(FMessageBody.Inline.text("Alpha")),
                        List.of(FMessageBody.Inline.text("done")))),
                    List.of(alignment, alignment));
                root.getChildren().add(table);
                FTextSelection selection = FTextSelection.install(root);
                new Scene(root, 640, 240);
                root.applyCss();
                root.layout();

                TextFlow cell = table.lookupAll(".f-message-table-cell-text").stream()
                    .filter(node -> node instanceof TextFlow flow
                        && flow.getChildren().size() == 1
                        && ((Text) flow.getChildren().getFirst()).getText().equals("Alpha"))
                    .map(node -> (TextFlow) node).findFirst().orElseThrow();
                // 生产表格的内边距已移到外层 StackPane；这里仍覆盖 TextFlow 自带内边距时的命中修正。
                cell.setStyle("-fx-padding: 6 10 6 10;");
                root.applyCss();
                root.layout();

                Text alpha = (Text) cell.getChildren().getFirst();
                double width = alpha.getLayoutBounds().getWidth();
                // -5：左侧内边距；5 / 7.5：首字符内部，旧命中会直接越过首字符。
                for (double pressLocalX : new double[] {-5, 5, 7.5}) {
                    Point2D start = alpha.localToScene(pressLocalX, 7);
                    Point2D end = alpha.localToScene(width - 1, 7);
                    root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
                    root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
                    root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));

                    assertEquals("Alpha", selection.selectedText(),
                        "press at " + pressLocalX + "px (" + alignment
                            + ") must anchor at character 0");
                }
            }
        });
    }

    /** 测试夹具。 */
    private record Fixture(VBox root, Scene scene, FTextSelection selection,
                           FMessage message, FCodeBlock code, FSystemNote note) {
    }
}