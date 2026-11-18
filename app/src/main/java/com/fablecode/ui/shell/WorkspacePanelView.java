package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FFileTree;
import com.fablecode.ui.components.FRows;
import com.fablecode.ui.components.FPopover;
import com.fablecode.ui.components.FTextField;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Branch;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 左栏工作区（原型 {@code .branch-bar} + {@code .tree}）：只读浏览，双击文件打开页签。
 */
public final class WorkspacePanelView extends VBox {

  /** 文件树。 */
  private final FFileTree tree = new FFileTree();

  /** 打开文件回调。 */
  private Consumer<String> onOpen = path -> {
  };

  /** 选择分支回调（非当前分支被点击时触发）。 */
  private Consumer<String> onBranchSelected = branch -> {
  };

  /** 当前分支文本。 */
  private final Label branchName = new Label();

  /** 未提交标记。 */
  private final Label dirty = new Label("*");

  /** 分支按钮（原型 {@code .branch-bar}）。 */
  private final FButton branchBar = new FButton();

  /** 分支条下的错误摘要，默认隐藏且不占位。 */
  private final Label branchError = new Label();

  /** 分支浮层。 */
  private final FPopover branchPopover = new FPopover();

  /** 分支列表。 */
  private final List<Branch> branches = new ArrayList<>();

  /**
   * 构造。
   */
  public WorkspacePanelView() {
    getStyleClass().add("fx-workspace-view");
    tree.getStyleClass().add("fx-workspace-tree");
    VBox.setVgrow(tree, Priority.ALWAYS);
    getChildren().addAll(buildBranchBar(), tree);

    tree.setOnOpen(path -> onOpen.accept(path));
  }

  /**
   * 分支栏（原型 {@code .branch-bar}）。
   */
  private Node buildBranchBar() {
    branchBar.getStyleClass().add("fx-branch-bar");
    branchBar.setMaxWidth(Double.MAX_VALUE);
    branchBar.setAlignment(Pos.CENTER_LEFT);
    // 分支条自身就是触发按钮：方向 / 位置 / 开关交给组件，内容展开前重建
    branchPopover.attach(branchBar, FPopover.Placement.BELOW)
        .onBeforeShow(this::rebuildBranchPopover);

    branchName.getStyleClass().add("fx-branch-name");
    dirty.getStyleClass().add("fx-branch-dirty");
    dirty.setVisible(false);
    dirty.setManaged(false);

    HBox content = new HBox(8,
        LucideIcon.create(LucideIcon.Glyph.GIT, 16, "fx-branch-icon"),
        branchName,
        dirty,
        LucideIcon.create(LucideIcon.Glyph.CHEVRON_DOWN, 14, "fx-branch-chevron"));
    content.setAlignment(Pos.CENTER_LEFT);
    HBox.setHgrow(branchName, Priority.ALWAYS);
    branchBar.setGraphic(content);

    branchName.setMinWidth(0);
    branchName.setMaxWidth(Double.MAX_VALUE);
    branchName.setTextOverrun(javafx.scene.control.OverrunStyle.CENTER_ELLIPSIS);
    branchError.getStyleClass().add("fx-branch-error");
    branchError.setWrapText(true);
    showBranchError("");
    VBox wrap = new VBox(branchBar, branchError);
    wrap.getStyleClass().add("fx-branch-wrap");
    return wrap;
  }

  /**
   * 装载文件（路径 + 标记字母）。
   *
   * @param files {path, mark} 列表；mark 为 M / A / D / U 或空
   */
  public void setFiles(List<String[]> files) {
    FFileTree.ViewState state = tree.captureViewState();
    tree.clear();
    List<String> paths = new ArrayList<>(files.size());
    List<FFileTree.Mark> marks = new ArrayList<>(files.size());
    for (String[] file : files) {
      if (file == null || file.length == 0 || file[0] == null || file[0].isBlank()) {
        continue;
      }
      paths.add(file[0]);
      marks.add(markOf(file.length > 1 ? file[1] : ""));
    }
    tree.addFiles(paths, marks);
    for (FFileTree.Item root : tree.roots()) {
      applyIcons(root);
    }
    expandTopLevel();
    tree.restoreViewState(state);
  }

