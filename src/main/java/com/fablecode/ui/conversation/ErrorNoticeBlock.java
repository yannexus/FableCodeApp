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
import com.fablecode.ui.conversation.markdown.MarkdownParser;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.GhostButton;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 对话流内的错误/降级提示块（{@code UI_DESIGN.md} §10）。
 *
 * <p>结构三段：摘要与影响说明 → 可折叠的技术详情 → 动作行。它<b>不会自动消失</b>，
 * 也不弹模态：故障要留在对话里可回溯，用户处理完才离开视野（§10）。</p>
 *
 * <p>动作行只渲染 {@link ErrorNotice#actions()} 给出的项，视图不发明按钮；
 * 没有安全动作时只留说明与详情入口（§12）。技术详情默认折叠——错误摘要先说话，
 * 细节按需展开，并可整段复制（含错误码/关联 ID，不含敏感值）。</p>
 */
public final class ErrorNoticeBlock extends JPanel {

    /** 图标底座底色的不透明度（原型语义色 12%）。 */
    private static final int ICON_BOX_ALPHA = 31;

    /** 图标底座尺寸。 */
    private static final int ICON_BOX_SIZE = 26;

    /** 图标尺寸。 */
    private static final int ICON_SIZE = 15;

    /** 头部内边距：上 12 / 下 8。 */
    private static final int HEAD_PADDING_TOP = 12;

    /** 头部下内边距。 */
    private static final int HEAD_PADDING_BOTTOM = 8;

    /** 左右内边距。 */
    private static final int PADDING_X = 14;

    /** 头部图标与文字间距。 */
    private static final int HEAD_GAP = 10;

    /** 动作行上下内边距。 */
    private static final int FOOT_PADDING_Y = 10;

    /** 动作行按钮间距。 */
    private static final int FOOT_GAP = 6;

    /** 动作行按钮高度。 */
    private static final int BUTTON_HEIGHT = 30;

    /** 详情区左右缩进（与文字列对齐）。 */
    private static final int DETAILS_INDENT = PADDING_X;

    /** 详情区最多展示的行数（超出在块内滚动，动作行保持可见）。 */
    private static final int DETAILS_MAX_ROWS = 10;

    /** 详情文本内边距。 */
    private static final int DETAILS_PADDING = 10;

    /** 复制反馈停留时间。 */
    private static final int COPY_FEEDBACK_MS = 1600;

    /** 提示模型。 */
    private final transient ErrorNotice notice;

    /** 动作回调（参数为被点击的动作）。 */
    private transient Consumer<ErrorAction> actionListener;

    /** 详情区（默认隐藏，展开后参与布局）。 */
    private final transient JComponent details;

    /** 详情切换按钮。 */
    private final transient JButton detailsToggle;

    /** 复制详情按钮（仅在详情展开时可见）。 */
    private final transient JButton copyButton;

    /** 动作按钮（顺序即添加顺序，供测试核对）。 */
    private final transient List<JButton> actionButtons = new ArrayList<>();

    /** 详情是否展开。 */
    private transient boolean detailsExpanded;

    /**
     * 创建错误提示块。
     *
     * @param notice 提示模型
     */
    public ErrorNoticeBlock(ErrorNotice notice) {
        this.notice = notice;
        // 底色与左侧语义竖条由本类自绘，因此自身透明（否则圆角处会露出直角）。
        setLayout(new FStackLayout(FStackDirection.VERTICAL, 0));
        setOpaque(false);

        detailsToggle = createDetailsToggle();
        copyButton = createCopyButton();
        details = createDetails();
        details.setVisible(false);

        add(createHead());
        add(details);
        add(createFoot());
    }

    /**
     * 取提示模型。
     *
     * @return 提示模型
     */
    public ErrorNotice notice() {
        return notice;
    }

    /**
     * 注册动作回调（应用层据此重连/重试/打开日志）。
     *
     * @param listener 回调
     */
    public void onAction(Consumer<ErrorAction> listener) {
        this.actionListener = listener;
    }

    /**
     * 展开技术详情（供「查看日志」一类入口直接定位）。
     */
    public void expandDetails() {
        if (detailsExpanded || !notice.hasTechnicalDetail()) {
            return;
        }
        setDetailsExpanded(true);
    }

    /**
     * 详情是否处于展开状态。
     *
     * @return true 表示展开
     */
    public boolean isDetailsExpanded() {
        return detailsExpanded;
    }

    /**
     * 动作行按钮（供测试核对「不虚构动作」）。
     *
     * @return 按钮列表副本
     */
    List<JButton> actionButtons() {
        return List.copyOf(actionButtons);
    }

    /**
     * 详情切换按钮（没有技术详情时为 null；供测试核对折叠行为）。
     *
     * @return 按钮；无详情时返回 null
     */
    JButton detailsToggleButton() {
        return notice.hasTechnicalDetail() ? detailsToggle : null;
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
            // 圆角只出现在右侧：左侧被 3px 语义竖条压成直角（与审批块同一造型语言）。
            Area surface = new Area(new RoundRectangle2D.Float(0, 0, width, height, diameter,
                    diameter));
            surface.add(new Area(new Rectangle2D.Float(0, 0, WorkbenchMetrics.RADIUS, height)));
            copy.setColor(FableCodeTokens.surface());
            copy.fill(surface);
            // 细描边让错误块在深色画布上仍然有边界，但不靠填充色抢注意力。
            copy.setColor(FableCodeTokens.border());
            copy.draw(surface);

            copy.setColor(accentColor());
            copy.fillRect(0, 0, WorkbenchMetrics.APPROVAL_ACCENT_WIDTH, height);
        } finally {
            copy.dispose();
        }
    }

    /**
     * 头部：语义图标 + 摘要 + 影响说明。
     *
     * @return 头部
     */
    private JComponent createHead() {
        FStack head = new FStack(FStackDirection.HORIZONTAL, HEAD_GAP);
        head.setOpaque(false);
        head.setBorder(BorderFactory.createEmptyBorder(HEAD_PADDING_TOP,
                PADDING_X + WorkbenchMetrics.APPROVAL_ACCENT_WIDTH, HEAD_PADDING_BOTTOM,
                PADDING_X));

        head.add(new IconBadge(), FStackAlignment.START);

        FStack text = new FStack(FStackDirection.VERTICAL, 3);
        text.setOpaque(false);

        JLabel title = new JLabel(I18n.get(notice.titleKey(), notice.titleArgs()));
        title.setFont(FableCodeTokens.fontBody().deriveFont(Font.BOLD));
        title.setForeground(titleColor());
        text.add(title);

        if (!notice.impactKey().isBlank()) {
            // 影响说明必须能换行：长路径/长错误串不能只靠 tooltip（§5）。
            RichTextView impact = new RichTextView(
                    MarkdownParser.inline(I18n.get(notice.impactKey())),
                    FableCodeTokens.fontMeta(), FableCodeTokens.textSecondary(), false, null);
            text.add(impact);
        }
        head.add(text, FStackAlignment.START);
        head.setGrow(text, true);
        return head;
    }

    /**
     * 详情区：等宽、保留换行、长行横向滚动、超上限后纵向滚动。
     *
     * @return 详情区
     */
    private JComponent createDetails() {
        JTextArea area = new JTextArea(notice.technicalDetail());
        area.setEditable(false);
        area.setOpaque(false);
        area.setFont(FableCodeTokens.fontMono());
        area.setForeground(FableCodeTokens.textSecondary());
        area.setCaretColor(FableCodeTokens.text());
        area.setLineWrap(false);
        area.setWrapStyleWord(false);
        area.setTabSize(4);
        area.setBorder(BorderFactory.createEmptyBorder(DETAILS_PADDING, DETAILS_PADDING,
                DETAILS_PADDING, DETAILS_PADDING));
        area.getAccessibleContext().setAccessibleName(I18n.get(I18nKeys.UI_ERROR_DETAILS));

        JScrollPane scroll = new JScrollPane(area, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED) {
            @Override
            public Dimension getPreferredSize() {
                Dimension base = super.getPreferredSize();
                // 上限按「10 行 + 内边距」算，而不是写死像素：常见故障详情（错误码 + 调用栈
                // 头部）能整段放下，不会因为差一两像素就冒出滚动条；更长的详情仍会滚动。
                int cap = area.getFontMetrics(area.getFont()).getHeight()
                        * DETAILS_MAX_ROWS + DETAILS_PADDING * 2;
                return new Dimension(base.width, Math.min(base.height, cap));
            }
        };
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(new RoundedTintBorder(FableCodeTokens.sunken(), FableCodeTokens.border(),
                new Insets(0, 0, 0, 0), WorkbenchMetrics.RADIUS,
                new Insets(0, 0, 0, 0)));
        scroll.getHorizontalScrollBar().setUnitIncrement(24);
        scroll.getVerticalScrollBar().setUnitIncrement(WorkbenchMetrics.ROW_HEIGHT);

        FStack wrap = new FStack(FStackDirection.VERTICAL, 0);
        wrap.setOpaque(false);
        // 细节缩进到文字列，避免详情看起来像是另一条消息。
        wrap.setBorder(BorderFactory.createEmptyBorder(0,
                DETAILS_INDENT + WorkbenchMetrics.APPROVAL_ACCENT_WIDTH, 0, DETAILS_INDENT));
        wrap.add(scroll);
        return wrap;
    }

    /**
     * 动作行：次要动作在左，主行动在最右（与审批块的「主行动靠右」一致）。
     *
     * @return 动作行
     */
    private JComponent createFoot() {
        FStack foot = new FStack(FStackDirection.HORIZONTAL, FOOT_GAP);
        foot.setOpaque(false);
        foot.setBorder(BorderFactory.createEmptyBorder(FOOT_PADDING_Y,
                PADDING_X + WorkbenchMetrics.APPROVAL_ACCENT_WIDTH, FOOT_PADDING_Y, PADDING_X));

        JLabel spacer = new JLabel();
        foot.add(spacer);
        foot.setGrow(spacer, true);

        // 次要动作（打开日志）先出现，主行动（重连/重试）最后出现。
        for (ErrorAction action : notice.actions()) {
            if (action.kind() == ErrorActionKind.OPEN_LOGS) {
                JButton button = createSecondaryButton(I18n.get(action.labelKey()), null);
                button.addActionListener(event -> fireAction(action));
                actionButtons.add(button);
                foot.add(button, FStackAlignment.CENTER);
            }
        }

        // 复制与展开都是纯本地动作，不进 actions：它们不需要应用层做任何事。
        if (notice.hasTechnicalDetail()) {
            copyButton.setVisible(detailsExpanded);
            foot.add(copyButton, FStackAlignment.CENTER);
            foot.add(detailsToggle, FStackAlignment.CENTER);
        }

        for (ErrorAction action : notice.actions()) {
            if (action.kind() != ErrorActionKind.OPEN_LOGS) {
                JButton button = createPrimaryButton(I18n.get(action.labelKey()));
                button.addActionListener(event -> fireAction(action));
                actionButtons.add(button);
                foot.add(button, FStackAlignment.CENTER);
            }
        }
        return foot;
    }

    /**
     * 创建主行动按钮（重连/重试）。
     *
     * @param label 已本地化文案
     * @return 按钮
     */
    private static JButton createPrimaryButton(String label) {
        JButton button = new JButton(label);
        FButtonUI.setType(button, FButtonUI.FButtonType.PRIMARY);
        FButtonUI.setMetrics(button, new FControlMetrics(BUTTON_HEIGHT, 14, 13,
                WorkbenchMetrics.RADIUS, 0));
        button.getAccessibleContext().setAccessibleName(label);
        return button;
    }

    /**
     * 创建次要按钮（描边样式，高度与主行动一致）。
     *
     * @param label 已本地化文案
     * @param icon  图标名，可为 null
     * @return 按钮
     */
    private static JButton createSecondaryButton(String label, IconName icon) {
        JButton button = new JButton(label);
        if (icon != null) {
            button.setIcon(FableCodeIcons.of(icon, 13, FableCodeTokens.textSecondary()));
        }
        FButtonUI.setMetrics(button, new FControlMetrics(BUTTON_HEIGHT, 12, 13,
                WorkbenchMetrics.RADIUS, 0));
        button.getAccessibleContext().setAccessibleName(label);
        return button;
    }

    /**
     * 详情切换按钮：文案随展开状态在 Show details / Hide details 间切换。
     *
     * @return 按钮
     */
    private JButton createDetailsToggle() {
        String label = I18n.get(activeDetailsLabelKey());
        JButton button = new GhostButton(detailsIconName(), label);
        // GhostButton 默认高 21；这里与主行动按钮对齐到同一基线，否则动作行看起来是散的。
        FButtonUI.setMetrics(button, new FControlMetrics(BUTTON_HEIGHT, 8, 13,
                WorkbenchMetrics.RADIUS, 0));
        button.addActionListener(event -> setDetailsExpanded(!detailsExpanded));
        return button;
    }

    /**
     * 复制详情按钮：复制成功后在按钮上给出约 2 秒反馈，然后自动恢复。
     *
     * @return 按钮
     */
    private JButton createCopyButton() {
        JButton button = createSecondaryButton(I18n.get(I18nKeys.UI_ERROR_COPY_DETAILS),
                IconName.COPY);
        javax.swing.Timer timer = new javax.swing.Timer(COPY_FEEDBACK_MS, event -> {
            button.setText(I18n.get(I18nKeys.UI_ERROR_COPY_DETAILS));
            button.setIcon(FableCodeIcons.of(IconName.COPY, 13, FableCodeTokens.textSecondary()));
        });
        timer.setRepeats(false);
        button.addActionListener(event -> {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(notice.technicalDetail()), null);
                button.setText(I18n.get(I18nKeys.UI_ERROR_DETAILS_COPIED));
                button.setIcon(FableCodeIcons.of(IconName.CHECK, 13, FableCodeTokens.success()));
                timer.restart();
            } catch (IllegalStateException | java.awt.HeadlessException e) {
                // 剪贴板不可用（无桌面会话/被占用）：只记日志，不弹窗打断对话。
                AppLog.warn(LogChannel.APP, "error_details_copy_failed {0}",
                        e.getClass().getSimpleName());
            }
        });
        return button;
    }

    /**
     * 展开/折叠详情，并同步按钮文案、图标与块高度。
     *
     * @param expanded 是否展开
     */
    private void setDetailsExpanded(boolean expanded) {
        if (detailsExpanded == expanded) {
            return;
        }
        detailsExpanded = expanded;
        details.setVisible(expanded);
        copyButton.setVisible(expanded && notice.hasTechnicalDetail());
        detailsToggle.setText(I18n.get(activeDetailsLabelKey()));
        detailsToggle.setIcon(FableCodeIcons.of(detailsIconName(), 13,
                FableCodeTokens.textMuted()));
        detailsToggle.setToolTipText(I18n.get(activeDetailsLabelKey()));
        // 高度变化必须重新走布局，否则块会保留折叠前的高度，把动作行推出可见区。
        revalidate();
        repaint();
    }

    /**
     * 当前「详情」按钮该用的文案 key。
     *
     * @return message key
     */
    private String activeDetailsLabelKey() {
        return detailsExpanded ? I18nKeys.UI_ERROR_HIDE_DETAILS : I18nKeys.UI_ERROR_SHOW_DETAILS;
    }

    /**
     * 当前「详情」按钮该用的图标（展开后朝上，折叠时朝右）。
     *
     * @return 图标名
     */
    private IconName detailsIconName() {
        return detailsExpanded ? IconName.CHEVRON_UP : IconName.CHEVRON_RIGHT;
    }

    /**
     * 派发动作（视图不改状态，状态由应用层决定）。
     *
     * @param action 动作
     */
    private void fireAction(ErrorAction action) {
        if (actionListener != null) {
            actionListener.accept(action);
        }
    }

    /**
     * 语义级别对应的竖条颜色。
     *
     * @return 颜色
     */
    private Color accentColor() {
        return switch (notice.severity()) {
            case ERROR -> FableCodeTokens.danger();
            case WARNING -> FableCodeTokens.warning();
            case INFO -> FableCodeTokens.borderStrong();
        };
    }

    /**
     * 摘要文字颜色（语义色派生，不直接把填充基色当文字色）。
     *
     * @return 颜色
     */
    private Color titleColor() {
        return switch (notice.severity()) {
            case ERROR -> FableCodeTokens.dangerTextStrong();
            case WARNING -> FableCodeTokens.warningText();
            case INFO -> FableCodeTokens.text();
        };
    }

    /**
     * 语义级别对应的图标。
     *
     * @return 图标名
     */
    private IconName severityIcon() {
        return switch (notice.severity()) {
            case ERROR -> IconName.ALERT_CIRCLE;
            case WARNING -> IconName.ALERT;
            case INFO -> IconName.INFO;
        };
    }

    /**
     * 语义级别对应的图标颜色。
     *
     * @return 颜色
     */
    private Color severityIconColor() {
        return switch (notice.severity()) {
            case ERROR -> FableCodeTokens.dangerText();
            case WARNING -> FableCodeTokens.warningStrong();
            case INFO -> FableCodeTokens.textSecondary();
        };
    }

    /**
     * 头部图标底座：26×26 语义色淡底方块 + 15px 图标。
     */
    private final class IconBadge extends JPanel {

        /**
         * 创建底座。
         */
        private IconBadge() {
            super(null);
            setOpaque(false);
            setLayout(new FStackLayout(FStackDirection.VERTICAL, 0));
            setPreferredSize(new Dimension(ICON_BOX_SIZE, ICON_BOX_SIZE));
            setMinimumSize(getPreferredSize());
            setMaximumSize(getPreferredSize());
            add(new IconHolder(severityIcon(), ICON_SIZE, severityIconColor()));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D copy = (Graphics2D) graphics.create();
            try {
                copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                copy.setColor(FableCodeTokens.alpha(accentColor(), ICON_BOX_ALPHA));
                copy.fillRoundRect(0, 0, getWidth(), getHeight(), WorkbenchMetrics.RADIUS * 2,
                        WorkbenchMetrics.RADIUS * 2);
            } finally {
                copy.dispose();
            }
        }
    }

    /**
     * 圆角 + 单色填充 + 单色描边的边框，可选外侧间距。
     *
     * <p>与审批块里的同名内部类结构一致：这里只用于技术详情框，保持两处视觉相同
     * 而不互相引用（视图组件之间不建立实现依赖）。</p>
     */
    private static final class RoundedTintBorder implements javax.swing.border.Border {

        /** 填充色，可为 null（不填）。 */
        private final transient Color fill;

        /** 描边色，可为 null（不描）。 */
        private final transient Color line;

        /** 内容内边距。 */
        private final transient Insets padding;

        /** 圆角半径。 */
        private final int radius;

        /** 外侧额外间距。 */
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
        private RoundedTintBorder(Color fill, Color line, Insets padding, int radius,
                                  Insets margin) {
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
}
