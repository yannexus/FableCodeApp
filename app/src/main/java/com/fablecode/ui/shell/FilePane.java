package com.fablecode.ui.shell;

import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import com.fablecode.ui.shell.WorkbenchModel.FilePreview;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 只读代码文件页签（原型 {@code .file-view}）：行号 + 轻语法着色，不做编辑与保存。
 */
public final class FilePane extends VBox {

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

    // 长行不折行、不裁切：内容保持自己的宽度（FScrollPane 默认 fitToWidth=true 会把它
    // 拉回视口宽、长行只能被裁掉），超出视口时出现横向滚动条。
    codeScroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
    codeScroll.getStyleClass().add("fx-file-scroll");
    VBox.setVgrow(codeScroll, Priority.ALWAYS);
    code = new CodeLinesView(codeScroll);
    codeScroll.setContent(code);

    getChildren().add(codeScroll);
  }

  /**
   * 绑定工作区根目录；没有根时复制相对路径。
   *
   * @param root 工作区根
   */
  public void setRoot(java.nio.file.Path root) {
    this.root = root;
  }

  /**
   * 当前预览的绝对路径（状态栏 Copy path 用）；无预览时为空串。
   *
   * @return 绝对路径
   */
  public String absolutePath() {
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
    code.setContent(value.content());
  }

  /**
   * 刷新已打开文件的预览：内容或语言变化时才重建代码行，避免每轮扫描都重置滚动位置。
   *
   * @param value 最新预览
   * @return true 表示正文发生了变化
   */
  public boolean updateFile(FilePreview value) {
    if (value == null) {
      return false;
    }
    FilePreview previous = preview;
    preview = value;
    boolean changed = previous == null
        || !java.util.Objects.equals(previous.language(), value.language())
        || !java.util.Objects.equals(previous.content(), value.content());
    if (changed) {
      code.setContent(value.content());
    }
    return changed;
  }

  /**
   * 设置正文选区的键位（复制 / 取消）；由应用层把用户改过的 {@code key_set.json} 接进来。
   *
   * @param matcher 键位匹配回调
   */
  public void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
    code.setKeyMatcher(matcher);
  }

  /** 正文选区控制器（回归用）。 */
  FTextSelection textSelection() {
    return code.textSelection();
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
