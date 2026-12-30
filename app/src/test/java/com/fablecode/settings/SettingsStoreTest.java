package com.fablecode.settings;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.logging.LogConfig;
import com.fablecode.logging.LogLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code settings.json} 读写：默认值、容错、原子保存、日志映射。
 */
class SettingsStoreTest {

    /** 临时目录。 */
    @TempDir
    Path dir;

    /**
     * 文件不存在时返回默认值。
     */
    @Test
    void missingFileFallsBackToDefaults() {
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        AppSettings settings = store.load();

        assertEquals(AppSettings.CURRENT_VERSION, settings.version());
        assertEquals(1440, settings.ui().window().width());
        assertEquals("INFO", settings.logging().level());
        assertTrue(settings.ui().layout().rightCollapsed());
        assertTrue(settings.git().enabled());
        assertEquals(5, settings.git().statusRefreshIntervalSec());
        assertTrue(settings.git().autoFetchOnStartup());
    }

    /**
     * 完整往返：嵌套字段与数值都保留。
     */
    @Test
    void roundTripKeepsNestedValues() {
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        AppSettings settings = AppSettings.defaults()
                .withWindow(new AppSettings.Window(1200, 760, true))
                .withLayout(new AppSettings.Layout(300, 320, 240, "logs", "sessions", true, false))
                .withLogging(logging("DEBUG"))
                .withActiveAgent("opencode")
                .withGit(new AppSettings.Git(false, 1, true))
                .withRecentWorkspaces(List.of("D:/work/demo", "D:/work/other"));

        assertTrue(store.save(settings));
        AppSettings loaded = store.load();

        assertEquals(1200, loaded.ui().window().width());
        assertTrue(loaded.ui().window().maximized());
        assertEquals(300, loaded.ui().layout().leftWidth());
        assertEquals("sessions", loaded.ui().layout().leftPanel());
        assertEquals("logs", loaded.ui().layout().drawerTab());
        assertEquals("DEBUG", loaded.logging().level());
        assertEquals("opencode", loaded.activeAgent());
        assertEquals(List.of("D:/work/demo", "D:/work/other"), loaded.ui().recentWorkspaces());
        assertFalse(loaded.git().enabled());
        assertEquals(2, loaded.git().statusRefreshIntervalSec());
        assertTrue(loaded.git().allowSwitchDuringAgentTask());
    }

    /**
     * 两侧活动栏顺序随 settings.json 往返；缺失 / 未知 / 重复项按默认顺序规范化。
     */
    @Test
    void activityBarOrdersRoundTripAndNormalize() throws Exception {
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        AppSettings.Layout custom = new AppSettings.Layout(300, 320, 240, "console", "sessions",
                false, false, List.of("workspace", "sessions"), List.of("graph", "git"));
        assertTrue(store.save(AppSettings.defaults().withLayout(custom)));

        AppSettings load = store.load();
        assertEquals(List.of("workspace", "sessions"), load.ui().layout().leftActivityOrder());
        assertEquals(List.of("graph", "git"), load.ui().layout().rightActivityOrder());

        AppSettings.Layout normalized = new AppSettings.Layout(300, 320, 240, "console", "sessions",
                false, false, List.of("unknown", "sessions", "sessions"), List.of());
        assertEquals(List.of("sessions", "workspace"), normalized.leftActivityOrder());
        assertEquals(List.of("git", "graph"), normalized.rightActivityOrder());

        Path legacyFile = dir.resolve("legacy-layout.json");
        Files.writeString(legacyFile, "{\"version\":1,\"ui\":{\"layout\":{\"leftWidth\":256,"
                + "\"rightWidth\":288,\"drawerHeight\":200,\"drawerTab\":\"console\","
                + "\"leftPanel\":\"workspace\",\"leftCollapsed\":false,\"rightCollapsed\":true}}}");
        AppSettings legacy = new SettingsStore(legacyFile).load();
        assertEquals(List.of("sessions", "workspace"), legacy.ui().layout().leftActivityOrder());
        assertEquals(List.of("git", "graph"), legacy.ui().layout().rightActivityOrder());
    }

