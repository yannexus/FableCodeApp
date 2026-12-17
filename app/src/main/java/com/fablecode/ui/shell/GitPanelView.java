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
import javafx.scene.control.Tooltip;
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

  /** 落后提交数（需要拉取）。 */
  private final Label syncBehind = new Label();

  /** 领先提交数（待推送）。 */
  private final Label syncAhead = new Label();

  /** 同步计数容器：落后↓ 领先↑。 */
  private final FFlex sync = FFlex.row().gap(8).align(FFlex.Align.CENTER);

  /** git-top 里的当前分支；窄面板省略时靠 tooltip 看全名。 */
  private final Label topName = new Label();

  /** 分支名完整文案（窄面板省略时可见）。 */
  private final Tooltip branchTooltip = new Tooltip();

  /** 变更区。 */
  private final VBox body = new VBox();

  /** 顶部分支摘要（非仓库时隐藏）。 */
  private final Node top = buildTop();

  /** 提交信息 + Commit 按钮（面板内联，不用弹窗 / 遮罩）。 */
  private final Node commitRow = buildCommitRow();

  /** 提交区标题行（点击折叠 / 展开）。 */
  private FFlex commitHead;

  /** 提交区折叠箭头；收起时指向右。 */
  private Node commitChevron;

  /** 提交区是否已折叠（只留标题行）。 */
  private boolean commitCollapsed;

  /** 提交区（可折叠）：标题行 + 提交信息输入行。 */
  private final Node commitSection = buildCommitSection();

  /** Git 操作失败就地提示（取代模态弹窗 + 遮罩）。 */
  private final Label error = new Label();

  /** 合并态横幅：标题。 */
  private final Label mergeTitle = new Label();

  /** 合并态横幅：说明 / 冲突计数。 */
  private final Label mergeNote = new Label();

  /** 合并态横幅：冲突说明（提醒先清标记）。 */
  private final Label mergeHint = new Label();

  /** 放弃合并。 */
  private final com.fableui.ui.components.FButton abortMergeButton =
      com.fableui.ui.components.FButton.of(I18n.get(I18nKeys.UI_GIT_ABORT_MERGE));

  /** 标记冲突文件为已解决。 */
  private final com.fableui.ui.components.FButton resolveMergeButton =
      com.fableui.ui.components.FButton.of(I18n.get(I18nKeys.UI_GIT_RESOLVE_MERGE));

  /** 合并冲突：采用当前分支版本（ours）。 */
  private final com.fableui.ui.components.FButton acceptOursButton =
      com.fableui.ui.components.FButton.of(I18n.get(I18nKeys.UI_GIT_ACCEPT_OURS));

  /** 合并冲突：采用合入分支版本（theirs）。 */
  private final com.fableui.ui.components.FButton acceptTheirsButton =
      com.fableui.ui.components.FButton.of(I18n.get(I18nKeys.UI_GIT_ACCEPT_THEIRS));

  /** 收尾合并（提交合并结果）。 */
  private final com.fableui.ui.components.FButton continueMergeButton =
      com.fableui.ui.components.FButton.of(I18n.get(I18nKeys.UI_GIT_CONTINUE_MERGE));

  /** 合并态横幅容器（没有合并时整块隐藏，不占高度）。 */
  private final VBox mergeBanner = buildMergeBanner();

  /** 当前未解决的冲突文件（横幅点「标记已解决」时按选区取子集）。 */
  private List<String> conflictPaths = List.of();

  /** 放弃合并回调。 */
  private Runnable onAbortMerge = () -> {
  };

  /** 标记已解决回调；参数是要暂存的文件。 */
  private Consumer<List<String>> onMarkResolved = paths -> {
  };

  /** 合并冲突采用当前分支版本回调。 */
  private Consumer<List<String>> onAcceptOurs = paths -> {
  };

  /** 合并冲突采用合入分支版本回调。 */
  private Consumer<List<String>> onAcceptTheirs = paths -> {
  };

  /** 收尾合并回调。 */
  private Runnable onContinueMerge = () -> {
  };

  /** 非仓库状态卡片上的「Initialize repository」按钮。 */
  private final com.fableui.ui.components.FButton initButton =
      com.fableui.ui.components.FButton.of(I18n.get(I18nKeys.UI_GIT_INIT),
          com.fableui.ui.components.FButton.Variant.PRIMARY);

  /** 初始化仓库回调。 */
  private Runnable onInitRepository = () -> {
  };

  /** 当前状态卡片上是否带着「初始化仓库」按钮（非仓库时才有）。 */
  private boolean initActionShown;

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

  /** 当前选中的文件路径（保持点击顺序；多选用 Ctrl / Shift）。 */
  private final java.util.LinkedHashSet<String> selectedPaths = new java.util.LinkedHashSet<>();

  /** Shift 范围选择的锚点；空串表示没有锚点。 */
  private String anchorPath = "";

  /** 最近一次点击 / 聚焦的行；双击与 Enter 以它为准。 */
  private String primaryPath = "";

  /**
   * 是否正在由鼠标 / 键盘自己处理选中。
   *
   * <p>点行会 {@code requestFocus()}，而获得焦点又要同步选中——两者叠加会把 Ctrl / Shift
   * 建好的多选瞬间改回单选。处理期间置位，让焦点监听让路。</p>
   */
  private boolean selectingByPointer;

  /** 文件行右键菜单：与页签 / 会话列表共用 FPopover 外观。 */
  private final com.fableui.ui.components.FPopover fileMenu =
      new com.fableui.ui.components.FPopover().group("git-file-menu");

  /** 回滚回调：参数是选中的「已跟踪」文件（已排除未跟踪项）。 */
  private Consumer<List<String>> onRollback = paths -> {
  };

  /** 删除未跟踪文件回调。 */
  private Consumer<List<String>> onDeleteUntracked = paths -> {
  };

  /** 双击 / Enter 打开文件回调。 */
  private Consumer<String> onOpen = path -> {
  };

  /** 双击 / Enter / 右键菜单查看 diff 的回调。 */
  private Consumer<String> onOpenDiff = path -> {
  };

  /**
   * 合并态横幅：一条常驻卡片，说明「还在合并、还剩几个冲突」，并给出三个动作。
   *
   * <p>放在变更列表上方而不是弹窗：冲突是**可停留的状态**，用户要去编辑器改文件、
   * 回来点一下再回去，弹窗会挡路。</p>
   */
  private VBox buildMergeBanner() {
    mergeTitle.getStyleClass().add("fx-git-merge-title");
    mergeTitle.setWrapText(true);
    mergeNote.getStyleClass().add("fx-git-merge-note");
    mergeNote.setWrapText(true);
    mergeHint.getStyleClass().add("fx-git-merge-hint");
    mergeHint.setWrapText(true);
    mergeHint.setText(I18n.get(I18nKeys.UI_GIT_MERGE_BANNER_NOTE));

    resolveMergeButton.setOnAction(event -> onMarkResolved.accept(conflictTargets()));
    acceptOursButton.setOnAction(event -> onAcceptOurs.accept(conflictTargets()));
    acceptTheirsButton.setOnAction(event -> onAcceptTheirs.accept(conflictTargets()));
    abortMergeButton.setOnAction(event -> onAbortMerge.run());
    continueMergeButton.setOnAction(event -> onContinueMerge.run());
    // 横幅按钮较多：用可换行的 FlowPane，窄面板里自动排成两行，不横向溢出。
    javafx.scene.layout.FlowPane actions = new javafx.scene.layout.FlowPane(6, 6);
    actions.setAlignment(Pos.CENTER_LEFT);
    actions.getStyleClass().add("fx-git-merge-actions");
    actions.getChildren().addAll(acceptOursButton, acceptTheirsButton,
        resolveMergeButton, continueMergeButton, abortMergeButton);
    for (com.fableui.ui.components.FButton button
        : List.of(acceptOursButton, acceptTheirsButton, resolveMergeButton,
            continueMergeButton, abortMergeButton)) {
      button.setMinWidth(Region.USE_PREF_SIZE);
      FFlex.setShrink(button, 0);
    }

    VBox banner = new VBox(3, mergeTitle, mergeNote, mergeHint, actions);
    banner.getStyleClass().add("fx-git-merge-banner");
    banner.setVisible(false);
    banner.setManaged(false);
    VBox.setMargin(actions, new javafx.geometry.Insets(5, 0, 0, 0));
    return banner;
  }

  /**
   * 按快照刷新横幅：不在合并中时整块收起（不占高度），在合并中时按冲突数切文案与按钮可用性。
   *
   * @param merging   是否处于合并中
   * @param conflicts 未解决的冲突文件
   */
  private void applyMergeBanner(boolean merging, List<String> conflicts) {
    conflictPaths = merging ? List.copyOf(conflicts) : List.of();
    boolean visible = merging;
    mergeBanner.setVisible(visible);
    mergeBanner.setManaged(visible);
    if (!visible) {
      return;
    }
    boolean blocked = !conflictPaths.isEmpty();
    mergeTitle.setText(I18n.get(I18nKeys.UI_GIT_MERGE_BANNER_TITLE));
    mergeNote.setText(blocked
        ? I18n.get(I18nKeys.UI_GIT_MERGE_BANNER_CONFLICTS, conflictPaths.size())
        : I18n.get(I18nKeys.UI_GIT_MERGE_BANNER_READY));
    mergeHint.setVisible(blocked);
    mergeHint.setManaged(blocked);
    resolveMergeButton.setDisable(!blocked);
    acceptOursButton.setDisable(!blocked);
    acceptTheirsButton.setDisable(!blocked);
    continueMergeButton.setDisable(blocked);
  }

  /**
   * 横幅动作的目标冲突文件：选中了冲突文件就只处理选中的，否则一次处理全部剩余冲突。
   *
   * @return 冲突文件列表
   */
  private List<String> conflictTargets() {
    List<String> selectedConflicts = new ArrayList<>();
    for (String path : selection()) {
      if (conflictPaths.contains(path)) {
        selectedConflicts.add(path);
      }
    }
    return selectedConflicts.isEmpty() ? conflictPaths : selectedConflicts;
  }

  /**
   * 构造。
   */
  public GitPanelView() {
    getStyleClass().add("fx-git-panel");
    initButton.setOnAction(event -> onInitRepository.run());
    initButton.setMinWidth(Region.USE_PREF_SIZE);
    error.getStyleClass().add("fx-git-error");
    error.setWrapText(true);
    error.setVisible(false);
    error.setManaged(false);
    VBox.setVgrow(bodyScroll, Priority.ALWAYS);
    // 内容比视口窄时行仍撑满视口（分组标题的悬停底色要满宽）
    body.minWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
        () -> bodyScroll.getViewportBounds().getWidth(), bodyScroll.viewportBoundsProperty()));
    // 分支摘要挂在面板头部（FSidePanel.leading），不再占内容区第一行。
    getChildren().addAll(mergeBanner, bodyScroll, commitSection, error);
  }

  /**
   * 头部左侧的分支摘要节点（由 {@code Workbench} 提升到右栏 head）。
   *
   * @return 分支摘要节点
   */
  public Node branchSummary() {
    return top;
  }

  /**
   * 提交区：可折叠的标题行 + 提交信息输入行。
   *
   * <p>标题行与变更分组标题同一套交互：点击折叠 / 展开，箭头收起时指向右。默认展开；
   * 收起后只留标题行，把高度让给变更列表。</p>
   */
  private Node buildCommitSection() {
    Label title = new Label(I18n.get(I18nKeys.UI_GIT_COMMIT));
    title.getStyleClass().add("fx-git-commit-title");
    commitChevron = LucideIcon.create(LucideIcon.Glyph.CHEVRON_DOWN, 13, "fx-git-commit-chevron");
    commitHead = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    commitHead.add(commitChevron, title, FFlex.spacer());
    commitHead.getStyleClass().add("fx-git-commit-head");
    FRows.install(commitHead);
    commitHead.setOnMouseClicked(event -> setCommitCollapsed(!commitCollapsed));
    VBox section = new VBox(commitHead, commitRow);
    section.getStyleClass().add("fx-git-commit");
    return section;
  }

  /**
   * 折叠 / 展开提交区。
   *
   * @param collapsed true 表示只留标题行
   */
  public void setCommitCollapsed(boolean collapsed) {
    commitCollapsed = collapsed;
    commitRow.setVisible(!collapsed);
    commitRow.setManaged(!collapsed);
    if (commitChevron != null) {
      commitChevron.setRotate(collapsed ? -90 : 0);
    }
    if (commitHead != null) {
      commitHead.pseudoClassStateChanged(COLLAPSED, collapsed);
    }
  }

  /**
   * 提交区是否已折叠（回归测试用）。
   *
   * @return true 表示只显示标题行
   */
  public boolean commitAreaCollapsed() {
    return commitCollapsed;
  }

  /** 展开提交区并把焦点交给提交信息输入框（空提交信息时提示与输入框一起可见）。 */
  public void revealCommitArea() {
    setCommitCollapsed(false);
    commitMessage.requestFocus();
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
        // 提交区可能被收起：先把输入框露出来，再就地提示。
        revealCommitArea();
        showSyncError(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_MESSAGE));
        return;
      }
      onCommit.accept(text);
    });
    FFlex.setGrow(commitMessage, 1);
    // 面板拖窄时只压缩输入框：Commit 按钮保持首选宽度，文字不被截断。
    FFlex.setShrink(commitMessage, 1);
    FFlex.setShrink(commitButton, 0);
    commitButton.setMinWidth(Region.USE_PREF_SIZE);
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
    topName.setTooltip(branchTooltip);
    // 分支名先让位：面板变窄时先省略它，同步计数保持可见。
    topName.setMinWidth(0);
    FFlex.setGrow(topName, 1);

    syncBehind.getStyleClass().addAll("fx-git-sync-count", "fx-git-sync-zero");
    syncAhead.getStyleClass().addAll("fx-git-sync-count", "fx-git-sync-zero");
    sync.getStyleClass().add("fx-git-sync");

    FFlex behindGroup = FFlex.row().gap(2).align(FFlex.Align.CENTER);
    behindGroup.add(syncBehind, LucideIcon.create(LucideIcon.Glyph.ARROW_DOWN, 12,
            "fx-git-sync-arrow"));
    FFlex aheadGroup = FFlex.row().gap(2).align(FFlex.Align.CENTER);
    aheadGroup.add(syncAhead, LucideIcon.create(LucideIcon.Glyph.ARROW_UP, 12,
            "fx-git-sync-arrow"));
    sync.add(behindGroup, aheadGroup);
    FFlex.setShrink(sync, 0);

    FFlex top = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    // 标题栏已有分支图标，头部不再重复：把宽度让给分支名本身。
    top.add(topName, sync);
    top.getStyleClass().add("fx-git-top");
    return top;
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
    branchTooltip.setText(branch);
    syncBehind.setText(Integer.toString(value.behind()));
    syncAhead.setText(Integer.toString(value.ahead()));
    applySyncTone(syncBehind, value.behind(), "fx-git-sync-behind");
    applySyncTone(syncAhead, value.ahead(), "fx-git-sync-ahead");
    // 完整同步文案只进无障碍名（箭头用图标渲染，不再拼成一段文字）。
    sync.setAccessibleText(I18n.get(I18nKeys.UI_GIT_SYNC, value.behind(), value.ahead()));
    // 合并态横幅先于列表刷新：干净 / 非仓库等早退分支也要把横幅状态摆对。
    applyMergeBanner(value.merging() && value.state() != GitState.NO_REPO, value.conflicts());

    body.getChildren().clear();
    fileRows.clear();
    // 原型 §8.1：非仓库只留居中的状态卡片，分支摘要与提交区都不出现。
    boolean noRepo = value.state() == GitState.NO_REPO;
    initActionShown = noRepo;
    top.setVisible(!noRepo);
    top.setManaged(!noRepo);
    commitSection.setVisible(!noRepo);
    commitSection.setManaged(!noRepo);
    if (noRepo) {
      showSyncError("");
      body.getChildren().add(gitState(I18n.get(I18nKeys.GIT_NO_REPO),
          I18n.get(I18nKeys.UI_GIT_NOREPO_BODY), initButton));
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
    // 刷新后按路径恢复选中；已从变更集消失的文件自然移出选中集。
    selectedPaths.removeIf(path -> indexOfRow(path) < 0);
    if (indexOfRow(primaryPath) < 0) {
      primaryPath = selectedPaths.isEmpty() ? "" : selectedPaths.iterator().next();
    }
    if (indexOfRow(anchorPath) < 0) {
      anchorPath = primaryPath;
    }
    applySelection();
  }

  /**
   * 同步计数配色：有数量时按方向着色，为 0 时淡化。
   *
   * @param label       计数标签
   * @param count       数量
   * @param activeClass 非零时的样式类（落后 warning / 领先 success）
   */
  private static void applySyncTone(Label label, int count, String activeClass) {
    label.getStyleClass().removeAll("fx-git-sync-behind", "fx-git-sync-ahead", "fx-git-sync-zero");
    label.getStyleClass().add(count > 0 ? activeClass : "fx-git-sync-zero");
  }

  /**
   * 干净 / 非仓库状态说明（原型 {@code .git-state}）。
   */
  private Node gitState(String title, String text) {
    return gitState(title, text, null);
  }

  /**
   * 状态卡片，可在说明下方带一个动作按钮（非仓库时的「Initialize repository」）。
   *
   * @param title  标题
   * @param text   说明
   * @param action 动作节点；null 表示纯说明
   * @return 卡片
   */
  private Node gitState(String title, String text, Node action) {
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
    if (action != null) {
      // 说明与按钮之间留一点距离：卡片本身居中，按钮压在文字下面而不是挤在一行。
      VBox.setMargin(action, new javafx.geometry.Insets(8, 0, 0, 0));
      box.getChildren().add(action);
    }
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
    // 目录已展示完整父路径；超长时仍可用 tooltip 查看仓库内完整路径。
    Tooltip.install(row, new Tooltip(change.path()));

    // 与左侧文件树一致：单击选中（hover / selected 底色由 panels.css 给），双击 / Enter 打开。
    // 多选沿用通用习惯：Ctrl/Cmd 逐个加减，Shift 从锚点连选。
    row.setOnMouseClicked(event -> {
      if (event.getButton() != MouseButton.PRIMARY) {
        return;
      }
      // 先置位再 requestFocus：焦点监听是同步触发的，晚一步就会把多选改回单选。
      selectingByPointer = true;
      try {
        row.requestFocus();
        String path = change.path();
        boolean additive = event.isControlDown() || event.isMetaDown();
        if (event.getClickCount() >= 2) {
          // 双击只负责打开：第一下已经把选中处理完了，这里再改一次会把多选冲掉。
          if (!additive && !event.isShiftDown()) {
            onOpenDiff.accept(path);
          }
          return;
        }
        if (event.isShiftDown()) {
          extendSelectionTo(path);
        } else if (additive) {
          toggleSelection(path);
        } else {
          select(path);
        }
      } finally {
        selectingByPointer = false;
      }
    });
    // 右键：点在未选中的行上时先切成单选，再弹菜单（与文件树 / 会话列表同一套直觉）。
    row.setOnContextMenuRequested(event -> {
      String path = change.path();
      if (!selectedPaths.contains(path)) {
        select(path);
      }
      row.requestFocus();
      showFileMenu(row, event.getScreenX(), event.getScreenY());
      event.consume();
    });
    row.focusedProperty().addListener((obs, wasFocused, focused) -> {
      if (focused && !selectingByPointer && !selectedPaths.contains(change.path())) {
        select(change.path());
      }
    });
    row.setOnKeyPressed(event -> {
      if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
        select(change.path());
        onOpenDiff.accept(change.path());
        event.consume();
      } else if (event.getCode() == KeyCode.A && (event.isControlDown() || event.isMetaDown())) {
        selectAll();
        event.consume();
      } else if (event.getCode() == KeyCode.UP || event.getCode() == KeyCode.DOWN) {
        int index = fileRows.indexOf(row);
        int next = index + (event.getCode() == KeyCode.DOWN ? 1 : -1);
        if (index >= 0 && next >= 0 && next < fileRows.size()) {
          Node target = fileRows.get(next);
          selectingByPointer = true;
          try {
            if (event.isShiftDown()) {
              extendSelectionTo((String) target.getUserData());
            } else {
              select((String) target.getUserData());
            }
            target.requestFocus();
          } finally {
            selectingByPointer = false;
          }
        }
        event.consume();
      }
    });
    fileRows.add(row);
    return row;
  }

  /**
   * 单选指定路径（找不到时清空选中）；外部（文件页签激活）走这条。
   *
   * @param path 相对路径
   */
  public void select(String path) {
    selectedPaths.clear();
    primaryPath = path == null ? "" : path;
    anchorPath = primaryPath;
    if (!primaryPath.isEmpty()) {
      selectedPaths.add(primaryPath);
    }
    applySelection();
  }

  /**
   * 选中全部可见变更文件。
   */
  public void selectAll() {
    selectedPaths.clear();
    for (Node row : fileRows) {
      Object path = row.getUserData();
      if (path != null) {
        selectedPaths.add((String) path);
      }
    }
    primaryPath = selectedPaths.isEmpty() ? "" : selectedPaths.iterator().next();
    anchorPath = primaryPath;
    applySelection();
  }

  /**
   * Ctrl / Cmd 点击：在选中集里加入或移除。
   *
   * @param path 相对路径
   */
  private void toggleSelection(String path) {
    if (path == null || path.isBlank()) {
      return;
    }
    if (!selectedPaths.remove(path)) {
      selectedPaths.add(path);
    }
    primaryPath = selectedPaths.contains(path) ? path : (selectedPaths.isEmpty()
        ? "" : selectedPaths.iterator().next());
    anchorPath = path;
    applySelection();
  }

  /**
   * Shift 点击：从锚点到目标行连选（区间内全部选中）。
   *
   * @param path 目标路径
   */
  private void extendSelectionTo(String path) {
    int target = indexOfRow(path);
    int anchor = indexOfRow(anchorPath);
    if (target < 0) {
      return;
    }
    if (anchor < 0) {
      // 没有锚点时退化成单选，避免「Shift 点第一下就整表选中」。
      select(path);
      return;
    }
    int from = Math.min(anchor, target);
    int to = Math.max(anchor, target);
    selectedPaths.clear();
    for (int i = from; i <= to; i++) {
      Object value = fileRows.get(i).getUserData();
      if (value != null) {
        selectedPaths.add((String) value);
      }
    }
    primaryPath = path;
    applySelection();
  }

  /**
   * 行在可见顺序中的下标。
   *
   * @param path 相对路径
   * @return 下标；找不到为 -1
   */
  private int indexOfRow(String path) {
    if (path == null || path.isBlank()) {
      return -1;
    }
    for (int i = 0; i < fileRows.size(); i++) {
      if (path.equals(fileRows.get(i).getUserData())) {
        return i;
      }
    }
    return -1;
  }

  /**
   * 当前选中路径（保持点击顺序）。
   *
   * @return 不可变列表
   */
  public List<String> selection() {
    return List.copyOf(selectedPaths);
  }

  /**
   * 把选中态同步到所有文件行。
   */
  private void applySelection() {
    for (Node row : fileRows) {
      Object path = row.getUserData();
      row.pseudoClassStateChanged(SELECTED, path != null && selectedPaths.contains(path));
    }
  }

  /**
   * 弹文件右键菜单。
   *
   * <p>只挂当前确实可用的动作：未跟踪文件没有 HEAD 版本可回滚，所以只给 Delete；
   * 已跟踪文件没有「删除工作区文件」语义，只给 Rollback。不放点了没反应的禁用项。</p>
   *
   * @param anchor  锚点行
   * @param screenX 屏幕 x
   * @param screenY 屏幕 y
   */
  private void showFileMenu(Node anchor, double screenX, double screenY) {
    List<String> selected = selection();
    if (selected.isEmpty()) {
      return;
    }
    fileMenu.clear();
    String title = selected.size() == 1
        ? fileNameOf(selected.get(0))
        : I18n.get(I18nKeys.UI_GIT_SELECTED_COUNT, selected.size());
    fileMenu.addTitle(title);
    if (selected.size() == 1) {
      String only = selected.get(0);
      fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_MENU_OPEN_DIFF), null,
          () -> onOpenDiff.accept(only));
      fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_MENU_OPEN), null, () -> onOpen.accept(only));
      fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_MENU_COPY_PATH), null,
          () -> com.fablecode.ui.components.FileActions.copy(only));
    }

    List<String> tracked = new ArrayList<>();
    List<String> untracked = new ArrayList<>();
    for (String path : selected) {
      if (isUntracked(path)) {
        untracked.add(path);
      } else {
        tracked.add(path);
      }
    }
    List<String> conflicts = new ArrayList<>();
    for (String path : selected) {
      if (conflictPaths.contains(path)) {
        conflicts.add(path);
      }
    }
    if (!conflicts.isEmpty()) {
      fileMenu.addSeparator();
      fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_ACCEPT_OURS), null,
          () -> onAcceptOurs.accept(conflicts));
      fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_ACCEPT_THEIRS), null,
          () -> onAcceptTheirs.accept(conflicts));
    }
    if (!tracked.isEmpty() || !untracked.isEmpty()) {
      fileMenu.addSeparator();
    }
    if (!tracked.isEmpty()) {
      fileMenu.addItem(tracked.size() == 1
              ? I18n.get(I18nKeys.UI_GIT_ROLLBACK)
              : I18n.get(I18nKeys.UI_GIT_ROLLBACK_MANY, tracked.size()),
          null, () -> onRollback.accept(tracked));
    }
    if (!untracked.isEmpty()) {
      fileMenu.addItem(untracked.size() == 1
              ? I18n.get(I18nKeys.UI_GIT_DELETE_FILE)
              : I18n.get(I18nKeys.UI_GIT_DELETE_FILE_MANY, untracked.size()),
          null, () -> onDeleteUntracked.accept(untracked));
    }
    fileMenu.showAt(anchor, screenX, screenY);
  }

  /**
   * 该路径是否属于「未跟踪」分组（快照唯一判据，不靠状态字母猜）。
   *
   * @param path 相对路径
   * @return true 表示未跟踪
   */
  private boolean isUntracked(String path) {
    return snapshot != null && snapshot.untracked().stream()
        .anyMatch(change -> change.path().equals(path));
  }

  /**
   * 从仓库内相对路径取文件名。
   *
   * @param path 相对路径
   * @return 文件名
   */
  private static String fileNameOf(String path) {
    int slash = path.lastIndexOf('/');
    return slash < 0 ? path : path.substring(slash + 1);
  }

  /**
   * 注册回滚回调。
   *
   * @param handler 回调；参数为选中的已跟踪文件
   */
  public void setOnRollback(Consumer<List<String>> handler) {
    onRollback = handler == null ? paths -> {
    } : handler;
  }

  /**
   * 注册删除未跟踪文件回调。
   *
   * @param handler 回调；参数为选中的未跟踪文件
   */
  public void setOnDeleteUntracked(Consumer<List<String>> handler) {
    onDeleteUntracked = handler == null ? paths -> {
    } : handler;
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
   * 注册「查看 diff」回调（双击 / Enter / 右键菜单）。
   *
   * @param handler 回调
   */
  public void setOnOpenDiff(Consumer<String> handler) {
    onOpenDiff = handler == null ? path -> {
    } : handler;
  }

  /**
   * 注册「初始化仓库」回调（非仓库状态卡片上的按钮）。
   *
   * @param handler 回调
   */
  public void setOnInitRepository(Runnable handler) {
    onInitRepository = handler == null ? () -> {
    } : handler;
  }

  /**
   * 非仓库状态卡片上是否有「初始化仓库」按钮（回归测试用）。
   *
   * <p>用快照派生的标志位判断，而不是 {@code getParent()}：卡片换掉后按钮仍挂在旧 VBox 上，
   * 父节点链不会变空。</p>
   *
   * @return true 表示当前卡片带按钮
   */
  public boolean showsInitRepositoryAction() {
    return initActionShown;
  }

  /**
   * 卡片上的「初始化仓库」按钮（回归测试用，包内可见）。
   *
   * @return 按钮
   */
  com.fableui.ui.components.FButton initRepositoryButton() {
    return initButton;
  }

  /**
   * 注册「放弃合并」回调（横幅按钮）。
   *
   * @param handler 回调
   */
  public void setOnAbortMerge(Runnable handler) {
    onAbortMerge = handler == null ? () -> {
    } : handler;
  }

  /**
   * 注册「标记已解决」回调（横幅按钮，参数为要暂存的冲突文件）。
   *
   * @param handler 回调
   */
  public void setOnMarkResolved(Consumer<List<String>> handler) {
    onMarkResolved = handler == null ? paths -> {
    } : handler;
  }

  /**
   * 注册「采用当前分支版本（ours）」回调。
   *
   * @param handler 回调；参数为冲突文件
   */
  public void setOnAcceptOurs(Consumer<List<String>> handler) {
    onAcceptOurs = handler == null ? paths -> {
    } : handler;
  }

  /**
   * 注册「采用合入分支版本（theirs）」回调。
   *
   * @param handler 回调；参数为冲突文件
   */
  public void setOnAcceptTheirs(Consumer<List<String>> handler) {
    onAcceptTheirs = handler == null ? paths -> {
    } : handler;
  }

  /**
   * 注册「继续合并」回调（横幅按钮）。
   *
   * @param handler 回调
   */
  public void setOnContinueMerge(Runnable handler) {
    onContinueMerge = handler == null ? () -> {
    } : handler;
  }

  /**
   * 合并态横幅是否在显示（回归测试用）。
   *
   * @return true 表示正在合并
   */
  public boolean mergeBannerVisible() {
    return mergeBanner.isVisible();
  }

  /**
   * 横幅上的「标记已解决」按钮（回归测试用，包内可见）。
   *
   * @return 按钮
   */
  com.fableui.ui.components.FButton resolveMergeButton() {
    return resolveMergeButton;
  }

  /** 横幅上的「采用当前分支版本」按钮（回归测试用）。 */
  com.fableui.ui.components.FButton acceptOursButton() {
    return acceptOursButton;
  }

  /** 横幅上的「采用合入分支版本」按钮（回归测试用）。 */
  com.fableui.ui.components.FButton acceptTheirsButton() {
    return acceptTheirsButton;
  }

  /**
   * 当前横幅上「继续合并」是否可点（回归测试用）。
   *
   * @return true 表示冲突已清空
   */
  public boolean canContinueMerge() {
    return mergeBanner.isVisible() && !continueMergeButton.isDisable();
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
