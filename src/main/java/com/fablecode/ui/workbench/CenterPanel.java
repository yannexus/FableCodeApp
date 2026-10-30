package com.fablecode.ui.workbench;

import com.fable.components.FEmpty;
import com.fable.layout.FCenterColumn;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ComposerPanel;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ConversationState;
import com.fablecode.ui.conversation.ConversationView;
import com.fablecode.ui.diagnostics.DrawerPanel;
import com.fablecode.ui.fixture.WorkbenchFixtures;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.util.List;
import java.util.function.Consumer;

/**
 * 中央工作区：会话头 → 消息流 → 输入器（原型 {@code .center} 的三段结构）。
 *
 * <p>结构对齐 {@code UI_DESIGN.md} §16.3：会话头（标题 + 元信息）固定，消息流吸收剩余
 * 高度并自行滚动，输入器固定在底部。消息列与输入器都走 {@link FCenterColumn}（最大 840、
 * 宽屏留白 24、窄屏 16），保证两处左右边界严格对齐。</p>
 *
 * <p>空会话时消息流位置显示 {@link FEmpty} 空态；一旦有消息就换成消息栈。切换由
 * {@link #setItems} 自动判断，不需要调用方关心。</p>
 */
public final class CenterPanel extends FStack {

    /** 输入器外壳的上下留白（原型 8 / 16）。 */
    private static final int COMPOSER_PADDING_TOP = 8;

    /** 输入器外壳的下留白。 */
    private static final int COMPOSER_PADDING_BOTTOM = 16;

    /** 空态图标尺寸。 */
    private static final int EMPTY_ICON_SIZE = 28;

    /** 会话头左右留白。 */
    private static final int HEAD_PADDING = WorkbenchMetrics.CENTER_PADDING;

    /** 会话头标题与元信息间距。 */
    private static final int HEAD_TITLE_GAP = 3;

    /** 元信息元素间距。 */
    private static final int META_GAP = 8;

    /** 会话标题。 */
    private final JLabel titleLabel = new JLabel();

    /** 会话状态点。 */
    private final StatusDot stateDot = new StatusDot(FableCodeTokens.warning());

    /** Agent 名称标签。 */
    private final JLabel agentLabel = new JLabel();

    /** 会话状态标签。 */
    private final JLabel stateLabel = new JLabel();

    /** 消息流视图。 */
    private final transient ConversationView conversation = new ConversationView();

    /** 会话头的「Review request」入口（有待处理审批时才出现）。 */
    private final transient ApprovalJumpButton reviewRequest = new ApprovalJumpButton();

    /** 空会话态（构造期创建：描述文案要带 Agent 名称）。 */
    private final transient FEmpty emptyState;

    /** 消息流外层容器（用于在空态与消息栈之间切换）。 */
    private final transient FCenterColumn threadColumn;

    /** 输入器。 */
    private final transient ComposerPanel composer = new ComposerPanel();

    /** 底部辅助抽屉（默认收起）。 */
    private final transient DrawerPanel drawer = new DrawerPanel();

    /** 状态变化监听（标题栏 / 状态栏同步用）。 */
    private transient java.util.function.Consumer<ConversationState> stateListener;

    /** 当前会话状态（单点持有，供标题栏/状态栏/设置页返回时读取）。 */
    private ConversationState state = ConversationState.NO_SESSION;

    /**
     * 创建中央工作区。
     */
    public CenterPanel() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(true);
        setBackground(FableCodeTokens.canvas());

        titleLabel.setText(WorkbenchFixtures.SESSION_TITLE);
        agentLabel.setText(WorkbenchFixtures.AGENT_NAME);
        composer.setAgentName(WorkbenchFixtures.AGENT_NAME);
        composer.setAgents(WorkbenchFixtures.AGENTS, WorkbenchFixtures.ACTIVE_AGENT_ID);
        composer.setPermissionModes(toPermissionItems(), WorkbenchFixtures.ACTIVE_PERMISSION_MODE);
        emptyState = createEmptyState();

        add(createSessionHead());
        conversation.onItemsChanged(this::syncReviewRequest);
        syncReviewRequest();

