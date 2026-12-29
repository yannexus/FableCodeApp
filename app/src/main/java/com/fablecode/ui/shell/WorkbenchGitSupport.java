package com.fablecode.ui.shell;

import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogRedactor;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.notify.FNotice;
import com.fableui.ui.components.FButton;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

/**
 * Git 写操作子控制器共享的宿主、并发门禁、后台任务与错误提示工具。
 *
 * <p>
 * {@code branchSwitchPending} / {@code branchCreatePending} / {@code branchSwitching} /
 * {@code gitSyncRunning} / {@code branchDialog} 统一由这里持有，保证拆分后的各子控制器看到同一份
 * 并发状态，不改变原有线程与通知语义。
 * </p>
 */
final class WorkbenchGitSupport {

  /** 宿主。 */
  private final WorkbenchGitActions.Host host;

  /** 分支切换确认框是否已经弹出（防止重复点击叠加）。 */
  private boolean branchSwitchPending;

  /** 新建分支对话框是否已经弹出。 */
  private boolean branchCreatePending;

  /** 分支切换进行中：工作区切换与自动刷新都要让路。 */
  private boolean branchSwitching;

  /** 任一 Git 写操作进行中：同一仓库不允许并发写。 */
  private boolean gitSyncRunning;

  /** 当前分支切换确认框。 */
  private FxDialog branchDialog;

  /**
   * 构造。
   *
   * @param host 宿主能力
   */
  WorkbenchGitSupport(WorkbenchGitActions.Host host) {
    this.host = host;
  }

  /** 宿主。 */
  WorkbenchGitActions.Host host() {
    return host;
  }

  /** 分支切换进行中。 */
  boolean branchSwitching() {
    return branchSwitching;
  }

  /** 设置分支切换进行中。 */
  void branchSwitching(boolean value) {
    branchSwitching = value;
  }

  /** 任一 Git 写操作进行中。 */
  boolean gitSyncRunning() {
    return gitSyncRunning;
  }

  /** 设置任一 Git 写操作进行中。 */
  void gitSyncRunning(boolean value) {
    gitSyncRunning = value;
  }

  /** 分支切换 / 删除 / 合并确认框是否已弹出。 */
  boolean branchSwitchPending() {
    return branchSwitchPending;
  }

  /** 设置分支切换 / 删除 / 合并确认框是否已弹出。 */
  void branchSwitchPending(boolean value) {
    branchSwitchPending = value;
  }

  /** 新建分支 / 重命名对话框是否已弹出。 */
  boolean branchCreatePending() {
    return branchCreatePending;
  }

  /** 设置新建分支 / 重命名对话框是否已弹出。 */
  void branchCreatePending(boolean value) {
    branchCreatePending = value;
  }

  /** 记录当前分支操作确认框。 */
  void branchDialog(FxDialog dialog) {
    branchDialog = dialog;
  }

  /** 关闭时收起尚未完成的确认框。 */
  void close() {
    if (branchDialog != null) {
      branchDialog.hide();
    }
  }

  /**
   * 分支写操作的统一门禁：任务运行中（且设置未放开）直接拒绝，否则占位并起后台任务。
   *
   * @param statusKey 状态栏任务文案
   * @return true 表示已获准执行，调用方负责在完成后 {@link #endBranchWrite()}
   */
  boolean beginBranchWrite(String statusKey) {
    Path root = host.projectRoot();
    if (root == null || branchSwitching) {
      return false;
    }
    // Stop 后 UI 先回 IDLE，控制器在协议终态到达前仍忙，必须检查控制器真状态。
    // 例外：设置页显式允许 Agent 任务中切换时，确认框已经承担风险提示。
    SessionController controller = host.sessionController();
    if (controller != null && controller.isBusy()
        && !SettingsRuntime.current().git().allowSwitchDuringAgentTask()) {
      AppLog.warn(LogChannel.GIT, "branch_write_blocked reason=agent_busy");
      branchNotice(FNotice.Level.WARNING, I18n.get(I18nKeys.UI_GIT_SWITCH_RUNNING_NOTE));
      return false;
    }
    branchSwitching = true;
    host.setInteractionDisabled(true);
    host.backgroundTasks().begin(Workbench.TASK_BRANCH_SWITCH,
        BackgroundTasks.PRIORITY_BRANCH_SWITCH, statusKey);
    return true;
  }

  /** 收尾分支写操作：复位门禁与后台任务。 */
  void endBranchWrite() {
    branchSwitching = false;
    host.setInteractionDisabled(false);
    host.backgroundTasks().end(Workbench.TASK_BRANCH_SWITCH);
  }

