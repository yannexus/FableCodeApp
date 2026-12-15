package com.fablecode.ui.components;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话内代码块：着色节点按 token 切分、原文可完整取回、改语言后重新着色。
 */
class FCodeBlockTest {

    /** 初始化 JavaFX，不显示真实窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    /** Java 代码块应出现关键字与注释着色的 Text 节点，且拼接回原文。 */
    @Test
    void rendersHighlightedSpans() throws Exception {
        fx(() -> {
            FCodeBlock block = FCodeBlock.of("java", "int n = 1; // note");
            Scene scene = new Scene(block, 480, 160);
            block.applyCss();
            block.layout();

            TextFlow flow = (TextFlow) block.lookup(".f-code-text");
            List<Node> children = List.copyOf(flow.getChildren());
            assertTrue(children.size() >= 3, "expected several spans, got " + children.size());
            assertTrue(flow.lookup(".f-code-keyword") != null, "keyword span missing");
            assertTrue(flow.lookup(".f-code-comment") != null, "comment span missing");
            assertTrue(flow.lookup(".f-code-number") != null, "number span missing");

            String joined = children.stream().map(node -> ((Text) node).getText())
                .reduce("", String::concat);
            assertEquals("int n = 1; // note", joined);
            assertEquals("int n = 1; // note", block.code());
        });
    }

    /** 换语言后按新语言重新切词（JSON 的 true 变关键字）。 */
    @Test
    void rehighlightsAfterLanguageChange() throws Exception {
        fx(() -> {
            FCodeBlock block = FCodeBlock.of("text", "{\"ok\": true}");
            block.language("json");
            new Scene(block, 480, 160);
            block.applyCss();
            block.layout();

            TextFlow flow = (TextFlow) block.lookup(".f-code-text");
            assertTrue(flow.lookup(".f-code-keyword") != null,
                "true should become a keyword after switching to json");
        });
    }

    /** 未知语言的代码块仍完整可读：只有一个普通片段，不丢字。 */
    @Test
    void unknownLanguageStaysPlain() throws Exception {
        fx(() -> {
            FCodeBlock block = FCodeBlock.of("log", "a // b");
            new Scene(block, 480, 160);
            block.applyCss();
            block.layout();

            TextFlow flow = (TextFlow) block.lookup(".f-code-text");
            assertEquals(1, flow.getChildren().size());
            assertEquals("a // b", ((Text) flow.getChildren().getFirst()).getText());
        });
    }

    /** 在 JavaFX 线程执行。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}
