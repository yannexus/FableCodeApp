package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fableui.ui.components.FNavList;
import com.fableui.ui.components.FScrollPane;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 设置页签（原型 {@code .settings-view}）：左侧分区导航 + 右侧五个分区页。
 *
 * <p>
 * 本类只负责导航、分区显隐与对外门面；每个分区的控件、草稿、脏标记与保存动作都在
 * {@link SettingsAppearancePage} / {@link SettingsAgentsPage} / {@link SettingsLoggingPage} /
 * {@link SettingsGitPage} / {@link SettingsAboutPage} 里。分区页共用
 * {@link SettingsChrome} 的排版与 {@link SettingsFooter} 的页脚。
 * </p>
 */
public final class SettingsPane extends HBox {

  /** Agents 分区 id。 */
  public static final String PANE_AGENTS = "agents";

  /** Logging 分区 id。 */
  public static final String PANE_LOGGING = "logging";

  /** Git 分区 id。 */
  public static final String PANE_GIT = "git";

  /** Console 分区 id。 */
  public static final String PANE_CONSOLE = "console";

  /** Appearance 分区 id。 */
  public static final String PANE_APPEARANCE = "appearance";

  /** About 分区 id。 */
  public static final String PANE_ABOUT = "about";

  /** 分区导航。 */
  private final FNavList nav = new FNavList();

  /** 内容滚动。 */
  private final FScrollPane scroll = new FScrollPane();

  /**
   * 当前分区的内容宿主。
   *
   * <p>只挂当前分区：五个分区页的对象都构造好（调用方随时可以回填值），但只有当前页
   * 进入场景，CSS 只算当前页。首次打开设置页时若把五页全部挂上，一次 CSS Pass 要 200ms+
   * ——那是本机掉帧的来源之一。</p>
   */
  private final VBox content = new VBox();

  /** 构造参数：Agent 配置。 */
  private final AcpConfig config;

  /** 构造参数：配置文件展示路径。 */
  private final String configPath;

  /** 构造参数：日志目录展示路径。 */
  private final String logPath;

  // 分区页按需创建：首次打开设置页时只构造当前页，避免 Console 页的等宽字体探测等重活
  // 阻塞 Appearance 页的打开。回填值、回调与状态暂存在本类，页面创建时一次性补齐。

  /** Agents 分区页；尚未打开过时为 null。 */
  private SettingsAgentsPage agentsPage;

  /** Appearance 分区页；尚未打开过时为 null。 */
  private SettingsAppearancePage appearancePage;

  /** Logging 分区页；尚未打开过时为 null。 */
  private SettingsLoggingPage loggingPage;

  /** Git 分区页；尚未打开过时为 null。 */
  private SettingsGitPage gitPage;

  /** Console 分区页；尚未打开过时为 null。 */
  private SettingsConsolePage consolePage;

  /** About 分区页；尚未打开过时为 null。 */
  private SettingsAboutPage aboutPage;

  /** Agents 保存回调（延迟创建时补用）。 */
  private AgentSaver agentSaver;

  /** Agents 回读回调（延迟创建时补用）。 */
  private Supplier<AcpConfig> agentReloader;

  /** 模态层宿主（延迟创建时补用）。 */
  private StackPane modalHost;

  /** 已回填的命令行解释器路径。 */
  private String commandRunner = "";

  /** 命令行解释器保存回调（延迟创建时补用）。 */
  private Predicate<String> commandRunnerSaver;

  /** 已回填的 Agents 状态。 */
  private String agentsState = "normal";

  /** 配置目录是否可写。 */
  private boolean configWritable = true;

  /** Logging 偏好（延迟创建时补用）。 */
  private AppSettings.Logging loggingValue;

  /** Logging 保存回调（延迟创建时补用）。 */
  private Predicate<AppSettings.Logging> loggingSaver;

  /** Git 偏好（延迟创建时补用）。 */
  private AppSettings.Git gitValue;

  /** Git 保存回调（延迟创建时补用）。 */
  private Predicate<AppSettings.Git> gitSaver;

  /** Git 身份快照（延迟创建时补用）。 */
  private com.fablecode.git.GitIdentity gitIdentity;

  /** 工作区是否有 Git 仓库。 */
  private boolean gitHasRepo;

  /** Git 身份保存回调（延迟创建时补用）。 */
  private java.util.function.Function<SettingsGitPage.IdentityDraft, String> gitIdentitySaver;

  /** Console 偏好（延迟创建时补用）。 */
  private AppSettings.Console consoleValue;

