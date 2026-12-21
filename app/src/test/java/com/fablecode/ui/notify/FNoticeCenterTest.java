package com.fablecode.ui.notify;

import com.fableui.ui.theme.FxThemes;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 通知中心（已迁入应用层）：堆叠上限、手动关闭、桌面出口、自动消失时长与三行截断。
 */
class FNoticeCenterTest {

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

    /** 在 JavaFX 线程执行动作并等待完成。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 新建装好主题与应用通知样式的场景。 */
    private static Scene scene(Parent root, double width, double height) {
        Scene scene = new Scene(root, width, height);
        FxThemes.dark().apply(scene);
        scene.getStylesheets().add(FNoticeCenterTest.class
            .getResource("/com/fablecode/ui/components/components.css").toExternalForm());
        return scene;
    }

    /**
     * 显示 / 关闭一条通知；窗口缺席时把同一条内容交给桌面出口。
     */
    @Test
    void showDismissAndForwardToDesktop() throws Exception {
        AtomicReference<String> delivered = new AtomicReference<>();
        AtomicReference<FNotice> shown = new AtomicReference<>();
        AtomicReference<FNoticeCenter> center = new AtomicReference<>();

        fx(() -> {
            FNoticeCenter noticeCenter = new FNoticeCenter();
            center.set(noticeCenter);
            noticeCenter.setDesktopSink((level, title, message) ->
                    delivered.set(level + "|" + title + "|" + message));

            StackPane root = new StackPane(noticeCenter);
            scene(root, 800, 600);

            FNotice notice = noticeCenter.show(FNotice.Level.SUCCESS, "Done", "Build finished");
            shown.set(notice);

            assertEquals(1, noticeCenter.visibleCount());
            assertEquals("Done", notice.title());
            assertEquals("Build finished", notice.text());
            assertEquals(FNotice.Level.SUCCESS, notice.level());
            assertTrue(notice.getStyleClass().contains("f-notice-success"));
            // 场景没有窗口（测试不显示 Stage）：视为窗口不可见，应当转桌面提醒。
            assertEquals("SUCCESS|Done|Build finished", delivered.get());
        });

        fx(() -> {
            center.get().dismiss(shown.get());
            assertEquals(0, center.get().visibleCount(), "关闭后计数立即归零，动画只影响残留节点");
        });
    }

    /**
     * 同屏最多 4 条：超出时先移除最旧一条，计数不会无限增长。
     */
    @Test
    void stackIsCappedAtFour() throws Exception {
        AtomicInteger desktopCount = new AtomicInteger();
        fx(() -> {
            FNoticeCenter noticeCenter = new FNoticeCenter();
            noticeCenter.setDesktopSink((level, title, message) -> desktopCount.incrementAndGet());
            scene(new StackPane(noticeCenter), 800, 600);

            for (int i = 0; i < 5; i++) {
                noticeCenter.show(FNotice.Level.INFO, "n" + i, "body");
            }

            assertEquals(4, noticeCenter.visibleCount());
            assertEquals(5, desktopCount.get(), "桌面出口按实际事件计数，不受堆叠上限影响");
        });
    }

    /**
     * 错误也会自动消失，且停留最久；warning 比 info 更久。
     */
    @Test
    void durationsFollowLevel() {
        Duration error = FNoticeCenter.defaultDuration(FNotice.Level.ERROR);
        assertTrue(error.greaterThan(Duration.ZERO), "错误通知不能常驻");
        assertTrue(error.greaterThan(FNoticeCenter.defaultDuration(FNotice.Level.WARNING)));
        assertTrue(FNoticeCenter.defaultDuration(FNotice.Level.WARNING)
                .greaterThan(FNoticeCenter.defaultDuration(FNotice.Level.INFO)));
        assertEquals(FNoticeCenter.defaultDuration(FNotice.Level.INFO),
                FNoticeCenter.defaultDuration(FNotice.Level.SUCCESS));
    }

    /**
     * 通知历史与未读数：弹出即计入历史与未读，打开收纳清零未读但保留历史，清空才移除。
     */
    @Test
    void historyKeepsEntriesAndTracksUnreadSeparately() throws Exception {
        fx(() -> {
            FNoticeCenter noticeCenter = new FNoticeCenter();
            AtomicInteger changes = new AtomicInteger();
            noticeCenter.setOnChanged(changes::incrementAndGet);

            noticeCenter.show(FNotice.Level.WARNING, "Sync", "Pull failed");
            assertEquals(1, noticeCenter.history().size());
            assertEquals("Sync", noticeCenter.history().get(0).title());
            assertEquals("Pull failed", noticeCenter.history().get(0).message());
            assertEquals(FNotice.Level.WARNING, noticeCenter.history().get(0).level());
            assertEquals(1, noticeCenter.unreadCount());
            assertEquals(1, changes.get());

            noticeCenter.markAllRead();
            assertEquals(0, noticeCenter.unreadCount());
            assertEquals(1, noticeCenter.history().size(), "已读不清历史");
            assertEquals(2, changes.get());

            noticeCenter.clearHistory();
            assertTrue(noticeCenter.history().isEmpty());
            assertEquals(0, noticeCenter.unreadCount());
            assertEquals(3, changes.get());
        });
    }

    /**
     * 长正文按三行截断并补省略号；tooltip 与无障碍文本仍保留全文。
     */
    @Test
    void longMessageIsEllipsizedAndTooltipKeepsFullText() throws Exception {
        String full = "Unexpected end of JSON input while loading session 9f3c2a: the agent "
                + "process exited before completing the response (code 1).";
        fx(() -> {
            FNoticeCenter noticeCenter = new FNoticeCenter();
            StackPane root = new StackPane(noticeCenter);
            scene(root, 800, 600);
            FNotice notice = noticeCenter.show(FNotice.Level.ERROR, "Turn failed", full);

            root.applyCss();
            root.layout();

            assertEquals(full, notice.text(), "text() 返回完整原文，不受展示截断影响");
            javafx.scene.control.Label label =
                    (javafx.scene.control.Label) notice.lookup(".f-notice-text");
            assertTrue(label.getText().endsWith("\u2026"), "超出三行必须以省略号收尾");
            assertTrue(label.getText().length() < full.length());
            assertEquals(full, label.getTooltip().getText(), "tooltip 保留完整正文");
            assertTrue(notice.getAccessibleText().contains(full), "无障碍文本保留完整正文");
        });
    }
}
