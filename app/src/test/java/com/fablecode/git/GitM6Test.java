package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * M6：路径过滤历史、Reflog、hunk 级 Stage / Unstage / Discard。
 */
class GitM6Test {

    @TempDir
    Path root;

    private final GitService service = new GitService();
    private Path repo;

    @BeforeEach
    void prepare() throws Exception {
        repo = root.resolve("repo");
        Files.createDirectories(repo);
        git("init", "-b", "main");
        git("config", "user.name", "M6 test");
        git("config", "user.email", "m6@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
        write("file.txt", lines("base"));
        git("add", "file.txt");
        git("commit", "-m", "base");
    }

    @Test
    void readHistoryFiltersByPath() throws Exception {
        write("other.txt", "other\n");
        git("add", "other.txt");
        git("commit", "-m", "touch other");

        GitHistory.Snapshot all = service.readHistory(repo, 20);
        GitHistory.Snapshot filtered = service.readHistory(repo, 20, "other.txt");

        assertEquals(2, all.commits().size());
        assertEquals(1, filtered.commits().size());
        assertEquals("touch other", filtered.commits().get(0).subject());
        assertEquals(GitHistory.State.ERROR,
            service.readHistory(repo, 20, "../escape").state());
    }

    @Test
    void readReflogReturnsHeadMoves() throws Exception {
        git("rev-parse", "HEAD");
        List<GitService.ReflogEntry> entries = service.readReflog(repo, 10);
        assertFalse(entries.isEmpty());
        assertTrue(entries.get(0).selector().contains("HEAD"));
        assertTrue(entries.get(0).subject().toLowerCase().contains("commit"));
    }

    @Test
    void hunkStageUnstageAndDiscardAffectOnlySelectedHunk() throws Exception {
        write("file.txt", lines("changed"));
        List<GitService.GitHunk> hunks = service.readHunks(repo, "file.txt", false);
        assertEquals(2, hunks.size(), "首尾两行改动应拆成两个 hunk");

        // Stage 第一个 hunk：索引里只暂存前半，工作区仍有未暂存后半。
        GitService.SyncResult stage = service.performHunkAction(repo, "file.txt", 0,
            GitService.HunkAction.STAGE);
        assertTrue(stage.ok(), stage.message());
        assertTrue(git("status", "--porcelain").contains("MM file.txt"));
        assertEquals(1, service.readHunks(repo, "file.txt", true).size());
        assertEquals(1, service.readHunks(repo, "file.txt", false).size());

        // Unstage 刚才暂存的 hunk：回到两段都在工作区。
        GitService.SyncResult unstage = service.performHunkAction(repo, "file.txt", 0,
            GitService.HunkAction.UNSTAGE);
        assertTrue(unstage.ok(), unstage.message());
        assertEquals(" M file.txt", git("status", "--porcelain").stripTrailing());
        assertEquals(2, service.readHunks(repo, "file.txt", false).size());

        // Discard 第二个 hunk：只恢复最后一行，第一行的修改保留。
        GitService.SyncResult discard = service.performHunkAction(repo, "file.txt", 1,
            GitService.HunkAction.DISCARD);
        assertTrue(discard.ok(), discard.message());
        String content = Files.readString(repo.resolve("file.txt"));
        assertTrue(content.startsWith("changed"));
        assertTrue(content.endsWith("base9\n"));
        assertEquals(1, service.readHunks(repo, "file.txt", false).size());
        assertEquals(I18nKeys.UI_GIT_HUNK_INVALID,
            service.performHunkAction(repo, "file.txt", 9, GitService.HunkAction.STAGE)
                .messageKey());
    }

    private static String lines(String edge) {
        StringBuilder builder = new StringBuilder();
        builder.append(edge).append("0\n");
        for (int i = 1; i <= 8; i++) {
            builder.append("line").append(i).append("\n");
        }
        builder.append(edge).append("9\n");
        return builder.toString();
    }

    private void write(String name, String content) throws Exception {
        Files.writeString(repo.resolve(name), content);
    }

    private String git(String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(repo.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output;
    }
}