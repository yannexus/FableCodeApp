package com.fablecode.ui.shell;

import com.fablecode.git.GitHistory;
import com.fablecode.ui.shell.WorkbenchModel.FilePreview;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Shape;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 滚动时不该闪「黑影」：窗口化列表新补进视口的行必须复用旧节点，因此当帧就已经带着
 * CSS 解析好的文字颜色、字体与图形描边。
 *
 * <p>这一组用例只做一次 {@code layout()}、不补 {@code applyCss()}：正好模拟真实脉冲里
 * 「CSS 已经跑过、布局阶段新建了行」的那一刻。若要重新引入「丢弃 + 新建行」的写法，
 * 这里量到的会是默认黑（{@code 0x000000ff}）与默认字体，用例会红。</p>
 */
class ScrollShadowTest {

  /** 文件行数：远多于视口，滚动一定换一整屏行。 */
  private static final int LINES = 5_000;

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

  /** 代码页：滚到底以后，窗口里的行文字当帧就是主题色，且行节点是回收复用的。 */
  @Test
  void codeRowsKeepThemeColorWhenScrolling() throws Exception {
    fx(() -> {
      FilePane pane = new FilePane();
      StackPane root = mount(pane);
      pane.setFile(new FilePreview("big.txt", "Text", largeFile(), false));
      settle(root);

      Color expected = colorOf(firstText(pane.lookupAll(".fx-code-line-text")));
      assertNotEquals(Color.BLACK, expected, "主题文字色不该是纯黑，否则这条用例量不到东西");
      Set<Integer> before = identities(pane.lookupAll(".fx-code-line"));

      scrollToEnd(pane.codeScroll(), root);

      assertEquals(expected, colorOf(firstText(pane.lookupAll(".fx-code-line-text"))),
          "滚动补进来的行当帧就该是主题文字色（新建的行会是默认黑）");
      assertFalse(identities(pane.lookupAll(".fx-code-line")).stream().noneMatch(before::contains),
          "滚出窗口的行节点应回收复用，而不是整屏重建");
    });
  }

  /** diff 页：同一套判定，另外要求增删行的浅底色与文字色都不回落到默认值。 */
  @Test
  void diffRowsKeepThemeColorWhenScrolling() throws Exception {
    fx(() -> {
      DiffPane pane = new DiffPane();
      StackPane root = mount(pane);
      pane.setDiff(largeDiff(), false, false, "");
      settle(root);

      Color expected = colorOf(firstText(pane.lookupAll(".fx-diff-text")));
      assertNotEquals(Color.BLACK, expected, "主题文字色不该是纯黑，否则这条用例量不到东西");
      Set<Integer> before = identities(pane.lookupAll(".fx-diff-line"));

      scrollToEnd(pane.diffScroll(), root);

      assertEquals(expected, colorOf(firstText(pane.lookupAll(".fx-diff-text"))),
          "滚动补进来的 diff 行当帧就该是主题文字色");
      assertFalse(identities(pane.lookupAll(".fx-diff-line")).stream().noneMatch(before::contains),
          "滚出窗口的 diff 行节点应回收复用");
    });
  }

  /** 提交图：主题文字与泳道线段 / 节点描边在滚动当帧也是主题色，不是默认黑。 */
  @Test
  void graphRowsKeepThemePaintWhenScrolling() throws Exception {
    fx(() -> {
      GitGraphPane pane = new GitGraphPane();
      StackPane root = mount(pane);
      pane.setHistory(snapshot(LINES / 10));
      settle(root);

      Label subject = firstOf(pane.lookupAll(".fx-graph-subject"), Label.class);
      Color text = (Color) subject.getTextFill();
      Shape edge = firstOf(pane.lookupAll(".fx-graph-edge"), Shape.class);
      Color stroke = (Color) edge.getStroke();
      assertNotEquals(Color.BLACK, text, "主题文字色不该是纯黑");
      assertNotEquals(Color.BLACK, stroke, "泳道线段的描边不该是纯黑");
      Set<Integer> before = identities(pane.lookupAll(".fx-graph-row"));

      scrollToEnd(pane.graphScroll(), root);

      assertEquals(text, (Color) firstOf(pane.lookupAll(".fx-graph-subject"), Label.class).getTextFill(),
          "滚动补进来的行主题文字当帧就该是主题色");
      assertEquals(stroke,
          (Color) firstOf(pane.lookupAll(".fx-graph-edge"), Shape.class).getStroke(),
          "滚动补进来的行泳道描边当帧就该是主题色");
      assertFalse(identities(pane.lookupAll(".fx-graph-row")).stream().noneMatch(before::contains),
          "滚出窗口的行节点应回收复用");
    });
  }

