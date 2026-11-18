package com.fablecode.runtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.acp.AcpClient;
import com.fablecode.acp.AcpInitializeResult;
import com.fablecode.acp.AcpPermissionDecision;
import com.fablecode.acp.AcpPermissionHandler;
import com.fablecode.acp.AcpPermissionOption;
import com.fablecode.acp.AcpPermissionRequest;
import com.fablecode.acp.AcpPromptResult;
import com.fablecode.acp.AcpSession;
import com.fablecode.acp.AcpSessionUpdate;
import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AcpConfigException;
import com.fablecode.agent.AcpConfigRepository;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogConfig;
import com.fablecode.logging.LogSystem;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Optional;

/**
 * 不依赖 GUI 的命令行 ACP 原型。
 *
 * <p>用于 M1 验收与故障诊断：从 {@code <appRoot>/acp/acp.json} 加载 Agent（缺失时为空），
 * 启动 ACP 子进程，发送一条提示词并打印流式更新。权限请求在控制台按编号选择，默认拒绝，
 * 绝不自动允许工具执行。</p>
 */
public final class FableCodeCli {

    /** 正常退出码。 */
    private static final int EXIT_OK = 0;

    /** 运行时失败退出码。 */
    private static final int EXIT_RUNTIME = 1;

    /** 参数错误退出码。 */
    private static final int EXIT_USAGE = 2;

    /** 帮助选项。 */
    private static final String OPTION_HELP = "--help";

    /** 帮助选项短名。 */
    private static final String OPTION_HELP_SHORT = "-h";

    /** 工作目录选项。 */
    private static final String OPTION_CWD = "--cwd";

    /** Agent id 选项。 */
    private static final String OPTION_AGENT = "--agent";

    /** 提示词选项。 */
    private static final String OPTION_PROMPT = "--prompt";

    /** 日志排空等待时间（毫秒）。 */
    private static final long LOG_DRAIN_TIMEOUT_MS = 3_000L;

    /** 标准输入。 */
    private final BufferedReader input;

    /** 标准输出。 */
    private final PrintStream output;

    /** 标准错误。 */
    private final PrintStream error;

    /** 输出锁：流式文本、工具状态与权限提示不交错。 */
    private final Object outputLock = new Object();

    /** 当前是否停在未换行的文本行尾。 */
    private boolean lineOpen;

