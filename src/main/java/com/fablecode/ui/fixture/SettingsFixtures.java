package com.fablecode.ui.fixture;

import com.fablecode.ui.settings.AgentRow;

import java.util.List;
import java.util.Map;

/**
 * 设置页的模拟数据（仅 UI 骨架阶段用于视觉评审）。
 *
 * <p>与 {@link WorkbenchFixtures} 一样，逻辑填充阶段必须删除本类：真实数据来自
 * {@code AcpConfigRepository}（Agent 列表）与 {@code LogConfig}（日志设置）。</p>
 */
public final class SettingsFixtures {

    /** 模拟配置文件路径（与原型一致）。 */
    public static final String CONFIG_PATH = "C:\\FableCode\\acp\\acp.json";

    /** 模拟日志目录（与原型一致）。 */
    public static final String LOG_DIRECTORY = "C:\\FableCode\\logs";

    /** 模拟版本号。 */
    public static final String VERSION = "0.1.0";

    /** 模拟运行时。 */
    public static final String RUNTIME = "Java 25.0.4.1 \u00b7 Eclipse Adoptium";

    /** 模拟平台。 */
    public static final String PLATFORM = "Windows 11 \u00b7 x86_64";

    /** 模拟 Agent 列表（与原型三行一致：默认 OpenCode、Qwen 未启用）。 */
    public static final List<AgentRow> AGENTS = List.of(
            new AgentRow("opencode", "OpenCode", "opencode", List.of("acp"), true, true),
            new AgentRow("qwen", "Qwen Code", "qwen", List.of("--acp"), false, false),
            new AgentRow("claude", "Claude Code", "claude", List.of("--acp"), false, true));

    /** 模拟第三方许可表（名称 → 版本与许可）。 */
    public static final List<String[]> LICENSES = List.of(
            new String[]{"FableUI", "0.1.1 \u00b7 Apache-2.0"},
            new String[]{"Jackson", "2.22.4 \u00b7 Apache-2.0"},
            new String[]{"JUnit", "5.14.4 \u00b7 EPL-2.0"},
            new String[]{"Lucide", "Icons \u00b7 ISC"});

    /** 模拟编辑弹窗里的环境变量（原型为空）。 */
    public static final Map<String, String> EDITOR_ENV = Map.of();

    /** 工具类禁止实例化。 */
    private SettingsFixtures() {
    }
}
