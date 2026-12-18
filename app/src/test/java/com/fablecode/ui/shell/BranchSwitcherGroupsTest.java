package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.Branch;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分支浮层的本地 / 远程分组与分支行右键菜单：动作按分支类型给，不放点了没反应的项。
 */
class BranchSwitcherGroupsTest {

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

    /** 左键单击事件。 */
    private static MouseEvent click(MouseButton button) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 4, 4, 4, 4, button, 1,
            false, false, false, false, button == MouseButton.PRIMARY, false, false, false, false,
            true, null);
    }

    /** 三条本地 + 两条远程：两个分组标题，远程行带自己的样式类。 */
    @Test
    void groupsLocalAboveRemote() throws Exception {
        fx(() -> {
            BranchSwitcherView view = new BranchSwitcherView();
            view.setBranches(List.of(
                new Branch("main", true),
                new Branch("topic", false),
                new Branch("origin/main", false, true)));

            var groups = view.popover().body().lookupAll(".fx-branch-group");
            assertEquals(2, groups.size(), "本地与远程各一个分组标题");
            var remoteRows = view.popover().body().lookupAll(".fx-branch-item-remote");
            assertEquals(1, remoteRows.size());
            var rows = view.popover().body().lookupAll(".fx-branch-item");
            // 本地两条 + 远程一条（分组标题不是 .fx-branch-item）
            assertTrue(rows.size() >= 3, rows.size() + " 行");
        });
    }

    /** 远程行按左键走「检出远程分支」回调，不混进本地切换。 */
    @Test
    void remoteRowSelectsRemoteCallback() throws Exception {
        fx(() -> {
            BranchSwitcherView view = new BranchSwitcherView();
            AtomicReference<String> remote = new AtomicReference<>();
            AtomicReference<String> local = new AtomicReference<>();
            view.setOnRemoteBranchSelected(remote::set);
            view.setOnBranchSelected(local::set);
            view.setBranches(List.of(new Branch("main", true),
                new Branch("origin/feature", false, true)));

            Node row = view.popover().body().lookup(".fx-branch-item-remote");
            assertNotNull(row);
            row.fireEvent(click(MouseButton.PRIMARY));
            assertEquals("origin/feature", remote.get());
            assertEquals(null, local.get(), "远程行不得触发本地切换");
        });
    }

    /** 本地非当前分支：合并、创建 tag、重命名、复制、删除五项（顺序固定）。 */
    @Test
    void localRowMenuOffersMergeRenameCopyDelete() throws Exception {
        fx(() -> {
            BranchSwitcherView view = new BranchSwitcherView();
            view.setBranches(List.of(new Branch("main", true), new Branch("topic", false)));

            var items = view.rowMenuFor(new Branch("topic", false)).items();
            assertEquals(6, items.size());
            assertTrue(items.get(0).label().getText().contains("topic"), "第一项是把当前分支合并进它");
            assertTrue(items.get(1).label().getText().toLowerCase().contains("compare"));
            assertTrue(items.get(2).label().getText().toLowerCase().contains("tag"));
            assertTrue(items.get(3).label().getText().toLowerCase().contains("rename"));
            assertTrue(items.get(5).label().getText().toLowerCase().contains("delete"));
        });
    }

    /** 当前分支：创建 tag + 复制 + 重命名，不给删除。 */
    @Test
    void currentRowMenuHasNoDelete() throws Exception {
        fx(() -> {
            BranchSwitcherView view = new BranchSwitcherView();
            view.setBranches(List.of(new Branch("main", true)));

            var items = view.rowMenuFor(new Branch("main", true)).items();
            assertEquals(3, items.size());
            assertTrue(items.get(0).label().getText().toLowerCase().contains("tag"));
            assertTrue(items.get(1).label().getText().toLowerCase().contains("rename"));
            assertTrue(items.get(2).label().getText().toLowerCase().contains("copy"));
        });
    }

    /** 远程行：创建 tag + 复制 + 删除远程，没有「合并进来」。 */
    @Test
    void remoteRowMenuOffersRemoteDeleteOnly() throws Exception {
        fx(() -> {
            BranchSwitcherView view = new BranchSwitcherView();
            view.setBranches(List.of(new Branch("main", true),
                new Branch("origin/topic", false, true)));

            var items = view.rowMenuFor(new Branch("origin/topic", false, true)).items();
            assertEquals(3, items.size());
            assertTrue(items.get(0).label().getText().toLowerCase().contains("tag"));
            assertTrue(items.get(2).label().getText().toLowerCase().contains("remote"));
        });
    }

    /** 分支行「Create tag…」触发创建 tag 回调并带上分支名。 */
    @Test
    void branchCreateTagInvokesCallback() throws Exception {
        fx(() -> {
            BranchSwitcherView view = new BranchSwitcherView();
            AtomicReference<String> target = new AtomicReference<>();
            view.setOnCreateTag(branch -> target.set(branch.name()));
            view.setBranches(List.of(new Branch("main", true)));

            var items = view.rowMenuFor(new Branch("main", true)).items();
            items.get(0).fire();
            assertEquals("main", target.get());
        });
    }
}
