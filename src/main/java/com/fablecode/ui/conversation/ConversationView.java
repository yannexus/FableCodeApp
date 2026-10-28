package com.fablecode.ui.conversation;

import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * 消息流滚动区（原型 {@code .chat-scroll} + {@code .thread}）。
 *
 * <p>结构：{@link JScrollPane} 的视口里放一个只跟踪视口宽度的 {@link ThreadPanel}，
 * 它内部再用框架 {@link FCenterColumn} 把消息列限制在 840 并居中（窄窗留白降到 16）。
 * 这样横向永不出现滚动条，纵向由外层滚动——与原型 {@code overflow:auto} 的行为一致。</p>
 *
 * <p>自动跟底：默认在收到新内容时滚到末尾；用户主动上滚后暂停跟随，滚回底部自动恢复。
 * 流式更新不抢选区、不抢焦点（{@code UI_DESIGN.md} §6.2），因此追加内容只在
 * 「需要跟底」时才调整滚动位置。</p>
 */
public final class ConversationView extends JPanel {

    /** 判定「已在底部」的容差（滚动条像素误差）。 */
    private static final int BOTTOM_TOLERANCE = 24;

    /** 消息列容器。 */
    private final transient FStack thread;

    /** 滚动面板。 */
    private final transient JScrollPane scroll;

    /** 滚动视图（负责宽度跟踪与内容高度）。 */
    private final transient ThreadPanel threadPanel;

    /** 是否自动跟随末尾。 */
    private transient boolean followTail = true;

    /** 是否正在由本类调整滚动位置（避免把程序滚动误判为用户上滚）。 */
    private transient boolean adjustingScroll;

    /** 上一次观察到的滚动条值，用来区分「用户滚动」与「内容变高」。 */
    private transient int lastScrollValue = -1;

    /** 条目模型镜像（与 {@link #thread} 的子组件一一对应，用于按身份查找与就地替换）。 */
    private transient List<ConversationItem> items = new ArrayList<>();

    /** Agent 名称（审批块副标题「{0} wants to run…」用，来自配置，不翻译）。 */
    private transient String agentName = "";

    /** 审批决策回调（供应用层把结果回传给协议层）。 */
    private transient BiConsumer<ApprovalRequest, ApprovalResult> approvalListener;

    /** 错误块动作回调（供应用层重连/重试/打开日志）。 */
    private transient BiConsumer<ErrorNotice, ErrorAction> errorActionListener;

    /** 条目集合变化回调（待处理审批出现/消失时，会话头的入口要跟着显隐）。 */
    private transient Runnable changeListener;

