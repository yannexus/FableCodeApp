package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Branch;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FRows;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 标题栏分支切换器（原型 {@code .branch-bar} + {@code .branch-pop}）。
 *
 * <p>分支条从左侧 Workspace 面板移到标题栏项目名之后：只保留一枚紧凑按钮
 * （git 图标 + 分支名 + 脏标记 + 下拉箭头）和它的选择浮层；失败摘要不再撑高标题栏，
 * 改为浮层底部的警告行 + 按钮 tooltip，并给宿主一个回调用于应用内通知。</p>
 */
public final class BranchSwitcherView extends StackPane {

  /** 当前分支文本。 */
  private final Label branchName = new Label();

  /** 未提交标记。 */
  private final Label dirty = new Label("*");

  /** 分支按钮。 */
  private final FButton branchBar = new FButton();

  /** 分支选择浮层。 */
  private final FPopover branchPopover = new FPopover();

  /** 分支列表。 */
  private final List<Branch> branches = new ArrayList<>();

  /** 最近一次失败摘要；空串表示无。 */
  private String lastError = "";

  /** 选择分支回调（非当前分支被点击时触发）。 */
  private Consumer<String> onBranchSelected = branch -> {
  };

  /** 新建分支回调（浮层顶部入口被点击时触发）。 */
  private Runnable onCreateBranch = () -> {
  };

  /** 选中远程分支回调（参数为带远程前缀的全名）。 */
  private Consumer<String> onRemoteBranchSelected = ref -> {
  };

  /** 删除分支回调。 */
  private Consumer<Branch> onBranchDelete = branch -> {
  };

  /** 把当前分支合并进该分支的回调。 */
  private Consumer<Branch> onBranchMerge = branch -> {
  };

  /** 重命名分支回调。 */
  private Consumer<Branch> onBranchRename = branch -> {
  };

  /** 在分支指向的提交上创建 tag 回调。 */
  private Consumer<Branch> onCreateTag = branch -> {
  };

  /** 与当前分支比较的回调。 */
  private Consumer<Branch> onBranchCompare = branch -> {
  };

  /** 分支行右键菜单。 */
  private final FPopover branchMenu = new FPopover().group("branch-row-menu");

  /** 构造。 */
  public BranchSwitcherView() {
    getStyleClass().add("fx-title-branch-wrap");
    branchBar.getStyleClass().addAll("fx-branch-bar", "fx-title-branch");
    branchBar.setAlignment(Pos.CENTER_LEFT);
    // 分支条自身就是触发按钮：方向 / 位置 / 开关交给组件，内容展开前重建
    branchPopover.attach(branchBar, FPopover.Placement.BELOW)
        .onBeforeShow(this::rebuildBranchPopover);
    // 行右键菜单叠在浮层上：声明成同伴，按菜单里的项不会把分支浮层先关掉。
    branchPopover.companion(branchMenu);

    branchName.getStyleClass().add("fx-branch-name");
    branchName.setMinWidth(0);
    branchName.setMaxWidth(Double.MAX_VALUE);
    branchName.setTextOverrun(javafx.scene.control.OverrunStyle.CENTER_ELLIPSIS);
    dirty.getStyleClass().add("fx-branch-dirty");
    dirty.setVisible(false);
    dirty.setManaged(false);

    FFlex content = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    content.add(LucideIcon.create(LucideIcon.Glyph.GIT, 16, "fx-branch-icon"),
        branchName,
        dirty,
        LucideIcon.create(LucideIcon.Glyph.CHEVRON_DOWN, 16, "fx-branch-chevron"));
    FFlex.setGrow(branchName, 1);
    branchBar.setGraphic(content);
    // 标题栏 HBox 会把宿主拉满整条高度：用 StackPane 让按钮真正垂直居中（VBox 只会从顶部排）
    setAlignment(Pos.CENTER);
    getChildren().add(branchBar);
    // 首个 Git 快照到达前不占位：没有仓库时标题栏不该出现空分支按钮
    setVisible(false);
    setManaged(false);
  }

