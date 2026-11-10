package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import java.util.ArrayList;
import java.util.List;

/**
 * Settings Agents 表格与输入器 Agent 选择器共用的一份目录：{@link AcpConfig} ↔ 表格行。
 *
 * <p>
 * 配置里只有 {@code command / args}，没有 {@code transport}，所以表格的 transport 固定 {@code stdio}、
 * Endpoint 用 command 与 args 拼出（UI 不解析协议，也不读配置文件）。
 * 反过来**只能回写 displayName / enabled / defaultAgent**：Endpoint 是展示用的拼接串，
 * 反解成启动参数会在含空格的路径上出错，command / args / env 必须原样保留。
 * </p>
 */
public final class AgentCatalog {

  /** 底层配置。 */
  private final AcpConfig config;

  /**
   * 构造。
   *
   * @param config 配置；{@code null} 视为空目录
   */
  public AgentCatalog(AcpConfig config) {
    this.config = config == null ? new AcpConfig(1, "", List.of()) : config;
  }

  /**
   * 底层配置。
   *
   * @return 配置
   */
  public AcpConfig config() {
    return config;
  }

  /**
   * 启动时会选中的 Agent id：{@code defaultAgent} 可用则用它，否则取第一个启用的条目。
   *
   * @return Agent id；没有可用条目时为空串
   */
  public String defaultAgentId() {
    return config.selectAgent().map(AgentProfile::id).orElse("");
  }

  /**
   * 表格行。
   *
   * @return 行列表（与配置顺序一致）
   */
  public List<Agent> rows() {
    List<Agent> rows = new ArrayList<>(config.agents().size());
    String defaultId = defaultAgentId();
    for (AgentProfile profile : config.agents()) {
      rows.add(new Agent(profile.id(), profile.displayName(), "stdio", endpointOf(profile),
          profile.id().equals(defaultId), profile.isEnabled()));
    }
    return List.copyOf(rows);
  }

  /**
   * 把表格上的编辑合并回配置：只改 displayName / enabled / defaultAgent。
   *
   * @param rows           表格行（未知 id 忽略）
   * @param defaultAgentId 用户选定的默认 Agent；空串或不存在时保留原值
   * @return 合并后的配置
   */
  public AcpConfig withEdits(List<Agent> rows, String defaultAgentId) {
    List<AgentProfile> merged = new ArrayList<>(config.agents().size());
    for (AgentProfile profile : config.agents()) {
      Agent row = find(rows, profile.id());
      merged.add(row == null ? profile : new AgentProfile(profile.id(), row.name(),
          profile.command(), profile.args(), row.enabled(), profile.env()));
    }
    String requested = defaultAgentId == null ? "" : defaultAgentId.trim();
    boolean known = !requested.isEmpty() && merged.stream().anyMatch(profile -> profile.id().equals(requested));
    String nextDefault = known ? requested : config.defaultAgent();
    return new AcpConfig(config.version(), nextDefault, merged);
  }

  /**
   * 合并编辑并返回新目录（不改自身）。
   *
   * @param rows           表格行
   * @param defaultAgentId 用户选定的默认 Agent
   * @return 新目录
   */
  public AgentCatalog edited(List<Agent> rows, String defaultAgentId) {
    return new AgentCatalog(withEdits(rows, defaultAgentId));
  }

  /**
   * 按 id 找行。
   */
  private static Agent find(List<Agent> rows, String id) {
    if (rows == null || id == null) {
      return null;
    }
    for (Agent row : rows) {
      if (id.equals(row.id())) {
        return row;
      }
    }
    return null;
  }

  /**
   * 展示用 Endpoint：{@code command} + 非空 {@code args}，空格分隔。
   */
  private static String endpointOf(AgentProfile profile) {
    StringBuilder endpoint = new StringBuilder();
    if (profile.command() != null && !profile.command().isBlank()) {
      endpoint.append(profile.command());
    }
    for (String arg : profile.args()) {
      if (arg != null && !arg.isBlank()) {
        if (endpoint.length() > 0) {
          endpoint.append(' ');
        }
        endpoint.append(arg);
      }
    }
    return endpoint.toString();
  }
}
