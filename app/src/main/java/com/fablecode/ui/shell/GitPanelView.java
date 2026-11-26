package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FRows;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.GitChange;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.GitState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 右栏源码管理（原型 {@code .git-*}）：当前分支、同步计数、变更分组与说明。
 *
 * <p>
 * 文件行与左侧文件树同交互：悬停 / 单击选中 / 双击或 Enter 打开只读页签；面板本身不提供 stage、commit
 * 等写操作。
 * </p>
 */
public final class GitPanelView extends VBox {

  /** 分组收起伪类（供样式与测试识别）。 */
  private static final PseudoClass COLLAPSED = PseudoClass.getPseudoClass("collapsed");

  /** 文件行选中伪类（与文件树同名，样式可共用选择器）。 */
  private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");

  /** 提交信息输入框。 */
  private final com.fableui.ui.components.FTextField commitMessage =
      new com.fableui.ui.components.FTextField();

  /** 提交按钮（操作中只禁用它，不禁用整个工作台）。 */
  private final com.fableui.ui.components.FButton commitButton =
      com.fableui.ui.components.FButton.of(I18n.get(I18nKeys.UI_GIT_COMMIT),
          com.fableui.ui.components.FButton.Variant.DEFAULT);

  /** 同步计数（git-top 右侧）。 */
  private final Label sync = new Label();

  /** git-top 里的当前分支。 */
  private final Label topName = new Label();

  /** 变更区。 */
  private final VBox body = new VBox();

  /** 顶部分支摘要（非仓库时隐藏）。 */
  private final Node top = buildTop();

  /** 底部说明（非仓库时隐藏）。 */
  private final Node note = buildNote();

  /** 提交信息 + Commit 按钮（面板内联，不用弹窗 / 遮罩）。 */
  private final Node commitRow = buildCommitRow();

  /** Git 操作失败就地提示（取代模态弹窗 + 遮罩）。 */
  private final Label error = new Label();

  /** 提交回调。 */
  private Consumer<String> onCommit = message -> {
  };

  /**
   * 变更区滚动容器：横向也允许滚动（原型 v2.9 的 `.git-scroll`）。
   * 长路径不再省略，整行可以横拖；底部只读说明留在滚动区外。
   */
  private final com.fableui.ui.components.FScrollPane bodyScroll =
      new com.fableui.ui.components.FScrollPane(body).fitToWidth(false);

  /** 当前快照。 */
  private GitSnapshot snapshot;

  /** 当前可见文件行（按分组顺序；键盘上下与选中同步用）。 */
  private final List<Node> fileRows = new ArrayList<>();

  /** 当前选中文件路径；空串表示没有选中。 */
  private String selectedPath = "";

  /** 双击 / Enter 打开文件回调。 */
  private Consumer<String> onOpen = path -> {
  };

