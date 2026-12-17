package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 临时真实仓库验证「合并态」：{@code MERGE_HEAD} 的识别、放弃、标记已解决与收尾提交。
 *
 * <p>核心语义：冲突数清零但 {@code MERGE_HEAD} 还在时，合并仍然算进行中——横幅不能消失，
 * 否则用户改完文件就再也点不到 Continue。</p>
 */
class GitMergeStateTest {

    /** 每例独立仓库。 */
    @TempDir
    Path root;

    /** 待测服务。 */
    private final GitService service = new GitService();

    /** 造 base 提交，main 与 side 各改 file.txt 的同一行，然后真的把 side 合进 main。 */
    @BeforeEach
    void prepareConflict() throws Exception {
        git("init", "-b", "main");
        git("config", "user.name", "Merge state");
        git("config", "user.email", "test@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
        Files.writeString(root.resolve("file.txt"), "base\n");
        git("add", "file.txt");
        git("commit", "-m", "base");
        git("switch", "-c", "side");
        Files.writeString(root.resolve("file.txt"), "side\n");
        git("commit", "-am", "side edit");
        git("switch", "main");
        Files.writeString(root.resolve("file.txt"), "main\n");
        git("commit", "-am", "main edit");
        // 不进 merge 失败分支：冲突是预期结果，退出码 1 也算成功。
        runAllowFailure("merge", "--no-edit", "side");
    }

    /** 冲突态可读：merging=true，冲突文件就那一个。 */
    @Test
    void readsMergeStateWhileConflicted() {
        GitService.MergeState state = service.readMergeState(root);

        assertTrue(state.merging());
        assertTrue(state.blocked());
        assertEquals(List.of("file.txt"), state.conflicts());
    }

    /** 采用 ours：冲突文件内容变成当前分支（main）版本，并已暂存；合并态仍等待 Continue。 */
    @Test
    void acceptOursResolvesConflictFile() throws Exception {
        GitService.SwitchResult result = service.acceptMergeSide(root, List.of("file.txt"), true);

        assertTrue(result.ok(), result.message());
        assertEquals("main\n", Files.readString(root.resolve("file.txt")));
        assertTrue(service.readMergeState(root).merging());
        assertFalse(service.readMergeState(root).blocked());
    }

    /** 采用 theirs：冲突文件内容变成被合入分支（side）版本，并已暂存。 */
    @Test
    void acceptTheirsResolvesConflictFile() throws Exception {
        GitService.SwitchResult result = service.acceptMergeSide(root, List.of("file.txt"), false);

        assertTrue(result.ok(), result.message());
        assertEquals("side\n", Files.readString(root.resolve("file.txt")));
        assertTrue(service.readMergeState(root).merging());
        assertFalse(service.readMergeState(root).blocked());
    }

    /** 非冲突文件不会被 Accept 动作顺手暂存。 */
    @Test
    void acceptSideRejectsNonConflictPath() throws Exception {
        Files.writeString(root.resolve("other.txt"), "other\n");

        GitService.SwitchResult result = service.acceptMergeSide(root, List.of("other.txt"), true);

        assertFalse(result.ok());
        assertTrue(service.readMergeState(root).blocked(), "原冲突仍然存在");
    }

    /** 冲突未清时不许收尾，摘要点明原因。 */
    @Test
    void continueRefusesWhileConflictsRemain() {
        GitService.SwitchResult result = service.continueMerge(root);

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_CONTINUE_MERGE_UNMERGED, result.messageKey());
        assertTrue(service.readMergeState(root).merging(), "拒绝后仍在合并中");
    }

    /** 只给冲突文件打 add：冲突清空、合并仍在，然后 Continue 生成合并提交。 */
    @Test
    void markResolvedThenContinueCommitsMerge() throws Exception {
        Files.writeString(root.resolve("file.txt"), "resolved\n");

        GitService.SwitchResult resolved = service.markMergeResolved(root, List.of("file.txt"));

        assertTrue(resolved.ok(), resolved.message());
        GitService.MergeState afterResolve = service.readMergeState(root);
        assertTrue(afterResolve.merging(), "add 只解决冲突，不结束合并");
        assertFalse(afterResolve.blocked());

        GitService.SwitchResult committed = service.continueMerge(root);

        assertTrue(committed.ok(), committed.message());
        GitService.MergeState afterCommit = service.readMergeState(root);
        assertFalse(afterCommit.merging(), "提交后 MERGE_HEAD 消失");
        assertEquals("resolved\n", Files.readString(root.resolve("file.txt")));
        // 合并提交有两个父：HEAD 与 HEAD^2 都能解析。
        assertEquals("main", service.readStatus(root).branch());
        assertTrue(service.readStatus(root).clean());
        assertEquals(2, git("rev-list", "--parents", "-n", "1", "HEAD").split(" ").length - 1,
            "应当是一个真合并提交");
    }

    /** 不在冲突列表里的路径不被接受，避免把无关改动塞进暂存区。 */
    @Test
    void markResolvedRejectsPathsThatAreNotConflicted() throws Exception {
        Files.writeString(root.resolve("other.txt"), "other\n");
        git("add", "other.txt");

        GitService.SwitchResult result = service.markMergeResolved(root, List.of("other.txt"));

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_RESOLVE_MERGE_FAILED, result.messageKey());
        assertTrue(service.readMergeState(root).blocked(), "冲突没被清掉");
    }

    /** 放弃合并：回到合并前的内容，MERGE_HEAD 消失。 */
    @Test
    void abortRestoresPreMergeState() throws Exception {
        GitService.SwitchResult aborted = service.abortMerge(root);

        assertTrue(aborted.ok(), aborted.message());
        assertFalse(service.readMergeState(root).merging());
        assertEquals("main\n", Files.readString(root.resolve("file.txt")));
        assertTrue(service.readStatus(root).clean());
    }

    /** 没有合并时三个动作都拒绝，且不改仓库。 */
    @Test
    void actionsRefuseWithoutMergeInProgress() throws Exception {
        service.abortMerge(root);

        assertFalse(service.continueMerge(root).ok());
        assertFalse(service.abortMerge(root).ok());
        assertEquals("main", service.readStatus(root).branch());
    }

    /** 在 worktree 运行 git；超时或非零退出视为断言失败。 */
    private String git(String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(root.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output.strip();
    }

    /** 运行 git 但允许非零退出（冲突、放弃失败这类「预期失败」）。 */
    private void runAllowFailure(String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(root.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(20, TimeUnit.SECONDS));
    }
}
