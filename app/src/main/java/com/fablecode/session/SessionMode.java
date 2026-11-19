package com.fablecode.session;

/**
 * Agent 声明的会话模式，供输入器选择器展示；名称与说明保持 Agent 原文。
 *
 * @param id 模式 ID，切换时原样回传
 * @param name 展示名称
 * @param description 模式说明
 */
public record SessionMode(String id, String name, String description) {
    /** 规范化可选说明，不按 ID 推断授权语义。 */
    public SessionMode {
        id = id == null ? "" : id;
        name = name == null || name.isBlank() ? id : name;
        description = description == null ? "" : description;
    }
}
