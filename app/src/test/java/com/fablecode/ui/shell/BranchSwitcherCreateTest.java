package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.Branch;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分支浮层的「新建分支」入口：排在列表上方、鼠标点击与回车各只回调一次。
 */
class BranchSwitcherCreateTest {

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

    /** 左键单击事件（只看按钮）。 */
    private static MouseEvent click(double x, double y) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    /** 入口固定在搜索框与分支列表之间，点击触发回调。 */
    @Test
    void createEntrySitsAboveTheBranchListAndFiresOnce() throws Exception {
        fx(() -> {
            BranchSwitcherView view = new BranchSwitcherView();
            AtomicInteger created = new AtomicInteger();
            view.setOnCreateBranch(created::incrementAndGet);
            view.setBranches(List.of(new Branch("main", true), new Branch("topic", false)));

            Node entry = view.popover().body().lookup(".fx-branch-create");
            assertNotNull(entry, "分支浮层必须有「新建分支」入口");
            Node list = view.popover().body().lookup(".fx-branch-list");
            assertNotNull(list, "分支列表仍要在浮层里");
            List<Node> siblings = ((Parent) entry.getParent()).getChildrenUnmodifiable();
            assertTrue(siblings.indexOf(entry) < siblings.indexOf(list),
                "入口必须排在分支列表之前");

            entry.fireEvent(click(4, 4));
            assertEquals(1, created.get(), "点击一次只触发一次新建");
        });
    }

    /** 入口行支持回车（与其它分支行的可达性一致）。 */
    @Test
    void createEntryRespondsToEnter() throws Exception {
        fx(() -> {
            BranchSwitcherView view = new BranchSwitcherView();
            AtomicInteger created = new AtomicInteger();
            view.setOnCreateBranch(created::incrementAndGet);
            view.setBranches(List.of(new Branch("main", true)));

            Node entry = view.popover().body().lookup(".fx-branch-create");
            assertNotNull(entry);
            entry.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER,
                false, false, false, false));
            assertEquals(1, created.get(), "回车应触发新建");
        });
    }
}
