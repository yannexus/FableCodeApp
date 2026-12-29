package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.conversation.ToolSummary;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本轮工具调用的合并状态与工具段模型。
 *
 * <p>持有 toolCallId → {@link ToolCallEntry}、同路径连续编辑的 id 别名、工具段划分以及
 * 工具组总行的推理缓冲；视图节点与 items 仍由 {@link SessionController} 维护。</p>
 */
final class SessionToolModel {

    /** 一段工具行：包含的 toolCallId 与已定稿消息。 */
    static final class ToolSegment {
        /** 本段工具，按首次出现顺序。 */
        final List<String> ids = new ArrayList<>();
        /** 已写入 items 的定稿消息；{@code null} 表示仍是活动段。 */
        ChatMessage message;
        /** 是否仍是活动段；关闭后新工具另起一段。 */
        boolean open;
    }

    /** 本轮已出现的工具调用；键为协议 toolCallId，顺序即首次出现顺序。 */
    private final Map<String, ToolCallEntry> toolCalls = new LinkedHashMap<>();

    /** 被合并的 toolCallId → 复用的既有调用 id；同一文件连续编辑只保留一行。 */
    private final Map<String, String> toolAliases = new HashMap<>();

    /** 当前是否有一条工具段消息挂在会话流末尾。 */
    private boolean segmentOpen;

    /** 工具段在 items 中的插入位置（-1 表示未打开）；审批块可能插在工具段之后。 */
    private int segmentIndex = -1;

    /** 本轮所有工具段；跨正文后迟到的更新按 toolCallId 回写原段。 */
    private final List<ToolSegment> segments = new ArrayList<>();

    /** toolCallId → 所属工具段；避免每次工具更新都线性扫描全部段。 */
    private final Map<String, ToolSegment> segmentByCall = new HashMap<>();

    /** 当前推理段累积文本；只用于工具组总行的临时思考态，不写入消息历史。 */
    private final StringBuilder thought = new StringBuilder();

    /** 清空本轮工具合并状态；切换到本地快照或新回合时调用。 */
    void reset() {
        toolCalls.clear();
        toolAliases.clear();
        segments.clear();
        segmentByCall.clear();
        segmentOpen = false;
        segmentIndex = -1;
        thought.setLength(0);
    }

    /** 当前是否有活动工具段挂在会话流末尾。 */
    boolean isSegmentOpen() {
        return segmentOpen;
    }

    /** 在指定位置打开新的活动工具段。 */
    void openSegmentAt(int index) {
        segmentOpen = true;
        segmentIndex = index;
        ToolSegment segment = new ToolSegment();
        segment.open = true;
        segments.add(segment);
    }

    /** 返回最近创建的工具段。 */
    ToolSegment lastSegment() {
        return segments.get(segments.size() - 1);
    }

    /** 查找工具所属段；找不到表示这是本轮第一次出现的调用。 */
    ToolSegment segmentOf(String toolCallId) {
        return segmentByCall.get(toolCallId);
    }

    /** 把工具调用绑定到所属段。 */
    void bindCall(String toolCallId, ToolSegment segment) {
        segment.ids.add(toolCallId);
        segmentByCall.put(toolCallId, segment);
    }

    /** 本轮所有工具段（按创建顺序）。 */
    List<ToolSegment> segments() {
        return segments;
    }

    /** 当前活动工具段在 items 中的插入位置。 */
    int segmentIndex() {
        return segmentIndex;
    }

    /** 取出并清空工具段插入位置。 */
    int consumeSegmentIndex() {
        int index = segmentIndex;
        segmentIndex = -1;
        return index;
    }

    /** 关闭当前活动段并返回它；未打开时返回 {@code null}。 */
    ToolSegment closeOpenSegment() {
        if (!segmentOpen) {
            return null;
        }
        segmentOpen = false;
        ToolSegment segment = segments.get(segments.size() - 1);
        segment.open = false;
        return segment;
    }

    /** 查找或创建工具调用条目并合并本次快照。 */
    ToolCallEntry merge(String id, AcpSessionService.ToolCallState state, Instant now,
            Path projectRoot) {
        ToolCallEntry entry = toolCalls.get(id);
        if (entry == null) {
            entry = new ToolCallEntry(id, projectRoot);
            toolCalls.put(id, entry);
        }
        entry.merge(state, now);
        return entry;
    }

