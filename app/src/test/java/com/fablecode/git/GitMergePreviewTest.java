package com.fablecode.git;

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

/** 临时真实仓库验证「合并前试算」：只算不写，冲突文件准确，工作区零改动。 */
class GitMergePreviewTest {

  /** 每例独立仓库。 */
  @TempDir
  Path root;

  /** 待测服务。 */
  private final GitService service = new GitService();

  /** 造 main 与 side 两条分支，side 改 file.txt，main 留在 base。 */
  @BeforeEach
  void prepare() throws Exception {
    git("init", "-b", "main");
    git("config", "user.name", "Merge preview");
    git("config", "user.email", "test@example.invalid");
    git("config", "commit.gpgsign", "false");
    git("config", "core.autocrlf", "false");
    Files.writeString(root.resolve("file.txt"), "base\n");
    git("add", "file.txt");
    git("commit", "-m", "base");
  }

  /** 两侧改同一行：预演报冲突文件，但工作区、HEAD、索引都不动。 */
  @Test
  void reportsConflictsWithoutTouchingWorkspace() throws Exception {
    git("switch", "-c", "side");
    Files.writeString(root.resolve("file.txt"), "side\n");
    git("commit", "-am", "side edit");
    git("switch", "main");
    Files.writeString(root.resolve("file.txt"), "main\n");
    git("commit", "-am", "main edit");

    GitService.MergePreview preview = service.previewMerge(root, "main", "side");

    assertTrue(preview.supported(), preview.error());
    assertFalse(preview.clean());
    assertEquals(List.of("file.txt"), preview.conflicts());
    assertEquals("main", service.readStatus(root).branch(), "预演不能切换分支");
    assertTrue(service.readStatus(root).clean(), "预演不能弄脏工作区");
    assertEquals("main\n", Files.readString(root.resolve("file.txt")),
        "预演不能写冲突标记");
  }

  /** 只加新文件：预演即干净，冲突列表为空。 */
  @Test
  void reportsCleanMerge() throws Exception {
    git("switch", "-c", "side");
    Files.writeString(root.resolve("added.txt"), "added\n");
    git("add", "added.txt");
    git("commit", "-m", "add file");
    git("switch", "main");

    GitService.MergePreview preview = service.previewMerge(root, "main", "side");

    assertTrue(preview.supported(), preview.error());
    assertTrue(preview.clean());
    assertTrue(preview.conflicts().isEmpty());
    assertEquals("main", service.readStatus(root).branch());
    assertFalse(Files.exists(root.resolve("added.txt")), "预演不能落文件");
  }

  /** 多文件冲突按路径排序，数量与真实冲突一致。 */
  @Test
  void listsEveryConflictingPathSorted() throws Exception {
    Files.writeString(root.resolve("z.txt"), "base\n");
    Files.writeString(root.resolve("a.txt"), "base\n");
    git("add", "z.txt", "a.txt");
    git("commit", "-m", "two files");

    git("switch", "-c", "side");
    Files.writeString(root.resolve("z.txt"), "side\n");
    Files.writeString(root.resolve("a.txt"), "side\n");
    git("commit", "-am", "side edit");
    git("switch", "main");
    Files.writeString(root.resolve("z.txt"), "main\n");
    Files.writeString(root.resolve("a.txt"), "main\n");
    git("commit", "-am", "main edit");

    GitService.MergePreview preview = service.previewMerge(root, "main", "side");

    assertEquals(List.of("a.txt", "z.txt"), preview.conflicts());
  }

  /** 分支不存在时不预判（交回普通确认，由真正的合并报错），也不误报冲突。 */
  @Test
  void unknownBranchIsNotReportedAsConflict() {
    GitService.MergePreview preview = service.previewMerge(root, "main", "nope");

    assertTrue(preview.conflicts().isEmpty());
    assertFalse(preview.error().isEmpty());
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
}
