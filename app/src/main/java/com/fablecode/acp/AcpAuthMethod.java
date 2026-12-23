package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ACP 认证方式（{@code initialize.authMethods} 与 auth_required 错误 {@code data} 里的条目）。
 *
 * <p>{@code terminal=true} 表示该方式需要在交互式终端启动登录：客户端不得调用
 * {@code authenticate}，而是以“Agent 启动命令 + Agent 参数 + 本方式 args”启动终端，
 * 并叠加本方式 env，退出码 0 视为登录成功（ACP {@code clientCapabilities.auth.terminal} 扩展）。
 * 其它方式通过 {@code authenticate({ methodId })} 由 Agent 自己完成登录。</p>
 *
 * @param id          协议 methodId，原样回传，不翻译
 * @param name        展示名（Agent 原文，可为空时回退 id）
 * @param description 说明（Agent 原文，可为空串）
 * @param terminal    是否为终端型登录方式
 * @param args        终端型登录追加参数
 * @param env         终端型登录追加环境变量
 */
public record AcpAuthMethod(
        String id,
        String name,
        String description,
        boolean terminal,
        List<String> args,
        Map<String, String> env) {

    /**
     * 规范化字段，避免 null 进入服务层与界面。
     */
    public AcpAuthMethod {
        id = id == null ? "" : id.trim();
        name = name == null || name.isBlank() ? id : name.trim();
        description = description == null ? "" : description.trim();
        args = args == null ? List.of() : List.copyOf(args);
        env = env == null ? Map.of() : Map.copyOf(env);
    }

    /**
     * 解析 {@code authMethods} 数组。
     *
     * <p>宽容解析：忽略非对象项与缺少 {@code id} 的项；某一条目损坏不影响其余方式展示。
     * 未知 {@code type} 一律按 Agent 认证方式处理。</p>
     *
     * @param array authMethods 原始 JSON；可为 null / 非数组
     * @return 认证方式列表；没有有效项时为空列表
     */
    public static List<AcpAuthMethod> parseList(JsonNode array) {
        if (array == null || !array.isArray()) {
            return List.of();
        }
        List<AcpAuthMethod> methods = new ArrayList<>();
        for (JsonNode node : array) {
            if (node == null || !node.isObject()) {
                continue;
            }
            String id = node.path("id").asText("").trim();
            if (id.isEmpty()) {
                continue;
            }
            List<String> args = new ArrayList<>();
            JsonNode argsNode = node.path("args");
            if (argsNode.isArray()) {
                for (JsonNode arg : argsNode) {
                    if (arg != null && !arg.isNull()) {
                        args.add(arg.asText(""));
                    }
                }
            }
            Map<String, String> env = new LinkedHashMap<>();
            JsonNode envNode = node.path("env");
            if (envNode.isObject()) {
                envNode.fields().forEachRemaining(entry -> {
                    if (entry.getValue() != null && !entry.getValue().isNull()) {
                        env.put(entry.getKey(), entry.getValue().asText(""));
                    }
                });
            }
            boolean terminal = "terminal".equalsIgnoreCase(node.path("type").asText(""));
            methods.add(new AcpAuthMethod(id, node.path("name").asText(""),
                    node.path("description").asText(""), terminal, args, env));
        }
        return List.copyOf(methods);
    }

    /**
     * 从 auth_required 错误 {@code data} 中提取认证方式。
     *
     * <p>兼容两种形状：{@code data.authMethods} 与 {@code data} 本身为数组。</p>
     *
     * @param data 错误 data；可为 null
     * @return 认证方式列表
     */
    public static List<AcpAuthMethod> fromErrorData(JsonNode data) {
        if (data == null || data.isNull()) {
            return List.of();
        }
        if (data.isArray()) {
            return parseList(data);
        }
        return parseList(data.path("authMethods"));
    }
}