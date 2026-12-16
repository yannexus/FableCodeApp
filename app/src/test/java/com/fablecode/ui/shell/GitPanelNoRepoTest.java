package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.GitState;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 非仓库状态卡片上的「Initialize repository」入口：只在非仓库时出现，点击回调走通。 */
class GitPanelNoRepoTest {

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

    /** 非仓库：卡片带初始化按钮，点了就走回调。 */
    @Test
    void offersInitOnlyForPlainFolders() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            AtomicBoolean asked = new AtomicBoolean();
            panel.setOnInitRepository(() -> asked.set(true));

            panel.setSnapshot(new GitSnapshot("", 0, 0, List.of(), List.of(), List.of(),
                GitState.NO_REPO));
            assertTrue(panel.showsInitRepositoryAction());
            panel.initRepositoryButton().fire();
            assertTrue(asked.get());

            // 干净仓库（以及有变更的仓库）不再给这个入口。
            panel.setSnapshot(new GitSnapshot("main", 0, 0, List.of(), List.of(), List.of(),
                GitState.CLEAN));
            assertFalse(panel.showsInitRepositoryAction());
        });
    }
}