  /**
   * 补充空目录（真实扫描只返回文件，预览需要 docs / scripts 这类空目录）。
   *
   * @param folders 相对目录路径
   */
  public void setFolders(List<String> folders) {
    if (folders == null || folders.isEmpty()) {
      return;
    }
    for (String folder : folders) {
      tree.addFolder(folder);
    }
    for (FFileTree.Item root : tree.roots()) {
      applyIcons(root);
    }
    expandTopLevel();
    tree.refresh();
  }

  /**
   * 标记字母 → 树标记。
   *
   * @param mark 字母
   * @return 标记
   */
  private static FFileTree.Mark markOf(String mark) {
    return switch (mark == null ? "" : mark) {
      case "M" -> FFileTree.Mark.MODIFIED;
      case "A" -> FFileTree.Mark.ADDED;
      case "D" -> FFileTree.Mark.DELETED;
      case "U" -> FFileTree.Mark.UNTRACKED;
      default -> FFileTree.Mark.NONE;
    };
  }

  /**
   * 只展开顶层目录：真实仓库上千个文件全展开会一次生成太多行。
   */
  private void expandTopLevel() {
    tree.collapseAll();
    for (FFileTree.Item root : tree.roots()) {
      if (root.isDirectory()) {
        root.expanded(true);
      }
    }
  }

  /**
   * 给目录 / 文件挂原型里的 Lucide 图标。
   */
  private static void applyIcons(FFileTree.Item item) {
    if (item.isDirectory()) {
      item.icon(LucideIcon.create(LucideIcon.Glyph.FOLDER, 16, "fx-tree-folder-icon"));
      for (FFileTree.Item child : item.children()) {
        applyIcons(child);
      }
    } else {
      boolean code = item.name().endsWith(".java") || item.name().endsWith(".properties");
      item.icon(LucideIcon.create(code ? LucideIcon.Glyph.FILE_CODE : LucideIcon.Glyph.FILE, 16,
          "fx-tree-file-icon"));
    }
  }

  /**
   * 全部展开（预览场景用）。
   */
  public void expandAll() {
    tree.expandAll();
  }

  /**
   * 绑定分支列表。
   *
   * @param values 分支
   */
  public void setBranches(List<Branch> values) {
    branches.clear();
    if (values != null) {
      branches.addAll(values);
    }
    rebuildBranchPopover();
  }

  /**
   * 应用 Git 快照：分支名与未提交标记（原型 {@code #branchBar}）。
   *
   * @param value 快照
   */
  public void setSnapshot(GitSnapshot value) {
    if (value == null) {
      return;
    }
    branchName.setText(value.branch().isBlank() ? I18n.get(I18nKeys.GIT_NO_REPO) : value.branch());
    branchName.setTooltip(new javafx.scene.control.Tooltip(value.branch()));
    boolean repository = value.state() != WorkbenchModel.GitState.NO_REPO;
    branchBar.setVisible(repository);
    branchBar.setManaged(repository);
    boolean hasChanges = value.state() == WorkbenchModel.GitState.CHANGES
        && (!value.staged().isEmpty() || !value.unstaged().isEmpty() || !value.untracked().isEmpty());
    dirty.setVisible(hasChanges);
    dirty.setManaged(hasChanges);
  }

