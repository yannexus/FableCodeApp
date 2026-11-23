package com.fablecode.i18n;

/**
 * 国际化 message key 常量。
 *
 * <p>命名约定：{@code 模块.场景.含义}，全小写下划线分词。UI 与命令行不得手写 key 字面量。</p>
 */
public final class I18nKeys {

    /** 应用名称。 */
    public static final String APP_NAME = "app.name";

    /** 通用动作：复制。 */
    public static final String ACTION_COPY = "action.copy";
    /** 通用动作：已复制。 */
    public static final String ACTION_COPIED = "action.copied";

    /** 活动栏：工作区。 */
    public static final String ACTIVITY_WORKSPACE = "activity.workspace";
    /** 活动栏：Agent 会话。 */
    public static final String ACTIVITY_SESSIONS = "activity.sessions";
    /** 活动栏：源码管理。 */
    public static final String ACTIVITY_GIT = "activity.git";
    /** 活动栏：设置。 */
    public static final String ACTIVITY_SETTINGS = "activity.settings";

    /** 左面板标题：工作区。 */
    public static final String WORKSPACE_TITLE = "workspace.title";
    /** 工作区空态标题。 */
    public static final String WORKSPACE_EMPTY_TITLE = "workspace.empty.title";
    /** 工作区空态说明。 */
    public static final String WORKSPACE_EMPTY_BODY = "workspace.empty.body";

    /** 左面板标题：会话列表。 */
    public static final String SESSIONS_TITLE = "sessions.title";
    /** 新建会话。 */
    public static final String SESSIONS_NEW = "sessions.new";
    /** 会话空态标题。 */
    public static final String SESSIONS_EMPTY_TITLE = "sessions.empty.title";
    /** 会话空态说明。 */
    public static final String SESSIONS_EMPTY_BODY = "sessions.empty.body";

    /** 右面板标题：源码管理。 */
    public static final String GIT_TITLE = "git.title";
    /** 源码管理空态。 */
    public static final String GIT_NO_REPO = "git.no_repo";

    /** 会话空态标题。 */
    public static final String CONVERSATION_EMPTY_TITLE = "conversation.empty.title";
    /** 会话空态说明（参数：Agent 名）。 */
    public static final String CONVERSATION_EMPTY_BODY = "conversation.empty.body";
    /** 消息身份：用户。 */
    public static final String CONVERSATION_YOU = "conversation.you";
    /** 消息身份：未命名 Agent。 */
    public static final String CONVERSATION_AGENT = "conversation.agent";
    /** 会话流：回到最新内容。 */
    public static final String CONVERSATION_JUMP_LATEST = "conversation.jump_latest";
    /** 会话流：回到最新内容（带未读条数，参数：条数）。 */
    public static final String CONVERSATION_JUMP_LATEST_COUNT = "conversation.jump_latest.count";
    /** 输入器占位（参数：Agent 名）。 */
    public static final String COMPOSER_PLACEHOLDER = "composer.placeholder";
    /** 输入器提示。 */
    public static final String COMPOSER_HINT = "composer.hint";
    /** 发送。 */
    public static final String COMPOSER_SEND = "composer.send";

    /** 抽屉页签：输出。 */
    public static final String DRAWER_OUTPUT = "ui.drawer.output";
    /** 抽屉页签：日志。 */
    public static final String DRAWER_LOGS = "ui.drawer.logs";
    /** 抽屉折叠按钮（复用已有 key）。 */
    public static final String DRAWER_COLLAPSE = "ui.drawer.collapse";
    /** 抽屉空态：输出。 */
    public static final String DRAWER_OUTPUT_EMPTY = "ui.drawer.output_empty";
    /** 抽屉空态：日志。 */
    public static final String DRAWER_LOGS_EMPTY = "ui.drawer.logs_empty";
    /** 抽屉输出页签的说明（复用已有 key）。 */
    public static final String DRAWER_OUTPUT_NOTE = "ui.drawer.output_note";

    /** 状态栏：就绪。 */
    public static final String STATUS_READY = "status.ready";
    /** 状态栏：未打开项目。 */
    public static final String STATUS_NO_PROJECT = "status.no_project";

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
    /** 历史会话恢复失败。 */
    public static final String ACP_ERROR_SESSION_LOAD = "acp.error.session_load";
    /** Agent 不支持 session/load。 */
    public static final String ACP_ERROR_LOAD_UNSUPPORTED = "acp.error.load_unsupported";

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
    /** Agent 正在连接。 */
    public static final String UI_AGENT_STATUS_CONNECTING = "ui.agent.status.connecting";
    /** Agent 正在思考。 */
    public static final String UI_AGENT_STATUS_THINKING = "ui.agent.status.thinking";
    /** 会话底部通用工作提示，不与工具组思考文本混用。 */
    public static final String UI_CHAT_ACTIVITY_WORKING = "ui.chat.activity.working";
    /** Agent 正在运行工具。 */
    public static final String UI_AGENT_STATUS_RUNNING_TOOL = "ui.agent.status.running_tool";
    /** Agent 正在执行命令。 */
    public static final String UI_AGENT_STATUS_RUNNING_COMMAND = "ui.agent.status.running_command";
    /** Agent 正在编辑文件。 */
    public static final String UI_AGENT_STATUS_EDITING = "ui.agent.status.editing";
    /** Agent 正在读取文件。 */
    public static final String UI_AGENT_STATUS_READING = "ui.agent.status.reading";
    /** Agent 正在抓取网页 / 远程资源。 */
    public static final String UI_AGENT_STATUS_FETCHING = "ui.agent.status.fetching";
    /** Agent 正在新建 / 写入文件。 */
    public static final String UI_AGENT_STATUS_WRITING = "ui.agent.status.writing";
    /** Agent 等待审批。 */
    public static final String UI_AGENT_STATUS_WAITING_APPROVAL = "ui.agent.status.waiting_approval";
    /** Agent 正在取消。 */
    public static final String UI_AGENT_STATUS_CANCELLING = "ui.agent.status.cancelling";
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
    /** 项目浮层：打开文件夹。 */
    public static final String UI_TITLEBAR_OPEN_FOLDER = "ui.titlebar.open_folder";
    /** 项目浮层：最近工作区分组标题。 */
    public static final String UI_TITLEBAR_RECENT = "ui.titlebar.recent";
    /** 目录选择器标题。 */
    public static final String UI_TITLEBAR_CHOOSE_FOLDER = "ui.titlebar.choose_folder";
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
    /** 状态栏：开合底部抽屉。 */
    public static final String UI_STATUS_DRAWER = "ui.status.drawer";
    /** 状态栏：Git 面板按钮。 */
    public static final String UI_STATUS_GIT = "ui.status.git";
    /** 状态栏：该面板尚未提供。 */
    public static final String UI_STATUS_LATER = "ui.status.later";
    /** 输入器：发送快捷键提示。 */
    public static final String UI_CHAT_COMPOSER_HINT = "ui.chat.composer_hint";
    /** 输入器：当前没有可用会话。 */
    public static final String UI_CHAT_NOT_CONNECTED = "ui.chat.not_connected";
    /** 输入器：运行中提示（可继续编辑草稿）。 */
    public static final String UI_CHAT_COMPOSER_RUNNING = "ui.chat.composer_running";
    /** 输入器：等待审批提示。 */
    public static final String UI_CHAT_COMPOSER_WAITING = "ui.chat.composer_waiting";
    /** 输入器：历史回放中提示（发送暂不可用）。 */
    public static final String UI_CHAT_COMPOSER_RESTORING = "ui.chat.composer_restoring";
    /** 输入器：取消中提示。 */
    public static final String UI_CHAT_COMPOSER_STOPPING = "ui.chat.composer_stopping";
    /** 输入器：连接失败提示。 */
    public static final String UI_CHAT_COMPOSER_FAILED = "ui.chat.composer_failed";

