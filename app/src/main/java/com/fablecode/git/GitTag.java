package com.fablecode.git;

/**
 * 本地 tag 的只读投影（列表与操作入口用）。
 *
 * @param name       tag 名
 * @param target     指向的提交短 hash（附注 tag 已解引用到提交）
 * @param annotated  是否为附注 tag（{@code git tag -a}）
 * @param message    附注信息摘要；轻量 tag 为空串
 */
public record GitTag(String name, String target, boolean annotated, String message) {

    /** 规范字段：{@code null} 折成空串。 */
    public GitTag {
        name = name == null ? "" : name;
        target = target == null ? "" : target;
        message = message == null ? "" : message;
    }
}