    /**
     * 解析本次更新应写入的调用 id。
     *
     * <p>同一工具组内对同一路径的连续编辑复用已有行：新 toolCallId 记成别名，后续更新
     * 直接回写原行。跨工具组不合并，避免改写已经定稿的历史。</p>
     *
     * @param state       本次快照
     * @param now         更新时间
     * @param projectRoot 项目根目录
     * @return 既有调用 id，或本次的 toolCallId
     */
    String canonicalId(AcpSessionService.ToolCallState state, Instant now, Path projectRoot) {
        String id = state.toolCallId();
        String alias = toolAliases.get(id);
        if (alias != null) {
            return alias;
        }
        // 已在渲染的调用永远写回自己；只有首次出现的 id 才寻找可合并的既有行。
        if (toolCalls.containsKey(id) || !segmentOpen
                || !ToolCallEntry.isEditKind(state.kind(), state.name())) {
            return id;
        }
        ToolCallEntry probe = new ToolCallEntry(id, projectRoot);
        probe.merge(state, now);
        ToolSegment segment = segments.get(segments.size() - 1);
        int index = mergeTargetIndex(snapshot(segment.ids), probe.toActivity());
        if (index < 0) {
            return id;
        }
        String existingId = segment.ids.get(index);
        toolAliases.put(id, existingId);
        return existingId;
    }

    /**
     * 在既有工具行中寻找可与本次编辑合并的行。
     *
     * <p>只合并同一路径的编辑；失败 / 取消的行保持独立，避免把失败吞进成功行。</p>
     *
     * @param existing 既有工具行（顺序与调用顺序一致）
     * @param incoming 本次快照
     * @return 可合并的行序号；没有时返回 -1
     */
    static int mergeTargetIndex(List<ToolActivity> existing, ToolActivity incoming) {
        if (incoming.kind() != ToolKind.EDIT || incoming.target().isBlank()) {
            return -1;
        }
        for (int index = 0; index < existing.size(); index++) {
            ToolActivity candidate = existing.get(index);
            if (candidate.kind() == ToolKind.EDIT
                    && candidate.target().equals(incoming.target())
                    && candidate.state() != ToolState.FAILED
                    && candidate.state() != ToolState.CANCELLED) {
                return index;
            }
        }
        return -1;
    }

