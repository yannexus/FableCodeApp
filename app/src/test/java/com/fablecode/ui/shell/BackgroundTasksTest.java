package com.fablecode.ui.shell;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 后台任务注册表：优先级、去重、计数与变化回调。 */
class BackgroundTasksTest {

  /** 登记 / 结束维护活动集合与计数。 */
  @Test
  void beginAndEndTrackActiveTasks() {
    BackgroundTasks tasks = new BackgroundTasks();
    assertTrue(tasks.isEmpty());
    assertNull(tasks.top());

    tasks.begin("scan", BackgroundTasks.PRIORITY_WORKSPACE_SCAN, "ui.status.task.scanning");
    assertFalse(tasks.isEmpty());
    assertEquals(1, tasks.count());
    assertEquals("scan", tasks.top().id());

    tasks.end("scan");
    assertTrue(tasks.isEmpty());
    assertEquals(0, tasks.count());
    assertNull(tasks.top());
  }

  /** 分支切换 > Git 写操作 > 工作区扫描。 */
  @Test
  void highestPriorityTaskWins() {
    BackgroundTasks tasks = new BackgroundTasks();
    tasks.begin("scan", BackgroundTasks.PRIORITY_WORKSPACE_SCAN, "scan");
    tasks.begin("git", BackgroundTasks.PRIORITY_GIT_WRITE, "git");
    assertEquals("git", tasks.top().id(), "git write should outrank workspace scan");

    tasks.begin("branch", BackgroundTasks.PRIORITY_BRANCH_SWITCH, "branch");
    assertEquals("branch", tasks.top().id(), "branch switch should outrank git write");
    assertEquals(3, tasks.count());
  }

  /** 同一 id 重复 begin 只更新文案，不重复计数。 */
  @Test
  void sameIdUpdatesInsteadOfDuplicating() {
    BackgroundTasks tasks = new BackgroundTasks();
    tasks.begin("git", BackgroundTasks.PRIORITY_GIT_WRITE, "fetch");
    tasks.begin("git", BackgroundTasks.PRIORITY_GIT_WRITE, "push");
    assertEquals(1, tasks.count());
    assertEquals("push", tasks.top().labelKey());
  }

  /** end 幂等；只有真正移除时才触发变化回调。 */
  @Test
  void endIsIdempotentAndNotifiesOnlyWhenRemoved() {
    BackgroundTasks tasks = new BackgroundTasks();
    List<Integer> counts = new ArrayList<>();
    tasks.setOnChange(() -> counts.add(tasks.count()));

    tasks.begin("scan", BackgroundTasks.PRIORITY_WORKSPACE_SCAN, "scan");
    tasks.end("scan");
    tasks.end("scan");
    tasks.end("missing");

    assertEquals(List.of(1, 0), counts,
        "each begin/end should notify once; repeated end must not");
  }

  /** 同优先级按登记顺序取最早的一项。 */
  @Test
  void samePriorityKeepsInsertionOrder() {
    BackgroundTasks tasks = new BackgroundTasks();
    tasks.begin("a", BackgroundTasks.PRIORITY_WORKSPACE_SCAN, "a");
    tasks.begin("b", BackgroundTasks.PRIORITY_WORKSPACE_SCAN, "b");
    assertEquals("a", tasks.top().id());
  }

  /** 空 id / 空文案被忽略，不会产生幽灵任务。 */
  @Test
  void blankIdOrLabelIsIgnored() {
    BackgroundTasks tasks = new BackgroundTasks();
    tasks.begin("", BackgroundTasks.PRIORITY_WORKSPACE_SCAN, "scan");
    tasks.begin("scan", BackgroundTasks.PRIORITY_WORKSPACE_SCAN, "");
    assertTrue(tasks.isEmpty());
  }
}
