package com.fablecode.i18n;

/**
 * 国际化 message key 常量。
 *
 * <p>命名约定：{@code 模块.场景.含义}，全小写下划线分词。UI 与命令行不得手写 key 字面量。</p>
 */
public final class I18nKeys {

    /** 应用名称。 */
    public static final String APP_NAME = "app.name";

    /** ACP 连接初始化中。 */
    public static final String ACP_STATUS_INITIALIZING = "acp.status.initializing";
    /** ACP 连接初始化完成。 */
    public static final String ACP_STATUS_INITIALIZED = "acp.status.initialized";
    /** ACP 会话创建完成。 */
    public static final String ACP_STATUS_SESSION_CREATED = "acp.status.session_created";
    /** 提示词已发送。 */
    public static final String ACP_STATUS_PROMPT_SENT = "acp.status.prompt_sent";
    /** 提示词处理完成。 */
    public static final String ACP_STATUS_PROMPT_COMPLETED = "acp.status.prompt_completed";

    /** Agent 子进程启动失败。 */
    public static final String ACP_ERROR_PROCESS_START = "acp.error.process_start";
    /** ACP 初始化失败。 */
    public static final String ACP_ERROR_INITIALIZE = "acp.error.initialize";
    /** ACP 会话创建失败。 */
    public static final String ACP_ERROR_SESSION_CREATE = "acp.error.session_create";
    /** 提示词请求失败。 */
    public static final String ACP_ERROR_PROMPT = "acp.error.prompt";

    /** 命令行用法。 */
    public static final String CLI_USAGE = "cli.usage";
    /** 未知命令行选项。 */
    public static final String CLI_ERROR_UNKNOWN_OPTION = "cli.error.unknown_option";
    /** 命令行选项缺少值。 */
    public static final String CLI_ERROR_MISSING_VALUE = "cli.error.missing_value";
    /** 没有启用的 Agent。 */
    public static final String CLI_ERROR_NO_AGENT = "cli.error.no_agent";
    /** 指定的 Agent 不存在或已禁用。 */
    public static final String CLI_ERROR_AGENT_NOT_FOUND = "cli.error.agent_not_found";
    /** Agent 命令不可执行。 */
    public static final String CLI_ERROR_COMMAND = "cli.error.command";
    /** 配置加载失败。 */
    public static final String CLI_ERROR_CONFIG = "cli.error.config";
    /** ACP 请求失败。 */
    public static final String CLI_ERROR_ACP = "cli.error.acp";
    /** 输入读取失败。 */
    public static final String CLI_ERROR_IO = "cli.error.io";
    /** 未预期异常。 */
    public static final String CLI_ERROR_UNEXPECTED = "cli.error.unexpected";
    /** 提示词输入标签。 */
    public static final String CLI_PROMPT_LABEL = "cli.prompt.label";
    /** 提示词为空。 */
    public static final String CLI_PROMPT_EMPTY = "cli.prompt.empty";
    /** 当前 Agent 状态。 */
    public static final String CLI_STATUS_AGENT = "cli.status.agent";
    /** 当前工作目录状态。 */
    public static final String CLI_STATUS_WORKING_DIR = "cli.status.working_dir";
    /** 权限请求标题。 */
    public static final String CLI_PERMISSION_HEADER = "cli.permission.header";
    /** 权限选项。 */
    public static final String CLI_PERMISSION_OPTION = "cli.permission.option";
    /** 权限选择提示。 */
    public static final String CLI_PERMISSION_PROMPT = "cli.permission.prompt";
    /** 权限决定结果。 */
    public static final String CLI_PERMISSION_DECISION = "cli.permission.decision";
    /** 权限选择无效。 */
    public static final String CLI_PERMISSION_INVALID = "cli.permission.invalid";
    /** 权限取消显示名。 */
    public static final String CLI_PERMISSION_CANCELLED = "cli.permission.cancelled";
    /** 工具状态。 */
    public static final String CLI_TOOL_STATUS = "cli.tool.status";
    /** 未知工具名。 */
    public static final String CLI_TOOL_UNKNOWN = "cli.tool.unknown";

