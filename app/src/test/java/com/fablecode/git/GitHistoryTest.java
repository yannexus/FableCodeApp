package com.fablecode.git;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * 提交历史：字段解析、参考分类、容错，以及真实仓库上的命令参数。
 */
class GitHistoryTest {

  /** 临时仓库。 */
  @TempDir
  Path root;

  /** 一行的字段顺序：hash / 短 hash / 父提交 / 作者 / 时间 / 参考 / 主题。 */
  private static String row(String hash, String shortHash, String parents, String author,
                            long time, String decoration, String subject) {
    return String.join(String.valueOf('\u001f'), hash, shortHash, parents, author,
        Long.toString(time), decoration, subject);
  }

  /** 中文主题、竖线与空格都不应让字段错位。 */
  @Test
  void parsesFieldsWithoutLosingSubject() {
    String raw = row("a".repeat(40), "aaaaaaaa", "b".repeat(40), "闫某", 1_797_223_363L,
        "HEAD -> master", "修复 | 提交 图：跨行泳道");

    List<GitHistory.Commit> commits = GitHistory.parse(raw);
    assertEquals(1, commits.size());
    GitHistory.Commit commit = commits.get(0);
    assertEquals("a".repeat(40), commit.hash());
    assertEquals("aaaaaaaa", commit.shortHash());
    assertEquals(List.of("b".repeat(40)), commit.parents());
    assertEquals("闫某", commit.author());
    assertEquals(1_797_223_363L, commit.authorTime());
    assertEquals("修复 | 提交 图：跨行泳道", commit.subject());
    assertFalse(commit.merge());
  }

  /** {@code -z} 的多条记录、结尾 NUL 与 BOM 都要能吃掉。 */
  @Test
  void parsesMultipleRecordsAndTrailingSeparators() {
    String raw = "\uFEFF" + row("h1", "s1", "", "a", 3, "", "one") + '\0'
        + row("h2", "s2", "h1", "b", 2, "", "two") + '\0';
    List<GitHistory.Commit> commits = GitHistory.parse(raw);
    assertEquals(2, commits.size());
    assertEquals("one", commits.get(0).subject());
    assertEquals(List.of("h1"), commits.get(1).parents());
  }

  /** 参考分类：HEAD、本地、远端、标签；grafted 这类装饰不是参考。 */
  @Test
  void classifiesRefs() {
    List<GitHistory.Ref> refs = GitHistory.parseRefs(
        "HEAD -> master, origin/master, origin/HEAD, tag: v1.0, 中文分支");
    assertEquals(List.of(
        new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD),
        new GitHistory.Ref("master", GitHistory.RefKind.LOCAL),
        new GitHistory.Ref("origin/master", GitHistory.RefKind.REMOTE),
        new GitHistory.Ref("origin/HEAD", GitHistory.RefKind.REMOTE),
        new GitHistory.Ref("v1.0", GitHistory.RefKind.TAG),
        new GitHistory.Ref("中文分支", GitHistory.RefKind.LOCAL)), refs);