    /**
     * 字体偏好随 settings.json 往返；旧文件里的 monoFamily / monoSize 字段被忽略，
     * 缺 fonts 字段时回退正文 13。
     */
    @Test
    void fontsRoundTripAndDefaultWhenMissing() throws Exception {
        Path file = dir.resolve("settings.json");
        SettingsStore store = new SettingsStore(file);
        assertTrue(store.save(AppSettings.defaults()
                .withUi(AppSettings.Ui.defaults()
                    .withFonts(new AppSettings.Fonts("Microsoft YaHei", 14,
                        AppSettings.Fonts.Smoothing.GRAY))
                    .withEditorFont(new AppSettings.EditorFont(
                        "JetBrains Mono", 15.5, 1.7)))));

        AppSettings loaded = store.load();
        assertEquals("Microsoft YaHei", loaded.ui().fonts().bodyFamily());
        assertEquals(14, loaded.ui().fonts().bodySize());
        assertEquals(AppSettings.Fonts.Smoothing.GRAY, loaded.ui().fonts().smoothing());
        assertEquals("JetBrains Mono", loaded.ui().editorFont().family());
        assertEquals(15.5, loaded.ui().editorFont().size());
        assertEquals(1.7, loaded.ui().editorFont().lineHeight());

        // 旧文件带 body/code 两套字体：只读取 body，忽略 mono 字段。
        Files.writeString(file, "{\"version\":1,\"ui\":{\"theme\":\"dark\",\"fonts\":{"
                + "\"bodyFamily\":\"Microsoft YaHei\",\"bodySize\":15,"
                + "\"monoFamily\":\"JetBrains Mono\",\"monoSize\":14,\"smoothing\":\"LCD\"}}}");
        AppSettings legacyFonts = new SettingsStore(file).load();
        assertEquals("Microsoft YaHei", legacyFonts.ui().fonts().bodyFamily());
        assertEquals(15, legacyFonts.ui().fonts().bodySize());
        assertEquals(AppSettings.Fonts.Smoothing.LCD, legacyFonts.ui().fonts().smoothing());

        // 旧文件没有 fonts / editorFont：compact constructor 补默认，不需要升结构版本。
        Files.writeString(file, "{\"version\":1,\"ui\":{\"theme\":\"dark\"}}");
        AppSettings legacy = new SettingsStore(file).load();
        assertEquals(13, legacy.ui().fonts().bodySize());
        assertEquals(AppSettings.Fonts.Smoothing.LCD, legacy.ui().fonts().smoothing());
        assertEquals("", legacy.ui().editorFont().family());
        assertEquals(12.5, legacy.ui().editorFont().size());
        assertEquals(1.55, legacy.ui().editorFont().lineHeight());
    }

    /**
     * 命令行解释器路径随 settings.json 往返；旧文件缺该字段时回退空串（平台默认）。
     */
    @Test
    void commandRunnerRoundTripsAndDefaultsToPlatformDefault() {
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        assertTrue(store.save(AppSettings.defaults().withCommandRunner("C:/tools/pwsh.exe")));

        AppSettings loaded = store.load();
        assertEquals("C:/tools/pwsh.exe", loaded.commandRunner());

        // 旧文件没有该字段：按空串处理，等价于用平台默认解释器。
        assertEquals("", AppSettings.defaults().commandRunner());
        assertEquals("", AppSettings.defaults().withCommandRunner("  ").commandRunner());
    }

    /**
     * 工作区路径不再写进 settings.json；旧文件里的 ui.workspace 按未知字段忽略。
     *
     * @throws Exception IO
     */
    @Test
    void workspaceIsNotPersistedInSettings() throws Exception {
        Path file = dir.resolve("settings.json");
        SettingsStore store = new SettingsStore(file);
        Files.writeString(file, "{\"version\":1,\"ui\":{\"workspace\":\"D:/legacy/demo\"}}");

        AppSettings loaded = store.load();
        assertEquals(List.of(), loaded.ui().recentWorkspaces(), "旧 workspace 字段不应影响新结构");
        assertTrue(store.save(AppSettings.defaults()), "默认偏好应可写盘");

        JsonNode json = new ObjectMapper().readTree(file.toFile());
        assertFalse(json.path("ui").has("workspace"),
            "settings.json 的 ui 节点不应再出现 workspace");
    }

