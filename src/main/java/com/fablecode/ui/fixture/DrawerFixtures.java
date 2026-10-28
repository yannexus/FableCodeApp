package com.fablecode.ui.fixture;

import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.diagnostics.ActivityEntry;

import java.util.List;

/**
 * 抽屉的评审模拟数据（只在 {@code -Dfablecode.preview=} 时装载）。
 *
 * <p>Activity 与 Output 没有真实数据源时不能凭空造：这里的数据只用于对照
 * {@code design/ui-prototype.html} 的版式，生产路径（{@link PreviewScenario#NONE}）不会加载，
 * 也不会被当成真实能力展示。Logs 页始终读真实的内存环形缓冲，不用模拟。</p>
 */
public final class DrawerFixtures {

    /** 工具类禁止实例化。 */
    private DrawerFixtures() {
    }

    /**
     * 活动列表（原型 {@code #paneActivity} 的七行，去掉原型里的 Cancelled：当前
     * {@code ToolState} 没有 cancelled 状态，不为了展示发明一个）。
     *
     * @return 活动条目
     */
    public static List<ActivityEntry> activity() {
        return List.of(
                new ActivityEntry("10:24:03", tool(ToolKind.READ,
                        "src/main/java/com/fablecode/ui/conversation/ConversationView.java")),
                new ActivityEntry("10:24:05", tool(ToolKind.EDIT,
                        "src/main/java/com/fablecode/acp/AcpClient.java")),
                new ActivityEntry("10:24:06", tool(ToolKind.EDIT,
                        "src/main/java/com/fablecode/ui/conversation/ComposerPanel.java")),
                new ActivityEntry("10:24:08", done(ToolKind.COMMAND, "mvn -q -DskipTests compile", "12.4s")),
                new ActivityEntry("10:24:21", failed(ToolKind.COMMAND, "mvn -q -DskipTests compile", "0.9s")),
                new ActivityEntry("10:24:22", running(ToolKind.EDIT,
                        "src/main/java/com/fablecode/acp/AcpClient.java")));
    }

    /**
     * Output 页的示例文本（原型 {@code pre.output}）。
     *
     * @return 多行文本
     */
    public static String output() {
        return """
                [opencode] warn  MCP server "filesystem" did not respond within 5000ms
                [opencode] info  retrying model request (1/3)
                [opencode] error process exited with code 1
                [opencode] hint  check the model key configured by the CLI""";
    }

    /**
     * 创建一条已完成的工具活动。
     *
     * @param kind   工具档位
     * @param target 目标展示值
     * @return 活动
     */
    private static ToolActivity tool(ToolKind kind, String target) {
        return new ToolActivity("", kind.defaultNameKey(), target, kind, ToolState.COMPLETED,
                null, "1.1s", List.of());
    }

    /**
     * 创建一条带耗时的完成活动。
     *
     * @param kind     工具档位
     * @param target   目标展示值
     * @param duration 耗时
     * @return 活动
     */
    private static ToolActivity done(ToolKind kind, String target, String duration) {
        return new ToolActivity("", kind.defaultNameKey(), target, kind, ToolState.COMPLETED,
                null, duration, List.of());
    }

    /**
     * 创建一条失败活动。
     *
     * @param kind     工具档位
     * @param target   目标展示值
     * @param duration 耗时
     * @return 活动
     */
    private static ToolActivity failed(ToolKind kind, String target, String duration) {
        return new ToolActivity("", kind.defaultNameKey(), target, kind, ToolState.FAILED,
                null, duration, List.of());
    }

    /**
     * 创建一条运行中的活动。
     *
     * @param kind   工具档位
     * @param target 目标展示值
     * @return 活动
     */
    private static ToolActivity running(ToolKind kind, String target) {
        return new ToolActivity("", kind.defaultNameKey(), target, kind, ToolState.RUNNING,
                null, "", List.of());
    }
}
