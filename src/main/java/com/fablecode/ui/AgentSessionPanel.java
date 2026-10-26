package com.fablecode.ui;

import com.fable.components.FButtonUI;
import com.fable.components.FText;
import com.fable.config.FableControlSize;
import com.fable.layout.FStack;
import com.fable.layout.FStackAlignment;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;

import javax.swing.JButton;
import java.util.Objects;

/**
 * 左侧 Agent Session 面板：当前会话、运行状态与新建入口。
 *
 * <p>M2 阶段每个工作区维护一个 ACP 会话；M3 引入会话列表后，本面板扩展为可选择的
 * 会话卡片列表，不影响中央对话区的布局。</p>
 */
public final class AgentSessionPanel extends FStack {

    /** 会话文本。 */
    private final FText sessionLabel = new FText(I18n.get(I18nKeys.UI_SESSION_EMPTY));

    /** 运行状态文本。 */
    private final FText stateLabel = new FText(I18n.get(I18nKeys.UI_SESSION_IDLE));

    /**
     * 创建面板。
     *
     * @param newSessionHandler 新建会话回调
     */
    public AgentSessionPanel(Runnable newSessionHandler) {
        super(8);
        Objects.requireNonNull(newSessionHandler, "newSessionHandler");

        FText title = new FText(I18n.get(I18nKeys.UI_CHAT_TITLE));
        title.setControlSize(FableControlSize.LARGE);
        add(title, FStackAlignment.START);

        sessionLabel.setControlSize(FableControlSize.SMALL);
        sessionLabel.setTruncated(true);
        add(sessionLabel, FStackAlignment.START);

        stateLabel.setControlSize(FableControlSize.SMALL);
        add(stateLabel, FStackAlignment.START);

        JButton newSessionButton = new JButton(I18n.get(I18nKeys.UI_SESSION_NEW));
        FButtonUI.setType(newSessionButton, FButtonUI.FButtonType.PRIMARY);
        newSessionButton.addActionListener(event -> newSessionHandler.run());
        add(newSessionButton, FStackAlignment.START);

        addGrowing(new FStack(0));
    }

    /**
     * 设置当前会话。
     *
     * @param sessionId 会话 ID；空值表示尚未创建
     */
    public void setSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            sessionLabel.setText(I18n.get(I18nKeys.UI_SESSION_EMPTY));
            sessionLabel.setToolTipText(null);
            return;
        }
        sessionLabel.setText(I18n.get(I18nKeys.UI_SESSION_CURRENT, sessionId));
        sessionLabel.setToolTipText(sessionId);
    }

    /**
     * 设置运行状态。
     *
     * @param busy 是否运行中
     */
    public void setBusy(boolean busy) {
        stateLabel.setText(I18n.get(busy
                ? I18nKeys.UI_SESSION_BUSY
                : I18nKeys.UI_SESSION_IDLE));
    }
}
