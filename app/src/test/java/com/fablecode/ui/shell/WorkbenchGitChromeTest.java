package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FSidePanel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Paint;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件树与 Git 面板的视觉对齐：状态用颜色而非字母、目录紧跟文件名、分组箭头可开合、
 * 非仓库时只留状态卡片。
 */
class WorkbenchGitChromeTest {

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

    /** 造一个已经完成布局的场景（带上主题与页面样式，颜色断言才有意义）。 */
    private static StackPane mount(Workbench workbench) {
        StackPane root = new StackPane(workbench);
        Scene scene = new Scene(root, 1440, 900);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/panels.css", "pages/shell.css")) {
            scene.getStylesheets().add(
                com.fablecode.ui.TestStylesheets.url(path));
        }
        root.applyCss();
        root.layout();
        return root;
    }

    /** 文件树不再出现状态字母，改为给文件名染色。 */
    @Test
    void treeMarksColorNamesInsteadOfLetters() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("standard");
            StackPane root = mount(workbench);

            assertTrue(root.lookupAll(".f-tree-mark").isEmpty(), "file tree should no longer have status letters");
            Node modified = root.lookup(".f-tree-row-git-modified");
            assertNotNull(modified, "standard scenario should have modified files");
            Node plain = plainRow(root);
            assertNotNull(plain, "standard scenario should have unmodified files");

            Label modifiedName = (Label) modified.lookup(".f-tree-name");
            Label plainName = (Label) plain.lookup(".f-tree-name");
            assertEquals("AcpClient.java", modifiedName.getText(), "file name should not append status letters");
            Paint modifiedFill = modifiedName.getTextFill();
            assertNotNull(modifiedFill, "file name should apply style");
            assertNotEquals(modifiedFill, plainName.getTextFill(), "modified file name should differ in color from plain file name");
        });
    }

    /** 悬停 / 选中都不能把文件树的 Git 状态色压回主文字色。 */
    @Test
    void treeGitStatusColorSurvivesHoverAndSelection() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("standard");
            StackPane root = mount(workbench);

            Node row = root.lookup(".f-tree-row-git-modified");
            assertNotNull(row, "standard scenario should have a modified file");
            Label name = (Label) row.lookup(".f-tree-name");
            Paint status = name.getTextFill();

            row.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
            root.applyCss();
            root.layout();
            assertEquals(status, name.getTextFill(), "hover should not change the git status color");

            row.pseudoClassStateChanged(PseudoClass.getPseudoClass("selected"), true);
            root.applyCss();
            root.layout();
            assertEquals(status, name.getTextFill(), "selected (including selected + hover) should not change the git status color");
        });
    }

    /** Git 面板文件行与文件树同交互：悬停有底色、单击选中、双击打开页签。 */
    @Test
    void gitFileRowHoversSelectsAndOpensOnDoubleClick() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git");
            StackPane root = mount(workbench);

            Node row = root.lookup(".fx-git-file");
            assertNotNull(row, "git scenario should have changed files");
            Region region = (Region) row;

            Paint rest = backgroundOf(region);
            row.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
            root.applyCss();
            root.layout();
            assertNotEquals(rest, backgroundOf(region), "hover should show a row background");

            Event.fireEvent(row, click(1));
            assertTrue(row.getPseudoClassStates().contains(PseudoClass.getPseudoClass("selected")),
                "clicking should select the file row");
            assertFalse(statusBarText(root).contains("src/main"),
                "selecting a file row should not write the path into the status bar");

            Event.fireEvent(row, click(2));
            root.applyCss();
            root.layout();
            assertNotNull(root.lookup(".fx-diff-pane"),
                "double-clicking a git panel file should open a diff tab");
            assertNotNull(root.lookup(".fx-diff-line-add"),
                "diff preview should render added lines");
        });
    }

    /** 文件页签标题按 Git 状态着色，与左侧文件树同名文件同色。 */
    @Test
    void fileTabNameMatchesGitStatusColor() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("tabs");
            StackPane root = mount(workbench);

            Node row = root.lookup(".f-tree-row-git-modified");
            assertNotNull(row, "tabs scenario should have modified files");
            Paint status = ((Label) row.lookup(".f-tree-name")).getTextFill();

            Label tab = null;
            for (Node node : root.lookupAll(".f-tab-label")) {
                if ("AcpClient.java".equals(((Label) node).getText())) {
                    tab = (Label) node;
                    break;
                }
            }
            assertNotNull(tab, "tabs scenario should open the AcpClient.java tab");
            assertTrue(tab.getStyleClass().contains("fx-tab-git-m"), "tab title should carry the git modified style class");
            assertEquals(status, tab.getTextFill(), "tab file name should match the git status color of the left file tree");
        });
    }

    /** 文件页签激活时，底部状态栏显示仓库内路径与修改标记，不再常驻 Copy path 按钮。 */
    @Test
    void fileTabShowsPathInStatusBar() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("tabs");
            StackPane root = mount(workbench);

            assertNotNull(root.lookup(".fx-file-pane"), "precondition: the active tab is the file tab");
            assertEquals("src/main/java/com/fablecode/acp/AcpClient.java \u00b7 Modified",
                statusBarText(root), "status bar under the file tab should show the in-repo path and Modified");
            Label readonly = (Label) root.lookup(".fx-status-readonly");
            assertNotNull(readonly, "file tab should expose the read-only status marker");
            assertTrue(readonly.isVisible() && readonly.isManaged(),
                "opening a file should show the read-only marker immediately");
            assertEquals(I18n.get(I18nKeys.UI_STATUS_READONLY), readonly.getText());
            assertNull(root.lookup(".fx-status-copy"),
                "status bar should not show a Copy path button (copy lives in tree/tab context menus)");
        });
    }

    /** 页签标题前不再有状态圆点。 */
    @Test
    void tabsDoNotRenderStatusDot() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("tabs");
            StackPane root = mount(workbench);

            assertNull(root.lookup(".f-tab-dot"), "tab title should not have a status dot before it");
        });
    }

    /** 状态栏文本。 */
    private static String statusBarText(StackPane root) {
        Label status = (Label) root.lookup(".f-status-text");
        assertNotNull(status, "status bar should have text");
        return status.getText();
    }

    /** 行背景色；没有背景时返回 null。 */
    private static Paint backgroundOf(Region region) {
        if (region.getBackground() == null || region.getBackground().getFills().isEmpty()) {
            return null;
        }
        return region.getBackground().getFills().get(0).getFill();
    }

    /** 找一行没有 Git 状态的文件行。 */
    private static Node plainRow(StackPane root) {
        for (Node node : root.lookupAll(".f-tree-row")) {
            boolean marked = node.getStyleClass().stream().anyMatch(name -> name.startsWith("f-tree-row-git-"));
            if (!marked) {
                return node;
            }
        }
        return null;
    }

    /** Git 面板：目录紧跟文件名；分组箭头收起后旋转并隐藏文件。 */
    @Test
    void gitFileKeepsDirectoryNextToNameAndChevronCollapses() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git");
            StackPane root = mount(workbench);

            Node row = root.lookup(".fx-git-file");
            assertNotNull(row, "git scenario should have changed files");
            List<Node> children = new ArrayList<>(((Parent) row).getChildrenUnmodifiable());
            assertTrue(children.get(1) instanceof Label, "second child should be the file name");
            assertTrue(children.get(2) instanceof Label, "third child should be the directory");
            Label name = (Label) children.get(1);
            Label dir = (Label) children.get(2);
            double gap = dir.getBoundsInParent().getMinX() - name.getBoundsInParent().getMaxX();
            assertEquals(8, gap, 1.0, "directory should follow the file name (8px spacing), not pushed to the end");
            assertTrue(((Parent) row).getChildrenUnmodifiable().get(3) instanceof Region,
                "row tail should have absorbing remaining width whitespace region");

            Node head = root.lookup(".fx-git-group-head");
            assertNotNull(head, "should have a change group title");
            Node files = (Node) head.getParent().lookup(".fx-git-group-files");
            Node chevron = ((Parent) head).getChildrenUnmodifiable().get(0);
            assertTrue(files.isVisible(), "group should be expanded by default");

            Event.fireEvent(head, click());
            assertFalse(files.isVisible(), "clicking the group title should collapse the files");
            assertFalse(files.isManaged(), "after collapsing it should not occupy space");
            assertEquals(-90, chevron.getRotate(), 0.01, "chevron should point right after collapsing");

            Event.fireEvent(head, click());
            assertTrue(files.isVisible(), "clicking again should expand the files");
            assertEquals(0, chevron.getRotate(), 0.01, "chevron should point down after expanding");
        });
    }

    /** 往节点上打一次左键单击。 */
    private static MouseEvent click() {
        return click(1);
    }

    /** 往节点上打一次左键点击（clicks 为 2 即双击）。 */
    private static MouseEvent click(int clicks) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY, clicks,
            false, false, false, false, true, false, false, true, false, false, null);
    }

    /** 非仓库时隐藏分支摘要，只显示居中的状态卡片。 */
    @Test
    void noRepoShowsOnlyStateCard() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git-norepo");
            StackPane root = mount(workbench);

            Node top = root.lookup(".fx-git-top");
            assertNotNull(top, "should have a branch summary node");
            assertFalse(top.isVisible(), "branch summary should not be visible in a non-repo");
            assertNull(root.lookup(".fx-git-note"), "read-only note should not be built");

            Node state = root.lookup(".fx-git-state");
            assertNotNull(state, "should have a status card in a non-repo");
            assertTrue(state.isVisible(), "status card should be visible");
            Label title = (Label) state.lookup(".fx-git-state-title");
            assertEquals("Not a Git repository", title.getText());
            Label body = (Label) state.lookup(".fx-git-state-body");
            assertEquals("Source control is unavailable for this folder.", body.getText());
            assertTrue(state.getBoundsInParent().getWidth() > 0, "status card should have width");
        });
    }

    /** 分支摘要与工具按钮同处右栏头部，且分支名保留可读宽度。 */
    @Test
    void branchSummarySitsInPanelHead() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git");
            StackPane root = mount(workbench);
            FSidePanel right = (FSidePanel) workbench.lookup(".f-side-panel-right");
            Node leading = right.lookup(".f-side-panel-leading");
            assertNotNull(leading, "right panel should have a leading slot");
            Node summary = root.lookup(".fx-git-top");
            assertNotNull(summary, "branch summary should be present");
            assertSame(leading, summary.getParent(), "branch summary should live in the panel head");
            Label name = (Label) root.lookup("#gitTopName");
            assertNotNull(name);
            assertEquals("feature/acp-session", name.getText());
            assertNotNull(name.getTooltip(), "truncated branch name needs a tooltip");
            assertEquals("feature/acp-session", name.getTooltip().getText());
            Node syncNode = root.lookup(".fx-git-sync");
            assertNotNull(syncNode, "sync counts should be in the head summary");
            assertTrue(((Region) syncNode).getWidth() > 30,
                    "sync counts must stay readable when the branch name ellipsizes");
            Node syncButton = root.lookup("#gitSyncButton");
            assertNotNull(syncButton, "sync counts should be an interactive menu trigger");
            assertTrue(((FButton) syncButton).getOnAction() != null,
                    "sync pill should be wired to its menu");
            assertNotNull(root.lookup(".fx-git-branch-icon"),
                    "branch name should carry a fork glyph distinct from GIT");
            workbench.close();
        });
    }

    /** 头部只保留刷新 / 更多两个图标；Fetch / Pull / Push 收进同步胶囊菜单。 */
    @Test
    void gitPanelOffersManualSyncTools() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            FSidePanel right = (FSidePanel) workbench.lookup(".f-side-panel-right");
            assertNotNull(right, "right panel not found");

            List<Node> tools = right.tools().getChildren();
            assertEquals(2, tools.size());
            String[] keys = {I18nKeys.UI_GIT_REFRESH, I18nKeys.UI_GIT_MORE};
            for (int index = 0; index < keys.length; index++) {
                FButton button = (FButton) tools.get(index);
                assertEquals(I18n.get(keys[index]), ((Tooltip) button.getTooltip()).getText());
                assertNotNull(button.getOnAction(), "git header tool should be wired");
            }
            workbench.rebuildGitSyncMenu();
            var items = workbench.gitSyncMenu().items();
            assertEquals(3, items.size(), "sync menu should hold Fetch / Pull / Push");
            String[] sync = {I18nKeys.UI_GIT_FETCH, I18nKeys.UI_GIT_PULL, I18nKeys.UI_GIT_PUSH};
            for (int index = 0; index < sync.length; index++) {
                assertEquals(I18n.get(sync[index]), items.get(index).label().getText());
                assertNull(items.get(index).lookup(".fx-popover-icon"),
                    "sync menu items should be text-only without icons");
            }
            workbench.close();
        });
    }

    /** 同步胶囊单击一次展开 Fetch / Pull / Push 菜单，再次单击收起。 */
    @Test
    void syncPillOpensSyncMenuOnSingleClick() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            StackPane root = new StackPane(workbench);
            new Scene(root, 900, 640);
            root.applyCss();
            root.layout();
            FButton sync = (FButton) root.lookup("#gitSyncButton");
            assertNotNull(sync, "sync pill should exist in the head");
            sync.fire();
            assertTrue(workbench.gitSyncMenu().isShowing(), "同步胶囊单击后菜单应展开");
            sync.fire();
            assertFalse(workbench.gitSyncMenu().isShowing(), "再次单击应收起菜单");
            workbench.close();
        });
    }

    /** More 按钮单击一次应展开菜单（不能因重复绑定 toggle 而展开后立刻收起）。 */
    @Test
    void gitMoreToolOpensMenuOnSingleClick() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            StackPane root = new StackPane(workbench);
            new Scene(root, 900, 640);
            root.applyCss();
            root.layout();
            FSidePanel right = (FSidePanel) workbench.lookup(".f-side-panel-right");
            FButton more = (FButton) right.tools().getChildren().get(1);
            more.fire();
            assertTrue(workbench.gitMoreMenu().isShowing(), "More 单击后菜单应保持展开");
            more.fire();
            assertFalse(workbench.gitMoreMenu().isShowing(), "再次单击 More 应收起菜单");
            workbench.close();
        });
    }

    /** 头部 More 菜单只保留独有入口：远端管理、强推、upstream、Reflog 与 .gitignore（fetch/pull/push 不重复）。 */
    @Test
    void gitMoreMenuOffersRemoteManagementAndSync() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            workbench.rebuildGitMoreMenu();
            var items = workbench.gitMoreMenu().items();
            assertEquals(5, items.size(), "More menu should have five entries");
            String[] expected = {
                I18n.get(I18nKeys.UI_GIT_MORE_REMOTES),
                I18n.get(I18nKeys.UI_GIT_MORE_FORCE_PUSH),
                I18n.get(I18nKeys.UI_GIT_MORE_UPSTREAM),
                I18n.get(I18nKeys.UI_GIT_MORE_REFLOG),
                I18n.get(I18nKeys.UI_GIT_IGNORE_EDIT)
            };
            for (int i = 0; i < expected.length; i++) {
                assertEquals(expected[i], items.get(i).label().getText());
            }
            workbench.close();
        });
    }

    /** 触发 Git 操作只在面板内报错，不弹窗、不铺遮罩、不禁用整个工作台。 */
    @Test
    void gitOperationShowsInlineErrorWithoutMask() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git");
            StackPane root = new StackPane(workbench);
            new Scene(root, 900, 640);
            root.applyCss();
            root.layout();

            workbench.rebuildGitSyncMenu();
            workbench.gitSyncMenu().items().get(0).fire();

            assertFalse(workbench.isDisabled(), "git operations must not disable the whole workbench");
            assertFalse(workbench.lookupAll(".f-dialog-dim").iterator().hasNext(),
                    "git operations must not dim the UI");
            Node error = workbench.lookup(".fx-git-error");
            assertNotNull(error, "git panel should have an inline error row");
            assertTrue(error.isVisible(), "git failure should show inline, not as a dialog");
            workbench.close();
        });
    }

    /** 面板拖到最窄时 Commit 按钮不被压缩，优先压缩输入框。 */
    @Test
    void commitButtonKeepsPreferredWidthWhenPanelNarrows() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git");
            StackPane root = mount(workbench);
            FSidePanel right = (FSidePanel) workbench.lookup(".f-side-panel-right");
            assertNotNull(right, "right panel not found");
            right.setCollapsed(false);
            right.setPanelWidth(240);
            root.applyCss();
            root.layout();

            Region field = (Region) root.lookup(".fx-git-commit-row .f-text-area");
            Region button = (Region) root.lookup(".fx-git-commit-row .f-button");
            assertNotNull(field, "commit area should have a message field");
            assertNotNull(button, "commit area should have a Commit button");
            double preferred = button.prefWidth(-1);
            assertTrue(preferred > 0, "Commit button should have a preferred width");
            assertTrue(button.getWidth() + 0.5 >= preferred,
                "Commit button must keep its preferred width when the panel narrows");
            assertTrue(field.getWidth() > 0, "commit message field should still take the remaining width");
            workbench.close();
        });
    }

    /** 提交区：多行输入框下方的 Commit 按钮保持 30 高。 */
    @Test
    void commitButtonMatchesCommitMessageHeight() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git");
            StackPane root = mount(workbench);

            Region field = (Region) root.lookup(".fx-git-commit-row .f-text-area");
            Region button = (Region) root.lookup(".fx-git-commit-row .f-button");
            assertNotNull(field, "commit area should have a message field");
            assertNotNull(button, "commit area should have a Commit button");
            assertTrue(field.getHeight() > 0, "commit message field should be laid out");
            assertEquals(30.0, button.getHeight(), 1.0,
                "Commit button height should stay 30 in the actions row");
            workbench.close();
        });
    }

    /** 右栏不设标题行：面板头部只有工具按钮组，不再显示 Source control 文字。 */
    @Test
    void gitPanelHasNoTitleLabel() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git");
            mount(workbench);

            FSidePanel right = (FSidePanel) workbench.lookup(".f-side-panel-right");
            assertNotNull(right, "right panel not found");
            assertEquals("", right.title(), "right panel must not carry a title label");
            Node title = right.lookup(".f-side-panel-title");
            assertNotNull(title, "the panel header still has a title node");
            assertEquals("", ((Label) title).getText(), "right panel title text must be empty");
            // 头部只保留刷新 / 更多两个工具，同步操作在分支摘要的胶囊菜单里。
            assertEquals(2, right.tools().getChildren().size(), "git header tools should stay compact");
            workbench.close();
        });
    }

    /** Git 操作进行中：全部工具按钮禁用，操作结束后恢复。 */
    @Test
    void gitToolsDisableWhileOperationRuns() throws Exception {
        Path repo = Files.createTempDirectory("fablecode-git-tools");
        Path appHome = Files.createTempDirectory("fablecode-git-tools-home");
        System.clearProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY);
        System.setProperty("jpackage.app-version", "test");
        System.setProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY,
            appHome.toAbsolutePath().toString());
        try {
            Workbench[] opened = new Workbench[1];
            List<FButton>[] toolsRef = new List[1];
            fx(() -> {
                Workbench workbench = new Workbench("");
                opened[0] = workbench;
                mount(workbench);
                // 切到真实工作区：Git 操作在预览路径下会早退，不会进入执行阶段。
                workbench.switchWorkspace(repo);

                FSidePanel right = (FSidePanel) workbench.lookup(".f-side-panel-right");
                assertNotNull(right, "right panel not found");
                FButton syncButton = (FButton) workbench.lookup("#gitSyncButton");
                assertNotNull(syncButton, "sync pill should exist");
                List<FButton> tools = new ArrayList<>();
                tools.add(syncButton);
                for (Node tool : right.tools().getChildren()) {
                    tools.add((FButton) tool);
                }
                assertEquals(3, tools.size());
                for (FButton tool : tools) {
                    assertFalse(tool.isDisabled(), "tools should start enabled");
                }

                // 菜单里的 Fetch 触发后台 git 进程：禁用在提交后台任务前同步完成。
                workbench.rebuildGitSyncMenu();
                workbench.gitSyncMenu().items().get(0).fire();
                for (FButton tool : tools) {
                    assertTrue(tool.isDisabled(),
                        "every git control must be disabled while an operation runs");
                }
                toolsRef[0] = tools;
            });

            // 等操作结束（失败也要回到可用态），再断言恢复。
            // 等待放在 FX 调用之外：FX 线程内阻塞会挡住后台回调的 runLater。
            List<FButton> tools = toolsRef[0];
            long deadline = System.currentTimeMillis() + 20_000L;
            boolean restored = false;
            while (System.currentTimeMillis() < deadline) {
                boolean[] stillDisabled = {true};
                fx(() -> stillDisabled[0] = tools.get(0).isDisabled());
                if (!stillDisabled[0]) {
                    restored = true;
                    break;
                }
                Thread.sleep(50L);
            }
            assertTrue(restored, "git tools must be re-enabled after the operation finishes");
            fx(() -> {
                for (FButton tool : tools) {
                    assertFalse(tool.isDisabled(),
                        "git tools must be re-enabled after the operation finishes");
                }
                opened[0].close();
            });
        } finally {
            System.clearProperty("jpackage.app-version");
            System.clearProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
        }
    }

    /** 提交区可折叠：默认展开，点标题行收起 / 展开，箭头同步旋转。 */
    @Test
    void commitAreaCollapsesFromItsHeader() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git");
            StackPane root = mount(workbench);

            Node head = root.lookup(".fx-git-commit-head");
            Node row = root.lookup(".fx-git-commit-row");
            assertNotNull(head, "commit area should have a header row");
            assertNotNull(row, "commit area should have an input row");
            Node chevron = ((Parent) head).getChildrenUnmodifiable().get(0);

            assertTrue(row.isVisible() && row.isManaged(), "commit area should be expanded by default");
            assertEquals(0, chevron.getRotate(), 0.01, "chevron should point down while expanded");

            Event.fireEvent(head, click());
            assertFalse(row.isVisible(), "clicking the header should collapse the commit area");
            assertFalse(row.isManaged(), "collapsed commit row should not occupy space");
            assertEquals(-90, chevron.getRotate(), 0.01, "chevron should point right when collapsed");
            assertTrue(head.getPseudoClassStates().contains(PseudoClass.getPseudoClass("collapsed")),
                "collapsed state should be exposed as a pseudo-class");

            Event.fireEvent(head, click());
            assertTrue(row.isVisible() && row.isManaged(), "clicking again should expand the commit area");
            assertEquals(0, chevron.getRotate(), 0.01, "chevron should point down after expanding");
            workbench.close();
        });
    }
}