        threadColumn = new FCenterColumn(WorkbenchMetrics.MESSAGE_COLUMN_WIDTH);
        threadColumn.setPadding(WorkbenchMetrics.CENTER_PADDING, 16, 720);
        // 有消息时整列交给可滚动消息栈；空态时列内只放居中空态。
        threadColumn.setContent(emptyState);
        add(threadColumn);
        setGrow(threadColumn, true);

        add(createComposerWrap());
        add(drawer);

        // 骨架阶段没有可用 ACP 会话：状态停在 NO_SESSION，发送禁用，草稿可写。
        setState(ConversationState.NO_SESSION);
    }

    /**
     * 取消息流视图（供应用层追加/替换条目）。
     *
     * @return 消息流
     */
    public ConversationView conversation() {
        return conversation;
    }

    /**
     * 取输入器（供应用层接线发送/停止）。
     *
     * @return 输入器
     */
    public ComposerPanel composer() {
        return composer;
    }

    /**
     * 取底部辅助抽屉（Activity / Output / Logs）。
     *
     * @return 抽屉
     */
    public DrawerPanel drawer() {
        return drawer;
    }

    /**
     * 注册抽屉开合回调（状态栏按钮同步用）。
     *
     * @param listener 回调
     */
    public void onDrawerChanged(Runnable listener) {
        drawer.onVisibilityChanged(listener);
    }

    /**
     * 注册审批决策回调（应用层据此回传协议；UI 只负责把块换成结果行）。
     *
     * @param listener 回调
     */
    public void onApprovalDecided(java.util.function.BiConsumer<
            com.fablecode.ui.conversation.ApprovalRequest,
            com.fablecode.ui.conversation.ApprovalResult> listener) {
        conversation.onApprovalDecided(listener);
    }

    /**
     * 同步「Review request」入口的显隐。
     *
     * <p>入口必须跟着待处理审批一起出现/消失：留着它指向一条已经被处理掉的请求，
     * 比没有入口更糟。</p>
     */
    private void syncReviewRequest() {
        boolean hasPending = conversation.pendingApprovalIndex() >= 0;
        if (reviewRequest.isVisible() != hasPending) {
            reviewRequest.setVisible(hasPending);
            revalidate();
            repaint();
        }
    }

    /**
     * 注册错误块动作回调（应用层据此重连/重试/打开日志）。
     *
     * @param listener 回调（参数为错误模型与被点击的动作）
     */
    public void onErrorAction(java.util.function.BiConsumer<
            com.fablecode.ui.conversation.ErrorNotice,
            com.fablecode.ui.conversation.ErrorAction> listener) {
        conversation.onErrorAction(listener);
    }

    /**
     * 追加一条错误/降级提示，并跳过与上一条完全相同的重复项。
     *
     * <p>同一个故障在短时间内可能被触发多次（重连失败、连续两个请求失败）；重复堆叠
     * 只会把对话推出视野，而错误又不能自动消失（{@code UI_DESIGN.md} §10）。</p>
     *
     * @param notice 提示模型
     */
    public void appendError(com.fablecode.ui.conversation.ErrorNotice notice) {
        if (notice == null) {
            return;
        }
        if (conversation.lastItem() instanceof com.fablecode.ui.conversation.ErrorNotice last
                && last.sameAs(notice)) {
            return;
        }
        append(notice);
    }

    /**
     * 设置会话标题。
     *
     * @param title 标题文本（来自会话数据，不翻译）
     */
    public void setSessionTitle(String title) {
        titleLabel.setText(title == null ? "" : title);
        titleLabel.setToolTipText(title);
    }

    /**
     * 设置 Agent 名称（来自配置，不翻译）。
     *
     * @param name Agent 名称
     */
    public void setAgentName(String name) {
        agentLabel.setText(name == null ? "" : name);
        // 空态描述与输入器占位都带 Agent 名称（原型 "Ask OpenCode to ..." / "Message OpenCode…"）。
        emptyState.setDescription(I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, agentLabel.getText()));
        composer.setAgentName(agentLabel.getText());
        conversation.setAgentName(agentLabel.getText());
    }

    /**
     * 设置会话状态：同步圆点颜色、状态文案与输入器形态。
     *
     * @param newState 状态
     */
    public void setState(ConversationState newState) {
        this.state = newState;
        stateLabel.setText(I18n.get(newState.labelKey()));
        stateDot.setColor(dotColorOf(newState));
        composer.setState(newState);
        if (stateListener != null) {
            stateListener.accept(newState);
        }
    }

    /**
     * 取当前会话状态。
     *
     * @return 状态
     */
    public ConversationState state() {
        return state;
    }

    /**
     * 注册状态变化监听（供标题栏/状态栏保持同一份状态，避免上下自相矛盾）。
     *
     * @param listener 状态回调
     */
    public void onStateChanged(java.util.function.Consumer<ConversationState> listener) {
        this.stateListener = listener;
    }

    /**
     * 取当前会话标题（供标题栏同步）。
     *
     * @return 标题
     */
    public String sessionTitle() {
        return titleLabel.getText();
    }

    /**
     * 取 Agent 名称（供标题栏同步）。
     *
     * @return Agent 名称
     */
    public String agentName() {
        return agentLabel.getText();
    }

    /**
     * 整体替换消息列表；空列表回到空态。
     *
     * @param items 条目列表
     */
    public void setItems(List<ConversationItem> items) {
        boolean empty = items == null || items.isEmpty();
        threadColumn.setContent(empty ? emptyState : conversation);
        if (!empty) {
            conversation.setItems(items);
        }
        revalidate();
        repaint();
    }

    /**
     * 追加一条条目（自动从空态切到消息栈）。
     *
     * @param item 条目
     */
    public void append(ConversationItem item) {
        if (threadColumn.getContent() != conversation) {
            threadColumn.setContent(conversation);
        }
        conversation.append(item);
        revalidate();
    }

    /**
     * 注册发送监听器（转交输入器）。
     *
     * @param listener 发送回调
     */
    public void onSend(Consumer<String> listener) {
        composer.addSendListener(listener);
    }

    /**
     * 注册停止监听器（转交输入器）。
     *
     * @param listener 停止回调
     */
    public void onStop(Runnable listener) {
        composer.addStopListener(listener);
    }

    /**
     * 创建会话头：标题 18px + 元信息行（状态点、Agent、状态、Details）。
     *
     * @return 会话头
     */
    private JPanel createSessionHead() {
        FStack head = new FStack(FStackDirection.VERTICAL, HEAD_TITLE_GAP);
        head.setOpaque(false);
        head.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(14, HEAD_PADDING, 12, HEAD_PADDING)));

        titleLabel.setFont(FableCodeTokens.fontTitle());
        titleLabel.setForeground(FableCodeTokens.text());
        head.add(titleLabel);

        FStack meta = new FStack(FStackDirection.HORIZONTAL, META_GAP);
        meta.setOpaque(false);
        meta.add(stateDot, FStackAlignment.CENTER);

        agentLabel.setFont(FableCodeTokens.fontMeta());
        agentLabel.setForeground(FableCodeTokens.textSecondary());
        meta.add(agentLabel, FStackAlignment.CENTER);

        meta.add(metaLabel("\u00b7", FableCodeTokens.borderStrong()), FStackAlignment.CENTER);

        stateLabel.setFont(FableCodeTokens.fontMeta());
        stateLabel.setForeground(FableCodeTokens.textMuted());
        meta.add(stateLabel, FStackAlignment.CENTER);

        meta.add(metaLabel("\u00b7", FableCodeTokens.borderStrong()), FStackAlignment.CENTER);
        meta.add(new GhostButton(IconName.MORE, I18n.get(I18nKeys.UI_SESSION_DETAILS)),
                FStackAlignment.CENTER);
        reviewRequest.addActionListener(event -> {
            int index = conversation.pendingApprovalIndex();
            if (index >= 0) {
                conversation.scrollToItem(index);
            }
        });
        meta.add(reviewRequest, FStackAlignment.CENTER);
        head.add(meta);
        return head;
    }

    /**
     * 创建空会话态：图标 + 短标题 + 一句说明 + 唯一的示例行动（原型 {@code .empty}）。
     *
     * <p>示例行动只把话题写进输入框并聚焦（用户还能改），不直接发送——不能用「看起来能发」
     * 的假动作冒充能力（§12）。</p>
     *
     * @return 空态面板
     */
    private FEmpty createEmptyState() {
        FEmpty empty = new FEmpty(I18n.get(I18nKeys.UI_CHAT_EMPTY_BODY, agentLabel.getText()));
        empty.setTitle(I18n.get(I18nKeys.UI_CHAT_EMPTY_TITLE));
        empty.setIcon(FableCodeIcons.of(IconName.MESSAGE, EMPTY_ICON_SIZE, FableCodeTokens.textMuted()));
        empty.setIllustrationVisible(false);
        // 设计稿空态描述 13px（框架默认 14px）。
        empty.setDescriptionFontSize(13);
        // FableUI 0.1.1 复查修复了操作区与多行描述重叠的问题，示例行动可以按原型补回。
        empty.setExtra(createEmptyAction());
        return empty;
    }

    /**
     * 创建空态的示例行动按钮（原型 {@code .e-action}，高 32、13px）。
     *
     * @return 行动按钮
     */
    private JComponent createEmptyAction() {
        String text = I18n.get(I18nKeys.UI_CHAT_EMPTY_ACTION);
        javax.swing.JButton action = new javax.swing.JButton(text);
        com.fable.components.FButtonUI.setMetrics(action,
                new com.fable.config.FControlMetrics(32, 12, 13, WorkbenchMetrics.RADIUS, 0));
        action.getAccessibleContext().setAccessibleName(text);
        action.addActionListener(event -> {
            composer.setDraft(text);
            composer.focusInput();
        });
        return action;
    }

    /**
     * 创建输入器外壳：上下留白 + 限宽列（与消息列同宽）。
     *
     * @return 输入器外壳
     */
    private JComponent createComposerWrap() {
        FStack wrap = new FStack(FStackDirection.VERTICAL, 0);
        wrap.setOpaque(false);
        wrap.setBorder(BorderFactory.createEmptyBorder(COMPOSER_PADDING_TOP, 0,
                COMPOSER_PADDING_BOTTOM, 0));
        FCenterColumn column = new FCenterColumn(WorkbenchMetrics.MESSAGE_COLUMN_WIDTH);
        column.setPadding(WorkbenchMetrics.CENTER_PADDING, 16, 720);
        column.setContent(composer);
        wrap.add(column);
        return wrap;
    }

    /**
     * 状态点颜色：运行/等待用警告色、就绪用成功色、失败用危险色、无会话用次要色。
     *
     * @param state 状态
     * @return 颜色
     */
    private static Color dotColorOf(ConversationState state) {
        return switch (state) {
            case NO_SESSION -> FableCodeTokens.borderStrong();
            case READY -> FableCodeTokens.success();
            case RUNNING, WAITING_APPROVAL, CANCELLING -> FableCodeTokens.warning();
            case FAILED -> FableCodeTokens.danger();
        };
    }

    /**
     * 创建元信息标签。
     *
     * @param text  文本
     * @param color 颜色
     * @return 标签
     */
    private static JLabel metaLabel(String text, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(FableCodeTokens.fontMeta());
        label.setForeground(color);
        return label;
    }

    /**
     * 把 fixture 的权限档位定义转成弹层条目。
     *
     * <p>标题与说明在这里就翻译好：{@code ChipMenu} 只负责画，不做 i18n 查找，
     * 也不缓存 key —— 避免「语言切换后弹层还是旧文案」这类问题。</p>
     *
     * @return 弹层条目
     */
    private static java.util.List<com.fablecode.ui.component.ChipMenu.Item> toPermissionItems() {
        java.util.List<com.fablecode.ui.component.ChipMenu.Item> items = new java.util.ArrayList<>();
        for (WorkbenchFixtures.PermissionModeEntry mode : WorkbenchFixtures.PERMISSION_MODES) {
            items.add(new com.fablecode.ui.component.ChipMenu.Item(
                    mode.id(),
                    com.fablecode.i18n.I18n.get(mode.titleKey()),
                    com.fablecode.i18n.I18n.get(mode.descriptionKey()),
                    mode.icon(),
                    mode.danger()));
        }
        return items;
    }
}