    /**
     * 思考强度记忆随 settings.json 往返，并按 Agent + 模型替换旧值。
     */
    @Test
    void effortMemoryRoundTripsAndReplacesSameKey() {
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        AppSettings settings = AppSettings.defaults()
                .withEffort("opencode", "gpt-4o", "low")
                .withEffort("opencode", "claude-sonnet-4", "max")
                .withEffort("opencode", "gpt-4o", "high");

        assertTrue(store.save(settings));
        AppSettings loaded = store.load();

        assertEquals("high", loaded.effortFor("opencode", "gpt-4o"));
        assertEquals("max", loaded.effortFor("opencode", "claude-sonnet-4"));
        assertEquals("", loaded.effortFor("opencode", "qwen-coder"));
        assertEquals("", loaded.effortFor("other", "gpt-4o"));
        assertEquals(2, loaded.efforts().size());
    }

    /**
     * 权限模式记忆随 settings.json 往返，并按 Agent 替换旧值。
     */
    @Test
    void modeMemoryRoundTripsAndReplacesSameAgent() {
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        AppSettings settings = AppSettings.defaults()
                .withMode("codebuddy", "default")
                .withMode("opencode", "plan")
                .withMode("codebuddy", "bypassPermissions");

        assertTrue(store.save(settings));
        AppSettings loaded = store.load();

        assertEquals("bypassPermissions", loaded.modeFor("codebuddy"));
        assertEquals("plan", loaded.modeFor("opencode"));
        assertEquals("", loaded.modeFor("missing"));
        assertEquals(2, loaded.modes().size());
    }

    /** 记忆条数超过上限时丢弃最旧条目，避免 settings.json 无限增长。 */
    @Test
    void effortMemoryIsCapped() {
        AppSettings settings = AppSettings.defaults();
        for (int i = 0; i <= AppSettings.MAX_EFFORTS; i++) {
            settings = settings.withEffort("opencode", "model-" + i, "high");
        }

        assertEquals(AppSettings.MAX_EFFORTS, settings.efforts().size());
        assertEquals("", settings.effortFor("opencode", "model-0"));
        assertEquals("high", settings.effortFor("opencode", "model-" + AppSettings.MAX_EFFORTS));
    }

    /** Git 刷新偏好限制最小间隔，避免高频启动 git 进程。 */
    @Test
    void gitRefreshIntervalIsClamped() {
        AppSettings.Git git = new AppSettings.Git(true, 999, false);
        assertEquals(300, git.statusRefreshIntervalSec());
        assertEquals(2, new AppSettings.Git(true, 1, false).statusRefreshIntervalSec());
    }

    /** 启动自动 fetch 默认开启；旧 settings.json 缺少该字段时也按开启处理。 */
    @Test
    void startupAutoFetchDefaultsOnAndLegacyFileMissingFieldStaysOn() throws Exception {
        assertTrue(AppSettings.Git.defaults().autoFetchOnStartup());
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        assertTrue(store.save(AppSettings.defaults()
            .withGit(new AppSettings.Git(true, 5, false, "", false))));
        assertFalse(store.load().git().autoFetchOnStartup(), "显式关闭应保留");

        Path file = dir.resolve("legacy-settings.json");
        Files.writeString(file, "{\"version\":1,\"git\":{\"enabled\":true,"
            + "\"statusRefreshIntervalSec\":10,\"allowSwitchDuringAgentTask\":false}}");
        AppSettings legacy = new SettingsStore(file).load();
        assertTrue(legacy.git().autoFetchOnStartup(), "旧文件缺字段时默认开启");
        assertEquals(10, legacy.git().statusRefreshIntervalSec());
    }

    /**
     * 最近工作区去重、去空并截到 5 个。
     */
    @Test
    void recentWorkspacesAreNormalized() {
        AppSettings settings = AppSettings.defaults()
                .withRecentWorkspaces(List.of("a", "b", "a", "", "c", "d", "e", "f"));

        assertEquals(List.of("a", "b", "c", "d", "e"), settings.ui().recentWorkspaces());
    }

    /**
     * 损坏文件不阻断启动。
     *
     * @throws Exception 写入失败
     */
    @Test
    void corruptFileFallsBackToDefaults() throws Exception {
        Path file = dir.resolve("settings.json");
        Files.writeString(file, "{not-json");

        AppSettings settings = new SettingsStore(file).load();

        assertEquals(1440, settings.ui().window().width());
    }

