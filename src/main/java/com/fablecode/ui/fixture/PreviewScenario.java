package com.fablecode.ui.fixture;

import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ConversationState;
import com.fablecode.ui.diagnostics.DrawerTab;
import com.fablecode.ui.settings.SettingsSection;

import java.util.List;
import java.util.Locale;

/**
 * 预览场景（{@code design/ui-prototype.html} 的评审场景在 Java 侧的入口）。
 *
 * <p>通过 {@code -Dfablecode.preview=<scene>} 启用，只在开发期用于截图比对；
 * 生产启动不传该参数时返回 {@link #NONE}，界面保持「无会话」真实状态。
 * 逻辑填充阶段本枚举与 {@link ConversationFixtures} 一并删除。</p>
 */
public enum PreviewScenario {

    /** 未启用预览（生产路径）。 */
    NONE(null, null) {
        @Override
        public List<ConversationItem> items() {
            return List.of();
        }
    },

    /** 标准会话：用户 + Agent（含工具活动与代码块）+ 系统提示。 */
    STANDARD(ConversationState.READY, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.standard();
        }
    },

    /** 长消息：标题、多段正文、列表、代码块（验证换行与滚动）。 */
    LONG(ConversationState.READY, "Permission round-trip") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.longThread();
        }
    },

    /** 运行中：流式正文 + 一条运行中工具 + 一条排队工具；抽屉默认展开在 Activity（原型同场景）。 */
    RUNNING(ConversationState.RUNNING, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.running();
        }

        @Override
        public DrawerTab drawerTab() {
            return DrawerTab.ACTIVITY;
        }
    },

    /** 权限审批：对话内出现行内审批块，抽屉展开在 Activity（原型 permission）。 */
    PERMISSION(ConversationState.WAITING_APPROVAL, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.permission();
        }

        @Override
        public DrawerTab drawerTab() {
            return DrawerTab.ACTIVITY;
        }
    },

    /** 失败：Agent 进程退出，对话流末尾出现错误块（摘要 + 详情入口 + 安全动作）。 */
    FAILED(ConversationState.FAILED, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.failed();
        }
    },

    /** 空会话：只有空态与输入器。 */
    EMPTY(ConversationState.READY, "New session") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.empty();
        }
    },

    /** 设置页 · Agents：配置路径 + 只读横幅关闭 + 三行表格 + 工具栏 + 保存区。 */
    SETTINGS_AGENTS(ConversationState.READY, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.standard();
        }

        @Override
        public SettingsSection settingsSection() {
            return SettingsSection.AGENTS;
        }
    },

    /** 设置页 · Logging：两组设置行 + 目录行 + 保存区。 */
    SETTINGS_LOGGING(ConversationState.READY, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.standard();
        }

        @Override
        public SettingsSection settingsSection() {
            return SettingsSection.LOGGING;
        }
    },

    /** 设置页 · 只读态：横幅可见、徽标 Read-only、Open 换成 Copy path、编辑禁用。 */
    SETTINGS_READONLY(ConversationState.READY, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.standard();
        }

        @Override
        public SettingsSection settingsSection() {
            return SettingsSection.AGENTS;
        }

        @Override
        public boolean settingsReadOnly() {
            return true;
        }
    },

    /** 设置页 · 未保存态：显示 Unsaved changes，保存按钮可点。 */
    SETTINGS_DIRTY(ConversationState.READY, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.standard();
        }

        @Override
        public SettingsSection settingsSection() {
            return SettingsSection.AGENTS;
        }

        @Override
        public boolean settingsDirty() {
            return true;
        }
    },

    /** 设置页 · 空列表：无 Agent，表格位置显示空态。 */
    SETTINGS_EMPTY(ConversationState.READY, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.standard();
        }

        @Override
        public SettingsSection settingsSection() {
            return SettingsSection.AGENTS;
        }

        @Override
        public boolean settingsEmpty() {
            return true;
        }
    },

    /** 设置页 · About：运行信息表 + 许可表。 */
    SETTINGS_ABOUT(ConversationState.READY, "Refactor cancel flow") {
        @Override
        public List<ConversationItem> items() {
            return ConversationFixtures.standard();
        }

        @Override
        public SettingsSection settingsSection() {
            return SettingsSection.ABOUT;
        }
    };

    /** 预览时的会话状态；NONE 时为 null。 */
    private final ConversationState state;

    /** 预览时的会话标题；NONE 时为 null。 */
    private final String title;

    /**
     * 绑定场景状态与标题。
     *
     * @param state 会话状态
     * @param title 会话标题
     */
    PreviewScenario(ConversationState state, String title) {
        this.state = state;
        this.title = title;
    }

    /**
     * 场景的消息条目。
     *
     * @return 条目列表
     */
    public abstract List<ConversationItem> items();

    /**
     * 预览时的会话状态。
     *
     * @return 状态；NONE 时为 null
     */
    public ConversationState state() {
        return state;
    }

    /**
     * 预览时的会话标题。
     *
     * @return 标题；NONE 时为 null
     */
    public String title() {
        return title;
    }

    /**
     * 预览时默认展开的抽屉页签（原型里只有 running 场景打开 Activity）。
     *
     * @return 页签；null 表示抽屉收起
     */
    public DrawerTab drawerTab() {
        return null;
    }

    /**
     * 预览时是否直接打开设置页并切到该分区。
     *
     * @return 分区；null 表示停留在聊天视图
     */
    public SettingsSection settingsSection() {
        return null;
    }

    /**
     * 预览时 Agents 页是否处于只读态（原型 {@code #settings-readonly}）。
     *
     * @return true 表示只读
     */
    public boolean settingsReadOnly() {
        return false;
    }

    /**
     * 预览时 Agents 页是否带未保存改动（原型 {@code #settings-dirty}）。
     *
     * @return true 表示有未保存改动
     */
    public boolean settingsDirty() {
        return false;
    }

    /**
     * 预览时 Agents 列表是否为空（原型 {@code #settings-empty}）。
     *
     * @return true 表示空列表
     */
    public boolean settingsEmpty() {
        return false;
    }

    /**
     * 是否启用了预览。
     *
     * @return true 表示这是真实场景而非 NONE
     */
    public boolean isActive() {
        return this != NONE;
    }

    /**
     * 按系统属性解析场景名（大小写不敏感，未知值回落到 {@link #NONE}）。
     *
     * @param value 属性值，可为 null
     * @return 场景
     */
    public static PreviewScenario fromProperty(String value) {
        if (value == null || value.isBlank()) {
            return NONE;
        }
        // 允许命令行写 settings-agents 这类连字符形式（枚举名是 SETTINGS_AGENTS）。
        String normalized = value.strip().toUpperCase(Locale.ROOT).replace('-', '_');
        for (PreviewScenario scenario : values()) {
            if (scenario.name().equals(normalized)) {
                return scenario;
            }
        }
        return NONE;
    }
}
