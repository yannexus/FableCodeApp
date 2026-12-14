package com.fablecode.ui.components;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件树拖拽：文件行能拖出绝对路径，目录行不能拖；相对路径靠注入的解析器落到磁盘。
 */
class FFileTreeDragTest {

  /** 假的工作区根。 */
  private static final Path ROOT = Path.of("D:\\work\\demo");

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

  /** 拖拽内容同时带文件列表与路径文本：附件落点认文件，普通输入框认文本。 */
  @Test
  void dragContentCarriesFileAndPathText() {
    Path file = ROOT.resolve("src/A.java");

    ClipboardContent content = FFileTree.fileDragContent(file);

    assertTrue(content.hasFiles(), "必须带文件列表，输入器的附件落点只认 hasFiles");
    assertEquals(List.of(file.toFile()), content.getFiles(), "文件列表应是该文件的绝对路径");
    assertTrue(content.hasString(), "同时要带路径文本，落到普通输入框不会变成空");
    assertEquals(file.toString(), content.getString(), "文本应是完整绝对路径");
  }

  /** 相对路径经解析器转成绝对路径。 */
  @Test
  void relativePathResolvesThroughResolver() {
    Path resolved = FFileTree.resolveDragPath("src/A.java", path -> ROOT.resolve(path));

    assertEquals(ROOT.resolve("src/A.java").normalize(), resolved, "相对路径应解析到工作区绝对路径");
  }

  /** 解析器返回 null 或抛异常时，不产生拖拽路径。 */
  @Test
  void resolverFailureYieldsNoPath() {
    assertNull(FFileTree.resolveDragPath("src/A.java", path -> null), "解析器返回 null 时不能拖");
    assertNull(FFileTree.resolveDragPath("src/A.java", path -> {
      throw new IllegalArgumentException("boom");
    }), "解析器抛异常时不能拖");
  }

  /** 没设解析器时，相对路径不拖，绝对路径照拖。 */
  @Test
  void withoutResolverOnlyAbsolutePathsDrag() {
    assertNull(FFileTree.resolveDragPath("src/A.java", null), "相对路径没有解析器不能拖");
    assertEquals(ROOT.resolve("README.md"), FFileTree.resolveDragPath(
        ROOT.resolve("README.md").toString(), null), "绝对路径不需要解析器");
  }

  /** 空白路径直接不拖。 */
  @Test
  void blankPathYieldsNoPath() {
    assertNull(FFileTree.resolveDragPath("", path -> ROOT.resolve(path)), "空路径不能拖");
    assertNull(FFileTree.resolveDragPath(null, path -> ROOT.resolve(path)), "null 路径不能拖");
  }

  /** 文件行挂上拖拽处理器，目录行不挂。 */
  @Test
  void fileRowHasDragHandlerAndDirectoryRowDoesNot() throws Exception {
    fx(() -> {
      FFileTree tree = tree();
      tree.setPathResolver(path -> ROOT.resolve(path));
      tree.expanded("src", true);

      assertNotNull(row(tree, "A.java").getOnDragDetected(), "文件行应能发起拖拽");
      assertNull(row(tree, "src").getOnDragDetected(), "目录行不应发起拖拽");
    });
  }

  /** setPathResolver 支持链式调用。 */
  @Test
  void pathResolverIsChainable() throws Exception {
    fx(() -> {
      FFileTree tree = new FFileTree();
      assertSame(tree, tree.setPathResolver(path -> ROOT.resolve(path)), "setPathResolver 应返回自身");
      assertFalse(tree.getStyleClass().isEmpty(), "构造后仍带文件树样式类");
    });
  }

  /** 建一个已完成布局的两层树。 */
  private static FFileTree tree() {
    FFileTree tree = new FFileTree();
    tree.setWorkspace(List.of("src/A.java", "src/B.java", "README.md"),
        List.of(FFileTree.Mark.NONE, FFileTree.Mark.NONE, FFileTree.Mark.NONE),
        List.of("src"), null, null);
    StackPane root = new StackPane(tree);
    new Scene(root, 400, 320);
    root.applyCss();
    root.layout();
    return tree;
  }

  /** 按名称找可见行。 */
  private static Node row(FFileTree tree, String name) {
    for (Node node : tree.lookupAll(".f-tree-row")) {
      if (node.lookup(".f-tree-name") instanceof Label label && name.equals(label.getText())) {
        return node;
      }
    }
    throw new AssertionError("row not found: " + name);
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
}