    /**
     * 未知字段被忽略，已知字段照常读取。
     *
     * @throws Exception 写入失败
     */
    @Test
    void unknownFieldsAreIgnored() throws Exception {
        Path file = dir.resolve("settings.json");
        Files.writeString(file, """
                {"version":1,"futureFlag":true,"ui":{"window":{"width":1100,"height":700}}}
                """);

        AppSettings settings = new SettingsStore(file).load();

        assertEquals(1100, settings.ui().window().width());
        assertEquals(700, settings.ui().window().height());
    }

    /**
     * 非法数值与级别被规范化，不抛异常。
     *
     * @throws Exception 写入失败
     */
    @Test
    void invalidValuesAreNormalized() throws Exception {
        Path file = dir.resolve("settings.json");
        Files.writeString(file, """
                {"version":1,"ui":{"window":{"width":0,"height":-1},
                 "layout":{"leftWidth":10,"drawerTab":"output","leftPanel":"nope"}},
                 "logging":{"level":"banana","acpProtocolLevel":"warn","retainDays":0}}
                """);

        AppSettings settings = new SettingsStore(file).load();

        assertEquals(1440, settings.ui().window().width());
        assertEquals(900, settings.ui().window().height());
        assertEquals(220, settings.ui().layout().leftWidth());
        assertEquals("console", settings.ui().layout().drawerTab());
        assertEquals("workspace", settings.ui().layout().leftPanel());
        assertEquals("INFO", settings.logging().level());
        assertEquals("INFO", settings.logging().acpProtocolLevel());
        assertEquals(LogConfig.DEFAULT_RETAIN_DAYS, settings.logging().retainDays());
    }

    /**
     * 第二次保存前留 {@code .bak}。
     *
     * @throws Exception 读取失败
     */
    @Test
    void saveKeepsBackup() throws Exception {
        Path file = dir.resolve("settings.json");
        SettingsStore store = new SettingsStore(file);
        assertTrue(store.save(AppSettings.defaults()));
        assertTrue(store.save(AppSettings.defaults().withWindow(new AppSettings.Window(1280, 800, false))));

        assertTrue(Files.isRegularFile(dir.resolve("settings.json.bak")));
        assertEquals(1280, store.load().ui().window().width());
    }

    /**
     * update 先读磁盘再改，保留设置页刚写入的日志偏好。
     */
    @Test
    void updatePreservesOtherSections() {
        SettingsStore store = new SettingsStore(dir.resolve("settings.json"));
        store.save(AppSettings.defaults().withLogging(logging("DEBUG")));

        AppSettings next = store.update(settings ->
                settings.withWindow(new AppSettings.Window(1000, 700, false)));

        assertEquals("DEBUG", next.logging().level());
        assertEquals("DEBUG", store.load().logging().level());
        assertEquals(1000, store.load().ui().window().width());
    }

    /**
     * 日志偏好映射到 LogConfig；OFF 落到 ERROR。
     */
    @Test
    void loggingMapsToLogConfig() {
        AppSettings.Logging logging = new AppSettings.Logging("warn", "OFF", true, true, true,
                16, 12, 3, 14, 64, 4096, 1500, 24);

        LogConfig config = logging.toLogConfig(dir);

        assertEquals(LogLevel.WARN, config.level());
        assertEquals(LogLevel.ERROR, config.acpProtocolLevel());
        assertTrue(config.logAcpPayload());
        assertTrue(config.logUserContent());
        assertEquals(12, config.maxFileSizeMb());
        assertEquals(14, config.retainDays());
        assertEquals(1500, config.uiBufferLines());
    }

    /**
     * 只替换级别的日志偏好。
     */
    private static AppSettings.Logging logging(String level) {
        AppSettings.Logging value = AppSettings.Logging.defaults();
        return new AppSettings.Logging(level, value.acpProtocolLevel(), value.logAcpPayload(),
                value.logUserContent(), value.jsonLines(), value.maxPayloadLogKb(),
                value.maxFileSizeMb(), value.maxRollFiles(), value.retainDays(),
                value.maxTotalSizeMb(), value.queueCapacity(), value.uiBufferLines(),
                value.stderrMaxTotalMb());
    }

    /**
     * 空文件与 null 不产生异常。
     *
     * @throws Exception 写入失败
     */
    @Test
    void emptyFileFallsBack() throws Exception {
        Path file = dir.resolve("settings.json");
        Files.writeString(file, "");
        AppSettings settings = new SettingsStore(file).load();
        assertEquals("", settings.activeAgent());
        assertEquals(1440, settings.ui().window().width());
    }
}