    /** 发送按钮说明。 */
    public static final String UI_CHAT_SEND_HINT = "ui.chat.send_hint";
    /** 停止按钮说明。 */
    public static final String UI_CHAT_STOP_HINT = "ui.chat.stop_hint";
    /** 停止中按钮文案。 */
    public static final String UI_CHAT_STOPPING = "ui.chat.stopping";

    /** 代码块：复制。 */
    public static final String UI_CHAT_COPY = "ui.chat.copy";
    /** 代码块：已复制。 */
    public static final String UI_CHAT_COPIED = "ui.chat.copied";
    /** 代码块：复制失败。 */
    public static final String UI_CHAT_COPY_FAILED = "ui.chat.copy_failed";
    /** 代码块：无标题占位。 */
    public static final String UI_CHAT_CODE_UNTITLED = "ui.chat.code_untitled";

    /** 会话状态：等待权限。 */
    public static final String UI_SESSION_WAITING_APPROVAL = "ui.session.waiting_approval";
    /** 会话状态：取消中。 */
    public static final String UI_SESSION_CANCELLING = "ui.session.cancelling";
    /** 会话状态：失败。 */
    public static final String UI_SESSION_FAILED = "ui.session.failed";
    /** Agent 就绪。 */
    public static final String UI_AGENT_STATUS_READY = "ui.agent.status.ready";

    /** 工具状态：排队中。 */
    public static final String UI_CHAT_TOOL_STATUS_QUEUED = "ui.chat.tool_status.queued";
    /** 工具状态：运行中。 */
    public static final String UI_CHAT_TOOL_STATUS_RUNNING = "ui.chat.tool_status.running";
    /** 工具状态：等待审批。 */
    public static final String UI_CHAT_TOOL_STATUS_WAITING = "ui.chat.tool_status.waiting";
    /** 工具状态：已完成。 */
    public static final String UI_CHAT_TOOL_STATUS_COMPLETED = "ui.chat.tool_status.completed";
    /** 工具状态：失败。 */
    public static final String UI_CHAT_TOOL_STATUS_FAILED = "ui.chat.tool_status.failed";
    /** 工具状态：已取消。 */
    public static final String UI_CHAT_TOOL_STATUS_CANCELLED = "ui.chat.tool_status.cancelled";
    /** 工具状态：被拒绝（权限拒绝，视觉上按失败处理）。 */
    public static final String UI_CHAT_TOOL_STATUS_REJECTED = "ui.chat.tool_status.rejected";

    /** 工具名：编辑。 */
    public static final String UI_CHAT_TOOL_EDIT = "ui.chat.tool.edit";
    /** 工具名：命令。 */
    public static final String UI_CHAT_TOOL_COMMAND = "ui.chat.tool.command";
    /** 工具名：命令分项的完成态标签（Ran + 任务描述）。 */
    public static final String UI_CHAT_TOOL_COMMAND_RAN = "ui.chat.tool.command_ran";
    /** 工具名：读取。 */
    public static final String UI_CHAT_TOOL_READ = "ui.chat.tool.read";
    /** 工具名：其他。 */
    public static final String UI_CHAT_TOOL_OTHER = "ui.chat.tool.other";
    /** 汇总中的命令调用数。 */
    public static final String UI_TOOLS_SUMMARY_COMMAND = "ui.tools.summary.command";
    /** 汇总中的编辑调用数。 */
    public static final String UI_TOOLS_SUMMARY_EDIT = "ui.tools.summary.edit";
    /** 汇总中的读取调用数。 */
    public static final String UI_TOOLS_SUMMARY_READ = "ui.tools.summary.read";
    /** 汇总中的搜索调用数。 */
    public static final String UI_TOOLS_SUMMARY_SEARCH = "ui.tools.summary.search";
    /** 汇总中的抓取调用数。 */
    public static final String UI_TOOLS_SUMMARY_FETCH = "ui.tools.summary.fetch";
    /** 新建文件工具汇总短语。 */
    public static final String UI_TOOLS_SUMMARY_WRITE = "ui.tools.summary.write";
    /** 汇总中的子代理调用数。 */
    public static final String UI_TOOLS_SUMMARY_SUBAGENT = "ui.tools.summary.subagent";
    /** 汇总中的其它调用数。 */
    public static final String UI_TOOLS_SUMMARY_OTHER = "ui.tools.summary.other";
    /** 汇总中的失败数。 */
    public static final String UI_TOOLS_SUMMARY_FAILED = "ui.tools.summary.failed";
    /** 汇总中的取消数。 */
    public static final String UI_TOOLS_SUMMARY_CANCELLED = "ui.tools.summary.cancelled";
    /** 计数与当前操作的连接格式。 */
    public static final String UI_TOOLS_SUMMARY_ACTIVE = "ui.tools.summary.active";
    /** 分类计数分隔符。 */
    public static final String UI_TOOLS_SUMMARY_SEPARATOR = "ui.tools.summary.separator";
    /** 汇总中的状态后缀分隔符。 */
    public static final String UI_TOOLS_SUMMARY_STATUS_SEPARATOR = "ui.tools.summary.status_separator";
    /** 展开工具组的无障碍提示。 */
    public static final String UI_TOOLS_EXPAND = "ui.tools.expand";
    /** 收起工具组的无障碍提示。 */
    public static final String UI_TOOLS_COLLAPSE = "ui.tools.collapse";

    /** 搜索工具固定标签。 */
    public static final String UI_CHAT_TOOL_SEARCH = "ui.chat.tool.search";
    /** 抓取工具固定标签。 */
    public static final String UI_CHAT_TOOL_FETCH = "ui.chat.tool.fetch";
    /** 新建文件工具固定标签。 */
    public static final String UI_CHAT_TOOL_WRITE = "ui.chat.tool.write";
    /** 子代理工具固定标签。 */
    public static final String UI_CHAT_TOOL_SUBAGENT = "ui.chat.tool.subagent";