    /**
     * 创建使用系统标准流的实例。
     */
    public FableCodeCli() {
        this(new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)),
                System.out, System.err);
    }

    /**
     * 创建可注入流的实例，便于测试。
     *
     * @param input  输入
     * @param output 输出
     * @param error  错误输出
     */
    FableCodeCli(BufferedReader input, PrintStream output, PrintStream error) {
        this.input = input;
        this.output = output;
        this.error = error;
    }

    /**
     * 命令行入口。
     *
     * @param args 参数
     */
    public static void main(String[] args) {
        System.exit(new FableCodeCli().run(args));
    }

    /**
     * 执行一次命令行会话。
     *
     * @param args 参数
     * @return 退出码
     */
    int run(String[] args) {
        CliOptions options;
        try {
            options = parse(args);
        } catch (IllegalArgumentException e) {
            error.println(e.getMessage());
            output.println(I18n.get(I18nKeys.CLI_USAGE));
            return EXIT_USAGE;
        }
        if (options.help()) {
            output.println(I18n.get(I18nKeys.CLI_USAGE));
            return EXIT_OK;
        }

        AppPaths.ensureAppRoot();
        LogSystem.initialize(LogConfig.defaults(AppPaths.logsDirectory()));
        try {
            AppLog.info(LogChannel.APP, "cli_started cwd={0} appRoot={1}",
                    options.cwd(), AppPaths.appRoot());
            return execute(options);
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.APP, "cli_failed", e);
            error.println(I18n.get(I18nKeys.CLI_ERROR_UNEXPECTED, e.getMessage()));
            return EXIT_RUNTIME;
        } finally {
            LogSystem.awaitIdle(LOG_DRAIN_TIMEOUT_MS);
            LogSystem.shutdown();
        }
    }

    /**
     * 加载配置、启动 Agent 并完成一次提示词往返。
     *
     * @param options 命令行选项
     * @return 退出码
     */
    private int execute(CliOptions options) {
        AcpConfig config;
        try {
            config = new AcpConfigRepository(new ObjectMapper()).loadFromAppRoot(AppPaths.appRoot());
        } catch (AcpConfigException e) {
            AppLog.error(LogChannel.APP, "cli_config_failed", e);
            error.println(I18n.get(I18nKeys.CLI_ERROR_CONFIG));
            return EXIT_RUNTIME;
        }

        AgentProfile agent;
        if (options.agentId() == null) {
            agent = config.selectAgent().orElse(null);
        } else {
            Optional<AgentProfile> selected = config.findAgent(options.agentId())
                    .filter(AgentProfile::isEnabled);
            if (selected.isEmpty()) {
                error.println(I18n.get(I18nKeys.CLI_ERROR_AGENT_NOT_FOUND, options.agentId()));
                return EXIT_USAGE;
            }
            agent = selected.get();
        }
        if (agent == null) {
            error.println(I18n.get(I18nKeys.CLI_ERROR_NO_AGENT));
            return EXIT_USAGE;
        }
        if (PlatformCommandResolver.findExecutable(agent.command()).isEmpty()) {
            error.println(I18n.get(I18nKeys.CLI_ERROR_COMMAND, agent.command()));
            return EXIT_RUNTIME;
        }

        String prompt;
        if (options.prompt() != null) {
            prompt = options.prompt();
        } else {
            output.print(I18n.get(I18nKeys.CLI_PROMPT_LABEL) + " ");
            output.flush();
            try {
                prompt = input.readLine();
            } catch (IOException e) {
                AppLog.error(LogChannel.APP, "cli_prompt_read_failed", e);
                error.println(I18n.get(I18nKeys.CLI_ERROR_IO));
                return EXIT_RUNTIME;
            }
        }
        if (prompt == null || prompt.isBlank()) {
            error.println(I18n.get(I18nKeys.CLI_PROMPT_EMPTY));
            return EXIT_USAGE;
        }

        writeLine(I18n.get(I18nKeys.CLI_STATUS_AGENT, agent.displayName(), agent.id()));
        writeLine(I18n.get(I18nKeys.CLI_STATUS_WORKING_DIR, options.cwd()));

        AcpClient client;
        try {
            client = AcpClient.launch(agent, options.cwd(), this::onUpdate, this::onPermission);
        } catch (IOException e) {
            AppLog.error(LogChannel.PROCESS, "cli_process_start_failed command={0}", e, agent.command());
            error.println(I18n.get(I18nKeys.ACP_ERROR_PROCESS_START));
            return EXIT_RUNTIME;
        }

        try (client) {
            writeLine(I18n.get(I18nKeys.ACP_STATUS_INITIALIZING));
            AcpInitializeResult initialize = client.initialize();
            writeLine(I18n.get(I18nKeys.ACP_STATUS_INITIALIZED, initialize.protocolVersion()));

            AcpSession session = client.newSession(options.cwd());
            writeLine(I18n.get(I18nKeys.ACP_STATUS_SESSION_CREATED, session.sessionId()));

            writeLine(I18n.get(I18nKeys.ACP_STATUS_PROMPT_SENT));
            AcpPromptResult result = client.prompt(session.sessionId(), prompt);
            writeLine(I18n.get(I18nKeys.ACP_STATUS_PROMPT_COMPLETED, result.stopReason()));
            return EXIT_OK;
        } catch (AcpRequestException e) {
            AppLog.error(LogChannel.ACP, "cli_acp_failed", e);
            error.println(I18n.get(I18nKeys.CLI_ERROR_ACP));
            return EXIT_RUNTIME;
        }
    }

    /**
     * 处理流式会话更新。
     *
     * @param update 更新
     */
    private void onUpdate(AcpSessionUpdate update) {
        if ("agent_message_chunk".equals(update.kind())) {
            String text = update.update().path("content").path("text").asText("");
            if (!text.isEmpty()) {
                writeChunk(text);
            }
            return;
        }
        if (update.kind().contains("tool_call")) {
            String title = update.update().path("title").asText("");
            String status = update.update().path("status").asText("");
            writeLine(I18n.get(I18nKeys.CLI_TOOL_STATUS,
                    title.isBlank() ? I18n.get(I18nKeys.CLI_TOOL_UNKNOWN) : title,
                    status));
        }
    }

    /**
     * 控制台权限审批：按编号选择，直接回车或非法输入按拒绝处理。
     *
     * @param request 权限请求
     * @return 决策
     */
    private AcpPermissionDecision onPermission(AcpPermissionRequest request) {
        String title = request.toolCall() == null
                ? ""
                : request.toolCall().path("title").asText("");
        String kind = request.toolCall() == null
                ? ""
                : request.toolCall().path("kind").asText("");
        synchronized (outputLock) {
            endLineLocked();
        }
        writeLine(I18n.get(I18nKeys.CLI_PERMISSION_HEADER,
                title.isBlank() ? I18n.get(I18nKeys.CLI_TOOL_UNKNOWN) : title, kind));
        for (int index = 0; index < request.options().size(); index++) {
            AcpPermissionOption option = request.options().get(index);
            writeLine(I18n.get(I18nKeys.CLI_PERMISSION_OPTION, index + 1, option.name()));
        }
        output.print(I18n.get(I18nKeys.CLI_PERMISSION_PROMPT) + " ");
        output.flush();

        String line;
        try {
            line = input.readLine();
        } catch (IOException e) {
            AppLog.warn(LogChannel.ACP, "cli_permission_read_failed");
            line = null;
        }
        if (line != null && !line.isBlank()) {
            try {
                int choice = Integer.parseInt(line.trim());
                if (choice >= 1 && choice <= request.options().size()) {
                    AcpPermissionOption option = request.options().get(choice - 1);
                    writeLine(I18n.get(I18nKeys.CLI_PERMISSION_DECISION, option.name()));
                    return AcpPermissionDecision.select(option.optionId());
                }
                writeLine(I18n.get(I18nKeys.CLI_PERMISSION_INVALID));
            } catch (NumberFormatException e) {
                writeLine(I18n.get(I18nKeys.CLI_PERMISSION_INVALID));
            }
        }
        AcpPermissionDecision decision = AcpPermissionHandler.denyAll().decide(request);
        writeLine(I18n.get(I18nKeys.CLI_PERMISSION_DECISION,
                decision.isCancelled()
                        ? I18n.get(I18nKeys.CLI_PERMISSION_CANCELLED)
                        : optionName(request, decision.optionId())));
        return decision;
    }

    /**
     * 按选项 ID 查找展示名。
     *
     * @param request  权限请求
     * @param optionId 选项 ID
     * @return 展示名；未找到时返回 ID
     */
    private static String optionName(AcpPermissionRequest request, String optionId) {
        return request.options().stream()
                .filter(option -> option.optionId().equals(optionId))
                .map(AcpPermissionOption::name)
                .findFirst()
                .orElse(optionId);
    }

    /**
     * 输出一行，必要时先结束未换行的流式文本。
     *
     * @param line 文本
     */
    private void writeLine(String line) {
        synchronized (outputLock) {
            endLineLocked();
            output.println(line);
            output.flush();
        }
    }

    /**
     * 输出流式文本片段。
     *
     * @param text 文本片段
     */
    private void writeChunk(String text) {
        synchronized (outputLock) {
            output.print(text);
            output.flush();
            lineOpen = true;
        }
    }

    /**
     * 在持锁状态下结束当前行。
     */
    private void endLineLocked() {
        if (lineOpen) {
            output.println();
            lineOpen = false;
        }
    }

    /**
     * 解析命令行参数。
     *
     * @param args 参数
     * @return 解析结果
     */
    private static CliOptions parse(String[] args) {
        Path cwd = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        String agentId = null;
        String prompt = null;
        boolean help = false;
        for (int index = 0; index < args.length; index++) {
            String argument = args[index];
            switch (argument) {
                case OPTION_HELP, OPTION_HELP_SHORT -> help = true;
                case OPTION_CWD -> cwd = Path.of(requireValue(args, ++index, OPTION_CWD))
                        .toAbsolutePath().normalize();
                case OPTION_AGENT -> agentId = requireValue(args, ++index, OPTION_AGENT);
                case OPTION_PROMPT -> prompt = requireValue(args, ++index, OPTION_PROMPT);
                default -> throw new IllegalArgumentException(
                        I18n.get(I18nKeys.CLI_ERROR_UNKNOWN_OPTION, argument));
            }
        }
        return new CliOptions(cwd, agentId, prompt, help);
    }

    /**
     * 读取选项值。
     *
     * @param args   参数数组
     * @param index  值下标
     * @param option 选项名
     * @return 值
     */
    private static String requireValue(String[] args, int index, String option) {
        if (index >= args.length || args[index].isBlank()) {
            throw new IllegalArgumentException(I18n.get(I18nKeys.CLI_ERROR_MISSING_VALUE, option));
        }
        return args[index];
    }

    /**
     * 命令行选项。
     *
     * @param cwd     工作目录
     * @param agentId Agent id；为空时使用默认
     * @param prompt  提示词；为空时从 stdin 读取
     * @param help    是否显示帮助
     */
    private record CliOptions(Path cwd, String agentId, String prompt, boolean help) {
    }
}
