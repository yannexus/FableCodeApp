package com.fablecode.git;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Git runner 解析优先级：FABLECODE_GIT > GIT_EXECUTABLE > 自定义路径 > git。
 */
class GitRunnerTest {

    /** 环境变量优先于设置页自定义路径。 */
    @Test
    void environmentVariableWinsOverConfiguredPath() {
        Map<String, String> env = Map.of(
            GitRunner.ENV_VAR, " C:/custom/env-git.exe ",
            GitRunner.FALLBACK_ENV_VAR, "C:/fallback/git.exe");
        assertEquals("C:/custom/env-git.exe", GitRunner.resolve(env::get, "C:/settings/git.exe"));
    }

    /** 未设首选变量时读兼容变量，仍优先于设置页。 */
    @Test
    void fallbackEnvironmentVariableWinsOverConfiguredPath() {
        Map<String, String> env = Map.of(GitRunner.FALLBACK_ENV_VAR, "C:/fallback/git.exe");
        assertEquals("C:/fallback/git.exe", GitRunner.resolve(env::get, "C:/settings/git.exe"));
    }

    /** 环境变量为空或只含空白时回退到自定义路径。 */
    @Test
    void blankEnvironmentFallsBackToConfiguredPath() {
        Map<String, String> env = Map.of(GitRunner.ENV_VAR, "   ");
        assertEquals("C:/settings/git.exe", GitRunner.resolve(env::get, "  C:/settings/git.exe  "));
        assertEquals("C:/settings/git.exe", GitRunner.resolve(name -> null, "C:/settings/git.exe"));
    }

    /** 都没配时用 PATH 里的 git。 */
    @Test
    void defaultsToGitWhenNothingConfigured() {
        assertEquals("git", GitRunner.resolve(name -> null, null));
        assertEquals("git", GitRunner.resolve(name -> null, "   "));
    }

    /** 自定义路径确实被 GitService 使用：指到不存在的可执行文件时不再回退 PATH 里的 git。 */
    @Test
    void gitServiceUsesConfiguredExecutable() {
        GitService service = new GitService(() -> "fablecode-missing-git-executable-xyz");
        assertFalse(service.readStatus(Path.of(".")).available(),
            "命令应尝试不存在的自定义路径而不是 PATH 里的 git");
    }
}