    /** 工具状态：命令退出码 0（预览 fixture 用，逻辑填充阶段随 fixture 删除）。 */
    public static final String UI_CHAT_TOOL_STATUS_EXIT_ZERO = "ui.chat.tool_status.exit_zero";

    /**
     * 命令工具失败时的状态文案（原型 Exit 1）。
     */
    public static final String UI_CHAT_TOOL_STATUS_EXIT_ONE = "ui.chat.tool_status.exit_one";
    /** 输入器占位：带 Agent 名称（原型 "Message OpenCode…"）。 */
    public static final String UI_CHAT_PLACEHOLDER_AGENT = "ui.chat.placeholder_agent";
    /** 输入器占位：运行中（可继续写下一句）。 */
    public static final String UI_CHAT_PLACEHOLDER_RUNNING = "ui.chat.placeholder_running";
    /** 输入器占位：等待审批。 */
    public static final String UI_CHAT_PLACEHOLDER_WAITING = "ui.chat.placeholder_waiting";
    /** 输入器占位：历史回放中。 */
    public static final String UI_CHAT_PLACEHOLDER_RESTORING = "ui.chat.placeholder_restoring";
    /** 输入器可访问名称（与占位文案分开，避免占位消失后失去名称）。 */
    public static final String UI_CHAT_INPUT_LABEL = "ui.chat.input_label";
    /** 只有图片、没有文字时的会话标题 / 活动摘要。 */
    public static final String UI_CHAT_IMAGE_ONLY = "ui.chat.image_only";
    /** 只有文件、没有文字时的会话标题 / 活动摘要。 */
    public static final String UI_CHAT_FILES_ONLY = "ui.chat.files_only";
    /** 只有一个文件时的会话标题 / 活动摘要（避免 1 files）。 */
    public static final String UI_CHAT_FILE_ONLY_ONE = "ui.chat.files_only_one";
    /** 剪贴板图片入队后的展示名。 */
    public static final String UI_IMAGE_CLIPBOARD_NAME = "ui.image.clipboard_name";
    /** 当前 Agent 不支持图片提示。 */
    public static final String UI_IMAGE_UNSUPPORTED = "ui.image.unsupported";
    /** 图片文件读取失败提示。 */
    public static final String UI_IMAGE_READ_FAILED = "ui.image.read_failed";
    /** 图片过大提示。 */
    public static final String UI_IMAGE_TOO_LARGE = "ui.image.too_large";
    /** 图片数量超限提示。 */
    public static final String UI_IMAGE_TOO_MANY = "ui.image.too_many";
    /** 历史里图片文件丢失时的占位。 */
    public static final String UI_IMAGE_UNAVAILABLE = "ui.image.unavailable";
    /** 缩略图删除按钮的无障碍名称。 */
    public static final String UI_IMAGE_REMOVE = "ui.image.remove";
    /** 双击缩略图打开的图片预览标题。 */
    public static final String UI_IMAGE_PREVIEW_TITLE = "ui.image.preview_title";

    /** 输入器附件按钮的 tooltip / 无障碍名称。 */
    public static final String UI_FILE_ATTACH = "ui.file.attach";
    /** 文件选择对话框标题。 */
    public static final String UI_FILE_ATTACH_TITLE = "ui.file.attach_title";
    /** 文件 chip 删除按钮的无障碍名称（参数是文件名）。 */
    public static final String UI_FILE_REMOVE = "ui.file.remove";
    /** 文件数量超限提示（参数是上限）。 */
    public static final String UI_FILE_TOO_MANY = "ui.file.too_many";
    /** 目录不能附着（参数是目录名列表）。 */
    public static final String UI_FILE_FOLDER = "ui.file.folder";
    /** 文件丢失或不可读（参数是文件名列表）。 */
    public static final String UI_FILE_UNREADABLE = "ui.file.unreadable";
    /** 文件丢失后的占位。 */
    public static final String UI_FILE_UNAVAILABLE = "ui.file.unavailable";
    /** 工作区外文件的 tooltip 前缀。 */
    public static final String UI_FILE_OUTSIDE_WORKSPACE = "ui.file.outside_workspace";
    /** 拖拽悬停时覆盖层的提示。 */
    public static final String UI_FILE_DROP_HINT = "ui.file.drop_hint";
    /** 文件 chip tooltip 的「只发引用」说明。 */
    public static final String UI_FILE_REFERENCE = "ui.file.reference";
    /** 发送时文件已消失的提示（参数是数量）。 */
    public static final String UI_FILE_MISSING_NOTE = "ui.file.missing_note";

    /** 空态：短标题。 */
    public static final String UI_CHAT_EMPTY_TITLE = "ui.chat.empty_title";
    /** 空态：一句说明（带 Agent 名称占位）。 */
    public static final String UI_CHAT_EMPTY_BODY = "ui.chat.empty_body";
    /** 空态：未连接 Agent 时的通用说明。 */
    public static final String UI_CHAT_EMPTY_BODY_NO_AGENT = "ui.chat.empty_body_no_agent";
    /** 空态：唯一的示例行动（只填草稿，不直接发送）。 */
    public static final String UI_CHAT_EMPTY_ACTION = "ui.chat.empty_action";
    /** 系统提示：已切换分支（预览 fixture 用）。 */
    public static final String UI_CHAT_NOTE_BRANCH_SWITCHED = "ui.chat.note.branch_switched";

    /** 系统提示：带未提交更改的分支切换（参数是分支名）。 */
    public static final String UI_CHAT_NOTE_BRANCH_SWITCHED_DIRTY = "ui.chat.note.branch_switched_dirty";

    /** 系统提示：分支切换失败（参数是分支名与原因）。 */
    public static final String UI_CHAT_NOTE_BRANCH_SWITCH_FAILED = "ui.chat.note.branch_switch_failed";

    /** Output 页签。 */
    public static final String UI_OUTPUT_TITLE = "ui.output.title";

    /** 抽屉：收起按钮（tooltip / 可访问名称）。 */
    public static final String UI_DRAWER_COLLAPSE = "ui.drawer.collapse";

    /** Output 页顶部说明。 */
    public static final String UI_DRAWER_OUTPUT_NOTE = "ui.drawer.output_note";

    /** Output 页空态。 */
    public static final String UI_OUTPUT_EMPTY = "ui.output.empty";

    /** 日志级别过滤：全部。 */
    public static final String UI_LOG_LEVEL_ALL = "ui.logs.level_all";

    /** 日志通道过滤：全部。 */
    public static final String UI_LOG_CHANNEL_ALL = "ui.logs.channel_all";

    /** 日志跟随开关。 */
    public static final String UI_LOG_FOLLOW = "ui.logs.follow";

    /** 日志缓冲行数（占位 0）。 */
    public static final String UI_LOG_BUFFER = "ui.logs.buffer";

    /** 日志 Clear view。 */
    public static final String UI_LOG_CLEAR = "ui.logs.clear";

    /** 日志 Open log directory。 */
    public static final String UI_LOG_OPEN_DIR = "ui.logs.open_dir";

