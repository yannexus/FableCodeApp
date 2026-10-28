package com.fablecode.ui.conversation;

import com.fable.components.FButtonUI;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fable.layout.FStackLayout;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.ui.component.IconHolder;
import com.fablecode.ui.component.TextFit;
import com.fablecode.ui.conversation.markdown.MarkdownParser;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.GhostButton;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.ToolTipManager;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * 行内权限审批块（原型 {@code .approval}，{@code UI_DESIGN.md} §7）。
 *
 * <p>它不是模态窗口：作为 {@link ConversationItem} 插在触发它的工具活动之后，与消息列同宽，
 * 不覆盖会话、<b>不抢焦点</b>、不改动滚动位置。结构三段——头部（标题 + 风险说明 + 待处理计数）、
 * 可滚动的详情区（Tool / Target / Request / 说明）、固定操作行。</p>
 *
 * <p><b>操作行只渲染协议给出的选项</b>：允许/拒绝按钮由 {@link ApprovalRequest#options()}
 * 决定，应用不自行发明 ID；没有选项时只留「取消」，不虚构批准。应答时回传
 * {@link ApprovalOption#optionId()} 原文（§7.2）。</p>
 *
 * <p>按钮按「视觉顺序 = Tab 顺序」添加：先是 Cancel，再按危险度递增排列协议选项
 * （Reject → 自定义 → Always allow → Allow once），因此 Tab 先经过取消/拒绝，最后才到主按钮。
 * 本类全程不调用 {@code requestFocus}，Enter 只作用于已聚焦的按钮。</p>
 */
public final class InlineApprovalBlock extends JPanel {

    /** 图标底座底色的不透明度（原型 rgba(217,169,78,.12)）。 */
    private static final int ICON_BOX_ALPHA = 31;

    /** 说明条边框的不透明度（原型 rgba(217,169,78,.28)）。 */
    private static final int NOTE_BORDER_ALPHA = 71;

    /** 说明条底色的不透明度（原型 rgba(217,169,78,.06)）。 */
    private static final int NOTE_FILL_ALPHA = 15;

    /** 复制按钮尺寸（原型 .mini 高 24）。 */
    private static final int MINI_BUTTON_SIZE = 24;

    /** 复制按钮图标尺寸。 */
    private static final int MINI_ICON_SIZE = 13;

    /** 待处理胶囊圆角（高 20 的胶囊）。 */
    private static final int CHIP_RADIUS = 10;

    /** 复制反馈停留时间。 */
    private static final int COPY_FEEDBACK_MS = 1600;

    /** 选项的视觉排序权重：越小越靠左（Tab 越早到）。 */
    private static final Comparator<ApprovalOption> OPTION_ORDER = Comparator.comparingInt(option ->
            switch (option.kind()) {
                case REJECT -> 0;
                case OTHER -> 1;
                case ALLOW_ALWAYS -> 2;
                case ALLOW_ONCE -> 3;
            });

    /** 请求模型。 */
    private final transient ApprovalRequest request;

    /** Agent 名称（副标题用，来自配置，不翻译）。 */
    private final transient String agentName;

    /** 决策回调（参数保留协议 optionId）。 */
    private transient Consumer<ApprovalOption> decisionListener;

    /** 取消回调。 */
    private transient Runnable cancelListener;

    /** 操作行按钮（顺序即添加顺序，供测试核对）。 */
    private final transient List<JButton> actionButtons = new ArrayList<>();

    /**
     * 创建审批块。
     *
     * @param request   请求模型
     * @param agentName Agent 名称（用于「{0} wants to run…」），可为空
     */
    public InlineApprovalBlock(ApprovalRequest request, String agentName) {
        this.request = request;
        this.agentName = agentName == null ? "" : agentName;
        // 背景自绘（左侧 3px 强调竖条 + 右侧圆角），所以本身透明、由 paintComponent 铺底。
        setLayout(new FStackLayout(FStackDirection.VERTICAL, 0));
        setOpaque(false);

        add(createHead());
        add(createBody());
        add(createFoot());
    }

    /**
     * 取请求模型。
     *
     * @return 请求模型
     */
    public ApprovalRequest request() {
        return request;
    }

    /**
     * 注册决策回调。
     *
     * @param listener 回调（参数为协议选项，含 optionId 原文）
     */
    public void onDecision(Consumer<ApprovalOption> listener) {
        this.decisionListener = listener;
    }

    /**
     * 注册取消回调（整条请求取消，语义上不等于 Reject）。
     *
     * @param listener 回调
     */
    public void onCancel(Runnable listener) {
        this.cancelListener = listener;
    }

    /**
     * 操作行按钮（顺序即 Tab 顺序）。
     *
     * @return 按钮列表副本
     */
    List<JButton> actionButtons() {
        return List.copyOf(actionButtons);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            int width = getWidth();
            int height = getHeight();
            int diameter = WorkbenchMetrics.RADIUS * 2;
            // 圆角只出现在右侧：左侧被强调竖条压成直角（原型 border-radius: 0 6 6 0）。
            Area surface = new Area(new RoundRectangle2D.Float(0, 0, width, height, diameter,
                    diameter));
            surface.add(new Area(new Rectangle2D.Float(0, 0, WorkbenchMetrics.RADIUS, height)));
            copy.setColor(FableCodeTokens.surface());
            copy.fill(surface);

            // 操作行的深色底由本类绘制而非操作行自己铺：只有这样它才会跟着右下圆角收口，
            // 否则一张不透明的矩形会在圆角处露出一块直角。
            if (getComponentCount() > 2) {
                java.awt.Component foot = getComponent(2);
                if (foot.getHeight() > 0) {
                    copy.clip(surface);
                    copy.setColor(FableCodeTokens.sunken());
                    copy.fillRect(0, foot.getY(), width, foot.getHeight());
                    copy.setColor(FableCodeTokens.border());
                    copy.fillRect(0, foot.getY(), width, 1);
                    copy.setClip(null);
                }
            }

            copy.setColor(FableCodeTokens.warning());
            copy.fillRect(0, 0, WorkbenchMetrics.APPROVAL_ACCENT_WIDTH, height);
        } finally {
            copy.dispose();
        }
    }

    /**
     * 头部：图标 + 标题/副标题 + 待处理计数。
     *
     * @return 头部
     */
    private JComponent createHead() {
        FStack head = new FStack(FStackDirection.HORIZONTAL, WorkbenchMetrics.APPROVAL_HEAD_GAP);
        head.setOpaque(false);
        head.setBorder(BorderFactory.createEmptyBorder(
                WorkbenchMetrics.APPROVAL_HEAD_PADDING_TOP,
                WorkbenchMetrics.APPROVAL_HEAD_PADDING_X + WorkbenchMetrics.APPROVAL_ACCENT_WIDTH,
                WorkbenchMetrics.APPROVAL_HEAD_PADDING_BOTTOM,
                WorkbenchMetrics.APPROVAL_HEAD_PADDING_X));

        head.add(new IconBadge(), FStackAlignment.START);

        FStack text = new FStack(FStackDirection.VERTICAL, 2);
        text.setOpaque(false);
        JLabel title = new JLabel(I18n.get(I18nKeys.UI_APPROVAL_TITLE));
        title.setFont(FableCodeTokens.fontBody());
        title.setForeground(FableCodeTokens.text());
        text.add(title);

        JLabel subtitle = new JLabel(I18n.get(I18nKeys.UI_APPROVAL_SUBTITLE,
                agentName.isBlank() ? I18n.get(I18nKeys.UI_APPROVAL_AGENT_FALLBACK) : agentName));
        subtitle.setFont(FableCodeTokens.fontMeta());
        subtitle.setForeground(FableCodeTokens.textMuted());
        text.add(subtitle);
        head.add(text, FStackAlignment.START);

        JLabel spacer = new JLabel();
        head.add(spacer);
        head.setGrow(spacer, true);

        if (request.hasPendingMore()) {
            head.add(new PendingChip(I18n.get(I18nKeys.UI_APPROVAL_PENDING_MORE,
                    request.pendingCount())), FStackAlignment.START);
        }
        return head;
    }

    /**
     * 详情区：Tool / Target / Request / 说明；超过最大高度后在块内滚动，操作行始终可见。
     *
     * @return 详情区
     */
    private JComponent createBody() {
        FStack body = new FStack(FStackDirection.VERTICAL, 0);
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(0,
                WorkbenchMetrics.APPROVAL_HEAD_PADDING_X + WorkbenchMetrics.APPROVAL_ACCENT_WIDTH,
                WorkbenchMetrics.APPROVAL_BODY_PADDING_BOTTOM,
                WorkbenchMetrics.APPROVAL_HEAD_PADDING_X));

        String toolName = request.toolName().isBlank()
                ? I18n.get(I18nKeys.UI_APPROVAL_TARGET_UNSPECIFIED) : request.toolName();
        body.add(createKeyValueRow(I18n.get(I18nKeys.UI_APPROVAL_TOOL), toolName, null, null));

        String target = request.target().isBlank()
                ? I18n.get(I18nKeys.UI_APPROVAL_TARGET_UNSPECIFIED) : request.target();
        body.add(createKeyValueRow(I18n.get(I18nKeys.UI_APPROVAL_TARGET), target,
                request.target().isBlank() ? null : new CopyTargetButton(request.target()), true));

        if (request.hasRequestText()) {
            body.add(createSectionLabel(I18n.get(I18nKeys.UI_APPROVAL_REQUEST)));
            body.add(createCommandBox());
        }
        body.add(createNote());
        return createCappedScroll(body);
    }

    /**
     * 键值行：固定宽度键列 + 自适应值 + 可选尾部按钮。
     *
     * @param key      键文本
     * @param value    值文本（等宽与否由 mono 决定）
     * @param trail    尾部组件，可为 null
     * @param mono     值是否用等宽字体
     * @return 键值行
     */
    private JComponent createKeyValueRow(String key, String value, JComponent trail, Boolean mono) {
        FStack row = new FStack(FStackDirection.HORIZONTAL, WorkbenchMetrics.APPROVAL_KV_GAP);
        row.setOpaque(false);
        row.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, FableCodeTokens.border()),
                BorderFactory.createEmptyBorder(WorkbenchMetrics.APPROVAL_KV_PADDING_Y, 0,
                        WorkbenchMetrics.APPROVAL_KV_PADDING_Y, 0)));

        JLabel keyLabel = new JLabel(key);
        keyLabel.setFont(FableCodeTokens.fontMeta());
        keyLabel.setForeground(FableCodeTokens.textMuted());
        keyLabel.setPreferredSize(new Dimension(WorkbenchMetrics.APPROVAL_KEY_WIDTH,
                keyLabel.getPreferredSize().height));
        row.add(keyLabel, FStackAlignment.CENTER);

        // 值一律自绘：目标可能是一条很长的路径，用 JLabel 会按完整文本撑宽并顶破消息列。
        ElidedValue valueLabel = new ElidedValue(value, Boolean.TRUE.equals(mono));
        row.add(valueLabel, FStackAlignment.CENTER);
        row.setGrow(valueLabel, true);

        if (trail != null) {
            row.add(trail, FStackAlignment.CENTER);
        }
        return row;
    }

    /**
     * 小节标题（原型 {@code .section-label}）。
     *
     * @param text 文本
     * @return 标签
     */
    private JComponent createSectionLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(FableCodeTokens.fontMeta().deriveFont(Font.BOLD));
        label.setForeground(FableCodeTokens.textSecondary());
        label.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.APPROVAL_SECTION_TOP, 0,
                WorkbenchMetrics.APPROVAL_SECTION_BOTTOM, 0));
        return label;
    }

    /**
     * 请求原文框：等宽、保留换行、长行横向滚动、超过行数上限后在框内纵向滚动。
     *
     * @return 原文框
     */
    private JComponent createCommandBox() {
        JTextArea area = new JTextArea(request.requestText());
        area.setEditable(false);
        area.setOpaque(false);
        area.setFont(FableCodeTokens.fontMono());
        area.setForeground(FableCodeTokens.textSecondary());
        area.setCaretColor(FableCodeTokens.text());
        area.setLineWrap(false);
        area.setWrapStyleWord(false);
        area.setTabSize(4);
        area.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.APPROVAL_COMMAND_PADDING_Y,
                WorkbenchMetrics.APPROVAL_COMMAND_PADDING_X,
                WorkbenchMetrics.APPROVAL_COMMAND_PADDING_Y,
                WorkbenchMetrics.APPROVAL_COMMAND_PADDING_X));
        area.getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_APPROVAL_REQUEST));

        JScrollPane scroll = new JScrollPane(area, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED) {
            @Override
            public Dimension getPreferredSize() {
                Dimension base = super.getPreferredSize();
                // 命令再长也不该把详情区撑满：超过上限就在框内滚动（操作行必须可见）。
                int rowHeight = area.getFontMetrics(area.getFont()).getHeight();
                int cap = rowHeight * WorkbenchMetrics.APPROVAL_COMMAND_MAX_ROWS
                        + WorkbenchMetrics.APPROVAL_COMMAND_PADDING_Y * 2 + 12;
                return new Dimension(base.width, Math.min(base.height, cap));
            }
        };
        scroll.setOpaque(true);
        scroll.setBackground(FableCodeTokens.sunken());
        scroll.setBorder(new RoundedTintBorder(FableCodeTokens.sunken(), FableCodeTokens.border(),
                new Insets(0, 0, 0, 0), WorkbenchMetrics.RADIUS,
                new Insets(WorkbenchMetrics.APPROVAL_COMMAND_TOP, 0, 0, 0)));
        scroll.getViewport().setOpaque(false);
        scroll.getHorizontalScrollBar().setUnitIncrement(24);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT);
        return scroll;
    }

    /**
     * 说明条：解释 Allow once 与 Always allow 的区别（粗体走 Markdown 行内语法）。
     *
     * @return 说明条
     */
    private JComponent createNote() {
        FStack note = new FStack(FStackDirection.HORIZONTAL, WorkbenchMetrics.APPROVAL_NOTE_GAP);
        note.setOpaque(false);
        note.setBorder(new RoundedTintBorder(
                FableCodeTokens.alpha(FableCodeTokens.warning(), NOTE_FILL_ALPHA),
                FableCodeTokens.alpha(FableCodeTokens.warning(), NOTE_BORDER_ALPHA),
                new Insets(WorkbenchMetrics.APPROVAL_NOTE_PADDING_Y,
                        WorkbenchMetrics.APPROVAL_NOTE_PADDING_X,
                        WorkbenchMetrics.APPROVAL_NOTE_PADDING_Y,
                        WorkbenchMetrics.APPROVAL_NOTE_PADDING_X),
                WorkbenchMetrics.RADIUS,
                new Insets(WorkbenchMetrics.APPROVAL_NOTE_TOP, 0, 0, 0)));

        note.add(new IconHolder(IconName.INFO, WorkbenchMetrics.APPROVAL_NOTE_ICON_SIZE,
                FableCodeTokens.warning()), FStackAlignment.START);
        RichTextView text = new RichTextView(
                MarkdownParser.inline(I18n.get(I18nKeys.UI_APPROVAL_NOTE)),
                FableCodeTokens.fontMeta(), FableCodeTokens.warningText(), false, null);
        note.add(text);
        note.setGrow(text, true);
        return note;
    }

    /**
     * 操作行：Cancel 在左，协议选项按危险度递增排在右侧。
     *
     * @return 操作行
     */
    private JComponent createFoot() {
        FStack foot = new FStack(FStackDirection.HORIZONTAL, WorkbenchMetrics.APPROVAL_FOOT_GAP);
        // 底色与上边框由本类的 paintComponent 统一绘制，才能与右下圆角一致收口。
        foot.setOpaque(false);
        foot.setBorder(BorderFactory.createEmptyBorder(WorkbenchMetrics.APPROVAL_FOOT_PADDING_Y + 1,
                WorkbenchMetrics.APPROVAL_HEAD_PADDING_X + WorkbenchMetrics.APPROVAL_ACCENT_WIDTH,
                WorkbenchMetrics.APPROVAL_FOOT_PADDING_Y,
                WorkbenchMetrics.APPROVAL_HEAD_PADDING_X));

        // Cancel 是应用层动作（cancelled），不是协议选项，因此总是存在且排在最前。
        String cancelLabel = I18n.get(I18nKeys.UI_APPROVAL_CANCEL);
        JButton cancel = new GhostButton(null, cancelLabel);
        FButtonUI.setMetrics(cancel, new FControlMetrics(WorkbenchMetrics.APPROVAL_BUTTON_HEIGHT,
                10, 13, WorkbenchMetrics.RADIUS, 0));
        cancel.setForeground(FableCodeTokens.textSecondary());
        cancel.addActionListener(event -> fireCancel());
        actionButtons.add(cancel);
        foot.add(cancel, FStackAlignment.CENTER);

        JLabel spacer = new JLabel();
        foot.add(spacer);
        foot.setGrow(spacer, true);

        List<ApprovalOption> ordered = new ArrayList<>(request.options());
        ordered.sort(OPTION_ORDER);
        for (ApprovalOption option : ordered) {
            JButton button = createOptionButton(option);
            actionButtons.add(button);
            foot.add(button, FStackAlignment.CENTER);
        }
        return foot;
    }

    /**
     * 创建协议选项按钮：允许一次为主按钮，其余为普通描边按钮。
     *
     * <p>「始终允许」刻意不用成功色——它不是默认动作，也不该被视觉鼓励（§7.2）。</p>
     *
     * @param option 选项
     * @return 按钮
     */
    private JButton createOptionButton(ApprovalOption option) {
        JButton button = new JButton(option.label());
        if (option.kind() == ApprovalOptionKind.ALLOW_ONCE) {
            FButtonUI.setType(button, FButtonUI.FButtonType.PRIMARY);
        }
        FButtonUI.setMetrics(button, new FControlMetrics(WorkbenchMetrics.APPROVAL_BUTTON_HEIGHT,
                14, 13, WorkbenchMetrics.RADIUS, 0));
        button.getAccessibleContext().setAccessibleName(option.label());
        button.addActionListener(event -> {
            if (decisionListener != null) {
                decisionListener.accept(option);
            }
        });
        return button;
    }

    /**
     * 把详情区包进高度封顶的滚动容器（内容短时不出滚动条）。
     *
     * @param body 详情内容
     * @return 滚动容器
     */
    private static JScrollPane createCappedScroll(JComponent body) {
        JScrollPane scroll = new JScrollPane(new BodyPanel(body),
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER) {
            @Override
            public Dimension getPreferredSize() {
                Dimension base = super.getPreferredSize();
                return new Dimension(base.width,
                        Math.min(base.height, WorkbenchMetrics.APPROVAL_BODY_MAX_HEIGHT));
            }
        };
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT);
        return scroll;
    }

    /**
     * 触发取消回调。
     */
    private void fireCancel() {
        if (cancelListener != null) {
            cancelListener.run();
        }
    }

    /**
     * 头部图标底座：26×26 圆角方块 + 15px 警告图标。
     */
    private static final class IconBadge extends JPanel {

        /**
         * 创建底座。
         */
        private IconBadge() {
            super(null);
            setOpaque(false);
            setLayout(new FStackLayout(FStackDirection.VERTICAL, 0));
            setPreferredSize(new Dimension(WorkbenchMetrics.APPROVAL_ICON_BOX,
                    WorkbenchMetrics.APPROVAL_ICON_BOX));
            setMinimumSize(getPreferredSize());
            setMaximumSize(getPreferredSize());
            add(new IconHolder(IconName.ALERT, WorkbenchMetrics.APPROVAL_ICON_SIZE,
                    FableCodeTokens.warningStrong()));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                copy.setColor(FableCodeTokens.alpha(FableCodeTokens.warning(), ICON_BOX_ALPHA));
                copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS * 2,
                        WorkbenchMetrics.RADIUS * 2);
            } finally {
                copy.dispose();
            }
        }
    }

    /**
     * 待处理计数胶囊（原型 {@code .pending-chip}）。
     */
    private static final class PendingChip extends JLabel {

        /**
         * 创建胶囊。
         *
         * @param text 文案
         */
        private PendingChip(String text) {
            super(text);
            setFont(FableCodeTokens.fontMeta());
            setForeground(FableCodeTokens.textMuted());
            setBorder(BorderFactory.createEmptyBorder(0, WorkbenchMetrics.APPROVAL_CHIP_PADDING_X, 0,
                    WorkbenchMetrics.APPROVAL_CHIP_PADDING_X));
            setPreferredSize(new Dimension(getPreferredSize().width,
                    WorkbenchMetrics.APPROVAL_CHIP_HEIGHT));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                copy.setColor(FableCodeTokens.raised());
                copy.fillRoundRect(0, 0, getWidth(), getHeight(), CHIP_RADIUS * 2, CHIP_RADIUS * 2);
            } finally {
                copy.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    /**
     * 圆角 + 单色填充 + 单色描边的边框，可选额外的外侧间距。
     *
     * <p>用边框而不是嵌套面板：审批块里这类「带底色的圆角块」有说明条和请求原文两处，
     * 都要求内边距参与布局，边框正好一次给全。</p>
     */
    private static final class RoundedTintBorder implements Border {

        /** 填充色，可为 null（不填）。 */
        private final transient Color fill;

        /** 描边色，可为 null（不描）。 */
        private final transient Color line;

        /** 内容内边距。 */
        private final transient Insets padding;

        /** 圆角半径。 */
        private final int radius;

        /** 外侧额外间距（上右下左）。 */
        private final transient Insets margin;

        /**
         * 创建边框。
         *
         * @param fill    填充色，可为 null
         * @param line    描边色，可为 null
         * @param padding 内容内边距
         * @param radius  圆角半径
         * @param margin  外侧额外间距
         */
        private RoundedTintBorder(Color fill, Color line, Insets padding, int radius, Insets margin) {
            this.fill = fill;
            this.line = line;
            this.padding = padding;
            this.radius = radius;
            this.margin = margin;
        }

        @Override
        public Insets getBorderInsets(Component component) {
            return new Insets(padding.top + margin.top, padding.left + margin.left,
                    padding.bottom + margin.bottom, padding.right + margin.right);
        }

        @Override
        public boolean isBorderOpaque() {
            return false;
        }

        @Override
        public void paintBorder(Component component, Graphics graphics, int x, int y, int width,
                                int height) {
            int top = y + margin.top;
            int left = x + margin.left;
            int boxWidth = width - margin.left - margin.right;
            int boxHeight = height - margin.top - margin.bottom;
            if (boxWidth <= 0 || boxHeight <= 0) {
                return;
            }
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                if (fill != null) {
                    copy.setColor(fill);
                    copy.fillRoundRect(left, top, boxWidth, boxHeight, radius * 2, radius * 2);
                }
                if (line != null) {
                    copy.setColor(line);
                    copy.drawRoundRect(left, top, boxWidth - 1, boxHeight - 1, radius * 2,
                            radius * 2);
                }
            } finally {
                copy.dispose();
            }
        }
    }

    /**
     * 单行值：等宽或常规字体、超长省略、完整值进 tooltip。
     */
    private static final class ElidedValue extends JComponent {

        /** 完整文本。 */
        private final transient String text;

        /**
         * 创建值组件。
         *
         * @param text 完整文本
         * @param mono 是否等宽
         */
        private ElidedValue(String text, boolean mono) {
            this.text = text == null ? "" : text;
            setOpaque(false);
            setFont(mono ? FableCodeTokens.fontMono() : FableCodeTokens.fontMeta());
            setForeground(mono ? FableCodeTokens.text() : FableCodeTokens.textSecondary());
            setPreferredSize(new Dimension(0, WorkbenchMetrics.ROW_HEIGHT - 8));
            setMinimumSize(getPreferredSize());
            setToolTipText(this.text);
            ToolTipManager.sharedInstance().registerComponent(this);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                copy.setFont(getFont());
                copy.setColor(getForeground());
                FontMetrics metrics = copy.getFontMetrics();
                copy.drawString(TextFit.ellipsize(text, metrics, getWidth()), 0,
                        (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
            } finally {
                copy.dispose();
            }
        }
    }

    /**
     * 复制目标按钮（原型 {@code .mini.copy}）：24×24 描边图标按钮，复制后短暂显示对勾。
     */
    private static final class CopyTargetButton extends JButton {

        /** 被复制的文本。 */
        private final transient String value;

        /** 反馈计时器。 */
        private final transient javax.swing.Timer timer;

        /**
         * 创建按钮。
         *
         * @param value 被复制的文本
         */
        private CopyTargetButton(String value) {
            this.value = value == null ? "" : value;
            setText("");
            setIcon(CopyIcons.cursor());
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(MINI_BUTTON_SIZE, MINI_BUTTON_SIZE));
            setToolTipText(I18n.get(I18nKeys.UI_APPROVAL_COPY_TARGET));
            getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_APPROVAL_COPY_TARGET));
            timer = new javax.swing.Timer(COPY_FEEDBACK_MS, event -> resetIcon());
            timer.setRepeats(false);
            addActionListener(event -> copy());
        }

        /**
         * 复制到系统剪贴板，并把图标短暂换成对勾。
         */
        private void copy() {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(value), null);
                setIcon(CopyIcons.check());
                timer.restart();
            } catch (IllegalStateException | java.awt.HeadlessException e) {
                // 剪贴板不可用（无桌面会话/被占用）：只记日志，不弹窗打断审批。
                AppLog.warn(LogChannel.APP, "approval_copy_failed {0}",
                        e.getClass().getSimpleName());
            }
        }

        /**
         * 恢复复制图标。
         */
        private void resetIcon() {
            setIcon(CopyIcons.cursor());
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                if (getModel().isRollover()) {
                    copy.setColor(FableCodeTokens.raised());
                    copy.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                }
                copy.setColor(FableCodeTokens.borderStrong());
                copy.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            } finally {
                copy.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    /**
     * 复制按钮的两种图标状态。
     */
    private static final class CopyIcons {

        /**
         * 复制图标。
         *
         * @return 图标
         */
        private static Icon cursor() {
            return FableCodeIcons.of(IconName.COPY, MINI_ICON_SIZE, FableCodeTokens.textSecondary());
        }

        /**
         * 完成图标。
         *
         * @return 图标
         */
        private static Icon check() {
            return FableCodeIcons.of(IconName.CHECK, MINI_ICON_SIZE, FableCodeTokens.success());
        }

        /** 工具类禁止实例化。 */
        private CopyIcons() {
        }
    }

    /**
     * 详情区的滚动视图：宽度跟随视口，高度取内容高度。
     */
    private static final class BodyPanel extends JPanel implements Scrollable {

        /** 内容。 */
        private final transient JComponent content;

        /**
         * 创建视图。
         *
         * @param content 内容
         */
        private BodyPanel(JComponent content) {
            super(null);
            this.content = content;
            setLayout(new FStackLayout(FStackDirection.VERTICAL, 0));
            setOpaque(false);
            add(content);
        }

        @Override
        public Dimension getPreferredSize() {
            return content.getPreferredSize();
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation,
                                              int direction) {
            return orientation == SwingConstants.VERTICAL ? WorkbenchMetrics.ROW_HEIGHT : 16;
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
