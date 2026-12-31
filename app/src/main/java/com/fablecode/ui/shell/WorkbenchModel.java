package com.fablecode.ui.shell;

import com.fablecode.i18n.I18nKeys;
import com.fablecode.git.GitService;
import com.fablecode.git.GitStash;
import com.fablecode.git.GitTag;

import java.util.List;

/**
 * 工作台展示模型。
 *
 * <p>
 * 这些类型只服务界面：字段是已经整理好的展示值或 message key，不含 ACP / Git / 配置协议。
 * 阶段 A 由 {@link PreviewFixtures} 提供，阶段 B 再由服务层适配成同一组模型。
 * </p>
 */
public final class WorkbenchModel {

  /**
   * 工具类禁止实例化。
   */
  private WorkbenchModel() {
  }

  /**
   * 会话列表里的运行状态。
   */
  public enum SessionState {
    /** 空闲。 */
    IDLE(I18nKeys.UI_SESSION_IDLE, "idle"),
    /** 连接中（含历史会话回放）：列表显示 Connecting，与真正运行中的 Running 区分。 */
    CONNECTING(I18nKeys.UI_SESSION_CONNECTING, "wait"),
    /** 运行中。 */
    RUNNING(I18nKeys.UI_SESSION_BUSY, "run"),
    /** 等待审批。 */
    WAITING(I18nKeys.UI_SESSION_WAITING_APPROVAL, "wait"),
    /** 等待提问作答。 */
    WAITING_QUESTION(I18nKeys.UI_SESSION_WAITING_QUESTION, "wait"),
    /** 失败。 */
    FAILED(I18nKeys.UI_SESSION_FAILED, "error");

    /** 文案 key。 */
    private final String labelKey;

    /** 状态点样式后缀。 */
    private final String styleSuffix;

    SessionState(String labelKey, String styleSuffix) {
      this.labelKey = labelKey;
      this.styleSuffix = styleSuffix;
    }

    /**
     * 文案 key。
     *
     * @return message key
     */
    public String labelKey() {
      return labelKey;
    }

    /**
     * 状态点样式后缀。
     *
     * @return 后缀
     */
    public String styleSuffix() {
      return styleSuffix;
    }
  }

  /**
   * Agent 当前活动阶段；用于标题栏和状态栏的细粒度展示，不替代会话生命周期状态。
   */
  public enum AgentActivity {
    /** 空闲。 */
    READY,
    /** 正在连接。 */
    CONNECTING,
    /** Agent 正在生成或思考。 */
    WORKING,
    /** 正在执行工具。 */
    RUNNING_TOOL,
    /** 等待用户审批。 */
    WAITING_APPROVAL,
    /** 等待用户回答提问。 */
    WAITING_QUESTION,
    /** 正在取消。 */
    CANCELLING,
    /** 本轮失败。 */
    FAILED
  }

  /**
   * 会话列表项。
   *
   * @param id    会话 id
   * @param title 标题
   * @param agent Agent 名称（不翻译）
   * @param time  相对时间展示值（如 {@code Now}）
   * @param state 运行状态
   */
  public record Session(String id, String title, String agent, String time, SessionState state) {
  }

  /**
   * 一条分支。
   *
   * @param name    分支名（不翻译）；远程分支带 {@code origin/} 前缀
   * @param current 是否当前分支
   * @param remote  是否远程分支
   */
  public record Branch(String name, boolean current, boolean remote) {

    /**
     * 本地分支（兼容老调用）。
     *
     * @param name    分支名
     * @param current 是否当前分支
     */
    public Branch(String name, boolean current) {
      this(name, current, false);
    }
  }

  /**
   * Git 变更文件。
   *
   * @param path   相对路径（/ 分隔）
   * @param status 状态字母（M / A / D / U）
   */
  public record GitChange(String path, String status) {

    /**
     * 文件名（最后一段）。
     *
     * @return 文件名
     */
    public String fileName() {
      int slash = path.lastIndexOf('/');
      return slash < 0 ? path : path.substring(slash + 1);
    }

    /**
     * 完整父目录路径（原型 {@code .git-file .dir}），保留全部包层级。
     *
     * @return 相对仓库根的父目录路径；文件位于根目录时为空串
     */
    public String directory() {
      int slash = path.lastIndexOf('/');
      return slash < 0 ? "" : path.substring(0, slash);
    }
  }

  /**
   * Git 面板状态。
   */
  public enum GitState {
    /** 有变更。 */
    CHANGES,
    /** 干净工作区。 */
    CLEAN,
    /** 非 Git 仓库。 */
    NO_REPO
  }

