package com.fablecode.acp;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.runtime.PlatformCommandResolver;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 认证辅助：终端型认证方式的启动参数解析，以及 auth_required 声明回退选择。
 *
 * <p>纯解析函数不读写 {@code AcpSessionService} 的状态；认证门记录、连接保留与
 * 自动续跑仍由服务在状态锁与 worker 上处理。</p>
 */
final class AcpAuthSupport {

    /** 工具类禁止实例化。 */
    private AcpAuthSupport() {
    }

    /**
     * 终端型认证方式的完整启动参数（Agent 原命令 + 原 args + 方式 args，叠加两层 env）。
     *
     * @param config           当前 Agent 配置
     * @param preferredAgentId 用户选定的 Agent id；空串表示默认
     * @param method           认证方式（必须为 terminal 型）
     * @param workingDirectory 工作目录来源；在构造结果时读取以保持原有 volatile 读取时机
     * @return 启动参数；Agent 不可用时为 null
     */
    static AcpSessionService.TerminalAuthSpec terminalAuthSpec(
            AcpConfig config, String preferredAgentId, AcpAuthMethod method,
            Supplier<Path> workingDirectory) {
        AgentProfile agent = config.findAgent(preferredAgentId).filter(AgentProfile::isEnabled)
                .or(() -> config.selectAgent()).orElse(null);
        if (agent == null || agent.command() == null || agent.command().isBlank()) {
            return null;
        }
        List<String> args = new ArrayList<>(agent.args() == null ? List.of() : agent.args());
        args.addAll(method.args());
        Map<String, String> environment = new LinkedHashMap<>(AcpClient.environmentFor(agent));
        environment.putAll(method.env());
        List<String> command = PlatformCommandResolver.resolve(agent.command(), args);
        return new AcpSessionService.TerminalAuthSpec(command, environment, workingDirectory.get());
    }

    /**
     * 从已声明的缓存 / initialize 结果里回退选择认证方式。
     *
     * @param cached           最近一次声明的认证方式
     * @param initializeResult 握手结果
     * @return 认证方式；都没有时为空列表
     */
    static List<AcpAuthMethod> methodsFromDeclarations(
            List<AcpAuthMethod> cached, AcpInitializeResult initializeResult) {
        if (!cached.isEmpty()) {
            return cached;
        }
        return initializeResult == null ? List.of() : initializeResult.parsedAuthMethods();
    }

    /**
     * 错误 data 未给出认证方式时，是否存在已声明的认证方式可用于判定登录门。
     *
     * @param cached           最近一次声明的认证方式
     * @param initializeResult 握手结果
     * @return true 表示至少有一处声明了认证方式
     */
    static boolean hasDeclaredAuthMethods(
            List<AcpAuthMethod> cached, AcpInitializeResult initializeResult) {
        if (!cached.isEmpty()) {
            return true;
        }
        return initializeResult != null && !initializeResult.parsedAuthMethods().isEmpty();
    }
}
