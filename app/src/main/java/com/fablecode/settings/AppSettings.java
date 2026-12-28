package com.fablecode.settings;

import com.fablecode.logging.LogConfig;
import com.fablecode.logging.LogLevel;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * 用户偏好（{@code data/settings.json}，DESIGN.md §9.2）。
 *
 * <p>
 * 与 {@code acp/acp.json} 分开：这份文件只放本机偏好，更新程序时保留。
 * 所有字段都有默认值，文件缺失 / 损坏 / 未知字段都不影响启动。
 * </p>
 *
 * @param version     结构版本
 * @param activeAgent 上次使用的 Agent id；空串表示用配置里的默认 Agent
 * @param ui          界面偏好
 * @param logging     日志偏好
 * @param git         Git 状态刷新偏好
 * @param efforts     思考强度记忆（Agent + 模型 → 上次确认档位）
 * @param modes       权限模式记忆（Agent → 上次确认的模式 id）
 * @param commandRunner 命令行解释器路径；空串表示用平台默认（Windows 为 cmd.exe）
 */
public record AppSettings(int version, String activeAgent, Ui ui, Logging logging, Git git,
                          List<Effort> efforts, List<Mode> modes, String commandRunner, Console console) {

    /** 当前结构版本。 */
    public static final int CURRENT_VERSION = 1;

    /** 思考强度记忆上限；超出时丢弃最旧条目。 */
    public static final int MAX_EFFORTS = 64;

    /** 权限模式记忆上限；超出时丢弃最旧条目。 */
    public static final int MAX_MODES = 32;

    /**
     * 规范化字段，避免上层判空。
     */
    public AppSettings {
        version = version <= 0 ? CURRENT_VERSION : version;
        activeAgent = activeAgent == null ? "" : activeAgent;
        ui = ui == null ? Ui.defaults() : ui;
        logging = logging == null ? Logging.defaults() : logging;
        git = git == null ? Git.defaults() : git;
        efforts = normalizeEfforts(efforts);
        modes = normalizeModes(modes);
        commandRunner = commandRunner == null ? "" : commandRunner.trim();
        console = console == null ? Console.defaults() : console;
    }

    /**
     * 默认偏好。
     *
     * @return 默认值
     */
    public static AppSettings defaults() {
        return new AppSettings(CURRENT_VERSION, "", Ui.defaults(), Logging.defaults(), Git.defaults(),
                List.of(), List.of(), "", Console.defaults());
    }

    /**
     * 替换窗口几何。
     *
     * @param value 新值
     * @return 新偏好
     */
    public AppSettings withWindow(Window value) {
        return new AppSettings(version, activeAgent, ui.withWindow(value), logging, git, efforts, modes, commandRunner, console);
    }

    /**
     * 替换布局偏好。
     *
     * @param value 新值
     * @return 新偏好
     */
    public AppSettings withLayout(Layout value) {
        return new AppSettings(version, activeAgent, ui.withLayout(value), logging, git, efforts, modes, commandRunner, console);
    }

    /**
     * 替换最近工作区列表。
     *
     * @param value 绝对路径列表（去重、最多 5 个）
     * @return 新偏好
     */
    public AppSettings withRecentWorkspaces(List<String> value) {
        return new AppSettings(version, activeAgent, ui.withRecentWorkspaces(value), logging, git, efforts, modes, commandRunner, console);
    }

    /**
     * 替换日志偏好。
     *
     * @param value 新值
     * @return 新偏好
     */
    public AppSettings withLogging(Logging value) {
        return new AppSettings(version, activeAgent, ui, value, git, efforts, modes, commandRunner, console);
    }

    /**
     * 替换界面偏好。
     *
     * @param value 新值
     * @return 新偏好
     */
    public AppSettings withUi(Ui value) {
        return new AppSettings(version, activeAgent, value, logging, git, efforts, modes, commandRunner, console);
    }

    /**
     * 替换上次使用的 Agent。
     *
     * @param value Agent id
     * @return 新偏好
     */
    public AppSettings withActiveAgent(String value) {
        return new AppSettings(version, value, ui, logging, git, efforts, modes, commandRunner, console);
    }

    /** 替换 Git 刷新偏好。 */
    public AppSettings withGit(Git value) {
        return new AppSettings(version, activeAgent, ui, logging, value, efforts, modes, commandRunner, console);
    }

    /**
     * 替换命令行解释器路径。
     *
     * @param value 解释器可执行文件路径；空串表示用平台默认
     * @return 新偏好
     */
    public AppSettings withCommandRunner(String value) {
        return new AppSettings(version, activeAgent, ui, logging, git, efforts, modes, value == null ? "" : value.trim(), console);
    }

    /**
     * 替换内置控制台偏好。
     *
     * @param value 新值
     * @return 新偏好
     */
    public AppSettings withConsole(Console value) {
        return new AppSettings(version, activeAgent, ui, logging, git, efforts, modes, commandRunner,
                value == null ? Console.defaults() : value);
    }

    /**
     * 记录某个模型上次确认的思考强度；同一 Agent + 模型只保留最新一条。
     *
     * @param agent Agent 配置 id
     * @param model 模型 id
     * @param value 档位值
     * @return 新偏好；参数为空时返回自身
     */
    public AppSettings withEffort(String agent, String model, String value) {
        if (agent == null || agent.isBlank() || model == null || model.isBlank()
                || value == null || value.isBlank()) {
            return this;
        }
        List<Effort> next = new ArrayList<>();
        for (Effort effort : efforts) {
            if (!effort.agent().equals(agent) || !effort.model().equals(model)) {
                next.add(effort);
            }
        }
        next.add(new Effort(agent, model, value));
        return new AppSettings(version, activeAgent, ui, logging, git, next, modes, commandRunner, console);
    }

    /**
     * 读取某个模型上次确认的思考强度。
     *
     * @param agent Agent 配置 id
     * @param model 模型 id
     * @return 档位值；没有记忆时为空串
     */
    public String effortFor(String agent, String model) {
        if (agent == null || model == null) {
            return "";
        }
        for (Effort effort : efforts) {
            if (effort.agent().equals(agent) && effort.model().equals(model)) {
                return effort.value();
            }
        }
        return "";
    }

    /**
     * 记录某个 Agent 上次确认的权限模式；同一 Agent 只保留最新一条。
     *
     * @param agent Agent 配置 id
     * @param value 模式 id
     * @return 新偏好；参数为空时返回自身
     */
    public AppSettings withMode(String agent, String value) {
        if (agent == null || agent.isBlank() || value == null || value.isBlank()) {
            return this;
        }
        List<Mode> next = new ArrayList<>();
        for (Mode mode : modes) {
            if (!mode.agent().equals(agent)) {
                next.add(mode);
            }
        }
        next.add(new Mode(agent, value));
        return new AppSettings(version, activeAgent, ui, logging, git, efforts, next, commandRunner, console);
    }

    /**
     * 读取某个 Agent 上次确认的权限模式。
     *
     * @param agent Agent 配置 id
     * @return 模式 id；没有记忆时为空串
     */
    public String modeFor(String agent) {
        if (agent == null) {
            return "";
        }
        for (Mode mode : modes) {
            if (mode.agent().equals(agent)) {
                return mode.value();
            }
        }
        return "";
    }

    /** 去空、去重（同键保留最后一条）并截到 {@link #MAX_EFFORTS}。 */
    private static List<Effort> normalizeEfforts(List<Effort> value) {
        if (value == null || value.isEmpty()) {
            return List.of();
        }
        List<Effort> unique = new ArrayList<>();
        for (Effort effort : value) {
            if (effort == null || effort.agent().isBlank() || effort.model().isBlank()
                    || effort.value().isBlank()) {
                continue;
            }
            unique.removeIf(existing -> existing.agent().equals(effort.agent())
                    && existing.model().equals(effort.model()));
            unique.add(effort);
        }
        if (unique.size() > MAX_EFFORTS) {
            return List.copyOf(unique.subList(unique.size() - MAX_EFFORTS, unique.size()));
        }
        return List.copyOf(unique);
    }

    /** 去空、去重（同 Agent 保留最后一条）并截到 {@link #MAX_MODES}。 */
    private static List<Mode> normalizeModes(List<Mode> value) {
        if (value == null || value.isEmpty()) {
            return List.of();
        }
        List<Mode> unique = new ArrayList<>();
        for (Mode mode : value) {
            if (mode == null || mode.agent().isBlank() || mode.value().isBlank()) {
                continue;
            }
            unique.removeIf(existing -> existing.agent().equals(mode.agent()));
            unique.add(mode);
        }
        if (unique.size() > MAX_MODES) {
            return List.copyOf(unique.subList(unique.size() - MAX_MODES, unique.size()));
        }
        return List.copyOf(unique);
    }

    /**
     * 权限模式记忆条目。
     *
     * @param agent Agent 配置 id
     * @param value 用户上次确认的模式 id
     */
    public record Mode(String agent, String value) {
        /** 规范化字段，空值由 {@link #normalizeModes} 过滤。 */
        public Mode {
            agent = agent == null ? "" : agent;
            value = value == null ? "" : value;
        }
    }

    /**
     * 思考强度记忆条目。
     *
     * @param agent Agent 配置 id
     * @param model 模型 id
     * @param value 用户上次确认的档位值
     */
    public record Effort(String agent, String model, String value) {
        /** 规范化字段，空值由 {@link #normalizeEfforts} 过滤。 */
        public Effort {
            agent = agent == null ? "" : agent;
            model = model == null ? "" : model;
            value = value == null ? "" : value;
        }
    }

    /**
     * 内置命令控制台偏好。
     *
     * <p>字体族为空表示沿用默认等宽栈；字号按 0.5px 取整并夹在 8–24；
     * shell 只接受 auto / pwsh / powershell。</p>
     *
     * @param fontFamily 控制台字体族；空串表示默认等宽栈
     * @param fontSize   控制台字号，默认 12
     * @param shell      PowerShell 版本：auto / pwsh / powershell
     */
    public record Console(String fontFamily, double fontSize, String shell) {

        /** 默认字号。 */
        public static final double DEFAULT_FONT_SIZE = 12;

        /** 字号下限。 */
        public static final double MIN_FONT_SIZE = 8;

        /** 字号上限。 */
        public static final double MAX_FONT_SIZE = 24;

        /** PowerShell 自动探测（优先 PowerShell 7+，否则 Windows PowerShell 5.1）。 */
        public static final String SHELL_AUTO = "auto";

        /** PowerShell 7+（pwsh）。 */
        public static final String SHELL_PWSH = "pwsh";

        /** Windows PowerShell 5.1（powershell.exe）。 */
        public static final String SHELL_WINDOWS_POWERSHELL = "powershell";

        /** 规范化字段。 */
        public Console {
            fontFamily = normalizeFamily(fontFamily);
            fontSize = normalizeFontSize(fontSize);
            shell = normalizeShell(shell);
        }

        /** 默认控制台偏好。 */
        public static Console defaults() {
            return new Console("", DEFAULT_FONT_SIZE, SHELL_AUTO);
        }

        /** 去空并截断异常长度。 */
        private static String normalizeFamily(String value) {
            String family = value == null ? "" : value.trim();
            return family.length() > 120 ? family.substring(0, 120) : family;
        }

        /** 非有限值回默认，其余按 0.5 取整后夹到范围。 */
        private static double normalizeFontSize(double value) {
            if (!Double.isFinite(value) || value <= 0) {
                return DEFAULT_FONT_SIZE;
            }
            double rounded = Math.round(value * 2) / 2.0;
            return Math.max(MIN_FONT_SIZE, Math.min(MAX_FONT_SIZE, rounded));
        }

        /** 只接受三种 PowerShell 选项，未知值回退 auto。 */
        private static String normalizeShell(String value) {
            String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
            return switch (normalized) {
                case SHELL_PWSH, SHELL_WINDOWS_POWERSHELL -> normalized;
                default -> SHELL_AUTO;
            };
        }
    }

    /**
     * Git 状态刷新与可执行文件偏好。
     *
     * @param enabled                   是否周期刷新状态
     * @param statusRefreshIntervalSec  刷新间隔（秒）
     * @param allowSwitchDuringAgentTask Agent 任务中是否允许切分支
     * @param runner                    Git 可执行文件路径；空串表示用 PATH
     * @param autoFetchOnStartup        启动时是否自动 fetch；缺省视为 true（兼容旧文件）
     */
    public record Git(boolean enabled, int statusRefreshIntervalSec,
                      boolean allowSwitchDuringAgentTask, String runner,
                      Boolean autoFetchOnStartup) {
        /** 默认刷新间隔。 */
        public static final int DEFAULT_REFRESH_SECONDS = 5;

        /** 兼容旧的 3 参数构造：runner 默认为空，启动自动 fetch 默认开启。 */
        public Git(boolean enabled, int statusRefreshIntervalSec, boolean allowSwitchDuringAgentTask) {
            this(enabled, statusRefreshIntervalSec, allowSwitchDuringAgentTask, "", true);
        }

        /** 兼容旧的 4 参数构造：启动自动 fetch 默认开启。 */
        public Git(boolean enabled, int statusRefreshIntervalSec, boolean allowSwitchDuringAgentTask,
                   String runner) {
            this(enabled, statusRefreshIntervalSec, allowSwitchDuringAgentTask, runner, true);
        }

        /** 规范化 Git 偏好。 */
        public Git {
            statusRefreshIntervalSec = Math.max(2, Math.min(300, statusRefreshIntervalSec <= 0
                    ? DEFAULT_REFRESH_SECONDS : statusRefreshIntervalSec));
            runner = runner == null ? "" : runner.trim();
            autoFetchOnStartup = autoFetchOnStartup == null ? Boolean.TRUE : autoFetchOnStartup;
        }

        /** 默认 Git 偏好。 */
        public static Git defaults() {
            return new Git(true, DEFAULT_REFRESH_SECONDS, false, "", true);
        }
    }

    /**
     * 界面偏好。
     *
     * @param theme     主题 id（当前只有 dark）
     * @param locale    语言（当前只有 en-US）
     * @param window    窗口几何
     * @param fonts     会话字体
     * @param layout    面板 / 抽屉布局
     * @param recentWorkspaces 最近工作区（最新在前，最多 5 个）
     * @param editorFont 文件编辑器字体（独立于会话字体）
     * @param userAlias 用户消息身份行显示名；空串表示使用默认 You
     */
    public record Ui(String theme, String locale, Window window, Fonts fonts, Layout layout,
                     List<String> recentWorkspaces, EditorFont editorFont, String userAlias) {

        /** 用户显示名最大长度。 */
        public static final int MAX_USER_ALIAS_LENGTH = 80;

        /**
         * 兼容旧调用：未提供文件编辑器字体时使用默认值（继承等宽字体族）。
         */
        public Ui(String theme, String locale, Window window, Fonts fonts, Layout layout,
                  List<String> recentWorkspaces) {
            this(theme, locale, window, fonts, layout, recentWorkspaces, EditorFont.defaults(), "");
        }

        /**
         * 兼容旧调用：未提供用户显示名时默认为空（消息身份行显示 You）。
         */
        public Ui(String theme, String locale, Window window, Fonts fonts, Layout layout,
                  List<String> recentWorkspaces, EditorFont editorFont) {
            this(theme, locale, window, fonts, layout, recentWorkspaces, editorFont, "");
        }

        /**
         * 规范化字段。
         */
        public Ui {
            theme = theme == null || theme.isBlank() ? "dark" : theme;
            locale = locale == null || locale.isBlank() ? "en-US" : locale;
            window = window == null ? Window.defaults() : window;
            fonts = fonts == null ? Fonts.defaults() : fonts;
            layout = layout == null ? Layout.defaults() : layout;
            recentWorkspaces = normalizeRecent(recentWorkspaces);
            editorFont = editorFont == null ? EditorFont.defaults() : editorFont;
            userAlias = normalizeUserAlias(userAlias);
        }

        /**
         * 默认界面偏好。
         *
         * @return 默认值
         */
        public static Ui defaults() {
            return new Ui("dark", "en-US", Window.defaults(), Fonts.defaults(), Layout.defaults(),
                    List.of(), EditorFont.defaults(), "");
        }

        /**
         * 替换窗口几何。
         *
         * @param value 新值
         * @return 新界面偏好
         */
        public Ui withWindow(Window value) {
            return new Ui(theme, locale, value, fonts, layout, recentWorkspaces, editorFont, userAlias);
        }

        /**
         * 替换会话字体。
         *
         * @param value 新值
         * @return 新界面偏好
         */
        public Ui withFonts(Fonts value) {
            return new Ui(theme, locale, window, value, layout, recentWorkspaces, editorFont, userAlias);
        }

        /**
         * 替换文件编辑器字体。
         *
         * @param value 新值
         * @return 新界面偏好
         */
        public Ui withEditorFont(EditorFont value) {
            return new Ui(theme, locale, window, fonts, layout, recentWorkspaces, value, userAlias);
        }

        /**
         * 替换布局。
         *
         * @param value 新值
         * @return 新界面偏好
         */
        public Ui withLayout(Layout value) {
            return new Ui(theme, locale, window, fonts, value, recentWorkspaces, editorFont, userAlias);
        }

        /**
         * 替换最近工作区。
         *
         * @param value 路径列表
         * @return 新界面偏好
         */
        public Ui withRecentWorkspaces(List<String> value) {
            return new Ui(theme, locale, window, fonts, layout, value, editorFont, userAlias);
        }

        /**
         * 替换用户显示名（消息身份行里的 You 昵称）。
         *
         * @param value 新昵称；空串表示回到默认 You
         * @return 新界面偏好
         */
        public Ui withUserAlias(String value) {
            return new Ui(theme, locale, window, fonts, layout, recentWorkspaces, editorFont, value);
        }

        /**
         * 去空白并截到长度上限；空值回到空串。
         */
        private static String normalizeUserAlias(String value) {
            String alias = value == null ? "" : value.strip();
            return alias.length() > MAX_USER_ALIAS_LENGTH
                    ? alias.substring(0, MAX_USER_ALIAS_LENGTH) : alias;
        }

        /**
         * 去重、去空、保序并截到 5 个。
         */
        private static List<String> normalizeRecent(List<String> value) {
            if (value == null || value.isEmpty()) {
                return List.of();
            }
            LinkedHashSet<String> unique = new LinkedHashSet<>();
            for (String path : value) {
                if (path != null && !path.isBlank()) {
                    unique.add(path);
                }
                if (unique.size() >= 5) {
                    break;
                }
            }
            return List.copyOf(new ArrayList<>(unique));
        }
    }

    /**
     * 会话字体偏好。
     *
     * <p>空 family 表示沿用系统默认 / 原有等宽栈；字号按 0.5px 取整并夹在合法范围内，
     * 坏文件里的 0、NaN、超大值都不会把布局撑坏。</p>
     *
     * @param bodyFamily 正文、表格、状态行与系统提示的字体族
     * @param bodySize   正文字号，默认 13
     * @param monoFamily 代码、行内代码与等宽信息的字体族
     * @param monoSize   等宽字号，默认 12.5
     * @param smoothing  字体抗锯齿方式，默认 LCD 子像素平滑
     */
    public record Fonts(String bodyFamily, double bodySize, String monoFamily, double monoSize,
                        Smoothing smoothing) {

        /** 正文字号默认值。 */
        public static final double DEFAULT_BODY_SIZE = 13;

        /** 等宽字号默认值。 */
        public static final double DEFAULT_MONO_SIZE = 12.5;

        /** 正文字号下限。 */
        public static final double MIN_BODY_SIZE = 10;

        /** 正文字号上限。 */
        public static final double MAX_BODY_SIZE = 22;

        /** 等宽字号下限。 */
        public static final double MIN_MONO_SIZE = 8;

        /** 等宽字号上限。 */
        public static final double MAX_MONO_SIZE = 20;

        /**
         * 字体平滑方式。JavaFX 默认 GRAY；LCD 在小字号下更清晰，但放大看会有子像素彩边。
         */
        public enum Smoothing {
            /** 灰阶抗锯齿，没有彩色边缘。 */
            GRAY,
            /** 子像素抗锯齿，1× 下笔画更实。 */
            LCD;

            /**
             * JavaFX CSS 取值。
             *
             * @return {@code gray} 或 {@code lcd}
             */
            public String cssValue() {
                return this == GRAY ? "gray" : "lcd";
            }
        }

        /**
         * 兼容旧调用：不传平滑方式时使用 LCD。
         *
         * @param bodyFamily 正文字体族
         * @param bodySize   正文字号
         * @param monoFamily 等宽字体族
         * @param monoSize   等宽字号
         */
        public Fonts(String bodyFamily, double bodySize, String monoFamily, double monoSize) {
            this(bodyFamily, bodySize, monoFamily, monoSize, Smoothing.LCD);
        }

        /**
         * 规范化字段。
         */
        public Fonts {
            bodyFamily = normalizeFamily(bodyFamily);
            monoFamily = normalizeFamily(monoFamily);
            bodySize = normalizeSize(bodySize, DEFAULT_BODY_SIZE, MIN_BODY_SIZE, MAX_BODY_SIZE);
            monoSize = normalizeSize(monoSize, DEFAULT_MONO_SIZE, MIN_MONO_SIZE, MAX_MONO_SIZE);
            smoothing = smoothing == null ? Smoothing.LCD : smoothing;
        }

        /**
         * 默认字体偏好。
         *
         * @return 默认值
         */
        public static Fonts defaults() {
            return new Fonts("", DEFAULT_BODY_SIZE, "", DEFAULT_MONO_SIZE);
        }

        /**
         * 是否设置了自定义字体族。
         *
         * @return true 表示正文或等宽至少一项不是默认栈
         */
        public boolean customFamily() {
            return !bodyFamily.isEmpty() || !monoFamily.isEmpty();
        }

        /**
         * 去空并截断异常长度。
         */
        private static String normalizeFamily(String value) {
            String family = value == null ? "" : value.trim();
            return family.length() > 120 ? family.substring(0, 120) : family;
        }

        /**
         * 非有限值回默认，其余按 0.5 取整后夹到范围。
         */
        private static double normalizeSize(double value, double fallback, double min, double max) {
            if (!Double.isFinite(value) || value <= 0) {
                return fallback;
            }
            double rounded = Math.round(value * 2) / 2.0;
            return Math.max(min, Math.min(max, rounded));
        }
    }

    /**
     * 文件编辑器字体偏好。
     *
     * <p>与会话字体完全独立：空族名默认跟随会话等宽字体（若等宽字体也未设置，则使用原有
     * 等宽字体栈）。字号按 0.5px 取整，行高为倍率并按 0.05 取整，坏值回默认。</p>
     *
     * @param family     字体族，空串表示跟随会话等宽字体
     * @param size       字号，默认 12.5
     * @param lineHeight 行高倍率，默认 1.55
     */
    public record EditorFont(String family, double size, double lineHeight) {

        /** 默认字号。 */
        public static final double DEFAULT_SIZE = 12.5;

        /** 默认行高倍率（12.5px 下约 19.4px 行高）。 */
        public static final double DEFAULT_LINE_HEIGHT = 1.55;

        /** 字号下限。 */
        public static final double MIN_SIZE = 8;

        /** 字号上限。 */
        public static final double MAX_SIZE = 24;

        /** 行高倍率下限。 */
        public static final double MIN_LINE_HEIGHT = 1.0;

        /** 行高倍率上限。 */
        public static final double MAX_LINE_HEIGHT = 2.4;

        /**
         * 规范化字段。
         */
        public EditorFont {
            family = normalizeFamily(family);
            size = normalizeSize(size);
            lineHeight = normalizeLineHeight(lineHeight);
        }

        /**
         * 默认文件编辑器字体。
         *
         * @return 默认值
         */
        public static EditorFont defaults() {
            return new EditorFont("", DEFAULT_SIZE, DEFAULT_LINE_HEIGHT);
        }

        /**
         * 实际生效的字体族：显式设置了编辑器字体就用自己的，否则继承会话等宽字体。
         *
         * @param fonts 会话字体；可为 null
         * @return 字体族，空串表示沿用默认等宽字体栈
         */
        public String resolvedFamily(Fonts fonts) {
            if (!family.isEmpty()) {
                return family;
            }
            return fonts == null ? "" : fonts.monoFamily();
        }

        /**
         * 去空并截断异常长度。
         */
        private static String normalizeFamily(String value) {
            String family = value == null ? "" : value.trim();
            return family.length() > 120 ? family.substring(0, 120) : family;
        }

        /**
         * 非有限值回默认，其余按 0.5 取整后夹到范围。
         */
        private static double normalizeSize(double value) {
            if (!Double.isFinite(value) || value <= 0) {
                return DEFAULT_SIZE;
            }
            double rounded = Math.round(value * 2) / 2.0;
            return Math.max(MIN_SIZE, Math.min(MAX_SIZE, rounded));
        }

        /**
         * 非有限值回默认，其余按 0.05 取整后夹到范围。
         */
        private static double normalizeLineHeight(double value) {
            if (!Double.isFinite(value) || value <= 0) {
                return DEFAULT_LINE_HEIGHT;
            }
            double rounded = Math.round(value * 20) / 20.0;
            return Math.max(MIN_LINE_HEIGHT, Math.min(MAX_LINE_HEIGHT, rounded));
        }
    }

    /**
     * 窗口几何（逻辑像素，含 EXTENDED 边框）。
     *
     * @param width     窗口宽
     * @param height    窗口高
     * @param maximized 是否最大化
     */
    public record Window(double width, double height, boolean maximized) {

        /** 默认宽（原型 1440）。 */
        public static final double DEFAULT_WIDTH = 1440;

        /** 默认高（原型 900）。 */
        public static final double DEFAULT_HEIGHT = 900;

        /** 最小宽（原型 §3.2）。 */
        public static final double MIN_WIDTH = 960;

        /** 最小高（原型 §3.2）。 */
        public static final double MIN_HEIGHT = 640;

        /**
         * 夹到合法范围，避免坏文件把窗口设成 0。
         */
        public Window {
            width = width >= MIN_WIDTH ? Math.min(width, 10_000) : DEFAULT_WIDTH;
            height = height >= MIN_HEIGHT ? Math.min(height, 10_000) : DEFAULT_HEIGHT;
        }

        /**
         * 默认几何。
         *
         * @return 默认值
         */
        public static Window defaults() {
            return new Window(DEFAULT_WIDTH, DEFAULT_HEIGHT, false);
        }
    }

    /**
     * 面板与抽屉布局。
     *
     * @param leftWidth      左面板宽
     * @param rightWidth     右面板宽
     * @param drawerHeight   抽屉高
     * @param drawerTab      抽屉当前页签（console / logs）
     * @param leftPanel      左面板内容（workspace / sessions）
     * @param leftCollapsed  左面板是否收起
     * @param rightCollapsed 右面板是否收起
     * @param leftActivityOrder  左侧活动栏顶部入口顺序
     * @param rightActivityOrder 右侧活动栏顶部入口顺序
     */
    public record Layout(double leftWidth, double rightWidth, double drawerHeight, String drawerTab,
                         String leftPanel, boolean leftCollapsed, boolean rightCollapsed,
                         List<String> leftActivityOrder, List<String> rightActivityOrder) {

        /** 左面板默认宽（UI_DESIGN §3.2）。 */
        public static final double DEFAULT_LEFT_WIDTH = 256;

        /** 右面板默认宽（UI_DESIGN §3.2）。 */
        public static final double DEFAULT_RIGHT_WIDTH = 288;

        /** 抽屉默认高（UI_DESIGN §3.2）。 */
        public static final double DEFAULT_DRAWER_HEIGHT = 200;

        /** 左侧活动栏默认顺序。 */
        public static final List<String> DEFAULT_LEFT_ACTIVITY_ORDER = List.of("sessions", "workspace");

        /** 右侧活动栏默认顺序。 */
        public static final List<String> DEFAULT_RIGHT_ACTIVITY_ORDER = List.of("git", "graph");

        /**
         * 兼容旧调用：不指定活动栏顺序时使用默认顺序。
         */
        public Layout(double leftWidth, double rightWidth, double drawerHeight, String drawerTab,
                      String leftPanel, boolean leftCollapsed, boolean rightCollapsed) {
            this(leftWidth, rightWidth, drawerHeight, drawerTab, leftPanel, leftCollapsed, rightCollapsed,
                    DEFAULT_LEFT_ACTIVITY_ORDER, DEFAULT_RIGHT_ACTIVITY_ORDER);
        }

        /**
         * 夹到合法范围，未知 id 回退默认。
         */
        public Layout {
            leftWidth = clamp(leftWidth, 220, 360, DEFAULT_LEFT_WIDTH);
            rightWidth = clamp(rightWidth, 240, 400, DEFAULT_RIGHT_WIDTH);
            drawerHeight = clamp(drawerHeight, 140, 320, DEFAULT_DRAWER_HEIGHT);
            drawerTab = "console".equals(drawerTab) || "logs".equals(drawerTab) ? drawerTab : "console";
            leftPanel = "sessions".equals(leftPanel) ? "sessions" : "workspace";
            leftActivityOrder = normalizeOrder(leftActivityOrder, DEFAULT_LEFT_ACTIVITY_ORDER);
            rightActivityOrder = normalizeOrder(rightActivityOrder, DEFAULT_RIGHT_ACTIVITY_ORDER);
        }

        /**
         * 默认布局。
         *
         * @return 默认值
         */
        public static Layout defaults() {
            return new Layout(DEFAULT_LEFT_WIDTH, DEFAULT_RIGHT_WIDTH, DEFAULT_DRAWER_HEIGHT,
                    "console", "workspace", false, true,
                    DEFAULT_LEFT_ACTIVITY_ORDER, DEFAULT_RIGHT_ACTIVITY_ORDER);
        }

        /**
         * 活动栏顺序规范化：忽略未知 / 重复 id，缺失项按默认顺序补齐。
         */
        private static List<String> normalizeOrder(List<String> value, List<String> defaults) {
            LinkedHashSet<String> ordered = new LinkedHashSet<>();
            if (value != null) {
                for (String id : value) {
                    if (id != null && defaults.contains(id)) {
                        ordered.add(id);
                    }
                }
            }
            ordered.addAll(defaults);
            return List.copyOf(ordered);
        }

        /**
         * 夹取数值；非法值用默认值。
         */
        private static double clamp(double value, double min, double max, double fallback) {
            if (Double.isNaN(value) || value <= 0) {
                return fallback;
            }
            return Math.max(min, Math.min(max, value));
        }
    }

    /**
     * 日志偏好（字段名对齐 DESIGN.md §9.2 的 {@code logging} 分区）。
     *
     * <p>{@code acpProtocolLevel} 的 {@code OFF} 在 {@link LogConfig} 里没有对应档位，
     * 映射成 {@link LogLevel#ERROR}（只留错误）作为最接近的可用值。</p>
     *
     * @param level             全局级别（TRACE / DEBUG / INFO / WARN / ERROR）
     * @param acpProtocolLevel  ACP 通道级别（OFF / INFO / DEBUG）
     * @param logAcpPayload     是否记录脱敏协议报文
     * @param logUserContent    是否记录用户消息内容
     * @param jsonLines         是否输出 JSON Lines
     * @param maxPayloadLogKb   单条报文截断上限（KB）
     * @param maxFileSizeMb     单文件滚动阈值（MB）
     * @param maxRollFiles      单通道滚动文件数
     * @param retainDays        保留天数
     * @param maxTotalSizeMb    日志目录总量上限（MB）
     * @param queueCapacity     异步队列容量
     * @param uiBufferLines     UI 环形缓冲行数
     * @param stderrMaxTotalMb  子进程 stderr 总量上限（MB）
     */
    public record Logging(String level, String acpProtocolLevel, boolean logAcpPayload,
                          boolean logUserContent, boolean jsonLines, int maxPayloadLogKb,
                          int maxFileSizeMb, int maxRollFiles, int retainDays, int maxTotalSizeMb,
                          int queueCapacity, int uiBufferLines, int stderrMaxTotalMb) {

        /**
         * 规范化：级别只接受界面给出的档位，数值越界回退默认。
         */
        public Logging {
            level = normalizeLevel(level, LogLevel.INFO);
            acpProtocolLevel = normalizeAcpLevel(acpProtocolLevel);
            maxPayloadLogKb = clamp(maxPayloadLogKb, 1, 1024, LogConfig.DEFAULT_MAX_PAYLOAD_LOG_KB);
            maxFileSizeMb = clamp(maxFileSizeMb, 1, 1024, LogConfig.DEFAULT_MAX_FILE_SIZE_MB);
            maxRollFiles = clamp(maxRollFiles, 0, 100, LogConfig.DEFAULT_MAX_ROLL_FILES);
            retainDays = clamp(retainDays, 1, 365, LogConfig.DEFAULT_RETAIN_DAYS);
            maxTotalSizeMb = clamp(maxTotalSizeMb, 1, 10_240, LogConfig.DEFAULT_MAX_TOTAL_SIZE_MB);
            queueCapacity = clamp(queueCapacity, 128, 1_048_576, LogConfig.DEFAULT_QUEUE_CAPACITY);
            uiBufferLines = clamp(uiBufferLines, 100, 100_000, LogConfig.DEFAULT_UI_BUFFER_LINES);
            stderrMaxTotalMb = clamp(stderrMaxTotalMb, 1, 10_240, LogConfig.DEFAULT_STDERR_MAX_TOTAL_MB);
        }

        /**
         * 默认日志偏好。
         *
         * @return 默认值
         */
        public static Logging defaults() {
            return new Logging("INFO", "INFO", false, false, false,
                    LogConfig.DEFAULT_MAX_PAYLOAD_LOG_KB, LogConfig.DEFAULT_MAX_FILE_SIZE_MB,
                    LogConfig.DEFAULT_MAX_ROLL_FILES, LogConfig.DEFAULT_RETAIN_DAYS,
                    LogConfig.DEFAULT_MAX_TOTAL_SIZE_MB, LogConfig.DEFAULT_QUEUE_CAPACITY,
                    LogConfig.DEFAULT_UI_BUFFER_LINES, LogConfig.DEFAULT_STDERR_MAX_TOTAL_MB);
        }

        /**
         * 转成日志子系统配置。
         *
         * @param logDirectory 日志目录
         * @return 日志配置
         */
        public LogConfig toLogConfig(Path logDirectory) {
            LogLevel global = LogLevel.valueOf(level);
            LogLevel acp = "OFF".equals(acpProtocolLevel)
                    ? LogLevel.ERROR : LogLevel.valueOf(acpProtocolLevel);
            return new LogConfig(logDirectory, global, acp, logAcpPayload, maxPayloadLogKb,
                    logUserContent, jsonLines, maxFileSizeMb, maxRollFiles, retainDays,
                    maxTotalSizeMb, queueCapacity, uiBufferLines, stderrMaxTotalMb);
        }

        /**
         * 界面级别 → 存储串。
         *
         * @param value 级别
         * @return 大写级别；未识别返回 INFO
         */
        private static String normalizeLevel(String value, LogLevel fallback) {
            if (value == null) {
                return fallback.name();
            }
            try {
                return LogLevel.valueOf(value.trim().toUpperCase(Locale.ROOT)).name();
            } catch (IllegalArgumentException e) {
                return fallback.name();
            }
        }

        /**
         * ACP 通道级别只接受 OFF / INFO / DEBUG。
         *
         * @param value 级别
         * @return 规范化值
         */
        private static String normalizeAcpLevel(String value) {
            if (value == null) {
                return "INFO";
            }
            String upper = value.trim().toUpperCase(Locale.ROOT);
            return switch (upper) {
                case "OFF", "INFO", "DEBUG" -> upper;
                default -> "INFO";
            };
        }

        /**
         * 夹取数值。
         */
        private static int clamp(int value, int min, int max, int fallback) {
            if (value <= 0) {
                return fallback;
            }
            return Math.max(min, Math.min(max, value));
        }
    }
}

