package com.fablecode.ui.component;

import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 输入器上方的自绘下拉浮层（原型 {@code .agent-pop} / {@code .perm-pop}）。
 *
 * <p><b>为什么完全自绘</b>：FableUI 的 {@code FDropdown} 建立在 {@code JPopupMenu} 上，
 * 条目只能是一行文字加一个图标；而原型要求每条是「图标 + 标题 + 一句后果说明」的多行结构，
 * 还要支持危险语义高亮、选中勾、分组分隔与底部脚注。<b>继承 {@code FDropdown} 也补不出来</b>
 * ——{@code JPopupMenu} 的绘制与布局由 {@code MenuUI}/{@code MenuItemUI} 决定，继承只能改外壳，
 * 改不了条目内部结构。按硬性规定改为项目级完全自定义。</p>
 *
 * <p>行为：</p>
 * <ul>
 *   <li>不是窗口级 popup，而是<b>挂在同一层容器上、用绝对定位绘制</b>，因此不受
 *       {@code JPopupMenu} 的窗口阴影/边框/焦点语义影响，也不抢占焦点；</li>
 *   <li>向上展开（{@code bottom} 锚定在触发器的顶部），空间不足时由调用方决定方向；</li>
 *   <li>选中项带勾；{@code danger} 条目选中时用危险色描边，<b>不用成功绿</b>；</li>
 *   <li>条目高度按内容算，长说明自动换行；</li>
 *   <li>Esc / 点击外部由调用方统一处理（{@link #hide()}）。</li>
 * </ul>
 */
public final class ChipMenu extends JPanel {

    /** 浮层最大宽度（原型 perm-pop 336）。 */
    private static final int MAX_WIDTH = 336;

    /** 内边距（原型 5）。 */
    private static final int PADDING = 5;

    /** 圆角（原型 --r-input）。 */
    private static final int RADIUS = 8;

    /** 条目左右内边距（原型 8）。 */
    private static final int ITEM_PADDING_X = 8;

    /** 条目上下内边距（原型 7）。 */
    private static final int ITEM_PADDING_Y = 7;

    /** 图标尺寸（原型 14）。 */
    private static final int ICON_SIZE = 14;

    /** 图标与文本间距（原型 8）。 */
    private static final int ICON_GAP = 8;

    /** 标题行上下内边距（原型 6 / 4）。 */
    private static final int TITLE_PADDING_TOP = 6;

    /** 标题行下内边距。 */
    private static final int TITLE_PADDING_BOTTOM = 4;

    /** 脚注上下内边距（原型 6）。 */
    private static final int FOOT_PADDING_Y = 6;

    /** 说明文字行高系数（原型 line-height 1.45）。 */
    private static final double DESCRIPTION_LINE_HEIGHT = 1.45;

    /** 勾选图标尺寸（原型 13）。 */
    private static final int CHECK_SIZE = 13;

    /** 条目模型。 */
    public static final class Item {

        /** 条目 id，回调时原样带回（对应协议 optionId / modeId）。 */
        private final String id;

        /** 标题。 */
        private final String title;

        /** 一句后果说明；可为空。 */
        private final String description;

        /** 左侧图标；可为 {@code null}。 */
        private final IconName icon;

        /** 是否为危险语义（如「全放行」）。 */
        private final boolean danger;

        /**
         * 创建条目。
         *
         * @param id          条目 id
         * @param title       标题
         * @param description 说明；可为 {@code null}
         * @param icon        图标；可为 {@code null}
         * @param danger      是否危险语义
         */
        public Item(String id, String title, String description, IconName icon, boolean danger) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.icon = icon;
            this.danger = danger;
        }

        /**
         * 取条目 id。
         *
         * @return 条目 id
         */
        public String id() {
            return id;
        }

        /**
         * 取标题。
         *
         * @return 标题
         */
        public String title() {
            return title;
        }

        /**
         * 取说明。
         *
         * @return 说明；无则为 {@code null}
         */
        public String description() {
            return description;
        }

        /**
         * 是否为危险语义。
         *
         * @return {@code true} 表示危险语义
         */
        public boolean danger() {
            return danger;
        }
    }

    /** 标题文字；可为 {@code null}。 */
    private String title;

    /** 脚注文字；可为 {@code null}。 */
    private String footer;

    /** 条目列表。 */
    private final transient List<Item> items = new ArrayList<>();

    /** 当前选中 id。 */
    private String selectedId;

    /** 点击条目回调。 */
    private transient Consumer<Item> selectionListener;

    /** 当前悬停条目下标；-1 表示无。 */
    private int hoverIndex = -1;

    /** 每条目的命中矩形（布局时计算，供点击与悬停使用）。 */
    private final transient List<Rectangle> itemBounds = new ArrayList<>();

    /** 标题区高度。 */
    private int titleHeight;

    /** 脚注区高度。 */
    private int footerHeight;

    /**
     * 创建浮层。默认隐藏。
     */
    public ChipMenu() {
        setOpaque(false);
        setVisible(false);
        setLayout(null);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent event) {
                hoverIndex = -1;
                repaint();
            }

            @Override
            public void mouseClicked(MouseEvent event) {
                int index = indexAt(event.getPoint());
                if (index < 0 || selectionListener == null) {
                    return;
                }
                selectionListener.accept(items.get(index));
            }
        });
        addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                int index = indexAt(event.getPoint());
                if (index != hoverIndex) {
                    hoverIndex = index;
                    repaint();
                }
            }
        });
    }

    /**
     * 设置标题（原型 {@code .pop-title}）。
     *
     * @param text 标题；{@code null} 表示不显示
     */
    public void setTitle(String text) {
        this.title = text;
        invalidate();
    }

    /**
     * 设置脚注（原型 {@code .perm-foot}），显示在最后一行、上方有分隔线。
     *
     * @param text 脚注；{@code null} 表示不显示
     */
    public void setFooter(String text) {
        this.footer = text;
        invalidate();
    }

    /**
     * 替换条目列表。
     *
     * @param newItems 条目
     */
    public void setItems(List<Item> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        invalidate();
    }

    /**
     * 设置选中项 id。
     *
     * @param id 选中 id；{@code null} 表示无选中
     */
    public void setSelectedId(String id) {
        this.selectedId = id;
        repaint();
    }

    /**
     * 注册选中回调。
     *
     * @param listener 收到被点中的条目
     */
    public void onSelect(Consumer<Item> listener) {
        this.selectionListener = listener;
    }

    /**
     * 展开浮层。
     *
     * <p><b>注意不得命名为 {@code show()} / {@code hide()} / {@code isShowing()}</b>：
     * 这三个是 {@link java.awt.Component} 的已废弃方法，而 {@code setVisible} 内部会回调
     * 它们，同名覆写会造成 {@code setVisible -> hide -> setVisible} 的无限递归
     * （实测 {@code StackOverflowError}）。</p>
     */
    public void open() {
        setVisible(true);
    }

    /**
     * 收起浮层。
     */
    public void dismiss() {
        setVisible(false);
        hoverIndex = -1;
    }

    /**
     * 浮层是否展开。
     *
     * @return {@code true} 表示可见
     */
    public boolean isOpen() {
        return isVisible();
    }

    /**
     * 按当前条目计算首选尺寸：宽度按最长一行文字，高度累加各段。
     *
     * @return 首选尺寸
     */
    @Override
    public Dimension getPreferredSize() {
        FontMetrics titleMetrics = getFontMetrics(FableCodeTokens.fontMeta());
        FontMetrics itemMetrics = getFontMetrics(FableCodeTokens.fontBody());
        FontMetrics descMetrics = getFontMetrics(FableCodeTokens.fontMeta());

        int width = 0;
        if (title != null) {
            width = Math.max(width, titleMetrics.stringWidth(title));
        }
        for (Item item : items) {
            int row = ITEM_PADDING_X * 2 + ICON_SIZE + ICON_GAP + CHECK_SIZE + ICON_GAP;
            row += itemMetrics.stringWidth(item.title);
            if (item.description != null) {
                row += 0;
                width = Math.max(width, Math.max(row, ITEM_PADDING_X * 2 + ICON_SIZE + ICON_GAP
                        + descMetrics.stringWidth(item.description)));
            }
            width = Math.max(width, row);
        }
        if (footer != null) {
            /* 脚注按可用宽度换行，不参与撑宽。 */
            width = Math.max(width, MAX_WIDTH - PADDING * 2 - ITEM_PADDING_X * 2);
        }
        int contentWidth = Math.min(MAX_WIDTH - PADDING * 2, width);

        int height = PADDING * 2;
        if (title != null) {
            height += TITLE_PADDING_TOP + titleMetrics.getHeight() + TITLE_PADDING_BOTTOM;
        }
        for (Item item : items) {
            height += measureItemHeight(item, contentWidth, itemMetrics, descMetrics);
        }
        if (footer != null) {
            height += FOOT_PADDING_Y * 2 + 1
                    + wrapLines(footer, descMetrics, contentWidth - ITEM_PADDING_X * 2)
                    * lineHeight(descMetrics);
        }
        return new Dimension(contentWidth + PADDING * 2, height);
    }

    @Override
    public Dimension getMinimumSize() {
        return getPreferredSize();
    }

    /**
     * 计算单个条目高度：上下内边距 + 标题行 + 说明行数。
     *
     * @param item         条目
     * @param contentWidth 内容宽度
     * @param itemMetrics  标题字体度量
     * @param descMetrics  说明字体度量
     * @return 高度
     */
    private int measureItemHeight(Item item, int contentWidth,
                                  FontMetrics itemMetrics, FontMetrics descMetrics) {
        int textWidth = contentWidth - ITEM_PADDING_X * 2 - ICON_SIZE - ICON_GAP - CHECK_SIZE - ICON_GAP;
        int height = ITEM_PADDING_Y * 2 + itemMetrics.getHeight();
        if (item.description != null) {
            height += 2 + wrapLines(item.description, descMetrics, textWidth) * lineHeight(descMetrics);
        }
        return height;
    }

    /**
     * 说明文字行高。
     *
     * @param metrics 字体度量
     * @return 行高像素
     */
    private static int lineHeight(FontMetrics metrics) {
        return (int) Math.ceil(metrics.getHeight() * DESCRIPTION_LINE_HEIGHT);
    }

    /**
     * 估算文本在给定宽度下的行数（按字符累加宽度，足够精确且不依赖字体排版引擎）。
     *
     * @param text  文本
     * @param metrics 字体度量
     * @param width 可用宽度
     * @return 行数，至少 1
     */
    private static int wrapLines(String text, FontMetrics metrics, int width) {
        if (text == null || text.isEmpty() || width <= 0) {
            return 1;
        }
        int lines = 1;
        int current = 0;
        for (String word : text.split(" ")) {
            int wordWidth = metrics.stringWidth(word + " ");
            if (current > 0 && current + wordWidth > width) {
                lines++;
                current = wordWidth;
            } else {
                current += wordWidth;
            }
        }
        return lines;
    }

    /**
     * 把文本按宽度拆成多行用于绘制。
     *
     * @param text    文本
     * @param metrics 字体度量
     * @param width   可用宽度
     * @return 每行文本
     */
    private static List<String> wrapText(String text, FontMetrics metrics, int width) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty() || width <= 0) {
            return lines;
        }
        StringBuilder current = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (!current.isEmpty() && metrics.stringWidth(candidate) > width) {
                lines.add(current.toString());
                current = new StringBuilder(word);
            } else {
                current = new StringBuilder(candidate);
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return lines;
    }

    /**
     * 命中测试：返回鼠标所在条目下标。
     *
     * @param point 鼠标位置
     * @return 条目下标；无命中为 -1
     */
    private int indexAt(java.awt.Point point) {
        for (int i = 0; i < itemBounds.size(); i++) {
            if (itemBounds.get(i).contains(point)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int width = getWidth();
            int height = getHeight();

            copy.setColor(FableCodeTokens.raised());
            copy.fillRoundRect(0, 0, width, height, RADIUS * 2, RADIUS * 2);
            copy.setColor(FableCodeTokens.borderStrong());
            copy.drawRoundRect(0, 0, width - 1, height - 1, RADIUS * 2, RADIUS * 2);

            itemBounds.clear();
            FontMetrics titleMetrics = copy.getFontMetrics(FableCodeTokens.fontMeta());
            FontMetrics itemMetrics = copy.getFontMetrics(FableCodeTokens.fontBody());
            FontMetrics descMetrics = copy.getFontMetrics(FableCodeTokens.fontMeta());
            int contentWidth = width - PADDING * 2;

            int y = PADDING;
            if (title != null) {
                copy.setFont(FableCodeTokens.fontMeta());
                copy.setColor(FableCodeTokens.textMuted());
                copy.drawString(title, PADDING + ITEM_PADDING_X, y + TITLE_PADDING_TOP + titleMetrics.getAscent());
                titleHeight = TITLE_PADDING_TOP + titleMetrics.getHeight() + TITLE_PADDING_BOTTOM;
                y += titleHeight;
            }

            for (int i = 0; i < items.size(); i++) {
                Item item = items.get(i);
                int itemHeight = measureItemHeight(item, contentWidth, itemMetrics, descMetrics);
                Rectangle bounds = new Rectangle(PADDING, y, contentWidth, itemHeight);
                itemBounds.add(bounds);
                paintItem(copy, item, bounds, i == hoverIndex, itemMetrics, descMetrics);
                y += itemHeight;
            }

            if (footer != null) {
                copy.setColor(FableCodeTokens.border());
                copy.drawLine(PADDING + ITEM_PADDING_X, y + FOOT_PADDING_Y,
                        width - PADDING - ITEM_PADDING_X, y + FOOT_PADDING_Y);
                copy.setFont(FableCodeTokens.fontMeta());
                copy.setColor(FableCodeTokens.textMuted());
                List<String> lines = wrapText(footer, descMetrics,
                        contentWidth - ITEM_PADDING_X * 2);
                int lineY = y + FOOT_PADDING_Y + lineHeight(descMetrics) - 3;
                for (String line : lines) {
                    copy.drawString(line, PADDING + ITEM_PADDING_X, lineY);
                    lineY += lineHeight(descMetrics);
                }
            }
        } finally {
            copy.dispose();
        }
    }

    /**
     * 画单个条目：背景、图标、标题、说明、勾选。
     *
     * @param graphics    画笔
     * @param item        条目
     * @param bounds      条目矩形
     * @param hover       是否悬停
     * @param itemMetrics 标题度量
     * @param descMetrics 说明度量
     */
    private void paintItem(Graphics2D graphics, Item item, Rectangle bounds, boolean hover,
                           FontMetrics itemMetrics, FontMetrics descMetrics) {
        boolean selected = item.id.equals(selectedId);
        int radius = 5;

        if (selected) {
            /* 危险项选中：危险色淡底 + 危险色描边；普通项：强调色淡底。 */
            graphics.setColor(item.danger
                    ? FableCodeTokens.alpha(FableCodeTokens.danger(), 26)
                    : FableCodeTokens.accentSoft());
            graphics.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, radius * 2, radius * 2);
            if (item.danger) {
                graphics.setColor(FableCodeTokens.alpha(FableCodeTokens.danger(), 71));
                graphics.drawRoundRect(bounds.x, bounds.y, bounds.width - 1, bounds.height - 1,
                        radius * 2, radius * 2);
            }
        } else if (hover) {
            graphics.setColor(FableCodeTokens.raised());
            graphics.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, radius * 2, radius * 2);
        }

        int iconX = bounds.x + ITEM_PADDING_X;
        int iconY = bounds.y + ITEM_PADDING_Y;

        Color iconColor = selected
                ? (item.danger ? FableCodeTokens.danger() : FableCodeTokens.accent())
                : FableCodeTokens.textMuted();
        if (item.icon != null) {
            FableCodeIcons.of(item.icon, ICON_SIZE, iconColor)
                    .paintIcon(this, graphics, iconX, iconY);
        }

        int textX = iconX + ICON_SIZE + ICON_GAP;
        int titleBaseline = iconY + itemMetrics.getAscent();
        graphics.setFont(FableCodeTokens.fontBody());
        graphics.setColor(selected && item.danger ? FableCodeTokens.danger()
                : selected ? FableCodeTokens.text() : FableCodeTokens.textSecondary());
        graphics.drawString(item.title, textX, titleBaseline);

        if (item.description != null) {
            int descWidth = bounds.x + bounds.width - ITEM_PADDING_X - CHECK_SIZE - ICON_GAP - textX;
            List<String> lines = wrapText(item.description, descMetrics, Math.max(40, descWidth));
            graphics.setFont(FableCodeTokens.fontMeta());
            graphics.setColor(FableCodeTokens.textMuted());
            int lineY = iconY + itemMetrics.getHeight() + 2 + descMetrics.getAscent();
            for (String line : lines) {
                graphics.drawString(line, textX, lineY);
                lineY += lineHeight(descMetrics);
            }
        }

        if (selected) {
            int checkX = bounds.x + bounds.width - ITEM_PADDING_X - CHECK_SIZE;
            int checkY = bounds.y + (bounds.height - CHECK_SIZE) / 2;
            FableCodeIcons.of(IconName.CHECK, CHECK_SIZE,
                    item.danger ? FableCodeTokens.danger() : FableCodeTokens.accent())
                    .paintIcon(this, graphics, checkX, checkY);
        }
    }

}
