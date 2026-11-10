package com.fablecode.workspace;

/**
 * 工作区里的一个文件。
 *
 * @param path 相对项目根目录的路径（{@code /} 分隔）
 * @param mark Git 变更标记：{@code M} / {@code A} / {@code D} / {@code U}，空串表示没有变更
 */
public record WorkspaceFile(String path, String mark) {

    /**
     * 规范化字段。
     */
    public WorkspaceFile {
        path = path == null ? "" : path.replace('\\', '/');
        while (path.startsWith("/")) {
            path = path.substring(1);
        }
        mark = mark == null ? "" : mark;
    }
}
