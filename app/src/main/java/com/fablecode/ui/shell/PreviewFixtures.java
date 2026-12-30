package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.attachment.ClipboardImages;
import com.fablecode.attachment.FileAttachment;
import com.fablecode.attachment.ImageAttachment;
import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitHistory;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ApprovalOption;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ErrorAction;
import com.fablecode.ui.conversation.ErrorNotice;
import com.fablecode.ui.conversation.ErrorSeverity;
import com.fablecode.ui.conversation.QuestionField;
import com.fablecode.ui.conversation.QuestionOption;
import com.fablecode.ui.conversation.QuestionRequest;
import com.fablecode.ui.conversation.SystemNote;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import com.fablecode.ui.shell.WorkbenchModel.Branch;
import com.fablecode.ui.shell.WorkbenchModel.FilePreview;
import com.fablecode.ui.shell.WorkbenchModel.GitChange;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.GitState;
import com.fablecode.ui.shell.WorkbenchModel.LogEntry;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;

import java.util.List;
import java.util.Map;
import java.nio.file.Path;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;

/**
 * 预览用的界面 fixture。
 *
 * <p>
 * <b>只允许出现在预览入口</b>（{@code -Dfablecode.preview=...}）：生产启动读不到这里，
 * 界面上一旦出现假数据就说明有人把 fixture 接到了真实路径上（{@code UI_DESIGN.md} §12）。
 * </p>
 *
 * <p>
 * 场景名与 {@code design/ui-prototype.html} 的 {@code #场景} 一一对应；内容照原型抄，
 * 覆盖会话正文、工具行、审批、错误块、文件树、Git、设置与日志。
 * </p>
 */
public final class PreviewFixtures {

  /** 预览模拟 Agent 声明的数据；生产仅使用 ACP 返回的列表。 */
  public static List<com.fablecode.session.SessionMode> sessionModes() {
    return List.of(
        new com.fablecode.session.SessionMode("build", "Build", "Make changes using the agent's configured tools."),
        new com.fablecode.session.SessionMode("plan", "Plan", "Explore and plan before making changes."));
  }

  /** 原型里的当前分支（不翻译）。 */
  private static final String CURRENT_BRANCH = "feature/acp-session";

  /** 原型输入器里的模型下拉选项（不翻译）。 */
  private static final List<String> MODEL_OPTIONS =
      List.of("gpt-4o", "claude-sonnet-4", "qwen-coder");

  /**
   * 原型当前模型。
   *
   * @return 模型 id
   */
  public static String currentModel() {
    return MODEL_OPTIONS.get(0);
  }

  /**
   * 原型模型选项。
   *
   * @return 模型 id 列表
   */
  public static List<String> modelOptions() {
    return MODEL_OPTIONS;
  }

  /**
   * 原型思考强度选项（不翻译）。
   *
   * @return 档位列表
   */
  public static List<com.fablecode.session.SessionThoughtLevel> thoughtLevels() {
    return List.of(
        new com.fablecode.session.SessionThoughtLevel("low", "Low", ""),
        new com.fablecode.session.SessionThoughtLevel("high", "High", ""),
        new com.fablecode.session.SessionThoughtLevel("max", "Max", ""),
        new com.fablecode.session.SessionThoughtLevel("default", "Default", ""));
  }

  /**
   * 原型当前思考强度。
   *
   * @return 档位值
   */
  public static String currentThoughtLevel() {
    return "high";
  }

  /** 原型上下文占用（token）。 */
  public static int contextUsed() {
    return 48_200;
  }

  /** 原型上下文窗口（token）。 */
  public static int contextSize() {
    return 200_000;
  }