  /**
   * Git 面板快照。
   *
   * @param branch    当前分支（不翻译）
   * @param ahead     领先提交数
   * @param behind    落后提交数
   * @param staged    已暂存
   * @param unstaged  未暂存
   * @param untracked 未跟踪
   * @param state     面板状态
   * @param merging   是否处于合并中（{@code MERGE_HEAD} 存在）
   * @param conflicts 仍未解决的冲突文件（相对路径）
   */
  public record GitSnapshot(String branch, int ahead, int behind, List<GitChange> staged,
                            List<GitChange> unstaged, List<GitChange> untracked, GitState state,
                            boolean merging, List<String> conflicts,
                            List<GitStash> stashes, List<GitTag> tags,
                            GitService.MergeState.Operation operation) {

    /**
     * 规范化列表字段与操作类型。
     */
    public GitSnapshot {
      branch = branch == null ? "" : branch;
      staged = staged == null ? List.of() : List.copyOf(staged);
      unstaged = unstaged == null ? List.of() : List.copyOf(unstaged);
      untracked = untracked == null ? List.of() : List.copyOf(untracked);
      state = state == null ? GitState.CHANGES : state;
      conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
      stashes = stashes == null ? List.of() : List.copyOf(stashes);
      tags = tags == null ? List.of() : List.copyOf(tags);
      operation = operation == null
          ? (merging ? GitService.MergeState.Operation.MERGE
              : GitService.MergeState.Operation.NONE) : operation;
      merging = merging || operation != GitService.MergeState.Operation.NONE;
    }

    /**
     * 不带操作类型的十一参构造（MERGE 与旧调用点）。
     */
    public GitSnapshot(String branch, int ahead, int behind, List<GitChange> staged,
                       List<GitChange> unstaged, List<GitChange> untracked, GitState state,
                       boolean merging, List<String> conflicts,
                       List<GitStash> stashes, List<GitTag> tags) {
      this(branch, ahead, behind, staged, unstaged, untracked, state, merging, conflicts,
          stashes, tags, merging ? GitService.MergeState.Operation.MERGE
              : GitService.MergeState.Operation.NONE);
    }

    /**
     * 不带 stash / tag 列表的九参构造（测试与旧调用点）。
     *
     * @param branch    当前分支
     * @param ahead     领先提交数
     * @param behind    落后提交数
     * @param staged    已暂存
     * @param unstaged  未暂存
     * @param untracked 未跟踪
     * @param state     面板状态
     * @param merging   是否处于合并中
     * @param conflicts 未解决冲突文件
     */
    public GitSnapshot(String branch, int ahead, int behind, List<GitChange> staged,
                       List<GitChange> unstaged, List<GitChange> untracked, GitState state,
                       boolean merging, List<String> conflicts) {
      this(branch, ahead, behind, staged, unstaged, untracked, state, merging, conflicts,
          List.of(), List.of());
    }

    /**
     * 不带合并态的七参构造（普通刷新、测试与旧调用点）。
     *
     * @param branch    当前分支
     * @param ahead     领先提交数
     * @param behind    落后提交数
     * @param staged    已暂存
     * @param unstaged  未暂存
     * @param untracked 未跟踪
     * @param state     面板状态
     */
    public GitSnapshot(String branch, int ahead, int behind, List<GitChange> staged,
                       List<GitChange> unstaged, List<GitChange> untracked, GitState state) {
      this(branch, ahead, behind, staged, unstaged, untracked, state, false, List.of());
    }

    /**
     * 是否还有未解决的冲突。
     *
     * @return true 表示合并被冲突卡住
     */
    public boolean blocked() {
      return !conflicts.isEmpty();
    }
  }

  /**
   * Agent 配置行。
   *
   * @param id        配置 id（不翻译）
   * @param name      显示名（不翻译）
   * @param transport 传输方式（{@code stdio} / {@code http}）
   * @param protocol  连接协议（当前配置均为 {@code acp}；空串表示未知）
   * @param endpoint  命令或 Base URL 展示值（不翻译）
   * @param isDefault 是否默认
   * @param enabled   是否启用
   */
  public record Agent(String id, String name, String transport, String protocol, String endpoint,
                      boolean isDefault, boolean enabled) {

    /**
     * 兼容旧调用：当前仅支持 stdio + ACP，按 transport 推断协议。
     */
    public Agent(String id, String name, String transport, String endpoint,
                 boolean isDefault, boolean enabled) {
      this(id, name, transport, "stdio".equalsIgnoreCase(transport) ? "acp" : "",
          endpoint, isDefault, enabled);
    }

    /**
     * 是否通过 ACP 连接。
     *
     * @return {@code true} 表示 ACP
     */
    public boolean isAcp() {
      return "acp".equalsIgnoreCase(protocol);
    }
  }

  /**
   * 日志抽屉的一行。
   *
   * @param time    时间
   * @param level   级别（INFO / DEBUG / WARN / ERROR）
   * @param channel 通道（含方括号）
   * @param message 已脱敏的消息
   */
  public record LogEntry(String time, String level, String channel, String message) {
  }

  /**
   * 代码 / 图片文件预览。
   *
   * @param path     相对路径
   * @param language 语言展示值（不翻译）
   * @param content  文件正文
   * @param modified 是否修改过
   * @param encoding 文件编码展示值（空串表示二进制 / 未知）
   * @param editable 是否允许在生产页签中编辑
   */
  public record FilePreview(String path, String language, String content, boolean modified,
                            String encoding, boolean editable) {

    /**
     * 兼容旧调用：默认按 UTF-8 展示且允许编辑。
     */
    public FilePreview(String path, String language, String content, boolean modified,
                       String encoding) {
      this(path, language, content, modified, encoding, true);
    }

    /**
     * 兼容旧调用：默认按 UTF-8 展示且允许编辑。
     */
    public FilePreview(String path, String language, String content, boolean modified) {
      this(path, language, content, modified, "UTF-8", true);
    }

    /** 编码为空时统一成空串。 */
    public FilePreview {
      encoding = encoding == null ? "" : encoding;
    }

    /**
     * 文件名（最后一段）。
     *
     * @return 文件名
     */
    public String fileName() {
      int slash = path.lastIndexOf('/');
      return slash < 0 ? path : path.substring(slash + 1);
    }
  }
}