    /** 日志 Export diagnostics。 */
    public static final String UI_LOG_EXPORT = "ui.logs.export";

    /** 导出未实现时的说明。 */
    public static final String UI_LOG_EXPORT_UNAVAILABLE = "ui.logs.export_unavailable";

    /** 过滤条件没有匹配行。 */
    public static final String UI_LOG_FILTER_EMPTY = "ui.logs.filter_empty";

    /** 审批块：标题。 */
    public static final String UI_APPROVAL_TITLE = "ui.approval.title";

    /** 审批块：副标题（带 Agent 名称）。 */
    public static final String UI_APPROVAL_SUBTITLE = "ui.approval.subtitle";

    /** 审批块：Agent 名称未知时的兜底称呼。 */
    public static final String UI_APPROVAL_AGENT_FALLBACK = "ui.approval.agent_fallback";

    /** 审批块：工具键名。 */
    public static final String UI_APPROVAL_TOOL = "ui.approval.tool";

    /** 审批块：目标键名。 */
    public static final String UI_APPROVAL_TARGET = "ui.approval.target";

    /** 审批块：目标缺失时的占位。 */
    public static final String UI_APPROVAL_TARGET_UNSPECIFIED = "ui.approval.target_unspecified";

    /** 审批块：请求原文小节标题。 */
    public static final String UI_APPROVAL_REQUEST = "ui.approval.request";

    /** 审批块：风险说明（含粗体标记）。 */
    public static final String UI_APPROVAL_NOTE = "ui.approval.note";

    /** 审批块：额外待处理计数。 */
    public static final String UI_APPROVAL_PENDING_MORE = "ui.approval.pending_more";

    /** 审批块：取消整个请求。 */
    public static final String UI_APPROVAL_CANCEL = "ui.approval.cancel";

    /** 审批块：复制目标。 */
    public static final String UI_APPROVAL_COPY_TARGET = "ui.approval.copy_target";

    /** 结果行：允许一次。 */
    public static final String UI_APPROVAL_ALLOWED_ONCE = "ui.approval.allowed_once";

    /** 结果行：始终允许。 */
    public static final String UI_APPROVAL_ALWAYS_ALLOWED = "ui.approval.always_allowed";

    /** 结果行：已拒绝。 */
    public static final String UI_APPROVAL_REJECTED = "ui.approval.rejected";

    /** 结果行：已取消。 */
    public static final String UI_APPROVAL_CANCELLED = "ui.approval.cancelled";

    /** 结果行：详情。 */
    public static final String UI_APPROVAL_DETAILS = "ui.approval.details";

    /** 会话头：回到待处理请求。 */
    public static final String UI_APPROVAL_REVIEW = "ui.approval.review";

    /** 错误块：连接已失效的摘要。 */
    public static final String UI_ERROR_CONNECTION_LOST = "ui.error.connection_lost";

    /** 错误块：连接失效的影响与下一步。 */
    public static final String UI_ERROR_CONNECTION_LOST_IMPACT = "ui.error.connection_lost_impact";

    /** 错误块动作：重新连接。 */
    public static final String UI_ERROR_RECONNECT = "ui.error.reconnect";

    /** 错误块动作：重试（需用户明确触发）。 */
    public static final String UI_ERROR_RETRY = "ui.error.retry";

    /** 错误块动作：打开日志查看技术详情。 */
    public static final String UI_ERROR_OPEN_LOGS = "ui.error.open_logs";

    /** 错误块正文：Agent / 传输层返回的原生错误（参数是脱敏后的文本）。 */
    public static final String UI_ERROR_NATIVE_DETAIL = "ui.error.native_detail";

    /** 状态栏：日志文件不可写，仅在内存保留。 */
    public static final String UI_STATUS_LOGS_UNWRITABLE = "ui.status.logs_unwritable";

    /** 设置页：左侧导航标题。 */
    public static final String UI_SETTINGS_NAV_TITLE = "ui.settings.nav_title";

    /** 设置页：Agents 分区名（导航项与状态栏）。 */
    public static final String UI_SETTINGS_NAV_AGENTS = "ui.settings.nav_agents";

    /** 设置页：Logging 分区名。 */
    public static final String UI_SETTINGS_NAV_LOGGING = "ui.settings.nav_logging";

    /** 设置页：Git 分区名。 */
    public static final String UI_SETTINGS_NAV_GIT = "ui.settings.nav_git";

    /** 设置页：About 分区名。 */
    public static final String UI_SETTINGS_NAV_ABOUT = "ui.settings.nav_about";

    /** 设置页：状态栏里的「Settings · 分区」格式。 */
    public static final String UI_SETTINGS_STATUS = "ui.settings.status";

    /** Agents 页：标题。 */
    public static final String UI_SETTINGS_AGENTS_TITLE = "ui.settings.agents.title";

    /** Agents 页：描述。 */
    public static final String UI_SETTINGS_AGENTS_DESC = "ui.settings.agents.desc";

    /** Agents 页：配置文件来源徽标（用户文件）。 */
    public static final String UI_SETTINGS_AGENTS_SOURCE_USER = "ui.settings.agents.source_user";

    /** Agents 页：配置文件来源徽标（内置默认）。 */
    public static final String UI_SETTINGS_AGENTS_SOURCE_BUILTIN = "ui.settings.agents.source_builtin";

    /** Agents 页：Reload 按钮。 */
    public static final String UI_SETTINGS_AGENTS_RELOAD = "ui.settings.agents.reload";

    /** Agents 页：Open 按钮。 */
    public static final String UI_SETTINGS_AGENTS_OPEN = "ui.settings.agents.open";

    /** Agents 页：Open 在只读时降级为 Copy path。 */
    public static final String UI_SETTINGS_AGENTS_COPY_PATH = "ui.settings.agents.copy_path";

    /** Agents 页：只读横幅文案（含目录占位）。 */
    public static final String UI_SETTINGS_AGENTS_READONLY = "ui.settings.agents.readonly";

    /** Agents 页：表格列名 Name。 */
    public static final String UI_SETTINGS_AGENTS_COL_NAME = "ui.settings.agents.col_name";

    /** Agents 页：表格列名 ID。 */
    public static final String UI_SETTINGS_AGENTS_COL_ID = "ui.settings.agents.col_id";

    /** Agents 页：表格列名 Command。 */
    public static final String UI_SETTINGS_AGENTS_COL_COMMAND = "ui.settings.agents.col_command";

    /** Agents 页：表格列名 Default。 */
    public static final String UI_SETTINGS_AGENTS_COL_DEFAULT = "ui.settings.agents.col_default";

    /** Agents 页：表格列名 Enabled。 */
    public static final String UI_SETTINGS_AGENTS_COL_ENABLED = "ui.settings.agents.col_enabled";

    /** Agents 页：工具栏 Add。 */
    public static final String UI_SETTINGS_AGENTS_ADD = "ui.settings.agents.add";

