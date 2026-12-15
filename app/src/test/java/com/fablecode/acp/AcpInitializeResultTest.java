package com.fablecode.acp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ACP 握手结果里的附件能力判定。 */
class AcpInitializeResultTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** doubao 现在可收文件引用（客户端已实现代读），但仍要求文件落在会话工作目录内。 */
    @Test
    void doubaoAcceptsFileReferencesButRequiresWorkspaceFiles() throws Exception {
        AcpInitializeResult result = result("doubao", "{}");

        assertTrue(result.supportsFileReferences());
        assertTrue(result.requiresCwdOnlyFileReferences());
        assertFalse(result.supportsImagePrompt(), "doubao 也不声明 image");
    }

    /** 其它 Agent 仍走 baseline 的 resource_link，不额外收紧。 */
    @Test
    void otherAgentsKeepFileReferences() throws Exception {
        assertTrue(result("opencode", "{}").supportsFileReferences());
        assertTrue(result("codex", "{}").supportsFileReferences());
        assertFalse(result("opencode", "{}").requiresCwdOnlyFileReferences());
    }

    /** 图片能力只看 {@code promptCapabilities.image}，与文件引用互不影响。 */
    @Test
    void imageCapabilityStaysIndependent() throws Exception {
        AcpInitializeResult result = result("opencode",
                "{\"promptCapabilities\":{\"image\":true}}");

        assertTrue(result.supportsImagePrompt());
        assertTrue(result.supportsFileReferences());
    }

    private static AcpInitializeResult result(String agentName, String capabilities) throws Exception {
        return new AcpInitializeResult(1, MAPPER.readTree(capabilities),
                new AcpAgentInfo(agentName, "", ""), MAPPER.createArrayNode(), MAPPER.createObjectNode());
    }
}