  /**
   * 分支按钮节点（标题栏直接放它）。
   *
   * @return 按钮
   */
  public FButton button() {
    return branchBar;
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
   * 应用 Git 快照：分支名与未提交标记。
   *
   * @param value 快照
   */
  public void setSnapshot(GitSnapshot value) {
    if (value == null) {
      return;
    }
    branchName.setText(value.branch().isBlank() ? I18n.get(I18nKeys.GIT_NO_REPO) : value.branch());
    branchName.setTooltip(new Tooltip(value.branch()));
    boolean repository = value.state() != WorkbenchModel.GitState.NO_REPO;
    setVisible(repository);
    setManaged(repository);
    boolean hasChanges = value.state() == WorkbenchModel.GitState.CHANGES
        && (!value.staged().isEmpty() || !value.unstaged().isEmpty() || !value.untracked().isEmpty());
    dirty.setVisible(hasChanges);
    dirty.setManaged(hasChanges);
  }

  /**
   * 切换失败摘要：标题栏放不下多行正文，改为 tooltip + 浮层底部的警告行。
   *
   * @param message 失败摘要；空串清除
   */
  public void showError(String message) {
    lastError = message == null ? "" : message;
    boolean visible = !lastError.isBlank();
    // 空串会把 tooltip 清掉（FButton.tooltip 对空值置 null），不会留下一个空的悬浮框
    branchBar.tooltip(visible ? lastError : "");
    branchBar.pseudoClassStateChanged(
        javafx.css.PseudoClass.getPseudoClass("danger"), visible);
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
   * 新建分支入口回调。
   *
   * @param callback 回调
   */
  public void setOnCreateBranch(Runnable callback) {
    onCreateBranch = callback == null ? () -> {
    } : callback;
  }

  /**
   * 选中远程分支回调（应用到服务层时再决定建跟踪分支还是切本地同名分支）。
   *
   * @param callback 回调；参数为 {@code origin/feature} 这样的全名
   */
  public void setOnRemoteBranchSelected(Consumer<String> callback) {
    onRemoteBranchSelected = callback == null ? ref -> {
    } : callback;
  }

  /**
   * 删除分支回调（本地 / 远程都在这里，由应用层按类型出确认框）。
   *
   * @param callback 回调
   */
  public void setOnBranchDelete(Consumer<Branch> callback) {
    onBranchDelete = callback == null ? branch -> {
    } : callback;
  }

  /**
   * 把当前分支合并进指定分支的回调。
   *
   * @param callback 回调
   */
  public void setOnBranchMerge(Consumer<Branch> callback) {
    onBranchMerge = callback == null ? branch -> {
    } : callback;
  }

  /**
   * 重命名本地分支的回调。
   *
   * @param callback 回调
   */
  public void setOnBranchRename(Consumer<Branch> callback) {
    onBranchRename = callback == null ? branch -> {
    } : callback;
  }

  /**
   * 注册「在此分支上创建 tag」回调（分支行右键菜单）。
   *
   * @param callback 回调；参数为右键的分支
   */
  public void setOnCreateTag(Consumer<Branch> callback) {
    onCreateTag = callback == null ? branch -> {
    } : callback;
  }

  /**
   * 注册分支比较回调。
   *
   * @param callback 回调；参数是右键的目标分支
   */
  public void setOnBranchCompare(Consumer<Branch> callback) {
    onBranchCompare = callback == null ? branch -> {
    } : callback;
  }

  /**
   * 分支行右键菜单（测试 / 高级样式用）。
   *
   * @return 菜单
   */
  FPopover rowMenu() {
    return branchMenu;
  }

  /**
   * 分支浮层（测试 / 高级样式用）。
   *
   * @return 浮层
   */
  FPopover popover() {
    return branchPopover;
  }

  /**
   * 当前分支名。
   *
   * @return 分支名；没有工作区时为空串
   */
  public String branchName() {
    return branchName.getText();
  }

  /** 重建分支浮层：搜索、列表与底部按键说明（失败摘要追加在底部）。 */
  private void rebuildBranchPopover() {
    branchPopover.clear();
    branchPopover.width(360);
    FTextField search = new FTextField();
    search.setPromptText(I18n.get(I18nKeys.UI_GIT_BRANCH_SEARCH));
    FFlex searchRow = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    searchRow.add(LucideIcon.create(LucideIcon.Glyph.SEARCH, 14, "fx-branch-search-icon"), search);
    searchRow.getStyleClass().add("fx-branch-search");
    FFlex.setGrow(search, 1);

    VBox list = new VBox();
    list.getStyleClass().add("fx-branch-list");
    fillBranchList(list, "");

    search.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
      if (event.getCode() == KeyCode.DOWN) {
        list.getChildren().stream().filter(Node::isFocusTraversable).findFirst()
            .ifPresent(Node::requestFocus);
        event.consume();
      }
    });
    Label foot = new Label(I18n.get(I18nKeys.UI_GIT_SWITCH_KEYS));
    foot.getStyleClass().add("fx-branch-foot");

    branchPopover.addNode(searchRow);
    branchPopover.addNode(createRow());
    branchPopover.addNode(list);
    if (!lastError.isBlank()) {
      Label error = new Label(lastError);
      error.getStyleClass().add("fx-branch-error");
      error.setWrapText(true);
      branchPopover.addNode(error);
    }
    branchPopover.addNode(foot);

    search.textProperty().addListener((obs, oldValue, value) -> {
      String needle = value == null ? "" : value.toLowerCase(Locale.ROOT);
      fillBranchList(list, needle);
    });
  }

