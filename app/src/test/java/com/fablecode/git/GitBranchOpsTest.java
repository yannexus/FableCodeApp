package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 临时真实仓库验证分支的读全量、删除、检出远程与「把当前分支合并进另一条」。 */
class GitBranchOpsTest {

    /** 每例独立仓库与独立裸仓库（充当 origin），不接触开发工作区。 */
    @TempDir
    Path root;

    /** 待测服务。 */
    private final GitService service = new GitService();

    /** origin 的裸仓库路径。 */
    private Path remote;

    /** 准备 main / topic 两条本地分支，并把 main 推到 origin。 */
    @BeforeEach
    void prepare() throws Exception {
        git("init", "-b", "main");
        git("config", "user.name", "Branch ops");
        git("config", "user.email", "test@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
        Files.writeString(root.resolve("file.txt"), "main\n");
        git("add", "file.txt");
        git("commit", "-m", "base");
        git("switch", "-c", "topic");
        Files.writeString(root.resolve("topic.txt"), "topic\n");
        git("add", "topic.txt");
        git("commit", "-m", "topic");
        git("switch", "main");

        remote = Files.createDirectory(root.getParent().resolve(root.getFileName() + "-origin"));
        bareGit("init", "--bare", "-b", "main");
        git("remote", "add", "origin", remote.toString());
        git("push", "-u", "origin", "main");
    }

    /** 一次读取把本地与远程分开，且不含远程的 HEAD 别名。 */
    @Test
    void readBranchRefsSplitsLocalAndRemote() {
        GitService.BranchRefs refs = service.readBranchRefs(root);
        assertEquals(List.of("main", "topic"), refs.local());
        assertTrue(refs.remote().contains("origin/main"), refs.remote().toString());
        assertTrue(refs.remote().stream().noneMatch(name -> name.endsWith("/HEAD")),
            "远程 HEAD 是符号引用，不能列成分支");
        assertEquals(refs.local(), service.listBranches(root));
        assertEquals(refs.remote(), service.listRemoteBranches(root));
    }

    /** 已合并分支可直接删除。 */
    @Test
    void deletesMergedLocalBranch() throws Exception {
        // topic 有 main 上没有的提交，先造一条真正已合并的分支再删。
        git("branch", "merged");
        assertTrue(service.deleteBranch(root, "merged", "main", false).ok());
        assertFalse(service.listBranches(root).contains("merged"));
        assertEquals("main", service.readStatus(root).branch());
    }

    /** 未合并分支先被安全删除拒绝，确认强制后才消失。 */
    @Test
    void unmergedBranchNeedsForce() throws Exception {
        git("switch", "-c", "diverge");
        Files.writeString(root.resolve("only-here.txt"), "x\n");
        git("add", "only-here.txt");
        git("commit", "-m", "diverge");
        git("switch", "main");

        var blocked = service.deleteBranch(root, "diverge", "main", false);
        assertFalse(blocked.ok());
        assertEquals(I18nKeys.UI_GIT_BRANCH_DELETE_UNMERGED, blocked.messageKey());
        assertTrue(service.listBranches(root).contains("diverge"));

        assertTrue(service.deleteBranch(root, "diverge", "main", true).ok());
        assertFalse(service.listBranches(root).contains("diverge"));
    }

    /** 当前分支与不存在的分支都拒绝，且不动仓库。 */
    @Test
    void rejectsCurrentAndMissingBranch() {
        var current = service.deleteBranch(root, "main", "main", true);
        assertFalse(current.ok());
        assertEquals(I18nKeys.UI_GIT_BRANCH_DELETE_CURRENT, current.messageKey());

        var missing = service.deleteBranch(root, "nope", "main", false);
        assertFalse(missing.ok());
        assertEquals(I18nKeys.UI_GIT_BRANCH_DELETE_MISSING, missing.messageKey());

        var invalid = service.deleteBranch(root, "a b", "main", false);
        assertFalse(invalid.ok());
        assertEquals(I18nKeys.UI_GIT_BRANCH_DELETE_INVALID, invalid.messageKey());
        assertTrue(service.listBranches(root).contains("main"));
    }

    /** 源分支在确认后被外部切换时拒绝删除。 */
    @Test
    void staleSourceIsRejectedOnDelete() throws Exception {
        git("switch", "topic");
        var result = service.deleteBranch(root, "topic", "main", true);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_SWITCH_CHANGED, result.messageKey());
        assertTrue(service.listBranches(root).contains("topic"));
    }

