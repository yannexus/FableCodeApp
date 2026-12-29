package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPulse;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FFlex;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * 左栏会话列表（原型 {@code .sessions-view}）：标题 + Agent · 时间 · 状态。
 *
 * <p>
 * 会话分两段：默认列表只放未归档会话；归档会话收在列表底部的「Archived」分组里，默认折叠，
 * 点分组头展开。归档只影响可见性，会话本身仍可打开、改名、取消归档或删除。
 * </p>
 *
 * <p>
 * 每行的右键菜单承载整理动作：复制快照路径、重命名、归档 / 取消归档、删除。菜单、双击打开与
 * 就地刷新都读 {@link SessionRow#current} 上的最新快照，不读构造时捕获的旧对象。
 * </p>
 *
 * <p>
 * 会话搜索收进头部按钮下方的浮动筛选浮层（与 Git 提交图筛选一致）：不占用列表的垂直空间，
 * 输入即时按标题 / Agent 过滤（含归档分组），结果直接显示在下方列表里；浮层收起后过滤继续生效，
 * 由浮层里的清空按钮或清空输入恢复完整列表。Esc 关闭浮层，列表获得焦点时支持
 * ↑ / ↓ / Home / End / Enter / Delete 键盘操作。
 * </p>
 */
public final class SessionsPanelView extends VBox {

  /** 未归档列表容器。 */
  private final VBox list = new VBox();

  /** 归档列表容器。 */
  private final VBox archivedList = new VBox();

  /** 归档分组（分组头 + 列表）。 */
  private final VBox archivedBox = new VBox();

  /** 归档分组标题（含条数）。 */
  private final Label archivedTitle = new Label();

  /** 归档分组折叠箭头。 */
  private final Node archivedChevron =
      LucideIcon.create(LucideIcon.Glyph.CHEVRON_RIGHT, 12, "fx-session-archived-chevron");

  /** 滚动容器：用于键盘导航时把选中行滚入视口。 */
  private final FScrollPane scroll;

  /** 头部搜索入口按钮：绑定浮动筛选浮层，避免搜索条常驻占用列表垂直空间。 */
  private final FButton searchTool = FButton.iconOnly(
      LucideIcon.create(LucideIcon.Glyph.SEARCH, 16, "fx-tool-icon"))
      .boxSize(24)
      .tooltip(I18n.get(I18nKeys.UI_SESSION_SEARCH));

  /** 浮动搜索浮层（与提交图筛选同一套交互：点按钮展开，点外部或 Esc 收起）。 */
  private final FPopover searchPopover = new FPopover().group("session-search").width(300);

  /** 浮动浮层内容：单行搜索框 + 清空按钮。 */
  private final VBox searchPanel = new VBox();

  /** 搜索输入框。 */
  private final FTextField searchField = new FTextField();

  /** 清空搜索过滤的图标按钮。 */
  private final FButton clearSearchButton = FButton.iconOnly(
      LucideIcon.create(LucideIcon.Glyph.BRUSH_CLEANING, 12, "fx-session-search-clear-icon"))
      .boxSize(24)
      .tooltip(I18n.get(I18nKeys.UI_SESSION_SEARCH_CLEAR));

  /** 搜索无结果提示（搜索生效且两端都没有匹配时显示）。 */
  private final Label searchEmpty = new Label(I18n.get(I18nKeys.UI_SESSION_SEARCH_NO_MATCH));

  /** 当前搜索关键字（去首尾空白）；空串表示不过滤。 */
  private String query = "";

  /** 开始搜索前的归档分组展开态；搜索清空时恢复，避免一次搜索永久改变分组状态。 */
  private boolean archivedExpandedBeforeSearch;

  /** 会话 id → 行节点（两段共用），供就地更新（不重建整表、不动顺序与选中态）。 */
  private final Map<String, SessionRow> rows = new LinkedHashMap<>();

  /** 当前未归档会话（重建两段时复用）。 */
  private List<Session> sessions = List.of();

  /** 当前归档会话。 */
  private List<Session> archivedSessions = List.of();

  /** 归档分组是否展开。 */
  private boolean archivedExpanded;

  /** 双击打开回调；列表单击只更新选中态。 */
  private Consumer<Session> onOpen = session -> {
  };

  /** 选中回调。 */
  private Consumer<Session> onSelect = session -> {
  };

  /** 当前选中 id。 */
  private String activeId;

  /** Ctrl / Shift 多选中的会话 id（保持点击顺序）。 */
  private final LinkedHashSet<String> multiSelectedIds = new LinkedHashSet<>();

  /** Shift 连续选择的起点 id（最近一次普通单击 / Ctrl 单击的行）。 */
  private String rangeAnchorId;

  /** 行右键菜单：复用 FPopover，与页签右键菜单同一套外观。 */
  private final FPopover contextMenu = new FPopover().group("session-menu");

  /** 复制会话快照路径回调。 */
  private Consumer<Session> onCopySessionPath = session -> {
  };

  /** 重命名回调。 */
  private Consumer<Session> onRename = session -> {
  };

  /** 删除回调。 */
  private Consumer<Session> onDelete = session -> {
  };

  /** 归档 / 取消归档回调（第二个参数为期望的归档态）。 */
  private BiConsumer<Session, Boolean> onArchivedChanged = (session, archived) -> {
  };

  /** 批量删除回调（返回 true 表示同步确认并执行，面板立即清空多选）；未设置时回退到逐条 {@link #onDelete}。 */
  private Function<List<Session>, Boolean> onDeleteMany;

  /** 批量归档 / 取消归档回调；未设置时回退到逐条 {@link #onArchivedChanged}。 */
  private BiConsumer<List<Session>, Boolean> onArchivedChangedMany;

  /**
   * 构造。
   */
  public SessionsPanelView() {
    getStyleClass().add("fx-sessions-view");
    list.getStyleClass().add("fx-session-list");
    archivedList.getStyleClass().add("fx-session-list");
    archivedTitle.getStyleClass().add("fx-session-archived-title");
    FFlex archivedHead = FFlex.row().gap(4).align(FFlex.Align.CENTER);
    archivedHead.add(archivedChevron, archivedTitle);
    archivedHead.getStyleClass().add("fx-session-archived-head");
    archivedHead.setCursor(Cursor.HAND);
    archivedHead.setOnMouseClicked(event -> {
      archivedExpanded = !archivedExpanded;
      applyArchivedExpansion();
    });
    archivedBox.getChildren().addAll(archivedHead, archivedList);
    archivedBox.getStyleClass().add("fx-session-archived");
    archivedBox.setVisible(false);
    archivedBox.setManaged(false);

    searchEmpty.getStyleClass().add("fx-session-search-empty");
    searchEmpty.setVisible(false);
    searchEmpty.setManaged(false);

    VBox content = new VBox(list, archivedBox, searchEmpty);
    scroll = FScrollPane.of(content).fitToWidth(true).verticalOnly();
    scroll.getStyleClass().add("fx-session-list-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);

    searchTool.getStyleClass().add("fx-session-search-tool");
    searchTool.setAccessibleText(I18n.get(I18nKeys.UI_SESSION_SEARCH));
    clearSearchButton.setAccessibleText(I18n.get(I18nKeys.UI_SESSION_SEARCH_CLEAR));
    clearSearchButton.setOnAction(event -> clearQuery());
    searchField.setPromptText(I18n.get(I18nKeys.UI_SESSION_SEARCH_PLACEHOLDER));
    searchField.setAccessibleText(I18n.get(I18nKeys.UI_SESSION_SEARCH));
    searchField.setMaxWidth(Double.MAX_VALUE);
    searchField.setMinWidth(0);
    HBox.setHgrow(searchField, Priority.ALWAYS);
    searchField.textProperty().addListener((obs, oldValue, newValue) -> applyQuery(newValue));
    searchField.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
      if (event.getCode() == KeyCode.DOWN) {
        requestFocus();
        moveActive(1);
        event.consume();
      } else if (event.getCode() == KeyCode.UP) {
        requestFocus();
        moveActive(-1);
        event.consume();
      } else if (event.getCode() == KeyCode.ENTER) {
        openActiveOrFirst();
        event.consume();
      }
    });

    HBox searchRow = new HBox(6,
        LucideIcon.create(LucideIcon.Glyph.SEARCH, 14, "fx-session-search-icon"),
        searchField, clearSearchButton);
    searchRow.setAlignment(Pos.CENTER_LEFT);
    searchPanel.getStyleClass().add("fx-session-search-panel");
    searchPanel.getChildren().add(searchRow);
    searchPopover.content(searchPanel);
    // 与提交图筛选浮层一致：浮层覆盖在列表上方，不参与会话列表布局；打开时聚焦并全选已有查询。
    searchPopover.onBeforeShow(() -> Platform.runLater(() -> {
      if (searchPopover.isShowing()) {
        searchField.requestFocus();
        searchField.selectAll();
      }
    }));
    searchPopover.attach(searchTool, FPopover.Placement.BELOW);

    getChildren().add(scroll);

    setFocusTraversable(true);
    addEventHandler(KeyEvent.KEY_PRESSED, this::handleListKey);
  }

  /**
   * 装载未归档会话。
   *
   * @param sessions 会话
   */
  public void setSessions(List<Session> sessions) {
    this.sessions = sessions == null ? List.of() : List.copyOf(sessions);
    rebuild();
  }

  /**
   * 装载归档会话；空列表时归档分组整段隐藏。
   *
   * @param archived 已归档会话
   */
  public void setArchivedSessions(List<Session> archived) {
    this.archivedSessions = archived == null ? List.of() : List.copyOf(archived);
    rebuild();
  }

  /**
   * 就地更新一行（agent / 状态 / 时间 / 标题），不改顺序、不改选中态。
   *
   * <p>供会话实时状态同步使用：状态高频变化，不能每次都走磁盘 IO 全量重建列表。
   * id 不在当前列表（页签已关 / 尚未写入索引）时 no-op。</p>
   *
   * @param id   会话 id
   * @param next 最新会话数据
   */
  public void update(String id, Session next) {
    SessionRow row = id == null ? null : rows.get(id);
    if (row != null) {
      row.update(next);
    }
  }

  /**
   * 只就地更新一行的状态，不动标题 / Agent / 时间与顺序。
   *
   * <p>列表状态是当前会话页的实时视图，不依赖会话索引缓存或 session id → 页签映射：
   * 即使两者暂时缺失，也不能把旧的 Running / Connecting 留在行上。</p>
   *
   * @param id   会话 id
   * @param next 最新状态；null 按 Ready 处理
   */
  public void updateState(String id, SessionState next) {
    SessionRow row = id == null ? null : rows.get(id);
    if (row != null) {
      row.updateState(next == null ? SessionState.IDLE : next);
    }
  }

  /**
   * 重新渲染两段列表，保留选中态与归档展开状态；有搜索关键字时只渲染匹配行。
   */
  private void rebuild() {
    rows.clear();
    list.getChildren().clear();
    archivedList.getChildren().clear();
    List<Session> visibleSessions = filtered(sessions);
    List<Session> visibleArchived = filtered(archivedSessions);
    for (Session session : visibleSessions) {
      addRow(session, false);
    }
    for (Session session : visibleArchived) {
      addRow(session, true);
    }
    boolean hasArchived = !visibleArchived.isEmpty();
    archivedBox.setVisible(hasArchived);
    archivedBox.setManaged(hasArchived);
    if (hasArchived) {
      archivedTitle.setText(I18n.get(I18nKeys.UI_SESSION_ARCHIVED, visibleArchived.size()));
      applyArchivedExpansion();
    }
    boolean noMatches = !query.isEmpty() && rows.isEmpty()
        && !(sessions.isEmpty() && archivedSessions.isEmpty());
    searchEmpty.setVisible(noMatches);
    searchEmpty.setManaged(noMatches);
    // 列表本身不替用户选第一行：没有打开的会话时，列表必须保持无选中态。
    // 当前会话由 Workbench 在页签激活 / 会话 id 回填时显式 select；搜索过滤隐藏当前行时不丢选中。
    if (activeId != null && !containsSession(activeId)) {
      activeId = null;
    }
    Iterator<String> selected = multiSelectedIds.iterator();
    while (selected.hasNext()) {
      if (!rows.containsKey(selected.next())) {
        selected.remove();
      }
    }
    if (rangeAnchorId != null && !rows.containsKey(rangeAnchorId)) {
      rangeAnchorId = null;
    }
    refreshSelection();
  }

  /** 按当前搜索关键字过滤会话：标题或 Agent 名包含关键字（大小写不敏感）。 */
  private List<Session> filtered(List<Session> source) {
    if (query.isEmpty()) {
      return source;
    }
    String needle = query.toLowerCase(Locale.ROOT);
    List<Session> out = new ArrayList<>();
    for (Session session : source) {
      String title = session.title() == null ? "" : session.title().toLowerCase(Locale.ROOT);
      String agent = session.agent() == null ? "" : session.agent().toLowerCase(Locale.ROOT);
      if (title.contains(needle) || agent.contains(needle)) {
        out.add(session);
      }
    }
    return out;
  }

  /** 会话是否仍在两端源列表中（不论是否被搜索过滤隐藏）。 */
  private boolean containsSession(String id) {
    for (Session session : sessions) {
      if (session.id().equals(id)) {
        return true;
      }
    }
    for (Session session : archivedSessions) {
      if (session.id().equals(id)) {
        return true;
      }
    }
    return false;
  }

  /**
   * 应用搜索关键字：更新过滤并重建可见行；首次输入时自动展开归档分组以便看到归档匹配。
   *
   * @param value 输入框文本
   */
  private void applyQuery(String value) {
    String next = value == null ? "" : value.strip();
    if (next.equals(query)) {
      return;
    }
    boolean opening = query.isEmpty() && !next.isEmpty();
    boolean closing = !query.isEmpty() && next.isEmpty();
    query = next;
    if (opening) {
      archivedExpandedBeforeSearch = archivedExpanded;
      if (!archivedSessions.isEmpty()) {
        archivedExpanded = true;
      }
    } else if (closing) {
      archivedExpanded = archivedExpandedBeforeSearch;
    }
    updateSearchIndicator();
    rebuild();
  }

  /** 清除搜索关键字并恢复完整会话列表；浮层保持打开，方便继续输入。 */
  private void clearQuery() {
    if (!searchField.getText().isEmpty()) {
      searchField.setText("");
      return;
    }
    if (!query.isEmpty()) {
      query = "";
      updateSearchIndicator();
      rebuild();
    }
  }

  /** 头部搜索入口在过滤生效时高亮，与提交图筛选按钮一致。 */
  private void updateSearchIndicator() {
    if (query.isEmpty()) {
      searchTool.getStyleClass().remove("filter-active");
    } else if (!searchTool.getStyleClass().contains("filter-active")) {
      searchTool.getStyleClass().add("filter-active");
    }
  }

  /**
   * 打开浮动搜索浮层并聚焦输入框；浮层不参与列表布局，不占用垂直空间。
   */
  public void openSearch() {
    if (!searchPopover.isShowing()) {
      searchPopover.open(searchTool, FPopover.Placement.BELOW);
    }
  }

  /**
   * 收起浮层并清空过滤条件，列表恢复完整内容（切换左面板 / 无会话时调用）。
   */
  public void closeSearch() {
    searchPopover.hide();
    clearQuery();
    query = "";
    updateSearchIndicator();
  }

  /**
   * 切换浮动搜索浮层显示状态（面板头部搜索按钮与测试入口）。
   */
  public void toggleSearch() {
    if (searchPopover.isShowing()) {
      searchPopover.hide();
    } else {
      openSearch();
    }
  }

  /**
   * 搜索浮层当前是否展开（验收用）。
   *
   * @return true 表示展开
   */
  boolean isSearchOpen() {
    return searchPopover.isShowing();
  }

  /**
   * 头部搜索入口按钮（Workbench 放进左面板头部）。
   *
   * @return 搜索按钮
   */
  FButton searchTool() {
    return searchTool;
  }

  /**
   * 搜索输入框（测试入口）。
   *
   * @return 输入框
   */
  FTextField searchField() {
    return searchField;
  }

  /**
   * 清空搜索过滤按钮（测试入口）。
   *
   * @return 清空按钮
   */
  FButton clearSearchButton() {
    return clearSearchButton;
  }

  /** 按顺序返回当前可见行（未归档列表 + 展开的归档列表）。 */
  private List<SessionRow> visibleRows() {
    List<SessionRow> result = new ArrayList<>();
    for (Node child : list.getChildren()) {
      if (child instanceof SessionRow row) {
        result.add(row);
      }
    }
    if (archivedList.isVisible()) {
      for (Node child : archivedList.getChildren()) {
        if (child instanceof SessionRow row) {
          result.add(row);
        }
      }
    }
    return result;
  }

  /** 列表键盘事件：方向键移动高亮，Enter 打开，Delete 删除，Esc 收起搜索 / 清空多选。 */
  private void handleListKey(KeyEvent event) {
    if (getScene() != null && getScene().getFocusOwner() instanceof TextInputControl) {
      return;
    }
    KeyCode code = event.getCode();
    if (code == KeyCode.DOWN) {
      moveActive(1);
      event.consume();
    } else if (code == KeyCode.UP) {
      moveActive(-1);
      event.consume();
    } else if (code == KeyCode.HOME) {
      moveActiveToEdge(true);
      event.consume();
    } else if (code == KeyCode.END) {
      moveActiveToEdge(false);
      event.consume();
    } else if (code == KeyCode.ENTER) {
      openActiveOrFirst();
      event.consume();
    } else if (code == KeyCode.DELETE) {
      deleteActive();
      event.consume();
    } else if (code == KeyCode.ESCAPE) {
      if (searchPopover.isShowing()) {
        searchPopover.hide();
      } else {
        clearMultiSelection();
      }
      event.consume();
    }
  }

  /** 按方向键在可见行之间移动高亮；没有高亮时从首行 / 末行开始。 */
  private void moveActive(int delta) {
    List<SessionRow> visible = visibleRows();
    if (visible.isEmpty()) {
      return;
    }
    int index = -1;
    for (int i = 0; i < visible.size(); i++) {
      SessionRow row = visible.get(i);
      if (row.current != null && row.current.id().equals(activeId)) {
        index = i;
        break;
      }
    }
    int next;
    if (index < 0) {
      next = delta >= 0 ? 0 : visible.size() - 1;
    } else {
      next = Math.max(0, Math.min(visible.size() - 1, index + delta));
    }
    highlightRow(visible.get(next));
  }

  /** Home / End 跳到首行或末行。 */
  private void moveActiveToEdge(boolean first) {
    List<SessionRow> visible = visibleRows();
    if (!visible.isEmpty()) {
      highlightRow(first ? visible.get(0) : visible.get(visible.size() - 1));
    }
  }

  /** 把某行设为键盘高亮：清空多选、滚动到可见并通知选择回调。 */
  private void highlightRow(SessionRow row) {
    if (row == null || row.current == null) {
      return;
    }
    rangeAnchorId = row.current.id();
    if (!multiSelectedIds.isEmpty()) {
      multiSelectedIds.clear();
    }
    activeId = row.current.id();
    refreshSelection();
    revealRow(row);
    onSelect.accept(row.current);
  }

  /** 打开当前高亮行；没有可见高亮时打开首个可见行。 */
  private void openActiveOrFirst() {
    SessionRow row = rowFor(activeId);
    if (row == null) {
      List<SessionRow> visible = visibleRows();
      if (visible.isEmpty()) {
        return;
      }
      row = visible.get(0);
    }
    if (row.current != null) {
      onOpen.accept(row.current);
    }
  }

  /** 删除当前多选或高亮行（走现有确认流程）。 */
  private void deleteActive() {
    if (!multiSelectedIds.isEmpty()) {
      deleteSessions(selectedSessions());
      return;
    }
    SessionRow row = rowFor(activeId);
    if (row == null) {
      List<SessionRow> visible = visibleRows();
      if (!visible.isEmpty()) {
        row = visible.get(0);
      }
    }
    if (row != null && row.current != null) {
      deleteSessions(List.of(row.current));
    }
  }

  /** 按 id 取可见行；被搜索过滤隐藏时返回 null。 */
  private SessionRow rowFor(String id) {
    return id == null ? null : rows.get(id);
  }

  /** 把行滚动到视口内，供键盘导航使用。 */
  private void revealRow(SessionRow row) {
    if (row == null || row.getScene() == null || scroll.getViewportBounds() == null) {
      return;
    }
    double viewportHeight = scroll.getViewportBounds().getHeight();
    double contentHeight = scroll.getContent().getLayoutBounds().getHeight();
    double range = contentHeight - viewportHeight;
    if (viewportHeight <= 0 || range <= 0) {
      return;
    }
    Bounds bounds = scroll.getContent().sceneToLocal(row.localToScene(row.getBoundsInLocal()));
    double offset = scroll.getVvalue() * range;
    if (bounds.getMinY() < offset) {
      scroll.setVvalue(Math.max(0, Math.min(1, bounds.getMinY() / range)));
    } else if (bounds.getMaxY() > offset + viewportHeight) {
      scroll.setVvalue(Math.max(0, Math.min(1, (bounds.getMaxY() - viewportHeight) / range)));
    }
  }

  /**
   * 建一行并挂到对应段落。
   *
   * @param session  会话
   * @param archived 是否属于归档段
   */
  private void addRow(Session session, boolean archived) {
    SessionRow row = new SessionRow(session, archived);
    rows.put(session.id(), row);
    (archived ? archivedList : list).getChildren().add(row);
  }

  /**
   * 应用归档分组展开状态：箭头旋转、列表显隐。
   */
  private void applyArchivedExpansion() {
    archivedChevron.setRotate(archivedExpanded ? 90 : 0);
    archivedList.setVisible(archivedExpanded);
    archivedList.setManaged(archivedExpanded);
    // 折叠时行节点仍留在场景里（只是父容器不可见），必须显式通知行内呼吸停表。
    for (Node child : archivedList.getChildren()) {
      if (child instanceof SessionRow row) {
        row.setListShown(archivedExpanded);
      }
    }
  }

  /**
   * 弹出会话行右键菜单。
   *
   * @param session  被右击的会话
   * @param archived 该行是否在归档段
   * @param anchor   锚点行节点（提供场景与承载层）
   * @param screenX  屏幕 x
   * @param screenY  屏幕 y
   */
  private void showContextMenu(Session session, boolean archived, Node anchor,
      double screenX, double screenY) {
    contextMenu.clear();
    List<Session> targets = multiSelectedIds.size() > 1
        && multiSelectedIds.contains(session.id()) ? selectedSessions() : List.of(session);
    boolean multi = targets.size() > 1;
    if (multi) {
      contextMenu.addTitle(I18n.get(I18nKeys.UI_SESSION_MULTI_SELECTED, targets.size()));
      boolean anyUnarchived = targets.stream().anyMatch(target -> !isArchived(target));
      boolean anyArchived = targets.stream().anyMatch(this::isArchived);
      if (anyUnarchived) {
        contextMenu.addItem(I18n.get(I18nKeys.UI_SESSION_ARCHIVE), null,
            () -> archiveSessions(targets, true));
      }
      if (anyArchived) {
        contextMenu.addItem(I18n.get(I18nKeys.UI_SESSION_UNARCHIVE), null,
            () -> archiveSessions(targets, false));
      }
      contextMenu.addSeparator();
      contextMenu.addItem(I18n.get(I18nKeys.UI_SESSION_DELETE), null,
          () -> deleteSessions(targets));
      contextMenu.showAt(anchor, screenX, screenY);
      return;
    }
    contextMenu.addTitle(session.title());
    contextMenu.addItem(I18n.get(I18nKeys.UI_SESSION_COPY_SNAPSHOT_PATH),
        null, () -> onCopySessionPath.accept(session));
    contextMenu.addSeparator();
    contextMenu.addItem(I18n.get(I18nKeys.UI_SESSION_RENAME), null,
        () -> onRename.accept(session));
    contextMenu.addItem(I18n.get(archived ? I18nKeys.UI_SESSION_UNARCHIVE : I18nKeys.UI_SESSION_ARCHIVE),
        null, () -> archiveSessions(targets, !archived));
    contextMenu.addSeparator();
    contextMenu.addItem(I18n.get(I18nKeys.UI_SESSION_DELETE), null,
        () -> deleteSessions(targets));
    contextMenu.showAt(anchor, screenX, screenY);
  }

  /** 当前多选中的会话列表；按点击顺序返回仍存在的行。 */
  private List<Session> selectedSessions() {
    List<Session> selected = new ArrayList<>();
    for (String id : multiSelectedIds) {
      SessionRow row = rows.get(id);
      if (row != null && row.current != null) {
        selected.add(row.current);
      }
    }
    return selected;
  }

  /** 会话是否位于归档分组。 */
  private boolean isArchived(Session session) {
    SessionRow row = session == null ? null : rows.get(session.id());
    return row != null && row.archived;
  }

  /** 清空多选并刷新高亮；异步确认的批量操作在用户确认执行后由调用方调用。 */
  public void clearMultiSelection() {
    if (multiSelectedIds.isEmpty()) {
      return;
    }
    multiSelectedIds.clear();
    refreshSelection();
  }

  /** 切换某行的多选状态。 */
  private void toggleMultiSelection(String id) {
    rangeAnchorId = id;
    if (!multiSelectedIds.add(id)) {
      multiSelectedIds.remove(id);
    }
    refreshSelection();
  }

  /**
   * Shift 连续选择：以最近一次单击行为锚点，选中两行之间的全部会话（跨未归档 / 归档分段）。
   *
   * @param targetId 目标行 id
   * @param additive true 表示保留已有选择（Ctrl+Shift）
   */
  private void extendSelectionTo(String targetId, boolean additive) {
    if (rangeAnchorId == null || !rows.containsKey(rangeAnchorId)) {
      rangeAnchorId = targetId;
      if (!additive) {
        clearMultiSelection();
      }
      multiSelectedIds.add(targetId);
      refreshSelection();
      return;
    }
    List<String> order = new ArrayList<>(rows.keySet());
    int anchorIndex = order.indexOf(rangeAnchorId);
    int targetIndex = order.indexOf(targetId);
    if (anchorIndex < 0 || targetIndex < 0) {
      return;
    }
    int from = Math.min(anchorIndex, targetIndex);
    int to = Math.max(anchorIndex, targetIndex);
    if (!additive) {
      multiSelectedIds.clear();
    }
    for (int index = from; index <= to; index++) {
      multiSelectedIds.add(order.get(index));
    }
    refreshSelection();
  }

  /**
   * 删除所选（单条走原有回调，多条优先批量回调）。
   *
   * <p>批量回调返回 true 表示已同步确认并执行，面板立即清空多选；返回 false 表示进入异步确认
   * （例如弹出确认框），取消时保留多选高亮，确认执行后由调用方调用 {@link #clearMultiSelection()}。</p>
   */
  private void deleteSessions(List<Session> targets) {
    List<Session> snapshot = List.copyOf(targets);
    rangeAnchorId = null;
    if (onDeleteMany != null) {
      if (Boolean.TRUE.equals(onDeleteMany.apply(snapshot))) {
        clearMultiSelection();
      }
      return;
    }
    try {
      for (Session target : snapshot) {
        onDelete.accept(target);
      }
    } finally {
      clearMultiSelection();
    }
  }

  /** 归档 / 取消归档所选。 */
  private void archiveSessions(List<Session> targets, boolean archived) {
    List<Session> snapshot = List.copyOf(targets);
    rangeAnchorId = null;
    clearMultiSelection();
    if (onArchivedChangedMany != null) {
      onArchivedChangedMany.accept(snapshot, archived);
    } else {
      for (Session target : snapshot) {
        onArchivedChanged.accept(target, archived);
      }
    }
  }

  /**
   * 注册「复制会话快照路径」回调。
   *
   * @param callback 回调
   */
  public void setOnCopySessionPath(Consumer<Session> callback) {
    onCopySessionPath = callback == null ? session -> {
    } : callback;
  }

  /**
   * 注册重命名回调。
   *
   * @param callback 回调
   */
  public void setOnRename(Consumer<Session> callback) {
    onRename = callback == null ? session -> {
    } : callback;
  }

  /**
   * 注册删除回调。
   *
   * @param callback 回调
   */
  public void setOnDelete(Consumer<Session> callback) {
    onDelete = callback == null ? session -> {
    } : callback;
  }

  /**
   * 注册批量删除回调；多选删除时整批交给调用方确认一次。
   *
   * <p>回调返回 true 表示已同步确认并执行，面板立即清空多选；返回 false 表示异步确认，
   * 多选保留到调用方确认执行后调用 {@link #clearMultiSelection()}。</p>
   *
   * @param callback 回调；null 表示退回逐条 {@link #setOnDelete}
   */
  public void setOnDeleteMany(Function<List<Session>, Boolean> callback) {
    onDeleteMany = callback;
  }

  /**
   * 注册归档 / 取消归档回调。
   *
   * @param callback 回调；第二个参数为期望的归档态
   */
  public void setOnArchivedChanged(BiConsumer<Session, Boolean> callback) {
    onArchivedChanged = callback == null ? (session, archived) -> {
    } : callback;
  }

  /**
   * 注册批量归档 / 取消归档回调；未设置时退回逐条 {@link #setOnArchivedChanged}。
   *
   * @param callback 回调；第二个参数为期望的归档态
   */
  public void setOnArchivedChangedMany(BiConsumer<List<Session>, Boolean> callback) {
    onArchivedChangedMany = callback;
  }

  /** 一行会话，持有子 Label 以便就地刷新。 */
  /** 状态圆点直径：比会话头状态点略大，保证 125% / 150% 缩放下呼吸动效足够清晰。 */
  private static final double STATE_DOT_SIZE = 8;

  /** 会话列表中的一个可点击行：标题在上、Agent / 时间 / 状态在下。 */
  private final class SessionRow extends VBox {

    /** 标题。 */
    private final Label title = new Label();

    /** Agent 名。 */
    private final Label agent = new Label();

    /** 相对时间。 */
    private final Label time = new Label();

    /** 运行状态。 */
    private final Label state = new Label();

    /** 状态圆点：与会话头状态点同语义；运行中由呼吸动效表达，文字保持常亮。 */
    private final Region stateDot = new Region();

    /** 状态圆点呼吸（只在 RUNNING 且行可见时运行）。 */
    private final FPulse statePulse;

    /** 当前已落地的状态；用于避免 150ms 节流同步反复重启呼吸。 */
    private SessionState shownState;

    /** 该行所在列表当前是否可见（归档分组折叠时为 false）。 */
    private boolean listShown = true;

    /** 该行是否属于归档段。 */
    private final boolean archived;

    /** 该行最新的完整快照；单击 / 双击 / 右键必须读它，不能读构造时捕获的旧对象。 */
    private Session current;

    /**
     * 构造一行。
     *
     * @param session  会话
     * @param archived 是否属于归档段
     */
    SessionRow(Session session, boolean archived) {
      super(2);
      this.archived = archived;
      title.getStyleClass().add("fx-session-row-title");
      agent.getStyleClass().add("fx-session-row-meta");
      time.getStyleClass().add("fx-session-row-meta");
      state.getStyleClass().add("fx-session-row-state");
      stateDot.getStyleClass().add("fx-session-row-dot");
      stateDot.setMinSize(STATE_DOT_SIZE, STATE_DOT_SIZE);
      stateDot.setPrefSize(STATE_DOT_SIZE, STATE_DOT_SIZE);
      stateDot.setMaxSize(STATE_DOT_SIZE, STATE_DOT_SIZE);
      // 6px 小点 + 1↔0.70 的默认幅度在 125% 缩放下几乎看不出呼吸；放大到 8px，
      // 用更快的周期和 1↔0.20 的大幅度明暗落差，运行中的行一眼能分辨。
      statePulse = new FPulse(stateDot, Duration.millis(900), 0.20);
      // 归档行默认随归档分组折叠，等 applyArchivedExpansion 按实际展开态同步。
      listShown = !archived;

      FFlex stateBox = FFlex.row().gap(4).align(FFlex.Align.CENTER);
      stateBox.add(stateDot, state);
      FFlex meta = FFlex.row().gap(6).align(FFlex.Align.CENTER);
      meta.add(agent, separator(), time, separator(), stateBox);

      getChildren().addAll(title, meta);
      getStyleClass().add("fx-session-row");
      if (archived) {
        getStyleClass().add("fx-session-row-archived");
      }
      update(session);
      // 会话历史行与文件树一致：单击只保留 hover / 选中背景，不显示 pressed 底色。
      setOnMouseClicked(event -> {
        if (event.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
        SessionsPanelView.this.requestFocus();
        Session latest = current;
        if (event.isShiftDown()) {
          if (event.getClickCount() == 1) {
            extendSelectionTo(latest.id(), event.isControlDown());
          }
          return;
        }
        if (event.isControlDown()) {
          if (event.getClickCount() == 1) {
            toggleMultiSelection(latest.id());
          }
          return;
        }
        rangeAnchorId = latest.id();
        clearMultiSelection();
        activeId = latest.id();
        refreshSelection();
        onSelect.accept(latest);
        if (event.getClickCount() == 2) onOpen.accept(latest);
      });
      // 右键：点在多选集合外时重置为单选该行，再弹出对应菜单。
      setOnContextMenuRequested(event -> {
        Session latest = current;
        if (!multiSelectedIds.contains(latest.id())) {
          multiSelectedIds.clear();
          rangeAnchorId = latest.id();
          activeId = latest.id();
          refreshSelection();
        }
        showContextMenu(latest, archived, this, event.getScreenX(), event.getScreenY());
        event.consume();
      });
    }

    /**
     * 就地刷新四个字段与状态样式类。
     *
     * @param session 最新会话数据
     */
    void update(Session session) {
      current = session;
      title.setText(session.title());
      agent.setText(session.agent());
      time.setText(session.time());
      updateState(session.state());
      setUserData(session.id());
    }

    /** 只换状态文字、圆点颜色与呼吸；同步完整快照，保证双击 / 右键拿到最新状态。 */
    void updateState(SessionState next) {
      SessionState nextState = next == null ? SessionState.IDLE : next;
      if (current != null && current.state() != nextState) {
        current = new Session(current.id(), current.title(), current.agent(), current.time(), nextState);
      }
      if (nextState == shownState) {
        return;
      }
      shownState = nextState;
      state.setText(I18n.get(nextState.labelKey()));
      state.getStyleClass().removeAll("fx-session-row-state-idle", "fx-session-row-state-run",
          "fx-session-row-state-wait", "fx-session-row-state-error");
      state.getStyleClass().add("fx-session-row-state-" + nextState.styleSuffix());
      stateDot.getStyleClass().removeAll("fx-session-row-dot-idle", "fx-session-row-dot-run",
          "fx-session-row-dot-wait", "fx-session-row-dot-error");
      stateDot.getStyleClass().add("fx-session-row-dot-" + nextState.styleSuffix());
      syncPulse();
    }

    /**
     * 设置该行所在列表是否可见（归档分组折叠 / 展开）。
     *
     * <p>FPulse 只看目标节点自身的 scene / visible，父容器隐藏时它仍会空转，
     * 所以折叠状态必须由列表显式传进来。</p>
     *
     * @param shown true 表示该行当前可见
     */
    void setListShown(boolean shown) {
      if (listShown == shown) {
        return;
      }
      listShown = shown;
      syncPulse();
    }

    /** 只有运行中且行可见时呼吸；其余状态静止（文字始终不参与动效）。 */
    private void syncPulse() {
      statePulse.setActive(shownState == SessionState.RUNNING && listShown);
    }

    /**
     * 该行状态点呼吸是否在跑（验收用）。
     *
     * @return true 表示正在播放
     */
    boolean isPulsing() {
      return statePulse.isRunning();
    }
  }

  /**
   * 分隔点。
   */
  private static Label separator() {
    Label label = new Label("\u00b7");
    label.getStyleClass().add("fx-session-row-sep");
    return label;
  }

  /**
   * 刷新选中态（两段一起刷）。
   */
  private void refreshSelection() {
    for (SessionRow row : rows.values()) {
      row.getStyleClass().removeAll("fx-session-row-active", "fx-session-row-selected");
      String id = (String) row.getUserData();
      if (activeId != null && activeId.equals(id)) {
        row.getStyleClass().add("fx-session-row-active");
      }
      if (id != null && multiSelectedIds.contains(id)) {
        row.getStyleClass().add("fx-session-row-selected");
      }
    }
  }

  /**
   * 选中会话。
   *
   * @param id 会话 id
   */
  public void select(String id) {
    activeId = id;
    refreshSelection();
  }

  /**
   * 选择回调。
   *
   * @param callback 回调
   */
  /** 注册双击打开回调。 */
  public void setOnOpen(Consumer<Session> callback) {
    onOpen = callback == null ? session -> {
    } : callback;
  }

  /**
   * 注册单击选择回调。
   *
   * @param callback 选择回调
   */
  public void setOnSelect(Consumer<Session> callback) {
    onSelect = callback == null ? session -> {
    } : callback;
  }

  /**
   * 某行状态点的呼吸是否在运行（验收用）。
   *
   * @param id 会话 id
   * @return true 表示该行正在呼吸
   */
  boolean isRowPulsing(String id) {
    SessionRow row = id == null ? null : rows.get(id);
    return row != null && row.isPulsing();
  }

  /**
   * 会话条数（未归档 + 归档）。
   *
   * @return 数量
   */
  public int count() {
    return sessions.size() + archivedSessions.size();
  }

  /**
   * 是否有任何会话（含归档）；没有时左栏应显示空态。
   *
   * @return true 表示列表非空
   */
  public boolean hasSessions() {
    return !sessions.isEmpty() || !archivedSessions.isEmpty();
  }

  /**
   * 空态节点（原型 {@code .panel-empty}）。
   *
   * @return 节点
   */
  public static Node emptyState() {
    Node icon = LucideIcon.create(LucideIcon.Glyph.MESSAGE, 24, "fx-panel-empty-icon");
    Label title = new Label(I18n.get(I18nKeys.SESSIONS_EMPTY_TITLE));
    title.getStyleClass().add("fx-panel-empty-title");
    Label body = new Label(I18n.get(I18nKeys.SESSIONS_EMPTY_BODY));
    body.getStyleClass().add("fx-panel-empty-body");
    body.setWrapText(true);
    body.setMaxWidth(196);
    VBox box = new VBox(6, icon, title, body);
    box.getStyleClass().add("fx-panel-empty");
    box.setAlignment(Pos.CENTER);
    return box;
  }
}
