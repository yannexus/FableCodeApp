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
    /** 通用动作：粘贴。 */
    public static final String ACTION_PASTE = "action.paste";
    /** 通用动作：撤销。 */
    public static final String ACTION_UNDO = "action.undo";
    /** 通用动作：全选。 */
    public static final String ACTION_SELECT_ALL = "action.select_all";
    /** 通用动作：删除。 */
    public static final String ACTION_DELETE = "action.delete";

    /** 活动栏：工作区。 */
    public static final String ACTIVITY_WORKSPACE = "activity.workspace";
    /** 活动栏：Agent 会话。 */
    public static final String ACTIVITY_SESSIONS = "activity.sessions";
    /** 活动栏：源码管理。 */
    public static final String ACTIVITY_GIT = "activity.git";
    /** 活动栏：提交图（所有分支的提交历史）。 */
    public static final String ACTIVITY_GIT_GRAPH = "activity.git_graph";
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

    /** 源码管理空态。 */
    public static final String GIT_NO_REPO = "git.no_repo";

    /** 消息身份：用户。 */
    public static final String CONVERSATION_YOU = "conversation.you";
    /** 消息身份：未命名 Agent。 */
    public static final String CONVERSATION_AGENT = "conversation.agent";
    /** 会话流：回到最新内容。 */
    public static final String CONVERSATION_JUMP_LATEST = "conversation.jump_latest";
    /** 会话流：回到最新内容（带未读条数，参数：条数）。 */
    public static final String CONVERSATION_JUMP_LATEST_COUNT = "conversation.jump_latest.count";
    /** 会话选区：复制。 */
    public static final String CONVERSATION_SELECTION_COPY = "conversation.selection.copy";
    /** 会话选区：添加到输入框。 */
    public static final String CONVERSATION_SELECTION_ADD_TO_CHAT = "conversation.selection.add_to_chat";

    /** 消息菜单：引用整条消息到输入框。 */
    public static final String CONVERSATION_MESSAGE_QUOTE = "conversation.message.quote";

    /** 消息菜单：再次发送用户消息。 */
    public static final String CONVERSATION_MESSAGE_RESEND = "conversation.message.resend";

    /** 抽屉页签：日志。 */
    public static final String DRAWER_LOGS = "ui.drawer.logs";
    /** 抽屉页签：内置命令控制台。 */
    public static final String DRAWER_CONSOLE = "ui.drawer.console";
    /** 抽屉折叠按钮（复用已有 key）。 */
    public static final String DRAWER_COLLAPSE = "ui.drawer.collapse";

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
    /** Agent 拒绝了本次提示词（配额 / 内容策略 / 上游失败等）。 */
    public static final String ACP_ERROR_PROMPT_REFUSED = "acp.error.prompt_refused";
    /** 历史会话恢复失败。 */
    public static final String ACP_ERROR_SESSION_LOAD = "acp.error.session_load";
    /** Agent 不支持 session/load。 */
    public static final String ACP_ERROR_LOAD_UNSUPPORTED = "acp.error.load_unsupported";
    /** Agent 要求先完成登录（auth_required）。 */
    public static final String ACP_ERROR_AUTH_REQUIRED = "acp.error.auth_required";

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

    /** 当前会话为空。 */
    public static final String UI_SESSION_EMPTY = "ui.session.empty";
    /** 会话就绪。 */
    public static final String UI_SESSION_IDLE = "ui.session.idle";
    /** 会话连接中（含历史会话回放）。 */
    public static final String UI_SESSION_CONNECTING = "ui.session.connecting";
    /** 会话运行中。 */
    public static final String UI_SESSION_BUSY = "ui.session.busy";
    /** Agent 正在连接。 */
    public static final String UI_AGENT_STATUS_CONNECTING = "ui.agent.status.connecting";
    /** Agent 正在思考。 */
    public static final String UI_AGENT_STATUS_THINKING = "ui.agent.status.thinking";
    /** Agent 已收到提示词、尚未产出任何输出。 */
    public static final String UI_AGENT_STATUS_WAITING = "ui.agent.status.waiting";
    /** Agent 正在流式输出正文回答。 */
    public static final String UI_AGENT_STATUS_RESPONDING = "ui.agent.status.responding";
    /** Agent 正在搜索文件 / 内容。 */
    public static final String UI_AGENT_STATUS_SEARCHING = "ui.agent.status.searching";
    /** Agent 正在运行子代理。 */
    public static final String UI_AGENT_STATUS_SUBAGENT = "ui.agent.status.subagent";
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
    /** Agent 等待提问作答。 */
    public static final String UI_AGENT_STATUS_WAITING_QUESTION = "ui.agent.status.waiting_question";
    /** Agent 正在取消。 */
    public static final String UI_AGENT_STATUS_CANCELLING = "ui.agent.status.cancelling";
    /** 底部活动行：搜索（带目标）。 */
    public static final String UI_AGENT_STATUS_SEARCHING_TARGET = "ui.agent.status.searching_target";
    /** 底部活动行：子代理（带目标）。 */
    public static final String UI_AGENT_STATUS_SUBAGENT_TARGET = "ui.agent.status.subagent_target";
    /** 底部活动行：通用工具（带目标）。 */
    public static final String UI_AGENT_STATUS_RUNNING_TOOL_TARGET = "ui.agent.status.running_tool_target";
    /** 底部活动行：执行命令（带目标）。 */
    public static final String UI_AGENT_STATUS_RUNNING_COMMAND_TARGET = "ui.agent.status.running_command_target";
    /** 底部活动行：编辑文件（带目标）。 */
    public static final String UI_AGENT_STATUS_EDITING_TARGET = "ui.agent.status.editing_target";
    /** 底部活动行：读取文件（带目标）。 */
    public static final String UI_AGENT_STATUS_READING_TARGET = "ui.agent.status.reading_target";
    /** 底部活动行：抓取资源（带目标）。 */
    public static final String UI_AGENT_STATUS_FETCHING_TARGET = "ui.agent.status.fetching_target";
    /** 底部活动行：写入文件（带目标）。 */
    public static final String UI_AGENT_STATUS_WRITING_TARGET = "ui.agent.status.writing_target";
    /** 底部活动行：排队中（尚无运行工具）。 */
    public static final String UI_AGENT_STATUS_QUEUED = "ui.agent.status.queued";
    /** 底部活动行：排队中（带目标）。 */
    public static final String UI_AGENT_STATUS_QUEUED_TARGET = "ui.agent.status.queued_target";
    /** 底部活动行：等待审批（带目标）。 */
    public static final String UI_AGENT_STATUS_WAITING_APPROVAL_TARGET =
            "ui.agent.status.waiting_approval_target";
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
    /** 日志空状态。 */
    public static final String UI_LOG_EMPTY = "ui.log.empty";
    /** Agent 启动失败。 */
    public static final String UI_ERROR_START = "ui.error.start";
    /** 提示词失败。 */
    public static final String UI_ERROR_PROMPT = "ui.error.prompt";
    /** 无可用 Agent。 */
    public static final String UI_ERROR_NO_AGENT = "ui.error.no_agent";

    /** 面板头：在文件管理器中打开工作区目录。 */
    public static final String UI_PANEL_OPEN_WORKSPACE = "ui.panel.open_workspace";
    /** 面板头：全部展开文件树。 */
    /** 面板头：全部收起文件树。 */
    public static final String UI_PANEL_COLLAPSE_ALL = "ui.panel.collapse_all";

    /** 文件树加载占位（Loading…）。 */
    public static final String UI_WORKSPACE_LOADING = "ui.workspace.loading";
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
    /** 会话头：Details 按钮。 */
    public static final String UI_SESSION_DETAILS = "ui.session.details";
    /** Git 分组：已暂存。 */
    public static final String UI_GIT_GROUP_STAGED = "ui.git.group_staged";
    /** Git 分组：未暂存。 */
    public static final String UI_GIT_GROUP_UNSTAGED = "ui.git.group_unstaged";
    /** Git 分组：未跟踪。 */
    public static final String UI_GIT_GROUP_UNTRACKED = "ui.git.group_untracked";
    /** 状态栏：通知收纳。 */
    public static final String UI_STATUS_NOTIFICATIONS = "ui.status.notifications";
    /** 状态栏：当前文件编码提示。 */
    public static final String UI_STATUS_ENCODING = "ui.status.encoding";
    /** 状态栏：文件只读标记（当前文件预览不支持编辑）。 */
    public static final String UI_STATUS_READONLY = "ui.status.readonly";
    /** 状态栏后台任务：扫描工作区。 */
    public static final String UI_STATUS_TASK_SCANNING = "ui.status.task.scanning";
    /** 状态栏后台任务：Git fetch。 */
    public static final String UI_STATUS_TASK_FETCHING = "ui.status.task.fetching";
    /** 状态栏后台任务：Git pull。 */
    public static final String UI_STATUS_TASK_PULLING = "ui.status.task.pulling";
    /** 状态栏后台任务：Git merge。 */
    public static final String UI_STATUS_TASK_MERGING = "ui.status.task.merging";
    /** 状态栏后台任务：Git commit。 */
    public static final String UI_STATUS_TASK_COMMITTING = "ui.status.task.committing";
    /** 状态栏后台任务：Git push。 */
    public static final String UI_STATUS_TASK_PUSHING = "ui.status.task.pushing";
    /** 状态栏后台任务：Git 回滚 / 删除。 */
    public static final String UI_STATUS_TASK_ROLLING_BACK = "ui.status.task.rolling_back";
    /** 状态栏后台任务：切换分支。 */
    public static final String UI_STATUS_TASK_SWITCHING_BRANCH = "ui.status.task.switching_branch";
    /** 状态栏后台任务：正在新建分支。 */
    public static final String UI_STATUS_TASK_CREATING_BRANCH = "ui.status.task.creating_branch";
    /** 状态栏后台任务：正在删除分支。 */
    public static final String UI_STATUS_TASK_DELETING_BRANCH = "ui.status.task.deleting_branch";
    /** 后台任务：删除远程分支。 */
    public static final String UI_STATUS_TASK_DELETING_REMOTE_BRANCH =
        "ui.status.task.deleting_remote_branch";
    /** 后台任务：更新远程跟踪引用（删除远程分支后的 prune）。 */
    public static final String UI_STATUS_TASK_PRUNING_REMOTES = "ui.status.task.pruning_remotes";
    /** 后台任务：合并前预演（merge-tree）。 */
    public static final String UI_STATUS_TASK_PREVIEWING_MERGE = "ui.status.task.previewing_merge";
    /** 状态栏后台任务：正在重命名分支。 */
    public static final String UI_STATUS_TASK_RENAMING_BRANCH = "ui.status.task.renaming_branch";
    /** 状态栏后台任务：正在合并分支。 */
    public static final String UI_STATUS_TASK_MERGING_BRANCH = "ui.status.task.merging_branch";
    /** 状态栏后台任务：恢复会话。 */
    public static final String UI_STATUS_TASK_RESTORING = "ui.status.task.restoring";
    /** 状态栏后台任务：启动 Agent。 */
    public static final String UI_STATUS_TASK_STARTING_AGENT = "ui.status.task.starting_agent";
    /** 托盘右键菜单：显示窗口。 */
    public static final String UI_TRAY_SHOW = "ui.tray.show";
    /** 托盘右键菜单：退出。 */
    public static final String UI_TRAY_EXIT = "ui.tray.exit";



    /** 会话状态：等待权限。 */
    public static final String UI_SESSION_WAITING_APPROVAL = "ui.session.waiting_approval";
    /** 会话状态：等待提问作答。 */
    public static final String UI_SESSION_WAITING_QUESTION = "ui.session.waiting_question";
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
    /** 总行中性标签（没有运行中工具时）。 */
    public static final String UI_TOOLS_SUMMARY_LABEL = "ui.tools.summary.label";
    /** 总行状态词：有失败工具。 */
    public static final String UI_TOOLS_SUMMARY_STATUS_FAILED = "ui.tools.summary.status_failed";
    /** 总行状态词：有取消工具。 */
    public static final String UI_TOOLS_SUMMARY_STATUS_CANCELLED = "ui.tools.summary.status_cancelled";
    /** 总行状态词分隔符。 */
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
    /** 输入器占位：历史会话的 Agent 已被删除 / 禁用，要求手选。 */
    public static final String UI_CHAT_PLACEHOLDER_AGENT_UNAVAILABLE = "ui.chat.placeholder_agent_unavailable";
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
    /** 附件未添加：Agent 只接受会话工作目录内的文件（参数是文件名列表）。 */
    public static final String UI_FILE_CWD_ONLY = "ui.file.cwd_only";
    /** 拖拽悬停时覆盖层的提示。 */
    public static final String UI_FILE_DROP_HINT = "ui.file.drop_hint";
    /** 附件按钮在正常态下的 tooltip。 */
    public static final String UI_FILE_ATTACH_HINT = "ui.file.attach_hint";
    /** 当前 Agent 不接受文件附件时的说明（按钮 tooltip / 会话流）。 */
    public static final String UI_FILE_UNSUPPORTED = "ui.file.unsupported";
    /** 当前 Agent 不接受文件附件时的完整原因（拖拽层 / 按钮 tooltip）。 */
    public static final String UI_FILE_UNSUPPORTED_HINT = "ui.file.unsupported_hint";
    /** Agent 拒绝工作区外的文件（-32602 兜底说明）。 */
    public static final String UI_FILE_DENIED_OUTSIDE = "ui.file.denied_outside";
    /** Agent 要求客户端代读附件（-32602 兜底说明）。 */
    public static final String UI_FILE_DENIED_CLIENT_READ = "ui.file.denied_client_read";
    /** 文件 chip tooltip 的「只发引用」说明。 */
    public static final String UI_FILE_REFERENCE = "ui.file.reference";
    /** 发送时文件已消失的提示（参数是数量）。 */
    public static final String UI_FILE_MISSING_NOTE = "ui.file.missing_note";
    /** 文件树右键：在资源管理器中打开。 */
    public static final String UI_FILE_CONTEXT_REVEAL = "ui.file.context_reveal";
    /** 文件树右键：添加到当前对话。 */
    public static final String UI_FILE_CONTEXT_ATTACH = "ui.file.context_attach";
    /** 文件树 / 页签右键：复制文件名（含后缀）。 */
    public static final String UI_FILE_CONTEXT_COPY_NAME = "ui.file.context_copy_name";
    /** 文件树 / 页签右键：复制绝对路径。 */
    public static final String UI_FILE_CONTEXT_COPY_PATH = "ui.file.context_copy_path";
    /** 文件树 / 页签右键：在外部运行脚本。 */
    public static final String UI_FILE_CONTEXT_RUN = "ui.file.context_run";
    /** 文件树 / 页签右键：在抽屉 Console 内部运行脚本。 */
    public static final String UI_FILE_CONTEXT_RUN_IN_CONSOLE = "ui.file.context_run_in_console";
    /** 文件树 / 页签右键：在外部窗口运行脚本。 */
    public static final String UI_FILE_CONTEXT_RUN_EXTERNAL = "ui.file.context_run_external";
    /** 文件树右键：复制（文件 / 文件夹）。 */
    public static final String UI_FILE_CONTEXT_COPY = "ui.file.context_copy";
    /** 文件树右键：剪切（文件 / 文件夹）。 */
    public static final String UI_FILE_CONTEXT_CUT = "ui.file.context_cut";
    /** 文件树右键：粘贴到目标目录。 */
    public static final String UI_FILE_CONTEXT_PASTE = "ui.file.context_paste";
    /** 文件树右键：重命名（文件 / 文件夹）。 */
    public static final String UI_FILE_CONTEXT_RENAME = "ui.file.context_rename";
    /** 文件树右键：删除（文件 / 文件夹）。 */
    public static final String UI_FILE_CONTEXT_DELETE = "ui.file.context_delete";
    /** 文件树右键：新建文件（目标目录可为空表示工作区根）。 */
    public static final String UI_FILE_CONTEXT_NEW_FILE = "ui.file.context_new_file";
    /** 文件树右键：新建文件夹（目标目录可为空表示工作区根）。 */
    public static final String UI_FILE_CONTEXT_NEW_FOLDER = "ui.file.context_new_folder";
    /** 新建文件对话框：标题。 */
    public static final String UI_FILE_NEW_FILE_TITLE = "ui.file.new_file.title";
    /** 新建文件对话框：说明（参数是目标目录显示名）。 */
    public static final String UI_FILE_NEW_FILE_SUBTITLE = "ui.file.new_file.subtitle";
    /** 新建文件对话框：输入框占位。 */
    public static final String UI_FILE_NEW_FILE_PROMPT = "ui.file.new_file.prompt";
    /** 新建文件夹对话框：标题。 */
    public static final String UI_FILE_NEW_FOLDER_TITLE = "ui.file.new_folder.title";
    /** 新建文件夹对话框：说明（参数是目标目录显示名）。 */
    public static final String UI_FILE_NEW_FOLDER_SUBTITLE = "ui.file.new_folder.subtitle";
    /** 新建文件夹对话框：输入框占位。 */
    public static final String UI_FILE_NEW_FOLDER_PROMPT = "ui.file.new_folder.prompt";
    /** 新建文件 / 文件夹对话框：确认按钮。 */
    public static final String UI_FILE_NEW_ACTION = "ui.file.new.action";
    /** 新建文件 / 文件夹失败：磁盘操作失败。 */
    public static final String UI_FILE_OP_CREATE_FAILED = "ui.file.op_create_failed";
    /** 删除确认框：标题（参数是条目名称）。 */
    public static final String UI_FILE_DELETE_TITLE = "ui.file.delete.title";
    /** 删除确认框：删除文件时的说明（参数是条目名称）。 */
    public static final String UI_FILE_DELETE_FILE_BODY = "ui.file.delete.file_body";
    /** 删除确认框：删除文件夹时的说明（参数是条目名称）。 */
    public static final String UI_FILE_DELETE_FOLDER_BODY = "ui.file.delete.folder_body";
    /** 删除确认框：确认按钮。 */
    public static final String UI_FILE_DELETE_ACTION = "ui.file.delete.action";
    /** 删除失败：磁盘操作失败。 */
    public static final String UI_FILE_DELETE_FAILED = "ui.file.delete.failed";
    /** 未保存文件关闭确认：标题。 */
    public static final String UI_FILE_UNSAVED_TITLE = "ui.file.unsaved.title";
    /** 未保存文件关闭确认：说明（参数是文件名）。 */
    public static final String UI_FILE_UNSAVED_BODY = "ui.file.unsaved.body";
    /** 未保存文件关闭确认：保存并关闭按钮。 */
    public static final String UI_FILE_UNSAVED_SAVE = "ui.file.unsaved.save";
    /** 未保存文件关闭确认：不保存按钮。 */
    public static final String UI_FILE_UNSAVED_DISCARD = "ui.file.unsaved.discard";
    /** 保存文件失败提示（参数是文件名）。 */
    public static final String UI_FILE_SAVE_FAILED = "ui.file.save_failed";
    /** 重命名对话框：标题。 */
    public static final String UI_FILE_RENAME_TITLE = "ui.file.rename.title";
    /** 重命名对话框：副标题（参数是当前名称）。 */
    public static final String UI_FILE_RENAME_SUBTITLE = "ui.file.rename.subtitle";
    /** 重命名对话框：名称输入框占位。 */
    public static final String UI_FILE_RENAME_PROMPT = "ui.file.rename.prompt";
    /** 重命名对话框：确认按钮。 */
    public static final String UI_FILE_RENAME_ACTION = "ui.file.rename.action";
    /** 重命名对话框：名称没变时的提示。 */
    public static final String UI_FILE_RENAME_SAME = "ui.file.rename.same";
    /** 粘贴 / 重命名 / 重命名失败：名称不合法。 */
    public static final String UI_FILE_OP_INVALID_NAME = "ui.file.op_invalid_name";
    /** 重命名失败：已有同名条目。 */
    public static final String UI_FILE_OP_NAME_TAKEN = "ui.file.op_name_taken";
    /** 粘贴失败：源已不存在或越出工作区。 */
    public static final String UI_FILE_OP_INVALID_SOURCE = "ui.file.op_invalid_source";
    /** 粘贴失败：目标目录不可用。 */
    public static final String UI_FILE_OP_INVALID_TARGET = "ui.file.op_invalid_target";
    /** 粘贴失败：目录不能粘贴到自身或子目录。 */
    public static final String UI_FILE_OP_INTO_SELF = "ui.file.op_into_self";
    /** 粘贴失败：磁盘操作失败。 */
    public static final String UI_FILE_OP_FAILED = "ui.file.op_failed";
    /** 没有可用的当前对话，无法添加附件。 */
    public static final String UI_FILE_NO_CONVERSATION = "ui.file.no_conversation";
    /** 打开资源管理器失败。 */
    public static final String UI_FILE_REVEAL_FAILED = "ui.file.reveal_failed";
    /** 外部运行脚本失败。 */
    public static final String UI_FILE_RUN_FAILED = "ui.file.run_failed";
    /** 文件动作通知标题。 */
    public static final String UI_FILE_ACTION_TITLE = "ui.file.action_title";

    /** 空态：短标题。 */
    public static final String UI_CHAT_EMPTY_TITLE = "ui.chat.empty_title";
    /** 空态：一句说明（带 Agent 名称占位）。 */
    public static final String UI_CHAT_EMPTY_BODY = "ui.chat.empty_body";
    /** 空态：未连接 Agent 时的通用说明。 */
    public static final String UI_CHAT_EMPTY_BODY_NO_AGENT = "ui.chat.empty_body_no_agent";
    /** 系统提示：已切换分支（预览 fixture 用）。 */
    public static final String UI_CHAT_NOTE_BRANCH_SWITCHED = "ui.chat.note.branch_switched";

    /** 系统提示：带未提交更改的分支切换（参数是分支名）。 */
    public static final String UI_CHAT_NOTE_BRANCH_SWITCHED_DIRTY = "ui.chat.note.branch_switched_dirty";

    /** 系统提示：分支切换失败（参数是分支名与原因）。 */
    public static final String UI_CHAT_NOTE_BRANCH_SWITCH_FAILED = "ui.chat.note.branch_switch_failed";

    /** 回合结束耗时提示：正常完成。 */
    public static final String UI_CHAT_NOTE_ELAPSED_COMPLETED = "ui.chat.note.elapsed_completed";

    /** 回合结束耗时提示：用户取消。 */
    public static final String UI_CHAT_NOTE_ELAPSED_CANCELLED = "ui.chat.note.elapsed_cancelled";

    /** 回合结束耗时提示：失败。 */
    public static final String UI_CHAT_NOTE_ELAPSED_FAILED = "ui.chat.note.elapsed_failed";


    /** 抽屉：收起按钮（tooltip / 可访问名称）。 */
    public static final String UI_DRAWER_COLLAPSE = "ui.drawer.collapse";

    /** 抽屉：最大化按钮（tooltip / 可访问名称）。 */
    public static final String UI_DRAWER_MAXIMIZE = "ui.drawer.maximize";

    /** 抽屉：从最大化还原按钮（tooltip / 可访问名称）。 */
    public static final String UI_DRAWER_RESTORE = "ui.drawer.restore";

    /** 日志级别过滤：全部。 */
    public static final String UI_LOG_LEVEL_ALL = "ui.logs.level_all";

    /** 日志通道过滤：全部。 */
    public static final String UI_LOG_CHANNEL_ALL = "ui.logs.channel_all";

    /** 日志跟随开关。 */
    public static final String UI_LOG_FOLLOW = "ui.logs.follow";

    /** 日志缓冲行数（占位 0）。 */
    public static final String UI_LOG_BUFFER = "ui.logs.buffer";

    /** 日志丢弃条数（占位 0）。 */
    public static final String UI_LOG_DROPPED = "ui.logs.dropped";

    /** 日志文件写入已降级。 */
    public static final String UI_LOG_DEGRADED = "ui.logs.degraded";

    /** 日志 Clear view。 */
    public static final String UI_LOG_CLEAR = "ui.logs.clear";

    /** 日志 Open log directory。 */
    public static final String UI_LOG_OPEN_DIR = "ui.logs.open_dir";

    /** 日志 Export diagnostics。 */
    public static final String UI_LOG_EXPORT = "ui.logs.export";
    public static final String UI_LOG_EXPORT_OK = "ui.logs.export_ok";
    public static final String UI_LOG_EXPORT_FAILED = "ui.logs.export_failed";


    /** 过滤条件没有匹配行。 */
    public static final String UI_LOG_FILTER_EMPTY = "ui.logs.filter_empty";

    /** 控制台：运行命令。 */
    public static final String UI_CONSOLE_RUN = "ui.console.run";
    /** 控制台：清空输出。 */
    public static final String UI_CONSOLE_CLEAR = "ui.console.clear";
    /** 控制台：停止当前命令。 */
    public static final String UI_CONSOLE_STOP = "ui.console.stop";
    /** 控制台：命令输入提示。 */
    public static final String UI_CONSOLE_INPUT_PROMPT = "ui.console.input_prompt";
    /** 控制台：当前工作目录。 */
    public static final String UI_CONSOLE_WORKDIR = "ui.console.workdir";
    /** 控制台：空闲状态。 */
    public static final String UI_CONSOLE_STATUS_READY = "ui.console.status_ready";
    /** 控制台：命令运行中状态。 */
    public static final String UI_CONSOLE_STATUS_RUNNING = "ui.console.status_running";
    /** 控制台：正在停止状态。 */
    public static final String UI_CONSOLE_STATUS_STOPPING = "ui.console.status_stopping";
    /** 控制台：已停止状态。 */
    public static final String UI_CONSOLE_STATUS_STOPPED = "ui.console.status_stopped";
    /** 控制台：启动 / 执行失败状态。 */
    public static final String UI_CONSOLE_STATUS_FAILED = "ui.console.status_failed";
    /** 控制台：命令退出码（参数 0）。 */
    public static final String UI_CONSOLE_EXITED = "ui.console.exited";
    /** 控制台：用户停止提示。 */
    public static final String UI_CONSOLE_STOPPED = "ui.console.stopped";
    /** 控制台：启动失败提示（参数 0）。 */
    public static final String UI_CONSOLE_START_FAILED = "ui.console.start_failed";
    /** 控制台：新建会话按钮。 */
    public static final String UI_CONSOLE_NEW_SESSION = "ui.console.new_session";
    /** 控制台：关闭会话按钮。 */
    public static final String UI_CONSOLE_CLOSE_SESSION = "ui.console.close_session";
    /** 控制台：页签右键强行结束当前命令。 */
    public static final String UI_CONSOLE_STOP_COMMAND = "ui.console.stop_command";
    /** 控制台：页签右键关闭其它会话。 */
    public static final String UI_CONSOLE_CLOSE_OTHERS = "ui.console.close_others";
    /** 控制台：页签右键关闭全部会话。 */
    public static final String UI_CONSOLE_CLOSE_ALL = "ui.console.close_all";
    /** 控制台：会话标签（参数 0 为序号）。 */
    public static final String UI_CONSOLE_SESSION = "ui.console.session";
  public static final String UI_TERMINAL_COPY = "ui.terminal.copy";
  public static final String UI_TERMINAL_PASTE = "ui.terminal.paste";
  public static final String UI_TERMINAL_SELECT_ALL = "ui.terminal.select_all";
  public static final String UI_TERMINAL_CLEAR = "ui.terminal.clear";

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


    /** 会话头：回到待处理请求。 */
    public static final String UI_APPROVAL_REVIEW = "ui.approval.review";


    /** 行内提问块：标题。 */
    public static final String UI_QUESTION_TITLE = "ui.question.title";

    /** 行内提问块：副标题（带 Agent 名称兜底）。 */
    public static final String UI_QUESTION_SUBTITLE = "ui.question.subtitle";

    /** 行内提问块：Agent 名称未知时的兜底称呼。 */
    public static final String UI_QUESTION_AGENT_FALLBACK = "ui.question.agent_fallback";

    /** 行内提问块：额外待处理计数。 */
    public static final String UI_QUESTION_PENDING_MORE = "ui.question.pending_more";

    /** 行内提问块：取消提问。 */
    public static final String UI_QUESTION_CANCEL = "ui.question.cancel";

    /** 行内提问块：提交答案。 */
    public static final String UI_QUESTION_ANSWER = "ui.question.answer";

    /** 行内提问块：回到待处理请求（会话头跳转按钮）。 */
    public static final String UI_QUESTION_REVIEW = "ui.question.review";

    /** 提问结果行：用户已作答。 */
    public static final String UI_QUESTION_ANSWERED = "ui.question.answered";

    /** 提问结果行：用户取消。 */
    public static final String UI_QUESTION_CANCELLED = "ui.question.cancelled";

    /** 提问字段：自定义答案占位。 */
    public static final String UI_QUESTION_CUSTOM = "ui.question.custom";





    /** 错误块动作：打开日志查看技术详情。 */
    public static final String UI_ERROR_OPEN_LOGS = "ui.error.open_logs";

    /** 错误块正文：Agent / 传输层返回的原生错误（参数是脱敏后的文本）。 */
    public static final String UI_ERROR_NATIVE_DETAIL = "ui.error.native_detail";

    /** 错误块动作：打开 ACP 登录入口。 */
    public static final String UI_ERROR_SIGN_IN = "ui.error.sign_in";

    /** ACP 登录弹窗：标题。 */
    public static final String UI_AUTH_TITLE = "ui.auth.title";

    /** ACP 登录弹窗：副标题。 */
    public static final String UI_AUTH_SUBTITLE = "ui.auth.subtitle";

    /** ACP 登录弹窗：认证请求进行中。 */
    public static final String UI_AUTH_WORKING = "ui.auth.working";

    /** ACP 登录弹窗：认证失败前缀。 */
    public static final String UI_AUTH_FAILED = "ui.auth.failed";

    /** ACP 登录弹窗：Agent 未声明任何认证方式。 */
    public static final String UI_AUTH_NO_METHODS = "ui.auth.no_methods";

    /** ACP 登录终端窗口：标题（参数为认证方式名称）。 */
    public static final String UI_AUTH_TERMINAL_TITLE = "ui.auth.terminal_title";

    /** ACP 登录终端窗口：操作提示。 */
    public static final String UI_AUTH_TERMINAL_HINT = "ui.auth.terminal_hint";

    /** ACP 登录终端窗口：非 0 退出码（参数为退出码）。 */
    public static final String UI_AUTH_TERMINAL_EXIT = "ui.auth.terminal_exit";

    /** ACP 登录终端窗口：启动失败。 */
    public static final String UI_AUTH_TERMINAL_START_FAILED = "ui.auth.terminal_start_failed";

    /** ACP 登录：认证成功提示。 */
    public static final String UI_AUTH_AUTHENTICATED = "ui.auth.authenticated";

    /** ACP 登录：重试按钮。 */
    public static final String UI_AUTH_RETRY = "ui.auth.retry";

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

    /** 设置页：Console 分区名。 */
    public static final String UI_SETTINGS_NAV_CONSOLE = "ui.settings.nav_console";

    /** 设置页：Appearance 分区名。 */
    public static final String UI_SETTINGS_NAV_APPEARANCE = "ui.settings.nav_appearance";

    /** 设置页：About 分区名。 */
    public static final String UI_SETTINGS_NAV_ABOUT = "ui.settings.nav_about";


    /** Agents 页：标题。 */
    public static final String UI_SETTINGS_AGENTS_TITLE = "ui.settings.agents.title";

    /** Agents 页：描述。 */
    public static final String UI_SETTINGS_AGENTS_DESC = "ui.settings.agents.desc";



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


    /** Agents 页：命令检查命中（参数是路径）。 */
    public static final String UI_SETTINGS_AGENTS_CHECK_OK = "ui.settings.agents.check_ok";

    /** Agents 页：命令检查未命中（参数是命令名）。 */
    public static final String UI_SETTINGS_AGENTS_CHECK_MISSING = "ui.settings.agents.check_missing";

    /** Agents 页：命令检查时命令为空。 */
    public static final String UI_SETTINGS_AGENTS_CHECK_EMPTY = "ui.settings.agents.check_empty";

    /** Agents 页：命令行解释器分区标题。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER_SECTION = "ui.settings.agents.runner_section";

    /** Agents 页：命令行解释器行标题。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER = "ui.settings.agents.runner";

    /** Agents 页：命令行解释器行说明。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER_DESC = "ui.settings.agents.runner_desc";

    /** Agents 页：命令行解释器浏览按钮。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER_BROWSE = "ui.settings.agents.runner_browse";

    /** Agents 页：命令行解释器清除按钮。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER_CLEAR = "ui.settings.agents.runner_clear";

    /** Agents 页：命令行解释器为空时的占位说明。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER_DEFAULT = "ui.settings.agents.runner_default";

    /** Agents 页：命令行解释器文件选择框标题。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER_CHOOSE = "ui.settings.agents.runner_choose";

    /** Agents 页：命令行解释器文件选择框过滤名。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER_FILTER = "ui.settings.agents.runner_filter";

    /** Agents 页：命令行解释器保存失败。 */
    public static final String UI_SETTINGS_AGENTS_RUNNER_SAVE_FAILED = "ui.settings.agents.runner_save_failed";

    /** 预览场景 composer-queue：输入框里的示例提示词。 */
    public static final String UI_PREVIEW_COMPOSER_QUEUE_TEXT = "ui.preview.composer_queue_text";
    public static final String UI_PREVIEW_COMPOSER_QUOTE_REPLY = "ui.preview.composer_quote_reply";

    /** Agents 页：删除确认弹窗标题。 */
    public static final String UI_SETTINGS_AGENTS_DELETE_TITLE = "ui.settings.agents.delete_title";

    /** Agents 页：删除确认弹窗正文（参数是 Agent 名）。 */
    public static final String UI_SETTINGS_AGENTS_DELETE_BODY = "ui.settings.agents.delete_body";

    /** Agents 页：未选中行就点 Edit / Delete / 检查时的提示。 */
    public static final String UI_SETTINGS_AGENTS_SELECT_FIRST = "ui.settings.agents.select_first";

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

    /** Logging 页：JSON Lines 输出开关标题。 */
    public static final String UI_SETTINGS_LOGGING_JSONLINES = "ui.settings.logging.jsonlines";

    /** Logging 页：JSON Lines 输出开关说明。 */
    public static final String UI_SETTINGS_LOGGING_JSONLINES_DESC = "ui.settings.logging.jsonlines_desc";

    /** Logging 页：轮转行标题。 */
    public static final String UI_SETTINGS_LOGGING_ROTATION = "ui.settings.logging.rotation";

    /** Logging 页：轮转行说明。 */
    public static final String UI_SETTINGS_LOGGING_ROTATION_DESC = "ui.settings.logging.rotation_desc";

    /** Logging 页：轮转保留天数单位前的引导词。 */
    public static final String UI_SETTINGS_LOGGING_KEEP = "ui.settings.logging.keep";

    /** Logging 页：天数单位。 */
    public static final String UI_SETTINGS_LOGGING_DAYS = "ui.settings.logging.days";

    /** Logging 页：单文件大小单位。 */
    public static final String UI_SETTINGS_LOGGING_MB = "ui.settings.logging.mb";

    /** Logging 页：文件上限行标题。 */
    public static final String UI_SETTINGS_LOGGING_LIMITS = "ui.settings.logging.limits";

    /** Logging 页：文件上限行说明。 */
    public static final String UI_SETTINGS_LOGGING_LIMITS_DESC = "ui.settings.logging.limits_desc";

    /** Logging 页：滚动文件数量单位。 */
    public static final String UI_SETTINGS_LOGGING_FILES = "ui.settings.logging.files";

    /** Logging 页：总容量单位前的引导词。 */
    public static final String UI_SETTINGS_LOGGING_TOTAL = "ui.settings.logging.total";

    /** Logging 页：单条报文截断上限标题。 */
    public static final String UI_SETTINGS_LOGGING_PAYLOAD_LIMIT = "ui.settings.logging.payload_limit";

    /** Logging 页：单条报文截断上限说明。 */
    public static final String UI_SETTINGS_LOGGING_PAYLOAD_LIMIT_DESC = "ui.settings.logging.payload_limit_desc";

    /** Logging 页：KB 单位。 */
    public static final String UI_SETTINGS_LOGGING_KB = "ui.settings.logging.kb";

    /** Logging 页：缓冲与 stderr 上限标题。 */
    public static final String UI_SETTINGS_LOGGING_QUEUE = "ui.settings.logging.queue";

    /** Logging 页：缓冲与 stderr 上限说明。 */
    public static final String UI_SETTINGS_LOGGING_QUEUE_DESC = "ui.settings.logging.queue_desc";

    /** Logging 页：队列容量单位。 */
    public static final String UI_SETTINGS_LOGGING_RECORDS = "ui.settings.logging.records";

    /** Logging 页：stderr 上限引导词。 */
    public static final String UI_SETTINGS_LOGGING_STDERR = "ui.settings.logging.stderr";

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

    /** Git 页：启动时自动 fetch 开关标题。 */
    public static final String UI_SETTINGS_GIT_AUTO_FETCH = "ui.settings.git.auto_fetch";

    /** Git 页：启动时自动 fetch 开关说明。 */
    public static final String UI_SETTINGS_GIT_AUTO_FETCH_DESC = "ui.settings.git.auto_fetch_desc";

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

    /** Git 页：保存失败提示。 */
    public static final String UI_SETTINGS_GIT_SAVE_FAILED = "ui.settings.git.save_failed";

    /** Git 页：可执行文件分组标题。 */
    public static final String UI_SETTINGS_GIT_SECTION_RUNNER = "ui.settings.git.section_runner";

    /** Git 页：Git runner 标题。 */
    public static final String UI_SETTINGS_GIT_RUNNER = "ui.settings.git.runner";

    /** Git 页：Git runner 说明。 */
    public static final String UI_SETTINGS_GIT_RUNNER_DESC = "ui.settings.git.runner_desc";

    /** Git 页：Git runner 浏览按钮。 */
    public static final String UI_SETTINGS_GIT_RUNNER_BROWSE = "ui.settings.git.runner_browse";

    /** Git 页：Git runner 清空按钮。 */
    public static final String UI_SETTINGS_GIT_RUNNER_CLEAR = "ui.settings.git.runner_clear";

    /** Git 页：Git runner 占位文案。 */
    public static final String UI_SETTINGS_GIT_RUNNER_DEFAULT = "ui.settings.git.runner_default";

    /** Git 页：Git runner 文件选择框标题。 */
    public static final String UI_SETTINGS_GIT_RUNNER_CHOOSE = "ui.settings.git.runner_choose";

    /** Git 页：Git runner 文件类型过滤。 */
    public static final String UI_SETTINGS_GIT_RUNNER_FILTER = "ui.settings.git.runner_filter";

    /** Console 页：标题。 */
    public static final String UI_SETTINGS_CONSOLE_TITLE = "ui.settings.console.title";

    /** Console 页：描述。 */
    public static final String UI_SETTINGS_CONSOLE_DESC = "ui.settings.console.desc";

    /** Console 页：字体分组标题。 */
    public static final String UI_SETTINGS_CONSOLE_SECTION_FONT =
        "ui.settings.console.section_font";

    /** Console 页：默认字体项。 */
    public static final String UI_SETTINGS_CONSOLE_FONT_DEFAULT =
        "ui.settings.console.font_default";

    /** Console 页：控制台字体。 */
    public static final String UI_SETTINGS_CONSOLE_FONT = "ui.settings.console.font";

    /** Console 页：控制台字体说明。 */
    public static final String UI_SETTINGS_CONSOLE_FONT_DESC = "ui.settings.console.font_desc";

    /** Console 页：控制台字号。 */
    public static final String UI_SETTINGS_CONSOLE_SIZE = "ui.settings.console.size";

    /** Console 页：控制台字号说明。 */
    public static final String UI_SETTINGS_CONSOLE_SIZE_DESC = "ui.settings.console.size_desc";

    /** Console 页：Shell 分组标题。 */
    public static final String UI_SETTINGS_CONSOLE_SECTION_SHELL =
        "ui.settings.console.section_shell";

    /** Console 页：PowerShell 版本。 */
    public static final String UI_SETTINGS_CONSOLE_POWERSHELL =
        "ui.settings.console.powershell";

    /** Console 页：PowerShell 版本说明。 */
    public static final String UI_SETTINGS_CONSOLE_POWERSHELL_DESC =
        "ui.settings.console.powershell_desc";

    /** Console 页：自动探测 PowerShell。 */
    public static final String UI_SETTINGS_CONSOLE_SHELL_AUTO =
        "ui.settings.console.shell_auto";

    /** Console 页：PowerShell 7+。 */
    public static final String UI_SETTINGS_CONSOLE_SHELL_PWSH =
        "ui.settings.console.shell_pwsh";

    /** Console 页：Windows PowerShell 5.1。 */
    public static final String UI_SETTINGS_CONSOLE_SHELL_POWERSHELL =
        "ui.settings.console.shell_powershell";

    /** Console 页：保存失败。 */
    public static final String UI_SETTINGS_CONSOLE_SAVE_FAILED =
        "ui.settings.console.save_failed";

    /** Appearance 页：标题。 */
    public static final String UI_SETTINGS_APPEARANCE_TITLE = "ui.settings.appearance.title";

    /** Appearance 页：描述。 */
    public static final String UI_SETTINGS_APPEARANCE_DESC = "ui.settings.appearance.desc";

    /** Appearance 页：字体搜索占位。 */
    public static final String UI_SETTINGS_APPEARANCE_SEARCH = "ui.settings.appearance.search";

    /** Appearance 页：字体搜索说明。 */
    public static final String UI_SETTINGS_APPEARANCE_SEARCH_DESC =
        "ui.settings.appearance.search_desc";

    /** Appearance 页：会话身份分组标题。 */
    public static final String UI_SETTINGS_APPEARANCE_SECTION_IDENTITY =
        "ui.settings.appearance.section_identity";

    /** Appearance 页：用户消息显示名。 */
    public static final String UI_SETTINGS_APPEARANCE_USER_ALIAS =
        "ui.settings.appearance.user_alias";

    /** Appearance 页：用户消息显示名说明。 */
    public static final String UI_SETTINGS_APPEARANCE_USER_ALIAS_DESC =
        "ui.settings.appearance.user_alias_desc";

    /** Appearance 页：用户消息显示名占位。 */
    public static final String UI_SETTINGS_APPEARANCE_USER_ALIAS_PLACEHOLDER =
        "ui.settings.appearance.user_alias_placeholder";

    /** Appearance 页：字体分组标题。 */
    public static final String UI_SETTINGS_APPEARANCE_SECTION_FONTS =
        "ui.settings.appearance.section_fonts";

    /** Appearance 页：系统默认字体项。 */
    public static final String UI_SETTINGS_APPEARANCE_DEFAULT_FAMILY =
        "ui.settings.appearance.default_family";

    /** Appearance 页：正文字体。 */
    public static final String UI_SETTINGS_APPEARANCE_BODY_FONT = "ui.settings.appearance.body_font";

    /** Appearance 页：正文字体说明。 */
    public static final String UI_SETTINGS_APPEARANCE_BODY_FONT_DESC =
        "ui.settings.appearance.body_font_desc";

    /** Appearance 页：正文字号。 */
    public static final String UI_SETTINGS_APPEARANCE_BODY_SIZE = "ui.settings.appearance.body_size";

    /** Appearance 页：正文字号说明。 */
    public static final String UI_SETTINGS_APPEARANCE_BODY_SIZE_DESC =
        "ui.settings.appearance.body_size_desc";

    /** Appearance 页：文件编辑器字体分组标题。 */
    public static final String UI_SETTINGS_APPEARANCE_SECTION_EDITOR =
        "ui.settings.appearance.section_editor";

    /** Appearance 页：文件编辑器字体。 */
    public static final String UI_SETTINGS_APPEARANCE_EDITOR_FONT =
        "ui.settings.appearance.editor_font";

    /** Appearance 页：文件编辑器字体说明。 */
    public static final String UI_SETTINGS_APPEARANCE_EDITOR_FONT_DESC =
        "ui.settings.appearance.editor_font_desc";

    /** Appearance 页：文件编辑器字体跟随正文字体选项。 */
    public static final String UI_SETTINGS_APPEARANCE_EDITOR_INHERIT =
        "ui.settings.appearance.editor_inherit";

    /** Appearance 页：文件编辑器字号。 */
    public static final String UI_SETTINGS_APPEARANCE_EDITOR_SIZE =
        "ui.settings.appearance.editor_size";

    /** Appearance 页：文件编辑器字号说明。 */
    public static final String UI_SETTINGS_APPEARANCE_EDITOR_SIZE_DESC =
        "ui.settings.appearance.editor_size_desc";

    /** Appearance 页：文件编辑器行高。 */
    public static final String UI_SETTINGS_APPEARANCE_EDITOR_LINE_HEIGHT =
        "ui.settings.appearance.editor_line_height";

    /** Appearance 页：文件编辑器行高说明。 */
    public static final String UI_SETTINGS_APPEARANCE_EDITOR_LINE_HEIGHT_DESC =
        "ui.settings.appearance.editor_line_height_desc";

    /** Appearance 页：字体平滑。 */
    public static final String UI_SETTINGS_APPEARANCE_SMOOTHING =
        "ui.settings.appearance.smoothing";

    /** Appearance 页：字体平滑说明。 */
    public static final String UI_SETTINGS_APPEARANCE_SMOOTHING_DESC =
        "ui.settings.appearance.smoothing_desc";

    /** Appearance 页：灰阶平滑选项。 */
    public static final String UI_SETTINGS_APPEARANCE_SMOOTHING_GRAY =
        "ui.settings.appearance.smoothing_gray";

    /** Appearance 页：LCD 子像素平滑选项。 */
    public static final String UI_SETTINGS_APPEARANCE_SMOOTHING_LCD =
        "ui.settings.appearance.smoothing_lcd";

    /** Appearance 页：字号单位。 */
    public static final String UI_SETTINGS_APPEARANCE_PX = "ui.settings.appearance.px";

    /** Appearance 页：字体来源（内置）。 */
    public static final String UI_SETTINGS_APPEARANCE_BUNDLED = "ui.settings.appearance.bundled";

    /** Appearance 页：字体来源（系统）。 */
    public static final String UI_SETTINGS_APPEARANCE_SYSTEM = "ui.settings.appearance.system";

    /** Appearance 页：保存失败提示。 */
    public static final String UI_SETTINGS_APPEARANCE_SAVE_FAILED =
        "ui.settings.appearance.save_failed";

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

    /** 通用：Copy path 按钮。 */
    public static final String UI_COMMON_COPY_PATH = "ui.common.copy_path";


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


    /** Agent 模式选择器标题（§7.3）。 */
    public static final String UI_CHAT_MODE_PICKER = "ui.chat.mode_picker";

    /** Agent 模式选择器的通用底部说明。 */
    public static final String UI_CHAT_MODE_FOOT = "ui.chat.mode_foot";

    /** Agent 模式切换失败。 */
    public static final String UI_CHAT_MODE_CHANGE_FAILED = "ui.chat.mode_change_failed";

    /** 思考强度切换失败。 */
    public static final String UI_CHAT_EFFORT_CHANGE_FAILED = "ui.chat.effort_change_failed";

    // ---- 页签管理 ----
    /** 页签栏：新建会话。 */
    public static final String UI_TAB_NEW_SESSION = "ui.tab.new_session";
    /** 页签菜单：关闭。 */
    public static final String UI_TAB_CLOSE = "ui.tab.close";
    /** 页签菜单：关闭其它。 */
    public static final String UI_TAB_CLOSE_OTHERS = "ui.tab.close_others";
    /** 页签菜单：全部关闭。 */
    public static final String UI_TAB_CLOSE_ALL = "ui.tab.close_all";
    /** 页签溢出：向左翻页箭头。 */
    public static final String UI_TAB_SCROLL_LEFT = "ui.tab.scroll_left";
    /** 页签溢出：向右翻页箭头。 */
    public static final String UI_TAB_SCROLL_RIGHT = "ui.tab.scroll_right";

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
    /** 会话列表右键菜单：复制会话快照文件路径。 */
    public static final String UI_SESSION_COPY_SNAPSHOT_PATH = "ui.session.copy_snapshot_path";
    /** 会话列表右键菜单：重命名。 */
    public static final String UI_SESSION_RENAME = "ui.session.rename";
    /** 重命名弹窗标题。 */
    public static final String UI_SESSION_RENAME_TITLE = "ui.session.rename_title";
    /** 重命名弹窗说明。 */
    public static final String UI_SESSION_RENAME_SUBTITLE = "ui.session.rename_subtitle";
    /** 重命名弹窗确认按钮。 */
    public static final String UI_SESSION_RENAME_SAVE = "ui.session.rename_save";
    /** 会话列表右键菜单：归档。 */
    public static final String UI_SESSION_ARCHIVE = "ui.session.archive";
    /** 会话列表右键菜单：取消归档。 */
    public static final String UI_SESSION_UNARCHIVE = "ui.session.unarchive";
    /** 归档分组标题（{0}＝条数）。 */
    public static final String UI_SESSION_ARCHIVED = "ui.session.archived";
    /** 会话列表右键菜单：删除。 */
    public static final String UI_SESSION_DELETE = "ui.session.delete";
    /** 删除会话确认框标题。 */
    public static final String UI_SESSION_DELETE_TITLE = "ui.session.delete_title";
    /** 删除会话确认框说明（{0}＝会话标题）。 */
    public static final String UI_SESSION_DELETE_BODY = "ui.session.delete_body";
    /** 删除会话确认按钮。 */
    public static final String UI_SESSION_DELETE_ACTION = "ui.session.delete_action";

    /** 多选时右键菜单标题：N 个会话已选中。 */
    public static final String UI_SESSION_MULTI_SELECTED = "ui.session.multi_selected";

    /** 批量删除确认标题。 */
    public static final String UI_SESSION_DELETE_MANY_TITLE = "ui.session.delete_many_title";

    /** 批量删除确认正文（参数为会话数）。 */
    public static final String UI_SESSION_DELETE_MANY_BODY = "ui.session.delete_many_body";

    /** 会话列表搜索按钮提示 / 无障碍名称。 */
    public static final String UI_SESSION_SEARCH = "ui.session.search";

    /** 会话列表悬浮搜索框占位文案。 */
    public static final String UI_SESSION_SEARCH_PLACEHOLDER = "ui.session.search_placeholder";

    /** 会话列表搜索无匹配提示。 */
    public static final String UI_SESSION_SEARCH_NO_MATCH = "ui.session.search_no_match";

    /** 会话列表搜索浮层：清空搜索过滤按钮提示。 */
    public static final String UI_SESSION_SEARCH_CLEAR = "ui.session.search_clear";
    /** 文件页签：已修改徽标。 */
    public static final String UI_FILE_MODIFIED = "ui.file.modified";
    /** 文件页签：二进制文件说明。 */
    public static final String UI_FILE_BINARY = "ui.file.binary";
    /** 文件页签：图片超过预览上限。 */
    public static final String UI_FILE_IMAGE_TOO_LARGE = "ui.file.image.too_large";
    /** 文件页签：图片无法解码。 */
    public static final String UI_FILE_IMAGE_UNSUPPORTED = "ui.file.image.unsupported";
    /** 文件页签：放大图片。 */
    public static final String UI_FILE_IMAGE_ZOOM_IN = "ui.file.image.zoom_in";
    /** 文件页签：缩小图片。 */
    public static final String UI_FILE_IMAGE_ZOOM_OUT = "ui.file.image.zoom_out";
    /** 文件页签：适应窗口（重置缩放）。 */
    public static final String UI_FILE_IMAGE_ZOOM_FIT = "ui.file.image.zoom_fit";
    /** 文件页签：内容截断说明。 */
    public static final String UI_FILE_TRUNCATED = "ui.file.truncated";
    /** 文件页签：磁盘上文件已删除 / 不可读。 */
    public static final String UI_FILE_MISSING = "ui.file.missing";

    // ---- 会话头部 ----
    /** 会话详情浮层标题。 */
    public static final String UI_SESSION_DETAILS_TITLE = "ui.session.details_title";
    /** 会话详情：Agent。 */
    public static final String UI_SESSION_AGENT = "ui.session.agent";
    /** 会话详情：会话 ID。 */
    public static final String UI_SESSION_ID = "ui.session.id";
    /** 会话详情：工作目录。 */
    public static final String UI_SESSION_CWD = "ui.session.cwd";
    /** 会话详情：创建时间。 */
    public static final String UI_SESSION_CREATED = "ui.session.created";
    /** 会话头部：未连接 Agent 时的芯片/名称占位。 */
    public static final String UI_SESSION_AGENT_UNKNOWN = "ui.session.agent_unknown";
    /** 会话头部 / 列表：历史会话的 Agent 已被删除或禁用。 */
    public static final String UI_SESSION_AGENT_UNAVAILABLE = "ui.session.agent_unavailable";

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
    /** 输入器：思考强度选择器标题。 */
    public static final String UI_COMPOSER_EFFORT_TITLE = "ui.composer.effort_title";
    /** 输入器：思考强度选择器脚注。 */
    public static final String UI_COMPOSER_EFFORT_FOOT = "ui.composer.effort_foot";
    /** 输入器：空闲提示。 */
    public static final String UI_COMPOSER_HINT_IDLE = "ui.composer.hint_idle";
    /** 输入器：引用消息卡片标题。 */
    public static final String UI_COMPOSER_QUOTE_LABEL = "ui.composer.quote_label";
    /** 输入器：移除引用消息。 */
    public static final String UI_COMPOSER_QUOTE_REMOVE = "ui.composer.quote_remove";

    /** 输入器：Agent / 模型 / 权限加载行（无 Agent 名时）。 */
    public static final String UI_COMPOSER_LOADING = "ui.composer.loading";
    /** 输入器：Agent / 模型 / 权限加载行（带 Agent 名）。 */
    public static final String UI_COMPOSER_LOADING_AGENT = "ui.composer.loading_agent";
    /** 输入器：上下文计量 tooltip / 无障碍文案。 */
    public static final String UI_COMPOSER_CONTEXT_TOOLTIP = "ui.composer.context_tooltip";

    /** 输入器：运行中把草稿加入待发送队列。 */
    public static final String UI_COMPOSER_QUEUE = "ui.composer.queue";
    /** 输入器：队列条标题（带条数）。 */
    public static final String UI_COMPOSER_QUEUE_TITLE = "ui.composer.queue.title";
    /** 输入器：暂停后手动恢复队列。 */
    public static final String UI_COMPOSER_QUEUE_SEND = "ui.composer.queue.send";
    /** 输入器：清空队列。 */
    public static final String UI_COMPOSER_QUEUE_CLEAR = "ui.composer.queue.clear";
    /** 输入器：从队列删除一条。 */
    public static final String UI_COMPOSER_QUEUE_REMOVE = "ui.composer.queue.remove";
    /** 输入器：立即打断当前回合并发送该条队列消息。 */
    public static final String UI_COMPOSER_QUEUE_FORCE = "ui.composer.queue.force";
    /** 输入器：队列已满提示。 */
    public static final String UI_COMPOSER_QUEUE_FULL = "ui.composer.queue.full";
    /** 输入器：队列条目附带的附件数量。 */
    public static final String UI_COMPOSER_QUEUE_ATTACHMENTS = "ui.composer.queue.attachments";
    /** 输入器：Queue 按钮的快捷键提示。 */
    public static final String UI_COMPOSER_QUEUE_HINT = "ui.composer.queue.hint";

    // ---- Git 面板补充 ----
    /** Git：搜索本地分支。 */
    public static final String UI_GIT_BRANCH_SEARCH = "ui.git.branch_search";
    /** Git：无匹配分支。 */
    public static final String UI_GIT_NO_BRANCHES = "ui.git.no_branches";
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
    /** 分支切换成功 notice（参数：目标分支）。 */
    public static final String UI_GIT_SWITCH_OK = "ui.git.switch.ok";
    /** 分支切换确认：确认按钮。 */
    public static final String UI_GIT_SWITCH_ACTION = "ui.git.switch.action";
    /** 分支切换失败标题。 */
    public static final String UI_GIT_SWITCH_FAILED = "ui.git.switch.failed";
    /** 分支浮层：新建分支入口。 */
    public static final String UI_GIT_CREATE_ENTRY = "ui.git.create.entry";
    /** 新建分支：标题。 */
    public static final String UI_GIT_CREATE_TITLE = "ui.git.create.title";
    /** 新建分支：副标题（参数：源分支）。 */
    public static final String UI_GIT_CREATE_SUBTITLE = "ui.git.create.subtitle";
    /** 新建分支：输入框占位。 */
    public static final String UI_GIT_CREATE_PROMPT = "ui.git.create.prompt";
    /** 新建分支：确认按钮。 */
    public static final String UI_GIT_CREATE_ACTION = "ui.git.create.action";
    /** 新建分支：名字不合法说明。 */
    public static final String UI_GIT_CREATE_INVALID = "ui.git.create.invalid";
    /** 新建分支：本地已存在同名分支。 */
    public static final String UI_GIT_CREATE_EXISTS = "ui.git.create.exists";
    /** 新建分支：任务运行中禁止创建说明。 */
    public static final String UI_GIT_CREATE_RUNNING = "ui.git.create.running";
    /** 新建分支成功 notice（参数：新分支名）。 */
    public static final String UI_GIT_CREATE_OK = "ui.git.create.ok";
    /** 分支浮层：本地分组标题。 */
    public static final String UI_GIT_BRANCH_LOCAL = "ui.git.branch.local";
    /** 分支浮层：远程分组标题。 */
    public static final String UI_GIT_BRANCH_REMOTE = "ui.git.branch.remote";
    /** 分支右键：把当前分支合并进这一条（{0}＝目标分支）。 */
    public static final String UI_GIT_BRANCH_MENU_MERGE = "ui.git.branch.menu_merge";
    /** 分支右键：删除本地分支。 */
    public static final String UI_GIT_BRANCH_MENU_DELETE = "ui.git.branch.menu_delete";
    /** 分支右键：删除远程分支。 */
    public static final String UI_GIT_BRANCH_MENU_DELETE_REMOTE = "ui.git.branch.menu_delete_remote";
    /** 分支右键：重命名本地分支。 */
    public static final String UI_GIT_BRANCH_MENU_RENAME = "ui.git.branch.menu_rename";
    /** 重命名分支：标题。 */
    public static final String UI_GIT_RENAME_TITLE = "ui.git.branch_rename.title";
    /** 重命名分支：副标题（{0}＝原分支名）。 */
    public static final String UI_GIT_RENAME_SUBTITLE = "ui.git.branch_rename.subtitle";
    /** 重命名分支：输入框占位。 */
    public static final String UI_GIT_RENAME_PROMPT = "ui.git.branch_rename.prompt";
    /** 重命名分支：确认按钮。 */
    public static final String UI_GIT_RENAME_ACTION = "ui.git.branch_rename.action";
    /** 重命名分支：名字不合法。 */
    public static final String UI_GIT_RENAME_INVALID = "ui.git.branch_rename.invalid";
    /** 重命名分支：新名字与已有分支重名。 */
    public static final String UI_GIT_RENAME_EXISTS = "ui.git.branch_rename.exists";
    /** 重命名分支：原分支已不存在。 */
    public static final String UI_GIT_RENAME_MISSING = "ui.git.branch_rename.missing";
    /** 重命名分支：与原名字相同。 */
    public static final String UI_GIT_RENAME_SAME = "ui.git.branch_rename.same";
    /** 重命名分支：命令失败。 */
    public static final String UI_GIT_RENAME_FAILED = "ui.git.branch_rename.failed";
    /** 重命名分支成功提示（{0}＝原分支名，{1}＝新分支名）。 */
    public static final String UI_GIT_RENAME_OK = "ui.git.branch_rename.ok";
    /** 分支右键：复制分支名。 */
    public static final String UI_GIT_BRANCH_MENU_COPY = "ui.git.branch.menu_copy";
    /** 删除分支：标题。 */
    public static final String UI_GIT_BRANCH_DELETE_TITLE = "ui.git.branch_delete.title";
    /** 删除本地分支：正文（{0}＝分支名）。 */
    public static final String UI_GIT_BRANCH_DELETE_BODY = "ui.git.branch_delete.body";
    /** 删除分支：确认按钮。 */
    public static final String UI_GIT_BRANCH_DELETE_ACTION = "ui.git.branch_delete.action";
    /** 删除分支：强制删除按钮。 */
    public static final String UI_GIT_BRANCH_DELETE_FORCE_ACTION =
        "ui.git.branch_delete.force_action";
    /** 删除分支：未合并提示（{0}＝分支名）。 */
    public static final String UI_GIT_BRANCH_DELETE_UNMERGED = "ui.git.branch_delete.unmerged";
    /** 删除分支：当前分支不能删。 */
    public static final String UI_GIT_BRANCH_DELETE_CURRENT = "ui.git.branch_delete.current";
    /** 删除分支：分支不存在。 */
    public static final String UI_GIT_BRANCH_DELETE_MISSING = "ui.git.branch_delete.missing";
    /** 删除分支：名字不合法。 */
    public static final String UI_GIT_BRANCH_DELETE_INVALID = "ui.git.branch_delete.invalid";
    /** 删除分支：命令失败。 */
    public static final String UI_GIT_BRANCH_DELETE_FAILED = "ui.git.branch_delete.failed";
    /** 删除远程分支：标题。 */
    public static final String UI_GIT_DELETE_REMOTE_TITLE = "ui.git.delete_remote.title";
    /** 删除远程分支：正文（{0}＝远程分支名）。 */
    public static final String UI_GIT_DELETE_REMOTE_BODY = "ui.git.delete_remote.body";
    /** 删除远程分支：确认按钮。 */
    public static final String UI_GIT_DELETE_REMOTE_ACTION = "ui.git.delete_remote.action";
    /** 删除远程分支：失败。 */
    public static final String UI_GIT_DELETE_REMOTE_FAILED = "ui.git.delete_remote.failed";
    /** 删除分支成功提示（{0}＝分支名）。 */
    public static final String UI_GIT_BRANCH_DELETE_OK = "ui.git.branch_delete.ok";
    /** 合并进分支：标题。 */
    public static final String UI_GIT_MERGE_TITLE = "ui.git.merge_into.title";
    /** 合并进分支：副标题（{0}＝源分支，{1}＝目标分支）。 */
    public static final String UI_GIT_MERGE_SUBTITLE = "ui.git.merge_into.subtitle";
    /** 合并进分支：确认按钮（{0}＝目标分支）。 */
    public static final String UI_GIT_MERGE_ACTION = "ui.git.merge_into.action";
    /** 合并进分支：同一分支。 */
    public static final String UI_GIT_MERGE_SAME = "ui.git.merge_into.same";
    /** 合并进分支：分支不存在。 */
    public static final String UI_GIT_MERGE_INVALID = "ui.git.merge_into.invalid";
    /** 合并进分支：切过去失败。 */
    public static final String UI_GIT_MERGE_SWITCH_FAILED = "ui.git.merge_into.switch_failed";
    /** 合并进分支：执行失败（非冲突）。 */
    public static final String UI_GIT_MERGE_FAILED = "ui.git.merge_into.failed";
    /** 合并进分支：冲突（{0}＝目标分支）。 */
    public static final String UI_GIT_MERGE_CONFLICT = "ui.git.merge_into.conflict";
    /** 合并预演有冲突：标题。 */
    public static final String UI_GIT_MERGE_CONFLICT_TITLE = "ui.git.merge_into.conflict_title";
    /** 合并预演有冲突：副标题（{0}＝源分支，{1}＝目标分支，{2}＝冲突文件数）。 */
    public static final String UI_GIT_MERGE_CONFLICT_SUBTITLE = "ui.git.merge_into.conflict_subtitle";
    /** 合并预演有冲突：仍然合并按钮。 */
    public static final String UI_GIT_MERGE_CONFLICT_ACTION = "ui.git.merge_into.conflict_action";
    /** 合并预演有冲突：风险说明（{0}＝目标分支，{1}＝冲突文件数）。 */
    public static final String UI_GIT_MERGE_CONFLICT_NOTE = "ui.git.merge_into.conflict_note";
    /** 合并进分支成功提示（{0}＝源分支，{1}＝目标分支）。 */
    public static final String UI_GIT_MERGE_INTO_OK = "ui.git.merge_into.ok";
    /** 合并态横幅：标题。 */
    public static final String UI_GIT_MERGE_BANNER_TITLE = "ui.git.merge_banner.title";
    /** 合并态横幅：还有冲突（{0}＝冲突文件数）。 */
    public static final String UI_GIT_MERGE_BANNER_CONFLICTS = "ui.git.merge_banner.conflicts";
    /** 合并态横幅：冲突已全部解决，等提交。 */
    public static final String UI_GIT_MERGE_BANNER_READY = "ui.git.merge_banner.ready";
    /** 合并态横幅：按已解决全部时的工作方式说明。 */
    public static final String UI_GIT_MERGE_BANNER_NOTE = "ui.git.merge_banner.note";
    /** 合并态：放弃合并按钮。 */
    public static final String UI_GIT_ABORT_MERGE = "ui.git.abort_merge";
    /** 合并态：放弃合并失败。 */
    public static final String UI_GIT_ABORT_MERGE_FAILED = "ui.git.abort_merge.failed";
    /** 合并态：放弃合并完成（{0}＝分支）。 */
    public static final String UI_GIT_ABORT_MERGE_OK = "ui.git.abort_merge.ok";
    /** 合并态：放弃合并确认标题（{0}＝分支）。 */
    public static final String UI_GIT_ABORT_MERGE_TITLE = "ui.git.abort_merge.title";
    /** 合并态：放弃合并确认副标题（{0}＝分支，{1}＝冲突文件数）。 */
    public static final String UI_GIT_ABORT_MERGE_SUBTITLE = "ui.git.abort_merge.subtitle";
    /** 合并态：标记已解决按钮。 */
    public static final String UI_GIT_RESOLVE_MERGE = "ui.git.resolve_merge";
    /** 合并态：标记已解决失败。 */
    public static final String UI_GIT_RESOLVE_MERGE_FAILED = "ui.git.resolve_merge.failed";
    /** 合并态：标记已解决完成（{0}＝文件数）。 */
    public static final String UI_GIT_RESOLVE_MERGE_OK = "ui.git.resolve_merge.ok";
    /** 合并态：采用当前分支版本（ours）。 */
    public static final String UI_GIT_ACCEPT_OURS = "ui.git.accept_ours";
    /** 合并态：采用当前分支版本失败。 */
    public static final String UI_GIT_ACCEPT_OURS_FAILED = "ui.git.accept_ours.failed";
    /** 合并态：采用当前分支版本完成（{0}＝文件数）。 */
    public static final String UI_GIT_ACCEPT_OURS_OK = "ui.git.accept_ours.ok";
    /** 合并态：采用合入分支版本（theirs）。 */
    public static final String UI_GIT_ACCEPT_THEIRS = "ui.git.accept_theirs";
    /** 合并态：采用合入分支版本失败。 */
    public static final String UI_GIT_ACCEPT_THEIRS_FAILED = "ui.git.accept_theirs.failed";
    /** 合并态：采用合入分支版本完成（{0}＝文件数）。 */
    public static final String UI_GIT_ACCEPT_THEIRS_OK = "ui.git.accept_theirs.ok";
    /** 合并态：继续合并按钮。 */
    public static final String UI_GIT_CONTINUE_MERGE = "ui.git.continue_merge";
    /** 合并态：继续合并失败。 */
    public static final String UI_GIT_CONTINUE_MERGE_FAILED = "ui.git.continue_merge.failed";
    /** 合并态：还有冲突没解决，不能继续。 */
    public static final String UI_GIT_CONTINUE_MERGE_UNMERGED = "ui.git.continue_merge.unmerged";
    /** 合并态：继续合并完成（{0}＝分支）。 */
    public static final String UI_GIT_CONTINUE_MERGE_OK = "ui.git.continue_merge.ok";
    /** 非仓库：初始化仓库按钮。 */
    public static final String UI_GIT_INIT = "ui.git.init";
    /** 初始化仓库：确认标题。 */
    public static final String UI_GIT_INIT_TITLE = "ui.git.init.title";
    /** 初始化仓库：确认副标题（{0}＝目录名）。 */
    public static final String UI_GIT_INIT_SUBTITLE = "ui.git.init.subtitle";
    /** 初始化仓库：写 .gitignore 的勾选项。 */
    public static final String UI_GIT_INIT_GITIGNORE = "ui.git.init.gitignore";
    /** 初始化仓库：不自动提交的说明。 */
    public static final String UI_GIT_INIT_NOTE = "ui.git.init.note";
    /** 初始化仓库：没配提交身份的提示。 */
    public static final String UI_GIT_INIT_IDENTITY = "ui.git.init.identity";
    /** 初始化仓库：成功（{0}＝分支）。 */
    public static final String UI_GIT_INIT_OK = "ui.git.init.ok";
    /** 初始化仓库：失败。 */
    public static final String UI_GIT_INIT_FAILED = "ui.git.init.failed";
    /** 初始化仓库：已经是仓库。 */
    public static final String UI_GIT_INIT_ALREADY = "ui.git.init.already";
    /** 初始化仓库：git 不可用。 */
    public static final String UI_GIT_INIT_NO_GIT = "ui.git.init.no_git";
    /** 状态栏：正在初始化仓库。 */
    public static final String UI_STATUS_TASK_INITIALIZING = "ui.status.task.initializing";
    /** 推送无 upstream：标题。 */
    public static final String UI_GIT_PUBLISH_TITLE = "ui.git.publish.title";
    /** 推送无 upstream 且没有远端：副标题（{0}＝远端名，{1}＝分支）。 */
    public static final String UI_GIT_PUBLISH_URL_SUBTITLE = "ui.git.publish.url_subtitle";
    /** 推送无 upstream：远端 URL 输入框占位。 */
    public static final String UI_GIT_PUBLISH_URL_PROMPT = "ui.git.publish.url_prompt";
    /** 推送无 upstream：添加远端并推送按钮。 */
    public static final String UI_GIT_PUBLISH_ADD_ACTION = "ui.git.publish.add_action";
    /** 推送无 upstream 但已有远端：副标题（{0}＝分支）。 */
    public static final String UI_GIT_PUBLISH_PICK_SUBTITLE = "ui.git.publish.pick_subtitle";
    /** 推送无 upstream：远端选择框占位。 */
    public static final String UI_GIT_PUBLISH_REMOTE_LABEL = "ui.git.publish.remote_label";
    /** 推送无 upstream：推送并设 upstream 按钮。 */
    public static final String UI_GIT_PUBLISH_PICK_ACTION = "ui.git.publish.pick_action";
    /** 推送无 upstream：分支还没有提交。 */
    public static final String UI_GIT_PUBLISH_NO_COMMITS = "ui.git.publish.no_commits";
    /** 推送无 upstream：URL 不合法。 */
    public static final String UI_GIT_PUBLISH_URL_INVALID = "ui.git.publish.url_invalid";
    /** 推送无 upstream：成功（{0}＝分支，{1}＝远端）。 */
    public static final String UI_GIT_PUBLISH_OK = "ui.git.publish.ok";
    /** 发布对话框：凭据区用户名标签。 */
    public static final String UI_GIT_PUBLISH_CREDENTIAL_USER_LABEL =
        "ui.git.publish.credential_user_label";
    /** 发布对话框：凭据区用户名占位。 */
    public static final String UI_GIT_PUBLISH_CREDENTIAL_USER_PROMPT =
        "ui.git.publish.credential_user_prompt";
    /** 发布对话框：凭据区密码 / 令牌标签。 */
    public static final String UI_GIT_PUBLISH_CREDENTIAL_PASSWORD_LABEL =
        "ui.git.publish.credential_password_label";
    /** 发布对话框：凭据区密码 / 令牌占位。 */
    public static final String UI_GIT_PUBLISH_CREDENTIAL_PASSWORD_PROMPT =
        "ui.git.publish.credential_password_prompt";
    /** 发布对话框：凭据区说明（留空含义 + 存盘方式）。 */
    public static final String UI_GIT_PUBLISH_CREDENTIAL_NOTE = "ui.git.publish.credential_note";
    /** 发布对话框：用户名与密码只填了一边。 */
    public static final String UI_GIT_PUBLISH_CREDENTIAL_INCOMPLETE =
        "ui.git.publish.credential_incomplete";
    /** 凭据：非 http(s) 远端不能保存凭据。 */
    public static final String UI_GIT_CREDENTIAL_UNSUPPORTED = "ui.git.credential.unsupported";
    /** 凭据：用户名或密码含不能写入的字符。 */
    public static final String UI_GIT_CREDENTIAL_INVALID = "ui.git.credential.invalid";
    /** 凭据：保存失败。 */
    public static final String UI_GIT_CREDENTIAL_FAILED = "ui.git.credential.failed";
    /** Git 操作失败：认证或权限被拒。 */
    public static final String UI_GIT_AUTH_FAILED = "ui.git.auth_failed";
    /** 远端名不合法。 */
    public static final String UI_GIT_REMOTE_INVALID = "ui.git.remote.invalid";
    /** 远端 URL 不合法。 */
    public static final String UI_GIT_REMOTE_URL_INVALID = "ui.git.remote.url_invalid";
    /** 远端名已存在。 */
    public static final String UI_GIT_REMOTE_EXISTS = "ui.git.remote.exists";
    /** 添加远端失败。 */
    public static final String UI_GIT_REMOTE_ADD_FAILED = "ui.git.remote.add_failed";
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
    /** Git：手动 fetch。 */
    public static final String UI_GIT_FETCH = "ui.git.fetch";
    /** Git：手动 pull。 */
    public static final String UI_GIT_PULL = "ui.git.pull";
    /** Git：手动 commit（只提交暂存区）。 */
    public static final String UI_GIT_COMMIT = "ui.git.commit";
    /** Git：手动 push（推送当前分支上游）。 */
    public static final String UI_GIT_PUSH = "ui.git.push";
    /** Git：提交信息输入框占位。 */
    public static final String UI_GIT_COMMIT_MESSAGE = "ui.git.commit_message";
    /** Git：提交信息为空。 */
    public static final String UI_GIT_COMMIT_NO_MESSAGE = "ui.git.commit.no_message";
    /** Git：fetch 完成。 */
    public static final String UI_GIT_FETCH_OK = "ui.git.fetch.ok";
    /** Git：pull 完成。 */
    public static final String UI_GIT_PULL_OK = "ui.git.pull.ok";
    /** Git：commit 完成。 */
    public static final String UI_GIT_COMMIT_OK = "ui.git.commit.ok";
    /** Git：push 完成。 */
    public static final String UI_GIT_PUSH_OK = "ui.git.push.ok";
    /** Git：fetch / pull 失败（参数：Git 原文）。 */
    public static final String UI_GIT_SYNC_FAILED = "ui.git.sync.failed";
    /** Git：没有工作区，无法执行同步。 */
    public static final String UI_GIT_SYNC_NO_REPO = "ui.git.sync.no_repo";
    /** Git：已有操作在跑，拒绝重复触发。 */
    public static final String UI_GIT_SYNC_BUSY = "ui.git.sync.busy";

    /** Git 文件右键菜单：打开。 */
    public static final String UI_GIT_MENU_OPEN = "ui.git.menu.open";

    /** Git 文件右键菜单：查看工作区 diff。 */
    public static final String UI_GIT_MENU_OPEN_DIFF = "ui.git.menu.open_diff";

    /** diff 页签标题模板（参数：文件名）。 */
    public static final String UI_GIT_DIFF_TAB = "ui.git.diff.tab";

    /** 工作区没有改动时的提示。 */
    public static final String UI_GIT_DIFF_EMPTY = "ui.git.diff.empty";

    /** 二进制文件没有文本 diff 的提示。 */
    public static final String UI_GIT_DIFF_BINARY = "ui.git.diff.binary";

    /** diff 超过上限被截断的提示。 */
    public static final String UI_GIT_DIFF_TRUNCATED = "ui.git.diff.truncated";

    /** 读取 diff 失败的提示（参数：git 错误）。 */
    public static final String UI_GIT_DIFF_FAILED = "ui.git.diff.failed";

    /** 提交图：加载中。 */
    public static final String UI_GIT_GRAPH_LOADING = "ui.git.graph.loading";
    /** 提交图：仓库还没有提交。 */
    public static final String UI_GIT_GRAPH_EMPTY = "ui.git.graph.empty";
    /** 提交图：目录不在 Git 仓库里。 */
    public static final String UI_GIT_GRAPH_NO_REPO = "ui.git.graph.no_repo";
    /** 提交图：读取失败（参数：git 错误）。 */
    public static final String UI_GIT_GRAPH_FAILED = "ui.git.graph.failed";
    /** 提交图：提交数（参数：数量）。 */
    public static final String UI_GIT_GRAPH_COUNT = "ui.git.graph.count";
    /** 提交图：达到读取上限（参数：数量）。 */
    public static final String UI_GIT_GRAPH_COUNT_MORE = "ui.git.graph.count_more";
    /** 提交图：提交没有主题时的占位。 */
    public static final String UI_GIT_GRAPH_NO_SUBJECT = "ui.git.graph.no_subject";
    /** 提交详情：返回提交列表。 */
    public static final String UI_GIT_GRAPH_DETAIL_BACK = "ui.git.graph.detail.back";
    /** 提交详情：正在读取。 */
    public static final String UI_GIT_GRAPH_DETAIL_LOADING = "ui.git.graph.detail.loading";
    /** 提交详情：读取失败（参数：git 错误）。 */
    public static final String UI_GIT_GRAPH_DETAIL_FAILED = "ui.git.graph.detail.failed";
    /** 提交详情：变更文件数（参数：数量）。 */
    public static final String UI_GIT_GRAPH_DETAIL_FILES = "ui.git.graph.detail.files";
    /** 提交详情：变更文件数达到上限（参数：数量）。 */
    public static final String UI_GIT_GRAPH_DETAIL_FILES_MORE = "ui.git.graph.detail.files_more";
    /** 提交详情：这次提交没有文件改动。 */
    public static final String UI_GIT_GRAPH_DETAIL_NO_FILES = "ui.git.graph.detail.no_files";
    /** 提交详情：提交没有正文时的占位。 */
    public static final String UI_GIT_GRAPH_DETAIL_NO_BODY = "ui.git.graph.detail.no_body";
    /** 提交详情：变更文件行的 tooltip。 */
    public static final String UI_GIT_GRAPH_DETAIL_OPEN = "ui.git.graph.detail.open";
    /** 提交图：右键复制完整 hash。 */
    public static final String UI_GIT_GRAPH_COPY_HASH = "ui.git.graph.copy_hash";
    /** 提交图：提交还没推到任何远端跟踪分支。 */
    public static final String UI_GIT_GRAPH_UNPUSHED = "ui.git.graph.unpushed";
    /** 提交图：「未推送」标记的悬停说明。 */
    public static final String UI_GIT_GRAPH_UNPUSHED_TIP = "ui.git.graph.unpushed_tip";
    /** 提交内 diff 页签标题（参数：文件名、短 hash）。 */
    public static final String UI_GIT_COMMIT_DIFF_TAB = "ui.git.commit_diff.tab";
    /** 提交内 diff 为空时的提示。 */
    public static final String UI_GIT_COMMIT_DIFF_EMPTY = "ui.git.commit_diff.empty";
    /** Git 文件右键菜单：复制路径。 */
    public static final String UI_GIT_MENU_COPY_PATH = "ui.git.menu.copy_path";
    /** Git 文件右键菜单：标题——当前选中 N 个文件。 */
    public static final String UI_GIT_SELECTED_COUNT = "ui.git.selected_count";
    /** Git 文件右键菜单：回滚（单选）。 */
    public static final String UI_GIT_ROLLBACK = "ui.git.rollback";
    /** Git 文件右键菜单：回滚（多选，{0}＝数量）。 */
    public static final String UI_GIT_ROLLBACK_MANY = "ui.git.rollback_many";
    /** Git 文件右键菜单：删除未跟踪文件（单选）。 */
    public static final String UI_GIT_DELETE_FILE = "ui.git.delete_file";
    /** Git 文件右键菜单：删除未跟踪文件（多选，{0}＝数量）。 */
    public static final String UI_GIT_DELETE_FILE_MANY = "ui.git.delete_file_many";
    /** Git 回滚确认：标题。 */
    public static final String UI_GIT_ROLLBACK_TITLE = "ui.git.rollback.title";
    /** Git 回滚确认：说明（{0}＝文件数）。 */
    public static final String UI_GIT_ROLLBACK_BODY = "ui.git.rollback.body";
    /** Git 回滚确认：附带删除说明（{0}＝数量）。 */
    public static final String UI_GIT_ROLLBACK_DELETE_NOTE = "ui.git.rollback.delete_note";
    /** Git 回滚确认：主按钮。 */
    public static final String UI_GIT_ROLLBACK_ACTION = "ui.git.rollback.action";
    /** Git 删除未跟踪确认：标题。 */
    public static final String UI_GIT_DELETE_TITLE = "ui.git.delete.title";
    /** Git 删除未跟踪确认：说明（{0}＝文件数）。 */
    public static final String UI_GIT_DELETE_BODY = "ui.git.delete.body";
    /** Git 删除未跟踪确认：主按钮。 */
    public static final String UI_GIT_DELETE_ACTION = "ui.git.delete.action";
    /** Git 回滚成功通知（{0}＝文件数）。 */
    public static final String UI_GIT_ROLLBACK_OK = "ui.git.rollback.ok";
    /** Git 回滚失败（{0}＝Git 原文）。 */
    public static final String UI_GIT_ROLLBACK_FAILED = "ui.git.rollback.failed";

    /** Git 文件右键菜单：暂存（单选）。 */
    public static final String UI_GIT_STAGE = "ui.git.stage";
    /** Git 文件右键菜单：暂存（多选，{0}＝数量）。 */
    public static final String UI_GIT_STAGE_MANY = "ui.git.stage_many";
    /** Git 文件右键菜单：取消暂存（单选）。 */
    public static final String UI_GIT_UNSTAGE = "ui.git.unstage";
    /** Git 文件右键菜单：取消暂存（多选，{0}＝数量）。 */
    public static final String UI_GIT_UNSTAGE_MANY = "ui.git.unstage_many";
    /** Git 分组标题：全部暂存。 */
    public static final String UI_GIT_STAGE_ALL = "ui.git.stage_all";
    /** Git 分组标题：全部取消暂存。 */
    public static final String UI_GIT_UNSTAGE_ALL = "ui.git.unstage_all";
    /** Git 暂存失败（{0}＝Git 原文）。 */
    public static final String UI_GIT_STAGE_FAILED = "ui.git.stage.failed";
    /** Git 取消暂存失败（{0}＝Git 原文）。 */
    public static final String UI_GIT_UNSTAGE_FAILED = "ui.git.unstage.failed";
    /** Git 提交区提示：只提交暂存区内容。 */
    public static final String UI_GIT_COMMIT_ONLY_STAGED = "ui.git.commit.only_staged";
    /** Git 提交区：更多操作按钮 tooltip。 */
    public static final String UI_GIT_COMMIT_MORE = "ui.git.commit.more";
    /** Git 提交区菜单：修改最近一次提交。 */
    public static final String UI_GIT_COMMIT_AMEND_ENTRY = "ui.git.commit.amend_entry";
    /** Git 提交区菜单：撤销最近一次提交。 */
    public static final String UI_GIT_COMMIT_UNDO_ENTRY = "ui.git.commit.undo_entry";
    /** Git 提交失败：提交信息非法。 */
    public static final String UI_GIT_COMMIT_INVALID_MESSAGE = "ui.git.commit.invalid_message";
    /** Git 提交失败：暂存区为空。 */
    public static final String UI_GIT_COMMIT_NO_STAGED = "ui.git.commit.no_staged";
    /** Git 提交失败：仍有未解决冲突。 */
    public static final String UI_GIT_COMMIT_CONFLICTS = "ui.git.commit.conflicts";
    /** Git 提交失败：已暂存内容有空白错误（{0}＝git 输出）。 */
    public static final String UI_GIT_COMMIT_WHITESPACE = "ui.git.commit.whitespace";
    /** Git 提交失败：未配置 user.name / user.email。 */
    public static final String UI_GIT_COMMIT_NO_IDENTITY = "ui.git.commit.no_identity";
    /** Git 提交 / 修改 / 撤销：仓库还没有提交。 */
    public static final String UI_GIT_COMMIT_NO_COMMITS = "ui.git.commit.no_commits";
    /** Amend 弹窗：标题。 */
    public static final String UI_GIT_AMEND_TITLE = "ui.git.amend.title";
    /** Amend 弹窗：副标题。 */
    public static final String UI_GIT_AMEND_SUBTITLE = "ui.git.amend.subtitle";
    /** Amend 弹窗：提交信息标签。 */
    public static final String UI_GIT_AMEND_MESSAGE_LABEL = "ui.git.amend.message_label";
    /** Amend 弹窗：提交信息占位。 */
    public static final String UI_GIT_AMEND_MESSAGE_PROMPT = "ui.git.amend.message_prompt";
    /** Amend 弹窗：并入暂存改动勾选项（{0}＝暂存文件数）。 */
    public static final String UI_GIT_AMEND_INCLUDE = "ui.git.amend.include";
    /** Amend 弹窗：没有可并入的暂存改动。 */
    public static final String UI_GIT_AMEND_INCLUDE_NONE = "ui.git.amend.include_none";
    /** Amend 弹窗：确认按钮。 */
    public static final String UI_GIT_AMEND_ACTION = "ui.git.amend.action";
    /** Amend 成功通知。 */
    public static final String UI_GIT_AMEND_OK = "ui.git.amend.ok";
    /** Amend 失败（{0}＝原因）。 */
    public static final String UI_GIT_AMEND_FAILED = "ui.git.amend.failed";
    /** 撤销最近提交确认：标题。 */
    public static final String UI_GIT_UNDO_COMMIT_TITLE = "ui.git.undo_commit.title";
    /** 撤销最近提交确认：说明（{0}＝分支名）。 */
    public static final String UI_GIT_UNDO_COMMIT_SUBTITLE = "ui.git.undo_commit.subtitle";
    /** 撤销最近提交确认：主按钮。 */
    public static final String UI_GIT_UNDO_COMMIT_ACTION = "ui.git.undo_commit.action";
    /** 撤销最近提交成功通知（{0}＝分支名）。 */
    public static final String UI_GIT_UNDO_COMMIT_OK = "ui.git.undo_commit.ok";
    /** 撤销最近提交失败（{0}＝原因）。 */
    public static final String UI_GIT_UNDO_COMMIT_FAILED = "ui.git.undo_commit.failed";
    /** 提交区更多菜单：保存 stash 入口。 */
    public static final String UI_GIT_COMMIT_STASH_ENTRY = "ui.git.commit.stash_entry";
    /** Stash 对话框：标题。 */
    public static final String UI_GIT_STASH_TITLE = "ui.git.stash.title";
    /** Stash 对话框：说明。 */
    public static final String UI_GIT_STASH_SUBTITLE = "ui.git.stash.subtitle";
    /** Stash 对话框：说明输入标签。 */
    public static final String UI_GIT_STASH_MESSAGE_LABEL = "ui.git.stash.message_label";
    /** Stash 对话框：说明输入占位。 */
    public static final String UI_GIT_STASH_MESSAGE_PROMPT = "ui.git.stash.message_prompt";
    /** Stash 对话框：是否包含未跟踪文件。 */
    public static final String UI_GIT_STASH_INCLUDE_UNTRACKED = "ui.git.stash.include_untracked";
    /** Stash 对话框：行为说明。 */
    public static final String UI_GIT_STASH_NOTE = "ui.git.stash.note";
    /** Stash 对话框：确认按钮。 */
    public static final String UI_GIT_STASH_ACTION = "ui.git.stash.action";
    /** Stash 保存成功。 */
    public static final String UI_GIT_STASH_SAVED = "ui.git.stash.saved";
    /** Stash 保存失败（{0}＝原因）。 */
    public static final String UI_GIT_STASH_FAILED = "ui.git.stash.failed";
    /** Stash 保存：没有可暂存改动。 */
    public static final String UI_GIT_STASH_NOTHING = "ui.git.stash.nothing";
    /** Stash 保存：存在未解决冲突。 */
    public static final String UI_GIT_STASH_CONFLICTS = "ui.git.stash.conflicts";
    /** Stash 列表分组标题。 */
    public static final String UI_GIT_STASH_GROUP = "ui.git.stash.group";
    /** Stash 行菜单：应用。 */
    public static final String UI_GIT_STASH_APPLY = "ui.git.stash.apply";
    /** Stash 行菜单：弹出。 */
    public static final String UI_GIT_STASH_POP = "ui.git.stash.pop";
    /** Stash 行菜单：丢弃。 */
    public static final String UI_GIT_STASH_DROP = "ui.git.stash.drop";
    /** Stash 行菜单：复制名称。 */
    public static final String UI_GIT_STASH_COPY = "ui.git.stash.copy";
    /** 丢弃 stash 确认：标题。 */
    public static final String UI_GIT_STASH_DROP_TITLE = "ui.git.stash.drop_title";
    /** 丢弃 stash 确认：正文（{0}＝stash 引用）。 */
    public static final String UI_GIT_STASH_DROP_BODY = "ui.git.stash.drop_body";
    /** 丢弃 stash 确认：主按钮。 */
    public static final String UI_GIT_STASH_DROP_ACTION = "ui.git.stash.drop_action";
    /** 丢弃 stash 成功（{0}＝stash 引用）。 */
    public static final String UI_GIT_STASH_DROPPED = "ui.git.stash.dropped";
    /** 应用 stash 成功（{0}＝stash 引用）。 */
    public static final String UI_GIT_STASH_APPLIED = "ui.git.stash.applied";
    /** 弹出 stash 成功（{0}＝stash 引用）。 */
    public static final String UI_GIT_STASH_POPPED = "ui.git.stash.popped";
    /** 应用 stash 失败（{0}＝原因）。 */
    public static final String UI_GIT_STASH_APPLY_FAILED = "ui.git.stash.apply_failed";
    /** 弹出 stash 失败（{0}＝原因）。 */
    public static final String UI_GIT_STASH_POP_FAILED = "ui.git.stash.pop_failed";
    /** 丢弃 stash 失败（{0}＝原因）。 */
    public static final String UI_GIT_STASH_DROP_FAILED = "ui.git.stash.drop_failed";
    /** stash 引用已不存在。 */
    public static final String UI_GIT_STASH_NOT_FOUND = "ui.git.stash.not_found";
    /** 分支切换确认：Stash 后切换按钮。 */
    public static final String UI_GIT_STASH_SWITCH_ACTION = "ui.git.stash.switch_action";
    /** 分支切换前自动 stash 的说明（{0}＝目标分支）。 */
    public static final String UI_GIT_STASH_SWITCH_MESSAGE = "ui.git.stash.switch_message";
    /** Stash 后切换成功（{0}＝目标分支）。 */
    public static final String UI_GIT_STASH_SWITCH_OK = "ui.git.stash.switch_ok";
    /** 切换前 stash 失败（{0}＝原因）。 */
    public static final String UI_GIT_STASH_SWITCH_FAILED = "ui.git.stash.switch_failed";
    /** 已 stash 但切换失败时的补充说明。 */
    public static final String UI_GIT_STASH_SWITCH_PARTIAL = "ui.git.stash.switch_partial";
    /** Tag 列表分组标题。 */
    public static final String UI_GIT_TAG_GROUP = "ui.git.tag.group";
    /** 提交行 / 分支行菜单：创建 tag 入口。 */
    public static final String UI_GIT_TAG_CREATE_ENTRY = "ui.git.tag.create_entry";
    /** 创建 tag 对话框：标题。 */
    public static final String UI_GIT_TAG_CREATE_TITLE = "ui.git.tag.create_title";
    /** 创建 tag 对话框：副标题（{0}＝目标）。 */
    public static final String UI_GIT_TAG_CREATE_SUBTITLE = "ui.git.tag.create_subtitle";
    /** 创建 tag 对话框：名称标签。 */
    public static final String UI_GIT_TAG_NAME_LABEL = "ui.git.tag.name_label";
    /** 创建 tag 对话框：名称占位。 */
    public static final String UI_GIT_TAG_NAME_PROMPT = "ui.git.tag.name_prompt";
    /** 创建 tag 对话框：名称非法提示。 */
    public static final String UI_GIT_TAG_NAME_INVALID = "ui.git.tag.name_invalid";
    /** 创建 tag 对话框：名称重名提示。 */
    public static final String UI_GIT_TAG_NAME_EXISTS = "ui.git.tag.name_exists";
    /** 创建 tag 对话框：附注 tag 复选项。 */
    public static final String UI_GIT_TAG_ANNOTATED = "ui.git.tag.annotated";
    /** 创建 tag 对话框：附注信息标签。 */
    public static final String UI_GIT_TAG_MESSAGE_LABEL = "ui.git.tag.message_label";
    /** 创建 tag 对话框：附注信息占位。 */
    public static final String UI_GIT_TAG_MESSAGE_PROMPT = "ui.git.tag.message_prompt";
    /** 创建 tag 对话框：附注信息必填提示。 */
    public static final String UI_GIT_TAG_MESSAGE_REQUIRED = "ui.git.tag.message_required";
    /** 创建 tag 对话框：确认按钮。 */
    public static final String UI_GIT_TAG_CREATE_ACTION = "ui.git.tag.create_action";
    /** 创建 tag 成功（{0}＝tag 名）。 */
    public static final String UI_GIT_TAG_CREATED = "ui.git.tag.created";
    /** 创建 tag 失败（{0}＝原因）。 */
    public static final String UI_GIT_TAG_CREATE_FAILED = "ui.git.tag.create_failed";
    /** Tag 行菜单：复制 tag 名。 */
    public static final String UI_GIT_TAG_COPY = "ui.git.tag.copy";
    /** Tag 行菜单：删除本地 tag。 */
    public static final String UI_GIT_TAG_DELETE = "ui.git.tag.delete";
    /** 删除本地 tag 确认：标题。 */
    public static final String UI_GIT_TAG_DELETE_TITLE = "ui.git.tag.delete_title";
    /** 删除本地 tag 确认：正文（{0}＝tag 名）。 */
    public static final String UI_GIT_TAG_DELETE_BODY = "ui.git.tag.delete_body";
    /** 删除本地 tag 确认：主按钮。 */
    public static final String UI_GIT_TAG_DELETE_ACTION = "ui.git.tag.delete_action";
    /** 删除本地 tag 成功（{0}＝tag 名）。 */
    public static final String UI_GIT_TAG_DELETED = "ui.git.tag.deleted";
    /** 删除本地 tag 失败（{0}＝原因）。 */
    public static final String UI_GIT_TAG_DELETE_FAILED = "ui.git.tag.delete_failed";
    /** Tag 行菜单：推送 tag。 */
    public static final String UI_GIT_TAG_PUSH = "ui.git.tag.push";
    /** 推送 tag 对话框：标题。 */
    public static final String UI_GIT_TAG_PUSH_TITLE = "ui.git.tag.push_title";
    /** 推送 tag 对话框：正文（{0}＝tag 名）。 */
    public static final String UI_GIT_TAG_PUSH_BODY = "ui.git.tag.push_body";
    /** 推送 tag 对话框：远端标签。 */
    public static final String UI_GIT_TAG_REMOTE_LABEL = "ui.git.tag.remote_label";
    /** 推送 tag 对话框：确认按钮。 */
    public static final String UI_GIT_TAG_PUSH_ACTION = "ui.git.tag.push_action";
    /** 推送 tag 成功（{0}＝tag 名，{1}＝远端名）。 */
    public static final String UI_GIT_TAG_PUSHED = "ui.git.tag.pushed";
    /** 推送 tag 失败（{0}＝原因）。 */
    public static final String UI_GIT_TAG_PUSH_FAILED = "ui.git.tag.push_failed";
    /** Tag 行菜单：删除远端 tag。 */
    public static final String UI_GIT_TAG_DELETE_REMOTE = "ui.git.tag.delete_remote";
    /** 删除远端 tag 对话框：标题。 */
    public static final String UI_GIT_TAG_DELETE_REMOTE_TITLE = "ui.git.tag.delete_remote_title";
    /** 删除远端 tag 对话框：正文（{0}＝tag 名，{1}＝远端名）。 */
    public static final String UI_GIT_TAG_DELETE_REMOTE_BODY = "ui.git.tag.delete_remote_body";
    /** 删除远端 tag 对话框：确认按钮。 */
    public static final String UI_GIT_TAG_DELETE_REMOTE_ACTION = "ui.git.tag.delete_remote_action";
    /** 删除远端 tag 成功（{0}＝tag 名，{1}＝远端名）。 */
    public static final String UI_GIT_TAG_DELETED_REMOTE = "ui.git.tag.deleted_remote";
    /** 删除远端 tag 失败（{0}＝原因）。 */
    public static final String UI_GIT_TAG_DELETE_REMOTE_FAILED = "ui.git.tag.delete_remote_failed";
    /** 没有远端时推送 / 删除远端 tag 的提示。 */
    public static final String UI_GIT_TAG_NO_REMOTE = "ui.git.tag.no_remote";
    /** tag 已不存在。 */
    public static final String UI_GIT_TAG_NOT_FOUND = "ui.git.tag.not_found";
    /** tag 名称非法。 */
    public static final String UI_GIT_TAG_INVALID = "ui.git.tag.invalid";
    /** tag 目标不可用。 */
    public static final String UI_GIT_TAG_TARGET_INVALID = "ui.git.tag.target_invalid";
    /** 远端不存在。 */
    public static final String UI_GIT_TAG_REMOTE_INVALID = "ui.git.tag.remote_invalid";
    /** tag 附注信息含非法字符。 */
    public static final String UI_GIT_TAG_MESSAGE_INVALID = "ui.git.tag.message_invalid";
    /** 状态栏任务：保存 stash 中。 */
    public static final String UI_STATUS_TASK_STASHING = "ui.status.task.stashing";
    /** 状态栏任务：应用 stash 中。 */
    public static final String UI_STATUS_TASK_APPLYING_STASH = "ui.status.task.applying_stash";
    /** 状态栏任务：弹出 stash 中。 */
    public static final String UI_STATUS_TASK_POPPING_STASH = "ui.status.task.popping_stash";
    /** 状态栏任务：丢弃 stash 中。 */
    public static final String UI_STATUS_TASK_DROPPING_STASH = "ui.status.task.dropping_stash";
    /** 状态栏任务：创建 tag 中。 */
    public static final String UI_STATUS_TASK_CREATING_TAG = "ui.status.task.creating_tag";
    /** 状态栏任务：删除 tag 中。 */
    public static final String UI_STATUS_TASK_DELETING_TAG = "ui.status.task.deleting_tag";
    /** 状态栏任务：推送 tag 中。 */
    public static final String UI_STATUS_TASK_PUSHING_TAG = "ui.status.task.pushing_tag";
    /** 状态栏任务：删除远端 tag 中。 */
    public static final String UI_STATUS_TASK_DELETING_REMOTE_TAG = "ui.status.task.deleting_remote_tag";
    /** 状态栏任务：暂存中。 */
    public static final String UI_STATUS_TASK_STAGING = "ui.status.task.staging";
    /** 状态栏任务：更新暂存区中。 */
    public static final String UI_STATUS_TASK_UNSTAGING = "ui.status.task.unstaging";
    /** 状态栏任务：修改最近提交中。 */
    public static final String UI_STATUS_TASK_AMENDING = "ui.status.task.amending";
    /** 状态栏任务：撤销最近提交中。 */
    public static final String UI_STATUS_TASK_UNDOING_COMMIT = "ui.status.task.undoing_commit";

    // ---- 应用内通知 ----
    /** 通知：回合完成标题。 */
    public static final String UI_NOTICE_TURN_COMPLETED_TITLE = "ui.notice.turn_completed.title";
    /** 通知：回合完成正文（{0}＝Agent 名）。 */
    public static final String UI_NOTICE_TURN_COMPLETED_BODY = "ui.notice.turn_completed.body";
    /** 通知：等待审批标题。 */
    public static final String UI_NOTICE_WAITING_APPROVAL_TITLE = "ui.notice.waiting_approval.title";
    /** 通知：等待审批正文（{0}＝工具名）。 */
    public static final String UI_NOTICE_WAITING_APPROVAL_BODY = "ui.notice.waiting_approval.body";
    /** 通知：等待提问标题。 */
    public static final String UI_NOTICE_WAITING_QUESTION_TITLE = "ui.notice.waiting_question.title";
    /** 通知：等待提问正文（{0}＝工具名）。 */
    public static final String UI_NOTICE_WAITING_QUESTION_BODY = "ui.notice.waiting_question.body";
    /** 通知：回合失败标题。 */
    public static final String UI_NOTICE_FAILED_TITLE = "ui.notice.failed.title";
    /** 通知：Git 操作标题。 */
    public static final String UI_NOTICE_GIT_TITLE = "ui.notice.git.title";
    /** 通知收纳标题。 */
    public static final String UI_NOTICE_HISTORY_TITLE = "ui.notice.history.title";
    /** 通知收纳空态。 */
    public static final String UI_NOTICE_HISTORY_EMPTY = "ui.notice.history.empty";
    /** 通知收纳：清空历史。 */
    public static final String UI_NOTICE_HISTORY_CLEAR = "ui.notice.history.clear";

    // ---- 设置页补充 ----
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

    /** Git 头部更多菜单按钮。 */
    public static final String UI_GIT_MORE = "ui.git.more";
    public static final String UI_GIT_MORE_FETCH = "ui.git.more.fetch";
    public static final String UI_GIT_MORE_PULL = "ui.git.more.pull";
    public static final String UI_GIT_MORE_PUSH = "ui.git.more.push";
    public static final String UI_GIT_MORE_FORCE_PUSH = "ui.git.more.force_push";
    public static final String UI_GIT_MORE_UPSTREAM = "ui.git.more.upstream";
    public static final String UI_GIT_MORE_REMOTES = "ui.git.more.remotes";
    public static final String UI_GIT_REMOTE_NOT_FOUND = "ui.git.remote.not_found";
    public static final String UI_GIT_REMOTE_SYNC_FAILED = "ui.git.remote.sync_failed";
    public static final String UI_GIT_REMOTE_UPDATE_FAILED = "ui.git.remote.update_failed";
    public static final String UI_GIT_REMOTE_RENAME_FAILED = "ui.git.remote.rename_failed";
    public static final String UI_GIT_REMOTE_REMOVE_FAILED = "ui.git.remote.remove_failed";
    public static final String UI_GIT_REMOTE_REMOVE_TITLE = "ui.git.remote.remove_title";
    public static final String UI_GIT_REMOTE_REMOVE_BODY = "ui.git.remote.remove_body";
    public static final String UI_GIT_REMOTE_REMOVE_ACTION = "ui.git.remote.remove_action";
    public static final String UI_GIT_REMOTE_NO_REMOTE = "ui.git.remote.no_remote";
    public static final String UI_GIT_REMOTE_MANAGE_TITLE = "ui.git.remote.manage_title";
    public static final String UI_GIT_REMOTE_MANAGE_SUBTITLE = "ui.git.remote.manage_subtitle";
    public static final String UI_GIT_REMOTE_MANAGE_EMPTY = "ui.git.remote.manage_empty";
    public static final String UI_GIT_REMOTE_MANAGE_ADD = "ui.git.remote.manage_add";
    public static final String UI_GIT_REMOTE_ADDED = "ui.git.remote.added";
    public static final String UI_GIT_REMOTE_UPDATED = "ui.git.remote.updated";
    public static final String UI_GIT_REMOTE_RENAMED = "ui.git.remote.renamed";
    public static final String UI_GIT_REMOTE_REMOVED = "ui.git.remote.removed";
    public static final String UI_GIT_REMOTE_MANAGE_EDIT = "ui.git.remote.manage_edit";
    public static final String UI_GIT_REMOTE_MANAGE_RENAME = "ui.git.remote.manage_rename";
    public static final String UI_GIT_REMOTE_MANAGE_REMOVE = "ui.git.remote.manage_remove";
    public static final String UI_GIT_REMOTE_CLOSE = "ui.git.remote.close";
    public static final String UI_GIT_REMOTE_ADD_TITLE = "ui.git.remote.add_title";
    public static final String UI_GIT_REMOTE_ADD_SUBTITLE = "ui.git.remote.add_subtitle";
    public static final String UI_GIT_REMOTE_NAME_LABEL = "ui.git.remote.name_label";
    public static final String UI_GIT_REMOTE_URL_LABEL = "ui.git.remote.url_label";
    public static final String UI_GIT_REMOTE_ADD_ACTION = "ui.git.remote.add_action";
    public static final String UI_GIT_REMOTE_EDIT_TITLE = "ui.git.remote.edit_title";
    public static final String UI_GIT_REMOTE_EDIT_SUBTITLE = "ui.git.remote.edit_subtitle";
    public static final String UI_GIT_REMOTE_EDIT_ACTION = "ui.git.remote.edit_action";
    public static final String UI_GIT_REMOTE_RENAME_TITLE = "ui.git.remote.rename_title";
    public static final String UI_GIT_REMOTE_RENAME_SUBTITLE = "ui.git.remote.rename_subtitle";
    public static final String UI_GIT_REMOTE_RENAME_ACTION = "ui.git.remote.rename_action";
    public static final String UI_GIT_REMOTE_BRANCH_LABEL = "ui.git.remote.branch_label";
    public static final String UI_GIT_REMOTE_FETCH_TITLE = "ui.git.remote.fetch_title";
    public static final String UI_GIT_REMOTE_FETCH_SUBTITLE = "ui.git.remote.fetch_subtitle";
    public static final String UI_GIT_REMOTE_FETCH_ACTION = "ui.git.remote.fetch_action";
    public static final String UI_GIT_REMOTE_PULL_TITLE = "ui.git.remote.pull_title";
    public static final String UI_GIT_REMOTE_PULL_SUBTITLE = "ui.git.remote.pull_subtitle";
    public static final String UI_GIT_REMOTE_PULL_ACTION = "ui.git.remote.pull_action";
    public static final String UI_GIT_REMOTE_PUSH_TITLE = "ui.git.remote.push_title";
    public static final String UI_GIT_REMOTE_PUSH_SUBTITLE = "ui.git.remote.push_subtitle";
    public static final String UI_GIT_REMOTE_PUSH_ACTION = "ui.git.remote.push_action";
    public static final String UI_GIT_REMOTE_SET_UPSTREAM_CHECKBOX = "ui.git.remote.set_upstream_checkbox";
    public static final String UI_GIT_REMOTE_FORCE_TITLE = "ui.git.remote.force_title";
    public static final String UI_GIT_REMOTE_FORCE_SUBTITLE = "ui.git.remote.force_subtitle";
    public static final String UI_GIT_REMOTE_FORCE_ACTION = "ui.git.remote.force_action";
    public static final String UI_GIT_REMOTE_UPSTREAM_TITLE = "ui.git.remote.upstream_title";
    public static final String UI_GIT_REMOTE_UPSTREAM_SUBTITLE = "ui.git.remote.upstream_subtitle";
    public static final String UI_GIT_REMOTE_UPSTREAM_ACTION = "ui.git.remote.upstream_action";
    public static final String UI_GIT_REMOTE_FETCHED = "ui.git.remote.fetched";
    public static final String UI_GIT_REMOTE_PULLED = "ui.git.remote.pulled";
    public static final String UI_GIT_REMOTE_PUSHED = "ui.git.remote.pushed";
    public static final String UI_GIT_REMOTE_FORCE_PUSHED = "ui.git.remote.force_pushed";
    public static final String UI_GIT_REMOTE_UPSTREAM_SET = "ui.git.remote.upstream_set";
    public static final String UI_GIT_UPSTREAM_FAILED = "ui.git.upstream.failed";
    public static final String UI_GIT_UPSTREAM_REMOTE_BRANCH_MISSING =
        "ui.git.upstream.remote_branch_missing";
    public static final String UI_GIT_IDENTITY_NO_REPO = "ui.git.identity.no_repo";
    public static final String UI_GIT_BRANCH_INVALID = "ui.git.branch.invalid";
    public static final String UI_GIT_IDENTITY_INVALID = "ui.git.identity.invalid";
    public static final String UI_GIT_IDENTITY_SAVE_FAILED = "ui.git.identity.save_failed";
    public static final String UI_SETTINGS_GIT_SECTION_IDENTITY = "ui.settings.git.section_identity";
    public static final String UI_SETTINGS_GIT_IDENTITY_EFFECTIVE = "ui.settings.git.identity_effective";
    public static final String UI_SETTINGS_GIT_IDENTITY_NOT_CONFIGURED =
        "ui.settings.git.identity_not_configured";
    public static final String UI_SETTINGS_GIT_IDENTITY_GLOBAL_NAME =
        "ui.settings.git.identity_global_name";
    public static final String UI_SETTINGS_GIT_IDENTITY_GLOBAL_EMAIL =
        "ui.settings.git.identity_global_email";
    public static final String UI_SETTINGS_GIT_IDENTITY_LOCAL_NAME =
        "ui.settings.git.identity_local_name";
    public static final String UI_SETTINGS_GIT_IDENTITY_LOCAL_EMAIL =
        "ui.settings.git.identity_local_email";
    public static final String UI_SETTINGS_GIT_IDENTITY_LOCAL_UNAVAILABLE =
        "ui.settings.git.identity_local_unavailable";
    public static final String UI_STATUS_TASK_FETCHING_REMOTE =
        "ui.status.task.fetching_remote";
    public static final String UI_STATUS_TASK_PULLING_REMOTE = "ui.status.task.pulling_remote";
    public static final String UI_STATUS_TASK_PUSHING_REMOTE = "ui.status.task.pushing_remote";
    public static final String UI_STATUS_TASK_UPDATING_REMOTE = "ui.status.task.updating_remote";

    public static final String UI_GIT_GRAPH_CHERRY_PICK = "ui.git.graph.cherry_pick";
    public static final String UI_GIT_GRAPH_CHERRY_PICK_MANY = "ui.git.graph.cherry_pick_many";
    public static final String UI_GIT_GRAPH_REVERT = "ui.git.graph.revert";
    public static final String UI_GIT_GRAPH_RESET = "ui.git.graph.reset";
    public static final String UI_GIT_CHERRY_PICK_TITLE = "ui.git.cherry_pick.title";
    public static final String UI_GIT_CHERRY_PICK_SUBTITLE = "ui.git.cherry_pick.subtitle";
    public static final String UI_GIT_CHERRY_PICK_ACTION = "ui.git.cherry_pick.action";
    public static final String UI_GIT_CHERRY_PICK_OK = "ui.git.cherry_pick.ok";
    public static final String UI_GIT_CHERRY_PICK_FAILED = "ui.git.cherry_pick.failed";
    public static final String UI_GIT_CHERRY_PICK_INVALID = "ui.git.cherry_pick.invalid";
    public static final String UI_GIT_CHERRY_PICK_CONFLICT = "ui.git.cherry_pick.conflict";
    public static final String UI_GIT_REVERT_TITLE = "ui.git.revert.title";
    public static final String UI_GIT_REVERT_SUBTITLE = "ui.git.revert.subtitle";
    public static final String UI_GIT_REVERT_ACTION = "ui.git.revert.action";
    public static final String UI_GIT_REVERT_OK = "ui.git.revert.ok";
    public static final String UI_GIT_REVERT_FAILED = "ui.git.revert.failed";
    public static final String UI_GIT_REVERT_INVALID = "ui.git.revert.invalid";
    public static final String UI_GIT_REVERT_CONFLICT = "ui.git.revert.conflict";
    public static final String UI_GIT_RESET_TITLE = "ui.git.reset.title";
    public static final String UI_GIT_RESET_SUBTITLE = "ui.git.reset.subtitle";
    public static final String UI_GIT_RESET_MODE_LABEL = "ui.git.reset.mode_label";
    public static final String UI_GIT_RESET_MODE_SOFT = "ui.git.reset.mode_soft";
    public static final String UI_GIT_RESET_MODE_MIXED = "ui.git.reset.mode_mixed";
    public static final String UI_GIT_RESET_MODE_HARD = "ui.git.reset.mode_hard";
    public static final String UI_GIT_RESET_DESC_SOFT = "ui.git.reset.desc_soft";
    public static final String UI_GIT_RESET_DESC_MIXED = "ui.git.reset.desc_mixed";
    public static final String UI_GIT_RESET_DESC_HARD = "ui.git.reset.desc_hard";
    public static final String UI_GIT_RESET_HARD_RISK = "ui.git.reset.hard_risk";
    public static final String UI_GIT_RESET_HARD_RISK_CLEAN = "ui.git.reset.hard_risk_clean";
    public static final String UI_GIT_RESET_ACTION = "ui.git.reset.action";
    public static final String UI_GIT_RESET_OK = "ui.git.reset.ok";
    public static final String UI_GIT_RESET_FAILED = "ui.git.reset.failed";
    public static final String UI_GIT_RESET_INVALID = "ui.git.reset.invalid";
    public static final String UI_GIT_RESET_INVALID_MODE = "ui.git.reset.invalid_mode";
    public static final String UI_GIT_OPERATION_DIRTY = "ui.git.operation.dirty";
    public static final String UI_GIT_OPERATION_IN_PROGRESS = "ui.git.operation.in_progress";
    public static final String UI_GIT_CONTINUE_OPERATION_FAILED =
        "ui.git.continue_operation.failed";
    public static final String UI_GIT_CONTINUE_OPERATION_UNMERGED =
        "ui.git.continue_operation.unmerged";
    public static final String UI_GIT_SKIP_OPERATION = "ui.git.skip_operation";
    public static final String UI_GIT_SKIP_OPERATION_UNSUPPORTED =
        "ui.git.skip_operation.unsupported";
    public static final String UI_GIT_SKIP_OPERATION_UNMERGED = "ui.git.skip_operation.unmerged";
    public static final String UI_GIT_SKIP_OPERATION_FAILED = "ui.git.skip_operation.failed";
    public static final String UI_GIT_SKIP_OPERATION_OK = "ui.git.skip_operation.ok";
    public static final String UI_GIT_OPERATION_BANNER_READY = "ui.git.operation.banner_ready";
    public static final String UI_GIT_CHERRY_PICK_BANNER_TITLE =
        "ui.git.cherry_pick.banner_title";
    public static final String UI_GIT_REVERT_BANNER_TITLE = "ui.git.revert.banner_title";
    public static final String UI_GIT_CONTINUE_CHERRY_PICK = "ui.git.continue_cherry_pick";
    public static final String UI_GIT_CONTINUE_REVERT = "ui.git.continue_revert";
    public static final String UI_GIT_CONTINUE_REVERT_OK = "ui.git.continue_revert.ok";
    public static final String UI_GIT_CONTINUE_CHERRY_PICK_OK =
        "ui.git.continue_cherry_pick.ok";
    public static final String UI_GIT_ABORT_CHERRY_PICK = "ui.git.abort_cherry_pick";
    public static final String UI_GIT_ABORT_REVERT = "ui.git.abort_revert";
    public static final String UI_GIT_ABORT_CHERRY_PICK_OK = "ui.git.abort_cherry_pick.ok";
    public static final String UI_GIT_ABORT_REVERT_OK = "ui.git.abort_revert.ok";
    public static final String UI_GIT_ABORT_CHERRY_PICK_TITLE =
        "ui.git.abort_cherry_pick.title";
    public static final String UI_GIT_ABORT_REVERT_TITLE = "ui.git.abort_revert.title";
    public static final String UI_GIT_ABORT_OPERATION_SUBTITLE =
        "ui.git.abort_operation.subtitle";
    public static final String UI_GIT_CONFLICT_OPERATION_CHERRY_PICK =
        "ui.git.conflict_operation.cherry_pick";
    public static final String UI_GIT_CONFLICT_OPERATION_REVERT =
        "ui.git.conflict_operation.revert";
    public static final String UI_STATUS_TASK_CHERRY_PICKING =
        "ui.status.task.cherry_picking";
    public static final String UI_STATUS_TASK_REVERTING = "ui.status.task.reverting";
    public static final String UI_STATUS_TASK_RESETTING = "ui.status.task.resetting";

    // M5：Rebase / 分支比较 / 提交操作 / 忽略规则
    public static final String UI_GIT_REBASE_TITLE = "ui.git.rebase.title";
    public static final String UI_GIT_REBASE_SUBTITLE = "ui.git.rebase.subtitle";
    public static final String UI_GIT_REBASE_ACTION = "ui.git.rebase.action";
    public static final String UI_GIT_REBASE_BANNER_TITLE = "ui.git.rebase.banner_title";
    public static final String UI_GIT_REBASE_CONFLICT = "ui.git.rebase.conflict";
    public static final String UI_GIT_REBASE_FAILED = "ui.git.rebase.failed";
    public static final String UI_GIT_REBASE_INVALID = "ui.git.rebase.invalid";
    public static final String UI_GIT_REBASE_NOT_BRANCH = "ui.git.rebase.not_branch";
    public static final String UI_GIT_REBASE_OK = "ui.git.rebase.ok";
    public static final String UI_GIT_CONTINUE_REBASE = "ui.git.continue_rebase";
    public static final String UI_GIT_CONTINUE_REBASE_OK = "ui.git.continue_rebase.ok";
    public static final String UI_GIT_ABORT_REBASE = "ui.git.abort_rebase";
    public static final String UI_GIT_ABORT_REBASE_OK = "ui.git.abort_rebase.ok";
    public static final String UI_GIT_ABORT_REBASE_TITLE = "ui.git.abort_rebase.title";
    public static final String UI_GIT_CONFLICT_OPERATION_REBASE =
        "ui.git.conflict_operation.rebase";
    public static final String UI_STATUS_TASK_REBASING = "ui.status.task.rebasing";
    public static final String UI_GIT_BRANCH_MENU_COMPARE = "ui.git.branch.menu_compare";
    public static final String UI_GIT_COMPARE_TITLE = "ui.git.compare.title";
    public static final String UI_GIT_COMPARE_SUBTITLE = "ui.git.compare.subtitle";
    public static final String UI_GIT_COMPARE_SUMMARY = "ui.git.compare.summary";
    public static final String UI_GIT_COMPARE_AHEAD = "ui.git.compare.ahead";
    public static final String UI_GIT_COMPARE_BEHIND = "ui.git.compare.behind";
    public static final String UI_GIT_COMPARE_FILES = "ui.git.compare.files";
    public static final String UI_GIT_COMPARE_EMPTY = "ui.git.compare.empty";
    public static final String UI_GIT_COMPARE_FAILED = "ui.git.compare.failed";
    /** 并排分支比较页签标题。 */
    public static final String UI_GIT_COMPARE_TAB = "ui.git.compare.tab";
    /** 并排分支比较加载单个文件 diff 中的提示。 */
    public static final String UI_GIT_COMPARE_LOADING = "ui.git.compare.loading";
    /** 分支比较顶部工具条：交换基准与目标分支。 */
    public static final String UI_GIT_COMPARE_SWAP = "ui.git.compare.swap";
    /** 分支比较顶部摘要：领先目标分支的提交数徽章。 */
    public static final String UI_GIT_COMPARE_AHEAD_BADGE = "ui.git.compare.ahead_badge";
    /** 分支比较顶部摘要：落后目标分支的提交数徽章。 */
    public static final String UI_GIT_COMPARE_BEHIND_BADGE = "ui.git.compare.behind_badge";
    /** 分支比较顶部工具条：刷新比较结果。 */
    public static final String UI_GIT_COMPARE_REFRESH = "ui.git.compare.refresh";
    /** 差异导航：上一处。 */
    public static final String UI_GIT_COMPARE_PREV_CHANGE = "ui.git.compare.prev_change";
    /** 差异导航：下一处。 */
    public static final String UI_GIT_COMPARE_NEXT_CHANGE = "ui.git.compare.next_change";
    /** 差异导航：变更块总数。 */
    public static final String UI_GIT_COMPARE_CHANGE_COUNT = "ui.git.compare.change_count";
    /** 差异导航：当前位置 / 总数。 */
    public static final String UI_GIT_COMPARE_CHANGE_POSITION = "ui.git.compare.change_position";
    /** 提交行：复制短 hash。 */
    public static final String UI_GIT_COMPARE_COPY_HASH = "ui.git.compare.copy_hash";
    /** 提交行：打开提交详情。 */
    public static final String UI_GIT_COMPARE_OPEN_COMMIT = "ui.git.compare.open_commit";
    /** 提交详情页签标题。 */
    public static final String UI_GIT_COMPARE_COMMIT_TAB = "ui.git.compare.commit_tab";
    /** 并排视图模式。 */
    public static final String UI_GIT_COMPARE_VIEW_SPLIT = "ui.git.compare.view_split";
    /** 统一视图模式。 */
    public static final String UI_GIT_COMPARE_VIEW_UNIFIED = "ui.git.compare.view_unified";
    /** 忽略空白差异开关。 */
    public static final String UI_GIT_COMPARE_IGNORE_WS = "ui.git.compare.ignore_ws";
    /** 忽略空白差异提示。 */
    public static final String UI_GIT_COMPARE_IGNORE_WS_TIP = "ui.git.compare.ignore_ws_tip";
    /** 展开更多上下文行开关。 */
    public static final String UI_GIT_COMPARE_MORE_CONTEXT = "ui.git.compare.more_context";
    /** 展开更多上下文行提示。 */
    public static final String UI_GIT_COMPARE_MORE_CONTEXT_TIP = "ui.git.compare.more_context_tip";
    /** diff 内搜索占位文案。 */
    public static final String UI_GIT_COMPARE_SEARCH_PROMPT = "ui.git.compare.search_prompt";
    /** diff 内搜索无结果。 */
    public static final String UI_GIT_COMPARE_SEARCH_EMPTY = "ui.git.compare.search_empty";
    /** 复制文件路径。 */
    public static final String UI_GIT_COMPARE_COPY_PATH = "ui.git.compare.copy_path";
    /** 打开基准版本文件。 */
    public static final String UI_GIT_COMPARE_OPEN_BASE_VERSION = "ui.git.compare.open_base_version";
    /** 打开目标版本文件。 */
    public static final String UI_GIT_COMPARE_OPEN_TARGET_VERSION = "ui.git.compare.open_target_version";
    /** 打开本地工作区版本文件。 */
    public static final String UI_GIT_COMPARE_OPEN_WORKTREE_VERSION =
        "ui.git.compare.open_worktree_version";
    /** 比较本地工作区与指定 ref。 */
    public static final String UI_GIT_COMPARE_COMPARE_WORKTREE = "ui.git.compare.compare_worktree";
    /** 选择基准 ref 提示。 */
    public static final String UI_GIT_COMPARE_PICK_BASE = "ui.git.compare.pick_base";
    /** 选择目标 ref 提示。 */
    public static final String UI_GIT_COMPARE_PICK_TARGET = "ui.git.compare.pick_target";
    /** ref 搜索占位文案。 */
    public static final String UI_GIT_COMPARE_REF_SEARCH = "ui.git.compare.ref_search";
    /** ref 列表为空。 */
    public static final String UI_GIT_COMPARE_REF_EMPTY = "ui.git.compare.ref_empty";
    /** ref 列表加载中。 */
    public static final String UI_GIT_COMPARE_REF_LOADING = "ui.git.compare.ref_loading";
    /** ref 分组：分支。 */
    public static final String UI_GIT_COMPARE_REF_BRANCHES = "ui.git.compare.ref_branches";
    /** ref 分组：标签。 */
    public static final String UI_GIT_COMPARE_REF_TAGS = "ui.git.compare.ref_tags";
    /** ref 分组：提交。 */
    public static final String UI_GIT_COMPARE_REF_COMMITS = "ui.git.compare.ref_commits";
    /** ref 版本文件页签标题。 */
    public static final String UI_GIT_COMPARE_REF_FILE_TAB = "ui.git.compare.ref_file_tab";
    /** ref 与本地工作区 diff 页签标题。 */
    public static final String UI_GIT_COMPARE_REF_DIFF_TAB = "ui.git.compare.ref_diff_tab";
    public static final String UI_GIT_GRAPH_CREATE_BRANCH = "ui.git.graph.create_branch";
    public static final String UI_GIT_GRAPH_COPY_SHORT_HASH = "ui.git.graph.copy_short_hash";
    public static final String UI_GIT_GRAPH_CHECKOUT = "ui.git.graph.checkout";
    public static final String UI_GIT_CREATE_FAILED = "ui.git.create.failed";
    public static final String UI_GIT_BRANCH_CREATE_HERE_TITLE =
        "ui.git.branch.create_here_title";
    public static final String UI_GIT_BRANCH_CREATE_HERE_SUBTITLE =
        "ui.git.branch.create_here_subtitle";
    public static final String UI_GIT_BRANCH_CREATE_HERE_OK = "ui.git.branch.create_here_ok";
    public static final String UI_GIT_CHECKOUT_COMMIT_TITLE = "ui.git.checkout_commit.title";
    public static final String UI_GIT_CHECKOUT_COMMIT_SUBTITLE =
        "ui.git.checkout_commit.subtitle";
    public static final String UI_GIT_CHECKOUT_COMMIT_NOTE = "ui.git.checkout_commit.note";
    public static final String UI_GIT_CHECKOUT_COMMIT_ACTION =
        "ui.git.checkout_commit.action";
    public static final String UI_GIT_CHECKOUT_COMMIT_OK = "ui.git.checkout_commit.ok";
    public static final String UI_GIT_IGNORE_ADD = "ui.git.ignore.add";

    public static final String UI_GIT_IGNORE_SAVED = "ui.git.ignore.saved";
    public static final String UI_GIT_IGNORE_INVALID = "ui.git.ignore.invalid";
    public static final String UI_GIT_IGNORE_FAILED = "ui.git.ignore.failed";
    public static final String UI_GIT_DETACHED_HEAD = "ui.git.detached_head";

    // M6：提交图搜索 / Reflog / 片段级操作
    public static final String UI_GIT_GRAPH_SEARCH_PROMPT = "ui.git.graph.search_prompt";
    public static final String UI_GIT_GRAPH_PATH_PROMPT = "ui.git.graph.path_prompt";
    public static final String UI_GIT_GRAPH_FILTER_CLEAR = "ui.git.graph.filter_clear";
    /** 提交图头部筛选入口按钮提示。 */
    public static final String UI_GIT_GRAPH_FILTER_TOOL = "ui.git.graph.filter_tool";
    public static final String UI_GIT_GRAPH_FILTER_EMPTY = "ui.git.graph.filter_empty";
    public static final String UI_GIT_MORE_REFLOG = "ui.git.more.reflog";
    public static final String UI_GIT_REFLOG_TITLE = "ui.git.reflog.title";
    public static final String UI_GIT_REFLOG_SUBTITLE = "ui.git.reflog.subtitle";
    public static final String UI_GIT_REFLOG_EMPTY = "ui.git.reflog.empty";
    public static final String UI_GIT_REFLOG_RESTORE = "ui.git.reflog.restore";
    public static final String UI_GIT_REFLOG_CREATE_BRANCH = "ui.git.reflog.create_branch";
    public static final String UI_GIT_HUNK_STAGE = "ui.git.hunk.stage";
    public static final String UI_GIT_HUNK_UNSTAGE = "ui.git.hunk.unstage";
    public static final String UI_GIT_HUNK_DISCARD = "ui.git.hunk.discard";
    public static final String UI_GIT_HUNK_DISCARD_TITLE = "ui.git.hunk.discard_title";
    public static final String UI_GIT_HUNK_DISCARD_SUBTITLE = "ui.git.hunk.discard_subtitle";
    public static final String UI_GIT_HUNK_DISCARD_ACTION = "ui.git.hunk.discard_action";
    public static final String UI_GIT_HUNK_OK = "ui.git.hunk.ok";
    public static final String UI_GIT_HUNK_FAILED = "ui.git.hunk.failed";
    public static final String UI_GIT_HUNK_INVALID = "ui.git.hunk.invalid";

    /** 工具类禁止实例化。 */
    private I18nKeys() {
    }
}
