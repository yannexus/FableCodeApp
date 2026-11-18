package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FBadge;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.components.FScrollPane;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.FilePreview;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 只读代码文件页签（原型 {@code .file-view}）：面包屑 + 行号 + 轻语法着色，不做编辑与保存。
 */
public final class FilePane extends VBox {

  /** 面包屑路径容器。 */
  private final HBox crumbPath = new HBox(4);

  /** 语言 / 编码信息。 */
  private final Label meta = new Label();

  /** 修改徽标。 */
  private final FBadge modified = FBadge.of(I18n.get(I18nKeys.UI_FILE_MODIFIED),
      FBadge.Variant.WARN);

  /** 虚拟化的代码行容器：只建视口附近的行，文件再大也不全量建节点。 */
  private final CodeLinesView code;

  /** 代码滚动区。 */
  private final FScrollPane codeScroll;

  /** 当前预览。 */
  private FilePreview preview;

  /** 当前工作区根；复制路径时要给出绝对路径，而不是仓库内相对路径。 */
  private java.nio.file.Path root;

  /**
   * 构造。
   */
  public FilePane() {
    getStyleClass().add("fx-file-pane");

    codeScroll = FScrollPane.of(null).verticalOnly().fitToWidth(true);
    codeScroll.getStyleClass().add("fx-file-scroll");
    VBox.setVgrow(codeScroll, Priority.ALWAYS);
    code = new CodeLinesView(codeScroll);
    codeScroll.setContent(code);

    getChildren().addAll(buildCrumb(), codeScroll);
  }

  /**
   * 面包屑行。
   */
  private Node buildCrumb() {
    Node icon = FIcon.of(LucideIcon.Glyph.FILE_CODE, "fx-file-crumb-icon");

    crumbPath.getStyleClass().add("fx-file-crumb-path");

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    spacer.setMinWidth(8);

    meta.getStyleClass().add("fx-file-meta");

    FButton copy = FButton.of(I18n.get(I18nKeys.UI_FILE_COPY_PATH), FButton.Variant.DEFAULT)
        .icon(FIcon.of(LucideIcon.Glyph.COPY, "fx-file-copy-icon"))
        .buttonHeight(24);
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
    code.setContent(value.content());
  }

  /** 已渲染的代码行数（回归用）：只统计视口附近的行，不是文件总行数。 */
  int renderedLineCount() {
    return code.renderedLineCount();
  }

  /** 第一个已渲染行的行号（回归用）。 */
  int firstRenderedLine() {
    return code.firstRenderedLine();
  }

  /** 最后一个已渲染行的行号（回归用）。 */
  int lastRenderedLine() {
    return code.lastRenderedLine();
  }

  /** 文件总行数（回归用）。 */
  int totalLineCount() {
    return code.totalLineCount();
  }

  /** 代码滚动容器（回归用）。 */
  FScrollPane codeScroll() {
    return codeScroll;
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
