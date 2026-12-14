package com.fablecode.git;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 提交图布局：线性、分叉合并、章鱼合并、多根、泳道压缩与跨行连续性。
 */
class CommitGraphTest {

  /** 造一条提交（父提交按顺序）。 */
  private static GitHistory.Commit c(String hash, String... parents) {
    return new GitHistory.Commit(hash, hash.substring(0, Math.min(7, hash.length())),
        List.of(parents), "author", 1L, List.of(), "subject " + hash);
  }

  /** 线性历史：一根泳道，节点在每行中间，首行没有顶部线段。 */
  @Test
  void laysOutLinearHistoryOnOneLane() {
    List<CommitGraph.Row> rows = CommitGraph.layout(List.of(c("c3", "c2"), c("c2", "c1"), c("c1")));
    assertEquals(3, rows.size());
    for (CommitGraph.Row row : rows) {
      assertEquals(0, row.lane(), "线性历史只占第 0 根泳道");
      assertEquals(1, row.laneCount());
      assertFalse(row.merge());
    }
    assertTrue(rows.get(0).top().isEmpty(), "分支尖端上方没有线");
    assertEquals(List.of("c2"), rows.get(0).bottom());
    assertEquals(List.of("c2"), rows.get(1).top());
    assertEquals(List.of("c1"), rows.get(1).bottom());
    assertEquals(List.of("c1"), rows.get(2).top());
    assertTrue(rows.get(2).bottom().isEmpty(), "根提交下方不再有线");
    // 首行只有「节点 → 第一父提交」一段；中间行是「顶部 → 节点」+「节点 → 底部」。
    assertEquals(1, rows.get(0).segments().size());
    assertEquals(2, rows.get(1).segments().size());
    assertEquals(1, rows.get(2).segments().size());
  }

  /** 分叉 + 合并：合并提交开第二根泳道，两条线最后在一个提交上汇聚。 */
  @Test
  void laysOutForkAndMerge() {
    List<GitHistory.Commit> commits = List.of(
        c("m", "a", "b"),
        c("b", "base"),
        c("a", "base"),
        c("base"));
    List<CommitGraph.Row> rows = CommitGraph.layout(commits);

    CommitGraph.Row merge = rows.get(0);
    assertTrue(merge.merge());
    assertEquals(0, merge.lane());
    assertEquals(2, merge.laneCount());
    assertEquals(List.of("a", "b"), merge.bottom(), "第一父提交留在原泳道，第二父提交开新泳道");

    // b 在右侧泳道 1 上，父提交 base 仍在泳道 1。
    assertEquals(1, rows.get(1).lane());
    assertEquals(List.of("a", "base"), rows.get(1).bottom());

    // 两条线现在都在等 base：底部出现两条同名泳道。
    assertEquals(List.of("base", "base"), rows.get(2).bottom());

    // base 汇聚：右侧那条泳道以斜线收进节点，根提交把泳道清空。
    CommitGraph.Row base = rows.get(3);
    assertEquals(0, base.lane());
    assertTrue(base.bottom().isEmpty());
    assertEquals(2, base.laneCount());
    boolean converging = base.segments().stream()
        .anyMatch(seg -> seg.fromLane() == 1 && seg.toLane() == 0 && seg.fromY() == 0
            && seg.toY() == 0.5);
    assertTrue(converging, "汇聚的第二条泳道必须画到节点中心：" + base.segments());
  }

  /** 章鱼合并（三个父提交）：右侧新开两根泳道，节点颜色由第一父提交继承。 */
  @Test
  void laysOutOctopusMerge() {
    List<CommitGraph.Row> rows = CommitGraph.layout(List.of(c("o", "p1", "p2", "p3"), c("p1"),
        c("p2"), c("p3")));
    CommitGraph.Row octopus = rows.get(0);
    assertEquals(3, octopus.laneCount());
    assertEquals(List.of("p1", "p2", "p3"), octopus.bottom());
    assertEquals(3, octopus.segments().size(), "节点到三个父提交各一段");
    for (CommitGraph.Segment segment : octopus.segments()) {
      assertEquals(0, segment.fromLane());
      assertEquals(0.5, segment.fromY());
      assertEquals(1, segment.toY());
      assertEquals(octopus.lane(), segment.fromLane());
    }
    // 第一父提交继承节点颜色，其余两根泳道颜色互不相同。
    assertEquals(octopus.color(), octopus.segments().get(0).color());
    assertTrue(octopus.segments().get(1).color() != octopus.segments().get(2).color());
  }