    /** 删除远程分支：只掉远程引用，本地同名分支留着。 */
    @Test
    void deletesRemoteBranch() throws Exception {
        git("push", "origin", "topic");
        assertTrue(service.listRemoteBranches(root).contains("origin/topic"));

        var result = service.deleteRemoteBranch(root, "origin/topic");
        assertTrue(result.ok(), result.message());
        // 本地引用要等下一次 fetch/prune 才消失，这里直接核对裸仓库。
        assertTrue(service.listBranches(root).contains("topic"));
        assertEquals("", bareGit("for-each-ref", "--format=%(refname)", "refs/heads/topic").strip());
    }

    /** 远程分支不存在时不执行任何推送。 */
    @Test
    void rejectsUnknownRemoteRef() {
        var result = service.deleteRemoteBranch(root, "origin/nope");
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_BRANCH_DELETE_MISSING, result.messageKey());
    }

    /** 删远程分支后本地跟踪引用立即消失，prune 再兜一次底且不报错。 */
    @Test
    void pruneAfterRemoteDeleteIsIdempotent() throws Exception {
        git("push", "origin", "topic");
        assertTrue(service.listRemoteBranches(root).contains("origin/topic"));

        assertTrue(service.deleteRemoteBranch(root, "origin/topic").ok());
        // push --delete 会顺手删掉本地对应的跟踪引用，所以这里已经看不到它了。
        assertFalse(service.listRemoteBranches(root).contains("origin/topic"));

        assertTrue(service.pruneRemotes(root).ok());
        assertFalse(service.listRemoteBranches(root).contains("origin/topic"));
    }

    /** 重命名本地分支：名字换了、HEAD 与内容不变。 */
    @Test
    void renamesLocalBranch() {
        assertTrue(service.renameBranch(root, "topic", "feature/topic", "main").ok());
        assertTrue(service.listBranches(root).contains("feature/topic"));
        assertFalse(service.listBranches(root).contains("topic"));
        assertEquals("main", service.readStatus(root).branch());
    }

    /** 当前分支也可以改名，HEAD 跟着换名字。 */
    @Test
    void renamesCurrentBranch() {
        assertTrue(service.renameBranch(root, "main", "trunk", "main").ok());
        assertEquals("trunk", service.readStatus(root).branch());
    }

    /** 重名、缺分支、名字非法、同名都拒绝，且不动仓库。 */
    @Test
    void rejectsInvalidRename() {
        var duplicate = service.renameBranch(root, "topic", "main", "main");
        assertFalse(duplicate.ok());
        assertEquals(I18nKeys.UI_GIT_RENAME_EXISTS, duplicate.messageKey());

        var missing = service.renameBranch(root, "nope", "other", "main");
        assertFalse(missing.ok());
        assertEquals(I18nKeys.UI_GIT_RENAME_MISSING, missing.messageKey());

        var invalid = service.renameBranch(root, "topic", "bad name", "main");
        assertFalse(invalid.ok());
        assertEquals(I18nKeys.UI_GIT_RENAME_INVALID, invalid.messageKey());

        var same = service.renameBranch(root, "topic", "topic", "main");
        assertFalse(same.ok());
        assertEquals(I18nKeys.UI_GIT_RENAME_SAME, same.messageKey());

        assertTrue(service.listBranches(root).containsAll(List.of("main", "topic")));
    }

    /** 源分支在确认后被外部切换时拒绝改名。 */
    @Test
    void staleSourceIsRejectedOnRename() throws Exception {
        git("switch", "topic");
        var result = service.renameBranch(root, "main", "trunk", "main");
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_SWITCH_CHANGED, result.messageKey());
        assertTrue(service.listBranches(root).contains("main"));
    }

    /** 本地已有同名分支时，检出远程分支等于切过去（不覆盖本地）。 */
    @Test
    void checkoutRemoteSwitchesToExistingLocalBranch() throws Exception {
        git("push", "origin", "topic");
        git("switch", "topic");
        Files.writeString(root.resolve("local-only.txt"), "local\n");
        git("add", "local-only.txt");
        git("commit", "-m", "local work");
        git("switch", "main");

        var result = service.checkoutRemote(root, "origin/topic", "main", false);
        assertTrue(result.ok(), result.message());
        assertEquals("topic", service.readStatus(root).branch());
        assertEquals("local\n", Files.readString(root.resolve("local-only.txt")));
        assertTrue(service.hasUpstream(root), "同名本地分支没有上游时应顺手补上 origin/topic");
        assertEquals("origin/topic", git("rev-parse", "--abbrev-ref", "--symbolic-full-name",
            "@{upstream}"));
    }

    /** 本地没有同名分支时建一条跟踪分支。 */
    @Test
    void checkoutRemoteCreatesTrackingBranch() throws Exception {
        git("push", "origin", "topic");
        git("branch", "-D", "topic");

        var result = service.checkoutRemote(root, "origin/topic", "main", false);
        assertTrue(result.ok(), result.message());
        assertEquals("topic", service.readStatus(root).branch());
        assertEquals("topic\n", Files.readString(root.resolve("topic.txt")));
        assertTrue(service.listBranches(root).contains("topic"));
    }

    /** 检出远程分支同样要求源分支未变、脏工作区已确认。 */
    @Test
    void checkoutRemoteKeepsGuards() throws Exception {
        git("push", "origin", "topic");

        var stale = service.checkoutRemote(root, "origin/topic", "topic", false);
        assertFalse(stale.ok());
        assertEquals(I18nKeys.UI_GIT_SWITCH_CHANGED, stale.messageKey());

        git("branch", "-D", "topic");
        Files.writeString(root.resolve("dirty.txt"), "x");
        var dirty = service.checkoutRemote(root, "origin/topic", "main", false);
        assertFalse(dirty.ok());
        assertEquals(I18nKeys.UI_GIT_SWITCH_DIRTY, dirty.messageKey());
        assertEquals("main", service.readStatus(root).branch());
    }

    /** 把当前分支合并进另一条：全程留在源分支，目标分支生成双亲合并提交。 */
    @Test
    void mergesCurrentBranchIntoTarget() throws Exception {
        git("switch", "topic");
        Files.writeString(root.resolve("second.txt"), "second\n");
        git("add", "second.txt");
        git("commit", "-m", "second");

        var result = service.mergeInto(root, "topic", "main", false);
        assertTrue(result.ok(), result.message());
        assertEquals("topic", service.readStatus(root).branch(), "合并后仍留在发起合并的源分支");
        assertTrue(service.readStatus(root).clean());
        assertEquals("second\n", Files.readString(root.resolve("second.txt")));
        assertEquals("topic\n", Files.readString(root.resolve("topic.txt")));
        String head = git("rev-list", "--parents", "-n", "1", "main");
        assertEquals(3, head.split("\\s+").length,
            "可快进的合并也要用 --no-ff 生成双亲合并提交，提交图才能显示合并：" + head);
        assertEquals("second", git("show", "main:second.txt"));
        assertEquals("topic", git("show", "main:topic.txt"));
    }

    /** 两条分支分叉但无冲突：目标分支拿到合并结果，源分支工作区保持原样且全程不切分支。 */
    @Test
    void mergesDivergedBranchesWithoutLeavingSource() throws Exception {
        git("switch", "topic");
        Files.writeString(root.resolve("topic-only.txt"), "topic only\n");
        git("add", "topic-only.txt");
        git("commit", "-m", "topic only");
        git("switch", "main");
        Files.writeString(root.resolve("main-only.txt"), "main only\n");
        git("add", "main-only.txt");
        git("commit", "-m", "main only");
        git("switch", "topic");
        String mainBefore = git("rev-parse", "main");
        String topicBefore = git("rev-parse", "topic");

        var result = service.mergeInto(root, "topic", "main", true);
        assertTrue(result.ok(), result.message());
        assertEquals("topic", service.readStatus(root).branch(), "合并后仍留在源分支");
        assertTrue(service.readStatus(root).clean());
        assertFalse(Files.exists(root.resolve("main-only.txt")), "源分支工作区不应残留目标分支文件");
        assertTrue(Files.exists(root.resolve("topic-only.txt")));
        assertEquals("main\n", Files.readString(root.resolve("file.txt")));
        assertEquals("main only", git("show", "main:main-only.txt"));
        assertEquals("topic only", git("show", "main:topic-only.txt"));
        String[] parents = git("rev-list", "--parents", "-n", "1", "main").split("\\s+");
        assertEquals(3, parents.length, "main 上应生成双亲合并提交");
        assertEquals(mainBefore, parents[1], "第一父提交是原目标分支");
        assertEquals(topicBefore, parents[2], "第二父提交是源分支");
    }

    /** 冲突后采用合入分支（目标分支）版本并 Continue：目标分支生成合并提交，源分支工作区恢复。 */
    @Test
    void mergeConflictAcceptTheirsContinueReturnsToSource() throws Exception {
        git("switch", "topic");
        Files.writeString(root.resolve("file.txt"), "topic\n");
        git("commit", "-am", "topic edit");
        git("switch", "main");
        Files.writeString(root.resolve("file.txt"), "main edit\n");
        git("commit", "-am", "main edit");
        git("switch", "topic");
        String mainBefore = git("rev-parse", "main");
        String topicBefore = git("rev-parse", "topic");

        var result = service.mergeInto(root, "topic", "main", true);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_MERGE_CONFLICT, result.messageKey());
        assertEquals("topic", service.readStatus(root).branch(), "冲突期间留在源分支，不自动切换");
        assertEquals(mainBefore, git("rev-parse", "main"), "解决冲突前目标分支不动");

        var accepted = service.acceptMergeSide(root, List.of("file.txt"), false);
        assertTrue(accepted.ok(), accepted.message());
        assertEquals("main edit\n", Files.readString(root.resolve("file.txt")),
            "Theirs 是目标分支（main）的版本");
        assertTrue(service.readMergeState(root).merging(), "采用版本后还要 Continue 才提交");
        assertFalse(service.readMergeState(root).blocked());

        var continued = service.continueMerge(root);
        assertTrue(continued.ok(), continued.message());
        assertEquals("topic", service.readStatus(root).branch(), "Continue 后仍在源分支");
        assertTrue(service.readStatus(root).clean());
        assertEquals("topic\n", Files.readString(root.resolve("file.txt")),
            "源分支工作区恢复到合并前内容");
        String head = git("rev-list", "--parents", "-n", "1", "main");
        String[] parents = head.split("\\s+");
        assertEquals(3, parents.length, "main 上应生成双亲合并提交：" + head);
        assertEquals(mainBefore, parents[1]);
        assertEquals(topicBefore, parents[2]);
        assertEquals("main edit", git("show", "main:file.txt"));
    }

    /** 冲突后采用当前分支版本（Yours）：目标分支合并提交记录源分支内容，全程不切分支。 */
    @Test
    void mergeConflictAcceptYoursContinueKeepsSourceVersion() throws Exception {
        git("switch", "topic");
        Files.writeString(root.resolve("file.txt"), "topic\n");
        git("commit", "-am", "topic edit");
        git("switch", "main");
        Files.writeString(root.resolve("file.txt"), "main edit\n");
        git("commit", "-am", "main edit");
        git("switch", "topic");

        var result = service.mergeInto(root, "topic", "main", true);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_MERGE_CONFLICT, result.messageKey());
        assertEquals("topic", service.readStatus(root).branch());

        var accepted = service.acceptMergeSide(root, List.of("file.txt"), true);
        assertTrue(accepted.ok(), accepted.message());
        assertEquals("topic\n", Files.readString(root.resolve("file.txt")),
            "Yours 是当前所在源分支（topic）的版本");

        var continued = service.continueMerge(root);
        assertTrue(continued.ok(), continued.message());
        assertEquals("topic", service.readStatus(root).branch());
        assertEquals("topic\n", Files.readString(root.resolve("file.txt")));
        assertEquals("topic", git("show", "main:file.txt"));
        assertEquals(3, git("rev-list", "--parents", "-n", "1", "main").split("\\s+").length);
    }

    /** 冲突后 Abort：放弃合并，仍留在源分支，目标分支与源分支都保持合并前状态。 */
    @Test
    void mergeConflictAbortReturnsToSource() throws Exception {
        git("switch", "topic");
        Files.writeString(root.resolve("file.txt"), "topic\n");
        git("commit", "-am", "topic edit");
        git("switch", "main");
        Files.writeString(root.resolve("file.txt"), "main edit\n");
        git("commit", "-am", "main edit");
        git("switch", "topic");
        String mainBefore = git("rev-parse", "main");

        var result = service.mergeInto(root, "topic", "main", true);
        assertFalse(result.ok());
        assertEquals("topic", service.readStatus(root).branch(), "冲突期间留在源分支");

        var aborted = service.abortMerge(root);
        assertTrue(aborted.ok(), aborted.message());
        assertFalse(service.readMergeState(root).merging());
        assertEquals("topic", service.readStatus(root).branch(), "Abort 后仍留在源分支");
        assertEquals("topic\n", Files.readString(root.resolve("file.txt")));
        assertTrue(service.readStatus(root).clean());
        assertEquals(mainBefore, git("rev-parse", "main"), "Abort 不应改动目标分支");
    }

    /** 冲突时原地留在源分支，冲突标记留给用户处理，不自动切分支也不自动回退。 */
    @Test
    void conflictLeavesSourceBranchWithConflict() throws Exception {
        Files.writeString(root.resolve("file.txt"), "main edits\n");
        git("commit", "-am", "main edit");
        git("switch", "topic");
        Files.writeString(root.resolve("file.txt"), "topic edits\n");
        git("commit", "-am", "topic edit");
        String mainBefore = git("rev-parse", "main");

        var result = service.mergeInto(root, "topic", "main", true);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_MERGE_CONFLICT, result.messageKey());
        assertEquals("topic", service.readStatus(root).branch(), "冲突发生在源分支上，不切换分支");
        assertTrue(Files.readString(root.resolve("file.txt")).contains("<<<<<<<"));
        assertEquals(mainBefore, git("rev-parse", "main"), "目标分支在 Continue 前不变");
    }

    /** 同分支、缺分支都不执行合并。 */
    @Test
    void rejectsSameOrUnknownBranch() {
        var same = service.mergeInto(root, "main", "main", false);
        assertFalse(same.ok());
        assertEquals(I18nKeys.UI_GIT_MERGE_SAME, same.messageKey());

        var unknown = service.mergeInto(root, "main", "nope", true);
        assertFalse(unknown.ok());
        assertEquals(I18nKeys.UI_GIT_MERGE_INVALID, unknown.messageKey());
        assertEquals("main", service.readStatus(root).branch());
    }

    /** 在 worktree 运行 git；超时或非零退出视为断言失败。 */
    private String git(String... args) throws Exception {
        return run(root, args);
    }

    /** 在裸仓库运行 git。 */
    private String bareGit(String... args) throws Exception {
        return run(remote, args);
    }

    /** 固定参数运行一条 git 命令并返回输出。 */
    private static String run(Path directory, String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(List.of(args));
        var process = new ProcessBuilder(command).directory(directory.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output.strip();
    }
}
