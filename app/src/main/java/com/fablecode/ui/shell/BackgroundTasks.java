package com.fablecode.ui.shell;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台任务注册表（只在 JavaFX 线程访问）。
 *
 * <p>把工作区扫描、Git 写操作、分支切换这类「用户可感知的异步工作」登记到一处，
 * 供状态栏显示当前最高优先级的任务与总数。任务按调用方给的 id 去重：同一 id 重复
 * {@link #begin} 只更新文案，{@link #end} 幂等。</p>
 *
 * <p>优先级数值越小越靠前：分支切换 &gt; Git 写操作 &gt; 会话恢复 &gt; 工作区扫描。
 * 同优先级按登记先后取最早的一项。</p>
 */
public final class BackgroundTasks {

    /** 分支切换优先级。 */
    public static final int PRIORITY_BRANCH_SWITCH = 0;

    /** Git 写操作（同步 / 回滚删除）优先级。 */
    public static final int PRIORITY_GIT_WRITE = 1;

    /** 会话恢复 / Agent 启动优先级。 */
    public static final int PRIORITY_SESSION_CONNECT = 2;

    /** 工作区扫描优先级。 */
    public static final int PRIORITY_WORKSPACE_SCAN = 3;

    /**
     * 一条进行中的任务。
     *
     * @param id       任务 id
     * @param priority 优先级（越小越靠前）
     * @param labelKey 状态栏文案的 i18n key
     */
    public record Task(String id, int priority, String labelKey) {
    }

    /** 进行中的任务：id → 任务。插入顺序即登记顺序。 */
    private final Map<String, Task> active = new LinkedHashMap<>();

    /** 变化回调。 */
    private Runnable onChange = () -> {
    };

    /**
     * 登记一个任务；同一 id 已存在时只更新优先级与文案。
     *
     * @param id       任务 id（同一类任务用固定 id 去重）
     * @param priority 优先级（越小越靠前）
     * @param labelKey 状态栏文案的 i18n key
     */
    public void begin(String id, int priority, String labelKey) {
        if (id == null || id.isBlank() || labelKey == null || labelKey.isBlank()) {
            return;
        }
        active.put(id, new Task(id, priority, labelKey));
        onChange.run();
    }

    /**
     * 结束一个任务（幂等）。
     *
     * @param id 任务 id
     */
    public void end(String id) {
        if (id == null || active.remove(id) == null) {
            return;
        }
        onChange.run();
    }

    /**
     * 当前最高优先级的任务（同优先级取先登记的）。
     *
     * @return 任务；没有进行中的任务时为 {@code null}
     */
    public Task top() {
        Task best = null;
        for (Task task : active.values()) {
            if (best == null || task.priority() < best.priority()) {
                best = task;
            }
        }
        return best;
    }

    /**
     * 进行中的任务数。
     *
     * @return 数量
     */
    public int count() {
        return active.size();
    }

    /**
     * 是否没有进行中的任务。
     *
     * @return true 表示空闲
     */
    public boolean isEmpty() {
        return active.isEmpty();
    }

    /**
     * 设置变化回调。
     *
     * @param handler 回调；null 表示清空
     */
    public void setOnChange(Runnable handler) {
        onChange = handler == null ? () -> {
        } : handler;
    }

    /**
     * 当前任务快照（供测试断言）。
     *
     * @return 按登记顺序的任务列表
     */
    List<Task> snapshot() {
        return new ArrayList<>(active.values());
    }
}
