package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import java.util.List;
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

  /** 双击打开回调；列表单击只更新选中态。 */
  private Consumer<Session> onOpen = session -> {
  };

  /** 选中回调。 */
  private Consumer<Session> onSelect = session -> {
  };

  /** 当前选中 id。 */
  private String activeId;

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
    for (Session session : sessions) {
      list.getChildren().add(row(session));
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
   * 一行会话。
   */
  private Node row(Session session) {
    Label title = new Label(session.title());
    title.getStyleClass().add("fx-session-row-title");

    Label agent = new Label(session.agent());
    agent.getStyleClass().add("fx-session-row-meta");
    Label sep1 = separator();
    Label time = new Label(session.time());
    time.getStyleClass().add("fx-session-row-meta");
    Label sep2 = separator();
    Label state = new Label(I18n.get(session.state().labelKey()));
    state.getStyleClass().addAll("fx-session-row-state", "fx-session-row-state-"
        + session.state().styleSuffix());

    FFlex meta = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    meta.add(agent, sep1, time, sep2, state);

    VBox row = new VBox(2, title, meta);
    row.getStyleClass().add("fx-session-row");
    row.setUserData(session.id());
    // 会话历史行与文件树一致：单击只保留 hover / 选中背景，不显示 pressed 底色。
    row.setOnMouseClicked(event -> {
      if (event.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
      activeId = session.id();
      refreshSelection();
      onSelect.accept(session);
      if (event.getClickCount() == 2) onOpen.accept(session);
    });
    return row;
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
