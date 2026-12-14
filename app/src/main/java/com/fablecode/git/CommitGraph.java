package com.fablecode.git;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 提交图布局：把时间倒序的提交列表算成逐行的泳道与线段。
 *
 * <p>纯函数、不依赖 JavaFX。合并、分叉、多根、泳道压缩都在这里决定，界面只负责按行画。
 * 每行同时给出「行顶泳道」和「行底泳道」的提交哈希：上一行的行底一定等于下一行的行顶，
 * 这是跨行图形不会错位的唯一保证。</p>
 *
 * <p>线段用行内归一化纵坐标：{@code 0} 行顶、{@code 0.5} 节点中心、{@code 1} 行底。
 * 同一泳道是竖线，跨泳道是曲线；颜色跟着泳道走，节点继承所在泳道的颜色。</p>
 */
public final class CommitGraph {

  /** 泳道配色数量，与 {@code tokens.css} 的 {@code graph-1..8} 一一对应。 */
  public static final int COLOR_COUNT = 8;

  private CommitGraph() {
  }

  /**
   * 行内线段。
   *
   * @param fromLane 起点泳道
   * @param fromY    起点纵坐标（0 / 0.5 / 1）
   * @param toLane   终点泳道
   * @param toY      终点纵坐标（0 / 0.5 / 1）
   * @param color    颜色下标（0 起）
   */
  public record Segment(int fromLane, double fromY, int toLane, double toY, int color) {
  }

  /**
   * 一行。
   *
   * @param commit    提交
   * @param lane      节点所在泳道
   * @param color     节点颜色下标
   * @param merge     是否合并提交
   * @param laneCount 这一行需要的泳道数（图形列宽度按全局最大值算）
   * @param segments  行内线段
   * @param top       行顶泳道上的提交哈希（自左向右；空串表示没有对应提交）
   * @param bottom    行底泳道上的提交哈希
   */
  public record Row(GitHistory.Commit commit, int lane, int color, boolean merge, int laneCount,
                    List<Segment> segments, List<String> top, List<String> bottom) {

    /** 规范字段：线段与泳道快照不可变。 */
    public Row {
      segments = segments == null ? List.of() : List.copyOf(segments);
      top = top == null ? List.of() : List.copyOf(top);
      bottom = bottom == null ? List.of() : List.copyOf(bottom);
    }
  }

  /** 布局用的泳道槽位；引用相等即「同一条线」，不能用值相等（两条线可能同名同色）。 */
  private static final class Slot {

    /** 这条线在等的提交。 */
    private final String hash;

    /** 颜色下标。 */
    private final int color;

    private Slot(String hash, int color) {
      this.hash = hash;
      this.color = color;
    }
  }

  /**
   * 计算整张图的布局。
   *
   * @param commits 提交（时间倒序，与 {@code git log --date-order} 一致）
   * @return 与提交一一对应的行
   */
  public static List<Row> layout(List<GitHistory.Commit> commits) {
    if (commits == null || commits.isEmpty()) {
      return List.of();
    }
    Set<String> known = new HashSet<>();
    for (GitHistory.Commit commit : commits) {
      known.add(commit.hash());
    }
    Set<String> drawn = new HashSet<>();
    List<Slot> lanes = new ArrayList<>();
    List<Row> rows = new ArrayList<>(commits.size());
    for (GitHistory.Commit commit : commits) {
      rows.add(layOut(commit, lanes, known, drawn));
    }
    return rows;
  }

