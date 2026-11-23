package com.fablecode.attachment;

import javafx.scene.input.Clipboard;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 文件附件的收集与校验：按钮选择 / 拖拽 / 剪贴板文件列表共用。
 *
 * <p>只做路径级校验（目录、丢失、重复、数量），不读取文件内容；图片文件由调用方
 * 先分流到图片链路，其余才进入这里。</p>
 */
public final class FileAttachments {

    /** 工具类禁止实例化。 */
    private FileAttachments() {
    }

    /**
     * 一次收集结果。
     *
     * @param accepted   通过校验的文件
     * @param folders    被拒绝的目录名
     * @param unreadable 丢失或不可读的文件名
     * @param overflow   超出数量上限被丢弃的文件数
     */
    public record Result(List<FileAttachment> accepted, List<String> folders,
                         List<String> unreadable, int overflow) {

        /**
         * 规范化列表字段。
         */
        public Result {
            accepted = accepted == null ? List.of() : List.copyOf(accepted);
            folders = folders == null ? List.of() : List.copyOf(folders);
            unreadable = unreadable == null ? List.of() : List.copyOf(unreadable);
            overflow = Math.max(0, overflow);
        }
    }

    /**
     * 校验并收集文件。
     *
     * @param paths     候选路径
     * @param workspace 工作区根目录，可为 null
     * @param existing  已附着的文件（按其路径去重）
     * @param maxFiles  数量上限
     * @return 收集结果
     */
    public static Result collect(List<Path> paths, Path workspace,
                                 List<FileAttachment> existing, int maxFiles) {
        List<FileAttachment> accepted = new ArrayList<>();
        List<String> folders = new ArrayList<>();
        List<String> unreadable = new ArrayList<>();
        Set<Path> seen = new HashSet<>();
        if (existing != null) {
            for (FileAttachment file : existing) {
                if (file != null && file.path() != null) {
                    seen.add(file.path());
                }
            }
        }
        int slots = Math.max(0, maxFiles - seen.size());
        int overflow = 0;
        if (paths != null) {
            for (Path path : paths) {
                if (path == null) {
                    continue;
                }
                Path absolute;
                try {
                    absolute = path.toAbsolutePath().normalize();
                } catch (InvalidPathException | SecurityException e) {
                    continue;
                }
                if (!Files.exists(absolute)) {
                    unreadable.add(fileName(absolute));
                    continue;
                }
                if (Files.isDirectory(absolute)) {
                    folders.add(fileName(absolute));
                    continue;
                }
                if (!Files.isRegularFile(absolute)) {
                    unreadable.add(fileName(absolute));
                    continue;
                }
                if (!seen.add(absolute)) {
                    continue;
                }
                if (accepted.size() >= slots) {
                    overflow++;
                    continue;
                }
                FileAttachment attachment = FileAttachment.of(absolute, workspace);
                if (attachment == null) {
                    unreadable.add(fileName(absolute));
                } else {
                    accepted.add(attachment);
                }
            }
        }
        return new Result(accepted, folders, unreadable, overflow);
    }

    /**
     * 读取系统剪贴板里的文件列表；没有文件时返回空列表。
     *
     * @return 文件路径
     */
    public static List<Path> readClipboard() {
        try {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            if (!clipboard.hasFiles()) {
                return List.of();
            }
            List<Path> paths = new ArrayList<>();
            for (File file : clipboard.getFiles()) {
                if (file != null) {
                    paths.add(file.toPath());
                }
            }
            return paths;
        } catch (RuntimeException e) {
            // 无头环境 / 剪贴板被占用：调用方按「没有文件」处理，不打断粘贴。
            return List.of();
        }
    }

    /** 取文件名；根路径没有文件名时回退完整路径。 */
    private static String fileName(Path path) {
        Path name = path.getFileName();
        return name == null ? path.toString() : name.toString();
    }
}