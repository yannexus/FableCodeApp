package com.fablecode.acp;

import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.agent.AgentProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 进程提前退出路径测试：Agent 未完成握手即退出时，请求必须失败而不是无限等待。
 */
class AcpEarlyExitTest {

    /** 临时工作目录。 */
    @TempDir
    Path tempDir;

    /**
     * 假 Agent 立即退出时，{@code initialize} 以传输层错误结束。
     *
     * @throws Exception 启动失败
     */
    @Test
    void initializeFailsWhenAgentExitsEarly() throws Exception {
        Path testClasses = Path.of(FakeAcpAgent.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI());
        String javaExecutable = Path.of(System.getProperty("java.home"), "bin",
                isWindows() ? "java.exe" : "java").toString();
        AgentProfile profile = new AgentProfile(
                "fake-exit",
                "Fake Exit Agent",
                javaExecutable,
                List.of("-cp", testClasses.toString(), FakeAcpAgent.class.getName(), "exit"),
                true,
                Map.of());

        try (AcpClient client = AcpClient.launch(profile, tempDir, update -> {
        })) {
            AcpRequestException failure = assertThrows(AcpRequestException.class, client::initialize);
            assertEquals(-1, failure.code(), "transport error code");
            assertTrue(failure.getMessage().contains("ACP connection closed")
                            || failure.getMessage().contains("failed to write request"),
                    failure.getMessage());
        }
    }

    /**
     * 当前平台是否为 Windows。
     *
     * @return Windows 为 {@code true}
     */
    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
