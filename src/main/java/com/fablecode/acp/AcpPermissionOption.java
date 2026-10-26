package com.fablecode.acp;

import java.util.List;
import java.util.Objects;

/**
 * 权限请求中的一个可选项。
 *
 * @param optionId 选项 ID，响应时原样回传
 * @param name     展示名称（Agent 原文，不翻译）
 * @param kind     选项类型：allow_once / allow_always / reject_once / reject_always
 */
public record AcpPermissionOption(String optionId, String name, String kind) {

    /**
     * 归一化必填字段。
     */
    public AcpPermissionOption {
        Objects.requireNonNull(optionId, "optionId");
        name = name == null ? "" : name;
        kind = kind == null ? "" : kind;
    }
}