    /** 是否还有未结束的工具调用（子代理常以 QUEUED / RUNNING 长期驻留）。 */
    boolean hasActive() {
        for (ToolCallEntry entry : toolCalls.values()) {
            if (entry.toActivity().state().isActive()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 当前展示工具：与总行共用“最后一个 RUNNING”规则；没有运行中工具时才退回
     * 第一条排队 / 等待审批工具（底部据此显示 Queued / Waiting 而非 Running）。
     *
     * @return 当前工具；没有活跃工具时返回 {@code null}
     */
    ToolActivity currentActivity() {
        List<ToolActivity> activities = new ArrayList<>(toolCalls.size());
        for (ToolCallEntry entry : toolCalls.values()) {
            activities.add(entry.toActivity());
        }
        ToolActivity running = ToolSummary.activeTool(activities);
        if (running != null) {
            return running;
        }
        for (ToolActivity activity : activities) {
            if (activity.state() == ToolState.QUEUED
                    || activity.state() == ToolState.WAITING_APPROVAL) {
                return activity;
            }
        }
        return null;
    }

    /**
     * 把仍在排队 / 运行 / 等待审批的工具统一落到取消态。
     *
     * @param now 取消时间
     * @return true 表示至少有一个工具状态发生变化
     */
    boolean cancelActive(Instant now) {
        boolean changed = false;
        for (ToolCallEntry entry : toolCalls.values()) {
            if (entry.cancelIfActive(now)) {
                changed = true;
            }
        }
        return changed;
    }

    /**
     * 指定工具段的行快照（顺序即首次出现顺序）。
     *
     * @param ids 该段包含的 toolCallId
     * @return 工具活动
     */
    List<ToolActivity> snapshot(List<String> ids) {
        List<ToolActivity> tools = new ArrayList<>();
        for (String id : ids) {
            ToolCallEntry entry = toolCalls.get(id);
            if (entry != null) {
                tools.add(entry.toActivity());
            }
        }
        return tools;
    }

    /** 把裁剪后的新消息引用同步回工具段，避免旧对象被模型继续持有。 */
    void applyTrimmed(IdentityHashMap<ConversationItem, ConversationItem> replaced) {
        for (ToolSegment segment : segments) {
            if (segment.message != null
                    && replaced.get(segment.message) instanceof ChatMessage updated) {
                segment.message = updated;
            }
        }
    }

    /**
     * 追加推理文本；当前推理段保留完整文本，不从头部截断。
     *
     * <p>截头会改变 Label 的换行起点，使整个思考视口每帧重排错位；推理文本只在当前工具段
     * 生命周期内保留，随后由 {@link #clearThought()} 清空。</p>
     */
    void appendThought(String text) {
        thought.append(text);
    }

    /** 当前推理段累积文本。 */
    String thoughtText() {
        return thought.toString();
    }

    /** 清空当前推理段。 */
    void clearThought() {
        thought.setLength(0);
    }

    /**
     * 运行中工具的底部状态短语：固定分类标签 + 当前目标；没有目标时回落纯分类短语。
     *
     * <p>目标只做空白归一化与尾部截断，便于在底部单行内辨认当前操作对象。</p>
     *
     * @param activity 工具活动
     * @return 状态短语
     */
    static String statusText(ToolActivity activity) {
        String target = statusTarget(activity);
        boolean hasTarget = !target.isEmpty();
        if (activity.state() == ToolState.QUEUED) {
            return targetText(hasTarget, target, I18nKeys.UI_AGENT_STATUS_QUEUED_TARGET,
                    I18nKeys.UI_AGENT_STATUS_QUEUED);
        }
        if (activity.state() == ToolState.WAITING_APPROVAL) {
            return targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_WAITING_APPROVAL_TARGET,
                    I18nKeys.UI_AGENT_STATUS_WAITING_APPROVAL);
        }
        return switch (activity.kind()) {
            case EDIT -> targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_EDITING_TARGET, I18nKeys.UI_AGENT_STATUS_EDITING);
            case WRITE -> targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_WRITING_TARGET, I18nKeys.UI_AGENT_STATUS_WRITING);
            case COMMAND -> targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND_TARGET,
                    I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND);
            case READ -> targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_READING_TARGET, I18nKeys.UI_AGENT_STATUS_READING);
            case FETCH -> targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_FETCHING_TARGET, I18nKeys.UI_AGENT_STATUS_FETCHING);
            case SEARCH -> targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_SEARCHING_TARGET, I18nKeys.UI_AGENT_STATUS_SEARCHING);
            case SUBAGENT -> targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_SUBAGENT_TARGET, I18nKeys.UI_AGENT_STATUS_SUBAGENT);
            default -> targetText(hasTarget, target,
                    I18nKeys.UI_AGENT_STATUS_RUNNING_TOOL_TARGET,
                    I18nKeys.UI_AGENT_STATUS_RUNNING_TOOL);
        };
    }

    /** 有目标时带目标文案，没有目标时回落纯分类短语。 */
    private static String targetText(boolean hasTarget, String target,
                                     String targetKey, String baseKey) {
        return hasTarget ? I18n.get(targetKey, target) : I18n.get(baseKey);
    }

    /** 底部状态目标：折叠空白并限长 80 字符；路径类保留尾部，命令 / 其他保留头部。 */
    private static String statusTarget(ToolActivity activity) {
        String target = activity.target();
        if (target == null) {
            return "";
        }
        String value = target.replace('\\', '/').replaceAll("\\s+", " ").strip();
        while (value.startsWith("./")) {
            value = value.substring(2);
        }
        if (value.length() <= 80) {
            return value;
        }
        boolean keepTail = switch (activity.kind()) {
            case EDIT, WRITE, READ, SEARCH, FETCH -> true;
            default -> false;
        };
        if (keepTail) {
            int start = value.length() - 79;
            if (Character.isLowSurrogate(value.charAt(start))) {
                start++;
            }
            return "\u2026" + value.substring(start);
        }
        int end = 79;
        if (end > 0 && end < value.length() && Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }
}
