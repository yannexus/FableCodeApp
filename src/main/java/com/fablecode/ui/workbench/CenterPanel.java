package com.fablecode.ui.workbench;

import com.fable.components.FEmpty;
import com.fable.layout.FCenterColumn;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fable.layout.FStackDirection;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.fixture.WorkbenchFixtures;
import com.fablecode.ui.icon.FableCodeIcons;
import com.fablecode.ui.icon.IconName;
import com.fablecode.ui.theme.FableCodeTokens;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Dimension;

/**
 * 中央工作区：会话头 + 空会话态 + 输入器。
 *
 * <p>消息列与输入器使用框架的 {@link FCenterColumn}（最大 840、宽屏留白 24、窄屏 16）；
 * 空态使用 {@link FEmpty}（图标 + 标题 + 描述，关闭装饰插画）。消息流、工具活动行、
 * 行内审批与抽屉在后续步骤加入。</p>
 */
public final class CenterPanel extends FStack {

    /** 输入器外壳的预估高度（输入区 52 + 工具条 40 + 上下留白 24）。 */
    private static final int COMPOSER_SHELL_HEIGHT = 116;

    /** 空态图标尺寸。 */
    private static final int EMPTY_ICON_SIZE = 28;

    /** 会话头左右留白。 */
    private static final int HEAD_PADDING = 24;

    /**
     * 创建中央工作区。
     */
    public CenterPanel() {
        super(FStackDirection.VERTICAL, 0);
        setOpaque(true);
        setBackground(FableCodeTokens.CANVAS);

        add(createSessionHead());

        FCenterColumn thread = new FCenterColumn(WorkbenchMetrics.MESSAGE_COLUMN_WIDTH);
        thread.setContent(createEmptyState());
        add(thread);
        setGrow(thread, true);

        JPanel composerWrap = new JPanel();
        composerWrap.setOpaque(false);
        composerWrap.setLayout(null);
        composerWrap.setBorder(BorderFactory.createEmptyBorder(8, 0, 16, 0));
        composerWrap.setPreferredSize(new Dimension(0, COMPOSER_SHELL_HEIGHT));
        FCenterColumn composerColumn = new FCenterColumn(WorkbenchMetrics.MESSAGE_COLUMN_WIDTH);
        composerColumn.setContent(new ComposerShell());
        composerWrap.add(composerColumn);
        composerWrap.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent event) {
                composerColumn.setBounds(0, 0, composerWrap.getWidth(), composerWrap.getHeight());
            }
        });
        add(composerWrap);
    }

    /**
     * 创建会话头：标题 18px + 元信息行（状态点、Agent、状态、Details）。
     *
     * @return 会话头
     */
    private JPanel createSessionHead() {
        FStack head = new FStack(FStackDirection.VERTICAL, 3);
        head.setOpaque(false);
        head.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, FableCodeTokens.BORDER),
                BorderFactory.createEmptyBorder(14, HEAD_PADDING, 12, HEAD_PADDING)));

        JLabel title = new JLabel(WorkbenchFixtures.SESSION_TITLE);
        title.setFont(FableCodeTokens.FONT_TITLE);
        title.setForeground(FableCodeTokens.TEXT);
        head.add(title);

        FStack meta = new FStack(FStackDirection.HORIZONTAL, 8);
        meta.setOpaque(false);
        meta.add(new StatusDot(FableCodeTokens.WARNING), FStackAlignment.CENTER);
        meta.add(metaLabel(WorkbenchFixtures.AGENT_NAME, FableCodeTokens.TEXT_MUTED),
                FStackAlignment.CENTER);
        meta.add(metaLabel("\u00b7", FableCodeTokens.BORDER_STRONG), FStackAlignment.CENTER);
        meta.add(metaLabel(WorkbenchFixtures.SESSION_STATE, FableCodeTokens.TEXT_MUTED),
                FStackAlignment.CENTER);
        meta.add(metaLabel("\u00b7", FableCodeTokens.BORDER_STRONG), FStackAlignment.CENTER);
        meta.add(new GhostButton(IconName.MORE, I18n.get(I18nKeys.UI_SESSION_DETAILS)),
                FStackAlignment.CENTER);
        head.add(meta);
        return head;
    }

    /**
     * 创建空会话态：图标 + 标题 + 一句说明，由 {@link FEmpty} 在列内居中。
     *
     * @return 空态面板
     */
    private FEmpty createEmptyState() {
        FEmpty empty = new FEmpty(I18n.get(I18nKeys.UI_CHAT_EMPTY));
        empty.setTitle(I18n.get(I18nKeys.UI_CHAT_TITLE));
        empty.setIcon(FableCodeIcons.of(IconName.MESSAGE, EMPTY_ICON_SIZE, FableCodeTokens.TEXT_MUTED));
        empty.setIllustrationVisible(false);
        return empty;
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
        label.setFont(FableCodeTokens.FONT_META);
        label.setForeground(color);
        return label;
    }
}