  /** Console 保存回调（延迟创建时补用）。 */
  private Predicate<AppSettings.Console> consoleSaver;

  /** 会话字体偏好（延迟创建时补用）。 */
  private AppSettings.Fonts fontsValue;

  /** 会话字体保存回调（延迟创建时补用）。 */
  private Predicate<AppSettings.Fonts> fontSaver;

  /** 文件编辑器字体偏好（延迟创建时补用）。 */
  private AppSettings.EditorFont editorFontValue;

  /** 文件编辑器字体保存回调（延迟创建时补用）。 */
  private Predicate<AppSettings.EditorFont> editorFontSaver;

  /** 用户消息显示名（延迟创建时补用）。 */
  private String userAliasValue = "";

  /** 用户消息显示名保存回调（延迟创建时补用）。 */
  private Predicate<String> userAliasSaver;

  /** 当前分区。 */
  private String pane = PANE_AGENTS;

  /** 程序化切换分区时抑制导航回调。 */
  private boolean syncingNav;

  /** 分区变化回调：状态栏据此跟随当前分区。 */
  private Runnable onPaneChanged = () -> { };

  /**
   * 保存回调：把草稿写进 {@code acp/acp.json}。
   *
   * <p>返回冲突时不落盘，由设置页弹 Overwrite / Reload / Cancel（UI_DESIGN §9.3）。</p>
   */
  public interface AgentSaver {

    /**
     * 保存草稿。
     *
     * @param draft     编辑中的完整配置（含增删改后的 profile 列表）
     * @param overwrite {@code true} 表示忽略 mtime 冲突直接覆盖
     * @return 保存结果
     */
    SaveOutcome save(AcpConfig draft, boolean overwrite);
  }

  /** 保存结果。 */
  public enum SaveOutcome {
    /** 已写入。 */
    SAVED,
    /** 文件被外部修改。 */
    CONFLICT,
    /** 校验或写入失败。 */
    FAILED
  }