  /**
   * 构造。
   */
  public GitPanelView() {
    getStyleClass().add("fx-git-panel");
    error.getStyleClass().add("fx-git-error");
    error.setWrapText(true);
    error.setVisible(false);
    error.setManaged(false);
    VBox.setVgrow(bodyScroll, Priority.ALWAYS);
    // 内容比视口窄时行仍撑满视口（分组标题的悬停底色要满宽）
    body.minWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
        () -> bodyScroll.getViewportBounds().getWidth(), bodyScroll.viewportBoundsProperty()));
    getChildren().addAll(top, bodyScroll, commitRow, error, note);
  }

  /**
   * 提交信息输入行：输入框占满可用宽度，Commit 按钮固定宽度；不弹窗、不加遮罩。
   */
  private Node buildCommitRow() {
    commitMessage.getStyleClass().add("f-text-field");
    commitMessage.setPromptText(I18n.get(I18nKeys.UI_GIT_COMMIT_MESSAGE));
    commitButton.setOnAction(event -> {
      String text = commitMessage.getText();
      if (text == null || text.isBlank()) {
        showSyncError(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_MESSAGE));
        return;
      }
      onCommit.accept(text);
    });
    FFlex.setGrow(commitMessage, 1);
    FFlex row = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    row.add(commitMessage, commitButton);
    row.getStyleClass().add("fx-git-commit-row");
    return row;
  }

  /**
   * 顶部分支摘要（原型 {@code .git-top}）。
   */
  private Node buildTop() {
    topName.setId("gitTopName");
    topName.getStyleClass().add("fx-git-top-name");
    FFlex.setGrow(topName, 1);
    // 原型 .git-top .sync：等宽 11px、text-3；不挂样式类会落到 Label 默认深色
    sync.getStyleClass().add("fx-git-sync");
    FFlex top = FFlex.row().gap(7).align(FFlex.Align.CENTER);
    top.add(LucideIcon.create(LucideIcon.Glyph.GIT, 15, "fx-git-top-icon"), topName, sync);
    top.getStyleClass().add("fx-git-top");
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
    fileRows.clear();
    // 原型 §8.1：非仓库只留居中的状态卡片，分支摘要与只读说明都不出现。
    boolean noRepo = value.state() == GitState.NO_REPO;
    top.setVisible(!noRepo);
    top.setManaged(!noRepo);
    note.setVisible(!noRepo);
    note.setManaged(!noRepo);
    commitRow.setVisible(!noRepo);
    commitRow.setManaged(!noRepo);
    if (noRepo) {
      showSyncError("");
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
    // 刷新后按路径恢复选中；文件已被移出变更集时自然清空。
    applySelection();
  }

  /**
   * 干净 / 非仓库状态说明（原型 {@code .git-state}）。
   */
  private Node gitState(String title, String text) {
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-git-state-title");
    titleLabel.setMaxWidth(Double.MAX_VALUE);
    titleLabel.setAlignment(Pos.CENTER);
    Label bodyLabel = new Label(text);
    bodyLabel.getStyleClass().add("fx-git-state-body");
    bodyLabel.setWrapText(true);
    bodyLabel.setMaxWidth(Double.MAX_VALUE);
    bodyLabel.setAlignment(Pos.CENTER);
    VBox box = new VBox(3, titleLabel, bodyLabel);
    box.getStyleClass().add("fx-git-state");
    box.setAlignment(Pos.CENTER);
    box.setMaxWidth(Double.MAX_VALUE);
    VBox.setMargin(box, new javafx.geometry.Insets(12));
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
    Node chevron = LucideIcon.create(LucideIcon.Glyph.CHEVRON_DOWN, 13, "fx-git-group-chevron");
    FFlex head = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    head.add(chevron, titleLabel, count, FFlex.spacer());
    head.getStyleClass().add("fx-git-group-head");

    VBox files = new VBox();
    for (GitChange change : changes) {
      files.getChildren().add(fileRow(change, kind));
    }
    files.getStyleClass().add("fx-git-group-files");
    // 分组标题可折叠：箭头跟着开合旋转，收起时指向右（原型 .tw 的 -90°）。
    FRows.install(head);
    head.setOnMouseClicked(event -> {
      boolean visible = !files.isVisible();
      files.setVisible(visible);
      files.setManaged(visible);
      chevron.setRotate(visible ? 0 : -90);
      head.pseudoClassStateChanged(COLLAPSED, !visible);
    });

    VBox group = new VBox(head, files);
    group.getStyleClass().add("fx-git-group");
    body.getChildren().add(group);
  }

  /**
   * 一个变更文件行（原型 {@code .git-file}）。
   */
  private Node fileRow(GitChange change, String kind) {
    String statusKey = change.status().toLowerCase(java.util.Locale.ROOT);
    Label status = new Label(change.status());
    status.getStyleClass().addAll("fx-git-status", "fx-git-status-" + statusKey);
    Label name = new Label(change.fileName());
    name.getStyleClass().add("fx-git-file-name");
    // 横向滚动模式下不省略：宽度取自身内容，行因此可以撑出视口
    name.setMinWidth(Region.USE_PREF_SIZE);
    Label dir = new Label(change.directory());
    dir.getStyleClass().add("fx-git-file-dir");
    dir.setMinWidth(Region.USE_PREF_SIZE);

    // 文件名紧跟目录（原型 .fn + .dir 相邻），末尾留白由 spacer 吸收，不再把目录推到右侧。
    FFlex row = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    row.add(status, name, dir, FFlex.spacer());
    row.getStyleClass().addAll("fx-git-file", "fx-git-file-" + statusKey);
    row.setUserData(change.path());
    row.setFocusTraversable(true);

    // 与左侧文件树一致：单击选中（hover / selected 底色由 panels.css 给），双击 / Enter 打开。
    row.setOnMouseClicked(event -> {
      if (event.getButton() != MouseButton.PRIMARY) {
        return;
      }
      row.requestFocus();
      select(change.path());
      if (event.getClickCount() == 2) {
        onOpen.accept(change.path());
      }
    });
    row.focusedProperty().addListener((obs, wasFocused, focused) -> {
      if (focused) {
        select(change.path());
      }
    });
    row.setOnKeyPressed(event -> {
      if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
        select(change.path());
        onOpen.accept(change.path());
        event.consume();
      } else if (event.getCode() == KeyCode.UP || event.getCode() == KeyCode.DOWN) {
        int index = fileRows.indexOf(row);
        int next = index + (event.getCode() == KeyCode.DOWN ? 1 : -1);
        if (index >= 0 && next >= 0 && next < fileRows.size()) {
          fileRows.get(next).requestFocus();
        }
        event.consume();
      }
    });
    fileRows.add(row);
    return row;
  }

  /**
   * 选中指定路径（找不到时清空选中）。
   *
   * @param path 相对路径
   */
  public void select(String path) {
    selectedPath = path == null ? "" : path;
    applySelection();
  }

  /**
   * 把选中态同步到所有文件行。
   */
  private void applySelection() {
    for (Node row : fileRows) {
      Object path = row.getUserData();
      row.pseudoClassStateChanged(SELECTED, path != null && path.equals(selectedPath));
    }
  }

  /**
   * 注册双击 / Enter 打开文件动作。
   *
   * @param handler 回调
   */
  public void setOnOpen(Consumer<String> handler) {
    onOpen = handler == null ? path -> {
    } : handler;
  }

  /**
   * 注册提交回调（在 FX 线程触发，参数为输入框中的提交信息）。
   *
   * @param handler 回调
   */
  public void setOnCommit(Consumer<String> handler) {
    onCommit = handler == null ? message -> {
    } : handler;
  }

  /** 当前提交信息。 */
  public String commitMessage() {
    return commitMessage.getText() == null ? "" : commitMessage.getText();
  }

  /** 提交成功后清空输入框。 */
  public void clearCommitMessage() {
    commitMessage.clear();
  }

  /** Git 操作期间只禁用提交按钮，不禁用整个工作台（无遮罩）。 */
  public void setBusy(boolean busy) {
    commitButton.setDisable(busy);
  }

  /**
   * 就地显示 Git 操作错误；空文案收起提示行，不弹窗、不加 dim。
   *
   * @param message 已翻译的错误文案
   */
  public void showSyncError(String message) {
    error.setText(message == null ? "" : message);
    boolean visible = !error.getText().isBlank();
    error.setVisible(visible);
    error.setManaged(visible);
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
