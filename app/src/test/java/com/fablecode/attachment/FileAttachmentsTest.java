package com.fablecode.attachment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 文件收集：目录拒绝、重复去重、数量上限与丢失提示。 */
class FileAttachmentsTest {

    @TempDir
    Path workspace;

    /** 目录单独归类，重复路径只收一次，超出上限计入 overflow。 */
    @Test
    void collectsFilesAndReportsProblems() throws Exception {
        Path first = Files.writeString(workspace.resolve("a.txt"), "a");
        Path second = Files.writeString(workspace.resolve("b.txt"), "b");
        Path folder = Files.createDirectory(workspace.resolve("sub"));

        FileAttachments.Result result = FileAttachments.collect(
                List.of(first, first, folder, second, workspace.resolve("missing.txt")),
                workspace, List.of(), 1);

        assertEquals(1, result.accepted().size());
        assertEquals("a.txt", result.accepted().get(0).name());
        assertEquals(List.of("sub"), result.folders());
        assertEquals(List.of("missing.txt"), result.unreadable());
        assertEquals(1, result.overflow());
    }

    /** 已附着的路径再次加入时跳过，不占新名额。 */
    @Test
    void skipsAlreadyAttached() throws Exception {
        Path file = Files.writeString(workspace.resolve("a.txt"), "a");
        FileAttachment existing = FileAttachment.of(file, workspace);

        FileAttachments.Result result = FileAttachments.collect(
                List.of(file), workspace, List.of(existing), 8);

        assertTrue(result.accepted().isEmpty());
        assertEquals(0, result.overflow());
    }
}