  /**
   * 把面板挂进带主题样式的场景。
   *
   * @param pane 被测面板
   * @return 场景根
   */
  private static StackPane mount(javafx.scene.layout.Pane pane) {
    StackPane root = new StackPane(pane);
    Scene scene = new Scene(root, 900, 600);
    for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
        "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
      scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
    }
    root.applyCss();
    root.layout();
    return root;
  }

  /** 走一次完整脉冲：CSS 落地后再布局（行节点是布局阶段建的，要再套一次 CSS）。 */
  private static void settle(StackPane root) {
    for (int pass = 0; pass < 3; pass++) {
      root.applyCss();
      root.layout();
    }
  }

  /** 滚到底并只做布局：这一帧没有 CSS 机会，量到的就是「渲染时真实用的样式」。 */
  private static void scrollToEnd(com.fableui.ui.components.FScrollPane scroll, StackPane root) {
    scroll.setVvalue(1);
    scroll.layout();
    root.layout();
  }

  /** 一组节点里第一个 Text（代码行是 TextFlow 里的 Text，diff 行是直接的 Text）。 */
  private static Text firstText(Set<Node> nodes) {
    for (Node node : nodes) {
      if (node instanceof Text text) {
        return text;
      }
      if (node instanceof TextFlow flow && !flow.getChildren().isEmpty()
          && flow.getChildren().get(0) instanceof Text text) {
        return text;
      }
    }
    throw new AssertionError("no text node found");
  }

  private static Color colorOf(Text text) {
    return (Color) text.getFill();
  }

  private static <T> T firstOf(Set<Node> nodes, Class<T> type) {
    for (Node node : nodes) {
      if (type.isInstance(node)) {
        return type.cast(node);
      }
    }
    throw new AssertionError("no " + type.getSimpleName() + " found");
  }

  /** 节点身份集合：复用节点身份不变，重建则全变。 */
  private static Set<Integer> identities(Set<Node> nodes) {
    Set<Integer> values = new HashSet<>();
    for (Node node : nodes) {
      values.add(System.identityHashCode(node));
    }
    return values;
  }

  /** 造一个大文件。 */
  private static String largeFile() {
    StringBuilder content = new StringBuilder();
    for (int index = 0; index < LINES; index++) {
      content.append("line ").append(index).append('\n');
    }
    return content.toString();
  }

  /** 造一个大 diff：一个 hunk 头 + 大量增删行。 */
  private static String largeDiff() {
    StringBuilder diff = new StringBuilder("diff --git a/a.txt b/a.txt\n"
        + "index 111..222 100644\n"
        + "--- a/a.txt\n"
        + "+++ b/a.txt\n"
        + "@@ -1," + LINES + " +1," + LINES + " @@\n");
    for (int index = 0; index < LINES; index++) {
      diff.append(index % 2 == 0 ? "-old " : "+new ").append(index).append('\n');
    }
    return diff.toString();
  }

  /** 造一段线性提交历史。 */
  private static GitHistory.Snapshot snapshot(int count) {
    List<GitHistory.Commit> commits = new ArrayList<>();
    for (int index = count - 1; index >= 0; index--) {
      String hash = String.format("%040d", index);
      List<String> parents = index == 0 ? List.of() : List.of(String.format("%040d", index - 1));
      List<GitHistory.Ref> refs = index == count - 1
          ? List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD))
          : List.of();
      commits.add(new GitHistory.Commit(hash, hash.substring(0, 7), parents, "author",
          1_797_223_363L + index, refs, "commit " + index));
    }
    return new GitHistory.Snapshot(GitHistory.State.OK, commits, false, "");
  }

  /** 在 JavaFX 线程执行断言。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(30, TimeUnit.SECONDS);
  }
}
