package com.fablecode.workspace;

import com.fablecode.git.GitService;
import com.fablecode.git.GitStatus;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 工作区服务：扫描项目目录、读取文件、汇总 Git 状态。
 *
 * <p>
 * UI 不直接访问文件系统或执行 git；这里统一做路径校验、目录剪枝与体积上限，
 * 返回 {@link WorkspaceSnapshot} / {@link FileContent} 这样的应用层结果。
 * 扫描是纯内存计算，调用方负责放到后台线程（DESIGN.md §12）。
 * </p>
 */
public final class WorkspaceService {

    /** 单次扫描最多返回的文件数，防止大仓库拖垮界面。 */
    static final int MAX_FILES = 2000;

    /** 目录遍历最大深度。 */
    private static final int MAX_DEPTH = 12;

    /** 单个文件读取上限（字节）；超出部分截断。 */
    static final int MAX_FILE_BYTES = 512 * 1024;

    /** 判断二进制时检查的字节数。 */
    private static final int BINARY_SNIFF_BYTES = 8000;

    /** 不进入的目录（构建产物、依赖缓存与 IDE 元数据）。 */
    private static final Set<String> IGNORED_DIRECTORIES = Set.of(
            ".git", ".hg", ".svn", ".idea", ".vscode", ".gradle", ".mvn", "target", "build",
            "out", "bin", "obj", "node_modules", "dist", "coverage", ".venv", "venv",
            "__pycache__", ".cache");

    /** Git 服务。 */
    private final GitService gitService;

    /**
     * 生产构造。
     */
    public WorkspaceService() {
        this(new GitService());
    }

    /**
     * 可注入构造（测试用）。
     *
     * @param gitService Git 服务
     */
    WorkspaceService(GitService gitService) {
        this.gitService = gitService;
    }

    /**
     * 切换 Git 分支。
     *
     * @param root   项目根目录
     * @param branch 目标分支
     * @param expectedBranch 确认时的源分支
     * @param dirtyConfirmed 是否已确认未提交更改风险
     * @return 结果
     */
    public GitService.SwitchResult switchBranch(Path root, String branch,
                                                String expectedBranch, boolean dirtyConfirmed) {
        return gitService.switchBranch(root, branch, expectedBranch, dirtyConfirmed);
    }

    /**
     * 扫描项目目录。
     *
     * @param root 项目根目录
     * @return 快照；目录不存在时返回带错误的空快照
     */
    public WorkspaceSnapshot scan(Path root) {
        return scan(root, () -> false);
    }

