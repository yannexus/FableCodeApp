package com.fablecode.ui.conversation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 滚动诊断开关：创建 {@code ~/.fablecode/scroll-trace.on} 后，会话布局轨迹要写进同目录
 * {@code scroll-trace.log}（2026-12-09 用户反馈「开关文件建了但没有日志」）。
 *
 * <p>真实应用里开关每次调用都重新判断；测试进程默认不写用户目录，这里用
 * {@code -Dfablecode.scroll.trace.dir} 指向临时目录并显式打开
 * {@code fablecode.scroll.trace.test} 自检。</p>
 */
class ScrollTraceTest {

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

    /** 在 JavaFX 线程执行动作，并把异常传回测试线程。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 临时诊断目录（JUnit 自动清理）。 */
    @TempDir
    Path dir;

    /** 开关文件存在时必须写出日志，且日志里有布局轨迹。 */
    @Test
    void switchFileWritesScrollTraceLog() throws Exception {
        Files.write(dir.resolve("scroll-trace.on"), new byte[0]);

        System.setProperty("fablecode.scroll.trace.dir", dir.toString());
        System.setProperty("fablecode.scroll.trace.test", "true");
        try {
            fx(() -> {
                ConversationView view = new ConversationView();
                StackPane root = new StackPane(view);
                new Scene(root, 700, 420);
                view.setItems(List.of(ChatMessage.agent("hello", "")));
                root.applyCss();
                root.layout();
            });

            Path log = dir.resolve("scroll-trace.log");
            assertTrue(Files.exists(log), "开关文件存在时必须写 scroll-trace.log");
            String text = Files.readString(log, StandardCharsets.UTF_8);
            assertTrue(text.contains("layout after"), "日志里应有布局轨迹，实际：" + text);
        } finally {
            System.clearProperty("fablecode.scroll.trace.dir");
            System.clearProperty("fablecode.scroll.trace.test");
        }
    }
}