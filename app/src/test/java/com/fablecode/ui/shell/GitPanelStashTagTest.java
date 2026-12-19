package com.fablecode.ui.shell;

import com.fablecode.git.GitStash;
import com.fablecode.git.GitTag;
import com.fablecode.ui.shell.WorkbenchModel.GitChange;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.GitState;
import com.fableui.ui.components.PopoverItem;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Git 面板的 Stashes / Tags 分组与菜单（GIT_PLAN M2）。
 */
class GitPanelStashTagTest {

    /** 初始化 JavaFX（离屏）。 */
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

    /** Stashes 分组按快照渲染，行菜单提供 Apply / Pop / Drop… / Copy 并带正确的 stash 引用。 */
    @Test
    void stashGroupRowsAndMenuCallbacks() throws Exception {
        fx(() -> {
            GitPanelView view = mounted(GitState.CHANGES,
                List.of(new GitStash("stash@{0}", "WIP on main: work"),
                    new GitStash("stash@{1}", "On main: older")),
                List.of());
            StackPane root = (StackPane) view.getParent();

            assertEquals(2, root.lookupAll(".fx-git-stash-row").size());
            Node first = root.lookup(".fx-git-stash-row");
            assertEquals("stash@{0}", first.getUserData());

            AtomicReference<String> applied = new AtomicReference<>();
            AtomicReference<String> popped = new AtomicReference<>();
            AtomicReference<String> dropped = new AtomicReference<>();
            view.setOnStashApply(applied::set);
            view.setOnStashPop(popped::set);
            view.setOnRequestStashDrop(dropped::set);

            List<PopoverItem> items = view.stashMenuFor("stash@{0}").items();
            assertEquals(4, items.size());
            assertTrue(items.get(0).label().getText().toLowerCase().contains("apply"));
            assertTrue(items.get(1).label().getText().toLowerCase().contains("pop"));
            assertTrue(items.get(2).label().getText().toLowerCase().contains("drop"));
            assertTrue(items.get(3).label().getText().toLowerCase().contains("copy"));
            items.get(0).fire();
            items.get(1).fire();
            items.get(2).fire();
            assertEquals("stash@{0}", applied.get());
            assertEquals("stash@{0}", popped.get());
            assertEquals("stash@{0}", dropped.get());
        });
    }

    /** Tags 分组按快照渲染，行菜单提供 Copy / Push / Delete / Delete remote 并带 tag 名。 */
    @Test
    void tagGroupRowsAndMenuCallbacks() throws Exception {
        fx(() -> {
            GitPanelView view = mounted(GitState.CLEAN,
                List.of(),
                List.of(new GitTag("v1.0.0", "abc1234", false, ""),
                    new GitTag("v2.0.0", "def5678", true, "Release")));
            StackPane root = (StackPane) view.getParent();

            assertEquals(2, root.lookupAll(".fx-git-tag-row").size());
            assertEquals(2, root.lookupAll(".fx-git-tag-name").size());
            Node first = root.lookup(".fx-git-tag-row");
            assertEquals("v1.0.0", first.getUserData());

            AtomicReference<String> push = new AtomicReference<>();
            AtomicReference<String> delete = new AtomicReference<>();
            AtomicReference<String> deleteRemote = new AtomicReference<>();
            view.setOnTagPush(push::set);
            view.setOnRequestTagDelete(delete::set);
            view.setOnRequestTagDeleteRemote(deleteRemote::set);

            List<PopoverItem> items = view.tagMenuFor("v1.0.0").items();
            assertEquals(4, items.size());
            assertTrue(items.get(0).label().getText().toLowerCase().contains("copy"));
            assertTrue(items.get(1).label().getText().toLowerCase().contains("push"));
            assertTrue(items.get(2).label().getText().toLowerCase().contains("delete"));
            assertTrue(items.get(3).label().getText().toLowerCase().contains("remote"));
            items.get(1).fire();
            items.get(2).fire();
            items.get(3).fire();
            assertEquals("v1.0.0", push.get());
            assertEquals("v1.0.0", delete.get());
            assertEquals("v1.0.0", deleteRemote.get());
        });
    }

    /** 工作区干净但还有 stash / tag 时，分组仍显示（不被 clean 状态吞掉）。 */
    @Test
    void cleanSnapshotStillShowsStashesAndTags() throws Exception {
        fx(() -> {
            GitPanelView view = mounted(GitState.CLEAN,
                List.of(new GitStash("stash@{0}", "kept")),
                List.of(new GitTag("v1", "abc1234", false, "")));
            StackPane root = (StackPane) view.getParent();

            assertEquals(1, root.lookupAll(".fx-git-stash-row").size());
            assertEquals(1, root.lookupAll(".fx-git-tag-row").size());
            assertTrue(root.lookup(".fx-git-state") != null, "clean card should remain visible");
        });
    }

    /** 提交区更多菜单新增 Stash changes… 入口并触发回调。 */
    @Test
    void commitMenuOffersStashEntry() throws Exception {
        fx(() -> {
            GitPanelView view = mounted(GitState.CHANGES,
                List.of(), List.of());
            StackPane root = (StackPane) view.getParent();
            AtomicBoolean requested = new AtomicBoolean();
            view.setOnRequestStash(() -> requested.set(true));

            view.commitMoreButton().fire();
            root.applyCss();
            root.layout();
            List<PopoverItem> items = view.commitMenu().items();
            assertFalse(items.isEmpty());
            assertTrue(items.get(0).label().getText().toLowerCase().contains("stash"),
                "first commit menu item should be Stash: " + items.get(0).label().getText());
            items.get(0).fire();
            assertTrue(requested.get(), "Stash menu item should invoke callback");
        });
    }

    /** 造一个已布局的面板（带 stash / tag 快照）。 */
    private static GitPanelView mounted(GitState state, List<GitStash> stashes, List<GitTag> tags) {
        GitPanelView view = new GitPanelView();
        StackPane root = new StackPane(view);
        Scene scene = new Scene(root, 320, 640);
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        List<GitChange> unstaged = state == GitState.CLEAN
            ? List.of() : List.of(new GitChange("a.txt", "M"));
        view.setSnapshot(new GitSnapshot("main", 0, 0, List.of(), unstaged, List.of(), state,
            false, List.of(), stashes, tags));
        root.applyCss();
        root.layout();
        return view;
    }
}