package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 临时真实目录验证「初始化仓库」：只对非仓库动手、可写 .gitignore、不覆盖已有文件。
 */
class GitInitRepositoryTest {

    /** 每例独立空目录（故意不预先 git init）。 */
    @TempDir
    Path root;

    /** 待测服务。 */
    private final GitService service = new GitService();

    /** 不是仓库时能建起来：状态可读、有分支、有 .git。 */
    @Test
    void initializesRepositoryInPlainDirectory() throws Exception {
        Files.writeString(root.resolve("readme.txt"), "hello\n");

        GitService.SwitchResult result = service.initRepository(root, List.of());

        assertTrue(result.ok(), result.message());
        GitStatus status = service.readStatus(root);
        assertTrue(status.available(), "初始化后状态必须可读");
        assertFalse(status.branch().isBlank(), "要能读到分支名");
        assertTrue(Files.isDirectory(root.resolve(".git")));
        // 未跟踪文件会出现在变更里：init 不自动 add、不自动提交。
        assertTrue(status.changes().contains("?? readme.txt"), status.changes().toString());
    }

    /** 勾了 .gitignore 就落一份最小规则；已存在的 .gitignore 一律不动。 */
    @Test
    void writesGitignoreOnlyWhenMissing() throws Exception {
        GitService.SwitchResult created = service.initRepository(root, List.of("target/", "*.log"));
        assertTrue(created.ok(), created.message());
        String text = Files.readString(root.resolve(".gitignore"), StandardCharsets.UTF_8);
        assertTrue(text.contains("target/"), text);
        assertTrue(text.contains("*.log"), text);
        // .gitignore 自己是被跟踪候选，不该再出现在忽略列表里。
        assertFalse(text.contains(".gitignore"), text);
    }

    /** 已经有 .gitignore 时保持用户内容。 */
    @Test
    void keepsExistingGitignore() throws Exception {
        Path dir = Files.createDirectory(root.resolve("project"));
        Files.writeString(dir.resolve(".gitignore"), "custom-rule\n");

        service.initRepository(dir, List.of("target/"));

        assertEquals("custom-rule\n", Files.readString(dir.resolve(".gitignore")));
    }

    /** 已经是仓库时拒绝，并且不改动它的任何内容。 */
    @Test
    void refusesWhenAlreadyRepository() throws Exception {
        git("init", "-b", "main");
        git("config", "user.name", "Init test");
        git("config", "user.email", "test@example.invalid");
        Files.writeString(root.resolve("file.txt"), "content\n");
        git("add", "file.txt");
        git("commit", "-m", "base");

        GitService.SwitchResult result = service.initRepository(root, List.of("target/"));

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_INIT_ALREADY, result.messageKey());
        assertEquals("main", service.readStatus(root).branch());
        assertFalse(Files.exists(root.resolve(".gitignore")), "拒绝时不能顺手写文件");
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
}
