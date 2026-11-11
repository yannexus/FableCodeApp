package com.fablecode.workspace;

import java.nio.file.Path;

/** 单线程调用的扫描门禁：合并请求、工作区版本校验与关闭失效，不执行 IO。 */
public final class WorkspaceRefreshGate {
    /** 当前工作区及版本。 */
    private Path root;
    private long generation;
    /** 扫描中最多保留一次手动补刷；定时 tick 不追加任务。 */
    private boolean running;
    private boolean pending;
    private boolean closed;

    /** 本次扫描身份；完成时必须回传原票据。 */
    public record Ticket(Path root, long generation) {}

    /** 切换目录立即使旧扫描失效；相同目录不增加版本。 */
    public void switchRoot(Path value) {
        if (java.util.Objects.equals(root, value)) return;
        root = value;
        generation++;
        pending = running;
    }

    /** 申请扫描；扫描中手动请求合并一次，定时请求直接跳过。 */
    public Ticket request(boolean manual) {
        if (closed || root == null) return null;
        if (running) {
            pending |= manual;
            return null;
        }
        running = true;
        pending = false;
        return new Ticket(root, generation);
    }

    /** 判断结果是否属于当前工作区且尚未关闭。 */
    public boolean accepts(Ticket ticket) {
        return !closed && ticket.generation() == generation && ticket.root().equals(root);
    }

    /** 结束当前扫描；返回是否应立即扫描最新目录一次。 */
    public boolean complete() {
        running = false;
        boolean retry = pending && !closed;
        pending = false;
        return retry;
    }

    /** 关闭后所有在途结果失效，禁止补刷。 */
    public void close() {
        closed = true;
        pending = false;
        generation++;
    }
}