  /**
   * 分支操作结果统一走 notice：点选动作后分支浮层会自动收起，
   * 只写在浮层里的提示关掉就看不到了；notice 浮在工作台右上角，错误停留最久且可手动关闭。
   *
   * @param level   级别
   * @param message 正文（可带脱敏后的 Git 原文；notice 正文超过三行截断，悬停看全文）
   */
  void branchNotice(FNotice.Level level, String message) {
    host.notices().show(level, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), message);
  }

  /**
   * Git 同步（fetch / pull / commit / push / 发布）失败的统一摘要。
   *
   * <p>认证 / 权限类失败（本机没存账号密码、密码或令牌不对、SSH 公钥没权限）在原文前加一句
   * 可操作的提示；其余仍是一句可翻译摘要 + 脱敏并截断的 Git 原文。</p>
   *
   * @param operationLabel 已翻译的操作名（如 Push）
   * @param rawMessage     Git 原文输出
   * @return 给 notice / 面板错误条用的摘要
   */
  static String syncFailureText(String operationLabel, String rawMessage) {
    String detail = LogRedactor.redact(rawMessage == null ? "" : rawMessage);
    String reason = detail.isBlank() ? "git" : detail.substring(0, Math.min(300, detail.length()));
    String summary = I18n.get(I18nKeys.UI_GIT_SYNC_FAILED, operationLabel, reason);
    return GitService.isAuthFailure(rawMessage)
        ? I18n.get(I18nKeys.UI_GIT_AUTH_FAILED) + "\n" + summary : summary;
  }

  /** 失败摘要：可翻译的一句话 + 脱敏后的 Git 原文（截断，避免撑爆浮层）。 */
  static String branchErrorText(GitService.SwitchResult result) {
    String summary = I18n.get(result.messageKey());
    String detail = LogRedactor.redact(result.message());
    return summary + (detail.isBlank() ? "" : "\n"
        + detail.substring(0, Math.min(500, detail.length())));
  }

  /** 写操作失败摘要：优先用结果里的专用 key，没有时按操作兜底 key 带 git 原文。 */
  static String gitWriteFailure(GitService.SyncResult result, String fallbackKey) {
    String keyed = gitKeyedFailure(result);
    if (!keyed.isBlank()) {
      return keyed;
    }
    return I18n.get(fallbackKey, gitDetail(result.message()));
  }

  /** Git 写操作收尾：释放并发门禁、恢复按钮与后台任务条。 */
  void finishGitWrite() {
    gitSyncRunning = false;
    host.panel().setBusy(false);
    host.setToolsDisabled(false);
    host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
  }

  /** 面板就地提示 + 错误通知（与既有 Git 写操作失败一致）。 */
  void showGitFailure(String text) {
    host.panel().showSyncError(text);
    host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), text);
  }

  /**
   * 按结果里的专用提示 key 生成可读失败摘要；没有专用 key（旧操作 / 校验通过但 git 失败）返回空串。
   *
   * @param result Git 结果
   * @return 已翻译摘要；没有 key 时为空串
   */
  static String gitKeyedFailure(GitService.SyncResult result) {
    String key = result.messageKey();
    if (key == null || key.isBlank()) {
      return "";
    }
    return switch (key) {
      case I18nKeys.UI_GIT_COMMIT_WHITESPACE, I18nKeys.UI_GIT_AMEND_FAILED,
           I18nKeys.UI_GIT_UNDO_COMMIT_FAILED, I18nKeys.UI_GIT_STAGE_FAILED,
           I18nKeys.UI_GIT_UNSTAGE_FAILED, I18nKeys.UI_GIT_STASH_FAILED,
           I18nKeys.UI_GIT_STASH_APPLY_FAILED, I18nKeys.UI_GIT_STASH_POP_FAILED,
           I18nKeys.UI_GIT_STASH_DROP_FAILED, I18nKeys.UI_GIT_TAG_CREATE_FAILED,
           I18nKeys.UI_GIT_TAG_DELETE_FAILED, I18nKeys.UI_GIT_TAG_PUSH_FAILED,
           I18nKeys.UI_GIT_TAG_DELETE_REMOTE_FAILED,
           I18nKeys.UI_GIT_REMOTE_UPDATE_FAILED, I18nKeys.UI_GIT_REMOTE_RENAME_FAILED,
           I18nKeys.UI_GIT_REMOTE_REMOVE_FAILED, I18nKeys.UI_GIT_REMOTE_SYNC_FAILED,
           I18nKeys.UI_GIT_UPSTREAM_FAILED, I18nKeys.UI_GIT_IDENTITY_SAVE_FAILED,
           I18nKeys.UI_GIT_REVERT_FAILED, I18nKeys.UI_GIT_CHERRY_PICK_FAILED,
           I18nKeys.UI_GIT_RESET_FAILED, I18nKeys.UI_GIT_CONTINUE_OPERATION_FAILED,
           I18nKeys.UI_GIT_SKIP_OPERATION_FAILED, I18nKeys.UI_GIT_ABORT_MERGE_FAILED,
           I18nKeys.UI_GIT_REBASE_FAILED, I18nKeys.UI_GIT_HUNK_FAILED,
           I18nKeys.UI_GIT_CREATE_FAILED, I18nKeys.UI_GIT_IGNORE_FAILED ->
          I18n.get(key, gitDetail(result.message()));
      default -> I18n.get(key);
    };
  }

  /** 失败摘要里的 Git 原文：脱敏并截断，避免撑爆面板错误条。 */
  static String gitDetail(String rawMessage) {
    String detail = LogRedactor.redact(rawMessage == null ? "" : rawMessage);
    return detail.isBlank() ? "git" : detail.substring(0, Math.min(300, detail.length()));
  }

  /**
   * 历史救援 / 忽略规则 / hunk 写操作通用的后台流程。
   *
   * @param root       仓库根目录
   * @param taskKey    状态栏任务文案 key
   * @param action     实际写操作
   * @param successKey 成功通知 key
   * @param failKey    失败兜底 key
   */
  void performHistoryWrite(Path root, String taskKey,
                           Supplier<GitService.SyncResult> action,
                           String successKey, String failKey) {
    if (gitSyncRunning) {
      host.panel().showSyncError(I18n.get(I18nKeys.UI_GIT_SYNC_BUSY));
      return;
    }
    gitSyncRunning = true;
    host.panel().setBusy(true);
    host.setToolsDisabled(true);
    host.panel().showSyncError("");
    host.backgroundTasks().begin(Workbench.TASK_GIT_WRITE, BackgroundTasks.PRIORITY_GIT_WRITE,
        taskKey);
    host.workspaceExecutor().execute(() -> {
      GitService.SyncResult result = action.get();
      Platform.runLater(() -> {
        finishGitWrite();
        if (result.ok()) {
          host.notices().show(FNotice.Level.SUCCESS, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE),
              I18n.get(successKey));
        } else {
          String keyed = gitKeyedFailure(result);
          String text = keyed.isBlank()
              ? I18n.get(failKey, gitDetail(result.message())) : keyed;
          host.panel().showSyncError(text);
          host.notices().show(FNotice.Level.ERROR, I18n.get(I18nKeys.UI_NOTICE_GIT_TITLE), text);
        }
        host.backgroundTasks().end(Workbench.TASK_GIT_WRITE);
        host.refreshWorkspace();
      });
    });
  }

  /**
   * 无 upstream 时是否可以直接把当前分支推送到 {@code origin} 并绑定 upstream。
   *
   * <p>只有已存在 {@code origin}、当前分支至少有一个提交且处于具名分支上才走直推；
   * 其余情况（没有远端、没有 {@code origin}、空分支、detached HEAD）仍走发布对话框。</p>
   *
   * @param commits 当前分支是否已有提交
   * @param branch  当前分支名；detached HEAD 时为空
   * @param remotes 仓库已配置的远端名列表
   * @return true 表示可以直接执行 {@code git push -u origin <branch>}
   */
  static boolean canAutoPublishToOrigin(boolean commits, String branch, List<String> remotes) {
    return commits && branch != null && !branch.isBlank()
        && remotes != null && remotes.contains("origin");
  }

  /**
   * 造一个 Lucide 图标。
   *
   * @param glyph 图标
   * @param style 样式类
   * @return 图标节点
   */
  static FIcon icon(LucideIcon.Glyph glyph, String style) {
    return FIcon.of(glyph, style);
  }

  /**
   * 对比行里的分支名。
   */
  static Label branchCompareLabel(String branch, boolean target) {
    Label label = new Label(branch);
    label.getStyleClass().add(target ? "fx-branch-compare-to" : "fx-branch-compare-from");
    label.setMinWidth(0);
    label.setTextOverrun(javafx.scene.control.OverrunStyle.CENTER_ELLIPSIS);
    label.setTooltip(new Tooltip(branch));
    FFlex.setGrow(label, 1);
    return label;
  }

  /**
   * 确认弹窗里的待处理文件清单（最多显示 10 行，其余折成一行计数）。
   *
   * @param paths 文件路径
   * @return 节点
   */
  static Node dangerFileList(List<String> paths) {
    VBox list = new VBox(2);
    list.getStyleClass().add("fx-branch-note");
    int shown = Math.min(paths.size(), 10);
    for (int i = 0; i < shown; i++) {
      Label row = new Label(paths.get(i));
      row.getStyleClass().add("fx-branch-compare-from");
      row.setWrapText(true);
      list.getChildren().add(row);
    }
    if (paths.size() > shown) {
      Label more = new Label("+" + (paths.size() - shown));
      more.getStyleClass().add("fx-branch-compare-to");
      list.getChildren().add(more);
    }
    return list;
  }
}