    /** Agents 页：工具栏 Edit。 */
    public static final String UI_SETTINGS_AGENTS_EDIT = "ui.settings.agents.edit";

    /** Agents 页：工具栏 Delete。 */
    public static final String UI_SETTINGS_AGENTS_DELETE = "ui.settings.agents.delete";

    /** Agents 页：工具栏 Set as default。 */
    public static final String UI_SETTINGS_AGENTS_SET_DEFAULT = "ui.settings.agents.set_default";

    /** Agents 页：工具栏 Check command。 */
    public static final String UI_SETTINGS_AGENTS_CHECK = "ui.settings.agents.check";

    /** Agents 页：命令检查结果弹窗标题。 */
    public static final String UI_SETTINGS_AGENTS_CHECK_TITLE = "ui.settings.agents.check_title";

    /** Agents 页：命令检查命中（参数是路径）。 */
    public static final String UI_SETTINGS_AGENTS_CHECK_OK = "ui.settings.agents.check_ok";

    /** Agents 页：命令检查未命中（参数是命令名）。 */
    public static final String UI_SETTINGS_AGENTS_CHECK_MISSING = "ui.settings.agents.check_missing";

    /** Agents 页：命令检查时命令为空。 */
    public static final String UI_SETTINGS_AGENTS_CHECK_EMPTY = "ui.settings.agents.check_empty";

    /** Agents 页：删除确认弹窗标题。 */
    public static final String UI_SETTINGS_AGENTS_DELETE_TITLE = "ui.settings.agents.delete_title";

    /** Agents 页：删除确认弹窗正文（参数是 Agent 名）。 */
    public static final String UI_SETTINGS_AGENTS_DELETE_BODY = "ui.settings.agents.delete_body";

    /** Agents 页：未选中行就点 Edit / Delete / 检查时的提示。 */
    public static final String UI_SETTINGS_AGENTS_SELECT_FIRST = "ui.settings.agents.select_first";

    /** Agents 页：底部说明。 */
    public static final String UI_SETTINGS_AGENTS_FOOT_NOTE = "ui.settings.agents.foot_note";

    /** Agents 页：空列表标题。 */
    public static final String UI_SETTINGS_AGENTS_EMPTY_TITLE = "ui.settings.agents.empty_title";

    /** Agents 页：空列表说明。 */
    public static final String UI_SETTINGS_AGENTS_EMPTY_BODY = "ui.settings.agents.empty_body";

    /** 设置页 Agents：保存失败（校验或写入异常）。 */
    public static final String UI_SETTINGS_AGENTS_SAVE_FAILED = "ui.settings.agents.save_failed";

    /** 设置页 Agents：文件被外部修改的弹窗标题。 */
    public static final String UI_SETTINGS_AGENTS_CONFLICT_TITLE = "ui.settings.agents.conflict_title";

    /** 设置页 Agents：冲突弹窗正文。 */
    public static final String UI_SETTINGS_AGENTS_CONFLICT_BODY = "ui.settings.agents.conflict_body";

    /** 设置页 Agents：覆盖写入按钮。 */
    public static final String UI_SETTINGS_AGENTS_OVERWRITE = "ui.settings.agents.overwrite";

    /** 设置页 Agents：重新载入失败。 */
    public static final String UI_SETTINGS_AGENTS_RELOAD_FAILED = "ui.settings.agents.reload_failed";

    /** 设置页通用：未保存提示。 */
    public static final String UI_SETTINGS_UNSAVED = "ui.settings.unsaved";

    /** 设置页通用：取消按钮。 */
    public static final String UI_SETTINGS_CANCEL = "ui.settings.cancel";

    /** 设置页通用：保存按钮。 */
    public static final String UI_SETTINGS_SAVE = "ui.settings.save";

    /** Logging 页：标题。 */
    public static final String UI_SETTINGS_LOGGING_TITLE = "ui.settings.logging.title";

    /** Logging 页：描述。 */
    public static final String UI_SETTINGS_LOGGING_DESC = "ui.settings.logging.desc";

    /** Logging 页：即时生效分组标题。 */
    public static final String UI_SETTINGS_LOGGING_NOW = "ui.settings.logging.section_now";

    /** Logging 页：下次启动生效分组标题。 */
    public static final String UI_SETTINGS_LOGGING_RESTART = "ui.settings.logging.section_restart";

    /** Logging 页：日志级别行标题。 */
    public static final String UI_SETTINGS_LOGGING_LEVEL = "ui.settings.logging.level";

    /** Logging 页：日志级别行说明。 */
    public static final String UI_SETTINGS_LOGGING_LEVEL_DESC = "ui.settings.logging.level_desc";

    /** Logging 页：ACP 协议级别行标题。 */
    public static final String UI_SETTINGS_LOGGING_ACP_LEVEL = "ui.settings.logging.acp_level";

    /** Logging 页：ACP 协议级别行说明。 */
    public static final String UI_SETTINGS_LOGGING_ACP_LEVEL_DESC = "ui.settings.logging.acp_level_desc";

    /** Logging 页：缓冲行数行标题。 */
    public static final String UI_SETTINGS_LOGGING_BUFFER = "ui.settings.logging.buffer";

    /** Logging 页：缓冲行数行说明。 */
    public static final String UI_SETTINGS_LOGGING_BUFFER_DESC = "ui.settings.logging.buffer_desc";

    /** Logging 页：协议报文记录开关标题。 */
    public static final String UI_SETTINGS_LOGGING_PROTOCOL = "ui.settings.logging.protocol";

    /** Logging 页：协议报文记录开关说明。 */
    public static final String UI_SETTINGS_LOGGING_PROTOCOL_DESC = "ui.settings.logging.protocol_desc";

    /** Logging 页：会话内容记录开关标题。 */
    public static final String UI_SETTINGS_LOGGING_CONTENT = "ui.settings.logging.content";

    /** Logging 页：会话内容记录开关说明。 */
    public static final String UI_SETTINGS_LOGGING_CONTENT_DESC = "ui.settings.logging.content_desc";

    /** Logging 页：保留天数字段的可访问名称。 */
    public static final String UI_SETTINGS_LOGGING_RETAIN_DAYS = "ui.settings.logging.retain_days";

    /** Logging 页：单文件大小字段的可访问名称。 */
    public static final String UI_SETTINGS_LOGGING_MAX_SIZE = "ui.settings.logging.max_size";

    /** Logging 页：轮转行标题。 */
    public static final String UI_SETTINGS_LOGGING_ROTATION = "ui.settings.logging.rotation";

    /** Logging 页：轮转行说明。 */
    public static final String UI_SETTINGS_LOGGING_ROTATION_DESC = "ui.settings.logging.rotation_desc";

    /** Logging 页：轮转保留天数单位前的引导词。 */
    public static final String UI_SETTINGS_LOGGING_KEEP = "ui.settings.logging.keep";

    /** Logging 页：天数单位。 */
    public static final String UI_SETTINGS_LOGGING_DAYS = "ui.settings.logging.days";

