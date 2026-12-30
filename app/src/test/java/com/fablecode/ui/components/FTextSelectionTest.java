package com.fablecode.ui.components;

import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationView;
import com.fableui.ui.components.FStatusRow;
import com.fableui.ui.components.FSystemNote;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.components.PopoverItem;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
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
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    /** 所有选区共用一条垂直标准：高亮带与被选文字行盒中心对齐，上下余量均分。 */
    private static void assertBandCenteredOnText(Text text, Node layer, int selectedLength) {
        Bounds textScene = text.localToScene(elementsBounds(text.rangeShape(0, selectedLength)));
        Bounds layerScene = layer.localToScene(layer.getBoundsInLocal());
        double textCenter = (textScene.getMinY() + textScene.getMaxY()) / 2.0;
        double bandCenter = (layerScene.getMinY() + layerScene.getMaxY()) / 2.0;
        assertEquals(textCenter, bandCenter, 0.6,
            "selection must be vertically centered on the text line box: textCenter=" + textCenter
                + " bandCenter=" + bandCenter + " text=" + textScene + " band=" + layerScene);
        assertTrue(layerScene.getHeight() >= textScene.getHeight() - 0.5,
            "selection must cover the text line box: text=" + textScene + " band=" + layerScene);
    }

    /** rangeShape 返回的直线路径包围盒（不依赖 Path 的描边包围盒）。 */
    private static Bounds elementsBounds(javafx.scene.shape.PathElement[] elements) {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (javafx.scene.shape.PathElement element : elements) {
            if (element instanceof javafx.scene.shape.MoveTo move) {
                minX = Math.min(minX, move.getX());
                maxX = Math.max(maxX, move.getX());
                minY = Math.min(minY, move.getY());
                maxY = Math.max(maxY, move.getY());
            } else if (element instanceof javafx.scene.shape.LineTo line) {
                minX = Math.min(minX, line.getX());
                maxX = Math.max(maxX, line.getX());
                minY = Math.min(minY, line.getY());
                maxY = Math.max(maxY, line.getY());
            } else if (element instanceof javafx.scene.shape.HLineTo line) {
                minX = Math.min(minX, line.getX());
                maxX = Math.max(maxX, line.getX());
            } else if (element instanceof javafx.scene.shape.VLineTo line) {
                minY = Math.min(minY, line.getY());
                maxY = Math.max(maxY, line.getY());
            }
        }
        return new javafx.geometry.BoundingBox(minX, minY, maxX - minX, maxY - minY);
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

    /** 把选区 Path 的直线子路径拆成宿主角度的矩形包围盒（不含曲线）。 */
    private static List<Bounds> pathRects(javafx.scene.shape.Path path) {
        List<Bounds> rects = new ArrayList<>();
        List<javafx.scene.shape.PathElement> subpath = new ArrayList<>();
        for (javafx.scene.shape.PathElement element : path.getElements()) {
            if (element instanceof javafx.scene.shape.MoveTo && !subpath.isEmpty()) {
                addPathRect(rects, subpath);
                subpath.clear();
            }
            subpath.add(element);
            if (element instanceof javafx.scene.shape.ClosePath) {
                addPathRect(rects, subpath);
                subpath.clear();
            }
        }
        if (!subpath.isEmpty()) {
            addPathRect(rects, subpath);
        }
        return rects;
    }

    private static void addPathRect(List<Bounds> rects,
            List<javafx.scene.shape.PathElement> subpath) {
        Bounds bounds = elementsBounds(subpath.toArray(javafx.scene.shape.PathElement[]::new));
        if (bounds.getWidth() > 0 && bounds.getHeight() > 0) {
            rects.add(bounds);
        }
    }

    /** 两个最小 TextFlow 组成同宿主竖向布局，返回根节点与两段文字。 */
    private static VBox twoParagraphRoot(double spacing, boolean shiftSecondRight) {
        TextFlow firstFlow = new TextFlow(new Text("alpha"));
        TextFlow secondFlow = new TextFlow(new Text("beta"));
        if (shiftSecondRight) {
            secondFlow.setTranslateX(180);
        }
        return new VBox(spacing, firstFlow, secondFlow);
    }

    private static void dragBetweenFlows(VBox root, TextFlow firstFlow, TextFlow secondFlow) {
        Text first = (Text) firstFlow.getChildren().getFirst();
        Text last = (Text) secondFlow.getChildren().getFirst();
        Point2D start = first.localToScene(1, first.getLayoutBounds().getHeight() / 2.0);
        Point2D end = last.localToScene(last.getLayoutBounds().getWidth() - 1,
            last.getLayoutBounds().getHeight() / 2.0);
        root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
        root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
        root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
    }

    /** 同一宿主内小间隙、水平有交叠的相邻选区带会补出桥接矩形。 */
    @Test
    void bridgesSmallVerticalGapBetweenOverlappingBands() throws Exception {
        fx(() -> {
            VBox root = twoParagraphRoot(6, false);
            FTextSelection selection = FTextSelection.install(root).bridgeGaps(12);
            Scene scene = new Scene(root, 420, 300);
            root.applyCss();
            root.layout();
            TextFlow firstFlow = (TextFlow) root.getChildren().get(0);
            TextFlow secondFlow = (TextFlow) root.getChildren().get(1);
            dragBetweenFlows(root, firstFlow, secondFlow);

            assertTrue(selection.hasSelection());
            javafx.scene.shape.Path layer =
                (javafx.scene.shape.Path) root.lookup(".f-text-selection-layer");
            assertNotNull(layer, "selection layer should be mounted on the shared host");
            List<Bounds> rects = pathRects(layer).stream()
                .sorted((a, b) -> Double.compare(a.getMinY(), b.getMinY()))
                .toList();
            assertEquals(3, rects.size(), "two text bands plus one bridge: " + rects);
            Bounds upper = rects.get(0);
            Bounds bridge = rects.get(1);
            Bounds lower = rects.get(2);
            assertTrue(lower.getMinY() > upper.getMaxY() + 0.5, "fixture should have a gap");
            assertTrue(bridge.getMinY() <= upper.getMaxY() + 0.01,
                "bridge must touch the upper band: bridge=" + bridge + " upper=" + upper);
            assertTrue(bridge.getMaxY() >= lower.getMinY() - 0.01,
                "bridge must touch the lower band: bridge=" + bridge + " lower=" + lower);
            assertEquals(Math.max(upper.getMinX(), lower.getMinX()), bridge.getMinX(), 0.01,
                "bridge spans the horizontal overlap only");
            assertEquals(Math.min(upper.getMaxX(), lower.getMaxX()), bridge.getMaxX(), 0.01,
                "bridge spans the horizontal overlap only");
        });
    }

    /** 超过阈值的段落间距或水平不交叠的选区带不桥接。 */
    @Test
    void doesNotBridgeLargeGapOrDisjointBands() throws Exception {
        fx(() -> {
            VBox largeGapRoot = twoParagraphRoot(30, false);
            FTextSelection largeSelection = FTextSelection.install(largeGapRoot).bridgeGaps(12);
            new Scene(largeGapRoot, 420, 300);
            largeGapRoot.applyCss();
            largeGapRoot.layout();
            dragBetweenFlows(largeGapRoot,
                (TextFlow) largeGapRoot.getChildren().get(0),
                (TextFlow) largeGapRoot.getChildren().get(1));
            assertTrue(largeSelection.hasSelection());
            javafx.scene.shape.Path largeLayer =
                (javafx.scene.shape.Path) largeGapRoot.lookup(".f-text-selection-layer");
            assertEquals(2, pathRects(largeLayer).size(), "gap over threshold must stay open");

            VBox disjointRoot = twoParagraphRoot(6, true);
            FTextSelection disjointSelection = FTextSelection.install(disjointRoot).bridgeGaps(12);
            new Scene(disjointRoot, 420, 300);
            disjointRoot.applyCss();
            disjointRoot.layout();
            dragBetweenFlows(disjointRoot,
                (TextFlow) disjointRoot.getChildren().get(0),
                (TextFlow) disjointRoot.getChildren().get(1));
            assertTrue(disjointSelection.hasSelection());
            javafx.scene.shape.Path disjointLayer =
                (javafx.scene.shape.Path) disjointRoot.lookup(".f-text-selection-layer");
            assertEquals(2, pathRects(disjointLayer).size(),
                "horizontally disjoint bands must not be bridged");
        });
    }

    /** 会话视图对同一条消息的跨段落选区启用桥接，真实正文间距也能连成整片。 */
    @Test
    void conversationSelectionBridgesParagraphGaps() throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            Scene scene = new Scene(view, 640, 480);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            view.setItems(List.of(ChatMessage.agent("first alpha\n\nsecond beta", "10:00")));
            view.applyCss();
            view.layout();

            List<TextFlow> paragraphs = view.lookupAll(".f-message-paragraph").stream()
                .filter(node -> node instanceof TextFlow)
                .map(node -> (TextFlow) node)
                .toList();
            assertEquals(2, paragraphs.size(), "markdown should produce two paragraphs");
            Text first = (Text) paragraphs.getFirst().getChildren().getFirst();
            Text last = (Text) paragraphs.getLast().getChildren().getLast();
            Point2D start = first.localToScene(1, first.getLayoutBounds().getHeight() / 2.0);
            Point2D end = last.localToScene(last.getLayoutBounds().getWidth() - 1,
                last.getLayoutBounds().getHeight() / 2.0);
            first.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            last.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            last.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));

            assertTrue(view.textSelection().hasSelection());
            javafx.scene.shape.Path layer = view.lookupAll(".f-text-selection-layer").stream()
                .filter(node -> node instanceof javafx.scene.shape.Path p
                    && pathRects(p).size() >= 3)
                .map(node -> (javafx.scene.shape.Path) node)
                .findFirst()
                .orElse(null);
            assertNotNull(layer, "conversation selection should contain a bridge between paragraphs");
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

    /** 普通段落是单字体 TextFlow，高亮必须与行盒中心对齐。 */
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
            assertBandCenteredOnText(text, layers.getFirst(), text.getText().length());
        });
    }
    /** 拖动过程中每一帧都必须有背景；流式重建短暂没有 run 时也不能把上一帧清掉。 */
    @Test
    void selectionFramesStayVisibleAcrossDragAndTransientRebuild() throws Exception {
        fx(() -> {
            FMessageBody body = new FMessageBody().paragraph("正文很长，需要在窄宽度里自动换行，拖动选择时背景必须每一帧都在。");
            VBox root = new VBox(body);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 260, 300);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();
            TextFlow flow = (TextFlow) root.lookup(".f-message-paragraph");
            Point2D start = flow.localToScene(1, 7);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            for (double y : new double[] {7, flow.getHeight() / 2, flow.getHeight() - 4}) {
                Point2D end = flow.localToScene(flow.getWidth() - 1, y);
                root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
                assertTrue(selection.hasSelection(), "drag should keep a selection at y=" + y);
                assertHighlightNonEmpty(root, "drag y=" + y);
            }
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, start.getX(), start.getY()));

            // 模拟流式重建：内容节点短暂被移除，收集不到 run。
            List<Node> children = List.copyOf(flow.getChildren());
            flow.getChildren().clear();
            selection.refresh();
            assertHighlightNonEmpty(root, "transient rebuild");
            flow.getChildren().setAll(children);
            selection.refresh();
            assertHighlightNonEmpty(root, "after restore");
        });
    }

    private static void assertHighlightNonEmpty(VBox root, String phase) {
        List<Node> layers = root.lookupAll(".f-text-selection-layer").stream().toList();
        assertFalse(layers.isEmpty(), "selection background missing during " + phase);
        assertTrue(layers.stream().anyMatch(node -> node instanceof javafx.scene.shape.Path path
            && !path.getElements().isEmpty()), "selection path empty during " + phase);
    }

    /** 可选文字和单元格都要给出 TEXT 光标，不能等第一次点击后才变。 */
    @Test
    void selectableTextUsesTextCursor() throws Exception {
        fx(() -> {
            FMessageBody body = new FMessageBody()
                .paragraph("正文 copy")
                .table(List.of(List.of(FMessageBody.Inline.text("Name"))),
                    List.of(List.of(List.of(FMessageBody.Inline.text("Alpha")))),
                    List.of(javafx.scene.text.TextAlignment.LEFT));
            VBox root = new VBox(body);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 600, 260);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();
            selection.refresh();

            assertSame(Cursor.TEXT, body.getCursor(), "message body blank area must use TEXT");
            TextFlow paragraph = (TextFlow) root.lookup(".f-message-paragraph");
            Text span = (Text) paragraph.getChildren().getFirst();
            assertSame(Cursor.TEXT, paragraph.getCursor());
            assertSame(Cursor.TEXT, span.getCursor());
            StackPane cell = (StackPane) root.lookup(".f-message-table-cell");
            assertSame(Cursor.TEXT, cell.getCursor());
        });
    }
    /** 无选区时 refresh() 不得扫描文本树；选中后仍需重新收集并保持可复制。 */
    @Test
    void refreshWithoutSelectionDoesNotScanTextTree() throws Exception {
        fx(() -> {
            AtomicInteger sceneMaps = new AtomicInteger();
            TextFlow paragraph = new TextFlow(new Text("alpha")) {
                @Override
                public Bounds localToScene(Bounds localBounds) {
                    sceneMaps.incrementAndGet();
                    return super.localToScene(localBounds);
                }
            };
            Text span = (Text) paragraph.getChildren().getFirst();
            VBox root = new VBox(paragraph);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 360, 140);
            root.applyCss();
            root.layout();

            // 流式每来一片都会 refresh()；无选区时不应再算全树包围盒。
            sceneMaps.set(0);
            selection.refresh();
            assertEquals(0, sceneMaps.get(), "no selection must not scan the text tree");

            Point2D start = span.localToScene(1, 2);
            Point2D end = span.localToScene(
                span.getLayoutBounds().getWidth() - 1, span.getLayoutBounds().getHeight() - 1);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
            assertTrue(selection.hasSelection(), "drag must still start a selection");
            assertFalse(selection.selectedText().isEmpty());

            sceneMaps.set(0);
            selection.refresh();
            assertTrue(sceneMaps.get() > 0, "selection refresh must recompute text bounds");
        });
    }

    /** 代码正文 Label 与其它容器共用垂直标准，上下余量均分。 */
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

            TextFlow codeFlow = (TextFlow) code.lookup(".f-code-text");
            Text text = (Text) codeFlow.getChildren().getFirst();
            Point2D start = text.localToScene(1, 2);
            Point2D end = text.localToScene(text.getLayoutBounds().getWidth() - 1, 2);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
            assertEquals("line one", selection.selectedText());

            List<Node> layers = root.lookupAll(".f-text-selection-layer").stream().toList();
            assertEquals(1, layers.size(), "code block should have one highlight host");
            assertBandCenteredOnText(text, layers.getFirst(), selection.selectedText().length());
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
            assertBandCenteredOnText(text, layers.getFirst(), text.getText().length());
        });
    }
    /** 工具行 / detail 的 Label 文字：高亮必须覆盖 LabeledText 行盒并垂直居中。 */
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
        assertBandCenteredOnText(text, layers.getFirst(), text.getText().length());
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
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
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
            int total = code.getText().length() + body.getText().length();
            Bounds raw = flow.localToScene(elementsBounds(flow.getRangeShape(0, total, false)));
            Bounds band = layers.getFirst().localToScene(layers.getFirst().getBoundsInLocal());
            assertEquals(bodyLineHeight + 2.0, band.getHeight(), 0.5,
                "highlight must use the body line height plus the uniform 2px padding");
            assertEquals((raw.getMinY() + raw.getMaxY()) / 2.0,
                (band.getMinY() + band.getMaxY()) / 2.0, 0.6,
                "inline-code line highlight must be centered in the raw line box: raw=" + raw
                    + " band=" + band);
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

    /** 消息在场景挂载之后才追加时，也要立刻拿到 TEXT 光标，不能等第一次点击。 */
    @Test
    void childrenAppendedAfterSceneAttachGetTextCursor() throws Exception {
        fx(() -> {
            VBox root = new VBox();
            FTextSelection selection = FTextSelection.install(root);
            new Scene(root, 600, 200);
            FMessageBody body = new FMessageBody().paragraph("后到的正文");
            root.getChildren().add(body);

            assertSame(Cursor.TEXT, body.getCursor());
            TextFlow paragraph = (TextFlow) body.getChildren().getFirst();
            assertSame(Cursor.TEXT, paragraph.getCursor());
            assertSame(Cursor.TEXT, paragraph.getChildren().getFirst().getCursor());
        });
    }

    /** 表格后的正文拖到行尾空白处时，不能跳到表格里，背景要连续。 */
    @Test
    void paragraphAfterTableKeepsSelectionWhenPointerPassesLineEnd() throws Exception {
        fx(() -> {
            String trailing = "如果这边能横向滚动/看到完整列，就对应 App 里的滚动行为；"
                + "如果这边截断了，说明是聊天窗口自身的宽度限制，不影响 App 内的表格滚动实现。";
            FMessageBody body = new FMessageBody();
            body.paragraph("下面这张是 9 列的超宽表，在 App 里会触发表格内横向滚动：");
            body.table(
                List.of(
                    List.of(FMessageBody.Inline.text("ID")),
                    List.of(FMessageBody.Inline.text("File")),
                    List.of(FMessageBody.Inline.text("Change")),
                    List.of(FMessageBody.Inline.text("Type")),
                    List.of(FMessageBody.Inline.text("Status")),
                    List.of(FMessageBody.Inline.text("Owner")),
                    List.of(FMessageBody.Inline.text("Lines")),
                    List.of(FMessageBody.Inline.text("Reviewed")),
                    List.of(FMessageBody.Inline.text("Notes"))),
                List.of(List.of(
                    List.of(FMessageBody.Inline.text("1")),
                    List.of(FMessageBody.Inline.text("com/fablecode/acp/AcpClient.java")),
                    List.of(FMessageBody.Inline.text("Ignore repeated cancel requests")),
                    List.of(FMessageBody.Inline.text("refactor")),
                    List.of(FMessageBody.Inline.text("done")),
                    List.of(FMessageBody.Inline.text("@yan")),
                    List.of(FMessageBody.Inline.text("+18")),
                    List.of(FMessageBody.Inline.text("yes")),
                    List.of(FMessageBody.Inline.text("first pass")))),
                List.of(javafx.scene.text.TextAlignment.LEFT,
                    javafx.scene.text.TextAlignment.LEFT,
                    javafx.scene.text.TextAlignment.LEFT,
                    javafx.scene.text.TextAlignment.LEFT,
                    javafx.scene.text.TextAlignment.CENTER,
                    javafx.scene.text.TextAlignment.LEFT,
                    javafx.scene.text.TextAlignment.RIGHT,
                    javafx.scene.text.TextAlignment.CENTER,
                    javafx.scene.text.TextAlignment.LEFT));
            body.paragraph(trailing);
            VBox root = new VBox(body);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 792, 600);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            TextFlow target = (TextFlow) body.getChildren().getLast();
            Point2D start = target.localToScene(1, 7);
            for (double y = 1; y < target.getHeight(); y += 4) {
                root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
                for (double x = 20; x < target.getWidth(); x += 16) {
                    Point2D end = target.localToScene(x, y);
                    root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
                    assertTrue(selection.hasSelection(), "drag should keep a selection at x=" + x
                        + " y=" + y + " target=" + target.getLayoutBounds()
                        + " state=" + selection.debugState());
                    assertHighlightNonEmpty(root, "drag x=" + x + " y=" + y);
                    String selected = selection.selectedText();
                    assertFalse(selected.isEmpty(), "selection must not be empty at x=" + x
                        + " y=" + y + ": " + selection.debugState());
                    assertFalse(selected.contains("first pass"),
                        "selection must not jump into the table above at x=" + x + " y=" + y
                            + ": " + selected);
                    if (x > 80) {
                        assertTrue(selected.contains("如果"),
                            "selection must stay in the trailing paragraph at x=" + x + " y=" + y
                                + ": " + selected);
                    }
                }
            }
            Point2D end = target.localToScene(target.getWidth() - 1, 7);
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            assertFalse(selection.selectedText().contains("first pass"),
                "selection must not jump into the table at the very end of the line: "
                    + selection.selectedText());
        });
    }

    /** 旧版固定高度的表格裁掉底部行后，表格下方正文不能被隐藏行抢走命中。 */
    @Test
    void legacyFixedHeightTableDoesNotStealParagraphBelow() throws Exception {
        fx(() -> {
            List<List<FMessageBody.Inline>> header = new ArrayList<>();
            for (String name : List.of("ID", "File", "Change", "Type", "Status", "Owner", "Lines",
                "Reviewed", "Notes")) {
                header.add(List.of(FMessageBody.Inline.text(name)));
            }
            List<List<List<FMessageBody.Inline>>> rows = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                List<List<FMessageBody.Inline>> row = new ArrayList<>();
                row.add(List.of(FMessageBody.Inline.text(String.valueOf(i + 1))));
                row.add(List.of(FMessageBody.Inline.text(
                    "com/fablecode/acp/VeryLongFileNameNumber" + i + ".java")));
                row.add(List.of(FMessageBody.Inline.text("修改说明 " + i)));
                row.add(List.of(FMessageBody.Inline.text("refactor")));
                row.add(List.of(FMessageBody.Inline.text("done")));
                row.add(List.of(FMessageBody.Inline.text("@yan")));
                row.add(List.of(FMessageBody.Inline.text("+18")));
                row.add(List.of(FMessageBody.Inline.text("yes")));
                row.add(List.of(FMessageBody.Inline.text("隐藏行" + i)));
                rows.add(row);
            }
            FMessageBody body = new FMessageBody();
            body.table(header, rows, List.of(javafx.scene.text.TextAlignment.LEFT,
                javafx.scene.text.TextAlignment.LEFT,
                javafx.scene.text.TextAlignment.LEFT,
                javafx.scene.text.TextAlignment.LEFT,
                javafx.scene.text.TextAlignment.CENTER,
                javafx.scene.text.TextAlignment.LEFT,
                javafx.scene.text.TextAlignment.RIGHT,
                javafx.scene.text.TextAlignment.CENTER,
                javafx.scene.text.TextAlignment.LEFT));
            body.paragraph("表格下方正文：如果这边能横向滚动，就对应 App 里的滚动行为。");
            VBox root = new VBox(body);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 792, 600);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            // 复刻旧版：表格高度被固定，底部行被裁剪，但布局盒仍压在下方正文上。
            FMessageTable table = (FMessageTable) body.getChildren().getFirst();
            table.setMinHeight(80);
            table.setPrefHeight(80);
            table.setMaxHeight(80);
            root.applyCss();
            root.layout();

            TextFlow paragraph = (TextFlow) body.getChildren().getLast();

            Point2D start = paragraph.localToScene(1, 7);
            Point2D end = paragraph.localToScene(paragraph.getWidth() - 1, 7);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            String selected = selection.selectedText();

            assertTrue(selected.contains("表格下方正文"),
                "fixed-height table must not steal the hit: " + selected + " " + selection.debugState());
            assertFalse(selected.contains("隐藏行"),
                "clipped table rows must not be selectable: " + selected);
        });
    }
    /** 滚动容器里被裁掉的文字不能抢走下方正文的命中。 */
    @Test
    void clippedTextCannotStealHitBelowScrollableBlock() throws Exception {
        fx(() -> {
            VBox hidden = new VBox(
                new TextFlow(new Text("隐藏行一")),
                new TextFlow(new Text("隐藏行二")),
                new TextFlow(new Text("隐藏表格内容隐藏表格内容")));
            javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(hidden);
            scroll.setFitToWidth(true);
            scroll.setFitToHeight(false);
            scroll.setVbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
            scroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
            scroll.setPrefViewportWidth(360);
            scroll.setPrefViewportHeight(24);
            scroll.setMinHeight(24);
            scroll.setPrefHeight(24);
            scroll.setMaxHeight(24);

            FMessageBody body = new FMessageBody().paragraph("可见段落");
            VBox root = new VBox(scroll, body);
            FTextSelection selection = FTextSelection.install(root);
            Scene scene = new Scene(root, 420, 160);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            TextFlow paragraph = (TextFlow) body.getChildren().getFirst();
            Point2D start = paragraph.localToScene(1, 7);
            Point2D end = paragraph.localToScene(paragraph.getWidth() - 1, 7);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            assertTrue(selection.hasSelection(), selection.debugState());
            assertTrue(selection.selectedText().contains("可见段落"),
                "clipped text must not steal the hit: " + selection.selectedText());
            assertFalse(selection.selectedText().contains("隐藏"),
                "clipped text must not be selectable: " + selection.selectedText());
        });
    }

    /** 代码块、表格、状态行嵌在会话主滚动里时仍能正常拖选。 */
    @Test
    void nestedScrollersKeepSelectionWorking() throws Exception {
        fx(() -> {
            FCodeBlock code = FCodeBlock.of("java", "code line one\ncode line two");
            FMessageTable table = new FMessageTable(
                List.of(List.of(FMessageBody.Inline.text("Name")),
                    List.of(FMessageBody.Inline.text("Value"))),
                List.of(List.of(
                    List.of(FMessageBody.Inline.text("Alpha")),
                    List.of(FMessageBody.Inline.text("1")))),
                List.of(javafx.scene.text.TextAlignment.LEFT,
                    javafx.scene.text.TextAlignment.LEFT));
            FStatusRow row = FStatusRow.of("读取文件").argument("docs/UI_DESIGN.md").compact();
            row.detail("detail line one\ndetail line two");
            VBox content = new VBox(10, code, table, row);
            content.setPrefHeight(600);
            javafx.scene.control.ScrollPane outer = new javafx.scene.control.ScrollPane(content);
            outer.setFitToWidth(true);
            outer.setPrefViewportHeight(300);
            FTextSelection selection = FTextSelection.install(content);
            Scene scene = new Scene(outer, 640, 300);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            outer.applyCss();
            outer.layout();
            content.applyCss();
            content.layout();
            row.setExpanded(true);
            outer.applyCss();
            outer.layout();
            content.applyCss();
            content.layout();

            TextFlow codeFlow = (TextFlow) code.lookup(".f-code-text");
            Text codeText = (Text) codeFlow.getChildren().getFirst();
            dragWithin(content, codeText, codeText.getLayoutBounds().getWidth() - 1, 2);
            assertTrue(selection.selectedText().contains("code line one"),
                "code block inside scroll must stay selectable: " + selection.selectedText());

            selection.clear();
            TextFlow cell = table.lookupAll(".f-message-table-cell-text").stream()
                .map(node -> (TextFlow) node)
                .filter(candidate -> ((Text) candidate.getChildren().getFirst()).getText().equals("Alpha"))
                .findFirst().orElseThrow();
            dragWithin(content, cell, cell.getWidth() - 1, 7);
            assertTrue(selection.selectedText().contains("Alpha"),
                "table cell inside scroll must stay selectable: " + selection.selectedText());

            selection.clear();
            Label detail = (Label) row.lookup(".f-status-detail-text");
            dragWithin(content, detail, detail.getWidth() - 2, detail.getHeight() - 10);
            assertTrue(selection.selectedText().contains("detail line one"),
                "status detail inside scroll must stay selectable: " + selection.selectedText());
        });
    }

    /** 在根节点上从 (1, 中点) 拖到给定局部坐标。 */
    private static void dragWithin(Node root, Node target, double endX, double endY) {
        Point2D start = target.localToScene(1, 2);
        Point2D end = target.localToScene(endX, endY);
        root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
        root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
        root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
    }
    /** 测试夹具。 */
    private record Fixture(VBox root, Scene scene, FTextSelection selection,
                           FMessage message, FCodeBlock code, FSystemNote note) {
    }
}