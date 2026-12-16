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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 凭据保存（git credential approve / reject）：只对 http(s) 远端，经 Git 自己的凭据助手落盘。
 */
class GitCredentialTest {

    /** 临时仓库。 */
    @TempDir
    Path root;

    /** 待测服务。 */
    private final GitService service = new GitService();

    /** 只有 http / https 远端才有凭据目标；SSH 与本地路径返回 null。 */
    @Test
    void credentialTargetOnlyForHttpRemotes() {
        GitService.CredentialTarget target =
            GitService.credentialTarget("https://Gitee.com/you/project.git");
        assertNotNull(target);
        assertEquals("https", target.protocol());
        assertEquals("gitee.com", target.host());
        assertEquals("", target.port());

        GitService.CredentialTarget withPort =
            GitService.credentialTarget("http://git.example.invalid:8080/team/repo.git");
        assertNotNull(withPort);
        assertEquals("http", withPort.protocol());
        assertEquals("git.example.invalid", withPort.host());
        assertEquals("8080", withPort.port());

        assertNull(GitService.credentialTarget("git@gitee.com:you/project.git"));
        assertNull(GitService.credentialTarget("ssh://git@gitee.com:22/you/project.git"));
        assertNull(GitService.credentialTarget(""));
        assertNull(GitService.credentialTarget("not a url"));
    }

    /** 用户名去空白后非空、密码原样非空，且都不能含换行等控制字符。 */
    @Test
    void credentialValueValidation() {
        assertTrue(GitService.isValidCredentialUsername("alice"));
        assertTrue(GitService.isValidCredentialUsername("  alice  "));
        assertFalse(GitService.isValidCredentialUsername("   "));
        assertFalse(GitService.isValidCredentialUsername("ali\nce"));
        assertFalse(GitService.isValidCredentialUsername(null));

        assertTrue(GitService.isValidCredentialPassword("s3cr3t token!@#"));
        assertFalse(GitService.isValidCredentialPassword(""));
        assertFalse(GitService.isValidCredentialPassword("line1\nline2"));
        assertFalse(GitService.isValidCredentialPassword("nul\0byte"));
        assertFalse(GitService.isValidCredentialPassword(null));
    }

    /** 认证类失败原文的识别（缺账密、密码错、公钥无权限等）。 */
    @Test
    void authFailureDetection() {
        assertTrue(GitService.isAuthFailure(
            "fatal: could not read Username for 'https://gitee.com': terminal prompts disabled"));
        assertTrue(GitService.isAuthFailure(
            "remote: [session] Authentication failed\nfatal: Authentication failed for 'https://gitee.com/you/r.git'"));
        assertTrue(GitService.isAuthFailure(
            "git@gitee.com: Permission denied (publickey)."));
        assertTrue(GitService.isAuthFailure(
            "fatal: unable to access 'https://gitee.com/x/y.git/': The requested URL returned error: 403"));

        assertFalse(GitService.isAuthFailure("fatal: not a git repository"));
        assertFalse(GitService.isAuthFailure("error: src refspec main does not match any"));
        assertFalse(GitService.isAuthFailure(""));
        assertFalse(GitService.isAuthFailure(null));
    }

    /** 走真实 git credential approve 落盘到指定 store 文件；reject 把刚存的清掉。 */
    @Test
    void storesAndRejectsCredentialThroughGitHelper() throws Exception {
        git(root, "init", "-b", "main");
        Path store = root.resolve("store-credentials.txt");
        // 本地先写一条空的 credential.helper 重置系统级 manager，再只挂 store --file：
        // 测试凭据只落临时文件，不进 Windows 凭据管理器（--get-all 不显示空值重置项，直接看配置文件）。
        git(root, "config", "--local", "credential.helper", "");
        git(root, "config", "--local", "--add", "credential.helper",
            "store --file=" + store.toString().replace('\\', '/'));
        String config = Files.readString(root.resolve(".git/config"), StandardCharsets.UTF_8)
            .replace("\r\n", "\n");
        assertTrue(config.contains("helper = \n"), "测试仓库必须先重置系统级凭据助手: " + config);

        String url = "https://repo-test.invalid/you/project.git";
        GitService.SwitchResult stored = service.storeCredential(root, url, "alice", "s3cr3t-token");
        assertTrue(stored.ok(), stored.message() + " / " + stored.messageKey());
        String written = Files.exists(store) ? Files.readString(store, StandardCharsets.UTF_8) : "";
        assertTrue(written.contains("https://alice:s3cr3t-token@repo-test.invalid"), written);

        service.rejectCredential(root, url, "alice", "s3cr3t-token");
        String afterReject = Files.exists(store) ? Files.readString(store, StandardCharsets.UTF_8) : "";
        assertFalse(afterReject.contains("alice"), "认证失败后要把刚存的凭据删掉: " + afterReject);
    }

    /** 非 http(s) 远端、非法字符：拒绝保存，不调用凭据助手。 */
    @Test
    void storeCredentialRejectsUnsupportedAndInvalidInput() throws Exception {
        git(root, "init", "-b", "main");
        GitService.SwitchResult ssh = service.storeCredential(root,
            "git@gitee.com:you/project.git", "alice", "s3cr3t");
        assertFalse(ssh.ok());
        assertEquals(I18nKeys.UI_GIT_CREDENTIAL_UNSUPPORTED, ssh.messageKey());

        GitService.SwitchResult bad = service.storeCredential(root,
            "https://repo-test.invalid/you/project.git", "ali\nce", "s3cr3t");
        assertFalse(bad.ok());
        assertEquals(I18nKeys.UI_GIT_CREDENTIAL_INVALID, bad.messageKey());
    }

    /** 读取远端 URL（发布对话框靠它判断该选中的远端是不是 http(s)）。 */
    @Test
    void remoteUrlReadsConfiguredRemote() throws Exception {
        git(root, "init", "-b", "main");
        git(root, "remote", "add", "origin", "https://repo-test.invalid/you/project.git");
        assertEquals("https://repo-test.invalid/you/project.git",
            service.remoteUrl(root, "origin"));
        assertEquals("", service.remoteUrl(root, "missing"));
        assertEquals("", service.remoteUrl(root, "-bad"));
    }

    /** 在指定 worktree 运行 git；超时或非零退出视为断言失败。 */
    private static String git(Path directory, String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(directory.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output.strip();
    }
}