    /** Logging 页：单文件夹大小单位。 */
    public static final String UI_SETTINGS_LOGGING_MB = "ui.settings.logging.mb";

    /** Logging 页：打开日志目录按钮。 */
    public static final String UI_SETTINGS_LOGGING_OPEN_DIR = "ui.settings.logging.open_dir";

    /** Logging 页：底部说明。 */
    public static final String UI_SETTINGS_LOGGING_FOOT_NOTE = "ui.settings.logging.foot_note";

    /** Git 页：标题。 */
    public static final String UI_SETTINGS_GIT_TITLE = "ui.settings.git.title";

    /** Git 页：描述。 */
    public static final String UI_SETTINGS_GIT_DESC = "ui.settings.git.desc";

    /** Git 页：状态刷新分组标题。 */
    public static final String UI_SETTINGS_GIT_SECTION_REFRESH = "ui.settings.git.section_refresh";

    /** Git 页：自动刷新开关标题。 */
    public static final String UI_SETTINGS_GIT_ENABLED = "ui.settings.git.enabled";

    /** Git 页：自动刷新开关说明。 */
    public static final String UI_SETTINGS_GIT_ENABLED_DESC = "ui.settings.git.enabled_desc";

    /** Git 页：刷新间隔行标题。 */
    public static final String UI_SETTINGS_GIT_INTERVAL = "ui.settings.git.interval";

    /** Git 页：刷新间隔行说明。 */
    public static final String UI_SETTINGS_GIT_INTERVAL_DESC = "ui.settings.git.interval_desc";

    /** Git 页：分支切换分组标题。 */
    public static final String UI_SETTINGS_GIT_SECTION_SWITCH = "ui.settings.git.section_switch";

    /** Git 页：Agent 任务中允许切换分支开关标题。 */
    public static final String UI_SETTINGS_GIT_ALLOW_SWITCH = "ui.settings.git.allow_switch";

    /** Git 页：Agent 任务中允许切换分支开关说明。 */
    public static final String UI_SETTINGS_GIT_ALLOW_SWITCH_DESC = "ui.settings.git.allow_switch_desc";

    /** Git 页：刷新间隔单位（秒）。 */
    public static final String UI_SETTINGS_GIT_SECONDS = "ui.settings.git.seconds";

    /** Git 页：底部说明。 */
    public static final String UI_SETTINGS_GIT_FOOT_NOTE = "ui.settings.git.foot_note";

    /** Git 页：保存失败提示。 */
    public static final String UI_SETTINGS_GIT_SAVE_FAILED = "ui.settings.git.save_failed";

    /** About 页：标题。 */
    public static final String UI_SETTINGS_ABOUT_TITLE = "ui.settings.about.title";

    /** About 页：描述。 */
    public static final String UI_SETTINGS_ABOUT_DESC = "ui.settings.about.desc";

    /** About 页：版本键。 */
    public static final String UI_SETTINGS_ABOUT_VERSION = "ui.settings.about.version";

    /** About 页：运行时键。 */
    public static final String UI_SETTINGS_ABOUT_RUNTIME = "ui.settings.about.runtime";

    /** About 页：平台键。 */
    public static final String UI_SETTINGS_ABOUT_PLATFORM = "ui.settings.about.platform";

    /** About 页：配置文件键。 */
    public static final String UI_SETTINGS_ABOUT_CONFIG = "ui.settings.about.config";

    /** About 页：日志目录键。 */
    public static final String UI_SETTINGS_ABOUT_LOGS = "ui.settings.about.logs";

    /** About 页：语言键。 */
    public static final String UI_SETTINGS_ABOUT_LANGUAGE = "ui.settings.about.language";

    /** About 页：语言取值（首期固定 en-US，仅展示）。 */
    public static final String UI_SETTINGS_ABOUT_LANGUAGE_VALUE = "ui.settings.about.language_value";

    /** About 页：第三方许可分区标题。 */
    public static final String UI_SETTINGS_ABOUT_LICENSES = "ui.settings.about.licenses";

    /** About 页：底部说明。 */
    public static final String UI_SETTINGS_ABOUT_FOOT_NOTE = "ui.settings.about.foot_note";

    /** 通用：Copy path 按钮。 */
    public static final String UI_COMMON_COPY_PATH = "ui.common.copy_path";

    /** 通用：Open 按钮。 */
    public static final String UI_COMMON_OPEN = "ui.common.open";

    /** 通用：空列表占位（文件树）。 */
    public static final String UI_COMMON_NO_FILES = "ui.common.no_files";

    /** 通用：空列表占位（下拉选择）。 */
    public static final String UI_COMMON_NO_OPTIONS = "ui.common.no_options";

    /** 通用：空列表占位（表格）。 */
    public static final String UI_COMMON_NO_DATA = "ui.common.no_data";

    /** 表格列宽把手（可访问名）。 */
    public static final String UI_COMMON_RESIZE_COLUMN = "ui.common.resize_column";

    /** 通用：弹窗标题栏的关闭按钮（可访问名）。 */
    public static final String UI_COMMON_CLOSE = "ui.common.close";
    /** 通用：取消。 */
    public static final String UI_COMMON_CANCEL = "ui.common.cancel";

    /** 通用确认按钮。 */
    public static final String UI_COMMON_OK = "ui.common.ok";

    /** Agent 编辑弹窗：标题。 */
    public static final String UI_AGENT_EDIT_TITLE = "ui.agent_edit.title";

    /** Agent 编辑弹窗：副标题。 */
    public static final String UI_AGENT_EDIT_SUBTITLE = "ui.agent_edit.subtitle";

    /** Agent 编辑弹窗：关闭按钮。 */
    public static final String UI_AGENT_EDIT_CLOSE = "ui.agent_edit.close";

    /** Agent 编辑弹窗：ID 字段。 */
    public static final String UI_AGENT_EDIT_ID = "ui.agent_edit.id";

    /** Agent 编辑弹窗：Display name 字段。 */
    public static final String UI_AGENT_EDIT_NAME = "ui.agent_edit.name";

    /** Agent 编辑弹窗：Command 字段。 */
    public static final String UI_AGENT_EDIT_COMMAND = "ui.agent_edit.command";

    /** Agent 编辑弹窗：Command 字段说明。 */
    public static final String UI_AGENT_EDIT_COMMAND_HINT = "ui.agent_edit.command_hint";

    /** Agent 编辑弹窗：Arguments 字段。 */
    public static final String UI_AGENT_EDIT_ARGS = "ui.agent_edit.args";

    /** Agent 编辑弹窗：Arguments 字段说明。 */
    public static final String UI_AGENT_EDIT_ARGS_HINT = "ui.agent_edit.args_hint";

    /** Agent 编辑弹窗：Environment 字段。 */
    public static final String UI_AGENT_EDIT_ENV = "ui.agent_edit.env";

    /** Agent 编辑弹窗：Environment 字段说明。 */
    public static final String UI_AGENT_EDIT_ENV_HINT = "ui.agent_edit.env_hint";

