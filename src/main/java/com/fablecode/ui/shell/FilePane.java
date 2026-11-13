package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FBadge;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FScrollPane;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.FilePreview;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/**
 * 只读代码文件页签（原型 {@code .file-view}）：面包屑 + 行号 + 轻语法着色，不做编辑与保存。
 */
public final class FilePane extends VBox {

  /** 高亮 token：注释 / 字符串 / 关键字 / 数字。 */
  private static final Pattern TOKEN = Pattern.compile(
      "(//.*$)|(\"(?:\\\\.|[^\"\\\\])*\")|('(?:\\\\.|[^'\\\\])*')|"
          + "(\\b(?:package|import|public|private|protected|static|final|class|interface|record|"
          + "enum|extends|implements|new|return|if|else|for|while|switch|case|try|catch|"
          + "throw|throws|void|boolean|int|long|double|float|char|byte|short|null|true|false|"
          + "this|super)\\b)|(\\b\\d+(?:\\.\\d+)?\\b)");

  /** 面包屑路径容器。 */
  private final HBox crumbPath = new HBox(4);

  /** 语言 / 编码信息。 */
  private final Label meta = new Label();

  /** 修改徽标。 */
  private final FBadge modified = FBadge.of(I18n.get(I18nKeys.UI_FILE_MODIFIED),
      FBadge.Variant.WARN);

  /** 代码列。 */
  private final VBox code = new VBox();

  /** 当前预览。 */
  private FilePreview preview;

  /** 当前工作区根；复制路径时要给出绝对路径，而不是仓库内相对路径。 */
  private java.nio.file.Path root;

  /**
   * 构造。
   */
  public FilePane() {
    getStyleClass().add("fx-file-pane");

    getChildren().addAll(buildCrumb(), buildCodeScroll());
  }

  /**
   * 面包屑行。
   */
  private Node buildCrumb() {
    Node icon = LucideIcon.create(LucideIcon.Glyph.FILE_CODE, 14, "fx-file-crumb-icon");

    crumbPath.getStyleClass().add("fx-file-crumb-path");

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    spacer.setMinWidth(8);

    meta.getStyleClass().add("fx-file-meta");

    FButton copy = FButton.of(I18n.get(I18nKeys.UI_FILE_COPY_PATH), FButton.Variant.DEFAULT)
        .icon(LucideIcon.create(LucideIcon.Glyph.COPY, 13, "fx-file-copy-icon"))
        .size(FButton.Size.MINI);
    copy.getStyleClass().add("fx-file-copy");
    copy.setOnAction(event -> com.fablecode.ui.components.FileActions.copy(absolutePath()));

    HBox row = new HBox(6, icon, crumbPath, modified, spacer, meta, copy);
    row.getStyleClass().add("fx-file-crumb");
    row.setAlignment(Pos.CENTER_LEFT);

    // 960 宽时这一行只有 608px（内容需要 658），HBox 会按比例压缩所有子节点，
    // 于是「Modified」「Java · UTF-8」「Copy path」全被省略成半截。
    // 右侧三件是固定文案、且 Copy path 是可用控件，必须完整；宽度不足先省语言/编码（辅助信息），
    // 再让面包屑自己省略（UI_DESIGN §3 降级规则：空间不足先丢辅助信息）。
    crumbPath.setMinWidth(0);
    modified.setMinWidth(Region.USE_PREF_SIZE);
    meta.setMinWidth(Region.USE_PREF_SIZE);
    copy.setMinWidth(Region.USE_PREF_SIZE);
    meta.visibleProperty().bind(row.widthProperty().greaterThan(700));
    meta.managedProperty().bind(meta.visibleProperty());
    return row;
  }

