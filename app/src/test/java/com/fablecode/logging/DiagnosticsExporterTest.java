package com.fablecode.logging;

import com.fablecode.runtime.AppPaths;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 诊断包导出：验证 zip 结构、敏感信息脱敏、不含工作区源码。
 */
class DiagnosticsExporterTest {

    @TempDir
    Path tempDir;

    private String previousHome;

    @AfterEach
    void restoreHome() {
        if (previousHome == null) {
            System.clearProperty(AppPaths.HOME_PROPERTY);
        } else {
            System.setProperty(AppPaths.HOME_PROPERTY, previousHome);
        }
    }

    /** 导出的 zip 含环境与脱敏设置，密钥被掩掉，且不含任何工作区源码。 */
    @Test
    void exportContainsRedactedDiagnosticsWithoutWorkspaceSource() throws Exception {
        previousHome = System.getProperty(AppPaths.HOME_PROPERTY);
        Path home = Files.createDirectories(tempDir.resolve("home"));
        Path data = Files.createDirectories(home.resolve("data"));
        Path logs = Files.createDirectories(data.resolve("logs"));
        System.setProperty(AppPaths.HOME_PROPERTY, home.toString());

        Files.writeString(data.resolve("settings.json"),
                "{\"apiKey\":\"sk-abcdefghij1234567890\",\"theme\":\"dark\"}",
                StandardCharsets.UTF_8);
        Files.writeString(logs.resolve("app-2026-12-28.log"),
                "INFO token=ghp_1234567890abcdefghij ok\n"
                        + "Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.sig\n",
                StandardCharsets.UTF_8);

        Path zip = tempDir.resolve("out").resolve("diagnostics.zip");
        assertTrue(DiagnosticsExporter.export(zip) > 0);

        List<String> names = new ArrayList<>();
        StringBuilder allContent = new StringBuilder();
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                names.add(entry.getName());
                allContent.append(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        assertTrue(names.contains("diagnostics.txt"));
        assertTrue(names.contains("settings.json"));
        assertTrue(names.contains("logs/app-2026-12-28.log"));
        assertTrue(names.contains("recent-errors.txt"));
        assertTrue(allContent.toString().contains("droppedCount="));
        assertFalse(names.stream().anyMatch(n -> n.contains("Main.java") || n.contains("src/")));

        String text = allContent.toString();
        assertFalse(text.contains("sk-abcdefghij1234567890"), "导出不得含明文 API key");
        assertFalse(text.contains("ghp_1234567890abcdefghij"), "导出不得含明文 token");
        assertFalse(text.contains("eyJhbGciOiJIUzI1NiJ9"), "导出不得含明文 JWT");
        assertTrue(text.contains("\"theme\":\"dark\""), "非敏感设置应保留");
    }

    /** 目标父目录不存在时自动创建，缺省文件名带时间戳。 */
    @Test
    void suggestedFileNameIsZipWithTimestamp() {
        String name = DiagnosticsExporter.suggestedFileName();
        assertTrue(name.startsWith("fablecode-diagnostics-"));
        assertTrue(name.endsWith(".zip"));
    }
}
