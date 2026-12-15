package com.fablecode.git;

import java.io.IOException;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Git 服务：只读状态 + 受控的分支切换。
 *
 * <p>UI 层不直接执行 git 命令；本服务固定参数、限定超时。当前提供分支 / 上游计数 / 工作区变更 /
 * 本地分支列表读取，以及 {@link #switchBranch(Path, String, String, boolean)}。</p>
 */
public final class GitService {

    /** git 命令超时秒数。 */
    private static final long TIMEOUT_SECONDS = 5L;

    /** 分支切换超时秒数（checkout 可能触发文件写入）。 */
    private static final long SWITCH_TIMEOUT_SECONDS = 20L;

    /** fetch / pull / merge 超时秒数：远端可能很慢，但不能无限挂在后台线程上。 */
    private static final long SYNC_TIMEOUT_SECONDS = 60L;

    /** 单文件 diff 超时秒数：大文件 / 慢仓库比状态查询慢，但也不能无限等。 */
    private static final long DIFF_TIMEOUT_SECONDS = 10L;

    /** 历史读取超时秒数：{@code --all} 首次遍历在超大型仓库上也要给足时间。 */
    private static final long HISTORY_TIMEOUT_SECONDS = 10L;

    /** 提交详情超时秒数：正文与文件清单各一条命令，大提交（上千文件）也要够。 */
    private static final long DETAIL_TIMEOUT_SECONDS = 10L;

    /** diff 文本上限（字符数）：超出后按行截断，避免把整个大文件塞进节点。 */
    private static final int MAX_DIFF_CHARS = 400_000;

    /** 详情里最多列出的变更文件数：巨型提交只给前 N 条并标记截断。 */
    private static final int MAX_DETAIL_FILES = 400;

    /**
     * 提交引用白名单：4–40 位十六进制。
     *
     * <p>hash 会被拼进 argv，以 {@code -} 开头的「引用」能被 git 当成选项（如 {@code --output}），
     * 所以这里先做形态校验，非法一律不执行命令。</p>
     */
    private static final Pattern REVISION = Pattern.compile("[0-9a-fA-F]{4,40}");

    /** 上游计数段，如 {@code [ahead 1, behind 2]}。 */
    private static final Pattern TRACKING = Pattern.compile("\\[([^\\]]*)]");

    /** {@code ahead N} 计数。 */
    private static final Pattern AHEAD = Pattern.compile("ahead (\\d+)");

    /** {@code behind N} 计数。 */
    private static final Pattern BEHIND = Pattern.compile("behind (\\d+)");

    /**
     * 读取指定目录的 Git 状态。
     *
     * @param directory 工作目录
     * @return 状态快照；非 Git 仓库或 git 不可用时返回带错误信息的快照
     */
    public GitStatus readStatus(Path directory) {
        CommandResult result = readCommand(directory,
                "git", "-c", "core.quotePath=false", "status", "--porcelain=v1", "--branch",
                // 未跟踪目录必须逐文件列出：默认把整个新目录压成一行（路径带尾斜杠），
                // 面板会显示目录名、拿不到文件名，文件树也标不到具体文件。
                "--untracked-files=all");
        return result.error() == null ? parseStatus(result.output().strip())
                : new GitStatus("", true, List.of(), result.error());
    }

    /**
     * 读取单个文件「已提交版本 → 工作区」的只读 diff。
     *
     * <p>命令固定为 {@code git diff --no-color --no-ext-diff --unified=3 HEAD -- <path>}，
     * 因此一把能同时看到已暂存与未暂存的改动，不需要三态切换。没有提交历史（HEAD 不存在）的
     * 仓库降级为 index 与工作区两段 diff 拼接；未跟踪文件由调用方合成「全部新增」。</p>
     *
     * @param directory 工作目录
     * @param path      文件相对路径（{@code /} 分隔）
     * @return diff 结果；失败时 {@link DiffResult#error()} 非空
     */
    public DiffResult readDiff(Path directory, String path) {
        if (directory == null || path == null || path.isBlank()) {
            return new DiffResult("", false, false, "");
        }
        String relative = path.replace('\\', '/');
        CommandResult result = runDiff(directory, "HEAD", relative);
        if (result.error() != null && looksLikeMissingHead(result.error())) {
            // 首次提交之前没有 HEAD：分别取 index 与工作区，拼成一段可读的 diff。
            StringBuilder joined = new StringBuilder();
            CommandResult cached = runDiff(directory, "--cached", relative);
            if (cached.error() == null && !cached.output().isBlank()) {
                joined.append(cached.output());
            }
            CommandResult worktree = runDiff(directory, null, relative);
            if (worktree.error() == null && !worktree.output().isBlank()) {
                if (!joined.isEmpty() && !joined.toString().endsWith("\n")) {
                    joined.append('\n');
                }
                joined.append(worktree.output());
            }
            if (joined.isEmpty()) {
                return worktree.error() == null ? new DiffResult("", false, false, "")
                        : new DiffResult("", false, false, worktree.error());
            }
            result = new CommandResult(joined.toString(), null);
        }
        if (result.error() != null) {
            return new DiffResult("", false, false, result.error());
        }
        return toDiffResult(result);
    }

    /**
     * 读取某次提交里单个文件的 diff（页签 {@code commit:<hash>:<path>} 的数据源）。
     *
     * <p>提交是不可变对象，因此这条结果不需要随工作区刷新重读；根提交也由 {@code git show}
     * 正常给出「全部新增」，不需要像工作区 diff 那样降级。</p>
     *
     * @param directory 工作目录
     * @param hash      提交 hash（4–40 位十六进制）
     * @param path      文件相对路径（{@code /} 分隔）
     * @return diff 结果；参数非法时返回空结果
     */
    public DiffResult readCommitDiff(Path directory, String hash, String path) {
        if (directory == null || !isRevision(hash) || path == null || path.isBlank()) {
            return new DiffResult("", false, false, "");
        }
        String relative = path.replace('\\', '/');
        CommandResult result = readCommand(directory, DIFF_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "show", "--no-color", "--no-ext-diff",
                "--unified=3", "--format=", hash, "--", relative);
        if (result.error() != null) {
            return new DiffResult("", false, false, result.error());
        }
        return toDiffResult(result);
    }

    /**
     * 把 diff 命令输出折成结果：识别二进制、超长截断到行边界。
     *
     * @param result 命令结果（成功）
     * @return diff 结果
     */
    private static DiffResult toDiffResult(CommandResult result) {
        String text = result.output();
        boolean binary = text.contains("Binary files ") && text.contains(" differ");
        boolean truncated = text.length() > MAX_DIFF_CHARS;
        if (truncated) {
            int cut = text.lastIndexOf('\n', MAX_DIFF_CHARS);
            text = text.substring(0, cut > 0 ? cut : MAX_DIFF_CHARS);
        }
        return new DiffResult(text, binary, truncated, "");
    }

    /**
     * 读取单条提交的详情：完整正文 + 变更文件（状态与增删行数）。
     *
     * <p>正文与文件清单分两条命令读：{@code --name-status} 与 {@code --numstat} 同时给时
     * git 只输出前者（后写的选项覆盖前一个），所以必须分开跑，再按输出顺序逐条对齐。
     * 合并提交不带 {@code -m}，文件清单为空——这正是「这次合并自身没有改动」的语义。</p>
     *
     * @param directory 工作目录
     * @param hash      提交 hash（4–40 位十六进制）
     * @return 详情；失败时 {@link CommitDetail#error()} 非空
     */
    public CommitDetail readCommitDetail(Path directory, String hash) {
        if (directory == null || !Files.isDirectory(directory) || !isRevision(hash)) {
            return CommitDetail.failed("invalid commit reference");
        }
        CommandResult body = readCommand(directory, DETAIL_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "show", "-s", "--format=%B", hash);
        if (body.error() != null) {
            return CommitDetail.failed(body.error());
        }
        CommandResult names = readCommand(directory, DETAIL_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "show", "--no-color", "--no-ext-diff",
                "--format=", "--name-status", "-M", hash);
        if (names.error() != null) {
            return CommitDetail.failed(names.error());
        }
        CommandResult stats = readCommand(directory, DETAIL_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "show", "--no-color", "--no-ext-diff",
                "--format=", "--numstat", "-M", hash);
        List<CommitDetail.FileChange> files = parseFileChanges(names.output(),
                stats.error() == null ? stats.output() : "");
        boolean truncated = files.size() > MAX_DETAIL_FILES;
        if (truncated) {
            files = files.subList(0, MAX_DETAIL_FILES);
        }
        return new CommitDetail(body.output(), files, truncated, "");
    }

    /**
     * 解析 {@code --name-status} 与 {@code --numstat} 两段输出并按顺序对齐（包内可见，便于单测）。
     *
     * <p>两段输出的条目顺序一致，所以按下标对齐而不是按路径匹配：重命名在 numstat 里是
     * {@code old => new} 或 {@code {a => b}} 形态，与 name-status 的三字段行拼不出同一个键。</p>
     *
     * @param nameStatus {@code --name-status} 输出
     * @param numStat    {@code --numstat} 输出；空串表示没有计数
     * @return 变更文件
     */
    static List<CommitDetail.FileChange> parseFileChanges(String nameStatus, String numStat) {
        List<int[]> counts = new ArrayList<>();
        if (numStat != null) {
            for (String line : numStat.split("\\R")) {
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split("\t", 3);
                if (fields.length < 3) {
                    continue;
                }
                counts.add(new int[] {parseCount(fields[0]), parseCount(fields[1])});
            }
        }
        List<CommitDetail.FileChange> files = new ArrayList<>();
        if (nameStatus == null) {
            return files;
        }
        int index = 0;
        for (String line : nameStatus.split("\\R")) {
            if (line.isBlank()) {
                continue;
            }
            String[] fields = line.split("\t");
            if (fields.length < 2) {
                continue;
            }
            // 重命名 / 复制是「状态 + 旧路径 + 新路径」，展示用最后一段（新路径）。
            String status = fields[0];
            String path = fields[fields.length - 1];
            int additions = -1;
            int deletions = -1;
            if (index < counts.size()) {
                additions = counts.get(index)[0];
                deletions = counts.get(index)[1];
            }
            files.add(new CommitDetail.FileChange(status, path, additions, deletions));
            index++;
        }
        return files;
    }

    /**
     * 解析 numstat 的行数；二进制文件是 {@code -}，按 -1 处理。
     *
     * @param value 字段原文
     * @return 行数；无法解析时为 -1
     */
    private static int parseCount(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * hash 形态是否合法（4–40 位十六进制）。
     *
     * @param hash 提交 hash
     * @return true 表示可以安全地拼进 git 命令
     */
    static boolean isRevision(String hash) {
        return hash != null && REVISION.matcher(hash).matches();
    }

    /**
     * 执行一段 diff 命令。
     *
     * @param directory 工作目录
     * @param revision  {@code HEAD} / {@code --cached}；{@code null} 表示 index ↔ 工作区
     * @param path      文件相对路径
     * @return 命令结果
     */
    private static CommandResult runDiff(Path directory, String revision, String path) {
        java.util.List<String> command = new java.util.ArrayList<>(java.util.List.of(
                "git", "-c", "core.quotePath=false",
                "diff", "--no-color", "--no-ext-diff", "--unified=3"));
        if (revision != null) {
            command.add(revision);
        }
        command.add("--");
        command.add(path);
        return readCommand(directory, DIFF_TIMEOUT_SECONDS, command.toArray(String[]::new));
    }

    /**
     * 错误信息是否表示仓库还没有任何提交。
     *
     * @param error git 的 stderr
     * @return true 表示 HEAD 不存在
     */
    private static boolean looksLikeMissingHead(String error) {
        String lower = error.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("ambiguous argument 'head'")
                || lower.contains("unknown revision")
                || lower.contains("bad revision 'head'")
                || lower.contains("does not have any commits yet");
    }

    /**
     * 单文件 diff 结果。
     *
     * @param text      unified diff 文本；无改动时为空串
     * @param binary    是否为二进制文件（git 只输出一行 {@code Binary files ... differ}）
     * @param truncated 是否因超过上限被截断
     * @param error     失败原因；成功时为空串
     */
    public record DiffResult(String text, boolean binary, boolean truncated, String error) {

        /** 规范字段。 */
        public DiffResult {
            text = text == null ? "" : text;
            error = error == null ? "" : error;
        }

        /** 读取是否成功。 */
        public boolean available() {
            return error.isEmpty();
        }

        /** 是否没有任何可显示的改动。 */
        public boolean empty() {
            return available() && !binary && text.isBlank();
        }
    }
    /**
     * 读取提交历史（所有分支 + 远端跟踪 + 标签）。
     *
     * <p>命令固定为 {@code git log --all --date-order -n <limit> -z}，字段用 {@code \u001f}
     * 分隔、提交用 NUL 分隔：主题里的任何可打印字符都不会让解析错位。只取列表需要的单行字段，
     * 提交正文由详情面板按选中提交单独读取（P1 尚无详情面板）。</p>
     *
     * @param directory 工作目录
     * @param limit     最多读取的提交数；{@code <= 0} 用默认上限
     * @return 历史快照；非仓库 / 空仓库 / 超时分别有自己的状态
     */
    public GitHistory.Snapshot readHistory(Path directory, int limit) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new GitHistory.Snapshot(GitHistory.State.NO_REPO, List.of(), false, "");
        }
        int cap = limit <= 0 ? GitHistory.DEFAULT_LIMIT : limit;
        CommandResult result = readCommand(directory, HISTORY_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "log", "--all", "--date-order",
                "-n", Integer.toString(cap), "-z",
                "--pretty=format:%H%x1f%h%x1f%P%x1f%an%x1f%at%x1f%D%x1f%s");
        if (result.error() != null) {
            if (GitHistory.isNotRepository(result.error())) {
                return new GitHistory.Snapshot(GitHistory.State.NO_REPO, List.of(), false, "");
            }
            // 刚 init 的仓库没有 HEAD：git log 直接失败，这里按「还没有提交」处理。
            if (GitHistory.isEmptyRepository(result.error())) {
                return GitHistory.Snapshot.empty();
            }
            return new GitHistory.Snapshot(GitHistory.State.ERROR, List.of(), false, result.error());
        }
        List<GitHistory.Commit> commits = GitHistory.parse(result.output());
        return new GitHistory.Snapshot(GitHistory.State.OK, commits, commits.size() >= cap, "");
    }

    /**
     * 读取本地分支名（排序后返回）。
     *
     * @param directory 工作目录
     * @return 分支名列表；非仓库或 git 不可用时为空
     */
    public List<String> listBranches(Path directory) {
        List<String> output = run(directory, "git", "for-each-ref", "--format=%(refname:short)",
                "refs/heads");
        if (output == null) {
            return List.of();
        }
        return output.stream().filter(line -> !line.isBlank()).map(String::trim).sorted().toList();
    }

    /**
     * 切换分支。
     *
     * <p>只接受实际存在的本地分支；执行前复检源分支与脏状态。
     * 命令失败返回 Git 原文与可翻译摘要 key，不自动 stash、commit 或强制覆盖。</p>
     *
     * @param directory 工作目录
     * @param branch    目标分支
     * @param expectedBranch 确认时的源分支
     * @param dirtyConfirmed 是否已确认未提交更改风险
     * @return 结果
     */
    public synchronized SwitchResult switchBranch(Path directory, String branch,
                                                  String expectedBranch, boolean dirtyConfirmed) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_switch_request from={0} to={1}", expectedBranch, branch);
        SwitchResult result = doSwitch(directory, branch, expectedBranch, dirtyConfirmed);
        AppLog.info(LogChannel.GIT, "branch_switch_result from={0} to={1} ok={2} elapsedMs={3} key={4} detail={5}",
                expectedBranch, branch, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_switch_blocked_or_failed key={0}", result.messageKey());
        }
        return result;
    }

    /** 重新检查本地分支、源分支和脏状态；Git 自身负责阻止覆盖冲突文件。 */
    private SwitchResult doSwitch(Path directory, String branch, String expectedBranch,
                                  boolean dirtyConfirmed) {
        if (directory == null || branch == null || branch.isBlank()
                || branch.startsWith("-") || branch.chars().anyMatch(Character::isWhitespace)
                || !listBranches(directory).contains(branch)) {
            return failure(I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        GitStatus status = readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (!status.clean() && !dirtyConfirmed) {
            return failure(I18nKeys.UI_GIT_SWITCH_DIRTY);
        }
        // --no-guess 禁止隐式检出远程分支；不传 force/discard，保留 Git 的冲突保护。
        return runSwitch(directory, "switch", "--no-guess", "--", branch);
    }

    /**
     * 新建本地分支并切换过去（{@code git switch -c <name>}）。
     *
     * <p>预检与 {@link #switchBranch(Path, String, String, boolean)} 同构：名字合法、本地还没有同名分支、
     * 源分支未变、脏状态已确认。未提交的更改会跟着带到新分支（不 stash、不 commit），因此脏工作区
     * 需要先确认。</p>
     *
     * @param directory      工作目录
     * @param name           新分支名
     * @param expectedBranch 确认时的源分支
     * @param dirtyConfirmed 是否已确认未提交更改会跟随到新分支
     * @return 结果
     */
    public synchronized SwitchResult createBranch(Path directory, String name, String expectedBranch,
                                                  boolean dirtyConfirmed) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_create_request from={0} to={1}", expectedBranch, name);
        SwitchResult result = doCreateBranch(directory, name, expectedBranch, dirtyConfirmed);
        AppLog.info(LogChannel.GIT,
                "branch_create_result from={0} to={1} ok={2} elapsedMs={3} key={4} detail={5}",
                expectedBranch, name, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_create_failed key={0}", result.messageKey());
        }
        return result;
    }

    /** 建分支前复检：名字合法且不重名、源分支未变、脏状态已确认。 */
    private SwitchResult doCreateBranch(Path directory, String name, String expectedBranch,
                                        boolean dirtyConfirmed) {
        String branch = name == null ? "" : name.trim();
        if (directory == null || !isValidBranchName(branch)) {
            return failure(I18nKeys.UI_GIT_CREATE_INVALID);
        }
        if (listBranches(directory).contains(branch)) {
            return failure(I18nKeys.UI_GIT_CREATE_EXISTS);
        }
        GitStatus status = readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (!status.clean() && !dirtyConfirmed) {
            return failure(I18nKeys.UI_GIT_SWITCH_DIRTY);
        }
        // -c 直接建分支并切过去；不传 force/discard，冲突仍由 Git 拦下。
        return runSwitch(directory, "switch", "--no-guess", "-c", branch);
    }

    /**
     * 分支名能否作为新的本地分支（{@code git check-ref-format} 的常用子集）。
     *
     * <p>只挡明显会被 Git 拒绝或会被当成选项的输入：空白、控制字符、`~^:?*[\`、`..`、`@{`、
     * 首尾 `/`、末尾 `.` 或 `.lock`、以 `-` 开头以及保留名 `@` / `HEAD`。</p>
     *
     * @param name 分支名
     * @return true 表示可以尝试创建
     */
    public static boolean isValidBranchName(String name) {
        if (name == null) {
            return false;
        }
        // 首尾空白不做自动修剪：调用方先 trim 再传，避免「输入里带空格」被静默改写成另一个分支名。
        String value = name;
        if (value.isEmpty() || !value.equals(value.trim()) || value.startsWith("-")
                || value.startsWith("/") || value.endsWith("/") || value.endsWith(".")
                || value.endsWith(".lock") || value.contains("..") || value.contains("@{")
                || value.contains("//") || value.equals("@") || value.equals("HEAD")) {
            return false;
        }
        return value.chars().noneMatch(code -> Character.isWhitespace(code) || code < 0x20
                || code == 0x7f || "~^:?*[\\".indexOf(code) >= 0);
    }

    /**
     * 执行一次 {@code git switch}（切换或 {@code -c} 新建）并收集输出。
     *
     * @param directory 工作目录
     * @param args      {@code switch} 之后的参数
     * @return 结果
     */
    private SwitchResult runSwitch(Path directory, String... args) {
        List<String> command = new ArrayList<>(args.length + 1);
        command.add("git");
        command.addAll(List.of(args));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return new SwitchResult(false, String.valueOf(e.getMessage()), I18nKeys.UI_GIT_SWITCH_FAILED);
        }
        // 边运行边排空管道，避免大量文件警告填满 stdout 后 waitFor 卡住。
        StringBuffer output = new StringBuffer();
        Thread reader = Thread.ofVirtual().start(() -> {
            try (var stream = process.inputReader(StandardCharsets.UTF_8)) {
                char[] buffer = new char[2048];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    int remaining = Math.max(0, 16_384 - output.length());
                    output.append(buffer, 0, Math.min(count, remaining));
                }
            } catch (IOException ignored) {
                // 超时或取消时进程销毁会关闭流；结果由调用线程报告。
            }
        });
        try {
            if (!process.waitFor(SWITCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return failure(I18nKeys.UI_GIT_SWITCH_TIMEOUT);
            }
            reader.join(1000);
            return new SwitchResult(process.exitValue() == 0, output.toString().strip(),
                    process.exitValue() == 0 ? "" : I18nKeys.UI_GIT_SWITCH_FAILED);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return failure(I18nKeys.UI_GIT_SWITCH_FAILED);
        }
    }

    /** 创建带可翻译摘要的失败结果。 */
    private static SwitchResult failure(String key) {
        return new SwitchResult(false, "", key);
    }

    /** 分支切换结果：第三方输出与应用文案 key 分开传递。 */
    public record SwitchResult(boolean ok, String message, String messageKey) {
    }

    /**
     * 手动 fetch：只更新远端引用，不改工作区。
     *
     * @param directory 工作目录
     * @return 结果
     */
    public synchronized SyncResult fetch(Path directory) {
        return sync(directory, "fetch", "git", "fetch", "--prune");
    }

    /**
     * 手动 pull：抓取并合并上游，保留 Git 自身的冲突保护。
     *
     * @param directory 工作目录
     * @return 结果
     */
    public synchronized SyncResult pull(Path directory) {
        return sync(directory, "pull", "git", "pull", "--no-edit");
    }

    /**
     * 手动 merge：把当前分支的上游合并进来；没有上游时由 Git 明确报错。
     *
     * @param directory 工作目录
     * @return 结果
     */
    public synchronized SyncResult merge(Path directory) {
        return sync(directory, "merge", "git", "merge", "--no-edit", "@{upstream}");
    }

    /**
     * 手动 commit：先自动暂存全部改动，再以给定信息提交。
     *
     * <p>面板不提供逐文件 stage，所以这里显式 {@code git add -A} 后提交全部改动。
     * 提交信息逐字作为独立 argv 传入，不经 shell，拒空白与换行控制符。</p>
     *
     * @param directory 工作目录
     * @param message   提交信息
     * @return 结果
     */
    public synchronized SyncResult commit(Path directory, String message) {
        if (message == null || message.isBlank()) {
            return new SyncResult(false, "empty commit message");
        }
        String text = message.strip();
        if (text.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7f)) {
            return new SyncResult(false, "invalid commit message");
        }
        SyncResult staged = sync(directory, "commit", "git", "add", "-A");
        if (!staged.ok()) {
            return staged;
        }
        return sync(directory, "commit", "git", "commit", "-m", text);
    }

    /**
     * 回滚选中的变更：已跟踪文件退回 HEAD，新增未提交文件删除。
     *
     * <p>
     * 分两步，顺序不能反：先 {@code git restore --staged} 把索引退回 HEAD（新增文件退成未跟踪、
     * 已暂存修改退成未暂存），再 {@code git restore --worktree} 把工作区退回索引。反过来的话
     * 「已暂存修改」只会回到暂存版本，看起来像没生效。
     * </p>
     *
     * <p>
     * {@code deletePaths} 是「已暂存的新增文件」：HEAD 里没有它，取消暂存后就成了未跟踪文件，
     * 只有删掉才算真正回到 HEAD。路径必须落在仓库内，越界一律拒绝，不做任何删除。
     * </p>
     *
     * @param directory    仓库根目录
     * @param restorePaths 需要退回 HEAD 的已跟踪文件（相对仓库根）
     * @param deletePaths  需要删除的已暂存新增文件（相对仓库根）
     * @return 结果；有失败时 message 为 Git 原文摘要
     */
    public synchronized SyncResult rollback(Path directory, List<String> restorePaths,
                                           List<String> deletePaths) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory");
        }
        List<String> restore = existingRepoPaths(directory, restorePaths);
        List<String> deletes = existingRepoPaths(directory, deletePaths);
        if (restore.isEmpty() && deletes.isEmpty()) {
            return new SyncResult(false, "no valid paths");
        }
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "git_rollback_request restore={0} delete={1}",
                restore.size(), deletes.size());

        List<String> all = new ArrayList<>(restore);
        all.addAll(deletes);
        // 取消暂存对「本来就不在索引里」的路径会失败，这里只当提示，不阻断后续工作区回滚。
        SyncResult unstaged = runSyncCommand(directory, restoreStagedCommand(all));
        String unstageNote = unstaged.ok() ? "" : unstaged.message();

        String restoreError = "";
        if (!restore.isEmpty()) {
            SyncResult restored = runSyncCommand(directory, restoreWorktreeCommand(restore));
            if (!restored.ok()) {
                restoreError = restored.message();
            }
        }
        int deleted = 0;
        String deleteError = "";
        for (String relative : deletes) {
            try {
                // 取消暂存后它是未跟踪文件：删掉才算回到 HEAD。
                Path target = directory.resolve(relative).normalize();
                if (target.startsWith(directory.normalize()) && Files.deleteIfExists(target)) {
                    deleted++;
                }
            } catch (IOException | RuntimeException e) {
                deleteError = String.valueOf(e.getMessage());
            }
        }

        boolean ok = restoreError.isBlank() && deleteError.isBlank();
        String message = ok ? "" : (restoreError.isBlank() ? deleteError : restoreError);
        AppLog.info(LogChannel.GIT,
                "git_rollback_result ok={0} elapsedMs={1} restore={2} deleted={3} note={4} error={5}",
                ok, (System.nanoTime() - started) / 1_000_000, restore.size(), deleted,
                unstageNote, message);
        return new SyncResult(ok, message);
    }

    /**
     * 只删除未跟踪文件（右键菜单的 Delete file）。
     *
     * @param directory 仓库根目录
     * @param paths     待删除文件（相对仓库根）
     * @return 结果
     */
    public synchronized SyncResult deleteUntracked(Path directory, List<String> paths) {
        return rollback(directory, List.of(), paths);
    }

    /** 构造 {@code git restore --staged -- <paths>}。 */
    private static String[] restoreStagedCommand(List<String> paths) {
        return withPaths("restore", "--staged", paths);
    }

    /** 构造 {@code git restore --worktree -- <paths>}。 */
    private static String[] restoreWorktreeCommand(List<String> paths) {
        return withPaths("restore", "--worktree", paths);
    }

    /** 拼 {@code git <verb> ... -- paths}；{@code --} 之后的路径不会被当成选项。 */
    private static String[] withPaths(String verb, String flag, List<String> paths) {
        List<String> command = new ArrayList<>(4 + paths.size());
        command.add("git");
        command.add(verb);
        command.add(flag);
        command.add("--");
        command.addAll(paths);
        return command.toArray(new String[0]);
    }

    /**
     * 过滤出确实位于仓库内的相对路径；绝对路径、越界路径、空路径一律丢弃。
     *
     * <p>删除文件是不可逆操作，宁可少删也不能删到仓库外，所以这一层是硬校验，
     * 不依赖调用方传入的数据是否干净。</p>
     *
     * @param directory 仓库根目录
     * @param paths     候选相对路径
     * @return 可安全使用的相对路径（保持原顺序）
     */
    private static List<String> existingRepoPaths(Path directory, List<String> paths) {
        if (paths == null || paths.isEmpty()) {
            return List.of();
        }
        Path root = directory.toAbsolutePath().normalize();
        List<String> safe = new ArrayList<>(paths.size());
        for (String raw : paths) {
            if (raw == null || raw.isBlank() || raw.indexOf('\0') >= 0) {
                continue;
            }
            try {
                Path resolved = root.resolve(raw).normalize();
                if (!resolved.startsWith(root) || resolved.equals(root)) {
                    continue;
                }
                safe.add(root.relativize(resolved).toString().replace('\\', '/'));
            } catch (RuntimeException e) {
                // 非法路径（其它平台的盘符、超长路径等）直接跳过。
            }
        }
        return safe;
    }

    /**
     * 手动 push：推送当前分支的上游；没有上游时由 Git 明确报错。
     *
     * @param directory 工作目录
     * @return 结果
     */
    public synchronized SyncResult push(Path directory) {
        // git push 的首个位置参数被当作仓库名，@\{upstream\} 不能直接当参数；
        // 先解析成 <remote>/<branch>（rev-parse 输出形如 origin/main）再显式推送。
        SyncResult upstream = sync(directory, "push", "git", "rev-parse", "--abbrev-ref",
            "--symbolic-full-name", "@{upstream}");
        if (!upstream.ok()) {
            return upstream;
        }
        String[] parts = upstream.message().strip().split("/", 2);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return new SyncResult(false, "unexpected upstream: " + upstream.message().strip());
        }
        return sync(directory, "push", "git", "push", parts[0], parts[1]);
    }

    /** 带计时与日志的同步命令入口。 */
    private SyncResult sync(Path directory, String operation, String... command) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "git_sync_request op={0}", operation);
        SyncResult result = directory != null && Files.isDirectory(directory)
            ? runSyncCommand(directory, command)
            : new SyncResult(false, "not a directory");
        AppLog.info(LogChannel.GIT, "git_sync_result op={0} ok={1} elapsedMs={2} message={3}",
            operation, result.ok(), (System.nanoTime() - started) / 1_000_000, result.message());
        return result;
    }

    /** 执行 fetch / pull / merge：边跑边排空输出，超时强杀进程。 */
    private static SyncResult runSyncCommand(Path directory, String... command) {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        // 凭据由本机 git / ssh 配置负责：禁止交互式密码提示挂住后台线程（MEMORY.md 凭据纪律）。
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return new SyncResult(false, String.valueOf(e.getMessage()));
        }
        StringBuffer output = new StringBuffer();
        Thread reader = Thread.ofVirtual().start(() -> {
            try (var stream = process.inputReader(StandardCharsets.UTF_8)) {
                char[] buffer = new char[2048];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    int remaining = Math.max(0, 16_384 - output.length());
                    output.append(buffer, 0, Math.min(count, remaining));
                }
            } catch (IOException ignored) {
                // 超时或取消时进程销毁会关闭流；结果由调用线程报告。
            }
        });
        try {
            if (!process.waitFor(SYNC_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return new SyncResult(false, "git command timed out");
            }
            reader.join(1000);
            String message = output.toString().strip();
            return new SyncResult(process.exitValue() == 0, message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new SyncResult(false, "git command interrupted");
        }
    }

    /** Git 同步结果：ok 与 Git 原文输出；失败文案由 UI 按操作类型翻译。 */
    public record SyncResult(boolean ok, String message) {
    }

    /**
     * 解析 {@code --porcelain=v1 --branch} 输出（包内可见，便于单测）。
     *
     * @param output 命令输出
     * @return 状态快照
     */
    static GitStatus parseStatus(String output) {
        if (output == null || output.isEmpty()) {
            return new GitStatus("", true, List.of(), null);
        }
        String[] lines = output.split("\\R");
        String header = lines[0];
        String branch = parseBranch(header);
        int ahead = count(AHEAD, header);
        int behind = count(BEHIND, header);
        List<String> changes = new ArrayList<>();
        for (int index = 1; index < lines.length; index++) {
            if (!lines[index].isBlank()) {
                changes.add(lines[index]);
            }
        }
        return new GitStatus(branch, changes.isEmpty(), changes, null, ahead, behind);
    }

    /**
     * 从分支行解析当前分支名。
     *
     * @param header 形如 {@code ## main...origin/main [ahead 1]} 的行
     * @return 分支名；无法解析时为空字符串
     */
    static String parseBranch(String header) {
        if (header == null || !header.startsWith("## ")) {
            return "";
        }
        String value = header.substring(3);
        int upstream = value.indexOf("...");
        if (upstream >= 0) {
            value = value.substring(0, upstream);
        }
        int space = value.indexOf(' ');
        if (space >= 0) {
            value = value.substring(0, space);
        }
        return value;
    }

    /**
     * 从上游段解析计数。
     *
     * @param pattern {@code ahead} / {@code behind}
     * @param header  分支行
     * @return 计数；缺失时为 0
     */
    private static int count(Pattern pattern, String header) {
        Matcher tracking = TRACKING.matcher(header);
        if (!tracking.find()) {
            return 0;
        }
        Matcher value = pattern.matcher(tracking.group(1));
        return value.find() ? Integer.parseInt(value.group(1)) : 0;
    }

    /**
     * 运行一条只读 git 命令。
     *
     * @param directory 工作目录
     * @param command   命令与参数
     * @return 输出行；失败时为 {@code null}
     */
    private static List<String> run(Path directory, String... command) {
        CommandResult result = readCommand(directory, command);
        return result.error() == null ? result.output().lines().toList() : null;
    }

    /** 只读命令结果：协议输出与诊断信息严格分离。 */
    private record CommandResult(String output, String error) {
    }

    /**
     * 同时排空 stdout / stderr，再等待命令结束，避免管道写满形成互等。
     * 输出读取同样受超时约束；取消时终止进程并关闭流。
     */
    private static CommandResult readCommand(Path directory, String... command) {
        return readCommand(directory, TIMEOUT_SECONDS, command);
    }

    /**
     * 同时放开 stdout / stderr，按指定超时等待进程结束；超时直接杀掉，避免后台线程挂死。
     *
     * @param directory      工作目录
     * @param timeoutSeconds 超时秒数
     * @param command        命令与参数
     * @return 命令结果
     */
    private static CommandResult readCommand(Path directory, long timeoutSeconds,
                                             String... command) {
        Process process = null;
        var readers = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor();
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.directory(directory.toFile());
            // stderr 不能混入 porcelain 首行，也不能在 waitFor 期间无人消费。
            process = builder.start();
            final Process running = process;
            var stdout = readers.submit(() -> running.getInputStream().readAllBytes());
            var stderr = readers.submit(() -> running.getErrorStream().readAllBytes());
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                return new CommandResult("", "git command timed out");
            }
            String output = new String(
                    stdout.get(timeoutSeconds, TimeUnit.SECONDS), StandardCharsets.UTF_8);
            String error = new String(
                    stderr.get(timeoutSeconds, TimeUnit.SECONDS), StandardCharsets.UTF_8).strip();
            if (process.exitValue() != 0) {
                return new CommandResult("", error.isEmpty() ? "git exited with " + process.exitValue() : error);
            }
            return new CommandResult(output, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CommandResult("", "git command interrupted");
        } catch (IOException | java.util.concurrent.ExecutionException
                 | java.util.concurrent.TimeoutException e) {
            return new CommandResult("", String.valueOf(e.getMessage()));
        } finally {
            if (process != null) {
                process.destroyForcibly();
                try {
                    process.getInputStream().close();
                    process.getErrorStream().close();
                } catch (IOException ignored) {
                    // 进程销毁后流可能已关闭。
                }
            }
            readers.shutdownNow();
        }
    }
}