  /**
   * 构造。
   *
   * @param config     Agent 配置（编辑草稿的起点）
   * @param configPath 配置文件展示路径
   * @param logPath    日志目录展示路径
   */
  public SettingsPane(AcpConfig config, String configPath, String logPath) {
    getStyleClass().add("fx-settings");

    nav.getStyleClass().add("fx-settings-nav");
    nav.addSection(I18n.get(I18nKeys.UI_SETTINGS_NAV_TITLE));
    nav.addItem(PANE_APPEARANCE, I18n.get(I18nKeys.UI_SETTINGS_NAV_APPEARANCE));
    nav.addItem(PANE_AGENTS, I18n.get(I18nKeys.UI_SETTINGS_NAV_AGENTS));
    nav.addItem(PANE_LOGGING, I18n.get(I18nKeys.UI_SETTINGS_NAV_LOGGING));
    nav.addItem(PANE_GIT, I18n.get(I18nKeys.UI_SETTINGS_NAV_GIT));
    nav.addItem(PANE_CONSOLE, I18n.get(I18nKeys.UI_SETTINGS_NAV_CONSOLE));
    nav.addItem(PANE_ABOUT, I18n.get(I18nKeys.UI_SETTINGS_NAV_ABOUT));

    this.config = config;
    this.configPath = configPath == null ? "" : configPath;
    this.logPath = logPath == null ? "" : logPath;

    content.getStyleClass().add("fx-settings-body");
    VBox wrap = new VBox(content);
    wrap.getStyleClass().add("fx-settings-content-wrap");
    wrap.setAlignment(Pos.TOP_CENTER);
    wrap.setFillWidth(false);
    VBox.setVgrow(wrap, Priority.ALWAYS);
    scroll.content(wrap).fitToWidth(true).verticalOnly();
    scroll.getStyleClass().add("fx-settings-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);

    nav.setOnSelected(name -> {
      if (syncingNav) {
        return;
      }
      showPane(name);
    });
    nav.select(PANE_APPEARANCE);
    showPane(PANE_APPEARANCE);

    getChildren().addAll(nav, scroll);
    HBox.setHgrow(scroll, Priority.ALWAYS);
  }

  /**
   * 设置保存回调（生产路径）；预览场景不设置。
   *
   * @param handler 回调
   */
  public void setAgentSaver(AgentSaver handler) {
    agentSaver = handler;
    if (agentsPage != null) {
      agentsPage.setSaver(handler);
    }
  }

  /**
   * 设置回读回调（Reload / 冲突时使用）。
   *
   * @param handler 返回磁盘上的新配置；失败返回 {@code null}
   */
  public void setAgentReloader(Supplier<AcpConfig> handler) {
    agentReloader = handler;
    if (agentsPage != null) {
      agentsPage.setReloader(handler);
    }
  }

  /**
   * 注入模态弹窗的压暗层（工作台覆盖层）。
   *
   * @param host 铺满内容区的覆盖层
   */
  public void setModalHost(StackPane host) {
    modalHost = host;
    if (agentsPage != null) {
      agentsPage.setModalHost(host);
    }
  }

  /**
   * 回填日志偏好（设置页每次打开时调用）。
   *
   * @param value 偏好
   */
  public void setLogging(AppSettings.Logging value) {
    loggingValue = value;
    if (loggingPage != null) {
      loggingPage.setValue(value);
    }
  }

  /**
   * 设置日志保存回调；返回 {@code false} 表示落盘失败（保留未保存状态）。
   *
   * @param handler 回调
   */
  public void setLoggingSaver(Predicate<AppSettings.Logging> handler) {
    loggingSaver = handler;
    if (loggingPage != null) {
      loggingPage.setSaver(handler);
    }
  }

  /**
   * 回填 Git 偏好（设置页创建时调用，切换分区不覆盖未保存草稿）。
   *
   * @param value 偏好
   */
  public void setGit(AppSettings.Git value) {
    gitValue = value;
    if (gitPage != null) {
      gitPage.setValue(value);
    }
  }

  /**
   * 设置 Git 保存回调；返回 {@code false} 表示落盘失败（保留未保存状态）。
   *
   * @param handler 回调
   */
  public void setGitSaver(Predicate<AppSettings.Git> handler) {
    gitSaver = handler;
    if (gitPage != null) {
      gitPage.setSaver(handler);
    }
  }

  /**
   * 回填提交身份快照。
   *
   * @param identity 身份快照
   * @param hasRepo  当前工作区是否为 Git 仓库
   */
  public void setGitIdentity(com.fablecode.git.GitIdentity identity, boolean hasRepo) {
    gitIdentity = identity;
    gitHasRepo = hasRepo;
    if (gitPage != null) {
      gitPage.setIdentity(identity, hasRepo);
    }
  }

  /**
   * 设置提交身份保存回调；返回空串表示成功。
   *
   * @param handler 回调
   */
  public void setGitIdentitySaver(java.util.function.Function<
      SettingsGitPage.IdentityDraft, String> handler) {
    gitIdentitySaver = handler;
    if (gitPage != null) {
      gitPage.setIdentitySaver(handler);
    }
  }

  /**
   * 回填控制台偏好。
   *
   * @param value 偏好
   */
  public void setConsole(AppSettings.Console value) {
    consoleValue = value;
    if (consolePage != null) {
      consolePage.setValue(value);
    }
  }

  /**
   * 设置控制台保存回调；返回 {@code false} 表示落盘失败。
   *
   * @param handler 回调
   */
  public void setConsoleSaver(Predicate<AppSettings.Console> handler) {
    consoleSaver = handler;
    if (consolePage != null) {
      consolePage.setSaver(handler);
    }
  }

  /**
   * 注入当前会话字体偏好。
   *
   * @param value 偏好
   */
  public void setFonts(AppSettings.Fonts value) {
    fontsValue = value;
    if (appearancePage != null) {
      appearancePage.setValue(value);
    }
  }

  /**
   * 注入字体保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  public void setFontSaver(Predicate<AppSettings.Fonts> handler) {
    fontSaver = handler;
    if (appearancePage != null) {
      appearancePage.setSaver(handler);
    }
  }

  /**
   * 注入文件编辑器字体偏好。
   *
   * @param value 偏好
   */
  public void setEditorFont(AppSettings.EditorFont value) {
    editorFontValue = value;
    if (appearancePage != null) {
      appearancePage.setEditorValue(value);
    }
  }

  /**
   * 设置文件编辑器字体保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  public void setEditorFontSaver(Predicate<AppSettings.EditorFont> handler) {
    editorFontSaver = handler;
    if (appearancePage != null) {
      appearancePage.setEditorSaver(handler);
    }
  }

  /**
   * 注入用户消息显示名偏好。
   *
   * @param value 显示名；空串表示默认 You
   */
  public void setUserAlias(String value) {
    userAliasValue = value == null ? "" : value;
    if (appearancePage != null) {
      appearancePage.setUserAliasValue(userAliasValue);
    }
  }

  /**
   * 注入用户消息显示名保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  public void setUserAliasSaver(Predicate<String> handler) {
    userAliasSaver = handler;
    if (appearancePage != null) {
      appearancePage.setUserAliasSaver(handler);
    }
  }

  /**
   * 分区变化回调（状态栏跟随当前设置的显示名）。
   *
   * @param handler 回调；{@code null} 视为空操作
   */
  public void setOnPaneChanged(Runnable handler) {
    onPaneChanged = handler == null ? () -> { } : handler;
  }

  /**
   * 回填命令行解释器路径。
   *
   * @param value 解释器路径；空串表示用平台默认
   */
  public void setCommandRunner(String value) {
    commandRunner = value == null ? "" : value.trim();
    if (agentsPage != null) {
      agentsPage.setCommandRunner(commandRunner);
    }
  }

  /**
   * 设置命令行解释器保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  public void setCommandRunnerSaver(Predicate<String> handler) {
    commandRunnerSaver = handler;
    if (agentsPage != null) {
      agentsPage.setCommandRunnerSaver(handler);
    }
  }

  /**
   * 暂存命令行解释器路径（工具栏 Browse / Clear 与测试用）。
   *
   * @param value 解释器路径；空串表示用平台默认
   */
  void stageCommandRunner(String value) {
    agents().stageCommandRunner(value);
  }

  /**
   * 当前编辑中的命令行解释器路径。
   *
   * @return 路径；空串表示平台默认
   */
  String runnerValue() {
    return agentsPage != null ? agentsPage.runnerValue() : commandRunner;
  }

  /**
   * 当前是否有未保存改动（Agent 草稿或 Shell runner）。
   *
   * @return true 表示页脚 Save 可用
   */
  boolean hasUnsavedChanges() {
    return agentsPage != null && agentsPage.hasUnsavedChanges();
  }

  /**
   * 保存 Agents 草稿（测试与预览草稿回滚使用）。
   */
  void saveAgents() {
    if (agentsPage != null) {
      agentsPage.save();
    }
  }

  /**
   * 丢弃 Agents 草稿：回到上次保存的内容。
   */
  void revertDraft() {
    if (agentsPage != null) {
      agentsPage.revertDraft();
    }
  }

  /**
   * 配置目录不可写时降级为只读（禁用编辑与保存，仍可查看 / 复制路径）。
   *
   * @param writable 是否可写
   */
  public void setConfigWritable(boolean writable) {
    configWritable = writable;
    if (agentsPage != null) {
      agentsPage.setConfigWritable(writable);
    }
  }

  /**
   * 从磁盘重新载入 Agents（Reload 按钮与冲突弹窗共用）：丢弃本地草稿。
   */
  public void reloadFromDisk() {
    if (agentsPage != null) {
      agentsPage.reloadFromDisk();
    }
  }

  /**
   * 设置 Agents 状态：normal / readonly / dirty / invalid / empty / check-ok / check-fail。
   *
   * @param state 状态
   */
  public void setAgentsState(String state) {
    agentsState = state == null || state.isBlank() ? "normal" : state;
    if (agentsPage != null) {
      agentsPage.setState(agentsState);
    }
  }

  /**
   * 当前 Agents 状态。
   *
   * @return 状态名
   */
  public String agentsState() {
    return agentsPage != null ? agentsPage.state() : agentsState;
  }

  /**
   * 校验态弹窗（原型 settings-invalid）：弹窗保持打开、输入保留、错误显示在字段下方。
   *
   * @param host 弹窗宿主
   */
  public void showAgentEditInvalid(StackPane host) {
    agents().showEditInvalid(host);
  }

  /**
   * 切分区。
   *
   * @param name 分区 id
   */
  public void showPane(String name) {
    // 未知 / 空 id 统一落到 About：导航里没有对应条目，不能再把它传给 nav.select 或让状态栏拿不到显示名。
    String next = name == null || nav.item(name) == null ? PANE_ABOUT : name;
    boolean changed = !next.equals(pane);
    pane = next;
    javafx.scene.Node target = pageFor(next);
    // 只有换了分区才需要换挂载节点；重复打开同一分区时保留现有节点，避免整页重走 CSS / 布局。
    if (content.getChildren().size() != 1 || content.getChildren().get(0) != target) {
      content.getChildren().setAll(target);
    }
    syncingNav = true;
    try {
      nav.select(next);
    } finally {
      syncingNav = false;
    }
    scroll.setVvalue(0);
    if (changed) {
      onPaneChanged.run();
    }
  }

  /**
   * 分区 id → 分区页；首次访问时创建并补齐此前暂存的回填值与回调。
   *
   * @param name 分区 id（已归一化）
   * @return 分区页
   */
  private javafx.scene.Node pageFor(String name) {
    return switch (name) {
      case PANE_APPEARANCE -> appearance();
      case PANE_LOGGING -> logging();
      case PANE_GIT -> git();
      case PANE_CONSOLE -> console();
      case PANE_ABOUT -> about();
      default -> agents();
    };
  }

  /** Appearance 分区页（按需创建）。 */
  private SettingsAppearancePage appearance() {
    if (appearancePage == null) {
      appearancePage = new SettingsAppearancePage();
      if (fontSaver != null) {
        appearancePage.setSaver(fontSaver);
      }
      if (editorFontSaver != null) {
        appearancePage.setEditorSaver(editorFontSaver);
      }
      if (fontsValue != null) {
        appearancePage.setValue(fontsValue);
      }
      if (editorFontValue != null) {
        appearancePage.setEditorValue(editorFontValue);
      }
      if (userAliasSaver != null) {
        appearancePage.setUserAliasSaver(userAliasSaver);
      }
      appearancePage.setUserAliasValue(userAliasValue);
    }
    return appearancePage;
  }

  /** Agents 分区页（按需创建）。 */
  private SettingsAgentsPage agents() {
    if (agentsPage == null) {
      SettingsAgentsPage page = new SettingsAgentsPage(config, configPath);
      if (agentSaver != null) {
        page.setSaver(agentSaver);
      }
      if (agentReloader != null) {
        page.setReloader(agentReloader);
      }
      if (modalHost != null) {
        page.setModalHost(modalHost);
      }
      if (commandRunnerSaver != null) {
        page.setCommandRunnerSaver(commandRunnerSaver);
      }
      page.setCommandRunner(commandRunner);
      page.setState(agentsState);
      if (!configWritable) {
        page.setConfigWritable(false);
      }
      agentsPage = page;
    }
    return agentsPage;
  }

  /** Logging 分区页（按需创建）。 */
  private SettingsLoggingPage logging() {
    if (loggingPage == null) {
      loggingPage = new SettingsLoggingPage(logPath);
      if (loggingSaver != null) {
        loggingPage.setSaver(loggingSaver);
      }
      if (loggingValue != null) {
        loggingPage.setValue(loggingValue);
      }
    }
    return loggingPage;
  }

  /** Git 分区页（按需创建）。 */
  private SettingsGitPage git() {
    if (gitPage == null) {
      gitPage = new SettingsGitPage();
      if (gitSaver != null) {
        gitPage.setSaver(gitSaver);
      }
      if (gitIdentitySaver != null) {
        gitPage.setIdentitySaver(gitIdentitySaver);
      }
      if (gitValue != null) {
        gitPage.setValue(gitValue);
      }
      gitPage.setIdentity(gitIdentity == null
          ? com.fablecode.git.GitIdentity.empty() : gitIdentity, gitHasRepo);
    }
    return gitPage;
  }

  /** Console 分区页（按需创建）。 */
  private SettingsConsolePage console() {
    if (consolePage == null) {
      consolePage = new SettingsConsolePage();
      if (consoleSaver != null) {
        consolePage.setSaver(consoleSaver);
      }
      if (consoleValue != null) {
        consolePage.setValue(consoleValue);
      }
    }
    return consolePage;
  }

  /** About 分区页（按需创建）。 */
  private SettingsAboutPage about() {
    if (aboutPage == null) {
      aboutPage = new SettingsAboutPage(configPath, logPath);
    }
    return aboutPage;
  }
  /**
   * 当前分区。
   *
   * @return 分区 id
   */
  public String pane() {
    return pane;
  }

  /**
   * 设置分区状态文案（状态栏用）。
   *
   * @return 分区显示名
   */
  public String paneLabel() {
    return switch (pane) {
      case PANE_APPEARANCE -> I18n.get(I18nKeys.UI_SETTINGS_NAV_APPEARANCE);
      case PANE_LOGGING -> I18n.get(I18nKeys.UI_SETTINGS_NAV_LOGGING);
      case PANE_GIT -> I18n.get(I18nKeys.UI_SETTINGS_NAV_GIT);
      case PANE_CONSOLE -> I18n.get(I18nKeys.UI_SETTINGS_NAV_CONSOLE);
      case PANE_ABOUT -> I18n.get(I18nKeys.UI_SETTINGS_NAV_ABOUT);
      default -> I18n.get(I18nKeys.UI_SETTINGS_NAV_AGENTS);
    };
  }
}