  /** 两个无共同祖先的根：一根线结束时右侧泳道整体左移，靠行内斜线衔接。 */
  @Test
  void compactsLanesWhenBranchEnds() {
    List<GitHistory.Commit> commits = List.of(
        c("m", "x", "y"),
        c("x", "rx"),
        c("y", "ry"),
        c("rx"),
        c("ry"));
    List<CommitGraph.Row> rows = CommitGraph.layout(commits);
    boolean shifted = rows.stream()
        .flatMap(row -> row.segments().stream())
        .anyMatch(seg -> seg.fromY() == 0 && seg.toY() == 1 && seg.fromLane() != seg.toLane());
    assertTrue(shifted, "泳道左移必须落在行内斜线上");
    assertEquals(List.of("ry"), rows.get(3).bottom(), "rx 根提交把泳道让给右侧的 ry");
    assertEquals(List.of("ry"), rows.get(4).top());
  }

  /** 浅克隆 / 超出读取上限的父提交不在列表里：不能留一条永远悬空的线。 */
  @Test
  void skipsParentsOutsideTheFetchedWindow() {
    List<CommitGraph.Row> rows = CommitGraph.layout(List.of(
        c("tip", "gone"), c("gone")));
    // tip 的父提交 gone 在列表里，会被接上；换成完全不可见的父提交则应被跳过。
    List<CommitGraph.Row> shallow = CommitGraph.layout(List.of(c("tip", "missing")));
    assertTrue(shallow.get(0).bottom().isEmpty(), "取不到的父提交不再占泳道");
    assertFalse(rows.isEmpty());
  }

  /** 上一行的底部必须等于下一行的顶部：跨行图形不错位的唯一保证。 */
  @Test
  void keepsLaneContinuityAcrossRows() {
    List<GitHistory.Commit> commits = List.of(
        c("h1", "h2", "h3"),
        c("h2", "h4"),
        c("h3", "h4"),
        c("h4", "h5"),
        c("h5"),
        c("h6", "h4"));
    List<CommitGraph.Row> rows = CommitGraph.layout(commits);
    for (int index = 0; index + 1 < rows.size(); index++) {
      assertEquals(rows.get(index).bottom(), rows.get(index + 1).top(),
          "第 " + index + " 行底部与下一行顶部不一致");
    }
  }

  /** 每个线段的端点都在本行泳道范围内，节点也落在范围内。 */
  @Test
  void neverDrawsOutsideLaneCount() {
    List<GitHistory.Commit> commits = new ArrayList<>();
    commits.add(c("a1", "a2", "b1"));
    commits.add(c("b1", "b2"));
    commits.add(c("a2", "b2"));
    commits.add(c("b2", "root"));
    commits.add(c("root"));
    List<CommitGraph.Row> rows = CommitGraph.layout(commits);
    for (CommitGraph.Row row : rows) {
      assertTrue(row.lane() >= 0, "节点必须有泳道");
      assertTrue(row.lane() < row.laneCount(), "节点泳道越界：" + row);
      for (CommitGraph.Segment segment : row.segments()) {
        assertTrue(segment.fromLane() >= 0 && segment.fromLane() < row.laneCount(),
            "线段起点越界：" + segment);
        assertTrue(segment.toLane() >= 0 && segment.toLane() < row.laneCount(),
            "线段终点越界：" + segment);
        assertTrue(segment.color() >= 0 && segment.color() < CommitGraph.COLOR_COUNT,
            "颜色下标越界：" + segment);
      }
    }
    assertEquals(CommitGraph.maxLanes(rows), 2);
  }

  /** 同一条泳道上的线颜色跨行不变。 */
  @Test
  void keepsColorStableAlongALane() {
    List<CommitGraph.Row> rows = CommitGraph.layout(List.of(
        c("m", "a", "b"), c("a", "base"), c("b", "base"), c("base")));
    List<CommitGraph.Segment> bLine = new ArrayList<>();
    for (CommitGraph.Row row : rows) {
      for (CommitGraph.Segment segment : row.segments()) {
        if (segment.fromLane() == 1 && segment.fromY() == 0) {
          bLine.add(segment);
        }
      }
    }
    assertEquals(3, bLine.size(), "泳道 1 上的直通 / 节点 / 汇聚线段：" + bLine);
    for (CommitGraph.Segment segment : bLine) {
      assertEquals(1, segment.color(), "同一条线的颜色必须一致：" + segment);
    }
  }

  /** 空输入不抛异常。 */
  @Test
  void handlesEmptyInput() {
    assertTrue(CommitGraph.layout(List.of()).isEmpty());
    assertTrue(CommitGraph.layout(null).isEmpty());
    assertEquals(0, CommitGraph.maxLanes(List.of()));
  }
}
