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
 * 配置里只有 {@code command / args}，没有 {@code transport} / {@code protocol}，所以表格的
 * transport 固定 {@code stdio}、protocol 固定 {@code acp}，Endpoint 用 command 与 args 拼出
 * （UI 不解析协议，也不读配置文件）。
 * 编辑方向以配置为真源：设置页持一份 {@link AcpConfig} 草稿，表格只是它的投影；
 * 增删改直接改 profile 列表，不做「Endpoint 反解 command」——那是展示串，反解会在含空格的路径上出错。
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
   * 配置里的 Agent 定义（编辑时的真源）。
   *
   * @return profile 列表
   */
  public List<AgentProfile> profiles() {
    return config.agents();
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
    return rowsOf(config.agents(), defaultAgentId());
  }

  /**
   * 把 profile 列表投影成表格行（不改配置）。
   *
   * @param profiles  profile 列表
   * @param defaultId 默认 Agent id
   * @return 行列表
   */
  public static List<Agent> rowsOf(List<AgentProfile> profiles, String defaultId) {
    List<Agent> rows = new ArrayList<>(profiles == null ? 0 : profiles.size());
    if (profiles == null) {
      return List.of();
    }
    for (AgentProfile profile : profiles) {
      rows.add(new Agent(profile.id(), profile.displayName(), "stdio", "acp", endpointOf(profile),
          profile.id().equals(defaultId), profile.isEnabled()));
    }
    return List.copyOf(rows);
  }

  /**
   * 展示用 Endpoint：{@code command} + 非空 {@code args}，空格分隔。
   *
   * @param profile Agent 定义
   * @return 展示串
   */
  public static String endpointOf(AgentProfile profile) {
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
