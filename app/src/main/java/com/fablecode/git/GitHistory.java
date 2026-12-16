package com.fablecode.git;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 提交历史：{@code git log} 的结构化结果与解析。
 *
 * <p>只读、不依赖 JavaFX。列表查询固定用 {@code -z} + {@code \u001f} 分隔字段：
 * 提交主题里出现竖线、空格、中文都不会让字段错位，也不需要处理引号。</p>
 */
public final class GitHistory {

  /** 一次读取的提交条数上限（P1 不做分页）。 */
  public static final int DEFAULT_LIMIT = 300;

  /** 字段分隔符（{@code %x1f}）。 */
  private static final char FIELD = '\u001f';

  /** 提交分隔符（{@code -z}）。 */
  private static final char RECORD = '\0';

  /** 一次查询需要的字段数：hash / 短 hash / 父提交 / 作者 / 时间 / 参考 / 主题。 */
  private static final int FIELDS = 7;

  /** {@code %D} 里的非引用装饰，出现时直接丢弃。 */
  private static final List<String> NOT_REFS = List.of("grafted", "replaced", "bisect");

  private GitHistory() {
  }

  /** 参考类型：决定界面上胶囊的色调。 */
  public enum RefKind {
    /** 当前检出的提交（{@code HEAD}）。 */
    HEAD,
    /** 本地分支。 */
    LOCAL,
    /** 远端跟踪分支。 */
    REMOTE,
    /** 标签。 */
    TAG
  }

  /**
   * 一个参考（分支 / 标签 / HEAD）。
   *
   * @param name 短名，如 {@code master} / {@code origin/master} / {@code v1.0}
   * @param kind 类型
   */
  public record Ref(String name, RefKind kind) {
  }

  /**
   * 一条提交。
   *
   * @param hash       完整哈希
   * @param shortHash  短哈希
   * @param parents    父提交（合并提交有多个；根提交为空）
   * @param author     作者名
   * @param authorTime 作者时间（epoch 秒）
   * @param refs       指向它的分支 / 标签 / HEAD
   * @param subject    主题（单行）
   */
  public record Commit(String hash, String shortHash, List<String> parents, String author,
                       long authorTime, List<Ref> refs, String subject) {

    /** 规范字段：父提交与参考可能是不可变列表，主题为空串。 */
    public Commit {
      parents = parents == null ? List.of() : List.copyOf(parents);
      refs = refs == null ? List.of() : List.copyOf(refs);
      subject = subject == null ? "" : subject;
    }

    /** 是否合并提交。 */
    public boolean merge() {
      return parents.size() > 1;
    }
  }

  /** 历史读取状态。 */
  public enum State {
    /** 读取成功；提交列表可能为空（空仓库）。 */
    OK,
    /** 目录不在 Git 仓库里。 */
    NO_REPO,
    /** 其它失败（超时、git 不可用等）。 */
    ERROR
  }

  /**
   * 一次历史读取的结果。
   *
   * @param state     状态
   * @param commits   提交（时间倒序）
   * @param truncated 是否因为达到上限而可能还有更多
   * @param error     失败原因；成功时为空串
   */
  public record Snapshot(State state, List<Commit> commits, boolean truncated, String error) {

    /** 规范字段。 */
    public Snapshot {
      state = state == null ? State.ERROR : state;
      commits = commits == null ? List.of() : List.copyOf(commits);
      error = error == null ? "" : error;
    }

    /** 目录不是 Git 仓库。 */
    public static Snapshot noRepository() {
      return new Snapshot(State.NO_REPO, List.of(), false, "");
    }

    /** 读取成功但没有任何提交。 */
    public static Snapshot empty() {
      return new Snapshot(State.OK, List.of(), false, "");
    }

    /** 是否有可显示的提交。 */
    public boolean hasCommits() {
      return state == State.OK && !commits.isEmpty();
    }
  }

