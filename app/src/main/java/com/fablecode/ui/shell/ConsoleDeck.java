package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.layout.FFlex;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 抽屉 Console 页签的多会话宿主：顶部会话标签条（Console 1 / Console 2 … + 新建按钮），
 * 下面堆叠多个独立的 {@link WorkbenchConsoleView}，每个会话有自己的输出、历史、进程与滚动位置。
 *
 * <p>「Run in Console」会新开一个会话执行脚本，不打断正在运行的旧会话；关闭最后一个会话时
 * 自动补一个空控制台，保证 Console 页签始终可用。</p>
 */
final class ConsoleDeck {

  /** 工作区目录来源。 */
  private final Supplier<Path> workspaceSupplier;

  /** 控制台偏好来源。 */
  private final Supplier<AppSettings.Console> consoleSettingsSupplier;

  /** 文本选区键位匹配器。 */
  private final FTextSelection.KeyMatcher keyMatcher;

  /** 根节点。 */
  private final VBox root = new VBox();

  /** 会话标签条。 */
  private final FFlex sessionBar = FFlex.row().gap(2).align(FFlex.Align.CENTER);

  /** 会话内容堆叠。 */
  private final StackPane stack = new StackPane();

  /** 新建会话按钮（始终排在标签条末尾）。 */
  private final FButton addButton;

  /** 按打开顺序排列的会话。 */
  private final List<Session> sessions = new ArrayList<>();

  /** 下一个会话编号（只增不减，避免关闭后重名）。 */
  private int nextNumber = 1;

  /** 当前选中的会话。 */
  private Session active;

  /** 单个控制台会话。 */
  private static final class Session {
    private int number;
    private Button tab;
    private HBox stripItem;
    private WorkbenchConsoleView view;
    private Node node;
  }

  /**
   * 构造。
   *
   * @param workspaceSupplier       工作区目录来源
   * @param consoleSettingsSupplier 控制台偏好来源
   * @param keyMatcher              选区键位匹配器，可为 null
   */
  ConsoleDeck(Supplier<Path> workspaceSupplier,
              Supplier<AppSettings.Console> consoleSettingsSupplier,
              FTextSelection.KeyMatcher keyMatcher) {
    this.workspaceSupplier = workspaceSupplier;
    this.consoleSettingsSupplier = consoleSettingsSupplier;
    this.keyMatcher = keyMatcher;
    addButton = FButton.iconOnly(FIcon.of(LucideIcon.Glyph.PLUS, "fx-console-session-add-icon"));
    addButton.getStyleClass().add("fx-console-session-add");
    addButton.tooltip(I18n.get(I18nKeys.UI_CONSOLE_NEW_SESSION));
    addButton.setAccessibleText(I18n.get(I18nKeys.UI_CONSOLE_NEW_SESSION));
    addButton.setOnAction(event -> newSession());
  }

  /**
   * 构建并返回会话宿主节点。
   *
   * @return 抽屉 Console 页签节点
   */
  Node build() {
    root.getStyleClass().add("fx-console-deck");
    sessionBar.getStyleClass().add("fx-console-session-bar");
    sessionBar.add(addButton);
    VBox.setVgrow(stack, Priority.ALWAYS);
    root.getChildren().addAll(sessionBar, stack);
    if (sessions.isEmpty()) {
      Session first = createSession();
      selectSession(first);
    }
    return root;
  }

  /** 新建并选中一个空控制台会话。 */
  void newSession() {
    selectSession(createSession());
  }

  /**
   * 新开一个会话并执行命令（供文件树 / 页签「Run in Console」调用）。
   *
   * @param command 已组装好的 Shell 命令
   */
  void runInNewSession(String command) {
    Session session = createSession();
    selectSession(session);
    session.view.refreshWorkspace();
    session.view.runExternalCommand(command);
    session.view.focusInput();
  }

  /** 刷新所有会话的提示符工作目录。 */
  void refreshWorkspace() {
    for (Session session : sessions) {
      session.view.refreshWorkspace();
    }
  }

