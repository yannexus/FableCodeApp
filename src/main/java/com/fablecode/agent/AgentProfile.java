package com.fablecode.agent;

import java.util.List;
import java.util.Map;

/**
 * 单个 Agent 的启动定义。
 *
 * <p>对应 {@code acp/acp.json} 的 {@code agents[]} 条目。{@code command} 与 {@code args}
 * 是 FableCode 应用层字段，不是 ACP 协议标准。</p>
 *
 * @param id          唯一标识，供 {@code settings.json} 的 {@code activeAgent} 引用
 * @param displayName UI 显示名，缺失时回退 {@code id}
 * @param command     可执行文件名或绝对路径
 * @param args        启动参数数组
 * @param enabled     是否启用；缺失时按启用处理
 * @param env         追加环境变量；不得存放密钥
 */
public record AgentProfile(
        String id,
        String displayName,
        String command,
        List<String> args,
        Boolean enabled,
        Map<String, String> env) {

    /**
     * 归一化可选集合与显示名，避免下游出现 null。
     */
    public AgentProfile {
        args = args == null ? List.of() : List.copyOf(args);
        env = env == null ? Map.of() : Map.copyOf(env);
        displayName = displayName == null || displayName.isBlank() ? id : displayName;
    }

    /**
     * 是否启用；配置缺失时默认启用。
     *
     * @return {@code true} 表示启用
     */
    public boolean isEnabled() {
        return enabled == null || enabled;
    }
}