    assertTrue(GitHistory.parseRefs("").isEmpty());
    assertTrue(GitHistory.parseRefs("grafted").isEmpty());
    assertEquals(List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD)),
        GitHistory.parseRefs("HEAD"));
  }

  /** 带真实分支名单时，名字含斜杠的本地分支不能被当成远端分支。 */
  @Test
  void classifiesSlashLocalBranchWithBranchLists() {
    List<GitHistory.Ref> refs = GitHistory.parseRefs(
        "HEAD -> feature/login, feature/login, origin/main",
        java.util.Set.of("feature/login"), java.util.Set.of("origin/main"));
    assertEquals(List.of(
        new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD),
        new GitHistory.Ref("feature/login", GitHistory.RefKind.LOCAL),
        new GitHistory.Ref("feature/login", GitHistory.RefKind.LOCAL),
        new GitHistory.Ref("origin/main", GitHistory.RefKind.REMOTE)), refs);
  }

  /** 远端可达：指向 origin/main 的提交及其祖先算已推送，其余算本地未推送。 */
  @Test
  void remoteHashesMarksRemoteReachableCommits() {
    String h0 = "0".repeat(40);
    String h1 = "1".repeat(40);
    String h2 = "2".repeat(40);
    GitHistory.Commit base = new GitHistory.Commit(h0, "0000000", List.of(), "a", 1, List.of(), "base");
    GitHistory.Commit pushed = new GitHistory.Commit(h1, "1111111", List.of(h0), "a", 2,
        List.of(new GitHistory.Ref("origin/main", GitHistory.RefKind.REMOTE)), "pushed");
    GitHistory.Commit local = new GitHistory.Commit(h2, "2222222", List.of(h1), "a", 3,
        List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD)), "local");
    assertEquals(java.util.Set.of(h0, h1), GitHistory.remoteHashes(List.of(local, pushed, base)));
    assertTrue(GitHistory.remoteHashes(List.of(local, base)).isEmpty());
    assertTrue(GitHistory.remoteHashes(null).isEmpty());
  }

  /** 字段不足的脏记录整条跳过，不抛异常。 */
  @Test
  void skipsMalformedRecords() {
    String raw = "broken\u001frecord\0" + row("h1", "s1", "", "a", 1, "", "ok");
    List<GitHistory.Commit> commits = GitHistory.parse(raw);
    assertEquals(1, commits.size());
    assertEquals("ok", commits.get(0).subject());
    assertTrue(GitHistory.parse(null).isEmpty());
    assertTrue(GitHistory.parse("").isEmpty());
  }

  /** 三个提交 + 一条合并：父提交、参考、顺序与上限都要对。 */
  @Test
  @Timeout(60)
  void readsRealRepositoryHistory() throws Exception {
    initRepo();
    commitFile("base.txt", "base\n", "base");
    git("switch", "-c", "feature");
    commitFile("feature.txt", "feature\n", "feature work");
    git("switch", "main");
    commitFile("main.txt", "main\n", "main work");
    git("-c", "commit.gpgsign=false", "merge", "--no-ff", "-m", "merge feature", "feature");

    GitService service = new GitService();
    GitHistory.Snapshot snapshot = service.readHistory(root, 50);
    assertEquals(GitHistory.State.OK, snapshot.state());
    assertTrue(snapshot.error().isEmpty(), snapshot.error());
    assertEquals(4, snapshot.commits().size(), subjects(snapshot).toString());
    assertFalse(snapshot.truncated());

    GitHistory.Commit merge = snapshot.commits().get(0);
    assertEquals("merge feature", merge.subject());
    assertTrue(merge.merge(), "合并提交必须带两个父提交");
    assertEquals(2, merge.parents().size());
    assertTrue(merge.refs().stream().anyMatch(ref -> ref.kind() == GitHistory.RefKind.HEAD),
        merge.refs().toString());

    // --all 必须带上只有 feature 分支指向的那条提交。
    assertTrue(subjects(snapshot).contains("feature work"), subjects(snapshot).toString());
    // 上限生效后 truncated 为真，列表本身不超限。
    GitHistory.Snapshot capped = service.readHistory(root, 2);
    assertEquals(2, capped.commits().size());
    assertTrue(capped.truncated());
  }

  /** 刚 init、还没有提交的仓库按「空历史」处理，不是错误。 */
  @Test
  @Timeout(30)
  void emptyRepositoryIsNotAnError() throws Exception {
    initRepo();
    GitHistory.Snapshot snapshot = new GitService().readHistory(root, 10);
    assertEquals(GitHistory.State.OK, snapshot.state());
    assertTrue(snapshot.commits().isEmpty());
    assertFalse(snapshot.hasCommits());
  }

  /** 非仓库目录给出 NO_REPO，而不是把 git 的英文报错丢给界面。 */
  @Test
  @Timeout(30)
  void reportsNoRepository() {
    GitHistory.Snapshot snapshot = new GitService().readHistory(root, 10);
    assertEquals(GitHistory.State.NO_REPO, snapshot.state());
    assertTrue(snapshot.commits().isEmpty());
  }

  /** 提交列表里的主题。 */
  private static List<String> subjects(GitHistory.Snapshot snapshot) {
    List<String> values = new ArrayList<>();
    for (GitHistory.Commit commit : snapshot.commits()) {
      values.add(commit.subject());
    }
    return values;
  }

  /** 建立仓库并配置提交身份。 */
  private void initRepo() throws Exception {
    git("init", "-b", "main");
    git("config", "user.name", "History test");
    git("config", "user.email", "history@example.invalid");
  }

  /** 写文件并提交。 */
  private void commitFile(String name, String content, String message) throws Exception {
    Files.writeString(root.resolve(name), content, StandardCharsets.UTF_8);
    git("add", name);
    git("-c", "commit.gpgsign=false", "commit", "-m", message);
  }

  /** 在临时仓库里执行 git 命令。 */
  private String git(String... args) throws Exception {
    List<String> command = new ArrayList<>();
    command.add("git");
    command.addAll(List.of(args));
    Process process = new ProcessBuilder(command).directory(root.toFile())
        .redirectErrorStream(true).start();
    assertTrue(process.waitFor(20, TimeUnit.SECONDS));
    String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assertEquals(0, process.exitValue(), output);
    return output;
  }
}