  /**
   * 解析 {@code git log -z --pretty=format:...} 的输出。
   *
   * <p>容错而不是猜：字段不足的记录整条跳过；主题里混进分隔符时把多余字段重新拼回主题；
   * git 输出带的 UTF-8 BOM 和末尾换行都先去掉。</p>
   *
   * @param raw 命令输出
   * @return 提交列表；输入为空时为空列表
   */
  public static List<Commit> parse(String raw) {
    return parse(raw, Set.of(), Set.of());
  }

  /**
   * 解析 {@code git log} 输出，并用仓库的真实分支表校正参考分类。
   *
   * <p>{@code %D} 给的是短名：名为 {@code feature/login} 的本地分支也带斜杠，单看装饰文本
   * 会把它误判成远端分支。传入 {@code refs/heads} / {@code refs/remotes} 的名单后按名单判定，
   * 名单里都没有时才退回「含斜杠即远端」的旧启发式。</p>
   *
   * @param raw            命令输出
   * @param localBranches  本地分支名集合
   * @param remoteBranches 远端分支名集合（形如 {@code origin/main}）
   * @return 提交列表；输入为空时为空列表
   */
  public static List<Commit> parse(String raw, Set<String> localBranches,
                                   Set<String> remoteBranches) {
    if (raw == null || raw.isEmpty()) {
      return List.of();
    }
    String text = raw.charAt(0) == '\uFEFF' ? raw.substring(1) : raw;
    List<Commit> commits = new ArrayList<>();
    for (String record : text.split(String.valueOf(RECORD), -1)) {
      if (record.isBlank()) {
        continue;
      }
      String[] fields = record.strip().split(String.valueOf(FIELD), -1);
      if (fields.length < FIELDS) {
        continue;
      }
      String hash = fields[0].strip();
      if (hash.isEmpty()) {
        continue;
      }
      // 主题是最后一个字段：万一主题里出现分隔符，后面的片段要拼回去。
      StringBuilder subject = new StringBuilder(fields[FIELDS - 1]);
      for (int index = FIELDS; index < fields.length; index++) {
        subject.append(FIELD).append(fields[index]);
      }
      commits.add(new Commit(hash, fields[1].strip(), parseParents(fields[2]),
          fields[3].strip(), parseTime(fields[4]),
          parseRefs(fields[5], localBranches, remoteBranches),
          subject.toString().strip()));
    }
    return commits;
  }

  /**
   * 解析父提交字段（空格分隔）。
   *
   * @param value 形如 {@code 1111 2222} 的字段
   * @return 父提交哈希；根提交为空列表
   */
  static List<String> parseParents(String value) {
    if (value == null || value.isBlank()) {
      return List.of();
    }
    List<String> parents = new ArrayList<>(2);
    for (String part : value.strip().split("\\s+")) {
      if (!part.isEmpty()) {
        parents.add(part);
      }
    }
    return parents;
  }

  /**
   * 解析 {@code %D} 参考装饰。
   *
   * <p>git 输出形如 {@code HEAD -> master, origin/master, tag: v1.0}。分支名不允许空格，
   * 所以按 {@code ", "} 切分是安全的。</p>
   *
   * @param decoration 装饰字段；空串表示没有参考
   * @return 参考列表（保持 git 给的顺序）
   */
  static List<Ref> parseRefs(String decoration) {
    return parseRefs(decoration, Set.of(), Set.of());
  }

