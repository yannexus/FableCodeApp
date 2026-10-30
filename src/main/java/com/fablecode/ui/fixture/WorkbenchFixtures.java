package com.fablecode.ui.fixture;

import com.fablecode.ui.icon.IconName;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作台骨架阶段的模拟数据。
 *
 * <p><b>仅用于 UI 骨架的视觉评审</b>，不接真实文件系统、Git 或 ACP；逻辑填充阶段
 * （M2 逻辑 / M3–M5）必须整体删除本包，改由工作区服务、{@code GitService} 与会话模型
 * 提供类型化展示模型。禁止在生产路径读取这里的常量。</p>
 */
public final class WorkbenchFixtures {

    /** 模拟项目名（标题栏与文件树根节点）。 */
    public static final String PROJECT_NAME = "fablecode";

    /** 模拟项目根目录（仅用于 tooltip，不访问磁盘）。 */
    public static final String PROJECT_PATH = "C:\\work\\fablecode";

    /** 模拟当前分支名。 */
    public static final String BRANCH_NAME = "feature/acp-session";

    /** 模拟工作区存在未提交更改。 */
    public static final boolean BRANCH_DIRTY = true;

    /** 模拟当前会话标题。 */
    public static final String SESSION_TITLE = "Refactor cancel flow";

    /** 模拟当前 Agent 名称。 */
    public static final String AGENT_NAME = "OpenCode";

    /** 可选 Agent（id → 显示名），保持配置顺序；与 {@link #AGENT_NAME} 对应第一条。 */
    public static final Map<String, String> AGENTS = Collections.unmodifiableMap(
            new LinkedHashMap<>() {{
                put("opencode", "OpenCode");
                put("qwen", "Qwen Code");
                put("claude", "Claude Code");
            }});

    /** 当前会话的 Agent id。 */
    public static final String ACTIVE_AGENT_ID = "opencode";

    /**
     * 会话级权限档位（§7.3）。
     *
     * <p>真实实现里这份列表由 Agent 在 {@code session/new} 声明，应用只回传 {@code modeId}；
     * 骨架阶段先用一组具名档位把界面画出来，<b>不按名称猜语义</b> —— {@code danger} 是这条
     * 配置自己的属性，不是从 id 推断的。</p>
     */
    public static final List<PermissionModeEntry> PERMISSION_MODES = List.of(
            new PermissionModeEntry("ask", "ui.chat.permission_ask",
                    "ui.chat.permission_ask_desc", IconName.LOCK, false),
            new PermissionModeEntry("edits", "ui.chat.permission_edits",
                    "ui.chat.permission_edits_desc", IconName.PENCIL, false),
            new PermissionModeEntry("all", "ui.chat.permission_all",
                    "ui.chat.permission_all_desc", IconName.ALERT, true),
            new PermissionModeEntry("plan", "ui.chat.permission_plan",
                    "ui.chat.permission_plan_desc", IconName.SCROLL, false));

    /** 默认权限档位 id。 */
    public static final String ACTIVE_PERMISSION_MODE = "edits";

    /**
     * 一个权限档位条目的展示定义（骨架阶段）。
     *
     * @param id            回传给 Agent 的 modeId
     * @param titleKey      标题 i18n key
     * @param descriptionKey 说明 i18n key
     * @param icon           图标
     * @param danger         是否危险语义
     */
    public record PermissionModeEntry(String id, String titleKey, String descriptionKey,
                                      IconName icon, boolean danger) {
    }

    /** 模拟会话状态文案 key 之外的展示值（英文，来自 Agent 数据，不翻译）。 */
    public static final String SESSION_STATE = "Working";

    /** 模拟文件树节点。 */
    public record TreeEntry(String name, int depth, Kind kind, String marker) {

        /**
         * 节点类型。
         */
        public enum Kind {
            /** 展开的目录。 */
            DIRECTORY_OPEN,
            /** 折叠的目录。 */
            DIRECTORY_CLOSED,
            /** 源码文件。 */
            CODE_FILE,
            /** 普通文件。 */
            FILE
        }
    }

    /** 模拟文件树（深度 0 为根）。 */
    public static final List<TreeEntry> TREE = List.of(
            entry("fablecode", 0, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("src", 1, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("main", 2, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("java", 3, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("com.fablecode", 4, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("acp", 5, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("AcpClient.java", 6, TreeEntry.Kind.CODE_FILE, "M"),
            entry("AcpConnection.java", 6, TreeEntry.Kind.CODE_FILE, null),
            entry("AcpPermissionHandler.java", 6, TreeEntry.Kind.CODE_FILE, null),
            entry("ui", 5, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("workbench", 6, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("WorkbenchPanel.java", 7, TreeEntry.Kind.CODE_FILE, "M"),
            entry("resources", 3, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("i18n", 4, TreeEntry.Kind.DIRECTORY_OPEN, null),
            entry("messages_en.properties", 5, TreeEntry.Kind.FILE, "M"),
            entry("docs", 1, TreeEntry.Kind.DIRECTORY_CLOSED, null),
            entry("scripts", 1, TreeEntry.Kind.DIRECTORY_CLOSED, null),
            entry("pom.xml", 1, TreeEntry.Kind.FILE, null),
            entry("README.md", 1, TreeEntry.Kind.FILE, null)
    );

    /** 模拟会话列表项。 */
    public record SessionEntry(String title, String agent, String when, boolean running, boolean active) {
    }

    /** 模拟会话列表。 */
    public static final List<SessionEntry> SESSIONS = List.of(
            new SessionEntry("Refactor cancel flow", "OpenCode", "Now", true, true),
            new SessionEntry("Fix 125% scaling", "OpenCode", "2h ago", false, false),
            new SessionEntry("Git panel empty state", "OpenCode", "Yesterday", false, false)
    );

    /** 模拟 Git 文件项。 */
    public record GitEntry(String status, String file, String directory) {
    }

    /**
     * 模拟 Git 分组。
     *
     * @param count 分组内文件数
     * @param files 文件列表
     */
    public record GitGroup(String count, List<GitEntry> files) {
    }

    /** 模拟 Git 情况：暂存 2、未暂存 3、未跟踪 1。 */
    public static final List<GitGroup> GIT_GROUPS = List.of(
            new GitGroup("2", List.of(
                    new GitEntry("M", "WorkbenchPanel.java", "ui/workbench"),
                    new GitEntry("A", "StatusBar.java", "ui/workbench"))),
            new GitGroup("3", List.of(
                    new GitEntry("M", "AcpClient.java", "acp"),
                    new GitEntry("M", "messages_en.properties", "i18n"),
                    new GitEntry("M", "FableCodeFrame.java", "ui"))),
            new GitGroup("1", List.of(
                    new GitEntry("U", "scratch-notes.md", "docs")))
    );

    /** 模拟 Git 同步计数（仅展示）。 */
    public static final String GIT_COUNTS = "0\u2193 0\u2191";

    /** 工具类禁止实例化。 */
    private WorkbenchFixtures() {
    }

    /**
     * 构造文件树节点。
     *
     * @param name   名称
     * @param depth  层级
     * @param kind   类型
     * @param marker 脏标记，可为 null
     * @return 节点
     */
    private static TreeEntry entry(String name, int depth, TreeEntry.Kind kind, String marker) {
        return new TreeEntry(name, depth, kind, marker);
    }
}
