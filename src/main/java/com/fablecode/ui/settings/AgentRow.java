package com.fablecode.ui.settings;

/**
 * Agent 表格的一行（纯展示模型）。
 *
 * <p>服务层的 {@code AgentProfile} 是配置模型（含 env、原始 args 等表格不展示的字段）；
 * 表格只需要「名字 / id / 命令行 / 是否默认 / 是否启用」。这里单独建轻量展示模型，
 * 避免 UI 直接持有并改写配置对象（保存时的校验与原子写入属于服务层）。</p>
 *
 * @param id          唯一标识（表格 ID 列，等宽显示）
 * @param displayName 显示名
 * @param command     可执行名或路径（不含参数）
 * @param args        启动参数
 * @param isDefault   是否为默认 Agent
 * @param enabled     是否启用
 */
public record AgentRow(String id, String displayName, String command, java.util.List<String> args,
                       boolean isDefault, boolean enabled) {

    /**
     * 归一化可选参数列表。
     */
    public AgentRow {
        args = args == null ? java.util.List.of() : java.util.List.copyOf(args);
        displayName = displayName == null || displayName.isBlank() ? id : displayName;
        command = command == null ? "" : command;
    }

    /**
     * 完整命令行（command + args，空格连接）——仅用于表格展示与 tooltip。
     *
     * <p>注意：这只是「显示用的拼接」，不用于启动进程。真正的参数传递必须走
     * {@link #args()} 列表（{@code AgentProfile} 明确要求不按空格拆分）。</p>
     *
     * @return 展示用命令行
     */
    public String commandLine() {
        if (args.isEmpty()) {
            return command;
        }
        return command + " " + String.join(" ", args);
    }

    /**
     * 生成「切换启用」后的副本。
     *
     * @param enabled 新的启用状态
     * @return 新行
     */
    public AgentRow withEnabled(boolean enabled) {
        return new AgentRow(id, displayName, command, args, isDefault, enabled);
    }

    /**
     * 生成「设为默认」后的副本。
     *
     * @param isDefault 是否为默认
     * @return 新行
     */
    public AgentRow withDefault(boolean isDefault) {
        return new AgentRow(id, displayName, command, args, isDefault, enabled);
    }
}
