package com.fablecode.ui.conversation;

import com.fablecode.ui.components.FCodeBlock;
import com.fablecode.ui.components.FMessageBody;
import com.fablecode.ui.components.FMessageTable;
import com.fablecode.ui.conversation.markdown.MarkdownBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 流式增量渲染：每个分片只重建尾部，最终结果必须与一次性完整渲染一致。
 */
class StreamingIncrementalRenderTest {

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

    /** 在 JavaFX 线程执行并返回结果。 */
    private static <T> T fx(java.util.function.Supplier<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action::get);
        Platform.runLater(task);
        return task.get(15, TimeUnit.SECONDS);
    }

    /**
     * 段落 / 列表 / 代码围栏分片到达后，增量结果与整表渲染逐块一致。
     */
    @Test
    void incrementalStreamingMatchesFullRender() throws Exception {
        String markdown = """
                第一段正文，带 **加粗** 与 `inline` 片段。

                第二段继续增长，直到这里结束。

                - 列表项一
                - 列表项二

                ```java
                int a = 1;
                int b = 2;
                ```

                | Name | Status |
                | --- | --- |
                | A | done |
                | B | ok |

                收尾段落。
                """;
        List<String> chunks = split(markdown, 7);

        String streamed = fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 900, 640);
            view.setItems(List.of());
            view.beginStreaming();
            for (String chunk : chunks) {
                view.appendStreamingChunk(chunk, "10:00");
            }
            root.applyCss();
            root.layout();
            FMessageBody body = firstBody(view);
            assertNotNull(body, "streaming message should exist");
            return describe(body);
        });

        String expected = fx(() -> {
            FMessageBody body = new FMessageBody();
            MarkdownRenderer.render(body, markdown);
            return describe(body);
        });

        assertEquals(expected, streamed);
    }

    /**
     * 流式尾部列表项增长时就地改正文：标记与缩进节点保持，不整行重建。
     */
    @Test
    void growingListItemUpdatesInPlace() throws Exception {
        fx(() -> {
            FMessageBody body = new FMessageBody();
            List<MarkdownBlock> rendered = MarkdownRenderer.renderIncremental(
                body, "- 第一项\n- 第二项", List.of());
            assertEquals(2, body.getChildren().size());
            Node row = body.getChildren().get(1);
            Node mark = ((Parent) row).getChildrenUnmodifiable().get(0);

            MarkdownRenderer.renderIncremental(body, "- 第一项\n- 第二项继续增长", rendered);
            assertSame(row, body.getChildren().get(1), "growing list row must be reused");
            assertSame(mark, ((Parent) row).getChildrenUnmodifiable().get(0),
                "list marker must not be rebuilt while the text grows");
            TextFlow content = (TextFlow) ((Parent) row).getChildrenUnmodifiable().get(1);
            assertEquals("第二项继续增长", flowText(content));
            return null;
        });
    }

    /**
     * 流式尾部列表项的层级变了（缩进空格晚到）：必须重建该行，不能只改正文。
     *
     * <p>缩进是把整行重新排布的，只换正文会把旧缩进留在行上，看起来像「缩进不一致」。</p>
     */
    @Test
    void changedListDepthRebuildsTailItem() throws Exception {
        fx(() -> {
            FMessageBody body = new FMessageBody();
            List<MarkdownBlock> rendered = MarkdownRenderer.renderIncremental(
                body, "- 顶层\n1. 子项", List.of());
            Node flat = body.getChildren().get(1);
            assertEquals(0.0, ((javafx.scene.layout.Region) flat).getPadding().getLeft(), 0.01,
                "first render puts the ordered item at depth 0");

            MarkdownRenderer.renderIncremental(body, "- 顶层\n  1. 子项", rendered);
            Node nested = body.getChildren().get(1);
            assertEquals(20.0, ((javafx.scene.layout.Region) nested).getPadding().getLeft(), 0.01,
                "tail item must be rebuilt with the new depth indent");
            TextFlow content = (TextFlow) ((Parent) nested).getChildrenUnmodifiable().get(1);
            assertEquals("子项", flowText(content));
            return null;
        });
    }

    /**
     * 段落先出现、后续分片把它变成代码围栏：结构回溯时必须整表重建，不能残留旧块。
     */
    @Test
    void structureChangeFallsBackToFullRebuild() throws Exception {
        String markdown = "正文\n```java\nint a = 1;\n```";
        List<String> chunks = split(markdown, 3);

        String streamed = fx(() -> {
            ConversationView view = new ConversationView();
            new Scene(new StackPane(view), 900, 640);
            view.setItems(List.of());
            view.beginStreaming();
            for (String chunk : chunks) {
                view.appendStreamingChunk(chunk, "");
            }
            // 无窗口测试不会自动跑脉冲：先应用 CSS / 布局，滚动容器才会挂上内容。
            view.applyCss();
            view.layout();
            FMessageBody body = firstBody(view);
            assertNotNull(body);
            return describe(body);
        });

        String expected = fx(() -> {
            FMessageBody body = new FMessageBody();
            MarkdownRenderer.render(body, markdown);
            return describe(body);
        });

        assertEquals(expected, streamed);
    }

    /**
     * 流式末尾的表格在收口前不挂出，不能先显示原始竖线；消息结束（表格仍结尾）时一次补全。
     */
    @Test
    void tableWaitsForStreamToFinishAndIsCompletedOnEnd() throws Exception {
        String markdown = """
                | Name | Status |
                | --- | --- |
                | A | done |
                """;
        fx(() -> {
            ConversationView view = new ConversationView();
            new Scene(new StackPane(view), 900, 640);
            view.setItems(List.of());
            view.beginStreaming();
            for (String chunk : split(markdown, 5)) {
                view.appendStreamingChunk(chunk, "");
            }
            view.applyCss();
            view.layout();

            FMessageBody streaming = firstBody(view);
            assertNotNull(streaming);
            assertEquals(0, tableCount(streaming),
                "an unclosed tail table must not be mounted row by row");
            for (Node child : streaming.getChildren()) {
                if (child instanceof TextFlow flow) {
                    String text = flowText(flow);
                    assertFalse(text.contains("| Name") || text.contains("| ---"),
                        "raw table pipes must not be shown as a paragraph: " + text);
                }
            }

            view.endStreaming();
            view.applyCss();
            view.layout();
            assertEquals(1, tableCount(streaming),
                "finishing the stream must mount the complete table once");
            return null;
        });
    }

    /** 表格被空行收口后即可挂出，不再等到消息结束；挂出时包含当时全部数据行。 */
    @Test
    void closedTableMountsBeforeStreamEnd() throws Exception {
        String markdown = """
                | Name | Status |
                | --- | --- |
                | A | done |
                | B | ok |

                after
                """;
        fx(() -> {
            ConversationView view = new ConversationView();
            new Scene(new StackPane(view), 900, 640);
            view.setItems(List.of());
            view.beginStreaming();
            for (String chunk : split(markdown, 4)) {
                view.appendStreamingChunk(chunk, "");
            }
            view.applyCss();
            view.layout();
            FMessageBody streaming = firstBody(view);
            assertNotNull(streaming);
            assertEquals(1, tableCount(streaming));
            FMessageTable table = firstTable(streaming);
            assertNotNull(table);
            String text = table.plainText();
            assertTrue(text.contains("A") && text.contains("done"), text);
            assertTrue(text.contains("B") && text.contains("ok"), text);
            return null;
        });
    }

    /** 正文里直接子节点中的表格数量。 */
    private static int tableCount(FMessageBody body) {
        int count = 0;
        for (Node child : body.getChildren()) {
            if (child instanceof FMessageTable) {
                count++;
            }
        }
        return count;
    }

    /** 正文里第一个表格。 */
    private static FMessageTable firstTable(FMessageBody body) {
        for (Node child : body.getChildren()) {
            if (child instanceof FMessageTable table) {
                return table;
            }
        }
        return null;
    }

    /** TextFlow 的纯文本。 */
    private static String flowText(TextFlow flow) {
        StringBuilder out = new StringBuilder();
        for (Node child : flow.getChildren()) {
            if (child instanceof Text text) {
                out.append(text.getText());
            }
        }
        return out.toString();
    }

    /** 在场景图里按类型找第一个消息体；无窗口时 CSS 查询不一定能找到节点。 */
    private static FMessageBody firstBody(Node root) {
        if (root instanceof FMessageBody body) {
            return body;
        }
        if (root instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                FMessageBody found = firstBody(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** 把全文按固定长度切成分片（不按语义边界切，覆盖跨分片标记）。 */
    private static List<String> split(String text, int size) {
        List<String> chunks = new ArrayList<>();
        for (int index = 0; index < text.length(); index += size) {
            chunks.add(text.substring(index, Math.min(text.length(), index + size)));
        }
        return chunks;
    }

    /** 逐块导出可比较的文本描述。 */
    private static String describe(FMessageBody body) {
        StringBuilder out = new StringBuilder();
        for (Node child : body.getChildren()) {
            out.append(describeNode(child)).append('\n');
        }
        return out.toString();
    }

    /** 单个块的文本描述：段落拼行内片段，代码块取原文。 */
    private static String describeNode(Node node) {
        if (node instanceof TextFlow flow) {
            StringBuilder out = new StringBuilder("p:");
            for (Node inline : flow.getChildren()) {
                if (inline instanceof Text text) {
                    out.append(text.getText());
                } else if (inline instanceof Label label) {
                    out.append('`').append(label.getText()).append('`');
                }
            }
            return out.toString();
        }
        if (node instanceof FCodeBlock block) {
            return "code:" + block.code();
        }
        if (node instanceof FMessageTable table) {
            return "table:" + table.plainText();
        }
        if (node instanceof Label label) {
            return "label:" + label.getText();
        }
        return node.getClass().getSimpleName();
    }
}