  /**
   * 按搜索词重建分支列表：本地在前、远程在后，各带一个小分组标题。
   *
   * <p>分组标题不参与焦点；搜索命中为空时只留一行空态文案。</p>
   *
   * @param list   列表容器
   * @param needle 已小写化的搜索词；空串表示不过滤
   */
  private void fillBranchList(VBox list, String needle) {
    list.getChildren().clear();
    List<Branch> local = new ArrayList<>();
    List<Branch> remote = new ArrayList<>();
    for (Branch branch : branches) {
      if (branch.name().toLowerCase(Locale.ROOT).contains(needle)) {
        (branch.remote() ? remote : local).add(branch);
      }
    }
    addGroup(list, I18nKeys.UI_GIT_BRANCH_LOCAL, local);
    addGroup(list, I18nKeys.UI_GIT_BRANCH_REMOTE, remote);
    if (list.getChildren().isEmpty()) {
      Label empty = new Label(I18n.get(I18nKeys.UI_GIT_NO_BRANCHES));
      empty.getStyleClass().add("fx-branch-empty");
      list.getChildren().add(empty);
    }
  }

  /**
   * 追加一个分组：标题 + 该组分支行；组为空时整组不出现。
   *
   * @param list   列表容器
   * @param key    分组标题文案 key
   * @param values 该组分支
   */
  private void addGroup(VBox list, String key, List<Branch> values) {
    if (values.isEmpty()) {
      return;
    }
    Label title = new Label(I18n.get(key) + " \u00b7 " + values.size());
    title.getStyleClass().add("fx-branch-group");
    list.getChildren().add(title);
    for (Branch branch : values) {
      list.getChildren().add(branchRow(branch));
    }
  }