  /**
   * 代码滚动区。
   */
  private Node buildCodeScroll() {
    code.getStyleClass().add("fx-code-lines");
    FScrollPane scroll = FScrollPane.of(code).verticalOnly().fitToWidth(false);
    scroll.getStyleClass().add("fx-file-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);
    return scroll;
  }

  /**
   * 绑定工作区根目录；没有根时复制相对路径。
   *
   * @param root 工作区根
   */
  public void setRoot(java.nio.file.Path root) {
    this.root = root;
  }

  /** 当前预览的绝对路径（Copy path 用）；无预览时为空串。 */
  private String absolutePath() {
    if (preview == null) {
      return "";
    }
    if (root == null) {
      return preview.path();
    }
    return root.resolve(preview.path()).toAbsolutePath().normalize().toString();
  }

  /**
   * 装载文件预览。
   *
   * @param value 预览
   */
  public void setFile(FilePreview value) {
    preview = value;
    crumbPath.getChildren().clear();
    String[] parts = value.path().split("/");
    for (int index = 0; index < parts.length; index++) {
      Label part = new Label(parts[index]);
      part.getStyleClass().add("fx-file-crumb-part");
      if (index == parts.length - 1) {
        part.getStyleClass().add("fx-file-crumb-leaf");
      }
      crumbPath.getChildren().add(part);
      if (index < parts.length - 1) {
        Label sep = new Label("\u203a");
        sep.getStyleClass().add("fx-file-crumb-sep");
        crumbPath.getChildren().add(sep);
      }
    }
    modified.setVisible(value.modified());
    modified.setManaged(value.modified());
    meta.setText(I18n.get(I18nKeys.UI_FILE_META, value.language().isBlank() ? "Text" : value.language()));
    renderCode(value.content(), value.language());
  }

  /** 单次最多渲染的行数：每行 4~5 个节点，超过后构建成本会直接压在 FX 线程上。 */
  private static final int MAX_RENDERED_LINES = 3_000;

  /**
   * 渲染代码行。
   */
  private void renderCode(String content, String language) {
    code.getChildren().clear();
    String[] lines = content.replace("\r\n", "\n").split("\n", -1);
    int rendered = Math.min(lines.length, MAX_RENDERED_LINES);
    for (int index = 0; index < rendered; index++) {
      Label number = new Label(String.valueOf(index + 1));
      number.getStyleClass().add("fx-code-line-number");
      number.setMinWidth(56);
      number.setPrefWidth(56);
      number.setAlignment(Pos.TOP_RIGHT);

      TextFlow text = highlight(lines[index], language);
      text.getStyleClass().add("fx-code-line-text");
      HBox.setHgrow(text, Priority.ALWAYS);

      HBox row = new HBox(number, text);
      row.getStyleClass().add("fx-code-line");
      code.getChildren().add(row);
    }
    if (lines.length > rendered) {
      Label note = new Label(I18n.get(I18nKeys.UI_FILE_LINES_TRUNCATED,
          rendered, lines.length));
      note.getStyleClass().add("fx-code-truncated");
      code.getChildren().add(note);
    }
  }

  /** 已渲染的代码行数（回归用）。 */
  int renderedLineCount() {
    int count = 0;
    for (Node child : code.getChildren()) {
      if (child.getStyleClass().contains("fx-code-line")) {
        count++;
      }
    }
    return count;
  }

  /** 是否显示行数截断说明（回归用）。 */
  boolean showsTruncationNote() {
    return code.getChildren().stream()
        .anyMatch(child -> child.getStyleClass().contains("fx-code-truncated"));
  }

  /**
   * 逐行着色。
   */
  private static TextFlow highlight(String line, String language) {
    TextFlow flow = new TextFlow();
    if (line.isEmpty()) {
      flow.getChildren().add(styled(" ", "fx-code-plain"));
      return flow;
    }
    Matcher matcher = TOKEN.matcher(line);
    int index = 0;
    while (matcher.find()) {
      if (matcher.start() > index) {
        flow.getChildren().add(styled(line.substring(index, matcher.start()), "fx-code-plain"));
      }
      String token = matcher.group();
      String style;
      if (matcher.group(1) != null || matcher.group(2) != null || matcher.group(3) != null) {
        style = matcher.group(1) != null ? "fx-code-comment" : "fx-code-string";
      } else if (matcher.group(4) != null) {
        style = "fx-code-keyword";
      } else {
        style = "fx-code-number";
      }
      flow.getChildren().add(styled(token, style));
      index = matcher.end();
    }
    if (index < line.length()) {
      flow.getChildren().add(styled(line.substring(index), "fx-code-plain"));
    }
    return flow;
  }

  /**
   * 一段着色文本。
   */
  private static Text styled(String text, String styleClass) {
    Text node = new Text(text);
    node.getStyleClass().add(styleClass);
    return node;
  }

  /**
   * 当前路径。
   *
   * @return 路径
   */
  public String path() {
    return preview == null ? "" : preview.path();
  }

  /**
   * 当前预览。
   *
   * @return 预览
   */
  public FilePreview preview() {
    return preview;
  }
}
