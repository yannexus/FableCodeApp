package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tag 管理（GIT_PLAN M2）：轻量 / 附注创建、列表、删除本地、推送指定远端与删除远端。
 */
class GitTagTest {

    /** 每个用例独立的临时仓库。 */
    @TempDir
    Path root;

    /** 创建轻量 tag 并出现在列表里，目标为提交短 hash。 */
    @Test
    void createLightweightTagAndList() throws Exception {
        initRepo();
        String shortHash = git("rev-parse", "--short", "HEAD").strip();

        GitService.SyncResult result = service().createTag(root, "v1.0.0", "HEAD", "", false);

        assertTrue(result.ok(), "lightweight tag should succeed: " + result.message());
        List<GitTag> tags = service().listTags(root);
        assertEquals(1, tags.size());
        assertEquals("v1.0.0", tags.get(0).name());
        assertEquals(shortHash, tags.get(0).target());
        assertFalse(tags.get(0).annotated());
        assertEquals("", tags.get(0).message());
    }

    /** 附注 tag 保存说明，列表标为 annotated 且解引用到提交。 */
    @Test
    void createAnnotatedTagStoresMessage() throws Exception {
        initRepo();
        String shortHash = git("rev-parse", "--short", "HEAD").strip();

        GitService.SyncResult result = service().createTag(root, "v2.0.0", "HEAD",
            "Release notes", true);

        assertTrue(result.ok(), "annotated tag should succeed: " + result.message());
        assertEquals("tag", git("cat-file", "-t", "v2.0.0").strip());
        GitTag tag = service().listTags(root).get(0);
        assertEquals("v2.0.0", tag.name());
        assertEquals(shortHash, tag.target());
        assertTrue(tag.annotated());
        assertEquals("Release notes", tag.message());
    }

    /** 目标可以是分支名：tag 指向该分支的提交而不是当前 HEAD。 */
    @Test
    void createTagOnBranchTarget() throws Exception {
        initRepo();
        git("checkout", "-b", "feature");
        Files.writeString(root.resolve("a.txt"), "feature\n");
        git("commit", "-am", "feature");
        git("checkout", "main");
        String featureHash = git("rev-parse", "--short", "feature").strip();
        String headHash = git("rev-parse", "--short", "HEAD").strip();
        assertNotEquals(featureHash, headHash, "precondition: branches diverge");

        GitService.SyncResult result = service().createTag(root, "feature-tag", "feature", "", false);

        assertTrue(result.ok(), "tag on branch target should succeed: " + result.message());
        assertEquals(featureHash, service().listTags(root).get(0).target());
    }

    /** 非法 tag 名一律拒绝（空格、..、尾随 .lock、起始短横线、refs/ 前缀）。 */
    @Test
    void createTagRejectsInvalidName() throws Exception {
        initRepo();
        for (String bad : List.of("", "bad name", "a..b", "-dash", "foo.lock",
            "refs/tags/x", "@", "a//b")) {
            GitService.SyncResult result = service().createTag(root, bad, "HEAD", "", false);
            assertFalse(result.ok(), "tag name should be rejected: " + bad);
            assertEquals(I18nKeys.UI_GIT_TAG_INVALID, result.messageKey(), "for " + bad);
        }
        assertTrue(service().listTags(root).isEmpty());
    }

    /** 重名 tag 拒绝，不覆盖已有 tag。 */
    @Test
    void createTagRejectsDuplicate() throws Exception {
        initRepo();
        assertTrue(service().createTag(root, "v1", "HEAD", "", false).ok());

        GitService.SyncResult duplicate = service().createTag(root, "v1", "HEAD", "", false);

        assertFalse(duplicate.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_NAME_EXISTS, duplicate.messageKey());
    }

    /** 附注 tag 必须有说明；非法控制字符拒绝。 */
    @Test
    void annotatedTagRequiresValidMessage() throws Exception {
        initRepo();
        GitService.SyncResult blank = service().createTag(root, "v1", "HEAD", "   ", true);
        assertFalse(blank.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_MESSAGE_REQUIRED, blank.messageKey());

        GitService.SyncResult control = service().createTag(root, "v1", "HEAD", "bad\u0001msg", true);
        assertFalse(control.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_MESSAGE_INVALID, control.messageKey());
        assertTrue(service().listTags(root).isEmpty());
    }

