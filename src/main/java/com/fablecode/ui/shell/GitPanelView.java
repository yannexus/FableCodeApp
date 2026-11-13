package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FRows;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.GitChange;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.GitState;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 右栏源码管理（原型 {@code .git-*}）：当前分支、同步计数、只读变更分组与说明。
 */
public final class GitPanelView extends VBox {

  /** 同步计数（git-top 右侧）。 */
  private final Label sync = new Label();

  /** git-top 里的当前分支。 */
  private final Label topName = new Label();

  /** 变更区。 */
  private final VBox body = new VBox();

  /**
   * 变更区滚动容器：横向也允许滚动（原型 v2.9 的 `.git-scroll`）。
   * 长路径不再省略，整行可以横拖；底部只读说明留在滚动区外。
   */
  private final com.fablecode.ui.components.FScrollPane bodyScroll =
      new com.fablecode.ui.components.FScrollPane(body).fitToWidth(false);

  /** 当前快照。 */
  private GitSnapshot snapshot;

  /**
   * 构造。
   */
  public GitPanelView() {
    getStyleClass().add("fx-git-panel");
    VBox.setVgrow(bodyScroll, Priority.ALWAYS);
    // 内容比视口窄时行仍撑满视口（分组标题的悬停底色要满宽）
    body.minWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
        () -> bodyScroll.getViewportBounds().getWidth(), bodyScroll.viewportBoundsProperty()));
    getChildren().addAll(buildTop(), bodyScroll, buildNote());
  }

  /**
   * 顶部分支摘要（原型 {@code .git-top}）。
   */
  private Node buildTop() {
    topName.setId("gitTopName");
    topName.getStyleClass().add("fx-git-top-name");
    HBox.setHgrow(topName, Priority.ALWAYS);
    // 原型 .git-top .sync：等宽 11px、text-3；不挂样式类会落到 Label 默认深色
    sync.getStyleClass().add("fx-git-sync");
    HBox top = new HBox(7,
        LucideIcon.create(LucideIcon.Glyph.GIT, 15, "fx-git-top-icon"),
        topName,
        sync);
    top.getStyleClass().add("fx-git-top");
    top.setAlignment(Pos.CENTER_LEFT);
    return top;
  }

  /**
   * 底部只读说明（原型 {@code .git-note}）。
   */
  private Node buildNote() {
    Label note = new Label(I18n.get(I18nKeys.UI_GIT_READONLY_NOTE));
    note.getStyleClass().add("fx-git-note");
    note.setWrapText(true);
    return note;
  }


  /**
   * 设置快照。
   *
   * @param value 快照
   */
  public void setSnapshot(GitSnapshot value) {
    snapshot = value;
    String branch = value.branch().isBlank() ? I18n.get(I18nKeys.GIT_NO_REPO) : value.branch();
    topName.setText(branch);
    sync.setText(I18n.get(I18nKeys.UI_GIT_SYNC, value.behind(), value.ahead()));

    body.getChildren().clear();
    if (value.state() == GitState.NO_REPO) {
      body.getChildren().add(gitState(I18n.get(I18nKeys.GIT_NO_REPO),
          I18n.get(I18nKeys.UI_GIT_NOREPO_BODY)));
      return;
    }
    if (value.state() == GitState.CLEAN) {
      body.getChildren().add(gitState(I18n.get(I18nKeys.UI_GIT_NO_CHANGES),
          I18n.get(I18nKeys.UI_GIT_NO_CHANGES_BODY)));
      return;
    }
    addGroup(I18n.get(I18nKeys.UI_GIT_GROUP_STAGED), value.staged(), "staged");
    addGroup(I18n.get(I18nKeys.UI_GIT_GROUP_UNSTAGED), value.unstaged(), "unstaged");
    addGroup(I18n.get(I18nKeys.UI_GIT_GROUP_UNTRACKED), value.untracked(), "untracked");
  }

  /**
   * 干净 / 非仓库状态说明（原型 {@code .git-state}）。
   */
  private Node gitState(String title, String text) {
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-git-state-title");
    Label bodyLabel = new Label(text);
    bodyLabel.getStyleClass().add("fx-git-state-body");
    bodyLabel.setWrapText(true);
    VBox box = new VBox(3, titleLabel, bodyLabel);
    box.getStyleClass().add("fx-git-state");
    return box;
  }

  /**
   * 一个变更分组。
   */
  private void addGroup(String title, List<GitChange> changes, String kind) {
    if (changes.isEmpty()) {
      return;
    }
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-git-group-title");
    Label count = new Label(String.valueOf(changes.size()));
    count.getStyleClass().add("fx-git-group-count");
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    HBox head = new HBox(6,
        LucideIcon.create(LucideIcon.Glyph.CHEVRON_DOWN, 13, "fx-git-group-chevron"),
        titleLabel, count, spacer);
    head.getStyleClass().add("fx-git-group-head");
    head.setAlignment(Pos.CENTER_LEFT);

    VBox files = new VBox();
    for (GitChange change : changes) {
      files.getChildren().add(fileRow(change, kind));
    }
    files.getStyleClass().add("fx-git-group-files");
    // 分组标题可折叠：补按下态
    FRows.install(head);
    head.setOnMouseClicked(event -> {
      boolean visible = !files.isVisible();
      files.setVisible(visible);
      files.setManaged(visible);
    });

    VBox group = new VBox(head, files);
    group.getStyleClass().add("fx-git-group");
    body.getChildren().add(group);
  }

  /**
   * 一个变更文件行（原型 {@code .git-file}）。
   */
  private Node fileRow(GitChange change, String kind) {
    Label status = new Label(change.status());
    status.getStyleClass().addAll("fx-git-status", "fx-git-status-" + change.status().toLowerCase(
        java.util.Locale.ROOT));
    Label name = new Label(change.fileName());
    name.getStyleClass().add("fx-git-file-name");
    // 横向滚动模式下不省略：宽度取自身内容，行因此可以撑出视口
    name.setMinWidth(Region.USE_PREF_SIZE);
    name.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(name, Priority.ALWAYS);
    Label dir = new Label(change.directory());
    dir.getStyleClass().add("fx-git-file-dir");
    dir.setMinWidth(Region.USE_PREF_SIZE);

    HBox row = new HBox(8, status, name, dir);
    row.getStyleClass().add("fx-git-file");
    row.setAlignment(Pos.CENTER_LEFT);
    row.setUserData(change.path());
    return row;
  }

  /**
   * 当前快照。
   *
   * @return 快照
   */
  public GitSnapshot snapshot() {
    return snapshot;
  }

  /**
   * 变更文件总数。
   *
   * @return 数量
   */
  public int changeCount() {
    if (snapshot == null) {
      return 0;
    }
    return snapshot.staged().size() + snapshot.unstaged().size() + snapshot.untracked().size();
  }
}
