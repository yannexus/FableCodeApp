package com.fablecode.git;

import java.io.IOException;
import java.net.URI;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Git 服务：只读状态 + 受控的分支切换。
 *
 * <p>UI 层不直接执行 git 命令；本服务固定参数、限定超时。当前提供分支 / 上游计数 / 工作区变更 /
 * 本地分支列表读取，以及 {@link #switchBranch(Path, String, String, boolean)}。</p>
 */
public final class GitService {

    /** Git 可执行文件来源；每次执行前现取，环境变量与设置页改动下一条命令即生效。 */
    private final Supplier<String> runner;

    /** 生产构造：按环境变量 → 设置页自定义路径 → PATH 里的 git 解析。 */
    public GitService() {
        this(GitRunner::current);
    }

    /**
     * 可注入构造（测试用）。
     *
     * @param runner 可执行文件来源；null 时退回 {@code git}
     */
    GitService(Supplier<String> runner) {
        this.runner = runner == null ? () -> GitRunner.DEFAULT_EXECUTABLE : runner;
    }

    /** 当前生效的 Git 可执行文件（去空白，空白时退回 git）。 */
    private String gitExecutable() {
        String value = runner.get();
        value = value == null ? "" : value.trim();
        return value.isEmpty() ? GitRunner.DEFAULT_EXECUTABLE : value;
    }

    /** 把命令首位的占位符 git 换成解析后的可执行文件。 */
    private String[] resolvedCommand(String... command) {
        String[] resolved = command.clone();
        if (resolved.length > 0 && "git".equals(resolved[0])) {
            resolved[0] = gitExecutable();
        }
        return resolved;
    }

    /** git 命令超时秒数。 */
    private static final long TIMEOUT_SECONDS = 5L;

    /** 分支切换超时秒数（checkout 可能触发文件写入）。 */
    private static final long SWITCH_TIMEOUT_SECONDS = 20L;

    /** fetch / pull 超时秒数：远端可能很慢，但不能无限挂在后台线程上。 */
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

    /** 本地分支的完整引用前缀。 */
    private static final String HEADS_PREFIX = "refs/heads/";

    /** 远程分支的完整引用前缀。 */
    private static final String REMOTES_PREFIX = "refs/remotes/";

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
        if (result.error() != null) {
            return new GitStatus("", true, List.of(), result.error());
        }
        String output = result.output().strip();
        GitStatus status = parseStatus(output);
        if (!status.available()) {
            return status;
        }
        // 分支没有上游时 status 的分支行只有 `## main`，ahead / behind 恒为 0——
        // 本地刚提交完也显示「待推送 0」，会误导。改为数不在任何远端跟踪分支上的本地提交。
        return trackedByUpstream(output) ? status : withUnpushedAhead(directory, status);
    }

    /**
     * 状态输出第一行是否带上游跟踪段（{@code ## main...origin/main}）。
     *
     * @param output {@code git status --porcelain=v1 --branch} 输出
     * @return 有上游为 {@code true}
     */
    private static boolean trackedByUpstream(String output) {
        int end = output.indexOf('\n');
        String header = end < 0 ? output : output.substring(0, end);
        return header.startsWith("## ") && header.contains("...");
    }

    /**
     * 没有上游时用「不在任何远端跟踪分支上的本地提交数」充当待推送数（ahead）。
     *
     * <p>没有远端时这个数就是本地全部提交；已有远端时是还没推到任何远端分支的提交。
     * 还没有提交（HEAD 不存在）或读取失败时保持 0。</p>
     *
     * @param directory 工作目录
     * @param status    原始状态
     * @return 补上 ahead 的状态
     */
    private GitStatus withUnpushedAhead(Path directory, GitStatus status) {
        CommandResult rev = readCommand(directory, "git", "rev-list", "--count", "HEAD",
                "--not", "--remotes");
        if (rev.error() != null) {
            return status;
        }
        int unpushed;
        try {
            unpushed = Integer.parseInt(rev.output().strip());
        } catch (NumberFormatException e) {
            return status;
        }
        if (unpushed <= 0) {
            return status;
        }
        return new GitStatus(status.branch(), status.clean(), status.changes(), null, unpushed, 0);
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
    private CommandResult runDiff(Path directory, String revision, String path) {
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
        BranchRefs refs = readBranchRefs(directory);
        List<GitHistory.Commit> commits = GitHistory.parse(result.output(),
                Set.copyOf(refs.local()), Set.copyOf(refs.remote()));
        return new GitHistory.Snapshot(GitHistory.State.OK, commits, commits.size() >= cap, "");
    }

    /**
     * 读取本地分支名（排序后返回）。
     *
     * @param directory 工作目录
     * @return 分支名列表；非仓库或 git 不可用时为空
     */
    public List<String> listBranches(Path directory) {
        return readBranchRefs(directory).local();
    }

    /**
     * 一次读取本地与远程分支（排序后返回）。
     *
     * <p>用 {@code %(refname)} 全名而不是 {@code %(refname:short)}：本地与远程同名时
     * short 会把 {@code refs/heads/x} 也缩成 {@code x}，两条分支就分不开了。远程侧以
     * {@code /HEAD} 结尾的是符号引用（远程默认分支的别名），不是可操作分支，直接丢掉。</p>
     *
     * @param directory 工作目录
     * @return 本地与远程分支；非仓库或 git 不可用时都为空
     */
    public BranchRefs readBranchRefs(Path directory) {
        List<String> output = run(directory, "git", "for-each-ref", "--format=%(refname)",
                "refs/heads", "refs/remotes");
        if (output == null) {
            return new BranchRefs(List.of(), List.of());
        }
        List<String> local = new ArrayList<>();
        List<String> remote = new ArrayList<>();
        for (String line : output) {
            String ref = line.strip();
            if (ref.startsWith(HEADS_PREFIX)) {
                String name = ref.substring(HEADS_PREFIX.length());
                if (!name.isBlank()) {
                    local.add(name);
                }
            } else if (ref.startsWith(REMOTES_PREFIX)) {
                String name = ref.substring(REMOTES_PREFIX.length());
                if (!name.isBlank() && !name.endsWith("/HEAD")) {
                    remote.add(name);
                }
            }
        }
        local.sort(String::compareTo);
        remote.sort(String::compareTo);
        return new BranchRefs(local, remote);
    }

    /**
     * 读取远程分支名（形如 {@code origin/main}）。
     *
     * @param directory 工作目录
     * @return 远程分支名列表
     */
    public List<String> listRemoteBranches(Path directory) {
        return readBranchRefs(directory).remote();
    }

    /**
     * 本地与远程分支的拆分结果。
     *
     * @param local  本地分支名
     * @param remote 远程分支名（带远程名前缀）
     */
    public record BranchRefs(List<String> local, List<String> remote) {

        /** 规范化集合，避免下游出现 null。 */
        public BranchRefs {
            local = local == null ? List.of() : List.copyOf(local);
            remote = remote == null ? List.of() : List.copyOf(remote);
        }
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
     * 删除本地分支（{@code git branch -d} / {@code -D}）。
     *
     * <p>{@code force=false} 走安全删除：未合并的分支会被 Git 拒绝，返回
     * {@link I18nKeys#UI_GIT_DELETE_UNMERGED}，由界面再问一次是否强制。
     * 当前所在分支不允许删除。</p>
     *
     * @param directory      工作目录
     * @param name           分支名
     * @param expectedBranch 确认时的当前分支
     * @param force          是否强制删除（{@code -D}）
     * @return 结果
     */
    public synchronized SwitchResult deleteBranch(Path directory, String name, String expectedBranch,
                                                 boolean force) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_delete_request name={0} force={1} current={2}",
                name, force, expectedBranch);
        SwitchResult result = doDeleteBranch(directory, name, expectedBranch, force);
        AppLog.info(LogChannel.GIT, "branch_delete_result name={0} ok={1} elapsedMs={2} key={3} detail={4}",
                name, result.ok(), (System.nanoTime() - started) / 1_000_000, result.messageKey(),
                result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_delete_failed name={0} key={1}", name,
                    result.messageKey());
        }
        return result;
    }

    /** 删本地分支前复检：分支存在、不是当前分支、源分支未变。 */
    private SwitchResult doDeleteBranch(Path directory, String name, String expectedBranch,
                                        boolean force) {
        if (directory == null || name == null || !isValidBranchName(name)) {
            return failure(I18nKeys.UI_GIT_BRANCH_DELETE_INVALID);
        }
        if (!listBranches(directory).contains(name)) {
            return failure(I18nKeys.UI_GIT_BRANCH_DELETE_MISSING);
        }
        GitStatus status = readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (status.branch().equals(name)) {
            return failure(I18nKeys.UI_GIT_BRANCH_DELETE_CURRENT);
        }
        SwitchResult result = runGit(directory, I18nKeys.UI_GIT_BRANCH_DELETE_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, SWITCH_TIMEOUT_SECONDS, "branch",
                force ? "-D" : "-d", "--", name);
        // -d 的拒绝理由只有原文，把这一个可操作的分支单独译出来，界面才能升级成「强制删除」。
        if (!result.ok() && !force && result.message().contains("not fully merged")) {
            return new SwitchResult(false, result.message(), I18nKeys.UI_GIT_BRANCH_DELETE_UNMERGED);
        }
        return result;
    }

    /**
     * 删除远程分支（{@code git push <remote> --delete <branch>}）。
     *
     * <p>远程侧不可回退，界面必须二次确认。远程名与分支名都从 {@code origin/feature/x}
     * 这一条引用里拆出来，只允许删除 {@link #listRemoteBranches(Path)} 里真实存在的引用。</p>
     *
     * @param directory 工作目录
     * @param remoteRef 远程分支全名（含远程前缀）
     * @return 结果
     */
    public synchronized SwitchResult deleteRemoteBranch(Path directory, String remoteRef) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_delete_remote_request ref={0}", remoteRef);
        SwitchResult result = doDeleteRemoteBranch(directory, remoteRef);
        AppLog.info(LogChannel.GIT,
                "branch_delete_remote_result ref={0} ok={1} elapsedMs={2} key={3} detail={4}",
                remoteRef, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_delete_remote_failed ref={0} key={1}", remoteRef,
                    result.messageKey());
        }
        return result;
    }

    /** 删远程分支前复检引用存在，并拆出远程名与分支名。 */
    private SwitchResult doDeleteRemoteBranch(Path directory, String remoteRef) {
        if (directory == null || remoteRef == null || remoteRef.isBlank()) {
            return failure(I18nKeys.UI_GIT_BRANCH_DELETE_INVALID);
        }
        String ref = remoteRef.strip();
        if (!listRemoteBranches(directory).contains(ref)) {
            return failure(I18nKeys.UI_GIT_BRANCH_DELETE_MISSING);
        }
        int slash = ref.indexOf('/');
        if (slash <= 0 || slash == ref.length() - 1) {
            return failure(I18nKeys.UI_GIT_BRANCH_DELETE_INVALID);
        }
        String remote = ref.substring(0, slash);
        String branch = ref.substring(slash + 1);
        SyncResult pushed = runSyncCommand(directory, "git", "push", remote, "--delete", branch);
        return new SwitchResult(pushed.ok(), pushed.message(),
                pushed.ok() ? "" : I18nKeys.UI_GIT_DELETE_REMOTE_FAILED);
    }

    /**
     * 清理已不存在的远程引用（{@code git fetch --prune}）。
     *
     * <p>删掉远程分支后，本地的 {@code refs/remotes/origin/x} 不会自己消失，要等一次带
     * prune 的拉取。这里只做一次尽力而为的清理：失败不影响删除结果，由调用方记录日志。</p>
     *
     * @param directory 工作目录
     * @return 结果
     */
    public synchronized SyncResult pruneRemotes(Path directory) {
        long started = System.nanoTime();
        SyncResult result = directory != null && Files.isDirectory(directory)
                ? runSyncCommand(directory, "git", "fetch", "--prune")
                : new SyncResult(false, "not a directory");
        AppLog.info(LogChannel.GIT, "branch_prune_result ok={0} elapsedMs={1} message={2}",
                result.ok(), (System.nanoTime() - started) / 1_000_000, result.message());
        return result;
    }

    /**
     * 预演一次合并，只算不写：{@code git merge-tree --write-tree --name-only <目标> <源>}。
     *
     * <p>在**不动工作区、不动 HEAD**的前提下拿到「会冲突的文件」。命令不存在（git &lt; 2.38）
     * 时返回 {@code supported=false}，调用方按「无法预判」处理，退回直接合并的老路径。
     * 只看 stdout：第一行是结果树 OID，之后每行一个冲突路径（{@code --name-only}）。</p>
     *
     * @param directory 工作目录
     * @param target    目标分支（合并进去的那条）
     * @param source    源分支
     * @return 预演结果
     */
    public MergePreview previewMerge(Path directory, String target, String source) {
        if (directory == null || target == null || source == null
                || !isValidBranchName(target) || !isValidBranchName(source)) {
            return new MergePreview(true, List.of(), "invalid branch");
        }
        List<String> local = listBranches(directory);
        if (!local.contains(target) || !local.contains(source)) {
            return new MergePreview(true, List.of(), "branch missing");
        }
        long started = System.nanoTime();
        MergePreview preview = doPreviewMerge(directory, target, source);
        AppLog.info(LogChannel.GIT,
                "branch_merge_preview target={0} source={1} supported={2} conflicts={3} elapsedMs={4}",
                target, source, preview.supported(), preview.conflicts().size(),
                (System.nanoTime() - started) / 1_000_000);
        return preview;
    }

    /** 跑 merge-tree；退出码 0 干净、1 有冲突、其它或「不认识的选项」按不支持处理。 */
    private MergePreview doPreviewMerge(Path directory, String target, String source) {
        GitRun run = runForExit(directory, TIMEOUT_SECONDS, "git", "merge-tree", "--write-tree",
                "--name-only", target, source);
        if (run == null) {
            return new MergePreview(false, List.of(), "merge-tree failed");
        }
        if (run.exit() == 0) {
            return new MergePreview(true, List.of(), "");
        }
        if (run.exit() == 1) {
            List<String> conflicts = new ArrayList<>();
            String[] lines = run.output().split("\\R");
            // 第 0 行是结果树 OID；随后是 "Auto-merging <p>" / "CONFLICT (...): ..." 提示行，
            // 最后才是 --name-only 的冲突路径清单。提示行按前缀剔除，不猜位置。
            for (int index = 1; index < lines.length; index++) {
                String line = lines[index].strip();
                if (line.isEmpty() || line.startsWith("CONFLICT") || line.startsWith("Auto-merging")) {
                    continue;
                }
                conflicts.add(line);
            }
            conflicts.sort(String::compareTo);
            return new MergePreview(true, conflicts, "");
        }
        // 12.1 / 2.37 及更早没有 --write-tree：usage 打到 stderr 后以 129 退出。
        String output = run.output();
        boolean unsupported = run.exit() == 129 || output.contains("usage: git merge-tree")
                || output.contains("unknown option") || output.contains("error: unknown");
        return new MergePreview(!unsupported, List.of(), output.strip());
    }

    /**
     * 合并预演结果。
     *
     * @param supported 当前 git 是否支持预演（false 时调用方按「无法预判」处理）
     * @param conflicts 会冲突的文件（相对路径）；干净时为空
     * @param error     失败原因；正常时为空串
     */
    public record MergePreview(boolean supported, List<String> conflicts, String error) {

        /** 规范化集合，避免下游出现 null。 */
        public MergePreview {
            conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
            error = error == null ? "" : error;
        }

        /**
         * 是否预演为干净合并。
         *
         * @return true 表示没有冲突
         */
        public boolean clean() {
            return conflicts.isEmpty();
        }
    }

    /**
     * 执行一条命令并保留退出码（合并预演这类「退出码就是结论」的场合用）。
     *
     * @param directory      工作目录
     * @param timeoutSeconds 超时秒数
     * @param command        命令与参数
     * @return 退出码与合并后的输出；进程都起不来时返回 {@code null}
     */
    private GitRun runForExit(Path directory, long timeoutSeconds, String... command) {
        ProcessBuilder builder = new ProcessBuilder(resolvedCommand(command));
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return null;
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
                // 超时强杀会关闭流；结论由调用线程给出。
            }
        });
        try {
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return new GitRun(-1, "timed out");
            }
            reader.join(1000);
            return new GitRun(process.exitValue(), output.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return null;
        }
    }

    /** 命令退出码与输出。 */
    private record GitRun(int exit, String output) {
    }

    /**
     * 重命名本地分支（{@code git branch -m <old> <new>}）。
     *
     * <p>改名不动工作区与 HEAD 的提交，所以不需要脏工作区确认；当前分支也允许改名，
     * 改完后 HEAD 指向新名字。新名字按创建分支的同一套规则校验，且不能与已有本地分支重名。</p>
     *
     * @param directory      工作目录
     * @param from           原分支名
     * @param to             新分支名
     * @param expectedBranch 确认时的当前分支
     * @return 结果
     */
    public synchronized SwitchResult renameBranch(Path directory, String from, String to,
                                                 String expectedBranch) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_rename_request from={0} to={1} current={2}", from, to,
                expectedBranch);
        SwitchResult result = doRenameBranch(directory, from, to, expectedBranch);
        AppLog.info(LogChannel.GIT,
                "branch_rename_result from={0} to={1} ok={2} elapsedMs={3} key={4} detail={5}",
                from, to, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_rename_failed from={0} to={1} key={2}", from, to,
                    result.messageKey());
        }
        return result;
    }

    /** 改名前的复检：两条名字都合法、原分支在、新名字不重名、源分支未变。 */
    private SwitchResult doRenameBranch(Path directory, String from, String to,
                                        String expectedBranch) {
        String source = from == null ? "" : from.trim();
        String target = to == null ? "" : to.trim();
        if (directory == null || !isValidBranchName(source) || !isValidBranchName(target)) {
            return failure(I18nKeys.UI_GIT_RENAME_INVALID);
        }
        if (source.equals(target)) {
            return failure(I18nKeys.UI_GIT_RENAME_SAME);
        }
        List<String> local = listBranches(directory);
        if (!local.contains(source)) {
            return failure(I18nKeys.UI_GIT_RENAME_MISSING);
        }
        if (local.contains(target)) {
            return failure(I18nKeys.UI_GIT_RENAME_EXISTS);
        }
        GitStatus status = readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        // 名字已按 isValidBranchName 严格校验（不含空白、不以 - 开头），不需要 -- 分隔。
        return runGit(directory, I18nKeys.UI_GIT_RENAME_FAILED, I18nKeys.UI_GIT_SWITCH_TIMEOUT,
                SWITCH_TIMEOUT_SECONDS, "branch", "-m", source, target);
    }

    /**
     * 检出远程分支：本地已有同名分支就直接切过去，否则建一条跟踪分支（{@code --track}）。
     *
     * <p>与切换同样要求源分支未变、脏工作区已确认；不猜分支名（不依赖 Git 的
     * {@code --guess} 自动补全）。</p>
     *
     * @param directory      工作目录
     * @param remoteRef      远程分支全名（含远程前缀）
     * @param expectedBranch 确认时的当前分支
     * @param dirtyConfirmed 是否已确认未提交更改风险
     * @return 结果
     */
    public synchronized SwitchResult checkoutRemote(Path directory, String remoteRef,
                                                    String expectedBranch, boolean dirtyConfirmed) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "remote_checkout_request ref={0} from={1}", remoteRef,
                expectedBranch);
        SwitchResult result = doCheckoutRemote(directory, remoteRef, expectedBranch, dirtyConfirmed);
        AppLog.info(LogChannel.GIT,
                "remote_checkout_result ref={0} ok={1} elapsedMs={2} key={3} detail={4}",
                remoteRef, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "remote_checkout_failed ref={0} key={1}", remoteRef,
                    result.messageKey());
        }
        return result;
    }

    /** 检出远程分支前复检引用、源分支与脏状态。 */
    private SwitchResult doCheckoutRemote(Path directory, String remoteRef, String expectedBranch,
                                          boolean dirtyConfirmed) {
        if (directory == null || remoteRef == null || remoteRef.isBlank()) {
            return failure(I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        String ref = remoteRef.strip();
        if (!listRemoteBranches(directory).contains(ref)) {
            return failure(I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        int slash = ref.indexOf('/');
        String local = slash < 0 ? "" : ref.substring(slash + 1);
        if (!isValidBranchName(local)) {
            return failure(I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        GitStatus status = readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (!status.clean() && !dirtyConfirmed) {
            return failure(I18nKeys.UI_GIT_SWITCH_DIRTY);
        }
        if (listBranches(directory).contains(local)) {
            // 同名本地分支已存在：按普通切换处理，不覆盖本地提交。
            return runSwitch(directory, "switch", "--no-guess", "--", local);
        }
        return runSwitch(directory, "switch", "--no-guess", "--track", "-c", local, ref);
    }

    /**
     * 把当前分支合并进另一条本地分支。
     *
     * <p>全程停在当前源分支上：先在源分支做一次反向临时合并（{@code target} 合入 {@code source}），
     * 这样冲突解决期间不会自动切换分支，ours 就是当前分支、theirs 就是目标分支。无冲突时直接
     * 用临时合并的索引树在目标分支上生成双亲合并提交，再把源分支工作区恢复原样；有冲突时由用户
     * 在源分支原地解决，Continue 时再在目标分支上生成合并提交，Abort 则只撤销临时合并状态。</p>
     *
     * @param directory      工作目录
     * @param source         源分支（当前分支）
     * @param target         目标分支（合并进去的那条）
     * @param dirtyConfirmed 是否已确认未提交更改风险
     * @return 结果
     */
    public synchronized SwitchResult mergeInto(Path directory, String source, String target,
                                              boolean dirtyConfirmed) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_merge_request source={0} target={1}", source, target);
        SwitchResult result = doMergeInto(directory, source, target, dirtyConfirmed);
        AppLog.info(LogChannel.GIT,
                "branch_merge_result source={0} target={1} ok={2} elapsedMs={3} key={4} detail={5}",
                source, target, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_merge_failed source={0} target={1} key={2}", source,
                    target, result.messageKey());
        }
        return result;
    }

    /** 合并前复检两条分支、源分支与脏状态，然后在源分支原地做反向临时合并。 */
    private SwitchResult doMergeInto(Path directory, String source, String target,
                                     boolean dirtyConfirmed) {
        if (directory == null || source == null || target == null
                || !isValidBranchName(source) || !isValidBranchName(target)) {
            return failure(I18nKeys.UI_GIT_MERGE_INVALID);
        }
        if (source.equals(target)) {
            return failure(I18nKeys.UI_GIT_MERGE_SAME);
        }
        List<String> local = listBranches(directory);
        if (!local.contains(source) || !local.contains(target)) {
            return failure(I18nKeys.UI_GIT_MERGE_INVALID);
        }
        GitStatus status = readStatus(directory);
        if (status.error() != null || !status.branch().equals(source)) {
            return failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (!status.clean() && !dirtyConfirmed) {
            return failure(I18nKeys.UI_GIT_SWITCH_DIRTY);
        }
        if (readMergeState(directory).merging()) {
            return failure(I18nKeys.UI_GIT_MERGE_FAILED);
        }
        String sourceCommit = resolveCommit(directory, source);
        String targetCommit = resolveCommit(directory, target);
        if (sourceCommit.isBlank() || targetCommit.isBlank()) {
            return failure(I18nKeys.UI_GIT_MERGE_FAILED);
        }
        MergeContext context = new MergeContext(source, target, sourceCommit, targetCommit);
        recordMergeContext(directory, context);
        // 在源分支上原地反向合并目标分支：HEAD/MERGE_HEAD 让 ours=源分支、theirs=目标分支，
        // 解决冲突期间用户看到的分支始终不变。
        SyncResult staged = runSyncCommand(directory, "git", "merge", "--no-ff", "--no-commit",
                "--", target);
        MergeState mergeState = readMergeState(directory);
        if (staged.ok()) {
            SwitchResult completed = completeReversedMerge(directory, context,
                    mergeState.merging());
            if (completed.ok()) {
                return new SwitchResult(true, staged.message(), "");
            }
            return new SwitchResult(false, completed.message(), I18nKeys.UI_GIT_MERGE_FAILED);
        }
        if (mergeState.merging()) {
            return new SwitchResult(false, staged.message(), I18nKeys.UI_GIT_MERGE_CONFLICT);
        }
        // 合并未真正开始（例如脏工作区覆盖、无关历史）：清掉记录，仓库保持原状。
        clearMergeSource(directory);
        return new SwitchResult(false, staged.message(), I18nKeys.UI_GIT_MERGE_FAILED);
    }

    /**
     * 源分支上的临时合并结束后，把结果树提交到目标分支（双亲：目标分支、源分支），并恢复源分支。
     *
     * <p>{@code mergeInProgress=false} 只出现在目标分支是源分支祖先、反向合并没有产生合并态时：
     * 此时结果树就是源分支当前的树。目标分支持有的引用在 {@code update-ref} 里做旧值校验，
     * 期间被外部改动则拒绝覆盖。</p>
     *
     * @param directory       工作目录
     * @param context         合并上下文
     * @param mergeInProgress 当前是否存在临时合并态
     * @return 结果
     */
    private SwitchResult completeReversedMerge(Path directory, MergeContext context,
                                               boolean mergeInProgress) {
        GitStatus status = readStatus(directory);
        if (status.error() != null || !status.branch().equals(context.source())) {
            return new SwitchResult(false, "current branch changed during merge",
                    I18nKeys.UI_GIT_MERGE_FAILED);
        }
        if (!context.sourceCommit().equals(resolveCommit(directory, context.source()))
                || !context.targetCommit().equals(resolveCommit(directory, context.target()))) {
            return new SwitchResult(false, "branch moved during merge",
                    I18nKeys.UI_GIT_MERGE_FAILED);
        }
        String tree;
        if (mergeInProgress) {
            SyncResult written = runSyncCommand(directory, "git", "write-tree");
            if (!written.ok() || written.message().isBlank()) {
                return new SwitchResult(false, written.message(), I18nKeys.UI_GIT_MERGE_FAILED);
            }
            tree = lastLine(written.message());
        } else {
            SyncResult sourceTree = runSyncCommand(directory, "git", "rev-parse", "--verify",
                    context.sourceCommit() + "^{tree}");
            if (!sourceTree.ok() || sourceTree.message().isBlank()) {
                return new SwitchResult(false, sourceTree.message(),
                        I18nKeys.UI_GIT_MERGE_FAILED);
            }
            tree = lastLine(sourceTree.message());
        }
        String mergeMessage = "Merge branch '" + context.source() + "'";
        SyncResult commit = runSyncCommand(directory, "git", "commit-tree", tree,
                "-p", context.targetCommit(), "-p", context.sourceCommit(), "-m", mergeMessage);
        String newCommit = commit.ok() ? lastLine(commit.message()) : "";
        if (newCommit.isBlank()) {
            return new SwitchResult(false, commit.message(), I18nKeys.UI_GIT_MERGE_FAILED);
        }
        if (mergeInProgress) {
            // 先撤销源分支上的临时合并态，恢复源分支工作区；目标分支此时尚未移动。
            SyncResult aborted = runSyncCommand(directory, "git", "merge", "--abort");
            if (!aborted.ok()) {
                return new SwitchResult(false, aborted.message(), I18nKeys.UI_GIT_MERGE_FAILED);
            }
        }
        SyncResult updated = runSyncCommand(directory, "git", "update-ref",
                "refs/heads/" + context.target(), newCommit, context.targetCommit());
        if (!updated.ok()) {
            clearMergeSource(directory);
            return new SwitchResult(false, updated.message(), I18nKeys.UI_GIT_MERGE_FAILED);
        }
        clearMergeSource(directory);
        return new SwitchResult(true, "", "");
    }

    /** 解析本地分支当前提交；不存在时返回空串。 */
    private String resolveCommit(Path directory, String branch) {
        SyncResult result = runSyncCommand(directory, "git", "rev-parse", "--verify", "--quiet",
                "refs/heads/" + branch + "^{commit}");
        return result.ok() ? lastLine(result.message()) : "";
    }

    /** 取 Git 输出最后一个非空行（忽略可能混入的提示行）。 */
    private static String lastLine(String output) {
        if (output == null) {
            return "";
        }
        String[] lines = output.split("\\R");
        for (int index = lines.length - 1; index >= 0; index--) {
            String line = lines[index].strip();
            if (!line.isEmpty()) {
                return line;
            }
        }
        return "";
    }

    /** 合并上下文：源分支、目标分支及各自合并开始时的提交。 */
    private record MergeContext(String source, String target, String sourceCommit,
                                String targetCommit) {
        /** 是否为新版原地反向合并记录（目标分支非空）。 */
        boolean reversed() {
            return target != null && !target.isBlank();
        }
    }

    /** 记录合并上下文（写在 git 目录内，App 重启后 continue / abort 仍能按原语义收尾）。 */
    private void recordMergeContext(Path directory, MergeContext context) {
        Path file = mergeSourceFile(directory);
        if (file == null || context == null) {
            return;
        }
        String payload = "v2\n" + context.source() + "\n" + context.target() + "\n"
                + context.sourceCommit() + "\n" + context.targetCommit() + "\n";
        try {
            Files.writeString(file, payload, StandardCharsets.UTF_8);
        } catch (IOException e) {
            AppLog.warn(LogChannel.GIT, "merge_context_record_failed detail={0}",
                    String.valueOf(e.getMessage()));
        }
    }

    /** 读合并上下文；旧版只有一行源分支名时按 legacy 处理（target 为空），未知时返回 null。 */
    private MergeContext readMergeContext(Path directory) {
        Path file = mergeSourceFile(directory);
        if (file == null || !Files.exists(file)) {
            return null;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            String[] lines = raw.split("\\R", -1);
            if (lines.length >= 5 && "v2".equals(lines[0].strip())) {
                String source = lines[1].strip();
                String target = lines[2].strip();
                String sourceCommit = lines[3].strip();
                String targetCommit = lines[4].strip();
                if (isValidBranchName(source) && isValidBranchName(target)
                        && !sourceCommit.isBlank() && !targetCommit.isBlank()) {
                    return new MergeContext(source, target, sourceCommit, targetCommit);
                }
                return null;
            }
            String legacy = raw.strip();
            return isValidBranchName(legacy) ? new MergeContext(legacy, "", "", "") : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** 删除合并上下文记录；不存在时忽略。 */
    private void clearMergeSource(Path directory) {
        Path file = mergeSourceFile(directory);
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            AppLog.warn(LogChannel.GIT, "merge_source_clear_failed detail={0}",
                    String.valueOf(e.getMessage()));
        }
    }

    /** git 目录内的合并上下文记录文件。 */
    private Path mergeSourceFile(Path directory) {
        if (directory == null) {
            return null;
        }
        CommandResult result = readCommand(directory, TIMEOUT_SECONDS, "git", "rev-parse",
                "--absolute-git-dir");
        if (result.error() == null && !result.output().isBlank()) {
            return Path.of(result.output().strip()).resolve("FABLECODE_MERGE_SOURCE");
        }
        return directory.resolve(".git").resolve("FABLECODE_MERGE_SOURCE");
    }

    /** 旧版流程（先切到目标分支再合并）的收尾：必要时切回记录里的源分支，失败只记日志。 */
    private void restoreLegacyMergeSource(Path directory, String source) {
        String preferred = source == null ? "" : source;
        if (preferred.isBlank()) {
            MergeContext context = readMergeContext(directory);
            if (context != null && !context.reversed()) {
                preferred = context.source();
            }
        }
        clearMergeSource(directory);
        if (preferred.isBlank()) {
            return;
        }
        GitStatus status = readStatus(directory);
        if (status.error() == null && preferred.equals(status.branch())) {
            return;
        }
        if (!listBranches(directory).contains(preferred)) {
            return;
        }
        SwitchResult back = runSwitch(directory, "switch", "--no-guess", "--", preferred);
        if (!back.ok()) {
            AppLog.warn(LogChannel.GIT, "merge_restore_branch_failed branch={0} detail={1}",
                    preferred, back.message());
        }
    }

    /**
     * 合并冲突时采用某一侧版本（{@code git checkout --ours/--theirs}）并暂存该文件。
     *
     * @param directory 工作目录
     * @param paths     冲突文件（相对路径）；只处理当前仍处于未合并状态的路径
     * @param keepOurs  true 取当前分支（ours），false 取被合入的分支（theirs）
     * @return 结果
     */
    public synchronized SwitchResult acceptMergeSide(Path directory, List<String> paths,
                                                     boolean keepOurs) {
        String failKey = keepOurs ? I18nKeys.UI_GIT_ACCEPT_OURS_FAILED
                : I18nKeys.UI_GIT_ACCEPT_THEIRS_FAILED;
        if (directory == null || paths == null || paths.isEmpty()) {
            return failure(failKey);
        }
        List<String> conflicts = readMergeState(directory).conflicts();
        List<String> accepted = new ArrayList<>();
        for (String path : paths) {
            if (path != null && conflicts.contains(path.replace('\\', '/'))) {
                accepted.add(path.replace('\\', '/'));
            }
        }
        if (accepted.isEmpty()) {
            return failure(failKey);
        }
        long started = System.nanoTime();
        String[] command = new String[accepted.size() + 3];
        command[0] = "checkout";
        command[1] = keepOurs ? "--ours" : "--theirs";
        command[2] = "--";
        for (int i = 0; i < accepted.size(); i++) {
            command[i + 3] = accepted.get(i);
        }
        SwitchResult picked = runGit(directory, failKey, I18nKeys.UI_GIT_SWITCH_TIMEOUT,
                SWITCH_TIMEOUT_SECONDS, command);
        SwitchResult result = picked;
        if (picked.ok()) {
            String[] add = new String[accepted.size() + 2];
            add[0] = "add";
            add[1] = "--";
            for (int i = 0; i < accepted.size(); i++) {
                add[i + 2] = accepted.get(i);
            }
            result = runGit(directory, failKey, I18nKeys.UI_GIT_SWITCH_TIMEOUT,
                    SWITCH_TIMEOUT_SECONDS, add);
        }
        AppLog.info(LogChannel.GIT, "branch_merge_accept_side side={0} files={1} ok={2} elapsedMs={3}",
                keepOurs ? "ours" : "theirs", accepted.size(), result.ok(),
                (System.nanoTime() - started) / 1_000_000);
        return result;
    }

    /**
     * 执行一次 {@code git switch}（切换、{@code -c} 新建或 {@code --track} 检出远程分支）并收集输出。
     *
     * @param directory 工作目录
     * @param args      {@code switch} 之后的参数
     * @return 结果
     */
    private SwitchResult runSwitch(Path directory, String... args) {
        return runGit(directory, I18nKeys.UI_GIT_SWITCH_FAILED, I18nKeys.UI_GIT_SWITCH_TIMEOUT,
                SWITCH_TIMEOUT_SECONDS, args);
    }

    /**
     * 执行一条会改仓库的 git 命令（开关分支、删分支），合并 stderr 并按超时强杀。
     *
     * @param directory      工作目录
     * @param failKey        非零退出时的文案 key
     * @param timeoutKey     超时时的文案 key
     * @param timeoutSeconds 超时秒数
     * @param args           {@code git} 之后的参数
     * @return 结果
     */
    private SwitchResult runGit(Path directory, String failKey, String timeoutKey,
                                long timeoutSeconds, String... args) {
        List<String> command = new ArrayList<>(args.length + 1);
        command.add(gitExecutable());
        command.addAll(List.of(args));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return new SwitchResult(false, String.valueOf(e.getMessage()), failKey);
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
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return failure(timeoutKey);
            }
            reader.join(1000);
            return new SwitchResult(process.exitValue() == 0, output.toString().strip(),
                    process.exitValue() == 0 ? "" : failKey);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return failure(failKey);
        }
    }

    /** 创建带可翻译摘要的失败结果。 */
    private static SwitchResult failure(String key) {
        return new SwitchResult(false, "", key);
    }

    /**
     * 读「合并进行中」状态：{@code MERGE_HEAD} 在不在，以及还剩几个冲突文件。
     *
     * <p>判定只看 {@code MERGE_HEAD}（{@code git rev-parse --verify} 的退出码），不看冲突数：
     * 用户把冲突都 {@code git add} 掉了但还没 commit 时，合并仍在进行中，横幅要继续在、Continue 要能点。
     * 冲突文件用 {@code diff --diff-filter=U} 单独取一次，避免从 porcelain 字母猜。</p>
     *
     * @param directory 工作目录
     * @return 合并态；没有合并（或不是仓库）时 {@link MergeState#none()}
     */
    public MergeState readMergeState(Path directory) {
        if (directory == null) {
            return MergeState.none();
        }
        GitRun head = runForExit(directory, TIMEOUT_SECONDS, "git", "rev-parse", "-q", "--verify",
                "MERGE_HEAD");
        if (head == null || head.exit() != 0) {
            return MergeState.none();
        }
        CommandResult unmerged = readCommand(directory, "git", "-c", "core.quotePath=false",
                "diff", "--name-only", "--diff-filter=U");
        if (unmerged.error() != null) {
            return new MergeState(true, List.of(), unmerged.error());
        }
        List<String> conflicts = new ArrayList<>();
        for (String line : unmerged.output().split("\\R")) {
            String path = com.fablecode.git.GitPaths.parse(line.strip());
            if (!path.isBlank()) {
                conflicts.add(path);
            }
        }
        conflicts.sort(String::compareTo);
        return new MergeState(true, conflicts, "");
    }

    /**
     * 放弃进行中的合并（{@code git merge --abort}）：回到合并前的 HEAD 与工作区。
     *
     * @param directory 工作目录
     * @return 结果
     */
    public synchronized SwitchResult abortMerge(Path directory) {
        long started = System.nanoTime();
        SwitchResult result = runGit(directory, I18nKeys.UI_GIT_ABORT_MERGE_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, SWITCH_TIMEOUT_SECONDS, "merge", "--abort");
        if (result.ok()) {
            MergeContext context = readMergeContext(directory);
            if (context != null && context.reversed()) {
                // 新版原地反向合并：冲突就在源分支上，abort 后仍在源分支，只需清记录。
                clearMergeSource(directory);
            } else {
                restoreLegacyMergeSource(directory, context == null ? "" : context.source());
            }
        }
        AppLog.info(LogChannel.GIT, "branch_merge_abort ok={0} elapsedMs={1} key={2}",
                result.ok(), (System.nanoTime() - started) / 1_000_000, result.messageKey());
        return result;
    }

    /**
     * 把「已手工改好」的冲突文件标记为已解决（{@code git add --}），不改文件内容。
     *
     * <p>只接受当前确实处于未合并状态（{@code U}）的路径：传入别的文件会被过滤，
     * 免得把无关改动一起塞进暂存区。</p>
     *
     * @param directory 工作目录
     * @param paths     冲突文件（相对路径）
     * @return 结果
     */
    public synchronized SwitchResult markMergeResolved(Path directory, List<String> paths) {
        if (directory == null || paths == null || paths.isEmpty()) {
            return failure(I18nKeys.UI_GIT_RESOLVE_MERGE_FAILED);
        }
        List<String> conflicts = readMergeState(directory).conflicts();
        List<String> accepted = new ArrayList<>();
        for (String path : paths) {
            if (path != null && conflicts.contains(path.replace('\\', '/'))) {
                accepted.add(path.replace('\\', '/'));
            }
        }
        if (accepted.isEmpty()) {
            return failure(I18nKeys.UI_GIT_RESOLVE_MERGE_FAILED);
        }
        List<String> command = new ArrayList<>();
        command.add("add");
        command.add("--");
        command.addAll(accepted);
        long started = System.nanoTime();
        SwitchResult result = runGit(directory, I18nKeys.UI_GIT_RESOLVE_MERGE_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, SWITCH_TIMEOUT_SECONDS, command.toArray(String[]::new));
        AppLog.info(LogChannel.GIT, "branch_merge_resolve files={0} ok={1} elapsedMs={2}",
                accepted.size(), result.ok(), (System.nanoTime() - started) / 1_000_000);
        return result;
    }

    /**
     * 收尾合并（{@code git commit --no-edit}）：沿用 Git 写好的 {@code MERGE_MSG}。
     *
     * <p>还有未解决的冲突时 Git 自己会拒绝，这里先判一次，给一句能看懂的摘要。</p>
     *
     * @param directory 工作目录
     * @return 结果
     */
    public synchronized SwitchResult continueMerge(Path directory) {
        MergeState state = readMergeState(directory);
        if (!state.merging()) {
            return failure(I18nKeys.UI_GIT_CONTINUE_MERGE_FAILED);
        }
        if (!state.conflicts().isEmpty()) {
            return failure(I18nKeys.UI_GIT_CONTINUE_MERGE_UNMERGED);
        }
        long started = System.nanoTime();
        MergeContext context = readMergeContext(directory);
        SwitchResult result;
        if (context != null && context.reversed()) {
            // 反向合并：结果提交到目标分支，源分支工作区恢复原样（全程不切分支）。
            result = completeReversedMerge(directory, context, true);
            if (!result.ok()) {
                result = new SwitchResult(false, result.message(),
                        I18nKeys.UI_GIT_CONTINUE_MERGE_FAILED);
            }
        } else {
            result = runGit(directory, I18nKeys.UI_GIT_CONTINUE_MERGE_FAILED,
                    I18nKeys.UI_GIT_SWITCH_TIMEOUT, SYNC_TIMEOUT_SECONDS, "commit", "--no-edit");
            if (result.ok()) {
                restoreLegacyMergeSource(directory, context == null ? "" : context.source());
            }
        }
        AppLog.info(LogChannel.GIT, "branch_merge_continue ok={0} elapsedMs={1} key={2}",
                result.ok(), (System.nanoTime() - started) / 1_000_000, result.messageKey());
        return result;
    }

    /**
     * 在目录里初始化一个新仓库（{@code git init}），可选写一份 {@code .gitignore}。
     *
     * <p>只在「目录存在、当前确实不是仓库、git 可用」三条同时成立时才动手：
     * 已经是仓库时报 {@link I18nKeys#UI_GIT_INIT_ALREADY}（不重来、不覆盖），
     * git 跑不起来时报 {@link I18nKeys#UI_GIT_INIT_NO_GIT}。
     * 不指定 {@code -b}，跟随用户的 {@code init.defaultBranch}；
     * 不自动提交——空仓库的第一次提交内容应当由人看过再写。</p>
     *
     * @param directory     工作目录
     * @param gitignoreLines 要写入 {@code .gitignore} 的行；空表示不创建。已存在则保持原样
     * @return 结果
     */
    public synchronized SwitchResult initRepository(Path directory, List<String> gitignoreLines) {
        long started = System.nanoTime();
        SwitchResult result = doInitRepository(directory, gitignoreLines);
        AppLog.info(LogChannel.GIT, "repo_init ok={0} elapsedMs={1} key={2} detail={3}",
                result.ok(), (System.nanoTime() - started) / 1_000_000, result.messageKey(),
                result.ok() ? "" : result.message());
        return result;
    }

    /** 校验收件状态，再 init，最后按需落 .gitignore。 */
    private SwitchResult doInitRepository(Path directory, List<String> gitignoreLines) {
        if (directory == null || !Files.isDirectory(directory)) {
            return failure(I18nKeys.UI_GIT_INIT_FAILED);
        }
        GitStatus status = readStatus(directory);
        if (status.available()) {
            return failure(I18nKeys.UI_GIT_INIT_ALREADY);
        }
        // readStatus 的 error 是 git 的 stderr：只有「不在仓库里」这一种情况才轮得到 init。
        if (!GitHistory.isNotRepository(status.error())) {
            return failure(I18nKeys.UI_GIT_INIT_NO_GIT);
        }
        SwitchResult inited = runGit(directory, I18nKeys.UI_GIT_INIT_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, SWITCH_TIMEOUT_SECONDS, "init");
        if (!inited.ok()) {
            return inited;
        }
        writeGitignore(directory, gitignoreLines);
        return inited;
    }

    /**
     * 写 {@code .gitignore}：只在文件不存在时创建，已有文件一律不碰（那是用户的内容）。
     *
     * @param directory 仓库根
     * @param lines     忽略规则
     */
    private static void writeGitignore(Path directory, List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        Path gitignore = directory.resolve(".gitignore");
        if (Files.exists(gitignore)) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            if (line != null && !line.isBlank()) {
                text.append(line.strip()).append('\n');
            }
        }
        if (text.isEmpty()) {
            return;
        }
        try {
            Files.writeString(gitignore, text.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // 写不进去不影响仓库本身：init 已经成功，忽略规则可以稍后手工补。
            AppLog.warn(LogChannel.GIT, "repo_init_gitignore_failed detail={0}",
                    String.valueOf(e.getMessage()));
        }
    }

    /**
     * 列出已配置的远端名（{@code git remote} 的输出按行拆）。
     *
     * @param directory 工作目录
     * @return 远端名；不是仓库或读不到时为空
     */
    public List<String> listRemotes(Path directory) {
        if (directory == null) {
            return List.of();
        }
        CommandResult result = readCommand(directory, "git", "remote");
        if (result.error() != null) {
            return List.of();
        }
        List<String> remotes = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            String name = line.strip();
            if (!name.isEmpty()) {
                remotes.add(name);
            }
        }
        return remotes;
    }

    /**
     * 当前分支是否已经配了 upstream（{@code git rev-parse @{upstream}} 能解析）。
     *
     * @param directory 工作目录
     * @return true 表示可以走普通的 push / pull / merge
     */
    public boolean hasUpstream(Path directory) {
        if (directory == null) {
            return false;
        }
        GitRun run = runForExit(directory, TIMEOUT_SECONDS, "git", "rev-parse", "--abbrev-ref",
                "--symbolic-full-name", "@{upstream}");
        return run != null && run.exit() == 0 && !run.output().isBlank();
    }

    /**
     * 当前分支是否至少有一个提交（HEAD 可解析）。
     *
     * <p>刚 init 的空仓库没有 HEAD，首次推送一定会被 Git 以「src refspec 不匹配」拒绝，
     * 调用方据此先拦住并提示「先去提交」。</p>
     *
     * @param directory 工作目录
     * @return true 表示有提交
     */
    public boolean hasCommits(Path directory) {
        if (directory == null) {
            return false;
        }
        GitRun run = runForExit(directory, TIMEOUT_SECONDS, "git", "rev-parse", "--verify", "-q",
                "HEAD");
        return run != null && run.exit() == 0;
    }

    /**
     * 远端名校验：字母数字与 {@code . _ -}，且不能以 {@code -} 开头（防止被当成选项）。
     *
     * @param name 远端名
     * @return true 表示合法
     */
    public static boolean isValidRemoteName(String name) {
        if (name == null || name.isBlank() || !name.equals(name.strip()) || name.startsWith("-")) {
            return false;
        }
        return name.matches("[A-Za-z0-9._-]+");
    }

    /**
     * 远端 URL 校验：非空、不含空白与控制字符、不以 {@code -} 开头。
     *
     * <p>不在这里判断是 https / ssh / 本地路径——git 自己认的传输方式比我们多，
     * 这里是防参数注入与明显的手误（空串、带空格、粘贴了换行）。</p>
     *
     * @param url 远端地址
     * @return true 表示可以交给 git
     */
    public static boolean isValidRemoteUrl(String url) {
        if (url == null) {
            return false;
        }
        String value = url.strip();
        if (value.isEmpty() || value.startsWith("-")) {
            return false;
        }
        for (int index = 0; index < value.length(); index++) {
            char ch = value.charAt(index);
            if (ch < 0x20 || ch == 0x7f || Character.isWhitespace(ch)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 添加一个远端（{@code git remote add <name> <url>}）。
     *
     * @param directory 工作目录
     * @param name      远端名
     * @param url       远端地址
     * @return 结果
     */
    public synchronized SwitchResult addRemote(Path directory, String name, String url) {
        if (directory == null || !Files.isDirectory(directory)) {
            return failure(I18nKeys.UI_GIT_REMOTE_ADD_FAILED);
        }
        if (!isValidRemoteName(name)) {
            return failure(I18nKeys.UI_GIT_REMOTE_INVALID);
        }
        if (!isValidRemoteUrl(url)) {
            return failure(I18nKeys.UI_GIT_REMOTE_URL_INVALID);
        }
        if (listRemotes(directory).contains(name)) {
            return failure(I18nKeys.UI_GIT_REMOTE_EXISTS);
        }
        SwitchResult result = runGit(directory, I18nKeys.UI_GIT_REMOTE_ADD_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, SWITCH_TIMEOUT_SECONDS,
                "remote", "add", name, url.strip());
        AppLog.info(LogChannel.GIT, "remote_add name={0} ok={1}", name, result.ok());
        return result;
    }

    /**
     * 推送当前分支并把远端设为 upstream（{@code git push -u <remote> <branch>}）。
     *
     * @param directory 工作目录
     * @param remote    远端名（必须已存在）
     * @param branch    本地分支名
     * @return 结果
     */
    public synchronized SyncResult pushWithUpstream(Path directory, String remote, String branch) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory");
        }
        if (!isValidRemoteName(remote) || branch == null || !isValidBranchName(branch)) {
            return new SyncResult(false, "invalid remote or branch");
        }
        if (!listRemotes(directory).contains(remote)) {
            return new SyncResult(false, "unknown remote: " + remote);
        }
        SyncResult result = sync(directory, "push", "git", "push", "-u", remote, branch);
        AppLog.info(LogChannel.GIT, "push_upstream remote={0} branch={1} ok={2}",
                remote, branch, result.ok());
        return result;
    }

    /**
     * 发布一个还没有 upstream 的分支：有 URL 就先加远端（默认 {@code origin}），再推并绑定 upstream。
     *
     * @param directory 工作目录
     * @param remote    远端名
     * @param url       远端地址；空表示远端已存在、只需要推
     * @param branch    本地分支名
     * @return 结果
     */
    public synchronized SyncResult publishBranch(Path directory, String remote, String url,
                                                String branch) {
        if (url != null && !url.isBlank()) {
            SwitchResult added = addRemote(directory, remote, url);
            if (!added.ok()) {
                return new SyncResult(false, added.message().isBlank()
                        ? "remote add failed" : added.message());
            }
        }
        return pushWithUpstream(directory, remote, branch);
    }

    /**
     * 远端 URL 的凭据目标：只有 http / https 远端需要账号密码（SSH 用密钥，本地路径不需要）。
     *
     * @param protocol 协议（小写）
     * @param host     主机名（小写，不含端口）
     * @param port     端口；默认端口时为空串
     */
    public record CredentialTarget(String protocol, String host, String port) {

        /** 规范化：空值兜底空串。 */
        public CredentialTarget {
            protocol = protocol == null ? "" : protocol;
            host = host == null ? "" : host;
            port = port == null ? "" : port;
        }
    }

    /**
     * 从远端 URL 提取凭据目标（协议 + 主机 [+ 端口]）。
     *
     * @param url 远端地址
     * @return 凭据目标；非 http / https（SSH、本地路径）或解析失败时为 {@code null}
     */
    public static CredentialTarget credentialTarget(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(url.strip());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isBlank()) {
                return null;
            }
            String lower = scheme.toLowerCase(Locale.ROOT);
            if (!"http".equals(lower) && !"https".equals(lower)) {
                return null;
            }
            int port = uri.getPort();
            return new CredentialTarget(lower, host.toLowerCase(Locale.ROOT),
                    port > 0 ? Integer.toString(port) : "");
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 凭据用户名是否合法：去空白后非空，且不含控制字符（换行会往 {@code git credential} 协议里注入字段）。
     *
     * @param username 用户名
     * @return true 表示可以写入凭据助手
     */
    public static boolean isValidCredentialUsername(String username) {
        if (username == null) {
            return false;
        }
        String value = username.strip();
        return !value.isEmpty() && isCredentialSafe(value);
    }

    /**
     * 凭据密码 / 令牌是否合法：非空，且不含控制字符（空格与各种符号原样保留）。
     *
     * @param password 密码或私人令牌
     * @return true 表示可以写入凭据助手
     */
    public static boolean isValidCredentialPassword(String password) {
        return password != null && !password.isEmpty() && isCredentialSafe(password);
    }

    /** 凭据协议按行解析：值里不能有换行 / NUL 等控制字符。 */
    private static boolean isCredentialSafe(String value) {
        for (int index = 0; index < value.length(); index++) {
            char ch = value.charAt(index);
            if (ch < 0x20 || ch == 0x7f) {
                return false;
            }
        }
        return true;
    }

    /**
     * 把 HTTPS 远端凭据交给 Git 自己的凭据助手保存，等价于在命令行完成一次登录并记住密码。
     *
     * <p>走 {@code git credential approve}：落点完全由 {@code credential.helper} 决定——
     * {@code manager}（Git for Windows 默认）写进 Windows 凭据管理器，{@code store} 写进
     * {@code ~/.git-credentials}。本机一个助手都没配时，只给当前仓库配 {@code store}
     * （等同原生 {@code git config credential.helper store}），让密码落盘且之后的普通 push 也能用。</p>
     *
     * @param directory 工作目录（仓库根）
     * @param url       远端 URL（必须是 http / https）
     * @param username  用户名
     * @param password  密码或私人令牌
     * @return 结果；失败时 message 为 Git 原文或空
     */
    public synchronized SwitchResult storeCredential(Path directory, String url,
                                                    String username, String password) {
        if (directory == null || !Files.isDirectory(directory)) {
            return failure(I18nKeys.UI_GIT_CREDENTIAL_FAILED);
        }
        CredentialTarget target = credentialTarget(url);
        if (target == null) {
            return failure(I18nKeys.UI_GIT_CREDENTIAL_UNSUPPORTED);
        }
        String user = username == null ? "" : username.strip();
        if (!isValidCredentialUsername(user) || !isValidCredentialPassword(password)) {
            return failure(I18nKeys.UI_GIT_CREDENTIAL_INVALID);
        }
        if (!hasCredentialHelper(directory)) {
            // 本机没有任何凭据助手：像原生 `git config credential.helper store` 一样只给当前仓库启用明文落盘。
            SwitchResult configured = runGit(directory, I18nKeys.UI_GIT_CREDENTIAL_FAILED,
                    I18nKeys.UI_GIT_SWITCH_TIMEOUT, SWITCH_TIMEOUT_SECONDS,
                    "config", "--local", "credential.helper", "store");
            if (!configured.ok()) {
                return configured;
            }
            AppLog.info(LogChannel.GIT, "credential_helper_enabled helper=store");
        }
        SwitchResult stored = credentialCommand(directory, "approve", target, user, password);
        AppLog.info(LogChannel.GIT, "credential_store host={0} ok={1}",
                target.host(), stored.ok());
        return stored;
    }

    /**
     * 用刚保存的账密推送失败（认证被拒）后，把凭据交给助手删掉，避免错误密码留在凭据管理器里。
     *
     * @param directory 工作目录
     * @param url       远端 URL
     * @param username  用户名
     * @param password  密码或私人令牌
     */
    public synchronized void rejectCredential(Path directory, String url, String username,
                                              String password) {
        CredentialTarget target = credentialTarget(url);
        if (directory == null || !Files.isDirectory(directory) || target == null
                || !isValidCredentialUsername(username)) {
            return;
        }
        SwitchResult erasure = credentialCommand(directory, "reject", target,
                username.strip(), password == null ? "" : password);
        AppLog.info(LogChannel.GIT, "credential_reject host={0} ok={1}",
                target.host(), erasure.ok());
    }

    /** 本机有没有配置任何凭据助手（{@code git config --get-all credential.helper} 非空）。 */
    private boolean hasCredentialHelper(Path directory) {
        CommandResult helpers = readCommand(directory, "git", "config", "--get-all",
                "credential.helper");
        return helpers.error() == null && !helpers.output().isBlank();
    }

    /**
     * 执行 {@code git credential approve|reject}：通过 stdin 按 git-credential 协议喂字段，
     * 不经过命令行参数（密码不会出现在进程列表里）。
     */
    private SwitchResult credentialCommand(Path directory, String action,
                                                   CredentialTarget target, String username,
                                                   String password) {
        List<String> lines = new ArrayList<>();
        lines.add("protocol=" + target.protocol());
        lines.add("host=" + target.host());
        if (!target.port().isEmpty()) {
            lines.add("port=" + target.port());
        }
        lines.add("username=" + username);
        lines.add("password=" + password);
        lines.add("");
        byte[] input = (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
        ProcessBuilder builder = new ProcessBuilder(gitExecutable(), "credential", action);
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return new SwitchResult(false, String.valueOf(e.getMessage()),
                    I18nKeys.UI_GIT_CREDENTIAL_FAILED);
        }
        try (var stdin = process.getOutputStream()) {
            stdin.write(input);
            stdin.flush();
        } catch (IOException ignored) {
            // 进程提前退出时写管道会失败；结果以退出码与输出为准。
        }
        StringBuffer output = new StringBuffer();
        Thread reader = Thread.ofVirtual().start(() -> {
            try (var stream = process.inputReader(StandardCharsets.UTF_8)) {
                char[] buffer = new char[1024];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    int remaining = Math.max(0, 4096 - output.length());
                    output.append(buffer, 0, Math.min(count, remaining));
                }
            } catch (IOException ignored) {
                // 超时销毁进程会关闭流；结果由调用线程报告。
            }
        });
        try {
            if (!process.waitFor(SWITCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return new SwitchResult(false, "git credential timed out",
                        I18nKeys.UI_GIT_CREDENTIAL_FAILED);
            }
            reader.join(1000);
            String message = output.toString().strip();
            boolean ok = process.exitValue() == 0;
            return new SwitchResult(ok, message, ok ? "" : I18nKeys.UI_GIT_CREDENTIAL_FAILED);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new SwitchResult(false, "git credential interrupted",
                    I18nKeys.UI_GIT_CREDENTIAL_FAILED);
        }
    }

    /**
     * 读取某个远端的 URL（{@code git remote get-url <name>}）。
     *
     * @param directory 工作目录
     * @param remote    远端名
     * @return URL；远端不存在或读取失败时为空串
     */
    public String remoteUrl(Path directory, String remote) {
        if (directory == null || !isValidRemoteName(remote)) {
            return "";
        }
        CommandResult result = readCommand(directory, "git", "remote", "get-url", remote);
        return result.error() == null ? result.output().strip() : "";
    }

    /** 凭据 / 权限类失败的特征串（Git 与各托管平台原文，统一按小写比较）。 */
    private static final List<String> AUTH_FAILURE_MARKERS = List.of(
            "could not read username", "could not read password", "terminal prompts disabled",
            "authentication failed", "permission denied (publickey)", "invalid username or password",
            "http basic: access denied", "returned error: 401", "returned error: 403",
            "repository not found", "you may not have permission", "authentication required");

    /**
     * 是否凭据 / 权限类失败（本机没存账号密码、密码或令牌不对、SSH 公钥没权限）。
     *
     * @param message Git 原文输出
     * @return true 表示属于认证类失败，界面应给针对性提示而不是只甩原文
     */
    public static boolean isAuthFailure(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        for (String marker : AUTH_FAILURE_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 是否配了提交身份（{@code user.name} 与 {@code user.email} 都能读到）。
     *
     * <p>只读不写：缺身份时 {@code git commit} 会直接拒绝，界面据此提示用户去设置，
     * 而不是替他往全局配置里塞一个名字。</p>
     *
     * @param directory 工作目录
     * @return true 表示两项都已配置
     */
    public boolean hasCommitIdentity(Path directory) {
        if (directory == null) {
            return false;
        }
        CommandResult name = readCommand(directory, "git", "config", "--get", "user.name");
        CommandResult mail = readCommand(directory, "git", "config", "--get", "user.email");
        return name.error() == null && !name.output().isBlank()
                && mail.error() == null && !mail.output().isBlank();
    }

    /**
     * 合并态（进行中 / 冲突文件）。
     *
     * @param merging   是否处于合并中（{@code MERGE_HEAD} 存在）
     * @param conflicts 仍未解决的冲突文件（相对仓库根）
     * @param error     读取冲突列表失败的原因；正常为空串
     */
    public record MergeState(boolean merging, List<String> conflicts, String error) {

        /** 规范化集合，避免下游出现 null。 */
        public MergeState {
            conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
            error = error == null ? "" : error;
        }

        /**
         * 没有进行中的合并。
         *
         * @return 空合并态
         */
        public static MergeState none() {
            return new MergeState(false, List.of(), "");
        }

        /**
         * 是否还有未解决的冲突。
         *
         * @return true 表示还有冲突
         */
        public boolean blocked() {
            return !conflicts.isEmpty();
        }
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

    /** 执行 fetch / pull：边跑边排空输出，超时强杀进程。 */
    private SyncResult runSyncCommand(Path directory, String... command) {
        ProcessBuilder builder = new ProcessBuilder(resolvedCommand(command));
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
        // 空仓库（init 之后还没提交）git 输出的是 "## No commits yet on master" /
        // 老版本 "## Initial commit on master"：去前缀后再按原逻辑截，否则会被截成 "No"。
        if (value.startsWith("No commits yet on ")) {
            value = value.substring("No commits yet on ".length());
        } else if (value.startsWith("Initial commit on ")) {
            value = value.substring("Initial commit on ".length());
        }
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
    private List<String> run(Path directory, String... command) {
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
    private CommandResult readCommand(Path directory, String... command) {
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
    private CommandResult readCommand(Path directory, long timeoutSeconds,
                                      String... command) {
        Process process = null;
        var readers = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor();
        try {
            ProcessBuilder builder = new ProcessBuilder(resolvedCommand(command));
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