  /**
   * 解析 {@code %D} 参考装饰，带本地 / 远端分支名单用于区分含斜杠的本地分支。
   */
  static List<Ref> parseRefs(String decoration, Set<String> localBranches,
                             Set<String> remoteBranches) {
    if (decoration == null || decoration.isBlank()) {
      return List.of();
    }
    Set<String> localNames = localBranches == null ? Set.of() : localBranches;
    Set<String> remoteNames = remoteBranches == null ? Set.of() : remoteBranches;
    List<Ref> refs = new ArrayList<>(2);
    for (String raw : decoration.split(", ")) {
      String part = raw.strip();
      if (part.isEmpty() || NOT_REFS.contains(part)) {
        continue;
      }
      if (part.startsWith("tag: ")) {
        refs.add(new Ref(part.substring("tag: ".length()).strip(), RefKind.TAG));
      } else if (part.equals("HEAD")) {
        refs.add(new Ref("HEAD", RefKind.HEAD));
      } else if (part.startsWith("HEAD -> ")) {
        refs.add(new Ref("HEAD", RefKind.HEAD));
        refs.add(new Ref(part.substring("HEAD -> ".length()).strip(), RefKind.LOCAL));
      } else if (localNames.contains(part)) {
        refs.add(new Ref(part, RefKind.LOCAL));
      } else if (remoteNames.contains(part)) {
        refs.add(new Ref(part, RefKind.REMOTE));
      } else if (part.contains("/")) {
        refs.add(new Ref(part, RefKind.REMOTE));
      } else {
        refs.add(new Ref(part, RefKind.LOCAL));
      }
    }
    return refs;
  }

  /**
   * 从远端跟踪引用可达的提交 hash 集合（「已推送到某个远端」的提交）。
   *
   * <p>先把带 {@link RefKind#REMOTE} 引用的提交当种子，再沿父提交向下扩散——不在集合里的
   * 提交就是某台机器上还没推到任何远端分支的本地提交。只看传入的提交窗口：窗口外的父提交
   * 无法在本图里标出，不影响窗口内的判定。</p>
   *
   * @param commits 提交（顺序不限）
   * @return 可达的提交 hash；空输入返回空集合
   */
  public static Set<String> remoteHashes(List<Commit> commits) {
    if (commits == null || commits.isEmpty()) {
      return Set.of();
    }
    Map<String, Commit> byHash = new HashMap<>();
    for (Commit commit : commits) {
      byHash.put(commit.hash(), commit);
    }
    Set<String> reachable = new HashSet<>();
    ArrayDeque<String> queue = new ArrayDeque<>();
    for (Commit commit : commits) {
      boolean remoteTip = commit.refs().stream()
          .anyMatch(ref -> ref.kind() == RefKind.REMOTE);
      if (remoteTip && reachable.add(commit.hash())) {
        queue.add(commit.hash());
      }
    }
    while (!queue.isEmpty()) {
      Commit current = byHash.get(queue.poll());
      if (current == null) {
        continue;
      }
      for (String parent : current.parents()) {
        if (byHash.containsKey(parent) && reachable.add(parent)) {
          queue.add(parent);
        }
      }
    }
    return reachable;
  }

  /** 解析 epoch 秒；非法值退化为 0，不抛异常。 */
  private static long parseTime(String value) {
    try {
      return Long.parseLong(value.strip());
    } catch (NumberFormatException invalid) {
      return 0L;
    }
  }

  /**
   * 错误信息是否表示「这个目录不是 Git 仓库」。
   *
   * @param error git 的 stderr
   * @return true 表示不在仓库里
   */
  public static boolean isNotRepository(String error) {
    if (error == null || error.isEmpty()) {
      return false;
    }
    String lower = error.toLowerCase(Locale.ROOT);
    return lower.contains("not a git repository")
        || lower.contains("not a working tree")
        || lower.contains("outside repository");
  }

  /**
   * 错误信息是否表示「仓库还没有任何提交」。
   *
   * @param error git 的 stderr
   * @return true 表示没有 HEAD / 没有提交
   */
  public static boolean isEmptyRepository(String error) {
    if (error == null || error.isEmpty()) {
      return false;
    }
    String lower = error.toLowerCase(Locale.ROOT);
    return lower.contains("does not have any commits yet")
        || lower.contains("unknown revision or path")
        || lower.contains("bad default revision");
  }
}
