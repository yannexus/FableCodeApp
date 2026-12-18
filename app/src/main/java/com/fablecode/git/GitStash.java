package com.fablecode.git;

/**
 * 一条 stash 记录（{@code git stash list} 的只读投影）。
 *
 * @param ref     引用名，如 {@code stash@{0}}
 * @param message stash 说明（Git 生成的完整一行，如 {@code WIP on main: ...}）
 */
public record GitStash(String ref, String message) {

    /** 规范字段：{@code null} 折成空串。 */
    public GitStash {
        ref = ref == null ? "" : ref;
        message = message == null ? "" : message;
    }
}