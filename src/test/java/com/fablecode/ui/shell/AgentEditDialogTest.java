package com.fablecode.ui.shell;

import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Agent 编辑弹窗的纯校验逻辑（不实例化任何 JavaFX 控件）。
 */
class AgentEditDialogTest {

    /**
     * ID 三种拒绝理由：空、形态非法、重复；编辑自身不算重复。
     */
    @Test
    void validatesId() {
        List<AgentProfile> siblings = List.of(profile("opencode"), profile("qwen"));

        assertEquals(I18nKeys.UI_AGENT_EDIT_ERROR_ID_REQUIRED,
                AgentEditDialog.checkId("  ", siblings, ""));
        assertEquals(I18nKeys.UI_AGENT_EDIT_ERROR_ID_INVALID,
                AgentEditDialog.checkId("Open Code", siblings, ""));
        assertEquals(I18nKeys.UI_AGENT_EDIT_ERROR_ID_INVALID,
                AgentEditDialog.checkId("-leading", siblings, ""));
        assertEquals(I18nKeys.UI_AGENT_EDIT_ERROR_ID_DUPLICATE,
                AgentEditDialog.checkId("qwen", siblings, "opencode"));
        // 编辑自己：siblings 已排除自身，原 id 不算冲突
        assertEquals("", AgentEditDialog.checkId("opencode", List.of(profile("qwen")), "opencode"));
        assertEquals("", AgentEditDialog.checkId("cody", siblings, ""));
    }

    /**
     * 参数按行拆：去空行、去首尾空白，行内空格原样保留（路径里可能带空格）。
     */
    @Test
    void parsesArgsByLine() {
        assertTrue(AgentEditDialog.parseArgs(null).isEmpty());
        assertTrue(AgentEditDialog.parseArgs("   \n\n ").isEmpty());

        assertEquals(List.of("acp", "--verbose"),
                AgentEditDialog.parseArgs("acp\n\n  --verbose  \n"));
        assertEquals(List.of("C:\\Program Files\\Agent\\agent.exe", "--port 8080"),
                AgentEditDialog.parseArgs("C:\\Program Files\\Agent\\agent.exe\r\n--port 8080"));
    }

    /**
     * 测试用 profile。
     */
    private static AgentProfile profile(String id) {
        return new AgentProfile(id, id, id, List.of(), true, Map.of());
    }
}
