package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

/** 临时真实仓库验证：切换、确认后复检以及 Git 的冲突保护。 */
class GitBranchSwitchTest {
    /** 每例独立仓库，不接触开发工作区的分支。 */
    @TempDir Path root;
    /** 待测服务。 */
    private final GitService service = new GitService();

    /** 创建 main / topic 两个文件内容不同的本地分支。 */
    @BeforeEach void prepare() throws Exception {
        git("init", "-b", "main");
        git("config", "user.name", "Branch test");
        git("config", "user.email", "test@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
        Files.writeString(root.resolve("file.txt"), "main\n");
        git("add", "file.txt");
        git("commit", "-m", "base");
        git("switch", "-c", "topic");
        Files.writeString(root.resolve("file.txt"), "topic\n");
        git("commit", "-am", "topic");
        git("switch", "main");
    }

    /** 干净切换更新 HEAD 与实际文件。 */
    @Test void cleanSwitch() throws Exception {
        assertTrue(service.switchBranch(root, "topic", "main", false).ok());
        assertEquals("topic", service.readStatus(root).branch());
        assertEquals("topic\n", Files.readString(root.resolve("file.txt")));
    }

    /** 已确认的无冲突更改跟随分支，未自动提交或 stash。 */
    @Test void confirmedDirtySwitchPreservesFiles() throws Exception {
        Files.writeString(root.resolve("untracked.txt"), "keep");
        assertTrue(service.switchBranch(root, "topic", "main", true).ok());
        assertEquals("keep", Files.readString(root.resolve("untracked.txt")));
        assertFalse(service.readStatus(root).clean());
        assertTrue(git("stash", "list").isBlank());
    }

    /** 从预检到执行期间变脏，服务拒绝未经确认的更改。 */
    @Test void newlyDirtyRequiresConfirmation() throws Exception {
        Files.writeString(root.resolve("new.txt"), "keep");
        var result = service.switchBranch(root, "topic", "main", false);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_SWITCH_DIRTY, result.messageKey());
        assertEquals("main", service.readStatus(root).branch());
    }

    /** 确认后外部已切换分支，源分支校验阻止陈旧请求。 */
    @Test void staleSourceIsRejected() throws Exception {
        git("switch", "topic");
        var result = service.switchBranch(root, "main", "main", true);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_SWITCH_CHANGED, result.messageKey());
        assertEquals("topic", service.readStatus(root).branch());
    }

    /** 已确认仍不得覆盖冲突文件。 */
    @Test void conflictKeepsHeadAndContents() throws Exception {
        Files.writeString(root.resolve("file.txt"), "my edits\n");
        var result = service.switchBranch(root, "topic", "main", true);
        assertFalse(result.ok());
        assertFalse(result.message().isBlank());
        assertEquals("main", service.readStatus(root).branch());
        assertEquals("my edits\n", Files.readString(root.resolve("file.txt")));
    }

    /** 只接受实际存在的本地分支，拒绝选项和特殊 ref 表达式。 */
    @Test void rejectsNonLocalOrOptionInput() {
        for (String branch : new String[]{"--discard-changes", "missing", "@{-1}", "HEAD", "a b"}) {
            assertFalse(service.switchBranch(root, branch, "main", true).ok(), branch);
            assertEquals("main", service.readStatus(root).branch());
        }
    }

    /** 仓库被占用时保留 HEAD 与文件。 */
    @Test void lockFailureLeavesRepositoryIntact() throws Exception {
        Files.writeString(root.resolve(".git/index.lock"), "locked");
        var result = service.switchBranch(root, "topic", "main", false);
        assertFalse(result.ok());
        assertEquals("main\n", Files.readString(root.resolve("file.txt")));
    }

    /** 固定参数运行测试夹具命令；超时视为失败。 */
    private String git(String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(java.util.List.of(args));
        var process = new ProcessBuilder(command).directory(root.toFile()).redirectErrorStream(true).start();
        assertTrue(process.waitFor(10, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output.strip();
    }
}