  /** 聚焦当前会话输入框。 */
  void focusInput() {
    if (active != null) {
      active.view.focusInput();
    }
  }

  /**
   * 应用控制台偏好到全部会话。
   *
   * @param next 新偏好
   */
  void applySettings(AppSettings.Console next) {
    for (Session session : sessions) {
      session.view.applySettings(next);
    }
  }

  /** 应用退出：终止所有会话里的活跃进程。 */
  void close() {
    for (Session session : sessions) {
      session.view.close();
    }
  }

  /** 当前会话数量（测试用）。 */
  int sessionCount() {
    return sessions.size();
  }

  /** 当前会话视图（测试用）。 */
  WorkbenchConsoleView activeView() {
    return active == null ? null : active.view;
  }

  /** 新建一个会话节点并挂进堆叠区（尚未选中）。 */
  private Session createSession() {
    Session session = new Session();
    session.number = nextNumber++;
    session.view = new WorkbenchConsoleView(workspaceSupplier, consoleSettingsSupplier);
    session.view.setKeyMatcher(keyMatcher);
    session.node = session.view.build();
    session.node.setManaged(false);
    session.node.setVisible(false);
    stack.getChildren().add(session.node);

    Button tab = new Button(I18n.get(I18nKeys.UI_CONSOLE_SESSION, session.number));
    tab.getStyleClass().add("fx-console-session-tab");
    tab.setFocusTraversable(false);
    tab.setOnAction(event -> selectSession(session));
    Button close = new Button("\u00d7");
    close.getStyleClass().add("fx-console-session-close");
    close.setFocusTraversable(false);
    close.setAccessibleText(I18n.get(I18nKeys.UI_CONSOLE_CLOSE_SESSION));
    close.setOnAction(event -> closeSession(session));
    HBox item = new HBox(tab, close);
    item.getStyleClass().add("fx-console-session-item");
    item.setAlignment(Pos.CENTER);
    session.tab = tab;
    session.stripItem = item;
    sessions.add(session);
    int insertAt = Math.max(0, sessionBar.getChildren().indexOf(addButton));
    sessionBar.getChildren().add(insertAt, item);
    updateTabs();
    return session;
  }

  /** 选中指定会话：只显示它的内容节点，并刷新标签条选中态。 */
  private void selectSession(Session session) {
    if (session == null || !sessions.contains(session)) {
      return;
    }
    active = session;
    for (Session candidate : sessions) {
      boolean selected = candidate == session;
      candidate.node.setVisible(selected);
      candidate.node.setManaged(selected);
    }
    updateTabs();
    session.view.focusInput();
  }

  /** 关闭会话：结束其活跃进程；若关闭的是当前会话则切到相邻会话，空时补新会话。 */
  private void closeSession(Session session) {
    if (session == null || !sessions.contains(session)) {
      return;
    }
    int index = sessions.indexOf(session);
    boolean wasActive = session == active;
    sessions.remove(session);
    stack.getChildren().remove(session.node);
    sessionBar.getChildren().remove(session.stripItem);
    session.view.close();
    if (sessions.isEmpty()) {
      Session replacement = createSession();
      selectSession(replacement);
      return;
    }
    updateTabs();
    if (wasActive) {
      selectSession(sessions.get(Math.min(index, sessions.size() - 1)));
    }
  }

  /** 刷新标签文字选中态与关闭按钮显隐（仅剩一个会话时不显示关闭）。 */
  private void updateTabs() {
    boolean canClose = sessions.size() > 1;
    for (Session session : sessions) {
      session.tab.getStyleClass().remove("on");
      if (session == active) {
        session.tab.getStyleClass().add("on");
      }
      Node close = session.stripItem.getChildren().size() > 1
          ? session.stripItem.getChildren().get(1) : null;
      if (close != null) {
        close.setVisible(canClose);
        close.setManaged(canClose);
      }
    }
  }
}