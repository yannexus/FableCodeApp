package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.session.SessionMode;
import com.fablecode.session.SessionThoughtLevel;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.PopoverItem;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话页的 Agent 芯片：配置清空、Manage agents 入口、Agent 被删除后的不可用态与恢复。
 */
class SessionPaneAgentTest {

    /** 临时目录（会话快照）。 */
    @TempDir
    Path tempDir;

    /** 初始化工具箱，不显示真实窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
    }

    /** 清空后四类芯片全部隐藏且不占位。 */
    @Test
    void clearAgentConfigHidesModelEffortModeAndContext() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            pane.setModelOptions(List.of("gpt-5", "claude-4"), "gpt-5");
            pane.setThoughtLevels(List.of(
                    new SessionThoughtLevel("low", "Low", ""),
                    new SessionThoughtLevel("high", "High", "")), "high");
            pane.setSessionModes(List.of(
                    new SessionMode("build", "Build", ""),
                    new SessionMode("plan", "Plan", "")), "build");
            pane.setContextUsage(1200, 128000);

            assertTrue(visible(pane.lookup(".fx-model-chip")), "模型芯片应可见");
            assertTrue(visible(pane.lookup(".fx-effort-chip")), "思考强度芯片应可见");
            assertTrue(visible(pane.lookup(".fx-mode-chip")), "模式芯片应可见");
            assertTrue(visible(pane.lookup(".fx-context-meter")), "上下文计量应可见");