    /** 目标不存在时拒绝创建。 */
    @Test
    void createTagRejectsUnknownTarget() throws Exception {
        initRepo();
        GitService.SyncResult result = service().createTag(root, "v1", "no-such-branch", "", false);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_TARGET_INVALID, result.messageKey());
        assertTrue(service().listTags(root).isEmpty());
    }

    /** 删除本地 tag；再删已不存在的 tag 明确报 not found。 */
    @Test
    void deleteTagRemovesLocalTag() throws Exception {
        initRepo();
        assertTrue(service().createTag(root, "v1", "HEAD", "", false).ok());

        GitService.SyncResult deleted = service().deleteTag(root, "v1");

        assertTrue(deleted.ok(), "delete tag should succeed: " + deleted.message());
        assertTrue(service().listTags(root).isEmpty());
        GitService.SyncResult again = service().deleteTag(root, "v1");
        assertFalse(again.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_NOT_FOUND, again.messageKey());
    }

    /** 删除非法名字不会传给 git -d。 */
    @Test
    void deleteTagRejectsInvalidName() throws Exception {
        initRepo();
        GitService.SyncResult result = service().deleteTag(root, "--all");
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_INVALID, result.messageKey());
    }

    /** 推送指定 tag 到所选远端，然后删除远端上的该 tag。 */
    @Test
    void pushTagAndDeleteRemoteTagUseSelectedRemote() throws Exception {
        initRepo();
        Path bare = root.resolveSibling(root.getFileName() + "-remote.git");
        gitAt(root.getParent(), "init", "--bare", "-b", "main", bare.toString());
        git("remote", "add", "origin", bare.toString());
        assertTrue(service().createTag(root, "v1.0.0", "HEAD", "release", true).ok());

        GitService.SyncResult pushed = service().pushTag(root, "v1.0.0", "origin");

        assertTrue(pushed.ok(), "push tag should succeed: " + pushed.message());
        assertEquals("v1.0.0", gitAt(bare, "tag", "--list").strip());

        GitService.SyncResult deleted = service().deleteRemoteTag(root, "v1.0.0", "origin");

        assertTrue(deleted.ok(), "delete remote tag should succeed: " + deleted.message());
        assertEquals("", gitAt(bare, "tag", "--list").strip());
        // 删除远端 tag 不影响本地 tag。
        assertEquals(1, service().listTags(root).size());
    }

    /** 远端不存在 / tag 不存在都拒绝。 */
    @Test
    void tagRemoteActionsRejectUnknownRemoteOrTag() throws Exception {
        initRepo();
        GitService.SyncResult noTag = service().pushTag(root, "v9", "origin");
        assertFalse(noTag.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_NOT_FOUND, noTag.messageKey());

        assertTrue(service().createTag(root, "v1", "HEAD", "", false).ok());
        GitService.SyncResult badRemote = service().pushTag(root, "v1", "upstream");
        assertFalse(badRemote.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_REMOTE_INVALID, badRemote.messageKey());

        GitService.SyncResult badRemoteDelete = service().deleteRemoteTag(root, "v1", "upstream");
        assertFalse(badRemoteDelete.ok());
        assertEquals(I18nKeys.UI_GIT_TAG_REMOTE_INVALID, badRemoteDelete.messageKey());
    }

    /** readStatus 附带本地 tag 列表。 */
    @Test
    void readStatusIncludesTags() throws Exception {
        initRepo();
        assertTrue(service().createTag(root, "v1", "HEAD", "", false).ok());

        GitStatus status = service().readStatus(root);

        assertTrue(status.available());
        assertEquals(1, status.tags().size());
        assertEquals("v1", status.tags().get(0).name());
    }

    /** 建一个有一个提交的仓库。 */
    private void initRepo() throws Exception {
        git("init", "-b", "main");
        configureRepo();
        Files.writeString(root.resolve("a.txt"), "base\n");
        git("add", "a.txt");
        git("commit", "-m", "base");
    }

    private void configureRepo() throws Exception {
        git("config", "user.name", "Tag test");
        git("config", "user.email", "test@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
    }

    private GitService service() {
        return new GitService();
    }

    private String git(String... args) throws Exception {
        return gitAt(root, args);
    }

    private String gitAt(Path directory, String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
            .directory(directory.toFile())
            .redirectErrorStream(true)
            .start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exit = process.waitFor();
        if (exit != 0) {
            throw new IllegalStateException("git " + String.join(" ", args) + " failed: " + output);
        }
        return output;
    }
}