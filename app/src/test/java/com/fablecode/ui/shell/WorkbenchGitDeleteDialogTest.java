package com.fablecode.ui.shell;

import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.workspace.WorkspaceService;
import com.fablecode.workspace.WorkspaceSnapshot;
import com.fablecode.ui.notify.FNoticeCenter;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Git 面板右键删除未跟踪文件：确认框应使用删除文案（标题 / 按钮），不能错用删除分分支的文案。
 */
class WorkbenchGitDeleteDialogTest {

    /** 临时工作区根。 */
    @TempDir
    Path root;

    /** 初始化 JavaFX。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
        // 确认框是独立窗口：关闭后不能触发 JavaFX 隐式退出，否则同 JVM 后续测试拿不到 FX 线程。
        Platform.setImplicitExit(false);
    }

    /** 清理未关闭的确认框窗口。 */
    @AfterEach
    void closeDialogs() throws Exception {
        fx(() -> {
            String deleteTitle = I18n.get(I18nKeys.UI_GIT_DELETE_TITLE);
            String branchTitle = I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_TITLE);
            String reflogTitle = I18n.get(I18nKeys.UI_GIT_REFLOG_TITLE);
            for (Window window : List.copyOf(Window.getWindows())) {
                if (window instanceof Stage stage
                    && (deleteTitle.equals(stage.getTitle()) || branchTitle.equals(stage.getTitle())
                        || reflogTitle.equals(stage.getTitle()))) {
                    stage.close();
                }
            }
        });
    }

    /** 请求删除未跟踪文件时，确认框标题与确认按钮使用删除文案而非删除分支文案。 */
    @Test
    void deleteUntrackedDialogUsesDeleteCopyNotBranchCopy() throws Exception {
        FakeHost host = new FakeHost(root);
        WorkbenchGitActions actions = new WorkbenchGitActions(host);
        fx(() -> {
            StackPane hostPane = new StackPane(host.overlay);
            new Scene(hostPane, 800, 600);
            hostPane.applyCss();
            hostPane.layout();

            actions.requestDeleteUntracked(List.of("scratch.txt"));

            Stage dialog = dialogWithTitle(I18n.get(I18nKeys.UI_GIT_DELETE_TITLE));
            assertNotNull(dialog, "确认框应使用删除标题");
            assertEquals("Delete untracked files", dialog.getTitle());
            assertNotEquals(I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_TITLE), dialog.getTitle(),
                "不能错用删除分支的标题");

            Button delete = buttonWithText(dialog, I18n.get(I18nKeys.UI_GIT_DELETE_ACTION));
            assertNotNull(delete, "确认按钮应使用删除文案 Delete");
            assertTrue(buttonWithText(dialog, I18n.get(I18nKeys.UI_GIT_BRANCH_DELETE_ACTION)) == null,
                "不应出现删除分支的确认按钮");
            dialog.close();
        });
    }

    /** Reflog 弹窗：滚动区使用主题样式类，行内无批量操作按钮，操作收进右键菜单。 */
    @Test
    void reflogDialogUsesRowContextMenuInsteadOfButtons() throws Exception {
        FakeHost host = new FakeHost(root);
        WorkbenchGitActions actions = new WorkbenchGitActions(host);
        fx(() -> {
            StackPane hostPane = new StackPane(host.overlay);
            new Scene(hostPane, 800, 600);
            hostPane.applyCss();
            hostPane.layout();

            actions.showReflogDialog(List.of(new GitService.ReflogEntry(
                "abc1234", "abc1234567890", "HEAD@{0}", "commit: add reflog menu", "dev", 1L)));

            Stage dialog = dialogWithTitle(I18n.get(I18nKeys.UI_GIT_REFLOG_TITLE));
            assertNotNull(dialog);
            assertNotNull(dialog.getScene().lookup(".fx-reflog-scroll"),
                "滚动区应使用主题透明样式，避免露出默认白色背景");
            Node row = dialog.getScene().lookup(".fx-reflog-row");
            assertNotNull(row);
            assertNotNull(row.getOnContextMenuRequested(), "操作应绑定在行右键菜单");
            assertTrue(buttonWithText(dialog, I18n.get(I18nKeys.UI_GIT_REFLOG_CREATE_BRANCH)) == null,
                "行内不应再渲染 Create branch 按钮");
            assertTrue(buttonWithText(dialog, I18n.get(I18nKeys.UI_GIT_REFLOG_RESTORE)) == null,
                "行内不应再渲染 Reset 按钮");
            assertNotNull(buttonWithText(dialog, I18n.get(I18nKeys.UI_COMMON_CLOSE)));
            Bounds bounds = row.localToScreen(row.getBoundsInLocal());
            Event.fireEvent(row, new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                bounds.getMinX() + 10, bounds.getMinY() + 10,
                bounds.getMinX() + 10, bounds.getMinY() + 10, false, null));
            assertTrue(row.getStyleClass().contains("fx-reflog-row-active"),
                "右键菜单展开时应保留所点行背景");
            dialog.close();
        });
    }

    /** 按标题找对话框窗口。 */
    private static Stage dialogWithTitle(String title) {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window instanceof Stage stage && title.equals(stage.getTitle())) {
                return stage;
            }
        }
        return null;
    }

    /** 在对话框里按按钮文案找按钮。 */
    private static Button buttonWithText(Stage dialog, String text) {
        for (var node : dialog.getScene().getRoot().lookupAll(".f-button")) {
            if (node instanceof Button button && text.equals(button.getText())) {
                return button;
            }
        }
        return null;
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

    /** 只提供确认框所需能力的最小宿主。 */
    private static final class FakeHost implements WorkbenchGitActions.Host {

        private final Path root;
        private final StackPane overlay = new StackPane();

        FakeHost(Path root) {
            this.root = root;
        }

        @Override
        public boolean previewMode() {
            return false;
        }

        @Override
        public Path projectRoot() {
            return root;
        }

        @Override
        public WorkspaceSnapshot workspace() {
            return null;
        }

        @Override
        public SessionController sessionController() {
            return null;
        }

        @Override
        public GitPanelView panel() {
            return null;
        }

        @Override
        public BranchSwitcherView switcher() {
            return null;
        }

        @Override
        public StackPane overlay() {
            return overlay;
        }

        @Override
        public BackgroundTasks backgroundTasks() {
            return null;
        }

        @Override
        public ExecutorService workspaceExecutor() {
            return null;
        }

        @Override
        public WorkspaceService workspaceService() {
            return new WorkspaceService();
        }

        @Override
        public FNoticeCenter notices() {
            return null;
        }

        @Override
        public void setInteractionDisabled(boolean disabled) {
        }

        @Override
        public void setToolsDisabled(boolean disabled) {
        }

        @Override
        public void refreshWorkspace() {
        }

        @Override
        public void openBranchCompare(String base, String target,
            GitBranchCompare result) {
        }
    }
}