package com.fablecode.acp;

import com.fablecode.agent.AgentProfile;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 启动环境变量的厂商适配：CodeBuddy 默认关闭交互工具延迟加载。 */
class AcpLaunchEnvironmentTest {

    @Test
    void codeBuddyGetsDeferDisabledByDefault() {
        AgentProfile profile = new AgentProfile(
                "codebuddy", "CodeBuddy", "codebuddy", List.of("--acp"), true, Map.of());
        Map<String, String> env = AcpClient.environmentFor(profile);
        assertEquals("false", env.get("CODEBUDDY_DEFER_TOOL_LOADING"));
    }

    @Test
    void userValueWins() {
        AgentProfile profile = new AgentProfile(
                "codebuddy", "CodeBuddy", "codebuddy", List.of("--acp"), true,
                Map.of("CODEBUDDY_DEFER_TOOL_LOADING", "true"));
        assertEquals("true", AcpClient.environmentFor(profile).get("CODEBUDDY_DEFER_TOOL_LOADING"));
    }

    @Test
    void otherAgentsUntouched() {
        AgentProfile profile = new AgentProfile(
                "opencode", "OpenCode", "opencode", List.of("acp"), true, Map.of());
        Map<String, String> env = AcpClient.environmentFor(profile);
        assertFalse(env.containsKey("CODEBUDDY_DEFER_TOOL_LOADING"));
        assertTrue(env.isEmpty());
    }
}