    /**
     * 扫描项目目录，并支持协作取消。
     *
     * <p>目录遍历不设节点上限（只限文件数与深度），慢盘 / 大量空目录时可能跑很久；
     * 工作区已切换或关闭时通过 {@code cancelled} 立即终止遍历，避免下一次刷新排在旧任务后面。</p>
     *
     * @param root      项目根目录
     * @param cancelled 取消判定；返回 true 时停止遍历
     * @return 快照；目录不存在时返回带错误的空快照
     */
    public WorkspaceSnapshot scan(Path root, java.util.function.BooleanSupplier cancelled) {
        if (root == null) {
            return new WorkspaceSnapshot(null, List.of(), List.of(),
                    new GitStatus("", true, List.of(), "no directory"), "no directory");
        }
        Path normalized = root.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalized)) {
            return new WorkspaceSnapshot(normalized, List.of(), List.of(),
                    new GitStatus("", true, List.of(), "not a directory"), "not a directory");
        }

        GitStatus status = gitService.readStatus(normalized);
        Map<String, String> marks = marks(status);
        List<WorkspaceFile> files = new ArrayList<>();
        try {
            Files.walkFileTree(normalized, EnumSet.noneOf(java.nio.file.FileVisitOption.class),
                    MAX_DEPTH, new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult preVisitDirectory(Path dir,
                                                                 BasicFileAttributes attrs) {
                            if (cancelled.getAsBoolean()) {
                                return FileVisitResult.TERMINATE;
                            }
                            if (!dir.equals(normalized) && ignored(dir)) {
                                return FileVisitResult.SKIP_SUBTREE;
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                            if (cancelled.getAsBoolean()) {
                                return FileVisitResult.TERMINATE;
                            }
                            if (files.size() >= MAX_FILES) {
                                return FileVisitResult.TERMINATE;
                            }
                            if (!attrs.isRegularFile()) {
                                return FileVisitResult.CONTINUE;
                            }
                            String relative = relative(normalized, file);
                            if (!relative.isBlank()) {
                                files.add(new WorkspaceFile(relative, marks.getOrDefault(relative, "")));
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFileFailed(Path file, IOException exc) {
                            // 单个文件读不到（权限 / 占用）不应中断整棵树
                            return FileVisitResult.CONTINUE;
                        }
                    });
        } catch (IOException e) {
            return new WorkspaceSnapshot(normalized, List.of(), List.of(), status,
                    String.valueOf(e.getMessage()));
        }

        files.sort(Comparator.comparing(WorkspaceFile::path, String.CASE_INSENSITIVE_ORDER));
        // 已被取消时不再执行额外的 git 调用，让下一次刷新尽快开始。
        List<String> branches = status.available() && !cancelled.getAsBoolean()
                ? gitService.listBranches(normalized) : List.of();
        return new WorkspaceSnapshot(normalized, files, branches, status, null);
    }

    /**
     * 读取只读文件内容。
     *
     * @param root         项目根目录
     * @param relativePath 相对路径
     * @param modified     是否有未提交变更
     * @return 文件内容；路径非法 / 文件不存在时为空
     */
    public Optional<FileContent> readFile(Path root, String relativePath, boolean modified) {
        if (root == null || relativePath == null || relativePath.isBlank()) {
            return Optional.empty();
        }
        Path base = root.toAbsolutePath().normalize();
        Path file = base.resolve(relativePath.replace('\\', '/')).normalize();
        if (!file.startsWith(base) || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            long size = Files.size(file);
            byte[] bytes;
            boolean truncated = size > MAX_FILE_BYTES;
            if (truncated) {
                try (var input = Files.newInputStream(file)) {
                    bytes = input.readNBytes(MAX_FILE_BYTES);
                }
            } else {
                bytes = Files.readAllBytes(file);
            }
            boolean binary = isBinary(bytes);
            String content = binary ? "" : new String(bytes, StandardCharsets.UTF_8);
            return Optional.of(new FileContent(relativePath.replace('\\', '/'), languageOf(file),
                    content, modified, binary, truncated));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /**
     * 目录是否应跳过。
     *
     * @param dir 目录
     * @return 跳过为 {@code true}
     */
    private static boolean ignored(Path dir) {
        Path name = dir.getFileName();
        return name != null && IGNORED_DIRECTORIES.contains(name.toString());
    }

    /**
     * 相对路径（{@code /} 分隔）。
     *
     * @param root 根目录
     * @param file 文件
     * @return 相对路径
     */
    private static String relative(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    /**
     * 简单二进制嗅探：前 8KB 出现 NUL 即视为二进制。
     *
     * @param bytes 内容
     * @return 二进制为 {@code true}
     */
    private static boolean isBinary(byte[] bytes) {
        int limit = Math.min(bytes.length, BINARY_SNIFF_BYTES);
        for (int index = 0; index < limit; index++) {
            if (bytes[index] == 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按扩展名给出语言展示值。
     *
     * @param file 文件
     * @return 语言
     */
    static String languageOf(Path file) {
        String name = file.getFileName() == null
                ? "" : file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1);
        return switch (extension) {
            case "java" -> "Java";
            case "kt", "kts" -> "Kotlin";
            case "js", "mjs", "cjs" -> "JavaScript";
            case "ts" -> "TypeScript";
            case "tsx" -> "TSX";
            case "jsx" -> "JSX";
            case "xml", "pom" -> "XML";
            case "json" -> "JSON";
            case "md", "markdown" -> "Markdown";
            case "properties" -> "properties";
            case "css" -> "CSS";
            case "html", "htm" -> "HTML";
            case "yml", "yaml" -> "YAML";
            case "toml" -> "TOML";
            case "sh", "bash" -> "Shell";
            case "ps1" -> "PowerShell";
            case "py" -> "Python";
            case "go" -> "Go";
            case "rs" -> "Rust";
            case "c", "h" -> "C";
            case "cpp", "cc", "hpp" -> "C++";
            case "cs" -> "C#";
            case "sql" -> "SQL";
            case "txt", "log", "gitignore" -> "Text";
            default -> "Text";
        };
    }

    /**
     * 从 porcelain 输出提取「路径 → 标记」。
     *
     * @param status Git 状态
     * @return 标记表
     */
    static Map<String, String> marks(GitStatus status) {
        Map<String, String> marks = new HashMap<>();
        if (status == null || status.changes().isEmpty()) {
            return marks;
        }
        for (String line : status.changes()) {
            if (line == null || line.length() < 3) {
                continue;
            }
            String xy = line.substring(0, 2);
            String path = pathOf(line.substring(2));
            if (path.isBlank()) {
                continue;
            }
            String mark;
            if ("??".equals(xy)) {
                mark = "U";
            } else if (xy.indexOf('D') >= 0) {
                mark = "D";
            } else if (xy.indexOf('A') >= 0) {
                mark = "A";
            } else {
                mark = "M";
            }
            marks.merge(path, mark, WorkspaceService::strongerMark);
        }
        return marks;
    }

    /**
     * 同路径出现多条记录时取更醒目的一种。
     *
     * @param first  已有标记
     * @param second 新标记
     * @return 合并结果
     */
    private static String strongerMark(String first, String second) {
        List<String> priority = List.of("U", "A", "D", "M");
        return priority.indexOf(first) <= priority.indexOf(second) ? first : second;
    }

    /**
     * 从 porcelain 行的路径段取真实路径（处理重命名与引号）。
     *
     * @param raw 路径段
     * @return 相对路径
     */
    private static String pathOf(String raw) {
        return com.fablecode.git.GitPaths.parse(raw);
    }

    /**
     * 文件是否在忽略目录下（供外部路径校验用）。
     *
     * @param relativePath 相对路径
     * @return 在忽略目录下为 {@code true}
     */
    static boolean ignoredPath(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            return true;
        }
        for (String segment : relativePath.replace('\\', '/').split("/")) {
            if (IGNORED_DIRECTORIES.contains(segment)) {
                return true;
            }
        }
        return false;
    }
}
