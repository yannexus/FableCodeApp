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
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 滚动时不该闪「黑影」：窗口化列表在视口边缘补进来的行，必须当帧就带着 CSS 解析好的
 * 文字颜色、字体与图形描边。
 *
 * <p>判定用「默认值特征」而不是某个具体颜色：未套 CSS 的 `Text` 是 {@code fill=黑}、
 * {@code font=System 12.0}，泳道描边是黑。所有用例只调 {@code layout()}、**不补
 * {@code applyCss()}**，正好是真实脉冲里「CSS 阶段已过、布局阶段补了行」的那一刻。</p>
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

  /**
   * 代码页：**第一次**往下拖动时，视口只挪一行、顶部还没滚出窗口（回收池是空的），
   * 只能新建底部那一行。用户报的「刚开始拖动还有黑影，后面就没了」就是这个场景——
   * 后面几帧池子有货，不再新建节点。
   */
  @Test
  void firstDragKeepsThemeStyleOnNewlyBuiltRow() throws Exception {
    fx(() -> {
      FilePane pane = new FilePane();
      StackPane root = mount(pane);
      pane.setFile(new FilePreview("big.txt", "Text", largeFile(), false));
      settle(root);
      Font reference = themeFont(pane.lookupAll(".fx-code-line-text"));

      // 偏移约一行（1 行 = 19.4px，总高 5000 行）：顶部行仍在窗口里，底部补两行。
      pane.codeScroll().setVvalue(0.0002);
      pane.codeScroll().layout();
      root.layout();

      assertTextsThemed(pane.lookupAll(".fx-code-line-text"), reference,
          "第一次拖动补出来的行当帧就该是主题字号与主题色");
    });
  }

  /** 代码页：滚到底以后，窗口里的行文字当帧就是主题样式，且行节点是回收复用的。 */
  @Test
  void codeRowsKeepThemeStyleWhenScrolling() throws Exception {
    fx(() -> {
      FilePane pane = new FilePane();
      StackPane root = mount(pane);
      pane.setFile(new FilePreview("big.txt", "Text", largeFile(), false));
      settle(root);
      Font reference = themeFont(pane.lookupAll(".fx-code-line-text"));
      Set<Integer> before = identities(pane.lookupAll(".fx-code-line"));

      scrollToEnd(pane.codeScroll(), root);

      assertTextsThemed(pane.lookupAll(".fx-code-line-text"), reference,
          "滚动补进来的行当帧就该是主题字号与主题色");
      assertFalse(identities(pane.lookupAll(".fx-code-line")).stream().noneMatch(before::contains),
          "滚出窗口的行节点应回收复用，而不是整屏重建");
    });
  }

  /** diff 页：第一次拖动（池空、只补一行）也不许闪默认黑。 */
  @Test
  void firstDiffDragKeepsThemeStyleOnNewlyBuiltRow() throws Exception {
    fx(() -> {
      DiffPane pane = new DiffPane();
      StackPane root = mount(pane);
      pane.setDiff(largeDiff(), false, false, "");
      settle(root);
      Font reference = themeFont(pane.lookupAll(".fx-diff-text"));

      pane.diffScroll().setVvalue(0.0002);
      pane.diffScroll().layout();
      root.layout();

      assertTextsThemed(pane.lookupAll(".fx-diff-text"), reference,
          "第一次拖动补出来的 diff 行当帧就该是主题字号与主题色");
    });
  }

  /** diff 页：同一套判定（增删行底浅，黑字最显眼）。 */
  @Test
  void diffRowsKeepThemeStyleWhenScrolling() throws Exception {
    fx(() -> {
      DiffPane pane = new DiffPane();
      StackPane root = mount(pane);
      pane.setDiff(largeDiff(), false, false, "");
      settle(root);
      Font reference = themeFont(pane.lookupAll(".fx-diff-text"));
      Set<Integer> before = identities(pane.lookupAll(".fx-diff-line"));

      scrollToEnd(pane.diffScroll(), root);

      assertTextsThemed(pane.lookupAll(".fx-diff-text"), reference,
          "滚动补进来的 diff 行当帧就该是主题字号与主题色");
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
      Font font = subject.getFont();
      Color stroke = (Color) firstOf(pane.lookupAll(".fx-graph-edge"), Shape.class).getStroke();
      assertNotEquals(Color.BLACK, text, "主题文字色不该是纯黑");
      assertNotEquals(Color.BLACK, stroke, "泳道线段的描边不该是纯黑");
      Set<Integer> before = identities(pane.lookupAll(".fx-graph-row"));

      scrollToEnd(pane.graphScroll(), root);

      for (Node node : pane.lookupAll(".fx-graph-subject")) {
        Label label = (Label) node;
        assertEquals(text, (Color) label.getTextFill(), "滚动补进来的行主题文字当帧就该是主题色");
        assertEquals(font, label.getFont(), "滚动补进来的行主题文字当帧就该是主题字号");
      }
      for (Node node : pane.lookupAll(".fx-graph-edge")) {
        Shape edge = (Shape) node;
        if (edge.isVisible()) {
          assertEquals(stroke, (Color) edge.getStroke(), "滚动补进来的行泳道描边当帧就该是主题色");
        }
      }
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

  /** 取一行文字的字体作为主题参照（行号列 / 正文都用同一个等宽字体）。 */
  private static Font themeFont(Set<Node> scope) {
    for (Node node : scope) {
      if (node instanceof TextFlow flow) {
        for (Node child : flow.getChildren()) {
          if (child instanceof Text text) {
            return text.getFont();
          }
        }
      }
      if (node instanceof Text text) {
        return text.getFont();
      }
    }
    throw new AssertionError("no text node found");
  }

  /**
   * 每个可见的文字段都必须已经带上主题样式：字体等于参照字体，颜色不是默认黑。
   *
   * <p>不能只比颜色——语法着色本来就分 `plain` / `comment` / `string` / `keyword` / `number`
   * 五种色，未套 CSS 的统一特征才是「黑 + System 12.0」。</p>
   */
  private static void assertTextsThemed(Set<Node> scope, Font reference, String message) {
    int checked = 0;
    for (Node node : scope) {
      List<Text> texts = new ArrayList<>();
      if (node instanceof Text text) {
        texts.add(text);
      } else if (node instanceof TextFlow flow) {
        for (Node child : flow.getChildren()) {
          if (child instanceof Text text) {
            texts.add(text);
          }
        }
      }
      for (Text text : texts) {
        if (!text.isVisible() || text.getText().isBlank()) {
          continue;
        }
        assertNotEquals(Color.BLACK, text.getFill(),
            message + "（默认黑：" + text.getText() + "）");
        assertEquals(reference, text.getFont(),
            message + "（默认字体：" + text.getText() + "）");
        checked++;
      }
    }
    assertTrue(checked > 0, "没有量到任何行文字，用例无效");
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
