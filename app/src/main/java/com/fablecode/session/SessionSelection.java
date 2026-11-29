package com.fablecode.session;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.util.List;

/**
 * 一个会话自己的模型 / 思考强度 / 权限模式选择。
 *
 * <p>
 * 这是「这个会话当时用的是什么」，不是「用户上次用了什么」——后者是 {@code settings.json}
 * 里的跨会话偏好，两者语义不同：恢复历史会话必须回到该会话自己的值，不能用另一个会话的
 * 最近一次选择覆盖。
 * </p>
 *
 * <p>
 * 除选中值外还带一份**上次见到的声明列表**：部分 Agent（如 CodeBuddy）在
 * {@code session/load} 里不返回某类配置项，此时用会话自己记下的列表把芯片补回来，
 * 而不是让界面空着。列表只是兜底，Agent 一旦声明就以 Agent 为准。
 * </p>
 *
 * @param model        选中的模型 id；空串表示未记录
 * @param models       上次见到的模型列表
 * @param effort       选中的思考强度值；空串表示未记录
 * @param effortLevels 上次见到的思考强度档位
 * @param mode         选中的权限模式 id；空串表示未记录
 * @param modes        上次见到的权限模式列表
 */
public record SessionSelection(
        String model,
        List<String> models,
        String effort,
        List<SessionThoughtLevel> effortLevels,
        String mode,
        List<SessionMode> modes) {

    /** 没有任何选择与列表时的空记录。 */
    public static final SessionSelection EMPTY = new SessionSelection(
            "", List.of(), "", List.of(), "", List.of());

    /**
     * 规范化字段：去空白、空列表补默认值，避免下游出现 null 分支。
     */
    public SessionSelection {
        model = model == null ? "" : model.strip();
        models = models == null ? List.of() : List.copyOf(models);
        effort = effort == null ? "" : effort.strip();
        effortLevels = effortLevels == null ? List.of() : List.copyOf(effortLevels);
        mode = mode == null ? "" : mode.strip();
        modes = modes == null ? List.of() : List.copyOf(modes);
    }

    /**
     * 是否完全没有可用信息（选中值与三类列表都空）。
     *
     * @return true 表示这是一条空记录，不必写盘
     */
    @JsonIgnore
    public boolean isBlank() {
        return model.isBlank() && models.isEmpty()
                && effort.isBlank() && effortLevels.isEmpty()
                && mode.isBlank() && modes.isEmpty();
    }
}