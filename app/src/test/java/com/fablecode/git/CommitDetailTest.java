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
 * 提交详情：正文、变更文件（状态 / ± 行数）、提交内单文件 diff，以及对 hash 的形态校验。
 */
class CommitDetailTest {

    /** 临时仓库。 */
    @TempDir
    Path root;

    /** 两段输出按下标对齐：状态字母来自 name-status，行数来自 numstat。 */
    @Test
    void parsesStatusAndCountsInOrder() {
        String names = "M\ta.txt\n"
            + "A\tb.txt\n"
            + "D\tc.txt\n"
            + "R100\told/d.txt\tnew/d.txt\n";
        String stats = "12\t3\ta.txt\n"
            + "5\t0\tb.txt\n"
            + "0\t40\tc.txt\n"
            + "0\t0\told/d.txt => new/d.txt\n";

        List<CommitDetail.FileChange> files = GitService.parseFileChanges(names, stats);

        assertEquals(4, files.size());
        assertEquals("M", files.get(0).status());
        assertEquals("a.txt", files.get(0).path());
        assertEquals(12, files.get(0).additions());
        assertEquals(3, files.get(0).deletions());
        assertFalse(files.get(0).binary());
        assertEquals("A", files.get(1).status());
        assertEquals("D", files.get(2).status());
        // 重命名取新路径；numstat 的路径形态（old => new）不同也不影响按下标对齐。
        assertEquals("R", files.get(3).status());
        assertEquals("new/d.txt", files.get(3).path());
        assertTrue(files.get(3).renamed());
        assertEquals(0, files.get(3).additions());
        assertFalse(files.get(3).binary());
    }

    /** 二进制文件的行数是 {@code -}，按 -1 处理并标记为二进制。 */
    @Test
    void marksBinaryWhenCountsAreDashes() {
        List<CommitDetail.FileChange> files =
            GitService.parseFileChanges("A\tblob.bin\n", "-\t-\tblob.bin\n");
        assertEquals(1, files.size());
        assertEquals("blob.bin", files.get(0).path());
        assertTrue(files.get(0).binary());
    }

    /** 没有 numstat（命令失败）时只保留状态，不编造行数。 */
    @Test
    void keepsStatusWhenCountsAreMissing() {
        List<CommitDetail.FileChange> files = GitService.parseFileChanges("M\ta.txt\n", "");
        assertEquals(1, files.size());
        assertEquals(-1, files.get(0).additions());
        assertEquals(-1, files.get(0).deletions());
    }

    /** hash 只接受 4–40 位十六进制：以 {@code -} 开头的「引用」不能进 argv。 */
    @Test
    void rejectsOptionLikeRevision() {
        assertTrue(GitService.isRevision("2002733"));
        assertTrue(GitService.isRevision("9F3C1A2"));
        assertTrue(GitService.isRevision("a".repeat(40)));
        assertFalse(GitService.isRevision("--output=/tmp/x"));
        assertFalse(GitService.isRevision("HEAD"));
        assertFalse(GitService.isRevision("abc"));
        assertFalse(GitService.isRevision(null));
    }

    /** 正文与变更文件：正文保留多行，文件按状态与 ± 行数给出。 */
    @Test
    @Timeout(60)
    void readsBodyAndChangedFiles() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "one\n");
        commit("base");
        Files.writeString(root.resolve("a.txt"), "one\ntwo\n");
        Files.writeString(root.resolve("b.txt"), "b\n");
        commit("second subject", "second body line");

        CommitDetail detail = new GitService().readCommitDetail(root, head());

        assertTrue(detail.available(), detail.error());
        assertTrue(detail.body().startsWith("second subject"), detail.body());
        assertTrue(detail.body().contains("second body line"), detail.body());
        assertEquals(2, detail.files().size());
        CommitDetail.FileChange modified = file(detail, "a.txt");
        assertEquals("M", modified.status());
        assertEquals(1, modified.additions());
        assertEquals(0, modified.deletions());
        CommitDetail.FileChange added = file(detail, "b.txt");
        assertEquals("A", added.status());
        assertEquals(1, added.additions());
    }

    /** 重命名与二进制：状态字母、新路径、{@code -} 计数都要对。 */
    @Test
    @Timeout(60)
    void readsRenameAndBinary() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "one\ntwo\nthree\n");
        commit("base");
        git("mv", "a.txt", "c.txt");
        Files.write(root.resolve("blob.bin"), new byte[] {0, 1, 2, 3});
        commit("rename");

        CommitDetail detail = new GitService().readCommitDetail(root, head());

        assertTrue(detail.available(), detail.error());
        CommitDetail.FileChange renamed = file(detail, "c.txt");
        assertEquals("R", renamed.status());
        assertEquals(0, renamed.additions(), "纯重命名没有增删行");
        assertFalse(renamed.binary());
        CommitDetail.FileChange binary = file(detail, "blob.bin");
        assertEquals("A", binary.status());
        assertTrue(binary.binary());
    }

    /** 提交内单文件 diff：拿到的是这次提交的改动，根提交也有内容。 */
    @Test
    @Timeout(60)
    void readsFileDiffInsideCommit() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "one\n");
        commit("base");
        String base = head();
        Files.writeString(root.resolve("a.txt"), "one\ntwo\n");
        commit("second");

        GitService service = new GitService();
        String second = head();

        GitService.DiffResult latest = service.readCommitDiff(root, second, "a.txt");
        assertTrue(latest.available(), latest.error());
        assertTrue(latest.text().contains("+two"), latest.text());

        GitService.DiffResult first = service.readCommitDiff(root, base, "a.txt");
        assertTrue(first.available(), first.error());
        assertTrue(first.text().contains("+one"), first.text());
        assertFalse(first.text().contains("+two"), "读的是那次提交，不是工作区");
    }

    /** 未知 hash：返回失败结果，不抛异常。 */
    @Test
    @Timeout(60)
    void reportsFailureForUnknownHash() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "one\n");
        commit("base");

        CommitDetail detail = new GitService().readCommitDetail(root, "abcdef0");

        assertFalse(detail.available());
        assertTrue(detail.files().isEmpty());
    }

    /** 取指定路径的变更，找不到直接失败，便于定位断言。 */
    private static CommitDetail.FileChange file(CommitDetail detail, String path) {
        return detail.files().stream().filter(change -> change.path().equals(path))
            .findFirst()
            .orElseThrow(() -> new AssertionError("missing " + path + " in " + detail.files()));
    }

    /** 建立仓库并配置提交身份。 */
    private void initRepo() throws Exception {
        git("init", "-b", "main");
        git("config", "user.name", "Detail test");
        git("config", "user.email", "detail@example.invalid");
    }

    /** 用默认信息提交全部改动。 */
    private void commit(String message, String... body) throws Exception {
        git("add", "-A");
        List<String> args = new ArrayList<>(List.of("-c", "commit.gpgsign=false", "commit", "-m",
            message));
        for (String line : body) {
            args.add("-m");
            args.add(line);
        }
        git(args.toArray(String[]::new));
    }

    /** 当前 HEAD 的完整 hash。 */
    private String head() throws Exception {
        return git("rev-parse", "HEAD").strip();
    }

    /** 在临时仓库里执行 git 命令。 */
    private String git(String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(root.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output;
    }
}