  /** 「新建分支」入口行：固定排在搜索框下方、分支列表上方，不参与搜索过滤。 */
  private Node createRow() {
    Label name = new Label(I18n.get(I18nKeys.UI_GIT_CREATE_ENTRY));
    name.getStyleClass().add("fx-branch-item-name");
    FFlex.setGrow(name, 1);

    FFlex row = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    row.add(LucideIcon.create(LucideIcon.Glyph.PLUS, 14, "fx-branch-item-icon"), name);
    row.getStyleClass().addAll("fx-branch-item", "fx-branch-create");
    FRows.install(row);
    row.setFocusTraversable(true);
    name.setMinWidth(0);
    row.setOnKeyPressed(event -> {
      KeyCode code = event.getCode();
      if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
        requestCreate();
        event.consume();
      } else if (code == KeyCode.DOWN || code == KeyCode.UP) {
        moveFocus(row, code == KeyCode.DOWN ? 1 : -1);
        event.consume();
      }
    });
    row.setOnMouseClicked(event -> {
      if (event.getButton() == MouseButton.PRIMARY) {
        requestCreate();
      }
    });
    return row;
  }

  /** 收起浮层后把「新建分支」交给应用层（名字输入与预检都在对话框里做）。 */
  private void requestCreate() {
    branchPopover.hide();
    branchBar.requestFocus();
    onCreateBranch.run();
  }

  /** 一条分支行。 */
  private Node branchRow(Branch branch) {
    LucideIcon.Glyph glyph = branch.remote()
        ? LucideIcon.Glyph.CLOUD
        : LucideIcon.Glyph.MONITOR;
    Label name = new Label(branch.name());
    name.getStyleClass().add("fx-branch-item-name");
    FFlex.setGrow(name, 1);

    FFlex row = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    row.add(LucideIcon.create(glyph, 14, "fx-branch-item-icon"), name);
    row.getStyleClass().add("fx-branch-item");
    if (branch.remote()) {
      row.getStyleClass().add("fx-branch-item-remote");
    }
    if (branch.current()) {
      row.getStyleClass().add("fx-branch-item-current");
      Label current = new Label(I18n.get(I18nKeys.UI_GIT_CURRENT));
      current.getStyleClass().add("fx-branch-current");
      row.getChildren().add(current);
    }
    // 分支条目可点：补按下态；点非当前分支走切换确认
    FRows.install(row);
    row.setFocusTraversable(true);
    name.setMinWidth(0);
    name.setTooltip(new Tooltip(branch.name()));
    row.setOnKeyPressed(event -> {
      KeyCode code = event.getCode();
      if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
        selectBranch(branch);
        event.consume();
      } else if (code == KeyCode.DOWN || code == KeyCode.UP) {
        moveFocus(row, code == KeyCode.DOWN ? 1 : -1);
        event.consume();
      }
    });
    row.setOnMouseClicked(event -> {
      if (event.getButton() == MouseButton.PRIMARY) {
        selectBranch(branch);
      } else if (event.getButton() == MouseButton.SECONDARY) {
        showBranchMenu(branch, event.getScreenX(), event.getScreenY());
        event.consume();
      }
    });
    return row;
  }

  /**
   * 在浮层里上下移动焦点，跳过分组标题这类不可聚焦节点。
   *
   * @param from  当前行
   * @param delta 方向（+1 向下，-1 向上）
   */
  private static void moveFocus(Node from, int delta) {
    if (!(from.getParent() instanceof VBox parent)) {
      return;
    }
    var siblings = parent.getChildren();
    int index = siblings.indexOf(from);
    for (int next = index + delta; next >= 0 && next < siblings.size(); next += delta) {
      if (siblings.get(next).isFocusTraversable()) {
        siblings.get(next).requestFocus();
        return;
      }
    }
  }

  /**
   * 分支行右键菜单：按分支类型给动作，不放点了没反应的禁用项。
   *
   * <p>当前分支不给删；远程分支不给「合并进来」（合并只作用于本地分支）；复制始终可用。</p>
   *
   * @param branch 分支
   * @param screenX 屏幕 x
   * @param screenY 屏幕 y
   */
  private void showBranchMenu(Branch branch, double screenX, double screenY) {
    // 不收起分支浮层：右键只是叠一层菜单，面板留在原地（同伴关系见构造器里的 companion）。
    fillBranchMenu(branch);
    branchMenu.showAt(branchBar, screenX, screenY);
  }

  /**
   * 按分支类型装填右键菜单（不显示；测试 / 高级样式用）。
   *
   * @param branch 分支
   * @return 菜单
   */
  FPopover rowMenuFor(Branch branch) {
    fillBranchMenu(branch);
    return branchMenu;
  }

  /** 装填右键菜单内容。 */
  private void fillBranchMenu(Branch branch) {
    branchMenu.clear();
    branchMenu.addTitle(branch.name());
    boolean local = !branch.remote();
    if (local && !branch.current()) {
      branchMenu.addItem(I18n.get(I18nKeys.UI_GIT_BRANCH_MENU_MERGE, branch.name()), null,
          () -> branchMerge(branch));
      branchMenu.addItem(I18n.get(I18nKeys.UI_GIT_BRANCH_MENU_COMPARE), null,
          () -> branchCompare(branch));
    }
    branchMenu.addItem(I18n.get(I18nKeys.UI_GIT_TAG_CREATE_ENTRY), null,
        () -> branchCreateTag(branch));
    if (local) {
      branchMenu.addItem(I18n.get(I18nKeys.UI_GIT_BRANCH_MENU_RENAME), null,
          () -> branchRename(branch));
    }
    branchMenu.addItem(I18n.get(I18nKeys.UI_GIT_BRANCH_MENU_COPY), null,
        () -> com.fablecode.ui.components.FileActions.copy(branch.name()));
    if (!branch.current()) {
      branchMenu.addSeparator();
      branchMenu.addItem(I18n.get(branch.remote()
              ? I18nKeys.UI_GIT_BRANCH_MENU_DELETE_REMOTE
              : I18nKeys.UI_GIT_BRANCH_MENU_DELETE), null,
          () -> branchDelete(branch));
    }
  }

  /** 收起浮层并把「合并当前分支进来」交给应用层。 */
  private void branchMerge(Branch branch) {
    branchPopover.hide();
    branchBar.requestFocus();
    onBranchMerge.accept(branch);
  }

  /** 收起浮层并把「与当前分支比较」交给应用层。 */
  private void branchCompare(Branch branch) {
    branchPopover.hide();
    branchBar.requestFocus();
    onBranchCompare.accept(branch);
  }

  /** 收起浮层并把删除请求交给应用层（确认框在那边）。 */
  private void branchDelete(Branch branch) {
    branchPopover.hide();
    branchBar.requestFocus();
    onBranchDelete.accept(branch);
  }

  /** 收起浮层并把重命名请求交给应用层（输入框在那边）。 */
  private void branchRename(Branch branch) {
    branchPopover.hide();
    branchBar.requestFocus();
    onBranchRename.accept(branch);
  }

  /** 收起浮层并把创建 tag 请求交给应用层（弹窗在那边）。 */
  private void branchCreateTag(Branch branch) {
    branchPopover.hide();
    branchBar.requestFocus();
    onCreateTag.accept(branch);
  }

  /** 关闭浮层后通知应用层；当前分支不触发写操作。 */
  private void selectBranch(Branch branch) {
    branchPopover.hide();
    branchBar.requestFocus();
    if (branch.current()) {
      return;
    }
    if (branch.remote()) {
      onRemoteBranchSelected.accept(branch.name());
    } else {
      onBranchSelected.accept(branch.name());
    }
  }
}