    /** Agent 编辑弹窗：环境变量键占位。 */
    public static final String UI_AGENT_EDIT_ENV_KEY = "ui.agent_edit.env_key";

    /** Agent 编辑弹窗：环境变量值占位。 */
    public static final String UI_AGENT_EDIT_ENV_VALUE = "ui.agent_edit.env_value";

    /** Agent 编辑弹窗：移除环境变量。 */
    public static final String UI_AGENT_EDIT_ENV_REMOVE = "ui.agent_edit.env_remove";

    /** Agent 编辑弹窗：新增环境变量。 */
    public static final String UI_AGENT_EDIT_ENV_ADD = "ui.agent_edit.env_add";

    /** Agent 编辑弹窗：Enabled 字段。 */
    public static final String UI_AGENT_EDIT_ENABLED = "ui.agent_edit.enabled";

    /** Agent 编辑弹窗：保存按钮。 */
    public static final String UI_AGENT_EDIT_SAVE = "ui.agent_edit.save";

    /** Agent 编辑弹窗：必填标记的可访问说明。 */
    public static final String UI_AGENT_EDIT_REQUIRED = "ui.agent_edit.required";

    /** Agent 编辑弹窗：新增时的标题。 */
    public static final String UI_AGENT_EDIT_TITLE_ADD = "ui.agent_edit.title_add";

    /** Agent 编辑弹窗：ID 字段说明。 */
    public static final String UI_AGENT_EDIT_ID_HINT = "ui.agent_edit.id_hint";

    /** Agent 编辑弹窗：ID 为空。 */
    public static final String UI_AGENT_EDIT_ERROR_ID_REQUIRED = "ui.agent_edit.error_id_required";

    /** Agent 编辑弹窗：ID 形态非法。 */
    public static final String UI_AGENT_EDIT_ERROR_ID_INVALID = "ui.agent_edit.error_id_invalid";

    /** Agent 编辑弹窗：ID 与其它 Agent 重复。 */
    public static final String UI_AGENT_EDIT_ERROR_ID_DUPLICATE = "ui.agent_edit.error_id_duplicate";

    /** Agent 编辑弹窗：Command 为空。 */
    public static final String UI_AGENT_EDIT_ERROR_COMMAND_REQUIRED = "ui.agent_edit.error_command_required";

    /** 会话列表：相对时间「刚刚」。 */
    public static final String UI_SESSIONS_TIME_NOW = "ui.sessions.time.now";

    /** 会话列表：相对时间「N 分钟前」（参数是分钟数）。 */
    public static final String UI_SESSIONS_TIME_MINUTES = "ui.sessions.time.minutes";

    /** 会话列表：相对时间「N 小时前」（参数是小时数）。 */
    public static final String UI_SESSIONS_TIME_HOURS = "ui.sessions.time.hours";

    /** 会话列表：相对时间「昨天」。 */
    public static final String UI_SESSIONS_TIME_YESTERDAY = "ui.sessions.time.yesterday";

    /** 会话列表：没有提示词时的占位标题。 */
    public static final String UI_SESSIONS_UNTITLED = "ui.sessions.untitled";

    /** 会话级 Agent 选择器提示（§6.3）。 */
    public static final String UI_CHAT_AGENT_PICKER = "ui.chat.agent_picker";
    /** 会话级 Agent 选择器：运行中不可切换的原因。 */
    public static final String UI_CHAT_AGENT_PICKER_LOCKED = "ui.chat.agent_picker_locked";
    /** 会话级 Agent 选择器：跳转设置页。 */
    public static final String UI_CHAT_AGENT_MANAGE = "ui.chat.agent_manage";

    /** Agent 模式选择器标题（§7.3）。 */
    public static final String UI_CHAT_MODE_PICKER = "ui.chat.mode_picker";

    /** Agent 模式选择器的通用底部说明。 */
    public static final String UI_CHAT_MODE_FOOT = "ui.chat.mode_foot";

    /** Agent 模式切换失败。 */
    public static final String UI_CHAT_MODE_CHANGE_FAILED = "ui.chat.mode_change_failed";

    // ---- 页签管理 ----
    /** 页签栏：新建会话。 */
    public static final String UI_TAB_NEW_SESSION = "ui.tab.new_session";
    /** 页签菜单：关闭。 */
    public static final String UI_TAB_CLOSE = "ui.tab.close";
    /** 页签菜单：关闭其它。 */
    public static final String UI_TAB_CLOSE_OTHERS = "ui.tab.close_others";
    /** 页签菜单：全部关闭。 */
    public static final String UI_TAB_CLOSE_ALL = "ui.tab.close_all";

    // ---- 无页签空态 ----
    /** 空页签区标题。 */
    public static final String UI_EMPTY_PANE_TITLE = "ui.empty_pane.title";
    /** 空页签区说明。 */
    public static final String UI_EMPTY_PANE_BODY = "ui.empty_pane.body";
    /** 空页签区：新建会话。 */
    public static final String UI_EMPTY_PANE_NEW_SESSION = "ui.empty_pane.new_session";
    /** 空页签区：打开文件（{0}＝文件名）。 */
    public static final String UI_EMPTY_PANE_OPEN_FILE = "ui.empty_pane.open_file";

    // ---- 文件页签 ----
    /** 文件页签：复制路径。 */
    public static final String UI_FILE_COPY_PATH = "ui.file.copy_path";
    /** 文件页签：已修改徽标。 */
    public static final String UI_FILE_MODIFIED = "ui.file.modified";
    /** 文件页签：二进制文件说明。 */
    public static final String UI_FILE_BINARY = "ui.file.binary";
    /** 文件页签：内容截断说明。 */
    public static final String UI_FILE_TRUNCATED = "ui.file.truncated";

    // ---- 会话头部 ----
    /** 会话详情浮层标题。 */
    public static final String UI_SESSION_DETAILS_TITLE = "ui.session.details_title";
    /** 会话详情：Agent。 */
    public static final String UI_SESSION_AGENT = "ui.session.agent";
    /** 会话详情：Agent 名称与版本（{0}＝名称，{1}＝版本）。 */
    public static final String UI_SESSION_AGENT_VALUE = "ui.session.agent_value";
    /** 会话详情：会话 ID。 */
    public static final String UI_SESSION_ID = "ui.session.id";
    /** 会话详情：工作目录。 */
    public static final String UI_SESSION_CWD = "ui.session.cwd";
    /** 会话详情：协议。 */
    public static final String UI_SESSION_PROTOCOL = "ui.session.protocol";
    /** 会话详情：创建时间。 */
    public static final String UI_SESSION_CREATED = "ui.session.created";
    /** 会话头部：未连接 Agent 时的芯片/名称占位。 */
    public static final String UI_SESSION_AGENT_UNKNOWN = "ui.session.agent_unknown";
    /** 会话头部：当前状态（Working / Waiting / Ready）。 */
    public static final String UI_SESSION_WORKING = "ui.session.working";