    /** 工作区路径输入框提示。 */
    public static final String UI_WORKSPACE_PLACEHOLDER = "ui.workspace.placeholder";
    /** 打开工作区。 */
    public static final String UI_OPEN_WORKSPACE = "ui.open_workspace";
    /** 浏览目录。 */
    public static final String UI_BROWSE = "ui.browse";
    /** 工作区面板标题。 */
    public static final String UI_WORKSPACE_TITLE = "ui.workspace.title";
    /** 工作区活动栏入口。 */
    public static final String UI_ACTIVITY_WORKSPACE = "ui.activity.workspace";
    /** Agent 会话活动栏入口。 */
    public static final String UI_ACTIVITY_AGENT = "ui.activity.agent";
    /** Git 活动栏入口。 */
    public static final String UI_ACTIVITY_GIT = "ui.activity.git";
    /** 设置入口。 */
    public static final String UI_ACTIVITY_SETTINGS = "ui.activity.settings";
    /** 设置功能尚未实现的提示。 */
    public static final String UI_SETTINGS_LATER = "ui.settings.later";
    /** 分支加载中。 */
    public static final String UI_BRANCH_LOADING = "ui.branch.loading";
    /** 当前分支。 */
    public static final String UI_BRANCH_CURRENT = "ui.branch.current";
    /** 分支切换尚未实现。 */
    public static final String UI_BRANCH_SWITCH_LATER = "ui.branch.switch_later";
    /** 当前会话为空。 */
    public static final String UI_SESSION_EMPTY = "ui.session.empty";
    /** 会话就绪。 */
    public static final String UI_SESSION_IDLE = "ui.session.idle";
    /** 会话运行中。 */
    public static final String UI_SESSION_BUSY = "ui.session.busy";
    /** 当前会话 ID。 */
    public static final String UI_SESSION_CURRENT = "ui.session.current";
    /** 新建会话。 */
    public static final String UI_SESSION_NEW = "ui.session.new";
    /** Git 面板标题。 */
    public static final String UI_GIT_TITLE = "ui.git.title";
    /** Git 分支。 */
    public static final String UI_GIT_BRANCH = "ui.git.branch";
    /** Git 工作区干净。 */
    public static final String UI_GIT_CLEAN = "ui.git.clean";
    /** Git 变更数量。 */
    public static final String UI_GIT_CHANGES = "ui.git.changes";
    /** Git 加载中。 */
    public static final String UI_GIT_LOADING = "ui.git.loading";
    /** Git 不可用。 */
    public static final String UI_GIT_UNAVAILABLE = "ui.git.unavailable";
    /** 未知分支。 */
    public static final String UI_GIT_UNKNOWN = "ui.git.unknown";
    /** 隐藏底部面板。 */
    public static final String UI_BOTTOM_HIDE = "ui.bottom.hide";
    /** 显示底部面板。 */
    public static final String UI_BOTTOM_SHOW = "ui.bottom.show";
    /** 对话面板标题。 */
    public static final String UI_CHAT_TITLE = "ui.chat.title";
    /** 空对话提示。 */
    public static final String UI_CHAT_EMPTY = "ui.chat.empty";
    /** 输入框占位提示。 */
    public static final String UI_CHAT_PLACEHOLDER = "ui.chat.placeholder";
    /** 发送按钮。 */
    public static final String UI_CHAT_SEND = "ui.chat.send";
    /** 停止按钮。 */
    public static final String UI_CHAT_STOP = "ui.chat.stop";
    /** 用户消息标签。 */
    public static final String UI_CHAT_USER = "ui.chat.user";
    /** Agent 消息标签。 */
    public static final String UI_CHAT_AGENT = "ui.chat.agent";
    /** 工具状态。 */
    public static final String UI_CHAT_TOOL = "ui.chat.tool";
    /** 权限审批对话框标题。 */
    public static final String UI_PERMISSION_TITLE = "ui.permission.title";
    /** 权限请求标题标签。 */
    public static final String UI_PERMISSION_REQUEST_TITLE = "ui.permission.request_title";
    /** 权限请求说明。 */
    public static final String UI_PERMISSION_DESCRIPTION = "ui.permission.description";
    /** 权限警告标题。 */
    public static final String UI_PERMISSION_WARNING_TITLE = "ui.permission.warning_title";
    /** 权限警告正文。 */
    public static final String UI_PERMISSION_WARNING = "ui.permission.warning";
    /** 权限工具标签。 */
    public static final String UI_PERMISSION_TOOL = "ui.permission.tool";
    /** 权限目标标签。 */
    public static final String UI_PERMISSION_TARGET = "ui.permission.target";
    /** 权限详情标签。 */
    public static final String UI_PERMISSION_DETAILS = "ui.permission.details";
    /** 无权限详情。 */
    public static final String UI_PERMISSION_NO_DETAILS = "ui.permission.no_details";
    /** 权限目标未指定。 */
    public static final String UI_PERMISSION_NOT_SPECIFIED = "ui.permission.not_specified";
    /** 未知工具。 */
    public static final String UI_PERMISSION_UNKNOWN_TOOL = "ui.permission.unknown_tool";
    /** 无标题权限请求。 */
    public static final String UI_PERMISSION_UNTITLED_REQUEST = "ui.permission.untitled_request";
    /** 取消权限请求。 */
    public static final String UI_PERMISSION_CANCEL = "ui.permission.cancel";
    /** 拒绝权限请求。 */
    public static final String UI_PERMISSION_REJECT = "ui.permission.reject";
    /** 允许一次。 */
    public static final String UI_PERMISSION_ALLOW_ONCE = "ui.permission.allow_once";
    /** 始终允许。 */
    public static final String UI_PERMISSION_ALLOW_ALWAYS = "ui.permission.allow_always";
    /** 日志标签页。 */
    public static final String UI_LOG_TITLE = "ui.log.title";
    /** 活动标签页。 */
    public static final String UI_ACTIVITY_TITLE = "ui.activity.title";
    /** 活动空状态。 */
    public static final String UI_ACTIVITY_EMPTY = "ui.activity.empty";
    /** 日志空状态。 */
    public static final String UI_LOG_EMPTY = "ui.log.empty";
    /** 状态栏初始文本。 */
    public static final String UI_STATUS_READY = "ui.status.ready";
    /** 状态栏工作区。 */
    public static final String UI_STATUS_WORKSPACE = "ui.status.workspace";
    /** 连接中。 */
    public static final String UI_STATUS_CONNECTING = "ui.status.connecting";
    /** 已连接。 */
    public static final String UI_STATUS_CONNECTED = "ui.status.connected";
    /** 发送中。 */
    public static final String UI_STATUS_SENDING = "ui.status.sending";
    /** 取消中。 */
    public static final String UI_STATUS_CANCELLING = "ui.status.cancelling";
    /** 本轮完成。 */
    public static final String UI_STATUS_FINISHED = "ui.status.finished";
    /** 无会话。 */
    public static final String UI_ERROR_NO_SESSION = "ui.error.no_session";
    /** 任务运行中。 */
    public static final String UI_ERROR_BUSY = "ui.error.busy";
    /** Agent 启动失败。 */
    public static final String UI_ERROR_START = "ui.error.start";
    /** 会话创建失败。 */
    public static final String UI_ERROR_SESSION = "ui.error.session";
    /** 提示词失败。 */
    public static final String UI_ERROR_PROMPT = "ui.error.prompt";
    /** 无可用 Agent。 */
    public static final String UI_ERROR_NO_AGENT = "ui.error.no_agent";
    /** 工作区无效。 */
    public static final String UI_ERROR_INVALID_WORKSPACE = "ui.error.invalid_workspace";
    /** 运行中禁止切换工作区。 */
    public static final String UI_ERROR_WORKSPACE_BUSY = "ui.error.workspace_busy";
    /** 权限被拒绝。 */
    public static final String UI_PERMISSION_DENIED = "ui.permission.denied";
    /** 工作区已切换。 */
    public static final String UI_WORKSPACE_OPENED = "ui.workspace.opened";
    /** 应用启动失败。 */
    public static final String UI_ERROR_STARTUP = "ui.error.startup";