  /**
   * 图片预览场景的样例图：渐变底 + 网格 + 同心圆，放大 / 缩小时细节可辨认。
   *
   * @return 图片附件；编码失败时为 null
   */
  public static ImageAttachment previewImage() {
    Canvas canvas = new Canvas(960, 600);
    GraphicsContext graphics = canvas.getGraphicsContext2D();
    graphics.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
        new Stop(0, Color.web("#2B2F3A")), new Stop(1, Color.web("#4A3F6B"))));
    graphics.fillRect(0, 0, 960, 600);
    graphics.setStroke(Color.web("#7B7FF6", 0.45));
    graphics.setLineWidth(1);
    for (int x = 0; x <= 960; x += 48) {
      graphics.strokeLine(x, 0, x, 600);
    }
    for (int y = 0; y <= 600; y += 48) {
      graphics.strokeLine(0, y, 960, y);
    }
    graphics.setStroke(Color.web("#E6E7EA"));
    graphics.setLineWidth(6);
    for (int radius = 60; radius <= 240; radius += 60) {
      graphics.strokeOval(480 - radius, 300 - radius, radius * 2.0, radius * 2.0);
    }
    graphics.setFill(Color.web("#7B7FF6"));
    graphics.fillOval(456, 276, 48, 48);
    WritableImage image = canvas.snapshot(null, null);
    ClipboardImages.Result result = ClipboardImages.fromFx(image);
    return result.ok() ? result.image() : null;
  }

  /**
   * 文件附件预览场景的样例：工作区内三个真实文件，只取元数据，不读内容。
   *
   * @return 文件引用列表
   */
  public static List<FileAttachment> previewFiles() {
    Path root = Path.of("").toAbsolutePath().normalize();
    return List.of(
        FileAttachment.of(root.resolve("pom.xml"), root),
        FileAttachment.of(root.resolve("README.md"), root),
        FileAttachment.of(root.resolve("app").resolve("pom.xml"), root));
  }

  /** 长模型列表预览：验证浮层高度上限、内部滚动与选中项定位。 */
  public static List<String> longModelOptions() {
    java.util.ArrayList<String> models = new java.util.ArrayList<>();
    for (int i = 0; i < 40; i++) {
      models.add(i % 2 == 0 ? "magpie/qoder-cn/model-" + i : "magpie/auto/model-" + i);
    }
    return List.copyOf(models);
  }

  /**
   * 工具类禁止实例化。
   */
  private PreviewFixtures() {
  }

  /**
   * 标准对话：一问一答，含列表、表格、代码块与两条工具活动（原型 {@code #standard}）。
   *
   * @return 条目
   */
  public static List<ConversationItem> standard() {
    return List.of(
        ChatMessage.user("Add a cancel button to the ACP session and wire it to `session/cancel`. "
            + "Only enable it while a task is running, and don't send duplicate cancels.", "10:23"),
        ChatMessage.agent("I'll guard the cancel path in **AcpClient** and expose one action to the "
            + "composer. Three changes:\n"
            + "\n"
            + "- Track the active prompt id and ignore repeated cancels.\n"
            + "- Show **Stop** only while a task is running.\n"
            + "- Write an audit entry for every cancel decision.\n"
            + "\n"
            + "| File | Change | Lines |\n"
            + "| --- | --- | ---: |\n"
            + "| `AcpClient.java` | Ignore repeated **cancel** requests | +18 |\n"
            + "| `ChatPanel.java` | Show **Stop** only while running | +6 |\n"
            + "| `AuditLog.java` | Record every cancel decision | +11 |\n"
            + "\n"
            + "Build passes. The composer now reflects task state:\n"
            + "\n"
            + "```java\n"
            + "// Composer reflects the session state.\n"
            + "stopButton.setOnAction(e -> {\n"
            + "    if (client.cancelCurrentTask()) {\n"
            + "        appendSystemNote(i18n.get(I18nKeys.CHAT_TASK_CANCELLED));\n"
            + "    }\n"
            + "});\n"
            + "\n"
            + "refreshComposer(client.isBusy() ? State.RUNNING : State.READY);\n"
            + "```\n", "10:24", List.of(
                edit("src/main/java/com/fablecode/acp/AcpClient.java", ToolState.COMPLETED,
                    I18nKeys.UI_CHAT_TOOL_STATUS_COMPLETED, "1.1s", List.of()),
                command("Compile the module to check the guard", "mvn -q -DskipTests compile",
                    ToolState.COMPLETED, I18nKeys.UI_CHAT_TOOL_STATUS_EXIT_ZERO, "12.4s",
                    List.of("cwd  C://work//fablecode",
                        "[INFO] Compiling 47 source files with javac [debug release 25]",
                        "[INFO] BUILD SUCCESS",
                        "[INFO] Total time:  12.381 s"))), false),
        ChatMessage.user("Go ahead.", "10:25"),
        ChatMessage.agent("Done. `cancelCurrentTask()` clears the active prompt id first, so a second "
            + "click returns false instead of sending another frame.", "10:26"));
  }

  /**
   * 长消息：验证限宽 840 下的换行、小标题、列表、代码块与工具行（原型 {@code #long}）。
   *
   * @return 条目
   */
  public static List<ConversationItem> longThread() {
    return List.of(
        ChatMessage.user("Walk me through how the permission round-trip is structured, and where the "
            + "UI boundary sits.", "10:31"),
        ChatMessage.agent("### Permission round-trip\n"
            + "\n"
            + "Every `session/request_permission` arrives on the ACP read thread and is handed to the "
            + "application layer as a typed request. The UI never parses JSON-RPC; it receives a display "
            + "model with the tool name, target, original request text and the option list returned by the agent.\n"
            + "\n"
            + "The approval window is a single modal. It preserves the protocol option ids, focuses the "
            + "safe choice, and returns exactly one decision. Escape and window close map to **cancelled**, "
            + "which is distinct from choosing a reject option. That distinction matters because the agent "
            + "may treat them differently.\n"
            + "\n"
            + "- The service layer records the audit entry, never the UI.\n"
            + "- Only one request is shown at a time; additional requests are represented by a pending count.\n"
            + "- If the session ends or the task is cancelled, the stale window closes and no late response is sent.\n"
            + "\n"
            + "### Handler shape\n"
            + "\n"
            + "The handler keeps a request id, the original options and a completion flag. The flag is what "
            + "makes the response idempotent under double clicks, timeouts and session teardown.\n"
            + "\n"
            + "```java\n"
            + "public void decide(String id, String optionId) {\n"
            + "    Pending p = pending.remove(id);\n"
            + "    if (p == null || !p.done.compareAndSet(false, true)) {\n"
            + "        return; // already answered or expired\n"
            + "    }\n"
            + "    p.future.complete(new Decision(optionId));\n"
            + "}\n"
            + "```\n"
            + "\n"
            + "The important invariant is that a request is removed from the map before completion, so a "
            + "late cancel or a second click cannot complete it twice.", "10:32", List.of(
                edit("src/main/java/com/fablecode/acp/AcpPermissionHandler.java",
                    ToolState.COMPLETED, I18nKeys.UI_CHAT_TOOL_STATUS_COMPLETED, "2.3s", List.of())),
            false));
  }

  /**
   * 运行中的会话：一条进行中的命令与一条排队中的编辑（原型 {@code #running}）。
   *
   * @return 条目
   */
  public static List<ConversationItem> running() {
    return List.of(
        ChatMessage.user("Add the cancel guard, then compile to make sure it still builds.", "10:24"),
        ChatMessage.agent("I'll update the cancel path and compile the module to check the guard.",
            "10:24", List.of(
                command("mvn -q -DskipTests compile", ToolState.RUNNING,
                    I18nKeys.UI_CHAT_TOOL_STATUS_RUNNING, "12.4s",
                    List.of("cwd  C:\\work\\fablecode",
                        "input  mvn -q -DskipTests compile",
                        "[INFO] Compiling 47 source files with javac [debug release 25]",
                        "[INFO] BUILD SUCCESS",
                        "[INFO] Total time:  12.381 s")),
                edit("src/main/java/com/fablecode/ui/ChatPanel.java", ToolState.QUEUED,
                    I18nKeys.UI_CHAT_TOOL_STATUS_QUEUED, "—", List.of()),
                new ToolActivity("subagent", "", "Review workspace services", ToolKind.OTHER,
                    ToolState.RUNNING, null, "", List.of())), true));
  }

  /**
   * 等待审批：消息 + 行内审批块（原型 {@code #permission}）。
   *
   * @param options 协议返回的选项
   * @return 条目
   */
  public static List<ConversationItem> permission(List<ApprovalOption> options) {
    List<ConversationItem> items = new java.util.ArrayList<>(running());
    items.add(new ApprovalRequest("req-7", "run_command", "C:\\work\\fablecode",
        "mvn -q -DskipTests compile", options, 1));
    return List.copyOf(items);
  }

  /**
   * 等待提问作答：消息 + 行内问题块（原型 {@code #question}）。
   *
   * @return 条目
   */
  public static List<ConversationItem> question() {
    List<ConversationItem> items = new java.util.ArrayList<>(running());
    List<QuestionField> fields = List.of(
        new QuestionField("command", "Command", "Pick the build command to run", "string",
            List.of(new QuestionOption("compile", "mvn -q compile", "Compile without tests"),
                    new QuestionOption("test", "mvn -q test", "Compile and run the test suite")),
            true, true, 0));
    items.add(new QuestionRequest("q-1", "task", "Which build command should I run?", fields, 1));
    return List.copyOf(items);
  }

  /**
   * 审批的三种选项集合。
   *
   * @param preset {@code standard} / {@code custom} / {@code none}
   * @return 选项
   */
  public static List<ApprovalOption> approvalOptions(String preset) {
    if ("custom".equals(preset)) {
      return List.of(
          ApprovalOption.reject("reject_once", "Reject"),
          ApprovalOption.allowAlways("allow_always", "Always allow"),
          new ApprovalOption("allow_for_folder", "Allow for this folder",
              com.fablecode.ui.conversation.ApprovalOptionKind.OTHER),
          ApprovalOption.allowOnce("allow_once", "Allow once"));
    }
    if ("none".equals(preset)) {
      return List.of();
    }
    return List.of(
        ApprovalOption.reject("reject_once", "Reject"),
        ApprovalOption.allowAlways("allow_always", "Always allow"),
        ApprovalOption.allowOnce("allow_once", "Allow once"));
  }

  /**
   * 失败态：失败的工具行 + 错误块（原型 {@code #failed}）。
   *
   * @return 条目
   */
  public static List<ConversationItem> failed() {
    String nativeError = "code=1 · prompt=7 · channel=agent-stderr\n"
        + "[ERROR] Failed to execute goal on project fablecode: Could not resolve dependencies\n"
        + "[ERROR] com.fablecode:missing-module:jar:0.1.0 was not found";
    ErrorNotice notice = new ErrorNotice(ErrorSeverity.ERROR,
        I18nKeys.ACP_ERROR_PROMPT, new Object[0],
        I18nKeys.UI_ERROR_NATIVE_DETAIL, new Object[]{nativeError},
        List.of(ErrorAction.openLogs(I18nKeys.UI_ERROR_OPEN_LOGS)));
    return List.of(
        ChatMessage.user("Add the cancel guard, then compile to make sure it still builds.", "10:24"),
        ChatMessage.agent("I'll compile first so we know the baseline before touching the cancel path.",
            "10:24", List.of(
                command("mvn -q -DskipTests compile", ToolState.FAILED,
                    I18nKeys.UI_CHAT_TOOL_STATUS_EXIT_ONE, "0.9s",
                    List.of("cwd  C://work//fablecode",
                        "[ERROR] Failed to execute goal on project fablecode: Could not resolve dependencies",
                        "[ERROR] com.fablecode:missing-module:jar:0.1.0 was not found",
                        "[ERROR] -> [Help 1]"))), false),
        notice);
  }

  /**
   * 系统提示三档：info / warn / error（原型 {@code #notes}）。
   *
   * @return 条目
   */
  public static List<ConversationItem> notes() {
    return List.of(
        SystemNote.info(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCHED, CURRENT_BRANCH),
        SystemNote.warning(I18nKeys.UI_STATUS_LOGS_UNWRITABLE),
        SystemNote.error(I18nKeys.UI_CHAT_NOTE_BRANCH_SWITCH_FAILED, "release/0.1",
            I18n.get(I18nKeys.UI_GIT_SWITCH_CHANGED)));
  }

  /**
   * 空会话。
   *
   * @return 空列表
   */
  public static List<ConversationItem> empty() {
    return List.of();
  }

  /**
   * 左侧会话列表。
   *
   * @return 会话
   */
  public static List<Session> sessions() {
    return List.of(
        new Session("refactor", "Refactor cancel flow", "OpenCode", "Now", SessionState.RUNNING),
        new Session("scaling", "Fix 125% scaling", "OpenCode", "2h ago", SessionState.IDLE),
        new Session("git-empty", "Git panel empty state", "OpenCode", "Yesterday", SessionState.IDLE));
  }

  /**
   * 工作区文件树（相对路径 + 变更标记）。
   *
   * @return {路径, 标记字母} 数组
   */
  public static List<String[]> workspaceFiles() {
    return List.of(
        new String[] {"src/main/java/com/fablecode/acp/AcpClient.java", "M"},
        new String[] {"src/main/java/com/fablecode/acp/AcpConnection.java", ""},
        new String[] {"src/main/java/com/fablecode/acp/AcpPermissionHandler.java", ""},
        new String[] {"src/main/java/com/fablecode/ui/ChatPanel.java", "M"},
        new String[] {"src/main/java/com/fablecode/ui/FableCodeFrame.java", ""},
        new String[] {"src/main/java/com/fablecode/ui/GitPanel.java", ""},
        new String[] {"src/main/resources/i18n/messages_en.properties", "M"},
        new String[] {"pom.xml", ""},
        new String[] {"README.md", ""});
  }

  /**
   * 工作区里的空目录（原型树里的 docs / scripts）。
   *
   * @return 相对目录
   */
  public static List<String> workspaceFolders() {
    return List.of("docs", "scripts");
  }

  /**
   * 输入器 Agent 选择器（原型只有前三个）。
   *
   * @return Agent
   */
  public static List<Agent> agentPicker() {
    List<Agent> all = new AgentCatalog(agentsConfig()).rows();
    return List.of(all.get(0), all.get(1), all.get(2));
  }

  /**
   * 预览详情浮层的会话信息（原型写死的演示值）。
   *
   * @return {sessionId, cwd, created}
   */
  public static String[] sessionDetails() {
    return new String[] {"ses_01J8Z6QK3", "C:\\work\\fablecode", "2026-11-02 10:21"};
  }

  /**
   * 本地与远程分支（预览用的浮层内容）。
   *
   * @return 分支
   */
  public static List<Branch> branches() {
    return List.of(
        new Branch(CURRENT_BRANCH, true),
        new Branch("feature/permission-dialog", false),
        new Branch("fix/scaling-125", false),
        new Branch("main", false),
        new Branch("release/0.1", false),
        new Branch("origin/main", false, true),
        new Branch("origin/release/0.1", false, true));
  }

  /**
   * 有变更的 Git 快照。
   *
   * @return 快照
   */
  public static GitSnapshot gitChanges() {
    return new GitSnapshot(CURRENT_BRANCH, 0, 0,
        List.of(new GitChange("src/main/java/com/fablecode/acp/AcpClient.java", "M"),
            new GitChange("src/main/java/com/fablecode/ui/ChatPanel.java", "M")),
        List.of(new GitChange("src/main/java/com/fablecode/acp/AcpClient.java", "M"),
            new GitChange("src/main/java/com/fablecode/ui/FableCodeFrame.java", "M"),
            new GitChange("src/main/resources/i18n/messages_en.properties", "M")),
        List.of(new GitChange("notes/scratch.md", "U")),
        GitState.CHANGES);
  }

  /**
   * 干净工作区。
   *
   * @return 快照
   */
  public static GitSnapshot gitClean() {
    return new GitSnapshot(CURRENT_BRANCH, 0, 0, List.of(), List.of(), List.of(), GitState.CLEAN);
  }

  /**
   * 非 Git 仓库。
   *
   * @return 快照
   */
  public static GitSnapshot gitNoRepo() {
    return new GitSnapshot("", 0, 0, List.of(), List.of(), List.of(), GitState.NO_REPO);
  }

  /**
   * 提交图 fixture：三条分支、四次合并、一个标签与一个远端引用。
   *
   * <p>顺序按时间倒序，父提交一定排在子提交之后（与 {@code git log --date-order} 一致）；
   * 特意留了一条中文主题，预览里能同时看到多字节文字与泳道。</p>
   *
   * @return 历史快照
   */
  public static GitHistory.Snapshot gitHistory() {
    long base = 1_797_100_000L;
    long day = 86_400L;
    List<GitHistory.Commit> commits = List.of(
        graphCommit("9f3c1a2", "Merge branch 'feature/login'", List.of("4b7e0d1", "c1d2e3f"),
            "Yan", base,
            List.of(ref("HEAD", GitHistory.RefKind.HEAD), ref("main", GitHistory.RefKind.LOCAL),
                ref("origin/main", GitHistory.RefKind.REMOTE))),
        graphCommit("4b7e0d1", "Merge branch 'perf/graph'", List.of("7a5b9c0", "e8d4f21"),
            "Yan", base - 3 * 3600, List.of()),
        graphCommit("7a5b9c0", "Polish the composer hover state", List.of("3d6e8b4"),
            "Lin", base - day, List.of()),
        graphCommit("c1d2e3f", "Add login rate limiting", List.of("5f2a7d9"),
            "Ada", base - day - 2 * 3600,
            List.of(ref("feature/login", GitHistory.RefKind.LOCAL))),
        graphCommit("e8d4f21", "Cache lane widths while scrolling", List.of("3d6e8b4"),
            "Yan", base - 2 * day, List.of()),
        graphCommit("3d6e8b4", "Bump ACP client to 0.2.1", List.of("8c0b5e6"),
            "Lin", base - 2 * day - 4 * 3600, List.of()),
        graphCommit("5f2a7d9", "Extract LoginController", List.of("8c0b5e6"),
            "Ada", base - 3 * day, List.of()),
        graphCommit("8c0b5e6", "Release 1.2", List.of("2e9f6a3"),
            "Yan", base - 5 * day, List.of(ref("v1.2", GitHistory.RefKind.TAG))),
        graphCommit("2e9f6a3", "Merge branch 'release/1.1'", List.of("b4c7d18", "d9e2a55"),
            "Yan", base - 8 * day, List.of()),
        graphCommit("b4c7d18", "Tune virtualized row heights", List.of("7b1c4f8"),
            "Lin", base - 9 * day, List.of()),
        graphCommit("d9e2a55", "Document session recovery", List.of("7b1c4f8"),
            "Ada", base - 9 * day - 3600, List.of()),
        graphCommit("7b1c4f8", "中文提交主题：调整泳道配色", List.of("1a0d3e7"),
            "Yan", base - 12 * day, List.of()),
        graphCommit("1a0d3e7", "Initial commit", List.of(),
            "Yan", base - 20 * day, List.of()));
    return new GitHistory.Snapshot(GitHistory.State.OK, commits, false, "");
  }

  /** 预览提交图的单条提交。 */
  private static GitHistory.Commit graphCommit(String shortHash, String subject,
      List<String> parentShorts, String author, long time, List<GitHistory.Ref> refs) {
    List<String> parents = parentShorts.stream().map(PreviewFixtures::graphHash).toList();
    return new GitHistory.Commit(graphHash(shortHash), shortHash, parents, author, time, refs,
        subject);
  }

  /**
   * 提交详情 fixture：一段多行正文 + 六个变更文件（含重命名、删除与二进制）。
   *
   * <p>数量与宽度都按 288px 栏准备：加号 / 减号两列要对齐，路径要能看出目录被省略。</p>
   *
   * @param commit 选中的提交（只用到主题与作者，保证详情与列表对得上）
   * @return 详情
   */
  public static com.fablecode.git.CommitDetail commitDetail(GitHistory.Commit commit) {
    String body = (commit.subject().isBlank() ? "Merge branch" : commit.subject())
        + "\n\n"
        + "- data: read the body and the changed files with two git show calls;\n"
        + "  --name-status and --numstat cannot be combined.\n"
        + "- ui: replace the list with the detail view, Esc goes back.\n"
        + "- tests: cover rename / delete / binary rows.\n";
    return new com.fablecode.git.CommitDetail(body, List.of(
        new com.fablecode.git.CommitDetail.FileChange("M",
            "app/src/main/java/com/fablecode/ui/shell/GitGraphPane.java", 62, 8),
        new com.fablecode.git.CommitDetail.FileChange("A",
            "app/src/main/java/com/fablecode/ui/shell/CommitDetailView.java", 214, 0),
        new com.fablecode.git.CommitDetail.FileChange("M",
            "app/src/main/java/com/fablecode/git/GitService.java", 96, 12),
        new com.fablecode.git.CommitDetail.FileChange("D",
            "app/src/main/java/com/fablecode/ui/shell/GraphListOnly.java", 0, 37),
        new com.fablecode.git.CommitDetail.FileChange("R",
            "docs/UI_DESIGN.md", 18, 2),
        new com.fablecode.git.CommitDetail.FileChange("M",
            "fableui/src/main/resources/com/fableui/ui/theme/tokens.css", 3, 1),
        new com.fablecode.git.CommitDetail.FileChange("M",
            "app/src/main/resources/com/fablecode/ui/assets/app-icon.png", -1, -1)),
        false, "");
  }

  /** 把 7 位短 hash 补成 40 位，保证唯一即可（预览不参与真实 Git 操作）。 */
  private static String graphHash(String shortHash) {
    return (shortHash + "0".repeat(40)).substring(0, 40);
  }

  /** 预览里的一个参考。 */
  private static GitHistory.Ref ref(String name, GitHistory.RefKind kind) {
    return new GitHistory.Ref(name, kind);
  }

  /**
   * 预览用的 Agent 配置（设置页草稿的起点）。
   *
   * <p>
   * 端点文本必须与旧的 fixture 行逐字符一致：表格的 Endpoint 列是 {@code command + args} 拼出来的，
   * 所以 {@code "opencode acp"} 要拆成 command {@code opencode} + args {@code [acp]}，
   * 否则 24 个评审场景的像素比对会凭空多出差异。Local Gateway 的端点本来就是一句展示文本，
   * 整体塞进 command——预览不落盘，不会有人拿它去 spawn 进程。
   * </p>
   *
   * @return 配置
   */
  public static AcpConfig agentsConfig() {
    return new AcpConfig(1, "opencode", List.of(
        new AgentProfile("opencode", "OpenCode", "opencode", List.of("acp"), true, Map.of()),
        new AgentProfile("qwen", "Qwen Code", "qwen", List.of("--acp"), false, Map.of()),
        new AgentProfile("claude", "Claude Code", "claude-code", List.of("--acp"), true, Map.of()),
        new AgentProfile("gateway", "Local Gateway", "http://127.0.0.1:8080/v1 · openai-chat",
            List.of(), true, Map.of())));
  }

  /**
   * 设置页显示用的配置文件路径。
   *
   * @return 路径
   */
  public static String configPath() {
    return "C:\\FableCode\\acp\\acp.json";
  }

  /**
   * 设置页显示用的日志目录。
   *
   * @return 路径
   */
  public static String logDirectory() {
    return "C:\\FableCode\\logs";
  }

  /**
   * 日志抽屉的预置行。
   *
   * @return 日志
   */
  public static List<LogEntry> logs() {
    return List.of(
        new LogEntry("10:24:03.412", "INFO", "[acp]", "session/prompt id=7 status=started"),
        new LogEntry("10:24:03.418", "DEBUG", "[acp]", "session/update agent_message_chunk"),
        new LogEntry("10:24:05.002", "INFO", "[activity]", "tool=edit_file status=completed durationMs=1812"),
        new LogEntry("10:24:08.120", "INFO", "[process]", "spawn command=mvn args=6 pid=24155"),
        new LogEntry("10:24:19.331", "WARN", "[git]", "status refresh skipped: repository busy"),
        new LogEntry("10:24:20.114", "ERROR", "[agent-stderr]", "process exited with code 1"),
        new LogEntry("10:24:20.118", "INFO", "[app]", "prompt id=7 finished status=error"),
        new LogEntry("10:24:21.004", "INFO", "[audit]", "acp.cancel promptId=7 decision=sent"),
        new LogEntry("14:18:49.486", "ERROR", "[acp]",
            "session_service_prompt_failed sessionId=ses_e319abfa8ffef3nbVPWZ3mIGNf "
                + "detail=code=-32003 Internal error: Free usage limit reached. "
                + "Connect a provider or subscribe to OpenCode to continue."));
  }

  /**
   * 取文件预览；未预置的文件给一段说明，避免点开是空白。
   *
   * @param path 相对路径
   * @return 文件预览
   */
  /**
   * 分支比较 fixture：两侧提交与差异文件列表，供并排 diff 预览使用。
   *
   * @return 分支比较结果
   */
  public static GitBranchCompare branchCompare() {
    List<GitHistory.Commit> commits = gitHistory().commits();
    return new GitBranchCompare(true, "", 2, 1,
        List.of(commits.get(0), commits.get(2)), List.of(commits.get(3)),
        List.of(new GitBranchCompare.ChangedFile(
                "src/main/java/com/fablecode/acp/AcpClient.java", "M", 18, 6),
            new GitBranchCompare.ChangedFile(
                "src/main/java/com/fablecode/ui/ChatPanel.java", "A", 42, 0),
            new GitBranchCompare.ChangedFile(
                "src/main/resources/i18n/messages_en.properties", "D", 0, 3)));
  }

  /**
   * 预览用的固定 diff：两个 hunk，包含上下文 / 删除 / 新增。
   *
   * <p>只在 {@code -Dfablecode.preview=...} 下使用；真实内容由 Git 读取。</p>
   *
   * @param path 文件相对路径
   * @return unified diff 文本
   */
  public static String diffPreview(String path) {
    String name = path == null || path.isBlank()
        ? "src/main/java/com/fablecode/acp/AcpClient.java" : path;
    return "diff --git a/" + name + " b/" + name + "\n"
        + "index 4d1a2b3..9c8e7f6 100644\n"
        + "--- a/" + name + "\n"
        + "+++ b/" + name + "\n"
        + "@@ -42,7 +42,8 @@ final class AcpClient {\n"
        + "   private void dispatch(String line) {\n"
        + "     JsonNode message = parse(line);\n"
        + "-    if (message == null) return;\n"
        + "+    if (message == null) {\n"
        + "+      return;\n"
        + "+    }\n"
        + "     String method = text(message, \"method\");\n"
        + "     pending.complete(method, message);\n"
        + "   }\n"
        + "@@ -118,6 +119,7 @@ final class AcpClient {\n"
        + "   void close() {\n"
        + "     running = false;\n"
        + "+    pending.cancelAll();\n"
        + "     process.destroy();\n"
        + "   }\n";
  }

  public static FilePreview filePreview(String path) {
    if (path == null || path.isBlank()) {
      return new FilePreview("", "text", "", false);
    }
    if (path.endsWith("AcpClient.java")) {
      return new FilePreview(path, "Java", ACP_CLIENT, true);
    }
    if (path.endsWith("AcpConnection.java")) {
      return new FilePreview(path, "Java", ACP_CONNECTION, false);
    }
    if (path.endsWith("AcpPermissionHandler.java")) {
      return new FilePreview(path, "Java", ACP_PERMISSION, false);
    }
    if (path.endsWith("ChatPanel.java")) {
      return new FilePreview(path, "Java", CHAT_PANEL, true);
    }
    if (path.endsWith("messages_en.properties")) {
      return new FilePreview(path, "properties", MESSAGES, true);
    }
    if (path.endsWith("pom.xml")) {
      return new FilePreview(path, "XML", POM, false);
    }
    if (path.endsWith("README.md")) {
      return new FilePreview(path, "Markdown", README, false);
    }
    return new FilePreview(path, "Java",
        "// Read-only preview for " + path + "\n"
            + "// The real file content is loaded by the workspace service in stage B.\n", false);
  }

  /**
   * 编辑工具行。
   */
  private static ToolActivity edit(String path, ToolState state, String statusKey, String duration,
                                   List<String> detail) {
    return new ToolActivity("", I18nKeys.UI_CHAT_TOOL_EDIT, path, ToolKind.EDIT, state,
        statusKey, duration, detail);
  }

  /**
   * 命令工具行。
   */
  private static ToolActivity command(String command, ToolState state, String statusKey,
                                      String duration, List<String> detail) {
    return new ToolActivity("", I18nKeys.UI_CHAT_TOOL_COMMAND, command, ToolKind.COMMAND, state,
        statusKey, duration, detail);
  }

  /**
   * 带任务描述的命令行：行上显示任务，命令挂行尾。
   */
  private static ToolActivity command(String task, String command, ToolState state, String statusKey,
                                      String duration, List<String> detail) {
    return new ToolActivity("", I18nKeys.UI_CHAT_TOOL_COMMAND, task, ToolKind.COMMAND, state,
        statusKey, duration, detail, command);
  }

  /** 原型 AcpClient.java 预览正文。 */
  private static final String ACP_CLIENT = """
      package com.fablecode.acp;

      import java.util.concurrent.CompletableFuture;
      import java.util.concurrent.atomic.AtomicReference;

      // One session at a time: the client owns the process, the prompt id and the
      // cancel guard. The UI layer never sees a JSON-RPC frame.
      public final class AcpClient implements AutoCloseable {

          private final AcpConnection connection;
          private final AtomicReference<String> activePrompt = new AtomicReference<>();

          public AcpClient(AcpConnection connection) {
              this.connection = connection;
          }

          public boolean isBusy() {
              return activePrompt.get() != null;
          }

          // Cancelling twice must not send two session/cancel frames. The first call
          // clears the id; the second sees null and returns false.
          public boolean cancelCurrentTask() {
              String id = activePrompt.getAndSet(null);
              if (id == null) {
                  return false;
              }
              connection.notify("session/cancel", new CancelParams(id));
              return true;
          }

          public CompletableFuture<Void> prompt(String sessionId, String text) {
              activePrompt.set(sessionId);
              return connection.request("session/prompt", new PromptParams(sessionId, text))
                      .thenApply(frame -> null);
          }

          @Override
          public void close() {
              activePrompt.set(null);
              connection.close();
          }
      }
      """;

  /** 原型 AcpConnection.java 预览正文。 */
  private static final String ACP_CONNECTION = """
      package com.fablecode.acp;

      import java.io.BufferedReader;
      import java.io.InputStreamReader;
      import java.nio.charset.StandardCharsets;

      // Owns the child process and the line-delimited JSON-RPC stream. Reads happen
      // on one thread only; callers never touch the process streams directly.
      final class AcpConnection implements AutoCloseable {

          private final Process process;
          private final BufferedReader reader;

          AcpConnection(Process process) {
              this.process = process;
              this.reader = new BufferedReader(
                      new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
          }

          void notify(String method, Object params) {
              write(frame(method, params, null));
          }

          void close() {
              process.destroy();
          }
      }
      """;

  /** 原型 AcpPermissionHandler.java 预览正文。 */
  private static final String ACP_PERMISSION = """
      package com.fablecode.acp;

      import java.util.Map;
      import java.util.concurrent.CompletableFuture;
      import java.util.concurrent.ConcurrentHashMap;

      // Every request is removed from the map before it completes, so a late cancel
      // or a second click cannot answer the same request twice.
      public final class AcpPermissionHandler {

          private final Map<String, Pending> pending = new ConcurrentHashMap<>();

          public CompletableFuture<Decision> request(PermissionRequest req) {
              Pending p = new Pending(req.options());
              pending.put(req.id(), p);
              return p.future;
          }

          public void decide(String id, String optionId) {
              Pending p = pending.remove(id);
              if (p == null || !p.done.compareAndSet(false, true)) {
                  return; // already answered or expired
              }
              p.future.complete(new Decision(optionId));
          }

          public void cancelAll() {
              pending.forEach((id, p) -> {
                  if (p.done.compareAndSet(false, true)) {
                      p.future.complete(Decision.cancelled());
                  }
              });
              pending.clear();
          }
      }
      """;

  /** 原型 ChatPanel.java 预览正文。 */
  private static final String CHAT_PANEL = """
      package com.fablecode.ui;

      import javax.swing.JPanel;
      import javax.swing.JTextArea;

      // The composer mirrors the session state. It never starts or stops a task on
      // its own: it only reflects what the client already reported.
      final class ChatPanel extends JPanel {

          private final JTextArea input = new JTextArea(2, 40);
          private State state = State.READY;

          enum State { READY, RUNNING, WAITING, CLOSED }

          void refreshComposer(State next) {
              this.state = next;
              boolean closed = next == State.CLOSED;
              input.setEnabled(!closed);
              input.setEditable(!closed);
              stopButton.setVisible(next == State.RUNNING || next == State.WAITING);
              sendButton.setVisible(next == State.READY);
          }

          void appendSystemNote(String text) {
              transcript.append("\\n" + text + "\\n");
          }

          State state() {
              return state;
          }
      }
      """;

  /** 原型 messages_en.properties 预览正文。 */
  private static final String MESSAGES = """
      # Chat surface
      chat.composer.placeholder=Message {0}
      chat.task.cancelled=Task cancelled
      chat.hint.idle=Ctrl+Enter to send, Enter for newline
      chat.hint.running=Task running - Stop to cancel

      # Permission dialog
      permission.title=Permission required
      permission.allowOnce=Allow once
      permission.alwaysAllow=Always allow
      permission.cancel=Cancel request

      # Status bar
      status.ready=Ready
      status.failed=Failed - Agent process exited
      """;

  /** 原型 pom.xml 预览正文。 */
  private static final String POM = """
      <?xml version="1.0" encoding="UTF-8"?>
      <project xmlns="http://maven.apache.org/POM/4.0.0">
        <modelVersion>4.0.0</modelVersion>

        <groupId>com.fablecode</groupId>
        <artifactId>fablecode</artifactId>
        <version>0.1.0</version>

        <properties>
          <maven.compiler.release>25</maven.compiler.release>
          <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        </properties>
      </project>
      """;

  /** 原型 README.md 预览正文。 */
  private static final String README = """
      # FableCode

      A desktop client for ACP agents. No telemetry, no network calls of its own.

      - Workspace tree, agent sessions and source control live in the side panels.
      - The center area is tabbed: sessions and files share one tab strip.
      - Permission requests are answered inline, in the conversation.
      - Git supports fetch / pull / commit / push; branch merges live in the branch switcher; per-file staging is not available.
      """;
}
