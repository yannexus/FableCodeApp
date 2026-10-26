package com.fablecode.ui;

import com.fable.components.FText;
import com.fable.config.FableControlSize;
import com.fable.layout.FStack;
import com.fablecode.git.GitStatus;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;

import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.Font;

/**
 * 右侧 Git 面板：只读展示分支与工作区变更。
 *
 * <p>首期不提供暂存、提交或分支切换；分支切换入口属于左侧分支条与 M5。</p>
 */
public final class GitPanel extends FStack {

    /** 分支文本。 */
    private final FText branchLabel = new FText();

    /** 状态文本。 */
    private final FText statusLabel = new FText();

    /** 变更列表。 */
    private final JTextArea changesArea = new JTextArea();

    /**
     * 创建 Git 面板。
     */
    public GitPanel() {
        super(10);
        setBorder(BorderFactory.createEmptyBorder(14, 14, 12, 14));
        FText title = new FText(I18n.get(I18nKeys.UI_GIT_TITLE));
        title.setControlSize(FableControlSize.LARGE);
        add(title, com.fable.layout.FStackAlignment.START);

        branchLabel.setControlSize(FableControlSize.SMALL);
        branchLabel.setTruncated(true);
        add(branchLabel, com.fable.layout.FStackAlignment.START);
        statusLabel.setControlSize(FableControlSize.SMALL);
        add(statusLabel, com.fable.layout.FStackAlignment.START);

        changesArea.setEditable(false);
        changesArea.setLineWrap(false);
        changesArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        changesArea.setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
        JScrollPane scroll = new JScrollPane(changesArea);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        addGrowing(scroll);

        setLoading();
    }

    /**
     * 显示加载中。
     */
    public void setLoading() {
        branchLabel.setText(I18n.get(I18nKeys.UI_GIT_LOADING));
        branchLabel.setToolTipText(null);
        statusLabel.setText("");
        changesArea.setText("");
    }

    /**
     * 显示状态快照。
     *
     * @param status 快照
     */
    public void setStatus(GitStatus status) {
        if (!status.available()) {
            branchLabel.setText(I18n.get(I18nKeys.UI_GIT_UNAVAILABLE));
            branchLabel.setToolTipText(status.error());
            statusLabel.setText("");
            changesArea.setText("");
            return;
        }
        String branch = status.branch().isBlank()
                ? I18n.get(I18nKeys.UI_GIT_UNKNOWN)
                : status.branch();
        branchLabel.setText(I18n.get(I18nKeys.UI_GIT_BRANCH, branch));
        branchLabel.setToolTipText(branch);
        statusLabel.setText(status.clean()
                ? I18n.get(I18nKeys.UI_GIT_CLEAN)
                : I18n.get(I18nKeys.UI_GIT_CHANGES, status.changes().size()));
        changesArea.setText(String.join("\n", status.changes()));
        changesArea.setCaretPosition(0);
    }
}