    /**
     * 创建消息流视图。
     */
    public ConversationView() {
        super(new com.fable.layout.FStackLayout(FStackDirection.VERTICAL, 0));
        setOpaque(true);
        setBackground(FableCodeTokens.canvas());

        thread = new FStack(FStackDirection.VERTICAL, WorkbenchMetrics.MESSAGE_GAP);
        thread.setOpaque(false);
        thread.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.THREAD_PADDING_TOP, 0,
                WorkbenchMetrics.THREAD_PADDING_BOTTOM, 0));

        threadPanel = new ThreadPanel(thread);
        scroll = new JScrollPane(threadPanel, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT * 2);
        scroll.getVerticalScrollBar().addAdjustmentListener(this::onScrolled);
        // 内容长高后（布局完成、消息追加、窗口变窄导致重新换行）若仍在跟底，就重新贴底。
        // 监听的是「内容尺寸变化」而不是视图位置，所以不会与滚动本身形成回环。
        java.awt.event.ComponentAdapter followListener = new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent event) {
                // 尺寸变化发生在布局过程中，此时直接改视口位置会被同一趟布局覆盖；
                // 因此延后到本轮布局结束后再贴底（EDT 上排队执行，不产生额外线程）。
                if (followTail) {
                    SwingUtilities.invokeLater(() -> {
                        if (followTail) {
                            pinToBottom();
                        }
                    });
                }
            }
        };
        threadPanel.addComponentListener(followListener);
        // 消息栈自身的高度也会在「宽度确定后重新换行」时变化，必须一起监听，
        // 否则首屏只贴到「按默认宽度试排」的高度上，看起来像没滚到底。
        thread.addComponentListener(followListener);

        add(scroll);
        com.fable.layout.FStackLayout.applyGrow(scroll, true);
    }

    /**
     * 清空所有条目。
     */
    public void clear() {
        thread.removeAll();
        followTail = true;
        thread.revalidate();
        thread.repaint();
    }

    /**
     * 整体替换条目列表（用于切换会话或刷新）。
     *
     * @param items 条目列表
     */
    public void setItems(List<ConversationItem> newItems) {
        thread.removeAll();
        items = new ArrayList<>(newItems == null ? List.of() : newItems);
        for (ConversationItem item : items) {
            thread.add(createView(item));
        }
        thread.revalidate();
        // 有待处理审批时，直接把那条带到眼前：切会话本来就该让人看到「现在要你决定什么」，
        // 跟随末尾反而会把审批块留在可视区之外（它常常比视口还高）。
        int pending = pendingApprovalIndex();
        if (pending >= 0) {
            scrollToItem(pending);
        } else {
            scrollToBottom();
        }
        repaint();
        notifyItemsChanged();
    }

    /**
     * 设置 Agent 名称（影响之后创建的审批块副标题；已渲染的块不回溯改写）。
     *
     * @param name Agent 名称
     */
    public void setAgentName(String name) {
        this.agentName = name == null ? "" : name;
    }

    /**
     * 注册条目集合变化回调（条目增删、就地替换后触发）。
     *
     * @param listener 回调
     */
    public void onItemsChanged(Runnable listener) {
        this.changeListener = listener;
    }

    /**
     * 注册审批决策回调：块被换成结果行的同时通知外部（应用层负责回传协议）。
     *
     * @param listener 回调（参数为原请求与结果）
     */
    public void onApprovalDecided(BiConsumer<ApprovalRequest, ApprovalResult> listener) {
        this.approvalListener = listener;
    }

    /**
     * 注册错误块动作回调：视图只负责把「点了哪个动作」告诉应用层，
     * 是否真的重连/重试由应用层决定（{@code UI_DESIGN.md} §10、§12）。
     *
     * @param listener 回调（参数为错误模型与被点击的动作）
     */
    public void onErrorAction(BiConsumer<ErrorNotice, ErrorAction> listener) {
        this.errorActionListener = listener;
    }

    /**
     * 第一条待处理审批的下标。
     *
     * @return 下标；-1 表示没有待处理请求
     */
    public int pendingApprovalIndex() {
        for (int index = 0; index < items.size(); index++) {
            if (items.get(index) instanceof ApprovalRequest) {
                return index;
            }
        }
        return -1;
    }

    /**
     * 把指定条目滚到可见（会话头「Review request」用）。
     *
     * @param index 下标
     */
    public void scrollToItem(int index) {
        if (index < 0 || index >= thread.getComponentCount()) {
            return;
        }
        JComponent target = (JComponent) thread.getComponent(index);
        SwingUtilities.invokeLater(() -> target.scrollRectToVisible(
                new Rectangle(0, 0, target.getWidth(), target.getHeight())));
    }

    /**
     * 追加一条条目。
     *
     * @param item 条目
     */
    public void append(ConversationItem item) {
        items.add(item);
        thread.add(createView(item));
        thread.revalidate();
        if (item instanceof ApprovalRequest && followTail) {
            // 审批块常常比可视区还高，贴底只会露出操作按钮、看不到请求内容；
            // 用户本来就停在底部（没有主动上滚）时，改为把这条的顶部带进视野。
            scrollToItem(items.size() - 1);
        } else {
            scrollToBottomIfFollowing();
        }
        notifyItemsChanged();
    }

    /**
     * 替换指定下标的条目（流式增量场景：正文变化后重新渲染该条）。
     *
     * @param index 下标
     * @param item  新条目
     */
    public void replace(int index, ConversationItem item) {
        if (index < 0 || index >= thread.getComponentCount()) {
            return;
        }
        thread.remove(index);
        items.set(index, item);
        thread.add(createView(item), index);
        thread.revalidate();
        scrollToBottomIfFollowing();
        notifyItemsChanged();
    }

    /**
     * 最后一条条目（错误去重、追加前的同类判断用）。
     *
     * @return 最后一条；空列表返回 null
     */
    public ConversationItem lastItem() {
        return items.isEmpty() ? null : items.get(items.size() - 1);
    }

    /**
     * 取当前条目数量（测试与调试用）。
     *
     * @return 数量
     */
    public int itemCount() {
        return thread.getComponentCount();
    }

    /**
     * 判断是否处于自动跟底状态。
     *
     * @return true 表示跟随末尾
     */
    public boolean isFollowingTail() {
        return followTail;
    }

    /**
     * 请求把视图滚到末尾（切换会话、追加用户消息时使用）。
     */
    public void scrollToBottom() {
        followTail = true;
        SwingUtilities.invokeLater(this::pinToBottom);
    }

    /**
     * 把条目模型映射成视图组件。
     *
     * @param item 条目
     * @return 视图组件
     */
    private JComponent createView(ConversationItem item) {
        return switch (item) {
            case ChatMessage message -> new MessageBlock(message);
            case SystemNote note -> new SystemNoteRow(note);
            case ApprovalRequest request -> createApprovalView(request);
            case ApprovalResult result -> new ApprovalResultRow(result);
            case ErrorNotice notice -> createErrorView(notice);
        };
    }

    /**
     * 创建错误提示块并接上动作回调。
     *
     * @param notice 提示模型
     * @return 错误块
     */
    private JComponent createErrorView(ErrorNotice notice) {
        ErrorNoticeBlock block = new ErrorNoticeBlock(notice);
        block.onAction(action -> {
            if (errorActionListener != null) {
                errorActionListener.accept(notice, action);
            }
        });
        return block;
    }

    /**
     * 创建行内审批块并接上决策回调。
     *
     * @param request 请求模型
     * @return 审批块
     */
    private JComponent createApprovalView(ApprovalRequest request) {
        InlineApprovalBlock block = new InlineApprovalBlock(request, agentName);
        block.onDecision(option -> decide(request, option));
        block.onCancel(() -> finishApproval(request,
                ApprovalResult.of(request.toolName(), request.target(),
                        ApprovalDecision.CANCELLED)));
        return block;
    }

    /**
     * 把协议选项映射成结果：语义未知的自定义选项保留原文，不硬塞进 allow/reject。
     *
     * @param request 请求
     * @param option  被点击的选项
     */
    private void decide(ApprovalRequest request, ApprovalOption option) {
        ApprovalResult result = switch (option.kind()) {
            case ALLOW_ONCE -> ApprovalResult.of(request.toolName(), request.target(),
                    ApprovalDecision.ALLOWED_ONCE);
            case ALLOW_ALWAYS -> ApprovalResult.of(request.toolName(), request.target(),
                    ApprovalDecision.ALWAYS_ALLOWED);
            case REJECT -> ApprovalResult.of(request.toolName(), request.target(),
                    ApprovalDecision.REJECTED);
            case OTHER -> ApprovalResult.custom(request.toolName(), request.target(),
                    option.label());
        };
        finishApproval(request, result);
    }

    /**
     * 就地把审批块换成结果行并通知外部。
     *
     * <p>同一个请求最多应答一次：块被替换后它已不在条目列表里，重复调用会直接返回。</p>
     *
     * @param request 原请求
     * @param result  结果
     */
    private void finishApproval(ApprovalRequest request, ApprovalResult result) {
        int index = indexOfIdentity(request);
        if (index < 0) {
            return;
        }
        replace(index, result);
        if (approvalListener != null) {
            approvalListener.accept(request, result);
        }
    }

    /**
     * 通知条目集合变化。
     */
    private void notifyItemsChanged() {
        if (changeListener != null) {
            changeListener.run();
        }
    }

    /**
     * 按对象身份查找条目下标（record 的 equals 按值比较，重复请求会撞车，必须用 {@code ==}）。
     *
     * @param item 条目
     * @return 下标；-1 表示不在列表里
     */
    private int indexOfIdentity(ConversationItem item) {
        for (int index = 0; index < items.size(); index++) {
            if (items.get(index) == item) {
                return index;
            }
        }
        return -1;
    }

    /**
     * 跟随末尾（仅在用户没有主动上滚时）。
     */
    private void scrollToBottomIfFollowing() {
        if (!followTail) {
            return;
        }
        SwingUtilities.invokeLater(this::pinToBottom);
    }

    /**
     * 立即把视口贴到底部（幂等；不改变 {@code followTail}）。
     *
     * <p>滚动期间置位 {@code adjustingScroll}，避免把程序滚动误判成「用户上滚」而停掉跟随。</p>
     */
    private void pinToBottom() {
        JViewport viewport = scroll.getViewport();
        int maxY = Math.max(0, threadPanel.getHeight() - viewport.getExtentSize().height);
        adjustingScroll = true;
        try {
            viewport.setViewPosition(new java.awt.Point(0, maxY));
        } finally {
            adjustingScroll = false;
        }
    }

    /**
     * 滚动条变化：只有「值真的变了」才算用户滚动。
     *
     * <p>内容变高时 Swing 也会派发调整事件（{@code maximum} 变了、{@code value} 没变），
     * 若把它当成「用户上滚」，自动跟底会在第一次追加内容后就被永久关掉。</p>
     *
     * @param event 调整事件
     */
    private void onScrolled(java.awt.event.AdjustmentEvent event) {
        int value = event.getValue();
        boolean valueChanged = value != lastScrollValue;
        lastScrollValue = value;
        if (adjustingScroll || !valueChanged) {
            return;
        }
        JViewport viewport = scroll.getViewport();
        Rectangle view = viewport.getViewRect();
        int distanceToBottom = threadPanel.getHeight() - (view.y + view.height);
        followTail = distanceToBottom <= BOTTOM_TOLERANCE;
    }

    /**
     * 滚动视图：宽度跟随视口，高度取内容首选高度。
     *
     * <p>只实现「跟踪宽度」而不跟踪高度，纵向滚动才成立；横向滚动条已在构造期关闭，
     * 因此内容永远不会比窗口宽。</p>
     */
    private static final class ThreadPanel extends JPanel implements Scrollable {

        /** 消息栈。 */
        private final transient FStack content;

        /**
         * 创建滚动视图。
         *
         * @param content 消息栈
         */
        private ThreadPanel(FStack content) {
            super(null);
            this.content = content;
            setLayout(new com.fable.layout.FStackLayout(FStackDirection.VERTICAL, 0));
            setOpaque(false);
            add(content);
        }

        @Override
        public Dimension getPreferredSize() {
            // 宽度由外层限宽列（CenterPanel 的 FCenterColumn）决定，这里只需给出高度。
            return new Dimension(content.getPreferredSize().width, content.getPreferredSize().height);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return orientation == SwingConstants.VERTICAL ? WorkbenchMetrics.ROW_HEIGHT * 2 : 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation,
                                               int direction) {
            return orientation == SwingConstants.VERTICAL
                    ? Math.max(WorkbenchMetrics.ROW_HEIGHT, visibleRect.height - 24) : 16;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