    // ---- 输入器补充 ----
    /** 输入器：Agent 选择器标题。 */
    public static final String UI_COMPOSER_AGENT_TITLE = "ui.composer.agent_title";
    /** 输入器：管理 Agent。 */
    public static final String UI_COMPOSER_MANAGE_AGENTS = "ui.composer.manage_agents";
    /** 输入器：模型选择器标题。 */
    public static final String UI_COMPOSER_MODEL_TITLE = "ui.composer.model_title";
    /** 输入器：模型选择器脚注。 */
    public static final String UI_COMPOSER_MODEL_FOOT = "ui.composer.model_foot";
    /** 输入器：尚未拿到模型列表时芯片上的占位文案（不编造模型名）。 */
    public static final String UI_COMPOSER_MODEL_UNKNOWN = "ui.composer.model_unknown";
    /** 输入器：空闲提示。 */
    public static final String UI_COMPOSER_HINT_IDLE = "ui.composer.hint_idle";
    /** 输入器：失败提示。 */
    public static final String UI_COMPOSER_HINT_ERROR = "ui.composer.hint_error";

    /** 输入器：Agent / 模型 / 权限加载行（无 Agent 名时）。 */
    public static final String UI_COMPOSER_LOADING = "ui.composer.loading";
    /** 输入器：Agent / 模型 / 权限加载行（带 Agent 名）。 */
    public static final String UI_COMPOSER_LOADING_AGENT = "ui.composer.loading_agent";
    /** 输入器：上下文计量 tooltip / 无障碍文案。 */
    public static final String UI_COMPOSER_CONTEXT_TOOLTIP = "ui.composer.context_tooltip";

    // ---- Git 面板补充 ----
    /** Git：搜索本地分支。 */
    public static final String UI_GIT_BRANCH_SEARCH = "ui.git.branch_search";
    /** Git：无匹配分支。 */
    public static final String UI_GIT_NO_BRANCHES = "ui.git.no_branches";
    /** Git：清除搜索。 */
    public static final String UI_GIT_CLEAR_SEARCH = "ui.git.clear_search";
    /** Git：当前分支。 */
    public static final String UI_GIT_CURRENT = "ui.git.current";
    /** 分支切换确认：标题。 */
    /** 分支切换状态或键盘说明。 */
    public static final String UI_GIT_SWITCH_INVALID = "ui.git.switch.invalid";
    /** 分支切换状态或键盘说明。 */
    public static final String UI_GIT_SWITCH_CHANGED = "ui.git.switch.changed";
    /** 分支切换状态或键盘说明。 */
    public static final String UI_GIT_SWITCH_TIMEOUT = "ui.git.switch.timeout";
    /** 分支切换状态或键盘说明。 */
    public static final String UI_GIT_SWITCH_KEYS = "ui.git.switch.keys";
    public static final String UI_GIT_SWITCH_TITLE = "ui.git.switch.title";
    /** 分支切换确认：脏工作区副标题。 */
    public static final String UI_GIT_SWITCH_DIRTY = "ui.git.switch.dirty";
    /** 分支切换确认：干净工作区副标题（参数：目标分支）。 */
    public static final String UI_GIT_SWITCH_CLEAN = "ui.git.switch.clean";
    /** 分支切换确认：未提交文件说明（参数：文件数）。 */
    public static final String UI_GIT_SWITCH_NOTE = "ui.git.switch.note";
    /** 分支切换确认：运行中副标题。 */
    public static final String UI_GIT_SWITCH_RUNNING = "ui.git.switch.running";
    /** 分支切换确认：运行中禁止切换说明。 */
    public static final String UI_GIT_SWITCH_RUNNING_NOTE = "ui.git.switch.running_note";
    /** 分支切换确认：确认按钮。 */
    public static final String UI_GIT_SWITCH_ACTION = "ui.git.switch.action";
    /** 分支切换失败标题。 */
    public static final String UI_GIT_SWITCH_FAILED = "ui.git.switch.failed";
    /** Git：领先/落后（{0}＝落后，{1}＝领先）。 */
    public static final String UI_GIT_SYNC = "ui.git.sync";
    /** Git：无变更标题。 */
    public static final String UI_GIT_NO_CHANGES = "ui.git.no_changes";
    /** Git：无变更说明。 */
    public static final String UI_GIT_NO_CHANGES_BODY = "ui.git.no_changes_body";
    /** Git：非仓库说明。 */
    public static final String UI_GIT_NOREPO_BODY = "ui.git.norepo_body";
    /** Git：刷新。 */
    public static final String UI_GIT_REFRESH = "ui.git.refresh";
    /** Git：变更状态字母（M / A / D / U）。 */
    public static final String UI_GIT_CHANGE_M = "ui.git.change_m";
    /** Git：新增状态。 */
    public static final String UI_GIT_CHANGE_A = "ui.git.change_a";
    /** Git：删除状态。 */
    public static final String UI_GIT_CHANGE_D = "ui.git.change_d";
    /** Git：未跟踪状态。 */
    public static final String UI_GIT_CHANGE_U = "ui.git.change_u";
    /** Git：只读说明。 */
    public static final String UI_GIT_READONLY_NOTE = "ui.git.readonly_note";

    // ---- 设置页补充 ----
    /** 设置：配置文件路径行。 */
    public static final String UI_SETTINGS_CONFIG_FILE = "ui.settings.config_file";
    /** 设置：用户配置徽标。 */
    public static final String UI_SETTINGS_CONFIG_USER = "ui.settings.config_user";
    /** 设置：只读徽标。 */
    public static final String UI_SETTINGS_CONFIG_READONLY = "ui.settings.config_readonly";
    /** 设置：Endpoint 列。 */
    public static final String UI_SETTINGS_AGENTS_COL_ENDPOINT = "ui.settings.agents.col_endpoint";
    /** 设置：日志级别 Error。 */
    public static final String UI_SETTINGS_LOG_LEVEL_ERROR = "ui.settings.log_level.error";
    /** 设置：日志级别 Warn。 */
    public static final String UI_SETTINGS_LOG_LEVEL_WARN = "ui.settings.log_level.warn";
    /** 设置：日志级别 Info。 */
    public static final String UI_SETTINGS_LOG_LEVEL_INFO = "ui.settings.log_level.info";
    /** 设置：日志级别 Debug。 */
    public static final String UI_SETTINGS_LOG_LEVEL_DEBUG = "ui.settings.log_level.debug";
    /** 设置：日志级别 Off。 */
    public static final String UI_SETTINGS_LOG_LEVEL_OFF = "ui.settings.log_level.off";
    /** 状态栏：Settings · 分区（{0}＝分区名）。 */
    public static final String UI_STATUS_SETTINGS = "ui.status.settings";
    /** 状态栏：没有消息。 */
    public static final String UI_STATUS_NO_MESSAGES = "ui.status.no_messages";

    /** 工具类禁止实例化。 */
    private I18nKeys() {
    }
}
