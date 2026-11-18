package com.fablecode.ui.shell;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Paint;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
                WorkbenchGitChromeTest.class.getResource("/com/fablecode/ui/" + path).toExternalForm());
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

            assertTrue(root.lookupAll(".f-tree-mark").isEmpty(), "文件树不应再有状态字母");
            Node modified = root.lookup(".f-tree-row-git-modified");
            assertNotNull(modified, "standard 场景应有修改过的文件");
            Node plain = plainRow(root);
            assertNotNull(plain, "standard 场景应有未修改的文件");

            Label modifiedName = (Label) modified.lookup(".f-tree-name");
            Label plainName = (Label) plain.lookup(".f-tree-name");
            assertEquals("AcpClient.java", modifiedName.getText(), "文件名不应再拼接状态字母");
            Paint modifiedFill = modifiedName.getTextFill();
            assertNotNull(modifiedFill, "文件名应已应用样式");
            assertNotEquals(modifiedFill, plainName.getTextFill(), "修改过的文件名应与普通文件不同色");
        });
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
            assertNotNull(row, "git 场景应有变更文件行");
            List<Node> children = new ArrayList<>(((HBox) row).getChildrenUnmodifiable());
            assertTrue(children.get(1) instanceof Label, "第二个子节点应是文件名");
            assertTrue(children.get(2) instanceof Label, "第三个子节点应是目录");
            Label name = (Label) children.get(1);
            Label dir = (Label) children.get(2);
            double gap = dir.getBoundsInParent().getMinX() - name.getBoundsInParent().getMaxX();
            assertEquals(8, gap, 1.0, "目录应紧跟在文件名后面（间距 8），不能被推到行尾");
            assertTrue(((HBox) row).getChildrenUnmodifiable().get(3) instanceof Region,
                "行尾应有吸收剩余宽度的空白 Region");

            Node head = root.lookup(".fx-git-group-head");
            assertNotNull(head, "应有变更分组标题");
            Node files = (Node) head.getParent().lookup(".fx-git-group-files");
            Node chevron = ((HBox) head).getChildrenUnmodifiable().get(0);
            assertTrue(files.isVisible(), "分组默认展开");

            Event.fireEvent(head, click());
            assertFalse(files.isVisible(), "点击分组标题应收起文件");
            assertFalse(files.isManaged(), "收起后不应占位");
            assertEquals(-90, chevron.getRotate(), 0.01, "收起后箭头应指向右");

            Event.fireEvent(head, click());
            assertTrue(files.isVisible(), "再次点击应展开文件");
            assertEquals(0, chevron.getRotate(), 0.01, "展开后箭头应指向下");
        });
    }

    /** 往节点上打一次左键单击。 */
    private static MouseEvent click() {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, true, false, false, null);
    }

    /** 非仓库时隐藏分支摘要与只读说明，只显示居中的状态卡片。 */
    @Test
    void noRepoShowsOnlyStateCard() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("git-norepo");
            StackPane root = mount(workbench);

            Node top = root.lookup(".fx-git-top");
            Node note = root.lookup(".fx-git-note");
            assertNotNull(top, "应存在分支摘要节点");
            assertNotNull(note, "应存在只读说明节点");
            assertFalse(top.isVisible(), "非仓库时不应显示分支摘要");
            assertFalse(note.isVisible(), "非仓库时不应显示只读说明");

            Node state = root.lookup(".fx-git-state");
            assertNotNull(state, "非仓库时应有状态卡片");
            assertTrue(state.isVisible(), "状态卡片应可见");
            Label title = (Label) state.lookup(".fx-git-state-title");
            assertEquals("Not a Git repository", title.getText());
            Label body = (Label) state.lookup(".fx-git-state-body");
            assertEquals("Source control is unavailable for this folder.", body.getText());
            assertTrue(state.getBoundsInParent().getWidth() > 0, "状态卡片应有宽度");
        });
    }
}
