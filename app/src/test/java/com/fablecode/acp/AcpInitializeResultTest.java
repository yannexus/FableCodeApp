package com.fablecode.acp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ACP 握手结果里的附件能力判定。 */
class AcpInitializeResultTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** doubao 对 {@code resource_link} 有工作区与客户端代读两道限制，界面按「不支持」处理。 */
    @Test
    void doubaoDoesNotAcceptFileReferences() throws Exception {
        AcpInitializeResult result = result("doubao", "{}");

        assertFalse(result.supportsFileReferences());
        assertFalse(result.supportsImagePrompt(), "doubao 也不声明 image");
    }

    /** 其它 Agent 仍走 baseline 的 resource_link，不额外收紧。 */
    @Test
    void otherAgentsKeepFileReferences() throws Exception {
        assertTrue(result("opencode", "{}").supportsFileReferences());
        assertTrue(result("codex", "{}").supportsFileReferences());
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
