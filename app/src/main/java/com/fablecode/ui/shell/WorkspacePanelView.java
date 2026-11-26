package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FFileTree;
import com.fablecode.ui.components.FShimmerLine;
import com.fablecode.ui.icon.LucideIcon;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.Node;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 左栏工作区文件树：只读浏览，双击文件打开页签。
 *
 * <p>分支切换入口已移到标题栏（{@link BranchSwitcherView}），这里只剩树本身；
 * 默认全折叠，展开状态由调用方传入或沿用当前视图状态，避免每次刷新都展开顶层。</p>
 */
public final class WorkspacePanelView extends VBox {

  /** 文件树。 */
  private final FFileTree tree = new FFileTree();

  /** 扫描 / 建树完成前的一行扫光占位。 */
  private final FShimmerLine loading = new FShimmerLine()
      .text(I18n.get(I18nKeys.UI_WORKSPACE_LOADING));

  /** 打开文件回调。 */
  private Consumer<String> onOpen = path -> {
  };

  /** 构造。 */
  public WorkspacePanelView() {
    getStyleClass().add("fx-workspace-view");
    tree.getStyleClass().add("fx-workspace-tree");
    VBox.setVgrow(tree, Priority.ALWAYS);
    // 图标按可见行懒创建：全量扫描后可能有上万个节点，不能为整棵树预建图标。
    tree.setIconFactory(WorkspacePanelView::iconFor);
    loading.setVisible(false);
    loading.setManaged(false);
    getChildren().addAll(loading, tree);

    tree.setOnOpen(path -> onOpen.accept(path));
  }

  /**
   * 切换加载占位：加载中隐藏树、只显示一行扫光文字。
   *
   * @param value true 显示占位
   */
  public void setLoading(boolean value) {
    loading.setVisible(value);
    loading.setManaged(value);
    tree.setVisible(!value);
    tree.setManaged(!value);
    if (value) {
      loading.start();
    } else {
      loading.stop();
    }
  }

  /**
   * 是否正在显示加载占位。
   *
   * @return true 表示加载中
   */
  public boolean isLoading() {
    return loading.isVisible();
  }

  /**
   * 装载文件（路径 + 标记字母）。
   *
   * @param files {path, mark} 列表；mark 为 M / A / D / U 或空
   */
  public void setFiles(List<String[]> files) {
    setWorkspace(files, List.of());
  }

  /**
   * 装载整个工作区：文件 + 目录；展开状态沿用当前视图（首次装载即全折叠）。
   *
   * @param files   {path, mark} 列表；mark 为 M / A / D / U 或空
   * @param folders 相对目录路径
   */
  public void setWorkspace(List<String[]> files, List<String> folders) {
    setWorkspace(files, folders, null, null);
  }

  /**
   * 装载整个工作区，可指定展开状态与选中文件。
   *
   * <p>目录必须单独给：空目录没有任何文件，只靠文件路径反推会让树比资源管理器少一层。</p>
   *
   * @param files           {path, mark} 列表；mark 为 M / A / D / U 或空
   * @param folders         相对目录路径
   * @param expandedFolders 需要展开的目录路径；{@code null} 表示沿用当前视图状态
   * @param selectedFile    要在树中选中的文件路径；{@code null} 表示沿用当前选择
   */
  public void setWorkspace(List<String[]> files, List<String> folders,
                           List<String> expandedFolders, String selectedFile) {
    FFileTree.ViewState state = tree.captureViewState();
    List<String> paths = new ArrayList<>(files == null ? 0 : files.size());
    List<FFileTree.Mark> marks = new ArrayList<>(files == null ? 0 : files.size());
    if (files != null) {
      for (String[] file : files) {
        if (file == null || file.length == 0 || file[0] == null || file[0].isBlank()) {
          continue;
        }
        paths.add(file[0]);
        marks.add(markOf(file.length > 1 ? file[1] : ""));
      }
    }
    List<String> expanded = expandedFolders != null
        ? expandedFolders
        : expandedPaths(state);
    // 全量工作区可能上万条：清空、加文件、加目录、排序、恢复展开包进一次刷新。
    tree.batch(() -> {
      tree.clear();
      tree.addFiles(paths, marks);
      tree.addFolders(folders);
      tree.sort();
      // addFolder 会把每个目录标成展开：先全部收起，再按记忆恢复，默认即全折叠。
      tree.collapseAll();
      for (String path : expanded) {
        tree.expanded(path, true);
      }
    });
    tree.select(selectedFile != null ? selectedFile : state.selectedPath());
    if (expandedFolders == null) {
      // 就地刷新保持滚动位置；首装载（调用方给了明确状态）不需要恢复旧滚动。
      tree.scrollTo(state.horizontal(), state.vertical());
    }
  }

  /**
   * 只更新文件标记：目录结构没变时避免重建整棵树。
   *
   * @param files {path, mark} 列表
   */
  public void setMarks(List<String[]> files) {
    java.util.Map<String, FFileTree.Mark> marks = new java.util.HashMap<>();
    if (files != null) {
      for (String[] file : files) {
        if (file == null || file.length == 0 || file[0] == null || file[0].isBlank()) {
          continue;
        }
        marks.put(file[0], markOf(file.length > 1 ? file[1] : ""));
      }
    }
    tree.applyMarks(marks);
  }

  /**
   * 补充空目录（真实扫描已返回目录；预览场景单独补充）。
   *
   * @param folders 相对目录路径
   */
  public void setFolders(List<String> folders) {
    if (folders == null || folders.isEmpty()) {
      return;
    }
    FFileTree.ViewState state = tree.captureViewState();
    tree.batch(() -> {
      tree.addFolders(folders);
      tree.sort();
    });
    tree.restoreViewState(state);
  }

  /** 视图状态里处于展开状态的目录。 */
  private static List<String> expandedPaths(FFileTree.ViewState state) {
    List<String> paths = new ArrayList<>();
    state.expanded().forEach((path, expanded) -> {
      if (expanded) {
        paths.add(path);
      }
    });
    return paths;
  }

  /**
   * 标记字母 → 树标记。
   *
   * @param mark 字母
   * @return 树标记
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
   * 目录 / 文件图标（按行懒创建）。
   */
  private static Node iconFor(FFileTree.Item item) {
    if (item.isDirectory()) {
      return LucideIcon.create(LucideIcon.Glyph.FOLDER, 16, "fx-tree-folder-icon");
    }
    boolean code = item.name().endsWith(".java") || item.name().endsWith(".properties");
    return LucideIcon.create(code ? LucideIcon.Glyph.FILE_CODE : LucideIcon.Glyph.FILE, 16,
        "fx-tree-file-icon");
  }

  /**
   * 全部展开（预览场景用）。
   */
  public void expandAll() {
    tree.expandAll();
  }

  /**
   * 全部折叠。
   */
  public void collapseAll() {
    tree.collapseAll();
  }

  /**
   * 文件树是否所有目录都已展开。
   *
   * @return true 表示没有仍收起的目录
   */
  public boolean allExpanded() {
    return tree.allExpanded();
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