  /** 排一行，并把泳道推进到下一行的状态。 */
  private static Row layOut(GitHistory.Commit commit, List<Slot> lanes, Set<String> known,
                            Set<String> drawn) {
    List<Slot> before = new ArrayList<>(lanes);

    // 1) 节点泳道：已有泳道在等这个提交就接管最左那条，否则在右侧新开一条（分支尖端）。
    int nodeIndex = -1;
    for (int index = 0; index < before.size(); index++) {
      if (before.get(index).hash.equals(commit.hash())) {
        nodeIndex = index;
        break;
      }
    }
    List<Slot> after = new ArrayList<>(before.size() + 2);
    int nodeLane = -1;
    for (int index = 0; index < before.size(); index++) {
      Slot slot = before.get(index);
      if (index == nodeIndex) {
        nodeLane = after.size();
        after.add(slot);
      } else if (slot.hash.equals(commit.hash())) {
        // 多个泳道等同一个提交（合并后汇聚）：这几条线在本行收进节点，底部不再保留。
        continue;
      } else {
        after.add(slot);
      }
    }
    if (nodeIndex < 0) {
      nodeLane = after.size();
      after.add(new Slot(commit.hash(), freeColor(after)));
    }
    int color = after.get(nodeLane).color;

    // 2) 父提交：第一个父提交继承节点泳道，其余在右侧新开泳道。
    //    没取到的（浅克隆 / 超出读取上限）和已经画在上面的父提交不再占泳道，否则底部会留悬空线。
    List<String> parents = new ArrayList<>(commit.parents().size());
    for (String parent : commit.parents()) {
      if (known.contains(parent) && !drawn.contains(parent)) {
        parents.add(parent);
      }
    }
    List<Slot> parentSlots = new ArrayList<>(parents.size());
    if (parents.isEmpty()) {
      after.remove(nodeLane);
    } else {
      Slot first = new Slot(parents.get(0), color);
      after.set(nodeLane, first);
      parentSlots.add(first);
      for (int index = 1; index < parents.size(); index++) {
        Slot extra = new Slot(parents.get(index), freeColor(after));
        after.add(extra);
        parentSlots.add(extra);
      }
    }

    // 3) 线段：行顶 → （节点 | 行底），节点 → 父提交。
    List<Segment> segments = new ArrayList<>(before.size() + parentSlots.size());
    for (int index = 0; index < before.size(); index++) {
      Slot slot = before.get(index);
      if (index == nodeIndex || slot.hash.equals(commit.hash())) {
        segments.add(new Segment(index, 0, nodeLane, 0.5, slot.color));
      } else {
        int to = indexOfSame(after, slot);
        if (to >= 0) {
          segments.add(new Segment(index, 0, to, 1, slot.color));
        }
      }
    }
    for (Slot parent : parentSlots) {
      int to = indexOfSame(after, parent);
      if (to >= 0) {
        segments.add(new Segment(nodeLane, 0.5, to, 1, parent.color));
      }
    }

    int laneCount = Math.max(Math.max(before.size(), after.size()), nodeLane + 1);
    List<String> top = hashes(before);
    List<String> bottom = hashes(after);
    lanes.clear();
    lanes.addAll(after);
    drawn.add(commit.hash());
    return new Row(commit, nodeLane, color, commit.merge(), laneCount, segments, top, bottom);
  }

  /** 最左边还没被占用的颜色；全被占用时退化为按泳道数轮转（相邻线至少颜色不同）。 */
  private static int freeColor(List<Slot> lanes) {
    boolean[] used = new boolean[COLOR_COUNT];
    for (Slot lane : lanes) {
      if (lane.color >= 0 && lane.color < COLOR_COUNT) {
        used[lane.color] = true;
      }
    }
    for (int index = 0; index < COLOR_COUNT; index++) {
      if (!used[index]) {
        return index;
      }
    }
    return lanes.size() % COLOR_COUNT;
  }

  /** 按引用查泳道位置；找不到返回 -1。 */
  private static int indexOfSame(List<Slot> lanes, Slot target) {
    for (int index = 0; index < lanes.size(); index++) {
      if (lanes.get(index) == target) {
        return index;
      }
    }
    return -1;
  }

  /** 泳道上的提交快照（自上而下、自左向右）。 */
  private static List<String> hashes(List<Slot> lanes) {
    List<String> values = new ArrayList<>(lanes.size());
    for (Slot lane : lanes) {
      values.add(lane.hash);
    }
    return values;
  }

  /**
   * 整张图需要的泳道数（图形列宽度用）。
   *
   * @param rows 布局结果
   * @return 最大泳道数；空图返回 0
   */
  public static int maxLanes(List<Row> rows) {
    int max = 0;
    for (Row row : rows) {
      max = Math.max(max, row.laneCount());
    }
    return max;
  }
}
