package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 左栏会话列表（原型 {@code .sessions-view}）：标题 + Agent · 时间 · 状态。
 */
public final class SessionsPanelView extends VBox {

  /** 列表容器。 */
  private final VBox list = new VBox();

  /** 会话 id → 行节点，供就地更新（不重建整表、不动顺序与选中态）。 */
  private final Map<String, SessionRow> rows = new LinkedHashMap<>();

  /** 双击打开回调；列表单击只更新选中态。 */
  private Consumer<Session> onOpen = session -> {
  };

  /** 选中回调。 */
  private Consumer<Session> onSelect = session -> {
  };

  /** 当前选中 id。 */
  private String activeId;

  /** 行右键菜单：复用 FPopover，与页签右键菜单同一套外观。 */
  private final FPopover contextMenu = new FPopover().group("session-menu");

  /** 复制会话快照路径回调。 */
  private Consumer<Session> onCopySessionPath = session -> {
  };

  /**
   * 构造。
   */
  public SessionsPanelView() {
    getStyleClass().add("fx-sessions-view");
    list.getStyleClass().add("fx-session-list");
    FScrollPane scroll = FScrollPane.of(list).fitToWidth(true).verticalOnly();
    scroll.getStyleClass().add("fx-session-list-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);
    getChildren().add(scroll);
  }

  /**
   * 装载会话。
   *
   * @param sessions 会话
   */
  public void setSessions(List<Session> sessions) {
    list.getChildren().clear();
    rows.clear();
    for (Session session : sessions) {
      SessionRow row = new SessionRow(session);
      rows.put(session.id(), row);
      list.getChildren().add(row);
    }
    // 列表本身不替用户选第一行：没有打开的会话时，列表必须保持无选中态。
    // 当前会话由 Workbench 在页签激活 / 会话 id 回填时显式 select。
    if (activeId != null && sessions.stream().noneMatch(session -> activeId.equals(session.id()))) {
      activeId = null;
    }
    // setSessions 会重建节点，必须把已有 activeId 重新映射到新行。
    refreshSelection();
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
   * @param id    会话 id
   * @param next  最新状态；null 按 Ready 处理
   */
  public void updateState(String id, SessionState next) {
    SessionRow row = id == null ? null : rows.get(id);
    if (row != null) {
      row.updateState(next == null ? SessionState.IDLE : next);
    }
  }

  /**
   * 弹出会话行右键菜单。
   *
   * @param session 被右击的会话
   * @param anchor  锚点行节点（提供场景与承载层）
   * @param screenX 屏幕 x
   * @param screenY 屏幕 y
   */
  private void showContextMenu(Session session, Node anchor, double screenX, double screenY) {
    contextMenu.clear();
    contextMenu.addTitle(session.title());
    contextMenu.addItem(I18n.get(I18nKeys.UI_SESSION_COPY_SNAPSHOT_PATH),
        LucideIcon.create(LucideIcon.Glyph.COPY, 14, "fx-session-menu-icon"),
        () -> onCopySessionPath.accept(session));
    contextMenu.showAt(anchor, screenX, screenY);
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

  /** 一行会话，持有子 Label 以便就地刷新。 */
  private final class SessionRow extends VBox {

    /** 标题。 */
    private final Label title = new Label();

    /** Agent 名。 */
    private final Label agent = new Label();

    /** 相对时间。 */
    private final Label time = new Label();

    /** 运行状态。 */
    private final Label state = new Label();

    /** 该行最新的完整快照；单击 / 双击 / 右键必须读它，不能读构造时捕获的旧对象。 */
    private Session current;

    /**
     * 构造一行。
     *
     * @param session 会话
     */
    SessionRow(Session session) {
      super(2);
      title.getStyleClass().add("fx-session-row-title");
      agent.getStyleClass().add("fx-session-row-meta");
      time.getStyleClass().add("fx-session-row-meta");
      state.getStyleClass().add("fx-session-row-state");

      FFlex meta = FFlex.row().gap(6).align(FFlex.Align.CENTER);
      meta.add(agent, separator(), time, separator(), state);

      getChildren().addAll(title, meta);
      getStyleClass().add("fx-session-row");
      update(session);
      // 会话历史行与文件树一致：单击只保留 hover / 选中背景，不显示 pressed 底色。
      setOnMouseClicked(event -> {
        if (event.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
        Session latest = current;
        activeId = latest.id();
        refreshSelection();
        onSelect.accept(latest);
        if (event.getClickCount() == 2) onOpen.accept(latest);
      });
      // 右键：先选中该行，再弹出动作菜单。
      setOnContextMenuRequested(event -> {
        Session latest = current;
        activeId = latest.id();
        refreshSelection();
        showContextMenu(latest, this, event.getScreenX(), event.getScreenY());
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

    /** 只换状态文字与颜色；同步完整快照，保证双击 / 右键拿到最新状态。 */
    void updateState(SessionState next) {
      SessionState nextState = next == null ? SessionState.IDLE : next;
      if (current != null && current.state() != nextState) {
        current = new Session(current.id(), current.title(), current.agent(), current.time(), nextState);
      }
      state.setText(I18n.get(nextState.labelKey()));
      state.getStyleClass().removeAll("fx-session-row-state-idle", "fx-session-row-state-run",
          "fx-session-row-state-wait", "fx-session-row-state-error");
      state.getStyleClass().add("fx-session-row-state-" + nextState.styleSuffix());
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
   * 刷新选中态。
   */
  private void refreshSelection() {
    for (Node node : list.getChildren()) {
      node.getStyleClass().remove("fx-session-row-active");
      if (activeId != null && activeId.equals(node.getUserData())) {
        node.getStyleClass().add("fx-session-row-active");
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
   * 会话条数。
   *
   * @return 数量
   */
  public int count() {
    return list.getChildren().size();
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
