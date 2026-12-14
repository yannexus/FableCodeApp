package com.fablecode.ui.shell;

import com.fablecode.git.CommitDetail;
import com.fablecode.git.GitHistory;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FScrollPane;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 提交详情：hash / 作者 / 绝对时间 / 正文 / 变更文件清单。
 *
 * <p>右栏最窄只有 240：这里不复用「列表 + 详情」的上下分栏，而是整块替换列表，返回按钮回到
 * 提交图。整块内容只有一条纵向滚动条，正文与文件清单在同一篇文档里滚动，不会出现嵌套滚动。</p>
 *
 * <p>本类只负责渲染，读盘与线程都由 {@code Workbench} 负责：{@link #setLoading} 先出骨架，
 * {@link #setDetail} 再填正文与文件。</p>
 */
final class CommitDetailView extends VBox {

  /** 绝对时间：日期 + 分钟，避免相对文案需要本地化。 */
  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

  /** 内容滚动容器（纵向）。 */
  private final FScrollPane scroll;

  /** 完整 hash 标签：窄栏只放短 hash，完整值进 tooltip 与复制按钮。 */
  private final Label hash = new Label();

  /** 作者 + 绝对时间。 */
  private final Label meta = new Label();

  /** 状态提示（加载中 / 失败）。 */
  private final Label notice = new Label();

  /** 提交正文；保留换行，按宽度折行。 */
  private final Label body = new Label();

  /** 变更文件标题（数量 / 截断）。 */
  private final Label filesTitle = new Label();

  /** 变更文件行容器。 */
  private final VBox files = new VBox();

  /** 变更文件路径（与 {@link #files} 的行一一对应；双击回调与回归都用它）。 */
  private final java.util.List<String> rowPaths = new java.util.ArrayList<>();

  /** 返回列表回调。 */
  private Runnable onBack = () -> { };

  /** 双击变更文件打开提交内 diff 的回调（参数是仓库内相对路径）。 */
  private Consumer<String> onOpenFile = path -> { };

  /** 当前提交；{@code null} 表示还没装载。 */
  private GitHistory.Commit commit;

  /** 构造。 */
  CommitDetailView() {
    getStyleClass().add("fx-graph-detail");

    FButton back = FButton.iconOnly(backIcon()).boxSize(22)
        .tooltip(I18n.get(I18nKeys.UI_GIT_GRAPH_DETAIL_BACK));
    back.getStyleClass().add("fx-graph-detail-back");
    back.setOnAction(event -> onBack.run());

    hash.getStyleClass().add("fx-graph-detail-hash");

    FButton copy = FButton.iconOnly(
        LucideIcon.create(LucideIcon.Glyph.COPY, 12, "fx-graph-detail-icon"))
        .boxSize(22).tooltip(I18n.get(I18nKeys.UI_GIT_GRAPH_COPY_HASH));
    copy.setOnAction(event -> {
      if (commit != null) {
        FileActions.copy(commit.hash());
      }
    });

    HBox head = new HBox(6, back, hash, FFlexSpacer.create(), copy);
    head.getStyleClass().add("fx-graph-detail-head");
    head.setAlignment(Pos.CENTER_LEFT);
    head.setMinWidth(0);

    meta.getStyleClass().add("fx-graph-detail-meta");
    meta.setWrapText(true);
    meta.setMinWidth(0);

    notice.getStyleClass().add("fx-graph-notice");
    notice.setWrapText(true);
    notice.setVisible(false);
    notice.setManaged(false);

    body.getStyleClass().add("fx-graph-detail-body");
    body.setWrapText(true);
    body.setMinWidth(0);
    body.setMaxWidth(Double.MAX_VALUE);

    filesTitle.getStyleClass().add("fx-graph-detail-files-title");
    filesTitle.setVisible(false);
    filesTitle.setManaged(false);

    files.getStyleClass().add("fx-graph-detail-files");

    VBox content = new VBox(6, head, meta, notice, body, filesTitle, files);
    content.getStyleClass().add("fx-graph-detail-content");
    content.setPadding(new Insets(10, 10, 12, 10));
    content.setMinWidth(0);

    scroll = FScrollPane.of(content).fitToWidth(true).verticalOnly();
    scroll.getStyleClass().add("fx-graph-detail-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);
    getChildren().add(scroll);
  }

  /** 向左的箭头：图标集里没有 ARROW_LEFT，折一个向右的尖角。 */
  private static Node backIcon() {
    Node icon = LucideIcon.create(LucideIcon.Glyph.CHEVRON_RIGHT, 14, "fx-graph-detail-icon");
    icon.setRotate(180);
    return icon;
  }

  /**
   * 设置返回回调。
   *
   * @param value 回调
   */
  void setOnBack(Runnable value) {
    onBack = value == null ? () -> { } : value;
  }

  /**
   * 设置「打开提交内 diff」回调。
   *
   * @param value 回调（参数是仓库内相对路径）
   */
  void setOnOpenFile(Consumer<String> value) {
    onOpenFile = value == null ? path -> { } : value;
  }

  /**
   * 切到某条提交并进入加载态：头部信息立刻可见，正文与文件等后台读完再填。
   *
   * @param value 提交
   */
  void setLoading(GitHistory.Commit value) {
    commit = value;
    if (value == null) {
      hash.setText("");
      hash.setTooltip(null);
      meta.setText("");
    } else {
      hash.setText(value.shortHash());
      hash.setTooltip(new Tooltip(value.hash()));
      meta.setText(value.author() + " · " + (value.authorTime() <= 0 ? ""
          : TIME.format(Instant.ofEpochSecond(value.authorTime()))));
    }
    body.setText("");
    body.setVisible(false);
    body.setManaged(false);
    filesTitle.setVisible(false);
    filesTitle.setManaged(false);
    files.getChildren().clear();
    showNotice(I18n.get(I18nKeys.UI_GIT_GRAPH_DETAIL_LOADING));
  }

  /**
   * 填入一次读取结果。
   *
   * @param detail 详情；{@code null} 按加载失败处理
   */
  void setDetail(CommitDetail detail) {
    CommitDetail value = detail == null ? CommitDetail.failed("") : detail;
    if (!value.available()) {
      body.setVisible(false);
      body.setManaged(false);
      filesTitle.setVisible(false);
      filesTitle.setManaged(false);
      files.getChildren().clear();
      showNotice(I18n.get(I18nKeys.UI_GIT_GRAPH_DETAIL_FAILED, value.error()));
      return;
    }
    hideNotice();

    String text = value.body().isBlank()
        ? I18n.get(I18nKeys.UI_GIT_GRAPH_DETAIL_NO_BODY) : value.body();
    body.setText(text);
    body.setVisible(true);
    body.setManaged(true);

    List<CommitDetail.FileChange> changes = value.files();
    boolean hasFiles = !changes.isEmpty();
    filesTitle.setText(I18n.get(value.truncated() ? I18nKeys.UI_GIT_GRAPH_DETAIL_FILES_MORE
        : I18nKeys.UI_GIT_GRAPH_DETAIL_FILES, changes.size()));
    filesTitle.setVisible(true);
    filesTitle.setManaged(true);
    files.getChildren().clear();
    rowPaths.clear();
    if (hasFiles) {
      for (CommitDetail.FileChange change : changes) {
        int index = rowPaths.size();
        rowPaths.add(change.path());
        files.getChildren().add(fileRow(change, index));
      }
    } else {
      Label empty = new Label(I18n.get(I18nKeys.UI_GIT_GRAPH_DETAIL_NO_FILES));
      empty.getStyleClass().add("fx-graph-detail-empty");
      empty.setWrapText(true);
      files.getChildren().add(empty);
    }
  }

  /**
   * 一个变更文件行：状态字母 + 文件名（右侧 ± 行数），第二行是父目录。
   *
   * <p>两行式与提交列表同一套理由：240–400 宽放不下「状态 + 完整路径 + 计数」一行。</p>
   *
   * @param change 变更
   * @param index  行下标（双击回调按它找路径）
   * @return 行节点
   */
  private Node fileRow(CommitDetail.FileChange change, int index) {
    String status = change.status();
    Label badge = new Label(status);
    badge.getStyleClass().addAll("fx-git-status", "fx-git-status-" + status.toLowerCase(
        java.util.Locale.ROOT));
    badge.setMinWidth(14);
    badge.setAlignment(Pos.CENTER);

    Label name = new Label(change.fileName());
    name.getStyleClass().add("fx-graph-detail-file-name");
    name.setMinWidth(0);
    name.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(name, Priority.ALWAYS);

    // 0 行不进界面：删除行显示「+0」只会让人误以为有新增。
    Label added = new Label(change.binary() || change.additions() <= 0 ? ""
        : "+" + change.additions());
    added.getStyleClass().addAll("fx-graph-detail-count", "fx-graph-detail-added");
    Label removed = new Label(change.binary() || change.deletions() <= 0 ? ""
        : "-" + change.deletions());
    removed.getStyleClass().addAll("fx-graph-detail-count", "fx-graph-detail-removed");

    HBox top = new HBox(6, badge, name, added, removed);
    top.setAlignment(Pos.CENTER_LEFT);
    top.setMinWidth(0);

    VBox row = new VBox(0, top);
    row.getStyleClass().add("fx-graph-detail-file");
    row.setMinWidth(0);
    if (!change.directory().isEmpty()) {
      Label dir = new Label(change.directory());
      dir.getStyleClass().add("fx-graph-detail-dir");
      dir.setMinWidth(0);
      dir.setMaxWidth(Double.MAX_VALUE);
      dir.setPadding(new Insets(0, 0, 0, 20));
      row.getChildren().add(dir);
    }
    String path = change.path();
    Tooltip.install(row, new Tooltip(path + "\n"
        + I18n.get(I18nKeys.UI_GIT_GRAPH_DETAIL_OPEN)));
    row.setOnMouseClicked(event -> {
      if (event.getButton() == javafx.scene.input.MouseButton.PRIMARY
          && event.getClickCount() >= 2) {
        openFile(index);
      }
    });
    return row;
  }

  /**
   * 打开第 index 个变更文件的提交内 diff（双击的等价入口，回归测试也走它）。
   *
   * @param index 行下标；越界忽略
   */
  void openFile(int index) {
    if (index >= 0 && index < rowPaths.size()) {
      onOpenFile.accept(rowPaths.get(index));
    }
  }

  /** 显示提示并收起正文。 */
  private void showNotice(String text) {
    notice.setText(text);
    notice.setVisible(true);
    notice.setManaged(true);
  }

  /** 收起提示。 */
  private void hideNotice() {
    notice.setText("");
    notice.setVisible(false);
    notice.setManaged(false);
  }

  /** 当前 hash 文案（回归用）。 */
  String hashText() {
    return hash.getText();
  }

  /** 当前提交的完整 hash；还没装载时为空串。 */
  String hashValue() {
    return commit == null ? "" : commit.hash();
  }

  /** 当前作者与时间（回归用）。 */
  String metaText() {
    return meta.getText();
  }

  /** 当前提示（回归用）；没有提示时为空串。 */
  String noticeText() {
    return notice.isVisible() ? notice.getText() : "";
  }

  /** 当前正文（回归用）。 */
  String bodyText() {
    return body.isVisible() ? body.getText() : "";
  }

  /** 变更文件标题（回归用）。 */
  String filesTitleText() {
    return filesTitle.isVisible() ? filesTitle.getText() : "";
  }

  /** 已渲染的文件行数（回归用）。 */
  int fileRowCount() {
    return (int) files.getChildren().stream()
        .filter(node -> node.getStyleClass().contains("fx-graph-detail-file")).count();
  }

  /** 第 index 个文件行的子节点（回归用：模拟双击）。 */
  Node fileRowNode(int index) {
    return files.getChildren().get(index);
  }

  /** 滚动容器（回归用）。 */
  FScrollPane detailScroll() {
    return scroll;
  }

  /** 元信息行里的弹性留白。 */
  private static final class FFlexSpacer {

    private FFlexSpacer() {
    }

    /** 建一个可以吞掉剩余宽度的空节点。 */
    static Node create() {
      Region spacer = new Region();
      HBox.setHgrow(spacer, Priority.ALWAYS);
      spacer.setMinWidth(0);
      return spacer;
    }
  }
}
