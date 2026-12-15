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

    /** 从当前分支新建并切过去：HEAD、文件与分支列表都跟着变。 */
    @Test void createsBranchAndSwitchesToIt() throws Exception {
        assertTrue(service.createBranch(root, "feature/login", "main", false).ok());
        assertEquals("feature/login", service.readStatus(root).branch());
        assertTrue(service.listBranches(root).contains("feature/login"));
        assertEquals("main\n", Files.readString(root.resolve("file.txt")), "内容仍是源分支的");
        assertTrue(git("stash", "list").isBlank(), "不产生 stash");
    }

    /** 未提交的更改跟随到新分支（确认后），不自动提交。 */
    @Test void confirmedDirtyCreateCarriesChangesOver() throws Exception {
        Files.writeString(root.resolve("untracked.txt"), "keep");

        assertFalse(service.createBranch(root, "feature/dirty", "main", false).ok(),
            "未确认时不得创建");
        assertEquals("main", service.readStatus(root).branch());

        assertTrue(service.createBranch(root, "feature/dirty", "main", true).ok());
        assertEquals("feature/dirty", service.readStatus(root).branch());
        assertEquals("keep", Files.readString(root.resolve("untracked.txt")));
        assertFalse(service.readStatus(root).clean());
        assertTrue(git("stash", "list").isBlank());
    }

    /** 重名直接拒绝，不改 HEAD。 */
    @Test void duplicateNameIsRejected() {
        var result = service.createBranch(root, "topic", "main", true);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_CREATE_EXISTS, result.messageKey());
        assertEquals("main", service.readStatus(root).branch());
    }

    /** 非法名字在调用 Git 之前就被挡住。 */
    @Test void invalidNamesAreRejectedBeforeGit() {
        for (String name : new String[]{"", "  ", "--force", "a b", "a..b", "feat/", "/feat",
                "feat.lock", "feat.", "a@{1}", "a~1", "a^", "a:b", "a?b", "a*b", "a[b", "a\\b",
                "@", "HEAD"}) {
            var result = service.createBranch(root, name, "main", true);
            assertFalse(result.ok(), name);
            assertEquals(I18nKeys.UI_GIT_CREATE_INVALID, result.messageKey(), name);
        }
        assertEquals("main", service.readStatus(root).branch());
    }

    /** 名字校验的纯函数口径（界面按钮与提示也用它）。 */
    @Test void branchNameValidationMatchesGitRules() {
        assertTrue(GitService.isValidBranchName("main"));
        assertTrue(GitService.isValidBranchName("feature/login-2"));
        assertTrue(GitService.isValidBranchName("release/2026.12"));
        assertTrue(GitService.isValidBranchName("中文分支"));
        assertFalse(GitService.isValidBranchName(null));
        assertFalse(GitService.isValidBranchName(""));
        assertFalse(GitService.isValidBranchName(" lead"));
        assertFalse(GitService.isValidBranchName("-x"));
        assertFalse(GitService.isValidBranchName("a..b"));
        assertFalse(GitService.isValidBranchName("a b"));
        assertFalse(GitService.isValidBranchName("HEAD"));
        assertFalse(GitService.isValidBranchName("@"));
    }

    /** 源分支在确认之后被外部切换时拒绝，避免建到错误的分支上。 */
    @Test void staleSourceIsRejectedOnCreate() throws Exception {
        git("switch", "-c", "other");
        var result = service.createBranch(root, "feature/x", "main", true);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_SWITCH_CHANGED, result.messageKey());
        assertEquals("other", service.readStatus(root).branch());
        assertFalse(service.listBranches(root).contains("feature/x"));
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
