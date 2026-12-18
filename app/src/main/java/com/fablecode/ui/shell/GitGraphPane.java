package com.fablecode.ui.shell;

import com.fablecode.git.CommitDetail;
import com.fablecode.git.CommitGraph;
import com.fablecode.git.GitHistory;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 提交图面板：泳道图 + 提交列表，挂在右侧活动栏的独立面板里；选中一条提交后进入详情视图。
 *
 * <p>本类只管把 {@link GitHistory.Snapshot} / {@link CommitDetail} 翻译成界面状态（加载 /
 * 空仓库 / 非仓库 / 失败 / 正常），读盘由 {@code Workbench} 在后台线程完成。面板头部
 * （状态文案与刷新按钮）由 {@code FSidePanel} 承载：{@link #summary()} 交给头部左侧，
 * 刷新按钮由调用方加进工具组。</p>
 *
 * <p>两态而不是分栏：右栏只有 240–400 宽，上下分栏会把两块都压到看不清，所以详情整块替换
 * 列表，Esc / 返回按钮回到列表并保持原来的选中行。</p>
 */
public final class GitGraphPane extends VBox {

  /** 头部状态：提交数 / 加载中 / 当前提交短 hash。 */
  private final Label summary = new Label();

  /** 头部左侧容器：返回箭头 + 状态文案（详情态才显示箭头）。 */
  private final HBox leading = new HBox(6);

  /** 详情态的返回按钮；列表态隐藏。 */
  private final FButton back = FButton.iconOnly(backIcon()).boxSize(24)
      .tooltip(I18n.get(I18nKeys.UI_GIT_GRAPH_DETAIL_BACK));

  /** 详情态的复制完整 hash；列表态隐藏。 */
  private final FButton copy = FButton.iconOnly(
      LucideIcon.create(LucideIcon.Glyph.COPY, 12, "fx-graph-detail-icon"))
      .boxSize(24).tooltip(I18n.get(I18nKeys.UI_GIT_GRAPH_COPY_HASH));

  /** 空 / 加载 / 非仓库 / 失败提示。 */
  private final Label notice = new Label();

  /** 提交列表滚动容器。 */
  private final FScrollPane scroll;

  /** 列表本体。 */
  private final GraphLinesView lines;

  /** 列表态容器（提示 + 列表）。 */
  private final VBox listBox;

  /** 详情态容器。 */
  private final CommitDetailView detail;

  /** 当前布局结果（激活行 → 提交用）。 */
  private List<CommitGraph.Row> rows = List.of();

  /** 列表态头部文案；从详情返回时原样恢复。 */
  private String listStatus = "";

  /** 进入详情前的选中行；返回时恢复。 */
  private int returnIndex = -1;

  /** 激活一条提交（双击 / Enter）的回调。 */
  private Consumer<GitHistory.Commit> onActivate = commit -> { };

  /** 在提交行右键菜单请求创建 tag 的回调。 */
  private Consumer<GitHistory.Commit> onRequestCreateTag = commit -> { };

  /** 请求 Cherry-pick 提交（可能多个，旧→新）的回调。 */
  private Consumer<List<GitHistory.Commit>> onCherryPick = commits -> { };

  /** 请求 Revert 提交的回调。 */
  private Consumer<GitHistory.Commit> onRevert = commit -> { };

  /** 请求 Reset 当前分支到提交的回调。 */
  private Consumer<GitHistory.Commit> onRequestReset = commit -> { };

  /** 请求从提交创建本地分支的回调。 */
  private Consumer<GitHistory.Commit> onCreateBranchAt = commit -> { };

  /** 请求检出提交（detached HEAD）的回调。 */
  private Consumer<GitHistory.Commit> onCheckoutCommit = commit -> { };

  /** 按路径过滤历史时通知应用层重读（空串表示清除）。 */
  private Consumer<String> onPathFilter = path -> { };

  /** 搜索框：按主题 / 作者 / hash 过滤当前已加载提交。 */
  private final com.fableui.ui.components.FTextField searchField =
      new com.fableui.ui.components.FTextField();

  /** 路径过滤框：回车后由应用层重读 {@code git log -- <path>}。 */
  private final com.fableui.ui.components.FTextField pathField =
      new com.fableui.ui.components.FTextField();

  /** 清除搜索与路径过滤（图标按钮，避免窄面板下文字按钮挤压输入框）。 */
  private final FButton clearFilterButton = FButton.iconOnly(
      LucideIcon.create(LucideIcon.Glyph.BRUSH_CLEANING, 12, "fx-graph-filter-clear-icon"))
      .boxSize(24).tooltip(I18n.get(I18nKeys.UI_GIT_GRAPH_FILTER_CLEAR));

  /** 最近一次完整历史快照（搜索过滤基于它重算）。 */
  private GitHistory.Snapshot baseSnapshot = GitHistory.Snapshot.empty();

  /** 当前已生效的路径过滤。 */
  private String activePathFilter = "";

  /** 头部筛选入口按钮：展开浮动筛选面板，避免常驻占用列表空间。 */
  private final FButton filterTool = FButton.iconOnly(
      LucideIcon.create(LucideIcon.Glyph.FILTER, 16, "fx-tool-icon"))
      .boxSize(24).tooltip(I18n.get(I18nKeys.UI_GIT_GRAPH_FILTER_TOOL));

  /** 浮动筛选面板（搜索 + 路径过滤）。 */
  private final FPopover filterPopover = new FPopover().group("git-graph-filter").width(300);

  /** 浮动筛选面板内容。 */
  private final VBox filterPanel = new VBox(8);

  /** 详情里双击变更文件的回调（参数是仓库内相对路径）。 */
  private Consumer<String> onOpenFile = path -> { };

  /** 构造。 */
  public GitGraphPane() {
    getStyleClass().add("fx-graph-pane");

    summary.getStyleClass().add("fx-graph-status");
    summary.setMinWidth(0);
    summary.setMaxWidth(Double.MAX_VALUE);

    back.getStyleClass().add("fx-graph-detail-back");
    back.setOnAction(event -> returnToList());
    copy.setOnAction(event -> copyHash());

    leading.setAlignment(Pos.CENTER_LEFT);
    leading.setMinWidth(0);
    HBox.setHgrow(summary, Priority.ALWAYS);
    leading.getChildren().addAll(back, summary);
    setDetailMode(false);

    notice.getStyleClass().add("fx-graph-notice");
    notice.setWrapText(true);
    notice.setVisible(false);
    notice.setManaged(false);

    // 列表不做横滚：时间列钉在行右侧，横滚会让主题从它底下穿过；超宽主题走省略号。
    scroll = FScrollPane.of(null).fitToWidth(true).verticalOnly();
    scroll.getStyleClass().add("fx-graph-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);
    lines = new GraphLinesView(scroll);
    scroll.setContent(lines);

    searchField.setPromptText(I18n.get(I18nKeys.UI_GIT_GRAPH_SEARCH_PROMPT));
    pathField.setPromptText(I18n.get(I18nKeys.UI_GIT_GRAPH_PATH_PROMPT));
    searchField.setMaxWidth(Double.MAX_VALUE);
    pathField.setMaxWidth(Double.MAX_VALUE);
    searchField.setMinWidth(0);
    pathField.setMinWidth(0);
    HBox.setHgrow(searchField, Priority.ALWAYS);
    HBox.setHgrow(pathField, Priority.ALWAYS);
    filterTool.getStyleClass().add("fx-graph-filter-tool");
    HBox searchRow = new HBox(6,
        LucideIcon.create(LucideIcon.Glyph.SEARCH, 14, "fx-graph-filter-search-icon"),
        searchField);
    searchRow.setAlignment(Pos.CENTER_LEFT);
    clearFilterButton.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
    HBox pathRow = new HBox(6, pathField, clearFilterButton);
    pathRow.setAlignment(Pos.CENTER_LEFT);
    filterPanel.getStyleClass().add("fx-graph-filter-panel");
    filterPanel.getChildren().addAll(searchRow, pathRow);
    filterPopover.content(filterPanel);
    filterPopover.attach(filterTool, FPopover.Placement.BELOW);
    searchField.textProperty().addListener((obs, old, value) -> applySearchFilter());
    pathField.setOnAction(event -> applyPathFilter());
    clearFilterButton.setOnAction(event -> clearFilters());

    listBox = new VBox(notice, scroll);
    listBox.getStyleClass().add("fx-graph-list");
    VBox.setVgrow(listBox, Priority.ALWAYS);

    detail = new CommitDetailView();
    detail.setVisible(false);
    detail.setManaged(false);
    VBox.setVgrow(detail, Priority.ALWAYS);
    detail.setOnOpenFile(path -> onOpenFile.accept(path));

    lines.setOnActivate(index -> {
      if (index >= 0 && index < rows.size()) {
        returnIndex = index;
        onActivate.accept(rows.get(index).commit());
      }
    });
    lines.setOnRequestCreateTag(commit -> onRequestCreateTag.accept(commit));
    lines.setOnCherryPick(commits -> onCherryPick.accept(commits));
    lines.setOnRevert(commit -> onRevert.accept(commit));
    lines.setOnRequestReset(commit -> onRequestReset.accept(commit));
    lines.setOnCreateBranchAt(commit -> onCreateBranchAt.accept(commit));
    lines.setOnCheckoutCommit(commit -> onCheckoutCommit.accept(commit));

    getChildren().addAll(listBox, detail);

    // 详情态里 Esc 回到列表：焦点落在详情内部的滚动容器上，事件会冒泡到这里。
    addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
      if (event.getCode() == KeyCode.ESCAPE && detail.isVisible()) {
        returnToList();
        event.consume();
      }
    });
  }

  /**
   * 头部左侧节点（返回箭头 + 状态文案），由 {@code Workbench} 提升到右栏 head。
   *
   * <p>返回与复制放在面板头部而不是详情正文里：否则短 hash 会在头部与详情第一行各出现一次。</p>
   *
   * @return 头部左侧容器
   */
  public HBox headerLeading() {
    return leading;
  }

  /**
   * 头部工具组里的复制按钮（详情态才显示），由 {@code Workbench} 和刷新按钮一起放进 tools。
   *
   * @return 复制按钮
   */
  public FButton copyTool() {
    return copy;
  }

  /** 列表态头部工具组里的筛选入口（详情态隐藏）。 */
  public FButton filterTool() {
    return filterTool;
  }

  /** 浮动筛选面板（回归用）。 */
  FPopover filterPopover() {
    return filterPopover;
  }

  /** 头部左侧的返回按钮（回归用）。 */
  FButton backButton() {
    return back;
  }

  /** 复制当前提交的完整 hash；列表态没有目标，直接忽略。 */
  void copyHash() {
    String hash = currentHash();
    if (!hash.isEmpty()) {
      FileActions.copy(hash);
    }
  }

  /**
   * 设置激活回调。
   *
   * @param value 回调（参数是被双击 / Enter 的提交）
   */
  public void setOnActivate(Consumer<GitHistory.Commit> value) {
    onActivate = value == null ? commit -> { } : value;
  }

  /**
   * 设置「在提交行右键创建 tag」的回调。
   *
   * @param value 回调（参数是被右键的提交）
   */
  public void setOnRequestCreateTag(Consumer<GitHistory.Commit> value) {
    onRequestCreateTag = value == null ? commit -> { } : value;
  }

  /** 设置提交行右键菜单 Cherry-pick 的回调。 */
  public void setOnCherryPick(Consumer<List<GitHistory.Commit>> value) {
    onCherryPick = value == null ? commits -> { } : value;
  }

  /** 设置提交行右键菜单 Revert 的回调。 */
  public void setOnRevert(Consumer<GitHistory.Commit> value) {
    onRevert = value == null ? commit -> { } : value;
  }

  /** 设置提交行右键菜单 Reset 的回调。 */
  public void setOnRequestReset(Consumer<GitHistory.Commit> value) {
    onRequestReset = value == null ? commit -> { } : value;
  }

  /** 设置提交行右键「从此提交创建分支」回调。 */
  public void setOnCreateBranchAt(Consumer<GitHistory.Commit> value) {
    onCreateBranchAt = value == null ? commit -> { } : value;
  }

  /** 设置提交行右键「检出此提交」回调。 */
  public void setOnCheckoutCommit(Consumer<GitHistory.Commit> value) {
    onCheckoutCommit = value == null ? commit -> { } : value;
  }

  /** 设置路径过滤回调（参数为空串表示清除过滤）。 */
  public void setOnPathFilter(Consumer<String> value) {
    onPathFilter = value == null ? path -> { } : value;
  }

  /** 当前生效的路径过滤（回归用）。 */
  String activePathFilter() {
    return activePathFilter;
  }

  /** 设置搜索文本（回归用）。 */
  void setSearchQuery(String query) {
    searchField.setText(query == null ? "" : query);
  }

  /** 提交路径过滤文本（回归用，模拟回车）。 */
  void submitPathFilter(String path) {
    pathField.setText(path == null ? "" : path);
    applyPathFilter();
  }

  /** 应用路径过滤并通知应用层重读。 */
  private void applyPathFilter() {
    String path = pathField.getText() == null ? "" : pathField.getText().strip();
    if (path.equals(activePathFilter)) {
      return;
    }
    activePathFilter = path;
    updateFilterIndicator();
    onPathFilter.accept(path);
  }

  /** 清除搜索框与路径过滤。 */
  private void clearFilters() {
    searchField.setText("");
    pathField.setText("");
    updateFilterIndicator();
    if (!activePathFilter.isEmpty()) {
      activePathFilter = "";
      onPathFilter.accept("");
    } else {
      applySearchFilter();
    }
  }

  /** 搜索框变化：按当前完整快照重新过滤并布局。 */
  private void applySearchFilter() {
    updateFilterIndicator();
    if (baseSnapshot.state() == GitHistory.State.NO_REPO) {
      return;
    }
    String query = searchField.getText() == null ? "" : searchField.getText().strip();
    if (query.isEmpty()) {
      renderSnapshot(baseSnapshot, true);
      return;
    }
    String needle = query.toLowerCase(java.util.Locale.ROOT);
    List<GitHistory.Commit> matches = baseSnapshot.commits().stream()
        .filter(commit -> commit.subject().toLowerCase(java.util.Locale.ROOT).contains(needle)
            || commit.author().toLowerCase(java.util.Locale.ROOT).contains(needle)
            || commit.hash().toLowerCase(java.util.Locale.ROOT).startsWith(needle)
            || commit.shortHash().toLowerCase(java.util.Locale.ROOT).startsWith(needle))
        .toList();
    renderSnapshot(new GitHistory.Snapshot(baseSnapshot.state(), matches,
        baseSnapshot.truncated(), baseSnapshot.error()), true);
  }

  /**
   * 设置「详情里双击文件」的回调。
   *
   * @param value 回调（参数是仓库内相对路径，提交 hash 用 {@link #currentHash()} 取）
   */
  public void setOnOpenFile(Consumer<String> value) {
    onOpenFile = value == null ? path -> { } : value;
  }

  /** 进入加载态：保留列表内容，只在顶部提示，避免每次刷新都闪一下空态。 */
  public void setLoading() {
    summary.setText(I18n.get(I18nKeys.UI_GIT_GRAPH_LOADING));
  }

  /**
   * 装载一次历史结果。
   *
   * <p>刷新一律回到列表：新数据里行号已经指向另一条提交，留在详情里会显示「旧提交」，
   * 与头部状态也说不通。</p>
   *
   * @param snapshot 快照；{@code null} 按空仓库处理
   */
  public void setHistory(GitHistory.Snapshot snapshot) {
    setHistory(snapshot, false);
  }

  /**
   * 装载一次历史结果，可选是否保住当前选中的提交。
   *
   * <p>5 秒轮询走 {@code keepSelection = true}：仓库没有新提交时列表内容一模一样，重建一次
   * 会把选中行与滚动位置都推到顶部；有新提交时也要用户看着的那条继续高亮，而不是跳到第一行。
   * 选中的提交在刷新后消失（force push / rebase 之后）才退回第一行。</p>
   *
   * @param snapshot      快照；{@code null} 按空仓库处理
   * @param keepSelection 是否按 hash 找回原来的选中行
   */
  public void setHistory(GitHistory.Snapshot snapshot, boolean keepSelection) {
    baseSnapshot = snapshot == null ? GitHistory.Snapshot.empty() : snapshot;
    renderSnapshot(baseSnapshot, keepSelection);
  }

  /** 把快照布局并刷新到列表（已应用搜索过滤）。 */
  private void renderSnapshot(GitHistory.Snapshot value, boolean keepSelection) {
    String selectedHash = keepSelection ? selectedHash() : "";
    showList();
    if (value.state() == GitHistory.State.NO_REPO) {
      showNotice(I18n.get(I18nKeys.UI_GIT_GRAPH_NO_REPO), "", false);
      rows = List.of();
      return;
    }
    if (value.state() == GitHistory.State.ERROR) {
      // 刷新失败时保留上一份图，只在顶部说明读到的是旧数据；首次就失败才收起列表。
      showNotice(I18n.get(I18nKeys.UI_GIT_GRAPH_FAILED, value.error()), "",
          lines.totalRowCount() > 0);
      return;
    }
    if (value.commits().isEmpty()) {
      String query = searchField.getText() == null ? "" : searchField.getText().strip();
      boolean filtered = !query.isEmpty() || !activePathFilter.isEmpty();
      showNotice(I18n.get(filtered ? I18nKeys.UI_GIT_GRAPH_FILTER_EMPTY
          : I18nKeys.UI_GIT_GRAPH_EMPTY), "", false);
      rows = List.of();
      return;
    }
    hideNotice();
    applyStatus(I18n.get(value.truncated() ? I18nKeys.UI_GIT_GRAPH_COUNT_MORE
        : I18nKeys.UI_GIT_GRAPH_COUNT, value.commits().size()));
    List<CommitGraph.Row> layout = CommitGraph.layout(value.commits());
    rows = layout;
    lines.setRows(layout);
    int target = selectedHash.isEmpty() ? -1 : indexOf(layout, selectedHash);
    lines.select(target >= 0 ? target : (layout.isEmpty() ? -1 : 0));
    if (target >= 0) {
      lines.scrollTo(target);
    } else {
      // 手动刷新（切分支 / 合并 / 点刷新）或原选中提交已消失（rebase / force push）时回到顶部：
      // 新提交和 HEAD 标记都在最上面，不能因为之前滚到了下面而看起来像「操作没生效」。
      lines.scrollTo(0);
    }
  }

  /**
   * 当前选中行的提交 hash（静默刷新用它找回选中行；回归断言也用）。
   *
   * @return hash；没有选中或越界时为空串
   */
  String selectedHash() {
    int index = lines.selectedIndex();
    return index >= 0 && index < rows.size() ? rows.get(index).commit().hash() : "";
  }

  /**
   * 在布局结果里按 hash 找行号。
   *
   * @param layout 布局结果
   * @param hash   提交 hash
   * @return 行号；找不到返回 -1
   */
  private static int indexOf(List<CommitGraph.Row> layout, String hash) {
    for (int index = 0; index < layout.size(); index++) {
      if (layout.get(index).commit().hash().equals(hash)) {
        return index;
      }
    }
    return -1;
  }

  /**
   * 切到详情视图并进入加载态（头部立刻可见，正文与文件随后填）。
   *
   * @param commit 选中的提交
   */
  public void showDetailLoading(GitHistory.Commit commit) {
    if (commit == null) {
      return;
    }
    detail.setLoading(commit);
    listBox.setVisible(false);
    listBox.setManaged(false);
    detail.setVisible(true);
    detail.setManaged(true);
    setDetailMode(true);
    summary.setText(commit.shortHash());
  }

  /**
   * 填入当前提交的详情。
   *
   * @param detail 详情
   */
  public void setDetail(CommitDetail detail) {
    this.detail.setDetail(detail);
  }

  /** 详情视图是否在显示（回归用）。 */
  boolean detailVisible() {
    return detail.isVisible();
  }

  /** 列表态容器是否在显示（回归用）。 */
  boolean listVisible() {
    return listBox.isVisible();
  }

  /** 当前详情视图（回归用）。 */
  CommitDetailView detailView() {
    return detail;
  }

  /**
   * 当前详情对应的提交 hash；列表态为空串。
   *
   * @return 完整 hash
   */
  public String currentHash() {
    return detail.isVisible() ? detail.hashValue() : "";
  }

  /** 从详情回到列表，恢复原来的选中行与头部文案。 */
  void returnToList() {
    if (!detail.isVisible()) {
      return;
    }
    showList();
    summary.setText(listStatus);
    int target = returnIndex >= 0 && returnIndex < lines.totalRowCount()
        ? returnIndex : lines.selectedIndex();
    lines.select(target);
    lines.scrollTo(target);
    lines.requestFocus();
  }

  /** 收起详情、露出列表容器。 */
  private void showList() {
    detail.setVisible(false);
    detail.setManaged(false);
    listBox.setVisible(true);
    listBox.setManaged(true);
    setDetailMode(false);
  }

  /**
   * 详情态才显示返回与复制：列表态这两个动作没有目标。
   *
   * @param value 是否详情态
   */
  private void setDetailMode(boolean value) {
    if (value) {
      filterPopover.hide();
    }
    for (Node node : List.of(back, copy, filterTool)) {
      boolean visible = node == filterTool ? !value : value;
      node.setVisible(visible);
      node.setManaged(visible);
    }
  }

  /** 搜索或路径过滤生效时高亮头部筛选按钮，收起浮层后也能看出列表处于过滤状态。 */
  private void updateFilterIndicator() {
    String query = searchField.getText() == null ? "" : searchField.getText().strip();
    boolean active = !query.isEmpty() || !activePathFilter.isEmpty();
    if (active) {
      if (!filterTool.getStyleClass().contains("filter-active")) {
        filterTool.getStyleClass().add("filter-active");
      }
    } else {
      filterTool.getStyleClass().remove("filter-active");
    }
  }

  /** 向左的箭头：图标集里没有 ARROW_LEFT，折一个向右的尖角。 */
  private static Node backIcon() {
    Node icon = LucideIcon.create(LucideIcon.Glyph.CHEVRON_RIGHT, 14, "fx-graph-detail-icon");
    icon.setRotate(180);
    return icon;
  }

  /** 写头部状态：详情往返时用它记住列表态文案。 */
  private void applyStatus(String text) {
    listStatus = text;
    summary.setText(text);
  }

  /**
   * 显示提示。
   *
   * @param text       提示文案
   * @param statusText 头部状态文案；空串表示清空
   * @param keepRows   是否保留已加载的列表（刷新失败时保留旧图）
   */
  private void showNotice(String text, String statusText, boolean keepRows) {
    applyStatus(statusText);
    notice.setText(text);
    notice.setVisible(true);
    notice.setManaged(true);
    if (!keepRows) {
      lines.setRows(List.of());
      rows = List.of();
    }
    scroll.setVisible(keepRows);
    scroll.setManaged(keepRows);
  }

  /** 收起提示、露出列表。 */
  private void hideNotice() {
    notice.setText("");
    notice.setVisible(false);
    notice.setManaged(false);
    scroll.setVisible(true);
    scroll.setManaged(true);
  }

  /** 当前提示文案（回归用）；没有提示时为空串。 */
  String noticeText() {
    return notice.isVisible() ? notice.getText() : "";
  }

  /** 头部状态文案（回归用）。 */
  String statusText() {
    return summary.getText();
  }

  /** 当前提交行数（回归用）。 */
  int rowCount() {
    return lines.totalRowCount();
  }

  /** 已物化的行数（回归用）。 */
  int renderedRowCount() {
    return lines.renderedRowCount();
  }

  /** 选中行（回归用）。 */
  int selectedIndex() {
    return lines.selectedIndex();
  }

  /** 选中一行（回归用）。 */
  void select(int index) {
    lines.select(index);
  }

  /** 列表本体（回归用）。 */
  GraphLinesView lines() {
    return lines;
  }

  /** 滚动容器（回归用）。 */
  FScrollPane graphScroll() {
    return scroll;
  }
}