  /**
   * 重建分支浮层。
   */
  private void rebuildBranchPopover() {
    branchPopover.clear();
    branchPopover.width(360);
    FTextField search = new FTextField();
    search.setPromptText(I18n.get(I18nKeys.UI_GIT_BRANCH_SEARCH));
    HBox searchRow = new HBox(8,
        LucideIcon.create(LucideIcon.Glyph.SEARCH, 14, "fx-branch-search-icon"), search);
    searchRow.getStyleClass().add("fx-branch-search");
    searchRow.setAlignment(Pos.CENTER_LEFT);
    HBox.setHgrow(search, Priority.ALWAYS);

    VBox list = new VBox();
    list.getStyleClass().add("fx-branch-list");
    for (Branch branch : branches) {
      list.getChildren().add(branchRow(branch));
    }

    search.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
      if (event.getCode() == javafx.scene.input.KeyCode.DOWN) {
        list.getChildren().stream().filter(Node::isFocusTraversable).findFirst()
            .ifPresent(Node::requestFocus);
        event.consume();
      }
    });
    Label foot = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_KEYS));
    foot.getStyleClass().add("fx-branch-foot");

    branchPopover.addNode(searchRow);
    branchPopover.addNode(list);
    branchPopover.addNode(foot);

    search.textProperty().addListener((obs, oldValue, value) -> {
      list.getChildren().clear();
      String needle = value == null ? "" : value.toLowerCase(java.util.Locale.ROOT);
      for (Branch branch : branches) {
        if (branch.name().toLowerCase(java.util.Locale.ROOT).contains(needle)) {
          list.getChildren().add(branchRow(branch));
        }
      }
      if (list.getChildren().isEmpty()) {
        Label empty = new Label(I18n.get(I18nKeys.UI_GIT_NO_BRANCHES));
        empty.getStyleClass().add("fx-branch-empty");
        list.getChildren().add(empty);
      }
    });
  }

  /**
   * 一条分支行。
   */
  private Node branchRow(Branch branch) {
    LucideIcon.Glyph glyph = branch.current()
        ? LucideIcon.Glyph.GIT_COMMIT : LucideIcon.Glyph.GIT;
    Label name = new Label(branch.name());
    name.getStyleClass().add("fx-branch-item-name");
    HBox.setHgrow(name, Priority.ALWAYS);

    HBox row = new HBox(8,
        LucideIcon.create(glyph, 14, "fx-branch-item-icon"), name);
    row.getStyleClass().add("fx-branch-item");
    if (branch.current()) {
      row.getStyleClass().add("fx-branch-item-current");
      Label current = new Label(I18n.get(I18nKeys.UI_GIT_CURRENT));
      current.getStyleClass().add("fx-branch-current");
      row.getChildren().add(current);
    }
    row.setAlignment(Pos.CENTER_LEFT);
    // 分支条目可点：补按下态；点非当前分支走切换确认
    FRows.install(row);
    row.setFocusTraversable(true);
    name.setMinWidth(0);
    name.setTooltip(new javafx.scene.control.Tooltip(branch.name()));
    row.setOnKeyPressed(event -> {
      var code = event.getCode();
      if (code == javafx.scene.input.KeyCode.ENTER || code == javafx.scene.input.KeyCode.SPACE) {
        selectBranch(branch);
        event.consume();
      } else if (code == javafx.scene.input.KeyCode.DOWN || code == javafx.scene.input.KeyCode.UP) {
        var siblings = ((VBox) row.getParent()).getChildren();
        int index = siblings.indexOf(row) + (code == javafx.scene.input.KeyCode.DOWN ? 1 : -1);
        if (index >= 0 && index < siblings.size()) { siblings.get(index).requestFocus(); }
        event.consume();
      }
    });
    row.setOnMouseClicked(event -> {
      if (event.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
        selectBranch(branch);
      }
    });
    return row;
  }

  /** 关闭浮层后通知应用层；当前分支不触发写操作。 */
  private void selectBranch(Branch branch) {
    branchPopover.hide();
    branchBar.requestFocus();
    if (!branch.current()) { onBranchSelected.accept(branch.name()); }
  }

  /** 更新错误摘要；空串恢复默认隐藏状态。 */
  public void showBranchError(String message) {
    branchError.setText(message);
    boolean visible = message != null && !message.isBlank();
    branchError.setVisible(visible);
    branchError.setManaged(visible);
  }

  /**
   * 选择分支回调。
   *
   * @param callback 回调
   */
  public void setOnBranchSelected(Consumer<String> callback) {
    onBranchSelected = callback == null ? branch -> {
    } : callback;
  }

  /**
   * 打开文件回调。
   *
   * @param callback 回调
   */
  public void setOnOpen(Consumer<String> callback) {
    onOpen = callback == null ? path -> {
    } : callback;
  }

  /**
   * 选中文件。
   *
   * @param path 路径
   */
  public void select(String path) {
    tree.select(path);
  }

  /**
   * 当前分支名。
   *
   * @return 分支名；没有工作区时为空串
   */
  public String branchName() {
    return branchName.getText();
  }

  /**
   * 文件树。
   *
   * @return 树
   */
  public FFileTree tree() {
    return tree;
  }

  /**
   * 空态图标（供面板空态复用）。
   *
   * @return 图标
   */
  public static javafx.scene.Node emptyIcon() {
    return LucideIcon.create(LucideIcon.Glyph.FOLDER, 24, "fx-panel-empty-icon");
  }
}