            pane.clearAgentConfig();

            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_MODEL_UNKNOWN),
                ((Button) pane.lookup(".fx-model-chip")).getAccessibleText(),
                "清空后模型芯片应回到占位文案");
            assertFalse(visible(pane.lookup(".fx-effort-chip")), "清空后思考强度芯片应隐藏");
            assertFalse(visible(pane.lookup(".fx-mode-chip")), "清空后模式芯片应隐藏");
            assertFalse(visible(pane.lookup(".fx-context-meter")), "清空后上下文计量应隐藏");
            pane.dispose();
        });
    }

    /** ACP 协议标记：仅在 Agent 选择浮层的条目里显示；芯片表面不显示，非 ACP 条目也不显示。 */
    @Test
    void acpProtocolTagShowsInAgentPickerForAcpAgent() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            WorkbenchModel.Agent acp = new WorkbenchModel.Agent(
                "opencode", "OpenCode", "stdio", "acp", "opencode acp", true, true);
            WorkbenchModel.Agent http = new WorkbenchModel.Agent(
                "gateway", "Gateway", "http", "openai-chat",
                "http://127.0.0.1:8080/v1", false, true);
            pane.setAgents(List.of(acp, http));
            pane.setAgentName("OpenCode");
            pane.getScene().getRoot().applyCss();
            pane.getScene().getRoot().layout();

            assertFalse(hasLabelText(pane.lookup(".fx-agent-chip"), "ACP"),
                "ACP 字样不应直接显示在 Agent 芯片表面");

            List<PopoverItem> items = popoverOf(pane).items();
            PopoverItem acpItem = items.stream()
                .filter(item -> "OpenCode".equals(item.label().getText()))
                .findFirst().orElseThrow();
            Label acpTag = tagOf(acpItem);
            assertEquals("ACP", acpTag.getText());
            assertTrue(acpTag.isVisible() && acpTag.isManaged(),
                "ACP Agent 的浮层条目应显示 ACP 字样");
            Node titleRow = acpItem.label().getParent();
            List<Node> titleChildren =
                ((javafx.scene.Parent) titleRow).getChildrenUnmodifiable();
            assertTrue(titleChildren.indexOf(acpItem.label()) < titleChildren.indexOf(acpTag),
                "ACP 标记应紧跟在 Agent 标题后面");
            Label check = checkOf(acpItem);
            assertTrue(check.isVisible() && check.isManaged(), "当前 Agent 应显示勾选标记");
            Node content = (Node) privateField(PopoverItem.class, acpItem, "content");
            List<Node> children = ((javafx.scene.Parent) content).getChildrenUnmodifiable();
            assertEquals(children.size() - 1, children.indexOf(check),
                "勾选标记应保持在最右侧");

            PopoverItem httpItem = items.stream()
                .filter(item -> "Gateway".equals(item.label().getText()))
                .findFirst().orElseThrow();
            Label noTag = tagOf(httpItem);
            assertFalse(noTag.isVisible(), "非 ACP 条目不显示 ACP 字样");
            assertFalse(noTag.isManaged(), "非 ACP 条目的 ACP 占位应隐藏");
            pane.dispose();
        });
    }

    /** Manage agents 菜单项无前置图标，点击触发注入的回调。 */
    @Test
    void manageAgentsItemHasNoIconAndRunsCallback() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            AtomicBoolean fired = new AtomicBoolean();
            pane.setOnManageAgents(() -> fired.set(true));
            pane.setAgents(PreviewFixtures.agentPicker());
            FPopover popover = popoverOf(pane);
            List<PopoverItem> items = popover.items();
            PopoverItem manage = items.get(items.size() - 1);
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_MANAGE_AGENTS),
                manage.label().getText(), "最后一项应为 Manage agents");
            Node iconSlot = iconSlotOf(manage);
            assertFalse(iconSlot.isManaged(), "Manage agents 不应有前置图标");
            assertFalse(iconSlot.isVisible(), "Manage agents 的图标槽位应隐藏");
            manage.fire();
            assertTrue(fired.get(), "点击 Manage agents 应执行注入回调");
            pane.dispose();
        });
    }

    /** Agent unavailable：旧名不显示，发送禁用；手选新 Agent 后才恢复。 */
    @Test
    void unavailableAgentBlocksSendUntilReselected() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            WorkbenchModel.Agent agent = new WorkbenchModel.Agent(
                "opencode", "OpenCode", "stdio", "opencode", true, true);
            pane.setAgents(List.of(agent));
            pane.setAgentName("DeletedAgent");

            pane.markAgentUnavailable();
            // setAgents 不能在 unavailable 状态下自动填入第一个 Agent。
            pane.setAgents(List.of(agent));

            assertEquals("", pane.agentName());
            assertEquals(I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE),
                pane.lookup(".fx-agent-chip").getAccessibleText());
            assertEquals(I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_AGENT_UNAVAILABLE),
                pane.input().getPromptText());

            pane.input().setText("hello");
            FButton send = (FButton) pane.lookup(".fx-composer-send");
            assertTrue(send.isDisable(), "Agent unavailable 时 Send 必须禁用");

            AtomicInteger sent = new AtomicInteger();
            pane.setOnSend(payload -> sent.incrementAndGet());
            pane.input().fireEvent(enter());
            assertEquals(0, sent.get(), "Agent unavailable 时 Enter 不得发送");

            pane.setAgentName("OpenCode");
            assertFalse(send.isDisable(), "选中可用 Agent 后 Send 恢复");
            pane.input().fireEvent(enter());
            assertEquals(1, sent.get());
        });
    }

    /** 恢复只展示本地/空历史并落空闲态，预加载 Started 不得覆盖 unavailable。 */
    @Test
    void restoreUnavailableStaysIdleAndIgnoresPreloadEvents() throws Exception {
        fx(() -> {
            SessionPane pane = readyPane();
            SessionController controller = new SessionController(pane, tempDir,
                new SessionTranscriptStore(new ObjectMapper(), tempDir.resolve("sessions")));
            controller.restoreUnavailable("missing-session");

            assertFalse(controller.isBusy(), "没有本地快照时不能停在 Connecting");
            assertEquals(SessionState.IDLE, pane.state());
            assertEquals("", pane.agentName());
            assertEquals(I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE),
                pane.lookup(".fx-agent-chip").getAccessibleText());
            pane.input().setText("hello");
            assertTrue(((FButton) pane.lookup(".fx-composer-send")).isDisable());

            controller.onEvent(new com.fablecode.acp.AcpSessionService.Event.Started("Codex"));
            assertEquals("", pane.agentName());
            assertEquals(I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE),
                pane.lookup(".fx-agent-chip").getAccessibleText());
        });
    }

    /** Agent 消息身份行使用配置里的 Agent 名称；未设置时退回默认标签。 */
    @Test
    void messageHeaderUsesConfiguredAgentName() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            pane.setAgentName("CodeBuddy");
            pane.setItems(List.of(ChatMessage.agent("hello", "12:00")));
            pane.getScene().getRoot().applyCss();
            pane.getScene().getRoot().layout();

            List<String> authors = new ArrayList<>();
            for (Node node : pane.lookupAll(".f-message-who")) {
                if (node instanceof javafx.scene.control.Label label) {
                    authors.add(label.getText());
                }
            }
            assertTrue(authors.contains("CodeBuddy"), "Agent 消息身份行应显示配置名称");
            assertFalse(authors.contains(I18n.get(I18nKeys.CONVERSATION_AGENT)),
                "不应再固定显示默认 Agent 标签");

            // 配置里改了显示名：已挂出的消息身份行也要同步刷新，不能等重开会话。
            pane.setAgentName("CodeBuddy Pro");
            authors.clear();
            for (Node node : pane.lookupAll(".f-message-who")) {
                if (node instanceof javafx.scene.control.Label label) {
                    authors.add(label.getText());
                }
            }
            assertTrue(authors.contains("CodeBuddy Pro"), "改名后已渲染消息应同步更新");
            assertFalse(authors.contains("CodeBuddy"), "旧名称不应残留");

            pane.setAgentName("");
            pane.setItems(List.of(ChatMessage.agent("hello", "12:00")));
            pane.getScene().getRoot().applyCss();
            pane.getScene().getRoot().layout();
            authors.clear();
            for (Node node : pane.lookupAll(".f-message-who")) {
                if (node instanceof javafx.scene.control.Label label) {
                    authors.add(label.getText());
                }
            }
            assertTrue(authors.contains(I18n.get(I18nKeys.CONVERSATION_AGENT)),
                "未配置名称时应退回默认角色标签");
            pane.dispose();
        });
    }

    /** 取私有的 Agent 选择浮层。 */
    private static FPopover popoverOf(SessionPane pane) {
        return (FPopover) privateField(SessionPane.class, pane, "agentPopover");
    }

    /** 取菜单项的图标槽位。 */
    private static Node iconSlotOf(PopoverItem item) {
        return (Node) privateField(PopoverItem.class, item, "iconSlot");
    }

    /** 取菜单项标题后的内联标记。 */
    private static Label tagOf(PopoverItem item) {
        return (Label) privateField(PopoverItem.class, item, "tag");
    }

    /** 取菜单项的勾选标记。 */
    private static Label checkOf(PopoverItem item) {
        return (Label) privateField(PopoverItem.class, item, "check");
    }

    /** 节点子树里是否出现指定文案的 Label。 */
    private static boolean hasLabelText(Node root, String text) {
        if (root == null) {
            return false;
        }
        if (root instanceof Label label && text.equals(label.getText())) {
            return true;
        }
        if (root instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                if (hasLabelText(child, text)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 读私有字段，测试专用。 */
    private static Object privateField(Class<?> owner, Object target, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    /** 可见 = visible 且参与布局（隐藏芯片不能留占位）。 */
    private static boolean visible(Node node) {
        return node != null && node.isVisible() && node.isManaged();
    }

    /** 构造带场景的会话页（lookup 需要先完成 CSS 与布局）。 */
    private static SessionPane pane() {
        SessionPane pane = new SessionPane("Test");
        StackPane root = new StackPane(pane);
        new Scene(root, 900, 640);
        root.applyCss();
        root.layout();
        return pane;
    }

    /** 建一个已就绪、可发送的会话页。 */
    private static SessionPane readyPane() {
        SessionPane pane = new SessionPane("Test");
        new Scene(new StackPane(pane), 900, 640);
        pane.setWorkspaceReady(true);
        pane.setState(SessionState.IDLE);
        return pane;
    }

    /** 发送键（默认 Ctrl+Enter）。 */
    private static KeyEvent enter() {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, true, false, false);
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}
