package com.fablecode.workspace;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作区文件 / 文件夹的复制、移动、重命名与删除：文件树右键 Cut / Copy / Paste / Rename / Delete 的数据层。
 *
 * <p>
 * 源可以是工作区内的相对路径（树内条目），也可以是系统剪贴板带来的绝对路径（从资源管理器
 * 复制进来的外部文件 / 文件夹）；目标目录始终必须是工作区根内已存在的目录。目标重名时不覆盖，
 * 自动追加 {@code (2)}、{@code (3)}… 编号；文件夹递归复制（不跟随符号链接），
 * 剪切使用 {@link Files#move}（跨卷由 JDK 自行退化为复制后删除）。
 * </p>
 */
public final class WorkspaceFileOps {

    /** 名称里不允许出现的字符（Windows 规则；跨平台一致拒绝，避免建出另一平台打不开的条目）。 */
    private static final String ILLEGAL_NAME_CHARS = "<>:\"/\\|?*";

    /** Windows 保留设备名（不区分大小写；带扩展名同样保留）。 */
    private static final java.util.Set<String> RESERVED_NAMES = java.util.Set.of(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");

    /** 单个条目名允许的最大长度。 */
    private static final int MAX_NAME_LENGTH = 255;

    /** 构造（工具类不实例化）。 */
    private WorkspaceFileOps() {
    }

    /** 粘贴 / 重命名失败原因。 */
    public enum Error {
        /** 成功。 */
        NONE,
        /** 源路径为空、越出工作区或已不存在。 */
        INVALID_SOURCE,
        /** 目标目录为空、越出工作区、不存在或不是目录。 */
        INVALID_TARGET,
        /** 目录不能复制 / 移动到自身或其子目录。 */
        INTO_SELF,
        /** 新名称是空名、含路径分隔符 / 非法字符，或以点结尾等。 */
        INVALID_NAME,
        /** 目标目录下已存在同名条目（重命名不覆盖）。 */
        NAME_TAKEN,
        /** 磁盘操作失败（权限不足、占用、空间不足等）。 */
        IO_FAILED
    }

    /**
     * 一次复制 / 移动 / 删除的结果。
     *
     * @param ok    是否全部成功
     * @param paths 已落盘条目的相对路径（{@code /} 分隔）；删除时为被删除条目的相对路径；失败时包含之前已完成的条目
     * @param error 失败原因；成功时为 {@link Error#NONE}
     */
    public record Result(boolean ok, List<String> paths, Error error) {

        /** 数组字段归一化为不可变列表。 */
        public Result {
            paths = paths == null ? List.of() : List.copyOf(paths);
            error = error == null ? Error.NONE : error;
        }

        /** 构造失败结果。 */
        private static Result failure(Error error, List<String> completed) {
            return new Result(false, completed, error);
        }
    }

    /**
     * 在工作区内指定目录下新建空文件或空文件夹（文件树右键 New File / New Folder）。
     *
     * <p>目标目录必须是工作区根或其中已存在的目录；名称必须是单个合法条目名，同名不覆盖。
     * 新建文件写入空内容，不继承任何模板。</p>
     *
     * @param root      工作区根目录
     * @param targetDir 目标目录相对路径；空串表示工作区根
     * @param name      新条目名称（单段，不含路径）
     * @param directory true 新建文件夹，false 新建空文件
     * @return 结果（成功时 paths 为新条目相对路径）
     */
    public static Result create(Path root, String targetDir, String name, boolean directory) {
        if (root == null) {
            return Result.failure(Error.INVALID_TARGET, List.of());
        }
        Path base = root.toAbsolutePath().normalize();
        Path dir = resolveTarget(base, targetDir);
        if (dir == null) {
            return Result.failure(Error.INVALID_TARGET, List.of());
        }
        if (!isValidName(name)) {
            return Result.failure(Error.INVALID_NAME, List.of());
        }
        Path target = dir.resolve(name).normalize();
        if (!target.getParent().equals(dir)) {
            return Result.failure(Error.INVALID_NAME, List.of());
        }
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return Result.failure(Error.NAME_TAKEN, List.of());
        }
        try {
            if (directory) {
                Files.createDirectory(target);
            } else {
                Files.createFile(target);
            }
        } catch (IOException failure) {
            return Result.failure(Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                ? Error.NAME_TAKEN : Error.IO_FAILED, List.of());
        }
        return new Result(true, List.of(relativePath(base, target)), Error.NONE);
    }

    /**
     * 重命名工作区内的文件 / 文件夹（只在原目录内改名，不移动）。
     *
     * <p>
     * 新名称必须是单个合法条目名（不含路径分隔符与非法字符）；目录内已有其它同名条目时返回
     * {@link Error#NAME_TAKEN}，不覆盖；仅大小写不同的改名（同一文件）允许。
     * 名称与原名完全相同时视为无操作成功。
     * </p>
     *
     * @param root    工作区根目录
     * @param source  源相对路径（不能是工作区根）
     * @param newName 新名称（单段，不含路径）
     * @return 结果（成功时 paths 为新相对路径）
     */
    public static Result rename(Path root, String source, String newName) {
        if (root == null || source == null || source.isBlank()) {
            return Result.failure(Error.INVALID_SOURCE, List.of());
        }
        Path base = root.toAbsolutePath().normalize();
        Path entry = resolveWorkspaceEntry(base, source);
        if (entry == null) {
            return Result.failure(Error.INVALID_SOURCE, List.of());
        }
        if (!isValidName(newName)) {
            return Result.failure(Error.INVALID_NAME, List.of());
        }
        if (newName.equals(entry.getFileName().toString())) {
            return new Result(true, List.of(relativePath(base, entry)), Error.NONE);
        }
        Path target = entry.resolveSibling(newName);
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            boolean sameEntry;
            try {
                sameEntry = Files.isSameFile(entry, target);
            } catch (IOException failure) {
                sameEntry = false;
            }
            if (!sameEntry) {
                return Result.failure(Error.NAME_TAKEN, List.of());
            }
        }
        try {
            Files.move(entry, target);
        } catch (IOException failure) {
            return Result.failure(Files.exists(target, LinkOption.NOFOLLOW_LINKS)
                ? Error.NAME_TAKEN : Error.IO_FAILED, List.of());
        }
        return new Result(true, List.of(relativePath(base, target)), Error.NONE);
    }

    /**
     * 永久删除工作区内的文件 / 文件夹（文件夹递归删除，不跟随符号链接；不进入回收站）。
     *
     * <p>只接受工作区内的相对路径，且不能是工作区根自身；条目必须存在（不跟随符号链接判断）。
     * 删除符号链接时只移除链接本身，不触碰其指向目标。任一子项删除失败即返回
     * {@link Error#IO_FAILED}（可能已删除部分子项，不可恢复）。</p>
     *
     * @param root   工作区根目录
     * @param source 源相对路径（不能是工作区根）
     * @return 结果（成功时 paths 为被删除条目的相对路径）
     */
    public static Result delete(Path root, String source) {
        if (root == null || source == null || source.isBlank()) {
            return Result.failure(Error.INVALID_SOURCE, List.of());
        }
        Path base = root.toAbsolutePath().normalize();
        Path entry = resolveWorkspaceEntry(base, source);
        if (entry == null) {
            return Result.failure(Error.INVALID_SOURCE, List.of());
        }
        String relative = relativePath(base, entry);
        try {
            Files.walkFileTree(entry, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                        throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException failure)
                        throws IOException {
                    if (failure != null) {
                        throw failure;
                    }
                    Files.delete(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException | RuntimeException failure) {
            return Result.failure(Error.IO_FAILED, List.of());
        }
        return new Result(true, List.of(relative), Error.NONE);
    }

    /**
     * 条目名是否合法（单个文件名 / 文件夹名，不含路径）。
     *
     * <p>拒绝：空白、含 {@code <>:"/\|?*} 或控制字符、以点或空格结尾、{@code .}/{@code ..}、
     * Windows 保留设备名（CON / PRN / AUX / NUL / COM1-9 / LPT1-9）以及超过 255 字符。</p>
     *
     * @param name 候选名称（调用方负责先 trim，或按原样校验）
     * @return true 表示可用作条目名
     */
    public static boolean isValidName(String name) {
        if (name == null || name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            return false;
        }
        if (name.isBlank() || name.equals(".") || name.equals("..")) {
            return false;
        }
        if (name.endsWith(".") || name.endsWith(" ")) {
            return false;
        }
        for (int index = 0; index < name.length(); index++) {
            char ch = name.charAt(index);
            if (ch < 0x20 || ILLEGAL_NAME_CHARS.indexOf(ch) >= 0) {
                return false;
            }
        }
        // 保留设备名：带扩展名的 CON.txt 在 Windows 上同样不可用，按第一个点之前的部分判断。
        int dot = name.indexOf('.');
        String stem = (dot < 0 ? name : name.substring(0, dot)).toUpperCase(java.util.Locale.ROOT);
        return !RESERVED_NAMES.contains(stem);
    }

    /**
     * 复制文件 / 文件夹到目标目录。
     *
     * @param root      工作区根目录
     * @param sources   源路径列表（工作区内相对路径，或系统剪贴板来源的绝对路径）
     * @param targetDir 目标目录相对路径；空串表示工作区根
     * @return 结果
     */
    public static Result copy(Path root, List<String> sources, String targetDir) {
        return transfer(root, sources, targetDir, false);
    }

    /**
     * 移动（剪切）文件 / 文件夹到目标目录。
     *
     * @param root      工作区根目录
     * @param sources   源相对路径列表
     * @param targetDir 目标目录相对路径；空串表示工作区根
     * @return 结果
     */
    public static Result move(Path root, List<String> sources, String targetDir) {
        return transfer(root, sources, targetDir, true);
    }

    /** 复制 / 移动共用流程：先整体校验，再逐个执行。 */
    private static Result transfer(Path root, List<String> sources, String targetDir,
                                   boolean move) {
        if (root == null || sources == null || sources.isEmpty()) {
            return Result.failure(Error.INVALID_SOURCE, List.of());
        }
        Path base = root.toAbsolutePath().normalize();
        Path target = resolveTarget(base, targetDir);
        if (target == null) {
            return Result.failure(Error.INVALID_TARGET, List.of());
        }
        List<Path> resolved = new ArrayList<>(sources.size());
        for (String relative : sources) {
            Path source = resolveEntry(base, relative);
            if (source == null) {
                return Result.failure(Error.INVALID_SOURCE, List.of());
            }
            if (Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)
                    && (target.equals(source) || target.startsWith(source))) {
                return Result.failure(Error.INTO_SELF, List.of());
            }
            resolved.add(source);
        }
        List<String> done = new ArrayList<>(resolved.size());
        for (Path source : resolved) {
            try {
                Path destination = uniqueDestination(target, source.getFileName().toString());
                if (move) {
                    Files.move(source, destination);
                } else {
                    copyEntry(source, destination);
                }
                done.add(relativePath(base, destination));
            } catch (IOException | RuntimeException failure) {
                return Result.failure(Error.IO_FAILED, done);
            }
        }
        return new Result(true, done, Error.NONE);
    }

    /** 解析并校验目标目录：必须落在工作区内且是已存在的目录。 */
    private static Path resolveTarget(Path base, String targetDir) {
        String relative = targetDir == null ? "" : targetDir.replace('\\', '/').trim();
        Path dir;
        try {
            dir = relative.isBlank() ? base : base.resolve(relative).normalize();
        } catch (RuntimeException invalid) {
            return null;
        }
        if (!dir.startsWith(base) || !Files.isDirectory(dir)) {
            return null;
        }
        return dir;
    }

    /**
     * 解析并校验源条目：相对路径必须落在工作区内；绝对路径（系统剪贴板来源）必须存在且不是
     * 文件系统根。两种情况都不是工作区根，且不跟随符号链接判断存在。
     */
    private static Path resolveEntry(Path base, String source) {
        if (source == null || source.isBlank()) {
            return null;
        }
        String cleaned = source.replace('\\', '/');
        Path candidate;
        try {
            candidate = Path.of(cleaned);
        } catch (RuntimeException invalid) {
            return null;
        }
        if (candidate.isAbsolute()) {
            Path entry = candidate.toAbsolutePath().normalize();
            if (entry.getParent() == null || !Files.exists(entry, LinkOption.NOFOLLOW_LINKS)) {
                return null;
            }
            return entry;
        }
        return resolveWorkspaceEntry(base, source);
    }

    /** 只接受工作区内的相对路径：必须落在工作区内、不是工作区根且仍然存在。 */
    private static Path resolveWorkspaceEntry(Path base, String relative) {
        if (relative == null || relative.isBlank()) {
            return null;
        }
        Path entry;
        try {
            entry = base.resolve(relative.replace('\\', '/')).normalize();
        } catch (RuntimeException invalid) {
            return null;
        }
        if (!entry.startsWith(base) || entry.equals(base)
                || !Files.exists(entry, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        return entry;
    }

    /**
     * 在目标目录下取一个不冲突的落点：目标不存在就用原名，否则按 {@code name (2).ext} 递增。
     *
     * <p>点开头且没有其它点的隐藏文件（如 {@code .gitignore}）视为无扩展名，整体追加编号。</p>
     */
    private static Path uniqueDestination(Path dir, String name) {
        Path candidate = dir.resolve(name);
        if (!Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
            return candidate;
        }
        int dot = name.lastIndexOf('.');
        String stem = dot <= 0 ? name : name.substring(0, dot);
        String extension = dot <= 0 ? "" : name.substring(dot);
        for (int index = 2; ; index++) {
            candidate = dir.resolve(stem + " (" + index + ")" + extension);
            if (!Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
                return candidate;
            }
        }
    }

    /** 复制单个条目：普通文件直接复制，目录递归复制子项与子目录。 */
    private static void copyEntry(Path source, Path destination) throws IOException {
        if (!Files.isDirectory(source, LinkOption.NOFOLLOW_LINKS)) {
            Files.copy(source, destination, StandardCopyOption.COPY_ATTRIBUTES);
            return;
        }
        Files.walkFileTree(source, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs)
                    throws IOException {
                Path target = destination.resolve(source.relativize(dir).toString());
                Files.createDirectory(target);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs)
                    throws IOException {
                Path target = destination.resolve(source.relativize(file).toString());
                Files.copy(file, target, StandardCopyOption.COPY_ATTRIBUTES);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /** 工作区根 → 相对路径（统一 {@code /} 分隔）。 */
    private static String relativePath(Path base, Path path) {
        return base.relativize(path).toString().replace('\\', '/');
    }
}