    /** 面板头：新建文件。 */
    public static final String UI_PANEL_NEW_FILE = "ui.panel.new_file";
    /** 面板头：刷新。 */
    public static final String UI_PANEL_REFRESH = "ui.panel.refresh";
    /** 面板头：新建会话。 */
    public static final String UI_PANEL_NEW_SESSION = "ui.panel.new_session";
    /** 标题栏：项目切换入口说明。 */
    public static final String UI_TITLEBAR_PROJECT_SWITCH = "ui.titlebar.project_switch";
    /** 标题栏：Agent 与状态摘要。 */
    public static final String UI_TITLEBAR_SESSION = "ui.titlebar.session";
    /** 会话头：Details 按钮。 */
    public static final String UI_SESSION_DETAILS = "ui.session.details";
    /** 源码管理面板标题。 */
    public static final String UI_GIT_SOURCE_CONTROL = "ui.git.source_control";
    /** Git 分组：已暂存。 */
    public static final String UI_GIT_GROUP_STAGED = "ui.git.group_staged";
    /** Git 分组：未暂存。 */
    public static final String UI_GIT_GROUP_UNSTAGED = "ui.git.group_unstaged";
    /** Git 分组：未跟踪。 */
    public static final String UI_GIT_GROUP_UNTRACKED = "ui.git.group_untracked";
    /** Git：工作区存在未提交更改。 */
    public static final String UI_GIT_DIRTY = "ui.git.dirty";
    /** Git 面板底部只读说明。 */
    public static final String UI_GIT_NOTE = "ui.git.note";
    /** 状态栏：日志面板按钮。 */
    public static final String UI_STATUS_LOGS = "ui.status.logs";
    /** 状态栏：活动面板按钮。 */
    public static final String UI_STATUS_ACTIVITY = "ui.status.activity";
    /** 状态栏：Git 面板按钮。 */
    public static final String UI_STATUS_GIT = "ui.status.git";
    /** 状态栏：该面板尚未提供。 */
    public static final String UI_STATUS_LATER = "ui.status.later";
    /** 输入器：发送快捷键提示。 */
    public static final String UI_CHAT_COMPOSER_HINT = "ui.chat.composer_hint";
    /** 输入器：当前没有可用会话。 */
    public static final String UI_CHAT_NOT_CONNECTED = "ui.chat.not_connected";

    /** 工具类禁止实例化。 */
    private I18nKeys() {
    }
}
