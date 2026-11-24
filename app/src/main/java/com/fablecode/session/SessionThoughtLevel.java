package com.fablecode.session;

/**
 * Agent 为当前模型声明的思考强度（ACP {@code category=thought_level}）。
 *
 * <p>
 * 值与名称保持 Agent 原文，不回传本地枚举；{@code default} 是 Agent 提供的普通档位，
 * 不表示「清空」。
 * </p>
 *
 * @param value       切换时原样回传的值
 * @param name        展示名称
 * @param description 可选说明；Agent 未提供时为空串
 */
public record SessionThoughtLevel(String value, String name, String description) {

    /** 规范化字段，避免上层判空。 */
    public SessionThoughtLevel {
        value = value == null ? "" : value;
        name = name == null || name.isBlank() ? value : name;
        description = description == null ? "" : description;
    }
}